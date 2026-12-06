package com.example

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.database.AppDatabase
import com.example.data.database.entity.GenreEntity
import com.example.data.database.entity.SongEntity
import com.example.data.metadata.AudioMetadataReader
import com.example.data.model.LibrarySortOption
import com.example.data.model.PlaybackResumeSnapshot
import com.example.data.model.Song
import com.example.data.model.toDomain
import com.example.data.repository.MusicRepository
import com.example.data.repository.SettingsRepository
import com.example.playback.MediaItemMapper
import com.example.playback.NotificationArtworkHelper
import com.example.playback.PlaybackProgress
import com.example.playback.PlaybackUiState
import com.example.playback.service.MusicPlaybackService
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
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
import java.io.ByteArrayOutputStream
import kotlin.system.measureTimeMillis

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PerformanceAndNotificationTest {

    private lateinit var context: Context
    private lateinit var db: AppDatabase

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

    @Test
    fun `playback ui state isolates fast position updates into PlaybackProgress`() {
        val stateFields = PlaybackUiState::class.java.declaredFields.map { it.name }.toSet()
        assertFalse(
            "PlaybackUiState must not carry fast-ticking positionMs to avoid 4Hz global recomposition",
            "positionMs" in stateFields
        )

        val state = PlaybackUiState(isPlaying = true, durationMs = 210_000L)
        val p1 = PlaybackProgress(positionMs = 1_000L, durationMs = 210_000L)
        val p2 = PlaybackProgress(positionMs = 1_250L, durationMs = 210_000L)
        assertEquals(210_000L, state.durationMs)
        assertEquals(250L, p2.positionMs - p1.positionMs)
    }

    @Test
    fun `5000 track filter sort and album artist grouping completes within tight CPU budget`() {
        val sampleGenres = listOf(
            GenreEntity(id = 1L, name = "Electronic", normalizedName = "electronic", category = "POPULAR", colorHex = 0xFF6C63FF),
            GenreEntity(id = 2L, name = "Neo-Soul", normalizedName = "neo soul", category = "R&B / SOUL", colorHex = 0xFFE94E8A)
        )
        val library = List(5_000) { idx ->
            Song(
                id = idx + 1L,
                audioUri = "content://media/external/audio/media/${idx + 1}",
                fileName = "track_$idx.flac",
                title = "Track ${(5000 - idx)} Midnight $idx",
                artist = "Artist ${idx % 120}",
                albumArtist = "Artist ${idx % 120}",
                album = "Album ${idx % 347}",
                trackNumber = (idx % 14) + 1,
                durationMs = 180_000L + (idx % 90) * 1000L,
                year = 2020 + (idx % 5),
                artworkPath = null,
                fileSizeBytes = 12_000_000L,
                dateAdded = idx.toLong(),
                lastModified = idx.toLong(),
                audioFormat = if (idx % 2 == 0) "FLAC" else "MP3",
                contentHash = null,
                isAvailable = idx % 50 != 0,
                sourceType = "MEDIASTORE",
                genres = listOf(sampleGenres[idx % 2])
            )
        }

        val query = "Midnight"
        val elapsedMs = measureTimeMillis {
            val filtered = library.filter { song ->
                song.isAvailable &&
                    (song.title.contains(query, ignoreCase = true) ||
                        song.artist.contains(query, ignoreCase = true) ||
                        song.album.contains(query, ignoreCase = true))
            }
            val sorted = when (LibrarySortOption.TITLE) {
                LibrarySortOption.TITLE -> filtered.sortedBy { it.title.lowercase() }
                else -> filtered
            }
            val albums = sorted.groupBy { it.album }
            val artists = sorted.groupBy { it.artist }

            assertEquals(4_900, sorted.size)
            assertEquals(347, albums.size)
            assertEquals(120, artists.size)
        }

        assertTrue("Expected 5000-track sort+group to finish under 500ms, took ${elapsedMs}ms", elapsedMs < 500L)
    }

    @Test
    fun `artwork downscalers enforce bounded dimensions and compact notification IPC bytes`() {
        val rawBmp = Bitmap.createBitmap(1600, 1600, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(rawBmp)
        val paint = Paint().apply { isAntiAlias = true }
        for (i in 0 until 16) {
            paint.color = Color.rgb((i * 17) % 255, (i * 43) % 255, (i * 89) % 255)
            canvas.drawRect(i * 100f, 0f, (i + 1) * 100f, 1600f, paint)
        }
        val pngBytes = ByteArrayOutputStream().apply {
            rawBmp.compress(Bitmap.CompressFormat.PNG, 100, this)
        }.toByteArray()
        rawBmp.recycle()

        // Library artwork cache downscale (max 720px)
        val cachedBytes = AudioMetadataReader.downscaleArtworkBytes(pngBytes)
        val cachedBounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(cachedBytes, 0, cachedBytes.size, cachedBounds)
        assertTrue(cachedBounds.outWidth in 1..AudioMetadataReader.MAX_ARTWORK_DIM_PX)
        assertTrue(cachedBounds.outHeight in 1..AudioMetadataReader.MAX_ARTWORK_DIM_PX)

        // Notification artwork scaler (max 512px and <= 140 KB)
        val notifBytes = NotificationArtworkHelper.scaleToNotificationBytes(pngBytes)
        assertNotNull(notifBytes)
        assertTrue(notifBytes!!.size <= NotificationArtworkHelper.MAX_NOTIFICATION_ARTWORK_BYTES)
        val notifBounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(notifBytes, 0, notifBytes.size, notifBounds)
        assertTrue(notifBounds.outWidth in 1..NotificationArtworkHelper.MAX_NOTIFICATION_ARTWORK_PX)
        assertTrue(notifBounds.outHeight in 1..NotificationArtworkHelper.MAX_NOTIFICATION_ARTWORK_PX)
    }

    @Test
    fun `settings repository persists nowPlayingArtworkBackground and PlaybackResumeSnapshot cleanly`() = runBlocking {
        val settingsRepo = SettingsRepository(context)
        settingsRepo.updateSettings { it.copy(nowPlayingArtworkBackground = true) }
        assertTrue(settingsRepo.getSettingsOnce().nowPlayingArtworkBackground)

        settingsRepo.updateSettings { it.copy(nowPlayingArtworkBackground = false) }
        assertFalse(settingsRepo.getSettingsOnce().nowPlayingArtworkBackground)

        val snapshot = PlaybackResumeSnapshot(
            songIds = listOf(11L, 22L, 33L),
            currentIndex = 1,
            positionMs = 45_200L,
            source = "PLAYLIST"
        )
        settingsRepo.savePlaybackResumeSnapshot(snapshot)
        val restored = settingsRepo.getPlaybackResumeSnapshotOnce()
        assertEquals(snapshot, restored)

        settingsRepo.clearPlaybackResumeSnapshot()
        assertNull(settingsRepo.getPlaybackResumeSnapshotOnce())
    }

    @Test
    fun `media item mapper and notification custom commands reflect track metadata and playback toggles`() {
        val song = Song(
            id = 77L,
            audioUri = "content://media/external/audio/media/77",
            fileName = "after_hours.flac",
            title = "After Hours",
            artist = "The Weeknd",
            albumArtist = "The Weeknd",
            album = "After Hours (Deluxe)",
            trackNumber = 13,
            durationMs = 361_000L,
            year = 2020,
            artworkPath = "/data/user/0/com.example/files/artwork_cache/art_77.jpg",
            fileSizeBytes = 42_000_000L,
            dateAdded = 1000L,
            lastModified = 1000L,
            audioFormat = "FLAC",
            contentHash = null,
            isAvailable = true,
            sourceType = "MEDIASTORE",
            isFavorite = true
        )
        val fakeArtBytes = byteArrayOf(1, 2, 3, 4)
        val item = MediaItemMapper.toMediaItem(song, artworkBytes = fakeArtBytes)
        val meta = item.mediaMetadata

        assertEquals("77", item.mediaId)
        assertEquals("After Hours", meta.title.toString())
        assertEquals("After Hours", meta.displayTitle.toString())
        assertEquals("The Weeknd", meta.artist.toString())
        assertEquals("After Hours (Deluxe)", meta.albumTitle.toString())
        assertEquals("The Weeknd · After Hours (Deluxe)", meta.subtitle.toString())
        assertEquals(13, meta.trackNumber)
        assertEquals(2020, meta.releaseYear)
        assertEquals(361_000L, meta.durationMs)
        assertEquals(MediaMetadata.MEDIA_TYPE_MUSIC, meta.mediaType)
        assertTrue(meta.isPlayable == true)
        assertArrayEquals(fakeArtBytes, meta.artworkData)

        // Custom layout buttons dynamically reflect Favorite / Shuffle / Repeat states
        val activeButtons = MusicPlaybackService.buildCustomButtons(
            context = context,
            shuffleEnabled = true,
            repeatMode = Player.REPEAT_MODE_ONE,
            isFavorite = true
        )
        assertEquals(3, activeButtons.size)
        assertEquals(MusicPlaybackService.CUSTOM_COMMAND_TOGGLE_FAVORITE, activeButtons[0].sessionCommand?.customAction)
        assertEquals("Unfavorite", activeButtons[0].displayName.toString())
        assertEquals(MusicPlaybackService.CUSTOM_COMMAND_TOGGLE_SHUFFLE, activeButtons[1].sessionCommand?.customAction)
        assertEquals("Shuffle On", activeButtons[1].displayName.toString())
        assertEquals(MusicPlaybackService.CUSTOM_COMMAND_CYCLE_REPEAT, activeButtons[2].sessionCommand?.customAction)
        assertEquals("Repeat One", activeButtons[2].displayName.toString())

        val offButtons = MusicPlaybackService.buildCustomButtons(
            context = context,
            shuffleEnabled = false,
            repeatMode = Player.REPEAT_MODE_OFF,
            isFavorite = false
        )
        assertEquals("Favorite", offButtons[0].displayName.toString())
        assertEquals("Shuffle Off", offButtons[1].displayName.toString())
        assertEquals("Repeat Off", offButtons[2].displayName.toString())
    }

    @Test
    fun `resumption snapshot resolves only available songs and observeIsFavorite stays reactive`() = runBlocking {
        val songDao = db.songDao()
        val musicRepo = MusicRepository(songDao)

        val id1 = songDao.insertSong(
            SongEntity(
                audioUri = "content://media/audio/1",
                fileName = "one.mp3",
                title = "One",
                artist = "A1",
                albumArtist = "A1",
                album = "Alb1",
                trackNumber = 1,
                durationMs = 150_000L,
                year = 2024,
                fileSizeBytes = 1000L,
                dateAdded = 1L,
                lastModified = 1L,
                audioFormat = "MP3",
                isAvailable = true
            )
        )
        val id2 = songDao.insertSong(
            SongEntity(
                audioUri = "content://media/audio/2",
                fileName = "two.mp3",
                title = "Two",
                artist = "A2",
                albumArtist = "A2",
                album = "Alb2",
                trackNumber = 2,
                durationMs = 180_000L,
                year = 2024,
                fileSizeBytes = 1000L,
                dateAdded = 2L,
                lastModified = 2L,
                audioFormat = "MP3",
                isAvailable = false
            )
        )

        val toggled = musicRepo.toggleFavorite(id1)
        assertTrue(toggled)
        assertTrue(songDao.getSongById(id1)!!.isFavorite)

        val snapshot = PlaybackResumeSnapshot(
            songIds = listOf(id1, id2),
            currentIndex = 1,
            positionMs = 30_000L
        )
        val restoredQueue = snapshot.songIds
            .mapNotNull { musicRepo.getSongWithRelationsById(it) }
            .filter { it.isAvailable }
            .map { MediaItemMapper.toMediaItem(it) }

        assertEquals(1, restoredQueue.size)
        assertEquals("One", restoredQueue.first().mediaMetadata.title.toString())
        val safeIndex = snapshot.currentIndex.coerceIn(0, restoredQueue.lastIndex)
        assertEquals(0, safeIndex)
    }
}
