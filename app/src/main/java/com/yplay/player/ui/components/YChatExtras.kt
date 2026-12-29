package com.yplay.player.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yplay.player.ui.icons.YAnimatedEqBars
import com.yplay.player.ui.icons.YPlayBrandMark
import com.yplay.player.ui.icons.YPlayBrandWordmark
import com.yplay.player.ui.icons.YReactionBurstIcon
import com.yplay.player.ui.icons.YReactionKind
import com.yplay.player.ui.icons.YSpring
import com.yplay.player.ui.icons.YSpringFeel
import com.yplay.player.ui.icons.rememberReducedMotion
import com.yplay.player.ui.theme.AunixDisplayFont
import com.yplay.player.ui.theme.AunixMonoFont
import com.yplay.player.ui.theme.LocalYPlayPalette

/** Pure-Kotlin chat timestamp parser (`@ 02:14` clickable chips; KMP `commonMain`-ready). */
data class YChatTextSegment(val text: String, val timestampSec: Long? = null)

fun parseChatTimestamps(raw: String): List<YChatTextSegment> {
    if (raw.isEmpty()) return emptyList()
    val regex = Regex("""\b(\d{1,2}):([0-5]\d)\b""")
    val out = mutableListOf<YChatTextSegment>()
    var cursor = 0
    for (m in regex.findAll(raw)) {
        if (m.range.first > cursor) {
            out.add(YChatTextSegment(raw.substring(cursor, m.range.first)))
        }
        val min = m.groupValues[1].toLongOrNull() ?: 0L
        val sec = m.groupValues[2].toLongOrNull() ?: 0L
        out.add(YChatTextSegment(m.value, timestampSec = min * 60L + sec))
        cursor = m.range.last + 1
    }
    if (cursor < raw.length) {
        out.add(YChatTextSegment(raw.substring(cursor)))
    }
    return out
}

/** Playful drop-in pinned message banner for TWINS Chat. */
@Composable
fun YChatPinBanner(
    text: String?,
    onJump: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val p = LocalYPlayPalette.current
    AnimatedVisibility(
        visible = !text.isNullOrBlank(),
        enter = slideInVertically(YSpring.spec(YSpringFeel.Playful)) { -it } + fadeIn(),
        exit = slideOutVertically(YSpring.spec(YSpringFeel.Snappy)) { -it } + fadeOut(),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xFFD89A6A).copy(alpha = 0.16f))
                .clickable(onClick = onJump)
                .padding(horizontal = 12.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "Pinned: ${text.orEmpty()}",
                color = Color(0xFFD89A6A),
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                modifier = Modifier.weight(1f)
            )
            Text(
                text = "Clear",
                color = p.textSecondary,
                fontSize = 10.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.clickable(onClick = onDismiss).padding(start = 8.dp)
            )
        }
    }
}

/** Pure vector reaction strip (zero emojis) using `YReactionBurstIcon`. */
@Composable
fun YChatReactionsStrip(
    activeKind: YReactionKind?,
    onPick: (YReactionKind) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        YReactionKind.entries.forEach { kind ->
            val selected = activeKind == kind
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(if (selected) LocalYPlayPalette.current.accentSoft else LocalYPlayPalette.current.pill)
                    .border(1.dp, LocalYPlayPalette.current.border, CircleShape)
                    .clickable { onPick(kind) },
                contentAlignment = Alignment.Center
            ) {
                YReactionBurstIcon(kind = kind, active = selected, size = 15.dp)
            }
        }
    }
}

/** Claimable daily task model for the XiTrue Tasks view. */
data class YXiTrueTaskItem(
    val id: String,
    val title: String,
    val points: Int,
    val claimed: Boolean = false
)

