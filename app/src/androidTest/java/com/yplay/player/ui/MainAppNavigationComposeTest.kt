package com.yplay.player.ui

import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.yplay.player.MainActivity
import com.yplay.player.playback.synthesizePlayableMp4
import com.yplay.player.ui.state.PlayerQueueItem
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.io.FileOutputStream

@RunWith(AndroidJUnit4::class)
class MainAppNavigationComposeTest {

    @get:Rule
    val rule = createAndroidComposeRule<MainActivity>()

    @Test
    fun mainNavigationAndThemeToggleWorkCleanlyAcrossAllTabs() {
        val qaDir = File(rule.activity.getExternalFilesDir(null), "qa_compose").apply { mkdirs() }
        fun snap(name: String) {
            rule.waitForIdle()
            val bmp = rule.onRoot().captureToImage().asAndroidBitmap()
            FileOutputStream(File(qaDir, "$name.png")).use { out ->
                bmp.compress(Bitmap.CompressFormat.PNG, 92, out)
            }
        }

        // 1. Stream tab renders natively in Dark + Light modes
        rule.waitUntil(5_000) {
            rule.onAllNodesWithText("What do you want to play?").fetchSemanticsNodes().isNotEmpty()
        }
        rule.onNodeWithText("What do you want to play?").assertIsDisplayed()
        snap("qa_stream_dark")
        rule.onNodeWithContentDescription("Switch to light theme").performClick()
        rule.waitForIdle()
        snap("qa_stream_light")
        rule.onNodeWithContentDescription("Switch to dark theme").performClick()
        rule.waitForIdle()
        rule.onNodeWithText("Extension Repos", ignoreCase = true).performScrollTo().assertIsDisplayed()
        rule.onNodeWithContentDescription("Stream, selected").assertIsDisplayed()

        // 2. Link state typing keeps Idle with Analyze trigger
        rule.onNodeWithTag("streamLinkInput").performTextInput("https://youtu.be/test123")
        rule.waitForIdle()
        rule.onNodeWithText("Analyze").assertIsDisplayed()

        // 3. Switch to Home tab -> Library -> back
        rule.onNodeWithContentDescription("Home").performClick()
        rule.waitForIdle()
        rule.onNodeWithText("Your videos & folders").assertIsDisplayed()
        snap("qa_home_dark")
        rule.onNodeWithText("Library").performClick()
        rule.waitForIdle()
        rule.onNodeWithText("Folders").assertIsDisplayed()
        rule.onNodeWithText("‹ Back").performClick()
        rule.waitForIdle()

        // 4. Open native portrait Player with real clip + subtitle + HUD morph icons -> capture Player screenshot -> minimize back
        val sampleMp4 = File(rule.activity.cacheDir, "qa_preview_clip.mp4")
        synthesizePlayableMp4(sampleMp4, durationSec = 3)
        rule.runOnUiThread {
            val ctrl = rule.activity.composeController
            val items = listOf(
                PlayerQueueItem(
                    id = "qa_demo_1",
                    title = "Lofi beats to study",
                    subtitle = "Local • 1080p",
                    sourceUrl = Uri.fromFile(sampleMp4).toString(),
                    durationSec = 3L,
                    isLocal = true,
                    localUri = Uri.fromFile(sampleMp4)
                ),
                PlayerQueueItem(
                    id = "qa_demo_2",
                    title = "Ambient dusk session",
                    subtitle = "Local • Next up",
                    sourceUrl = Uri.fromFile(sampleMp4).toString(),
                    durationSec = 3L,
                    isLocal = true,
                    localUri = Uri.fromFile(sampleMp4)
                )
            )
            ctrl.startQueuePlayback(items, 0)
            ctrl.onLocalSubtitleLoaded(
                "demo.vtt",
                "WEBVTT\n\n00:00:00.000 --> 00:00:05.000\nNative Media3 hardware playback"
            )
        }
        rule.waitUntil(5_000) {
            rule.onAllNodesWithText("Lofi beats to study").fetchSemanticsNodes().isNotEmpty()
        }
        rule.runOnUiThread { rule.activity.composeController.dismissToast() }
        snap("qa_player_dark")
        rule.onNodeWithText("‹ Back").performClick()
        rule.waitForIdle()
        rule.runOnUiThread {
            rule.activity.composeController.closePlayerCompletely()
            sampleMp4.delete()
        }

        // 5. Switch to Settings -> expand Playback -> Gestures -> verify safe margin preview
        rule.onNodeWithContentDescription("Settings").performClick()
        rule.waitForIdle()
        snap("qa_settings_dark")
        rule.onNodeWithText("Join Open Beta").performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("Playback").performClick()
        rule.waitForIdle()
        rule.onNodeWithText("Gestures and safe margins").performScrollTo().performClick()
        rule.waitForIdle()
        rule.onNodeWithText("Safe edge 20 dp (system back gesture)").performScrollTo().assertIsDisplayed()

        // 6. Toggle Dark -> Light theme via top chrome button and return back to Dark
        rule.onNodeWithContentDescription("Switch to light theme").performClick()
        rule.waitForIdle()
        rule.onNodeWithContentDescription("Switch to dark theme").assertIsDisplayed()
        snap("qa_gestures_light")
        rule.onNodeWithContentDescription("Switch to dark theme").performClick()
        rule.waitForIdle()

        // 7. Verify all 6 screenshots written cleanly
        for (f in listOf("qa_stream_dark", "qa_stream_light", "qa_home_dark", "qa_player_dark", "qa_settings_dark", "qa_gestures_light")) {
            assertTrue("Expected non-empty $f.png", File(qaDir, "$f.png").length() > 1024L)
        }
    }
}
