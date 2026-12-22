package com.yplay.player.playback

import com.yplay.player.extractor.SharedHttpClient
import com.yplay.player.extractor.StreamPicker
import kotlin.math.roundToLong

enum class TextTrackKind {
    CC_SUBTITLE,
    LRC_LYRICS
}

data class SubtitleCue(
    val startMs: Long,
    val endMs: Long,
    val text: String,
    val kind: TextTrackKind = TextTrackKind.CC_SUBTITLE
)

/**
 * Pure Kotlin subtitle & synced-lyric parser with player-position cue index.
 * Supports SRT, WebVTT (including YouTube inline karaoke tags), YouTube JSON3,
 * TimedText XML / TTML (`start`/`dur` seconds vs `t`/`d` milliseconds), and LRC lyrics.
 */
object SubtitleParser {

    private val VTT_KARAOKE_TAG_RE = Regex("""<\d{1,2}:\d{2}(?::\d{2})?[.,]\d{1,3}>|<[^>]+>""")
    private val TIME_RANGE_RE = Regex(
        """((?:\d{1,2}:)?\d{1,2}:\d{2}(?:[.,]\d{1,3})?)\s*-->\s*((?:\d{1,2}:)?\d{1,2}:\d{2}(?:[.,]\d{1,3})?)"""
    )
    private val XML_TEXT_RE = Regex("""<(text|p)\b([^>]*)>(.*?)</\1>""", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
    private val JSON3_EVENT_RE = Regex(""""events"\s*:\s*\[""")
    private val LRC_LINE_TAG_RE = Regex("""\[(\d{1,3}):(\d{2})(?:[.,](\d{1,3}))?]""")

    fun detectTrackKind(rawInput: String, nameOrUrl: String = ""): TextTrackKind {
        val low = nameOrUrl.lowercase()
        if (low.endsWith(".lrc") || low.contains(".lrc?")) return TextTrackKind.LRC_LYRICS
        if (low.endsWith(".srt") || low.endsWith(".vtt") || low.endsWith(".ttml") || low.contains("timedtext")) {
            return TextTrackKind.CC_SUBTITLE
        }
        val text = rawInput.trimStart('\uFEFF').trim()
        val hasLrcTags = LRC_LINE_TAG_RE.findAll(text).take(2).count() >= 2
        val hasSrtArrows = text.contains("-->")
        return if (hasLrcTags && !hasSrtArrows && !JSON3_EVENT_RE.containsMatchIn(text)) {
            TextTrackKind.LRC_LYRICS
        } else {
            TextTrackKind.CC_SUBTITLE
        }
    }

    fun parse(rawInput: String, preferredKind: TextTrackKind? = null): List<SubtitleCue> {
        val text = rawInput.trimStart('\uFEFF').trim()
        if (text.isEmpty()) return emptyList()
        if (preferredKind == TextTrackKind.LRC_LYRICS || (preferredKind == null && detectTrackKind(text) == TextTrackKind.LRC_LYRICS)) {
            val lrc = parseLrc(text)
            if (lrc.isNotEmpty()) return lrc
        }
        return when {
            text.startsWith("{") && JSON3_EVENT_RE.containsMatchIn(text) -> parseYouTubeJson3(text)
            text.contains("<text", ignoreCase = true) || text.contains("<p", ignoreCase = true) -> {
                val xmlCues = parseTimedTextXml(text)
                if (xmlCues.isNotEmpty()) xmlCues else parseSrtOrVtt(text)
            }
            else -> parseSrtOrVtt(text)
        }
    }

    /**
     * Parses synced `.lrc` lyric files (`[mm:ss.xx] Line text`, supporting multiple timestamps per line).
     */
    fun parseLrc(rawInput: String): List<SubtitleCue> {
        val normalized = rawInput.trimStart('\uFEFF').replace("\r\n", "\n").replace('\r', '\n')
        val entries = mutableListOf<Pair<Long, String>>()
        for (line in normalized.lineSequence()) {
            val trimmed = line.trim()
            if (trimmed.isEmpty()) continue
            val tags = LRC_LINE_TAG_RE.findAll(trimmed).toList()
            if (tags.isEmpty()) continue
            val lyricText = trimmed.replace(LRC_LINE_TAG_RE, "").trim()
            if (lyricText.isEmpty()) continue
            for (m in tags) {
                val mins = m.groupValues[1].toLongOrNull() ?: continue
                val secs = m.groupValues[2].toLongOrNull() ?: continue
                val fracRaw = m.groupValues[3]
                val ms = when (fracRaw.length) {
                    0 -> 0L
                    1 -> (fracRaw.toLongOrNull() ?: 0L) * 100L
                    2 -> (fracRaw.toLongOrNull() ?: 0L) * 10L
                    else -> fracRaw.take(3).toLongOrNull() ?: 0L
                }
                entries += (mins * 60_000L + secs * 1000L + ms) to lyricText
            }
        }
        if (entries.isEmpty()) return emptyList()
        entries.sortBy { it.first }
        val cues = ArrayList<SubtitleCue>(entries.size)
        for (i in entries.indices) {
            val (startMs, txt) = entries[i]
            val nextStart = entries.getOrNull(i + 1)?.first
            val endMs = if (nextStart != null && nextStart > startMs) {
                minOf(nextStart, startMs + 12_000L)
            } else {
                startMs + 5_000L
            }
            cues += SubtitleCue(startMs = startMs, endMs = endMs, text = txt, kind = TextTrackKind.LRC_LYRICS)
        }
        return cues
    }

    fun parseSrtOrVtt(rawInput: String): List<SubtitleCue> {
        val normalized = rawInput
            .trimStart('\uFEFF')
            .replace("\r\n", "\n")
            .replace('\r', '\n')

        val blocks = normalized.split(Regex("""\n{2,}"""))
        val cues = ArrayList<SubtitleCue>(blocks.size)

        for (blk in blocks) {
            val lines = blk.split('\n').map { it.trim() }.filter { it.isNotEmpty() }
            if (lines.isEmpty()) continue
            val firstUpper = lines[0].uppercase()
            if (firstUpper.startsWith("WEBVTT") || firstUpper.startsWith("NOTE") || firstUpper.startsWith("STYLE") || firstUpper.startsWith("REGION")) {
                // Skip header metadata blocks cleanly; note that in some VTT files a cue follows Kind/Language without blank line—only skip if no --> present.
                if (lines.none { it.contains("-->") }) continue
            }
            val timeIdx = lines.indexOfFirst { it.contains("-->") }
            if (timeIdx < 0) continue

            val match = TIME_RANGE_RE.find(lines[timeIdx]) ?: continue
            val startMs = parseTimestampMs(match.groupValues[1]) ?: continue
            val endMs = parseTimestampMs(match.groupValues[2]) ?: continue
            if (endMs <= startMs) continue

            val body = cleanCueText(lines.drop(timeIdx + 1).joinToString("\n"))
            if (body.isNotEmpty()) {
                cues += SubtitleCue(startMs = startMs, endMs = endMs, text = body)
            }
        }
        return normalizeCues(cues)
    }

    /**
     * Parses YouTube JSON3 timed text (`tStartMs` + `dDurationMs`, handling missing durations
     * from auto-generated streams without org.json dependency so pure JVM unit tests cover it directly).
     */
    fun parseYouTubeJson3(rawJson: String): List<SubtitleCue> {
        val objStartRe = Regex(""""tStartMs"\s*:\s*(\d+)""")
        val durRe = Regex(""""dDurationMs"\s*:\s*(\d+)""")
        val utf8Re = Regex(""""utf8"\s*:\s*"((?:[^"\\]|\\.)*)"""")
        val matches = objStartRe.findAll(rawJson).toList()
        if (matches.isEmpty()) return emptyList()

        val rawCues = ArrayList<SubtitleCue>(matches.size)
        for (i in matches.indices) {
            val startIdx = matches[i].range.first
            val endIdx = if (i + 1 < matches.size) matches[i + 1].range.first else rawJson.length
            val slice = rawJson.substring(startIdx, endIdx)
            val startMs = matches[i].groupValues[1].toLongOrNull() ?: continue
            val durMs = durRe.find(slice)?.groupValues?.get(1)?.toLongOrNull() ?: 3000L
            val combinedText = utf8Re.findAll(slice)
                .map { unescapeJsonString(it.groupValues[1]) }
                .joinToString("")
            val cleaned = cleanCueText(combinedText)
            if (cleaned.isNotEmpty()) {
                val safeEnd = (startMs + durMs.coerceAtLeast(300L))
                rawCues += SubtitleCue(startMs = startMs, endMs = safeEnd, text = cleaned)
            }
        }
        return normalizeCues(rawCues)
    }

    /**
     * Parses YouTube XML `<text start="1.5" dur="2.0">` (seconds) and srv3/TTML `<p t="1500" d="2000">` (ms).
     */
    fun parseTimedTextXml(xml: String): List<SubtitleCue> {
        val cues = ArrayList<SubtitleCue>()
        for (m in XML_TEXT_RE.findAll(xml)) {
            val tag = m.groupValues[1].lowercase()
            val attrs = m.groupValues[2]
            val inner = cleanCueText(decodeXmlEntities(m.groupValues[3]))
            if (inner.isEmpty()) continue

            val startMs: Long?
            val durMs: Long
            if (tag == "p") {
                val tAttr = readXmlAttr(attrs, "t") ?: readXmlAttr(attrs, "begin")
                val dAttr = readXmlAttr(attrs, "d") ?: readXmlAttr(attrs, "dur")
                val eAttr = readXmlAttr(attrs, "end")
                startMs = parseFlexibleAttrTimeMs(tAttr, defaultIsMs = tAttr?.all { it.isDigit() } == true)
                val endParsed = parseFlexibleAttrTimeMs(eAttr, defaultIsMs = eAttr?.all { it.isDigit() } == true)
                durMs = parseFlexibleAttrTimeMs(dAttr, defaultIsMs = dAttr?.all { it.isDigit() } == true)
                    ?: if (startMs != null && endParsed != null) (endParsed - startMs) else 3000L
            } else {
                // Standard timedtext <text start="floatSeconds" dur="floatSeconds">
                val sAttr = readXmlAttr(attrs, "start")
                val dAttr = readXmlAttr(attrs, "dur")
                startMs = parseFlexibleAttrTimeMs(sAttr, defaultIsMs = false)
                durMs = parseFlexibleAttrTimeMs(dAttr, defaultIsMs = false) ?: 3000L
            }
            if (startMs != null && durMs > 0L) {
                cues += SubtitleCue(startMs = startMs, endMs = startMs + durMs, text = inner)
            }
        }
        return normalizeCues(cues)
    }

    fun parseTimestampMs(raw: String): Long? {
        val clean = raw.trim().replace(',', '.').removeSuffix("s")
        val parts = clean.split(':')
        val secVal = when (parts.size) {
            3 -> {
                val h = parts[0].toLongOrNull() ?: return null
                val m = parts[1].toLongOrNull() ?: return null
                val s = parts[2].toDoubleOrNull() ?: return null
                (h * 3600.0 + m * 60.0 + s)
            }
            2 -> {
                val m = parts[0].toLongOrNull() ?: return null
                val s = parts[1].toDoubleOrNull() ?: return null
                (m * 60.0 + s)
            }
            1 -> parts[0].toDoubleOrNull() ?: return null
            else -> return null
        }
        return (secVal * 1000.0).roundToLong().coerceAtLeast(0L)
    }

    private fun parseFlexibleAttrTimeMs(raw: String?, defaultIsMs: Boolean): Long? {
        if (raw.isNullOrBlank()) return null
        val t = raw.trim()
        if (t.contains(':')) return parseTimestampMs(t)
        if (t.endsWith("ms", ignoreCase = true)) {
            return t.dropLast(2).toDoubleOrNull()?.roundToLong()?.coerceAtLeast(0L)
        }
        if (t.endsWith("s", ignoreCase = true)) {
            return t.dropLast(1).toDoubleOrNull()?.let { (it * 1000.0).roundToLong() }?.coerceAtLeast(0L)
        }
        val num = t.toDoubleOrNull() ?: return null
        return if (defaultIsMs) num.roundToLong().coerceAtLeast(0L) else (num * 1000.0).roundToLong().coerceAtLeast(0L)
    }

    private fun readXmlAttr(attrs: String, name: String): String? {
        val m = Regex("""\b$name\s*=\s*["']([^"']*)["']""", RegexOption.IGNORE_CASE).find(attrs)
        return m?.groupValues?.get(1)
    }

    private fun cleanCueText(raw: String): String {
        return raw
            .replace(VTT_KARAOKE_TAG_RE, "")
            .replace(Regex("""[ \t]+"""), " ")
            .lines()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .joinToString("\n")
            .trim()
    }

    private fun decodeXmlEntities(text: String): String {
        return text
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace("&apos;", "'")
            .replace("&#10;", "\n")
    }

    private fun unescapeJsonString(s: String): String {
        val sb = StringBuilder(s.length)
        var i = 0
        while (i < s.length) {
            val ch = s[i]
            if (ch == '\\' && i + 1 < s.length) {
                when (val next = s[i + 1]) {
                    'n' -> { sb.append('\n'); i += 2 }
                    'r' -> { sb.append('\r'); i += 2 }
                    't' -> { sb.append('\t'); i += 2 }
                    '"' -> { sb.append('"'); i += 2 }
                    '\\' -> { sb.append('\\'); i += 2 }
                    '/' -> { sb.append('/'); i += 2 }
                    'u' -> {
                        if (i + 5 < s.length) {
                            val code = s.substring(i + 2, i + 6).toIntOrNull(16)
                            if (code != null) {
                                sb.append(code.toChar())
                                i += 6
                                continue
                            }
                        }
                        sb.append(next); i += 2
                    }
                    else -> { sb.append(next); i += 2 }
                }
            } else {
                sb.append(ch)
                i++
            }
        }
        return sb.toString()
    }

    private fun normalizeCues(raw: List<SubtitleCue>): List<SubtitleCue> {
        if (raw.isEmpty()) return emptyList()
        return raw.sortedWith(compareBy<SubtitleCue>({ it.startMs }, { it.endMs }))
    }
}

/**
 * O(log n) player-position cue lookup. Never drifts with wall-clock timers and stays exact
 * across backward/forward seeks, A-B loop jumps, and 0.5x..3x speed multipliers.
 */
object CueIndex {

    fun findActiveCue(
        cues: List<SubtitleCue>,
        positionMs: Long,
        offsetMs: Long = 0L
    ): SubtitleCue? {
        if (cues.isEmpty()) return null
        val adjusted = (positionMs - offsetMs).coerceAtLeast(0L)

        // Find last cue with startMs <= adjusted
        var lo = 0
        var hi = cues.lastIndex
        var upperIdx = -1
        while (lo <= hi) {
            val mid = (lo + hi) ushr 1
            if (cues[mid].startMs <= adjusted) {
                upperIdx = mid
                lo = mid + 1
            } else {
                hi = mid - 1
            }
        }
        if (upperIdx < 0) return null

        // Scan backward within overlapping active cues, returning the latest-starting active cue.
        // Bounded scan stops once cues start >60s earlier and have already ended.
        var idx = upperIdx
        var earliestAllowedStart = Long.MIN_VALUE
        while (idx >= 0) {
            val c = cues[idx]
            if (adjusted in c.startMs until c.endMs) {
                return c
            }
            if (earliestAllowedStart == Long.MIN_VALUE) {
                earliestAllowedStart = (adjusted - 60_000L).coerceAtLeast(0L)
            }
            if (c.startMs < earliestAllowedStart) break
            idx--
        }
        return null
    }
}

object SubtitleFetcher {

    fun fetchAndParse(url: String, headers: Map<String, String> = emptyMap()): List<SubtitleCue> {
        if (!StreamPicker.isHttpUrl(url)) return emptyList()
        val low = url.lowercase()
        val candidates = buildList {
            if (low.contains("youtube.com/api/timedtext") && !low.contains("fmt=")) {
                val sep = if (url.contains('?')) '&' else '?'
                add("${url}${sep}fmt=json3")
                add("${url}${sep}fmt=srv3")
            }
            add(url)
        }
        val preferredKind = SubtitleParser.detectTrackKind("", url)
        for (target in candidates) {
            val fetched = SharedHttpClient.instance.fetchTextFollowingRedirects(
                url = target,
                headers = headers,
                maxBytes = 2 * 1024 * 1024
            ) ?: continue
            val parsed = SubtitleParser.parse(fetched.second, preferredKind = preferredKind)
            if (parsed.isNotEmpty()) return parsed
        }
        return emptyList()
    }
}
