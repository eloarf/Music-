package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.analytics.ArchetypeInputs
import com.example.analytics.ArchetypeScorer
import com.example.analytics.WrappedMetricsCalculator
import com.example.analytics.WrappedPeriod
import com.example.analytics.WrappedReportGenerator
import com.example.data.database.AppDatabase
import com.example.data.database.dao.SongWithRelations
import com.example.data.database.entity.JournalEntryEntity
import com.example.data.database.entity.ListeningSessionEntity
import com.example.data.database.entity.SongEntity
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

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class Phase3WrappedMetricsTest {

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

    private fun dummySong(
        id: Long,
        title: String,
        artist: String = "Artist",
        album: String = "Album",
        dateAdded: Long = 1000L,
        year: Int = 2024
    ): SongWithRelations = SongWithRelations(
        song = SongEntity(
            id = id,
            audioUri = "content://media/audio/$id",
            fileName = "song_$id.flac",
            title = title,
            artist = artist,
            albumArtist = artist,
            album = album,
            trackNumber = 1,
            durationMs = 240_000L,
            year = year,
            fileSizeBytes = 100L,
            dateAdded = dateAdded,
            lastModified = dateAdded,
            audioFormat = "FLAC"
        ),
        tags = emptyList(),
        genres = emptyList()
    )

    private fun makeSession(
        songId: Long?,
        title: String,
        startMs: Long,
        durationMs: Long,
        dayKey: String,
        status: String = ListeningSessionEntity.STATUS_COMPLETED,
        endReason: String = ListeningSessionEntity.REASON_NATURAL_END,
        artist: String = "Artist"
    ): ListeningSessionEntity = ListeningSessionEntity(
        songId = songId,
        songTitleSnapshot = title,
        artistSnapshot = artist,
        albumSnapshot = "Album",
        genreSnapshot = "",
        sessionStart = startMs,
        sessionEnd = startMs + durationMs,
        actualListenedMs = durationMs,
        completionStatus = status,
        playbackSource = "LIBRARY",
        endReason = endReason,
        localDayKey = dayKey,
        utcOffsetMinutes = 0
    )

    @Test
    fun `listening clock 24h histogram and 7x24 heatmap split midnight boundaries accurately`() {
        val start = utcMs(2025, 4, 5, 23, 40) // Saturday 23:40 UTC
        val sessions = listOf(
            makeSession(1L, "Midnight", start, 40 * 60_000L, "2025-04-05") // 20m Sat 23h + 20m Sun 00h
        )
        val clock = WrappedMetricsCalculator.computeListeningClock(sessions, utc)
        assertEquals(20L, clock.hourlyMinutes[23])
        assertEquals(20L, clock.hourlyMinutes[0])
        assertEquals(20L, clock.weekdayMinutes[5]) // Saturday
        assertEquals(20L, clock.weekdayMinutes[6]) // Sunday
        assertEquals(20L, clock.weekdayHourHeatmap[5][23])
        assertEquals(20L, clock.weekdayHourHeatmap[6][0])
    }

    @Test
    fun `calendar heatmap handles leap year 366 days and non-leap 365 days preserving zero days`() {
        val leapSession = makeSession(1L, "Leap", utcMs(2024, 2, 29, 10, 0), 12 * 60_000L, "2024-02-29")
        val leapHeatmap = WrappedMetricsCalculator.computeCalendarHeatmap(
            sessions = listOf(leapSession),
            period = WrappedPeriod.Year(2024),
            nowMs = utcMs(2025, 1, 1, 0, 0),
            timeZone = utc
        )
        assertEquals(366, leapHeatmap.size)
        val feb29 = leapHeatmap.first { it.dateKey == "2024-02-29" }
        assertEquals(12L, feb29.minutes)
        assertEquals(3, feb29.weekdayMon0) // 2024-02-29 was Thursday (Mon=0..Thu=3)
        assertEquals(0L, leapHeatmap.first { it.dateKey == "2024-03-01" }.minutes)

        val nonLeapHeatmap = WrappedMetricsCalculator.computeCalendarHeatmap(
            sessions = emptyList(),
            period = WrappedPeriod.Year(2025),
            nowMs = utcMs(2025, 12, 1, 0, 0),
            timeZone = utc
        )
        assertEquals(365, nonLeapHeatmap.size)
        assertTrue(nonLeapHeatmap.all { it.minutes == 0L })
    }

    @Test
    fun `biggest listening day breaks ties deterministically and resolves top song`() {
        val s1 = makeSession(1L, "Alpha", utcMs(2025, 5, 1, 10, 0), 10 * 60_000L, "2025-05-01")
        val s2 = makeSession(2L, "Beta", utcMs(2025, 5, 2, 10, 0), 10 * 60_000L, "2025-05-02")
        val biggest = WrappedMetricsCalculator.computeBiggestListeningDay(listOf(s2, s1), emptyMap(), utc)!!
        assertEquals("2025-05-01", biggest.localDayKey)
        assertEquals(10 * 60_000L, biggest.totalMs)
        assertEquals("Alpha", biggest.topSongTitle)
    }

    @Test
    fun `longest stretch merges gaps under 10m without inflating duration and splits at 10m`() {
        val t0 = utcMs(2025, 6, 1, 14, 0)
        val s1 = makeSession(1L, "Song A", t0, 5 * 60_000L, "2025-06-01")
        // 9-minute gap -> MUST merge, listened time = 5m + 6m = 11m
        val s2 = makeSession(2L, "Song B", t0 + 14 * 60_000L, 6 * 60_000L, "2025-06-01")
        // 10-minute exact gap -> MUST split into new stretch
        val s3 = makeSession(3L, "Song C", t0 + 30 * 60_000L, 8 * 60_000L, "2025-06-01")

        val stretch = WrappedMetricsCalculator.computeLongestStretch(listOf(s1, s2, s3), emptyMap(), utc)!!
        assertEquals(11 * 60_000L, stretch.totalListenedMs)
        assertEquals(2, stretch.sessionCount)
        assertEquals("Song B", stretch.topSongTitle)
    }

    @Test
    fun `obsession uses O(N) sliding 7-day window favoring concentrated burst over scattered plays`() {
        // Song A: 7 scattered plays spaced 5 days apart -> max 2 inside any 7-day window
        val scattered = (0 until 7).map { i ->
            val day = 1 + i * 5
            val month = if (day <= 31) 1 else 2
            val dom = if (day <= 31) day else day - 31
            val dk = String.format("2025-%02d-%02d", month, dom)
            makeSession(1L, "Scattered", utcMs(2025, month, dom, 12, 0), 120_000L, dk)
        }
        // Song B: 5 plays within 4 days (Jan 10..Jan 13) -> max 5 inside a 7-day window -> wins!
        val burst = (0 until 5).map { i ->
            val dom = 10 + (i % 4)
            makeSession(2L, "Obsession Track", utcMs(2025, 1, dom, 9 + i, 0), 120_000L, "2025-01-$dom")
        }

        val obsession = WrappedMetricsCalculator.computeObsession(scattered + burst, emptyMap(), utc)!!
        assertEquals("Obsession Track", obsession.songTitle)
        assertEquals(5, obsession.qualifiedPlays)
        assertEquals("2025-01-10", obsession.startDateKey)
        assertEquals("2025-01-13", obsession.endDateKey)

        // Synthetic 5,000-play performance check
        val bigList = (0 until 5_000).map { idx ->
            val t = utcMs(2025, 1, 1, 0, 0) + idx * 3_600_000L
            makeSession(99L, "Loop", t, 60_000L, com.example.analytics.AnalyticsTimeUtils.formatLocalDayKey(t, 0))
        }
        val bigObs = WrappedMetricsCalculator.computeObsession(bigList, emptyMap(), utc)!!
        assertEquals(7 * 24, bigObs.qualifiedPlays)
    }

    @Test
    fun `monthly top songs for Year returns all 12 months with empty state for idle months`() {
        val sessions = listOf(
            makeSession(1L, "Winter", utcMs(2025, 1, 10, 10, 0), 300_000L, "2025-01-10"),
            makeSession(2L, "Summer", utcMs(2025, 7, 15, 12, 0), 400_000L, "2025-07-15")
        )
        val monthly = WrappedMetricsCalculator.computeMonthlyTopSongs(sessions, WrappedPeriod.Year(2025), emptyMap(), utc)
        assertEquals(12, monthly.size)
        assertEquals("Winter", monthly[0].songTitle)
        assertNull(monthly[1].songTitle)
        assertEquals(0L, monthly[1].totalMs)
        assertEquals("Summer", monthly[6].songTitle)
        assertNull(monthly[11].songTitle)
    }

    @Test
    fun `library vintage and discovery rate handle missing dates, NaN safety, and prior-history tracks`() {
        val songNew = dummySong(1L, "New Track", dateAdded = utcMs(2025, 3, 1, 0, 0))
        val songOld = dummySong(2L, "Old Track", dateAdded = utcMs(2023, 1, 1, 0, 0))
        val songUnknown = dummySong(3L, "Unknown Date", dateAdded = 0L)
        val songsMap = mapOf(1L to songNew, 2L to songOld, 3L to songUnknown)

        val sessions = listOf(
            makeSession(1L, "New Track", utcMs(2025, 3, 5, 10, 0), 300_000L, "2025-03-05"),
            makeSession(2L, "Old Track", utcMs(2025, 3, 5, 11, 0), 100_000L, "2025-03-05"),
            makeSession(3L, "Unknown Date", utcMs(2025, 3, 5, 12, 0), 200_000L, "2025-03-05")
        )

        val vintage = WrappedMetricsCalculator.computeLibraryVintage(
            sessions = sessions,
            songsById = songsMap,
            vintageCutoffMs = utcMs(2025, 1, 1, 0, 0)
        )
        assertEquals(300_000L, vintage.newMusicMs)
        assertEquals(100_000L, vintage.oldMusicMs)
        assertEquals(200_000L, vintage.unknownDateMs)
        assertEquals(75.0, vintage.newPercent, 0.01)
        assertEquals(25.0, vintage.oldPercent, 0.01)

        // Pure unknown dates must yield 0.0 without NaN
        val allUnknown = WrappedMetricsCalculator.computeLibraryVintage(
            sessions = listOf(sessions[2]),
            songsById = songsMap,
            vintageCutoffMs = utcMs(2025, 1, 1, 0, 0)
        )
        assertFalse(allUnknown.newPercent.isNaN())
        assertEquals(0.0, allUnknown.newPercent, 0.001)

        // Discovery rate counts only tracks whose first-ever play is inside [periodStartMs, periodEndExclusiveMs)
        val firstPlays = mapOf(
            1L to utcMs(2025, 3, 5, 10, 0), // discovered inside 2025
            2L to utcMs(2023, 6, 1, 10, 0)  // discovered in 2023 -> NOT new in 2025!
        )
        val discovery = WrappedMetricsCalculator.computeDiscoveryRate(
            sessions = sessions,
            firstPlayBySongId = firstPlays,
            periodStartMs = utcMs(2025, 1, 1, 0, 0),
            periodEndExclusiveMs = utcMs(2026, 1, 1, 0, 0),
            songsById = songsMap
        )
        assertEquals(1, discovery.newlyDiscoveredCount)
        assertEquals(listOf("New Track"), discovery.newlyDiscoveredTitles)
    }

    @Test
    fun `skip analytics excludes songs under 3 qualifying sessions and separates SEEK_AWAY from explicit skips`() {
        val sessions = listOf(
            // Track A: 2 sessions, both SKIPPED_NEXT -> excluded (< 3)
            makeSession(1L, "Under Threshold", utcMs(2025, 1, 1, 10, 0), 10_000L, "2025-01-01", ListeningSessionEntity.STATUS_SKIPPED, ListeningSessionEntity.REASON_SKIPPED_NEXT),
            makeSession(1L, "Under Threshold", utcMs(2025, 1, 1, 10, 5), 10_000L, "2025-01-01", ListeningSessionEntity.STATUS_SKIPPED, ListeningSessionEntity.REASON_SKIPPED_PREVIOUS),
            // Track B: 3 sessions -> 2 explicit skips, 1 SEEK_AWAY (NOT counted as explicit skip!) -> 66.7%
            makeSession(2L, "Skipped Often", utcMs(2025, 1, 1, 11, 0), 10_000L, "2025-01-01", ListeningSessionEntity.STATUS_SKIPPED, ListeningSessionEntity.REASON_SKIPPED_NEXT),
            makeSession(2L, "Skipped Often", utcMs(2025, 1, 1, 11, 5), 10_000L, "2025-01-01", ListeningSessionEntity.STATUS_SKIPPED, ListeningSessionEntity.REASON_SKIPPED_NEXT),
            makeSession(2L, "Skipped Often", utcMs(2025, 1, 1, 11, 10), 40_000L, "2025-01-01", ListeningSessionEntity.STATUS_PARTIAL, ListeningSessionEntity.REASON_SEEK_AWAY)
        )
        val skipStats = WrappedMetricsCalculator.computeSkipAnalytics(sessions, emptyMap())
        assertEquals(4, skipStats.explicitSkipCount)
        assertEquals(1, skipStats.seekAwayCount)
        assertEquals(1, skipStats.mostSkippedSongs.size)
        assertEquals("Skipped Often", skipStats.mostSkippedSongs.first().songTitle)
        assertEquals(2, skipStats.mostSkippedSongs.first().skipCount)
        assertEquals(66.66, skipStats.mostSkippedSongs.first().skipRatePercent, 0.2)
    }

    @Test
    fun `journal insights stays null below 5 qualifying entries and populates at 5 plus`() {
        val sessions = listOf(
            makeSession(1L, "Song", utcMs(2025, 8, 10, 20, 0), 600_000L, "2025-08-10", artist = "August Artist")
        )
        val fourEntries = (1..4).map { i ->
            JournalEntryEntity(id = i.toLong(), content = "Note $i", createdAt = utcMs(2025, 8, i, 12, 0), mood = "Calm", artistSnapshot = "August Artist")
        }
        val extraBlankMood = JournalEntryEntity(id = 99L, content = "Blank mood", createdAt = utcMs(2025, 8, 9, 12, 0), mood = "   ")
        assertNull(WrappedMetricsCalculator.computeJournalInsights(fourEntries + extraBlankMood, sessions, utc))

        val fiveEntries = fourEntries + JournalEntryEntity(
            id = 5L, content = "Fifth", createdAt = utcMs(2025, 9, 2, 12, 0), mood = "Reflective", artistSnapshot = "Sept Artist"
        )
        val insight = WrappedMetricsCalculator.computeJournalInsights(fiveEntries, sessions, utc)
        assertNotNull(insight)
        assertEquals(5, insight!!.qualifyingEntryCount)
        assertEquals("Calm · August 2025", insight.peakMoodMonthLabel)
        assertEquals("Calm", insight.topMoodArtists[0].mood)
        assertEquals("August Artist", insight.topMoodArtists[0].topArtist)
    }

    @Test
    fun `all 8 listener archetypes are reachable with normalized scores and top 2 reasons`() {
        val base = ArchetypeInputs(
            totalSessions = 20,
            totalListenedMs = 3_600_000L,
            completionRatePercent = 50,
            skipRatePercent = 20.0,
            nightHoursSharePercent = 10.0,
            uniqueArtists = 4,
            genreCount = 2,
            newlyDiscoveredCount = 2,
            topSongMs = 200_000L,
            topArtistMs = 500_000L,
            obsessionPlays = 2,
            longestStretchMs = 900_000L,
            biggestDayMs = 1_200_000L,
            taggedSessionsSharePercent = 0.0,
            qualifyingJournalEntries = 0,
            oldMusicSharePercent = 0.0,
            retroTracksMs = 0L
        )

        val cases = listOf(
            "Deep Listener" to base.copy(completionRatePercent = 98, skipRatePercent = 0.0),
            "Night Owl" to base.copy(nightHoursSharePercent = 90.0, completionRatePercent = 90),
            "Explorer" to base.copy(uniqueArtists = 18, genreCount = 8, newlyDiscoveredCount = 15, skipRatePercent = 25.0),
            "Loyalist" to base.copy(topSongMs = 1_500_000L, topArtistMs = 2_400_000L, obsessionPlays = 10, skipRatePercent = 25.0),
            "Skipper" to base.copy(completionRatePercent = 10, skipRatePercent = 85.0),
            "Marathoner" to base.copy(longestStretchMs = 3 * 3_600_000L, biggestDayMs = 4 * 3_600_000L, skipRatePercent = 25.0),
            "Mood Curator" to base.copy(qualifyingJournalEntries = 10, taggedSessionsSharePercent = 80.0, skipRatePercent = 25.0),
            "Nostalgist" to base.copy(oldMusicSharePercent = 95.0, retroTracksMs = 3_000_000L, skipRatePercent = 25.0)
        )

        cases.forEach { (expectedName, input) ->
            val result = ArchetypeScorer.score(input)
            assertEquals("Expected $expectedName for crafted input", expectedName, result.primaryArchetype)
            assertEquals(2, result.topReasons.size)
            result.scoresByArchetype.values.forEach { score ->
                assertFalse(score.isNaN())
                assertTrue("Score $score out of [0,1]", score in 0.0..1.0)
            }
        }
    }

    @Test
    fun `WrappedReportGenerator end to end populates Phase 3 fields safely for single and empty states`() = runBlocking {
        val gen = WrappedReportGenerator(db.listeningDao(), db.songDao(), db.tagDao(), db.genreDao(), db.journalDao())
        val empty = gen.generate(WrappedPeriod.Year(2025), utcMs(2025, 12, 1, 12, 0), utc)
        assertFalse(empty.hasData)
        assertEquals(0L, empty.totalListenedMs)

        val songId = db.songDao().insertSong(
            SongEntity(
                audioUri = "content://media/audio/p3",
                fileName = "p3.flac",
                title = "Single Session",
                artist = "Solo",
                albumArtist = "Solo",
                album = "EP",
                trackNumber = 1,
                durationMs = 200_000L,
                year = 2010,
                fileSizeBytes = 100L,
                dateAdded = utcMs(2025, 2, 1, 0, 0),
                lastModified = 1000L,
                audioFormat = "FLAC"
            )
        )
        db.listeningDao().insertSession(
            makeSession(songId, "Single Session", utcMs(2025, 5, 10, 23, 0), 180_000L, "2025-05-10", artist = "Solo")
        )
        val report = gen.generate(WrappedPeriod.Year(2025), utcMs(2025, 12, 1, 12, 0), utc)
        assertTrue(report.hasData)
        assertEquals(365, report.calendarHeatmap.size)
        assertEquals(12, report.monthlyTopSongs.size)
        assertEquals(2, report.archetypeReasons.size)
        assertNull(report.journalInsights) // < 5 journal entries
        assertEquals(1, report.discoveryRate.newlyDiscoveredCount)
        assertNotNull(report.biggestDay)
        assertNotNull(report.longestStretch)
    }
}
