package com.yplay.player.playback

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.sin
import kotlin.math.sqrt

class YPlayParametricEqProcessorTest {

    private fun sineWave(freqHz: Double, sampleRate: Int, count: Int, amp: Float): FloatArray {
        return FloatArray(count) { i ->
            (amp * sin(2.0 * PI * freqHz * i / sampleRate)).toFloat()
        }
    }

    private fun rmsDb(samples: FloatArray, startIdx: Int = samples.size / 3): Double {
        var sumSq = 0.0
        var n = 0
        for (i in startIdx until samples.size) {
            val v = samples[i].toDouble()
            sumSq += v * v
            n++
        }
        val rms = sqrt(sumSq / n.coerceAtLeast(1))
        return 20.0 * log10(rms.coerceAtLeast(1e-12))
    }

    @Test
    fun rbjPeakingResponseMatchesRequestedGainAtCenterFrequencies() {
        val sr = 48_000
        val count = 16_384

        // Test +6 dB @ 62 Hz (index 1)
        val eqBass = YPlayParametricEqProcessor()
        val bassBands = MutableList(10) { 0 }.apply { this[1] = 6 }
        eqBass.updateParams(enabled = true, preampDb = 0f, autoHeadroom = false, bandsDb = bassBands)
        val in62 = sineWave(62.0, sr, count, 0.25f)
        val out62 = eqBass.processMonoFloatForTest(in62, sr)
        val delta62 = rmsDb(out62) - rmsDb(in62)
        assertEquals("Expected +6dB gain at 62 Hz", 6.0, delta62, 0.65)

        // Off-band 2 kHz should stay close to unity (~0 dB)
        val in2k = sineWave(2000.0, sr, count, 0.25f)
        val out2k = eqBass.processMonoFloatForTest(in2k, sr)
        val delta2k = rmsDb(out2k) - rmsDb(in2k)
        assertEquals("Off-band 2 kHz should remain near 0 dB", 0.0, delta2k, 0.5)

        // Test +6 dB @ 1 kHz (index 5) and +6 dB @ 8 kHz (index 8)
        val eqMid = YPlayParametricEqProcessor()
        eqMid.updateParams(enabled = true, preampDb = 0f, autoHeadroom = false, bandsDb = MutableList(10) { 0 }.apply { this[5] = 6 })
        val in1k = sineWave(1000.0, sr, count, 0.25f)
        val delta1k = rmsDb(eqMid.processMonoFloatForTest(in1k, sr)) - rmsDb(in1k)
        assertEquals("Expected +6dB gain at 1 kHz", 6.0, delta1k, 0.5)

        val eqHigh = YPlayParametricEqProcessor()
        eqHigh.updateParams(enabled = true, preampDb = 0f, autoHeadroom = false, bandsDb = MutableList(10) { 0 }.apply { this[8] = 6 })
        val in8k = sineWave(8000.0, sr, count, 0.25f)
        val delta8k = rmsDb(eqHigh.processMonoFloatForTest(in8k, sr)) - rmsDb(in8k)
        assertEquals("Expected +6dB gain at 8 kHz", 6.0, delta8k, 0.65)
    }

    @Test
    fun autoHeadroomAndLimiterPreventClippingAtFullScale() {
        val sr = 48_000
        val count = 12_000
        val in62 = sineWave(62.0, sr, count, 0.98f)

        val eqAuto = YPlayParametricEqProcessor()
        eqAuto.updateParams(
            enabled = true,
            preampDb = 0f,
            autoHeadroom = true,
            bandsDb = listOf(12, 12, 6, 0, 0, 0, 0, 0, 0, 0)
        )
        val outAuto = eqAuto.processMonoFloatForTest(in62, sr)
        val peakAuto = outAuto.maxOf { abs(it) }
        assertTrue("Auto-headroom peak should remain below 0 dBFS: $peakAuto", peakAuto < 0.999f)

        // Even with Auto-Headroom OFF and +12dB manual preamp, soft-knee limiter clamps cleanly < 1.0f
        val eqHot = YPlayParametricEqProcessor()
        eqHot.updateParams(
            enabled = true,
            preampDb = 12f,
            autoHeadroom = false,
            bandsDb = listOf(12, 12, 6, 0, 0, 0, 0, 0, 0, 0)
        )
        val outHot = eqHot.processMonoFloatForTest(in62, sr)
        val peakHot = outHot.maxOf { abs(it) }
        assertTrue("Soft-knee limiter peak must stay strictly below 1.0f: $peakHot", peakHot <= 0.999f)
    }

