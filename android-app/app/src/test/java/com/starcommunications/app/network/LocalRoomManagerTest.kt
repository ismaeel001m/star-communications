package com.starcommunications.app.network

import com.starcommunications.app.model.ChatMessage
import com.starcommunications.app.model.PeerStatus
import com.starcommunications.app.protocol.DeviceIdentity
import com.starcommunications.app.protocol.MessageCipher
import com.starcommunications.app.protocol.RoomHotspot
import com.starcommunications.app.protocol.RoomQr
import com.starcommunications.app.protocol.RoomQrPayload
import com.starcommunications.app.protocol.RoomRules
import com.starcommunications.app.protocol.WireCodec
import com.starcommunications.app.protocol.WireFrame
import java.io.BufferedReader
import java.io.BufferedWriter
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.ServerSocket
import java.net.Socket
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LocalRoomManagerTest {
    private fun newScope(): CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private fun newManager(id: String, scope: CoroutineScope): LocalRoomManager =
        LocalRoomManager(
            localIdentity = DeviceIdentity.generate(),
            scope = scope,
            ioDispatcher = Dispatchers.IO,
            tcpPortCandidates = listOf(0),
            discoveryEnabled = false,
        )

    private suspend fun awaitLinked(vararg managers: LocalRoomManager) {
        withTimeout(6_000) {
            for (manager in managers) {
                manager.state.first { it.connected.isNotEmpty() }
            }
        }
    }

    private fun message(
        id: String,
        fromId: String,
        fromName: String,
        roomTag: String,
        text: String,
    ): ChatMessage = ChatMessage(
        id = id,
        roomTag = roomTag,
        senderId = fromId,
        senderName = fromName,
        text = text,
        sentAt = 1_700_000_000_000L,
        isMine = true,
    )

    @Test(timeout = 20_000)
    fun twoDevicesLinkAndExchangeMessages() = runBlocking {
        val scopeA = newScope()
        val scopeB = newScope()
        val a = newManager("DEV-A", scopeA)
        val b = newManager("DEV-B", scopeB)
        try {
            a.start("Alice", "STARLOCAL")
            b.start("Bob", "STARLOCAL")
            val aPort = a.state.value.listeningPort!!
            assertTrue(aPort > 0)

            b.connectToPeer("127.0.0.1", aPort, a.localDeviceId, "Alice")
            awaitLinked(a, b)

            val tag = RoomRules.roomTag("STARLOCAL")
            assertEquals(tag, a.state.value.roomTag)
            // Each side sees the other device's name.
            assertEquals("Bob", a.state.value.connected.single().displayName)
            assertEquals(PeerStatus.LINKED, a.state.value.connected.single().status)
            assertEquals("Alice", b.state.value.connected.single().displayName)

            // B sends to A, so A is the device that receives the message.
            val received = async(start = CoroutineStart.UNDISPATCHED) {
                withTimeout(6_000) { a.messages.first() }
            }
            val outgoing = message(
                id = "msg-1",
                fromId = b.localDeviceId,
                fromName = "Bob",
                roomTag = tag,
                text = "hello | off grid\nline 2",
            )

            assertEquals(1, b.broadcast(outgoing))

            val incoming = received.await()
            assertEquals("msg-1", incoming.id)
            assertEquals(outgoing.text, incoming.text)
            assertEquals(b.localDeviceId, incoming.senderId)
            assertEquals("Bob", incoming.senderName)
            assertFalse(incoming.isMine)
        } finally {
            a.stop()
            b.stop()
            scopeA.cancel()
            scopeB.cancel()
        }
    }

    @Test(timeout = 20_000)
    fun differentRoomKeysDoNotLink() = runBlocking {
        val scopeA = newScope()
        val scopeB = newScope()
        val a = newManager("DEV-A", scopeA)
        val b = newManager("DEV-B", scopeB)
        try {
            a.start("Alice", "ROOM-ONE")
            b.start("Bob", "ROOM-TWO")
            val aPort = a.state.value.listeningPort!!

            b.connectToPeer("127.0.0.1", aPort, a.localDeviceId, "Alice")

            val linked = withTimeoutOrNull(1_200) {
                b.state.first { it.connected.isNotEmpty() }
            }
            assertNull(linked)
            assertTrue(a.state.value.connected.isEmpty())
            assertTrue(b.state.value.connected.isEmpty())
            assertNotEquals(RoomRules.roomTag("ROOM-ONE"), RoomRules.roomTag("ROOM-TWO"))
        } finally {
            a.stop()
            b.stop()
            scopeA.cancel()
            scopeB.cancel()
        }
    }

    private class RawPeer(
        val socket: Socket,
        val reader: BufferedReader,
    )

    @Test(timeout = 25_000)
    fun messageRelaysOnceThroughMiddleDevice() = runBlocking {
        val scopeA = newScope()
        val scopeB = newScope()
        val scopeC = newScope()
        val a = newManager("DEV-A", scopeA)
        val b = newManager("DEV-B", scopeB)
        val c = newManager("DEV-C", scopeC)
        try {
            a.start("Alice", "STARLOCAL")
            b.start("Bob", "STARLOCAL")
            c.start("Cara", "STARLOCAL")

            // Topology: A -- B -- C. A and C have no direct link.
            b.connectToPeer("127.0.0.1", a.state.value.listeningPort!!, a.localDeviceId, "Alice")
            awaitLinked(a, b)
            c.connectToPeer("127.0.0.1", b.state.value.listeningPort!!, b.localDeviceId, "Bob")
            awaitLinked(c)
            withTimeout(3_000) { b.state.first { it.connected.size == 2 } }

            val atA = async(start = CoroutineStart.UNDISPATCHED) {
                withTimeout(6_000) { a.messages.first() }
            }
            val atB = async(start = CoroutineStart.UNDISPATCHED) {
                withTimeout(6_000) { b.messages.first() }
            }

            val outgoing = message(
                id = "msg-relay",
                fromId = c.localDeviceId,
                fromName = "Cara",
                roomTag = RoomRules.roomTag("STARLOCAL"),
                text = "passed along the chain",
            )
            assertEquals(1, c.broadcast(outgoing))

            val receivedA = atA.await()
            val receivedB = atB.await()
            assertEquals("msg-relay", receivedA.id)
            assertEquals("msg-relay", receivedB.id)
            assertEquals("passed along the chain", receivedA.text)
            assertEquals(c.localDeviceId, receivedA.senderId)

            // No duplicate copy should reach A within the next half second.
            val duplicate = withTimeoutOrNull(500) { a.messages.first() }
            assertNull(duplicate)
        } finally {
            a.stop()
            b.stop()
            c.stop()
            scopeA.cancel()
            scopeB.cancel()
            scopeC.cancel()
        }
    }

    @Test(timeout = 25_000)
    fun fileTransferArrivesInChunks() = runBlocking {
        val scopeA = newScope()
        val scopeB = newScope()
        val a = newManager("DEV-A", scopeA)
        val b = newManager("DEV-B", scopeB)
        try {
            a.start("Alice", "STARLOCAL")
            b.start("Bob", "STARLOCAL")
            b.connectToPeer("127.0.0.1", a.state.value.listeningPort!!, a.localDeviceId, "Alice")
            awaitLinked(a, b)

            val received = async(start = CoroutineStart.UNDISPATCHED) {
                withTimeout(8_000) { a.files.first() }
            }
            val bytes = ByteArray(9_000) { (it * 7).toByte() }
            val outgoing = ChatMessage(
                id = "file-1",
                roomTag = RoomRules.roomTag("STARLOCAL"),
                senderId = b.localDeviceId,
                senderName = "Bob",
                text = "file",
                sentAt = 1_700_000_000_000L,
                isMine = true,
            )
            assertEquals(1, b.broadcastFile(outgoing, "note.bin", "application/octet-stream", bytes))
            val file = received.await()
            assertEquals("file-1", file.fileId)
            assertEquals("note.bin", file.name)
            assertEquals("application/octet-stream", file.mime)
            assertEquals(b.localDeviceId, file.fromId)
            assertEquals("Bob", file.fromName)
            assertTrue(bytes.contentEquals(file.bytes))
        } finally {
            a.stop()
            b.stop()
            scopeA.cancel()
            scopeB.cancel()
        }
    }

    @Test(timeout = 25_000)
    fun qrHostAndPortLinkDirectlyWithoutDiscovery() = runBlocking {
        val scopeA = newScope()
        val scopeB = newScope()
        val host = newManager("DEV-HOST", scopeA)
        val guest = newManager("DEV-GUEST", scopeB)
        try {
            // Both managers have discovery disabled, so only the QR host and
            // port can link them. This is the path joinRoomFromQr uses.
            host.start("Alice", "STARLOCAL")
            guest.start("Bob", "STARLOCAL")

            val qr = RoomQr.payload(
                RoomQrPayload(
                    roomCode = "STARLOCAL",
                    hostDeviceId = host.localDeviceId,
                    hostPort = host.state.value.listeningPort,
                    hotspot = RoomHotspot("AndroidShare_1234", "secret-pass"),
                ),
            )
            val payload = RoomQr.parsePayload(qr)!!
            assertEquals("STARLOCAL", payload.roomCode)
            assertEquals(host.localDeviceId, payload.hostDeviceId)
            assertEquals(host.state.value.listeningPort, payload.hostPort)
            assertEquals(RoomHotspot("AndroidShare_1234", "secret-pass"), payload.hotspot)

            guest.connectToPeer(
                host = "127.0.0.1",
                port = payload.hostPort!!,
                deviceId = payload.hostDeviceId!!,
                displayName = "",
            )
            awaitLinked(host, guest)
            assertEquals("Bob", host.state.value.connected.single().displayName)
            assertEquals("Alice", guest.state.value.connected.single().displayName)

            // A message also crosses the direct link.
            val atHost = async(start = CoroutineStart.UNDISPATCHED) {
                withTimeout(6_000) { host.messages.first() }
            }
            val outgoing = message(
                id = "qr-direct-1",
                fromId = guest.localDeviceId,
                fromName = "Bob",
                roomTag = RoomRules.roomTag("STARLOCAL"),
                text = "joined by QR",
            )
            assertEquals(1, guest.broadcast(outgoing))
            val received = atHost.await()
            assertEquals("qr-direct-1", received.id)
            assertEquals("joined by QR", received.text)
            assertEquals(guest.localDeviceId, received.senderId)
        } finally {
            host.stop()
            guest.stop()
            scopeA.cancel()
            scopeB.cancel()
        }
    }

    @Test(timeout = 30_000)
    fun fileRelaysThroughMiddleDevice() = runBlocking {
        val scopeA = newScope()
        val scopeB = newScope()
        val scopeC = newScope()
        val a = newManager("DEV-A", scopeA)
        val b = newManager("DEV-B", scopeB)
        val c = newManager("DEV-C", scopeC)
        try {
            a.start("Alice", "STARLOCAL")
            b.start("Bob", "STARLOCAL")
            c.start("Cara", "STARLOCAL")

            // Topology: A -- B -- C. A and C have no direct link.
            b.connectToPeer("127.0.0.1", a.state.value.listeningPort!!, a.localDeviceId, "Alice")
            awaitLinked(a, b)
            c.connectToPeer("127.0.0.1", b.state.value.listeningPort!!, b.localDeviceId, "Bob")
            awaitLinked(c)
            withTimeout(3_000) { b.state.first { it.connected.size == 2 } }

            val atA = async(start = CoroutineStart.UNDISPATCHED) {
                withTimeout(8_000) { a.files.first() }
            }
            val atB = async(start = CoroutineStart.UNDISPATCHED) {
                withTimeout(8_000) { b.files.first() }
            }

            val bytes = ByteArray(9_000) { (it * 11 + 3).toByte() }
            val outgoing = ChatMessage(
                id = "file-relay-1",
                roomTag = RoomRules.roomTag("STARLOCAL"),
                senderId = c.localDeviceId,
                senderName = "Cara",
                text = "file",
                sentAt = 1_700_000_000_000L,
                isMine = true,
            )
            // C has one link (to B). B must relay every chunk to A.
            assertEquals(1, c.broadcastFile(outgoing, "relay.bin", "application/octet-stream", bytes))

            val fileB = atB.await()
            val fileA = atA.await()
            for (file in listOf(fileB, fileA)) {
                assertEquals("file-relay-1", file.fileId)
                assertEquals("relay.bin", file.name)
                assertEquals("application/octet-stream", file.mime)
                assertEquals(c.localDeviceId, file.fromId)
                assertEquals("Cara", file.fromName)
                assertTrue(bytes.contentEquals(file.bytes))
            }

            // The relayed file must not arrive again as a duplicate.
            val duplicate = withTimeoutOrNull(600) { a.files.first() }
            assertNull(duplicate)
        } finally {
            a.stop()
            b.stop()
            c.stop()
            scopeA.cancel()
            scopeB.cancel()
            scopeC.cancel()
        }
    }

    @Test(timeout = 25_000)
    fun messagesAreEncryptedOnWireAndDecryptForRoomDevices() = runBlocking {
        val scope = newScope()
        val manager = newManager("DEV-B", scope)
        val rawIdentity = DeviceIdentity.generate()
        val server = ServerSocket(0)
        server.soTimeout = 8_000
        try {
            manager.start("Bob", "STARLOCAL")

            val rawPeer = async(Dispatchers.IO) {
                val socket = server.accept()
                socket.soTimeout = 8_000
                val reader = BufferedReader(InputStreamReader(socket.getInputStream(), Charsets.UTF_8))
                val writer = BufferedWriter(OutputStreamWriter(socket.getOutputStream(), Charsets.UTF_8))
                val helloLine = reader.readLine() ?: error("No HELLO from the app")
                val hello = WireCodec.decode(helloLine) as? WireFrame.Hello ?: error("Bad HELLO")
                val unsignedWelcome = WireFrame.Welcome(
                    deviceId = rawIdentity.deviceId,
                    displayName = "Alice",
                    roomTag = hello.roomTag,
                    publicKey = rawIdentity.publicKey,
                    signature = "",
                )
                val welcome = WireCodec.encode(
                    unsignedWelcome.copy(
                        signature = rawIdentity.sign(DeviceIdentity.welcomePayload(unsignedWelcome)),
                    ),
                )
                writer.write(welcome)
                writer.write("\n")
                writer.flush()
                RawPeer(socket, reader)
            }

            manager.connectToPeer("127.0.0.1", server.localPort, rawIdentity.deviceId, "Alice")
            withTimeout(6_000) { manager.state.first { it.connected.isNotEmpty() } }
            val peer = rawPeer.await()

            val text = "ZEBRA-SECRET-7391 | line 2"
            val outgoing = message(
                id = "msg-encrypted",
                fromId = manager.localDeviceId,
                fromName = "Bob",
                roomTag = RoomRules.roomTag("STARLOCAL"),
                text = text,
            )
            assertEquals(1, manager.broadcast(outgoing))

            val frameLine = withTimeout(6_000) {
                async(Dispatchers.IO) {
                    var found: String? = null
                    while (found == null) {
                        val line = peer.reader.readLine() ?: error("Link closed before MSG")
                        if (WireCodec.decode(line) is WireFrame.Message) found = line
                    }
                    found
                }.await()
            }
            assertNotNull(frameLine)
            val wireLine = frameLine!!
            assertFalse(wireLine.contains(text))
            assertFalse(wireLine.contains("ZEBRA-SECRET-7391"))

            val frame = WireCodec.decode(wireLine) as WireFrame.Message
            assertEquals(manager.localDeviceId, frame.fromId)
            val key = MessageCipher.deriveKey("STARLOCAL")
            val opened = MessageCipher.open(
                key,
                frame.id,
                frame.fromId,
                frame.roomTag,
                frame.sentAt,
                frame.nonce,
                frame.ciphertext,
            )
            assertNotNull(opened)
            assertEquals("Bob", opened!!.fromName)
            assertEquals(text, opened.text)

            val wrongKeyOpened = MessageCipher.open(
                MessageCipher.deriveKey("WRONGROOM"),
                frame.id,
                frame.fromId,
                frame.roomTag,
                frame.sentAt,
                frame.nonce,
                frame.ciphertext,
            )
            assertNull(wrongKeyOpened)

            peer.socket.close()
        } finally {
            runCatching { server.close() }
            manager.stop()
            scope.cancel()
        }
    }
}
