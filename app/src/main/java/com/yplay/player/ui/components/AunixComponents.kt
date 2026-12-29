package com.yplay.player.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.ui.layout.ContentScale
import com.yplay.player.media.rememberWebpThumbnailState
import com.yplay.player.ui.icons.BackArrowIcon
import com.yplay.player.ui.icons.ChevronIcon
import com.yplay.player.ui.icons.CloseIcon
import com.yplay.player.ui.icons.DownloadBadgeIcon
import com.yplay.player.ui.icons.InfoCircleIcon
import com.yplay.player.ui.icons.MoreVertIcon
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import com.yplay.player.ui.theme.YTokens
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PointMode
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yplay.player.ui.icons.LocalYPlayMotionMode
import com.yplay.player.ui.icons.PlayPauseIcon
import com.yplay.player.ui.icons.SearchCloseIcon
import com.yplay.player.ui.icons.YHaptics
import com.yplay.player.ui.icons.YIconDefaults
import com.yplay.player.ui.icons.YPlayBrandMark
import com.yplay.player.ui.icons.YSpring
import com.yplay.player.ui.icons.YSpringFeel
import com.yplay.player.ui.icons.rememberReducedMotion
import com.yplay.player.ui.icons.rememberYHaptics
import com.yplay.player.ui.theme.LocalYPlayPalette
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Build
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.produceState
import androidx.compose.ui.graphics.asImageBitmap
import com.yplay.player.playback.NativePlaybackSnapshot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.hypot

/** Applies the matte 0.965 press scale spec + optional tactile click with reduced-motion safeguard. */
fun Modifier.yPressScaleClickable(
    enabled: Boolean = true,
    withHaptic: Boolean = true,
    onClick: () -> Unit
): Modifier = composed {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val reduced = rememberReducedMotion()
    val motionMode = LocalYPlayMotionMode.current
    val haptics = rememberYHaptics()
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled && !reduced) 0.965f else 1f,
        animationSpec = YSpring.adaptiveSpec(YSpringFeel.Snappy, motionMode, reduced),
        label = "pressScale"
    )
    this
        .graphicsLayer(scaleX = scale, scaleY = scale)
        .clickable(
            interactionSource = interaction,
            indication = null,
            enabled = enabled
        ) {
            if (withHaptic) haptics.click()
            onClick()
        }
}

@Composable
fun YMatteCard(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 22.dp,
    contentPadding: PaddingValues = PaddingValues(14.dp),
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val p = LocalYPlayPalette.current
    val shape = RoundedCornerShape(cornerRadius)
    val mod = modifier
        .fillMaxWidth()
        .widthIn(max = 520.dp)
        .clip(shape)
        .background(p.surface)
        .border(1.dp, p.border, shape)
        .let { if (onClick != null) it.yPressScaleClickable(onClick = onClick) else it }
        .padding(contentPadding)

    Column(modifier = mod, content = content)
}

/**
 * Simple blurred hero container (zero glossy white rim sheen, zero radial neon aura blob).
 */
@Composable
fun YHeroCard(
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(16.dp),
    content: @Composable ColumnScope.() -> Unit
) {
    val p = LocalYPlayPalette.current
    val shape = RoundedCornerShape(YTokens.RadiusCardLg)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .widthIn(max = 520.dp)
            .clip(shape)
            .background(p.surface)
            .border(1.dp, p.border, shape)
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(contentPadding), content = content)
    }
}

/**
 * Fix 1 compliant transparent header: sits directly on the continuous screen background
 * with no solid bar, no divider, and no download button.
 */
@Composable
fun YScreenHeader(
    title: String,
    onBack: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    trailing: (@Composable RowScope.() -> Unit)? = null
) {
    val p = LocalYPlayPalette.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (onBack != null) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .yPressScaleClickable(onClick = onBack),
                contentAlignment = Alignment.Center
            ) {
                androidx.compose.material3.Icon(
                    painter = androidx.compose.ui.res.painterResource(com.yplay.player.R.drawable.yp_back),
                    contentDescription = "Back",
                    tint = p.textPrimary,
                    modifier = Modifier.size(22.dp)
                )
            }
        }
        Text(
            text = title,
            color = p.textPrimary,
            fontFamily = com.yplay.player.ui.theme.AunixDisplayFont,
            fontSize = if (onBack == null) 28.sp else 17.sp,
            fontWeight = FontWeight.ExtraBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        if (trailing != null) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                content = trailing
            )
        }
    }
}

@Composable
fun YAccentButton(
    text: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    val p = LocalYPlayPalette.current
    val shape = RoundedCornerShape(YTokens.RadiusInner)
    val onAccentColor = if (p.accent == Color.White) Color.Black else Color.White
    Box(
        modifier = modifier
            .defaultMinSize(minHeight = YTokens.TouchTargetMin)
            .clip(shape)
            .background(if (enabled) p.accent else p.accent.copy(alpha = 0.4f))
            .yPressScaleClickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = YTokens.Space16, vertical = YTokens.Space12),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            color = onAccentColor,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1
        )
    }
}

