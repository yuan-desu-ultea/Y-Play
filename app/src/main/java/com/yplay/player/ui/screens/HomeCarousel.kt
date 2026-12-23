package com.yplay.player.ui.screens

import android.content.Context
import android.view.accessibility.AccessibilityManager
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.PagerSnapDistance
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp as floatLerp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.yplay.player.data.XiTrueEngine
import com.yplay.player.data.XiTrueSummary
import com.yplay.player.data.YPlaySettings
import com.yplay.player.extract.DeviceTierProfile
import com.yplay.player.ui.components.XiTrueAnimatedBadge
import com.yplay.player.ui.components.XiTrueRankThemes
import com.yplay.player.ui.components.XiTrueRankVisualPalette
import com.yplay.player.ui.components.XtWatchHeatmapCanvas
import com.yplay.player.ui.components.YMatteCard
import com.yplay.player.ui.icons.AbLoopIcon
import com.yplay.player.ui.icons.AbLoopPhase
import com.yplay.player.ui.icons.BackArrowIcon
import com.yplay.player.ui.icons.ChevronIcon
import com.yplay.player.ui.icons.EqualizerIcon
import com.yplay.player.ui.icons.LinkStatusIcon
import com.yplay.player.ui.icons.LinkStatusPhase
import com.yplay.player.ui.icons.LocalFreezeGlassBlur
import com.yplay.player.ui.icons.PipIcon
import com.yplay.player.ui.icons.PlayTriangleIcon
import com.yplay.player.ui.icons.YSpring
import com.yplay.player.ui.icons.YSpringFeel
import com.yplay.player.ui.icons.rememberReducedMotion
import com.yplay.player.ui.icons.rememberYHaptics
import com.yplay.player.ui.theme.LocalYPlayPalette
import com.yplay.player.ui.theme.YTokens
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.NumberFormat
import java.util.Locale
import kotlin.math.abs

/**
 * 3-card Home slider (~83% width with next card peek) using GPU-only transforms & springs:
 * - Page 0 (XiTrue wrap): rolling numeric counters, spring source bar fills, 40ms stat stagger
 * - Page 1 (What Y Play does): spring-staggered icons + 0.3x parallax backdrop drift (skipped on low-end)
 * - Page 2 (Profile / XT Card): spring badge pop, 34x7 heatmap ripple from Today (skipped on low-end), single CTA pulse
 * - Shared rank badge continuity across pages (small on Page 0 -> large on Page 2) + rank tint blend
 * - Freezes glass blur while swiping/morphing; pauses auto-advance off-screen/background/TalkBack/reduce-motion
 */
