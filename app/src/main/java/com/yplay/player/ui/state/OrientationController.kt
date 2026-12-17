package com.yplay.player.ui.state

import android.content.pm.ActivityInfo

/**
 * Pure orientation & fullscreen state machine (Phase 0/1: A1 & A4).
 * Ensures closing or minimizing a non-fullscreen / miniplayer session NEVER rotates the host,
 * and exiting fullscreen restores the orientation captured prior to entering player fullscreen.
 */
class OrientationController(
    private val onTrace: (event: String, detail: String) -> Unit = { _, _ -> }
) {
    data class Decision(
        val shouldApplySystemBars: Boolean,
        val hideSystemBars: Boolean,
        val requestedOrientation: Int?, // null = leave Activity requestedOrientation untouched
        val reason: String
    )

    private var savedOrientationBeforeFullscreen: Int? = null
    var isFullscreenActive: Boolean = false
        private set
    var activeMode: String = "auto"
        private set

    companion object {
        fun isLandscapeOrientation(orientation: Int): Boolean = when (orientation) {
            ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE,
            ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE,
            ActivityInfo.SCREEN_ORIENTATION_REVERSE_LANDSCAPE,
            ActivityInfo.SCREEN_ORIENTATION_USER_LANDSCAPE -> true
            else -> false
        }

        fun sanitizePortraitRestore(saved: Int?): Int = when (saved) {
            ActivityInfo.SCREEN_ORIENTATION_PORTRAIT,
            ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT,
            ActivityInfo.SCREEN_ORIENTATION_USER_PORTRAIT,
            ActivityInfo.SCREEN_ORIENTATION_REVERSE_PORTRAIT -> saved
            else -> ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        }
    }

    fun onEnterOrUpdateFullscreen(
        fullscreen: Boolean,
        orientationMode: String,
        currentActivityOrientation: Int
    ): Decision {
        val normalizedMode = orientationMode.trim().lowercase().ifBlank { "auto" }
        if (fullscreen) {
            if (!isFullscreenActive) {
                savedOrientationBeforeFullscreen = sanitizePortraitRestore(currentActivityOrientation)
            }
            isFullscreenActive = true
            activeMode = normalizedMode
            val targetOri = when (normalizedMode) {
                "landscape" -> ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                "portrait" -> ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
                else -> currentActivityOrientation
            }
            onTrace(
                "enter_fullscreen",
                "mode=$normalizedMode saved=$savedOrientationBeforeFullscreen target=$targetOri"
            )
            return Decision(
                shouldApplySystemBars = true,
                hideSystemBars = true,
                requestedOrientation = targetOri,
                reason = "enter_fullscreen:$normalizedMode"
            )
        }

        // Exiting fullscreen cleanly back to saved caller portrait orientation (never UNSPECIFIED/landscape on miniplayer close)
        val wasFs = isFullscreenActive
        isFullscreenActive = false
        activeMode = "auto"
        val restoreOri = if (wasFs) {
            val prev = savedOrientationBeforeFullscreen
            savedOrientationBeforeFullscreen = null
            sanitizePortraitRestore(prev)
        } else {
            null
        }
        onTrace("exit_fullscreen", "wasFs=$wasFs restoreOri=$restoreOri")
        return Decision(
            shouldApplySystemBars = wasFs,
            hideSystemBars = false,
            requestedOrientation = restoreOri,
            reason = if (wasFs) "exit_fullscreen" else "noop_already_windowed"
        )
    }

    /**
     * Closing miniplayer when already minimized or non-fullscreen must NEVER trigger landscape rotation,
     * and recovers cleanly back to portrait if a rapid 1ms minimize/close overlapped a landscape transition.
     */
    fun onMinimizeOrClose(
        wasFullscreen: Boolean,
        currentActivityOrientation: Int = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED,
        inLandscapeConfig: Boolean = false
    ): Decision {
        val landscapeActive = isLandscapeOrientation(currentActivityOrientation) || inLandscapeConfig
        if (!wasFullscreen && !isFullscreenActive && !landscapeActive) {
            onTrace("minimize_or_close", "noop_no_orientation_change")
            return Decision(
                shouldApplySystemBars = false,
                hideSystemBars = false,
                requestedOrientation = null,
                reason = "miniplayer_close_preserve_orientation"
            )
        }
        val wasFsState = wasFullscreen || isFullscreenActive
        isFullscreenActive = false
        activeMode = "auto"
        val prev = savedOrientationBeforeFullscreen
        savedOrientationBeforeFullscreen = null
        val restoreOri = sanitizePortraitRestore(prev)
        onTrace(
            "minimize_or_close_recover",
            "wasFullscreen=$wasFullscreen wasFsState=$wasFsState landscapeActive=$landscapeActive restoreOri=$restoreOri"
        )
        return Decision(
            shouldApplySystemBars = wasFsState,
            hideSystemBars = false,
            requestedOrientation = restoreOri,
            reason = if (wasFsState) "exit_fullscreen" else "miniplayer_close_recover_portrait"
        )
    }
}
