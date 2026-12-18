package com.yplay.player.ui

import android.content.ContentValues
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.yplay.player.MainActivity
import com.yplay.player.playback.synthesizePlayableMp4
import com.yplay.player.ui.icons.MainNavTab
import com.yplay.player.ui.state.PlayerQueueItem
import com.yplay.player.ui.state.SettingsSubPage
import com.yplay.player.update.UpdateApkVariant
import com.yplay.player.update.UpdateManifest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.io.FileOutputStream

/**
 * Targeted QA verification focused on Audio Now Playing (Part E), 10-band float Preamp EQ (Part F),
 * resolved navigation/orientation bugs (A1-A4), Home Discover YT-only search (Part D1),
 * and XiTrue Variation C + Instagram Share PNG sheet (Part G0/G4).
 */
@RunWith(AndroidJUnit4::class)
class AudioAndBugResolveComposeTest {

    @get:Rule
    val rule = createAndroidComposeRule<MainActivity>()

    private fun saveShot(name: String, isDialogSheet: Boolean = false) {
        val qaDir = File(rule.activity.filesDir, "qa_compose_v140").apply { mkdirs() }
        Thread.sleep(150L)
        rule.waitForIdle()
        val bmp = try {
            if (isDialogSheet) {
                val dialogs = rule.onAllNodes(isDialog())
                val lastIdx = (dialogs.fetchSemanticsNodes().size - 1).coerceAtLeast(0)
                dialogs[lastIdx].captureToImage().asAndroidBitmap()
            } else {
                rule.onRoot().captureToImage().asAndroidBitmap()
            }
        } catch (_: Throwable) {
            Thread.sleep(350L)
            rule.waitForIdle()
            if (isDialogSheet) {
                val dialogs = rule.onAllNodes(isDialog())
                val lastIdx = (dialogs.fetchSemanticsNodes().size - 1).coerceAtLeast(0)
                dialogs[lastIdx].captureToImage().asAndroidBitmap()
            } else {
                rule.onRoot().captureToImage().asAndroidBitmap()
            }
        }
        FileOutputStream(File(qaDir, "$name.png")).use { out ->
            bmp.compress(Bitmap.CompressFormat.PNG, 92, out)
            out.fd.sync()
        }
        // Persist in shared Pictures/YPlay_QA so adb pull works reliably after instrumentation exit
        runCatching {
            val resolver = rule.activity.contentResolver
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, "$name.png")
                put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/YPlay_QA")
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
            val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
            if (uri != null) {
                resolver.openOutputStream(uri)?.use { out ->
                    bmp.compress(Bitmap.CompressFormat.PNG, 95, out)
                    out.flush()
                }
                values.clear()
                values.put(MediaStore.Images.Media.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
            }
        }
    }

