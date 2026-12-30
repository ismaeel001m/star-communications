package com.starcommunications.app.network

import com.starcommunications.app.model.ChatMessage
import com.starcommunications.app.model.PeerDevice
import com.starcommunications.app.model.PeerStatus
import com.starcommunications.app.model.ReceivedFile
import com.starcommunications.app.model.RoomState
import com.starcommunications.app.protocol.DeviceIdentity
import com.starcommunications.app.protocol.FileCipher
import com.starcommunications.app.protocol.MessageCipher
import com.starcommunications.app.protocol.Protocol
import com.starcommunications.app.protocol.RoomRules
import com.starcommunications.app.protocol.WireCodec
import com.starcommunications.app.protocol.WireFrame
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.BufferedReader
import java.io.BufferedWriter
import java.io.IOException
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketTimeoutException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import javax.crypto.spec.SecretKeySpec

/**
 * Runs one local STAR room on the current Wi-Fi network or hotspot.
 *
 * This class uses only standard JVM sockets, so the same code runs on Android
 * and in JVM unit tests.
 *
 * - UDP broadcast announces this device (Hello frames).
 * - TCP links carry Hello/Welcome handshakes, encrypted message frames and
 *   heartbeats.
 * - The device with the lower deviceId dials. The higher device accepts.
 * - A message is encrypted with the room key before it is sent. Linked
 *   devices relay the encrypted frame unchanged, and each device that sees
 *   its id first processes it once.
 * - Message ids stop relay loops.
 *
 * Limits of this version:
 * - A room runs while this manager runs (the app process is alive).
 * - No message history is sent to peers. Each device keeps its own history.
 * - Message content is encrypted (AES-256-GCM). Discovery, handshakes and
 *   message metadata are still plain text on the local network.
 * - Every linked device has the room key and can decrypt messages. Frames are
 *   signed per device ([DeviceIdentity]), so a device cannot use another
 *   device id, but display names are self-chosen and there is no forward
 *   secrecy.
 */
