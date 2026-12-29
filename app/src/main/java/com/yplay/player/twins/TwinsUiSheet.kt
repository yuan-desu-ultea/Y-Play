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
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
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
import com.yplay.player.BuildConfig
import com.yplay.player.extractor.SharedHttpClient
import okhttp3.Request
import java.util.concurrent.ConcurrentHashMap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yplay.player.ui.components.YChatPinBanner
import com.yplay.player.ui.components.YChatReactionsStrip
import com.yplay.player.ui.components.YProgressThumbnail
import com.yplay.player.ui.components.formatDurationSec
import com.yplay.player.ui.components.parseChatTimestamps
import com.yplay.player.ui.icons.YReactionKind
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

/** Neutral geometric Y-Play Sync Mark (replaces hearts across the app). */
@Composable
fun TwinsBrandIcon(tint: Color, size: Dp = 26.dp, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val sw = (w / 13f).coerceAtLeast(1.5.dp.toPx())
        val r = w * 0.24f
        drawCircle(
            color = tint,
            radius = r,
            center = Offset(w * 0.38f, h * 0.50f),
            style = Stroke(width = sw)
        )
        drawCircle(
            color = tint.copy(alpha = 0.72f),
            radius = r,
            center = Offset(w * 0.62f, h * 0.50f),
            style = Stroke(width = sw)
        )
        val play = Path().apply {
            moveTo(w * 0.45f, h * 0.40f)
            lineTo(w * 0.59f, h * 0.50f)
            lineTo(w * 0.45f, h * 0.60f)
            close()
        }
        drawPath(play, color = tint)
    }
}

@Composable
fun TwinsQueueNavIcon(tint: Color, size: Dp = 15.dp, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val sw = 1.7.dp.toPx()
        drawLine(tint, Offset(w * 0.14f, h * 0.26f), Offset(w * 0.66f, h * 0.26f), sw, StrokeCap.Round)
        drawLine(tint, Offset(w * 0.14f, h * 0.52f), Offset(w * 0.66f, h * 0.52f), sw, StrokeCap.Round)
        drawLine(tint, Offset(w * 0.14f, h * 0.78f), Offset(w * 0.48f, h * 0.78f), sw, StrokeCap.Round)
        val tri = Path().apply {
            moveTo(w * 0.66f, h * 0.58f)
            lineTo(w * 0.90f, h * 0.72f)
            lineTo(w * 0.66f, h * 0.86f)
            close()
        }
        drawPath(tri, color = tint)
    }
}

@Composable
fun TwinsHeartsIcon(tint: Color, size: Dp = 26.dp, modifier: Modifier = Modifier) =
    TwinsBrandIcon(tint = tint, size = size, modifier = modifier)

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

private object TwinsRemoteAvatarCache {
    val bitmaps = ConcurrentHashMap<String, androidx.compose.ui.graphics.ImageBitmap>()
}

