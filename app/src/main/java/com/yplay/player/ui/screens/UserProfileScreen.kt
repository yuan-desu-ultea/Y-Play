package com.yplay.player.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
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
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yplay.player.data.XiTrueSummary
import com.yplay.player.data.YPlaySettings
import com.yplay.player.extractor.YPlayDnsCatalog
import com.yplay.player.ui.components.YAccentButton
import com.yplay.player.ui.components.YDivider
import com.yplay.player.ui.components.YGhostChip
import com.yplay.player.ui.components.YMatteCard
import com.yplay.player.ui.components.YProfileAvatarBadge
import com.yplay.player.ui.components.YSecondaryPill
import com.yplay.player.ui.components.YSectionLabel
import com.yplay.player.ui.components.YSettingsNavRow
import com.yplay.player.ui.components.YToggleRow
import com.yplay.player.ui.components.yCardShineSmear
import com.yplay.player.ui.components.yDotMatrixTexture
import com.yplay.player.ui.components.yPressScaleClickable
import com.yplay.player.ui.icons.EditPencilIcon
import com.yplay.player.ui.icons.SmallLockIcon
import com.yplay.player.ui.icons.TierBadgeIcon
import com.yplay.player.ui.state.NativeUiState
import com.yplay.player.ui.state.SettingsSubPage
import com.yplay.player.ui.state.YPlayController
import com.yplay.player.ui.theme.LocalYPlayPalette
import com.yplay.player.ui.theme.YTokens
import java.text.NumberFormat
import java.util.Locale

