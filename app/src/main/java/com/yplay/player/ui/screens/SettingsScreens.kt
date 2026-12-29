package com.yplay.player.ui.screens

import com.yplay.player.ui.components.YSelectOptionList
import android.annotation.SuppressLint
import android.webkit.CookieManager
import android.webkit.WebView
import android.webkit.WebViewClient
import android.os.Build
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.yplay.player.BuildConfig
import com.yplay.player.data.CookieStore
import com.yplay.player.data.DiagnosticEntry
import com.yplay.player.data.ExtensionRepoRecord
import com.yplay.player.data.SiteCookieStatus
import com.yplay.player.data.XiTrueSummary
import com.yplay.player.data.YPlaySettings
import com.yplay.player.extractor.YPlayDnsCatalog
import com.yplay.player.ui.components.DnsSelectorBlock
import com.yplay.player.ui.components.YFlatListRow
import com.yplay.player.ui.components.YGhostChip
import com.yplay.player.ui.components.YHairlineSlider
import com.yplay.player.ui.components.YProfileAvatarBadge
import com.yplay.player.ui.icons.PlayTriangleIcon
import com.yplay.player.ui.theme.YTokens
import org.json.JSONArray
import com.yplay.player.playback.NativePlaybackStatus
import com.yplay.player.ui.components.ServerBackendSelectorBlock
import com.yplay.player.ui.components.WebLoginCookieDialog
import com.yplay.player.ui.components.YAccentButton
import com.yplay.player.ui.components.YDivider
import com.yplay.player.ui.components.YMatteCard
import com.yplay.player.ui.components.YPlayTenBandEqPanel
import com.yplay.player.ui.components.YSecondaryPill
import com.yplay.player.ui.components.YSectionLabel
import com.yplay.player.ui.components.YSegmentedPills
import com.yplay.player.ui.components.YSettingsNavRow
import com.yplay.player.ui.components.YToggleRow
import com.yplay.player.ui.icons.ChevronIcon
import com.yplay.player.ui.icons.EqualizerIcon
import com.yplay.player.ui.icons.SearchCloseIcon
import com.yplay.player.ui.state.NativeUiState
import com.yplay.player.ui.state.SettingsSubPage
import com.yplay.player.ui.state.SubScreen
import com.yplay.player.ui.state.YPlayController
import com.yplay.player.ui.theme.LocalYPlayPalette
import com.yplay.player.update.UpdatePackageChoice
import com.yplay.player.update.UpdateState
import kotlin.math.roundToInt

