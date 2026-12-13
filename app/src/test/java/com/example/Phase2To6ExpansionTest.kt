package com.example

import android.content.Context
import android.net.Uri
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.example.backup.BackupManager
import com.example.backup.RestoreMode
import com.example.data.database.AppDatabase
import com.example.data.database.entity.GenreEntity
import com.example.data.database.entity.ListeningSessionEntity
import com.example.data.database.entity.PlaylistEntity
import com.example.data.database.entity.SongEntity
import com.example.data.database.entity.TagEntity
import com.example.data.model.Song
import com.example.data.repository.SettingsRepository
import com.example.playback.SmartShuffleEngine
import com.example.playback.SmartShuffleMode
import com.example.playlists.ContextualPlaylistEngine
import com.example.playlists.MoodPlaylistEngine
import com.example.playlists.SmartPlaylistEngine
import com.example.playlists.SmartPlaylistRuleSet
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.util.Calendar
import java.util.TimeZone
import kotlin.random.Random

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class Phase2To6ExpansionTest {

    private lateinit var context: Context
    private lateinit var db: AppDatabase
    private lateinit var settingsRepo: SettingsRepository

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        settingsRepo = SettingsRepository(context)
    }

    @After
    fun teardown() {
        db.close()
    }

    private fun makeSong(
        id: Long,
        title: String = "Track $id",
        artist: String = "Artist $id",
        album: String = "Album $id",
        durationMs: Long = 210_000L,
        rating: Int = 0,
        isFavorite: Boolean = false,
        tags: List<String> = emptyList(),
        genres: List<String> = emptyList()
    ): Song = Song(
        id = id,
        audioUri = "content://media/audio/$id",
        fileName = "track_$id.flac",
        title = title,
        artist = artist,
        albumArtist = artist,
        album = album,
        trackNumber = id.toInt(),
        durationMs = durationMs,
        year = 2024,
        artworkPath = null,
        fileSizeBytes = 10_000_000L,
        dateAdded = 1_000L + id,
        lastModified = 1_000L + id,
        audioFormat = "FLAC",
        contentHash = "hash_$id",
        isAvailable = true,
        sourceType = "MEDIASTORE",
        rating = rating,
        isFavorite = isFavorite,
        tags = tags.mapIndexed { idx, name -> TagEntity(id = (idx + 1).toLong(), name = name, colorHex = 0xFF6C63FF) },
        genres = genres.mapIndexed { idx, name ->
            GenreEntity(
                id = (idx + 1).toLong(),
                name = name,
                normalizedName = name.trim().lowercase(),
                category = "General",
                isCustom = false
            )
        }
    )

    @Test
    fun `migration 9 to 10 rescales 5-star ratings cleanly and preserves already-10-point rules`() = runBlocking {
        val dbName = "migration_v9_to_v10_test.db"
        context.deleteDatabase(dbName)

        val seedDb = Room.databaseBuilder(context, AppDatabase::class.java, dbName)
            .allowMainThreadQueries()
            .build()
        val sqlite = seedDb.openHelper.writableDatabase
        // Insert v9 5-star songs
        sqlite.execSQL("INSERT INTO songs (id,audioUri,fileName,title,artist,albumArtist,album,trackNumber,durationMs,year,artworkPath,fileSizeBytes,dateAdded,lastModified,audioFormat,contentHash,isAvailable,sourceType,genresEditedByUser,metadataEditedByUser,rating,isFavorite,folderPath,artistsEditedByUser,isArtistCreditAmbiguous) VALUES (1,'uri:1','1.mp3','Unrated','A','A','Al',1,180000,2020,NULL,1000,1,1,'MP3',NULL,1,'MEDIASTORE',0,0,0,0,'',0,0)")
        sqlite.execSQL("INSERT INTO songs (id,audioUri,fileName,title,artist,albumArtist,album,trackNumber,durationMs,year,artworkPath,fileSizeBytes,dateAdded,lastModified,audioFormat,contentHash,isAvailable,sourceType,genresEditedByUser,metadataEditedByUser,rating,isFavorite,folderPath,artistsEditedByUser,isArtistCreditAmbiguous) VALUES (2,'uri:2','2.mp3','OneStar','A','A','Al',2,180000,2020,NULL,1000,1,1,'MP3',NULL,1,'MEDIASTORE',0,0,1,0,'',0,0)")
        sqlite.execSQL("INSERT INTO songs (id,audioUri,fileName,title,artist,albumArtist,album,trackNumber,durationMs,year,artworkPath,fileSizeBytes,dateAdded,lastModified,audioFormat,contentHash,isAvailable,sourceType,genresEditedByUser,metadataEditedByUser,rating,isFavorite,folderPath,artistsEditedByUser,isArtistCreditAmbiguous) VALUES (3,'uri:3','3.mp3','ThreeStars','A','A','Al',3,180000,2020,NULL,1000,1,1,'MP3',NULL,1,'MEDIASTORE',0,0,3,0,'',0,0)")
        sqlite.execSQL("INSERT INTO songs (id,audioUri,fileName,title,artist,albumArtist,album,trackNumber,durationMs,year,artworkPath,fileSizeBytes,dateAdded,lastModified,audioFormat,contentHash,isAvailable,sourceType,genresEditedByUser,metadataEditedByUser,rating,isFavorite,folderPath,artistsEditedByUser,isArtistCreditAmbiguous) VALUES (4,'uri:4','4.mp3','FiveStars','A','A','Al',4,180000,2020,NULL,1000,1,1,'MP3',NULL,1,'MEDIASTORE',0,0,5,1,'',0,0)")

        // Journal entries (2 stars -> 4, 5 stars -> 10, unrated -> 0)
        sqlite.execSQL("INSERT INTO journal_entries (id,songId,albumKey,songTitleSnapshot,artistSnapshot,albumSnapshot,title,content,mood,tagsCsv,rating,createdAt,updatedAt) VALUES (1,1,NULL,'Unrated','A','Al','N0','Text','Calm','',0,100,100)")
        sqlite.execSQL("INSERT INTO journal_entries (id,songId,albumKey,songTitleSnapshot,artistSnapshot,albumSnapshot,title,content,mood,tagsCsv,rating,createdAt,updatedAt) VALUES (2,3,NULL,'ThreeStars','A','Al','N1','Text','Calm','',2,100,100)")
        sqlite.execSQL("INSERT INTO journal_entries (id,songId,albumKey,songTitleSnapshot,artistSnapshot,albumSnapshot,title,content,mood,tagsCsv,rating,createdAt,updatedAt) VALUES (3,4,NULL,'FiveStars','A','Al','N2','Text','Calm','',5,100,100)")

        // Legacy SMART_RULES without ratingScale -> minRating: 4 should rescale to 8
        sqlite.execSQL(
            """
            INSERT INTO playlists (id,name,description,createdAt,modifiedAt,playlistType,smartTagQuery,smartMatchAll,artworkUri,sortPreference,smartRulesJson) VALUES (
                10, 'Legacy 4+ Stars', '', 1000, 1000, 'SMART_RULES',
                NULL, 1, NULL, 'CUSTOM_ORDER', '{"minRating":4,"favoritesOnly":true}'
            )
            """.trimIndent()
        )
        // Already scaled SMART_RULES with ratingScale: 10 -> minRating: 7 must NOT double-scale
        sqlite.execSQL(
            """
            INSERT INTO playlists (id,name,description,createdAt,modifiedAt,playlistType,smartTagQuery,smartMatchAll,artworkUri,sortPreference,smartRulesJson) VALUES (
                11, 'Modern 7/10', '', 1000, 1000, 'SMART_RULES',
                NULL, 1, NULL, 'CUSTOM_ORDER', '{"minRating":7,"ratingScale":10}'
            )
            """.trimIndent()
        )
        sqlite.execSQL("PRAGMA user_version = 9")
        seedDb.close()

        val migratedDb = Room.databaseBuilder(context, AppDatabase::class.java, dbName)
            .addMigrations(AppDatabase.MIGRATION_9_10)
            .allowMainThreadQueries()
            .build()

        try {
            assertEquals(0, migratedDb.songDao().getSongById(1L)!!.rating)
            assertEquals(2, migratedDb.songDao().getSongById(2L)!!.rating)
            assertEquals(6, migratedDb.songDao().getSongById(3L)!!.rating)
            assertEquals(10, migratedDb.songDao().getSongById(4L)!!.rating)

            val journals = migratedDb.journalDao().getAllEntriesOnce().associateBy { it.id }
            assertEquals(0, journals[1L]!!.rating)
            assertEquals(4, journals[2L]!!.rating)
            assertEquals(10, journals[3L]!!.rating)

            val legacyRule = SmartPlaylistEngine.decode(
                migratedDb.playlistDao().getPlaylistById(10L)!!.smartRulesJson
            )!!
            assertEquals(8, legacyRule.minRating)
            assertEquals(10, legacyRule.ratingScale)

            val modernRule = SmartPlaylistEngine.decode(
                migratedDb.playlistDao().getPlaylistById(11L)!!.smartRulesJson
            )!!
            assertEquals(7, modernRule.minRating)
            assertEquals(10, modernRule.ratingScale)
        } finally {
            migratedDb.close()
            context.deleteDatabase(dbName)
        }
    }

    @Test
    fun `backup manager scales legacy v3 ratings and preserves odd 10-point ratings in v4`() = runBlocking {
        val songId = db.songDao().insertSong(
            SongEntity(
                audioUri = "content://media/audio/backup10",
                fileName = "ten_scale.flac",
                title = "Ten Scale Gem",
                artist = "Artist X",
                albumArtist = "Artist X",
                album = "Album X",
                trackNumber = 1,
                durationMs = 200_000L,
                year = 2024,
                fileSizeBytes = 10_000L,
                dateAdded = 100L,
                lastModified = 100L,
                audioFormat = "FLAC",
                rating = 9,
                isFavorite = true
            )
        )
        val manager = BackupManager(context, db, settingsRepo)
        val backupFile = File(context.cacheDir, "v4_10pt_backup.json")
        backupFile.delete()

        val uri = Uri.fromFile(backupFile)
        manager.exportBackupToUri(uri)
        val preview = manager.previewBackupFromUri(uri)
        assertEquals(4, preview.schemaVersion)

        // Wipe rating back to 0 and restore v4 -> 9 must stay 9
        db.songDao().setRating(songId, 0)
        manager.importBackupFromUri(uri, RestoreMode.MERGE)
        assertEquals(9, db.songDao().getSongById(songId)!!.rating)

        // Import legacy v3 backup with rating = 4 -> must scale cleanly to 8
        val v3File = File(context.cacheDir, "v3_legacy_backup.json")
        v3File.writeText(
            """
            {
              "schemaVersion": 3,
              "exportedAt": 1000,
              "songOverrides": [
                {"audioUri": "content://media/audio/backup10", "rating": 4, "isFavorite": true}
              ],
              "playlists": [
                {
                  "id": 2, "name": "Old Smart", "description": "", "createdAt": 100, "modifiedAt": 100,
                  "playlistType": "SMART_RULES",
                  "smartRulesJson": "{\"minRating\":3}",
                  "smartMatchAll": true, "artworkUri": null, "sortPreference": "CUSTOM_ORDER"
                }
              ]
            }
            """.trimIndent()
        )
        manager.importBackupFromUri(Uri.fromFile(v3File), RestoreMode.REPLACE)
        assertEquals(8, db.songDao().getSongById(songId)!!.rating)
        val importedPl = db.playlistDao().getAllPlaylistsOnce().first { it.playlistType == PlaylistEntity.TYPE_SMART_RULES }
        val importedRules = SmartPlaylistEngine.decode(importedPl.smartRulesJson)!!
        assertEquals(6, importedRules.minRating)
        assertEquals(10, importedRules.ratingScale)

        backupFile.delete()
        v3File.delete()
        Unit
    }

    @Test
    fun `settings repository persists SmartShuffleMode selection cleanly`() = runBlocking {
        settingsRepo.updateSettings { it.copy(smartShuffleMode = SmartShuffleMode.DISCOVERY) }
        assertEquals(SmartShuffleMode.DISCOVERY, settingsRepo.userSettings.first().smartShuffleMode)

        settingsRepo.updateSettings { it.copy(smartShuffleMode = SmartShuffleMode.HIGHEST_RATED) }
        assertEquals(SmartShuffleMode.HIGHEST_RATED, settingsRepo.userSettings.first().smartShuffleMode)
    }

    @Test
    fun `smart shuffle engine builds valid permutations across all modes and prevents artist clumping`() {
        val pool = listOf(
            makeSong(1, artist = "Alpha", album = "A1", rating = 10, isFavorite = true, tags = listOf("night"), genres = listOf("Electronic")),
            makeSong(2, artist = "Alpha", album = "A1", rating = 9, isFavorite = true, tags = listOf("night"), genres = listOf("Electronic")),
            makeSong(3, artist = "Alpha", album = "A2", rating = 8, tags = listOf("chill"), genres = listOf("Ambient")),
            makeSong(4, artist = "Beta", album = "B1", rating = 2, tags = listOf("night"), genres = listOf("Electronic")),
            makeSong(5, artist = "Gamma", album = "G1", rating = 0, tags = listOf("workout"), genres = listOf("Rock")),
            makeSong(6, artist = "Delta", album = "D1", rating = 9, isFavorite = true, tags = listOf("night"), genres = listOf("Electronic")),
            makeSong(7, artist = "Epsilon", album = "E1", rating = 0, tags = listOf("study"), genres = listOf("Jazz")),
            makeSong(8, artist = "Zeta", album = "Z1", rating = 10, isFavorite = true, tags = listOf("focus"), genres = listOf("Classical"))
        )

        val now = 1_776_000_000_000L
        val sessions = listOf(
            // Heavily played track 1 & 2, unplayed 5 & 7
            ListeningSessionEntity(
                songId = 1, songTitleSnapshot = "T1", artistSnapshot = "Alpha", albumSnapshot = "A1", genreSnapshot = "Electronic",
                sessionStart = now - 3_600_000L, sessionEnd = now - 3_400_000L, actualListenedMs = 200_000L,
                durationAtPlaybackMs = 210_000L, completionStatus = ListeningSessionEntity.STATUS_COMPLETED, isQualifiedPlay = true
            ),
            ListeningSessionEntity(
                songId = 2, songTitleSnapshot = "T2", artistSnapshot = "Alpha", albumSnapshot = "A1", genreSnapshot = "Electronic",
                sessionStart = now - 7_200_000L, sessionEnd = now - 7_000_000L, actualListenedMs = 200_000L,
                durationAtPlaybackMs = 210_000L, completionStatus = ListeningSessionEntity.STATUS_COMPLETED, isQualifiedPlay = true
            )
        )

        SmartShuffleMode.entries.forEach { mode ->
            val indices = SmartShuffleEngine.buildSmartIndexOrder(
                songs = pool,
                mode = mode,
                seedIndex = 3,
                anchorSeedFirst = true,
                sessions = sessions,
                nowMs = now,
                random = Random(42)
            )
            assertEquals("Mode $mode index count", pool.size, indices.size)
            assertEquals("Mode $mode valid permutation", (0 until pool.size).toSet(), indices.toSet())
            assertEquals("Mode $mode anchor seed first", 3, indices.first())
        }

        // Anti-clumping: three "Alpha" tracks must not stay immediately adjacent after shuffle pass
        val balanced = SmartShuffleEngine.buildSmartOrder(
            songs = pool,
            mode = SmartShuffleMode.BALANCED,
            seedSong = pool[0],
            anchorCurrentSongFirst = true,
            nowMs = now,
            random = Random(7)
        )
        assertNotEquals(balanced[0].artist, balanced[1].artist)

        // Highest rated mode puts high-rated 8-10/10 tracks well ahead of unrated 0/10 tracks across trials
        var topRatedFirstHits = 0
        repeat(15) { seed ->
            val ordered = SmartShuffleEngine.buildSmartOrder(
                songs = pool,
                mode = SmartShuffleMode.HIGHEST_RATED,
                nowMs = now,
                random = Random(seed)
            )
            if (ordered.first().rating >= 8) topRatedFirstHits++
        }
        assertTrue("HIGHEST_RATED should strongly favor 8–10/10 tracks (hits=$topRatedFirstHits)", topRatedFirstHits >= 12)

        // Discovery mode surfaces unplayed tracks (id 5, 7) early compared to played ones
        val dormantSessions = (1..8).map { idx ->
            ListeningSessionEntity(
                songId = 1, songTitleSnapshot = "T1", artistSnapshot = "Alpha", albumSnapshot = "A1", genreSnapshot = "Electronic",
                sessionStart = now - idx * 60_000L, sessionEnd = now - idx * 60_000L + 50_000L,
                actualListenedMs = 50_000L,
                durationAtPlaybackMs = 210_000L, completionStatus = ListeningSessionEntity.STATUS_COMPLETED, isQualifiedPlay = true
            )
        }
        var unplayedInTop3 = 0
        repeat(15) { seed ->
            val signals = SmartShuffleEngine.computeSignalMap(dormantSessions, pool)
            val ordered = SmartShuffleEngine.buildSmartOrder(
                songs = pool,
                mode = SmartShuffleMode.DISCOVERY,
                signalsBySongId = signals,
                nowMs = now,
                random = Random(seed)
            )
            if (ordered.take(3).any { it.id == 5L || it.id == 7L }) unplayedInTop3++
        }
        assertTrue("DISCOVERY should promote unplayed tracks (hits=$unplayedInTop3)", unplayedInTop3 >= 11)

        // Safe single-song and empty list handling
        assertEquals(0, SmartShuffleEngine.buildSmartIndexOrder(emptyList(), SmartShuffleMode.BALANCED).size)
        assertEquals(listOf(0), SmartShuffleEngine.buildSmartIndexOrder(listOf(pool.first()), SmartShuffleMode.MOOD).toList())
    }

    @Test
    fun `contextual playlist engine builds time-window habit mixes and cold-start fallbacks`() {
        val tz = TimeZone.getTimeZone("UTC")
        val cal = Calendar.getInstance(tz).apply {
            set(2026, Calendar.MARCH, 10, 8, 30, 0) // Morning (8 AM UTC) weekday
        }
        val nowMs = cal.timeInMillis

        val library = listOf(
            makeSong(1, title = "Sunrise Jazz", artist = "Kamasi", rating = 9, isFavorite = true, genres = listOf("Jazz")),
            makeSong(2, title = "Coffee Etude", artist = "Nils", rating = 8, genres = listOf("Jazz")),
            makeSong(3, title = "Dawn Chorus", artist = "Olafur", rating = 7, genres = listOf("Ambient")),
            makeSong(4, title = "Midnight Run", artist = "Kavinsky", rating = 6, genres = listOf("Synthwave"))
        )

        // 1. Cold start (empty sessions): produces starter, genre & rediscover suggestions without failing
        val coldSuggestions = ContextualPlaylistEngine.generateSuggestions(
            songs = library,
            sessions = emptyList(),
            nowMs = nowMs,
            timeZone = tz
        )
        assertTrue(coldSuggestions.isNotEmpty())
        assertTrue(coldSuggestions.any { it.title.startsWith("Morning") })

        // 2. With repeated 8 AM morning listening sessions -> builds Morning Rotation with tracks 1, 2, 3
        val morningSessions = listOf(1L, 1L, 2L, 3L).mapIndexed { i, sid ->
            ListeningSessionEntity(
                songId = sid,
                songTitleSnapshot = "S$sid",
                artistSnapshot = "A$sid",
                albumSnapshot = "Al",
                genreSnapshot = "Jazz",
                sessionStart = nowMs - (i + 1) * 86_400_000L,
                sessionEnd = nowMs - (i + 1) * 86_400_000L + 180_000L,
                actualListenedMs = 180_000L,
                durationAtPlaybackMs = 200_000L,
                completionStatus = ListeningSessionEntity.STATUS_COMPLETED,
                isQualifiedPlay = true,
                localStartHour = 8
            )
        }
        val habitSuggestions = ContextualPlaylistEngine.generateSuggestions(
            songs = library,
            sessions = morningSessions,
            nowMs = nowMs,
            timeZone = tz
        )
        val rotation = habitSuggestions.first { it.id == "ctx_morning_habit" }
        assertEquals("Morning Rotation", rotation.title)
        assertEquals(setOf(1L, 2L, 3L), rotation.songs.map { it.id }.toSet())
    }

    @Test
    fun `mood playlist engine generates curated and custom hashtag mood mixes strictly offline`() {
        val tz = TimeZone.getTimeZone("UTC")
        val library = listOf(
            makeSong(1, title = "Study Flow", rating = 9, isFavorite = true, tags = listOf("focus", "roadtrip"), genres = listOf("Ambient")),
            makeSong(2, title = "Rainy Boulevard", rating = 8, tags = listOf("chill", "roadtrip"), genres = listOf("Neo-Soul")),
            makeSong(3, title = "Neon Drive", rating = 10, isFavorite = true, tags = listOf("night"), genres = listOf("Synthwave")),
            makeSong(4, title = "Thunder Run", rating = 8, tags = listOf("workout"), genres = listOf("Rock"))
        )
        val nightSessions = listOf(
            ListeningSessionEntity(
                songId = 3, songTitleSnapshot = "Neon Drive", artistSnapshot = "Artist 3", albumSnapshot = "Album 3", genreSnapshot = "Synthwave",
                sessionStart = 1_776_000_000_000L, sessionEnd = 1_776_000_180_000L,
                actualListenedMs = 180_000L, durationAtPlaybackMs = 200_000L,
                completionStatus = ListeningSessionEntity.STATUS_COMPLETED, isQualifiedPlay = true, localStartHour = 23
            ),
            ListeningSessionEntity(
                songId = 3, songTitleSnapshot = "Neon Drive", artistSnapshot = "Artist 3", albumSnapshot = "Album 3", genreSnapshot = "Synthwave",
                sessionStart = 1_776_086_400_000L, sessionEnd = 1_776_086_580_000L,
                actualListenedMs = 180_000L, durationAtPlaybackMs = 200_000L,
                completionStatus = ListeningSessionEntity.STATUS_COMPLETED, isQualifiedPlay = true, localStartHour = 0
            )
        )

        val mixes = MoodPlaylistEngine.generateMoodMixes(library, nightSessions, tz)
        assertTrue(mixes.any { it.id == "mood_focus" && it.songs.any { s -> s.id == 1L } })
        assertTrue(mixes.any { it.id == "mood_night" && it.songs.first().id == 3L })
        assertTrue(mixes.any { it.id == "mood_gems" && it.songs.all { s -> s.rating >= 8 || s.isFavorite } })
        val customMix = mixes.firstOrNull { it.id == "mood_tag_roadtrip" }
        assertTrue(customMix != null && customMix.songs.size == 2)

        assertTrue(MoodPlaylistEngine.generateMoodMixes(emptyList()).isEmpty())
    }

    @Test
    fun `smart playlist engine filters accurately on 10-point rating thresholds`() {
        val songs = listOf(
            makeSong(1, rating = 6),
            makeSong(2, rating = 7),
            makeSong(3, rating = 9)
        )
        val filtered = SmartPlaylistEngine.evaluate(
            ruleSet = SmartPlaylistRuleSet(minRating = 7),
            songs = songs,
            playStatsBySongId = emptyMap()
        )
        assertEquals(listOf(2L, 3L), filtered.map { it.id })
        val desc = SmartPlaylistEngine.describeRuleSet(SmartPlaylistRuleSet(minRating = 8))
        assertFalse(desc.contains("/5"))
        assertTrue(desc.contains("/10"))
    }
}
