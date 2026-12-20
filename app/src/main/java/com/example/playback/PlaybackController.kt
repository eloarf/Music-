package com.example.playback

import android.content.ComponentName
import android.content.Context
import android.os.Bundle
import android.os.SystemClock
import androidx.compose.runtime.Immutable
import androidx.core.content.ContextCompat
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.Timeline
import androidx.media3.session.MediaController
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionToken
import com.example.analytics.ListeningSessionTracker
import com.example.data.database.dao.ListeningDao
import com.example.data.database.entity.ListeningSessionEntity
import com.example.data.database.entity.PlaybackBehaviorEventEntity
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
data class PlaybackSourceContext(
    val displayLabel: String = "LIBRARY",
    val sourceType: String = ListeningSessionEntity.SOURCE_LIBRARY,
    val sourcePlaylistId: Long? = null
) {
    companion object {
        fun fromLegacyLabel(label: String): PlaybackSourceContext {
            val inferred = ListeningSessionEntity.inferSourceType(label)
            return PlaybackSourceContext(
                displayLabel = label,
                sourceType = inferred,
                sourcePlaylistId = null
            )
        }
    }
}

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
    val orderedQueueIndices: List<Int> = emptyList(),
    val isPlaying: Boolean = false,
    val durationMs: Long = 0L,
    val shuffleEnabled: Boolean = false,
    val smartShuffleMode: SmartShuffleMode = SmartShuffleMode.BALANCED,
    val repeatMode: RepeatModePref = RepeatModePref.OFF,
    val playbackSpeed: Float = 1.0f,
    val sleepTimerRemainingMs: Long? = null,
    val playbackSource: String = "LIBRARY",
    val sourceContext: PlaybackSourceContext = PlaybackSourceContext(),
    val errorMessage: String? = null,
    val canUndoClearQueue: Boolean = false,
    val clearedQueueTrackCount: Int = 0
)

