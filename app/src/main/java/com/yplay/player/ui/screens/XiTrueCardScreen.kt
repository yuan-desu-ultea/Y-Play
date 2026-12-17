package com.yplay.player.ui.screens

import android.graphics.Bitmap
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import com.yplay.player.data.XiTrueEngine
import com.yplay.player.data.XiTrueRank
import com.yplay.player.data.XiTrueSummary
import com.yplay.player.data.YPlaySettings
import com.yplay.player.media.rememberWebpThumbnailState
import com.yplay.player.ui.components.YAccentButton
import com.yplay.player.ui.components.YGhostChip
import com.yplay.player.ui.components.YPillDotIndicator
import com.yplay.player.ui.components.YPlayWordmarkText
import com.yplay.player.ui.components.YProfileAvatarBadge
import com.yplay.player.ui.components.YToggleRow
import com.yplay.player.ui.components.yCardShineSmear
import com.yplay.player.ui.components.yDotMatrixTexture
import com.yplay.player.ui.components.yPressScaleClickable
import com.yplay.player.ui.icons.CloseIcon
import com.yplay.player.ui.icons.FlameStreakIcon
import com.yplay.player.ui.icons.LocalYPlayMotionMode
import com.yplay.player.ui.icons.PlayTriangleIcon
import com.yplay.player.ui.icons.QrScanIcon
import com.yplay.player.ui.icons.SmallLockIcon
import com.yplay.player.ui.icons.TierBadgeIcon
import com.yplay.player.ui.icons.TrophyRankIcon
import com.yplay.player.ui.icons.YPlayBrandMark
import com.yplay.player.ui.icons.YSpring
import com.yplay.player.ui.icons.YSpringFeel
import com.yplay.player.ui.icons.rememberReducedMotion
import com.yplay.player.ui.icons.rememberYHaptics
import com.yplay.player.ui.state.YPlayController
import com.yplay.player.ui.theme.LocalYPlayPalette
import com.yplay.player.ui.theme.YTokens
import com.yplay.player.xitrue.PlainPlaceholderCodec
import com.yplay.player.xitrue.ShareAspectFormat
import com.yplay.player.xitrue.ShareStatOption
import com.yplay.player.xitrue.XiTrueExpiryMode
import com.yplay.player.xitrue.XiTrueQrCodec
import com.yplay.player.xitrue.XiTrueShareConfig
import com.yplay.player.xitrue.XiTrueSharePictureRenderer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.absoluteValue
import kotlin.math.roundToInt

@Immutable
data class XtTopPlayedPreview(
    val title: String,
    val sourceUrl: String,
    val thumbUrl: String,
    val isLocal: Boolean
)

private val BENTO_CORAL_RED = Color(0xFFFB5468)

/**
 * Shared 3-page non-scrollable horizontal swipe deck with GPU-only morph transitions:
 * Page 0: Highest Time Watched (minutes & hours, all-time + peak day + streak)
 * Page 1: Achievements (4 milestones)
 * Page 2: Next Tier Benefits + Card Skins
 */
