package com.yplay.player.twins

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.yplay.player.MainActivity
import com.yplay.player.R

/**
 * Zero-spam silent Foreground Service for live Watch Party notifications:
 * - Dedicated `IMPORTANCE_LOW` channel (`setSound(null, null)`, no vibration).
 * - Single fixed notification ID updated with `setOnlyAlertOnce(true)`, `setOngoing(true)`, `setSilent(true)`.
 * - Throttled (`>= 500ms`) and driven purely from local state/clocks — zero per-second Supabase writes.
 * - Quick actions: Ready / Pause / Leave.
 */
class TwinsWatchPartyService : Service() {

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        ensureChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_QUICK_READY -> {
                actionListener?.invoke(QuickAction.TOGGLE_READY)
                return START_STICKY
            }
            ACTION_QUICK_PAUSE -> {
                actionListener?.invoke(QuickAction.TOGGLE_PAUSE)
                return START_STICKY
            }
            ACTION_QUICK_LEAVE -> {
                actionListener?.invoke(QuickAction.LEAVE)
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
                return START_NOT_STICKY
            }
        }

        val roomName = intent?.getStringExtra(EXTRA_ROOM_NAME).orEmpty().ifBlank { "TWINS" }
        val statusText = intent?.getStringExtra(EXTRA_STATUS).orEmpty().ifBlank { "In room" }
        val isReady = intent?.getBooleanExtra(EXTRA_READY, true) ?: true
        val notif = buildNotification(roomName, statusText, isReady)
        startForeground(NOTIFICATION_ID, notif)
        return START_STICKY
    }

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            if (nm.getNotificationChannel(CHANNEL_ID) == null) {
                val ch = NotificationChannel(
                    CHANNEL_ID,
                    "Watch Party",
                    NotificationManager.IMPORTANCE_LOW
                ).apply {
                    description = "Live Watch Party status"
                    setSound(null, null)
                    enableVibration(false)
                    setShowBadge(false)
                }
                nm.createNotificationChannel(ch)
            }
        }
    }

    private fun buildNotification(roomName: String, statusText: String, isReady: Boolean): Notification {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openPending = PendingIntent.getActivity(
            this,
            0,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        fun actionPending(action: String, code: Int): PendingIntent =
            PendingIntent.getService(
                this,
                code,
                Intent(this, TwinsWatchPartyService::class.java).setAction(action),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(roomName)
            .setContentText(statusText)
            .setContentIntent(openPending)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .addAction(0, if (isReady) "Not ready" else "Ready", actionPending(ACTION_QUICK_READY, 1))
            .addAction(0, "Pause", actionPending(ACTION_QUICK_PAUSE, 2))
            .addAction(0, "Leave", actionPending(ACTION_QUICK_LEAVE, 3))
            .build()
    }

    enum class QuickAction { TOGGLE_READY, TOGGLE_PAUSE, LEAVE }

    companion object {
        const val CHANNEL_ID = "twins_watch_party_live"
        const val NOTIFICATION_ID = 4401
        private const val ACTION_UPDATE = "com.yplay.player.twins.UPDATE"
        private const val ACTION_STOP = "com.yplay.player.twins.STOP"
        private const val ACTION_QUICK_READY = "com.yplay.player.twins.QUICK_READY"
        private const val ACTION_QUICK_PAUSE = "com.yplay.player.twins.QUICK_PAUSE"
        private const val ACTION_QUICK_LEAVE = "com.yplay.player.twins.QUICK_LEAVE"
        private const val EXTRA_ROOM_NAME = "room_name"
        private const val EXTRA_STATUS = "status"
        private const val EXTRA_READY = "ready"

        @Volatile private var lastUpdateMs: Long = 0L
        @Volatile var actionListener: ((QuickAction) -> Unit)? = null

        fun update(context: Context, roomName: String, statusText: String, isReady: Boolean, force: Boolean = false) {
            val now = System.currentTimeMillis()
            if (!force && now - lastUpdateMs < 500L) return
            lastUpdateMs = now
            runCatching {
                val intent = Intent(context.applicationContext, TwinsWatchPartyService::class.java).apply {
                    action = ACTION_UPDATE
                    putExtra(EXTRA_ROOM_NAME, roomName)
                    putExtra(EXTRA_STATUS, statusText)
                    putExtra(EXTRA_READY, isReady)
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    context.applicationContext.startForegroundService(intent)
                } else {
                    context.applicationContext.startService(intent)
                }
            }
        }

        fun stop(context: Context) {
            lastUpdateMs = 0L
            runCatching {
                val intent = Intent(context.applicationContext, TwinsWatchPartyService::class.java).setAction(ACTION_STOP)
                context.applicationContext.startService(intent)
            }
        }
    }
}
