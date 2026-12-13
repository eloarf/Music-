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
import com.example.data.model.UserSettings
import com.example.data.model.toDomain
import com.example.data.repository.SavedQueueRepository
import com.example.data.repository.SettingsRepository
import com.example.data.scanner.FolderPathResolver
import com.example.data.search.UnifiedSearchEngine
import com.example.playback.AudioEffectsManager
import com.example.playback.AudioEffectsState
import com.example.playback.NativeAudioEffectProvider
import com.example.playback.NativeBassBoostHandle
import com.example.playback.NativeEqualizerHandle
import com.example.playback.NativeLoudnessEnhancerHandle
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
            .addMigrations(AppDatabase.MIGRATION_6_7, AppDatabase.MIGRATION_7_8, AppDatabase.MIGRATION_8_9, AppDatabase.MIGRATION_9_10)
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

    private suspend fun resetAudioPreferences() {
        settingsRepository.updateSettings {
            it.copy(
                eqEnabled = false,
                eqPresetName = AudioEffectsState.PRESET_FLAT,
                eqBandLevelsMb = emptyList(),
                bassBoostStrength = 0,
                loudnessGainMb = 0
            )
        }
    }

    private suspend fun awaitSettings(predicate: (UserSettings) -> Boolean): UserSettings {
        var attempts = 0
        while (attempts < 120) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            val cur = settingsRepository.getSettingsOnce()
            if (predicate(cur)) return cur
            delay(25)
            attempts++
        }
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        return settingsRepository.getSettingsOnce()
    }

    private suspend fun awaitManagerState(
        manager: AudioEffectsManager,
        predicate: (AudioEffectsState) -> Boolean
    ): AudioEffectsState {
        var attempts = 0
        while (attempts < 120) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            val cur = manager.state.value
            if (predicate(cur)) return cur
            delay(25)
            attempts++
        }
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        return manager.state.value
    }

    @Test
    fun `equalizer presets and manager handle unsupported hardware safely and persist levels`() = runBlocking {
        resetAudioPreferences()
        val manager = AudioEffectsManager(settingsRepository)
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        manager.attachToAudioSession(42)

        assertFalse(manager.state.value.isSupported)
        assertFalse(manager.state.value.isHardwareActive)

        val bassPreset = AudioEffectsState.computePresetLevels(AudioEffectsState.PRESET_BASS_BOOST, 5, -1500, 1500)
        assertEquals(5, bassPreset.size)
        assertEquals(600, bassPreset.first())

        manager.selectPreset(AudioEffectsState.PRESET_VOCAL)
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        manager.setBandLevel(0, 9999) // Should clamp to max 1500 and switch to Custom
        manager.setBassBoostStrength(750)
        manager.setLoudnessGain(400)

        val savedSettings = awaitSettings { cur ->
            cur.eqEnabled &&
                cur.loudnessGainMb == 400 &&
                cur.bassBoostStrength == 750 &&
                cur.eqPresetName == AudioEffectsState.PRESET_CUSTOM &&
                cur.eqBandLevelsMb.firstOrNull() == 1500
        }
        assertTrue(savedSettings.eqEnabled)
        assertEquals(AudioEffectsState.PRESET_CUSTOM, savedSettings.eqPresetName)
        assertEquals(1500, savedSettings.eqBandLevelsMb.first())
        assertEquals(750, savedSettings.bassBoostStrength)
        assertEquals(400, savedSettings.loudnessGainMb)
        assertFalse(manager.state.value.isSupported)
        assertFalse(manager.state.value.isHardwareActive)

        manager.resetToFlat()
        val afterReset = awaitSettings { cur ->
            cur.eqPresetName == AudioEffectsState.PRESET_FLAT &&
                cur.eqBandLevelsMb.all { it == 0 } &&
                cur.bassBoostStrength == 0 &&
                cur.loudnessGainMb == 0
        }
        assertEquals(AudioEffectsState.PRESET_FLAT, afterReset.eqPresetName)
        assertTrue(afterReset.eqBandLevelsMb.all { it == 0 })
        assertEquals(0, afterReset.bassBoostStrength)
        assertEquals(0, afterReset.loudnessGainMb)
        manager.release()
    }

    @Test
    fun `equalizer applies all supported presets switches presets updates bands and drives supported hardware`() = runBlocking {
        resetAudioPreferences()
        val appliedBands = mutableMapOf<Int, Int>()
        var hardwareEqEnabled = false
        var hardwareBassStrength = -1
        var hardwareLoudnessGain = -1
        var eqReleased = false

        val fakeProvider = object : NativeAudioEffectProvider {
            override fun createEqualizer(audioSessionId: Int): NativeEqualizerHandle = object : NativeEqualizerHandle {
                override val numberOfBands: Int = 5
                override val bandLevelRange: Pair<Int, Int> = -1200 to 1200
                override fun getCenterFreqMilliHz(band: Int): Int = listOf(60, 230, 910, 3600, 14000)[band] * 1000
                override fun setEnabled(enabled: Boolean) {
                    hardwareEqEnabled = enabled
                }
                override fun setBandLevel(band: Int, levelMb: Int) {
                    appliedBands[band] = levelMb
                }
                override fun release() {
                    eqReleased = true
                }
            }

            override fun createBassBoost(audioSessionId: Int): NativeBassBoostHandle = object : NativeBassBoostHandle {
                override val strengthSupported: Boolean = true
                override fun setEnabled(enabled: Boolean) = Unit
                override fun setStrength(strength: Int) {
                    hardwareBassStrength = strength
                }
                override fun release() = Unit
            }

            override fun createLoudnessEnhancer(audioSessionId: Int): NativeLoudnessEnhancerHandle = object : NativeLoudnessEnhancerHandle {
                override fun setEnabled(enabled: Boolean) = Unit
                override fun setTargetGain(gainMb: Int) {
                    hardwareLoudnessGain = gainMb
                }
                override fun release() = Unit
            }
        }

        val manager = AudioEffectsManager(settingsRepository, fakeProvider)
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        manager.attachToAudioSession(77)

        assertTrue(manager.state.value.isSupported)
        assertFalse(manager.state.value.isHardwareActive) // Still disabled initially
        assertEquals(-1200, manager.state.value.minBandLevelMb)
        assertEquals(1200, manager.state.value.maxBandLevelMb)

        // Apply every built-in preset, verify levels are valid in hardware range and persisted
        AudioEffectsState.BUILT_IN_PRESETS.forEach { preset ->
            manager.selectPreset(preset)
            val expectedLevels = AudioEffectsState.computePresetLevels(preset, 5, -1200, 1200)
            assertEquals(preset, manager.state.value.presetName)
            assertTrue(manager.state.value.isHardwareActive)
            assertTrue(hardwareEqEnabled)
            assertEquals(expectedLevels, manager.state.value.bandLevelsMb)
            assertTrue(manager.state.value.bandLevelsMb.all { it in -1200..1200 })
            expectedLevels.forEachIndexed { idx, lvl -> assertEquals(lvl, appliedBands[idx]) }

            val persisted = awaitSettings { it.eqPresetName == preset && it.eqEnabled && it.eqBandLevelsMb == expectedLevels }
            assertEquals(preset, persisted.eqPresetName)
            assertEquals(expectedLevels, persisted.eqBandLevelsMb)
        }

        // Switch from Acoustic to Electronic, then change band 2 manually -> switches to Custom keeping other preset bands
        manager.selectPreset(AudioEffectsState.PRESET_ACOUSTIC)
        manager.selectPreset(AudioEffectsState.PRESET_ELECTRONIC)
        val electronicLevels = AudioEffectsState.computePresetLevels(AudioEffectsState.PRESET_ELECTRONIC, 5, -1200, 1200)
        manager.setBandLevel(2, 500)
        manager.setBassBoostStrength(620)
        manager.setLoudnessGain(310)

        val customSaved = awaitSettings {
            it.eqPresetName == AudioEffectsState.PRESET_CUSTOM &&
                it.eqBandLevelsMb.getOrNull(2) == 500 &&
                it.bassBoostStrength == 620 &&
                it.loudnessGainMb == 310
        }
        assertEquals(listOf(electronicLevels[0], electronicLevels[1], 500, electronicLevels[3], electronicLevels[4]), customSaved.eqBandLevelsMb)
        assertEquals(620, hardwareBassStrength)
        assertEquals(310, hardwareLoudnessGain)

        manager.release()
        assertTrue(eqReleased)
        assertFalse(manager.state.value.isHardwareActive)
    }

    @Test
    fun `equalizer handles invalid hardware capabilities init failures and restores stored settings across recreation`() = runBlocking {
        resetAudioPreferences()

        // Seed non-default saved preferences BEFORE attaching unsupported/failing hardware
        val savedLevels = listOf(400, 200, -100, 150, 350)
        settingsRepository.updateSettings {
            it.copy(
                eqEnabled = true,
                eqPresetName = AudioEffectsState.PRESET_CUSTOM,
                eqBandLevelsMb = savedLevels,
                bassBoostStrength = 550,
                loudnessGainMb = 250
            )
        }

        var invalidHandleReleased = false
        val zeroBandProvider = object : NativeAudioEffectProvider {
            override fun createEqualizer(audioSessionId: Int): NativeEqualizerHandle = object : NativeEqualizerHandle {
                override val numberOfBands: Int = 0
                override val bandLevelRange: Pair<Int, Int>? = null
                override fun getCenterFreqMilliHz(band: Int): Int = 0
                override fun setEnabled(enabled: Boolean) = Unit
                override fun setBandLevel(band: Int, levelMb: Int) = Unit
                override fun release() {
                    invalidHandleReleased = true
                }
            }
            override fun createBassBoost(audioSessionId: Int): NativeBassBoostHandle {
                throw UnsupportedOperationException("No BassBoost")
            }
            override fun createLoudnessEnhancer(audioSessionId: Int): NativeLoudnessEnhancerHandle {
                throw RuntimeException("No LoudnessEnhancer")
            }
        }

        val firstManager = AudioEffectsManager(settingsRepository, zeroBandProvider)
        awaitManagerState(firstManager) { it.enabled && it.bandLevelsMb == savedLevels }

        firstManager.attachToAudioSession(88)
        assertTrue(invalidHandleReleased)
        assertFalse(firstManager.state.value.isSupported)
        assertFalse(firstManager.state.value.isHardwareActive)
        assertTrue(firstManager.state.value.enabled)
        assertEquals(savedLevels, firstManager.state.value.bandLevelsMb)

        // Apply another preset & manual tweak even though hardware reported no support
        firstManager.selectPreset(AudioEffectsState.PRESET_LATE_NIGHT)
        firstManager.setBandLevel(4, 275)
        val lateNight = AudioEffectsState.computePresetLevels(AudioEffectsState.PRESET_LATE_NIGHT, 5, -1500, 1500)
        val expectedCustom = lateNight.toMutableList().apply { set(4, 275) }
        awaitSettings {
            it.eqPresetName == AudioEffectsState.PRESET_CUSTOM && it.eqBandLevelsMb == expectedCustom
        }
        firstManager.release()

        // Throwing hardware provider must not crash or corrupt saved preferences on recreation
        val throwingProvider = object : NativeAudioEffectProvider {
            override fun createEqualizer(audioSessionId: Int): NativeEqualizerHandle {
                throw RuntimeException("Native init failed")
            }
            override fun createBassBoost(audioSessionId: Int): NativeBassBoostHandle {
                throw RuntimeException("Native init failed")
            }
            override fun createLoudnessEnhancer(audioSessionId: Int): NativeLoudnessEnhancerHandle {
                throw RuntimeException("Native init failed")
            }
        }

        val recreatedManager = AudioEffectsManager(settingsRepository, throwingProvider)
        awaitManagerState(recreatedManager) { it.enabled && it.bandLevelsMb == expectedCustom }
        recreatedManager.attachToAudioSession(99)

        val restored = recreatedManager.state.value
        assertFalse(restored.isSupported)
        assertFalse(restored.isHardwareActive)
        assertTrue(restored.enabled)
        assertEquals(AudioEffectsState.PRESET_CUSTOM, restored.presetName)
        assertEquals(expectedCustom, restored.bandLevelsMb)
        assertEquals(550, restored.bassBoostStrength)
        assertEquals(250, restored.loudnessGainMb)

        val diskSettings = settingsRepository.getSettingsOnce()
        assertEquals(AudioEffectsState.PRESET_CUSTOM, diskSettings.eqPresetName)
        assertEquals(expectedCustom, diskSettings.eqBandLevelsMb)
        assertEquals(550, diskSettings.bassBoostStrength)
        assertEquals(250, diskSettings.loudnessGainMb)
        recreatedManager.release()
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