@Composable
fun SettingsScreen(
    ui: NativeUiState,
    settings: YPlaySettings,
    cookieStatuses: List<SiteCookieStatus>,
    updateState: UpdateState,
    playbackStatus: NativePlaybackStatus,
    lastBackupMs: Long,
    xithruSummary: XiTrueSummary,
    diagnostics: List<DiagnosticEntry>,
    controller: YPlayController,
    bottomPadding: PaddingValues,
    modifier: Modifier = Modifier
) {
    if (ui.settingsSubPage != SettingsSubPage.ROOT) {
        SettingsSubPageHost(
            sub = ui.settingsSubPage,
            ui = ui,
            settings = settings,
            cookieStatuses = cookieStatuses,
            snap = playbackStatus,
            lastBackupMs = lastBackupMs,
            xithruSummary = xithruSummary,
            diagnostics = diagnostics,
            controller = controller,
            bottomPadding = bottomPadding,
            modifier = modifier
        )
        return
    }

    val p = LocalYPlayPalette.current
    var query by rememberSaveable { mutableStateOf("") }
    var searchExpanded by rememberSaveable { mutableStateOf(false) }

    val q = query.trim().lowercase()
    val activeDnsName = YPlayDnsCatalog.infoFor(settings.dnsMode, settings.customDnsHost).displayName

    val rowKeywords = mapOf(
        SettingsSubPage.APPEARANCE to "appearance theme dark light mono display size scale",
        SettingsSubPage.STREAMING to "streaming quality resolution codec server backend",
        SettingsSubPage.NETWORK to "performance network dns adguard cloudflare quad9 speed cache buffer ram",
        SettingsSubPage.AUDIO to "audio equalizer eq bass preamp crossfade",
        SettingsSubPage.GESTURES to "gestures safe margins swipe brightness volume",
        SettingsSubPage.SUBTITLES to "subtitles captions cc lrc lyrics",
        SettingsSubPage.SOURCES to "sources extractors sites extensions repo",
        SettingsSubPage.DOWNLOADS to "downloads mp4 mp3 opus m4a folder",
        SettingsSubPage.NOTIFICATIONS to "notifications media controls",
        SettingsSubPage.LANGUAGE to "language region country youtube feed",
        SettingsSubPage.PRIVACY to "privacy incognito history",
        SettingsSubPage.BACKUP to "backup restore export import",
        SettingsSubPage.LOGIN to "login cookies sign in auth youtube",
        SettingsSubPage.DOCS to "help bug report guide ig code crash docs",
        SettingsSubPage.DEVELOPER to "about developer diagnostics timings update beta package version"
    )
    val rootListState = rememberLazyListState()
    val isMono = p.accent == Color.White

    LazyColumn(
        state = rootListState,
        modifier = modifier
            .fillMaxSize()
            .testTag("settingsLazyList"),
        contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = 8.dp,
            bottom = bottomPadding.calculateBottomPadding() + 24.dp
        ),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Header: Settings (28sp) + 48dp circular Search button (Settings.html)
        item("settings_header") {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Settings",
                        color = p.textPrimary,
                        fontFamily = com.yplay.player.ui.theme.AunixDisplayFont,
                        fontSize = 28.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(p.surfaceSolid)
                            .border(1.dp, p.border, CircleShape)
                            .clickable {
                                searchExpanded = !searchExpanded
                                if (!searchExpanded) query = ""
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        androidx.compose.material3.Icon(
                            painter = androidx.compose.ui.res.painterResource(
                                if (searchExpanded) com.yplay.player.R.drawable.yp_close
                                else com.yplay.player.R.drawable.yp_search
                            ),
                            contentDescription = if (searchExpanded) "Close search" else "Search settings",
                            tint = p.textPrimary,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
                AnimatedVisibility(visible = searchExpanded || q.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .clip(CircleShape)
                            .background(p.surfaceSolid)
                            .border(1.dp, p.navBorder, CircleShape)
                            .padding(horizontal = 18.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(modifier = Modifier.weight(1f)) {
                            if (query.isEmpty()) {
                                Text("Search settings", color = p.textMuted, fontSize = 15.sp)
                            }
                            BasicTextField(
                                value = query,
                                onValueChange = { query = it },
                                singleLine = true,
                                textStyle = MaterialTheme.typography.bodyMedium.copy(color = p.textPrimary),
                                cursorBrush = SolidColor(p.accent),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        if (query.isNotEmpty()) {
                            SearchCloseIcon(
                                isCloseMode = true,
                                tint = p.textSecondary,
                                onClick = { query = "" }
                            )
                        }
                    }
                }
            }
        }

        // Group 1: Accounts & management (§6)
        val showAccountRow = q.isEmpty() || "aunix account profile avatar handle ${settings.xitrueDisplayName.lowercase()}".contains(q)
        val showPrivacyRow = q.isEmpty() || rowKeywords[SettingsSubPage.PRIVACY].orEmpty().contains(q)
        val showBackupRow = q.isEmpty() || rowKeywords[SettingsSubPage.BACKUP].orEmpty().contains(q)
        if (showAccountRow || showPrivacyRow || showBackupRow) {
            item("grp_accounts_label") {
                Text(
                    text = "Accounts & management",
                    color = p.textSecondary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(start = 8.dp)
                )
            }
            item("grp_accounts_card") {
                val ytCount = cookieStatuses.count { it.isSignedIn }
                val handle = settings.profileHandle.trim().removePrefix("@")
                var idx = 0
                com.yplay.player.ui.components.YMenuGroupCard {
                    if (showAccountRow) {
                        com.yplay.player.ui.components.YMenuRow(
                            title = settings.xitrueDisplayName.ifBlank { "AUNIX" },
                            subtitle = buildString {
                                if (handle.isNotBlank()) append("@$handle · ")
                                append("${xithruSummary.rank.displayName} · Tier ${xithruSummary.rank.ordinal + 1}")
                            },
                            badgeBg = p.goldSoft,
                            badgeContent = {
                                YProfileAvatarBadge(
                                    displayName = settings.xitrueDisplayName,
                                    avatarPath = settings.profileAvatarPath,
                                    size = 40.dp
                                )
                            },
                            showTopDivider = idx++ > 0,
                            onClick = { controller.openSubScreen(SubScreen.PROFILE) }
                        )
                    }
                    if (showPrivacyRow) {
                        com.yplay.player.ui.components.YMenuRow(
                            title = "Privacy",
                            subtitle = if (settings.incognitoMode) "Incognito active" else "On-device history",
                            badgeBg = if (isMono) p.pill else Color(0xFF172138),
                            badgeContent = {
                                androidx.compose.material3.Icon(
                                    painter = androidx.compose.ui.res.painterResource(com.yplay.player.R.drawable.yp_set_privacy),
                                    contentDescription = null,
                                    tint = if (isMono) Color.White else p.info,
                                    modifier = Modifier.size(22.dp)
                                )
                            },
                            showTopDivider = idx++ > 0,
                            onClick = { controller.openSettingsSubPage(SettingsSubPage.PRIVACY) }
                        )
                    }
                    if (showBackupRow) {
                        com.yplay.player.ui.components.YMenuRow(
                            title = "Backup & Restore",
                            subtitle = if (lastBackupMs > 0L) "Backup saved" else ".zip & JSON export & import",
                            badgeBg = if (isMono) p.pill else Color(0xFF172138),
                            badgeContent = {
                                androidx.compose.material3.Icon(
                                    painter = androidx.compose.ui.res.painterResource(com.yplay.player.R.drawable.yp_set_backup),
                                    contentDescription = null,
                                    tint = if (isMono) Color.White else p.info,
                                    modifier = Modifier.size(22.dp)
                                )
                            },
                            showTopDivider = idx++ > 0,
                            onClick = { controller.openSettingsSubPage(SettingsSubPage.BACKUP) }
                        )
                    }
                }
            }
        }

        // Group 2: Playback & look (§6)
        val playbackItems = listOf(
            Triple(SettingsSubPage.APPEARANCE, "Appearance", com.yplay.player.R.drawable.yp_set_appearance),
            Triple(SettingsSubPage.STREAMING, "Streaming and quality", com.yplay.player.R.drawable.yp_set_streaming),
            Triple(SettingsSubPage.NETWORK, "Performance", com.yplay.player.R.drawable.yp_set_speed_cache),
            Triple(SettingsSubPage.AUDIO, "Audio and EQ", com.yplay.player.R.drawable.yp_set_audio_eq),
            Triple(SettingsSubPage.GESTURES, "Gestures", com.yplay.player.R.drawable.yp_set_gestures),
            Triple(SettingsSubPage.SUBTITLES, "Subtitles and lyrics", com.yplay.player.R.drawable.yp_set_subtitles)
        ).filter { (page, label, _) ->
            q.isEmpty() || label.lowercase().contains(q) || rowKeywords[page].orEmpty().contains(q)
        }
        if (playbackItems.isNotEmpty()) {
            item("grp_playback_label") {
                Text(
                    text = "Playback & look",
                    color = p.textSecondary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(start = 8.dp)
                )
            }
            item("grp_playback_card") {
                com.yplay.player.ui.components.YMenuGroupCard {
                    playbackItems.forEachIndexed { idx, (page, label, iconRes) ->
                        val isAppearance = page == SettingsSubPage.APPEARANCE
                        val tint = when {
                            isMono -> Color.White
                            isAppearance -> p.gold
                            else -> p.success
                        }
                        val bg = when {
                            isMono -> p.pill
                            isAppearance -> Color(0xFF32241B)
                            else -> Color(0xFF14271B)
                        }
                        val sub = when (page) {
                            SettingsSubPage.APPEARANCE -> "${settings.themeMode.replaceFirstChar { it.uppercase() }} · ${YTokens.presetDisplayLabel(settings.uiScalePreset)}"
                            SettingsSubPage.NETWORK -> "$activeDnsName · ${ui.nativeCacheBytes / (1024 * 1024)} MB"
                            else -> null
                        }
                        com.yplay.player.ui.components.YMenuRow(
                            title = label,
                            subtitle = sub,
                            badgeBg = bg,
                            badgeContent = {
                                androidx.compose.material3.Icon(
                                    painter = androidx.compose.ui.res.painterResource(iconRes),
                                    contentDescription = null,
                                    tint = tint,
                                    modifier = Modifier.size(22.dp)
                                )
                            },
                            showTopDivider = idx > 0,
                            onClick = { controller.openSettingsSubPage(page) }
                        )
                    }
                }
            }
        }

        // Group 3: App (§6)
        val appItems = listOf(
            Triple(SettingsSubPage.DOWNLOADS, "Downloads", com.yplay.player.R.drawable.yp_set_downloads),
            Triple(SettingsSubPage.NOTIFICATIONS, "Notifications", com.yplay.player.R.drawable.yp_set_notifications),
            Triple(SettingsSubPage.LANGUAGE, "Language & Region", com.yplay.player.R.drawable.yp_set_language)
        ).filter { (page, label, _) ->
            q.isEmpty() || label.lowercase().contains(q) || rowKeywords[page].orEmpty().contains(q)
        }
        if (appItems.isNotEmpty()) {
            item("grp_app_label") {
                Text(
                    text = "App",
                    color = p.textSecondary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(start = 8.dp)
                )
            }
            item("grp_app_card") {
                com.yplay.player.ui.components.YMenuGroupCard {
                    appItems.forEachIndexed { idx, (page, label, iconRes) ->
                        val sub = when (page) {
                            SettingsSubPage.SOURCES -> "${settings.enabledSitesCount()} enabled"
                            SettingsSubPage.DOWNLOADS -> settings.downloadFormat.uppercase()
                            SettingsSubPage.LANGUAGE -> settings.effectiveCountryCode()
                            else -> null
                        }
                        com.yplay.player.ui.components.YMenuRow(
                            title = label,
                            subtitle = sub,
                            badgeBg = if (isMono) p.pill else Color(0xFF172138),
                            badgeContent = {
                                androidx.compose.material3.Icon(
                                    painter = androidx.compose.ui.res.painterResource(iconRes),
                                    contentDescription = null,
                                    tint = if (isMono) Color.White else p.info,
                                    modifier = Modifier.size(22.dp)
                                )
                            },
                            showTopDivider = idx > 0,
                            onClick = { controller.openSettingsSubPage(page) }
                        )
                    }
                }
            }
        }

        // Group 4: Support (§6)
        val showHelp = q.isEmpty() || rowKeywords[SettingsSubPage.DOCS].orEmpty().contains(q)
        val showAbout = q.isEmpty() || rowKeywords[SettingsSubPage.DEVELOPER].orEmpty().contains(q)
        if (showHelp || showAbout) {
            item("grp_support_label") {
                Text(
                    text = "Support",
                    color = p.textSecondary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(start = 8.dp)
                )
            }
            item("grp_support_card") {
                var idx = 0
                val issueLabel = when (val n = diagnostics.size) {
                    0 -> "No issues recorded"
                    1 -> "1 issue to report"
                    else -> "$n issues to report"
                }
                com.yplay.player.ui.components.YMenuGroupCard {
                    if (showHelp) {
                        com.yplay.player.ui.components.YMenuRow(
                            title = "Help & Reports",
                            subtitle = issueLabel,
                            badgeBg = if (isMono) p.pill else Color(0xFF172138),
                            badgeContent = {
                                androidx.compose.material3.Icon(
                                    painter = androidx.compose.ui.res.painterResource(com.yplay.player.R.drawable.yp_set_help),
                                    contentDescription = null,
                                    tint = if (isMono) Color.White else p.info,
                                    modifier = Modifier.size(22.dp)
                                )
                            },
                            showTopDivider = idx++ > 0,
                            onClick = { controller.openSubScreen(SubScreen.HELP_REPORTS) }
                        )
                    }
                    if (showAbout) {
                        com.yplay.player.ui.components.YMenuRow(
                            title = "About and diagnostics",
                            subtitle = "v${BuildConfig.VERSION_NAME} · Build ${BuildConfig.VERSION_CODE}",
                            badgeBg = if (isMono) p.pill else Color(0xFF172138),
                            badgeContent = {
                                androidx.compose.material3.Icon(
                                    painter = androidx.compose.ui.res.painterResource(com.yplay.player.R.drawable.yp_set_developer),
                                    contentDescription = null,
                                    tint = if (isMono) Color.White else p.info,
                                    modifier = Modifier.size(22.dp)
                                )
                            },
                            showTopDivider = idx++ > 0,
                            onClick = { controller.openSettingsSubPage(SettingsSubPage.DEVELOPER) }
                        )
                    }
                }
            }
        }
    }

    if (ui.showAboutDialog) {
        AboutAndHelpDialog(
            controller = controller,
            onDismiss = { controller.setShowAboutDialog(false) }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SettingsSubPageHost(
    sub: SettingsSubPage,
    ui: NativeUiState,
    settings: YPlaySettings,
    cookieStatuses: List<SiteCookieStatus>,
    snap: NativePlaybackStatus,
    lastBackupMs: Long,
    xithruSummary: XiTrueSummary,
    diagnostics: List<DiagnosticEntry>,
    controller: YPlayController,
    bottomPadding: PaddingValues,
    modifier: Modifier = Modifier
) {
    val p = LocalYPlayPalette.current
    @Suppress("DEPRECATION")
    val clipboard = LocalClipboardManager.current

    val subListState = rememberLazyListState()

    LazyColumn(
        state = subListState,
        modifier = modifier
            .fillMaxSize()
            .testTag("settingsLazyList"),
        contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = 8.dp,
            bottom = bottomPadding.calculateBottomPadding() + 24.dp
        ),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        item("sub_body") {
            when (sub) {
                SettingsSubPage.NETWORK -> {
                    val activeInfo = YPlayDnsCatalog.infoFor(settings.dnsMode, settings.customDnsHost)
                    var perfTab by rememberSaveable { mutableStateOf("dns") }
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        YSegmentedPills(
                            options = listOf("dns" to "Network & DNS", "cache" to "Speed & Cache"),
                            selectedKey = perfTab,
                            onSelect = { perfTab = it }
                        )
                        if (perfTab == "dns") {
                            YMatteCard(cornerRadius = 24.dp) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    YSectionLabel("Private DNS")
                                    Text(
                                        text = activeInfo.displayName,
                                        color = p.accentText,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                                Text(
                                    text = "Choose your encrypted DNS provider or type a custom hostname (e.g. ${YPlayDnsCatalog.CUSTOM_PLACEHOLDER}). Enforced across streams, downloads, and sniffing.",
                                    color = p.textSecondary,
                                    style = MaterialTheme.typography.bodyMedium
                                )
                                Spacer(Modifier.height(10.dp))
                                DnsSelectorBlock(
                                    selectedDnsMode = settings.dnsMode,
                                    customDnsHost = settings.customDnsHost,
                                    onSelectDns = { mode ->
                                        controller.settingsStore.update { it.copy(dnsMode = mode) }
                                        controller.showToast("DNS switched to ${YPlayDnsCatalog.infoFor(mode, settings.customDnsHost).displayName}")
                                    },
                                    onUpdateCustomDnsHost = { host ->
                                        controller.settingsStore.update { it.copy(customDnsHost = host) }
                                    }
                                )
                            }
                            YMatteCard(cornerRadius = 24.dp) {
                                YSectionLabel("Mobile data & routing")
                                YToggleRow(
                                    title = "Data saver on mobile",
                                    subtitle = "Cap cellular streams to 480p",
                                    checked = settings.dataSaverMax480p,
                                    onCheckedChange = { c -> controller.settingsStore.update { it.copy(dataSaverMax480p = c) } }
                                )
                                YToggleRow(
                                    title = "Audio only on mobile data",
                                    checked = settings.audioOnlyOnMobileData,
                                    onCheckedChange = { c -> controller.settingsStore.update { it.copy(audioOnlyOnMobileData = c) } }
                                )
                                YDivider()
                                YSettingsNavRow(
                                    title = "Extractor & stream server",
                                    valueBadge = settings.serverMode.replaceFirstChar { it.uppercase() },
                                    onClick = { controller.openSettingsSubPage(SettingsSubPage.STREAMING) }
                                )
                            }
                        } else {
                            YMatteCard(cornerRadius = 24.dp) {
                                YSectionLabel("Pre-resolve next items in queue")
                                YSegmentedPills(
                                    options = listOf("0" to "Off", "1" to "1", "2" to "2", "3" to "3"),
                                    selectedKey = settings.preResolveCount.toString(),
                                    onSelect = { v -> controller.settingsStore.update { it.copy(preResolveCount = v.toInt()) } }
                                )
                                YToggleRow(
                                    title = "Pre-resolve on Wi-Fi only",
                                    checked = settings.preResolveWifiOnly,
                                    onCheckedChange = { c -> controller.settingsStore.update { it.copy(preResolveWifiOnly = c) } }
                                )
                                YToggleRow(
                                    title = "Keep standby warm ExoPlayer",
                                    subtitle = "Eliminates player startup lag on Up Next transitions",
                                    checked = settings.warmPlayerEnabled,
                                    onCheckedChange = { c -> controller.settingsStore.update { it.copy(warmPlayerEnabled = c) } }
                                )
                                YDivider()
                                Text(
                                    text = "Media disk cache: ${ui.nativeCacheBytes / (1024 * 1024)} MB · Stream cache: ${ui.streamCacheEntries} links",
                                    color = p.textPrimary,
                                    style = MaterialTheme.typography.bodyMedium
                                )
                                Spacer(Modifier.height(10.dp))
                                YSecondaryPill(text = "Clear all caches", destructive = true, onClick = { controller.clearAllCaches() })
                            }
                        }
                    }
                }

                SettingsSubPage.APPEARANCE -> {
                    YMatteCard {
                        YSectionLabel("Theme")
                        YSelectOptionList(
                            options = listOf(
                                "dark" to "Dark",
                                "light" to "Light",
                                "mono" to "Monochrome (B&W)",
                                "system" to "System"
                            ),
                            selectedKey = settings.themeMode,
                            onSelect = { controller.setThemeMode(it) }
                        )
                        Spacer(Modifier.height(12.dp))
                        YSectionLabel("Accent color")
                        val accents = listOf(
                            "#E50924" to "Crimson",
                            "#2FB882" to "Emerald",
                            "#2563EB" to "Ocean",
                            "#D97706" to "Amber",
                            "#7C3AED" to "Plum",
                            "#E11D48" to "Rose"
                        )
                        YSelectOptionList(
                            options = accents,
                            selectedKey = accents.firstOrNull { (hex, _) -> settings.accentHex.equals(hex, true) }?.first ?: "#E50924",
                            onSelect = { hex -> controller.settingsStore.update { it.copy(accentHex = hex) } }
                        )
                        Spacer(Modifier.height(12.dp))
                        YSectionLabel("Display size")
                        YSelectOptionList(
                            options = listOf(
                                "v_small" to "Very Small",
                                "small" to "Small",
                                "default" to "Default",
                                "large" to "Large"
                            ),
                            selectedKey = settings.uiScalePreset,
                            onSelect = { preset -> controller.settingsStore.update { it.copy(uiScalePreset = preset) } }
                        )
                        Spacer(Modifier.height(12.dp))
                        YSectionLabel("Motion & performance")
                        YSelectOptionList(
                            options = listOf("smooth" to "Smooth", "snappy" to "Snappy", "off" to "Off"),
                            selectedKey = settings.motionMode,
                            onSelect = { m -> controller.settingsStore.update { it.copy(motionMode = m) } }
                        )
                        Spacer(Modifier.height(10.dp))
                        YSectionLabel("CPU / Thermal profile")
                        YSelectOptionList(
                            options = listOf("auto" to "Auto", "balanced" to "Balanced", "lite" to "Lite"),
                            selectedKey = settings.perfMode,
                            onSelect = { m -> controller.settingsStore.update { it.copy(perfMode = m) } }
                        )
                        Spacer(Modifier.height(8.dp))
                        YToggleRow(
                            title = "Tactile haptic feedback",
                            subtitle = "Gentle ticks on scrubber detents, pills, switches & 2x hold",
                            checked = settings.hapticFeedback,
                            onCheckedChange = { c -> controller.settingsStore.update { it.copy(hapticFeedback = c) } }
                        )
                        YToggleRow(
                            title = "Low-RAM buffer mode",
                            subtitle = "Bounds player segment cache on memory-constrained devices",
                            checked = settings.lowRamBuffer,
                            onCheckedChange = { c -> controller.settingsStore.update { it.copy(lowRamBuffer = c) } }
                        )
                    }
                }

                SettingsSubPage.STREAMING -> {
                    YMatteCard {
                        YSectionLabel("Default quality")
                        YSelectOptionList(
                            options = listOf("auto" to "Auto", "2160" to "4K (2160p)", "1080" to "1080p", "720" to "720p", "480" to "480p", "audio" to "Audio only"),
                            selectedKey = settings.defaultQuality,
                            onSelect = { q -> controller.settingsStore.update { it.copy(defaultQuality = q) } }
                        )
                        Spacer(Modifier.height(10.dp))
                        YSectionLabel("Preferred video codec")
                        YSelectOptionList(
                            options = listOf("auto" to "Auto", "vp9" to "VP9", "av1" to "AV1", "h264" to "H.264"),
                            selectedKey = settings.preferredCodec,
                            onSelect = { c -> controller.settingsStore.update { it.copy(preferredCodec = c) } }
                        )
                        YToggleRow(
                            title = "Prefer 60 fps streams",
                            checked = settings.prefer60fps,
                            onCheckedChange = { c -> controller.settingsStore.update { it.copy(prefer60fps = c) } }
                        )
                        YSectionLabel("Server backend")
                        ServerBackendSelectorBlock(
                            settings = settings,
                            onSelectMode = { m -> controller.settingsStore.update { it.copy(serverMode = m) } },
                            onUpdateUrl = { u -> controller.settingsStore.update { it.copy(customServerUrl = u) } }
                        )
                        YDivider()
                        YSettingsNavRow(
                            title = "Private DNS",
                            valueBadge = YPlayDnsCatalog.infoFor(settings.dnsMode, settings.customDnsHost).displayName,
                            onClick = { controller.openSettingsSubPage(SettingsSubPage.NETWORK) }
                        )
                        YDivider()
                        YToggleRow(
                            title = "Data saver on mobile",
                            subtitle = "Cap cellular streams to 480p",
                            checked = settings.dataSaverMax480p,
                            onCheckedChange = { c -> controller.settingsStore.update { it.copy(dataSaverMax480p = c) } }
                        )
                        YToggleRow(
                            title = "Audio only on mobile data",
                            checked = settings.audioOnlyOnMobileData,
                            onCheckedChange = { c -> controller.settingsStore.update { it.copy(audioOnlyOnMobileData = c) } }
                        )
                    }
                }

                SettingsSubPage.GESTURES -> {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        YMatteCard(cornerRadius = 24.dp, contentPadding = PaddingValues(14.dp)) {
                            GesturePreviewDiagram(
                                safeMarginDp = settings.safeGestureMarginDp,
                                stripWidthDp = settings.gestureStripWidthDp,
                                brightnessEnabled = settings.brightnessSwipe,
                                seekEnabled = settings.swipeSeek,
                                volumeEnabled = settings.volumeSwipe
                            )
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = "Swipes work in landscape fullscreen only",
                                color = p.textSecondary,
                                fontSize = 12.sp,
                                modifier = Modifier.fillMaxWidth(),
                                textAlign = androidx.compose.ui.text.style.TextAlign.Center
                            )
                        }
                        YSectionLabel("Swipes")
                        YMatteCard(cornerRadius = 24.dp) {
                            YToggleRow(
                                title = "Brightness",
                                subtitle = "Swipe up or down, left side",
                                checked = settings.brightnessSwipe,
                                onCheckedChange = { c -> controller.settingsStore.update { it.copy(brightnessSwipe = c, edgeGestures = c || it.volumeSwipe) } }
                            )
                            YToggleRow(
                                title = "Volume",
                                subtitle = "Swipe up or down, right side",
                                checked = settings.volumeSwipe,
                                onCheckedChange = { c -> controller.settingsStore.update { it.copy(volumeSwipe = c, edgeGestures = it.brightnessSwipe || c) } }
                            )
                            YToggleRow(
                                title = "Seek",
                                subtitle = "Swipe sideways in the middle",
                                checked = settings.swipeSeek,
                                onCheckedChange = { c -> controller.settingsStore.update { it.copy(swipeSeek = c) } }
                            )
                        }
                        YSectionLabel("Playback")
                        YMatteCard(cornerRadius = 24.dp) {
                            YSectionLabel("Hide controls after")
                            YSelectOptionList(
                                options = listOf("2000" to "2 seconds", "3000" to "3 seconds", "5000" to "5 seconds", "0" to "Never"),
                                selectedKey = settings.hudHideDelayMs.toString(),
                                onSelect = { v -> controller.settingsStore.update { it.copy(hudHideDelayMs = v.toLong()) } }
                            )
                            Spacer(Modifier.height(10.dp))
                            YSectionLabel("Double-tap skips")
                            YSelectOptionList(
                                options = listOf("5" to "5 seconds", "10" to "10 seconds", "15" to "15 seconds", "30" to "30 seconds"),
                                selectedKey = settings.doubleTapSkipSec.toString(),
                                onSelect = { v -> controller.settingsStore.update { it.copy(doubleTapSkipSec = v.toInt()) } }
                            )
                            Spacer(Modifier.height(10.dp))
                            YSectionLabel("Video fit")
                            YSelectOptionList(
                                options = listOf("fit" to "Fit", "fill" to "Fill", "stretch" to "Stretch"),
                                selectedKey = settings.aspectMode,
                                onSelect = { v -> controller.settingsStore.update { it.copy(aspectMode = v) } }
                            )
                            Spacer(Modifier.height(10.dp))
                            YSectionLabel("Fullscreen orientation")
                            YSelectOptionList(
                                options = listOf("auto" to "Auto", "landscape" to "Landscape", "portrait" to "Portrait"),
                                selectedKey = settings.orientationMode,
                                onSelect = { v -> controller.settingsStore.update { it.copy(orientationMode = v) } }
                            )
                        }
                        YSectionLabel("Edges")
                        YMatteCard(cornerRadius = 24.dp) {
                            YSectionLabel("Back-swipe margin (dp)")
                            YSegmentedPills(
                                options = listOf("0" to "Off", "12" to "12", "20" to "20", "32" to "32"),
                                selectedKey = settings.safeGestureMarginDp.toString(),
                                onSelect = { v -> controller.settingsStore.update { it.copy(safeGestureMarginDp = v.toInt()) } }
                            )
                            Spacer(Modifier.height(10.dp))
                            YSectionLabel("Swipe strip width (dp)")
                            YSegmentedPills(
                                options = listOf("72" to "72", "92" to "92", "116" to "116"),
                                selectedKey = settings.gestureStripWidthDp.toString(),
                                onSelect = { v -> controller.settingsStore.update { it.copy(gestureStripWidthDp = v.toInt()) } }
                            )
                            YToggleRow(
                                title = "Show zones in player",
                                subtitle = "Outlines the swipe areas",
                                checked = settings.showGestureOverlay,
                                onCheckedChange = { c -> controller.settingsStore.update { it.copy(showGestureOverlay = c) } }
                            )
                        }
                        YMatteCard(
                            cornerRadius = 24.dp,
                            contentPadding = PaddingValues(14.dp),
                            onClick = {
                                controller.settingsStore.update {
                                    it.copy(
                                        brightnessSwipe = true,
                                        volumeSwipe = true,
                                        edgeGestures = true,
                                        swipeSeek = true,
                                        hudHideDelayMs = 3000L,
                                        aspectMode = "fit",
                                        orientationMode = "auto",
                                        doubleTapSkipSec = 10,
                                        safeGestureMarginDp = 20,
                                        gestureStripWidthDp = 92,
                                        showGestureOverlay = false
                                    )
                                }
                                controller.showToast("Gesture settings reset to defaults")
                            }
                        ) {
                            Text(
                                text = "Reset to defaults",
                                color = p.destructiveText,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.fillMaxWidth(),
                                textAlign = androidx.compose.ui.text.style.TextAlign.Center
                            )
                        }
                    }
                }

                SettingsSubPage.SPEED -> {
                    YMatteCard {
                        YSectionLabel("Pre-resolve next items in queue")
                        YSegmentedPills(
                            options = listOf("0" to "Off", "1" to "1", "2" to "2", "3" to "3"),
                            selectedKey = settings.preResolveCount.toString(),
                            onSelect = { v -> controller.settingsStore.update { it.copy(preResolveCount = v.toInt()) } }
                        )
                        YToggleRow(
                            title = "Pre-resolve on Wi-Fi only",
                            checked = settings.preResolveWifiOnly,
                            onCheckedChange = { c -> controller.settingsStore.update { it.copy(preResolveWifiOnly = c) } }
                        )
                        YToggleRow(
                            title = "Keep standby warm ExoPlayer",
                            subtitle = "Eliminates player startup lag on Up Next transitions",
                            checked = settings.warmPlayerEnabled,
                            onCheckedChange = { c -> controller.settingsStore.update { it.copy(warmPlayerEnabled = c) } }
                        )
                        YDivider()
                        Text(
                            text = "Media disk cache: ${ui.nativeCacheBytes / (1024 * 1024)} MB • Stream cache: ${ui.streamCacheEntries} links",
                            color = p.textPrimary,
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Spacer(Modifier.height(10.dp))
                        YSecondaryPill(text = "Clear all caches", destructive = true, onClick = { controller.clearAllCaches() })
                    }
                }

                SettingsSubPage.SUBTITLES -> {
                    YMatteCard {
                        YToggleRow(
                            title = "Enable captions by default",
                            checked = settings.subtitlesEnabled,
                            onCheckedChange = { c -> controller.settingsStore.update { it.copy(subtitlesEnabled = c) } }
                        )
                        YSectionLabel("Preferred caption language")
                        YSegmentedPills(
                            options = listOf("auto" to "Auto", "en" to "English", "hi" to "Hindi", "es" to "Spanish", "ja" to "Japanese", "ko" to "Korean"),
                            selectedKey = settings.captionsLanguage,
                            onSelect = { lang -> controller.settingsStore.update { it.copy(captionsLanguage = lang) } }
                        )
                        Spacer(Modifier.height(10.dp))
                        var capSizeSlider by remember(settings.captionSizeSp) { mutableFloatStateOf(settings.captionSizeSp.toFloat()) }
                        Text("Font size: ${capSizeSlider.roundToInt()} sp", color = p.textPrimary)
                        YHairlineSlider(
                            value = capSizeSlider,
                            valueRange = 12f..24f,
                            accentColor = p.accent,
                            onValueChange = { v -> capSizeSlider = v },
                            onValueChangeFinished = { controller.settingsStore.update { it.copy(captionSizeSp = capSizeSlider.roundToInt()) } }
                        )
                        var capAlphaSlider by remember(settings.captionBgAlpha) { mutableFloatStateOf(settings.captionBgAlpha) }
                        Text("Background opacity: ${(capAlphaSlider * 100).roundToInt()}%", color = p.textPrimary)
                        YHairlineSlider(
                            value = capAlphaSlider,
                            valueRange = 0f..0.90f,
                            accentColor = p.accent,
                            onValueChange = { a -> capAlphaSlider = a },
                            onValueChangeFinished = { controller.settingsStore.update { it.copy(captionBgAlpha = capAlphaSlider) } }
                        )
                        Text("Default sync offset: ${settings.captionDelayMs} ms", color = p.textPrimary)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(-500L to "-0.5s", 0L to "Reset", 500L to "+0.5s").forEach { (d, lbl) ->
                                YSecondaryPill(text = lbl, onClick = {
                                    val next = if (d == 0L) 0L else settings.captionDelayMs + d
                                    controller.settingsStore.update { it.copy(captionDelayMs = next) }
                                })
                            }
                        }
                    }
                }

                SettingsSubPage.AUDIO -> {
                    YMatteCard {
                        YPlayTenBandEqPanel(
                            settings = settings,
                            onApplyLive = { enabled, preampDb, autoHeadroom, bandsDb ->
                                controller.updateEqLive(enabled, preampDb, autoHeadroom, bandsDb)
                            },
                            onCommitSettings = { mutator ->
                                controller.commitEqSettings(mutator)
                            },
                            onSaveCustomPreset = { preampDb, bandsDb ->
                                controller.saveCustomEqPreset(preampDb, bandsDb)
                            }
                        )
                        YDivider()
                        YSectionLabel("Live audio mode & crossfade")
                        YToggleRow(
                            title = "Real-time audio visualizer",
                            subtitle = "Draws dynamic FFT stems in Audio Mode (calm drift when battery saver is active)",
                            checked = settings.audioLiveFft,
                            onCheckedChange = { c -> controller.settingsStore.update { it.copy(audioLiveFft = c) } }
                        )
                        YToggleRow(
                            title = "Audio beat haptic pulse",
                            subtitle = "Light haptic tick synchronized with bass transients",
                            checked = settings.audioBeatHaptics,
                            onCheckedChange = { c -> controller.settingsStore.update { it.copy(audioBeatHaptics = c) } }
                        )
                        Spacer(Modifier.height(8.dp))
                        YSectionLabel("Track crossfade duration")
                        YSelectOptionList(
                            options = listOf("0" to "Off", "2" to "2 seconds", "4" to "4 seconds", "6" to "6 seconds"),
                            selectedKey = settings.audioCrossfadeSec.toString(),
                            onSelect = { sVal -> controller.settingsStore.update { it.copy(audioCrossfadeSec = sVal.toInt()) } }
                        )
                    }
                }

                SettingsSubPage.SOURCES -> {
                    val repos by controller.repos.collectAsState()
                    var showAddRepoDialog by remember { mutableStateOf(false) }

                    Column(verticalArrangement = Arrangement.spacedBy(YTokens.Space12)) {
                        YMatteCard {
                            YSectionLabel("Enabled platforms")
                            YToggleRow("YouTube & Playlists", settings.enableYouTube, { v -> controller.settingsStore.update { it.copy(enableYouTube = v) } })
                            YToggleRow("X / Twitter", settings.enableX, { v -> controller.settingsStore.update { it.copy(enableX = v) } })
                            YToggleRow("TikTok", settings.enableTikTok, { v -> controller.settingsStore.update { it.copy(enableTikTok = v) } })
                            YToggleRow("Pinterest", settings.enablePinterest, { v -> controller.settingsStore.update { it.copy(enablePinterest = v) } })
                            YToggleRow("Reddit", settings.enableReddit, { v -> controller.settingsStore.update { it.copy(enableReddit = v) } })
                            YToggleRow("Instagram", settings.enableInstagram, { v -> controller.settingsStore.update { it.copy(enableInstagram = v) } })
                            YDivider()
                            YToggleRow(
                                title = "WebView network sniffer fallback",
                                subtitle = "Used when static extractors find no stream on a web page",
                                checked = settings.webViewSnifferEnabled,
                                onCheckedChange = { v -> controller.settingsStore.update { it.copy(webViewSnifferEnabled = v) } }
                            )
                            Spacer(Modifier.height(8.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                YGhostChip(label = "Update yt-dlp extractor", onClick = { controller.checkYtdlpEngine() })
                                val verText = ui.resolverHealth?.ytdlpVersion?.takeIf { it.isNotBlank() } ?: "embedded"
                                Text("yt-dlp $verText", color = p.textMuted, fontSize = 12.sp)
                            }
                            if (ui.ytdlpStatusMessage.isNotBlank()) {
                                Spacer(Modifier.height(4.dp))
                                Text(ui.ytdlpStatusMessage, color = p.textSecondary, style = MaterialTheme.typography.bodyMedium)
                            }
                        }

                        // Moved Extension Repos from Stream into Settings > Sources
                        YMatteCard {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    YSectionLabel("Extension repos & playlists")
                                    Text(
                                        text = if (repos.isEmpty()) "Add JSON repo URLs or M3U lists" else "${repos.size} connected",
                                        color = p.textSecondary,
                                        style = MaterialTheme.typography.bodyMedium
                                    )
                                }
                                YGhostChip(label = "+ Add Repo", onClick = { showAddRepoDialog = true })
                            }
                            if (repos.isNotEmpty()) {
                                Spacer(Modifier.height(8.dp))
                                repos.forEachIndexed { idx, repo ->
                                    if (idx > 0) YDivider()
                                    SettingsRepoBlock(repo = repo, controller = controller)
                                }
                            }
                        }
                    }

                    if (showAddRepoDialog) {
                        var repoUrl by remember { mutableStateOf("") }
                        AlertDialog(
                            onDismissRequest = { showAddRepoDialog = false },
                            title = { Text("Add Extension Repo") },
                            text = {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text("Paste a yplay-repo-v1 JSON URL or M3U playlist URL.")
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

                SettingsSubPage.LOGIN -> {
                    var activeLoginSite by remember { mutableStateOf<CookieStore.SiteSpec?>(null) }
                    var pasteSite by remember { mutableStateOf<CookieStore.SiteSpec?>(null) }
                    YMatteCard {
                        YToggleRow(
                            title = "Use saved cookies during extraction",
                            subtitle = "Off by default (Guest mode). Enable only for private or member-gated streams.",
                            checked = settings.allowOptionalSiteCookies,
                            onCheckedChange = { v -> controller.settingsStore.update { it.copy(allowOptionalSiteCookies = v) } }
                        )
                        YDivider()
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "Optional cookies stay in app-private storage and are excluded from debug logs.",
                            color = p.textSecondary,
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Spacer(Modifier.height(8.dp))
                        CookieStore.SUPPORTED_SITES.forEachIndexed { idx, spec ->
                            if (idx > 0) YDivider()
                            val signed = cookieStatuses.firstOrNull { it.siteKey == spec.key }?.isSignedIn == true
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(spec.label, color = p.textPrimary, style = MaterialTheme.typography.bodyLarge)
                                    Text(if (signed) "Cookies stored" else "Not signed in", color = if (signed) p.success else p.textMuted, fontSize = 12.sp)
                                }
                                if (signed) {
                                    YSecondaryPill(text = "Clear", destructive = true, onClick = { controller.cookieStore.clearSite(spec.key) })
                                } else {
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        YSecondaryPill(text = "Sign in", onClick = { activeLoginSite = spec })
                                        YSecondaryPill(text = "Paste", onClick = { pasteSite = spec })
                                    }
                                }
                            }
                        }
                    }
                    activeLoginSite?.let { spec ->
                        WebLoginCookieDialog(
                            site = spec,
                            onSaveCookies = {
                                val ok = controller.cookieStore.importFromWebView(spec.key)
                                controller.showToast(if (ok) "Saved ${spec.label} cookies" else "No session cookie found yet")
                                activeLoginSite = null
                            },
                            onDismiss = { activeLoginSite = null }
                        )
                    }
                    pasteSite?.let { spec ->
                        var header by remember { mutableStateOf("") }
                        AlertDialog(
                            onDismissRequest = { pasteSite = null },
                            title = { Text("${spec.label} Cookie") },
                            text = {
                                OutlinedTextField(
                                    value = header,
                                    onValueChange = { header = it },
                                    label = { Text("Paste Cookie header") }
                                )
                            },
                            confirmButton = {
                                TextButton(onClick = {
                                    controller.cookieStore.setCookieHeader(spec.key, header)
                                    pasteSite = null
                                }) { Text("Save") }
                            },
                            dismissButton = { TextButton(onClick = { pasteSite = null }) { Text("Cancel") } }
                        )
                    }
                }

                SettingsSubPage.DOWNLOADS -> {
                    YMatteCard {
                        YSectionLabel("Save location")
                        YSelectOptionList(
                            options = listOf("movies" to "Movies", "music" to "Music", "downloads" to "Downloads", "custom" to "Custom folder"),
                            selectedKey = settings.downloadSaveTarget,
                            onSelect = { t ->
                                if (t == "custom") controller.launchDownloadFolderPicker()
                                else controller.settingsStore.update { it.copy(downloadSaveTarget = t) }
                            }
                        )
                        if (settings.customDownloadLabel.isNotBlank()) {
                            Text("Custom: ${settings.customDownloadLabel}", color = p.accentText, fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp))
                        }
                        Spacer(Modifier.height(10.dp))
                        YSectionLabel("Format")
                        YSelectOptionList(
                            options = listOf("mp4" to "MP4 Video", "mp3" to "MP3 Audio", "opus" to "Opus Audio", "m4a" to "M4A Audio"),
                            selectedKey = settings.downloadFormat,
                            onSelect = { f -> controller.settingsStore.update { it.copy(downloadFormat = f) } }
                        )
                        Spacer(Modifier.height(10.dp))
                        YSectionLabel("Audio bitrate")
                        YSelectOptionList(
                            options = listOf("128" to "128 kbps", "192" to "192 kbps", "256" to "256 kbps", "320" to "320 kbps"),
                            selectedKey = settings.downloadAudioBitrateKbps.toString(),
                            onSelect = { b -> controller.settingsStore.update { it.copy(downloadAudioBitrateKbps = b.toInt()) } }
                        )
                        Spacer(Modifier.height(10.dp))
                        YSectionLabel("Simultaneous active downloads")
                        YSelectOptionList(
                            options = listOf("1" to "1 download at a time", "2" to "2 downloads", "3" to "3 downloads"),
                            selectedKey = settings.simultaneousDownloads.toString(),
                            onSelect = { n -> controller.settingsStore.update { it.copy(simultaneousDownloads = n.toInt()) } }
                        )
                        YToggleRow("Embed video thumbnail as cover art", settings.embedCoverArt, { v -> controller.settingsStore.update { it.copy(embedCoverArt = v) } })
                        YToggleRow("Download over Wi-Fi only", settings.downloadWifiOnly, { v -> controller.settingsStore.update { it.copy(downloadWifiOnly = v) } })
                    }
                }

                SettingsSubPage.NOTIFICATIONS -> {
                    YMatteCard {
                        YToggleRow("Media playback notification controls", settings.notifPlaybackControls, { v -> controller.settingsStore.update { it.copy(notifPlaybackControls = v) } })
                        YToggleRow("Download complete notifications", settings.notifDownloads, { v -> controller.settingsStore.update { it.copy(notifDownloads = v) } })
                        YToggleRow("In-app update availability alerts", settings.notifUpdates, { v -> controller.settingsStore.update { it.copy(notifUpdates = v) } })
                        YToggleRow("Show controls on lock screen", settings.notifLockScreen, { v -> controller.settingsStore.update { it.copy(notifLockScreen = v) } })
                YToggleRow("Live Watch Party notification", settings.notifWatchPartyLive, { v -> controller.settingsStore.update { it.copy(notifWatchPartyLive = v) } })
                    }
                }

                SettingsSubPage.LANGUAGE -> {
                    val activeCode = settings.effectiveCountryCode()
                    val deviceCountry = androidx.compose.ui.platform.LocalLocale.current.platformLocale.country.ifBlank { "US" }
                    YMatteCard {
                        YToggleRow(
                            title = "Use device region automatically",
                            subtitle = "Detected system region: $deviceCountry",
                            checked = settings.useDeviceRegion,
                            onCheckedChange = { v ->
                                controller.settingsStore.update { it.copy(useDeviceRegion = v) }
                                controller.showToast("Content region updated (${controller.settingsStore.current.effectiveCountryCode()})")
                            }
                        )
                        Spacer(Modifier.height(8.dp))
                        YSectionLabel("YouTube & Extractor Region (Active: $activeCode)")
                        YSelectOptionList(
                            options = listOf(
                                "IN" to "India (IN)",
                                "US" to "United States (US)",
                                "GB" to "United Kingdom (GB)",
                                "JP" to "Japan (JP)",
                                "DE" to "Germany (DE)",
                                "KR" to "South Korea (KR)",
                                "CA" to "Canada (CA)",
                                "BR" to "Brazil (BR)"
                            ),
                            selectedKey = if (settings.useDeviceRegion) "" else activeCode.uppercase(),
                            onSelect = { code ->
                                controller.settingsStore.update {
                                    it.copy(useDeviceRegion = false, youtubeRegion = code)
                                }
                                controller.showToast("Region set to $code (applies to next resolve)")
                            }
                        )
                    }
                }

                SettingsSubPage.PRIVACY -> {
                    var profileNameDraft by remember(settings.xitrueDisplayName) { mutableStateOf(settings.xitrueDisplayName) }
                    Column(verticalArrangement = Arrangement.spacedBy(YTokens.Space12)) {
                        YMatteCard {
                            YToggleRow(
                                title = "Collect on-device XiTrue stats",
                                subtitle = "Counts hours, streak, plays, and category totals locally. Never stores titles, URLs, or history.",
                                checked = settings.xitrueCollectionEnabled,
                                onCheckedChange = { v -> controller.settingsStore.update { it.copy(xitrueCollectionEnabled = v) } }
                            )
                            YDivider()
                            YToggleRow(
                                title = "Incognito mode",
                                subtitle = "Nothing is saved to history or watch positions",
                                checked = settings.incognitoMode,
                                onCheckedChange = { v -> controller.settingsStore.update { it.copy(incognitoMode = v) } }
                            )
                            YToggleRow(
                                title = "Pause watch history",
                                checked = settings.pauseWatchHistory,
                                onCheckedChange = { v -> controller.settingsStore.update { it.copy(pauseWatchHistory = v) } }
                            )
                            YDivider()
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                YGhostChip(label = "Clear watch positions", onClick = {
                                    controller.dataRepo.clearWatchPositionsOnly()
                                    controller.showToast("Watch positions cleared")
                                })
                                YGhostChip(label = "Clear all history", onClick = {
                                    controller.dataRepo.clearWatchHistory()
                                    controller.dataRepo.clearSearchHistory()
                                    controller.showToast("History cleared")
                                })
                                YGhostChip(label = "Reset XiTrue counters", onClick = {
                                    controller.dataRepo.clearXiTrueCounters()
                                    controller.showToast("XiTrue counters reset")
                                })
                            }
                        }
                    }
                }

                SettingsSubPage.BACKUP -> {
                    val ctx = androidx.compose.ui.platform.LocalContext.current
                    var incPlaylists by remember { mutableStateOf(true) }
                    var incHistory by remember { mutableStateOf(true) }
                    var incSettings by remember { mutableStateOf(true) }
                    val importLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
                        contract = androidx.activity.result.contract.ActivityResultContracts.OpenDocument()
                    ) { uri ->
                        if (uri != null) {
                            val ok = runCatching {
                                val bytes = ctx.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: return@runCatching false
                                val json = if (bytes.size >= 2 && bytes[0] == 0x50.toByte() && bytes[1] == 0x4B.toByte()) {
                                    java.util.zip.ZipInputStream(java.io.ByteArrayInputStream(bytes)).use { zis ->
                                        var entry = zis.nextEntry
                                        var found: String? = null
                                        while (entry != null) {
                                            if (!entry.isDirectory && entry.name.endsWith(".json", ignoreCase = true)) {
                                                found = zis.readBytes().toString(Charsets.UTF_8)
                                                break
                                            }
                                            entry = zis.nextEntry
                                        }
                                        found.orEmpty()
                                    }
                                } else {
                                    bytes.toString(Charsets.UTF_8)
                                }
                                json.isNotBlank() && controller.dataRepo.importBackupJson(json, incPlaylists, incHistory, incSettings)
                            }.getOrDefault(false)
                            controller.showToast(if (ok) "Backup restored" else "Invalid backup .zip or .json file")
                        }
                    }
                    YMatteCard {
                        YToggleRow("Include Playlists", incPlaylists, { incPlaylists = it })
                        YToggleRow("Include Watch History", incHistory, { incHistory = it })
                        YToggleRow("Include Settings", incSettings, { incSettings = it })
                        Spacer(Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            YAccentButton(
                                text = "Export .zip",
                                onClick = {
                                    runCatching {
                                        val json = controller.dataRepo.exportBackupJson(incPlaylists, incHistory, incSettings)
                                        val dir = java.io.File(ctx.cacheDir, "backups").apply { mkdirs() }
                                        val zipFile = java.io.File(dir, "aunix_backup_${System.currentTimeMillis()}.zip")
                                        java.util.zip.ZipOutputStream(java.io.FileOutputStream(zipFile)).use { zos ->
                                            zos.putNextEntry(java.util.zip.ZipEntry("aunix_backup.json"))
                                            zos.write(json.toByteArray(Charsets.UTF_8))
                                            zos.closeEntry()
                                        }
                                        val uri = androidx.core.content.FileProvider.getUriForFile(ctx, "${ctx.packageName}.fileprovider", zipFile)
                                        val send = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                                            type = "application/zip"
                                            putExtra(android.content.Intent.EXTRA_STREAM, uri)
                                            addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                        }
                                        ctx.startActivity(android.content.Intent.createChooser(send, "Export AUNIX Backup (.zip)"))
                                    }.onFailure {
                                        controller.showToast("Export failed: ${it.message}")
                                    }
                                },
                                modifier = Modifier.weight(1f)
                            )
                            YSecondaryPill(
                                text = "Import .zip",
                                onClick = {
                                    importLauncher.launch(arrayOf("application/zip", "application/json", "*/*"))
                                },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                SettingsSubPage.DEVELOPER -> {
                    val updateState by controller.updateState.collectAsState()
                    var betaOpen by rememberSaveable { mutableStateOf(controller.settingsStore.isBetaOptIn()) }
                    var packageChoice by rememberSaveable { mutableStateOf(controller.updateManager.getPackageChoice().prefValue) }
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        YMatteCard(cornerRadius = 24.dp) {
                            YSectionLabel("Updates & Release")
                            YToggleRow(
                                title = "Open Beta",
                                subtitle = "Receive pre-release builds",
                                checked = betaOpen,
                                onCheckedChange = { next ->
                                    betaOpen = next
                                    controller.settingsStore.setBetaOptIn(next)
                                }
                            )
                            YDivider()
                            Spacer(Modifier.height(6.dp))
                            YSectionLabel("Update package")
                            YSelectOptionList(
                                options = listOf(
                                    UpdatePackageChoice.ASK.prefValue to "Ask every time",
                                    UpdatePackageChoice.SMALL.prefValue to "Small (ABI split APK)",
                                    UpdatePackageChoice.UNIVERSAL.prefValue to "Universal APK"
                                ),
                                selectedKey = packageChoice,
                                onSelect = { raw ->
                                    packageChoice = raw
                                    controller.updateManager.setPackageChoice(UpdatePackageChoice.fromPref(raw))
                                }
                            )
                            Spacer(Modifier.height(8.dp))
                            YDivider()
                            val updateStatus = when (updateState) {
                                is UpdateState.Checking -> "Checking..."
                                is UpdateState.Available -> "v${(updateState as UpdateState.Available).manifest.versionName}"
                                is UpdateState.Downloading -> "${((updateState as UpdateState.Downloading).progressFraction * 100).roundToInt().coerceAtLeast(0)}%"
                                is UpdateState.Verifying -> "Verifying"
                                is UpdateState.Installing -> "Installing"
                                is UpdateState.NeedsUnknownAppsPermission -> "Allow"
                                is UpdateState.UpToDate -> "Up to date"
                                is UpdateState.Failed -> "Failed"
                                else -> "v${BuildConfig.VERSION_NAME}"
                            }
                            YSettingsNavRow(
                                title = "Check for updates",
                                valueBadge = updateStatus,
                                onClick = { controller.updateManager.checkManually() }
                            )
                            YDivider()
                            YSettingsNavRow(
                                title = "Switch APK package",
                                valueBadge = Build.SUPPORTED_ABIS.firstOrNull() ?: "APK",
                                onClick = { controller.updateManager.openPackageSwitcher() }
                            )
                            YDivider()
                            YSettingsNavRow(
                                title = "About AUNIX",
                                valueBadge = "v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
                                onClick = { controller.setShowAboutDialog(true) }
                            )
                        }
                        DeveloperProfileAndDiagScreen(
                            ui = ui,
                            settings = settings,
                            status = snap,
                            xithru = xithruSummary,
                            diagnostics = diagnostics,
                            controller = controller
                        )
                    }
                }

                SettingsSubPage.DOCS -> {
                    HelpAndSupportDocsScreen(
                        diagnostics = diagnostics,
                        xithru = xithruSummary,
                        controller = controller
                    )
                }

                SettingsSubPage.ROOT -> Unit
            }
        }
    }
}

