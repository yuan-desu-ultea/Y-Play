package com.yplay.player.extract

import android.util.Log
import kotlinx.coroutines.runBlocking

data class ExtractorAttempt(
    val plugin: String,
    val ok: Boolean,
    val elapsedMs: Long,
    val candidateCount: Int,
    val reason: String = ""
)

data class RouteOutcome(
    val result: SniffResult?,
    val attempts: List<ExtractorAttempt>
)

/**
 * Deterministic link routing chain:
 * YouTube -> Social Extractors (X, TikTok, Pinterest, Reddit, Instagram) -> MediaSniffer -> WebViewNetworkSniffer.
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
        for (plugin in extractors) {
            if (!runCatching { plugin.canHandle(cleanUrl) }.getOrDefault(false)) continue
            val t0 = System.currentTimeMillis()
            val res = try {
                plugin.extract(cleanUrl)
            } catch (t: Throwable) {
                val ms = System.currentTimeMillis() - t0
                val reason = t.message ?: t.javaClass.simpleName
                runCatching { Log.w("YPlayLinkRouter", "Extractor ${plugin.name} failed on $cleanUrl: $reason") }
                attempts += ExtractorAttempt(plugin.name, ok = false, elapsedMs = ms, candidateCount = 0, reason = reason)
                null
            }
            if (res != null && res.candidates.isNotEmpty()) {
                val ms = System.currentTimeMillis() - t0
                attempts += ExtractorAttempt(plugin.name, ok = true, elapsedMs = ms, candidateCount = res.candidates.size)
                return RouteOutcome(res, attempts)
            }
            val ms = System.currentTimeMillis() - t0
            if (attempts.none { it.plugin == plugin.name }) {
                attempts += ExtractorAttempt(plugin.name, ok = false, elapsedMs = ms, candidateCount = 0, reason = "No playable candidates")
            }
        }
        return RouteOutcome(null, attempts)
    }
}
