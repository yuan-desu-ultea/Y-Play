package com.yplay.player.extract

import android.util.Log
import kotlinx.coroutines.runBlocking
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

enum class ExtractFailureReason(val label: String) {
    NO_VIDEO_FOUND("No video found"),
    SITE_BLOCKED("Site blocked"),
    NEEDS_SIGN_IN("Needs sign-in"),
    NETWORK("Network error"),
    INVALID_URL("Invalid link")
}

data class ExtractorAttempt(
    val plugin: String,
    val ok: Boolean,
    val elapsedMs: Long,
    val candidateCount: Int,
    val reason: String = ""
)

data class RouteOutcome(
    val result: SniffResult?,
    val attempts: List<ExtractorAttempt>,
    val failureReason: ExtractFailureReason? = null
) {
    fun userMessage(): String = when (failureReason) {
        ExtractFailureReason.NO_VIDEO_FOUND -> "Couldn't find a playable video on this page."
        ExtractFailureReason.SITE_BLOCKED -> "Site blocked extraction (rate limit or region restriction)."
        ExtractFailureReason.NEEDS_SIGN_IN -> "Video requires sign-in or session cookies (Settings > Login & cookies)."
        ExtractFailureReason.NETWORK -> "Network timeout or connection failure. Check connection and retry."
        ExtractFailureReason.INVALID_URL -> "Paste a valid http:// or https:// video link."
        null -> attempts.lastOrNull { it.reason.isNotBlank() }?.reason ?: "Unable to resolve stream."
    }
}

/**
 * Deterministic link routing chain:
 * YouTube -> Social Extractors (X, TikTok, Pinterest, Reddit, Instagram) -> MediaSniffer -> yt-dlp -> WebViewNetworkSniffer.
 */
class LinkRouter(
    private val extractors: List<MediaExtractor>
) {
    fun routeBlocking(url: String): RouteOutcome = runBlocking {
        route(url)
    }

    suspend fun route(url: String): RouteOutcome {
        val attempts = ArrayList<ExtractorAttempt>()
        val cleanUrl = url.trim()
        if (!cleanUrl.startsWith("http://", true) && !cleanUrl.startsWith("https://", true)) {
            return RouteOutcome(null, attempts, ExtractFailureReason.INVALID_URL)
        }
        var lastThrowable: Throwable? = null
        for (plugin in extractors) {
            if (!runCatching { plugin.canHandle(cleanUrl) }.getOrDefault(false)) continue
            val t0 = System.currentTimeMillis()
            val res = try {
                plugin.extract(cleanUrl)
            } catch (t: Throwable) {
                lastThrowable = t
                val ms = System.currentTimeMillis() - t0
                val reason = t.message ?: t.javaClass.simpleName
                runCatching { Log.w("YPlayLinkRouter", "Extractor ${plugin.name} failed on $cleanUrl: $reason") }
                attempts += ExtractorAttempt(plugin.name, ok = false, elapsedMs = ms, candidateCount = 0, reason = reason)
                null
            }
            if (res != null && res.candidates.isNotEmpty()) {
                val ms = System.currentTimeMillis() - t0
                attempts += ExtractorAttempt(plugin.name, ok = true, elapsedMs = ms, candidateCount = res.candidates.size)
                return RouteOutcome(res, attempts, failureReason = null)
            }
            val ms = System.currentTimeMillis() - t0
            if (attempts.none { it.plugin == plugin.name }) {
                attempts += ExtractorAttempt(plugin.name, ok = false, elapsedMs = ms, candidateCount = 0, reason = "No playable candidates")
            }
        }
        return RouteOutcome(null, attempts, classifyFailure(attempts, lastThrowable))
    }

    companion object {
        internal fun classifyFailure(attempts: List<ExtractorAttempt>, err: Throwable? = null): ExtractFailureReason {
            if (err is UnknownHostException || err is SocketTimeoutException || err is IOException) {
                return ExtractFailureReason.NETWORK
            }
            val combined = attempts.joinToString(" | ") { it.reason }.lowercase()
            return when {
                combined.contains("login") || combined.contains("sign in") ||
                    combined.contains("401") || combined.contains("private") ||
                    combined.contains("age") || combined.contains("cookie") -> ExtractFailureReason.NEEDS_SIGN_IN
                combined.contains("403") || combined.contains("429") ||
                    combined.contains("blocked") || combined.contains("captcha") ||
                    combined.contains("challenge") -> ExtractFailureReason.SITE_BLOCKED
                combined.contains("timeout") || combined.contains("network") ||
                    combined.contains("unreachable") || combined.contains("resolve host") -> ExtractFailureReason.NETWORK
                else -> ExtractFailureReason.NO_VIDEO_FOUND
            }
        }
    }
}
