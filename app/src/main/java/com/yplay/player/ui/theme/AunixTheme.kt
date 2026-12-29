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
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.yplay.player.R

/** Bundled AUNIX type families matching the live website & approved mockups. */
val AunixDisplayFont: FontFamily = FontFamily(
    Font(R.font.plus_jakarta_sans_bold, FontWeight.Bold),
    Font(R.font.plus_jakarta_sans_extrabold, FontWeight.ExtraBold)
)

val AunixBodyFont: FontFamily = FontFamily(
    Font(R.font.inter_regular, FontWeight.Normal),
    Font(R.font.inter_medium, FontWeight.Medium),
    Font(R.font.inter_semibold, FontWeight.SemiBold),
    Font(R.font.inter_bold, FontWeight.Bold)
)

val AunixMonoFont: FontFamily = FontFamily(
    Font(R.font.jetbrains_mono_medium, FontWeight.Medium),
    Font(R.font.jetbrains_mono_bold, FontWeight.Bold)
)

@Immutable
data class YPlayPalette(
    val isDark: Boolean,
    val bg: Color,
    val bgHome: Color,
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
        /** Official AUNIX brand crimson matching AUNIX_UI_SPEC.md */
        val DefaultCarmine = Color(0xFFC61826)

        fun dark(accent: Color = DefaultCarmine, liteSurface: Boolean = false): YPlayPalette {
            val softAccent = accent.copy(alpha = 0.22f)
            val lighterAccentText = lerp(accent, Color(0xFFFF6B75), 0.58f)
            return YPlayPalette(
                isDark = true,
                bg = Color(0xFF0C0B0D),
                bgHome = Color(0xFF000000),
                surface = if (liteSurface) Color(0xFF19171B) else Color(0xF019171B),
                surfaceSolid = Color(0xFF19171B),
                pill = Color(0xFF232026),
                input = Color(0xFF141216),
                border = Color.White.copy(alpha = 0.09f),
                divider = Color.White.copy(alpha = 0.09f),
                accent = accent,
                accentText = lighterAccentText,
                accentSoft = softAccent,
                success = Color(0xFF22C55E),
                gold = Color(0xFFD39660),
                goldSoft = Color(0x2ED39660),
                warn = Color(0xFFF59E0B),
                warnSoft = Color(0x29F59E0B),
                info = Color(0xFF3B82F6),
                infoSoft = Color(0x293B82F6),
                textPrimary = Color(0xFFF5F3F5),
                textSecondary = Color(0xFFB8B2BB),
                textMuted = Color(0xFF938D96),
                navOuter = Color(0xF2171518),
                navInner = Color(0xFF2E1116),
                navBorder = Color(0xFF2C292E),
                heroStart = lerp(accent, Color(0xFF24060B), 0.62f),
                heroMid = accent,
                heroEnd = lerp(accent, Color(0xFFFF4553), 0.45f),
                destructiveText = Color(0xFFFF6B75)
            )
        }

        fun monochrome(liteSurface: Boolean = false): YPlayPalette = YPlayPalette(
            isDark = true,
            bg = Color(0xFF000000),
            bgHome = Color(0xFF000000),
            surface = if (liteSurface) Color(0xFF121212) else Color(0xE6121212),
            surfaceSolid = Color(0xFF121212),
            pill = Color(0xFF1E1E20),
            input = Color(0xFF0A0A0A),
            border = Color.White.copy(alpha = 0.26f),
            divider = Color.White.copy(alpha = 0.16f),
            accent = Color(0xFFFFFFFF),
            accentText = Color(0xFFFFFFFF),
            accentSoft = Color.White.copy(alpha = 0.16f),
            success = Color(0xFFFFFFFF),
            gold = Color(0xFFE4E4E7),
            goldSoft = Color.White.copy(alpha = 0.14f),
            warn = Color(0xFFE4E4E7),
            warnSoft = Color.White.copy(alpha = 0.14f),
            info = Color(0xFFE4E4E7),
            infoSoft = Color.White.copy(alpha = 0.14f),
            textPrimary = Color(0xFFFFFFFF),
            textSecondary = Color(0xFFD4D4D8),
            textMuted = Color(0xFFA1A1AA),
            navOuter = Color(0xF50A0A0A),
            navInner = Color(0xFF222224),
            navBorder = Color.White.copy(alpha = 0.34f),
            heroStart = Color(0xFF141416),
            heroMid = Color(0xFF262629),
            heroEnd = Color(0xFF3F3F46),
            destructiveText = Color(0xFFFFFFFF)
        )

        fun light(accent: Color = DefaultCarmine, liteSurface: Boolean = false): YPlayPalette {
            val darkerAccent = lerp(accent, Color(0xFF8F0E20), 0.35f)
            return YPlayPalette(
                isDark = false,
                bg = Color(0xFFF5F5F7),
                bgHome = Color(0xFFF5F5F7),
                surface = if (liteSurface) Color(0xFFFFFFFF) else Color(0xF2FFFFFF),
                surfaceSolid = Color(0xFFFFFFFF),
                pill = Color(0xFFEBEBF0),
                input = Color(0xFFEFEFF3),
                border = Color(0xFF111113).copy(alpha = 0.09f),
                divider = Color(0xFF111113).copy(alpha = 0.07f),
                accent = accent,
                accentText = darkerAccent,
                accentSoft = accent.copy(alpha = 0.12f),
                success = Color(0xFF15803D),
                gold = Color(0xFFB77746),
                goldSoft = Color(0x29D39660),
                warn = Color(0xFFB45309),
                warnSoft = Color(0x24F59E0B),
                info = Color(0xFF1D4ED8),
                infoSoft = Color(0x1F3B82F6),
                textPrimary = Color(0xFF111113),
                textSecondary = Color(0xFF55525A),
                textMuted = Color(0xFF6B6770),
                navOuter = Color(0xF5FFFFFF),
                navInner = Color(0xFFEBEBF0),
                navBorder = Color(0xFF111113).copy(alpha = 0.11f),
                heroStart = lerp(accent, Color(0xFF180509), 0.72f),
                heroMid = Color(0xFF1C0C10),
                heroEnd = Color(0xFF0E0B0E),
                destructiveText = Color(0xFF9C1124)
            )
        }
    }
}

