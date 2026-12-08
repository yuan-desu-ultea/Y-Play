package com.yplay.player.server

import org.junit.Assert.assertEquals
import org.junit.Test

class HttpRangeParserTest {

    @Test
    fun `parses valid explicit, open-ended, and suffix byte ranges`() {
        val explicit = HttpRangeParser.parse("bytes=0-999", 5000L)
        assertEquals(RangeParseResult.Valid(0L, 999L, true), explicit)
        assertEquals(1000L, (explicit as RangeParseResult.Valid).length)

        val open = HttpRangeParser.parse("bytes=4500-", 5000L)
        assertEquals(RangeParseResult.Valid(4500L, 4999L, true), open)

        val suffix = HttpRangeParser.parse("bytes=-500", 5000L)
        assertEquals(RangeParseResult.Valid(4500L, 4999L, true), suffix)

        val clampedEnd = HttpRangeParser.parse("bytes=4900-99999", 5000L)
        assertEquals(RangeParseResult.Valid(4900L, 4999L, true), clampedEnd)
    }

    @Test
    fun `rejects unsatisfiable or malformed ranges and preserves absent range`() {
        assertEquals(RangeParseResult.NoRange, HttpRangeParser.parse(null, 5000L))
        assertEquals(RangeParseResult.NoRange, HttpRangeParser.parse("items=0-10", 5000L))
        assertEquals(RangeParseResult.Unsatisfiable, HttpRangeParser.parse("bytes=5000-5100", 5000L))
        assertEquals(RangeParseResult.Unsatisfiable, HttpRangeParser.parse("bytes=300-200", 5000L))
        assertEquals(RangeParseResult.Unsatisfiable, HttpRangeParser.parse("bytes=-0", 5000L))
        assertEquals(RangeParseResult.Unsatisfiable, HttpRangeParser.parse("bytes=0-10", 0L))
    }
}
