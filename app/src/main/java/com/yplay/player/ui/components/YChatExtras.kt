package com.yplay.player.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yplay.player.ui.icons.YAnimatedEqBars
import com.yplay.player.ui.icons.YPlayBrandWordmark
import com.yplay.player.ui.icons.YReactionBurstIcon
import com.yplay.player.ui.icons.YReactionKind
import com.yplay.player.ui.icons.YSpring
import com.yplay.player.ui.icons.YSpringFeel
import com.yplay.player.ui.theme.LocalYPlayPalette

/** Pure-Kotlin chat timestamp parser (`@ 02:14` clickable chips; KMP `commonMain`-ready). */
data class YChatTextSegment(val text: String, val timestampSec: Long? = null)

fun parseChatTimestamps(raw: String): List<YChatTextSegment> {
    if (raw.isEmpty()) return emptyList()
    val regex = Regex("""\b(\d{1,2}):([0-5]\d)\b""")
    val out = mutableListOf<YChatTextSegment>()
    var cursor = 0
    for (m in regex.findAll(raw)) {
        if (m.range.first > cursor) {
            out.add(YChatTextSegment(raw.substring(cursor, m.range.first)))
        }
        val min = m.groupValues[1].toLongOrNull() ?: 0L
        val sec = m.groupValues[2].toLongOrNull() ?: 0L
        out.add(YChatTextSegment(m.value, timestampSec = min * 60L + sec))
        cursor = m.range.last + 1
    }
    if (cursor < raw.length) {
        out.add(YChatTextSegment(raw.substring(cursor)))
    }
    return out
}

/** Playful drop-in pinned message banner for TWINS Chat. */
@Composable
fun YChatPinBanner(
    text: String?,
    onJump: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val p = LocalYPlayPalette.current
    AnimatedVisibility(
        visible = !text.isNullOrBlank(),
        enter = slideInVertically(YSpring.spec(YSpringFeel.Playful)) { -it } + fadeIn(),
        exit = slideOutVertically(YSpring.spec(YSpringFeel.Snappy)) { -it } + fadeOut(),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xFFD89A6A).copy(alpha = 0.16f))
                .clickable(onClick = onJump)
                .padding(horizontal = 12.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "Pinned: ${text.orEmpty()}",
                color = Color(0xFFD89A6A),
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                modifier = Modifier.weight(1f)
            )
            Text(
                text = "Clear",
                color = p.textSecondary,
                fontSize = 10.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.clickable(onClick = onDismiss).padding(start = 8.dp)
            )
        }
    }
}

/** Pure vector reaction strip (zero emojis) using `YReactionBurstIcon`. */
@Composable
fun YChatReactionsStrip(
    activeKind: YReactionKind?,
    onPick: (YReactionKind) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        YReactionKind.entries.forEach { kind ->
            val selected = activeKind == kind
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(if (selected) LocalYPlayPalette.current.accentSoft else LocalYPlayPalette.current.pill)
                    .border(1.dp, LocalYPlayPalette.current.border, CircleShape)
                    .clickable { onPick(kind) },
                contentAlignment = Alignment.Center
            ) {
                YReactionBurstIcon(kind = kind, active = selected, size = 15.dp)
            }
        }
    }
}

/** Claimable daily task model for the XiTrue Tasks view. */
data class YXiTrueTaskItem(
    val id: String,
    val title: String,
    val points: Int,
    val claimed: Boolean = false
)

