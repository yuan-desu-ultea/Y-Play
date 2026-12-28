package com.yplay.player.ui.screens

import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yplay.player.data.DownloadJobState
import com.yplay.player.data.MediaItemRecord
import com.yplay.player.data.PlaylistRecord
import com.yplay.player.data.RecentStreamRecord
import com.yplay.player.data.StorageBreakdownCalculator
import com.yplay.player.data.WatchProgressRecord
import com.yplay.player.data.XiTrueSummary
import com.yplay.player.data.YPlaySettings
import com.yplay.player.twins.TwinsHeartsIcon
import com.yplay.player.media.DeviceVideoEntry
import com.yplay.player.ui.components.AunixImportPlaylistDialog
import com.yplay.player.ui.components.PlaylistSourceBadgeIcon
import com.yplay.player.ui.components.YAccentButton
import com.yplay.player.ui.components.YFlatListRow
import com.yplay.player.ui.components.YGhostChip
import com.yplay.player.ui.components.YMatteCard
import com.yplay.player.ui.components.YMenuGroupCard
import com.yplay.player.ui.components.YMenuRow
import com.yplay.player.ui.components.YPillTone
import com.yplay.player.ui.components.YProfileAvatarBadge
import com.yplay.player.ui.components.YProgressThumbnail
import com.yplay.player.ui.components.YPulseDot
import com.yplay.player.ui.components.YSectionLabel
import com.yplay.player.ui.components.YSegmentedTabs
import com.yplay.player.ui.components.YSimpleCard
import com.yplay.player.ui.components.YStatusPill
import com.yplay.player.ui.components.YUnderlineTabs
import com.yplay.player.ui.components.detectPlaylistSource
import com.yplay.player.ui.components.formatDurationSec
import com.yplay.player.ui.components.yPressScaleClickable
import com.yplay.player.ui.icons.BackArrowIcon
import com.yplay.player.ui.icons.ChevronIcon
import com.yplay.player.ui.icons.DownloadBadgeIcon
import com.yplay.player.ui.icons.LibraryStackIcon
import com.yplay.player.ui.icons.MainNavTab
import com.yplay.player.ui.icons.PlayTriangleIcon
import com.yplay.player.ui.icons.PlaylistQueueIcon
import com.yplay.player.ui.icons.SearchCloseIcon
import com.yplay.player.ui.icons.YAnimatedEqBars
import com.yplay.player.ui.state.LibraryFilterTab
import com.yplay.player.ui.state.NativeUiState
import com.yplay.player.ui.state.PlayerQueueItem
import com.yplay.player.ui.state.SearchFilterTab
import com.yplay.player.ui.state.SubScreen
import com.yplay.player.ui.state.YPlayController
import com.yplay.player.ui.theme.AunixDisplayFont
import com.yplay.player.ui.theme.AunixMonoFont
import com.yplay.player.ui.theme.LocalYPlayPalette
import com.yplay.player.ui.theme.YTokens

