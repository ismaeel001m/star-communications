package com.starcommunications.app.protocol

import java.security.MessageDigest
import java.util.Base64
import java.util.Locale

/**
 * Constants for the STAR local-network protocol.
 *
 * Discovery uses UDP broadcasts on [DISCOVERY_PORT]. Devices then open TCP
 * links on a port in [TCP_PORT_FIRST]..[TCP_PORT_LAST]. Every frame is one
 * UTF-8 text line. No internet server takes part. Message frames carry an
 * encrypted payload (see [MessageCipher]).
 */
object Protocol {
    const val PREFIX = "STAR/3"

    const val DISCOVERY_PORT = 45891
    const val TCP_PORT_FIRST = 45892
    const val TCP_PORT_LAST = 45910

    const val MAX_FRAME_BYTES = 16 * 1024
    const val MAX_MESSAGE_CHARS = 2000
    const val MAX_NAME_CHARS = 24
    const val MAX_NONCE_CHARS = 64
    const val MAX_CIPHERTEXT_CHARS = 9000
    const val MAX_PUBLIC_KEY_CHARS = 512
    const val MAX_SIGNATURE_CHARS = 512
    const val MAX_FILE_ID_CHARS = 64
    const val MAX_FILE_NAME_CHARS = 128
    const val MAX_FILE_MIME_CHARS = 64
    const val MAX_FILE_CHUNK_BYTES = 4096
    const val MAX_FILE_BYTES = 5 * 1024 * 1024
    const val MAX_FILE_CHUNKS = (MAX_FILE_BYTES + MAX_FILE_CHUNK_BYTES - 1) / MAX_FILE_CHUNK_BYTES
    const val MIN_ROOM_CHARS = 3
    const val MAX_ROOM_CHARS = 24

    const val DISCOVERY_INTERVAL_MS = 2_000L
    const val PEER_TIMEOUT_MS = 8_000L
    const val HANDSHAKE_TIMEOUT_MS = 8_000
    const val SOCKET_IDLE_TIMEOUT_MS = 15_000
    const val HEARTBEAT_INTERVAL_MS = 5_000L
    const val HELLO_REPLY_MIN_INTERVAL_MS = 1_500L
}

sealed interface WireFrame {
    data class Hello(
        val deviceId: String,
        val displayName: String,
        val roomTag: String,
        val tcpPort: Int,
        val publicKey: String,
        val signature: String,
    ) : WireFrame

    data class Welcome(
        val deviceId: String,
        val displayName: String,
        val roomTag: String,
        val publicKey: String,
        val signature: String,
    ) : WireFrame

    /**
     * A sealed room message. The sender name and text are inside [ciphertext],
     * not in the frame. [nonce] and [ciphertext] are Base64url strings from
     * [MessageCipher.seal]. Metadata stays outside so relays can route and
     * deduplicate the frame.
     */
    data class Message(
        val id: String,
        val fromId: String,
        val roomTag: String,
        val sentAt: Long,
        val nonce: String,
        val ciphertext: String,
        val publicKey: String,
        val signature: String,
    ) : WireFrame

    /** One encrypted chunk of a file. Frames are signed by the sender. */
    data class FileChunk(
        val fileId: String,
        val index: Int,
        val total: Int,
        val fromId: String,
        val fromName: String,
        val roomTag: String,
        val sentAt: Long,
        val name: String,
        val mime: String,
        val nonce: String,
        val ciphertext: String,
        val publicKey: String,
        val signature: String,
    ) : WireFrame

    data class Ping(val deviceId: String, val at: Long) : WireFrame

    data class Pong(val deviceId: String, val at: Long) : WireFrame
}

object WireCodec {
    private const val MAX_ID_CHARS = 64
    private const val MAX_TAG_CHARS = 64

