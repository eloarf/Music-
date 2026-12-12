package com.example.analytics

import android.os.SystemClock
import com.example.data.database.entity.ActiveSessionCheckpointEntity
import com.example.data.database.entity.ListeningSessionEntity
import com.example.data.model.Song
import com.example.data.repository.AnalyticsRepository
import com.example.data.repository.SettingsRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.TimeZone
import java.util.UUID
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlin.math.abs

/**
 * Tracks actual elapsed listening time for the active track using monotonic clock intervals,
 * writes durable 20-second checkpoints for process-death recovery, records directional seek,
 * resume, replay, uninterrupted segment, playback mode/speed, and interactive screen-off signals,
 * and classifies session end reasons + structured playback source attribution.
 */
class ListeningSessionTracker(
    private val analyticsRepository: AnalyticsRepository,
    private val settingsRepository: SettingsRepository,
    private val wallClockMs: () -> Long = { System.currentTimeMillis() },
    private val elapsedClockMs: () -> Long = { SystemClock.elapsedRealtime() },
    private val checkpointIntervalMs: Long = DEFAULT_CHECKPOINT_INTERVAL_MS,
    persistenceDispatcher: CoroutineDispatcher = Executors.newSingleThreadExecutor().asCoroutineDispatcher(),
    private val timeZoneProvider: () -> TimeZone = { TimeZone.getDefault() },
    private val isBackgroundProvider: () -> Boolean = { false },
    private val isScreenOffProvider: (() -> Boolean)? = null
) {
    private val dbScope = CoroutineScope(SupervisorJob() + persistenceDispatcher)
    private val timerScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private var activeSong: Song? = null
    private var activeSource: String = "LIBRARY"
    private var activeSourceType: String = ListeningSessionEntity.SOURCE_LIBRARY
    private var activeSourcePlaylistId: Long? = null
    private var activeCheckpointId: String? = null
    private var sessionWallStartMs: Long = 0L
    private var sessionLocalDayKey: String = ""
    private var sessionUtcOffsetMinutes: Int = 0
    private var sessionLocalStartHour: Int = 0
    private var sessionWeekdayMon0: Int = 0
    private var accumulatedPlayMs: Long = 0L
    private var playIntervalStartElapsed: Long? = null
    private var currentSegmentAccumulatedMs: Long = 0L
    private var lastScreenSampleElapsed: Long? = null
    private var hasPausedSinceStart: Boolean = false
    private var checkpointWrittenForActiveSession: Boolean = false

    private var activeSeekCount: Int = 0
    private var activeTotalSeekDistanceMs: Long = 0L
    private var activeForwardSeekCount: Int = 0
    private var activeBackwardSeekCount: Int = 0
    private var activeForwardSeekDistanceMs: Long = 0L
    private var activeBackwardSeekDistanceMs: Long = 0L
    private var activeResumeCount: Int = 0
    private var activeReplayCount: Int = 0
    private var activeMaxUninterruptedMs: Long = 0L
    private var activeLastKnownPositionMs: Long = 0L
    private var activeShuffleUsed: Boolean = false
    private var activeRepeatModeUsed: String = ListeningSessionEntity.REPEAT_OFF
    private var activePlaybackSpeedUsed: Float = 1.0f
    private var activeScreenOffMs: Long = 0L
    private val activeHasScreenOffMeasurement: Boolean = isScreenOffProvider != null

    private var currentShuffleState: Boolean = false
    private var currentRepeatState: String = ListeningSessionEntity.REPEAT_OFF
    private var currentSpeedState: Float = 1.0f

    private var activeIsBackgroundPlayback: Boolean = false
    private var activeIsReplayed: Boolean = false
    private val recentSessionSongTimestamps = HashMap<Long, Long>()

    private var periodicCheckpointJob: Job? = null
    private var pendingTransitionReason: String? = null
    private var pendingTransitionTimestampElapsed: Long = 0L

    private var lastUiSeekElapsed: Long = -1L
    private var lastUiSeekTargetMs: Long = -1L
    private var lastRestartElapsed: Long = -1L

    fun recoverPendingCheckpointOnStartup(): Job {
        return dbScope.launch {
            runCatching {
                val settings = settingsRepository.getSettingsOnce()
                analyticsRepository.recoverInterruptedCheckpoint(
                    qualifiedPlayMinSeconds = settings.qualifiedPlayMinSeconds,
                    trackListeningHistory = settings.trackListeningHistory
                )
            }
        }
    }

    suspend fun recoverPendingCheckpointNow(): Boolean {
        val settings = settingsRepository.getSettingsOnce()
        return analyticsRepository.recoverInterruptedCheckpoint(
            qualifiedPlayMinSeconds = settings.qualifiedPlayMinSeconds,
            trackListeningHistory = settings.trackListeningHistory
        )
    }

    suspend fun awaitPendingPersistence() {
        dbScope.launch { }.join()
    }

    @Synchronized
    fun updatePlaybackMode(
        shuffleEnabled: Boolean? = null,
        repeatMode: String? = null,
        playbackSpeed: Float? = null
    ) {
        shuffleEnabled?.let {
            currentShuffleState = it
            if (activeSong != null && it) activeShuffleUsed = true
        }
        repeatMode?.let {
            currentRepeatState = it
            if (activeSong != null) activeRepeatModeUsed = it
        }
        playbackSpeed?.let {
            val clamped = it.coerceIn(0.5f, 2.0f)
            currentSpeedState = clamped
            if (activeSong != null) activePlaybackSpeedUsed = clamped
        }
    }

    fun recordBehaviorEvent(
        eventType: String,
        songId: Long? = null,
        sourceType: String = ListeningSessionEntity.SOURCE_OTHER,
        detail: String = ""
    ): Job {
        val nowWall = wallClockMs()
        val offset = AnalyticsTimeUtils.utcOffsetMinutesFor(nowWall, timeZoneProvider())
        return dbScope.launch {
            runCatching {
                val settings = settingsRepository.getSettingsOnce()
                if (!settings.trackListeningHistory) return@runCatching
                analyticsRepository.recordBehaviorEvent(
                    eventType = eventType,
                    songId = songId,
                    sourceType = sourceType,
                    detail = detail,
                    timestampMs = nowWall,
                    utcOffsetMinutes = offset
                )
            }
        }
    }

    @Synchronized
    fun onPositionUpdated(positionMs: Long) {
        if (activeSong == null) return
        activeLastKnownPositionMs = positionMs.coerceAtLeast(0L)
        sampleElapsedScreenStateLocked(elapsedClockMs())
    }

    @Synchronized
    fun markPendingTransitionReason(reason: String) {
        pendingTransitionReason = reason
        pendingTransitionTimestampElapsed = elapsedClockMs()
    }

    @Synchronized
    fun consumePendingTransitionReason(maxAgeMs: Long = 3_000L): String? {
        val reason = pendingTransitionReason ?: return null
        val age = (elapsedClockMs() - pendingTransitionTimestampElapsed).coerceAtLeast(0L)
        pendingTransitionReason = null
        return if (age <= maxAgeMs) reason else null
    }

    @Synchronized
    fun activeSongId(): Long? = activeSong?.id

    @Synchronized
    fun currentAccumulatedPlayMs(): Long {
        val running = playIntervalStartElapsed?.let { start ->
            (elapsedClockMs() - start).coerceAtLeast(0L)
        } ?: 0L
        return accumulatedPlayMs + running
    }

    @Synchronized
    fun recordSeek(deltaMs: Long) {
        if (activeSong == null) return
        activeSeekCount += 1
        val distance = abs(deltaMs)
        activeTotalSeekDistanceMs += distance
        if (deltaMs > 0L) {
            activeForwardSeekCount += 1
            activeForwardSeekDistanceMs += distance
        } else if (deltaMs < 0L) {
            activeBackwardSeekCount += 1
            activeBackwardSeekDistanceMs += distance
        }
        // Seeking ends an uninterrupted playback stretch
        sealCurrentSegmentLocked(elapsedClockMs(), resumeContinuous = playIntervalStartElapsed != null)
    }

    @Synchronized
    fun onTrackSelected(
        song: Song,
        source: String,
        isPlayingNow: Boolean,
        previousEndReason: String = ListeningSessionEntity.REASON_UNKNOWN,
        forceNewSession: Boolean = false,
        sourceType: String = ListeningSessionEntity.inferSourceType(source),
        sourcePlaylistId: Long? = null,
        isReplayedOverride: Boolean? = null
    ) {
        val previous = activeSong
        val previousSongId = previous?.id
        if (previous != null && (previous.id != song.id || forceNewSession)) {
            flushActiveSessionInternal(endReason = previousEndReason)
        } else if (previous != null && previous.id == song.id && !forceNewSession) {
            activeSong = song
            activeSource = source
            activeSourceType = sourceType
            activeSourcePlaylistId = if (sourceType == ListeningSessionEntity.SOURCE_PLAYLIST) sourcePlaylistId else null
            if (isBackgroundProvider()) activeIsBackgroundPlayback = true
            if (currentShuffleState) activeShuffleUsed = true
            onPlayingStateChanged(isPlayingNow)
            return
        }
        val nowWall = wallClockMs()
        val recentlyPlayedSame = recentSessionSongTimestamps[song.id]?.let { lastMs ->
            (nowWall - lastMs) in 0L..REPLAY_WINDOW_MS
        } == true
        val replayed = isReplayedOverride ?: ((previousSongId == song.id && forceNewSession) || recentlyPlayedSame)
        startNewSessionLocked(
            song = song,
            source = source,
            sourceType = sourceType,
            sourcePlaylistId = if (sourceType == ListeningSessionEntity.SOURCE_PLAYLIST) sourcePlaylistId else null,
            isPlayingNow = isPlayingNow,
            isReplayed = replayed
        )
    }

    @Synchronized
    fun onPlayingStateChanged(isPlaying: Boolean) {
        if (activeSong == null) return
        val nowElapsed = elapsedClockMs()
        if (isPlaying) {
            if (isBackgroundProvider()) {
                activeIsBackgroundPlayback = true
            }
            if (playIntervalStartElapsed == null) {
                if (hasPausedSinceStart) {
                    activeResumeCount += 1
                }
                playIntervalStartElapsed = nowElapsed
                lastScreenSampleElapsed = nowElapsed
                schedulePeriodicCheckpointLocked()
            }
        } else {
            sampleElapsedScreenStateLocked(nowElapsed)
            playIntervalStartElapsed?.let { start ->
                val intervalMs = (nowElapsed - start).coerceAtLeast(0L)
                accumulatedPlayMs += intervalMs
                currentSegmentAccumulatedMs += intervalMs
                if (currentSegmentAccumulatedMs > activeMaxUninterruptedMs) {
                    activeMaxUninterruptedMs = currentSegmentAccumulatedMs
                }
                currentSegmentAccumulatedMs = 0L
                playIntervalStartElapsed = null
                lastScreenSampleElapsed = null
                hasPausedSinceStart = true
            }
            cancelPeriodicCheckpointLocked()
        }
    }

    @Synchronized
    fun hasActiveSessionReachedCompletion(): Boolean {
        val song = activeSong ?: return false
        return song.durationMs > 0L &&
            currentAccumulatedPlayMs() >= (song.durationMs * COMPLETION_THRESHOLD_RATIO).toLong()
    }

    @Synchronized
    fun onSeekWithinTrack(
        deltaMs: Long,
        targetPositionMs: Long,
        isPlayingNow: Boolean,
        song: Song? = activeSong,
        source: String = activeSource,
        sourceType: String = activeSourceType,
        sourcePlaylistId: Long? = activeSourcePlaylistId,
        fromUiController: Boolean = false
    ) {
        val nowElapsed = elapsedClockMs()
        val clampedTarget = targetPositionMs.coerceAtLeast(0L)
        if (fromUiController) {
            lastUiSeekElapsed = nowElapsed
            lastUiSeekTargetMs = clampedTarget
        }
        val current = activeSong
        if (deltaMs != 0L && current != null) {
            recordSeek(deltaMs)
        }
        if (current != null) {
            activeLastKnownPositionMs = clampedTarget
        }
        val resolvedSource = source.ifBlank { activeSource }
        val resolvedSourceType = sourceType.ifBlank {
            ListeningSessionEntity.inferSourceType(resolvedSource)
        }
        val resolvedPlaylistId = if (resolvedSourceType == ListeningSessionEntity.SOURCE_PLAYLIST) {
            sourcePlaylistId
        } else {
            null
        }

        if (clampedTarget <= RESTART_POSITION_THRESHOLD_MS) {
            if (current != null && hasActiveSessionReachedCompletion()) {
                flushActiveSessionInternal(endReason = ListeningSessionEntity.REASON_NATURAL_END)
                startNewSessionLocked(
                    song = current,
                    source = resolvedSource,
                    sourceType = resolvedSourceType,
                    sourcePlaylistId = resolvedPlaylistId,
                    isPlayingNow = isPlayingNow,
                    isReplayed = true
                )
            } else if (current != null) {
                activeReplayCount += 1
            } else if (song != null) {
                startNewSessionLocked(
                    song = song,
                    source = resolvedSource,
                    sourceType = resolvedSourceType,
                    sourcePlaylistId = resolvedPlaylistId,
                    isPlayingNow = isPlayingNow,
                    isReplayed = true
                )
            }
        }
    }

    @Synchronized
    fun onServiceScrubberSeek(
        fromPositionMs: Long,
        targetPositionMs: Long,
        isPlayingNow: Boolean
    ) {
        val nowElapsed = elapsedClockMs()
        val clampedTarget = targetPositionMs.coerceAtLeast(0L)
        val recentlyHandledByUi = lastUiSeekElapsed >= 0L &&
            (nowElapsed - lastUiSeekElapsed) in 0L..250L &&
            abs(clampedTarget - lastUiSeekTargetMs) <= 50L
        if (recentlyHandledByUi) return
        val delta = clampedTarget - fromPositionMs.coerceAtLeast(0L)
        onSeekWithinTrack(
            deltaMs = delta,
            targetPositionMs = clampedTarget,
            isPlayingNow = isPlayingNow,
            fromUiController = false
        )
    }

    @Synchronized
    fun onExplicitTrackRestart(
        isPlayingNow: Boolean,
        song: Song? = activeSong,
        source: String = activeSource,
        sourceType: String = activeSourceType,
        sourcePlaylistId: Long? = activeSourcePlaylistId,
        currentPositionMs: Long = 0L,
        fromUiController: Boolean = false
    ) {
        val nowElapsed = elapsedClockMs()
        if (!fromUiController && lastRestartElapsed >= 0L && (nowElapsed - lastRestartElapsed) in 0L..350L) {
            return
        }
        lastRestartElapsed = nowElapsed
        onSeekWithinTrack(
            deltaMs = -currentPositionMs.coerceAtLeast(0L),
            targetPositionMs = 0L,
            isPlayingNow = isPlayingNow,
            song = song,
            source = source,
            sourceType = sourceType,
            sourcePlaylistId = sourcePlaylistId,
            fromUiController = fromUiController
        )
    }

    @Synchronized
    fun onQueueReplaced(): Job? {
        val job = flushActiveSessionInternal(endReason = ListeningSessionEntity.REASON_QUEUE_CHANGED)
        activeSong = null
        return job
    }

    @Synchronized
    fun onTrackEnded(): Job? {
        val job = flushActiveSessionInternal(endReason = ListeningSessionEntity.REASON_NATURAL_END)
        activeSong = null
        return job
    }

    @Synchronized
    fun onStopPlayback(): Job? {
        val job = flushActiveSessionInternal(endReason = ListeningSessionEntity.REASON_STOPPED)
        activeSong = null
        return job
    }

    fun flushForLifecycle(
        endReason: String = ListeningSessionEntity.REASON_INTERRUPTED,
        timeoutMs: Long = 450L
    ) {
        val job = synchronized(this) {
            val j = flushActiveSessionInternal(endReason = endReason)
            activeSong = null
            j
        } ?: return

        if (timeoutMs <= 0L) return
        val latch = CountDownLatch(1)
        job.invokeOnCompletion { latch.countDown() }
        runCatching {
            latch.await(timeoutMs, TimeUnit.MILLISECONDS)
        }
    }

    @Synchronized
    fun persistCheckpointNow(): Job? {
        val song = activeSong ?: return null
        val cpId = activeCheckpointId ?: return null
        val nowElapsed = elapsedClockMs()
        sampleElapsedScreenStateLocked(nowElapsed)
        val running = playIntervalStartElapsed?.let { start ->
            (nowElapsed - start).coerceAtLeast(0L)
        } ?: 0L
        val totalListenedMs = accumulatedPlayMs + running
        if (totalListenedMs < MIN_SESSION_MS) return null

        if (isBackgroundProvider()) {
            activeIsBackgroundPlayback = true
        }
        val effectiveMaxUninterrupted = maxOf(activeMaxUninterruptedMs, currentSegmentAccumulatedMs + running)
        val nowWall = wallClockMs()
        val checkpoint = ActiveSessionCheckpointEntity(
            id = ActiveSessionCheckpointEntity.SINGLETON_ID,
            checkpointId = cpId,
            songId = song.id,
            songTitleSnapshot = song.title,
            artistSnapshot = song.artist,
            albumSnapshot = song.album,
            genreSnapshot = song.genres.joinToString("; ") { it.name },
            songDurationMs = song.durationMs,
            sessionWallStartMs = sessionWallStartMs,
            accumulatedPlayMs = totalListenedMs,
            lastUpdatedWallMs = nowWall,
            playbackSource = activeSource,
            localDayKey = sessionLocalDayKey,
            utcOffsetMinutes = sessionUtcOffsetMinutes,
            sourceType = activeSourceType,
            sourcePlaylistId = activeSourcePlaylistId,
            durationAtPlaybackMs = song.durationMs,
            seekCount = activeSeekCount,
            totalSeekDistanceMs = activeTotalSeekDistanceMs,
            isBackgroundPlayback = activeIsBackgroundPlayback,
            isReplayed = activeIsReplayed,
            forwardSeekCount = activeForwardSeekCount,
            backwardSeekCount = activeBackwardSeekCount,
            forwardSeekDistanceMs = activeForwardSeekDistanceMs,
            backwardSeekDistanceMs = activeBackwardSeekDistanceMs,
            resumeCount = activeResumeCount,
            replayCount = activeReplayCount,
            maxUninterruptedMs = effectiveMaxUninterrupted,
            lastKnownPositionMs = activeLastKnownPositionMs,
            shuffleEnabledUsed = activeShuffleUsed,
            repeatModeUsed = activeRepeatModeUsed,
            playbackSpeedUsed = activePlaybackSpeedUsed,
            screenOffListenedMs = activeScreenOffMs.coerceIn(0L, totalListenedMs),
            hasScreenOffMeasurement = activeHasScreenOffMeasurement,
            trackingSchemaVersion = ListeningSessionEntity.TRACKING_VERSION_V9
        )
        checkpointWrittenForActiveSession = true

        return dbScope.launch {
            runCatching {
                val settings = settingsRepository.getSettingsOnce()
                if (!settings.trackListeningHistory) return@runCatching
                analyticsRepository.saveActiveCheckpoint(checkpoint)
            }
        }
    }

    @Synchronized
    private fun sampleElapsedScreenStateLocked(nowElapsed: Long) {
        if (playIntervalStartElapsed == null) return
        val provider = isScreenOffProvider ?: return
        val prevSample = lastScreenSampleElapsed ?: playIntervalStartElapsed ?: nowElapsed
        val delta = (nowElapsed - prevSample).coerceAtLeast(0L)
        if (delta > 0L && runCatching { provider() }.getOrDefault(false)) {
            activeScreenOffMs += delta
        }
        lastScreenSampleElapsed = nowElapsed
    }

    @Synchronized
    private fun sealCurrentSegmentLocked(nowElapsed: Long, resumeContinuous: Boolean) {
        sampleElapsedScreenStateLocked(nowElapsed)
        val running = playIntervalStartElapsed?.let { start ->
            val interval = (nowElapsed - start).coerceAtLeast(0L)
            accumulatedPlayMs += interval
            currentSegmentAccumulatedMs += interval
            if (resumeContinuous) {
                playIntervalStartElapsed = nowElapsed
                lastScreenSampleElapsed = nowElapsed
            } else {
                playIntervalStartElapsed = null
                lastScreenSampleElapsed = null
            }
            interval
        } ?: 0L
        if (currentSegmentAccumulatedMs > activeMaxUninterruptedMs) {
            activeMaxUninterruptedMs = currentSegmentAccumulatedMs
        }
        if (running >= 0L) {
            currentSegmentAccumulatedMs = 0L
        }
    }

    @Synchronized
    private fun startNewSessionLocked(
        song: Song,
        source: String,
        sourceType: String,
        sourcePlaylistId: Long?,
        isPlayingNow: Boolean,
        isReplayed: Boolean
    ) {
        val nowElapsed = elapsedClockMs()
        activeSong = song
        activeSource = source
        activeSourceType = sourceType
        activeSourcePlaylistId = sourcePlaylistId
        activeCheckpointId = UUID.randomUUID().toString()
        sessionWallStartMs = wallClockMs()
        val tz = timeZoneProvider()
        sessionUtcOffsetMinutes = AnalyticsTimeUtils.utcOffsetMinutesFor(sessionWallStartMs, tz)
        sessionLocalDayKey = AnalyticsTimeUtils.formatLocalDayKey(sessionWallStartMs, sessionUtcOffsetMinutes)
        sessionLocalStartHour = AnalyticsTimeUtils.localHourFor(sessionWallStartMs, sessionUtcOffsetMinutes)
        sessionWeekdayMon0 = AnalyticsTimeUtils.weekdayMon0For(sessionWallStartMs, sessionUtcOffsetMinutes)
        accumulatedPlayMs = 0L
        currentSegmentAccumulatedMs = 0L
        hasPausedSinceStart = false
        activeSeekCount = 0
        activeTotalSeekDistanceMs = 0L
        activeForwardSeekCount = 0
        activeBackwardSeekCount = 0
        activeForwardSeekDistanceMs = 0L
        activeBackwardSeekDistanceMs = 0L
        activeResumeCount = 0
        activeReplayCount = if (isReplayed) 1 else 0
        activeMaxUninterruptedMs = 0L
        activeLastKnownPositionMs = 0L
        activeShuffleUsed = currentShuffleState
        activeRepeatModeUsed = currentRepeatState
        activePlaybackSpeedUsed = currentSpeedState
        activeScreenOffMs = 0L
        activeIsBackgroundPlayback = isBackgroundProvider()
        activeIsReplayed = isReplayed
        checkpointWrittenForActiveSession = false
        playIntervalStartElapsed = if (isPlayingNow) nowElapsed else null
        lastScreenSampleElapsed = if (isPlayingNow) nowElapsed else null
        cancelPeriodicCheckpointLocked()
        if (isPlayingNow) {
            schedulePeriodicCheckpointLocked()
        }
    }

    @Synchronized
    private fun schedulePeriodicCheckpointLocked() {
        periodicCheckpointJob?.cancel()
        val interval = checkpointIntervalMs.coerceAtLeast(100L)
        val expectedCpId = activeCheckpointId ?: return
        periodicCheckpointJob = timerScope.launch {
            while (isActive) {
                delay(interval)
                val shouldPersist = synchronized(this@ListeningSessionTracker) {
                    activeSong != null &&
                        activeCheckpointId == expectedCpId &&
                        playIntervalStartElapsed != null
                }
                if (!shouldPersist) break
                persistCheckpointNow()
            }
        }
    }

    @Synchronized
    private fun cancelPeriodicCheckpointLocked() {
        periodicCheckpointJob?.cancel()
        periodicCheckpointJob = null
    }

    @Synchronized
    private fun flushActiveSessionInternal(endReason: String): Job? {
        cancelPeriodicCheckpointLocked()
        val song = activeSong ?: return null
        val cpId = activeCheckpointId ?: UUID.randomUUID().toString()
        val hadCheckpoint = checkpointWrittenForActiveSession

        val nowElapsed = elapsedClockMs()
        sealCurrentSegmentLocked(nowElapsed, resumeContinuous = false)

        val listenedMs = accumulatedPlayMs
        val wallStart = sessionWallStartMs
        val utcOffsetSnapshot = sessionUtcOffsetMinutes
        val localDayKeySnapshot = sessionLocalDayKey.ifBlank {
            AnalyticsTimeUtils.formatLocalDayKey(wallStart, utcOffsetSnapshot)
        }
        val localHourSnapshot = sessionLocalStartHour
        val weekdaySnapshot = sessionWeekdayMon0
        val wallEnd = wallClockMs().coerceAtLeast(wallStart)
        val sourceSnapshot = activeSource
        val sourceTypeSnapshot = activeSourceType
        val playlistIdSnapshot = activeSourcePlaylistId
        val seekCountSnapshot = activeSeekCount
        val seekDistSnapshot = activeTotalSeekDistanceMs
        val fwdSeekCountSnapshot = activeForwardSeekCount
        val bwdSeekCountSnapshot = activeBackwardSeekCount
        val fwdSeekDistSnapshot = activeForwardSeekDistanceMs
        val bwdSeekDistSnapshot = activeBackwardSeekDistanceMs
        val resumeCountSnapshot = activeResumeCount
        val replayCountSnapshot = activeReplayCount
        val maxUninterruptedSnapshot = activeMaxUninterruptedMs.coerceIn(0L, listenedMs)
        val endPositionSnapshot = if (endReason == ListeningSessionEntity.REASON_NATURAL_END && song.durationMs > 0L) {
            song.durationMs
        } else {
            activeLastKnownPositionMs
        }
        val shuffleSnapshot = activeShuffleUsed
        val repeatSnapshot = activeRepeatModeUsed
        val speedSnapshot = activePlaybackSpeedUsed
        val screenOffSnapshot = activeScreenOffMs.coerceIn(0L, listenedMs)
        val hasScreenOffSnapshot = activeHasScreenOffMeasurement
        val backgroundSnapshot = activeIsBackgroundPlayback || isBackgroundProvider()
        val replayedSnapshot = activeIsReplayed
        val interruptedSnapshot = endReason == ListeningSessionEntity.REASON_INTERRUPTED

        accumulatedPlayMs = 0L
        currentSegmentAccumulatedMs = 0L
        hasPausedSinceStart = false
        activeSeekCount = 0
        activeTotalSeekDistanceMs = 0L
        activeForwardSeekCount = 0
        activeBackwardSeekCount = 0
        activeForwardSeekDistanceMs = 0L
        activeBackwardSeekDistanceMs = 0L
        activeResumeCount = 0
        activeReplayCount = 0
        activeMaxUninterruptedMs = 0L
        activeLastKnownPositionMs = 0L
        activeScreenOffMs = 0L
        activeIsBackgroundPlayback = false
        activeIsReplayed = false
        activeCheckpointId = null
        checkpointWrittenForActiveSession = false

        // Ignore sub-1.5s accidental taps
        if (listenedMs < MIN_SESSION_MS) {
            if (hadCheckpoint) {
                return dbScope.launch {
                    runCatching { analyticsRepository.clearCheckpointIfMatches(cpId) }
                }
            }
            return null
        }

        recentSessionSongTimestamps[song.id] = wallEnd

        val genresSnapshot = song.genres.joinToString("; ") { it.name }
        val reachedEnd = endReason == ListeningSessionEntity.REASON_NATURAL_END
        val finalCheckpoint = ActiveSessionCheckpointEntity(
            id = ActiveSessionCheckpointEntity.SINGLETON_ID,
            checkpointId = cpId,
            songId = song.id,
            songTitleSnapshot = song.title,
            artistSnapshot = song.artist,
            albumSnapshot = song.album,
            genreSnapshot = genresSnapshot,
            songDurationMs = song.durationMs,
            sessionWallStartMs = wallStart,
            accumulatedPlayMs = listenedMs,
            lastUpdatedWallMs = wallEnd,
            playbackSource = sourceSnapshot,
            localDayKey = localDayKeySnapshot,
            utcOffsetMinutes = utcOffsetSnapshot,
            sourceType = sourceTypeSnapshot,
            sourcePlaylistId = playlistIdSnapshot,
            durationAtPlaybackMs = song.durationMs,
            seekCount = seekCountSnapshot,
            totalSeekDistanceMs = seekDistSnapshot,
            isBackgroundPlayback = backgroundSnapshot,
            isReplayed = replayedSnapshot,
            forwardSeekCount = fwdSeekCountSnapshot,
            backwardSeekCount = bwdSeekCountSnapshot,
            forwardSeekDistanceMs = fwdSeekDistSnapshot,
            backwardSeekDistanceMs = bwdSeekDistSnapshot,
            resumeCount = resumeCountSnapshot,
            replayCount = replayCountSnapshot,
            maxUninterruptedMs = maxUninterruptedSnapshot,
            lastKnownPositionMs = endPositionSnapshot,
            shuffleEnabledUsed = shuffleSnapshot,
            repeatModeUsed = repeatSnapshot,
            playbackSpeedUsed = speedSnapshot,
            screenOffListenedMs = screenOffSnapshot,
            hasScreenOffMeasurement = hasScreenOffSnapshot,
            trackingSchemaVersion = ListeningSessionEntity.TRACKING_VERSION_V9
        )

        return dbScope.launch {
            runCatching {
                val settings = settingsRepository.getSettingsOnce()
                if (!settings.trackListeningHistory) {
                    if (hadCheckpoint) {
                        analyticsRepository.clearCheckpointIfMatches(cpId)
                    }
                    return@runCatching
                }

                // Persist a final durable checkpoint before committing normal completion
                analyticsRepository.saveActiveCheckpoint(finalCheckpoint)

                val minQualifiedMs = settings.qualifiedPlayMinSeconds.coerceAtLeast(5) * 1000L
                val completionStatus = when {
                    reachedEnd || (song.durationMs > 0L && listenedMs >= (song.durationMs * 0.80).toLong()) ->
                        ListeningSessionEntity.STATUS_COMPLETED
                    listenedMs >= minQualifiedMs ->
                        ListeningSessionEntity.STATUS_PARTIAL
                    else ->
                        ListeningSessionEntity.STATUS_SKIPPED
                }
                val isQualified = completionStatus == ListeningSessionEntity.STATUS_COMPLETED ||
                    completionStatus == ListeningSessionEntity.STATUS_PARTIAL

                analyticsRepository.commitSessionAndClearCheckpoint(
                    ListeningSessionEntity(
                        songId = song.id,
                        songTitleSnapshot = song.title,
                        artistSnapshot = song.artist,
                        albumSnapshot = song.album,
                        genreSnapshot = genresSnapshot,
                        sessionStart = wallStart,
                        sessionEnd = wallEnd,
                        actualListenedMs = listenedMs,
                        completionStatus = completionStatus,
                        playbackSource = sourceSnapshot,
                        endReason = endReason,
                        checkpointId = cpId,
                        localDayKey = localDayKeySnapshot,
                        utcOffsetMinutes = utcOffsetSnapshot,
                        isQualifiedPlay = isQualified,
                        sourceType = sourceTypeSnapshot,
                        sourcePlaylistId = playlistIdSnapshot,
                        durationAtPlaybackMs = song.durationMs,
                        localStartHour = localHourSnapshot,
                        weekdayMon0 = weekdaySnapshot,
                        seekCount = seekCountSnapshot,
                        totalSeekDistanceMs = seekDistSnapshot,
                        wasInterrupted = interruptedSnapshot,
                        isBackgroundPlayback = backgroundSnapshot,
                        isReplayed = replayedSnapshot,
                        forwardSeekCount = fwdSeekCountSnapshot,
                        backwardSeekCount = bwdSeekCountSnapshot,
                        forwardSeekDistanceMs = fwdSeekDistSnapshot,
                        backwardSeekDistanceMs = bwdSeekDistSnapshot,
                        resumeCount = resumeCountSnapshot,
                        replayCount = replayCountSnapshot,
                        maxUninterruptedMs = maxUninterruptedSnapshot,
                        endPositionMs = endPositionSnapshot,
                        shuffleEnabledUsed = shuffleSnapshot,
                        repeatModeUsed = repeatSnapshot,
                        playbackSpeedUsed = speedSnapshot,
                        screenOffListenedMs = screenOffSnapshot,
                        hasScreenOffMeasurement = hasScreenOffSnapshot,
                        trackingSchemaVersion = ListeningSessionEntity.TRACKING_VERSION_V9
                    )
                )
            }
        }
    }

    companion object {
        const val MIN_SESSION_MS = 1_500L
        const val DEFAULT_CHECKPOINT_INTERVAL_MS = 20_000L
        const val REPLAY_WINDOW_MS = 15 * 60_000L
        const val COMPLETION_THRESHOLD_RATIO = 0.80
        const val RESTART_POSITION_THRESHOLD_MS = 5_000L
    }
}
