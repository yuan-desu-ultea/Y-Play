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

    fun onEnterOrUpdateFullscreen(
        fullscreen: Boolean,
        orientationMode: String,
        currentActivityOrientation: Int
    ): Decision {
        val normalizedMode = orientationMode.trim().lowercase().ifBlank { "auto" }
        if (fullscreen) {
            if (!isFullscreenActive) {
                savedOrientationBeforeFullscreen = currentActivityOrientation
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

        // Exiting fullscreen cleanly back to saved caller orientation (never forcibly rotating on miniplayer close)
        val wasFs = isFullscreenActive
        isFullscreenActive = false
        activeMode = "auto"
        val restoreOri = if (wasFs) {
            val prev = savedOrientationBeforeFullscreen
            savedOrientationBeforeFullscreen = null
            prev ?: ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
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
     * Closing miniplayer when already minimized or non-fullscreen must NEVER trigger rotation.
     */
    fun onMinimizeOrClose(wasFullscreen: Boolean): Decision {
        if (!wasFullscreen && !isFullscreenActive) {
            onTrace("minimize_or_close", "noop_no_orientation_change")
            return Decision(
                shouldApplySystemBars = false,
                hideSystemBars = false,
                requestedOrientation = null,
                reason = "miniplayer_close_preserve_orientation"
            )
        }
        return onEnterOrUpdateFullscreen(
            fullscreen = false,
            orientationMode = "auto",
            currentActivityOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        )
    }
}
