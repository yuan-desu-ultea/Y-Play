package com.yplay.player.xitrue

import java.util.Base64
import java.util.Locale

enum class XiTrueExpiryMode(val wireValue: String, val label: String, val durationMs: Long) {
    ONE_TIME("one_time", "One-time view", 24L * 60L * 60L * 1000L),
    HOURS_1("1h", "1 hr", 1L * 60L * 60L * 1000L),
    HOURS_24("24h", "24 hr", 24L * 60L * 60L * 1000L);

    companion object {
        fun fromWire(v: String): XiTrueExpiryMode =
            entries.firstOrNull { it.wireValue.equals(v.trim(), ignoreCase = true) } ?: HOURS_24
    }
}

data class XiTrueCardPayload(
    val version: Int = CURRENT_PAYLOAD_VERSION,
    val cardId: String,
    val ownerName: String,
    val rankName: String,
    val rankScore: Int,
    val totalMinutes: Long,
    val audioSharePct: Int,
    val streakDays: Int,
    val activeDays: Int,
    val tapsCount: Int,
    val topSources: List<Pair<String, Float>>,
    val personaTitle: String,
    val skinId: String,
    val issuedAtEpochMs: Long,
    val expiresAtEpochMs: Long,
    val expiryMode: XiTrueExpiryMode
) {
    fun toJsonString(): String = buildString {
        append('{')
        append("\"version\":").append(version).append(',')
        append("\"cardId\":").append(quoteJson(cardId)).append(',')
        append("\"ownerName\":").append(quoteJson(ownerName)).append(',')
        append("\"rankName\":").append(quoteJson(rankName)).append(',')
        append("\"rankScore\":").append(rankScore).append(',')
        append("\"totalMinutes\":").append(totalMinutes).append(',')
        append("\"audioSharePct\":").append(audioSharePct).append(',')
        append("\"streakDays\":").append(streakDays).append(',')
        append("\"activeDays\":").append(activeDays).append(',')
        append("\"tapsCount\":").append(tapsCount).append(',')
        append("\"personaTitle\":").append(quoteJson(personaTitle)).append(',')
        append("\"skinId\":").append(quoteJson(skinId)).append(',')
        append("\"issuedAtEpochMs\":").append(issuedAtEpochMs).append(',')
        append("\"expiresAtEpochMs\":").append(expiresAtEpochMs).append(',')
        append("\"expiryMode\":").append(quoteJson(expiryMode.wireValue)).append(',')
        append("\"topSources\":[")
        topSources.forEachIndexed { idx, (k, frac) ->
            if (idx > 0) append(',')
            append("{\"s\":").append(quoteJson(k))
                .append(",\"f\":").append(String.format(Locale.US, "%.4f", frac.coerceIn(0f, 1f)))
                .append('}')
        }
        append("]}")
    }

    companion object {
        const val CURRENT_PAYLOAD_VERSION = 1

        fun fromJsonMap(map: Map<String, Any?>): XiTrueCardPayload? {
            val cardId = (map["cardId"] as? String)?.trim().orEmpty()
            if (cardId.isBlank()) return null
            val version = (map["version"] as? Number)?.toInt() ?: 1
            val sources = ArrayList<Pair<String, Float>>()
            val rawSources = map["topSources"] as? List<*>
            if (rawSources != null) {
                for (entry in rawSources.take(6)) {
                    val obj = entry as? Map<*, *> ?: continue
                    val name = (obj["s"] as? String)?.trim().orEmpty()
                    val f = (obj["f"] as? Number)?.toFloat()?.coerceIn(0f, 1f) ?: 0f
                    if (name.isNotBlank()) sources += name to f
                }
            }
            return XiTrueCardPayload(
                version = version,
                cardId = cardId,
                ownerName = (map["ownerName"] as? String)?.ifBlank { null } ?: "Y Play User",
                rankName = (map["rankName"] as? String)?.ifBlank { null } ?: "Rookie",
                rankScore = ((map["rankScore"] as? Number)?.toInt() ?: 0).coerceAtLeast(0),
                totalMinutes = ((map["totalMinutes"] as? Number)?.toLong() ?: 0L).coerceAtLeast(0L),
                audioSharePct = ((map["audioSharePct"] as? Number)?.toInt() ?: 0).coerceIn(0, 100),
                streakDays = ((map["streakDays"] as? Number)?.toInt() ?: 0).coerceAtLeast(0),
                activeDays = ((map["activeDays"] as? Number)?.toInt() ?: 0).coerceAtLeast(0),
                tapsCount = ((map["tapsCount"] as? Number)?.toInt() ?: 0).coerceAtLeast(0),
                topSources = sources,
                personaTitle = (map["personaTitle"] as? String)?.ifBlank { null } ?: "Daily Explorer",
                skinId = (map["skinId"] as? String)?.ifBlank { null } ?: "carmine_foil",
                issuedAtEpochMs = (map["issuedAtEpochMs"] as? Number)?.toLong() ?: 0L,
                expiresAtEpochMs = (map["expiresAtEpochMs"] as? Number)?.toLong() ?: 0L,
                expiryMode = XiTrueExpiryMode.fromWire((map["expiryMode"] as? String).orEmpty())
            )
        }

        private fun quoteJson(raw: String): String {
            val sb = StringBuilder(raw.length + 4)
            sb.append('"')
            for (ch in raw) {
                when (ch) {
                    '"' -> sb.append("\\\"")
                    '\\' -> sb.append("\\\\")
                    '\b' -> sb.append("\\b")
                    '\u000C' -> sb.append("\\f")
                    '\n' -> sb.append("\\n")
                    '\r' -> sb.append("\\r")
                    '\t' -> sb.append("\\t")
                    else -> if (ch.code < 0x20) {
                        sb.append("\\u%04x".format(ch.code))
                    } else {
                        sb.append(ch)
                    }
                }
            }
            sb.append('"')
            return sb.toString()
        }
    }
}

