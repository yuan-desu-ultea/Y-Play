package com.yplay.player.extract

import com.yplay.player.extractor.SharedHttpClient
import com.yplay.player.extractor.StreamPicker
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.Request
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.net.URI

enum class MediaKind { HLS, DASH, VIDEO, AUDIO }

data class MediaCandidate(
    val url: String,
    val kind: MediaKind,
    val mime: String?,
    val score: Int,
    val headers: Map<String, String>,
    val qualityLabel: String = "",
    val height: Int = 0,
    val audioUrl: String? = null
)

data class SniffResult(
    val pageUrl: String,
    val title: String?,
    val thumbnail: String?,
    val candidates: List<MediaCandidate>,
    val uploader: String = "",
    val durationSec: Long = 0L,
    val isLive: Boolean = false,
    val extractorName: String = "MediaSniffer"
)

/** Every site extractor (YouTube, social, sniffer, WebView) implements this. Router picks first handler. */
interface MediaExtractor {
    val name: String
    fun canHandle(url: String): Boolean
    suspend fun extract(url: String): SniffResult?
}

internal data class RawCandidate(val url: String, val kind: MediaKind, val mime: String?, val score: Int)

internal data class ParsedPage(
    val title: String?,
    val thumbnail: String?,
    val candidates: List<RawCandidate>,
    val embeds: List<String>
)

internal fun kindOf(url: String, mime: String?): MediaKind? {
    val m = mime?.substringBefore(';')?.trim()?.lowercase().orEmpty()
    val rawLow = url.lowercase()
    val path = rawLow.substringBefore('#').substringBefore('?')
    val query = rawLow.substringAfter('?', "")
    fun ext(vararg e: String) = e.any { path.endsWith(it) }
    // Never capture single segmented .ts/.m4s chunks as standalone streams
    if (ext(".ts", ".m4s", ".cmfv", ".cmfa", ".vtt", ".srt")) return null
    return when {
        ext(".m3u8") || m == "application/vnd.apple.mpegurl" || m == "application/x-mpegurl" ||
            query.contains("format=m3u8") || rawLow.contains("/manifest(format=m3u8") -> MediaKind.HLS
        ext(".mpd") || m == "application/dash+xml" || query.contains("format=mpd") ||
            rawLow.contains("/manifest(format=mpd") -> MediaKind.DASH
        m.startsWith("video/") || ext(".mp4", ".webm", ".m4v", ".mov", ".mkv") ||
            query.contains("mime=video/") || query.contains("mime=video%2f") ||
            (rawLow.contains("videoplayback") && !query.contains("mime=audio")) -> MediaKind.VIDEO
        m.startsWith("audio/") || ext(".mp3", ".m4a", ".aac", ".ogg", ".opus", ".flac") ||
            query.contains("mime=audio/") || query.contains("mime=audio%2f") -> MediaKind.AUDIO
        else -> null
    }
}

/** Pure HTML/text media parser with zero Android or network dependencies (unit-testable on JVM). */
internal object HtmlMediaParser {
    private val TAG = Regex("""<(meta|video|audio|source|iframe|link)\b[^>]*>""", RegexOption.IGNORE_CASE)
    private val ATTR = Regex("""([a-zA-Z_:][-a-zA-Z0-9_:.]*)\s*=\s*(?:"([^"]*)"|'([^']*)')""")
    private val TITLE = Regex("""<title[^>]*>([^<]{1,300})</title>""", RegexOption.IGNORE_CASE)
    private val LD_URL = Regex("""\"(?:contentUrl|embedUrl|video_url|videoUrl|mp4_url|mp4|hlsUrl|hls_url|hlsManifestUrl|dashManifestUrl|manifestUrl|manifest_url|playAddr|downloadAddr|browser_native_hd_url|browser_native_sd_url|playable_url_quality_hd|playable_url|mediaUrl|streamUrl|stream_url|videoSrc|video_src|file|src)\"\s*:\s*\"([^\"]+)\"""")
    private val GENERIC_JSON_URL = Regex("""\"(?:url|href|uri)\"\s*:\s*\"([^\"]+)\"""")
    private val RAW_URL = Regex(
        """(?:https?:)?//[^\s"'<>\\()]+?\.(?:m3u8|mpd|mp4|webm|m4v|mov|mp3|m4a|aac|ogg|opus|flac)(?![A-Za-z0-9_.-])(?:\?[^\s"'<>\\()]*)?""",
        RegexOption.IGNORE_CASE
    )
    private val RES = Regex("""(?<![0-9])(\d{3,4})p(?![a-z])""")
    internal val JUNK = Regex("""sprite|thumb|poster|favicon|init\.mp4|/seg(ment)?[-_]?\d|chunk[-_]?\d""")
    internal val AD = Regex("""(^|[/_.-])(ads?|adserver|preroll|doubleclick|beacon)([/_.?-]|$)""")
    internal val EMBED_SKIP = Regex("""doubleclick|googlesyndication|adservice|/ads?/|facebook\.com/plugins|twitter\.com/widgets|recaptcha|googletagmanager""")

