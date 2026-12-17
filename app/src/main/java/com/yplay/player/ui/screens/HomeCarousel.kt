package com.yplay.player.ui.screens

import android.content.Context
import android.view.accessibility.AccessibilityManager
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PageSize
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yplay.player.data.XiTrueSummary
import com.yplay.player.data.YPlaySettings
import com.yplay.player.ui.components.YAccentButton
import com.yplay.player.ui.components.YPillDotIndicator
import com.yplay.player.ui.components.YProfileAvatarBadge
import com.yplay.player.ui.components.yPressScaleClickable
import com.yplay.player.ui.icons.ChevronIcon
import com.yplay.player.ui.icons.TierBadgeIcon
import com.yplay.player.ui.icons.rememberReducedMotion
import com.yplay.player.ui.theme.LocalYPlayPalette
import com.yplay.player.ui.theme.YTokens
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * 3-card Home Carousel (~83% canvas card width with next-card peek):
 * 1) XiTrue card teaser (rank, hours, flat source bars, "See full card")
 * 2) What Y Play does
 * 3) Your profile (avatar, name, library totals, "Share your XiTrue")
 */
@Composable
fun HomeCarousel(
    summary: XiTrueSummary,
    settings: YPlaySettings,
    deviceVideosCount: Int,
    playlistsCount: Int,
    isAppForeground: Boolean,
    onOpenFullXiTrue: () -> Unit,
    onShareXiTrue: () -> Unit,
    onOpenStream: () -> Unit,
    onOpenProfile: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val p = LocalYPlayPalette.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val reducedMotion = rememberReducedMotion()
    val touchExplorationOn = remember(context) {
        val am = context.getSystemService(Context.ACCESSIBILITY_SERVICE) as? AccessibilityManager
        am?.isTouchExplorationEnabled == true
    }
    val autoAdvanceAllowed = !reducedMotion && !touchExplorationOn && isAppForeground

    val pagerState = rememberPagerState(initialPage = 0, pageCount = { 3 })
    var lastTouchEndedMs by remember { mutableLongStateOf(0L) }

    LaunchedEffect(pagerState.isScrollInProgress) {
        if (!pagerState.isScrollInProgress) {
            lastTouchEndedMs = System.currentTimeMillis()
        }
    }

    LaunchedEffect(autoAdvanceAllowed, pagerState) {
        if (!autoAdvanceAllowed) return@LaunchedEffect
        while (isActive) {
            delay(3500L)
            if (pagerState.isScrollInProgress) continue
            val sinceTouch = System.currentTimeMillis() - lastTouchEndedMs
            if (sinceTouch < 4000L && lastTouchEndedMs > 0L) {
                delay((4000L - sinceTouch).coerceAtLeast(250L))
                continue
            }
            val nextPage = (pagerState.currentPage + 1) % 3
            pagerState.animateScrollToPage(nextPage)
        }
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(YTokens.Space8)
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxWidth().systemGestureExclusion()) {
            val cardWidth = (maxWidth * 0.83f).coerceIn(248.dp, 318.dp)
            HorizontalPager(
                state = pagerState,
                pageSize = PageSize.Fixed(cardWidth),
                pageSpacing = YTokens.Space12,
                contentPadding = PaddingValues(horizontal = YTokens.Space16),
                verticalAlignment = Alignment.Top,
                modifier = Modifier.fillMaxWidth()
            ) { page ->
                when (page) {
                    0 -> XtTeaserCard(
                        displayName = settings.xitrueDisplayName,
                        avatarPath = settings.profileAvatarPath,
                        summary = summary,
                        onSeeFullCard = onOpenFullXiTrue
                    )
                    1 -> CapabilitiesCarouselCard(
                        onTryStream = onOpenStream
                    )
                    else -> ProfileCarouselCard(
                        displayName = settings.xitrueDisplayName,
                        avatarPath = settings.profileAvatarPath,
                        summary = summary,
                        deviceVideosCount = deviceVideosCount,
                        playlistsCount = playlistsCount,
                        onOpenProfile = onOpenProfile,
                        onShareXiTrue = onShareXiTrue
                    )
                }
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = YTokens.Space16)
        ) {
            YPillDotIndicator(
                pageCount = 3,
                currentPage = pagerState.currentPage,
                onSelectPage = { idx -> scope.launch { pagerState.animateScrollToPage(idx) } },
                modifier = Modifier.align(Alignment.Center)
            )
            if (!autoAdvanceAllowed) {
                Row(
                    modifier = Modifier.align(Alignment.CenterEnd),
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .defaultMinSize(minWidth = YTokens.TouchTargetMin, minHeight = YTokens.TouchTargetMin)
                            .clip(CircleShape)
                            .clickable {
                                scope.launch {
                                    pagerState.animateScrollToPage((pagerState.currentPage + 2) % 3)
                                }
                            }
                            .semantics { contentDescription = "Previous card" },
                        contentAlignment = Alignment.Center
                    ) {
                        Text("Prev", color = p.textSecondary, fontSize = YTokens.TextCaption, fontWeight = FontWeight.Medium)
                    }
                    Box(
                        modifier = Modifier
                            .defaultMinSize(minWidth = YTokens.TouchTargetMin, minHeight = YTokens.TouchTargetMin)
                            .clip(CircleShape)
                            .clickable {
                                scope.launch {
                                    pagerState.animateScrollToPage((pagerState.currentPage + 1) % 3)
                                }
                            }
                            .semantics { contentDescription = "Next card" },
                        contentAlignment = Alignment.Center
                    ) {
                        Text("Next", color = p.accentText, fontSize = YTokens.TextCaption, fontWeight = FontWeight.Medium)
                    }
                }
            }
        }
    }
}

