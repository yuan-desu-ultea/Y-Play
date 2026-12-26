package com.yplay.player.twins

import kotlin.math.abs

enum class TwinsPlaybackState {
    IDLE,
    COUNTDOWN,
    PLAYING,
    PAUSED,
    HOST_SILENT_PAUSED
}

data class LocalFileFingerprint(
    val sizeBytes: Long,
    val durationMs: Long,
    val partialHash: String
) {
    val isPresent: Boolean
        get() = sizeBytes > 0L && durationMs > 0L && partialHash.isNotBlank()

    fun matches(other: LocalFileFingerprint): Boolean {
        if (!isPresent || !other.isPresent) return false
        return sizeBytes == other.sizeBytes &&
            durationMs == other.durationMs &&
            partialHash.equals(other.partialHash, ignoreCase = true)
    }
}

data class TwinsAnchor(
    val roomId: String,
    val hostEpoch: Long,
    val seq: Long,
    val hostId: String,
    val videoId: String,
    val videoSourceType: String = "url", // "url" | "local"
    val videoUrl: String = "",
    val videoTitle: String = "",
    val localSizeBytes: Long = 0L,
    val localDurationMs: Long = 0L,
    val localPartialHash: String = "",
    val state: TwinsPlaybackState = TwinsPlaybackState.IDLE,
    val anchorPosMs: Long = 0L,
    val anchorServerMs: Long = 0L,
    val rate: Float = 1.0f,
    val countdownStartServerMs: Long = 0L
) {
    val localFingerprint: LocalFileFingerprint
        get() = LocalFileFingerprint(localSizeBytes, localDurationMs, localPartialHash)

    val isLocalFile: Boolean
        get() = videoSourceType.equals("local", ignoreCase = true)

    /** Strictly newer fence: higher hostEpoch wins; within the same epoch, higher seq wins. */
    fun isNewerThan(other: TwinsAnchor?): Boolean {
        if (other == null) return true
        if (hostEpoch != other.hostEpoch) return hostEpoch > other.hostEpoch
        return seq > other.seq
    }
}

data class ClockSample(
    val clientSendMonoMs: Long,
    val serverMs: Long,
    val clientRecvMonoMs: Long
) {
    val rttMs: Long get() = (clientRecvMonoMs - clientSendMonoMs).coerceAtLeast(0L)
    val offsetMs: Long get() = serverMs - (clientSendMonoMs + rttMs / 2L)
}

interface TwinsClock {
    fun monotonicNowMs(): Long
    suspend fun fetchServerTimeMs(): Long
}

interface TwinsSyncTransport {
    fun sendAnchor(anchor: TwinsAnchor)
    suspend fun saveSnapshot(anchor: TwinsAnchor)
    suspend fun fetchSnapshot(roomId: String): TwinsAnchor?
}

interface TwinsPlayerPort {
    val positionMs: Long
    val isPlaying: Boolean
    val isBuffering: Boolean
    val canFineTuneRate: Boolean
    fun play()
    fun pause()
    fun seekTo(positionMs: Long)
    fun setRate(rate: Float)
    fun loadVideo(anchor: TwinsAnchor)
    fun matchLocalFile(sizeBytes: Long, durationMs: Long, partialHash: String): Boolean
}

sealed class DriftAction {
    data object Ignore : DriftAction()
    data class NudgeRate(val rate: Float) : DriftAction()
    data class HardSeek(val targetMs: Long) : DriftAction()
    data object ResetRate : DriftAction()
}

data class TwinsSyncEngineSnapshot(
    val roomId: String = "",
    val isHost: Boolean = false,
    val hostId: String = "",
    val hostEpoch: Long = 1L,
    val seq: Long = 0L,
    val playbackState: TwinsPlaybackState = TwinsPlaybackState.IDLE,
    val currentVideoId: String = "",
    val clockOffsetMs: Long = 0L,
    val isNudging: Boolean = false,
    val lastDriftMs: Long = 0L,
    val sourceUnavailable: Boolean = false,
    val hostSilentPaused: Boolean = false
)

