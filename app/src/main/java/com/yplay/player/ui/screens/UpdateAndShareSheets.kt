package com.yplay.player.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yplay.player.data.MediaItemRecord
import com.yplay.player.data.PlaylistEntryRecord
import com.yplay.player.data.PlaylistRecord
import com.yplay.player.data.YPlaySettings
import com.yplay.player.extractor.QualityChoice
import com.yplay.player.media.MediaDownloadHelpers
import com.yplay.player.ui.components.YAccentButton
import com.yplay.player.ui.components.YDivider
import com.yplay.player.ui.components.YSecondaryPill
import com.yplay.player.ui.components.YSectionLabel
import com.yplay.player.ui.components.YSegmentedPills
import com.yplay.player.ui.components.YToggleRow
import com.yplay.player.ui.components.formatDurationSec
import com.yplay.player.ui.icons.DownloadIcon
import com.yplay.player.ui.icons.DownloadMorphPhase
import com.yplay.player.ui.icons.LinkStatusIcon
import com.yplay.player.ui.icons.LinkStatusPhase
import com.yplay.player.ui.icons.YPlayBrandMark
import com.yplay.player.ui.icons.rememberYHaptics
import com.yplay.player.ui.state.NativeUiState
import com.yplay.player.ui.state.PlayerQueueItem
import com.yplay.player.ui.state.YPlayController
import com.yplay.player.ui.theme.LocalYPlayPalette
import com.yplay.player.update.AppUpdateInstaller
import com.yplay.player.update.UpdateApkVariant
import com.yplay.player.update.UpdateState
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UpdateSheetHost(
    updateState: UpdateState,
    controller: YPlayController,
    onRequestInstallPermission: () -> Unit
) {
    val p = LocalYPlayPalette.current
    val ctx = LocalContext.current
    val mgr = controller.updateManager

    val showSheet = updateState is UpdateState.Available ||
        updateState is UpdateState.Downloading ||
        updateState is UpdateState.Verifying ||
        updateState is UpdateState.Installing ||
        updateState is UpdateState.NeedsUnknownAppsPermission ||
        updateState is UpdateState.Failed

    if (!showSheet) return

    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = {
            when (updateState) {
                is UpdateState.Downloading -> mgr.cancelDownload()
                is UpdateState.Installing -> Unit
                else -> mgr.dismissForLater()
            }
        },
        sheetState = sheetState,
        containerColor = p.surfaceSolid
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 10.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            when (updateState) {
                is UpdateState.Available -> {
                    val m = updateState.manifest
                    val variants = m.resolvedVariants()
                    val selected = updateState.selectedVariant
                    val haptics = rememberYHaptics()

                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        YPlayBrandMark(modifier = Modifier.size(32.dp), accent = p.accent)
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (updateState.isPackageSwitch) "Choose install package" else "Update available",
                                color = p.textPrimary,
                                style = MaterialTheme.typography.headlineSmall
                            )
                            Text(
                                text = "v${m.versionName} • ${selected.label} • ${formatBytesMb(selected.sizeBytes)}",
                                color = p.textSecondary,
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                        if (m.channel.equals("beta", true)) {
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(p.accentSoft)
                                    .border(1.dp, p.accent.copy(alpha = 0.4f), CircleShape)
                                    .padding(horizontal = 10.dp, vertical = 3.dp)
                            ) {
                                Text("Open Beta", color = p.accentText, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }

                    if (variants.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            YSectionLabel("Package build")
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                variants.forEach { variant ->
                                    UpdatePackageOptionCard(
                                        variant = variant,
                                        selected = variant.abiTag == selected.abiTag && variant.isUniversal == selected.isUniversal,
                                        modifier = Modifier.weight(1f),
                                        onClick = {
                                            haptics.click()
                                            mgr.selectAvailableVariant(variant)
                                        }
                                    )
                                }
                            }
                        }
                    }

                    if (m.notes.isNotEmpty()) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .background(p.pill)
                                .border(1.dp, p.border, RoundedCornerShape(16.dp))
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text("What's new", color = p.textPrimary, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                            m.notes.take(6).forEach { note ->
                                Text("• $note", color = p.textSecondary, style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }

                    if (updateState.requiresMeteredConfirm) {
                        Text(
                            text = "You are on mobile data (${formatBytesMb(selected.sizeBytes)} download). Confirm to download now.",
                            color = p.accentText,
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }

                    Text(
                        text = "Verified SHA-256 & signature before install. Y Play restarts when done.",
                        color = p.textMuted,
                        fontSize = 12.sp
                    )

                    val actionLabel = when {
                        updateState.requiresMeteredConfirm -> "Download ${selected.label} on Mobile Data"
                        updateState.isPackageSwitch -> "Install ${selected.label}"
                        else -> "Update now · ${selected.label}"
                    }
                    YAccentButton(
                        text = actionLabel,
                        modifier = Modifier.fillMaxWidth().testTag("updatePrimaryActionButton"),
                        onClick = {
                            mgr.startDownloadAndInstall(
                                manifest = m,
                                variant = selected,
                                allowMetered = true,
                                allowSameVersionPackageSwitch = updateState.isPackageSwitch
                            )
                        }
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        YSecondaryPill(
                            text = "Later",
                            modifier = Modifier.weight(1f),
                            onClick = { mgr.dismissForLater() }
                        )
                        if (!m.mandatory && !updateState.isPackageSwitch) {
                            YSecondaryPill(
                                text = "Skip this version",
                                modifier = Modifier.weight(1f),
                                onClick = { mgr.skipVersion(m) }
                            )
                        }
                    }
                }

                is UpdateState.Downloading -> {
                    val m = updateState.manifest
                    val frac = updateState.progressFraction
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        DownloadIcon(
                            phase = DownloadMorphPhase.DOWNLOADING,
                            progress = frac,
                            tint = p.textPrimary
                        )
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Downloading v${m.versionName}", color = p.textPrimary, style = MaterialTheme.typography.titleMedium)
                            val pctTxt = if (frac >= 0f) "${(frac * 100f).roundToInt()}%" else "Downloading..."
                            Text(
                                text = "$pctTxt • ${formatBytesMb(updateState.bytesRead)} / ${formatBytesMb(updateState.totalBytes)} (${updateState.speedBytesPerSec / 1024} KB/s)",
                                color = p.textSecondary,
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                    }
                    if (frac >= 0f) {
                        LinearProgressIndicator(
                            progress = { frac },
                            color = p.accent,
                            trackColor = p.pill,
                            modifier = Modifier.fillMaxWidth().height(8.dp).clip(CircleShape)
                        )
                    } else {
                        LinearProgressIndicator(
                            color = p.accent,
                            trackColor = p.pill,
                            modifier = Modifier.fillMaxWidth().height(8.dp).clip(CircleShape)
                        )
                    }
                    YSecondaryPill(
                        text = "Cancel download",
                        destructive = true,
                        modifier = Modifier.fillMaxWidth(),
                        onClick = { mgr.cancelDownload() }
                    )
                }

                is UpdateState.Verifying -> {
                    Text("Verifying SHA-256 & signing certificate...", color = p.textPrimary, style = MaterialTheme.typography.titleMedium)
                    LinearProgressIndicator(color = p.accent, modifier = Modifier.fillMaxWidth())
                }

                is UpdateState.Installing -> {
                    Text(
                        text = if (updateState.pendingUserAction) "Confirm installation in the Android prompt." else "Installing update... Y Play restarts in a moment.",
                        color = p.textPrimary,
                        style = MaterialTheme.typography.titleMedium
                    )
                    LinearProgressIndicator(color = p.success, modifier = Modifier.fillMaxWidth())
                }

                is UpdateState.NeedsUnknownAppsPermission -> {
                    Text("Allow app installs", color = p.textPrimary, style = MaterialTheme.typography.headlineSmall)
                    Text(
                        text = "Android requires \"Install unknown apps\" permission for Y Play to apply verified self-updates directly.",
                        color = p.textSecondary,
                        style = MaterialTheme.typography.bodyMedium
                    )
                    YAccentButton(
                        text = "Open Permission Settings",
                        modifier = Modifier.fillMaxWidth(),
                        onClick = {
                            runCatching { ctx.startActivity(AppUpdateInstaller.unknownAppSourcesSettingsIntent(ctx)) }
                            onRequestInstallPermission()
                        }
                    )
                    YSecondaryPill(
                        text = "Continue Install",
                        modifier = Modifier.fillMaxWidth(),
                        onClick = { mgr.resumePendingAfterPermission(updateState.manifest) }
                    )
                    YSecondaryPill(
                        text = "Later",
                        modifier = Modifier.fillMaxWidth(),
                        onClick = { mgr.dismissForLater() }
                    )
                }

                is UpdateState.Failed -> {
                    Text("Update failed", color = p.destructiveText, style = MaterialTheme.typography.headlineSmall)
                    Text(updateState.reason, color = p.textSecondary, style = MaterialTheme.typography.bodyMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        if (updateState.canRetry && updateState.manifest != null) {
                            val retryVariant = updateState.manifest.selectedOrPreferredVariant(mgr.getPackageChoice())
                            YAccentButton(
                                text = "Retry",
                                modifier = Modifier.weight(1f),
                                onClick = {
                                    mgr.startDownloadAndInstall(
                                        manifest = updateState.manifest,
                                        variant = retryVariant,
                                        allowMetered = true
                                    )
                                }
                            )
                        }
                        YSecondaryPill(
                            text = "Open GitHub Releases",
                            modifier = Modifier.weight(1f),
                            onClick = {
                                controller.openExternalLink(updateState.releasePageUrl)
                                mgr.dismissForLater()
                            }
                        )
                    }
                    YSecondaryPill(text = "Dismiss", modifier = Modifier.fillMaxWidth(), onClick = { mgr.dismissForLater() })
                }

                else -> Unit
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ShareSheetHost(
    ui: NativeUiState,
    controller: YPlayController
) {
    val shareUrl = ui.pendingShareUrl ?: return
    val p = LocalYPlayPalette.current
    val resolved = ui.pendingSharePayload

    ModalBottomSheet(
        onDismissRequest = { controller.dismissShareSheet() },
        containerColor = p.surfaceSolid
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text("Play with Y Play", color = p.textPrimary, style = MaterialTheme.typography.headlineSmall)
            Row(verticalAlignment = Alignment.CenterVertically) {
                LinkStatusIcon(
                    phase = when {
                        ui.shareAnalyzing -> LinkStatusPhase.ANALYZING
                        resolved != null -> LinkStatusPhase.FOUND
                        else -> LinkStatusPhase.FAILED
                    },
                    tint = if (resolved != null) p.success else p.accentText
                )
                Spacer(Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = resolved?.title ?: if (ui.shareAnalyzing) "Analyzing shared link..." else shareUrl,
                        color = p.textPrimary,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = resolved?.let { "${it.extractor} • ${if (it.isLive) "LIVE" else formatDurationSec(it.duration)}" } ?: shareUrl,
                        color = p.textSecondary,
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (!ui.shareAnalyzing && resolved == null && ui.shareError.isNotBlank()) {
                Text(
                    text = ui.shareError,
                    color = p.accentText,
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
            }

            YAccentButton(
                text = "Play now",
                modifier = Modifier.fillMaxWidth(),
                onClick = {
                    if (resolved != null) {
                        controller.dismissShareSheet()
                        controller.playStreamPayload(resolved)
                    } else {
                        controller.dismissShareSheet()
                        controller.playStreamUrl(shareUrl)
                    }
                }
            )

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                YSecondaryPill(
                    text = "Save",
                    modifier = Modifier.weight(1f),
                    onClick = {
                        val title = resolved?.title ?: "Shared Video"
                        controller.dataRepo.saveStreamItem(
                            MediaItemRecord(
                                id = "st_" + shareUrl.hashCode().toString(16),
                                title = title,
                                subtitle = resolved?.extractor ?: "Shared link",
                                sourceUrl = shareUrl,
                                durationSec = resolved?.duration ?: 0L,
                                isLocal = false
                            )
                        )
                        controller.showToast("Saved to Library")
                        controller.dismissShareSheet()
                    }
                )
                YSecondaryPill(
                    text = "Download",
                    modifier = Modifier.weight(1f),
                    onClick = {
                        val item = PlayerQueueItem(
                            id = "st_" + shareUrl.hashCode().toString(16),
                            title = resolved?.title ?: "Shared Video",
                            subtitle = resolved?.extractor ?: "",
                            sourceUrl = shareUrl,
                            durationSec = resolved?.duration ?: 0L,
                            resolvedPayload = resolved
                        )
                        controller.dismissShareSheet()
                        controller.openDownloadSheet(item)
                    }
                )
            }

            YSecondaryPill(
                text = "Open in browser instead",
                modifier = Modifier.fillMaxWidth(),
                onClick = {
                    controller.dismissShareSheet()
                    controller.openExternalLink(shareUrl)
                }
            )
            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
fun PlaylistPickerDialogHost(
    ui: NativeUiState,
    playlists: List<PlaylistRecord>,
    controller: YPlayController
) {
    val item = ui.showPlaylistPickerFor ?: return
    val p = LocalYPlayPalette.current

    AlertDialog(
        onDismissRequest = { controller.setPlaylistPickerFor(null) },
        title = { Text("Add to Playlist") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                playlists.forEachIndexed { idx, pl ->
                    if (idx > 0) YDivider()
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                controller.dataRepo.addEntryToPlaylist(
                                    pl.id,
                                    PlaylistEntryRecord(
                                        playlistId = pl.id,
                                        position = 0,
                                        mediaId = item.id,
                                        title = item.title,
                                        subtitle = item.subtitle,
                                        sourceUrl = item.sourceUrl,
                                        thumbUrl = item.thumbUrl,
                                        durationSec = item.durationSec,
                                        isLocal = item.isLocal
                                    )
                                )
                                controller.showToast("Added to ${pl.name}")
                                controller.setPlaylistPickerFor(null)
                            }
                            .padding(vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(pl.name, color = p.textPrimary, fontWeight = FontWeight.Medium)
                        Text("${pl.itemCount}", color = p.textSecondary)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { controller.setPlaylistPickerFor(null) }) { Text("Close") }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun DownloadConfigSheetHost(
    ui: NativeUiState,
    settings: YPlaySettings,
    controller: YPlayController
) {
    val item = ui.showDownloadSheetFor ?: return
    val p = LocalYPlayPalette.current

    var format by remember(item.id) {
        mutableStateOf(settings.downloadFormat.ifBlank { "mp4" })
    }
    var bitrateKbps by remember(item.id) {
        mutableIntStateOf(settings.downloadAudioBitrateKbps)
    }
    var fileName by remember(item.id) {
        mutableStateOf(MediaDownloadHelpers.sanitizeFileName(item.title))
    }
    var saveTarget by remember(item.id) {
        mutableStateOf(settings.downloadSaveTarget)
    }
    var embedCover by remember(item.id) {
        mutableStateOf(settings.embedCoverArt)
    }
    val payload = item.resolvedPayload
    val qualities: List<QualityChoice> = payload?.qualities.orEmpty()
    var selectedQualityUrl by remember(item.id, qualities) {
        mutableStateOf(qualities.firstOrNull()?.url.orEmpty())
    }
    val selectedQuality = qualities.firstOrNull { it.url == selectedQualityUrl } ?: qualities.firstOrNull()

    LaunchedEffect(item.id) {
        if (payload != null && selectedQualityUrl.isBlank()) {
            selectedQualityUrl = payload.qualities.firstOrNull()?.url.orEmpty()
        }
    }

    val isAudio = format != "mp4"
    ModalBottomSheet(
        onDismissRequest = { controller.dismissDownloadSheet() },
        containerColor = p.surfaceSolid
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 10.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "Download Options",
                color = p.textPrimary,
                style = MaterialTheme.typography.headlineSmall
            )
            Text(
                text = item.title,
                color = p.textSecondary,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            OutlinedTextField(
                value = fileName,
                onValueChange = { fileName = it },
                singleLine = true,
                label = { Text("Save as file name") },
                modifier = Modifier.fillMaxWidth()
            )

            YSectionLabel("Format")
            YSegmentedPills(
                options = listOf(
                    "mp4" to "Video MP4",
                    "mp3" to "MP3",
                    "opus" to "Opus",
                    "m4a" to "M4A"
                ),
                selectedKey = format,
                onSelect = { format = it }
            )

            if (!isAudio) {
                YSectionLabel("Video Resolution")
                if (qualities.isNotEmpty()) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        qualities.forEach { q ->
                            YSecondaryPill(
                                text = q.label,
                                selected = q.url == selectedQuality?.url,
                                onClick = { selectedQualityUrl = q.url }
                            )
                        }
                    }
                } else {
                    Text(
                        text = "Best available MP4 resolution will be chosen automatically after resolving.",
                        color = p.textSecondary,
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            } else {
                YSectionLabel("Audio Bitrate")
                YSegmentedPills(
                    options = listOf(
                        "96" to "96 kbps",
                        "128" to "128 kbps",
                        "192" to "192 kbps",
                        "256" to "256 kbps",
                        "320" to "320 kbps"
                    ),
                    selectedKey = bitrateKbps.toString(),
                    onSelect = { bitrateKbps = it.toIntOrNull() ?: 192 }
                )
                YToggleRow(
                    title = "Embed video thumbnail cover art",
                    subtitle = "Saves cover art into the ${format.uppercase()} audio metadata",
                    checked = embedCover,
                    onCheckedChange = { embedCover = it }
                )
            }

            YSectionLabel("Save Location")
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(
                    "auto" to "Auto (Music/Movies)",
                    "downloads" to "Downloads",
                    "movies" to "Movies",
                    "music" to "Music",
                    "custom" to (settings.customDownloadLabel.ifBlank { "Custom" })
                ).forEach { (key, label) ->
                    YSecondaryPill(
                        text = label,
                        selected = saveTarget == key,
                        onClick = {
                            if (key == "custom" && settings.customDownloadTreeUri.isBlank()) {
                                controller.launchDownloadFolderPicker()
                            } else {
                                saveTarget = key
                            }
                        }
                    )
                }
                YSecondaryPill(
                    text = "Pick Folder...",
                    onClick = { controller.launchDownloadFolderPicker() }
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                YSecondaryPill(
                    text = "Cancel",
                    onClick = { controller.dismissDownloadSheet() },
                    modifier = Modifier.weight(1f)
                )
                YAccentButton(
                    text = "Download ${format.uppercase()}",
                    onClick = {
                        controller.dismissDownloadSheet()
                        controller.startConfiguredDownload(
                            item = item,
                            formatOverride = format,
                            bitrateKbpsOverride = bitrateKbps,
                            selectedQualityUrl = selectedQuality?.url,
                            selectedQualityAudioUrl = selectedQuality?.audioUrl,
                            selectedQualityIsHls = selectedQuality?.type == "hls",
                            selectedQualityHeaders = selectedQuality?.headers ?: emptyMap(),
                            customFileName = fileName.trim(),
                            saveTargetOverride = saveTarget,
                            embedCoverOverride = embedCover
                        )
                    },
                    modifier = Modifier.weight(1f)
                )
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
private fun UpdatePackageOptionCard(
    variant: UpdateApkVariant,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val p = LocalYPlayPalette.current
    val shape = RoundedCornerShape(16.dp)
    val bg = if (selected) p.accentSoft else p.pill
    val borderColor = if (selected) p.accent else p.border
    val borderWidth = if (selected) 1.5.dp else 1.dp

    Column(
        modifier = modifier
            .defaultMinSize(minHeight = 76.dp)
            .clip(shape)
            .background(bg)
            .border(borderWidth, borderColor, shape)
            .clickable(onClick = onClick)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = if (variant.isUniversal) "Universal" else "Small",
                color = if (selected) p.accentText else p.textPrimary,
                fontWeight = FontWeight.SemiBold,
                fontSize = 14.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (variant.recommended && !variant.isUniversal) {
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(p.accent)
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = "Best",
                        color = if (p.accent == androidx.compose.ui.graphics.Color.White) androidx.compose.ui.graphics.Color.Black else androidx.compose.ui.graphics.Color.White,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
        Text(
            text = formatBytesMb(variant.sizeBytes),
            color = p.textPrimary,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium
        )
        Text(
            text = if (variant.isUniversal) "All device ABIs" else "${variant.abiTag} only",
            color = p.textSecondary,
            fontSize = 11.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

private fun formatBytesMb(bytes: Long): String {
    if (bytes <= 0L) return "Size TBD"
    val mb = bytes / (1024.0 * 1024.0)
    return String.format(java.util.Locale.US, "%.1f MB", mb)
}