@Composable
fun YGhostChip(
    label: String,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    leadingIcon: (@Composable () -> Unit)? = null,
    onClick: () -> Unit
) {
    val p = LocalYPlayPalette.current
    val shape = RoundedCornerShape(YTokens.RadiusChip)
    val bg by animateColorAsState(
        targetValue = if (selected) p.accentSoft else p.pill.copy(alpha = 0.72f),
        animationSpec = if (rememberReducedMotion()) snap() else YSpring.spec(YSpringFeel.Smooth),
        label = "ghostChipBg"
    )
    val fg = if (selected) p.accentText else p.textPrimary
    Box(
        modifier = modifier
            .defaultMinSize(minHeight = YTokens.TouchTargetMin)
            .yPressScaleClickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Row(
            modifier = Modifier
                .clip(shape)
                .background(bg)
                .then(
                    if (selected) Modifier.border(1.dp, p.accent.copy(alpha = 0.35f), shape) else Modifier
                )
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (leadingIcon != null) {
                CompositionLocalProvider(LocalContentColor provides fg) {
                    leadingIcon()
                }
            }
            Text(
                text = label,
                color = fg,
                fontSize = 13.sp,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun YFlatListRow(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    leading: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
    showDivider: Boolean = true,
    onClick: (() -> Unit)? = null
) {
    val p = LocalYPlayPalette.current
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = 52.dp)
                .let { if (onClick != null) it.yPressScaleClickable(onClick = onClick) else it }
                .padding(horizontal = YTokens.Space4, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(YTokens.Space12)
        ) {
            if (leading != null) {
                leading()
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    color = p.textPrimary,
                    fontSize = YTokens.TextBody,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                if (!subtitle.isNullOrBlank()) {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = subtitle,
                        color = p.textSecondary,
                        fontSize = YTokens.TextCaption,
                        fontWeight = FontWeight.Normal,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            if (trailing != null) {
                trailing()
            }
        }
        if (showDivider) {
            YDivider()
        }
    }
}

@Composable
fun YProgressThumbnail(
    modifier: Modifier = Modifier,
    sourceUrl: String = "",
    thumbUrl: String = "",
    isLocal: Boolean = false,
    progress: Float = 0f,
    isLive: Boolean = false,
    aspectRatio: Float = 16f / 9f,
    cornerRadius: Dp = YTokens.RadiusInner
) {
    val p = LocalYPlayPalette.current
    val shape = RoundedCornerShape(cornerRadius)
    val thumbBitmap by rememberWebpThumbnailState(
        sourceUrl = sourceUrl,
        thumbUrl = thumbUrl,
        isLocal = isLocal
    )
    Box(
        modifier = modifier
            .aspectRatio(aspectRatio)
            .clip(shape)
            .background(Brush.linearGradient(listOf(p.heroStart.copy(alpha = 0.72f), p.surfaceSolid)))
    ) {
        val bmp = thumbBitmap
        if (bmp != null) {
            Image(
                bitmap = bmp,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                YPlayBrandMark(modifier = Modifier.size(YTokens.IconMd), accent = p.accent)
            }
        }
        if (isLive || progress > 0.01f) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .height(3.dp)
                    .background(Color.White.copy(alpha = 0.22f))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(if (isLive) 1f else progress.coerceIn(0f, 1f))
                        .height(3.dp)
                        .background(p.accent)
                )
            }
        }
    }
}

@Composable
fun YPillDotIndicator(
    pageCount: Int,
    currentPage: Int,
    onSelectPage: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val p = LocalYPlayPalette.current
    val reduced = rememberReducedMotion()
    Row(
        modifier = modifier
            .defaultMinSize(minHeight = 36.dp)
            .clip(CircleShape)
            .background(p.pill.copy(alpha = 0.72f))
            .border(0.5.dp, p.border.copy(alpha = 0.75f), CircleShape)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        for (i in 0 until pageCount) {
            val active = i == currentPage
            val width by androidx.compose.animation.core.animateDpAsState(
                targetValue = if (active) 20.dp else 6.dp,
                animationSpec = if (reduced) snap() else YSpring.spec(YSpringFeel.Snappy),
                label = "pillDotW"
            )
            val dotColor by androidx.compose.animation.animateColorAsState(
                targetValue = if (active) p.accent else p.textMuted.copy(alpha = 0.55f),
                animationSpec = if (reduced) snap() else YSpring.spec(YSpringFeel.Smooth),
                label = "pillDotColor"
            )
            Box(
                modifier = Modifier
                    .defaultMinSize(minHeight = 20.dp)
                    .clip(CircleShape)
                    .clickable { onSelectPage(i) }
                    .semantics { contentDescription = "Card ${i + 1} of $pageCount" }
                    .padding(horizontal = 2.dp),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(width = width, height = 6.dp)
                        .clip(CircleShape)
                        .background(dotColor)
                )
            }
        }
    }
}

