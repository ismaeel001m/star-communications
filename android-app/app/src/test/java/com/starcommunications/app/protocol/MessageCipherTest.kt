package com.starcommunications.app.protocol

import java.util.Base64
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class MessageCipherTest {
    private val key = MessageCipher.deriveKey("STARLOCAL")
    private val otherKey = MessageCipher.deriveKey("OTHER ROOM")
    private val id = "msg-1"
    private val fromId = "DEV-A"
    private val fromName = "Alice"
    private val roomTag = RoomRules.roomTag("STARLOCAL")
    private val sentAt = 1_700_000_000_123L
    private val text = "Off grid | line 1\nline 2 with é and \uD83D\uDE80"

    private fun sealed() = MessageCipher.seal(key, id, fromId, roomTag, sentAt, fromName, text)!!

    @Test
    fun keyDerivationIsStableAndRoomSpecific() {
        assertEquals("AES", key.algorithm)
        assertEquals(32, key.encoded.size)
        assertEquals(key.encoded.toList(), MessageCipher.deriveKey("  starlocal ").encoded.toList())
        assertFalse(otherKey.encoded.contentEquals(key.encoded))
    }

    @Test
    fun messageRoundTripsWithFreshNonceAndHidesPlaintext() {
        val first = sealed()
        val second = sealed()

        assertFalse(first.ciphertext.contains("Off grid"))
        assertFalse(first.ciphertext.contains("Alice"))
        assertNotEquals(first.nonce, second.nonce)
        assertNotEquals(first.ciphertext, second.ciphertext)

        assertEquals(
            MessageCipher.Opened(fromName, text),
            MessageCipher.open(key, id, fromId, roomTag, sentAt, first.nonce, first.ciphertext),
        )
    }

    @Test
    fun wrongRoomKeyCannotOpen() {
        val sealed = sealed()
        assertNull(
            MessageCipher.open(
                otherKey,
                id,
                fromId,
                roomTag,
                sentAt,
                sealed.nonce,
                sealed.ciphertext,
            ),
        )
    }

    @Test
    fun tamperedMetadataOrCiphertextIsRejected() {
        val sealed = sealed()

        assertNull(
            MessageCipher.open(key, "other-id", fromId, roomTag, sentAt, sealed.nonce, sealed.ciphertext),
        )
        assertNull(
            MessageCipher.open(key, id, "DEV-B", roomTag, sentAt, sealed.nonce, sealed.ciphertext),
        )
        assertNull(
            MessageCipher.open(key, id, fromId, "ffffffffffffffff", sentAt, sealed.nonce, sealed.ciphertext),
        )
        assertNull(
            MessageCipher.open(key, id, fromId, roomTag, sentAt + 1, sealed.nonce, sealed.ciphertext),
        )

        val cipherBytes = Base64.getUrlDecoder().decode(sealed.ciphertext)
        cipherBytes[0] = (cipherBytes[0].toInt() xor 1).toByte()
        val tamperedCiphertext = Base64.getUrlEncoder().withoutPadding().encodeToString(cipherBytes)
        assertNull(
            MessageCipher.open(key, id, fromId, roomTag, sentAt, sealed.nonce, tamperedCiphertext),
        )

        val nonceBytes = Base64.getUrlDecoder().decode(sealed.nonce)
        nonceBytes[0] = (nonceBytes[0].toInt() xor 1).toByte()
        val tamperedNonce = Base64.getUrlEncoder().withoutPadding().encodeToString(nonceBytes)
        assertNull(
            MessageCipher.open(key, id, fromId, roomTag, sentAt, tamperedNonce, sealed.ciphertext),
        )
    }

    @Test
    fun malformedBase64AndNonceAreRejected() {
        val sealed = sealed()
        assertNull(MessageCipher.open(key, id, fromId, roomTag, sentAt, "not-base64**", sealed.ciphertext))
        assertNull(MessageCipher.open(key, id, fromId, roomTag, sentAt, sealed.nonce, "not-base64**"))

        val shortNonce = Base64.getUrlEncoder().withoutPadding().encodeToString(ByteArray(8))
        assertNotNull(sealed)
        assertNull(MessageCipher.open(key, id, fromId, roomTag, sentAt, shortNonce, sealed.ciphertext))
    }
}