@Composable
fun HomeCarousel(
    summary: XiTrueSummary,
    settings: YPlaySettings,
    deviceVideosCount: Int,
    playlistsCount: Int,
    isAppForeground: Boolean,
    isParentScrolling: Boolean = false,
    heatmapGrid: XiTrueEngine.XtHeatmapGrid = remember { XiTrueEngine.buildHeatmapGrid(emptyList(), weeks = 34) },
    onOpenFullXiTrue: () -> Unit,
    onShareXiTrue: () -> Unit,
    onOpenStream: () -> Unit,
    onOpenProfile: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val density = LocalDensity.current
    val p = LocalYPlayPalette.current
    val haptics = rememberYHaptics()
    val reducedMotion = rememberReducedMotion()
    val isLowEnd = remember(context) { DeviceTierProfile.isLowEndDevice(context) }
    val scope = rememberCoroutineScope()

    val talkBackEnabled = remember(context) {
        val am = context.getSystemService(Context.ACCESSIBILITY_SERVICE) as? AccessibilityManager
        am?.isTouchExplorationEnabled == true
    }

    var isLifecycleStarted by remember {
        mutableStateOf(lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED))
    }
    DisposableEffect(lifecycleOwner) {
        val obs = LifecycleEventObserver { _, ev ->
            when (ev) {
                Lifecycle.Event.ON_START -> isLifecycleStarted = true
                Lifecycle.Event.ON_STOP -> isLifecycleStarted = false
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(obs)
        onDispose { lifecycleOwner.lifecycle.removeObserver(obs) }
    }

    var isVisibleOnScreen by remember { mutableStateOf(true) }
    val pagerState = rememberPagerState(initialPage = 0, pageCount = { 3 })
    val isDragged by pagerState.interactionSource.collectIsDraggedAsState()
    val isPressed by pagerState.interactionSource.collectIsPressedAsState()
    var lastManualTouchElapsed by remember { mutableLongStateOf(0L) }

    LaunchedEffect(isDragged, isPressed) {
        if (isDragged || isPressed) {
            lastManualTouchElapsed = System.currentTimeMillis()
        }
    }

    val allowAutoAdvance = isAppForeground &&
        !isParentScrolling &&
        isLifecycleStarted &&
        isVisibleOnScreen &&
        !talkBackEnabled &&
        !reducedMotion

    val carouselSnapSpec = remember { spring<Float>(dampingRatio = 0.86f, stiffness = 380f) }

    LaunchedEffect(allowAutoAdvance, pagerState.currentPage, isDragged, isPressed) {
        if (!allowAutoAdvance || isDragged || isPressed) return@LaunchedEffect
        val sinceTouch = System.currentTimeMillis() - lastManualTouchElapsed
        val waitMs = if (sinceTouch < 5000L) (5000L - sinceTouch).coerceAtLeast(4500L) else 5000L
        delay(waitMs)
        if (allowAutoAdvance && !pagerState.isScrollInProgress) {
            val next = (pagerState.currentPage + 1) % 3
            pagerState.animateScrollToPage(next, animationSpec = carouselSnapSpec)
        }
    }

    val rankPalette = XiTrueRankThemes.rememberAnimatedPalette(summary.rank, p.isDark)
    val isSwiping = pagerState.isScrollInProgress

    // Update accent only on settled page changes — never recompose all 3 cards per drag pixel
    val settledAccentTarget = if (pagerState.currentPage == 1) p.accent else rankPalette.main
    val animatedCardAccent by animateColorAsState(
        targetValue = settledAccentTarget,
        animationSpec = if (reducedMotion) snap() else tween(220),
        label = "carouselAccentBlend"
    )

    CompositionLocalProvider(LocalFreezeGlassBlur provides isSwiping) {
        Column(
            modifier = modifier
                .fillMaxWidth()
                .onGloballyPositioned { coords ->
                    val b = coords.boundsInWindow()
                    val visible = coords.isAttached && b.height > 10f && b.bottom > 0f
                    if (isVisibleOnScreen != visible) isVisibleOnScreen = visible
                },
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                val canvasWidth = maxWidth
                val cardWidth = canvasWidth * 0.83f
                val cardWidthPx = with(density) { cardWidth.toPx() }
                val endPadding = (canvasWidth - cardWidth - 16.dp).coerceAtLeast(16.dp)
                val flingBehavior = PagerDefaults.flingBehavior(
                    state = pagerState,
                    pagerSnapDistance = PagerSnapDistance.atMost(1),
                    snapPositionalThreshold = 0.26f,
                    snapAnimationSpec = carouselSnapSpec
                )

                HorizontalPager(
                    state = pagerState,
                    contentPadding = PaddingValues(start = 16.dp, end = endPadding),
                    pageSpacing = 12.dp,
                    beyondViewportPageCount = 2,
                    flingBehavior = flingBehavior,
                    modifier = Modifier.fillMaxWidth()
                ) { page ->
                    // Read offset strictly inside graphicsLayer / draw lambdas so dragging does zero recomposition
                    val offsetProvider: () -> Float = {
                        (pagerState.currentPage - page) + pagerState.currentPageOffsetFraction
                    }
                    val pageActive = pagerState.currentPage == page && !pagerState.isScrollInProgress && isAppForeground && isVisibleOnScreen

                    Box(
                        modifier = Modifier
                            .width(cardWidth)
                            .height(216.dp)
                            .graphicsLayer {
                                if (reducedMotion) {
                                    scaleX = 1f
                                    scaleY = 1f
                                    alpha = 1f
                                    translationY = 0f
                                } else {
                                    val dist = abs(offsetProvider()).coerceIn(0f, 1f)
                                    val s = 1f - 0.055f * dist
                                    scaleX = s
                                    scaleY = s
                                    alpha = 1f - 0.24f * dist
                                    translationY = dist * 4.dp.toPx()
                                }
                            }
                    ) {
                        when (page) {
                            0 -> XtTeaserCard(
                                summary = summary,
                                rankPalette = rankPalette,
                                blendedAccent = animatedCardAccent,
                                isActive = pageActive,
                                isCarouselActive = isAppForeground && isVisibleOnScreen,
                                onSeeFullCard = {
                                    haptics.tick()
                                    if (pagerState.currentPage != 0) {
                                        scope.launch { pagerState.animateScrollToPage(0, animationSpec = carouselSnapSpec) }
                                    } else {
                                        onOpenFullXiTrue()
                                    }
                                }
                            )
                            1 -> CapabilitiesCarouselCard(
                                offsetProvider = offsetProvider,
                                cardWidthPx = cardWidthPx,
                                isActive = pageActive,
                                isLowEnd = isLowEnd,
                                onExploreStream = {
                                    haptics.tick()
                                    if (pagerState.currentPage != 1) {
                                        scope.launch { pagerState.animateScrollToPage(1, animationSpec = carouselSnapSpec) }
                                    } else {
                                        onOpenStream()
                                    }
                                }
                            )
                            else -> ProfileCarouselCard(
                                summary = summary,
                                settings = settings,
                                rankPalette = rankPalette,
                                heatmapGrid = heatmapGrid,
                                deviceVideosCount = deviceVideosCount,
                                playlistsCount = playlistsCount,
                                isActive = pageActive,
                                isLowEnd = isLowEnd,
                                onOpenProfile = {
                                    haptics.tick()
                                    onOpenProfile()
                                },
                                onOpenFullXiTrue = {
                                    haptics.tick()
                                    if (pagerState.currentPage != 2) {
                                        scope.launch { pagerState.animateScrollToPage(2, animationSpec = carouselSnapSpec) }
                                    } else {
                                        onOpenFullXiTrue()
                                    }
                                },
                                onCardSurfaceClick = {
                                    if (pagerState.currentPage != 2 || abs(pagerState.currentPageOffsetFraction) > 0.03f) {
                                        scope.launch { pagerState.animateScrollToPage(2, animationSpec = carouselSnapSpec) }
                                    }
                                },
                                onShareXiTrue = {
                                    haptics.tick()
                                    onShareXiTrue()
                                }
                            )
                        }
                    }
                }
            }

            // Compact centered morph indicator dots (+ prev/next controls for accessibility/reduce-motion)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (talkBackEnabled || reducedMotion) {
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(CircleShape)
                            .clickable {
                                scope.launch {
                                    val prev = (pagerState.currentPage + 2) % 3
                                    pagerState.scrollToPage(prev)
                                }
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        BackArrowIcon(size = 14.dp, tint = p.textSecondary, contentDescription = "Previous card")
                    }
                    Spacer(Modifier.width(8.dp))
                }

                XtCarouselDotIndicator(
                    pageCount = 3,
                    pagerState = pagerState,
                    activeColor = rankPalette.main,
                    onDotClick = { idx ->
                        lastManualTouchElapsed = System.currentTimeMillis()
                        scope.launch {
                            if (reducedMotion) pagerState.scrollToPage(idx)
                            else pagerState.animateScrollToPage(idx, animationSpec = YSpring.spec(YSpringFeel.Smooth))
                        }
                    }
                )

                if (talkBackEnabled || reducedMotion) {
                    Spacer(Modifier.width(8.dp))
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(CircleShape)
                            .clickable {
                                scope.launch {
                                    val next = (pagerState.currentPage + 1) % 3
                                    pagerState.scrollToPage(next)
                                }
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        ChevronIcon(size = 14.dp, tint = p.textSecondary, contentDescription = "Next card")
                    }
                }
            }
        }
    }
}

