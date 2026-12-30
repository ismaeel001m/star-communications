package com.starcommunications.app.protocol

import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.security.GeneralSecurityException
import java.security.KeyFactory
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.MessageDigest
import java.security.Signature
import java.security.spec.ECGenParameterSpec
import java.security.spec.PKCS8EncodedKeySpec
import java.security.spec.X509EncodedKeySpec
import java.util.Base64
import java.util.Locale

/**
 * Per-device signing identity for STAR rooms.
 *
 * Each device makes one ECDSA P-256 key pair. The device id is a fingerprint
 * of the public key, so another device cannot use this id without the private
 * key. Every HELLO, WELCOME and MSG frame carries the public key and a
 * signature over the frame fields. Receivers check the signature and check
 * that the device id matches the public key.
 *
 * The verify code is a short, human-readable fingerprint of the public key.
 * Two phones show the same code for the same device. Users compare codes to
 * verify a device.
 *
 * Limits:
 * - A device with the room key can make its own identity and pick any display
 *   name. A duplicate display name is flagged in the app, but names are not
 *   unique.
 * - The private key is stored in app-private preferences. It is not hardware
 *   backed and not encrypted at rest.
 * - There is no directory or key transparency. Verification is out of band
 *   (compare the code on both phones).
 */
class DeviceIdentity private constructor(
    private val keyPair: KeyPair,
) {
    /** X.509 public key, Base64url without padding. */
    val publicKey: String = encodePublic(keyPair.public.encoded)

    /** Device id derived from [publicKey]. */
    val deviceId: String = deviceIdFor(publicKey)

    /** Short code shown on both devices for manual comparison. */
    val verifyCode: String = verifyCodeFor(publicKey)

    /** PKCS#8 private key, Base64url without padding. Keep this on the device. */
    fun encodedPrivateKey(): String =
        Base64.getUrlEncoder().withoutPadding().encodeToString(keyPair.private.encoded)

    fun sign(data: ByteArray): String {
        val signer = Signature.getInstance(SIGNATURE_ALGORITHM)
        signer.initSign(keyPair.private)
        signer.update(data)
        return Base64.getUrlEncoder().withoutPadding().encodeToString(signer.sign())
    }

    companion object {
        private const val KEY_ALGORITHM = "EC"
        private const val CURVE = "secp256r1"
        private const val SIGNATURE_ALGORITHM = "SHA256withECDSA"
        private const val DEVICE_ID_PREFIX = "D"
        private const val DEVICE_ID_HEX_CHARS = 20
        private const val VERIFY_CODE_HEX_CHARS = 12

        /** Makes a new random identity. */
        fun generate(): DeviceIdentity {
            val generator = KeyPairGenerator.getInstance(KEY_ALGORITHM)
            generator.initialize(ECGenParameterSpec(CURVE))
            return DeviceIdentity(generator.generateKeyPair())
        }

        /**
         * Restores a saved identity. Returns null when the saved keys are
         * missing, malformed, or do not belong together.
         */
        fun fromStored(privateKey: String, publicKey: String): DeviceIdentity? =
            try {
                val privateBytes = Base64.getUrlDecoder().decode(privateKey)
                val publicBytes = Base64.getUrlDecoder().decode(publicKey)
                val factory = KeyFactory.getInstance(KEY_ALGORITHM)
                val private = factory.generatePrivate(PKCS8EncodedKeySpec(privateBytes))
                val public = factory.generatePublic(X509EncodedKeySpec(publicBytes))
                val identity = DeviceIdentity(KeyPair(public, private))
                if (identity.encodedPrivateKey() != privateKey ||
                    identity.publicKey != publicKey ||
                    !verifySignature(publicKey, CHECK_BYTES, identity.sign(CHECK_BYTES))
                ) {
                    null
                } else {
                    identity
                }
            } catch (_: GeneralSecurityException) {
                null
            } catch (_: IllegalArgumentException) {
                null
            }

        private val CHECK_BYTES = "STAR-COMMS/IDENTITY/CHECK/1".toByteArray(Charsets.UTF_8)

        /** Device id for a Base64url X.509 public key. */
        fun deviceIdFor(publicKey: String): String {
            val digest = sha256("STAR-COMMS/DEVICE/1:$publicKey")
            return DEVICE_ID_PREFIX + hex(digest).take(DEVICE_ID_HEX_CHARS)
        }

        /** Short code (XXXX-XXXX-XXXX) for a Base64url X.509 public key. */
        fun verifyCodeFor(publicKey: String): String {
            val digest = hex(sha256("STAR-COMMS/VERIFY/1:$publicKey")).uppercase(Locale.ROOT)
            return buildString(VERIFY_CODE_HEX_CHARS + 2) {
                append(digest, 0, 4)
                append('-')
                append(digest, 4, 8)
                append('-')
                append(digest, 8, VERIFY_CODE_HEX_CHARS)
            }
        }

        /** True when [signature] is a valid signature of [data] by [publicKey]. */
        fun verifySignature(publicKey: String, data: ByteArray, signature: String): Boolean =
            try {
                val publicBytes = Base64.getUrlDecoder().decode(publicKey)
                val signatureBytes = Base64.getUrlDecoder().decode(signature)
                val key = KeyFactory.getInstance(KEY_ALGORITHM)
                    .generatePublic(X509EncodedKeySpec(publicBytes))
                val verifier = Signature.getInstance(SIGNATURE_ALGORITHM)
                verifier.initVerify(key)
                verifier.update(data)
                verifier.verify(signatureBytes)
            } catch (_: GeneralSecurityException) {
                false
            } catch (_: IllegalArgumentException) {
                false
            }

        /** Checks the key format, the id-to-key binding and the signature. */
        fun verifyHello(frame: WireFrame.Hello): Boolean =
            frame.deviceId == deviceIdFor(frame.publicKey) &&
                verifySignature(frame.publicKey, helloPayload(frame), frame.signature)

        fun verifyWelcome(frame: WireFrame.Welcome): Boolean =
            frame.deviceId == deviceIdFor(frame.publicKey) &&
                verifySignature(frame.publicKey, welcomePayload(frame), frame.signature)

        fun verifyMessage(frame: WireFrame.Message): Boolean =
            frame.fromId == deviceIdFor(frame.publicKey) &&
                verifySignature(frame.publicKey, messagePayload(frame), frame.signature)

        fun verifyFileChunk(frame: WireFrame.FileChunk): Boolean =
            frame.fromId == deviceIdFor(frame.publicKey) &&
                verifySignature(frame.publicKey, fileChunkPayload(frame), frame.signature)

        fun helloPayload(frame: WireFrame.Hello): ByteArray =
            payload("STAR/HELLO/SIG/1") {
                writeUTF(frame.deviceId)
                writeUTF(frame.displayName)
                writeUTF(frame.roomTag)
                writeInt(frame.tcpPort)
            }

        fun welcomePayload(frame: WireFrame.Welcome): ByteArray =
            payload("STAR/WELCOME/SIG/1") {
                writeUTF(frame.deviceId)
                writeUTF(frame.displayName)
                writeUTF(frame.roomTag)
            }

        fun messagePayload(frame: WireFrame.Message): ByteArray =
            payload("STAR/MSG/SIG/1") {
                writeUTF(frame.id)
                writeUTF(frame.fromId)
                writeUTF(frame.roomTag)
                writeLong(frame.sentAt)
                writeUTF(frame.nonce)
                writeUTF(frame.ciphertext)
            }

        fun fileChunkPayload(frame: WireFrame.FileChunk): ByteArray =
            payload("STAR/FILE/SIG/1") {
                writeUTF(frame.fileId)
                writeInt(frame.index)
                writeInt(frame.total)
                writeUTF(frame.fromId)
                writeUTF(frame.fromName)
                writeUTF(frame.roomTag)
                writeLong(frame.sentAt)
                writeUTF(frame.name)
                writeUTF(frame.mime)
                writeUTF(frame.nonce)
                writeUTF(frame.ciphertext)
            }

        private fun payload(domain: String, body: DataOutputStream.() -> Unit): ByteArray {
            val out = ByteArrayOutputStream()
            DataOutputStream(out).use { data ->
                data.writeUTF(domain)
                data.body()
            }
            return out.toByteArray()
        }

        private fun encodePublic(bytes: ByteArray): String =
            Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)

        private fun sha256(text: String): ByteArray =
            MessageDigest.getInstance("SHA-256").digest(text.toByteArray(Charsets.UTF_8))

        private fun hex(bytes: ByteArray): String = buildString(bytes.size * 2) {
            for (byte in bytes) {
                append((byte.toInt() and 0xFF).toString(16).padStart(2, '0'))
            }
        }
    }
}