class PlaybackController(
    private val context: Context,
    private val musicRepository: MusicRepository,
    private val settingsRepository: SettingsRepository,
    private val sessionTracker: ListeningSessionTracker,
    private val listeningDao: ListeningDao? = null
) {
    private data class QueueEntry(
        val song: Song,
        val sourceContext: PlaybackSourceContext
    )

    internal object QueueOperations {
        fun computePlayNextInsertIndex(currentIndex: Int, queueSize: Int): Int =
            if (queueSize == 0) 0 else (currentIndex + 1).coerceIn(0, queueSize)

        fun resolveUndoRemovalIndex(
            songIds: List<Long>,
            currentIndex: Int,
            tokenIndex: Int?,
            expectedSongId: Long
        ): Int? = when {
            tokenIndex != null &&
                tokenIndex in songIds.indices &&
                songIds[tokenIndex] == expectedSongId &&
                tokenIndex != currentIndex -> tokenIndex
            else -> songIds.indices.lastOrNull {
                it != currentIndex && songIds[it] == expectedSongId
            }
        }

        fun <T> moveItem(items: MutableList<T>, fromIndex: Int, toIndex: Int): Boolean {
            if (fromIndex !in items.indices || toIndex !in items.indices || fromIndex == toIndex) return false
            val moved = items.removeAt(fromIndex)
            items.add(toIndex, moved)
            return true
        }

        fun <T> clearUpcoming(items: MutableList<T>, currentIndex: Int): IntRange? {
            val startRemove = currentIndex.coerceAtLeast(0) + 1
            if (startRemove >= items.size) return null
            val endExclusive = items.size
            items.subList(startRemove, endExclusive).clear()
            return startRemove until endExclusive
        }

        data class QueueClearPartition<T>(
            val beforeEntries: List<T>,
            val keptEntry: T,
            val afterEntries: List<T>,
            val removeAfterRange: IntRange?,
            val removeBeforeRange: IntRange?
        ) {
            val totalRemovedCount: Int get() = beforeEntries.size + afterEntries.size
        }

        fun <T> planClearKeepingCurrent(
            items: List<T>,
            currentIndex: Int
        ): QueueClearPartition<T>? {
            if (items.size <= 1 || currentIndex !in items.indices) return null
            val before = if (currentIndex > 0) items.subList(0, currentIndex).toList() else emptyList()
            val kept = items[currentIndex]
            val after = if (currentIndex + 1 < items.size) {
                items.subList(currentIndex + 1, items.size).toList()
            } else {
                emptyList()
            }
            val afterRange = if (after.isNotEmpty()) (currentIndex + 1 until items.size) else null
            val beforeRange = if (before.isNotEmpty()) (0 until currentIndex) else null
            return QueueClearPartition(
                beforeEntries = before,
                keptEntry = kept,
                afterEntries = after,
                removeAfterRange = afterRange,
                removeBeforeRange = beforeRange
            )
        }

        fun computeUpcomingIndicesDescending(
            orderedIndices: List<Int>,
            currentIndex: Int
        ): List<Int> {
            if (orderedIndices.isEmpty()) return emptyList()
            val curPos = orderedIndices.indexOf(currentIndex)
            if (curPos < 0 || curPos >= orderedIndices.lastIndex) return emptyList()
            return orderedIndices.subList(curPos + 1, orderedIndices.size)
                .filter { it != currentIndex }
                .distinct()
                .sortedDescending()
        }

        fun computeOrderedQueueIndices(
            timeline: Timeline?,
            queueSize: Int,
            shuffleEnabled: Boolean
        ): List<Int> {
            if (queueSize <= 0) return emptyList()
            if (!shuffleEnabled || timeline == null || timeline.isEmpty || timeline.windowCount != queueSize) {
                return (0 until queueSize).toList()
            }
            val result = ArrayList<Int>(queueSize)
            val seen = BooleanArray(queueSize)
            var cursor = timeline.getFirstWindowIndex(true)
            while (cursor != C.INDEX_UNSET && cursor in 0 until queueSize && !seen[cursor]) {
                seen[cursor] = true
                result += cursor
                cursor = timeline.getNextWindowIndex(cursor, Player.REPEAT_MODE_OFF, true)
            }
            for (idx in 0 until queueSize) {
                if (!seen[idx]) result += idx
            }
            return result
        }
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _uiState = MutableStateFlow(PlaybackUiState())
    val uiState: StateFlow<PlaybackUiState> = _uiState.asStateFlow()

    private val _progressFlow = MutableStateFlow(PlaybackProgress())
    val progressFlow: StateFlow<PlaybackProgress> = _progressFlow.asStateFlow()

    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var mediaController: MediaController? = null
    private var progressJob: Job? = null
    private var sleepTimerJob: Job? = null

    private var activeEntries: MutableList<QueueEntry> = mutableListOf()
    private var currentSourceContext: PlaybackSourceContext = PlaybackSourceContext()
    @Volatile private var suppressSettingsMirrorUntilElapsed: Long = 0L

    private data class ClearQueueUndoSnapshot(
        val beforeEntries: List<QueueEntry>,
        val keptSongId: Long,
        val afterEntries: List<QueueEntry>
    )

    private var clearQueueUndoSnapshot: ClearQueueUndoSnapshot? = null

    private fun invalidateClearQueueUndo() {
        clearQueueUndoSnapshot = null
        if (_uiState.value.canUndoClearQueue || _uiState.value.clearedQueueTrackCount != 0) {
            _uiState.update { it.copy(canUndoClearQueue = false, clearedQueueTrackCount = 0) }
        }
    }
    @Volatile private var cachedSessions: List<ListeningSessionEntity> = emptyList()

    init {
        connectController()
        observeSettings()
        observeRecentSessions()
    }

    private fun observeRecentSessions() {
        val dao = listeningDao ?: return
        scope.launch(Dispatchers.IO) {
            dao.observeRecentSessions(1500).collect { sessions ->
                cachedSessions = sessions
            }
        }
    }

    private fun repeatPrefToPlayerMode(pref: RepeatModePref): Int = when (pref) {
        RepeatModePref.OFF -> Player.REPEAT_MODE_OFF
        RepeatModePref.ALL -> Player.REPEAT_MODE_ALL
        RepeatModePref.ONE -> Player.REPEAT_MODE_ONE
    }

    private fun playerRepeatToPref(mode: Int): RepeatModePref = when (mode) {
        Player.REPEAT_MODE_ALL -> RepeatModePref.ALL
        Player.REPEAT_MODE_ONE -> RepeatModePref.ONE
        else -> RepeatModePref.OFF
    }

    private fun repeatPrefToSessionString(pref: RepeatModePref): String = when (pref) {
        RepeatModePref.OFF -> ListeningSessionEntity.REPEAT_OFF
        RepeatModePref.ALL -> ListeningSessionEntity.REPEAT_ALL
        RepeatModePref.ONE -> ListeningSessionEntity.REPEAT_ONE
    }

    private fun observeSettings() {
        scope.launch {
            settingsRepository.userSettings.collect { settings ->
                if (SystemClock.elapsedRealtime() < suppressSettingsMirrorUntilElapsed) {
                    return@collect
                }
                val targetRepeat = repeatPrefToPlayerMode(settings.repeatMode)
                sessionTracker.updatePlaybackMode(
                    shuffleEnabled = settings.shuffleEnabled,
                    repeatMode = repeatPrefToSessionString(settings.repeatMode),
                    playbackSpeed = settings.playbackSpeed
                )
                val controller = mediaController
                val ordered = QueueOperations.computeOrderedQueueIndices(
                    timeline = controller?.currentTimeline,
                    queueSize = activeEntries.size,
                    shuffleEnabled = settings.shuffleEnabled
                )
                _uiState.update {
                    it.copy(
                        shuffleEnabled = settings.shuffleEnabled,
                        smartShuffleMode = settings.smartShuffleMode,
                        repeatMode = settings.repeatMode,
                        playbackSpeed = settings.playbackSpeed,
                        orderedQueueIndices = ordered
                    )
                }
                controller?.let { mc ->
                    if (mc.shuffleModeEnabled != settings.shuffleEnabled) {
                        mc.shuffleModeEnabled = settings.shuffleEnabled
                    }
                    if (mc.repeatMode != targetRepeat) {
                        mc.repeatMode = targetRepeat
                    }
                    if (mc.playbackParameters.speed != settings.playbackSpeed) {
                        mc.playbackParameters = PlaybackParameters(settings.playbackSpeed)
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
                        controller.repeatMode = repeatPrefToPlayerMode(settings.repeatMode)
                        controller.playbackParameters = PlaybackParameters(settings.playbackSpeed)
                        sessionTracker.updatePlaybackMode(
                            shuffleEnabled = settings.shuffleEnabled,
                            repeatMode = repeatPrefToSessionString(settings.repeatMode),
                            playbackSpeed = settings.playbackSpeed
                        )
                        _uiState.update { it.copy(smartShuffleMode = settings.smartShuffleMode) }
                        syncStateFromController(controller)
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
            mediaController?.currentPosition?.takeIf { it >= 0L }?.let { pos ->
                sessionTracker.onPositionUpdated(pos)
            }
            sessionTracker.onPlayingStateChanged(isPlaying)
            _uiState.update { it.copy(isPlaying = isPlaying) }
            val current = _uiState.value.currentSong
            com.example.widget.PlaybackWidgetProvider.updateAllWidgets(
                context = context,
                title = current?.title,
                artist = current?.artist,
                album = current?.album,
                isPlaying = isPlaying
            )
            if (isPlaying) {
                startProgressLoop()
            } else {
                stopProgressLoop()
                persistResumeSnapshot()
            }
        }

        override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
            sessionTracker.updatePlaybackMode(shuffleEnabled = shuffleModeEnabled)
            mediaController?.let { controller ->
                syncStateFromController(controller)
                prewarmNextArtwork(controller.currentMediaItemIndex)
            } ?: _uiState.update { it.copy(shuffleEnabled = shuffleModeEnabled) }
        }

        override fun onRepeatModeChanged(repeatMode: Int) {
            val pref = playerRepeatToPref(repeatMode)
            sessionTracker.updatePlaybackMode(repeatMode = repeatPrefToSessionString(pref))
            mediaController?.let { syncStateFromController(it) }
                ?: _uiState.update { it.copy(repeatMode = pref) }
        }

        override fun onPlaybackParametersChanged(playbackParameters: PlaybackParameters) {
            sessionTracker.updatePlaybackMode(playbackSpeed = playbackParameters.speed)
            _uiState.update { it.copy(playbackSpeed = playbackParameters.speed) }
        }

        override fun onTimelineChanged(timeline: Timeline, reason: Int) {
            mediaController?.let { controller ->
                val ordered = QueueOperations.computeOrderedQueueIndices(
                    timeline = timeline,
                    queueSize = activeEntries.size,
                    shuffleEnabled = controller.shuffleModeEnabled
                )
                _uiState.update { it.copy(orderedQueueIndices = ordered) }
                prewarmNextArtwork(controller.currentMediaItemIndex)
            }
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            val controller = mediaController ?: return
            val index = controller.currentMediaItemIndex
            val entry = activeEntries.getOrNull(index)
            if (entry != null) {
                currentSourceContext = entry.sourceContext
                val song = entry.song
                val ctx = entry.sourceContext
                when (reason) {
                    Player.MEDIA_ITEM_TRANSITION_REASON_REPEAT -> {
                        sessionTracker.onTrackSelected(
                            song = song,
                            source = ctx.displayLabel,
                            isPlayingNow = controller.isPlaying,
                            previousEndReason = ListeningSessionEntity.REASON_NATURAL_END,
                            forceNewSession = true,
                            sourceType = ctx.sourceType,
                            sourcePlaylistId = ctx.sourcePlaylistId,
                            isReplayedOverride = true
                        )
                    }

                    Player.MEDIA_ITEM_TRANSITION_REASON_AUTO -> {
                        sessionTracker.onTrackSelected(
                            song = song,
                            source = ctx.displayLabel,
                            isPlayingNow = controller.isPlaying,
                            previousEndReason = ListeningSessionEntity.REASON_NATURAL_END,
                            forceNewSession = true,
                            sourceType = ctx.sourceType,
                            sourcePlaylistId = ctx.sourcePlaylistId
                        )
                    }

                    Player.MEDIA_ITEM_TRANSITION_REASON_SEEK -> {
                        val endReason = sessionTracker.consumePendingTransitionReason()
                            ?: ListeningSessionEntity.REASON_SKIPPED_NEXT
                        sessionTracker.onTrackSelected(
                            song = song,
                            source = ctx.displayLabel,
                            isPlayingNow = controller.isPlaying,
                            previousEndReason = endReason,
                            forceNewSession = true,
                            sourceType = ctx.sourceType,
                            sourcePlaylistId = ctx.sourcePlaylistId
                        )
                    }

                    Player.MEDIA_ITEM_TRANSITION_REASON_PLAYLIST_CHANGED -> {
                        if (sessionTracker.activeSongId() != song.id) {
                            sessionTracker.onTrackSelected(
                                song = song,
                                source = ctx.displayLabel,
                                isPlayingNow = controller.isPlaying,
                                previousEndReason = ListeningSessionEntity.REASON_QUEUE_CHANGED,
                                forceNewSession = false,
                                sourceType = ctx.sourceType,
                                sourcePlaylistId = ctx.sourcePlaylistId
                            )
                        }
                    }

                    else -> {
                        sessionTracker.onTrackSelected(
                            song = song,
                            source = ctx.displayLabel,
                            isPlayingNow = controller.isPlaying,
                            previousEndReason = ListeningSessionEntity.REASON_UNKNOWN,
                            forceNewSession = false,
                            sourceType = ctx.sourceType,
                            sourcePlaylistId = ctx.sourcePlaylistId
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

    fun playPlaylist(
        songs: List<Song>,
        startIndex: Int = 0,
        playlistId: Long,
        playlistName: String
    ) {
        val label = "PLAYLIST:$playlistName"
        playSongs(
            songs = songs,
            startIndex = startIndex,
            source = label,
            sourceContext = PlaybackSourceContext(
                displayLabel = label,
                sourceType = ListeningSessionEntity.SOURCE_PLAYLIST,
                sourcePlaylistId = playlistId
            )
        )
    }

    fun playPlaylistShuffled(
        songs: List<Song>,
        playlistId: Long,
        playlistName: String
    ) {
        val label = "PLAYLIST:$playlistName"
        playShuffled(
            songs = songs,
            source = label,
            sourceContext = PlaybackSourceContext(
                displayLabel = label,
                sourceType = ListeningSessionEntity.SOURCE_PLAYLIST,
                sourcePlaylistId = playlistId
            )
        )
    }

    fun playShuffled(
        songs: List<Song>,
        source: String = "LIBRARY",
        sourceContext: PlaybackSourceContext? = null,
        modeOverride: SmartShuffleMode? = null
    ) {
        val playable = songs.filter { it.isAvailable }
        if (playable.isEmpty()) {
            _uiState.update { it.copy(errorMessage = "No available audio files in this selection.") }
            return
        }
        val activeMode = modeOverride ?: _uiState.value.smartShuffleMode
        if (modeOverride != null) {
            scope.launch {
                settingsRepository.updateSettings { it.copy(smartShuffleMode = modeOverride) }
            }
        }
        suppressSettingsMirrorUntilElapsed = SystemClock.elapsedRealtime() + 800L
        val resolvedCtx = sourceContext ?: PlaybackSourceContext.fromLegacyLabel(source)
        val smartIndices = SmartShuffleEngine.buildSmartIndexOrder(
            songs = playable,
            mode = activeMode,
            seedIndex = null,
            anchorSeedFirst = false,
            sessions = cachedSessions
        )
        val startIdx = smartIndices.firstOrNull()?.takeIf { it in playable.indices } ?: 0

        sessionTracker.updatePlaybackMode(shuffleEnabled = true)
        sessionTracker.recordBehaviorEvent(
            eventType = PlaybackBehaviorEventEntity.EVENT_SHUFFLE_TOGGLE,
            songId = null,
            sourceType = resolvedCtx.sourceType,
            detail = "SMART_SHUFFLE_${activeMode.name}"
        )
        mediaController?.let { controller ->
            if (!controller.shuffleModeEnabled) {
                controller.shuffleModeEnabled = true
            }
        }
        _uiState.update { it.copy(shuffleEnabled = true, smartShuffleMode = activeMode) }
        scope.launch {
            settingsRepository.updateSettings { it.copy(shuffleEnabled = true) }
        }
        playSongs(
            songs = playable,
            startIndex = startIdx,
            source = resolvedCtx.displayLabel,
            sourceContext = resolvedCtx
        )
        dispatchCustomShuffleOrder(smartIndices, enableShuffle = true)
    }

    fun setSmartShuffleMode(mode: SmartShuffleMode, applyToCurrentQueueIfShuffled: Boolean = true) {
        invalidateClearQueueUndo()
        suppressSettingsMirrorUntilElapsed = SystemClock.elapsedRealtime() + 800L
        _uiState.update { it.copy(smartShuffleMode = mode) }
        sessionTracker.recordBehaviorEvent(
            eventType = PlaybackBehaviorEventEntity.EVENT_SHUFFLE_TOGGLE,
            songId = _uiState.value.currentSong?.id,
            sourceType = currentSourceContext.sourceType,
            detail = "SMART_MODE_${mode.name}"
        )
        scope.launch {
            settingsRepository.updateSettings { it.copy(smartShuffleMode = mode) }
        }
        if (applyToCurrentQueueIfShuffled && _uiState.value.shuffleEnabled && activeEntries.size > 1) {
            val currentIdx = mediaController?.currentMediaItemIndex?.takeIf { it in activeEntries.indices }
                ?: _uiState.value.currentIndex.takeIf { it in activeEntries.indices }
                ?: 0
            val smartIndices = SmartShuffleEngine.buildSmartIndexOrder(
                songs = activeEntries.map { it.song },
                mode = mode,
                seedIndex = currentIdx,
                anchorSeedFirst = true,
                sessions = cachedSessions
            )
            dispatchCustomShuffleOrder(smartIndices, enableShuffle = true)
        }
    }

    private fun dispatchCustomShuffleOrder(indices: IntArray, enableShuffle: Boolean) {
        val controller = mediaController ?: return
        if (indices.isEmpty() || indices.size != controller.mediaItemCount) return
        val args = Bundle().apply {
            putIntArray(MusicPlaybackService.EXTRA_SHUFFLE_INDICES, indices)
            putBoolean(MusicPlaybackService.EXTRA_ENABLE_SHUFFLE, enableShuffle)
        }
        controller.sendCustomCommand(
            SessionCommand(MusicPlaybackService.CUSTOM_COMMAND_SET_SHUFFLE_ORDER, Bundle.EMPTY),
            args
        )
    }

    fun playSongs(
        songs: List<Song>,
        startIndex: Int = 0,
        source: String = "LIBRARY",
        sourceContext: PlaybackSourceContext? = null,
        startPositionMs: Long = 0L
    ) {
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

        val resolvedCtx = (sourceContext ?: PlaybackSourceContext.fromLegacyLabel(source)).let { ctx ->
            if (ctx.sourceType == ListeningSessionEntity.SOURCE_PLAYLIST && ctx.sourcePlaylistId == null) {
                ctx.copy(sourceType = ListeningSessionEntity.SOURCE_PLAYLIST, sourcePlaylistId = null)
            } else {
                ctx
            }
        }

        invalidateClearQueueUndo()
        activeEntries = playable.map { QueueEntry(it, resolvedCtx) }.toMutableList()
        currentSourceContext = resolvedCtx
        val mediaItems = playable.map { MediaItemMapper.toMediaItem(it) }

        val controller = mediaController
        if (controller == null) {
            connectController()
            _uiState.update { it.copy(errorMessage = "Starting audio engine, please tap again.") }
            return
        }

        val startSong = playable[safeStartIndex]
        val clampedStartPos = startPositionMs.coerceIn(0L, startSong.durationMs.coerceAtLeast(0L))
        sessionTracker.onQueueReplaced()
        sessionTracker.onTrackSelected(
            song = startSong,
            source = resolvedCtx.displayLabel,
            isPlayingNow = true,
            previousEndReason = ListeningSessionEntity.REASON_QUEUE_CHANGED,
            forceNewSession = true,
            sourceType = resolvedCtx.sourceType,
            sourcePlaylistId = resolvedCtx.sourcePlaylistId
        )

        controller.volume = 1.0f
        controller.setMediaItems(mediaItems, safeStartIndex, clampedStartPos)
        controller.prepare()
        controller.play()

        prewarmArtworkForIndex(safeStartIndex)
        prewarmNextArtwork(safeStartIndex)
        persistResumeSnapshot(overrideIndex = safeStartIndex, overridePositionMs = clampedStartPos)

        _progressFlow.value = PlaybackProgress(positionMs = clampedStartPos, durationMs = startSong.durationMs)
        _uiState.update {
            it.copy(
                currentSong = startSong,
                queue = activeEntries.map { entry -> entry.song },
                currentIndex = safeStartIndex,
                durationMs = startSong.durationMs,
                playbackSource = resolvedCtx.displayLabel,
                sourceContext = resolvedCtx,
                errorMessage = null
            )
        }
        com.example.widget.PlaybackWidgetProvider.updateAllWidgets(
            context = context,
            title = startSong.title,
            artist = startSong.artist,
            album = startSong.album,
            isPlaying = true
        )
    }

    fun loadSavedQueue(songs: List<Song>, startIndex: Int, name: String) {
        val label = "SAVED:$name"
        playSongs(
            songs = songs,
            startIndex = startIndex,
            source = label,
            sourceContext = PlaybackSourceContext(
                displayLabel = label,
                sourceType = ListeningSessionEntity.SOURCE_QUEUE,
                sourcePlaylistId = null
            )
        )
    }

    fun resumeFromSnapshot(snapshot: PlaybackResumeSnapshot) {
        if (snapshot.songIds.isEmpty()) return
        scope.launch(Dispatchers.IO) {
            val loaded = snapshot.songIds.mapNotNull { musicRepository.getSongWithRelationsById(it) }
                .filter { it.isAvailable }
            if (loaded.isEmpty()) return@launch
            val ctx = PlaybackSourceContext(
                displayLabel = snapshot.source.ifBlank { "HOME_CONTINUE" },
                sourceType = snapshot.sourceType.ifBlank { ListeningSessionEntity.inferSourceType(snapshot.source) },
                sourcePlaylistId = if (snapshot.sourceType == ListeningSessionEntity.SOURCE_PLAYLIST) snapshot.sourcePlaylistId else null
            )
            val targetId = snapshot.songIds.getOrNull(snapshot.currentIndex)
            val resolvedIndex = targetId?.let { tid -> loaded.indexOfFirst { it.id == tid } }
                ?.takeIf { it >= 0 }
                ?: snapshot.currentIndex.coerceIn(0, loaded.lastIndex)
            launch(Dispatchers.Main.immediate) {
                playSongs(
                    songs = loaded,
                    startIndex = resolvedIndex,
                    source = ctx.displayLabel,
                    sourceContext = ctx,
                    startPositionMs = snapshot.positionMs
                )
            }
        }
    }

    fun playNext(song: Song) {
        playNextWithToken(song)
    }

    fun playNextWithToken(song: Song): Int? {
        if (!song.isAvailable) return null
        val controller = mediaController ?: return null
        invalidateClearQueueUndo()
        if (activeEntries.isEmpty()) {
            val queueCtx = PlaybackSourceContext("QUEUE", ListeningSessionEntity.SOURCE_QUEUE, null)
            playSongs(listOf(song), 0, queueCtx.displayLabel, queueCtx)
            return 0
        }
        val insertIndex = QueueOperations.computePlayNextInsertIndex(
            currentIndex = controller.currentMediaItemIndex,
            queueSize = activeEntries.size
        )
        val entry = QueueEntry(
            song = song,
            sourceContext = PlaybackSourceContext("QUEUE", ListeningSessionEntity.SOURCE_QUEUE, null)
        )
        activeEntries.add(insertIndex, entry)
        controller.addMediaItem(insertIndex, MediaItemMapper.toMediaItem(song))
        sessionTracker.recordBehaviorEvent(
            eventType = PlaybackBehaviorEventEntity.EVENT_PLAY_NEXT,
            songId = song.id,
            sourceType = currentSourceContext.sourceType
        )
        syncStateFromController(controller)
        persistResumeSnapshot()
        return insertIndex
    }

    fun addToQueue(song: Song) {
        addToQueueWithToken(song)
    }

    fun addToQueueWithToken(song: Song): Int? {
        if (!song.isAvailable) return null
        val controller = mediaController ?: return null
        invalidateClearQueueUndo()
        if (activeEntries.isEmpty()) {
            val queueCtx = PlaybackSourceContext("QUEUE", ListeningSessionEntity.SOURCE_QUEUE, null)
            playSongs(listOf(song), 0, queueCtx.displayLabel, queueCtx)
            return 0
        }
        val insertIndex = activeEntries.size
        val entry = QueueEntry(
            song = song,
            sourceContext = PlaybackSourceContext("QUEUE", ListeningSessionEntity.SOURCE_QUEUE, null)
        )
        activeEntries.add(entry)
        controller.addMediaItem(MediaItemMapper.toMediaItem(song))
        sessionTracker.recordBehaviorEvent(
            eventType = PlaybackBehaviorEventEntity.EVENT_ADD_TO_QUEUE,
            songId = song.id,
            sourceType = currentSourceContext.sourceType
        )
        syncStateFromController(controller)
        persistResumeSnapshot()
        return insertIndex
    }

    fun addSongsToQueue(songs: List<Song>) {
        val available = songs.filter { it.isAvailable }
        if (available.isEmpty()) return
        val controller = mediaController ?: return
        invalidateClearQueueUndo()
        val queueCtx = PlaybackSourceContext("QUEUE", ListeningSessionEntity.SOURCE_QUEUE, null)
        if (activeEntries.isEmpty()) {
            playSongs(available, 0, queueCtx.displayLabel, queueCtx)
            return
        }
        available.forEach { song ->
            activeEntries.add(QueueEntry(song, queueCtx))
        }
        controller.addMediaItems(available.map { MediaItemMapper.toMediaItem(it) })
        sessionTracker.recordBehaviorEvent(
            eventType = PlaybackBehaviorEventEntity.EVENT_ADD_TO_QUEUE,
            songId = available.firstOrNull()?.id,
            sourceType = currentSourceContext.sourceType,
            detail = "BATCH_${available.size}"
        )
        syncStateFromController(controller)
        persistResumeSnapshot()
    }

    fun removeQueueItemAtToken(tokenIndex: Int?, expectedSongId: Long): Boolean {
        val controller = mediaController ?: return false
        val idxToRemove = QueueOperations.resolveUndoRemovalIndex(
            songIds = activeEntries.map { it.song.id },
            currentIndex = controller.currentMediaItemIndex,
            tokenIndex = tokenIndex,
            expectedSongId = expectedSongId
        ) ?: return false
        removeFromQueue(idxToRemove)
        return true
    }

    fun moveQueueItem(fromIndex: Int, toIndex: Int) {
        val controller = mediaController ?: return
        if (!QueueOperations.moveItem(activeEntries, fromIndex, toIndex)) return
        invalidateClearQueueUndo()
        controller.moveMediaItem(fromIndex, toIndex)
        syncStateFromController(controller)
        persistResumeSnapshot()
    }

    /**
     * Clears every track from the queue except the currently playing (or paused active) song.
     * Preserves current playback state, playback position, active listening session, saved queues,
     * library items, and playlists, while keeping an instant Undo snapshot until the queue changes again.
     */
    fun clearQueueKeepingCurrent(): Boolean {
        val controller = mediaController ?: return false
        val curIdx = controller.currentMediaItemIndex
        val partition = QueueOperations.planClearKeepingCurrent(activeEntries, curIdx) ?: return false

        clearQueueUndoSnapshot = ClearQueueUndoSnapshot(
            beforeEntries = partition.beforeEntries,
            keptSongId = partition.keptEntry.song.id,
            afterEntries = partition.afterEntries
        )

        activeEntries = mutableListOf(partition.keptEntry)
        partition.removeAfterRange?.let { range ->
            controller.removeMediaItems(range.first, range.last + 1)
        }
        partition.removeBeforeRange?.let { range ->
            controller.removeMediaItems(range.first, range.last + 1)
        }

        syncStateFromController(controller)
        _uiState.update {
            it.copy(
                canUndoClearQueue = true,
                clearedQueueTrackCount = partition.totalRemovedCount
            )
        }
        persistResumeSnapshot()
        return true
    }

    fun undoClearQueue(): Boolean {
        val controller = mediaController ?: return false
        val snapshot = clearQueueUndoSnapshot ?: return false
        if (activeEntries.size != 1 || activeEntries.firstOrNull()?.song?.id != snapshot.keptSongId) {
            invalidateClearQueueUndo()
            return false
        }
        clearQueueUndoSnapshot = null

        if (snapshot.beforeEntries.isNotEmpty()) {
            activeEntries.addAll(0, snapshot.beforeEntries)
            controller.addMediaItems(0, snapshot.beforeEntries.map { MediaItemMapper.toMediaItem(it.song) })
        }
        if (snapshot.afterEntries.isNotEmpty()) {
            val appendIndex = activeEntries.size
            activeEntries.addAll(snapshot.afterEntries)
            controller.addMediaItems(appendIndex, snapshot.afterEntries.map { MediaItemMapper.toMediaItem(it.song) })
        }

        syncStateFromController(controller)
        _uiState.update { it.copy(canUndoClearQueue = false, clearedQueueTrackCount = 0) }
        persistResumeSnapshot()
        return true
    }

    fun clearUpcomingQueue() {
        clearQueueKeepingCurrent()
    }

    fun jumpToQueueIndex(index: Int) {
        val controller = mediaController ?: return
        if (index !in activeEntries.indices) return
        val currentIdx = controller.currentMediaItemIndex
        if (index == currentIdx) {
            val entry = activeEntries.getOrNull(index)
            val ctx = entry?.sourceContext ?: currentSourceContext
            sessionTracker.onExplicitTrackRestart(
                isPlayingNow = true,
                song = entry?.song,
                source = ctx.displayLabel,
                sourceType = ctx.sourceType,
                sourcePlaylistId = ctx.sourcePlaylistId,
                currentPositionMs = controller.currentPosition.coerceAtLeast(0L)
            )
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
        if (index !in activeEntries.indices) return
        invalidateClearQueueUndo()
        if (activeEntries.size == 1) {
            stopPlayback()
            return
        }
        activeEntries.removeAt(index)
        controller.removeMediaItem(index)
        syncStateFromController(controller)
        persistResumeSnapshot()
    }

    fun togglePlayPause() {
        val controller = mediaController ?: return
        if (controller.isPlaying) {
            controller.pause()
        } else {
            controller.volume = 1.0f
            if (controller.playbackState == Player.STATE_ENDED && activeEntries.isNotEmpty()) {
                val entry = activeEntries.getOrNull(controller.currentMediaItemIndex)
                val ctx = entry?.sourceContext ?: currentSourceContext
                sessionTracker.onExplicitTrackRestart(
                    isPlayingNow = true,
                    song = entry?.song ?: _uiState.value.currentSong,
                    source = ctx.displayLabel,
                    sourceType = ctx.sourceType,
                    sourcePlaylistId = ctx.sourcePlaylistId,
                    currentPositionMs = 0L
                )
                controller.seekTo(0L)
            } else if (controller.playbackState == Player.STATE_IDLE && activeEntries.isNotEmpty()) {
                controller.prepare()
            }
            controller.play()
        }
    }

    fun seekTo(positionMs: Long) {
        val controller = mediaController ?: return
        val prevPos = controller.currentPosition.coerceAtLeast(0L)
        val clamped = positionMs.coerceAtLeast(0L)
        val delta = clamped - prevPos
        val entry = activeEntries.getOrNull(controller.currentMediaItemIndex)
        val ctx = entry?.sourceContext ?: currentSourceContext
        sessionTracker.onSeekWithinTrack(
            deltaMs = delta,
            targetPositionMs = clamped,
            isPlayingNow = controller.isPlaying,
            song = entry?.song ?: _uiState.value.currentSong,
            source = ctx.displayLabel,
            sourceType = ctx.sourceType,
            sourcePlaylistId = ctx.sourcePlaylistId,
            fromUiController = true
        )
        controller.seekTo(clamped)
        _progressFlow.value = _progressFlow.value.copy(positionMs = clamped)
    }

    fun skipNext() {
        val controller = mediaController ?: return
        sessionTracker.markPendingTransitionReason(ListeningSessionEntity.REASON_SKIPPED_NEXT)
        if (controller.hasNextMediaItem()) {
            controller.seekToNextMediaItem()
        } else if (activeEntries.isNotEmpty()) {
            val firstWindow = controller.currentTimeline.takeIf { !it.isEmpty }
                ?.getFirstWindowIndex(controller.shuffleModeEnabled)
                ?.takeIf { it != C.INDEX_UNSET } ?: 0
            controller.seekToDefaultPosition(firstWindow)
        }
        if (controller.playbackState == Player.STATE_ENDED || controller.playbackState == Player.STATE_IDLE) {
            controller.prepare()
            controller.play()
        }
    }

    fun skipPrevious() {
        val controller = mediaController ?: return
        val currentPos = controller.currentPosition.coerceAtLeast(0L)
        if (currentPos > 4000L) {
            val entry = activeEntries.getOrNull(controller.currentMediaItemIndex)
            val ctx = entry?.sourceContext ?: currentSourceContext
            sessionTracker.onExplicitTrackRestart(
                isPlayingNow = controller.isPlaying,
                song = entry?.song ?: _uiState.value.currentSong,
                source = ctx.displayLabel,
                sourceType = ctx.sourceType,
                sourcePlaylistId = ctx.sourcePlaylistId,
                currentPositionMs = currentPos,
                fromUiController = true
            )
            controller.seekTo(0L)
        } else if (controller.hasPreviousMediaItem()) {
            sessionTracker.markPendingTransitionReason(ListeningSessionEntity.REASON_SKIPPED_PREVIOUS)
            controller.seekToPreviousMediaItem()
        } else if (activeEntries.isNotEmpty() && controller.repeatMode == Player.REPEAT_MODE_ALL) {
            sessionTracker.markPendingTransitionReason(ListeningSessionEntity.REASON_SKIPPED_PREVIOUS)
            val lastWindow = controller.currentTimeline.takeIf { !it.isEmpty }
                ?.getLastWindowIndex(controller.shuffleModeEnabled)
                ?.takeIf { it != C.INDEX_UNSET } ?: activeEntries.lastIndex
            controller.seekToDefaultPosition(lastWindow)
        } else {
            val entry = activeEntries.getOrNull(controller.currentMediaItemIndex)
            val ctx = entry?.sourceContext ?: currentSourceContext
            sessionTracker.onExplicitTrackRestart(
                isPlayingNow = controller.isPlaying,
                song = entry?.song ?: _uiState.value.currentSong,
                source = ctx.displayLabel,
                sourceType = ctx.sourceType,
                sourcePlaylistId = ctx.sourcePlaylistId,
                currentPositionMs = currentPos,
                fromUiController = true
            )
            controller.seekTo(0L)
        }
        if (controller.playbackState == Player.STATE_ENDED || controller.playbackState == Player.STATE_IDLE) {
            controller.prepare()
            controller.play()
        }
    }

    fun toggleShuffle() {
        invalidateClearQueueUndo()
        suppressSettingsMirrorUntilElapsed = SystemClock.elapsedRealtime() + 800L
        val nextShuffle = !_uiState.value.shuffleEnabled
        val mode = _uiState.value.smartShuffleMode
        val controller = mediaController
        if (nextShuffle && activeEntries.size > 1) {
            val currentIdx = controller?.currentMediaItemIndex?.takeIf { it in activeEntries.indices }
                ?: _uiState.value.currentIndex.takeIf { it in activeEntries.indices }
                ?: 0
            val smartIndices = SmartShuffleEngine.buildSmartIndexOrder(
                songs = activeEntries.map { it.song },
                mode = mode,
                seedIndex = currentIdx,
                anchorSeedFirst = true,
                sessions = cachedSessions
            )
            dispatchCustomShuffleOrder(smartIndices, enableShuffle = true)
            controller?.shuffleModeEnabled = true
        } else if (controller != null) {
            controller.shuffleModeEnabled = nextShuffle
        }
        sessionTracker.updatePlaybackMode(shuffleEnabled = nextShuffle)
        sessionTracker.recordBehaviorEvent(
            eventType = PlaybackBehaviorEventEntity.EVENT_SHUFFLE_TOGGLE,
            songId = _uiState.value.currentSong?.id,
            sourceType = currentSourceContext.sourceType,
            detail = if (nextShuffle) "ON_${mode.name}" else "OFF"
        )
        val ordered = QueueOperations.computeOrderedQueueIndices(
            timeline = controller?.currentTimeline,
            queueSize = activeEntries.size,
            shuffleEnabled = nextShuffle
        )
        _uiState.update {
            it.copy(
                shuffleEnabled = nextShuffle,
                orderedQueueIndices = ordered
            )
        }
        scope.launch {
            settingsRepository.updateSettings { it.copy(shuffleEnabled = nextShuffle) }
        }
    }

    fun cycleRepeatMode() {
        suppressSettingsMirrorUntilElapsed = SystemClock.elapsedRealtime() + 800L
        val nextPref = when (_uiState.value.repeatMode) {
            RepeatModePref.OFF -> RepeatModePref.ALL
            RepeatModePref.ALL -> RepeatModePref.ONE
            RepeatModePref.ONE -> RepeatModePref.OFF
        }
        mediaController?.repeatMode = repeatPrefToPlayerMode(nextPref)
        val repeatStr = repeatPrefToSessionString(nextPref)
        sessionTracker.updatePlaybackMode(repeatMode = repeatStr)
        sessionTracker.recordBehaviorEvent(
            eventType = PlaybackBehaviorEventEntity.EVENT_REPEAT_CYCLE,
            songId = _uiState.value.currentSong?.id,
            sourceType = currentSourceContext.sourceType,
            detail = repeatStr
        )
        _uiState.update { it.copy(repeatMode = nextPref) }
        scope.launch {
            settingsRepository.updateSettings { it.copy(repeatMode = nextPref) }
        }
    }

    fun setPlaybackSpeed(speed: Float) {
        suppressSettingsMirrorUntilElapsed = SystemClock.elapsedRealtime() + 800L
        val clamped = speed.coerceIn(0.5f, 2.0f)
        mediaController?.playbackParameters = PlaybackParameters(clamped)
        sessionTracker.updatePlaybackMode(playbackSpeed = clamped)
        _uiState.update { it.copy(playbackSpeed = clamped) }
        scope.launch {
            settingsRepository.updateSettings { it.copy(playbackSpeed = clamped) }
        }
    }

    fun startSleepTimer(minutes: Int) {
        sleepTimerJob?.cancel()
        mediaController?.volume = 1.0f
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
                    mediaController?.volume = 1.0f
                    _uiState.update { it.copy(sleepTimerRemainingMs = null) }
                    break
                }
                val fadeEnabled = settingsRepository.getSettingsOnce().sleepTimerFadeOutEnabled
                val targetVol = computeSleepTimerFadeVolume(remaining, fadeEnabled)
                mediaController?.volume = targetVol
                _uiState.update { it.copy(sleepTimerRemainingMs = remaining) }
                delay(if (fadeEnabled && remaining <= SLEEP_TIMER_FADE_WINDOW_MS) 250L else 1000L)
            }
        }
    }

    fun cancelSleepTimer() {
        sleepTimerJob?.cancel()
        mediaController?.volume = 1.0f
        _uiState.update { it.copy(sleepTimerRemainingMs = null) }
    }

    fun clearError() {
        _uiState.update { it.copy(errorMessage = null) }
    }

    fun stopPlayback() {
        invalidateClearQueueUndo()
        sleepTimerJob?.cancel()
        sessionTracker.onStopPlayback()
        mediaController?.volume = 1.0f
        mediaController?.stop()
        mediaController?.clearMediaItems()
        activeEntries.clear()
        stopProgressLoop()
        scope.launch {
            settingsRepository.clearPlaybackResumeSnapshot()
        }
        com.example.widget.PlaybackWidgetProvider.updateAllWidgets(
            context = context,
            title = null,
            artist = null,
            album = null,
            isPlaying = false
        )
        _progressFlow.value = PlaybackProgress()
        _uiState.update {
            it.copy(
                currentSong = null,
                queue = emptyList(),
                currentIndex = -1,
                isPlaying = false,
                durationMs = 0L,
                sleepTimerRemainingMs = null
            )
        }
    }

    fun refreshSongsInQueue(updatedSongs: List<Song>) {
        if (activeEntries.isEmpty()) return
        val byId = updatedSongs.associateBy { it.id }
        activeEntries = activeEntries.map { entry ->
            entry.copy(song = byId[entry.song.id] ?: entry.song)
        }.toMutableList()
        val currentIdx = mediaController?.currentMediaItemIndex ?: _uiState.value.currentIndex
        _uiState.update {
            it.copy(
                queue = activeEntries.map { e -> e.song },
                currentSong = activeEntries.getOrNull(currentIdx)?.song ?: it.currentSong
            )
        }
    }

    private fun syncStateFromController(controller: MediaController) {
        val count = controller.mediaItemCount
        if (activeEntries.isEmpty() && count > 0) {
            val ids = (0 until count).mapNotNull { controller.getMediaItemAt(it).mediaId.toLongOrNull() }
            if (ids.isNotEmpty()) {
                scope.launch(Dispatchers.IO) {
                    val rebuilt = ids.mapNotNull { musicRepository.getSongWithRelationsById(it) }
                    if (rebuilt.isNotEmpty()) {
                        launch(Dispatchers.Main.immediate) {
                            if (activeEntries.isEmpty()) {
                                val fallbackCtx = currentSourceContext
                                activeEntries = rebuilt.map { QueueEntry(it, fallbackCtx) }.toMutableList()
                                syncStateFromController(controller)
                            }
                        }
                    }
                }
            }
        }
        val idx = controller.currentMediaItemIndex
        val entry = activeEntries.getOrNull(idx)
        val current = entry?.song
        val ctx = entry?.sourceContext ?: currentSourceContext
        currentSourceContext = ctx
        val dur = controller.duration.takeIf { it > 0L } ?: current?.durationMs ?: 0L
        val pos = controller.currentPosition.coerceAtLeast(0L)
        sessionTracker.onPositionUpdated(pos)
        _progressFlow.value = PlaybackProgress(
            positionMs = pos,
            durationMs = dur
        )
        val ordered = QueueOperations.computeOrderedQueueIndices(
            timeline = controller.currentTimeline,
            queueSize = activeEntries.size,
            shuffleEnabled = controller.shuffleModeEnabled
        )
        _uiState.update {
            it.copy(
                currentSong = current,
                queue = activeEntries.map { e -> e.song },
                currentIndex = idx,
                orderedQueueIndices = ordered,
                isPlaying = controller.isPlaying,
                durationMs = dur,
                shuffleEnabled = controller.shuffleModeEnabled,
                repeatMode = playerRepeatToPref(controller.repeatMode),
                playbackSpeed = controller.playbackParameters.speed,
                playbackSource = ctx.displayLabel,
                sourceContext = ctx
            )
        }
    }

    private fun persistResumeSnapshot(
        overrideIndex: Int? = null,
        overridePositionMs: Long? = null
    ) {
        if (activeEntries.isEmpty()) return
        val ids = activeEntries.map { it.song.id }
        val idx = (overrideIndex ?: mediaController?.currentMediaItemIndex ?: 0).coerceIn(0, ids.lastIndex)
        val pos = (overridePositionMs ?: mediaController?.currentPosition ?: 0L).coerceAtLeast(0L)
        val entryCtx = activeEntries.getOrNull(idx)?.sourceContext ?: currentSourceContext
        scope.launch {
            settingsRepository.savePlaybackResumeSnapshot(
                PlaybackResumeSnapshot(
                    songIds = ids,
                    currentIndex = idx,
                    positionMs = pos,
                    source = entryCtx.displayLabel,
                    sourceType = entryCtx.sourceType,
                    sourcePlaylistId = entryCtx.sourcePlaylistId
                )
            )
        }
    }

    private fun prewarmArtworkForIndex(index: Int) {
        val path = activeEntries.getOrNull(index)?.song?.artworkPath ?: return
        scope.launch {
            NotificationArtworkHelper.loadNotificationArtworkBytes(context, path)
        }
    }

    private fun prewarmNextArtwork(currentIndex: Int) {
        val controllerNext = mediaController?.nextMediaItemIndex?.takeIf {
            it != C.INDEX_UNSET && it in activeEntries.indices
        }
        val nextIndex = controllerNext ?: (currentIndex + 1).takeIf { it in activeEntries.indices } ?: return
        prewarmArtworkForIndex(nextIndex)
    }

    private fun startProgressLoop() {
        progressJob?.cancel()
        progressJob = scope.launch {
            while (true) {
                val controller = mediaController
                if (controller != null && controller.isPlaying) {
                    val pos = controller.currentPosition.coerceAtLeast(0L)
                    val dur = controller.duration.takeIf { it > 0L }
                        ?: _uiState.value.currentSong?.durationMs
                        ?: 0L
                    sessionTracker.onPositionUpdated(pos)
                    _progressFlow.value = PlaybackProgress(
                        positionMs = pos,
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

    companion object {
        const val SLEEP_TIMER_FADE_WINDOW_MS = 5_000L

        fun computeSleepTimerFadeVolume(
            remainingMs: Long,
            fadeEnabled: Boolean,
            fadeWindowMs: Long = SLEEP_TIMER_FADE_WINDOW_MS
        ): Float {
            if (!fadeEnabled || remainingMs > fadeWindowMs) return 1.0f
            if (remainingMs <= 0L) return 0.05f
            val fraction = (remainingMs.toFloat() / fadeWindowMs.toFloat()).coerceIn(0f, 1f)
            return (0.05f + 0.95f * fraction).coerceIn(0.05f, 1.0f)
        }
    }
}
