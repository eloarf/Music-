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

/**
 * Tracks actual elapsed listening time for the active track using monotonic clock intervals,
 * writes durable 20-second checkpoints for process-death recovery, and classifies session end reasons.
 */
class ListeningSessionTracker(
    private val analyticsRepository: AnalyticsRepository,
    private val settingsRepository: SettingsRepository,
    private val wallClockMs: () -> Long = { System.currentTimeMillis() },
    private val elapsedClockMs: () -> Long = { SystemClock.elapsedRealtime() },
    private val checkpointIntervalMs: Long = DEFAULT_CHECKPOINT_INTERVAL_MS,
    persistenceDispatcher: CoroutineDispatcher = Executors.newSingleThreadExecutor().asCoroutineDispatcher(),
    private val timeZoneProvider: () -> TimeZone = { TimeZone.getDefault() }
) {
    private val dbScope = CoroutineScope(SupervisorJob() + persistenceDispatcher)
    private val timerScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private var activeSong: Song? = null
    private var activeSource: String = "LIBRARY"
    private var activeCheckpointId: String? = null
    private var sessionWallStartMs: Long = 0L
    private var sessionLocalDayKey: String = ""
    private var sessionUtcOffsetMinutes: Int = 0
    private var accumulatedPlayMs: Long = 0L
    private var playIntervalStartElapsed: Long? = null
    private var checkpointWrittenForActiveSession: Boolean = false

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
    fun onTrackSelected(
        song: Song,
        source: String,
        isPlayingNow: Boolean,
        previousEndReason: String = ListeningSessionEntity.REASON_UNKNOWN,
        forceNewSession: Boolean = false
    ) {
        val previous = activeSong
        if (previous != null && (previous.id != song.id || forceNewSession)) {
            flushActiveSessionInternal(endReason = previousEndReason)
        } else if (previous != null && previous.id == song.id && !forceNewSession) {
            activeSong = song
            activeSource = source
            onPlayingStateChanged(isPlayingNow)
            return
        }
        startNewSessionLocked(song = song, source = source, isPlayingNow = isPlayingNow)
    }

    @Synchronized
    fun onPlayingStateChanged(isPlaying: Boolean) {
        if (activeSong == null) return
        val nowElapsed = elapsedClockMs()
        if (isPlaying) {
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
    fun onSeekAway(minPreviousListenedMs: Long = MIN_SESSION_MS) {
        val song = activeSong ?: return
        val source = activeSource
        val wasPlaying = playIntervalStartElapsed != null
        val total = currentAccumulatedPlayMs()
        if (total < minPreviousListenedMs) {
            return
        }
        flushActiveSessionInternal(endReason = ListeningSessionEntity.REASON_SEEK_AWAY)
        startNewSessionLocked(song = song, source = source, isPlayingNow = wasPlaying)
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
            utcOffsetMinutes = sessionUtcOffsetMinutes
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
        isPlayingNow: Boolean
    ) {
        activeSong = song
        activeSource = source
        activeCheckpointId = UUID.randomUUID().toString()
        sessionWallStartMs = wallClockMs()
        val tz = timeZoneProvider()
        sessionUtcOffsetMinutes = AnalyticsTimeUtils.utcOffsetMinutesFor(sessionWallStartMs, tz)
        sessionLocalDayKey = AnalyticsTimeUtils.formatLocalDayKey(sessionWallStartMs, sessionUtcOffsetMinutes)
        accumulatedPlayMs = 0L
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
        val localDayKeySnapshot = sessionLocalDayKey.ifBlank {
            val offset = AnalyticsTimeUtils.utcOffsetMinutesFor(wallStart, timeZoneProvider())
            AnalyticsTimeUtils.formatLocalDayKey(wallStart, offset)
        }
        val utcOffsetSnapshot = sessionUtcOffsetMinutes
        val wallEnd = wallClockMs().coerceAtLeast(wallStart)
        val sourceSnapshot = activeSource

        accumulatedPlayMs = 0L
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
            utcOffsetMinutes = utcOffsetSnapshot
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
                        utcOffsetMinutes = utcOffsetSnapshot
                    )
                )
            }
        }
    }

    companion object {
        const val MIN_SESSION_MS = 1_500L
        const val DEFAULT_CHECKPOINT_INTERVAL_MS = 20_000L
    }
}
