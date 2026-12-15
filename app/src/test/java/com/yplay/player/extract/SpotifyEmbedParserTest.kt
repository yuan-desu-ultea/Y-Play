package com.yplay.player.extract

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SpotifyEmbedParserTest {

    @Test
    fun recognizesSpotifyUrlsAndTargets() {
        assertTrue(SpotifyPlaylistImporter.isSpotifyUrl("https://open.spotify.com/playlist/37i9dQZF1DXcBWIGoYBM5M"))
        assertTrue(SpotifyPlaylistImporter.isSpotifyUrl("https://spotify.link/abc123"))
        assertFalse(SpotifyPlaylistImporter.isSpotifyUrl("https://example.com/playlist/123"))

        val target = SpotifyPlaylistImporter.parseTarget("https://open.spotify.com/intl-en/playlist/37i9dQZF1DXcBWIGoYBM5M?si=xyz")
        assertNotNull(target)
        assertEquals("playlist", target?.first)
        assertEquals("37i9dQZF1DXcBWIGoYBM5M", target?.second)
    }

    @Test
    fun parsesEmbedHtmlFallbackTrackPairsCleanly() {
        val html = """
            <html>
              <head><title>Late Night Drive | Spotify</title></head>
              <body>
                <script>{"title":"Blinding Lights","subtitle":"The Weeknd"},{"title":"Midnight City","subtitle":"M83"}</script>
              </body>
            </html>
        """.trimIndent()

        val (title, tracks) = SpotifyPlaylistImporter.parseEmbedTracksFromHtml(html)
        assertEquals("Late Night Drive", title)
        assertEquals(2, tracks.size)
        assertEquals("Blinding Lights", tracks[0].title)
        assertEquals("The Weeknd", tracks[0].artist)
        assertEquals("Midnight City M83", tracks[1].searchQuery())
    }
}
