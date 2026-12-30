package com.starcommunications.app

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.drawable.Icon
import android.net.wifi.WifiManager
import android.os.Binder
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import com.starcommunications.app.model.RoomState

/**
 * Foreground service that owns the open room.
 *
 * [RoomSession] (links, discovery, QR hotspot, incoming files, history) lives
 * here, not in the activity ViewModel. If Android destroys the screen in the
 * background, this started foreground service and its session keep running.
 * A new screen binds to the service and reads the current state again.
 *
 * The service stops when the room closes, from the app or from the
 * notification's CLOSE ROOM action.
 */
class RoomService : Service() {

    private var wakeLock: PowerManager.WakeLock? = null
    private var wifiLock: WifiManager.WifiLock? = null
    private var foregroundActive = false

    lateinit var session: RoomSession
        private set

    private val binder = LocalBinder()

    inner class LocalBinder : Binder() {
        val session: RoomSession
            get() = this@RoomService.session
    }

    override fun onCreate() {
        super.onCreate()
        createChannel()
        session = RoomSession(applicationContext)
        session.onForegroundRequested = { requestForegroundStart() }
        session.onRoomUpdate = { room -> handleRoomUpdate(room) }
    }

    override fun onBind(intent: Intent?): IBinder = binder

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val action = intent?.action
        if (action == ACTION_STOP || intent == null) {
            closeRoomFromService()
            return START_NOT_STICKY
        }

        if (action == ACTION_START || action == ACTION_UPDATE) {
            ensureForeground(session.uiState.value.room.connected.size)
            if (!session.isOpenOrOpening) {
                // The open attempt failed before the service became foreground.
                stopForegroundCompat()
                releaseLocks()
                foregroundActive = false
                stopSelf()
            }
        }
        return START_NOT_STICKY
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        // Swiping the app away closes the room, the QR hotspot and this service.
        closeRoomFromService()
        super.onTaskRemoved(rootIntent)
    }

    override fun onDestroy() {
        foregroundActive = false
        releaseLocks()
        runCatching { session.shutdown() }
        super.onDestroy()
    }

    private fun requestForegroundStart() {
        val intent = Intent(this, RoomService::class.java).setAction(ACTION_START)
        runCatching { startForegroundService(intent) }
    }

    private fun ensureForeground(linked: Int) {
        startForegroundCompat(buildNotification(linked))
        acquireLocks()
        foregroundActive = true
    }

    private fun handleRoomUpdate(room: RoomState) {
        if (!foregroundActive) return
        if (room.running) {
            val manager = getSystemService(NotificationManager::class.java)
            manager?.notify(NOTIFICATION_ID, buildNotification(room.connected.size))
        } else {
            stopForegroundCompat()
            releaseLocks()
            foregroundActive = false
            stopSelf()
        }
    }

    private fun closeRoomFromService() {
        session.closeRoom()
        stopForegroundCompat()
        releaseLocks()
        foregroundActive = false
        stopSelf()
    }

    private fun createChannel() {
        val manager = getSystemService(NotificationManager::class.java) ?: return
        val channel = NotificationChannel(
            CHANNEL_ID,
            getString(R.string.room_channel_name),
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = getString(R.string.room_channel_desc)
            setShowBadge(false)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        }
        manager.createNotificationChannel(channel)
    }

    private fun buildNotification(linked: Int): Notification {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentIntent = PendingIntent.getActivity(
            this,
            0,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val stopIntent = Intent(this, RoomService::class.java).setAction(ACTION_STOP)
        val stopPendingIntent = PendingIntent.getService(
            this,
            1,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val closeAction = Notification.Action.Builder(
            Icon.createWithResource(this, R.drawable.ic_stat_star),
            "CLOSE ROOM",
            stopPendingIntent,
        ).build()
        val status = if (linked > 0) {
            "$linked ${if (linked == 1) "device" else "devices"} linked · local network only"
        } else {
            "Waiting for nearby devices · local network only"
        }
        return Notification.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_star)
            .setContentTitle(getString(R.string.room_notification_title))
            .setContentText(status)
            .setContentIntent(contentIntent)
            .addAction(closeAction)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setShowWhen(false)
            .setCategory(Notification.CATEGORY_SERVICE)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .build()
    }

    private fun startForegroundCompat(notification: Notification) {
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE,
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun stopForegroundCompat() {
        stopForeground(STOP_FOREGROUND_REMOVE)
    }

    @Suppress("DEPRECATION")
    private fun acquireLocks() {
        if (wakeLock == null) {
            val power = getSystemService(PowerManager::class.java)
            wakeLock = power?.newWakeLock(
                PowerManager.PARTIAL_WAKE_LOCK,
                "star:room",
            )?.apply {
                setReferenceCounted(false)
                acquire()
            }
        }
        if (wifiLock == null) {
            val wifi = applicationContext.getSystemService(WifiManager::class.java)
            if (wifi != null) {
                val mode = if (Build.VERSION.SDK_INT >= 29) {
                    WifiManager.WIFI_MODE_FULL_LOW_LATENCY
                } else {
                    WifiManager.WIFI_MODE_FULL_HIGH_PERF
                }
                wifiLock = wifi.createWifiLock(mode, "star:room-wifi").apply {
                    setReferenceCounted(false)
                    acquire()
                }
            }
        }
    }

    private fun releaseLocks() {
        runCatching { wifiLock?.release() }
        wifiLock = null
        runCatching { wakeLock?.release() }
        wakeLock = null
    }

    companion object {
        private const val CHANNEL_ID = "star_open_room"
        private const val NOTIFICATION_ID = 4101
        private const val ACTION_START = "com.starcommunications.app.action.START_ROOM"
        private const val ACTION_UPDATE = "com.starcommunications.app.action.UPDATE_ROOM"
        private const val ACTION_STOP = "com.starcommunications.app.action.STOP_ROOM"
    }
}