    fun parse(rawHtml: String, baseUrl: String): ParsedPage {
        val html = unescape(rawHtml)
        val found = LinkedHashMap<String, RawCandidate>()
        val embeds = LinkedHashSet<String>()
        var title: String? = null
        var thumb: String? = null

        fun add(candidate: String?, mime: String?, bonus: Int, fallback: MediaKind? = null) {
            val url = resolve(baseUrl, candidate) ?: return
            val kind = kindOf(url, mime) ?: fallback ?: return
            if (BackendPopupAdBlocker.isBlockedMediaCandidateUrl(url)) return
            val low = url.lowercase()
            val c = RawCandidate(url, kind, mime, score(low, kind, bonus))
            val old = found[url]
            if (old == null || old.score < c.score) found[url] = c
        }

        fun addJsonMedia(rawUrl: String?, bonus: Int) {
            val resolved = resolve(baseUrl, rawUrl) ?: return
            val fallback = when {
                resolved.contains(".m3u8", true) || resolved.contains("m3u8", true) -> MediaKind.HLS
                resolved.contains(".mpd", true) -> MediaKind.DASH
                resolved.contains(".mp3", true) || resolved.contains(".m4a", true) -> MediaKind.AUDIO
                else -> MediaKind.VIDEO
            }
            add(resolved, null, bonus, fallback)
        }

        fun embed(candidate: String?) {
            val url = resolve(baseUrl, candidate) ?: return
            val dnsResolver = SharedHttpClient.instance.dnsResolver
            val blocked = BackendPopupAdBlocker.isBlockedSubresourceUrl(url) { host ->
                dnsResolver.isHostBlockedByPolicy(host)
            }
            if (!blocked && !EMBED_SKIP.containsMatchIn(url.lowercase()) && embeds.size < 6) {
                embeds.add(url)
            }
        }

        for (m in TAG.findAll(html)) {
            val tag = m.groupValues[1].lowercase()
            val a = attrs(m.value)
            when (tag) {
                "meta" -> {
                    val key = (a["property"] ?: a["name"])?.lowercase() ?: continue
                    val value = a["content"] ?: continue
                    when (key) {
                        "og:title", "twitter:title" -> if (title == null) title = value
                        "og:image", "og:image:url", "twitter:image" -> if (thumb == null) thumb = resolve(baseUrl, value)
                        "og:video", "og:video:url", "og:video:secure_url",
                        "og:audio", "og:audio:url", "og:audio:secure_url",
                        "twitter:player:stream" -> {
                            val resolved = resolve(baseUrl, value).orEmpty()
                            if (kindOf(resolved, null) != null) add(value, null, 30) else embed(value)
                        }
                        "twitter:player" -> embed(value)
                    }
                }
                "video", "audio", "source" -> {
                    val fallback = if (tag == "audio") MediaKind.AUDIO else MediaKind.VIDEO
                    add(a["src"] ?: a["data-src"], a["type"], 25, fallback)
                }
                "iframe" -> embed(a["src"] ?: a["data-src"])
                "link" -> {
                    val rel = a["rel"]?.lowercase().orEmpty()
                    val asType = a["as"]?.lowercase().orEmpty()
                    if (rel.contains("preload") && (asType == "video" || asType == "audio")) {
                        add(a["href"], a["type"], 18, if (asType == "audio") MediaKind.AUDIO else MediaKind.VIDEO)
                    }
                }
            }
        }
        LD_URL.findAll(html).forEach { addJsonMedia(it.groupValues[1], 24) }
        GENERIC_JSON_URL.findAll(html).forEach { add(it.groupValues[1], null, 18) }
        RAW_URL.findAll(html).forEach { add(it.value, null, 0) }
        if (title == null) title = TITLE.find(html)?.groupValues?.get(1)?.trim()

        return ParsedPage(title, thumb, found.values.toList(), embeds.toList())
    }