@Composable
internal fun XtSwipeableMorphDeck(
    summary: XiTrueSummary,
    settings: YPlaySettings,
    userIdTag: String,
    controller: YPlayController,
    modifier: Modifier = Modifier,
    tabLabels: List<String> = listOf("Highest Watch", "Achievements", "Next Tier"),
    showTierStripOnNextPage: Boolean = true,
    firstPageOverride: (@Composable (Modifier) -> Unit)? = null
) {
    val p = LocalYPlayPalette.current
    val haptics = rememberYHaptics()
    val reducedMotion = rememberReducedMotion()
    val motionMode = LocalYPlayMotionMode.current
    val scope = rememberCoroutineScope()
    val pagerState = rememberPagerState(initialPage = 0, pageCount = { 3 })
    var lockedSkinMsg by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(lockedSkinMsg) {
        if (lockedSkinMsg != null) {
            delay(2500L)
            lockedSkinMsg = null
        }
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Morphing Segmented Header Pills
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(CircleShape)
                .background(if (p.isDark) Color(0xFF121318) else p.input)
                .border(0.85.dp, p.border, CircleShape)
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            tabLabels.forEachIndexed { idx, label ->
                val selected = pagerState.currentPage == idx
                val bg by animateColorAsState(
                    targetValue = if (selected) p.accent else Color.Transparent,
                    animationSpec = YSpring.adaptiveSpec(YSpringFeel.Snappy, motionMode, reducedMotion),
                    label = "xtTabBg_$idx"
                )
                val fg by animateColorAsState(
                    targetValue = if (selected) Color.White else p.textSecondary,
                    animationSpec = YSpring.adaptiveSpec(YSpringFeel.Snappy, motionMode, reducedMotion),
                    label = "xtTabFg_$idx"
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = 36.dp)
                        .clip(CircleShape)
                        .background(bg)
                        .clickable {
                            haptics.click()
                            scope.launch { pagerState.animateScrollToPage(idx) }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = label,
                        color = fg,
                        fontSize = 11.5.sp,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        // Fixed-height Swipeable Pager (Zero vertical scroll — GPU RenderNode morph on drag)
        HorizontalPager(
            state = pagerState,
            beyondViewportPageCount = 1,
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
        ) { page ->
            val morphMod = Modifier
                .fillMaxSize()
                .padding(horizontal = 4.dp, vertical = 2.dp)
                .graphicsLayer {
                    if (!reducedMotion) {
                        val pageOffset = (pagerState.currentPage - page) + pagerState.currentPageOffsetFraction
                        val absOff = pageOffset.absoluteValue.coerceIn(0f, 1f)
                        scaleX = lerp(1f, 0.90f, absOff)
                        scaleY = lerp(1f, 0.92f, absOff)
                        alpha = lerp(1f, 0.42f, absOff)
                        translationX = pageOffset * -12.dp.toPx()
                    }
                }

            when (page) {
                0 -> if (firstPageOverride != null) {
                    firstPageOverride(morphMod)
                } else {
                    XtHighestWatchPage(
                        summary = summary,
                        userIdTag = userIdTag,
                        modifier = morphMod
                    )
                }
                1 -> XtAchievementsPage(
                    summary = summary,
                    modifier = morphMod
                )
                else -> XtNextTierBenefitsPage(
                    summary = summary,
                    selectedSkinId = settings.selectedXtSkin,
                    lockedSkinMsg = lockedSkinMsg,
                    showTierStrip = showTierStripOnNextPage,
                    onSelectSkin = { tier ->
                        val unlocked = summary.rank.ordinal >= tier.ordinal
                        if (unlocked) {
                            lockedSkinMsg = null
                            controller.settingsStore.update { it.copy(selectedXtSkin = tier.skinId) }
                        } else {
                            haptics.tick()
                            val needed = (tier.minScore - summary.rankScore).coerceAtLeast(1)
                            lockedSkinMsg = "Locked · Reach Tier #${tier.ordinal + 1} (${tier.displayName}, $needed XT left)"
                        }
                    },
                    modifier = morphMod
                )
            }
        }

        YPillDotIndicator(
            pageCount = 3,
            currentPage = pagerState.currentPage,
            onSelectPage = { idx -> scope.launch { pagerState.animateScrollToPage(idx) } }
        )
    }
}

@Composable
private fun XtHighestWatchPage(
    summary: XiTrueSummary,
    userIdTag: String,
    modifier: Modifier = Modifier
) {
    val p = LocalYPlayPalette.current
    val intFmt = remember { NumberFormat.getIntegerInstance(Locale.US) }
    val totalMinsText = "${intFmt.format(summary.totalMinutes)} mins"
    val totalHrsText = String.format(Locale.US, "%.1f hrs", summary.totalSeconds / 3600.0)
    val bestDayMinsText = "${intFmt.format(summary.bestDayMinutes)} mins"
    val bestDayHrsText = String.format(Locale.US, "%.1f hrs", summary.bestDaySeconds / 3600.0)

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Primary Card: Highest Time Watched in Minutes & Hours (clean thin outline, no glow, top-right dots + shine smear)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .clip(RoundedCornerShape(24.dp))
                .background(if (p.isDark) Color(0xFF0E0F14) else p.surfaceSolid)
                .border(
                    width = 0.85.dp,
                    color = if (p.isDark) p.accent.copy(alpha = 0.24f) else p.border,
                    shape = RoundedCornerShape(24.dp)
                )
                .yDotMatrixTexture(
                    dotColor = if (p.isDark) Color.White else p.textSecondary,
                    alpha = if (p.isDark) 0.055f else 0.05f,
                    animated = false,
                    accentColor = if (p.isDark) BENTO_CORAL_RED else p.accent
                )
                .yCardShineSmear(enabled = true, isDark = p.isDark)
                .padding(18.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TierBadgeIcon(
                        tierOrdinal = summary.rank.ordinal,
                        unlocked = true,
                        animateShine = true,
                        isDarkSurface = p.isDark,
                        size = 28.dp
                    )
                    Text(
                        text = "Highest time watched",
                        color = p.textSecondary,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                if (userIdTag.isNotBlank()) {
                    Text(
                        text = userIdTag,
                        color = p.textMuted,
                        fontSize = 10.5.sp,
                        fontFamily = FontFamily.Monospace
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = totalMinsText,
                    color = if (p.isDark) BENTO_CORAL_RED else p.accentText,
                    fontSize = 36.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = (-0.8).sp,
                    style = TextStyle(fontFeatureSettings = "tnum"),
                    maxLines = 1
                )
                Text(
                    text = "$totalHrsText total watched till now",
                    color = p.textPrimary,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    style = TextStyle(fontFeatureSettings = "tnum")
                )
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(if (p.isDark) Color.White.copy(alpha = 0.05f) else p.input)
                    .padding(horizontal = 12.dp, vertical = 9.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Best single day",
                        color = p.textSecondary,
                        fontSize = 12.sp
                    )
                    Text(
                        text = "$bestDayMinsText · $bestDayHrsText",
                        color = p.textPrimary,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Bold,
                        style = TextStyle(fontFeatureSettings = "tnum")
                    )
                }
            }
        }

        // Bottom Twin Tiles: Streak & Tier Score
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            XtMiniVignetteTile(
                modifier = Modifier.weight(1f),
                icon = { FlameStreakIcon(size = 14.dp, tint = p.textSecondary) },
                title = "Streak",
                value = "${summary.streakDays}d",
                sub = "Longest: ${summary.longestStreakDays}d"
            )
            XtMiniVignetteTile(
                modifier = Modifier.weight(1f),
                icon = { TrophyRankIcon(size = 14.dp, tint = p.textSecondary) },
                title = "Tier #${summary.rank.ordinal + 1}",
                value = summary.rank.displayName,
                sub = "${summary.rankScore} XT score"
            )
        }
    }
}

