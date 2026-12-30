package com.starcommunications.app

import android.content.Context
import android.net.Uri
import android.net.wifi.WifiManager
import android.os.Build
import android.provider.OpenableColumns
import com.starcommunications.app.data.FileSaver
import com.starcommunications.app.data.MessageStore
import com.starcommunications.app.data.RoomPreferences
import com.starcommunications.app.model.ChatMessage
import com.starcommunications.app.model.FileMessage
import com.starcommunications.app.model.ReceivedFile
import com.starcommunications.app.model.RoomState
import com.starcommunications.app.network.HotspotConnector
import com.starcommunications.app.network.LocalHotspot
import com.starcommunications.app.network.LocalRoomManager
import com.starcommunications.app.protocol.Protocol
import com.starcommunications.app.protocol.RoomHotspot
import com.starcommunications.app.protocol.RoomQr
import com.starcommunications.app.protocol.RoomQrPayload
import com.starcommunications.app.protocol.RoomRules
import java.io.ByteArrayOutputStream
import java.util.Locale
import java.util.UUID
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

data class StarUiState(
    val displayNameDraft: String = "",
    val roomCodeDraft: String = "",
    val activeDisplayName: String = "",
    val activeRoomCode: String = "",
    val activeRoomTag: String = "",
    val localVerifyCode: String = "",
    val verifiedPeerIds: Set<String> = emptySet(),
    val messages: List<ChatMessage> = emptyList(),
    val room: RoomState = RoomState(),
    val setupError: String? = null,
    val localNetworkBlocked: Boolean = false,
    val qrSharePayload: String? = null,
    val qrShareNotice: String? = null,
    val fileNotice: String? = null,
    val sendingFile: Boolean = false,
    val updateVersion: String? = null,
    val loading: Boolean = true,
)

private data class DirectPeer(val host: String, val port: Int, val deviceId: String)

private data class PickedFile(val name: String, val mime: String, val bytes: ByteArray)

/**
 * Owns one open room and all of its runtime state.
 *
 * [RoomService] creates this object and keeps it alive for as long as the
 * foreground service runs, so links, discovery, the QR hotspot and incoming
 * files keep working when the activity and its ViewModel are destroyed. The
 * screen binds to the service and reads [uiState].
 */
class RoomSession(context: Context) {
    private val app = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val prefs = RoomPreferences(app)
    private val store = MessageStore(app)
    private val manager = LocalRoomManager(
        localIdentity = prefs.deviceIdentity,
        scope = scope,
    )
    private val sendMutex = Mutex()
    private val localHotspot = LocalHotspot(app)
    private val hotspotConnector = HotspotConnector(app)
    private var pendingDirect: DirectPeer? = null
    private var multicastLock: WifiManager.MulticastLock? = null

    @Volatile
    private var opening = false
    private var closed = false

    /** Set by the service. Called on the main thread when a room starts opening. */
    @Volatile
    var onForegroundRequested: (() -> Unit)? = null

    /** Set by the service. Called on the main thread for each room state change. */
    @Volatile
    var onRoomUpdate: ((RoomState) -> Unit)? = null

    val isOpenOrOpening: Boolean
        get() = opening || _uiState.value.room.running

    private val _uiState = MutableStateFlow(StarUiState())
    val uiState: StateFlow<StarUiState> = _uiState.asStateFlow()