/**
 * Pure-Kotlin host-authoritative watch-party sync engine (zero Android framework dependencies).
 *
 * Guarantees:
 * - Monotonic `(hostEpoch, seq)` fencing and duplicate dropping.
 * - 5-sample NTP-like clock offset (median of the 3 lowest-RTT samples), refreshed every 25s.
 * - Exact drift deadband: `<80ms` ignore, `80..<600ms` rate nudge `0.96x`/`1.04x` until `<40ms`,
 *   `>=600ms` or manual resync hard seek, Web mode seek-only at `>=1500ms`.
 * - 3s host heartbeat, 8s host-silent auto-pause (no auto-promote).
 * - Join/reconnect race-free ordering: subscribe & buffer -> fetch snapshot -> replay newer events.
 * - `COUNTDOWN_START` (`serverNow + 5000ms`); late joiners jump straight to target.
 * - Local buffering never pauses other peers.
 * - Local file verification via `(sizeBytes, durationMs, partialHash)` -> `"Source unavailable"`.
 */
class TwinsSyncEngine(
    private val roomId: String,
    private val selfUserId: String,
    private val clock: TwinsClock,
    private val transport: TwinsSyncTransport,
    private val player: TwinsPlayerPort
) {
    private var isHost: Boolean = false
    private var hostId: String = ""
    private var hostEpoch: Long = 1L
    private var seq: Long = 0L
    private var lastAnchor: TwinsAnchor? = null
    private var currentVideoId: String = ""
    private var sourceUnavailable: Boolean = false

    private var clockOffsetMs: Long = 0L
    private var lastClockSyncMonoMs: Long = Long.MIN_VALUE
    private var lastHostEventMonoMs: Long = Long.MIN_VALUE
    private var lastHeartbeatSentMonoMs: Long = Long.MIN_VALUE
    private var isNudging: Boolean = false
    private var lastDriftMs: Long = 0L
    private var hostSilentPaused: Boolean = false

    private var bufferingJoinEvents: Boolean = false
    private val pendingJoinBuffer = mutableListOf<TwinsAnchor>()

    fun stateSnapshot(): TwinsSyncEngineSnapshot = TwinsSyncEngineSnapshot(
        roomId = roomId,
        isHost = isHost,
        hostId = hostId,
        hostEpoch = hostEpoch,
        seq = seq,
        playbackState = lastAnchor?.state ?: TwinsPlaybackState.IDLE,
        currentVideoId = currentVideoId,
        clockOffsetMs = clockOffsetMs,
        isNudging = isNudging,
        lastDriftMs = lastDriftMs,
        sourceUnavailable = sourceUnavailable,
        hostSilentPaused = hostSilentPaused
    )

    fun serverNowMs(): Long = clock.monotonicNowMs() + clockOffsetMs

    fun shouldRefreshClock(): Boolean {
        if (lastClockSyncMonoMs == Long.MIN_VALUE) return true
        return clock.monotonicNowMs() - lastClockSyncMonoMs >= CLOCK_REFRESH_INTERVAL_MS
    }

    /** Takes 5 RTT samples against server clock_timestamp() and stores median of 3 lowest RTT. */
    suspend fun syncClock(): Long {
        val samples = ArrayList<ClockSample>(CLOCK_SAMPLE_COUNT)
        repeat(CLOCK_SAMPLE_COUNT) {
            val sendMono = clock.monotonicNowMs()
            val serverMs = clock.fetchServerTimeMs()
            val recvMono = clock.monotonicNowMs()
            samples.add(ClockSample(sendMono, serverMs, recvMono))
        }
        clockOffsetMs = computeClockOffsetMs(samples)
        lastClockSyncMonoMs = clock.monotonicNowMs()
        return clockOffsetMs
    }

    fun configureRole(hostUserId: String, epoch: Long, initialSeq: Long = 0L) {
        hostId = hostUserId
        hostEpoch = epoch.coerceAtLeast(1L)
        if (initialSeq > seq) seq = initialSeq
        isHost = (selfUserId.isNotBlank() && selfUserId == hostUserId)
    }

    // -----------------------------------------------------------------------
    // Join / Reconnect Race-Free Ordering
    // -----------------------------------------------------------------------

    /** Call immediately after subscribing to private control channel and before fetching snapshot. */
    fun beginJoinBuffer() {
        bufferingJoinEvents = true
        pendingJoinBuffer.clear()
    }

    /** Fetch authoritative snapshot, apply it as baseline, then replay strictly newer buffered events. */
    suspend fun completeJoinFromSnapshot(): TwinsAnchor? {
        val snap = transport.fetchSnapshot(roomId)
        bufferingJoinEvents = false
        val queued = pendingJoinBuffer.toList()
        pendingJoinBuffer.clear()

        if (snap != null && snap.isNewerThan(lastAnchor)) {
            applyRemoteAnchorInternal(snap, forceJump = true)
        }
        // Replay buffered events strictly in (hostEpoch, seq) order, dropping stale/duplicate entries
        queued
            .sortedWith(compareBy<TwinsAnchor> { it.hostEpoch }.thenBy { it.seq })
            .forEach { ev ->
                if (ev.isNewerThan(lastAnchor)) {
                    applyRemoteAnchorInternal(ev, forceJump = false)
                }
            }
        return lastAnchor
    }

    // -----------------------------------------------------------------------
    // Host-Authoritative Emit Operations
    // -----------------------------------------------------------------------

    suspend fun hostEmitChange(
        state: TwinsPlaybackState,
        positionMs: Long = player.positionMs,
        rate: Float = 1.0f,
        videoId: String = currentVideoId,
        videoSourceType: String = lastAnchor?.videoSourceType ?: "url",
        videoUrl: String = lastAnchor?.videoUrl.orEmpty(),
        videoTitle: String = lastAnchor?.videoTitle.orEmpty(),
        localSizeBytes: Long = lastAnchor?.localSizeBytes ?: 0L,
        localDurationMs: Long = lastAnchor?.localDurationMs ?: 0L,
        localPartialHash: String = lastAnchor?.localPartialHash.orEmpty(),
        countdownStartServerMs: Long = 0L
    ): TwinsAnchor {
        check(isHost) { "Only the active host can emit control anchors" }
        seq += 1L
        currentVideoId = videoId
        val anchor = TwinsAnchor(
            roomId = roomId,
            hostEpoch = hostEpoch,
            seq = seq,
            hostId = selfUserId,
            videoId = videoId,
            videoSourceType = videoSourceType,
            videoUrl = videoUrl,
            videoTitle = videoTitle,
            localSizeBytes = localSizeBytes,
            localDurationMs = localDurationMs,
            localPartialHash = localPartialHash,
            state = state,
            anchorPosMs = positionMs.coerceAtLeast(0L),
            anchorServerMs = serverNowMs(),
            rate = rate.coerceIn(0.25f, 4.0f),
            countdownStartServerMs = countdownStartServerMs
        )
        lastAnchor = anchor
        lastHeartbeatSentMonoMs = clock.monotonicNowMs()
        lastHostEventMonoMs = lastHeartbeatSentMonoMs
        hostSilentPaused = false
        transport.sendAnchor(anchor)
        transport.saveSnapshot(anchor)
        return anchor
    }

    suspend fun hostStartCountdown(
        videoId: String,
        videoSourceType: String = "url",
        videoUrl: String = "",
        videoTitle: String = "",
        localSizeBytes: Long = 0L,
        localDurationMs: Long = 0L,
        localPartialHash: String = "",
        countdownDelayMs: Long = COUNTDOWN_DURATION_MS
    ): TwinsAnchor {
        val startServer = serverNowMs() + countdownDelayMs.coerceAtLeast(1_000L)
        return hostEmitChange(
            state = TwinsPlaybackState.COUNTDOWN,
            positionMs = 0L,
            rate = 1.0f,
            videoId = videoId,
            videoSourceType = videoSourceType,
            videoUrl = videoUrl,
            videoTitle = videoTitle,
            localSizeBytes = localSizeBytes,
            localDurationMs = localDurationMs,
            localPartialHash = localPartialHash,
            countdownStartServerMs = startServer
        )
    }

    /** Sends a 3s heartbeat with current host anchor (broadcast only; no unnecessary DB write). */
    fun hostMaybeSendHeartbeat(): TwinsAnchor? {
        if (!isHost) return null
        val anchor = lastAnchor ?: return null
        val nowMono = clock.monotonicNowMs()
        if (lastHeartbeatSentMonoMs != Long.MIN_VALUE &&
            nowMono - lastHeartbeatSentMonoMs < HOST_HEARTBEAT_INTERVAL_MS
        ) {
            return null
        }
        seq += 1L
        val hb = anchor.copy(
            seq = seq,
            anchorPosMs = player.positionMs.coerceAtLeast(0L),
            anchorServerMs = serverNowMs()
        )
        lastAnchor = hb
        lastHeartbeatSentMonoMs = nowMono
        lastHostEventMonoMs = nowMono
        transport.sendAnchor(hb)
        return hb
    }

    /** Advances host authority cleanly after server `twins_pass_host` increments hostEpoch. */
    fun applyHostHandoff(newHostId: String, newHostEpoch: Long) {
        if (newHostEpoch < hostEpoch) return
        hostId = newHostId
        hostEpoch = newHostEpoch
        seq = 0L
        isHost = (selfUserId.isNotBlank() && selfUserId == newHostId)
        lastHostEventMonoMs = clock.monotonicNowMs()
        hostSilentPaused = false
        isNudging = false
    }

    // -----------------------------------------------------------------------
    // Receive & Tick Operations
    // -----------------------------------------------------------------------

    /** Accepts incoming realtime anchor. Buffers during join; enforces monotonic (hostEpoch, seq). */
    fun onIncomingAnchor(anchor: TwinsAnchor): Boolean {
        if (anchor.roomId != roomId) return false
        if (bufferingJoinEvents) {
            pendingJoinBuffer.add(anchor)
            return true
        }
        if (!anchor.isNewerThan(lastAnchor)) return false
        // Reject anchors from a stale host inside an epoch we already assigned to someone else
        if (anchor.hostEpoch == hostEpoch && hostId.isNotBlank() && anchor.hostId != hostId) {
            return false
        }
        applyRemoteAnchorInternal(anchor, forceJump = false)
        return true
    }

    private fun applyRemoteAnchorInternal(anchor: TwinsAnchor, forceJump: Boolean) {
        val prevVideoId = currentVideoId
        val wasHostSilentPaused = hostSilentPaused
        lastAnchor = anchor
        hostId = anchor.hostId
        hostEpoch = anchor.hostEpoch
        seq = anchor.seq
        isHost = (selfUserId.isNotBlank() && selfUserId == anchor.hostId)
        lastHostEventMonoMs = clock.monotonicNowMs()
        hostSilentPaused = false

        // Load or verify video source on video change
        if (anchor.videoId.isNotBlank() && anchor.videoId != prevVideoId) {
            currentVideoId = anchor.videoId
            if (anchor.isLocalFile) {
                val matched = player.matchLocalFile(
                    sizeBytes = anchor.localSizeBytes,
                    durationMs = anchor.localDurationMs,
                    partialHash = anchor.localPartialHash
                )
                sourceUnavailable = !matched
                if (sourceUnavailable) {
                    player.pause()
                    player.setRate(1.0f)
                    isNudging = false
                    return
                }
            } else {
                sourceUnavailable = false
            }
            player.loadVideo(anchor)
        }

        if (sourceUnavailable) return
        val nowSrv = serverNowMs()

        when (anchor.state) {
            TwinsPlaybackState.IDLE -> {
                player.pause()
                player.setRate(1.0f)
                isNudging = false
            }
            TwinsPlaybackState.COUNTDOWN -> {
                if (anchor.countdownStartServerMs > 0L && nowSrv >= anchor.countdownStartServerMs) {
                    // Late joiner after countdown expired -> jump straight to target and play
                    val target = computeTargetPosMs(
                        anchorPosMs = 0L,
                        anchorServerMs = anchor.countdownStartServerMs,
                        serverNowMs = nowSrv,
                        rate = anchor.rate,
                        state = TwinsPlaybackState.PLAYING
                    )
                    player.seekTo(target)
                    player.setRate(anchor.rate)
                    player.play()
                    isNudging = false
                } else {
                    player.seekTo(0L)
                    player.pause()
                    player.setRate(1.0f)
                    isNudging = false
                }
            }
            TwinsPlaybackState.PAUSED, TwinsPlaybackState.HOST_SILENT_PAUSED -> {
                val target = anchor.anchorPosMs.coerceAtLeast(0L)
                if (abs(target - player.positionMs) >= IGNORE_DRIFT_MS || forceJump) {
                    player.seekTo(target)
                }
                player.pause()
                player.setRate(1.0f)
                isNudging = false
            }
            TwinsPlaybackState.PLAYING -> {
                val target = computeTargetPosMs(anchor, nowSrv)
                if (forceJump || wasHostSilentPaused || !player.isPlaying) {
                    player.seekTo(target)
                    player.setRate(anchor.rate)
                    player.play()
                    isNudging = false
                    lastDriftMs = 0L
                } else {
                    applyDriftCorrection(manualResync = false)
                }
            }
        }
    }

    /**
     * Periodic tick called by the controller (e.g. every 500ms-1000ms):
     * - Starts playback when a COUNTDOWN target arrives.
     * - Detects 8s host silence and pauses locally (NO auto-promote).
     * - Applies drift deadband correction while playing (local buffering never pauses others).
     */
    fun onTick(): DriftAction {
        val anchor = lastAnchor ?: return DriftAction.Ignore
        val nowMono = clock.monotonicNowMs()
        val nowSrv = serverNowMs()

        // Host silent timeout (members only; no auto-promote)
        if (!isHost &&
            anchor.state == TwinsPlaybackState.PLAYING &&
            !hostSilentPaused &&
            lastHostEventMonoMs != Long.MIN_VALUE &&
            nowMono - lastHostEventMonoMs >= HOST_SILENT_TIMEOUT_MS
        ) {
            hostSilentPaused = true
            isNudging = false
            player.setRate(1.0f)
            player.pause()
            return DriftAction.Ignore
        }

        if (sourceUnavailable || hostSilentPaused) return DriftAction.Ignore

        // Countdown completion trigger
        if (anchor.state == TwinsPlaybackState.COUNTDOWN &&
            anchor.countdownStartServerMs > 0L &&
            nowSrv >= anchor.countdownStartServerMs
        ) {
            val target = computeTargetPosMs(
                anchorPosMs = 0L,
                anchorServerMs = anchor.countdownStartServerMs,
                serverNowMs = nowSrv,
                rate = anchor.rate,
                state = TwinsPlaybackState.PLAYING
            )
            lastAnchor = anchor.copy(
                state = TwinsPlaybackState.PLAYING,
                anchorPosMs = 0L,
                anchorServerMs = anchor.countdownStartServerMs
            )
            player.seekTo(target)
            player.setRate(anchor.rate)
            player.play()
            isNudging = false
            return DriftAction.HardSeek(target)
        }

        // Local buffering never pauses anyone else; skip correction until buffered
        if (player.isBuffering || anchor.state != TwinsPlaybackState.PLAYING || isHost) {
            return DriftAction.Ignore
        }

        return applyDriftCorrection(manualResync = false)
    }

    /** Manual Drift Resync button: always hard-seeks to current authoritative target. */
    fun manualResync(): DriftAction {
        val anchor = lastAnchor ?: return DriftAction.Ignore
        if (sourceUnavailable) return DriftAction.Ignore
        return applyDriftCorrection(manualResync = true)
    }

    fun applyDriftCorrection(manualResync: Boolean): DriftAction {
        val anchor = lastAnchor ?: return DriftAction.Ignore
        val target = computeTargetPosMs(anchor, serverNowMs())
        val local = player.positionMs.coerceAtLeast(0L)
        val drift = target - local
        lastDriftMs = drift

        val action = decideDriftAction(
            localPosMs = local,
            targetPosMs = target,
            baseRate = anchor.rate,
            currentlyNudging = isNudging,
            canFineTuneRate = player.canFineTuneRate,
            manualResync = manualResync
        )

        when (action) {
            DriftAction.Ignore -> Unit
            is DriftAction.NudgeRate -> {
                isNudging = true
                player.setRate(action.rate)
            }
            is DriftAction.ResetRate -> {
                isNudging = false
                player.setRate(anchor.rate)
            }
            is DriftAction.HardSeek -> {
                isNudging = false
                player.seekTo(action.targetMs)
                player.setRate(anchor.rate)
            }
        }
        return action
    }

    companion object {
        const val CLOCK_SAMPLE_COUNT = 5
        const val CLOCK_BEST_COUNT = 3
        const val CLOCK_REFRESH_INTERVAL_MS = 25_000L
        const val HOST_HEARTBEAT_INTERVAL_MS = 3_000L
        const val HOST_SILENT_TIMEOUT_MS = 8_000L
        const val COUNTDOWN_DURATION_MS = 5_000L

        const val IGNORE_DRIFT_MS = 80L
        const val NUDGE_EXIT_DRIFT_MS = 40L
        const val HARD_SEEK_DRIFT_MS = 600L
        const val WEB_SEEK_ONLY_DRIFT_MS = 1_500L
        const val NUDGE_SLOW_MULTIPLIER = 0.96f
        const val NUDGE_FAST_MULTIPLIER = 1.04f

        /** Takes 3 lowest-RTT samples (or all if fewer) and returns their median offset. */
        fun computeClockOffsetMs(samples: List<ClockSample>): Long {
            if (samples.isEmpty()) return 0L
            val bestOffsets = samples
                .sortedBy { it.rttMs }
                .take(CLOCK_BEST_COUNT.coerceAtMost(samples.size))
                .map { it.offsetMs }
                .sorted()
            val mid = bestOffsets.size / 2
            return if (bestOffsets.size % 2 == 1) {
                bestOffsets[mid]
            } else {
                (bestOffsets[mid - 1] + bestOffsets[mid]) / 2L
            }
        }

        fun computeTargetPosMs(anchor: TwinsAnchor, serverNowMs: Long): Long =
            computeTargetPosMs(
                anchorPosMs = anchor.anchorPosMs,
                anchorServerMs = anchor.anchorServerMs,
                serverNowMs = serverNowMs,
                rate = anchor.rate,
                state = anchor.state
            )

        fun computeTargetPosMs(
            anchorPosMs: Long,
            anchorServerMs: Long,
            serverNowMs: Long,
            rate: Float,
            state: TwinsPlaybackState
        ): Long {
            val base = anchorPosMs.coerceAtLeast(0L)
            if (state != TwinsPlaybackState.PLAYING) return base
            val elapsed = (serverNowMs - anchorServerMs).coerceAtLeast(0L)
            return base + (rate.coerceIn(0.25f, 4.0f) * elapsed).toLong()
        }

        /**
         * Pure drift decision function:
         * - Manual Resync -> always `HardSeek(target)`
         * - Web mode (`!canFineTuneRate`) -> `HardSeek(target)` only when `abs(drift) >= 1500ms`
         * - Currently nudging & `abs(drift) < 40ms` -> `ResetRate` (exit nudge hysteresis)
         * - `abs(drift) < 80ms` -> `Ignore`
         * - `80ms <= abs(drift) < 600ms` -> `NudgeRate(baseRate * 0.96f / 1.04f)`
         * - `abs(drift) >= 600ms` -> `HardSeek(target)`
         */
        fun decideDriftAction(
            localPosMs: Long,
            targetPosMs: Long,
            baseRate: Float = 1.0f,
            currentlyNudging: Boolean = false,
            canFineTuneRate: Boolean = true,
            manualResync: Boolean = false
        ): DriftAction {
            val target = targetPosMs.coerceAtLeast(0L)
            val drift = target - localPosMs.coerceAtLeast(0L)
            val mag = abs(drift)

            if (manualResync) return DriftAction.HardSeek(target)

            if (!canFineTuneRate) {
                return if (mag >= WEB_SEEK_ONLY_DRIFT_MS) DriftAction.HardSeek(target) else DriftAction.Ignore
            }

            if (currentlyNudging && mag < NUDGE_EXIT_DRIFT_MS) {
                return DriftAction.ResetRate
            }

            return when {
                mag < IGNORE_DRIFT_MS -> if (currentlyNudging) {
                    DriftAction.NudgeRate(baseRate * if (drift > 0L) NUDGE_FAST_MULTIPLIER else NUDGE_SLOW_MULTIPLIER)
                } else {
                    DriftAction.Ignore
                }
                mag < HARD_SEEK_DRIFT_MS -> DriftAction.NudgeRate(
                    baseRate * if (drift > 0L) NUDGE_FAST_MULTIPLIER else NUDGE_SLOW_MULTIPLIER
                )
                else -> DriftAction.HardSeek(target)
            }
        }
    }
}
