package com.yplay.player.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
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
import android.os.Build
import androidx.compose.runtime.collectAsState
import com.yplay.player.playback.NativePlaybackSnapshot
import kotlinx.coroutines.flow.StateFlow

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
    contentPadding: PaddingValues = PaddingValues(16.dp),
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val p = LocalYPlayPalette.current
    val shape = RoundedCornerShape(cornerRadius)
    val rimBrush = Brush.verticalGradient(
        colors = listOf(
            Color.White.copy(alpha = if (p.isDark) 0.20f else 0.92f),
            p.border,
            if (p.isDark) p.accent.copy(alpha = 0.16f) else p.heroEnd.copy(alpha = 0.22f)
        )
    )
    val mod = modifier
        .fillMaxWidth()
        .widthIn(max = 520.dp)
        .shadow(
            elevation = if (p.isDark) 8.dp else 10.dp,
            shape = shape,
            clip = false
        )
        .clip(shape)
        .drawWithCache {
            val aura = Brush.radialGradient(
                colors = listOf(
                    if (p.isDark) p.accent.copy(alpha = 0.11f) else p.heroEnd.copy(alpha = 0.16f),
                    Color.Transparent
                ),
                center = Offset(size.width * 0.92f, size.height * 0.12f),
                radius = size.maxDimension * 0.65f
            )
            val glassFill = Brush.verticalGradient(
                colors = if (p.isDark) {
                    listOf(Color(0xD2181820), Color(0xCC0F0F14))
                } else {
                    listOf(Color(0xF6FFFFFF), Color(0xE8EFF7FC))
                }
            )
            val step = 11.dp.toPx().coerceAtLeast(10f)
            val rad = 0.85.dp.toPx().coerceAtLeast(1f)
            val dotTint = (if (p.isDark) Color.White else Color(0xFF0F233A)).copy(
                alpha = if (p.isDark) 0.036f else 0.042f
            )
            val cornerDots = ArrayList<Offset>(28)
            val startX = (size.width - step * 6.5f).coerceAtLeast(0f)
            var yy = step
            while (yy < step * 4.5f && yy < size.height) {
                var xx = startX
                while (xx < size.width - step * 0.6f) {
                    cornerDots += Offset(xx, yy)
                    xx += step
                }
                yy += step
            }
            onDrawBehind {
                drawRect(glassFill)
                drawRect(aura)
                for (pt in cornerDots) {
                    drawCircle(color = dotTint, radius = rad, center = pt)
                }
            }
        }
        .border(1.dp, rimBrush, shape)
        .let { if (onClick != null) it.yPressScaleClickable(onClick = onClick) else it }
        .padding(contentPadding)

    Column(modifier = mod, content = content)
}

/**
 * Hero card styled after the Obsidian-Crimson / Ice-Frost Dot Matrix SaaS card:
 * 28dp frosted glass + specular border + static cached Dot-Matrix lattice + corner ribbons (0% idle CPU).
 */
