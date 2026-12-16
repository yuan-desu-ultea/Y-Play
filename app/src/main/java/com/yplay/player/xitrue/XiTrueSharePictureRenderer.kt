package com.yplay.player.xitrue

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import com.yplay.player.data.XiTrueSummary
import java.io.File
import java.io.FileOutputStream

enum class ShareAspectFormat(val label: String, val widthPx: Int, val heightPx: Int) {
    STORY_9_16("Story 9:16", 1080, 1920),
    FEED_4_5("Feed 4:5", 1080, 1350)
}

enum class ShareStatOption(val label: String) {
    WATCH("Watch"),
    STREAK("Streak"),
    PLAYS("Plays"),
    AUDIO_PCT("Audio %"),
    SCORE("XT Score")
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
    val memberSinceLabel: String = "Dec 2026"
) {
    fun normalizedStats(): List<ShareStatOption> =
        selectedStats.distinct().take(MAX_SHARED_STATS)

    companion object {
        const val MAX_SHARED_STATS = 3
    }
}

/**
 * Pure offline PNG renderer for Instagram Story (1080x1920) & Feed (1080x1350) XT Cards (Part G4).
 * Encodes ONLY the public GitHub Releases QR link — never titles, URLs, watch history, or device codes.
 */
object XiTrueSharePictureRenderer {

    const val GET_YPLAY_URL = "https://github.com/yuan-desu-ultea/Y-Play/releases?utm_source=xt_card"

    fun buildStatPairs(summary: XiTrueSummary, config: XiTrueShareConfig): List<Pair<String, String>> {
        return config.normalizedStats().map { opt ->
            when (opt) {
                ShareStatOption.WATCH -> "WATCH" to summary.formattedHoursDecimal()
                ShareStatOption.STREAK -> "STREAK" to "${summary.streakDays}d"
                ShareStatOption.PLAYS -> "PLAYS" to "${summary.playsCount}"
                ShareStatOption.AUDIO_PCT -> "AUDIO" to "${summary.audioSharePct}%"
                ShareStatOption.SCORE -> "RANK XT" to "${summary.rankScore}"
            }
        }
    }

    fun renderBitmap(
        summary: XiTrueSummary,
        displayName: String,
        config: XiTrueShareConfig,
        qrBitmapOverride: Bitmap? = null
    ): Bitmap {
        val w = config.aspect.widthPx
        val h = config.aspect.heightPx
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val isStory = config.aspect == ShareAspectFormat.STORY_9_16

        // 1. AMOLED #000000 background + asymmetric carmine foil radial glow
        canvas.drawColor(Color.BLACK)
        val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                w * 0.78f,
                h * 0.24f,
                w * 0.92f,
                intArrayOf(
                    Color.argb(66, 198, 24, 38),
                    Color.argb(18, 198, 24, 38),
                    Color.TRANSPARENT
                ),
                floatArrayOf(0f, 0.55f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), glowPaint)

