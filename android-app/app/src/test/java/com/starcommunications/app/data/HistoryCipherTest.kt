package com.starcommunications.app.data

import java.util.Base64
import javax.crypto.spec.SecretKeySpec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class HistoryCipherTest {
    private val key = SecretKeySpec(ByteArray(32) { it.toByte() }, "AES")
    private val otherKey = SecretKeySpec(ByteArray(32) { (it + 1).toByte() }, "AES")
    private val cipher = HistoryCipher { key }
    private val otherCipher = HistoryCipher { otherKey }
    private val id = "msg-1"
    private val roomTag = "0123456789abcdef"
    private val senderId = "D1234567890abcdef1234"
    private val sentAt = 1_700_000_000_123L
    private val text = "Off grid | line 1\nline 2 with é and \uD83D\uDE80"
    private val aad = HistoryCipher.aad("body", id, roomTag, senderId, sentAt)

    @Test
    fun roundTripHidesPlaintextAndUsesFreshNonce() {
        val first = cipher.seal(text, aad)
        val second = cipher.seal(text, aad)
        assertNotNull(first)
        assertNotNull(second)
        assertFalse(first!!.contains("Off grid"))
        assertFalse(first.contains("line 2"))
        assertNotNull(first)
        assertNotNull(second)
        assertNotEquals(first, second)
        assertEquals(text, cipher.open(first, aad))
        assertEquals(text, cipher.open(second!!, aad))
    }

    @Test
    fun wrongKeyCannotOpen() {
        val sealed = cipher.seal(text, aad)!!
        assertNull(otherCipher.open(sealed, aad))
    }

    @Test
    fun changedMetadataOrCiphertextIsRejected() {
        val sealed = cipher.seal(text, aad)!!
        assertNull(cipher.open(sealed, HistoryCipher.aad("name", id, roomTag, senderId, sentAt)))
        assertNull(cipher.open(sealed, HistoryCipher.aad("body", "msg-2", roomTag, senderId, sentAt)))
        assertNull(cipher.open(sealed, HistoryCipher.aad("body", id, "ffffffffffffffff", senderId, sentAt)))
        assertNull(cipher.open(sealed, HistoryCipher.aad("body", id, roomTag, "Dother", sentAt)))
        assertNull(cipher.open(sealed, HistoryCipher.aad("body", id, roomTag, senderId, sentAt + 1)))

        val parts = sealed.removePrefix(HistoryCipher.PREFIX).split(":")
        val encrypted = Base64.getUrlDecoder().decode(parts[1])
        encrypted[0] = (encrypted[0].toInt() xor 1).toByte()
        val tampered = HistoryCipher.PREFIX + parts[0] + ":" +
            Base64.getUrlEncoder().withoutPadding().encodeToString(encrypted)
        assertNull(cipher.open(tampered, aad))
    }

    @Test
    fun malformedAndPlaintextValuesAreRejected() {
        assertNull(cipher.open(text, aad))
        assertNull(cipher.open("", aad))
        assertNull(cipher.open(HistoryCipher.PREFIX + "not-base64**:abc", aad))
        assertNull(cipher.open(HistoryCipher.PREFIX + "abc", aad))
        assertNull(cipher.open(HistoryCipher.PREFIX + "YWJj:YWJj", aad))
    }
}
