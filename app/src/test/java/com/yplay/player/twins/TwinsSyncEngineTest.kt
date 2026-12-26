package com.yplay.player.twins

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TwinsSyncEngineTest {

    private class FakeClock(
        var monoMs: Long = 10_000L,
        var serverBaseOffsetMs: Long = 500L,
        var rttSequenceMs: List<Long> = listOf(20L, 200L, 40L, 30L, 180L)
    ) : TwinsClock {
        private var idx = 0
        override fun monotonicNowMs(): Long = monoMs
        override suspend fun fetchServerTimeMs(): Long {
            val rtt = rttSequenceMs[idx % rttSequenceMs.size]
            idx++
            val send = monoMs
            monoMs += rtt
            return send + (rtt / 2L) + serverBaseOffsetMs
        }
    }

    private class FakeTransport(var snapshot: TwinsAnchor? = null) : TwinsSyncTransport {
        val sentAnchors = mutableListOf<TwinsAnchor>()
        val savedSnapshots = mutableListOf<TwinsAnchor>()
        override fun sendAnchor(anchor: TwinsAnchor) { sentAnchors.add(anchor) }
        override suspend fun saveSnapshot(anchor: TwinsAnchor) { savedSnapshots.add(anchor); snapshot = anchor }
        override suspend fun fetchSnapshot(roomId: String): TwinsAnchor? = snapshot
    }

    private class FakePlayer(
        override var positionMs: Long = 0L,
        override var isPlaying: Boolean = false,
        override var isBuffering: Boolean = false,
        override var canFineTuneRate: Boolean = true,
        var localFileMatches: Boolean = true
    ) : TwinsPlayerPort {
        var playCalls = 0
        var pauseCalls = 0
        val seeks = mutableListOf<Long>()
        val rates = mutableListOf<Float>()
        val loadedVideos = mutableListOf<TwinsAnchor>()
        override fun play() { isPlaying = true; playCalls++ }
        override fun pause() { isPlaying = false; pauseCalls++ }
        override fun seekTo(positionMs: Long) { this.positionMs = positionMs; seeks.add(positionMs) }
        override fun setRate(rate: Float) { rates.add(rate) }
        override fun loadVideo(anchor: TwinsAnchor) { loadedVideos.add(anchor) }
        override fun matchLocalFile(sizeBytes: Long, durationMs: Long, partialHash: String): Boolean = localFileMatches
    }

    @Test
    fun `ntp offset uses median of 3 lowest RTT samples`() {
        val samples = listOf(
            ClockSample(clientSendMonoMs = 0, serverMs = 1010, clientRecvMonoMs = 20),   // rtt=20, offset=1000
            ClockSample(clientSendMonoMs = 0, serverMs = 1900, clientRecvMonoMs = 200),  // rtt=200, offset=1800 (drop)
            ClockSample(clientSendMonoMs = 0, serverMs = 1035, clientRecvMonoMs = 30),   // rtt=30, offset=1020
            ClockSample(clientSendMonoMs = 0, serverMs = 1060, clientRecvMonoMs = 40),   // rtt=40, offset=1040
            ClockSample(clientSendMonoMs = 0, serverMs = 600, clientRecvMonoMs = 300)    // rtt=300, offset=450 (drop)
        )
        assertEquals(1020L, TwinsSyncEngine.computeClockOffsetMs(samples))
    }

    @Test
    fun `drift boundaries at 79, 80, 599, 600 ms and 40ms exit`() {
        // Behind target
        assertEquals(DriftAction.Ignore, TwinsSyncEngine.decideDriftAction(localPosMs = 1000, targetPosMs = 1079))
        assertEquals(DriftAction.NudgeRate(1.04f), TwinsSyncEngine.decideDriftAction(localPosMs = 1000, targetPosMs = 1080))
        assertEquals(DriftAction.NudgeRate(1.04f), TwinsSyncEngine.decideDriftAction(localPosMs = 1000, targetPosMs = 1599))
        assertEquals(DriftAction.HardSeek(1600), TwinsSyncEngine.decideDriftAction(localPosMs = 1000, targetPosMs = 1600))

        // Ahead of target
        assertEquals(DriftAction.Ignore, TwinsSyncEngine.decideDriftAction(localPosMs = 1079, targetPosMs = 1000))
        assertEquals(DriftAction.NudgeRate(0.96f), TwinsSyncEngine.decideDriftAction(localPosMs = 1080, targetPosMs = 1000))
        assertEquals(DriftAction.NudgeRate(0.96f), TwinsSyncEngine.decideDriftAction(localPosMs = 1599, targetPosMs = 1000))
        assertEquals(DriftAction.HardSeek(1000), TwinsSyncEngine.decideDriftAction(localPosMs = 1600, targetPosMs = 1000))

        // 40ms hysteresis exit while nudging
        assertEquals(
            DriftAction.NudgeRate(1.04f),
            TwinsSyncEngine.decideDriftAction(localPosMs = 1000, targetPosMs = 1040, currentlyNudging = true)
        )
        assertEquals(
            DriftAction.ResetRate,
            TwinsSyncEngine.decideDriftAction(localPosMs = 1000, targetPosMs = 1039, currentlyNudging = true)
        )
    }

    @Test
    fun `web mode seeks only at 1500ms or above and manual resync always seeks`() {
        assertEquals(
            DriftAction.Ignore,
            TwinsSyncEngine.decideDriftAction(localPosMs = 1000, targetPosMs = 2499, canFineTuneRate = false)
        )
        assertEquals(
            DriftAction.HardSeek(2500),
            TwinsSyncEngine.decideDriftAction(localPosMs = 1000, targetPosMs = 2500, canFineTuneRate = false)
        )
        assertEquals(
            DriftAction.HardSeek(1010),
            TwinsSyncEngine.decideDriftAction(localPosMs = 1000, targetPosMs = 1010, manualResync = true)
        )
    }

    @Test
    fun `dedup rejects duplicate and stale epoch-seq anchors`() = runBlocking {
        val clock = FakeClock(monoMs = 1_000L, serverBaseOffsetMs = 0L)
        val transport = FakeTransport()
        val player = FakePlayer(positionMs = 0L)
        val engine = TwinsSyncEngine("r1", "member-1", clock, transport, player)
        engine.configureRole(hostUserId = "host-1", epoch = 1L)

        val a1 = TwinsAnchor("r1", hostEpoch = 1, seq = 5, hostId = "host-1", videoId = "v1", state = TwinsPlaybackState.PLAYING, anchorPosMs = 1_000L, anchorServerMs = 1_000L)
        val aDup = a1.copy()
        val aStaleSeq = a1.copy(seq = 4)
        val aStaleEpoch = a1.copy(hostEpoch = 0, seq = 99)
        val aNewer = a1.copy(seq = 6, anchorPosMs = 1_200L)

        assertTrue(engine.onIncomingAnchor(a1))
        assertFalse(engine.onIncomingAnchor(aDup))
        assertFalse(engine.onIncomingAnchor(aStaleSeq))
        assertFalse(engine.onIncomingAnchor(aStaleEpoch))
        assertTrue(engine.onIncomingAnchor(aNewer))
        assertEquals(6L, engine.stateSnapshot().seq)
    }

    @Test
    fun `host handoff increments epoch and fences old host`() {
        val clock = FakeClock(monoMs = 5_000L, serverBaseOffsetMs = 0L)
        val transport = FakeTransport()
        val player = FakePlayer()
        val engine = TwinsSyncEngine("r1", "member-2", clock, transport, player)
        engine.configureRole(hostUserId = "host-1", epoch = 1L, initialSeq = 10L)

        engine.applyHostHandoff(newHostId = "host-2", newHostEpoch = 2L)
        assertFalse(engine.stateSnapshot().isHost)
        assertEquals("host-2", engine.stateSnapshot().hostId)
        assertEquals(2L, engine.stateSnapshot().hostEpoch)

        // Old host anchor rejected inside epoch 2
        val fromOldHost = TwinsAnchor("r1", hostEpoch = 2, seq = 1, hostId = "host-1", videoId = "v1", state = TwinsPlaybackState.PAUSED, anchorPosMs = 500L, anchorServerMs = 5_000L)
        assertFalse(engine.onIncomingAnchor(fromOldHost))

        // New host anchor accepted
        val fromNewHost = fromOldHost.copy(hostId = "host-2")
        assertTrue(engine.onIncomingAnchor(fromNewHost))
        assertEquals(1L, engine.stateSnapshot().seq)
    }

    @Test
    fun `join race buffers events and replays only strictly newer than snapshot`() = runBlocking {
        val clock = FakeClock(monoMs = 10_000L, serverBaseOffsetMs = 0L)
        val snap = TwinsAnchor("r1", hostEpoch = 1, seq = 10, hostId = "host-1", videoId = "v1", state = TwinsPlaybackState.PAUSED, anchorPosMs = 5_000L, anchorServerMs = 10_000L)
        val transport = FakeTransport(snapshot = snap)
        val player = FakePlayer()
        val engine = TwinsSyncEngine("r1", "member-1", clock, transport, player)
        engine.configureRole(hostUserId = "host-1", epoch = 1L)

        engine.beginJoinBuffer()
        engine.onIncomingAnchor(snap.copy(seq = 9, anchorPosMs = 4_000L))   // stale -> dropped
        engine.onIncomingAnchor(snap.copy(seq = 12, anchorPosMs = 8_000L))  // newer -> replayed second
        engine.onIncomingAnchor(snap.copy(seq = 11, anchorPosMs = 6_000L))  // newer -> replayed first
        val finalAnchor = engine.completeJoinFromSnapshot()

        assertEquals(12L, finalAnchor?.seq)
        assertEquals(8_000L, finalAnchor?.anchorPosMs)
        assertEquals(8_000L, player.positionMs)
    }

    @Test
    fun `host silent 8s pauses locally with no auto promote`() {
        val clock = FakeClock(monoMs = 10_000L, serverBaseOffsetMs = 0L)
        val transport = FakeTransport()
        val player = FakePlayer(positionMs = 1_000L, isPlaying = false)
        val engine = TwinsSyncEngine("r1", "member-1", clock, transport, player)
        engine.configureRole(hostUserId = "host-1", epoch = 1L)

        engine.onIncomingAnchor(
            TwinsAnchor("r1", 1, 1, "host-1", "v1", state = TwinsPlaybackState.PLAYING, anchorPosMs = 1_000L, anchorServerMs = 10_000L)
        )
        assertTrue(player.isPlaying)

        clock.monoMs = 17_999L
        engine.onTick()
        assertFalse(engine.stateSnapshot().hostSilentPaused)

        clock.monoMs = 18_000L
        engine.onTick()
        assertTrue(engine.stateSnapshot().hostSilentPaused)
        assertFalse(player.isPlaying)
        assertFalse(engine.stateSnapshot().isHost) // NO auto-promote
    }

    @Test
    fun `countdown starts 5s in future and late joiner jumps to target`() = runBlocking {
        val clock = FakeClock(monoMs = 1_000L, serverBaseOffsetMs = 0L)
        val transport = FakeTransport()
        val player = FakePlayer()
        val host = TwinsSyncEngine("r1", "host-1", clock, transport, player)
        host.configureRole("host-1", epoch = 1L)

        val cd = host.hostStartCountdown(videoId = "v1")
        assertEquals(TwinsPlaybackState.COUNTDOWN, cd.state)
        assertEquals(6_000L, cd.countdownStartServerMs)

        // Late joiner arrives 2.5s after startServerMs
        clock.monoMs = 8_500L
        val latePlayer = FakePlayer()
        val lateMember = TwinsSyncEngine("r1", "member-2", clock, transport, latePlayer)
        lateMember.configureRole("host-1", epoch = 1L)
        lateMember.onIncomingAnchor(cd)

        assertTrue(latePlayer.isPlaying)
        assertEquals(2_500L, latePlayer.positionMs)
    }

    @Test
    fun `local file mismatch marks source unavailable and pauses`() {
        val clock = FakeClock(monoMs = 1_000L, serverBaseOffsetMs = 0L)
        val transport = FakeTransport()
        val player = FakePlayer(localFileMatches = false)
        val engine = TwinsSyncEngine("r1", "member-1", clock, transport, player)
        engine.configureRole("host-1", epoch = 1L)

        engine.onIncomingAnchor(
            TwinsAnchor(
                roomId = "r1",
                hostEpoch = 1,
                seq = 1,
                hostId = "host-1",
                videoId = "local-1",
                videoSourceType = "local",
                localSizeBytes = 123_456L,
                localDurationMs = 90_000L,
                localPartialHash = "abc123",
                state = TwinsPlaybackState.PLAYING,
                anchorPosMs = 0L,
                anchorServerMs = 1_000L
            )
        )
        assertTrue(engine.stateSnapshot().sourceUnavailable)
        assertEquals(0, player.loadedVideos.size)
        assertFalse(player.isPlaying)
    }

    @Test
    fun `buffering never pauses host or other peers`() {
        val clock = FakeClock(monoMs = 1_000L, serverBaseOffsetMs = 0L)
        val transport = FakeTransport()
        val player = FakePlayer(positionMs = 0L, isPlaying = true, isBuffering = true)
        val engine = TwinsSyncEngine("r1", "member-1", clock, transport, player)
        engine.configureRole("host-1", epoch = 1L)

        engine.onIncomingAnchor(
            TwinsAnchor("r1", 1, 1, "host-1", "v1", state = TwinsPlaybackState.PLAYING, anchorPosMs = 0L, anchorServerMs = 1_000L)
        )
        val pauseBefore = player.pauseCalls
        clock.monoMs = 2_500L
        assertEquals(DriftAction.Ignore, engine.onTick())
        assertEquals(pauseBefore, player.pauseCalls)
        assertTrue(transport.sentAnchors.isEmpty())
    }

    @Test
    fun `anchor codec round trips all fields cleanly`() {
        val original = TwinsAnchor(
            roomId = "room-uuid-123",
            hostEpoch = 3L,
            seq = 42L,
            hostId = "host-uid-1",
            videoId = "yt:abc123",
            videoSourceType = "local",
            videoUrl = "https://example.com/v",
            videoTitle = "Demo",
            localSizeBytes = 999_999L,
            localDurationMs = 120_000L,
            localPartialHash = "deadbeef",
            state = TwinsPlaybackState.COUNTDOWN,
            anchorPosMs = 5_432L,
            anchorServerMs = 1_700_000_000_000L,
            rate = 1.04f,
            countdownStartServerMs = 1_700_000_005_000L
        )
        val decoded = TwinsAnchorCodec.fromJson(TwinsAnchorCodec.toJson(original))
        assertEquals(original, decoded)
    }
}
