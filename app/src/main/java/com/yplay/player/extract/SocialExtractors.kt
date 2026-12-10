package com.yplay.player.extract

import android.content.Context
import android.util.Log
import com.yplay.player.extractor.SharedHttpClient
import com.yplay.player.extractor.StreamPicker
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.URI

data class SiteRule(
    val key: String,
    val hosts: Set<String>,
    val referer: String,
    val origin: String,
    val jsonPatterns: List<Regex>
)

/** Loads per-site host matchers, headers, and patterns from assets/site_rules.json (and optional local override). */
object SiteRulesLoader {
    private const val ASSET_FILE = "site_rules.json"
    private const val OVERRIDE_FILE = "site_rules_override.json"

    @Volatile
    private var cachedRules: Map<String, SiteRule>? = null

    fun parseRulesJson(jsonText: String): Map<String, SiteRule> {
        val root = JSONObject(jsonText)
        val sites = root.optJSONObject("sites") ?: return emptyMap()
        val out = LinkedHashMap<String, SiteRule>()
        val keys = sites.keys()
        while (keys.hasNext()) {
            val k = keys.next()
            val obj = sites.optJSONObject(k) ?: continue
            val hosts = HashSet<String>()
            val hArr = obj.optJSONArray("hosts")
            if (hArr != null) {
                for (i in 0 until hArr.length()) {
                    val h = hArr.optString(i).trim().lowercase()
                    if (h.isNotBlank()) hosts += h
                }
            }
            val patterns = ArrayList<Regex>()
            val pArr = obj.optJSONArray("jsonPatterns")
            if (pArr != null) {
                for (i in 0 until pArr.length()) {
                    val rawRx = pArr.optString(i)
                    if (rawRx.isNotBlank()) {
                        runCatching { Regex(rawRx) }.getOrNull()?.let { patterns += it }
                    }
                }
            }
            out[k] = SiteRule(
                key = k,
                hosts = hosts,
                referer = obj.optString("referer"),
                origin = obj.optString("origin"),
                jsonPatterns = patterns
            )
        }
        return out
    }

    fun getRule(context: Context, key: String): SiteRule? {
        val map = cachedRules ?: synchronized(this) {
            cachedRules ?: loadFromContext(context).also { cachedRules = it }
        }
        return map[key]
    }

    private fun loadFromContext(context: Context): Map<String, SiteRule> {
        val override = File(context.filesDir, OVERRIDE_FILE)
        if (override.isFile) {
            runCatching { parseRulesJson(override.readText()) }.getOrNull()?.let { return it }
        }
        return runCatching {
            context.assets.open(ASSET_FILE).bufferedReader().use { parseRulesJson(it.readText()) }
        }.getOrElse { emptyMap() }
    }

    internal fun hostMatches(url: String, hosts: Set<String>): Boolean {
        val host = runCatching { URI(url.trim()).host?.lowercase().orEmpty() }.getOrElse { "" }
        if (host.isBlank()) return false
        return hosts.any { h -> host == h || host.endsWith(".$h") }
    }
}

private fun siteHeaders(referer: String, origin: String, cookie: String? = null): Map<String, String> = buildMap {
    put("User-Agent", SharedHttpClient.DEFAULT_USER_AGENT)
    if (referer.isNotBlank()) put("Referer", referer)
    if (origin.isNotBlank()) put("Origin", origin)
    if (!cookie.isNullOrBlank()) put("Cookie", cookie)
}

