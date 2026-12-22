package com.yplay.player.playback

import android.content.Context
import android.os.Handler
import android.os.Looper
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.HttpDataSource
import androidx.media3.datasource.cache.Cache
import androidx.media3.datasource.cache.CacheDataSink
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.dash.DashMediaSource
import androidx.media3.exoplayer.hls.HlsMediaSource
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.source.MergingMediaSource
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import androidx.media3.extractor.DefaultExtractorsFactory
import com.yplay.player.extract.MediaCandidate
import com.yplay.player.extract.MediaKind
import com.yplay.player.extractor.SharedHttpClient
import com.yplay.player.extractor.StreamPicker
import java.io.IOException
import kotlin.math.roundToInt

/**
 * Returns true if the URL is a valid playable stream/local URI (rejects browser-only blob:/data: schemes).
 */
fun isPlayableMediaUri(rawUrl: String): Boolean {
    val u = rawUrl.trim()
    val low = u.lowercase()
    if (low.isEmpty() || low.startsWith("blob:") || low.startsWith("data:") || low.startsWith("javascript:")) {
        return false
    }
    return low.startsWith("http://") ||
        low.startsWith("https://") ||
        low.startsWith("content://") ||
        low.startsWith("file://") ||
        low.startsWith("/")
}

/**
 * Extracts HTTP status code + short reason from Media3 exceptions when upstream returns HTTP errors.
 */
@androidx.annotation.OptIn(UnstableApi::class)
fun extractHttpErrorCode(error: PlaybackException): Int? {
    var cur: Throwable? = error
    var hops = 0
    while (cur != null && hops++ < 8) {
        if (cur is HttpDataSource.InvalidResponseCodeException) {
            return cur.responseCode
        }
        cur = cur.cause
    }
    return null
}

/**
 * Builds a Media3 source carrying sanitized per-host headers directly via shared OkHttp HTTP/2 pool
 * and optional disk SimpleCache (B5).
 */
@androidx.annotation.OptIn(UnstableApi::class)
fun MediaCandidate.toMediaSource(cache: Cache? = null, context: Context): MediaSource {
    require(isPlayableMediaUri(url)) { "Unsupported stream URI scheme: ${url.take(24)}" }

    val pageRef = headers.entries.firstOrNull { it.key.equals("Referer", ignoreCase = true) }?.value
    val cleaned = StreamPicker.sanitizeStreamHeaders(headers, pageUrl = pageRef, targetMediaUrl = url)
    val ua = cleaned.entries.firstOrNull { it.key.equals("User-Agent", ignoreCase = true) }?.value
        ?: SharedHttpClient.DEFAULT_USER_AGENT
    val extra = cleaned.filterKeys { !it.equals("User-Agent", ignoreCase = true) }

    val http = OkHttpDataSource.Factory(SharedHttpClient.instance.client)
        .setUserAgent(ua)
        .setDefaultRequestProperties(extra)

    val isHttp = url.startsWith("http://", ignoreCase = true) || url.startsWith("https://", ignoreCase = true)
    val baseUpstream: DataSource.Factory = if (!isHttp) {
        DefaultDataSource.Factory(context.applicationContext, http)
    } else if (cache == null) {
        http
    } else {
        CacheDataSource.Factory()
            .setCache(cache)
            .setUpstreamDataSourceFactory(http)
            .setCacheWriteDataSinkFactory(
                CacheDataSink.Factory()
                    .setCache(cache)
                    .setFragmentSize(2L * 1024L * 1024L)
            )
            .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
    }

    val itemBuilder = MediaItem.Builder().setUri(url)
    val lowMime = mime?.substringBefore(';')?.trim()?.lowercase().orEmpty()
    val effectiveKind = when {
        kind == MediaKind.HLS || lowMime.contains("mpegurl") -> MediaKind.HLS
        kind == MediaKind.DASH || lowMime.contains("dash+xml") -> MediaKind.DASH
        else -> kind
    }
    when (effectiveKind) {
        MediaKind.HLS -> itemBuilder.setMimeType(MimeTypes.APPLICATION_M3U8)
        MediaKind.DASH -> itemBuilder.setMimeType(MimeTypes.APPLICATION_MPD)
        else -> if (lowMime.startsWith("video/") || lowMime.startsWith("audio/")) {
            itemBuilder.setMimeType(lowMime)
        }
    }
    val item = itemBuilder.build()

    val progressiveExtractors = DefaultExtractorsFactory()
        .setConstantBitrateSeekingEnabled(true)

    fun buildMain(mediaItem: MediaItem, mediaKind: MediaKind): MediaSource {
        return when (mediaKind) {
            MediaKind.HLS -> HlsMediaSource.Factory(baseUpstream).setAllowChunklessPreparation(true).createMediaSource(mediaItem)
            MediaKind.DASH -> DashMediaSource.Factory(baseUpstream).createMediaSource(mediaItem)
            else -> ProgressiveMediaSource.Factory(baseUpstream, progressiveExtractors).createMediaSource(mediaItem)
        }
    }

    val mainSource = buildMain(item, effectiveKind)
    val pairedAud = sanitizePairedAudioUrl(audioUrl, url)
    return if (pairedAud != null && effectiveKind == MediaKind.VIDEO) {
        val audHeaders = StreamPicker.sanitizeStreamHeaders(headers, pageUrl = pageRef, targetMediaUrl = pairedAud)
        val audExtra = audHeaders.filterKeys { !it.equals("User-Agent", ignoreCase = true) }
        val audFactory = OkHttpDataSource.Factory(SharedHttpClient.instance.client)
            .setUserAgent(ua)
            .setDefaultRequestProperties(audExtra)
        val audUpstream = if (cache != null && (pairedAud.startsWith("http://", true) || pairedAud.startsWith("https://", true))) {
            CacheDataSource.Factory().setCache(cache).setUpstreamDataSourceFactory(audFactory)
                .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
        } else {
            DefaultDataSource.Factory(context.applicationContext, audFactory)
        }
        val audSource = ProgressiveMediaSource.Factory(audUpstream).createMediaSource(MediaItem.fromUri(pairedAud))
        MergingMediaSource(true, true, mainSource, audSource)
    } else {
        mainSource
    }
}