@Composable
private fun GesturePreviewDiagram(
    safeMarginDp: Int,
    stripWidthDp: Int,
    brightnessEnabled: Boolean = true,
    seekEnabled: Boolean = true,
    volumeEnabled: Boolean = true
) {
    val p = LocalYPlayPalette.current
    val isMono = p.accent == Color.White
    val marginFrac = (safeMarginDp / 390f).coerceIn(0f, 0.12f)
    val stripWeight = (stripWidthDp / 92f).coerceIn(0.75f, 1.35f)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(126.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(Color(0xFF0A0A0E))
            .border(1.dp, p.border, RoundedCornerShape(16.dp))
            .padding(horizontal = (12 + safeMarginDp / 3).dp, vertical = 12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxSize(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .weight(stripWeight)
                    .fillMaxSize()
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (!brightnessEnabled) Color.White.copy(alpha = 0.04f) else if (isMono) p.pill else Color(0xFF32241B))
                    .border(1.dp, if (brightnessEnabled && !isMono) Color(0xFFD39660).copy(alpha = 0.35f) else Color.White.copy(alpha = 0.10f), RoundedCornerShape(12.dp)),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "Light",
                    color = if (brightnessEnabled) Color.White else Color.White.copy(alpha = 0.35f),
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
            Box(
                modifier = Modifier
                    .weight(1.7f)
                    .fillMaxSize()
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (!seekEnabled) Color.White.copy(alpha = 0.04f) else if (isMono) p.pill else Color(0xFF210A0D))
                    .border(1.dp, if (seekEnabled && !isMono) p.accent.copy(alpha = 0.35f) else Color.White.copy(alpha = 0.10f), RoundedCornerShape(12.dp)),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "Seek ↔",
                    color = if (seekEnabled) Color.White else Color.White.copy(alpha = 0.35f),
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
            Box(
                modifier = Modifier
                    .weight(stripWeight)
                    .fillMaxSize()
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (!volumeEnabled) Color.White.copy(alpha = 0.04f) else if (isMono) p.pill else Color(0xFF172138))
                    .border(1.dp, if (volumeEnabled && !isMono) Color(0xFF3B82F6).copy(alpha = 0.35f) else Color.White.copy(alpha = 0.10f), RoundedCornerShape(12.dp)),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "Volume",
                    color = if (volumeEnabled) Color.White else Color.White.copy(alpha = 0.35f),
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
        if (marginFrac > 0f) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 2.dp)
            ) { }
        }
    }
}