@Composable
private fun XtAchievementsPage(
    summary: XiTrueSummary,
    modifier: Modifier = Modifier
) {
    val p = LocalYPlayPalette.current
    val items = remember(summary) { XiTrueEngine.computeAchievements(summary) }
    val unlockedCount = items.count { it.unlocked }

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Achievements",
                color = p.textPrimary,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold
            )
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(p.accentSoft)
                    .padding(horizontal = 10.dp, vertical = 4.dp)
            ) {
                Text(
                    text = "$unlockedCount / ${items.size} unlocked",
                    color = p.accentText,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            val row1 = items.take(2)
            val row2 = items.drop(2).take(2)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                row1.forEach { ach ->
                    XtAchievementTile(ach = ach, modifier = Modifier.weight(1f))
                }
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                row2.forEach { ach ->
                    XtAchievementTile(ach = ach, modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun XtAchievementTile(
    ach: XiTrueEngine.XtAchievement,
    modifier: Modifier = Modifier
) {
    val p = LocalYPlayPalette.current
    val shape = RoundedCornerShape(22.dp)
    Column(
        modifier = modifier
            .fillMaxSize()
            .clip(shape)
            .background(if (p.isDark) Color(0xFF0E0F14) else p.surfaceSolid)
            .border(
                width = 0.85.dp,
                color = if (ach.unlocked) p.accent.copy(alpha = 0.38f) else p.border,
                shape = shape
            )
            .yDotMatrixTexture(
                dotColor = if (p.isDark) Color.White else p.textSecondary,
                alpha = if (p.isDark) 0.05f else 0.045f,
                animated = false,
                accentColor = if (ach.unlocked) BENTO_CORAL_RED else p.accent
            )
            .padding(16.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            TrophyRankIcon(
                size = 20.dp,
                tint = if (ach.unlocked) (if (p.isDark) BENTO_CORAL_RED else p.accentText) else p.textMuted
            )
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(if (ach.unlocked) p.accentSoft else p.input)
                    .padding(horizontal = 8.dp, vertical = 2.dp)
            ) {
                Text(
                    text = if (ach.unlocked) "Done" else "Locked",
                    color = if (ach.unlocked) p.accentText else p.textMuted,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = ach.title,
                color = p.textPrimary,
                fontSize = 14.5.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = ach.progressLabel,
                color = if (ach.unlocked) p.accentText else p.textSecondary,
                fontSize = 11.5.sp,
                style = TextStyle(fontFeatureSettings = "tnum"),
                maxLines = 1
            )
        }
    }
}

@Composable
private fun XtNextTierBenefitsPage(
    summary: XiTrueSummary,
    selectedSkinId: String,
    lockedSkinMsg: String?,
    showTierStrip: Boolean,
    onSelectSkin: (XiTrueRank) -> Unit,
    modifier: Modifier = Modifier
) {
    val p = LocalYPlayPalette.current
    val nextBenefits = remember(summary) { XiTrueEngine.nextTierBenefitsFor(summary) }
    val missions = remember(summary) { XiTrueEngine.nextTierMissionsFor(summary) }
    val tierFrac = if (summary.nextRank == null) 1f else summary.rankProgressFraction.coerceIn(0f, 1f)
    val tierPct = (tierFrac * 100f).roundToInt()

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Next Tier Benefits + Missions Hero Card (Top-right dots + shine smear + thin outline, zero glow)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .clip(RoundedCornerShape(24.dp))
                .background(if (p.isDark) Color(0xFF110B0E) else p.surfaceSolid)
                .border(
                    0.85.dp,
                    if (p.isDark) p.accent.copy(alpha = 0.26f) else p.border,
                    RoundedCornerShape(24.dp)
                )
                .yDotMatrixTexture(
                    dotColor = if (p.isDark) Color.White else p.textSecondary,
                    alpha = if (p.isDark) 0.055f else 0.05f,
                    animated = false,
                    accentColor = if (p.isDark) BENTO_CORAL_RED else p.accent
                )
                .yCardShineSmear(enabled = true, isDark = p.isDark)
                .padding(horizontal = 18.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    TierBadgeIcon(
                        tierOrdinal = (nextBenefits?.nextTierNumber ?: XiTrueRank.entries.size) - 1,
                        unlocked = summary.nextRank == null,
                        animateShine = true,
                        isDarkSurface = p.isDark,
                        size = 36.dp
                    )
                    Column {
                        Text(
                            text = "Next tier benefits",
                            color = p.textSecondary,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = nextBenefits?.let { "Tier #${it.nextTierNumber} · ${it.nextTierName}" } ?: "Purple Ruby Max Tier",
                            color = p.textPrimary,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
                Text(
                    text = "$tierPct%",
                    color = if (p.isDark) BENTO_CORAL_RED else p.accentText,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.ExtraBold,
                    style = TextStyle(fontFeatureSettings = "tnum")
                )
            }

            // Shorter inset progress bar with XT remaining caption
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(7.dp)
                        .clip(CircleShape)
                        .background(p.border.copy(alpha = 0.45f))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(tierFrac.coerceAtLeast(0.06f))
                            .height(7.dp)
                            .clip(CircleShape)
                            .background(if (p.isDark) BENTO_CORAL_RED else p.accent)
                    )
                }
                Text(
                    text = nextBenefits?.let { "${it.pointsNeeded} XT left" } ?: "Maxed",
                    color = p.textSecondary,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    style = TextStyle(fontFeatureSettings = "tnum")
                )
            }

            // Unlocks
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                val lines = nextBenefits?.benefits ?: summary.unlockedRewards.takeLast(2)
                lines.forEach { perk ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(7.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(5.dp)
                                .clip(CircleShape)
                                .background(if (p.isDark) BENTO_CORAL_RED else p.accent)
                        )
                        Text(
                            text = perk,
                            color = p.textPrimary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            // Missions to go to Next Tier
            if (missions.isNotEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(if (p.isDark) Color.White.copy(alpha = 0.05f) else p.input)
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Text(
                        text = "Missions to reach Tier #${nextBenefits?.nextTierNumber ?: XiTrueRank.entries.size}",
                        color = p.textSecondary,
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Bold
                    )
                    missions.forEach { m ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = m.title,
                                color = p.textPrimary,
                                fontSize = 11.5.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f).padding(end = 8.dp)
                            )
                            Text(
                                text = m.rewardBadge,
                                color = p.accentText,
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Bold,
                                style = TextStyle(fontFeatureSettings = "tnum")
                            )
                        }
                    }
                }
            }
        }

        if (showTierStrip) {
            XtTierBadgesStrip(
                summary = summary,
                selectedSkinId = selectedSkinId,
                lockedSkinMsg = lockedSkinMsg,
                onSelectSkin = onSelectSkin
            )
        }
    }
}

