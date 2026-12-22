package com.yplay.player.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.yplay.player.data.YPlaySettings
import com.yplay.player.extract.YtFeedCategory
import com.yplay.player.ui.components.YAccentButton
import com.yplay.player.ui.components.YFlatListRow
import com.yplay.player.ui.components.YGhostChip
import com.yplay.player.ui.components.YProgressThumbnail
import com.yplay.player.ui.components.formatDurationSec
import com.yplay.player.ui.state.NativeUiState
import com.yplay.player.ui.state.SettingsSubPage
import com.yplay.player.ui.state.YPlayController
import com.yplay.player.ui.theme.LocalYPlayPalette
import com.yplay.player.ui.theme.YTokens

private fun formatCompactViews(views: Long): String = when {
    views >= 1_000_000_000L -> String.format("%.1fB views", views / 1_000_000_000.0)
    views >= 1_000_000L -> String.format("%.1fM views", views / 1_000_000.0)
    views >= 1_000L -> String.format("%.1fK views", views / 1_000.0)
    views > 0L -> "$views views"
    else -> ""
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun YouTubeFeedScreen(
    ui: NativeUiState,
    settings: YPlaySettings,
    controller: YPlayController,
    bottomPadding: PaddingValues,
    modifier: Modifier = Modifier
) {
    val p = LocalYPlayPalette.current
    val region = settings.effectiveCountryCode()

    PullToRefreshBox(
        isRefreshing = ui.ytFeedLoading && ui.ytFeedItems.isNotEmpty(),
        onRefresh = { controller.loadYouTubeFeed(ui.ytFeedCategory, forceRefresh = true) },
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
            item("feed_controls") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "YouTube Feed",
                            color = p.textPrimary,
                            fontSize = YTokens.TextDisplay,
                            fontWeight = FontWeight.Bold
                        )
                        if (ui.ytFeedCategory == YtFeedCategory.FOR_YOU) {
                            Text(
                                text = "Personalized on-device · no login",
                                color = p.textSecondary,
                                fontSize = YTokens.TextCaption
                            )
                        }
                    }
                    YGhostChip(
                        label = "Region: $region",
                        onClick = { controller.openSettingsSubPage(SettingsSubPage.LANGUAGE) }
                    )
                }
            }

            item("feed_categories") {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(YTokens.Space8)
                ) {
                    items(YtFeedCategory.entries, key = { it.name }) { cat ->
                        YGhostChip(
                            label = cat.label,
                            selected = ui.ytFeedCategory == cat,
                            onClick = { controller.loadYouTubeFeed(cat, forceRefresh = false) }
                        )
                    }
                }
            }

            if (ui.ytFeedLoading && ui.ytFeedItems.isEmpty()) {
                items(6, key = { "skel_$it" }) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = YTokens.Space4),
                        horizontalArrangement = Arrangement.spacedBy(YTokens.Space12),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .width(112.dp)
                                .aspectRatio(16f / 9f)
                                .clip(RoundedCornerShape(YTokens.RadiusChip))
                                .background(p.surfaceSolid)
                        )
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(YTokens.Space8)
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(0.9f)
                                    .height(14.dp)
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(p.surfaceSolid)
                            )
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(0.55f)
                                    .height(11.dp)
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(p.surfaceSolid)
                            )
                        }
                    }
                }
            } else if (ui.ytFeedError.isNotBlank() && ui.ytFeedItems.isEmpty()) {
                item("feed_error") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = YTokens.Space24),
                        verticalArrangement = Arrangement.spacedBy(YTokens.Space12)
                    ) {
                        Text(
                            text = ui.ytFeedError,
                            color = p.destructiveText,
                            fontSize = YTokens.TextBody
                        )
                        YAccentButton(
                            text = "Retry feed",
                            onClick = { controller.loadYouTubeFeed(ui.ytFeedCategory, forceRefresh = true) }
                        )
                    }
                }
            } else {
                items(ui.ytFeedItems, key = { it.url }) { entry ->
                    val metaParts = buildList {
                        if (entry.isLive) add("LIVE")
                        if (entry.channel.isNotBlank()) add(entry.channel)
                        val v = formatCompactViews(entry.viewCount)
                        if (v.isNotEmpty() && !entry.isLive) add(v)
                        if (!entry.isLive && entry.durationSec > 0L) add(formatDurationSec(entry.durationSec))
                    }.joinToString(" · ").ifBlank { "YouTube" }

                    val queueItem = controller.queueItemForFeedEntry(entry)

                    YFlatListRow(
                        title = entry.title,
                        subtitle = metaParts,
                        leading = {
                            YProgressThumbnail(
                                sourceUrl = entry.url,
                                thumbUrl = entry.thumbUrl,
                                isLive = entry.isLive,
                                cornerRadius = YTokens.RadiusChip,
                                modifier = Modifier.width(112.dp)
                            )
                        },
                        trailing = {
                            YGhostChip(
                                label = "+",
                                onClick = { controller.setPlaylistPickerFor(queueItem) },
                                modifier = Modifier.defaultMinSize(minWidth = YTokens.TouchTargetMin)
                            )
                        },
                        onClick = { controller.playYouTubeFeedEntry(entry, ui.ytFeedItems) }
                    )
                }
                item("feed_bottom_space") {
                    Spacer(Modifier.height(YTokens.Space8))
                }
            }
        }
    }
}
