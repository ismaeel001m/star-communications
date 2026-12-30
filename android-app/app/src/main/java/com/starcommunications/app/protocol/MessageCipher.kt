package com.starcommunications.app.protocol

import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.nio.ByteBuffer
import java.security.GeneralSecurityException
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * End-to-end message encryption for STAR rooms.
 *
 * The 256-bit AES key comes from the room key with PBKDF2-HMAC-SHA256 and
 * 100,000 iterations. The room tag is the salt. Every message uses a fresh
 * 96-bit random nonce and AES-GCM with a 128-bit tag. The sender display name
 * and message text are inside the ciphertext. The frame id, sender device id,
 * room tag and timestamp are authenticated as additional data, so a change to
 * them makes decryption fail.
 *
 * Limits:
 * - Every device in the room has the same room key and can decrypt and create
 *   messages. Per-device signing keys ([DeviceIdentity]) stop a device from
 *   using another device id, but do not keep message content from room members.
 * - Discovery, the link handshake and message metadata are not encrypted.
 * - The room key is a shared secret. There is no forward secrecy.
 */
object MessageCipher {
    private const val KEY_ALGORITHM = "AES"
    private const val TRANSFORMATION = "AES/GCM/NoPadding"
    private const val KDF_ALGORITHM = "PBKDF2WithHmacSHA256"
    private const val KEY_BITS = 256
    private const val ITERATIONS = 100_000
    private const val SALT_PREFIX = "STAR-COMMS/ROOM/KEY/1:"
    private const val NONCE_BYTES = 12
    private const val TAG_BITS = 128
    private const val MAX_NAME_BYTES = Protocol.MAX_NAME_CHARS * 4
    private const val MAX_TEXT_BYTES = Protocol.MAX_MESSAGE_CHARS * 4
    private const val MAX_ENCRYPTED_BYTES = 10 * 1024

    private val random = SecureRandom()

    data class Sealed(val nonce: String, val ciphertext: String)

    data class Opened(val fromName: String, val text: String)

    fun deriveKey(roomCode: String): SecretKeySpec {
        val normalized = RoomRules.normalizeRoomCode(roomCode)
        val salt = (SALT_PREFIX + RoomRules.roomTag(normalized)).toByteArray(Charsets.UTF_8)
        val spec = PBEKeySpec(normalized.toCharArray(), salt, ITERATIONS, KEY_BITS)
        try {
            val keyBytes = SecretKeyFactory.getInstance(KDF_ALGORITHM)
                .generateSecret(spec)
                .encoded
            return SecretKeySpec(keyBytes, KEY_ALGORITHM)
        } catch (error: GeneralSecurityException) {
            throw IllegalStateException("Room message encryption is not available.", error)
        } finally {
            spec.clearPassword()
        }
    }

    /** Authenticated metadata for one message frame. */
    fun messageAad(id: String, fromId: String, roomTag: String, sentAt: Long): ByteArray {
        val out = ByteArrayOutputStream()
        DataOutputStream(out).use { data ->
            data.writeUTF("STAR/MSG/AAD/1")
            data.writeUTF(id)
            data.writeUTF(fromId)
            data.writeUTF(roomTag)
            data.writeLong(sentAt)
        }
        return out.toByteArray()
    }

    fun seal(
        key: SecretKeySpec,
        id: String,
        fromId: String,
        roomTag: String,
        sentAt: Long,
        fromName: String,
        text: String,
    ): Sealed? =
        try {
            val nonce = ByteArray(NONCE_BYTES).also { random.nextBytes(it) }
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(TAG_BITS, nonce))
            cipher.updateAAD(messageAad(id, fromId, roomTag, sentAt))
            val encrypted = cipher.doFinal(pack(fromName, text))
            Sealed(
                nonce = Base64.getUrlEncoder().withoutPadding().encodeToString(nonce),
                ciphertext = Base64.getUrlEncoder().withoutPadding().encodeToString(encrypted),
            )
        } catch (_: GeneralSecurityException) {
            null
        } catch (_: IllegalArgumentException) {
            null
        }

    /** Returns null when the frame is malformed, altered, or sealed with another key. */
    fun open(
        key: SecretKeySpec,
        id: String,
        fromId: String,
        roomTag: String,
        sentAt: Long,
        nonce: String,
        ciphertext: String,
    ): Opened? {
        return try {
            val nonceBytes = Base64.getUrlDecoder().decode(nonce)
            if (nonceBytes.size != NONCE_BYTES) return null
            val encrypted = Base64.getUrlDecoder().decode(ciphertext)
            if (encrypted.size < TAG_BITS / 8 || encrypted.size > MAX_ENCRYPTED_BYTES) return null
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(TAG_BITS, nonceBytes))
            cipher.updateAAD(messageAad(id, fromId, roomTag, sentAt))
            unpack(cipher.doFinal(encrypted))
        } catch (_: GeneralSecurityException) {
            null
        } catch (_: IllegalArgumentException) {
            null
        }
    }

    private fun pack(fromName: String, text: String): ByteArray {
        val nameBytes = fromName.toByteArray(Charsets.UTF_8)
        val textBytes = text.toByteArray(Charsets.UTF_8)
        val buffer = ByteBuffer.allocate(4 + nameBytes.size + 4 + textBytes.size)
        buffer.putInt(nameBytes.size).put(nameBytes)
        buffer.putInt(textBytes.size).put(textBytes)
        return buffer.array()
    }

    private fun unpack(bytes: ByteArray): Opened? {
        val buffer = ByteBuffer.wrap(bytes)
        if (buffer.remaining() < 4) return null
        val nameLength = buffer.int
        if (nameLength < 0 || nameLength > MAX_NAME_BYTES || buffer.remaining() < nameLength + 4) {
            return null
        }
        val nameBytes = ByteArray(nameLength).also { buffer.get(it) }
        val textLength = buffer.int
        if (textLength < 0 || textLength > MAX_TEXT_BYTES || buffer.remaining() != textLength) {
            return null
        }
        val textBytes = ByteArray(textLength).also { buffer.get(it) }
        return Opened(
            fromName = String(nameBytes, Charsets.UTF_8),
            text = String(textBytes, Charsets.UTF_8),
        )
    }
}
