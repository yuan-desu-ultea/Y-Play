package com.yplay.player.ui.screens

import android.content.Intent
import android.net.Uri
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import com.yplay.player.data.DownloadJobState
import com.yplay.player.data.StorageBreakdown
import com.yplay.player.data.StorageBreakdownCalculator
import com.yplay.player.data.YPlaySettings
import com.yplay.player.ui.components.YGhostChip
import com.yplay.player.ui.components.YMatteCard
import com.yplay.player.ui.components.YProgressThumbnail
import com.yplay.player.ui.components.YSecondaryPill
import com.yplay.player.ui.components.YSimpleCard
import com.yplay.player.ui.components.yPressScaleClickable
import com.yplay.player.ui.icons.DownloadIcon
import com.yplay.player.ui.icons.DownloadMorphPhase
import com.yplay.player.ui.state.PlayerQueueItem
import com.yplay.player.ui.state.SettingsSubPage
import com.yplay.player.ui.state.YPlayController
import com.yplay.player.ui.theme.AunixDisplayFont
import com.yplay.player.ui.theme.AunixMonoFont
import com.yplay.player.ui.theme.LocalYPlayPalette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DownloadsScreen(
    settings: YPlaySettings,
    downloadJobs: List<DownloadJobState>,
    controller: YPlayController,
    bottomPadding: PaddingValues,
    modifier: Modifier = Modifier
) {
    val p = LocalYPlayPalette.current
    val ctx = LocalContext.current
    val ui by controller.ui.collectAsState()
    var filterTab by rememberSaveable { mutableStateOf("ongoing") } // ongoing | downloaded | interrupted
    var mediaSubTab by rememberSaveable { mutableStateOf("video") } // video | audio
    var showGearPopover by rememberSaveable { mutableStateOf(false) }

    val deviceVideoBytes = ui.deviceVideos.sumOf { it.sizeBytes.coerceAtLeast(0L) }
    val storage by produceState<StorageBreakdown?>(initialValue = null, downloadJobs.size, deviceVideoBytes) {
        value = withContext(Dispatchers.IO) {
            StorageBreakdownCalculator.measureDevice(ctx, downloadJobs, deviceVideoBytes)
        }
    }

    val ongoingJobs = downloadJobs.filter { it.phase == DownloadMorphPhase.DOWNLOADING }
    val downloadedJobs = downloadJobs.filter { it.phase == DownloadMorphPhase.DONE }
    val interruptedJobs = downloadJobs.filter { it.phase == DownloadMorphPhase.READY }

    val filtered = when (filterTab) {
        "ongoing" -> ongoingJobs
        "downloaded" -> downloadedJobs.filter {
            if (mediaSubTab == "audio") it.mode == "audio" else it.mode != "audio"
        }
        else -> interruptedJobs
    }

    val isMono = p.accent == Color.White
    val segVideoColor = if (isMono) Color.White else Color(0xFF3B82F6)
    val segAudioColor = if (isMono) Color(0xFFB4B4BC) else Color(0xFF22C55E)
    val segCacheColor = if (isMono) Color(0xFF71717A) else p.accent
    val segOthersColor = if (isMono) Color(0xFF3F3F46) else Color(0xFF6B7280)

    val savePathLabel = when {
        settings.customDownloadLabel.isNotBlank() -> settings.customDownloadLabel
        settings.downloadSaveTarget == "music" -> "Internal/Music/AUNIX"
        settings.downloadSaveTarget == "movies" -> "Internal/Movies/AUNIX"
        else -> "Internal/Download/AUNIX"
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = 8.dp,
            bottom = bottomPadding.calculateBottomPadding() + 24.dp
        ),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Header: Back (48dp) + "Downloads" (28sp) + Options button (48dp, Downloads.html)
        item("dl_header") {
            Row(
                modifier = Modifier.fillMaxWidth().padding(bottom = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(p.surfaceSolid)
                        .border(1.dp, p.border, CircleShape)
                        .yPressScaleClickable { controller.handleBackPressed() },
                    contentAlignment = Alignment.Center
                ) {
                    androidx.compose.material3.Icon(
                        painter = androidx.compose.ui.res.painterResource(com.yplay.player.R.drawable.yp_back),
                        contentDescription = "Back",
                        tint = p.textPrimary,
                        modifier = Modifier.size(22.dp)
                    )
                }
                Text(
                    text = "Downloads",
                    color = p.textPrimary,
                    fontFamily = AunixDisplayFont,
                    fontSize = 28.sp,
                    fontWeight = FontWeight.ExtraBold,
                    modifier = Modifier.weight(1f)
                )
                Box {
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(p.surfaceSolid)
                            .border(1.dp, p.border, CircleShape)
                            .yPressScaleClickable { showGearPopover = !showGearPopover },
                        contentAlignment = Alignment.Center
                    ) {
                        androidx.compose.material3.Icon(
                            painter = androidx.compose.ui.res.painterResource(com.yplay.player.R.drawable.yp_settings),
                            contentDescription = "Download options",
                            tint = p.textPrimary,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    if (showGearPopover) {
                        Popup(
                            alignment = Alignment.TopEnd,
                            onDismissRequest = { showGearPopover = false },
                            properties = PopupProperties(focusable = true)
                        ) {
                            Column(
                                modifier = Modifier
                                    .padding(top = 54.dp)
                                    .width(248.dp)
                                    .clip(RoundedCornerShape(20.dp))
                                    .background(p.surfaceSolid)
                                    .border(1.dp, p.navBorder, RoundedCornerShape(20.dp))
                                    .padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text("Download options", color = p.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold)
                                Text("Speed unit", color = p.textSecondary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    listOf("MB/s", "Mbps").forEach { unit ->
                                        YGhostChip(
                                            label = unit,
                                            selected = settings.downloadSpeedUnit.equals(unit, true),
                                            onClick = {
                                                controller.settingsStore.update { it.copy(downloadSpeedUnit = unit) }
                                            }
                                        )
                                    }
                                }
                                Text(
                                    text = "Location: $savePathLabel",
                                    color = p.textSecondary,
                                    fontSize = 12.sp,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                YSecondaryPill(
                                    text = "Change location",
                                    selected = true,
                                    onClick = {
                                        showGearPopover = false
                                        controller.launchDownloadFolderPicker()
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                )
                                YSecondaryPill(
                                    text = "Download Rules",
                                    onClick = {
                                        showGearPopover = false
                                        controller.openSettingsSubPage(SettingsSubPage.DOWNLOADS)
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                    }
                }
            }
        }

        // Real StatFs 5-segment Storage card matching Downloads.png
        item("dl_storage_hero") {
            YSimpleCard(cornerRadius = 24.dp, contentPadding = PaddingValues(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Storage",
                        color = p.textPrimary,
                        fontFamily = AunixDisplayFont,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                    val s = storage
                    Text(
                        text = if (s != null && s.totalBytes > 0L) {
                            "${StorageBreakdownCalculator.formatBytesShortGb(s.usedBytes)} of ${StorageBreakdownCalculator.formatBytesShortGb(s.totalBytes)} used"
                        } else "Measuring...",
                        color = p.textSecondary,
                        fontFamily = AunixMonoFont,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium
                    )
                }

                // 5-segment horizontal stacked bar
                val s = storage
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(10.dp)
                        .clip(CircleShape)
                        .background(p.pill)
                ) {
                    if (s != null && s.totalBytes > 0L) {
                        val wf = { b: Long -> s.fraction(b).coerceAtLeast(if (b > 0L) 0.015f else 0f) }
                        val vW = wf(s.videoBytes)
                        val aW = wf(s.audioBytes)
                        val cW = wf(s.cacheBytes)
                        val oW = wf(s.othersBytes)
                        val fW = s.fraction(s.freeBytes)
                        val sum = (vW + aW + cW + oW + fW).coerceAtLeast(1f)
                        if (vW > 0f) Box(Modifier.weight(vW / sum).height(10.dp).background(segVideoColor))
                        if (aW > 0f) Box(Modifier.weight(aW / sum).height(10.dp).background(segAudioColor))
                        if (cW > 0f) Box(Modifier.weight(cW / sum).height(10.dp).background(segCacheColor))
                        if (oW > 0f) Box(Modifier.weight(oW / sum).height(10.dp).background(segOthersColor))
                        if (fW > 0f) Box(Modifier.weight(fW / sum).height(10.dp).background(Color.Transparent))
                    }
                }

                // Legend row (all real measured bytes)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    LegendChip(segVideoColor, "Video", s?.videoBytes ?: 0L)
                    LegendChip(segAudioColor, "Audio", s?.audioBytes ?: 0L)
                    LegendChip(segCacheColor, "Cache", s?.cacheBytes ?: 0L)
                    LegendChip(segOthersColor, "Others", s?.othersBytes ?: 0L)
                    LegendChip(Color.Transparent, "Free", s?.freeBytes ?: 0L, hollow = true)
                }

                Text(
                    text = "Saved to $savePathLabel · Speed in ${settings.downloadSpeedUnit}",
                    color = p.textMuted,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        // Ongoing / Downloaded / Interrupted pill tabs (active crimson pill matching 04_Downloads.png)
        item("dl_filters") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(CircleShape)
                    .background(p.pill)
                    .border(1.dp, p.border, CircleShape)
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                listOf(
                    Triple("ongoing", "Ongoing", ongoingJobs.size),
                    Triple("downloaded", "Downloaded", downloadedJobs.size),
                    Triple("interrupted", "Interrupted", interruptedJobs.size)
                ).forEach { (key, label, count) ->
                    val active = filterTab == key
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(38.dp)
                            .clip(CircleShape)
                            .background(if (active) p.accent else Color.Transparent)
                            .yPressScaleClickable { filterTab = key },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (count > 0) "$label ($count)" else label,
                            color = if (active) (if (isMono) Color.Black else Color.White) else p.textSecondary,
                            fontSize = 11.5.sp,
                            fontWeight = if (active) FontWeight.ExtraBold else FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        // Video | Audio sub-tabs under Downloaded
        if (filterTab == "downloaded") {
            item("dl_media_sub") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        YGhostChip(
                            label = "Video (${downloadedJobs.count { it.mode != "audio" }})",
                            selected = mediaSubTab == "video",
                            onClick = { mediaSubTab = "video" }
                        )
                        YGhostChip(
                            label = "Audio (${downloadedJobs.count { it.mode == "audio" }})",
                            selected = mediaSubTab == "audio",
                            onClick = { mediaSubTab = "audio" }
                        )
                    }
                    if (downloadedJobs.isNotEmpty()) {
                        YGhostChip(label = "Clear done", onClick = { controller.downloadRepo.clearCompleted() })
                    }
                }
            }
        }

        if (filtered.isEmpty()) {
            item("dl_empty") {
                YMatteCard {
                    Text(
                        text = when (filterTab) {
                            "ongoing" -> "No ongoing downloads"
                            "downloaded" -> if (mediaSubTab == "audio") "No downloaded audio yet" else "No downloaded videos yet"
                            else -> "No interrupted downloads"
                        },
                        color = p.textPrimary,
                        style = MaterialTheme.typography.titleMedium
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "Tap Download inside the Player or Stream screen to save MP4 video or MP3/Opus/M4A audio offline.",
                        color = p.textSecondary,
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }
        } else {
            items(filtered, key = { it.id }) { job ->
                YMatteCard(cornerRadius = 24.dp, contentPadding = PaddingValues(14.dp)) {
                    if (job.phase == DownloadMorphPhase.DOWNLOADING) {
                        // Downloads.png Ongoing layout: full-width thumbnail, title below, 4dp bar, % + speed
                        YProgressThumbnail(
                            sourceUrl = job.sourceUrl,
                            thumbUrl = job.thumbUrl,
                            isLocal = false,
                            progress = (job.progressPct / 100f).coerceIn(0f, 1f),
                            isLive = false,
                            cornerRadius = 14.dp,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(Modifier.height(10.dp))
                        Text(
                            text = job.outputName.ifBlank { job.title },
                            color = p.textPrimary,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(Modifier.height(8.dp))
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(4.dp)
                                .clip(CircleShape)
                                .background(p.accentSoft)
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth((job.progressPct / 100f).coerceIn(0.04f, 1f))
                                    .height(4.dp)
                                    .clip(CircleShape)
                                    .background(p.accent)
                            )
                        }
                        Spacer(Modifier.height(6.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("${job.progressPct.coerceAtLeast(0)}%", color = p.textSecondary, fontFamily = AunixMonoFont, fontSize = 12.sp)
                            Text(settings.downloadSpeedUnit, color = p.textSecondary, fontFamily = AunixMonoFont, fontSize = 12.sp)
                        }
                    } else {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            YProgressThumbnail(
                                sourceUrl = job.sourceUrl,
                                thumbUrl = job.thumbUrl,
                                isLocal = false,
                                progress = 0f,
                                isLive = false,
                                modifier = Modifier.width(100.dp)
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = job.outputName.ifBlank { job.title },
                                    color = p.textPrimary,
                                    style = MaterialTheme.typography.titleMedium,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                val meta = buildString {
                                    append(job.format.uppercase())
                                    if (job.bitrateKbps > 0 && job.mode == "audio") {
                                        append(" • ${job.bitrateKbps} kbps")
                                    }
                                    if (job.fileSizeBytes > 0L) {
                                        append(" • ${StorageBreakdownCalculator.formatBytes(job.fileSizeBytes)}")
                                    }
                                }
                                if (meta.isNotBlank()) {
                                    Text(
                                        text = meta,
                                        color = p.accentText,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Text(
                                    text = job.errorText.ifBlank { job.statusText },
                                    color = if (job.errorText.isNotBlank()) p.destructiveText else p.textSecondary,
                                    style = MaterialTheme.typography.bodyMedium,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Spacer(Modifier.width(6.dp))
                            DownloadIcon(
                                phase = job.phase,
                                progress = job.morphFraction,
                                tint = p.textPrimary,
                                modifier = Modifier.size(36.dp)
                            )
                        }
                    }

                    Spacer(Modifier.height(10.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        when (job.phase) {
                            DownloadMorphPhase.DOWNLOADING -> {
                                YSecondaryPill(
                                    text = "Cancel",
                                    destructive = true,
                                    onClick = { controller.downloadRepo.cancelJob(job.id) }
                                )
                            }
                            DownloadMorphPhase.DONE -> {
                                YSecondaryPill(
                                    text = "Play",
                                    selected = true,
                                    onClick = {
                                        val saved = job.savedUri.takeIf { it.isNotBlank() }
                                        if (saved != null) {
                                            controller.startQueuePlayback(
                                                listOf(
                                                    PlayerQueueItem(
                                                        id = job.id,
                                                        title = job.outputName.ifBlank { job.title },
                                                        subtitle = "${job.format.uppercase()} • ${job.outputFolder}",
                                                        sourceUrl = saved,
                                                        thumbUrl = job.thumbUrl,
                                                        isLocal = true,
                                                        localUri = runCatching { Uri.parse(saved) }.getOrNull()
                                                    )
                                                ),
                                                0
                                            )
                                        } else if (job.sourceUrl.isNotBlank()) {
                                            controller.playStreamUrl(job.sourceUrl, job.title)
                                        }
                                    }
                                )
                                if (job.savedUri.isNotBlank()) {
                                    YSecondaryPill(
                                        text = "Share",
                                        onClick = {
                                            runCatching {
                                                val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                                    type = if (job.mode == "audio") "audio/*" else "video/*"
                                                    putExtra(Intent.EXTRA_STREAM, Uri.parse(job.savedUri))
                                                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                                }
                                                ctx.startActivity(Intent.createChooser(sendIntent, job.outputName.ifBlank { job.title }).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                                            }.onFailure {
                                                controller.showToast("File unavailable to share")
                                            }
                                        }
                                    )
                                }
                                YSecondaryPill(
                                    text = "Remove",
                                    onClick = { controller.downloadRepo.removeJob(job.id) }
                                )
                            }
                            DownloadMorphPhase.READY -> {
                                YSecondaryPill(
                                    text = "Retry",
                                    onClick = {
                                        if (!controller.downloadRepo.retryJob(job.id) && job.sourceUrl.isNotBlank()) {
                                            controller.openDownloadSheet(
                                                PlayerQueueItem(
                                                    id = job.id,
                                                    title = job.title,
                                                    subtitle = job.format.uppercase(),
                                                    sourceUrl = job.sourceUrl,
                                                    thumbUrl = job.thumbUrl
                                                )
                                            )
                                        }
                                    }
                                )
                                YSecondaryPill(
                                    text = "Remove",
                                    destructive = true,
                                    onClick = { controller.downloadRepo.removeJob(job.id) }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LegendChip(dotColor: Color, label: String, bytes: Long, hollow: Boolean = false) {
    val p = LocalYPlayPalette.current
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(if (hollow) Color.Transparent else dotColor)
                .then(if (hollow) Modifier.border(1.5.dp, p.textMuted, CircleShape) else Modifier)
        )
        Text(
            text = "$label ${StorageBreakdownCalculator.formatBytesShortGb(bytes)}",
            color = p.textSecondary,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium
        )
    }
}
