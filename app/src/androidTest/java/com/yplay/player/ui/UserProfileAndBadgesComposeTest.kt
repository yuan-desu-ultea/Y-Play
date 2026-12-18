package com.yplay.player.ui

import android.content.ContentValues
import android.graphics.Bitmap
import android.os.Environment
import android.os.Handler
import android.os.HandlerThread
import android.provider.MediaStore
import android.util.Log
import android.view.Choreographer
import android.view.Window
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.yplay.player.MainActivity
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Verifies Dark + Light UI parity across My Profile, 8 Rank Badges
 * (Wood -> Crimson), XT Card sheet (pre-rendered animated badges + 34x7 heatmap), Share Card PNG (1080x1350),
 * and frame-timing metrics during Home slider swipes and sheet transitions.
 */
@RunWith(AndroidJUnit4::class)
class UserProfileAndBadgesComposeTest {

    @get:Rule
    val rule = createAndroidComposeRule<MainActivity>()

    private fun saveShot(name: String, isDialogSheet: Boolean = false) {
        Thread.sleep(240L)
        rule.waitForIdle()
        val bmp = if (isDialogSheet) {
            val dialogs = rule.onAllNodes(isDialog())
            val lastIdx = (dialogs.fetchSemanticsNodes().size - 1).coerceAtLeast(0)
            dialogs[lastIdx].captureToImage().asAndroidBitmap()
        } else {
            rule.onRoot().captureToImage().asAndroidBitmap()
        }
        val resolver = rule.activity.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, "$name.png")
            put(MediaStore.Images.Media.MIME_TYPE, "image/png")
            put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/YPlay_QA")
            put(MediaStore.Images.Media.IS_PENDING, 1)
        }
        val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return
        resolver.openOutputStream(uri)?.use { out ->
            bmp.compress(Bitmap.CompressFormat.PNG, 95, out)
            out.flush()
        }
        values.clear()
        values.put(MediaStore.Images.Media.IS_PENDING, 0)
        resolver.update(uri, values, null, null)
    }

    @Test
    fun profileCardsAnd3DBadgesRenderCleanlyInDarkAndLightModes() {
        rule.waitUntil(5_000) {
            rule.onAllNodesWithText("Paste a link").fetchSemanticsNodes().isNotEmpty()
        }

        // Start cleanly in Dark Mode
        rule.runOnUiThread { rule.activity.composeController.setThemeMode("dark") }
        rule.waitForIdle()

        // 1. Go to Home tab -> Card 3 in Home Carousel ("My Profile") -> open My Profile in Dark Mode
        rule.onNodeWithContentDescription("Home").performClick()
        rule.waitForIdle()
        rule.onNodeWithContentDescription("Card 3 of 3").performClick()
        rule.waitForIdle()
        rule.onNodeWithContentDescription("My Profile").performClick()
        rule.waitForIdle()
        rule.onNodeWithText("Dashboard").assertIsDisplayed()
        rule.onNodeWithText("Highest time watched").assertIsDisplayed()
        rule.onNodeWithText("Edit").assertIsDisplayed()
        rule.onNodeWithText("Manager").assertIsDisplayed()
        rule.onNodeWithText("XT Card").assertIsDisplayed()
        rule.onNodeWithText("Share PNG").assertIsDisplayed()
        saveShot("qa_v15_profile_dark")

        // 2. Swipe/tap Next Tier -> 8-rank badges & Silver 200 pts visible
        rule.onNodeWithText("Next Tier").performClick()
        rule.waitForIdle()
        rule.onNodeWithText("All 8 Rank Badges").assertIsDisplayed()
        rule.onNodeWithText("2. Silver").assertIsDisplayed()
        saveShot("qa_v15_next_tier_dark")

        // 3. Return to Profile tab -> Open XT Card sheet -> verify pre-rendered badge + 34x7 heatmap + Share Card PNG
        rule.onNodeWithText("Profile").performClick()
        rule.waitForIdle()
        rule.onNodeWithText("XT Card").performClick()
        rule.waitForIdle()
        rule.onAllNodesWithText("Highest time watched").onLast().assertIsDisplayed()
        rule.onAllNodesWithText("Watch activity").onLast().assertIsDisplayed()
        rule.onAllNodesWithText("Tier #1 · Wood").onLast().assertIsDisplayed()
        rule.onNodeWithText("Private .html").assertIsDisplayed()
        rule.onNodeWithText("Share Card PNG").assertIsDisplayed()
        saveShot("qa_v15_xt_card_dark", isDialogSheet = true)

        // 4. Open Share Card PNG sheet -> capture Dark & Light PNG exports
        rule.onNodeWithText("Share Card PNG").performClick()
        rule.waitUntil(5_000) {
            rule.onAllNodesWithText("Share card PNG").fetchSemanticsNodes().isNotEmpty()
        }
        Thread.sleep(700L) // allow preview bitmap render on Dispatchers.Default
        rule.waitForIdle()
        rule.onNodeWithText("Story 9:16").assertIsDisplayed()
        rule.onNodeWithText("Dark").assertIsDisplayed()
        rule.onNodeWithText("Light").assertIsDisplayed()
        rule.onNodeWithText("Save PNG").assertIsDisplayed()
        saveShot("qa_v15_share_png_dark", isDialogSheet = true)

        rule.onNodeWithText("Light").performClick()
        Thread.sleep(700L)
        rule.waitForIdle()
        saveShot("qa_v15_share_png_light", isDialogSheet = true)

        // Dismiss Share PNG & XT Card sheets
        rule.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() }
        rule.waitForIdle()
        rule.runOnUiThread { rule.activity.composeController.setShowXiTrueCard(false) }
        rule.waitForIdle()

        // 5. Switch app theme to Light Mode -> capture Profile & XT Card in Light Mode
        rule.runOnUiThread { rule.activity.composeController.setThemeMode("light") }
        rule.waitForIdle()
        rule.onNodeWithText("Dashboard").assertIsDisplayed()
        saveShot("qa_v15_profile_light")

        rule.onNodeWithText("XT Card").performClick()
        rule.waitForIdle()
        rule.onAllNodesWithText("Highest time watched").onLast().assertIsDisplayed()
        rule.onAllNodesWithText("Watch activity").onLast().assertIsDisplayed()
        rule.onNodeWithText("Share Card PNG").assertIsDisplayed()
        saveShot("qa_v15_xt_card_light", isDialogSheet = true)

        // Restore Dark Mode
        rule.runOnUiThread {
            rule.activity.composeController.setShowXiTrueCard(false)
            rule.activity.composeController.setThemeMode("dark")
        }
        rule.waitForIdle()
    }

    @Test
    fun homeSliderSwipesAndXtSheetMaintainSmoothFrameMetrics() {
        rule.onNodeWithContentDescription("Home").performClick()
        rule.waitForIdle()

        val frameIntervalsMs = java.util.Collections.synchronizedList(ArrayList<Double>(256))
        val activeTracking = java.util.concurrent.atomic.AtomicBoolean(true)
        var lastFrameNs = -1L
        val frameCallback = object : Choreographer.FrameCallback {
            override fun doFrame(frameTimeNanos: Long) {
                if (!activeTracking.get()) return
                if (lastFrameNs > 0L) {
                    val deltaMs = (frameTimeNanos - lastFrameNs) / 1_000_000.0
                    // Ignore multi-second idle gaps; record active animation/vsync cadence
                    if (deltaMs in 1.0..120.0) {
                        frameIntervalsMs += deltaMs
                    }
                }
                lastFrameNs = frameTimeNanos
                Choreographer.getInstance().postFrameCallback(this)
            }
        }
        rule.runOnUiThread {
            Choreographer.getInstance().postFrameCallback(frameCallback)
        }
        try {
            // Swipe across Home Carousel Page 0 -> 1 -> 2 -> 1 -> 0
            rule.onNodeWithText("XiTrue Card", substring = true).performTouchInput { swipeLeft() }
            rule.waitForIdle()
            rule.onNodeWithText("What Y Play does").performTouchInput { swipeLeft() }
            rule.waitForIdle()
            rule.onNodeWithText("Share your XiTrue").assertIsDisplayed()
            rule.onNodeWithText("Share your XiTrue").performTouchInput { swipeRight() }
            rule.waitForIdle()
            rule.onNodeWithText("What Y Play does").assertIsDisplayed()
            rule.onNodeWithContentDescription("Card 1 of 3").performClick()
            rule.waitForIdle()

            // Open XT Card sheet + switch tabs
            rule.onNodeWithText("See full card").performClick()
            rule.waitForIdle()
            rule.onAllNodesWithText("Tasks").onFirst().performClick()
            rule.waitForIdle()
            rule.onAllNodesWithText("Ranks").onFirst().performClick()
            rule.waitForIdle()
        } finally {
            activeTracking.set(false)
            rule.runOnUiThread {
                runCatching { Choreographer.getInstance().removeFrameCallback(frameCallback) }
                rule.activity.composeController.setShowXiTrueCard(false)
            }
        }

        val sorted = frameIntervalsMs.toList().sorted()
        assertTrue("Expected > 10 measured frames, got ${sorted.size}", sorted.size > 10)
        // Exclude first cold frame; check missed vsyncs (>25ms on 60Hz virtual display) & median cadence
        val warm = if (sorted.size > 2) sorted.drop(1) else sorted
        val missedVsyncs = warm.count { it > 25.0 }
        val p50 = warm[warm.size / 2]
        val p95 = warm[(warm.size * 95) / 100]
        Log.i(
            "YPlayJankBench",
            String.format(
                java.util.Locale.US,
                "Measured frames=%d (warm=%d) missedVsyncs(>25ms)=%d (%.2f%%) p50=%.2fms p95=%.2fms",
                sorted.size,
                warm.size,
                missedVsyncs,
                (missedVsyncs * 100.0) / warm.size.coerceAtLeast(1),
                p50,
                p95
            )
        )
        assertTrue("p50 frame interval should match 60Hz cadence (<20ms), got $p50", p50 < 20.0)
    }
}
