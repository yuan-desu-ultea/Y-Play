package com.yplay.player.ui.screens

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.yplay.player.data.XiTrueEngine
import com.yplay.player.data.XiTrueRank
import com.yplay.player.data.XiTrueSummary
import com.yplay.player.data.YPlaySettings
import com.yplay.player.ui.components.XiTrueAnimatedBadge
import com.yplay.player.ui.components.XiTrueRankThemes
import com.yplay.player.ui.components.XiTrueRankVisualPalette
import com.yplay.player.ui.components.XtWatchHeatmapCanvas
import com.yplay.player.ui.components.YDivider
import com.yplay.player.ui.components.YGhostChip
import com.yplay.player.ui.components.YMatteCard
import com.yplay.player.ui.components.YSectionLabel
import com.yplay.player.ui.icons.CloseIcon
import com.yplay.player.ui.icons.DiagonalTrendArrowIcon
import com.yplay.player.ui.icons.QrScanIcon
import com.yplay.player.ui.icons.RecapSparkIcon
import com.yplay.player.ui.icons.SmallLockIcon
import com.yplay.player.ui.icons.TrophyRankIcon
import com.yplay.player.ui.icons.YSpring
import com.yplay.player.ui.icons.YSpringFeel
import com.yplay.player.ui.icons.rememberReducedMotion
import com.yplay.player.ui.icons.rememberYHaptics
import com.yplay.player.ui.state.YPlayController
import com.yplay.player.ui.theme.LocalYPlayPalette
import com.yplay.player.ui.theme.YTokens
import com.yplay.player.xitrue.ShareAspectFormat
import com.yplay.player.xitrue.ShareStatOption
import com.yplay.player.xitrue.XiTrueExpiryMode
import com.yplay.player.xitrue.XiTrueQrCodec
import com.yplay.player.xitrue.XiTrueShareConfig
import com.yplay.player.xitrue.XiTrueSharePictureRenderer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.NumberFormat
import java.util.Locale

data class XtTopPlayedPreview(
    val title: String,
    val sourceUrl: String,
    val thumbUrl: String,
    val isLocal: Boolean
)

/**
 * Shared 3-page swipe deck with spring transitions and unified 8-rank palette:
 * - Page 0: Official XT Card (Header, Badge + Highest Watch, Progress Bar, 3 Stats, 34x7 Heatmap, QR Footer)
 * - Page 1: Tasks & Perks (4 Current Rank Tasks + 4 Next Tier Missions + Achievements)
 * - Page 2: All 8 Ranks (Wood..Crimson pre-rendered badges + watch targets + theme selector)
 */
