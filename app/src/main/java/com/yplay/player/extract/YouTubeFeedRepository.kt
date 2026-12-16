package com.yplay.player.extract

import androidx.compose.runtime.Immutable
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.localization.ContentCountry
import org.schabi.newpipe.extractor.localization.Localization
import org.schabi.newpipe.extractor.stream.StreamInfoItem
import java.util.Locale

enum class YtFeedCategory(val label: String, val kioskCandidates: List<String>) {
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

    fun fetchFeed(
        region: String = "IN",
        lang: String = "en",
        category: YtFeedCategory = YtFeedCategory.TRENDING,
        limit: Int = 24
    ): List<YtFeedVideo> {
        val cleanRegion = region.trim().uppercase(Locale.US).take(2).ifBlank { "US" }
        val cleanLang = lang.trim().lowercase(Locale.US).take(5).ifBlank { "en" }
        runCatching {
            NewPipe.setupLocalization(Localization(cleanLang, cleanRegion), ContentCountry(cleanRegion))
        }

        val items = ArrayList<StreamInfoItem>()
        if (category == YtFeedCategory.TRENDING || category == YtFeedCategory.MUSIC || category == YtFeedCategory.GAMING) {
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

        // If a category kiosk isn't exposed separately or Live tab selected, query clean topic search
        if (items.isEmpty() || (category != YtFeedCategory.TRENDING && category != YtFeedCategory.TRENDING)) {
            val q = when (category) {
                YtFeedCategory.MUSIC -> "top music videos official"
                YtFeedCategory.GAMING -> "gaming highlight gameplay"
                YtFeedCategory.LIVE -> "live news music radio"
                YtFeedCategory.TRENDING -> "trending videos"
            }
            if (items.isEmpty() || category == YtFeedCategory.LIVE || category == YtFeedCategory.MUSIC || category == YtFeedCategory.GAMING) {
                runCatching {
                    val search = ServiceList.YouTube.getSearchExtractor(q, emptyList(), "")
                    search.fetchPage()
                    val found = search.initialPage.items.filterIsInstance<StreamInfoItem>()
                    val filtered = if (category == YtFeedCategory.LIVE) {
                        val lives = found.filter { it.streamType.name.contains("LIVE", ignoreCase = true) }
                        if (lives.isNotEmpty()) lives else found
                    } else found
                    if (items.isEmpty() || category != YtFeedCategory.TRENDING) {
                        items.clear()
                        items.addAll(filtered)
                    }
                }
            }
        }

        return items.toYtFeedVideos(limit)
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