    init {
        val initialName = prefs.displayName
        val initialCode = prefs.roomCode
            .takeIf { RoomRules.validateRoomCode(it) == null }
            ?: RoomRules.DEFAULT_ROOM
        val initialTag = RoomRules.roomTag(initialCode)

        _uiState.value = StarUiState(
            displayNameDraft = initialName,
            roomCodeDraft = initialCode,
            activeDisplayName = initialName,
            activeRoomCode = initialCode,
            activeRoomTag = initialTag,
            localVerifyCode = prefs.deviceIdentity.verifyCode,
            verifiedPeerIds = prefs.verifiedPeerIds(initialTag),
        )

        scope.launch {
            val loaded = withContext(Dispatchers.IO) { store.listForRoom(initialTag) }
            _uiState.update { current ->
                if (current.activeRoomTag == initialTag) {
                    current.copy(messages = loaded, loading = false)
                } else {
                    current.copy(loading = false)
                }
            }
        }

        scope.launch {
            val latest = withContext(Dispatchers.IO) { UpdateChecker.fetch() } ?: return@launch
            if (UpdateChecker.isNewer(latest, BuildConfig.VERSION_CODE)) {
                _uiState.update { it.copy(updateVersion = latest.versionName) }
            }
        }

        scope.launch {
            manager.state.collect { roomState ->
                _uiState.update { it.copy(room = roomState) }
                onRoomUpdate?.invoke(roomState)
            }
        }

        scope.launch {
            manager.messages.collect { incoming -> handleIncoming(incoming) }
        }

        scope.launch {
            manager.files.collect { incoming -> handleIncomingFile(incoming) }
        }
    }

    fun onDisplayNameChange(value: String) {
        _uiState.update {
            it.copy(displayNameDraft = value.take(24), setupError = null)
        }
    }

    fun onRoomCodeChange(value: String) {
        _uiState.update {
            it.copy(
                roomCodeDraft = value.uppercase(Locale.ROOT).take(24),
                setupError = null,
            )
        }
    }

    fun onLocalNetworkPermissionDenied() {
        _uiState.update {
            it.copy(
                localNetworkBlocked = true,
                setupError = "Local network access is blocked. The room needs it to find and link nearby devices. Allow Nearby devices in system settings, then try again.",
            )
        }
    }

    fun openRoom() {
        val snapshot = _uiState.value
        if (snapshot.room.running || snapshot.loading) return

        val nameError = RoomRules.validateName(snapshot.displayNameDraft)
        val roomError = RoomRules.validateRoomCode(snapshot.roomCodeDraft)
        if (nameError != null || roomError != null) {
            _uiState.update { it.copy(setupError = nameError ?: roomError) }
            return
        }

        val name = RoomRules.normalizeName(snapshot.displayNameDraft)
        val code = RoomRules.normalizeRoomCode(snapshot.roomCodeDraft)
        val tag = RoomRules.roomTag(code)

        _uiState.update {
            it.copy(
                setupError = null,
                localNetworkBlocked = false,
                loading = true,
                displayNameDraft = name,
                roomCodeDraft = code,
            )
        }

        scope.launch {
            val loaded = withContext(Dispatchers.IO) {
                prefs.displayName = name
                prefs.roomCode = code
                store.listForRoom(tag)
            }
            _uiState.update {
                it.copy(
                    activeDisplayName = name,
                    activeRoomCode = code,
                    activeRoomTag = tag,
                    localVerifyCode = prefs.deviceIdentity.verifyCode,
                    verifiedPeerIds = prefs.verifiedPeerIds(tag),
                    messages = loaded,
                    loading = false,
                )
            }
            opening = true
            onForegroundRequested?.invoke()
            try {
                withContext(Dispatchers.IO) {
                    acquireMulticastLock()
                    manager.start(name, code)
                    val target = pendingDirect
                    pendingDirect = null
                    if (target != null && manager.state.value.running && manager.state.value.roomTag == tag) {
                        manager.connectToPeer(target.host, target.port, target.deviceId, "")
                    }
                }
            } finally {
                opening = false
            }
            onRoomUpdate?.invoke(_uiState.value.room)
        }
    }

    private fun parseScannedRoom(raw: String): String? {
        val payload = RoomQr.parsePayload(raw)
        if (payload == null) {
            _uiState.update { it.copy(setupError = "This QR code is not a STAR room code.") }
        }
        return payload?.roomCode
    }

    /** Stages a scanned room key for the permission prompt path. */
    fun stageScannedRoom(raw: String): Boolean {
        val code = parseScannedRoom(raw) ?: return false
        _uiState.update {
            it.copy(
                roomCodeDraft = code,
                setupError = null,
                localNetworkBlocked = false,
            )
        }
        return true
    }

