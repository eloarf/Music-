package com.example.analytics

import android.os.SystemClock
import com.example.data.database.entity.ListeningSessionEntity
import com.example.data.model.Song
import com.example.data.repository.AnalyticsRepository
import com.example.data.repository.SettingsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Tracks actual elapsed listening time for the active track using monotonic clock intervals.
 * Records sessions to Room only when real audio playback occurred, classifying completion status accurately.
 */
class ListeningSessionTracker(
    private val analyticsRepository: AnalyticsRepository,
    private val settingsRepository: SettingsRepository
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private var activeSong: Song? = null
    private var activeSource: String = "LIBRARY"
    private var sessionWallStartMs: Long = 0L
    private var accumulatedPlayMs: Long = 0L
    private var playIntervalStartElapsed: Long? = null

    @Synchronized
    fun onTrackSelected(song: Song, source: String, isPlayingNow: Boolean) {
        val previous = activeSong
        if (previous != null && previous.id != song.id) {
            flushActiveSession(reachedEnd = false)
        } else if (previous != null && previous.id == song.id) {
            return
        }
        activeSong = song
        activeSource = source
        sessionWallStartMs = System.currentTimeMillis()
        accumulatedPlayMs = 0L
        playIntervalStartElapsed = if (isPlayingNow) SystemClock.elapsedRealtime() else null
    }

    @Synchronized
    fun onPlayingStateChanged(isPlaying: Boolean) {
        if (activeSong == null) return
        val nowElapsed = SystemClock.elapsedRealtime()
        if (isPlaying) {
            if (playIntervalStartElapsed == null) {
                playIntervalStartElapsed = nowElapsed
            }
        } else {
            playIntervalStartElapsed?.let { start ->
                accumulatedPlayMs += (nowElapsed - start).coerceAtLeast(0L)
                playIntervalStartElapsed = null
            }
        }
    }

    @Synchronized
    fun onTrackEnded() {
        flushActiveSession(reachedEnd = true)
        activeSong = null
    }

    @Synchronized
    fun onStopPlayback() {
        flushActiveSession(reachedEnd = false)
        activeSong = null
    }

    @Synchronized
    private fun flushActiveSession(reachedEnd: Boolean) {
        val song = activeSong ?: return
        val nowElapsed = SystemClock.elapsedRealtime()
        playIntervalStartElapsed?.let { start ->
            accumulatedPlayMs += (nowElapsed - start).coerceAtLeast(0L)
            playIntervalStartElapsed = null
        }

        val listenedMs = accumulatedPlayMs
        val wallStart = sessionWallStartMs
        val wallEnd = System.currentTimeMillis()
        val sourceSnapshot = activeSource
        accumulatedPlayMs = 0L

        // Ignore sub-1.5s accidental taps
        if (listenedMs < 1_500L) return

        val genresSnapshot = song.genres.joinToString("; ") { it.name }

        scope.launch {
            val settings = settingsRepository.getSettingsOnce()
            if (!settings.trackListeningHistory) return@launch

            val minQualifiedMs = settings.qualifiedPlayMinSeconds.coerceAtLeast(5) * 1000L
            val completionStatus = when {
                reachedEnd || (song.durationMs > 0L && listenedMs >= (song.durationMs * 0.80).toLong()) ->
                    ListeningSessionEntity.STATUS_COMPLETED
                listenedMs >= minQualifiedMs ->
                    ListeningSessionEntity.STATUS_PARTIAL
                else ->
                    ListeningSessionEntity.STATUS_SKIPPED
            }

            analyticsRepository.recordSession(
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
                    playbackSource = sourceSnapshot
                )
            )
        }
    }
}