@Composable
fun HomeScreen(
    ui: NativeUiState,
    settings: YPlaySettings,
    watchProgress: List<WatchProgressRecord>,
    playlists: List<PlaylistRecord>,
    downloadJobs: List<DownloadJobState>,
    xitrueSummary: XiTrueSummary,
    controller: YPlayController,
    bottomPadding: PaddingValues,
    modifier: Modifier = Modifier,
    isCarouselActive: Boolean = ui.isAppForeground
) {
    val p = LocalYPlayPalette.current
    val videos = ui.deviceVideos
    val searchingDiscover = ui.discoverQuery.isNotBlank()

    val homeListState = rememberLazyListState()

    LazyColumn(
        state = homeListState,
        modifier = modifier.fillMaxSize().testTag("homeLazyList"),
        contentPadding = PaddingValues(
            top = 10.dp,
            bottom = bottomPadding.calculateBottomPadding() + YTokens.Space16
        ),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (searchingDiscover) {
            if (ui.discoverLoading) {
                item("discover_loading") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = YTokens.Space16, vertical = YTokens.Space24),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CircularProgressIndicator(
                            color = p.accent,
                            modifier = Modifier.size(24.dp),
                            strokeWidth = 2.dp
                        )
                        Spacer(Modifier.width(YTokens.Space12))
                        Text("Searching YouTube...", color = p.textSecondary, fontSize = YTokens.TextBody)
                    }
                }
            } else if (ui.discoverError.isNotBlank() && ui.discoverResults.isEmpty()) {
                item("discover_error") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = YTokens.Space16, vertical = YTokens.Space16),
                        verticalArrangement = Arrangement.spacedBy(YTokens.Space8)
                    ) {
                        Text(ui.discoverError, color = p.destructiveText, fontSize = YTokens.TextBody)
                        YGhostChip(
                            label = "Retry search",
                            onClick = { controller.updateDiscoverQuery(ui.discoverQuery, immediate = true) }
                        )
                    }
                }
            } else if (ui.discoverResults.isEmpty()) {
                item("discover_empty") {
                    Text(
                        text = "No YouTube videos found for \"${ui.discoverQuery.trim()}\".",
                        color = p.textSecondary,
                        fontSize = YTokens.TextBody,
                        modifier = Modifier.padding(horizontal = YTokens.Space16, vertical = YTokens.Space16)
                    )
                }
            } else {
                items(ui.discoverResults, key = { "disc_${it.id}" }) { entry ->
                    val meta = buildString {
                        append(entry.channel)
                        if (entry.isLive) append(" · LIVE")
                        else if (entry.durationSec > 0L) append(" · ${formatDurationSec(entry.durationSec)}")
                    }
                    val queueItem = remember(entry.url) { controller.queueItemForFeedEntry(entry) }
                    YFlatListRow(
                        title = entry.title,
                        subtitle = meta,
                        modifier = Modifier.padding(horizontal = YTokens.Space16),
                        leading = {
                            YProgressThumbnail(
                                sourceUrl = entry.url,
                                thumbUrl = entry.thumbUrl,
                                isLive = entry.isLive,
                                cornerRadius = YTokens.RadiusChip,
                                modifier = Modifier.width(108.dp)
                            )
                        },
                        trailing = {
                            Box(
                                modifier = Modifier
                                    .defaultMinSize(minWidth = YTokens.TouchTargetMin, minHeight = YTokens.TouchTargetMin)
                                    .yPressScaleClickable { controller.setPlaylistPickerFor(queueItem) },
                                contentAlignment = Alignment.Center
                            ) {
                                PlaylistQueueIcon(
                                    size = YTokens.IconSm,
                                    tint = p.textSecondary,
                                    contentDescription = "Add to playlist"
                                )
                            }
                        },
                        onClick = { controller.playYouTubeFeedEntry(entry, ui.discoverResults) }
                    )
                }
            }
        } else {
            // 1. Approved HomeV3 Top Hero Carousel (deep dark crimson-obsidian stage fading cleanly into Light #F5F5F7 or OLED #050505)
            item("home_hero_carousel") {
                val twinsState by controller.twinsController.roomState.collectAsState()
                val pagerState = androidx.compose.foundation.pager.rememberPagerState(pageCount = { 3 })
                val topWatch = watchProgress.firstOrNull()
                val isMono = p.accent == Color.White
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    androidx.compose.foundation.pager.HorizontalPager(
                        state = pagerState,
                        contentPadding = PaddingValues(horizontal = YTokens.Space14),
                        pageSpacing = 10.dp,
                        modifier = Modifier.fillMaxWidth()
                    ) { page ->
                        when (page) {
                            0 -> {
                                val grad = if (isMono) {
                                    Brush.verticalGradient(listOf(Color(0xFF1A1A1D), Color(0xFF0A0A0C)))
                                } else {
                                    Brush.linearGradient(listOf(p.heroStart, p.heroMid, p.heroEnd))
                                }
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(148.dp)
                                        .clip(RoundedCornerShape(24.dp))
                                        .background(grad)
                                        .border(1.dp, Color.White.copy(alpha = if (isMono) 0.24f else 0.14f), RoundedCornerShape(24.dp))
                                        .yPressScaleClickable {
                                            if (topWatch != null) {
                                                if (topWatch.isLocal) {
                                                    val found = videos.firstOrNull { it.id == topWatch.mediaId }
                                                    if (found != null) controller.playLocalVideo(found)
                                                    else controller.selectMainTab(MainNavTab.STREAM)
                                                } else {
                                                    controller.playStreamUrl(topWatch.sourceUrl, topWatch.title)
                                                }
                                            } else {
                                                controller.selectMainTab(MainNavTab.STREAM)
                                            }
                                        }
                                ) {
                                    if (topWatch != null && !isMono) {
                                        YProgressThumbnail(
                                            sourceUrl = topWatch.sourceUrl,
                                            thumbUrl = topWatch.thumbUrl,
                                            isLocal = topWatch.isLocal,
                                            cornerRadius = 0.dp,
                                            aspectRatio = 2.2f,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                        Box(
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .background(
                                                    Brush.verticalGradient(
                                                        listOf(
                                                            Color(0x44000000),
                                                            Color(0xAA0A0608),
                                                            Color(0xE6080507)
                                                        )
                                                    )
                                                )
                                        )
                                    }
                                    Column(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .padding(16.dp),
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
                                                    displayName = settings.xitrueDisplayName,
                                                    avatarPath = settings.profileAvatarPath,
                                                    size = 28.dp
                                                )
                                                Text(
                                                    text = settings.xitrueDisplayName.ifBlank { "AUNIX User" },
                                                    color = Color.White,
                                                    fontFamily = AunixDisplayFont,
                                                    fontSize = 14.sp,
                                                    fontWeight = FontWeight.ExtraBold,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                            Box(
                                                modifier = Modifier
                                                    .clip(CircleShape)
                                                    .background(Color.Black.copy(alpha = 0.36f))
                                                    .border(1.dp, Color.White.copy(alpha = 0.22f), CircleShape)
                                                    .padding(horizontal = 9.dp, vertical = 4.dp)
                                            ) {
                                                Text("Continue watching", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold)
                                            }
                                        }
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.Bottom
                                        ) {
                                            Column(
                                                modifier = Modifier.weight(1f).padding(end = 12.dp),
                                                verticalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                Text(
                                                    text = topWatch?.title ?: "Paste a link or play local media",
                                                    color = Color.White,
                                                    fontFamily = AunixDisplayFont,
                                                    fontSize = 17.sp,
                                                    fontWeight = FontWeight.ExtraBold,
                                                    maxLines = 2,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Box(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .height(4.dp)
                                                        .clip(CircleShape)
                                                        .background(Color.White.copy(alpha = 0.26f))
                                                ) {
                                                    Box(
                                                        modifier = Modifier
                                                            .fillMaxWidth((topWatch?.progressFraction ?: 0.08f).coerceIn(0.05f, 1f))
                                                            .height(4.dp)
                                                            .clip(CircleShape)
                                                            .background(Color.White)
                                                    )
                                                }
                                            }
                                            Box(
                                                modifier = Modifier
                                                    .size(44.dp)
                                                    .clip(CircleShape)
                                                    .background(if (isMono) Color.White else p.accent),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                PlayTriangleIcon(size = 18.dp, tint = if (isMono) Color.Black else Color.White)
                                            }
                                        }
                                    }
                                }
                            }
                            1 -> {
                                val grad = if (isMono) {
                                    Brush.verticalGradient(listOf(Color(0xFF1A1A1D), Color(0xFF0A0A0C)))
                                } else {
                                    Brush.linearGradient(listOf(Color(0xFF0B2217), Color(0xFF15803D)))
                                }
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(148.dp)
                                        .clip(RoundedCornerShape(24.dp))
                                        .background(grad)
                                        .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(24.dp))
                                        .yPressScaleClickable { controller.openSubScreen(SubScreen.TWINS) }
                                        .padding(16.dp),
                                    verticalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .clip(CircleShape)
                                                .background(Color.Black.copy(alpha = 0.34f))
                                                .border(1.dp, Color.White.copy(alpha = 0.22f), CircleShape)
                                                .padding(horizontal = 9.dp, vertical = 4.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                                        ) {
                                            YPulseDot(color = if (isMono) Color.White else Color(0xFF4ADE80), size = 6.dp)
                                            Text("TWINS Live Sync", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold)
                                        }
                                        Text(
                                            text = if (twinsState.active) "${kotlin.math.abs(twinsState.driftMs)} ms" else "Sync Ready",
                                            color = Color.White,
                                            fontFamily = AunixMonoFont,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Text(
                                            text = "Watch together in sync",
                                            color = Color.White,
                                            fontFamily = AunixDisplayFont,
                                            fontSize = 18.sp,
                                            fontWeight = FontWeight.ExtraBold
                                        )
                                        Text(
                                            text = if (twinsState.active) "${twinsState.peerCount} watching · ${twinsState.roomCode}" else "Password-locked rooms & live text chat",
                                            color = Color.White.copy(alpha = 0.88f),
                                            fontSize = 12.sp
                                        )
                                    }
                                }
                            }
                            else -> {
                                val grad = if (isMono) {
                                    Brush.verticalGradient(listOf(Color(0xFF1A1A1D), Color(0xFF0A0A0C)))
                                } else {
                                    Brush.linearGradient(listOf(Color(0xFF2B1A0E), Color(0xFFB77746)))
                                }
                                val watchedMin = xitrueSummary.totalMinutes.coerceAtLeast(0L)
                                val goalMin = 60L
                                val frac = (watchedMin.toFloat() / goalMin.toFloat()).coerceIn(0.05f, 1f)
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(148.dp)
                                        .clip(RoundedCornerShape(24.dp))
                                        .background(grad)
                                        .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(24.dp))
                                        .yPressScaleClickable { controller.setShowXiTrueCard(true) }
                                        .padding(16.dp),
                                    verticalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .clip(CircleShape)
                                            .background(Color.Black.copy(alpha = 0.34f))
                                            .border(1.dp, Color.White.copy(alpha = 0.22f), CircleShape)
                                            .padding(horizontal = 9.dp, vertical = 4.dp)
                                    ) {
                                        Text("Daily Goal", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold)
                                    }
                                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Text(
                                            text = "${watchedMin % 1000} / $goalMin min",
                                            color = Color.White,
                                            fontFamily = AunixDisplayFont,
                                            fontSize = 23.sp,
                                            fontWeight = FontWeight.ExtraBold
                                        )
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(4.dp)
                                                .clip(CircleShape)
                                                .background(Color.White.copy(alpha = 0.26f))
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth(frac)
                                                    .height(4.dp)
                                                    .clip(CircleShape)
                                                    .background(Color.White)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        repeat(3) { i ->
                            val active = pagerState.currentPage == i
                            Box(
                                modifier = Modifier
                                    .padding(horizontal = 3.dp)
                                    .size(width = if (active) 20.dp else 6.dp, height = 6.dp)
                                    .clip(CircleShape)
                                    .background(if (active) p.accent else p.border)
                            )
                        }
                    }
                }
            }

            // 2. XiTrue Rank Summary Card (matches 01_HomeV3.png & 42_LightThemePreview.png)
            item("home_xitrue_strip") {
                val isMono = p.accent == Color.White
                val woodBorder = if (isMono) p.border else Color(0xFFE3A873).copy(alpha = 0.30f)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = YTokens.Space14)
                        .clip(RoundedCornerShape(YTokens.RadiusCard))
                        .background(p.surface)
                        .border(1.dp, woodBorder, RoundedCornerShape(YTokens.RadiusCard))
                        .yPressScaleClickable { controller.setShowXiTrueCard(true) }
                        .padding(horizontal = 13.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(11.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(11.dp))
                                .background(p.goldSoft),
                            contentAlignment = Alignment.Center
                        ) {
                            com.yplay.player.ui.icons.TrophyRankIcon(size = 18.dp, tint = p.gold)
                        }
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = "XiTrue · ${xitrueSummary.rank.displayName}",
                                    color = p.textPrimary,
                                    fontFamily = AunixDisplayFont,
                                    fontSize = 14.5.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    maxLines = 1
                                )
                                YStatusPill(
                                    text = "TIER ${xitrueSummary.rank.ordinal + 1}",
                                    tone = YPillTone.WOOD
                                )
                            }
                            Text(
                                text = "${xitrueSummary.streakDays}d streak · ${xitrueSummary.points} pts",
                                color = p.textSecondary,
                                fontSize = 11.5.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        ChevronIcon(tint = p.textMuted, size = 15.dp)
                    }
                    if (xitrueSummary.streakDays > 0) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(p.accentSoft)
                                .border(1.dp, p.accent.copy(alpha = 0.24f), RoundedCornerShape(10.dp))
                                .padding(horizontal = 10.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            com.yplay.player.ui.icons.FlameStreakIcon(size = 14.dp, tint = p.accentText)
                            Text(
                                text = "Keep your ${xitrueSummary.streakDays}-day streak alive today.",
                                color = p.accentText,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            // 3. 2-Column Bento Grid: YouTube (crimson glow) & TWINS (emerald glow)
            item("home_bento_row") {
                val twinsState by controller.twinsController.roomState.collectAsState()
                val isMono = p.accent == Color.White
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = YTokens.Space14),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(YTokens.RadiusCard))
                            .background(
                                if (isMono) Brush.linearGradient(listOf(p.surface, p.surface))
                                else Brush.linearGradient(listOf(p.accent.copy(alpha = if (p.isDark) 0.14f else 0.08f), p.surface))
                            )
                            .border(1.dp, p.border, RoundedCornerShape(YTokens.RadiusCard))
                            .yPressScaleClickable { controller.openSubScreen(SubScreen.YT_FEED) }
                            .padding(13.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(p.accentSoft),
                            contentAlignment = Alignment.Center
                        ) {
                            PlayTriangleIcon(size = 16.dp, tint = p.accentText)
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                            Text("YouTube", color = p.textPrimary, fontFamily = AunixDisplayFont, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold)
                            Text("Feed, subs & mixes", color = p.textSecondary, fontSize = 11.sp, maxLines = 1)
                        }
                    }
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(YTokens.RadiusCard))
                            .background(
                                if (isMono) Brush.linearGradient(listOf(p.surface, p.surface))
                                else Brush.linearGradient(listOf(p.success.copy(alpha = if (p.isDark) 0.14f else 0.08f), p.surface))
                            )
                            .border(1.dp, p.border, RoundedCornerShape(YTokens.RadiusCard))
                            .yPressScaleClickable { controller.openSubScreen(SubScreen.TWINS) }
                            .padding(13.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(p.success.copy(alpha = 0.16f)),
                                contentAlignment = Alignment.Center
                            ) {
                                TwinsHeartsIcon(tint = p.success, size = 18.dp)
                            }
                            if (twinsState.active) {
                                YPulseDot(color = p.success, size = 7.dp)
                            }
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                            Text("TWINS", color = p.textPrimary, fontFamily = AunixDisplayFont, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold)
                            Text(
                                text = if (twinsState.active) "Room active · ${twinsState.peerCount}" else "Start a party",
                                color = p.textSecondary,
                                fontSize = 11.sp,
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            // 4. Grouped Card Menu: Library, Playlists, Downloads, Audio
            item("home_nav_group") {
                Box(modifier = Modifier.padding(horizontal = YTokens.Space14)) {
                    YMenuGroupCard {
                        YMenuRow(
                            title = "Library",
                            subtitle = "Saved videos & streams",
                            badgeBg = p.infoSoft,
                            badgeContent = { LibraryStackIcon(size = 16.dp, tint = p.info) },
                            trailing = {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    YStatusPill(text = "${videos.size}")
                                    ChevronIcon(tint = p.textMuted, size = 14.dp)
                                }
                            },
                            onClick = { controller.openSubScreen(SubScreen.LIBRARY) }
                        )
                        YMenuRow(
                            title = "Playlists",
                            subtitle = "YouTube, Spotify & local lists",
                            badgeBg = p.goldSoft,
                            badgeContent = { PlaylistQueueIcon(size = 16.dp, tint = p.gold) },
                            trailing = {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    YStatusPill(text = "${playlists.size}")
                                    ChevronIcon(tint = p.textMuted, size = 14.dp)
                                }
                            },
                            showTopDivider = true,
                            onClick = { controller.openSubScreen(SubScreen.PLAYLISTS) }
                        )
                        YMenuRow(
                            title = "Downloads",
                            subtitle = "Offline videos & audio",
                            badgeBg = p.accentSoft,
                            badgeContent = { DownloadBadgeIcon(size = 16.dp, tint = p.accentText) },
                            trailing = {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    YStatusPill(text = "${downloadJobs.size}")
                                    ChevronIcon(tint = p.textMuted, size = 14.dp)
                                }
                            },
                            showTopDivider = true,
                            onClick = { controller.openSubScreen(SubScreen.DOWNLOADS) }
                        )
                        YMenuRow(
                            title = "Audio",
                            subtitle = "Background EQ player",
                            badgeBg = p.accentSoft,
                            badgeContent = { YAnimatedEqBars(active = ui.activeItem != null, tint = p.accentText, size = 16.dp) },
                            trailing = { ChevronIcon(tint = p.textMuted, size = 14.dp) },
                            showTopDivider = true,
                            onClick = {
                                if (ui.activeItem != null) {
                                    if (!ui.audioOnly) controller.toggleAudioOnly()
                                    controller.reopenMinimizedPlayer()
                                } else {
                                    controller.openSubScreen(SubScreen.DOWNLOADS)
                                }
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun LibraryScreen(
    ui: NativeUiState,
    savedStreams: List<MediaItemRecord>,
    controller: YPlayController,
    bottomPadding: PaddingValues,
    modifier: Modifier = Modifier
) {
    val p = LocalYPlayPalette.current
    val videos = ui.deviceVideos

    var inlineQuery by remember { mutableStateOf("") }
    var sortMode by remember { mutableStateOf(0) } // 0 = Recent, 1 = Size, 2 = Name
    var showSavedOnly by remember { mutableStateOf(false) }
    val sortLabels = listOf("Date", "Size", "Name")

    val baseVideos = remember(videos, inlineQuery, sortMode) {
        val filtered = if (inlineQuery.isBlank()) videos else videos.filter {
            it.title.contains(inlineQuery.trim(), true) || it.channel.contains(inlineQuery.trim(), true)
        }
        when (sortMode) {
            1 -> filtered.sortedByDescending { it.sizeBytes }
            2 -> filtered.sortedBy { it.title.lowercase() }
            else -> filtered
        }
    }
    val folders = remember(baseVideos) {
        baseVideos.groupBy { it.channel.substringBefore(" • ").ifBlank { "Device" } }
            .toList()
            .sortedByDescending { it.second.size }
    }

    val displayedVideos = when {
        showSavedOnly -> emptyList()
        ui.libraryTab == LibraryFilterTab.ALL -> baseVideos
        ui.libraryTab == LibraryFilterTab.RECENT -> baseVideos.take(25)
        ui.libraryTab == LibraryFilterTab.FOLDERS -> if (ui.selectedFolder != null) {
            folders.firstOrNull { it.first == ui.selectedFolder }?.second.orEmpty()
        } else emptyList()
        else -> baseVideos
    }

    val selectedUnderlineIdx = when {
        showSavedOnly -> 2
        ui.libraryTab == LibraryFilterTab.FOLDERS -> 1
        ui.libraryTab == LibraryFilterTab.RECENT -> 3
        else -> 0
    }

    var isRefreshing by remember { mutableStateOf(false) }
    LaunchedEffect(isRefreshing) {
        if (isRefreshing) {
            kotlinx.coroutines.delay(550L)
            isRefreshing = false
        }
    }

    @OptIn(ExperimentalMaterial3Api::class)
    PullToRefreshBox(
        isRefreshing = isRefreshing,
        onRefresh = {
            if (!isRefreshing) {
                isRefreshing = true
                controller.refreshLocalVideos()
            }
        },
        modifier = modifier.fillMaxSize()
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = YTokens.Space16,
                end = YTokens.Space16,
                top = YTokens.Space8,
                bottom = bottomPadding.calculateBottomPadding() + YTokens.Space16
            ),
            verticalArrangement = Arrangement.spacedBy(YTokens.Space8)
        ) {
        item("lib_controls") {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                // Approved YT-style glowing crimson underline tabs (22_LibrarySubViews.png)
                YUnderlineTabs(
                    options = listOf("Local", "Folders", "Saved", "Recent"),
                    selectedIndex = selectedUnderlineIdx,
                    onSelect = { idx ->
                        showSavedOnly = (idx == 2)
                        when (idx) {
                            1 -> controller.setLibraryTab(LibraryFilterTab.FOLDERS)
                            3 -> controller.setLibraryTab(LibraryFilterTab.RECENT)
                            else -> controller.setLibraryTab(LibraryFilterTab.ALL)
                        }
                    }
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .height(42.dp)
                            .clip(CircleShape)
                            .background(p.input)
                            .border(1.dp, p.border, CircleShape)
                            .padding(horizontal = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(modifier = Modifier.weight(1f)) {
                            if (inlineQuery.isEmpty()) {
                                Text(
                                    text = "Search ${videos.size} local videos",
                                    color = p.textMuted,
                                    fontSize = 12.5.sp,
                                    maxLines = 1
                                )
                            }
                            BasicTextField(
                                value = inlineQuery,
                                onValueChange = { inlineQuery = it },
                                singleLine = true,
                                textStyle = MaterialTheme.typography.bodyMedium.copy(color = p.textPrimary, fontSize = 12.5.sp),
                                cursorBrush = SolidColor(p.accent),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        if (inlineQuery.isNotEmpty()) {
                            SearchCloseIcon(isCloseMode = true, tint = p.textSecondary, onClick = { inlineQuery = "" })
                        }
                    }
                    YGhostChip(
                        label = "${sortLabels[sortMode]} ↓",
                        onClick = { sortMode = (sortMode + 1) % sortLabels.size }
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (showSavedOnly) "${savedStreams.size} saved streams" else "${displayedVideos.size} items · ${folders.size} folders",
                        color = p.textSecondary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        YGhostChip(label = "Refresh", onClick = { controller.refreshLocalVideos() })
                        YAccentButton(text = "+ Add", onClick = { controller.launchVideoPicker() })
                    }
                }
            }
        }

        if (showSavedOnly) {
            if (savedStreams.isEmpty()) {
                item("saved_empty") {
                    Text(
                        text = "No saved streams yet. Tap Save on any link in Stream.",
                        color = p.textSecondary,
                        fontSize = YTokens.TextBody,
                        modifier = Modifier.padding(vertical = YTokens.Space16)
                    )
                }
            } else {
                items(savedStreams, key = { "saved_" + it.id }) { sItem ->
                    val meta = sItem.subtitle.ifBlank { "Stream" }
                    YFlatListRow(
                        title = sItem.title,
                        subtitle = if (sItem.durationSec > 0L) "$meta · ${formatDurationSec(sItem.durationSec)}" else meta,
                        leading = {
                            YProgressThumbnail(
                                sourceUrl = sItem.sourceUrl,
                                thumbUrl = sItem.thumbUrl,
                                cornerRadius = YTokens.RadiusChip,
                                modifier = Modifier.width(100.dp)
                            )
                        },
                        onClick = { controller.playStreamUrl(sItem.sourceUrl, sItem.title) }
                    )
                }
            }
        } else if (!ui.hasMediaPermission && videos.isEmpty()) {
            item("lib_perm") { PermissionLibraryCard(controller) }
        } else if (ui.libraryTab == LibraryFilterTab.FOLDERS && ui.selectedFolder == null) {
            items(folders, key = { it.first }) { (folderName, list) ->
                val folderSize = list.sumOf { it.sizeBytes.coerceAtLeast(0L) }
                YFlatListRow(
                    title = folderName,
                    subtitle = buildString {
                        append("${list.size} videos")
                        if (folderSize > 0L) append(" · ${StorageBreakdownCalculator.formatBytes(folderSize)}")
                    },
                    trailing = { ChevronIcon(tint = p.textMuted) },
                    onClick = { controller.setSelectedFolder(folderName) }
                )
            }
        } else {
            if (ui.libraryTab == LibraryFilterTab.FOLDERS && ui.selectedFolder != null) {
                item("folder_back") {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .defaultMinSize(minHeight = YTokens.TouchTargetMin)
                            .clickable { controller.setSelectedFolder(null) }
                            .padding(vertical = 4.dp)
                    ) {
                        BackArrowIcon(size = 16.dp, tint = p.accentText, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("All folders / ${ui.selectedFolder}", color = p.accentText, fontSize = YTokens.TextBody, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
            if (displayedVideos.isEmpty()) {
                item("lib_empty") {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(vertical = YTokens.Space16),
                        verticalArrangement = Arrangement.spacedBy(YTokens.Space12)
                    ) {
                        Text("No device videos found", color = p.textPrimary, fontSize = YTokens.TextTitle, fontWeight = FontWeight.SemiBold)
                        Row(horizontalArrangement = Arrangement.spacedBy(YTokens.Space8)) {
                            YAccentButton(text = "+ Add videos", onClick = { controller.launchVideoPicker() })
                            YGhostChip(label = "Pick folder", onClick = { controller.launchFolderPicker() })
                        }
                    }
                }
            } else {
                items(displayedVideos, key = { it.id }) { vid ->
                    LocalVideoRowCard(video = vid, allVideos = displayedVideos, controller = controller)
                }
            }
        }

        if (!showSavedOnly && savedStreams.isNotEmpty()) {
            item("saved_streams_hdr") { YSectionLabel("Saved streams") }
            items(savedStreams, key = { "saved_" + it.id }) { sItem ->
                val meta = sItem.subtitle.ifBlank { "Stream" }
                YFlatListRow(
                    title = sItem.title,
                    subtitle = if (sItem.durationSec > 0L) "$meta · ${formatDurationSec(sItem.durationSec)}" else meta,
                    leading = {
                        YProgressThumbnail(
                            sourceUrl = sItem.sourceUrl,
                            thumbUrl = sItem.thumbUrl,
                            cornerRadius = YTokens.RadiusChip,
                            modifier = Modifier.width(100.dp)
                        )
                    },
                    onClick = { controller.playStreamUrl(sItem.sourceUrl, sItem.title) }
                )
            }
        }
        }
    }
}

@Composable
fun PlaylistsScreen(
    ui: NativeUiState,
    playlists: List<PlaylistRecord>,
    controller: YPlayController,
    bottomPadding: PaddingValues,
    modifier: Modifier = Modifier
) {
    val p = LocalYPlayPalette.current
    var showCreate by remember { mutableStateOf(false) }
    var showImportYt by remember { mutableStateOf(false) }

    if (ui.activePlaylistId != null && ui.subScreen == SubScreen.PLAYLIST_DETAIL) {
        val activePl = playlists.firstOrNull { it.id == ui.activePlaylistId }
        val entries = remember(activePl?.id, activePl?.updatedAt) {
            activePl?.let { controller.dataRepo.getPlaylistEntries(it.id) }.orEmpty()
        }
        var showRename by remember { mutableStateOf(false) }

        LazyColumn(
            modifier = modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = YTokens.Space16,
                end = YTokens.Space16,
                top = YTokens.Space8,
                bottom = bottomPadding.calculateBottomPadding() + YTokens.Space16
            ),
            verticalArrangement = Arrangement.spacedBy(YTokens.Space8)
        ) {
            item("pl_head") {
                com.yplay.player.ui.components.YSimpleCard {
                    Text(activePl?.name ?: "Playlist", color = p.textPrimary, fontSize = 21.sp, fontWeight = FontWeight.ExtraBold)
                    Text("${entries.size} tracks", color = p.textSecondary, fontSize = 12.5.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(YTokens.Space8)) {
                        YAccentButton(
                            text = "Play All",
                            enabled = entries.isNotEmpty(),
                            onClick = {
                                val queue = entries.map {
                                    PlayerQueueItem(
                                        id = it.mediaId,
                                        title = it.title,
                                        subtitle = it.subtitle,
                                        sourceUrl = it.sourceUrl,
                                        thumbUrl = it.thumbUrl,
                                        durationSec = it.durationSec,
                                        isLocal = it.isLocal,
                                        localUri = if (it.isLocal) runCatching { Uri.parse(it.sourceUrl) }.getOrNull() else null
                                    )
                                }
                                controller.startQueuePlayback(queue, 0)
                            }
                        )
                        if (activePl != null && activePl.sourceUrl.isNotBlank()) {
                            YGhostChip(
                                label = if (ui.playlistImportBusy) "..." else "Sync",
                                onClick = { controller.syncPlaylistFromSourceUrl(activePl) }
                            )
                        }
                        YGhostChip(label = "Rename", onClick = { showRename = true })
                        if (activePl != null) {
                            YGhostChip(
                                label = "Delete",
                                onClick = {
                                    controller.dataRepo.deletePlaylist(activePl.id)
                                    controller.openSubScreen(SubScreen.PLAYLISTS)
                                }
                            )
                        }
                    }
                }
            }
            if (entries.isEmpty()) {
                item("pl_empty") {
                    Column(modifier = Modifier.padding(vertical = YTokens.Space12)) {
                        Text("Empty playlist", color = p.textPrimary, fontSize = YTokens.TextTitle, fontWeight = FontWeight.SemiBold)
                        Text("Tap + on any stream or local video to add tracks.", color = p.textSecondary, fontSize = YTokens.TextBody)
                    }
                }
            } else {
                items(entries, key = { "${it.playlistId}_${it.position}" }) { entry ->
                    val meta = buildString {
                        append(entry.subtitle.ifBlank { if (entry.isLocal) "Local" else "Stream" })
                        if (entry.durationSec > 0L) append(" · ${formatDurationSec(entry.durationSec)}")
                    }
                    YFlatListRow(
                        title = entry.title,
                        subtitle = meta,
                        leading = {
                            YProgressThumbnail(
                                sourceUrl = entry.sourceUrl,
                                thumbUrl = entry.thumbUrl,
                                isLocal = entry.isLocal,
                                cornerRadius = YTokens.RadiusChip,
                                modifier = Modifier.width(100.dp)
                            )
                        },
                        trailing = {
                            YGhostChip(
                                label = "Remove",
                                onClick = {
                                    if (activePl != null) {
                                        val next = entries.filterNot { it.position == entry.position }
                                        controller.dataRepo.replacePlaylistEntries(activePl.id, next)
                                    }
                                }
                            )
                        },
                        onClick = {
                            val queue = entries.map {
                                PlayerQueueItem(
                                    id = it.mediaId,
                                    title = it.title,
                                    subtitle = it.subtitle,
                                    sourceUrl = it.sourceUrl,
                                    thumbUrl = it.thumbUrl,
                                    durationSec = it.durationSec,
                                    isLocal = it.isLocal,
                                    localUri = if (it.isLocal) runCatching { Uri.parse(it.sourceUrl) }.getOrNull() else null
                                )
                            }
                            controller.startQueuePlayback(queue, entry.position)
                        }
                    )
                }
            }
        }
        if (showRename && activePl != null) {
            var newName by remember { mutableStateOf(activePl.name) }
            AlertDialog(
                onDismissRequest = { showRename = false },
                title = { Text("Rename Playlist") },
                text = { OutlinedTextField(value = newName, onValueChange = { newName = it }, singleLine = true) },
                confirmButton = {
                    TextButton(onClick = {
                        controller.dataRepo.renamePlaylist(activePl.id, newName)
                        showRename = false
                    }) { Text("Save") }
                },
                dismissButton = { TextButton(onClick = { showRename = false }) { Text("Cancel") } }
            )
        }
        return
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = YTokens.Space16,
            end = YTokens.Space16,
            top = YTokens.Space8,
            bottom = bottomPadding.calculateBottomPadding() + YTokens.Space16
        ),
        verticalArrangement = Arrangement.spacedBy(YTokens.Space8)
    ) {
        item("pls_header") {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                YUnderlineTabs(
                    options = listOf("My lists (${playlists.size})", "Import"),
                    selectedIndex = 0,
                    onSelect = { idx -> if (idx == 1) showImportYt = true }
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    YSectionLabel("Collections")
                    Row(horizontalArrangement = Arrangement.spacedBy(YTokens.Space8)) {
                        YGhostChip(label = "Import YT/Spotify", onClick = { showImportYt = true })
                        YAccentButton(text = "+ New", onClick = { showCreate = true })
                    }
                }
            }
        }

        items(playlists, key = { it.id }) { pl ->
            val kind = detectPlaylistSource(pl.sourceUrl)
            YFlatListRow(
                title = pl.name,
                subtitle = when (kind) {
                    com.yplay.player.ui.components.PlaylistSourceKind.YOUTUBE -> "Imported from YouTube · ${pl.itemCount} tracks"
                    com.yplay.player.ui.components.PlaylistSourceKind.SPOTIFY -> "Imported from Spotify · ${pl.itemCount} tracks"
                    com.yplay.player.ui.components.PlaylistSourceKind.LOCAL -> "Local playlist · ${pl.itemCount} items"
                },
                leading = { PlaylistSourceBadgeIcon(kind = kind, size = 38.dp) },
                trailing = { ChevronIcon(tint = p.textMuted) },
                onClick = { controller.openSubScreen(SubScreen.PLAYLIST_DETAIL, playlistId = pl.id) }
            )
        }
    }

    if (showCreate) {
        var name by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showCreate = false },
            title = { Text("New Playlist") },
            text = { OutlinedTextField(value = name, onValueChange = { name = it }, singleLine = true, label = { Text("Name") }) },
            confirmButton = {
                TextButton(onClick = {
                    controller.dataRepo.createPlaylist(name)
                    showCreate = false
                }) { Text("Create") }
            },
            dismissButton = { TextButton(onClick = { showCreate = false }) { Text("Cancel") } }
        )
    }

    if (showImportYt) {
        AunixImportPlaylistDialog(
            onImport = { url -> controller.importYouTubePlaylist(url) },
            onDismiss = { showImportYt = false }
        )
    }
}