    /** Joins the room in a scanned QR code, switching rooms when one is open. */
    fun joinRoomFromQr(raw: String) {
        val payload = RoomQr.parsePayload(raw)
        if (payload == null) {
            _uiState.update { it.copy(setupError = "This QR code is not a STAR room code.") }
            return
        }
        if (_uiState.value.loading) return

        _uiState.update {
            it.copy(
                roomCodeDraft = payload.roomCode,
                setupError = null,
                localNetworkBlocked = false,
            )
        }

        scope.launch {
            if (_uiState.value.room.running) {
                withContext(Dispatchers.IO) {
                    manager.stop()
                    releaseMulticastLock()
                }
                stopHotspotSharing()
                _uiState.update { it.copy(room = RoomState()) }
            }
            var direct: DirectPeer? = null
            val hotspot = payload.hotspot
            if (hotspot != null && Build.VERSION.SDK_INT >= 29) {
                val result = hotspotConnector.connect(hotspot.ssid, hotspot.passphrase)
                if (!result.connected) {
                    _uiState.update {
                        it.copy(
                            setupError = "Could not join the shared Wi-Fi. Connect both phones to the same Wi-Fi or hotspot, then try again.",
                        )
                    }
                    return@launch
                }
                val hostId = payload.hostDeviceId
                val port = payload.hostPort
                val gateway = result.gateway
                if (hostId != null && port != null && gateway != null) {
                    direct = DirectPeer(gateway, port, hostId)
                }
            }
            pendingDirect = direct
            openRoom()
        }
    }

    /** Builds the QR payload and starts a phone hotspot when a room is open. */
    fun prepareQrShare() {
        val snapshot = _uiState.value
        val raw = snapshot.activeRoomCode.ifEmpty { snapshot.roomCodeDraft }
        val error = RoomRules.validateRoomCode(raw)
        if (error != null) {
            _uiState.update { it.copy(setupError = error, qrSharePayload = null) }
            return
        }
        val code = RoomRules.normalizeRoomCode(raw)
        val room = snapshot.room
        val port = room.listeningPort
        fun payloadFor(hotspot: RoomHotspot?): RoomQrPayload = RoomQrPayload(
            roomCode = code,
            hostDeviceId = if (room.running) prefs.deviceId else null,
            hostPort = port,
            hotspot = hotspot,
        )
        _uiState.update {
            it.copy(
                setupError = null,
                qrSharePayload = RoomQr.payload(payloadFor(null)),
                qrShareNotice = null,
            )
        }
        if (!room.running) return
        if (Build.VERSION.SDK_INT < 29) {
            _uiState.update {
                it.copy(qrShareNotice = "Both phones must use the same Wi-Fi or hotspot.")
            }
            return
        }
        localHotspot.start { credentials ->
            val current = _uiState.value
            if (!current.room.running || current.activeRoomCode != code) return@start
            val hotspot = credentials?.let { RoomHotspot(it.ssid, it.passphrase) }
            _uiState.update {
                it.copy(
                    qrSharePayload = RoomQr.payload(payloadFor(hotspot)),
                    qrShareNotice = if (credentials == null) {
                        "Could not start a direct phone hotspot. Connect both phones to the same Wi-Fi or hotspot."
                    } else {
                        "Scan this code on the other phone. It will join this phone's Wi-Fi and room."
                    },
                )
            }
        }
    }

    fun dismissQrShare() {
        _uiState.update { it.copy(qrSharePayload = null, qrShareNotice = null) }
    }

    fun closeRoom() {
        scope.launch {
            withContext(Dispatchers.IO) {
                manager.stop()
                releaseMulticastLock()
            }
            stopHotspotSharing()
            onRoomUpdate?.invoke(_uiState.value.room)
        }
    }

