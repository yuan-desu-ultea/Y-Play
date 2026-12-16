package com.yplay.player.ui.screens

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yplay.player.data.XiTrueRank
import com.yplay.player.data.XiTrueSavedCard
import com.yplay.player.data.XiTrueSummary
import com.yplay.player.data.YPlaySettings
import com.yplay.player.media.rememberWebpThumbnailState
import com.yplay.player.ui.components.YAccentButton
import com.yplay.player.ui.components.YDivider
import com.yplay.player.ui.components.YFlatListRow
import com.yplay.player.ui.components.YGhostChip
import com.yplay.player.ui.components.YPlayWordmarkText
import com.yplay.player.ui.components.YSectionLabel
import com.yplay.player.ui.components.YToggleRow
import com.yplay.player.ui.components.yPressScaleClickable
import com.yplay.player.ui.icons.ChevronIcon
import com.yplay.player.ui.icons.PlayTriangleIcon
import com.yplay.player.ui.icons.SmallLockIcon
import com.yplay.player.ui.icons.YPlayBrandMark
import com.yplay.player.ui.icons.rememberReducedMotion
import com.yplay.player.ui.icons.rememberYHaptics
import com.yplay.player.ui.state.YPlayController
import com.yplay.player.ui.theme.LocalYPlayPalette
import com.yplay.player.ui.theme.YPlayPalette
import com.yplay.player.ui.theme.YTokens
import com.yplay.player.xitrue.PlainPlaceholderCodec
import com.yplay.player.xitrue.ShareAspectFormat
import com.yplay.player.xitrue.ShareStatOption
import com.yplay.player.xitrue.XiTrueExpiryMode
import com.yplay.player.xitrue.XiTrueQrCodec
import com.yplay.player.xitrue.XiTrueShareConfig
import com.yplay.player.xitrue.XiTrueSharePictureRenderer
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Immutable
data class XtTopPlayedPreview(
    val title: String,
    val sourceUrl: String,
    val thumbUrl: String,
    val isLocal: Boolean
)

