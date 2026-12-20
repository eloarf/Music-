package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.backup.CatalogueDocumentPayload
import com.example.backup.CatalogueExportFormat
import com.example.backup.CatalogueTxtSortOrder
import com.example.backup.MusicCatalogueExporter
import com.example.backup.PersonalMusicBackup
import com.example.data.database.AppDatabase
import com.example.data.database.entity.ArtistEntity
import com.example.data.database.entity.ArtistExceptionEntity
import com.example.data.database.entity.GenreEntity
import com.example.data.database.entity.ListeningSessionEntity
import com.example.data.database.entity.SongArtistCrossRef
import com.example.data.database.entity.SongEntity
import com.example.data.database.entity.SongGenreCrossRef
import com.example.data.database.entity.SongTagEntity
import com.example.data.database.entity.TagEntity
import com.example.data.model.Song
import com.example.playlists.ContextualPlaylistEngine
import com.example.playlists.MoodPlaylistEngine
import kotlinx.coroutines.test.runTest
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
import org.robolectric.annotation.Config
import java.io.IOException
import java.io.OutputStream
import java.util.Calendar
import java.util.TimeZone

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class CatalogueExportAndUxAuditTest {

    private lateinit var context: Context
    private lateinit var db: AppDatabase
    private lateinit var exporter: MusicCatalogueExporter
    private val json = Json { ignoreUnknownKeys = false }

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        exporter = MusicCatalogueExporter(context, db)
    }

    @After
    fun teardown() {
        db.close()
    }

    @Test
    fun exportsFullLibraryIncludingUnplayedNonFavoriteAndUnavailableTracks() = runTest {
        val s1 = db.songDao().insertSong(
            SongEntity(
                audioUri = "content://media/1",
                fileName = "tizita.flac",
                title = "ትዝታ (Tizita), \"Live\"\nAddis",
                artist = "Mulatu Astatke feat. Mahmoud Ahmed",
                albumArtist = "Mulatu Astatke",
                album = "Ethiopiques, Vol. 4",
                trackNumber = 1,
                durationMs = 245_000L,
                year = 1972,
                fileSizeBytes = 24_000_000L,
                dateAdded = 1_700_000_000_000L,
                lastModified = 1_700_000_000_000L,
                audioFormat = "FLAC",
                isAvailable = true,
                rating = 9,
                isFavorite = true,
                folderPath = "/Music/EthioJazz",
                metadataEditedByUser = true
            )
        )
        val s2 = db.songDao().insertSong(
            SongEntity(
                audioUri = "content://media/2",
                fileName = "orphan.mp3",
                title = "Unplayed Orphan Track",
                artist = "The Weeknd/Tyler",
                albumArtist = "",
                album = "",
                trackNumber = 0,
                durationMs = 180_000L,
                year = 0,
                fileSizeBytes = 4_200_000L,
                dateAdded = 1_700_000_100_000L,
                lastModified = 1_700_000_100_000L,
                audioFormat = "MP3",
                isAvailable = false,
                rating = 0,
                isFavorite = false
            )
        )
        val s3 = db.songDao().insertSong(
            SongEntity(
                audioUri = "content://media/3",
                fileName = "duo.mp3",
                title = "Protected Duo Track",
                artist = "Simon & Garfunkel",
                albumArtist = "Simon & Garfunkel",
                album = "Bridge Over Troubled Water",
                trackNumber = 2,
                durationMs = 295_000L,
                year = 1970,
                fileSizeBytes = 7_000_000L,
                dateAdded = 1_700_000_200_000L,
                lastModified = 1_700_000_200_000L,
                audioFormat = "MP3",
                isAvailable = true
            )
        )

        val a1 = db.artistDao().insertArtist(ArtistEntity(name = "Mulatu Astatke", normalizedKey = "mulatu astatke"))
        val a2 = db.artistDao().insertArtist(ArtistEntity(name = "Mahmoud Ahmed", normalizedKey = "mahmoud ahmed"))
        db.artistDao().insertSongArtistCrossRefs(
            listOf(
                SongArtistCrossRef(songId = s1, artistId = a1, position = 0, isPrimary = true, role = "PRIMARY"),
                SongArtistCrossRef(songId = s1, artistId = a2, position = 1, isPrimary = false, role = "FEATURED")
            )
        )
        db.artistDao().insertException(
            ArtistExceptionEntity(
                rawCredit = "Simon & Garfunkel",
                normalizedCredit = "simon & garfunkel"
            )
        )

        val g1 = db.genreDao().insertGenre(
            GenreEntity(name = "Ethio-Jazz", normalizedName = "ethio-jazz", category = "Jazz")
        )
        val g2 = db.genreDao().insertGenre(
            GenreEntity(name = "Soul", normalizedName = "soul", category = "R&B")
        )
        db.genreDao().attachGenreToSong(SongGenreCrossRef(songId = s1, genreId = g1))
        db.genreDao().attachGenreToSong(SongGenreCrossRef(songId = s1, genreId = g2))

        val t1 = db.tagDao().insertTag(TagEntity(name = "dreamy", colorHex = 0xFF8B5CF6))
        val t2 = db.tagDao().insertTag(TagEntity(name = "morning", colorHex = 0xFFF59E0B))
        db.tagDao().attachTagToSong(SongTagEntity(songId = s1, tagId = t1))
        db.tagDao().attachTagToSong(SongTagEntity(songId = s1, tagId = t2))

        val (records, summary) = exporter.loadCatalogueSnapshot(CatalogueTxtSortOrder.ARTIST)

        // All 3 indexed songs included — including unplayed, non-favorite, unavailable s2!
        assertEquals(3, records.size)
        assertEquals(3, summary.totalSongs)
        assertEquals(2, summary.availableSongs)
        assertEquals(1, summary.unavailableSongs)
        assertEquals(2, summary.uniqueGenres)
        assertEquals(1, summary.ratedSongs)
        assertEquals(1, summary.favoriteSongs)

        val rec1 = records.first { it.songId == s1 }
        assertEquals(listOf("Mulatu Astatke", "Mahmoud Ahmed"), rec1.normalizedArtists)
        assertEquals(listOf("Ethio-Jazz", "Soul"), rec1.genres)
        assertEquals(listOf("dreamy", "morning"), rec1.tags)
        assertEquals(9, rec1.ratingOutOf10)
        assertEquals(1972, rec1.releaseYear)
        assertNull(rec1.discNumber)
        assertNull(rec1.bitrateBps)
        assertNull(rec1.sampleRateHz)
        assertFalse(rec1.hasIncompleteMetadata)

        val rec2 = records.first { it.songId == s2 }
        assertEquals(listOf("The Weeknd", "Tyler"), rec2.normalizedArtists)
        assertEquals("The Weeknd/Tyler", rec2.originalArtistCredit)
        assertNull(rec2.releaseYear)
        assertNull(rec2.trackNumber)
        assertNull(rec2.ratingOutOf10)
        assertNull(rec2.album)
        assertTrue(rec2.genres.isEmpty())
        assertTrue(rec2.hasIncompleteMetadata)
        assertFalse(rec2.isAvailable)
        assertTrue(rec2.missingMetadataFields.containsAll(listOf("album", "genre", "releaseYear")))

        val rec3 = records.first { it.songId == s3 }
        assertEquals(listOf("Simon & Garfunkel"), rec3.normalizedArtists)
        assertEquals(2, summary.incompleteMetadataCount) // rec2 + rec3 (missing genre)

        // Validate CSV with BOM, Amharic, commas, quotes, and embedded newline
        val csv = MusicCatalogueExporter.formatCsv(records)
        assertTrue("CSV must start with UTF-8 BOM", csv.startsWith("\uFEFF"))
        val parsedRows = parseRfc4180Csv(csv.removePrefix("\uFEFF"))
        assertEquals(4, parsedRows.size) // header + 3 rows
        val headerCount = parsedRows[0].size
        parsedRows.forEach { row ->
            assertEquals("Every CSV row must match header column count", headerCount, row.size)
        }
        val titleCol = parsedRows[0].indexOf("title")
        assertTrue(parsedRows.drop(1).any { it[titleCol] == "ትዝታ (Tizita), \"Live\"\nAddis" })

        // Validate JSON structured schema & array preservation
        val jsonText = MusicCatalogueExporter.formatJson(records, summary, exportedAtMs = 1_700_000_999_000L)
        val decoded = json.decodeFromString<CatalogueDocumentPayload>(jsonText)
        assertEquals(MusicCatalogueExporter.CATALOGUE_SCHEMA_VERSION, decoded.schemaVersion)
        assertEquals(3, decoded.summary.totalSongs)
        val decodedS2 = decoded.songs.first { it.songId == s2 }
        assertEquals(listOf("The Weeknd", "Tyler"), decodedS2.normalizedArtists)
        assertNull(decodedS2.bitrateBps)
        assertNull(decodedS2.sampleRateHz)
        assertNull(decodedS2.discNumber)

        // Validate TXT grouped by Artist vs sorted by Title
        val txtByArtist = MusicCatalogueExporter.formatTxt(records, summary, CatalogueTxtSortOrder.ARTIST)
        assertTrue(txtByArtist.contains("## Mulatu Astatke"))
        assertTrue(txtByArtist.contains("## Simon & Garfunkel"))
        assertTrue(txtByArtist.contains("Unavailable"))
        assertTrue(txtByArtist.contains("Ethio-Jazz, Soul"))
        assertTrue(txtByArtist.contains("ትዝታ (Tizita)"))

        val txtByTitle = MusicCatalogueExporter.formatTxt(records, summary, CatalogueTxtSortOrder.TITLE)
        val idxProtected = txtByTitle.indexOf("Protected Duo Track")
        val idxUnplayed = txtByTitle.indexOf("Unplayed Orphan Track")
        assertTrue("Title sort must order Protected before Unplayed", idxProtected in 0 until idxUnplayed)
    }

    @Test
    fun largeLibraryExports1500SongsAndHandlesWriteFailuresSafely() = runTest {
        val count = 1500
        for (i in 1..count) {
            db.songDao().insertSong(
                SongEntity(
                    audioUri = "content://media/bulk/$i",
                    fileName = "track_$i.mp3",
                    title = "Track $i, \"Mix\"",
                    artist = "Artist ${(i % 50) + 1}",
                    albumArtist = "Artist ${(i % 50) + 1}",
                    album = "Album ${(i % 20) + 1}",
                    trackNumber = (i % 12) + 1,
                    durationMs = 200_000L,
                    year = 2020,
                    fileSizeBytes = 5_000_000L,
                    dateAdded = 1_700_000_000_000L + i,
                    lastModified = 1_700_000_000_000L + i,
                    audioFormat = "MP3",
                    isAvailable = true
                )
            )
        }

        val (records, summary) = exporter.loadCatalogueSnapshot(CatalogueTxtSortOrder.ARTIST)
        assertEquals(count, records.size)
        assertEquals(count, summary.totalSongs)
        assertEquals(50, summary.uniqueArtists)
        assertEquals(20, summary.uniqueAlbums)

        val csv = MusicCatalogueExporter.formatCsv(records)
        assertTrue(csv.length > 100_000)
        val rows = parseRfc4180Csv(csv.removePrefix("\uFEFF"))
        assertEquals(count + 1, rows.size)

        // Ensure share cache file writes, flushes, and verifies cleanly
        val (file, fileSummary) = exporter.exportToShareCacheFile(CatalogueExportFormat.JSON, CatalogueTxtSortOrder.ARTIST)
        assertTrue(file.exists() && file.length() == fileSummary.bytesWritten)
        assertTrue(fileSummary.isShared)

        // Ensure IO write failure throws instead of reporting fake success
        val failingStream = object : OutputStream() {
            override fun write(b: Int) {
                throw IOException("Disk full simulation")
            }
        }
        var caught = false
        try {
            MusicCatalogueExporter.writeAndFlush(failingStream, csv.toByteArray(Charsets.UTF_8))
        } catch (_: IOException) {
            caught = true
        }
        assertTrue("Write failure must propagate IOException", caught)

        // Confirm BackupManager v4 schema remains untouched
        assertEquals(4, PersonalMusicBackup.CURRENT_SCHEMA_VERSION)
    }

    @Test
    fun contextualAndMoodEnginesProduceExplainableLocalTagRecommendations() {
        val tz = TimeZone.getTimeZone("UTC")
        val cal = Calendar.getInstance(tz).apply {
            set(2026, Calendar.DECEMBER, 19, 8, 30, 0) // Morning (8:30 AM)
            set(Calendar.MILLISECOND, 0)
        }
        val nowMs = cal.timeInMillis

        val dreamyTag = TagEntity(id = 1L, name = "dreamy", colorHex = 0xFF8B5CF6)
        val workoutTag = TagEntity(id = 2L, name = "workout", colorHex = 0xFFF59E0B)
        val synthGenre = GenreEntity(id = 1L, name = "Synthwave", normalizedName = "synthwave", category = "Electronic")

        val songs = listOf(
            Song(
                id = 1L, audioUri = "u1", fileName = "a.mp3", title = "Dawn Echo",
                artist = "A", albumArtist = "A", album = "Morning LP", trackNumber = 1,
                durationMs = 210_000L, year = 2024, artworkPath = null, fileSizeBytes = 1000L,
                dateAdded = nowMs, lastModified = nowMs, audioFormat = "MP3", contentHash = null,
                isAvailable = true, sourceType = "MEDIASTORE",
                tags = listOf(dreamyTag), genres = listOf(synthGenre), rating = 9, isFavorite = true
            ),
            Song(
                id = 2L, audioUri = "u2", fileName = "b.mp3", title = "Cloud Drift",
                artist = "B", albumArtist = "B", album = "Sky EP", trackNumber = 1,
                durationMs = 190_000L, year = 2024, artworkPath = null, fileSizeBytes = 1000L,
                dateAdded = nowMs, lastModified = nowMs, audioFormat = "MP3", contentHash = null,
                isAvailable = true, sourceType = "MEDIASTORE",
                tags = listOf(dreamyTag), genres = listOf(synthGenre), rating = 8, isFavorite = false
            ),
            Song(
                id = 3L, audioUri = "u3", fileName = "c.mp3", title = "Sprint Pulse",
                artist = "C", albumArtist = "C", album = "Gym Tape", trackNumber = 1,
                durationMs = 180_000L, year = 2025, artworkPath = null, fileSizeBytes = 1000L,
                dateAdded = nowMs, lastModified = nowMs, audioFormat = "MP3", contentHash = null,
                isAvailable = true, sourceType = "MEDIASTORE",
                tags = listOf(workoutTag), genres = emptyList(), rating = 9, isFavorite = true
            ),
            Song(
                id = 4L, audioUri = "u4", fileName = "d.mp3", title = "Hidden Gem",
                artist = "D", albumArtist = "D", album = "Archive", trackNumber = 1,
                durationMs = 200_000L, year = 2023, artworkPath = null, fileSizeBytes = 1000L,
                dateAdded = nowMs, lastModified = nowMs, audioFormat = "MP3", contentHash = null,
                isAvailable = true, sourceType = "MEDIASTORE",
                tags = listOf(dreamyTag), genres = emptyList(), rating = 7, isFavorite = false
            )
        )

        val morningSessions = listOf(
            ListeningSessionEntity(
                songId = 1L, songTitleSnapshot = "Dawn Echo", artistSnapshot = "A",
                albumSnapshot = "Morning LP", genreSnapshot = "Synthwave",
                sessionStart = nowMs - 86_400_000L, sessionEnd = nowMs - 86_400_000L + 180_000L,
                actualListenedMs = 180_000L, completionStatus = "COMPLETED",
                isQualifiedPlay = true, localStartHour = 8, durationAtPlaybackMs = 210_000L
            ),
            ListeningSessionEntity(
                songId = 1L, songTitleSnapshot = "Dawn Echo", artistSnapshot = "A",
                albumSnapshot = "Morning LP", genreSnapshot = "Synthwave",
                sessionStart = nowMs - 172_800_000L, sessionEnd = nowMs - 172_800_000L + 190_000L,
                actualListenedMs = 190_000L, completionStatus = "COMPLETED",
                isQualifiedPlay = true, localStartHour = 9, durationAtPlaybackMs = 210_000L
            )
        )

        val suggestions = ContextualPlaylistEngine.generateSuggestions(
            songs = songs,
            sessions = morningSessions,
            nowMs = nowMs,
            timeZone = tz
        )
        val morningMix = suggestions.firstOrNull { it.id == "ctx_morning_habit" }
        assertNotNull("Expected morning habit mix supplemented by shared #dreamy tag", morningMix)
        assertTrue(morningMix!!.songs.any { it.id == 1L })
        assertTrue(morningMix.songs.any { it.id == 2L || it.id == 4L })
        assertTrue(morningMix.reason.contains("#dreamy"))
        assertTrue(morningMix.reason.contains("morning"))

        val favoritesMix = suggestions.firstOrNull { it.id == "ctx_personal_favorites" }
        assertNotNull("Expected Personal Favorites mix", favoritesMix)
        assertTrue(favoritesMix!!.songs.all { it.isFavorite || it.rating >= 8 })

        val moods = MoodPlaylistEngine.generateMoodMixes(songs, morningSessions, tz)
        val nightMood = moods.firstOrNull { it.id == "mood_night" }
        assertNotNull("Expected Late Night mood matched by #dreamy and Synthwave", nightMood)
        assertTrue(
            "Mood explanation should cite specific tag/genre names",
            nightMood!!.matchedByDescription.contains("#dreamy") ||
                nightMood.matchedByDescription.contains("synthwave")
        )
    }

    private fun parseRfc4180Csv(input: String): List<List<String>> {
        val rows = mutableListOf<List<String>>()
        var row = mutableListOf<String>()
        val field = StringBuilder()
        var inQuotes = false
        var i = 0
        while (i < input.length) {
            val c = input[i]
            if (inQuotes) {
                if (c == '"') {
                    if (i + 1 < input.length && input[i + 1] == '"') {
                        field.append('"')
                        i++
                    } else {
                        inQuotes = false
                    }
                } else {
                    field.append(c)
                }
            } else {
                when (c) {
                    '"' -> inQuotes = true
                    ',' -> {
                        row.add(field.toString())
                        field.setLength(0)
                    }
                    '\r' -> {
                        if (i + 1 < input.length && input[i + 1] == '\n') i++
                        row.add(field.toString())
                        field.setLength(0)
                        rows.add(row)
                        row = mutableListOf()
                    }
                    '\n' -> {
                        row.add(field.toString())
                        field.setLength(0)
                        rows.add(row)
                        row = mutableListOf()
                    }
                    else -> field.append(c)
                }
            }
            i++
        }
        if (field.isNotEmpty() || row.isNotEmpty()) {
            row.add(field.toString())
            rows.add(row)
        }
        return rows
    }
}
