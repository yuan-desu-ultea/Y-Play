package com.yplay.player.ui.screens

import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yplay.player.data.DownloadJobState
import com.yplay.player.data.RecentStreamRecord
import com.yplay.player.data.WatchProgressRecord
import com.yplay.player.data.YPlaySettings
import com.yplay.player.ui.components.YAccentButton
import com.yplay.player.ui.components.YDivider
import com.yplay.player.ui.components.YFlatListRow
import com.yplay.player.ui.components.YGhostChip
import com.yplay.player.ui.components.YProgressThumbnail
import com.yplay.player.ui.components.YSectionLabel
import com.yplay.player.ui.components.formatDurationMs
import com.yplay.player.ui.components.formatDurationSec
import com.yplay.player.ui.components.yPressScaleClickable
import com.yplay.player.ui.icons.ChevronIcon
import com.yplay.player.ui.icons.CloseIcon
import com.yplay.player.ui.icons.DownloadIcon
import com.yplay.player.ui.icons.DownloadMorphPhase
import com.yplay.player.ui.icons.LinkStatusIcon
import com.yplay.player.ui.icons.LinkStatusPhase
import com.yplay.player.ui.icons.PlaylistQueueIcon
import com.yplay.player.ui.state.NativeUiState
import com.yplay.player.ui.state.PlayerQueueItem
import com.yplay.player.ui.state.SubScreen
import com.yplay.player.ui.state.YPlayController
import com.yplay.player.ui.theme.LocalYPlayPalette
import com.yplay.player.ui.theme.YTokens