@Composable
fun YPlayWordmarkText(
    modifier: Modifier = Modifier,
    fontSize: androidx.compose.ui.unit.TextUnit = 19.sp
) {
    val p = LocalYPlayPalette.current
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        YPlayBrandMark(modifier = Modifier.size(26.dp), accent = p.accent)
        Text(
            text = "AUNIX",
            color = p.textPrimary,
            fontFamily = com.yplay.player.ui.theme.AunixDisplayFont,
            fontWeight = FontWeight.ExtraBold,
            fontSize = fontSize,
            letterSpacing = 1.1.sp,
            maxLines = 1
        )
    }
}

@Composable
fun YSecondaryPill(
    text: String,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    destructive: Boolean = false,
    enabled: Boolean = true,
    leadingIcon: (@Composable () -> Unit)? = null,
    onClick: () -> Unit
) {
    val p = LocalYPlayPalette.current
    val shape = CircleShape
    val bg by animateColorAsState(
        targetValue = when {
            destructive -> p.accentSoft
            selected -> p.accentSoft
            else -> p.pill
        },
        animationSpec = if (rememberReducedMotion()) snap() else YSpring.spec(YSpringFeel.Smooth),
        label = "pillBg"
    )
    val fg = when {
        destructive -> p.destructiveText
        selected -> p.accentText
        else -> p.textPrimary
    }.let { if (enabled) it else it.copy(alpha = 0.45f) }
    Box(
        modifier = modifier
            .defaultMinSize(minHeight = 44.dp)
            .clip(shape)
            .background(if (enabled) bg else bg.copy(alpha = 0.55f))
            .border(1.dp, if (selected) p.accent.copy(alpha = if (enabled) 0.42f else 0.2f) else p.border, shape)
            .yPressScaleClickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 9.dp),
        contentAlignment = Alignment.Center
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            if (leadingIcon != null) {
                CompositionLocalProvider(LocalContentColor provides fg) {
                    leadingIcon()
                }
            }
            Text(
                text = text,
                color = fg,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun YSegmentedPills(
    options: List<Pair<String, String>>,
    selectedKey: String,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    if (options.isEmpty()) return
    val p = LocalYPlayPalette.current
    val isMono = p.accent == Color.White
    val fontScale = androidx.compose.ui.platform.LocalDensity.current.fontScale
    val useTwoRows = options.size > 4 || (options.size >= 4 && fontScale >= 1.2f)
    val rows = remember(options, useTwoRows) {
        if (!useTwoRows) listOf(options)
        else {
            val mid = (options.size + 1) / 2
            listOf(options.take(mid), options.drop(mid))
        }
    }
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        rows.forEach { rowOpts ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(22.dp))
                    .background(p.input)
                    .border(1.dp, p.border, RoundedCornerShape(22.dp))
                    .padding(3.dp),
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                rowOpts.forEach { (key, label) ->
                    val active = key == selectedKey
                    val activeBg = if (isMono) Color.White else p.accent
                    val activeFg = if (isMono) Color.Black else Color.White
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 36.dp)
                            .clip(RoundedCornerShape(19.dp))
                            .background(if (active) activeBg else Color.Transparent)
                            .yPressScaleClickable { onSelect(key) }
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = label,
                            color = if (active) activeFg else p.textPrimary,
                            fontSize = 12.5.sp,
                            fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun YSectionLabel(text: String, modifier: Modifier = Modifier) {
    val p = LocalYPlayPalette.current
    Text(
        text = text,
        color = p.textSecondary,
        fontSize = YTokens.TextCaption,
        fontWeight = FontWeight.Medium,
        letterSpacing = 0.sp,
        modifier = modifier.padding(horizontal = YTokens.Space4, vertical = YTokens.Space4)
    )
}

@Composable
fun YSettingsNavRow(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    valueBadge: String? = null,
    statusDotColor: Color? = null,
    leadingDotColor: Color? = null,
    destructive: Boolean = false,
    onClick: () -> Unit
) {
    val p = LocalYPlayPalette.current
    val haptics = rememberYHaptics()
    Row(
        modifier = modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 48.dp)
            .yPressScaleClickable {
                haptics.click()
                onClick()
            }
            .padding(horizontal = 4.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (leadingDotColor != null) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(leadingDotColor)
            )
            Spacer(Modifier.width(10.dp))
        }
        Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
            Text(
                text = title,
                color = if (destructive) p.destructiveText else p.textPrimary,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    color = p.textSecondary,
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        if (!valueBadge.isNullOrBlank() || statusDotColor != null) {
            Row(
                modifier = Modifier
                    .padding(end = 6.dp)
                    .clip(CircleShape)
                    .background(p.input)
                    .border(1.dp, p.divider, CircleShape)
                    .padding(horizontal = 8.dp, vertical = 3.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                if (statusDotColor != null) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(statusDotColor)
                    )
                }
                if (!valueBadge.isNullOrBlank()) {
                    Text(
                        text = valueBadge,
                        color = p.textSecondary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }
        ChevronIcon(tint = p.textMuted)
    }
}

@Composable
fun YToggleRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null
) {
    val p = LocalYPlayPalette.current
    val haptics = rememberYHaptics()
    Row(
        modifier = modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 52.dp)
            .clickable {
                haptics.tick()
                onCheckedChange(!checked)
            }
            .padding(horizontal = 4.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(
                text = title,
                color = p.textPrimary,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    color = p.textSecondary,
                    style = MaterialTheme.typography.bodyMedium
                )
            }
        }
        YBouncySwitch(
            checked = checked,
            onCheckedChange = { next ->
                haptics.tick()
                onCheckedChange(next)
            }
        )
    }
}

/**
 * High-contrast `40×24dp` playful toggle switch with solid crimson/emerald ON track,
 * crisp white thumb, and elastic travel feel (`YSpringFeel.Elastic`).
 */
@Composable
fun YBouncySwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    useLiveEmerald: Boolean = false
) {
    val p = LocalYPlayPalette.current
    val reduced = rememberReducedMotion()
    val progressState = animateFloatAsState(
        targetValue = if (checked) 1f else 0f,
        animationSpec = if (reduced) snap() else YSpring.spec(YSpringFeel.Elastic),
        label = "switchProgress"
    )
    val onTrackColor = if (useLiveEmerald) p.success else p.accent
    val offTrackColor = if (p.isDark) Color.White.copy(alpha = 0.14f) else Color(0xFF121014).copy(alpha = 0.14f)
    val trackColor by animateColorAsState(
        targetValue = if (checked) onTrackColor else offTrackColor,
        animationSpec = if (reduced) snap() else tween(180),
        label = "switchTrack"
    )
    val thumbColor = if (checked && p.accent == Color.White && !useLiveEmerald) Color.Black else Color.White

    Box(
        modifier = modifier
            .size(width = 42.dp, height = 25.dp)
            .clip(CircleShape)
            .background(trackColor)
            .border(
                width = 1.dp,
                color = if (checked) Color.Transparent else p.border,
                shape = CircleShape
            )
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) { onCheckedChange(!checked) }
            .padding(2.5.dp),
        contentAlignment = Alignment.CenterStart
    ) {
        Box(
            modifier = Modifier
                .size(20.dp)
                .graphicsLayer {
                    val progress = progressState.value
                    val squashFactor = (1f - kotlin.math.abs(progress.coerceIn(0f, 1f) - 0.5f) * 2f).coerceIn(0f, 1f)
                    translationX = progress * 17.dp.toPx()
                    scaleX = 1f + squashFactor * 0.18f
                    scaleY = 1f - squashFactor * 0.08f
                }
                .let {
                    if (Build.VERSION.SDK_INT <= Build.VERSION_CODES.R) it
                    else it.shadow(elevation = 2.dp, shape = CircleShape)
                }
                .clip(CircleShape)
                .background(thumbColor)
                .border(0.5.dp, if (!checked && !p.isDark) Color(0xFF121014).copy(alpha = 0.14f) else Color.Transparent, CircleShape)
        )
    }
}