    @Test
    fun audioNowPlayingAndTenBandEqWorkCleanlyInDarkAndLightModes() {
        val sampleMp4 = File(rule.activity.cacheDir, "qa_audio_recheck.mp4")
        synthesizePlayableMp4(sampleMp4, durationSec = 30)
        try {
            rule.runOnUiThread {
                val ctrl = rule.activity.composeController
                ctrl.setThemeMode("dark")
                val items = listOf(
                    PlayerQueueItem(
                        id = "audio_track_1",
                        title = "Midnight Vinyl Echoes (Audio QA)",
                        subtitle = "Y Play Synth • 48kHz",
                        sourceUrl = Uri.fromFile(sampleMp4).toString(),
                        durationSec = 10L,
                        isLocal = true,
                        localUri = Uri.fromFile(sampleMp4)
                    ),
                    PlayerQueueItem(
                        id = "audio_track_2",
                        title = "Carmine Reverb Study",
                        subtitle = "Y Play Synth • Next",
                        sourceUrl = Uri.fromFile(sampleMp4).toString(),
                        durationSec = 10L,
                        isLocal = true,
                        localUri = Uri.fromFile(sampleMp4)
                    )
                )
                ctrl.startQueuePlayback(items, 0)
                ctrl.onLocalSubtitleLoaded(
                    "lyrics.vtt",
                    "WEBVTT\n\n00:00:00.000 --> 00:00:10.000\nFloat 10-band EQ & Live Audio Stage active"
                )
            }
            rule.waitUntil(5_000) {
                rule.onAllNodesWithText("Midnight Vinyl Echoes (Audio QA)").fetchSemanticsNodes().isNotEmpty()
            }

            // Enter Audio Now Playing (Page 3)
            rule.onNodeWithText("Audio").performClick()
            rule.waitUntil(3_000) {
                rule.onAllNodesWithText("Now playing").fetchSemanticsNodes().isNotEmpty()
            }
            rule.runOnUiThread { rule.activity.composeController.dismissToast() }
            rule.waitForIdle()
            rule.onAllNodesWithText("Midnight Vinyl Echoes (Audio QA)").onFirst().assertIsDisplayed()
            rule.onNodeWithText("EQ").assertIsDisplayed()
            rule.onNodeWithText("Sleep").assertIsDisplayed()
            rule.onNodeWithText("Queue (2)").assertIsDisplayed()
            rule.onAllNodesWithText("Float 10-band EQ & Live Audio Stage active").assertCountEquals(0)
            saveShot("qa_audio_dark")

            // Verify Shuffle & Repeat morph controls work cleanly
            rule.onNodeWithContentDescription("Shuffle off").performClick()
            rule.waitForIdle()
            rule.onNodeWithContentDescription("Shuffle on").assertIsDisplayed()
            rule.onNodeWithContentDescription("Repeat off").performClick()
            rule.waitForIdle()
            rule.onNodeWithContentDescription("Repeat all").assertIsDisplayed()

            // Verify Queue modal opens and switches track smoothly
            rule.onNodeWithText("Queue (2)").performClick()
            rule.waitForIdle()
            rule.onNodeWithText("Up Next").assertIsDisplayed()
            rule.onAllNodesWithText("Carmine Reverb Study").onFirst().performClick()
            rule.waitUntil(3_000) {
                rule.onAllNodesWithText("Carmine Reverb Study").fetchSemanticsNodes().isNotEmpty()
            }

            // Open 10-band Parametric Preamp EQ modal in Dark Mode -> capture qa_eq_dark
            rule.runOnUiThread { rule.activity.composeController.dismissToast() }
            rule.onNodeWithText("EQ").performClick()
            rule.waitForIdle()
            rule.onNodeWithText("Equalizer").assertIsDisplayed()
            rule.onNodeWithText("32-bit float · Auto headroom limiter").assertIsDisplayed()
            rule.onNodeWithText("Auto headroom").assertIsDisplayed()
            rule.onNodeWithText("Reset").assertIsDisplayed()
            rule.onNodeWithText("Bass").performScrollTo().performClick()
            rule.waitForIdle()
            saveShot("qa_eq_dark", isDialogSheet = true)
            rule.runOnUiThread { rule.activity.composeController.setShowAudioEqSheet(false) }
            rule.waitForIdle()

            // Switch to Light Mode & recheck Audio Now Playing + 10-band EQ Sheet + Settings > Audio
            rule.runOnUiThread { rule.activity.composeController.setThemeMode("light") }
            rule.waitForIdle()
            rule.onNodeWithText("Now playing").assertIsDisplayed()
            saveShot("qa_audio_light")

            rule.onNodeWithText("EQ").performClick()
            rule.waitForIdle()
            rule.onNodeWithText("Equalizer").assertIsDisplayed()
            saveShot("qa_eq_light", isDialogSheet = true)
            rule.runOnUiThread { rule.activity.composeController.setShowAudioEqSheet(false) }
            rule.waitForIdle()

            // Close audio player completely, open Settings > Audio and verify embedded 10-band panel in Light & Dark
            rule.runOnUiThread {
                val ctrl = rule.activity.composeController
                ctrl.closePlayerCompletely()
                ctrl.openSettingsSubPage(SettingsSubPage.AUDIO)
            }
            rule.waitForIdle()
            rule.onNodeWithText("Auto headroom").assertIsDisplayed()
            saveShot("qa_settings_audio_light")
            rule.runOnUiThread { rule.activity.composeController.setThemeMode("dark") }
            rule.waitForIdle()
            saveShot("qa_settings_audio_dark")
        } finally {
            rule.runOnUiThread {
                rule.activity.composeController.closePlayerCompletely()
                rule.activity.composeController.setThemeMode("dark")
            }
            sampleMp4.delete()
        }
    }

    @Test
    fun bugFixesA1ToA4HomeDiscoverAndXiTrueVariationCVerifyCleanly() {
        // A3: Verify singleTask launchMode
        @Suppress("DEPRECATION")
        val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            rule.activity.packageManager.getActivityInfo(
                rule.activity.componentName,
                PackageManager.ComponentInfoFlags.of(0L)
            )
        } else {
            rule.activity.packageManager.getActivityInfo(rule.activity.componentName, 0)
        }
        assertEquals(ActivityInfo.LAUNCH_SINGLE_TASK, info.launchMode)

        // Part C4: Verify Stream has Playlists / Downloads / Local chips and NO duplicate YT Feed chip
        rule.waitUntil(5_000) {
            rule.onAllNodesWithText("Paste a link").fetchSemanticsNodes().isNotEmpty()
        }
        rule.onNodeWithText("Playlists").assertIsDisplayed()
        rule.onNodeWithText("Downloads").assertIsDisplayed()
        rule.onNodeWithText("Local").assertIsDisplayed()
        rule.onAllNodesWithText("YT Feed").assertCountEquals(0)

