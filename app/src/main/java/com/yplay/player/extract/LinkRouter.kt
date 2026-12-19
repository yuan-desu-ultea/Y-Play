package com.yplay.player.extract

import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

enum class ExtractFailureReason(val label: String) {
    NO_VIDEO_FOUND("No video found"),
    SITE_BLOCKED("Site blocked"),
    RATE_LIMITED("Rate limited"),
    NEEDS_SIGN_IN("Login required"),
    TIMEOUT("Timed out"),
    UNSUPPORTED("Unsupported link"),
    NETWORK("Network error"),
    INVALID_URL("Invalid link")
}

class ExtractGateException(
    val failureReason: ExtractFailureReason,
    val httpStatus: Int = 0,
    override val message: String
) : IOException(message)

sealed class RouteResult {
    data class Success(val result: SniffResult, val attempts: List<ExtractorAttempt>) : RouteResult()
    data class Failed(
        val reason: ExtractFailureReason,
        val attempts: List<ExtractorAttempt>,
        val detail: String = ""
    ) : RouteResult()
}

data class ExtractorAttempt(
    val plugin: String,
    val ok: Boolean,
    val elapsedMs: Long,
    val candidateCount: Int,
    val reason: String = "",
    val gateReason: ExtractFailureReason? = null
)

data class RouteOutcome(
    val result: SniffResult?,
    val attempts: List<ExtractorAttempt>,
    val failureReason: ExtractFailureReason? = null
) {
    fun toRouteResult(): RouteResult = if (result != null && result.candidates.isNotEmpty()) {
        RouteResult.Success(result, attempts)
    } else {
        RouteResult.Failed(failureReason ?: ExtractFailureReason.NO_VIDEO_FOUND, attempts, userMessage())
    }

    fun userMessage(): String = when (failureReason) {
        ExtractFailureReason.NO_VIDEO_FOUND -> "Couldn't find a playable video on this page."
        ExtractFailureReason.SITE_BLOCKED -> "Site blocked extraction or presented an anti-bot challenge."
        ExtractFailureReason.RATE_LIMITED -> "Rate limited by host (HTTP 429). Try again shortly."
        ExtractFailureReason.NEEDS_SIGN_IN -> "Login required by site. Enable optional sign-in in Settings > Login & cookies."
        ExtractFailureReason.TIMEOUT -> "Timed out extracting stream from host."
        ExtractFailureReason.UNSUPPORTED -> "Unsupported stream format or DRM-protected page."
        ExtractFailureReason.NETWORK -> "Network timeout or connection failure. Check connection and retry."
        ExtractFailureReason.INVALID_URL -> "Paste a valid http:// or https:// video link."
        null -> attempts.lastOrNull { it.reason.isNotBlank() }?.reason ?: "Unable to resolve stream."
    }
}

/**
 * Deterministic link routing chain (B2):
 * Social Extractors -> Web Platforms -> MediaSniffer -> yt-dlp -> WebViewNetworkSniffer.
 * Keeps unverified low-score DOM candidates strictly as last resort and propagates coroutine cancellation.
 */
