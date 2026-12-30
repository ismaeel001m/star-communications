package com.starcommunications.app.network

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.wifi.WifiNetworkSpecifier
import android.os.Build
import android.os.Handler
import android.os.Looper
import java.net.Inet4Address
import kotlin.coroutines.resume
import kotlinx.coroutines.suspendCancellableCoroutine

/**
 * Connects this phone to a room hotspot from a QR code. Android shows a system
 * confirmation dialog; no manual Wi-Fi settings are needed. The connection
 * stays active until [release] is called, so the local room keeps its network.
 */
class HotspotConnector(context: Context) {
    data class Result(val connected: Boolean, val gateway: String?)

    private val connectivity = context.applicationContext
        .getSystemService(ConnectivityManager::class.java)
    private val mainHandler = Handler(Looper.getMainLooper())
    private var callback: ConnectivityManager.NetworkCallback? = null
    private var continuation: kotlinx.coroutines.CancellableContinuation<Result>? = null

    suspend fun connect(ssid: String, passphrase: String): Result {
        release()
        if (Build.VERSION.SDK_INT < 29 || connectivity == null) return Result(false, null)
        return try {
            val specifier = WifiNetworkSpecifier.Builder()
                .setSsid(ssid)
                .setWpa2Passphrase(passphrase)
                .build()
            val request = NetworkRequest.Builder()
                .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
                .setNetworkSpecifier(specifier)
                .build()
            suspendCancellableCoroutine { cont ->
                continuation = cont
                val networkCallback = object : ConnectivityManager.NetworkCallback() {
                    override fun onAvailable(network: Network) {
                        val gateway = gatewayOf(network)
                        finish(Result(true, gateway))
                    }

                    override fun onUnavailable() {
                        finish(Result(false, null))
                    }
                }
                callback = networkCallback
                try {
                    connectivity.requestNetwork(request, networkCallback)
                } catch (_: SecurityException) {
                    finish(Result(false, null))
                } catch (_: RuntimeException) {
                    finish(Result(false, null))
                }
            }
        } catch (_: RuntimeException) {
            Result(false, null)
        }
    }

    private fun finish(result: Result) {
        mainHandler.post {
            val pending = continuation
            continuation = null
            if (pending != null && pending.isActive) pending.resume(result)
        }
    }

    fun release() {
        val pending = continuation
        continuation = null
        if (pending != null && pending.isActive) pending.resume(Result(false, null))
        val current = callback
        callback = null
        if (current != null) {
            runCatching { connectivity?.unregisterNetworkCallback(current) }
        }
    }

    private fun gatewayOf(network: Network): String? {
        val links = connectivity?.getLinkProperties(network) ?: return null
        val defaultGateway = links.routes
            .firstOrNull { it.isDefaultRoute && it.gateway is Inet4Address }
            ?.gateway
            ?.hostAddress
        if (defaultGateway != null) return defaultGateway
        return links.routes
            .firstOrNull { it.gateway is Inet4Address }
            ?.gateway
            ?.hostAddress
    }
}