        // A2: Multi-tab stack preservation (Home -> Library -> switch to Stream -> switch back to Home keeps Library)
        rule.onNodeWithContentDescription("Home").performClick()
        rule.waitForIdle()
        rule.onNodeWithText("Discover").assertIsDisplayed()
        rule.onNodeWithText("See full card").assertIsDisplayed()
        // Scroll action row into view on LazyColumn so Library sits cleanly above floating bottom NavPillBar
        rule.onNodeWithTag("homeLazyList").performScrollToNode(hasText("+ Add videos"))
        rule.waitForIdle()
        rule.onNodeWithText("Library").performClick()
        rule.waitForIdle()
        rule.onNodeWithText("Folders").assertIsDisplayed()

        rule.onNodeWithContentDescription("Stream").performClick()
        rule.waitForIdle()
        rule.onNodeWithText("Paste a link").assertIsDisplayed()

        rule.onNodeWithContentDescription("Home").performClick()
        rule.waitForIdle()
        rule.onNodeWithText("Folders").assertIsDisplayed()
        rule.onNodeWithContentDescription("Back").performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("homeLazyList").performScrollToIndex(0)
        rule.waitForIdle()
        rule.onNodeWithText("Discover").assertIsDisplayed()

        // Part D1: Dedicated YouTube Discover search bar (no recent search history, collapses cards while typing)
        rule.onAllNodesWithText("Recent searches").assertCountEquals(0)
        rule.onNodeWithTag("homeDiscoverInput").performTextInput("ambient guitar")
        rule.waitForIdle()
        rule.onAllNodesWithText("See full card").assertCountEquals(0)
        rule.onNodeWithContentDescription("Close search").performClick()
        rule.waitForIdle()
        rule.onNodeWithText("See full card").assertIsDisplayed()
        saveShot("qa_home_discover_dark")

        // Part G0 & G4: XiTrue Swipeable Morph Card & Share Card PNG preview
        rule.onNodeWithTag("homeLazyList").performScrollToNode(hasText("See full card"))
        rule.waitForIdle()
        rule.onNodeWithText("See full card").performClick()
        rule.waitForIdle()
        Thread.sleep(500L)
        rule.waitForIdle()
        rule.onAllNodesWithText("Highest time watched").onLast().assertIsDisplayed()
        rule.onAllNodesWithText("Watch activity").onLast().assertIsDisplayed()
        rule.onAllNodesWithText("Tasks").onFirst().assertIsDisplayed()
        rule.onAllNodesWithText("Ranks").onFirst().assertIsDisplayed()
        rule.onNodeWithText("Private .html").assertIsDisplayed()
        rule.onNodeWithText("Share Card PNG").assertIsDisplayed()
        saveShot("qa_xitrue_v3_dark", isDialogSheet = true)

        // Tap Ranks tab -> verify all 8 ranks including Crimson & Silver 200 pts visible
        rule.onAllNodesWithText("Ranks").onFirst().performClick()
        rule.waitForIdle()
        rule.onNodeWithText("2. Silver").assertIsDisplayed()
        rule.onNodeWithTag("xtRanksLazyRow").performScrollToNode(hasText("8. Crimson", substring = true))
        rule.waitForIdle()
        rule.onNodeWithText("8. Crimson", substring = true).assertIsDisplayed()
        saveShot("qa_xitrue_ranks_dark", isDialogSheet = true)

        // Return to XT Card tab -> open Share Card PNG sheet
        rule.onAllNodesWithText("XT Card").onFirst().performClick()
        rule.waitForIdle()
        rule.onNodeWithText("Share Card PNG").performClick()
        rule.waitForIdle()
        rule.onNodeWithText("Share card PNG").assertIsDisplayed()
        rule.onNodeWithText("Story 9:16").assertIsDisplayed()
        rule.onNodeWithText("Feed 4:5").assertIsDisplayed()
        rule.onNodeWithText("Share PNG").assertIsDisplayed()
        rule.onNodeWithText("Save PNG").assertIsDisplayed()
        saveShot("qa_xitrue_share_dark", isDialogSheet = true)

        rule.runOnUiThread { rule.activity.composeController.setShowXiTrueCard(false) }
        rule.waitForIdle()

