package com.example.playback

import android.content.ComponentName
import android.content.Context
import android.net.Uri
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.example.analytics.ListeningSessionTracker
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

data class PlaybackUiState(
    val currentSong: Song? = null,
    val queue: List<Song> = emptyList(),
    val currentIndex: Int = -1,
    val isPlaying: Boolean = false,
    val positionMs: Long = 0L,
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
                    controller.shuffleModeEnabled = settings.shuffleEnabled
                    controller.repeatMode = when (settings.repeatMode) {
                        RepeatModePref.OFF -> Player.REPEAT_MODE_OFF
                        RepeatModePref.ALL -> Player.REPEAT_MODE_ALL
                        RepeatModePref.ONE -> Player.REPEAT_MODE_ONE
                    }
                    controller.playbackParameters = PlaybackParameters(settings.playbackSpeed)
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
                }
            },
            ContextCompat.getMainExecutor(context)
        )
    }

    private val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            sessionTracker.onPlayingStateChanged(isPlaying)
            _uiState.update { it.copy(isPlaying = isPlaying) }
            if (isPlaying) startProgressLoop() else stopProgressLoop()
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            val controller = mediaController ?: return
            val index = controller.currentMediaItemIndex
            val song = activeQueue.getOrNull(index)
            if (song != null) {
                sessionTracker.onTrackSelected(song, currentSource, controller.isPlaying)
            }
            syncStateFromController(controller)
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
        val mediaItems = playable.map { it.toMediaItem() }

        val controller = mediaController
        if (controller == null) {
            connectController()
            _uiState.update { it.copy(errorMessage = "Starting audio engine, please tap again.") }
            return
        }

        val startSong = playable[safeStartIndex]
        sessionTracker.onTrackSelected(startSong, source, true)

        controller.setMediaItems(mediaItems, safeStartIndex, 0L)
        controller.prepare()
        controller.play()

        _uiState.update {
            it.copy(
                currentSong = startSong,
                queue = activeQueue.toList(),
                currentIndex = safeStartIndex,
                durationMs = startSong.durationMs,
                positionMs = 0L,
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
        controller.addMediaItem(insertIndex, song.toMediaItem())
        _uiState.update { it.copy(queue = activeQueue.toList()) }
    }

    fun addToQueue(song: Song) {
        if (!song.isAvailable) return
        val controller = mediaController ?: return
        if (activeQueue.isEmpty()) {
            playSongs(listOf(song), 0, "QUEUE")
            return
        }
        activeQueue.add(song)
        controller.addMediaItem(song.toMediaItem())
        _uiState.update { it.copy(queue = activeQueue.toList()) }
    }

    fun jumpToQueueIndex(index: Int) {
        val controller = mediaController ?: return
        if (index !in activeQueue.indices) return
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
        controller.seekTo(positionMs.coerceAtLeast(0L))
        _uiState.update { it.copy(positionMs = positionMs.coerceAtLeast(0L)) }
    }

    fun skipNext() {
        val controller = mediaController ?: return
        if (controller.hasNextMediaItem()) {
            controller.seekToNextMediaItem()
        } else if (activeQueue.isNotEmpty()) {
            controller.seekToDefaultPosition(0)
        }
    }

    fun skipPrevious() {
        val controller = mediaController ?: return
        if (controller.currentPosition > 4000L || !controller.hasPreviousMediaItem()) {
            controller.seekTo(0L)
        } else {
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
        _uiState.update {
            it.copy(
                currentSong = null,
                queue = emptyList(),
                currentIndex = -1,
                isPlaying = false,
                positionMs = 0L,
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
        val idx = controller.currentMediaItemIndex
        val current = activeQueue.getOrNull(idx)
        val dur = controller.duration.takeIf { it > 0L } ?: current?.durationMs ?: 0L
        _uiState.update {
            it.copy(
                currentSong = current,
                queue = activeQueue.toList(),
                currentIndex = idx,
                isPlaying = controller.isPlaying,
                positionMs = controller.currentPosition.coerceAtLeast(0L),
                durationMs = dur,
                playbackSource = currentSource
            )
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
                    _uiState.update {
                        it.copy(
                            positionMs = controller.currentPosition.coerceAtLeast(0L),
                            durationMs = dur
                        )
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

    private fun Song.toMediaItem(): MediaItem {
        val artUri = artworkPath?.let { path ->
            if (path.startsWith("content://")) Uri.parse(path) else Uri.parse("file://$path")
        }
        val metadata = MediaMetadata.Builder()
            .setTitle(title)
            .setArtist(artist)
            .setAlbumTitle(album)
            .setArtworkUri(artUri)
            .build()
        return MediaItem.Builder()
            .setMediaId(id.toString())
            .setUri(Uri.parse(audioUri))
            .setMediaMetadata(metadata)
            .build()
    }
}