/**
 * Non-scrollable My Profile & User Profile Manager screen:
 * - Page 1 ("Profile"): Centered circular avatar (photo picker or initials) + Edit badge, bold name,
 *   immutable encrypted User ID (`YP-XXXX-XXXX-XXXX`), Quick Manager pills, and Dot-Matrix Split
 *   Dashboard showing Highest Time Watched in both minutes & hours
 * - Page 2 ("Achievements"): 4 real milestone tiles with Dot-Matrix lattice
 * - Page 3 ("Next Tier"): Next Tier Benefits unlock perks + Card Skins strip
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun UserProfileScreen(
    ui: NativeUiState,
    settings: YPlaySettings,
    xitrueSummary: XiTrueSummary,
    controller: YPlayController,
    bottomPadding: PaddingValues,
    modifier: Modifier = Modifier
) {
    val p = LocalYPlayPalette.current
    @Suppress("DEPRECATION")
    val clipboard = LocalClipboardManager.current
    var showEditDialog by remember { mutableStateOf(false) }
    var showManagerSheet by remember { mutableStateOf(false) }
    var showSharePictureSheet by remember { mutableStateOf(false) }

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            controller.saveProfileAvatarUri(uri)
        }
    }

    val activeDns = YPlayDnsCatalog.infoFor(settings.dnsMode, settings.customDnsHost)
    val userIdTag = ui.userIdTag.ifBlank { "YP-0000-0000-0000" }
    val intFmt = remember { NumberFormat.getIntegerInstance(Locale.US) }

    Box(
        modifier = modifier
            .fillMaxSize()
            .padding(
                start = YTokens.Space16,
                end = YTokens.Space16,
                top = YTokens.Space8,
                bottom = bottomPadding.calculateBottomPadding() + YTokens.Space8
            )
    ) {
        XtSwipeableMorphDeck(
            summary = xitrueSummary,
            settings = settings,
            userIdTag = userIdTag,
            controller = controller,
            tabLabels = listOf("Profile", "Achievements", "Next Tier"),
            modifier = Modifier.fillMaxSize(),
            firstPageOverride = { pageMod ->
                // Spacious 1st-page hero + Big Dot-Matrix Dashboard Card with safe margins & shorter tier bar
                Column(
                    modifier = pageMod,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(72.dp)
                                .yPressScaleClickable { showManagerSheet = true },
                            contentAlignment = Alignment.Center
                        ) {
                            YProfileAvatarBadge(
                                displayName = settings.xitrueDisplayName,
                                avatarPath = settings.profileAvatarPath,
                                size = 68.dp,
                                modifier = Modifier.border(2.dp, p.accent.copy(alpha = 0.56f), CircleShape)
                            )
                            Box(
                                modifier = Modifier
                                    .align(Alignment.BottomEnd)
                                    .size(22.dp)
                                    .clip(CircleShape)
                                    .background(p.surfaceSolid)
                                    .border(1.dp, p.border, CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                EditPencilIcon(size = 11.dp, tint = p.textPrimary)
                            }
                        }

                        Text(
                            text = settings.xitrueDisplayName.uppercase(),
                            color = p.textPrimary,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.7.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )

                        Row(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(p.accentSoft)
                                .yPressScaleClickable {
                                    clipboard.setText(AnnotatedString(userIdTag))
                                    controller.showToast("Copied permanent ID $userIdTag")
                                }
                                .padding(horizontal = 10.dp, vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            SmallLockIcon(size = 10.dp, tint = p.accentText, contentDescription = null)
                            Text(
                                text = buildString {
                                    if (settings.profileHandle.isNotBlank()) {
                                        append(settings.profileHandle)
                                        append(" · ")
                                    }
                                    append(userIdTag)
                                },
                                color = p.accentText,
                                fontSize = 10.sp,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1
                            )
                        }

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            YGhostChip(label = "Edit", onClick = { showEditDialog = true })
                            YGhostChip(label = "Manager", selected = true, onClick = { showManagerSheet = true })
                            YGhostChip(label = "XT Card", onClick = { controller.setShowXiTrueCard(true) })
                            YGhostChip(label = "Share PNG", onClick = { showSharePictureSheet = true })
                        }
                    }

                    // Large Expanded Dashboard Card (fills remaining space nicely — radial dot-matrix skeleton on card only)
                    val totalMins = "${intFmt.format(xitrueSummary.totalMinutes)} mins"
                    val totalHrs = String.format(Locale.US, "%.1f hrs", xitrueSummary.totalSeconds / 3600.0)
                    val bestDay = xitrueSummary.formattedBestDayHoursAndMinutes()
                    val tierFrac = if (xitrueSummary.nextRank == null) 1f else xitrueSummary.rankProgressFraction.coerceIn(0f, 1f)
                    val nextTargetText = xitrueSummary.nextRank?.let {
                        "${intFmt.format((it.minScore - xitrueSummary.points).coerceAtLeast(1))} pts to ${it.displayName}"
                    } ?: "Top rank reached"

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            YSectionLabel("Dashboard")
                            Text(
                                text = "Swipe for Missions",
                                color = p.accentText,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }

                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f)
                                .clip(RoundedCornerShape(24.dp))
                                .background(if (p.isDark) Color(0xFF0E0F14) else p.surfaceSolid)
                                .border(
                                    0.85.dp,
                                    if (p.isDark) p.accent.copy(alpha = 0.24f) else p.border,
                                    RoundedCornerShape(24.dp)
                                )
                                .yDotMatrixTexture(
                                    dotColor = if (p.isDark) Color.White else p.textSecondary,
                                    alpha = if (p.isDark) 0.055f else 0.05f,
                                    animated = false,
                                    accentColor = if (p.isDark) Color(0xFFFB5468) else p.accent
                                )
                                .yCardShineSmear(enabled = true, isDark = p.isDark)
                                .yPressScaleClickable { controller.setShowXiTrueCard(true) }
                                .padding(horizontal = 20.dp, vertical = 18.dp),
                            verticalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "Highest time watched",
                                    color = p.textSecondary,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Box(
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .background(p.accentSoft)
                                        .padding(horizontal = 9.dp, vertical = 3.dp)
                                ) {
                                    Text(
                                        text = "Tier #${xitrueSummary.rank.ordinal + 1} · ${xitrueSummary.rank.displayName}",
                                        color = p.accentText,
                                        fontSize = 10.5.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(
                                    modifier = Modifier.weight(0.35f),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    TierBadgeIcon(
                                        tierOrdinal = xitrueSummary.rank.ordinal,
                                        unlocked = true,
                                        animateShine = true,
                                        isDarkSurface = p.isDark,
                                        size = 48.dp
                                    )
                                    Text(
                                        text = "${xitrueSummary.streakDays}d streak",
                                        color = p.textPrimary,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "${intFmt.format(xitrueSummary.points)} pts",
                                        color = p.textMuted,
                                        fontSize = 11.sp
                                    )
                                }

                                Box(
                                    modifier = Modifier
                                        .width(1.dp)
                                        .height(74.dp)
                                        .background(p.divider)
                                )

                                Column(
                                    modifier = Modifier
                                        .weight(0.65f)
                                        .padding(start = 18.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(
                                        text = totalMins,
                                        color = if (p.isDark) Color(0xFFFB5468) else p.accentText,
                                        fontSize = 26.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        style = TextStyle(fontFeatureSettings = "tnum"),
                                        maxLines = 1
                                    )
                                    Text(
                                        text = "$totalHrs all-time",
                                        color = p.textPrimary,
                                        fontSize = 13.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        style = TextStyle(fontFeatureSettings = "tnum"),
                                        maxLines = 1
                                    )
                                    Text(
                                        text = "Best day: $bestDay",
                                        color = p.textSecondary,
                                        fontSize = 11.5.sp,
                                        style = TextStyle(fontFeatureSettings = "tnum"),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }

                            // Shorter inset tier bar + remaining XT label
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth(0.56f)
                                        .height(6.dp)
                                        .clip(CircleShape)
                                        .background(p.border.copy(alpha = 0.45f))
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth(tierFrac.coerceAtLeast(0.06f))
                                            .height(6.dp)
                                            .clip(CircleShape)
                                            .background(if (p.isDark) Color(0xFFFB5468) else p.accent)
                                    )
                                }
                                Text(
                                    text = nextTargetText,
                                    color = p.textMuted,
                                    fontSize = 11.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        )
    }

    // Profile Manager Menu Bottom Sheet
    if (showManagerSheet) {
        ModalBottomSheet(
            onDismissRequest = { showManagerSheet = false },
            containerColor = p.surfaceSolid
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Profile Manager",
                    color = p.textPrimary,
                    style = MaterialTheme.typography.headlineSmall
                )
                YMatteCard(contentPadding = PaddingValues(12.dp)) {
                    YSettingsNavRow(
                        title = "Edit display name",
                        valueBadge = settings.xitrueDisplayName,
                        onClick = {
                            showManagerSheet = false
                            showEditDialog = true
                        }
                    )
                    YDivider()
                    YSettingsNavRow(
                        title = "Choose avatar photo",
                        valueBadge = if (settings.profileAvatarPath.isNotBlank()) "Change" else "Pick",
                        onClick = {
                            showManagerSheet = false
                            photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        }
                    )
                    if (settings.profileAvatarPath.isNotBlank()) {
                        YDivider()
                        YSettingsNavRow(
                            title = "Remove avatar photo",
                            valueBadge = "Reset",
                            onClick = {
                                controller.clearProfileAvatar()
                                showManagerSheet = false
                            }
                        )
                    }
                    YDivider()
                    YSettingsNavRow(
                        title = "Encrypted permanent ID",
                        valueBadge = userIdTag,
                        onClick = {
                            clipboard.setText(AnnotatedString(userIdTag))
                            controller.showToast(
                                if (ui.userIdHardwareSealed) "Copied Keystore-sealed ID $userIdTag"
                                else "Copied ID $userIdTag"
                            )
                        }
                    )
                    YDivider()
                    YSettingsNavRow(
                        title = "Private DNS",
                        valueBadge = activeDns.displayName,
                        onClick = {
                            showManagerSheet = false
                            controller.openSettingsSubPage(SettingsSubPage.NETWORK)
                        }
                    )
                    YDivider()
                    YToggleRow(
                        title = "Incognito mode",
                        subtitle = "Pause history, watch positions & stats",
                        checked = settings.incognitoMode,
                        onCheckedChange = { inc -> controller.settingsStore.update { it.copy(incognitoMode = inc) } }
                    )
                }
                Text(
                    text = if (ui.userIdSurvivesReinstall) {
                        "Your encrypted User ID is bound to this device and official signing key, so it survives app updates and reinstalls offline without a server."
                    } else {
                        "Your encrypted User ID is sealed in private device storage."
                    },
                    color = p.textMuted,
                    fontSize = 11.sp
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    YSecondaryPill(
                        text = "XiTrue Card",
                        onClick = {
                            showManagerSheet = false
                            controller.setShowXiTrueCard(true)
                        },
                        modifier = Modifier.weight(1f)
                    )
                    YSecondaryPill(
                        text = "Share PNG",
                        onClick = {
                            showManagerSheet = false
                            showSharePictureSheet = true
                        },
                        modifier = Modifier.weight(1f)
                    )
                    YAccentButton(
                        text = "Done",
                        onClick = { showManagerSheet = false },
                        modifier = Modifier.weight(1f)
                    )
                }
                Spacer(Modifier.height(14.dp))
            }
        }
    }

    if (showSharePictureSheet) {
        val memberSinceLabel = rememberMemberSinceLabel()
        XiTrueSharePictureSheet(
            summary = xitrueSummary,
            settings = settings,
            memberSinceLabel = memberSinceLabel,
            controller = controller,
            onDismiss = { showSharePictureSheet = false }
        )
    }

    if (showEditDialog) {
        var nameInput by remember { mutableStateOf(settings.xitrueDisplayName) }
        var handleInput by remember { mutableStateOf(settings.profileHandle) }
        AlertDialog(
            onDismissRequest = { showEditDialog = false },
            title = { Text("Edit profile") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = nameInput,
                        onValueChange = { nameInput = it.take(28) },
                        singleLine = true,
                        label = { Text("Custom name") }
                    )
                    OutlinedTextField(
                        value = handleInput,
                        onValueChange = { handleInput = it.take(24) },
                        singleLine = true,
                        label = { Text("Tag / Handle (optional)") }
                    )
                    Text(
                        text = "Permanent ID: $userIdTag (locked, offline)",
                        color = p.textMuted,
                        fontSize = 11.5.sp,
                        fontFamily = FontFamily.Monospace
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        controller.updateProfileIdentity(nameInput, handleInput)
                        showEditDialog = false
                    }
                ) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { showEditDialog = false }) { Text("Cancel") }
            }
        )
    }
}