class LinkRouter(
    private val extractors: List<MediaExtractor>,
    private val perExtractorTimeoutMs: Long = 15_000L,
    private val urlUnwrapper: ((String) -> String)? = null
) {
    fun routeBlocking(url: String, allowWebViewFallback: Boolean = true): RouteOutcome = runBlocking {
        route(url, allowWebViewFallback)
    }

    suspend fun route(url: String, allowWebViewFallback: Boolean = true): RouteOutcome = withContext(Dispatchers.IO) {
        val attempts = ArrayList<ExtractorAttempt>()
        val initialUrl = url.trim()
        if (!initialUrl.startsWith("http://", true) && !initialUrl.startsWith("https://", true)) {
            return@withContext RouteOutcome(null, attempts, ExtractFailureReason.INVALID_URL)
        }
        // Unwrap generic shortlinks (e.g. t.co) before selecting a platform-specific extractor.
        val cleanUrl = urlUnwrapper?.let { unwrap ->
            runCatching { unwrap(initialUrl) }.getOrNull()?.takeIf { it.startsWith("http", true) }
        } ?: initialUrl

        var lastThrowable: Throwable? = null
        var unverifiedFallback: SniffResult? = null
        var unverifiedPlugin: String? = null

        for (plugin in extractors) {
            if (!allowWebViewFallback && plugin.name == "WebViewSniffer") continue
            if (!runCatching { plugin.canHandle(cleanUrl) }.getOrDefault(false)) continue
            val t0 = System.currentTimeMillis()
            var timedOut = false
            val pluginTimeoutMs = if (plugin.name == "yt-dlp") maxOf(perExtractorTimeoutMs, 30_000L) else perExtractorTimeoutMs
            val res = try {
                withTimeoutOrNull(pluginTimeoutMs) {
                    plugin.extract(cleanUrl)
                }.also { if (it == null && (System.currentTimeMillis() - t0) >= pluginTimeoutMs - 150L) timedOut = true }
            } catch (t: Throwable) {
                if (t is CancellationException) throw t
                lastThrowable = t
                val ms = System.currentTimeMillis() - t0
                val gate = (t as? ExtractGateException)?.failureReason
                val reason = t.message?.take(160) ?: t.javaClass.simpleName
                runCatching { Log.w("YPlayLinkRouter", "Extractor ${plugin.name} failed on $cleanUrl: $reason") }
                attempts += ExtractorAttempt(
                    plugin = plugin.name,
                    ok = false,
                    elapsedMs = ms,
                    candidateCount = 0,
                    reason = reason,
                    gateReason = gate
                )
                null
            }
            if (res != null && res.candidates.isNotEmpty()) {
                val maxScore = res.candidates.maxOf { it.score }
                val ms = System.currentTimeMillis() - t0
                if (maxScore >= VERIFIED_SCORE_THRESHOLD) {
                    attempts += ExtractorAttempt(plugin.name, ok = true, elapsedMs = ms, candidateCount = res.candidates.size)
                    return@withContext RouteOutcome(res, attempts, failureReason = null)
                } else if (unverifiedFallback == null) {
                    unverifiedFallback = res
                    unverifiedPlugin = plugin.name
                    attempts += ExtractorAttempt(
                        plugin = plugin.name,
                        ok = false,
                        elapsedMs = ms,
                        candidateCount = res.candidates.size,
                        reason = "Unverified candidate kept as fallback"
                    )
                    continue
                }
            }
            val ms = System.currentTimeMillis() - t0
            if (attempts.none { it.plugin == plugin.name }) {
                attempts += ExtractorAttempt(
                    plugin = plugin.name,
                    ok = false,
                    elapsedMs = ms,
                    candidateCount = 0,
                    reason = if (timedOut) "Timed out after ${pluginTimeoutMs}ms" else "No playable candidates",
                    gateReason = if (timedOut) ExtractFailureReason.TIMEOUT else null
                )
            }
        }
        if (unverifiedFallback != null) {
            attempts += ExtractorAttempt(unverifiedPlugin ?: "Fallback", ok = true, elapsedMs = 0L, candidateCount = unverifiedFallback.candidates.size, reason = "Used last-resort fallback candidate")
            return@withContext RouteOutcome(unverifiedFallback, attempts, failureReason = null)
        }
        RouteOutcome(null, attempts, classifyFailure(attempts, lastThrowable))
    }

    companion object {
        private const val VERIFIED_SCORE_THRESHOLD = 65

        internal fun classifyFailure(attempts: List<ExtractorAttempt>, err: Throwable? = null): ExtractFailureReason {
            (err as? ExtractGateException)?.failureReason?.let { return it }
            attempts.lastOrNull { it.gateReason != null }?.gateReason?.let { return it }
            if (err is UnknownHostException || err is IOException && err !is ExtractGateException) {
                return if (err is SocketTimeoutException) ExtractFailureReason.TIMEOUT else ExtractFailureReason.NETWORK
            }
            val combined = attempts.joinToString(" | ") { it.reason }.lowercase()
            return when {
                combined.contains("429") || combined.contains("rate limit") || combined.contains("too many requests") ->
                    ExtractFailureReason.RATE_LIMITED
                combined.contains("401") || combined.contains("login") || combined.contains("sign in") ||
                    combined.contains("private") -> ExtractFailureReason.NEEDS_SIGN_IN
                combined.contains("403") || combined.contains("blocked") || combined.contains("captcha") ||
                    combined.contains("challenge") -> ExtractFailureReason.SITE_BLOCKED
                combined.contains("drm") || combined.contains("unsupported") || combined.contains("widevine") ->
                    ExtractFailureReason.UNSUPPORTED
                combined.contains("timed out") || combined.contains("timeout") -> ExtractFailureReason.TIMEOUT
                combined.contains("network") || combined.contains("unreachable") || combined.contains("resolve host") ->
                    ExtractFailureReason.NETWORK
                else -> ExtractFailureReason.NO_VIDEO_FOUND
            }
        }
    }
}
