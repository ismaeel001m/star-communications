package com.starcommunications.app.data

import android.content.Context
import com.starcommunications.app.protocol.DeviceIdentity
import com.starcommunications.app.protocol.RoomRules
import java.security.SecureRandom
import java.util.UUID

/** Saves this device's id, display name and last room key. */
class RoomPreferences(context: Context) {
    private val prefs = context.applicationContext
        .getSharedPreferences("star_room", Context.MODE_PRIVATE)

    val deviceIdentity: DeviceIdentity
        get() = synchronized(this) {
            if (_identity == null) {
                _identity = loadOrCreateIdentity()
            }
            _identity!!
        }

    private var _identity: DeviceIdentity? = null

    private fun loadOrCreateIdentity(): DeviceIdentity {
        val storedPrivate = prefs.getString(KEY_IDENTITY_PRIVATE, null)
        val storedPublic = prefs.getString(KEY_IDENTITY_PUBLIC, null)
        val restored = if (storedPrivate != null && storedPublic != null) {
            DeviceIdentity.fromStored(storedPrivate, storedPublic)
        } else {
            null
        }
        val identity = restored ?: DeviceIdentity.generate()
        prefs.edit()
            .putString(KEY_IDENTITY_PRIVATE, identity.encodedPrivateKey())
            .putString(KEY_IDENTITY_PUBLIC, identity.publicKey)
            .apply()
        return identity
    }

    val deviceId: String
        get() = deviceIdentity.deviceId

    var displayName: String
        get() = prefs.getString(KEY_DISPLAY_NAME, null) ?: defaultName().also { value ->
            prefs.edit().putString(KEY_DISPLAY_NAME, value).apply()
        }
        set(value) {
            prefs.edit().putString(KEY_DISPLAY_NAME, value).apply()
        }

    var roomCode: String
        get() = prefs.getString(KEY_ROOM_CODE, null) ?: RoomRules.DEFAULT_ROOM
        set(value) {
            prefs.edit().putString(KEY_ROOM_CODE, value).apply()
        }

    private fun defaultName(): String = "STAR-" + (1000 + SecureRandom().nextInt(9000))

    fun verifiedPeerIds(roomTag: String): Set<String> =
        prefs.getStringSet(verifiedKey(roomTag), emptySet())?.toSet() ?: emptySet()

    fun setPeerVerified(roomTag: String, deviceId: String, verified: Boolean) {
        val current = verifiedPeerIds(roomTag).toMutableSet()
        if (verified) current += deviceId else current -= deviceId
        prefs.edit().putStringSet(verifiedKey(roomTag), current).apply()
    }

    private fun verifiedKey(roomTag: String): String =
        KEY_VERIFIED_PREFIX + roomTag

    companion object {
        private const val KEY_DEVICE_ID = "device_id"
        private const val KEY_DISPLAY_NAME = "display_name"
        private const val KEY_ROOM_CODE = "room_code"
        private const val KEY_IDENTITY_PRIVATE = "identity_private"
        private const val KEY_IDENTITY_PUBLIC = "identity_public"
        private const val KEY_VERIFIED_PREFIX = "verified_"
    }
}
