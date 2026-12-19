package com.yplay.player.extract

import org.junit.Assert.assertEquals
import org.junit.Test

class HtmlMediaParserTest {
    private val base = "https://site.example/watch/1"

    @Test
    fun readsOgVideoAndTitle() {
        val html = """<head><title>Fallback</title>
            <meta property="og:title" content="Clip">
            <meta property="og:video" content="https://cdn.example/v/clip_720p.mp4"></head>"""
        val p = HtmlMediaParser.parse(html, base)
        assertEquals("Clip", p.title)
        assertEquals("https://cdn.example/v/clip_720p.mp4", p.candidates.single().url)
    }

    @Test
    fun readsEscapedJsonHls() {
        val html = """<script>var c={"src":"https:\/\/cdn.example\/hls\/master.m3u8?a=1\u0026b=2"}</script>"""
        val c = HtmlMediaParser.parse(html, base).candidates.single()
        assertEquals(MediaKind.HLS, c.kind)
        assertEquals("https://cdn.example/hls/master.m3u8?a=1&b=2", c.url)
    }

    @Test
    fun resolvesRelativeSourceTag() {
        val html = """<video><source src="/v/a.webm" type="video/webm"></video>"""
        assertEquals("https://site.example/v/a.webm", HtmlMediaParser.parse(html, base).candidates.single().url)
    }

    @Test
    fun dropsSegmentsAndSprites() {
        val html = """<a href="https://cdn.example/seg-12.mp4"></a> https://cdn.example/sprite.mp4 https://cdn.example/main.mp4"""
        val urls = HtmlMediaParser.parse(html, base).candidates.map { it.url }
        assertEquals(listOf("https://cdn.example/main.mp4"), urls)
    }

    @Test
    fun parsesSocialAndWebHydrationJsonAcrossPlatforms() {
        val samples = listOf(
            "https://www.tiktok.com/@demo/video/1" to """{"playAddr":"https:\/\/v16.tiktokcdn.com\/video\/clip_720p.mp4"}""",
            "https://www.instagram.com/reel/abc/" to """{"video_url":"https:\/\/scontent.cdninstagram.com\/v\/reel.mp4"}""",
            "https://x.com/user/status/42" to """{"playbackUrl":"https:\/\/video.twimg.com\/ext_tw_video\/42\/pu\/pl\/master.m3u8"}""",
            "https://www.facebook.com/watch/?v=99" to """{"browser_native_hd_url":"https:\/\/video.fbcdn.net\/hd.mp4"}""",
            "https://www.pinterest.com/pin/123/" to """{"contentUrl":"https:\/\/v1.pinimg.com\/videos\/mc\/hls\/pin.m3u8"}""",
            "https://vimeo.com/76979871" to """{"hlsUrl":"https:\/\/vod-adaptive.akamaized.net\/master.m3u8"}"""
        )
        for ((pageUrl, html) in samples) {
            val parsed = HtmlMediaParser.parse(html, pageUrl)
            assertEquals("Expected media candidate for $pageUrl", 1, parsed.candidates.size)
        }
    }

    @Test
    fun unescapesHexSlashesAndPreloadOrQueryVideoUrls() {
        val html = """
            <link rel="preload" as="video" href="https://cdn.example.com/preload_1080.mp4">
            <script>window.__DATA__ = {"url":"https:\x2F\x2Fcdn.example.com\x2Fvideoplayback?id=42\x26mime=video%2Fmp4\u00253Bcodecs=avc1"}</script>
        """.trimIndent()
        val urls = HtmlMediaParser.parse(html, base).candidates.map { it.url }
        assertEquals(2, urls.size)
    }

    @Test
    fun rejectsNonMediaJsonSrcFileEntriesUnescapesLowercaseHexAndStripsByteRanges() {
        val html = """
            <script>
              window.__ASSETS__ = {
                "file": "https://cdn.example.com/poster/thumb.jpg",
                "src": "https://cdn.example.com/player/bundle.js?v=1",
                "meta": "https://cdn.example.com/config/manifest.json"
              };
              window.__IG__ = {
                "video_url": "https:\u002f\u002fscontent.cdninstagram.com\u002fv\u002fclip.mp4\u003fefg\u003dabc\u0026bytestart\u003d0\u0026byteend\u003d65535"
              };
            </script>
        """.trimIndent()
        val parsed = HtmlMediaParser.parse(html, "https://www.instagram.com/reel/abc/")
        val urls = parsed.candidates.map { it.url }
        assertEquals(listOf("https://scontent.cdninstagram.com/v/clip.mp4?efg=abc"), urls)
    }
}
