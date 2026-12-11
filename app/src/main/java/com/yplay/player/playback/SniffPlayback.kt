package com.yplay.player.playback

import android.content.Context
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DefaultDataSource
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
import com.yplay.player.extract.MediaCandidate
import com.yplay.player.extract.MediaKind
import com.yplay.player.extractor.SharedHttpClient

/**
 * Builds a Media3 source carrying upstream Referer / Origin / User-Agent / Cookie headers directly
 * via the shared OkHttp HTTP/2 pool, optionally backed by disk SimpleCache (zero local proxy hop).
 */
@androidx.annotation.OptIn(UnstableApi::class)
fun MediaCandidate.toMediaSource(cache: Cache? = null, context: Context? = null): MediaSource {
    val ua = headers.entries.firstOrNull { it.key.equals("User-Agent", ignoreCase = true) }?.value
        ?: SharedHttpClient.DEFAULT_USER_AGENT
    val extra = headers.filterKeys { !it.equals("User-Agent", ignoreCase = true) }

    val http = OkHttpDataSource.Factory(SharedHttpClient.instance.client)
        .setUserAgent(ua)
        .setDefaultRequestProperties(extra)

    val isHttp = url.startsWith("http://", ignoreCase = true) || url.startsWith("https://", ignoreCase = true)
    val baseUpstream: DataSource.Factory = if (!isHttp && context != null) {
        DefaultDataSource.Factory(context, http)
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
    when (kind) {
        MediaKind.HLS -> itemBuilder.setMimeType(MimeTypes.APPLICATION_M3U8)
        MediaKind.DASH -> itemBuilder.setMimeType(MimeTypes.APPLICATION_MPD)
        else -> Unit
    }
    val item = itemBuilder.build()

    fun buildMain(mediaItem: MediaItem, mediaKind: MediaKind): MediaSource {
        return when (mediaKind) {
            MediaKind.HLS -> HlsMediaSource.Factory(baseUpstream).setAllowChunklessPreparation(true).createMediaSource(mediaItem)
            MediaKind.DASH -> DashMediaSource.Factory(baseUpstream).createMediaSource(mediaItem)
            else -> ProgressiveMediaSource.Factory(baseUpstream).createMediaSource(mediaItem)
        }
    }

    val mainSource = buildMain(item, kind)
    val pairedAud = sanitizePairedAudioUrl(audioUrl, url)
    return if (pairedAud != null && kind == MediaKind.VIDEO) {
        val audSource = ProgressiveMediaSource.Factory(baseUpstream)
            .createMediaSource(MediaItem.fromUri(pairedAud))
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
    val hasScheme = trimmed.startsWith("http://", ignoreCase = true) ||
        trimmed.startsWith("https://", ignoreCase = true) ||
        trimmed.startsWith("file://", ignoreCase = true) ||
        trimmed.startsWith("content://", ignoreCase = true) ||
        trimmed.startsWith("/")
    return if (hasScheme) trimmed else null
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
 * Plays ranked MediaCandidates directly; on playback error automatically falls through to the next candidate.
 */
@androidx.annotation.OptIn(UnstableApi::class)
class CandidateFallback(
    private val player: ExoPlayer,
    private val candidates: List<MediaCandidate>,
    private val cache: Cache? = null,
    private val context: Context? = null,
    private val startPositionMs: Long = C.TIME_UNSET,
    private val onCandidateActive: (index: Int, candidate: MediaCandidate, fallbackFromError: String?) -> Unit = { _, _, _ -> },
    private val onExhausted: (lastError: String) -> Unit = {}
) : Player.Listener {

    var index: Int = 0
        private set
    private var attached = false

    fun start(initialIndex: Int = 0) {
        if (candidates.isEmpty()) return
        index = initialIndex.coerceIn(0, candidates.lastIndex)
        if (!attached) {
            player.addListener(this)
            attached = true
        }
        loadCurrent(fallbackError = null, seekMs = startPositionMs)
    }

    fun selectIndex(targetIndex: Int): Boolean {
        if (targetIndex !in candidates.indices) return false
        val curPos = player.currentPosition.coerceAtLeast(0L)
        index = targetIndex
        loadCurrent(fallbackError = null, seekMs = curPos)
        return true
    }

    fun tryNext(reason: String? = null): Boolean {
        if (index + 1 >= candidates.size) return false
        index++
        val pos = player.currentPosition.coerceAtLeast(0L)
        loadCurrent(fallbackError = reason, seekMs = if (pos > 0L) pos else startPositionMs)
        return true
    }

    fun detach() {
        if (attached) {
            player.removeListener(this)
            attached = false
        }
    }

    private fun loadCurrent(fallbackError: String?, seekMs: Long) {
        val cand = candidates[index]
        onCandidateActive(index, cand, fallbackError)
        player.setMediaSource(cand.toMediaSource(cache, context))
        if (seekMs != C.TIME_UNSET && seekMs > 0L) {
            player.seekTo(seekMs)
        }
        player.prepare()
        player.playWhenReady = true
    }

    override fun onPlayerError(error: PlaybackException) {
        val msg = error.errorCodeName + (error.cause?.message?.let { ": $it" } ?: "")
        if (!tryNext(msg)) {
            detach()
            onExhausted(msg)
        }
    }
}
