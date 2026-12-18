package com.yplay.player.ui.components

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.annotation.DrawableRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import com.yplay.player.R
import com.yplay.player.data.XiTrueRank
import com.yplay.player.ui.icons.YSpring
import com.yplay.player.ui.icons.YSpringFeel
import com.yplay.player.ui.icons.rememberReducedMotion
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap

@Immutable
data class XiTrueRankVisualPalette(
    val rank: XiTrueRank,
    val main: Color,
    val dark: Color,
    val light: Color,
    val cardTop: Color,
    val cardBottom: Color,
    val cardBorder: Color,
    val pillBg: Color,
    val pillBorder: Color,
    val pillText: Color,
    val accentText: Color,
    val progressTrack: Color,
    val progressFill: Color,
    val heatEmpty: Color,
    val heatLevel1: Color,
    val heatLevel2: Color,
    val heatLevel3: Color,
    val heatLevel4: Color,
    val todayRing: Color
)

object XiTrueRankThemes {
    fun paletteFor(rank: XiTrueRank, isDark: Boolean): XiTrueRankVisualPalette {
        val main = Color(rank.mainColorHex)
        val dark = Color(rank.darkColorHex)
        val light = Color(rank.lightColorHex)

        if (isDark) {
            val baseDarkTop = Color(0xFF0C0D10)
            val baseDarkBot = Color(0xFF07080A)
            val readableAccent = when (rank) {
                XiTrueRank.DIAMOND -> light
                else -> main
            }
            return XiTrueRankVisualPalette(
                rank = rank,
                main = main,
                dark = dark,
                light = light,
                cardTop = lerp(baseDarkTop, main, 0.14f),
                cardBottom = lerp(baseDarkBot, dark, 0.12f),
                cardBorder = main.copy(alpha = 0.42f),
                pillBg = lerp(Color(0xFF101216), main, 0.18f),
                pillBorder = main.copy(alpha = 0.56f),
                pillText = readableAccent,
                accentText = readableAccent,
                progressTrack = Color.White.copy(alpha = 0.10f),
                progressFill = main,
                heatEmpty = Color.White.copy(alpha = 0.06f),
                heatLevel1 = main.copy(alpha = 0.28f),
                heatLevel2 = main.copy(alpha = 0.52f),
                heatLevel3 = main.copy(alpha = 0.78f),
                heatLevel4 = light,
                todayRing = Color.White
            )
        } else {
            val baseLightTop = Color(0xFFFCFCFD)
            val baseLightBot = Color(0xFFF3F4F7)
            val accessibleDark = when (rank) {
                XiTrueRank.GOLD -> Color(0xFF9C5B00)
                XiTrueRank.SILVER -> Color(0xFF535D6B)
                XiTrueRank.DIAMOND -> Color(0xFF3E6896)
                XiTrueRank.EMERALD -> Color(0xFF036A42)
                XiTrueRank.CRIMSON -> main
                else -> dark
            }
            val barFill = when (rank) {
                XiTrueRank.DIAMOND, XiTrueRank.SILVER -> accessibleDark
                else -> main
            }
            return XiTrueRankVisualPalette(
                rank = rank,
                main = main,
                dark = dark,
                light = light,
                cardTop = lerp(baseLightTop, light, 0.42f),
                cardBottom = lerp(baseLightBot, main, 0.10f),
                cardBorder = accessibleDark.copy(alpha = 0.34f),
                pillBg = lerp(Color.White, light, 0.65f),
                pillBorder = accessibleDark.copy(alpha = 0.45f),
                pillText = accessibleDark,
                accentText = accessibleDark,
                progressTrack = Color.Black.copy(alpha = 0.08f),
                progressFill = barFill,
                heatEmpty = Color.Black.copy(alpha = 0.06f),
                heatLevel1 = main.copy(alpha = 0.30f),
                heatLevel2 = main.copy(alpha = 0.58f),
                heatLevel3 = accessibleDark.copy(alpha = 0.80f),
                heatLevel4 = accessibleDark,
                todayRing = accessibleDark
            )
        }
    }

