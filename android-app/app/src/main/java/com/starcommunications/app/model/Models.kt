package com.starcommunications.app.model

/** One message stored on this device, in one local room. */
data class ChatMessage(
    val id: String,
    val roomTag: String,
    val senderId: String,
    val senderName: String,
    val text: String,
    val sentAt: Long,
    val isMine: Boolean,
    /** Number of open TCP links that accepted the message when it was sent. */
    val sentTo: Int = 0,
)

enum class PeerStatus {
    /** A TCP link is open and handshaken. */
    LINKED,

    /** A discovery announcement was received, but no link is open yet. */
    FOUND,
}

data class PeerDevice(
    val deviceId: String,
    val displayName: String,
    val host: String,
    val tcpPort: Int,
    val status: PeerStatus,
    val verifyCode: String = "",
)

data class FileAttachment(
    val name: String,
    val mime: String,
    val size: Long,
)

/** File markers are stored in the encrypted message body as plain text. */
object FileMessage {
    private const val PREFIX = "\u0001STAR-FILE\u0001"
    private const val SEP = "\u0001"

    fun encode(name: String, mime: String, size: Long): String = PREFIX + name + SEP + mime + SEP + size

    fun decode(text: String): FileAttachment? {
        if (!text.startsWith(PREFIX)) return null
        val parts = text.removePrefix(PREFIX).split(SEP)
        if (parts.size != 3) return null
        val name = parts[0]
        val mime = parts[1]
        val size = parts[2].toLongOrNull() ?: return null
        if (name.isEmpty() || mime.isEmpty() || size < 0) return null
        return FileAttachment(name = name, mime = mime, size = size)
    }
}

/** A complete file received over a room link. */
data class ReceivedFile(
    val fileId: String,
    val roomTag: String,
    val fromId: String,
    val fromName: String,
    val sentAt: Long,
    val name: String,
    val mime: String,
    val bytes: ByteArray,
)

data class RoomState(
    val running: Boolean = false,
    val roomTag: String = "",
    val roomCode: String = "",
    val listeningPort: Int? = null,
    val localAddresses: List<String> = emptyList(),
    val connected: List<PeerDevice> = emptyList(),
    val found: List<PeerDevice> = emptyList(),
    val warning: String? = null,
)
