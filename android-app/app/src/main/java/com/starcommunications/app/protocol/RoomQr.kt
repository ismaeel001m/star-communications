package com.starcommunications.app.protocol

import java.util.Base64

data class RoomQrPayload(
    val roomCode: String,
    val hostDeviceId: String? = null,
    val hostPort: Int? = null,
    val hotspot: RoomHotspot? = null,
)

data class RoomHotspot(
    val ssid: String,
    val passphrase: String,
)

/**
 * QR payload that shares one local room key and, when available, the host's
 * direct Wi-Fi hotspot and TCP address so the second phone can connect and
 * open the room with one scan.
 *
 * Version 1 carries only the room key. Version 2 adds optional host fields
 * and hotspot details. Version 2 fields are Base64url encoded so any room key
 * or passphrase is safe inside the QR text.
 */
object RoomQr {
    const val PREFIX = "STAR-ROOM:1:"
    private const val PREFIX_V2 = "STAR-ROOM:2:"
    private const val V2_FIELDS = 5
    private const val MAX_FIELD_CHARS = 64

    fun payload(roomCode: String): String {
        val normalized = RoomRules.normalizeRoomCode(roomCode)
        require(RoomRules.validateRoomCode(normalized) == null) { "Invalid room key" }
        return PREFIX + normalized
    }

    fun payload(payload: RoomQrPayload): String {
        val code = RoomRules.normalizeRoomCode(payload.roomCode)
        require(RoomRules.validateRoomCode(code) == null) { "Invalid room key" }
        val fields = listOf(
            code,
            payload.hostDeviceId.orEmpty(),
            payload.hostPort?.toString().orEmpty(),
            payload.hotspot?.ssid.orEmpty(),
            payload.hotspot?.passphrase.orEmpty(),
        )
        return PREFIX_V2 + fields.joinToString(":") { encode(it) }
    }

    /** Returns the normalized room key, or null when the QR text is not a STAR room. */
    fun parse(raw: String): String? = parsePayload(raw)?.roomCode

    fun parsePayload(raw: String): RoomQrPayload? {
        val text = raw.trim()
        if (text.startsWith(PREFIX)) {
            val code = RoomRules.normalizeRoomCode(text.removePrefix(PREFIX))
            return code.takeIf { RoomRules.validateRoomCode(it) == null }
                ?.let { RoomQrPayload(roomCode = it) }
        }
        if (!text.startsWith(PREFIX_V2)) return null

        val parts = text.removePrefix(PREFIX_V2).split(":")
        if (parts.size != V2_FIELDS) return null
        val fields = ArrayList<String>(V2_FIELDS)
        for (part in parts) {
            val decoded = decode(part) ?: return null
            fields += decoded
        }

        val code = RoomRules.normalizeRoomCode(fields[0])
        if (RoomRules.validateRoomCode(code) != null) return null

        val deviceId = fields[1].ifEmpty { null }
        if (deviceId != null && (deviceId.length > MAX_FIELD_CHARS || deviceId.any { Character.isISOControl(it) })) {
            return null
        }
        val port = if (fields[2].isEmpty()) {
            null
        } else {
            fields[2].toIntOrNull()?.takeIf { it in 1..65535 } ?: return null
        }
        val ssid = fields[3]
        val passphrase = fields[4]
        if (ssid.isEmpty() != passphrase.isEmpty()) return null
        if (ssid.length > MAX_FIELD_CHARS || passphrase.length > MAX_FIELD_CHARS) return null
        if (ssid.any { Character.isISOControl(it) } || passphrase.any { Character.isISOControl(it) }) return null
        val hotspot = if (ssid.isEmpty()) null else RoomHotspot(ssid, passphrase)
        return RoomQrPayload(
            roomCode = code,
            hostDeviceId = deviceId,
            hostPort = port,
            hotspot = hotspot,
        )
    }

    private fun encode(value: String): String =
        Base64.getUrlEncoder().withoutPadding().encodeToString(value.toByteArray(Charsets.UTF_8))

    private fun decode(value: String): String? {
        if (value.length > 2048) return null
        return try {
            String(Base64.getUrlDecoder().decode(value), Charsets.UTF_8)
        } catch (_: IllegalArgumentException) {
            null
        }
    }
}
