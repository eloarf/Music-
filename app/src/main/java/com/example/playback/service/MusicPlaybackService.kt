package com.example.playback.service

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.ForwardingPlayer
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.Timeline
import androidx.media3.common.util.BitmapLoader
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.ShuffleOrder
import androidx.media3.session.CacheBitmapLoader
import androidx.media3.session.CommandButton
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionResult
import com.example.MainActivity
import com.example.PersonalMusicApp
import com.example.R
import com.example.analytics.ListeningSessionTracker
import com.example.data.database.entity.ListeningSessionEntity
import com.example.data.model.RepeatModePref
import com.example.playback.MediaItemMapper
import com.example.playback.NotificationArtworkHelper
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.SettableFuture
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import java.io.File
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

@OptIn(UnstableApi::class)
class MusicPlaybackService : MediaSessionService() {

    private var mediaSession: MediaSession? = null
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val artworkExecutor: ExecutorService = Executors.newSingleThreadExecutor()

    private val currentSongIdFlow = MutableStateFlow<Long?>(null)
    private var currentIsFavorite: Boolean = false

    @kotlin.OptIn(ExperimentalCoroutinesApi::class)
    override fun onCreate() {
        super.onCreate()
        ensureNotificationChannel()

        val notificationProvider = DefaultMediaNotificationProvider.Builder(this)
            .setChannelId(CHANNEL_ID)
            .setChannelName(R.string.playback_channel_name)
            .setNotificationId(NOTIFICATION_ID)
            .build()
            .apply {
                setSmallIcon(R.drawable.ic_music_notification)
            }
        setMediaNotificationProvider(notificationProvider)

        val audioAttributes = AudioAttributes.Builder()
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .setUsage(C.USAGE_MEDIA)
            .build()

        val player = ExoPlayer.Builder(this)
            .setAudioAttributes(audioAttributes, true)
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_LOCAL)
            .build()

        val appContainer = (applicationContext as? PersonalMusicApp)?.container
        val sessionPlayer: Player = if (appContainer != null) {
            SessionTrackingPlayer(player, appContainer.sessionTracker)
        } else {
            player
        }
        if (appContainer != null) {
            serviceScope.launch {
                appContainer.settingsRepository.userSettings
                    .map { it.pauseOnAudioFocusLoss to it.gaplessPlayback }
                    .distinctUntilChanged()
                    .collect { (handleFocus, gapless) ->
                        player.setAudioAttributes(audioAttributes, handleFocus)
                        player.pauseAtEndOfMediaItems = !gapless
                    }
            }

            serviceScope.launch {
                currentSongIdFlow
                    .flatMapLatest { songId ->
                        if (songId == null) flowOf(false)
                        else appContainer.musicRepository.observeIsFavorite(songId)
                    }
                    .distinctUntilChanged()
                    .collect { isFav ->
                        currentIsFavorite = isFav
                        refreshCustomLayout(player)
                    }
            }
            if (player.audioSessionId > 0) {
                appContainer.audioEffectsManager.attachToAudioSession(player.audioSessionId)
            }
        }

