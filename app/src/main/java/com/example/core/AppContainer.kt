package com.example.core

import android.content.Context
import com.example.analytics.ListeningSessionTracker
import com.example.analytics.WrappedReportGenerator
import com.example.backup.BackupManager
import com.example.data.database.AppDatabase
import com.example.data.metadata.AudioMetadataReader
import com.example.data.repository.AnalyticsRepository
import com.example.data.repository.MusicRepository
import com.example.data.repository.PlaylistRepository
import com.example.data.repository.SettingsRepository
import com.example.data.repository.TagRepository
import com.example.data.scanner.MusicLibraryScanner
import com.example.playback.PlaybackController

class AppContainer(context: Context) {
    val database: AppDatabase = AppDatabase.create(context)
    val settingsRepository: SettingsRepository = SettingsRepository(context)
    val musicRepository: MusicRepository = MusicRepository(database.songDao())
    val playlistRepository: PlaylistRepository = PlaylistRepository(database.playlistDao(), database.songDao())
    val tagRepository: TagRepository = TagRepository(database.tagDao())
    val analyticsRepository: AnalyticsRepository = AnalyticsRepository(database.listeningDao(), database.songDao())

    val metadataReader: AudioMetadataReader = AudioMetadataReader(context)
    val scanner: MusicLibraryScanner = MusicLibraryScanner(context, database.songDao(), metadataReader)

    val sessionTracker: ListeningSessionTracker = ListeningSessionTracker(analyticsRepository, settingsRepository)
    val playbackController: PlaybackController = PlaybackController(
        context = context,
        musicRepository = musicRepository,
        settingsRepository = settingsRepository,
        sessionTracker = sessionTracker
    )

    val wrappedReportGenerator: WrappedReportGenerator = WrappedReportGenerator(
        listeningDao = database.listeningDao(),
        songDao = database.songDao(),
        tagDao = database.tagDao()
    )

    val backupManager: BackupManager = BackupManager(
        context = context,
        database = database,
        settingsRepository = settingsRepository
    )
}
