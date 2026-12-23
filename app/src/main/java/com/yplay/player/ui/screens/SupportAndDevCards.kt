package com.yplay.player.ui.screens

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import com.yplay.player.BuildConfig
import com.yplay.player.R
import com.yplay.player.data.DiagnosticEntry
import com.yplay.player.data.XiTrueSummary
import com.yplay.player.data.YPlaySettings
import com.yplay.player.playback.NativePlaybackStatus
import com.yplay.player.ui.components.YAccentButton
import com.yplay.player.ui.components.YDivider
import com.yplay.player.ui.components.YMatteCard
import com.yplay.player.ui.components.YSecondaryPill
import com.yplay.player.ui.components.YSectionLabel
import com.yplay.player.ui.components.YSegmentedPills
import com.yplay.player.ui.components.YToggleRow
import com.yplay.player.ui.icons.BugCodeIcon
import com.yplay.player.ui.icons.ChevronIcon
import com.yplay.player.ui.icons.CloseIcon
import com.yplay.player.ui.icons.CopyClipIcon
import com.yplay.player.ui.icons.HelpShieldIcon
import com.yplay.player.ui.icons.InfoCircleIcon
import com.yplay.player.ui.icons.LocalYPlayMotionMode
import com.yplay.player.ui.icons.RecapSparkIcon
import com.yplay.player.ui.icons.SearchCloseIcon
import com.yplay.player.ui.icons.YSpring
import com.yplay.player.ui.icons.YSpringFeel
import com.yplay.player.ui.icons.rememberReducedMotion
import com.yplay.player.ui.icons.rememberYHaptics
import com.yplay.player.ui.state.NativeUiState
import com.yplay.player.ui.state.SettingsSubPage
import com.yplay.player.ui.state.YPlayController
import com.yplay.player.ui.theme.LocalYPlayPalette
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

private enum class HoloCardPhase { REST, INTRO, OPEN, OUTRO }

data class HelpDocEntry(
    val id: String,
    val category: String,
    val title: String,
    val summary: String,
    val steps: List<String>,
    val keywords: List<String>,
    val targetSetting: SettingsSubPage? = null,
    val targetLabel: String? = null
)

object HelpQueryKnowledgeBase {
    val entries: List<HelpDocEntry> = listOf(
        HelpDocEntry(
            id = "how_to_use",
            category = "Getting Started",
            title = "How to use Y Play",
            summary = "Stream links in-app, save MP4 or audio files, organize playlists, and track XiTrue stats.",
            steps = listOf(
                "1. Open Stream, paste any YouTube, X, TikTok, Instagram, Reddit, Pinterest, or direct MP4/HLS link, and tap Play.",
                "2. Tap Home for Continue Watching, the XiTrue card carousel, YT Feed, Library, Playlists, and Downloads.",
                "3. Share any video URL or .html XT Card directly to Y Play to open immediately inside the app."
            ),
            keywords = listOf("how", "use", "start", "guide", "tutorial", "play", "link", "app", "what"),
            targetSetting = null
        ),
        HelpDocEntry(
            id = "not_working",
            category = "Troubleshooting",
            title = "Link failed or video is not working",
            summary = "Switch extraction backend, enable WebView sniffer, or refresh cookies for age/login links.",
            steps = listOf(
                "1. Tap Server on the Stream card and try Native, Piped, Invidious, Cobalt, or yt-dlp-only.",
                "2. Under Settings > Sources and extractors, verify the platform toggle and WebView network sniffer are enabled.",
                "3. For age-restricted or member links, sign in under Settings > Login and cookies, or run Check Bug Report below."
            ),
            keywords = listOf("not", "working", "broken", "fail", "failed", "error", "fix", "bug", "issue", "crash", "extract"),
            targetSetting = SettingsSubPage.STREAMING,
            targetLabel = "Open Streaming"
        ),
        HelpDocEntry(
            id = "buffering",
            category = "Performance",
            title = "Video buffering, chops, or heating up",
            summary = "Use Hybrid SurfaceView playback with Low-RAM buffer mode and Lite motion if your phone runs hot.",
            steps = listOf(
                "1. Under Settings > Appearance, switch Performance profile to Balanced or Lite, and keep Low-RAM buffer enabled.",
                "2. Lower startup buffer or clear stale stream cache under Settings > Speed and cache.",
                "3. Normal Fit/Fill video uses zero-copy SurfaceView hardware scanout to keep idle CPU & battery cool."
            ),
            keywords = listOf("buffer", "buffering", "lag", "slow", "chop", "choppy", "heat", "hot", "battery", "cpu", "cache"),
            targetSetting = SettingsSubPage.SPEED,
            targetLabel = "Speed & Cache"
        ),
        HelpDocEntry(
            id = "gestures_2x",
            category = "Player & Gestures",
            title = "Hold 2x speed, pinch zoom & safe margins",
            summary = "Long-press video for 2x, pinch with two fingers to zoom (1.0x–2.5x), and guard edges against back swipes.",
            steps = listOf(
                "1. Press and hold inside the video area to engage temporary 2.0x boost; release to return to prior speed.",
                "2. Use two fingers on the stage to pinch zoom up to 2.5x and pan, then tap the Reset pill to return to Fit.",
                "3. Swipe left edge vertically for brightness, right edge for volume, and adjust Safe Gesture Margin to prevent back-swipe triggers."
            ),
            keywords = listOf("gesture", "gestures", "2x", "hold", "long", "press", "pinch", "zoom", "margin", "safe", "brightness", "volume", "scrub"),
            targetSetting = SettingsSubPage.GESTURES,
            targetLabel = "Gesture Settings"
        ),
        HelpDocEntry(
            id = "subtitles",
            category = "Subtitles & Audio",
            title = "Captions, language & 6-Band EQ",
            summary = "Pick default subtitle language, load local .srt/.vtt/.ttml files, shift timing delay, and tune EQ.",
            steps = listOf(
                "1. Tap the CC icon in the player HUD or Subs tile to toggle captions and load external .srt/.vtt files.",
                "2. Set your preferred subtitle language and background opacity under Settings > Subtitles.",
                "3. Tap EQ in the player toolstrip to choose Flat, Bass, Vocal, Cinema, Live, or custom 6-band curves."
            ),
            keywords = listOf("subtitle", "subtitles", "captions", "cc", "sync", "delay", "eq", "equalizer", "audio", "bass"),
            targetSetting = SettingsSubPage.SUBTITLES,
            targetLabel = "Subtitle Settings"
        ),
        HelpDocEntry(
            id = "downloads",
            category = "Offline Downloads",
            title = "Saving MP4 video or MP3 / Opus / M4A audio",
            summary = "Sequential Video -> Audio -> Mix pipeline with timeout retries, bitrate selection, and embedded cover art.",
            steps = listOf(
                "1. Tap Download on any link or active video, choose MP4 resolution or MP3/Opus/M4A bitrate (96–320k), and edit the filename.",
                "2. Adaptive streams download video first, audio second, and mux cleanly via FFmpeg/MediaMuxer with auto retries.",
                "3. Enable Embed cover art and control simultaneous active downloads (1–3) or custom SAF folders under Settings > Downloads."
            ),
            keywords = listOf("download", "downloads", "save", "mp3", "opus", "m4a", "mp4", "mux", "timeout", "folder", "bitrate", "cover"),
            targetSetting = SettingsSubPage.DOWNLOADS,
            targetLabel = "Download Settings"
        ),
        HelpDocEntry(
            id = "xitrue_privacy",
            category = "Network & Privacy",
            title = "How XiTrue ranks, tasks & XT Card work",
            summary = "8 ranks (Wood -> Crimson) earned from audible playback (1h = 10 pts) and 32 offline tasks, stored privately on-device.",
            steps = listOf(
                "1. Watch or listen unmuted (muted playback earns 0 pts) and complete 4 tasks per rank; swipe the Home carousel or Profile for your XT Card.",
                "2. Share at 1080×1350 PNG (QR holds app download link only) or expiring offline .html XT Cards, or pause tracking under Settings > Privacy.",
                "3. Turn off On-device XiTrue stats collection or enable Incognito mode anytime; rank and peak points never drop."
            ),
            keywords = listOf("xitrue", "xt", "rank", "wood", "crimson", "points", "tasks", "heatmap", "stats", "streak", "privacy", "incognito"),
            targetSetting = SettingsSubPage.PRIVACY,
            targetLabel = "Privacy"
        ),
        HelpDocEntry(
            id = "private_dns",
            category = "Network & Privacy",
            title = "Private DoH DNS, custom host & ad/popup blocker",
            summary = "AdGuard DNS by default with custom DoH host support, localhost proxy enforcement, and backend popup/ad blocking while sniffing.",
            steps = listOf(
                "1. Open Settings > Network (or tap the top-right server selector on Stream) and pick AdGuard, Cloudflare, Quad9, Google, NextDNS, or Custom.",
                "2. Enter any custom DNS host or DoH URL (like dns.adguard.com); Y Play routes extraction, downloader, and WebView sniffer sockets locally.",
                "3. Known ad/tracker hosts and off-site popup redirects are dropped automatically in the backend while keeping playback domains intact."
            ),
            keywords = listOf("dns", "doh", "custom", "adguard", "cloudflare", "quad9", "adblock", "popup", "blocker", "network"),
            targetSetting = SettingsSubPage.NETWORK,
            targetLabel = "Network"
        )
    )

