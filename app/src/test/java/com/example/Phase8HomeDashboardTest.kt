package com.example

import android.content.Context
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.example.analytics.ListeningSessionTracker
import com.example.data.database.AppDatabase
import com.example.data.database.entity.ListeningSessionEntity
import com.example.data.database.entity.PlaylistEntity
import com.example.data.database.entity.PlaylistSongEntity
import com.example.data.database.entity.SongEntity
import com.example.data.model.GlanceStatMetric
import com.example.data.model.HomeLayoutDensity
import com.example.data.model.HomeSections
import com.example.data.model.PlaybackResumeSnapshot
import com.example.data.model.toDomain
import com.example.data.repository.AnalyticsRepository
import com.example.data.repository.SettingsRepository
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
import java.util.TimeZone

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class Phase8HomeDashboardTest {

    private lateinit var context: Context
    private lateinit var db: AppDatabase
    private lateinit var settingsRepository: SettingsRepository

    private var fakeWallMs = 1_772_800_000_000L
    private var fakeElapsedMs = 20_000L
    private var fakeInBackground = false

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

    private fun seedSong(title: String, suffix: String) = runBlocking {
        val id = db.songDao().insertSong(
            SongEntity(
                audioUri = "content://media/audio/$suffix",
                fileName = "$suffix.mp3",
                title = title,
                artist = "Artist $suffix",
                albumArtist = "Artist $suffix",
                album = "Album $suffix",
                trackNumber = 1,
                durationMs = 200_000L,
                year = 2024,
                fileSizeBytes = 5_000_000L,
                dateAdded = 1000L,
                lastModified = 1000L,
                audioFormat = "MP3"
            )
        )
        db.songDao().getSongById(id)!!.toDomain()
    }

    @Test
    fun `strict playlist attribution excludes library plays of same song and excludes queued extras`() = runBlocking {
        val songInPlaylist = seedSong("Midnight Echo", "echo")
        val queuedSong = seedSong("Detour", "detour")

        val playlistId = db.playlistDao().insertPlaylist(
            PlaylistEntity(name = "Late Night Walk", description = "")
        )
        db.playlistDao().insertPlaylistSong(
            PlaylistSongEntity(playlistId = playlistId, songId = songInPlaylist.id, position = 0, dateAdded = 1000L)
        )

        val repo = AnalyticsRepository(db.listeningDao(), db.songDao(), db.genreDao())
        val tracker = ListeningSessionTracker(
            analyticsRepository = repo,
            settingsRepository = settingsRepository,
            wallClockMs = { fakeWallMs },
            elapsedClockMs = { fakeElapsedMs },
            checkpointIntervalMs = 60_000L,
            timeZoneProvider = { TimeZone.getTimeZone("UTC") },
            isBackgroundProvider = { fakeInBackground }
        )

        // 1. Play the song FROM LIBRARY -> must NOT credit playlist
        tracker.onTrackSelected(
            song = songInPlaylist,
            source = "LIBRARY",
            isPlayingNow = true,
            sourceType = ListeningSessionEntity.SOURCE_LIBRARY,
            sourcePlaylistId = null
        )
        fakeWallMs += 60_000L
        fakeElapsedMs += 60_000L

        // 2. Play the song FROM PLAYLIST (starts foreground, then moves to background) -> MUST credit playlist + background flag
        tracker.onTrackSelected(
            song = songInPlaylist,
            source = "PLAYLIST:Late Night Walk",
            isPlayingNow = true,
            previousEndReason = ListeningSessionEntity.REASON_QUEUE_CHANGED,
            forceNewSession = true,
            sourceType = ListeningSessionEntity.SOURCE_PLAYLIST,
            sourcePlaylistId = playlistId
        )
        fakeInBackground = true
        tracker.onPlayingStateChanged(true)
        fakeWallMs += 90_000L
        fakeElapsedMs += 90_000L

        // 3. Queued song played next -> sourceType=QUEUE, sourcePlaylistId=null
        fakeInBackground = false
        tracker.recordSeek(15_000L)
        tracker.onTrackSelected(
            song = queuedSong,
            source = "QUEUE",
            isPlayingNow = true,
            previousEndReason = ListeningSessionEntity.REASON_NATURAL_END,
            forceNewSession = true,
            sourceType = ListeningSessionEntity.SOURCE_QUEUE,
            sourcePlaylistId = null
        )
        fakeWallMs += 50_000L
        fakeElapsedMs += 50_000L
        tracker.onStopPlayback()?.join()
        tracker.awaitPendingPersistence()

        val aggregates = db.listeningDao().observePlaylistListeningAggregates().first()
        assertEquals(1, aggregates.size)
        assertEquals(playlistId, aggregates.first().playlistId)
        assertEquals(90_000L, aggregates.first().totalListenedMs)
        assertEquals(1, aggregates.first().qualifiedPlays)

        val allSessions = db.listeningDao().getAllSessionsOnce().sortedBy { it.sessionStart }
        assertEquals(3, allSessions.size)
        assertEquals(ListeningSessionEntity.SOURCE_LIBRARY, allSessions[0].sourceType)
        assertNull(allSessions[0].sourcePlaylistId)
        assertFalse(allSessions[0].isBackgroundPlayback)

        assertEquals(ListeningSessionEntity.SOURCE_PLAYLIST, allSessions[1].sourceType)
        assertEquals(playlistId, allSessions[1].sourcePlaylistId)
        assertTrue(allSessions[1].isBackgroundPlayback)
        assertEquals(1, allSessions[1].seekCount)
        assertEquals(15_000L, allSessions[1].totalSeekDistanceMs)
        assertTrue(allSessions[1].isReplayed) // replayed same song within 15 min window

        assertEquals(ListeningSessionEntity.SOURCE_QUEUE, allSessions[2].sourceType)
        assertNull(allSessions[2].sourcePlaylistId)
    }

    @Test
    fun `home layout customization settings and resume snapshot persist cleanly`() = runBlocking {
        settingsRepository.updateSettings {
            it.copy(
                homeSectionsOrder = listOf(HomeSections.MOST_LISTENED_PLAYLISTS, HomeSections.CONTINUE_LISTENING),
                hiddenHomeSections = setOf(HomeSections.RECENT_JOURNAL),
                homeLayoutDensity = HomeLayoutDensity.COMPACT,
                homePlaylistCardCount = 12,
                homeGlanceMetrics = setOf(GlanceStatMetric.TIME_TODAY.name, GlanceStatMetric.CURRENT_STREAK.name),
                hasSeenQueueGestureHint = true
            )
        }
        val snapshot = PlaybackResumeSnapshot(
            songIds = listOf(10L, 11L),
            currentIndex = 1,
            positionMs = 42_500L,
            source = "PLAYLIST:Focus",
            sourceType = ListeningSessionEntity.SOURCE_PLAYLIST,
            sourcePlaylistId = 5L
        )
        settingsRepository.savePlaybackResumeSnapshot(snapshot)

        val loaded = settingsRepository.getSettingsOnce()
        assertEquals(HomeLayoutDensity.COMPACT, loaded.homeLayoutDensity)
        assertEquals(12, loaded.homePlaylistCardCount)
        assertTrue(HomeSections.RECENT_JOURNAL in loaded.hiddenHomeSections)
        assertTrue(loaded.hasSeenQueueGestureHint)
        assertEquals(
            setOf(GlanceStatMetric.TIME_TODAY.name, GlanceStatMetric.CURRENT_STREAK.name),
            loaded.homeGlanceMetrics
        )

        val restoredSnap = settingsRepository.playbackResumeSnapshot.first()!!
        assertEquals(1, restoredSnap.currentIndex)
        assertEquals(42_500L, restoredSnap.positionMs)
        assertEquals(ListeningSessionEntity.SOURCE_PLAYLIST, restoredSnap.sourceType)
        assertEquals(5L, restoredSnap.sourcePlaylistId)
    }

    @Test
    fun `migration 5 to 6 backfills telemetry columns and preserves existing sessions`() = runBlocking {
        val dbName = "migration_v5_to_v6_test.db"
        context.deleteDatabase(dbName)

        val helper: SupportSQLiteOpenHelper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(dbName)
                .callback(object : SupportSQLiteOpenHelper.Callback(5) {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        db.execSQL("CREATE TABLE IF NOT EXISTS `songs` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `audioUri` TEXT NOT NULL, `fileName` TEXT NOT NULL, `title` TEXT NOT NULL, `artist` TEXT NOT NULL, `albumArtist` TEXT NOT NULL, `album` TEXT NOT NULL, `trackNumber` INTEGER NOT NULL, `durationMs` INTEGER NOT NULL, `year` INTEGER NOT NULL, `artworkPath` TEXT, `fileSizeBytes` INTEGER NOT NULL, `dateAdded` INTEGER NOT NULL, `lastModified` INTEGER NOT NULL, `audioFormat` TEXT NOT NULL, `contentHash` TEXT, `isAvailable` INTEGER NOT NULL, `sourceType` TEXT NOT NULL, `genresEditedByUser` INTEGER NOT NULL, `metadataEditedByUser` INTEGER NOT NULL, `rating` INTEGER NOT NULL DEFAULT 0, `isFavorite` INTEGER NOT NULL DEFAULT 0)")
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
                        db.execSQL("CREATE TABLE IF NOT EXISTS `listening_sessions` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `songId` INTEGER, `songTitleSnapshot` TEXT NOT NULL, `artistSnapshot` TEXT NOT NULL, `albumSnapshot` TEXT NOT NULL, `genreSnapshot` TEXT NOT NULL, `sessionStart` INTEGER NOT NULL, `sessionEnd` INTEGER NOT NULL, `actualListenedMs` INTEGER NOT NULL, `completionStatus` TEXT NOT NULL, `playbackSource` TEXT NOT NULL, `endReason` TEXT NOT NULL DEFAULT 'UNKNOWN', `checkpointId` TEXT, `localDayKey` TEXT NOT NULL DEFAULT '', `utcOffsetMinutes` INTEGER NOT NULL DEFAULT 0, FOREIGN KEY(`songId`) REFERENCES `songs`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL)")
                        db.execSQL("CREATE INDEX IF NOT EXISTS `index_listening_sessions_songId` ON `listening_sessions` (`songId`)")
                        db.execSQL("CREATE INDEX IF NOT EXISTS `index_listening_sessions_sessionStart` ON `listening_sessions` (`sessionStart`)")
                        db.execSQL("CREATE INDEX IF NOT EXISTS `index_listening_sessions_completionStatus` ON `listening_sessions` (`completionStatus`)")
                        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_listening_sessions_checkpointId` ON `listening_sessions` (`checkpointId`)")
                        db.execSQL("CREATE INDEX IF NOT EXISTS `index_listening_sessions_localDayKey` ON `listening_sessions` (`localDayKey`)")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `daily_listening_summaries` (`date` TEXT NOT NULL, `totalListenedMs` INTEGER NOT NULL, `qualifiedPlayCount` INTEGER NOT NULL, `uniqueSongsCount` INTEGER NOT NULL, `uniqueArtistsCount` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`date`))")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `song_lyrics` (`songId` INTEGER NOT NULL, `associatedFileUri` TEXT, `associatedFileName` TEXT, `lyricsText` TEXT, `isSynchronized` INTEGER NOT NULL, `sourceType` TEXT NOT NULL, `offsetMs` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`songId`), FOREIGN KEY(`songId`) REFERENCES `songs`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE)")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `journal_entries` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `title` TEXT NOT NULL, `content` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, `mood` TEXT, `tagsCsv` TEXT NOT NULL, `rating` INTEGER NOT NULL, `songId` INTEGER, `songTitleSnapshot` TEXT, `artistSnapshot` TEXT, `albumSnapshot` TEXT, `albumKey` TEXT, FOREIGN KEY(`songId`) REFERENCES `songs`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL)")
                        db.execSQL("CREATE INDEX IF NOT EXISTS `index_journal_entries_songId` ON `journal_entries` (`songId`)")
                        db.execSQL("CREATE INDEX IF NOT EXISTS `index_journal_entries_createdAt` ON `journal_entries` (`createdAt`)")
                        db.execSQL("CREATE INDEX IF NOT EXISTS `index_journal_entries_albumKey` ON `journal_entries` (`albumKey`)")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `active_session_checkpoint` (`id` INTEGER NOT NULL, `checkpointId` TEXT NOT NULL, `songId` INTEGER, `songTitleSnapshot` TEXT NOT NULL, `artistSnapshot` TEXT NOT NULL, `albumSnapshot` TEXT NOT NULL, `genreSnapshot` TEXT NOT NULL, `songDurationMs` INTEGER NOT NULL, `sessionWallStartMs` INTEGER NOT NULL, `accumulatedPlayMs` INTEGER NOT NULL, `lastUpdatedWallMs` INTEGER NOT NULL, `playbackSource` TEXT NOT NULL, `localDayKey` TEXT NOT NULL DEFAULT '', `utcOffsetMinutes` INTEGER NOT NULL DEFAULT 0, PRIMARY KEY(`id`))")

                        db.execSQL(
                            """
                            INSERT INTO listening_sessions (id, songId, songTitleSnapshot, artistSnapshot, albumSnapshot, genreSnapshot, sessionStart, sessionEnd, actualListenedMs, completionStatus, playbackSource, endReason, localDayKey, utcOffsetMinutes)
                            VALUES (1, NULL, 'V5 Track', 'V5 Artist', 'V5 Album', 'Jazz', 1772800000000, 1772800150000, 150000, 'COMPLETED', 'PLAYLIST:Chill', 'INTERRUPTED', '2026-03-06', 0)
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
            .addMigrations(AppDatabase.MIGRATION_5_6, AppDatabase.MIGRATION_6_7, AppDatabase.MIGRATION_7_8, AppDatabase.MIGRATION_8_9, AppDatabase.MIGRATION_9_10)
            .allowMainThreadQueries()
            .build()

        try {
            val session = migratedDb.listeningDao().getAllSessionsOnce().single()
            assertEquals("V5 Track", session.songTitleSnapshot)
            assertTrue(session.isQualifiedPlay)
            assertEquals(ListeningSessionEntity.SOURCE_PLAYLIST, session.sourceType)
            assertNull(session.sourcePlaylistId)
            assertTrue(session.wasInterrupted)
        } finally {
            migratedDb.close()
            context.deleteDatabase(dbName)
        }
    }
}
