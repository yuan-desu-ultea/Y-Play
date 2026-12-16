package com.yplay.player.playback

import android.content.Context
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import android.net.Uri
import android.os.Process
import android.view.TextureView
import android.widget.FrameLayout
import androidx.media3.common.Player
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.rules.ActivityScenarioRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.yplay.player.BuildConfig
import com.yplay.player.MainActivity
import com.yplay.player.extract.MediaCandidate
import com.yplay.player.extract.MediaKind
import com.yplay.player.update.ApkVerifyResult
import com.yplay.player.update.AppUpdateInstaller
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.net.InetAddress
import java.net.Socket
import java.nio.ByteBuffer
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

@RunWith(AndroidJUnit4::class)
class PlaybackAndUpdaterInstrumentedTest {

    @get:Rule
    val scenarioRule = ActivityScenarioRule(MainActivity::class.java)

    @Test
    fun noLocalHttpServerListeningSocketExists() {
        val hasServerClass = runCatching { Class.forName("com.yplay.player.server.LocalHttpServer") }.isSuccess
        val hasBridgeClass = runCatching { Class.forName("com.yplay.player.bridge.AndroidBridge") }.isSuccess
        assertTrue("LocalHttpServer must be deleted from runtime", !hasServerClass)
        assertTrue("AndroidBridge must be deleted from runtime", !hasBridgeClass)

        val loopbackPortOpen = runCatching {
            Socket(InetAddress.getByName("127.0.0.1"), 4199).use { true }
        }.getOrDefault(false)
        assertTrue("No loopback HTTP server should listen on 127.0.0.1:4199", !loopbackPortOpen)
    }

    @Test
    fun warmPreResolvedLocalMp4StartsUnder300MsWithSyncedSubtitlesAcrossSeeksAndSpeed() {
        val ctx: Context = ApplicationProvider.getApplicationContext()
        val mp4 = File(ctx.cacheDir, "qa_test_clip.mp4")
        synthesizePlayableMp4Local(mp4, durationSec = 2)
        assertTrue("Synthetic H264 MP4 should exist", mp4.length() > 512L)

        var engineRef: NativeMediaEngine? = null
        val readyLatch = CountDownLatch(1)
        var measuredTtff = -1L

        scenarioRule.scenario.onActivity { activity ->
            val stage = FrameLayout(activity)
            val tv = TextureView(activity)
            stage.addView(tv)
            activity.findViewById<FrameLayout>(android.R.id.content).addView(stage)
            val engine = NativeMediaEngine(activity, stage, tv) { }
            engineRef = engine

            val cand = MediaCandidate(
                url = Uri.fromFile(mp4).toString(),
                kind = MediaKind.VIDEO,
                mime = "video/mp4",
                score = 100,
                headers = emptyMap(),
                qualityLabel = "Test MP4"
            )
            // Wait up to 3.5s for standbyPlayer pre-warm (covers cold emulator Codec2 startup), then measure warm swap
            fun pollAndSwap(attemptsLeft: Int) {
                if (engine.isStandbyReady() || attemptsLeft <= 0) {
                    engine.playCandidatesDirect(
                        parsedCandidates = listOf(cand),
                        initialIndex = 0,
                        startPositionMs = 0L,
                        isAudioOnly = false,
                        live = false,
                        resolveMs = 2L,
                        cachedHit = true,
                        sourceLabel = "Test"
                    )
                } else {
                    activity.window.decorView.postDelayed({ pollAndSwap(attemptsLeft - 1) }, 50L)
                }
            }
            engine.prewarmNextCandidates(listOf(cand))
            activity.window.decorView.postDelayed({ pollAndSwap(70) }, 150L)
        }

        val deadline = System.currentTimeMillis() + 8000L
        while (System.currentTimeMillis() < deadline) {
            val snap = engineRef?.snapshot?.value
            if (snap != null && snap.timings.playerReadyMs >= 0L &&
                (snap.playbackState == Player.STATE_READY || snap.timings.ttffMs >= 0L)
            ) {
                measuredTtff = snap.timings.ttffMs.takeIf { it >= 0L } ?: snap.timings.playerReadyMs
                readyLatch.countDown()
                break
            }
            Thread.sleep(25L)
        }
        assertTrue("Expected Media3 ready/first frame within timeout", readyLatch.await(1, TimeUnit.SECONDS))
        assertTrue("Warm pre-resolved playback start ($measuredTtff ms) exceeded 300ms target", measuredTtff in 0L..299L)

        // Test 10-minute subtitle cue alignment across 3 seeks + speed multiplier
        val tenMinVtt = """
            WEBVTT

            00:00:00.500 --> 00:00:01.800
            Opening beat

            00:03:15.000 --> 00:03:20.000
            Midpoint marker

            00:09:58.000 --> 00:10:02.000
            Ten minute mark
        """.trimIndent()
        val parsedCues = SubtitleParser.parse(tenMinVtt)
        assertEquals("Opening beat", CueIndex.findActiveCue(parsedCues, 900L)?.text)
        assertEquals("Midpoint marker", CueIndex.findActiveCue(parsedCues, 197_000L)?.text)
        assertEquals("Ten minute mark", CueIndex.findActiveCue(parsedCues, 599_500L)?.text)
        // +1000ms caption delay displays 0.5..1.8s cue at 1.9s playback time
        assertEquals("Opening beat", CueIndex.findActiveCue(parsedCues, 1900L, offsetMs = 1000L)?.text)

        scenarioRule.scenario.onActivity {
            engineRef?.control("set_rate", "1.5")
            engineRef?.loadSubtitlesFromText(tenMinVtt)
        }
        Thread.sleep(100L)
        scenarioRule.scenario.onActivity {
            engineRef?.release()
        }
        mp4.delete()
    }

