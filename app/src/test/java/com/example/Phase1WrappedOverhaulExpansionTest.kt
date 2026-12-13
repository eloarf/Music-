package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.analytics.WrappedPeriod
import com.example.analytics.WrappedReportGenerator
import com.example.data.database.AppDatabase
import com.example.data.database.dao.ListeningDao
import com.example.data.database.entity.ArtistEntity
import com.example.data.database.entity.GenreEntity
import com.example.data.database.entity.ListeningSessionEntity
import com.example.data.database.entity.SongEntity
import com.example.data.database.entity.SongGenreCrossRef
import com.example.data.model.Song
import com.example.data.model.toDomain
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
import java.util.Calendar
import java.util.TimeZone
import java.util.concurrent.atomic.AtomicInteger

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class Phase1WrappedOverhaulExpansionTest {

    private lateinit var context: Context
    private lateinit var db: AppDatabase
    private val utc: TimeZone = TimeZone.getTimeZone("UTC")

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
                year = 2026,
                fileSizeBytes = 10_000_000L,
                dateAdded = utcMs(2026, 1, 1, 0, 0),
                lastModified = utcMs(2026, 1, 1, 0, 0),
                audioFormat = "FLAC"
            )
        )
        db.songDao().getSongById(id)!!.toDomain()
    }

    private suspend fun insertSession(
        song: Song,
        year: Int,
        month: Int,
        day: Int,
        hour: Int,
        listenedMs: Long,
        completionStatus: String = ListeningSessionEntity.STATUS_COMPLETED,
        endReason: String = ListeningSessionEntity.REASON_NATURAL_END,
        qualified: Boolean = true
    ) {
        val start = utcMs(year, month, day, hour, 0)
        val dk = String.format("%04d-%02d-%02d", year, month, day)
        db.listeningDao().insertSession(
            ListeningSessionEntity(
                songId = song.id,
                songTitleSnapshot = song.title,
                artistSnapshot = song.artist,
                albumSnapshot = song.album,
                genreSnapshot = "",
                sessionStart = start,
                sessionEnd = start + listenedMs,
                actualListenedMs = listenedMs,
                completionStatus = completionStatus,
                playbackSource = "LIBRARY",
                endReason = endReason,
                localDayKey = dk,
                utcOffsetMinutes = 0,
                isQualifiedPlay = qualified,
                localStartHour = hour,
                trackingSchemaVersion = ListeningSessionEntity.TRACKING_VERSION_V9
            )
        )
    }

    @Test
    fun `phase1A percentages top ranking summaries and zero denominator guards work accurately`() = runBlocking {
        val collabSong = seedSong("Duet Track", "Alice / Bob", album = "Duo Album", durationMs = 200_000L, trackNumber = 1, uriSuffix = "duet")
        val soloSong1 = seedSong("Solo One", "Carol", album = "Carol LP", durationMs = 200_000L, trackNumber = 1, uriSuffix = "solo1")
        val soloSong2 = seedSong("Solo Two", "Dave", album = "Dave LP", durationMs = 200_000L, trackNumber = 1, uriSuffix = "solo2")
        val shortFreq = seedSong("Short Loop", "Eve", album = "Loops", durationMs = 60_000L, trackNumber = 1, uriSuffix = "loop")

        val synthId = db.genreDao().insertGenre(GenreEntity(name = "Synthwave", normalizedName = "synthwave", category = "Electronic", colorHex = 0xFFE94E8AL))
        val dreamId = db.genreDao().insertGenre(GenreEntity(name = "Dream Pop", normalizedName = "dream pop", category = "Indie", colorHex = 0xFF4ECDC4L))
        db.genreDao().attachGenreToSong(SongGenreCrossRef(collabSong.id, synthId))
        db.genreDao().attachGenreToSong(SongGenreCrossRef(collabSong.id, dreamId))
        db.genreDao().attachGenreToSong(SongGenreCrossRef(soloSong1.id, synthId))
        // soloSong2 and shortFreq intentionally unclassified

        // Collab song has highest total time (600s) and triggers overlap between Alice & Bob
        insertSession(collabSong, 2026, 5, 1, 10, 300_000L)
        insertSession(collabSong, 2026, 5, 2, 10, 300_000L)
        // Solo One: 1 completed + 1 explicit skip (50% skip rate, 50% completion rate)
        insertSession(soloSong1, 2026, 5, 2, 14, 200_000L)
        insertSession(
            soloSong1,
            2026,
            5,
            3,
            14,
            20_000L,
            completionStatus = ListeningSessionEntity.STATUS_SKIPPED,
            endReason = ListeningSessionEntity.REASON_SKIPPED_NEXT,
            qualified = false
        )
        // Solo Two: 100s
        insertSession(soloSong2, 2026, 5, 4, 18, 100_000L)
        // Short Loop: 4 short qualified plays totaling 240s (most repeated by qualifiedPlays=4)
        repeat(4) { idx ->
            insertSession(shortFreq, 2026, 5, 5, 19 + idx, 60_000L)
        }

        val generator = WrappedReportGenerator(
            listeningDao = db.listeningDao(),
            songDao = db.songDao(),
            tagDao = db.tagDao(),
            genreDao = db.genreDao(),
            journalDao = db.journalDao(),
            artistDao = db.artistDao()
        )
        val report = generator.generate(
            WrappedPeriod.CalendarMonth(2026, 5),
            utcMs(2026, 5, 31, 23, 59),
            utc
        )
        assertTrue(report.hasData)
        val ext = report.extended

        // Song shares sum cleanly to ~100%
        assertEquals(100.0, ext.songsByTime.sumOf { it.timeSharePercent }, 0.2)
        assertEquals(100.0, ext.songsByTime.sumOf { it.qualifiedPlaySharePercent }, 0.2)
        assertEquals(100.0, ext.songsByTime.sumOf { it.attemptsSharePercent }, 0.2)

        val solo1Stat = ext.songsByTime.first { it.songId == soloSong1.id }
        assertEquals(50.0, solo1Stat.skipRatePercent, 0.1)
        assertEquals(50.0, solo1Stat.completionRatePercent, 0.1)
        assertEquals(40.0, solo1Stat.activeDaysSharePercent, 0.1) // 2 of 5 active days

        // Genre shares + unclassified sum to 100% (non-inflating 1/N attribution)
        assertEquals(100.0, ext.genreUniverse.stats.sumOf { it.qualifiedPlaySharePercent }, 0.2)
        assertEquals(100.0, ext.genreUniverse.stats.sumOf { it.percentage }, 0.2)

        // Top-ranking summaries + union artist coverage with collab disclosure
        val sum = ext.topRankingSummaries
        assertEquals(4, sum.top5SongsCount)
        assertEquals(100.0, sum.top5SongsTimeSharePercent, 0.2)
        assertEquals(shortFreq.id, sum.mostRepeatedSongByPlays?.songId)
        assertEquals(collabSong.id, sum.highestTimeShareSong?.songId)
        assertEquals("Duo Album", sum.mostDominantAlbum?.albumName)
        assertEquals("Synthwave", sum.mostDominantGenre?.name)
        assertTrue(sum.top5ArtistsTimeSharePercent <= 100.0)
        assertTrue(sum.top5ArtistsHasCollabOverlap)
        assertTrue(sum.top5ArtistsCreditedSumPercent > 100.0)
        assertNotNull(sum.top5ArtistsDisclosure)

        // Zero-denominator guard on completely empty period
        val emptyReport = generator.generate(
            WrappedPeriod.Year(2021),
            utcMs(2026, 5, 31, 23, 59),
            utc
        )
        assertFalse(emptyReport.hasData)
        assertFalse(emptyReport.extended.topRankingSummaries.top5SongsTimeSharePercent.isNaN())
        assertEquals(0.0, emptyReport.extended.topRankingSummaries.top5ArtistsTimeSharePercent, 0.001)
        assertNull(emptyReport.extended.topRankingSummaries.mostDominantAlbum)
    }

    @Test
    fun `phase1B yearly timeline computes 12 months, 17 metrics, MoM deltas, rediscoveries and incomplete disclosures`() = runBlocking {
        val alphaSong = seedSong("Alpha Dawn", "Alpha Artist", album = "Dawn LP", uriSuffix = "alpha")
        val betaSong = seedSong("Beta Night", "Beta Artist", album = "Night LP", uriSuffix = "beta")
        val surgeSong = seedSong("Surge Anthem", "Gamma Artist", album = "Surge LP", uriSuffix = "surge")

        val synthId = db.genreDao().insertGenre(GenreEntity(name = "Synthwave", normalizedName = "synthwave", category = "Electronic", colorHex = 0xFFE94E8AL))
        val jazzId = db.genreDao().insertGenre(GenreEntity(name = "Jazz", normalizedName = "jazz", category = "Jazz", colorHex = 0xFF64B5F6L))
        db.genreDao().attachGenreToSong(SongGenreCrossRef(alphaSong.id, synthId))
        db.genreDao().attachGenreToSong(SongGenreCrossRef(betaSong.id, jazzId))
        db.genreDao().attachGenreToSong(SongGenreCrossRef(surgeSong.id, jazzId))

        // Dec 2025 baseline session (gives Jan 2026 a real MoM baseline!)
        insertSession(alphaSong, 2025, 12, 20, 21, 100_000L)

        // Jan 2026: 200s -> +100% vs Dec 2025
        insertSession(alphaSong, 2026, 1, 5, 20, 200_000L)
        // Feb 2026: empty intentionally
        // Mar 2026: alphaSong rediscovered (>30 days after Jan 5 -> Mar 10 = 64 days)
        insertSession(alphaSong, 2026, 3, 10, 18, 120_000L)
        // Apr 2026: big surge with Jazz & Gamma Artist (in progress on Apr 15)
        insertSession(surgeSong, 2026, 4, 3, 22, 300_000L)
        insertSession(betaSong, 2026, 4, 10, 22, 250_000L)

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

        val nowApr15 = utcMs(2026, 4, 15, 23, 59)
        val yearReport = generator.generate(WrappedPeriod.Year(2026), nowApr15, utc)

        assertEquals(0, fullScanCalls.get())
        val timeline = yearReport.extended.monthlyTimeline
        assertEquals(12, timeline.months.size)
        assertEquals("2026-04", timeline.peakListeningMonthKey)
        assertEquals("2026-04", timeline.biggestJumpMonthKey)
        assertNotNull(timeline.biggestJumpHeadline)

        // Jan vs Dec 2025 baseline check
        val jan = timeline.months[0]
        assertEquals("2026-01", jan.monthKey)
        assertTrue(jan.hasData)
        val janDelta = jan.deltaFromPrevious
        assertNotNull(janDelta)
        assertTrue(janDelta!!.hasBaseline)
        assertEquals(100.0, janDelta.listeningTimeDeltaPercent ?: 0.0, 0.5)

        // Feb is empty with honest disclosure
        val feb = timeline.months[1]
        assertEquals("2026-02", feb.monthKey)
        assertFalse(feb.hasData)
        assertTrue(feb.isIncompleteMonth)
        assertNotNull(feb.incompleteDisclosure)

        // Mar follows empty Feb -> no baseline % + counts Jan->Mar gap as rediscovery (>=30d)
        val mar = timeline.months[2]
        assertTrue(mar.hasData)
        val marDelta = mar.deltaFromPrevious!!
        assertFalse(marDelta.hasBaseline)
        assertNull(marDelta.listeningTimeDeltaPercent)
        assertEquals(1, mar.rediscoveredSongsCount)

        // Apr is current in-progress month -> incomplete disclosure + all 17 metrics + MoM shift vs Mar
        val apr = timeline.months[3]
        assertTrue(apr.hasData)
        assertTrue(apr.isIncompleteMonth)
        assertTrue(apr.incompleteDisclosure!!.contains("15 of 30"))
        assertEquals(550_000L, apr.totalMs)
        assertEquals(2, apr.qualifiedPlays)
        assertEquals(2, apr.attempts)
        assertEquals(2, apr.uniqueSongs)
        assertEquals(2, apr.uniqueArtists)
        assertEquals(2, apr.uniqueAlbums)
        assertEquals(surgeSong.id, apr.topSongId)
        assertEquals("Surge Anthem", apr.topSongTitle)
        assertEquals("Gamma Artist", apr.topArtistName)
        assertEquals("Surge LP", apr.topAlbumName)
        assertEquals("Jazz", apr.topGenreName)
        assertEquals("22:00–22:59", apr.mostActiveHourLabel)
        assertNotNull(apr.mostActiveWeekdayLabel)
        assertEquals(2, apr.newDiscoveriesCount)
        assertEquals(30, apr.dailyMinutes.size)
        assertEquals(24, apr.hourlyMinutes.size)
        val aprDelta = apr.deltaFromPrevious!!
        assertTrue(aprDelta.topArtistChanged)
        assertTrue(aprDelta.topGenreChanged)

        // Future months disclosed honestly
        val may = timeline.months[4]
        assertFalse(may.hasData)
        assertTrue(may.isIncompleteMonth)
        assertTrue(may.incompleteDisclosure!!.contains("Future"))
    }

    @Test
    fun `phase1D drilldowns provide deep song artist album genre details and play rankings`() = runBlocking {
        val songA1 = seedSong("Track One", "Alice / Bob", album = "Odyssey", durationMs = 200_000L, trackNumber = 1, uriSuffix = "a1")
        val songA2 = seedSong("Track Two", "Alice", album = "Odyssey", durationMs = 200_000L, trackNumber = 2, uriSuffix = "a2")
        val songA3 = seedSong("Track Three", "Alice", album = "Odyssey", durationMs = 200_000L, trackNumber = 3, uriSuffix = "a3")

        val rockId = db.genreDao().insertGenre(GenreEntity(name = "Rock", normalizedName = "rock", category = "Rock", colorHex = 0xFFE53935L))
        db.genreDao().attachGenreToSong(SongGenreCrossRef(songA1.id, rockId))
        db.genreDao().attachGenreToSong(SongGenreCrossRef(songA2.id, rockId))
        db.artistDao().insertArtist(ArtistEntity(name = "Alice", normalizedKey = "alice"))

        // 3 consecutive days on songA1 -> longestStreakDays == 3
        insertSession(songA1, 2026, 3, 10, 12, 200_000L)
        insertSession(songA1, 2026, 3, 11, 12, 200_000L)
        insertSession(songA1, 2026, 3, 12, 12, 200_000L)
        insertSession(songA2, 2026, 3, 12, 14, 200_000L)
        // Explicit skip on track 3
        insertSession(
            songA3,
            2026,
            3,
            12,
            15,
            15_000L,
            completionStatus = ListeningSessionEntity.STATUS_SKIPPED,
            endReason = ListeningSessionEntity.REASON_SKIPPED_NEXT,
            qualified = false
        )

        val generator = WrappedReportGenerator(
            listeningDao = db.listeningDao(),
            songDao = db.songDao(),
            tagDao = db.tagDao(),
            genreDao = db.genreDao(),
            journalDao = db.journalDao(),
            artistDao = db.artistDao()
        )
        val report = generator.generate(
            WrappedPeriod.CalendarMonth(2026, 3),
            utcMs(2026, 3, 31, 23, 59),
            utc
        )
        val ext = report.extended

        // Song drilldown details
        val s1 = ext.songsByTime.first { it.songId == songA1.id }
        assertEquals(3, s1.longestStreakDays)
        assertEquals(3, s1.dailyHistory.size)
        assertEquals(1, s1.monthlyHistory.size)

        // Artist drilldown details + collaborators + artistsByPlays
        assertTrue(ext.artistUniverse.artistsByPlays.isNotEmpty())
        val alice = ext.artistUniverse.topArtists.first { it.artistName == "Alice" }
        assertEquals(1, alice.uniqueAlbumsCount)
        assertEquals("Track One", alice.definingTrackTitle)
        assertEquals(songA1.id, alice.definingTrackSongId)
        assertEquals("Odyssey", alice.definingAlbumName)
        assertEquals("Bob", alice.collaborators.single().artistName)
        assertTrue(alice.topSongs.size >= 2)
        assertEquals("Odyssey", alice.topAlbums.single().albumName)
        assertEquals(1, alice.monthlyDistribution.size)

        // Album drilldown track-by-track + callouts
        assertTrue(ext.albumsByPlays.isNotEmpty())
        val odyssey = ext.topAlbums.single()
        assertEquals(3, odyssey.trackStats.size)
        assertEquals("Track One", odyssey.mostPlayedTrack?.title)
        assertEquals("Track Three", odyssey.leastPlayedTrack?.title)
        assertEquals("Track Three", odyssey.mostSkippedTrack?.title)
        assertEquals(1, odyssey.monthlyDistribution.size)

        // Genre drilldown resolves genreId and deep fields
        val rockStat = ext.genreUniverse.stats.first { it.name == "Rock" }
        assertEquals(rockId, rockStat.genreId)
        assertEquals(2, rockStat.uniqueArtistsCount) // Alice + Bob
        assertEquals(2, rockStat.topSongs.size)
        assertEquals(1, rockStat.monthlyDistribution.size)
        assertEquals(100.0, rockStat.completionRatePercent, 0.1)
    }
}
