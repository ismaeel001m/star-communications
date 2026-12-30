package com.starcommunications.app.network

import android.content.Context
import android.net.wifi.WifiConfiguration
import android.net.wifi.WifiManager
import android.os.Handler
import android.os.Looper
import java.util.concurrent.atomic.AtomicBoolean

data class HotspotCredentials(val ssid: String, val passphrase: String)

/**
 * Starts a local-only Wi-Fi hotspot on this phone for direct room sharing.
 * The hotspot has no internet. It stays open until [stop] is called.
 */
class LocalHotspot(context: Context) {
    private val wifi = context.applicationContext.getSystemService(WifiManager::class.java)
    private val mainHandler = Handler(Looper.getMainLooper())
    private var reservation: WifiManager.LocalOnlyHotspotReservation? = null

    fun start(onReady: (HotspotCredentials?) -> Unit) {
        val existing = credentialsOf(reservation?.wifiConfiguration)
        if (reservation != null && existing != null) {
            mainHandler.post { onReady(existing) }
            return
        }
        val manager = wifi
        if (manager == null) {
            mainHandler.post { onReady(null) }
            return
        }
        val done = AtomicBoolean(false)
        fun finish(value: HotspotCredentials?) {
            if (done.compareAndSet(false, true)) mainHandler.post { onReady(value) }
        }

        val callback = object : WifiManager.LocalOnlyHotspotCallback() {
            override fun onStarted(newReservation: WifiManager.LocalOnlyHotspotReservation) {
                val previous = reservation
                reservation = newReservation
                if (previous != null && previous !== newReservation) {
                    runCatching { previous.close() }
                }
                finish(credentialsOf(newReservation.wifiConfiguration))
            }

            override fun onFailed(reason: Int) {
                finish(null)
            }

            override fun onStopped() {
                finish(null)
            }
        }
        try {
            manager.startLocalOnlyHotspot(callback, mainHandler)
        } catch (_: SecurityException) {
            finish(null)
        } catch (_: RuntimeException) {
            finish(null)
        }
    }

    fun stop() {
        val current = reservation
        reservation = null
        if (current != null) runCatching { current.close() }
    }

    private fun credentialsOf(config: WifiConfiguration?): HotspotCredentials? {
        val ssid = config?.SSID?.trim('"')?.takeIf { it.isNotEmpty() } ?: return null
        val passphrase = config.preSharedKey?.trim('"')?.takeIf { it.isNotEmpty() } ?: return null
        return HotspotCredentials(ssid, passphrase)
    }
}
