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
import com.yplay.player.ui.icons.MoreVertIcon
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yplay.player.ui.icons.PlayPauseIcon
import com.yplay.player.ui.icons.SearchCloseIcon
import com.yplay.player.ui.icons.YIconDefaults
import com.yplay.player.ui.icons.YPlayBrandMark
import com.yplay.player.ui.icons.YSpring
import com.yplay.player.ui.icons.YSpringFeel
import com.yplay.player.ui.icons.rememberReducedMotion
import com.yplay.player.ui.theme.LocalYPlayPalette

/** Applies the matte 0.965 press scale spec with reduced-motion safeguard. */
fun Modifier.yPressScaleClickable(
    enabled: Boolean = true,
    onClick: () -> Unit
): Modifier = composed {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val reduced = rememberReducedMotion()
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled && !reduced) 0.965f else 1f,
        animationSpec = if (reduced) snap() else YSpring.spec(YSpringFeel.Snappy),
        label = "pressScale"
    )
    this
        .graphicsLayer(scaleX = scale, scaleY = scale)
        .clickable(
            interactionSource = interaction,
            indication = null,
            enabled = enabled,
            onClick = onClick
        )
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
    val mod = modifier
        .fillMaxWidth()
        .widthIn(max = 520.dp)
        .let { if (!p.isDark) it.shadow(elevation = 6.dp, shape = shape, clip = false) else it }
        .clip(shape)
        .background(p.surface)
        .border(1.dp, p.border, shape)
        .let { if (onClick != null) it.yPressScaleClickable(onClick = onClick) else it }
        .padding(contentPadding)

    Column(modifier = mod, content = content)
}

/**
 * Hero card matching Main.dc.html / Stream.dc.html / Home.dc.html:
 * 28dp rounded surface + top-right soft carmine glow + two curved ribbon strokes.
 */