@Composable
fun SearchScreen(
    ui: NativeUiState,
    recentStreams: List<RecentStreamRecord>,
    playlists: List<PlaylistRecord>,
    searchHistory: List<String>,
    controller: YPlayController,
    bottomPadding: PaddingValues,
    modifier: Modifier = Modifier
) {
    val p = LocalYPlayPalette.current
    // Strict separation: 0 = Library only, 1 = YouTube only (NEVER mix results!)
    var isYouTubeMode by remember { mutableStateOf(false) }
    val q = if (isYouTubeMode) ui.discoverQuery.trim() else ui.searchQuery.trim()
    val matchingVideos = remember(q, ui.deviceVideos) {
        if (q.isBlank()) ui.deviceVideos.take(12)
        else ui.deviceVideos.filter { it.title.contains(q, true) || it.channel.contains(q, true) }
    }
    val matchingStreams = remember(q, recentStreams) {
        if (q.isBlank()) emptyList()
        else recentStreams.filter { it.title.contains(q, true) || it.extractorName.contains(q, true) }
    }
    val matchingPlaylists = remember(q, playlists) {
        if (q.isBlank()) playlists
        else playlists.filter { it.name.contains(q, true) }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = YTokens.Space16,
            end = YTokens.Space16,
            top = YTokens.Space8,
            bottom = bottomPadding.calculateBottomPadding() + YTokens.Space16
        ),
        verticalArrangement = Arrangement.spacedBy(YTokens.Space8)
    ) {
        item("search_split") {
            YSegmentedTabs(
                options = listOf("Library only", "YouTube only"),
                selectedIndex = if (isYouTubeMode) 1 else 0,
                onSelect = { idx ->
                    isYouTubeMode = (idx == 1)
                }
            )
        }

        item("search_bar") {
            val activeValue = if (isYouTubeMode) ui.discoverQuery else ui.searchQuery
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = YTokens.TouchTargetMin)
                    .clip(CircleShape)
                    .background(p.input)
                    .border(1.dp, p.border, CircleShape)
                    .padding(horizontal = YTokens.Space16),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(modifier = Modifier.weight(1f)) {
                    if (activeValue.isEmpty()) {
                        Text(
                            text = if (isYouTubeMode) "Search YouTube videos only" else "Search local videos & playlists",
                            color = p.textMuted,
                            fontSize = YTokens.TextBody
                        )
                    }
                    BasicTextField(
                        value = activeValue,
                        onValueChange = { txt ->
                            if (isYouTubeMode) controller.updateDiscoverQuery(txt, immediate = false)
                            else controller.setSearchQuery(txt)
                        },
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodyMedium.copy(color = p.textPrimary, fontSize = YTokens.TextBody),
                        cursorBrush = SolidColor(p.accent),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = {
                            if (isYouTubeMode) controller.updateDiscoverQuery(ui.discoverQuery, immediate = true)
                            else controller.dataRepo.recordSearchQuery(q)
                        }),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                SearchCloseIcon(
                    isCloseMode = activeValue.isNotEmpty(),
                    tint = p.textSecondary,
                    onClick = {
                        if (isYouTubeMode) {
                            if (ui.discoverQuery.isNotEmpty()) controller.clearDiscoverSearch()
                            else controller.openSubScreen(SubScreen.NONE)
                        } else {
                            if (ui.searchQuery.isNotEmpty()) controller.setSearchQuery("")
                            else controller.openSubScreen(SubScreen.NONE)
                        }
                    }
                )
            }
        }

        if (!isYouTubeMode) {
            item("search_lib_count") {
                val totalMatches = matchingVideos.size + matchingPlaylists.size + matchingStreams.size
                Text(
                    text = if (q.isBlank()) "On this device · ${ui.deviceVideos.size} videos · ${playlists.size} playlists"
                    else "On this device · $totalMatches matches",
                    color = p.textSecondary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.padding(vertical = 2.dp)
                )
            }
            if (searchHistory.isNotEmpty() && q.isBlank()) {
                item("search_hist") {
                    Column(verticalArrangement = Arrangement.spacedBy(YTokens.Space8)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            YSectionLabel("Recent searches")
                            YGhostChip(label = "Clear", onClick = { controller.dataRepo.clearSearchHistory() })
                        }
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(YTokens.Space8)) {
                            items(searchHistory, key = { "hist_$it" }) { term ->
                                YGhostChip(label = term, onClick = { controller.setSearchQuery(term) })
                            }
                        }
                    }
                }
            }
            items(matchingVideos, key = { "sv_" + it.id }) { vid ->
                LocalVideoRowCard(video = vid, allVideos = matchingVideos, controller = controller)
            }
            if (matchingPlaylists.isNotEmpty()) {
                item("lib_search_pl_hdr") { YSectionLabel("Playlists") }
                items(matchingPlaylists, key = { "sp_" + it.id }) { pl ->
                    val kind = detectPlaylistSource(pl.sourceUrl)
                    YFlatListRow(
                        title = pl.name,
                        subtitle = "${kind.label} · ${pl.itemCount} items",
                        leading = { PlaylistSourceBadgeIcon(kind = kind, size = 34.dp) },
                        trailing = { YStatusPill(text = "Playlist") },
                        onClick = { controller.openSubScreen(SubScreen.PLAYLIST_DETAIL, playlistId = pl.id) }
                    )
                }
            }
            if (matchingStreams.isNotEmpty()) {
                item("lib_search_st_hdr") { YSectionLabel("Local history") }
                items(matchingStreams, key = { "ss_" + it.id }) { st ->
                    YFlatListRow(
                        title = st.title,
                        subtitle = st.extractorName.ifBlank { "Stream" },
                        leading = {
                            YProgressThumbnail(
                                sourceUrl = st.sourceUrl,
                                thumbUrl = st.thumbUrl,
                                isLive = st.isLive,
                                cornerRadius = YTokens.RadiusChip,
                                modifier = Modifier.width(100.dp)
                            )
                        },
                        trailing = { YStatusPill(text = "Stream") },
                        onClick = {
                            controller.dataRepo.recordSearchQuery(q)
                            controller.playStreamUrl(st.sourceUrl, st.title)
                        }
                    )
                }
            }
        } else {
            item("search_yt_label") {
                Text(
                    text = if (q.isBlank()) "Type a keyword to search YouTube only."
                    else "YouTube only · ${ui.discoverResults.size} results",
                    color = p.textSecondary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.padding(vertical = 2.dp)
                )
            }
            if (ui.discoverLoading) {
                item("yt_sr_loading") {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 20.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CircularProgressIndicator(color = p.accent, modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(10.dp))
                        Text("Searching YouTube...", color = p.textSecondary, fontSize = YTokens.TextBody)
                    }
                }
            } else if (ui.discoverError.isNotBlank() && ui.discoverResults.isEmpty()) {
                item("yt_sr_err") {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(ui.discoverError, color = p.destructiveText, fontSize = YTokens.TextBody)
                        YGhostChip(label = "Retry", onClick = { controller.updateDiscoverQuery(ui.discoverQuery, immediate = true) })
                    }
                }
            } else {
                items(ui.discoverResults, key = { "ytsr_" + it.url }) { entry ->
                    val meta = buildString {
                        append(entry.channel)
                        if (entry.isLive) append(" · LIVE")
                        else if (entry.durationSec > 0L) append(" · ${formatDurationSec(entry.durationSec)}")
                    }
                    val qItem = remember(entry.url) { controller.queueItemForFeedEntry(entry) }
                    YFlatListRow(
                        title = entry.title,
                        subtitle = meta,
                        leading = {
                            YProgressThumbnail(
                                sourceUrl = entry.url,
                                thumbUrl = entry.thumbUrl,
                                isLive = entry.isLive,
                                cornerRadius = YTokens.RadiusChip,
                                modifier = Modifier.width(104.dp)
                            )
                        },
                        trailing = {
                            YGhostChip(label = "+", onClick = { controller.setPlaylistPickerFor(qItem) })
                        },
                        onClick = { controller.playYouTubeFeedEntry(entry, ui.discoverResults) }
                    )
                }
            }
        }
    }
}

