package com.example

import android.content.Context
import android.net.Uri
import android.os.Looper
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.example.backup.BackupManager
import com.example.backup.PersonalMusicBackup
import com.example.backup.RestoreMode
import com.example.data.database.AppDatabase
import com.example.data.database.entity.GenreEntity
import com.example.data.database.entity.JournalEntryEntity
import com.example.data.database.entity.PlaylistEntity
import com.example.data.database.entity.SongEntity
import com.example.data.database.entity.SongLyricsEntity
import com.example.data.database.entity.TagEntity
import com.example.data.model.PlaylistModel
import com.example.data.model.toDomain
import com.example.data.repository.SavedQueueRepository
import com.example.data.repository.SettingsRepository
import com.example.data.scanner.FolderPathResolver
import com.example.data.search.UnifiedSearchEngine
import com.example.playback.AudioEffectsManager
import com.example.playback.AudioEffectsState
import com.example.playback.PlaybackController
import com.example.widget.PlaybackWidgetProvider
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class WorkstreamBToGExpansionTest {

    private lateinit var context: Context
    private lateinit var db: AppDatabase
    private lateinit var settingsRepository: SettingsRepository

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        settingsRepository = SettingsRepository(context)
    }

    @After
    fun teardown() {
        db.close()
    }

    private fun seedSong(
        audioUri: String,
        title: String,
        artist: String = "Artist",
        album: String = "Album",
        folderPath: String = "Music/Library"
    ): Long = runBlocking {
        db.songDao().insertSong(
            SongEntity(
                audioUri = audioUri,
                fileName = "$title.flac",
                title = title,
                artist = artist,
                albumArtist = artist,
                album = album,
                trackNumber = 1,
                durationMs = 200_000L,
                year = 2024,
                artworkPath = null,
                fileSizeBytes = 4_000_000L,
                dateAdded = 1_000L,
                lastModified = 1_000L,
                audioFormat = "FLAC",
                contentHash = null,
                isAvailable = true,
                sourceType = "MEDIASTORE",
                folderPath = folderPath
            )
        )
    }

    @Test
    fun `migration 6 to 7 preserves songs and enables saved queues table`() = runBlocking {
        val dbName = "migration_v6_to_v7_test.db"
        context.deleteDatabase(dbName)

        val helper: SupportSQLiteOpenHelper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(dbName)
                .callback(object : SupportSQLiteOpenHelper.Callback(6) {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        db.execSQL(
                            """
                            CREATE TABLE IF NOT EXISTS `songs` (
                                `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                                `audioUri` TEXT NOT NULL,
                                `fileName` TEXT NOT NULL,
                                `title` TEXT NOT NULL,
                                `artist` TEXT NOT NULL,
                                `albumArtist` TEXT NOT NULL,
                                `album` TEXT NOT NULL,
                                `trackNumber` INTEGER NOT NULL,
                                `durationMs` INTEGER NOT NULL,
                                `year` INTEGER NOT NULL,
                                `artworkPath` TEXT,
                                `fileSizeBytes` INTEGER NOT NULL,
                                `dateAdded` INTEGER NOT NULL,
                                `lastModified` INTEGER NOT NULL,
                                `audioFormat` TEXT NOT NULL,
                                `contentHash` TEXT,
                                `isAvailable` INTEGER NOT NULL,
                                `sourceType` TEXT NOT NULL,
                                `genresEditedByUser` INTEGER NOT NULL,
                                `metadataEditedByUser` INTEGER NOT NULL,
                                `rating` INTEGER NOT NULL DEFAULT 0,
                                `isFavorite` INTEGER NOT NULL DEFAULT 0
                            )
                            """.trimIndent()
                        )
                        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_songs_audioUri` ON `songs` (`audioUri`)")
                        db.execSQL("CREATE INDEX IF NOT EXISTS `index_songs_artist` ON `songs` (`artist`)")
                        db.execSQL("CREATE INDEX IF NOT EXISTS `index_songs_album` ON `songs` (`album`)")
                        db.execSQL("CREATE INDEX IF NOT EXISTS `index_songs_isAvailable` ON `songs` (`isAvailable`)")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `playlists` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `name` TEXT NOT NULL, `description` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, `modifiedAt` INTEGER NOT NULL, `playlistType` TEXT NOT NULL, `smartTagQuery` TEXT, `smartMatchAll` INTEGER NOT NULL, `artworkUri` TEXT, `sortPreference` TEXT NOT NULL, `smartRulesJson` TEXT)")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `playlist_songs` (`playlistId` INTEGER NOT NULL, `songId` INTEGER NOT NULL, `position` INTEGER NOT NULL, `dateAdded` INTEGER NOT NULL, PRIMARY KEY(`playlistId`, `songId`), FOREIGN KEY(`playlistId`) REFERENCES `playlists`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE, FOREIGN KEY(`songId`) REFERENCES `songs`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE)")
                        db.execSQL("CREATE INDEX IF NOT EXISTS `index_playlist_songs_playlistId_position` ON `playlist_songs` (`playlistId`, `position`)")
                        db.execSQL("CREATE INDEX IF NOT EXISTS `index_playlist_songs_songId` ON `playlist_songs` (`songId`)")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `tags` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `name` TEXT NOT NULL, `colorHex` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL)")
                        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_tags_name` ON `tags` (`name`)")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `song_tags` (`songId` INTEGER NOT NULL, `tagId` INTEGER NOT NULL, PRIMARY KEY(`songId`, `tagId`), FOREIGN KEY(`songId`) REFERENCES `songs`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE, FOREIGN KEY(`tagId`) REFERENCES `tags`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE)")
                        db.execSQL("CREATE INDEX IF NOT EXISTS `index_song_tags_songId` ON `song_tags` (`songId`)")
                        db.execSQL("CREATE INDEX IF NOT EXISTS `index_song_tags_tagId` ON `song_tags` (`tagId`)")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `genres` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `name` TEXT NOT NULL, `normalizedName` TEXT NOT NULL, `category` TEXT NOT NULL, `colorHex` INTEGER NOT NULL, `isCustom` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL)")
                        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_genres_normalizedName` ON `genres` (`normalizedName`)")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `song_genres` (`songId` INTEGER NOT NULL, `genreId` INTEGER NOT NULL, `addedAt` INTEGER NOT NULL, PRIMARY KEY(`songId`, `genreId`), FOREIGN KEY(`songId`) REFERENCES `songs`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE, FOREIGN KEY(`genreId`) REFERENCES `genres`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE)")
                        db.execSQL("CREATE INDEX IF NOT EXISTS `index_song_genres_songId` ON `song_genres` (`songId`)")
                        db.execSQL("CREATE INDEX IF NOT EXISTS `index_song_genres_genreId` ON `song_genres` (`genreId`)")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `album_default_genres` (`albumKey` TEXT NOT NULL, `genreId` INTEGER NOT NULL, PRIMARY KEY(`albumKey`, `genreId`), FOREIGN KEY(`genreId`) REFERENCES `genres`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE)")
                        db.execSQL("CREATE INDEX IF NOT EXISTS `index_album_default_genres_albumKey` ON `album_default_genres` (`albumKey`)")
                        db.execSQL("CREATE INDEX IF NOT EXISTS `index_album_default_genres_genreId` ON `album_default_genres` (`genreId`)")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `listening_sessions` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `songId` INTEGER, `songTitleSnapshot` TEXT NOT NULL, `artistSnapshot` TEXT NOT NULL, `albumSnapshot` TEXT NOT NULL, `genreSnapshot` TEXT NOT NULL, `sessionStart` INTEGER NOT NULL, `sessionEnd` INTEGER NOT NULL, `actualListenedMs` INTEGER NOT NULL, `completionStatus` TEXT NOT NULL, `playbackSource` TEXT NOT NULL, `endReason` TEXT NOT NULL DEFAULT 'UNKNOWN', `checkpointId` TEXT, `localDayKey` TEXT NOT NULL DEFAULT '', `utcOffsetMinutes` INTEGER NOT NULL DEFAULT 0, `isQualifiedPlay` INTEGER NOT NULL DEFAULT 0, `sourceType` TEXT NOT NULL DEFAULT 'OTHER', `sourcePlaylistId` INTEGER, `durationAtPlaybackMs` INTEGER NOT NULL DEFAULT 0, `localStartHour` INTEGER NOT NULL DEFAULT 0, `weekdayMon0` INTEGER NOT NULL DEFAULT 0, `seekCount` INTEGER NOT NULL DEFAULT 0, `totalSeekDistanceMs` INTEGER NOT NULL DEFAULT 0, `wasInterrupted` INTEGER NOT NULL DEFAULT 0, `isBackgroundPlayback` INTEGER NOT NULL DEFAULT 0, `isReplayed` INTEGER NOT NULL DEFAULT 0, FOREIGN KEY(`songId`) REFERENCES `songs`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL)")
                        db.execSQL("CREATE INDEX IF NOT EXISTS `index_listening_sessions_songId` ON `listening_sessions` (`songId`)")
                        db.execSQL("CREATE INDEX IF NOT EXISTS `index_listening_sessions_sessionStart` ON `listening_sessions` (`sessionStart`)")
                        db.execSQL("CREATE INDEX IF NOT EXISTS `index_listening_sessions_completionStatus` ON `listening_sessions` (`completionStatus`)")
                        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_listening_sessions_checkpointId` ON `listening_sessions` (`checkpointId`)")
                        db.execSQL("CREATE INDEX IF NOT EXISTS `index_listening_sessions_localDayKey` ON `listening_sessions` (`localDayKey`)")
                        db.execSQL("CREATE INDEX IF NOT EXISTS `index_listening_sessions_sourceType_sourcePlaylistId` ON `listening_sessions` (`sourceType`, `sourcePlaylistId`)")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `daily_listening_summaries` (`date` TEXT NOT NULL, `totalListenedMs` INTEGER NOT NULL, `qualifiedPlayCount` INTEGER NOT NULL, `uniqueSongsCount` INTEGER NOT NULL, `uniqueArtistsCount` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`date`))")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `active_session_checkpoint` (`id` INTEGER NOT NULL, `checkpointId` TEXT NOT NULL, `songId` INTEGER, `songTitleSnapshot` TEXT NOT NULL, `artistSnapshot` TEXT NOT NULL, `albumSnapshot` TEXT NOT NULL, `genreSnapshot` TEXT NOT NULL, `songDurationMs` INTEGER NOT NULL, `sessionWallStartMs` INTEGER NOT NULL, `accumulatedPlayMs` INTEGER NOT NULL, `lastUpdatedWallMs` INTEGER NOT NULL, `playbackSource` TEXT NOT NULL, `localDayKey` TEXT NOT NULL DEFAULT '', `utcOffsetMinutes` INTEGER NOT NULL DEFAULT 0, `sourceType` TEXT NOT NULL DEFAULT 'OTHER', `sourcePlaylistId` INTEGER, `durationAtPlaybackMs` INTEGER NOT NULL DEFAULT 0, `seekCount` INTEGER NOT NULL DEFAULT 0, `totalSeekDistanceMs` INTEGER NOT NULL DEFAULT 0, `isBackgroundPlayback` INTEGER NOT NULL DEFAULT 0, `isReplayed` INTEGER NOT NULL DEFAULT 0, PRIMARY KEY(`id`))")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `song_lyrics` (`songId` INTEGER NOT NULL, `associatedFileUri` TEXT, `associatedFileName` TEXT, `lyricsText` TEXT, `isSynchronized` INTEGER NOT NULL, `sourceType` TEXT NOT NULL, `offsetMs` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`songId`), FOREIGN KEY(`songId`) REFERENCES `songs`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE)")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `journal_entries` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `title` TEXT NOT NULL, `content` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, `mood` TEXT, `tagsCsv` TEXT NOT NULL, `rating` INTEGER NOT NULL, `songId` INTEGER, `songTitleSnapshot` TEXT, `artistSnapshot` TEXT, `albumSnapshot` TEXT, `albumKey` TEXT, FOREIGN KEY(`songId`) REFERENCES `songs`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL)")
                        db.execSQL("CREATE INDEX IF NOT EXISTS `index_journal_entries_songId` ON `journal_entries` (`songId`)")
                        db.execSQL("CREATE INDEX IF NOT EXISTS `index_journal_entries_createdAt` ON `journal_entries` (`createdAt`)")
                        db.execSQL("CREATE INDEX IF NOT EXISTS `index_journal_entries_albumKey` ON `journal_entries` (`albumKey`)")

                        db.execSQL(
                            """
                            INSERT INTO songs (id, audioUri, fileName, title, artist, albumArtist, album, trackNumber, durationMs, year, artworkPath, fileSizeBytes, dateAdded, lastModified, audioFormat, contentHash, isAvailable, sourceType, genresEditedByUser, metadataEditedByUser, rating, isFavorite)
                            VALUES (7, 'content://media/audio/7', 'v6.flac', 'V6 Track', 'Coltrane', 'Coltrane', 'A Love Supreme', 1, 240000, 1965, NULL, 8000000, 1000, 1000, 'FLAC', NULL, 1, 'MEDIASTORE', 0, 0, 5, 1)
                            """.trimIndent()
                        )
                    }

                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
                })
                .build()
        )
        helper.writableDatabase.close()
        helper.close()

        val migratedDb = Room.databaseBuilder(context, AppDatabase::class.java, dbName)
            .addMigrations(AppDatabase.MIGRATION_6_7, AppDatabase.MIGRATION_7_8, AppDatabase.MIGRATION_8_9)
            .allowMainThreadQueries()
            .build()

        try {
            val song = migratedDb.songDao().getSongById(7L)!!
            assertEquals("V6 Track", song.title)
            assertEquals("", song.folderPath)

            val savedQueueRepo = SavedQueueRepository(migratedDb.savedQueueDao(), migratedDb.songDao())
            val domainSong = song.toDomain()
            val queueId = savedQueueRepo.saveQueue("Late Night Jazz", listOf(domainSong), 0, "LIBRARY")
            val allQueues = savedQueueRepo.getAllSavedQueuesOnce()
            assertEquals(1, allQueues.size)
            assertEquals(queueId, allQueues.first().id)
            assertEquals("7", allQueues.first().songIdsCsv)
        } finally {
            migratedDb.close()
            context.deleteDatabase(dbName)
        }
    }

    @Test
    fun `folder path resolver normalizes paths and matches subfolder exclusion rules`() {
        assertEquals(
            "Music/Soul",
            FolderPathResolver.fromMediaStore("Music\\Soul/", null)
        )
        assertEquals(
            "Music/Recordings",
            FolderPathResolver.fromMediaStore(null, "/storage/emulated/0/Music/Recordings/voice.m4a")
        )
        assertEquals(
            "Music/Jazz/Live",
            FolderPathResolver.fromSafDocumentId("primary:Music/Jazz/Live/track.flac")
        )
        assertEquals("Live", FolderPathResolver.folderDisplayName("Music/Jazz/Live"))
        assertEquals(FolderPathResolver.ROOT_FOLDER_LABEL, FolderPathResolver.folderDisplayName(""))

        val excluded = setOf("WhatsApp/Media/WhatsApp Audio", "Music/Ringtones")
        assertTrue(FolderPathResolver.isFolderExcluded("whatsapp/media/whatsapp audio", excluded))
        assertTrue(FolderPathResolver.isFolderExcluded("Music/Ringtones/Alerts", excluded))
        assertFalse(FolderPathResolver.isFolderExcluded("Music/RingtonesRemix", excluded))
        assertFalse(FolderPathResolver.isFolderExcluded("Music/Soul", excluded))
    }

    @Test
    fun `unified search engine ranks exact title matches strips lrc timestamps and matches journal notes`() {
        val genre = GenreEntity(id = 10L, name = "Neo-Soul", normalizedName = "neo-soul", category = "R&B", colorHex = 0xFF00AAFF, isCustom = false)
        val tag = TagEntity(id = 20L, name = "midnight", colorHex = 0xFFFFAA00, createdAt = 1L)
        val song1 = SongEntity(
            id = 1L,
            audioUri = "file:///1.flac",
            fileName = "01_golden.flac",
            title = "Midnight",
            artist = "Jazzy Jeff",
            albumArtist = "Jazzy Jeff",
            album = "After Hours",
            trackNumber = 1,
            durationMs = 210_000L,
            year = 2022,
            fileSizeBytes = 1000L,
            dateAdded = 100L,
            lastModified = 100L,
            audioFormat = "FLAC"
        ).toDomain(tags = listOf(tag), genres = listOf(genre))
        val song2 = SongEntity(
            id = 2L,
            audioUri = "file:///2.mp3",
            fileName = "02_drive.mp3",
            title = "City Drive",
            artist = "Midnight Express",
            albumArtist = "Midnight Express",
            album = "Neon Tape",
            trackNumber = 2,
            durationMs = 190_000L,
            year = 2021,
            fileSizeBytes = 1000L,
            dateAdded = 100L,
            lastModified = 100L,
            audioFormat = "MP3"
        ).toDomain()

        val playlists = listOf(PlaylistModel(PlaylistEntity(id = 5L, name = "Midnight Drive"), songCount = 2))
        val lyrics = listOf(
            SongLyricsEntity(
                songId = 2L,
                lyricsText = "[ti:City Drive]\n[00:12.34] Driving under midnight neon skies",
                isSynchronized = true,
                sourceType = SongLyricsEntity.SOURCE_AUTO_EXTERNAL
            )
        )
        val journal = listOf(
            JournalEntryEntity(
                id = 3L,
                title = "Rainy walk",
                content = "Listened on a quiet midnight train.",
                mood = "Reflective",
                tagsCsv = "night,walk",
                songId = 1L,
                songTitleSnapshot = "Midnight",
                artistSnapshot = "Jazzy Jeff"
            )
        )

        val results = UnifiedSearchEngine.search(
            query = "midnight",
            songs = listOf(song2, song1),
            playlists = playlists,
            genres = listOf(genre),
            tags = listOf(tag),
            lyrics = lyrics,
            journalEntries = journal
        )

        assertEquals(2, results.tracks.size)
        assertEquals(1L, results.tracks.first().id) // Exact title beats artist match
        assertEquals(1, results.artists.size)
        assertEquals(1, results.playlists.size)
        assertEquals(1, results.tags.size)
        assertEquals(1, results.lyricsMatches.size)
        assertEquals("Driving under midnight neon skies", results.lyricsMatches.first().snippet)
        assertEquals(1, results.journalMatches.size)
    }

    @Test
    fun `equalizer presets and manager handle unsupported hardware safely and persist levels`() = runBlocking {
        val manager = AudioEffectsManager(settingsRepository)
        manager.attachToAudioSession(42)

        val bassPreset = AudioEffectsState.computePresetLevels(AudioEffectsState.PRESET_BASS_BOOST, 5, -1500, 1500)
        assertEquals(5, bassPreset.size)
        assertEquals(600, bassPreset.first())

        manager.selectPreset(AudioEffectsState.PRESET_VOCAL)
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        manager.setBandLevel(0, 9999) // Should clamp to max 1500 and switch to Custom
        manager.setBassBoostStrength(750)
        manager.setLoudnessGain(400)
        repeat(40) {
            delay(40)
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            val cur = settingsRepository.getSettingsOnce()
            if (cur.eqEnabled && cur.loudnessGainMb == 400 && cur.bassBoostStrength == 750 &&
                cur.eqPresetName == AudioEffectsState.PRESET_CUSTOM && cur.eqBandLevelsMb.firstOrNull() == 1500
            ) return@repeat
        }

        val savedSettings = settingsRepository.getSettingsOnce()
        assertTrue(savedSettings.eqEnabled)
        assertEquals(AudioEffectsState.PRESET_CUSTOM, savedSettings.eqPresetName)
        assertEquals(1500, savedSettings.eqBandLevelsMb.first())
        assertEquals(750, savedSettings.bassBoostStrength)
        assertEquals(400, savedSettings.loudnessGainMb)

        manager.resetToFlat()
        repeat(30) {
            delay(40)
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            val cur = settingsRepository.getSettingsOnce()
            if (cur.eqPresetName == AudioEffectsState.PRESET_FLAT && cur.loudnessGainMb == 0) return@repeat
        }
        val afterReset = settingsRepository.getSettingsOnce()
        assertEquals(AudioEffectsState.PRESET_FLAT, afterReset.eqPresetName)
        assertTrue(afterReset.eqBandLevelsMb.all { it == 0 })
        assertEquals(0, afterReset.bassBoostStrength)
        assertEquals(0, afterReset.loudnessGainMb)
        manager.release()
    }

    @Test
    fun `saved queues roundtrip through backup v3 and support older backups without savedQueues`() = runBlocking {
        val id1 = seedSong("content://media/audio/101", "Track Alpha")
        val id2 = seedSong("content://media/audio/102", "Track Beta")
        val songs = db.songDao().getAllSongsWithRelationsOnce().map { it.song.toDomain(it.tags, it.genres) }

        val savedQueueRepo = SavedQueueRepository(db.savedQueueDao(), db.songDao())
        savedQueueRepo.saveQueue("Morning Coffee", songs, 1, "LIBRARY")

        val backupManager = BackupManager(context, db, settingsRepository)
        val payload = backupManager.buildBackupPayload()
        assertEquals(1, payload.savedQueues.size)
        assertEquals("Morning Coffee", payload.savedQueues.first().name)

        // Verify backward compatibility with older v3 JSON missing "savedQueues" field
        val legacyJson = """{"schemaVersion":3,"exportedAt":1000,"playlists":[]}"""
        val decodedLegacy = json.decodeFromString<PersonalMusicBackup>(legacyJson)
        assertTrue(decodedLegacy.savedQueues.isEmpty())

        // Delete queue row, restore payload via REPLACE/MERGE and verify remapping
        db.savedQueueDao().clearAllQueues()
        assertTrue(savedQueueRepo.getAllSavedQueuesOnce().isEmpty())

        val restoreJson = json.encodeToString(payload)
        val tmpFile = File(context.cacheDir, "test_backup_saved_queues.json")
        try {
            tmpFile.writeText(restoreJson)
            val fileUri = Uri.fromFile(tmpFile)
            val preview = backupManager.previewBackupFromUri(fileUri)
            assertEquals(1, preview.savedQueuesCount)

            val result = backupManager.importBackupFromUri(fileUri, RestoreMode.MERGE)
            assertEquals(1, result.savedQueuesRestored)
            val restoredQueues = savedQueueRepo.getAllSavedQueuesOnce()
            assertEquals(1, restoredQueues.size)
            assertEquals("$id1,$id2", restoredQueues.first().songIdsCsv)
            assertEquals(1, restoredQueues.first().currentIndex)
        } finally {
            tmpFile.delete()
        }
    }

    @Test
    fun `sleep timer fade curve and widget display state format expected values`() {
        assertEquals(1.0f, PlaybackController.computeSleepTimerFadeVolume(12_000L, fadeEnabled = true), 0.001f)
        assertEquals(1.0f, PlaybackController.computeSleepTimerFadeVolume(2_500L, fadeEnabled = false), 0.001f)
        val midFade = PlaybackController.computeSleepTimerFadeVolume(2_500L, fadeEnabled = true)
        assertEquals(0.525f, midFade, 0.01f)
        assertEquals(0.05f, PlaybackController.computeSleepTimerFadeVolume(0L, fadeEnabled = true), 0.001f)

        val idle = PlaybackWidgetProvider.buildDisplayState(null, null, null, false)
        assertEquals("Personal Music", idle.title)
        assertFalse(idle.isPlaying)

        val active = PlaybackWidgetProvider.buildDisplayState("So What", "Miles Davis", "Kind of Blue", true)
        assertEquals("So What", active.title)
        assertEquals("Miles Davis · Kind of Blue", active.subtitle)
        assertTrue(active.isPlaying)
    }

    @Test
    fun `settings repository records and caps recent search queries offline`() = runBlocking {
        settingsRepository.clearRecentSearchQueries()
        settingsRepository.recordRecentSearchQuery("a") // < 2 chars ignored
        assertTrue(settingsRepository.getSettingsOnce().recentSearchQueries.isEmpty())

        for (i in 1..12) {
            settingsRepository.recordRecentSearchQuery("Query $i")
        }
        val recent = settingsRepository.getSettingsOnce().recentSearchQueries
        assertEquals(10, recent.size)
        assertEquals("Query 12", recent.first())
    }
}
