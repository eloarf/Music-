package com.example

import com.example.analytics.ComparisonPreset
import com.example.analytics.DeepListeningIntelligenceEngine
import com.example.data.database.dao.SongWithRelations
import com.example.data.database.entity.GenreEntity
import com.example.data.database.entity.ListeningSessionEntity
import com.example.data.database.entity.SongEntity
import com.example.data.database.entity.TagEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.TimeZone

class Phase10IntelligenceTest {

    private val utc: TimeZone = TimeZone.getTimeZone("UTC")
    private val dayMs = 86_400_000L

    private fun makeSongRel(
        id: Long,
        title: String,
        artist: String = "Artist A",
        album: String = "Album One",
        durationMs: Long = 200_000L,
        genres: List<GenreEntity> = emptyList(),
        tags: List<TagEntity> = emptyList(),
        isFavorite: Boolean = false
    ): SongWithRelations = SongWithRelations(
        song = SongEntity(
            id = id,
            audioUri = "content://media/audio/$id",
            fileName = "$id.mp3",
            title = title,
            artist = artist,
            albumArtist = artist,
            album = album,
            trackNumber = id.toInt(),
            durationMs = durationMs,
            year = 2024,
            fileSizeBytes = 3_000_000L,
            dateAdded = 1_700_000_000_000L,
            lastModified = 1_700_000_000_000L,
            audioFormat = "MP3",
            isFavorite = isFavorite
        ),
        tags = tags,
        genres = genres
    )

    @Test
    fun `zero baseline comparisons return null percent delta and never produce NaN or Infinity`() {
        val nowMs = 1_735_689_600_000L // 2025-01-01 00:00:00 UTC
        val s1 = makeSongRel(1L, "Fresh Track", "New Artist")
        val songsById = mapOf(1L to s1)

        // Sessions strictly inside the current 7-day window; zero sessions in prior 7 days
        val sessions = listOf(
            ListeningSessionEntity(
                id = 1L,
                songId = 1L,
                songTitleSnapshot = "Fresh Track",
                artistSnapshot = "New Artist",
                albumSnapshot = "Album One",
                genreSnapshot = "",
                sessionStart = nowMs - 2 * dayMs + 3_600_000L,
                sessionEnd = nowMs - 2 * dayMs + 3_800_000L,
                actualListenedMs = 180_000L,
                completionStatus = ListeningSessionEntity.STATUS_COMPLETED,
                playbackSource = "LIBRARY",
                sourceType = ListeningSessionEntity.SOURCE_LIBRARY,
                isQualifiedPlay = true,
                durationAtPlaybackMs = 200_000L,
                localDayKey = "2024-12-30"
            )
        )

        val cmp = DeepListeningIntelligenceEngine.computeComparison(
            preset = ComparisonPreset.THIS_WEEK_VS_LAST_WEEK,
            allSessions = sessions,
            songsById = songsById,
            nowMs = nowMs,
            timeZone = utc
        )

        assertEquals(180_000L, cmp.currentTotalMs)
        assertEquals(0L, cmp.previousTotalMs)
        assertNull(cmp.listeningTimeDeltaPercent)
        assertNull(cmp.qualifiedPlaysDeltaPercent)
        assertFalse(cmp.completionShiftPoints.isNaN())
        assertFalse(cmp.skipShiftPoints.isInfinite())
        assertTrue(cmp.topGainers.isNotEmpty())
        assertTrue(cmp.topGainers.first().isNew)
        assertNull(cmp.topGainers.first().percentDelta)
        assertTrue("New Artist" in cmp.newcomers)
        assertNull(DeepListeningIntelligenceEngine.percentDelta(100.0, 0.0))
        assertNull(DeepListeningIntelligenceEngine.percentDelta(Double.NaN, 10.0))
    }