    private fun attrs(tag: String): Map<String, String> {
        val map = HashMap<String, String>()
        for (m in ATTR.findAll(tag)) {
            val key = m.groupValues[1].lowercase()
            if (!map.containsKey(key)) map[key] = m.groupValues[2].ifEmpty { m.groupValues[3] }
        }
        return map
    }

    internal fun score(url: String, kind: MediaKind, bonus: Int): Int {
        var s = bonus + when (kind) {
            MediaKind.HLS -> 80
            MediaKind.DASH -> 70
            MediaKind.VIDEO -> 60
            MediaKind.AUDIO -> 40
        }
        RES.find(url)?.groupValues?.get(1)?.toIntOrNull()?.let { s += (it / 100).coerceAtMost(20) }
        if (kind == MediaKind.HLS && "master" in url) s += 5
        if (AD.containsMatchIn(url)) s -= 60
        return s
    }

    fun unescape(s: String): String = s
        .replace("\\/", "/")
        .replace("\\x2F", "/", ignoreCase = true)
        .replace("\\x26", "&", ignoreCase = true)
        .replace("\\x3D", "=", ignoreCase = true)
        .replace("\\x3A", ":", ignoreCase = true)
        .replace("\\u0026", "&", ignoreCase = true)
        .replace("\\u002F", "/", ignoreCase = true)
        .replace("\\u003D", "=", ignoreCase = true)
        .replace("\\u003C", "<", ignoreCase = true)
        .replace("\\u003E", ">", ignoreCase = true)
        .replace("\\u0025", "%", ignoreCase = true)
        .replace("\\\"", "\"")
        .replace("&amp;", "&")

    private fun resolve(base: String, raw: String?): String? {
        val cleaned = raw?.trim()?.trimEnd(',', ';', '.', ')') ?: return null
        if (cleaned.isEmpty() || cleaned.startsWith("blob:") || cleaned.startsWith("data:")) return null
        return try {
            URI(base).resolve(cleaned.replace(" ", "%20")).toString().takeIf { it.startsWith("http") }
        } catch (g: ExtractGateException) {
            throw g
        } catch (_: Exception) {
            null
        }
    }

    private fun detectGateWall(html: String, finalUrl: String): ExtractGateException? {
        val lowUrl = finalUrl.lowercase()
        val lowBody = html.take(48_000).lowercase()
        return when {
            lowUrl.contains("/accounts/login") || lowUrl.contains("accounts.google.com") ||
                lowBody.contains("log in to continue") || lowBody.contains("sign in to view") ->
                ExtractGateException(ExtractFailureReason.NEEDS_SIGN_IN, 401, "Login required by page")
            lowUrl.contains("consent.youtube") || lowBody.contains("captcha") ||
                lowBody.contains("cf-challenge") || lowBody.contains("access denied") ->
                ExtractGateException(ExtractFailureReason.SITE_BLOCKED, 403, "Consent or anti-bot wall blocked static fetch")
            else -> null
        }
    }
}

/**
 * Generic HTML/regex media extractor with parallel Range probes on shared HTTP/2 OkHttp pool.
 * Registered right before WebViewNetworkSniffer in LinkRouter.
 */
