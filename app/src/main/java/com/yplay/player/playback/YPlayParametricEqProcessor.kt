package com.yplay.player.playback

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tanh

internal data class BiquadCoeffs(
    var b0: Double = 1.0,
    var b1: Double = 0.0,
    var b2: Double = 0.0,
    var a1: Double = 0.0,
    var a2: Double = 0.0
) {
    fun copyFrom(other: BiquadCoeffs) {
        b0 = other.b0
        b1 = other.b1
        b2 = other.b2
        a1 = other.a1
        a2 = other.a2
    }
}

/**
 * Pure RBJ 10-band peaking EQ frequency response & headroom math (zero Media3 dependency so UI panels
 * can sample the live curve without opting into Media3 @UnstableApi).
 */
object EqResponseMath {
    const val BAND_COUNT = 10
    const val Q_FACTOR = 1.15
    val BAND_FREQS_HZ = floatArrayOf(31f, 62f, 125f, 250f, 500f, 1000f, 2000f, 4000f, 8000f, 16000f)
    val BAND_LABELS = listOf("31", "62", "125", "250", "500", "1k", "2k", "4k", "8k", "16k")

    fun dbToLinear(db: Double): Double = 10.0.pow(db / 20.0)

    internal fun computePeakingBiquad(
        freqHz: Double,
        sampleRate: Double,
        q: Double,
        gainDb: Double,
        out: BiquadCoeffs
    ) {
        if (abs(gainDb) < 0.01 || freqHz <= 0.0 || sampleRate <= 0.0 || freqHz >= sampleRate * 0.45) {
            out.b0 = 1.0; out.b1 = 0.0; out.b2 = 0.0; out.a1 = 0.0; out.a2 = 0.0
            return
        }
        val aAmp = 10.0.pow(gainDb / 40.0)
        val w0 = 2.0 * PI * freqHz / sampleRate
        val cosW0 = cos(w0)
        val alpha = sin(w0) / (2.0 * q)

        val b0 = 1.0 + alpha * aAmp
        val b1 = -2.0 * cosW0
        val b2 = 1.0 - alpha * aAmp
        val a0 = 1.0 + alpha / aAmp
        val a1 = -2.0 * cosW0
        val a2 = 1.0 - alpha / aAmp

        val invA0 = 1.0 / a0
        out.b0 = b0 * invA0
        out.b1 = b1 * invA0
        out.b2 = b2 * invA0
        out.a1 = a1 * invA0
        out.a2 = a2 * invA0
    }

    fun evaluateCascadedFilterDb(
        freqHz: Float,
        bandsDb: List<Float>,
        sampleRate: Int = 48_000
    ): Double {
        val c = BiquadCoeffs()
        val w = 2.0 * PI * freqHz.toDouble() / sampleRate.toDouble()
        val cosW = cos(w)
        val cos2W = cos(2.0 * w)
        val sinW = sin(w)
        val sin2W = sin(2.0 * w)

        var magDb = 0.0
        for (b in 0 until BAND_COUNT) {
            val g = bandsDb.getOrElse(b) { 0f }.coerceIn(-12f, 12f).toDouble()
            if (abs(g) < 0.01) continue
            computePeakingBiquad(BAND_FREQS_HZ[b].toDouble(), sampleRate.toDouble(), Q_FACTOR, g, c)
            val numRe = c.b0 + c.b1 * cosW + c.b2 * cos2W
            val numIm = -(c.b1 * sinW + c.b2 * sin2W)
            val denRe = 1.0 + c.a1 * cosW + c.a2 * cos2W
            val denIm = -(c.a1 * sinW + c.a2 * sin2W)
            val magSq = (numRe * numRe + numIm * numIm) / (denRe * denRe + denIm * denIm).coerceAtLeast(1e-18)
            magDb += 10.0 * log10(magSq.coerceAtLeast(1e-12))
        }
        return magDb
    }