@Composable
private fun SettingsRepoBlock(
    repo: ExtensionRepoRecord,
    controller: YPlayController
) {
    val p = LocalYPlayPalette.current
    val items = remember(repo.itemsJson) {
        val arr = runCatching { JSONArray(repo.itemsJson) }.getOrNull() ?: JSONArray()
        List(minOf(8, arr.length())) { idx ->
            val o = arr.optJSONObject(idx)
            (o?.optString("title", "Stream") ?: "Stream") to (o?.optString("url", "") ?: "")
        }.filter { it.second.isNotBlank() }
    }
    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Column(modifier = Modifier.weight(1f)) {
                Text(repo.name, color = p.textPrimary, style = MaterialTheme.typography.titleMedium)
                Text("${repo.itemCount()} items", color = p.textSecondary, fontSize = 12.sp)
            }
            YGhostChip(label = "Sync", onClick = { controller.syncExtensionRepo(repo.url) })
            YGhostChip(label = "Remove", onClick = { controller.dataRepo.deleteRepo(repo.url) })
        }
        items.forEach { (title, url) ->
            YFlatListRow(
                title = title,
                leading = { PlayTriangleIcon(size = 14.dp, tint = p.accentText, contentDescription = null) },
                showDivider = false,
                onClick = { controller.playStreamUrl(url, title) }
            )
        }
    }
}