sealed interface PayloadDecodeResult {
    data class Ok(val payload: XiTrueCardPayload) : PayloadDecodeResult
    data class UnsupportedNewerVersion(val foundVersion: Int) : PayloadDecodeResult
    data class Malformed(val reason: String) : PayloadDecodeResult
}

/**
 * Abstraction for offline XT Card payload encoding/decoding so future protection
 * layers can replace the plain codec without altering callers or UI.
 */
interface PayloadCodec {
    fun encode(payload: XiTrueCardPayload): String
    fun decode(raw: String): PayloadDecodeResult
}

/**
 * Plain placeholder codec (`version = 1`): serializes headline counters behind `YXT1.<b64url>`.
 * Pure Kotlin + Java stdlib Base64/JSON (no Android framework stubs or network calls).
 */
object PlainPlaceholderCodec : PayloadCodec {

    private const val PREFIX = "YXT1."
    private const val DEEP_LINK_PREFIX = "yplay://xt1/"

    override fun encode(payload: XiTrueCardPayload): String {
        val rawBytes = payload.toJsonString().toByteArray(Charsets.UTF_8)
        val encoded = Base64.getUrlEncoder().withoutPadding().encodeToString(rawBytes)
        return "$PREFIX$encoded"
    }

    fun toDeepLink(payload: XiTrueCardPayload): String = "$DEEP_LINK_PREFIX${encode(payload)}"

    override fun decode(raw: String): PayloadDecodeResult {
        val trimmed = raw.trim()
        if (trimmed.isBlank()) return PayloadDecodeResult.Malformed("Empty card payload")
        val unwrapped = when {
            trimmed.startsWith(DEEP_LINK_PREFIX, ignoreCase = true) ->
                trimmed.substring(DEEP_LINK_PREFIX.length).trim().trim('/')
            else -> trimmed
        }
        val jsonText = when {
            unwrapped.startsWith("{") -> unwrapped
            unwrapped.startsWith(PREFIX) -> {
                val b64 = unwrapped.removePrefix(PREFIX)
                val bytes = runCatching {
                    Base64.getUrlDecoder().decode(b64)
                }.getOrNull() ?: return PayloadDecodeResult.Malformed("Corrupted XT token")
                String(bytes, Charsets.UTF_8)
            }
            else -> return PayloadDecodeResult.Malformed("Unrecognized XT format")
        }
        val map = runCatching { MiniJsonParser(jsonText).parseObject() }.getOrNull()
            ?: return PayloadDecodeResult.Malformed("Invalid XT JSON")
        val version = (map["version"] as? Number)?.toInt() ?: 0
        if (version > XiTrueCardPayload.CURRENT_PAYLOAD_VERSION) {
            return PayloadDecodeResult.UnsupportedNewerVersion(version)
        }
        if (version < 1) {
            return PayloadDecodeResult.Malformed("Missing payload version")
        }
        val parsed = XiTrueCardPayload.fromJsonMap(map)
            ?: return PayloadDecodeResult.Malformed("Incomplete XT fields")
        return PayloadDecodeResult.Ok(parsed)
    }