/** Simple blurred card showing claimable XiTrue daily tasks. */
@Composable
fun YXiTrueDailyTasksCard(
    tasks: List<YXiTrueTaskItem>,
    onClaim: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val p = LocalYPlayPalette.current
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(p.surface)
            .border(1.dp, p.border, RoundedCornerShape(20.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text("Daily Tasks", color = p.textPrimary, fontSize = 13.5.sp, fontWeight = FontWeight.ExtraBold)
        tasks.forEach { t ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(p.pill)
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                    Text(t.title, color = p.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    Text("+${t.points} pts", color = Color(0xFFD89A6A), fontSize = 10.5.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
                }
                val bg = if (t.claimed) p.input else Color(0xFFD89A6A)
                val fg = if (t.claimed) p.textMuted else Color(0xFF16100B)
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(bg)
                        .clickable(enabled = !t.claimed) { onClaim(t.id) }
                        .padding(horizontal = 11.dp, vertical = 5.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(if (t.claimed) "Claimed" else "Claim", color = fg, fontSize = 10.5.sp, fontWeight = FontWeight.ExtraBold)
                }
            }
        }
    }
}

private data class AunixOnboardingSlide(
    val title: String,
    val subtitle: String,
    val gradTop: Color,
    val gradMid: Color,
    val gradBottom: Color,
    val buttonInk: Color
)

/**
 * 5-page full-accent animated onboarding matching the approved AUNIX mockup:
 * zero black screens, zero sparkles, calm breathing accent rings & clean vector icons.
 */
@Composable
fun YOnboardingScreen(
    versionLabel: String,
    dnsStatusLabel: String,
    onGetStarted: () -> Unit,
    modifier: Modifier = Modifier
) {
    val reduced = rememberReducedMotion()
    var slideIndex by remember { mutableIntStateOf(0) }
    val slides = remember {
        listOf(
            AunixOnboardingSlide(
                title = "Welcome to\nAUNIX",
                subtitle = "A clean, fast player built for video, music, downloads and friends.",
                gradTop = Color(0xFFD9182F),
                gradMid = Color(0xFFAA1024),
                gradBottom = Color(0xFF7B0918),
                buttonInk = Color(0xFF9F1122)
            ),
            AunixOnboardingSlide(
                title = "No ads.\nPure focus.",
                subtitle = "Encrypted DoH DNS filtering keeps streams distraction-free with AdGuard on by default.",
                gradTop = Color(0xFF10B981),
                gradMid = Color(0xFF047857),
                gradBottom = Color(0xFF064E3B),
                buttonInk = Color(0xFF065F46)
            ),
            AunixOnboardingSlide(
                title = "Stream & save\nanywhere",
                subtitle = "Play 4K HLS, YouTube, X, Reddit, and local files — or download MP4, MP3 & Opus offline.",
                gradTop = Color(0xFF3B82F6),
                gradMid = Color(0xFF1D4ED8),
                gradBottom = Color(0xFF1E3A8A),
                buttonInk = Color(0xFF1E40AF)
            ),
            AunixOnboardingSlide(
                title = "Watch live\ntogether",
                subtitle = "Host password-locked TWINS rooms with frame-accurate sync, live chat, and zero voice clutter.",
                gradTop = Color(0xFFF59E0B),
                gradMid = Color(0xFFD97706),
                gradBottom = Color(0xFF92400E),
                buttonInk = Color(0xFF92400E)
            ),
            AunixOnboardingSlide(
                title = "You're all set",
                subtitle = "10-band float EQ, XiTrue watch stats, and full local privacy — ready when you are.",
                gradTop = Color(0xFFE11D48),
                gradMid = Color(0xFF9F1239),
                gradBottom = Color(0xFF6B0F2B),
                buttonInk = Color(0xFF881337)
            )
        )
    }

    val current = slides[slideIndex]
    val topColor by animateColorAsState(current.gradTop, if (reduced) snap() else tween(420), label = "obTop")
    val midColor by animateColorAsState(current.gradMid, if (reduced) snap() else tween(420), label = "obMid")
    val botColor by animateColorAsState(current.gradBottom, if (reduced) snap() else tween(420), label = "obBot")

    val breath = if (!reduced) {
        val inf = rememberInfiniteTransition(label = "obBreath")
        val p by inf.animateFloat(
            initialValue = 0.96f,
            targetValue = 1.06f,
            animationSpec = infiniteRepeatable(tween(4200, easing = FastOutSlowInEasing), RepeatMode.Reverse),
            label = "obScale"
        )
        p
    } else 1f

    val checkProgress by animateFloatAsState(
        targetValue = if (slideIndex == 4) 1f else 0f,
        animationSpec = if (reduced) snap() else tween(durationMillis = 620, easing = FastOutSlowInEasing),
        label = "obCheck"
    )

    val view = androidx.compose.ui.platform.LocalView.current
    androidx.compose.runtime.DisposableEffect(view) {
        val win = (view.context as? android.app.Activity)?.window
        val ctrl = win?.let { androidx.core.view.WindowInsetsControllerCompat(it, view) }
        ctrl?.systemBarsBehavior =
            androidx.core.view.WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        ctrl?.hide(androidx.core.view.WindowInsetsCompat.Type.systemBars())
        onDispose {
            ctrl?.show(androidx.core.view.WindowInsetsCompat.Type.systemBars())
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(topColor, midColor, botColor)))
    ) {
        // Calm translucent ambient accent circles (zero sparkles)
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawCircle(
                color = Color.White.copy(alpha = 0.08f),
                radius = size.minDimension * 0.34f * breath,
                center = Offset(size.width * 0.90f, size.height * 0.07f)
            )
            drawCircle(
                color = Color.White.copy(alpha = 0.06f),
                radius = size.minDimension * 0.28f * (2f - breath),
                center = Offset(size.width * 0.08f, size.height * 0.66f)
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .padding(horizontal = 24.dp, vertical = 20.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Top bar: AUNIX tile + Skip
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                    YPlayBrandMark(modifier = Modifier.size(28.dp), showBadgeBackdrop = false)
                    Text(
                        text = "AUNIX",
                        color = Color.White,
                        fontFamily = AunixDisplayFont,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 1.2.sp
                    )
                }
                if (slideIndex < slides.lastIndex) {
                    Text(
                        text = "Skip",
                        color = Color.White,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.14f))
                            .border(1.dp, Color.White.copy(alpha = 0.26f), CircleShape)
                            .clickable(onClick = onGetStarted)
                            .padding(horizontal = 16.dp, vertical = 7.dp)
                    )
                } else {
                    Text(
                        text = versionLabel,
                        color = Color.White.copy(alpha = 0.92f),
                        fontFamily = AunixMonoFont,
                        fontSize = 10.5.sp,
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.14f))
                            .border(1.dp, Color.White.copy(alpha = 0.24f), CircleShape)
                            .padding(horizontal = 11.dp, vertical = 5.dp)
                    )
                }
            }

            // Center hero stage with calm vector icon animation
            AnimatedContent(
                targetState = slideIndex,
                transitionSpec = {
                    if (reduced) fadeIn(snap()) togetherWith fadeOut(snap())
                    else (slideInHorizontally(tween(260)) { it / 5 } + fadeIn(tween(220))) togetherWith
                        (slideOutHorizontally(tween(220)) { -it / 6 } + fadeOut(tween(180)))
                },
                label = "obContent"
            ) { idx ->
                val s = slides[idx]
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(18.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(126.dp)
                            .graphicsLayer(scaleX = breath, scaleY = breath),
                        contentAlignment = Alignment.Center
                    ) {
                        when (idx) {
                            0 -> YPlayBrandMark(modifier = Modifier.size(116.dp))
                            1 -> Box(
                                modifier = Modifier
                                    .size(112.dp)
                                    .clip(RoundedCornerShape(30.dp))
                                    .background(Color.White.copy(alpha = 0.14f))
                                    .border(1.5.dp, Color.White.copy(alpha = 0.30f), RoundedCornerShape(30.dp)),
                                contentAlignment = Alignment.Center
                            ) {
                                Canvas(modifier = Modifier.size(54.dp)) {
                                    val w = size.width
                                    val h = size.height
                                    val shield = Path().apply {
                                        moveTo(w * 0.50f, h * 0.08f)
                                        lineTo(w * 0.86f, h * 0.22f)
                                        cubicTo(w * 0.86f, h * 0.58f, w * 0.70f, h * 0.80f, w * 0.50f, h * 0.92f)
                                        cubicTo(w * 0.30f, h * 0.80f, w * 0.14f, h * 0.58f, w * 0.14f, h * 0.22f)
                                        close()
                                    }
                                    drawPath(shield, Color.White, style = Stroke(w * 0.08f, cap = StrokeCap.Round, join = StrokeJoin.Round))
                                    val tick = Path().apply {
                                        moveTo(w * 0.34f, h * 0.50f)
                                        lineTo(w * 0.45f, h * 0.62f)
                                        lineTo(w * 0.68f, h * 0.38f)
                                    }
                                    drawPath(tick, Color.White, style = Stroke(w * 0.08f, cap = StrokeCap.Round, join = StrokeJoin.Round))
                                }
                            }
                            2 -> Box(
                                modifier = Modifier
                                    .size(112.dp)
                                    .clip(RoundedCornerShape(30.dp))
                                    .background(Color.White.copy(alpha = 0.14f))
                                    .border(1.5.dp, Color.White.copy(alpha = 0.30f), RoundedCornerShape(30.dp)),
                                contentAlignment = Alignment.Center
                            ) {
                                Canvas(modifier = Modifier.size(52.dp)) {
                                    val w = size.width
                                    val h = size.height
                                    drawLine(Color.White, Offset(w * 0.5f, h * 0.14f), Offset(w * 0.5f, h * 0.68f), strokeWidth = w * 0.09f, cap = StrokeCap.Round)
                                    val arrow = Path().apply {
                                        moveTo(w * 0.28f, h * 0.48f)
                                        lineTo(w * 0.50f, h * 0.70f)
                                        lineTo(w * 0.72f, h * 0.48f)
                                    }
                                    drawPath(arrow, Color.White, style = Stroke(w * 0.09f, cap = StrokeCap.Round, join = StrokeJoin.Round))
                                    drawLine(Color.White, Offset(w * 0.18f, h * 0.86f), Offset(w * 0.82f, h * 0.86f), strokeWidth = w * 0.09f, cap = StrokeCap.Round)
                                }
                            }
                            3 -> Box(
                                modifier = Modifier
                                    .size(112.dp)
                                    .clip(RoundedCornerShape(30.dp))
                                    .background(Color.White.copy(alpha = 0.14f))
                                    .border(1.5.dp, Color.White.copy(alpha = 0.30f), RoundedCornerShape(30.dp)),
                                contentAlignment = Alignment.Center
                            ) {
                                Canvas(modifier = Modifier.size(62.dp)) {
                                    val w = size.width
                                    val h = size.height
                                    val r = minOf(w, h) * 0.28f
                                    drawCircle(Color.White, radius = r, center = Offset(w * 0.36f, h * 0.5f), style = Stroke(w * 0.07f))
                                    drawCircle(Color.White, radius = r, center = Offset(w * 0.64f, h * 0.5f), style = Stroke(w * 0.07f))
                                    val play = Path().apply {
                                        moveTo(w * 0.46f, h * 0.41f)
                                        lineTo(w * 0.59f, h * 0.50f)
                                        lineTo(w * 0.46f, h * 0.59f)
                                        close()
                                    }
                                    drawPath(play, Color.White)
                                }
                            }
                            else -> Box(
                                modifier = Modifier
                                    .size(112.dp)
                                    .clip(CircleShape)
                                    .background(Color.White.copy(alpha = 0.16f))
                                    .border(2.dp, Color.White.copy(alpha = 0.38f), CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Canvas(modifier = Modifier.size(56.dp)) {
                                    val w = size.width
                                    val h = size.height
                                    drawArc(
                                        color = Color.White,
                                        startAngle = -90f,
                                        sweepAngle = 360f * checkProgress,
                                        useCenter = false,
                                        style = Stroke(w * 0.08f, cap = StrokeCap.Round)
                                    )
                                    val tick = Path().apply {
                                        moveTo(w * 0.26f, h * 0.52f)
                                        lineTo(w * 0.43f, h * 0.68f)
                                        lineTo(w * 0.74f, h * 0.35f)
                                    }
                                    val pm = PathMeasure().apply { setPath(tick, false) }
                                    val dst = Path()
                                    pm.getSegment(0f, pm.length * checkProgress, dst, true)
                                    drawPath(dst, Color.White, style = Stroke(w * 0.09f, cap = StrokeCap.Round, join = StrokeJoin.Round))
                                }
                            }
                        }
                    }
                    Text(
                        text = s.title,
                        color = Color.White,
                        fontFamily = AunixDisplayFont,
                        fontSize = 31.sp,
                        fontWeight = FontWeight.ExtraBold,
                        lineHeight = 35.sp,
                        textAlign = TextAlign.Center
                    )
                    Text(
                        text = s.subtitle,
                        color = Color.White.copy(alpha = 0.90f),
                        fontSize = 14.5.sp,
                        lineHeight = 21.sp,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 8.dp)
                    )
                }
            }

            // Bottom indicator + white pill CTA + calm footer
            Column(
                modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(7.dp), verticalAlignment = Alignment.CenterVertically) {
                    slides.indices.forEach { i ->
                        val active = i == slideIndex
                        val w by animateDpAsState(if (active) 24.dp else 7.dp, if (reduced) snap() else YSpring.spec(YSpringFeel.Snappy), label = "obDot")
                        Box(
                            modifier = Modifier
                                .height(7.dp)
                                .width(w)
                                .clip(CircleShape)
                                .background(if (active) Color.White else Color.White.copy(alpha = 0.36f))
                                .clickable { slideIndex = i }
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .clip(CircleShape)
                        .background(Color.White)
                        .yPressScaleClickable {
                            if (slideIndex < slides.lastIndex) slideIndex++ else onGetStarted()
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (slideIndex < slides.lastIndex) "Next" else "Get Started",
                        color = current.buttonInk,
                        fontFamily = AunixDisplayFont,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
                Text(
                    text = "${slideIndex + 1} of ${slides.size}",
                    color = Color.White.copy(alpha = 0.78f),
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Medium
                )
            }
        }
    }
}