        player.addListener(object : Player.Listener {
            override fun onAudioSessionIdChanged(audioSessionId: Int) {
                appContainer?.audioEffectsManager?.attachToAudioSession(audioSessionId)
            }

            override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
                refreshCustomLayout(player)
            }

            override fun onRepeatModeChanged(repeatMode: Int) {
                refreshCustomLayout(player)
            }

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                pushWidgetUpdate(player)
            }

            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                currentSongIdFlow.value = mediaItem?.mediaId?.toLongOrNull()
                refreshCustomLayout(player)
                pushWidgetUpdate(player)
            }

            override fun onTimelineChanged(timeline: Timeline, reason: Int) {
                currentSongIdFlow.value = player.currentMediaItem?.mediaId?.toLongOrNull()
                pushWidgetUpdate(player)
            }
        })

        val sessionActivityIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(MainActivity.EXTRA_OPEN_NOW_PLAYING, true)
        }
        val pendingIntent = PendingIntent.getActivity(
            this,
            0,
            sessionActivityIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val callback = object : MediaSession.Callback {
            override fun onConnect(
                session: MediaSession,
                controller: MediaSession.ControllerInfo
            ): MediaSession.ConnectionResult {
                val availableSessionCommands =
                    MediaSession.ConnectionResult.DEFAULT_SESSION_COMMANDS.buildUpon()
                        .add(SessionCommand(CUSTOM_COMMAND_TOGGLE_SHUFFLE, Bundle.EMPTY))
                        .add(SessionCommand(CUSTOM_COMMAND_CYCLE_REPEAT, Bundle.EMPTY))
                        .add(SessionCommand(CUSTOM_COMMAND_TOGGLE_FAVORITE, Bundle.EMPTY))
                        .add(SessionCommand(CUSTOM_COMMAND_SET_SHUFFLE_ORDER, Bundle.EMPTY))
                        .build()

                return MediaSession.ConnectionResult.AcceptedResultBuilder(session)
                    .setAvailableSessionCommands(availableSessionCommands)
                    .setCustomLayout(
                        buildCustomButtons(
                            context = this@MusicPlaybackService,
                            shuffleEnabled = player.shuffleModeEnabled,
                            repeatMode = player.repeatMode,
                            isFavorite = currentIsFavorite
                        )
                    )
                    .build()
            }

            override fun onCustomCommand(
                session: MediaSession,
                controller: MediaSession.ControllerInfo,
                customCommand: SessionCommand,
                args: Bundle
            ): ListenableFuture<SessionResult> {
                when (customCommand.customAction) {
                    CUSTOM_COMMAND_TOGGLE_SHUFFLE -> {
                        val nextShuffle = !player.shuffleModeEnabled
                        player.shuffleModeEnabled = nextShuffle
                        refreshCustomLayout(player)
                        appContainer?.let { container ->
                            container.sessionTracker.updatePlaybackMode(shuffleEnabled = nextShuffle)
                            container.sessionTracker.recordBehaviorEvent(
                                eventType = com.example.data.database.entity.PlaybackBehaviorEventEntity.EVENT_SHUFFLE_TOGGLE,
                                songId = player.currentMediaItem?.mediaId?.toLongOrNull(),
                                sourceType = ListeningSessionEntity.SOURCE_OTHER,
                                detail = if (nextShuffle) "ON" else "OFF"
                            )
                            serviceScope.launch {
                                container.settingsRepository.updateSettings {
                                    it.copy(shuffleEnabled = nextShuffle)
                                }
                            }
                        }
                        return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
                    }

                    CUSTOM_COMMAND_CYCLE_REPEAT -> {
                        val nextPlayerRepeat = when (player.repeatMode) {
                            Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
                            Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
                            else -> Player.REPEAT_MODE_OFF
                        }
                        val nextPref = when (nextPlayerRepeat) {
                            Player.REPEAT_MODE_ALL -> RepeatModePref.ALL
                            Player.REPEAT_MODE_ONE -> RepeatModePref.ONE
                            else -> RepeatModePref.OFF
                        }
                        player.repeatMode = nextPlayerRepeat
                        refreshCustomLayout(player)
                        appContainer?.let { container ->
                            val repeatStr = when (nextPref) {
                                RepeatModePref.OFF -> ListeningSessionEntity.REPEAT_OFF
                                RepeatModePref.ALL -> ListeningSessionEntity.REPEAT_ALL
                                RepeatModePref.ONE -> ListeningSessionEntity.REPEAT_ONE
                            }
                            container.sessionTracker.updatePlaybackMode(repeatMode = repeatStr)
                            container.sessionTracker.recordBehaviorEvent(
                                eventType = com.example.data.database.entity.PlaybackBehaviorEventEntity.EVENT_REPEAT_CYCLE,
                                songId = player.currentMediaItem?.mediaId?.toLongOrNull(),
                                sourceType = ListeningSessionEntity.SOURCE_OTHER,
                                detail = repeatStr
                            )
                            serviceScope.launch {
                                container.settingsRepository.updateSettings {
                                    it.copy(repeatMode = nextPref)
                                }
                            }
                        }
                        return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
                    }

                    CUSTOM_COMMAND_TOGGLE_FAVORITE -> {
                        val songId = player.currentMediaItem?.mediaId?.toLongOrNull()
                        if (songId != null && appContainer != null) {
                            currentIsFavorite = !currentIsFavorite
                            refreshCustomLayout(player)
                            serviceScope.launch(Dispatchers.IO) {
                                val updated = appContainer.musicRepository.toggleFavorite(songId)
                                launch(Dispatchers.Main.immediate) {
                                    currentIsFavorite = updated
                                    refreshCustomLayout(player)
                                }
                            }
                        }
                        return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
                    }

                    CUSTOM_COMMAND_SET_SHUFFLE_ORDER -> {
                        val indices = args.getIntArray(EXTRA_SHUFFLE_INDICES)
                        val enableShuffle = args.getBoolean(EXTRA_ENABLE_SHUFFLE, false)
                        if (indices != null &&
                            indices.size == player.mediaItemCount &&
                            indices.all { it in 0 until player.mediaItemCount } &&
                            indices.toSet().size == player.mediaItemCount
                        ) {
                            player.setShuffleOrder(
                                ShuffleOrder.DefaultShuffleOrder(indices, System.currentTimeMillis())
                            )
                        }
                        if (enableShuffle && !player.shuffleModeEnabled) {
                            player.shuffleModeEnabled = true
                        }
                        refreshCustomLayout(player)
                        return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
                    }
                }
                return super.onCustomCommand(session, controller, customCommand, args)
            }

            override fun onPlaybackResumption(
                mediaSession: MediaSession,
                controller: MediaSession.ControllerInfo
            ): ListenableFuture<MediaSession.MediaItemsWithStartPosition> {
                val future = SettableFuture.create<MediaSession.MediaItemsWithStartPosition>()
                val container = appContainer
                if (container == null) {
                    future.setException(IllegalStateException("AppContainer unavailable"))
                    return future
                }
                serviceScope.launch(Dispatchers.IO) {
                    runCatching {
                        val snapshot = container.settingsRepository.getPlaybackResumeSnapshotOnce()
                            ?: throw IllegalStateException("No resumable queue saved")
                        val resolvedSongs = snapshot.songIds.mapNotNull { id ->
                            container.musicRepository.getSongWithRelationsById(id)
                                ?.takeIf { it.isAvailable }
                        }
                        if (resolvedSongs.isEmpty()) {
                            throw IllegalStateException("Saved tracks unavailable")
                        }
                        val startIndex = snapshot.currentIndex.coerceIn(0, resolvedSongs.lastIndex)
                        val startSong = resolvedSongs[startIndex]
                        val startArt = NotificationArtworkHelper.loadNotificationArtworkBytes(
                            applicationContext,
                            startSong.artworkPath
                        )
                        val mediaItems = resolvedSongs.mapIndexed { idx, song ->
                            MediaItemMapper.toMediaItem(
                                song = song,
                                artworkBytes = if (idx == startIndex) startArt else null
                            )
                        }
                        MediaSession.MediaItemsWithStartPosition(
                            mediaItems,
                            startIndex,
                            snapshot.positionMs.coerceAtLeast(0L)
                        )
                    }.onSuccess { result ->
                        future.set(result)
                    }.onFailure { err ->
                        future.setException(err)
                    }
                }
                return future
            }
        }

        val bitmapLoader = CacheBitmapLoader(
            LocalNotificationBitmapLoader(applicationContext, artworkExecutor)
        )

        mediaSession = MediaSession.Builder(this, sessionPlayer)
            .setSessionActivity(pendingIntent)
            .setBitmapLoader(bitmapLoader)
            .setCallback(callback)
            .build()
            .also { session ->
                session.setCustomLayout(
                    buildCustomButtons(
                        context = this,
                        shuffleEnabled = player.shuffleModeEnabled,
                        repeatMode = player.repeatMode,
                        isFavorite = currentIsFavorite
                    )
                )
            }
    }

    private fun refreshCustomLayout(player: Player) {
        val session = mediaSession ?: return
        session.setCustomLayout(
            buildCustomButtons(
                context = this,
                shuffleEnabled = player.shuffleModeEnabled,
                repeatMode = player.repeatMode,
                isFavorite = currentIsFavorite
            )
        )
    }

    private fun pushWidgetUpdate(player: Player) {
        val meta = player.currentMediaItem?.mediaMetadata
        com.example.widget.PlaybackWidgetProvider.updateAllWidgets(
            context = applicationContext,
            title = meta?.title?.toString(),
            artist = meta?.artist?.toString(),
            album = meta?.albumTitle?.toString(),
            isPlaying = player.isPlaying
        )
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val result = super.onStartCommand(intent, flags, startId)
        val action = intent?.action ?: return result
        val session = mediaSession ?: return result
        val player = session.player
        val appContainer = (applicationContext as? PersonalMusicApp)?.container

        when (action) {
            ACTION_WIDGET_PLAY_PAUSE -> {
                if (player.mediaItemCount > 0) {
                    if (player.isPlaying) {
                        player.pause()
                    } else {
                        if (player.playbackState == Player.STATE_ENDED) {
                            player.seekTo(0L)
                        } else if (player.playbackState == Player.STATE_IDLE) {
                            player.prepare()
                        }
                        player.play()
                    }
                    pushWidgetUpdate(player)
                } else if (appContainer != null) {
                    serviceScope.launch(Dispatchers.IO) {
                        val snapshot = appContainer.settingsRepository.getPlaybackResumeSnapshotOnce() ?: return@launch
                        val resolved = snapshot.songIds.mapNotNull { id ->
                            appContainer.musicRepository.getSongWithRelationsById(id)?.takeIf { it.isAvailable }
                        }
                        if (resolved.isEmpty()) return@launch
                        val startIdx = snapshot.currentIndex.coerceIn(0, resolved.lastIndex)
                        val mediaItems = resolved.map { MediaItemMapper.toMediaItem(it) }
                        launch(Dispatchers.Main.immediate) {
                            player.setMediaItems(mediaItems, startIdx, snapshot.positionMs.coerceAtLeast(0L))
                            player.prepare()
                            player.play()
                            pushWidgetUpdate(player)
                        }
                    }
                }
            }
            ACTION_WIDGET_NEXT -> {
                if (player.mediaItemCount > 0) {
                    if (player.hasNextMediaItem()) {
                        player.seekToNextMediaItem()
                    } else {
                        val firstWin = player.currentTimeline.takeIf { !it.isEmpty }
                            ?.getFirstWindowIndex(player.shuffleModeEnabled)
                            ?.takeIf { it != C.INDEX_UNSET } ?: 0
                        player.seekToDefaultPosition(firstWin)
                    }
                    if (player.playbackState == Player.STATE_ENDED || player.playbackState == Player.STATE_IDLE) {
                        player.prepare()
                        player.play()
                    }
                    pushWidgetUpdate(player)
                }
            }
            ACTION_WIDGET_PREV -> {
                if (player.mediaItemCount > 0) {
                    if (player.currentPosition > 4000L) {
                        player.seekTo(0L)
                    } else if (player.hasPreviousMediaItem()) {
                        player.seekToPreviousMediaItem()
                    } else if (player.repeatMode == Player.REPEAT_MODE_ALL) {
                        val lastWin = player.currentTimeline.takeIf { !it.isEmpty }
                            ?.getLastWindowIndex(player.shuffleModeEnabled)
                            ?.takeIf { it != C.INDEX_UNSET } ?: (player.mediaItemCount - 1)
                        player.seekToDefaultPosition(lastWin)
                    } else {
                        player.seekTo(0L)
                    }
                    if (player.playbackState == Player.STATE_ENDED || player.playbackState == Player.STATE_IDLE) {
                        player.prepare()
                        player.play()
                    }
                    pushWidgetUpdate(player)
                }
            }
        }
        return result
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? =
        mediaSession

    override fun onTaskRemoved(rootIntent: Intent?) {
        val player = mediaSession?.player
        (applicationContext as? PersonalMusicApp)?.container?.sessionTracker?.flushForLifecycle(
            endReason = ListeningSessionEntity.REASON_INTERRUPTED,
            timeoutMs = 450L
        )
        if (player == null || !player.playWhenReady || player.mediaItemCount == 0 ||
            player.playbackState == Player.STATE_ENDED
        ) {
            stopSelf()
        }
    }

    override fun onDestroy() {
        val container = (applicationContext as? PersonalMusicApp)?.container
        container?.sessionTracker?.flushForLifecycle(
            endReason = ListeningSessionEntity.REASON_INTERRUPTED,
            timeoutMs = 450L
        )
        container?.audioEffectsManager?.release()
        com.example.widget.PlaybackWidgetProvider.updateAllWidgets(
            context = applicationContext,
            title = null,
            artist = null,
            album = null,
            isPlaying = false
        )
        serviceScope.cancel()
        artworkExecutor.shutdownNow()
        mediaSession?.run {
            player.release()
            release()
            mediaSession = null
        }
        super.onDestroy()
    }

    private fun ensureNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = getSystemService(NotificationManager::class.java) ?: return
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.playback_channel_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = getString(R.string.playback_channel_description)
                setShowBadge(false)
            }
            manager.createNotificationChannel(channel)
        }
    }

    companion object {
        const val CHANNEL_ID = "personal_music_playback"
        const val NOTIFICATION_ID = 1001

        const val CUSTOM_COMMAND_TOGGLE_SHUFFLE = "com.example.action.TOGGLE_SHUFFLE"
        const val CUSTOM_COMMAND_CYCLE_REPEAT = "com.example.action.CYCLE_REPEAT"
        const val CUSTOM_COMMAND_TOGGLE_FAVORITE = "com.example.action.TOGGLE_FAVORITE"
        const val CUSTOM_COMMAND_SET_SHUFFLE_ORDER = "com.example.action.SET_SHUFFLE_ORDER"
        const val EXTRA_SHUFFLE_INDICES = "shuffle_indices"
        const val EXTRA_ENABLE_SHUFFLE = "enable_shuffle"

        const val ACTION_WIDGET_PLAY_PAUSE = "com.example.action.WIDGET_PLAY_PAUSE"
        const val ACTION_WIDGET_NEXT = "com.example.action.WIDGET_NEXT"
        const val ACTION_WIDGET_PREV = "com.example.action.WIDGET_PREV"

        fun buildCustomButtons(
            context: Context,
            shuffleEnabled: Boolean,
            repeatMode: Int,
            isFavorite: Boolean
        ): List<CommandButton> {
            val favoriteButton = CommandButton.Builder(
                if (isFavorite) CommandButton.ICON_HEART_FILLED else CommandButton.ICON_HEART_UNFILLED
            )
                .setCustomIconResId(
                    if (isFavorite) R.drawable.ic_notif_favorite_on else R.drawable.ic_notif_favorite_off
                )
                .setDisplayName(
                    context.getString(
                        if (isFavorite) R.string.notif_action_favorite_on
                        else R.string.notif_action_favorite_off
                    )
                )
                .setSessionCommand(SessionCommand(CUSTOM_COMMAND_TOGGLE_FAVORITE, Bundle.EMPTY))
                .setEnabled(true)
                .build()

            val shuffleButton = CommandButton.Builder(
                if (shuffleEnabled) CommandButton.ICON_SHUFFLE_ON else CommandButton.ICON_SHUFFLE_OFF
            )
                .setCustomIconResId(
                    if (shuffleEnabled) R.drawable.ic_notif_shuffle_on else R.drawable.ic_notif_shuffle_off
                )
                .setDisplayName(
                    context.getString(
                        if (shuffleEnabled) R.string.notif_action_shuffle_on
                        else R.string.notif_action_shuffle_off
                    )
                )
                .setSessionCommand(SessionCommand(CUSTOM_COMMAND_TOGGLE_SHUFFLE, Bundle.EMPTY))
                .setEnabled(true)
                .build()

            val (repeatIconConst, repeatIconRes, repeatLabelRes) = when (repeatMode) {
                Player.REPEAT_MODE_ALL -> Triple(
                    CommandButton.ICON_REPEAT_ALL,
                    R.drawable.ic_notif_repeat_all,
                    R.string.notif_action_repeat_all
                )
                Player.REPEAT_MODE_ONE -> Triple(
                    CommandButton.ICON_REPEAT_ONE,
                    R.drawable.ic_notif_repeat_one,
                    R.string.notif_action_repeat_one
                )
                else -> Triple(
                    CommandButton.ICON_REPEAT_OFF,
                    R.drawable.ic_notif_repeat_off,
                    R.string.notif_action_repeat_off
                )
            }
            val repeatButton = CommandButton.Builder(repeatIconConst)
                .setCustomIconResId(repeatIconRes)
                .setDisplayName(context.getString(repeatLabelRes))
                .setSessionCommand(SessionCommand(CUSTOM_COMMAND_CYCLE_REPEAT, Bundle.EMPTY))
                .setEnabled(true)
                .build()

            return listOf(favoriteButton, shuffleButton, repeatButton)
        }
    }
}

