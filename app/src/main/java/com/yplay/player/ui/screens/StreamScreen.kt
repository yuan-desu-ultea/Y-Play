package com.yplay.player.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yplay.player.data.DownloadJobState
import com.yplay.player.data.ExtensionRepoRecord
import com.yplay.player.data.RecentStreamRecord
import com.yplay.player.data.YPlaySettings
import com.yplay.player.ui.components.YAccentButton
import com.yplay.player.ui.components.YDivider
import com.yplay.player.ui.components.YHeroCard
import com.yplay.player.ui.components.YMatteCard
import com.yplay.player.ui.components.YMediaThumbBadge
import com.yplay.player.ui.components.YSecondaryPill
import com.yplay.player.ui.components.YSectionLabel
import com.yplay.player.ui.components.formatDurationSec
import com.yplay.player.ui.icons.ChevronIcon
import com.yplay.player.ui.icons.DownloadIcon
import com.yplay.player.ui.icons.DownloadMorphPhase
import com.yplay.player.ui.icons.LinkStatusIcon
import com.yplay.player.ui.icons.LinkStatusPhase
import com.yplay.player.ui.icons.PlayTriangleIcon
import com.yplay.player.ui.state.NativeUiState
import com.yplay.player.ui.state.PlayerQueueItem
import com.yplay.player.ui.state.SettingsSubPage
import com.yplay.player.ui.state.SubScreen
import com.yplay.player.ui.state.YPlayController
import com.yplay.player.ui.theme.LocalYPlayPalette
import org.json.JSONArray

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StreamScreen(
    ui: NativeUiState,
    settings: YPlaySettings,
    recentStreams: List<RecentStreamRecord>,
    repos: List<ExtensionRepoRecord>,
    downloadJobs: List<DownloadJobState>,
    controller: YPlayController,
    bottomPadding: PaddingValues,
    modifier: Modifier = Modifier
) {
    val p = LocalYPlayPalette.current
    @Suppress("DEPRECATION")
    val clipboard = LocalClipboardManager.current

    var showPlaylistImportDialog by remember { mutableStateOf(false) }
    var showAddRepoDialog by remember { mutableStateOf(false) }
    var showAllRecents by remember { mutableStateOf(false) }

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
        item("quick_stream_hero") {
            YHeroCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "QUICK STREAM",
                        color = p.accentText,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.sp
                    )
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(p.surfaceSolid.copy(alpha = 0.88f))
                            .border(1.dp, p.accent.copy(alpha = 0.45f), CircleShape)
                            .clickable { controller.setShowServerPickerSheet(true) }
                            .padding(horizontal = 10.dp, vertical = 3.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = serverBadgeLabel(settings.serverMode),
                                color = p.accentText,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            ChevronIcon(down = true, size = 12.dp, tint = p.accentText)
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
                Text(
                    text = "What do you want to play?",
                    color = p.textPrimary,
                    style = MaterialTheme.typography.displaySmall,
                    fontSize = 26.sp,
                    lineHeight = 30.sp
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "Paste YouTube, playlists, X, TikTok, Pinterest, Reddit, Instagram, or HLS links.",
                    color = p.textSecondary,
                    style = MaterialTheme.typography.bodyMedium
                )
                Spacer(Modifier.height(16.dp))

                // Link pill + Paste + Play button
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 48.dp)
                            .clip(CircleShape)
                            .background(p.input)
                            .border(
                                width = 1.dp,
                                color = if (ui.linkPhase == LinkStatusPhase.FAILED) p.destructiveText.copy(alpha = 0.7f) else p.border,
                                shape = CircleShape
                            )
                            .padding(start = 16.dp, end = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(modifier = Modifier.weight(1f)) {
                            if (ui.linkInput.isEmpty()) {
                                Text(
                                    text = "Paste video or playlist URL",
                                    color = p.textMuted,
                                    style = MaterialTheme.typography.bodyMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            BasicTextField(
                                value = ui.linkInput,
                                onValueChange = { controller.onLinkTextEdited(it) },
                                singleLine = true,
                                textStyle = MaterialTheme.typography.bodyMedium.copy(color = p.textPrimary),
                                cursorBrush = SolidColor(p.accent),
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                                keyboardActions = KeyboardActions(onGo = { controller.analyzeAndOptionallyPlay(autoPlay = true) }),
                                modifier = Modifier.fillMaxWidth().testTag("streamLinkInput")
                            )
                        }
                        Box(
                            modifier = Modifier
                                .defaultMinSize(minHeight = 36.dp)
                                .clip(CircleShape)
                                .background(p.pill)
                                .clickable {
                                    val txt = clipboard.getText()?.text?.trim().orEmpty()
                                    if (txt.isNotEmpty()) {
                                        controller.onLinkTextEdited(txt)
                                        controller.analyzeAndOptionallyPlay(autoPlay = false)
                                    } else {
                                        controller.showToast("Clipboard is empty")
                                    }
                                }
                                .padding(horizontal = 12.dp, vertical = 7.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("Paste", color = p.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }

                    YAccentButton(
                        text = if (ui.linkPhase == LinkStatusPhase.ANALYZING) "..." else "Play",
                        enabled = ui.linkPhase != LinkStatusPhase.ANALYZING,
                        onClick = { controller.analyzeAndOptionallyPlay(autoPlay = true) }
                    )
                }

                Spacer(Modifier.height(12.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    YSecondaryPill(text = "Playlist Import", onClick = { showPlaylistImportDialog = true })
                    YSecondaryPill(
                        text = "Server: ${serverBadgeLabel(settings.serverMode)}",
                        onClick = { controller.setShowServerPickerSheet(true) }
                    )
                    YSecondaryPill(text = "Downloads", onClick = { controller.openSubScreen(SubScreen.DOWNLOADS) })
                    YSecondaryPill(text = "Local Files", onClick = { controller.openSubScreen(SubScreen.LIBRARY) })
                }

                // Live LinkStatus state card matching LinkStates.dc.html
                AnimatedVisibility(visible = ui.linkPhase != LinkStatusPhase.IDLE || ui.linkInput.isNotBlank()) {
                    Column(modifier = Modifier.padding(top = 12.dp)) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(18.dp))
                                .background(p.pill.copy(alpha = if (p.isDark) 0.9f else 0.95f))
                                .border(1.dp, p.border, RoundedCornerShape(18.dp))
                                .padding(12.dp)
                        ) {
                            when (ui.linkPhase) {
                                LinkStatusPhase.IDLE -> {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        LinkStatusIcon(phase = LinkStatusPhase.IDLE, tint = p.textSecondary)
                                        Spacer(Modifier.width(8.dp))
                                        Text(
                                            text = "Tap Play to open directly or Analyze link first",
                                            color = p.textSecondary,
                                            style = MaterialTheme.typography.bodyMedium,
                                            modifier = Modifier.weight(1f)
                                        )
                                        YSecondaryPill(
                                            text = "Analyze",
                                            onClick = { controller.analyzeAndOptionallyPlay(autoPlay = false) }
                                        )
                                    }
                                }
                                LinkStatusPhase.ANALYZING -> {
                                    Column {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            LinkStatusIcon(phase = LinkStatusPhase.ANALYZING, tint = p.accentText)
                                            Spacer(Modifier.width(8.dp))
                                            Text(
                                                text = ui.linkStageLabel.ifBlank { "Analyzing stream link..." },
                                                color = p.textPrimary,
                                                style = MaterialTheme.typography.titleMedium
                                            )
                                        }
                                        Spacer(Modifier.height(8.dp))
                                        // Skeleton bar matching Cold Resolve spec (no spinner blocking screen)
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(10.dp)
                                                .clip(CircleShape)
                                                .background(p.accentSoft)
                                        )
                                    }
                                }
                                LinkStatusPhase.FOUND -> {
                                    val found = ui.linkPayload
                                    if (found != null) {
                                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                LinkStatusIcon(phase = LinkStatusPhase.FOUND, tint = p.success)
                                                Spacer(Modifier.width(8.dp))
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(
                                                        text = found.title,
                                                        color = p.textPrimary,
                                                        style = MaterialTheme.typography.titleMedium,
                                                        maxLines = 2,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                    val meta = buildString {
                                                        append(found.extractor)
                                                        if (found.isLive) append(" • LIVE")
                                                        else if (found.duration > 0L) append(" • ${formatDurationSec(found.duration)}")
                                                        if (found.qualities.isNotEmpty()) append(" • ${found.qualities.first().label}")
                                                    }
                                                    Text(text = meta, color = p.success, style = MaterialTheme.typography.bodyMedium)
                                                }
                                            }
                                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                YAccentButton(
                                                    text = "Play Now",
                                                    onClick = { controller.playStreamPayload(found) },
                                                    modifier = Modifier.weight(1f)
                                                )
                                                YSecondaryPill(text = "Save", onClick = { controller.saveFoundLinkToLibrary() })
                                                val dlId = "st_" + found.sourceUrl.hashCode().toString(16)
                                                val job = downloadJobs.firstOrNull { it.id == dlId }
                                                DownloadIcon(
                                                    phase = job?.phase ?: DownloadMorphPhase.READY,
                                                    progress = job?.morphFraction ?: 0f,
                                                    tint = p.textPrimary,
                                                    onClick = {
                                                        controller.openDownloadSheet(
                                                            PlayerQueueItem(
                                                                id = dlId,
                                                                title = found.title,
                                                                subtitle = found.extractor,
                                                                sourceUrl = found.sourceUrl,
                                                                thumbUrl = found.thumbnail,
                                                                durationSec = found.duration,
                                                                resolvedPayload = found
                                                            )
                                                        )
                                                    }
                                                )
                                            }
                                        }
                                    }
                                }
                                LinkStatusPhase.FAILED -> {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        LinkStatusIcon(
                                            phase = LinkStatusPhase.FAILED,
                                            reasonText = ui.linkErrorReason,
                                            tint = p.destructiveText
                                        )
                                        Spacer(Modifier.width(8.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text("Couldn't find video", color = p.destructiveText, fontWeight = FontWeight.Bold)
                                            Text(ui.linkErrorReason, color = p.textSecondary, style = MaterialTheme.typography.bodyMedium)
                                        }
                                        YSecondaryPill(
                                            text = "Retry",
                                            onClick = { controller.analyzeAndOptionallyPlay(autoPlay = false) }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Active Downloads indicator card if any downloads queued/active
        if (downloadJobs.isNotEmpty()) {
            item("downloads_status") {
                YMatteCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        YSectionLabel("Downloads (${downloadJobs.size})")
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            YSecondaryPill(text = "Manage", onClick = { controller.openSubScreen(SubScreen.DOWNLOADS) })
                            YSecondaryPill(text = "Clear done", onClick = { controller.downloadRepo.clearCompleted() })
                        }
                    }
                    downloadJobs.take(4).forEachIndexed { idx, job ->
                        if (idx > 0) YDivider()
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            DownloadIcon(phase = job.phase, progress = job.morphFraction, tint = p.textPrimary)
                            Spacer(Modifier.width(8.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(job.title, color = p.textPrimary, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(job.errorText.ifBlank { job.statusText }, color = if (job.errorText.isNotBlank()) p.destructiveText else p.textSecondary, style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }
                }
            }
        }

        // Extension Repos Card
        item("extension_repos") {
            YMatteCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        YSectionLabel("Extension Repos")
                        Text(
                            text = if (repos.isEmpty()) "Add GitHub stream lists or M3U links" else "${repos.size} connected",
                            color = p.textSecondary,
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                    YSecondaryPill(text = "+ Add Repo", onClick = { showAddRepoDialog = true })
                }
                if (repos.isNotEmpty()) {
                    Spacer(Modifier.height(10.dp))
                    repos.forEachIndexed { rIdx, repo ->
                        if (rIdx > 0) YDivider()
                        RepoSummaryBlock(repo = repo, controller = controller)
                    }
                }
            }
        }

        // Recently Played Streams Card
        item("recent_streams_header") {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                YSectionLabel("Recently Played")
                if (recentStreams.size > 4) {
                    YSecondaryPill(
                        text = if (showAllRecents) "Show Less" else "See All (${recentStreams.size})",
                        onClick = { showAllRecents = !showAllRecents }
                    )
                }
            }
        }

        if (recentStreams.isEmpty()) {
            item("no_recent_streams") {
                YMatteCard {
                    Text(
                        text = "No recent streams yet.",
                        color = p.textPrimary,
                        style = MaterialTheme.typography.titleMedium
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "Paste a YouTube, X, TikTok, Pinterest, Reddit, Instagram, or direct link above to watch it inside Y Play.",
                        color = p.textSecondary,
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }
        } else {
            val visibleRecents = if (showAllRecents) recentStreams else recentStreams.take(5)
            items(visibleRecents, key = { it.id }) { item ->
                val queueItem = PlayerQueueItem(
                    id = item.id,
                    title = item.title,
                    subtitle = item.extractorName,
                    sourceUrl = item.sourceUrl,
                    thumbUrl = item.thumbUrl,
                    durationSec = item.durationSec,
                    isLocal = false,
                    isLive = item.isLive
                )
                YMatteCard(
                    contentPadding = PaddingValues(12.dp),
                    onClick = { controller.playStreamUrl(item.sourceUrl, item.title) }
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        YMediaThumbBadge(
                            durationSec = item.durationSec,
                            isLive = item.isLive,
                            progress = 0f,
                            badgeText = item.extractorName.take(12),
                            sourceUrl = item.sourceUrl,
                            thumbUrl = item.thumbUrl,
                            isLocal = false
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = item.title,
                                color = p.textPrimary,
                                style = MaterialTheme.typography.titleMedium,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = item.extractorName.ifBlank { "Stream" },
                                color = p.textSecondary,
                                style = MaterialTheme.typography.bodyMedium,
                                maxLines = 1
                            )
                        }
                        YSecondaryPill(
                            text = "+ List",
                            onClick = { controller.setPlaylistPickerFor(queueItem) }
                        )
                    }
                }
            }
        }
    }

    if (showPlaylistImportDialog) {
        var plUrl by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showPlaylistImportDialog = false },
            title = { Text("Import YouTube Playlist") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Items load page by page and resolve only when played or queued next.")
                    OutlinedTextField(
                        value = plUrl,
                        onValueChange = { plUrl = it },
                        singleLine = true,
                        label = { Text("Playlist URL") }
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        controller.importYouTubePlaylist(plUrl)
                        showPlaylistImportDialog = false
                    }
                ) { Text("Import") }
            },
            dismissButton = {
                TextButton(onClick = { showPlaylistImportDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showAddRepoDialog) {
        var repoUrl by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAddRepoDialog = false },
            title = { Text("Add Stream Repo") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Paste a JSON repo URL or M3U playlist URL.")
                    OutlinedTextField(
                        value = repoUrl,
                        onValueChange = { repoUrl = it },
                        singleLine = true,
                        label = { Text("https://...json or .m3u8") }
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        controller.syncExtensionRepo(repoUrl)
                        showAddRepoDialog = false
                    }
                ) { Text("Sync") }
            },
            dismissButton = {
                TextButton(onClick = { showAddRepoDialog = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun RepoSummaryBlock(
    repo: ExtensionRepoRecord,
    controller: YPlayController
) {
    val p = LocalYPlayPalette.current
    val items = remember(repo.itemsJson) {
        val arr = runCatching { JSONArray(repo.itemsJson) }.getOrNull() ?: JSONArray()
        List(minOf(6, arr.length())) { idx ->
            val o = arr.optJSONObject(idx)
            (o?.optString("title", "Stream") ?: "Stream") to (o?.optString("url", "") ?: "")
        }.filter { it.second.isNotBlank() }
    }
    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(repo.name, color = p.textPrimary, style = MaterialTheme.typography.titleMedium)
                Text("${repo.itemCount()} items", color = p.textSecondary, style = MaterialTheme.typography.bodyMedium)
            }
            YSecondaryPill(text = "Sync", onClick = { controller.syncExtensionRepo(repo.url) })
            Spacer(Modifier.width(6.dp))
            YSecondaryPill(text = "Remove", destructive = true, onClick = { controller.dataRepo.deleteRepo(repo.url) })
        }
        items.forEach { (title, url) ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { controller.playStreamUrl(url, title) }
                    .padding(vertical = 6.dp, horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                PlayTriangleIcon(size = 14.dp, tint = p.accentText, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(title, color = p.textPrimary, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

private fun serverBadgeLabel(mode: String): String = when (mode.lowercase()) {
    "piped" -> "Piped"
    "invidious" -> "Invidious"
    "cobalt" -> "Cobalt"
    "custom" -> "Custom"
    else -> "Native"
}
