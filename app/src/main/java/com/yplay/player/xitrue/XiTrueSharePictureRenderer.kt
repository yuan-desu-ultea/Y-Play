package com.yplay.player.xitrue

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.toArgb
import com.yplay.player.data.XiTrueEngine
import com.yplay.player.data.XiTrueRank
import com.yplay.player.data.XiTrueSummary
import com.yplay.player.ui.components.BadgeBitmapCache
import com.yplay.player.ui.components.XiTrueRankThemes
import java.io.File
import java.io.FileOutputStream
import java.text.NumberFormat
import java.util.Locale
import kotlin.math.max
import kotlin.math.min

enum class ShareAspectFormat(val label: String, val widthPx: Int, val heightPx: Int) {
    FEED_4_5("Feed 4:5 (1080×1350)", 1080, 1350),
    STORY_9_16("Story 9:16 (1080×1920)", 1080, 1920)
}

enum class ShareStatOption(val title: String) {
    WATCH("Watch"),
    STREAK("Streak"),
    VIDEOS("Videos"),
    PLAYS("Plays"),
    AUDIO_PCT("Audio mode"),
    SCORE("Rank pts"),
    BEST_DAY("Best day")
}

@Immutable
data class XiTrueShareConfig(
    val format: ShareAspectFormat = ShareAspectFormat.FEED_4_5,
    val isLightTheme: Boolean = false,
    val showDisplayName: Boolean = true,
    val showHeatmap: Boolean = true,
    val showBadgesAndStreak: Boolean = true,
    val selectedStats: List<ShareStatOption> = listOf(
        ShareStatOption.WATCH,
        ShareStatOption.STREAK,
        ShareStatOption.VIDEOS
    ),
    val skinId: String = "rank_auto",
    val profileHandle: String = "",
    val memberSinceLabel: String = ""
) {
    fun normalizedStats(): List<ShareStatOption> {
        val clean = selectedStats.distinct().take(3)
        return if (clean.size == 3) clean else listOf(
            ShareStatOption.WATCH,
            ShareStatOption.STREAK,
            ShareStatOption.VIDEOS
        )
    }
}

/**
 * Offline Share-as-Picture PNG renderer outputting the updated 7-band XT Card layout:
 * - Default 1080x1350 Feed export (and 1080x1920 Story optional)
 * - Rank color theme across tint, hairline border, tier pill, progress bar, accents & pre-rendered badge
 * - Keeps "Y PLAY" red Y brand mark
 * - Includes 34x7 Watch Activity Heatmap + QR holding strictly GET_YPLAY_URL
 */
object XiTrueSharePictureRenderer {
    const val GET_YPLAY_URL = "https://github.com/yuan-desu-ultea/Y-Play/releases?utm_source=xt_card"
    private const val CARMINE_RED = 0xFFC61826.toInt()

    fun buildStatPairs(summary: XiTrueSummary, config: XiTrueShareConfig): List<Pair<String, String>> {
        return config.normalizedStats().map { opt ->
            when (opt) {
                ShareStatOption.WATCH -> "Watch" to summary.formattedHoursDecimal()
                ShareStatOption.STREAK -> "Streak" to "${summary.streakDays}d"
                ShareStatOption.VIDEOS -> "Videos" to "${summary.videosCount}"
                ShareStatOption.PLAYS -> "Plays" to "${summary.playsCount}"
                ShareStatOption.AUDIO_PCT -> "Audio mode" to "${summary.audioSharePct}%"
                ShareStatOption.SCORE -> "Points" to "${summary.points} pts"
                ShareStatOption.BEST_DAY -> "Best day" to "${summary.bestDayMinutes}m"
            }
        }
    }

