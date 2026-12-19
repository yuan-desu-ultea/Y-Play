package com.yplay.player.extract

import com.yplay.player.extractor.SharedHttpClient
import com.yplay.player.extractor.StreamPicker
import com.yplay.player.extractor.StreamResolver
import org.schabi.newpipe.extractor.Page
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.playlist.PlaylistInfo
import org.schabi.newpipe.extractor.stream.StreamInfoItem
import java.util.Collections
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.ThreadFactory
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

data class PlaylistTrackMeta(
    val title: String,
    val uploader: String,
    val url: String,
    val durationSec: Long,
    val thumbnailUrl: String,
    val isLive: Boolean
)

data class PlaylistPageResult(
    val playlistTitle: String,
    val playlistUrl: String,
    val totalCount: Long,
    val items: List<PlaylistTrackMeta>,
    val nextPageUrl: String?,
    val nextPageId: String?
)

/**
 * Resolves only the next 2 queued items asynchronously and pre-warms CDN HTTP/2 connections
 * so playback transitions start cleanly without exhausting CPU or battery.
 */
class PreResolveQueue(
    private val resolver: StreamResolver,
    private val maxLookahead: Int = 2,
    maxThreads: Int = 2
) {
    private val inFlight = Collections.synchronizedSet(HashSet<String>())
    private val workerSeq = AtomicInteger(1)
    private val boundedThreads = maxThreads.coerceIn(1, 2)
    private val executor = ThreadPoolExecutor(
        boundedThreads,
        boundedThreads,
        30L,
        TimeUnit.SECONDS,
        LinkedBlockingQueue(8),
        ThreadFactory { r ->
            Thread(r, "YPlay-PreResolve-${workerSeq.getAndIncrement()}").apply {
                isDaemon = true
                priority = Thread.MIN_PRIORITY
            }
        },
        { runnable, _ ->
            // Clean up inFlight if queue overflows so evicted URLs can be pre-resolved later.
            if (runnable is PreResolveTask) {
                inFlight.remove(runnable.url)
            }
        }
    ).apply { allowCoreThreadTimeOut(true) }

    private class PreResolveTask(
        val url: String,
        private val block: () -> Unit
    ) : Runnable {
        override fun run() = block()
    }

    fun enqueueNext(
        urls: List<String>,
        serverMode: String = "native",
        serverUrl: String = ""
    ): Int {
        var scheduled = 0
        for (raw in urls) {
            if (scheduled >= maxLookahead) break
            val u = raw.trim()
            if (!StreamPicker.isHttpUrl(u)) continue
            if (!inFlight.add(u)) continue
            scheduled++
            executor.execute(PreResolveTask(u) {
                try {
                    // Never spin up WebViewNetworkSniffer or touch global ProxyController in background.
                    val payload = resolver.resolve(
                        rawUrl = u,
                        forceRefresh = false,
                        preferredClient = "auto",
                        serverMode = serverMode,
                        serverUrl = serverUrl,
                        allowWebViewFallback = false
                    )
                    val firstStream = payload.qualities.firstOrNull()?.url
                        ?: payload.audioTracks.firstOrNull()?.url
                    if (!firstStream.isNullOrBlank()) {
                        SharedHttpClient.instance.preconnectHost(firstStream)
                    }
                } catch (_: Throwable) {
                } finally {
                    inFlight.remove(u)
                }
            })
        }
        return scheduled
    }

    fun preconnectCandidate(url: String) {
        if (StreamPicker.isHttpUrl(url)) {
            SharedHttpClient.instance.preconnectHost(url)
        }
    }
}

/** Lazy paged YouTube playlist importer (lists items page by page without resolving streams up front). */
object YouTubePlaylistImporter {

    fun fetchPage(
        playlistUrl: String,
        nextPageUrl: String? = null,
        nextPageId: String? = null,
        limit: Int = 25
    ): PlaylistPageResult {
        val info = PlaylistInfo.getInfo(ServiceList.YouTube, playlistUrl.trim())
        val rawItems: List<StreamInfoItem>
        val nextPage: Page?

        if (nextPageUrl.isNullOrBlank()) {
            rawItems = info.relatedItems.orEmpty()
            nextPage = info.nextPage
        } else {
            val pageObj = Page(nextPageUrl, nextPageId)
            val more = PlaylistInfo.getMoreItems(ServiceList.YouTube, playlistUrl.trim(), pageObj)
            rawItems = more.items.orEmpty()
            nextPage = more.nextPage
        }

        val tracks = rawItems.take(limit.coerceIn(1, 50)).mapNotNull { item ->
            val u = item.url.orEmpty()
            if (u.isBlank()) return@mapNotNull null
            val thumb = item.thumbnails.orEmpty().maxByOrNull { it.height }?.url.orEmpty()
            PlaylistTrackMeta(
                title = item.name.orEmpty().ifBlank { "YouTube Video" },
                uploader = item.uploaderName.orEmpty(),
                url = u,
                durationSec = item.duration.coerceAtLeast(0L),
                thumbnailUrl = thumb,
                isLive = item.streamType.name.contains("LIVE", ignoreCase = true)
            )
        }

        return PlaylistPageResult(
            playlistTitle = info.name.orEmpty().ifBlank { "YouTube Playlist" },
            playlistUrl = playlistUrl.trim(),
            totalCount = info.streamCount.coerceAtLeast(tracks.size.toLong()),
            items = tracks,
            nextPageUrl = nextPage?.url,
            nextPageId = nextPage?.id
        )
    }
}
