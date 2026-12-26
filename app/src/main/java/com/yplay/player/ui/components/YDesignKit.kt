package com.yplay.player.ui.components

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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import com.yplay.player.data.DownloadJobState
import com.yplay.player.ui.icons.ChevronIcon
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