/**
 * Page 0 — XiTrue Wrap Card:
 * - Rolling numeric counters (spring)
 * - Bar fill animation (spring)
 * - Stat pills stagger in 40ms apart
 * - Shared small pre-rendered rank badge that expands on Page 2
 */
@Composable
private fun XtTeaserCard(
    summary: XiTrueSummary,
    rankPalette: XiTrueRankVisualPalette,
    blendedAccent: Color,
    isActive: Boolean,
    isCarouselActive: Boolean,
    onSeeFullCard: () -> Unit
) {
    val p = LocalYPlayPalette.current
    val reducedMotion = rememberReducedMotion()
    val intFmt = remember { NumberFormat.getIntegerInstance(Locale.US) }

    // Play reveal animation once per mount so flicking back to Page 0 stays crisp and instant
    var hasRevealed by remember { mutableStateOf(reducedMotion) }
    LaunchedEffect(isActive, reducedMotion) {
        if (isActive && !hasRevealed) hasRevealed = true
    }

    val rolledHrs by animateFloatAsState(
        targetValue = if (hasRevealed || reducedMotion) (summary.totalWatchSeconds / 3600.0).toFloat() else 0f,
        animationSpec = if (reducedMotion) snap() else spring(dampingRatio = 0.88f, stiffness = 360f),
        label = "xtWrapHrs"
    )
    val rolledPts by animateFloatAsState(
        targetValue = if (hasRevealed || reducedMotion) summary.points.toFloat() else 0f,
        animationSpec = if (reducedMotion) snap() else spring(dampingRatio = 0.88f, stiffness = 360f),
        label = "xtWrapPts"
    )

    val statAnims = remember { Array(3) { Animatable(if (reducedMotion) 1f else 0f) } }
    LaunchedEffect(hasRevealed, reducedMotion) {
        if (reducedMotion) {
            statAnims.forEach { it.snapTo(1f) }
        } else if (hasRevealed) {
            statAnims.forEachIndexed { idx, a ->
                if (a.value < 0.99f) {
                    launch {
                        delay(idx * 35L)
                        a.animateTo(1f, spring(dampingRatio = 0.82f, stiffness = 420f))
                    }
                }
            }
        }
    }

    val barFill = remember { Animatable(if (reducedMotion) 1f else 0f) }
    LaunchedEffect(hasRevealed, reducedMotion) {
        if (reducedMotion) barFill.snapTo(1f)
        else if (hasRevealed && barFill.value < 0.99f) barFill.animateTo(1f, spring(dampingRatio = 0.86f, stiffness = 340f))
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .clip(RoundedCornerShape(YTokens.RadiusOuter))
            .background(Brush.verticalGradient(listOf(rankPalette.cardTop, rankPalette.cardBottom)))
            .border(1.dp, rankPalette.cardBorder, RoundedCornerShape(YTokens.RadiusOuter))
            .clickable(onClick = onSeeFullCard)
            .padding(16.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier.weight(1f),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Small badge anchored at top-left (shared element with large badge on Page 2)
                XiTrueAnimatedBadge(
                    rank = summary.rank,
                    size = 38.dp,
                    isActive = isActive && isCarouselActive,
                    showIdleEffects = true,
                    enableTapReplay = false,
                    allowCrimsonEmbers = false
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "XiTrue Card",
                        color = p.textPrimary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "Tier #${summary.rank.ordinal + 1} · ${summary.rank.displayName} · ${summary.personaTitle}",
                        color = rankPalette.accentText,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Text(
                text = "See full card",
                color = blendedAccent,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1
            )
        }

        // Rolling Hero numbers + 40ms staggered stat badges
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.Bottom
        ) {
            Text(
                text = String.format(Locale.US, "%.1fh", rolledHrs.coerceAtLeast(0f)),
                color = p.textPrimary,
                fontSize = 26.sp,
                fontWeight = FontWeight.Bold,
                style = TextStyle(fontFeatureSettings = "tnum"),
                modifier = Modifier.graphicsLayer {
                    val v = statAnims[0].value
                    alpha = v
                    translationY = (1f - v) * 14f
                }
            )
            Column(
                modifier = Modifier.graphicsLayer {
                    val v = statAnims[1].value
                    alpha = v
                    translationY = (1f - v) * 14f
                }
            ) {
                Text(
                    text = "${summary.streakDays}d streak",
                    color = rankPalette.accentText,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "${intFmt.format(rolledPts.toInt())} pts",
                    color = p.textMuted,
                    fontSize = 11.sp,
                    style = TextStyle(fontFeatureSettings = "tnum"),
                    modifier = Modifier.graphicsLayer {
                        val v = statAnims[2].value
                        alpha = v
                        translationY = (1f - v) * 10f
                    }
                )
            }
        }

        // Spring bar fills for top sources
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            val bars = if (summary.sourceShares.isNotEmpty()) {
                summary.sourceShares.take(3)
            } else {
                listOf(
                    com.yplay.player.data.XiTrueSourceShare("YouTube", 0L, 62),
                    com.yplay.player.data.XiTrueSourceShare("Local Vault", 0L, 38)
                )
            }
            bars.forEach { src ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = src.sourceName,
                        color = p.textSecondary,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.width(86.dp)
                    )
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(6.dp)
                            .clip(CircleShape)
                            .background(rankPalette.progressTrack)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxHeight()
                                .fillMaxWidth((src.percent / 100f).coerceIn(0.03f, 1f))
                                .graphicsLayer {
                                    transformOrigin = TransformOrigin(0f, 0.5f)
                                    scaleX = barFill.value
                                }
                                .clip(CircleShape)
                                .background(rankPalette.progressFill)
                        )
                    }
                    Text(
                        text = "${src.percent}%",
                        color = p.textMuted,
                        fontSize = 11.sp,
                        modifier = Modifier.width(34.dp)
                    )
                }
            }
        }
    }
}

