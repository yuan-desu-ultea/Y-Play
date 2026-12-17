package com.yplay.player.xitrue

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.CornerPathEffect
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import com.yplay.player.data.XiTrueEngine
import com.yplay.player.data.XiTrueSummary
import java.io.File
import java.io.FileOutputStream
import java.text.NumberFormat
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

enum class ShareAspectFormat(val label: String, val widthPx: Int, val heightPx: Int) {
    STORY_9_16("Story 9:16", 1080, 1920),
    FEED_4_5("Feed 4:5", 1080, 1350)
}

enum class ShareStatOption(val label: String) {
    WATCH("Watch"),
    STREAK("Streak"),
    PLAYS("Plays"),
    AUDIO_PCT("Audio %"),
    SCORE("XT Score"),
    BEST_DAY("Best day")
}

data class XiTrueShareConfig(
    val aspect: ShareAspectFormat = ShareAspectFormat.STORY_9_16,
    val showDisplayName: Boolean = true,
    val selectedStats: List<ShareStatOption> = listOf(
        ShareStatOption.WATCH,
        ShareStatOption.STREAK,
        ShareStatOption.PLAYS
    ),
    val skinId: String = "obsidian_holo",
    val memberSinceLabel: String = "Dec 2026",
    val profileHandle: String = "",
    val isLightTheme: Boolean = false
) {
    fun normalizedStats(): List<ShareStatOption> =
        selectedStats.distinct().take(MAX_SHARED_STATS)

    companion object {
        const val MAX_SHARED_STATS = 3
    }
}

/**
 * Pure offline PNG renderer for Story (1080x1920) & Feed (1080x1350) XiTrue Cards (Dark & Light).
 * - Enforces safe margins (104px sides, centered vertically).
 * - Renders User Avatar, 7 rounded 3D Material Tier Badges (Wood -> Silver -> Gold -> Platinum -> Diamond -> Ruby -> Purple Ruby),
 *   top-right corner radial-gradient dot matrix (brighter up-right, fading lighter inward),
 *   diagonal surface shine smear, thinner hairline borders, and ZERO neon outer glow.
 * - QR encodes ONLY the public GitHub Releases URL; permanent device ID stays private.
 */
object XiTrueSharePictureRenderer {

    const val GET_YPLAY_URL = "https://github.com/yuan-desu-ultea/Y-Play/releases?utm_source=xt_card"

    fun buildStatPairs(summary: XiTrueSummary, config: XiTrueShareConfig): List<Pair<String, String>> {
        return config.normalizedStats().map { opt ->
            when (opt) {
                ShareStatOption.WATCH -> "Watch" to summary.formattedHoursDecimal()
                ShareStatOption.STREAK -> "Streak" to "${summary.streakDays}d"
                ShareStatOption.PLAYS -> "Plays" to "${summary.playsCount}"
                ShareStatOption.AUDIO_PCT -> "Audio mode" to "${summary.audioSharePct}%"
                ShareStatOption.SCORE -> "Rank XT" to "${summary.rankScore} XT"
                ShareStatOption.BEST_DAY -> "Best day" to "${summary.bestDayMinutes}m"
            }
        }
    }

    fun renderBitmap(
        summary: XiTrueSummary,
        displayName: String,
        config: XiTrueShareConfig,
        qrBitmapOverride: Bitmap? = null,
        avatarBitmap: Bitmap? = null
    ): Bitmap {
        val w = config.aspect.widthPx
        val h = config.aspect.heightPx
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val isStory = config.aspect == ShareAspectFormat.STORY_9_16
        val light = config.isLightTheme
        val intFmt = NumberFormat.getIntegerInstance(Locale.US)

        // 1. Matte backdrop (clean AMOLED Dark or Porcelain Light — ZERO neon glow blobs)
        canvas.drawColor(if (light) Color.parseColor("#F3F5F8") else Color.parseColor("#040406"))

        // 2. Safe margins (104px sides; centered safely away from Story/Feed overlays)
        val cardMarginX = 104f
        val cardW = w - cardMarginX * 2f
        val cardH = if (isStory) 852f else 718f
        val footerTileH = if (isStory) 198f else 182f
        val headerH = if (isStory) 98f else 82f
        val blockGap = if (isStory) 38f else 28f
        val totalContentH = headerH + cardH + blockGap + footerTileH
        val startY = ((h - totalContentH) * 0.5f).coerceAtLeast(if (isStory) 240f else 108f)

        val inkPrimary = if (light) Color.parseColor("#111318") else Color.WHITE
        val inkSecondary = if (light) Color.parseColor("#545B6B") else Color.parseColor("#A8AEBB")
        val inkMuted = if (light) Color.parseColor("#6B7280") else Color.parseColor("#B5BBC9")
        val accentHex = if (light) Color.parseColor("#C61826") else Color.parseColor("#FB5468")
        val hairlineColor = if (light) Color.argb(26, 17, 19, 24) else Color.argb(28, 255, 255, 255)

        // Top subtle Y PLAY badge inside safe zone
        val wordPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = inkPrimary
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textSize = 42f
        }
        val redBold = Paint(wordPaint).apply { color = Color.parseColor("#C61826") }
        val yWidth = redBold.measureText("Y ")
        val playWidth = wordPaint.measureText("PLAY")
        val brandX = (w - (yWidth + playWidth)) * 0.5f
        canvas.drawText("Y", brandX, startY + 20f, redBold)
        canvas.drawText("PLAY", brandX + yWidth, startY + 20f, wordPaint)