@Composable
private fun PermissionLibraryCard(controller: YPlayController) {
    val p = LocalYPlayPalette.current
    YMatteCard {
        Text("Video access", color = p.textPrimary, fontSize = YTokens.TextTitle, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(4.dp))
        Text(
            text = "Allow media permission to scan local folders automatically, or pick individual files with Android Storage.",
            color = p.textSecondary,
            fontSize = YTokens.TextBody
        )
        Spacer(Modifier.height(YTokens.Space12))
        Row(horizontalArrangement = Arrangement.spacedBy(YTokens.Space8)) {
            YAccentButton(text = "Allow access", onClick = { controller.requestMediaPermission() })
            YGhostChip(label = "Pick files", onClick = { controller.launchVideoPicker() })
        }
    }
}

@Composable
private fun LocalVideoRowCard(
    video: DeviceVideoEntry,
    allVideos: List<DeviceVideoEntry>,
    controller: YPlayController
) {
    val p = LocalYPlayPalette.current
    val queueItem = PlayerQueueItem(
        id = video.id,
        title = video.title,
        subtitle = video.channel,
        sourceUrl = video.uri.toString(),
        durationSec = video.durationSec,
        isLocal = true,
        localUri = video.uri
    )
    val meta = buildString {
        append(video.channel)
        if (video.durationSec > 0L) append(" · ${formatDurationSec(video.durationSec)}")
        if (video.height >= 2160) append(" · 4K")
        else if (video.height >= 1080) append(" · 1080p")
    }
    YFlatListRow(
        title = video.title,
        subtitle = meta,
        leading = {
            YProgressThumbnail(
                sourceUrl = video.uri.toString(),
                thumbUrl = "",
                isLocal = true,
                cornerRadius = YTokens.RadiusChip,
                modifier = Modifier.width(100.dp)
            )
        },
        trailing = {
            Box(
                modifier = Modifier
                    .defaultMinSize(minWidth = YTokens.TouchTargetMin, minHeight = YTokens.TouchTargetMin)
                    .yPressScaleClickable { controller.setPlaylistPickerFor(queueItem) },
                contentAlignment = Alignment.Center
            ) {
                PlaylistQueueIcon(size = YTokens.IconSm, tint = p.textSecondary, contentDescription = "Add to playlist")
            }
        },
        onClick = { controller.playLocalVideo(video, allVideos) }
    )
}
