package com.yplay.player.server

sealed interface RangeParseResult {
    data object NoRange : RangeParseResult
    data class Valid(val start: Long, val end: Long, val isPartial: Boolean) : RangeParseResult {
        val length: Long get() = (end - start) + 1L
    }
    data object Unsatisfiable : RangeParseResult
}

object HttpRangeParser {

    fun parse(rangeHeader: String?, totalLength: Long): RangeParseResult {
        if (rangeHeader.isNullOrBlank()) {
            return RangeParseResult.NoRange
        }
        val trimmed = rangeHeader.trim()
        if (!trimmed.startsWith("bytes=", ignoreCase = true)) {
            return RangeParseResult.NoRange
        }
        if (totalLength <= 0L) {
            return RangeParseResult.Unsatisfiable
        }

        val spec = trimmed.substring(6).substringBefore(',').trim()
        val dashIdx = spec.indexOf('-')
        if (dashIdx < 0) {
            return RangeParseResult.Unsatisfiable
        }

        val startPart = spec.substring(0, dashIdx).trim()
        val endPart = spec.substring(dashIdx + 1).trim()

        return try {
            if (startPart.isEmpty()) {
                val suffixLength = endPart.toLong()
                if (suffixLength <= 0L) {
                    return RangeParseResult.Unsatisfiable
                }
                val start = (totalLength - suffixLength).coerceAtLeast(0L)
                val end = totalLength - 1L
                RangeParseResult.Valid(start = start, end = end, isPartial = true)
            } else {
                val start = startPart.toLong()
                if (start < 0L || start >= totalLength) {
                    return RangeParseResult.Unsatisfiable
                }
                val parsedEnd = if (endPart.isEmpty()) totalLength - 1L else endPart.toLong()
                val end = parsedEnd.coerceAtMost(totalLength - 1L)
                if (end < start) {
                    return RangeParseResult.Unsatisfiable
                }
                RangeParseResult.Valid(start = start, end = end, isPartial = true)
            }
        } catch (_: NumberFormatException) {
            RangeParseResult.Unsatisfiable
        }
    }
}
