package com.yplay.player.playback

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Matrix
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import android.view.Gravity
import android.view.PixelCopy
import android.view.SurfaceView
import android.view.TextureView
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.compose.runtime.Immutable
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.common.text.CueGroup
import androidx.media3.common.util.UnstableApi
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.SeekParameters
import androidx.media3.exoplayer.analytics.AnalyticsListener
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import com.yplay.player.data.SettingsStore
import com.yplay.player.diagnostics.DiagnosticsManager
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

@Immutable
data class PlaybackTimings(
    val tapElapsedMs: Long = 0L,
    val resolveMs: Long = 0L,
    val playerReadyMs: Long = -1L,
    val ttffMs: Long = -1L,
    val cacheHit: Boolean = false,
    val sourceLabel: String = ""
)

@Immutable
data class NativePlaybackStatus(
    val playbackSessionId: Long = 0L,
    val audioSessionId: Int = 0,
    val isPlaying: Boolean = false,
    val playbackState: Int = Player.STATE_IDLE,
    val durationMs: Long = 0L,
    val videoWidth: Int = 16,
    val videoHeight: Int = 9,
    val isLive: Boolean = false,
    val playbackRate: Float = 1.0f,
    val isMuted: Boolean = false,
    val playerVolume: Float = 1.0f,
    val candidateIndex: Int = 0,
    val candidateCount: Int = 0,
    val activeLabel: String = "",
    val subtitleCuesCount: Int = 0,
    val switchingQualityLabel: String? = null,
    val timings: PlaybackTimings = PlaybackTimings(),
    val statusHint: String? = null,
    val lastError: String? = null
)

