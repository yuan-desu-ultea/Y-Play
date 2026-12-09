package com.yplay.player.playback

import android.content.Context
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
import androidx.media3.exoplayer.ExoPlayer
import com.yplay.player.extract.MediaCandidate
import com.yplay.player.extract.MediaKind
import com.yplay.player.extractor.OkHttpDownloader
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import kotlin.math.roundToInt
import kotlin.math.roundToLong

/**
 * Process-wide bounded disk cache for direct Media3 HTTP/HLS/DASH byte-range reads.
 * Keeps up to 200 MB of stream segments across plays without double-copying through localhost.
 */
@androidx.annotation.OptIn(UnstableApi::class)
object NativeMediaCache {
    private const val MAX_BYTES = 200L * 1024L * 1024L
    private const val DIR_NAME = "media3_stream_cache"

    @Volatile
    private var instance: SimpleCache? = null

    fun get(context: Context): SimpleCache {
        instance?.let { return it }
        synchronized(this) {
            instance?.let { return it }
            val appCtx = context.applicationContext
            val dir = File(appCtx.cacheDir, DIR_NAME).apply { mkdirs() }
            val cache = SimpleCache(
                dir,
                LeastRecentlyUsedCacheEvictor(MAX_BYTES),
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
            put("maxBytes", MAX_BYTES)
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

    private val player: ExoPlayer = buildWarmPlayer(context.applicationContext)
    private var fallback: CandidateFallback? = null
    private var candidates: List<MediaCandidate> = emptyList()

    private var equalizer: Equalizer? = null
    private var bassBoost: BassBoost? = null
    private var eqEnabled = false
    private var eqBassPct = 0
    private var eqBandsDb = intArrayOf(0, 0, 0, 0, 0, 0)

    private var fitMode = "contain"
    private var videoWidth = 16
    private var videoHeight = 9
    private var audioOnly = false
    private var isLiveStream = false
    private var currentVolume = 1.0f
    private var currentMuted = false
    private var currentRate = 1.0f
    private var stageVisible = false

    private var playStartElapsedMs = 0L
    private var ttffMs = -1L
    private var activeSessionId = 0L
    private var activeCandidateIndex = 0
    private var parkedWarm = true

    private val progressTicker = object : Runnable {
        override fun run() {
            if (!parkedWarm && player.isPlaying) {
                emitEvent("timeupdate")
                mainHandler.postDelayed(this, 250L)
            }
        }
    }

    init {
        stageContainer.clipChildren = true
        stageContainer.clipToPadding = true
        stageContainer.visibility = View.GONE
        player.addListener(this)
        player.setVideoTextureView(textureView)
        player.prepare()
    }

    private fun buildWarmPlayer(appCtx: Context): ExoPlayer {
        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(
                15_000, // minBufferMs
                45_000, // maxBufferMs
                250,    // bufferForPlaybackMs -> fast initial start
                1_000   // bufferForPlaybackAfterRebufferMs
            )
            .setPrioritizeTimeOverSizeThresholds(true)
            .build()

        val audioAttrs = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
            .build()

        return ExoPlayer.Builder(appCtx)
            .setLoadControl(loadControl)
            .setHandleAudioBecomingNoisy(true)
            .setAudioAttributes(audioAttrs, true)
            .build()
    }

    fun isPlaying(): Boolean = !parkedWarm && player.isPlaying

    fun playFromSpecJson(specJson: String) {
        runOnMain {
            val obj = runCatching { JSONObject(specJson) }.getOrElse { return@runOnMain }
            val parsedCandidates = parseCandidates(obj)
            if (parsedCandidates.isEmpty()) {
                emitError("No playable candidate supplied", fatal = true)
                return@runOnMain
            }

            activeSessionId++
            val session = activeSessionId
            parkedWarm = false
            candidates = parsedCandidates
            activeCandidateIndex = obj.optInt("initialIndex", 0).coerceIn(0, candidates.lastIndex)
            val startPosMs = obj.optLong("startPositionMs", 0L).coerceAtLeast(0L)
            audioOnly = obj.optBoolean("audioOnly", false)
            isLiveStream = obj.optBoolean("isLive", false)
            fitMode = obj.optString("fitMode", fitMode).ifBlank { "contain" }
            currentRate = obj.optDouble("playbackRate", 1.0).toFloat().coerceIn(0.25f, 3.0f)
            currentMuted = obj.optBoolean("muted", false)
            currentVolume = obj.optDouble("volume", 1.0).toFloat().coerceIn(0f, 1f)

            playStartElapsedMs = SystemClock.elapsedRealtime()
            ttffMs = -1L

            // Preconnect host TLS before MediaSource opens socket
            OkHttpDownloader.instance.preconnectHost(candidates[activeCandidateIndex].url)

            fallback?.detach()
            fallback = CandidateFallback(
                player = player,
                candidates = candidates,
                cache = cache,
                context = context.applicationContext,
                startPositionMs = if (startPosMs > 0L) startPosMs else C.TIME_UNSET,
                onCandidateActive = { idx, cand, fallbackErr ->
                    if (session != activeSessionId) return@CandidateFallback
                    activeCandidateIndex = idx
                    OkHttpDownloader.instance.preconnectHost(cand.url)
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

    fun updateStageRect(leftDp: Float, topDp: Float, widthDp: Float, heightDp: Float, visible: Boolean) {
        runOnMain {
            stageVisible = visible && !audioOnly && widthDp > 2f && heightDp > 2f
            if (!stageVisible) {
                stageContainer.visibility = View.GONE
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
                        stageContainer.visibility = View.GONE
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
            parkedWarm = true
            mainHandler.removeCallbacks(progressTicker)
            fallback?.detach()
            fallback = null
            candidates = emptyList()
            player.playWhenReady = false
            player.stop()
            player.clearMediaItems()
            stageVisible = false
            stageContainer.visibility = View.GONE
        }
    }

    fun release() {
        mainHandler.removeCallbacksAndMessages(null)
        runCatching { fallback?.detach() }
        fallback = null
        releaseAudioEffects()
        runCatching {
            player.removeListener(this)
            player.release()
        }
    }

    override fun onRenderedFirstFrame() {
        if (!parkedWarm && ttffMs < 0L && playStartElapsedMs > 0L) {
            ttffMs = (SystemClock.elapsedRealtime() - playStartElapsedMs).coerceAtLeast(1L)
            Log.i("YPlayPerf", "Native TTFF first frame=${ttffMs}ms candidate=$activeCandidateIndex")
            emitEvent("state")
        }
    }

    override fun onPlaybackStateChanged(playbackState: Int) {
        if (parkedWarm) return
        if (playbackState == Player.STATE_READY && audioOnly && ttffMs < 0L && playStartElapsedMs > 0L) {
            ttffMs = (SystemClock.elapsedRealtime() - playStartElapsedMs).coerceAtLeast(1L)
            Log.i("YPlayPerf", "Native audio-only TTFF=${ttffMs}ms candidate=$activeCandidateIndex")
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
            mainHandler.postDelayed(progressTicker, 250L)
        }
    }

    private fun updateTextureLayout(containerW: Int = stageContainer.width, containerH: Int = stageContainer.height) {
        if (containerW <= 0 || containerH <= 0) return
        val vw = videoWidth.coerceAtLeast(1)
        val vh = videoHeight.coerceAtLeast(1)
        val containerRatio = containerW.toFloat() / containerH.toFloat()
        val videoRatio = vw.toFloat() / vh.toFloat()

        val (targetW, targetH) = when (fitMode) {
            "fill" -> containerW to containerH
            "cover" -> {
                if (videoRatio > containerRatio) {
                    (containerH * videoRatio).roundToInt() to containerH
                } else {
                    containerW to (containerW / videoRatio).roundToInt()
                }
            }
            else -> { // contain
                if (videoRatio > containerRatio) {
                    containerW to (containerW / videoRatio).roundToInt()
                } else {
                    (containerH * videoRatio).roundToInt() to containerH
                }
            }
        }

        val lp = (textureView.layoutParams as? FrameLayout.LayoutParams)
            ?: FrameLayout.LayoutParams(targetW, targetH, Gravity.CENTER)
        if (lp.width != targetW || lp.height != targetH || lp.gravity != Gravity.CENTER) {
            lp.width = targetW
            lp.height = targetH
            lp.gravity = Gravity.CENTER
            textureView.layoutParams = lp
        }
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
            put("ttffMs", ttffMs)
            put("engine", "media3")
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
