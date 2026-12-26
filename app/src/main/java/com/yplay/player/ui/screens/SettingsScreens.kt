package com.yplay.player.ui.screens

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
    var playbackOpen by rememberSaveable { mutableStateOf(false) }
    var networkOpen by rememberSaveable { mutableStateOf(false) }
    var appOpen by rememberSaveable { mutableStateOf(false) }
    var betaOpen by rememberSaveable { mutableStateOf(controller.settingsStore.isBetaOptIn()) }
    var packageChoice by rememberSaveable { mutableStateOf(controller.updateManager.getPackageChoice().prefValue) }

    val q = query.trim().lowercase()
    val forceExpand = q.isNotEmpty()

    val activeDnsName = YPlayDnsCatalog.infoFor(settings.dnsMode, settings.customDnsHost).displayName

    val playbackRows = listOf(
        Triple(SettingsSubPage.STREAMING, "Streaming", if (settings.defaultQuality == "auto") "Auto" else "${settings.defaultQuality}p"),
        Triple(SettingsSubPage.GESTURES, "Gestures", "${settings.safeGestureMarginDp} dp"),
        Triple(SettingsSubPage.SPEED, "Speed & cache", "${ui.nativeCacheBytes / (1024 * 1024)} MB"),
        Triple(SettingsSubPage.SUBTITLES, "Subtitles", if (settings.subtitlesEnabled) "On" else "Off"),
        Triple(SettingsSubPage.AUDIO, "Audio & EQ", settings.eqPreset.replaceFirstChar { it.uppercase() }),
        Triple(SettingsSubPage.SOURCES, "Sources", "${settings.enabledSitesCount()} on"),
        Triple(SettingsSubPage.LOGIN, "Cookies & login", cookieStatuses.count { it.isSignedIn }.let { if (it == 0) "None" else "$it on" }),
        Triple(SettingsSubPage.DOWNLOADS, "Downloads", settings.downloadFormat.uppercase())
    )

    val appRows = listOf(
        Triple(SettingsSubPage.APPEARANCE, "Appearance", settings.themeMode.replaceFirstChar { it.uppercase() }),
        Triple(SettingsSubPage.NOTIFICATIONS, "Notifications", if (settings.notifPlaybackControls) "On" else "Off"),
        Triple(SettingsSubPage.LANGUAGE, "Language & region", settings.effectiveCountryCode()),
        Triple(SettingsSubPage.PRIVACY, "Privacy", if (settings.incognitoMode) "Incognito" else "Private"),
        Triple(SettingsSubPage.BACKUP, "Backup", if (lastBackupMs > 0L) "Saved" else "Never"),
        Triple(SettingsSubPage.DOCS, "Help & Reports", if (diagnostics.isNotEmpty()) "${diagnostics.size} log" else "Guide"),
        Triple(SettingsSubPage.DEVELOPER, "Developer", "Diag")
    )

    // Hidden search keywords so trimming visible filler prose never breaks Settings search
    val rowKeywords = mapOf(
        SettingsSubPage.STREAMING to "streaming quality resolution codec server backend",
        SettingsSubPage.GESTURES to "gestures safe margins swipe brightness volume",
        SettingsSubPage.SPEED to "speed cache buffer ram preload",
        SettingsSubPage.SUBTITLES to "subtitles captions cc lrc lyrics",
        SettingsSubPage.AUDIO to "audio equalizer eq bass preamp crossfade",
        SettingsSubPage.SOURCES to "sources extractors sites extensions repo",
        SettingsSubPage.LOGIN to "login cookies sign in auth",
        SettingsSubPage.DOWNLOADS to "downloads mp4 mp3 opus m4a folder",
        SettingsSubPage.APPEARANCE to "appearance theme dark light mono display size scale",
        SettingsSubPage.NOTIFICATIONS to "notifications media controls",
        SettingsSubPage.LANGUAGE to "language region country feed",
        SettingsSubPage.PRIVACY to "privacy incognito history",
        SettingsSubPage.BACKUP to "backup restore export import",
        SettingsSubPage.DOCS to "help bug report guide ig code crash docs",
        SettingsSubPage.DEVELOPER to "developer diagnostics timings card"
    )
    val networkKeywords = listOf("network", "dns", "adguard", "cloudflare", "quad9", "google", "nextdns", "private dns", "mobile", "data saver", "wifi")
    val filteredPlayback = playbackRows.filter {
        q.isEmpty() || it.second.lowercase().contains(q) || rowKeywords[it.first].orEmpty().contains(q)
    }
    val showNetworkCategory = q.isEmpty() ||
        "network".contains(q) ||
        activeDnsName.lowercase().contains(q) ||
        networkKeywords.any { kw -> kw.contains(q) || q.contains(kw) }
    val filteredApp = appRows.filter {
        q.isEmpty() || it.second.lowercase().contains(q) || rowKeywords[it.first].orEmpty().contains(q)
    }
    val rootListState = rememberLazyListState()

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
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        item("settings_search") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 46.dp)
                    .clip(CircleShape)
                    .background(p.input)
                    .border(1.dp, p.border, CircleShape)
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(modifier = Modifier.weight(1f)) {
                    if (query.isEmpty()) {
                        Text("Search settings", color = p.textMuted, style = MaterialTheme.typography.bodyMedium)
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
                SearchCloseIcon(
                    isCloseMode = query.isNotEmpty(),
                    tint = p.textSecondary,
                    onClick = { if (query.isNotEmpty()) query = "" }
                )
            }
        }

        if (q.isEmpty() || listOf("profile", "avatar", "account", "handle", settings.xitrueDisplayName.lowercase()).any { it.contains(q) }) {
            item("settings_accounts_group") {
                val ytCount = cookieStatuses.count { it.isSignedIn }
                val handle = settings.profileHandle.trim().removePrefix("@")
                com.yplay.player.ui.components.YMenuGroupCard {
                    com.yplay.player.ui.components.YMenuRow(
                        title = "YPLAY Account",
                        subtitle = buildString {
                            if (handle.isNotBlank()) append("@$handle · ")
                            append("Tier #${xithruSummary.rank.ordinal + 1} ${xithruSummary.rank.displayName}")
                        },
                        badgeBg = p.goldSoft,
                        badgeContent = {
                            YProfileAvatarBadge(
                                displayName = settings.xitrueDisplayName,
                                avatarPath = settings.profileAvatarPath,
                                size = 32.dp
                            )
                        },
                        trailing = {
                            com.yplay.player.ui.components.YStatusPill(
                                text = "Active",
                                tone = com.yplay.player.ui.components.YPillTone.LIVE
                            )
                        },
                        onClick = { controller.openSubScreen(SubScreen.PROFILE) }
                    )
                    com.yplay.player.ui.components.YMenuRow(
                        title = "YouTube Account",
                        subtitle = "Subs & History sync",
                        badgeBg = p.accentSoft,
                        badgeContent = { PlayTriangleIcon(size = 14.dp, tint = p.accentText) },
                        trailing = {
                            com.yplay.player.ui.components.YStatusPill(
                                text = if (ytCount > 0) "Synced" else "Connect",
                                tone = if (ytCount > 0) com.yplay.player.ui.components.YPillTone.LIVE else com.yplay.player.ui.components.YPillTone.MUTED
                            )
                        },
                        showTopDivider = true,
                        onClick = { controller.openSettingsSubPage(SettingsSubPage.LOGIN) }
                    )
                }
            }
        }

        if (q.isEmpty() || "light dark mono theme appearance".contains(q)) {
            item("settings_quick_theme") {
                com.yplay.player.ui.components.YSimpleCard(
                    cornerRadius = YTokens.RadiusCardSm,
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Light Mode", color = p.textPrimary, fontSize = 13.5.sp, fontWeight = FontWeight.Bold)
                        com.yplay.player.ui.components.YBouncySwitch(
                            checked = settings.themeMode == "light",
                            onCheckedChange = { light ->
                                controller.setThemeMode(if (light) "light" else "dark")
                            }
                        )
                    }
                }
            }
        }

        if (diagnostics.isNotEmpty()) {
            item("diag_alert_banner") {
                val latest = diagnostics.first()
                com.yplay.player.ui.components.YSimpleCard(
                    cornerRadius = YTokens.RadiusCardSm,
                    borderColor = p.accent.copy(alpha = 0.34f),
                    containerColor = p.accentSoft,
                    onClick = { controller.openSubScreen(SubScreen.HELP_REPORTS) }
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                            Text(
                                text = if (latest.category == "CRASH") "Crash captured" else "${diagnostics.size} issue(s) logged",
                                color = p.destructiveText,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                            Text(
                                text = "${latest.featureArea}: ${latest.summary}",
                                color = p.textSecondary,
                                fontSize = 11.sp,
                                maxLines = 1
                            )
                        }
                        com.yplay.player.ui.components.YStatusPill(
                            text = "Report",
                            tone = com.yplay.player.ui.components.YPillTone.SOLID_ACCENT
                        )
                    }
                }
            }
        }

        // Core Settings Group (exact mockup: expanded cleanly, no hidden accordions!)
        if (q.isEmpty() || showNetworkCategory || filteredPlayback.isNotEmpty()) {
            item("grp_core_mockup") {
                com.yplay.player.ui.components.YMenuGroupCard {
                    var any = false
                    if (q.isEmpty() || "streaming quality codec server".contains(q)) {
                        com.yplay.player.ui.components.YMenuRow(
                            title = "Streaming & Quality",
                            subtitle = if (settings.defaultQuality == "auto") "Auto · Hardware decode" else "${settings.defaultQuality}p · Hardware decode",
                            badgeBg = p.accentSoft,
                            badgeContent = { PlayTriangleIcon(size = 13.dp, tint = p.accentText) },
                            onClick = { controller.openSettingsSubPage(SettingsSubPage.STREAMING) }
                        )
                        any = true
                    }
                    if (showNetworkCategory) {
                        com.yplay.player.ui.components.YMenuRow(
                            title = "Network & DNS",
                            subtitle = "$activeDnsName · ${if (settings.audioOnlyOnMobileData) "Audio only on mobile" else "Private DoH"}",
                            badgeBg = p.success.copy(alpha = 0.16f),
                            badgeContent = { com.yplay.player.ui.components.YPulseDot(color = p.success, size = 8.dp) },
                            trailing = {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    com.yplay.player.ui.components.YStatusPill(text = activeDnsName, tone = com.yplay.player.ui.components.YPillTone.LIVE)
                                    ChevronIcon(tint = p.textMuted, size = 14.dp)
                                }
                            },
                            showTopDivider = any,
                            onClick = { controller.openSettingsSubPage(SettingsSubPage.NETWORK) }
                        )
                        any = true
                    }
                    if (q.isEmpty() || "audio eq equalizer bass".contains(q)) {
                        com.yplay.player.ui.components.YMenuRow(
                            title = "Audio & EQ",
                            subtitle = "${settings.eqPreset.replaceFirstChar { it.uppercase() }} · 10-band float",
                            badgeBg = p.infoSoft,
                            badgeContent = { com.yplay.player.ui.icons.YAnimatedEqBars(active = false, tint = p.info, size = 15.dp) },
                            showTopDivider = any,
                            onClick = { controller.openSettingsSubPage(SettingsSubPage.AUDIO) }
                        )
                        any = true
                    }
                    if (q.isEmpty() || "appearance theme accent scale mono".contains(q)) {
                        com.yplay.player.ui.components.YMenuRow(
                            title = "Appearance & Scale",
                            subtitle = "${settings.themeMode.replaceFirstChar { it.uppercase() }} · ${YTokens.presetDisplayLabel(settings.uiScalePreset)}",
                            badgeBg = p.goldSoft,
                            badgeContent = { SettingsVectorGlyph(kind = "APPEARANCE", tint = p.gold) },
                            showTopDivider = any,
                            onClick = { controller.openSettingsSubPage(SettingsSubPage.APPEARANCE) }
                        )
                    }
                }
            }
        }

        // All Remaining Sub-Pages Group Card (zero buried settings — crisp 1.8dp vector icons)
        val morePages = listOf(
            Triple(SettingsSubPage.GESTURES, "Gestures & Margins", "${settings.safeGestureMarginDp}dp deadzone"),
            Triple(SettingsSubPage.SPEED, "Speed & Cache", "${ui.nativeCacheBytes / (1024 * 1024)} MB"),
            Triple(SettingsSubPage.SUBTITLES, "Subtitles & Lyrics", if (settings.subtitlesEnabled) "CC On" else "CC Off"),
            Triple(SettingsSubPage.SOURCES, "Sources & Extractors", "${settings.enabledSitesCount()} enabled"),
            Triple(SettingsSubPage.DOWNLOADS, "Downloads Settings", settings.downloadFormat.uppercase()),
            Triple(SettingsSubPage.NOTIFICATIONS, "Notifications", if (settings.notifPlaybackControls) "On" else "Off"),
            Triple(SettingsSubPage.LANGUAGE, "Language & Region", settings.effectiveCountryCode()),
            Triple(SettingsSubPage.PRIVACY, "Privacy", if (settings.incognitoMode) "Incognito" else "Private"),
            Triple(SettingsSubPage.BACKUP, "Backup & Restore", if (lastBackupMs > 0L) "Saved" else "Never")
        ).filter { (page, label, _) ->
            q.isEmpty() || label.lowercase().contains(q) || rowKeywords[page].orEmpty().contains(q)
        }
        if (morePages.isNotEmpty() || q.isEmpty()) {
            item("grp_more_mockup") {
                com.yplay.player.ui.components.YMenuGroupCard {
                    morePages.forEachIndexed { idx, (page, label, valTxt) ->
                        com.yplay.player.ui.components.YMenuRow(
                            title = label,
                            subtitle = valTxt,
                            badgeBg = p.pill,
                            badgeContent = { SettingsVectorGlyph(kind = page.name, tint = p.textSecondary) },
                            showTopDivider = idx > 0,
                            onClick = { controller.openSettingsSubPage(page) }
                        )
                    }
                    if (q.isEmpty() || "help report docs bug crash".contains(q)) {
                        com.yplay.player.ui.components.YMenuRow(
                            title = "Help & Reports",
                            subtitle = if (diagnostics.isNotEmpty()) "${diagnostics.size} log" else "FAQ & diagnostics",
                            badgeBg = p.pill,
                            badgeContent = { SettingsVectorGlyph(kind = "HELP", tint = p.textSecondary) },
                            showTopDivider = morePages.isNotEmpty(),
                            onClick = { controller.openSubScreen(SubScreen.HELP_REPORTS) }
                        )
                    }
                    if (q.isEmpty() || "onboarding welcome replay".contains(q)) {
                        com.yplay.player.ui.components.YMenuRow(
                            title = "Replay Onboarding",
                            subtitle = "3-slide welcome",
                            badgeBg = p.accentSoft,
                            badgeContent = { SettingsVectorGlyph(kind = "REPLAY", tint = p.accentText) },
                            showTopDivider = true,
                            onClick = { controller.openSubScreen(SubScreen.ONBOARDING) }
                        )
                    }
                    if (q.isEmpty() || "developer diag timings".contains(q)) {
                        com.yplay.player.ui.components.YMenuRow(
                            title = "Developer / Diag",
                            subtitle = "v${BuildConfig.VERSION_NAME} · Build ${BuildConfig.VERSION_CODE}",
                            badgeBg = p.pill,
                            badgeContent = { SettingsVectorGlyph(kind = "INFO", tint = p.textSecondary) },
                            showTopDivider = true,
                            onClick = { controller.openSettingsSubPage(SettingsSubPage.DEVELOPER) }
                        )
                    }
                }
            }
        }

        // Group 3: Open Beta & Updates + About (matching Settings.dc.html)
        item("grp_updates_about") {
            YMatteCard(contentPadding = PaddingValues(14.dp)) {
                YToggleRow(
                    title = "Open Beta",
                    checked = betaOpen,
                    onCheckedChange = { next ->
                        betaOpen = next
                        controller.settingsStore.setBetaOptIn(next)
                    }
                )
                YDivider()
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Update package", color = p.textPrimary, style = MaterialTheme.typography.titleMedium)
                    YSegmentedPills(
                        options = listOf(
                            UpdatePackageChoice.ASK.prefValue to "Ask",
                            UpdatePackageChoice.SMALL.prefValue to "Small",
                            UpdatePackageChoice.UNIVERSAL.prefValue to "Universal"
                        ),
                        selectedKey = packageChoice,
                        onSelect = { raw ->
                            packageChoice = raw
                            controller.updateManager.setPackageChoice(UpdatePackageChoice.fromPref(raw))
                        }
                    )
                }
                YDivider()
                val updateStatus = when (updateState) {
                    is UpdateState.Checking -> "Checking..."
                    is UpdateState.Available -> "v${updateState.manifest.versionName}"
                    is UpdateState.Downloading -> "${(updateState.progressFraction * 100).roundToInt().coerceAtLeast(0)}%"
                    is UpdateState.Verifying -> "Verifying"
                    is UpdateState.Installing -> "Installing"
                    is UpdateState.NeedsUnknownAppsPermission -> "Allow"
                    is UpdateState.UpToDate -> "Up to date"
                    is UpdateState.Failed -> "Failed"
                    else -> "v${BuildConfig.VERSION_NAME}"
                }
                val updateDot = when (updateState) {
                    is UpdateState.Available -> p.accent
                    is UpdateState.UpToDate -> p.success
                    is UpdateState.Failed -> p.destructiveText
                    else -> null
                }
                YSettingsNavRow(
                    title = "Check for updates",
                    valueBadge = updateStatus,
                    statusDotColor = updateDot,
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
                    title = "About YPLAY",
                    valueBadge = "v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
                    onClick = { controller.setShowAboutDialog(true) }
                )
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
                    Column(verticalArrangement = Arrangement.spacedBy(YTokens.Space12)) {
                        YMatteCard {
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
                        YMatteCard {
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
                    }
                }

                SettingsSubPage.APPEARANCE -> {
                    YMatteCard {
                        YSectionLabel("Theme")
                        YSegmentedPills(
                            options = listOf(
                                "dark" to "Dark",
                                "light" to "Light",
                                "mono" to "Mono B&W",
                                "system" to "System"
                            ),
                            selectedKey = settings.themeMode,
                            onSelect = { controller.setThemeMode(it) }
                        )
                        Spacer(Modifier.height(12.dp))
                        YSectionLabel("Accent color")
                        val accents = listOf(
                            "#C61826" to "Carmine",
                            "#2FB882" to "Emerald",
                            "#2563EB" to "Ocean",
                            "#D97706" to "Amber",
                            "#7C3AED" to "Plum",
                            "#E11D48" to "Rose"
                        )
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            accents.forEach { (hex, label) ->
                                YSecondaryPill(
                                    text = label,
                                    selected = settings.accentHex.equals(hex, true),
                                    onClick = { controller.settingsStore.update { it.copy(accentHex = hex) } }
                                )
                            }
                        }
                        Spacer(Modifier.height(12.dp))
                        YSectionLabel("Display size")
                        YSegmentedPills(
                            options = listOf(
                                "v_small" to "V Small",
                                "small" to "Small",
                                "default" to "Default",
                                "large" to "Large"
                            ),
                            selectedKey = settings.uiScalePreset,
                            onSelect = { preset -> controller.settingsStore.update { it.copy(uiScalePreset = preset) } }
                        )
                        Spacer(Modifier.height(12.dp))
                        YSectionLabel("Motion & performance")
                        YSegmentedPills(
                            options = listOf("smooth" to "Smooth", "snappy" to "Snappy", "off" to "Off"),
                            selectedKey = settings.motionMode,
                            onSelect = { m -> controller.settingsStore.update { it.copy(motionMode = m) } }
                        )
                        Spacer(Modifier.height(10.dp))
                        YSectionLabel("CPU / Thermal profile")
                        YSegmentedPills(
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
                        YSegmentedPills(
                            options = listOf("auto" to "Auto", "2160" to "4K", "1080" to "1080p", "720" to "720p", "480" to "480p", "audio" to "Audio"),
                            selectedKey = settings.defaultQuality,
                            onSelect = { q -> controller.settingsStore.update { it.copy(defaultQuality = q) } }
                        )
                        Spacer(Modifier.height(10.dp))
                        YSectionLabel("Preferred video codec")
                        YSegmentedPills(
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
                    YMatteCard {
                        YToggleRow(
                            title = "Left edge brightness swipe",
                            checked = settings.brightnessSwipe,
                            onCheckedChange = { c -> controller.settingsStore.update { it.copy(brightnessSwipe = c, edgeGestures = c || it.volumeSwipe) } }
                        )
                        YToggleRow(
                            title = "Right edge volume swipe",
                            checked = settings.volumeSwipe,
                            onCheckedChange = { c -> controller.settingsStore.update { it.copy(volumeSwipe = c, edgeGestures = it.brightnessSwipe || c) } }
                        )
                        YToggleRow(
                            title = "Center horizontal swipe seek",
                            checked = settings.swipeSeek,
                            onCheckedChange = { c -> controller.settingsStore.update { it.copy(swipeSeek = c) } }
                        )
                        YSectionLabel("HUD auto-hide delay")
                        YSegmentedPills(
                            options = listOf("2000" to "2s", "3000" to "3s", "5000" to "5s", "0" to "Never"),
                            selectedKey = settings.hudHideDelayMs.toString(),
                            onSelect = { v -> controller.settingsStore.update { it.copy(hudHideDelayMs = v.toLong()) } }
                        )
                        Spacer(Modifier.height(10.dp))
                        YSectionLabel("Default player fit")
                        YSegmentedPills(
                            options = listOf("fit" to "Fit", "fill" to "Fill", "stretch" to "Stretch"),
                            selectedKey = settings.aspectMode,
                            onSelect = { v -> controller.settingsStore.update { it.copy(aspectMode = v) } }
                        )
                        Spacer(Modifier.height(10.dp))
                        YSectionLabel("Fullscreen orientation")
                        YSegmentedPills(
                            options = listOf("auto" to "Auto", "landscape" to "Landscape", "portrait" to "Portrait"),
                            selectedKey = settings.orientationMode,
                            onSelect = { v -> controller.settingsStore.update { it.copy(orientationMode = v) } }
                        )
                        Spacer(Modifier.height(10.dp))
                        YSectionLabel("Double-tap skip")
                        YSegmentedPills(
                            options = listOf("5" to "5s", "10" to "10s", "15" to "15s", "30" to "30s"),
                            selectedKey = settings.doubleTapSkipSec.toString(),
                            onSelect = { v -> controller.settingsStore.update { it.copy(doubleTapSkipSec = v.toInt()) } }
                        )
                        Spacer(Modifier.height(10.dp))
                        YSectionLabel("Safe gesture margin (Android back-swipe guard)")
                        YSegmentedPills(
                            options = listOf("0" to "Off", "12" to "12 dp", "20" to "20 dp", "32" to "32 dp"),
                            selectedKey = settings.safeGestureMarginDp.toString(),
                            onSelect = { v -> controller.settingsStore.update { it.copy(safeGestureMarginDp = v.toInt()) } }
                        )
                        Spacer(Modifier.height(10.dp))
                        YSectionLabel("Strip width")
                        YSegmentedPills(
                            options = listOf("72" to "72 dp", "92" to "92 dp", "116" to "116 dp"),
                            selectedKey = settings.gestureStripWidthDp.toString(),
                            onSelect = { v -> controller.settingsStore.update { it.copy(gestureStripWidthDp = v.toInt()) } }
                        )
                        YToggleRow(
                            title = "Show live zone overlay in player",
                            subtitle = "Highlights safe margins & left/center/right gesture zones",
                            checked = settings.showGestureOverlay,
                            onCheckedChange = { c -> controller.settingsStore.update { it.copy(showGestureOverlay = c) } }
                        )
                        // Visual Preview Diagram matching PlayerP-safe.dc.html
                        Spacer(Modifier.height(8.dp))
                        GesturePreviewDiagram(
                            safeMarginDp = settings.safeGestureMarginDp,
                            stripWidthDp = settings.gestureStripWidthDp
                        )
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
                        YSegmentedPills(
                            options = listOf("0" to "Off", "2" to "2s", "4" to "4s", "6" to "6s"),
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
                        YSegmentedPills(
                            options = listOf("movies" to "Movies", "music" to "Music", "downloads" to "Downloads", "custom" to "Custom"),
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
                        YSegmentedPills(
                            options = listOf("mp4" to "MP4", "mp3" to "MP3", "opus" to "Opus", "m4a" to "M4A"),
                            selectedKey = settings.downloadFormat,
                            onSelect = { f -> controller.settingsStore.update { it.copy(downloadFormat = f) } }
                        )
                        Spacer(Modifier.height(10.dp))
                        YSectionLabel("Audio bitrate")
                        YSegmentedPills(
                            options = listOf("128" to "128k", "192" to "192k", "256" to "256k", "320" to "320k"),
                            selectedKey = settings.downloadAudioBitrateKbps.toString(),
                            onSelect = { b -> controller.settingsStore.update { it.copy(downloadAudioBitrateKbps = b.toInt()) } }
                        )
                        Spacer(Modifier.height(10.dp))
                        YSectionLabel("Simultaneous active downloads")
                        YSegmentedPills(
                            options = listOf("1" to "1", "2" to "2", "3" to "3"),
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
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf(
                                "IN" to "India (IN)",
                                "US" to "United States (US)",
                                "GB" to "UK (GB)",
                                "JP" to "Japan (JP)",
                                "DE" to "Germany (DE)",
                                "KR" to "Korea (KR)",
                                "CA" to "Canada (CA)",
                                "BR" to "Brazil (BR)"
                            ).forEach { (code, label) ->
                                YSecondaryPill(
                                    text = label,
                                    selected = activeCode.equals(code, ignoreCase = true) && !settings.useDeviceRegion,
                                    onClick = {
                                        controller.settingsStore.update {
                                            it.copy(useDeviceRegion = false, youtubeRegion = code)
                                        }
                                        controller.showToast("Region set to $code (applies to next resolve)")
                                    }
                                )
                            }
                        }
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
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                OutlinedTextField(
                                    value = profileNameDraft,
                                    onValueChange = { profileNameDraft = it },
                                    singleLine = true,
                                    label = { Text("XT Card name") },
                                    modifier = Modifier.weight(1f)
                                )
                                YGhostChip(
                                    label = "Save",
                                    selected = true,
                                    onClick = {
                                        controller.settingsStore.update { it.copy(xitrueDisplayName = profileNameDraft) }
                                        controller.showToast("Updated XT Card display name")
                                    }
                                )
                            }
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
                    var incPlaylists by remember { mutableStateOf(true) }
                    var incHistory by remember { mutableStateOf(true) }
                    var incSettings by remember { mutableStateOf(true) }
                    var backupJsonBox by remember { mutableStateOf("") }
                    YMatteCard {
                        YToggleRow("Include Playlists", incPlaylists, { incPlaylists = it })
                        YToggleRow("Include Watch History", incHistory, { incHistory = it })
                        YToggleRow("Include Settings", incSettings, { incSettings = it })
                        Spacer(Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            YAccentButton(
                                text = "Export to Clipboard",
                                onClick = {
                                    val json = controller.dataRepo.exportBackupJson(incPlaylists, incHistory, incSettings)
                                    backupJsonBox = json
                                    controller.copyText("YPLAY Backup JSON", json)
                                }
                            )
                            YSecondaryPill(
                                text = "Paste & Import",
                                onClick = {
                                    val pasted = @Suppress("DEPRECATION") clipboard.getText()?.text.orEmpty()
                                    val ok = pasted.isNotBlank() && controller.dataRepo.importBackupJson(pasted, incPlaylists, incHistory, incSettings)
                                    controller.showToast(if (ok) "Backup restored" else "Clipboard does not contain valid backup JSON")
                                }
                            )
                        }
                    }
                }

                SettingsSubPage.DEVELOPER -> {
                    DeveloperProfileAndDiagScreen(
                        ui = ui,
                        settings = settings,
                        status = snap,
                        xithru = xithruSummary,
                        diagnostics = diagnostics,
                        controller = controller
                    )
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
private fun GesturePreviewDiagram(safeMarginDp: Int, stripWidthDp: Int) {
    val p = LocalYPlayPalette.current
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(120.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(Color(0xFF0A0A0E))
            .border(1.dp, p.border, RoundedCornerShape(16.dp))
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val scaleX = size.width / 390f
            val safePx = safeMarginDp * scaleX
            val stripPx = stripWidthDp * scaleX
            val hudH = size.height * 0.2f
            drawRect(Color(0x44C61826), Offset.Zero, Size(safePx, size.height))
            drawRect(Color(0x44C61826), Offset(size.width - safePx, 0f), Size(safePx, size.height))
            drawRect(Color(0x332FB882), Offset(safePx, hudH), Size(stripPx, size.height - 2 * hudH))
            drawRect(Color(0x333B82F6), Offset(size.width - safePx - stripPx, hudH), Size(stripPx, size.height - 2 * hudH))
        }
        Column(
            modifier = Modifier.fillMaxSize().padding(8.dp),
            verticalArrangement = Arrangement.SpaceBetween,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text("HUD only top strip", color = Color.White.copy(alpha = 0.7f), fontSize = 10.sp)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                Text("Brightness", color = Color(0xFF6EE7B7), fontSize = 10.sp, fontWeight = FontWeight.Bold)
                Text("Seek drag", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                Text("Volume", color = Color(0xFF93C5FD), fontSize = 10.sp, fontWeight = FontWeight.Bold)
            }
            Text("Safe edge $safeMarginDp dp (system back gesture)", color = p.accentText, fontSize = 10.sp)
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun WebLoginCookieDialog(
    site: CookieStore.SiteSpec,
    onSaveCookies: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Sign in to ${site.label}") },
        text = {
            Column(modifier = Modifier.height(340.dp)) {
                Text("Sign in below, then tap Save Cookies.", fontSize = 12.sp)
                Spacer(Modifier.height(6.dp))
                AndroidView(
                    factory = { ctx ->
                        WebView(ctx).apply {
                            CookieManager.getInstance().setAcceptCookie(true)
                            CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                            settings.javaScriptEnabled = true
                            settings.domStorageEnabled = true
                            webViewClient = WebViewClient()
                            loadUrl(site.loginUrl)
                        }
                    },
                    modifier = Modifier.fillMaxSize()
                )
            }
        },
        confirmButton = { TextButton(onClick = onSaveCookies) { Text("Save Cookies") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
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
        title = { Text("YPLAY v${BuildConfig.VERSION_NAME}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Native Android player powered by Media3 ExoPlayer, NewPipe, yt-dlp, and FFmpeg.", color = p.textPrimary, style = MaterialTheme.typography.bodyMedium)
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
