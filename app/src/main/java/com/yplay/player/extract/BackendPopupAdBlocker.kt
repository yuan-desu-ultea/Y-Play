package com.yplay.player.extract

import java.net.URI

internal enum class NavigationDecision {
    ALLOW,
    BLOCK_AD_OR_DNS,
    BLOCK_OFFSITE_REDIRECT
}

/**
 * Pure backend-only Popup, Ad, Pre-Roll, and Stay-on-Site Navigation shield used by
 * [WebViewNetworkSniffer], [YPlayLocalDnsProxy], and [MediaSniffer].
 */
internal object BackendPopupAdBlocker {

    private val BLOCKED_HOST_SUFFIXES = setOf(
        // Major ad & tracking networks
        "doubleclick.net",
        "googlesyndication.com",
        "googleadservices.com",
        "adservice.google.com",
        "googletagmanager.com",
        "google-analytics.com",
        "analytics.google.com",
        "taboola.com",
        "outbrain.com",
        "mgid.com",
        "revcontent.com",
        "criteo.com",
        "criteo.net",
        "pubmatic.com",
        "rubiconproject.com",
        "openx.net",
        "appnexus.com",
        "adnxs.com",
        "casalemedia.com",
        "sharethrough.com",
        "amazon-adsystem.com",
        "moatads.com",
        "scorecardresearch.com",
        "quantserve.com",
        "chartbeat.com",
        "segment.io",
        "hotjar.com",
        "clarity.ms",
        // Popunder / click-hijack / streaming redirect networks
        "popads.net",
        "popcash.net",
        "propellerads.com",
        "propellerclick.com",
        "onclickalgo.com",
        "onclkds.com",
        "adsterra.com",
        "effectivegatecpm.com",
        "highperformanceformat.com",
        "profitablegatecpm.com",
        "exoclick.com",
        "exosrv.com",
        "juicyads.com",
        "trafficjunky.net",
        "hilltopads.net",
        "clickadu.com",
        "adcash.com",
        "acscdn.com",
        "adskeeper.co.uk",
        "adskeeper.com",
        "adtng.com",
        "pushwoosh.com",
        "richpush.co",
        "galaksion.com",
        "evadav.com",
        "monetag.com",
        "a-ads.com",
        "tsyndicate.com",
        "realsrv.com",
        "betteradsystem.com",
        "adsco.re",
        "whos.amung.us",
        "mc.yandex.ru",
        "connect.facebook.net"
    )

    private val SAFE_MEDIA_HOSTS = setOf(
        "googlevideo.com",
        "ytimg.com",
        "ggpht.com",
        "youtube.com",
        "youtu.be",
        "youtube-nocookie.com",
        "cdninstagram.com",
        "instagram.com",
        "fbcdn.net",
        "twimg.com",
        "tiktokcdn.com",
        "tiktokcdn-us.com",
        "redd.it",
        "redditmedia.com",
        "vimeocdn.com",
        "akamaihd.net",
        "cloudfront.net",
        "fastly.net",
        "cloudflare.com"
    )

    private val AD_SUBDOMAIN_LABEL = Regex(
        """^(?:ad|ads|adserv|adserver|adservice|adsystem|adtrack|adnxs|popunder|popup|pops|pop|track|tracker|telemetry|beacon|metrics|pixel|prebid|vast|vpaid)\d*$"""
    )

    private val AD_URL_PATTERNS = Regex(
        """(?i)(?:/vast(?:\.xml|[/?&#]|$)|[?&](?:vast|vpaid|ad_tag|adtag|preroll|midroll)=|/popunder(?:\.js|[/?#]|$)|/adserver/|/pagead/|/ads/preroll|/clickunder|/pop\.js)"""
    )

    private val SECOND_LEVEL_TLDS = setOf("co", "com", "net", "org", "edu", "gov", "ac", "in")

    fun siteRoot(rawHost: String): String {
        val host = rawHost.trim().trimEnd('.').lowercase()
        if (host.isEmpty()) return ""
        val parts = host.split('.').filter { it.isNotEmpty() }
        if (parts.size <= 2) return host
        val secondLast = parts[parts.size - 2]
        val last = parts.last()
        return if (last.length == 2 && secondLast in SECOND_LEVEL_TLDS && parts.size >= 3) {
            parts.takeLast(3).joinToString(".")
        } else {
            parts.takeLast(2).joinToString(".")
        }
    }

    fun isSafeMediaCdnHost(rawHost: String): Boolean {
        val host = rawHost.trim().trimEnd('.').lowercase()
        if (host.isEmpty()) return false
        return SAFE_MEDIA_HOSTS.any { safe -> host == safe || host.endsWith(".$safe") }
    }