@Composable
fun YHeroCard(
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(18.dp),
    content: @Composable ColumnScope.() -> Unit
) {
    val p = LocalYPlayPalette.current
    val shape = RoundedCornerShape(28.dp)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .widthIn(max = 520.dp)
            .let { if (!p.isDark) it.shadow(elevation = 10.dp, shape = shape, clip = false) else it }
            .clip(shape)
            .background(if (p.isDark) p.surfaceSolid else p.surfaceSolid)
            .border(1.dp, p.border, shape)
    ) {
        Canvas(modifier = Modifier.matchParentSize()) {
            drawRect(
                brush = Brush.radialGradient(
                    colors = listOf(
                        p.accent.copy(alpha = if (p.isDark) 0.24f else 0.14f),
                        Color.Transparent
                    ),
                    center = Offset(size.width * 0.92f, size.height * 0.14f),
                    radius = size.maxDimension * 0.72f
                )
            )
            // Two subtle curved ribbon paths matching the HTML/board hero corner
            val ribbon1 = Path().apply {
                moveTo(size.width * 0.52f, -12f)
                cubicTo(
                    size.width * 0.68f, size.height * 0.14f,
                    size.width * 0.78f, size.height * 0.28f,
                    size.width * 1.04f, size.height * 0.20f
                )
            }
            val ribbon2 = Path().apply {
                moveTo(size.width * 0.64f, -8f)
                cubicTo(
                    size.width * 0.78f, size.height * 0.10f,
                    size.width * 0.85f, size.height * 0.22f,
                    size.width * 1.04f, size.height * 0.08f
                )
            }
            drawPath(
                path = ribbon1,
                brush = Brush.linearGradient(listOf(p.heroStart, p.heroEnd)),
                style = Stroke(width = 16f, cap = StrokeCap.Round),
                alpha = if (p.isDark) 0.36f else 0.24f
            )
            drawPath(
                path = ribbon2,
                brush = Brush.linearGradient(listOf(p.heroMid, p.heroEnd)),
                style = Stroke(width = 7f, cap = StrokeCap.Round),
                alpha = if (p.isDark) 0.45f else 0.30f
            )
        }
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
    val shape = CircleShape
    Box(
        modifier = modifier
            .defaultMinSize(minHeight = 46.dp)
            .clip(shape)
            .background(if (enabled) p.accent else p.accent.copy(alpha = 0.4f))
            .yPressScaleClickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            color = Color.White,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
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
            .padding(horizontal = 16.dp, vertical = 9.dp),
        contentAlignment = Alignment.Center
    ) {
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

@Composable
fun YSegmentedPills(
    options: List<Pair<String, String>>,
    selectedKey: String,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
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
        text = text.uppercase(),
        color = p.textSecondary,
        fontSize = 11.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 0.08.sp * 10,
        modifier = modifier.padding(horizontal = 4.dp, vertical = 4.dp)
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
    Row(
        modifier = modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 52.dp)
            .clickable(onClick = onClick)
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
    Row(
        modifier = modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 52.dp)
            .clickable { onCheckedChange(!checked) }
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
            onCheckedChange = onCheckedChange,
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
    onCheckUpdates: () -> Unit = {},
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
                YPlayBrandMark(
                    modifier = Modifier.size(30.dp),
                    accent = p.accent,
                    showBadgeBackdrop = true
                )
                Spacer(Modifier.width(9.dp))
            }
            Text(
                text = title,
                color = p.textPrimary,
                style = MaterialTheme.typography.headlineSmall,
                maxLines = 1,
                modifier = Modifier.weight(1f)
            )
        }

        if (showSearch) {
            SearchCloseIcon(
                isCloseMode = false,
                tint = p.textPrimary,
                onClick = onOpenSearch
            )
        }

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

@Composable
fun YMediaThumbBadge(
    durationSec: Long,
    isLive: Boolean,
    progress: Float,
    modifier: Modifier = Modifier,
    badgeText: String? = null,
    sourceUrl: String = "",
    thumbUrl: String = "",
    isLocal: Boolean = false
) {
    val p = LocalYPlayPalette.current
    val shape = RoundedCornerShape(14.dp)
    val thumbBitmap by rememberWebpThumbnailState(
        sourceUrl = sourceUrl,
        thumbUrl = thumbUrl,
        isLocal = isLocal
    )

    Box(
        modifier = modifier
            .size(width = 100.dp, height = 58.dp)
            .clip(shape)
            .background(
                Brush.linearGradient(
                    listOf(p.heroStart.copy(alpha = 0.85f), p.surfaceSolid)
                )
            )
            .border(1.dp, p.border, shape)
    ) {
        if (thumbBitmap != null) {
            Image(
                bitmap = thumbBitmap!!,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            listOf(Color.Black.copy(alpha = 0.28f), Color.Transparent, Color.Black.copy(alpha = 0.45f))
                        )
                    )
            )
        }
        if (isLive) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(6.dp)
                    .clip(CircleShape)
                    .background(p.accent)
                    .padding(horizontal = 7.dp, vertical = 2.dp)
            ) {
                Text("LIVE", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
            }
        } else if (!badgeText.isNullOrBlank()) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(6.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.62f))
                    .padding(horizontal = 6.dp, vertical = 2.dp)
            ) {
                Text(badgeText, color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
            }
        }
        if (!isLive && durationSec > 0L) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(6.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(Color.Black.copy(alpha = 0.68f))
                    .padding(horizontal = 5.dp, vertical = 1.dp)
            ) {
                Text(
                    formatDurationSec(durationSec),
                    color = Color.White,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
        if (progress > 0.01f && !isLive) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .height(3.dp)
                    .background(Color.White.copy(alpha = 0.22f))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(progress.coerceIn(0f, 1f))
                        .height(3.dp)
                        .background(p.accent)
                )
            }
        }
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
    durationMs: Long = 0L
) {
    val p = LocalYPlayPalette.current
    val shape = RoundedCornerShape(20.dp)
    val thumbBitmap by rememberWebpThumbnailState(
        sourceUrl = sourceUrl,
        thumbUrl = thumbUrl,
        isLocal = isLocal
    )
    val fraction = if (!isLive && durationMs > 0L) (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) else 0f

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
        shadowElevation = if (p.isDark) 4.dp else 8.dp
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
                    val subLabel = when {
                        isLive -> "LIVE • $subtitle"
                        durationMs > 0L -> "${formatDurationMs(positionMs)} / ${formatDurationMs(durationMs)} • $subtitle"
                        else -> subtitle
                    }
                    Text(
                        text = subLabel,
                        color = if (isLive) p.accentText else p.textSecondary,
                        style = MaterialTheme.typography.bodySmall,
                        fontSize = 11.5.sp,
                        fontWeight = if (isLive) FontWeight.Bold else FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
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
            if (isLive || fraction > 0.005f) {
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
