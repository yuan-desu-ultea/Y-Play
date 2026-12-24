package com.yplay.player.twins

import java.net.URI
import kotlin.math.abs

/**
 * Pure-Kotlin Watch Party sync math (no Android stubs — 100% JVM unit-testable).
 * Solves the 10s+ auto-sync drift with RTT-adjusted clock offset estimation,
 * deadband rate nudging, and hard-seek thresholds.
 */
object TwinsSyncMath {
    const val IGNORE_DRIFT_MS = 350L
    const val HARD_SEEK_DRIFT_MS = 1_500L
    const val NUDGE_FAST_RATE = 1.04f
    const val NUDGE_SLOW_RATE = 0.96f
    const val NORMAL_RATE = 1.0f
    const val DEFAULT_COUNTDOWN_SECONDS = 5

    sealed class Correction {
        data object None : Correction()
        data class NudgeRate(val speed: Float) : Correction()
        data class HardSeek(val targetMs: Long) : Correction()
    }

    /** Standard NTP-style peer clock offset estimate: positive means peer clock is ahead. */
    fun estimateClockOffsetMs(clientSendMs: Long, peerMs: Long, clientRecvMs: Long): Long {
        val rttHalf = ((clientRecvMs - clientSendMs).coerceAtLeast(0L)) / 2L
        return peerMs - (clientSendMs + rttHalf)
    }

    /** Compensates event timestamp latency when the room is actively playing. */
    fun expectedPositionMs(
        eventPositionMs: Long,
        eventSentAtMs: Long,
        nowAdjustedMs: Long,
        isPlaying: Boolean,
        maxElapsedCompensationMs: Long = 12_000L
    ): Long {
        val base = eventPositionMs.coerceAtLeast(0L)
        if (!isPlaying || eventSentAtMs <= 0L) return base
        val elapsed = (nowAdjustedMs - eventSentAtMs).coerceIn(0L, maxElapsedCompensationMs)
        return base + elapsed
    }

    /**
     * Deadband sync decision:
     * - `< 350 ms` → ignore (smooth zero-stutter playback)
     * - `350 ms .. 1500 ms` → gentle `0.96x` / `1.04x` speed nudge
     * - `> 1500 ms` → hard `seekTo(expectedMs)`
     */
    fun decideCorrection(localPosMs: Long, expectedPosMs: Long): Correction {
        val target = expectedPosMs.coerceAtLeast(0L)
        val drift = target - localPosMs.coerceAtLeast(0L)
        val mag = abs(drift)
        return when {
            mag < IGNORE_DRIFT_MS -> Correction.None
            mag <= HARD_SEEK_DRIFT_MS -> Correction.NudgeRate(if (drift > 0L) NUDGE_FAST_RATE else NUDGE_SLOW_RATE)
            else -> Correction.HardSeek(target)
        }
    }

    /** Computes remaining seconds against a shared UTC target start timestamp. */
    fun remainingCountdownSeconds(targetStartAtMs: Long, nowAdjustedMs: Long): Int {
        val diff = targetStartAtMs - nowAdjustedMs
        if (diff <= 0L) return 0
        return ((diff + 999L) / 1000L).toInt().coerceIn(0, 30)
    }

    /** Normalizes video URLs for duplicate-queue & dismissed-suggestion persistence. */
    fun normalizeMediaUrl(rawUrl: String): String {
        val trimmed = rawUrl.trim()
        if (trimmed.isBlank()) return ""
        return runCatching {
            val uri = URI(trimmed)
            val host = uri.host?.lowercase()?.removePrefix("www.")?.removePrefix("m.").orEmpty()
            val path = uri.path?.trimEnd('/').orEmpty()
            // Canonicalize YouTube watch / short links
            if (host == "youtu.be" && path.length > 1) {
                return@runCatching "youtube:${path.removePrefix("/")}"
            }
            if (host == "youtube.com" || host == "music.youtube.com") {
                val query = uri.rawQuery.orEmpty()
                val vid = query.split('&').firstOrNull { it.startsWith("v=") }?.removePrefix("v=")
                if (!vid.isNullOrBlank()) return@runCatching "youtube:$vid"
                if (path.startsWith("/shorts/")) return@runCatching "youtube:${path.removePrefix("/shorts/")}"
            }
            val cleanQuery = uri.rawQuery
                ?.split('&')
                ?.filterNot { p ->
                    val k = p.substringBefore('=').lowercase()
                    k.startsWith("utm_") || k in setOf("si", "feature", "pp", "t")
                }
                ?.sorted()
                ?.joinToString("&")
                .orEmpty()
            buildString {
                append(uri.scheme?.lowercase().orEmpty()).append("://").append(host).append(path)
                if (cleanQuery.isNotBlank()) append('?').append(cleanQuery)
            }
        }.getOrElse { trimmed.lowercase() }
    }
}
