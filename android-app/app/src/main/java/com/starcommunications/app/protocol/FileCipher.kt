package com.starcommunications.app.protocol

import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.security.GeneralSecurityException
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Chunk encryption for room file transfers.
 *
 * Each chunk is sealed with AES-256-GCM under the room message key, with a
 * fresh random 96-bit nonce. The AAD binds the file id, chunk index, sender
 * id, room tag and timestamp, so chunks cannot be moved, reordered or mixed
 * between files.
 */
object FileCipher {
    private const val TRANSFORMATION = "AES/GCM/NoPadding"
    private const val NONCE_BYTES = 12
    private const val TAG_BITS = 128
    private const val TAG_BYTES = TAG_BITS / 8
    private const val MAX_SEALED_BYTES = Protocol.MAX_FILE_CHUNK_BYTES + TAG_BYTES

    private val random = java.security.SecureRandom()

    data class Sealed(val nonce: String, val ciphertext: String)

    fun seal(
        key: SecretKeySpec,
        fileId: String,
        index: Int,
        fromId: String,
        roomTag: String,
        sentAt: Long,
        data: ByteArray,
    ): Sealed? =
        try {
            if (data.size > Protocol.MAX_FILE_CHUNK_BYTES) return null
            val nonce = ByteArray(NONCE_BYTES).also { random.nextBytes(it) }
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(TAG_BITS, nonce))
            cipher.updateAAD(aad(fileId, index, fromId, roomTag, sentAt))
            val encrypted = cipher.doFinal(data)
            Sealed(
                nonce = Base64.getUrlEncoder().withoutPadding().encodeToString(nonce),
                ciphertext = Base64.getUrlEncoder().withoutPadding().encodeToString(encrypted),
            )
        } catch (_: GeneralSecurityException) {
            null
        } catch (_: IllegalArgumentException) {
            null
        }

    fun open(
        key: SecretKeySpec,
        fileId: String,
        index: Int,
        fromId: String,
        roomTag: String,
        sentAt: Long,
        nonce: String,
        ciphertext: String,
    ): ByteArray? =
        try {
            val nonceBytes = Base64.getUrlDecoder().decode(nonce)
            if (nonceBytes.size != NONCE_BYTES) return null
            val encrypted = Base64.getUrlDecoder().decode(ciphertext)
            if (encrypted.size < TAG_BYTES || encrypted.size > MAX_SEALED_BYTES) return null
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(TAG_BITS, nonceBytes))
            cipher.updateAAD(aad(fileId, index, fromId, roomTag, sentAt))
            cipher.doFinal(encrypted)
        } catch (_: GeneralSecurityException) {
            null
        } catch (_: IllegalArgumentException) {
            null
        }

    private fun aad(
        fileId: String,
        index: Int,
        fromId: String,
        roomTag: String,
        sentAt: Long,
    ): ByteArray {
        val out = ByteArrayOutputStream()
        DataOutputStream(out).use { data ->
            data.writeUTF("STAR/FILE/CHUNK/1")
            data.writeUTF(fileId)
            data.writeInt(index)
            data.writeUTF(fromId)
            data.writeUTF(roomTag)
            data.writeLong(sentAt)
        }
        return out.toByteArray()
    }
}