        // A1 & A4: Portrait Player minimize/close preserves portrait orientation & exiting fullscreen restores HUD
        val sampleMp4 = File(rule.activity.cacheDir, "qa_bug_recheck.mp4")
        synthesizePlayableMp4(sampleMp4, durationSec = 8)
        try {
            assertEquals(Configuration.ORIENTATION_PORTRAIT, rule.activity.resources.configuration.orientation)
            rule.runOnUiThread {
                rule.activity.composeController.startQueuePlayback(
                    listOf(
                        PlayerQueueItem(
                            id = "qa_a1_a4",
                            title = "Bug Fix Check Clip",
                            subtitle = "Local",
                            sourceUrl = Uri.fromFile(sampleMp4).toString(),
                            durationSec = 8L,
                            isLocal = true,
                            localUri = Uri.fromFile(sampleMp4)
                        )
                    ),
                    0
                )
            }
            rule.waitUntil(5_000) {
                rule.onAllNodesWithText("Bug Fix Check Clip").fetchSemanticsNodes().isNotEmpty()
            }
            // A4: Hide HUD then simulate fullscreen exit -> HUD auto-restores
            rule.onNodeWithTag("playerVideoStage").performTouchInput { click(topLeft + Offset(48f, 48f)) }
            rule.waitUntil(3_000) {
                rule.onAllNodesWithContentDescription("Controls unlocked").fetchSemanticsNodes().isEmpty()
            }
            rule.runOnUiThread { rule.activity.composeController.toggleFullscreen() }
            rule.waitForIdle()
            rule.runOnUiThread { rule.activity.composeController.toggleFullscreen() }
            rule.waitUntil(3_000) {
                rule.onAllNodesWithContentDescription("Controls unlocked").fetchSemanticsNodes().isNotEmpty()
            }

            // A1: Minimize & close miniplayer without triggering unwanted orientation flip
            rule.runOnUiThread { rule.activity.composeController.minimizePlayer() }
            rule.waitForIdle()
            assertEquals(Configuration.ORIENTATION_PORTRAIT, rule.activity.resources.configuration.orientation)
            rule.runOnUiThread { rule.activity.composeController.closePlayerCompletely() }
            rule.waitForIdle()
            assertEquals(Configuration.ORIENTATION_PORTRAIT, rule.activity.resources.configuration.orientation)
        } finally {
            rule.runOnUiThread { rule.activity.composeController.closePlayerCompletely() }
            sampleMp4.delete()
        }

        // Updater sheet lets users choose Small vs Universal package directly before install
        val previewManifest = UpdateManifest(
            channel = "beta",
            versionName = "1.3.5-BETA",
            versionCode = 10L,
            apkUrl = "https://github.com/yuan-desu-ultea/Y-Play/releases/download/v1.3.5-BETA/yplay-v1.3.5-BETA-x86_64-release-signed.apk",
            sha256 = "a".repeat(64),
            sizeBytes = 70_178_039L,
            minSdk = 29,
            mandatory = false,
            notes = listOf("Small vs Universal package selector", "Minor bugs fixed & verified"),
            packageVariants = listOf(
                UpdateApkVariant(
                    isUniversal = false,
                    label = "Small (x86_64)",
                    abiTag = "x86_64",
                    apkUrl = "https://github.com/yuan-desu-ultea/Y-Play/releases/download/v1.3.5-BETA/yplay-v1.3.5-BETA-x86_64-release-signed.apk",
                    sha256 = "a".repeat(64),
                    sizeBytes = 70_178_039L,
                    recommended = true
                ),
                UpdateApkVariant(
                    isUniversal = true,
                    label = "Universal",
                    abiTag = "universal",
                    apkUrl = "https://github.com/yuan-desu-ultea/Y-Play/releases/download/v1.3.5-BETA/yplay-v1.3.5-BETA-universal-release-signed.apk",
                    sha256 = "b".repeat(64),
                    sizeBytes = 212_622_472L,
                    recommended = false
                )
            ),
            selectedVariantAbi = "x86_64"
        )
        try {
            rule.runOnUiThread {
                rule.activity.composeController.updateManager.showManifestForTestOrPreview(previewManifest)
            }
            rule.waitForIdle()
            rule.onNodeWithText("Package build").assertIsDisplayed()
            rule.onNodeWithText("Small").assertIsDisplayed()
            rule.onNodeWithText("Universal").assertIsDisplayed()
            rule.onNodeWithTag("updatePrimaryActionButton")
                .performScrollTo()
                .assert(hasText("Small (x86_64)", substring = true))
            rule.onNodeWithText("Universal").performClick()
            rule.waitForIdle()
            rule.onNodeWithText("v1.3.5-BETA • Universal", substring = true).assertIsDisplayed()
            rule.onNodeWithTag("updatePrimaryActionButton")
                .performScrollTo()
                .assert(hasText("Universal", substring = true))
            saveShot("qa_update_pkg_dark", isDialogSheet = true)
        } finally {
            rule.runOnUiThread { rule.activity.composeController.updateManager.dismissForLater() }
            rule.waitForIdle()
        }
    }
}