class MediaSniffer(
    private val userAgent: String = DEFAULT_UA,
    private val maxHtmlBytes: Int = 6_000_000,
    private val probeLimit: Int = 10,
    private val followEmbeds: Boolean = true,
    private val extraHeaders: Map<String, String> = emptyMap(),
    private val cookieProvider: ((String) -> String?)? = null
) : MediaExtractor {

    override val name: String = "MediaSniffer"

    override fun canHandle(url: String): Boolean =
        url.startsWith("http://", ignoreCase = true) || url.startsWith("https://", ignoreCase = true)

    override suspend fun extract(url: String): SniffResult? =
        withContext(Dispatchers.IO) { sniff(url.trim(), null, 0) }

    private class Page(val finalUrl: String, val contentType: String, val body: String?)

    private suspend fun sniff(url: String, referer: String?, depth: Int): SniffResult? {
        if (depth == 0 && StreamPicker.isInstagramUrl(url) && !url.contains("/embed", ignoreCase = true)) {
            for (embedUrl in StreamPicker.buildInstagramEmbedUrls(url)) {
                val r = runCatching { sniff(embedUrl, "https://www.instagram.com/", 1) }.getOrNull()
                if (r != null && r.candidates.isNotEmpty()) {
                    return r.copy(pageUrl = url, extractorName = "$name:IgEmbed")
                }
            }
        }
        val reqHeaders = pageHeaders(url, referer)
        val page = fetch(url, reqHeaders) ?: return null

        val direct = kindOf(page.finalUrl, page.contentType)
        if (direct != null) {
            val c = MediaCandidate(page.finalUrl, direct, page.contentType.ifEmpty { null }, 100, mediaHeaders(page.finalUrl, page.finalUrl))
            return SniffResult(
                pageUrl = page.finalUrl,
                title = null,
                thumbnail = null,
                candidates = listOf(c),
                extractorName = name
            )
        }

        val html = page.body ?: return null
        val parsed = HtmlMediaParser.parse(html, page.finalUrl)
        val verified = verify(parsed.candidates, page.finalUrl)

        if (verified.isEmpty() && followEmbeds && depth == 0) {
            for (embedUrl in parsed.embeds.take(3)) {
                val r = runCatching { sniff(embedUrl, page.finalUrl, 1) }.getOrNull()
                if (r != null && r.candidates.isNotEmpty()) {
                    return r.copy(
                        pageUrl = page.finalUrl,
                        title = parsed.title ?: r.title,
                        thumbnail = parsed.thumbnail ?: r.thumbnail,
                        extractorName = "$name:Embed"
                    )
                }
            }
        }
        if (verified.isEmpty()) {
            detectGateWall(html, page.finalUrl)?.let { throw it }
            return null
        }
        return SniffResult(
            pageUrl = page.finalUrl,
            title = parsed.title,
            thumbnail = parsed.thumbnail,
            candidates = verified,
            extractorName = name
        )
    }

    private suspend fun verify(raw: List<RawCandidate>, pageUrl: String): List<MediaCandidate> =
        coroutineScope {
            val dnsResolver = SharedHttpClient.instance.dnsResolver
            raw.asSequence()
                .filterNot { cand ->
                    BackendPopupAdBlocker.isBlockedMediaCandidateUrl(cand.url) { host ->
                        dnsResolver.isHostBlockedByPolicy(host)
                    }
                }
                .sortedByDescending { it.score }
                .take(probeLimit)
                .toList()
                .map { c ->
                    val perHostHdrs = mediaHeaders(pageUrl, c.url)
                    async(Dispatchers.IO) { c to (probe(c, perHostHdrs) to perHostHdrs) }
                }
                .awaitAll()
                .mapNotNull { (c, pair) ->
                    val (ok, perHostHdrs) = pair
                    when (ok) {
                        false -> null
                        true -> MediaCandidate(c.url, c.kind, c.mime, c.score, perHostHdrs)
                        null -> MediaCandidate(c.url, c.kind, c.mime, (c.score - 25).coerceAtMost(60), perHostHdrs)
                    }
                }
                .sortedByDescending { it.score }
        }

    /** true = valid media, false = definitely not media, null = inconclusive (CDN rejects Range/bot check). */
    private fun probe(c: RawCandidate, headers: Map<String, String>): Boolean? {
        val builder = Request.Builder().url(c.url).get()
        headers.forEach { (k, v) -> builder.header(k, v) }
        cookieProvider?.invoke(c.url)?.takeIf { it.isNotBlank() && headers.keys.none { k -> k.equals("Cookie", true) } }
            ?.let { builder.header("Cookie", it) }
        if (c.kind != MediaKind.HLS && c.kind != MediaKind.DASH) {
            builder.header("Range", "bytes=0-2047")
        }
        return try {
            SharedHttpClient.instance.client.newCall(builder.build()).execute().use { resp ->
                val code = resp.code
                if (code !in 200..299) {
                    return if (code in setOf(400, 401, 403, 405, 416, 429)) null else false
                }
                val type = resp.header("Content-Type")?.substringBefore(';')?.trim()?.lowercase().orEmpty()
                if (type.contains("html")) return false
                if (type.contains("mpegurl") || type.startsWith("video/") || type.startsWith("audio/")) {
                    return true
                }
                val stream = resp.body?.byteStream() ?: return true
                when (c.kind) {
                    MediaKind.HLS -> {
                        val head = firstBytes(stream, 2048).trimStart('\uFEFF').trim()
                        head.contains("#EXTM3U", ignoreCase = true)
                    }
                    MediaKind.DASH -> {
                        val head = firstBytes(stream, 2048).trimStart('\uFEFF').trim()
                        head.contains("<MPD", ignoreCase = true)
                    }
                    else -> true
                }
            }
        } catch (_: IOException) {
            null
        }
    }

    private fun fetch(startUrl: String, headers: Map<String, String>): Page? {
        val builder = Request.Builder().url(startUrl).get()
        headers.forEach { (k, v) -> builder.header(k, v) }
        return try {
            SharedHttpClient.instance.client.newCall(builder.build()).execute().use { resp ->
                if (resp.code !in 200..299) {
                    when (resp.code) {
                        401 -> throw ExtractGateException(ExtractFailureReason.NEEDS_SIGN_IN, 401, "HTTP 401 login required")
                        429 -> throw ExtractGateException(ExtractFailureReason.RATE_LIMITED, 429, "HTTP 429 rate limited")
                        403 -> throw ExtractGateException(ExtractFailureReason.SITE_BLOCKED, 403, "HTTP 403 blocked")
                        else -> return null
                    }
                }
                val finalUrl = resp.request.url.toString()
                val rawType = resp.header("Content-Type").orEmpty()
                val type = rawType.substringBefore(';').trim().lowercase()
                if (kindOf(finalUrl, type) != null) return Page(finalUrl, type, null)
                val htmlish = type.startsWith("text/") || type.contains("html") ||
                    type.contains("json") || type.contains("xml")
                if (!htmlish) return Page(finalUrl, type, null)
                val charset = Regex("charset=([\\w-]+)", RegexOption.IGNORE_CASE)
                    .find(rawType)?.groupValues?.get(1) ?: "UTF-8"
                val stream = resp.body?.byteStream() ?: return Page(finalUrl, type, "")
                val body = readCapped(stream, maxHtmlBytes, charset)
                Page(finalUrl, type, body)
            }
        } catch (g: ExtractGateException) {
            throw g
        } catch (_: Exception) {
            null
        }
    }

    private fun detectGateWall(html: String, finalUrl: String): ExtractGateException? {
        val lowUrl = finalUrl.lowercase()
        val lowBody = html.take(48_000).lowercase()
        return when {
            lowUrl.contains("/accounts/login") || lowUrl.contains("accounts.google.com") ||
                lowBody.contains("log in to continue") || lowBody.contains("sign in to view") ->
                ExtractGateException(ExtractFailureReason.NEEDS_SIGN_IN, 401, "Login required by page")
            lowUrl.contains("consent.youtube") || lowBody.contains("captcha") ||
                lowBody.contains("cf-challenge") || lowBody.contains("access denied") ->
                ExtractGateException(ExtractFailureReason.SITE_BLOCKED, 403, "Consent or anti-bot wall blocked static fetch")
            else -> null
        }
    }

    private fun readCapped(input: InputStream, cap: Int, charset: String): String {
        val out = ByteArrayOutputStream()
        val buf = ByteArray(8192)
        while (out.size() < cap) {
            val n = input.read(buf)
            if (n < 0) break
            out.write(buf, 0, n)
        }
        return try {
            out.toString(charset)
        } catch (_: Exception) {
            out.toString("UTF-8")
        }
    }

    private fun firstBytes(input: InputStream, n: Int): String {
        val buf = ByteArray(n)
        val read = input.read(buf)
        return if (read <= 0) "" else String(buf, 0, read, Charsets.UTF_8)
    }

    private fun pageHeaders(url: String, referer: String?): Map<String, String> = buildMap {
        put("User-Agent", userAgent)
        put("Accept", "text/html,application/xhtml+xml,*/*;q=0.8")
        put("Accept-Language", "en-US,en;q=0.9")
        referer?.let { put("Referer", it) }
        cookieProvider?.invoke(url)?.takeIf { it.isNotBlank() }?.let { put("Cookie", it) }
        putAll(extraHeaders)
    }

    private fun mediaHeaders(pageUrl: String, candidateUrl: String): Map<String, String> {
        val pageUri = runCatching { URI(pageUrl) }.getOrNull()
        val origin = pageUri?.let { "${it.scheme}://${it.authority}" }
        val pageHost = pageUri?.host?.lowercase().orEmpty()
        val candHost = runCatching { URI(candidateUrl).host?.lowercase().orEmpty() }.getOrElse { "" }
        val sameHost = pageHost.isNotEmpty() && (candHost == pageHost || candHost.endsWith(".$pageHost"))
        return buildMap {
            put("User-Agent", userAgent)
            put("Referer", pageUrl)
            origin?.let { put("Origin", it) }
            if (sameHost) {
                cookieProvider?.invoke(candidateUrl)?.takeIf { it.isNotBlank() }?.let { put("Cookie", it) }
            }
            putAll(extraHeaders)
        }
    }

    companion object {
        const val DEFAULT_UA =
            "Mozilla/5.0 (Linux; Android 15; Pixel 9) AppleWebKit/537.36 " +
                "(KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"
    }
}
