package com.yplay.player.data

import android.content.Context
import android.webkit.CookieManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import java.net.URI

data class SiteCookieStatus(
    val siteKey: String,
    val label: String,
    val domains: List<String>,
    val isSignedIn: Boolean
)

/**
 * App-private per-site cookie vault for optional gated social/video streams.
 * Raw cookie values stay in MODE_PRIVATE storage and are never included in debug logs or UI summaries.
 */
class CookieStore private constructor(private val appContext: Context) {

    private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _statuses = MutableStateFlow(buildStatuses())
    val statuses: StateFlow<List<SiteCookieStatus>> = _statuses.asStateFlow()

    fun setCookieHeader(siteKey: String, rawHeader: String) {
        val clean = rawHeader.trim()
        if (clean.isBlank()) {
            clearSite(siteKey)
            return
        }
        prefs.edit().putString(keyFor(siteKey), clean).apply()
        _statuses.value = buildStatuses()
    }

    fun importFromWebView(siteKey: String): Boolean {
        val spec = SUPPORTED_SITES.firstOrNull { it.key == siteKey } ?: return false
        val cm = runCatching { CookieManager.getInstance() }.getOrNull() ?: return false
        val merged = LinkedHashMap<String, String>()
        for (domain in spec.domains) {
            // Query both apex and www. host-only cookies (used by Instagram, TikTok, Reddit, Pinterest).
            val rawApex = runCatching { cm.getCookie("https://$domain") }.getOrNull().orEmpty()
            parseCookiePairs(rawApex, merged)
            if (!domain.startsWith("www.") && !domain.startsWith("accounts.")) {
                val rawWww = runCatching { cm.getCookie("https://www.$domain") }.getOrNull().orEmpty()
                parseCookiePairs(rawWww, merged)
            }
        }
        if (merged.isEmpty()) return false
        val header = merged.entries.joinToString("; ") { "${it.key}=${it.value}" }
        prefs.edit().putString(keyFor(siteKey), header).apply()
        _statuses.value = buildStatuses()
        return true
    }

    fun clearSite(siteKey: String) {
        prefs.edit().remove(keyFor(siteKey)).apply()
        val spec = SUPPORTED_SITES.firstOrNull { it.key == siteKey }
        if (spec != null) {
            runCatching {
                val cm = CookieManager.getInstance()
                for (d in spec.domains) {
                    val origins = if (!d.startsWith("www.") && !d.startsWith("accounts.")) {
                        listOf("https://$d", "https://www.$d")
                    } else {
                        listOf("https://$d")
                    }
                    for (origin in origins) {
                        val existing = cm.getCookie(origin).orEmpty()
                        existing.split(';').forEach { part ->
                            val name = part.substringBefore('=').trim()
                            if (name.isNotEmpty()) {
                                cm.setCookie(origin, "$name=; Max-Age=0; path=/; Secure")
                                cm.setCookie(origin, "$name=; Domain=.$d; Max-Age=0; path=/; Secure")
                            }
                        }
                    }
                }
                cm.flush()
            }
        }
        _statuses.value = buildStatuses()
    }

    fun clearAll() {
        prefs.edit().clear().apply()
        runCatching {
            val cm = CookieManager.getInstance()
            cm.removeAllCookies(null)
            cm.flush()
        }
        _statuses.value = buildStatuses()
    }

    fun cookieHeaderForUrl(url: String): String? {
        val host = runCatching { URI(url).host?.lowercase() }.getOrNull() ?: return null
        val matched = SUPPORTED_SITES.firstOrNull { spec ->
            spec.domains.any { d -> host == d || host.endsWith(".$d") }
        } ?: return null
        val stored = prefs.getString(keyFor(matched.key), null)?.trim()
        return stored?.takeIf { it.isNotBlank() }
    }