@Composable
fun StreamScreen(
    ui: NativeUiState,
    settings: YPlaySettings,
    watchProgress: List<WatchProgressRecord>,
    recentStreams: List<RecentStreamRecord>,
    downloadJobs: List<DownloadJobState>,
    controller: YPlayController,
    bottomPadding: PaddingValues,
    modifier: Modifier = Modifier
) {
    val p = LocalYPlayPalette.current
    @Suppress("DEPRECATION")
    val clipboard = LocalClipboardManager.current

    var showPlaylistImportDialog by remember { mutableStateOf(false) }
    var showServerMenu by remember { mutableStateOf(false) }
    var selectHistoryMode by remember { mutableStateOf(false) }
    var selectedHistoryIds by remember { mutableStateOf(setOf<String>()) }
    val dedupedRecents = remember(recentStreams) { recentStreams.distinctBy { it.sourceUrl } }
    var showAllRecents by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = YTokens.Space16,
            end = YTokens.Space16,
            top = YTokens.Space8,
            bottom = bottomPadding.calculateBottomPadding() + YTokens.Space16
        ),
        verticalArrangement = Arrangement.spacedBy(YTokens.Space12)
    ) {
        // Clipboard detection banner ("Play copied link?")
        val clipUrl = ui.detectedClipboardUrl
        if (!clipUrl.isNullOrBlank()) {
            item("clipboard_banner") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(YTokens.RadiusInner))
                        .background(p.accentSoft)
                        .border(1.dp, p.accent.copy(alpha = 0.32f), RoundedCornerShape(YTokens.RadiusInner))
                        .padding(horizontal = YTokens.Space12, vertical = YTokens.Space8),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(YTokens.Space8)
                ) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clickable {
                                controller.dismissClipboardBanner()
                                controller.playStreamUrl(clipUrl)
                            }
                    ) {
                        Text(
                            text = "Play copied link?",
                            color = p.accentText,
                            fontSize = YTokens.TextCaption,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = clipUrl,
                            color = p.textPrimary,
                            fontSize = YTokens.TextCaption,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    YGhostChip(
                        label = "Play",
                        selected = true,
                        onClick = {
                            controller.dismissClipboardBanner()
                            controller.playStreamUrl(clipUrl)
                        }
                    )
                    Box(
                        modifier = Modifier
                            .defaultMinSize(minWidth = YTokens.TouchTargetMin, minHeight = YTokens.TouchTargetMin)
                            .yPressScaleClickable { controller.dismissClipboardBanner() },
                        contentAlignment = Alignment.Center
                    ) {
                        CloseIcon(size = 16.dp, tint = p.textSecondary, contentDescription = "Dismiss link banner")
                    }
                }
            }
        }

        // Stream input card (exact mockup: clean blurred card, pill URL + Paste, Native/Web tabs, crimson Play)
        item("stream_input_section") {
            com.yplay.player.ui.components.YSimpleCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Paste a link",
                        color = p.textPrimary,
                        fontSize = 19.sp,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false).padding(end = 8.dp)
                    )
                    Box {
                        YGhostChip(
                            label = serverBadgeLabel(settings.serverMode),
                            leadingIcon = { ChevronIcon(down = true, size = 12.dp, tint = p.textSecondary) },
                            onClick = { showServerMenu = true }
                        )
                        DropdownMenu(
                            expanded = showServerMenu,
                            onDismissRequest = { showServerMenu = false }
                        ) {
                            listOf(
                                "native" to "Native (Fastest)",
                                "piped" to "Piped",
                                "invidious" to "Invidious",
                                "cobalt" to "Cobalt",
                                "custom" to "Custom Server"
                            ).forEach { (key, title) ->
                                DropdownMenuItem(
                                    text = { Text(title) },
                                    onClick = {
                                        showServerMenu = false
                                        if (key == "custom") {
                                            controller.setShowServerPickerSheet(true)
                                        } else {
                                            controller.settingsStore.update { it.copy(serverMode = key) }
                                        }
                                    }
                                )
                            }
                        }
                    }
                }

                // Pill URL input + inline Paste chip
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(44.dp)
                        .clip(androidx.compose.foundation.shape.CircleShape)
                        .background(p.input)
                        .border(
                            width = 1.dp,
                            color = if (ui.linkPhase == LinkStatusPhase.FAILED) p.destructiveText.copy(alpha = 0.7f) else p.border,
                            shape = androidx.compose.foundation.shape.CircleShape
                        )
                        .padding(start = 14.dp, end = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(modifier = Modifier.weight(1f)) {
                        if (ui.linkInput.isEmpty()) {
                            Text(
                                text = "Paste video or playlist link",
                                color = p.textMuted,
                                fontSize = 13.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        BasicTextField(
                            value = ui.linkInput,
                            onValueChange = { controller.onLinkTextEdited(it) },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodyMedium.copy(color = p.textPrimary, fontSize = 13.sp),
                            cursorBrush = SolidColor(p.accent),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                            keyboardActions = KeyboardActions(onGo = { controller.analyzeAndOptionallyPlay(autoPlay = true) }),
                            modifier = Modifier.fillMaxWidth().testTag("streamLinkInput")
                        )
                    }
                    Box(
                        modifier = Modifier
                            .clip(androidx.compose.foundation.shape.CircleShape)
                            .background(p.accentSoft)
                            .yPressScaleClickable {
                                val txt = clipboard.getText()?.text?.trim().orEmpty()
                                if (txt.isNotEmpty()) {
                                    controller.onLinkTextEdited(txt)
                                    controller.analyzeAndOptionallyPlay(autoPlay = false)
                                } else {
                                    controller.showToast("Clipboard is empty")
                                }
                            }
                            .padding(horizontal = 11.dp, vertical = 6.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("Paste", color = p.accentText, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold)
                    }
                }

                // Segmented Native / Web quick switch
                com.yplay.player.ui.components.YSegmentedTabs(
                    options = listOf("Native", "Web"),
                    selectedIndex = if (settings.serverMode == "custom") 1 else 0,
                    onSelect = { idx ->
                        if (idx == 0) controller.settingsStore.update { it.copy(serverMode = "native") }
                        else controller.setShowServerPickerSheet(true)
                    }
                )

                YAccentButton(
                    text = if (ui.linkPhase == LinkStatusPhase.ANALYZING) "Analyzing..." else "Play Stream",
                    enabled = ui.linkPhase != LinkStatusPhase.ANALYZING,
                    modifier = Modifier.fillMaxWidth(),
                    onClick = { controller.analyzeAndOptionallyPlay(autoPlay = true) }
                )

                // Flat quick chips (Playlists, Downloads, Local)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(YTokens.Space8)
                ) {
                    YGhostChip(label = "Playlists", onClick = { showPlaylistImportDialog = true })
                    YGhostChip(label = "Downloads", onClick = { controller.openSubScreen(SubScreen.DOWNLOADS) })
                    YGhostChip(label = "Local", onClick = { controller.openSubScreen(SubScreen.LIBRARY) })
                }

                // Inline link analyzer state feedback
                AnimatedVisibility(visible = ui.linkPhase != LinkStatusPhase.IDLE || ui.linkInput.isNotBlank()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(YTokens.RadiusInner))
                            .background(p.surfaceSolid)
                            .border(1.dp, p.border, RoundedCornerShape(YTokens.RadiusInner))
                            .padding(YTokens.Space12)
                    ) {
                        when (ui.linkPhase) {
                            LinkStatusPhase.IDLE -> {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(YTokens.Space8)) {
                                    LinkStatusIcon(phase = LinkStatusPhase.IDLE, tint = p.textSecondary)
                                    Text(
                                        text = "Tap Play to watch directly or inspect first",
                                        color = p.textSecondary,
                                        fontSize = YTokens.TextCaption,
                                        modifier = Modifier.weight(1f)
                                    )
                                    YGhostChip(
                                        label = "Inspect",
                                        onClick = { controller.analyzeAndOptionallyPlay(autoPlay = false) }
                                    )
                                }
                            }
                            LinkStatusPhase.ANALYZING -> {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(YTokens.Space8)) {
                                    LinkStatusIcon(phase = LinkStatusPhase.ANALYZING, tint = p.accentText)
                                    Text(
                                        text = ui.linkStageLabel.ifBlank { "Finding stream..." },
                                        color = p.textPrimary,
                                        fontSize = YTokens.TextBody,
                                        fontWeight = FontWeight.Medium
                                    )
                                }
                            }
                            LinkStatusPhase.FOUND -> {
                                val found = ui.linkPayload
                                if (found != null) {
                                    Column(verticalArrangement = Arrangement.spacedBy(YTokens.Space8)) {
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(YTokens.Space8)) {
                                            LinkStatusIcon(phase = LinkStatusPhase.FOUND, tint = p.success)
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = found.title,
                                                    color = p.textPrimary,
                                                    fontSize = YTokens.TextBody,
                                                    fontWeight = FontWeight.SemiBold,
                                                    maxLines = 2,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                val meta = buildString {
                                                    append(found.extractor)
                                                    if (found.isLive) append(" · LIVE")
                                                    else if (found.duration > 0L) append(" · ${formatDurationSec(found.duration)}")
                                                    if (found.qualities.isNotEmpty()) append(" · ${found.qualities.first().label}")
                                                }
                                                Text(text = meta, color = p.success, fontSize = YTokens.TextCaption)
                                            }
                                        }
                                        Row(horizontalArrangement = Arrangement.spacedBy(YTokens.Space8)) {
                                            YGhostChip(label = "Play", selected = true, onClick = { controller.playStreamPayload(found) })
                                            YGhostChip(label = "Save", onClick = { controller.saveFoundLinkToLibrary() })
                                            val job = downloadJobs.firstOrNull { it.sourceUrl == found.sourceUrl }
                                            DownloadIcon(
                                                phase = job?.phase ?: DownloadMorphPhase.READY,
                                                progress = job?.morphFraction ?: 0f,
                                                tint = p.textPrimary,
                                                onClick = {
                                                    controller.openDownloadSheet(
                                                        PlayerQueueItem(
                                                            id = "st_${found.sourceUrl.hashCode()}",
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
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(YTokens.Space8)) {
                                    LinkStatusIcon(
                                        phase = LinkStatusPhase.FAILED,
                                        reasonText = ui.linkErrorReason,
                                        tint = p.destructiveText
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("Couldn't find video", color = p.destructiveText, fontSize = YTokens.TextBody, fontWeight = FontWeight.SemiBold)
                                        Text(ui.linkErrorReason, color = p.textSecondary, fontSize = YTokens.TextCaption)
                                    }
                                    YGhostChip(label = "Retry", onClick = { controller.analyzeAndOptionallyPlay(autoPlay = false) })
                                }
                            }
                        }
                    }
                }
            }
        }

        // Continue watching directly under input
        val latestWatch = watchProgress.firstOrNull()
        if (latestWatch != null) {
            item("stream_continue_watching") {
                Column(verticalArrangement = Arrangement.spacedBy(YTokens.Space8)) {
                    YSectionLabel("Continue watching")
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(YTokens.RadiusInner))
                            .yPressScaleClickable {
                                if (latestWatch.isLocal) {
                                    controller.startQueuePlayback(
                                        listOf(
                                            PlayerQueueItem(
                                                id = latestWatch.mediaId,
                                                title = latestWatch.title,
                                                subtitle = latestWatch.subtitle,
                                                sourceUrl = latestWatch.sourceUrl,
                                                thumbUrl = latestWatch.thumbUrl,
                                                durationSec = latestWatch.durationMs / 1000L,
                                                isLocal = true,
                                                localUri = runCatching { Uri.parse(latestWatch.sourceUrl) }.getOrNull()
                                            )
                                        ),
                                        0
                                    )
                                } else {
                                    controller.playStreamUrl(latestWatch.sourceUrl, latestWatch.title)
                                }
                            }
                            .padding(vertical = YTokens.Space4),
                        horizontalArrangement = Arrangement.spacedBy(YTokens.Space12),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        YProgressThumbnail(
                            sourceUrl = latestWatch.sourceUrl,
                            thumbUrl = latestWatch.thumbUrl,
                            isLocal = latestWatch.isLocal,
                            progress = latestWatch.progressFraction,
                            isLive = latestWatch.isLive,
                            cornerRadius = YTokens.RadiusChip,
                            modifier = Modifier.width(118.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = latestWatch.title,
                                color = p.textPrimary,
                                fontSize = YTokens.TextBody,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(Modifier.height(4.dp))
                            val sub = when {
                                latestWatch.isLive -> "Live · ${latestWatch.subtitle.ifBlank { "Stream" }}"
                                latestWatch.positionMs < 2_000L -> "Started · ${if (latestWatch.isLocal) "Local" else "Stream"}"
                                else -> "Resume ${formatDurationMs(latestWatch.positionMs)} · ${if (latestWatch.isLocal) "Local" else "Stream"}"
                            }
                            Text(
                                text = sub,
                                color = p.accentText,
                                fontSize = YTokens.TextCaption,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    YDivider()
                }
            }
        }

        // Recently played flat rows (36dp thumb height, icon-only add button, "See all" & "Select" delete)
        item("recent_streams_header") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                YSectionLabel(
                    if (selectHistoryMode) "${selectedHistoryIds.size} selected" else "Recently played"
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(YTokens.Space8),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (dedupedRecents.isNotEmpty()) {
                        if (selectHistoryMode) {
                            Text(
                                text = "All",
                                color = p.textSecondary,
                                fontSize = YTokens.TextCaption,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier
                                    .defaultMinSize(minHeight = YTokens.TouchTargetMin)
                                    .clickable {
                                        selectedHistoryIds = if (selectedHistoryIds.size == dedupedRecents.size) {
                                            emptySet()
                                        } else {
                                            dedupedRecents.map { it.id }.toSet()
                                        }
                                    }
                                    .padding(horizontal = YTokens.Space8, vertical = 14.dp)
                            )
                            Text(
                                text = if (selectedHistoryIds.isEmpty()) "Cancel" else "Delete (${selectedHistoryIds.size})",
                                color = if (selectedHistoryIds.isEmpty()) p.textSecondary else p.destructiveText,
                                fontSize = YTokens.TextCaption,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier
                                    .defaultMinSize(minHeight = YTokens.TouchTargetMin)
                                    .clickable {
                                        if (selectedHistoryIds.isNotEmpty()) {
                                            controller.deleteRecentStreams(selectedHistoryIds)
                                        }
                                        selectedHistoryIds = emptySet()
                                        selectHistoryMode = false
                                    }
                                    .padding(horizontal = YTokens.Space8, vertical = 14.dp)
                            )
                        } else {
                            Text(
                                text = "Select",
                                color = p.textSecondary,
                                fontSize = YTokens.TextCaption,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier
                                    .defaultMinSize(minHeight = YTokens.TouchTargetMin)
                                    .clickable { selectHistoryMode = true }
                                    .padding(horizontal = YTokens.Space8, vertical = 14.dp)
                            )
                        }
                    }
                    if (!selectHistoryMode && dedupedRecents.size > 5) {
                        Text(
                            text = if (showAllRecents) "Show less" else "See all",
                            color = p.accentText,
                            fontSize = YTokens.TextCaption,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier
                                .defaultMinSize(minHeight = YTokens.TouchTargetMin)
                                .clickable { showAllRecents = !showAllRecents }
                                .padding(horizontal = YTokens.Space8, vertical = 14.dp)
                        )
                    }
                }
            }
        }

        if (dedupedRecents.isEmpty()) {
            item("no_recent_streams") {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(vertical = YTokens.Space12),
                    verticalArrangement = Arrangement.spacedBy(YTokens.Space4)
                ) {
                    Text(
                        text = "No recent streams yet",
                        color = p.textPrimary,
                        fontSize = YTokens.TextTitle,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "Paste a link above or search inside YouTube.",
                        color = p.textSecondary,
                        fontSize = YTokens.TextCaption
                    )
                }
            }
        } else {
            val visibleRecents = if (showAllRecents || selectHistoryMode) dedupedRecents else dedupedRecents.take(5)
            items(visibleRecents, key = { it.id }) { item ->
                val isChecked = item.id in selectedHistoryIds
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
                val metaSubtitle = buildString {
                    append(item.extractorName.substringBefore(':').ifBlank { "Stream" })
                    if (item.isLive) append(" · LIVE")
                    else if (item.durationSec > 0L) append(" · ${formatDurationSec(item.durationSec)}")
                }
                YFlatListRow(
                    title = item.title,
                    subtitle = metaSubtitle,
                    leading = {
                        YProgressThumbnail(
                            sourceUrl = item.sourceUrl,
                            thumbUrl = item.thumbUrl,
                            isLive = item.isLive,
                            cornerRadius = YTokens.RadiusChip,
                            modifier = Modifier.height(36.dp)
                        )
                    },
                    trailing = {
                        if (selectHistoryMode) {
                            Box(
                                modifier = Modifier
                                    .size(22.dp)
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(if (isChecked) p.accent else Color.Transparent)
                                    .border(1.5.dp, if (isChecked) p.accent else p.border, RoundedCornerShape(6.dp)),
                                contentAlignment = Alignment.Center
                            ) {
                                if (isChecked) {
                                    Text("✓", color = if (p.accent == Color.White) Color.Black else Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        } else {
                            Box(
                                modifier = Modifier
                                    .defaultMinSize(minWidth = YTokens.TouchTargetMin, minHeight = YTokens.TouchTargetMin)
                                    .yPressScaleClickable { controller.setPlaylistPickerFor(queueItem) },
                                contentAlignment = Alignment.Center
                            ) {
                                PlaylistQueueIcon(size = YTokens.IconSm, tint = p.textSecondary, contentDescription = "Add to playlist")
                            }
                        }
                    },
                    onClick = {
                        if (selectHistoryMode) {
                            selectedHistoryIds = if (isChecked) selectedHistoryIds - item.id else selectedHistoryIds + item.id
                        } else {
                            controller.playStreamUrl(item.sourceUrl, item.title)
                        }
                    }
                )
            }
        }
    }

    if (showPlaylistImportDialog) {
        var plUrl by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showPlaylistImportDialog = false },
            title = { Text("Import Playlist") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Supports YouTube playlists and public Spotify playlists or tracks.")
                    OutlinedTextField(
                        value = plUrl,
                        onValueChange = { plUrl = it },
                        singleLine = true,
                        label = { Text("YouTube or Spotify playlist URL") }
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
}

private fun serverBadgeLabel(mode: String): String = when (mode.lowercase()) {
    "piped" -> "Piped"
    "invidious" -> "Invidious"
    "cobalt" -> "Cobalt"
    "custom" -> "Custom"
    else -> "Native"
}
