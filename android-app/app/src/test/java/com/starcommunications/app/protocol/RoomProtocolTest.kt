package com.starcommunications.app.protocol

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RoomProtocolTest {
    @Test
    fun roomKeyNormalizationAndValidation() {
        assertEquals("STAR ROOM", RoomRules.normalizeRoomCode("  star   room "))
        assertNull(RoomRules.validateRoomCode("star room"))
        assertNull(RoomRules.validateRoomCode("A_B-2"))
        assertNotNull(RoomRules.validateRoomCode("ab"))
        assertNotNull(RoomRules.validateRoomCode("bad!key"))
        assertNotNull(RoomRules.validateRoomCode("x".repeat(25)))
    }

    @Test
    fun nameNormalizationRemovesControlCharsAndLimitsLength() {
        assertEquals("STAR DEVICE", RoomRules.normalizeName("  STAR\t  DEVICE \n"))
        assertEquals(Protocol.MAX_NAME_CHARS, RoomRules.normalizeName("x".repeat(40)).length)
        assertEquals("Enter a device name.", RoomRules.validateName("   "))
    }

    @Test
    fun messageNormalizationKeepsNewlinesAndLimitsLength() {
        assertEquals("line 1\nline 2", RoomRules.normalizeMessage("  line 1\r\nline 2  "))
        assertEquals("A\u0000B".filter { !Character.isISOControl(it) }, RoomRules.normalizeMessage("A\u0000B"))
        assertEquals(Protocol.MAX_MESSAGE_CHARS, RoomRules.normalizeMessage("y".repeat(3000)).length)
    }

    @Test
    fun roomTagIsStableAndRoomSpecific() {
        val tag = RoomRules.roomTag("STARLOCAL")
        assertEquals(tag, RoomRules.roomTag("  starlocal "))
        assertNotEquals(tag, RoomRules.roomTag("STARLOCAL2"))
        assertEquals(16, tag.length)
        assertTrue(tag.matches(Regex("[0-9a-f]{16}")))
    }

    @Test
    fun everyFrameTypeRoundTrips() {
        val frames = listOf(
            WireFrame.Hello("device-1", "Alice", "0123456789abcdef", 45892, "AAAA", "BBBB"),
            WireFrame.Welcome("device-2", "Bob", "0123456789abcdef", "AAAA", "BBBB"),
            WireFrame.Message(
                id = "m-1",
                fromId = "device-2",
                roomTag = "0123456789abcdef",
                sentAt = 1_700_000_000_123L,
                nonce = "bm9uY2UtMTIz",
                ciphertext = "Y2lwaGVydGV4dC1ib2R5",
                publicKey = "AAAA",
                signature = "BBBB",
            ),
            WireFrame.FileChunk(
                fileId = "file-1",
                index = 0,
                total = 2,
                fromId = "device-2",
                fromName = "Bob",
                roomTag = "0123456789abcdef",
                sentAt = 1_700_000_000_123L,
                name = "note.txt",
                mime = "text/plain",
                nonce = "bm9uY2UtMTIz",
                ciphertext = "Y2lwaGVydGV4dC1ib2R5",
                publicKey = "AAAA",
                signature = "BBBB",
            ),
            WireFrame.Ping("device-1", 123L),
            WireFrame.Pong("device-2", 123L),
        )

        for (frame in frames) {
            val encoded = WireCodec.encode(frame)
            assertFalse("A frame must stay on one line", encoded.contains('\n'))
            assertEquals(frame, WireCodec.decode(encoded))
        }
    }

    @Test
    fun malformedFramesAreRejected() {
        assertNull(WireCodec.decode(""))
        assertNull(WireCodec.decode("NOPE|PING|device|123"))
        assertNull(WireCodec.decode("STAR/2|UNKNOWN|device"))
        assertNull(WireCodec.decode("STAR/2|PING|not-base64**|123"))

        val ping = WireCodec.encode(WireFrame.Ping("device", 1))
        assertNotNull(WireCodec.decode(ping))
        assertNull(WireCodec.decode(ping.replace(Protocol.PREFIX, "STAR/2")))

        val badPort = WireCodec.encode(WireFrame.Hello("device", "Name", "tag", 70_000, "AAAA", "BBBB"))
        assertNull(WireCodec.decode(badPort))

        val tooLongCiphertext = WireCodec.encode(
            WireFrame.Message(
                "m",
                "from",
                "tag",
                1L,
                "bm9uY2U",
                "z".repeat(Protocol.MAX_CIPHERTEXT_CHARS + 1),
                "AAAA",
                "BBBB",
            ),
        )
        assertNull(WireCodec.decode(tooLongCiphertext))

        val emptyNonce = WireCodec.encode(
            WireFrame.Message("m", "from", "tag", 1L, "", "Y2lwaGVydGV4dA", "AAAA", "BBBB"),
        )
        assertNull(WireCodec.decode(emptyNonce))

        val emptyCiphertext = WireCodec.encode(
            WireFrame.Message("m", "from", "tag", 1L, "bm9uY2U", "", "AAAA", "BBBB"),
        )
        assertNull(WireCodec.decode(emptyCiphertext))
    }
}