/** Extracts X / Twitter videos via public syndication/fxtwitter JSON API or optional yt-dlp fallback. */
class XTwitterExtractor(
    private val context: Context,
    private val fallbackResolver: (url: String, referer: String?) -> SniffResult?
) : MediaExtractor {
    override val name: String = "XTwitter"

    private val defaultHosts = setOf("x.com", "twitter.com", "mobile.twitter.com", "vxtwitter.com", "fxtwitter.com", "t.co")

    override fun canHandle(url: String): Boolean {
        val hosts = SiteRulesLoader.getRule(context, "x")?.hosts ?: defaultHosts
        return SiteRulesLoader.hostMatches(url, hosts)
    }

    override suspend fun extract(url: String): SniffResult? = withContext(Dispatchers.IO) {
        val rule = SiteRulesLoader.getRule(context, "x")
        val headers = siteHeaders(rule?.referer ?: "https://x.com/", rule?.origin ?: "https://x.com")
        val resolvedUrl = if (url.contains("t.co/", ignoreCase = true)) {
            SharedHttpClient.instance.resolveFinalUrl(url, headers)
        } else url

        val m = Regex("""(?:x|twitter|fxtwitter|vxtwitter)\.com/([^/]+)/status/(\d+)""", RegexOption.IGNORE_CASE)
            .find(resolvedUrl)
        if (m != null) {
            val user = m.groupValues[1]
            val id = m.groupValues[2]
            val apiUrl = "https://api.fxtwitter.com/$user/status/$id"
            val fetched = SharedHttpClient.instance.fetchTextFollowingRedirects(apiUrl, headers)
            if (fetched != null && fetched.second.trim().startsWith("{")) {
                val parsed = parseFxTwitterJson(resolvedUrl, fetched.second, headers)
                if (parsed != null && parsed.candidates.isNotEmpty()) {
                    return@withContext parsed
                }
            }
        }

        // Static HTML fallback
        SharedHttpClient.instance.fetchTextFollowingRedirects(resolvedUrl, headers)?.let { (finalUrl, html) ->
            val p = HtmlMediaParser.parse(html, finalUrl)
            if (p.candidates.isNotEmpty()) {
                return@withContext SniffResult(
                    pageUrl = resolvedUrl,
                    title = p.title,
                    thumbnail = p.thumbnail,
                    candidates = p.candidates.map { MediaCandidate(it.url, it.kind, it.mime, it.score, headers) },
                    extractorName = name
                )
            }
        }

        runCatching { fallbackResolver(resolvedUrl, headers["Referer"]) }.getOrNull()
    }

    internal fun parseFxTwitterJson(pageUrl: String, jsonText: String, headers: Map<String, String>): SniffResult? {
        val root = runCatching { JSONObject(jsonText) }.getOrNull() ?: return null
        val tweet = root.optJSONObject("tweet") ?: return null
        val media = tweet.optJSONObject("media") ?: return null
        val videos = media.optJSONArray("videos") ?: media.optJSONArray("all") ?: return null
        val candidates = ArrayList<MediaCandidate>()
        var thumb = ""

        for (i in 0 until videos.length()) {
            val v = videos.optJSONObject(i) ?: continue
            if (thumb.isBlank()) thumb = v.optString("thumbnail_url")
            val variants = v.optJSONArray("variants")
            if (variants != null) {
                for (j in 0 until variants.length()) {
                    val vr = variants.optJSONObject(j) ?: continue
                    val vUrl = vr.optString("url")
                    if (vUrl.isBlank()) continue
                    val ct = vr.optString("content_type")
                    val kind = kindOf(vUrl, ct) ?: MediaKind.VIDEO
                    val bitrate = vr.optInt("bitrate", 0)
                    val score = if (kind == MediaKind.HLS) 90 else (65 + (bitrate / 200_000).coerceAtMost(25))
                    val h = Regex("""/(\d{3,4})x(\d{3,4})/""").find(vUrl)?.groupValues?.getOrNull(2)?.toIntOrNull() ?: 0
                    candidates += MediaCandidate(
                        url = vUrl,
                        kind = kind,
                        mime = ct.ifBlank { null },
                        score = score,
                        headers = headers,
                        qualityLabel = if (h > 0) "${h}p" else if (kind == MediaKind.HLS) "HLS" else "MP4",
                        height = h
                    )
                }
            }
            val direct = v.optString("url")
            if (direct.isNotBlank()) {
                val kind = kindOf(direct, null) ?: MediaKind.VIDEO
                candidates += MediaCandidate(direct, kind, null, 75, headers, qualityLabel = "HD")
            }
        }

        val sorted = candidates.distinctBy { it.url }.sortedByDescending { it.score }
        if (sorted.isEmpty()) return null
        val author = tweet.optJSONObject("author")?.optString("name").orEmpty()
        val text = tweet.optString("text").take(80).ifBlank { "X Video" }
        return SniffResult(
            pageUrl = pageUrl,
            title = text,
            thumbnail = thumb.ifBlank { null },
            candidates = sorted,
            uploader = author,
            extractorName = name
        )
    }
}