class LocalRoomManager(
    private val localIdentity: DeviceIdentity,
    private val scope: CoroutineScope,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val discoveryPort: Int = Protocol.DISCOVERY_PORT,
    private val tcpPortCandidates: List<Int> = (Protocol.TCP_PORT_FIRST..Protocol.TCP_PORT_LAST).toList(),
    private val discoveryEnabled: Boolean = true,
    private val broadcastTargets: () -> List<InetAddress> = ::localBroadcastTargets,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private class Session(
        val displayName: String,
        val roomCode: String,
        val roomTag: String,
        val messageKey: SecretKeySpec,
    )

    private class PeerConnection(
        val deviceId: String,
        val displayName: String,
        val host: String,
        val tcpPort: Int,
        val publicKey: String,
        val verifyCode: String,
        val socket: Socket,
        val reader: BufferedReader,
        val writer: BufferedWriter,
        val outbound: Boolean,
    ) {
        val writeMutex = Mutex()
        val closed = AtomicBoolean(false)

        fun closeQuietly() {
            if (closed.compareAndSet(false, true)) {
                runCatching { socket.close() }
            }
        }
    }

    private data class Discovered(
        val deviceId: String,
        val displayName: String,
        val host: String,
        val tcpPort: Int,
        val publicKey: String,
        val verifyCode: String,
        val lastSeenAt: Long,
    )

    val localDeviceId: String = localIdentity.deviceId

    private val _state = MutableStateFlow(RoomState())
    val state: StateFlow<RoomState> = _state.asStateFlow()

    private val _messages = MutableSharedFlow<ChatMessage>(extraBufferCapacity = 256)
    val messages: SharedFlow<ChatMessage> = _messages.asSharedFlow()

    private val _files = MutableSharedFlow<ReceivedFile>(extraBufferCapacity = 8)
    val files: SharedFlow<ReceivedFile> = _files.asSharedFlow()

    private class IncomingFile(
        val fileId: String,
        val fromId: String,
        val fromName: String,
        val roomTag: String,
        val sentAt: Long,
        val name: String,
        val mime: String,
        val total: Int,
        val createdAt: Long,
    ) {
        val chunks = arrayOfNulls<ByteArray>(total)
        var received = 0
        var bytes = 0
    }

    private val incomingFiles = ConcurrentHashMap<String, IncomingFile>()
    private val fileLock = Any()

    private val connections = ConcurrentHashMap<String, PeerConnection>()
    private val discovered = ConcurrentHashMap<String, Discovered>()
    private val pinnedKeys = ConcurrentHashMap<String, String>()

    private fun acceptPublicKey(deviceId: String, publicKey: String): Boolean {
        if (deviceId != DeviceIdentity.deviceIdFor(publicKey)) return false
        val cached = pinnedKeys.putIfAbsent(deviceId, publicKey)
        return cached == null || cached == publicKey
    }
    private val dialingIds = ConcurrentHashMap.newKeySet<String>()
    private val lastUnicastReplyAt = ConcurrentHashMap<String, Long>()

    private val seenIds = object : LinkedHashMap<String, Boolean>(256, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Boolean>?): Boolean =
            size > MAX_SEEN_MESSAGE_IDS
    }
    private val seenLock = Any()

    @Volatile
    private var activeSession: Session? = null

    @Volatile
    private var job: Job? = null

    @Volatile
    private var serverSocket: ServerSocket? = null

    @Volatile
    private var udpSocket: DatagramSocket? = null

    @Synchronized
    fun start(displayName: String, roomCode: String) {
        stop()

        val name = RoomRules.normalizeName(displayName).ifEmpty { "STAR DEVICE" }
        val code = RoomRules.normalizeRoomCode(roomCode)
        val messageKey = try {
            MessageCipher.deriveKey(code)
        } catch (_: IllegalStateException) {
            _state.value = RoomState(warning = "Could not set up message encryption on this device.")
            return
        }
        val session = Session(
            displayName = name,
            roomCode = code,
            roomTag = RoomRules.roomTag(code),
            messageKey = messageKey,
        )
        activeSession = session

        val server = bindServer()
        if (server == null) {
            activeSession = null
            _state.value = RoomState(warning = "Could not open a local room port on this device.")
            return
        }

        val actualPort = server.localPort
        val udp = if (discoveryEnabled) bindDiscovery() else null
        val warning = if (discoveryEnabled && udp == null) {
            "Discovery port $discoveryPort is busy. This device can link when another device finds it, but it cannot announce itself."
        } else {
            null
        }

        serverSocket = server
        udpSocket = udp
        _state.value = RoomState(
            running = true,
            roomTag = session.roomTag,
            roomCode = session.roomCode,
            listeningPort = actualPort,
            localAddresses = localAddresses(),
            warning = warning,
        )

        val sessionJob = SupervisorJob(scope.coroutineContext[Job])
        job = sessionJob
        val roomScope = scopeFor(sessionJob)

        roomScope.launch { acceptLoop(server, session, sessionJob, actualPort) }

        if (udp != null) {
            roomScope.launch { discoveryReceiveLoop(udp, session, sessionJob, actualPort) }
            roomScope.launch { discoverySendLoop(udp, session, actualPort) }
            roomScope.launch { expiryLoop(session) }
        }
    }

    @Synchronized
    fun stop() {
        val oldJob = job
        job = null
        activeSession = null
        oldJob?.cancel()

        runCatching { serverSocket?.close() }
        serverSocket = null
        runCatching { udpSocket?.close() }
        udpSocket = null

        val oldConnections = connections.values.toList()
        connections.clear()
        oldConnections.forEach { it.closeQuietly() }

        discovered.clear()
        dialingIds.clear()
        lastUnicastReplyAt.clear()
        synchronized(fileLock) { incomingFiles.clear() }
        _state.value = RoomState()
    }

    /**
     * Sends one locally saved message to every open link.
     * Returns how many TCP links accepted the write.
     * Call [markSeen] (inside this method) before sending so relayed copies
     * of the same message are ignored.
     */
    suspend fun broadcast(message: ChatMessage): Int {
        val session = activeSession ?: return 0
        if (!_state.value.running || message.roomTag != session.roomTag) return 0

        if (message.senderId != localDeviceId) return 0
        val text = RoomRules.normalizeMessage(message.text)
        if (text.isEmpty()) return 0
        val senderName = RoomRules.normalizeName(message.senderName).ifEmpty { "STAR DEVICE" }
        val sealed = MessageCipher.seal(
            key = session.messageKey,
            id = message.id,
            fromId = localDeviceId,
            roomTag = message.roomTag,
            sentAt = message.sentAt,
            fromName = senderName,
            text = text,
        ) ?: return 0

        markSeen(message.id)
        val unsignedFrame = WireFrame.Message(
            id = message.id,
            fromId = localDeviceId,
            roomTag = message.roomTag,
            sentAt = message.sentAt,
            nonce = sealed.nonce,
            ciphertext = sealed.ciphertext,
            publicKey = localIdentity.publicKey,
            signature = "",
        )
        val frame = unsignedFrame.copy(
            signature = localIdentity.sign(DeviceIdentity.messagePayload(unsignedFrame)),
        )

        var sent = 0
        for (connection in connections.values.toList()) {
            if (connection.deviceId != message.senderId && sendFrame(connection, frame)) {
                sent += 1
            }
        }
        return sent
    }

    /**
     * Encrypts and sends a file to every linked device in chunks.
     * Returns how many links accepted the whole file.
     */
    suspend fun broadcastFile(
        message: ChatMessage,
        fileName: String,
        mimeType: String,
        bytes: ByteArray,
    ): Int {
        val session = activeSession ?: return 0
        if (!_state.value.running || message.roomTag != session.roomTag) return 0
        if (message.senderId != localDeviceId) return 0
        if (bytes.isEmpty() || bytes.size > Protocol.MAX_FILE_BYTES) return 0

        val name = RoomRules.normalizeFileName(fileName)
        val mime = RoomRules.normalizeMime(mimeType)
        val senderName = RoomRules.normalizeName(message.senderName).ifEmpty { "STAR DEVICE" }
        val total = (bytes.size + Protocol.MAX_FILE_CHUNK_BYTES - 1) / Protocol.MAX_FILE_CHUNK_BYTES
        if (total !in 1..Protocol.MAX_FILE_CHUNKS) return 0

        var accepted: MutableSet<String>? = null
        for (index in 0 until total) {
            val start = index * Protocol.MAX_FILE_CHUNK_BYTES
            val end = minOf(bytes.size, start + Protocol.MAX_FILE_CHUNK_BYTES)
            val data = bytes.copyOfRange(start, end)
            val sealed = FileCipher.seal(
                key = session.messageKey,
                fileId = message.id,
                index = index,
                fromId = localDeviceId,
                roomTag = message.roomTag,
                sentAt = message.sentAt,
                data = data,
            ) ?: return 0
            val unsigned = WireFrame.FileChunk(
                fileId = message.id,
                index = index,
                total = total,
                fromId = localDeviceId,
                fromName = senderName,
                roomTag = message.roomTag,
                sentAt = message.sentAt,
                name = name,
                mime = mime,
                nonce = sealed.nonce,
                ciphertext = sealed.ciphertext,
                publicKey = localIdentity.publicKey,
                signature = "",
            )
            val frame = unsigned.copy(
                signature = localIdentity.sign(DeviceIdentity.fileChunkPayload(unsigned)),
            )
            markSeen("file:${message.id}:$index")
            val succeeded = HashSet<String>()
            for (connection in connections.values.toList()) {
                if (connection.deviceId != localDeviceId && sendFrame(connection, frame)) {
                    succeeded += connection.deviceId
                }
            }
            val currentAccepted = accepted
            if (currentAccepted == null) {
                accepted = succeeded
            } else {
                currentAccepted.retainAll(succeeded)
            }
            if (accepted?.isEmpty() == true) return 0
        }
        return accepted?.size ?: 0
    }

    /**
     * Opens a direct TCP link without UDP discovery.
     * Discovery uses this after it hears a peer. Tests use it for loopback.
     */
    internal fun connectToPeer(host: String, port: Int, deviceId: String, displayName: String) {
        val session = activeSession ?: return
        val sessionJob = job ?: return
        launchDial(host, port, deviceId, displayName, session, sessionJob)
    }

    private fun scopeFor(sessionJob: Job): CoroutineScope =
        CoroutineScope(scope.coroutineContext + sessionJob + ioDispatcher)

    private fun bindServer(): ServerSocket? {
        val candidates = tcpPortCandidates.ifEmpty { listOf(0) }
        for (port in candidates) {
            try {
                return ServerSocket().apply {
                    reuseAddress = true
                    bind(InetSocketAddress(port), 16)
                }
            } catch (_: IOException) {
                // Try the next candidate port.
            }
        }
        // All preferred ports are busy: fall back to an ephemeral port.
        // DiscoveryHello carries the real port, so peers can still link.
        return try {
            ServerSocket().apply {
                reuseAddress = true
                bind(InetSocketAddress(0), 16)
            }
        } catch (_: IOException) {
            null
        }
    }

    private fun bindDiscovery(): DatagramSocket? =
        try {
            DatagramSocket(null).apply {
                reuseAddress = true
                broadcast = true
                soTimeout = 1_200
                bind(InetSocketAddress(discoveryPort))
            }
        } catch (_: IOException) {
            null
        }

    private suspend fun acceptLoop(
        server: ServerSocket,
        session: Session,
        sessionJob: Job,
        tcpPort: Int,
    ) {
        while (currentCoroutineContext().isActive && activeSession === session) {
            val socket = try {
                server.accept()
            } catch (_: IOException) {
                break
            }
            scopeFor(sessionJob).launch { handleInbound(socket, session, sessionJob) }
        }
    }

    private fun handleInbound(
        socket: Socket,
        session: Session,
        sessionJob: Job,
    ) {
        var registered = false
        try {
            socket.tcpNoDelay = true
            socket.soTimeout = Protocol.HANDSHAKE_TIMEOUT_MS
            val reader = BufferedReader(InputStreamReader(socket.getInputStream(), Charsets.UTF_8))
            val writer = BufferedWriter(OutputStreamWriter(socket.getOutputStream(), Charsets.UTF_8))

            val line = readBoundedLine(reader, Protocol.MAX_FRAME_BYTES) ?: return
            val hello = WireCodec.decode(line) as? WireFrame.Hello ?: return
            if (activeSession !== session) return
            if (hello.roomTag != session.roomTag || hello.deviceId == localDeviceId) return
            if (!DeviceIdentity.verifyHello(hello)) return
            if (!acceptPublicKey(hello.deviceId, hello.publicKey)) return

            val remoteName = RoomRules.normalizeName(hello.displayName).ifEmpty { "STAR DEVICE" }
            val unsignedWelcome = WireFrame.Welcome(
                deviceId = localDeviceId,
                displayName = session.displayName,
                roomTag = session.roomTag,
                publicKey = localIdentity.publicKey,
                signature = "",
            )
            writeLine(
                writer,
                unsignedWelcome.copy(
                    signature = localIdentity.sign(DeviceIdentity.welcomePayload(unsignedWelcome)),
                ),
            )

            val host = socket.inetAddress?.hostAddress.orEmpty()
            val connection = PeerConnection(
                deviceId = hello.deviceId,
                displayName = remoteName,
                host = host,
                tcpPort = hello.tcpPort,
                publicKey = hello.publicKey,
                verifyCode = DeviceIdentity.verifyCodeFor(hello.publicKey),
                socket = socket,
                reader = reader,
                writer = writer,
                outbound = false,
            )
            registered = registerConnection(connection, session, sessionJob)
        } catch (_: IOException) {
            // Handshake failed or timed out. A malformed peer gets no reply.
        } finally {
            if (!registered) runCatching { socket.close() }
        }
    }

    private suspend fun connectOutbound(
        host: String,
        port: Int,
        expectedDeviceId: String,
        expectedName: String,
        session: Session,
        sessionJob: Job,
    ) {
        val socket = Socket()
        var registered = false
        try {
            socket.tcpNoDelay = true
            socket.connect(InetSocketAddress(host, port), CONNECT_TIMEOUT_MS)
            socket.soTimeout = Protocol.HANDSHAKE_TIMEOUT_MS
            val reader = BufferedReader(InputStreamReader(socket.getInputStream(), Charsets.UTF_8))
            val writer = BufferedWriter(OutputStreamWriter(socket.getOutputStream(), Charsets.UTF_8))

            val unsignedHello = WireFrame.Hello(
                deviceId = localDeviceId,
                displayName = session.displayName,
                roomTag = session.roomTag,
                tcpPort = serverSocket?.localPort ?: 0,
                publicKey = localIdentity.publicKey,
                signature = "",
            )
            writeLine(
                writer,
                unsignedHello.copy(
                    signature = localIdentity.sign(DeviceIdentity.helloPayload(unsignedHello)),
                ),
            )

            val line = readBoundedLine(reader, Protocol.MAX_FRAME_BYTES) ?: return
            val welcome = WireCodec.decode(line) as? WireFrame.Welcome ?: return
            if (activeSession !== session) return
            if (welcome.roomTag != session.roomTag || welcome.deviceId != expectedDeviceId) return
            if (!DeviceIdentity.verifyWelcome(welcome)) return
            if (!acceptPublicKey(welcome.deviceId, welcome.publicKey)) return

            val remoteName = RoomRules.normalizeName(welcome.displayName)
                .ifEmpty { expectedName.ifEmpty { "STAR DEVICE" } }
            val connection = PeerConnection(
                deviceId = expectedDeviceId,
                displayName = remoteName,
                host = host,
                tcpPort = port,
                publicKey = welcome.publicKey,
                verifyCode = DeviceIdentity.verifyCodeFor(welcome.publicKey),
                socket = socket,
                reader = reader,
                writer = writer,
                outbound = true,
            )
            registered = registerConnection(connection, session, sessionJob)
        } catch (_: IOException) {
            // Peer went away, refused the link, or the room did not match.
        } finally {
            if (!registered) runCatching { socket.close() }
        }
    }

    private fun launchDial(
        host: String,
        port: Int,
        expectedDeviceId: String,
        expectedName: String,
        session: Session,
        sessionJob: Job,
    ) {
        if (connections.containsKey(expectedDeviceId)) return
        if (!dialingIds.add(expectedDeviceId)) return

        scopeFor(sessionJob).launch {
            try {
                connectOutbound(host, port, expectedDeviceId, expectedName, session, sessionJob)
            } finally {
                dialingIds.remove(expectedDeviceId)
            }
        }
    }

    private fun registerConnection(
        connection: PeerConnection,
        session: Session,
        sessionJob: Job,
    ): Boolean {
        if (activeSession !== session || connection.deviceId == localDeviceId) return false

        val previous = connections.put(connection.deviceId, connection)
        if (previous != null && previous !== connection) {
            previous.closeQuietly()
        }
        runCatching { connection.socket.soTimeout = Protocol.SOCKET_IDLE_TIMEOUT_MS }
        refreshState(session)
        scopeFor(sessionJob).launch { connectionLoop(connection, session, sessionJob) }
        return true
    }

    private fun removeConnection(connection: PeerConnection, session: Session) {
        if (connections.remove(connection.deviceId, connection)) {
            refreshState(session)
        }
    }

    private suspend fun connectionLoop(
        connection: PeerConnection,
        session: Session,
        sessionJob: Job,
    ) {
        val heartbeatJob = scopeFor(sessionJob).launch {
            while (currentCoroutineContext().isActive && !connection.closed.get() && activeSession === session) {
                delay(Protocol.HEARTBEAT_INTERVAL_MS)
                if (activeSession !== session) break
                val sent = sendFrame(connection, WireFrame.Ping(localDeviceId, clock()))
                if (!sent) {
                    connection.closeQuietly()
                    break
                }
            }
        }

        try {
            while (currentCoroutineContext().isActive && activeSession === session && !connection.closed.get()) {
                val line = readBoundedLine(connection.reader, Protocol.MAX_FRAME_BYTES) ?: break
                when (val frame = WireCodec.decode(line)) {
                    is WireFrame.Message -> handleIncoming(frame, session, connection, sessionJob)
                    is WireFrame.FileChunk -> handleIncomingFile(frame, session, connection, sessionJob)
                    is WireFrame.Ping -> {
                        if (!sendFrame(connection, WireFrame.Pong(localDeviceId, frame.at))) break
                    }

                    is WireFrame.Pong -> Unit
                    is WireFrame.Hello, is WireFrame.Welcome -> Unit
                    null -> Unit
                }
            }
        } catch (_: IOException) {
            // Link dropped or timed out.
        } finally {
            heartbeatJob.cancel()
            connection.closeQuietly()
            removeConnection(connection, session)
        }
    }

    private suspend fun sendFrame(connection: PeerConnection, frame: WireFrame): Boolean =
        connection.writeMutex.withLock {
            if (connection.closed.get()) return@withLock false
            try {
                writeLine(connection.writer, frame)
                true
            } catch (_: IOException) {
                connection.closeQuietly()
                false
            }
        }

    private fun handleIncoming(
        frame: WireFrame.Message,
        session: Session,
        from: PeerConnection,
        sessionJob: Job,
    ) {
        if (activeSession !== session) return
        if (frame.roomTag != session.roomTag || frame.fromId == localDeviceId) return
        if (!DeviceIdentity.verifyMessage(frame)) return
        if (!acceptPublicKey(frame.fromId, frame.publicKey)) return

        val opened = MessageCipher.open(
            key = session.messageKey,
            id = frame.id,
            fromId = frame.fromId,
            roomTag = frame.roomTag,
            sentAt = frame.sentAt,
            nonce = frame.nonce,
            ciphertext = frame.ciphertext,
        ) ?: return
        val text = RoomRules.normalizeMessage(opened.text)
        if (text.isEmpty()) return
        if (!markSeen(frame.id)) return
        val senderName = RoomRules.normalizeName(opened.fromName).ifEmpty { "STAR DEVICE" }

        _messages.tryEmit(
            ChatMessage(
                id = frame.id,
                roomTag = frame.roomTag,
                senderId = frame.fromId,
                senderName = senderName,
                text = text,
                sentAt = frame.sentAt,
                isMine = false,
                sentTo = 0,
            ),
        )

        // Relay to other links once. seenIds stops loops in larger meshes.
        scopeFor(sessionJob).launch {
            for (connection in connections.values.toList()) {
                if (connection === from || connection.deviceId == frame.fromId) continue
                sendFrame(connection, frame)
            }
        }
    }

    private fun handleIncomingFile(
        frame: WireFrame.FileChunk,
        session: Session,
        from: PeerConnection,
        sessionJob: Job,
    ) {
        if (activeSession !== session) return
        if (frame.roomTag != session.roomTag || frame.fromId == localDeviceId) return
        if (!DeviceIdentity.verifyFileChunk(frame)) return
        if (!acceptPublicKey(frame.fromId, frame.publicKey)) return
        if (!markSeen("file:${frame.fileId}:${frame.index}")) return

        val data = FileCipher.open(
            key = session.messageKey,
            fileId = frame.fileId,
            index = frame.index,
            fromId = frame.fromId,
            roomTag = frame.roomTag,
            sentAt = frame.sentAt,
            nonce = frame.nonce,
            ciphertext = frame.ciphertext,
        ) ?: return
        val name = RoomRules.normalizeFileName(frame.name)
        val mime = RoomRules.normalizeMime(frame.mime)
        val senderName = RoomRules.normalizeName(frame.fromName).ifEmpty { "STAR DEVICE" }
        val now = clock()
        var complete: ReceivedFile? = null

        synchronized(fileLock) {
            incomingFiles.entries.removeIf { now - it.value.createdAt > INCOMPLETE_FILE_TIMEOUT_MS }
            var file = incomingFiles[frame.fileId]
            if (file == null && incomingFiles.size < MAX_INCOMING_FILES) {
                file = IncomingFile(
                    fileId = frame.fileId,
                    fromId = frame.fromId,
                    fromName = senderName,
                    roomTag = frame.roomTag,
                    sentAt = frame.sentAt,
                    name = name,
                    mime = mime,
                    total = frame.total,
                    createdAt = now,
                )
                incomingFiles[frame.fileId] = file
            }
            if (file != null) {
                val same = file.fromId == frame.fromId &&
                    file.fromName == senderName &&
                    file.roomTag == frame.roomTag &&
                    file.sentAt == frame.sentAt &&
                    file.name == name &&
                    file.mime == mime &&
                    file.total == frame.total
                if (same && file.chunks[frame.index] == null && file.bytes + data.size <= Protocol.MAX_FILE_BYTES) {
                    file.chunks[frame.index] = data
                    file.bytes += data.size
                    file.received += 1
                    if (file.received == file.total) {
                        val all = ByteArray(file.bytes)
                        var offset = 0
                        for (chunk in file.chunks) {
                            val part = chunk ?: break
                            System.arraycopy(part, 0, all, offset, part.size)
                            offset += part.size
                        }
                        if (offset == all.size) {
                            complete = ReceivedFile(
                                fileId = file.fileId,
                                roomTag = file.roomTag,
                                fromId = file.fromId,
                                fromName = file.fromName,
                                sentAt = file.sentAt,
                                name = file.name,
                                mime = file.mime,
                                bytes = all,
                            )
                            incomingFiles.remove(frame.fileId)
                        }
                    }
                }
            }
        }

        complete?.let { _files.tryEmit(it) }

        // Relay each chunk once, like text messages.
        scopeFor(sessionJob).launch {
            for (connection in connections.values.toList()) {
                if (connection === from || connection.deviceId == frame.fromId) continue
                sendFrame(connection, frame)
            }
        }
    }

    private fun markSeen(id: String): Boolean =
        synchronized(seenLock) {
            if (seenIds.containsKey(id)) {
                false
            } else {
                seenIds[id] = true
                true
            }
        }

    private suspend fun discoverySendLoop(udp: DatagramSocket, session: Session, tcpPort: Int) {
        val unsignedHello = WireFrame.Hello(
            deviceId = localDeviceId,
            displayName = session.displayName,
            roomTag = session.roomTag,
            tcpPort = tcpPort,
            publicKey = localIdentity.publicKey,
            signature = "",
        )
        val hello = unsignedHello.copy(
            signature = localIdentity.sign(DeviceIdentity.helloPayload(unsignedHello)),
        )
        val data = WireCodec.encode(hello).toByteArray(Charsets.UTF_8)

        while (currentCoroutineContext().isActive && activeSession === session) {
            for (target in broadcastTargets()) {
                try {
                    udp.send(DatagramPacket(data, data.size, target, discoveryPort))
                } catch (_: IOException) {
                    // One target can fail (for example IPv4 on an IPv6-only net).
                    // Keep trying the other targets on the next tick.
                }
            }
            delay(Protocol.DISCOVERY_INTERVAL_MS)
        }
    }

    private suspend fun discoveryReceiveLoop(
        udp: DatagramSocket,
        session: Session,
        sessionJob: Job,
        tcpPort: Int,
    ) {
        val buffer = ByteArray(2048)
        while (currentCoroutineContext().isActive && activeSession === session) {
            try {
                val packet = DatagramPacket(buffer, buffer.size)
                udp.receive(packet)
                val text = String(packet.data, packet.offset, packet.length, Charsets.UTF_8)
                val hello = WireCodec.decode(text) as? WireFrame.Hello ?: continue
                if (hello.deviceId == localDeviceId || hello.roomTag != session.roomTag) continue
                if (!DeviceIdentity.verifyHello(hello)) continue
                if (!acceptPublicKey(hello.deviceId, hello.publicKey)) continue
                val host = packet.address?.hostAddress ?: continue
                val name = RoomRules.normalizeName(hello.displayName).ifEmpty { "STAR DEVICE" }
                val now = clock()

                discovered[hello.deviceId] = Discovered(
                    deviceId = hello.deviceId,
                    displayName = name,
                    host = host,
                    tcpPort = hello.tcpPort,
                    publicKey = hello.publicKey,
                    verifyCode = DeviceIdentity.verifyCodeFor(hello.publicKey),
                    lastSeenAt = now,
                )
                refreshState(session)

                if (localDeviceId < hello.deviceId) {
                    // Lower id dials. The higher id only replies to Hello.
                    if (!connections.containsKey(hello.deviceId)) {
                        launchDial(host, hello.tcpPort, hello.deviceId, name, session, sessionJob)
                    }
                } else {
                    // Reply by unicast once per interval so the lower id learns us
                    // even if it missed our broadcast. This check stops reply loops.
                    val lastReply = lastUnicastReplyAt[hello.deviceId] ?: 0L
                    if (now - lastReply >= Protocol.HELLO_REPLY_MIN_INTERVAL_MS) {
                        lastUnicastReplyAt[hello.deviceId] = now
                        val unsignedReply = WireFrame.Hello(
                            deviceId = localDeviceId,
                            displayName = session.displayName,
                            roomTag = session.roomTag,
                            tcpPort = tcpPort,
                            publicKey = localIdentity.publicKey,
                            signature = "",
                        )
                        val reply = unsignedReply.copy(
                            signature = localIdentity.sign(DeviceIdentity.helloPayload(unsignedReply)),
                        )
                        val data = WireCodec.encode(reply).toByteArray(Charsets.UTF_8)
                        runCatching {
                            udp.send(DatagramPacket(data, data.size, packet.address, discoveryPort))
                        }
                    }
                }
            } catch (_: SocketTimeoutException) {
                // Poll again. A timeout also lets the loop see cancellation.
            } catch (_: IOException) {
                if (activeSession === session) {
                    _state.update { current ->
                        if (current.running) {
                            current.copy(warning = "LAN discovery stopped. Close and reopen the room to try again.")
                        } else {
                            current
                        }
                    }
                }
                break
            }
        }
    }

    private suspend fun expiryLoop(session: Session) {
        while (currentCoroutineContext().isActive && activeSession === session) {
            delay(PEER_EXPIRY_POLL_MS)
            val now = clock()
            val cutoff = now - Protocol.PEER_TIMEOUT_MS
            val expired = discovered.entries.removeIf { it.value.lastSeenAt < cutoff }
            if (expired) refreshState(session)
            synchronized(fileLock) {
                incomingFiles.entries.removeIf { now - it.value.createdAt > INCOMPLETE_FILE_TIMEOUT_MS }
            }
        }
    }

    private fun refreshState(session: Session? = activeSession) {
        if (session == null || activeSession !== session) return
        val linkedIds = connections.keys.toSet()
        val linked = connections.values
            .map { PeerDevice(it.deviceId, it.displayName, it.host, it.tcpPort, PeerStatus.LINKED, it.verifyCode) }
            .sortedWith(compareBy({ it.displayName.lowercase() }, { it.deviceId }))
        val now = clock()
        val found = discovered.values
            .filter {
                it.deviceId !in linkedIds &&
                    it.deviceId != localDeviceId &&
                    now - it.lastSeenAt <= Protocol.PEER_TIMEOUT_MS
            }
            .map { PeerDevice(it.deviceId, it.displayName, it.host, it.tcpPort, PeerStatus.FOUND, it.verifyCode) }
            .sortedWith(compareBy({ it.displayName.lowercase() }, { it.deviceId }))

        _state.update { current ->
            if (current.running && activeSession === session) {
                current.copy(connected = linked, found = found)
            } else {
                current
            }
        }
    }

    private fun localAddresses(): List<String> =
        runCatching {
            NetworkInterface.getNetworkInterfaces()?.toList().orEmpty()
                .filter { it.isUp && !it.isLoopback }
                .flatMap { it.inetAddresses.toList() }
                .filterIsInstance<Inet4Address>()
                .filter { !it.isLoopbackAddress && !it.isLinkLocalAddress }
                .mapNotNull { it.hostAddress }
                .distinct()
        }.getOrDefault(emptyList())

    /** Reads one line but never buffers more than [maxChars] characters. */
    private fun readBoundedLine(reader: BufferedReader, maxChars: Int): String? {
        val out = StringBuilder()
        while (true) {
            val value = reader.read()
            if (value == -1) return if (out.isEmpty()) null else out.toString()
            val char = value.toChar()
            if (char == '\n') return out.toString()
            if (char == '\r') continue
            if (out.length >= maxChars) return null
            out.append(char)
        }
    }

    private fun writeLine(writer: BufferedWriter, frame: WireFrame) {
        writer.write(WireCodec.encode(frame))
        writer.write("\n")
        writer.flush()
    }

    companion object {
        private const val CONNECT_TIMEOUT_MS = 4_000
        private const val PEER_EXPIRY_POLL_MS = 1_000L
        private const val MAX_SEEN_MESSAGE_IDS = 4096
        private const val MAX_INCOMING_FILES = 1
        private const val INCOMPLETE_FILE_TIMEOUT_MS = 60_000L
    }
}

/** IPv4 broadcast targets for the current interfaces. */
fun localBroadcastTargets(): List<InetAddress> {
    val targets = LinkedHashSet<InetAddress>()
    runCatching { targets += InetAddress.getByName("255.255.255.255") }
    runCatching {
        NetworkInterface.getNetworkInterfaces()?.toList().orEmpty()
            .filter { it.isUp && !it.isLoopback }
            .flatMap { it.interfaceAddresses }
            .mapNotNull { it.broadcast }
            .filterIsInstance<Inet4Address>()
            .forEach { targets += it }
    }
    return targets.toList()
}
