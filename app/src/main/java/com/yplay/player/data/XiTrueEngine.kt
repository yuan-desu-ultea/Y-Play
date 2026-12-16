package com.yplay.player.data

import androidx.compose.runtime.Immutable
import java.net.URI
import java.util.Calendar
import java.util.Locale

enum class XiTrueRank(
    val displayName: String,
    val minScore: Int,
    val unlockLabel: String,
    val skinId: String
) {
    ROOKIE("Rookie", 0, "Obsidian Holo base card", "obsidian_holo"),
    PULSE("Pulse", 15, "Carmine Foil XT Card skin", "carmine_foil"),
    SURGE("Surge", 50, "Crimson Mesh skin + Amber Glow HUD", "crimson_mesh"),
    APEX("Apex", 120, "Noir Line Precision HUD skin", "noir_line"),
    LEGEND("Legend", 250, "Royal Sigil Foil + Deep Stats view", "royal_sigil");

    companion object {
        fun forScore(score: Int): XiTrueRank {
            return entries.lastOrNull { score >= it.minScore } ?: ROOKIE
        }
    }
}

@Immutable
data class XiTrueStatBucket(
    val dayKey: String,
    val sourceCategory: String,
    val watchSeconds: Long,
    val audioSeconds: Long,
    val videoSeconds: Long,
    val bgSeconds: Long,
    val tapsCount: Int,
    val playsCount: Int,
    val pausesCount: Int,
    val completedCount: Int,
    val peakHour: Int,
    val updatedAt: Long
)

@Immutable
data class XiTrueSavedCard(
    val cardId: String,
    val ownerName: String,
    val rankName: String,
    val rankScore: Int,
    val payloadJson: String,
    val issuedAtMs: Long,
    val savedAtMs: Long
)

@Immutable
data class DiagnosticEntry(
    val id: String,
    val bugCode: String,
    val category: String, // "CRASH" | "FEATURE_FAIL"
    val featureArea: String, // "App" | "Extractor" | "Player" | "Downloads" | "Updates"
    val summary: String,
    val detail: String,
    val deviceJson: String,
    val createdAt: Long
)

@Immutable
data class XiTrueSummary(
    val totalSeconds: Long,
    val totalMinutes: Long,
    val videoMinutes: Long,
    val audioMinutes: Long,
    val backgroundMinutes: Long,
    val audioSharePct: Int,
    val todayMinutes: Long,
    val activeDaysCount: Int,
    val streakDays: Int,
    val tapsCount: Int,
    val playsCount: Int,
    val pausesCount: Int,
    val completedCount: Int,
    val rank: XiTrueRank,
    val rankScore: Int,
    val nextRank: XiTrueRank?,
    val rankProgressFraction: Float,
    val unlockedRewards: List<String>,
    val topSource: String,
    val sourceShares: List<Pair<String, Float>>,
    val topHour: Int,
    val peakWindowLabel: String,
    val offlineVaultCount: Int,
    val playlistsCount: Int,
    val personaTitle: String,
    val personaTagline: String
) {
    fun formattedTotalTime(): String {
        val h = totalMinutes / 60L
        val m = totalMinutes % 60L
        return if (h > 0L) "${h}h ${m}m" else "${m}m"
    }

    fun formattedHoursDecimal(): String {
        val hrs = totalSeconds / 3600.0
        return String.format(Locale.US, "%.1fh", hrs)
    }

    fun mostActiveLine(): String {
        val window = XiTrueEngine.formatHourWindow(topHour)
        return if (totalSeconds > 0L) {
            "$topSource · $window · ${formattedTotalTime()}"
        } else {
            "$peakWindowLabel ($window) · Ready to track"
        }
    }
}

/**
 * Pure on-device anonymous counter aggregator for XiTrue (XT Card).
 * Stores counters and coarse source categories only — never video titles, URLs, or watch history.
 */
object XiTrueEngine {

    fun dayKeyFromMs(ms: Long = System.currentTimeMillis()): String {
        val cal = Calendar.getInstance().apply { timeInMillis = ms }
        return "%04d-%02d-%02d".format(
            Locale.US,
            cal.get(Calendar.YEAR),
            cal.get(Calendar.MONTH) + 1,
            cal.get(Calendar.DAY_OF_MONTH)
        )
    }

    fun hourOfDayFromMs(ms: Long = System.currentTimeMillis()): Int {
        val cal = Calendar.getInstance().apply { timeInMillis = ms }
        return cal.get(Calendar.HOUR_OF_DAY).coerceIn(0, 23)
    }