/** Extracts TikTok videos preserving Referer/User-Agent/Cookie headers and yt-dlp fallback. */
class TikTokExtractor(
    private val context: Context,
    private val fallbackResolver: (url: String, referer: String?) -> SniffResult?
) : MediaExtractor {
    override val name: String = "TikTok"
    private val defaultHosts = setOf("tiktok.com", "vm.tiktok.com", "vt.tiktok.com", "m.tiktok.com")

    override fun canHandle(url: String): Boolean {
        val hosts = SiteRulesLoader.getRule(context, "tiktok")?.hosts ?: defaultHosts
        return SiteRulesLoader.hostMatches(url, hosts)
    }

    override suspend fun extract(url: String): SniffResult? = withContext(Dispatchers.IO) {
        val rule = SiteRulesLoader.getRule(context, "tiktok")
        val headers = siteHeaders(rule?.referer ?: "https://www.tiktok.com/", rule?.origin ?: "https://www.tiktok.com")
        val finalUrl = SharedHttpClient.instance.resolveFinalUrl(url, headers)

        val fetched = SharedHttpClient.instance.fetchTextFollowingRedirects(finalUrl, headers)
        if (fetched != null && fetched.second.isNotBlank()) {
            val html = fetched.second
            val unescaped = HtmlMediaParser.unescape(html)
            val candidates = ArrayList<MediaCandidate>()
            for (rx in rule?.jsonPatterns.orEmpty()) {
                for (m in rx.findAll(unescaped)) {
                    val u = HtmlMediaParser.unescape(m.groupValues[1])
                    if (StreamPicker.isHttpUrl(u)) {
                        candidates += MediaCandidate(u, kindOf(u, null) ?: MediaKind.VIDEO, "video/mp4", 82, headers, "HD MP4", 720)
                    }
                }
            }
            val parsed = HtmlMediaParser.parse(html, fetched.first)
            parsed.candidates.forEach {
                candidates += MediaCandidate(it.url, it.kind, it.mime, it.score, headers)
            }
            if (candidates.isNotEmpty()) {
                return@withContext SniffResult(
                    pageUrl = finalUrl,
                    title = parsed.title ?: "TikTok Video",
                    thumbnail = parsed.thumbnail,
                    candidates = candidates.distinctBy { it.url }.sortedByDescending { it.score },
                    extractorName = name
                )
            }
        }

        runCatching { fallbackResolver(finalUrl, headers["Referer"]) }.getOrNull()
    }
}

/** Extracts Pinterest video pins (HLS / MP4) with redirect unwrapping and rule patterns. */
class PinterestExtractor(
    private val context: Context,
    private val fallbackResolver: (url: String, referer: String?) -> SniffResult?
) : MediaExtractor {
    override val name: String = "Pinterest"
    private val defaultHosts = setOf("pinterest.com", "pin.it", "in.pinterest.com", "www.pinterest.com")

    override fun canHandle(url: String): Boolean {
        val hosts = SiteRulesLoader.getRule(context, "pinterest")?.hosts ?: defaultHosts
        return SiteRulesLoader.hostMatches(url, hosts)
    }

    override suspend fun extract(url: String): SniffResult? = withContext(Dispatchers.IO) {
        val rule = SiteRulesLoader.getRule(context, "pinterest")
        val headers = siteHeaders(rule?.referer ?: "https://www.pinterest.com/", rule?.origin ?: "https://www.pinterest.com")
        val finalUrl = if (url.contains("pin.it", ignoreCase = true)) {
            SharedHttpClient.instance.resolveFinalUrl(url, headers)
        } else url

        val fetched = SharedHttpClient.instance.fetchTextFollowingRedirects(finalUrl, headers)
        if (fetched != null && fetched.second.isNotBlank()) {
            val html = fetched.second
            val unescaped = HtmlMediaParser.unescape(html)
            val candidates = ArrayList<MediaCandidate>()
            for (rx in rule?.jsonPatterns.orEmpty()) {
                for (m in rx.findAll(unescaped)) {
                    val u = HtmlMediaParser.unescape(m.groupValues[1])
                    if (StreamPicker.isHttpUrl(u)) {
                        val kind = kindOf(u, null) ?: MediaKind.VIDEO
                        val score = if (kind == MediaKind.HLS) 86 else 78
                        candidates += MediaCandidate(u, kind, null, score, headers)
                    }
                }
            }
            val parsed = HtmlMediaParser.parse(html, fetched.first)
            parsed.candidates.forEach {
                candidates += MediaCandidate(it.url, it.kind, it.mime, it.score, headers)
            }
            val ranked = candidates.distinctBy { it.url }.sortedByDescending { it.score }
            if (ranked.isNotEmpty()) {
                return@withContext SniffResult(
                    pageUrl = finalUrl,
                    title = parsed.title ?: "Pinterest Video",
                    thumbnail = parsed.thumbnail,
                    candidates = ranked,
                    extractorName = name
                )
            }
        }

        runCatching { fallbackResolver(finalUrl, headers["Referer"]) }.getOrNull()
    }
}

