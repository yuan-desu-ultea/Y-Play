package com.yplay.player.extract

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
}
