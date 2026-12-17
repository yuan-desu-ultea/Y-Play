package com.yplay.player.ui

import android.content.ContentValues
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.graphics.Bitmap
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.click
import androidx.compose.ui.test.doubleClick
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.yplay.player.MainActivity
import com.yplay.player.playback.synthesizePlayableMp4
import com.yplay.player.ui.state.PlayerQueueItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * Verifies:
 * 1. Settings -> Network category -> Private DNS (name-only UI, AdGuard DNS default).
 * 2. Player Portrait & Landscape HUD with fixed CCW/CW Seeker icons showing configured seconds + spring double-tap.
 * 3. Rapid minimize + 1ms close miniplayer from fullscreen landscape NEVER leaves app oriented to landscape.
 */
@RunWith(AndroidJUnit4::class)
class HudAndOrientationComposeTest {

    @get:Rule
    val rule = createAndroidComposeRule<MainActivity>()

    private fun saveShot(name: String) {
        Thread.sleep(220L)
        rule.waitForIdle()
        val bmp = rule.onRoot().captureToImage().asAndroidBitmap()
        val resolver = rule.activity.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, "$name.png")
            put(MediaStore.Images.Media.MIME_TYPE, "image/png")
            put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/YPlay_QA")
            put(MediaStore.Images.Media.IS_PENDING, 1)
        }
        val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return
        resolver.openOutputStream(uri)?.use { out ->
            bmp.compress(Bitmap.CompressFormat.PNG, 94, out)
            out.flush()
        }
        values.clear()
        values.put(MediaStore.Images.Media.IS_PENDING, 0)
        resolver.update(uri, values, null, null)
    }

    @Test
    fun networkSettingsDnsCategoryAndHudSeekerAnd1msCloseOrientationFix() {
        rule.waitUntil(5_000) {
            rule.onAllNodesWithText("Paste a link").fetchSemanticsNodes().isNotEmpty()
        }

        // Start cleanly in Dark mode
        rule.runOnUiThread {
            rule.activity.composeController.setThemeMode("dark")
            rule.activity.composeController.settingsStore.update { it.copy(doubleTapSkipSec = 15) }
        }
        rule.waitForIdle()

        // 1. Settings -> Network category -> Private DNS (no URL exposure)
        rule.onNodeWithContentDescription("Settings").performClick()
        rule.waitForIdle()
        rule.onNodeWithText("Network").performScrollTo().performClick()
        rule.waitForIdle()
        rule.onNodeWithText("Private DNS").performScrollTo().performClick()
        rule.waitForIdle()
        rule.onAllNodesWithText("AdGuard DNS").onFirst().assertIsDisplayed()
        rule.onNodeWithText("Test DNS").assertIsDisplayed()
        rule.onNodeWithText("Data saver on mobile").performScrollTo().assertIsDisplayed()
        assertTrue(rule.onAllNodesWithText("adguard-dns.com", substring = true).fetchSemanticsNodes().isEmpty())
        assertTrue(rule.onAllNodesWithText("dns-query", substring = true).fetchSemanticsNodes().isEmpty())
        saveShot("qa_v16_settings_network_dark")

        // Verify circular Back icon button returns cleanly to Settings Root, then system back to Stream
        rule.onNodeWithContentDescription("Back").performClick()
        rule.waitForIdle()
        rule.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() }
        rule.waitForIdle()

        // 2. Launch synthesized local MP4 so PlayerStage + HUD render reliably
        val sampleFile = File(rule.activity.cacheDir, "qa_hud_sample.mp4")
        synthesizePlayableMp4(sampleFile, durationSec = 25)
        val item = PlayerQueueItem(
            id = "qa_hud_local_mp4",
            title = "Midnight City — Live Session 4K",
            subtitle = "Device file",
            sourceUrl = Uri.fromFile(sampleFile).toString(),
            durationSec = 25L,
            isLocal = true,
            localUri = Uri.fromFile(sampleFile)
        )
        rule.runOnUiThread {
            rule.activity.composeController.startQueuePlayback(listOf(item), 0)
        }
        rule.waitUntil(5_000) {
            rule.onAllNodesWithContentDescription("Back 15 seconds").fetchSemanticsNodes().isNotEmpty()
        }
        rule.runOnUiThread { rule.activity.composeController.dismissToast() }
        rule.onNodeWithContentDescription("Back 15 seconds").assertIsDisplayed()
        rule.onNodeWithContentDescription("Forward 15 seconds").assertIsDisplayed()
        rule.onAllNodesWithText("15").onFirst().assertIsDisplayed()
        saveShot("qa_v16_hud_portrait_dark")

        // Tap HUD Forward 15 seconds button directly (verifies HUD transport spring + seek)
        rule.onNodeWithContentDescription("Forward 15 seconds").performClick()
        rule.waitForIdle()

        // Hide HUD cleanly via clear upper-left video stage gap, then double-tap right stage for spring overlay
        rule.onNodeWithTag("playerVideoStage").performTouchInput {
            click(Offset(width * 0.24f, height * 0.31f))
        }
        rule.waitUntil(3_000) {
            rule.onAllNodesWithContentDescription("Controls unlocked").fetchSemanticsNodes().isEmpty()
        }
        rule.onNodeWithTag("playerVideoStage").performTouchInput {
            doubleClick(Offset(width * 0.80f, height * 0.50f))
        }
        rule.waitUntil(3_000) {
            rule.onAllNodesWithText("+15s").fetchSemanticsNodes().isNotEmpty()
        }
        saveShot("qa_v16_hud_doubletap_spring")

        // Bring HUD back and enter Fullscreen Landscape
        rule.onNodeWithTag("playerVideoStage").performTouchInput {
            click(Offset(width * 0.50f, height * 0.50f))
        }
        rule.waitUntil(3_000) {
            rule.onAllNodesWithContentDescription("Fullscreen").fetchSemanticsNodes().isNotEmpty()
        }
        rule.onNodeWithContentDescription("Fullscreen").performClick()
        rule.waitUntil(5_000) {
            rule.activity.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
        }
        rule.waitForIdle()
        rule.onAllNodesWithContentDescription("Exit fullscreen").onFirst().assertIsDisplayed()
        saveShot("qa_v16_hud_landscape_dark")

        // 3. Stress exact 1ms sequence: hide HUD -> minimize -> immediately close miniplayer within <1ms
        rule.runOnUiThread {
            val ctrl = rule.activity.composeController
            ctrl.minimizePlayer()
            ctrl.closePlayerCompletely()
        }
        rule.waitUntil(5_000) {
            rule.activity.resources.configuration.orientation == Configuration.ORIENTATION_PORTRAIT &&
                !rule.activity.composeController.ui.value.isFullscreen &&
                !rule.activity.composeController.ui.value.isPlayerOpen &&
                rule.activity.composeController.ui.value.activeItem == null
        }
        rule.waitForIdle()
        assertEquals(Configuration.ORIENTATION_PORTRAIT, rule.activity.resources.configuration.orientation)
        assertEquals(ActivityInfo.SCREEN_ORIENTATION_PORTRAIT, rule.activity.requestedOrientation)
        assertFalse(rule.activity.composeController.ui.value.isFullscreen)
        assertFalse(rule.activity.composeController.ui.value.isPlayerOpen)
        assertNull(rule.activity.composeController.ui.value.activeItem)
        saveShot("qa_v16_after_1ms_miniplayer_close_portrait")

        // 4. Real UI tap check: play -> enter Fullscreen -> minimize (HUD/Back) -> tap Close mini player X -> must stay Portrait
        rule.runOnUiThread {
            rule.activity.composeController.startQueuePlayback(listOf(item), 0)
        }
        rule.waitUntil(5_000) {
            rule.onAllNodesWithContentDescription("Fullscreen").fetchSemanticsNodes().isNotEmpty()
        }
        rule.onNodeWithContentDescription("Fullscreen").performClick()
        rule.waitUntil(5_000) {
            rule.activity.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
        }
        rule.onAllNodesWithContentDescription("Exit fullscreen").onFirst().performClick()
        rule.waitUntil(5_000) {
            rule.activity.resources.configuration.orientation == Configuration.ORIENTATION_PORTRAIT
        }
        rule.onNodeWithText("Back").performClick()
        rule.waitUntil(3_000) {
            rule.onAllNodesWithContentDescription("Close mini player").fetchSemanticsNodes().isNotEmpty()
        }
        rule.onNodeWithContentDescription("Close mini player").performClick()
        rule.waitForIdle()
        assertEquals(Configuration.ORIENTATION_PORTRAIT, rule.activity.resources.configuration.orientation)
        assertEquals(ActivityInfo.SCREEN_ORIENTATION_PORTRAIT, rule.activity.requestedOrientation)
        // Verify top chrome no longer has global Search or YP Profile badge
        rule.onAllNodesWithContentDescription("Search").assertCountEquals(0)
        rule.onAllNodesWithContentDescription("My Profile").assertCountEquals(0)

        // Verify My Profile lives inside Home Card Carousel (Card 3 of 3)
        rule.onNodeWithContentDescription("Home").performClick()
        rule.waitForIdle()
        rule.onNodeWithContentDescription("Card 3 of 3").performClick()
        rule.waitForIdle()
        rule.onNodeWithContentDescription("My Profile").assertIsDisplayed()
        saveShot("qa_v16_home_carousel_profile")
        sampleFile.delete()
    }
}