@OptIn(UnstableApi::class)
private class LocalNotificationBitmapLoader(
    private val context: Context,
    private val executor: ExecutorService
) : BitmapLoader {

    override fun supportsMimeType(mimeType: String): Boolean =
        mimeType.startsWith("image/", ignoreCase = true)

    override fun decodeBitmap(data: ByteArray): ListenableFuture<Bitmap> {
        val future = SettableFuture.create<Bitmap>()
        executor.execute {
            runCatching {
                val scaled = NotificationArtworkHelper.scaleToNotificationBytes(data) ?: data
                BitmapFactory.decodeByteArray(scaled, 0, scaled.size)
                    ?: throw IllegalArgumentException("Unable to decode artwork bytes")
            }.onSuccess { bmp ->
                future.set(bmp)
            }.onFailure { err ->
                future.setException(err)
            }
        }
        return future
    }

    override fun loadBitmap(uri: Uri): ListenableFuture<Bitmap> {
        val future = SettableFuture.create<Bitmap>()
        executor.execute {
            runCatching {
                val raw = when (uri.scheme?.lowercase()) {
                    "content" -> context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                    "file", null -> uri.path?.let { path ->
                        val file = File(path)
                        if (file.exists() && file.canRead()) file.readBytes() else null
                    }
                    else -> null
                } ?: throw IllegalStateException("Local artwork unavailable for $uri")

                val scaled = NotificationArtworkHelper.scaleToNotificationBytes(raw) ?: raw
                BitmapFactory.decodeByteArray(scaled, 0, scaled.size)
                    ?: throw IllegalArgumentException("Unable to decode local artwork for $uri")
            }.onSuccess { bmp ->
                future.set(bmp)
            }.onFailure { err ->
                future.setException(err)
            }
        }
        return future
    }
}

