package com.example

import android.content.Context
import android.os.Looper
import androidx.media3.common.Player
import androidx.media3.common.Timeline
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.example.analytics.AnalyticsTimeUtils
import com.example.analytics.ListeningSessionTracker
import com.example.analytics.WrappedPeriod
import com.example.analytics.WrappedReportGenerator
import com.example.backup.BackupManager
import com.example.backup.RestoreMode
import com.example.core.AppContainer
import com.example.data.database.AppDatabase
import com.example.data.database.dao.ListeningDao
import com.example.data.database.entity.ArtistAliasEntity
import com.example.data.database.entity.ArtistEntity
import com.example.data.database.entity.GenreEntity
import com.example.data.database.entity.ListeningSessionEntity
import com.example.data.database.entity.PlaybackBehaviorEventEntity
import com.example.data.database.entity.SongEntity
import com.example.data.database.entity.SongGenreCrossRef
import com.example.data.model.Song
import com.example.data.model.toDomain
import com.example.data.repository.AnalyticsRepository
import com.example.data.repository.SettingsRepository
import com.example.playback.AudioEffectsManager
import com.example.playback.AudioEffectsState
import com.example.playback.PlaybackController
import com.example.ui.analytics.AnalyticsViewModel
import kotlinx.coroutines.delay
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
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import java.io.ByteArrayInputStream
import java.io.File
import java.util.Calendar
import java.util.TimeZone
import java.util.concurrent.atomic.AtomicInteger

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class Phase4WrappedOverhaulTest {

    private lateinit var context: Context
    private lateinit var db: AppDatabase
    private lateinit var settingsRepository: SettingsRepository

    private val utc: TimeZone = TimeZone.getTimeZone("UTC")
    private var fakeWallMs: Long = 1_775_000_000_000L
    private var fakeElapsedMs: Long = 10_000L
    private var fakeScreenOff: Boolean = false

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        settingsRepository = SettingsRepository(context)
        fakeWallMs = utcMs(2026, 6, 15, 18, 0)
        fakeElapsedMs = 10_000L
        fakeScreenOff = false
    }

    @After
    fun teardown() {
        db.close()
    }

    private fun utcMs(year: Int, month: Int, day: Int, hour: Int, minute: Int = 0): Long {
        return Calendar.getInstance(utc).apply {
            clear()
            set(year, month - 1, day, hour, minute, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    private fun seedSong(
        title: String,
        artist: String,
        album: String = "Album",
        durationMs: Long = 200_000L,
        trackNumber: Int = 1,
        year: Int = 2024,
        dateAdded: Long = 1_000L,
        uriSuffix: String = title.lowercase().replace(" ", "_")
    ): Song = runBlocking {
        val id = db.songDao().insertSong(
            SongEntity(
                audioUri = "content://media/audio/$uriSuffix",
                fileName = "$uriSuffix.flac",
                title = title,
                artist = artist,
                albumArtist = artist,
                album = album,
                trackNumber = trackNumber,
                durationMs = durationMs,
                year = year,
                fileSizeBytes = 10_000_000L,
                dateAdded = dateAdded,
                lastModified = dateAdded,
                audioFormat = "FLAC"
            )
        )
        db.songDao().getSongById(id)!!.toDomain()
    }

    @Test
    fun `migration 8 to 9 preserves pre-v9 rows with schema version 1 and enables behavior events`() = runBlocking {
        val dbName = "migration_v8_to_v9_test.db"
        context.deleteDatabase(dbName)

        val helper: SupportSQLiteOpenHelper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(dbName)
                .callback(object : SupportSQLiteOpenHelper.Callback(8) {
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
                                `rating` INTEGER NOT NULL DEFAULT 0, `isFavorite` INTEGER NOT NULL DEFAULT 0,
                                `folderPath` TEXT NOT NULL DEFAULT '',
                                `artistsEditedByUser` INTEGER NOT NULL DEFAULT 0,
                                `isArtistCreditAmbiguous` INTEGER NOT NULL DEFAULT 0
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
                        db.execSQL("CREATE INDEX IF NOT EXISTS `index_album_default_genres_genreId` ON `album_default_genres` (`genreId`)")
                        db.execSQL("CREATE INDEX IF NOT EXISTS `index_album_default_genres_albumKey` ON `album_default_genres` (`albumKey`)")

                        db.execSQL("CREATE TABLE IF NOT EXISTS `listening_sessions` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `songId` INTEGER, `songTitleSnapshot` TEXT NOT NULL, `artistSnapshot` TEXT NOT NULL, `albumSnapshot` TEXT NOT NULL, `genreSnapshot` TEXT NOT NULL, `sessionStart` INTEGER NOT NULL, `sessionEnd` INTEGER NOT NULL, `actualListenedMs` INTEGER NOT NULL, `completionStatus` TEXT NOT NULL, `playbackSource` TEXT NOT NULL, `endReason` TEXT NOT NULL DEFAULT 'UNKNOWN', `checkpointId` TEXT, `localDayKey` TEXT NOT NULL DEFAULT '', `utcOffsetMinutes` INTEGER NOT NULL DEFAULT 0, `isQualifiedPlay` INTEGER NOT NULL DEFAULT 1, `sourceType` TEXT NOT NULL DEFAULT 'OTHER', `sourcePlaylistId` INTEGER, `durationAtPlaybackMs` INTEGER NOT NULL DEFAULT 0, `localStartHour` INTEGER NOT NULL DEFAULT 0, `weekdayMon0` INTEGER NOT NULL DEFAULT 0, `seekCount` INTEGER NOT NULL DEFAULT 0, `totalSeekDistanceMs` INTEGER NOT NULL DEFAULT 0, `wasInterrupted` INTEGER NOT NULL DEFAULT 0, `isBackgroundPlayback` INTEGER NOT NULL DEFAULT 0, `isReplayed` INTEGER NOT NULL DEFAULT 0, FOREIGN KEY(`songId`) REFERENCES `songs`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL)")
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
                        db.execSQL("CREATE TABLE IF NOT EXISTS `saved_queues` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `name` TEXT NOT NULL, `songIdsCsv` TEXT NOT NULL, `currentIndex` INTEGER NOT NULL, `sourceLabel` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL)")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `artists` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `name` TEXT NOT NULL, `normalizedKey` TEXT NOT NULL, `isUnresolved` INTEGER NOT NULL DEFAULT 0, `notes` TEXT NOT NULL DEFAULT '', `createdAt` INTEGER NOT NULL DEFAULT 0)")
                        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_artists_normalizedKey` ON `artists` (`normalizedKey`)")
                        db.execSQL("CREATE INDEX IF NOT EXISTS `index_artists_name` ON `artists` (`name`)")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `song_artists` (`songId` INTEGER NOT NULL, `artistId` INTEGER NOT NULL, `position` INTEGER NOT NULL DEFAULT 0, `isPrimary` INTEGER NOT NULL DEFAULT 1, `role` TEXT NOT NULL DEFAULT 'PRIMARY', PRIMARY KEY(`songId`, `artistId`), FOREIGN KEY(`songId`) REFERENCES `songs`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE, FOREIGN KEY(`artistId`) REFERENCES `artists`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE)")
                        db.execSQL("CREATE INDEX IF NOT EXISTS `index_song_artists_songId_position` ON `song_artists` (`songId`, `position`)")
                        db.execSQL("CREATE INDEX IF NOT EXISTS `index_song_artists_artistId` ON `song_artists` (`artistId`)")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `artist_aliases` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `artistId` INTEGER NOT NULL, `aliasName` TEXT NOT NULL, `normalizedAlias` TEXT NOT NULL, `createdAt` INTEGER NOT NULL DEFAULT 0, FOREIGN KEY(`artistId`) REFERENCES `artists`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE)")
                        db.execSQL("CREATE INDEX IF NOT EXISTS `index_artist_aliases_artistId` ON `artist_aliases` (`artistId`)")
                        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_artist_aliases_normalizedAlias` ON `artist_aliases` (`normalizedAlias`)")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `artist_exceptions` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `rawCredit` TEXT NOT NULL, `normalizedCredit` TEXT NOT NULL, `createdAt` INTEGER NOT NULL DEFAULT 0)")
                        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_artist_exceptions_normalizedCredit` ON `artist_exceptions` (`normalizedCredit`)")

                        db.execSQL(
                            """
                            INSERT INTO listening_sessions (
                                id, songId, songTitleSnapshot, artistSnapshot, albumSnapshot, genreSnapshot,
                                sessionStart, sessionEnd, actualListenedMs, completionStatus, playbackSource,
                                endReason, localDayKey, utcOffsetMinutes
                            ) VALUES (
                                42, NULL, 'Pre-v9 Song', 'Legacy Artist', 'Old Album', 'Soul',
                                1767268800000, 1767269000000, 200000, 'COMPLETED', 'LIBRARY',
                                'NATURAL_END', '2026-01-01', 0
                            )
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
            .addMigrations(AppDatabase.MIGRATION_8_9, AppDatabase.MIGRATION_9_10)
            .allowMainThreadQueries()
            .build()

        try {
            val legacy = migratedDb.listeningDao().getAllSessionsOnce().single()
            assertEquals("Pre-v9 Song", legacy.songTitleSnapshot)
            assertEquals(ListeningSessionEntity.TRACKING_VERSION_LEGACY, legacy.trackingSchemaVersion)
            assertFalse(legacy.hasScreenOffMeasurement)
            assertFalse(legacy.shuffleEnabledUsed)
            assertEquals(ListeningSessionEntity.REPEAT_OFF, legacy.repeatModeUsed)
            assertEquals(1.0f, legacy.playbackSpeedUsed, 0.001f)

            migratedDb.listeningDao().insertBehaviorEvent(
                PlaybackBehaviorEventEntity(
                    eventType = PlaybackBehaviorEventEntity.EVENT_ADD_TO_QUEUE,
                    songId = null,
                    sourceType = ListeningSessionEntity.SOURCE_LIBRARY,
                    detail = "test",
                    timestampMs = 1_767_269_100_000L,
                    localDayKey = "2026-01-01",
                    utcOffsetMinutes = 0
                )
            )
            assertEquals(1, migratedDb.listeningDao().getAllBehaviorEventsOnce().size)
        } finally {
            migratedDb.close()
            context.deleteDatabase(dbName)
        }
    }

    @Test
    fun `tracker captures v9 telemetry screen off time deduplicates overlapping seeks and logs behavior events`() = runBlocking {
        val song = seedSong(title = "Telemetry Anthem", artist = "Nora", durationMs = 240_000L)
        val analyticsRepo = AnalyticsRepository(db.listeningDao(), db.songDao(), db.genreDao(), db.artistDao())
        val tracker = ListeningSessionTracker(
            analyticsRepository = analyticsRepo,
            settingsRepository = settingsRepository,
            wallClockMs = { fakeWallMs },
            elapsedClockMs = { fakeElapsedMs },
            checkpointIntervalMs = 60_000L,
            timeZoneProvider = { utc },
            isBackgroundProvider = { true },
            isScreenOffProvider = { fakeScreenOff }
        )

        tracker.updatePlaybackMode(
            shuffleEnabled = true,
            repeatMode = ListeningSessionEntity.REPEAT_ALL,
            playbackSpeed = 1.25f
        )
        tracker.onTrackSelected(song = song, source = "PLAYLIST:Night", isPlayingNow = true)

        // First continuous segment: 30s screen-on, then 25s screen-off = 55s uninterrupted
        fakeWallMs += 30_000L
        fakeElapsedMs += 30_000L
        tracker.onPositionUpdated(30_000L)

        fakeScreenOff = true
        fakeWallMs += 25_000L
        fakeElapsedMs += 25_000L
        tracker.onPositionUpdated(55_000L)
        fakeScreenOff = false

        // Pause then resume
        tracker.onPlayingStateChanged(false)
        fakeWallMs += 5_000L
        fakeElapsedMs += 5_000L
        tracker.onPlayingStateChanged(true)

        // Forward seek from UI controller (+40s to 95s) + duplicate service scrubber within 100ms
        fakeWallMs += 10_000L
        fakeElapsedMs += 10_000L
        tracker.onSeekWithinTrack(
            deltaMs = 40_000L,
            targetPositionMs = 95_000L,
            isPlayingNow = true,
            fromUiController = true
        )
        fakeElapsedMs += 80L
        tracker.onServiceScrubberSeek(fromPositionMs = 55_000L, targetPositionMs = 95_000L, isPlayingNow = true)

        // Backward seek from service scrubber (-15s to 80s) outside dedup window
        fakeElapsedMs += 500L
        tracker.onServiceScrubberSeek(fromPositionMs = 95_000L, targetPositionMs = 80_000L, isPlayingNow = true)

        // Replay within same session (seek to position <= 3s while not yet completed -> replayCount++)
        fakeElapsedMs += 500L
        tracker.onSeekWithinTrack(
            deltaMs = -80_000L,
            targetPositionMs = 0L,
            isPlayingNow = true,
            fromUiController = true
        )

        // Play another 15s then stop
        fakeWallMs += 15_000L
        fakeElapsedMs += 15_000L
        tracker.onPositionUpdated(15_000L)

        tracker.recordBehaviorEvent(
            eventType = PlaybackBehaviorEventEntity.EVENT_PLAY_NEXT,
            songId = song.id,
            sourceType = ListeningSessionEntity.SOURCE_LIBRARY,
            detail = "single_track"
        ).join()

        tracker.onStopPlayback()?.join()
        tracker.awaitPendingPersistence()

        val saved = db.listeningDao().getAllSessionsOnce().single()
        assertEquals(ListeningSessionEntity.TRACKING_VERSION_V9, saved.trackingSchemaVersion)
        assertEquals(1, saved.forwardSeekCount) // UI + service duplicate counted once!
        assertEquals(40_000L, saved.forwardSeekDistanceMs)
        assertEquals(2, saved.backwardSeekCount) // -15s + -80s
        assertEquals(95_000L, saved.backwardSeekDistanceMs)
        assertEquals(1, saved.resumeCount)
        assertEquals(1, saved.replayCount)
        assertEquals(55_000L, saved.maxUninterruptedMs)
        assertEquals(15_000L, saved.endPositionMs)
        assertTrue(saved.shuffleEnabledUsed)
        assertEquals(ListeningSessionEntity.REPEAT_ALL, saved.repeatModeUsed)
        assertEquals(1.25f, saved.playbackSpeedUsed, 0.001f)
        assertTrue(saved.hasScreenOffMeasurement)
        assertEquals(25_000L, saved.screenOffListenedMs)
        assertTrue(saved.isBackgroundPlayback)

        val events = db.listeningDao().getAllBehaviorEventsOnce()
        assertEquals(1, events.size)
        assertEquals(PlaybackBehaviorEventEntity.EVENT_PLAY_NEXT, events.single().eventType)
        assertEquals(song.id, events.single().songId)
    }

    @Test
    fun `backup v3 round-trips behavior events and v9 telemetry and restores legacy v3 without events`() = runBlocking {
        val song = seedSong(title = "Roundtrip Song", artist = "Echo")
        val backupManager = BackupManager(context, db, settingsRepository)

        val dayTime = utcMs(2026, 3, 10, 14, 0)
        db.listeningDao().insertSession(
            ListeningSessionEntity(
                songId = song.id,
                songTitleSnapshot = song.title,
                artistSnapshot = song.artist,
                albumSnapshot = song.album,
                genreSnapshot = "Electronic",
                sessionStart = dayTime,
                sessionEnd = dayTime + 120_000L,
                actualListenedMs = 120_000L,
                completionStatus = ListeningSessionEntity.STATUS_SKIPPED,
                playbackSource = "LIBRARY",
                endReason = ListeningSessionEntity.REASON_SKIPPED_NEXT,
                localDayKey = "2026-03-10",
                utcOffsetMinutes = 0,
                isQualifiedPlay = false,
                sourceType = ListeningSessionEntity.SOURCE_LIBRARY,
                forwardSeekCount = 2,
                backwardSeekCount = 1,
                forwardSeekDistanceMs = 20_000L,
                backwardSeekDistanceMs = 5_000L,
                resumeCount = 1,
                replayCount = 0,
                maxUninterruptedMs = 60_000L,
                endPositionMs = 45_000L,
                shuffleEnabledUsed = true,
                repeatModeUsed = ListeningSessionEntity.REPEAT_ONE,
                playbackSpeedUsed = 1.5f,
                screenOffListenedMs = 80_000L,
                hasScreenOffMeasurement = true,
                trackingSchemaVersion = ListeningSessionEntity.TRACKING_VERSION_V9
            )
        )
        db.listeningDao().insertBehaviorEvent(
            PlaybackBehaviorEventEntity(
                eventType = PlaybackBehaviorEventEntity.EVENT_SHUFFLE_TOGGLE,
                songId = song.id,
                sourceType = ListeningSessionEntity.SOURCE_LIBRARY,
                detail = "on",
                timestampMs = dayTime + 1_000L,
                localDayKey = "2026-03-10",
                utcOffsetMinutes = 0
            )
        )

        val exportFile = File(context.cacheDir, "phase4_backup_test.json")
        val legacyFile = File(context.cacheDir, "phase4_legacy_v3_test.json")
        try {
            backupManager.exportBackupToUri(android.net.Uri.fromFile(exportFile))
            db.listeningDao().clearAllSessions()
            db.listeningDao().clearAllBehaviorEvents()

            backupManager.importBackupFromUri(android.net.Uri.fromFile(exportFile), RestoreMode.REPLACE)
            val restoredSession = db.listeningDao().getAllSessionsOnce().single()
            assertEquals(ListeningSessionEntity.TRACKING_VERSION_V9, restoredSession.trackingSchemaVersion)
            assertEquals(2, restoredSession.forwardSeekCount)
            assertEquals(45_000L, restoredSession.endPositionMs)
            assertEquals(80_000L, restoredSession.screenOffListenedMs)
            assertTrue(restoredSession.hasScreenOffMeasurement)
            assertEquals(1.5f, restoredSession.playbackSpeedUsed, 0.001f)
            assertEquals(1, db.listeningDao().getAllBehaviorEventsOnce().size)

            // Also verify pre-event v3 JSON (missing playbackBehaviorEvents) restores cleanly
            val legacyV3Json = """
                {
                  "schemaVersion": 3,
                  "exportedAt": 1770000000000,
                  "songUriById": { "77": "${song.audioUri}" },
                  "listeningSessions": [
                    {
                      "id": 1,
                      "songId": 77,
                      "songTitleSnapshot": "Roundtrip Song",
                      "artistSnapshot": "Echo",
                      "albumSnapshot": "Album",
                      "genreSnapshot": "",
                      "sessionStart": 1773151200000,
                      "sessionEnd": 1773151300000,
                      "actualListenedMs": 100000,
                      "completionStatus": "COMPLETED",
                      "playbackSource": "LIBRARY"
                    }
                  ]
                }
            """.trimIndent()
            legacyFile.writeText(legacyV3Json)
            val res = backupManager.importBackupFromUri(
                android.net.Uri.fromFile(legacyFile),
                RestoreMode.REPLACE
            )
            assertEquals(1, res.sessionsRestored)
            assertTrue(db.listeningDao().getAllBehaviorEventsOnce().isEmpty())
        } finally {
            exportFile.delete()
            legacyFile.delete()
        }
    }

    @Test
    fun `ordered queue indices reflect active timeline shuffle order without mutating backing order`() {
        val shuffledOrder = intArrayOf(2, 0, 3, 1)
        val fakeTimeline = object : Timeline() {
            override fun getWindowCount(): Int = shuffledOrder.size
            override fun getPeriodCount(): Int = shuffledOrder.size
            override fun getFirstWindowIndex(shuffleModeEnabled: Boolean): Int =
                if (shuffleModeEnabled) shuffledOrder[0] else 0

            override fun getNextWindowIndex(windowIndex: Int, repeatMode: Int, shuffleModeEnabled: Boolean): Int {
                if (!shuffleModeEnabled) {
                    return if (windowIndex + 1 < windowCount) windowIndex + 1 else androidx.media3.common.C.INDEX_UNSET
                }
                val pos = shuffledOrder.indexOf(windowIndex)
                return if (pos >= 0 && pos + 1 < shuffledOrder.size) {
                    shuffledOrder[pos + 1]
                } else {
                    androidx.media3.common.C.INDEX_UNSET
                }
            }

            override fun getWindow(windowIndex: Int, window: Window, defaultPositionProjectionUs: Long): Window =
                Window()

            override fun getPeriod(periodIndex: Int, period: Period, setIds: Boolean): Period = Period()
            override fun getIndexOfPeriod(uid: Any): Int = 0
            override fun getUidOfPeriod(periodIndex: Int): Any = periodIndex
        }

        val offIndices = PlaybackController.QueueOperations.computeOrderedQueueIndices(
            timeline = fakeTimeline,
            queueSize = 4,
            shuffleEnabled = false
        )
        assertEquals(listOf(0, 1, 2, 3), offIndices)

        val onIndices = PlaybackController.QueueOperations.computeOrderedQueueIndices(
            timeline = fakeTimeline,
            queueSize = 4,
            shuffleEnabled = true
        )
        assertEquals(listOf(2, 0, 3, 1), onIndices)
    }

    @Test
    fun `wrapped extended engine computes bounded queries, collabs, skips vs stops, comebacks, comparisons, and receipts`() = runBlocking {
        // Songs: Collab track (Alice / Bob), Solo tracks for LP album, New track added recently, Unplayed track
        val collabSong = seedSong(
            title = "Neon Skyline",
            artist = "Alice/Bob",
            album = "After Midnight LP",
            durationMs = 200_000L,
            trackNumber = 1,
            year = 2025,
            dateAdded = utcMs(2025, 2, 1, 10, 0),
            uriSuffix = "neon"
        )
        val lpTrack2 = seedSong(
            title = "Neon Outro",
            artist = "Alice",
            album = "After Midnight LP",
            durationMs = 180_000L,
            trackNumber = 2,
            year = 2025,
            dateAdded = utcMs(2025, 2, 1, 10, 0),
            uriSuffix = "neon_outro"
        )
        val lpTrack3 = seedSong(
            title = "Dawn Reprise",
            artist = "Alice",
            album = "After Midnight LP",
            durationMs = 180_000L,
            trackNumber = 3,
            year = 2025,
            dateAdded = utcMs(2025, 2, 1, 10, 0),
            uriSuffix = "dawn_reprise"
        )
        val comebackSong = seedSong(
            title = "Dusty Vinyl",
            artist = "Solo Star",
            album = "Vault",
            durationMs = 220_000L,
            trackNumber = 1,
            year = 2010,
            dateAdded = utcMs(2025, 1, 1, 10, 0),
            uriSuffix = "dusty"
        )
        val tiedA = seedSong(
            title = "Echo Alpha",
            artist = "Solo Star",
            album = "Singles",
            durationMs = 180_000L,
            dateAdded = utcMs(2026, 3, 2, 9, 0),
            uriSuffix = "echo_a"
        )
        val tiedB = seedSong(
            title = "Echo Beta",
            artist = "Other Act",
            album = "Singles",
            durationMs = 180_000L,
            dateAdded = utcMs(2026, 3, 2, 9, 0),
            uriSuffix = "echo_b"
        )
        // Added in March 2026 but never played
        seedSong(
            title = "Unheard Gem",
            artist = "Fresh Artist",
            album = "New Tape",
            durationMs = 200_000L,
            dateAdded = utcMs(2026, 3, 12, 12, 0),
            uriSuffix = "unheard"
        )

        // Genre & Artist Intelligence metadata
        val synthGenreId = db.genreDao().insertGenre(GenreEntity(name = "Synthwave", normalizedName = "synthwave", category = "Electronic", colorHex = 0xFFE94E8AL))
        val dreamGenreId = db.genreDao().insertGenre(GenreEntity(name = "Dream Pop", normalizedName = "dream pop", category = "Indie", colorHex = 0xFF4ECDC4L))
        db.genreDao().attachGenreToSong(SongGenreCrossRef(collabSong.id, synthGenreId))
        db.genreDao().attachGenreToSong(SongGenreCrossRef(collabSong.id, dreamGenreId))
        // comebackSong & tiedA/B intentionally unclassified to test Unclassified genre share

        val aliceId = db.artistDao().insertArtist(ArtistEntity(name = "Alice", normalizedKey = "alice"))
        db.artistDao().insertAlias(ArtistAliasEntity(artistId = aliceId, aliasName = "A.L.I.C.E", normalizedAlias = "a l i c e"))

        // Prior year 2025 + dormant comeback baseline (Jan 2026, 50+ days before March)
        db.listeningDao().insertSession(
            ListeningSessionEntity(
                songId = comebackSong.id,
                songTitleSnapshot = comebackSong.title,
                artistSnapshot = comebackSong.artist,
                albumSnapshot = comebackSong.album,
                genreSnapshot = "",
                sessionStart = utcMs(2025, 11, 10, 20, 0),
                sessionEnd = utcMs(2025, 11, 10, 20, 3),
                actualListenedMs = 180_000L,
                completionStatus = ListeningSessionEntity.STATUS_COMPLETED,
                playbackSource = "LIBRARY",
                endReason = ListeningSessionEntity.REASON_NATURAL_END,
                localDayKey = "2025-11-10",
                utcOffsetMinutes = 0,
                trackingSchemaVersion = ListeningSessionEntity.TRACKING_VERSION_LEGACY
            )
        )
        db.listeningDao().insertSession(
            ListeningSessionEntity(
                songId = comebackSong.id,
                songTitleSnapshot = comebackSong.title,
                artistSnapshot = comebackSong.artist,
                albumSnapshot = comebackSong.album,
                genreSnapshot = "",
                sessionStart = utcMs(2026, 1, 5, 10, 0),
                sessionEnd = utcMs(2026, 1, 5, 10, 3),
                actualListenedMs = 180_000L,
                completionStatus = ListeningSessionEntity.STATUS_COMPLETED,
                playbackSource = "LIBRARY",
                endReason = ListeningSessionEntity.REASON_NATURAL_END,
                localDayKey = "2026-01-05",
                utcOffsetMinutes = 0,
                trackingSchemaVersion = ListeningSessionEntity.TRACKING_VERSION_LEGACY
            )
        )

        // February 2026 baseline (Feb 25 -> 18d before Mar 15, so <30d comeback threshold, for MoM comparison)
        db.listeningDao().insertSession(
            ListeningSessionEntity(
                songId = collabSong.id,
                songTitleSnapshot = collabSong.title,
                artistSnapshot = collabSong.artist,
                albumSnapshot = collabSong.album,
                genreSnapshot = "Synthwave; Dream Pop",
                sessionStart = utcMs(2026, 2, 25, 19, 0),
                sessionEnd = utcMs(2026, 2, 25, 19, 3),
                actualListenedMs = 180_000L,
                completionStatus = ListeningSessionEntity.STATUS_COMPLETED,
                playbackSource = "LIBRARY",
                endReason = ListeningSessionEntity.REASON_NATURAL_END,
                localDayKey = "2026-02-25",
                utcOffsetMinutes = 0
            )
        )

        // March 2026 sessions:
        // 1) Front-to-back LP run: collabSong (200s) then lpTrack2 (180s) within 2 minutes on Mar 15
        db.listeningDao().insertSession(
            ListeningSessionEntity(
                songId = collabSong.id,
                songTitleSnapshot = collabSong.title,
                artistSnapshot = collabSong.artist,
                albumSnapshot = collabSong.album,
                genreSnapshot = "Synthwave; Dream Pop",
                sessionStart = utcMs(2026, 3, 15, 22, 0),
                sessionEnd = utcMs(2026, 3, 15, 22, 3),
                actualListenedMs = 200_000L,
                completionStatus = ListeningSessionEntity.STATUS_COMPLETED,
                playbackSource = "ALBUM:After Midnight LP",
                endReason = ListeningSessionEntity.REASON_NATURAL_END,
                localDayKey = "2026-03-15",
                utcOffsetMinutes = 0,
                sourceType = ListeningSessionEntity.SOURCE_ALBUM,
                shuffleEnabledUsed = false,
                repeatModeUsed = ListeningSessionEntity.REPEAT_OFF,
                playbackSpeedUsed = 1.0f,
                screenOffListenedMs = 150_000L,
                hasScreenOffMeasurement = true,
                trackingSchemaVersion = ListeningSessionEntity.TRACKING_VERSION_V9
            )
        )
        db.listeningDao().insertSession(
            ListeningSessionEntity(
                songId = lpTrack2.id,
                songTitleSnapshot = lpTrack2.title,
                artistSnapshot = lpTrack2.artist,
                albumSnapshot = lpTrack2.album,
                genreSnapshot = "",
                sessionStart = utcMs(2026, 3, 15, 22, 4),
                sessionEnd = utcMs(2026, 3, 15, 22, 7),
                actualListenedMs = 180_000L,
                completionStatus = ListeningSessionEntity.STATUS_COMPLETED,
                playbackSource = "ALBUM:After Midnight LP",
                endReason = ListeningSessionEntity.REASON_NATURAL_END,
                localDayKey = "2026-03-15",
                utcOffsetMinutes = 0,
                sourceType = ListeningSessionEntity.SOURCE_ALBUM,
                shuffleEnabledUsed = false,
                repeatModeUsed = ListeningSessionEntity.REPEAT_OFF,
                playbackSpeedUsed = 1.0f,
                screenOffListenedMs = 180_000L,
                hasScreenOffMeasurement = true,
                trackingSchemaVersion = ListeningSessionEntity.TRACKING_VERSION_V9
            )
        )
        db.listeningDao().insertSession(
            ListeningSessionEntity(
                songId = lpTrack3.id,
                songTitleSnapshot = lpTrack3.title,
                artistSnapshot = lpTrack3.artist,
                albumSnapshot = lpTrack3.album,
                genreSnapshot = "",
                sessionStart = utcMs(2026, 3, 15, 22, 8),
                sessionEnd = utcMs(2026, 3, 15, 22, 11),
                actualListenedMs = 180_000L,
                completionStatus = ListeningSessionEntity.STATUS_COMPLETED,
                playbackSource = "ALBUM:After Midnight LP",
                endReason = ListeningSessionEntity.REASON_NATURAL_END,
                localDayKey = "2026-03-15",
                utcOffsetMinutes = 0,
                sourceType = ListeningSessionEntity.SOURCE_ALBUM,
                shuffleEnabledUsed = false,
                repeatModeUsed = ListeningSessionEntity.REPEAT_OFF,
                playbackSpeedUsed = 1.0f,
                screenOffListenedMs = 180_000L,
                hasScreenOffMeasurement = true,
                trackingSchemaVersion = ListeningSessionEntity.TRACKING_VERSION_V9
            )
        )

        // 2) Dormant comeback in March (> 30d after Jan 5 -> Mar 20)
        db.listeningDao().insertSession(
            ListeningSessionEntity(
                songId = comebackSong.id,
                songTitleSnapshot = comebackSong.title,
                artistSnapshot = comebackSong.artist,
                albumSnapshot = comebackSong.album,
                genreSnapshot = "",
                sessionStart = utcMs(2026, 3, 20, 15, 0),
                sessionEnd = utcMs(2026, 3, 20, 15, 2),
                actualListenedMs = 120_000L,
                completionStatus = ListeningSessionEntity.STATUS_COMPLETED,
                playbackSource = "LIBRARY",
                endReason = ListeningSessionEntity.REASON_NATURAL_END,
                localDayKey = "2026-03-20",
                utcOffsetMinutes = 0,
                shuffleEnabledUsed = true,
                trackingSchemaVersion = ListeningSessionEntity.TRACKING_VERSION_V9
            )
        )

        // 3) Explicit skip (v9 with endPositionMs = 12s) vs manual stop (REASON_STOPPED)
        db.listeningDao().insertSession(
            ListeningSessionEntity(
                songId = tiedA.id,
                songTitleSnapshot = tiedA.title,
                artistSnapshot = tiedA.artist,
                albumSnapshot = tiedA.album,
                genreSnapshot = "",
                sessionStart = utcMs(2026, 3, 21, 9, 0),
                sessionEnd = utcMs(2026, 3, 21, 9, 0) + 12_000L,
                actualListenedMs = 12_000L,
                completionStatus = ListeningSessionEntity.STATUS_SKIPPED,
                playbackSource = "LIBRARY",
                endReason = ListeningSessionEntity.REASON_SKIPPED_NEXT,
                localDayKey = "2026-03-21",
                utcOffsetMinutes = 0,
                isQualifiedPlay = false,
                endPositionMs = 12_000L,
                trackingSchemaVersion = ListeningSessionEntity.TRACKING_VERSION_V9
            )
        )
        db.listeningDao().insertSession(
            ListeningSessionEntity(
                songId = tiedB.id,
                songTitleSnapshot = tiedB.title,
                artistSnapshot = tiedB.artist,
                albumSnapshot = tiedB.album,
                genreSnapshot = "",
                sessionStart = utcMs(2026, 3, 22, 9, 0),
                sessionEnd = utcMs(2026, 3, 22, 9, 0) + 12_000L,
                actualListenedMs = 12_000L,
                completionStatus = ListeningSessionEntity.STATUS_SKIPPED,
                playbackSource = "LIBRARY",
                endReason = ListeningSessionEntity.REASON_STOPPED,
                localDayKey = "2026-03-22",
                utcOffsetMinutes = 0,
                isQualifiedPlay = false,
                endPositionMs = 12_000L,
                trackingSchemaVersion = ListeningSessionEntity.TRACKING_VERSION_V9
            )
        )

        // Spy on ListeningDao to verify CalendarMonth / CustomRange / Last90Days never call full scan
        val fullScanCalls = AtomicInteger(0)
        val spyingDao = object : ListeningDao by db.listeningDao() {
            override suspend fun getAllSessionsOnce(): List<ListeningSessionEntity> {
                fullScanCalls.incrementAndGet()
                return db.listeningDao().getAllSessionsOnce()
            }
        }

        val generator = WrappedReportGenerator(
            listeningDao = spyingDao,
            songDao = db.songDao(),
            tagDao = db.tagDao(),
            genreDao = db.genreDao(),
            journalDao = db.journalDao(),
            artistDao = db.artistDao()
        )
        val nowMar31 = utcMs(2026, 3, 31, 23, 59)

        val marchReport = generator.generate(WrappedPeriod.CalendarMonth(2026, 3), nowMar31, utc)
        assertTrue(marchReport.hasData)
        assertEquals(0, fullScanCalls.get())
        assertEquals(31, marchReport.calendarHeatmap.size)
        assertEquals(1, marchReport.extended.overview.explicitSkips) // stopped separated!
        assertEquals(1, marchReport.extended.overview.stoppedOrInterruptedCount)
        assertEquals(12_000L, marchReport.extended.skipDeepStats.avgSkipPositionMs)

        // Collab artist attribution + overlap disclosure
        assertNotNull(marchReport.extended.artistUniverse.collabOverlapDisclosure)
        assertNotNull(marchReport.extended.artistUniverse.topCollabPair)
        assertEquals("Alice", marchReport.extended.artistUniverse.topArtists.first().artistName)

        // Album front-to-back run & explored %
        val lpAlbum = marchReport.extended.topAlbums.first { it.albumName == "After Midnight LP" }
        assertEquals(3, lpAlbum.heardTracksCount)
        assertEquals(3, lpAlbum.libraryTracksCount)
        assertEquals(100.0, lpAlbum.exploredPercent, 0.1)
        assertEquals(1, lpAlbum.frontToBackRunCount)

        // Genre fractional split + Unclassified disclosure
        assertTrue(marchReport.extended.genreUniverse.unclassifiedMs > 0L)
        assertTrue(marchReport.extended.genreUniverse.stats.any { it.name == "Synthwave" })
        assertTrue(marchReport.extended.genreUniverse.stats.any { it.name == "Dream Pop" })

        // Dormant comeback & library additions vs discoveries
        assertEquals(1, marchReport.extended.discoveryDeepStats.dormantComebacks.size)
        assertEquals("Dusty Vinyl", marchReport.extended.discoveryDeepStats.dormantComebacks.single().title)
        assertTrue(marchReport.extended.discoveryDeepStats.unplayedNewAdditionTitles.contains("Unheard Gem"))

        // Tied ranks on Echo Alpha vs Echo Beta (12_000ms each)
        val echoAlpha = marchReport.extended.songsByTime.first { it.title == "Echo Alpha" }
        val echoBeta = marchReport.extended.songsByTime.first { it.title == "Echo Beta" }
        assertEquals(echoAlpha.rank, echoBeta.rank)
        assertTrue(echoAlpha.isTiedRank && echoBeta.isTiedRank)

        // Documentary receipts & Month-over-Month comparison
        assertTrue(marchReport.extended.receipts.isNotEmpty())
        assertTrue(marchReport.extended.comparisons.any { it.title.contains("Month-over-Month") })

        // Test CustomRange + Last90Days also keep fullScanCalls == 0
        val customReport = generator.generate(WrappedPeriod.CustomRange("2026-03-15", "2026-03-22"), nowMar31, utc)
        assertTrue(customReport.hasData)
        assertEquals(8, customReport.calendarHeatmap.size)
        assertEquals(0, fullScanCalls.get())

        val last90 = generator.generate(WrappedPeriod.Last90Days, nowMar31, utc)
        assertTrue(last90.hasData)
        assertEquals(0, fullScanCalls.get())

        // Year report preserves partial-year disclosure when queried before Dec 31
        val year2026 = generator.generate(WrappedPeriod.Year(2026), nowMar31, utc)
        assertTrue(year2026.hasData)
        assertTrue(year2026.extended.overview.isPartialPeriod)
        assertTrue(year2026.extended.comparisons.any { it.id == "yoy_comparison" && it.isPartialComparison })
        assertEquals(0, fullScanCalls.get())

        // Pre-v9 Year 2025 should keep v9-only metrics null (never fabricated!)
        val year2025 = generator.generate(WrappedPeriod.Year(2025), nowMar31, utc)
        assertTrue(year2025.hasData)
        assertEquals(0, year2025.extended.behaviorAndModes.v9MeasuredSessionsCount)
        assertNull(year2025.extended.behaviorAndModes.shuffleOnPercent)
        assertNull(year2025.extended.timeAndContext.screenOffSharePercent)
        assertNull(year2025.extended.skipDeepStats.avgSkipPositionMs)
    }

    @Test
    fun `shuffled clear upcoming computes descending indices after current position even at backing end`() {
        val ordered = listOf(0, 3, 1, 2)
        // Playing index 3 (last element in backing list): upcoming shuffled items are 1 and 2 -> [2, 1]
        val toRemoveDesc = PlaybackController.QueueOperations.computeUpcomingIndicesDescending(
            orderedIndices = ordered,
            currentIndex = 3
        )
        assertEquals(listOf(2, 1), toRemoveDesc)

        // Playing index 2 (last element in shuffled order): nothing upcoming
        assertTrue(
            PlaybackController.QueueOperations.computeUpcomingIndicesDescending(
                orderedIndices = ordered,
                currentIndex = 2
            ).isEmpty()
        )
    }

    @Test
    fun `analytics time utils safely handles short or blank localDayKey without substring crash`() {
        val malformedSession = ListeningSessionEntity(
            songId = null,
            songTitleSnapshot = "Edge Track",
            artistSnapshot = "Edge Artist",
            albumSnapshot = "Edge Album",
            genreSnapshot = "",
            sessionStart = utcMs(2026, 4, 10, 12, 0),
            sessionEnd = utcMs(2026, 4, 10, 12, 3),
            actualListenedMs = 180_000L,
            completionStatus = ListeningSessionEntity.STATUS_COMPLETED,
            playbackSource = "LIBRARY",
            localDayKey = "2026",
            utcOffsetMinutes = 0
        )
        assertEquals("2026-04-10", AnalyticsTimeUtils.resolvedLocalDayKey(malformedSession, utc))
        assertEquals("2026-04", AnalyticsTimeUtils.resolvedYearMonthKey(malformedSession, utc))
        assertEquals(2026, AnalyticsTimeUtils.resolvedYear(malformedSession, utc))
    }

    @Test
    fun `audio effects manager serializes rapid updates without reverting state`() = runBlocking {
        settingsRepository.updateSettings {
            it.copy(
                eqEnabled = false,
                eqPresetName = AudioEffectsState.PRESET_FLAT,
                eqBandLevelsMb = emptyList(),
                bassBoostStrength = 0,
                loudnessGainMb = 0
            )
        }
        val manager = AudioEffectsManager(settingsRepository)
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        manager.selectPreset(AudioEffectsState.PRESET_BASS_BOOST)
        manager.setBassBoostStrength(720)
        manager.setLoudnessGain(450)
        manager.setBandLevel(2, 300)

        var attempts = 0
        while (attempts < 40) {
            delay(25)
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            val saved = settingsRepository.getSettingsOnce()
            if (saved.bassBoostStrength == 720 &&
                saved.loudnessGainMb == 450 &&
                saved.eqPresetName == AudioEffectsState.PRESET_CUSTOM &&
                saved.eqBandLevelsMb.getOrNull(2) == 300
            ) {
                break
            }
            attempts++
        }
        Shadows.shadowOf(Looper.getMainLooper()).idle()

        val finalState = manager.state.value
        val finalSaved = settingsRepository.getSettingsOnce()
        assertTrue(finalState.enabled)
        assertEquals(AudioEffectsState.PRESET_CUSTOM, finalState.presetName)
        assertEquals(720, finalState.bassBoostStrength)
        assertEquals(450, finalState.loudnessGainMb)
        assertEquals(300, finalState.bandLevelsMb[2])
        assertEquals(720, finalSaved.bassBoostStrength)
        assertEquals(450, finalSaved.loudnessGainMb)
        assertEquals(AudioEffectsState.PRESET_CUSTOM, finalSaved.eqPresetName)
        manager.release()
    }

    @Test
    fun `analytics viewmodel rapid wrapped period switch settles on latest selection`() = runBlocking {
        val container = AppContainer(context)
        try {
            val vm = AnalyticsViewModel(container)
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            vm.refreshWrappedReport(WrappedPeriod.Last7Days)
            vm.refreshWrappedReport(WrappedPeriod.Last30Days)
            vm.refreshWrappedReport(WrappedPeriod.AllTime)

            var tries = 0
            while (tries < 80 && vm.isWrappedLoading.value) {
                delay(25)
                Shadows.shadowOf(Looper.getMainLooper()).idle()
                tries++
            }
            Shadows.shadowOf(Looper.getMainLooper()).idle()

            assertFalse(vm.isWrappedLoading.value)
            assertEquals(WrappedPeriod.AllTime, vm.wrappedPeriod.value)
            assertEquals(WrappedPeriod.AllTime, vm.wrappedReport.value?.period)
        } finally {
            container.database.close()
        }
    }
}
