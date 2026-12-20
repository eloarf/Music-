package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.analytics.AnalyticsTimeUtils
import com.example.analytics.ListeningSessionTracker
import com.example.analytics.WrappedPeriod
import com.example.analytics.WrappedReportGenerator
import com.example.data.database.AppDatabase
import com.example.data.database.entity.GenreEntity
import com.example.data.database.entity.ListeningSessionEntity
import com.example.data.database.entity.SongEntity
import com.example.data.database.entity.SongGenreCrossRef
import com.example.data.model.Song
import com.example.data.model.toDomain
import com.example.data.repository.AnalyticsRepository
import com.example.data.repository.MusicRepository
import com.example.data.repository.SettingsRepository
import com.example.data.repository.TagRepository
import com.example.playback.PlaybackController
import com.example.ui.library.AlphabetIndexHelper
import com.example.ui.library.AlphabetSectionBuilder
import com.example.ui.library.LibrarySongListEntry
import kotlinx.coroutines.flow.first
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
import kotlin.math.abs

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class QueueNavigationAndWrappedAuditTest {

    private lateinit var context: Context
    private lateinit var db: AppDatabase
    private lateinit var settingsRepository: SettingsRepository

    private val utc: TimeZone = TimeZone.getTimeZone("UTC")
    private var fakeWallMs: Long = 0L
    private var fakeElapsedMs: Long = 1_000L

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        settingsRepository = SettingsRepository(context)
        fakeWallMs = utcMs(2026, 6, 15, 14, 0)
        fakeElapsedMs = 1_000L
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
        artist: String = "Test Artist",
        album: String = "Test Album",
        durationMs: Long = 200_000L,
        uriSuffix: String = title.lowercase().replace(Regex("[^a-z0-9]+"), "_")
    ): Song = runBlocking {
        val id = db.songDao().insertSong(
            SongEntity(
                audioUri = "content://media/audio/$uriSuffix",
                fileName = "$uriSuffix.flac",
                title = title,
                artist = artist,
                albumArtist = artist,
                album = album,
                trackNumber = 1,
                durationMs = durationMs,
                year = 2025,
                fileSizeBytes = 6_000_000L,
                dateAdded = 10_000L,
                lastModified = 10_000L,
                audioFormat = "FLAC"
            )
        )
        db.songDao().getSongById(id)!!.toDomain()
    }

    @Test
    fun `clear queue keeping current removes before and after items even in shuffled mid-queue and preserves undo`() {
        val originalQueue = listOf("T1", "T2", "Active", "T4", "T5")
        val plan = PlaybackController.QueueOperations.planClearKeepingCurrent(
            items = originalQueue,
            currentIndex = 2
        )
        assertNotNull(plan)
        assertEquals("Active", plan!!.keptEntry)
        assertEquals(listOf("T1", "T2"), plan.beforeEntries)
        assertEquals(listOf("T4", "T5"), plan.afterEntries)
        assertEquals(4, plan.totalRemovedCount)
        assertEquals(3..4, plan.removeAfterRange)
        assertEquals(0..1, plan.removeBeforeRange)

        // Simulates applying the remove ranges (afterCurrent then beforeCurrent)
        val working = originalQueue.toMutableList()
        plan.removeAfterRange?.let { working.subList(it.first, it.last + 1).clear() }
        plan.removeBeforeRange?.let { working.subList(it.first, it.last + 1).clear() }
        assertEquals(listOf("Active"), working)
        assertEquals(1, working.size)

        // Undo restores exact beforeEntries and afterEntries around kept index 0
        working.addAll(0, plan.beforeEntries)
        working.addAll(working.size, plan.afterEntries)
        assertEquals(originalQueue, working)

        // Single-item queue, empty queue, or out-of-bounds index produces null (nothing to clear)
        assertNull(PlaybackController.QueueOperations.planClearKeepingCurrent(listOf("Only"), 0))
        assertNull(PlaybackController.QueueOperations.planClearKeepingCurrent(emptyList<String>(), 0))
        assertNull(PlaybackController.QueueOperations.planClearKeepingCurrent(originalQueue, 99))
    }

    @Test
    fun `clearing queue at head or tail removes all other tracks cleanly`() {
        val headPlan = PlaybackController.QueueOperations.planClearKeepingCurrent(
            items = listOf("Now", "Next1", "Next2"),
            currentIndex = 0
        )!!
        assertEquals(emptyList<String>(), headPlan.beforeEntries)
        assertEquals(listOf("Next1", "Next2"), headPlan.afterEntries)
        assertEquals(2, headPlan.totalRemovedCount)
        assertEquals(1..2, headPlan.removeAfterRange)
        assertNull(headPlan.removeBeforeRange)

        val tailPlan = PlaybackController.QueueOperations.planClearKeepingCurrent(
            items = listOf("Prev1", "Prev2", "Now"),
            currentIndex = 2
        )!!
        assertEquals(listOf("Prev1", "Prev2"), tailPlan.beforeEntries)
        assertEquals(emptyList<String>(), tailPlan.afterEntries)
        assertEquals(2, tailPlan.totalRemovedCount)
        assertNull(tailPlan.removeAfterRange)
        assertEquals(0..1, tailPlan.removeBeforeRange)
    }

    @Test
    fun `tag operations detach delete gracefully and keep library tracks intact`() = runBlocking {
        val tagRepo = TagRepository(db.tagDao())
        val musicRepo = MusicRepository(db.songDao())
        val s1 = seedSong("Night Runner", uriSuffix = "tag_1")
        val s2 = seedSong("Midnight Neon", uriSuffix = "tag_2")

        assertTrue(tagRepo.toggleTagForSong(s1.id, "nightdrive"))
        assertTrue(tagRepo.toggleTagForSong(s2.id, "nightdrive"))
        assertTrue(tagRepo.toggleTagForSong(s1.id, "synth"))

        val nightTag = db.tagDao().getTagByName("nightdrive")!!
        val synthTag = db.tagDao().getTagByName("synth")!!

        // Explicit removal of #nightdrive from s1 leaves s1 in library & keeps #synth and s2's #nightdrive
        tagRepo.detachTag(s1.id, nightTag.id)
        val s1TagsAfterDetach = tagRepo.observeTagsForSong(s1.id).first().map { it.name }
        assertEquals(listOf("synth"), s1TagsAfterDetach)

        // Deleting a tag leaves songs in library & produces empty filtered matches gracefully
        tagRepo.deleteTag(nightTag.id)
        assertNull(db.tagDao().getTagByName("nightdrive"))
        val remainingSongs = musicRepo.observeAllSongs().first()
        assertEquals(2, remainingSongs.size)
        val s2MatchedAfterDelete = remainingSongs.filter { song ->
            song.tags.any { it.name.equals("nightdrive", ignoreCase = true) }
        }
        assertTrue(s2MatchedAfterDelete.isEmpty())
        assertEquals(listOf("synth"), remainingSongs.first { it.id == s1.id }.tags.map { it.name })
        assertNotNull(synthTag)
    }

    @Test
    fun `alphabetical helper normalizes accents puts symbols first and maps section offsets cleanly`() {
        val tNum = seedSong("7 Rings", artist = "Zara", uriSuffix = "alpha_num")
        val tSym = seedSong("!Prelude", artist = "Alpha", uriSuffix = "alpha_sym")
        val tBlank = seedSong("   ", artist = "Unknown", uriSuffix = "alpha_blank")
        val tAccent = seedSong("Élan", artist = "Beta", uriSuffix = "alpha_accent")
        val tLower = seedSong("echo", artist = "Alpha", uriSuffix = "alpha_lower")
        val tUpper = seedSong("echo", artist = "Zeta", uriSuffix = "alpha_upper")
        val tMid = seedSong("Aurora", artist = "Mina", uriSuffix = "alpha_aurora")

        val sorted = listOf(tAccent, tMid, tUpper, tNum, tLower, tBlank, tSym)
            .sortedWith(AlphabetIndexHelper.titleComparator)

        assertEquals(listOf("   ", "!Prelude", "7 Rings", "Aurora", "echo", "echo", "Élan"), sorted.map { it.title })
        assertEquals(tLower.id, sorted[4].id)
        assertEquals(tUpper.id, sorted[5].id)

        val sectioned = AlphabetSectionBuilder.buildSectionedSongItems(sorted)
        assertEquals(setOf("#", "A", "E"), sectioned.letterOffsets.keys)
        assertEquals(0, sectioned.letterOffsets["#"])
        assertEquals(4, sectioned.letterOffsets["A"])
        assertEquals(6, sectioned.letterOffsets["E"])
        val tracksOnly = sectioned.entries.filterIsInstance<LibrarySongListEntry.Track>()
        assertEquals(listOf(0, 1, 2, 3, 4, 5, 6), tracksOnly.map { it.indexInSongs })

        assertEquals("E", AlphabetSectionBuilder.nearestAvailableLetter("D", sectioned.letterOffsets))
        assertEquals("E", AlphabetSectionBuilder.nearestAvailableLetter("Z", sectioned.letterOffsets))
        assertEquals("#", AlphabetSectionBuilder.nearestAvailableLetter("#", sectioned.letterOffsets))
    }

    @Test
    fun `song rating bounds clamp 0 to 10 and clear resets to zero`() = runBlocking {
        val repo = MusicRepository(db.songDao())
        val song = seedSong("Rate Me", uriSuffix = "rating_bounds")

        repo.setSongRating(song.id, 7)
        assertEquals(7, db.songDao().getSongById(song.id)!!.rating)

        repo.setSongRating(song.id, 42)
        assertEquals(10, db.songDao().getSongById(song.id)!!.rating)

        repo.setSongRating(song.id, -5)
        assertEquals(0, db.songDao().getSongById(song.id)!!.rating)

        repo.setSongRating(song.id, 9)
        assertEquals(9, db.songDao().getSongById(song.id)!!.rating)

        repo.setSongRating(song.id, 0)
        assertEquals(0, db.songDao().getSongById(song.id)!!.rating)
    }

    @Test
    fun `session tracker excludes pauses and seek distance records replay and conserves midnight split`() = runBlocking {
        val song = seedSong("Session Precision", durationMs = 100_000L, uriSuffix = "precision_1")
        settingsRepository.getSettingsOnce()
        val analyticsRepo = AnalyticsRepository(db.listeningDao(), db.songDao(), db.genreDao(), db.artistDao())
        val tracker = ListeningSessionTracker(
            analyticsRepository = analyticsRepo,
            settingsRepository = settingsRepository,
            wallClockMs = { fakeWallMs },
            elapsedClockMs = { fakeElapsedMs },
            checkpointIntervalMs = 60_000L,
            timeZoneProvider = { utc }
        )

        // Start playback and play 60s
        tracker.onTrackSelected(song, source = "LIBRARY", isPlayingNow = true)
        fakeElapsedMs += 60_000L
        fakeWallMs += 60_000L

        // Pause for 120s -> must NOT add to actualListenedMs
        tracker.onPlayingStateChanged(false)
        fakeElapsedMs += 120_000L
        fakeWallMs += 120_000L

        // Resume and play 25s (total 85s >= 80% of 100s) -> seek forward +10s (must not inflate duration)
        tracker.onPlayingStateChanged(true)
        fakeElapsedMs += 25_000L
        fakeWallMs += 25_000L
        tracker.onSeekWithinTrack(deltaMs = 10_000L, targetPositionMs = 95_000L, isPlayingNow = true)

        // Repeat-one / restart after completion flushes finished session and starts new replayed session
        tracker.onSeekWithinTrack(deltaMs = -95_000L, targetPositionMs = 0L, isPlayingNow = true)
        fakeElapsedMs += 20_000L
        fakeWallMs += 20_000L
        tracker.onStopPlayback()?.join()
        tracker.awaitPendingPersistence()
        // Ensure both asynchronous Room transactions settle in Robolectric DataStore/executor
        var recorded = db.listeningDao().getAllSessionsOnce().sortedBy { it.sessionStart }
        var attempts = 0
        while (recorded.size < 2 && attempts < 20) {
            kotlinx.coroutines.delay(25L)
            recorded = db.listeningDao().getAllSessionsOnce().sortedBy { it.sessionStart }
            attempts++
        }
        assertEquals(2, recorded.size)
        assertEquals(85_000L, recorded[0].actualListenedMs)
        assertEquals(ListeningSessionEntity.STATUS_COMPLETED, recorded[0].completionStatus)
        assertEquals(ListeningSessionEntity.REASON_NATURAL_END, recorded[0].endReason)
        assertFalse(recorded[0].isReplayed)

        assertEquals(20_000L, recorded[1].actualListenedMs)
        assertTrue(recorded[1].isReplayed)
        assertEquals(1, recorded[1].replayCount)

        // Midnight crossing session split conserves exact actualListenedMs
        val midnightStart = utcMs(2026, 6, 15, 23, 55)
        val midnightEnd = utcMs(2026, 6, 16, 0, 5)
        val crossing = ListeningSessionEntity(
            songId = song.id,
            songTitleSnapshot = song.title,
            artistSnapshot = song.artist,
            albumSnapshot = song.album,
            genreSnapshot = "",
            sessionStart = midnightStart,
            sessionEnd = midnightEnd,
            actualListenedMs = 600_000L,
            completionStatus = ListeningSessionEntity.STATUS_COMPLETED,
            playbackSource = "LIBRARY",
            endReason = ListeningSessionEntity.REASON_NATURAL_END,
            localDayKey = "2026-06-15",
            utcOffsetMinutes = 0,
            durationAtPlaybackMs = 600_000L,
            trackingSchemaVersion = ListeningSessionEntity.TRACKING_VERSION_V9
        )
        val slices = AnalyticsTimeUtils.splitSessionAcrossLocalHours(crossing, utc)
        assertEquals(2, slices.size)
        assertEquals("2026-06-15", slices[0].localDayKey)
        assertEquals(23, slices[0].hourOfDay)
        assertEquals("2026-06-16", slices[1].localDayKey)
        assertEquals(0, slices[1].hourOfDay)
        assertEquals(600_000L, slices.sumOf { it.durationMs })
    }

    @Test
    fun `wrapped report computes exact time units multi-genre split legacy disclosure and all top song sorts`() = runBlocking {
        val rockId = db.genreDao().insertGenre(
            GenreEntity(name = "Rock", normalizedName = "rock", category = "CUSTOM", colorHex = 0xFFE94E8A)
        )
        val indieId = db.genreDao().insertGenre(
            GenreEntity(name = "Indie", normalizedName = "indie", category = "CUSTOM", colorHex = 0xFF4ECDC4)
        )

        val epicSong = seedSong("Epic Collab", artist = "Artist A feat. Artist B", durationMs = 300_000L, uriSuffix = "wr_epic")
        val skipSong = seedSong("Often Skipped", artist = "Artist C", durationMs = 200_000L, uriSuffix = "wr_skip")

        db.genreDao().attachGenresToSongs(
            listOf(
                SongGenreCrossRef(epicSong.id, rockId),
                SongGenreCrossRef(epicSong.id, indieId),
                SongGenreCrossRef(skipSong.id, rockId)
            )
        )

        val now = utcMs(2026, 6, 20, 12, 0)
        // Total target = 180,000,000 ms = 3,000 min = 50h 0m = 2.08333... eq days (2d 2h 0m)
        val sessions = mutableListOf<ListeningSessionEntity>()
        val day1Start = utcMs(2026, 6, 18, 10, 0)
        repeat(3) { i ->
            val st = day1Start + i * 60_000_000L
            sessions += ListeningSessionEntity(
                songId = epicSong.id,
                songTitleSnapshot = epicSong.title,
                artistSnapshot = epicSong.artist,
                albumSnapshot = epicSong.album,
                genreSnapshot = "Rock; Indie",
                sessionStart = st,
                sessionEnd = st + 59_000_000L,
                actualListenedMs = 59_000_000L,
                completionStatus = ListeningSessionEntity.STATUS_COMPLETED,
                playbackSource = "LIBRARY",
                endReason = ListeningSessionEntity.REASON_NATURAL_END,
                localDayKey = "2026-06-18",
                utcOffsetMinutes = 0,
                isQualifiedPlay = true,
                durationAtPlaybackMs = epicSong.durationMs,
                isReplayed = i > 0,
                replayCount = if (i > 0) 1 else 0,
                trackingSchemaVersion = if (i == 0) 1 else ListeningSessionEntity.TRACKING_VERSION_V9
            )
        }
        repeat(3) { i ->
            val st = utcMs(2026, 6, 19, 10 + i, 0)
            sessions += ListeningSessionEntity(
                songId = skipSong.id,
                songTitleSnapshot = skipSong.title,
                artistSnapshot = skipSong.artist,
                albumSnapshot = skipSong.album,
                genreSnapshot = "Rock",
                sessionStart = st,
                sessionEnd = st + 1_000_000L,
                actualListenedMs = 1_000_000L,
                completionStatus = ListeningSessionEntity.STATUS_SKIPPED,
                playbackSource = "LIBRARY",
                endReason = ListeningSessionEntity.REASON_SKIPPED_NEXT,
                localDayKey = "2026-06-19",
                utcOffsetMinutes = 0,
                isQualifiedPlay = false,
                durationAtPlaybackMs = skipSong.durationMs,
                trackingSchemaVersion = ListeningSessionEntity.TRACKING_VERSION_V9
            )
        }
        sessions.forEach { db.listeningDao().insertSession(it) }

        val generator = WrappedReportGenerator(
            listeningDao = db.listeningDao(),
            songDao = db.songDao(),
            tagDao = db.tagDao(),
            genreDao = db.genreDao(),
            journalDao = db.journalDao(),
            artistDao = db.artistDao()
        )
        val report = generator.generate(WrappedPeriod.AllTime, nowMs = now, timeZone = utc)
        val ov = report.extended.overview

        // Conservation & multi-unit formatting checks
        assertEquals(180_000_000L, ov.totalListenedMs)
        assertEquals(3_000L, ov.totalMinutes)
        assertEquals(50L, ov.hoursPart)
        assertEquals(0L, ov.minutesPart)
        assertEquals(2L, ov.daysPart)
        assertEquals(2L, ov.hoursAfterDaysPart)
        assertTrue(abs(ov.equivalentDays - (180_000_000.0 / 86_400_000.0)) < 1e-6)

        // Legacy v1 vs v9 disclosure check
        assertEquals(5, ov.v9TrackedSessionsCount)
        assertEquals(6, ov.totalSessionsCount)
        assertNotNull(ov.legacyDisclosure)
        assertTrue(ov.legacyDisclosure!!.contains("1 of 6"))

        // Multi-genre 1/N split: shares sum to 100.0%
        val genreSumPct = report.extended.genreUniverse.stats.sumOf { it.percentage }
        assertTrue("Expected genre share sum ~100%, got $genreSumPct", abs(genreSumPct - 100.0) < 0.1)
        val rockStat = report.extended.genreUniverse.stats.first { it.name == "Rock" }
        val indieStat = report.extended.genreUniverse.stats.first { it.name == "Indie" }
        assertEquals(91_500_000L, rockStat.totalMs)
        assertEquals(88_500_000L, indieStat.totalMs)

        // Multi-artist collab attribution does not inflate overall totalListenedMs
        assertEquals(180_000_000L, report.totalListenedMs)
        assertNotNull(report.extended.artistUniverse.collabOverlapDisclosure)

        // Completed & Skipped song rankings are accurately populated
        assertEquals(epicSong.id, report.extended.songsByCompleted.first().songId)
        assertEquals(3, report.extended.songsByCompleted.first().completedPlays)
        assertEquals(listOf(skipSong.id), report.extended.songsBySkipped.map { it.songId })
        assertEquals(3, report.extended.songsBySkipped.first().explicitSkips)
    }
}