    fun computeCascadedPeakBoostDb(bandsDb: List<Float>): Float {
        if (bandsDb.none { it > 0.01f }) return 0f
        var peak = bandsDb.maxOrNull()?.coerceAtLeast(0f)?.toDouble() ?: 0.0
        val minLog = ln(20.0)
        val maxLog = ln(20_000.0)
        for (i in 0 until 24) {
            val f = kotlin.math.exp(minLog + (maxLog - minLog) * (i / 23.0)).toFloat()
            val db = evaluateCascadedFilterDb(f, bandsDb)
            if (db > peak) peak = db
        }
        return peak.toFloat().coerceIn(0f, 24f)
    }

    fun computeEffectivePreampDb(
        preampDb: Float,
        autoHeadroom: Boolean,
        bandsDb: List<Float>
    ): Float {
        return if (autoHeadroom) {
            (preampDb - computeCascadedPeakBoostDb(bandsDb)).coerceIn(-24f, 12f)
        } else {
            preampDb.coerceIn(-12f, 12f)
        }
    }

    fun computeEffectivePreampDbInt(
        preampDb: Float,
        autoHeadroom: Boolean,
        bandsDb: List<Int>
    ): Float {
        val floats = List(BAND_COUNT) { idx -> bandsDb.getOrElse(idx) { 0 }.coerceIn(-12, 12).toFloat() }
        return computeEffectivePreampDb(preampDb, autoHeadroom, floats)
    }

    fun evaluateResponseDb(
        freqHz: Float,
        preampDb: Float,
        autoHeadroom: Boolean,
        bandsDb: List<Int>,
        sampleRate: Int = 48_000
    ): Float {
        val floatBands = List(BAND_COUNT) { idx -> bandsDb.getOrElse(idx) { 0 }.coerceIn(-12, 12).toFloat() }
        val effPre = computeEffectivePreampDb(preampDb, autoHeadroom, floatBands).toDouble()
        return (effPre + evaluateCascadedFilterDb(freqHz, floatBands, sampleRate)).toFloat()
    }

    fun sampleResponseCurve(
        preampDb: Float,
        autoHeadroom: Boolean,
        bandsDb: List<Int>,
        points: Int = 64
    ): List<Float> {
        val minLog = ln(20.0)
        val maxLog = ln(20_000.0)
        return List(points) { i ->
            val f = kotlin.math.exp(minLog + (maxLog - minLog) * (i.toDouble() / (points - 1).coerceAtLeast(1))).toFloat()
            evaluateResponseDb(f, preampDb, autoHeadroom, bandsDb)
        }
    }
}

/**
 * Custom 32-bit float Media3 AudioProcessor implementing a 10-band RBJ peaking parametric EQ,
 * manual + auto-headroom Preamp, 25 ms coefficient interpolation (zero clicks/zipper noise),
 * soft-knee output limiter, TPDF dither to 16-bit PCM, and consecutive-underrun auto-bypass (Part F).
 *
 * Lives once inside DefaultAudioSink across track switches (never recreated per track).
 */
