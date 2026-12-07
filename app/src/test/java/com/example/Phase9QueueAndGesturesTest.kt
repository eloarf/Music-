package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.database.AppDatabase
import com.example.data.database.entity.ListeningSessionEntity
import com.example.data.database.entity.PlaylistEntity
import com.example.data.database.entity.PlaylistSongEntity
import com.example.data.database.entity.SongEntity
import com.example.data.repository.SettingsRepository
import com.example.playback.PlaybackController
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

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class Phase9QueueAndGesturesTest {

    private lateinit var context: Context
    private lateinit var db: AppDatabase
    private lateinit var settingsRepository: SettingsRepository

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

    private fun seedSong(title: String, suffix: String): Long = runBlocking {
        db.songDao().insertSong(
            SongEntity(
                audioUri = "content://media/audio/$suffix",
                fileName = "$suffix.mp3",
                title = title,
                artist = "Artist $suffix",
                albumArtist = "Artist $suffix",
                album = "Album $suffix",
                trackNumber = 1,
                durationMs = 180_000L,
                year = 2025,
                fileSizeBytes = 4_000_000L,
                dateAdded = 1000L,
                lastModified = 1000L,
                audioFormat = "MP3"
            )
        )
    }

    @Test
    fun `play next insert and undo token removal respects duplicates and active track`() {
        // Queue starts with [10, 20, 30, 10], active track at index 0 (songId=10)
        val queue = mutableListOf(10L, 20L, 30L, 10L)
        val currentIdx = 0

        // Swipe-left "Play Next" inserts songId 10 again right after active index 0 -> index 1
        val insertIdx = PlaybackController.QueueOperations.computePlayNextInsertIndex(currentIdx, queue.size)
        assertEquals(1, insertIdx)
        queue.add(insertIdx, 10L)
        assertEquals(listOf(10L, 10L, 20L, 30L, 10L), queue)

        // Undo using exact token index removes index 1 ONLY, preserving active index 0 and tail index 4
        val resolvedUndoIdx = PlaybackController.QueueOperations.resolveUndoRemovalIndex(
            songIds = queue,
            currentIndex = currentIdx,
            tokenIndex = insertIdx,
            expectedSongId = 10L
        )
        assertEquals(1, resolvedUndoIdx)
        queue.removeAt(resolvedUndoIdx!!)
        assertEquals(listOf(10L, 20L, 30L, 10L), queue)

        // Never allow undoing the currently playing index even if token matches currentIdx
        val guardCurrent = PlaybackController.QueueOperations.resolveUndoRemovalIndex(
            songIds = listOf(10L),
            currentIndex = 0,
            tokenIndex = 0,
            expectedSongId = 10L
        )
        assertNull(guardCurrent)
    }

    @Test
    fun `queue move and clear upcoming slice behave safely`() {
        val queue = mutableListOf(1L, 2L, 3L, 4L, 5L)

        assertTrue(PlaybackController.QueueOperations.moveItem(queue, 3, 1))
        assertEquals(listOf(1L, 4L, 2L, 3L, 5L), queue)

        assertFalse(PlaybackController.QueueOperations.moveItem(queue, -1, 2))
        assertFalse(PlaybackController.QueueOperations.moveItem(queue, 2, 2))

        // Current index is 1 -> upcoming items [2, 3, 4] should clear cleanly
        val clearedRange = PlaybackController.QueueOperations.clearUpcoming(queue, currentIndex = 1)
        assertNotNull(clearedRange)
        assertEquals(2..4, clearedRange)
        assertEquals(listOf(1L, 4L), queue)

        // Nothing left after index 1
        assertNull(PlaybackController.QueueOperations.clearUpcoming(queue, currentIndex = 1))
    }

    @Test
    fun `manual playlist reorder persists exact track order in Room`() = runBlocking {
        val s1 = seedSong("Track One", "p9_1")
        val s2 = seedSong("Track Two", "p9_2")
        val s3 = seedSong("Track Three", "p9_3")

        val plId = db.playlistDao().insertPlaylist(PlaylistEntity(name = "Custom Mix", description = ""))
        db.playlistDao().insertPlaylistSong(PlaylistSongEntity(playlistId = plId, songId = s1, position = 0, dateAdded = 1L))
        db.playlistDao().insertPlaylistSong(PlaylistSongEntity(playlistId = plId, songId = s2, position = 1, dateAdded = 2L))
        db.playlistDao().insertPlaylistSong(PlaylistSongEntity(playlistId = plId, songId = s3, position = 2, dateAdded = 3L))

        db.playlistDao().reorderPlaylist(plId, listOf(s3, s1, s2))

        val reordered = db.playlistDao().observeSongsInPlaylist(plId).first()
        assertEquals(listOf(s3, s1, s2), reordered.map { it.id })
    }

    @Test
    fun `song listening history query returns newest first with playlist attribution`() = runBlocking {
        val songId = seedSong("History Track", "p9_hist")
        val plId = db.playlistDao().insertPlaylist(PlaylistEntity(name = "Morning Run", description = ""))

        db.listeningDao().insertSession(
            ListeningSessionEntity(
                songId = songId,
                songTitleSnapshot = "History Track",
                artistSnapshot = "Artist p9_hist",
                albumSnapshot = "Album p9_hist",
                genreSnapshot = "",
                sessionStart = 1_700_000_000_000L,
                sessionEnd = 1_700_000_120_000L,
                actualListenedMs = 120_000L,
                completionStatus = ListeningSessionEntity.STATUS_PARTIAL,
                playbackSource = "LIBRARY",
                sourceType = ListeningSessionEntity.SOURCE_LIBRARY,
                sourcePlaylistId = null,
                isQualifiedPlay = true,
                localDayKey = "2023-11-14"
            )
        )
        db.listeningDao().insertSession(
            ListeningSessionEntity(
                songId = songId,
                songTitleSnapshot = "History Track",
                artistSnapshot = "Artist p9_hist",
                albumSnapshot = "Album p9_hist",
                genreSnapshot = "",
                sessionStart = 1_700_100_000_000L,
                sessionEnd = 1_700_100_180_000L,
                actualListenedMs = 180_000L,
                completionStatus = ListeningSessionEntity.STATUS_COMPLETED,
                playbackSource = "PLAYLIST:Morning Run",
                sourceType = ListeningSessionEntity.SOURCE_PLAYLIST,
                sourcePlaylistId = plId,
                isQualifiedPlay = true,
                isReplayed = true,
                localDayKey = "2023-11-15"
            )
        )

        val history = db.listeningDao().getSessionsForSongOnce(songId)
        assertEquals(2, history.size)
        assertEquals(1_700_100_000_000L, history[0].sessionStart)
        assertEquals(ListeningSessionEntity.SOURCE_PLAYLIST, history[0].sourceType)
        assertEquals(plId, history[0].sourcePlaylistId)
        assertTrue(history[0].isReplayed)
        assertEquals(ListeningSessionEntity.SOURCE_LIBRARY, history[1].sourceType)

        // Gesture hint persistence check
        settingsRepository.updateSettings { it.copy(hasSeenQueueGestureHint = false) }
        assertFalse(settingsRepository.getSettingsOnce().hasSeenQueueGestureHint)
        settingsRepository.updateSettings { it.copy(hasSeenQueueGestureHint = true) }
        assertTrue(settingsRepository.getSettingsOnce().hasSeenQueueGestureHint)
    }
}
