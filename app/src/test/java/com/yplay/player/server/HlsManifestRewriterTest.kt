package com.yplay.player.server

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HlsManifestRewriterTest {

    @Test
    fun `detects HLS manifests from header, URL, or body prefix`() {
        assertTrue(HlsManifestRewriter.looksLikeManifest("application/vnd.apple.mpegurl", "https://cdn/x", ""))
        assertTrue(HlsManifestRewriter.looksLikeManifest(null, "https://cdn/master.m3u8?token=1", ""))
        assertTrue(HlsManifestRewriter.looksLikeManifest("text/plain", "https://cdn/blob", "#EXTM3U\n#EXT-X-VERSION:3"))
        assertFalse(HlsManifestRewriter.looksLikeManifest("video/mp4", "https://cdn/video.mp4", "\u0000\u0000\u0000ftyp"))
    }

    @Test
    fun `rewrites relative segments, variant playlists, and key URI attributes`() {
        val manifest = """
            #EXTM3U
            #EXT-X-VERSION:6
            #EXT-X-KEY:METHOD=AES-128,URI="keys/enc.key"
            #EXT-X-MAP:URI="../init/seg0.mp4"
            #EXTINF:4.000,
            seg_0001.ts?hd=1
            #EXTINF:4.000,
            https://other.cdn.net/seg_0002.ts
        """.trimIndent()

        val seenUrls = mutableListOf<String>()
        var counter = 0
        val rewritten = HlsManifestRewriter.rewrite(
            manifestText = manifest,
            baseUrl = "https://video.cdn.net/live/1080p/index.m3u8"
        ) { resolved ->
            seenUrls.add(resolved)
            counter += 1
            "http://127.0.0.1:4173/api/stream?token=t$counter"
        }

        assertEquals(
            listOf(
                "https://video.cdn.net/live/1080p/keys/enc.key",
                "https://video.cdn.net/live/init/seg0.mp4",
                "https://video.cdn.net/live/1080p/seg_0001.ts?hd=1",
                "https://other.cdn.net/seg_0002.ts"
            ),
            seenUrls
        )
        assertTrue(rewritten.contains("""URI="http://127.0.0.1:4173/api/stream?token=t1""""))
        assertTrue(rewritten.contains("""URI="http://127.0.0.1:4173/api/stream?token=t2""""))
        assertTrue(rewritten.contains("http://127.0.0.1:4173/api/stream?token=t3"))
        assertTrue(rewritten.contains("http://127.0.0.1:4173/api/stream?token=t4"))
    }
}