/** Extracts Reddit v.redd.it HLS, DASH, and paired progressive MP4+audio streams cleanly. */
class RedditExtractor(
    private val context: Context,
    private val fallbackResolver: (url: String, referer: String?) -> SniffResult?
) : MediaExtractor {
    override val name: String = "Reddit"
    private val defaultHosts = setOf("reddit.com", "www.reddit.com", "old.reddit.com", "redd.it", "v.redd.it")

    override fun canHandle(url: String): Boolean {
        val hosts = SiteRulesLoader.getRule(context, "reddit")?.hosts ?: defaultHosts
        return SiteRulesLoader.hostMatches(url, hosts)
    }

    override suspend fun extract(url: String): SniffResult? = withContext(Dispatchers.IO) {
        val rule = SiteRulesLoader.getRule(context, "reddit")
        val headers = siteHeaders(rule?.referer ?: "https://www.reddit.com/", rule?.origin ?: "https://www.reddit.com")
        val finalUrl = SharedHttpClient.instance.resolveFinalUrl(url, headers)
        val cleanBase = finalUrl.substringBefore('?').trimEnd('/')
        val jsonUrl = if (cleanBase.endsWith(".json")) cleanBase else "$cleanBase.json?raw_json=1"

        val fetched = SharedHttpClient.instance.fetchTextFollowingRedirects(jsonUrl, headers)
        if (fetched != null && fetched.second.trim().startsWith("[")) {
            val parsed = parseRedditListingJson(finalUrl, fetched.second, headers)
            if (parsed != null && parsed.candidates.isNotEmpty()) {
                return@withContext parsed
            }
        }

        runCatching { fallbackResolver(finalUrl, headers["Referer"]) }.getOrNull()
    }

    internal fun parseRedditListingJson(pageUrl: String, jsonText: String, headers: Map<String, String>): SniffResult? {
        val arr = runCatching { JSONArray(jsonText) }.getOrNull() ?: return null
        val post = arr.optJSONObject(0)
            ?.optJSONObject("data")
            ?.optJSONArray("children")
            ?.optJSONObject(0)
            ?.optJSONObject("data")
            ?: return null

        val redditVid = post.optJSONObject("secure_media")?.optJSONObject("reddit_video")
            ?: post.optJSONObject("media")?.optJSONObject("reddit_video")
            ?: post.optJSONArray("crosspost_parent_list")?.optJSONObject(0)
                ?.optJSONObject("secure_media")?.optJSONObject("reddit_video")
            ?: return null

        val candidates = ArrayList<MediaCandidate>()
        val hls = redditVid.optString("hls_url")
        val dash = redditVid.optString("dash_url")
        val fallbackMp4 = redditVid.optString("fallback_url")
        val height = redditVid.optInt("height", 720)
        val duration = redditVid.optLong("duration", 0L)

        if (hls.isNotBlank()) {
            candidates += MediaCandidate(hls, MediaKind.HLS, "application/vnd.apple.mpegurl", 92, headers, "Auto HLS", height)
        }
        if (dash.isNotBlank()) {
            candidates += MediaCandidate(dash, MediaKind.DASH, "application/dash+xml", 86, headers, "Adaptive DASH", height)
        }
        if (fallbackMp4.isNotBlank()) {
            val audioGuess = fallbackMp4.replace(Regex("""DASH_\d+\.mp4"""), "DASH_audio.mp4")
                .takeIf { it != fallbackMp4 }
            candidates += MediaCandidate(
                url = fallbackMp4,
                kind = MediaKind.VIDEO,
                mime = "video/mp4",
                score = 80,
                headers = headers,
                qualityLabel = "${height}p MP4",
                height = height,
                audioUrl = audioGuess
            )
        }

        val ranked = candidates.distinctBy { it.url }.sortedByDescending { it.score }
        if (ranked.isEmpty()) return null
        val thumb = post.optString("thumbnail").takeIf { StreamPicker.isHttpUrl(it) }
        return SniffResult(
            pageUrl = pageUrl,
            title = post.optString("title").ifBlank { "Reddit Video" },
            thumbnail = thumb,
            candidates = ranked,
            uploader = post.optString("author"),
            durationSec = duration,
            extractorName = name
        )
    }
}

