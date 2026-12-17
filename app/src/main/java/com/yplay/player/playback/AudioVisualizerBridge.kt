package com.yplay.player.playback

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.audiofx.Visualizer
import android.os.PowerManager
import androidx.compose.runtime.Immutable
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.sin

@Immutable
data class AudioVisualizerFrame(
    val bins: List<Float> = List(36) { 0.08f },
    val bassEnergy: Float = 0.05f,
    val isLiveSessionActive: Boolean = false
)

/**
 * Low-overhead 20Hz audio spectrum bridge wrapping `android.media.audiofx.Visualizer`.
 * Falls back cleanly to calm ambient or procedural rhythm when `RECORD_AUDIO` isn't granted,
 * hardware offload suppresses FFT capture, or Battery Saver / Reduce Motion is active.
 */
class AudioVisualizerBridge(private val appContext: Context) {

    private val _frame = MutableStateFlow(AudioVisualizerFrame())
    val frame: StateFlow<AudioVisualizerFrame> = _frame.asStateFlow()

    private var visualizer: Visualizer? = null
    private var attachedSessionId: Int = -1
    private val smoothedBins = FloatArray(36) { 0.08f }
    private var smoothedBass = 0.05f
    private var lastProceduralPublishMs: Long = 0L

    @Synchronized
    fun updateSession(
        audioSessionId: Int,
        isPlaying: Boolean,
        enabled: Boolean,
        reducedMotion: Boolean
    ) {
        if (!enabled || !isPlaying || reducedMotion || isBatterySaverActive()) {
            release()
            if (reducedMotion || isBatterySaverActive() || !enabled) {
                _frame.value = AudioVisualizerFrame(
                    bins = List(36) { idx -> 0.14f + 0.08f * sin(idx * 0.35f) },
                    bassEnergy = 0f,
                    isLiveSessionActive = false
                )
            }
            return
        }

        val hasRecordPerm = ContextCompat.checkSelfPermission(
            appContext,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED

        if (!hasRecordPerm || audioSessionId <= 0) {
            release()
            return
        }

        if (attachedSessionId == audioSessionId && visualizer != null) {
            runCatching { if (visualizer?.enabled != true) visualizer?.enabled = true }
            return
        }

        release()
        attachedSessionId = audioSessionId
        runCatching {
            val vis = Visualizer(audioSessionId)
            val range = Visualizer.getCaptureSizeRange()
            val captureSize = 256.coerceIn(range[0], range[1])
            vis.captureSize = captureSize
            val maxRate = Visualizer.getMaxCaptureRate()
            val targetRate = minOf(maxRate, 20_000) // max 20Hz
            vis.setDataCaptureListener(
                object : Visualizer.OnDataCaptureListener {
                    override fun onWaveFormDataCapture(v: Visualizer?, waveform: ByteArray?, samplingRate: Int) = Unit

                    override fun onFftDataCapture(v: Visualizer?, fft: ByteArray?, samplingRate: Int) {
                        if (fft == null || fft.size < 8) return
                        processFftBytes(fft)
                    }
                },
                targetRate,
                false,
                true
            )
            vis.enabled = true
            visualizer = vis
        }.onFailure {
            release()
        }
    }

    /**
     * Generates deterministic calm drift / procedural stems when OS Visualizer is unavailable
     * (no RECORD_AUDIO permission yet or DRM/offloaded audio session).
     */
    fun tickProceduralFallback(positionMs: Long, isPlaying: Boolean, calmIdle: Boolean) {
        if (visualizer != null) return
        val nowMs = System.currentTimeMillis()
        val minInterval = if (calmIdle || !isPlaying) 120L else 48L
        if (nowMs - lastProceduralPublishMs < minInterval) return
        lastProceduralPublishMs = nowMs

        val phase = if (isPlaying) positionMs * 0.0042f else (nowMs % 60_000L) * 0.0009f
        val baseAmp = when {
            calmIdle -> 0.12f
            isPlaying -> 0.42f
            else -> 0.18f
        }
        val out = ArrayList<Float>(36)
        var bassAccum = 0f
        for (i in 0 until 36) {
            val f1 = sin(phase + i * 0.31f)
            val f2 = sin(phase * 1.65f - i * 0.19f)
            val wave = ((f1 * 0.6f + f2 * 0.4f) + 1f) * 0.5f
            val target = (0.08f + wave * baseAmp).coerceIn(0.06f, 0.96f)
            val next = smoothedBins[i] * 0.72f + target * 0.28f
            smoothedBins[i] = next
            out.add(next)
            if (i < 6) bassAccum += next
        }
        val bassTarget = if (isPlaying && !calmIdle) (bassAccum / 6f).coerceIn(0f, 1f) else 0.04f
        smoothedBass = smoothedBass * 0.7f + bassTarget * 0.3f
        _frame.value = AudioVisualizerFrame(
            bins = out,
            bassEnergy = smoothedBass,
            isLiveSessionActive = false
        )
    }

    private fun processFftBytes(fft: ByteArray) {
        val pairs = (fft.size / 2).coerceAtLeast(2)
        val out = ArrayList<Float>(36)
        var lowSum = 0f
        var energySum = 0f
        for (binIdx in 0 until 36) {
            val norm = binIdx / 35f
            val fftIdx = (1f + (pairs - 2) * norm.pow(1.45f)).toInt().coerceIn(1, pairs - 1)
            val r = fft[2 * fftIdx].toFloat()
            val im = fft[2 * fftIdx + 1].toFloat()
            val mag = hypot(r, im)
            val logLevel = (ln(1f + mag) / ln(182f)).coerceIn(0f, 1f)
            val next = smoothedBins[binIdx] * 0.58f + maxOf(0.06f, logLevel) * 0.42f
            smoothedBins[binIdx] = next
            out.add(next)
            energySum += logLevel
            if (binIdx < 6) lowSum += next
        }
        if (energySum < 0.02f) {
            // Silent offloaded session — keep calm breath so it never flatlines
            return
        }
        val bassTarget = (lowSum / 6f).coerceIn(0f, 1f)
        smoothedBass = smoothedBass * 0.65f + bassTarget * 0.35f
        _frame.value = AudioVisualizerFrame(
            bins = out,
            bassEnergy = smoothedBass,
            isLiveSessionActive = true
        )
    }

    fun isBatterySaverActive(): Boolean {
        val pm = appContext.getSystemService(Context.POWER_SERVICE) as? PowerManager
        return pm?.isPowerSaveMode == true
    }

    @Synchronized
    fun release() {
        runCatching {
            visualizer?.enabled = false
            visualizer?.release()
        }
        visualizer = null
        attachedSessionId = -1
    }
}
