package com.yplay.player.twins

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yplay.player.ui.components.YAccentButton
import com.yplay.player.ui.components.YProgressThumbnail
import com.yplay.player.ui.components.YSecondaryPill
import com.yplay.player.ui.components.formatDurationSec
import com.yplay.player.ui.theme.LocalYPlayPalette
import com.yplay.player.ui.theme.YTokens
import kotlin.math.roundToInt

private val MAX_PEOPLE_OPTIONS = listOf(2, 4, 6, 8, 12)

@Composable
private fun TwinsEyeIcon(visible: Boolean, tint: Color, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier.size(18.dp)) {
        val w = size.width
        val h = size.height
        val sw = 1.8.dp.toPx()
        drawOval(
            color = tint,
            topLeft = Offset(w * 0.1f, h * 0.25f),
            size = Size(w * 0.8f, h * 0.5f),
            style = Stroke(width = sw)
        )
        drawCircle(color = tint, radius = w * 0.11f, center = Offset(w * 0.5f, h * 0.5f))
        if (!visible) {
            drawLine(
                color = tint,
                start = Offset(w * 0.18f, h * 0.18f),
                end = Offset(w * 0.82f, h * 0.82f),
                strokeWidth = sw,
                cap = StrokeCap.Round
            )
        }
    }
}

@Composable
private fun TwinsLockIcon(tint: Color, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier.size(28.dp)) {
        val w = size.width
        val h = size.height
        val sw = 1.8.dp.toPx()
        val stroke = Stroke(width = sw, cap = StrokeCap.Round, join = StrokeJoin.Round)

        fun buildHeart(cx: Float, cy: Float, scale: Float): Path {
            return Path().apply {
                moveTo(cx, cy + 5.6f * scale)
                cubicTo(
                    cx - 7.8f * scale, cy + 0.6f * scale,
                    cx - 7.6f * scale, cy - 5.8f * scale,
                    cx - 3.6f * scale, cy - 5.8f * scale
                )
                cubicTo(
                    cx - 1.5f * scale, cy - 5.8f * scale,
                    cx - 0.4f * scale, cy - 4.4f * scale,
                    cx, cy - 3.2f * scale
                )
                cubicTo(
                    cx + 0.4f * scale, cy - 4.4f * scale,
                    cx + 1.5f * scale, cy - 5.8f * scale,
                    cx + 3.6f * scale, cy - 5.8f * scale
                )
                cubicTo(
                    cx + 7.6f * scale, cy - 5.8f * scale,
                    cx + 7.8f * scale, cy + 0.6f * scale,
                    cx, cy + 5.6f * scale
                )
                close()
            }
        }

        val heartScale = w / 19f
        val backHeart = buildHeart(cx = w * 0.37f, cy = h * 0.46f, scale = heartScale)
        val frontHeart = buildHeart(cx = w * 0.63f, cy = h * 0.56f, scale = heartScale)

        // Bold layered depth filling the icon box cleanly
        drawPath(path = backHeart, color = tint.copy(alpha = 0.24f))
        drawPath(path = backHeart, color = tint.copy(alpha = 0.78f), style = stroke)
        drawPath(path = frontHeart, color = tint.copy(alpha = 0.38f))
        drawPath(path = frontHeart, color = tint, style = stroke)
    }
}

/**
 * Minimal, zero-emoji entry dialog for **TWINS — by Y Play**:
 * Popup -> Create Room (auto code, password w/ eye, max people) or Join Room.
 */
