package com.yplay.player.ui.screens

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import com.yplay.player.BuildConfig
import com.yplay.player.data.XithruSummary
import com.yplay.player.ui.components.YAccentButton
import com.yplay.player.ui.components.YMatteCard
import com.yplay.player.ui.components.YSecondaryPill
import com.yplay.player.ui.icons.ChevronIcon
import com.yplay.player.ui.icons.rememberYHaptics
import com.yplay.player.ui.theme.LocalYPlayPalette
import java.io.File
import java.io.FileOutputStream

/**
 * Compact zero-idle-CPU live pill shown on Home opening the swipeable Xithru Wrapped deck.
 */
@Composable
fun XithruHomePill(
    summary: XithruSummary,
    onOpenRecap: () -> Unit,
    modifier: Modifier = Modifier
) {
    val p = LocalYPlayPalette.current
    YMatteCard(
        modifier = modifier,
        cornerRadius = 22.dp,
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        onClick = onOpenRecap
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(p.accentSoft)
                            .padding(horizontal = 8.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = "XITHRU RECAP",
                            color = p.accentText,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.8.sp
                        )
                    }
                    if (summary.streakDays > 0) {
                        Text(
                            text = "${summary.streakDays}d streak",
                            color = p.success,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
                Text(
                    text = if (summary.totalMinutes > 0L) {
                        "${summary.formattedTotalTime()} watched · Top: ${summary.topSource}"
                    } else {
                        "Your personal playback recap (${summary.offlineVaultCount} offline)"
                    },
                    color = p.textPrimary,
                    style = MaterialTheme.typography.titleMedium
                )
                Text(
                    text = "${summary.personaTitle} · Today ${summary.todayMinutes}m",
                    color = p.textSecondary,
                    fontSize = 12.sp
                )
            }
            ChevronIcon(tint = p.textMuted)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun XithruRecapSheetHost(
    visible: Boolean,
    summary: XithruSummary,
    bugCode: String,
    onDismiss: () -> Unit
) {
    if (!visible) return
    val p = LocalYPlayPalette.current
    val ctx = LocalContext.current
    val haptics = rememberYHaptics()
    val pagerState = rememberPagerState(pageCount = { 3 })

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = p.surfaceSolid
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("Xithru Recap", color = p.textPrimary, style = MaterialTheme.typography.headlineSmall)
                    Text("100% on-device playback wrap", color = p.textSecondary, fontSize = 12.sp)
                }
                Text(
                    text = bugCode,
                    color = p.accentText,
                    fontSize = 12.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold
                )
            }

            HorizontalPager(
                state = pagerState,
                pageSpacing = 12.dp,
                modifier = Modifier.fillMaxWidth()
            ) { page ->
                val grad = when (page) {
                    0 -> Brush.linearGradient(listOf(Color(0xFF17171F), Color(0xFF9E1128)))
                    1 -> Brush.linearGradient(listOf(Color(0xFF0E1B2B), Color(0xFF1D4ED8)))
                    else -> Brush.linearGradient(listOf(Color(0xFF1A1423), Color(0xFF7C3AED)))
                }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(258.dp)
                        .clip(RoundedCornerShape(26.dp))
                        .background(grad)
                        .border(1.dp, Color.White.copy(alpha = 0.20f), RoundedCornerShape(26.dp))
                        .padding(20.dp),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    when (page) {
                        0 -> {
                            Text("01 · PLAYTIME & RHYTHM", color = Color.White.copy(alpha = 0.72f), fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                            Column {
                                Text(summary.formattedTotalTime(), color = Color.White, fontSize = 36.sp, fontWeight = FontWeight.ExtraBold)
                                Text("Active playback recorded across Y Play", color = Color.White.copy(alpha = 0.78f), fontSize = 13.sp)
                            }
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Column {
                                    Text("${summary.videoMinutes}m video", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                                    Text("${summary.audioMinutes}m screen-off audio", color = Color.White.copy(alpha = 0.75f), fontSize = 12.sp)
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    Text("${summary.streakDays} Days", color = Color(0xFF6EE7B7), fontSize = 14.sp, fontWeight = FontWeight.Bold)
                                    Text(summary.peakWindowLabel, color = Color.White.copy(alpha = 0.75f), fontSize = 12.sp)
                                }
                            }
                        }
                        1 -> {
                            Text("02 · TOP SOURCE & VAULT", color = Color.White.copy(alpha = 0.72f), fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                            Column {
                                Text(summary.topSource, color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.ExtraBold)
                                Text("Your most active platform on Y Play", color = Color.White.copy(alpha = 0.78f), fontSize = 13.sp)
                            }
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Column {
                                    Text("${summary.sessionsCount} sessions", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                                    Text("${summary.completedCount} completed", color = Color.White.copy(alpha = 0.75f), fontSize = 12.sp)
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    Text("${summary.offlineVaultCount} offline files", color = Color(0xFF93C5FD), fontSize = 14.sp, fontWeight = FontWeight.Bold)
                                    Text("${summary.playlistsCount} playlists", color = Color.White.copy(alpha = 0.75f), fontSize = 12.sp)
                                }
                            }
                        }
                        else -> {
                            Text("03 · YOUR PERSONA", color = Color.White.copy(alpha = 0.72f), fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                            Column {
                                Text(summary.personaTitle, color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.ExtraBold)
                                Spacer(Modifier.height(6.dp))
                                Text(summary.personaTagline, color = Color.White.copy(alpha = 0.85f), fontSize = 13.sp, lineHeight = 18.sp)
                            }
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("Today: ${summary.todayMinutes} min", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                Text("Audio share: ${summary.audioSharePct}%", color = Color.White.copy(alpha = 0.8f), fontSize = 12.sp)
                            }
                        }
                    }
                }
            }

            // Pager dots
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                repeat(3) { idx ->
                    val active = pagerState.currentPage == idx
                    Box(
                        modifier = Modifier
                            .size(width = if (active) 20.dp else 7.dp, height = 7.dp)
                            .clip(CircleShape)
                            .background(if (active) p.accent else p.border)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                YAccentButton(
                    text = "Share Xithru Card",
                    modifier = Modifier.weight(1f),
                    onClick = {
                        haptics.confirm()
                        runCatching {
                            val file = renderXithruSharePng(ctx, summary)
                            val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.fileprovider", file)
                            val send = Intent(Intent.ACTION_SEND).apply {
                                type = "image/png"
                                putExtra(Intent.EXTRA_STREAM, uri)
                                putExtra(Intent.EXTRA_TEXT, "My Y Play Xithru Recap: ${summary.formattedTotalTime()} • ${summary.personaTitle}")
                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            }
                            ctx.startActivity(Intent.createChooser(send, "Share Xithru Recap"))
                        }
                    }
                )
                YSecondaryPill(
                    text = "Done",
                    onClick = {
                        haptics.click()
                        onDismiss()
                    }
                )
            }
            Spacer(Modifier.height(14.dp))
        }
    }
}

private fun renderXithruSharePng(context: Context, summary: XithruSummary): File {
    val w = 900
    val h = 1160
    val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bmp)
    val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = LinearGradient(
            0f, 0f, w.toFloat(), h.toFloat(),
            intArrayOf(0xFF0E0E14.toInt(), 0xFF7B0C1E.toInt(), 0xFFD92638.toInt()),
            null,
            Shader.TileMode.CLAMP
        )
    }
    canvas.drawRoundRect(RectF(0f, 0f, w.toFloat(), h.toFloat()), 56f, 56f, bgPaint)

    val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x16FFFFFF }
    var dy = 40f
    while (dy < h - 30f) {
        var dx = 40f
        while (dx < w - 30f) {
            canvas.drawCircle(dx, dy, 2.6f, dotPaint)
            dx += 34f
        }
        dy += 34f
    }

    val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFFFFFFF.toInt()
        textSize = 72f
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }
    val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xCCFFFFFF.toInt()
        textSize = 34f
    }
    val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFFFB4BE.toInt()
        textSize = 26f
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }

    canvas.drawText("Y PLAY · XITHRU RECAP", 68f, 118f, labelPaint)
    canvas.drawText(summary.formattedTotalTime(), 68f, 260f, titlePaint)
    canvas.drawText("Total active playtime", 68f, 315f, subPaint)

    canvas.drawText("PERSONA", 68f, 440f, labelPaint)
    canvas.drawText(summary.personaTitle, 68f, 515f, titlePaint.apply { textSize = 54f })
    canvas.drawText(summary.personaTagline, 68f, 570f, subPaint)

    canvas.drawText("TOP PLATFORM", 68f, 700f, labelPaint)
    canvas.drawText(summary.topSource, 68f, 765f, titlePaint)

    canvas.drawText("${summary.streakDays}-day streak · ${summary.audioSharePct}% audio · ${summary.offlineVaultCount} offline", 68f, 920f, subPaint)
    canvas.drawText("Y Play v${BuildConfig.VERSION_NAME}", 68f, 1085f, labelPaint)

    val exportsDir = File(context.cacheDir, "exports").apply { mkdirs() }
    val outFile = File(exportsDir, "xithru_recap_card.png")
    FileOutputStream(outFile).use { fos ->
        bmp.compress(Bitmap.CompressFormat.PNG, 96, fos)
    }
    bmp.recycle()
    return outFile
}
