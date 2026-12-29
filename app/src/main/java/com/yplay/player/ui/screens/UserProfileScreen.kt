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
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yplay.player.data.XiTrueSummary
import com.yplay.player.data.YPlaySettings
import com.yplay.player.twins.TwinsScreenStep
import com.yplay.player.ui.components.YAccentButton
import com.yplay.player.ui.components.YDivider
import com.yplay.player.ui.components.YMenuGroupCard
import com.yplay.player.ui.components.YMenuRow
import com.yplay.player.ui.components.YPillTone
import com.yplay.player.ui.components.YProfileAvatarBadge
import com.yplay.player.ui.components.YSecondaryPill
import com.yplay.player.ui.components.YSettingsNavRow
import com.yplay.player.ui.components.YStatusPill
import com.yplay.player.ui.components.yPressScaleClickable
import com.yplay.player.ui.icons.EditPencilIcon
import com.yplay.player.ui.icons.TrophyRankIcon
import com.yplay.player.ui.state.NativeUiState
import com.yplay.player.ui.state.SubScreen
import com.yplay.player.ui.state.YPlayController
import com.yplay.player.ui.theme.AunixDisplayFont
import com.yplay.player.ui.theme.AunixMonoFont
import com.yplay.player.ui.theme.LocalYPlayPalette
import java.text.NumberFormat
import java.util.Locale

/**
 * Approved 07_Profile.png screen:
 * - Full-bleed 32dp-radius hero banner with deep crimson-obsidian radial glow behind PFP/monogram
 * - Bold display name, @handle, active Tier badge pill
 * - 3 stat tiles (points, day streak, friends)
 * - Next Tier progress card
 * - Grouped Badges + Account info ONLY (YouTube login moved exclusively to YouTube tab)
 */
