package com.yplay.player.ui.components

import android.annotation.SuppressLint
import android.webkit.CookieManager
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import com.yplay.player.data.CookieStore
import com.yplay.player.data.DownloadJobState
import com.yplay.player.ui.icons.ChevronIcon
import com.yplay.player.ui.icons.CloseIcon
import com.yplay.player.ui.icons.DownloadMorphPhase
import com.yplay.player.ui.icons.YSpring
import com.yplay.player.ui.icons.YSpringFeel
import com.yplay.player.ui.icons.rememberReducedMotion
import com.yplay.player.ui.theme.LocalYPlayPalette
import com.yplay.player.ui.theme.YTokens

/**
 * Simple blurred flat card matching the approved YPLAY 49-page mockup:
 * flat translucent `#CC141214` / `#E8FFFFFF` (auto-opaque on low-RAM), crisp `1dp` border,
 * ZERO glossy white rim sheen, ZERO radial neon aura blobs.
 */
@Composable
fun YSimpleCard(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = YTokens.RadiusCard,
    contentPadding: PaddingValues = PaddingValues(14.dp),
    containerColor: Color = LocalYPlayPalette.current.surface,
    borderColor: Color = LocalYPlayPalette.current.border,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val shape = RoundedCornerShape(cornerRadius)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(containerColor)
            .border(1.dp, borderColor, shape)
            .let { if (onClick != null) it.yPressScaleClickable(onClick = onClick) else it }
            .padding(contentPadding),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        content = content
    )
}

/** Grouped simple blurred card hosting crisp hairline-divided [YMenuRow] entries. */
@Composable
fun YMenuGroupCard(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = YTokens.RadiusCard,
    content: @Composable ColumnScope.() -> Unit
) {
    val p = LocalYPlayPalette.current
    val shape = RoundedCornerShape(cornerRadius)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(p.surface)
            .border(1.dp, p.border, shape),
        content = content
    )
}

@Composable
fun YMenuRow(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    badgeBg: Color = LocalYPlayPalette.current.pill,
    badgeContent: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
    showTopDivider: Boolean = false,
    onClick: (() -> Unit)? = null
) {
    val p = LocalYPlayPalette.current
    Column(modifier = modifier.fillMaxWidth()) {
        if (showTopDivider) {
            Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(p.divider))
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .let { if (onClick != null) it.yPressScaleClickable(onClick = onClick) else it }
                .padding(horizontal = 13.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (badgeContent != null) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(RoundedCornerShape(YTokens.RadiusIconBadge))
                        .background(badgeBg),
                    contentAlignment = Alignment.Center
                ) {
                    badgeContent()
                }
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Text(
                    text = title,
                    color = p.textPrimary,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        color = p.textSecondary,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            if (trailing != null) {
                trailing()
            } else if (onClick != null) {
                ChevronIcon(tint = p.textMuted, size = 15.dp)
            }
        }
    }
}

enum class YPillTone { MUTED, ACCENT, WOOD, LIVE, WARN, SOLID_ACCENT }