/**
 * Accepts only valid, non-null paired audio URLs distinct from the primary video URL.
 */
internal fun sanitizePairedAudioUrl(audioUrl: String?, mainUrl: String): String? {
    val trimmed = audioUrl?.trim().orEmpty()
    if (trimmed.isEmpty() || trimmed.equals("null", ignoreCase = true) || trimmed == mainUrl) {
        return null
    }
    return if (isPlayableMediaUri(trimmed)) trimmed else null
}

/**
 * Resolves effective display dimensions accounting for non-square sample aspect ratios (SAR / PAR)
 * and unapplied decoder rotations across all video formats (16:9, 9:16, 4:3, 21:9, anamorphic).
 */
internal fun effectiveDisplayVideoDimensions(
    rawW: Int,
    rawH: Int,
    pixelWidthHeightRatio: Float = 1f,
    unappliedRotationDegrees: Int = 0
): Pair<Int, Int> {
    if (rawW <= 0 || rawH <= 0) return 16 to 9
    val sar = if (pixelWidthHeightRatio.isFinite() && pixelWidthHeightRatio > 0.01f) pixelWidthHeightRatio else 1f
    val sarW = (rawW.toFloat() * sar).roundToInt().coerceAtLeast(1)
    val sarH = rawH.coerceAtLeast(1)
    val normDeg = ((unappliedRotationDegrees % 360) + 360) % 360
    return if (normDeg == 90 || normDeg == 270) sarH to sarW else sarW to sarH
}

/**
 * Computes exact TextureView scale factors (`scaleX`, `scaleY`) relative to natural MATCH_PARENT stretching
 * so Fit (`contain`), Fill (`cover`), and Stretch (`fill`) render reliably across API 29-35 drivers.
 */
internal fun computeAspectScale(
    containerW: Int,
    containerH: Int,
    videoW: Int,
    videoH: Int,
    fitMode: String
): Pair<Float, Float> {
    if (containerW <= 0 || containerH <= 0 || videoW <= 0 || videoH <= 0) return 1f to 1f
    val mode = fitMode.lowercase()
    if (mode == "fill" || mode == "stretch") return 1f to 1f
    val containerRatio = containerW.toFloat() / containerH.toFloat()
    val videoRatio = videoW.toFloat() / videoH.toFloat()
    if (!containerRatio.isFinite() || !videoRatio.isFinite() || containerRatio <= 0f || videoRatio <= 0f) {
        return 1f to 1f
    }
    return when (mode) {
        "cover" -> {
            if (videoRatio > containerRatio) {
                (videoRatio / containerRatio) to 1f
            } else {
                1f to (containerRatio / videoRatio)
            }
        }
        else -> { // contain / fit
            if (videoRatio > containerRatio) {
                1f to (containerRatio / videoRatio)
            } else {
                (videoRatio / containerRatio) to 1f
            }
        }
    }
}

/**
 * Plays ranked MediaCandidates directly with transient retry, HTTP status classification,
 * blob:/data: filtering, and automatic fallback through remaining candidates (B5).
 */
