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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yplay.player.data.MediaItemRecord
import com.yplay.player.data.PlaylistRecord
import com.yplay.player.data.RecentStreamRecord
import com.yplay.player.data.WatchProgressRecord
import com.yplay.player.media.DeviceVideoEntry
import com.yplay.player.ui.components.YAccentButton
import com.yplay.player.ui.components.YDivider
import com.yplay.player.ui.components.YHeroCard
import com.yplay.player.ui.components.YMatteCard
import com.yplay.player.ui.components.YMediaThumbBadge
import com.yplay.player.ui.components.YSecondaryPill
import com.yplay.player.ui.components.YSectionLabel
import com.yplay.player.ui.components.YSegmentedPills
import com.yplay.player.ui.components.formatDurationMs
import com.yplay.player.ui.components.formatDurationSec
import com.yplay.player.ui.icons.SearchCloseIcon
import com.yplay.player.ui.state.LibraryFilterTab
import com.yplay.player.ui.state.NativeUiState
import com.yplay.player.ui.state.PlayerQueueItem
import com.yplay.player.ui.state.SearchFilterTab
import com.yplay.player.ui.state.SubScreen
import com.yplay.player.ui.state.YPlayController
import com.yplay.player.ui.theme.LocalYPlayPalette

@Composable
fun HomeScreen(
    ui: NativeUiState,
    watchProgress: List<WatchProgressRecord>,
    savedStreams: List<MediaItemRecord>,
    playlists: List<PlaylistRecord>,
    controller: YPlayController,
    bottomPadding: PaddingValues,
    modifier: Modifier = Modifier
) {
    val p = LocalYPlayPalette.current
    val videos = ui.deviceVideos

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = 8.dp,
            bottom = bottomPadding.calculateBottomPadding() + 24.dp
        ),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        item("home_hero") {
            YHeroCard {
                Text(
                    text = "LOCAL LIBRARY",
                    color = p.accentText,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.sp
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    text = "Your videos & folders",
                    color = p.textPrimary,
                    style = MaterialTheme.typography.displaySmall,
                    fontSize = 26.sp,
                    lineHeight = 30.sp
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "Play device files directly in hardware ExoPlayer or organize custom folders and playlists.",
                    color = p.textSecondary,
                    style = MaterialTheme.typography.bodyMedium
                )
                Spacer(Modifier.height(16.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    YAccentButton(
                        text = "+ Add Videos",
                        onClick = { controller.launchVideoPicker() }
                    )
                    YSecondaryPill(
                        text = "Open Folder",
                        onClick = { controller.launchFolderPicker() }
                    )
                }
            }
        }

        // Quick Library & Playlists navigation cards matching design board hierarchy
        item("home_shortcuts") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                YMatteCard(
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(14.dp),
                    onClick = { controller.openSubScreen(SubScreen.LIBRARY) }
                ) {
                    Text("Library", color = p.textPrimary, style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(2.dp))
                    Text("${videos.size} device videos", color = p.textSecondary, style = MaterialTheme.typography.bodyMedium)
                }
                YMatteCard(
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(14.dp),
                    onClick = { controller.openSubScreen(SubScreen.PLAYLISTS) }
                ) {
                    Text("Playlists", color = p.textPrimary, style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(2.dp))
                    Text("${playlists.size} lists", color = p.textSecondary, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }

        // Continue Watching (shows both local videos and YT/social streams!)
        if (watchProgress.isNotEmpty()) {
            item("continue_header") {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    YSectionLabel("Continue Watching")
                    YSecondaryPill(
                        text = "Clear",
                        onClick = { controller.dataRepo.clearWatchPositionsOnly() }
                    )
                }
            }
            item("continue_strip") {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(horizontal = 2.dp)
                ) {
                    items(watchProgress.take(10), key = { it.mediaId }) { w ->
                        YMatteCard(
                            modifier = Modifier.width(230.dp),
                            contentPadding = PaddingValues(12.dp),
                            onClick = {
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
                            }
                        ) {
                            YMediaThumbBadge(
                                durationSec = w.durationMs / 1000L,
                                isLive = w.isLive,
                                progress = w.progressFraction,
                                badgeText = if (w.isLocal) "Local" else "Stream",
                                modifier = Modifier.fillMaxWidth().height(92.dp)
                            )
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = w.title,
                                color = p.textPrimary,
                                style = MaterialTheme.typography.titleMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = if (w.isLive) "LIVE" else "Resume at ${formatDurationMs(w.positionMs)}",
                                color = p.accentText,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }

        // Saved Streams Preview
        if (savedStreams.isNotEmpty()) {
            item("saved_header") { YSectionLabel("Saved Streams") }
            items(savedStreams.take(4), key = { "saved_" + it.id }) { m ->
                YMatteCard(
                    contentPadding = PaddingValues(12.dp),
                    onClick = { controller.playStreamUrl(m.sourceUrl, m.title) }
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        YMediaThumbBadge(
                            durationSec = m.durationSec,
                            isLive = false,
                            progress = 0f,
                            badgeText = "Saved"
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(m.title, color = p.textPrimary, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(m.subtitle.ifBlank { m.sourceUrl }, color = p.textSecondary, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }

        // Device Videos Preview
        item("videos_preview_header") {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                YSectionLabel("Your Videos (${videos.size})")
                YSecondaryPill(
                    text = "See All",
                    onClick = { controller.openSubScreen(SubScreen.LIBRARY) }
                )
            }
        }

        if (!ui.hasMediaPermission && videos.isEmpty()) {
            item("perm_prompt") {
                PermissionLibraryCard(controller = controller)
            }
        } else if (videos.isEmpty()) {
            item("empty_local") {
                YMatteCard {
                    Text("No device videos found yet", color = p.textPrimary, style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(4.dp))
                    Text("Tap Add Videos or Open Folder above to pick files cleanly via Android storage.", color = p.textSecondary, style = MaterialTheme.typography.bodyMedium)
                }
            }
        } else {
            items(videos.take(8), key = { "hv_" + it.id }) { vid ->
                LocalVideoRowCard(video = vid, allVideos = videos, controller = controller)
            }
        }
    }
}

@Composable
fun LibraryScreen(
    ui: NativeUiState,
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

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = 8.dp,
            bottom = bottomPadding.calculateBottomPadding() + 24.dp
        ),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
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
                YSecondaryPill(
                    text = "Refresh",
                    onClick = { controller.refreshLocalVideos() }
                )
            }
        }

        if (!ui.hasMediaPermission && videos.isEmpty()) {
            item("lib_perm") { PermissionLibraryCard(controller = controller) }
        }

        if (ui.libraryTab == LibraryFilterTab.FOLDERS && ui.selectedFolder == null) {
            items(folders, key = { "fld_" + it.first }) { (name, itemsInFolder) ->
                YMatteCard(
                    contentPadding = PaddingValues(14.dp),
                    onClick = { controller.setSelectedFolder(name) }
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(name, color = p.textPrimary, style = MaterialTheme.typography.titleMedium)
                            Text("${itemsInFolder.size} videos", color = p.textSecondary, style = MaterialTheme.typography.bodyMedium)
                        }
                        Text("›", color = p.textMuted, fontSize = 20.sp)
                    }
                }
            }
        } else {
            if (ui.libraryTab == LibraryFilterTab.FOLDERS && ui.selectedFolder != null) {
                item("fld_back") {
                    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        YSecondaryPill(text = "‹ All Folders", onClick = { controller.setSelectedFolder(null) })
                        Spacer(Modifier.width(10.dp))
                        Text(ui.selectedFolder, color = p.textPrimary, style = MaterialTheme.typography.titleMedium)
                    }
                }
            }
            items(displayedVideos, key = { "lv_" + it.id }) { vid ->
                LocalVideoRowCard(video = vid, allVideos = displayedVideos, controller = controller)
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
                start = 16.dp,
                end = 16.dp,
                top = 8.dp,
                bottom = bottomPadding.calculateBottomPadding() + 24.dp
            ),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            item("pl_head") {
                YHeroCard {
                    Text(activePl?.name ?: "Playlist", color = p.textPrimary, style = MaterialTheme.typography.headlineSmall)
                    Spacer(Modifier.height(4.dp))
                    Text("${entries.size} tracks", color = p.textSecondary, style = MaterialTheme.typography.bodyMedium)
                    Spacer(Modifier.height(14.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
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
                        YSecondaryPill(text = "Rename", onClick = { showRename = true })
                        if (activePl != null) {
                            YSecondaryPill(
                                text = "Delete",
                                destructive = true,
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
                    YMatteCard {
                        Text("Empty playlist", color = p.textPrimary, style = MaterialTheme.typography.titleMedium)
                        Text("Tap + List on any stream or local video to add items here.", color = p.textSecondary, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            } else {
                items(entries, key = { "${it.playlistId}_${it.position}" }) { entry ->
                    YMatteCard(
                        contentPadding = PaddingValues(12.dp),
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
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            YMediaThumbBadge(
                                durationSec = entry.durationSec,
                                isLive = false,
                                progress = 0f,
                                badgeText = if (entry.isLocal) "Local" else "Stream"
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(entry.title, color = p.textPrimary, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(entry.subtitle.ifBlank { entry.sourceUrl }, color = p.textSecondary, style = MaterialTheme.typography.bodyMedium, maxLines = 1)
                            }
                            YSecondaryPill(
                                text = "Remove",
                                destructive = true,
                                onClick = {
                                    if (activePl != null) {
                                        val next = entries.filterNot { it.position == entry.position }
                                        controller.dataRepo.replacePlaylistEntries(activePl.id, next)
                                    }
                                }
                            )
                        }
                    }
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
            start = 16.dp,
            end = 16.dp,
            top = 8.dp,
            bottom = bottomPadding.calculateBottomPadding() + 24.dp
        ),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        item("pls_header") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                YSectionLabel("My Playlists (${playlists.size})")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    YSecondaryPill(text = "+ Import YT", onClick = { showImportYt = true })
                    YAccentButton(text = "+ New", onClick = { showCreate = true })
                }
            }
        }

        items(playlists, key = { it.id }) { pl ->
            YMatteCard(
                contentPadding = PaddingValues(14.dp),
                onClick = { controller.openSubScreen(SubScreen.PLAYLIST_DETAIL, playlistId = pl.id) }
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(pl.name, color = p.textPrimary, style = MaterialTheme.typography.titleMedium)
                        Text("${pl.itemCount} videos", color = p.textSecondary, style = MaterialTheme.typography.bodyMedium)
                    }
                    Text("›", color = p.textMuted, fontSize = 20.sp)
                }
            }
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
            title = { Text("Import YouTube Playlist") },
            text = { OutlinedTextField(value = url, onValueChange = { url = it }, singleLine = true, label = { Text("Playlist URL") }) },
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
            start = 16.dp,
            end = 16.dp,
            top = 8.dp,
            bottom = bottomPadding.calculateBottomPadding() + 24.dp
        ),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        item("search_bar") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 48.dp)
                    .clip(CircleShape)
                    .background(p.input)
                    .border(1.dp, p.border, CircleShape)
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(modifier = Modifier.weight(1f)) {
                    if (ui.searchQuery.isEmpty()) {
                        Text("Search videos, streams, playlists", color = p.textMuted, style = MaterialTheme.typography.bodyMedium)
                    }
                    BasicTextField(
                        value = ui.searchQuery,
                        onValueChange = { controller.setSearchQuery(it) },
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodyMedium.copy(color = p.textPrimary),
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
                YMatteCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        YSectionLabel("Recent searches")
                        YSecondaryPill(text = "Clear", onClick = { controller.dataRepo.clearSearchHistory() })
                    }
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(searchHistory) { term ->
                            YSecondaryPill(text = term, onClick = { controller.setSearchQuery(term) })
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
                    YMatteCard(
                        contentPadding = PaddingValues(12.dp),
                        onClick = {
                            controller.dataRepo.recordSearchQuery(q)
                            controller.playStreamUrl(st.sourceUrl, st.title)
                        }
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            YMediaThumbBadge(st.durationSec, st.isLive, 0f, badgeText = st.extractorName.take(10))
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(st.title, color = p.textPrimary, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(st.extractorName.ifBlank { "Stream" }, color = p.textSecondary, style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }
                }
            }
            SearchFilterTab.PLAYLISTS -> {
                items(matchingPlaylists, key = { "sp_" + it.id }) { pl ->
                    YMatteCard(
                        contentPadding = PaddingValues(14.dp),
                        onClick = { controller.openSubScreen(SubScreen.PLAYLIST_DETAIL, playlistId = pl.id) }
                    ) {
                        Text(pl.name, color = p.textPrimary, style = MaterialTheme.typography.titleMedium)
                        Text("${pl.itemCount} items", color = p.textSecondary, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }
    }
}

@Composable
private fun PermissionLibraryCard(controller: YPlayController) {
    val p = LocalYPlayPalette.current
    YMatteCard {
        Text("Video access", color = p.textPrimary, style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(4.dp))
        Text(
            text = "Allow media permission to scan local folders automatically, or pick individual files with Android Storage.",
            color = p.textSecondary,
            style = MaterialTheme.typography.bodyMedium
        )
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            YAccentButton(text = "Allow Access", onClick = { controller.requestMediaPermission() })
            YSecondaryPill(text = "Pick Files", onClick = { controller.launchVideoPicker() })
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
    YMatteCard(
        contentPadding = PaddingValues(12.dp),
        onClick = { controller.playLocalVideo(video, allVideos) }
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            YMediaThumbBadge(
                durationSec = video.durationSec,
                isLive = false,
                progress = 0f,
                badgeText = if (video.height >= 2160) "4K" else if (video.height >= 1080) "1080p" else null
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = video.title,
                    color = p.textPrimary,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${video.channel} • ${video.dateLabel}",
                    color = p.textSecondary,
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            YSecondaryPill(
                text = "+ List",
                onClick = { controller.setPlaylistPickerFor(queueItem) }
            )
        }
    }
}