val LocalYPlayPalette = staticCompositionLocalOf { YPlayPalette.dark() }

private val YPlayTypography = Typography(
    displaySmall = TextStyle(
        fontFamily = AunixDisplayFont,
        fontWeight = FontWeight.ExtraBold,
        fontSize = 28.sp,
        lineHeight = 32.sp,
        letterSpacing = (-0.03).em
    ),
    headlineSmall = TextStyle(
        fontFamily = AunixDisplayFont,
        fontWeight = FontWeight.Bold,
        fontSize = 17.sp,
        lineHeight = 22.sp,
        letterSpacing = (-0.02).em
    ),
    titleMedium = TextStyle(
        fontFamily = AunixDisplayFont,
        fontWeight = FontWeight.Bold,
        fontSize = 15.sp,
        lineHeight = 20.sp,
        letterSpacing = (-0.01).em
    ),
    bodyMedium = TextStyle(
        fontFamily = AunixBodyFont,
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 20.sp
    ),
    bodySmall = TextStyle(
        fontFamily = AunixBodyFont,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 16.sp
    ),
    labelMedium = TextStyle(
        fontFamily = AunixBodyFont,
        fontWeight = FontWeight.SemiBold,
        fontSize = 12.sp,
        lineHeight = 14.sp
    ),
    labelSmall = TextStyle(
        fontFamily = AunixBodyFont,
        fontWeight = FontWeight.SemiBold,
        fontSize = 12.sp,
        lineHeight = 14.sp
    )
)

private val YPlayShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(30.dp)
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