    @Composable
    fun rememberAnimatedPalette(rank: XiTrueRank, isDark: Boolean): XiTrueRankVisualPalette {
        val target = remember(rank, isDark) { paletteFor(rank, isDark) }
        val reduced = rememberReducedMotion()
        if (reduced) return target
        val spec = YSpring.spec<Color>(YSpringFeel.Smooth)
        val cardTop by animateColorAsState(target.cardTop, spec, label = "xtCardTop")
        val cardBottom by animateColorAsState(target.cardBottom, spec, label = "xtCardBot")
        val cardBorder by animateColorAsState(target.cardBorder, spec, label = "xtCardBorder")
        val accentText by animateColorAsState(target.accentText, spec, label = "xtAccent")
        val progressFill by animateColorAsState(target.progressFill, spec, label = "xtBar")
        val pillBg by animateColorAsState(target.pillBg, spec, label = "xtPillBg")
        val pillBorder by animateColorAsState(target.pillBorder, spec, label = "xtPillBorder")
        return target.copy(
            cardTop = cardTop,
            cardBottom = cardBottom,
            cardBorder = cardBorder,
            accentText = accentText,
            progressFill = progressFill,
            pillBg = pillBg,
            pillBorder = pillBorder
        )
    }

    @DrawableRes
    fun badgeDrawableRes(rank: XiTrueRank): Int = when (rank) {
        XiTrueRank.WOOD -> R.drawable.badge_xt_wood
        XiTrueRank.SILVER -> R.drawable.badge_xt_silver
        XiTrueRank.PLATINUM -> R.drawable.badge_xt_platinum
        XiTrueRank.GOLD -> R.drawable.badge_xt_gold
        XiTrueRank.EMERALD -> R.drawable.badge_xt_emerald
        XiTrueRank.DIAMOND -> R.drawable.badge_xt_diamond
        XiTrueRank.RUBY -> R.drawable.badge_xt_ruby
        XiTrueRank.CRIMSON -> R.drawable.badge_xt_crimson
    }
}

/**
 * Process-wide decoded mipmap cache for pre-rendered 1024px rank badges.
 * Decodes asynchronously off the UI thread at sampled bucket resolution (256px or 512px)
 * so Compose draws never decode bitmaps or run live gradients on the main thread.
 */
object BadgeBitmapCache {
    private val cache = ConcurrentHashMap<String, ImageBitmap>()

    private fun bucketPx(requestedPx: Int): Int = when {
        requestedPx <= 192 -> 256
        requestedPx <= 420 -> 512
        else -> 1024
    }

    fun getCachedOrNull(rank: XiTrueRank, requestedPx: Int): ImageBitmap? {
        val bucket = bucketPx(requestedPx)
        return cache["${rank.name}_$bucket"]
    }

    fun decodeRawBitmap(context: Context, rank: XiTrueRank, targetSizePx: Int): Bitmap? {
        val resId = XiTrueRankThemes.badgeDrawableRes(rank)
        val safeTarget = targetSizePx.coerceIn(48, 1024)
        var sample = 1
        while (1024 / (sample * 2) >= safeTarget) {
            sample *= 2
        }
        val opts = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        return runCatching { BitmapFactory.decodeResource(context.resources, resId, opts) }.getOrNull()
    }

    suspend fun getOrLoad(context: Context, rank: XiTrueRank, requestedPx: Int): ImageBitmap? {
        val bucket = bucketPx(requestedPx)
        val key = "${rank.name}_$bucket"
        cache[key]?.let { return it }
        return withContext(Dispatchers.Default) {
            cache[key]?.let { return@withContext it }
            val bmp = decodeRawBitmap(context.applicationContext, rank, bucket) ?: return@withContext null
            val imageBmp = bmp.asImageBitmap()
            cache.putIfAbsent(key, imageBmp) ?: imageBmp
        }
    }
}

@Composable
fun rememberRankBadgeBitmap(rank: XiTrueRank, sizeDp: Dp): ImageBitmap? {
    val context = LocalContext.current
    val density = LocalDensity.current
    val reqPx = with(density) { sizeDp.roundToPx().coerceAtLeast(48) }
    var bmp by remember(rank, reqPx) {
        mutableStateOf(BadgeBitmapCache.getCachedOrNull(rank, reqPx))
    }
    LaunchedEffect(rank, reqPx) {
        if (bmp == null) {
            bmp = BadgeBitmapCache.getOrLoad(context, rank, reqPx)
        }
    }
    return bmp
}
