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
}
