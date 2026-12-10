package com.yplay.player.data

import android.content.Context
import android.webkit.CookieManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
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
            val raw = runCatching { cm.getCookie("https://$domain") }.getOrNull().orEmpty()
            parseCookiePairs(raw, merged)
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
                    val existing = cm.getCookie("https://$d").orEmpty()
                    existing.split(';').forEach { part ->
                        val name = part.substringBefore('=').trim()
                        if (name.isNotEmpty()) {
                            cm.setCookie("https://$d", "$name=; Max-Age=0; path=/")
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
        if (!stored.isNullOrBlank()) return stored
        val cmCookie = runCatching { CookieManager.getInstance().getCookie(url) }.getOrNull()?.trim()
        return cmCookie?.takeIf { it.isNotBlank() }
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
            SiteSpec("instagram", "Instagram", "https://www.instagram.com/accounts/login/", listOf("instagram.com")),
            SiteSpec("tiktok", "TikTok", "https://www.tiktok.com/login", listOf("tiktok.com")),
            SiteSpec("x", "X / Twitter", "https://x.com/i/flow/login", listOf("x.com", "twitter.com")),
            SiteSpec("reddit", "Reddit", "https://www.reddit.com/login/", listOf("reddit.com")),
            SiteSpec("pinterest", "Pinterest", "https://www.pinterest.com/login/", listOf("pinterest.com"))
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