    fun encode(frame: WireFrame): String {
        val type: String
        val fields: List<String>
        when (frame) {
            is WireFrame.Hello -> {
                type = "HELLO"
                fields = listOf(
                    frame.deviceId,
                    frame.displayName,
                    frame.roomTag,
                    frame.tcpPort.toString(),
                    frame.publicKey,
                    frame.signature,
                )
            }

            is WireFrame.Welcome -> {
                type = "WELCOME"
                fields = listOf(
                    frame.deviceId,
                    frame.displayName,
                    frame.roomTag,
                    frame.publicKey,
                    frame.signature,
                )
            }

            is WireFrame.Message -> {
                type = "MSG"
                fields = listOf(
                    frame.id,
                    frame.fromId,
                    frame.roomTag,
                    frame.sentAt.toString(),
                    frame.nonce,
                    frame.ciphertext,
                    frame.publicKey,
                    frame.signature,
                )
            }

            is WireFrame.FileChunk -> {
                type = "FILE"
                fields = listOf(
                    frame.fileId,
                    frame.index.toString(),
                    frame.total.toString(),
                    frame.fromId,
                    frame.fromName,
                    frame.roomTag,
                    frame.sentAt.toString(),
                    frame.name,
                    frame.mime,
                    frame.nonce,
                    frame.ciphertext,
                    frame.publicKey,
                    frame.signature,
                )
            }

            is WireFrame.Ping -> {
                type = "PING"
                fields = listOf(frame.deviceId, frame.at.toString())
            }

            is WireFrame.Pong -> {
                type = "PONG"
                fields = listOf(frame.deviceId, frame.at.toString())
            }
        }

        return buildString {
            append(Protocol.PREFIX)
            append('|')
            append(type)
            for (field in fields) {
                append('|')
                append(encodeText(field))
            }
        }
    }

    fun decode(line: String): WireFrame? {
        if (line.isEmpty() || line.length > Protocol.MAX_FRAME_BYTES) return null
        val parts = line.split('|')
        if (parts.size < 2 || parts[0] != Protocol.PREFIX) return null

        val fields = ArrayList<String>(parts.size - 2)
        for (index in 2 until parts.size) {
            fields += decodeText(parts[index]) ?: return null
        }

        return when (parts[1]) {
            "HELLO" -> {
                if (fields.size != 6) return null
                val deviceId = bounded(fields[0], MAX_ID_CHARS) ?: return null
                val displayName = bounded(fields[1], Protocol.MAX_NAME_CHARS) ?: return null
                val roomTag = bounded(fields[2], MAX_TAG_CHARS) ?: return null
                val tcpPort = fields[3].toIntOrNull()?.takeIf { it in 1..65535 } ?: return null
                val publicKey = bounded(fields[4], Protocol.MAX_PUBLIC_KEY_CHARS) ?: return null
                val signature = bounded(fields[5], Protocol.MAX_SIGNATURE_CHARS) ?: return null
                WireFrame.Hello(deviceId, displayName, roomTag, tcpPort, publicKey, signature)
            }

            "WELCOME" -> {
                if (fields.size != 5) return null
                val deviceId = bounded(fields[0], MAX_ID_CHARS) ?: return null
                val displayName = bounded(fields[1], Protocol.MAX_NAME_CHARS) ?: return null
                val roomTag = bounded(fields[2], MAX_TAG_CHARS) ?: return null
                val publicKey = bounded(fields[3], Protocol.MAX_PUBLIC_KEY_CHARS) ?: return null
                val signature = bounded(fields[4], Protocol.MAX_SIGNATURE_CHARS) ?: return null
                WireFrame.Welcome(deviceId, displayName, roomTag, publicKey, signature)
            }

            "MSG" -> {
                if (fields.size != 8) return null
                val id = bounded(fields[0], MAX_ID_CHARS) ?: return null
                val fromId = bounded(fields[1], MAX_ID_CHARS) ?: return null
                val roomTag = bounded(fields[2], MAX_TAG_CHARS) ?: return null
                val sentAt = fields[3].toLongOrNull() ?: return null
                val nonce = bounded(fields[4], Protocol.MAX_NONCE_CHARS) ?: return null
                val ciphertext = bounded(fields[5], Protocol.MAX_CIPHERTEXT_CHARS) ?: return null
                val publicKey = bounded(fields[6], Protocol.MAX_PUBLIC_KEY_CHARS) ?: return null
                val signature = bounded(fields[7], Protocol.MAX_SIGNATURE_CHARS) ?: return null
                WireFrame.Message(id, fromId, roomTag, sentAt, nonce, ciphertext, publicKey, signature)
            }

            "FILE" -> {
                if (fields.size != 13) return null
                val fileId = bounded(fields[0], MAX_ID_CHARS) ?: return null
                val index = fields[1].toIntOrNull() ?: return null
                val total = fields[2].toIntOrNull() ?: return null
                if (total !in 1..Protocol.MAX_FILE_CHUNKS || index !in 0 until total) return null
                val fromId = bounded(fields[3], MAX_ID_CHARS) ?: return null
                val fromName = bounded(fields[4], Protocol.MAX_NAME_CHARS) ?: return null
                val roomTag = bounded(fields[5], MAX_TAG_CHARS) ?: return null
                val sentAt = fields[6].toLongOrNull() ?: return null
                val name = bounded(fields[7], Protocol.MAX_FILE_NAME_CHARS) ?: return null
                val mime = bounded(fields[8], Protocol.MAX_FILE_MIME_CHARS) ?: return null
                val nonce = bounded(fields[9], Protocol.MAX_NONCE_CHARS) ?: return null
                val ciphertext = bounded(fields[10], Protocol.MAX_CIPHERTEXT_CHARS) ?: return null
                val publicKey = bounded(fields[11], Protocol.MAX_PUBLIC_KEY_CHARS) ?: return null
                val signature = bounded(fields[12], Protocol.MAX_SIGNATURE_CHARS) ?: return null
                WireFrame.FileChunk(
                    fileId,
                    index,
                    total,
                    fromId,
                    fromName,
                    roomTag,
                    sentAt,
                    name,
                    mime,
                    nonce,
                    ciphertext,
                    publicKey,
                    signature,
                )
            }

            "PING" -> {
                if (fields.size != 2) return null
                val deviceId = bounded(fields[0], MAX_ID_CHARS) ?: return null
                val at = fields[1].toLongOrNull() ?: return null
                WireFrame.Ping(deviceId, at)
            }

            "PONG" -> {
                if (fields.size != 2) return null
                val deviceId = bounded(fields[0], MAX_ID_CHARS) ?: return null
                val at = fields[1].toLongOrNull() ?: return null
                WireFrame.Pong(deviceId, at)
            }

            else -> null
        }
    }