    @Test
    fun coefficientSmoothingEliminatesClicksOnLiveChangeAndBypass() {
        val sr = 48_000
        val eq = YPlayParametricEqProcessor()
        eq.updateParams(enabled = true, preampDb = 0f, autoHeadroom = false, bandsDb = List(10) { 0 })
        eq.configure(AudioProcessor.AudioFormat(sr, 1, C.ENCODING_PCM_FLOAT))
        eq.flush()

        fun feedContinuous(startSample: Int, n: Int): FloatArray {
            val buf = ByteBuffer.allocateDirect(n * 4).order(ByteOrder.LITTLE_ENDIAN)
            for (i in 0 until n) {
                val sample = (0.35 * sin(2.0 * PI * 250.0 * (startSample + i) / sr)).toFloat()
                buf.putFloat(sample)
            }
            buf.flip()
            eq.queueInput(buf)
            val outBuf = eq.output
            return FloatArray(n) { outBuf.float }
        }

        val block1 = feedContinuous(0, 1024)
        // Jump band 250Hz directly to +12 dB mid-stream without flush()
        eq.updateParams(enabled = true, preampDb = 0f, autoHeadroom = false, bandsDb = listOf(0, 0, 0, 12, 0, 0, 0, 0, 0, 0))
        val block2 = feedContinuous(1024, 2048)
        // Sudden bypass mid-stream without flush()
        eq.updateParams(enabled = false, preampDb = 0f, autoHeadroom = false, bandsDb = listOf(0, 0, 0, 12, 0, 0, 0, 0, 0, 0))
        val block3 = feedContinuous(3072, 2048)

        val boundary12Delta = abs(block2[0] - block1.last())
        val boundary23Delta = abs(block3[0] - block2.last())
        assertTrue("Block 1->2 transition should not step-click: $boundary12Delta", boundary12Delta < 0.08f)
        assertTrue("Block 2->3 bypass transition should not step-click: $boundary23Delta", boundary23Delta < 0.08f)
    }

    @Test
    fun underrunGuardTripsAfterThreeUnderrunsAndRecoversOnReset() {
        val trips = AtomicInteger(0)
        val eq = YPlayParametricEqProcessor(onUnderrunBypass = { trips.incrementAndGet() })
        eq.updateParams(enabled = true, preampDb = 0f, autoHeadroom = false, bandsDb = listOf(12, 0, 0, 0, 0, 0, 0, 0, 0, 0))

        eq.recordAudioTrackUnderrun(10_000L)
        eq.recordAudioTrackUnderrun(11_000L)
        assertFalse(eq.isUnderrunBypassed)
        assertEquals(0, trips.get())

        // 3rd underrun within 4s window trips safety bypass
        eq.recordAudioTrackUnderrun(12_000L)
        assertTrue(eq.isUnderrunBypassed)
        assertEquals(1, trips.get())

        // While bypassed, 31Hz +12dB should act as unity passthrough
        val dry = sineWave(31.0, 48_000, 4096, 0.3f)
        val outBypassed = eq.processMonoFloatForTest(dry, 48_000)
        var maxDiff = 0f
        for (i in dry.indices) maxDiff = maxOf(maxDiff, abs(dry[i] - outBypassed[i]))
        assertTrue("Bypassed output must equal input: maxDiff=$maxDiff", maxDiff < 1e-4f)

        eq.resetUnderrunBypass()
        assertFalse(eq.isUnderrunBypassed)
        val outRestored = eq.processMonoFloatForTest(dry, 48_000)
        assertTrue("Restored EQ should boost 31Hz again", rmsDb(outRestored) - rmsDb(dry) > 6.0)
    }

    @Test
    fun sampleResponseCurveHonorsAutoHeadroomAndShape() {
        val bassBands = listOf(6, 5, 4, 2, 0, 0, 0, 1, 2, 2)
        val curve = YPlayParametricEqProcessor.sampleResponseCurve(
            preampDb = 0f,
            autoHeadroom = true,
            bandsDb = bassBands,
            points = 56
        )
        assertEquals(56, curve.size)
        val peak = curve.maxOrNull() ?: 99f
        assertTrue("Auto headroom curve peak should stay near <= 0 dB: $peak", peak <= 1.2f)
        assertTrue("Low end must be louder than mid dip", curve.first() > curve[curve.size / 2])
    }
}
