package com.example

import android.content.Context
import android.net.Uri
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.example.analytics.WrappedPeriod
import com.example.analytics.WrappedReportGenerator
import com.example.backup.BackupManager
import com.example.backup.RestoreMode
import com.example.data.database.AppDatabase
import com.example.data.database.entity.ListeningSessionEntity
import com.example.data.database.entity.SongEntity
import com.example.data.database.entity.SongLyricsEntity
import com.example.data.model.toDomain
import com.example.data.repository.AnalyticsRepository
import com.example.data.repository.GenreOperationResult
import com.example.data.repository.GenreRepository
import com.example.data.repository.JournalRepository
import com.example.data.repository.LyricsRepository
import com.example.data.repository.MusicRepository
import com.example.data.repository.PlaylistRepository
import com.example.data.repository.SettingsRepository
import com.example.data.repository.TagRepository
import com.example.playlists.RuleMatchMode
import com.example.playlists.SmartPlaylistRuleSet
import com.example.themes.AppThemeConfig
import com.example.themes.ArtworkPresentation
import com.example.themes.FontOption
import com.example.themes.NowPlayingStyle
import com.example.themes.ThemeFamily
import com.example.themes.ThemePresets
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import java.io.File
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ExampleRobolectricTest {

    private lateinit var context: Context
    private lateinit var db: AppDatabase

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun teardown() {
        db.close()
    }

    @Test
    fun `read string from context`() {
        val appName = context.getString(R.string.app_name)
        assertEquals("Personal Music", appName)
    }

    @Test
    fun `theme presets cover all four design families`() {
        ThemeFamily.entries.forEach { family ->
            val presets = ThemePresets.byFamily(family)
            assertTrue("Expected presets for $family", presets.size >= 3)
        }
    }

    @Test
    fun `smart hashtag playlist matches tagged songs and deleting song preserves history`() = runBlocking {
        val songDao = db.songDao()
        val genreDao = db.genreDao()
        val tagRepo = TagRepository(db.tagDao())
        val genreRepo = GenreRepository(genreDao, songDao)
        val playlistRepo = PlaylistRepository(db.playlistDao(), songDao)
        val analyticsRepo = AnalyticsRepository(db.listeningDao(), songDao, genreDao)
        val musicRepo = MusicRepository(songDao)

        val songId = songDao.insertSong(
            SongEntity(
                audioUri = "content://media/external/audio/media/42",
                fileName = "midnight_drive.flac",
                title = "Midnight Drive",
                artist = "Synth Lab",
                albumArtist = "Synth Lab",
                album = "Neon Tape",
                trackNumber = 1,
                durationMs = 210_000L,
                year = 2024,
                fileSizeBytes = 24_000_000L,
                dateAdded = 1000L,
                lastModified = 1000L,
                audioFormat = "FLAC"
            )
        )

        // New song starts with 0 genres by default
        assertTrue(genreDao.getGenresForSongOnce(songId).isEmpty())

        genreRepo.setSongGenresByNames(songId, listOf("Electronic", "Synthwave"))
        tagRepo.toggleTagForSong(songId, "nightdrive")
        val smartId = playlistRepo.createSmartPlaylist(
            name = "Late Night",
            description = "Smart tag mix",
            tags = listOf("nightdrive"),
            matchAll = true
        )

        val matched = playlistRepo.observeSongsForPlaylist(smartId).first()
        assertEquals(1, matched.size)
        assertEquals("Midnight Drive", matched.first().title)
        assertEquals(2, matched.first().genres.size)
        assertEquals(1, matched.first().tags.size)

        analyticsRepo.recordSession(
            ListeningSessionEntity(
                songId = songId,
                songTitleSnapshot = "Midnight Drive",
                artistSnapshot = "Synth Lab",
                albumSnapshot = "Neon Tape",
                genreSnapshot = "Electronic, Synthwave",
                sessionStart = System.currentTimeMillis() - 180_000L,
                sessionEnd = System.currentTimeMillis(),
                actualListenedMs = 180_000L,
                completionStatus = ListeningSessionEntity.STATUS_COMPLETED,
                playbackSource = "LIBRARY"
            )
        )

        // Mark unavailable -> preserved in DB
        musicRepo.markSongAvailability(songId, false)
        assertFalse(songDao.getSongById(songId)!!.isAvailable)

        // Delete song -> listening session history remains intact via SET_NULL + snapshots!
        musicRepo.deleteSongFromLibrary(songId)
        val report = WrappedReportGenerator(db.listeningDao(), songDao, db.tagDao(), genreDao)
            .generate(WrappedPeriod.AllTime)
        assertTrue(report.hasData)
        assertEquals(1, report.qualifiedPlays)
        assertEquals("Midnight Drive", report.topSongs.first().name)
    }

    @Test
    fun `genre repository enforces normalized uniqueness, hashtag independence, safe delete, and user edit protection`() = runBlocking {
        val songDao = db.songDao()
        val genreDao = db.genreDao()
        val genreRepo = GenreRepository(genreDao, songDao)
        val tagRepo = TagRepository(db.tagDao())
        val analyticsRepo = AnalyticsRepository(db.listeningDao(), songDao, genreDao)

        // Create custom genre and check case/whitespace duplicate guard
        val created = genreRepo.createCustomGenre("Ethiopian Psychedelic Soul", 0xFF6C63FF)
        assertTrue(created is GenreOperationResult.Success)
        val duplicate = genreRepo.createCustomGenre("  ethiopian   psychedelic soul ", 0xFFE94E8A)
        assertTrue(duplicate is GenreOperationResult.Error)

        // Reject placeholder genres
        assertTrue(genreRepo.createCustomGenre("Unknown Genre", 0xFF6C63FF) is GenreOperationResult.Error)
        assertNull(genreRepo.createOrGetGenre("Other"))

        val songId = songDao.insertSong(
            SongEntity(
                audioUri = "content://media/external/audio/media/99",
                fileName = "tezeta.flac",
                title = "Tezeta",
                artist = "Mulatu Astatke",
                albumArtist = "Mulatu Astatke",
                album = "Ethiopiques",
                trackNumber = 2,
                durationMs = 240_000L,
                year = 1972,
                fileSizeBytes = 18_000_000L,
                dateAdded = 2000L,
                lastModified = 2000L,
                audioFormat = "FLAC"
            )
        )

        // Album default genres apply to unedited track
        genreRepo.setAlbumDefaultGenres("Ethiopiques", listOf("Ethio-Jazz", "Jazz"), applyToTracksWithoutManualOverride = true)
        assertEquals(setOf("Ethio-Jazz", "Jazz"), genreDao.getGenresForSongOnce(songId).map { it.name }.toSet())

        // User edits song genres -> marks genresEditedByUser = true
        genreRepo.setSongGenresByNames(songId, listOf("Ethiopian Psychedelic Soul", "Ethio-Jazz"))
        assertTrue(songDao.getSongById(songId)!!.genresEditedByUser)

        // Hashtags stay completely separate from genres
        tagRepo.toggleTagForSong(songId, "night")
        val withRel = songDao.getSongWithRelationsById(songId)!!
        assertEquals(listOf("night"), withRel.tags.map { it.name })
        assertEquals(2, withRel.genres.size)

        // Rescan attempting to attach embedded genres or reapply album defaults must NOT overwrite user edit
        genreRepo.attachEmbeddedGenresIfUnedited(songId, listOf("Pop"))
        genreRepo.applyAlbumDefaultsToSongIfUnset(songId, "Ethiopiques")
        genreRepo.setAlbumDefaultGenres("Ethiopiques", listOf("Soul"), applyToTracksWithoutManualOverride = true)
        assertEquals(
            setOf("Ethiopian Psychedelic Soul", "Ethio-Jazz"),
            genreDao.getGenresForSongOnce(songId).map { it.name }.toSet()
        )

        // Record a listening session then delete one genre -> song and session MUST survive!
        analyticsRepo.recordSession(
            ListeningSessionEntity(
                songId = songId,
                songTitleSnapshot = "Tezeta",
                artistSnapshot = "Mulatu Astatke",
                albumSnapshot = "Ethiopiques",
                genreSnapshot = "Ethiopian Psychedelic Soul, Ethio-Jazz",
                sessionStart = 10_000L,
                sessionEnd = 130_000L,
                actualListenedMs = 120_000L,
                completionStatus = ListeningSessionEntity.STATUS_COMPLETED
            )
        )
        val customGenreId = (created as GenreOperationResult.Success).genre.id
        genreRepo.deleteGenre(customGenreId)

        assertTrue(songDao.getSongById(songId) != null)
        assertEquals(1, db.listeningDao().getAllSessionsOnce().size)
        assertEquals(listOf("Ethio-Jazz"), genreDao.getGenresForSongOnce(songId).map { it.name })
        assertEquals(listOf("night"), songDao.getSongWithRelationsById(songId)!!.tags.map { it.name })
    }

    @Test
    fun `migration 1 to 2 preserves all user data, converts valid genres, and leaves placeholders empty`() = runBlocking {
        val dbName = "migration_v1_to_v2_test.db"
        context.deleteDatabase(dbName)

        // Create authentic Room v1 SQLite schema & seed data
        val helper: SupportSQLiteOpenHelper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(dbName)
                .callback(object : SupportSQLiteOpenHelper.Callback(1) {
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
                                `genre` TEXT NOT NULL,
                                `year` INTEGER NOT NULL,
                                `artworkPath` TEXT,
                                `fileSizeBytes` INTEGER NOT NULL,
                                `dateAdded` INTEGER NOT NULL,
                                `lastModified` INTEGER NOT NULL,
                                `audioFormat` TEXT NOT NULL,
                                `contentHash` TEXT,
                                `isAvailable` INTEGER NOT NULL,
                                `sourceType` TEXT NOT NULL
                            )
                            """.trimIndent()
                        )
                        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_songs_audioUri` ON `songs` (`audioUri`)")
                        db.execSQL("CREATE INDEX IF NOT EXISTS `index_songs_artist` ON `songs` (`artist`)")
                        db.execSQL("CREATE INDEX IF NOT EXISTS `index_songs_album` ON `songs` (`album`)")
                        db.execSQL("CREATE INDEX IF NOT EXISTS `index_songs_isAvailable` ON `songs` (`isAvailable`)")

                        db.execSQL(
                            """
                            CREATE TABLE IF NOT EXISTS `playlists` (
                                `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                                `name` TEXT NOT NULL,
                                `description` TEXT NOT NULL,
                                `createdAt` INTEGER NOT NULL,
                                `modifiedAt` INTEGER NOT NULL,
                                `playlistType` TEXT NOT NULL,
                                `smartTagQuery` TEXT,
                                `smartMatchAll` INTEGER NOT NULL,
                                `artworkUri` TEXT,
                                `sortPreference` TEXT NOT NULL
                            )
                            """.trimIndent()
                        )
                        db.execSQL(
                            """
                            CREATE TABLE IF NOT EXISTS `playlist_songs` (
                                `playlistId` INTEGER NOT NULL,
                                `songId` INTEGER NOT NULL,
                                `position` INTEGER NOT NULL,
                                `dateAdded` INTEGER NOT NULL,
                                PRIMARY KEY(`playlistId`, `songId`),
                                FOREIGN KEY(`playlistId`) REFERENCES `playlists`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE,
                                FOREIGN KEY(`songId`) REFERENCES `songs`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                            )
                            """.trimIndent()
                        )
                        db.execSQL("CREATE INDEX IF NOT EXISTS `index_playlist_songs_playlistId_position` ON `playlist_songs` (`playlistId`, `position`)")
                        db.execSQL("CREATE INDEX IF NOT EXISTS `index_playlist_songs_songId` ON `playlist_songs` (`songId`)")

                        db.execSQL(
                            """
                            CREATE TABLE IF NOT EXISTS `tags` (
                                `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                                `name` TEXT NOT NULL,
                                `colorHex` INTEGER NOT NULL,
                                `createdAt` INTEGER NOT NULL
                            )
                            """.trimIndent()
                        )
                        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_tags_name` ON `tags` (`name`)")

                        db.execSQL(
                            """
                            CREATE TABLE IF NOT EXISTS `song_tags` (
                                `songId` INTEGER NOT NULL,
                                `tagId` INTEGER NOT NULL,
                                PRIMARY KEY(`songId`, `tagId`),
                                FOREIGN KEY(`songId`) REFERENCES `songs`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE,
                                FOREIGN KEY(`tagId`) REFERENCES `tags`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                            )
                            """.trimIndent()
                        )
                        db.execSQL("CREATE INDEX IF NOT EXISTS `index_song_tags_songId` ON `song_tags` (`songId`)")
                        db.execSQL("CREATE INDEX IF NOT EXISTS `index_song_tags_tagId` ON `song_tags` (`tagId`)")

                        db.execSQL(
                            """
                            CREATE TABLE IF NOT EXISTS `listening_sessions` (
                                `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                                `songId` INTEGER,
                                `songTitleSnapshot` TEXT NOT NULL,
                                `artistSnapshot` TEXT NOT NULL,
                                `albumSnapshot` TEXT NOT NULL,
                                `genreSnapshot` TEXT NOT NULL,
                                `sessionStart` INTEGER NOT NULL,
                                `sessionEnd` INTEGER NOT NULL,
                                `actualListenedMs` INTEGER NOT NULL,
                                `completionStatus` TEXT NOT NULL,
                                `playbackSource` TEXT NOT NULL,
                                FOREIGN KEY(`songId`) REFERENCES `songs`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL
                            )
                            """.trimIndent()
                        )
                        db.execSQL("CREATE INDEX IF NOT EXISTS `index_listening_sessions_songId` ON `listening_sessions` (`songId`)")
                        db.execSQL("CREATE INDEX IF NOT EXISTS `index_listening_sessions_sessionStart` ON `listening_sessions` (`sessionStart`)")
                        db.execSQL("CREATE INDEX IF NOT EXISTS `index_listening_sessions_completionStatus` ON `listening_sessions` (`completionStatus`)")

                        db.execSQL(
                            """
                            CREATE TABLE IF NOT EXISTS `daily_listening_summaries` (
                                `date` TEXT NOT NULL,
                                `totalListenedMs` INTEGER NOT NULL,
                                `qualifiedPlayCount` INTEGER NOT NULL,
                                `uniqueSongsCount` INTEGER NOT NULL,
                                `uniqueArtistsCount` INTEGER NOT NULL,
                                `updatedAt` INTEGER NOT NULL,
                                PRIMARY KEY(`date`)
                            )
                            """.trimIndent()
                        )

                        // Insert 5 v1 songs with varied genre metadata including placeholders
                        fun insertV1Song(id: Long, title: String, genre: String) {
                            db.execSQL(
                                """
                                INSERT INTO songs (
                                    id, audioUri, fileName, title, artist, albumArtist, album,
                                    trackNumber, durationMs, genre, year, artworkPath, fileSizeBytes,
                                    dateAdded, lastModified, audioFormat, contentHash, isAvailable, sourceType
                                ) VALUES (
                                    $id, 'content://media/audio/$id', 'track_$id.mp3', '$title', 'Artist', 'Artist', 'Album',
                                    $id, 180000, '$genre', 2024, NULL, 5000000,
                                    1000, 1000, 'MP3', NULL, 1, 'MEDIASTORE'
                                )
                                """.trimIndent()
                            )
                        }
                        insertV1Song(1L, "Track Electronic", "Electronic")
                        insertV1Song(2L, "Track Dual", "Alternative R&B; Neo-Soul")
                        insertV1Song(3L, "Track Unknown", "Unknown Genre")
                        insertV1Song(4L, "Track Other", "Other")
                        insertV1Song(5L, "Track Blank", "")

                        db.execSQL(
                            """
                            INSERT INTO playlists (id, name, description, createdAt, modifiedAt, playlistType, smartTagQuery, smartMatchAll, artworkUri, sortPreference)
                            VALUES (10, 'Roadtrip', 'My saved mix', 1000, 1000, 'MANUAL', NULL, 0, NULL, 'CUSTOM_ORDER')
                            """.trimIndent()
                        )
                        db.execSQL("INSERT INTO playlist_songs (playlistId, songId, position, dateAdded) VALUES (10, 1, 0, 1000)")
                        db.execSQL("INSERT INTO playlist_songs (playlistId, songId, position, dateAdded) VALUES (10, 3, 1, 1000)")

                        db.execSQL("INSERT INTO tags (id, name, colorHex, createdAt) VALUES (20, 'night', 123456, 1000)")
                        db.execSQL("INSERT INTO song_tags (songId, tagId) VALUES (1, 20)")

                        db.execSQL(
                            """
                            INSERT INTO listening_sessions (id, songId, songTitleSnapshot, artistSnapshot, albumSnapshot, genreSnapshot, sessionStart, sessionEnd, actualListenedMs, completionStatus, playbackSource)
                            VALUES (30, 1, 'Track Electronic', 'Artist', 'Album', 'Electronic', 5000, 125000, 120000, 'COMPLETED', 'LIBRARY')
                            """.trimIndent()
                        )
                        db.execSQL(
                            """
                            INSERT INTO daily_listening_summaries (date, totalListenedMs, qualifiedPlayCount, uniqueSongsCount, uniqueArtistsCount, updatedAt)
                            VALUES ('2025-01-01', 120000, 1, 1, 1, 1000)
                            """.trimIndent()
                        )
                    }

                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
                })
                .build()
        )

        helper.writableDatabase.close()
        helper.close()

        // Open with Room using all registered migrations (v1 -> latest)
        val migratedDb = Room.databaseBuilder(context, AppDatabase::class.java, dbName)
            .addMigrations(
                AppDatabase.MIGRATION_1_2,
                AppDatabase.MIGRATION_2_3,
                AppDatabase.MIGRATION_3_4,
                AppDatabase.MIGRATION_4_5,
                AppDatabase.MIGRATION_5_6,
                AppDatabase.MIGRATION_6_7,
                AppDatabase.MIGRATION_7_8,
                AppDatabase.MIGRATION_8_9,
                AppDatabase.MIGRATION_9_10
            )
            .allowMainThreadQueries()
            .build()

        try {
            val allSongs = migratedDb.songDao().getAllSongsWithRelationsOnce().associateBy { it.song.id }
            assertEquals(5, allSongs.size)

            // Valid genres converted
            assertEquals(listOf("Electronic"), allSongs[1L]!!.genres.map { it.name })
            assertEquals(setOf("Alternative R&B", "Neo-Soul"), allSongs[2L]!!.genres.map { it.name }.toSet())

            // Placeholder/blank genres left empty (ZERO genres by default!)
            assertTrue(allSongs[3L]!!.genres.isEmpty())
            assertTrue(allSongs[4L]!!.genres.isEmpty())
            assertTrue(allSongs[5L]!!.genres.isEmpty())

            // Existing playlists, tags, sessions, and daily summaries preserved
            val playlists = migratedDb.playlistDao().getAllPlaylistSongsOnce()
            assertEquals(2, playlists.size)
            assertEquals(listOf("night"), allSongs[1L]!!.tags.map { it.name })

            val sessions = migratedDb.listeningDao().getAllSessionsOnce()
            assertEquals(1, sessions.size)
            assertEquals(1L, sessions.first().songId)
            assertEquals(120_000L, sessions.first().actualListenedMs)

            val daily = migratedDb.listeningDao().observeAllDailySummaries().first()
            assertEquals(1, daily.size)
            assertEquals(120_000L, daily.first().totalListenedMs)
        } finally {
            migratedDb.close()
            context.deleteDatabase(dbName)
        }
    }

    @Test
    fun `migration 1 to 2 to 3 preserves all data and enables v3 columns, lyrics, and journal`() = runBlocking {
        val dbName = "migration_v1_to_v3_test.db"
        context.deleteDatabase(dbName)

        val helper: SupportSQLiteOpenHelper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(dbName)
                .callback(object : SupportSQLiteOpenHelper.Callback(1) {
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
                                `genre` TEXT NOT NULL,
                                `year` INTEGER NOT NULL,
                                `artworkPath` TEXT,
                                `fileSizeBytes` INTEGER NOT NULL,
                                `dateAdded` INTEGER NOT NULL,
                                `lastModified` INTEGER NOT NULL,
                                `audioFormat` TEXT NOT NULL,
                                `contentHash` TEXT,
                                `isAvailable` INTEGER NOT NULL,
                                `sourceType` TEXT NOT NULL
                            )
                            """.trimIndent()
                        )
                        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_songs_audioUri` ON `songs` (`audioUri`)")
                        db.execSQL("CREATE INDEX IF NOT EXISTS `index_songs_artist` ON `songs` (`artist`)")
                        db.execSQL("CREATE INDEX IF NOT EXISTS `index_songs_album` ON `songs` (`album`)")
                        db.execSQL("CREATE INDEX IF NOT EXISTS `index_songs_isAvailable` ON `songs` (`isAvailable`)")
                        db.execSQL(
                            """
                            CREATE TABLE IF NOT EXISTS `playlists` (
                                `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                                `name` TEXT NOT NULL,
                                `description` TEXT NOT NULL,
                                `createdAt` INTEGER NOT NULL,
                                `modifiedAt` INTEGER NOT NULL,
                                `playlistType` TEXT NOT NULL,
                                `smartTagQuery` TEXT,
                                `smartMatchAll` INTEGER NOT NULL,
                                `artworkUri` TEXT,
                                `sortPreference` TEXT NOT NULL
                            )
                            """.trimIndent()
                        )
                        db.execSQL(
                            """
                            CREATE TABLE IF NOT EXISTS `playlist_songs` (
                                `playlistId` INTEGER NOT NULL,
                                `songId` INTEGER NOT NULL,
                                `position` INTEGER NOT NULL,
                                `dateAdded` INTEGER NOT NULL,
                                PRIMARY KEY(`playlistId`, `songId`),
                                FOREIGN KEY(`playlistId`) REFERENCES `playlists`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE,
                                FOREIGN KEY(`songId`) REFERENCES `songs`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                            )
                            """.trimIndent()
                        )
                        db.execSQL("CREATE INDEX IF NOT EXISTS `index_playlist_songs_playlistId_position` ON `playlist_songs` (`playlistId`, `position`)")
                        db.execSQL("CREATE INDEX IF NOT EXISTS `index_playlist_songs_songId` ON `playlist_songs` (`songId`)")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `tags` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `name` TEXT NOT NULL, `colorHex` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL)")
                        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_tags_name` ON `tags` (`name`)")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `song_tags` (`songId` INTEGER NOT NULL, `tagId` INTEGER NOT NULL, PRIMARY KEY(`songId`, `tagId`), FOREIGN KEY(`songId`) REFERENCES `songs`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE, FOREIGN KEY(`tagId`) REFERENCES `tags`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE)")
                        db.execSQL("CREATE INDEX IF NOT EXISTS `index_song_tags_songId` ON `song_tags` (`songId`)")
                        db.execSQL("CREATE INDEX IF NOT EXISTS `index_song_tags_tagId` ON `song_tags` (`tagId`)")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `listening_sessions` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `songId` INTEGER, `songTitleSnapshot` TEXT NOT NULL, `artistSnapshot` TEXT NOT NULL, `albumSnapshot` TEXT NOT NULL, `genreSnapshot` TEXT NOT NULL, `sessionStart` INTEGER NOT NULL, `sessionEnd` INTEGER NOT NULL, `actualListenedMs` INTEGER NOT NULL, `completionStatus` TEXT NOT NULL, `playbackSource` TEXT NOT NULL, FOREIGN KEY(`songId`) REFERENCES `songs`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL)")
                        db.execSQL("CREATE INDEX IF NOT EXISTS `index_listening_sessions_songId` ON `listening_sessions` (`songId`)")
                        db.execSQL("CREATE INDEX IF NOT EXISTS `index_listening_sessions_sessionStart` ON `listening_sessions` (`sessionStart`)")
                        db.execSQL("CREATE INDEX IF NOT EXISTS `index_listening_sessions_completionStatus` ON `listening_sessions` (`completionStatus`)")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `daily_listening_summaries` (`date` TEXT NOT NULL, `totalListenedMs` INTEGER NOT NULL, `qualifiedPlayCount` INTEGER NOT NULL, `uniqueSongsCount` INTEGER NOT NULL, `uniqueArtistsCount` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`date`))")

                        db.execSQL(
                            """
                            INSERT INTO songs (id, audioUri, fileName, title, artist, albumArtist, album, trackNumber, durationMs, genre, year, artworkPath, fileSizeBytes, dateAdded, lastModified, audioFormat, contentHash, isAvailable, sourceType)
                            VALUES (1, 'content://media/audio/1', 'v1.flac', 'V1 Track', 'Mulatu', 'Mulatu', 'Ethio', 1, 180000, 'Jazz', 1972, NULL, 5000000, 1000, 1000, 'FLAC', NULL, 1, 'MEDIASTORE')
                            """.trimIndent()
                        )
                    }

                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
                })
                .build()
        )
        helper.writableDatabase.close()
        helper.close()

        val dbV3 = Room.databaseBuilder(context, AppDatabase::class.java, dbName)
            .addMigrations(
                AppDatabase.MIGRATION_1_2,
                AppDatabase.MIGRATION_2_3,
                AppDatabase.MIGRATION_3_4,
                AppDatabase.MIGRATION_4_5,
                AppDatabase.MIGRATION_5_6,
                AppDatabase.MIGRATION_6_7,
                AppDatabase.MIGRATION_7_8,
                AppDatabase.MIGRATION_8_9,
                AppDatabase.MIGRATION_9_10
            )
            .allowMainThreadQueries()
            .build()

        try {
            val song = dbV3.songDao().getSongById(1L)!!
            assertEquals("V1 Track", song.title)
            assertEquals(0, song.rating)
            assertFalse(song.isFavorite)

            // Test v3 mutations: favorite, rating, lyrics, journal, smart rule playlist
            dbV3.songDao().setRating(1L, 5)
            dbV3.songDao().setFavorite(1L, true)
            assertTrue(dbV3.songDao().getSongById(1L)!!.isFavorite)
            assertEquals(5, dbV3.songDao().getSongById(1L)!!.rating)

            val lyricsRepo = LyricsRepository(context, dbV3.lyricsDao())
            lyricsRepo.saveManualLyrics(1L, "[00:05.00] Migrated verse", isSynchronized = true)
            assertEquals(SongLyricsEntity.SOURCE_USER_EDITED, dbV3.lyricsDao().getLyricsForSongOnce(1L)!!.sourceType)

            val journalRepo = JournalRepository(context, dbV3.journalDao())
            val entryId = journalRepo.createEntry(
                title = "Found this gem",
                content = "Amazing brass arrangement",
                mood = "Inspired",
                tags = listOf("night"),
                rating = 5,
                linkedSong = dbV3.songDao().getSongById(1L)!!.toDomain()
            )
            assertTrue(entryId > 0L)
            assertEquals(1, dbV3.journalDao().getAllEntriesOnce().size)
        } finally {
            dbV3.close()
            context.deleteDatabase(dbName)
        }
    }

    @Test
    fun `lyrics repository follows strict local priority and never overwrites user edits`() = runBlocking {
        val tempDir = File(context.cacheDir, "lyrics_priority_test").apply {
            deleteRecursively()
            mkdirs()
        }
        try {
            val audioFile = File(tempDir, "Nights.mp3").apply { writeText("FAKE_AUDIO") }
            val siblingLrc = File(tempDir, "Nights.lrc").apply {
                writeText("[00:01.00] Sibling lyric line")
            }
            val customExtLrc = File(tempDir, "CustomNights.lrc").apply {
                writeText("[00:02.00] User selected file lyric")
            }

            val songId = db.songDao().insertSong(
                SongEntity(
                    audioUri = Uri.fromFile(audioFile).toString(),
                    fileName = audioFile.name,
                    title = "Nights",
                    artist = "Frank",
                    albumArtist = "Frank",
                    album = "Blonde",
                    trackNumber = 1,
                    durationMs = 200_000L,
                    year = 2016,
                    fileSizeBytes = 100L,
                    dateAdded = 1000L,
                    lastModified = 1000L,
                    audioFormat = "MP3"
                )
            )
            val song = db.songDao().getSongById(songId)!!.toDomain()
            val lyricsRepo = LyricsRepository(context, db.lyricsDao())

            // 1. Auto-detects sibling Nights.lrc
            val autoResolved = lyricsRepo.resolveForSongOnce(song)
            assertEquals(SongLyricsEntity.SOURCE_AUTO_EXTERNAL, autoResolved.sourceType)
            assertTrue(autoResolved.isSynchronized)
            assertEquals("Sibling lyric line", autoResolved.parsed.lines.first().text)

            // 2. Explicit user-associated external file overrides sibling
            val userExt = lyricsRepo.associateExternalFile(songId, Uri.fromFile(customExtLrc))!!
            assertEquals(SongLyricsEntity.SOURCE_USER_FILE, userExt.sourceType)
            val refresh1 = lyricsRepo.resolveForSongOnce(song)
            assertEquals(SongLyricsEntity.SOURCE_USER_FILE, refresh1.sourceType)
            assertEquals("User selected file lyric", refresh1.parsed.lines.first().text)

            // 3. Manual user edit is preserved even when sibling file still exists
            lyricsRepo.saveManualLyrics(songId, "[00:03.00] Hand-edited timing", isSynchronized = true)
            val refresh2 = lyricsRepo.resolveForSongOnce(song)
            assertEquals(SongLyricsEntity.SOURCE_USER_EDITED, refresh2.sourceType)
            assertEquals("Hand-edited timing", refresh2.parsed.lines.first().text)

            // 4. Unlink falls back cleanly to sibling LRC
            lyricsRepo.unlinkExternalOrUserLyrics(songId)
            val afterUnlink = lyricsRepo.resolveForSongOnce(song)
            assertEquals(SongLyricsEntity.SOURCE_AUTO_EXTERNAL, afterUnlink.sourceType)
            assertEquals(siblingLrc.name, afterUnlink.associatedFileName)
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun `journal repository preserves snapshot after song deletion and genre merge deduplicates`() = runBlocking {
        val songDao = db.songDao()
        val genreDao = db.genreDao()
        val genreRepo = GenreRepository(genreDao, songDao)
        val journalRepo = JournalRepository(context, db.journalDao())

        val songId = songDao.insertSong(
            SongEntity(
                audioUri = "content://media/audio/77",
                fileName = "song77.flac",
                title = "Golden Hour",
                artist = "JVKE",
                albumArtist = "JVKE",
                album = "This Is What",
                trackNumber = 1,
                durationMs = 209_000L,
                year = 2022,
                fileSizeBytes = 12_000_000L,
                dateAdded = 1000L,
                lastModified = 1000L,
                audioFormat = "FLAC"
            )
        )
        val song = songDao.getSongById(songId)!!.toDomain()

        // Create song-linked journal entry, then remove song -> snapshot remains intact!
        val entryId = journalRepo.createEntry(
            title = "Piano intro note",
            content = "Listened on a sunset walk.",
            mood = "Nostalgic",
            tags = listOf("#sunset", "piano"),
            rating = 5,
            linkedSong = song
        )
        songDao.deleteSongById(songId)

        val entries = journalRepo.getAllEntriesOnce()
        assertEquals(1, entries.size)
        val retained = entries.first()
        assertEquals(entryId, retained.id)
        assertNull(retained.songId)
        assertEquals("Golden Hour", retained.songTitleSnapshot)
        assertEquals("sunset,piano", retained.tagsCsv)

        // Genre merge preserves song & album default without creating duplicates
        val song2Id = songDao.insertSong(
            SongEntity(
                audioUri = "content://media/audio/78",
                fileName = "song78.flac",
                title = "Silver",
                artist = "Artist",
                albumArtist = "Artist",
                album = "MergedAlbum",
                trackNumber = 1,
                durationMs = 180_000L,
                year = 2024,
                fileSizeBytes = 8_000_000L,
                dateAdded = 2000L,
                lastModified = 2000L,
                audioFormat = "FLAC"
            )
        )
        val sourceGenre = genreRepo.createOrGetGenre("Alt R&B Custom")!!
        val targetGenre = genreRepo.createOrGetGenre("Alternative R&B")!!
        genreRepo.setSongGenresByNames(song2Id, listOf("Alt R&B Custom", "Alternative R&B"))
        genreRepo.setAlbumDefaultGenres("MergedAlbum", listOf("Alt R&B Custom"), applyToTracksWithoutManualOverride = false)

        val mergeRes = genreRepo.mergeGenres(sourceGenre.id, targetGenre.id)
        assertTrue(mergeRes is GenreOperationResult.Success)
        assertNull(genreDao.getGenreById(sourceGenre.id))
        assertEquals(listOf("Alternative R&B"), genreDao.getGenresForSongOnce(song2Id).map { it.name })
        assertEquals(listOf("Alternative R&B"), genreDao.getAlbumDefaultGenresOnce(GenreRepository.albumKey("MergedAlbum")).map { it.name })
    }

    @Test
    fun `backup v3 export preview and restore round-trips all user data cleanly`() = runBlocking {
        val backupFile = File(context.cacheDir, "personal_music_v3_roundtrip.json").apply { delete() }
        try {
            val songDao = db.songDao()
            val genreDao = db.genreDao()
            val tagRepo = TagRepository(db.tagDao())
            val genreRepo = GenreRepository(genreDao, songDao)
            val playlistRepo = PlaylistRepository(db.playlistDao(), songDao, db.listeningDao())
            val lyricsRepo = LyricsRepository(context, db.lyricsDao())
            val journalRepo = JournalRepository(context, db.journalDao())
            val analyticsRepo = AnalyticsRepository(db.listeningDao(), songDao, genreDao)
            val settingsRepo = SettingsRepository(context)
            val backupManager = BackupManager(context, db, settingsRepo)

            val songId = songDao.insertSong(
                SongEntity(
                    audioUri = "content://media/audio/500",
                    fileName = "500.flac",
                    title = "Original Title",
                    artist = "Original Artist",
                    albumArtist = "Original Artist",
                    album = "Archive Album",
                    trackNumber = 1,
                    durationMs = 240_000L,
                    year = 2023,
                    fileSizeBytes = 20_000_000L,
                    dateAdded = 5000L,
                    lastModified = 5000L,
                    audioFormat = "FLAC"
                )
            )
            // Apply metadata override, rating, favorite, genre, tag, smart rule playlist, lyrics, journal, session, theme
            val originalSong = songDao.getSongById(songId)!!
            songDao.updateSong(
                originalSong.copy(
                    title = "Edited Track Title",
                    rating = 5,
                    isFavorite = true,
                    metadataEditedByUser = true
                )
            )
            genreRepo.setSongGenresByNames(songId, listOf("Neo-Soul", "Ethio-Jazz"))
            tagRepo.toggleTagForSong(songId, "latenight")

            val ruleSet = SmartPlaylistRuleSet(
                matchMode = RuleMatchMode.ALL,
                includeGenres = listOf("Neo-Soul"),
                favoritesOnly = true,
                minRating = 4
            )
            playlistRepo.createSmartRulePlaylist("Fav Neo-Soul", "Rule mix", ruleSet)
            lyricsRepo.saveManualLyrics(songId, "[00:04.00] Synced backup line", isSynchronized = true)
            journalRepo.createEntry(
                title = "Midnight memory",
                content = "Warm bassline",
                mood = "Calm",
                tags = listOf("vinyl"),
                rating = 5,
                linkedSong = songDao.getSongById(songId)!!.toDomain()
            )
            analyticsRepo.recordSession(
                ListeningSessionEntity(
                    songId = songId,
                    songTitleSnapshot = "Edited Track Title",
                    artistSnapshot = "Original Artist",
                    albumSnapshot = "Archive Album",
                    genreSnapshot = "Neo-Soul",
                    sessionStart = 100_000L,
                    sessionEnd = 220_000L,
                    actualListenedMs = 120_000L,
                    completionStatus = ListeningSessionEntity.STATUS_COMPLETED
                )
            )
            val customTheme = AppThemeConfig(
                id = "custom_test_theme",
                name = "Test Studio Theme",
                family = ThemeFamily.RETRO,
                isBuiltIn = false,
                isDark = true,
                primaryHex = 0xFFFF9900,
                secondaryHex = 0xFF33AAFF,
                accentHex = 0xFFFF5577,
                backgroundHex = 0xFF14110F,
                surfaceHex = 0xFF201C18,
                surfaceVariantHex = 0xFF2E2722,
                onPrimaryHex = 0xFF000000,
                onBackgroundHex = 0xFFF5F5F5,
                onSurfaceHex = 0xFFF5F5F5,
                displayFont = FontOption.SPACE_MONO,
                bodyFont = FontOption.INTER,
                cornerRadiusDp = 12f,
                densityScale = 1f,
                animationIntensity = 1f,
                nowPlayingStyle = NowPlayingStyle.CASSETTE_DECK,
                artworkPresentation = ArtworkPresentation.ROUNDED_CARD
            )
            settingsRepo.saveCustomTheme(customTheme, selectImmediately = true)

            // Export V3 JSON
            val backupUri = Uri.fromFile(backupFile)
            val exportedCount = backupManager.exportBackupToUri(backupUri)
            assertTrue(exportedCount >= 7)

            // Preview before restoring
            val preview = backupManager.previewBackupFromUri(backupUri)
            assertEquals(4, preview.schemaVersion)
            assertEquals(1, preview.playlistsCount)
            assertEquals(1, preview.smartPlaylistsCount)
            assertEquals(2, preview.genresCount)
            assertEquals(1, preview.tagsCount)
            assertEquals(1, preview.songOverridesCount)
            assertEquals(1, preview.songLyricsCount)
            assertEquals(1, preview.journalEntriesCount)
            assertEquals(1, preview.listeningSessionsCount)
            assertEquals(1, preview.customThemesCount)
            assertEquals(1, preview.matchedLocalSongsCount)

            // Wipe collections using REPLACE mode and confirm full round-trip restore
            settingsRepo.selectTheme(ThemePresets.MinimalObsidian.id)
            val restoreRes = backupManager.importBackupFromUri(backupUri, RestoreMode.REPLACE)
            assertEquals(1, restoreRes.playlistsRestored)
            assertEquals(2, restoreRes.genresRestored)
            assertEquals(1, restoreRes.tagsRestored)
            assertEquals(1, restoreRes.lyricsRestored)
            assertEquals(1, restoreRes.journalsRestored)
            assertEquals(1, restoreRes.sessionsRestored)
            assertEquals(1, restoreRes.overridesRestored)
            assertEquals(1, restoreRes.themesRestored)

            val restoredSong = songDao.getSongWithRelationsById(songId)!!
            assertEquals("Edited Track Title", restoredSong.song.title)
            assertEquals(5, restoredSong.song.rating)
            assertTrue(restoredSong.song.isFavorite)
            assertEquals(setOf("Neo-Soul", "Ethio-Jazz"), restoredSong.genres.map { it.name }.toSet())
            assertEquals(listOf("latenight"), restoredSong.tags.map { it.name })

            val restoredPlaylists = playlistRepo.observePlaylistsWithCounts().first()
            assertEquals(1, restoredPlaylists.size)
            assertTrue(restoredPlaylists.first().isRuleSmart)
            assertEquals(1, restoredPlaylists.first().songCount)

            assertTrue(db.lyricsDao().getLyricsForSongOnce(songId)!!.lyricsText!!.contains("Synced backup line"))
            assertEquals(1, db.journalDao().getAllEntriesOnce().size)
            assertEquals("custom_test_theme", settingsRepo.getSettingsOnce().activeThemeId)
        } finally {
            backupFile.delete()
        }
    }
}
