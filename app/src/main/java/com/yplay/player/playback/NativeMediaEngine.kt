package com.yplay.player.playback

import android.content.Context
import android.graphics.Matrix
import android.media.audiofx.BassBoost
import android.media.audiofx.Equalizer
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import android.view.Gravity
import android.view.TextureView
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.SeekParameters
import com.yplay.player.extract.MediaCandidate
import com.yplay.player.extract.MediaKind
import com.yplay.player.extractor.SharedHttpClient
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import kotlin.math.roundToInt
import kotlin.math.roundToLong

data class PlaybackTimings(
    val tapElapsedMs: Long = 0L,
    val resolveMs: Long = 0L,
    val playerReadyMs: Long = -1L,
    val ttffMs: Long = -1L,
    val cacheHit: Boolean = false,
    val sourceLabel: String = ""
)

data class NativePlaybackSnapshot(
    val playbackSessionId: Long = 0L,
    val isPlaying: Boolean = false,
    val playbackState: Int = Player.STATE_IDLE,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val bufferedMs: Long = 0L,
    val videoWidth: Int = 16,
    val videoHeight: Int = 9,
    val isLive: Boolean = false,
    val playbackRate: Float = 1.0f,
    val candidateIndex: Int = 0,
    val candidateCount: Int = 0,
    val activeLabel: String = "",
    val activeCueText: String? = null,
    val switchingQualityLabel: String? = null,
    val timings: PlaybackTimings = PlaybackTimings(),
    val lastError: String? = null
)

/**
 * Process-wide bounded disk cache for direct Media3 HTTP/HLS/DASH byte-range reads.
 * Retains streamed media segments across pause, seek, and replay without proxy overhead.
 */
@androidx.annotation.OptIn(UnstableApi::class)
object NativeMediaCache {
    private const val DEFAULT_MAX_BYTES = 512L * 1024L * 1024L
    private const val DIR_NAME = "media3_stream_cache"

    @Volatile
    private var instance: SimpleCache? = null

    @Volatile
    private var configuredMaxBytes: Long = DEFAULT_MAX_BYTES

    fun get(context: Context, maxBytes: Long = DEFAULT_MAX_BYTES): SimpleCache {
        instance?.let { return it }
        synchronized(this) {
            instance?.let { return it }
            val cap = maxBytes.coerceIn(128L * 1024L * 1024L, 2048L * 1024L * 1024L)
            configuredMaxBytes = cap
            val appCtx = context.applicationContext
            val dir = File(appCtx.cacheDir, DIR_NAME).apply { mkdirs() }
            val cache = SimpleCache(
                dir,
                LeastRecentlyUsedCacheEvictor(cap),
                StandaloneDatabaseProvider(appCtx)
            )
            instance = cache
            return cache
        }
    }

    fun getStats(context: Context): JSONObject {
        val c = get(context)
        val keys = runCatching { c.keys.size }.getOrDefault(0)
        return JSONObject().apply {
            put("bytes", c.cacheSpace)
            put("maxBytes", configuredMaxBytes)
            put("entries", keys)
        }
    }

    fun clear(context: Context): JSONObject {
        val c = get(context)
        runCatching {
            c.keys.toList().forEach { key ->
                runCatching { c.removeResource(key) }
            }
        }
        return getStats(context)
    }

    fun release() {
        synchronized(this) {
            runCatching { instance?.release() }
            instance = null
        }
    }
}

/**
 * Warm, single-instance native Media3 player driving a hardware TextureView behind the WebView HUD.
 * Eliminates the localhost proxy hop for direct/social streams and targets <300ms pre-resolved playback.
 */
