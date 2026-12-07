package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.analytics.AnalyticsTimeUtils
import com.example.analytics.LegacyHistoryRepairEngine
import com.example.analytics.ListeningSessionTracker
import com.example.backup.BackupManager
import com.example.backup.PersonalMusicBackup
import com.example.data.database.AppDatabase
import com.example.data.database.entity.DailyListeningSummaryEntity
import com.example.data.database.entity.ListeningSessionEntity
import com.example.data.database.entity.SongEntity
import com.example.data.model.Song
import com.example.data.model.toDomain
import com.example.data.repository.AnalyticsRepository
import com.example.data.repository.SettingsRepository
import kotlinx.coroutines.runBlocking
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
import java.io.File
import java.util.TimeZone

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class WorkstreamASeekAndRepairTest {

    private lateinit var context: Context
    private lateinit var db: AppDatabase
    private lateinit var settingsRepository: SettingsRepository
    private lateinit var analyticsRepository: AnalyticsRepository
    private lateinit var backupManager: BackupManager

    private var fakeWallMs = 1_710_000_000_000L
    private var fakeElapsedMs = 5_000L

    private val json = Json { ignoreUnknownKeys = true }

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        settingsRepository = SettingsRepository(context)
        runBlocking {
            settingsRepository.updateSettings {
                it.copy(
                    trackListeningHistory = true,
                    qualifiedPlayMinSeconds = 30
                )
            }
        }
        analyticsRepository = AnalyticsRepository(db.listeningDao(), db.songDao(), db.genreDao())
        backupManager = BackupManager(context, db, settingsRepository)
        File(context.filesDir, "safety_backups").deleteRecursively()
    }

    @After
    fun teardown() {
        db.close()
        File(context.filesDir, "safety_backups").deleteRecursively()
    }

    private fun seedSong(
        title: String = "Let It Happen",
        artist: String = "Tame Impala",
        durationMs: Long = 200_000L,
        uriSuffix: String = title.lowercase().replace(" ", "_")
    ): Song = runBlocking {
        val id = db.songDao().insertSong(
            SongEntity(
                audioUri = "content://media/external/audio/$uriSuffix",
                fileName = "$uriSuffix.mp3",
                title = title,
                artist = artist,
                albumArtist = artist,
                album = "Currents",
                trackNumber = 1,
                durationMs = durationMs,
                year = 2015,
                fileSizeBytes = 12_000_000L,
                dateAdded = 1_000L,
                lastModified = 1_000L,
                audioFormat = "MP3"
            )
        )
        db.songDao().getSongById(id)!!.toDomain()
    }

    private fun newTracker(): ListeningSessionTracker = ListeningSessionTracker(
        analyticsRepository = analyticsRepository,
        settingsRepository = settingsRepository,
        wallClockMs = { fakeWallMs },
        elapsedClockMs = { fakeElapsedMs },
        checkpointIntervalMs = 60_000L,
        timeZoneProvider = { TimeZone.getTimeZone("UTC") }
    )

    private fun advanceClocks(deltaMs: Long) {
        fakeWallMs += deltaMs
        fakeElapsedMs += deltaMs
    }

    @Test
    fun `1 - listen 40s seek back and finish rest of track records 1 session without splitting`() = runBlocking {
        val song = seedSong(durationMs = 200_000L)
        val tracker = newTracker()

        tracker.onTrackSelected(song, source = "LIBRARY", isPlayingNow = true)
        advanceClocks(40_000L)

        // User scrubs backward from 40s to 10s
        tracker.onSeekWithinTrack(deltaMs = -30_000L, targetPositionMs = 10_000L, isPlayingNow = true)
        assertEquals(song.id, tracker.activeSongId())
        assertTrue(db.listeningDao().getAllSessionsOnce().isEmpty())

        // User listens to the remaining 160s and track ends naturally
        advanceClocks(160_000L)
        tracker.onTrackEnded()?.join()
        tracker.awaitPendingPersistence()

        val sessions = db.listeningDao().getAllSessionsOnce()
        assertEquals(1, sessions.size)
        val s = sessions.single()
        assertEquals(ListeningSessionEntity.REASON_NATURAL_END, s.endReason)
        assertEquals(ListeningSessionEntity.STATUS_COMPLETED, s.completionStatus)
        assertTrue(s.isQualifiedPlay)
        assertFalse(s.isReplayed)
        assertEquals(200_000L, s.actualListenedMs)
        assertEquals(1, s.seekCount)
        assertEquals(30_000L, s.totalSeekDistanceMs)
    }

    @Test
    fun `2 - listen 12s seek forward past intro and finish track records 1 COMPLETED session not SKIPPED`() = runBlocking {
        val song = seedSong(durationMs = 200_000L)
        val tracker = newTracker()

        tracker.onTrackSelected(song, source = "LIBRARY", isPlayingNow = true)
        advanceClocks(12_000L)

        // Seek forward past 38s intro to 50s
        tracker.onSeekWithinTrack(deltaMs = 38_000L, targetPositionMs = 50_000L, isPlayingNow = true)
        advanceClocks(150_000L)
        tracker.onTrackEnded()?.join()
        tracker.awaitPendingPersistence()

        val sessions = db.listeningDao().getAllSessionsOnce()
        assertEquals(1, sessions.size)
        val s = sessions.single()
        assertEquals(ListeningSessionEntity.REASON_NATURAL_END, s.endReason)
        assertEquals(ListeningSessionEntity.STATUS_COMPLETED, s.completionStatus)
        assertTrue(s.isQualifiedPlay)
        assertEquals(162_000L, s.actualListenedMs)
        assertEquals(1, s.seekCount)
        assertEquals(38_000L, s.totalSeekDistanceMs)
    }

    @Test
    fun `3 - back-scrubbing multiple times while listening 50pct plus 50pct produces 1 COMPLETED session`() = runBlocking {
        val song = seedSong(durationMs = 200_000L)
        val tracker = newTracker()

        tracker.onTrackSelected(song, source = "PLAYLIST:Chill", isPlayingNow = true)
        // First 50% (100s) with multiple backward scrubs
        advanceClocks(50_000L)
        tracker.onSeekWithinTrack(deltaMs = -20_000L, targetPositionMs = 30_000L, isPlayingNow = true)
        advanceClocks(50_000L)
        // Scrub back near start (0s <= 5s), still under 80% threshold (100s < 160s), so NO split!
        tracker.onSeekWithinTrack(deltaMs = -80_000L, targetPositionMs = 0L, isPlayingNow = true)

        // Listen another 100s -> accumulated 200s (100%) -> natural end
        advanceClocks(100_000L)
        tracker.onTrackEnded()?.join()
        tracker.awaitPendingPersistence()

        val sessions = db.listeningDao().getAllSessionsOnce()
        assertEquals(1, sessions.size)
        val s = sessions.single()
        assertEquals(ListeningSessionEntity.STATUS_COMPLETED, s.completionStatus)
        assertEquals(ListeningSessionEntity.REASON_NATURAL_END, s.endReason)
        assertEquals(200_000L, s.actualListenedMs)
        assertEquals(2, s.seekCount)
        assertEquals(100_000L, s.totalSeekDistanceMs)
    }

    @Test
    fun `4 - restart to start after reaching 80pct or track completion starts a 2nd replay session`() = runBlocking {
        val song = seedSong(durationMs = 200_000L)
        val tracker = newTracker()

        // Case A: Reaches 85% (170s >= 160s), then seeks back to start (<= 5s) -> starts 2nd session
        tracker.onTrackSelected(song, source = "LIBRARY", isPlayingNow = true)
        advanceClocks(170_000L)
        tracker.onSeekWithinTrack(deltaMs = -170_000L, targetPositionMs = 0L, isPlayingNow = true)
        tracker.awaitPendingPersistence()

        advanceClocks(60_000L)
        tracker.onTrackEnded()?.join()
        tracker.awaitPendingPersistence()

        // Case B: Track already ended (activeSong == null), user restarts from start
        advanceClocks(5_000L)
        tracker.onExplicitTrackRestart(isPlayingNow = true, song = song, source = "LIBRARY", currentPositionMs = 0L)
        advanceClocks(45_000L)
        tracker.onStopPlayback()?.join()
        tracker.awaitPendingPersistence()

        val sessions = db.listeningDao().getAllSessionsOnce().sortedBy { it.sessionStart }
        assertEquals(3, sessions.size)

        assertEquals(ListeningSessionEntity.STATUS_COMPLETED, sessions[0].completionStatus)
        assertEquals(ListeningSessionEntity.REASON_NATURAL_END, sessions[0].endReason)
        assertFalse(sessions[0].isReplayed)
        assertEquals(170_000L, sessions[0].actualListenedMs)

        assertTrue(sessions[1].isReplayed)
        assertEquals(ListeningSessionEntity.REASON_NATURAL_END, sessions[1].endReason)
        assertEquals(60_000L, sessions[1].actualListenedMs)

        assertTrue(sessions[2].isReplayed)
        assertEquals(ListeningSessionEntity.REASON_STOPPED, sessions[2].endReason)
        assertEquals(45_000L, sessions[2].actualListenedMs)
    }

    @Test
    fun `5 - explicit restart via skipPrevious after 4s or queue jump on current index does not split uncompleted track`() = runBlocking {
        val song = seedSong(durationMs = 200_000L)
        val tracker = newTracker()

        tracker.onTrackSelected(song, source = "QUEUE", isPlayingNow = true)
        advanceClocks(30_000L)
        // Simulates skipPrevious() when currentPosition > 4000ms
        tracker.onExplicitTrackRestart(isPlayingNow = true, currentPositionMs = 30_000L)
        advanceClocks(25_000L)
        // Simulates jumpToQueueIndex(currentIndex)
        tracker.onExplicitTrackRestart(isPlayingNow = true, currentPositionMs = 25_000L)
        advanceClocks(120_000L)
        tracker.onTrackEnded()?.join()
        tracker.awaitPendingPersistence()

        val sessions = db.listeningDao().getAllSessionsOnce()
        assertEquals(1, sessions.size)
        assertEquals(175_000L, sessions.single().actualListenedMs)
        assertEquals(2, sessions.single().seekCount)
        assertEquals(55_000L, sessions.single().totalSeekDistanceMs)
        assertEquals(ListeningSessionEntity.STATUS_COMPLETED, sessions.single().completionStatus)
    }

    @Test
    fun `6 - checkpoint recovery during active seeked session restores 1 session total`() = runBlocking {
        val song = seedSong(durationMs = 220_000L)
        val tracker = newTracker()

        tracker.onTrackSelected(song, source = "LIBRARY", isPlayingNow = true)
        advanceClocks(25_000L)
        tracker.onSeekWithinTrack(deltaMs = -15_000L, targetPositionMs = 10_000L, isPlayingNow = true)
        advanceClocks(30_000L)
        tracker.persistCheckpointNow()?.join()
        tracker.awaitPendingPersistence()

        val cp = db.listeningDao().getActiveCheckpoint()
        assertNotNull(cp)
        assertEquals(55_000L, cp!!.accumulatedPlayMs)
        assertEquals(1, cp.seekCount)
        assertEquals(15_000L, cp.totalSeekDistanceMs)

        // Simulate crash recovery on fresh tracker instance
        val recoveredTracker = newTracker()
        assertTrue(recoveredTracker.recoverPendingCheckpointNow())
        assertNull(db.listeningDao().getActiveCheckpoint())

        val sessions = db.listeningDao().getAllSessionsOnce()
        assertEquals(1, sessions.size)
        val s = sessions.single()
        assertEquals(55_000L, s.actualListenedMs)
        assertEquals(1, s.seekCount)
        assertEquals(15_000L, s.totalSeekDistanceMs)
        assertEquals(ListeningSessionEntity.REASON_INTERRUPTED, s.endReason)
        assertEquals(ListeningSessionEntity.STATUS_PARTIAL, s.completionStatus)
    }

    @Test
    fun `7 - legacy repair merges 3 split sessions creates verified backup updates daily summary`() = runBlocking {
        val song = seedSong(durationMs = 200_000L, title = "Broken Split Song")
        val dayMs = 1_710_000_000_000L
        val dayKey = AnalyticsTimeUtils.formatLocalDayKey(dayMs, 0)

        db.listeningDao().insertSession(
            ListeningSessionEntity(
                songId = song.id,
                songTitleSnapshot = song.title,
                artistSnapshot = song.artist,
                albumSnapshot = song.album,
                genreSnapshot = "",
                sessionStart = dayMs,
                sessionEnd = dayMs + 25_000L,
                actualListenedMs = 25_000L,
                completionStatus = ListeningSessionEntity.STATUS_SKIPPED,
                endReason = ListeningSessionEntity.REASON_SEEK_AWAY,
                localDayKey = dayKey,
                utcOffsetMinutes = 0,
                isQualifiedPlay = false,
                durationAtPlaybackMs = 200_000L,
                seekCount = 1,
                totalSeekDistanceMs = 12_000L,
                isReplayed = false,
                isBackgroundPlayback = false
            )
        )
        db.listeningDao().insertSession(
            ListeningSessionEntity(
                songId = song.id,
                songTitleSnapshot = song.title,
                artistSnapshot = song.artist,
                albumSnapshot = song.album,
                genreSnapshot = "",
                sessionStart = dayMs + 25_200L,
                sessionEnd = dayMs + 45_200L,
                actualListenedMs = 20_000L,
                completionStatus = ListeningSessionEntity.STATUS_SKIPPED,
                endReason = ListeningSessionEntity.REASON_SEEK_AWAY,
                localDayKey = dayKey,
                utcOffsetMinutes = 0,
                isQualifiedPlay = false,
                durationAtPlaybackMs = 200_000L,
                seekCount = 2,
                totalSeekDistanceMs = 28_000L,
                isReplayed = true,
                isBackgroundPlayback = true
            )
        )
        db.listeningDao().insertSession(
            ListeningSessionEntity(
                songId = song.id,
                songTitleSnapshot = song.title,
                artistSnapshot = song.artist,
                albumSnapshot = song.album,
                genreSnapshot = "",
                sessionStart = dayMs + 46_000L,
                sessionEnd = dayMs + 166_000L,
                actualListenedMs = 120_000L,
                completionStatus = ListeningSessionEntity.STATUS_PARTIAL,
                endReason = ListeningSessionEntity.REASON_NATURAL_END,
                localDayKey = dayKey,
                utcOffsetMinutes = 0,
                isQualifiedPlay = true,
                durationAtPlaybackMs = 200_000L,
                seekCount = 1,
                totalSeekDistanceMs = 10_000L,
                isReplayed = true,
                isBackgroundPlayback = false
            )
        )

        // Seed stale summary before repair
        db.listeningDao().upsertDailySummary(
            DailyListeningSummaryEntity(
                date = "1999-01-01",
                totalListenedMs = 999L,
                qualifiedPlayCount = 9,
                uniqueSongsCount = 1,
                uniqueArtistsCount = 1
            )
        )

        val preview = analyticsRepository.previewLegacySeekSplitRepair(qualifiedPlayMinSeconds = 30)
        assertEquals(1, preview.splitChainsFound)
        assertEquals(2, preview.sessionsToDeleteCount)
        assertEquals(3, preview.totalSessionsBefore)
        assertEquals(1, preview.totalSessionsAfter)

        val result = analyticsRepository.repairLegacySeekSplitHistory(
            qualifiedPlayMinSeconds = 30,
            createSafetyBackup = { backupManager.createPreRepairSafetyBackup() }
        )
        assertEquals(1, result.chainsMerged)
        assertEquals(2, result.sessionsDeleted)
        assertEquals(3, result.totalSessionsBefore)
        assertEquals(1, result.totalSessionsAfter)
        assertNotNull(result.backupFilePath)

        val backupFile = File(result.backupFilePath!!)
        assertTrue(backupFile.exists())
        assertTrue(backupFile.length() > 0L)
        val decodedBackup = json.decodeFromString<PersonalMusicBackup>(backupFile.readText())
        // Backup captured BEFORE repair must contain all 3 original split rows
        assertEquals(3, decodedBackup.listeningSessions.size)

        val repairedSessions = db.listeningDao().getAllSessionsOnce()
        assertEquals(1, repairedSessions.size)
        val merged = repairedSessions.single()
        assertEquals(dayMs, merged.sessionStart)
        assertEquals(dayMs + 166_000L, merged.sessionEnd)
        assertEquals(165_000L, merged.actualListenedMs)
        assertEquals(4, merged.seekCount)
        assertEquals(50_000L, merged.totalSeekDistanceMs)
        assertEquals(ListeningSessionEntity.REASON_NATURAL_END, merged.endReason)
        assertEquals(ListeningSessionEntity.STATUS_COMPLETED, merged.completionStatus)
        assertTrue(merged.isQualifiedPlay)
        assertFalse(merged.isReplayed)
        assertTrue(merged.isBackgroundPlayback)

        // Daily summary recomputed cleanly & stale summary cleared
        val summaries = db.listeningDao().getAllDailySummariesOnce()
        assertEquals(1, summaries.size)
        assertEquals(dayKey, summaries.single().date)
        assertEquals(165_000L, summaries.single().totalListenedMs)
        assertEquals(1, summaries.single().qualifiedPlayCount)
    }

    @Test
    fun `7b - backup failure aborts legacy repair without mutating database`() = runBlocking {
        val song = seedSong(durationMs = 200_000L)
        val dayMs = 1_710_000_000_000L

        db.listeningDao().insertSession(
            ListeningSessionEntity(
                songId = song.id,
                songTitleSnapshot = song.title,
                artistSnapshot = song.artist,
                albumSnapshot = song.album,
                genreSnapshot = "",
                sessionStart = dayMs,
                sessionEnd = dayMs + 20_000L,
                actualListenedMs = 20_000L,
                completionStatus = ListeningSessionEntity.STATUS_SKIPPED,
                endReason = ListeningSessionEntity.REASON_SEEK_AWAY,
                isReplayed = false
            )
        )
        db.listeningDao().insertSession(
            ListeningSessionEntity(
                songId = song.id,
                songTitleSnapshot = song.title,
                artistSnapshot = song.artist,
                albumSnapshot = song.album,
                genreSnapshot = "",
                sessionStart = dayMs + 20_100L,
                sessionEnd = dayMs + 80_100L,
                actualListenedMs = 60_000L,
                completionStatus = ListeningSessionEntity.STATUS_PARTIAL,
                endReason = ListeningSessionEntity.REASON_NATURAL_END,
                isReplayed = true
            )
        )

        val failed = runCatching {
            analyticsRepository.repairLegacySeekSplitHistory(qualifiedPlayMinSeconds = 30) {
                throw IllegalStateException("Simulated disk full error")
            }
        }.isFailure
        assertTrue(failed)
        assertEquals(2, db.listeningDao().getAllSessionsOnce().size)
    }

    @Test
    fun `8 - running repair a second time is idempotent`() = runBlocking {
        val song = seedSong(durationMs = 180_000L)
        val base = 1_710_000_000_000L
        db.listeningDao().insertSession(
            ListeningSessionEntity(
                songId = song.id,
                songTitleSnapshot = song.title,
                artistSnapshot = song.artist,
                albumSnapshot = song.album,
                genreSnapshot = "",
                sessionStart = base,
                sessionEnd = base + 30_000L,
                actualListenedMs = 30_000L,
                completionStatus = ListeningSessionEntity.STATUS_PARTIAL,
                endReason = ListeningSessionEntity.REASON_SEEK_AWAY,
                isReplayed = false
            )
        )
        db.listeningDao().insertSession(
            ListeningSessionEntity(
                songId = song.id,
                songTitleSnapshot = song.title,
                artistSnapshot = song.artist,
                albumSnapshot = song.album,
                genreSnapshot = "",
                sessionStart = base + 30_500L,
                sessionEnd = base + 120_500L,
                actualListenedMs = 90_000L,
                completionStatus = ListeningSessionEntity.STATUS_PARTIAL,
                endReason = ListeningSessionEntity.REASON_NATURAL_END,
                isReplayed = true
            )
        )

        val first = analyticsRepository.repairLegacySeekSplitHistory(30) {
            backupManager.createPreRepairSafetyBackup()
        }
        assertEquals(1, first.chainsMerged)
        assertEquals(1, db.listeningDao().getAllSessionsOnce().size)

        val second = analyticsRepository.repairLegacySeekSplitHistory(30) {
            backupManager.createPreRepairSafetyBackup()
        }
        assertEquals(0, second.chainsMerged)
        assertEquals(0, second.sessionsDeleted)
        assertEquals(1, second.totalSessionsBefore)
        assertEquals(1, second.totalSessionsAfter)
        assertNull(second.backupFilePath)
        assertEquals(1, db.listeningDao().getAllSessionsOnce().size)
    }

    @Test
    fun `9 - non-matching neighbors remain untouched by legacy repair`() = runBlocking {
        val song1 = seedSong(title = "Track One", uriSuffix = "t1", durationMs = 200_000L)
        val song2 = seedSong(title = "Track Two", uriSuffix = "t2", durationMs = 200_000L)
        val base = 1_710_000_000_000L

        val rows = listOf(
            // Pair A: SEEK_AWAY followed by different song -> must NOT merge
            ListeningSessionEntity(
                id = 1,
                songId = song1.id,
                songTitleSnapshot = song1.title,
                artistSnapshot = song1.artist,
                albumSnapshot = song1.album,
                genreSnapshot = "",
                sessionStart = base,
                sessionEnd = base + 20_000L,
                actualListenedMs = 20_000L,
                completionStatus = ListeningSessionEntity.STATUS_SKIPPED,
                endReason = ListeningSessionEntity.REASON_SEEK_AWAY,
                isReplayed = false
            ),
            ListeningSessionEntity(
                id = 2,
                songId = song2.id,
                songTitleSnapshot = song2.title,
                artistSnapshot = song2.artist,
                albumSnapshot = song2.album,
                genreSnapshot = "",
                sessionStart = base + 20_100L,
                sessionEnd = base + 50_100L,
                actualListenedMs = 30_000L,
                completionStatus = ListeningSessionEntity.STATUS_PARTIAL,
                endReason = ListeningSessionEntity.REASON_SEEK_AWAY,
                isReplayed = true
            ),
            // Pair B: same song2, gap > 2000ms (5000ms) -> must NOT merge
            ListeningSessionEntity(
                id = 3,
                songId = song2.id,
                songTitleSnapshot = song2.title,
                artistSnapshot = song2.artist,
                albumSnapshot = song2.album,
                genreSnapshot = "",
                sessionStart = base + 55_100L,
                sessionEnd = base + 75_100L,
                actualListenedMs = 20_000L,
                completionStatus = ListeningSessionEntity.STATUS_SKIPPED,
                endReason = ListeningSessionEntity.REASON_SEEK_AWAY,
                isReplayed = true
            ),
            // Pair C: same song2, gap <= 2000ms, but next.isReplayed == false -> must NOT merge
            ListeningSessionEntity(
                id = 4,
                songId = song2.id,
                songTitleSnapshot = song2.title,
                artistSnapshot = song2.artist,
                albumSnapshot = song2.album,
                genreSnapshot = "",
                sessionStart = base + 75_500L,
                sessionEnd = base + 100_500L,
                actualListenedMs = 25_000L,
                completionStatus = ListeningSessionEntity.STATUS_SKIPPED,
                endReason = ListeningSessionEntity.REASON_INTERRUPTED,
                isReplayed = false
            ),
            // Pair D: same song2, prev.endReason == INTERRUPTED (not SEEK_AWAY), next.isReplayed == true -> must NOT merge
            ListeningSessionEntity(
                id = 5,
                songId = song2.id,
                songTitleSnapshot = song2.title,
                artistSnapshot = song2.artist,
                albumSnapshot = song2.album,
                genreSnapshot = "",
                sessionStart = base + 101_000L,
                sessionEnd = base + 151_000L,
                actualListenedMs = 50_000L,
                completionStatus = ListeningSessionEntity.STATUS_PARTIAL,
                endReason = ListeningSessionEntity.REASON_NATURAL_END,
                isReplayed = true
            )
        )

        val plan = LegacyHistoryRepairEngine.planRepair(rows, mapOf(song1.id to 200_000L, song2.id to 200_000L))
        assertEquals(0, plan.preview.splitChainsFound)
        assertEquals(0, plan.preview.sessionsToDeleteCount)
        assertEquals(5, plan.preview.totalSessionsBefore)
        assertEquals(5, plan.preview.totalSessionsAfter)
        assertTrue(plan.updatedHeads.isEmpty())
        assertTrue(plan.deleteIds.isEmpty())
    }
}
