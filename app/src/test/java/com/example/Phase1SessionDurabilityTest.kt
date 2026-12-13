package com.example

import android.content.Context
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.example.analytics.ListeningSessionTracker
import com.example.backup.BackupManager
import com.example.backup.RestoreMode
import com.example.data.database.AppDatabase
import com.example.data.database.dao.ListeningDao
import com.example.data.database.entity.ActiveSessionCheckpointEntity
import com.example.data.database.entity.ListeningSessionEntity
import com.example.data.database.entity.SongEntity
import com.example.data.model.Song
import com.example.data.model.toDomain
import com.example.data.repository.AnalyticsRepository
import com.example.data.repository.SettingsRepository
import kotlinx.coroutines.runBlocking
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
import org.robolectric.annotation.Config
import java.io.ByteArrayInputStream
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class Phase1SessionDurabilityTest {

    private lateinit var context: Context
    private lateinit var db: AppDatabase
    private lateinit var settingsRepository: SettingsRepository

    private var fakeWallMs = 1_700_000_000_000L
    private var fakeElapsedMs = 10_000L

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
        title: String = "Nights",
        artist: String = "Frank Ocean",
        durationMs: Long = 200_000L,
        uriSuffix: String = title.lowercase().replace(" ", "_")
    ): Song = runBlocking {
        val id = db.songDao().insertSong(
            SongEntity(
                audioUri = "content://media/external/audio/$uriSuffix",
                fileName = "$uriSuffix.flac",
                title = title,
                artist = artist,
                albumArtist = artist,
                album = "Blonde",
                trackNumber = 1,
                durationMs = durationMs,
                year = 2016,
                fileSizeBytes = 20_000_000L,
                dateAdded = 1000L,
                lastModified = 1000L,
                audioFormat = "FLAC"
            )
        )
        db.songDao().getSongById(id)!!.toDomain()
    }

    private fun newTracker(
        listeningDao: ListeningDao = db.listeningDao(),
        checkpointIntervalMs: Long = 60_000L
    ): ListeningSessionTracker {
        val repo = AnalyticsRepository(listeningDao, db.songDao(), db.genreDao())
        return ListeningSessionTracker(
            analyticsRepository = repo,
            settingsRepository = settingsRepository,
            wallClockMs = { fakeWallMs },
            elapsedClockMs = { fakeElapsedMs },
            checkpointIntervalMs = checkpointIntervalMs
        )
    }

    private fun advanceClocks(deltaMs: Long) {
        fakeWallMs += deltaMs
        fakeElapsedMs += deltaMs
    }

    @Test
    fun `normal completion records NATURAL_END session and clears active checkpoint`() = runBlocking {
        val song = seedSong()
        val tracker = newTracker()

        tracker.onTrackSelected(song, source = "LIBRARY", isPlayingNow = true)
        advanceClocks(180_000L)
        tracker.persistCheckpointNow()?.join()
        assertNotNull(db.listeningDao().getActiveCheckpoint())

        advanceClocks(20_000L)
        tracker.onTrackEnded()?.join()
        tracker.awaitPendingPersistence()

        val sessions = db.listeningDao().getAllSessionsOnce()
        assertEquals(1, sessions.size)
        assertEquals(ListeningSessionEntity.REASON_NATURAL_END, sessions.first().endReason)
        assertEquals(ListeningSessionEntity.STATUS_COMPLETED, sessions.first().completionStatus)
        assertEquals(200_000L, sessions.first().actualListenedMs)
        assertNull(db.listeningDao().getActiveCheckpoint())
    }

    @Test
    fun `checkpoint recovery creates exactly one INTERRUPTED session and removes checkpoint atomically`() = runBlocking {
        val song = seedSong(durationMs = 240_000L)
        val trackerCrash = newTracker()

        trackerCrash.onTrackSelected(song, source = "PLAYLIST", isPlayingNow = true)
        advanceClocks(45_000L)
        trackerCrash.persistCheckpointNow()?.join()
        trackerCrash.awaitPendingPersistence()

        val savedCheckpoint = db.listeningDao().getActiveCheckpoint()
        assertNotNull(savedCheckpoint)
        assertEquals(45_000L, savedCheckpoint!!.accumulatedPlayMs)

        // Simulate app restart after sudden process death with a brand new tracker instance
        val trackerRestart = newTracker()
        val recoveredFirst = trackerRestart.recoverPendingCheckpointNow()
        assertTrue(recoveredFirst)

        // Running recovery a second time MUST create no duplicates
        val recoveredSecond = trackerRestart.recoverPendingCheckpointNow()
        assertFalse(recoveredSecond)

        val sessions = db.listeningDao().getAllSessionsOnce()
        assertEquals(1, sessions.size)
        val session = sessions.first()
        assertEquals(ListeningSessionEntity.REASON_INTERRUPTED, session.endReason)
        assertEquals(ListeningSessionEntity.STATUS_PARTIAL, session.completionStatus)
        assertEquals(45_000L, session.actualListenedMs)
        assertEquals("PLAYLIST", session.playbackSource)
        assertEquals(savedCheckpoint.checkpointId, session.checkpointId)
        assertNull(db.listeningDao().getActiveCheckpoint())

        // Even if the same checkpoint somehow reappeared, unique checkpointId prevents duplicate insertion
        db.listeningDao().upsertActiveCheckpoint(savedCheckpoint)
        assertFalse(trackerRestart.recoverPendingCheckpointNow())
        assertEquals(1, db.listeningDao().getAllSessionsOnce().size)
        assertNull(db.listeningDao().getActiveCheckpoint())
    }

    @Test
    fun `failed checkpoint recovery leaves checkpoint intact`() = runBlocking {
        val song = seedSong()
        val tracker = newTracker()
        tracker.onTrackSelected(song, source = "LIBRARY", isPlayingNow = true)
        advanceClocks(25_000L)
        tracker.persistCheckpointNow()?.join()

        val failingDao = object : ListeningDao by db.listeningDao() {
            override suspend fun commitSessionAndClearCheckpoint(
                checkpointId: String,
                session: ListeningSessionEntity?
            ): Boolean {
                throw IllegalStateException("Simulated SQLite IO failure")
            }
        }
        val failingRepo = AnalyticsRepository(failingDao, db.songDao(), db.genreDao())

        val threw = runCatching {
            failingRepo.recoverInterruptedCheckpoint(
                qualifiedPlayMinSeconds = 30,
                trackListeningHistory = true
            )
        }.isFailure

        assertTrue(threw)
        assertNotNull(db.listeningDao().getActiveCheckpoint())
        assertTrue(db.listeningDao().getAllSessionsOnce().isEmpty())
    }

    @Test
    fun `repeat-one and same-song replay with forceNewSession create separate sessions`() = runBlocking {
        val song = seedSong()
        val tracker = newTracker()

        // Play #1
        tracker.onTrackSelected(song, source = "QUEUE", isPlayingNow = true)
        advanceClocks(195_000L)

        // Repeat-one transitions to the exact same song with forceNewSession = true
        tracker.onTrackSelected(
            song = song,
            source = "QUEUE",
            isPlayingNow = true,
            previousEndReason = ListeningSessionEntity.REASON_NATURAL_END,
            forceNewSession = true
        )
        advanceClocks(50_000L)

        // User replays from queue again -> queue replaced then new track selected
        tracker.onQueueReplaced()?.join()
        tracker.onTrackSelected(
            song = song,
            source = "LIBRARY",
            isPlayingNow = true,
            forceNewSession = true
        )
        advanceClocks(40_000L)
        tracker.onStopPlayback()?.join()

        // Metadata refresh without forceNewSession while idle shouldn't crash or merge completed sessions
        tracker.awaitPendingPersistence()

        val sessions = db.listeningDao().getAllSessionsOnce().sortedBy { it.sessionStart }
        assertEquals(3, sessions.size)
        assertEquals(ListeningSessionEntity.REASON_NATURAL_END, sessions[0].endReason)
        assertEquals(195_000L, sessions[0].actualListenedMs)
        assertEquals(ListeningSessionEntity.REASON_QUEUE_CHANGED, sessions[1].endReason)
        assertEquals(50_000L, sessions[1].actualListenedMs)
        assertEquals(ListeningSessionEntity.REASON_STOPPED, sessions[2].endReason)
        assertEquals(40_000L, sessions[2].actualListenedMs)
    }

    @Test
    fun `sub-1500ms sessions are ignored on normal flush and checkpoint recovery`() = runBlocking {
        val song = seedSong()
        val tracker = newTracker()

        tracker.onTrackSelected(song, source = "LIBRARY", isPlayingNow = true)
        advanceClocks(1_400L)
        tracker.onStopPlayback()?.join()
        tracker.awaitPendingPersistence()
        assertTrue(db.listeningDao().getAllSessionsOnce().isEmpty())

        // Manually insert a short <1500ms orphan checkpoint and confirm recovery discards it cleanly
        db.listeningDao().upsertActiveCheckpoint(
            ActiveSessionCheckpointEntity(
                id = ActiveSessionCheckpointEntity.SINGLETON_ID,
                checkpointId = "short-cp",
                songId = song.id,
                songTitleSnapshot = song.title,
                artistSnapshot = song.artist,
                albumSnapshot = song.album,
                genreSnapshot = "",
                songDurationMs = song.durationMs,
                sessionWallStartMs = fakeWallMs,
                accumulatedPlayMs = 900L,
                lastUpdatedWallMs = fakeWallMs + 900L,
                playbackSource = "LIBRARY"
            )
        )
        assertFalse(tracker.recoverPendingCheckpointNow())
        assertTrue(db.listeningDao().getAllSessionsOnce().isEmpty())
        assertNull(db.listeningDao().getActiveCheckpoint())
    }

    @Test
    fun `all end reasons including skip next, skip previous, stopped, interrupted are classified accurately and in-track seek does not split`() = runBlocking {
        val songA = seedSong(title = "Track A", uriSuffix = "track_a")
        val songB = seedSong(title = "Track B", uriSuffix = "track_b")
        val songC = seedSong(title = "Track C", uriSuffix = "track_c")
        val tracker = newTracker()

        // 1. SKIPPED_NEXT
        tracker.onTrackSelected(songA, "LIBRARY", isPlayingNow = true)
        advanceClocks(10_000L)
        tracker.onTrackSelected(songB, "LIBRARY", isPlayingNow = true, previousEndReason = ListeningSessionEntity.REASON_SKIPPED_NEXT)

        // 2. SKIPPED_PREVIOUS
        advanceClocks(12_000L)
        tracker.onTrackSelected(songA, "LIBRARY", isPlayingNow = true, previousEndReason = ListeningSessionEntity.REASON_SKIPPED_PREVIOUS)

        // 3. In-track seek keeps the active session intact (no SEEK_AWAY split)
        advanceClocks(35_000L)
        tracker.onSeekWithinTrack(deltaMs = -20_000L, targetPositionMs = 15_000L, isPlayingNow = true)

        // 4. UNKNOWN fallback when generic track change occurs without explicit transition reason
        advanceClocks(15_000L)
        tracker.onTrackSelected(songC, "LIBRARY", isPlayingNow = true)

        // 5. INTERRUPTED on lifecycle flush
        advanceClocks(25_000L)
        tracker.flushForLifecycle(ListeningSessionEntity.REASON_INTERRUPTED, timeoutMs = 1_500L)
        tracker.awaitPendingPersistence()

        val sessions = db.listeningDao().getAllSessionsOnce().sortedBy { it.sessionStart }
        assertEquals(4, sessions.size)
        assertEquals(ListeningSessionEntity.REASON_SKIPPED_NEXT, sessions[0].endReason)
        assertEquals(ListeningSessionEntity.REASON_SKIPPED_PREVIOUS, sessions[1].endReason)
        assertEquals(ListeningSessionEntity.REASON_UNKNOWN, sessions[2].endReason)
        assertEquals(50_000L, sessions[2].actualListenedMs)
        assertEquals(1, sessions[2].seekCount)
        assertTrue(sessions.none { it.endReason == ListeningSessionEntity.REASON_SEEK_AWAY })
        assertEquals(ListeningSessionEntity.REASON_INTERRUPTED, sessions[3].endReason)
    }

    @Test
    fun `migration 3 to 4 preserves existing listening sessions with UNKNOWN endReason and creates checkpoint table`() = runBlocking {
        val dbName = "migration_v3_to_v4_test.db"
        context.deleteDatabase(dbName)

        val helper: SupportSQLiteOpenHelper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(dbName)
                .callback(object : SupportSQLiteOpenHelper.Callback(3) {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        db.execSQL(
                            """
                            CREATE TABLE IF NOT EXISTS `songs` (
                                `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                                `audioUri` TEXT NOT NULL, `fileName` TEXT NOT NULL, `title` TEXT NOT NULL,
                                `artist` TEXT NOT NULL, `albumArtist` TEXT NOT NULL, `album` TEXT NOT NULL,
                                `trackNumber` INTEGER NOT NULL, `durationMs` INTEGER NOT NULL, `year` INTEGER NOT NULL,
                                `artworkPath` TEXT, `fileSizeBytes` INTEGER NOT NULL, `dateAdded` INTEGER NOT NULL,
                                `lastModified` INTEGER NOT NULL, `audioFormat` TEXT NOT NULL, `contentHash` TEXT,
                                `isAvailable` INTEGER NOT NULL, `sourceType` TEXT NOT NULL,
                                `genresEditedByUser` INTEGER NOT NULL, `metadataEditedByUser` INTEGER NOT NULL,
                                `rating` INTEGER NOT NULL DEFAULT 0, `isFavorite` INTEGER NOT NULL DEFAULT 0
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
                        db.execSQL(
                            """
                            CREATE TABLE IF NOT EXISTS `listening_sessions` (
                                `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                                `songId` INTEGER, `songTitleSnapshot` TEXT NOT NULL, `artistSnapshot` TEXT NOT NULL,
                                `albumSnapshot` TEXT NOT NULL, `genreSnapshot` TEXT NOT NULL, `sessionStart` INTEGER NOT NULL,
                                `sessionEnd` INTEGER NOT NULL, `actualListenedMs` INTEGER NOT NULL,
                                `completionStatus` TEXT NOT NULL, `playbackSource` TEXT NOT NULL,
                                FOREIGN KEY(`songId`) REFERENCES `songs`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL
                            )
                            """.trimIndent()
                        )
                        db.execSQL("CREATE INDEX IF NOT EXISTS `index_listening_sessions_songId` ON `listening_sessions` (`songId`)")
                        db.execSQL("CREATE INDEX IF NOT EXISTS `index_listening_sessions_sessionStart` ON `listening_sessions` (`sessionStart`)")
                        db.execSQL("CREATE INDEX IF NOT EXISTS `index_listening_sessions_completionStatus` ON `listening_sessions` (`completionStatus`)")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `daily_listening_summaries` (`date` TEXT NOT NULL, `totalListenedMs` INTEGER NOT NULL, `qualifiedPlayCount` INTEGER NOT NULL, `uniqueSongsCount` INTEGER NOT NULL, `uniqueArtistsCount` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`date`))")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `song_lyrics` (`songId` INTEGER NOT NULL, `associatedFileUri` TEXT, `associatedFileName` TEXT, `lyricsText` TEXT, `isSynchronized` INTEGER NOT NULL, `sourceType` TEXT NOT NULL, `offsetMs` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`songId`), FOREIGN KEY(`songId`) REFERENCES `songs`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE)")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `journal_entries` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `title` TEXT NOT NULL, `content` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, `mood` TEXT, `tagsCsv` TEXT NOT NULL, `rating` INTEGER NOT NULL, `songId` INTEGER, `songTitleSnapshot` TEXT, `artistSnapshot` TEXT, `albumSnapshot` TEXT, `albumKey` TEXT, FOREIGN KEY(`songId`) REFERENCES `songs`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL)")
                        db.execSQL("CREATE INDEX IF NOT EXISTS `index_journal_entries_songId` ON `journal_entries` (`songId`)")
                        db.execSQL("CREATE INDEX IF NOT EXISTS `index_journal_entries_createdAt` ON `journal_entries` (`createdAt`)")
                        db.execSQL("CREATE INDEX IF NOT EXISTS `index_journal_entries_albumKey` ON `journal_entries` (`albumKey`)")

                        db.execSQL(
                            """
                            INSERT INTO listening_sessions (id, songId, songTitleSnapshot, artistSnapshot, albumSnapshot, genreSnapshot, sessionStart, sessionEnd, actualListenedMs, completionStatus, playbackSource)
                            VALUES (100, NULL, 'Old Track', 'Legacy Artist', 'Old Album', 'Jazz', 1700000000000, 1700000180000, 180000, 'COMPLETED', 'LIBRARY')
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
            val sessions = migratedDb.listeningDao().getAllSessionsOnce()
            assertEquals(1, sessions.size)
            assertEquals("Old Track", sessions.first().songTitleSnapshot)
            assertEquals(ListeningSessionEntity.REASON_UNKNOWN, sessions.first().endReason)
            assertNull(sessions.first().checkpointId)

            assertNull(migratedDb.listeningDao().getActiveCheckpoint())
            migratedDb.listeningDao().upsertActiveCheckpoint(
                ActiveSessionCheckpointEntity(
                    checkpointId = "cp-v4",
                    songId = null,
                    songTitleSnapshot = "New",
                    artistSnapshot = "Art",
                    albumSnapshot = "Alb",
                    genreSnapshot = "",
                    songDurationMs = 100_000L,
                    sessionWallStartMs = 1L,
                    accumulatedPlayMs = 20_000L,
                    lastUpdatedWallMs = 20_001L
                )
            )
            assertEquals("cp-v4", migratedDb.listeningDao().getActiveCheckpoint()!!.checkpointId)
        } finally {
            migratedDb.close()
            context.deleteDatabase(dbName)
        }
    }

    @Test
    fun `legacy backup json without endReason and checkpointId imports cleanly`() = runBlocking {
        val song = seedSong(title = "Legacy Json Song", uriSuffix = "legacy_json")
        val legacyJson = """
            {
              "schemaVersion": 3,
              "exportedAt": 1700000000000,
              "songUriById": { "999": "${song.audioUri}" },
              "listeningSessions": [
                {
                  "id": 1,
                  "songId": 999,
                  "songTitleSnapshot": "Legacy Json Song",
                  "artistSnapshot": "Frank Ocean",
                  "albumSnapshot": "Blonde",
                  "genreSnapshot": "R&B",
                  "sessionStart": 1700000000000,
                  "sessionEnd": 1700000180000,
                  "actualListenedMs": 180000,
                  "completionStatus": "COMPLETED",
                  "playbackSource": "LIBRARY"
                }
              ]
            }
        """.trimIndent()

        val tempFile = File(context.cacheDir, "legacy_v3_backup.json").apply { writeText(legacyJson) }
        try {
            val backupManager = BackupManager(context, db, settingsRepository)
            val result = backupManager.importBackupFromUri(android.net.Uri.fromFile(tempFile), RestoreMode.MERGE)
            assertEquals(1, result.sessionsRestored)

            val restored = db.listeningDao().getAllSessionsOnce()
            assertEquals(1, restored.size)
            assertEquals(song.id, restored.first().songId)
            assertEquals(ListeningSessionEntity.REASON_UNKNOWN, restored.first().endReason)
            assertNull(restored.first().checkpointId)
        } finally {
            tempFile.delete()
        }
    }
}