    @Test
    fun `strict playlist intelligence excludes non playlist and other playlist sessions`() {
        val songsById = mapOf(
            1L to makeSongRel(1L, "Track A"),
            2L to makeSongRel(2L, "Track B")
        )
        val base = 1_730_000_000_000L
        val sessions = listOf(
            // Belongs to playlist 10
            ListeningSessionEntity(
                id = 1L, songId = 1L, songTitleSnapshot = "Track A", artistSnapshot = "Artist A",
                albumSnapshot = "Album One", genreSnapshot = "", sessionStart = base, sessionEnd = base + 180_000L,
                actualListenedMs = 180_000L, completionStatus = ListeningSessionEntity.STATUS_COMPLETED,
                playbackSource = "PLAYLIST:Focus", sourceType = ListeningSessionEntity.SOURCE_PLAYLIST,
                sourcePlaylistId = 10L, isQualifiedPlay = true, localDayKey = "2024-10-27"
            ),
            // Same song played from Library — MUST BE EXCLUDED
            ListeningSessionEntity(
                id = 2L, songId = 1L, songTitleSnapshot = "Track A", artistSnapshot = "Artist A",
                albumSnapshot = "Album One", genreSnapshot = "", sessionStart = base + 500_000L, sessionEnd = base + 700_000L,
                actualListenedMs = 200_000L, completionStatus = ListeningSessionEntity.STATUS_COMPLETED,
                playbackSource = "LIBRARY", sourceType = ListeningSessionEntity.SOURCE_LIBRARY,
                sourcePlaylistId = null, isQualifiedPlay = true, localDayKey = "2024-10-27"
            ),
            // Different playlist 20 — MUST BE EXCLUDED
            ListeningSessionEntity(
                id = 3L, songId = 2L, songTitleSnapshot = "Track B", artistSnapshot = "Artist A",
                albumSnapshot = "Album One", genreSnapshot = "", sessionStart = base + 900_000L, sessionEnd = base + 1_000_000L,
                actualListenedMs = 100_000L, completionStatus = ListeningSessionEntity.STATUS_PARTIAL,
                playbackSource = "PLAYLIST:Gym", sourceType = ListeningSessionEntity.SOURCE_PLAYLIST,
                sourcePlaylistId = 20L, isQualifiedPlay = true, localDayKey = "2024-10-27"
            )
        )

        val profile10 = DeepListeningIntelligenceEngine.computePlaylistProfile(10L, sessions, songsById, utc)
        assertEquals(180_000L, profile10.totalListenedMs)
        assertEquals(1, profile10.totalSessions)
        assertEquals(1, profile10.qualifiedPlays)
        assertEquals(100.0, profile10.completionRatePercent, 0.01)
        assertEquals("Track A", profile10.topTrack?.name)
        assertEquals(1, profile10.activeDaysCount)
    }