@androidx.annotation.OptIn(UnstableApi::class)
class CandidateFallback(
    private val player: ExoPlayer,
    rawCandidates: List<MediaCandidate>,
    private val cache: Cache? = null,
    private val context: Context,
    private val startPositionMs: Long = C.TIME_UNSET,
    private val isLiveStream: Boolean = false,
    private val onCandidateActive: (index: Int, candidate: MediaCandidate, fallbackFromError: String?) -> Unit = { _, _, _ -> },
    private val onRetrying: (message: String) -> Unit = {},
    private val onExhausted: (lastError: String) -> Unit = {}
) : Player.Listener {

    private val candidates: List<MediaCandidate> = rawCandidates.filter { isPlayableMediaUri(it.url) }
    private val mainHandler = Handler(Looper.getMainLooper())
    private var pendingRetry: Runnable? = null

    var index: Int = 0
        private set
    private var attached = false
    private var retriesForCurrent = 0
    private var triedVideoOnlyForCurrent = false

    fun attachToAlreadyPrepared(currentIndex: Int) {
        if (candidates.isEmpty()) return
        index = currentIndex.coerceIn(0, candidates.lastIndex)
        retriesForCurrent = 0
        triedVideoOnlyForCurrent = false
        if (!attached) {
            player.addListener(this)
            attached = true
        }
    }

    fun start(initialIndex: Int = 0) {
        if (candidates.isEmpty()) {
            onExhausted("No playable stream URIs (skipped blob/data candidates)")
            return
        }
        index = initialIndex.coerceIn(0, candidates.lastIndex)
        retriesForCurrent = 0
        triedVideoOnlyForCurrent = false
        if (!attached) {
            player.addListener(this)
            attached = true
        }
        loadCurrent(fallbackError = null, seekMs = startPositionMs)
    }

    fun selectIndex(targetIndex: Int): Boolean {
        if (targetIndex !in candidates.indices) return false
        cancelPendingRetry()
        retriesForCurrent = 0
        triedVideoOnlyForCurrent = false
        val curPos = player.currentPosition.coerceAtLeast(0L)
        index = targetIndex
        loadCurrent(fallbackError = null, seekMs = curPos)
        return true
    }

    fun tryNext(reason: String? = null): Boolean {
        if (index + 1 >= candidates.size) return false
        cancelPendingRetry()
        retriesForCurrent = 0
        triedVideoOnlyForCurrent = false
        index++
        val pos = player.currentPosition.coerceAtLeast(0L)
        loadCurrent(fallbackError = reason, seekMs = if (pos > 0L) pos else startPositionMs)
        return true
    }

    fun detach() {
        cancelPendingRetry()
        if (attached) {
            player.removeListener(this)
            attached = false
        }
    }

    private fun cancelPendingRetry() {
        pendingRetry?.let { mainHandler.removeCallbacks(it) }
        pendingRetry = null
    }

    private fun loadCurrent(fallbackError: String?, seekMs: Long, stripPairedAudio: Boolean = false) {
        val raw = candidates[index]
        val cand = if (stripPairedAudio) raw.copy(audioUrl = null) else raw
        onCandidateActive(index, cand, fallbackError)
        val source = cand.toMediaSource(cache, context)
        if (seekMs != C.TIME_UNSET && seekMs > 0L) {
            player.setMediaSource(source, seekMs)
        } else {
            player.setMediaSource(source, true)
        }
        player.prepare()
        player.playWhenReady = true
    }

    override fun onPlayerError(error: PlaybackException) {
        val httpCode = extractHttpErrorCode(error)
        val hardFail = httpCode in setOf(400, 401, 403, 404, 410, 451)

        // If a paired audio track (e.g., silent Reddit clip) returned 403/404, fall back to video-only once.
        val curCand = candidates.getOrNull(index)
        if (!triedVideoOnlyForCurrent && curCand?.audioUrl != null && httpCode in setOf(403, 404)) {
            triedVideoOnlyForCurrent = true
            val resumeAt = player.currentPosition.coerceAtLeast(0L).let { if (it > 0L && !isLiveStream) it else startPositionMs }
            onRetrying("Audio track unavailable — playing video only...")
            loadCurrent(fallbackError = "Audio track missing (HTTP $httpCode)", seekMs = resumeAt, stripPairedAudio = true)
            return
        }

        val transientHttp = httpCode != null && (httpCode == 408 || httpCode in 500..599)
        val transientIo = error.errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED ||
            error.errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT ||
            error.errorCode == PlaybackException.ERROR_CODE_BEHIND_LIVE_WINDOW
        if (!hardFail && (transientHttp || transientIo || isLiveStream) && retriesForCurrent < MAX_TRANSIENT_RETRIES) {
            retriesForCurrent++
            val resumeAt = player.currentPosition.coerceAtLeast(0L).let { if (it > 0L && !isLiveStream) it else startPositionMs }
            val msg = "Retrying stream (attempt $retriesForCurrent/$MAX_TRANSIENT_RETRIES)..."
            onRetrying(msg)
            cancelPendingRetry()
            val retryTask = Runnable {
                if (attached) {
                    loadCurrent(fallbackError = msg, seekMs = resumeAt)
                }
            }
            pendingRetry = retryTask
            mainHandler.postDelayed(retryTask, RETRY_BACKOFF_MS * retriesForCurrent)
            return
        }

        val httpTag = httpCode?.let { "HTTP $it · " } ?: ""
        val msg = "$httpTag${error.errorCodeName}" + (error.cause?.message?.let { ": $it" } ?: "")
        if (!tryNext(msg)) {
            detach()
            onExhausted(msg)
        }
    }

    companion object {
        private const val MAX_TRANSIENT_RETRIES = 2
        private const val RETRY_BACKOFF_MS = 650L
    }
}
