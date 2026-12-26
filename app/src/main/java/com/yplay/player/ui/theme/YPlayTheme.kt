package com.yplay.player.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp

@Immutable
data class YPlayPalette(
    val isDark: Boolean,
    val bg: Color,
    val surface: Color,
    val surfaceSolid: Color,
    val pill: Color,
    val input: Color,
    val border: Color,
    val divider: Color,
    val accent: Color,
    val accentText: Color,
    val accentSoft: Color,
    val success: Color,
    val gold: Color,
    val goldSoft: Color,
    val warn: Color,
    val warnSoft: Color,
    val info: Color,
    val infoSoft: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textMuted: Color,
    val navOuter: Color,
    val navInner: Color,
    val navBorder: Color,
    val heroStart: Color,
    val heroMid: Color,
    val heroEnd: Color,
    val destructiveText: Color
) {
    companion object {
        val DefaultCarmine = Color(0xFFFE2E4B)

        fun dark(accent: Color = DefaultCarmine, liteSurface: Boolean = false): YPlayPalette {
            val softAccent = accent.copy(alpha = 0.16f)
            val lighterAccentText = lerp(accent, Color(0xFFFF6E82), 0.18f)
            return YPlayPalette(
                isDark = true,
                bg = Color(0xFF0C0B0C),
                surface = if (liteSurface) Color(0xFF141214) else Color(0xCC141214),
                surfaceSolid = Color(0xFF141214),
                pill = Color(0xFF221F22),
                input = Color(0xFF161417),
                border = Color.White.copy(alpha = 0.08f),
                divider = Color.White.copy(alpha = 0.07f),
                accent = accent,
                accentText = lighterAccentText,
                accentSoft = softAccent,
                success = Color(0xFF22C55E),
                gold = Color(0xFFD89A6A),
                goldSoft = Color(0x2ED89A6A),
                warn = Color(0xFFF59E0B),
                warnSoft = Color(0x29F59E0B),
                info = Color(0xFF3B82F6),
                infoSoft = Color(0x293B82F6),
                textPrimary = Color(0xFFF7F7F8),
                textSecondary = Color(0xFFA6A3AA),
                textMuted = Color(0xFF747078),
                navOuter = Color(0xF0121012),
                navInner = Color(0xFF1E1B1F),
                navBorder = Color.White.copy(alpha = 0.14f),
                heroStart = lerp(accent, Color(0xFF251018), 0.55f),
                heroMid = accent,
                heroEnd = lerp(accent, Color(0xFFFF657A), 0.25f),
                destructiveText = Color(0xFFFF6B75)
            )
        }

        fun monochrome(liteSurface: Boolean = false): YPlayPalette = YPlayPalette(
            isDark = true,
            bg = Color(0xFF000000),
            surface = if (liteSurface) Color(0xFF141414) else Color(0xE0161616),
            surfaceSolid = Color(0xFF141414),
            pill = Color(0xFF242424),
            input = Color(0xFF1C1C1C),
            border = Color.White.copy(alpha = 0.28f),
            divider = Color.White.copy(alpha = 0.18f),
            accent = Color(0xFFFFFFFF),
            accentText = Color(0xFFFFFFFF),
            accentSoft = Color.White.copy(alpha = 0.18f),
            success = Color(0xFFE4E4E7),
            gold = Color(0xFFE4E4E7),
            goldSoft = Color.White.copy(alpha = 0.14f),
            warn = Color(0xFFD4D4D8),
            warnSoft = Color.White.copy(alpha = 0.14f),
            info = Color(0xFFD4D4D8),
            infoSoft = Color.White.copy(alpha = 0.14f),
            textPrimary = Color(0xFFFFFFFF),
            textSecondary = Color(0xFFD4D4D8),
            textMuted = Color(0xFFA1A1AA),
            navOuter = Color(0xF50E0E0E),
            navInner = Color(0xFF262626),
            navBorder = Color.White.copy(alpha = 0.30f),
            heroStart = Color(0xFF1A1A1A),
            heroMid = Color(0xFF2E2E2E),
            heroEnd = Color(0xFF52525B),
            destructiveText = Color(0xFFFFFFFF)
        )

        fun light(accent: Color = DefaultCarmine, liteSurface: Boolean = false): YPlayPalette {
            val darkerAccent = lerp(accent, Color(0xFF9E1930), 0.25f)
            return YPlayPalette(
                isDark = false,
                bg = Color(0xFFF5F5F7),
                surface = if (liteSurface) Color(0xFFFFFFFF) else Color(0xE8FFFFFF),
                surfaceSolid = Color(0xFFFFFFFF),
                pill = Color(0xFFEBEBF0),
                input = Color(0xFFEFEFF3),
                border = Color(0xFF121014).copy(alpha = 0.08f),
                divider = Color(0xFF121014).copy(alpha = 0.06f),
                accent = accent,
                accentText = darkerAccent,
                accentSoft = accent.copy(alpha = 0.11f),
                success = Color(0xFF15803D),
                gold = Color(0xFFB77746),
                goldSoft = Color(0x29D89A6A),
                warn = Color(0xFFB45309),
                warnSoft = Color(0x24F59E0B),
                info = Color(0xFF1D4ED8),
                infoSoft = Color(0x1F3B82F6),
                textPrimary = Color(0xFF111013),
                textSecondary = Color(0xFF52505A),
                textMuted = Color(0xFF6F6C76),
                navOuter = Color(0xF5FFFFFF),
                navInner = Color(0xFFEBEBF0),
                navBorder = Color(0xFF121014).copy(alpha = 0.10f),
                heroStart = lerp(accent, Color(0xFF6B0B14), 0.30f),
                heroMid = accent,
                heroEnd = lerp(accent, Color(0xFFFF657A), 0.22f),
                destructiveText = Color(0xFFB91C1C)
            )
        }
    }
}

