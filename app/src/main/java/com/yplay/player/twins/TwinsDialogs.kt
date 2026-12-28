package com.yplay.player.twins

import android.content.ClipboardManager
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import com.yplay.player.ui.components.formatDurationSec
import com.yplay.player.ui.theme.LocalYPlayPalette

/** Reusable spring scale+fade+slide wrapper so OLED dialogs never pop in abruptly. */
@Composable
private fun TwinsAnimatedDialogCard(
    slideFromBottomPx: Float = 26f,
    content: @Composable () -> Unit
) {
    val progress = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        progress.animateTo(
            targetValue = 1f,
            animationSpec = spring(dampingRatio = 0.82f, stiffness = Spring.StiffnessMediumLow)
        )
    }
    Box(
        modifier = Modifier.graphicsLayer {
            val t = progress.value
            alpha = t.coerceIn(0f, 1f)
            val s = 0.94f + 0.06f * t
            scaleX = s
            scaleY = s
            translationY = (1f - t) * slideFromBottomPx
        }
    ) {
        content()
    }
}

/** Original pre-rendered XiTrue rank badge icon (wood -> crimson, no tier text name). */
@Composable
fun TwinsTierBadgeIcon(tierLevel: Int, size: Dp = 20.dp, modifier: Modifier = Modifier) {
    val ranks = com.yplay.player.data.XiTrueRank.entries
    val rank = ranks[(tierLevel - 1).coerceIn(0, ranks.lastIndex)]
    val bmp = com.yplay.player.ui.components.rememberRankBadgeBitmap(rank = rank, sizeDp = size)
    if (bmp != null) {
        androidx.compose.foundation.Image(
            bitmap = bmp,
            contentDescription = null,
            modifier = modifier.size(size)
        )
    } else {
        Box(modifier = modifier.size(size))
    }
}

