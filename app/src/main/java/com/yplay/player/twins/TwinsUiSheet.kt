package com.yplay.player.twins

import android.graphics.BitmapFactory
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yplay.player.ui.components.YProgressThumbnail
import com.yplay.player.ui.components.formatDurationSec
import com.yplay.player.ui.theme.LocalYPlayPalette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

// ---------------------------------------------------------------------------
// Crisp Y Play 1.8dp Canvas Icons (zero emojis, zero Unicode arrows/symbols)
// ---------------------------------------------------------------------------

@Composable
fun TwinsHeartsIcon(tint: Color, size: Dp = 26.dp, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val sw = (w / 14.5f).coerceAtLeast(1.3.dp.toPx())
        val stroke = Stroke(width = sw, cap = StrokeCap.Round, join = StrokeJoin.Round)

        fun buildHeart(cx: Float, cy: Float, sc: Float): Path = Path().apply {
            moveTo(cx, cy + 5.6f * sc)
            cubicTo(cx - 7.8f * sc, cy + 0.6f * sc, cx - 7.6f * sc, cy - 5.8f * sc, cx - 3.6f * sc, cy - 5.8f * sc)
            cubicTo(cx - 1.5f * sc, cy - 5.8f * sc, cx - 0.4f * sc, cy - 4.4f * sc, cx, cy - 3.2f * sc)
            cubicTo(cx + 0.4f * sc, cy - 4.4f * sc, cx + 1.5f * sc, cy - 5.8f * sc, cx + 3.6f * sc, cy - 5.8f * sc)
            cubicTo(cx + 7.6f * sc, cy - 5.8f * sc, cx + 7.8f * sc, cy + 0.6f * sc, cx, cy + 5.6f * sc)
            close()
        }

        val sc = w / 19f
        val back = buildHeart(w * 0.37f, h * 0.46f, sc)
        val front = buildHeart(w * 0.63f, h * 0.56f, sc)
        drawPath(back, color = tint.copy(alpha = 0.24f))
        drawPath(back, color = tint.copy(alpha = 0.78f), style = stroke)
        drawPath(front, color = tint.copy(alpha = 0.38f))
        drawPath(front, color = tint, style = stroke)
    }
}

@Composable
fun TwinsEyeIcon(visible: Boolean, tint: Color, size: Dp = 18.dp, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val sw = 1.7.dp.toPx()
        drawOval(
            color = tint,
            topLeft = Offset(w * 0.08f, h * 0.24f),
            size = Size(w * 0.84f, h * 0.52f),
            style = Stroke(width = sw)
        )
        drawCircle(color = tint, radius = w * 0.11f, center = Offset(w * 0.5f, h * 0.5f))
        if (!visible) {
            drawLine(tint, Offset(w * 0.16f, h * 0.16f), Offset(w * 0.84f, h * 0.84f), sw, StrokeCap.Round)
        }
    }
}

@Composable
fun TwinsLockIcon(tint: Color, size: Dp = 16.dp, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val sw = 1.7.dp.toPx()
        drawRoundRect(
            color = tint,
            topLeft = Offset(w * 0.18f, h * 0.45f),
            size = Size(w * 0.64f, h * 0.42f),
            cornerRadius = CornerRadius(w * 0.14f, w * 0.14f),
            style = Stroke(width = sw)
        )
        drawArc(
            color = tint,
            startAngle = 180f,
            sweepAngle = 180f,
            useCenter = false,
            topLeft = Offset(w * 0.30f, h * 0.14f),
            size = Size(w * 0.40f, h * 0.58f),
            style = Stroke(width = sw, cap = StrokeCap.Round)
        )
    }
}

