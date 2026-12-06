package com.example.playback

import android.content.ComponentName
import android.content.Context
import androidx.compose.runtime.Immutable
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.example.analytics.ListeningSessionTracker
import com.example.data.database.entity.ListeningSessionEntity
import com.example.data.model.PlaybackResumeSnapshot
import com.example.data.model.RepeatModePref
import com.example.data.model.Song
import com.example.data.repository.MusicRepository
import com.example.data.repository.SettingsRepository
import com.example.playback.service.MusicPlaybackService
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@Immutable
data class PlaybackProgress(
    val positionMs: Long = 0L,
    val durationMs: Long = 0L
)

@Immutable
data class PlaybackUiState(
    val currentSong: Song? = null,
    val queue: List<Song> = emptyList(),
    val currentIndex: Int = -1,
    val isPlaying: Boolean = false,
    val durationMs: Long = 0L,
    val shuffleEnabled: Boolean = false,
    val repeatMode: RepeatModePref = RepeatModePref.OFF,
    val playbackSpeed: Float = 1.0f,
    val sleepTimerRemainingMs: Long? = null,
    val playbackSource: String = "LIBRARY",
    val errorMessage: String? = null
)

class PlaybackController(
    private val context: Context,
    private val musicRepository: MusicRepository,
    private val settingsRepository: SettingsRepository,
    private val sessionTracker: ListeningSessionTracker
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _uiState = MutableStateFlow(PlaybackUiState())
    val uiState: StateFlow<PlaybackUiState> = _uiState.asStateFlow()

    private val _progressFlow = MutableStateFlow(PlaybackProgress())
    val progressFlow: StateFlow<PlaybackProgress> = _progressFlow.asStateFlow()

    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var mediaController: MediaController? = null
    private var progressJob: Job? = null
    private var sleepTimerJob: Job? = null

    private var activeQueue: MutableList<Song> = mutableListOf()
    private var currentSource: String = "LIBRARY"

    init {
        connectController()
        observeSettings()
    }

    private fun observeSettings() {
        scope.launch {
            settingsRepository.userSettings.collect { settings ->
                _uiState.update {
                    it.copy(
                        shuffleEnabled = settings.shuffleEnabled,
                        repeatMode = settings.repeatMode,
                        playbackSpeed = settings.playbackSpeed
                    )
                }
                mediaController?.let { controller ->
                    if (controller.shuffleModeEnabled != settings.shuffleEnabled) {
                        controller.shuffleModeEnabled = settings.shuffleEnabled
                    }
                    val targetRepeat = when (settings.repeatMode) {
                        RepeatModePref.OFF -> Player.REPEAT_MODE_OFF
                        RepeatModePref.ALL -> Player.REPEAT_MODE_ALL
                        RepeatModePref.ONE -> Player.REPEAT_MODE_ONE
                    }
                    if (controller.repeatMode != targetRepeat) {
                        controller.repeatMode = targetRepeat
                    }
                    if (controller.playbackParameters.speed != settings.playbackSpeed) {
                        controller.playbackParameters = PlaybackParameters(settings.playbackSpeed)
                    }
                }
            }
        }
    }

    private fun connectController() {
        val token = SessionToken(context, ComponentName(context, MusicPlaybackService::class.java))
        val future = MediaController.Builder(context, token).buildAsync()
        controllerFuture = future
        future.addListener(
            {
                runCatching {
                    val controller = future.get()
                    mediaController = controller
                    controller.addListener(playerListener)
                    scope.launch {
                        val settings = settingsRepository.getSettingsOnce()
                        controller.shuffleModeEnabled = settings.shuffleEnabled
                        controller.repeatMode = when (settings.repeatMode) {
                            RepeatModePref.OFF -> Player.REPEAT_MODE_OFF
                            RepeatModePref.ALL -> Player.REPEAT_MODE_ALL
                            RepeatModePref.ONE -> Player.REPEAT_MODE_ONE
                        }
                        controller.playbackParameters = PlaybackParameters(settings.playbackSpeed)
                    }
                    syncStateFromController(controller)
                    if (controller.isPlaying) {
                        startProgressLoop()
                    }
                }
            },
            ContextCompat.getMainExecutor(context)
        )
    }

    private val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            sessionTracker.onPlayingStateChanged(isPlaying)
            _uiState.update { it.copy(isPlaying = isPlaying) }
            if (isPlaying) {
                startProgressLoop()
            } else {
                stopProgressLoop()
                persistResumeSnapshot()
            }
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            val controller = mediaController ?: return
            val index = controller.currentMediaItemIndex
            val song = activeQueue.getOrNull(index)
            if (song != null) {
                when (reason) {
                    Player.MEDIA_ITEM_TRANSITION_REASON_REPEAT,
                    Player.MEDIA_ITEM_TRANSITION_REASON_AUTO -> {
                        sessionTracker.onTrackSelected(
                            song = song,
                            source = currentSource,
                            isPlayingNow = controller.isPlaying,
                            previousEndReason = ListeningSessionEntity.REASON_NATURAL_END,
                            forceNewSession = true
                        )
                    }

                    Player.MEDIA_ITEM_TRANSITION_REASON_SEEK -> {
                        val endReason = sessionTracker.consumePendingTransitionReason()
                            ?: ListeningSessionEntity.REASON_SKIPPED_NEXT
                        sessionTracker.onTrackSelected(
                            song = song,
                            source = currentSource,
                            isPlayingNow = controller.isPlaying,
                            previousEndReason = endReason,
                            forceNewSession = true
                        )
                    }

                    Player.MEDIA_ITEM_TRANSITION_REASON_PLAYLIST_CHANGED -> {
                        if (sessionTracker.activeSongId() != song.id) {
                            sessionTracker.onTrackSelected(
                                song = song,
                                source = currentSource,
                                isPlayingNow = controller.isPlaying,
                                previousEndReason = ListeningSessionEntity.REASON_QUEUE_CHANGED,
                                forceNewSession = false
                            )
                        }
                    }

                    else -> {
                        sessionTracker.onTrackSelected(
                            song = song,
                            source = currentSource,
                            isPlayingNow = controller.isPlaying,
                            previousEndReason = ListeningSessionEntity.REASON_UNKNOWN,
                            forceNewSession = false
                        )
                    }
                }
                prewarmNextArtwork(index)
            }
            syncStateFromController(controller)
            persistResumeSnapshot()
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            val controller = mediaController ?: return
            if (playbackState == Player.STATE_ENDED) {
                sessionTracker.onTrackEnded()
            }
            syncStateFromController(controller)
        }

        override fun onPlayerError(error: PlaybackException) {
            val current = _uiState.value.currentSong
            if (current != null) {
                scope.launch(Dispatchers.IO) {
                    musicRepository.markSongAvailability(current.id, false)
                }
            }
            _uiState.update {
                it.copy(
                    isPlaying = false,
                    errorMessage = "Unable to play audio file (${error.errorCodeName}). File may have moved."
                )
            }
        }
    }

    fun playSongs(songs: List<Song>, startIndex: Int = 0, source: String = "LIBRARY") {
        val playable = songs.filter { it.isAvailable }
        if (playable.isEmpty()) {
            _uiState.update { it.copy(errorMessage = "No available audio files in this selection.") }
            return
        }
        val targetSong = songs.getOrNull(startIndex)
        val safeStartIndex = if (targetSong != null && targetSong.isAvailable) {
            playable.indexOfFirst { it.id == targetSong.id }.coerceAtLeast(0)
        } else {
            0
        }

        activeQueue = playable.toMutableList()
        currentSource = source
        val mediaItems = playable.map { MediaItemMapper.toMediaItem(it) }

        val controller = mediaController
        if (controller == null) {
            connectController()
            _uiState.update { it.copy(errorMessage = "Starting audio engine, please tap again.") }
            return
        }

        val startSong = playable[safeStartIndex]
        sessionTracker.onQueueReplaced()
        sessionTracker.onTrackSelected(
            song = startSong,
            source = source,
            isPlayingNow = true,
            previousEndReason = ListeningSessionEntity.REASON_QUEUE_CHANGED,
            forceNewSession = true
        )

        controller.setMediaItems(mediaItems, safeStartIndex, 0L)
        controller.prepare()
        controller.play()

        prewarmArtworkForIndex(safeStartIndex)
        prewarmNextArtwork(safeStartIndex)
        persistResumeSnapshot(overrideIndex = safeStartIndex, overridePositionMs = 0L)

        _progressFlow.value = PlaybackProgress(positionMs = 0L, durationMs = startSong.durationMs)
        _uiState.update {
            it.copy(
                currentSong = startSong,
                queue = activeQueue.toList(),
                currentIndex = safeStartIndex,
                durationMs = startSong.durationMs,
                playbackSource = source,
                errorMessage = null
            )
        }
    }

    fun playNext(song: Song) {
        if (!song.isAvailable) return
        val controller = mediaController ?: return
        if (activeQueue.isEmpty()) {
            playSongs(listOf(song), 0, "QUEUE")
            return
        }
        val insertIndex = (controller.currentMediaItemIndex + 1).coerceAtMost(activeQueue.size)
        activeQueue.add(insertIndex, song)
        controller.addMediaItem(insertIndex, MediaItemMapper.toMediaItem(song))
        _uiState.update { it.copy(queue = activeQueue.toList()) }
        persistResumeSnapshot()
    }

    fun addToQueue(song: Song) {
        if (!song.isAvailable) return
        val controller = mediaController ?: return
        if (activeQueue.isEmpty()) {
            playSongs(listOf(song), 0, "QUEUE")
            return
        }
        activeQueue.add(song)
        controller.addMediaItem(MediaItemMapper.toMediaItem(song))
        _uiState.update { it.copy(queue = activeQueue.toList()) }
        persistResumeSnapshot()
    }

    fun jumpToQueueIndex(index: Int) {
        val controller = mediaController ?: return
        if (index !in activeQueue.indices) return
        val currentIdx = controller.currentMediaItemIndex
        if (index == currentIdx) {
            sessionTracker.onSeekAway()
        } else {
            val reason = if (index < currentIdx) {
                ListeningSessionEntity.REASON_SKIPPED_PREVIOUS
            } else {
                ListeningSessionEntity.REASON_SKIPPED_NEXT
            }
            sessionTracker.markPendingTransitionReason(reason)
        }
        controller.seekToDefaultPosition(index)
        controller.play()
    }

    fun removeFromQueue(index: Int) {
        val controller = mediaController ?: return
        if (index !in activeQueue.indices) return
        if (activeQueue.size == 1) {
            stopPlayback()
            return
        }
        activeQueue.removeAt(index)
        controller.removeMediaItem(index)
        syncStateFromController(controller)
        persistResumeSnapshot()
    }

    fun togglePlayPause() {
        val controller = mediaController ?: return
        if (controller.isPlaying) {
            controller.pause()
        } else {
            if (controller.playbackState == Player.STATE_IDLE && activeQueue.isNotEmpty()) {
                controller.prepare()
            }
            controller.play()
        }
    }

    fun seekTo(positionMs: Long) {
        val controller = mediaController ?: return
        val prevPos = controller.currentPosition.coerceAtLeast(0L)
        val clamped = positionMs.coerceAtLeast(0L)
        if (kotlin.math.abs(clamped - prevPos) >= 10_000L) {
            sessionTracker.onSeekAway()
        }
        controller.seekTo(clamped)
        _progressFlow.value = _progressFlow.value.copy(positionMs = clamped)
    }

    fun skipNext() {
        val controller = mediaController ?: return
        sessionTracker.markPendingTransitionReason(ListeningSessionEntity.REASON_SKIPPED_NEXT)
        if (controller.hasNextMediaItem()) {
            controller.seekToNextMediaItem()
        } else if (activeQueue.isNotEmpty()) {
            controller.seekToDefaultPosition(0)
        }
    }

    fun skipPrevious() {
        val controller = mediaController ?: return
        if (controller.currentPosition > 4000L || !controller.hasPreviousMediaItem()) {
            if (controller.currentPosition > 4000L) {
                sessionTracker.onSeekAway()
            }
            controller.seekTo(0L)
        } else {
            sessionTracker.markPendingTransitionReason(ListeningSessionEntity.REASON_SKIPPED_PREVIOUS)
            controller.seekToPreviousMediaItem()
        }
    }

    fun toggleShuffle() {
        scope.launch {
            settingsRepository.updateSettings { it.copy(shuffleEnabled = !it.shuffleEnabled) }
        }
    }

    fun cycleRepeatMode() {
        scope.launch {
            settingsRepository.updateSettings {
                val next = when (it.repeatMode) {
                    RepeatModePref.OFF -> RepeatModePref.ALL
                    RepeatModePref.ALL -> RepeatModePref.ONE
                    RepeatModePref.ONE -> RepeatModePref.OFF
                }
                it.copy(repeatMode = next)
            }
        }
    }

    fun setPlaybackSpeed(speed: Float) {
        scope.launch {
            settingsRepository.updateSettings { it.copy(playbackSpeed = speed.coerceIn(0.5f, 2.0f)) }
        }
    }

    fun startSleepTimer(minutes: Int) {
        sleepTimerJob?.cancel()
        if (minutes <= 0) {
            _uiState.update { it.copy(sleepTimerRemainingMs = null) }
            return
        }
        val endTime = System.currentTimeMillis() + minutes * 60_000L
        sleepTimerJob = scope.launch {
            while (true) {
                val remaining = endTime - System.currentTimeMillis()
                if (remaining <= 0L) {
                    mediaController?.pause()
                    _uiState.update { it.copy(sleepTimerRemainingMs = null) }
                    break
                }
                _uiState.update { it.copy(sleepTimerRemainingMs = remaining) }
                delay(1000L)
            }
        }
    }

    fun cancelSleepTimer() {
        sleepTimerJob?.cancel()
        _uiState.update { it.copy(sleepTimerRemainingMs = null) }
    }

    fun clearError() {
        _uiState.update { it.copy(errorMessage = null) }
    }

    fun stopPlayback() {
        sessionTracker.onStopPlayback()
        mediaController?.stop()
        mediaController?.clearMediaItems()
        activeQueue.clear()
        stopProgressLoop()
        scope.launch {
            settingsRepository.clearPlaybackResumeSnapshot()
        }
        _progressFlow.value = PlaybackProgress()
        _uiState.update {
            it.copy(
                currentSong = null,
                queue = emptyList(),
                currentIndex = -1,
                isPlaying = false,
                durationMs = 0L
            )
        }
    }

    fun refreshSongsInQueue(updatedSongs: List<Song>) {
        if (activeQueue.isEmpty()) return
        val byId = updatedSongs.associateBy { it.id }
        activeQueue = activeQueue.map { byId[it.id] ?: it }.toMutableList()
        val currentIdx = mediaController?.currentMediaItemIndex ?: _uiState.value.currentIndex
        _uiState.update {
            it.copy(
                queue = activeQueue.toList(),
                currentSong = activeQueue.getOrNull(currentIdx) ?: it.currentSong
            )
        }
    }

    private fun syncStateFromController(controller: MediaController) {
        val count = controller.mediaItemCount
        if (activeQueue.isEmpty() && count > 0) {
            val ids = (0 until count).mapNotNull { controller.getMediaItemAt(it).mediaId.toLongOrNull() }
            if (ids.isNotEmpty()) {
                scope.launch(Dispatchers.IO) {
                    val rebuilt = ids.mapNotNull { musicRepository.getSongWithRelationsById(it) }
                    if (rebuilt.isNotEmpty()) {
                        launch(Dispatchers.Main.immediate) {
                            if (activeQueue.isEmpty()) {
                                activeQueue = rebuilt.toMutableList()
                                syncStateFromController(controller)
                            }
                        }
                    }
                }
            }
        }
        val idx = controller.currentMediaItemIndex
        val current = activeQueue.getOrNull(idx)
        val dur = controller.duration.takeIf { it > 0L } ?: current?.durationMs ?: 0L
        _progressFlow.value = PlaybackProgress(
            positionMs = controller.currentPosition.coerceAtLeast(0L),
            durationMs = dur
        )
        _uiState.update {
            it.copy(
                currentSong = current,
                queue = activeQueue.toList(),
                currentIndex = idx,
                isPlaying = controller.isPlaying,
                durationMs = dur,
                playbackSource = currentSource
            )
        }
    }

    private fun persistResumeSnapshot(
        overrideIndex: Int? = null,
        overridePositionMs: Long? = null
    ) {
        if (activeQueue.isEmpty()) return
        val ids = activeQueue.map { it.id }
        val idx = (overrideIndex ?: mediaController?.currentMediaItemIndex ?: 0).coerceIn(0, ids.lastIndex)
        val pos = (overridePositionMs ?: mediaController?.currentPosition ?: 0L).coerceAtLeast(0L)
        val source = currentSource
        scope.launch {
            settingsRepository.savePlaybackResumeSnapshot(
                PlaybackResumeSnapshot(
                    songIds = ids,
                    currentIndex = idx,
                    positionMs = pos,
                    source = source
                )
            )
        }
    }

    private fun prewarmArtworkForIndex(index: Int) {
        val path = activeQueue.getOrNull(index)?.artworkPath ?: return
        scope.launch {
            NotificationArtworkHelper.loadNotificationArtworkBytes(context, path)
        }
    }

    private fun prewarmNextArtwork(currentIndex: Int) {
        val nextIndex = currentIndex + 1
        if (nextIndex in activeQueue.indices) {
            prewarmArtworkForIndex(nextIndex)
        }
    }

    private fun startProgressLoop() {
        progressJob?.cancel()
        progressJob = scope.launch {
            while (true) {
                val controller = mediaController
                if (controller != null && controller.isPlaying) {
                    val dur = controller.duration.takeIf { it > 0L }
                        ?: _uiState.value.currentSong?.durationMs
                        ?: 0L
                    _progressFlow.value = PlaybackProgress(
                        positionMs = controller.currentPosition.coerceAtLeast(0L),
                        durationMs = dur
                    )
                    if (dur > 0L && dur != _uiState.value.durationMs) {
                        _uiState.update { it.copy(durationMs = dur) }
                    }
                }
                delay(250L)
            }
        }
    }

    private fun stopProgressLoop() {
        progressJob?.cancel()
        progressJob = null
    }
}
