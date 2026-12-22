package com.yplay.player.extract

import androidx.compose.runtime.Immutable
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.localization.ContentCountry
import org.schabi.newpipe.extractor.localization.Localization
import org.schabi.newpipe.extractor.stream.StreamInfoItem
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

enum class YtFeedCategory(val label: String, val kioskCandidates: List<String>) {
    FOR_YOU("For You", listOf("Trending", "Now")),
    TRENDING("Trending", listOf("Trending", "Now")),
    MUSIC("Music", listOf("Music", "Trending")),
    GAMING("Gaming", listOf("Gaming", "Trending")),
    LIVE("Live", listOf("Live", "Trending"))
}

@Immutable
data class YtFeedVideo(
    val id: String,
    val title: String,
    val channel: String,
    val url: String,
    val thumbUrl: String,
    val durationSec: Long,
    val viewCount: Long,
    val isLive: Boolean
)

/**
 * Fetches region-aware YouTube discovery items via NewPipeExtractor Kiosks / search
 * without storing any remote history or tracking account identity.
 */
object YouTubeFeedRepository {

    private const val CACHE_TTL_MS = 10L * 60L * 1000L

    private data class CachedFeed(val timestampMs: Long, val items: List<YtFeedVideo>)

    private val feedCache = ConcurrentHashMap<String, CachedFeed>()

    private fun cacheKey(region: String, lang: String, category: YtFeedCategory): String =
        "${region.uppercase(Locale.US)}|${lang.lowercase(Locale.US)}|${category.name}"

    fun getCached(
        region: String = "IN",
        lang: String = "en",
        category: YtFeedCategory = YtFeedCategory.TRENDING
    ): List<YtFeedVideo>? {
        val cleanRegion = region.trim().uppercase(Locale.US).take(2).ifBlank { "US" }
        val cleanLang = lang.trim().lowercase(Locale.US).take(5).ifBlank { "en" }
        val hit = feedCache[cacheKey(cleanRegion, cleanLang, category)] ?: return null
        return if ((System.currentTimeMillis() - hit.timestampMs) <= CACHE_TTL_MS && hit.items.isNotEmpty()) {
            hit.items
        } else {
            null
        }
    }

    /**
     * On-device personalized feed built purely from local search/watch history (no account, no server).
     * Falls back seamlessly to regional Trending when history is sparse.
     */
    fun fetchPersonalizedFeed(
        region: String = "IN",
        lang: String = "en",
        seedQueries: List<String>,
        excludeUrls: Set<String> = emptySet(),
        limit: Int = 24,
        forceRefresh: Boolean = false
    ): List<YtFeedVideo> {
        val cleanRegion = region.trim().uppercase(Locale.US).take(2).ifBlank { "US" }
        val cleanLang = lang.trim().lowercase(Locale.US).take(5).ifBlank { "en" }
        val key = cacheKey(cleanRegion, cleanLang, YtFeedCategory.FOR_YOU)
        if (!forceRefresh) {
            getCached(cleanRegion, cleanLang, YtFeedCategory.FOR_YOU)?.let { return it }
        }

        val cleanSeeds = seedQueries
            .map { it.trim() }
            .filter { it.length >= 2 }
            .distinctBy { it.lowercase(Locale.US) }
            .take(3)

        if (cleanSeeds.isEmpty()) {
            val trending = fetchFeed(cleanRegion, cleanLang, YtFeedCategory.TRENDING, limit, forceRefresh)
            if (trending.isNotEmpty()) feedCache[key] = CachedFeed(System.currentTimeMillis(), trending)
            return trending
        }

        runCatching {
            NewPipe.setupLocalization(Localization(cleanLang, cleanRegion), ContentCountry(cleanRegion))
        }

        val buckets = cleanSeeds.map { q ->
            runCatching { searchVideos(q, cleanRegion, cleanLang, limit = 12) }.getOrDefault(emptyList())
        }
        // Round-robin interleave so every interest seed appears near the top
        val merged = ArrayList<YtFeedVideo>(limit)
        val seen = HashSet<String>(excludeUrls)
        val maxLen = buckets.maxOfOrNull { it.size } ?: 0
        for (idx in 0 until maxLen) {
            for (b in buckets) {
                val item = b.getOrNull(idx) ?: continue
                if (seen.add(item.url)) {
                    merged += item
                    if (merged.size >= limit) break
                }
            }
            if (merged.size >= limit) break
        }

        // Top up with Trending if personalized picks returned fewer than requested
        if (merged.size < limit / 2) {
            val fallback = fetchFeed(cleanRegion, cleanLang, YtFeedCategory.TRENDING, limit, forceRefresh = false)
            for (item in fallback) {
                if (seen.add(item.url)) {
                    merged += item
                    if (merged.size >= limit) break
                }
            }
        }

        if (merged.isNotEmpty()) {
            feedCache[key] = CachedFeed(System.currentTimeMillis(), merged)
        }
        return merged
    }

