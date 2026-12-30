package com.starcommunications.app.protocol

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

class RoomQrTest {
    @Test
    fun payloadRoundTripsAndNormalizesTheRoomKey() {
        assertEquals("STAR-ROOM:1:STARLOCAL", RoomQr.payload("  starlocal  "))
        assertEquals("STAR-ROOM:1:MY ROOM-1", RoomQr.payload("my room-1"))
        assertEquals("STARLOCAL", RoomQr.parse("STAR-ROOM:1:STARLOCAL"))
        assertEquals("MY ROOM-1", RoomQr.parse("  STAR-ROOM:1:my room-1  "))
        assertEquals("STAR_LOCAL", RoomQr.parse("STAR-ROOM:1: star_local "))
    }

    @Test
    fun payloadWithHostAndHotspotRoundTrips() {
        val payload = RoomQrPayload(
            roomCode = "MY ROOM-1",
            hostDeviceId = "D1234567890abcdef1234",
            hostPort = 45892,
            hotspot = RoomHotspot("STAR-1234", "pass word-1"),
        )
        val encoded = RoomQr.payload(payload)
        assertEquals(payload, RoomQr.parsePayload(encoded))
        assertEquals("MY ROOM-1", RoomQr.parse(encoded))

        val plain = RoomQr.payload(RoomQrPayload("STARLOCAL"))
        assertEquals(RoomQrPayload("STARLOCAL"), RoomQr.parsePayload(plain))

        val withHostNoHotspot = RoomQrPayload("STARLOCAL", "D1234567890abcdef1234", 45892)
        assertEquals(withHostNoHotspot, RoomQr.parsePayload(RoomQr.payload(withHostNoHotspot)))
    }

    @Test
    fun malformedV2PayloadIsRejected() {
        val ok = RoomQr.payload(RoomQrPayload("STARLOCAL", hotspot = RoomHotspot("STAR-1", "secret123")))
        assertNull(RoomQr.parsePayload(ok.removePrefix("STAR-ROOM:2:")))
        assertNull(RoomQr.parsePayload("STAR-ROOM:2:abc:def"))
        assertNull(RoomQr.parsePayload("STAR-ROOM:2:!!!!"))
        val fields = ok.removePrefix("STAR-ROOM:2:").split(":")
        assertNull(RoomQr.parsePayload("STAR-ROOM:2:" + fields.take(4).joinToString(":")))
    }

    @Test
    fun invalidQrTextIsRejected() {
        assertNull(RoomQr.parse(""))
        assertNull(RoomQr.parse("STARLOCAL"))
        assertNull(RoomQr.parse("https://example.com/room"))
        assertNull(RoomQr.parse("STAR-ROOM:2:STARLOCAL"))
        assertNull(RoomQr.parse("STAR-ROOM:1:"))
        assertNull(RoomQr.parse("STAR-ROOM:1:ab"))
        assertNull(RoomQr.parse("STAR-ROOM:1:bad!key"))
        assertNull(RoomQr.parse("STAR-ROOM:1:" + "x".repeat(25)))
        assertNull(RoomQr.parse("star-room:1:STARLOCAL"))
    }

    @Test
    fun payloadNeedsAValidRoomKey() {
        assertThrows(IllegalArgumentException::class.java) { RoomQr.payload("ab") }
        assertThrows(IllegalArgumentException::class.java) { RoomQr.payload("bad!key") }
        assertThrows(IllegalArgumentException::class.java) { RoomQr.payload("x".repeat(25)) }
    }
}