    /** Writes a temporary domain-scoped Netscape cookies.txt file for embedded yt-dlp (caller deletes in finally). */
    fun exportNetscapeCookieFile(targetUrl: String, cacheDir: File): File? {
        val host = runCatching { URI(targetUrl).host?.lowercase() }.getOrNull() ?: return null
        val matched = SUPPORTED_SITES.firstOrNull { spec ->
            spec.domains.any { d -> host == d || host.endsWith(".$d") }
        } ?: return null
        val rawHeader = prefs.getString(keyFor(matched.key), null)?.trim().orEmpty()
        if (rawHeader.isBlank()) return null

        val pairs = LinkedHashMap<String, String>()
        parseCookiePairs(rawHeader, pairs)
        if (pairs.isEmpty()) return null

        val expiresSec = (System.currentTimeMillis() / 1000L) + 86_400L
        val cookieFile = File.createTempFile("yp_ck_", ".txt", cacheDir)
        return try {
            val text = buildString {
                appendLine("# Netscape HTTP Cookie File")
                for (domain in matched.domains) {
                    val netscapeDomain = if (domain.startsWith(".")) domain else ".$domain"
                    for ((name, value) in pairs) {
                        append(netscapeDomain)
                        append('\t').append("TRUE")
                        append('\t').append('/')
                        append('\t').append("TRUE")
                        append('\t').append(expiresSec)
                        append('\t').append(name)
                        append('\t').appendLine(value)
                    }
                }
            }
            cookieFile.writeText(text, Charsets.UTF_8)
            cookieFile
        } catch (_: Throwable) {
            runCatching { cookieFile.delete() }
            null
        }
    }

    private fun parseCookiePairs(raw: String, out: MutableMap<String, String>) {
        if (raw.isBlank()) return
        raw.split(';').forEach { part ->
            val idx = part.indexOf('=')
            if (idx > 0) {
                val name = part.substring(0, idx).trim()
                val value = part.substring(idx + 1).trim()
                if (name.isNotEmpty()) out[name] = value
            }
        }
    }

    private fun buildStatuses(): List<SiteCookieStatus> = SUPPORTED_SITES.map { spec ->
        val raw = prefs.getString(keyFor(spec.key), null)
        SiteCookieStatus(
            siteKey = spec.key,
            label = spec.label,
            domains = spec.domains,
            isSignedIn = !raw.isNullOrBlank()
        )
    }

    private fun keyFor(siteKey: String): String = "cookie_${siteKey.lowercase()}"

    data class SiteSpec(val key: String, val label: String, val loginUrl: String, val domains: List<String>)

    companion object {
        private const val PREFS_NAME = "yplay_site_cookies"

        val SUPPORTED_SITES = listOf(
            SiteSpec("youtube", "YouTube", "https://accounts.google.com/ServiceLogin?service=youtube", listOf("youtube.com", "youtu.be", "accounts.google.com")),
            SiteSpec("instagram", "Instagram", "https://www.instagram.com/accounts/login/", listOf("instagram.com", "instagr.am")),
            SiteSpec("tiktok", "TikTok", "https://www.tiktok.com/login", listOf("tiktok.com")),
            SiteSpec("x", "X / Twitter", "https://x.com/i/flow/login", listOf("x.com", "twitter.com")),
            SiteSpec("reddit", "Reddit", "https://www.reddit.com/login/", listOf("reddit.com")),
            SiteSpec("pinterest", "Pinterest", "https://www.pinterest.com/login/", listOf("pinterest.com")),
            SiteSpec("facebook", "Facebook", "https://m.facebook.com/login/", listOf("facebook.com", "fb.watch")),
            SiteSpec("vimeo", "Vimeo", "https://vimeo.com/log_in", listOf("vimeo.com")),
            SiteSpec("dailymotion", "Dailymotion", "https://www.dailymotion.com/signin", listOf("dailymotion.com")),
            SiteSpec("twitch", "Twitch", "https://www.twitch.tv/login", listOf("twitch.tv"))
        )

        @Volatile
        private var instance: CookieStore? = null

        fun get(context: Context): CookieStore {
            instance?.let { return it }
            return synchronized(this) {
                instance ?: CookieStore(context.applicationContext).also { instance = it }
            }
        }
    }
}