@Composable
private fun XtTeaserCard(
    displayName: String,
    avatarPath: String,
    summary: XiTrueSummary,
    onSeeFullCard: () -> Unit
) {
    val p = LocalYPlayPalette.current
    val shape = RoundedCornerShape(YTokens.RadiusOuter)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 200.dp)
            .clip(shape)
            .background(
                Brush.linearGradient(
                    colors = if (p.isDark) {
                        listOf(Color(0xFF1A070B), Color(0xFF0A0A0E))
                    } else {
                        listOf(Color(0xFFFFFFFF), Color(0xFFF3EBF0))
                    }
                )
            )
            .border(0.85.dp, p.border, shape)
            .yPressScaleClickable(onClick = onSeeFullCard)
            .padding(YTokens.Space16),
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
                YProfileAvatarBadge(
                    displayName = displayName,
                    avatarPath = avatarPath,
                    size = 24.dp
                )
                Text(
                    text = "XiTrue Card",
                    color = p.textSecondary,
                    fontSize = YTokens.TextCaption,
                    fontWeight = FontWeight.Medium
                )
            }
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(YTokens.RadiusChip))
                    .background(p.accentSoft)
                    .padding(horizontal = 9.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                TierBadgeIcon(
                    tierOrdinal = summary.rank.ordinal,
                    unlocked = true,
                    animateShine = true,
                    isDarkSurface = p.isDark,
                    size = 16.dp
                )
                Text(
                    text = "Tier #${summary.rank.ordinal + 1} · ${summary.rank.displayName}",
                    color = p.accentText,
                    fontSize = YTokens.TextCaption,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(YTokens.Space16),
            verticalAlignment = Alignment.Bottom
        ) {
            Column {
                Text(
                    text = summary.formattedHoursDecimal(),
                    color = if (p.isDark) Color(0xFFFB5468) else p.accentText,
                    fontSize = YTokens.TextDisplay,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "${summary.streakDays}d streak",
                    color = p.textSecondary,
                    fontSize = YTokens.TextCaption
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                val bars = if (summary.sourceShares.isNotEmpty()) {
                    summary.sourceShares.take(3)
                } else {
                    listOf("Ready to Play" to 0.15f)
                }
                bars.forEach { (name, frac) ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = name,
                            color = p.textSecondary,
                            fontSize = 11.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.width(66.dp)
                        )
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(4.dp)
                                .clip(CircleShape)
                                .background(p.border.copy(alpha = 0.45f))
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(frac.coerceIn(0.08f, 1f))
                                    .height(4.dp)
                                    .clip(CircleShape)
                                    .background(p.accent)
                            )
                        }
                    }
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "On-device stats only",
                color = p.textMuted,
                fontSize = YTokens.TextCaption
            )
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "See full card",
                    color = p.accentText,
                    fontSize = YTokens.TextCaption,
                    fontWeight = FontWeight.SemiBold
                )
                ChevronIcon(size = 14.dp, tint = p.accentText)
            }
        }
    }
}

@Composable
private fun CapabilitiesCarouselCard(
    onTryStream: () -> Unit
) {
    val p = LocalYPlayPalette.current
    val shape = RoundedCornerShape(YTokens.RadiusOuter)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 200.dp)
            .clip(shape)
            .background(p.surfaceSolid)
            .border(0.85.dp, p.border, shape)
            .padding(YTokens.Space16),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = "What Y Play does",
            color = p.textPrimary,
            fontSize = YTokens.TextTitle,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
            val lines = listOf(
                "Instant stream (<300 ms start)",
                "10-band float EQ · auto headroom",
                "PiP, safe margins & brightness swipe",
                "A-B loop & offline downloads"
            )
            lines.forEach { item ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(p.accent)
                    )
                    Text(
                        text = item,
                        color = p.textSecondary,
                        fontSize = YTokens.TextCaption,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = 32.dp)
                .clickable(onClick = onTryStream),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.End
        ) {
            Text(
                text = "Open Stream",
                color = p.accentText,
                fontSize = YTokens.TextCaption,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(Modifier.width(4.dp))
            ChevronIcon(size = 14.dp, tint = p.accentText)
        }
    }
}

@Composable
private fun ProfileCarouselCard(
    displayName: String,
    avatarPath: String,
    summary: XiTrueSummary,
    deviceVideosCount: Int,
    playlistsCount: Int,
    onOpenProfile: () -> Unit,
    onShareXiTrue: () -> Unit
) {
    val p = LocalYPlayPalette.current
    val shape = RoundedCornerShape(YTokens.RadiusOuter)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 200.dp)
            .clip(shape)
            .background(p.surfaceSolid)
            .border(0.85.dp, p.border, shape)
            .padding(YTokens.Space16),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .clickable(onClick = onOpenProfile)
                .semantics { contentDescription = "My Profile" },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(YTokens.Space12)
        ) {
            YProfileAvatarBadge(
                displayName = displayName,
                avatarPath = avatarPath,
                size = 44.dp
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = displayName,
                    color = p.textPrimary,
                    fontSize = YTokens.TextTitle,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "$deviceVideosCount local · $playlistsCount playlists · Top: ${summary.topSource}",
                    color = p.textSecondary,
                    fontSize = YTokens.TextCaption,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("Profile", color = p.accentText, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
                ChevronIcon(size = 13.dp, tint = p.accentText)
            }
        }
        YAccentButton(
            text = "Share your XiTrue",
            modifier = Modifier.fillMaxWidth(),
            onClick = onShareXiTrue
        )
    }
}