    fun normalizeSourceLabel(
        sourceUrl: String,
        extractorName: String = "",
        isLocal: Boolean = false
    ): String {
        if (isLocal) return "Local Vault"
        val host = runCatching { URI(sourceUrl.trim()).host?.lowercase().orEmpty() }.getOrElse { "" }
        return when {
            host.contains("youtu") || extractorName.contains("youtube", true) || extractorName.contains("newpipe", true) -> "YouTube"
            host.contains("instagram") || host.contains("instagr.am") -> "Instagram"
            host.contains("x.com") || host.contains("twitter") -> "X / Twitter"
            host.contains("tiktok") -> "TikTok"
            host.contains("reddit") || host.contains("redd.it") -> "Reddit"
            host.contains("pinterest") || host.contains("pin.it") -> "Pinterest"
            host.contains("spotify") -> "Spotify Match"
            extractorName.isNotBlank() -> extractorName.substringBefore(':').take(20)
            host.isNotBlank() -> host.removePrefix("www.").take(24)
            else -> "Web Stream"
        }
    }

    fun peakWindowLabel(hour: Int): String = when (hour.coerceIn(0, 23)) {
        in 5..11 -> "Morning Focus"
        in 12..16 -> "Afternoon Flow"
        in 17..20 -> "Evening Wind-Down"
        else -> "Late Night Session"
    }

    fun formatHourWindow(hour: Int): String {
        fun fmt(h: Int): String {
            val norm = ((h % 24) + 24) % 24
            val suffix = if (norm < 12) "AM" else "PM"
            val h12 = when (val m = norm % 12) {
                0 -> 12
                else -> m
            }
            return "$h12 $suffix"
        }
        val start = hour.coerceIn(0, 23)
        return "${fmt(start)}–${fmt(start + 2)}"
    }

    fun computeRank(streakDays: Int, totalSeconds: Long, activeDaysCount: Int): XiTrueRank {
        val score = computeRankScore(streakDays, totalSeconds, activeDaysCount)
        return XiTrueRank.forScore(score)
    }

    fun computeRankScore(streakDays: Int, totalSeconds: Long, activeDaysCount: Int): Int {
        val hours = (totalSeconds.coerceAtLeast(0L) / 3600L).toInt()
        return streakDays.coerceAtLeast(0) + hours + activeDaysCount.coerceAtLeast(0)
    }

