package com.yplay.player.extract

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LinkRouterTest {

    @Test
    fun fallsThroughBrokenAndEmptyExtractorsToFirstWorkingCandidate() {
        val skipped = object : MediaExtractor {
            override val name = "Skipped"
            override fun canHandle(url: String) = false
            override suspend fun extract(url: String): SniffResult? = error("should not run")
        }
        val failing = object : MediaExtractor {
            override val name = "BrokenSocial"
            override fun canHandle(url: String) = true
            override suspend fun extract(url: String): SniffResult? = throw IllegalStateException("HTTP 429")
        }
        val empty = object : MediaExtractor {
            override val name = "EmptySniffer"
            override fun canHandle(url: String) = true
            override suspend fun extract(url: String): SniffResult? =
                SniffResult(url, "Empty", null, emptyList(), extractorName = name)
        }
        val working = object : MediaExtractor {
            override val name = "WebViewSniffer"
            override fun canHandle(url: String) = true
            override suspend fun extract(url: String): SniffResult? = SniffResult(
                pageUrl = url,
                title = "Recovered",
                thumbnail = null,
                candidates = listOf(
                    MediaCandidate("https://cdn.example/video.m3u8", MediaKind.HLS, "application/vnd.apple.mpegurl", 95, emptyMap())
                ),
                extractorName = name
            )
        }

        val outcome = LinkRouter(listOf(skipped, failing, empty, working)).routeBlocking("https://site.example/v/1")
        assertNotNull(outcome.result)
        assertEquals("Recovered", outcome.result?.title)
        assertEquals(3, outcome.attempts.size)
        assertFalse(outcome.attempts[0].ok)
        assertEquals("HTTP 429", outcome.attempts[0].reason)
        assertFalse(outcome.attempts[1].ok)
        assertEquals("No playable candidates", outcome.attempts[1].reason)
        assertTrue(outcome.attempts[2].ok)
        assertEquals("WebViewSniffer", outcome.attempts[2].plugin)
    }

    @Test
    fun returnsNullWithAttemptHistoryWhenAllFail() {
        val empty = object : MediaExtractor {
            override val name = "MediaSniffer"
            override fun canHandle(url: String) = true
            override suspend fun extract(url: String): SniffResult? = null
        }
        val outcome = LinkRouter(listOf(empty)).routeBlocking("https://site.example/none")
        assertNull(outcome.result)
        assertEquals(1, outcome.attempts.size)
        assertFalse(outcome.attempts[0].ok)
        assertEquals(ExtractFailureReason.NO_VIDEO_FOUND, outcome.failureReason)

        val blockedOutcome = LinkRouter(
            listOf(
                object : MediaExtractor {
                    override val name = "XTwitter"
                    override fun canHandle(url: String) = true
                    override suspend fun extract(url: String): SniffResult? = throw IllegalStateException("HTTP 403 challenge blocked")
                }
            )
        ).routeBlocking("https://x.com/user/status/1")
        assertEquals(ExtractFailureReason.SITE_BLOCKED, blockedOutcome.failureReason)
    }

    @Test
    fun keepsUnverifiedCandidateAsLastResortAndRethrowsCancellation() {
        val unverified = object : MediaExtractor {
            override val name = "WeakSniffer"
            override fun canHandle(url: String) = true
            override suspend fun extract(url: String): SniffResult? = SniffResult(
                pageUrl = url,
                title = "Unverified",
                thumbnail = null,
                candidates = listOf(
                    MediaCandidate("https://cdn.example/guess.mp4", MediaKind.VIDEO, "video/mp4", 45, emptyMap())
                ),
                extractorName = name
            )
        }
        val verified = object : MediaExtractor {
            override val name = "yt-dlp"
            override fun canHandle(url: String) = true
            override suspend fun extract(url: String): SniffResult? = SniffResult(
                pageUrl = url,
                title = "Verified",
                thumbnail = null,
                candidates = listOf(
                    MediaCandidate("https://cdn.example/real.m3u8", MediaKind.HLS, "application/vnd.apple.mpegurl", 92, emptyMap())
                ),
                extractorName = name
            )
        }
        val out = LinkRouter(listOf(unverified, verified)).routeBlocking("https://site.example/v/1")
        assertEquals("Verified", out.result?.title)
        assertEquals("yt-dlp", out.attempts.last().plugin)

        val fallbackOut = LinkRouter(listOf(unverified)).routeBlocking("https://site.example/v/2")
        assertEquals("Unverified", fallbackOut.result?.title)

        val ageErrOutcome = LinkRouter(
            listOf(
                object : MediaExtractor {
                    override val name = "AgeStringTest"
                    override fun canHandle(url: String) = true
                    override suspend fun extract(url: String): SniffResult? = throw IllegalStateException("metadata page not ready")
                }
            )
        ).routeBlocking("https://site.example/age-clip")
        assertEquals(ExtractFailureReason.NO_VIDEO_FOUND, ageErrOutcome.failureReason)

        var cancelled = false
        try {
            runBlocking {
                LinkRouter(
                    listOf(
                        object : MediaExtractor {
                            override val name = "Cancelling"
                            override fun canHandle(url: String) = true
                            override suspend fun extract(url: String): SniffResult? = throw CancellationException("cancelled")
                        }
                    )
                ).route("https://site.example/c")
            }
        } catch (_: CancellationException) {
            cancelled = true
        }
        assertTrue(cancelled)
    }
}