@OptIn(ExperimentalMaterial3Api::class)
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
    val friends by controller.twinsController.friends.collectAsState()
    val acceptedFriendsCount = remember(friends) { friends.count { it.canInviteToParty() } }
    val authSession by controller.twinsController.authSession.collectAsState()
    val intFmt = remember { NumberFormat.getIntegerInstance(Locale.US) }

    var showEditDialog by remember { mutableStateOf(false) }
    var showPhotoSheet by remember { mutableStateOf(false) }
    var showSharePictureSheet by remember { mutableStateOf(false) }

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            controller.saveProfileAvatarUri(uri)
        }
    }

    val isMono = p.accent == Color.White
    val heroBg = if (isMono) {
        Brush.verticalGradient(listOf(Color(0xFF1F1F22), Color(0xFF0A0A0C)))
    } else {
        Brush.radialGradient(
            colors = listOf(Color(0xFF701222), Color(0xFF28080F), Color(0xFF0B0A0D))
        )
    }

    val displayName = settings.xitrueDisplayName.ifBlank { authSession.displayName.ifBlank { "AUNIX User" } }
    val handle = settings.profileHandle.trim().removePrefix("@").ifBlank { authSession.username.ifBlank { "profile" } }
    val tierFrac = if (xitrueSummary.nextRank == null) 1f else xitrueSummary.rankProgress.coerceIn(0f, 1f)
    val nextRankTitle = xitrueSummary.nextRank?.displayName ?: "Max tier"
    val nextPtsText = xitrueSummary.nextRank?.let { "${intFmt.format(xitrueSummary.points)} / ${intFmt.format(it.minScore)}" }
        ?: "${intFmt.format(xitrueSummary.points)} pts"

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .statusBarsPadding()
            .padding(horizontal = 16.dp)
            .padding(top = 8.dp, bottom = bottomPadding.calculateBottomPadding() + 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Square photo card with 16dp margins, Back + "Profile" + single Edit icon on top,
        // Name + @username bottom-left over black gradient, Tier badge bottom-right (Profile.png)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(RoundedCornerShape(28.dp))
                .background(heroBg)
                .border(1.dp, Color.White.copy(alpha = if (isMono) 0.24f else 0.14f), RoundedCornerShape(28.dp))
                .yPressScaleClickable { showPhotoSheet = true }
        ) {
            YProfileAvatarBadge(
                displayName = displayName,
                avatarPath = settings.profileAvatarPath,
                size = 360.dp,
                modifier = Modifier.fillMaxSize(),
                shape = RoundedCornerShape(28.dp),
                showBorder = false,
                bgColor = Color.Transparent
            )
            // Top scrim for Back + Profile + Edit legibility
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .height(84.dp)
                    .background(Brush.verticalGradient(listOf(Color(0xAA000000), Color.Transparent)))
            )
            // Top overlay row: Back + "Profile" + single Edit icon
            Row(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.44f))
                        .border(1.dp, Color.White.copy(alpha = 0.20f), CircleShape)
                        .yPressScaleClickable { controller.handleBackPressed() },
                    contentAlignment = Alignment.Center
                ) {
                    androidx.compose.material3.Icon(
                        painter = androidx.compose.ui.res.painterResource(com.yplay.player.R.drawable.yp_back),
                        contentDescription = "Back",
                        tint = Color.White,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Text(
                    text = "Profile",
                    color = Color.White,
                    fontFamily = AunixDisplayFont,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.ExtraBold,
                    modifier = Modifier.weight(1f)
                )
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.44f))
                        .border(1.dp, Color.White.copy(alpha = 0.20f), CircleShape)
                        .yPressScaleClickable { showPhotoSheet = true },
                    contentAlignment = Alignment.Center
                ) {
                    EditPencilIcon(size = 17.dp, tint = Color.White)
                }
            }

            // Bottom gradient + Name & @username bottom-left + Tier badge bottom-right
            Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xCC000000), Color(0xF0000000))))
                    .padding(horizontal = 18.dp, vertical = 16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = displayName,
                        color = Color.White,
                        fontFamily = AunixDisplayFont,
                        fontSize = 24.sp,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "@$handle",
                        color = Color.White.copy(alpha = 0.78f),
                        fontSize = 13.sp,
                        maxLines = 1
                    )
                }
                YStatusPill(
                    text = "${xitrueSummary.rank.displayName.uppercase()} · ${xitrueSummary.rank.ordinal + 1}",
                    tone = YPillTone.WOOD
                )
            }
        }

        // 3 stat tiles (points, day streak, friends)
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            ProfileStatTile(intFmt.format(xitrueSummary.points), "points", Modifier.weight(1f))
            ProfileStatTile("${xitrueSummary.streakDays}", "day streak", Modifier.weight(1f))
            ProfileStatTile("$acceptedFriendsCount", "friends", Modifier.weight(1f))
        }

        // Next Tier progress bar card
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(24.dp))
                .background(p.surfaceSolid)
                .border(1.dp, p.border, RoundedCornerShape(24.dp))
                .yPressScaleClickable { controller.setShowXiTrueCard(true) }
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(9.dp)
        ) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(
                    text = if (xitrueSummary.nextRank != null) "Next: $nextRankTitle" else "Top rank unlocked",
                    color = p.textPrimary,
                    fontFamily = AunixDisplayFont,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.ExtraBold
                )
                Text(nextPtsText, color = p.textSecondary, fontFamily = AunixMonoFont, fontSize = 12.sp)
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(CircleShape)
                    .background(p.pill)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(tierFrac.coerceAtLeast(0.05f))
                        .height(6.dp)
                        .clip(CircleShape)
                        .background(if (isMono) Color.White else p.gold)
                )
            }
        }

        // Badges (Profile.png: Account info removed from card; opened via Edit icon; YouTube removed)
        YMenuGroupCard(cornerRadius = 24.dp) {
            YMenuRow(
                title = "Badges",
                subtitle = xitrueSummary.rank.displayName,
                badgeBg = if (isMono) p.pill else Color(0xFF32241B),
                badgeContent = { TrophyRankIcon(size = 18.dp, tint = if (isMono) Color.White else p.gold) },
                onClick = { controller.setShowXiTrueCard(true) }
            )
        }
    }

    if (showPhotoSheet) {
        ModalBottomSheet(onDismissRequest = { showPhotoSheet = false }, containerColor = p.surfaceSolid) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Profile photo & identity", color = p.textPrimary, style = MaterialTheme.typography.headlineSmall)
                YMenuGroupCard {
                    YSettingsNavRow(
                        title = "Edit local display name",
                        valueBadge = displayName,
                        onClick = { showPhotoSheet = false; showEditDialog = true }
                    )
                    YDivider()
                    YSettingsNavRow(
                        title = if (settings.profileAvatarPath.isNotBlank()) "Change avatar photo" else "Choose avatar photo",
                        valueBadge = "Pick",
                        onClick = {
                            showPhotoSheet = false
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
                                showPhotoSheet = false
                            }
                        )
                    }
                    YDivider()
                    YSettingsNavRow(
                        title = "Copy device User ID",
                        valueBadge = ui.userIdTag.ifBlank { "AUNIX" },
                        onClick = {
                            val id = ui.userIdTag.ifBlank { "AUNIX" }
                            clipboard.setText(AnnotatedString(id))
                            controller.showToast("Copied $id")
                        }
                    )
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    YSecondaryPill(
                        text = "Share PNG",
                        onClick = { showPhotoSheet = false; showSharePictureSheet = true },
                        modifier = Modifier.weight(1f)
                    )
                    YAccentButton(text = "Done", onClick = { showPhotoSheet = false }, modifier = Modifier.weight(1f))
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
            containerColor = p.surfaceSolid,
            titleContentColor = p.textPrimary,
            textContentColor = p.textSecondary,
            title = { Text("Edit profile", fontWeight = FontWeight.ExtraBold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(value = nameInput, onValueChange = { nameInput = it.take(28) }, singleLine = true, label = { Text("Display name") })
                    OutlinedTextField(value = handleInput, onValueChange = { handleInput = it.take(24) }, singleLine = true, label = { Text("Handle (optional)") })
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    controller.updateProfileIdentity(nameInput, handleInput)
                    showEditDialog = false
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { showEditDialog = false }) { Text("Cancel") } }
        )
    }
}

@Composable
private fun ProfileStatTile(value: String, label: String, modifier: Modifier = Modifier) {
    val p = LocalYPlayPalette.current
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .background(p.surface)
            .border(1.dp, p.border, RoundedCornerShape(18.dp))
            .padding(vertical = 13.dp, horizontal = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(value, color = p.textPrimary, fontFamily = AunixDisplayFont, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1)
        Text(label, color = p.textSecondary, fontSize = 11.sp, maxLines = 1)
    }
}