@androidx.annotation.OptIn(UnstableApi::class)
class NativeMediaEngine(
    private val context: Context,
    private val stageContainer: FrameLayout,
    private val textureView: TextureView,
    private val onEventJson: (String) -> Unit
) : Player.Listener {

    private val mainHandler = Handler(Looper.getMainLooper())
    private val cache: SimpleCache = NativeMediaCache.get(context)

    private var player: ExoPlayer = buildWarmPlayer(context.applicationContext)
    private var standbyPlayer: ExoPlayer? = null
    private var standbyPrimaryUrl: String? = null
    private var parkedPrewarmUrl: String? = null
    private var pendingSwitchListener: Player.Listener? = null
    private var pendingSwitchTimeout: Runnable? = null
    private var switchingQualityLabel: String? = null
    private var fallback: CandidateFallback? = null
    private var candidates: List<MediaCandidate> = emptyList()

    private val _snapshot = MutableStateFlow(NativePlaybackSnapshot())
    val snapshot: StateFlow<NativePlaybackSnapshot> = _snapshot.asStateFlow()

    @Volatile
    private var subtitleCues: List<SubtitleCue> = emptyList()
    @Volatile
    private var subtitleOffsetMs: Long = 0L
    private var lastCueText: String? = null

    private var equalizer: Equalizer? = null
    private var bassBoost: BassBoost? = null
    private var eqEnabled = false
    private var eqBassPct = 0
    private var eqBandsDb = intArrayOf(0, 0, 0, 0, 0, 0)

    private var hostContainer: FrameLayout = stageContainer
    private var fitMode = "contain"
    private var videoWidth = 16
    private var videoHeight = 9
    private var audioOnly = false
    private var isLiveStream = false
    private var currentVolume = 1.0f
    private var currentMuted = false
    private var currentRate = 1.0f
    private var stageVisible = false
    private var boundTexturePlayer: ExoPlayer? = null

    private var playStartElapsedMs = 0L
    private var resolveDurationMs = 0L
    private var resolveCacheHit = false
    private var resolveSourceLabel = ""
    private var playerReadyMs = -1L
    private var ttffMs = -1L
    private var lastErrorMsg: String? = null
    private var activeSessionId = 0L
    private var activeCandidateIndex = 0
    private var parkedWarm = true

    private val progressTicker = object : Runnable {
        override fun run() {
            if (!parkedWarm && player.isPlaying) {
                emitEvent("timeupdate")
                val intervalMs = if (subtitleCues.isNotEmpty()) 250L else 400L
                mainHandler.postDelayed(this, intervalMs)
            }
        }
    }

    init {
        stageContainer.clipChildren = true
        stageContainer.clipToPadding = true
        stageContainer.visibility = View.INVISIBLE
        player.addListener(this)
        player.setVideoTextureView(textureView)
        boundTexturePlayer = player
        player.prepare()
    }

    private fun buildWarmPlayer(appCtx: Context): ExoPlayer {
        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(
                20_000, // minBufferMs -> keeps smooth buffer cushion
                65_000, // maxBufferMs -> holds generous ahead buffer across pauses
                150,    // bufferForPlaybackMs -> instant warm/local start (<300ms)
                1_200   // bufferForPlaybackAfterRebufferMs -> recovers cleanly before resuming
            )
            .setBackBuffer(30_000, true)
            .setPrioritizeTimeOverSizeThresholds(true)
            .build()

        val renderersFactory = DefaultRenderersFactory(appCtx)
            .setEnableDecoderFallback(true)

        val audioAttrs = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
            .build()

        return ExoPlayer.Builder(appCtx, renderersFactory)
            .setLoadControl(loadControl)
            .setSeekParameters(SeekParameters.CLOSEST_SYNC)
            .setHandleAudioBecomingNoisy(true)
            .setAudioAttributes(audioAttrs, true)
            .build()
    }

    fun isPlaying(): Boolean = !parkedWarm && player.isPlaying

    fun isStandbyReady(): Boolean =
        (standbyPrimaryUrl != null && standbyPlayer?.playbackState == Player.STATE_READY) ||
            (parkedPrewarmUrl != null && player.playbackState == Player.STATE_READY)

    fun getLastTimings(): PlaybackTimings = _snapshot.value.timings

    fun loadSubtitlesFromText(rawText: String) {
        subtitleCues = SubtitleParser.parse(rawText)
        lastCueText = null
        runOnMain { emitEvent("cue") }
    }

    fun loadSubtitlesFromUrl(url: String, headers: Map<String, String> = emptyMap()) {
        val target = url.trim()
        if (target.isBlank()) return
        Thread({
            val parsed = SubtitleFetcher.fetchAndParse(target, headers)
            subtitleCues = parsed
            lastCueText = null
            runOnMain { emitEvent("cue") }
        }, "YPlay-SubFetch").apply {
            isDaemon = true
            start()
        }
    }

    fun clearSubtitles() {
        subtitleCues = emptyList()
        lastCueText = null
        runOnMain { emitEvent("cue") }
    }

    fun setSubtitleOffsetMs(offsetMs: Long) {
        subtitleOffsetMs = offsetMs.coerceIn(-15_000L, 15_000L)
        lastCueText = null
        runOnMain { emitEvent("cue") }
    }

    /**
     * Pre-warms the next candidate cleanly: reuses the surface-bound main player when parked idle
     * (zero surface swap overhead and lower memory footprint), or uses standbyPlayer when active.
     */
    fun prewarmNextCandidates(nextCandidates: List<MediaCandidate>) {
        val primary = nextCandidates.firstOrNull() ?: return
        runOnMain {
            if (primary.url.startsWith("http", ignoreCase = true)) {
                SharedHttpClient.instance.preconnectHost(primary.url)
            }
            if (parkedWarm) {
                if (parkedPrewarmUrl == primary.url && player.playbackState != Player.STATE_IDLE) {
                    return@runOnMain
                }
                parkedPrewarmUrl = primary.url
                player.playWhenReady = false
                if (boundTexturePlayer !== player) {
                    player.setVideoTextureView(textureView)
                    boundTexturePlayer = player
                }
                player.setMediaSource(primary.toMediaSource(cache, context.applicationContext))
                player.prepare()
                return@runOnMain
            }
            if (standbyPrimaryUrl == primary.url && standbyPlayer != null) return@runOnMain
            standbyPrimaryUrl = primary.url
            val warm = standbyPlayer ?: buildWarmPlayer(context.applicationContext).also {
                standbyPlayer = it
            }
            warm.playWhenReady = false
            warm.setMediaSource(primary.toMediaSource(cache, context.applicationContext))
            warm.prepare()
        }
    }

    fun playFromSpecJson(specJson: String) {
        runOnMain {
            val obj = runCatching { JSONObject(specJson) }.getOrElse { return@runOnMain }
            val parsedCandidates = parseCandidates(obj)
            if (parsedCandidates.isEmpty()) {
                emitError("No playable candidate supplied", fatal = true)
                return@runOnMain
            }
            val startPosMs = obj.optLong("startPositionMs", 0L).coerceAtLeast(0L)
            resolveDurationMs = obj.optLong("resolveMs", 0L).coerceAtLeast(0L)
            resolveCacheHit = obj.optBoolean("cachedHit", false)
            resolveSourceLabel = obj.optSafeString("extractor")
            playCandidatesInternal(
                parsedCandidates = parsedCandidates,
                initialIndex = obj.optInt("initialIndex", 0),
                startPositionMs = startPosMs,
                isAudioOnly = obj.optBoolean("audioOnly", false),
                live = obj.optBoolean("isLive", false),
                desiredFit = obj.optString("fitMode", fitMode),
                rate = obj.optDouble("playbackRate", 1.0).toFloat(),
                muted = obj.optBoolean("muted", false),
                vol = obj.optDouble("volume", 1.0).toFloat()
            )
        }
    }

    fun playCandidatesDirect(
        parsedCandidates: List<MediaCandidate>,
        initialIndex: Int = 0,
        startPositionMs: Long = 0L,
        isAudioOnly: Boolean = false,
        live: Boolean = false,
        resolveMs: Long = 0L,
        cachedHit: Boolean = false,
        sourceLabel: String = ""
    ) {
        runOnMain {
            resolveDurationMs = resolveMs.coerceAtLeast(0L)
            resolveCacheHit = cachedHit
            resolveSourceLabel = sourceLabel
            playCandidatesInternal(
                parsedCandidates = parsedCandidates,
                initialIndex = initialIndex,
                startPositionMs = startPositionMs,
                isAudioOnly = isAudioOnly,
                live = live,
                desiredFit = fitMode,
                rate = currentRate,
                muted = currentMuted,
                vol = currentVolume
            )
        }
    }

    private fun playCandidatesInternal(
        parsedCandidates: List<MediaCandidate>,
        initialIndex: Int,
        startPositionMs: Long,
        isAudioOnly: Boolean,
        live: Boolean,
        desiredFit: String,
        rate: Float,
        muted: Boolean,
        vol: Float
    ) {
        activeSessionId++
        val session = activeSessionId
        parkedWarm = false
        candidates = parsedCandidates
        activeCandidateIndex = initialIndex.coerceIn(0, candidates.lastIndex)
        audioOnly = isAudioOnly
        isLiveStream = live
        fitMode = desiredFit.ifBlank { "contain" }
        currentRate = rate.coerceIn(0.25f, 3.0f)
        currentMuted = muted
        currentVolume = vol.coerceIn(0f, 1f)

        playStartElapsedMs = SystemClock.elapsedRealtime()
        playerReadyMs = -1L
        ttffMs = -1L
        lastErrorMsg = null
        lastCueText = null
        if (!isAudioOnly && hostContainer === stageContainer && !stageVisible) {
            stageVisible = true
            stageContainer.visibility = View.VISIBLE
        }

        val primaryUrl = candidates[activeCandidateIndex].url
        val matchedParkedWarm = (parkedPrewarmUrl == primaryUrl && startPositionMs == 0L)
        parkedPrewarmUrl = null
        // Instant swap if standby warm player already buffered this track cleanly.
        val readyStandby = standbyPlayer
        val matchedWarmSwap = (!matchedParkedWarm && readyStandby != null && standbyPrimaryUrl == primaryUrl && startPositionMs == 0L)

        // Preconnect host TLS only for network streams
        if (primaryUrl.startsWith("http", ignoreCase = true)) {
            SharedHttpClient.instance.preconnectHost(primaryUrl)
        }

        fallback?.detach()
        if (matchedParkedWarm) {
            if (kotlin.math.abs(player.playbackParameters.speed - currentRate) > 0.001f) {
                player.playbackParameters = PlaybackParameters(currentRate)
            }
            val desiredVol = if (currentMuted) 0f else currentVolume
            if (kotlin.math.abs(player.volume - desiredVol) > 0.001f) {
                player.volume = desiredVol
            }
            if (boundTexturePlayer !== player) {
                player.setVideoTextureView(textureView)
                boundTexturePlayer = player
            }
            player.playWhenReady = true
            player.play()
            if (player.playbackState == Player.STATE_READY) {
                playerReadyMs = (SystemClock.elapsedRealtime() - playStartElapsedMs).coerceAtLeast(1L)
                if (ttffMs < 0L) ttffMs = playerReadyMs
                Log.i("YPlayPerf", "Parked prewarm TTFF=${ttffMs}ms resolve=${resolveDurationMs}ms cache=$resolveCacheHit")
            }
            fallback = CandidateFallback(
                player = player,
                candidates = candidates,
                cache = cache,
                context = context.applicationContext,
                startPositionMs = C.TIME_UNSET,
                onCandidateActive = { idx, cand, fallbackErr ->
                    if (session != activeSessionId) return@CandidateFallback
                    activeCandidateIndex = idx
                    if (cand.url.startsWith("http", ignoreCase = true)) {
                        SharedHttpClient.instance.preconnectHost(cand.url)
                    }
                    emitCandidateEvent(idx, cand, fallbackErr)
                },
                onExhausted = { err ->
                    if (session != activeSessionId) return@CandidateFallback
                    emitError(err, fatal = true)
                }
            )
            updateTextureLayout()
            emitCandidateEvent(activeCandidateIndex, candidates[activeCandidateIndex], null)
            emitEvent("state")
            updateTicker()
            return
        }

        if (matchedWarmSwap) {
            val oldPlayer = player
            oldPlayer.removeListener(this)
            oldPlayer.setVideoTextureView(null)

            player = readyStandby
            standbyPlayer = oldPlayer
            standbyPrimaryUrl = null

            player.addListener(this)
            player.playbackParameters = PlaybackParameters(currentRate)
            player.volume = if (currentMuted) 0f else currentVolume
            player.setVideoTextureView(textureView)
            boundTexturePlayer = player
            player.playWhenReady = true
            player.play()

            val nowReady = player.playbackState == Player.STATE_READY
            if (nowReady) {
                playerReadyMs = (SystemClock.elapsedRealtime() - playStartElapsedMs).coerceAtLeast(1L)
                if (ttffMs < 0L) {
                    ttffMs = playerReadyMs
                }
                Log.i("YPlayPerf", "Warm swap TTFF=${ttffMs}ms resolve=${resolveDurationMs}ms cache=$resolveCacheHit")
            }

            fallback = CandidateFallback(
                player = player,
                candidates = candidates,
                cache = cache,
                context = context.applicationContext,
                startPositionMs = C.TIME_UNSET,
                onCandidateActive = { idx, cand, fallbackErr ->
                    if (session != activeSessionId) return@CandidateFallback
                    activeCandidateIndex = idx
                    if (cand.url.startsWith("http", ignoreCase = true)) {
                        SharedHttpClient.instance.preconnectHost(cand.url)
                    }
                    emitCandidateEvent(idx, cand, fallbackErr)
                },
                onExhausted = { err ->
                    if (session != activeSessionId) return@CandidateFallback
                    emitError(err, fatal = true)
                }
            )
            updateTextureLayout()
            emitCandidateEvent(activeCandidateIndex, candidates[activeCandidateIndex], null)
            emitEvent("state")

            // Release previous player resources asynchronously after new player begins rendering
            mainHandler.post {
                if (standbyPlayer === oldPlayer) {
                    runCatching {
                        oldPlayer.playWhenReady = false
                        oldPlayer.stop()
                        oldPlayer.clearMediaItems()
                    }
                }
            }
            return
        }

        fallback = CandidateFallback(
            player = player,
            candidates = candidates,
            cache = cache,
            context = context.applicationContext,
            startPositionMs = if (startPositionMs > 0L) startPositionMs else C.TIME_UNSET,
            onCandidateActive = { idx, cand, fallbackErr ->
                if (session != activeSessionId) return@CandidateFallback
                activeCandidateIndex = idx
                SharedHttpClient.instance.preconnectHost(cand.url)
                emitCandidateEvent(idx, cand, fallbackErr)
            },
            onExhausted = { err ->
                if (session != activeSessionId) return@CandidateFallback
                emitError(err, fatal = true)
            }
        )

        player.playbackParameters = PlaybackParameters(currentRate)
        player.volume = if (currentMuted) 0f else currentVolume
        updateTextureLayout()
        fallback?.start(activeCandidateIndex)
        emitEvent("state")
    }

    /**
     * Switches to another candidate/quality using a background staging player while the active video keeps
     * playing smoothly without pausing or flashing black; swaps surface atomically once ready.
     */
    fun switchCandidatesSeamlessly(
        newCandidates: List<MediaCandidate>,
        targetIndex: Int,
        label: String,
        isAudioOnly: Boolean,
        onComplete: (success: Boolean, errorMessage: String?) -> Unit = { _, _ -> }
    ) {
        runOnMain {
            if (newCandidates.isEmpty() || targetIndex !in newCandidates.indices) {
                onComplete(false, "Selected quality unavailable")
                return@runOnMain
            }
            val cand = newCandidates[targetIndex]
            cancelPendingQualitySwitch()
            switchingQualityLabel = label
            emitEvent("state")

            val session = activeSessionId
            val staging = standbyPlayer ?: buildWarmPlayer(context.applicationContext).also {
                standbyPlayer = it
            }
            standbyPrimaryUrl = cand.url
            SharedHttpClient.instance.preconnectHost(cand.url)

            staging.volume = 0f
            staging.playbackParameters = PlaybackParameters(currentRate)
            staging.playWhenReady = false
            val initialPos = if (!isLiveStream && player.currentPosition > 0L) player.currentPosition + 300L else C.TIME_UNSET
            staging.setMediaSource(cand.toMediaSource(cache, context.applicationContext))
            if (initialPos != C.TIME_UNSET && initialPos > 0L) {
                staging.seekTo(initialPos)
            }

            val timeoutRun = Runnable {
                if (session != activeSessionId) return@Runnable
                cancelPendingQualitySwitch(resetStaging = true)
                switchingQualityLabel = null
                emitEvent("state")
                onComplete(false, "Quality switch timed out; kept current stream")
            }
            pendingSwitchTimeout = timeoutRun
            mainHandler.postDelayed(timeoutRun, 14_000L)

            val listener = object : Player.Listener {
                override fun onPlaybackStateChanged(playbackState: Int) {
                    if (session != activeSessionId) {
                        staging.removeListener(this)
                        return
                    }
                    if (playbackState == Player.STATE_READY) {
                        mainHandler.removeCallbacks(timeoutRun)
                        staging.removeListener(this)
                        pendingSwitchListener = null
                        pendingSwitchTimeout = null

                        // Match exact current playhead right before surface swap
                        val exactPos = player.currentPosition.coerceAtLeast(0L)
                        if (!isLiveStream && exactPos > 0L && kotlin.math.abs(staging.currentPosition - exactPos) > 750L) {
                            staging.seekTo(exactPos)
                        }

                        val wasPlaying = player.isPlaying || player.playWhenReady
                        val oldPlayer = player
                        oldPlayer.removeListener(this@NativeMediaEngine)
                        oldPlayer.setVideoTextureView(null)
                        fallback?.detach()

                        candidates = newCandidates
                        activeCandidateIndex = targetIndex
                        audioOnly = isAudioOnly
                        switchingQualityLabel = null
                        standbyPrimaryUrl = null

                        player = staging
                        standbyPlayer = oldPlayer
                        oldPlayer.playWhenReady = false
                        oldPlayer.stop()
                        oldPlayer.clearMediaItems()

                        player.addListener(this@NativeMediaEngine)
                        if (!isAudioOnly) {
                            player.setVideoTextureView(textureView)
                            boundTexturePlayer = player
                        } else {
                            boundTexturePlayer = null
                        }
                        player.playbackParameters = PlaybackParameters(currentRate)
                        player.volume = if (currentMuted) 0f else currentVolume
                        if (player.audioSessionId != C.AUDIO_SESSION_ID_UNSET && player.audioSessionId > 0) {
                            bindAudioEffects(player.audioSessionId)
                        }

                        fallback = CandidateFallback(
                            player = player,
                            candidates = candidates,
                            cache = cache,
                            context = context.applicationContext,
                            startPositionMs = C.TIME_UNSET,
                            onCandidateActive = { idx, c, err ->
                                if (session != activeSessionId) return@CandidateFallback
                                activeCandidateIndex = idx
                                emitCandidateEvent(idx, c, err)
                            },
                            onExhausted = { err ->
                                if (session != activeSessionId) return@CandidateFallback
                                emitError(err, fatal = true)
                            }
                        )
                        player.playWhenReady = wasPlaying
                        if (wasPlaying) player.play() else player.pause()
                        updateTextureLayout()
                        emitCandidateEvent(activeCandidateIndex, cand, null)
                        emitEvent("state")
                        updateTicker()
                        onComplete(true, null)
                    }
                }

                override fun onPlayerError(error: PlaybackException) {
                    if (session != activeSessionId) {
                        staging.removeListener(this)
                        return
                    }
                    cancelPendingQualitySwitch(resetStaging = true)
                    switchingQualityLabel = null
                    emitEvent("state")
                    onComplete(false, error.errorCodeName)
                }
            }
            pendingSwitchListener = listener
            staging.addListener(listener)
            staging.prepare()
        }
    }

    fun cancelPendingQualitySwitch(resetStaging: Boolean = true) {
        runOnMain {
            pendingSwitchTimeout?.let { mainHandler.removeCallbacks(it) }
            pendingSwitchTimeout = null
            pendingSwitchListener?.let { l -> standbyPlayer?.removeListener(l) }
            pendingSwitchListener = null
            switchingQualityLabel = null
            if (resetStaging) {
                runCatching {
                    standbyPlayer?.playWhenReady = false
                    standbyPlayer?.stop()
                    standbyPlayer?.clearMediaItems()
                }
                standbyPrimaryUrl = null
            }
        }
    }

    fun selectCandidate(index: Int) {
        runOnMain {
            val fb = fallback ?: return@runOnMain
            playStartElapsedMs = SystemClock.elapsedRealtime()
            ttffMs = -1L
            fb.selectIndex(index)
        }
    }

    fun tryNextCandidate(): Boolean {
        var switched = false
        val latch = if (Looper.myLooper() == Looper.getMainLooper()) null else Any()
        if (latch == null) {
            switched = fallback?.tryNext("Manual switch") == true
        } else {
            mainHandler.post {
                fallback?.tryNext("Manual switch")
            }
            switched = true
        }
        return switched
    }

    fun captureFrameBitmap(): android.graphics.Bitmap? {
        if (!textureView.isAvailable) return null
        return runCatching { textureView.bitmap }.getOrNull()
    }

    /** Moves the single hardware TextureView cleanly into a Compose AndroidView container without rebinding every tick. */
    fun attachHostContainer(target: FrameLayout?) {
        runOnMain {
            val nextHost = target ?: stageContainer
            val previousParent = textureView.parent as? ViewGroup
            if (hostContainer === nextHost && previousParent === nextHost) {
                if (!stageVisible) {
                    stageVisible = true
                    nextHost.visibility = View.VISIBLE
                }
                return@runOnMain
            }
            if (previousParent !== nextHost) {
                previousParent?.removeView(textureView)
                nextHost.clipChildren = true
                nextHost.clipToPadding = true
                nextHost.addView(
                    textureView,
                    FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        Gravity.CENTER
                    )
                )
            }
            hostContainer = nextHost
            stageVisible = true
            nextHost.visibility = View.VISIBLE
            if (boundTexturePlayer !== player) {
                player.setVideoTextureView(textureView)
                boundTexturePlayer = player
            }
            nextHost.post { updateTextureLayout(nextHost.width, nextHost.height) }
        }
    }

    fun updateEqualizerDirect(enabled: Boolean, bassPct: Int, bandsDb: List<Int>) {
        runOnMain {
            eqEnabled = enabled
            eqBassPct = bassPct.coerceIn(0, 100)
            val next = IntArray(6)
            for (i in 0 until minOf(6, bandsDb.size)) {
                next[i] = bandsDb[i].coerceIn(-12, 12)
            }
            eqBandsDb = next
            applyAudioEffects()
        }
    }

    fun updateStageRect(leftDp: Float, topDp: Float, widthDp: Float, heightDp: Float, visible: Boolean) {
        runOnMain {
            stageVisible = visible && !audioOnly && widthDp > 2f && heightDp > 2f
            if (!stageVisible) {
                stageContainer.visibility = View.INVISIBLE
                return@runOnMain
            }
            val density = context.resources.displayMetrics.density.coerceAtLeast(1f)
            val lp = (stageContainer.layoutParams as? FrameLayout.LayoutParams)
                ?: FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                )
            val newW = (widthDp * density).roundToInt().coerceAtLeast(1)
            val newH = (heightDp * density).roundToInt().coerceAtLeast(1)
            val newL = (leftDp * density).roundToInt()
            val newT = (topDp * density).roundToInt()
            if (lp.width != newW || lp.height != newH || lp.leftMargin != newL || lp.topMargin != newT) {
                lp.width = newW
                lp.height = newH
                lp.leftMargin = newL
                lp.topMargin = newT
                lp.gravity = Gravity.TOP or Gravity.START
                stageContainer.layoutParams = lp
            }
            if (stageContainer.visibility != View.VISIBLE) {
                stageContainer.visibility = View.VISIBLE
            }
            stageContainer.post { updateTextureLayout(newW, newH) }
        }
    }

    fun control(command: String, arg: String? = null) {
        runOnMain {
            when (command.lowercase()) {
                "play" -> {
                    if (player.playbackState == Player.STATE_ENDED) {
                        player.seekTo(0L)
                    }
                    player.playWhenReady = true
                    player.play()
                }
                "pause" -> player.pause()
                "toggle" -> if (player.isPlaying) player.pause() else {
                    if (player.playbackState == Player.STATE_ENDED) player.seekTo(0L)
                    player.play()
                }
                "seek_to" -> {
                    val ms = arg?.toDoubleOrNull()?.roundToLongMs() ?: return@runOnMain
                    player.seekTo(ms.coerceAtLeast(0L))
                    emitEvent("timeupdate")
                }
                "seek_ms" -> {
                    val ms = arg?.toLongOrNull() ?: return@runOnMain
                    player.seekTo(ms.coerceAtLeast(0L))
                    emitEvent("timeupdate")
                }
                "seek_by" -> {
                    val deltaMs = arg?.toDoubleOrNull()?.roundToLongMs() ?: 0L
                    val dur = player.duration.takeIf { it != C.TIME_UNSET && it > 0L } ?: Long.MAX_VALUE
                    val target = (player.currentPosition + deltaMs).coerceIn(0L, dur)
                    player.seekTo(target)
                    emitEvent("timeupdate")
                }
                "set_rate" -> {
                    currentRate = (arg?.toFloatOrNull() ?: 1.0f).coerceIn(0.25f, 3.0f)
                    player.playbackParameters = PlaybackParameters(currentRate)
                    emitEvent("state")
                }
                "set_volume" -> {
                    currentVolume = (arg?.toFloatOrNull() ?: 1.0f).coerceIn(0f, 1f)
                    player.volume = if (currentMuted) 0f else currentVolume
                }
                "set_muted" -> {
                    currentMuted = arg == "true" || arg == "1"
                    player.volume = if (currentMuted) 0f else currentVolume
                }
                "set_audio_only" -> {
                    audioOnly = arg == "true" || arg == "1"
                    if (audioOnly) {
                        stageContainer.visibility = View.INVISIBLE
                    } else if (stageVisible) {
                        stageContainer.visibility = View.VISIBLE
                    }
                }
                "set_fit" -> {
                    fitMode = arg?.lowercase()?.takeIf { it in setOf("contain", "cover", "fill") } ?: "contain"
                    updateTextureLayout()
                }
                "next_candidate" -> {
                    playStartElapsedMs = SystemClock.elapsedRealtime()
                    ttffMs = -1L
                    fallback?.tryNext("Switched source")
                }
                "stop_park" -> stopAndParkWarm()
            }
        }
    }

    fun updateEqualizer(enabled: Boolean, bassPct: Int, bandsJson: String) {
        runOnMain {
            eqEnabled = enabled
            eqBassPct = bassPct.coerceIn(0, 100)
            runCatching {
                val arr = JSONArray(bandsJson)
                val next = IntArray(6)
                for (i in 0 until minOf(6, arr.length())) {
                    next[i] = arr.optInt(i, 0).coerceIn(-12, 12)
                }
                eqBandsDb = next
            }
            applyAudioEffects()
        }
    }

    fun stopAndParkWarm() {
        runOnMain {
            activeSessionId++
            cancelPendingQualitySwitch(resetStaging = true)
            parkedPrewarmUrl = null
            switchingQualityLabel = null
            parkedWarm = true
            mainHandler.removeCallbacks(progressTicker)
            fallback?.detach()
            fallback = null
            candidates = emptyList()
            player.playWhenReady = false
            player.stop()
            player.clearMediaItems()
            stageVisible = false
            stageContainer.visibility = View.INVISIBLE
        }
    }

    fun release() {
        mainHandler.removeCallbacksAndMessages(null)
        cancelPendingQualitySwitch(resetStaging = true)
        runCatching { fallback?.detach() }
        fallback = null
        releaseAudioEffects()
        runCatching {
            player.removeListener(this)
            player.release()
        }
        runCatching {
            standbyPlayer?.release()
        }
        standbyPlayer = null
        standbyPrimaryUrl = null
    }

    override fun onRenderedFirstFrame() {
        if (!parkedWarm && ttffMs < 0L && playStartElapsedMs > 0L) {
            ttffMs = (SystemClock.elapsedRealtime() - playStartElapsedMs).coerceAtLeast(1L)
            Log.i("YPlayPerf", "Native TTFF first frame=${ttffMs}ms ready=${playerReadyMs}ms resolve=${resolveDurationMs}ms candidate=$activeCandidateIndex")
            emitEvent("state")
        }
    }

    override fun onPlaybackStateChanged(playbackState: Int) {
        if (parkedWarm) return
        if (playbackState == Player.STATE_READY) {
            if (equalizer == null && player.audioSessionId != C.AUDIO_SESSION_ID_UNSET && player.audioSessionId > 0) {
                bindAudioEffects(player.audioSessionId)
            }
            if (playerReadyMs < 0L && playStartElapsedMs > 0L) {
                playerReadyMs = (SystemClock.elapsedRealtime() - playStartElapsedMs).coerceAtLeast(1L)
            }
            if (audioOnly && ttffMs < 0L && playStartElapsedMs > 0L) {
                ttffMs = (SystemClock.elapsedRealtime() - playStartElapsedMs).coerceAtLeast(1L)
                Log.i("YPlayPerf", "Native audio-only TTFF=${ttffMs}ms candidate=$activeCandidateIndex")
            }
        }
        emitEvent(if (playbackState == Player.STATE_ENDED) "ended" else "state")
        updateTicker()
    }

    override fun onIsPlayingChanged(isPlaying: Boolean) {
        if (parkedWarm) return
        emitEvent("state")
        updateTicker()
    }

    override fun onVideoSizeChanged(size: VideoSize) {
        if (size.width > 0 && size.height > 0) {
            videoWidth = size.width
            videoHeight = size.height
            updateTextureLayout()
            emitEvent("state")
        }
    }

    override fun onAudioSessionIdChanged(audioSessionId: Int) {
        if (audioSessionId != C.AUDIO_SESSION_ID_UNSET && audioSessionId > 0) {
            bindAudioEffects(audioSessionId)
        }
    }

    override fun onPlayerError(error: PlaybackException) {
        if (parkedWarm) return
        // CandidateFallback handles automatic advancement and reports fatal exhaustion via onExhausted
        Log.w("YPlayPerf", "Player error candidate=$activeCandidateIndex: ${error.errorCodeName}", error)
    }

    private fun updateTicker() {
        mainHandler.removeCallbacks(progressTicker)
        if (!parkedWarm && player.isPlaying) {
            val intervalMs = if (subtitleCues.isNotEmpty()) 250L else 400L
            mainHandler.postDelayed(progressTicker, intervalMs)
        }
    }

    fun relayoutSurface(w: Int = hostContainer.width, h: Int = hostContainer.height) {
        updateTextureLayout(w, h)
    }

    private fun updateTextureLayout(containerW: Int = hostContainer.width, containerH: Int = hostContainer.height) {
        if (containerW <= 0 || containerH <= 0) return
        val lp = (textureView.layoutParams as? FrameLayout.LayoutParams)
            ?: FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT,
                Gravity.CENTER
            )
        if (lp.width != ViewGroup.LayoutParams.MATCH_PARENT || lp.height != ViewGroup.LayoutParams.MATCH_PARENT) {
            lp.width = ViewGroup.LayoutParams.MATCH_PARENT
            lp.height = ViewGroup.LayoutParams.MATCH_PARENT
            lp.gravity = Gravity.CENTER
            textureView.layoutParams = lp
        }
        val (sx, sy) = computeAspectScale(containerW, containerH, videoWidth, videoHeight, fitMode)
        val matrix = Matrix().apply {
            setScale(sx, sy, containerW / 2f, containerH / 2f)
        }
        textureView.setTransform(matrix)
    }

    private fun bindAudioEffects(sessionId: Int) {
        releaseAudioEffects()
        runCatching {
            equalizer = Equalizer(0, sessionId)
            bassBoost = BassBoost(0, sessionId)
            applyAudioEffects()
        }
    }

    private fun releaseAudioEffects() {
        runCatching { equalizer?.release() }
        runCatching { bassBoost?.release() }
        equalizer = null
        bassBoost = null
    }

    private fun applyAudioEffects() {
        runCatching {
            equalizer?.let { eq ->
                eq.enabled = eqEnabled
                if (eqEnabled) {
                    val bands = eq.numberOfBands.toInt()
                    val range = eq.bandLevelRange
                    val minMb = range[0].toInt()
                    val maxMb = range[1].toInt()
                    for (b in 0 until bands) {
                        val mappedIdx = if (bands <= 1) 0 else ((b.toFloat() / (bands - 1)) * 5f).roundToInt().coerceIn(0, 5)
                        val db = eqBandsDb[mappedIdx]
                        val targetMb = (db * 100).coerceIn(minMb, maxMb).toShort()
                        eq.setBandLevel(b.toShort(), targetMb)
                    }
                }
            }
            bassBoost?.let { bb ->
                bb.enabled = eqEnabled && eqBassPct > 0
                if (bb.enabled && bb.strengthSupported) {
                    val strength = (eqBassPct * 10).coerceIn(0, 1000).toShort()
                    bb.setStrength(strength)
                }
            }
        }
    }

    private fun emitEvent(type: String) {
        val durMs = player.duration.takeIf { it != C.TIME_UNSET && it > 0L } ?: 0L
        val posMs = player.currentPosition.coerceAtLeast(0L)
        val bufMs = player.bufferedPosition.coerceAtLeast(0L)
        val cue = if (subtitleCues.isNotEmpty()) {
            CueIndex.findActiveCue(subtitleCues, posMs, subtitleOffsetMs)?.text
        } else null
        lastCueText = cue

        val cand = candidates.getOrNull(activeCandidateIndex)
        val candLabel = cand?.qualityLabel?.ifBlank {
            if ((cand.height) > 0) "${cand.height}p" else cand.kind.name
        }.orEmpty()

        val timings = PlaybackTimings(
            tapElapsedMs = playStartElapsedMs,
            resolveMs = resolveDurationMs,
            playerReadyMs = playerReadyMs,
            ttffMs = ttffMs,
            cacheHit = resolveCacheHit,
            sourceLabel = resolveSourceLabel
        )
        _snapshot.value = NativePlaybackSnapshot(
            playbackSessionId = activeSessionId,
            isPlaying = !parkedWarm && player.isPlaying,
            playbackState = player.playbackState,
            positionMs = posMs,
            durationMs = durMs,
            bufferedMs = bufMs,
            videoWidth = videoWidth,
            videoHeight = videoHeight,
            isLive = isLiveStream || player.isCurrentMediaItemLive,
            playbackRate = currentRate,
            candidateIndex = activeCandidateIndex,
            candidateCount = candidates.size,
            activeLabel = candLabel,
            activeCueText = cue,
            switchingQualityLabel = switchingQualityLabel,
            timings = timings,
            lastError = lastErrorMsg
        )

        val json = JSONObject().apply {
            put("type", type)
            put("playbackState", player.playbackState)
            put("isPlaying", player.isPlaying)
            put("playWhenReady", player.playWhenReady)
            put("currentTimeSec", posMs / 1000.0)
            put("durationSec", durMs / 1000.0)
            put("bufferedSec", bufMs / 1000.0)
            put("videoWidth", videoWidth)
            put("videoHeight", videoHeight)
            put("isLive", isLiveStream || player.isCurrentMediaItemLive)
            put("playbackRate", currentRate.toDouble())
            put("candidateIndex", activeCandidateIndex)
            put("candidateCount", candidates.size)
            put("resolveMs", resolveDurationMs)
            put("readyMs", playerReadyMs)
            put("ttffMs", ttffMs)
            put("engine", "media3")
            if (cue != null) put("activeCue", cue)
        }.toString()
        onEventJson(json)
    }

    private fun emitCandidateEvent(idx: Int, cand: MediaCandidate, fallbackErr: String?) {
        Log.i("YPlayPerf", "Candidate active idx=$idx/${candidates.size} kind=${cand.kind} url=${cand.url} err=${fallbackErr ?: "none"}")
        val json = JSONObject().apply {
            put("type", "candidate")
            put("index", idx)
            put("total", candidates.size)
            put("url", cand.url)
            put("kind", cand.kind.name)
            put("label", cand.qualityLabel.ifBlank { if (cand.height > 0) "${cand.height}p" else cand.kind.name })
            if (fallbackErr != null) put("fallbackFromError", fallbackErr)
        }.toString()
        onEventJson(json)
    }

    private fun emitError(message: String, fatal: Boolean) {
        if (fatal) {
            lastErrorMsg = message
            _snapshot.value = _snapshot.value.copy(lastError = message)
        }
        val json = JSONObject().apply {
            put("type", "error")
            put("message", message)
            put("fatal", fatal)
            put("candidateIndex", activeCandidateIndex)
        }.toString()
        onEventJson(json)
    }

    private fun parseCandidates(obj: JSONObject): List<MediaCandidate> {
        val out = ArrayList<MediaCandidate>()
        val arr = obj.optJSONArray("candidates")
        if (arr != null) {
            for (i in 0 until arr.length()) {
                val cObj = arr.optJSONObject(i) ?: continue
                parseSingleCandidate(cObj)?.let { out += it }
            }
        }
        if (out.isEmpty()) {
            parseSingleCandidate(obj)?.let { out += it }
        }
        return out
    }

    private fun parseSingleCandidate(obj: JSONObject): MediaCandidate? {
        val url = obj.optSafeString("url")
        if (url.isBlank()) return null
        val kindStr = obj.optSafeString("kind", "VIDEO").uppercase()
        val kind = runCatching { MediaKind.valueOf(kindStr) }.getOrElse {
            when {
                url.contains(".m3u8", true) -> MediaKind.HLS
                url.contains(".mpd", true) -> MediaKind.DASH
                else -> MediaKind.VIDEO
            }
        }
        val headersObj = obj.optJSONObject("headers")
        val headers = LinkedHashMap<String, String>()
        if (headersObj != null) {
            val it = headersObj.keys()
            while (it.hasNext()) {
                val k = it.next()
                val v = headersObj.optSafeString(k)
                if (v.isNotBlank()) headers[k] = v
            }
        }
        return MediaCandidate(
            url = url,
            kind = kind,
            mime = obj.optSafeString("mime").takeIf { it.isNotBlank() }
                ?: obj.optSafeString("mimeType").takeIf { it.isNotBlank() },
            score = obj.optInt("score", 100),
            headers = headers,
            qualityLabel = obj.optSafeString("qualityLabel").ifBlank {
                obj.optSafeString("label").ifBlank { obj.optSafeString("quality") }
            },
            height = obj.optInt("height", 0),
            audioUrl = obj.optSafeString("audioUrl").takeIf { it.isNotBlank() }
        )
    }

    private fun runOnMain(block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            block()
        } else {
            mainHandler.post(block)
        }
    }

    private fun Double.roundToLongMs(): Long =
        if (!isFinite()) 0L else (this * 1000.0).roundToLong()
}

internal fun normalizeJsonString(raw: String?, isNull: Boolean, fallback: String = ""): String {
    if (isNull || raw == null) return fallback
    val v = raw.trim()
    return if (v.isEmpty() || v.equals("null", ignoreCase = true)) fallback else v
}

/**
 * Safely reads a string field from Android org.json.JSONObject without converting JSON NULL to "null".
 */
internal fun JSONObject.optSafeString(key: String, fallback: String = ""): String {
    if (!has(key) || isNull(key)) return fallback
    return normalizeJsonString(optString(key, ""), isNull = false, fallback = fallback)
}