@Composable
fun YStatusPill(
    text: String,
    tone: YPillTone = YPillTone.MUTED,
    modifier: Modifier = Modifier,
    leading: (@Composable () -> Unit)? = null
) {
    val p = LocalYPlayPalette.current
    val (bg, fg, border) = when (tone) {
        YPillTone.MUTED -> Triple(p.pill, p.textSecondary, p.border)
        YPillTone.ACCENT -> Triple(p.accentSoft, p.accentText, p.accent.copy(alpha = 0.30f))
        YPillTone.WOOD -> Triple(p.goldSoft, p.gold, p.gold.copy(alpha = 0.34f))
        YPillTone.LIVE -> Triple(p.success.copy(alpha = 0.16f), p.success, p.success.copy(alpha = 0.34f))
        YPillTone.WARN -> Triple(p.warnSoft, p.warn, p.warn.copy(alpha = 0.34f))
        YPillTone.SOLID_ACCENT -> Triple(
            p.accent,
            if (p.accent == Color.White) Color.Black else Color.White,
            Color.Transparent
        )
    }
    Row(
        modifier = modifier
            .clip(CircleShape)
            .background(bg)
            .border(1.dp, border, CircleShape)
            .padding(horizontal = 8.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        leading?.invoke()
        Text(
            text = text,
            color = fg,
            fontSize = 10.sp,
            fontWeight = FontWeight.ExtraBold,
            maxLines = 1
        )
    }
}

@Composable
fun YPulseDot(color: Color = LocalYPlayPalette.current.success, size: Dp = 7.dp) {
    Box(modifier = Modifier.size(size).clip(CircleShape).background(color))
}

/** Sliding elastic pill segmented tab control (`Home`, `Stream`, `Library`, `Downloads`, `YouTube`, `XiTrue`, `TWINS`). */
@Composable
fun YSegmentedTabs(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    if (options.isEmpty()) return
    val p = LocalYPlayPalette.current
    val reduced = rememberReducedMotion()
    val safeIdx = selectedIndex.coerceIn(0, options.lastIndex)

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .height(38.dp)
            .clip(CircleShape)
            .background(p.pill)
            .border(1.dp, p.border, CircleShape)
            .padding(3.dp)
    ) {
        val segW = maxWidth / options.size
        val indicatorOffset by animateDpAsState(
            targetValue = segW * safeIdx,
            animationSpec = if (reduced) snap() else YSpring.spec(YSpringFeel.Snappy),
            label = "segIndicator"
        )
        Box(
            modifier = Modifier
                .offset(x = indicatorOffset)
                .width(segW)
                .height(32.dp)
                .clip(CircleShape)
                .background(p.surfaceSolid)
                .border(1.dp, p.border, CircleShape)
        )
        Row(modifier = Modifier.fillMaxWidth().height(32.dp)) {
            options.forEachIndexed { idx, label ->
                val active = idx == safeIdx
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(32.dp)
                        .clip(CircleShape)
                        .clickable { onSelect(idx) },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = label,
                        color = if (active) p.textPrimary else p.textSecondary,
                        fontSize = 11.5.sp,
                        fontWeight = if (active) FontWeight.ExtraBold else FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

/** Right-anchored simple blurred Downloads popover triggered by the top-bar Downloads ring button. */
@Composable
fun YDownloadsPopover(
    visible: Boolean,
    jobs: List<DownloadJobState>,
    onOpenAll: () -> Unit,
    onDismiss: () -> Unit
) {
    if (!visible) return
    val p = LocalYPlayPalette.current
    Popup(
        alignment = Alignment.TopEnd,
        onDismissRequest = onDismiss,
        properties = PopupProperties(focusable = true)
    ) {
        Column(
            modifier = Modifier
                .padding(top = 58.dp, end = 14.dp)
                .width(276.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(p.surfaceSolid.copy(alpha = 0.97f))
                .border(1.dp, p.navBorder, RoundedCornerShape(20.dp))
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Downloads", color = p.textPrimary, fontSize = 13.5.sp, fontWeight = FontWeight.ExtraBold)
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(p.pill)
                        .border(1.dp, p.border, CircleShape)
                        .yPressScaleClickable {
                            onDismiss()
                            onOpenAll()
                        }
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Text("Open All", color = p.textPrimary, fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                }
            }
            if (jobs.isEmpty()) {
                Text("No downloads yet", color = p.textSecondary, fontSize = 11.5.sp, modifier = Modifier.padding(vertical = 8.dp))
            } else {
                jobs.take(3).forEach { job ->
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(p.divider))
                        Spacer(Modifier.height(2.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = job.title,
                                color = p.textPrimary,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f).padding(end = 6.dp)
                            )
                            Text(
                                text = when {
                                    job.phase == DownloadMorphPhase.DONE -> "Saved"
                                    job.progressPct < 0 -> "..."
                                    else -> "${job.progressPct}%"
                                },
                                color = if (job.phase == DownloadMorphPhase.DONE) p.success else p.accentText,
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(4.dp)
                                .clip(CircleShape)
                                .background(p.border)
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth((job.progressPct / 100f).coerceIn(0f, 1f))
                                    .height(4.dp)
                                    .clip(CircleShape)
                                    .background(if (job.phase == DownloadMorphPhase.DONE) p.success else p.accent)
                            )
                        }
                    }
                }
            }
        }
    }
}

/** Circular Downloads ring icon used in [YTopChromeBar]. */
@Composable
fun YDownloadRingButton(
    progressFraction: Float,
    hasActive: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val p = LocalYPlayPalette.current
    val animatedSweep by animateFloatAsState(
        targetValue = (progressFraction.coerceIn(0f, 1f) * 360f),
        label = "dlRingSweep"
    )
    Box(
        modifier = modifier
            .size(34.dp)
            .clip(CircleShape)
            .background(p.pill)
            .border(1.dp, p.border, CircleShape)
            .yPressScaleClickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        if (hasActive) {
            Canvas(modifier = Modifier.size(34.dp)) {
                val sw = 2.2.dp.toPx()
                drawArc(
                    color = p.border,
                    startAngle = -90f,
                    sweepAngle = 360f,
                    useCenter = false,
                    topLeft = Offset(sw / 2f, sw / 2f),
                    size = Size(size.width - sw, size.height - sw),
                    style = Stroke(width = sw)
                )
                drawArc(
                    color = p.accent,
                    startAngle = -90f,
                    sweepAngle = animatedSweep.coerceAtLeast(18f),
                    useCenter = false,
                    topLeft = Offset(sw / 2f, sw / 2f),
                    size = Size(size.width - sw, size.height - sw),
                    style = Stroke(width = sw, cap = StrokeCap.Round)
                )
            }
        }
        com.yplay.player.ui.icons.DownloadBadgeIcon(size = 16.dp, tint = p.textPrimary, contentDescription = "Downloads")
    }
}

/** Unified blurred center confirmation dialog replacing raw Material AlertDialogs. */
@Composable
fun YConfirmDialog(
    title: String,
    body: String,
    confirmText: String = "Confirm",
    cancelText: String = "Cancel",
    destructive: Boolean = false,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    val p = LocalYPlayPalette.current
    Dialog(onDismissRequest = onDismiss) {
        YSimpleCard(
            containerColor = p.surfaceSolid,
            borderColor = p.navBorder,
            cornerRadius = YTokens.RadiusCard,
            contentPadding = PaddingValues(18.dp)
        ) {
            Text(title, color = p.textPrimary, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold)
            if (body.isNotBlank()) {
                Text(body, color = p.textSecondary, fontSize = 12.5.sp, lineHeight = 18.sp)
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                YSecondaryPill(text = cancelText, onClick = onDismiss, modifier = Modifier.weight(1f))
                if (destructive) {
                    YAccentButton(text = confirmText, onClick = {
                        onDismiss()
                        onConfirm()
                    }, modifier = Modifier.weight(1f))
                } else {
                    YSecondaryPill(text = confirmText, selected = true, onClick = {
                        onDismiss()
                        onConfirm()
                    }, modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

/** Reusable empty-state simple blurred card. */
@Composable
fun YEmptyStateCard(
    title: String,
    subtitle: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val p = LocalYPlayPalette.current
    YSimpleCard(
        modifier = modifier,
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 28.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(title, color = p.textPrimary, fontSize = 14.5.sp, fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center)
            Text(subtitle, color = p.textSecondary, fontSize = 12.sp, textAlign = TextAlign.Center)
            if (!actionLabel.isNullOrBlank() && onAction != null) {
                Spacer(Modifier.height(4.dp))
                YAccentButton(text = actionLabel, onClick = onAction)
            }
        }
    }
}

/** Simple compact skeleton placeholder stack for loading states. */
@Composable
fun YSkeletonStack(modifier: Modifier = Modifier) {
    val p = LocalYPlayPalette.current
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        listOf(64.dp, 138.dp, 102.dp).forEach { h ->
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(h)
                    .clip(RoundedCornerShape(YTokens.RadiusCard))
                    .background(p.pill)
                    .border(1.dp, p.border, RoundedCornerShape(YTokens.RadiusCard))
            )
        }
    }
}

/** YouTube-style glowing crimson underline tab bar used in Library, Playlists, YouTube & Streaming/DNS. */
@Composable
fun YUnderlineTabs(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    if (options.isEmpty()) return
    val p = LocalYPlayPalette.current
    val reduced = rememberReducedMotion()
    val safeIdx = selectedIndex.coerceIn(0, options.lastIndex)
    val isMono = p.accent == Color.White

    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        val tabW = maxWidth / options.size
        val indicatorX by animateDpAsState(
            targetValue = tabW * safeIdx,
            animationSpec = if (reduced) snap() else YSpring.spec(YSpringFeel.Snappy),
            label = "ytUnderlineX"
        )
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(modifier = Modifier.fillMaxWidth()) {
                options.forEachIndexed { idx, label ->
                    val active = idx == safeIdx
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(40.dp)
                            .clickable { onSelect(idx) },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = label,
                            color = if (active) p.textPrimary else p.textSecondary,
                            fontSize = 12.5.sp,
                            fontWeight = if (active) FontWeight.ExtraBold else FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
            Box(modifier = Modifier.fillMaxWidth().height(3.dp)) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .height(1.dp)
                        .background(p.divider)
                )
                // Soft glow under active underline (skipped on mono)
                if (!isMono) {
                    Box(
                        modifier = Modifier
                            .offset(x = indicatorX + tabW * 0.14f)
                            .width(tabW * 0.72f)
                            .height(3.dp)
                            .clip(CircleShape)
                            .background(p.accent.copy(alpha = 0.28f))
                    )
                }
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .offset(x = indicatorX + tabW * 0.18f)
                        .width(tabW * 0.64f)
                        .height(2.5.dp)
                        .clip(CircleShape)
                        .background(p.accent)
                )
            }
        }
    }
}

enum class PlaylistSourceKind(val label: String) {
    YOUTUBE("YouTube"),
    SPOTIFY("Spotify"),
    LOCAL("Local")
}

fun detectPlaylistSource(sourceUrl: String): PlaylistSourceKind {
    val low = sourceUrl.lowercase()
    return when {
        "spotify.com" in low || low.startsWith("spotify:") -> PlaylistSourceKind.SPOTIFY
        "youtube.com" in low || "youtu.be" in low -> PlaylistSourceKind.YOUTUBE
        else -> PlaylistSourceKind.LOCAL
    }
}

/** Crisp rounded vector source badge icon (YouTube / Spotify / Local) with zero emojis. */
@Composable
fun PlaylistSourceBadgeIcon(
    kind: PlaylistSourceKind,
    modifier: Modifier = Modifier,
    size: Dp = 36.dp
) {
    val p = LocalYPlayPalette.current
    val isMono = p.accent == Color.White
    val (bg, fg) = when (kind) {
        PlaylistSourceKind.YOUTUBE -> if (isMono) p.pill to Color.White else Color(0xFFE50924).copy(alpha = 0.16f) to Color(0xFFFF334B)
        PlaylistSourceKind.SPOTIFY -> if (isMono) p.pill to Color.White else Color(0xFF1DB954).copy(alpha = 0.16f) to Color(0xFF22C55E)
        PlaylistSourceKind.LOCAL -> if (isMono) p.pill to Color.White else p.infoSoft to p.info
    }
    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(10.dp))
            .background(bg),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.size(size * 0.54f)) {
            val w = this.size.width
            val h = this.size.height
            when (kind) {
                PlaylistSourceKind.YOUTUBE -> {
                    drawRoundRect(
                        color = fg,
                        topLeft = Offset(0f, h * 0.14f),
                        size = Size(w, h * 0.72f),
                        cornerRadius = CornerRadius(w * 0.22f, w * 0.22f)
                    )
                    val tri = Path().apply {
                        moveTo(w * 0.40f, h * 0.34f)
                        lineTo(w * 0.68f, h * 0.50f)
                        lineTo(w * 0.40f, h * 0.66f)
                        close()
                    }
                    drawPath(tri, color = if (isMono) Color.Black else Color.White)
                }
                PlaylistSourceKind.SPOTIFY -> {
                    drawCircle(color = fg, radius = minOf(w, h) * 0.48f)
                    val arcColor = if (isMono) Color.Black else Color(0xFF0A0A0C)
                    val sw = w * 0.085f
                    drawArc(arcColor, -140f, 100f, false, Offset(w * 0.18f, h * 0.26f), Size(w * 0.64f, h * 0.42f), style = Stroke(sw, cap = StrokeCap.Round))
                    drawArc(arcColor, -138f, 96f, false, Offset(w * 0.22f, h * 0.41f), Size(w * 0.56f, h * 0.36f), style = Stroke(sw * 0.9f, cap = StrokeCap.Round))
                    drawArc(arcColor, -135f, 90f, false, Offset(w * 0.27f, h * 0.55f), Size(w * 0.46f, h * 0.30f), style = Stroke(sw * 0.8f, cap = StrokeCap.Round))
                }
                PlaylistSourceKind.LOCAL -> {
                    val folder = Path().apply {
                        moveTo(w * 0.08f, h * 0.26f)
                        lineTo(w * 0.38f, h * 0.26f)
                        lineTo(w * 0.48f, h * 0.38f)
                        lineTo(w * 0.92f, h * 0.38f)
                        lineTo(w * 0.92f, h * 0.80f)
                        lineTo(w * 0.08f, h * 0.80f)
                        close()
                    }
                    drawPath(folder, color = fg, style = Stroke(width = w * 0.10f, cap = StrokeCap.Round, join = StrokeJoin.Round))
                }
            }
        }
    }
}

