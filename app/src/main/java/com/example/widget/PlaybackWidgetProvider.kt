package com.example.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.widget.RemoteViews
import com.example.MainActivity
import com.example.PersonalMusicApp
import com.example.R
import com.example.playback.service.MusicPlaybackService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

data class WidgetDisplayState(
    val title: String,
    val subtitle: String,
    val isPlaying: Boolean
)

class PlaybackWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val appContainer = (context.applicationContext as? PersonalMusicApp)?.container
                val playbackState = appContainer?.playbackController?.uiState?.value
                val current = playbackState?.currentSong
                val state = if (current != null) {
                    buildDisplayState(
                        title = current.title,
                        artist = current.artist,
                        album = current.album,
                        isPlaying = playbackState.isPlaying
                    )
                } else {
                    val snapshot = appContainer?.settingsRepository?.getPlaybackResumeSnapshotOnce()
                    val snapSong = snapshot?.let { snap ->
                        val targetId = snap.songIds.getOrNull(snap.currentIndex) ?: snap.songIds.firstOrNull()
                        targetId?.let { id -> appContainer.musicRepository.getSongWithRelationsById(id) }
                    }
                    if (snapSong != null) {
                        buildDisplayState(
                            title = snapSong.title,
                            artist = snapSong.artist,
                            album = snapSong.album,
                            isPlaying = false
                        )
                    } else {
                        WidgetDisplayState(
                            title = context.getString(R.string.app_name),
                            subtitle = context.getString(R.string.widget_idle_subtitle),
                            isPlaying = false
                        )
                    }
                }
                val views = buildRemoteViews(context, state)
                appWidgetManager.updateAppWidget(appWidgetIds, views)
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        fun buildDisplayState(
            title: String?,
            artist: String?,
            album: String?,
            isPlaying: Boolean
        ): WidgetDisplayState {
            val resolvedTitle = title?.trim()?.takeIf { it.isNotEmpty() } ?: "Personal Music"
            val parts = listOfNotNull(
                artist?.trim()?.takeIf { it.isNotEmpty() },
                album?.trim()?.takeIf { it.isNotEmpty() }
            )
            val subtitle = if (parts.isEmpty()) "Tap Play to resume offline" else parts.joinToString(" · ")
            return WidgetDisplayState(
                title = resolvedTitle,
                subtitle = subtitle,
                isPlaying = isPlaying
            )
        }

        fun updateAllWidgets(
            context: Context,
            title: String?,
            artist: String?,
            album: String?,
            isPlaying: Boolean
        ) {
            runCatching {
                val appWidgetManager = AppWidgetManager.getInstance(context) ?: return
                val componentName = ComponentName(context, PlaybackWidgetProvider::class.java)
                val ids = appWidgetManager.getAppWidgetIds(componentName)
                if (ids == null || ids.isEmpty()) return
                val state = buildDisplayState(title, artist, album, isPlaying)
                val views = buildRemoteViews(context, state)
                appWidgetManager.updateAppWidget(ids, views)
            }
        }

        private fun buildRemoteViews(
            context: Context,
            state: WidgetDisplayState
        ): RemoteViews {
            val views = RemoteViews(context.packageName, R.layout.widget_playback)
            views.setTextViewText(R.id.widget_title, state.title)
            views.setTextViewText(R.id.widget_subtitle, state.subtitle)
            views.setImageViewResource(
                R.id.widget_play_pause_btn,
                if (state.isPlaying) R.drawable.ic_widget_pause else R.drawable.ic_widget_play
            )

            val launchIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(MainActivity.EXTRA_OPEN_NOW_PLAYING, true)
            }
            val launchPending = PendingIntent.getActivity(
                context,
                10,
                launchIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widget_track_info, launchPending)
            views.setOnClickPendingIntent(R.id.widget_badge_icon, launchPending)

            views.setOnClickPendingIntent(
                R.id.widget_prev_btn,
                servicePendingIntent(context, 11, MusicPlaybackService.ACTION_WIDGET_PREV)
            )
            views.setOnClickPendingIntent(
                R.id.widget_play_pause_btn,
                servicePendingIntent(context, 12, MusicPlaybackService.ACTION_WIDGET_PLAY_PAUSE)
            )
            views.setOnClickPendingIntent(
                R.id.widget_next_btn,
                servicePendingIntent(context, 13, MusicPlaybackService.ACTION_WIDGET_NEXT)
            )
            return views
        }

        private fun servicePendingIntent(
            context: Context,
            requestCode: Int,
            action: String
        ): PendingIntent {
            val intent = Intent(context, MusicPlaybackService::class.java).apply {
                this.action = action
            }
            val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                PendingIntent.getForegroundService(context, requestCode, intent, flags)
            } else {
                PendingIntent.getService(context, requestCode, intent, flags)
            }
        }
    }
}
