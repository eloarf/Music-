package com.example

import android.content.Context
import android.os.Looper
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.example.analytics.AnalyticsTimeUtils
import com.example.analytics.ListeningSessionTracker
import com.example.analytics.WrappedPeriod
import com.example.analytics.WrappedReportGenerator
import com.example.data.database.AppDatabase
import com.example.data.database.dao.ListeningDao
import com.example.data.database.entity.ListeningSessionEntity
import com.example.data.database.entity.SongEntity
import com.example.data.model.toDomain
import com.example.data.repository.AnalyticsRepository
import com.example.data.repository.SettingsRepository
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Calendar
import java.util.TimeZone
import java.util.concurrent.atomic.AtomicInteger

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class Phase2TimeAndScalabilityTest {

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

    private fun utcMillis(year: Int, month: Int, day: Int, hour: Int, minute: Int = 0): Long {
        val tz = TimeZone.getTimeZone("UTC")
        return Calendar.getInstance(tz).apply {
            clear()
            set(year, month - 1, day, hour, minute, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    @Test
    fun `migration 4 to 5 preserves sessions and checkpoints and backfills localDayKey and utcOffsetMinutes`() = runBlocking {
        val dbName = "migration_v4_to_v5_test.db"
        context.deleteDatabase(dbName)

        val helper: SupportSQLiteOpenHelper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(dbName)
                .callback(object : SupportSQLiteOpenHelper.Callback(4) {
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
                                `endReason` TEXT NOT NULL DEFAULT 'UNKNOWN', `checkpointId` TEXT,
                                FOREIGN KEY(`songId`) REFERENCES `songs`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL
                            )
                            """.trimIndent()
                        )
                        db.execSQL("CREATE INDEX IF NOT EXISTS `index_listening_sessions_songId` ON `listening_sessions` (`songId`)")
                        db.execSQL("CREATE INDEX IF NOT EXISTS `index_listening_sessions_sessionStart` ON `listening_sessions` (`sessionStart`)")
                        db.execSQL("CREATE INDEX IF NOT EXISTS `index_listening_sessions_completionStatus` ON `listening_sessions` (`completionStatus`)")
                        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_listening_sessions_checkpointId` ON `listening_sessions` (`checkpointId`)")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `active_session_checkpoint` (`id` INTEGER NOT NULL, `checkpointId` TEXT NOT NULL, `songId` INTEGER, `songTitleSnapshot` TEXT NOT NULL, `artistSnapshot` TEXT NOT NULL, `albumSnapshot` TEXT NOT NULL, `genreSnapshot` TEXT NOT NULL, `songDurationMs` INTEGER NOT NULL, `sessionWallStartMs` INTEGER NOT NULL, `accumulatedPlayMs` INTEGER NOT NULL, `lastUpdatedWallMs` INTEGER NOT NULL, `playbackSource` TEXT NOT NULL, PRIMARY KEY(`id`))")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `daily_listening_summaries` (`date` TEXT NOT NULL, `totalListenedMs` INTEGER NOT NULL, `qualifiedPlayCount` INTEGER NOT NULL, `uniqueSongsCount` INTEGER NOT NULL, `uniqueArtistsCount` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`date`))")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `song_lyrics` (`songId` INTEGER NOT NULL, `associatedFileUri` TEXT, `associatedFileName` TEXT, `lyricsText` TEXT, `isSynchronized` INTEGER NOT NULL, `sourceType` TEXT NOT NULL, `offsetMs` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`songId`), FOREIGN KEY(`songId`) REFERENCES `songs`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE)")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `journal_entries` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `title` TEXT NOT NULL, `content` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, `mood` TEXT, `tagsCsv` TEXT NOT NULL, `rating` INTEGER NOT NULL, `songId` INTEGER, `songTitleSnapshot` TEXT, `artistSnapshot` TEXT, `albumSnapshot` TEXT, `albumKey` TEXT, FOREIGN KEY(`songId`) REFERENCES `songs`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL)")
                        db.execSQL("CREATE INDEX IF NOT EXISTS `index_journal_entries_songId` ON `journal_entries` (`songId`)")
                        db.execSQL("CREATE INDEX IF NOT EXISTS `index_journal_entries_createdAt` ON `journal_entries` (`createdAt`)")
                        db.execSQL("CREATE INDEX IF NOT EXISTS `index_journal_entries_albumKey` ON `journal_entries` (`albumKey`)")

                        db.execSQL(
                            """
                            INSERT INTO listening_sessions (id, songId, songTitleSnapshot, artistSnapshot, albumSnapshot, genreSnapshot, sessionStart, sessionEnd, actualListenedMs, completionStatus, playbackSource, endReason, checkpointId)
                            VALUES (5, NULL, 'V4 Song', 'V4 Artist', 'V4 Album', 'Jazz', 1735689600000, 1735689900000, 300000, 'COMPLETED', 'LIBRARY', 'NATURAL_END', NULL)
                            """.trimIndent()
                        )
                        db.execSQL(
                            """
                            INSERT INTO active_session_checkpoint (id, checkpointId, songId, songTitleSnapshot, artistSnapshot, albumSnapshot, genreSnapshot, songDurationMs, sessionWallStartMs, accumulatedPlayMs, lastUpdatedWallMs, playbackSource)
                            VALUES (1, 'cp-v4-mig', NULL, 'Interrupted Song', 'Art', 'Alb', '', 200000, 1735689600000, 40000, 1735689640000, 'LIBRARY')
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
            val session = migratedDb.listeningDao().getAllSessionsOnce().single()
            assertEquals("V4 Song", session.songTitleSnapshot)
            assertEquals(10, session.localDayKey.length)
            val expectedOffset = AnalyticsTimeUtils.utcOffsetMinutesFor(session.sessionStart)
            assertEquals(expectedOffset, session.utcOffsetMinutes)
            assertEquals(AnalyticsTimeUtils.formatLocalDayKey(session.sessionStart, expectedOffset), session.localDayKey)

            val cp = migratedDb.listeningDao().getActiveCheckpoint()!!
            assertEquals(10, cp.localDayKey.length)
            assertEquals(expectedOffset, cp.utcOffsetMinutes)
        } finally {
            migratedDb.close()
            context.deleteDatabase(dbName)
        }
    }

    @Test
    fun `midnight boundary 2359 to 0001 splits hour and weekday durations proportionally without losing time`() {
        val startMs = utcMillis(2026, 3, 7, 23, 55) // Saturday 23:55 UTC
        val endMs = startMs + 15 * 60_000L         // Sunday 00:10 UTC (5m in Sat 23:00, 10m in Sun 00:00)
        val session = ListeningSessionEntity(
            songId = 1L,
            songTitleSnapshot = "Midnight Train",
            artistSnapshot = "Artist",
            albumSnapshot = "Album",
            genreSnapshot = "",
            sessionStart = startMs,
            sessionEnd = endMs,
            actualListenedMs = 15 * 60_000L,
            completionStatus = ListeningSessionEntity.STATUS_COMPLETED,
            localDayKey = "2026-03-07",
            utcOffsetMinutes = 0
        )

        val slices = AnalyticsTimeUtils.splitSessionAcrossLocalHours(session)
        assertEquals(2, slices.size)
        assertEquals("2026-03-07", slices[0].localDayKey)
        assertEquals(5, slices[0].weekdayMon0) // Saturday
        assertEquals(23, slices[0].hourOfDay)
        assertEquals(5 * 60_000L, slices[0].durationMs)

        assertEquals("2026-03-08", slices[1].localDayKey)
        assertEquals(6, slices[1].weekdayMon0) // Sunday
        assertEquals(0, slices[1].hourOfDay)
        assertEquals(10 * 60_000L, slices[1].durationMs)
    }

    @Test
    fun `streak calculation is immune to DST spring-forward, fall-back, leap years, and timezone shifts`() = runBlocking {
        // 1. Empty history -> 0
        assertEquals(0, AnalyticsTimeUtils.computeLongestStreakDays(emptyList()))
        assertEquals(0, AnalyticsTimeUtils.computeCurrentStreakDays(emptySet(), "2026-03-09"))

        // 2. Leap year Feb 28 -> Feb 29 -> Mar 01 -> 3-day streak; broken on Mar 03 -> still 3
        val leapStreak = AnalyticsTimeUtils.computeLongestStreakDays(
            listOf("2024-02-28", "2024-02-29", "2024-03-01", "2024-03-03")
        )
        assertEquals(3, leapStreak)

        // 3. DST spring-forward day (US Eastern 2026-03-08 is a 23-hour civil day) and fall-back (2026-11-01 is 25h)
        assertEquals(3, AnalyticsTimeUtils.computeLongestStreakDays(listOf("2026-03-07", "2026-03-08", "2026-03-09")))
        assertEquals(3, AnalyticsTimeUtils.computeLongestStreakDays(listOf("2026-10-31", "2026-11-01", "2026-11-02")))

        // 4. Timezone change while traveling: session 1 recorded in Tokyo (+09:00), session 2 recorded in LA (-07:00)
        val songId = db.songDao().insertSong(
            SongEntity(
                audioUri = "content://media/audio/tz1",
                fileName = "tz1.flac",
                title = "Flight",
                artist = "Pilot",
                albumArtist = "Pilot",
                album = "Transit",
                trackNumber = 1,
                durationMs = 180_000L,
                year = 2026,
                fileSizeBytes = 100L,
                dateAdded = 1000L,
                lastModified = 1000L,
                audioFormat = "FLAC"
            )
        )
        val song = db.songDao().getSongById(songId)!!.toDomain()
        val settingsRepo = SettingsRepository(context)
        val analyticsRepo = AnalyticsRepository(db.listeningDao(), db.songDao(), db.genreDao())

        var currentWall = utcMillis(2026, 6, 10, 14, 0) // 23:00 in UTC+9 on 2026-06-10
        var currentElapsed = 10_000L
        var currentTz = TimeZone.getTimeZone("GMT+09:00")

        val tracker = ListeningSessionTracker(
            analyticsRepository = analyticsRepo,
            settingsRepository = settingsRepo,
            wallClockMs = { currentWall },
            elapsedClockMs = { currentElapsed },
            timeZoneProvider = { currentTz }
        )

        tracker.onTrackSelected(song, "LIBRARY", isPlayingNow = true)
        currentWall += 120_000L
        currentElapsed += 120_000L
        tracker.onTrackEnded()?.join()

        // User flies across International Date Line to GMT-07:00 on 2026-06-11 local date
        currentTz = TimeZone.getTimeZone("GMT-07:00")
        currentWall = utcMillis(2026, 6, 12, 1, 0) // 18:00 in GMT-7 on 2026-06-11!
        currentElapsed += 500_000L
        tracker.onTrackSelected(song, "LIBRARY", isPlayingNow = true, forceNewSession = true)
        currentWall += 120_000L
        currentElapsed += 120_000L
        tracker.onTrackEnded()?.join()
        tracker.awaitPendingPersistence()

        val sessions = db.listeningDao().getAllSessionsOnce().sortedBy { it.sessionStart }
        assertEquals(2, sessions.size)
        assertEquals("2026-06-10", sessions[0].localDayKey)
        assertEquals(540, sessions[0].utcOffsetMinutes)
        assertEquals("2026-06-11", sessions[1].localDayKey)
        assertEquals(-420, sessions[1].utcOffsetMinutes)

        val report = WrappedReportGenerator(db.listeningDao(), db.songDao(), db.tagDao(), db.genreDao())
            .generate(WrappedPeriod.Year(2026), nowMs = currentWall, timeZone = currentTz)
        assertEquals(2, report.longestStreakDays)
    }

    @Test
    fun `available years selector returns only years with sessions and period boundaries are exact`() = runBlocking {
        val songId = db.songDao().insertSong(
            SongEntity(
                audioUri = "content://media/audio/years",
                fileName = "years.flac",
                title = "Archive",
                artist = "Band",
                albumArtist = "Band",
                album = "Timeline",
                trackNumber = 1,
                durationMs = 200_000L,
                year = 2022,
                fileSizeBytes = 100L,
                dateAdded = 1000L,
                lastModified = 1000L,
                audioFormat = "FLAC"
            )
        )
        val utc = TimeZone.getTimeZone("UTC")
        // 2022 and 2025 have sessions; 2023 and 2024 do NOT
        db.listeningDao().insertSession(
            ListeningSessionEntity(
                songId = songId,
                songTitleSnapshot = "Archive",
                artistSnapshot = "Band",
                albumSnapshot = "Timeline",
                genreSnapshot = "",
                sessionStart = utcMillis(2022, 12, 31, 23, 50),
                sessionEnd = utcMillis(2022, 12, 31, 23, 55),
                actualListenedMs = 300_000L,
                completionStatus = ListeningSessionEntity.STATUS_COMPLETED,
                localDayKey = "2022-12-31",
                utcOffsetMinutes = 0
            )
        )
        db.listeningDao().insertSession(
            ListeningSessionEntity(
                songId = songId,
                songTitleSnapshot = "Archive",
                artistSnapshot = "Band",
                albumSnapshot = "Timeline",
                genreSnapshot = "",
                sessionStart = utcMillis(2025, 1, 1, 0, 5),
                sessionEnd = utcMillis(2025, 1, 1, 0, 10),
                actualListenedMs = 300_000L,
                completionStatus = ListeningSessionEntity.STATUS_COMPLETED,
                localDayKey = "2025-01-01",
                utcOffsetMinutes = 0
            )
        )
        // Session on day -10 (outside Last7Days, inside Last30Days)
        val now2025 = utcMillis(2025, 1, 15, 12, 0)
        db.listeningDao().insertSession(
            ListeningSessionEntity(
                songId = songId,
                songTitleSnapshot = "Archive",
                artistSnapshot = "Band",
                albumSnapshot = "Timeline",
                genreSnapshot = "",
                sessionStart = utcMillis(2025, 1, 12, 12, 0),
                sessionEnd = utcMillis(2025, 1, 12, 12, 2),
                actualListenedMs = 120_000L,
                completionStatus = ListeningSessionEntity.STATUS_COMPLETED,
                localDayKey = "2025-01-12",
                utcOffsetMinutes = 0
            )
        )

        val repo = AnalyticsRepository(db.listeningDao(), db.songDao(), db.genreDao())
        assertEquals(listOf(2025, 2022), repo.getAvailableSessionYearsOnce())

        val gen = WrappedReportGenerator(db.listeningDao(), db.songDao(), db.tagDao(), db.genreDao())
        assertEquals(300_000L, gen.generate(WrappedPeriod.Year(2022), now2025, utc).totalListenedMs)
        assertFalse(gen.generate(WrappedPeriod.Year(2024), now2025, utc).hasData)
        assertEquals(420_000L, gen.generate(WrappedPeriod.Year(2025), now2025, utc).totalListenedMs)
        assertEquals(120_000L, gen.generate(WrappedPeriod.Last7Days, now2025, utc).totalListenedMs)
        assertEquals(420_000L, gen.generate(WrappedPeriod.Last30Days, now2025, utc).totalListenedMs)
        assertEquals(720_000L, gen.generate(WrappedPeriod.AllTime, now2025, utc).totalListenedMs)
    }

    @Test
    fun `50000-session database uses SQL period queries instead of full scan and runs cleanly`() = runBlocking {
        val songId = db.songDao().insertSong(
            SongEntity(
                audioUri = "content://media/audio/scale",
                fileName = "scale.flac",
                title = "Marathon Track",
                artist = "Scale Artist",
                albumArtist = "Scale Artist",
                album = "Benchmark",
                trackNumber = 1,
                durationMs = 180_000L,
                year = 2024,
                fileSizeBytes = 100L,
                dateAdded = 1000L,
                lastModified = 1000L,
                audioFormat = "FLAC"
            )
        )

        // Seed 50,000 sessions directly via SQLite transaction for fast test fixture setup
        val base2022Ms = utcMillis(2022, 1, 1, 12, 0)
        val sqliteDb = db.openHelper.writableDatabase
        sqliteDb.beginTransaction()
        try {
            val stmt = sqliteDb.compileStatement(
                """
                INSERT INTO listening_sessions (
                    songId, songTitleSnapshot, artistSnapshot, albumSnapshot, genreSnapshot,
                    sessionStart, sessionEnd, actualListenedMs, completionStatus, playbackSource,
                    endReason, checkpointId, localDayKey, utcOffsetMinutes,
                    isQualifiedPlay, sourceType, durationAtPlaybackMs, localStartHour, weekdayMon0,
                    seekCount, totalSeekDistanceMs, wasInterrupted, isBackgroundPlayback, isReplayed
                ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """.trimIndent()
            )
            for (i in 0 until 50_000) {
                val start = base2022Ms + i.toLong() * 3_600_000L // ~5.7 years hourly spacing
                val dayKey = AnalyticsTimeUtils.formatLocalDayKey(start, 0)
                stmt.clearBindings()
                stmt.bindLong(1, songId)
                stmt.bindString(2, "Marathon Track")
                stmt.bindString(3, "Scale Artist")
                stmt.bindString(4, "Benchmark")
                stmt.bindString(5, "")
                stmt.bindLong(6, start)
                stmt.bindLong(7, start + 60_000L)
                stmt.bindLong(8, 60_000L)
                stmt.bindString(9, ListeningSessionEntity.STATUS_COMPLETED)
                stmt.bindString(10, "LIBRARY")
                stmt.bindString(11, ListeningSessionEntity.REASON_NATURAL_END)
                stmt.bindNull(12)
                stmt.bindString(13, dayKey)
                stmt.bindLong(14, 0L)
                stmt.bindLong(15, 1L)
                stmt.bindString(16, ListeningSessionEntity.SOURCE_LIBRARY)
                stmt.bindLong(17, 180_000L)
                stmt.bindLong(18, AnalyticsTimeUtils.localHourFor(start, 0).toLong())
                stmt.bindLong(19, AnalyticsTimeUtils.weekdayMon0For(start, 0).toLong())
                stmt.bindLong(20, 0L)
                stmt.bindLong(21, 0L)
                stmt.bindLong(22, 0L)
                stmt.bindLong(23, 0L)
                stmt.bindLong(24, 0L)
                stmt.executeInsert()
            }
            sqliteDb.setTransactionSuccessful()
        } finally {
            sqliteDb.endTransaction()
        }

        val fullScanCalls = AtomicInteger(0)
        var sqlRanOffMainThread = false
        val spyingDao = object : ListeningDao by db.listeningDao() {
            override suspend fun getAllSessionsOnce(): List<ListeningSessionEntity> {
                fullScanCalls.incrementAndGet()
                return db.listeningDao().getAllSessionsOnce()
            }

            override suspend fun getSessionsForYear(
                yearStartKey: String,
                nextYearStartKey: String,
                startMillis: Long,
                endMillis: Long
            ): List<ListeningSessionEntity> {
                sqlRanOffMainThread = Looper.myLooper() != Looper.getMainLooper()
                return db.listeningDao().getSessionsForYear(yearStartKey, nextYearStartKey, startMillis, endMillis)
            }
        }

        val generator = WrappedReportGenerator(spyingDao, db.songDao(), db.tagDao(), db.genreDao())
        val utc = TimeZone.getTimeZone("UTC")
        val now2025 = utcMillis(2025, 12, 31, 23, 0)

        // Generate 2025 Year and Last30Days reports on a 50k-row database; must run on Dispatchers.IO and avoid full scan!
        val yearReport = generator.generate(WrappedPeriod.Year(2025), now2025, utc)
        val thirtyDayReport = generator.generate(WrappedPeriod.Last30Days, now2025, utc)

        assertTrue("Expected Dispatchers.IO execution off MainLooper", sqlRanOffMainThread)
        assertEquals("Bounded Wrapped periods must NOT call getAllSessionsOnce()", 0, fullScanCalls.get())
        assertTrue(yearReport.hasData)
        assertEquals(365 * 24, yearReport.qualifiedPlays)
        assertTrue(thirtyDayReport.hasData)
        assertEquals(30 * 24, thirtyDayReport.qualifiedPlays)
    }
}