    private class MiniJsonParser(private val s: String) {
        private var pos = 0

        fun parseObject(): Map<String, Any?> {
            skipWs()
            check(pos < s.length && s[pos] == '{') { "Expected {" }
            pos++
            val map = LinkedHashMap<String, Any?>()
            skipWs()
            if (pos < s.length && s[pos] == '}') {
                pos++
                return map
            }
            while (pos < s.length) {
                skipWs()
                val key = parseString()
                skipWs()
                check(pos < s.length && s[pos] == ':') { "Expected :" }
                pos++
                val v = parseValue()
                map[key] = v
                skipWs()
                if (pos < s.length && s[pos] == ',') {
                    pos++
                } else {
                    break
                }
            }
            skipWs()
            check(pos < s.length && s[pos] == '}') { "Expected }" }
            pos++
            return map
        }

        private fun parseArray(): List<Any?> {
            skipWs()
            check(pos < s.length && s[pos] == '[') { "Expected [" }
            pos++
            val list = ArrayList<Any?>()
            skipWs()
            if (pos < s.length && s[pos] == ']') {
                pos++
                return list
            }
            while (pos < s.length) {
                list += parseValue()
                skipWs()
                if (pos < s.length && s[pos] == ',') {
                    pos++
                } else {
                    break
                }
            }
            skipWs()
            check(pos < s.length && s[pos] == ']') { "Expected ]" }
            pos++
            return list
        }

        private fun parseValue(): Any? {
            skipWs()
            check(pos < s.length) { "Unexpected EOF" }
            return when (val ch = s[pos]) {
                '{' -> parseObject()
                '[' -> parseArray()
                '"' -> parseString()
                't' -> {
                    check(s.startsWith("true", pos))
                    pos += 4
                    true
                }
                'f' -> {
                    check(s.startsWith("false", pos))
                    pos += 5
                    false
                }
                'n' -> {
                    check(s.startsWith("null", pos))
                    pos += 4
                    null
                }
                else -> parseNumber()
            }
        }

        private fun parseString(): String {
            check(pos < s.length && s[pos] == '"') { "Expected string" }
            pos++
            val sb = StringBuilder()
            while (pos < s.length) {
                val c = s[pos++]
                if (c == '"') return sb.toString()
                if (c == '\\') {
                    check(pos < s.length) { "Bad escape" }
                    when (val esc = s[pos++]) {
                        '"', '\\', '/' -> sb.append(esc)
                        'b' -> sb.append('\b')
                        'f' -> sb.append('\u000C')
                        'n' -> sb.append('\n')
                        'r' -> sb.append('\r')
                        't' -> sb.append('\t')
                        'u' -> {
                            val hex = s.substring(pos, pos + 4)
                            sb.append(hex.toInt(16).toChar())
                            pos += 4
                        }
                        else -> sb.append(esc)
                    }
                } else {
                    sb.append(c)
                }
            }
            error("Unterminated string")
        }

        private fun parseNumber(): Number {
            val start = pos
            if (s[pos] == '-') pos++
            while (pos < s.length && (s[pos].isDigit() || s[pos] == '.' || s[pos] == 'e' || s[pos] == 'E' || s[pos] == '+' || s[pos] == '-')) {
                pos++
            }
            val rawNum = s.substring(start, pos)
            return if (rawNum.contains('.') || rawNum.contains('e') || rawNum.contains('E')) {
                rawNum.toDouble()
            } else {
                rawNum.toLong()
            }
        }

        private fun skipWs() {
            while (pos < s.length && s[pos].isWhitespace()) pos++
        }
    }
}