@Composable
fun YHeroCard(
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(18.dp),
    content: @Composable ColumnScope.() -> Unit
) {
    val p = LocalYPlayPalette.current
    val shape = RoundedCornerShape(28.dp)
    val rimBrush = Brush.verticalGradient(
        colors = listOf(
            Color.White.copy(alpha = if (p.isDark) 0.24f else 0.96f),
            p.border,
            if (p.isDark) p.accent.copy(alpha = 0.28f) else p.heroEnd.copy(alpha = 0.35f)
        )
    )
    Box(
        modifier = modifier
            .fillMaxWidth()
            .widthIn(max = 520.dp)
            .shadow(elevation = if (p.isDark) 14.dp else 12.dp, shape = shape, clip = false)
            .clip(shape)
            .border(1.dp, rimBrush, shape)
            .drawWithCache {
                val baseFill = Brush.linearGradient(
                    colors = if (p.isDark) {
                        listOf(Color(0xFF15151C), Color(0xFF0E0E13))
                    } else {
                        listOf(Color(0xFAFFFFFF), Color(0xF0E6F3FB))
                    }
                )
                val primaryGlow = Brush.radialGradient(
                    colors = listOf(
                        p.accent.copy(alpha = if (p.isDark) 0.28f else 0.14f),
                        Color.Transparent
                    ),
                    center = Offset(size.width * 0.88f, size.height * 0.16f),
                    radius = size.maxDimension * 0.78f
                )
                val bottomAura = Brush.radialGradient(
                    colors = listOf(
                        if (p.isDark) p.heroEnd.copy(alpha = 0.18f) else p.heroEnd.copy(alpha = 0.28f),
                        Color.Transparent
                    ),
                    center = Offset(size.width * 0.72f, size.height * 0.98f),
                    radius = size.maxDimension * 0.65f
                )
                val step = 10.dp.toPx().coerceAtLeast(10f)
                val dotRad = 0.85.dp.toPx().coerceAtLeast(1f)
                val dotColor = (if (p.isDark) Color.White else Color(0xFF0F233A)).copy(
                    alpha = if (p.isDark) 0.055f else 0.06f
                )
                val dots = ArrayList<Offset>(220)
                var dy = step * 0.9f
                while (dy < size.height - step * 0.6f) {
                    var dx = size.width * 0.38f
                    while (dx < size.width - step * 0.6f) {
                        dots += Offset(dx, dy)
                        dx += step
                    }
                    dy += step
                }
                onDrawBehind {
                    drawRect(baseFill)
                    drawRect(bottomAura)
                    drawRect(primaryGlow)
                    for (pt in dots) {
                        drawCircle(color = dotColor, radius = dotRad, center = pt)
                    }
                }
            }
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(contentPadding), content = content)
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
            color = Color.White,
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
        if (thumbBitmap != null) {
            Image(
                bitmap = thumbBitmap!!,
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
    Text(
        text = buildAnnotatedString {
            withStyle(SpanStyle(color = p.accent, fontWeight = FontWeight.ExtraBold)) {
                append("Y")
            }
            withStyle(SpanStyle(color = p.textPrimary, fontWeight = FontWeight.ExtraBold)) {
                append(" PLAY")
            }
        },
        fontSize = fontSize,
        maxLines = 1,
        modifier = modifier
    )
}

@Composable
fun YSecondaryPill(
    text: String,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    destructive: Boolean = false,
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
    }
    Box(
        modifier = modifier
            .defaultMinSize(minHeight = 44.dp)
            .clip(shape)
            .background(bg)
            .border(1.dp, if (selected) p.accent.copy(alpha = 0.42f) else p.border, shape)
            .yPressScaleClickable(onClick = onClick)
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
    FlowRow(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        options.forEach { (key, label) ->
            YSecondaryPill(
                text = label,
                selected = key == selectedKey,
                onClick = { onSelect(key) }
            )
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
    leadingDotColor: Color? = null,
    destructive: Boolean = false,
    onClick: () -> Unit
) {
    val p = LocalYPlayPalette.current
    val haptics = rememberYHaptics()
    Row(
        modifier = modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 52.dp)
            .clickable {
                haptics.click()
                onClick()
            }
            .padding(horizontal = 4.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (leadingDotColor != null) {
            Box(
                modifier = Modifier
                    .size(10.dp)
                    .clip(CircleShape)
                    .background(leadingDotColor)
            )
            Spacer(Modifier.width(12.dp))
        }
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(
                text = title,
                color = if (destructive) p.destructiveText else p.textPrimary,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    color = p.textSecondary,
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        if (!valueBadge.isNullOrBlank()) {
            Text(
                text = valueBadge,
                color = p.textSecondary,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.padding(end = 8.dp)
            )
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
        Switch(
            checked = checked,
            onCheckedChange = { next ->
                haptics.tick()
                onCheckedChange(next)
            },
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = p.accent,
                uncheckedThumbColor = p.textSecondary,
                uncheckedTrackColor = p.pill,
                uncheckedBorderColor = p.border
            )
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
    showInfoButton: Boolean = false,
    showSearch: Boolean = true,
    showLogoWhenRoot: Boolean = true,
    onBack: (() -> Unit)? = null
) {
    val p = LocalYPlayPalette.current
    var menuOpen by remember { mutableStateOf(false) }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (onBack != null) {
            Box(
                modifier = Modifier
                    .defaultMinSize(minHeight = 40.dp)
                    .clip(CircleShape)
                    .background(p.pill)
                    .border(1.dp, p.border, CircleShape)
                    .yPressScaleClickable(onClick = onBack)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    BackArrowIcon(size = 16.dp, tint = p.textPrimary, contentDescription = null)
                    Text("Back", color = p.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                }
            }
            Spacer(Modifier.width(10.dp))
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

        if (showSearch && onBack == null) {
            SearchCloseIcon(
                isCloseMode = false,
                tint = p.textPrimary,
                onClick = onOpenSearch
            )
        }

        if (onBack == null) {
            Box(
                modifier = Modifier
                    .defaultMinSize(minWidth = YIconDefaults.TouchTarget, minHeight = YIconDefaults.TouchTarget)
                    .clip(CircleShape)
                    .yPressScaleClickable(onClick = onOpenDownloads)
                    .semantics { contentDescription = "Open downloads" },
                contentAlignment = Alignment.Center
            ) {
                DownloadBadgeIcon(tint = p.textPrimary, contentDescription = null)
            }
        }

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
                    text = { Text("How to use Y Play (Docs)") },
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
                    if (thumbBitmap != null) {
                        Image(
                            bitmap = thumbBitmap!!,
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

fun formatDurationSec(seconds: Long): String {
    val s = seconds.coerceAtLeast(0L)
    val hrs = s / 3600L
    val mins = (s % 3600L) / 60L
    val rem = s % 60L
    return if (hrs > 0L) "%d:%02d:%02d".format(hrs, mins, rem) else "%d:%02d".format(mins, rem)
}

fun formatDurationMs(ms: Long): String = formatDurationSec((ms / 1000L).coerceAtLeast(0L))