/** Approved Import Playlist modal with YouTube / Spotify source chips, Paste button, and live source preview. */
@Composable
fun AunixImportPlaylistDialog(
    onImport: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val p = LocalYPlayPalette.current
    @Suppress("DEPRECATION")
    val clipboard = LocalClipboardManager.current
    var url by remember { mutableStateOf("") }
    val detected = remember(url) {
        when {
            url.isBlank() -> null
            else -> detectPlaylistSource(url).takeIf { it != PlaylistSourceKind.LOCAL }
        }
    }
    Dialog(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(26.dp))
                .background(p.surfaceSolid)
                .border(1.dp, p.navBorder, RoundedCornerShape(26.dp))
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Import playlist", color = p.textPrimary, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold)
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(p.pill)
                        .border(1.dp, p.border, CircleShape)
                        .clickable(onClick = onDismiss),
                    contentAlignment = Alignment.Center
                ) {
                    CloseIcon(size = 14.dp, tint = p.textSecondary, contentDescription = "Close")
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                YStatusPill(
                    text = "YouTube",
                    tone = if (detected == PlaylistSourceKind.YOUTUBE) YPillTone.ACCENT else YPillTone.MUTED
                )
                YStatusPill(
                    text = "Spotify",
                    tone = if (detected == PlaylistSourceKind.SPOTIFY) YPillTone.LIVE else YPillTone.MUTED
                )
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(46.dp)
                    .clip(CircleShape)
                    .background(p.input)
                    .border(1.dp, p.border, CircleShape)
                    .padding(start = 14.dp, end = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(modifier = Modifier.weight(1f)) {
                    if (url.isEmpty()) {
                        Text(
                            text = "Paste YouTube or Spotify URL",
                            color = p.textMuted,
                            fontSize = 12.5.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    BasicTextField(
                        value = url,
                        onValueChange = { url = it },
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodyMedium.copy(color = p.textPrimary, fontSize = 12.5.sp),
                        cursorBrush = SolidColor(p.accent),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(p.accent)
                        .yPressScaleClickable {
                            val txt = clipboard.getText()?.text?.trim().orEmpty()
                            if (txt.isNotEmpty()) url = txt
                        }
                        .padding(horizontal = 12.dp, vertical = 7.dp)
                ) {
                    Text(
                        text = "Paste",
                        color = if (p.accent == Color.White) Color.Black else Color.White,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
            }
            if (detected != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(p.pill)
                        .border(1.dp, p.border, RoundedCornerShape(14.dp))
                        .padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    PlaylistSourceBadgeIcon(kind = detected, size = 34.dp)
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Detected from ${detected.label}",
                            color = p.textPrimary,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = url.trim(),
                            color = p.textSecondary,
                            fontSize = 11.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    YStatusPill(text = "Ready", tone = YPillTone.LIVE)
                }
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                YSecondaryPill(text = "Cancel", onClick = onDismiss, modifier = Modifier.weight(1f))
                YAccentButton(
                    text = "Import",
                    enabled = url.isNotBlank(),
                    onClick = {
                        onImport(url.trim())
                        onDismiss()
                    },
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

/** Shared in-app WebView sign-in dialog for optional site cookies (YouTube, X, TikTok, etc.). */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun WebLoginCookieDialog(
    site: CookieStore.SiteSpec,
    onSaveCookies: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Sign in to ${site.label}") },
        text = {
            Column(modifier = Modifier.height(340.dp)) {
                Text("Sign in below, then tap Save Cookies. Separate from your AUNIX account.", fontSize = 12.sp)
                Spacer(Modifier.height(6.dp))
                AndroidView(
                    factory = { ctx ->
                        WebView(ctx).apply {
                            CookieManager.getInstance().setAcceptCookie(true)
                            CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                            settings.javaScriptEnabled = true
                            settings.domStorageEnabled = true
                            webViewClient = WebViewClient()
                            loadUrl(site.loginUrl)
                        }
                    },
                    modifier = Modifier.fillMaxSize()
                )
            }
        },
        confirmButton = { TextButton(onClick = onSaveCookies) { Text("Save Cookies") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
