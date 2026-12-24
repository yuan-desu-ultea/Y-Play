package com.yplay.player.twins

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.yplay.player.ui.theme.LocalYPlayPalette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Minimal Dark OLED Avatar Cropper:
 * - Drag-to-pan + pinch-to-zoom ONLY (no zoom slider; clamped to always cover the circle).
 * - Compact rotation row: `90°` step button, `-45°..+45°` straighten dial, live angle readout, Reset.
 * - Clean Cancel / Save actions with zero extra technical labels or clutter.
 */
@Composable
fun AvatarCropperModal(
    sourceBitmap: Bitmap,
    onCancel: () -> Unit,
    onSaveWebp: (ByteArray) -> Unit
) {
    val p = LocalYPlayPalette.current
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val cropDiameterDp = 236.dp
    val cropDiameterPx = with(density) { cropDiameterDp.toPx() }

    var viewportW by remember { mutableFloatStateOf(cropDiameterPx) }
    var viewportH by remember { mutableFloatStateOf(cropDiameterPx) }

    var zoom by remember { mutableFloatStateOf(1.0f) }
    var panX by remember { mutableFloatStateOf(0f) }
    var panY by remember { mutableFloatStateOf(0f) }
    var baseRotDeg by remember { mutableIntStateOf(0) }
    var fineRotDeg by remember { mutableFloatStateOf(0f) }
    var saving by remember { mutableStateOf(false) }

    val totalAngle = (baseRotDeg + fineRotDeg.roundToInt())
    val srcW = sourceBitmap.width.toFloat().coerceAtLeast(1f)
    val srcH = sourceBitmap.height.toFloat().coerceAtLeast(1f)
    val aspect = srcW / srcH
    // Natural un-cropped dimensions scaled so the shorter side exactly covers the circle diameter
    val baseImgW = if (aspect >= 1f) cropDiameterDp * aspect else cropDiameterDp
    val baseImgH = if (aspect >= 1f) cropDiameterDp else cropDiameterDp / aspect
    val baseImgWPx = with(density) { baseImgW.toPx() }
    val baseImgHPx = with(density) { baseImgH.toPx() }

    val minCoverForAngle = remember(fineRotDeg, aspect) {
        val rad = Math.toRadians(abs(fineRotDeg).toDouble())
        val c = cos(rad).toFloat()
        val s = sin(rad).toFloat()
        val needW = (c + s * (baseImgHPx / baseImgWPx))
        val needH = (c + s * (baseImgWPx / baseImgHPx))
        maxOf(1f, needW, needH)
    }
    val clampedZoom = zoom.coerceIn(minCoverForAngle, 4.0f)
    val maxPanX = ((baseImgWPx * clampedZoom - cropDiameterPx) / 2f).coerceAtLeast(0f)
    val maxPanY = ((baseImgHPx * clampedZoom - cropDiameterPx) / 2f).coerceAtLeast(0f)

    val imageBitmap = remember(sourceBitmap) { sourceBitmap.asImageBitmap() }

    Dialog(
        onDismissRequest = { if (!saving) onCancel() },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Edit Photo",
                    color = p.textPrimary,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.ExtraBold
                )
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .clip(RoundedCornerShape(22.dp))
                    .background(Color(0xFF09090C))
                    .border(1.dp, p.border, RoundedCornerShape(22.dp))
                    .onSizeChanged {
                        viewportW = it.width.toFloat().coerceAtLeast(1f)
                        viewportH = it.height.toFloat().coerceAtLeast(1f)
                    }
                    .pointerInput(minCoverForAngle, baseImgWPx, baseImgHPx) {
                        detectTransformGestures { _, pan, gestureZoom, _ ->
                            val nextZoom = (zoom * gestureZoom).coerceIn(minCoverForAngle, 4.0f)
                            val nextMaxX = ((baseImgWPx * nextZoom - cropDiameterPx) / 2f).coerceAtLeast(0f)
                            val nextMaxY = ((baseImgHPx * nextZoom - cropDiameterPx) / 2f).coerceAtLeast(0f)
                            zoom = nextZoom
                            panX = (panX + pan.x).coerceIn(-nextMaxX, nextMaxX)
                            panY = (panY + pan.y).coerceIn(-nextMaxY, nextMaxY)
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                Image(
                    bitmap = imageBitmap,
                    contentDescription = null,
                    contentScale = ContentScale.FillBounds,
                    modifier = Modifier
                        .size(width = baseImgW, height = baseImgH)
                        .graphicsLayer {
                            scaleX = clampedZoom
                            scaleY = clampedZoom
                            rotationZ = baseRotDeg + fineRotDeg
                            translationX = panX.coerceIn(-maxPanX, maxPanX)
                            translationY = panY.coerceIn(-maxPanY, maxPanY)
                        }
                )

                Canvas(modifier = Modifier.fillMaxSize()) {
                    val radius = cropDiameterPx / 2f
                    val cx = size.width / 2f
                    val cy = size.height / 2f
                    val circlePath = Path().apply {
                        addOval(Rect(cx - radius, cy - radius, cx + radius, cy + radius))
                    }
                    clipPath(circlePath, clipOp = ClipOp.Difference) {
                        drawRect(Color.Black.copy(alpha = 0.78f))
                    }
                    drawCircle(
                        color = p.accent,
                        radius = radius,
                        center = Offset(cx, cy),
                        style = Stroke(width = 2.dp.toPx())
                    )
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(p.surfaceSolid)
                    .border(1.dp, p.border, RoundedCornerShape(18.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(p.pill)
                            .border(1.dp, p.border, RoundedCornerShape(10.dp))
                            .clickable {
                                baseRotDeg = (baseRotDeg + 90) % 360
                            }
                            .padding(horizontal = 9.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Canvas(modifier = Modifier.size(13.dp)) {
                            val sw = 1.8.dp.toPx()
                            drawArc(
                                color = p.textPrimary,
                                startAngle = -40f,
                                sweepAngle = 270f,
                                useCenter = false,
                                style = Stroke(width = sw, cap = StrokeCap.Round, join = StrokeJoin.Round)
                            )
                        }
                        Text("90°", color = p.textPrimary, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                    }

                    Slider(
                        value = fineRotDeg,
                        onValueChange = {
                            fineRotDeg = it
                            val rad = Math.toRadians(abs(it).toDouble())
                            val need = (cos(rad) + sin(rad)).toFloat().coerceAtLeast(1f)
                            if (zoom < need) zoom = need
                        },
                        valueRange = -45f..45f,
                        modifier = Modifier
                            .weight(1f)
                            .height(28.dp),
                        colors = SliderDefaults.colors(
                            thumbColor = p.accent,
                            activeTrackColor = p.accent,
                            inactiveTrackColor = p.border
                        )
                    )

                    Text(
                        text = "${totalAngle}°",
                        color = p.textPrimary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.End,
                        modifier = Modifier.widthIn(min = 36.dp)
                    )

                    Text(
                        text = "Reset",
                        color = p.textSecondary,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(p.pill)
                            .border(1.dp, p.border, RoundedCornerShape(10.dp))
                            .clickable {
                                zoom = 1f
                                panX = 0f
                                panY = 0f
                                baseRotDeg = 0
                                fineRotDeg = 0f
                            }
                            .padding(horizontal = 9.dp, vertical = 7.dp)
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(44.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(p.pill)
                            .border(1.dp, p.border, RoundedCornerShape(14.dp))
                            .clickable(enabled = !saving) { onCancel() },
                        contentAlignment = Alignment.Center
                    ) {
                        Text("Cancel", color = p.textPrimary, fontSize = 13.5.sp, fontWeight = FontWeight.Bold)
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(44.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(p.accent.copy(alpha = if (saving) 0.55f else 1f))
                            .clickable(enabled = !saving) {
                                saving = true
                                scope.launch {
                                    val bytes = withContext(Dispatchers.Default) {
                                        AvatarCropEngine.flattenToWebpBytes(
                                            source = sourceBitmap,
                                            cropDiameterPx = cropDiameterPx,
                                            panXPx = panX.coerceIn(-maxPanX, maxPanX),
                                            panYPx = panY.coerceIn(-maxPanY, maxPanY),
                                            zoom = clampedZoom,
                                            rotationDeg = baseRotDeg + fineRotDeg
                                        )
                                    }
                                    saving = false
                                    onSaveWebp(bytes)
                                }
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (saving) "Saving..." else "Save",
                            color = if (p.accent == Color.White) Color.Black else Color.White,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}