@Composable
fun TwinsRoomDialog(
    roomState: TwinsRoomState,
    defaultDisplayName: String,
    onHostRoom: (roomName: String, password: String, maxPeople: Int) -> Unit,
    onJoinRoom: (hostIp: String, port: Int, salt: String, code: String, password: String) -> Unit,
    onLeaveRoom: () -> Unit,
    onDismiss: () -> Unit,
    sessions: List<TwinsSessionRecord> = emptyList(),
    onDeleteSession: (String) -> Unit = {},
    onClearSessions: () -> Unit = {}
) {
    val p = LocalYPlayPalette.current
    var mode by remember { mutableStateOf("menu") } // menu | create | join
    var useOnlineRelay by remember { mutableStateOf(false) }
    val onlineRelayConfigured = remember {
        TwinsSupabaseConfig(
            projectUrl = com.yplay.player.BuildConfig.SUPABASE_URL,
            anonKey = com.yplay.player.BuildConfig.SUPABASE_ANON_KEY
        ).isConfigured
    }
    var roomName by remember { mutableStateOf("Movie Night") }
    var password by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }
    var maxPeople by remember { mutableIntStateOf(6) }
    var roomCode by remember { mutableStateOf("") }
    var hostIp by remember { mutableStateOf("") }
    var hostPort by remember { mutableStateOf("") }
    var hostSalt by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = { if (!roomState.isLockedInRoom) onDismiss() },
        containerColor = p.surfaceSolid,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(30.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(p.accentSoft),
                    contentAlignment = Alignment.Center
                ) {
                    TwinsLockIcon(tint = p.accentText)
                }
                Text(
                    text = when {
                        roomState.active -> "TWINS · ${roomState.roomCode}"
                        mode == "create" -> "Create Room"
                        mode == "join" -> "Join Room"
                        mode == "history" -> "Sessions"
                        else -> "TWINS — by Y Play"
                    },
                    color = p.textPrimary,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        },
        text = {
            val viewKey = if (roomState.active) "lobby" else mode
            AnimatedContent(
                targetState = viewKey,
                transitionSpec = {
                    (fadeIn(tween(180)) + slideInHorizontally(spring(stiffness = Spring.StiffnessMediumLow)) { it / 6 }) togetherWith
                        (fadeOut(tween(130)) + slideOutHorizontally(tween(140)) { -it / 6 })
                },
                label = "twins_dialog_step"
            ) { step ->
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (step == "lobby") {
                        if (roomState.countdownSeconds > 0) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(p.accentSoft)
                                    .padding(vertical = 12.dp, horizontal = 14.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = "${roomState.countdownSeconds}",
                                    color = p.accentText,
                                    fontSize = 30.sp,
                                    fontWeight = FontWeight.ExtraBold
                                )
                                Text(
                                    text = "Starting together · locked in room",
                                    color = p.textSecondary,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        } else {
                            Text(
                                text = "${roomState.roomName} · ${roomState.peerCount} live",
                                color = p.textPrimary,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "Host: ${roomState.hostAddress}:${roomState.port}",
                                color = p.textSecondary,
                                fontSize = 12.sp
                            )
                            Text(
                                text = "Share code ${roomState.roomCode} + password separately.",
                                color = p.textMuted,
                                fontSize = 11.sp
                            )
                        }
                    } else when (step) {
                        "create" -> {
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                listOf(false to "Wi-Fi LAN", true to "Online E2EE").forEach { (online, label) ->
                                    val selected = useOnlineRelay == online
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(32.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(if (selected) p.accentSoft else p.input)
                                            .border(1.dp, if (selected) p.accent.copy(alpha = 0.5f) else p.border, RoundedCornerShape(10.dp))
                                            .clickable { useOnlineRelay = online },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = label,
                                            color = if (selected) p.accentText else p.textSecondary,
                                            fontSize = 11.5.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }
                            if (useOnlineRelay && !onlineRelayConfigured) {
                                Text(
                                    text = "Online relay keys not set in local.properties yet — using Wi-Fi LAN.",
                                    color = p.textMuted,
                                    fontSize = 10.5.sp
                                )
                            }
                            TwinsField(
                                label = "Room name",
                                value = roomName,
                                onValueChange = { roomName = it },
                                placeholder = "Movie Night"
                            )
                            TwinsPasswordField(
                                label = "Password (min 4 chars)",
                                value = password,
                                visible = showPassword,
                                onToggleVisible = { showPassword = !showPassword },
                                onValueChange = { password = it }
                            )
                            Text("Max people", color = p.textSecondary, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                MAX_PEOPLE_OPTIONS.forEach { cap ->
                                    val selected = maxPeople == cap
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(34.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(if (selected) p.accent else p.input)
                                            .border(1.dp, if (selected) Color.Transparent else p.border, RoundedCornerShape(10.dp))
                                            .clickable { maxPeople = cap },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = "$cap",
                                            color = if (selected) Color.White else p.textSecondary,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }
                        }
                        "join" -> {
                            TwinsField(
                                label = "Room code",
                                value = roomCode,
                                onValueChange = { roomCode = it.uppercase().take(6) },
                                placeholder = "YP84K2"
                            )
                            TwinsField(
                                label = "Host IP & port",
                                value = if (hostPort.isNotBlank()) "$hostIp:$hostPort" else hostIp,
                                onValueChange = { raw ->
                                    val parts = raw.trim().split(":")
                                    hostIp = parts.getOrNull(0).orEmpty()
                                    hostPort = parts.getOrNull(1).orEmpty()
                                },
                                placeholder = "192.168.1.12:44556"
                            )
                            TwinsPasswordField(
                                label = "Password",
                                value = password,
                                visible = showPassword,
                                onToggleVisible = { showPassword = !showPassword },
                                onValueChange = { password = it }
                            )
                        }
                        "history" -> {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "On-device only · no chat saved",
                                    color = p.textMuted,
                                    fontSize = 11.sp
                                )
                                if (sessions.isNotEmpty()) {
                                    Text(
                                        text = "Clear all",
                                        color = p.accentText,
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.clickable(onClick = onClearSessions)
                                    )
                                }
                            }
                            if (sessions.isEmpty()) {
                                Box(
                                    modifier = Modifier.fillMaxWidth().padding(vertical = 20.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text("No sessions yet", color = p.textMuted, fontSize = 12.sp)
                                }
                            } else {
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    sessions.take(6).forEach { rec ->
                                        var offsetX by remember(rec.id) { mutableFloatStateOf(0f) }
                                        val animX by animateFloatAsState(
                                            targetValue = offsetX,
                                            animationSpec = spring(stiffness = Spring.StiffnessMedium),
                                            label = "twins_hist_swipe"
                                        )
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(12.dp))
                                                .background(p.accent)
                                        ) {
                                            Text(
                                                text = "Delete",
                                                color = Color.White,
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.Bold,
                                                modifier = Modifier.align(Alignment.CenterEnd).padding(end = 12.dp)
                                            )
                                            Row(
                                                modifier = Modifier
                                                    .offset { IntOffset(animX.roundToInt(), 0) }
                                                    .fillMaxWidth()
                                                    .background(p.input)
                                                    .pointerInput(rec.id) {
                                                        detectHorizontalDragGestures(
                                                            onDragEnd = {
                                                                if (offsetX < -120f) onDeleteSession(rec.id)
                                                                else offsetX = 0f
                                                            },
                                                            onHorizontalDrag = { _, drag ->
                                                                offsetX = (offsetX + drag).coerceAtMost(0f)
                                                            }
                                                        )
                                                    }
                                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.SpaceBetween
                                            ) {
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(rec.roomName, color = p.textPrimary, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                    Text("${formatDurationSec(rec.durationSec)} · ${rec.peerCount} live", color = p.textMuted, fontSize = 10.5.sp)
                                                }
                                                Text(
                                                    text = if (rec.mode.contains("Online", true)) "Online" else "LAN",
                                                    color = p.textSecondary,
                                                    fontSize = 10.sp,
                                                    fontWeight = FontWeight.SemiBold
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        else -> {
                            Text(
                                text = "Private watch room over Wi-Fi or hotspot. Auto code, locked by password.",
                                color = p.textSecondary,
                                fontSize = 13.sp
                            )
                            Text(
                                text = "View sessions history",
                                color = p.accentText,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.clickable { mode = "history" }
                            )
                            if (roomState.error.isNotBlank()) {
                                Text(roomState.error, color = p.destructiveText, fontSize = 12.sp)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            when {
                roomState.active -> YAccentButton(text = "Leave Room", onClick = { onLeaveRoom(); onDismiss() })
                mode == "create" -> YAccentButton(
                    text = "Start Room",
                    onClick = { onHostRoom(roomName, password, maxPeople) }
                )
                mode == "join" -> YAccentButton(
                    text = "Join Room",
                    onClick = {
                        onJoinRoom(
                            hostIp.trim(),
                            hostPort.toIntOrNull() ?: 0,
                            hostSalt,
                            roomCode.trim(),
                            password
                        )
                    }
                )
                mode == "history" -> YAccentButton(text = "Done", onClick = { mode = "menu" })
                else -> YAccentButton(text = "Create Room", onClick = { mode = "create" })
            }
        },
        dismissButton = {
            when {
                roomState.active -> YSecondaryPill(text = "Close", onClick = onDismiss)
                mode == "menu" -> YSecondaryPill(text = "Join Room", onClick = { mode = "join" })
                else -> YSecondaryPill(text = "Back", onClick = { mode = "menu" })
            }
        }
    )
}

@Composable
private fun TwinsField(
    label: String,
    value: String,
    placeholder: String,
    onValueChange: (String) -> Unit
) {
    val p = LocalYPlayPalette.current
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(label, color = p.textSecondary, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(42.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(p.input)
                .border(1.dp, p.border, RoundedCornerShape(12.dp))
                .padding(horizontal = 12.dp),
            contentAlignment = Alignment.CenterStart
        ) {
            if (value.isEmpty()) {
                Text(placeholder, color = p.textMuted, fontSize = 13.sp)
            }
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = true,
                textStyle = TextStyle(color = p.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold),
                cursorBrush = SolidColor(p.accent),
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
private fun TwinsPasswordField(
    label: String,
    value: String,
    visible: Boolean,
    onToggleVisible: () -> Unit,
    onValueChange: (String) -> Unit
) {
    val p = LocalYPlayPalette.current
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(label, color = p.textSecondary, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(42.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(p.input)
                .border(1.dp, p.border, RoundedCornerShape(12.dp))
                .padding(start = 12.dp, end = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                if (value.isEmpty()) Text("Enter password", color = p.textMuted, fontSize = 13.sp)
                BasicTextField(
                    value = value,
                    onValueChange = onValueChange,
                    singleLine = true,
                    visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
                    textStyle = TextStyle(color = p.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold),
                    cursorBrush = SolidColor(p.accent),
                    modifier = Modifier.fillMaxWidth()
                )
            }
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clickable(onClick = onToggleVisible),
                contentAlignment = Alignment.Center
            ) {
                TwinsEyeIcon(visible = visible, tint = p.textSecondary)
            }
        }
    }
}

/**
 * Compact Player HUD Chat Drawer featuring PFPs, rich link-preview thumbnail cards,
 * inline search suggestions, and slide-left-to-reject gestures.
 */
@Composable
fun TwinsChatDrawer(
    roomState: TwinsRoomState,
    suggestions: List<TwinsLinkPreview>,
    onSendMessage: (text: String, linkPreview: TwinsLinkPreview?) -> Unit,
    onPlayPreview: (TwinsLinkPreview) -> Unit,
    onRejectSuggestion: (TwinsLinkPreview) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val p = LocalYPlayPalette.current
    var draft by remember { mutableStateOf("") }
    val listState = rememberLazyListState()
    LaunchedEffect(roomState.messages.size) {
        if (roomState.messages.isNotEmpty()) {
            listState.animateScrollToItem(roomState.messages.lastIndex)
        }
    }
    val timeFmt = remember { java.text.SimpleDateFormat("HH:mm", java.util.Locale.getDefault()) }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(p.surfaceSolid)
            .border(1.dp, p.border)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Room Chat · ${roomState.peerCount} live",
                color = p.textPrimary,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "Close",
                color = p.textSecondary,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.clickable(onClick = onClose)
            )
        }

        if (roomState.messages.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 22.dp, horizontal = 16.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "Say hi or search a video below",
                    color = p.textMuted,
                    fontSize = 12.sp
                )
            }
        } else {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 240.dp)
                    .padding(horizontal = 12.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(roomState.messages, key = { it.id }) { msg ->
                    val bubbleShape = if (msg.isSelf) {
                        RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp, bottomStart = 16.dp, bottomEnd = 5.dp)
                    } else {
                        RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp, bottomStart = 5.dp, bottomEnd = 16.dp)
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .animateItem(),
                        horizontalArrangement = if (msg.isSelf) Arrangement.End else Arrangement.Start,
                        verticalAlignment = Alignment.Bottom
                    ) {
                        if (!msg.isSelf) {
                            Box(
                                modifier = Modifier
                                    .size(26.dp)
                                    .clip(CircleShape)
                                    .background(p.accentSoft)
                                    .border(1.dp, p.border, CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(msg.senderInitials.take(1), color = p.accentText, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                            }
                            Spacer(Modifier.width(7.dp))
                        }
                        Column(
                            horizontalAlignment = if (msg.isSelf) Alignment.End else Alignment.Start,
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            val hhmm = timeFmt.format(java.util.Date(msg.timestampMs))
                            Text(
                                text = when {
                                    msg.isSelf -> "You · $hhmm"
                                    msg.isHost -> "${msg.senderName} · Host · $hhmm"
                                    else -> "${msg.senderName} · $hhmm"
                                },
                                color = p.textMuted,
                                fontSize = 9.5.sp
                            )
                            if (msg.text.isNotBlank()) {
                                Box(
                                    modifier = Modifier
                                        .clip(bubbleShape)
                                        .background(if (msg.isSelf) p.accent else p.pill)
                                        .border(
                                            width = if (msg.isSelf) 0.dp else 1.dp,
                                            color = if (msg.isSelf) Color.Transparent else p.border,
                                            shape = bubbleShape
                                        )
                                        .padding(horizontal = 12.dp, vertical = 8.dp)
                                ) {
                                    Text(
                                        text = msg.text,
                                        color = if (msg.isSelf) Color.White else p.textPrimary,
                                        fontSize = 12.5.sp,
                                        lineHeight = 16.sp
                                    )
                                }
                            }
                            msg.linkPreview?.let { lp ->
                                Row(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(p.pill)
                                        .border(1.dp, p.border, RoundedCornerShape(12.dp))
                                        .clickable { onPlayPreview(lp) }
                                        .padding(6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    YProgressThumbnail(
                                        sourceUrl = lp.url,
                                        thumbUrl = lp.thumbUrl,
                                        cornerRadius = 8.dp,
                                        modifier = Modifier.width(68.dp)
                                    )
                                    Column {
                                        Text(lp.title, color = p.textPrimary, fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        val sub = buildString {
                                            append(lp.source)
                                            if (lp.durationSec > 0L) append(" · ${formatDurationSec(lp.durationSec)}")
                                            if (lp.qualityLabel.isNotBlank()) append(" · ${lp.qualityLabel}")
                                        }
                                        Text(sub, color = p.textSecondary, fontSize = 9.5.sp)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Compact Up Next Queue strip for instant next-video playback
        if (roomState.queue.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(p.input)
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("Up next", color = p.accentText, fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                val next = roomState.queue.first()
                Text(
                    text = next.title,
                    color = p.textPrimary,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .weight(1f)
                        .clickable { onPlayPreview(next) }
                )
                if (roomState.queue.size > 1) {
                    Text("+${roomState.queue.size - 1}", color = p.textMuted, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                }
            }
        }

        // Slide-left-to-reject inline video suggestions when typing
        if (draft.isNotBlank() && suggestions.isNotEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                suggestions.take(2).forEach { sug ->
                    var offsetX by remember(sug.url) { mutableFloatStateOf(0f) }
                    val animatedOffsetX by animateFloatAsState(
                        targetValue = offsetX,
                        animationSpec = spring(stiffness = Spring.StiffnessMedium),
                        label = "twins_reject_offset"
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(p.accent)
                    ) {
                        Text(
                            text = "Reject",
                            color = Color.White,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier
                                .align(Alignment.CenterEnd)
                                .padding(end = 12.dp)
                        )
                        Row(
                            modifier = Modifier
                                .offset { IntOffset(animatedOffsetX.roundToInt(), 0) }
                                .fillMaxWidth()
                                .background(p.pill)
                                .pointerInput(sug.url) {
                                    detectHorizontalDragGestures(
                                        onDragEnd = {
                                            if (offsetX < -120f) onRejectSuggestion(sug)
                                            else offsetX = 0f
                                        },
                                        onHorizontalDrag = { _, drag ->
                                            offsetX = (offsetX + drag).coerceAtMost(0f)
                                        }
                                    )
                                }
                                .clickable {
                                    onSendMessage("", sug)
                                    draft = ""
                                }
                                .padding(horizontal = 8.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = sug.title,
                                color = p.textPrimary,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Text("+", color = p.accentText, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(40.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(p.input)
                    .border(1.dp, p.border, RoundedCornerShape(14.dp))
                    .padding(horizontal = 12.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                if (draft.isEmpty()) Text("Message or search video", color = p.textMuted, fontSize = 12.5.sp)
                BasicTextField(
                    value = draft,
                    onValueChange = { draft = it },
                    singleLine = true,
                    textStyle = TextStyle(color = p.textPrimary, fontSize = 12.5.sp),
                    cursorBrush = SolidColor(p.accent),
                    modifier = Modifier.fillMaxWidth()
                )
            }
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(p.accent)
                    .clickable {
                        val t = draft.trim()
                        if (t.isNotEmpty()) {
                            onSendMessage(t, null)
                            draft = ""
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                Text("↑", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}
