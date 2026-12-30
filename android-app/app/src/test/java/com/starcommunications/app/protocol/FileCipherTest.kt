package com.starcommunications.app.protocol

import java.util.Base64
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class FileCipherTest {
    private val key = MessageCipher.deriveKey("STARLOCAL")
    private val otherKey = MessageCipher.deriveKey("OTHER ROOM")
    private val fileId = "file-1"
    private val fromId = "DEV-A"
    private val roomTag = RoomRules.roomTag("STARLOCAL")
    private val sentAt = 1_700_000_000_123L
    private val data = ByteArray(1024) { (it * 31).toByte() }

    private fun sealed() = FileCipher.seal(key, fileId, 0, fromId, roomTag, sentAt, data)!!

    @Test
    fun roundTripHidesDataAndUsesFreshNonce() {
        val first = sealed()
        val second = sealed()
        assertNotNull(first)
        assertNotEquals(first.nonce, second.nonce)
        assertNotEquals(first.ciphertext, second.ciphertext)
        val plainBase64 = java.util.Base64.getUrlEncoder().withoutPadding().encodeToString(data)
        assertNotEquals(plainBase64, first.ciphertext)
        assertArrayEquals(data, FileCipher.open(key, fileId, 0, fromId, roomTag, sentAt, first.nonce, first.ciphertext))
        // Small, exact-chunk and multi-chunk payloads all round trip.
        val sizes = listOf(0, 1, Protocol.MAX_FILE_CHUNK_BYTES - 1, Protocol.MAX_FILE_CHUNK_BYTES)
        for (size in sizes) {
            val chunk = ByteArray(size) { (it * 13 + 5).toByte() }
            val sealed = FileCipher.seal(key, "f-$size", 0, fromId, roomTag, sentAt, chunk)!!
            assertArrayEquals(chunk, FileCipher.open(key, "f-$size", 0, fromId, roomTag, sentAt, sealed.nonce, sealed.ciphertext))
        }
    }

    @Test
    fun wrongKeyAndChangedMetadataAreRejected() {
        val sealed = sealed()
        assertNull(FileCipher.open(otherKey, fileId, 0, fromId, roomTag, sentAt, sealed.nonce, sealed.ciphertext))
        assertNull(FileCipher.open(key, fileId, 1, fromId, roomTag, sentAt, sealed.nonce, sealed.ciphertext))
        assertNull(FileCipher.open(key, "file-2", 0, fromId, roomTag, sentAt, sealed.nonce, sealed.ciphertext))
        assertNull(FileCipher.open(key, fileId, 0, "DEV-B", roomTag, sentAt, sealed.nonce, sealed.ciphertext))
        assertNull(FileCipher.open(key, fileId, 0, fromId, "ffffffffffffffff", sentAt, sealed.nonce, sealed.ciphertext))
        assertNull(FileCipher.open(key, fileId, 0, fromId, roomTag, sentAt + 1, sealed.nonce, sealed.ciphertext))

        val bytes = Base64.getUrlDecoder().decode(sealed.ciphertext)
        bytes[0] = (bytes[0].toInt() xor 1).toByte()
        val tampered = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
        assertNull(FileCipher.open(key, fileId, 0, fromId, roomTag, sentAt, sealed.nonce, tampered))
    }

    @Test
    fun oversizedChunkAndMalformedInputAreRejected() {
        val tooBig = ByteArray(Protocol.MAX_FILE_CHUNK_BYTES + 1)
        assertNull(FileCipher.seal(key, fileId, 0, fromId, roomTag, sentAt, tooBig))
        val sealed = sealed()
        assertNull(FileCipher.open(key, fileId, 0, fromId, roomTag, sentAt, "bad**", sealed.ciphertext))
        assertNull(FileCipher.open(key, fileId, 0, fromId, roomTag, sentAt, sealed.nonce, "bad**"))
        assertNotNull(FileCipher.open(key, fileId, 0, fromId, roomTag, sentAt, sealed.nonce, sealed.ciphertext))
    }
}