@Composable
internal fun XtTierBadgesStrip(
    summary: XiTrueSummary,
    selectedSkinId: String,
    lockedSkinMsg: String?,
    onSelectSkin: (XiTrueRank) -> Unit,
    modifier: Modifier = Modifier
) {
    val p = LocalYPlayPalette.current
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(5.dp)) {
        AnimatedVisibility(visible = lockedSkinMsg != null, enter = fadeIn(), exit = fadeOut()) {
            lockedSkinMsg?.let { msg ->
                Text(
                    text = msg,
                    color = p.accentText,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            XiTrueRank.entries.forEach { tier ->
                val unlocked = summary.rank.ordinal >= tier.ordinal
                val selected = selectedSkinId == tier.skinId
                val (sTop, sBot) = xtSkinColors(tier.skinId, p.isDark)
                Column(
                    modifier = Modifier
                        .width(74.dp)
                        .height(58.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Brush.linearGradient(listOf(sTop, sBot)))
                        .border(
                            width = if (selected) 1.35.dp else 0.75.dp,
                            color = if (selected) p.accent else p.border,
                            shape = RoundedCornerShape(12.dp)
                        )
                        .yPressScaleClickable { onSelectSkin(tier) }
                        .padding(horizontal = 5.dp, vertical = 5.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    TierBadgeIcon(
                        tierOrdinal = tier.ordinal,
                        unlocked = unlocked,
                        animateShine = unlocked && selected,
                        isDarkSurface = p.isDark,
                        size = 24.dp
                    )
                    if (unlocked) {
                        Text(
                            text = tier.displayName,
                            color = p.textPrimary,
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    } else {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            SmallLockIcon(size = 9.dp, tint = p.textMuted, contentDescription = null)
                            Text(
                                text = "${tier.minScore}",
                                color = p.textMuted,
                                fontSize = 9.5.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun XtMiniVignetteTile(
    modifier: Modifier = Modifier,
    icon: @Composable () -> Unit,
    title: String,
    value: String,
    sub: String
) {
    val p = LocalYPlayPalette.current
    val shape = RoundedCornerShape(22.dp)
    Column(
        modifier = modifier
            .height(104.dp)
            .clip(shape)
            .background(if (p.isDark) Color(0xFF0E0F14) else p.surfaceSolid)
            .border(0.85.dp, p.border, shape)
            .padding(14.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            icon()
            Text(title, color = p.textSecondary, fontSize = 12.sp, fontWeight = FontWeight.Medium)
        }
        Text(
            text = value,
            color = if (p.isDark) BENTO_CORAL_RED else p.accentText,
            fontSize = 22.sp,
            fontWeight = FontWeight.Bold,
            style = TextStyle(fontFeatureSettings = "tnum"),
            maxLines = 1
        )
        Text(sub, color = p.textMuted, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/**
 * Full-screen swipeable XiTrue Card sheet (non-scrollable horizontal morph deck).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun XiTrueCardSheetHost(
    visible: Boolean,
    summary: XiTrueSummary,
    settings: YPlaySettings,
    controller: YPlayController,
    onDismiss: () -> Unit,
    topPlayedItem: XtTopPlayedPreview? = null,
    userIdTag: String = ""
) {
    if (!visible) return

    val p = LocalYPlayPalette.current
    val ctx = LocalContext.current
    var showRenameDialog by remember { mutableStateOf(false) }
    var showSharePictureSheet by remember { mutableStateOf(false) }
    var showPrivateCardDialog by remember { mutableStateOf(false) }
    var selectedExpiry by remember { mutableStateOf(XiTrueExpiryMode.HOURS_24) }
    var showQrPreview by remember { mutableStateOf(false) }

    val memberSinceLabel = rememberMemberSinceLabel()

    val topPlayedBmp by rememberWebpThumbnailState(
        sourceUrl = topPlayedItem?.sourceUrl.orEmpty(),
        thumbUrl = topPlayedItem?.thumbUrl.orEmpty(),
        isLocal = topPlayedItem?.isLocal ?: false
    )

    val haptics = rememberYHaptics()
    val stripScope = rememberCoroutineScope()
    var stripLockedMsg by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(stripLockedMsg) {
        if (stripLockedMsg != null) {
            delay(2500L)
            stripLockedMsg = null
        }
    }

    val sheetBg = p.bg
    val chromePillBg = if (p.isDark) Color(0xFF14151B) else p.surfaceSolid
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = sheetBg,
        dragHandle = null
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.86f)
                .background(sheetBg)
                .navigationBarsPadding()
                .padding(horizontal = YTokens.Space16, vertical = YTokens.Space12),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Top Header Chrome
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(CircleShape)
                        .background(chromePillBg)
                        .border(0.85.dp, p.border, CircleShape)
                        .yPressScaleClickable {
                            onDismiss()
                            controller.setShowXiTrueScanner(true)
                        },
                    contentAlignment = Alignment.Center
                ) {
                    QrScanIcon(size = 18.dp, tint = p.textPrimary, contentDescription = "Scan XT Card")
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    YPlayBrandMark(modifier = Modifier.size(18.dp), accent = p.accent, showBadgeBackdrop = false)
                    YPlayWordmarkText(fontSize = 17.sp)
                    Text("· XiTrue", color = p.textSecondary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                }

                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(CircleShape)
                        .background(chromePillBg)
                        .border(0.85.dp, p.border, CircleShape)
                        .yPressScaleClickable { onDismiss() },
                    contentAlignment = Alignment.Center
                ) {
                    CloseIcon(size = 16.dp, tint = p.textPrimary, contentDescription = "Close")
                }
            }

            // Compact Identity Strip (User Avatar + Thin Sans-Serif Name + Tier Badge + Top-Played Square Thumb)
            val (gradTop, gradBottom) = xtSkinColors(settings.selectedXtSkin, p.isDark)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(Brush.linearGradient(listOf(gradTop, gradBottom)))
                    .border(
                        0.85.dp,
                        if (p.isDark) p.accent.copy(alpha = 0.28f) else p.border,
                        RoundedCornerShape(20.dp)
                    )
                    .clickable { showRenameDialog = true }
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                YProfileAvatarBadge(
                    displayName = settings.xitrueDisplayName,
                    avatarPath = settings.profileAvatarPath,
                    size = 44.dp,
                    modifier = Modifier.border(1.dp, p.accent.copy(alpha = 0.55f), CircleShape)
                )
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = settings.xitrueDisplayName.ifBlank { "Y Play User" },
                        color = p.textPrimary,
                        fontSize = 18.sp,
                        fontFamily = FontFamily.SansSerif,
                        fontWeight = FontWeight.Light,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = buildString {
                            append("Tier #${summary.rank.ordinal + 1} ${summary.rank.displayName}")
                            if (userIdTag.isNotBlank()) append(" · $userIdTag")
                        },
                        color = p.textSecondary,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Box(
                    modifier = Modifier
                        .size(46.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(p.input)
                        .border(0.85.dp, p.border, RoundedCornerShape(12.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    if (topPlayedBmp != null) {
                        Image(
                            bitmap = topPlayedBmp!!,
                            contentDescription = topPlayedItem?.title ?: "Top played",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        PlayTriangleIcon(size = 16.dp, tint = p.accentText)
                    }
                }
            }

            // Swipeable 3-page Morph Deck (Highest Watch / Achievements / Next Tier)
            XtSwipeableMorphDeck(
                summary = summary,
                settings = settings,
                userIdTag = userIdTag,
                controller = controller,
                showTierStripOnNextPage = false,
                modifier = Modifier.weight(1f)
            )

            // Visible 7-Tier 3D Material Badges Strip right below deck
            XtTierBadgesStrip(
                summary = summary,
                selectedSkinId = settings.selectedXtSkin,
                lockedSkinMsg = stripLockedMsg,
                onSelectSkin = { tier ->
                    val unlocked = summary.rank.ordinal >= tier.ordinal
                    if (unlocked) {
                        stripLockedMsg = null
                        controller.settingsStore.update { it.copy(selectedXtSkin = tier.skinId) }
                    } else {
                        stripScope.launch {
                            haptics.tick()
                        }
                        val needed = (tier.minScore - summary.rankScore).coerceAtLeast(1)
                        stripLockedMsg = "Locked · Reach Tier #${tier.ordinal + 1} (${tier.displayName}, $needed XT left)"
                    }
                }
            )

            // Bottom Dual Share Actions
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                YGhostChip(
                    label = "Private .html",
                    onClick = { showPrivateCardDialog = true }
                )
                YAccentButton(
                    text = "Share Card PNG",
                    modifier = Modifier.weight(1f),
                    onClick = { showSharePictureSheet = true }
                )
            }
        }
    }

    if (showRenameDialog) {
        var nameInput by remember { mutableStateOf(settings.xitrueDisplayName) }
        AlertDialog(
            onDismissRequest = { showRenameDialog = false },
            title = { Text("Card name") },
            text = {
                OutlinedTextField(
                    value = nameInput,
                    onValueChange = { nameInput = it.take(28) },
                    singleLine = true,
                    label = { Text("Display name") }
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        controller.settingsStore.update { it.copy(xitrueDisplayName = nameInput) }
                        showRenameDialog = false
                    }
                ) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { showRenameDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showPrivateCardDialog) {
        AlertDialog(
            onDismissRequest = { showPrivateCardDialog = false },
            title = { Text("Private offline card") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Expires offline without timers shown:")
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        XiTrueExpiryMode.entries.forEach { mode ->
                            YGhostChip(
                                label = mode.label,
                                selected = selectedExpiry == mode,
                                onClick = { selectedExpiry = mode }
                            )
                        }
                    }
                    if (showQrPreview) {
                        val qrBmp = remember(summary.rankScore, selectedExpiry, settings.xitrueDisplayName) {
                            val payload = controller.buildXiTruePayload(summary, selectedExpiry)
                            XiTrueQrCodec.buildQrBitmap(PlainPlaceholderCodec.toDeepLink(payload), sizePx = 320)
                        }
                        if (qrBmp != null) {
                            Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                                Image(
                                    bitmap = qrBmp.asImageBitmap(),
                                    contentDescription = "Private XiTrue QR",
                                    modifier = Modifier.size(160.dp).clip(RoundedCornerShape(14.dp))
                                )
                            }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        YGhostChip(
                            label = if (showQrPreview) "Hide QR" else "Show QR",
                            selected = showQrPreview,
                            onClick = { showQrPreview = !showQrPreview }
                        )
                        YGhostChip(
                            label = "Share .html",
                            selected = true,
                            onClick = {
                                showPrivateCardDialog = false
                                controller.shareXiTrueCardHtml(summary, selectedExpiry)
                            }
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showPrivateCardDialog = false }) { Text("Close") }
            }
        )
    }

    if (showSharePictureSheet) {
        XiTrueSharePictureSheet(
            summary = summary,
            settings = settings,
            memberSinceLabel = memberSinceLabel,
            controller = controller,
            onDismiss = { showSharePictureSheet = false }
        )
    }
}

@Composable
internal fun rememberMemberSinceLabel(): String {
    val ctx = LocalContext.current
    return remember(ctx) {
        val ms = runCatching {
            @Suppress("DEPRECATION")
            ctx.packageManager.getPackageInfo(ctx.packageName, 0).firstInstallTime
        }.getOrDefault(System.currentTimeMillis())
        SimpleDateFormat("MMM yyyy", Locale.US).format(Date(ms))
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun XiTrueSharePictureSheet(
    summary: XiTrueSummary,
    settings: YPlaySettings,
    memberSinceLabel: String,
    controller: YPlayController,
    onDismiss: () -> Unit
) {
    val p = LocalYPlayPalette.current
    var aspect by remember { mutableStateOf(ShareAspectFormat.STORY_9_16) }
    var isLightCard by remember(p.isDark) { mutableStateOf(!p.isDark) }
    var showName by remember { mutableStateOf(true) }
    var selectedStats by remember {
        mutableStateOf(
            listOf(ShareStatOption.WATCH, ShareStatOption.STREAK, ShareStatOption.PLAYS)
        )
    }
    val config = remember(
        aspect,
        isLightCard,
        showName,
        selectedStats,
        settings.selectedXtSkin,
        memberSinceLabel,
        settings.profileHandle
    ) {
        XiTrueShareConfig(
            aspect = aspect,
            showDisplayName = showName,
            selectedStats = selectedStats,
            skinId = settings.selectedXtSkin,
            memberSinceLabel = memberSinceLabel,
            profileHandle = settings.profileHandle,
            isLightTheme = isLightCard
        )
    }
    val previewBmp by produceState<Bitmap?>(
        initialValue = null,
        key1 = config,
        key2 = summary.rankScore,
        key3 = settings.xitrueDisplayName + "|" + settings.profileAvatarPath
    ) {
        value = withContext(Dispatchers.Default) {
            val avatarBmp = if (config.showDisplayName) {
                XiTrueSharePictureRenderer.decodeAvatarForCard(settings.profileAvatarPath)
            } else null
            try {
                XiTrueSharePictureRenderer.renderBitmap(
                    summary = summary,
                    displayName = settings.xitrueDisplayName,
                    config = config,
                    avatarBitmap = avatarBmp
                )
            } finally {
                avatarBmp?.recycle()
            }
        }
    }

    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = p.surfaceSolid
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = YTokens.Space16, vertical = YTokens.Space12),
            verticalArrangement = Arrangement.spacedBy(YTokens.Space12)
        ) {
            Text(
                text = "Share card PNG",
                color = p.textPrimary,
                fontSize = YTokens.TextDisplay,
                fontWeight = FontWeight.Bold
            )

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(YTokens.Space8),
                verticalArrangement = Arrangement.spacedBy(YTokens.Space8)
            ) {
                ShareAspectFormat.entries.forEach { fmt ->
                    YGhostChip(
                        label = fmt.label,
                        selected = aspect == fmt,
                        onClick = { aspect = fmt }
                    )
                }
                YGhostChip(
                    label = "Dark",
                    selected = !isLightCard,
                    onClick = { isLightCard = false }
                )
                YGhostChip(
                    label = "Light",
                    selected = isLightCard,
                    onClick = { isLightCard = true }
                )
            }

            Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                val aspectRatio = aspect.widthPx.toFloat() / aspect.heightPx.toFloat()
                val frameShape = RoundedCornerShape(YTokens.RadiusInner)
                val frameMod = Modifier
                    .width(if (aspect == ShareAspectFormat.STORY_9_16) 216.dp else 252.dp)
                    .aspectRatio(aspectRatio)
                    .clip(frameShape)
                    .background(if (isLightCard) Color(0xFFF3F5F8) else Color(0xFF050507))
                    .border(0.85.dp, p.border, frameShape)
                val bmp = previewBmp
                if (bmp != null) {
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = "Share card PNG preview",
                        contentScale = ContentScale.Fit,
                        modifier = frameMod
                    )
                } else {
                    Box(modifier = frameMod, contentAlignment = Alignment.Center) {
                        Text("Rendering PNG...", color = p.textSecondary, fontSize = 12.sp)
                    }
                }
            }

            YToggleRow(title = "Show name on card", checked = showName, onCheckedChange = { showName = it })

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ShareStatOption.entries.forEach { opt ->
                    val active = opt in selectedStats
                    YGhostChip(
                        label = opt.label,
                        selected = active,
                        onClick = {
                            selectedStats = if (active) {
                                if (selectedStats.size > 1) selectedStats - opt else selectedStats
                            } else {
                                if (selectedStats.size < XiTrueShareConfig.MAX_SHARED_STATS) {
                                    selectedStats + opt
                                } else {
                                    selectedStats.drop(1) + opt
                                }
                            }
                        }
                    )
                }
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(YTokens.Space8)) {
                YAccentButton(
                    text = "Share PNG",
                    modifier = Modifier.weight(1f),
                    onClick = { controller.shareXiTruePicture(summary, config) }
                )
                YGhostChip(
                    label = "Save PNG",
                    onClick = { controller.saveXiTruePictureToGallery(summary, config) }
                )
            }
            Spacer(Modifier.height(YTokens.Space12))
        }
    }
}

private fun xtSkinColors(skinId: String, isDark: Boolean = true): Pair<Color, Color> = when (skinId) {
    "carmine_foil" -> if (isDark) Color(0xFF1F222A) to Color(0xFF0E1015) else Color(0xFFF3F5FA) to Color(0xFFE6EAF2)
    "crimson_mesh" -> if (isDark) Color(0xFF281E0F) to Color(0xFF100C07) else Color(0xFFFDF6E4) to Color(0xFFF3E6C4)
    "noir_line" -> if (isDark) Color(0xFF1C2029) to Color(0xFF0D0F14) else Color(0xFFF6F8FC) to Color(0xFFE9EEF7)
    "royal_sigil" -> if (isDark) Color(0xFF12212E) to Color(0xFF090F16) else Color(0xFFF0F9FF) to Color(0xFFDCF0FC)
    "ruby_core" -> if (isDark) Color(0xFF2D0B12) to Color(0xFF0F080B) else Color(0xFFFFF3F5) to Color(0xFFFCE4E9)
    "purple_ruby" -> if (isDark) Color(0xFF260E31) to Color(0xFF0E0814) else Color(0xFFFAF2FF) to Color(0xFFF1E2FC)
    else -> if (isDark) Color(0xFF1C1410) to Color(0xFF0D0A08) else Color(0xFFFAF5F0) to Color(0xFFF0E6DC)
}
