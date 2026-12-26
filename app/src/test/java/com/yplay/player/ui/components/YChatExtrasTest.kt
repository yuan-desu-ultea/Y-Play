package com.yplay.player.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class YChatExtrasTest {

    @Test
    fun `parseChatTimestamps extracts clickable mm ss segments cleanly`() {
        val segments = parseChatTimestamps("Check 02:14 and also 12:05 please!")
        assertEquals(5, segments.size)
        assertEquals("Check ", segments[0].text)
        assertNull(segments[0].timestampSec)
        assertEquals("02:14", segments[1].text)
        assertEquals(134L, segments[1].timestampSec)
        assertEquals(" and also ", segments[2].text)
        assertEquals("12:05", segments[3].text)
        assertEquals(725L, segments[3].timestampSec)
        assertEquals(" please!", segments[4].text)
    }

    @Test
    fun `parseChatTimestamps ignores invalid seconds`() {
        val segments = parseChatTimestamps("Bad 02:79 stays plain text")
        assertEquals(1, segments.size)
        assertNull(segments[0].timestampSec)
    }
}