    fun fetchFeed(
        region: String = "IN",
        lang: String = "en",
        category: YtFeedCategory = YtFeedCategory.TRENDING,
        limit: Int = 24,
        forceRefresh: Boolean = false
    ): List<YtFeedVideo> {
        val cleanRegion = region.trim().uppercase(Locale.US).take(2).ifBlank { "US" }
        val cleanLang = lang.trim().lowercase(Locale.US).take(5).ifBlank { "en" }
        val key = cacheKey(cleanRegion, cleanLang, category)
        if (!forceRefresh) {
            getCached(cleanRegion, cleanLang, category)?.let { return it }
        }
        runCatching {
            NewPipe.setupLocalization(Localization(cleanLang, cleanRegion), ContentCountry(cleanRegion))
        }

        val items = ArrayList<StreamInfoItem>()
        if (category == YtFeedCategory.TRENDING || category == YtFeedCategory.FOR_YOU ||
            category == YtFeedCategory.MUSIC || category == YtFeedCategory.GAMING
        ) {
            runCatching {
                val kioskList = ServiceList.YouTube.kioskList
                val availableIds = runCatching { kioskList.availableKiosks.toSet() }.getOrElse { emptySet() }
                val targetId = category.kioskCandidates.firstOrNull { it in availableIds }
                    ?: kioskList.defaultKioskId
                val extractor = kioskList.getExtractorById(targetId, null)
                extractor.fetchPage()
                extractor.initialPage.items.filterIsInstance<StreamInfoItem>().forEach { items += it }
            }
        }

        // Only query topic search when kiosk returned nothing or for Live tab (avoids double network hit)
        if (items.isEmpty() || category == YtFeedCategory.LIVE) {
            val q = when (category) {
                YtFeedCategory.MUSIC -> "top music videos official"
                YtFeedCategory.GAMING -> "gaming highlight gameplay"
                YtFeedCategory.LIVE -> "live news music radio"
                YtFeedCategory.TRENDING, YtFeedCategory.FOR_YOU -> "trending videos"
            }
            runCatching {
                val search = ServiceList.YouTube.getSearchExtractor(q, emptyList(), "")
                search.fetchPage()
                val found = search.initialPage.items.filterIsInstance<StreamInfoItem>()
                val filtered = if (category == YtFeedCategory.LIVE) {
                    val lives = found.filter { it.streamType.name.contains("LIVE", ignoreCase = true) }
                    if (lives.isNotEmpty()) lives else found
                } else found
                items.clear()
                items.addAll(filtered)
            }
        }

        val result = items.toYtFeedVideos(limit)
        if (result.isNotEmpty()) {
            feedCache[key] = CachedFeed(System.currentTimeMillis(), result)
        }
        return result
    }

    /**
     * Dedicated YouTube video search for Home Discover (YouTube videos only, no local files or suggestions).
     */
    fun searchVideos(
        query: String,
        region: String = "IN",
        lang: String = "en",
        limit: Int = 24
    ): List<YtFeedVideo> {
        val trimmed = query.trim()
        if (trimmed.isBlank()) return emptyList()
        val cleanRegion = region.trim().uppercase(Locale.US).take(2).ifBlank { "US" }
        val cleanLang = lang.trim().lowercase(Locale.US).take(5).ifBlank { "en" }
        runCatching {
            NewPipe.setupLocalization(Localization(cleanLang, cleanRegion), ContentCountry(cleanRegion))
        }
        val search = ServiceList.YouTube.getSearchExtractor(trimmed, listOf("videos"), "")
        search.fetchPage()
        return search.initialPage.items
            .filterIsInstance<StreamInfoItem>()
            .toYtFeedVideos(limit)
    }

    private fun List<StreamInfoItem>.toYtFeedVideos(limit: Int): List<YtFeedVideo> {
        return asSequence()
            .filter { !it.url.isNullOrBlank() }
            .distinctBy { it.url }
            .take(limit.coerceIn(4, 40))
            .map { item ->
                val u = item.url.orEmpty()
                val thumb = item.thumbnails.orEmpty().maxByOrNull { it.height }?.url.orEmpty()
                YtFeedVideo(
                    id = "ytf_" + u.hashCode().toString(16),
                    title = item.name.orEmpty().ifBlank { "YouTube Video" },
                    channel = item.uploaderName.orEmpty().ifBlank { "YouTube" },
                    url = u,
                    thumbUrl = thumb,
                    durationSec = item.duration.coerceAtLeast(0L),
                    viewCount = item.viewCount.coerceAtLeast(0L),
                    isLive = item.streamType.name.contains("LIVE", ignoreCase = true)
                )
            }
            .toList()
    }
}