@Composable
internal fun XtSwipeableMorphDeck(
    summary: XiTrueSummary,
    settings: YPlaySettings,
    userIdTag: String,
    controller: YPlayController,
    modifier: Modifier = Modifier,
    tabLabels: List<String> = listOf("XT Card", "Tasks", "Ranks"),
    showTierStripOnNextPage: Boolean = true,
    firstPageOverride: (@Composable (Modifier) -> Unit)? = null,
    onOpenSharePicture: (() -> Unit)? = null
) {
    val p = LocalYPlayPalette.current
    val context = LocalContext.current
    val haptics = rememberYHaptics()
    val reducedMotion = rememberReducedMotion()
    val scope = rememberCoroutineScope()
    val effectiveTabLabels = remember(tabLabels, firstPageOverride) {
        if (firstPageOverride == null && tabLabels.size == 3) listOf("Overview", "Infographic", "Tasks", "Ranks")
        else tabLabels
    }
    val pagerState = rememberPagerState(initialPage = 0, pageCount = { effectiveTabLabels.size })
    val xitrueBuckets by controller.xitrueBuckets.collectAsState()
    val heatmap = remember(xitrueBuckets) {
        XiTrueEngine.buildHeatmapGrid(xitrueBuckets, weeks = 34)
    }

    val claimPrefs = remember(context) { context.getSharedPreferences("aunix_xt_claims", android.content.Context.MODE_PRIVATE) }
    var claimedKeys by remember {
        mutableStateOf(claimPrefs.getStringSet("claimed_tasks", emptySet())?.toSet().orEmpty())
    }
    val claimTask: (String) -> Unit = { key ->
        val next = claimedKeys + key
        claimedKeys = next
        claimPrefs.edit().putStringSet("claimed_tasks", next).apply()
        haptics.click()
        controller.showToast("Reward claimed!")
    }
    val claimAllTasks: (List<String>) -> Unit = { keys ->
        val next = claimedKeys + keys
        claimedKeys = next
        claimPrefs.edit().putStringSet("claimed_tasks", next).apply()
        haptics.click()
        controller.showToast("Claimed ${keys.size} rewards!")
    }

    val effectiveRank = remember(summary.rank, settings.selectedXtSkin) {
        if (settings.selectedXtSkin.isBlank() || settings.selectedXtSkin == "rank_auto") {
            summary.rank
        } else {
            val chosen = XiTrueRank.fromNameOrLegacy(settings.selectedXtSkin)
            if (chosen.ordinal <= summary.rank.ordinal) chosen else summary.rank
        }
    }
    val rankPalette = XiTrueRankThemes.rememberAnimatedPalette(effectiveRank, p.isDark)

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // YT-style glowing crimson underline tabs matching 24_XiTrueHub.png
        com.yplay.player.ui.components.YUnderlineTabs(
            options = effectiveTabLabels,
            selectedIndex = pagerState.currentPage.coerceIn(0, (effectiveTabLabels.size - 1).coerceAtLeast(0)),
            onSelect = { idx ->
                haptics.tick()
                scope.launch {
                    if (reducedMotion) pagerState.scrollToPage(idx)
                    else pagerState.animateScrollToPage(idx, animationSpec = YSpring.spec(YSpringFeel.Smooth))
                }
            }
        )

        val hasOverride = firstPageOverride != null
        val pagerModifier = if (hasOverride) {
            Modifier
                .fillMaxWidth()
                .weight(1f)
        } else {
            Modifier.fillMaxWidth()
        }

        HorizontalPager(
            state = pagerState,
            modifier = pagerModifier,
            beyondViewportPageCount = 2,
            pageSpacing = 12.dp
        ) { pageIdx ->
            val innerPageScroll = if (hasOverride) Modifier.fillMaxSize().verticalScroll(rememberScrollState()) else Modifier.fillMaxWidth()
            val showInfographic = firstPageOverride == null
            when {
                pageIdx == 0 -> {
                    if (firstPageOverride != null) {
                        firstPageOverride(Modifier.fillMaxSize())
                    } else {
                        XtOfficialCardPage(
                            summary = summary,
                            settings = settings,
                            effectiveRank = effectiveRank,
                            rankPalette = rankPalette,
                            heatmap = heatmap,
                            isActivePage = pagerState.currentPage == 0,
                            onOpenSharePicture = onOpenSharePicture
                        )
                    }
                }
                showInfographic && pageIdx == 1 -> Box(modifier = innerPageScroll) {
                    XtInfographicPage(
                        summary = summary,
                        heatmap = heatmap,
                        rankPalette = rankPalette
                    )
                }
                (showInfographic && pageIdx == 2) || (!showInfographic && pageIdx == 1) -> Box(modifier = innerPageScroll) {
                    XtTasksAndAchievementsPage(
                        summary = summary,
                        rankPalette = rankPalette,
                        claimedKeys = claimedKeys,
                        onClaimTask = claimTask,
                        onClaimAll = claimAllTasks,
                        onShareXt = {
                            onOpenSharePicture?.invoke() ?: controller.shareXiTrueCardHtml(summary, XiTrueExpiryMode.HOURS_24)
                        }
                    )
                }
                else -> Box(modifier = innerPageScroll) {
                    XtAllRanksGalleryPage(
                        summary = summary,
                        selectedSkinId = settings.selectedXtSkin,
                        rankPalette = rankPalette,
                        showTierStrip = showTierStripOnNextPage,
                        onSelectSkin = { skinId ->
                            haptics.tick()
                            controller.settingsStore.update { it.copy(selectedXtSkin = skinId) }
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun XtOfficialCardPage(
    summary: XiTrueSummary,
    settings: YPlaySettings,
    effectiveRank: XiTrueRank,
    rankPalette: XiTrueRankVisualPalette,
    heatmap: XiTrueEngine.XtHeatmapGrid,
    isActivePage: Boolean,
    onOpenSharePicture: (() -> Unit)? = null
) {
    val p = LocalYPlayPalette.current
    val reducedMotion = rememberReducedMotion()
    val intFmt = remember { NumberFormat.getIntegerInstance(Locale.US) }

    val avatarBmp = rememberProfileAvatarImage(settings.profileAvatarPath)
    val qrBitmap = remember {
        XiTrueQrCodec.buildPublicShareQrBitmap(XiTrueSharePictureRenderer.GET_YPLAY_URL, 220)?.asImageBitmap()
    }
    val progressAnim by animateFloatAsState(
        targetValue = if (summary.nextRank == null) 1f else summary.rankProgress.coerceIn(0f, 1f),
        animationSpec = if (reducedMotion) snap() else YSpring.spec(YSpringFeel.Smooth),
        label = "xtCardProgress"
    )

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Main XT Card matching exact 7-band layout + safe internal/external margins
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(YTokens.RadiusOuter))
                .background(Brush.verticalGradient(listOf(rankPalette.cardTop, rankPalette.cardBottom)))
                .border(1.dp, rankPalette.cardBorder, RoundedCornerShape(YTokens.RadiusOuter))
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // 1. Header: Avatar, Name, Handle · Since, Tier Pill + Points
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(rankPalette.pillBg)
                        .border(1.5.dp, rankPalette.main.copy(alpha = 0.72f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    if (avatarBmp != null) {
                        Image(
                            bitmap = avatarBmp,
                            contentDescription = "Profile avatar",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        val initials = settings.xitrueDisplayName.trim().split(" ")
                            .filter { it.isNotBlank() }.take(2)
                            .joinToString("") { it.first().uppercaseChar().toString() }
                            .ifBlank { "YP" }
                        Text(
                            text = initials,
                            color = p.textPrimary,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = settings.xitrueDisplayName.ifBlank { "AUNIX User" },
                        color = p.textPrimary,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val meta = buildString {
                        if (settings.profileHandle.isNotBlank()) append("${settings.profileHandle} · ")
                        append("Since ${summary.formattedSinceMonthYear()}")
                    }
                    Text(
                        text = meta,
                        color = p.textMuted,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Column(
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(rankPalette.pillBg)
                            .border(1.dp, rankPalette.pillBorder, CircleShape)
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = "Tier #${summary.rank.ordinal + 1} · ${summary.rank.displayName}",
                            color = rankPalette.pillText,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                    }
                    Text(
                        text = "${intFmt.format(summary.points)} pts",
                        color = p.textPrimary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        style = TextStyle(fontFeatureSettings = "tnum")
                    )
                }
            }

            // 2. Divider
            YDivider()

            // 3. Split Section: Left (Badge + Streak + x/4 badges) | Right (Highest watch + All-time + Best day)
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    modifier = Modifier.weight(0.42f),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    XiTrueAnimatedBadge(
                        rank = summary.rank,
                        size = 86.dp,
                        isActive = isActivePage,
                        showIdleEffects = true,
                        enableTapReplay = true,
                        allowCrimsonEmbers = true
                    )
                    Text(
                        text = "${summary.streakDays}d streak",
                        color = p.textPrimary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "${summary.currentRankBadgesCompleted} / ${summary.currentRankTasksTotal} badges",
                        color = rankPalette.accentText,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                Box(
                    modifier = Modifier
                        .width(1.dp)
                        .height(116.dp)
                        .background(p.divider)
                )

                Column(
                    modifier = Modifier
                        .weight(0.58f)
                        .padding(start = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = "Highest time watched",
                        color = p.textMuted,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val heroWatch = if (summary.totalMinutes >= 120L) {
                        summary.formattedTotalTime()
                    } else {
                        "${intFmt.format(summary.totalMinutes)} mins"
                    }
                    Text(
                        text = heroWatch,
                        color = rankPalette.accentText,
                        fontSize = 24.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = TextStyle(fontFeatureSettings = "tnum")
                    )
                    Text(
                        text = String.format(Locale.US, "%.1f hrs all-time", summary.totalWatchSeconds / 3600.0),
                        color = p.textPrimary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        style = TextStyle(fontFeatureSettings = "tnum")
                    )
                    Text(
                        text = "Best day: ${summary.formattedBestDayHoursAndMinutes()}",
                        color = p.textMuted,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // 4. Progress bar + points remaining label
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(8.dp)
                        .clip(CircleShape)
                        .background(rankPalette.progressTrack)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .fillMaxWidth(progressAnim.coerceAtLeast(0.03f))
                            .clip(CircleShape)
                            .background(rankPalette.progressFill)
                    )
                }
                val remText = summary.nextRank?.let { next ->
                    val rem = (next.minScore - summary.points).coerceAtLeast(1)
                    "${intFmt.format(rem)} pts to ${next.displayName}"
                } ?: "Top rank reached"
                Text(
                    text = remText,
                    color = if (summary.nextRank == null) rankPalette.accentText else p.textMuted,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1
                )
            }

            // 5. Hairline + Stats Row: Watch | Streak | Videos
            YDivider()
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                XtStatCell(
                    value = summary.formattedHoursDecimal(),
                    label = "Watch",
                    modifier = Modifier.weight(1f)
                )
                XtStatCell(
                    value = "${summary.streakDays}d",
                    label = "Streak",
                    modifier = Modifier.weight(1f)
                )
                XtStatCell(
                    value = "${summary.videosCount}",
                    label = "Videos",
                    modifier = Modifier.weight(1f)
                )
            }

            // 6. 34x7 Watch Activity Heatmap
            YDivider()
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Watch activity",
                        color = p.textMuted,
                        fontSize = 12.sp
                    )
                    Text(
                        text = "Today: ${summary.todayMinutes}m",
                        color = rankPalette.accentText,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                XtWatchHeatmapCanvas(
                    heatmap = heatmap,
                    palette = rankPalette,
                    height = 68.dp,
                    playRipple = isActivePage,
                    rippleKey = heatmap.maxDayMinutes
                )
            }
        }

        // 7. Footer QR Block ("Get Y Play" — QR holds GitHub app link ONLY)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(YTokens.RadiusInner))
                .background(p.surfaceSolid)
                .border(1.dp, rankPalette.cardBorder, RoundedCornerShape(YTokens.RadiusInner))
                .clickable(enabled = onOpenSharePicture != null) { onOpenSharePicture?.invoke() }
                .padding(14.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(72.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color.White)
                    .padding(6.dp),
                contentAlignment = Alignment.Center
            ) {
                if (qrBitmap != null) {
                    Image(
                        bitmap = qrBitmap,
                        contentDescription = "Get Y Play QR code",
                        filterQuality = FilterQuality.None,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Text(
                    text = "Get AUNIX",
                    color = p.textPrimary,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Scan QR to download · Zero private keys",
                    color = p.textMuted,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "Tier #${effectiveRank.ordinal + 1} ${effectiveRank.displayName} · Offline stats",
                    color = rankPalette.accentText,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun XtStatCell(value: String, label: String, modifier: Modifier = Modifier) {
    val p = LocalYPlayPalette.current
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(
            text = value,
            color = p.textPrimary,
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold,
            style = TextStyle(fontFeatureSettings = "tnum")
        )
        Text(
            text = label,
            color = p.textMuted,
            fontSize = 12.sp
        )
    }
}

@Composable
private fun XtInfographicPage(
    summary: XiTrueSummary,
    heatmap: XiTrueEngine.XtHeatmapGrid,
    rankPalette: XiTrueRankVisualPalette
) {
    val p = LocalYPlayPalette.current
    val isMono = p.accent == Color.White
    val shares = summary.sourceShares.filter { it.watchSeconds > 0L }.take(4)
    val paletteColors = if (isMono) {
        listOf(Color.White, Color(0xFFD4D4D8), Color(0xFFA1A1AA), Color(0xFF52525B))
    } else {
        listOf(Color(0xFFE50924), Color(0xFF3B82F6), Color(0xFF22C55E), Color(0xFFF59E0B))
    }

    val last7 = remember(heatmap) {
        heatmap.columns.flatten().filter { !it.isFuture }.takeLast(7)
    }
    val maxMin = (last7.maxOfOrNull { it.watchMinutes } ?: 1L).coerceAtLeast(1L)

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Real SQLite Donut Source Breakdown Card (24_XiTrueHub.png)
        YMatteCard(contentPadding = PaddingValues(16.dp)) {
            Text("Source breakdown", color = p.textPrimary, fontSize = 14.5.sp, fontWeight = FontWeight.ExtraBold)
            if (shares.isEmpty()) {
                Text(
                    text = "Play videos or audio streams to populate your source donut chart.",
                    color = p.textSecondary,
                    fontSize = 12.sp
                )
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(18.dp)
                ) {
                    Box(modifier = Modifier.size(104.dp), contentAlignment = Alignment.Center) {
                        Canvas(modifier = Modifier.size(104.dp)) {
                            val strokeW = 14.dp.toPx()
                            val totalPct = shares.sumOf { it.percent.coerceAtLeast(1) }.toFloat().coerceAtLeast(1f)
                            var start = -90f
                            drawArc(
                                color = p.pill,
                                startAngle = 0f,
                                sweepAngle = 360f,
                                useCenter = false,
                                style = androidx.compose.ui.graphics.drawscope.Stroke(width = strokeW)
                            )
                            shares.forEachIndexed { idx, s ->
                                val sweep = (s.percent.coerceAtLeast(1) / totalPct) * 360f
                                drawArc(
                                    color = paletteColors[idx % paletteColors.size],
                                    startAngle = start,
                                    sweepAngle = (sweep - 2f).coerceAtLeast(2f),
                                    useCenter = false,
                                    style = androidx.compose.ui.graphics.drawscope.Stroke(width = strokeW)
                                )
                                start += sweep
                            }
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = summary.formattedHoursDecimal(),
                                color = p.textPrimary,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                            Text("total", color = p.textMuted, fontSize = 10.sp)
                        }
                    }
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        shares.forEachIndexed { idx, s ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                                    Box(
                                        modifier = Modifier
                                            .size(8.dp)
                                            .clip(CircleShape)
                                            .background(paletteColors[idx % paletteColors.size])
                                    )
                                    Text(s.sourceName, color = p.textPrimary, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                                }
                                Text("${s.percent}%", color = p.textSecondary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }

        // Real 7-Day Bar Chart Card
        YMatteCard(contentPadding = PaddingValues(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Last 7 days", color = p.textPrimary, fontSize = 14.5.sp, fontWeight = FontWeight.ExtraBold)
                Text("Today: ${summary.todayMinutes}m", color = rankPalette.accentText, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
            }
            if (last7.isEmpty()) {
                Text("No daily activity yet.", color = p.textSecondary, fontSize = 12.sp)
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth().height(112.dp).padding(top = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.Bottom
                ) {
                    last7.forEach { cell ->
                        val frac = (cell.watchMinutes.toFloat() / maxMin.toFloat()).coerceIn(0.06f, 1f)
                        Column(
                            modifier = Modifier.weight(1f),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f),
                                contentAlignment = Alignment.BottomCenter
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth(0.72f)
                                        .fillMaxHeight(if (cell.watchMinutes > 0L) frac else 0.06f)
                                        .clip(RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp, bottomStart = 2.dp, bottomEnd = 2.dp))
                                        .background(
                                            when {
                                                cell.isToday -> rankPalette.main
                                                cell.watchMinutes > 0L -> rankPalette.heatLevel3
                                                else -> p.pill
                                            }
                                        )
                                )
                            }
                            Text(
                                text = cell.dayKey.takeLast(2),
                                color = if (cell.isToday) p.textPrimary else p.textMuted,
                                fontSize = 10.sp,
                                fontWeight = if (cell.isToday) FontWeight.Bold else FontWeight.Medium
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun XtTasksAndAchievementsPage(
    summary: XiTrueSummary,
    rankPalette: XiTrueRankVisualPalette,
    claimedKeys: Set<String> = emptySet(),
    onClaimTask: (String) -> Unit = {},
    onClaimAll: (List<String>) -> Unit = {},
    onShareXt: () -> Unit
) {
    val p = LocalYPlayPalette.current
    val nextBenefits = remember(summary) { XiTrueEngine.nextTierBenefitsFor(summary) }
    val achievements = remember(summary) { XiTrueEngine.computeAchievements(summary) }
    val claimable = remember(summary.nextRankTasks, claimedKeys) {
        summary.nextRankTasks.filter { it.completed && it.spec.taskKey !in claimedKeys }
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Claim All Banner Card (matches 24_XiTrueHub.png)
        if (claimable.isNotEmpty()) {
            val totalBonus = claimable.sumOf { it.spec.points }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(YTokens.RadiusCard))
                    .background(Brush.linearGradient(listOf(rankPalette.cardTop, rankPalette.cardBottom)))
                    .border(1.dp, rankPalette.cardBorder, RoundedCornerShape(YTokens.RadiusCard))
                    .padding(horizontal = 16.dp, vertical = 13.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "${claimable.size} reward${if (claimable.size == 1) "" else "s"} ready",
                        color = p.textPrimary,
                        fontSize = 14.5.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Text(
                        text = "Claim +$totalBonus points right now",
                        color = p.textSecondary,
                        fontSize = 11.5.sp
                    )
                }
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(rankPalette.main)
                        .clickable { onClaimAll(claimable.map { it.spec.taskKey }) }
                        .padding(horizontal = 14.dp, vertical = 8.dp)
                ) {
                    Text("Claim all", color = Color(0xFF0A0A0C), fontSize = 12.sp, fontWeight = FontWeight.ExtraBold)
                }
            }
        }

        // Next tier missions card (or Crimson mastery checklist)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(YTokens.RadiusOuter))
                .background(Brush.verticalGradient(listOf(rankPalette.cardTop, rankPalette.cardBottom)))
                .border(1.dp, rankPalette.cardBorder, RoundedCornerShape(YTokens.RadiusOuter))
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (nextBenefits != null) {
                            "Missions to reach ${nextBenefits.nextRankName}"
                        } else {
                            "Crimson Sovereign Missions"
                        },
                        color = p.textPrimary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = if (nextBenefits != null) {
                            "${nextBenefits.pointsRemaining} pts left · ${nextBenefits.watchTargetHours}h watch target"
                        } else {
                            "Top rank reached · 10 pts per audible hour"
                        },
                        color = rankPalette.accentText,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
                YGhostChip(label = "Share XT", onClick = onShareXt)
            }

            summary.nextRankTasks.forEach { prog ->
                val done = prog.completed
                val isClaimed = prog.spec.taskKey in claimedKeys
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(YTokens.RadiusChip))
                        .background(p.surfaceSolid.copy(alpha = 0.72f))
                        .border(
                            1.dp,
                            if (done) rankPalette.pillBorder else p.divider,
                            RoundedCornerShape(YTokens.RadiusChip)
                        )
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (done) {
                        TrophyRankIcon(size = 18.dp, tint = rankPalette.accentText)
                    } else {
                        SmallLockIcon(size = 16.dp, tint = p.textMuted)
                    }
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                        Text(
                            text = prog.spec.title,
                            color = p.textPrimary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = prog.spec.subtitle,
                            color = p.textMuted,
                            fontSize = 11.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (done && !isClaimed) {
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(rankPalette.main)
                                .clickable { onClaimTask(prog.spec.taskKey) }
                                .padding(horizontal = 11.dp, vertical = 5.dp)
                        ) {
                            Text("Claim", color = Color(0xFF0A0A0C), fontSize = 11.sp, fontWeight = FontWeight.ExtraBold)
                        }
                    } else {
                        Column(horizontalAlignment = Alignment.End) {
                            if (prog.spec.points > 0) {
                                Text(
                                    text = "+${prog.spec.points} pts",
                                    color = if (done) rankPalette.accentText else p.textPrimary,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Text(
                                text = when {
                                    isClaimed -> "Claimed"
                                    done -> "Done"
                                    prog.spec.targetValue > 1 -> "${prog.currentValue}/${prog.spec.targetValue}"
                                    else -> "Open"
                                },
                                color = if (done) rankPalette.accentText else p.textMuted,
                                fontSize = 11.sp
                            )
                        }
                    }
                }
            }
        }

        // Highlights grid
        YMatteCard(contentPadding = PaddingValues(14.dp)) {
            YSectionLabel("Milestones (${summary.watchPoints} watch pts · ${summary.taskPoints} task pts)")
            achievements.forEach { ach ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (ach.unlocked) {
                            RecapSparkIcon(size = 16.dp, tint = rankPalette.accentText)
                        } else {
                            SmallLockIcon(size = 15.dp, tint = p.textMuted)
                        }
                        Column {
                            Text(ach.title, color = p.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                            Text(ach.detail, color = p.textMuted, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    Text(
                        text = ach.progressLabel,
                        color = if (ach.unlocked) rankPalette.accentText else p.textMuted,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}

@Composable
private fun XtAllRanksGalleryPage(
    summary: XiTrueSummary,
    selectedSkinId: String,
    rankPalette: XiTrueRankVisualPalette,
    showTierStrip: Boolean,
    onSelectSkin: (String) -> Unit
) {
    val p = LocalYPlayPalette.current
    val intFmt = remember { NumberFormat.getIntegerInstance(Locale.US) }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        YMatteCard(contentPadding = PaddingValues(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "All 8 Rank Badges",
                        color = p.textPrimary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "1 audible hr = 10 pts · Rank never drops",
                        color = p.textMuted,
                        fontSize = 12.sp
                    )
                }
                if (selectedSkinId != "rank_auto") {
                    YGhostChip(label = "Auto Rank", onClick = { onSelectSkin("rank_auto") })
                }
            }

            if (showTierStrip) {
                LazyRow(
                    modifier = Modifier.testTag("xtRanksLazyRow"),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(vertical = 4.dp)
                ) {
                    items(XiTrueRank.entries, key = { it.name }) { tier ->
                        val unlocked = tier.ordinal <= summary.rank.ordinal
                        val active = (selectedSkinId == "rank_auto" && tier == summary.rank) ||
                            selectedSkinId.equals(tier.skinId, ignoreCase = true)
                        val tPal = remember(tier, p.isDark) { XiTrueRankThemes.paletteFor(tier, p.isDark) }
                        Column(
                            modifier = Modifier
                                .width(116.dp)
                                .clip(RoundedCornerShape(YTokens.RadiusInner))
                                .background(if (active) tPal.pillBg else p.surfaceSolid)
                                .border(
                                    width = if (active) 1.5.dp else 1.dp,
                                    color = if (active) tPal.main else p.border,
                                    shape = RoundedCornerShape(YTokens.RadiusInner)
                                )
                                .clickable(enabled = unlocked) { onSelectSkin(tier.skinId) }
                                .padding(10.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                XiTrueAnimatedBadge(
                                    rank = tier,
                                    size = 56.dp,
                                    modifier = if (!unlocked) Modifier.then(Modifier) else Modifier,
                                    isActive = active && unlocked,
                                    showIdleEffects = unlocked && active,
                                    enableTapReplay = unlocked,
                                    allowCrimsonEmbers = false
                                )
                                if (!unlocked) {
                                    Box(
                                        modifier = Modifier
                                            .size(22.dp)
                                            .clip(CircleShape)
                                            .background(Color.Black.copy(alpha = 0.72f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        SmallLockIcon(size = 12.dp, tint = Color.White)
                                    }
                                }
                            }
                            Text(
                                text = "${tier.ordinal + 1}. ${tier.displayName}",
                                color = if (unlocked) tPal.accentText else p.textMuted,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1
                            )
                            Text(
                                text = "${intFmt.format(tier.minScore)} pts · ${tier.watchTargetHours}h",
                                color = p.textMuted,
                                fontSize = 10.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }

        // Current tier benefits + Wood starter tasks
        YMatteCard(contentPadding = PaddingValues(14.dp)) {
            YSectionLabel("Current Tier Tasks (${summary.rank.displayName})")
            summary.currentRankTasks.forEach { prog ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (prog.completed) {
                            TrophyRankIcon(size = 15.dp, tint = rankPalette.accentText)
                        } else {
                            SmallLockIcon(size = 14.dp, tint = p.textMuted)
                        }
                        Text(
                            text = prog.spec.title,
                            color = p.textPrimary,
                            fontSize = 13.sp,
                            fontWeight = if (prog.completed) FontWeight.SemiBold else FontWeight.Normal
                        )
                    }
                    Text(
                        text = if (prog.completed) "Completed" else "${prog.currentValue}/${prog.spec.targetValue}",
                        color = if (prog.completed) rankPalette.accentText else p.textMuted,
                        fontSize = 11.sp
                    )
                }
            }
        }
    }
}

/**
 * Modal full-screen XT Card overlay with spring container-transform expand/collapse motion
 * and fade-only fallback under reduce-motion.
 */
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
    val p = LocalYPlayPalette.current
    val haptics = rememberYHaptics()
    val reducedMotion = rememberReducedMotion()
    var showSharePictureSheet by remember { mutableStateOf(false) }
    var showHtmlExpiryPicker by remember { mutableStateOf(false) }

    LaunchedEffect(visible) {
        if (!visible) {
            showSharePictureSheet = false
            showHtmlExpiryPicker = false
        }
    }

    val enterTrans = if (reducedMotion) {
        fadeIn(androidx.compose.animation.core.tween(160))
    } else {
        scaleIn(initialScale = 0.90f, animationSpec = spring(dampingRatio = 0.78f, stiffness = 360f)) +
            fadeIn(YSpring.spec(YSpringFeel.Snappy))
    }
    val exitTrans = if (reducedMotion) {
        fadeOut(androidx.compose.animation.core.tween(160))
    } else {
        scaleOut(targetScale = 0.92f, animationSpec = spring(dampingRatio = 0.85f, stiffness = 420f)) +
            fadeOut(YSpring.spec(YSpringFeel.Snappy))
    }

    if (visible) {
        var sheetEntered by remember { mutableStateOf(reducedMotion) }
        LaunchedEffect(visible) { sheetEntered = true }
        Dialog(
            onDismissRequest = onDismiss,
            properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
        ) {
            AnimatedVisibility(
                visible = sheetEntered,
                enter = enterTrans,
                exit = exitTrans
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(p.bg.copy(alpha = 0.97f))
                        .statusBarsPadding()
                        .navigationBarsPadding(),
                    contentAlignment = Alignment.TopCenter
                ) {
            Column(
                modifier = Modifier
                    .widthIn(max = YTokens.TabletMaxWidth)
                    .fillMaxSize()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Header: Y PLAY wordmark (red Y) + Scan QR + Close
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = buildAnnotatedString {
                            withStyle(SpanStyle(color = Color(0xFFC61826), fontWeight = FontWeight.ExtraBold)) {
                                append("Y")
                            }
                            withStyle(SpanStyle(color = p.textPrimary, fontWeight = FontWeight.Bold)) {
                                append(" PLAY")
                            }
                        },
                        fontSize = 19.sp,
                        letterSpacing = 0.8.sp
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(p.surfaceSolid)
                                .border(1.dp, p.border, CircleShape)
                                .clickable {
                                    haptics.tick()
                                    onDismiss()
                                    controller.setShowXiTrueScanner(true)
                                }
                                .padding(horizontal = 10.dp, vertical = 7.dp),
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            QrScanIcon(size = 15.dp, tint = p.textPrimary)
                            Text("Scan", color = p.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                        }
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(p.surfaceSolid)
                                .border(1.dp, p.border, CircleShape)
                                .clickable {
                                    haptics.tick()
                                    onDismiss()
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            CloseIcon(size = 16.dp, tint = p.textPrimary, contentDescription = "Close XT Card")
                        }
                    }
                }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    XtSwipeableMorphDeck(
                        summary = summary,
                        settings = settings,
                        userIdTag = userIdTag,
                        controller = controller,
                        tabLabels = listOf("XT Card", "Tasks", "Ranks"),
                        onOpenSharePicture = { showSharePictureSheet = true }
                    )
                }

                // Pinned bottom share actions bar (always visible without scrolling)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = {
                            haptics.tick()
                            showSharePictureSheet = true
                        },
                        shape = RoundedCornerShape(YTokens.RadiusInner),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFC61826), contentColor = Color.White),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                    ) {
                        DiagonalTrendArrowIcon(upRight = true, size = 16.dp, tint = Color.White)
                        Spacer(Modifier.width(6.dp))
                        Text("Share Card PNG", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                    }
                    YGhostChip(
                        label = "Private .html",
                        onClick = {
                            haptics.tick()
                            showHtmlExpiryPicker = true
                        },
                        modifier = Modifier.height(48.dp)
                    )
                }

                Text(
                    text = "Computed 100% offline in app-private storage. Muted playback earns 0 pts.",
                    color = p.textMuted,
                    fontSize = 11.sp,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 4.dp)
                )
            }
        }
            }
        }
    }

    if (visible && showHtmlExpiryPicker) {
        var previewQr by remember { mutableStateOf(false) }
        val expiryModeQrBmp = remember(previewQr) {
            if (previewQr) XiTrueQrCodec.buildPublicShareQrBitmap(XiTrueSharePictureRenderer.GET_YPLAY_URL, 260)?.asImageBitmap() else null
        }
        Dialog(onDismissRequest = { showHtmlExpiryPicker = false }) {
            YMatteCard(contentPadding = PaddingValues(18.dp)) {
                Text("Offline Card Expiry", color = p.textPrimary, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                Text(
                    "Choose how long this standalone HTML card remains openable (no timer is shown on card):",
                    color = p.textMuted,
                    fontSize = 12.sp
                )
                XiTrueExpiryMode.entries.forEach { mode ->
                    YGhostChip(
                        label = mode.label,
                        onClick = {
                            showHtmlExpiryPicker = false
                            controller.shareXiTrueCardHtml(summary, mode)
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                YGhostChip(
                    label = if (previewQr) "Hide QR" else "Show QR",
                    selected = previewQr,
                    onClick = { previewQr = !previewQr },
                    modifier = Modifier.fillMaxWidth()
                )
                if (previewQr && expiryModeQrBmp != null) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.CenterHorizontally)
                            .size(140.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color.White)
                            .padding(8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Image(bitmap = expiryModeQrBmp, contentDescription = "Y Play QR", modifier = Modifier.fillMaxSize())
                    }
                }
            }
        }
    }

    if (visible && showSharePictureSheet) {
        XiTrueSharePictureSheet(
            summary = summary,
            settings = settings,
            memberSinceLabel = summary.formattedSinceMonthYear(),
            controller = controller,
            onDismiss = { showSharePictureSheet = false }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun XiTrueSharePictureSheet(
    summary: XiTrueSummary,
    settings: YPlaySettings,
    memberSinceLabel: String,
    controller: YPlayController,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val p = LocalYPlayPalette.current
    val haptics = rememberYHaptics()

    var aspect by remember { mutableStateOf(ShareAspectFormat.FEED_4_5) }
    var isLightCard by remember(p.isDark) { mutableStateOf(!p.isDark) }
    var showName by remember { mutableStateOf(true) }
    var showHeatmap by remember { mutableStateOf(true) }
    var showBadgesAndStreak by remember { mutableStateOf(true) }
    var selectedStats by remember {
        mutableStateOf(listOf(ShareStatOption.WATCH, ShareStatOption.STREAK, ShareStatOption.VIDEOS))
    }

    val xitrueBuckets by controller.xitrueBuckets.collectAsState()
    val heatmap = remember(xitrueBuckets) { XiTrueEngine.buildHeatmapGrid(xitrueBuckets, weeks = 34) }

    val config = remember(
        aspect,
        isLightCard,
        showName,
        showHeatmap,
        showBadgesAndStreak,
        selectedStats,
        settings.selectedXtSkin,
        settings.profileHandle,
        memberSinceLabel
    ) {
        XiTrueShareConfig(
            format = aspect,
            isLightTheme = isLightCard,
            showDisplayName = showName,
            showHeatmap = showHeatmap,
            showBadgesAndStreak = showBadgesAndStreak,
            selectedStats = selectedStats,
            skinId = settings.selectedXtSkin,
            profileHandle = settings.profileHandle,
            memberSinceLabel = memberSinceLabel
        )
    }

    var previewBitmap by remember { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(summary, settings.xitrueDisplayName, settings.profileAvatarPath, config, heatmap) {
        val rendered = withContext(Dispatchers.Default) {
            val avatar = if (config.showDisplayName) {
                XiTrueSharePictureRenderer.decodeAvatarForCard(settings.profileAvatarPath)
            } else null
            val raw = try {
                XiTrueSharePictureRenderer.renderBitmap(
                    summary = summary,
                    displayName = settings.xitrueDisplayName,
                    config = config,
                    avatarBitmap = avatar,
                    context = context,
                    heatmapGrid = heatmap
                )
            } finally {
                avatar?.recycle()
            }
            val scaled = Bitmap.createScaledBitmap(
                raw,
                raw.width / 2,
                raw.height / 2,
                true
            )
            raw.recycle()
            scaled.asImageBitmap()
        }
        previewBitmap = rendered
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(p.bg.copy(alpha = 0.96f))
                .statusBarsPadding()
                .navigationBarsPadding(),
            contentAlignment = Alignment.Center
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = YTokens.TabletMaxWidth)
                    .fillMaxSize()
                    .padding(16.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Share card PNG",
                        color = p.textPrimary,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(p.surfaceSolid)
                            .border(1.dp, p.border, CircleShape)
                            .clickable { onDismiss() },
                        contentAlignment = Alignment.Center
                    ) {
                        CloseIcon(size = 15.dp, tint = p.textPrimary, contentDescription = "Close Share")
                    }
                }

                // Live high-res preview card
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(aspect.widthPx.toFloat() / aspect.heightPx.toFloat())
                        .clip(RoundedCornerShape(YTokens.RadiusInner))
                        .background(p.surfaceSolid)
                        .border(1.dp, p.border, RoundedCornerShape(YTokens.RadiusInner)),
                    contentAlignment = Alignment.Center
                ) {
                    previewBitmap?.let { bmp ->
                        Image(
                            bitmap = bmp,
                            contentDescription = "XT Card Share Preview",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize()
                        )
                    } ?: Text("Rendering preview…", color = p.textMuted, fontSize = 13.sp)
                }

                // Format & Theme toggles
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ShareAspectFormat.entries.forEach { fmt ->
                        val shortLbl = when (fmt) {
                            ShareAspectFormat.FEED_4_5 -> "Feed 4:5"
                            ShareAspectFormat.STORY_9_16 -> "Story 9:16"
                        }
                        YGhostChip(
                            label = shortLbl,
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

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    YGhostChip(label = "Name", selected = showName, onClick = { showName = !showName })
                    YGhostChip(label = "Heatmap", selected = showHeatmap, onClick = { showHeatmap = !showHeatmap })
                    YGhostChip(label = "Badges", selected = showBadgesAndStreak, onClick = { showBadgesAndStreak = !showBadgesAndStreak })
                }

                // Actions
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = {
                            haptics.tick()
                            controller.shareXiTruePicture(summary, config)
                        },
                        shape = RoundedCornerShape(YTokens.RadiusInner),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFC61826), contentColor = Color.White),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                    ) {
                        Text("Share PNG", fontWeight = FontWeight.SemiBold)
                    }
                    YGhostChip(
                        label = "Save PNG",
                        onClick = {
                            haptics.tick()
                            controller.saveXiTruePictureToGallery(summary, config)
                        },
                        modifier = Modifier.height(48.dp)
                    )
                }
            }
        }
    }
}

@Composable
internal fun rememberProfileAvatarImage(path: String): ImageBitmap? {
    var bmp by remember(path) { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(path) {
        bmp = if (path.isBlank()) null else withContext(Dispatchers.IO) {
            val f = File(path)
            if (f.exists()) runCatching { BitmapFactory.decodeFile(f.absolutePath)?.asImageBitmap() }.getOrNull() else null
        }
    }
    return bmp
}

internal fun xtSkinColors(skinId: String, isDark: Boolean = true): Pair<Color, Color> {
    val rank = XiTrueRank.fromNameOrLegacy(skinId)
    val pal = XiTrueRankThemes.paletteFor(rank, isDark)
    return pal.cardTop to pal.cardBottom
}

@Composable
internal fun rememberMemberSinceLabel(): String {
    return remember {
        val cal = java.util.Calendar.getInstance()
        val m = cal.getDisplayName(java.util.Calendar.MONTH, java.util.Calendar.SHORT, Locale.US) ?: "Dec"
        "$m ${cal.get(java.util.Calendar.YEAR)}"
    }
}
