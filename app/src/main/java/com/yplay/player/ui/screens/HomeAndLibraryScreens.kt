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
import com.yplay.player.data.WatchProgressRecord
import com.yplay.player.data.XiTrueEngine
import com.yplay.player.data.XiTrueSummary
import com.yplay.player.data.YPlaySettings
import com.yplay.player.twins.TwinsHeartsIcon
import com.yplay.player.media.DeviceVideoEntry
import com.yplay.player.ui.components.YAccentButton
import com.yplay.player.ui.components.YFlatListRow
import com.yplay.player.ui.components.YGhostChip
import com.yplay.player.ui.components.YHeroCard
import com.yplay.player.ui.components.YMatteCard
import com.yplay.player.ui.components.YProgressThumbnail
import com.yplay.player.ui.components.YSecondaryPill
import com.yplay.player.ui.components.YSectionLabel
import com.yplay.player.ui.components.YSegmentedPills
import com.yplay.player.ui.components.formatDurationMs
import com.yplay.player.ui.components.formatDurationSec
import com.yplay.player.ui.components.yPressScaleClickable
import com.yplay.player.ui.icons.BackArrowIcon
import com.yplay.player.ui.icons.ChevronIcon
import com.yplay.player.ui.icons.DownloadBadgeIcon
import com.yplay.player.ui.icons.FolderOpenIcon
import com.yplay.player.ui.icons.LibraryStackIcon
import com.yplay.player.ui.icons.MainNavTab
import com.yplay.player.ui.icons.PlaylistQueueIcon
import com.yplay.player.ui.icons.SearchCloseIcon
import com.yplay.player.ui.state.LibraryFilterTab
import com.yplay.player.ui.state.NativeUiState
import com.yplay.player.ui.state.PlayerQueueItem
import com.yplay.player.ui.state.SearchFilterTab
import com.yplay.player.ui.state.SubScreen
import com.yplay.player.ui.state.YPlayController
import com.yplay.player.ui.theme.LocalYPlayPalette
import com.yplay.player.ui.theme.YTokens
import com.yplay.player.xitrue.XiTrueExpiryMode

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
            // 1. XiTrue Wood Profile Strip Card (exact mockup)
            item("home_xitrue_strip") {
                val woodBorder = Color(0xFFD89A6A).copy(alpha = if (p.accent == Color.White) 0.28f else 0.36f)
                val woodBg = androidx.compose.ui.graphics.Brush.linearGradient(
                    listOf(
                        if (p.accent == Color.White) p.pill else Color(0xFFD89A6A).copy(alpha = 0.20f),
                        p.surface
                    )
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = YTokens.Space14)
                        .clip(RoundedCornerShape(YTokens.RadiusCardSm))
                        .background(woodBg)
                        .border(1.dp, woodBorder, RoundedCornerShape(YTokens.RadiusCardSm))
                        .yPressScaleClickable { controller.setShowXiTrueCard(true) }
                        .padding(horizontal = 12.dp, vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    com.yplay.player.ui.components.YProfileAvatarBadge(
                        displayName = settings.xitrueDisplayName,
                        avatarPath = settings.profileAvatarPath,
                        size = 42.dp
                    )
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "XiTrue · ${xitrueSummary.rank.displayName}",
                                color = p.textPrimary,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.ExtraBold,
                                maxLines = 1
                            )
                            com.yplay.player.ui.components.YStatusPill(
                                text = "TIER ${xitrueSummary.rank.ordinal + 1}",
                                tone = com.yplay.player.ui.components.YPillTone.WOOD
                            )
                        }
                        val handle = settings.profileHandle.trim().removePrefix("@").ifBlank { "profile" }
                        Text(
                            text = "@$handle · ${xitrueSummary.streakDays}d streak · ${xitrueSummary.points} pts",
                            color = p.textSecondary,
                            fontSize = 11.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(30.dp)
                            .clip(androidx.compose.foundation.shape.CircleShape)
                            .background(p.pill)
                            .border(1.dp, p.border, androidx.compose.foundation.shape.CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        ChevronIcon(tint = p.textSecondary, size = 14.dp)
                    }
                }
            }

            // 2. 3-Slide Gradient Hero Carousel (Continue Watching / TWINS Live Sync / Daily Goal)
            item("home_hero_carousel") {
                val twinsState by controller.twinsController.roomState.collectAsState()
                val pagerState = androidx.compose.foundation.pager.rememberPagerState(pageCount = { 3 })
                val topWatch = watchProgress.firstOrNull()
                Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    androidx.compose.foundation.pager.HorizontalPager(
                        state = pagerState,
                        contentPadding = PaddingValues(horizontal = YTokens.Space14),
                        pageSpacing = 10.dp,
                        modifier = Modifier.fillMaxWidth()
                    ) { page ->
                        when (page) {
                            0 -> {
                                val grad = if (p.accent == Color.White) {
                                    androidx.compose.ui.graphics.Brush.linearGradient(listOf(p.surface, p.surface))
                                } else {
                                    androidx.compose.ui.graphics.Brush.linearGradient(listOf(Color(0xFF251018), Color(0xFFFE2E4B)))
                                }
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(132.dp)
                                        .clip(RoundedCornerShape(YTokens.RadiusCardLg))
                                        .background(grad)
                                        .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(YTokens.RadiusCardLg))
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
                                        .padding(15.dp),
                                    verticalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .clip(androidx.compose.foundation.shape.CircleShape)
                                                .background(Color.Black.copy(alpha = 0.34f))
                                                .border(1.dp, Color.White.copy(alpha = 0.22f), androidx.compose.foundation.shape.CircleShape)
                                                .padding(horizontal = 9.dp, vertical = 4.dp)
                                        ) {
                                            Text("Continue Watching", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold)
                                        }
                                        Box(
                                            modifier = Modifier
                                                .size(40.dp)
                                                .clip(androidx.compose.foundation.shape.CircleShape)
                                                .background(Color.Black.copy(alpha = 0.38f))
                                                .border(1.dp, Color.White.copy(alpha = 0.24f), androidx.compose.foundation.shape.CircleShape),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            com.yplay.player.ui.icons.PlayTriangleIcon(size = 16.dp, tint = Color.White)
                                        }
                                    }
                                    Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                                        Text(
                                            text = topWatch?.title ?: "Paste a link or play local media",
                                            color = Color.White,
                                            fontSize = 15.5.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(5.dp)
                                                .clip(androidx.compose.foundation.shape.CircleShape)
                                                .background(Color.White.copy(alpha = 0.24f))
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth((topWatch?.progressFraction ?: 0.08f).coerceIn(0.05f, 1f))
                                                    .height(5.dp)
                                                    .clip(androidx.compose.foundation.shape.CircleShape)
                                                    .background(Color.White)
                                            )
                                        }
                                    }
                                }
                            }
                            1 -> {
                                val grad = if (p.accent == Color.White) {
                                    androidx.compose.ui.graphics.Brush.linearGradient(listOf(p.surface, p.surface))
                                } else {
                                    androidx.compose.ui.graphics.Brush.linearGradient(listOf(Color(0xFF0E281B), Color(0xFF16A34A)))
                                }
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(132.dp)
                                        .clip(RoundedCornerShape(YTokens.RadiusCardLg))
                                        .background(grad)
                                        .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(YTokens.RadiusCardLg))
                                        .yPressScaleClickable { controller.openSubScreen(SubScreen.TWINS) }
                                        .padding(15.dp),
                                    verticalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .clip(androidx.compose.foundation.shape.CircleShape)
                                                .background(Color.Black.copy(alpha = 0.34f))
                                                .border(1.dp, Color.White.copy(alpha = 0.22f), androidx.compose.foundation.shape.CircleShape)
                                                .padding(horizontal = 9.dp, vertical = 4.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                                        ) {
                                            com.yplay.player.ui.components.YPulseDot(color = Color(0xFF4ADE80), size = 6.dp)
                                            Text("TWINS Live Sync", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold)
                                        }
                                        Text(
                                            text = if (twinsState.active) "${kotlin.math.abs(twinsState.driftMs)} ms" else "5s Sync",
                                            color = Color.White,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.ExtraBold
                                        )
                                    }
                                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                        Text(
                                            text = "Watch together in sync",
                                            color = Color.White,
                                            fontSize = 16.sp,
                                            fontWeight = FontWeight.ExtraBold
                                        )
                                        Text(
                                            text = if (twinsState.active) "${twinsState.peerCount} watching · ${twinsState.roomCode}" else "Host-authoritative rooms & live chat",
                                            color = Color.White.copy(alpha = 0.88f),
                                            fontSize = 11.5.sp
                                        )
                                    }
                                }
                            }
                            else -> {
                                val grad = if (p.accent == Color.White) {
                                    androidx.compose.ui.graphics.Brush.linearGradient(listOf(p.surface, p.surface))
                                } else {
                                    androidx.compose.ui.graphics.Brush.linearGradient(listOf(Color(0xFF332113), Color(0xFFD89A6A)))
                                }
                                val watchedMin = xitrueSummary.totalMinutes.coerceAtLeast(0L)
                                val goalMin = 60L
                                val frac = (watchedMin.toFloat() / goalMin.toFloat()).coerceIn(0.05f, 1f)
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(132.dp)
                                        .clip(RoundedCornerShape(YTokens.RadiusCardLg))
                                        .background(grad)
                                        .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(YTokens.RadiusCardLg))
                                        .yPressScaleClickable { controller.setShowXiTrueCard(true) }
                                        .padding(15.dp),
                                    verticalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .clip(androidx.compose.foundation.shape.CircleShape)
                                            .background(Color.Black.copy(alpha = 0.34f))
                                            .border(1.dp, Color.White.copy(alpha = 0.22f), androidx.compose.foundation.shape.CircleShape)
                                            .padding(horizontal = 9.dp, vertical = 4.dp)
                                    ) {
                                        Text("Daily Goal", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold)
                                    }
                                    Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                                        Text(
                                            text = "${watchedMin % 1000} / $goalMin min",
                                            color = Color.White,
                                            fontSize = 21.sp,
                                            fontWeight = FontWeight.ExtraBold
                                        )
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(5.dp)
                                                .clip(androidx.compose.foundation.shape.CircleShape)
                                                .background(Color.White.copy(alpha = 0.24f))
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth(frac)
                                                    .height(5.dp)
                                                    .clip(androidx.compose.foundation.shape.CircleShape)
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
                                    .clip(androidx.compose.foundation.shape.CircleShape)
                                    .background(if (active) p.accent else p.border)
                            )
                        }
                    }
                }
            }

            // 3. 2-Column Bento Grid: YouTube & TWINS (exact mockup)
            item("home_bento_row") {
                val twinsState by controller.twinsController.roomState.collectAsState()
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = YTokens.Space14),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    com.yplay.player.ui.components.YSimpleCard(
                        cornerRadius = YTokens.RadiusCardSm,
                        contentPadding = PaddingValues(11.dp),
                        modifier = Modifier.weight(1f),
                        onClick = { controller.openSubScreen(SubScreen.YT_FEED) }
                    ) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(RoundedCornerShape(YTokens.RadiusIconBadge))
                                .background(p.accentSoft),
                            contentAlignment = Alignment.Center
                        ) {
                            com.yplay.player.ui.icons.PlayTriangleIcon(size = 15.dp, tint = p.accentText)
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                            Text("YouTube", color = p.textPrimary, fontSize = 13.5.sp, fontWeight = FontWeight.ExtraBold)
                            Text("Feed, subs & mixes", color = p.textSecondary, fontSize = 10.5.sp, maxLines = 1)
                        }
                    }
                    com.yplay.player.ui.components.YSimpleCard(
                        cornerRadius = YTokens.RadiusCardSm,
                        contentPadding = PaddingValues(11.dp),
                        modifier = Modifier.weight(1f),
                        onClick = { controller.openSubScreen(SubScreen.TWINS) }
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(RoundedCornerShape(YTokens.RadiusIconBadge))
                                    .background(p.success.copy(alpha = 0.16f)),
                                contentAlignment = Alignment.Center
                            ) {
                                TwinsHeartsIcon(tint = p.success, size = 18.dp)
                            }
                            if (twinsState.active) {
                                com.yplay.player.ui.components.YPulseDot(color = p.success, size = 7.dp)
                            }
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                            Text("TWINS", color = p.textPrimary, fontSize = 13.5.sp, fontWeight = FontWeight.ExtraBold)
                            Text(
                                text = if (twinsState.active) "Room active · ${twinsState.peerCount}" else "Start a party",
                                color = p.textSecondary,
                                fontSize = 10.5.sp,
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            // 4. Grouped Blurred Card Menu: Library, Playlists, Audio (exact mockup)
            item("home_nav_group") {
                Box(modifier = Modifier.padding(horizontal = YTokens.Space14)) {
                    com.yplay.player.ui.components.YMenuGroupCard {
                        com.yplay.player.ui.components.YMenuRow(
                            title = "Library",
                            subtitle = "Saved videos & streams",
                            badgeBg = p.infoSoft,
                            badgeContent = { LibraryStackIcon(size = 16.dp, tint = p.info) },
                            trailing = {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    com.yplay.player.ui.components.YStatusPill(text = "${videos.size}")
                                    ChevronIcon(tint = p.textMuted, size = 14.dp)
                                }
                            },
                            onClick = { controller.openSubScreen(SubScreen.LIBRARY) }
                        )
                        com.yplay.player.ui.components.YMenuRow(
                            title = "Playlists",
                            subtitle = "Curated collections",
                            badgeBg = p.goldSoft,
                            badgeContent = { PlaylistQueueIcon(size = 16.dp, tint = p.gold) },
                            trailing = {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    com.yplay.player.ui.components.YStatusPill(text = "${playlists.size}")
                                    ChevronIcon(tint = p.textMuted, size = 14.dp)
                                }
                            },
                            showTopDivider = true,
                            onClick = { controller.openSubScreen(SubScreen.PLAYLISTS) }
                        )
                        com.yplay.player.ui.components.YMenuRow(
                            title = "Audio",
                            subtitle = "Background EQ player",
                            badgeBg = p.accentSoft,
                            badgeContent = { com.yplay.player.ui.icons.YAnimatedEqBars(active = ui.activeItem != null, tint = p.accentText, size = 16.dp) },
                            trailing = {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    com.yplay.player.ui.components.YStatusPill(text = "${downloadJobs.size}")
                                    ChevronIcon(tint = p.textMuted, size = 14.dp)
                                }
                            },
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
    val folders = remember(videos) {
        videos.groupBy { it.channel.substringBefore(" • ").ifBlank { "Device" } }
            .toList()
            .sortedByDescending { it.second.size }
    }

    val displayedVideos = when (ui.libraryTab) {
        LibraryFilterTab.ALL -> videos
        LibraryFilterTab.RECENT -> videos.take(25)
        LibraryFilterTab.FOLDERS -> if (ui.selectedFolder != null) {
            folders.firstOrNull { it.first == ui.selectedFolder }?.second.orEmpty()
        } else emptyList()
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
                com.yplay.player.ui.components.YSegmentedTabs(
                    options = listOf("All", "Recent", "Folders"),
                    selectedIndex = when (ui.libraryTab) {
                        LibraryFilterTab.ALL -> 0
                        LibraryFilterTab.RECENT -> 1
                        LibraryFilterTab.FOLDERS -> 2
                    },
                    onSelect = { idx ->
                        val next = when (idx) {
                            1 -> LibraryFilterTab.RECENT
                            2 -> LibraryFilterTab.FOLDERS
                            else -> LibraryFilterTab.ALL
                        }
                        controller.setLibraryTab(next)
                    }
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "${displayedVideos.size} items · ${folders.size} folders",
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

        if (!ui.hasMediaPermission && videos.isEmpty()) {
            item("lib_perm") { PermissionLibraryCard(controller) }
        } else if (ui.libraryTab == LibraryFilterTab.FOLDERS && ui.selectedFolder == null) {
            items(folders, key = { it.first }) { (folderName, list) ->
                YFlatListRow(
                    title = folderName,
                    subtitle = "${list.size} videos",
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

        if (savedStreams.isNotEmpty()) {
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
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                YSectionLabel("My playlists (${playlists.size})")
                Row(horizontalArrangement = Arrangement.spacedBy(YTokens.Space8)) {
                    YGhostChip(label = "+ Import YT/Spotify", onClick = { showImportYt = true })
                    YAccentButton(text = "+ New", onClick = { showCreate = true })
                }
            }
        }

        items(playlists, key = { it.id }) { pl ->
            YFlatListRow(
                title = pl.name,
                subtitle = "${pl.itemCount} tracks",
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
        var url by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showImportYt = false },
            title = { Text("Import Playlist") },
            text = {
                OutlinedTextField(
                    value = url,
                    onValueChange = { url = it },
                    singleLine = true,
                    label = { Text("YouTube or Spotify playlist URL") }
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    controller.importYouTubePlaylist(url)
                    showImportYt = false
                }) { Text("Import") }
            },
            dismissButton = { TextButton(onClick = { showImportYt = false }) { Text("Cancel") } }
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
    val q = ui.searchQuery.trim()
    val matchingVideos = remember(q, ui.deviceVideos) {
        if (q.isBlank()) ui.deviceVideos.take(10)
        else ui.deviceVideos.filter { it.title.contains(q, true) || it.channel.contains(q, true) }
    }
    val matchingStreams = remember(q, recentStreams) {
        if (q.isBlank()) recentStreams.take(10)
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
        item("search_bar") {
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
                    if (ui.searchQuery.isEmpty()) {
                        Text("Search videos, streams, playlists", color = p.textMuted, fontSize = YTokens.TextBody)
                    }
                    BasicTextField(
                        value = ui.searchQuery,
                        onValueChange = { controller.setSearchQuery(it) },
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodyMedium.copy(color = p.textPrimary, fontSize = YTokens.TextBody),
                        cursorBrush = SolidColor(p.accent),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { controller.dataRepo.recordSearchQuery(q) }),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                SearchCloseIcon(
                    isCloseMode = ui.searchQuery.isNotEmpty(),
                    tint = p.textSecondary,
                    onClick = {
                        if (ui.searchQuery.isNotEmpty()) controller.setSearchQuery("")
                        else controller.openSubScreen(SubScreen.NONE)
                    }
                )
            }
        }

        item("search_tabs") {
            com.yplay.player.ui.components.YSegmentedTabs(
                options = listOf(
                    "Videos (${matchingVideos.size})",
                    "Streams (${matchingStreams.size})",
                    "Playlists (${matchingPlaylists.size})"
                ),
                selectedIndex = when (ui.searchTab) {
                    SearchFilterTab.VIDEOS -> 0
                    SearchFilterTab.STREAMS -> 1
                    SearchFilterTab.PLAYLISTS -> 2
                },
                onSelect = { idx ->
                    controller.setSearchTab(
                        when (idx) {
                            1 -> SearchFilterTab.STREAMS
                            2 -> SearchFilterTab.PLAYLISTS
                            else -> SearchFilterTab.VIDEOS
                        }
                    )
                }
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

        when (ui.searchTab) {
            SearchFilterTab.VIDEOS -> {
                items(matchingVideos, key = { "sv_" + it.id }) { vid ->
                    LocalVideoRowCard(video = vid, allVideos = matchingVideos, controller = controller)
                }
            }
            SearchFilterTab.STREAMS -> {
                items(matchingStreams, key = { "ss_" + it.id }) { st ->
                    val sub = buildString {
                        append(st.extractorName.ifBlank { "Stream" })
                        if (st.durationSec > 0L) append(" · ${formatDurationSec(st.durationSec)}")
                    }
                    YFlatListRow(
                        title = st.title,
                        subtitle = sub,
                        leading = {
                            YProgressThumbnail(
                                sourceUrl = st.sourceUrl,
                                thumbUrl = st.thumbUrl,
                                isLive = st.isLive,
                                cornerRadius = YTokens.RadiusChip,
                                modifier = Modifier.width(100.dp)
                            )
                        },
                        onClick = {
                            controller.dataRepo.recordSearchQuery(q)
                            controller.playStreamUrl(st.sourceUrl, st.title)
                        }
                    )
                }
            }
            SearchFilterTab.PLAYLISTS -> {
                items(matchingPlaylists, key = { "sp_" + it.id }) { pl ->
                    YFlatListRow(
                        title = pl.name,
                        subtitle = "${pl.itemCount} items",
                        trailing = { ChevronIcon(tint = p.textMuted) },
                        onClick = { controller.openSubScreen(SubScreen.PLAYLIST_DETAIL, playlistId = pl.id) }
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