@Composable
fun TwinsShieldIcon(tint: Color, size: Dp = 16.dp, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val sw = 1.7.dp.toPx()
        val p = Path().apply {
            moveTo(w * 0.5f, h * 0.10f)
            lineTo(w * 0.84f, h * 0.24f)
            lineTo(w * 0.84f, h * 0.50f)
            cubicTo(w * 0.84f, h * 0.72f, w * 0.67f, h * 0.85f, w * 0.5f, h * 0.92f)
            cubicTo(w * 0.33f, h * 0.85f, w * 0.16f, h * 0.72f, w * 0.16f, h * 0.50f)
            lineTo(w * 0.16f, h * 0.24f)
            close()
        }
        drawPath(p, color = tint, style = Stroke(width = sw, join = StrokeJoin.Round))
    }
}

@Composable
fun TwinsMailIcon(tint: Color, size: Dp = 16.dp, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val sw = 1.7.dp.toPx()
        drawRoundRect(
            color = tint,
            topLeft = Offset(w * 0.10f, h * 0.22f),
            size = Size(w * 0.80f, h * 0.56f),
            cornerRadius = CornerRadius(w * 0.12f, w * 0.12f),
            style = Stroke(width = sw)
        )
        val flap = Path().apply {
            moveTo(w * 0.12f, h * 0.28f)
            lineTo(w * 0.50f, h * 0.55f)
            lineTo(w * 0.88f, h * 0.28f)
        }
        drawPath(flap, color = tint, style = Stroke(width = sw, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

@Composable
fun TwinsQrIcon(tint: Color, size: Dp = 18.dp, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val sw = 1.7.dp.toPx()
        val stroke = Stroke(width = sw, cap = StrokeCap.Round, join = StrokeJoin.Round)
        val m = w * 0.16f
        val d = w * 0.22f
        val tl = Path().apply { moveTo(m, m + d); lineTo(m, m); lineTo(m + d, m) }
        val tr = Path().apply { moveTo(w - m - d, m); lineTo(w - m, m); lineTo(w - m, m + d) }
        val br = Path().apply { moveTo(w - m, h - m - d); lineTo(w - m, h - m); lineTo(w - m - d, h - m) }
        val bl = Path().apply { moveTo(m + d, h - m); lineTo(m, h - m); lineTo(m, h - m - d) }
        drawPath(tl, tint, style = stroke)
        drawPath(tr, tint, style = stroke)
        drawPath(br, tint, style = stroke)
        drawPath(bl, tint, style = stroke)
        drawLine(tint, Offset(w * 0.26f, h * 0.5f), Offset(w * 0.74f, h * 0.5f), sw, StrokeCap.Round)
    }
}

@Composable
fun TwinsSendIcon(tint: Color, size: Dp = 18.dp, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val sw = 2.0.dp.toPx()
        val stroke = Stroke(width = sw, cap = StrokeCap.Round, join = StrokeJoin.Round)
        drawLine(tint, Offset(w * 0.5f, h * 0.80f), Offset(w * 0.5f, h * 0.22f), sw, StrokeCap.Round)
        val head = Path().apply {
            moveTo(w * 0.26f, h * 0.45f)
            lineTo(w * 0.5f, h * 0.21f)
            lineTo(w * 0.74f, h * 0.45f)
        }
        drawPath(head, tint, style = stroke)
    }
}

@Composable
fun TwinsPlusIcon(tint: Color, size: Dp = 16.dp, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val sw = 1.9.dp.toPx()
        drawLine(tint, Offset(w * 0.5f, h * 0.2f), Offset(w * 0.5f, h * 0.8f), sw, StrokeCap.Round)
        drawLine(tint, Offset(w * 0.2f, h * 0.5f), Offset(w * 0.8f, h * 0.5f), sw, StrokeCap.Round)
    }
}