    @Test
    fun `playback behaviour and routine detect seeks background split sitting streak and sequential album runs`() {
        val g1 = GenreEntity(id = 1L, name = "Jazz", normalizedName = "jazz", category = "POPULAR", colorHex = 0xFF112233L)
        val g2 = GenreEntity(id = 2L, name = "Soul", normalizedName = "soul", category = "POPULAR", colorHex = 0xFF445566L)
        val tag1 = TagEntity(id = 1L, name = "night", colorHex = 0xFF778899L)
        val songsById = mapOf(
            1L to makeSongRel(1L, "Side A", "Miles", "Blue Dawn", 200_000L, genres = listOf(g1, g2), tags = listOf(tag1), isFavorite = true),
            2L to makeSongRel(2L, "Side B", "Miles", "Blue Dawn", 200_000L, genres = listOf(g1)),
            3L to makeSongRel(3L, "Untagged Instrumental", "Miles", "Blue Dawn", 200_000L, genres = emptyList())
        )

        val day1Start = 1_733_047_200_000L // 2024-12-01 10:00:00 UTC (Sunday -> weekend)
        val sessions = listOf(
            // 3 consecutive tracks inside 20-min gap, first two form sequential album run
            ListeningSessionEntity(
                id = 1L, songId = 1L, songTitleSnapshot = "Side A", artistSnapshot = "Miles",
                albumSnapshot = "Blue Dawn", genreSnapshot = "", sessionStart = day1Start,
                sessionEnd = day1Start + 180_000L, actualListenedMs = 180_000L,
                completionStatus = ListeningSessionEntity.STATUS_COMPLETED,
                endReason = ListeningSessionEntity.REASON_NATURAL_END,
                sourceType = ListeningSessionEntity.SOURCE_ALBUM,
                isQualifiedPlay = true, durationAtPlaybackMs = 200_000L,
                seekCount = 2, totalSeekDistanceMs = 30_000L, isBackgroundPlayback = true,
                localDayKey = "2024-12-01", utcOffsetMinutes = 0
            ),
            ListeningSessionEntity(
                id = 2L, songId = 2L, songTitleSnapshot = "Side B", artistSnapshot = "Miles",
                albumSnapshot = "Blue Dawn", genreSnapshot = "", sessionStart = day1Start + 240_000L,
                sessionEnd = day1Start + 440_000L, actualListenedMs = 200_000L,
                completionStatus = ListeningSessionEntity.STATUS_COMPLETED,
                endReason = ListeningSessionEntity.REASON_NATURAL_END,
                sourceType = ListeningSessionEntity.SOURCE_ALBUM,
                isQualifiedPlay = true, durationAtPlaybackMs = 200_000L,
                seekCount = 0, isBackgroundPlayback = false,
                localDayKey = "2024-12-01", utcOffsetMinutes = 0
            ),
            ListeningSessionEntity(
                id = 3L, songId = 3L, songTitleSnapshot = "Untagged Instrumental", artistSnapshot = "Miles",
                albumSnapshot = "Blue Dawn", genreSnapshot = "", sessionStart = day1Start + 500_000L,
                sessionEnd = day1Start + 540_000L, actualListenedMs = 40_000L,
                completionStatus = ListeningSessionEntity.STATUS_SKIPPED,
                endReason = ListeningSessionEntity.REASON_SKIPPED_NEXT,
                sourceType = ListeningSessionEntity.SOURCE_ALBUM,
                isQualifiedPlay = false, durationAtPlaybackMs = 200_000L,
                seekCount = 1, totalSeekDistanceMs = 15_000L, isBackgroundPlayback = false,
                localDayKey = "2024-12-01", utcOffsetMinutes = 0
            ),
            // 35 days later (dormant revival >= 30d + same track Side A)
            ListeningSessionEntity(
                id = 4L, songId = 1L, songTitleSnapshot = "Side A", artistSnapshot = "Miles",
                albumSnapshot = "Blue Dawn", genreSnapshot = "", sessionStart = day1Start + 35L * dayMs,
                sessionEnd = day1Start + 35L * dayMs + 200_000L, actualListenedMs = 200_000L,
                completionStatus = ListeningSessionEntity.STATUS_COMPLETED,
                endReason = ListeningSessionEntity.REASON_NATURAL_END,
                sourceType = ListeningSessionEntity.SOURCE_LIBRARY,
                isQualifiedPlay = true, durationAtPlaybackMs = 200_000L,
                localDayKey = "2025-01-05", utcOffsetMinutes = 0
            )
        )

        val report = DeepListeningIntelligenceEngine.buildDeepReport(
            windowSessions = sessions,
            allSessions = sessions,
            songsById = songsById,
            nowMs = day1Start + 36L * dayMs,
            timeZone = utc
        )

        // Behaviour assertions
        assertEquals(4, report.behaviour.totalSessions)
        assertEquals(3, report.behaviour.qualifiedPlays)
        assertEquals(1, report.behaviour.manualSkipCount)
        assertEquals(3, report.behaviour.naturalEndCount)
        assertEquals(3, report.behaviour.totalSeekCount)
        assertEquals(15_000L, report.behaviour.avgSeekDistanceMs) // (30k+15k)/3
        assertEquals(25.0, report.behaviour.backgroundPercent, 0.1)
        assertEquals(35, report.behaviour.longestRevisitGapTrack?.gapDays)

        // Routine assertions: 3-track sitting streak on day1
        assertEquals(3, report.routine.longestContinuousStreakTracks)
        assertEquals(420_000L, report.routine.longestContinuousStreakMs)
        assertTrue(report.routine.weekendPercent > 99.0)

        // Genre & Discovery assertions: Shannon diversity, multi-genre co-occurrence, explicit unassigned, 35-day revival
        assertTrue(report.genreTag.shannonDiversityPercent > 0.0)
        assertTrue(report.genreTag.unassignedGenreMs == 40_000L)
        assertEquals("Jazz", report.genreTag.coOccurringPairs.firstOrNull()?.genreA)
        assertEquals("Soul", report.genreTag.coOccurringPairs.firstOrNull()?.genreB)
        assertEquals("#night", report.genreTag.hashtagPerformance.firstOrNull()?.tagName)
        assertEquals(35, report.discovery.longestDormantRevival?.dormantGapDays)
        assertNotNull(report.discovery.longestDormantRevival)

        // Album & Artist intelligence
        val albumProf = DeepListeningIntelligenceEngine.computeAlbumProfile("Blue Dawn", sessions, songsById, utc)!!
        assertEquals(3, albumProf.totalTracksInAlbum)
        assertEquals(3, albumProf.exploredTrackCount)
        assertEquals(1, albumProf.fullAlbumSequentialRuns)
        assertEquals(35, albumProf.longestGapDays)

        val artistProf = DeepListeningIntelligenceEngine.computeArtistProfile("Miles", sessions, songsById, utc)!!
        assertEquals(100.0, artistProf.loyaltyScorePercent, 0.1)
        assertEquals(listOf("Jazz", "Soul"), artistProf.associatedGenres)
        assertEquals(listOf("#night"), artistProf.associatedTags)
    }
}
