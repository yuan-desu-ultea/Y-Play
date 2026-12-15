package com.yplay.player.playback

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.drawable.Icon
import android.media.MediaMetadata
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import com.yplay.player.MainActivity
import com.yplay.player.R
import com.yplay.player.media.WebpThumbnailCache
import java.util.concurrent.Executors

/**
 * Foreground mediaPlayback service exposing a native Android MediaSession
 * notification with WebP artwork, Play/Pause, +/-10s, and Queue Next/Prev actions.
 */
class YPlayPlaybackService : Service() {

    private var mediaSession: MediaSession? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private val mainHandler = Handler(Looper.getMainLooper())
    private val artExecutor = Executors.newSingleThreadExecutor { r ->
        Thread(r, "YPlay-SessionArt").apply {
            isDaemon = true
            priority = Thread.MIN_PRIORITY
        }
    }

    private var lastTitle: String = ""
    private var lastSubtitle: String = ""
    private var lastPlaying: Boolean? = null
    private var lastDurationMs: Long = -1L
    private var lastHasNext: Boolean = false
    private var lastHasPrev: Boolean = false
    private var lastAudioOnly: Boolean = false
    private var lastAllowLockScreen: Boolean = true
    private var lastThumbKey: String = ""
    @Volatile
    private var cachedArtBitmap: Bitmap? = null
    private var lastSyncElapsedMs: Long = 0L
    private var lastPositionMs: Long = 0L

