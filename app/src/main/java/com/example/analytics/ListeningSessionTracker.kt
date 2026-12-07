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
 * writes durable 20-second checkpoints for process-death recovery, records seek/replay/background
 * signals, and classifies session end reasons + structured playback source attribution.
 */
class ListeningSessionTracker(
    private val analyticsRepository: AnalyticsRepository,
    private val settingsRepository: SettingsRepository,
    private val wallClockMs: () -> Long = { System.currentTimeMillis() },
    private val elapsedClockMs: () -> Long = { SystemClock.elapsedRealtime() },
    private val checkpointIntervalMs: Long = DEFAULT_CHECKPOINT_INTERVAL_MS,
    persistenceDispatcher: CoroutineDispatcher = Executors.newSingleThreadExecutor().asCoroutineDispatcher(),
    private val timeZoneProvider: () -> TimeZone = { TimeZone.getDefault() },
    private val isBackgroundProvider: () -> Boolean = { false }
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
    private var checkpointWrittenForActiveSession: Boolean = false
    private var activeSeekCount: Int = 0
    private var activeTotalSeekDistanceMs: Long = 0L
    private var activeIsBackgroundPlayback: Boolean = false
    private var activeIsReplayed: Boolean = false
    private val recentSessionSongTimestamps = HashMap<Long, Long>()

    private var periodicCheckpointJob: Job? = null
    private var pendingTransitionReason: String? = null
    private var pendingTransitionTimestampElapsed: Long = 0L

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
        activeTotalSeekDistanceMs += abs(deltaMs)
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
                playIntervalStartElapsed = nowElapsed
                schedulePeriodicCheckpointLocked()
            }
        } else {
            playIntervalStartElapsed?.let { start ->
                accumulatedPlayMs += (nowElapsed - start).coerceAtLeast(0L)
                playIntervalStartElapsed = null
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
        sourcePlaylistId: Long? = activeSourcePlaylistId
    ) {
        val current = activeSong
        if (deltaMs != 0L && current != null) {
            recordSeek(deltaMs)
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

        if (targetPositionMs.coerceAtLeast(0L) <= RESTART_POSITION_THRESHOLD_MS) {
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
            } else if (current == null && song != null) {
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
    fun onExplicitTrackRestart(
        isPlayingNow: Boolean,
        song: Song? = activeSong,
        source: String = activeSource,
        sourceType: String = activeSourceType,
        sourcePlaylistId: Long? = activeSourcePlaylistId,
        currentPositionMs: Long = 0L
    ) {
        onSeekWithinTrack(
            deltaMs = -currentPositionMs.coerceAtLeast(0L),
            targetPositionMs = 0L,
            isPlayingNow = isPlayingNow,
            song = song,
            source = source,
            sourceType = sourceType,
            sourcePlaylistId = sourcePlaylistId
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
        val running = playIntervalStartElapsed?.let { start ->
            (nowElapsed - start).coerceAtLeast(0L)
        } ?: 0L
        val totalListenedMs = accumulatedPlayMs + running
        if (totalListenedMs < MIN_SESSION_MS) return null

        if (isBackgroundProvider()) {
            activeIsBackgroundPlayback = true
        }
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
            isReplayed = activeIsReplayed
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
    private fun startNewSessionLocked(
        song: Song,
        source: String,
        sourceType: String,
        sourcePlaylistId: Long?,
        isPlayingNow: Boolean,
        isReplayed: Boolean
    ) {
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
        activeSeekCount = 0
        activeTotalSeekDistanceMs = 0L
        activeIsBackgroundPlayback = isBackgroundProvider()
        activeIsReplayed = isReplayed
        checkpointWrittenForActiveSession = false
        playIntervalStartElapsed = if (isPlayingNow) elapsedClockMs() else null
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
        playIntervalStartElapsed?.let { start ->
            accumulatedPlayMs += (nowElapsed - start).coerceAtLeast(0L)
            playIntervalStartElapsed = null
        }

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
        val backgroundSnapshot = activeIsBackgroundPlayback || isBackgroundProvider()
        val replayedSnapshot = activeIsReplayed
        val interruptedSnapshot = endReason == ListeningSessionEntity.REASON_INTERRUPTED

        accumulatedPlayMs = 0L
        activeSeekCount = 0
        activeTotalSeekDistanceMs = 0L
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
            isReplayed = replayedSnapshot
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
                        isReplayed = replayedSnapshot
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
