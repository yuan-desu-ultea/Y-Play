package com.yplay.player.ui.screens

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yplay.player.data.XiTrueRank
import com.yplay.player.data.XiTrueSavedCard
import com.yplay.player.data.XiTrueSummary
import com.yplay.player.data.YPlaySettings
import com.yplay.player.ui.components.YAccentButton
import com.yplay.player.ui.components.YDivider
import com.yplay.player.ui.components.YFlatListRow
import com.yplay.player.ui.components.YGhostChip
import com.yplay.player.ui.components.YSectionLabel
import com.yplay.player.ui.icons.rememberReducedMotion
import com.yplay.player.ui.state.YPlayController
import com.yplay.player.ui.theme.LocalYPlayPalette
import com.yplay.player.ui.theme.YTokens
import com.yplay.player.xitrue.PlainPlaceholderCodec
import com.yplay.player.xitrue.XiTrueExpiryMode
import com.yplay.player.xitrue.XiTrueQrCodec
import org.json.JSONObject

/**
 * Full XiTrue (XT Card) modal sheet:
 * - Gyroscope parallax foil sheen (carmine palette) with static reduced-motion fallback
 * - Rank progression (Rookie -> Pulse -> Surge -> Apex -> Legend) + skin unlocks
 * - Offline counter metrics + flat source bars + explicit privacy note
 * - Offline `.html` + inline SVG QR sharing with silent expiry mode (One-time / 24 hr / 1 hr)
 * - In-app scanner launcher & saved cards collection
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun XiTrueCardSheetHost(
    visible: Boolean,
    summary: XiTrueSummary,
    settings: YPlaySettings,
    savedCards: List<XiTrueSavedCard>,
    controller: YPlayController,
    onDismiss: () -> Unit
) {
    if (!visible) return

    val p = LocalYPlayPalette.current
    val ctx = LocalContext.current
    val reducedMotion = rememberReducedMotion()
    var selectedExpiry by remember { mutableStateOf(XiTrueExpiryMode.HOURS_24) }
    var showQrPreview by remember { mutableStateOf(false) }

    var tiltX by remember { mutableFloatStateOf(0f) }
    var tiltY by remember { mutableFloatStateOf(0f) }

    DisposableEffect(visible, reducedMotion) {
        if (!visible || reducedMotion) {
            tiltX = 0f
            tiltY = 0f
            return@DisposableEffect onDispose {}
        }
        val sm = ctx.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        val gyro = sm?.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR) ?: sm?.getDefaultSensor(Sensor.TYPE_GAME_ROTATION_VECTOR)
        if (sm == null || gyro == null) {
            return@DisposableEffect onDispose {}
        }
        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent?) {
                val vals = event?.values ?: return
                if (vals.size >= 2) {
                    tiltX = (vals[1] * 28f).coerceIn(-12f, 12f)
                    tiltY = (vals[0] * 28f).coerceIn(-12f, 12f)
                }
            }
            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }
        sm.registerListener(listener, gyro, SensorManager.SENSOR_DELAY_UI)
        onDispose {
            sm.unregisterListener(listener)
        }
    }

    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = p.surfaceSolid
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = YTokens.Space16, vertical = YTokens.Space8),
            verticalArrangement = Arrangement.spacedBy(YTokens.Space12)
        ) {
            // Gyro Hologram XT Card
            val holoShape = RoundedCornerShape(YTokens.RadiusOuter)
            val cardGradient = when (settings.selectedXtSkin) {
                "obsidian_holo" -> listOf(Color(0xFF141418), Color(0xFF070709))
                "crimson_mesh" -> listOf(Color(0xFF2D070C), Color(0xFF0C0507))
                "royal_sigil" -> listOf(Color(0xFF3A0911), Color(0xFF120608))
                else -> listOf(Color(0xFF24070B), Color(0xFF09090D))
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .graphicsLayer {
                        if (!reducedMotion) {
                            rotationY = tiltX
                            rotationX = -tiltY * 0.6f
                            cameraDistance = 14f * density
                        }
                    }
                    .clip(holoShape)
                    .background(Brush.linearGradient(cardGradient))
                    .background(
                        Brush.radialGradient(
                            colors = listOf(
                                p.accent.copy(alpha = 0.28f),
                                Color.Transparent
                            ),
                            center = Offset(
                                x = 220f + tiltX * 22f,
                                y = 140f + tiltY * 18f
                            ),
                            radius = 520f
                        )
                    )
                    .border(1.dp, p.accent.copy(alpha = 0.40f), holoShape)
                    .padding(YTokens.Space16)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(YTokens.Space12)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = settings.xitrueDisplayName,
                                color = Color.White,
                                fontSize = YTokens.TextDisplay,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = summary.personaTitle,
                                color = Color(0xFFB7BECE),
                                fontSize = YTokens.TextCaption
                            )
                        }
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(YTokens.RadiusChip))
                                .background(p.accent)
                                .padding(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = "${summary.rank.displayName} · ${summary.rankScore}",
                                color = Color.White,
                                fontSize = YTokens.TextCaption,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(YTokens.Space8)
                    ) {
                        XtMetricPill("Watch", summary.formattedHoursDecimal(), Modifier.weight(1f))
                        XtMetricPill("Audio split", "${summary.audioSharePct}%", Modifier.weight(1f))
                        XtMetricPill("Streak", "${summary.streakDays}d", Modifier.weight(1f))
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(YTokens.Space8)
                    ) {
                        XtMetricPill("Bg min", "${summary.backgroundMinutes}m", Modifier.weight(1f))
                        XtMetricPill("Plays", "${summary.playsCount}", Modifier.weight(1f))
                        XtMetricPill("Taps", "${summary.tapsCount}", Modifier.weight(1f))
                    }

                    if (summary.sourceShares.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            summary.sourceShares.forEach { (name, frac) ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = name,
                                        color = Color(0xFFD5DAE4),
                                        fontSize = YTokens.TextCaption,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(0.42f)
                                    )
                                    Box(
                                        modifier = Modifier
                                            .weight(0.58f)
                                            .height(5.dp)
                                            .clip(CircleShape)
                                            .background(Color.White.copy(alpha = 0.12f))
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth(frac.coerceIn(0.06f, 1f))
                                                .height(5.dp)
                                                .clip(CircleShape)
                                                .background(p.accent)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    summary.nextRank?.let { next ->
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = "Next tier: ${next.displayName} (${next.minScore - summary.rankScore} score remaining)",
                                color = Color(0xFFA8AEBB),
                                fontSize = YTokens.TextCaption
                            )
                            LinearProgressIndicator(
                                progress = { summary.rankProgressFraction },
                                color = p.accent,
                                trackColor = Color.White.copy(alpha = 0.12f),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(5.dp)
                                    .clip(CircleShape)
                            )
                        }
                    }
                }
            }

            // Rank unlocks selector (skins only — never gates core playback)
            YSectionLabel("Unlocked card skins")
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(YTokens.Space8)
            ) {
                XiTrueRank.entries.take(4).forEach { tier ->
                    val unlocked = summary.rank.ordinal >= tier.ordinal
                    YGhostChip(
                        label = if (unlocked) tier.displayName else "${tier.displayName} (${tier.minScore})",
                        selected = settings.selectedXtSkin == tier.skinId,
                        onClick = {
                            if (unlocked) {
                                controller.settingsStore.update { it.copy(selectedXtSkin = tier.skinId) }
                            } else {
                                controller.showToast("Unlock at ${tier.displayName} score ${tier.minScore}")
                            }
                        }
                    )
                }
            }

            YDivider()
            YSectionLabel("Share offline XT Card (.html)")
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(YTokens.Space8)
            ) {
                XiTrueExpiryMode.entries.forEach { mode ->
                    YGhostChip(
                        label = mode.label,
                        selected = selectedExpiry == mode,
                        onClick = { selectedExpiry = mode }
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(YTokens.Space8)
            ) {
                YAccentButton(
                    text = "Share .html card",
                    modifier = Modifier.weight(1f),
                    onClick = { controller.shareXiTrueCardHtml(summary, selectedExpiry) }
                )
                YGhostChip(
                    label = if (showQrPreview) "Hide QR" else "Show QR",
                    selected = showQrPreview,
                    onClick = { showQrPreview = !showQrPreview }
                )
                YGhostChip(
                    label = "Scan / Open",
                    onClick = {
                        onDismiss()
                        controller.setShowXiTrueScanner(true)
                    }
                )
            }

            if (showQrPreview) {
                val qrBmp = remember(summary.rankScore, selectedExpiry, settings.xitrueDisplayName) {
                    val payload = controller.buildXiTruePayload(summary, selectedExpiry)
                    XiTrueQrCodec.buildQrBitmap(PlainPlaceholderCodec.toDeepLink(payload), sizePx = 420)
                }
                if (qrBmp != null) {
                    Box(
                        modifier = Modifier.fillMaxWidth(),
                        contentAlignment = Alignment.Center
                    ) {
                        Image(
                            bitmap = qrBmp.asImageBitmap(),
                            contentDescription = "XiTrue card QR code",
                            modifier = Modifier
                                .size(190.dp)
                                .clip(RoundedCornerShape(YTokens.RadiusInner))
                        )
                    }
                }
            }

            if (savedCards.isNotEmpty()) {
                YDivider()
                YSectionLabel("Saved collection (${savedCards.size})")
                savedCards.take(8).forEach { saved ->
                    YFlatListRow(
                        title = "${saved.ownerName} · ${saved.rankName}",
                        subtitle = "Score ${saved.rankScore}",
                        trailing = {
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                YGhostChip(
                                    label = "Open",
                                    onClick = {
                                        onDismiss()
                                        controller.openIncomingXiTrueText(saved.payloadJson, tempFilePath = null)
                                    }
                                )
                                YGhostChip(
                                    label = "Delete",
                                    onClick = { controller.dataRepo.deleteSavedXtCard(saved.cardId) }
                                )
                            }
                        }
                    )
                }
            }

            Text(
                text = "Privacy note: XiTrue counts duration and interactions on-device only. It never records video titles, links, or watch history.",
                color = p.textMuted,
                fontSize = YTokens.TextCaption
            )
            Spacer(Modifier.height(YTokens.Space16))
        }
    }
}

@Composable
private fun XtMetricPill(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(YTokens.RadiusInner))
            .background(Color.White.copy(alpha = 0.05f))
            .padding(horizontal = 10.dp, vertical = 8.dp)
    ) {
        Text(
            text = value,
            color = Color.White,
            fontSize = YTokens.TextTitle,
            fontWeight = FontWeight.Bold,
            maxLines = 1
        )
        Text(
            text = label,
            color = Color(0xFF9EA5B5),
            fontSize = 11.sp,
            maxLines = 1
        )
    }
}