    private fun stopHotspotSharing() {
        pendingDirect = null
        hotspotConnector.release()
        localHotspot.stop()
        _uiState.update { it.copy(qrSharePayload = null, qrShareNotice = null) }
    }

    fun sendMessage(raw: String) {
        val snapshot = _uiState.value
        val text = RoomRules.normalizeMessage(raw)
        if (text.isEmpty() || snapshot.activeRoomTag.isEmpty()) return

        val message = ChatMessage(
            id = UUID.randomUUID().toString(),
            roomTag = snapshot.activeRoomTag,
            senderId = prefs.deviceId,
            senderName = snapshot.activeDisplayName.ifEmpty { prefs.displayName },
            text = text,
            sentAt = System.currentTimeMillis(),
            isMine = true,
            sentTo = 0,
        )

        // Show the message at once. Then save it and hand it to open links.
        _uiState.update { it.copy(messages = it.messages + message) }

        scope.launch {
            sendMutex.withLock {
                val sentTo = withContext(Dispatchers.IO) {
                    if (!store.insert(message)) return@withContext -1
                    val count = if (manager.state.value.running) manager.broadcast(message) else 0
                    if (count > 0) store.updateSentTo(message.id, count)
                    count
                }
                _uiState.update { state ->
                    if (sentTo >= 0) {
                        state.copy(
                            messages = state.messages.map { existing ->
                                if (existing.id == message.id) existing.copy(sentTo = sentTo) else existing
                            },
                        )
                    } else {
                        state.copy(messages = state.messages.filterNot { it.id == message.id })
                    }
                }
            }
        }
    }

    fun setPeerVerified(deviceId: String, verified: Boolean) {
        val snapshot = _uiState.value
        val tag = snapshot.activeRoomTag
        if (tag.isEmpty() || deviceId.isEmpty()) return
        prefs.setPeerVerified(tag, deviceId, verified)
        _uiState.update { state ->
            if (state.activeRoomTag != tag) {
                state
            } else {
                val updated = state.verifiedPeerIds.toMutableSet()
                if (verified) updated += deviceId else updated -= deviceId
                state.copy(verifiedPeerIds = updated)
            }
        }
    }

    fun clearHistory() {
        val tag = _uiState.value.activeRoomTag
        if (tag.isEmpty()) return
        scope.launch {
            withContext(Dispatchers.IO) { store.clearRoom(tag) }
            _uiState.update { state ->
                if (state.activeRoomTag == tag) state.copy(messages = emptyList()) else state
            }
        }
    }

    /** Reads a picked file and sends it to every linked device, one at a time. */
    fun sendFile(uri: Uri) {
        val snapshot = _uiState.value
        if (snapshot.activeRoomTag.isEmpty() || !snapshot.room.running) {
            _uiState.update { it.copy(fileNotice = "Open a room before sending a file.") }
            return
        }
        if (snapshot.sendingFile) {
            _uiState.update { it.copy(fileNotice = "Wait for the current file to finish sending.") }
            return
        }
        _uiState.update { it.copy(fileNotice = "Sending file...", sendingFile = true) }
        scope.launch {
            try {
                val picked = withContext(Dispatchers.IO) { readPickedFile(uri) }
                if (picked == null) {
                    _uiState.update { it.copy(fileNotice = "Could not read that file. The limit is 5 MB.") }
                    return@launch
                }
                val name = RoomRules.normalizeFileName(picked.name)
                val mime = RoomRules.normalizeMime(picked.mime)
                val message = ChatMessage(
                    id = UUID.randomUUID().toString(),
                    roomTag = snapshot.activeRoomTag,
                    senderId = prefs.deviceId,
                    senderName = snapshot.activeDisplayName.ifEmpty { prefs.displayName },
                    text = FileMessage.encode(name, mime, picked.bytes.size.toLong()),
                    sentAt = System.currentTimeMillis(),
                    isMine = true,
                    sentTo = 0,
                )
                val inserted = withContext(Dispatchers.IO) { store.insert(message) }
                if (!inserted) {
                    _uiState.update { it.copy(fileNotice = "Could not save the file message.") }
                    return@launch
                }
                _uiState.update { state -> state.copy(messages = state.messages + message) }
                val sentTo = withContext(Dispatchers.IO) {
                    manager.broadcastFile(message, name, mime, picked.bytes)
                }
                if (sentTo > 0) {
                    withContext(Dispatchers.IO) { store.updateSentTo(message.id, sentTo) }
                }
                _uiState.update { state ->
                    state.copy(
                        messages = state.messages.map { existing ->
                            if (existing.id == message.id) existing.copy(sentTo = sentTo) else existing
                        },
                        fileNotice = if (sentTo == 0) "No linked device received the file." else null,
                    )
                }
            } finally {
                _uiState.update { it.copy(sendingFile = false) }
            }
        }
    }

