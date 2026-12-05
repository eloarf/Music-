package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.analytics.WrappedPeriod
import com.example.analytics.WrappedReportGenerator
import com.example.data.database.AppDatabase
import com.example.data.database.entity.ListeningSessionEntity
import com.example.data.database.entity.SongEntity
import com.example.data.repository.AnalyticsRepository
import com.example.data.repository.MusicRepository
import com.example.data.repository.PlaylistRepository
import com.example.data.repository.TagRepository
import com.example.themes.ThemeFamily
import com.example.themes.ThemePresets
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ExampleRobolectricTest {

    private lateinit var db: AppDatabase

    @Before
    fun setup() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun teardown() {
        db.close()
    }

    @Test
    fun `read string from context`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        assertEquals("Personal Music", appName)
    }

    @Test
    fun `theme presets cover all four design families`() {
        ThemeFamily.entries.forEach { family ->
            val presets = ThemePresets.byFamily(family)
            assertTrue("Expected presets for $family", presets.size >= 3)
        }
    }

    @Test
    fun `smart hashtag playlist matches tagged songs and deleting song preserves history`() = runBlocking {
        val songDao = db.songDao()
        val tagRepo = TagRepository(db.tagDao())
        val playlistRepo = PlaylistRepository(db.playlistDao(), songDao)
        val analyticsRepo = AnalyticsRepository(db.listeningDao(), songDao)
        val musicRepo = MusicRepository(songDao)

        val songId = songDao.insertSong(
            SongEntity(
                audioUri = "content://media/external/audio/media/42",
                fileName = "midnight_drive.flac",
                title = "Midnight Drive",
                artist = "Synth Lab",
                albumArtist = "Synth Lab",
                album = "Neon Tape",
                trackNumber = 1,
                durationMs = 210_000L,
                genre = "Electronic",
                year = 2024,
                fileSizeBytes = 24_000_000L,
                dateAdded = 1000L,
                lastModified = 1000L,
                audioFormat = "FLAC"
            )
        )

        tagRepo.toggleTagForSong(songId, "nightdrive")
        val smartId = playlistRepo.createSmartPlaylist(
            name = "Late Night",
            description = "Smart tag mix",
            tags = listOf("nightdrive"),
            matchAll = true
        )

        val matched = playlistRepo.observeSongsForPlaylist(smartId).first()
        assertEquals(1, matched.size)
        assertEquals("Midnight Drive", matched.first().title)

        analyticsRepo.recordSession(
            ListeningSessionEntity(
                songId = songId,
                songTitleSnapshot = "Midnight Drive",
                artistSnapshot = "Synth Lab",
                albumSnapshot = "Neon Tape",
                genreSnapshot = "Electronic",
                sessionStart = System.currentTimeMillis() - 180_000L,
                sessionEnd = System.currentTimeMillis(),
                actualListenedMs = 180_000L,
                completionStatus = ListeningSessionEntity.STATUS_COMPLETED,
                playbackSource = "LIBRARY"
            )
        )

        // Mark unavailable -> preserved in DB
        musicRepo.markSongAvailability(songId, false)
        assertFalse(songDao.getSongById(songId)!!.isAvailable)

        // Delete song -> listening session history remains intact via SET_NULL + snapshots!
        musicRepo.deleteSongFromLibrary(songId)
        val report = WrappedReportGenerator(db.listeningDao(), songDao, db.tagDao())
            .generate(WrappedPeriod.ALL_TIME)
        assertTrue(report.hasData)
        assertEquals(1, report.qualifiedPlays)
        assertEquals("Midnight Drive", report.topSongs.first().name)
    }
}