/**
 * Page 1 — What Y Play Does:
 * - Icons spring in sequentially one-by-one (GPU scale + alpha)
 * - Subtle 0.3x parallax backdrop drift synced to pager swipe offset (skipped on low-end / reduce-motion)
 */
@Composable
private fun CapabilitiesCarouselCard(
    offsetProvider: () -> Float,
    cardWidthPx: Float,
    isActive: Boolean,
    isLowEnd: Boolean,
    onExploreStream: () -> Unit
) {
    val p = LocalYPlayPalette.current
    val reducedMotion = rememberReducedMotion()

    var hasRevealed by remember { mutableStateOf(reducedMotion) }
    LaunchedEffect(isActive, reducedMotion) {
        if (isActive && !hasRevealed) hasRevealed = true
    }

    val iconScales = remember { Array(4) { Animatable(if (reducedMotion) 1f else 0.78f) } }
    val iconAlphas = remember { Array(4) { Animatable(if (reducedMotion) 1f else 0.45f) } }
    LaunchedEffect(hasRevealed, reducedMotion) {
        if (reducedMotion) {
            iconScales.forEach { it.snapTo(1f) }
            iconAlphas.forEach { it.snapTo(1f) }
        } else if (hasRevealed) {
            for (i in 0 until 4) {
                if (iconScales[i].value < 0.99f) {
                    launch {
                        delay(i * 40L)
                        iconScales[i].animateTo(1f, spring(dampingRatio = 0.68f, stiffness = 380f))
                    }
                    launch {
                        delay(i * 40L)
                        iconAlphas[i].animateTo(1f, tween(150))
                    }
                }
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .clip(RoundedCornerShape(YTokens.RadiusOuter))
            .background(p.surfaceSolid)
            .border(1.dp, p.border, RoundedCornerShape(YTokens.RadiusOuter))
            .clickable(onClick = onExploreStream)
    ) {
        // 0.3x parallax subtle glow backdrop strictly inside GPU graphicsLayer
        if (!reducedMotion && !isLowEnd) {
            val orbBrush = remember(p.accent) {
                Brush.radialGradient(listOf(p.accent.copy(alpha = 0.16f), Color.Transparent))
            }
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { translationX = offsetProvider() * cardWidthPx * 0.30f }
            ) {
                drawCircle(
                    brush = orbBrush,
                    radius = size.width * 0.55f,
                    center = Offset(size.width * 0.75f, size.height * 0.25f)
                )
            }
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "What Y Play does",
                        color = p.textPrimary,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Built for fast, heat-free playback",
                        color = p.textMuted,
                        fontSize = 12.sp
                    )
                }
                Text(
                    text = "Open Stream ›",
                    color = p.accentText,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }

            val eqBands = remember { listOf(0.45f, 0.72f, 0.58f, 0.88f, 0.65f, 0.78f) }
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                CapabilityLineRow(
                    title = "Instant playback",
                    desc = "Streams launch under 300 ms",
                    scaleProvider = { iconScales[0].value },
                    alphaProvider = { iconAlphas[0].value }
                ) { PlayTriangleIcon(size = 15.dp, tint = p.accentText) }

                CapabilityLineRow(
                    title = "10-band EQ + bass",
                    desc = "Zero-jank audio engine",
                    scaleProvider = { iconScales[1].value },
                    alphaProvider = { iconAlphas[1].value }
                ) {
                    EqualizerIcon(
                        bandLevelsNormalized = eqBands,
                        presetLabel = "EQ",
                        tint = p.accentText,
                        enforceTouchTarget = false,
                        modifier = Modifier.size(18.dp)
                    )
                }

                CapabilityLineRow(
                    title = "PiP + gestures",
                    desc = "Swipe brightness, volume & seek",
                    scaleProvider = { iconScales[2].value },
                    alphaProvider = { iconAlphas[2].value }
                ) {
                    PipIcon(
                        expanded = isActive,
                        tint = p.accentText,
                        modifier = Modifier.size(18.dp)
                    )
                }

                CapabilityLineRow(
                    title = "A-B loop & DoH DNS",
                    desc = "Private sniffing + loop clips",
                    scaleProvider = { iconScales[3].value },
                    alphaProvider = { iconAlphas[3].value }
                ) {
                    AbLoopIcon(
                        phase = if (isActive) AbLoopPhase.LOOP_ACTIVE else AbLoopPhase.A_SET,
                        tint = p.accentText,
                        enforceTouchTarget = false,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun CapabilityLineRow(
    title: String,
    desc: String,
    scaleProvider: () -> Float,
    alphaProvider: () -> Float,
    icon: @Composable () -> Unit
) {
    val p = LocalYPlayPalette.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(28.dp)
                .graphicsLayer {
                    val s = scaleProvider()
                    scaleX = s
                    scaleY = s
                    alpha = alphaProvider()
                }
                .clip(RoundedCornerShape(8.dp))
                .background(p.accentSoft),
            contentAlignment = Alignment.Center
        ) {
            icon()
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = p.textPrimary,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = desc,
                color = p.textMuted,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * Page 2 — Profile / XT Card Teaser:
 * - Large rank badge pops with overshoot spring
 * - 34x7 Watch Activity Heatmap ripples outward radially from Today (skipped on low-end / reduce-motion)
 * - "Share your XiTrue" red CTA button pulses once smoothly when page arrives
 */
@Composable
private fun ProfileCarouselCard(
    summary: XiTrueSummary,
    settings: YPlaySettings,
    rankPalette: XiTrueRankVisualPalette,
    heatmapGrid: XiTrueEngine.XtHeatmapGrid,
    deviceVideosCount: Int,
    playlistsCount: Int,
    isActive: Boolean,
    isLowEnd: Boolean,
    onOpenProfile: () -> Unit,
    onOpenFullXiTrue: () -> Unit,
    onCardSurfaceClick: () -> Unit,
    onShareXiTrue: () -> Unit
) {
    val p = LocalYPlayPalette.current
    val reducedMotion = rememberReducedMotion()
    var visitCount by remember { mutableIntStateOf(0) }
    val ctaPulse = remember { Animatable(1f) }

    LaunchedEffect(isActive, reducedMotion) {
        if (isActive) {
            visitCount++
            if (!reducedMotion) {
                ctaPulse.snapTo(1f)
                ctaPulse.animateTo(1.05f, spring(dampingRatio = 0.55f, stiffness = 360f))
                ctaPulse.animateTo(1f, spring(dampingRatio = 0.72f, stiffness = 260f))
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .clip(RoundedCornerShape(YTokens.RadiusOuter))
            .background(Brush.verticalGradient(listOf(rankPalette.cardTop, rankPalette.cardBottom)))
            .border(1.dp, rankPalette.cardBorder, RoundedCornerShape(YTokens.RadiusOuter))
            .clickable(onClick = onCardSurfaceClick)
            .padding(16.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .clickable(onClick = onOpenProfile)
                    .semantics { contentDescription = "My Profile" },
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = settings.xitrueDisplayName.ifBlank { "Y Play User" },
                    color = p.textPrimary,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "$deviceVideosCount videos · $playlistsCount playlists · ${summary.points} pts",
                    color = rankPalette.accentText,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            // Large rank badge synced cleanly across Page 0 -> Page 2 (tap opens full XT Card)
            XiTrueAnimatedBadge(
                rank = summary.rank,
                size = 54.dp,
                isActive = isActive,
                showIdleEffects = true,
                enableTapReplay = false,
                allowCrimsonEmbers = false,
                onBadgeClick = onOpenFullXiTrue
            )
        }

        // Compact 34x7 Watch Activity Heatmap rippling outward from Today
        XtWatchHeatmapCanvas(
            heatmap = heatmapGrid,
            palette = rankPalette,
            height = 46.dp,
            playRipple = isActive && !isLowEnd,
            rippleKey = visitCount
        )

        // Single-pulse red "Share your XiTrue" CTA
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(44.dp)
                .graphicsLayer {
                    scaleX = ctaPulse.value
                    scaleY = ctaPulse.value
                }
                .clip(RoundedCornerShape(YTokens.RadiusChip))
                .background(Color(0xFFC61826))
                .clickable(onClick = onShareXiTrue),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "Share your XiTrue",
                color = Color.White,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun XtCarouselDotIndicator(
    pageCount: Int,
    pagerState: PagerState,
    activeColor: Color,
    onDotClick: (Int) -> Unit
) {
    val p = LocalYPlayPalette.current
    val inactiveColor = p.textMuted.copy(alpha = 0.30f)
    Box(contentAlignment = Alignment.Center) {
        // Draw-phase-only continuous pill-dot morph (zero layout passes during drag)
        Canvas(modifier = Modifier.width(64.dp).height(16.dp)) {
            val pos = (pagerState.currentPage + pagerState.currentPageOffsetFraction).coerceIn(0f, (pageCount - 1).toFloat())
            val dotH = 5.dp.toPx()
            val minW = 5.dp.toPx()
            val maxW = 20.dp.toPx()
            val gap = 6.dp.toPx()
            val widths = FloatArray(pageCount) { idx ->
                val weight = (1f - abs(pos - idx)).coerceIn(0f, 1f)
                floatLerp(minW, maxW, weight)
            }
            val totalW = widths.sum() + gap * (pageCount - 1)
            var x = (size.width - totalW) * 0.5f
            val y = (size.height - dotH) * 0.5f
            val corner = CornerRadius(dotH * 0.5f, dotH * 0.5f)
            for (idx in 0 until pageCount) {
                val weight = (1f - abs(pos - idx)).coerceIn(0f, 1f)
                drawRoundRect(
                    color = lerp(inactiveColor, activeColor, weight),
                    topLeft = Offset(x, y),
                    size = Size(widths[idx], dotH),
                    cornerRadius = corner
                )
                x += widths[idx] + gap
            }
        }
        // Invisible touch targets for tap-to-jump
        Row {
            repeat(pageCount) { idx ->
                Box(
                    modifier = Modifier
                        .size(width = 22.dp, height = 24.dp)
                        .clickable { onDotClick(idx) }
                        .semantics { contentDescription = "Card ${idx + 1} of $pageCount" }
                )
            }
        }
    }
}