@Composable
fun TwinsCopyIcon(tint: Color, size: Dp = 16.dp, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val sw = 1.6.dp.toPx()
        drawRoundRect(
            color = tint,
            topLeft = Offset(w * 0.34f, h * 0.34f),
            size = Size(w * 0.52f, h * 0.52f),
            cornerRadius = CornerRadius(w * 0.10f, w * 0.10f),
            style = Stroke(width = sw)
        )
        val back = Path().apply {
            moveTo(w * 0.22f, h * 0.66f)
            lineTo(w * 0.16f, h * 0.66f)
            lineTo(w * 0.16f, h * 0.18f)
            lineTo(w * 0.64f, h * 0.18f)
            lineTo(w * 0.64f, h * 0.24f)
        }
        drawPath(back, tint, style = Stroke(width = sw, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

@Composable
fun TwinsSearchIcon(tint: Color, size: Dp = 15.dp, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val sw = 1.7.dp.toPx()
        drawCircle(
            color = tint,
            radius = w * 0.27f,
            center = Offset(w * 0.44f, h * 0.44f),
            style = Stroke(width = sw)
        )
        drawLine(
            color = tint,
            start = Offset(w * 0.64f, h * 0.64f),
            end = Offset(w * 0.85f, h * 0.85f),
            strokeWidth = sw,
            cap = StrokeCap.Round
        )
    }
}

@Composable
fun TwinsCloseIcon(tint: Color, size: Dp = 15.dp, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val sw = 1.8.dp.toPx()
        drawLine(tint, Offset(w * 0.24f, h * 0.24f), Offset(w * 0.76f, h * 0.76f), sw, StrokeCap.Round)
        drawLine(tint, Offset(w * 0.76f, h * 0.24f), Offset(w * 0.24f, h * 0.76f), sw, StrokeCap.Round)
    }
}

@Composable
fun TwinsAvatarPfp(
    initials: String,
    localAvatarPath: String = "",
    size: Dp = 30.dp,
    isSelf: Boolean = false,
    modifier: Modifier = Modifier
) {
    val p = LocalYPlayPalette.current
    var bmp by remember(localAvatarPath) { mutableStateOf<androidx.compose.ui.graphics.ImageBitmap?>(null) }
    LaunchedEffect(localAvatarPath) {
        if (localAvatarPath.isNotBlank()) {
            bmp = withContext(Dispatchers.IO) {
                runCatching {
                    val f = File(localAvatarPath)
                    if (f.isFile) BitmapFactory.decodeFile(f.absolutePath)?.asImageBitmap() else null
                }.getOrNull()
            }
        } else {
            bmp = null
        }
    }
    val gradient = when {
        p.accent == Color.White -> Brush.linearGradient(listOf(Color(0xFF27272A), Color(0xFF27272A)))
        isSelf -> Brush.linearGradient(listOf(p.accent, p.heroStart))
        else -> Brush.linearGradient(listOf(Color(0xFF334155), Color(0xFF0F172A)))
    }
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(gradient)
            .border(1.dp, p.border, CircleShape),
        contentAlignment = Alignment.Center
    ) {
        val loaded = bmp
        if (loaded != null) {
            Image(
                bitmap = loaded,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Text(
                text = initials.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "Y",
                color = Color.White,
                fontSize = (size.value * 0.38f).sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

// ---------------------------------------------------------------------------
// Player HUD Chat Drawer (Portrait bottom drawer & Fullscreen side panel)
// ---------------------------------------------------------------------------

@Composable
fun TwinsChatDrawer(
    roomState: TwinsRoomState,
    suggestions: List<TwinsLinkPreview>,
    selfAvatarPath: String = "",
    isSidePanel: Boolean = false,
    onSearchQueryChange: (String) -> Unit = {},
    onSendMessage: (text: String, linkPreview: TwinsLinkPreview?) -> Unit,
    onPlayPreview: (TwinsLinkPreview) -> Unit,
    onRemoveQueueItem: (String) -> Unit = {},
    onRejectSuggestion: (TwinsLinkPreview) -> Unit,
    onOpenLobby: () -> Unit = {},
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val p = LocalYPlayPalette.current
    var draft by remember { mutableStateOf("") }
    val listState = rememberLazyListState()
    val timeFmt = remember { SimpleDateFormat("HH:mm", Locale.getDefault()) }

    LaunchedEffect(roomState.messages.size) {
        if (roomState.messages.isNotEmpty()) {
            listState.animateScrollToItem(roomState.messages.lastIndex)
        }
    }
    LaunchedEffect(draft) {
        onSearchQueryChange(draft)
    }

    val panelModifier = modifier
        .then(if (isSidePanel) Modifier.fillMaxSize() else Modifier.fillMaxWidth())
        .background(p.surfaceSolid)

    Column(modifier = panelModifier) {
        // Single crisp edge hairline matching Board 4 (top) & Board 5 (left)
        if (!isSidePanel) {
            Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(p.border))
        }
        // Clean header row: live count / title, Lobby shortcut, Close
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = if (isSidePanel) 11.dp else 14.dp, vertical = if (isSidePanel) 9.dp else 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp),
                modifier = Modifier.clickable(onClick = onOpenLobby)
            ) {
                TwinsHeartsIcon(tint = p.accentText, size = if (isSidePanel) 16.dp else 18.dp)
                Text(
                    text = if (isSidePanel) "TWINS Chat" else "Room Chat · ${roomState.peerCount} live",
                    color = p.textPrimary,
                    fontSize = if (isSidePanel) 11.5.sp else 12.5.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1
                )
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Lobby",
                    color = p.accentText,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.clickable(onClick = onOpenLobby)
                )
                Box(
                    modifier = Modifier
                        .size(24.dp)
                        .clip(CircleShape)
                        .clickable(onClick = onClose),
                    contentAlignment = Alignment.Center
                ) {
                    TwinsCloseIcon(tint = p.textSecondary, size = 14.dp)
                }
            }
        }
        Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(p.divider))

        // Message list fills all remaining space (Board 4 flex:1 & Board 5 flex:1)
        val listModifier = Modifier
            .weight(1f)
            .fillMaxWidth()
            .padding(horizontal = if (isSidePanel) 10.dp else 14.dp, vertical = if (isSidePanel) 8.dp else 10.dp)

        if (roomState.messages.isEmpty()) {
            Box(
                modifier = listModifier,
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "Say hi or search a video below",
                    color = p.textMuted,
                    fontSize = if (isSidePanel) 11.sp else 12.sp
                )
            }
        } else {
            LazyColumn(
                state = listState,
                modifier = listModifier,
                verticalArrangement = Arrangement.spacedBy(if (isSidePanel) 6.dp else 9.dp)
            ) {
                items(roomState.messages, key = { it.id }) { msg ->
                    val bubbleShape = RoundedCornerShape(if (isSidePanel) 13.dp else 15.dp)
                    Row(
                        modifier = Modifier.fillMaxWidth().animateItem(),
                        horizontalArrangement = if (msg.isSelf) Arrangement.End else Arrangement.Start,
                        verticalAlignment = Alignment.Bottom
                    ) {
                        if (!msg.isSelf) {
                            TwinsAvatarPfp(
                                initials = msg.senderInitials,
                                localAvatarPath = msg.senderAvatar,
                                size = if (isSidePanel) 20.dp else 24.dp,
                                isSelf = false
                            )
                            Spacer(Modifier.width(6.dp))
                        }
                        Column(
                            horizontalAlignment = if (msg.isSelf) Alignment.End else Alignment.Start,
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                            modifier = Modifier.weight(1f, fill = false)
                        ) {
                            val hhmm = timeFmt.format(Date(msg.timestampMs))
                            Text(
                                text = when {
                                    msg.isSelf -> "You · $hhmm"
                                    msg.isHost -> "${msg.senderName} · Host · $hhmm"
                                    else -> "${msg.senderName} · $hhmm"
                                },
                                color = p.textMuted,
                                fontSize = if (isSidePanel) 9.sp else 10.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            if (msg.text.isNotBlank()) {
                                val onAccentColor = if (p.accent == Color.White) Color.Black else Color.White
                                Box(
                                    modifier = Modifier
                                        .clip(bubbleShape)
                                        .background(if (msg.isSelf) p.accent else p.pill)
                                        .border(
                                            width = if (msg.isSelf) 0.dp else 1.dp,
                                            color = if (msg.isSelf) Color.Transparent else p.border,
                                            shape = bubbleShape
                                        )
                                        .padding(
                                            horizontal = if (isSidePanel) 9.dp else 11.dp,
                                            vertical = if (isSidePanel) 6.dp else 8.dp
                                        )
                                ) {
                                    Text(
                                        text = msg.text,
                                        color = if (msg.isSelf) onAccentColor else p.textPrimary,
                                        fontSize = if (isSidePanel) 11.sp else 12.5.sp,
                                        lineHeight = if (isSidePanel) 14.5.sp else 16.5.sp
                                    )
                                }
                            }
                            msg.linkPreview?.let { lp ->
                                Row(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(13.dp))
                                        .background(p.pill)
                                        .border(1.dp, p.border, RoundedCornerShape(13.dp))
                                        .clickable { onPlayPreview(lp) }
                                        .padding(6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Box(modifier = Modifier.width(if (isSidePanel) 54.dp else 68.dp).height(if (isSidePanel) 32.dp else 40.dp)) {
                                        YProgressThumbnail(
                                            sourceUrl = lp.url,
                                            thumbUrl = lp.thumbUrl,
                                            cornerRadius = 8.dp,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                        if (lp.durationSec > 0L) {
                                            Box(
                                                modifier = Modifier
                                                    .align(Alignment.BottomEnd)
                                                    .padding(3.dp)
                                                    .clip(RoundedCornerShape(4.dp))
                                                    .background(Color.Black.copy(alpha = 0.78f))
                                                    .padding(horizontal = 4.dp, vertical = 1.dp)
                                            ) {
                                                Text(
                                                    text = formatDurationSec(lp.durationSec),
                                                    color = Color.White,
                                                    fontSize = 8.5.sp,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }
                                        }
                                    }
                                    Column(modifier = Modifier.weight(1f, fill = false)) {
                                        Text(
                                            text = lp.title,
                                            color = p.textPrimary,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        val sub = buildString {
                                            append(lp.source)
                                            if (lp.durationSec > 0L) append(" · ${formatDurationSec(lp.durationSec)}")
                                            if (lp.qualityLabel.isNotBlank()) append(" · ${lp.qualityLabel}")
                                        }
                                        Text(sub, color = p.textSecondary, fontSize = 9.5.sp, maxLines = 1)
                                    }
                                }
                            }
                        }
                        if (msg.isSelf) {
                            Spacer(Modifier.width(6.dp))
                            TwinsAvatarPfp(
                                initials = msg.senderInitials,
                                localAvatarPath = selfAvatarPath,
                                size = if (isSidePanel) 20.dp else 24.dp,
                                isSelf = true
                            )
                        }
                    }
                }
            }
        }

        // Up Next queue strip
        if (roomState.queue.isNotEmpty()) {
            val next = roomState.queue.first()
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(p.input)
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("Up next", color = p.accentText, fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                Text(
                    text = next.title,
                    color = p.textPrimary,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).clickable { onPlayPreview(next) }
                )
                if (roomState.queue.size > 1) {
                    Text("+${roomState.queue.size - 1}", color = p.textMuted, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                }
                Text(
                    text = "Remove",
                    color = p.textMuted,
                    fontSize = 10.sp,
                    modifier = Modifier.clickable { onRemoveQueueItem(next.url) }
                )
            }
        }

        // Inline search suggestions with slide-left-to-reject (Board 4)
        if (draft.isNotBlank() && suggestions.isNotEmpty()) {
            Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(p.divider))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(p.bg)
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                suggestions.take(2).forEach { sug ->
                    var offsetX by remember(sug.url) { mutableFloatStateOf(0f) }
                    val animatedX by animateFloatAsState(
                        targetValue = offsetX,
                        animationSpec = spring(stiffness = Spring.StiffnessMedium),
                        label = "twins_chat_sug_swipe"
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(p.accent)
                    ) {
                        Text(
                            text = "Reject",
                            color = if (p.accent == Color.White) Color.Black else Color.White,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.align(Alignment.CenterEnd).padding(end = 12.dp)
                        )
                        Row(
                            modifier = Modifier
                                .offset { IntOffset(animatedX.roundToInt(), 0) }
                                .fillMaxWidth()
                                .background(p.surface)
                                .pointerInput(sug.url) {
                                    detectHorizontalDragGestures(
                                        onDragEnd = {
                                            if (offsetX < -110f) onRejectSuggestion(sug)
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
                                .padding(horizontal = 6.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            YProgressThumbnail(
                                sourceUrl = sug.url,
                                thumbUrl = sug.thumbUrl,
                                cornerRadius = 6.dp,
                                modifier = Modifier.width(44.dp).height(26.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(sug.title, color = p.textPrimary, fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                val sub = buildString {
                                    append(sug.source)
                                    if (sug.durationSec > 0L) append(" · ${formatDurationSec(sug.durationSec)}")
                                    append(" · slide left to reject")
                                }
                                Text(sub, color = p.textSecondary, fontSize = 9.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            TwinsPlusIcon(tint = p.textSecondary, size = 15.dp)
                        }
                    }
                }
            }
        }

        // Message input + crisp Canvas send button (Board 4: 40dp, Board 5: 34dp)
        Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(p.divider))
        val barHeight = if (isSidePanel) 34.dp else 40.dp
        val barRadius = if (isSidePanel) 11.dp else 14.dp
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    start = if (isSidePanel) 8.dp else 12.dp,
                    end = if (isSidePanel) 8.dp else 12.dp,
                    top = if (isSidePanel) 6.dp else 8.dp,
                    bottom = if (isSidePanel) 8.dp else 12.dp
                ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .height(barHeight)
                    .clip(RoundedCornerShape(barRadius))
                    .background(p.input)
                    .border(1.dp, p.border, RoundedCornerShape(barRadius))
                    .padding(horizontal = if (isSidePanel) 9.dp else 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                if (!isSidePanel) {
                    TwinsSearchIcon(tint = p.textMuted, size = 15.dp)
                }
                Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                    if (draft.isEmpty()) {
                        Text(
                            text = if (isSidePanel) "Message" else "Message or search video",
                            color = p.textMuted,
                            fontSize = if (isSidePanel) 11.5.sp else 12.5.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    BasicTextField(
                        value = draft,
                        onValueChange = { draft = it },
                        singleLine = true,
                        textStyle = TextStyle(color = p.textPrimary, fontSize = if (isSidePanel) 11.5.sp else 12.5.sp),
                        cursorBrush = SolidColor(p.accent),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
            val sendIconColor = if (p.accent == Color.White) Color.Black else Color.White
            Box(
                modifier = Modifier
                    .size(barHeight)
                    .clip(RoundedCornerShape(barRadius))
                    .background(p.accent)
                    .clickable {
                        val t = draft.trim()
                        if (t.isNotEmpty()) {
                            // Auto-detect URL pasted inside chat message
                            val urlMatch = Regex("""https?://\S+""").find(t)?.value
                            val preview = urlMatch?.let { u ->
                                TwinsLinkPreview(
                                    url = u,
                                    title = u.removePrefix("https://").removePrefix("http://").take(42),
                                    source = runCatching { java.net.URI(u).host.orEmpty().removePrefix("www.") }.getOrDefault("Link")
                                )
                            }
                            onSendMessage(if (preview != null && t == urlMatch) "" else t, preview)
                            draft = ""
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                TwinsSendIcon(tint = sendIconColor, size = if (isSidePanel) 16.dp else 18.dp)
            }
        }
    }
}
