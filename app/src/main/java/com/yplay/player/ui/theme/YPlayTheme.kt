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

        fun dark(accent: Color = DefaultCarmine): YPlayPalette {
            val softAccent = accent.copy(alpha = 0.24f)
            val lighterAccentText = lerp(accent, Color(0xFFFF8A92), 0.42f)
            return YPlayPalette(
                isDark = true,
                bg = Color(0xFF000000),
                surface = Color(0x99101013),
                surfaceSolid = Color(0xFF101013),
                pill = Color(0xFF16161A),
                input = Color(0xFF0B0B0E),
                border = Color.White.copy(alpha = 0.08f),
                divider = Color.White.copy(alpha = 0.06f),
                accent = accent,
                accentText = lighterAccentText,
                accentSoft = softAccent,
                success = Color(0xFF2FB882),
                textPrimary = Color(0xFFF2F3F6),
                textSecondary = Color(0xFF9498A3),
                textMuted = Color(0xFF5E626E),
                navOuter = Color(0xF5121216),
                navInner = Color(0xFF1C1C22),
                navBorder = Color.White.copy(alpha = 0.16f),
                heroStart = lerp(accent, Color(0xFF42060B), 0.35f),
                heroMid = accent,
                heroEnd = lerp(accent, Color(0xFFE2424F), 0.28f),
                destructiveText = Color(0xFFFF6B75)
            )
        }

        fun light(accent: Color = DefaultCarmine): YPlayPalette {
            val darkerAccent = lerp(accent, Color(0xFF8A0E18), 0.15f)
            return YPlayPalette(
                isDark = false,
                bg = Color(0xFFF3F4F7),
                surface = Color(0xEBFFFFFF),
                surfaceSolid = Color(0xFFFFFFFF),
                pill = Color(0xFFFFFFFF),
                input = Color(0xFFF4F5F8),
                border = Color(0xFF0F172A).copy(alpha = 0.08f),
                divider = Color(0xFF0F172A).copy(alpha = 0.06f),
                accent = accent,
                accentText = darkerAccent,
                accentSoft = accent.copy(alpha = 0.12f),
                success = Color(0xFF229E6E),
                textPrimary = Color(0xFF12151E),
                textSecondary = Color(0xFF5A6170),
                textMuted = Color(0xFF8B93A3),
                navOuter = Color(0xFAFFFFFF),
                navInner = Color(0xFFF1F3F7),
                navBorder = Color(0xFF0F172A).copy(alpha = 0.12f),
                heroStart = lerp(accent, Color(0xFF6B0B14), 0.3f),
                heroMid = accent,
                heroEnd = lerp(accent, Color(0xFFE2424F), 0.22f),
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
    accentColor: Color = YPlayPalette.DefaultCarmine,
    content: @Composable () -> Unit
) {
    val palette = if (darkTheme) YPlayPalette.dark(accentColor) else YPlayPalette.light(accentColor)
    val m3Scheme = if (darkTheme) {
        darkColorScheme(
            primary = palette.accent,
            onPrimary = Color.White,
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
            onPrimary = Color.White,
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