/** Simple blurred card showing claimable XiTrue daily tasks. */
@Composable
fun YXiTrueDailyTasksCard(
    tasks: List<YXiTrueTaskItem>,
    onClaim: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val p = LocalYPlayPalette.current
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(p.surface)
            .border(1.dp, p.border, RoundedCornerShape(20.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text("Daily Tasks", color = p.textPrimary, fontSize = 13.5.sp, fontWeight = FontWeight.ExtraBold)
        tasks.forEach { t ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(p.pill)
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                    Text(t.title, color = p.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    Text("+${t.points} pts", color = Color(0xFFD89A6A), fontSize = 10.5.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
                }
                val bg = if (t.claimed) p.input else Color(0xFFD89A6A)
                val fg = if (t.claimed) p.textMuted else Color(0xFF16100B)
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(bg)
                        .clickable(enabled = !t.claimed) { onClaim(t.id) }
                        .padding(horizontal = 11.dp, vertical = 5.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(if (t.claimed) "Claimed" else "Claim", color = fg, fontSize = 10.5.sp, fontWeight = FontWeight.ExtraBold)
                }
            }
        }
    }
}

/** 3-slide full-bleed Welcome / Replay Onboarding screen matching the approved YPLAY 49-page mockup. */
@Composable
fun YOnboardingScreen(
    versionLabel: String,
    dnsStatusLabel: String,
    onGetStarted: () -> Unit,
    modifier: Modifier = Modifier
) {
    var slideIndex by androidx.compose.runtime.remember { androidx.compose.runtime.mutableIntStateOf(0) }
    val slides = listOf(
        Triple(
            "Welcome to YPLAY",
            "Stream, download, and watch together in sync.",
            listOf(Color(0xFF1D0D13), Color(0xFF5A1120), Color(0xFFFE2E4B))
        ),
        Triple(
            "Offline & 10-Band EQ",
            "Stream, download MP4/MP3/Opus/M4A, and tune a 32-bit float equalizer locally.",
            listOf(Color(0xFF111827), Color(0xFF1E3A8A), Color(0xFF3B82F6))
        ),
        Triple(
            "TWINS Frame Sync",
            "Host-authoritative watch rooms with 5s countdown, NTP clock offset, and live chat.",
            listOf(Color(0xFF0B2418), Color(0xFF14532D), Color(0xFF22C55E))
        )
    )
    val (heading, desc, colors) = slides[slideIndex]

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Brush.linearGradient(colors))
            .padding(horizontal = 24.dp, vertical = 32.dp)
    ) {
        Row(
            modifier = Modifier.align(Alignment.TopCenter).fillMaxWidth().padding(top = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = versionLabel,
                color = Color.White,
                fontFamily = FontFamily.Monospace,
                fontSize = 11.sp,
                modifier = Modifier
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.28f))
                    .border(1.dp, Color.White.copy(alpha = 0.20f), CircleShape)
                    .padding(horizontal = 11.dp, vertical = 5.dp)
            )
            Text(
                text = "Skip",
                color = Color.White,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.28f))
                    .border(1.dp, Color.White.copy(alpha = 0.20f), CircleShape)
                    .clickable(onClick = onGetStarted)
                    .padding(horizontal = 14.dp, vertical = 6.dp)
            )
        }
        Column(
            modifier = Modifier.align(Alignment.CenterStart),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            YAnimatedEqBars(active = true, tint = Color.White, size = 34.dp)
            if (slideIndex == 0) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Welcome to", color = Color.White, fontSize = 27.sp, fontWeight = FontWeight.ExtraBold)
                    YPlayBrandWordmark(playColor = Color.White, accentColor = Color(0xFFFF98A6), fontSize = 27.sp)
                }
            } else {
                Text(heading, color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.ExtraBold, lineHeight = 32.sp)
            }
            Text(
                text = desc,
                color = Color.White.copy(alpha = 0.92f),
                fontSize = 14.sp,
                lineHeight = 20.sp
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.padding(top = 6.dp)
            ) {
                slides.indices.forEach { i ->
                    Box(
                        modifier = Modifier
                            .height(6.dp)
                            .size(width = if (i == slideIndex) 22.dp else 6.dp, height = 6.dp)
                            .clip(CircleShape)
                            .background(if (i == slideIndex) Color.White else Color.White.copy(alpha = 0.35f))
                            .clickable { slideIndex = i }
                    )
                }
            }
        }
        Column(
            modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color.Black.copy(alpha = 0.30f))
                    .border(1.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(16.dp))
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("YPLAY", color = Color.White, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, fontSize = 11.5.sp)
                Text(dnsStatusLabel, color = Color(0xFF4ADE80), fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .clip(CircleShape)
                    .background(Color.White)
                    .clickable {
                        if (slideIndex < slides.lastIndex) slideIndex++ else onGetStarted()
                    },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = if (slideIndex < slides.lastIndex) "Next" else "Get Started",
                    color = Color(0xFF111013),
                    fontSize = 14.sp,
                    fontWeight = FontWeight.ExtraBold
                )
            }
        }
    }
}

/** New Help & Reports page with live diagnostics summary and quick submit action. */
@Composable
fun YHelpReportsScreen(
    versionLabel: String,
    dnsActive: Boolean,
    diagnosticsSummary: String,
    onSubmitReport: () -> Unit,
    bottomPadding: PaddingValues,
    modifier: Modifier = Modifier
) {
    val p = LocalYPlayPalette.current
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp)
            .padding(top = 12.dp, bottom = bottomPadding.calculateBottomPadding() + 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .background(p.surface)
                .border(1.dp, p.border, RoundedCornerShape(20.dp))
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text("Diagnostics", color = p.textPrimary, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Version", color = p.textSecondary, fontSize = 12.5.sp)
                Text(versionLabel, color = p.textPrimary, fontFamily = FontFamily.Monospace, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("DNS Resolver", color = p.textSecondary, fontSize = 12.5.sp)
                Text(if (dnsActive) "Active" else "Off", color = if (dnsActive) p.success else p.textMuted, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
            if (diagnosticsSummary.isNotBlank()) {
                Text(
                    text = diagnosticsSummary,
                    color = p.textSecondary,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 10.5.sp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(p.input)
                        .padding(10.dp)
                )
            }
        }
        Spacer(Modifier.height(2.dp))
        YAccentButton(
            text = "Submit Issue Report",
            onClick = onSubmitReport,
            modifier = Modifier.fillMaxWidth()
        )
    }
}