    fun renderBitmap(
        summary: XiTrueSummary,
        displayName: String,
        config: XiTrueShareConfig,
        avatarBitmap: Bitmap? = null,
        context: Context? = null,
        heatmapGrid: XiTrueEngine.XtHeatmapGrid? = null
    ): Bitmap {
        val w = config.format.widthPx
        val h = config.format.heightPx
        val isStory = config.format == ShareAspectFormat.STORY_9_16
        val light = config.isLightTheme

        val activeRank = if (config.skinId.isBlank() || config.skinId == "rank_auto") {
            summary.rank
        } else {
            val chosen = XiTrueRank.fromNameOrLegacy(config.skinId)
            if (chosen.ordinal <= summary.rank.ordinal) chosen else summary.rank
        }
        val rankPal = XiTrueRankThemes.paletteFor(activeRank, isDark = !light)
        val mainColor = rankPal.main.toArgb()
        val accentColor = rankPal.accentText.toArgb()
        val cardTopColor = rankPal.cardTop.toArgb()
        val cardBotColor = rankPal.cardBottom.toArgb()
        val cardBorderColor = rankPal.cardBorder.toArgb()
        val pillBgColor = rankPal.pillBg.toArgb()
        val pillBorderColor = rankPal.pillBorder.toArgb()
        val pillTextColor = rankPal.pillText.toArgb()
        val barFillColor = rankPal.progressFill.toArgb()
        val barTrackColor = rankPal.progressTrack.toArgb()

        val outerBgTop = if (light) Color.parseColor("#EEF0F4") else Color.parseColor("#0C0B0D")
        val outerBgBot = if (light) Color.parseColor("#E3E6EE") else Color.parseColor("#060507")
        val textPrimary = if (light) Color.parseColor("#111318") else Color.parseColor("#F5F7FA")
        val textMuted = if (light) Color.parseColor("#5C6474") else Color.parseColor("#8D95A5")
        val dividerColor = if (light) Color.argb(28, 17, 19, 24) else Color.argb(32, 255, 255, 255)
        val footerBg = if (light) Color.parseColor("#FFFFFF") else Color.parseColor("#19171B")

        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        val intFmt = NumberFormat.getIntegerInstance(Locale.US)

        // Safe outer margin
        val outerPad = 56f
        val innerPad = 46f

        // 1. Canvas backdrop with faint rank glow at top-right
        paint.shader = LinearGradient(0f, 0f, 0f, h.toFloat(), outerBgTop, outerBgBot, Shader.TileMode.CLAMP)
        canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), paint)
        paint.shader = null

        val topBrandY = outerPad + 28f
        val brandPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = 32f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            letterSpacing = 0.08f
        }
        brandPaint.color = CARMINE_RED
        val aWidth = brandPaint.measureText("A")
        canvas.drawText("A", outerPad, topBrandY, brandPaint)
        brandPaint.color = textPrimary
        canvas.drawText("UNIX", outerPad + aWidth, topBrandY, brandPaint)

        val subtitleTopPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = 23f
            color = textMuted
            textAlign = Paint.Align.RIGHT
        }
        canvas.drawText("XT CARD · OFFLINE STATS", w - outerPad, topBrandY - 2f, subtitleTopPaint)

        // Geometry for Main Card & Footer Card within strict safe margins
        val footerHeight = 200f
        val cardGap = 24f
        val mainCardTop = topBrandY + (if (isStory) 56f else 28f)
        val footerBottom = h - outerPad
        val footerTop = footerBottom - footerHeight
        val mainCardBottom = footerTop - cardGap
        val cardRect = RectF(outerPad, mainCardTop, w - outerPad, mainCardBottom)
        val cardRadius = 48f

        // 2. Main Card background gradient + continuous border
        paint.shader = LinearGradient(
            cardRect.left, cardRect.top,
            cardRect.left, cardRect.bottom,
            cardTopColor, cardBotColor,
            Shader.TileMode.CLAMP
        )
        canvas.drawRoundRect(cardRect, cardRadius, cardRadius, paint)
        paint.shader = null

        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 2.5f
        paint.color = cardBorderColor
        canvas.drawRoundRect(cardRect, cardRadius, cardRadius, paint)
        paint.style = Paint.Style.FILL

        val contentLeft = cardRect.left + innerPad
        val contentRight = cardRect.right - innerPad
        val contentWidth = contentRight - contentLeft

        // Band 1: Header (Avatar, Name, Handle · Since, Tier Pill + Points)
        var y = cardRect.top + innerPad
        val avatarSize = 82f
        val avatarCenterX = contentLeft + avatarSize / 2f
        val avatarCenterY = y + avatarSize / 2f
        drawAvatarSquare(
            canvas = canvas,
            left = contentLeft,
            top = y,
            size = avatarSize,
            cornerRadius = 22f,
            name = displayName,
            avatarBitmap = avatarBitmap,
            accentColor = mainColor,
            bgColor = pillBgColor,
            textColor = textPrimary
        )

        val tierPillText = "Tier #${activeRank.ordinal + 1} · ${activeRank.displayName}"
        val pillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = 23f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val pillTextW = pillPaint.measureText(tierPillText)
        val pillW = pillTextW + 38f
        val pillH = 44f
        val pillRect = RectF(contentRight - pillW, y + 4f, contentRight, y + 4f + pillH)
        paint.color = pillBgColor
        canvas.drawRoundRect(pillRect, pillH / 2f, pillH / 2f, paint)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 2f
        paint.color = pillBorderColor
        canvas.drawRoundRect(pillRect, pillH / 2f, pillH / 2f, paint)
        paint.style = Paint.Style.FILL
        pillPaint.color = pillTextColor
        pillPaint.textAlign = Paint.Align.CENTER
        canvas.drawText(tierPillText, pillRect.centerX(), pillRect.centerY() + 8f, pillPaint)

        // Points below tier pill
        val ptsPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = 31f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            color = textPrimary
            textAlign = Paint.Align.RIGHT
        }
        canvas.drawText("${intFmt.format(summary.points)} pts", contentRight, pillRect.bottom + 36f, ptsPaint)

        val nameX = contentLeft + avatarSize + 24f
        val shownName = if (config.showDisplayName) displayName.ifBlank { "AUNIX User" } else "AUNIX Listener"
        val maxNameW = (pillRect.left - 18f - nameX).coerceAtLeast(180f)
        val namePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = 36f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            color = textPrimary
        }
        val clippedName = ellipsizeText(shownName, namePaint, maxNameW)
        canvas.drawText(clippedName, nameX, y + 36f, namePaint)

        val sinceStr = config.memberSinceLabel.ifBlank { summary.formattedSinceMonthYear() }
        val handlePrefix = config.profileHandle.takeIf { it.isNotBlank() && config.showDisplayName }
            ?.let { "$it · " } ?: ""
        val metaLine = "${handlePrefix}Since $sinceStr"
        val metaPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = 23f
            color = textMuted
        }
        canvas.drawText(ellipsizeText(metaLine, metaPaint, maxNameW), nameX, y + 70f, metaPaint)

        // Band 2: Divider
        y += avatarSize + 28f
        paint.color = dividerColor
        paint.strokeWidth = 2f
        canvas.drawLine(contentLeft, y, contentRight, y, paint)

        // Band 3: Split Row — Left (Pre-rendered Badge + Streak + Badges x/4) | Right (Highest Watch + All-Time + Best Day)
        y += 28f
        val splitHeight = if (isStory) 360f else 284f
        val splitX = contentLeft + contentWidth * 0.42f

        val leftCenterX = (contentLeft + splitX) * 0.5f
        val badgeSize = if (isStory) 208f else 172f
        val badgeTop = y + 8f
        val preRenderedBadge = context?.let { BadgeBitmapCache.decodeRawBitmap(it, activeRank, badgeSize.toInt()) }
        if (preRenderedBadge != null) {
            val bitmapPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
            val dst = RectF(leftCenterX - badgeSize / 2f, badgeTop, leftCenterX + badgeSize / 2f, badgeTop + badgeSize)
            canvas.drawBitmap(preRenderedBadge, null, dst, bitmapPaint)
            preRenderedBadge.recycle()
        } else {
            drawFallbackBadgeDisc(canvas, leftCenterX, badgeTop + badgeSize / 2f, badgeSize / 2f, mainColor, rankPal.dark.toArgb())
        }

        if (config.showBadgesAndStreak) {
            val streakLabelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                textSize = 27f
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
                color = textPrimary
                textAlign = Paint.Align.CENTER
            }
            canvas.drawText("${summary.streakDays}d streak", leftCenterX, badgeTop + badgeSize + 36f, streakLabelPaint)
            val badgeCntPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                textSize = 23f
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
                color = accentColor
                textAlign = Paint.Align.CENTER
            }
            canvas.drawText(
                "${summary.currentRankBadgesCompleted} / ${summary.currentRankTasksTotal} badges",
                leftCenterX,
                badgeTop + badgeSize + 68f,
                badgeCntPaint
            )
        }

        // Vertical divider
        paint.color = dividerColor
        canvas.drawLine(splitX, y + 12f, splitX, y + splitHeight - 16f, paint)

        // Right column stats
        val rightX = splitX + 34f
        val capPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = 24f
            color = textMuted
        }
        canvas.drawText("Total watched", rightX, y + 40f, capPaint)

        val heroWatchText = if (summary.totalMinutes >= 120L) summary.formattedTotalTime() else "${intFmt.format(summary.totalMinutes)} mins"
        val bigStatPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = if (isStory) 76f else 66f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            color = accentColor
        }
        canvas.drawText(ellipsizeText(heroWatchText, bigStatPaint, contentRight - rightX), rightX, y + 122f, bigStatPaint)

        val hrsText = String.format(Locale.US, "%.1f hrs all-time", summary.totalWatchSeconds / 3600.0)
        val subStatPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = 29f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            color = textPrimary
        }
        canvas.drawText(hrsText, rightX, y + 174f, subStatPaint)

        val bestDayPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = 23f
            color = textMuted
        }
        canvas.drawText("Best day: ${summary.formattedBestDayHoursAndMinutes()}", rightX, y + 216f, bestDayPaint)

        // Band 4: Progress Bar + Remaining Points Label
        y += splitHeight + 18f
        val nextTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = 24f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            color = if (summary.nextRank == null) accentColor else textMuted
            textAlign = Paint.Align.RIGHT
        }
        val nextTargetStr = summary.nextRank?.let { next ->
            val rem = (next.minScore - summary.points).coerceAtLeast(1)
            "${intFmt.format(rem)} pts to ${next.displayName}"
        } ?: "Top rank reached"
        val targetWidth = nextTextPaint.measureText(nextTargetStr)
        val barWidth = (contentWidth - targetWidth - 28f).coerceAtLeast(contentWidth * 0.44f)
        val barRect = RectF(contentLeft, y, contentLeft + barWidth, y + 18f)
        paint.color = barTrackColor
        canvas.drawRoundRect(barRect, 9f, 9f, paint)
        val frac = (if (summary.nextRank == null) 1f else summary.rankProgress).coerceIn(0f, 1f)
        val fillW = max(18f, barWidth * frac)
        paint.color = barFillColor
        canvas.drawRoundRect(RectF(barRect.left, barRect.top, barRect.left + fillW, barRect.bottom), 9f, 9f, paint)
        canvas.drawText(nextTargetStr, contentRight, barRect.bottom + 1f, nextTextPaint)

        // Band 5: Hairline Divider + 3-Stat Row (Watch | Streak | Videos)
        y = barRect.bottom + 32f
        paint.color = dividerColor
        canvas.drawLine(contentLeft, y, contentRight, y, paint)
        y += 22f

        val statPairs = buildStatPairs(summary, config)
        val colW = contentWidth / 3f
        val statValPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = 42f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            color = textPrimary
        }
        val statLblPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = 22f
            color = textMuted
        }
        statPairs.forEachIndexed { idx, (label, value) ->
            val sx = contentLeft + colW * idx
            if (idx > 0) {
                paint.color = dividerColor
                canvas.drawLine(sx - 12f, y + 8f, sx - 12f, y + 76f, paint)
            }
            canvas.drawText(ellipsizeText(value, statValPaint, colW - 24f), sx, y + 46f, statValPaint)
            canvas.drawText(label, sx, y + 80f, statLblPaint)
        }

        // Band 6: 34x7 Watch Activity Heatmap inside remaining space of main card
        if (config.showHeatmap && heatmapGrid != null) {
            y += 108f
            paint.color = dividerColor
            canvas.drawLine(contentLeft, y, contentRight, y, paint)
            y += 30f

            val hmTitlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                textSize = 23f
                color = textMuted
            }
            val weeksCount = heatmapGrid.columns.size.coerceAtLeast(1)
            canvas.drawText("Watch activity ($weeksCount weeks)", contentLeft, y, hmTitlePaint)

            val hmTodayPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                textSize = 23f
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
                color = accentColor
                textAlign = Paint.Align.RIGHT
            }
            canvas.drawText("Today: ${summary.todayMinutes}m", contentRight, y, hmTodayPaint)

            val hmTop = y + 18f
            val hmAvailH = (cardRect.bottom - innerPad - hmTop).coerceAtLeast(80f)
            drawHeatmapMatrix(
                canvas = canvas,
                grid = heatmapGrid,
                left = contentLeft,
                top = hmTop,
                width = contentWidth,
                maxHeight = hmAvailH,
                rankPal = rankPal
            )
        }

        // Band 7: Separate Footer Block with QR (App Link Only), "Get Y Play", "Tier #n Rank · Offline stats"
        val footerRect = RectF(outerPad, footerTop, w - outerPad, footerBottom)
        paint.color = footerBg
        canvas.drawRoundRect(footerRect, 36f, 36f, paint)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 2f
        paint.color = cardBorderColor
        canvas.drawRoundRect(footerRect, 36f, 36f, paint)
        paint.style = Paint.Style.FILL

        val qrSize = 148f
        val qrLeft = footerRect.left + 26f
        val qrTop = footerRect.centerY() - qrSize / 2f
        val qrBg = RectF(qrLeft, qrTop, qrLeft + qrSize, qrTop + qrSize)
        paint.color = Color.WHITE
        canvas.drawRoundRect(qrBg, 22f, 22f, paint)
        val qrBitmap = XiTrueQrCodec.buildPublicShareQrBitmap(
            url = XiTrueSharePictureRenderer.GET_YPLAY_URL,
            sizePx = qrSize.toInt().coerceAtLeast(180)
        )
        if (qrBitmap != null) {
            val qrPad = 10f
            canvas.drawBitmap(qrBitmap, null, RectF(qrLeft + qrPad, qrTop + qrPad, qrLeft + qrSize - qrPad, qrTop + qrSize - qrPad), paint)
            qrBitmap.recycle()
        }

        val fTextX = qrLeft + qrSize + 28f
        val fTitlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = 35f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            color = textPrimary
        }
        canvas.drawText("Get AUNIX", fTextX, footerRect.top + 74f, fTitlePaint)

        val fSubPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = 24f
            color = textMuted
        }
        canvas.drawText("Scan QR to open GitHub Releases", fTextX, footerRect.top + 114f, fSubPaint)

        val fTierPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = 23f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            color = accentColor
        }
        canvas.drawText(
            "Tier #${activeRank.ordinal + 1} ${activeRank.displayName} · Offline stats",
            fTextX,
            footerRect.top + 154f,
            fTierPaint
        )

        return out
    }

    private fun drawHeatmapMatrix(
        canvas: Canvas,
        grid: XiTrueEngine.XtHeatmapGrid,
        left: Float,
        top: Float,
        width: Float,
        maxHeight: Float,
        rankPal: com.yplay.player.ui.components.XiTrueRankVisualPalette
    ) {
        val cols = grid.columns
        if (cols.isEmpty()) return
        val colCount = cols.size
        val rowCount = 7
        val gap = 6f
        val cellByW = (width - gap * (colCount - 1)) / colCount.toFloat()
        val cellByH = (maxHeight - gap * (rowCount - 1)) / rowCount.toFloat()
        val cell = min(cellByW, cellByH).coerceAtLeast(8f)
        val totalW = colCount * cell + (colCount - 1) * gap
        val ox = left + max(0f, (width - totalW) * 0.5f)
        val corner = cell * 0.28f

        val pEmpty = rankPal.heatEmpty.toArgb()
        val p1 = rankPal.heatLevel1.toArgb()
        val p2 = rankPal.heatLevel2.toArgb()
        val p3 = rankPal.heatLevel3.toArgb()
        val p4 = rankPal.heatLevel4.toArgb()
        val todayCol = rankPal.todayRing.toArgb()

        val cellPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = max(2.2f, cell * 0.14f)
            color = todayCol
        }

        for (c in 0 until colCount) {
            val col = cols[c]
            val x = ox + c * (cell + gap)
            for (r in 0 until min(rowCount, col.size)) {
                val item = col[r]
                val y = top + r * (cell + gap)
                cellPaint.color = when (item.level) {
                    4 -> p4
                    3 -> p3
                    2 -> p2
                    1 -> p1
                    else -> pEmpty
                }
                canvas.drawRoundRect(RectF(x, y, x + cell, y + cell), corner, corner, cellPaint)
                if (item.isToday) {
                    canvas.drawRoundRect(RectF(x - 1f, y - 1f, x + cell + 1f, y + cell + 1f), corner, corner, ringPaint)
                }
            }
        }
    }

    private fun drawFallbackBadgeDisc(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        r: Float,
        mainColor: Int,
        darkColor: Int
    ) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.shader = LinearGradient(cx, cy - r, cx, cy + r, mainColor, darkColor, Shader.TileMode.CLAMP)
        canvas.drawCircle(cx, cy, r * 0.92f, p)
        p.shader = null
    }

    private fun drawAvatarSquare(
        canvas: Canvas,
        left: Float,
        top: Float,
        size: Float,
        cornerRadius: Float,
        name: String,
        avatarBitmap: Bitmap?,
        accentColor: Int,
        bgColor: Int,
        textColor: Int
    ) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        val rect = RectF(left, top, left + size, top + size)
        if (avatarBitmap != null) {
            val sz = size.toInt().coerceAtLeast(1)
            val crop = Bitmap.createBitmap(sz, sz, Bitmap.Config.ARGB_8888)
            val cc = Canvas(crop)
            val clipPaint = Paint(Paint.ANTI_ALIAS_FLAG)
            cc.drawRoundRect(RectF(0f, 0f, sz.toFloat(), sz.toFloat()), cornerRadius, cornerRadius, clipPaint)
            clipPaint.xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_IN)
            val scale = max(sz.toFloat() / avatarBitmap.width, sz.toFloat() / avatarBitmap.height)
            val sw = avatarBitmap.width * scale
            val sh = avatarBitmap.height * scale
            val dx = (sz - sw) / 2f
            val dy = (sz - sh) / 2f
            cc.drawBitmap(avatarBitmap, null, RectF(dx, dy, dx + sw, dy + sh), clipPaint)
            canvas.drawBitmap(crop, left, top, paint)
            crop.recycle()
        } else {
            paint.color = bgColor
            canvas.drawRoundRect(rect, cornerRadius, cornerRadius, paint)
            val initials = name.trim().split(" ").filter { it.isNotBlank() }.take(2)
                .joinToString("") { it.first().uppercaseChar().toString() }.ifBlank { "AU" }
            val tp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                textSize = size * 0.36f
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
                color = textColor
                textAlign = Paint.Align.CENTER
            }
            val bounds = Rect()
            tp.getTextBounds(initials, 0, initials.length, bounds)
            canvas.drawText(initials, rect.centerX(), rect.centerY() - bounds.exactCenterY(), tp)
        }
        val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 3f
            color = accentColor
        }
        canvas.drawRoundRect(
            RectF(rect.left + 1.5f, rect.top + 1.5f, rect.right - 1.5f, rect.bottom - 1.5f),
            cornerRadius,
            cornerRadius,
            ring
        )
    }

    private fun ellipsizeText(text: String, paint: Paint, maxWidthPx: Float): String {
        if (paint.measureText(text) <= maxWidthPx) return text
        val ell = "…"
        var end = text.length
        while (end > 1 && paint.measureText(text.substring(0, end) + ell) > maxWidthPx) {
            end--
        }
        return text.substring(0, end).trimEnd() + ell
    }

    fun decodeAvatarForCard(path: String): Bitmap? {
        if (path.isBlank()) return null
        val file = File(path)
        if (!file.exists()) return null
        val opts = BitmapFactory.Options().apply { inSampleSize = 1 }
        return runCatching { BitmapFactory.decodeFile(file.absolutePath, opts) }.getOrNull()
    }

    fun writePngToShareCache(context: Context, bmp: Bitmap): File {
        val dir = File(context.cacheDir, "xitrue_share").apply { mkdirs() }
        val file = File(dir, "aunix_xitrue_${System.currentTimeMillis()}.png")
        FileOutputStream(file).use { out ->
            bmp.compress(Bitmap.CompressFormat.PNG, 100, out)
            out.flush()
        }
        return file
    }
}
