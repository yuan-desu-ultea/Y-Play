package com.yplay.player.playback

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class JsonNullSafetyTest {

    @Test
    fun normalizeJsonStringRejectsJsonNullAndLiteralNull() {
        assertEquals("", normalizeJsonString("null", isNull = false))
        assertEquals("", normalizeJsonString("anything", isNull = true))
        assertEquals("m4a", normalizeJsonString("  ", isNull = false, fallback = "m4a"))
        assertEquals("Demo Clip", normalizeJsonString("  Demo Clip  ", isNull = false))
    }

    @Test
    fun sanitizePairedAudioUrlRejectsNullStringAndMatchesMainUrl() {
        val main = "https://cdn.example/video.mp4"
        assertNull(sanitizePairedAudioUrl(null, main))
        assertNull(sanitizePairedAudioUrl("null", main))
        assertNull(sanitizePairedAudioUrl("NULL", main))
        assertNull(sanitizePairedAudioUrl("   ", main))
        assertNull(sanitizePairedAudioUrl(main, main))
        assertNull(sanitizePairedAudioUrl("relative.m4a", main))
        assertEquals("https://cdn.example/audio.m4a", sanitizePairedAudioUrl("  https://cdn.example/audio.m4a ", main))
    }
}