    private fun encodeText(value: String): String =
        Base64.getUrlEncoder().withoutPadding().encodeToString(value.toByteArray(Charsets.UTF_8))

    private fun decodeText(value: String): String? {
        if (value.isEmpty() || value.length > Protocol.MAX_FRAME_BYTES * 2) return null
        return try {
            String(Base64.getUrlDecoder().decode(value), Charsets.UTF_8)
        } catch (_: IllegalArgumentException) {
            null
        }
    }

    private fun bounded(value: String?, max: Int): String? =
        value?.takeIf { it.isNotEmpty() && it.length <= max }
}

object RoomRules {
    const val DEFAULT_ROOM = "STARLOCAL"

    private val ROOM_PATTERN = Regex("^[A-Z0-9 _-]+$")
    private val WHITESPACE = Regex("\\s+")

    fun normalizeName(raw: String): String =
        raw.filter { !Character.isISOControl(it) }
            .trim()
            .replace(WHITESPACE, " ")
            .take(Protocol.MAX_NAME_CHARS)

    fun normalizeRoomCode(raw: String): String =
        raw.filter { !Character.isISOControl(it) }
            .trim()
            .uppercase(Locale.ROOT)
            .replace(WHITESPACE, " ")

    fun normalizeMessage(raw: String): String =
        raw.replace("\r\n", "\n")
            .replace('\r', '\n')
            .filter { it == '\n' || it == '\t' || !Character.isISOControl(it) }
            .trim()
            .take(Protocol.MAX_MESSAGE_CHARS)

    fun validateName(raw: String): String? =
        if (normalizeName(raw).isEmpty()) "Enter a device name." else null

    fun normalizeFileName(raw: String): String =
        raw.substringAfterLast('/')
            .substringAfterLast('\\')
            .filter { !Character.isISOControl(it) && it !in "\\/:*?\"<>|" }
            .trim()
            .take(Protocol.MAX_FILE_NAME_CHARS)
            .ifEmpty { "star-file" }

    fun normalizeMime(raw: String): String =
        raw.filter { !Character.isISOControl(it) && it != ' ' && it != ';' }
            .trim()
            .take(Protocol.MAX_FILE_MIME_CHARS)
            .ifEmpty { "application/octet-stream" }

    fun validateRoomCode(raw: String): String? {
        val code = normalizeRoomCode(raw)
        return when {
            code.length < Protocol.MIN_ROOM_CHARS ->
                "Room key needs at least ${Protocol.MIN_ROOM_CHARS} characters."

            code.length > Protocol.MAX_ROOM_CHARS ->
                "Room key can have at most ${Protocol.MAX_ROOM_CHARS} characters."

            !ROOM_PATTERN.matches(code) ->
                "Use only A-Z, 0-9, space, - or _."

            else -> null
        }
    }

    /**
     * A short public tag for a room key. It keeps different rooms apart and
     * salts message key derivation. It is not a password hash on its own.
     */
    fun roomTag(roomCode: String): String {
        val normalized = normalizeRoomCode(roomCode)
        val digest = MessageDigest.getInstance("SHA-256")
            .digest("STAR-COMMS/ROOM/1:$normalized".toByteArray(Charsets.UTF_8))
        return buildString(16) {
            for (index in 0 until 8) {
                append((digest[index].toInt() and 0xFF).toString(16).padStart(2, '0'))
            }
        }
    }
}