    fun search(query: String): List<HelpDocEntry> {
        val clean = query.trim().lowercase()
        if (clean.isBlank()) return entries
        val tokens = clean.split(Regex("""\s+""")).filter { it.length >= 2 }
        if (tokens.isEmpty()) return entries
        return entries
            .map { entry ->
                val titleLo = entry.title.lowercase()
                val sumLo = entry.summary.lowercase()
                val catLo = entry.category.lowercase()
                val bodyLo = entry.steps.joinToString(" ").lowercase()
                var score = 0
                if (titleLo.contains(clean)) score += 20
                if (sumLo.contains(clean)) score += 12
                for (tok in tokens) {
                    if (entry.keywords.any { it.contains(tok) || tok.contains(it) }) score += 8
                    if (titleLo.contains(tok)) score += 6
                    if (catLo.contains(tok)) score += 4
                    if (sumLo.contains(tok)) score += 3
                    if (bodyLo.contains(tok)) score += 2
                }
                entry to score
            }
            .filter { it.second > 0 }
            .sortedByDescending { it.second }
            .map { it.first }
    }
}

/**
 * Full-screen dark-black overlay hosting the Radial Dot-Matrix Intro/Outro <-> Double-Sided
 * 3D Hologram Card. Stays completely hidden (`0%` CPU) until any `(i)` button opens it.
 */