@OptIn(UnstableApi::class)
private class SessionTrackingPlayer(
    delegate: Player,
    private val sessionTracker: ListeningSessionTracker
) : ForwardingPlayer(delegate) {

    override fun seekTo(positionMs: Long) {
        sessionTracker.onServiceScrubberSeek(
            fromPositionMs = currentPosition,
            targetPositionMs = positionMs,
            isPlayingNow = isPlaying
        )
        super.seekTo(positionMs)
    }

    override fun seekTo(mediaItemIndex: Int, positionMs: Long) {
        if (mediaItemIndex == currentMediaItemIndex) {
            sessionTracker.onServiceScrubberSeek(
                fromPositionMs = currentPosition,
                targetPositionMs = positionMs,
                isPlayingNow = isPlaying
            )
        } else {
            val reason = if (mediaItemIndex < currentMediaItemIndex) {
                ListeningSessionEntity.REASON_SKIPPED_PREVIOUS
            } else {
                ListeningSessionEntity.REASON_SKIPPED_NEXT
            }
            sessionTracker.markPendingTransitionReason(reason)
        }
        super.seekTo(mediaItemIndex, positionMs)
    }

    override fun seekToNext() {
        sessionTracker.markPendingTransitionReason(ListeningSessionEntity.REASON_SKIPPED_NEXT)
        super.seekToNext()
    }

    override fun seekToNextMediaItem() {
        sessionTracker.markPendingTransitionReason(ListeningSessionEntity.REASON_SKIPPED_NEXT)
        super.seekToNextMediaItem()
    }

    override fun seekToPrevious() {
        if (currentPosition <= 4000L && hasPreviousMediaItem()) {
            sessionTracker.markPendingTransitionReason(ListeningSessionEntity.REASON_SKIPPED_PREVIOUS)
        } else if (currentPosition > 4000L) {
            sessionTracker.onExplicitTrackRestart(
                isPlayingNow = isPlaying,
                currentPositionMs = currentPosition,
                fromUiController = false
            )
        }
        super.seekToPrevious()
    }

    override fun seekToPreviousMediaItem() {
        if (currentPosition <= 4000L && hasPreviousMediaItem()) {
            sessionTracker.markPendingTransitionReason(ListeningSessionEntity.REASON_SKIPPED_PREVIOUS)
        } else if (currentPosition > 4000L) {
            sessionTracker.onExplicitTrackRestart(
                isPlayingNow = isPlaying,
                currentPositionMs = currentPosition,
                fromUiController = false
            )
        }
        super.seekToPreviousMediaItem()
    }
}
