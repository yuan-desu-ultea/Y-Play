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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.yplay.player.data.DownloadJobState
import com.yplay.player.data.MediaItemRecord
import com.yplay.player.data.PlaylistRecord
import com.yplay.player.data.RecentStreamRecord
import com.yplay.player.data.WatchProgressRecord
import com.yplay.player.data.XiTrueEngine
import com.yplay.player.data.XiTrueSummary
import com.yplay.player.data.YPlaySettings
import com.yplay.player.twins.TwinsRoomDialog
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

    LazyColumn(
        modifier = modifier.fillMaxSize().testTag("homeLazyList"),
        contentPadding = PaddingValues(
            top = YTokens.Space4,
            bottom = bottomPadding.calculateBottomPadding() + YTokens.Space16
        ),
        verticalArrangement = Arrangement.spacedBy(YTokens.Space12)
    ) {
        // Dedicated YouTube Discover search bar (YouTube videos only — no history chips or suggestions)
        item("home_discover_search") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = YTokens.Space16),
                verticalArrangement = Arrangement.spacedBy(YTokens.Space8)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    YSectionLabel("Discover")
                    Text(
                        text = "YouTube Feed",
                        color = p.accentText,
                        fontSize = YTokens.TextCaption,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier
                            .clickable { controller.openSubScreen(SubScreen.YT_FEED) }
                            .padding(horizontal = 4.dp, vertical = 2.dp)
                    )
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = YTokens.TouchTargetMin)
                        .clip(RoundedCornerShape(YTokens.RadiusInner))
                        .background(p.input)
                        .border(1.dp, p.border, RoundedCornerShape(YTokens.RadiusInner))
                        .padding(start = YTokens.Space16, end = YTokens.Space4),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(modifier = Modifier.weight(1f)) {
                        if (ui.discoverQuery.isEmpty()) {
                            Text(
                                text = "Search YouTube videos",
                                color = p.textMuted,
                                fontSize = YTokens.TextBody,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        BasicTextField(
                            value = ui.discoverQuery,
                            onValueChange = { controller.updateDiscoverQuery(it, immediate = false) },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodyMedium.copy(
                                color = p.textPrimary,
                                fontSize = YTokens.TextBody
                            ),
                            cursorBrush = SolidColor(p.accent),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            keyboardActions = KeyboardActions(
                                onSearch = { controller.updateDiscoverQuery(ui.discoverQuery, immediate = true) }
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("homeDiscoverInput")
                        )
                    }
                    SearchCloseIcon(
                        isCloseMode = searchingDiscover,
                        tint = p.textSecondary,
                        onClick = {
                            if (searchingDiscover) {
                                controller.clearDiscoverSearch()
                            } else {
                                controller.openSubScreen(SubScreen.YT_FEED)
                            }
                        }
                    )
                }
            }
        }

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
            // 3-card swipe carousel (~83% width with next card peek)
            item("home_carousel") {
                val buckets by controller.xitrueBuckets.collectAsState()
                val carouselHeatmap = remember(buckets) {
                    XiTrueEngine.buildHeatmapGrid(buckets, weeks = 34)
                }
                HomeCarousel(
                    summary = xitrueSummary,
                    settings = settings,
                    deviceVideosCount = videos.size,
                    playlistsCount = playlists.size,
                    isAppForeground = isCarouselActive,
                    heatmapGrid = carouselHeatmap,
                    onOpenFullXiTrue = { controller.setShowXiTrueCard(true) },
                    onShareXiTrue = { controller.shareXiTrueCardHtml(xitrueSummary, XiTrueExpiryMode.HOURS_24) },
                    onOpenStream = { controller.selectMainTab(MainNavTab.STREAM) },
                    onOpenProfile = { controller.openSubScreen(SubScreen.PROFILE) }
                )
            }

            // TWINS — by Y Play entry row directly below Home Carousel
            item("home_twins_entry") {
                val twinsState by controller.twinsEngine.state.collectAsState()
                var showTwinsDialog by remember { mutableStateOf(false) }
                Box(modifier = Modifier.padding(horizontal = YTokens.Space16)) {
                    YFlatListRow(
                        title = if (twinsState.active) "TWINS · ${twinsState.roomCode}" else "TWINS — by Y Play",
                        subtitle = if (twinsState.active) {
                            "${twinsState.peerCount} live · Encrypted"
                        } else {
                            "Private watch room & chat"
                        },
                        trailing = { ChevronIcon(tint = p.textMuted) },
                        onClick = { showTwinsDialog = true }
                    )
                }
                if (showTwinsDialog) {
                    var twinsSessions by remember { mutableStateOf(controller.twinsHistoryStore.loadAll()) }
                    TwinsRoomDialog(
                        roomState = twinsState,
                        defaultDisplayName = settings.xitrueDisplayName.ifBlank { "You" },
                        onHostRoom = { name, pw, cap ->
                            controller.twinsEngine.hostRoom(
                                roomName = name,
                                password = pw,
                                maxPeople = cap,
                                displayName = settings.xitrueDisplayName.ifBlank { "Host" }
                            )
                        },
                        onJoinRoom = { ip, port, salt, code, pw ->
                            controller.twinsEngine.joinRoom(
                                hostAddress = ip,
                                port = port,
                                saltBase64 = salt,
                                password = pw,
                                displayName = settings.xitrueDisplayName.ifBlank { "Guest" },
                                roomCode = code
                            )
                        },
                        onLeaveRoom = { controller.twinsEngine.leave() },
                        onDismiss = { showTwinsDialog = false },
                        sessions = twinsSessions,
                        onDeleteSession = { id ->
                            controller.twinsHistoryStore.deleteById(id)
                            twinsSessions = controller.twinsHistoryStore.loadAll()
                        },
                        onClearSessions = {
                            controller.twinsHistoryStore.clearAll()
                            twinsSessions = emptyList()
                        }
                    )
                }
            }

            // Continue watching row
            if (watchProgress.isNotEmpty()) {
                item("home_continue_header") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = YTokens.Space16),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        YSectionLabel("Continue watching")
                        Text(
                            text = "Clear",
                            color = p.accentText,
                            fontSize = YTokens.TextCaption,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier
                                .defaultMinSize(minHeight = YTokens.TouchTargetMin)
                                .clickable { controller.dataRepo.clearWatchPositionsOnly() }
                                .padding(horizontal = YTokens.Space8, vertical = 14.dp)
                        )
                    }
                }
                item("home_continue_strip") {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(YTokens.Space12),
                        contentPadding = PaddingValues(horizontal = YTokens.Space16)
                    ) {
                        items(watchProgress.take(10), key = { it.mediaId }) { w ->
                            Column(
                                modifier = Modifier
                                    .width(196.dp)
                                    .yPressScaleClickable {
                                        if (w.isLocal) {
                                            val found = videos.firstOrNull { it.id == w.mediaId }
                                            if (found != null) {
                                                controller.playLocalVideo(found)
                                            } else {
                                                controller.startQueuePlayback(
                                                    listOf(
                                                        PlayerQueueItem(
                                                            id = w.mediaId,
                                                            title = w.title,
                                                            subtitle = w.subtitle,
                                                            sourceUrl = w.sourceUrl,
                                                            thumbUrl = w.thumbUrl,
                                                            durationSec = w.durationMs / 1000L,
                                                            isLocal = true,
                                                            localUri = runCatching { Uri.parse(w.sourceUrl) }.getOrNull()
                                                        )
                                                    ),
                                                    0
                                                )
                                            }
                                        } else {
                                            controller.playStreamUrl(w.sourceUrl, w.title)
                                        }
                                    },
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                YProgressThumbnail(
                                    sourceUrl = w.sourceUrl,
                                    thumbUrl = w.thumbUrl,
                                    isLocal = w.isLocal,
                                    progress = w.progressFraction,
                                    isLive = w.isLive,
                                    cornerRadius = YTokens.RadiusInner,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Text(
                                    text = w.title,
                                    color = p.textPrimary,
                                    fontSize = YTokens.TextBody,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                val meta = if (w.isLive) {
                                    "Live · ${if (w.isLocal) "Local" else "Stream"}"
                                } else {
                                    "Resume ${formatDurationMs(w.positionMs)} · ${if (w.isLocal) "Local" else "Stream"}"
                                }
                                Text(
                                    text = meta,
                                    color = p.accentText,
                                    fontSize = YTokens.TextCaption,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }

            // Single-line flat list rows with right counts + chevrons: Library, Playlists, Downloads
            item("home_nav_rows") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = YTokens.Space16)
                ) {
                    YFlatListRow(
                        title = "Library",
                        leading = { LibraryStackIcon(size = YTokens.IconSm, tint = p.accentText) },
                        trailing = {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text("${videos.size}", color = p.textMuted, fontSize = YTokens.TextCaption)
                                ChevronIcon(tint = p.textMuted)
                            }
                        },
                        onClick = { controller.openSubScreen(SubScreen.LIBRARY) }
                    )
                    YFlatListRow(
                        title = "Playlists",
                        leading = { PlaylistQueueIcon(size = YTokens.IconSm, tint = p.accentText) },
                        trailing = {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text("${playlists.size}", color = p.textMuted, fontSize = YTokens.TextCaption)
                                ChevronIcon(tint = p.textMuted)
                            }
                        },
                        onClick = { controller.openSubScreen(SubScreen.PLAYLISTS) }
                    )
                    YFlatListRow(
                        title = "Downloads",
                        leading = { DownloadBadgeIcon(size = YTokens.IconSm, tint = p.accentText) },
                        trailing = {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text("${downloadJobs.size}", color = p.textMuted, fontSize = YTokens.TextCaption)
                                ChevronIcon(tint = p.textMuted)
                            }
                        },
                        showDivider = false,
                        onClick = { controller.openSubScreen(SubScreen.DOWNLOADS) }
                    )
                }
            }

            // Bottom action row above nav: red "+ Add videos" plus a folder icon button
            item("home_action_row") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = YTokens.Space16),
                    horizontalArrangement = Arrangement.spacedBy(YTokens.Space8),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    YAccentButton(
                        text = "+ Add videos",
                        modifier = Modifier.weight(1f),
                        onClick = { controller.launchVideoPicker() }
                    )
                    Box(
                        modifier = Modifier
                            .size(YTokens.TouchTargetMin)
                            .clip(RoundedCornerShape(YTokens.RadiusInner))
                            .background(p.pill)
                            .border(1.dp, p.border, RoundedCornerShape(YTokens.RadiusInner))
                            .yPressScaleClickable { controller.launchFolderPicker() },
                        contentAlignment = Alignment.Center
                    ) {
                        FolderOpenIcon(size = YTokens.IconSm, tint = p.textPrimary, contentDescription = "Pick video folder")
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
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                YSegmentedPills(
                    options = listOf("ALL" to "All", "RECENT" to "Recent", "FOLDERS" to "Folders"),
                    selectedKey = ui.libraryTab.name,
                    onSelect = { controller.setLibraryTab(LibraryFilterTab.valueOf(it)) },
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.width(8.dp))
                YGhostChip(label = "Refresh", onClick = { controller.refreshLocalVideos() })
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
                YHeroCard {
                    Text(activePl?.name ?: "Playlist", color = p.textPrimary, fontSize = YTokens.TextDisplay, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(4.dp))
                    Text("${entries.size} tracks", color = p.textSecondary, fontSize = YTokens.TextBody)
                    Spacer(Modifier.height(YTokens.Space12))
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
            YSegmentedPills(
                options = listOf(
                    "VIDEOS" to "Videos (${matchingVideos.size})",
                    "STREAMS" to "Streams (${matchingStreams.size})",
                    "PLAYLISTS" to "Playlists (${matchingPlaylists.size})"
                ),
                selectedKey = ui.searchTab.name,
                onSelect = { controller.setSearchTab(SearchFilterTab.valueOf(it)) }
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
