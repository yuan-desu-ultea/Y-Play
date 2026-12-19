package com.yplay.player.extract

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BackendPopupAdBlockerTest {

    @Test
    fun blocksAdAndPopupHostsWithoutFalsePositivesOnCleanMediaCdns() {
        assertTrue(BackendPopupAdBlocker.isBlockedHost("pagead2.googlesyndication.com"))
        assertTrue(BackendPopupAdBlocker.isBlockedHost("cdn.popads.net"))
        assertTrue(BackendPopupAdBlocker.isBlockedHost("ads1.streamhost.example"))
        assertTrue(BackendPopupAdBlocker.isBlockedHost("popunder.evil.example"))

        assertFalse(BackendPopupAdBlocker.isBlockedHost("rr3---sn-4g5e6nsz.googlevideo.com"))
        assertFalse(BackendPopupAdBlocker.isBlockedHost("download.blender.org"))
        assertFalse(BackendPopupAdBlocker.isBlockedHost("shadow-cdn.example.com"))
        assertFalse(BackendPopupAdBlocker.isBlockedHost("player.vimeo.com"))
    }

    @Test
    fun filtersVastPrerollsAndDnsBlockedSubresources() {
        assertTrue(BackendPopupAdBlocker.isBlockedMediaCandidateUrl("https://cdn.example.com/ads/preroll/clip.mp4"))
        assertTrue(BackendPopupAdBlocker.isBlockedMediaCandidateUrl("https://video.example.com/vast.xml?tag=1"))
        assertFalse(BackendPopupAdBlocker.isBlockedMediaCandidateUrl("https://cdn.example.com/stream/1080p/master.m3u8"))

        val dnsBlocked = setOf("sinkholed-tracker.example")
        assertTrue(
            BackendPopupAdBlocker.isBlockedSubresourceUrl("https://sinkholed-tracker.example/script.js") { h ->
                h in dnsBlocked
            }
        )
        assertFalse(
            BackendPopupAdBlocker.isBlockedSubresourceUrl("https://rr1.googlevideo.com/videoplayback") { h ->
                h in dnsBlocked
            }
        )

        // Path-only filtering ensures query parameters like ?ad=0 or ?poster=... never block real streams
        assertFalse(BackendPopupAdBlocker.isBlockedMediaCandidateUrl("https://media.example.org/watch/movie.mp4?ad=0&poster=https://img.example.org/cover.jpg"))
        assertTrue(BackendPopupAdBlocker.isBlockedMediaCandidateUrl("https://media.example.org/poster/preview.mp4"))
    }

    @Test
    fun stayOnSiteAllowsSameSiteAndInitialMirrorButBlocksPostLoadPopups() {
        val baseUrl = "https://watch.videosite.com/v/123"

        // Same site or subdomain allowed
        assertEquals(
            NavigationDecision.ALLOW,
            BackendPopupAdBlocker.evaluateNavigation(
                initialPageUrl = baseUrl,
                candidateNavUrl = "https://m.videosite.com/embed/123",
                isForMainFrame = true,
                hasUserGesture = false,
                pageFinishedLoading = true,
                initialCrossSiteHops = 0
            )
        )

        // Initial clean mirror hop allowed while loading
        assertEquals(
            NavigationDecision.ALLOW,
            BackendPopupAdBlocker.evaluateNavigation(
                initialPageUrl = baseUrl,
                candidateNavUrl = "https://mirror.newvideosite.net/watch/123",
                isForMainFrame = true,
                hasUserGesture = false,
                pageFinishedLoading = false,
                initialCrossSiteHops = 0
            )
        )

        // Post-load off-site redirect blocked so sniffer stays on target site
        assertEquals(
            NavigationDecision.BLOCK_OFFSITE_REDIRECT,
            BackendPopupAdBlocker.evaluateNavigation(
                initialPageUrl = baseUrl,
                candidateNavUrl = "https://casino-redirect.example/promo",
                isForMainFrame = true,
                hasUserGesture = true,
                pageFinishedLoading = true,
                initialCrossSiteHops = 0
            )
        )

        // Ad or DNS-blocked URL always blocked
        assertEquals(
            NavigationDecision.BLOCK_AD_OR_DNS,
            BackendPopupAdBlocker.evaluateNavigation(
                initialPageUrl = baseUrl,
                candidateNavUrl = "https://scripts.popcash.net/go.php",
                isForMainFrame = true,
                hasUserGesture = false,
                pageFinishedLoading = false,
                initialCrossSiteHops = 0
            )
        )

        // Intent / market hijacks blocked immediately
        assertEquals(
            NavigationDecision.BLOCK_OFFSITE_REDIRECT,
            BackendPopupAdBlocker.evaluateNavigation(
                initialPageUrl = baseUrl,
                candidateNavUrl = "intent://open-ad-app#Intent;end",
                isForMainFrame = true,
                hasUserGesture = true,
                pageFinishedLoading = false,
                initialCrossSiteHops = 0
            )
        )

        // Non-ad third-party player iframe subframe allowed
        assertEquals(
            NavigationDecision.ALLOW,
            BackendPopupAdBlocker.evaluateNavigation(
                initialPageUrl = baseUrl,
                candidateNavUrl = "https://embed.cleanplayer.net/e/abc",
                isForMainFrame = false,
                hasUserGesture = false,
                pageFinishedLoading = true,
                initialCrossSiteHops = 0
            )
        )
    }
}