@Composable
fun YDivider() {
    HorizontalDivider(color = LocalYPlayPalette.current.divider, thickness = 1.dp)
}

@Composable
fun YTopChromeBar(
    title: String,
    isDarkTheme: Boolean,
    onToggleTheme: () -> Unit,
    onOpenSearch: () -> Unit,
    modifier: Modifier = Modifier,
    onOpenDownloads: () -> Unit = {},
    onOpenDocs: () -> Unit = {},
    onOpenSettingsDeveloper: () -> Unit = {},
    onOpenInfo: () -> Unit = {},
    onCheckUpdates: () -> Unit = {},
    onOpenProfile: () -> Unit = {},
    onOpenTwins: () -> Unit = {},
    twinsActiveCount: Int = 0,
    showTwinsButton: Boolean = false,
    profileDisplayName: String = "AUNIX User",
    profileAvatarPath: String = "",
    showProfileButton: Boolean = true,
    showInfoButton: Boolean = false,
    showDownloadsButton: Boolean = true,
    downloadProgressFraction: Float = 0f,
    hasActiveDownloads: Boolean = false,
    showSearch: Boolean = true,
    showSearchOnSub: Boolean = false,
    showMoreButton: Boolean = false,
    showLogoWhenRoot: Boolean = true,
    onBack: (() -> Unit)? = null
) {
    val p = LocalYPlayPalette.current
    var menuOpen by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(p.navOuter)
    ) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(54.dp)
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (onBack != null) {
            Box(
                modifier = Modifier
                    .defaultMinSize(minWidth = YIconDefaults.TouchTarget, minHeight = YIconDefaults.TouchTarget)
                    .yPressScaleClickable(onClick = onBack)
                    .semantics { contentDescription = "Back" },
                contentAlignment = Alignment.CenterStart
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(p.pill)
                        .border(1.dp, p.border, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    BackArrowIcon(size = 16.dp, tint = p.textPrimary, contentDescription = null)
                }
            }
            Spacer(Modifier.width(4.dp))
            Text(
                text = title,
                color = p.textPrimary,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
        } else {
            if (showLogoWhenRoot) {
                YPlayWordmarkText(modifier = Modifier.weight(1f))
            } else {
                Text(
                    text = title,
                    color = p.textPrimary,
                    style = MaterialTheme.typography.headlineSmall,
                    maxLines = 1,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        if (showTwinsButton && onBack == null) {
            Row(
                modifier = Modifier
                    .padding(end = 4.dp)
                    .height(34.dp)
                    .clip(CircleShape)
                    .background(if (twinsActiveCount > 0) p.accent else p.accentSoft)
                    .border(1.dp, p.accent.copy(alpha = 0.34f), CircleShape)
                    .yPressScaleClickable(onClick = onOpenTwins)
                    .padding(horizontal = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                val tint = if (twinsActiveCount > 0 && p.accent == Color.White) Color.Black else if (twinsActiveCount > 0) Color.White else p.accentText
                com.yplay.player.twins.TwinsHeartsIcon(tint = tint, size = 16.dp)
                Text(
                    text = if (twinsActiveCount > 0) "$twinsActiveCount live" else "TWINS",
                    color = tint,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1
                )
            }
        }

        if (showInfoButton) {
            Box(
                modifier = Modifier
                    .defaultMinSize(minWidth = YIconDefaults.TouchTarget, minHeight = YIconDefaults.TouchTarget)
                    .clip(CircleShape)
                    .yPressScaleClickable(onClick = onOpenInfo)
                    .semantics { contentDescription = "Developer info" },
                contentAlignment = Alignment.Center
            ) {
                InfoCircleIcon(tint = p.textPrimary, contentDescription = null)
            }
        }

        if ((showSearch && onBack == null) || (showSearchOnSub && onBack != null)) {
            SearchCloseIcon(
                isCloseMode = false,
                tint = p.textPrimary,
                onClick = onOpenSearch
            )
        }

        if (showDownloadsButton) {
            YDownloadRingButton(
                progressFraction = downloadProgressFraction,
                hasActive = hasActiveDownloads,
                onClick = onOpenDownloads,
                modifier = if (showMoreButton || showProfileButton) Modifier.padding(end = 6.dp) else Modifier
            )
        }
        if (onBack == null && showProfileButton) {
            Box(
                modifier = Modifier
                    .defaultMinSize(minWidth = 40.dp, minHeight = 40.dp)
                    .clip(CircleShape)
                    .yPressScaleClickable(onClick = onOpenProfile)
                    .semantics { contentDescription = "My Profile" },
                contentAlignment = Alignment.Center
            ) {
                YProfileAvatarBadge(
                    displayName = profileDisplayName,
                    avatarPath = profileAvatarPath,
                    size = 28.dp
                )
            }
        }

        if (showMoreButton) {
        Box {
            Box(
                modifier = Modifier
                    .defaultMinSize(minWidth = YIconDefaults.TouchTarget, minHeight = YIconDefaults.TouchTarget)
                    .clip(CircleShape)
                    .yPressScaleClickable { menuOpen = true }
                    .semantics { contentDescription = "More options" },
                contentAlignment = Alignment.Center
            ) {
                MoreVertIcon(tint = p.textPrimary, contentDescription = null)
            }
            DropdownMenu(
                expanded = menuOpen,
                onDismissRequest = { menuOpen = false }
            ) {
                if (showProfileButton) {
                    DropdownMenuItem(
                        text = { Text("My Profile & Manager") },
                        onClick = {
                            menuOpen = false
                            onOpenProfile()
                        }
                    )
                }
                DropdownMenuItem(
                    text = { Text(if (isDarkTheme) "Switch to Light theme" else "Switch to Dark theme") },
                    onClick = {
                        menuOpen = false
                        onToggleTheme()
                    }
                )
                DropdownMenuItem(
                    text = { Text("Downloads manager") },
                    onClick = {
                        menuOpen = false
                        onOpenDownloads()
                    }
                )
                DropdownMenuItem(
                    text = { Text("How to use AUNIX (Docs)") },
                    onClick = {
                        menuOpen = false
                        onOpenDocs()
                    }
                )
                DropdownMenuItem(
                    text = { Text("Check for updates") },
                    onClick = {
                        menuOpen = false
                        onCheckUpdates()
                    }
                )
                DropdownMenuItem(
                    text = { Text("Developer timings & debug") },
                    onClick = {
                        menuOpen = false
                        onOpenSettingsDeveloper()
                    }
                )
            }
        }
        }
    }
    YDivider()
    }
}

/** Thin 2dp precision hairline slider shared across EQ bands, bass boost, and settings. */
@Composable
fun YHairlineSlider(
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    accentColor: Color,
    modifier: Modifier = Modifier,
    onValueChange: (Float) -> Unit,
    onValueChangeFinished: () -> Unit = {}
) {
    val span = (valueRange.endInclusive - valueRange.start).coerceAtLeast(0.001f)
    val fraction = ((value - valueRange.start) / span).coerceIn(0f, 1f)
    val latestOnChange by rememberUpdatedState(onValueChange)
    val latestOnFinish by rememberUpdatedState(onValueChangeFinished)
    val p = LocalYPlayPalette.current

    BoxWithConstraints(
        modifier = modifier
            .height(YTokens.TouchTargetMin)
            .pointerInput(valueRange) {
                detectTapGestures { off ->
                    val f = (off.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                    latestOnChange(valueRange.start + f * span)
                    latestOnFinish()
                }
            }
            .pointerInput(valueRange) {
                detectDragGestures(
                    onDrag = { ch, _ ->
                        ch.consume()
                        val f = (ch.position.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                        latestOnChange(valueRange.start + f * span)
                    },
                    onDragEnd = { latestOnFinish() },
                    onDragCancel = { latestOnFinish() }
                )
            },
        contentAlignment = Alignment.CenterStart
    ) {
        val trackW = maxWidth
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(2.dp)
                .clip(CircleShape)
                .background(p.border.copy(alpha = 0.65f))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(fraction)
                    .height(2.dp)
                    .clip(CircleShape)
                    .background(accentColor)
            )
        }
        Box(
            modifier = Modifier
                .padding(start = ((trackW - 12.dp) * fraction).coerceAtLeast(0.dp))
                .size(12.dp)
                .clip(CircleShape)
                .background(Color.White)
                .border(1.5.dp, accentColor, CircleShape)
        )
    }
}

@Composable
fun YMiniPlayerBar(
    title: String,
    subtitle: String,
    isPlaying: Boolean,
    isLive: Boolean,
    onOpenPlayer: () -> Unit,
    onTogglePlay: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    sourceUrl: String = "",
    thumbUrl: String = "",
    isLocal: Boolean = false,
    positionMs: Long = 0L,
    durationMs: Long = 0L,
    snapshotFlow: StateFlow<NativePlaybackSnapshot>? = null
) {
    val p = LocalYPlayPalette.current
    val shape = RoundedCornerShape(20.dp)
    val thumbBitmap by rememberWebpThumbnailState(
        sourceUrl = sourceUrl,
        thumbUrl = thumbUrl,
        isLocal = isLocal
    )

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .widthIn(max = 520.dp)
            .padding(horizontal = 16.dp)
            .clip(shape)
            .clickable(onClick = onOpenPlayer),
        color = p.navOuter,
        shape = shape,
        border = BorderStroke(1.dp, p.navBorder),
        shadowElevation = if (Build.VERSION.SDK_INT <= Build.VERSION_CODES.TIRAMISU) 0.dp else if (p.isDark) 4.dp else 8.dp
    ) {
        androidx.compose.foundation.layout.Column {
            Row(
                modifier = Modifier.padding(start = 10.dp, end = 6.dp, top = 8.dp, bottom = 7.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(width = 48.dp, height = 36.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(Brush.linearGradient(listOf(p.heroStart, p.surfaceSolid)))
                        .border(1.dp, p.border, RoundedCornerShape(10.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    val bmp = thumbBitmap
                    if (bmp != null) {
                        Image(
                            bitmap = bmp,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        YPlayBrandMark(modifier = Modifier.size(18.dp), accent = p.accent)
                    }
                }
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f).padding(end = 6.dp)) {
                    Text(
                        text = title,
                        color = p.textPrimary,
                        style = MaterialTheme.typography.titleSmall,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(1.dp))
                    YMiniPlayerSubtitleLeaf(
                        subtitle = subtitle,
                        isLive = isLive,
                        fallbackPositionMs = positionMs,
                        fallbackDurationMs = durationMs,
                        snapshotFlow = snapshotFlow
                    )
                }
                PlayPauseIcon(
                    isPlaying = isPlaying,
                    tint = p.textPrimary,
                    onClick = onTogglePlay
                )
                Box(
                    modifier = Modifier
                        .defaultMinSize(minWidth = 44.dp, minHeight = 44.dp)
                        .clip(CircleShape)
                        .yPressScaleClickable(onClick = onClose)
                        .semantics { contentDescription = "Close mini player" },
                    contentAlignment = Alignment.Center
                ) {
                    CloseIcon(size = 16.dp, tint = p.textSecondary, contentDescription = null)
                }
            }
            YMiniPlayerProgressStripLeaf(
                isLive = isLive,
                fallbackPositionMs = positionMs,
                fallbackDurationMs = durationMs,
                snapshotFlow = snapshotFlow
            )
        }
    }
}

@Composable
private fun YMiniPlayerSubtitleLeaf(
    subtitle: String,
    isLive: Boolean,
    fallbackPositionMs: Long,
    fallbackDurationMs: Long,
    snapshotFlow: StateFlow<NativePlaybackSnapshot>?
) {
    val p = LocalYPlayPalette.current
    val snap = snapshotFlow?.collectAsState()?.value
    val live = isLive || (snap?.isLive == true)
    val posMs = snap?.positionMs ?: fallbackPositionMs
    val durMs = snap?.durationMs?.takeIf { it > 0L } ?: fallbackDurationMs
    val subLabel = when {
        live -> "LIVE • $subtitle"
        durMs > 0L -> "${formatDurationMs(posMs)} / ${formatDurationMs(durMs)} • $subtitle"
        else -> subtitle
    }
    Text(
        text = subLabel,
        color = if (live) p.accentText else p.textSecondary,
        style = MaterialTheme.typography.bodySmall,
        fontSize = 11.5.sp,
        fontWeight = if (live) FontWeight.Bold else FontWeight.Medium,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis
    )
}

@Composable
private fun YMiniPlayerProgressStripLeaf(
    isLive: Boolean,
    fallbackPositionMs: Long,
    fallbackDurationMs: Long,
    snapshotFlow: StateFlow<NativePlaybackSnapshot>?
) {
    val p = LocalYPlayPalette.current
    val snap = snapshotFlow?.collectAsState()?.value
    val live = isLive || (snap?.isLive == true)
    val posMs = snap?.positionMs ?: fallbackPositionMs
    val durMs = snap?.durationMs?.takeIf { it > 0L } ?: fallbackDurationMs
    val fraction = if (!live && durMs > 0L) (posMs.toFloat() / durMs.toFloat()).coerceIn(0f, 1f) else 0f
    if (live || fraction > 0.005f) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(2.5.dp)
                .background(p.border.copy(alpha = 0.35f))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(if (isLive) 1f else fraction)
                    .height(2.5.dp)
                    .background(p.accent)
            )
        }
    }
}