    private fun readPickedFile(uri: Uri): PickedFile? =
        try {
            val resolver = app.contentResolver
            var name = "star-file"
            var mime = resolver.getType(uri) ?: "application/octet-stream"
            resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (index >= 0) cursor.getString(index)?.let { name = it }
                }
            }
            val bytes = resolver.openInputStream(uri)?.use { input ->
                val out = ByteArrayOutputStream()
                val buffer = ByteArray(8192)
                var total = 0
                while (true) {
                    val read = input.read(buffer)
                    if (read <= 0) break
                    total += read
                    if (total > Protocol.MAX_FILE_BYTES) return@use null
                    out.write(buffer, 0, read)
                }
                val result = out.toByteArray()
                if (result.isEmpty()) return@use null
                result
            }
            if (bytes == null) null else PickedFile(name, mime, bytes)
        } catch (_: Exception) {
            null
        }

    private suspend fun handleIncomingFile(incoming: ReceivedFile) {
        val saved = withContext(Dispatchers.IO) {
            FileSaver.save(app, incoming.name, incoming.mime, incoming.bytes)
        }
        val message = ChatMessage(
            id = incoming.fileId,
            roomTag = incoming.roomTag,
            senderId = incoming.fromId,
            senderName = incoming.fromName,
            text = FileMessage.encode(incoming.name, incoming.mime, incoming.bytes.size.toLong()),
            sentAt = incoming.sentAt,
            isMine = false,
            sentTo = 0,
        )
        val inserted = withContext(Dispatchers.IO) { store.insert(message) }
        if (!saved) {
            _uiState.update {
                it.copy(fileNotice = "Received ${incoming.name}, but could not save it to Downloads.")
            }
        }
        if (!inserted) return
        _uiState.update { state ->
            if (state.activeRoomTag == incoming.roomTag) {
                state.copy(messages = state.messages + message)
            } else {
                state
            }
        }
    }

    private suspend fun handleIncoming(incoming: ChatMessage) {
        val inserted = withContext(Dispatchers.IO) { store.insert(incoming) }
        if (!inserted) return
        _uiState.update { state ->
            if (state.activeRoomTag == incoming.roomTag) {
                state.copy(messages = state.messages + incoming)
            } else {
                state
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun acquireMulticastLock() {
        if (multicastLock?.isHeld == true) return
        val wifi = app.getSystemService(Context.WIFI_SERVICE) as? WifiManager ?: return
        runCatching {
            val lock = wifi.createMulticastLock("star-local-room").apply {
                setReferenceCounted(false)
            }
            lock.acquire()
            multicastLock = lock
        }
    }

    private fun releaseMulticastLock() {
        runCatching { multicastLock?.release() }
        multicastLock = null
    }

    /** Stops everything and releases the database. Called when the service dies. */
    fun shutdown() {
        if (closed) return
        closed = true
        onForegroundRequested = null
        onRoomUpdate = null
        manager.stop()
        releaseMulticastLock()
        pendingDirect = null
        hotspotConnector.release()
        localHotspot.stop()
        scope.cancel()
        runCatching { store.close() }
    }
}