    fun computeSummary(
        buckets: List<XiTrueStatBucket>,
        offlineVaultCount: Int,
        playlistsCount: Int,
        todayKey: String = dayKeyFromMs()
    ): XiTrueSummary {
        var totalSec = 0L
        var videoSec = 0L
        var audioSec = 0L
        var bgSec = 0L
        var todaySec = 0L
        var taps = 0
        var plays = 0
        var pauses = 0
        var completed = 0
        val sourceTotals = LinkedHashMap<String, Long>()
        val hourTotals = LongArray(24)
        val activeDays = HashSet<String>()

        for (b in buckets) {
            totalSec += b.watchSeconds.coerceAtLeast(0L)
            videoSec += b.videoSeconds.coerceAtLeast(0L)
            audioSec += b.audioSeconds.coerceAtLeast(0L)
            bgSec += b.bgSeconds.coerceAtLeast(0L)
            if (b.dayKey == todayKey) todaySec += b.watchSeconds.coerceAtLeast(0L)
            taps += b.tapsCount.coerceAtLeast(0)
            plays += b.playsCount.coerceAtLeast(0)
            pauses += b.pausesCount.coerceAtLeast(0)
            completed += b.completedCount.coerceAtLeast(0)
            if (b.watchSeconds > 0L || b.playsCount > 0 || b.tapsCount > 0) activeDays += b.dayKey
            if (b.watchSeconds > 0L) {
                sourceTotals[b.sourceCategory] = (sourceTotals[b.sourceCategory] ?: 0L) + b.watchSeconds
                val h = b.peakHour.coerceIn(0, 23)
                hourTotals[h] += b.watchSeconds
            }
        }

        val totalMin = (totalSec / 60L).coerceAtLeast(0L)
        val videoMin = (videoSec / 60L).coerceAtLeast(0L)
        val audioMin = (audioSec / 60L).coerceAtLeast(0L)
        val bgMin = (bgSec / 60L).coerceAtLeast(0L)
        val todayMin = (todaySec / 60L).coerceAtLeast(0L)
        val audioPct = if (totalSec > 0L) ((audioSec * 100.0) / totalSec).toInt().coerceIn(0, 100) else 0
        val sortedSources = sourceTotals.entries.sortedByDescending { it.value }
        val topSource = sortedSources.firstOrNull()?.key ?: "Ready to Play"
        val shareDenom = totalSec.coerceAtLeast(1L).toFloat()
        val shares = sortedSources.take(4).map { it.key to (it.value.toFloat() / shareDenom).coerceIn(0.04f, 1f) }
        val topHour = hourTotals.indices.maxByOrNull { hourTotals[it] } ?: hourOfDayFromMs()
        val windowLabel = peakWindowLabel(topHour)
        val streak = computeStreakDays(activeDays, todayKey)

        val score = computeRankScore(streak, totalSec, activeDays.size)
        val rank = XiTrueRank.forScore(score)
        val nextRank = XiTrueRank.entries.firstOrNull { it.minScore > rank.minScore }
        val rankProgress = if (nextRank == null) {
            1f
        } else {
            val span = (nextRank.minScore - rank.minScore).coerceAtLeast(1).toFloat()
            ((score - rank.minScore).toFloat() / span).coerceIn(0f, 1f)
        }
        val unlockedRewards = XiTrueRank.entries.filter { it.ordinal <= rank.ordinal }.map { it.unlockLabel }

        val (persona, tagline) = resolvePersona(
            totalMin = totalMin,
            audioPct = audioPct,
            topHour = topHour,
            offlineVaultCount = offlineVaultCount,
            playlistsCount = playlistsCount,
            topSource = topSource
        )

        return XiTrueSummary(
            totalSeconds = totalSec,
            totalMinutes = totalMin,
            videoMinutes = videoMin,
            audioMinutes = audioMin,
            backgroundMinutes = bgMin,
            audioSharePct = audioPct,
            todayMinutes = todayMin,
            activeDaysCount = activeDays.size,
            streakDays = streak,
            tapsCount = taps,
            playsCount = plays,
            pausesCount = pauses,
            completedCount = completed,
            rank = rank,
            rankScore = score,
            nextRank = nextRank,
            rankProgressFraction = rankProgress,
            unlockedRewards = unlockedRewards,
            topSource = topSource,
            sourceShares = shares,
            topHour = topHour,
            peakWindowLabel = windowLabel,
            offlineVaultCount = offlineVaultCount,
            playlistsCount = playlistsCount,
            personaTitle = persona,
            personaTagline = tagline
        )
    }

    internal fun computeStreakDays(activeDays: Set<String>, todayKey: String): Int {
        if (activeDays.isEmpty()) return 0
        val parts = todayKey.split('-')
        if (parts.size != 3) return 0
        val cal = Calendar.getInstance().apply {
            set(Calendar.YEAR, parts[0].toIntOrNull() ?: return 0)
            set(Calendar.MONTH, (parts[1].toIntOrNull() ?: return 0) - 1)
            set(Calendar.DAY_OF_MONTH, parts[2].toIntOrNull() ?: return 0)
        }
        val todayStr = dayKeyFromMs(cal.timeInMillis)
        if (!activeDays.contains(todayStr)) {
            cal.add(Calendar.DAY_OF_YEAR, -1)
        }
        var streak = 0
        while (streak < 365) {
            val k = dayKeyFromMs(cal.timeInMillis)
            if (!activeDays.contains(k)) break
            streak++
            cal.add(Calendar.DAY_OF_YEAR, -1)
        }
        return streak
    }

    private fun resolvePersona(
        totalMin: Long,
        audioPct: Int,
        topHour: Int,
        offlineVaultCount: Int,
        playlistsCount: Int,
        topSource: String
    ): Pair<String, String> = when {
        totalMin < 3L -> "Fresh Session" to "Play streams or local videos to level up your XT Card."
        audioPct >= 60 -> "Background Audiophile" to "Over half your playtime runs screen-off in audio mode."
        topHour >= 21 || topHour < 5 -> "Night Owl Streamer" to "Your peak playback hours light up after dark."
        offlineVaultCount >= 5 -> "Offline Collector" to "A curated offline library keeps playback instant."
        playlistsCount >= 4 -> "Queue Architect" to "Structured playlists power your continuous playback flow."
        topSource == "Local Vault" -> "Cinema Keeper" to "High-bitrate local playback drives most of your hours."
        else -> "Daily Explorer" to "Balanced discovery across streams, local video, and queues."
    }
}
