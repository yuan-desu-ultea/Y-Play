package com.yplay.player.ui

import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.printToLog
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.click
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
        val qaDir = File(rule.activity.filesDir, "qa_compose").apply { mkdirs() }
        fun snap(name: String, isDialogSheet: Boolean = false) {
            rule.waitForIdle()
            val bmp = if (isDialogSheet) {
                rule.onAllNodes(isDialog()).onFirst().captureToImage().asAndroidBitmap()
            } else {
                rule.onRoot().captureToImage().asAndroidBitmap()
            }
            FileOutputStream(File(qaDir, "$name.png")).use { out ->
                bmp.compress(Bitmap.CompressFormat.PNG, 92, out)
            }
        }

        // 1. Stream tab renders natively in Dark + Light modes (theme switch lives cleanly in More options menu)
        rule.waitUntil(5_000) {
            rule.onAllNodesWithText("What do you want to play?").fetchSemanticsNodes().isNotEmpty()
        }
        rule.onNodeWithText("What do you want to play?").assertIsDisplayed()
        rule.onAllNodesWithContentDescription("Switch to light theme").assertCountEquals(0)
        snap("qa_stream_dark")

        rule.onNodeWithContentDescription("More options").performClick()
        rule.waitForIdle()
        rule.onNodeWithText("Switch to Light theme").performClick()
        rule.waitForIdle()
        snap("qa_stream_light")

        rule.onNodeWithContentDescription("More options").performClick()
        rule.waitForIdle()
        rule.onNodeWithText("Switch to Dark theme").performClick()
        rule.waitForIdle()

        // Verify Server picker sheet opens with server descriptions & Cobalt support
        rule.onNodeWithText("Server: Native").performClick()
        rule.waitForIdle()
        rule.onNodeWithText("Streaming Backend Server").assertIsDisplayed()
        snap("qa_server_picker", isDialogSheet = true)
        rule.onNodeWithText("Cobalt").performClick()
        rule.waitForIdle()
        rule.onNodeWithText("Done").performClick()
        rule.waitForIdle()
        rule.onNodeWithText("Server: Cobalt").performClick()
        rule.waitForIdle()
        rule.onNodeWithText("Native").performClick()
        rule.onNodeWithText("Done").performClick()
        rule.waitForIdle()

        rule.onNodeWithText("Extension Repos", ignoreCase = true).performScrollTo().assertIsDisplayed()
        rule.onNodeWithContentDescription("Stream, selected").assertIsDisplayed()

        // 2. Link state typing keeps Idle with Analyze trigger
        rule.onNodeWithTag("streamLinkInput").performTextInput("https://youtu.be/test123")
        rule.waitForIdle()
        rule.onNodeWithText("Analyze").assertIsDisplayed()

        // 3. Switch to Home tab -> Library -> Downloads -> back
        rule.onNodeWithContentDescription("Home").performClick()
        rule.waitForIdle()
        rule.onNodeWithText("Your videos & folders").assertIsDisplayed()
        snap("qa_home_dark")
        rule.onNodeWithText("Library").performClick()
        rule.waitForIdle()
        rule.onNodeWithText("Folders").assertIsDisplayed()
        snap("qa_library_dark")
        rule.onNodeWithText("Back").performClick()
        rule.waitForIdle()
        rule.onNodeWithText("Downloads").performClick()
        rule.waitForIdle()
        rule.onNodeWithText("Offline Media & Audio").assertIsDisplayed()
        snap("qa_downloads_dark")
        rule.onNodeWithText("Back").performClick()
        rule.waitForIdle()

        // 4. Open native portrait Player with real clip + subtitle + HUD -> capture Player screenshot -> close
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

        // Verify tap-to-toggle HUD works cleanly without blocking taps
        rule.onNodeWithContentDescription("Controls unlocked").assertIsDisplayed()
        rule.onNodeWithTag("playerVideoStage").performTouchInput { click(topLeft + androidx.compose.ui.geometry.Offset(48f, 48f)) }
        rule.waitUntil(3_000) {
            rule.onAllNodesWithContentDescription("Controls unlocked").fetchSemanticsNodes().isEmpty()
        }
        rule.onNodeWithTag("playerVideoStage").performTouchInput { click(topLeft + androidx.compose.ui.geometry.Offset(48f, 48f)) }
        rule.waitUntil(3_000) {
            rule.onAllNodesWithContentDescription("Controls unlocked").fetchSemanticsNodes().isNotEmpty()
        }
        rule.onNodeWithContentDescription("Controls unlocked").assertIsDisplayed()

        // Verify Fit -> Fill -> Stretch -> Fit aspect cycle works interactively
        rule.onNodeWithText("Fit").performScrollTo().performClick()
        rule.waitForIdle()
        rule.onNodeWithText("Fill").assertIsDisplayed().performClick()
        rule.waitForIdle()
        rule.onNodeWithText("Stretch").assertIsDisplayed().performClick()
        rule.waitForIdle()
        rule.onNodeWithText("Fit").assertIsDisplayed()

        // Verify EQ and Subs toolstrip actions open interactive sheets cleanly
        rule.onNodeWithText("EQ").performScrollTo().performClick()
        rule.waitForIdle()
        rule.onNodeWithText("Equalizer").assertIsDisplayed()
        rule.onNodeWithText("Enable Equalizer & Bass Boost").assertIsDisplayed()
        rule.runOnUiThread { rule.activity.composeController.setShowAudioEqSheet(false) }
        rule.waitForIdle()

        rule.onNodeWithText("Subs").performScrollTo().performClick()
        rule.waitForIdle()
        rule.onNodeWithText("Subtitles & Sync").assertIsDisplayed()
        rule.runOnUiThread { rule.activity.composeController.setShowSubtitlesSheet(false) }
        rule.waitForIdle()

        // Verify Download Options configurator sheet (MP4, MP3, Opus, M4A + cover art)
        rule.runOnUiThread {
            val netDemo = PlayerQueueItem(
                id = "net_demo_dl",
                title = "Sample Network Clip",
                subtitle = "Stream • 1080p",
                sourceUrl = "https://example.com/video/sample.mp4",
                durationSec = 120L,
                isLocal = false
            )
            rule.activity.composeController.openDownloadSheet(netDemo)
        }
        rule.waitForIdle()
        rule.onNodeWithText("Download Options").assertIsDisplayed()
        rule.onNodeWithText("Video MP4").assertIsDisplayed()
        rule.onNodeWithText("MP3").assertIsDisplayed().performClick()
        rule.waitForIdle()
        rule.onNodeWithText("Embed video thumbnail cover art").assertIsDisplayed()
        rule.runOnUiThread { rule.activity.composeController.dismissDownloadSheet() }
        rule.waitForIdle()

        // Verify Player portrait Repeat mode cycling (Off -> All -> One) & Lock icon toggle
        rule.onNodeWithText("Repeat: Off").performScrollTo().performClick()
        rule.waitForIdle()
        rule.onNodeWithText("Repeat: All").assertIsDisplayed().performClick()
        rule.waitForIdle()
        rule.onNodeWithText("Repeat: One").assertIsDisplayed()

        // Sleep timer presets modal ("Off", "15m", "End of video")
        rule.onNodeWithContentDescription("Sleep timer off").performClick()
        rule.waitForIdle()
        rule.onNodeWithText("15m").assertIsDisplayed()
        rule.onNodeWithText("End of video").assertIsDisplayed()
        rule.onNodeWithText("Off").performClick()
        rule.waitForIdle()

        // Minimize Player -> verify YMiniPlayerBar typography & controls -> capture & close
        rule.onNodeWithText("Back").performClick()
        rule.waitForIdle()
        rule.onNodeWithContentDescription("Close mini player").assertIsDisplayed()
        snap("qa_miniplayer_dark")
        rule.onNodeWithContentDescription("Close mini player").performClick()
        rule.waitForIdle()
        rule.runOnUiThread { sampleMp4.delete() }

        // 5. Ensure Home tab is active -> Xithru pill opens swipeable Xithru sheet + capture screenshot
        if (rule.onAllNodesWithContentDescription("Home").fetchSemanticsNodes().isNotEmpty()) {
            rule.onNodeWithContentDescription("Home").performClick()
            rule.waitForIdle()
        }
        rule.onNodeWithText("XITHRU RECAP").performScrollTo().assertIsDisplayed().performClick()
        rule.waitForIdle()
        rule.onNodeWithText("Share Xithru Card").assertIsDisplayed()
        snap("qa_xithru_dark", isDialogSheet = true)
        rule.onNodeWithText("Done").performClick()
        rule.waitForIdle()

        // 6. Switch to Settings -> verify "Settings" title, single search icon, zero Discord refs -> Holo Dev Card + Docs
        rule.onNodeWithContentDescription("Settings").performClick()
        rule.waitForIdle()
        rule.onAllNodesWithText("Settings").assertCountEquals(2)
        rule.onNodeWithText("Search settings").assertIsDisplayed()
        rule.onAllNodesWithContentDescription("Search").assertCountEquals(1)
        rule.onAllNodesWithText("Discord", substring = true, ignoreCase = true).assertCountEquals(0)
        snap("qa_settings_dark")

        rule.onNodeWithText("Theme, region, privacy, backup, docs, dev").performScrollTo().performClick()
        rule.waitForIdle()
        rule.onNodeWithText("Developer").performScrollTo().performClick()
        rule.waitForIdle()
        // Verify Holo Card is hidden by default & duplicate controls/GitHub row are gone
        rule.onNodeWithText("Developer & Release Card").assertIsDisplayed()
        rule.onAllNodesWithText("Flip").assertCountEquals(0)
        rule.onAllNodesWithText("GitHub & Notes").assertCountEquals(0)
        rule.onAllNodesWithText("Visit GitHub Profile").assertCountEquals(0)
        snap("qa_dev_rest_dark")

        // Tap (i) icon -> Dark-black backdrop Hologram overlay opens via Dot-Matrix wave
        rule.onNodeWithContentDescription("Developer info").performClick()
        rule.waitUntil(timeoutMillis = 5000L) {
            rule.onAllNodesWithText("MATRIX FORMING...").fetchSemanticsNodes().isEmpty()
        }
        repeat(18) {
            Thread.sleep(50L)
            rule.waitForIdle()
        }
        rule.onNodeWithText("Flip").assertIsDisplayed()
        snap("qa_dev_holo_dark")

        rule.onNodeWithText("Flip").performClick()
        rule.waitUntil(timeoutMillis = 3500L) {
            rule.onAllNodesWithText("Visit GitHub (@yuan-desu-ultea)").fetchSemanticsNodes().isNotEmpty()
        }
        Thread.sleep(450L)
        rule.waitForIdle()
        rule.onNodeWithText("Visit GitHub (@yuan-desu-ultea)").assertIsDisplayed()
        snap("qa_dev_holo_back_dark")

        // Tap X -> Reverse Dot-Matrix outro closes overlay cleanly
        rule.onNodeWithContentDescription("Close hologram card").performClick()
        rule.waitUntil(timeoutMillis = 3500L) {
            rule.onAllNodesWithText("Flip").fetchSemanticsNodes().isEmpty()
        }
        rule.waitForIdle()
        rule.onNodeWithText("Developer & Release Card").assertIsDisplayed()
        rule.onNodeWithText("Back").performClick()
        rule.waitForIdle()

        rule.onNodeWithContentDescription("More options").performClick()
        rule.waitForIdle()
        rule.onNodeWithText("How to use Y Play (Docs)").performClick()
        rule.waitForIdle()
        snap("qa_docs_dark")
        rule.onNodeWithText("Back").performClick()
        rule.waitForIdle()

        rule.onNodeWithText("Join Open Beta").performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("Playback").performClick()
        rule.waitForIdle()
        rule.onNodeWithText("Gestures and safe margins").performScrollTo().performClick()
        rule.waitForIdle()
        rule.onNodeWithText("Safe edge 20 dp (system back gesture)").performScrollTo().assertIsDisplayed()

        // 7. Toggle Dark -> Light theme via More options menu -> capture Gestures & Home Light -> return to Dark
        rule.onNodeWithContentDescription("More options").performClick()
        rule.waitForIdle()
        rule.onNodeWithText("Switch to Light theme").performClick()
        rule.waitForIdle()
        snap("qa_gestures_light")
        rule.onNodeWithText("Back").performClick()
        rule.waitForIdle()
        rule.onNodeWithContentDescription("Home").performClick()
        rule.waitForIdle()
        snap("qa_home_light")
        rule.onNodeWithContentDescription("Settings").performClick()
        rule.waitForIdle()
        rule.onNodeWithContentDescription("More options").performClick()
        rule.waitForIdle()
        rule.onNodeWithText("Switch to Dark theme").performClick()
        rule.waitForIdle()

        // 8. Verify all screenshots written cleanly
        for (f in listOf(
            "qa_stream_dark", "qa_stream_light", "qa_server_picker",
            "qa_home_dark", "qa_home_light", "qa_library_dark", "qa_downloads_dark",
            "qa_xithru_dark", "qa_player_dark", "qa_miniplayer_dark",
            "qa_settings_dark", "qa_dev_holo_dark", "qa_dev_holo_back_dark", "qa_dev_rest_dark",
            "qa_docs_dark", "qa_gestures_light"
        )) {
            assertTrue("Expected non-empty $f.png", File(qaDir, "$f.png").length() > 1024L)
        }
    }
}