/**
 * Top-right corner radial-gradient dot-matrix lattice: dense & higher luminosity in the
 * upper-right corner, fading lighter inward and vanishing outside the corner wedge.
 */
fun Modifier.yDotMatrixTexture(
    dotColor: Color,
    alpha: Float = 0.085f,
    stepDp: Dp = 13.dp,
    dotSizeDp: Dp = 1.7.dp,
    animated: Boolean = false,
    accentColor: Color = dotColor
): Modifier = composed {
    val ambientActive = com.yplay.player.ui.icons.rememberAmbientMotionActive()
    val usePulse = animated && ambientActive
    val pulseState = if (usePulse) {
        val transition = rememberInfiniteTransition(label = "cornerDotPulse")
        transition.animateFloat(
            initialValue = 0.78f,
            targetValue = 1.15f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 2400, easing = LinearEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "cornerPulseFrac"
        )
    } else {
        remember { mutableStateOf(1f) }
    }

    this.drawWithCache {
        val step = stepDp.toPx().coerceAtLeast(9f)
        val diameter = dotSizeDp.toPx().coerceAtLeast(1.4f)
        val cx = size.width * 0.96f
        val cy = size.height * 0.05f
        val cornerRad = maxOf(size.width, size.height) * 0.48f

        val cap = 360
        val highPts = ArrayList<Offset>(cap / 3)
        val midPts = ArrayList<Offset>(cap / 3)
        val fadePts = ArrayList<Offset>(cap / 3)

        var y = step * 0.65f
        while (y < size.height - step * 0.4f) {
            var x = step * 0.65f
            while (x < size.width - step * 0.4f) {
                val t = (hypot(x - cx, y - cy) / cornerRad).coerceAtLeast(0f)
                if (t < 1f) {
                    val pt = Offset(x, y)
                    when {
                        t < 0.34f -> highPts += pt
                        t < 0.68f -> midPts += pt
                        else -> fadePts += pt
                    }
                }
                x += step
            }
            y += step
        }

        val highBaseAlpha = (alpha * 3.4f).coerceIn(0.14f, 0.36f)
        val midBaseAlpha = (alpha * 1.7f).coerceIn(0.06f, 0.18f)
        val fadeColor = dotColor.copy(alpha = (alpha * 0.60f).coerceIn(0.025f, 0.08f))

        onDrawBehind {
            val k = if (usePulse) pulseState.value else 1f
            if (fadePts.isNotEmpty()) {
                drawPoints(
                    points = fadePts,
                    pointMode = PointMode.Points,
                    color = fadeColor,
                    strokeWidth = diameter * 0.8f,
                    cap = StrokeCap.Round
                )
            }
            if (midPts.isNotEmpty()) {
                drawPoints(
                    points = midPts,
                    pointMode = PointMode.Points,
                    color = accentColor.copy(alpha = (midBaseAlpha * k).coerceAtMost(0.22f)),
                    strokeWidth = diameter * 1.05f,
                    cap = StrokeCap.Round
                )
            }
            if (highPts.isNotEmpty()) {
                drawPoints(
                    points = highPts,
                    pointMode = PointMode.Points,
                    color = accentColor.copy(alpha = (highBaseAlpha * k).coerceAtMost(0.40f)),
                    strokeWidth = diameter * 1.25f,
                    cap = StrokeCap.Round
                )
            }
        }
    }
}