/** Normalizes Instagram links and uses yt-dlp + embed/HtmlMediaParser fallback. */
class InstagramExtractor(
    private val context: Context,
    private val fallbackResolver: (url: String, referer: String?) -> SniffResult?
) : MediaExtractor {
    override val name: String = "Instagram"

    override fun canHandle(url: String): Boolean {
        val rule = SiteRulesLoader.getRule(context, "instagram")
        return StreamPicker.isInstagramUrl(url) || (rule != null && SiteRulesLoader.hostMatches(url, rule.hosts))
    }

    override suspend fun extract(url: String): SniffResult? = withContext(Dispatchers.IO) {
        val igHeaders = siteHeaders("https://www.instagram.com/", "https://www.instagram.com")
        var target = StreamPicker.normalizeInstagramUrl(url)
        if (target.contains("/share/", ignoreCase = true) || url.contains("instagr.am", ignoreCase = true)) {
            val redirected = SharedHttpClient.instance.resolveFinalUrl(url, igHeaders)
            if (StreamPicker.isHttpUrl(redirected) && !redirected.contains("/accounts/login", ignoreCase = true)) {
                target = StreamPicker.normalizeInstagramUrl(redirected)
            }
        }

        val ytdlpResult = runCatching { fallbackResolver(target, "https://www.instagram.com/") }.getOrNull()
        if (ytdlpResult != null && ytdlpResult.candidates.isNotEmpty()) {
            return@withContext ytdlpResult.copy(pageUrl = url)
        }

        for (embedUrl in StreamPicker.buildInstagramEmbedUrls(target)) {
            val fetched = SharedHttpClient.instance.fetchTextFollowingRedirects(embedUrl, igHeaders) ?: continue
            val parsed = StreamPicker.extractInstagramMediaFromHtml(target, fetched.second)
            if (parsed != null) {
                val streamHeaders = StreamPicker.sanitizeStreamHeaders(igHeaders, fetched.first)
                return@withContext SniffResult(
                    pageUrl = url,
                    title = parsed.title,
                    thumbnail = parsed.thumbnailUrl.ifBlank { null },
                    candidates = listOf(
                        MediaCandidate(parsed.videoUrl, MediaKind.VIDEO, "video/mp4", 82, streamHeaders, "HD MP4", 720)
                    ),
                    uploader = parsed.uploader,
                    extractorName = "$name:Embed"
                )
            }
            val generic = HtmlMediaParser.parse(fetched.second, fetched.first)
            if (generic.candidates.isNotEmpty()) {
                val streamHeaders = StreamPicker.sanitizeStreamHeaders(igHeaders, fetched.first)
                return@withContext SniffResult(
                    pageUrl = url,
                    title = generic.title ?: "Instagram Video",
                    thumbnail = generic.thumbnail,
                    candidates = generic.candidates.map { MediaCandidate(it.url, it.kind, it.mime, it.score, streamHeaders) },
                    extractorName = "$name:Sniff"
                )
            }
        }
        Log.w("YPlaySocial", "Instagram extraction exhausted for $target")
        null
    }
}
