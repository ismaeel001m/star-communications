package com.starcommunications.app.data

import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.security.GeneralSecurityException
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Encrypts message text and sender display names before they are saved in the
 * local SQLite database.
 *
 * Each value is sealed with AES-256-GCM and a fresh random 96-bit nonce. The
 * AAD binds the value to its message id, room tag, sender id and timestamp,
 * so a value cannot be moved to another row. The key is supplied by
 * [HistoryKeyStore] and stays in Android Keystore.
 *
 * Limits:
 * - Room tag, message id, sender device id, timestamp and flags stay plain
 *   text in the database so rows can be listed and deleted.
 * - The key belongs to this app install on this device. A copied database
 *   file cannot be read without that device key, but root access or a full
 *   device compromise while the app can run can still read history.
 */
class HistoryCipher(private val keyProvider: () -> SecretKey) {

    private val key: SecretKey by lazy(LazyThreadSafetyMode.SYNCHRONIZED) { keyProvider() }

    /** Returns a sealed value, or null when encryption is not available. */
    fun seal(plaintext: String, aad: ByteArray): String? =
        try {
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, key)
            cipher.updateAAD(aad)
            val encrypted = cipher.doFinal(plaintext.toByteArray(Charsets.UTF_8))
            PREFIX + encode(cipher.iv) + SEPARATOR + encode(encrypted)
        } catch (_: GeneralSecurityException) {
            null
        } catch (_: RuntimeException) {
            null
        }

    /** Returns null when the value is malformed, altered or sealed with another key. */
    fun open(sealed: String, aad: ByteArray): String? {
        if (!sealed.startsWith(PREFIX)) return null
        val parts = sealed.substring(PREFIX.length).split(SEPARATOR)
        if (parts.size != 2) return null
        return try {
            val iv = Base64.getUrlDecoder().decode(parts[0])
            if (iv.size < MIN_NONCE_BYTES) return null
            val encrypted = Base64.getUrlDecoder().decode(parts[1])
            if (encrypted.size < TAG_BYTES) return null
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(TAG_BITS, iv))
            cipher.updateAAD(aad)
            String(cipher.doFinal(encrypted), Charsets.UTF_8)
        } catch (_: GeneralSecurityException) {
            null
        } catch (_: RuntimeException) {
            null
        }
    }

    companion object {
        /** Marks a stored value as sealed by this version of [HistoryCipher]. */
        const val PREFIX = "starh1:"

        private const val SEPARATOR = ":"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val TAG_BITS = 128
        private const val TAG_BYTES = TAG_BITS / 8
        private const val MIN_NONCE_BYTES = 12

        private fun encode(bytes: ByteArray): String =
            Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)

        /** Authenticated metadata for one encrypted database field. */
        fun aad(
            field: String,
            id: String,
            roomTag: String,
            senderId: String,
            sentAt: Long,
        ): ByteArray {
            val out = ByteArrayOutputStream()
            DataOutputStream(out).use { data ->
                data.writeUTF("STAR/HISTORY/1")
                data.writeUTF(field)
                data.writeUTF(id)
                data.writeUTF(roomTag)
                data.writeUTF(senderId)
                data.writeLong(sentAt)
            }
            return out.toByteArray()
        }
    }
}