        val mutedSubHead = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = inkSecondary
            textSize = 24f
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText("XiTrue Milestone Card", w * 0.5f, startY + 60f, mutedSubHead)

        // 3. Bento Card container (clean rounded corners, thinner outline, top-right corner dot matrix, diagonal shine smear)
        val cardTop = startY + headerH
        val cardRect = RectF(cardMarginX, cardTop, cardMarginX + cardW, cardTop + cardH)
        val cardRadius = 52f
        val (gradStart, gradEnd) = when (config.skinId) {
            "carmine_foil" -> if (light) Color.parseColor("#F5F7FB") to Color.parseColor("#E9EDF5") else Color.parseColor("#1D2028") to Color.parseColor("#0D0F14")
            "crimson_mesh" -> if (light) Color.parseColor("#FEF8E8") to Color.parseColor("#F5E8C8") else Color.parseColor("#271D0E") to Color.parseColor("#100C07")
            "noir_line" -> if (light) Color.parseColor("#F7F9FC") to Color.parseColor("#EAEFF7") else Color.parseColor("#1B1F28") to Color.parseColor("#0D0F14")
            "royal_sigil" -> if (light) Color.parseColor("#F2FAFF") to Color.parseColor("#E1F2FC") else Color.parseColor("#111F2B") to Color.parseColor("#090E15")
            "ruby_core" -> if (light) Color.parseColor("#FFF5F6") to Color.parseColor("#FCE6EA") else Color.parseColor("#2A0B11") to Color.parseColor("#0F080A")
            "purple_ruby" -> if (light) Color.parseColor("#FBF4FF") to Color.parseColor("#F1E4FC") else Color.parseColor("#240D2E") to Color.parseColor("#0D0812")
            else -> if (light) Color.parseColor("#FFFFFF") to Color.parseColor("#F2EEEA") else Color.parseColor("#171210") to Color.parseColor("#0C0A09")
        }
        canvas.drawRoundRect(
            cardRect,
            cardRadius,
            cardRadius,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(
                    cardRect.left,
                    cardRect.top,
                    cardRect.right,
                    cardRect.bottom,
                    gradStart,
                    gradEnd,
                    Shader.TileMode.CLAMP
                )
            }
        )

        // Clipped surface effects strictly inside card bounds (NO external glow!)
        canvas.save()
        val clipPath = Path().apply { addRoundRect(cardRect, cardRadius, cardRadius, Path.Direction.CW) }
        canvas.clipPath(clipPath)

        // Diagonal specular shine smear across card surface
        canvas.drawRect(
            cardRect,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(
                    cardRect.left + cardW * 0.14f,
                    cardRect.top,
                    cardRect.left + cardW * 0.64f,
                    cardRect.bottom,
                    intArrayOf(
                        Color.TRANSPARENT,
                        Color.argb(if (light) 110 else 16, 255, 255, 255),
                        Color.argb(if (light) 170 else 28, 255, 255, 255),
                        Color.argb(if (light) 110 else 16, 255, 255, 255),
                        Color.TRANSPARENT
                    ),
                    floatArrayOf(0.24f, 0.42f, 0.50f, 0.58f, 0.76f),
                    Shader.TileMode.CLAMP
                )
            }
        )

        // Upper-right-only radial gradient dot matrix (brighter up-right, fading lighter inward)
        drawTopRightRadialDots(canvas = canvas, rect = cardRect, isLight = light)
        canvas.restore()

        // Thinner crisp hairline outline around card (1.5px vs previous 2.5px)
        canvas.drawRoundRect(
            cardRect,
            cardRadius,
            cardRadius,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 1.5f
                color = if (light) Color.argb(38, 17, 19, 24) else Color.argb(66, 255, 255, 255)
            }
        )

        // 4. Inside Card Header: User Avatar + Name (+ optional handle) + Tier Badge pill
        val pad = 54f
        val avatarSize = if (isStory) 92f else 84f
        val avatarCx = cardRect.left + pad + avatarSize * 0.5f
        val avatarCy = cardRect.top + pad + avatarSize * 0.5f
        val resolvedName = if (config.showDisplayName && displayName.isNotBlank()) displayName.trim() else "Y Play Member"
        drawCardAvatar(
            canvas = canvas,
            cx = avatarCx,
            cy = avatarCy,
            radius = avatarSize * 0.5f,
            displayName = resolvedName,
            avatarBitmap = if (config.showDisplayName) avatarBitmap else null,
            isLight = light
        )

        val tierPillText = "Tier #${summary.rank.ordinal + 1} · ${summary.rank.displayName}"
        val tierPillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = accentHex
            textSize = 23f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val pillW = tierPillPaint.measureText(tierPillText) + 38f
        val pillH = 46f
        val pillRect = RectF(cardRect.right - pad - pillW, cardRect.top + pad, cardRect.right - pad, cardRect.top + pad + pillH)
        canvas.drawRoundRect(
            pillRect,
            pillH * 0.5f,
            pillH * 0.5f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = if (light) Color.argb(26, 198, 24, 38) else Color.parseColor("#25090E")
            }
        )
        canvas.drawRoundRect(
            pillRect,
            pillH * 0.5f,
            pillH * 0.5f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 1.4f
                color = if (light) Color.argb(72, 198, 24, 38) else Color.argb(120, 198, 24, 38)
            }
        )
        canvas.drawText(tierPillText, pillRect.left + 19f, pillRect.centerY() + 8f, tierPillPaint)

        val nameX = cardRect.left + pad + avatarSize + 22f
        val namePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = inkPrimary
            textSize = if (isStory) 35f else 33f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val maxNameW = (pillRect.left - nameX - 18f).coerceAtLeast(150f)
        val trimmedName = ellipsizeToWidth(resolvedName, namePaint, maxNameW)
        canvas.drawText(trimmedName, nameX, avatarCy - 6f, namePaint)

        val cleanHandle = config.profileHandle.trim()
        val subLine = buildString {
            if (config.showDisplayName && cleanHandle.isNotBlank()) {
                append(cleanHandle)
                append(" · ")
            }
            append("Since ")
            append(config.memberSinceLabel)
        }
        val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = inkSecondary
            textSize = 21f
        }
        canvas.drawText(ellipsizeToWidth(subLine, subPaint, maxNameW), nameX, avatarCy + 28f, subPaint)

        val xtScoreRight = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = inkSecondary
            textSize = 22f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.RIGHT
        }
        canvas.drawText("${summary.rankScore} XT", cardRect.right - pad, pillRect.bottom + 30f, xtScoreRight)

        // Top section divider
        val topSepY = cardRect.top + pad + avatarSize + (if (isStory) 34f else 26f)
        val hairlinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = hairlineColor
            strokeWidth = 1.5f
        }
        canvas.drawLine(cardRect.left + pad, topSepY, cardRect.right - pad, topSepY, hairlinePaint)

        // 5. Split Dashboard Zone: Clean 3D Tier Badge + Streak | Highest Time Watched (mins & hrs) + Best day
        val innerW = cardW - pad * 2f
        val splitTop = topSepY + (if (isStory) 30f else 22f)
        val splitBottom = cardRect.bottom - pad - (if (isStory) 212f else 182f)
        val splitCenterY = (splitTop + splitBottom) * 0.5f

        val leftColCenterX = cardRect.left + pad + innerW * 0.165f
        val dividerX = cardRect.left + pad + innerW * 0.34f
        drawTierBadge3D(
            canvas = canvas,
            cx = leftColCenterX,
            cy = splitCenterY - 40f,
            radius = if (isStory) 62f else 54f,
            tierOrdinal = summary.rank.ordinal,
            isLight = light
        )

        val streakPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = inkPrimary
            textSize = 27f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText("${summary.streakDays}d streak", leftColCenterX, splitCenterY + 50f, streakPaint)

        val achievements = XiTrueEngine.computeAchievements(summary)
        val unlockedCount = achievements.count { it.unlocked }
        val badgeSubPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = accentHex
            textSize = 21f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText("$unlockedCount / ${achievements.size} badges", leftColCenterX, splitCenterY + 84f, badgeSubPaint)

        canvas.drawLine(dividerX, splitTop + 8f, dividerX, splitBottom - 8f, hairlinePaint)

        val rightColX = dividerX + 38f
        val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = inkSecondary
            textSize = 23f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        canvas.drawText("Highest time watched", rightColX, splitCenterY - 60f, labelPaint)

        val bigMinsPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = accentHex
            textSize = if (isStory) 62f else 56f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        canvas.drawText("${intFmt.format(summary.totalMinutes)} mins", rightColX, splitCenterY + 6f, bigMinsPaint)

        val hrsText = String.format(Locale.US, "%.1f hrs all-time", summary.totalSeconds / 3600.0)
        val hrsPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = inkPrimary
            textSize = if (isStory) 30f else 28f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        canvas.drawText(hrsText, rightColX, splitCenterY + 48f, hrsPaint)

        val bestDayPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = inkMuted
            textSize = 22f
        }
        canvas.drawText(
            "Best day: ${summary.formattedBestDayHoursAndMinutes()}",
            rightColX,
            splitCenterY + 84f,
            bestDayPaint
        )

        // 6. Shorter Inset Tier Progress Bar Row
        val barTopY = splitBottom + (if (isStory) 24f else 16f)
        val barW = innerW * 0.52f
        val barH = 14f
        val barRect = RectF(cardRect.left + pad, barTopY, cardRect.left + pad + barW, barTopY + barH)
        canvas.drawRoundRect(
            barRect,
            barH * 0.5f,
            barH * 0.5f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = if (light) Color.argb(30, 17, 19, 24) else Color.argb(36, 255, 255, 255)
            }
        )
        val frac = (if (summary.nextRank == null) 1f else summary.rankProgressFraction).coerceIn(0.06f, 1f)
        val fillRect = RectF(barRect.left, barRect.top, barRect.left + barW * frac, barRect.bottom)
        canvas.drawRoundRect(
            fillRect,
            barH * 0.5f,
            barH * 0.5f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply { color = accentHex }
        )

        val nextTargetText = summary.nextRank?.let {
            val rem = (it.minScore - summary.rankScore).coerceAtLeast(1)
            "$rem XT to Tier #${it.ordinal + 1}"
        } ?: "Purple Ruby unlocked"
        val targetPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = accentHex
            textSize = 22f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.RIGHT
        }
        canvas.drawText(nextTargetText, cardRect.right - pad, barRect.centerY() + 8f, targetPaint)

        // 7. Bottom Stats Divider + Customizable 3-Stat Strip
        val statsDivY = barRect.bottom + (if (isStory) 30f else 22f)
        canvas.drawLine(cardRect.left + pad, statsDivY, cardRect.right - pad, statsDivY, hairlinePaint)

        val stats = buildStatPairs(summary, config)
        if (stats.isNotEmpty()) {
            val valPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = inkPrimary
                textSize = if (isStory) 36f else 33f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val keyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = inkSecondary
                textSize = 21f
            }
            val colW = innerW / stats.size.toFloat()
            val statsY = cardRect.bottom - pad
            stats.forEachIndexed { idx, (k, v) ->
                val sx = cardRect.left + pad + idx * colW
                canvas.drawText(v, sx, statsY - 28f, valPaint)
                canvas.drawText(k, sx, statsY + 4f, keyPaint)
            }
        }

        // 8. Footer QR Card ("Get Y Play") encoding ONLY public GitHub Releases URL
        val footerTop = cardRect.bottom + blockGap
        val footerRect = RectF(cardMarginX, footerTop, cardMarginX + cardW, footerTop + footerTileH)
        canvas.drawRoundRect(
            footerRect,
            34f,
            34f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = if (light) Color.WHITE else Color.parseColor("#0E0E12")
            }
        )
        canvas.drawRoundRect(
            footerRect,
            34f,
            34f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 1.5f
                color = if (light) Color.argb(38, 17, 19, 24) else Color.argb(42, 255, 255, 255)
            }
        )

        val qrSize = (footerTileH - 40f).toInt().coerceAtLeast(132)
        val qrBmp = qrBitmapOverride ?: XiTrueQrCodec.buildPublicShareQrBitmap(GET_YPLAY_URL, qrSize)
        val tilePad = 20f
        val qrTileRect = RectF(
            footerRect.left + tilePad,
            footerRect.top + tilePad,
            footerRect.left + tilePad + qrSize,
            footerRect.top + tilePad + qrSize
        )
        canvas.drawRoundRect(
            qrTileRect,
            24f,
            24f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
        )
        if (light) {
            canvas.drawRoundRect(
                qrTileRect,
                24f,
                24f,
                Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE
                    strokeWidth = 1.5f
                    color = Color.argb(32, 17, 19, 24)
                }
            )
        }
        if (qrBmp != null) {
            val inset = 8f
            val dst = RectF(
                qrTileRect.left + inset,
                qrTileRect.top + inset,
                qrTileRect.right - inset,
                qrTileRect.bottom - inset
            )
            canvas.drawBitmap(qrBmp, null, dst, Paint(Paint.FILTER_BITMAP_FLAG))
        }

        val textStartX = qrTileRect.right + 28f
        val qrHeadPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = inkPrimary
            textSize = 34f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val qrSubPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = inkSecondary
            textSize = 22f
        }
        val qrAccentPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = accentHex
            textSize = 21f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        canvas.drawText("Get Y Play", textStartX, footerRect.centerY() - 20f, qrHeadPaint)
        canvas.drawText("Scan QR to open GitHub Releases", textStartX, footerRect.centerY() + 16f, qrSubPaint)
        canvas.drawText("Tier #${summary.rank.ordinal + 1} ${summary.rank.displayName} · Offline stats", textStartX, footerRect.centerY() + 52f, qrAccentPaint)

        return bmp
    }

    /**
     * Radial-gradient dot matrix anchored strictly in the upper-right corner:
     * denser & higher contrast up-right, progressively lighter inward, zero neon glow.
     */
    private fun drawTopRightRadialDots(
        canvas: Canvas,
        rect: RectF,
        isLight: Boolean
    ) {
        val step = 24f
        val cx = rect.right - 18f
        val cy = rect.top + 18f
        val cornerRad = minOf(rect.width(), rect.height()) * 0.56f

        val tierHigh = ArrayList<Float>(120)
        val tierMid = ArrayList<Float>(160)
        val tierLow = ArrayList<Float>(200)
        val tierEdge = ArrayList<Float>(240)

        var y = rect.top + 16f
        while (y < rect.bottom - 16f) {
            var x = rect.left + 16f
            while (x < rect.right - 14f) {
                val t = (hypot(x - cx, y - cy) / cornerRad).coerceAtLeast(0f)
                if (t < 1f) {
                    when {
                        t < 0.25f -> { tierHigh += x; tierHigh += y }
                        t < 0.50f -> { tierMid += x; tierMid += y }
                        t < 0.76f -> { tierLow += x; tierLow += y }
                        else -> { tierEdge += x; tierEdge += y }
                    }
                }
                x += step
            }
            y += step
        }

        val edgeCol = if (isLight) Color.argb(18, 17, 19, 24) else Color.argb(18, 255, 255, 255)
        val lowCol = if (isLight) Color.argb(42, 198, 24, 38) else Color.argb(42, 255, 138, 146)
        val midCol = if (isLight) Color.argb(78, 198, 24, 38) else Color.argb(82, 251, 84, 104)
        val highCol = if (isLight) Color.argb(122, 198, 24, 38) else Color.argb(136, 255, 180, 188)

        if (tierEdge.isNotEmpty()) {
            canvas.drawPoints(tierEdge.toFloatArray(), Paint(Paint.ANTI_ALIAS_FLAG).apply { color = edgeCol; strokeWidth = 2.8f; strokeCap = Paint.Cap.ROUND })
        }
        if (tierLow.isNotEmpty()) {
            canvas.drawPoints(tierLow.toFloatArray(), Paint(Paint.ANTI_ALIAS_FLAG).apply { color = lowCol; strokeWidth = 3.4f; strokeCap = Paint.Cap.ROUND })
        }
        if (tierMid.isNotEmpty()) {
            canvas.drawPoints(tierMid.toFloatArray(), Paint(Paint.ANTI_ALIAS_FLAG).apply { color = midCol; strokeWidth = 4.2f; strokeCap = Paint.Cap.ROUND })
        }
        if (tierHigh.isNotEmpty()) {
            canvas.drawPoints(tierHigh.toFloatArray(), Paint(Paint.ANTI_ALIAS_FLAG).apply { color = highCol; strokeWidth = 4.8f; strokeCap = Paint.Cap.ROUND })
        }
    }

    private fun drawCardAvatar(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        radius: Float,
        displayName: String,
        avatarBitmap: Bitmap?,
        isLight: Boolean
    ) {
        if (avatarBitmap != null && avatarBitmap.width > 0 && avatarBitmap.height > 0) {
            val shader = BitmapShader(avatarBitmap, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
            val matrix = Matrix()
            val scale = maxOf(
                (radius * 2f) / avatarBitmap.width.toFloat(),
                (radius * 2f) / avatarBitmap.height.toFloat()
            )
            val dx = cx - (avatarBitmap.width * scale) * 0.5f
            val dy = cy - (avatarBitmap.height * scale) * 0.5f
            matrix.setScale(scale, scale)
            matrix.postTranslate(dx, dy)
            shader.setLocalMatrix(matrix)
            canvas.drawCircle(cx, cy, radius, Paint(Paint.ANTI_ALIAS_FLAG).apply { this.shader = shader })
        } else {
            canvas.drawCircle(
                cx,
                cy,
                radius,
                Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = LinearGradient(
                        cx - radius,
                        cy - radius,
                        cx + radius,
                        cy + radius,
                        if (isLight) Color.parseColor("#FCE4E7") else Color.parseColor("#3A0A14"),
                        if (isLight) Color.parseColor("#F5CDD3") else Color.parseColor("#14151B"),
                        Shader.TileMode.CLAMP
                    )
                }
            )
            val initials = displayName.trim().split(' ').filter { it.isNotBlank() }.take(2)
                .joinToString("") { it.first().uppercaseChar().toString() }
                .ifBlank { "YP" }
            val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = if (isLight) Color.parseColor("#A41320") else Color.parseColor("#FF8A92")
                textSize = radius * 0.72f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                textAlign = Paint.Align.CENTER
            }
            val fm = textPaint.fontMetrics
            val baseline = cy - (fm.ascent + fm.descent) * 0.5f
            canvas.drawText(initials, cx, baseline, textPaint)
        }
        canvas.drawCircle(
            cx,
            cy,
            radius,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 2f
                color = if (isLight) Color.argb(95, 198, 24, 38) else Color.argb(120, 198, 24, 38)
            }
        )
    }

    /**
     * Clean rounded 3D Material Badge for PNG export (matches UiChromeIcons.TierBadgeIcon):
     * Wood, Silver, Gold, Platinum, Diamond, Ruby, Purple Ruby with thinner outline,
     * split 3D facet depth, and diagonal surface shine smear (zero outer glow).
     */
    private fun drawTierBadge3D(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        radius: Float,
        tierOrdinal: Int,
        isLight: Boolean
    ) {
        val tier = tierOrdinal.coerceIn(0, 6)
        val (topCol, midCol, botCol, lineCol) = when (tier) {
            0 -> listOf("#C48C5E", "#8D5732", "#543018", if (isLight) "#6B3E20" else "#D9A77C")
            1 -> listOf("#F7F9FC", "#BAC4D4", "#727F94", if (isLight) "#667388" else "#E6ECF5")
            2 -> listOf("#FFF0A6", "#E2AD32", "#966312", if (isLight) "#8A590C" else "#FFDE73")
            3 -> listOf("#FFFFFF", "#CFD9E8", "#7C8CA4", if (isLight) "#66768E" else "#ECF2FA")
            4 -> listOf("#F6FCFF", "#AADDF7", "#5192BA", if (isLight) "#3E7CA4" else "#CBEFFF")
            5 -> listOf("#FF7A88", "#C61826", "#6E0A14", if (isLight) "#8F111E" else "#FF9CA6")
            else -> listOf("#ECAAFF", "#952BC9", "#4B0E6D", if (isLight) "#681994" else "#F0BEFF")
        }.map { Color.parseColor(it) }

        val s = radius / 12f
        val left = cx - 12f * s
        val top = cy - 12f * s
        val cornerFx = CornerPathEffect(1.8f * s)

        val outerPath = Path().apply {
            when (tier) {
                0 -> {
                    moveTo(left + 12f * s, top + 2.6f * s)
                    cubicTo(left + 15.6f * s, top + 2.6f * s, left + 19.6f * s, top + 4.4f * s, left + 19.6f * s, top + 7.6f * s)
                    lineTo(left + 18.6f * s, top + 14.4f * s)
                    cubicTo(left + 18.0f * s, top + 17.8f * s, left + 14.8f * s, top + 21.0f * s, left + 12f * s, top + 21.4f * s)
                    cubicTo(left + 9.2f * s, top + 21.0f * s, left + 6.0f * s, top + 17.8f * s, left + 5.4f * s, top + 14.4f * s)
                    lineTo(left + 4.4f * s, top + 7.6f * s)
                    cubicTo(left + 4.4f * s, top + 4.4f * s, left + 8.4f * s, top + 2.6f * s, left + 12f * s, top + 2.6f * s)
                    close()
                }
                4 -> {
                    val pts = listOf(8.2f to 2.6f, 15.8f to 2.6f, 21.0f to 7.8f, 21.0f to 16.2f, 15.8f to 21.4f, 8.2f to 21.4f, 3.0f to 16.2f, 3.0f to 7.8f)
                    pts.forEachIndexed { i, (px, py) ->
                        if (i == 0) moveTo(left + px * s, top + py * s) else lineTo(left + px * s, top + py * s)
                    }
                    close()
                }
                6 -> {
                    val outerR = 10.2f * s
                    val innerR = 8.4f * s
                    for (i in 0 until 16) {
                        val a0 = -PI / 2.0 + i * (2.0 * PI / 16)
                        val r = if (i % 2 == 0) outerR else innerR
                        val px = cx + (r * cos(a0)).toFloat()
                        val py = cy + (r * sin(a0)).toFloat()
                        if (i == 0) moveTo(px, py) else lineTo(px, py)
                    }
                    close()
                }
                else -> {
                    val sides = when (tier) {
                        1 -> 5
                        2 -> 6
                        3 -> 8
                        else -> 6
                    }
                    val outerR = 9.8f * s
                    val rot = if (tier == 3) PI / 8.0 else 0.0
                    for (i in 0 until sides) {
                        val angle = -PI / 2.0 + rot + i * (2.0 * PI / sides)
                        val px = cx + (outerR * cos(angle)).toFloat()
                        val py = cy + (outerR * sin(angle)).toFloat()
                        if (i == 0) moveTo(px, py) else lineTo(px, py)
                    }
                    close()
                }
            }
        }

        val bounds = RectF(left, top, left + 24f * s, top + 24f * s)
        canvas.save()
        canvas.clipPath(outerPath)
        canvas.drawRect(
            bounds,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(
                    left + 2f * s,
                    top + 2f * s,
                    left + 22f * s,
                    top + 22f * s,
                    intArrayOf(topCol, midCol, botCol),
                    floatArrayOf(0f, 0.52f, 1f),
                    Shader.TileMode.CLAMP
                )
            }
        )
        // Right split-plane shadow for 3D depth
        canvas.drawRect(cx, top, left + 24f * s, top + 24f * s, Paint().apply { color = Color.argb(34, 0, 0, 0) })

        // Top-left inner specular highlight bevel
        canvas.drawPath(
            outerPath,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 0.72f * s
                pathEffect = cornerFx
                color = Color.argb(105, 255, 255, 255)
            }
        )

        // Diagonal glossy smear across badge surface
        canvas.drawRect(
            bounds,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(
                    left + 4f * s,
                    top,
                    left + 16f * s,
                    top + 24f * s,
                    intArrayOf(Color.TRANSPARENT, Color.argb(96, 255, 255, 255), Color.TRANSPARENT),
                    floatArrayOf(0.28f, 0.48f, 0.68f),
                    Shader.TileMode.CLAMP
                )
            }
        )

        val emblemColor = if (tier == 0) Color.parseColor("#E8BF96") else Color.WHITE
        if (tier == 1) {
            val barPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                strokeWidth = 1.65f * s
                strokeCap = Paint.Cap.ROUND
                color = Color.argb(230, 255, 255, 255)
            }
            canvas.drawLine(left + 9.1f * s, top + 10.6f * s, left + 9.1f * s, top + 14.2f * s, barPaint)
            canvas.drawLine(left + 12.0f * s, top + 8.2f * s, left + 12.0f * s, top + 15.8f * s, barPaint)
            canvas.drawLine(left + 14.9f * s, top + 10.6f * s, left + 14.9f * s, top + 14.2f * s, barPaint)
        } else {
            val centerEmblem = Path().apply {
                when (tier) {
                    0 -> {
                        moveTo(left + 12f * s, top + 7.6f * s)
                        cubicTo(left + 14.8f * s, top + 9.4f * s, left + 15.6f * s, top + 13.6f * s, left + 12f * s, top + 16.4f * s)
                        cubicTo(left + 8.4f * s, top + 13.6f * s, left + 9.2f * s, top + 9.4f * s, left + 12f * s, top + 7.6f * s)
                        close()
                    }
                    2 -> {
                        moveTo(left + 7.4f * s, top + 14.8f * s)
                        lineTo(left + 9.4f * s, top + 9.2f * s)
                        lineTo(left + 12.0f * s, top + 12.2f * s)
                        lineTo(left + 14.6f * s, top + 9.2f * s)
                        lineTo(left + 16.6f * s, top + 14.8f * s)
                        close()
                    }
                    3 -> {
                        moveTo(left + 12f * s, top + 7.0f * s)
                        lineTo(left + 16.4f * s, top + 9.6f * s)
                        lineTo(left + 15.6f * s, top + 14.8f * s)
                        lineTo(left + 12f * s, top + 17.2f * s)
                        lineTo(left + 8.4f * s, top + 14.8f * s)
                        lineTo(left + 7.6f * s, top + 9.6f * s)
                        close()
                    }
                    4 -> {
                        moveTo(left + 9.2f * s, top + 7.8f * s)
                        lineTo(left + 14.8f * s, top + 7.8f * s)
                        lineTo(left + 16.8f * s, top + 12.0f * s)
                        lineTo(left + 12.0f * s, top + 16.8f * s)
                        lineTo(left + 7.2f * s, top + 12.0f * s)
                        close()
                    }
                    else -> {
                        moveTo(left + 12f * s, top + 7.4f * s)
                        lineTo(left + 16.0f * s, top + 12.0f * s)
                        lineTo(left + 12f * s, top + 16.6f * s)
                        lineTo(left + 8.0f * s, top + 12.0f * s)
                        close()
                    }
                }
            }
            canvas.drawPath(
                centerEmblem,
                Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.argb(130, Color.red(topCol), Color.green(topCol), Color.blue(topCol))
                }
            )
            canvas.drawPath(
                centerEmblem,
                Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE
                    strokeWidth = 0.7f * s
                    strokeCap = Paint.Cap.ROUND
                    strokeJoin = Paint.Join.ROUND
                    pathEffect = CornerPathEffect(1.0f * s)
                    color = Color.argb(225, Color.red(emblemColor), Color.green(emblemColor), Color.blue(emblemColor))
                }
            )
        }
        canvas.restore()

        // Thinner crisp rounded outer rim hairline (no glow!)
        canvas.drawPath(
            outerPath,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 0.78f * s
                strokeCap = Paint.Cap.ROUND
                strokeJoin = Paint.Join.ROUND
                pathEffect = cornerFx
                color = Color.argb(198, Color.red(lineCol), Color.green(lineCol), Color.blue(lineCol))
            }
        )
    }

    private fun ellipsizeToWidth(text: String, paint: Paint, maxWidth: Float): String {
        if (paint.measureText(text) <= maxWidth) return text
        var end = text.length
        while (end > 1 && paint.measureText(text.substring(0, end) + "…") > maxWidth) {
            end--
        }
        return text.substring(0, end.coerceAtLeast(1)) + "…"
    }

    fun writePngToShareCache(context: Context, bitmap: Bitmap): File {
        val dir = File(context.cacheDir, "shared_media").apply { mkdirs() }
        val file = File(dir, "yplay_xt_card_${System.currentTimeMillis()}.png")
        FileOutputStream(file).use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        }
        return file
    }

    /** Decodes a bounded square-ish thumbnail for the PNG avatar badge without allocating full gallery resolution. */
    fun decodeAvatarForCard(avatarPath: String, targetPx: Int = 192): Bitmap? {
        if (avatarPath.isBlank()) return null
        return runCatching {
            val file = File(avatarPath)
            if (!file.exists()) return null
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.absolutePath, bounds)
            val minSide = minOf(bounds.outWidth, bounds.outHeight)
            var sample = 1
            if (minSide > targetPx) {
                while (minSide / (sample * 2) >= targetPx) {
                    sample *= 2
                }
            }
            val opts = BitmapFactory.Options().apply {
                inSampleSize = sample
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            BitmapFactory.decodeFile(file.absolutePath, opts)
        }.getOrNull()
    }
}
