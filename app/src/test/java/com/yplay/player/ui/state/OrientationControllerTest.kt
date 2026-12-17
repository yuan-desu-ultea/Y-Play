package com.yplay.player.ui.state

import android.content.pm.ActivityInfo
import com.yplay.player.diagnostics.DiagnosticsManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OrientationControllerTest {

    @Test
    fun closingMiniplayerWhenNotFullscreenNeverTouchesOrientation() {
        val traces = mutableListOf<String>()
        val ctrl = OrientationController { ev, _ -> traces += ev }

        val decision = ctrl.onMinimizeOrClose(wasFullscreen = false)

        assertFalse(decision.shouldApplySystemBars)
        assertNull(decision.requestedOrientation)
        assertEquals("miniplayer_close_preserve_orientation", decision.reason)
        assertTrue(traces.contains("minimize_or_close"))
    }

    @Test
    fun enteringLandscapeFullscreenAndExitingRestoresCallerOrientation() {
        val ctrl = OrientationController()
        val enter = ctrl.onEnterOrUpdateFullscreen(
            fullscreen = true,
            orientationMode = "landscape",
            currentActivityOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        )
        assertTrue(enter.hideSystemBars)
        assertEquals(ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE, enter.requestedOrientation)
        assertTrue(ctrl.isFullscreenActive)

        val exit = ctrl.onMinimizeOrClose(wasFullscreen = true)
        assertTrue(exit.shouldApplySystemBars)
        assertFalse(exit.hideSystemBars)
        assertEquals(ActivityInfo.SCREEN_ORIENTATION_PORTRAIT, exit.requestedOrientation)
        assertFalse(ctrl.isFullscreenActive)
    }

    @Test
    fun fullscreenEnteredFromUnspecifiedRestoresPortraitNotUnspecified() {
        val ctrl = OrientationController()
        ctrl.onEnterOrUpdateFullscreen(
            fullscreen = true,
            orientationMode = "landscape",
            currentActivityOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        )
        val exit = ctrl.onMinimizeOrClose(wasFullscreen = true)
        assertEquals(ActivityInfo.SCREEN_ORIENTATION_PORTRAIT, exit.requestedOrientation)
        assertFalse(ctrl.isFullscreenActive)
    }

    @Test
    fun rapidHudExitFollowedByMiniplayerCloseWithin1msNeverOrientsToLandscape() {
        val ctrl = OrientationController()
        ctrl.onEnterOrUpdateFullscreen(
            fullscreen = true,
            orientationMode = "landscape",
            currentActivityOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        )
        val firstExit = ctrl.onMinimizeOrClose(
            wasFullscreen = true,
            currentActivityOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE,
            inLandscapeConfig = true
        )
        assertEquals(ActivityInfo.SCREEN_ORIENTATION_PORTRAIT, firstExit.requestedOrientation)

        // 1ms later: closePlayerCompletely fires before WM finished config transition
        val immediateClose = ctrl.onMinimizeOrClose(
            wasFullscreen = false,
            currentActivityOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT,
            inLandscapeConfig = true
        )
        assertEquals(ActivityInfo.SCREEN_ORIENTATION_PORTRAIT, immediateClose.requestedOrientation)
        assertFalse(OrientationController.isLandscapeOrientation(immediateClose.requestedOrientation ?: -1))
    }

    @Test
    fun debugLogSanitizerRedactsCookiesBearerAndQueryParams() {
        val raw = """
            GET https://example.com/reel/abc?token=secret123&igsh=xyz
            Cookie: sessionid=supersecret; csrftoken=abc123
            Authorization: Bearer eyJhbGciOi.payload.sig
            Set-Cookie: ds_user_id=999; HttpOnly
        """.trimIndent()
        val clean = DiagnosticsManager.sanitizeText(raw)
        assertFalse(clean.contains("secret123"))
        assertFalse(clean.contains("supersecret"))
        assertFalse(clean.contains("eyJhbGciOi"))
        assertFalse(clean.contains("ds_user_id=999"))
        assertTrue(clean.contains("[redacted]"))
    }
}