@Composable
fun TwinsAvatarPfp(
    initials: String,
    localAvatarPath: String = "",
    size: Dp = 30.dp,
    isSelf: Boolean = false,
    cacheBustKey: Long = 0L,
    modifier: Modifier = Modifier
) {
    val p = LocalYPlayPalette.current
    val context = androidx.compose.ui.platform.LocalContext.current
    val cacheKey = "${localAvatarPath}_$cacheBustKey"
    var bmp by remember(cacheKey) { mutableStateOf<androidx.compose.ui.graphics.ImageBitmap?>(TwinsRemoteAvatarCache.bitmaps[cacheKey]) }
    LaunchedEffect(cacheKey) {
        if (localAvatarPath.isNotBlank() && bmp == null) {
            bmp = withContext(Dispatchers.IO) {
                runCatching {
                    val f = File(localAvatarPath)
                    if (f.isFile) {
                        BitmapFactory.decodeFile(f.absolutePath)?.asImageBitmap()
                    } else if (BuildConfig.SUPABASE_URL.startsWith("https://") && localAvatarPath.contains("/")) {
                        val session = TwinsAuthStore(context.applicationContext).loadSession()
                        if (!session.isSignedIn) return@runCatching null
                        val base = BuildConfig.SUPABASE_URL.trim().trimEnd('/')
                        val url = if (localAvatarPath.startsWith("http")) localAvatarPath
                        else "$base/storage/v1/object/authenticated/avatars/${localAvatarPath.trimStart('/')}${if (cacheBustKey > 0L) "?v=$cacheBustKey" else ""}"
                        val req = Request.Builder()
                            .url(url)
                            .addHeader("apikey", BuildConfig.SUPABASE_ANON_KEY)
                            .addHeader("Authorization", "Bearer ${session.accessToken}")
                            .get()
                            .build()
                        SharedHttpClient.instance.client.newCall(req).execute().use { resp ->
                            if (!resp.isSuccessful) return@use null
                            val bytes = resp.body?.bytes() ?: return@use null
                            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
                        }
                    } else null
                }.getOrNull()?.also { loaded ->
                    TwinsRemoteAvatarCache.bitmaps[cacheKey] = loaded
                }
            }
        } else if (localAvatarPath.isBlank()) {
            bmp = null
        }
    }
    val gradient = when {
        p.accent == Color.White -> Brush.linearGradient(listOf(Color(0xFF333333), Color(0xFF1F1F1F)))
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

/** Deterministic unique accent color per TWINS room member (matches approved 14_PlayerChat.png). */
fun memberAccentColor(senderKey: String, isMono: Boolean = false): Color {
    if (isMono) return Color(0xFFE4E4E7)
    val palette = listOf(
        Color(0xFFF59E0B), // amber
        Color(0xFF38BDF8), // sky
        Color(0xFF4ADE80), // emerald
        Color(0xFFC084FC), // violet
        Color(0xFFFB7185), // rose
        Color(0xFF2DD4BF), // teal
        Color(0xFFFBBF24), // gold
        Color(0xFF60A5FA), // blue
        Color(0xFFA3E635), // lime
        Color(0xFFF472B6)  // pink
    )
    val idx = (senderKey.lowercase().hashCode() and 0x7FFFFFFF) % palette.size
    return palette[idx]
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
    onEnqueueSuggestion: (TwinsLinkPreview) -> Unit = onPlayPreview,
    onRemoveQueueItem: (String) -> Unit = {},
    onRejectSuggestion: (TwinsLinkPreview) -> Unit,
    onUndoRejectSuggestion: (TwinsLinkPreview) -> Unit = {},
    onAddFriendByUsername: (String) -> Unit = {},
    onKickMember: (String, Boolean) -> Unit = { _, _ -> },
    onMuteMember: (String) -> Unit = {},
    onBlockUser: (String) -> Unit = {},
    onDeleteMessage: (String) -> Unit = {},
    onManualResync: () -> Unit = {},
    onOpenLobby: () -> Unit = {},
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val p = LocalYPlayPalette.current
    var draft by remember { mutableStateOf("") }
    var showQueuePop by remember { mutableStateOf(false) }
    var showVideoSearch by remember { mutableStateOf(false) }
    var videoSearchDraft by remember { mutableStateOf("") }
    var suggestionsCollapsed by remember { mutableStateOf(false) }
    var selectedUser by remember { mutableStateOf<TwinsChatMessage?>(null) }
    var undoBanner by remember { mutableStateOf<TwinsLinkPreview?>(null) }
    var pinnedText by remember { mutableStateOf<String?>(null) }
    var pinnedMessageId by remember { mutableStateOf<String?>(null) }
    var jumpToPinTrigger by remember { mutableStateOf(0) }
    var selectedReactions by remember { mutableStateOf<Map<String, YReactionKind>>(emptyMap()) }
    var reactionMenuForId by remember { mutableStateOf<String?>(null) }
    val listState = rememberLazyListState()
    val timeFmt = remember { SimpleDateFormat("HH:mm", Locale.getDefault()) }

    LaunchedEffect(undoBanner) {
        if (undoBanner != null) {
            kotlinx.coroutines.delay(4_000L)
            undoBanner = null
        }
    }

    val imeBottomPx = WindowInsets.ime.getBottom(LocalDensity.current)
    val isImeVisible = imeBottomPx > 0

    LaunchedEffect(roomState.messages.size, isImeVisible) {
        if (roomState.messages.isNotEmpty()) {
            listState.animateScrollToItem(roomState.messages.lastIndex)
        }
    }
    LaunchedEffect(jumpToPinTrigger) {
        val targetId = pinnedMessageId ?: return@LaunchedEffect
        val idx = roomState.messages.indexOfFirst { it.id == targetId }
        if (idx >= 0) listState.animateScrollToItem(idx)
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
                modifier = Modifier.weight(1f, fill = false)
            ) {
                TwinsHeartsIcon(tint = p.accentText, size = if (isSidePanel) 16.dp else 18.dp)
                Text(
                    text = "Room chat · ${roomState.peerCount}",
                    color = p.textPrimary,
                    fontSize = if (isSidePanel) 12.sp else 13.5.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(p.pill)
                            .border(1.dp, p.border, RoundedCornerShape(999.dp))
                            .clickable { showQueuePop = true }
                            .padding(horizontal = 9.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        TwinsQueueNavIcon(tint = p.textPrimary, size = 12.dp)
                        Text("Queue · ${roomState.queue.size}", color = p.textPrimary, fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                    }
                    if (showQueuePop) {
                        TwinsQueuePopover(
                            queue = roomState.queue,
                            onPlayNow = onPlayPreview,
                            onRemove = onRemoveQueueItem,
                            onDismiss = { showQueuePop = false }
                        )
                    }
                }
                var showChatMore by remember { mutableStateOf(false) }
                Box {
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(p.pill)
                            .border(1.dp, p.border, CircleShape)
                            .clickable { showChatMore = true },
                        contentAlignment = Alignment.Center
                    ) {
                        androidx.compose.material3.Icon(
                            painter = androidx.compose.ui.res.painterResource(com.yplay.player.R.drawable.yp_more),
                            contentDescription = "Room options",
                            tint = p.textPrimary,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    if (showChatMore) {
                        androidx.compose.ui.window.Popup(
                            alignment = Alignment.TopEnd,
                            onDismissRequest = { showChatMore = false },
                            properties = androidx.compose.ui.window.PopupProperties(focusable = true)
                        ) {
                            Column(
                                modifier = Modifier
                                    .padding(top = 34.dp)
                                    .width(196.dp)
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(p.surfaceSolid)
                                    .border(1.dp, p.border, RoundedCornerShape(16.dp))
                                    .padding(6.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = "Room code: ${roomState.roomCode.ifBlank { "—" }}",
                                    color = p.textSecondary,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                )
                                Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(p.divider))
                                Text(
                                    text = "Open Lobby",
                                    color = p.textPrimary,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable {
                                            showChatMore = false
                                            onOpenLobby()
                                        }
                                        .padding(horizontal = 10.dp, vertical = 9.dp)
                                )
                                Text(
                                    text = if (kotlin.math.abs(roomState.driftMs) > 0L) "Resync (${kotlin.math.abs(roomState.driftMs)}ms)" else "Resync",
                                    color = if (roomState.hostSilentPaused || roomState.sourceUnavailable) p.destructiveText else p.textPrimary,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable {
                                            showChatMore = false
                                            onManualResync()
                                        }
                                        .padding(horizontal = 10.dp, vertical = 9.dp)
                                )
                            }
                        }
                    }
                }
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .clickable(onClick = onClose),
                    contentAlignment = Alignment.Center
                ) {
                    TwinsCloseIcon(tint = p.textSecondary, size = 14.dp)
                }
            }
        }
        Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(p.divider))

        // Toggleable inline Video Search / +Queue bar (approved 14_PlayerChat.png)
        if (showVideoSearch) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(p.input)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .height(36.dp)
                        .clip(CircleShape)
                        .background(p.surfaceSolid)
                        .border(1.dp, p.border, CircleShape)
                        .padding(horizontal = 11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    TwinsSearchIcon(tint = p.textMuted, size = 13.dp)
                    Box(modifier = Modifier.weight(1f)) {
                        if (videoSearchDraft.isEmpty()) {
                            Text("Search video to add next in queue...", color = p.textMuted, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        BasicTextField(
                            value = videoSearchDraft,
                            onValueChange = {
                                videoSearchDraft = it
                                onSearchQueryChange(it)
                            },
                            singleLine = true,
                            textStyle = TextStyle(color = p.textPrimary, fontSize = 11.5.sp),
                            cursorBrush = SolidColor(p.accent),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(p.accent)
                        .clickable {
                            val pick = suggestions.firstOrNull()
                            val pasted = videoSearchDraft.trim()
                            when {
                                pasted.startsWith("http") -> {
                                    onEnqueueSuggestion(
                                        TwinsLinkPreview(
                                            url = pasted,
                                            title = pasted.removePrefix("https://").removePrefix("http://").take(40),
                                            source = "Queue"
                                        )
                                    )
                                    videoSearchDraft = ""
                                    showVideoSearch = false
                                }
                                pick != null -> {
                                    onEnqueueSuggestion(pick)
                                    videoSearchDraft = ""
                                    showVideoSearch = false
                                }
                            }
                        }
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    Text(
                        text = "+ Add",
                        color = if (p.accent == Color.White) Color.Black else Color.White,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
            }
            Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(p.divider))
        }

        if (roomState.sourceUnavailable || roomState.hostSilentPaused) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(p.accentSoft)
                    .padding(horizontal = 12.dp, vertical = 5.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (roomState.sourceUnavailable) "Source unavailable on this device" else "Host silent (8s) — paused",
                    color = p.destructiveText,
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Resync",
                    color = p.accentText,
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.ExtraBold,
                    modifier = Modifier.clickable(onClick = onManualResync)
                )
            }
        }

        YChatPinBanner(
            text = pinnedText,
            onJump = { jumpToPinTrigger++ },
            onDismiss = {
                pinnedText = null
                pinnedMessageId = null
            }
        )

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
                items(roomState.messages, key = { it.id }, contentType = { "chat_msg" }) { msg ->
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
                                isSelf = false,
                                modifier = Modifier.clickable { selectedUser = msg }
                            )
                            Spacer(Modifier.width(6.dp))
                        }
                        Column(
                            horizontalAlignment = if (msg.isSelf) Alignment.End else Alignment.Start,
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                            modifier = Modifier.weight(1f, fill = false)
                        ) {
                            val hhmm = timeFmt.format(Date(msg.timestampMs))
                            val senderKey = msg.senderId.ifBlank { msg.senderUsername.ifBlank { msg.senderName } }
                            val senderTint = if (msg.isSelf) p.accentText else memberAccentColor(senderKey, isMono = p.accent == Color.White)
                            Text(
                                text = when {
                                    msg.isSelf -> "You · $hhmm"
                                    msg.isHost && msg.senderUsername.isNotBlank() -> "@${msg.senderUsername} · Host · $hhmm"
                                    msg.senderUsername.isNotBlank() -> "@${msg.senderUsername} · $hhmm"
                                    msg.isHost -> "${msg.senderName} · Host · $hhmm"
                                    else -> "${msg.senderName} · $hhmm"
                                },
                                color = senderTint,
                                fontSize = if (isSidePanel) 9.sp else 10.sp,
                                fontWeight = FontWeight.Bold
                            )
                            if (msg.text.isNotBlank()) {
                                val onAccentColor = if (p.accent == Color.White) Color.Black else Color.White
                                val segments = remember(msg.text) { parseChatTimestamps(msg.text) }
                                Box(
                                    modifier = Modifier
                                        .clip(bubbleShape)
                                        .background(if (msg.isSelf) p.accent else p.pill)
                                        .border(
                                            width = if (msg.isSelf) 0.dp else 1.dp,
                                            color = if (msg.isSelf) Color.Transparent else p.border,
                                            shape = bubbleShape
                                        )
                                        .clickable {
                                            reactionMenuForId = if (reactionMenuForId == msg.id) null else msg.id
                                        }
                                        .padding(
                                            horizontal = if (isSidePanel) 9.dp else 11.dp,
                                            vertical = if (isSidePanel) 6.dp else 8.dp
                                        )
                                ) {
                                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Text(
                                            text = msg.text,
                                            color = if (msg.isSelf) onAccentColor else p.textPrimary,
                                            fontSize = if (isSidePanel) 11.sp else 12.5.sp,
                                            lineHeight = if (isSidePanel) 14.5.sp else 16.5.sp
                                        )
                                        val firstTs = segments.firstOrNull { it.timestampSec != null }
                                        if (firstTs != null) {
                                            Text(
                                                text = "@ ${firstTs.text}",
                                                color = if (msg.isSelf) onAccentColor else Color(0xFFD89A6A),
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.Bold,
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(6.dp))
                                                    .background(Color.Black.copy(alpha = if (msg.isSelf) 0.22f else 0.14f))
                                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                }
                                if (reactionMenuForId == msg.id || selectedReactions[msg.id] != null) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        modifier = Modifier.padding(top = 2.dp)
                                    ) {
                                        YChatReactionsStrip(
                                            activeKind = selectedReactions[msg.id],
                                            onPick = { kind ->
                                                selectedReactions = if (selectedReactions[msg.id] == kind) {
                                                    selectedReactions - msg.id
                                                } else {
                                                    selectedReactions + (msg.id to kind)
                                                }
                                                reactionMenuForId = null
                                            }
                                        )
                                        if (reactionMenuForId == msg.id) {
                                            Text(
                                                text = "Pin",
                                                color = Color(0xFFD89A6A),
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.Bold,
                                                modifier = Modifier
                                                    .clickable {
                                                        pinnedText = msg.text.take(48)
                                                        pinnedMessageId = msg.id
                                                        reactionMenuForId = null
                                                    }
                                                    .padding(horizontal = 4.dp)
                                            )
                                            if (roomState.isHost) {
                                                Text(
                                                    text = "Delete",
                                                    color = p.destructiveText,
                                                    fontSize = 10.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    modifier = Modifier
                                                        .clickable {
                                                            onDeleteMessage(msg.id)
                                                            reactionMenuForId = null
                                                        }
                                                        .padding(horizontal = 4.dp)
                                                )
                                            }
                                        }
                                    }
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
                    // Compact "Seen" text ONLY (no ticks) + overlapping mini PFP stack
                    if (msg.isSelf && msg.seenByNames.isNotEmpty() && msg.id == roomState.messages.lastOrNull { it.isSelf }?.id) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
                            horizontalArrangement = Arrangement.End,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Seen",
                                color = p.textMuted,
                                fontSize = 9.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(end = 4.dp)
                            )
                            msg.seenByNames.take(3).forEachIndexed { idx, name ->
                                TwinsAvatarPfp(
                                    initials = name.firstOrNull()?.uppercaseChar()?.toString() ?: "Y",
                                    localAvatarPath = msg.seenByAvatars.getOrNull(idx).orEmpty(),
                                    size = 13.dp,
                                    isSelf = false,
                                    modifier = Modifier.offset(x = (-4 * idx).dp)
                                )
                            }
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

        // 3-Way Swipe suggestions strip (Left=Remove w/ lid tilt, Right=Queue w/ dedupe, Up=Collapse handle)
        val queuedNorms = remember(roomState.queue) {
            roomState.queue.map { TwinsSyncMath.normalizeMediaUrl(it.url) }.toSet()
        }
        if (!(isSidePanel && isImeVisible)) {
            TwinsSuggestionStrip(
                suggestions = suggestions,
                queuedUrlsNorm = queuedNorms,
                collapsed = suggestionsCollapsed,
                onCollapsedChange = { suggestionsCollapsed = it },
                onSendSuggestion = { sug ->
                    onSendMessage("", sug)
                    draft = ""
                },
                onDismissSuggestion = { sug ->
                    onRejectSuggestion(sug)
                    undoBanner = sug
                },
                onEnqueueSuggestion = onEnqueueSuggestion
            )
        }

        undoBanner?.let { removed ->
            Row(
                modifier = Modifier
                    .padding(horizontal = 12.dp, vertical = 4.dp)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(p.pill)
                    .border(1.dp, p.border, RoundedCornerShape(12.dp))
                    .padding(horizontal = 12.dp, vertical = 7.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Dismissed", color = p.textSecondary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                Text(
                    text = "UNDO",
                    color = p.accentText,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.ExtraBold,
                    modifier = Modifier.clickable {
                        onUndoRejectSuggestion(removed)
                        undoBanner = null
                    }
                )
            }
        }

        selectedUser?.let { msg ->
            TwinsUserProfileDialog(
                displayName = msg.senderName,
                username = msg.senderUsername,
                avatarUrl = msg.senderAvatar,
                statusLabel = "In room",
                isOnline = true,
                tierLevel = msg.senderTierLevel,
                streakDays = 0,
                relationship = "none",
                inRoom = true,
                isHostViewer = roomState.isHost,
                onDismiss = { selectedUser = null },
                onAddOrRemoveFriend = {
                    val target = msg.senderUsername.ifBlank { msg.senderId }
                    if (target.isNotBlank()) onAddFriendByUsername(target)
                },
                onInvite = onOpenLobby,
                onMute = { if (msg.senderId.isNotBlank()) onMuteMember(msg.senderId) },
                onKick = { if (msg.senderId.isNotBlank()) onKickMember(msg.senderId, false) },
                onBan = { if (msg.senderId.isNotBlank()) onKickMember(msg.senderId, true) },
                onBlock = { if (msg.senderId.isNotBlank()) onBlockUser(msg.senderId) }
            )
        }

        // Message input + crisp Canvas send button (Board 4: 40dp, Board 5: 34dp)
        Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(p.divider))

        // Toggleable inline Video Search / +Queue bar (approved 14_PlayerChat.png)
        if (showVideoSearch) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(p.input)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .height(36.dp)
                        .clip(CircleShape)
                        .background(p.surfaceSolid)
                        .border(1.dp, p.border, CircleShape)
                        .padding(horizontal = 11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    TwinsSearchIcon(tint = p.textMuted, size = 13.dp)
                    Box(modifier = Modifier.weight(1f)) {
                        if (videoSearchDraft.isEmpty()) {
                            Text("Search video to add next in queue...", color = p.textMuted, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        BasicTextField(
                            value = videoSearchDraft,
                            onValueChange = {
                                videoSearchDraft = it
                                onSearchQueryChange(it)
                            },
                            singleLine = true,
                            textStyle = TextStyle(color = p.textPrimary, fontSize = 11.5.sp),
                            cursorBrush = SolidColor(p.accent),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(p.accent)
                        .clickable {
                            val pick = suggestions.firstOrNull()
                            val pasted = videoSearchDraft.trim()
                            when {
                                pasted.startsWith("http") -> {
                                    onEnqueueSuggestion(
                                        TwinsLinkPreview(
                                            url = pasted,
                                            title = pasted.removePrefix("https://").removePrefix("http://").take(40),
                                            source = "Queue"
                                        )
                                    )
                                    videoSearchDraft = ""
                                    showVideoSearch = false
                                }
                                pick != null -> {
                                    onEnqueueSuggestion(pick)
                                    videoSearchDraft = ""
                                    showVideoSearch = false
                                }
                            }
                        }
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    Text(
                        text = "+ Add",
                        color = if (p.accent == Color.White) Color.Black else Color.White,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
            }
            Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(p.divider))
        }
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