    fun isBlockedHost(rawHost: String): Boolean {
        val host = rawHost.trim().trimEnd('.').lowercase()
        if (host.isEmpty() || host == "localhost" || host == "127.0.0.1") return false
        if (isSafeMediaCdnHost(host)) return false
        if (BLOCKED_HOST_SUFFIXES.any { suffix -> host == suffix || host.endsWith(".$suffix") }) {
            return true
        }
        val labels = host.split('.')
        if (labels.size >= 3 && labels.dropLast(2).any { label -> AD_SUBDOMAIN_LABEL.matches(label) }) {
            return true
        }
        return false
    }

    fun isBlockedSubresourceUrl(
        rawUrl: String,
        dnsBlockedCheck: (String) -> Boolean = { false }
    ): Boolean {
        val trimmed = rawUrl.trim()
        val low = trimmed.lowercase()
        if (!low.startsWith("http://") && !low.startsWith("https://")) return false
        val host = runCatching { URI(trimmed).host.orEmpty() }.getOrElse { "" }.trim().lowercase()
        if (host.isNotEmpty()) {
            if (isSafeMediaCdnHost(host)) return false
            if (isBlockedHost(host)) return true
            if (dnsBlockedCheck(host)) return true
        }
        return AD_URL_PATTERNS.containsMatchIn(low)
    }

    fun isBlockedMediaCandidateUrl(
        rawUrl: String,
        dnsBlockedCheck: (String) -> Boolean = { false }
    ): Boolean {
        if (isBlockedSubresourceUrl(rawUrl, dnsBlockedCheck)) return true
        val uri = runCatching { URI(rawUrl.trim()) }.getOrNull() ?: return false
        val host = uri.host.orEmpty().lowercase()
        // Inspect path only so query params like ?ad=0 or ?poster=... never drop real videos.
        val path = uri.rawPath.orEmpty().lowercase()
        if (isSafeMediaCdnHost(host)) return HtmlMediaParser.JUNK.containsMatchIn(path)
        return HtmlMediaParser.JUNK.containsMatchIn(path) || HtmlMediaParser.AD.containsMatchIn(path)
    }

    /**
     * Stay-on-Site Navigation Policy:
     * - Blocks non-HTTP schemes (`intent://`, `market://`, `tg://`, etc.)
     * - Blocks known ad/popup hosts and DNS-sinkholed hosts
     * - Allows same-site navigation and initial non-ad mirror/redirect hops while loading (`<= 2` before page load finishes)
     * - Blocks post-load unrequested cross-origin hijacks & popup redirects to keep WebView on the video page
     */
    fun evaluateNavigation(
        initialPageUrl: String,
        candidateNavUrl: String,
        isForMainFrame: Boolean,
        hasUserGesture: Boolean,
        pageFinishedLoading: Boolean,
        initialCrossSiteHops: Int,
        dnsBlockedCheck: (String) -> Boolean = { false }
    ): NavigationDecision {
        val cleanNav = candidateNavUrl.trim()
        val low = cleanNav.lowercase()
        if (low == "about:blank") return NavigationDecision.ALLOW
        if (!low.startsWith("http://") && !low.startsWith("https://")) {
            return NavigationDecision.BLOCK_OFFSITE_REDIRECT
        }

        val navHost = runCatching { URI(cleanNav).host.orEmpty() }.getOrElse { "" }.trim().lowercase()
        if (navHost.isEmpty()) return NavigationDecision.BLOCK_OFFSITE_REDIRECT
        if (isBlockedSubresourceUrl(cleanNav, dnsBlockedCheck)) {
            return NavigationDecision.BLOCK_AD_OR_DNS
        }

        // Subframe video embeds may come from clean CDN/player hosts; only ads/DNS-blocks stop them.
        if (!isForMainFrame) return NavigationDecision.ALLOW

        val baseHost = runCatching { URI(initialPageUrl).host.orEmpty() }.getOrElse { "" }.trim().lowercase()
        if (baseHost.isEmpty()) return NavigationDecision.ALLOW

        val baseRoot = siteRoot(baseHost)
        val navRoot = siteRoot(navHost)
        if (navRoot == baseRoot || navHost == baseHost) {
            return NavigationDecision.ALLOW
        }

        // Allow clean initial mirror/shortlink hops during page load before scripts start hijacking tabs.
        if (!pageFinishedLoading && !hasUserGesture && initialCrossSiteHops < 2) {
            return NavigationDecision.ALLOW
        }

        return NavigationDecision.BLOCK_OFFSITE_REDIRECT
    }
}
