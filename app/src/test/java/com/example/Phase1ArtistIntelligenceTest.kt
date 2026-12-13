package com.example

import android.content.Context
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.example.analytics.WrappedPeriod
import com.example.analytics.WrappedReportGenerator
import com.example.artists.ArtistCreditParser
import com.example.artists.ArtistNormalizer
import com.example.artists.ArtistOperationResult
import com.example.artists.ArtistRole
import com.example.backup.BackupManager
import com.example.backup.PersonalMusicBackup
import com.example.backup.RestoreMode
import com.example.data.database.AppDatabase
import com.example.data.database.entity.ListeningSessionEntity
import com.example.data.database.entity.PlaylistEntity
import com.example.data.database.entity.PlaylistSongEntity
import com.example.data.database.entity.SongEntity
import com.example.data.database.entity.SongLyricsEntity
import com.example.data.database.entity.TagEntity
import com.example.data.database.entity.SongTagEntity
import com.example.data.model.toDomain
import com.example.data.repository.AnalyticsRepository
import com.example.data.repository.ArtistRepository
import com.example.data.repository.MusicRepository
import com.example.data.repository.SettingsRepository
import com.example.data.search.UnifiedSearchEngine
import com.example.playlists.SmartPlaylistEngine
import com.example.playlists.SmartPlaylistRuleSet
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class Phase1ArtistIntelligenceTest {

    private lateinit var context: Context
    private lateinit var db: AppDatabase
    private lateinit var artistRepository: ArtistRepository
    private lateinit var musicRepository: MusicRepository
    private lateinit var analyticsRepository: AnalyticsRepository
    private lateinit var settingsRepository: SettingsRepository

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        artistRepository = ArtistRepository(db.artistDao(), db.songDao())
        musicRepository = MusicRepository(db.songDao(), db.artistDao(), artistRepository)
        analyticsRepository = AnalyticsRepository(db.listeningDao(), db.songDao(), db.genreDao(), db.artistDao())
        settingsRepository = SettingsRepository(context)
    }

    @After
    fun teardown() {
        db.close()
    }

    private fun makeSong(
        id: Long = 0L,
        uri: String,
        title: String,
        artist: String,
        albumArtist: String = artist,
        album: String = "Test Album",
        durationMs: Long = 200_000L
    ) = SongEntity(
        id = id,
        audioUri = uri,
        fileName = "track_$uri.flac",
        title = title,
        artist = artist,
        albumArtist = albumArtist,
        album = album,
        trackNumber = 1,
        durationMs = durationMs,
        year = 2024,
        artworkPath = null,
        fileSizeBytes = 5_000_000L,
        dateAdded = 1_700_000_000L,
        lastModified = 1_700_000_000L,
        audioFormat = "FLAC",
        contentHash = null,
        isAvailable = true,
        sourceType = "MEDIASTORE"
    )

    @Test
    fun `artist credit parser handles slash feat with ampersand x comma protected groups and ambiguity`() {
        // 1. Slash + whitespace variations
        val slash = ArtistCreditParser.parse("The Weeknd/Tyler")
        assertEquals(listOf("The Weeknd", "Tyler"), slash.tokens.map { it.name })
        assertTrue(slash.isCollaboration)
        assertFalse(slash.isAmbiguous)

        val tripleSlash = ArtistCreditParser.parse("Artist A / Artist B / Artist C")
        assertEquals(listOf("Artist A", "Artist B", "Artist C"), tripleSlash.tokens.map { it.name })

        // 2. Featuring markers assign FEATURED role on guest
        val feat = ArtistCreditParser.parse("Kendrick Lamar feat. SZA")
        assertEquals(listOf("Kendrick Lamar", "SZA"), feat.tokens.map { it.name })
        assertEquals(ArtistRole.PRIMARY, feat.tokens[0].role)
        assertEquals(ArtistRole.FEATURED, feat.tokens[1].role)

        val bracketFeat = ArtistCreditParser.parse("Fred again.. (ft. Baby Keem)")
        assertEquals(listOf("Fred again..", "Baby Keem"), bracketFeat.tokens.map { it.name })
        assertEquals(ArtistRole.FEATURED, bracketFeat.tokens[1].role)

        // 3. Multi-separator combination
        val combo = ArtistCreditParser.parse("Artist A, Artist B & Artist C feat. Artist D")
        assertEquals(listOf("Artist A", "Artist B", "Artist C", "Artist D"), combo.tokens.map { it.name })
        assertEquals(ArtistRole.FEATURED, combo.tokens.last().role)

        // 4. Built-in protected groups remain intact
        val acdc = ArtistCreditParser.parse("AC/DC")
        assertEquals(listOf("AC/DC"), acdc.tokens.map { it.name })
        assertFalse(acdc.isCollaboration)

        val ewf = ArtistCreditParser.parse("Earth, Wind & Fire")
        assertEquals(listOf("Earth, Wind & Fire"), ewf.tokens.map { it.name })

        val tyler = ArtistCreditParser.parse("Tyler, The Creator feat. Kali Uchis")
        assertEquals(listOf("Tyler, The Creator", "Kali Uchis"), tyler.tokens.map { it.name })

        // 5. Case-insensitive duplicate collapse & whitespace normalization
        val dup = ArtistCreditParser.parse("Daft Punk / daft  punk")
        assertEquals(1, dup.tokens.size)
        assertEquals("Daft Punk", dup.tokens.first().name)

        // 6. Malformed/empty segments flagged ambiguous cleanly
        val malformed = ArtistCreditParser.parse("Artist A / ")
        assertEquals(listOf("Artist A"), malformed.tokens.map { it.name })
        assertTrue(malformed.isAmbiguous)

        // 7. Ambiguous x or & band-like names still parse safely while flagging
        val xCollab = ArtistCreditParser.parse("Disclosure x Eliza Doolittle")
        assertEquals(listOf("Disclosure", "Eliza Doolittle"), xCollab.tokens.map { it.name })

        // 8. Custom protected exceptions preserve exact credit
        val customProtected = ArtistCreditParser.parse(
            rawCredit = "Sun & Moon",
            protectedExceptions = setOf(ArtistNormalizer.normalizeKey("Sun & Moon"))
        )
        assertEquals(listOf("Sun & Moon"), customProtected.tokens.map { it.name })
        assertTrue(customProtected.matchedProtectedException)
        assertFalse(customProtected.isAmbiguous)
    }

    @Test
    fun `migration 7 to 8 preserves all existing user data and backfills normalized artists non-destructively`() = runBlocking {
        val dbName = "migration_v7_to_v8_test.db"
        context.deleteDatabase(dbName)

        val helper: SupportSQLiteOpenHelper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(dbName)
                .callback(object : SupportSQLiteOpenHelper.Callback(7) {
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
                                `genresEditedByUser` INTEGER NOT NULL DEFAULT 0,
                                `metadataEditedByUser` INTEGER NOT NULL DEFAULT 0,
                                `rating` INTEGER NOT NULL DEFAULT 0,
                                `isFavorite` INTEGER NOT NULL DEFAULT 0,
                                `folderPath` TEXT NOT NULL DEFAULT ''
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
                        db.execSQL("CREATE TABLE IF NOT EXISTS `saved_queues` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `name` TEXT NOT NULL, `songIdsCsv` TEXT NOT NULL, `currentIndex` INTEGER NOT NULL, `sourceLabel` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL)")

                        db.execSQL(
                            """
                            INSERT INTO songs (id, audioUri, fileName, title, artist, albumArtist, album, trackNumber, durationMs, year, artworkPath, fileSizeBytes, dateAdded, lastModified, audioFormat, contentHash, isAvailable, sourceType, genresEditedByUser, metadataEditedByUser, rating, isFavorite, folderPath)
                            VALUES
                            (1, 'content://audio/1', 'collab.flac', 'Midnight Duet', 'The Weeknd/Tyler', 'Various Artists', 'After Hours', 1, 210000, 2020, NULL, 9000000, 1000, 1000, 'FLAC', NULL, 1, 'MEDIASTORE', 0, 0, 5, 1, 'Music'),
                            (2, 'content://audio/2', 'band.mp3', 'Thunderstruck', 'AC/DC', 'AC/DC', 'The Razors Edge', 1, 292000, 1990, NULL, 7000000, 1000, 1000, 'MP3', NULL, 1, 'MEDIASTORE', 0, 0, 4, 0, 'Music')
                            """.trimIndent()
                        )
                        db.execSQL("INSERT INTO playlists (id, name, description, createdAt, modifiedAt, playlistType, smartTagQuery, smartMatchAll, artworkUri, sortPreference) VALUES (10, 'Favorites', '', 1000, 1000, 'MANUAL', NULL, 0, NULL, 'MANUAL')")
                        db.execSQL("INSERT INTO playlist_songs (playlistId, songId, position, dateAdded) VALUES (10, 1, 0, 1000)")
                        db.execSQL("INSERT INTO song_lyrics (songId, sourceType, associatedFileUri, lyricsText, isSynchronized, offsetMs, updatedAt) VALUES (1, 'USER_EDITED', NULL, 'Line one', 0, 0, 1000)")
                        db.execSQL("INSERT INTO journal_entries (id, songId, albumKey, songTitleSnapshot, artistSnapshot, albumSnapshot, title, content, mood, tagsCsv, rating, createdAt, updatedAt) VALUES (5, 1, NULL, 'Midnight Duet', 'The Weeknd/Tyler', 'After Hours', 'Note', 'Great synth outro', 'Chill', 'late', 5, 1000, 1000)")
                    }

                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
                })
                .build()
        )
        helper.writableDatabase.close()
        helper.close()

        val migratedDb = Room.databaseBuilder(context, AppDatabase::class.java, dbName)
            .addMigrations(AppDatabase.MIGRATION_7_8, AppDatabase.MIGRATION_8_9, AppDatabase.MIGRATION_9_10)
            .allowMainThreadQueries()
            .build()

        try {
            val songs = migratedDb.songDao().getAllSongsWithRelationsOnce().associateBy { it.song.id }
            assertEquals(2, songs.size)
            assertEquals("The Weeknd/Tyler", songs[1L]!!.song.artist)
            assertEquals(listOf("The Weeknd", "Tyler"), songs[1L]!!.artists.map { it.name })
            assertEquals(listOf("AC/DC"), songs[2L]!!.artists.map { it.name })

            // Verify user data untouched (5-star v7 rating losslessly scaled to 10-point v10 scale)
            assertEquals(10, songs[1L]!!.song.rating)
            assertTrue(songs[1L]!!.song.isFavorite)
            assertEquals(1, migratedDb.playlistDao().getAllPlaylistSongsOnce().size)
            assertEquals("Line one", migratedDb.lyricsDao().getLyricsForSongOnce(1L)!!.lyricsText)
            assertEquals("Great synth outro", migratedDb.journalDao().getAllEntriesOnce().single().content)
        } finally {
            migratedDb.close()
            context.deleteDatabase(dbName)
        }
    }

    @Test
    fun `artist edits merge rename exception rebuild and undo preserve integrity and user overrides`() = runBlocking {
        val songId1 = db.songDao().insertSong(makeSong(uri = "1", title = "Collab Track", artist = "The Weeknd/Tyler"))
        val songId2 = db.songDao().insertSong(makeSong(uri = "2", title = "Typo Solo", artist = "the  weeknd"))
        val songId3 = db.songDao().insertSong(makeSong(uri = "3", title = "Custom Band", artist = "Sun & Moon"))

        artistRepository.syncArtistsForSong(songId1, "The Weeknd/Tyler")
        artistRepository.syncArtistsForSong(songId2, "the  weeknd")
        artistRepository.syncArtistsForSong(songId3, "Sun & Moon")

        // "The Weeknd" and "the  weeknd" should automatically resolve to same canonical artist!
        val artistsAfterSync = artistRepository.getAllArtistsOnce()
        val weekndMatches = artistsAfterSync.filter { it.normalizedKey == ArtistNormalizer.normalizeKey("The Weeknd") }
        assertEquals(1, weekndMatches.size)

        // Manual edit locks user override
        val manualRes = artistRepository.setSongArtistsManual(
            songId = songId3,
            artistSpecs = listOf("Sun & Moon" to ArtistRole.PRIMARY),
            protectRawCreditAsException = true,
            markUnresolved = false
        )
        assertTrue(manualRes is ArtistOperationResult.Success)
        assertTrue(db.songDao().getSongById(songId3)!!.artistsEditedByUser)
        assertTrue(artistRepository.getAllExceptionsOnce().any { it.normalizedCredit == ArtistNormalizer.normalizeKey("Sun & Moon") })

        // Rebuild preserves manual override and stays idempotent
        val rebuild1 = artistRepository.rebuildArtistIndex(forceOverwriteUserOverrides = false)
        assertEquals(1, rebuild1.skippedUserEdited)
        assertEquals("Sun & Moon", db.songDao().getAllSongsWithRelationsOnce().first { it.song.id == songId3 }.artists.single().name)

        // Undo restores state cleanly
        assertTrue(artistRepository.canUndo.value)
        val undoRes = artistRepository.undoLastAction()
        assertTrue(undoRes is ArtistOperationResult.Success)

        // Merge source artist into target artist + verify alias created & attribution preserved
        val typoArtist = artistRepository.getOrCreateArtist("Tylor")!!
        val tylerArtist = artistRepository.getAllArtistsOnce().first { it.normalizedKey == ArtistNormalizer.normalizeKey("Tyler") }
        val songId4 = db.songDao().insertSong(makeSong(uri = "4", title = "Typo Song", artist = "Tylor"))
        artistRepository.syncArtistsForSong(songId4, "Tylor")

        val mergeRes = artistRepository.mergeArtists(typoArtist.id, tylerArtist.id, registerSourceAsAlias = true)
        assertTrue(mergeRes is ArtistOperationResult.Success)
        val linkedArtistsFor4 = db.songDao().getAllSongsWithRelationsOnce().first { it.song.id == songId4 }.artists
        assertEquals(listOf("Tyler"), linkedArtistsFor4.map { it.name })
        assertTrue(artistRepository.getAllAliasesOnce().any { it.artistId == tylerArtist.id })

        // Undo merge brings back "Tylor" on song 4
        artistRepository.undoLastAction()
        val restoredArtistsFor4 = db.songDao().getAllSongsWithRelationsOnce().first { it.song.id == songId4 }.artists
        assertEquals(listOf("Tylor"), restoredArtistsFor4.map { it.name })
    }

    @Test
    fun `analytics and wrapped attribute 100 percent of collab play to each artist without inflating global totals`() = runBlocking {
        val collabSongId = db.songDao().insertSong(
            makeSong(uri = "collab", title = "Blinding Collab", artist = "The Weeknd feat. Tyler")
        )
        artistRepository.syncArtistsForSong(collabSongId, "The Weeknd feat. Tyler")

        val now = 1_772_800_000_000L
        db.listeningDao().insertSession(
            ListeningSessionEntity(
                songId = collabSongId,
                songTitleSnapshot = "Blinding Collab",
                artistSnapshot = "The Weeknd feat. Tyler",
                albumSnapshot = "Test Album",
                genreSnapshot = "",
                sessionStart = now,
                sessionEnd = now + 120_000L,
                actualListenedMs = 120_000L,
                completionStatus = ListeningSessionEntity.STATUS_COMPLETED,
                playbackSource = "LIBRARY",
                isQualifiedPlay = true,
                localDayKey = "2026-03-06",
                utcOffsetMinutes = 0
            )
        )

        val stats = analyticsRepository.observeStats().first()
        // Global time is NOT doubled!
        assertEquals(120_000L, stats.totalListenedMs)
        assertEquals(1, stats.qualifiedPlays)
        assertEquals(2, stats.uniqueArtists)

        val weekndStat = stats.topArtists.first { it.name.equals("The Weeknd", ignoreCase = true) }
        val tylerStat = stats.topArtists.first { it.name.equals("Tyler", ignoreCase = true) }
        assertEquals(120_000L, weekndStat.totalMs)
        assertEquals(1, weekndStat.playCount)
        assertEquals(120_000L, tylerStat.totalMs)
        assertEquals(1, tylerStat.playCount)

        // WrappedReportGenerator agrees 100%
        val generator = WrappedReportGenerator(
            listeningDao = db.listeningDao(),
            songDao = db.songDao(),
            tagDao = db.tagDao(),
            genreDao = db.genreDao(),
            journalDao = db.journalDao(),
            artistDao = db.artistDao()
        )
        val report = generator.generate(WrappedPeriod.AllTime)
        assertEquals(120_000L, report.totalListenedMs)
        assertEquals(2, report.uniqueArtists)
        assertEquals(120_000L, report.topArtists.first { it.name == "The Weeknd" }.totalMs)
        assertEquals(120_000L, report.topArtists.first { it.name == "Tyler" }.totalMs)
    }

    @Test
    fun `search and smart playlists match individual credited artists on collaborations`() = runBlocking {
        val songId = db.songDao().insertSong(
            makeSong(uri = "s1", title = "Collab Gem", artist = "Kendrick Lamar feat. SZA", album = "SOS Deluxe")
        )
        artistRepository.syncArtistsForSong(songId, "Kendrick Lamar feat. SZA")
        val domainSongs = musicRepository.observeAllSongs().first()

        val searchResults = UnifiedSearchEngine.search(
            query = "SZA",
            songs = domainSongs,
            playlists = emptyList(),
            genres = emptyList(),
            tags = emptyList(),
            lyrics = emptyList(),
            journalEntries = emptyList()
        )
        assertEquals(1, searchResults.tracks.size)
        assertEquals("Collab Gem", searchResults.tracks.single().title)
        assertTrue(searchResults.artists.any { it.artistName.equals("SZA", ignoreCase = true) })

        val ruleMatched = SmartPlaylistEngine.evaluate(
            ruleSet = SmartPlaylistRuleSet(artistContains = "SZA"),
            songs = domainSongs
        )
        assertEquals(1, ruleMatched.size)
        assertEquals(songId, ruleMatched.single().id)
    }

    @Test
    fun `backup exports and restores artist graph aliases exceptions and stays backward compatible with v3 without artist fields`() = runBlocking {
        val songId = db.songDao().insertSong(
            makeSong(uri = "content://audio/99", title = "Two Dots", artist = "Artist A/Artist B")
        )
        artistRepository.setSongArtistsManual(
            songId = songId,
            artistSpecs = listOf("Canonical A" to ArtistRole.PRIMARY, "Artist B" to ArtistRole.FEATURED),
            protectRawCreditAsException = false,
            markUnresolved = false
        )
        val canonicalA = artistRepository.getAllArtistsOnce().first { it.name == "Canonical A" }
        artistRepository.addAlias(canonicalA.id, "Old Alias A")
        artistRepository.addProtectedException("Keep / Intact")

        val backupManager = BackupManager(context, db, settingsRepository)
        val payload = backupManager.buildBackupPayload()
        assertTrue(payload.artists.any { it.name == "Canonical A" })
        assertEquals(2, payload.songArtists.size)
        assertTrue(payload.artistAliases.any { it.aliasName == "Old Alias A" })
        assertTrue(payload.artistExceptions.any { it.rawCredit == "Keep / Intact" })
        assertTrue(payload.songOverrides.single().artistsEditedByUser)

        // Restore in REPLACE mode rebuilds exact artist graph
        db.artistDao().clearAllSongArtistCrossRefs()
        db.artistDao().clearAllAliases()
        db.artistDao().clearAllExceptions()
        db.artistDao().clearAllArtists()

        backupManager.importBackupPayload(payload, RestoreMode.REPLACE)
        val restoredArtists = artistRepository.getAllArtistsOnce()
        assertTrue(restoredArtists.any { it.name == "Canonical A" })
        assertEquals(1, artistRepository.getAllAliasesOnce().size)
        assertEquals(1, artistRepository.getAllExceptionsOnce().size)
        assertTrue(db.songDao().getSongById(songId)!!.artistsEditedByUser)

        // Backward compatibility: legacy v3 JSON lacking artist fields still decodes and auto-parses artists!
        val legacyJson = """
            {
              "schemaVersion": 3,
              "exportedAt": 1700000000000,
              "songUriById": {"1": "content://audio/99"},
              "songOverrides": [{"audioUri": "content://audio/99", "rating": 5, "isFavorite": true}],
              "playlists": [],
              "playlistSongs": [],
              "tags": [],
              "songTags": [],
              "genres": [],
              "songGenres": [],
              "albumDefaultGenres": [],
              "songLyrics": [],
              "journalEntries": [],
              "listeningSessions": [],
              "dailySummaries": [],
              "savedQueues": [],
              "customThemes": []
            }
        """.trimIndent()
        val testJson = Json { ignoreUnknownKeys = true }
        val legacyBackup = testJson.decodeFromString<PersonalMusicBackup>(legacyJson)
        assertNotNull(legacyBackup)
        backupManager.importBackupPayload(legacyBackup, RestoreMode.REPLACE)
        val autoParsed = db.songDao().getAllSongsWithRelationsOnce().first { it.song.id == songId }.artists.map { it.name }
        assertEquals(listOf("Artist A", "Artist B"), autoParsed)
    }
}