@UnstableApi
class YPlayParametricEqProcessor(
    private val onUnderrunBypass: () -> Unit = {}
) : BaseAudioProcessor() {

    data class EqParams(
        val enabled: Boolean = true,
        val preampDb: Float = 0f,
        val autoHeadroom: Boolean = true,
        val bandsDb: List<Float> = List(BAND_COUNT) { 0f }
    ) {
        val maxBoostDb: Float = EqResponseMath.computeCascadedPeakBoostDb(bandsDb)
        val effectivePreampDb: Float = EqResponseMath.computeEffectivePreampDb(preampDb, autoHeadroom, bandsDb)
    }

    @Volatile
    private var desiredParams = EqParams()
    @Volatile
    private var desiredVersion = 1L
    @Volatile
    var isUnderrunBypassed: Boolean = false
        private set

    private var appliedVersion = 0L
    private var sampleRateHz = 48_000
    private var channels = 2

    private val curCoeffs = Array(BAND_COUNT) { BiquadCoeffs() }
    private val tgtCoeffs = Array(BAND_COUNT) { BiquadCoeffs() }
    private val stepCoeffs = Array(BAND_COUNT) { BiquadCoeffs(0.0, 0.0, 0.0, 0.0, 0.0) }

    // Direct Form II Transposed filter states per [band][channel]
    private var z1 = Array(BAND_COUNT) { DoubleArray(MAX_CHANNELS) }
    private var z2 = Array(BAND_COUNT) { DoubleArray(MAX_CHANNELS) }

    private var curPreampLin = 1.0
    private var tgtPreampLin = 1.0
    private var stepPreampLin = 0.0

    private var curMix = 0.0
    private var tgtMix = 0.0
    private var stepMix = 0.0
    private var smoothingRemaining = 0

    // Fast deterministic xorshift32 PRNG for TPDF dither (allocation-free in audio callback)
    private var prngState = 0x13572468

    // Underrun guard window
    private val underrunLock = Any()
    private val underrunTimestamps = ArrayDeque<Long>(6)

    fun updateParams(
        enabled: Boolean,
        preampDb: Float,
        autoHeadroom: Boolean,
        bandsDb: List<Int>
    ) {
        val cleanBands = List(BAND_COUNT) { idx ->
            bandsDb.getOrElse(idx) { 0 }.coerceIn(-12, 12).toFloat()
        }
        desiredParams = EqParams(
            enabled = enabled,
            preampDb = preampDb.coerceIn(-12f, 12f),
            autoHeadroom = autoHeadroom,
            bandsDb = cleanBands
        )
        desiredVersion++
    }

    fun recordAudioTrackUnderrun(nowMs: Long = System.currentTimeMillis()) {
        val tripped = synchronized(underrunLock) {
            while (underrunTimestamps.isNotEmpty() && nowMs - underrunTimestamps.first() > 4_000L) {
                underrunTimestamps.removeFirst()
            }
            underrunTimestamps.addLast(nowMs)
            if (underrunTimestamps.size >= 3 && !isUnderrunBypassed) {
                isUnderrunBypassed = true
                desiredVersion++
                true
            } else {
                false
            }
        }
        if (tripped) onUnderrunBypass()
    }

    fun resetUnderrunBypass() {
        synchronized(underrunLock) {
            underrunTimestamps.clear()
            if (isUnderrunBypassed) {
                isUnderrunBypassed = false
                desiredVersion++
            }
        }
    }

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT &&
            inputAudioFormat.encoding != C.ENCODING_PCM_FLOAT
        ) {
            throw AudioProcessor.UnhandledAudioFormatException(inputAudioFormat)
        }
        if (inputAudioFormat.channelCount <= 0 || inputAudioFormat.channelCount > MAX_CHANNELS) {
            throw AudioProcessor.UnhandledAudioFormatException(inputAudioFormat)
        }
        sampleRateHz = inputAudioFormat.sampleRate.coerceAtLeast(8_000)
        channels = inputAudioFormat.channelCount
        appliedVersion = 0L // recompute biquad coefficients for new sample rate cleanly
        syncTargetsIfChanged(immediate = true)
        return inputAudioFormat
    }

    override fun onFlush() {
        clearFilterStates()
        appliedVersion = 0L
        syncTargetsIfChanged(immediate = true)
    }

    override fun onReset() {
        clearFilterStates()
        appliedVersion = 0L
    }

    private fun clearFilterStates() {
        for (b in 0 until BAND_COUNT) {
            z1[b].fill(0.0)
            z2[b].fill(0.0)
        }
    }

    private fun syncTargetsIfChanged(immediate: Boolean = false) {
        val ver = desiredVersion
        if (ver == appliedVersion) return
        appliedVersion = ver
        val p = desiredParams
        val effectiveEnabled = p.enabled && !isUnderrunBypassed

        val smoothSamples = if (immediate) 1 else (sampleRateHz * SMOOTH_SECONDS).roundToInt().coerceAtLeast(64)
        val newPreampLin = if (effectiveEnabled) dbToLinear(p.effectivePreampDb.toDouble()) else 1.0
        val newMix = if (effectiveEnabled) 1.0 else 0.0

        for (b in 0 until BAND_COUNT) {
            val gainDb = if (effectiveEnabled) p.bandsDb[b].toDouble() else 0.0
            computePeakingBiquad(BAND_FREQS_HZ[b].toDouble(), sampleRateHz.toDouble(), Q_FACTOR, gainDb, tgtCoeffs[b])
            if (immediate) {
                curCoeffs[b].copyFrom(tgtCoeffs[b])
                stepCoeffs[b].apply { b0 = 0.0; b1 = 0.0; b2 = 0.0; a1 = 0.0; a2 = 0.0 }
            } else {
                val inv = 1.0 / smoothSamples
                stepCoeffs[b].b0 = (tgtCoeffs[b].b0 - curCoeffs[b].b0) * inv
                stepCoeffs[b].b1 = (tgtCoeffs[b].b1 - curCoeffs[b].b1) * inv
                stepCoeffs[b].b2 = (tgtCoeffs[b].b2 - curCoeffs[b].b2) * inv
                stepCoeffs[b].a1 = (tgtCoeffs[b].a1 - curCoeffs[b].a1) * inv
                stepCoeffs[b].a2 = (tgtCoeffs[b].a2 - curCoeffs[b].a2) * inv
            }
        }
        tgtPreampLin = newPreampLin
        tgtMix = newMix
        if (immediate) {
            curPreampLin = newPreampLin
            curMix = newMix
            stepPreampLin = 0.0
            stepMix = 0.0
            smoothingRemaining = 0
        } else {
            val inv = 1.0 / smoothSamples
            stepPreampLin = (tgtPreampLin - curPreampLin) * inv
            stepMix = (tgtMix - curMix) * inv
            smoothingRemaining = smoothSamples
        }
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        syncTargetsIfChanged(immediate = false)
        val remaining = inputBuffer.remaining()
        if (remaining <= 0) return

        val encoding = inputAudioFormat.encoding
        val bytesPerSample = if (encoding == C.ENCODING_PCM_FLOAT) 4 else 2
        val frameSize = channels * bytesPerSample
        val frameCount = remaining / frameSize
        if (frameCount <= 0) return

        // Fast bypass once crossfade to dry has completed
        if (curMix <= 0.0 && tgtMix <= 0.0 && smoothingRemaining == 0) {
            val out = replaceOutputBuffer(frameCount * frameSize)
            val dup = inputBuffer.slice().order(ByteOrder.LITTLE_ENDIAN)
            dup.limit(frameCount * frameSize)
            out.put(dup)
            inputBuffer.position(inputBuffer.position() + frameCount * frameSize)
            out.flip()
            return
        }

        inputBuffer.order(ByteOrder.LITTLE_ENDIAN)
        val out = replaceOutputBuffer(frameCount * frameSize)
        out.order(ByteOrder.LITTLE_ENDIAN)

        for (frame in 0 until frameCount) {
            if (smoothingRemaining > 0) {
                smoothingRemaining--
                if (smoothingRemaining == 0) {
                    curPreampLin = tgtPreampLin
                    curMix = tgtMix
                    for (b in 0 until BAND_COUNT) curCoeffs[b].copyFrom(tgtCoeffs[b])
                } else {
                    curPreampLin += stepPreampLin
                    curMix += stepMix
                    for (b in 0 until BAND_COUNT) {
                        val c = curCoeffs[b]
                        val s = stepCoeffs[b]
                        c.b0 += s.b0
                        c.b1 += s.b1
                        c.b2 += s.b2
                        c.a1 += s.a1
                        c.a2 += s.a2
                    }
                }
            }

            val wetMix = curMix
            val dryMix = 1.0 - wetMix

            for (ch in 0 until channels) {
                val dry = if (encoding == C.ENCODING_PCM_FLOAT) {
                    inputBuffer.float.toDouble()
                } else {
                    inputBuffer.short.toDouble() / 32768.0
                }

                var x = dry * curPreampLin
                for (b in 0 until BAND_COUNT) {
                    val c = curCoeffs[b]
                    val y = c.b0 * x + z1[b][ch]
                    z1[b][ch] = c.b1 * x - c.a1 * y + z2[b][ch]
                    z2[b][ch] = c.b2 * x - c.a2 * y
                    x = y
                }

                val blended = dry * dryMix + x * wetMix
                val limited = softKneeLimit(blended)

                if (encoding == C.ENCODING_PCM_FLOAT) {
                    out.putFloat(limited.coerceIn(-1.0, 1.0).toFloat())
                } else {
                    val dither = (nextUniform01() - nextUniform01()) / 32768.0
                    val pcm = ((limited + dither) * 32767.0).roundToInt().coerceIn(-32768, 32767).toShort()
                    out.putShort(pcm)
                }
            }
        }
        out.flip()
    }

    private fun nextUniform01(): Double {
        var x = prngState
        x = x xor (x shl 13)
        x = x xor (x ushr 17)
        x = x xor (x shl 5)
        prngState = x
        return ((x ushr 8) and 0xFFFFFF) / 16777216.0
    }

    /** Test helper: processes mono 32-bit float block through configured processor pipeline. */
    fun processMonoFloatForTest(samples: FloatArray, sampleRate: Int = 48_000): FloatArray {
        val inBuf = ByteBuffer.allocateDirect(samples.size * 4).order(ByteOrder.LITTLE_ENDIAN)
        for (s in samples) inBuf.putFloat(s)
        inBuf.flip()

        configure(AudioProcessor.AudioFormat(sampleRate, 1, C.ENCODING_PCM_FLOAT))
        flush()
        queueInput(inBuf)
        val outBuf = output
        val res = FloatArray(samples.size)
        for (i in samples.indices) {
            res[i] = outBuf.float
        }
        return res
    }

    companion object {
        const val BAND_COUNT = EqResponseMath.BAND_COUNT
        const val MAX_CHANNELS = 8
        const val Q_FACTOR = EqResponseMath.Q_FACTOR
        private const val SMOOTH_SECONDS = 0.025f

        val BAND_FREQS_HZ = EqResponseMath.BAND_FREQS_HZ
        val BAND_LABELS = EqResponseMath.BAND_LABELS

        fun dbToLinear(db: Double): Double = EqResponseMath.dbToLinear(db)

        /**
         * Transparent below 0.88 linear (-1.1 dBFS), soft-knee smoothly compresses peaks toward 0.996.
         */
        fun softKneeLimit(x: Double): Double {
            val threshold = 0.88
            val absX = abs(x)
            if (absX <= threshold) return x
            val headroom = 0.118
            val excess = (absX - threshold) / headroom
            val limited = threshold + headroom * tanh(excess)
            return if (x >= 0.0) limited else -limited
        }

        internal fun computePeakingBiquad(
            freqHz: Double,
            sampleRate: Double,
            q: Double,
            gainDb: Double,
            out: BiquadCoeffs
        ) = EqResponseMath.computePeakingBiquad(freqHz, sampleRate, q, gainDb, out)

        fun evaluateCascadedFilterDb(
            freqHz: Float,
            bandsDb: List<Float>,
            sampleRate: Int = 48_000
        ): Double = EqResponseMath.evaluateCascadedFilterDb(freqHz, bandsDb, sampleRate)

        fun computeCascadedPeakBoostDb(bandsDb: List<Float>): Float =
            EqResponseMath.computeCascadedPeakBoostDb(bandsDb)

        fun computeEffectivePreampDb(
            preampDb: Float,
            autoHeadroom: Boolean,
            bandsDb: List<Float>
        ): Float = EqResponseMath.computeEffectivePreampDb(preampDb, autoHeadroom, bandsDb)

        fun computeEffectivePreampDbInt(
            preampDb: Float,
            autoHeadroom: Boolean,
            bandsDb: List<Int>
        ): Float = EqResponseMath.computeEffectivePreampDbInt(preampDb, autoHeadroom, bandsDb)

        /** Evaluates exact RBJ cascaded magnitude response in dB at any frequency `freqHz`. */
        fun evaluateResponseDb(
            freqHz: Float,
            preampDb: Float,
            autoHeadroom: Boolean,
            bandsDb: List<Int>,
            sampleRate: Int = 48_000
        ): Float = EqResponseMath.evaluateResponseDb(freqHz, preampDb, autoHeadroom, bandsDb, sampleRate)

        /** Generates `points` logarithmically spaced frequency response samples from 20 Hz to 20 kHz. */
        fun sampleResponseCurve(
            preampDb: Float,
            autoHeadroom: Boolean,
            bandsDb: List<Int>,
            points: Int = 64
        ): List<Float> = EqResponseMath.sampleResponseCurve(preampDb, autoHeadroom, bandsDb, points)
    }
}