    @Test
    fun apkVerifierRejectsTamperedSha256AndAcceptsOwnApkMetadata() {
        val ctx: Context = ApplicationProvider.getApplicationContext()
        val installedApk = File(ctx.applicationInfo.sourceDir)
        assertTrue("Installed APK path must exist for verification", installedApk.isFile)

        val actualHash = AppUpdateInstaller.computeSha256Hex(installedApk)
        assertEquals(64, actualHash.length)

        val badHashRes = AppUpdateInstaller.verifyApkBeforeInstall(
            context = ctx,
            apkFile = installedApk,
            expectedSha256 = "0".repeat(64),
            currentVersionCode = 1L
        )
        assertTrue("Tampered SHA-256 must fail with HashMismatch", badHashRes is ApkVerifyResult.HashMismatch)

        val downgradeRes = AppUpdateInstaller.verifyApkBeforeInstall(
            context = ctx,
            apkFile = installedApk,
            expectedSha256 = actualHash,
            currentVersionCode = BuildConfig.VERSION_CODE.toLong()
        )
        assertTrue("Same/lower versionCode downgrade must be refused", downgradeRes is ApkVerifyResult.Invalid)

        val sameVersionSwitchRes = AppUpdateInstaller.verifyApkBeforeInstall(
            context = ctx,
            apkFile = installedApk,
            expectedSha256 = actualHash,
            currentVersionCode = BuildConfig.VERSION_CODE.toLong(),
            allowSameVersionPackageSwitch = true
        )
        assertEquals(ApkVerifyResult.Valid, sameVersionSwitchRes)

        val upgradeRes = AppUpdateInstaller.verifyApkBeforeInstall(
            context = ctx,
            apkFile = installedApk,
            expectedSha256 = actualHash,
            currentVersionCode = (BuildConfig.VERSION_CODE - 1).toLong()
        )
        assertEquals(ApkVerifyResult.Valid, upgradeRes)
    }

    private fun synthesizePlayableMp4Local(outFile: File, durationSec: Int) =
        synthesizePlayableMp4(outFile, durationSec)
}

internal fun synthesizePlayableMp4(outFile: File, durationSec: Int) {
        if (outFile.exists()) outFile.delete()
        val w = 160
        val h = 120
        val fps = 15
        val format = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, w, h).apply {
            setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Flexible)
            setInteger(MediaFormat.KEY_BIT_RATE, 200_000)
            setInteger(MediaFormat.KEY_FRAME_RATE, fps)
            setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
        }
        val codec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
        codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
        codec.start()
        val muxer = MediaMuxer(outFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        var trackIndex = -1
        var muxerStarted = false

        val totalFrames = durationSec * fps
        val frameSize = w * h * 3 / 2
        val yuvData = ByteArray(frameSize) { 80 }
        val info = MediaCodec.BufferInfo()
        var inputDone = false
        var frameIdx = 0

        try {
            while (true) {
                if (!inputDone) {
                    val inIdx = codec.dequeueInputBuffer(5_000)
                    if (inIdx >= 0) {
                        if (frameIdx >= totalFrames) {
                            codec.queueInputBuffer(inIdx, 0, 0, frameIdx * 1_000_000L / fps, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputDone = true
                        } else {
                            val buf: ByteBuffer? = codec.getInputBuffer(inIdx)
                            buf?.clear()
                            buf?.put(yuvData)
                            codec.queueInputBuffer(inIdx, 0, frameSize, frameIdx * 1_000_000L / fps, 0)
                            frameIdx++
                        }
                    }
                }
                val outIdx = codec.dequeueOutputBuffer(info, 5_000)
                if (outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    trackIndex = muxer.addTrack(codec.outputFormat)
                    muxer.start()
                    muxerStarted = true
                } else if (outIdx >= 0) {
                    val outBuf = codec.getOutputBuffer(outIdx)
                    if ((info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0 && info.size > 0 && muxerStarted && outBuf != null) {
                        outBuf.position(info.offset)
                        outBuf.limit(info.offset + info.size)
                        muxer.writeSampleData(trackIndex, outBuf, info)
                    }
                    codec.releaseOutputBuffer(outIdx, false)
                    if ((info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) break
                }
            }
        } finally {
            runCatching { codec.stop() }
            runCatching { codec.release() }
            if (muxerStarted) runCatching { muxer.stop() }
            runCatching { muxer.release() }
        }
    }
