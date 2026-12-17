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
    WOOD("Wood", 0, "Walnut Matte base card", "obsidian_holo"),
    SILVER("Silver", 15, "Sterling Silver XT Card skin", "carmine_foil"),
    GOLD("Gold", 45, "Burnished Gold skin + Amber HUD", "crimson_mesh"),
    PLATINUM("Platinum", 90, "Platinum Precision HUD skin", "noir_line"),
    DIAMOND("Diamond", 150, "Prism Diamond Foil card skin", "royal_sigil"),
    RUBY("Ruby", 230, "Ruby Signature Card + Crest", "ruby_core"),
    PURPLE_RUBY("Purple Ruby", 340, "Sovereign Purple Ruby Collection", "purple_ruby");

    companion object {
        fun forScore(score: Int): XiTrueRank {
            return entries.lastOrNull { score >= it.minScore } ?: WOOD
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
    val personaTagline: String,
    val longestStreakDays: Int = 0,
    val firstActiveDayKey: String = "",
    val bestDaySeconds: Long = 0L
) {
    val bestDayMinutes: Long
        get() = (bestDaySeconds.coerceAtLeast(0L) / 60L)

    fun formattedCompactTime(): String {
        val h = totalMinutes / 60L
        val m = totalMinutes % 60L
        return when {
            h > 0L -> String.format(Locale.US, "%.1fh", totalSeconds / 3600.0)
            totalMinutes > 0L -> "${m}m"
            else -> "0m"
        }
    }

    fun formattedAllTimeHoursAndMinutes(): String = formatMinutesAndHours(totalSeconds)

    fun formattedBestDayHoursAndMinutes(): String = formatMinutesAndHours(bestDaySeconds)

    fun formattedTotalTime(): String {
        val h = totalMinutes / 60L
        val m = totalMinutes % 60L
        return if (h > 0L) "${h}h ${m}m" else "${m}m"
    }

    private fun formatMinutesAndHours(seconds: Long): String {
        val safeSec = seconds.coerceAtLeast(0L)
        val mins = safeSec / 60L
        val hrs = safeSec / 3600.0
        val minText = java.text.NumberFormat.getIntegerInstance(Locale.US).format(mins)
        val hrText = String.format(Locale.US, "%.1f", hrs)
        return "$minText mins · $hrText hrs"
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
        val daySeconds = LinkedHashMap<String, Long>()
        val hourTotals = LongArray(24)
        val activeDays = HashSet<String>()

        for (b in buckets) {
            val wSec = b.watchSeconds.coerceAtLeast(0L)
            totalSec += wSec
            videoSec += b.videoSeconds.coerceAtLeast(0L)
            audioSec += b.audioSeconds.coerceAtLeast(0L)
            bgSec += b.bgSeconds.coerceAtLeast(0L)
            if (b.dayKey == todayKey) todaySec += wSec
            taps += b.tapsCount.coerceAtLeast(0)
            plays += b.playsCount.coerceAtLeast(0)
            pauses += b.pausesCount.coerceAtLeast(0)
            completed += b.completedCount.coerceAtLeast(0)
            if (wSec > 0L || b.playsCount > 0 || b.tapsCount > 0) activeDays += b.dayKey
            if (wSec > 0L) {
                daySeconds[b.dayKey] = (daySeconds[b.dayKey] ?: 0L) + wSec
                sourceTotals[b.sourceCategory] = (sourceTotals[b.sourceCategory] ?: 0L) + wSec
                val h = b.peakHour.coerceIn(0, 23)
                hourTotals[h] += wSec
            }
        }
        val bestDaySec = daySeconds.values.maxOrNull() ?: 0L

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
        val longestStreak = maxOf(streak, computeLongestStreakDays(activeDays))
        val firstDayKey = activeDays.minOrNull().orEmpty()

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
            personaTagline = tagline,
            longestStreakDays = longestStreak,
            firstActiveDayKey = firstDayKey,
            bestDaySeconds = bestDaySec
        )
    }

    @Immutable
    data class XtAchievement(
        val id: String,
        val title: String,
        val progressLabel: String,
        val unlocked: Boolean
    )

    @Immutable
    data class XtNextTierBenefit(
        val nextTierNumber: Int,
        val nextTierName: String,
        val pointsNeeded: Int,
        val benefits: List<String>
    )

    @Immutable
    data class XtTierMission(
        val id: String,
        val title: String,
        val rewardBadge: String
    )

    fun nextTierMissionsFor(summary: XiTrueSummary): List<XtTierMission> {
        summary.nextRank ?: return emptyList()
        val minsToNextHour = (60L - (summary.totalMinutes % 60L)).coerceIn(1L, 60L)
        val nextDayTarget = summary.streakDays + 1
        return listOf(
            XtTierMission(
                id = "watch_hour",
                title = "Watch or listen $minsToNextHour more mins",
                rewardBadge = "+1 XT"
            ),
            XtTierMission(
                id = "daily_streak",
                title = if (summary.todayMinutes > 0L) {
                    "Come back tomorrow for ${nextDayTarget}d streak"
                } else {
                    "Play a video today to extend streak"
                },
                rewardBadge = "+2 XT"
            ),
            XtTierMission(
                id = "three_day_run",
                title = "Keep a 3-day active streak run",
                rewardBadge = "+3 XT"
            )
        )
    }

    fun computeAchievements(summary: XiTrueSummary): List<XtAchievement> = listOf(
        XtAchievement(
            id = "first_stream",
            title = "First Stream",
            progressLabel = if (summary.playsCount >= 1) "Unlocked" else "0 / 1 play",
            unlocked = summary.playsCount >= 1
        ),
        XtAchievement(
            id = "week_streak",
            title = "7-Day Streak",
            progressLabel = if (summary.longestStreakDays >= 7) "Unlocked" else "${summary.longestStreakDays} / 7 days",
            unlocked = summary.longestStreakDays >= 7
        ),
        XtAchievement(
            id = "ten_hours",
            title = "600m Watch",
            progressLabel = if (summary.totalMinutes >= 600L) "Unlocked" else "${summary.totalMinutes} / 600 mins",
            unlocked = summary.totalMinutes >= 600L
        ),
        XtAchievement(
            id = "audio_pro",
            title = "60m Audio",
            progressLabel = if (summary.audioMinutes >= 60L) "Unlocked" else "${summary.audioMinutes} / 60 mins",
            unlocked = summary.audioMinutes >= 60L
        )
    )

    fun nextTierBenefitsFor(summary: XiTrueSummary): XtNextTierBenefit? {
        val next = summary.nextRank ?: return null
        val left = (next.minScore - summary.rankScore).coerceAtLeast(1)
        val perks = when (next) {
            XiTrueRank.WOOD -> listOf(next.unlockLabel)
            XiTrueRank.SILVER -> listOf(
                next.unlockLabel,
                "Tier #2 Silver 3D Medallion"
            )
            XiTrueRank.GOLD -> listOf(
                "Burnished Gold XT Card skin",
                "Amber Precision HUD accent"
            )
            XiTrueRank.PLATINUM -> listOf(
                "Platinum Clean Line HUD skin",
                "Tier #4 Platinum 3D Crest"
            )
            XiTrueRank.DIAMOND -> listOf(
                "Faceted Diamond card finish",
                "Deep Stats Insight badge"
            )
            XiTrueRank.RUBY -> listOf(
                "Carmine Ruby Signature card",
                "Tier #6 Ruby Faceted Crest"
            )
            XiTrueRank.PURPLE_RUBY -> listOf(
                "Sovereign Purple Ruby card skin",
                "Full 7-Tier 3D Badge collection"
            )
        }
        return XtNextTierBenefit(
            nextTierNumber = next.ordinal + 1,
            nextTierName = next.displayName,
            pointsNeeded = left,
            benefits = perks
        )
    }

    @Immutable
    data class XtHeatmapCell(
        val dayKey: String,
        val totalSeconds: Long,
        val playsCount: Int,
        val level: Int, // 0 = empty, 1..4 = activity intensity, -1 = future cell
        val isFuture: Boolean
    )

    @Immutable
    data class XtHeatmapGrid(
        val columns: List<List<XtHeatmapCell>>, // columns[week][0..6 Monday..Sunday]
        val rangeLabel: String,
        val canGoNewer: Boolean
    )

    @Immutable
    data class XtDailyRecord(
        val dayKey: String,
        val monthHeader: String,
        val dayLabel: String,
        val topSource: String,
        val totalSeconds: Long,
        val playsCount: Int,
        val peakHourLabel: String
    )

    fun buildHeatmapGrid(
        buckets: List<XiTrueStatBucket>,
        todayKey: String = dayKeyFromMs(),
        weeks: Int = 14,
        weekOffset: Int = 0
    ): XtHeatmapGrid {
        val secByDay = HashMap<String, Long>()
        val playsByDay = HashMap<String, Int>()
        for (b in buckets) {
            if (b.watchSeconds > 0L || b.playsCount > 0 || b.tapsCount > 0) {
                secByDay[b.dayKey] = (secByDay[b.dayKey] ?: 0L) + b.watchSeconds.coerceAtLeast(0L)
                playsByDay[b.dayKey] = (playsByDay[b.dayKey] ?: 0) + b.playsCount.coerceAtLeast(0)
            }
        }
        val safeWeeks = weeks.coerceIn(4, 24)
        val safeOffset = weekOffset.coerceAtLeast(0)

        val todayCal = parseDayCalendar(todayKey) ?: Calendar.getInstance()
        val windowEndCal = (todayCal.clone() as Calendar).apply {
            firstDayOfWeek = Calendar.MONDAY
            // Move to Sunday of the current (or shifted) ISO week
            val dow = get(Calendar.DAY_OF_WEEK)
            val daysFromMon = (dow - Calendar.MONDAY + 7) % 7
            add(Calendar.DAY_OF_YEAR, (6 - daysFromMon) - safeOffset * 7)
        }
        val startCal = (windowEndCal.clone() as Calendar).apply {
            add(Calendar.DAY_OF_YEAR, -(safeWeeks * 7 - 1))
        }

        val maxDaySec = secByDay.values.maxOrNull()?.coerceAtLeast(60L) ?: 60L
        val cols = ArrayList<List<XtHeatmapCell>>(safeWeeks)
        val cursor = startCal.clone() as Calendar

        repeat(safeWeeks) {
            val rowCells = ArrayList<XtHeatmapCell>(7)
            repeat(7) {
                val key = dayKeyFromMs(cursor.timeInMillis)
                val isFuture = key > todayKey
                val sec = secByDay[key] ?: 0L
                val plays = playsByDay[key] ?: 0
                val level = when {
                    isFuture -> -1
                    sec <= 0L && plays <= 0 -> 0
                    else -> {
                        val ratio = sec.toFloat() / maxDaySec.toFloat()
                        when {
                            ratio >= 0.72f -> 4
                            ratio >= 0.42f -> 3
                            ratio >= 0.16f -> 2
                            else -> 1
                        }
                    }
                }
                rowCells += XtHeatmapCell(
                    dayKey = key,
                    totalSeconds = sec,
                    playsCount = plays,
                    level = level,
                    isFuture = isFuture
                )
                cursor.add(Calendar.DAY_OF_YEAR, 1)
            }
            cols += rowCells
        }

        val fmt = java.text.SimpleDateFormat("MMM d, yyyy", Locale.US)
        val startStr = fmt.format(startCal.time)
        val displayEndCal = if (safeOffset == 0 && todayCal.timeInMillis < windowEndCal.timeInMillis) todayCal else windowEndCal
        val endStr = fmt.format(displayEndCal.time)
        return XtHeatmapGrid(
            columns = cols,
            rangeLabel = "$startStr — $endStr",
            canGoNewer = safeOffset > 0
        )
    }

    fun buildRecentDailyRecords(
        buckets: List<XiTrueStatBucket>,
        limit: Int = 16
    ): List<XtDailyRecord> {
        val grouped = buckets.groupBy { it.dayKey }
        val monthFmt = java.text.SimpleDateFormat("MMMM yyyy", Locale.US)
        val dayFmt = java.text.SimpleDateFormat("MMM d", Locale.US)
        return grouped.entries
            .mapNotNull { (dayKey, dayBuckets) ->
                val totalSec = dayBuckets.sumOf { it.watchSeconds.coerceAtLeast(0L) }
                val totalPlays = dayBuckets.sumOf { it.playsCount.coerceAtLeast(0) }
                if (totalSec <= 0L && totalPlays <= 0) return@mapNotNull null
                val topBucket = dayBuckets.maxByOrNull { it.watchSeconds } ?: dayBuckets.first()
                val cal = parseDayCalendar(dayKey)
                val monthHeader = cal?.let { monthFmt.format(it.time) } ?: dayKey.take(7)
                val dayLabel = cal?.let { dayFmt.format(it.time) } ?: dayKey
                XtDailyRecord(
                    dayKey = dayKey,
                    monthHeader = monthHeader,
                    dayLabel = dayLabel,
                    topSource = topBucket.sourceCategory,
                    totalSeconds = totalSec,
                    playsCount = totalPlays,
                    peakHourLabel = formatHourSingle(topBucket.peakHour)
                )
            }
            .sortedByDescending { it.dayKey }
            .take(limit)
    }

    fun formatShortDateLabel(dayKey: String): String {
        val cal = parseDayCalendar(dayKey) ?: return "Today"
        return java.text.SimpleDateFormat("MMM d", Locale.US).format(cal.time)
    }

    fun formatHourSingle(hour: Int): String {
        val norm = ((hour % 24) + 24) % 24
        val suffix = if (norm < 12) "AM" else "PM"
        val h12 = when (val m = norm % 12) {
            0 -> 12
            else -> m
        }
        return "$h12:00 $suffix"
    }

    private fun parseDayCalendar(dayKey: String): Calendar? {
        val parts = dayKey.split('-')
        if (parts.size != 3) return null
        val y = parts[0].toIntOrNull() ?: return null
        val m = parts[1].toIntOrNull() ?: return null
        val d = parts[2].toIntOrNull() ?: return null
        return Calendar.getInstance().apply {
            set(Calendar.YEAR, y)
            set(Calendar.MONTH, m - 1)
            set(Calendar.DAY_OF_MONTH, d)
            set(Calendar.HOUR_OF_DAY, 12)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
    }

    internal fun computeLongestStreakDays(activeDays: Set<String>): Int {
        if (activeDays.isEmpty()) return 0
        val sortedDays = activeDays.mapNotNull { parseDayCalendar(it)?.timeInMillis }.sorted().distinct()
        if (sortedDays.isEmpty()) return 0
        var best = 1
        var run = 1
        for (i in 1 until sortedDays.size) {
            val diffDays = ((sortedDays[i] - sortedDays[i - 1]) + 43_200_000L) / 86_400_000L
            if (diffDays == 1L) {
                run++
                if (run > best) best = run
            } else if (diffDays > 1L) {
                run = 1
            }
        }
        return best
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