/** Full-screen minimal avatar preview shown when tapping our own or a friend's PFP. */
@Composable
fun TwinsPfpViewerDialog(
    displayName: String,
    username: String = "",
    avatarUrl: String,
    cacheBustKey: Long = 0L,
    onDismiss: () -> Unit
) {
    val p = LocalYPlayPalette.current
    Dialog(
        onDismissRequest = onDismiss,
        properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color.Black.copy(alpha = 0.94f))
                .clickable(onClick = onDismiss)
                .padding(horizontal = 24.dp, vertical = 48.dp),
            contentAlignment = Alignment.Center
        ) {
            TwinsAnimatedDialogCard(slideFromBottomPx = 14f) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                    modifier = Modifier.clickable(enabled = false) {}
                ) {
                    TwinsAvatarPfp(
                        initials = displayName.firstOrNull()?.uppercaseChar()?.toString() ?: "Y",
                        localAvatarPath = avatarUrl,
                        size = 240.dp,
                        isSelf = false,
                        cacheBustKey = cacheBustKey
                    )
                    Text(
                        text = displayName,
                        color = Color.White,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                    if (username.isNotBlank()) {
                        Text(
                            text = "@$username",
                            color = Color(0xFFD4D4D8),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(p.pill)
                            .border(1.dp, p.border, RoundedCornerShape(999.dp))
                            .clickable(onClick = onDismiss)
                            .padding(horizontal = 20.dp, vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("Close", color = p.textPrimary, fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

/** Minimal action dialog when tapping your own PFP: View / Change / Remove. */
@Composable
fun TwinsAvatarOptionsDialog(
    hasAvatar: Boolean,
    onView: () -> Unit,
    onChange: () -> Unit,
    onRemove: () -> Unit,
    onDismiss: () -> Unit
) {
    val p = LocalYPlayPalette.current
    val onAccent = if (p.accent == Color.White) Color.Black else Color.White
    Dialog(onDismissRequest = onDismiss) {
        TwinsAnimatedDialogCard(slideFromBottomPx = 18f) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(22.dp))
                    .background(p.surfaceSolid)
                    .border(1.dp, p.border, RoundedCornerShape(22.dp))
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text("Profile Photo", color = p.textPrimary, fontSize = 15.5.sp, fontWeight = FontWeight.ExtraBold)
                if (hasAvatar) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(42.dp)
                            .clip(RoundedCornerShape(13.dp))
                            .background(p.pill)
                            .border(1.dp, p.border, RoundedCornerShape(13.dp))
                            .clickable {
                                onDismiss()
                                onView()
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Text("View Photo", color = p.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    }
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(42.dp)
                        .clip(RoundedCornerShape(13.dp))
                        .background(p.accent)
                        .clickable {
                            onDismiss()
                            onChange()
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Text(if (hasAvatar) "Change Photo" else "Add Photo", color = onAccent, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                }
                if (hasAvatar) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(42.dp)
                            .clip(RoundedCornerShape(13.dp))
                            .background(p.accentSoft)
                            .border(1.dp, p.border, RoundedCornerShape(13.dp))
                            .clickable {
                                onDismiss()
                                onRemove()
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Text("Remove Photo", color = p.destructiveText, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    }
                }
                Text(
                    text = "Cancel",
                    color = p.textSecondary,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier
                        .padding(top = 2.dp)
                        .clickable(onClick = onDismiss)
                )
            }
        }
    }
}

/** Neutral minimal Play icon for Queue popover. */
@Composable
fun TwinsPlayMiniIcon(tint: Color, size: Dp = 12.dp, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val path = Path().apply {
            moveTo(w * 0.24f, h * 0.16f)
            lineTo(w * 0.86f, h * 0.50f)
            lineTo(w * 0.24f, h * 0.84f)
            close()
        }
        drawPath(path, color = tint)
    }
}

/** Minimal Yes / No confirmation dialog used before every sensitive action. */
@Composable
fun TwinsConfirmDialog(
    title: String,
    confirmLabel: String = "Yes",
    dismissLabel: String = "No",
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    val p = LocalYPlayPalette.current
    Dialog(onDismissRequest = onDismiss) {
        TwinsAnimatedDialogCard(slideFromBottomPx = 18f) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(22.dp))
                .background(p.surfaceSolid)
                .border(1.dp, p.border, RoundedCornerShape(22.dp))
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = title,
                color = p.textPrimary,
                fontSize = 15.5.sp,
                fontWeight = FontWeight.ExtraBold,
                textAlign = TextAlign.Center
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(42.dp)
                        .clip(RoundedCornerShape(13.dp))
                        .background(p.pill)
                        .border(1.dp, p.border, RoundedCornerShape(13.dp))
                        .clickable(onClick = onDismiss),
                    contentAlignment = Alignment.Center
                ) {
                    Text(dismissLabel, color = p.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(42.dp)
                        .clip(RoundedCornerShape(13.dp))
                        .background(p.accent)
                        .clickable {
                            onDismiss()
                            onConfirm()
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = confirmLabel,
                        color = if (p.accent == Color.White) Color.Black else Color.White,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
        }
    }
}

/** Floating anchored Queue popover displayed right beside the `Queue · N` button. */
@Composable
fun TwinsQueuePopover(
    queue: List<TwinsLinkPreview>,
    onPlayNow: (TwinsLinkPreview) -> Unit,
    onRemove: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val p = LocalYPlayPalette.current
    Popup(
        alignment = Alignment.TopEnd,
        onDismissRequest = onDismiss,
        properties = PopupProperties(focusable = true)
    ) {
        val popAnim = remember { Animatable(0f) }
        LaunchedEffect(Unit) {
            popAnim.animateTo(1f, spring(dampingRatio = 0.84f, stiffness = Spring.StiffnessMedium))
        }
        Column(
            modifier = Modifier
                .padding(top = 42.dp, end = 6.dp)
                .graphicsLayer {
                    val t = popAnim.value
                    alpha = t.coerceIn(0f, 1f)
                    val s = 0.93f + 0.07f * t
                    scaleX = s
                    scaleY = s
                    translationY = (1f - t) * -10f
                }
                .width(276.dp)
                .heightIn(max = 280.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(p.surfaceSolid)
                .border(1.dp, p.border, RoundedCornerShape(18.dp))
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    TwinsQueueNavIcon(tint = p.accentText, size = 14.dp)
                    Text("Queue", color = p.textPrimary, fontSize = 13.5.sp, fontWeight = FontWeight.ExtraBold)
                }
                Box(
                    modifier = Modifier
                        .size(24.dp)
                        .clip(CircleShape)
                        .background(p.pill)
                        .clickable(onClick = onDismiss),
                    contentAlignment = Alignment.Center
                ) {
                    TwinsCloseIcon(tint = p.textSecondary, size = 11.dp)
                }
            }
            Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(p.divider))
            if (queue.isEmpty()) {
                Text(
                    text = "Empty",
                    color = p.textMuted,
                    fontSize = 12.sp,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(vertical = 14.dp)
                )
            } else {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    itemsIndexed(queue, key = { _, item -> item.url }) { idx, item ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(p.pill)
                                .padding(horizontal = 8.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text("${idx + 1}", color = p.textMuted, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = item.title,
                                    color = p.textPrimary,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (item.durationSec > 0L) {
                                    Text(
                                        text = formatDurationSec(item.durationSec),
                                        color = p.textSecondary,
                                        fontSize = 9.5.sp
                                    )
                                }
                            }
                            Box(
                                modifier = Modifier
                                    .size(24.dp)
                                    .clip(RoundedCornerShape(7.dp))
                                    .background(p.surfaceSolid)
                                    .border(1.dp, p.border, RoundedCornerShape(7.dp))
                                    .clickable {
                                        onPlayNow(item)
                                        onDismiss()
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                TwinsPlayMiniIcon(tint = p.textPrimary, size = 11.dp)
                            }
                            Box(
                                modifier = Modifier
                                    .size(24.dp)
                                    .clip(RoundedCornerShape(7.dp))
                                    .background(p.accentSoft)
                                    .clickable { onRemove(item.url) },
                                contentAlignment = Alignment.Center
                            ) {
                                TwinsCloseIcon(tint = p.accentText, size = 10.dp)
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Tappable User Profile dialog/sheet with Y-Play crimson glow:
 * - Compact rank badge icon only (no tier text name).
 * - Friend watch streak pill (`🔥 Nd streak`) for accepted friends.
 * - `Mute` / `Kick` / `Ban` shown ONLY when `inRoom == true` (never from Friends list).
 * - No Report button. UUID stays hidden unless accepted friend.
 */
@Composable
fun TwinsUserProfileDialog(
    displayName: String,
    username: String,
    avatarUrl: String,
    statusLabel: String,
    isOnline: Boolean,
    tierLevel: Int,
    streakDays: Int,
    relationship: String, // "none" | "pending" | "friends"
    inRoom: Boolean,
    isHostViewer: Boolean,
    onDismiss: () -> Unit,
    onAddOrRemoveFriend: () -> Unit,
    onInvite: () -> Unit,
    onMute: () -> Unit = {},
    onKick: () -> Unit = {},
    onBan: () -> Unit = {},
    onBlock: () -> Unit
) {
    val p = LocalYPlayPalette.current
    var pendingConfirm by remember { mutableStateOf<Pair<String, () -> Unit>?>(null) }
    var showFullPfp by remember { mutableStateOf(false) }

    // Approved 28_FriendProfile.png matching My Profile hero layout 1:1
    Dialog(onDismissRequest = onDismiss) {
        TwinsAnimatedDialogCard(slideFromBottomPx = 18f) {
        val isMono = p.accent == Color.White
        val heroBrush = when {
            isMono -> Brush.verticalGradient(listOf(Color(0xFF232326), Color(0xFF101012)))
            isOnline -> Brush.radialGradient(listOf(Color(0xFF0E4D2C), Color(0xFF082214), Color(0xFF0D0D10)))
            else -> Brush.radialGradient(listOf(Color(0xFF5C111E), Color(0xFF24090F), Color(0xFF0D0D10)))
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(26.dp))
                .background(p.surfaceSolid)
                .border(1.dp, if (isMono) p.border else Color.White.copy(alpha = 0.14f), RoundedCornerShape(26.dp))
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Full-width hero banner matching My Profile
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(190.dp)
                    .clip(RoundedCornerShape(22.dp))
                    .background(heroBrush)
                    .border(1.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(22.dp))
            ) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(10.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.36f))
                        .border(1.dp, Color.White.copy(alpha = 0.18f), CircleShape)
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = "● $statusLabel",
                        color = if (isOnline && !isMono) Color(0xFF4ADE80) else Color.White,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
                Box(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(bottom = 22.dp)
                        .clickable { showFullPfp = true }
                ) {
                    TwinsAvatarPfp(
                        initials = displayName.firstOrNull()?.uppercaseChar()?.toString() ?: "A",
                        localAvatarPath = avatarUrl,
                        size = 76.dp,
                        isSelf = false
                    )
                }
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xCC000000))))
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Bottom
                ) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                        Text(
                            text = displayName,
                            color = Color.White,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = if (username.isNotBlank()) "@$username · Tap photo to view" else "Tap photo to view",
                            color = Color.White.copy(alpha = 0.72f),
                            fontSize = 11.sp,
                            maxLines = 1
                        )
                    }
                    TwinsTierBadgeIcon(tierLevel = tierLevel, size = 20.dp)
                }
            }

            // 3 stat tiles matching My Profile
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FriendStatMini("Tier ${tierLevel.coerceAtLeast(1)}", "rank", Modifier.weight(1f))
                FriendStatMini("${streakDays}d", "streak", Modifier.weight(1f))
                FriendStatMini(if (relationship == "friends") "Friend" else statusLabel, "status", Modifier.weight(1f))
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val friendLabel = when (relationship) {
                    "friends" -> "Remove friend"
                    "pending" -> "Pending"
                    else -> "Add friend"
                }
                val friendBg = when (relationship) {
                    "friends" -> p.accent.copy(alpha = 0.14f)
                    "pending" -> p.pill
                    else -> p.accent
                }
                val friendFg = when (relationship) {
                    "friends" -> p.destructiveText
                    "pending" -> p.textPrimary
                    else -> if (isMono) Color.Black else Color.White
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(42.dp)
                        .clip(RoundedCornerShape(13.dp))
                        .background(friendBg)
                        .clickable {
                            when (relationship) {
                                "friends" -> pendingConfirm = "Remove $displayName as friend?" to {
                                    onAddOrRemoveFriend()
                                    onDismiss()
                                }
                                "pending" -> pendingConfirm = "Cancel request to $displayName?" to {
                                    onAddOrRemoveFriend()
                                }
                                else -> onAddOrRemoveFriend()
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Text(friendLabel, color = friendFg, fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(42.dp)
                        .clip(RoundedCornerShape(13.dp))
                        .background(p.pill)
                        .border(1.dp, p.border, RoundedCornerShape(13.dp))
                        .clickable {
                            pendingConfirm = "Invite $displayName to TWINS?" to {
                                onInvite()
                                onDismiss()
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Text("Invite", color = p.textPrimary, fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                }
            }

            if (inRoom) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(36.dp)
                            .clip(RoundedCornerShape(11.dp))
                            .background(p.pill)
                            .border(1.dp, p.border, RoundedCornerShape(11.dp))
                            .clickable {
                                pendingConfirm = "Mute $displayName?" to onMute
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Text("Mute", color = p.textPrimary, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                    }
                    if (isHostViewer) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(36.dp)
                                .clip(RoundedCornerShape(11.dp))
                                .background(p.pill)
                                .border(1.dp, p.border, RoundedCornerShape(11.dp))
                                .clickable {
                                    pendingConfirm = "Kick $displayName?" to {
                                        onKick()
                                        onDismiss()
                                    }
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Text("Kick", color = p.textPrimary, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                        }
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(36.dp)
                                .clip(RoundedCornerShape(11.dp))
                                .background(p.accentSoft)
                                .clickable {
                                    pendingConfirm = "Ban $displayName?" to {
                                        onBan()
                                        onDismiss()
                                    }
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Text("Ban", color = p.destructiveText, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(36.dp)
                        .clip(RoundedCornerShape(11.dp))
                        .background(p.pill)
                        .clickable(onClick = onDismiss),
                    contentAlignment = Alignment.Center
                ) {
                    Text("Close", color = p.textSecondary, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(36.dp)
                        .clip(RoundedCornerShape(11.dp))
                        .background(p.accent.copy(alpha = 0.09f))
                        .border(1.dp, p.accent.copy(alpha = 0.28f), RoundedCornerShape(11.dp))
                        .clickable {
                            pendingConfirm = "Block $displayName?" to {
                                onBlock()
                                onDismiss()
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Text("Block", color = p.destructiveText, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
        }
    }

    if (showFullPfp) {
        TwinsPfpViewerDialog(
            displayName = displayName,
            username = username,
            avatarUrl = avatarUrl,
            onDismiss = { showFullPfp = false }
        )
    }

    pendingConfirm?.let { (title, action) ->
        TwinsConfirmDialog(
            title = title,
            onDismiss = { pendingConfirm = null },
            onConfirm = action
        )
    }
}

@Composable
private fun FriendStatMini(value: String, label: String, modifier: Modifier = Modifier) {
    val p = LocalYPlayPalette.current
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(p.pill)
            .border(1.dp, p.border, RoundedCornerShape(14.dp))
            .padding(vertical = 9.dp, horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(1.dp)
    ) {
        Text(value, color = p.textPrimary, fontSize = 13.5.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1)
        Text(label, color = p.textMuted, fontSize = 10.sp, maxLines = 1)
    }
}

/** 3-Step In-App Reset Password OTP dialog: Email -> Paste code -> New Password. */
@Composable
fun TwinsResetPasswordDialog(
    initialEmail: String = "",
    onSendCode: (email: String, onSent: (Boolean, String?) -> Unit) -> Unit,
    onVerifyCode: (email: String, code: String, onToken: (String?, String?) -> Unit) -> Unit,
    onUpdatePassword: (token: String, newPassword: String, onDone: (Boolean, String?) -> Unit) -> Unit,
    onDismiss: () -> Unit
) {
    val p = LocalYPlayPalette.current
    val ctx = LocalContext.current
    var step by remember { mutableIntStateOf(1) }
    var email by remember { mutableStateOf(initialEmail) }
    var code by remember { mutableStateOf("") }
    var recoveryToken by remember { mutableStateOf("") }
    var pw1 by remember { mutableStateOf("") }
    var pw2 by remember { mutableStateOf("") }
    var err by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var resendCooldown by remember { mutableIntStateOf(0) }

    LaunchedEffect(resendCooldown) {
        if (resendCooldown > 0) {
            kotlinx.coroutines.delay(1_000L)
            resendCooldown -= 1
        }
    }

    val onAccent = if (p.accent == Color.White) Color.Black else Color.White
    val bgBrush = if (p.accent == Color.White) Brush.verticalGradient(listOf(Color(0xFF1E1E1E), p.surfaceSolid))
        else Brush.verticalGradient(listOf(Color(0xFF17131A), p.surfaceSolid))
    Dialog(onDismissRequest = { if (!busy) onDismiss() }) {
        TwinsAnimatedDialogCard(slideFromBottomPx = 22f) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(22.dp))
                .background(bgBrush)
                .border(1.dp, p.border, RoundedCornerShape(22.dp))
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Reset Password", color = p.textPrimary, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold)
                Text("$step / 3", color = p.textSecondary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            }

            when (step) {
                1 -> {
                    BasicTextField(
                        value = email,
                        onValueChange = { email = it; err = "" },
                        singleLine = true,
                        textStyle = TextStyle(color = p.textPrimary, fontSize = 13.5.sp),
                        cursorBrush = SolidColor(p.accent),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(p.pill)
                            .border(1.dp, p.border, RoundedCornerShape(12.dp))
                            .padding(horizontal = 12.dp, vertical = 11.dp),
                        decorationBox = { inner ->
                            if (email.isEmpty()) Text("Email", color = p.textMuted, fontSize = 13.5.sp)
                            inner()
                        }
                    )
                    if (err.isNotBlank()) Text(err, color = p.destructiveText, fontSize = 11.sp)
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Box(
                            modifier = Modifier.weight(1f).height(42.dp).clip(RoundedCornerShape(13.dp)).background(p.pill).clickable { onDismiss() },
                            contentAlignment = Alignment.Center
                        ) { Text("Cancel", color = p.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold) }
                        Box(
                            modifier = Modifier.weight(1f).height(42.dp).clip(RoundedCornerShape(13.dp)).background(p.accent)
                                .clickable(enabled = !busy) {
                                    val clean = email.trim()
                                    if (!TwinsAuthStore.isValidEmail(clean)) { err = "Enter a valid email"; return@clickable }
                                    busy = true
                                    onSendCode(clean) { ok, msg ->
                                        busy = false
                                        if (ok) {
                                            err = ""
                                            resendCooldown = 45
                                            step = 2
                                        } else {
                                            err = msg?.takeIf { it.isNotBlank() } ?: "Could not send code"
                                        }
                                    }
                                },
                            contentAlignment = Alignment.Center
                        ) { Text(if (busy) "Sending..." else "Send Code", color = onAccent, fontSize = 13.sp, fontWeight = FontWeight.Bold) }
                    }
                }
                2 -> {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        BasicTextField(
                            value = code,
                            onValueChange = { code = it.filter(Char::isDigit).take(6); err = "" },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            textStyle = TextStyle(color = p.textPrimary, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center, letterSpacing = 6.sp),
                            cursorBrush = SolidColor(p.accent),
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(12.dp))
                                .background(p.pill)
                                .border(1.dp, p.border, RoundedCornerShape(12.dp))
                                .padding(horizontal = 10.dp, vertical = 11.dp),
                            decorationBox = { inner ->
                                if (code.isEmpty()) Text("000000", color = p.textMuted, fontSize = 15.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                                inner()
                            }
                        )
                        Box(
                            modifier = Modifier
                                .height(42.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(p.pill)
                                .border(1.dp, p.border, RoundedCornerShape(12.dp))
                                .clickable {
                                    val cm = ctx.getSystemService(ClipboardManager::class.java)
                                    val clipText = cm?.primaryClip?.takeIf { it.itemCount > 0 }
                                        ?.getItemAt(0)?.coerceToText(ctx)?.toString().orEmpty()
                                    val pasted = clipText.filter(Char::isDigit).take(6)
                                    if (pasted.isNotEmpty()) code = pasted
                                }
                                .padding(horizontal = 12.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("Paste", color = p.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(
                            text = if (resendCooldown > 0) "Resend (${resendCooldown}s)" else "Resend",
                            color = if (resendCooldown > 0) p.textMuted else p.accentText,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.clickable(enabled = !busy && resendCooldown == 0) {
                                busy = true
                                onSendCode(email.trim()) { ok, msg ->
                                    busy = false
                                    if (ok) {
                                        err = ""
                                        resendCooldown = 45
                                    } else {
                                        err = msg?.takeIf { it.isNotBlank() } ?: "Could not resend"
                                    }
                                }
                            }
                        )
                        Text("6-digit code", color = p.textSecondary, fontSize = 11.sp)
                    }
                    if (err.isNotBlank()) Text(err, color = p.destructiveText, fontSize = 11.sp)
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Box(
                            modifier = Modifier.weight(1f).height(42.dp).clip(RoundedCornerShape(13.dp)).background(p.pill).clickable { step = 1 },
                            contentAlignment = Alignment.Center
                        ) { Text("Back", color = p.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold) }
                        Box(
                            modifier = Modifier.weight(1f).height(42.dp).clip(RoundedCornerShape(13.dp)).background(p.accent)
                                .clickable(enabled = !busy) {
                                    if (code.length != 6) { err = "Enter 6 digits"; return@clickable }
                                    busy = true
                                    onVerifyCode(email.trim(), code) { tok, msg ->
                                        busy = false
                                        if (!tok.isNullOrBlank()) {
                                            err = ""
                                            recoveryToken = tok
                                            step = 3
                                        } else {
                                            err = msg?.takeIf { it.isNotBlank() } ?: "Invalid code"
                                        }
                                    }
                                },
                            contentAlignment = Alignment.Center
                        ) { Text(if (busy) "Checking..." else "Verify", color = onAccent, fontSize = 13.sp, fontWeight = FontWeight.Bold) }
                    }
                }
                else -> {
                    BasicTextField(
                        value = pw1,
                        onValueChange = { pw1 = it; err = "" },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        textStyle = TextStyle(color = p.textPrimary, fontSize = 13.5.sp),
                        cursorBrush = SolidColor(p.accent),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(p.pill)
                            .border(1.dp, p.border, RoundedCornerShape(12.dp))
                            .padding(horizontal = 12.dp, vertical = 11.dp),
                        decorationBox = { inner ->
                            if (pw1.isEmpty()) Text("New password", color = p.textMuted, fontSize = 13.5.sp)
                            inner()
                        }
                    )
                    BasicTextField(
                        value = pw2,
                        onValueChange = { pw2 = it; err = "" },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        textStyle = TextStyle(color = p.textPrimary, fontSize = 13.5.sp),
                        cursorBrush = SolidColor(p.accent),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(p.pill)
                            .border(1.dp, p.border, RoundedCornerShape(12.dp))
                            .padding(horizontal = 12.dp, vertical = 11.dp),
                        decorationBox = { inner ->
                            if (pw2.isEmpty()) Text("Confirm password", color = p.textMuted, fontSize = 13.5.sp)
                            inner()
                        }
                    )
                    if (err.isNotBlank()) Text(err, color = p.destructiveText, fontSize = 11.sp)
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Box(
                            modifier = Modifier.weight(1f).height(42.dp).clip(RoundedCornerShape(13.dp)).background(p.pill).clickable { onDismiss() },
                            contentAlignment = Alignment.Center
                        ) { Text("Cancel", color = p.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold) }
                        Box(
                            modifier = Modifier.weight(1f).height(42.dp).clip(RoundedCornerShape(13.dp)).background(p.accent)
                                .clickable(enabled = !busy) {
                                    when {
                                        pw1.length < 6 -> err = "Min 6 characters"
                                        pw1 != pw2 -> err = "Passwords differ"
                                        else -> {
                                            busy = true
                                            onUpdatePassword(recoveryToken, pw1) { ok, msg ->
                                                busy = false
                                                if (ok) onDismiss() else err = msg?.takeIf { it.isNotBlank() } ?: "Update failed"
                                            }
                                        }
                                    }
                                },
                            contentAlignment = Alignment.Center
                        ) { Text(if (busy) "Saving..." else "Update", color = onAccent, fontSize = 13.sp, fontWeight = FontWeight.Bold) }
                    }
                }
            }
        }
        }
    }
}

/** Delete Account modal requiring exact `@username` match before enabling Delete. */
@Composable
fun TwinsDeleteAccountDialog(
    expectedUsername: String,
    onDismiss: () -> Unit,
    onConfirmDelete: () -> Unit
) {
    val p = LocalYPlayPalette.current
    val required = expectedUsername.trim().removePrefix("@").lowercase()
    var typed by remember { mutableStateOf("") }
    val matches = required.isNotBlank() && typed.trim().removePrefix("@").lowercase() == required

    val onAccent = if (p.accent == Color.White) Color.Black else Color.White
    val delBg = if (p.accent == Color.White) Brush.verticalGradient(listOf(Color(0xFF222222), p.surfaceSolid))
        else Brush.verticalGradient(listOf(Color(0xFF1F1014), p.surfaceSolid))
    Dialog(onDismissRequest = onDismiss) {
        TwinsAnimatedDialogCard(slideFromBottomPx = 18f) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(22.dp))
                .background(delBg)
                .border(1.dp, if (p.accent == Color.White) p.border else p.accent.copy(alpha = 0.45f), RoundedCornerShape(22.dp))
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("Delete Account", color = p.destructiveText, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold)
            Text(
                text = "Type $required to confirm.",
                color = p.textSecondary,
                fontSize = 12.5.sp
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(p.pill)
                    .border(1.dp, p.border, RoundedCornerShape(12.dp))
                    .padding(horizontal = 12.dp, vertical = 11.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text("@", color = p.textMuted, fontSize = 13.5.sp, fontWeight = FontWeight.Bold)
                BasicTextField(
                    value = typed,
                    onValueChange = { typed = it },
                    singleLine = true,
                    textStyle = TextStyle(color = p.textPrimary, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold),
                    cursorBrush = SolidColor(p.accent),
                    modifier = Modifier.weight(1f),
                    decorationBox = { inner ->
                        if (typed.isEmpty()) Text(required.ifBlank { "username" }, color = p.textMuted, fontSize = 13.5.sp)
                        inner()
                    }
                )
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(
                    modifier = Modifier.weight(1f).height(42.dp).clip(RoundedCornerShape(13.dp)).background(p.pill).clickable(onClick = onDismiss),
                    contentAlignment = Alignment.Center
                ) { Text("Cancel", color = p.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold) }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(42.dp)
                        .clip(RoundedCornerShape(13.dp))
                        .background(p.accent.copy(alpha = if (matches) 1f else 0.35f))
                        .clickable(enabled = matches) {
                            onDismiss()
                            onConfirmDelete()
                        },
                    contentAlignment = Alignment.Center
                ) { Text("Delete", color = onAccent, fontSize = 13.sp, fontWeight = FontWeight.Bold) }
            }
        }
        }
    }
}

/** Shown when DB constraint enforces 1 active hosted room per user. */
@Composable
fun TwinsRoomConflictDialog(
    onStay: () -> Unit,
    onLeaveAndCreate: () -> Unit
) {
    val p = LocalYPlayPalette.current
    val onAccent = if (p.accent == Color.White) Color.Black else Color.White
    Dialog(onDismissRequest = onStay) {
        TwinsAnimatedDialogCard(slideFromBottomPx = 18f) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(22.dp))
                    .background(p.surfaceSolid)
                    .border(1.dp, p.border, RoundedCornerShape(22.dp))
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("Already hosting a room", color = p.textPrimary, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold)
                Text(
                    text = "Only one active hosted room is allowed per account.",
                    color = p.textSecondary,
                    fontSize = 12.5.sp
                )
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(
                        modifier = Modifier.weight(1f).height(42.dp).clip(RoundedCornerShape(13.dp)).background(p.pill).clickable(onClick = onStay),
                        contentAlignment = Alignment.Center
                    ) { Text("Stay", color = p.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold) }
                    Box(
                        modifier = Modifier.weight(1f).height(42.dp).clip(RoundedCornerShape(13.dp)).background(p.accent).clickable(onClick = onLeaveAndCreate),
                        contentAlignment = Alignment.Center
                    ) { Text("Leave & Create", color = onAccent, fontSize = 13.sp, fontWeight = FontWeight.Bold) }
                }
            }
        }
    }
}

/** Shown when the active host tries to exit a room: Pass Host / Stay / End Room. */
@Composable
fun TwinsHostExitDialog(
    nextHostName: String?,
    onPassHostAndLeave: () -> Unit,
    onStay: () -> Unit,
    onEndRoom: () -> Unit
) {
    val p = LocalYPlayPalette.current
    val onAccent = if (p.accent == Color.White) Color.Black else Color.White
    Dialog(onDismissRequest = onStay) {
        TwinsAnimatedDialogCard(slideFromBottomPx = 18f) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(22.dp))
                    .background(p.surfaceSolid)
                    .border(1.dp, p.border, RoundedCornerShape(22.dp))
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Leave as Host?", color = p.textPrimary, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold)
                if (!nextHostName.isNullOrBlank()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(42.dp)
                            .clip(RoundedCornerShape(13.dp))
                            .background(p.accent)
                            .clickable(onClick = onPassHostAndLeave),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("Pass Host to $nextHostName & Leave", color = onAccent, fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                    }
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(
                        modifier = Modifier.weight(1f).height(42.dp).clip(RoundedCornerShape(13.dp)).background(p.pill).clickable(onClick = onStay),
                        contentAlignment = Alignment.Center
                    ) { Text("Stay", color = p.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold) }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(42.dp)
                            .clip(RoundedCornerShape(13.dp))
                            .background(p.accentSoft)
                            .border(1.dp, p.accent.copy(alpha = 0.35f), RoundedCornerShape(13.dp))
                            .clickable(onClick = onEndRoom),
                        contentAlignment = Alignment.Center
                    ) { Text("End Room", color = p.destructiveText, fontSize = 13.sp, fontWeight = FontWeight.Bold) }
                }
            }
        }
    }
}