@Immutable
data class NativePlaybackSnapshot(
    val playbackSessionId: Long = 0L,
    val audioSessionId: Int = 0,
    val isPlaying: Boolean = false,
    val playbackState: Int = Player.STATE_IDLE,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val bufferedMs: Long = 0L,
    val videoWidth: Int = 16,
    val videoHeight: Int = 9,
    val isLive: Boolean = false,
    val playbackRate: Float = 1.0f,
    val isMuted: Boolean = false,
    val playerVolume: Float = 1.0f,
    val candidateIndex: Int = 0,
    val candidateCount: Int = 0,
    val activeLabel: String = "",
    val activeCueText: String? = null,
    val subtitleCuesCount: Int = 0,
    val switchingQualityLabel: String? = null,
    val timings: PlaybackTimings = PlaybackTimings(),
    val statusHint: String? = null,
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
    private val surfaceView: SurfaceView = SurfaceView(context),
    private val onEventJson: (String) -> Unit
) : Player.Listener {

    private val mainHandler = Handler(Looper.getMainLooper())
    private val cache: SimpleCache = NativeMediaCache.get(context)

    private var primaryEqProcessor: YPlayParametricEqProcessor = createEqProcessor()
    private var standbyEqProcessor: YPlayParametricEqProcessor = createEqProcessor()
    private var eqEnabled = true
    private var eqPreampDb = 0f
    private var eqAutoHeadroom = true
    private var eqBandsDb = IntArray(YPlayParametricEqProcessor.BAND_COUNT) { 0 }

    private var player: ExoPlayer = buildWarmPlayer(context.applicationContext, primaryEqProcessor)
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

    private val _status = MutableStateFlow(NativePlaybackStatus())
    val status: StateFlow<NativePlaybackStatus> = _status.asStateFlow()

    internal var emitJsonEvents: Boolean = false

    @Volatile
    private var subtitleCues: List<SubtitleCue> = emptyList()
    @Volatile
    private var subtitleOffsetMs: Long = 0L
    @Volatile
    private var embeddedCaptionsEnabled: Boolean = true
    private var embeddedCueText: String? = null
    private var lastCueText: String? = null

    private fun createEqProcessor(): YPlayParametricEqProcessor =
        YPlayParametricEqProcessor(
            onUnderrunBypass = {
                DiagnosticsManager.get(context).recordTrace(
                    "eq",
                    "underrun_bypass",
                    "3 AudioTrack underruns within 4s; EQ auto-bypassed to keep audio glitch-free"
                )
                Log.w("YPlayPerf", "YPlayParametricEqProcessor bypassed after 3 underruns")
            }
        )

    private var hostContainer: FrameLayout = stageContainer
    private var fitMode = "contain"
    private var zoomScale = 1f
    private var panOffsetX = 0f
    private var panOffsetY = 0f
    private val textureMatrix = Matrix()
    private var usingTextureStage = false
    private var videoWidth = 16
    private var videoHeight = 9
    private var audioOnly = false
    private var isLiveStream = false
    private var currentVolume = 1.0f
    private var currentCrossfadeGain = 1.0f
    private var currentMuted = false
    private var currentRate = 1.0f
    private var stageVisible = false
    private var boundStagePlayer: ExoPlayer? = null
    private var boundModeTexture: Boolean? = null

    private var playStartElapsedMs = 0L
    private var resolveDurationMs = 0L
    private var resolveCacheHit = false
    private var resolveSourceLabel = ""
    private var playerReadyMs = -1L
    private var ttffMs = -1L
    private var lastErrorMsg: String? = null
    private var statusHintMsg: String? = null
    private var activeSessionId = 0L
    private var activeCandidateIndex = 0
    private var parkedWarm = true

    private val progressTicker = object : Runnable {
        override fun run() {
            if (!parkedWarm && player.isPlaying) {
                emitEvent("timeupdate")
                val hasActiveCaptions = subtitleCues.isNotEmpty() || (embeddedCaptionsEnabled && embeddedCueText != null)
                val intervalMs = when {
                    hasActiveCaptions -> 250L
                    Build.VERSION.SDK_INT <= Build.VERSION_CODES.TIRAMISU -> 500L
                    else -> 400L
                }
                mainHandler.postDelayed(this, intervalMs)
            }
        }
    }

    init {
        stageContainer.clipChildren = true
        stageContainer.clipToPadding = true
        stageContainer.visibility = View.INVISIBLE
        surfaceView.visibility = View.VISIBLE
        textureView.visibility = View.INVISIBLE
        player.addListener(this)
        bindStageToActivePlayer(force = true)
        player.prepare()
    }

    private fun shouldUseTextureMode(): Boolean = zoomScale > 1.02f || fitMode == "cover" || fitMode == "fill"

    private fun bindStageToPlayer(target: ExoPlayer, force: Boolean = false) {
        val wantTexture = shouldUseTextureMode()
        if (!force && boundStagePlayer === target && boundModeTexture == wantTexture) return
        if (wantTexture) {
            surfaceView.visibility = View.INVISIBLE
            textureView.visibility = View.VISIBLE
            target.setVideoSurfaceView(null)
            target.setVideoTextureView(textureView)
        } else {
            textureMatrix.reset()
            textureView.setTransform(textureMatrix)
            textureView.visibility = View.INVISIBLE
            surfaceView.visibility = View.VISIBLE
            target.setVideoTextureView(null)
            target.setVideoSurfaceView(surfaceView)
        }
        usingTextureStage = wantTexture
        boundStagePlayer = target
        boundModeTexture = wantTexture
        applyVideoSize(target.videoSize)
    }

    private fun bindStageToActivePlayer(force: Boolean = false) = bindStageToPlayer(player, force)

    private fun unbindPlayerSurface(p: ExoPlayer?) {
        if (p == null) return
        p.setVideoTextureView(null)
        p.setVideoSurfaceView(null)
        if (boundStagePlayer === p) {
            boundStagePlayer = null
            boundModeTexture = null
        }
    }

    private fun applyVideoTrackEnabled(targetPlayer: ExoPlayer, enabled: Boolean) {
        runCatching {
            val current = targetPlayer.trackSelectionParameters
            val alreadyDisabled = current.disabledTrackTypes.contains(C.TRACK_TYPE_VIDEO)
            if (alreadyDisabled == !enabled) return
            targetPlayer.trackSelectionParameters = current.buildUpon()
                .setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, !enabled)
                .build()
        }
    }

    /**
     * Disables video track decoding and segment fetching while the app is backgrounded (non-PiP)
     * or in audio-only mode to cut mobile data and battery drain.
     */
    fun setBackgroundVideoSuspended(suspended: Boolean) {
        runOnMain {
            val shouldEnableVideo = !audioOnly && !suspended
            applyVideoTrackEnabled(player, shouldEnableVideo)
            if (suspended) {
                stageContainer.visibility = View.INVISIBLE
            } else if (stageVisible && !audioOnly) {
                stageContainer.visibility = View.VISIBLE
            }
        }
    }

    private fun buildWarmPlayer(appCtx: Context, eqProcessor: YPlayParametricEqProcessor): ExoPlayer {
        val s = SettingsStore.get(appCtx).current
        val isLegacyOrLowRam = s.lowRamBuffer || Build.VERSION.SDK_INT <= Build.VERSION_CODES.TIRAMISU
        val maxBufMs = if (isLegacyOrLowRam) {
            minOf(s.maxBufferSec * 1000, 24_000).coerceAtLeast(10_000)
        } else {
            (s.maxBufferSec * 1000).coerceIn(15_000, 120_000)
        }
        val minBufMs = minOf(maxBufMs, maxOf(10_000, maxBufMs / 3))
        val rebufferMs = s.startBufferMs.coerceIn(500, 5000)
        val playStartMs = minOf(rebufferMs, 350).coerceAtLeast(100)

        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(
                minBufMs,
                maxBufMs,
                playStartMs,
                rebufferMs
            )
            .setBackBuffer(if (s.lowRamBuffer) 15_000 else 30_000, true)
            .setPrioritizeTimeOverSizeThresholds(true)
            .build()

        val renderersFactory = object : DefaultRenderersFactory(appCtx) {
            override fun buildAudioSink(
                context: Context,
                enableFloatOutput: Boolean,
                enableAudioTrackPlaybackParams: Boolean
            ): AudioSink {
                return DefaultAudioSink.Builder(context)
                    .setEnableFloatOutput(true)
                    .setEnableAudioTrackPlaybackParams(enableAudioTrackPlaybackParams)
                    .setAudioProcessors(arrayOf(eqProcessor))
                    .build()
            }
        }.setEnableDecoderFallback(true)

        val audioAttrs = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
            .build()

        val exo = ExoPlayer.Builder(appCtx, renderersFactory)
            .setLoadControl(loadControl)
            .setSeekParameters(SeekParameters.CLOSEST_SYNC)
            .setHandleAudioBecomingNoisy(true)
            .setAudioAttributes(audioAttrs, true)
            .build()
        exo.addAnalyticsListener(object : AnalyticsListener {
            override fun onAudioUnderrun(
                eventTime: AnalyticsListener.EventTime,
                bufferSize: Int,
                bufferSizeMs: Long,
                elapsedSinceLastFeedMs: Long
            ) {
                eqProcessor.recordAudioTrackUnderrun()
            }
        })
        return exo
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

    fun getSubtitleCuesSnapshot(): List<SubtitleCue> = subtitleCues

    fun getActiveCandidateHeaders(): Map<String, String> =
        candidates.getOrNull(activeCandidateIndex)?.headers ?: emptyMap()

    fun setEmbeddedCaptionsEnabled(enabled: Boolean) {
        embeddedCaptionsEnabled = enabled
        if (!enabled) embeddedCueText = null
        runOnMain { emitEvent("cue") }
    }

    fun setCrossfadeMultiplier(multiplier: Float) {
        runOnMain {
            currentCrossfadeGain = multiplier.coerceIn(0f, 1f)
            player.volume = if (currentMuted) 0f else (currentVolume * currentCrossfadeGain).coerceIn(0f, 1f)
        }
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
                bindStageToActivePlayer()
                player.setMediaSource(primary.toMediaSource(cache, context.applicationContext))
                player.prepare()
                return@runOnMain
            }
            if (standbyPrimaryUrl == primary.url && standbyPlayer != null) return@runOnMain
            standbyPrimaryUrl = primary.url
            val warm = standbyPlayer ?: buildWarmPlayer(context.applicationContext, standbyEqProcessor).also {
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
        applyVideoTrackEnabled(player, !isAudioOnly)
        isLiveStream = live
        fitMode = desiredFit.ifBlank { "contain" }
        zoomScale = 1f
        panOffsetX = 0f
        panOffsetY = 0f
        currentRate = rate.coerceIn(0.25f, 3.0f)
        currentMuted = muted
        currentVolume = vol.coerceIn(0f, 1f)

        playStartElapsedMs = SystemClock.elapsedRealtime()
        playerReadyMs = -1L
        ttffMs = -1L
        lastErrorMsg = null
        statusHintMsg = null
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
            bindStageToActivePlayer()
            player.playWhenReady = true
            player.play()
            if (player.playbackState == Player.STATE_READY) {
                playerReadyMs = (SystemClock.elapsedRealtime() - playStartElapsedMs).coerceAtLeast(1L)
                if (ttffMs < 0L) ttffMs = playerReadyMs
                Log.i("YPlayPerf", "Parked prewarm TTFF=${ttffMs}ms resolve=${resolveDurationMs}ms cache=$resolveCacheHit")
            }
            fallback = CandidateFallback(
                player = player,
                rawCandidates = candidates,
                cache = cache,
                context = context.applicationContext,
                startPositionMs = C.TIME_UNSET,
                isLiveStream = live,
                onCandidateActive = { idx, cand, fallbackErr ->
                    if (session != activeSessionId) return@CandidateFallback
                    activeCandidateIndex = idx
                    statusHintMsg = fallbackErr
                    if (cand.url.startsWith("http", ignoreCase = true)) {
                        SharedHttpClient.instance.preconnectHost(cand.url)
                    }
                    emitCandidateEvent(idx, cand, fallbackErr)
                    if (fallbackErr != null) emitEvent("state")
                },
                onRetrying = { msg ->
                    if (session != activeSessionId) return@CandidateFallback
                    statusHintMsg = msg
                    emitEvent("state")
                },
                onExhausted = { err ->
                    if (session != activeSessionId) return@CandidateFallback
                    statusHintMsg = null
                    emitError(err, fatal = true)
                }
            ).also { it.attachToAlreadyPrepared(activeCandidateIndex) }
            updateTextureLayout()
            emitCandidateEvent(activeCandidateIndex, candidates[activeCandidateIndex], null)
            emitEvent("state")
            updateTicker()
            return
        }

        if (matchedWarmSwap) {
            val oldPlayer = player
            oldPlayer.removeListener(this)
            unbindPlayerSurface(oldPlayer)

            player = readyStandby
            standbyPlayer = oldPlayer
            standbyPrimaryUrl = null
            val oldEq = primaryEqProcessor
            primaryEqProcessor = standbyEqProcessor
            standbyEqProcessor = oldEq

            player.addListener(this)
            player.playbackParameters = PlaybackParameters(currentRate)
            player.volume = if (currentMuted) 0f else currentVolume
            applyAudioEffects()
            bindStageToActivePlayer(force = true)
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
                rawCandidates = candidates,
                cache = cache,
                context = context.applicationContext,
                startPositionMs = C.TIME_UNSET,
                isLiveStream = live,
                onCandidateActive = { idx, cand, fallbackErr ->
                    if (session != activeSessionId) return@CandidateFallback
                    activeCandidateIndex = idx
                    statusHintMsg = fallbackErr
                    if (cand.url.startsWith("http", ignoreCase = true)) {
                        SharedHttpClient.instance.preconnectHost(cand.url)
                    }
                    emitCandidateEvent(idx, cand, fallbackErr)
                    if (fallbackErr != null) emitEvent("state")
                },
                onRetrying = { msg ->
                    if (session != activeSessionId) return@CandidateFallback
                    statusHintMsg = msg
                    emitEvent("state")
                },
                onExhausted = { err ->
                    if (session != activeSessionId) return@CandidateFallback
                    statusHintMsg = null
                    emitError(err, fatal = true)
                }
            ).also { it.attachToAlreadyPrepared(activeCandidateIndex) }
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
            rawCandidates = candidates,
            cache = cache,
            context = context.applicationContext,
            startPositionMs = if (startPositionMs > 0L) startPositionMs else C.TIME_UNSET,
            isLiveStream = live,
            onCandidateActive = { idx, cand, fallbackErr ->
                if (session != activeSessionId) return@CandidateFallback
                activeCandidateIndex = idx
                statusHintMsg = fallbackErr
                SharedHttpClient.instance.preconnectHost(cand.url)
                emitCandidateEvent(idx, cand, fallbackErr)
                if (fallbackErr != null) emitEvent("state")
            },
            onRetrying = { msg ->
                if (session != activeSessionId) return@CandidateFallback
                statusHintMsg = msg
                emitEvent("state")
            },
            onExhausted = { err ->
                if (session != activeSessionId) return@CandidateFallback
                statusHintMsg = null
                emitError(err, fatal = true)
            }
        )

        player.playbackParameters = PlaybackParameters(currentRate)
        player.volume = if (currentMuted) 0f else (currentVolume * currentCrossfadeGain).coerceIn(0f, 1f)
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
            val staging = standbyPlayer ?: buildWarmPlayer(context.applicationContext, standbyEqProcessor).also {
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
                        unbindPlayerSurface(oldPlayer)
                        fallback?.detach()

                        candidates = newCandidates
                        activeCandidateIndex = targetIndex
                        audioOnly = isAudioOnly
                        switchingQualityLabel = null
                        standbyPrimaryUrl = null

                        player = staging
                        standbyPlayer = oldPlayer
                        val oldEq = primaryEqProcessor
                        primaryEqProcessor = standbyEqProcessor
                        standbyEqProcessor = oldEq
                        oldPlayer.playWhenReady = false
                        oldPlayer.stop()
                        oldPlayer.clearMediaItems()

                        player.addListener(this@NativeMediaEngine)
                        if (!isAudioOnly) {
                            bindStageToActivePlayer(force = true)
                        } else {
                            unbindPlayerSurface(player)
                        }
                        player.playbackParameters = PlaybackParameters(currentRate)
                        player.volume = if (currentMuted) 0f else currentVolume
                        applyAudioEffects()

                        fallback = CandidateFallback(
                            player = player,
                            rawCandidates = candidates,
                            cache = cache,
                            context = context.applicationContext,
                            startPositionMs = C.TIME_UNSET,
                            isLiveStream = isLiveStream,
                            onCandidateActive = { idx, c, err ->
                                if (session != activeSessionId) return@CandidateFallback
                                activeCandidateIndex = idx
                                statusHintMsg = err
                                emitCandidateEvent(idx, c, err)
                                if (err != null) emitEvent("state")
                            },
                            onRetrying = { msg ->
                                if (session != activeSessionId) return@CandidateFallback
                                statusHintMsg = msg
                                emitEvent("state")
                            },
                            onExhausted = { err ->
                                if (session != activeSessionId) return@CandidateFallback
                                statusHintMsg = null
                                emitError(err, fatal = true)
                            }
                        ).also { it.attachToAlreadyPrepared(activeCandidateIndex) }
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

    fun captureFrameBitmap(): Bitmap? {
        if (!textureView.isAvailable) return null
        return runCatching { textureView.bitmap }.getOrNull()
    }

    fun captureFrameBitmapAsync(onResult: (Bitmap?) -> Unit) {
        runOnMain {
            if (!usingTextureStage && surfaceView.holder.surface.isValid && surfaceView.width > 0 && surfaceView.height > 0) {
                val targetW = surfaceView.width.coerceIn(1, 1920)
                val targetH = surfaceView.height.coerceIn(1, 1920)
                val bmp = Bitmap.createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888)
                runCatching {
                    PixelCopy.request(surfaceView, bmp, { status ->
                        mainHandler.post {
                            if (status == PixelCopy.SUCCESS) {
                                onResult(bmp)
                            } else {
                                bmp.recycle()
                                onResult(null)
                            }
                        }
                    }, mainHandler)
                }.onFailure {
                    bmp.recycle()
                    onResult(captureFrameBitmap())
                }
            } else {
                onResult(captureFrameBitmap())
            }
        }
    }

    fun setInteractiveZoom(scale: Float, panX: Float = 0f, panY: Float = 0f) {
        runOnMain {
            val clampedScale = scale.coerceIn(1.0f, 2.5f)
            zoomScale = clampedScale
            panOffsetX = if (clampedScale <= 1.02f) 0f else panX
            panOffsetY = if (clampedScale <= 1.02f) 0f else panY
            bindStageToActivePlayer()
            updateTextureLayout()
        }
    }

    /** Moves the paired hybrid SurfaceView + TextureView host cleanly into a Compose AndroidView container. */
    fun attachHostContainer(target: FrameLayout?) {
        runOnMain {
            val nextHost = target ?: stageContainer
            val prevSurfaceParent = surfaceView.parent as? ViewGroup
            val prevTextureParent = textureView.parent as? ViewGroup
            if (hostContainer === nextHost && prevSurfaceParent === nextHost && prevTextureParent === nextHost) {
                if (!stageVisible) {
                    stageVisible = true
                    nextHost.visibility = View.VISIBLE
                }
                return@runOnMain
            }
            if (prevSurfaceParent !== nextHost) {
                prevSurfaceParent?.removeView(surfaceView)
                nextHost.clipChildren = true
                nextHost.clipToPadding = true
                nextHost.addView(
                    surfaceView,
                    FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        Gravity.CENTER
                    )
                )
            }
            if (prevTextureParent !== nextHost) {
                prevTextureParent?.removeView(textureView)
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
            bindStageToActivePlayer(force = true)
            nextHost.post { updateTextureLayout(nextHost.width, nextHost.height) }
        }
    }

    fun updateEqualizerDirect(
        enabled: Boolean,
        preampDb: Float,
        autoHeadroom: Boolean,
        bandsDb: List<Int>
    ) {
        runOnMain {
            eqEnabled = enabled
            eqPreampDb = preampDb.coerceIn(-12f, 12f)
            eqAutoHeadroom = autoHeadroom
            val next = IntArray(YPlayParametricEqProcessor.BAND_COUNT)
            for (i in 0 until YPlayParametricEqProcessor.BAND_COUNT) {
                next[i] = bandsDb.getOrElse(i) { 0 }.coerceIn(-12, 12)
            }
            eqBandsDb = next
            primaryEqProcessor.resetUnderrunBypass()
            standbyEqProcessor.resetUnderrunBypass()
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
                    player.volume = if (currentMuted) 0f else (currentVolume * currentCrossfadeGain).coerceIn(0f, 1f)
                }
                "set_muted" -> {
                    currentMuted = arg == "true" || arg == "1"
                    player.volume = if (currentMuted) 0f else (currentVolume * currentCrossfadeGain).coerceIn(0f, 1f)
                }
                "set_audio_only" -> {
                    audioOnly = arg == "true" || arg == "1"
                    applyVideoTrackEnabled(player, !audioOnly)
                    if (audioOnly) {
                        stageContainer.visibility = View.INVISIBLE
                    } else if (stageVisible) {
                        stageContainer.visibility = View.VISIBLE
                    }
                }
                "set_fit" -> {
                    fitMode = arg?.lowercase()?.takeIf { it in setOf("contain", "cover", "fill") } ?: "contain"
                    bindStageToActivePlayer()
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

    fun updateEqualizer(enabled: Boolean, preampDb: Float, autoHeadroom: Boolean, bandsJson: String) {
        runOnMain {
            eqEnabled = enabled
            eqPreampDb = preampDb.coerceIn(-12f, 12f)
            eqAutoHeadroom = autoHeadroom
            runCatching {
                val arr = JSONArray(bandsJson)
                val next = IntArray(YPlayParametricEqProcessor.BAND_COUNT)
                for (i in 0 until minOf(YPlayParametricEqProcessor.BAND_COUNT, arr.length())) {
                    next[i] = arr.optInt(i, 0).coerceIn(-12, 12)
                }
                eqBandsDb = next
            }
            primaryEqProcessor.resetUnderrunBypass()
            standbyEqProcessor.resetUnderrunBypass()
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

    private fun applyVideoSize(size: VideoSize): Boolean {
        if (size.width <= 0 || size.height <= 0) return false
        @Suppress("DEPRECATION")
        val rot = size.unappliedRotationDegrees
        val (dispW, dispH) = effectiveDisplayVideoDimensions(
            rawW = size.width,
            rawH = size.height,
            pixelWidthHeightRatio = size.pixelWidthHeightRatio,
            unappliedRotationDegrees = rot
        )
        val changed = dispW != videoWidth || dispH != videoHeight
        videoWidth = dispW
        videoHeight = dispH
        return changed
    }

    override fun onPlaybackStateChanged(playbackState: Int) {
        if (parkedWarm) return
        if (playbackState == Player.STATE_READY) {
            statusHintMsg = null
            lastErrorMsg = null
            applyAudioEffects()
            if (applyVideoSize(player.videoSize)) {
                updateTextureLayout()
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
        if (applyVideoSize(size)) {
            updateTextureLayout()
            emitEvent("state")
        } else if (size.width > 0 && size.height > 0) {
            updateTextureLayout()
        }
    }

    override fun onAudioSessionIdChanged(audioSessionId: Int) {
        if (audioSessionId != C.AUDIO_SESSION_ID_UNSET && audioSessionId > 0) {
            applyAudioEffects()
            if (!parkedWarm) emitEvent("state")
        }
    }

    override fun onCues(cueGroup: CueGroup) {
        if (parkedWarm) return
        val txt = cueGroup.cues.mapNotNull { it.text?.toString()?.trim() }
            .filter { it.isNotBlank() }
            .joinToString("\n")
            .ifBlank { null }
        embeddedCueText = if (embeddedCaptionsEnabled) txt else null
        emitEvent("cue")
    }

    override fun onPlayerError(error: PlaybackException) {
        if (parkedWarm) return
        Log.w("YPlayPerf", "Player error candidate=$activeCandidateIndex: ${error.errorCodeName}", error)
        if (fallback == null) {
            emitError(error.errorCodeName, fatal = true)
        }
    }

    private fun updateTicker() {
        mainHandler.removeCallbacks(progressTicker)
        if (!parkedWarm && player.isPlaying) {
            val intervalMs = if (subtitleCues.isNotEmpty()) 250L else 400L
            mainHandler.postDelayed(progressTicker, intervalMs)
        }
    }

    fun relayoutSurface(w: Int = hostContainer.width, h: Int = hostContainer.height) {
        if (hostContainer.isInLayout) {
            hostContainer.post { updateTextureLayout(hostContainer.width, hostContainer.height) }
        } else {
            updateTextureLayout(w, h)
        }
    }

    private fun updateTextureLayout(containerW: Int = hostContainer.width, containerH: Int = hostContainer.height) {
        if (containerW <= 0 || containerH <= 0) return
        val (sx, sy) = computeAspectScale(containerW, containerH, videoWidth, videoHeight, fitMode)
        if (usingTextureStage) {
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
                if (hostContainer.isInLayout) {
                    hostContainer.post { textureView.layoutParams = lp }
                } else {
                    textureView.layoutParams = lp
                }
            }
            val totalSx = sx * zoomScale
            val totalSy = sy * zoomScale
            val maxPanX = (containerW * (zoomScale - 1f) * 0.5f).coerceAtLeast(0f)
            val maxPanY = (containerH * (zoomScale - 1f) * 0.5f).coerceAtLeast(0f)
            val tx = panOffsetX.coerceIn(-maxPanX, maxPanX)
            val ty = panOffsetY.coerceIn(-maxPanY, maxPanY)
            textureMatrix.reset()
            textureMatrix.setScale(totalSx, totalSy, containerW / 2f, containerH / 2f)
            textureMatrix.postTranslate(tx, ty)
            textureView.setTransform(textureMatrix)
            textureView.invalidate()
        } else {
            val targetW = (containerW * sx).roundToInt().coerceIn(1, containerW)
            val targetH = (containerH * sy).roundToInt().coerceIn(1, containerH)
            val lp = (surfaceView.layoutParams as? FrameLayout.LayoutParams)
                ?: FrameLayout.LayoutParams(targetW, targetH, Gravity.CENTER)
            if (lp.width != targetW || lp.height != targetH || lp.gravity != Gravity.CENTER) {
                lp.width = targetW
                lp.height = targetH
                lp.gravity = Gravity.CENTER
                if (hostContainer.isInLayout) {
                    hostContainer.post {
                        surfaceView.layoutParams = lp
                        surfaceView.requestLayout()
                    }
                } else {
                    surfaceView.layoutParams = lp
                    surfaceView.requestLayout()
                }
            }
        }
    }

    private fun applyAudioEffects() {
        val list = eqBandsDb.toList()
        primaryEqProcessor.updateParams(eqEnabled, eqPreampDb, eqAutoHeadroom, list)
        standbyEqProcessor.updateParams(eqEnabled, eqPreampDb, eqAutoHeadroom, list)
    }

    private fun emitEvent(type: String) {
        val durMs = player.duration.takeIf { it != C.TIME_UNSET && it > 0L } ?: 0L
        val posMs = player.currentPosition.coerceAtLeast(0L)
        val bufMs = player.bufferedPosition.coerceAtLeast(0L)
        val cue = when {
            subtitleCues.isNotEmpty() -> CueIndex.findActiveCue(subtitleCues, posMs, subtitleOffsetMs)?.text
            embeddedCaptionsEnabled -> embeddedCueText
            else -> null
        }
        lastCueText = cue

        val cand = candidates.getOrNull(activeCandidateIndex)
        val candLabel = cand?.qualityLabel?.ifBlank {
            if ((cand.height) > 0) "${cand.height}p" else cand.kind.name
        }.orEmpty()
        val sessionId = player.audioSessionId.takeIf { it != C.AUDIO_SESSION_ID_UNSET && it > 0 } ?: 0

        val timings = PlaybackTimings(
            tapElapsedMs = playStartElapsedMs,
            resolveMs = resolveDurationMs,
            playerReadyMs = playerReadyMs,
            ttffMs = ttffMs,
            cacheHit = resolveCacheHit,
            sourceLabel = resolveSourceLabel
        )
        _status.value = NativePlaybackStatus(
            playbackSessionId = activeSessionId,
            audioSessionId = sessionId,
            isPlaying = !parkedWarm && player.isPlaying,
            playbackState = player.playbackState,
            durationMs = durMs,
            videoWidth = videoWidth,
            videoHeight = videoHeight,
            isLive = isLiveStream || player.isCurrentMediaItemLive,
            playbackRate = currentRate,
            isMuted = currentMuted,
            playerVolume = player.volume,
            candidateIndex = activeCandidateIndex,
            candidateCount = candidates.size,
            activeLabel = candLabel,
            subtitleCuesCount = subtitleCues.size,
            switchingQualityLabel = switchingQualityLabel,
            timings = timings,
            statusHint = statusHintMsg,
            lastError = lastErrorMsg
        )
        _snapshot.value = NativePlaybackSnapshot(
            playbackSessionId = activeSessionId,
            audioSessionId = sessionId,
            isPlaying = !parkedWarm && player.isPlaying,
            playbackState = player.playbackState,
            positionMs = posMs,
            durationMs = durMs,
            bufferedMs = bufMs,
            videoWidth = videoWidth,
            videoHeight = videoHeight,
            isLive = isLiveStream || player.isCurrentMediaItemLive,
            playbackRate = currentRate,
            isMuted = currentMuted,
            playerVolume = player.volume,
            candidateIndex = activeCandidateIndex,
            candidateCount = candidates.size,
            activeLabel = candLabel,
            activeCueText = cue,
            subtitleCuesCount = subtitleCues.size,
            switchingQualityLabel = switchingQualityLabel,
            timings = timings,
            statusHint = statusHintMsg,
            lastError = lastErrorMsg
        )

        if (!emitJsonEvents) return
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
        if (!emitJsonEvents) return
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
            _status.value = _status.value.copy(lastError = message)
            _snapshot.value = _snapshot.value.copy(lastError = message)
            DiagnosticsManager.get(context).recordFeatureFailure(
                area = "Player",
                summary = message,
                detail = "candidate=$activeCandidateIndex label=${candidates.getOrNull(activeCandidateIndex)?.qualityLabel.orEmpty()}"
            )
        }
        if (!emitJsonEvents) return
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