@Composable
fun HoloDevCardOverlayHost(
    visible: Boolean,
    bugCode: String,
    controller: YPlayController,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (!visible) return

    val p = LocalYPlayPalette.current
    val haptics = rememberYHaptics()
    val reduced = rememberReducedMotion()
    val motionMode = LocalYPlayMotionMode.current
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current.density

    var phase by remember {
        mutableStateOf(if (reduced) HoloCardPhase.OPEN else HoloCardPhase.INTRO)
    }
    var scrimVisible by remember { mutableStateOf(false) }
    var isFlipped by remember { mutableStateOf(false) }
    var isDraggingTilt by remember { mutableStateOf(false) }

    var targetSpotX by remember { mutableFloatStateOf(0.68f) }
    var targetSpotY by remember { mutableFloatStateOf(0.28f) }
    var targetRotX by remember { mutableFloatStateOf(0f) }
    var targetRotY by remember { mutableFloatStateOf(0f) }

    var surfaceFormed by remember { mutableStateOf(reduced) }
    var detailsLoaded by remember { mutableStateOf(reduced) }
    var headlineIndex by remember { mutableIntStateOf(0) }

    LaunchedEffect(Unit) {
        scrimVisible = true
        if (!reduced) {
            isFlipped = false
            phase = HoloCardPhase.INTRO
            surfaceFormed = false
            detailsLoaded = false
            delay(500L)
            if (phase == HoloCardPhase.INTRO) surfaceFormed = true
            delay(260L)
            if (phase == HoloCardPhase.INTRO) {
                detailsLoaded = true
                phase = HoloCardPhase.OPEN
            }
        }
    }
    fun triggerDismissOutro() {
        haptics.click()
        if (reduced) {
            onDismiss()
            return
        }
        if (phase == HoloCardPhase.OUTRO) return
        phase = HoloCardPhase.OUTRO
        detailsLoaded = false
        scope.launch {
            delay(160L)
            surfaceFormed = false
            delay(420L)
            scrimVisible = false
            delay(180L)
            phase = HoloCardPhase.REST
            isFlipped = false
            onDismiss()
        }
    }

    BackHandler(enabled = visible) {
        triggerDismissOutro()
    }

    // Rotate hero headline copy smoothly only while card is OPEN
    LaunchedEffect(phase) {
        while (phase == HoloCardPhase.OPEN) {
            delay(2800L)
            headlineIndex = (headlineIndex + 1) % 3
        }
    }

    // Hardware Choreographer orbit ONLY when OPEN + not dragging
    val orbitActive = phase == HoloCardPhase.OPEN && !isDraggingTilt && !reduced
    val orbitPhaseState = if (orbitActive) {
        val infiniteTransition = rememberInfiniteTransition(label = "holoOrbit")
        infiniteTransition.animateFloat(
            initialValue = 0f,
            targetValue = (2.0 * Math.PI).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 6800, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "holoOrbitAngle"
        )
    } else {
        null
    }

    val scrimAlpha by animateFloatAsState(
        targetValue = if (scrimVisible) 0.94f else 0f,
        animationSpec = if (reduced) snap() else tween(260),
        label = "holoScrimAlpha"
    )
    val dragRotXState = animateFloatAsState(
        targetValue = if (isDraggingTilt) targetRotX else 0f,
        animationSpec = YSpring.adaptiveSpec(YSpringFeel.Snappy, motionMode, reduced),
        label = "dragRotX"
    )
    val dragRotYState = animateFloatAsState(
        targetValue = if (isDraggingTilt) targetRotY else 0f,
        animationSpec = YSpring.adaptiveSpec(YSpringFeel.Snappy, motionMode, reduced),
        label = "dragRotY"
    )
    val dragSpotXState = animateFloatAsState(
        targetValue = targetSpotX,
        animationSpec = YSpring.adaptiveSpec(YSpringFeel.Snappy, motionMode, reduced),
        label = "dragSpotX"
    )
    val dragSpotYState = animateFloatAsState(
        targetValue = targetSpotY,
        animationSpec = YSpring.adaptiveSpec(YSpringFeel.Snappy, motionMode, reduced),
        label = "dragSpotY"
    )

    val flipRotYState = animateFloatAsState(
        targetValue = if (isFlipped) 180f else 0f,
        animationSpec = YSpring.adaptiveSpec(YSpringFeel.Smooth, motionMode, reduced),
        label = "holoFlipRotY"
    )
    val flipRotY = flipRotYState.value
    val surfaceAlphaState = animateFloatAsState(
        targetValue = if (surfaceFormed) 1f else 0f,
        animationSpec = if (reduced) snap() else tween(420),
        label = "holoSurfaceAlpha"
    )
    val surfaceScaleState = animateFloatAsState(
        targetValue = if (surfaceFormed) 1f else 0.86f,
        animationSpec = YSpring.adaptiveSpec(YSpringFeel.Smooth, motionMode, reduced),
        label = "holoSurfaceScale"
    )
    val detailAlpha by animateFloatAsState(
        targetValue = if (detailsLoaded) 1f else 0f,
        animationSpec = if (reduced) snap() else tween(340),
        label = "holoDetailAlpha"
    )

    val waveTarget = when (phase) {
        HoloCardPhase.REST -> 0f
        HoloCardPhase.INTRO -> 1.45f
        HoloCardPhase.OPEN -> 1.45f
        HoloCardPhase.OUTRO -> if (surfaceFormed) 1.45f else 0f
    }
    val waveRadiusState = animateFloatAsState(
        targetValue = waveTarget,
        animationSpec = if (reduced) snap() else tween(if (phase == HoloCardPhase.OUTRO) 460 else 580),
        label = "holoWaveRadius"
    )
    val showWaveRing = phase == HoloCardPhase.INTRO || phase == HoloCardPhase.OUTRO

    val cardRadius = 28.dp
    val cardShape = RoundedCornerShape(cardRadius)
    val isIce = !p.isDark
    val fgColor = if (isIce) Color(0xFF0F172A) else Color(0xFFF8FAFC)
    val mutedColor = fgColor.copy(alpha = 0.72f)
    val pillBg = if (isIce) Color.White.copy(alpha = 0.72f) else Color.White.copy(alpha = 0.12f)
    val pillBorder = if (isIce) Color.White.copy(alpha = 0.94f) else Color.White.copy(alpha = 0.22f)
    val tileBg = if (isIce) Color.White.copy(alpha = 0.56f) else Color.White.copy(alpha = 0.08f)
    val tileBorder = if (isIce) Color(0xFF0F172A).copy(alpha = 0.08f) else Color.White.copy(alpha = 0.14f)

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = scrimAlpha))
            .pointerInput(phase) {
                detectTapGestures(onTap = { triggerDismissOutro() })
            }
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 18.dp, vertical = 20.dp),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 360.dp)
                .height(404.dp)
                .graphicsLayer {
                    val angle = orbitPhaseState?.value ?: 0f
                    val tiltX = if (orbitActive) -sin(angle) * 6.5f else dragRotXState.value
                    val baseTiltY = if (orbitActive) cos(angle) * 8.5f else dragRotYState.value
                    val effTiltY = if (flipRotYState.value > 90f) -baseTiltY else baseTiltY
                    val s = surfaceScaleState.value
                    cameraDistance = 14f * density
                    rotationX = tiltX
                    rotationY = effTiltY + flipRotYState.value
                    scaleX = s
                    scaleY = s
                }
                .shadow(
                    elevation = if (surfaceFormed) 22.dp else 0.dp,
                    shape = cardShape,
                    clip = false
                )
                .clip(cardShape)
                .pointerInput(phase) {
                    detectTapGestures(
                        onTap = {
                            if (phase == HoloCardPhase.OPEN) {
                                haptics.click()
                                isFlipped = !isFlipped
                            }
                        }
                    )
                }
                .pointerInput(phase) {
                    if (phase != HoloCardPhase.OPEN) return@pointerInput
                    detectDragGestures(
                        onDragStart = { isDraggingTilt = true },
                        onDragEnd = {
                            isDraggingTilt = false
                            targetRotX = 0f
                            targetRotY = 0f
                        },
                        onDragCancel = {
                            isDraggingTilt = false
                            targetRotX = 0f
                            targetRotY = 0f
                        }
                    ) { change, _ ->
                        change.consume()
                        val w = size.width.coerceAtLeast(1).toFloat()
                        val h = size.height.coerceAtLeast(1).toFloat()
                        val nx = (change.position.x / w).coerceIn(0f, 1f)
                        val ny = (change.position.y / h).coerceIn(0f, 1f)
                        targetSpotX = nx
                        targetSpotY = ny
                        targetRotY = (nx - 0.5f) * 20f
                        targetRotX = (0.5f - ny) * 16f
                    }
                }
        ) {
                    // Glassmorphic Crimson / Ice Frost Backdrop + Specular Rim + Dot Matrix (0 recomposition on orbit)
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val sAlpha = surfaceAlphaState.value
                        val angle = orbitPhaseState?.value ?: 0f
                        val rawSpotX = if (orbitActive) 0.5f + cos(angle) * 0.34f else dragSpotXState.value
                        val curSpotY = if (orbitActive) 0.42f + sin(angle) * 0.28f else dragSpotYState.value
                        val effectiveSpotX = if (flipRotYState.value > 90f) 1f - rawSpotX else rawSpotX

                        if (sAlpha > 0.01f) {
                            if (isIce) {
                                drawRect(
                                    brush = Brush.verticalGradient(
                                        listOf(
                                            Color(0xFAFFFFFF).copy(alpha = sAlpha),
                                            Color(0xF2DCF1FA).copy(alpha = sAlpha),
                                            Color(0xEAADE4F7).copy(alpha = sAlpha)
                                        )
                                    )
                                )
                            } else {
                                drawRect(
                                    brush = Brush.verticalGradient(
                                        listOf(
                                            Color(0xFF16161C).copy(alpha = sAlpha),
                                            Color(0xFF101016).copy(alpha = sAlpha)
                                        )
                                    )
                                )
                                drawCircle(
                                    brush = Brush.radialGradient(
                                        colors = listOf(
                                            Color(0xFFEB223E).copy(alpha = 0.78f * sAlpha),
                                            Color(0xFFA41026).copy(alpha = 0.36f * sAlpha),
                                            Color.Transparent
                                        ),
                                        center = Offset(size.width * 0.74f, size.height * 0.94f),
                                        radius = size.maxDimension * 0.78f
                                    )
                                )
                            }

                            // Iridescent Hologram foil beam tracking tilt hotspot
                            val beamCenter = Offset(size.width * effectiveSpotX, size.height * curSpotY)
                            drawCircle(
                                brush = Brush.radialGradient(
                                    colors = listOf(
                                        Color.White.copy(alpha = (if (isIce) 0.42f else 0.18f) * sAlpha),
                                        Color(0xFF38BDF8).copy(alpha = 0.11f * sAlpha),
                                        Color(0xFFFF5A82).copy(alpha = 0.10f * sAlpha),
                                        Color.Transparent
                                    ),
                                    center = beamCenter,
                                    radius = size.maxDimension * 0.56f
                                ),
                                center = beamCenter,
                                radius = size.maxDimension * 0.56f
                            )
                        }

                        // Radial Dot-Matrix Lattice (Illuminates along Intro/Outro wave & Hologram Spotlight)
                        val waveRad = waveRadiusState.value
                        if (waveRad > 0.01f) {
                            val step = 12.dp.toPx().coerceAtLeast(12f)
                            val cx = size.width * 0.5f
                            val cy = size.height * 0.5f
                            val maxRad = hypot(cx, cy).coerceAtLeast(1f)
                            val beamX = size.width * effectiveSpotX
                            val beamY = size.height * curSpotY
                            val dotBaseColor = if (surfaceFormed) fgColor else p.accent
                            var dy = step
                            while (dy < size.height - step * 0.5f) {
                                var dx = step
                                while (dx < size.width - step * 0.5f) {
                                    val cDist = hypot(dx - cx, dy - cy) / maxRad
                                    if (cDist <= waveRad) {
                                        val ringBoost = if (showWaveRing) {
                                            (1f - abs(cDist - waveRad) / 0.22f).coerceIn(0f, 1f) * 0.62f
                                        } else 0f
                                        val spotDist = hypot(dx - beamX, dy - beamY)
                                        val spotFocus = if (surfaceFormed) (1f - spotDist / (size.minDimension * 0.42f)).coerceIn(0f, 1f) else 0f
                                        val dotAlpha = ((if (surfaceFormed) 0.065f else 0.18f) + spotFocus * 0.28f + ringBoost).coerceIn(0f, 0.92f)
                                        val dotR = (0.8.dp.toPx() + spotFocus * 0.9f + ringBoost * 1.6f)
                                        val c = if (ringBoost > 0.16f && !surfaceFormed) p.accent else dotBaseColor
                                        drawCircle(color = c.copy(alpha = dotAlpha), radius = dotR, center = Offset(dx, dy))
                                    }
                                    dx += step
                                }
                                dy += step
                            }
                        }

                        // Specular Glass Border Rim when formed (drawn inside Canvas for 0-recomp orbit)
                        if (surfaceFormed) {
                            val rPx = cardRadius.toPx()
                            drawRoundRect(
                                brush = Brush.radialGradient(
                                    colors = listOf(
                                        Color.White.copy(alpha = if (isIce) 0.95f else 0.48f),
                                        pillBorder,
                                        Color.Transparent
                                    ),
                                    center = Offset(effectiveSpotX * size.width, curSpotY * size.height),
                                    radius = size.maxDimension * 0.75f
                                ),
                                cornerRadius = CornerRadius(rPx, rPx),
                                style = Stroke(width = 1.dp.toPx())
                            )
                        }
                    }

                    // Boot / Collapsing Dot-Matrix Center Label
                    if (!surfaceFormed) {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(p.surfaceSolid.copy(alpha = 0.88f))
                                    .border(1.dp, p.accent.copy(alpha = 0.45f), CircleShape)
                                    .padding(horizontal = 14.dp, vertical = 7.dp)
                            ) {
                                Text(
                                    text = if (phase == HoloCardPhase.OUTRO) "COLLAPSING TO (i)..." else "MATRIX FORMING...",
                                    color = p.accentText,
                                    fontSize = 12.sp,
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }

                    val showBack = flipRotY > 90f
                    // Card Face Content
                    if (!showBack) {
                        // FRONT FACE (0°): PFP Avatar + Kinetic Headline + 6 Core Feature/Update Tiles
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .alpha(detailAlpha)
                                .padding(18.dp),
                            verticalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(38.dp)
                                            .clip(CircleShape)
                                            .border(
                                                1.8.dp,
                                                Brush.linearGradient(listOf(Color.White, p.accent, Color(0xFF38BDF8))),
                                                CircleShape
                                            )
                                            .padding(2.dp)
                                    ) {
                                        Image(
                                            painter = painterResource(id = R.drawable.dev_pfp_yuan),
                                            contentDescription = "Yuan Xieng avatar",
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize().clip(CircleShape)
                                        )
                                    }
                                    Column {
                                        Text("Y Play Core", color = fgColor, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                                        Text("v${BuildConfig.VERSION_NAME} · $bugCode", color = mutedColor, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                                    }
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Box(
                                        modifier = Modifier
                                            .clip(CircleShape)
                                            .background(pillBg)
                                            .border(1.dp, pillBorder, CircleShape)
                                            .clickable {
                                                haptics.click()
                                                isFlipped = true
                                            }
                                            .padding(horizontal = 11.dp, vertical = 5.dp)
                                    ) {
                                        Text("Flip", color = fgColor, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                    }
                                    Box(
                                        modifier = Modifier
                                            .size(32.dp)
                                            .clip(CircleShape)
                                            .background(pillBg)
                                            .border(1.dp, pillBorder, CircleShape)
                                            .clickable { triggerDismissOutro() },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        CloseIcon(size = 15.dp, tint = fgColor, contentDescription = "Close hologram card")
                                    }
                                }
                            }

                            // Kinetic Vertical Fade Display Headline
                            AnimatedContent(
                                targetState = headlineIndex,
                                transitionSpec = {
                                    if (reduced) {
                                        fadeIn(androidx.compose.animation.core.snap()) togetherWith fadeOut(androidx.compose.animation.core.snap())
                                    } else {
                                        (slideInVertically(tween(420)) { it / 3 } + fadeIn(tween(420))) togetherWith
                                            (slideOutVertically(tween(340)) { -it / 3 } + fadeOut(tween(340)))
                                    }
                                },
                                label = "holoHeroFade"
                            ) { idx ->
                                val (head, sub) = when (idx) {
                                    1 -> "v${BuildConfig.VERSION_NAME}\nCore Upgrade." to "Hybrid SurfaceView + Spring UI + Haptics"
                                    2 -> "Android 10–16\n120Hz Player." to "XiTrue XT Card + Live Audio & Auto Bug Code"
                                    else -> "Hello, I'm\nYuan Xieng." to "Tap card or Flip for GitHub PFP & notes"
                                }
                                Column {
                                    Text(
                                        text = head,
                                        color = fgColor,
                                        fontSize = 24.sp,
                                        lineHeight = 27.sp,
                                        fontWeight = FontWeight.ExtraBold
                                    )
                                    Spacer(Modifier.height(4.dp))
                                    Text(text = sub, color = mutedColor, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }

                            // Staggered Feature & v1.2.0 Update Tiles
                            val features = listOf(
                                "Hybrid 120Hz Stage" to Color(0xFFFB7185),
                                "2x Hold · Pinch Zoom" to Color(0xFF38BDF8),
                                "YHaptics Engine" to Color(0xFF34D399),
                                "XiTrue XT Card" to Color(0xFFFBBF24),
                                "Auto Crash + Bug ID" to Color(0xFFA78BFA),
                                "MP3 · Opus · 4K Save" to Color(0xFFF472B6)
                            )
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                features.chunked(2).forEach { pair ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        pair.forEach { (label, dotCol) ->
                                            Row(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .clip(RoundedCornerShape(12.dp))
                                                    .background(tileBg)
                                                    .border(1.dp, tileBorder, RoundedCornerShape(12.dp))
                                                    .padding(horizontal = 9.dp, vertical = 7.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                Box(Modifier.size(6.dp).clip(CircleShape).background(dotCol))
                                                Text(label, color = fgColor, fontSize = 12.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            }
                                        }
                                    }
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "@yuanxieng",
                                    color = mutedColor,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.clickable {
                                        haptics.click()
                                        if (!controller.openExternalLink("instagram://user?username=yuanxieng", "com.instagram.android")) {
                                            controller.openExternalLink("https://ig.me/m/yuanxieng")
                                        }
                                    }
                                )
                                Box(
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .background(pillBg)
                                        .border(1.dp, pillBorder, CircleShape)
                                        .clickable {
                                            haptics.click()
                                            isFlipped = true
                                        }
                                        .padding(horizontal = 12.dp, vertical = 6.dp)
                                ) {
                                    Text("Profile & Changelog", color = fgColor, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                    } else {
                        // BACK FACE (180°): Mirrored inside 3D rotationY so text reads crisply L->R
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer { rotationY = 180f }
                                .alpha(detailAlpha)
                                .padding(18.dp),
                            verticalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.Top
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(50.dp)
                                            .clip(CircleShape)
                                            .border(
                                                2.dp,
                                                Brush.linearGradient(listOf(Color.White, p.accent, Color(0xFF38BDF8))),
                                                CircleShape
                                            )
                                            .padding(2.5.dp)
                                    ) {
                                        Image(
                                            painter = painterResource(id = R.drawable.dev_pfp_yuan),
                                            contentDescription = "Yuan Xieng profile picture",
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize().clip(CircleShape)
                                        )
                                    }
                                    Column {
                                        Text("Yuan Xieng", color = fgColor, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                                        Text("@yuan-desu-ultea · GitHub", color = mutedColor, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Box(
                                        modifier = Modifier
                                            .clip(CircleShape)
                                            .background(pillBg)
                                            .border(1.dp, pillBorder, CircleShape)
                                            .clickable {
                                                haptics.click()
                                                isFlipped = false
                                            }
                                            .padding(horizontal = 10.dp, vertical = 5.dp)
                                    ) {
                                        Text("Front", color = fgColor, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                    }
                                    Box(
                                        modifier = Modifier
                                            .size(32.dp)
                                            .clip(CircleShape)
                                            .background(pillBg)
                                            .border(1.dp, pillBorder, CircleShape)
                                            .clickable { triggerDismissOutro() },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        CloseIcon(size = 15.dp, tint = fgColor, contentDescription = "Close hologram card")
                                    }
                                }
                            }

                            // Changelog box inside back face
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(if (isIce) Color.White.copy(alpha = 0.56f) else Color.Black.copy(alpha = 0.28f))
                                    .border(1.dp, tileBorder, RoundedCornerShape(16.dp))
                                    .padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text("What's New · v${BuildConfig.VERSION_NAME}", color = fgColor, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                    Text("code ${BuildConfig.VERSION_CODE}", color = mutedColor, fontSize = 12.sp, fontFamily = FontFamily.Monospace)
                                }
                                Text("· GPU-Smooth Carousel & Exact-Location Back Stack", color = fgColor.copy(alpha = 0.88f), fontSize = 12.sp)
                                Text("· TWINS E2EE Watch Party, Presence & Friend Codes", color = fgColor.copy(alpha = 0.88f), fontSize = 12.sp)
                                Text("· Clean Settings, HUD Chat Layout & PiP Scale Fix", color = fgColor.copy(alpha = 0.88f), fontSize = 12.sp)
                            }

                            // 3-Column Metrics Strip
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(if (isIce) Color.White.copy(alpha = 0.50f) else Color.Black.copy(alpha = 0.24f))
                                    .border(1.dp, tileBorder, RoundedCornerShape(16.dp))
                                    .padding(vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceEvenly
                            ) {
                                val channelLabel = if (BuildConfig.VERSION_NAME.contains("beta", ignoreCase = true)) "Open Beta" else "Stable"
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text(channelLabel, color = fgColor, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                                    Text("Channel", color = mutedColor, fontSize = 11.sp)
                                }
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text("A10–16", color = fgColor, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                                    Text("API 29–36", color = mutedColor, fontSize = 11.sp)
                                }
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text(bugCode.take(9), color = fgColor, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                                    Text("Bug Code", color = mutedColor, fontSize = 11.sp)
                                }
                            }

                            // Visit GitHub + IG Direct Inbox buttons
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .defaultMinSize(minHeight = 44.dp)
                                        .clip(CircleShape)
                                        .background(pillBg)
                                        .border(1.dp, pillBorder, CircleShape)
                                        .clickable {
                                            haptics.click()
                                            controller.openExternalLink("https://github.com/yuan-desu-ultea")
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text("Visit GitHub (@yuan-desu-ultea)", color = fgColor, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = 12.dp))
                                }
                                Box(
                                    modifier = Modifier
                                        .defaultMinSize(minHeight = 44.dp)
                                        .clip(CircleShape)
                                        .background(pillBg)
                                        .border(1.dp, pillBorder, CircleShape)
                                        .clickable {
                                            val dm = controller.diagnosticsManager.buildInstagramDmMessage(
                                                queryType = "General Query",
                                                userText = "",
                                                latestDiag = controller.diagnostics.value.firstOrNull()
                                            )
                                            controller.copyText("IG query & bug code", dm)
                                            haptics.confirm()
                                            if (!controller.openExternalLink("https://ig.me/m/yuanxieng", "com.instagram.android")) {
                                                controller.openExternalLink("https://ig.me/m/yuanxieng")
                                            }
                                        }
                                        .padding(horizontal = 14.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text("IG DM", color = fgColor, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
        }
    }
}

@Composable
fun DeveloperProfileAndDiagScreen(
    ui: NativeUiState,
    settings: YPlaySettings,
    status: NativePlaybackStatus,
    xithru: XiTrueSummary,
    diagnostics: List<DiagnosticEntry>,
    controller: YPlayController
) {
    val p = LocalYPlayPalette.current
    val ctx = LocalContext.current
    val haptics = rememberYHaptics()
    val bugCode = remember { controller.diagnosticsManager.getDeviceBugCode() }
    var testUrl by remember { mutableStateOf("https://www.youtube.com/watch?v=jNQXAC9IVRw") }
    var showEngineTools by remember { mutableStateOf(false) }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // Hidden Hologram Card Trigger Banner — expands into full dark-black 3D Hologram overlay on (i) press
        YMatteCard(
            onClick = {
                haptics.click()
                controller.setShowHoloDevOverlay(true)
            }
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(p.accentSoft)
                        .border(1.dp, p.accent.copy(alpha = 0.55f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    InfoCircleIcon(size = 22.dp, tint = p.accentText, contentDescription = null)
                }
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("Developer & Release Card", color = p.textPrimary, style = MaterialTheme.typography.titleMedium)
                    Text("Tap (i) for 3D Hologram profile, PFP & changelog", color = p.textSecondary, fontSize = 12.sp)
                }
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(p.pill)
                        .border(1.dp, p.border, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    InfoCircleIcon(size = 18.dp, tint = p.textPrimary, contentDescription = "Open Hologram Dev Card")
                }
            }
        }

        // Quick Actions Card with crisp Canvas icons (no duplicate GitHub profile row)
        YMatteCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                YSectionLabel("Developer & Project Hub")
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .clickable {
                            haptics.click()
                            controller.setShowHoloDevOverlay(true)
                        },
                    contentAlignment = Alignment.Center
                ) {
                    InfoCircleIcon(size = 18.dp, tint = p.textMuted, contentDescription = "Info card")
                }
            }

            // Action 1: XiTrue XT Card
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 52.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .clickable {
                        haptics.click()
                        controller.setShowXiTrueCard(true)
                    }
                    .padding(horizontal = 4.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(p.accentSoft)
                        .border(1.dp, p.accent.copy(alpha = 0.35f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    RecapSparkIcon(size = 18.dp, tint = p.accentText)
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text("XiTrue Card (${xithru.rank.displayName})", color = p.textPrimary, style = MaterialTheme.typography.titleMedium)
                    Text("${xithru.formattedTotalTime()} · ${xithru.streakDays}d streak", color = p.textSecondary, fontSize = 12.sp)
                }
                ChevronIcon(tint = p.textMuted)
            }

            YDivider()

            // Action 2: Help & Bug Report
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 52.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .clickable {
                        haptics.click()
                        controller.openSettingsSubPage(SettingsSubPage.DOCS)
                    }
                    .padding(horizontal = 4.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(p.pill)
                        .border(1.dp, p.border, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    HelpShieldIcon(size = 18.dp, tint = p.textPrimary)
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text("Help & Bug Report", color = p.textPrimary, style = MaterialTheme.typography.titleMedium)
                    Text("Search guide & send IG bug code", color = p.textSecondary, fontSize = 12.sp)
                }
                ChevronIcon(tint = p.textMuted)
            }

            YDivider()
            Spacer(Modifier.height(6.dp))

            // Device Bug Code + Copy icon pill
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    BugCodeIcon(size = 17.dp, tint = p.accentText)
                    Text(
                        text = "Bug Code: $bugCode",
                        color = p.accentText,
                        fontSize = 12.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                YSecondaryPill(
                    text = "Copy Code",
                    leadingIcon = { CopyClipIcon(size = 15.dp) },
                    onClick = {
                        haptics.confirm()
                        controller.copyText("Device Bug Code", bugCode)
                    }
                )
            }
        }

        // Collapsible Low-Noise Engine Timings & Extractor Test
        YMatteCard {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 44.dp)
                    .clickable {
                        haptics.click()
                        showEngineTools = !showEngineTools
                    },
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("Engine Diagnostics & Extractor Test", color = p.textPrimary, style = MaterialTheme.typography.titleMedium)
                    Text("${diagnostics.size} captured events · ${status.timings.ttffMs} ms last frame", color = p.textSecondary, fontSize = 12.sp)
                }
                ChevronIcon(down = showEngineTools, tint = p.textMuted)
            }
            AnimatedVisibility(visible = showEngineTools) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 10.dp)) {
                    val t = status.timings
                    Text(
                        text = "Resolve: ${t.resolveMs} ms | Ready: ${t.playerReadyMs} ms | 1stFrame: ${t.ttffMs} ms | Cache: ${t.cacheHit}",
                        color = p.textPrimary,
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Text(
                        text = "Engines: ${ui.resolverHealth?.let { "NewPipe=${it.newpipeReady}, yt-dlp=${it.ytdlpReady} (${it.ytdlpVersion})" } ?: "Checking..."}",
                        color = p.textSecondary,
                        fontSize = 12.sp
                    )
                    YToggleRow(
                        title = "Show timings pill on player HUD",
                        checked = settings.showHudTimings,
                        onCheckedChange = { v -> controller.settingsStore.update { it.copy(showHudTimings = v) } }
                    )
                    OutlinedTextField(
                        value = testUrl,
                        onValueChange = { testUrl = it },
                        singleLine = true,
                        label = { Text("Test Stream URL") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        YAccentButton(
                            text = if (ui.extractorTesting) "Running..." else "Run Test",
                            enabled = !ui.extractorTesting,
                            onClick = { controller.runDeveloperExtractorTest(testUrl) }
                        )
                        YSecondaryPill(
                            text = "Export debug log",
                            onClick = {
                                val f = controller.diagnosticsManager.exportDiagnosticsBundleFile(diagnostics, xithru)
                                val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.fileprovider", f)
                                val send = Intent(Intent.ACTION_SEND).apply {
                                    type = "application/json"
                                    putExtra(Intent.EXTRA_STREAM, uri)
                                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                }
                                runCatching { ctx.startActivity(Intent.createChooser(send, "Share Y Play Diagnostics")) }
                            }
                        )
                        YSecondaryPill(
                            text = "Reset",
                            destructive = true,
                            onClick = {
                                controller.settingsStore.resetAll()
                                controller.showToast("Settings reset to defaults")
                            }
                        )
                    }
                    if (ui.extractorTestOutput.isNotBlank()) {
                        Text(ui.extractorTestOutput, color = p.textSecondary, fontSize = 12.sp)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HelpAndSupportDocsScreen(
    diagnostics: List<DiagnosticEntry>,
    xithru: XiTrueSummary,
    controller: YPlayController
) {
    val p = LocalYPlayPalette.current
    val ctx = LocalContext.current
    val haptics = rememberYHaptics()
    val bugCode = remember { controller.diagnosticsManager.getDeviceBugCode() }

    var searchQuery by remember { mutableStateOf("") }
    var templateType by remember { mutableStateOf("Bug / Not Working") }
    var noteText by remember { mutableStateOf("") }
    var includeLatestDiag by remember { mutableStateOf(true) }

    val matchingDocs = remember(searchQuery) { HelpQueryKnowledgeBase.search(searchQuery) }
    val latestDiag = diagnostics.firstOrNull()

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // 1. Live Search Bar across Docs ("how to use this", "this is not working", etc.)
        YMatteCard(contentPadding = PaddingValues(14.dp)) {
            YSectionLabel("Search Help & Troubleshooting")
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 46.dp)
                    .clip(CircleShape)
                    .background(p.input)
                    .border(1.dp, p.border, CircleShape)
                    .padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(modifier = Modifier.weight(1f)) {
                    if (searchQuery.isEmpty()) {
                        Text(
                            text = "Ask \"how to use\" or \"not working\"...",
                            color = p.textMuted,
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                    BasicTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodyMedium.copy(color = p.textPrimary),
                        cursorBrush = SolidColor(p.accent),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                SearchCloseIcon(
                    isCloseMode = searchQuery.isNotEmpty(),
                    tint = p.textSecondary,
                    onClick = { if (searchQuery.isNotEmpty()) searchQuery = "" }
                )
            }
            Spacer(Modifier.height(8.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("How to use", "Not working", "Buffering", "Gestures", "Subtitles", "MP3 download").forEach { chip ->
                    YSecondaryPill(
                        text = chip,
                        selected = searchQuery.equals(chip, true),
                        onClick = { searchQuery = if (searchQuery.equals(chip, true)) "" else chip }
                    )
                }
            }
        }

        // 2. Auto-Captured Crash & Feature-Failure Vault Banner
        if (latestDiag != null) {
            YMatteCard(contentPadding = PaddingValues(14.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (latestDiag.category == "CRASH") "AUTO-CAPTURED CRASH (${latestDiag.featureArea})"
                        else "RECENT ISSUE (${latestDiag.featureArea})",
                        color = p.destructiveText,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.8.sp
                    )
                    Text(bugCode, color = p.accentText, fontSize = 12.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
                }
                Spacer(Modifier.height(4.dp))
                Text(latestDiag.summary, color = p.textPrimary, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                if (latestDiag.detail.isNotBlank()) {
                    Spacer(Modifier.height(4.dp))
                    Text(latestDiag.detail.take(180), color = p.textSecondary, fontSize = 12.sp, fontFamily = FontFamily.Monospace)
                }
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    YSecondaryPill(
                        text = "Attach to IG Report",
                        selected = true,
                        onClick = {
                            templateType = "Bug / Not Working"
                            includeLatestDiag = true
                            val msg = controller.diagnosticsManager.buildInstagramDmMessage(templateType, noteText, latestDiag)
                            controller.copyText("Bug code $bugCode", msg)
                            haptics.confirm()
                            if (!controller.openExternalLink("https://ig.me/m/yuanxieng", "com.instagram.android")) {
                                controller.openExternalLink("https://ig.me/m/yuanxieng")
                            }
                        }
                    )
                    YSecondaryPill(
                        text = "Clear Log",
                        onClick = {
                            controller.dataRepo.clearDiagnostics()
                            controller.diagnosticsManager.dismissRecoveredCrashBanner()
                            controller.showToast("Diagnostics vault cleared")
                        }
                    )
                }
            }
        }

        // 3. Matching Scannable Guide Cards
        if (matchingDocs.isEmpty()) {
            YMatteCard {
                Text("No guide topic matched \"$searchQuery\".", color = p.textPrimary, style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(4.dp))
                Text("Send your question directly below with your Device Bug Code so we can help or fix it.", color = p.textSecondary, style = MaterialTheme.typography.bodyMedium)
            }
        } else {
            matchingDocs.forEach { doc ->
                YMatteCard {
                    Text(doc.category.uppercase(), color = p.accentText, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.8.sp)
                    Spacer(Modifier.height(4.dp))
                    Text(doc.title, color = p.textPrimary, style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(4.dp))
                    Text(doc.summary, color = p.textSecondary, style = MaterialTheme.typography.bodyMedium)
                    Spacer(Modifier.height(8.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        doc.steps.forEach { step ->
                            Text(step, color = p.textPrimary.copy(alpha = 0.92f), style = MaterialTheme.typography.bodyMedium, lineHeight = 20.sp)
                        }
                    }
                    if (doc.targetSetting != null && doc.targetLabel != null) {
                        Spacer(Modifier.height(10.dp))
                        YSecondaryPill(
                            text = doc.targetLabel,
                            onClick = { controller.openSettingsSubPage(doc.targetSetting) }
                        )
                    }
                }
            }
        }

        // 4. Direct Bug / Query / Feedback Template Center (IG DM + GitHub Issues + Email)
        YMatteCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                YSectionLabel("Send Query or Bug Report")
                Text(
                    text = bugCode,
                    color = p.accentText,
                    fontSize = 12.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.clickable {
                        haptics.confirm()
                        controller.copyText("Bug Code", bugCode)
                    }
                )
            }
            Text(
                text = "Auto-captures your sanitized device specs and persistent Bug Code ($bugCode). Zero private tokens or cookies leave your phone.",
                color = p.textSecondary,
                fontSize = 12.sp
            )
            Spacer(Modifier.height(10.dp))
            YSegmentedPills(
                options = listOf(
                    "Bug / Not Working" to "Not Working",
                    "How to Use" to "How to Use",
                    "Feedback" to "Feedback"
                ),
                selectedKey = templateType,
                onSelect = { templateType = it }
            )
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(
                value = noteText,
                onValueChange = { noteText = it },
                minLines = 3,
                maxLines = 6,
                label = { Text("Describe issue, pasted query, or feedback") },
                modifier = Modifier.fillMaxWidth()
            )
            YToggleRow(
                title = "Include sanitized auto-diagnostics",
                subtitle = latestDiag?.summary ?: "Device info (${controller.diagnosticsManager.sanitizedDeviceSummary().take(36)}...)",
                checked = includeLatestDiag,
                onCheckedChange = { includeLatestDiag = it }
            )
            Spacer(Modifier.height(6.dp))
            val attachedDiag = if (includeLatestDiag) latestDiag else null
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                YAccentButton(
                    text = "Instagram DM (@yuanxieng)",
                    onClick = {
                        val effectiveNote = noteText.ifBlank { searchQuery }
                        val dm = controller.diagnosticsManager.buildInstagramDmMessage(templateType, effectiveNote, attachedDiag)
                        controller.copyText("Query & Bug Code $bugCode", dm)
                        haptics.confirm()
                        controller.showToast("Template + Code $bugCode copied — paste in IG Direct")
                        if (!controller.openExternalLink("https://ig.me/m/yuanxieng", "com.instagram.android")) {
                            controller.openExternalLink("https://ig.me/m/yuanxieng")
                        }
                    }
                )
                YSecondaryPill(
                    text = "GitHub Issue",
                    onClick = {
                        val effectiveNote = noteText.ifBlank { searchQuery }
                        val url = controller.diagnosticsManager.buildGitHubIssueUrl(templateType, effectiveNote, attachedDiag)
                        controller.openExternalLink(url)
                    }
                )
                YSecondaryPill(
                    text = "Email Template",
                    onClick = {
                        val effectiveNote = noteText.ifBlank { searchQuery }
                        val mail = controller.diagnosticsManager.buildMailtoUri(templateType, effectiveNote, attachedDiag)
                        if (!controller.openExternalLink(mail)) {
                            controller.copyText("Email Report", controller.diagnosticsManager.buildInstagramDmMessage(templateType, effectiveNote, attachedDiag))
                        }
                    }
                )
                YSecondaryPill(
                    text = "Export JSON",
                    onClick = {
                        val f = controller.diagnosticsManager.exportDiagnosticsBundleFile(diagnostics, xithru)
                        val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.fileprovider", f)
                        val send = Intent(Intent.ACTION_SEND).apply {
                            type = "application/json"
                            putExtra(Intent.EXTRA_STREAM, uri)
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        }
                        runCatching { ctx.startActivity(Intent.createChooser(send, "Export Diagnostics Bundle")) }
                    }
                )
            }
        }

        // Quick reference for CC vs LRC + Monochrome theme + Data saver
        YMatteCard {
            YSectionLabel("New & Quick Tips")
            Spacer(Modifier.height(6.dp))
            Text(
                text = "• Subtitles (CC) & Lyrics (.lrc) are detected separately for both online YouTube captions (JSON3/SRV3) and offline files.\n• Switching to Audio mode or leaving the app disables video tracks to save mobile data & battery.\n• Try the new Mono B&W theme in Settings → Appearance.\n• Pull down on Library to refresh local videos, or use Select on Stream history to delete multiple entries.",
                color = p.textSecondary,
                fontSize = 12.sp,
                lineHeight = 18.sp
            )
        }

        // Star rating prompt card
        var showRateDialog by remember { mutableStateOf(false) }
        var selectedStars by remember { mutableIntStateOf(5) }
        YMatteCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Enjoying Y Play?",
                        color = p.textPrimary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "Star the repo on GitHub or send private feedback",
                        color = p.textSecondary,
                        fontSize = 12.sp
                    )
                }
                Spacer(Modifier.width(10.dp))
                YAccentButton(text = "Rate ★", onClick = { showRateDialog = true })
            }
        }
        if (showRateDialog) {
            androidx.compose.material3.AlertDialog(
                onDismissRequest = { showRateDialog = false },
                containerColor = p.surfaceSolid,
                title = {
                    Text("Rate Y Play", color = p.textPrimary, fontWeight = FontWeight.Bold)
                },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(
                            text = if (selectedStars >= 4) {
                                "Glad you're loving it! A GitHub Star helps more Android users discover Y Play."
                            } else {
                                "Tell us what felt off so we can fix it fast with your diagnostic code."
                            },
                            color = p.textSecondary,
                            fontSize = 13.sp
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.Center
                        ) {
                            (1..5).forEach { star ->
                                Text(
                                    text = if (star <= selectedStars) "★" else "☆",
                                    color = if (star <= selectedStars) p.accent else p.textMuted,
                                    fontSize = 30.sp,
                                    modifier = Modifier
                                        .clickable {
                                            selectedStars = star
                                            haptics.tick()
                                        }
                                        .padding(horizontal = 6.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }
                },
                confirmButton = {
                    YAccentButton(
                        text = if (selectedStars >= 4) "Star on GitHub" else "Send Feedback",
                        onClick = {
                            showRateDialog = false
                            if (selectedStars >= 4) {
                                controller.openExternalLink("https://github.com/yuan-desu-ultea/Y-Play")
                            } else {
                                val url = controller.diagnosticsManager.buildGitHubIssueUrl(
                                    "Feedback ($selectedStars★)",
                                    noteText.ifBlank { searchQuery },
                                    if (includeLatestDiag) latestDiag else null
                                )
                                controller.openExternalLink(url)
                            }
                        }
                    )
                },
                dismissButton = {
                    YSecondaryPill(text = "Later", onClick = { showRateDialog = false })
                }
            )
        }
    }
}
