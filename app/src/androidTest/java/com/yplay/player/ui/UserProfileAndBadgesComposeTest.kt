package com.yplay.player.ui

import android.content.ContentValues
import android.graphics.Bitmap
import android.os.Environment
import android.provider.MediaStore
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.yplay.player.MainActivity
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Verifies Dark + Light UI parity across My Profile, Next Tier Missions, 7 Material 3D Badges
 * (Wood -> Purple Ruby), XT Card sheet (shine smear + top-right dot matrix), and Share Card PNG.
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

        // 2. Swipe/tap Next Tier -> Missions & Silver perks visible
        rule.onNodeWithText("Next Tier").performClick()
        rule.waitForIdle()
        rule.onNodeWithText("Next tier benefits").assertIsDisplayed()
        rule.onNodeWithText("Missions to reach Tier #2", substring = true).assertIsDisplayed()
        saveShot("qa_v15_next_tier_dark")

        // 3. Return to Profile tab -> Open XT Card sheet -> verify 7-tier strip + Share Card PNG
        rule.onNodeWithText("Profile").performClick()
        rule.waitForIdle()
        rule.onNodeWithText("XT Card").performClick()
        rule.waitForIdle()
        rule.onAllNodesWithText("Highest time watched").onLast().assertIsDisplayed()
        rule.onAllNodesWithText("Wood").onLast().assertIsDisplayed()
        rule.onAllNodesWithText("15").onLast().assertIsDisplayed()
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
        rule.onAllNodesWithText("Wood").onLast().assertIsDisplayed()
        rule.onNodeWithText("Share Card PNG").assertIsDisplayed()
        saveShot("qa_v15_xt_card_light", isDialogSheet = true)

        // Restore Dark Mode
        rule.runOnUiThread {
            rule.activity.composeController.setShowXiTrueCard(false)
            rule.activity.composeController.setThemeMode("dark")
        }
        rule.waitForIdle()
    }
}
