package com.yplay.player.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yplay.player.data.DownloadJobState
import com.yplay.player.data.YPlaySettings
import com.yplay.player.ui.components.YHeroCard
import com.yplay.player.ui.components.YMatteCard
import com.yplay.player.ui.components.YProgressThumbnail
import com.yplay.player.ui.components.YSecondaryPill
import com.yplay.player.ui.components.YSectionLabel
import com.yplay.player.ui.components.YSegmentedPills
import com.yplay.player.ui.icons.DownloadIcon
import com.yplay.player.ui.icons.DownloadMorphPhase
import com.yplay.player.ui.state.PlayerQueueItem
import com.yplay.player.ui.state.SettingsSubPage
import com.yplay.player.ui.state.YPlayController
import com.yplay.player.ui.theme.LocalYPlayPalette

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
    var filterTab by rememberSaveable { mutableStateOf("all") }

    val activeCount = downloadJobs.count { it.phase == DownloadMorphPhase.DOWNLOADING }
    val doneCount = downloadJobs.count { it.phase == DownloadMorphPhase.DONE }
    val filtered = when (filterTab) {
        "active" -> downloadJobs.filter { it.phase == DownloadMorphPhase.DOWNLOADING }
        "done" -> downloadJobs.filter { it.phase == DownloadMorphPhase.DONE }
        else -> downloadJobs
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = 8.dp,
            bottom = bottomPadding.calculateBottomPadding() + 24.dp
        ),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        item("dl_hero") {
            val totalDoneBytes = remember(downloadJobs) {
                downloadJobs.sumOf { it.fileSizeBytes.coerceAtLeast(0L) }
            }
            val pct = if (downloadJobs.isEmpty()) 0f
            else (doneCount.toFloat() / downloadJobs.size.toFloat()).coerceIn(0f, 1f)
            com.yplay.player.ui.components.YSimpleCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Box(modifier = Modifier.size(72.dp), contentAlignment = Alignment.Center) {
                        androidx.compose.foundation.Canvas(modifier = Modifier.size(72.dp)) {
                            val sw = 8.dp.toPx()
                            drawArc(
                                color = p.pill,
                                startAngle = -90f,
                                sweepAngle = 360f,
                                useCenter = false,
                                style = androidx.compose.ui.graphics.drawscope.Stroke(width = sw)
                            )
                            drawArc(
                                color = p.accent,
                                startAngle = -90f,
                                sweepAngle = (pct * 360f).coerceAtLeast(if (activeCount > 0) 28f else 0f),
                                useCenter = false,
                                style = androidx.compose.ui.graphics.drawscope.Stroke(
                                    width = sw,
                                    cap = androidx.compose.ui.graphics.StrokeCap.Round
                                )
                            )
                        }
                        Text(
                            text = "${(pct * 100).toInt()}%",
                            color = p.textPrimary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("Offline Storage", color = p.textSecondary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                        Text(
                            text = if (totalDoneBytes > 0L) formatSizeMb(totalDoneBytes) else "$doneCount saved",
                            color = p.textPrimary,
                            fontSize = 19.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Text(
                            text = "$activeCount active · ${settings.downloadFormat.uppercase()}",
                            color = p.textSecondary,
                            fontSize = 11.sp
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    YSecondaryPill(
                        text = "Download Rules",
                        onClick = { controller.openSettingsSubPage(SettingsSubPage.DOWNLOADS) },
                        modifier = Modifier.weight(1f)
                    )
                    if (doneCount > 0 || downloadJobs.any { it.phase == DownloadMorphPhase.READY }) {
                        YSecondaryPill(
                            text = "Clear Done",
                            onClick = { controller.downloadRepo.clearCompleted() },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        item("dl_filters") {
            val opts = listOf("all", "active", "done")
            com.yplay.player.ui.components.YSegmentedTabs(
                options = listOf("All (${downloadJobs.size})", "Active ($activeCount)", "Saved ($doneCount)"),
                selectedIndex = opts.indexOf(filterTab).coerceAtLeast(0),
                onSelect = { filterTab = opts[it] }
            )
        }

        if (filtered.isEmpty()) {
            item("dl_empty") {
                YMatteCard {
                    Text(
                        text = when (filterTab) {
                            "active" -> "No active downloads"
                            "done" -> "No saved downloads yet"
                            else -> "Downloads queue is empty"
                        },
                        color = p.textPrimary,
                        style = MaterialTheme.typography.titleMedium
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "Tap Download inside the Player or Stream screen to pick MP4 resolution or MP3/Opus/M4A audio bitrate, rename, embed WebP cover art, and save.",
                        color = p.textSecondary,
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }
        } else {
            items(filtered, key = { it.id }) { job ->
                YMatteCard(contentPadding = PaddingValues(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        YProgressThumbnail(
                            sourceUrl = job.sourceUrl,
                            thumbUrl = job.thumbUrl,
                            isLocal = false,
                            progress = if (job.phase == DownloadMorphPhase.DOWNLOADING) {
                                (job.progressPct / 100f).coerceIn(0f, 1f)
                            } else 0f,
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
                                    append(" • ${formatSizeMb(job.fileSizeBytes)}")
                                }
                                if (job.outputFolder.isNotBlank()) {
                                    append(" • ${job.outputFolder}")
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

                    if (job.phase == DownloadMorphPhase.DOWNLOADING) {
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

private fun formatSizeMb(bytes: Long): String {
    if (bytes <= 0L) return ""
    val mb = bytes / (1024.0 * 1024.0)
    return if (mb >= 1.0) String.format(java.util.Locale.US, "%.1f MB", mb)
    else "${(bytes / 1024L).coerceAtLeast(1L)} KB"
}