        val secondaryGlow = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                w * 0.16f,
                h * 0.74f,
                w * 0.72f,
                intArrayOf(
                    Color.argb(38, 198, 24, 38),
                    Color.TRANSPARENT
                ),
                floatArrayOf(0f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), secondaryGlow)

        // 2. Centered hero 1.58:1 XT Card
        val cardMarginX = 96f
        val cardW = w - cardMarginX * 2f
        val cardH = cardW / 1.58f
        val footerTileH = if (isStory) 224f else 206f
        val blockGap = if (isStory) 76f else 54f
        val totalContentH = 120f + cardH + blockGap + footerTileH
        val startY = ((h - totalContentH) * 0.5f).coerceAtLeast(if (isStory) 190f else 110f)

        // Top subtle Y PLAY badge above card
        val whiteBold = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textSize = 44f
        }
        val redBold = Paint(whiteBold).apply { color = Color.parseColor("#C61826") }
        val yWidth = redBold.measureText("Y ")
        val playWidth = whiteBold.measureText("PLAY")
        val brandX = (w - (yWidth + playWidth)) * 0.5f
        canvas.drawText("Y", brandX, startY, redBold)
        canvas.drawText("PLAY", brandX + yWidth, startY, whiteBold)

        val mutedPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#A1A6B3")
            textSize = 26f
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText("XITRUE MILESTONE CARD", w * 0.5f, startY + 42f, mutedPaint)

        // Card container
        val cardTop = startY + 96f
        val cardRect = RectF(cardMarginX, cardTop, cardMarginX + cardW, cardTop + cardH)
        val cardRadius = 48f
        val (gradStart, gradEnd) = when (config.skinId) {
            "carmine_foil" -> Color.parseColor("#2A080E") to Color.parseColor("#0B090E")
            "crimson_mesh" -> Color.parseColor("#350910") to Color.parseColor("#0E0608")
            "noir_line" -> Color.parseColor("#181920") to Color.parseColor("#0A0A0D")
            "royal_sigil" -> Color.parseColor("#3E0A14") to Color.parseColor("#11070B")
            else -> Color.parseColor("#14151B") to Color.parseColor("#09090D")
        }
        val cardFill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                cardRect.left, cardRect.top, cardRect.right, cardRect.bottom,
                gradStart, gradEnd, Shader.TileMode.CLAMP
            )
        }
        canvas.drawRoundRect(cardRect, cardRadius, cardRadius, cardFill)

        // Oblique foil highlight band
        canvas.save()
        val clipPath = Path().apply { addRoundRect(cardRect, cardRadius, cardRadius, Path.Direction.CW) }
        canvas.clipPath(clipPath)
        val foilBand = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                cardRect.left, cardRect.top + cardH * 0.1f,
                cardRect.right, cardRect.bottom - cardH * 0.1f,
                intArrayOf(
                    Color.TRANSPARENT,
                    Color.argb(26, 255, 255, 255),
                    Color.argb(44, 198, 24, 38),
                    Color.TRANSPARENT
                ),
                floatArrayOf(0.15f, 0.45f, 0.56f, 0.85f),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(cardRect, foilBand)
        canvas.restore()

        val cardBorder = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2.5f
            color = Color.argb(110, 198, 24, 38)
        }
        canvas.drawRoundRect(cardRect, cardRadius, cardRadius, cardBorder)

        // Inside Card Header: Owner Name / Member since + XT pill
        val pad = 48f
        val namePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 36f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val labelSubPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#B4BAC9")
            textSize = 23f
        }
        val displayTitle = if (config.showDisplayName && displayName.isNotBlank()) displayName else "Y Play Member"
        canvas.drawText(displayTitle.take(22), cardRect.left + pad, cardRect.top + pad + 26f, namePaint)
        canvas.drawText("Member since ${config.memberSinceLabel}", cardRect.left + pad, cardRect.top + pad + 60f, labelSubPaint)

        // XT Pill top right
        val xtLabel = "${summary.rankScore} XT"
        val xtTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 24f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val pillW = xtTextPaint.measureText(xtLabel) + 46f
        val pillH = 52f
        val pillRect = RectF(cardRect.right - pad - pillW, cardRect.top + pad, cardRect.right - pad, cardRect.top + pad + pillH)
        canvas.drawRoundRect(pillRect, pillH * 0.5f, pillH * 0.5f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#C61826")
        })
        canvas.drawText(xtLabel, pillRect.left + 23f, pillRect.centerY() + 8.5f, xtTextPaint)

        // Card Centerpiece: Tier rank + persona
        val tierPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 68f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        canvas.drawText(summary.rank.displayName, cardRect.left + pad, cardRect.centerY() + 18f, tierPaint)
        val personaPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#D5DAE4")
            textSize = 26f
        }
        canvas.drawText(summary.personaTitle, cardRect.left + pad, cardRect.centerY() + 56f, personaPaint)

        // Card Bottom: Up to 3 stats cleanly spaced
        val stats = buildStatPairs(summary, config)
        if (stats.isNotEmpty()) {
            val valPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = 36f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val keyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#9AA1B2")
                textSize = 20f
                letterSpacing = 0.08f
            }
            val colW = (cardW - pad * 2f) / stats.size.toFloat()
            val statsY = cardRect.bottom - pad
            stats.forEachIndexed { idx, (k, v) ->
                val sx = cardRect.left + pad + idx * colW
                canvas.drawText(v, sx, statsY - 26f, valPaint)
                canvas.drawText(k, sx, statsY + 2f, keyPaint)
            }
        }

        // 3. Footer QR Card ("Get Y Play") encoding ONLY public GitHub Releases URL
        val footerTop = cardRect.bottom + blockGap
        val footerRect = RectF(cardMarginX, footerTop, cardMarginX + cardW, footerTop + footerTileH)
        canvas.drawRoundRect(
            footerRect,
            34f,
            34f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#0E0E12") }
        )
        canvas.drawRoundRect(
            footerRect,
            34f,
            34f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 2f
                color = Color.argb(46, 255, 255, 255)
            }
        )

        val qrSize = (footerTileH - 44f).toInt().coerceAtLeast(140)
        val qrBmp = qrBitmapOverride ?: XiTrueQrCodec.buildPublicShareQrBitmap(GET_YPLAY_URL, qrSize)
        val tilePad = 22f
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

        val textStartX = qrTileRect.right + 32f
        val qrHeadPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 36f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val qrSubPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#B5BBC9")
            textSize = 24f
        }
        val qrAccentPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#E33B4A")
            textSize = 23f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        canvas.drawText("Get Y Play", textStartX, footerRect.centerY() - 22f, qrHeadPaint)
        canvas.drawText("Scan QR to open GitHub Releases", textStartX, footerRect.centerY() + 18f, qrSubPaint)
        canvas.drawText("${summary.rank.displayName} Tier · Offline stats", textStartX, footerRect.centerY() + 56f, qrAccentPaint)

        return bmp
    }

    fun writePngToShareCache(context: Context, bitmap: Bitmap): File {
        val dir = File(context.cacheDir, "shared_media").apply { mkdirs() }
        val file = File(dir, "yplay_xt_card_${System.currentTimeMillis()}.png")
        FileOutputStream(file).use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        }
        return file
    }
}