/** New Help & Reports page with live diagnostics summary and quick submit action. */
@Composable
fun YHelpReportsScreen(
    versionLabel: String,
    dnsActive: Boolean,
    diagnosticsSummary: String,
    onSubmitReport: () -> Unit,
    bottomPadding: PaddingValues,
    modifier: Modifier = Modifier
) {
    val p = LocalYPlayPalette.current
    val uriHandler = androidx.compose.ui.platform.LocalUriHandler.current
    var faqQuery by remember { androidx.compose.runtime.mutableStateOf("") }
    var selectedTopic by remember { androidx.compose.runtime.mutableStateOf("twins") }
    val faqTopics = remember {
        listOf(
            "twins" to "TWINS Watch Party & Sync",
            "dns" to "AdGuard & Private DNS",
            "downloads" to "Downloads & MP3 / Opus",
            "youtube" to "YouTube Feed & Sign-In",
            "backup" to "Backup .zip & Restore"
        )
    }
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp)
            .padding(top = 12.dp, bottom = bottomPadding.calculateBottomPadding() + 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .background(p.surface)
                .border(1.dp, p.border, RoundedCornerShape(20.dp))
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text("Website & FAQ", color = p.textPrimary, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(p.input)
                    .border(1.dp, p.border, RoundedCornerShape(14.dp))
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(modifier = Modifier.weight(1f)) {
                    if (faqQuery.isEmpty()) {
                        Text(
                            text = "Search FAQ query...",
                            color = p.textMuted,
                            fontSize = 13.sp,
                            maxLines = 1
                        )
                    }
                    androidx.compose.foundation.text.BasicTextField(
                        value = faqQuery,
                        onValueChange = { faqQuery = it },
                        singleLine = true,
                        textStyle = androidx.compose.material3.MaterialTheme.typography.bodyMedium.copy(color = p.textPrimary, fontSize = 13.sp),
                        cursorBrush = androidx.compose.ui.graphics.SolidColor(p.accent),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
            YSelectOptionList(
                options = faqTopics,
                selectedKey = selectedTopic,
                onSelect = { key ->
                    selectedTopic = key
                    faqQuery = key
                }
            )
            YAccentButton(
                text = if (faqQuery.isBlank()) "Visit Website" else "Open FAQ on Website",
                onClick = {
                    val q = faqQuery.trim()
                    val url = if (q.isEmpty()) {
                        "https://yuan-desu-ultea.github.io/Y-Play/"
                    } else {
                        "https://yuan-desu-ultea.github.io/Y-Play/?q=${java.net.URLEncoder.encode(q, "UTF-8")}#faq"
                    }
                    runCatching { uriHandler.openUri(url) }
                },
                modifier = Modifier.fillMaxWidth()
            )
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .background(p.surface)
                .border(1.dp, p.border, RoundedCornerShape(20.dp))
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Version", color = p.textSecondary, fontSize = 12.5.sp)
                Text(versionLabel, color = p.textPrimary, fontFamily = FontFamily.Monospace, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("DNS Resolver", color = p.textSecondary, fontSize = 12.5.sp)
                Text(if (dnsActive) "Active" else "Off", color = if (dnsActive) p.success else p.textMuted, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
        }
        YAccentButton(
            text = "Submit Issue Report",
            onClick = onSubmitReport,
            modifier = Modifier.fillMaxWidth()
        )
    }
}
