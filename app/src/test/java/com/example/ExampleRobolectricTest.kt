package com.example

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.example.analytics.WrappedPeriod
import com.example.analytics.WrappedReportGenerator
import com.example.data.database.AppDatabase
import com.example.data.database.entity.ListeningSessionEntity
import com.example.data.database.entity.SongEntity
import com.example.data.repository.AnalyticsRepository
import com.example.data.repository.GenreOperationResult
import com.example.data.repository.GenreRepository
import com.example.data.repository.MusicRepository
import com.example.data.repository.PlaylistRepository
import com.example.data.repository.TagRepository
import com.example.genres.GenreNormalizer
import com.example.themes.ThemeFamily
import com.example.themes.ThemePresets
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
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
            .generate(WrappedPeriod.ALL_TIME)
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

        // Open with Room v2 and MIGRATION_1_2
        val migratedDb = Room.databaseBuilder(context, AppDatabase::class.java, dbName)
            .addMigrations(AppDatabase.MIGRATION_1_2)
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
}
