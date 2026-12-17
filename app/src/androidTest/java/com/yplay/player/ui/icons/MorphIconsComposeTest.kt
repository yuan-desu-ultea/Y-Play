package com.yplay.player.ui.icons

import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.yplay.player.ui.theme.LocalYPlayPalette
import com.yplay.player.ui.theme.YPlayTheme
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MorphIconsComposeTest {

    @get:Rule
    val rule = createComposeRule()

    @OptIn(ExperimentalLayoutApi::class)
    @Composable
    private fun AllSeventeenIconsShowcase(
        darkTheme: Boolean,
        forceReduced: Boolean = false
    ) {
        CompositionLocalProvider(LocalForceReducedMotion provides forceReduced) {
            YPlayTheme(darkTheme = darkTheme) {
                val palette = LocalYPlayPalette.current
                Surface(color = palette.bg, contentColor = palette.textPrimary) {
                    var playing by remember { mutableStateOf(false) }
                    var volStep by remember { mutableIntStateOf(2) }
                    var muted by remember { mutableStateOf(false) }
                    var brightness by remember { mutableFloatStateOf(0.55f) }
                    var skipTaps by remember { mutableIntStateOf(0) }
                    var skipForward by remember { mutableStateOf(true) }
                    var captions by remember { mutableStateOf(false) }
                    var qualityIdx by remember { mutableIntStateOf(0) }
                    val qualities = listOf("Auto 1080p", "720p", "1080p", "4K")
                    var fullscreen by remember { mutableStateOf(false) }
                    var pipExpanded by remember { mutableStateOf(false) }
                    var locked by remember { mutableStateOf(false) }
                    var speedIdx by remember { mutableIntStateOf(1) }
                    val speeds = listOf(0.5f, 1.0f, 1.5f, 2.0f, 3.0f)
                    var abPhase by remember { mutableStateOf(AbLoopPhase.OFF) }
                    var sleepActive by remember { mutableStateOf(false) }
                    var linkPhase by remember { mutableStateOf(LinkStatusPhase.IDLE) }
                    var dlPhase by remember { mutableStateOf(DownloadMorphPhase.READY) }
                    var eqPreset by remember { mutableIntStateOf(0) }
                    val eqPresets = listOf(
                        "Flat" to listOf(0.5f, 0.5f, 0.5f, 0.5f, 0.5f, 0.5f),
                        "Bass" to listOf(0.95f, 0.85f, 0.55f, 0.45f, 0.5f, 0.55f)
                    )
                    var searchClose by remember { mutableStateOf(false) }
                    var activeTab by remember { mutableStateOf(MainNavTab.HOME) }

                    Column(
                        modifier = Modifier
                            .background(palette.bg)
                            .padding(12.dp)
                            .testTag("showcaseRoot"),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            PlayPauseIcon(
                                isPlaying = playing,
                                modifier = Modifier.testTag("icon_play"),
                                onClick = { playing = !playing }
                            )
                            VolumeIcon(
                                levelStep = volStep,
                                muted = muted,
                                volumePercent = volStep * 33,
                                modifier = Modifier.testTag("icon_volume"),
                                onClick = { muted = !muted }
                            )
                            BrightnessIcon(
                                brightness = brightness,
                                modifier = Modifier.testTag("icon_brightness")
                            )
                            Skip10Icon(
                                isForward = skipForward,
                                tapCount = skipTaps,
                                modifier = Modifier.testTag("icon_skip10"),
                                onClick = {
                                    skipTaps++
                                    skipForward = !skipForward
                                }
                            )
                            CaptionsIcon(
                                enabled = captions,
                                modifier = Modifier.testTag("icon_captions"),
                                onClick = { captions = !captions }
                            )
                            QualityBadgeIcon(
                                displayLabel = qualities[qualityIdx % qualities.size],
                                modifier = Modifier.testTag("icon_quality"),
                                onClick = { qualityIdx++ }
                            )
                            FullscreenIcon(
                                isFullscreen = fullscreen,
                                modifier = Modifier.testTag("icon_fullscreen"),
                                onClick = { fullscreen = !fullscreen }
                            )
                            PipIcon(
                                expanded = pipExpanded,
                                modifier = Modifier.testTag("icon_pip"),
                                onClick = { pipExpanded = !pipExpanded }
                            )
                            GestureLockIcon(
                                locked = locked,
                                modifier = Modifier.testTag("icon_lock"),
                                onClick = { locked = !locked }
                            )
                            SpeedIcon(
                                speed = speeds[speedIdx % speeds.size],
                                modifier = Modifier.testTag("icon_speed"),
                                onClick = { speedIdx++ }
                            )
                            AbLoopIcon(
                                phase = abPhase,
                                modifier = Modifier.testTag("icon_abloop"),
                                onClick = {
                                    abPhase = AbLoopPhase.entries[(abPhase.ordinal + 1) % AbLoopPhase.entries.size]
                                }
                            )
                            SleepTimerIcon(
                                active = sleepActive,
                                remainingFraction = 0.65f,
                                minutesLeft = 20,
                                modifier = Modifier.testTag("icon_sleep"),
                                onClick = { sleepActive = !sleepActive }
                            )
                            Box(modifier = Modifier.testTag("icon_link")) {
                                LinkStatusIcon(
                                    phase = linkPhase,
                                    reasonText = "No video found"
                                )
                            }
                            DownloadIcon(
                                phase = dlPhase,
                                progress = if (dlPhase == DownloadMorphPhase.DOWNLOADING) 0.72f else 1f,
                                modifier = Modifier.testTag("icon_download"),
                                onClick = {
                                    dlPhase = DownloadMorphPhase.entries[(dlPhase.ordinal + 1) % DownloadMorphPhase.entries.size]
                                }
                            )
                            EqualizerIcon(
                                bandLevelsNormalized = eqPresets[eqPreset % eqPresets.size].second,
                                presetLabel = eqPresets[eqPreset % eqPresets.size].first,
                                modifier = Modifier.testTag("icon_eq"),
                                onClick = { eqPreset++ }
                            )
                            SearchCloseIcon(
                                isCloseMode = searchClose,
                                modifier = Modifier.testTag("icon_search"),
                                onClick = { searchClose = !searchClose }
                            )
                        }
                        NavPillBar(
                            selectedTab = activeTab,
                            onSelect = { activeTab = it },
                            modifier = Modifier.testTag("icon_navpill")
                        )
                    }
                }
            }
        }
    }

    @Test
    fun allIconsHaveMinimum44dpTouchTargetsAndAccessibleLabels() {
        rule.setContent { AllSeventeenIconsShowcase(darkTheme = true) }
        val interactiveTags = listOf(
            "icon_play", "icon_volume", "icon_brightness", "icon_skip10",
            "icon_captions", "icon_quality", "icon_fullscreen", "icon_pip",
            "icon_lock", "icon_speed", "icon_abloop", "icon_sleep",
            "icon_download", "icon_eq", "icon_search"
        )
        for (tag in interactiveTags) {
            rule.onNodeWithTag(tag)
                .assertIsDisplayed()
                .assertWidthIsAtLeast(44.dp)
                .assertHeightIsAtLeast(44.dp)
        }
        rule.onNodeWithTag("icon_link").assertIsDisplayed()
        rule.onNodeWithContentDescription("Home, selected").assertIsDisplayed()
        rule.onNodeWithContentDescription("Stream").assertIsDisplayed()
        rule.onNodeWithContentDescription("Settings").assertIsDisplayed()
        rule.onNodeWithContentDescription("Ready for link").assertIsDisplayed()
        rule.onNodeWithContentDescription("Brightness 55 percent").assertIsDisplayed()
    }

    @Test
    fun spamTap20TimesEveryToggleEndsAtExactFinalState() {
        rule.setContent { AllSeventeenIconsShowcase(darkTheme = true) }
        rule.waitForIdle()
        rule.mainClock.autoAdvance = false

        fun spam20(tag: String) {
            repeat(20) {
                val onClickAction = rule.onNodeWithTag(tag).fetchSemanticsNode().config[SemanticsActions.OnClick].action
                rule.runOnUiThread { onClickAction?.invoke() }
                rule.mainClock.advanceTimeBy(20L)
            }
        }

        // 20 rapid taps (20ms apart mid-spring) on 2-state icons returns cleanly to initial false/0 state
        spam20("icon_play")
        spam20("icon_volume")
        spam20("icon_captions")
        spam20("icon_fullscreen")
        spam20("icon_pip")
        spam20("icon_lock")
        spam20("icon_sleep")
        spam20("icon_search")

        // 20 rapid taps on multi-state icons: 20 % size
        spam20("icon_skip10")   // even taps -> isForward=true, progress ~ 0
        spam20("icon_quality")  // 20 % 4 = 0 -> "Auto 1080p"
        spam20("icon_speed")    // 1 + 20 = 21 % 5 = 1 -> 1.0f
        spam20("icon_abloop")   // 20 % 3 = 2 -> LOOP_ACTIVE
        spam20("icon_download") // 20 % 3 = 2 -> DONE
        spam20("icon_eq")       // 20 % 2 = 0 -> "Flat"

        // Spam Nav pill 20 times cycling Stream -> Settings, then finish on Home
        repeat(10) {
            val streamClick = rule.onNodeWithContentDescription("Stream").fetchSemanticsNode().config[SemanticsActions.OnClick].action
            rule.runOnUiThread { streamClick?.invoke() }
            rule.mainClock.advanceTimeBy(20L)
            val settingsClick = rule.onNodeWithContentDescription("Settings").fetchSemanticsNode().config[SemanticsActions.OnClick].action
            rule.runOnUiThread { settingsClick?.invoke() }
            rule.mainClock.advanceTimeBy(20L)
        }
        val homeClick = rule.onNodeWithContentDescription("Home").fetchSemanticsNode().config[SemanticsActions.OnClick].action
        rule.runOnUiThread { homeClick?.invoke() }

        rule.mainClock.autoAdvance = true
        rule.mainClock.advanceTimeBy(3000L)
        rule.waitForIdle()

        // Verify settled exact semantics and final progress
        rule.onNodeWithTag("icon_play").assert(descAndProgressNear("Play", 0f))
        rule.onNodeWithTag("icon_skip10").assert(descAndProgressNear("Forward 10 seconds", 0f, tol = 0.25f))
        rule.onNodeWithTag("icon_captions").assert(descAndProgressNear("Captions off", 0f))
        rule.onNodeWithTag("icon_fullscreen").assert(descAndProgressNear("Fullscreen", 0f))
        rule.onNodeWithTag("icon_lock").assert(descAndProgressNear("Controls unlocked", 1f))
        rule.onNodeWithTag("icon_search").assert(descAndProgressNear("Search", 0f))
        rule.onNodeWithTag("icon_sleep").assert(descAndProgressNear("Sleep timer off", 0f))
        rule.onNodeWithTag("icon_abloop").assert(descAndProgressNear("A-B loop active", 1f))
        rule.onNodeWithTag("icon_download").assert(descAndProgressNear("Download complete", 1f))
        rule.onNodeWithTag("icon_quality").assert(hasDescription("Quality Auto 1080p, tap to change"))
        rule.onNodeWithTag("icon_speed").assert(hasDescription("Speed 1x"))
        rule.onNodeWithTag("icon_eq").assert(hasDescription("Equalizer, Flat preset"))
        rule.onNodeWithContentDescription("Home, selected").assert(progressNear(1f))
    }

    @Test
    fun reducedMotionSnapsTargetImmediatelyWithoutAnimationDelay() {
        rule.mainClock.autoAdvance = false
        var active by mutableStateOf(false)
        rule.setContent {
            CompositionLocalProvider(LocalForceReducedMotion provides true) {
                YPlayTheme(darkTheme = true) {
                    val palette = LocalYPlayPalette.current
                    Surface(color = palette.bg, contentColor = palette.textPrimary) {
                        Column {
                            PlayPauseIcon(isPlaying = active, modifier = Modifier.testTag("snap_play"))
                            CaptionsIcon(enabled = active, modifier = Modifier.testTag("snap_cc"))
                            FullscreenIcon(isFullscreen = active, modifier = Modifier.testTag("snap_fs"))
                            GestureLockIcon(locked = active, modifier = Modifier.testTag("snap_lock"))
                            SearchCloseIcon(isCloseMode = active, modifier = Modifier.testTag("snap_search"))
                            PipIcon(expanded = active, modifier = Modifier.testTag("snap_pip"))
                            SleepTimerIcon(active = active, remainingFraction = 0.5f, minutesLeft = 10, modifier = Modifier.testTag("snap_sleep"))
                            AbLoopIcon(
                                phase = if (active) AbLoopPhase.LOOP_ACTIVE else AbLoopPhase.OFF,
                                modifier = Modifier.testTag("snap_ab")
                            )
                            DownloadIcon(
                                phase = if (active) DownloadMorphPhase.DONE else DownloadMorphPhase.READY,
                                progress = if (active) 1f else 0f,
                                modifier = Modifier.testTag("snap_dl")
                            )
                            LinkStatusIcon(
                                phase = if (active) LinkStatusPhase.FOUND else LinkStatusPhase.IDLE,
                                modifier = Modifier.testTag("snap_link")
                            )
                            NavPillBar(
                                selectedTab = if (active) MainNavTab.STREAM else MainNavTab.HOME,
                                onSelect = {},
                                modifier = Modifier.testTag("snap_nav")
                            )
                        }
                    }
                }
            }
        }

        rule.runOnUiThread { active = true }
        // Advance only 1 frame (16ms) with autoAdvance = false: reduced motion must snap to target on frame 1!
        rule.mainClock.advanceTimeByFrame()

        rule.onNodeWithTag("snap_play").assert(descAndProgressNear("Pause", 1f))
        rule.onNodeWithTag("snap_cc").assert(descAndProgressNear("Captions on", 1f))
        rule.onNodeWithTag("snap_fs").assert(descAndProgressNear("Exit fullscreen", 1f))
        rule.onNodeWithTag("snap_lock").assert(descAndProgressNear("Controls locked", 0f))
        rule.onNodeWithTag("snap_search").assert(descAndProgressNear("Close search", 1f))
        rule.onNodeWithTag("snap_pip").assert(progressNear(1f))
        rule.onNodeWithTag("snap_sleep").assert(descAndProgressNear("Sleep timer, 10 minutes left", 0.5f))
        rule.onNodeWithTag("snap_ab").assert(progressNear(1f))
        rule.onNodeWithTag("snap_dl").assert(descAndProgressNear("Download complete", 1f))
        rule.onNodeWithTag("snap_link").assert(descAndProgressNear("Link found", 1f))
        rule.onNodeWithContentDescription("Stream, selected").assert(progressNear(1f))
    }

    @Test
    fun darkAndLightThemesMaintainReadableStrokeContrastOnFinalState() {
        var darkState by mutableStateOf(true)
        rule.setContent {
            CompositionLocalProvider(LocalForceReducedMotion provides true) {
                YPlayTheme(darkTheme = darkState) {
                    val p = LocalYPlayPalette.current
                    Surface(color = p.bg, contentColor = p.textPrimary) {
                        Column(
                            modifier = Modifier
                                .background(p.bg)
                                .padding(12.dp)
                                .testTag("contrastBox")
                        ) {
                            PlayPauseIcon(isPlaying = true)
                            DownloadIcon(phase = DownloadMorphPhase.DONE, progress = 1f)
                            CaptionsIcon(enabled = true)
                            LinkStatusIcon(phase = LinkStatusPhase.FOUND)
                            NavPillBar(selectedTab = MainNavTab.STREAM, onSelect = {})
                        }
                    }
                }
            }
        }
        rule.waitForIdle()
        val darkLum = measureLuminanceContrast(rule.onNodeWithTag("contrastBox").captureToImage().asAndroidBitmap())
        assertTrue("Expected high foreground/background contrast ratio in dark mode, got $darkLum", darkLum >= 4.5)

        rule.runOnUiThread { darkState = false }
        rule.waitForIdle()
        val lightLum = measureLuminanceContrast(rule.onNodeWithTag("contrastBox").captureToImage().asAndroidBitmap())
        assertTrue("Expected high foreground/background contrast ratio in light mode, got $lightLum", lightLum >= 4.5)
    }

    @Test
    fun skipSeekerIconShowsConfiguredSecondsAndSpringsBackToZero() {
        rule.mainClock.autoAdvance = false
        var tapCount by mutableIntStateOf(0)
        rule.setContent {
            CompositionLocalProvider(LocalForceReducedMotion provides false) {
                YPlayTheme(darkTheme = true) {
                    val palette = LocalYPlayPalette.current
                    Surface(color = palette.bg, contentColor = palette.textPrimary) {
                        Row {
                            Skip10Icon(
                                isForward = false,
                                tapCount = tapCount,
                                skipSeconds = 15,
                                modifier = Modifier.testTag("custom_rew_15")
                            )
                            Skip10Icon(
                                isForward = true,
                                tapCount = tapCount,
                                skipSeconds = 30,
                                modifier = Modifier.testTag("custom_fwd_30")
                            )
                        }
                    }
                }
            }
        }
        rule.mainClock.advanceTimeByFrame()
        rule.onNodeWithTag("custom_rew_15").assert(descAndProgressNear("Back 15 seconds", 0f))
        rule.onNodeWithTag("custom_fwd_30").assert(descAndProgressNear("Forward 30 seconds", 0f))
        rule.onNodeWithText("15").assertExists()
        rule.onNodeWithText("30").assertExists()

        // Trigger double-tap impulse: icon must rotate in seek direction then spring back cleanly to 0 deg
        rule.runOnUiThread { tapCount = 1 }
        rule.mainClock.advanceTimeBy(64L)
        val rewMid = rule.onNodeWithTag("custom_rew_15").fetchSemanticsNode().config.let { cfg ->
            if (cfg.contains(YMorphProgressKey)) cfg[YMorphProgressKey] else 0f
        }
        val fwdMid = rule.onNodeWithTag("custom_fwd_30").fetchSemanticsNode().config.let { cfg ->
            if (cfg.contains(YMorphProgressKey)) cfg[YMorphProgressKey] else 0f
        }
        assertTrue("Rewind ring should rotate counter-clockwise (< -5 deg), got $rewMid", rewMid < -5f)
        assertTrue("Forward ring should rotate clockwise (> +5 deg), got $fwdMid", fwdMid > 5f)

        rule.mainClock.advanceTimeBy(900L)
        rule.onNodeWithTag("custom_rew_15").assert(descAndProgressNear("Back 15 seconds", 0f, tol = 0.25f))
        rule.onNodeWithTag("custom_fwd_30").assert(descAndProgressNear("Forward 30 seconds", 0f, tol = 0.25f))
    }

    private fun measureLuminanceContrast(bitmap: Bitmap): Double {
        var minLum = 1.0
        var maxLum = 0.0
        val stepX = max(1, bitmap.width / 80)
        val stepY = max(1, bitmap.height / 80)
        var y = 0
        while (y < bitmap.height) {
            var x = 0
            while (x < bitmap.width) {
                val pixel = bitmap.getPixel(x, y)
                val lum = androidx.compose.ui.graphics.Color(pixel).luminance().toDouble()
                minLum = min(minLum, lum)
                maxLum = max(maxLum, lum)
                x += stepX
            }
            y += stepY
        }
        return (maxLum + 0.05) / (minLum + 0.05)
    }

    private fun hasDescription(expected: String) = SemanticsMatcher("contentDescription == $expected") { node ->
        node.config.getOrElseNullable(SemanticsProperties.ContentDescription) { null }?.firstOrNull() == expected
    }

    private fun progressNear(expected: Float, tol: Float = 0.02f) = SemanticsMatcher("morphProgress ~= $expected") { node ->
        val p = node.config.getOrElseNullable(YMorphProgressKey) { null } ?: return@SemanticsMatcher false
        abs(p - expected) <= tol
    }

    private fun descAndProgressNear(expectedDesc: String, expectedProgress: Float, tol: Float = 0.02f) =
        hasDescription(expectedDesc) and progressNear(expectedProgress, tol)
}