    override fun onCreate() {
        super.onCreate()
        ensureChannel()
        val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
        wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "YPlay:PlaybackWakeLock").apply {
            setReferenceCounted(false)
        }
        val session = MediaSession(this, "YPlaySession")
        session.setCallback(object : MediaSession.Callback() {
            override fun onPlay() = broadcastControl("play")
            override fun onPause() = broadcastControl("pause")
            override fun onFastForward() = broadcastControl("seek_fwd")
            override fun onRewind() = broadcastControl("seek_back")
            override fun onSkipToNext() = broadcastControl("next")
            override fun onSkipToPrevious() = broadcastControl("prev")
            override fun onStop() = broadcastControl("close")
        })
        session.isActive = true
        mediaSession = session
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                releaseWakeLock()
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_CMD_PLAY -> broadcastControl("play")
            ACTION_CMD_PAUSE -> broadcastControl("pause")
            ACTION_CMD_REWIND -> broadcastControl("seek_back")
            ACTION_CMD_FWD -> broadcastControl("seek_fwd")
            ACTION_CMD_PREV -> broadcastControl("prev")
            ACTION_CMD_NEXT -> broadcastControl("next")
            ACTION_UPDATE -> {
                val title = intent.getStringExtra(EXTRA_TITLE) ?: "Y Play"
                val subtitle = intent.getStringExtra(EXTRA_SUBTITLE) ?: "Playing media"
                val playing = intent.getBooleanExtra(EXTRA_PLAYING, true)
                val curMs = intent.getLongExtra(EXTRA_POSITION_MS, 0L)
                val durMs = intent.getLongExtra(EXTRA_DURATION_MS, 0L)
                val thumbUrl = intent.getStringExtra(EXTRA_THUMB_URL).orEmpty()
                val sourceUrl = intent.getStringExtra(EXTRA_SOURCE_URL).orEmpty()
                val isLocal = intent.getBooleanExtra(EXTRA_IS_LOCAL, false)
                val hasNext = intent.getBooleanExtra(EXTRA_HAS_NEXT, false)
                val hasPrev = intent.getBooleanExtra(EXTRA_HAS_PREV, false)
                val audioOnly = intent.getBooleanExtra(EXTRA_AUDIO_ONLY, false)
                val allowLockScreen = intent.getBooleanExtra(EXTRA_ALLOW_LOCKSCREEN, true)
                updateSessionAndNotification(
                    title = title,
                    subtitle = subtitle,
                    playing = playing,
                    positionMs = curMs,
                    durationMs = durMs,
                    sourceUrl = sourceUrl,
                    thumbUrl = thumbUrl,
                    isLocal = isLocal,
                    hasNext = hasNext,
                    hasPrev = hasPrev,
                    audioOnly = audioOnly,
                    allowLockScreen = allowLockScreen
                )
            }
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        releaseWakeLock()
        artExecutor.shutdownNow()
        runCatching { stopForeground(STOP_FOREGROUND_REMOVE) }
        mediaSession?.release()
        mediaSession = null
        super.onDestroy()
    }

    private fun updateWakeLock(playing: Boolean) {
        val lock = wakeLock ?: return
        runCatching {
            if (playing) {
                if (!lock.isHeld) {
                    lock.acquire(4 * 60 * 60 * 1000L)
                }
            } else if (lock.isHeld) {
                lock.release()
            }
        }
    }

    private fun releaseWakeLock() {
        val lock = wakeLock ?: return
        runCatching {
            if (lock.isHeld) {
                lock.release()
            }
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun updateSessionAndNotification(
        title: String,
        subtitle: String,
        playing: Boolean,
        positionMs: Long,
        durationMs: Long,
        sourceUrl: String,
        thumbUrl: String,
        isLocal: Boolean,
        hasNext: Boolean,
        hasPrev: Boolean,
        audioOnly: Boolean,
        allowLockScreen: Boolean
    ) {
        lastAudioOnly = audioOnly
        val session = mediaSession ?: return
        val safeDur = durationMs.coerceAtLeast(0L)
        val safePos = positionMs.coerceAtLeast(0L)
        val nowElapsed = android.os.SystemClock.elapsedRealtime()
        val thumbKey = "$sourceUrl|$thumbUrl|$isLocal"
        val thumbChanged = lastThumbKey != thumbKey
        val stateChanged = lastTitle != title ||
            lastSubtitle != subtitle ||
            lastPlaying != playing ||
            kotlin.math.abs(lastDurationMs - safeDur) > 1000L ||
            lastHasNext != hasNext ||
            lastHasPrev != hasPrev ||
            lastAllowLockScreen != allowLockScreen ||
            thumbChanged

        val predictedPos = if (lastPlaying == true) lastPositionMs + (nowElapsed - lastSyncElapsedMs) else lastPositionMs
        val jumped = kotlin.math.abs(safePos - predictedPos) > 2500L
        if (!stateChanged && !jumped && (nowElapsed - lastSyncElapsedMs) < 15_000L) {
            return
        }

        lastTitle = title
        lastSubtitle = subtitle
        lastPlaying = playing
        lastDurationMs = safeDur
        lastHasNext = hasNext
        lastHasPrev = hasPrev
        lastAllowLockScreen = allowLockScreen
        lastPositionMs = safePos
        lastSyncElapsedMs = nowElapsed

        if (thumbChanged) {
            lastThumbKey = thumbKey
            cachedArtBitmap = null
            if (thumbUrl.isNotBlank() || isLocal) {
                artExecutor.execute {
                    val bmp: Bitmap? = WebpThumbnailCache.loadBlocking(
                        context = applicationContext,
                        sourceUrl = sourceUrl,
                        thumbUrl = thumbUrl,
                        isLocal = isLocal
                    )
                    if (bmp != null && lastThumbKey == thumbKey) {
                        cachedArtBitmap = bmp
                        mainHandler.post {
                            if (lastThumbKey == thumbKey && mediaSession != null) {
                                publishSessionAndForeground(
                                    session = session,
                                    title = lastTitle,
                                    subtitle = lastSubtitle,
                                    playing = lastPlaying == true,
                                    safePos = lastPositionMs,
                                    safeDur = lastDurationMs,
                                    hasNext = lastHasNext,
                                    hasPrev = lastHasPrev,
                                    allowLockScreen = lastAllowLockScreen,
                                    art = bmp
                                )
                            }
                        }
                    }
                }
            }
        }

        updateWakeLock(playing)
        if (!stateChanged) {
            val actions = buildPlaybackActionsMask(hasNext, hasPrev)
            val pbState = PlaybackState.Builder()
                .setActions(actions)
                .setState(
                    if (playing) PlaybackState.STATE_PLAYING else PlaybackState.STATE_PAUSED,
                    safePos,
                    if (playing) 1.0f else 0.0f
                )
                .build()
            session.setPlaybackState(pbState)
            return
        }

        publishSessionAndForeground(
            session = session,
            title = title,
            subtitle = subtitle,
            playing = playing,
            safePos = safePos,
            safeDur = safeDur,
            hasNext = hasNext,
            hasPrev = hasPrev,
            allowLockScreen = allowLockScreen,
            art = cachedArtBitmap
        )
    }

    private fun buildPlaybackActionsMask(hasNext: Boolean, hasPrev: Boolean): Long {
        var mask = PlaybackState.ACTION_PLAY or
            PlaybackState.ACTION_PAUSE or
            PlaybackState.ACTION_PLAY_PAUSE or
            PlaybackState.ACTION_FAST_FORWARD or
            PlaybackState.ACTION_REWIND or
            PlaybackState.ACTION_STOP
        if (hasNext) mask = mask or PlaybackState.ACTION_SKIP_TO_NEXT
        if (hasPrev) mask = mask or PlaybackState.ACTION_SKIP_TO_PREVIOUS
        return mask
    }

    private fun publishSessionAndForeground(
        session: MediaSession,
        title: String,
        subtitle: String,
        playing: Boolean,
        safePos: Long,
        safeDur: Long,
        hasNext: Boolean,
        hasPrev: Boolean,
        allowLockScreen: Boolean,
        art: Bitmap?
    ) {
        val metaBuilder = MediaMetadata.Builder()
            .putString(MediaMetadata.METADATA_KEY_TITLE, title)
            .putString(MediaMetadata.METADATA_KEY_ARTIST, subtitle)
            .putLong(MediaMetadata.METADATA_KEY_DURATION, safeDur)
        if (art != null) {
            metaBuilder.putBitmap(MediaMetadata.METADATA_KEY_ART, art)
            metaBuilder.putBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART, art)
        }
        session.setMetadata(metaBuilder.build())

        val pbState = PlaybackState.Builder()
            .setActions(buildPlaybackActionsMask(hasNext, hasPrev))
            .setState(
                if (playing) PlaybackState.STATE_PLAYING else PlaybackState.STATE_PAUSED,
                safePos,
                if (playing) 1.0f else 0.0f
            )
            .build()
        session.setPlaybackState(pbState)

        val openAppIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notifBuilder = Notification.Builder(this, CHANNEL_ID)
            .setSmallIcon(
                if (lastAudioOnly) R.drawable.ic_notif_audio else R.drawable.ic_notification_play
            )
            .setContentTitle(title)
            .setContentText(subtitle)
            .setContentIntent(openAppIntent)
            .setOngoing(playing)
            .setOnlyAlertOnce(true)
            .setVisibility(if (allowLockScreen) Notification.VISIBILITY_PUBLIC else Notification.VISIBILITY_SECRET)

        if (art != null) {
            notifBuilder.setLargeIcon(art)
        }

        val compactIndices = ArrayList<Int>(3)
        var actionIdx = 0
        if (hasPrev) {
            notifBuilder.addAction(
                Notification.Action.Builder(
                    Icon.createWithResource(this, R.drawable.ic_notif_prev),
                    "Previous",
                    actionPendingIntent(10, ACTION_CMD_PREV)
                ).build()
            )
            compactIndices += actionIdx++
        } else {
            notifBuilder.addAction(
                Notification.Action.Builder(
                    Icon.createWithResource(this, R.drawable.ic_notif_rew10),
                    "-10s",
                    actionPendingIntent(1, ACTION_CMD_REWIND)
                ).build()
            )
            compactIndices += actionIdx++
        }

        notifBuilder.addAction(
            Notification.Action.Builder(
                Icon.createWithResource(
                    this,
                    if (playing) R.drawable.ic_notification_pause else R.drawable.ic_notification_play
                ),
                if (playing) "Pause" else "Play",
                actionPendingIntent(2, if (playing) ACTION_CMD_PAUSE else ACTION_CMD_PLAY)
            ).build()
        )
        compactIndices += actionIdx++

        if (hasNext) {
            notifBuilder.addAction(
                Notification.Action.Builder(
                    Icon.createWithResource(this, R.drawable.ic_notif_next),
                    "Next",
                    actionPendingIntent(11, ACTION_CMD_NEXT)
                ).build()
            )
            compactIndices += actionIdx
        } else {
            notifBuilder.addAction(
                Notification.Action.Builder(
                    Icon.createWithResource(this, R.drawable.ic_notif_fwd10),
                    "+10s",
                    actionPendingIntent(3, ACTION_CMD_FWD)
                ).build()
            )
            compactIndices += actionIdx
        }

        notifBuilder.setStyle(
            Notification.MediaStyle()
                .setMediaSession(session.sessionToken)
                .setShowActionsInCompactView(*compactIndices.toIntArray())
        )

        startForeground(
            NOTIFICATION_ID,
            notifBuilder.build(),
            ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
        )
    }

    private fun actionPendingIntent(reqCode: Int, action: String): PendingIntent {
        val intent = Intent(this, YPlayPlaybackService::class.java).setAction(action)
        return PendingIntent.getService(
            this,
            reqCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun broadcastControl(cmd: String) {
        val intent = Intent(ACTION_PLAYER_COMMAND)
            .setPackage(packageName)
            .putExtra(EXTRA_COMMAND, cmd)
        sendBroadcast(intent)
    }

    private fun ensureChannel() {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (nm.getNotificationChannel(CHANNEL_ID) == null) {
            val ch = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.notif_channel_playback),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = getString(R.string.notif_channel_playback_desc)
                setShowBadge(false)
            }
            nm.createNotificationChannel(ch)
        }
    }

    companion object {
        const val CHANNEL_ID = "yplay_playback"
        const val NOTIFICATION_ID = 4173
        const val ACTION_UPDATE = "com.yplay.player.ACTION_UPDATE"
        const val ACTION_STOP = "com.yplay.player.ACTION_STOP"
        const val ACTION_CMD_PLAY = "com.yplay.player.CMD_PLAY"
        const val ACTION_CMD_PAUSE = "com.yplay.player.CMD_PAUSE"
        const val ACTION_CMD_REWIND = "com.yplay.player.CMD_REWIND"
        const val ACTION_CMD_FWD = "com.yplay.player.CMD_FWD"
        const val ACTION_CMD_PREV = "com.yplay.player.CMD_PREV"
        const val ACTION_CMD_NEXT = "com.yplay.player.CMD_NEXT"
        const val ACTION_PLAYER_COMMAND = "com.yplay.player.PLAYER_COMMAND"
        const val EXTRA_TITLE = "title"
        const val EXTRA_SUBTITLE = "subtitle"
        const val EXTRA_PLAYING = "playing"
        const val EXTRA_POSITION_MS = "position_ms"
        const val EXTRA_DURATION_MS = "duration_ms"
        const val EXTRA_THUMB_URL = "thumb_url"
        const val EXTRA_SOURCE_URL = "source_url"
        const val EXTRA_IS_LOCAL = "is_local"
        const val EXTRA_HAS_NEXT = "has_next"
        const val EXTRA_HAS_PREV = "has_prev"
        const val EXTRA_AUDIO_ONLY = "audio_only"
        const val EXTRA_ALLOW_LOCKSCREEN = "allow_lockscreen"
        const val EXTRA_COMMAND = "command"

        fun update(
            context: Context,
            title: String,
            subtitle: String,
            playing: Boolean,
            posMs: Long,
            durMs: Long,
            thumbUrl: String = "",
            sourceUrl: String = "",
            isLocal: Boolean = false,
            hasNext: Boolean = false,
            hasPrev: Boolean = false,
            audioOnly: Boolean = false,
            allowLockScreen: Boolean = true
        ) {
            val intent = Intent(context, YPlayPlaybackService::class.java).apply {
                action = ACTION_UPDATE
                putExtra(EXTRA_TITLE, title)
                putExtra(EXTRA_SUBTITLE, subtitle)
                putExtra(EXTRA_PLAYING, playing)
                putExtra(EXTRA_POSITION_MS, posMs)
                putExtra(EXTRA_DURATION_MS, durMs)
                putExtra(EXTRA_THUMB_URL, thumbUrl)
                putExtra(EXTRA_SOURCE_URL, sourceUrl)
                putExtra(EXTRA_IS_LOCAL, isLocal)
                putExtra(EXTRA_HAS_NEXT, hasNext)
                putExtra(EXTRA_HAS_PREV, hasPrev)
                putExtra(EXTRA_AUDIO_ONLY, audioOnly)
                putExtra(EXTRA_ALLOW_LOCKSCREEN, allowLockScreen)
            }
            runCatching {
                context.startForegroundService(intent)
            }
        }

        fun stop(context: Context) {
            runCatching {
                context.stopService(Intent(context, YPlayPlaybackService::class.java))
            }
        }
    }
}
