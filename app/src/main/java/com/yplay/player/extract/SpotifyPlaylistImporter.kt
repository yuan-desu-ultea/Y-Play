package com.yplay.player.extract

import com.yplay.player.extractor.SharedHttpClient
import org.json.JSONArray
import org.json.JSONObject
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.stream.StreamInfoItem
import java.net.URI
import java.util.Locale

data class SpotifyTrackQuery(
    val title: String,
    val artist: String
) {
    fun searchQuery(): String = if (artist.isBlank()) title else "$title $artist"
}

/**
 * Extracts public playlist, album, or single-track metadata from Spotify embed/HTML pages
 * without requiring API keys, then resolves matching playable tracks via YouTube search.
 */
object SpotifyPlaylistImporter {

    private val SPOTIFY_PATH_RE = Regex(
        """open\.spotify\.com/(?:intl-[a-z-]+/)?(playlist|album|track)/([A-Za-z0-9]+)""",
        RegexOption.IGNORE_CASE
    )

    fun isSpotifyUrl(url: String): Boolean {
        val host = runCatching { URI(url.trim()).host?.lowercase().orEmpty() }.getOrElse { "" }
        return host == "open.spotify.com" || host == "spotify.link"
    }

    fun parseTarget(url: String): Pair<String, String>? {
        val m = SPOTIFY_PATH_RE.find(url.trim()) ?: return null
        return m.groupValues[1].lowercase(Locale.US) to m.groupValues[2]
    }

    fun parseEmbedTracksFromHtml(html: String): Pair<String, List<SpotifyTrackQuery>> {
        val tracks = ArrayList<SpotifyTrackQuery>()
        var collectionTitle = ""

        val nextDataMatch = Regex(
            """<script[^>]*id=["']__NEXT_DATA__["'][^>]*>(.*?)</script>""",
            setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE)
        ).find(html)
        if (nextDataMatch != null) {
            runCatching {
                val root = JSONObject(nextDataMatch.groupValues[1])
                val entity = root.optJSONObject("props")
                    ?.optJSONObject("pageProps")
                    ?.optJSONObject("state")
                    ?.optJSONObject("data")
                    ?.optJSONObject("entity")
                if (entity != null) {
                    collectionTitle = entity.optString("name", entity.optString("title", "")).trim()
                    val list = entity.optJSONArray("trackList") ?: JSONArray()
                    for (i in 0 until list.length()) {
                        val t = list.optJSONObject(i) ?: continue
                        val title = t.optString("title").trim()
                        val subtitle = t.optString("subtitle").trim()
                        if (title.isNotBlank()) {
                            tracks += SpotifyTrackQuery(title = title, artist = subtitle)
                        }
                    }
                    if (tracks.isEmpty() && entity.optString("type").equals("track", true) && collectionTitle.isNotBlank()) {
                        val sub = entity.optString("subtitle", entity.optString("artists", "")).trim()
                        tracks += SpotifyTrackQuery(collectionTitle, sub)
                    }
                }
            }
        }

        if (tracks.isEmpty()) {
            // Fallback JSON script regex for alternate embed structures
            val pairRe = Regex(""""title"\s*:\s*"((?:[^"\\]|\\.)+)"\s*,\s*"subtitle"\s*:\s*"((?:[^"\\]|\\.)*)"""")
            for (m in pairRe.findAll(html)) {
                val t = m.groupValues[1].trim()
                val a = m.groupValues[2].trim()
                if (t.isNotBlank() && t.length <= 120) {
                    tracks += SpotifyTrackQuery(t, a)
                }
            }
        }

        if (collectionTitle.isBlank()) {
            collectionTitle = Regex("""<title[^>]*>([^<]{1,120})</title>""", RegexOption.IGNORE_CASE)
                .find(html)?.groupValues?.get(1)
                ?.replace("| Spotify", "", ignoreCase = true)
                ?.trim()
                .orEmpty()
                .ifBlank { "Spotify Mix" }
        }

        return collectionTitle to tracks.distinctBy { "${it.title.lowercase()}|${it.artist.lowercase()}" }
    }

    fun importAndMatchYouTube(rawUrl: String, limit: Int = 30): PlaylistPageResult {
        var resolvedUrl = rawUrl.trim()
        val headers = mapOf(
            "User-Agent" to SharedHttpClient.DEFAULT_USER_AGENT,
            "Accept-Language" to "en-US,en;q=0.9"
        )
        if (resolvedUrl.contains("spotify.link", ignoreCase = true)) {
            resolvedUrl = SharedHttpClient.instance.resolveFinalUrl(resolvedUrl, headers)
        }
        val (kind, id) = parseTarget(resolvedUrl)
            ?: throw IllegalStateException("Paste a valid Spotify playlist, album, or track link.")

        val embedUrl = "https://open.spotify.com/embed/$kind/$id"
        val fetched = SharedHttpClient.instance.fetchTextFollowingRedirects(embedUrl, headers)
            ?: throw IllegalStateException("Unable to load Spotify metadata.")

        val (playlistTitle, queries) = parseEmbedTracksFromHtml(fetched.second)
        if (queries.isEmpty()) {
            throw IllegalStateException("No tracks found in Spotify link.")
        }

        val matched = ArrayList<PlaylistTrackMeta>(minOf(limit, queries.size))
        for (q in queries.take(limit.coerceIn(1, 40))) {
            val ytItem = findBestYouTubeMatch(q.searchQuery())
            if (ytItem != null) {
                matched += ytItem
            }
        }
        if (matched.isEmpty()) {
            throw IllegalStateException("Couldn't match Spotify tracks on YouTube.")
        }

        return PlaylistPageResult(
            playlistTitle = playlistTitle,
            playlistUrl = resolvedUrl,
            totalCount = matched.size.toLong(),
            items = matched,
            nextPageUrl = null,
            nextPageId = null
        )
    }

    private fun findBestYouTubeMatch(query: String): PlaylistTrackMeta? {
        return runCatching {
            val extractor = ServiceList.YouTube.getSearchExtractor(query, emptyList(), "")
            extractor.fetchPage()
            val item = extractor.initialPage.items.filterIsInstance<StreamInfoItem>().firstOrNull {
                !it.url.isNullOrBlank()
            } ?: return@runCatching null
            val thumb = item.thumbnails.orEmpty().maxByOrNull { it.height }?.url.orEmpty()
            PlaylistTrackMeta(
                title = item.name.orEmpty().ifBlank { query },
                uploader = item.uploaderName.orEmpty().ifBlank { "YouTube" },
                url = item.url.orEmpty(),
                durationSec = item.duration.coerceAtLeast(0L),
                thumbnailUrl = thumb,
                isLive = item.streamType.name.contains("LIVE", ignoreCase = true)
            )
        }.getOrNull()
    }
}
