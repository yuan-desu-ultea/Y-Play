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
import androidx.compose.foundation.layout.statusBarsPadding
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
            top = 0.dp,
            bottom = bottomPadding.calculateBottomPadding() + 16.dp
        ),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (searchingDiscover) {
            if (ui.discoverLoading) {
                item("discover_loading") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .statusBarsPadding()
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
                            .statusBarsPadding()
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
                        modifier = Modifier.statusBarsPadding().padding(horizontal = YTokens.Space16, vertical = YTokens.Space16)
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
            val topWatch = watchProgress.firstOrNull()
            val isMono = p.accent == Color.White
            val cardSurface = when {
                isMono -> p.surface
                p.isDark -> Color(0x9E22181C)
                else -> p.surface
            }
            val cardBorder = when {
                isMono -> p.border
                p.isDark -> Color.White.copy(alpha = 0.14f)
                else -> p.border
            }

            // 1. Full-bleed Continue Watching Hero (HomeV3.html: 400dp tall, avatar + name, progress + 56dp Play)
            item("home_hero_fullbleed") {
                val playAction = {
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
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(332.dp)
                        .background(
                            if (isMono) Brush.verticalGradient(listOf(Color(0xFF1A1A1D), Color(0xFF000000)))
                            else Brush.verticalGradient(listOf(Color(0xFF28080D), Color(0xFF100407), p.bgHome))
                        )
                        .yPressScaleClickable(onClick = playAction)
                ) {
                    if (topWatch != null && !isMono) {
                        YProgressThumbnail(
                            sourceUrl = topWatch.sourceUrl,
                            thumbUrl = topWatch.thumbUrl,
                            isLocal = topWatch.isLocal,
                            cornerRadius = 0.dp,
                            aspectRatio = 1.0f,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                    // Bottom scrim fading into #000000 (or #F5F5F7 in light mode)
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    0.0f to Color.Black.copy(alpha = 0.42f),
                                    0.45f to Color.Transparent,
                                    1.0f to p.bgHome
                                )
                            )
                    )
                    // Top-left avatar + user name (tap opens Profile)
                    Row(
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .statusBarsPadding()
                            .padding(start = 16.dp, end = 16.dp, top = 12.dp)
                            .clip(CircleShape)
                            .yPressScaleClickable { controller.openSubScreen(SubScreen.PROFILE) },
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .border(2.dp, if (isMono) Color.White else p.accent, CircleShape)
                        ) {
                            YProfileAvatarBadge(
                                displayName = settings.xitrueDisplayName,
                                avatarPath = settings.profileAvatarPath,
                                size = 48.dp
                            )
                        }
                        Text(
                            text = settings.xitrueDisplayName.ifBlank { "AUNIX" },
                            color = Color.White,
                            fontFamily = AunixDisplayFont,
                            fontSize = 32.sp,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    // Bottom Continue watching + progress bar + 56dp Play circle
                    Column(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Continue watching",
                            color = if (p.isDark) Color(0xFFF5F3F5) else Color.White,
                            fontFamily = AunixDisplayFont,
                            fontSize = 24.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                        val subText = if (topWatch != null) {
                            if (topWatch.subtitle.isNotBlank()) "${topWatch.title} · ${topWatch.subtitle}" else topWatch.title
                        } else {
                            "Paste a link or play local media"
                        }
                        Text(
                            text = subText,
                            color = if (p.isDark) Color(0xFFF5F3F5).copy(alpha = 0.88f) else Color.White.copy(alpha = 0.9f),
                            fontSize = 15.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(20.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(4.dp)
                                    .clip(CircleShape)
                                    .background(Color.White.copy(alpha = 0.25f))
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth((topWatch?.progressFraction ?: 0.0f).coerceIn(0f, 1f))
                                        .height(4.dp)
                                        .background(Color.White)
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .size(56.dp)
                                    .clip(CircleShape)
                                    .background(if (isMono) Color.White else p.accent)
                                    .yPressScaleClickable(onClick = playAction),
                                contentAlignment = Alignment.Center
                            ) {
                                androidx.compose.material3.Icon(
                                    painter = androidx.compose.ui.res.painterResource(com.yplay.player.R.drawable.yp_play_filled),
                                    contentDescription = "Resume",
                                    tint = if (isMono) Color.Black else Color.White,
                                    modifier = Modifier.size(28.dp)
                                )
                            }
                        }
                    }
                }
            }

            // 2. XiTrue Card (HomeV3.html: radius 24, shield/trophy + tier + pts + real-at-risk streak banner)
            item("home_xitrue_card") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .clip(RoundedCornerShape(24.dp))
                        .background(cardSurface)
                        .border(1.dp, cardBorder, RoundedCornerShape(24.dp))
                        .yPressScaleClickable { controller.setShowXiTrueCard(true) }
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        com.yplay.player.ui.icons.TrophyRankIcon(size = 28.dp, tint = p.gold)
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = "XiTrue · ${xitrueSummary.rank.displayName}",
                                color = p.textPrimary,
                                fontFamily = AunixDisplayFont,
                                fontSize = 17.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1
                            )
                            Text(
                                text = "Tier ${xitrueSummary.rank.ordinal + 1} badge · ${xitrueSummary.points} pts",
                                color = p.textSecondary,
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        ChevronIcon(tint = p.textSecondary, size = 16.dp)
                    }
                    // Show streak warning ONLY when the streak is really at risk (active streak > 0 and 0s watched today)
                    if (xitrueSummary.streakDays > 0 && xitrueSummary.todayWatchSeconds == 0L) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (isMono) p.pill else Color(0x47C61826))
                                .padding(horizontal = 12.dp, vertical = 10.dp)
                        ) {
                            Text(
                                text = "Your ${xitrueSummary.streakDays}-day streak dies tonight. Watch now.",
                                color = if (isMono) Color.White else if (p.isDark) Color(0xFFFFD3D6) else p.destructiveText,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 2
                            )
                        }
                    }
                }
            }

            // 3. YouTube & TWINS 2-column Bento Row (HomeV3.html: 96dp tall, 24dp radius, 16dp gap)
            item("home_bento_row") {
                val twinsState by controller.twinsController.roomState.collectAsState()
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    val ytBg = if (isMono || !p.isDark) cardSurface else Color(0xFF160E10)
                    val twinsBg = if (isMono || !p.isDark) cardSurface else Color(0xFF0E1510)
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .height(96.dp)
                            .clip(RoundedCornerShape(24.dp))
                            .background(
                                if (isMono || !p.isDark) Brush.linearGradient(listOf(ytBg, ytBg))
                                else Brush.linearGradient(listOf(Color(0x38FF4553), Color(0x08FFFFFF)))
                            )
                            .border(1.dp, cardBorder, RoundedCornerShape(24.dp))
                            .yPressScaleClickable { controller.openSubScreen(SubScreen.YT_FEED) }
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (isMono) p.pill else Color(0x38C61826)),
                            contentAlignment = Alignment.Center
                        ) {
                            androidx.compose.material3.Icon(
                                painter = androidx.compose.ui.res.painterResource(com.yplay.player.R.drawable.yp_play_filled),
                                contentDescription = null,
                                tint = if (isMono) Color.White else Color(0xFFFF4553),
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("YouTube", color = p.textPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                            Text("Feed", color = p.textSecondary, fontSize = 12.sp, maxLines = 1)
                        }
                    }

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .height(96.dp)
                            .clip(RoundedCornerShape(24.dp))
                            .background(
                                if (isMono || !p.isDark) Brush.linearGradient(listOf(twinsBg, twinsBg))
                                else Brush.linearGradient(listOf(Color(0x3322C55E), Color(0x08FFFFFF)))
                            )
                            .border(1.dp, cardBorder, RoundedCornerShape(24.dp))
                            .yPressScaleClickable { controller.openSubScreen(SubScreen.TWINS) }
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(if (isMono) p.pill else Color(0x2E22C55E)),
                                contentAlignment = Alignment.Center
                            ) {
                                androidx.compose.material3.Icon(
                                    painter = androidx.compose.ui.res.painterResource(com.yplay.player.R.drawable.yp_twins),
                                    contentDescription = null,
                                    tint = if (isMono) Color.White else p.success,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                            if (twinsState.active) {
                                YPulseDot(color = p.success, size = 7.dp)
                            }
                        }
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("TWINS", color = p.textPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                            Text(
                                text = if (twinsState.active) "${twinsState.peerCount} live" else "Party",
                                color = p.textSecondary,
                                fontSize = 12.sp,
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            // 4. Library & Downloads Grouped Card (HomeV3.html: no Playlists or Audio rows)
            item("home_nav_group") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .clip(RoundedCornerShape(24.dp))
                        .background(cardSurface)
                        .border(1.dp, cardBorder, RoundedCornerShape(24.dp))
                        .padding(vertical = 4.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 60.dp)
                            .yPressScaleClickable { controller.openSubScreen(SubScreen.LIBRARY) }
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (isMono) p.pill else Color(0x2E3B82F6)),
                            contentAlignment = Alignment.Center
                        ) {
                            androidx.compose.material3.Icon(
                                painter = androidx.compose.ui.res.painterResource(com.yplay.player.R.drawable.yp_library),
                                contentDescription = null,
                                tint = if (isMono) Color.White else Color(0xFF5B9BFF),
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Library", color = p.textPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                            Text("Saved videos", color = p.textSecondary, fontSize = 12.sp)
                        }
                        Text(
                            text = "${videos.size} ›",
                            color = p.textSecondary,
                            fontSize = 12.sp
                        )
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 68.dp)
                            .height(1.dp)
                            .background(p.divider)
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 60.dp)
                            .yPressScaleClickable { controller.openSubScreen(SubScreen.DOWNLOADS) }
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (isMono) p.pill else Color(0x38C61826)),
                            contentAlignment = Alignment.Center
                        ) {
                            androidx.compose.material3.Icon(
                                painter = androidx.compose.ui.res.painterResource(com.yplay.player.R.drawable.yp_download),
                                contentDescription = null,
                                tint = if (isMono) Color.White else Color(0xFFFF4553),
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Downloads", color = p.textPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                            Text("Offline videos", color = p.textSecondary, fontSize = 12.sp)
                        }
                        val dlCountLabel = if (downloadJobs.isNotEmpty()) "${downloadJobs.size} ›" else "›"
                        Text(
                            text = dlCountLabel,
                            color = p.textSecondary,
                            fontSize = 12.sp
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
    modifier: Modifier = Modifier,
    playlistsCount: Int = 0,
    downloadJobs: List<DownloadJobState> = emptyList()
) {
    val p = LocalYPlayPalette.current
    val videos = ui.deviceVideos
    val isMono = p.accent == Color.White

    var inlineQuery by remember { mutableStateOf("") }
    var sortMode by remember { mutableStateOf(0) } // 0 = Recent, 1 = Size, 2 = Name
    // hub | saved | local | folders | songs
    var librarySection by remember { mutableStateOf("hub") }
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
    val songs = remember(downloadJobs) {
        downloadJobs.filter { it.phase == com.yplay.player.ui.icons.DownloadMorphPhase.DONE && it.mode == "audio" }
    }

    val displayedVideos = when {
        librarySection == "folders" && ui.selectedFolder != null ->
            folders.firstOrNull { it.first == ui.selectedFolder }?.second.orEmpty()
        else -> baseVideos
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
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (librarySection == "hub") {
                // Library.png 5-row overview card with real counts
                item("lib_hub_card") {
                    YMenuGroupCard(cornerRadius = 24.dp) {
                        YMenuRow(
                            title = "Saved links",
                            badgeBg = if (isMono) p.pill else Color(0xFF172138),
                            badgeContent = {
                                androidx.compose.material3.Icon(
                                    painter = androidx.compose.ui.res.painterResource(com.yplay.player.R.drawable.yp_link),
                                    contentDescription = null,
                                    tint = if (isMono) Color.White else p.info,
                                    modifier = Modifier.size(20.dp)
                                )
                            },
                            trailing = {
                                Text("${savedStreams.size} ›", color = p.textSecondary, fontSize = 12.sp)
                            },
                            onClick = { librarySection = "saved" }
                        )
                        YMenuRow(
                            title = "Local files",
                            badgeBg = if (isMono) p.pill else Color(0xFF172138),
                            badgeContent = {
                                androidx.compose.material3.Icon(
                                    painter = androidx.compose.ui.res.painterResource(com.yplay.player.R.drawable.yp_library),
                                    contentDescription = null,
                                    tint = if (isMono) Color.White else p.info,
                                    modifier = Modifier.size(20.dp)
                                )
                            },
                            trailing = {
                                Text("${videos.size} ›", color = p.textSecondary, fontSize = 12.sp)
                            },
                            showTopDivider = true,
                            onClick = {
                                controller.setLibraryTab(LibraryFilterTab.ALL)
                                librarySection = "local"
                            }
                        )
                        YMenuRow(
                            title = "Folders",
                            badgeBg = if (isMono) p.pill else Color(0xFF32241B),
                            badgeContent = {
                                androidx.compose.material3.Icon(
                                    painter = androidx.compose.ui.res.painterResource(com.yplay.player.R.drawable.yp_save),
                                    contentDescription = null,
                                    tint = if (isMono) Color.White else p.gold,
                                    modifier = Modifier.size(20.dp)
                                )
                            },
                            trailing = {
                                Text("${folders.size} ›", color = p.textSecondary, fontSize = 12.sp)
                            },
                            showTopDivider = true,
                            onClick = {
                                controller.setLibraryTab(LibraryFilterTab.FOLDERS)
                                controller.setSelectedFolder(null)
                                librarySection = "folders"
                            }
                        )
                        YMenuRow(
                            title = "Playlists",
                            subtitle = "YouTube, Spotify & local",
                            badgeBg = if (isMono) p.pill else Color(0xFF210A0D),
                            badgeContent = {
                                androidx.compose.material3.Icon(
                                    painter = androidx.compose.ui.res.painterResource(com.yplay.player.R.drawable.yp_playlist),
                                    contentDescription = null,
                                    tint = if (isMono) Color.White else p.accent,
                                    modifier = Modifier.size(20.dp)
                                )
                            },
                            trailing = {
                                Text("$playlistsCount ›", color = p.textSecondary, fontSize = 12.sp)
                            },
                            showTopDivider = true,
                            onClick = { controller.openSubScreen(SubScreen.PLAYLISTS) }
                        )
                        YMenuRow(
                            title = "Songs",
                            subtitle = "All local audio",
                            badgeBg = if (isMono) p.pill else Color(0xFF14271B),
                            badgeContent = {
                                androidx.compose.material3.Icon(
                                    painter = androidx.compose.ui.res.painterResource(com.yplay.player.R.drawable.yp_audio),
                                    contentDescription = null,
                                    tint = if (isMono) Color.White else p.success,
                                    modifier = Modifier.size(20.dp)
                                )
                            },
                            trailing = {
                                Text("${songs.size} ›", color = p.textSecondary, fontSize = 12.sp)
                            },
                            showTopDivider = true,
                            onClick = { librarySection = "songs" }
                        )
                    }
                }
            } else {
                // Sub-view header chip to return to Library hub
                item("lib_sub_back") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        YGhostChip(
                            label = "← All Library",
                            selected = true,
                            onClick = {
                                controller.setSelectedFolder(null)
                                librarySection = "hub"
                            }
                        )
                        if (librarySection == "local" || librarySection == "folders") {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                YGhostChip(label = "Refresh", onClick = { controller.refreshLocalVideos() })
                                YAccentButton(text = "+ Add", onClick = { controller.launchVideoPicker() })
                            }
                        }
                    }
                }

                if (librarySection == "local" || librarySection == "folders") {
                    item("lib_search_sort") {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(44.dp)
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
                    }
                }

                when (librarySection) {
                    "saved" -> {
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
                    }
                    "songs" -> {
                        if (songs.isEmpty()) {
                            item("songs_empty") {
                                Text(
                                    text = "No local audio files yet. Download audio in MP3, Opus, or M4A to see your songs here.",
                                    color = p.textSecondary,
                                    fontSize = YTokens.TextBody,
                                    modifier = Modifier.padding(vertical = YTokens.Space16)
                                )
                            }
                        } else {
                            items(songs, key = { "song_" + it.id }) { job ->
                                val audioItem = PlayerQueueItem(
                                    id = job.id,
                                    title = job.outputName.ifBlank { job.title },
                                    subtitle = "${job.format.uppercase()} • ${job.outputFolder}",
                                    sourceUrl = job.savedUri.ifBlank { job.sourceUrl },
                                    thumbUrl = job.thumbUrl,
                                    isLocal = job.savedUri.isNotBlank(),
                                    localUri = job.savedUri.takeIf { it.isNotBlank() }?.let { runCatching { Uri.parse(it) }.getOrNull() }
                                )
                                YFlatListRow(
                                    title = audioItem.title,
                                    subtitle = audioItem.subtitle,
                                    leading = {
                                        YProgressThumbnail(
                                            sourceUrl = audioItem.sourceUrl,
                                            thumbUrl = audioItem.thumbUrl,
                                            cornerRadius = YTokens.RadiusChip,
                                            modifier = Modifier.width(72.dp)
                                        )
                                    },
                                    onClick = {
                                        controller.startQueuePlayback(listOf(audioItem), 0)
                                        if (!ui.audioOnly) controller.toggleAudioOnly()
                                    }
                                )
                            }
                        }
                    }
                    "folders" -> {
                        if (!ui.hasMediaPermission && videos.isEmpty()) {
                            item("lib_perm") { PermissionLibraryCard(controller) }
                        } else if (ui.selectedFolder == null) {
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
                            items(displayedVideos, key = { it.id }) { vid ->
                                LocalVideoRowCard(video = vid, allVideos = displayedVideos, controller = controller)
                            }
                        }
                    }
                    else -> {
                        if (!ui.hasMediaPermission && videos.isEmpty()) {
                            item("lib_perm") { PermissionLibraryCard(controller) }
                        } else if (displayedVideos.isEmpty()) {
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
