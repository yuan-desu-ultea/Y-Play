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
        val DefaultCarmine = Color(0xFFC61826)

        fun dark(accent: Color = DefaultCarmine, liteSurface: Boolean = false): YPlayPalette {
            val softAccent = accent.copy(alpha = 0.24f)
            val lighterAccentText = lerp(accent, Color(0xFFFF8A92), 0.42f)
            return YPlayPalette(
                isDark = true,
                bg = Color(0xFF000000),
                surface = if (liteSurface) Color(0xFF0E0E12) else Color(0xCC111116),
                surfaceSolid = Color(0xFF0E0E12),
                pill = Color(0xFF171821),
                input = Color(0xFF09090D),
                border = Color(0xFFB6BCC9).copy(alpha = 0.14f),
                divider = Color(0xFFB6BCC9).copy(alpha = 0.10f),
                accent = accent,
                accentText = lighterAccentText,
                accentSoft = softAccent,
                success = Color(0xFF30D158),
                textPrimary = Color(0xFFF6F7FB),
                textSecondary = Color(0xFFB6BCC9),
                textMuted = Color(0xFF82899B),
                navOuter = Color(0xF00D0D12),
                navInner = Color(0xFF191920),
                navBorder = Color.White.copy(alpha = 0.14f),
                heroStart = lerp(accent, Color(0xFF42060B), 0.35f),
                heroMid = accent,
                heroEnd = lerp(accent, Color(0xFFE2424F), 0.28f),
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
            val darkerAccent = lerp(accent, Color(0xFF8A0E18), 0.15f)
            return YPlayPalette(
                isDark = false,
                bg = Color(0xFFEEF4F9),
                surface = if (liteSurface) Color(0xFFFFFFFF) else Color(0xE6F7FBFF),
                surfaceSolid = Color(0xFFFFFFFF),
                pill = Color(0xF0FFFFFF),
                input = Color(0xFFEAF1F7),
                border = Color(0xFF0F233A).copy(alpha = 0.09f),
                divider = Color(0xFF0F233A).copy(alpha = 0.06f),
                accent = accent,
                accentText = darkerAccent,
                accentSoft = accent.copy(alpha = 0.12f),
                success = Color(0xFF229E6E),
                textPrimary = Color(0xFF0F172A),
                textSecondary = Color(0xFF475569),
                textMuted = Color(0xFF64748B),
                navOuter = Color(0xF6F8FCFF),
                navInner = Color(0xFFEBF2F8),
                navBorder = Color.White.copy(alpha = 0.90f),
                heroStart = lerp(accent, Color(0xFF6B0B14), 0.3f),
                heroMid = accent,
                heroEnd = Color(0xFF84D3EE),
                destructiveText = Color(0xFFC41624)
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