@Composable
private fun AboutAndHelpDialog(
    controller: YPlayController,
    onDismiss: () -> Unit
) {
    val p = LocalYPlayPalette.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("AUNIX v${BuildConfig.VERSION_NAME}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Native Android player powered by Media3 ExoPlayer, NewPipe, yt-dlp, and FFmpeg.", color = p.textPrimary, style = MaterialTheme.typography.bodyMedium)
                Text("AudioVisualizerBridge uses optional RECORD_AUDIO solely for the live spectrum visualizer — never for TWINS voice chat (text-only).", color = p.textSecondary, fontSize = 11.5.sp)
                Text("Developer: YUAN XIENG", color = p.accentText, fontWeight = FontWeight.Bold)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    YSecondaryPill(
                        text = "GitHub Profile",
                        selected = true,
                        onClick = { controller.openExternalLink("https://github.com/yuan-desu-ultea") }
                    )
                    YSecondaryPill(
                        text = "IG @yuanxieng",
                        onClick = {
                            if (!controller.openExternalLink("https://ig.me/m/yuanxieng", "com.instagram.android")) {
                                controller.openExternalLink("https://ig.me/m/yuanxieng")
                            }
                        }
                    )
                }
                YDivider()
                YSecondaryPill(
                    text = "Open Hologram Dev Card & Profile",
                    modifier = Modifier.fillMaxWidth(),
                    onClick = {
                        onDismiss()
                        controller.setShowHoloDevOverlay(true)
                    }
                )
                YSecondaryPill(
                    text = "Open Help, Search & Bug Report",
                    modifier = Modifier.fillMaxWidth(),
                    onClick = {
                        onDismiss()
                        controller.openSettingsSubPage(SettingsSubPage.DOCS)
                    }
                )
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } }
    )
}

