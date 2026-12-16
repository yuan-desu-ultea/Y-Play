package com.yplay.player.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yplay.player.data.YPlaySettings
import com.yplay.player.playback.EqResponseMath
import com.yplay.player.ui.icons.rememberYHaptics
import com.yplay.player.ui.theme.LocalYPlayPalette
import com.yplay.player.ui.theme.YTokens
import kotlin.math.roundToInt

/**
 * Unified 10-band RBJ Parametric EQ + Preamp + Auto Headroom panel matching Page 4 artboard (Part F).
 * Used in both the in-player EQ sheet and Settings > Audio.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun YPlayTenBandEqPanel(
    settings: YPlaySettings,
    onApplyLive: (enabled: Boolean, preampDb: Float, autoHeadroom: Boolean, bandsDb: List<Int>) -> Unit,
    onCommitSettings: (YPlaySettings.() -> YPlaySettings) -> Unit,
    onSaveCustomPreset: (preampDb: Float, bandsDb: List<Int>) -> Unit
) {
    val p = LocalYPlayPalette.current
    val haptics = rememberYHaptics()

    var preampSlider by remember(settings.eqPreampDb) { mutableFloatStateOf(settings.eqPreampDb) }
    val bandSliders = remember(settings.eqBandsDb) {
        mutableStateListOf<Float>().apply {
            for (idx in 0 until EqResponseMath.BAND_COUNT) {
                add(settings.eqBandsDb.getOrElse(idx) { 0 }.toFloat())
            }
        }
    }
    val currentBandsInt = bandSliders.map { it.roundToInt().coerceIn(-12, 12) }
    val effectivePreampDb = EqResponseMath.computeEffectivePreampDbInt(
        preampDb = preampSlider,
        autoHeadroom = settings.eqAutoHeadroom,
        bandsDb = currentBandsInt
    )

    Column(verticalArrangement = Arrangement.spacedBy(YTokens.Space12)) {
        // Header row: Equalizer + Reset + On/Off
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Equalizer", color = p.textPrimary, style = MaterialTheme.typography.headlineSmall)
                Text(
                    text = "32-bit float · Auto headroom limiter",
                    color = p.textSecondary,
                    style = MaterialTheme.typography.bodySmall
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(
                    modifier = Modifier
                        .defaultMinSize(minWidth = 44.dp, minHeight = 36.dp)
                        .clip(RoundedCornerShape(YTokens.RadiusChip))
                        .clickable {
                            haptics.tick()
                            preampSlider = 0f
                            for (i in bandSliders.indices) bandSliders[i] = 0f
                            val flat = List(EqResponseMath.BAND_COUNT) { 0 }
                            onCommitSettings { copy(eqPreset = "flat", eqPreampDb = 0f, eqBandsDb = flat) }
                            onApplyLive(settings.eqEnabled, 0f, settings.eqAutoHeadroom, flat)
                        }
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text("Reset", color = p.textSecondary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                }
                YGhostChip(
                    label = if (settings.eqEnabled) "On" else "Off",
                    selected = settings.eqEnabled,
                    onClick = {
                        haptics.click()
                        val nextEn = !settings.eqEnabled
                        onCommitSettings { copy(eqEnabled = nextEn) }
                        onApplyLive(nextEn, preampSlider, settings.eqAutoHeadroom, currentBandsInt)
                    }
                )
            }
        }

        // Smooth RBJ Frequency Response Curve Preview (20 Hz -> 20 kHz)
        val curvePoints = remember(preampSlider, settings.eqAutoHeadroom, currentBandsInt, settings.eqEnabled) {
            if (!settings.eqEnabled) List(56) { 0f }
            else EqResponseMath.sampleResponseCurve(
                preampDb = preampSlider,
                autoHeadroom = settings.eqAutoHeadroom,
                bandsDb = currentBandsInt,
                points = 56
            )
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(84.dp)
                .clip(RoundedCornerShape(YTokens.RadiusInner))
                .background(p.input)
                .border(1.dp, p.border, RoundedCornerShape(YTokens.RadiusInner))
                .padding(horizontal = 10.dp, vertical = 8.dp)
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                val midY = h * 0.5f
                drawLine(
                    color = p.divider,
                    start = Offset(0f, midY),
                    end = Offset(w, midY),
                    strokeWidth = 1.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f))
                )
                if (curvePoints.size >= 2) {
                    val linePath = Path()
                    val fillPath = Path()
                    curvePoints.forEachIndexed { idx, db ->
                        val x = (idx.toFloat() / (curvePoints.size - 1)) * w
                        val normY = (0.5f - (db / 28f)).coerceIn(0.04f, 0.96f)
                        val y = normY * h
                        if (idx == 0) {
                            linePath.moveTo(x, y)
                            fillPath.moveTo(x, h)
                            fillPath.lineTo(x, y)
                        } else {
                            linePath.lineTo(x, y)
                            fillPath.lineTo(x, y)
                        }
                    }
                    fillPath.lineTo(w, h)
                    fillPath.close()
                    drawPath(
                        path = fillPath,
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                (if (settings.eqEnabled) p.accent else p.textMuted).copy(alpha = 0.22f),
                                Color.Transparent
                            )
                        )
                    )
                    drawPath(
                        path = linePath,
                        color = if (settings.eqEnabled) p.accent else p.textMuted,
                        style = Stroke(width = 2.2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                    )
                }
            }
        }

        // Preamp Auto-Headroom bar
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                YSectionLabel("Preamp · 10-band (±12 dB)")
                Text(
                    text = "Effective preamp ${if (effectivePreampDb > 0f) "+" else ""}${effectivePreampDb.roundToInt()} dB",
                    color = p.textSecondary,
                    fontSize = 11.sp
                )
            }
            YGhostChip(
                label = "Auto headroom",
                selected = settings.eqAutoHeadroom,
                onClick = {
                    haptics.click()
                    val nextAuto = !settings.eqAutoHeadroom
                    onCommitSettings { copy(eqAutoHeadroom = nextAuto) }
                    onApplyLive(settings.eqEnabled, preampSlider, nextAuto, currentBandsInt)
                }
            )
        }

        // Left Preamp Slider + 10 Hairline Vertical Faders
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(YTokens.RadiusInner))
                .background(p.input)
                .border(1.dp, p.border, RoundedCornerShape(YTokens.RadiusInner))
                .padding(horizontal = 6.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            VerticalHairlineFader(
                label = "Pre",
                dbValue = preampSlider,
                accent = p.success,
                modifier = Modifier.weight(1.15f),
                onDragValue = { nv ->
                    preampSlider = nv
                    onApplyLive(settings.eqEnabled, nv, settings.eqAutoHeadroom, currentBandsInt)
                },
                onDragFinish = {
                    val savedPre = preampSlider.roundToInt().toFloat()
                    preampSlider = savedPre
                    onCommitSettings { copy(eqPreampDb = savedPre) }
                    onApplyLive(settings.eqEnabled, savedPre, settings.eqAutoHeadroom, currentBandsInt)
                }
            )
            Box(
                modifier = Modifier
                    .padding(horizontal = 4.dp)
                    .width(1.dp)
                    .height(130.dp)
                    .background(p.divider)
            )
            EqResponseMath.BAND_LABELS.forEachIndexed { idx, freqLbl ->
                val bandVal = bandSliders.getOrElse(idx) { 0f }
                VerticalHairlineFader(
                    label = freqLbl,
                    dbValue = bandVal,
                    accent = p.accent,
                    modifier = Modifier.weight(1f),
                    onDragValue = { nv ->
                        if (idx in bandSliders.indices) bandSliders[idx] = nv
                        val updated = bandSliders.map { it.roundToInt().coerceIn(-12, 12) }
                        onApplyLive(settings.eqEnabled, preampSlider, settings.eqAutoHeadroom, updated)
                    },
                    onDragFinish = {
                        val updated = bandSliders.map { it.roundToInt().coerceIn(-12, 12) }
                        onCommitSettings { copy(eqPreset = "custom", eqBandsDb = updated) }
                        onApplyLive(settings.eqEnabled, preampSlider, settings.eqAutoHeadroom, updated)
                    }
                )
            }
        }

        // 8 Named Presets + Custom
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            YPlaySettings.EQ_PRESET_BANDS.forEach { (key, presetBands) ->
                YGhostChip(
                    label = key.replaceFirstChar { it.uppercase() },
                    selected = settings.eqPreset == key,
                    onClick = {
                        haptics.click()
                        for (i in 0 until minOf(bandSliders.size, presetBands.size)) {
                            bandSliders[i] = presetBands[i].toFloat()
                        }
                        onCommitSettings { copy(eqPreset = key, eqBandsDb = presetBands) }
                        onApplyLive(settings.eqEnabled, preampSlider, settings.eqAutoHeadroom, presetBands)
                    }
                )
            }
            YGhostChip(
                label = if (settings.eqPreset == "custom") "Custom" else "+ Custom",
                selected = settings.eqPreset == "custom",
                onClick = {
                    haptics.click()
                    if (settings.eqPreset == "custom") {
                        onSaveCustomPreset(preampSlider, currentBandsInt)
                    } else {
                        val savedBands = settings.eqCustomBandsDb
                        val savedPre = settings.eqCustomPreampDb
                        preampSlider = savedPre
                        for (i in 0 until minOf(bandSliders.size, savedBands.size)) {
                            bandSliders[i] = savedBands[i].toFloat()
                        }
                        onCommitSettings { copy(eqPreset = "custom", eqPreampDb = savedPre, eqBandsDb = savedBands) }
                        onApplyLive(settings.eqEnabled, savedPre, settings.eqAutoHeadroom, savedBands)
                    }
                }
            )
        }
    }
}

@Composable
private fun VerticalHairlineFader(
    label: String,
    dbValue: Float,
    accent: Color,
    modifier: Modifier = Modifier,
    onDragValue: (Float) -> Unit,
    onDragFinish: () -> Unit
) {
    val p = LocalYPlayPalette.current
    val dbInt = dbValue.roundToInt().coerceIn(-12, 12)
    var trackHeightPx by remember { mutableFloatStateOf(110f) }

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(
            text = "${if (dbInt > 0) "+" else ""}$dbInt",
            color = p.textPrimary,
            fontSize = 10.sp,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center,
            maxLines = 1
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(112.dp)
                .onSizeChanged { if (it.height > 0) trackHeightPx = it.height.toFloat() }
                .pointerInput(Unit) {
                    detectTapGestures { pos ->
                        val frac = (1f - (pos.y / trackHeightPx)).coerceIn(0f, 1f)
                        onDragValue(-12f + frac * 24f)
                        onDragFinish()
                    }
                }
                .pointerInput(Unit) {
                    detectVerticalDragGestures(
                        onVerticalDrag = { change, _ ->
                            change.consume()
                            val frac = (1f - (change.position.y / trackHeightPx)).coerceIn(0f, 1f)
                            onDragValue(-12f + frac * 24f)
                        },
                        onDragEnd = onDragFinish,
                        onDragCancel = onDragFinish
                    )
                },
            contentAlignment = Alignment.Center
        ) {
            val fraction = ((dbValue + 12f) / 24f).coerceIn(0f, 1f)
            Canvas(modifier = Modifier.fillMaxHeight().width(14.dp)) {
                val cx = size.width * 0.5f
                val h = size.height
                val thumbY = h * (1f - fraction)
                val center0Y = h * 0.5f
                drawLine(
                    color = p.divider,
                    start = Offset(cx, 0f),
                    end = Offset(cx, h),
                    strokeWidth = 2.dp.toPx(),
                    cap = StrokeCap.Round
                )
                drawLine(
                    color = accent,
                    start = Offset(cx, center0Y),
                    end = Offset(cx, thumbY),
                    strokeWidth = 2.4.dp.toPx(),
                    cap = StrokeCap.Round
                )
                drawCircle(
                    color = Color.White,
                    radius = 4.5.dp.toPx(),
                    center = Offset(cx, thumbY)
                )
                drawCircle(
                    color = accent,
                    radius = 4.5.dp.toPx(),
                    center = Offset(cx, thumbY),
                    style = Stroke(width = 1.6.dp.toPx())
                )
            }
        }
        Text(
            text = label,
            color = p.textSecondary,
            fontSize = 9.sp,
            fontWeight = FontWeight.Medium,
            textAlign = TextAlign.Center,
            maxLines = 1
        )
    }
}
