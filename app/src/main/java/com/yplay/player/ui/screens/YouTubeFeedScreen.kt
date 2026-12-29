package com.yplay.player.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yplay.player.data.CookieStore
import com.yplay.player.data.YPlaySettings
import com.yplay.player.extract.YtFeedCategory
import com.yplay.player.ui.components.PlaylistSourceBadgeIcon
import com.yplay.player.ui.components.PlaylistSourceKind
import com.yplay.player.ui.components.WebLoginCookieDialog
import com.yplay.player.ui.components.YAccentButton
import com.yplay.player.ui.components.YGhostChip
import com.yplay.player.ui.components.YProgressThumbnail
import com.yplay.player.ui.components.YUnderlineTabs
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
    modifier: Modifier = Modifier,
    searchExpanded: Boolean = false,
    onCloseSearch: () -> Unit = {}
) {
    val p = LocalYPlayPalette.current
    val region = settings.effectiveCountryCode()
    val searchingYt = ui.discoverQuery.isNotBlank()
    val cookieStatuses by controller.cookieStatuses.collectAsState()
    val ytCookieStatus = cookieStatuses.firstOrNull { it.siteKey == "youtube" }
    val ytSignedIn = ytCookieStatus?.isSignedIn == true
    val ytSpec = remember { CookieStore.SUPPORTED_SITES.firstOrNull { it.key == "youtube" } }
    var showYtLoginDialog by remember { mutableStateOf(false) }
    var showYtAccountDialog by remember { mutableStateOf(false) }
    var localSearchOpen by remember { mutableStateOf(searchExpanded) }
    val isSearchVisible = searchExpanded || localSearchOpen || searchingYt

    Column(modifier = modifier.fillMaxSize()) {
        com.yplay.player.ui.components.YScreenHeader(
            title = "YouTube",
            onBack = { controller.handleBackPressed() },
            trailing = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (ytSpec != null) {
                        Row(
                            modifier = Modifier
                                .defaultMinSize(minHeight = 38.dp)
                                .clip(CircleShape)
                                .background(if (ytSignedIn) p.success.copy(alpha = 0.14f) else p.surfaceSolid)
                                .border(
                                    1.dp,
                                    if (ytSignedIn) p.success.copy(alpha = 0.45f) else p.border,
                                    CircleShape
                                )
                                .clickable {
                                    if (ytSignedIn) showYtAccountDialog = true else showYtLoginDialog = true
                                }
                                .padding(horizontal = 11.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(if (ytSignedIn) p.success else p.accent)
                            )
                            Text(
                                text = if (ytSignedIn) "Signed in" else "Sign in",
                                color = if (ytSignedIn) p.success else p.textPrimary,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(p.surfaceSolid)
                            .border(1.dp, p.border, CircleShape)
                            .clickable {
                                if (isSearchVisible) {
                                    controller.updateDiscoverQuery("", immediate = true)
                                    localSearchOpen = false
                                    onCloseSearch()
                                } else {
                                    localSearchOpen = true
                                }
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        com.yplay.player.ui.icons.SearchCloseIcon(
                            isCloseMode = isSearchVisible,
                            tint = p.textPrimary,
                            onClick = {
                                if (isSearchVisible) {
                                    controller.updateDiscoverQuery("", immediate = true)
                                    localSearchOpen = false
                                    onCloseSearch()
                                } else {
                                    localSearchOpen = true
                                }
                            }
                        )
                    }
                }
            }
        )

        if (isSearchVisible) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = YTokens.Space16, vertical = 8.dp)
                    .defaultMinSize(minHeight = 44.dp)
                    .clip(androidx.compose.foundation.shape.CircleShape)
                    .background(p.input)
                    .border(1.dp, p.border, androidx.compose.foundation.shape.CircleShape)
                    .padding(start = 16.dp, end = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(modifier = Modifier.weight(1f)) {
                    if (ui.discoverQuery.isEmpty()) {
                        Text(
                            text = "Search YouTube videos",
                            color = p.textMuted,
                            fontSize = 13.5.sp,
                            maxLines = 1
                        )
                    }
                    androidx.compose.foundation.text.BasicTextField(
                        value = ui.discoverQuery,
                        onValueChange = { controller.updateDiscoverQuery(it, immediate = false) },
                        singleLine = true,
                        textStyle = androidx.compose.material3.MaterialTheme.typography.bodyMedium.copy(
                            color = p.textPrimary,
                            fontSize = 13.5.sp
                        ),
                        cursorBrush = androidx.compose.ui.graphics.SolidColor(p.accent),
                        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                            imeAction = androidx.compose.ui.text.input.ImeAction.Search
                        ),
                        keyboardActions = androidx.compose.foundation.text.KeyboardActions(
                            onSearch = { controller.updateDiscoverQuery(ui.discoverQuery, immediate = true) }
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                com.yplay.player.ui.icons.SearchCloseIcon(
                    isCloseMode = true,
                    tint = p.textSecondary,
                    onClick = {
                        controller.updateDiscoverQuery("", immediate = true)
                        localSearchOpen = false
                        onCloseSearch()
                    }
                )
            }
        }

        PullToRefreshBox(
            isRefreshing = ui.ytFeedLoading && ui.ytFeedItems.isNotEmpty(),
            onRefresh = { controller.loadYouTubeFeed(ui.ytFeedCategory, forceRefresh = true) },
            modifier = Modifier.fillMaxWidth().weight(1f)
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
                if (searchingYt) {
                if (ui.discoverLoading) {
                    item("yt_search_loading") {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            androidx.compose.material3.CircularProgressIndicator(
                                color = p.accent,
                                modifier = Modifier.width(24.dp).height(24.dp),
                                strokeWidth = 2.dp
                            )
                            Spacer(Modifier.width(10.dp))
                            Text("Searching YouTube...", color = p.textSecondary, fontSize = 13.sp)
                        }
                    }
                } else if (ui.discoverResults.isEmpty()) {
                    item("yt_search_empty") {
                        Text(
                            text = ui.discoverError.ifBlank { "No videos found for \"${ui.discoverQuery.trim()}\"." },
                            color = if (ui.discoverError.isNotBlank()) p.destructiveText else p.textSecondary,
                            fontSize = 13.sp,
                            modifier = Modifier.padding(vertical = 16.dp)
                        )
                    }
                } else {
                    items(ui.discoverResults, key = { "yts_${it.url}" }) { entry ->
                        val meta = buildList {
                            if (entry.isLive) add("LIVE")
                            if (entry.channel.isNotBlank()) add(entry.channel)
                            val v = formatCompactViews(entry.viewCount)
                            if (v.isNotEmpty() && !entry.isLive) add(v)
                        }.joinToString(" · ").ifBlank { "YouTube" }
                        val qItem = controller.queueItemForFeedEntry(entry)
                        com.yplay.player.ui.components.YSimpleCard(
                            cornerRadius = com.yplay.player.ui.theme.YTokens.RadiusCardSm,
                            contentPadding = PaddingValues(10.dp),
                            onClick = { controller.playYouTubeFeedEntry(entry, ui.discoverResults) }
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                YProgressThumbnail(
                                    sourceUrl = entry.url,
                                    thumbUrl = entry.thumbUrl,
                                    isLive = entry.isLive,
                                    cornerRadius = com.yplay.player.ui.theme.YTokens.RadiusChip,
                                    modifier = Modifier.width(108.dp)
                                )
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(entry.title, color = p.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 2)
                                    Text(meta, color = p.textSecondary, fontSize = 11.sp, maxLines = 1)
                                }
                                YGhostChip(
                                    label = "+",
                                    onClick = { controller.setPlaylistPickerFor(qItem) },
                                    modifier = Modifier.defaultMinSize(minWidth = YTokens.TouchTargetMin)
                                )
                            }
                        }
                    }
                }
            } else {
            item("feed_controls") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (ui.ytFeedCategory == YtFeedCategory.FOR_YOU) "Personalized on-device" else "${ui.ytFeedCategory.label} · $region",
                        color = p.textSecondary,
                        fontSize = YTokens.TextCaption,
                        fontWeight = FontWeight.Medium
                    )
                    YGhostChip(
                        label = "Region: $region",
                        onClick = { controller.openSettingsSubPage(SettingsSubPage.LANGUAGE) }
                    )
                }
            }

            item("feed_categories") {
                val cats = YtFeedCategory.entries
                YUnderlineTabs(
                    options = cats.map { it.label },
                    selectedIndex = cats.indexOf(ui.ytFeedCategory).coerceAtLeast(0),
                    onSelect = { idx -> controller.loadYouTubeFeed(cats[idx], forceRefresh = false) }
                )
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
                    }.joinToString(" · ").ifBlank { "YouTube" }

                    val queueItem = controller.queueItemForFeedEntry(entry)

                    com.yplay.player.ui.components.YSimpleCard(
                        cornerRadius = com.yplay.player.ui.theme.YTokens.RadiusCardSm,
                        contentPadding = PaddingValues(10.dp),
                        onClick = { controller.playYouTubeFeedEntry(entry, ui.ytFeedItems) }
                    ) {
                        Box(modifier = Modifier.fillMaxWidth()) {
                            YProgressThumbnail(
                                sourceUrl = entry.url,
                                thumbUrl = entry.thumbUrl,
                                isLive = entry.isLive,
                                cornerRadius = com.yplay.player.ui.theme.YTokens.RadiusInner,
                                modifier = Modifier.fillMaxWidth().aspectRatio(16f / 9f)
                            )
                            Box(
                                modifier = Modifier
                                    .align(Alignment.BottomEnd)
                                    .padding(8.dp)
                                    .clip(androidx.compose.foundation.shape.CircleShape)
                                    .background(if (entry.isLive) p.accent else androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.70f))
                                    .padding(horizontal = 8.dp, vertical = 3.dp)
                            ) {
                                Text(
                                    text = if (entry.isLive) "LIVE" else formatDurationSec(entry.durationSec),
                                    color = androidx.compose.ui.graphics.Color.White,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.ExtraBold
                                )
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = entry.title,
                                    color = p.textPrimary,
                                    fontSize = 13.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 2
                                )
                                Text(
                                    text = metaParts,
                                    color = p.textSecondary,
                                    fontSize = 11.sp,
                                    maxLines = 1
                                )
                            }
                            YGhostChip(
                                label = "+",
                                onClick = { controller.setPlaylistPickerFor(queueItem) },
                                modifier = Modifier.defaultMinSize(minWidth = YTokens.TouchTargetMin)
                            )
                        }
                    }
                }
                item("feed_bottom_space") {
                    Spacer(Modifier.height(YTokens.Space8))
                }
            }
            }
        }
    }
    }

    if (showYtLoginDialog && ytSpec != null) {
        WebLoginCookieDialog(
            site = ytSpec,
            onSaveCookies = {
                val ok = controller.cookieStore.importFromWebView(ytSpec.key)
                if (ok) {
                    controller.settingsStore.update { it.copy(allowOptionalSiteCookies = true) }
                    controller.showToast("YouTube cookies saved")
                    controller.loadYouTubeFeed(ui.ytFeedCategory, forceRefresh = true)
                } else {
                    controller.showToast("No YouTube cookies found yet")
                }
                showYtLoginDialog = false
            },
            onDismiss = { showYtLoginDialog = false }
        )
    }

    if (showYtAccountDialog && ytSpec != null) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { showYtAccountDialog = false },
            containerColor = p.surfaceSolid,
            titleContentColor = p.textPrimary,
            textContentColor = p.textSecondary,
            title = { Text("YouTube Cookie Session", fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    "Your YouTube session cookies are saved locally so AUNIX can fetch your feed and resolve restricted streams. Separate from your AUNIX account."
                )
            },
            confirmButton = {
                androidx.compose.material3.TextButton(
                    onClick = {
                        showYtAccountDialog = false
                        showYtLoginDialog = true
                    }
                ) {
                    Text("Re-sign in", color = p.accentText, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                androidx.compose.material3.TextButton(
                    onClick = {
                        controller.cookieStore.clearSite(ytSpec.key)
                        showYtAccountDialog = false
                        controller.showToast("Signed out of YouTube")
                        controller.loadYouTubeFeed(ui.ytFeedCategory, forceRefresh = true)
                    }
                ) {
                    Text("Sign out", color = p.destructiveText)
                }
            }
        )
    }
}