/**
 * Clean diagonal specular shine smear across XT cards (clipped inside card bounds, zero glow).
 */
fun Modifier.yCardShineSmear(
    enabled: Boolean = true,
    isDark: Boolean = true,
    bandAlpha: Float = if (isDark) 0.08f else 0.24f
): Modifier = composed {
    val ambientActive = com.yplay.player.ui.icons.rememberAmbientMotionActive()
    if (!enabled || !ambientActive) return@composed this

    val transition = rememberInfiniteTransition(label = "cardShineSmear")
    val sweepState = transition.animateFloat(
        initialValue = -0.55f,
        targetValue = 2.35f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 3600, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "cardSweepPos"
    )

    this.drawWithCache {
        val peak = Color.White.copy(alpha = bandAlpha.coerceIn(0.03f, 0.30f))
        val edge = Color.White.copy(alpha = (bandAlpha * 0.30f).coerceIn(0.01f, 0.10f))
        onDrawWithContent {
            drawContent()
            val pos = sweepState.value
            if (pos in -0.5f..1.65f) {
                val span = size.width * 1.35f
                val cx = pos * span
                drawRect(
                    brush = Brush.linearGradient(
                        colors = listOf(Color.Transparent, edge, peak, edge, Color.Transparent),
                        start = Offset(cx - size.width * 0.38f, 0f),
                        end = Offset(cx + size.width * 0.12f, size.height)
                    )
                )
            }
        }
    }
}

