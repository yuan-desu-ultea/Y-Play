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
        // Link input card (Stream.html: #19171B, radius 24, pad 14; inner 52dp pill #0C0B0D + 44dp circular action)
        item("stream_input_section") {
            val isMono = p.accent == Color.White
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(24.dp))
                    .background(p.surfaceSolid)
                    .border(1.dp, p.border, RoundedCornerShape(24.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .clip(RoundedCornerShape(26.dp))
                        .background(p.bg)
                        .border(
                            width = 1.dp,
                            color = if (ui.linkPhase == LinkStatusPhase.FAILED) p.destructiveText.copy(alpha = 0.7f) else Color.Transparent,
                            shape = RoundedCornerShape(26.dp)
                        )
                        .padding(start = 18.dp, end = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(modifier = Modifier.weight(1f)) {
                        if (ui.linkInput.isEmpty()) {
                            Text(
                                text = "Paste video or playlist link",
                                color = p.textSecondary,
                                fontSize = 15.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        BasicTextField(
                            value = ui.linkInput,
                            onValueChange = { controller.onLinkTextEdited(it) },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodyMedium.copy(color = p.textPrimary, fontSize = 15.sp),
                            cursorBrush = SolidColor(p.accent),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                            keyboardActions = KeyboardActions(onGo = { controller.analyzeAndOptionallyPlay(autoPlay = true) }),
                            modifier = Modifier.fillMaxWidth().testTag("streamLinkInput")
                        )
                    }
                    if (ui.linkInput.isNotEmpty()) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(RoundedCornerShape(22.dp))
                                .background(p.pill)
                                .yPressScaleClickable { controller.onLinkTextEdited("") },
                            contentAlignment = Alignment.Center
                        ) {
                            CloseIcon(size = 16.dp, tint = p.textPrimary, contentDescription = "Clear link")
                        }
                    } else {
                        Box(
                            modifier = Modifier
                                .height(44.dp)
                                .clip(RoundedCornerShape(22.dp))
                                .background(p.pill)
                                .yPressScaleClickable {
                                    val txt = clipboard.getText()?.text?.trim().orEmpty()
                                    if (txt.isNotEmpty()) {
                                        controller.onLinkTextEdited(txt)
                                        controller.analyzeAndOptionallyPlay(autoPlay = false)
                                    } else {
                                        controller.showToast("Clipboard is empty")
                                    }
                                }
                                .padding(horizontal = 16.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("Paste", color = p.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }

        // Result Card (Stream.html: #19171B, radius 24, pad 12; 96x64 thumb + title/meta; 48dp Play stream + Save)
        if (ui.linkPhase != LinkStatusPhase.IDLE || ui.linkInput.isNotBlank()) {
            item("stream_result_card") {
                val isMono = p.accent == Color.White
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(24.dp))
                        .background(p.surfaceSolid)
                        .border(1.dp, p.border, RoundedCornerShape(24.dp))
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    when (ui.linkPhase) {
                        LinkStatusPhase.IDLE -> {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                YAccentButton(
                                    text = "Play stream",
                                    modifier = Modifier.weight(3f),
                                    onClick = { controller.analyzeAndOptionallyPlay(autoPlay = true) }
                                )
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .clip(RoundedCornerShape(24.dp))
                                        .background(p.pill)
                                        .yPressScaleClickable { controller.analyzeAndOptionallyPlay(autoPlay = false) },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text("Inspect", color = p.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                        LinkStatusPhase.ANALYZING -> {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                LinkStatusIcon(phase = LinkStatusPhase.ANALYZING, tint = p.accentText)
                                Text(
                                    text = ui.linkStageLabel.ifBlank { "Finding stream..." },
                                    color = p.textPrimary,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                        LinkStatusPhase.FOUND -> {
                            val found = ui.linkPayload
                            if (found != null) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    YProgressThumbnail(
                                        sourceUrl = found.sourceUrl,
                                        thumbUrl = found.thumbnail,
                                        isLive = found.isLive,
                                        cornerRadius = 14.dp,
                                        modifier = Modifier.size(width = 96.dp, height = 64.dp)
                                    )
                                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Text(
                                            text = found.title,
                                            color = p.textPrimary,
                                            fontSize = 15.sp,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        val meta = buildString {
                                            if (found.isLive) append("LIVE")
                                            else if (found.duration > 0L) append(formatDurationSec(found.duration))
                                            else append(found.extractor)
                                            if (found.qualities.isNotEmpty()) append(" · ${found.qualities.first().label}")
                                        }
                                        Text(text = meta, color = p.textSecondary, fontSize = 12.sp)
                                    }
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    YAccentButton(
                                        text = "Play stream",
                                        modifier = Modifier.weight(3f),
                                        onClick = { controller.playStreamPayload(found) }
                                    )
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(48.dp)
                                            .clip(RoundedCornerShape(24.dp))
                                            .background(p.pill)
                                            .yPressScaleClickable { controller.saveFoundLinkToLibrary() },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text("Save", color = p.textPrimary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                                    }
                                }
                            }
                        }
                        LinkStatusPhase.FAILED -> {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                LinkStatusIcon(
                                    phase = LinkStatusPhase.FAILED,
                                    reasonText = ui.linkErrorReason,
                                    tint = p.destructiveText
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Couldn't find video", color = p.destructiveText, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                                    Text(ui.linkErrorReason, color = p.textSecondary, fontSize = 12.sp)
                                }
                                Box(
                                    modifier = Modifier
                                        .height(40.dp)
                                        .clip(RoundedCornerShape(20.dp))
                                        .background(p.pill)
                                        .yPressScaleClickable { controller.analyzeAndOptionallyPlay(autoPlay = false) }
                                        .padding(horizontal = 16.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text("Retry", color = p.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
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
