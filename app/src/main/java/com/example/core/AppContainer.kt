package com.example.core

import android.content.Context
import com.example.analytics.ListeningSessionTracker
import com.example.analytics.WrappedReportGenerator
import com.example.backup.BackupManager
import com.example.data.database.AppDatabase
import com.example.data.metadata.AudioMetadataReader
import com.example.data.repository.AnalyticsRepository
import com.example.data.repository.ArtistRepository
import com.example.data.repository.GenreRepository
import com.example.data.repository.JournalRepository
import com.example.data.repository.LyricsRepository
import com.example.data.repository.MusicRepository
import com.example.data.repository.PlaylistRepository
import com.example.data.repository.SavedQueueRepository
import com.example.data.repository.SettingsRepository
import com.example.data.repository.TagRepository
import com.example.data.scanner.MusicLibraryScanner
import com.example.playback.AudioEffectsManager
import com.example.playback.PlaybackController

class AppContainer(context: Context) {
    val database: AppDatabase = AppDatabase.create(context)
    val settingsRepository: SettingsRepository = SettingsRepository(context)
    val artistRepository: ArtistRepository = ArtistRepository(database.artistDao(), database.songDao())
    val musicRepository: MusicRepository = MusicRepository(database.songDao(), database.artistDao(), artistRepository)
    val playlistRepository: PlaylistRepository = PlaylistRepository(database.playlistDao(), database.songDao(), database.listeningDao())
    val savedQueueRepository: SavedQueueRepository = SavedQueueRepository(database.savedQueueDao(), database.songDao())
    val tagRepository: TagRepository = TagRepository(database.tagDao())
    val genreRepository: GenreRepository = GenreRepository(database.genreDao(), database.songDao())
    val lyricsRepository: LyricsRepository = LyricsRepository(context, database.lyricsDao())
    val journalRepository: JournalRepository = JournalRepository(context, database.journalDao())
    val analyticsRepository: AnalyticsRepository = AnalyticsRepository(
        listeningDao = database.listeningDao(),
        songDao = database.songDao(),
        genreDao = database.genreDao(),
        artistDao = database.artistDao()
    )

    val metadataReader: AudioMetadataReader = AudioMetadataReader(context)
    val scanner: MusicLibraryScanner = MusicLibraryScanner(
        context = context,
        songDao = database.songDao(),
        metadataReader = metadataReader,
        genreRepository = genreRepository,
        settingsRepository = settingsRepository,
        artistRepository = artistRepository
    )

    val audioEffectsManager: AudioEffectsManager by lazy {
        AudioEffectsManager(settingsRepository = settingsRepository)
    }

    private val powerManager: android.os.PowerManager? =
        context.applicationContext.getSystemService(Context.POWER_SERVICE) as? android.os.PowerManager

    val sessionTracker: ListeningSessionTracker = ListeningSessionTracker(
        analyticsRepository = analyticsRepository,
        settingsRepository = settingsRepository,
        isBackgroundProvider = { com.example.PersonalMusicApp.isAppInBackground() },
        isScreenOffProvider = { powerManager?.let { !it.isInteractive } ?: false }
    ).apply {
        recoverPendingCheckpointOnStartup()
    }
    val playbackController: PlaybackController by lazy {
        PlaybackController(
            context = context,
            musicRepository = musicRepository,
            settingsRepository = settingsRepository,
            sessionTracker = sessionTracker,
            listeningDao = database.listeningDao()
        )
    }

    val wrappedReportGenerator: WrappedReportGenerator = WrappedReportGenerator(
        listeningDao = database.listeningDao(),
        songDao = database.songDao(),
        tagDao = database.tagDao(),
        genreDao = database.genreDao(),
        journalDao = database.journalDao(),
        artistDao = database.artistDao()
    )

    val backupManager: BackupManager = BackupManager(
        context = context,
        database = database,
        settingsRepository = settingsRepository
    )

    val catalogueExporter: com.example.backup.MusicCatalogueExporter =
        com.example.backup.MusicCatalogueExporter(
            context = context,
            database = database
        )
}