/**
 * Approved Variation C XiTrue (XT Card) sheet refined per visual review:
 * - #000000 top obsidian stage + clean Y PLAY brand wordmark + "Scan a card" pill
 * - 1.58:1 gyro-glint foil card: thin sans-serif user name, Tier Rank badge (no square tile),
 *   what & when peak activity summary, square most-played media thumbnail, and tight left-aligned stats
 * - Elevated #0E0E12 drawer: tier progress bar, bold "Card skins" heading, lock icon + hover tooltip
 *   on locked skins, animated session Pie/Donut chart on open, collapsed "All stats", Instagram PNG share,
 *   and collapsible private `.html` card flow.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun XiTrueCardSheetHost(
    visible: Boolean,
    summary: XiTrueSummary,
    settings: YPlaySettings,
    savedCards: List<XiTrueSavedCard>,
    controller: YPlayController,
    onDismiss: () -> Unit,
    topPlayedItem: XtTopPlayedPreview? = null
) {
    if (!visible) return

    val p = LocalYPlayPalette.current
    val ctx = LocalContext.current
    val haptics = rememberYHaptics()
    val reducedMotion = rememberReducedMotion()
    var selectedExpiry by remember { mutableStateOf(XiTrueExpiryMode.HOURS_24) }
    var showAllStats by remember { mutableStateOf(false) }
    var showPrivateCardOptions by remember { mutableStateOf(false) }
    var showQrPreview by remember { mutableStateOf(false) }
    var showRenameDialog by remember { mutableStateOf(false) }
    var showSharePictureSheet by remember { mutableStateOf(false) }
    var lockedSkinHoverMsg by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(lockedSkinHoverMsg) {
        if (lockedSkinHoverMsg != null) {
            delay(2600L)
            lockedSkinHoverMsg = null
        }
    }

    val memberSinceLabel = remember(ctx) {
        val ms = runCatching {
            @Suppress("DEPRECATION")
            ctx.packageManager.getPackageInfo(ctx.packageName, 0).firstInstallTime
        }.getOrDefault(System.currentTimeMillis())
        SimpleDateFormat("MMM yyyy", Locale.US).format(Date(ms))
    }

    var tiltX by remember { mutableFloatStateOf(0f) }
    var tiltY by remember { mutableFloatStateOf(0f) }

    DisposableEffect(visible, reducedMotion) {
        if (!visible || reducedMotion) {
            tiltX = 0f
            tiltY = 0f
            return@DisposableEffect onDispose {}
        }
        val sm = ctx.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        val gyro = sm?.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
            ?: sm?.getDefaultSensor(Sensor.TYPE_GAME_ROTATION_VECTOR)
        if (sm == null || gyro == null) {
            return@DisposableEffect onDispose {}
        }
        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent?) {
                val vals = event?.values ?: return
                if (vals.size >= 2) {
                    tiltX = (vals[1] * 26f).coerceIn(-11f, 11f)
                    tiltY = (vals[0] * 26f).coerceIn(-11f, 11f)
                }
            }
            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }
        sm.registerListener(listener, gyro, SensorManager.SENSOR_DELAY_UI)
        onDispose { sm.unregisterListener(listener) }
    }

    val xtPalette = remember(p.accent) { YPlayPalette.dark(p.accent) }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Color.Black,
        dragHandle = null
    ) {
        CompositionLocalProvider(LocalYPlayPalette provides xtPalette) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color.Black)
                    .verticalScroll(rememberScrollState())
            ) {
                // Top Stage (#000000): Y PLAY + inline logo header, "Scan a card", and 1.58:1 Oblique Foil Card
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color.Black)
                        .padding(horizontal = YTokens.Space16, vertical = YTokens.Space16),
                    verticalArrangement = Arrangement.spacedBy(YTokens.Space12)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                YPlayBrandMark(
                                    modifier = Modifier.size(20.dp),
                                    accent = xtPalette.accent,
                                    showBadgeBackdrop = false
                                )
                                YPlayWordmarkText(fontSize = 20.sp)
                            }
                            Text(
                                text = "Offline milestone card",
                                color = Color(0xFF9EA5B5),
                                fontSize = YTokens.TextCaption
                            )
                        }
                        YGhostChip(
                            label = "Scan a card",
                            onClick = {
                                onDismiss()
                                controller.setShowXiTrueScanner(true)
                            }
                        )
                    }

                    // Single 1.58:1 Hero Foil XT Card
                    val holoShape = RoundedCornerShape(YTokens.RadiusOuter)
                    val (gradTop, gradBottom) = xtSkinColors(settings.selectedXtSkin)
                    val topPlayedBmp by rememberWebpThumbnailState(
                        sourceUrl = topPlayedItem?.sourceUrl.orEmpty(),
                        thumbUrl = topPlayedItem?.thumbUrl.orEmpty(),
                        isLocal = topPlayedItem?.isLocal ?: false
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(1.58f)
                            .graphicsLayer {
                                if (!reducedMotion) {
                                    rotationY = tiltX
                                    rotationX = -tiltY * 0.55f
                                    cameraDistance = 15f * density
                                }
                            }
                            .clip(holoShape)
                            .background(Brush.linearGradient(listOf(gradTop, gradBottom)))
                            .background(
                                Brush.linearGradient(
                                    colors = listOf(
                                        Color.Transparent,
                                        Color.White.copy(alpha = 0.08f),
                                        xtPalette.accent.copy(alpha = 0.24f),
                                        Color.Transparent
                                    ),
                                    start = Offset(40f + tiltX * 26f, 20f + tiltY * 14f),
                                    end = Offset(520f + tiltX * 26f, 380f + tiltY * 14f)
                                )
                            )
                            .border(1.dp, xtPalette.accent.copy(alpha = 0.44f), holoShape)
                            .padding(YTokens.Space16)
                    ) {
                        Column(
                            modifier = Modifier.fillMaxSize(),
                            verticalArrangement = Arrangement.SpaceBetween
                        ) {
                            // Top row: Thin Sans-Serif Name (left) + Tier Rank number badge only (right)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.Top
                            ) {
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clickable { showRenameDialog = true }
                                ) {
                                    Text(
                                        text = settings.xitrueDisplayName.ifBlank { "Add your name" },
                                        color = Color.White,
                                        fontSize = 18.sp,
                                        fontFamily = FontFamily.SansSerif,
                                        fontWeight = FontWeight.Light,
                                        letterSpacing = 0.2.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "Member since $memberSinceLabel",
                                        color = Color(0xFFB5BBC9),
                                        fontSize = 11.sp,
                                        maxLines = 1
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .background(xtPalette.accent)
                                        .padding(horizontal = 10.dp, vertical = 4.dp)
                                ) {
                                    Text(
                                        text = "Tier #${summary.rank.ordinal + 1} · ${summary.rankScore} XT",
                                        color = Color.White,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        style = TextStyle(fontFeatureSettings = "tnum")
                                    )
                                }
                            }

                            // Center row: Tier & Active Window summary (left) + Square Most-Played Thumbnail (right)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(YTokens.Space12)
                            ) {
                                Row(
                                    modifier = Modifier.weight(1f),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    XtRankCrest(
                                        tierOrdinal = summary.rank.ordinal,
                                        accent = xtPalette.accent,
                                        modifier = Modifier.size(34.dp)
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = summary.rank.displayName,
                                            color = Color.White,
                                            fontSize = 24.sp,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1
                                        )
                                        Text(
                                            text = summary.mostActiveLine(),
                                            color = Color(0xFFD5DAE4),
                                            fontSize = 11.sp,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(62.dp)
                                            .clip(RoundedCornerShape(14.dp))
                                            .background(Color.White.copy(alpha = 0.06f))
                                            .border(1.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(14.dp)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        if (topPlayedBmp != null) {
                                            Image(
                                                bitmap = topPlayedBmp!!,
                                                contentDescription = topPlayedItem?.title ?: "Most played media",
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier.fillMaxSize()
                                            )
                                        } else {
                                            PlayTriangleIcon(size = 20.dp, tint = xtPalette.accentText)
                                        }
                                    }
                                    Text(
                                        text = if (topPlayedItem != null) "Top played" else "No plays yet",
                                        color = Color(0xFF9EA5B5),
                                        fontSize = 9.sp,
                                        maxLines = 1
                                    )
                                }
                            }

                            // Bottom 3 stats placed closer together & aligned left
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(24.dp),
                                verticalAlignment = Alignment.Bottom
                            ) {
                                XtCardStatColumn("WATCH", summary.formattedHoursDecimal())
                                XtCardStatColumn("STREAK", "${summary.streakDays}d")
                                XtCardStatColumn("PLAYS", "${summary.playsCount}")
                            }
                        }
                    }
                }

                // Elevated #0E0E12 Drawer Sheet Below Stage
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(topStart = YTokens.RadiusOuter, topEnd = YTokens.RadiusOuter))
                        .background(Color(0xFF0E0E12))
                        .border(
                            width = 1.dp,
                            color = Color.White.copy(alpha = 0.08f),
                            shape = RoundedCornerShape(topStart = YTokens.RadiusOuter, topEnd = YTokens.RadiusOuter)
                        )
                        .padding(horizontal = YTokens.Space16, vertical = YTokens.Space16),
                    verticalArrangement = Arrangement.spacedBy(YTokens.Space16)
                ) {
                    // Single Tier Progress Bar + Plain Unlock Line
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        val next = summary.nextRank
                        Text(
                            text = if (next != null) {
                                "${summary.rankScore} / ${next.minScore} to Tier #${next.ordinal + 1} ${next.displayName}"
                            } else {
                                "Tier #5 Legend unlocked (${summary.rankScore} XT)"
                            },
                            color = Color.White,
                            fontSize = YTokens.TextBody,
                            fontWeight = FontWeight.SemiBold,
                            style = TextStyle(fontFeatureSettings = "tnum")
                        )
                        LinearProgressIndicator(
                            progress = { if (next != null) summary.rankProgressFraction else 1f },
                            color = xtPalette.accent,
                            trackColor = Color.White.copy(alpha = 0.12f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(5.dp)
                                .clip(CircleShape)
                        )
                        Text(
                            text = next?.let { "Unlocks ${it.unlockLabel}" } ?: "All XT card skins unlocked",
                            color = Color(0xFF9EA5B5),
                            fontSize = YTokens.TextCaption
                        )
                    }

                    // Card Skins (Bold heading + Lock badge on locked skins + in-card hover tooltip)
                    Column(verticalArrangement = Arrangement.spacedBy(YTokens.Space8)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Card skins",
                                color = Color.White,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        AnimatedVisibility(
                            visible = lockedSkinHoverMsg != null,
                            enter = fadeIn(),
                            exit = fadeOut()
                        ) {
                            lockedSkinHoverMsg?.let { msg ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(YTokens.RadiusChip))
                                        .background(xtPalette.accentSoft)
                                        .border(1.dp, xtPalette.accent.copy(alpha = 0.45f), RoundedCornerShape(YTokens.RadiusChip))
                                        .padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    SmallLockIcon(size = 14.dp, tint = xtPalette.accentText, contentDescription = null)
                                    Text(
                                        text = msg,
                                        color = Color.White,
                                        fontSize = YTokens.TextCaption,
                                        fontWeight = FontWeight.Medium
                                    )
                                }
                            }
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(YTokens.Space8)
                        ) {
                            XiTrueRank.entries.forEach { tier ->
                                val unlocked = summary.rank.ordinal >= tier.ordinal
                                val selected = settings.selectedXtSkin == tier.skinId
                                val (sTop, sBot) = xtSkinColors(tier.skinId)
                                Box(
                                    modifier = Modifier
                                        .width(92.dp)
                                        .aspectRatio(1.58f)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(Brush.linearGradient(listOf(sTop, sBot)))
                                        .border(
                                            width = if (selected) 2.dp else 1.dp,
                                            color = if (selected) xtPalette.accent else Color.White.copy(alpha = 0.14f),
                                            shape = RoundedCornerShape(10.dp)
                                        )
                                        .yPressScaleClickable {
                                            if (unlocked) {
                                                lockedSkinHoverMsg = null
                                                controller.settingsStore.update { it.copy(selectedXtSkin = tier.skinId) }
                                            } else {
                                                haptics.tick()
                                                val needed = (tier.minScore - summary.rankScore).coerceAtLeast(1)
                                                lockedSkinHoverMsg =
                                                    "Locked · Reach Tier #${tier.ordinal + 1} (${tier.displayName}, $needed XT left) to unlock"
                                            }
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (unlocked) {
                                        Text(
                                            text = tier.displayName,
                                            color = Color.White,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    } else {
                                        Column(
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.spacedBy(3.dp)
                                        ) {
                                            SmallLockIcon(
                                                size = 13.dp,
                                                tint = Color(0xFFB5BBC9),
                                                contentDescription = "Locked skin ${tier.displayName}"
                                            )
                                            Text(
                                                text = "${tier.minScore} XT",
                                                color = Color(0xFF9EA5B5),
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Animated Session Breakdown Pie / Donut Chart Infographic (sweeps open on launch)
                    XtAnimatedSessionPieSection(
                        summary = summary,
                        accent = xtPalette.accent,
                        accentSoft = xtPalette.accentText,
                        reducedMotion = reducedMotion
                    )

                    // Collapsible "All stats" Row
                    Column {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = YTokens.TouchTargetMin)
                                .clip(RoundedCornerShape(YTokens.RadiusInner))
                                .clickable { showAllStats = !showAllStats }
                                .padding(vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "All stats",
                                color = Color.White,
                                fontSize = YTokens.TextBody,
                                fontWeight = FontWeight.SemiBold
                            )
                            ChevronIcon(down = showAllStats, tint = Color(0xFF9EA5B5))
                        }
                        AnimatedVisibility(visible = showAllStats) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 6.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                XtQuestRow("Total listening & video", summary.formattedTotalTime())
                                XtQuestRow("Play streak", "${summary.streakDays} days")
                                XtQuestRow("Offline library", "${summary.offlineVaultCount} items")
                                XtQuestRow("Interactions logged", "${summary.tapsCount} taps · ${summary.activeDaysCount} active days")
                                if (summary.sourceShares.isNotEmpty()) {
                                    Spacer(Modifier.height(4.dp))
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
                                                modifier = Modifier.width(88.dp),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Box(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .height(4.dp)
                                                    .clip(CircleShape)
                                                    .background(Color.White.copy(alpha = 0.12f))
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .fillMaxWidth(frac.coerceIn(0.06f, 1f))
                                                        .height(4.dp)
                                                        .clip(CircleShape)
                                                        .background(xtPalette.accent)
                                                )
                                            }
                                        }
                                    }
                                }
                                if (savedCards.isNotEmpty()) {
                                    YDivider()
                                    YSectionLabel("Saved cards (${savedCards.size})")
                                    savedCards.take(8).forEach { saved ->
                                        YFlatListRow(
                                            title = "${saved.ownerName} · ${saved.rankName}",
                                            subtitle = "${saved.rankScore} XT",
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
                                                        label = "Remove",
                                                        onClick = { controller.dataRepo.deleteSavedXtCard(saved.cardId) }
                                                    )
                                                }
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Primary Red CTA -> Share to Instagram PNG preview sheet (Part G4)
                    YAccentButton(
                        text = "Share to Instagram",
                        modifier = Modifier.fillMaxWidth(),
                        onClick = { showSharePictureSheet = true }
                    )

                    // Collapsible Secondary Action -> Send private card (.html + silent expiry)
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = YTokens.TouchTargetMin)
                                .clip(RoundedCornerShape(YTokens.RadiusInner))
                                .border(1.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(YTokens.RadiusInner))
                                .clickable { showPrivateCardOptions = !showPrivateCardOptions }
                                .padding(horizontal = YTokens.Space16, vertical = 12.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = if (showPrivateCardOptions) "Hide private card options" else "Send private card (.html)",
                                color = Color.White,
                                fontSize = YTokens.TextBody,
                                fontWeight = FontWeight.Medium
                            )
                        }
                        AnimatedVisibility(visible = showPrivateCardOptions) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 4.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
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
                                    YGhostChip(
                                        label = "Share .html",
                                        selected = true,
                                        onClick = { controller.shareXiTrueCardHtml(summary, selectedExpiry) }
                                    )
                                    YGhostChip(
                                        label = if (showQrPreview) "Hide QR" else "Show QR",
                                        selected = showQrPreview,
                                        onClick = { showQrPreview = !showQrPreview }
                                    )
                                }
                                if (showQrPreview) {
                                    val qrBmp = remember(summary.rankScore, selectedExpiry, settings.xitrueDisplayName) {
                                        val payload = controller.buildXiTruePayload(summary, selectedExpiry)
                                        XiTrueQrCodec.buildQrBitmap(PlainPlaceholderCodec.toDeepLink(payload), sizePx = 380)
                                    }
                                    if (qrBmp != null) {
                                        Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                                            Image(
                                                bitmap = qrBmp.asImageBitmap(),
                                                contentDescription = "Private XiTrue QR code",
                                                modifier = Modifier
                                                    .size(180.dp)
                                                    .clip(RoundedCornerShape(YTokens.RadiusInner))
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Honest privacy footer
                    Text(
                        text = "Offline counters only. Never logs links, titles, or watch history.",
                        color = Color(0xFF7D8494),
                        fontSize = YTokens.TextCaption
                    )
                    Spacer(Modifier.height(YTokens.Space12))
                }
            }
        }
    }

    if (showRenameDialog) {
        var nameInput by remember { mutableStateOf(settings.xitrueDisplayName) }
        AlertDialog(
            onDismissRequest = { showRenameDialog = false },
            title = { Text("Card name") },
            text = {
                OutlinedTextField(
                    value = nameInput,
                    onValueChange = { nameInput = it.take(28) },
                    singleLine = true,
                    label = { Text("Display name") }
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        controller.settingsStore.update { it.copy(xitrueDisplayName = nameInput) }
                        showRenameDialog = false
                    }
                ) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { showRenameDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showSharePictureSheet) {
        XiTrueInstagramShareSheet(
            summary = summary,
            settings = settings,
            memberSinceLabel = memberSinceLabel,
            controller = controller,
            onDismiss = { showSharePictureSheet = false }
        )
    }
}

@Composable
private fun XtAnimatedSessionPieSection(
    summary: XiTrueSummary,
    accent: Color,
    accentSoft: Color,
    reducedMotion: Boolean
) {
    val sweepProgress = remember { Animatable(if (reducedMotion) 1f else 0f) }
    LaunchedEffect(reducedMotion) {
        if (reducedMotion) {
            sweepProgress.snapTo(1f)
        } else {
            sweepProgress.snapTo(0f)
            sweepProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 680, easing = FastOutSlowInEasing)
            )
        }
    }

    val vidMin = summary.videoMinutes.coerceAtLeast(0L)
    val audMin = summary.audioMinutes.coerceAtLeast(0L)
    val bgMin = summary.backgroundMinutes.coerceAtLeast(0L)
    val denom = (vidMin + audMin).coerceAtLeast(1L).toFloat()
    val videoFrac = if (vidMin + audMin > 0L) vidMin / denom else 0f
    val audioFrac = if (vidMin + audMin > 0L) audMin / denom else 0f
    val videoPct = (100 - summary.audioSharePct).coerceIn(0, 100)
    val audioPct = summary.audioSharePct.coerceIn(0, 100)
    val slateCol = Color(0xFF4B5565)

    Column(verticalArrangement = Arrangement.spacedBy(YTokens.Space8)) {
        Text(
            text = "Session mix",
            color = Color.White,
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(YTokens.RadiusInner))
                .background(Color.White.copy(alpha = 0.04f))
                .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(YTokens.RadiusInner))
                .padding(YTokens.Space12),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(YTokens.Space16)
        ) {
            Box(
                modifier = Modifier.size(96.dp),
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val strokeW = 14.dp.toPx()
                    val inset = strokeW * 0.5f + 2.dp.toPx()
                    val arcSize = Size(size.width - inset * 2f, size.height - inset * 2f)
                    val topLeft = Offset(inset, inset)
                    val maxSweep = 360f * sweepProgress.value

                    // Track ring
                    drawArc(
                        color = Color.White.copy(alpha = 0.08f),
                        startAngle = 0f,
                        sweepAngle = 360f,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = strokeW, cap = StrokeCap.Butt)
                    )

                    if (vidMin + audMin > 0L) {
                        val videoSweep = maxSweep * videoFrac
                        val audioSweep = maxSweep * audioFrac
                        if (videoSweep > 0.5f) {
                            drawArc(
                                color = accent,
                                startAngle = -90f,
                                sweepAngle = videoSweep,
                                useCenter = false,
                                topLeft = topLeft,
                                size = arcSize,
                                style = Stroke(width = strokeW, cap = StrokeCap.Butt)
                            )
                        }
                        if (audioSweep > 0.5f) {
                            drawArc(
                                color = accentSoft,
                                startAngle = -90f + videoSweep,
                                sweepAngle = audioSweep,
                                useCenter = false,
                                topLeft = topLeft,
                                size = arcSize,
                                style = Stroke(width = strokeW, cap = StrokeCap.Butt)
                            )
                        }
                    } else {
                        drawArc(
                            color = slateCol,
                            startAngle = -90f,
                            sweepAngle = maxSweep,
                            useCenter = false,
                            topLeft = topLeft,
                            size = arcSize,
                            style = Stroke(width = strokeW, cap = StrokeCap.Round)
                        )
                    }
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = summary.formattedTotalTime(),
                        color = Color.White,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        style = TextStyle(fontFeatureSettings = "tnum")
                    )
                    Text(
                        text = "TIME",
                        color = Color(0xFF9EA5B5),
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                XtPieLegendRow(
                    dotColor = accent,
                    label = "Video",
                    value = "${vidMin}m · $videoPct%"
                )
                XtPieLegendRow(
                    dotColor = accentSoft,
                    label = "Audio",
                    value = "${audMin}m · $audioPct%"
                )
                XtPieLegendRow(
                    dotColor = slateCol,
                    label = "Background",
                    value = "${bgMin}m"
                )
                Text(
                    text = "${summary.streakDays}d streak · ${summary.activeDaysCount} active days",
                    color = Color(0xFF9EA5B5),
                    fontSize = 11.sp
                )
            }
        }
    }
}

@Composable
private fun XtPieLegendRow(
    dotColor: Color,
    label: String,
    value: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(dotColor)
            )
            Text(label, color = Color(0xFFD5DAE4), fontSize = YTokens.TextCaption)
        }
        Text(
            text = value,
            color = Color.White,
            fontSize = YTokens.TextCaption,
            fontWeight = FontWeight.SemiBold,
            style = TextStyle(fontFeatureSettings = "tnum")
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun XiTrueInstagramShareSheet(
    summary: XiTrueSummary,
    settings: YPlaySettings,
    memberSinceLabel: String,
    controller: YPlayController,
    onDismiss: () -> Unit
) {
    val p = LocalYPlayPalette.current
    var aspect by remember { mutableStateOf(ShareAspectFormat.STORY_9_16) }
    var showName by remember { mutableStateOf(true) }
    var selectedStats by remember {
        mutableStateOf(
            listOf(ShareStatOption.WATCH, ShareStatOption.STREAK, ShareStatOption.PLAYS)
        )
    }
    val config = remember(aspect, showName, selectedStats, settings.selectedXtSkin, memberSinceLabel) {
        XiTrueShareConfig(
            aspect = aspect,
            showDisplayName = showName,
            selectedStats = selectedStats,
            skinId = settings.selectedXtSkin,
            memberSinceLabel = memberSinceLabel
        )
    }
    val previewBmp = remember(config, summary.rankScore, settings.xitrueDisplayName) {
        XiTrueSharePictureRenderer.renderBitmap(
            summary = summary,
            displayName = settings.xitrueDisplayName,
            config = config
        )
    }

    val xtPalette = remember(p.accent) { YPlayPalette.dark(p.accent) }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Color(0xFF0E0E12)
    ) {
        CompositionLocalProvider(LocalYPlayPalette provides xtPalette) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = YTokens.Space16, vertical = YTokens.Space12),
                verticalArrangement = Arrangement.spacedBy(YTokens.Space12)
            ) {
                Text(
                    text = "Share card image",
                    color = Color.White,
                    fontSize = YTokens.TextDisplay,
                    fontWeight = FontWeight.Bold
                )

                Row(horizontalArrangement = Arrangement.spacedBy(YTokens.Space8)) {
                    ShareAspectFormat.entries.forEach { fmt ->
                        YGhostChip(
                            label = fmt.label,
                            selected = aspect == fmt,
                            onClick = { aspect = fmt }
                        )
                    }
                }

                // Live PNG Preview
                Box(
                    modifier = Modifier.fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    val aspectRatio = aspect.widthPx.toFloat() / aspect.heightPx.toFloat()
                    Image(
                        bitmap = previewBmp.asImageBitmap(),
                        contentDescription = "Share card preview",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .width(if (aspect == ShareAspectFormat.STORY_9_16) 190.dp else 240.dp)
                            .aspectRatio(aspectRatio)
                            .clip(RoundedCornerShape(YTokens.RadiusInner))
                            .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(YTokens.RadiusInner))
                    )
                }

                YToggleRow(
                    title = "Show name on card",
                    checked = showName,
                    onCheckedChange = { showName = it }
                )

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Stats shown (up to 3)",
                        color = Color(0xFF9EA5B5),
                        fontSize = YTokens.TextCaption
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ShareStatOption.entries.forEach { opt ->
                            val active = opt in selectedStats
                            YGhostChip(
                                label = opt.label,
                                selected = active,
                                onClick = {
                                    selectedStats = if (active) {
                                        if (selectedStats.size > 1) selectedStats - opt else selectedStats
                                    } else {
                                        if (selectedStats.size < XiTrueShareConfig.MAX_SHARED_STATS) {
                                            selectedStats + opt
                                        } else {
                                            selectedStats.drop(1) + opt
                                        }
                                    }
                                }
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(YTokens.Space8)
                ) {
                    YAccentButton(
                        text = "Share PNG",
                        modifier = Modifier.weight(1f),
                        onClick = { controller.shareXiTruePicture(summary, config) }
                    )
                    YGhostChip(
                        label = "Save image",
                        onClick = { controller.saveXiTruePictureToGallery(summary, config) }
                    )
                }

                Text(
                    text = "Shared PNG pictures stay visible wherever you post them and never self-destruct.",
                    color = Color(0xFF7D8494),
                    fontSize = YTokens.TextCaption
                )
                Spacer(Modifier.height(YTokens.Space12))
            }
        }
    }
}

@Composable
private fun XtCardStatColumn(label: String, value: String) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = value,
            color = Color.White,
            fontSize = YTokens.TextTitle,
            fontWeight = FontWeight.Bold,
            style = TextStyle(fontFeatureSettings = "tnum")
        )
        Text(
            text = label,
            color = Color(0xFF9EA5B5),
            fontSize = 10.sp,
            fontWeight = FontWeight.Medium
        )
    }
}

@Composable
private fun XtQuestRow(label: String, value: String) {
    Column {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(label, color = Color(0xFFD5DAE4), fontSize = YTokens.TextBody)
            Text(
                text = value,
                color = Color.White,
                fontSize = YTokens.TextBody,
                fontWeight = FontWeight.SemiBold,
                style = TextStyle(fontFeatureSettings = "tnum")
            )
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(0.5.dp)
                .background(Color.White.copy(alpha = 0.08f))
        )
    }
}

@Composable
private fun XtRankCrest(
    tierOrdinal: Int,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val s = size.minDimension / 24f
        val stroke = Stroke(width = 1.9f * s, cap = StrokeCap.Round, join = StrokeJoin.Round)
        val sides = when (tierOrdinal) {
            0 -> 4
            1 -> 5
            2 -> 6
            3 -> 7
            else -> 8
        }
        val cx = size.width * 0.5f
        val cy = size.height * 0.5f
        val r = size.minDimension * 0.42f
        val path = Path()
        for (i in 0 until sides) {
            val angle = -Math.PI / 2.0 + i * (2.0 * Math.PI / sides)
            val x = cx + (r * kotlin.math.cos(angle)).toFloat()
            val y = cy + (r * kotlin.math.sin(angle)).toFloat()
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        path.close()
        drawPath(path, color = accent.copy(alpha = 0.24f))
        drawPath(path, color = accent, style = stroke)
        if (tierOrdinal >= 2) {
            drawCircle(color = Color.White, radius = 2.6f * s, center = Offset(cx, cy))
        }
    }
}

private fun xtSkinColors(skinId: String): Pair<Color, Color> = when (skinId) {
    "carmine_foil" -> Color(0xFF2B080E) to Color(0xFF0A0A0E)
    "crimson_mesh" -> Color(0xFF350910) to Color(0xFF0D0608)
    "noir_line" -> Color(0xFF191A22) to Color(0xFF09090D)
    "royal_sigil" -> Color(0xFF420A15) to Color(0xFF12060B)
    else -> Color(0xFF15161D) to Color(0xFF08080C)
}