@Composable
fun YProfileAvatarBadge(
    displayName: String,
    avatarPath: String,
    size: Dp,
    modifier: Modifier = Modifier,
    shape: androidx.compose.ui.graphics.Shape = CircleShape,
    showBorder: Boolean = true,
    bgColor: Color? = null
) {
    val p = LocalYPlayPalette.current
    val avatarBmp by produceState<Bitmap?>(initialValue = null, key1 = avatarPath) {
        value = if (avatarPath.isBlank()) {
            null
        } else {
            withContext(Dispatchers.IO) {
                runCatching {
                    val file = File(avatarPath)
                    if (!file.exists()) null else BitmapFactory.decodeFile(file.absolutePath)
                }.getOrNull()
            }
        }
    }
    val initials = remember(displayName) {
        displayName.trim().split(' ').filter { it.isNotBlank() }.take(2)
            .joinToString("") { it.first().uppercaseChar().toString() }
            .ifBlank { "YP" }
    }
    Box(
        modifier = modifier
            .size(size)
            .clip(shape)
            .background(bgColor ?: p.accentSoft)
            .then(if (showBorder) Modifier.border(1.dp, p.border, shape) else Modifier),
        contentAlignment = Alignment.Center
    ) {
        val avBmp = avatarBmp
        if (avBmp != null) {
            Image(
                bitmap = avBmp.asImageBitmap(),
                contentDescription = displayName,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Text(
                text = initials,
                color = p.accentText,
                fontSize = (size.value * 0.36f).coerceIn(10f, 30f).sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1
            )
        }
    }
}

fun formatDurationSec(seconds: Long): String {
    val s = seconds.coerceAtLeast(0L)
    val hrs = s / 3600L
    val mins = (s % 3600L) / 60L
    val rem = s % 60L
    return if (hrs > 0L) "%d:%02d:%02d".format(hrs, mins, rem) else "%d:%02d".format(mins, rem)
}

fun formatDurationMs(ms: Long): String = formatDurationSec((ms / 1000L).coerceAtLeast(0L))

@Composable
fun YSelectOptionList(
    options: List<Pair<String, String>>,
    selectedKey: String,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val p = LocalYPlayPalette.current
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(p.input)
            .border(1.dp, p.border, RoundedCornerShape(16.dp))
    ) {
        options.forEachIndexed { idx, (key, label) ->
            val selected = key == selectedKey
            if (idx > 0) YDivider()
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 46.dp)
                    .clickable { onSelect(key) }
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = label,
                    color = if (selected) p.textPrimary else p.textSecondary,
                    fontSize = 13.5.sp,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                )
                Box(
                    modifier = Modifier
                        .size(18.dp)
                        .clip(CircleShape)
                        .background(if (selected) p.accent else Color.Transparent)
                        .border(
                            1.5.dp,
                            if (selected) p.accent else p.border,
                            CircleShape
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    if (selected) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(Color.White)
                        )
                    }
                }
            }
        }
    }
}