@Composable
private fun SettingsVectorGlyph(kind: String, tint: Color) {
    Canvas(modifier = Modifier.size(16.dp)) {
        val w = size.width
        val h = size.height
        val sw = 1.6.dp.toPx()
        val stroke = androidx.compose.ui.graphics.drawscope.Stroke(
            width = sw,
            cap = androidx.compose.ui.graphics.StrokeCap.Round,
            join = androidx.compose.ui.graphics.StrokeJoin.Round
        )
        when (kind) {
            "GESTURES" -> {
                drawLine(tint, Offset(w * 0.16f, h * 0.5f), Offset(w * 0.84f, h * 0.5f), sw, androidx.compose.ui.graphics.StrokeCap.Round)
                drawLine(tint, Offset(w * 0.30f, h * 0.34f), Offset(w * 0.14f, h * 0.5f), sw, androidx.compose.ui.graphics.StrokeCap.Round)
                drawLine(tint, Offset(w * 0.30f, h * 0.66f), Offset(w * 0.14f, h * 0.5f), sw, androidx.compose.ui.graphics.StrokeCap.Round)
                drawLine(tint, Offset(w * 0.70f, h * 0.34f), Offset(w * 0.86f, h * 0.5f), sw, androidx.compose.ui.graphics.StrokeCap.Round)
                drawLine(tint, Offset(w * 0.70f, h * 0.66f), Offset(w * 0.86f, h * 0.5f), sw, androidx.compose.ui.graphics.StrokeCap.Round)
            }
            "SPEED" -> {
                drawArc(tint, startAngle = 150f, sweepAngle = 240f, useCenter = false, topLeft = Offset(w * 0.12f, h * 0.18f), size = Size(w * 0.76f, h * 0.76f), style = stroke)
                drawLine(tint, Offset(w * 0.5f, h * 0.56f), Offset(w * 0.70f, h * 0.34f), sw, androidx.compose.ui.graphics.StrokeCap.Round)
            }
            "SUBTITLES" -> {
                drawRoundRect(tint, Offset(w * 0.10f, h * 0.22f), Size(w * 0.80f, h * 0.56f), androidx.compose.ui.geometry.CornerRadius(3.dp.toPx()), style = stroke)
                drawLine(tint, Offset(w * 0.26f, h * 0.44f), Offset(w * 0.58f, h * 0.44f), sw, androidx.compose.ui.graphics.StrokeCap.Round)
                drawLine(tint, Offset(w * 0.26f, h * 0.62f), Offset(w * 0.74f, h * 0.62f), sw, androidx.compose.ui.graphics.StrokeCap.Round)
            }
            "SOURCES" -> {
                drawCircle(tint, w * 0.11f, Offset(w * 0.26f, h * 0.28f), style = stroke)
                drawCircle(tint, w * 0.11f, Offset(w * 0.74f, h * 0.50f), style = stroke)
                drawCircle(tint, w * 0.11f, Offset(w * 0.26f, h * 0.72f), style = stroke)
                drawLine(tint, Offset(w * 0.36f, h * 0.33f), Offset(w * 0.64f, h * 0.46f), sw)
                drawLine(tint, Offset(w * 0.36f, h * 0.67f), Offset(w * 0.64f, h * 0.54f), sw)
            }
            "DOWNLOADS" -> {
                drawLine(tint, Offset(w * 0.5f, h * 0.16f), Offset(w * 0.5f, h * 0.62f), sw, androidx.compose.ui.graphics.StrokeCap.Round)
                drawLine(tint, Offset(w * 0.30f, h * 0.44f), Offset(w * 0.5f, h * 0.64f), sw, androidx.compose.ui.graphics.StrokeCap.Round)
                drawLine(tint, Offset(w * 0.70f, h * 0.44f), Offset(w * 0.5f, h * 0.64f), sw, androidx.compose.ui.graphics.StrokeCap.Round)
                drawLine(tint, Offset(w * 0.20f, h * 0.80f), Offset(w * 0.80f, h * 0.80f), sw, androidx.compose.ui.graphics.StrokeCap.Round)
            }
            "NOTIFICATIONS" -> {
                drawArc(tint, 180f, 180f, false, Offset(w * 0.22f, h * 0.16f), Size(w * 0.56f, h * 0.56f), style = stroke)
                drawLine(tint, Offset(w * 0.22f, h * 0.44f), Offset(w * 0.18f, h * 0.68f), sw, androidx.compose.ui.graphics.StrokeCap.Round)
                drawLine(tint, Offset(w * 0.78f, h * 0.44f), Offset(w * 0.82f, h * 0.68f), sw, androidx.compose.ui.graphics.StrokeCap.Round)
                drawLine(tint, Offset(w * 0.16f, h * 0.68f), Offset(w * 0.84f, h * 0.68f), sw, androidx.compose.ui.graphics.StrokeCap.Round)
                drawCircle(tint, w * 0.08f, Offset(w * 0.5f, h * 0.80f))
            }
            "LANGUAGE" -> {
                drawCircle(tint, w * 0.38f, Offset(w * 0.5f, h * 0.5f), style = stroke)
                drawOval(tint, Offset(w * 0.32f, h * 0.12f), Size(w * 0.36f, h * 0.76f), style = stroke)
                drawLine(tint, Offset(w * 0.12f, h * 0.5f), Offset(w * 0.88f, h * 0.5f), sw)
            }
            "PRIVACY" -> {
                val path = androidx.compose.ui.graphics.Path().apply {
                    moveTo(w * 0.5f, h * 0.12f)
                    lineTo(w * 0.82f, h * 0.24f)
                    lineTo(w * 0.82f, h * 0.52f)
                    cubicTo(w * 0.82f, h * 0.72f, w * 0.66f, h * 0.84f, w * 0.5f, h * 0.90f)
                    cubicTo(w * 0.34f, h * 0.84f, w * 0.18f, h * 0.72f, w * 0.18f, h * 0.52f)
                    lineTo(w * 0.18f, h * 0.24f)
                    close()
                }
                drawPath(path, tint, style = stroke)
            }
            "BACKUP" -> {
                drawRoundRect(tint, Offset(w * 0.16f, h * 0.18f), Size(w * 0.68f, h * 0.64f), androidx.compose.ui.geometry.CornerRadius(3.dp.toPx()), style = stroke)
                drawLine(tint, Offset(w * 0.5f, h * 0.34f), Offset(w * 0.5f, h * 0.66f), sw, androidx.compose.ui.graphics.StrokeCap.Round)
                drawLine(tint, Offset(w * 0.36f, h * 0.48f), Offset(w * 0.5f, h * 0.34f), sw, androidx.compose.ui.graphics.StrokeCap.Round)
                drawLine(tint, Offset(w * 0.64f, h * 0.48f), Offset(w * 0.5f, h * 0.34f), sw, androidx.compose.ui.graphics.StrokeCap.Round)
            }
            "REPLAY" -> {
                drawArc(tint, 40f, 280f, false, Offset(w * 0.16f, h * 0.16f), Size(w * 0.68f, h * 0.68f), style = stroke)
                drawLine(tint, Offset(w * 0.66f, h * 0.18f), Offset(w * 0.84f, h * 0.30f), sw, androidx.compose.ui.graphics.StrokeCap.Round)
                drawLine(tint, Offset(w * 0.84f, h * 0.14f), Offset(w * 0.84f, h * 0.30f), sw, androidx.compose.ui.graphics.StrokeCap.Round)
            }
            "APPEARANCE" -> {
                drawCircle(tint, w * 0.38f, Offset(w * 0.5f, h * 0.5f), style = stroke)
                drawArc(
                    color = tint,
                    startAngle = -90f,
                    sweepAngle = 180f,
                    useCenter = true,
                    topLeft = Offset(w * 0.18f, h * 0.18f),
                    size = Size(w * 0.64f, h * 0.64f)
                )
            }
            "HELP" -> {
                drawCircle(tint, w * 0.38f, Offset(w * 0.5f, h * 0.5f), style = stroke)
                drawArc(tint, 190f, 210f, false, Offset(w * 0.37f, h * 0.28f), Size(w * 0.26f, h * 0.24f), style = stroke)
                drawLine(tint, Offset(w * 0.5f, h * 0.52f), Offset(w * 0.5f, h * 0.60f), sw, androidx.compose.ui.graphics.StrokeCap.Round)
                drawCircle(tint, w * 0.055f, Offset(w * 0.5f, h * 0.72f))
            }
            else -> {
                drawCircle(tint, w * 0.38f, Offset(w * 0.5f, h * 0.5f), style = stroke)
                drawCircle(tint, w * 0.055f, Offset(w * 0.5f, h * 0.30f))
                drawLine(tint, Offset(w * 0.5f, h * 0.44f), Offset(w * 0.5f, h * 0.72f), sw, androidx.compose.ui.graphics.StrokeCap.Round)
            }
        }
    }
}