val LocalYPlayPalette = staticCompositionLocalOf { YPlayPalette.dark() }

private val YPlayTypography = Typography(
    displaySmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.ExtraBold,
        fontSize = 32.sp,
        lineHeight = 35.sp,
        letterSpacing = (-0.03).em
    ),
    headlineSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 19.sp,
        lineHeight = 23.sp,
        letterSpacing = (-0.02).em
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 15.sp,
        lineHeight = 20.sp
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 14.sp,
        lineHeight = 20.sp
    ),
    bodySmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 12.sp,
        lineHeight = 14.sp
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 10.sp,
        lineHeight = 12.sp
    )
)

private val YPlayShapes = Shapes(
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun YPlayTheme(
    darkTheme: Boolean = true,
    monochromeTheme: Boolean = false,
    accentColor: Color = YPlayPalette.DefaultCarmine,
    liteSurface: Boolean = false,
    content: @Composable () -> Unit
) {
    val palette = androidx.compose.runtime.remember(darkTheme, monochromeTheme, accentColor, liteSurface) {
        when {
            monochromeTheme -> YPlayPalette.monochrome(liteSurface)
            darkTheme -> YPlayPalette.dark(accentColor, liteSurface)
            else -> YPlayPalette.light(accentColor, liteSurface)
        }
    }
    val m3Scheme = if (darkTheme || monochromeTheme) {
        darkColorScheme(
            primary = palette.accent,
            onPrimary = if (monochromeTheme) Color.Black else Color.White,
            secondary = palette.accentText,
            background = palette.bg,
            onBackground = palette.textPrimary,
            surface = palette.surfaceSolid,
            onSurface = palette.textPrimary,
            surfaceVariant = palette.pill,
            onSurfaceVariant = palette.textSecondary,
            outline = palette.border
        )
    } else {
        lightColorScheme(
            primary = palette.accent,
            onPrimary = if (monochromeTheme) Color.Black else Color.White,
            secondary = palette.accentText,
            background = palette.bg,
            onBackground = palette.textPrimary,
            surface = palette.surfaceSolid,
            onSurface = palette.textPrimary,
            surfaceVariant = palette.input,
            onSurfaceVariant = palette.textSecondary,
            outline = palette.border
        )
    }

    CompositionLocalProvider(LocalYPlayPalette provides palette) {
        MaterialTheme(
            colorScheme = m3Scheme,
            typography = YPlayTypography,
            shapes = YPlayShapes,
            content = content
        )
    }
}
