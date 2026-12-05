package com.example

import com.example.analytics.DiscoveryEngine
import com.example.analytics.DuplicateDetector
import com.example.analytics.DuplicateMatchKind
import com.example.data.database.entity.GenreEntity
import com.example.data.database.entity.ListeningSessionEntity
import com.example.data.database.entity.TagEntity
import com.example.data.lyrics.EmbeddedLyricsReader
import com.example.data.lyrics.LyricsParser
import com.example.data.model.Song
import com.example.genres.GenreCatalogue
import com.example.genres.GenreCategory
import com.example.genres.GenreNormalizer
import com.example.playlists.RuleMatchMode
import com.example.playlists.SmartPlaylistEngine
import com.example.playlists.SmartPlaylistRuleSet
import com.example.themes.ThemePresets
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.concurrent.TimeUnit

class FeatureUnitTests {

    @Test
    fun lyricsParser_handlesMultiTimestampsOffsetSeekingAndExport() {
        val raw = """
            [ar:Frank Ocean]
            [ti:Nights]
            [offset:-500]
            [00:10.50][00:45.00]Round your city round the clock
            [00:15.25]Every night I count the stars
        """.trimIndent()

        val parsed = LyricsParser.parse(raw)
        assertTrue(parsed.isSynchronized)
        assertEquals(-500L, parsed.lrcOffsetMs)
        assertEquals(3, parsed.lines.size)
        assertEquals(10_500L, parsed.lines[0].timeMs)
        assertEquals(15_250L, parsed.lines[1].timeMs)
        assertEquals(45_000L, parsed.lines[2].timeMs)

        // Seeking position lookup with and without user offset
        assertEquals(-1, LyricsParser.findActiveLineIndex(parsed.lines, 9_000L))
        assertEquals(0, LyricsParser.findActiveLineIndex(parsed.lines, 11_000L))
        assertEquals(1, LyricsParser.findActiveLineIndex(parsed.lines, 20_000L))
        assertEquals(2, LyricsParser.findActiveLineIndex(parsed.lines, 45_000L))
        assertEquals(0, LyricsParser.findActiveLineIndex(parsed.lines, 10_000L, offsetMs = -500L))

        val shifted = LyricsParser.shiftAllTimestamps(parsed.lines, -12_000L)
        assertEquals(0L, shifted[0].timeMs)
        assertEquals(3_250L, shifted[1].timeMs)

        val lrcOut = LyricsParser.toLrcString(parsed.lines)
        val reparsed = LyricsParser.parse(lrcOut)
        assertEquals(3, reparsed.lines.size)

        // forcePlain treats timestamp strings in .txt as plain unsynchronized text
        val plain = LyricsParser.parse("[00:10.00] Plain txt line", forcePlain = true)
        assertFalse(plain.isSynchronized)
        assertEquals(null, plain.lines.first().timeMs)
    }

    @Test
    fun embeddedLyricsReader_extractsId3v23SyltAndUsltAndFlacVorbis() {
        // 1. ID3v2.3 with both USLT and SYLT -> SYLT synchronized wins
        val usltPayload = ByteArrayOutputStream().apply {
            write(3) // UTF-8
            write("eng".toByteArray(Charsets.ISO_8859_1))
            write(0) // empty descriptor null terminator
            write("Plain fallback lyrics".toByteArray(Charsets.UTF_8))
        }.toByteArray()

        val syltPayload = ByteArrayOutputStream().apply {
            write(3) // UTF-8
            write("eng".toByteArray(Charsets.ISO_8859_1))
            write(2) // timestampFormat = 2 (milliseconds)
            write(1) // contentType = lyrics
            write(0) // descriptor terminator
            write("First synced line".toByteArray(Charsets.UTF_8))
            write(0)
            write(byteArrayOf(0x00, 0x00, 0x13, 0x88.toByte())) // 5000 ms
            write("Second synced line".toByteArray(Charsets.UTF_8))
            write(0)
            write(byteArrayOf(0x00, 0x00, 0x27, 0x10)) // 10000 ms
        }.toByteArray()

        val id3Combined = buildId3v23Tag(
            listOf("USLT" to usltPayload, "SYLT" to syltPayload)
        )
        val resSynced = EmbeddedLyricsReader.readFromStream(ByteArrayInputStream(id3Combined))
        assertNotNull(resSynced)
        assertTrue(resSynced!!.isSynchronized)
        assertTrue(resSynced.text.contains("[00:05.00] First synced line"))
        assertTrue(resSynced.text.contains("[00:10.00] Second synced line"))

        // 2. ID3v2.3 with USLT only -> plain lyrics
        val id3PlainOnly = buildId3v23Tag(listOf("USLT" to usltPayload))
        val resPlain = EmbeddedLyricsReader.readFromStream(ByteArrayInputStream(id3PlainOnly))
        assertNotNull(resPlain)
        assertFalse(resPlain!!.isSynchronized)
        assertEquals("Plain fallback lyrics", resPlain.text)

        // 3. FLAC VorbisComment LYRICS block
        val commentStr = "LYRICS=[00:02.00] FLAC synced verse".toByteArray(Charsets.UTF_8)
        val vendorStr = "Lavf".toByteArray(Charsets.UTF_8)
        val vorbisPayload = ByteArrayOutputStream().apply {
            writeLeInt(vendorStr.size)
            write(vendorStr)
            writeLeInt(1) // 1 comment
            writeLeInt(commentStr.size)
            write(commentStr)
        }.toByteArray()
        val flacBytes = ByteArrayOutputStream().apply {
            write("fLaC".toByteArray(Charsets.ISO_8859_1))
            write(0x80 or 4) // last block = true, type 4 = VORBIS_COMMENT
            write((vorbisPayload.size ushr 16) and 0xFF)
            write((vorbisPayload.size ushr 8) and 0xFF)
            write(vorbisPayload.size and 0xFF)
            write(vorbisPayload)
        }.toByteArray()
        val flacRes = EmbeddedLyricsReader.readFromStream(ByteArrayInputStream(flacBytes))
        assertNotNull(flacRes)
        assertTrue(flacRes!!.isSynchronized)
        assertTrue(flacRes.text.contains("FLAC synced verse"))
    }

    @Test
    fun smartPlaylistEngine_evaluatesBooleanAndOrExcludeAndPlayHistoryRules() {
        val now = 1_750_000_000_000L
        val rnb = sampleSong(
            id = 1L,
            title = "Late Night R&B",
            genres = listOf("Alternative R&B"),
            tags = listOf("night"),
            rating = 5,
            isFavorite = true
        )
        val sadTrack = sampleSong(
            id = 2L,
            title = "Rainy Blues",
            genres = listOf("Soul"),
            tags = listOf("sad", "night"),
            rating = 4,
            isFavorite = false
        )
        val popExcluded = sampleSong(
            id = 3L,
            title = "Bright Anthem",
            genres = listOf("Alternative R&B", "Pop"),
            tags = listOf("night"),
            rating = 5,
            isFavorite = true
        )

        val sessions = listOf(
            ListeningSessionEntity(
                songId = 1L,
                songTitleSnapshot = rnb.title,
                artistSnapshot = rnb.artist,
                albumSnapshot = rnb.album,
                genreSnapshot = "Alternative R&B",
                sessionStart = now - TimeUnit.DAYS.toMillis(2),
                sessionEnd = now - TimeUnit.DAYS.toMillis(2) + 120_000L,
                actualListenedMs = 120_000L,
                completionStatus = ListeningSessionEntity.STATUS_COMPLETED
            )
        )
        val playStats = SmartPlaylistEngine.buildPlayStatsMap(sessions)

        val andRule = SmartPlaylistRuleSet(
            matchMode = RuleMatchMode.ALL,
            includeGenres = listOf("Alternative R&B"),
            excludeGenres = listOf("Pop"),
            includeTags = listOf("night"),
            excludeTags = listOf("sad"),
            minRating = 4,
            favoritesOnly = true,
            minPlayCount = 1,
            recentlyPlayedDays = 7
        )

        val encoded = SmartPlaylistEngine.encode(andRule)
        val decoded = SmartPlaylistEngine.decode(encoded)
        assertEquals(andRule, decoded)

        val andResult = SmartPlaylistEngine.evaluate(andRule, listOf(rnb, sadTrack, popExcluded), playStats, now)
        assertEquals(listOf(1L), andResult.map { it.id })

        val anyRule = SmartPlaylistRuleSet(
            matchMode = RuleMatchMode.ANY,
            includeTags = listOf("sad"),
            unplayedOnly = true
        )
        val anyResult = SmartPlaylistEngine.evaluate(anyRule, listOf(rnb, sadTrack, popExcluded), playStats, now)
        assertEquals(setOf(2L, 3L), anyResult.map { it.id }.toSet())
    }

    @Test
    fun discoveryAndDuplicateDetector_classifyDormantMissingAndRemastersAccurately() {
        val now = 1_750_000_000_000L
        val dormantFav = sampleSong(
            id = 1L,
            title = "Echoes",
            artist = "Artist A",
            genres = emptyList(),
            isFavorite = true,
            rating = 5,
            contentHash = "abc123",
            artworkPath = null
        )
        val exactCopy = sampleSong(
            id = 2L,
            title = "Echoes Copy",
            artist = "Artist A",
            genres = listOf("Ambient"),
            contentHash = "abc123",
            artworkPath = "/art/1.jpg"
        )
        val studioVersion = sampleSong(
            id = 3L,
            title = "Redbone",
            artist = "Childish Gambino",
            durationMs = 326_000L,
            genres = listOf("Funk")
        )
        val liveVersion = sampleSong(
            id = 4L,
            title = "Redbone (Live at Pharos)",
            artist = "Childish Gambino",
            durationMs = 365_000L,
            genres = listOf("Funk")
        )

        val sessions = listOf(
            ListeningSessionEntity(
                songId = 1L,
                songTitleSnapshot = dormantFav.title,
                artistSnapshot = dormantFav.artist,
                albumSnapshot = dormantFav.album,
                genreSnapshot = "",
                sessionStart = now - TimeUnit.DAYS.toMillis(30),
                sessionEnd = now - TimeUnit.DAYS.toMillis(30) + 180_000L,
                actualListenedMs = 180_000L,
                completionStatus = ListeningSessionEntity.STATUS_COMPLETED
            ),
            ListeningSessionEntity(
                songId = 3L,
                songTitleSnapshot = studioVersion.title,
                artistSnapshot = studioVersion.artist,
                albumSnapshot = studioVersion.album,
                genreSnapshot = "Funk",
                sessionStart = now - TimeUnit.DAYS.toMillis(1),
                sessionEnd = now - TimeUnit.DAYS.toMillis(1) + 240_000L,
                actualListenedMs = 240_000L,
                completionStatus = ListeningSessionEntity.STATUS_COMPLETED
            )
        )

        val discovery = DiscoveryEngine.buildDiscoverySnapshot(
            songs = listOf(dormantFav, exactCopy, studioVersion, liveVersion),
            sessions = sessions,
            lyricsSongIds = setOf(3L),
            nowMs = now
        )
        assertEquals(listOf(1L), discovery.rediscover.map { it.id })
        assertEquals(listOf(3L), discovery.mostPlayedThisWeek.map { it.id })
        assertEquals(listOf(1L), discovery.forgottenFavorites.map { it.id })
        assertEquals(setOf(2L, 4L), discovery.neverPlayed.map { it.id }.toSet())
        assertEquals(listOf(1L), discovery.missingGenre.map { it.id })
        assertTrue(discovery.missingArtwork.any { it.id == 1L })
        assertFalse(discovery.missingLyrics.any { it.id == 3L })

        val dupReport = DuplicateDetector.detect(listOf(dormantFav, exactCopy, studioVersion, liveVersion))
        assertEquals(1, dupReport.exactAndLikelyDuplicates.size)
        assertEquals(DuplicateMatchKind.EXACT_HASH, dupReport.exactAndLikelyDuplicates.first().matchKind)
        assertEquals(1, dupReport.alternateVersions.size)
        assertEquals(DuplicateMatchKind.ALTERNATE_VERSION, dupReport.alternateVersions.first().matchKind)
    }

    @Test
    fun themePresets_all20PresetsHaveUniqueIdsAndCuratedCollection() {
        val all = ThemePresets.allBuiltIn
        assertEquals(20, all.size)
        assertEquals(all.size, all.map { it.id }.toSet().size)
        assertTrue(ThemePresets.curatedCollection.size >= 8)
    }

    private fun buildId3v23Tag(frames: List<Pair<String, ByteArray>>): ByteArray {
        val frameBytes = ByteArrayOutputStream()
        frames.forEach { (id, payload) ->
            frameBytes.write(id.toByteArray(Charsets.ISO_8859_1))
            frameBytes.write((payload.size ushr 24) and 0xFF)
            frameBytes.write((payload.size ushr 16) and 0xFF)
            frameBytes.write((payload.size ushr 8) and 0xFF)
            frameBytes.write(payload.size and 0xFF)
            frameBytes.write(0)
            frameBytes.write(0)
            frameBytes.write(payload)
        }
        val body = frameBytes.toByteArray()
        val header = byteArrayOf(
            'I'.code.toByte(), 'D'.code.toByte(), '3'.code.toByte(),
            3, 0, 0,
            ((body.size ushr 21) and 0x7F).toByte(),
            ((body.size ushr 14) and 0x7F).toByte(),
            ((body.size ushr 7) and 0x7F).toByte(),
            (body.size and 0x7F).toByte()
        )
        return header + body
    }

    private fun ByteArrayOutputStream.writeLeInt(v: Int) {
        write(v and 0xFF)
        write((v ushr 8) and 0xFF)
        write((v ushr 16) and 0xFF)
        write((v ushr 24) and 0xFF)
    }

    private fun sampleSong(
        id: Long,
        title: String,
        artist: String = "Artist",
        durationMs: Long = 200_000L,
        genres: List<String> = emptyList(),
        tags: List<String> = emptyList(),
        rating: Int = 0,
        isFavorite: Boolean = false,
        contentHash: String? = null,
        artworkPath: String? = "/art/default.jpg"
    ): Song = Song(
        id = id,
        audioUri = "content://media/audio/$id",
        fileName = "$title.mp3",
        title = title,
        artist = artist,
        albumArtist = artist,
        album = "Album",
        trackNumber = id.toInt(),
        durationMs = durationMs,
        year = 2024,
        artworkPath = artworkPath,
        fileSizeBytes = 5_000_000L,
        dateAdded = 1_749_999_000_000L,
        lastModified = 1_749_999_000_000L,
        audioFormat = "MP3",
        contentHash = contentHash,
        isAvailable = true,
        sourceType = "MEDIASTORE",
        rating = rating,
        isFavorite = isFavorite,
        tags = tags.mapIndexed { i, t -> TagEntity(id = id * 10 + i, name = t, colorHex = 0xFF6C63FF) },
        genres = genres.mapIndexed { i, g ->
            GenreEntity(
                id = id * 100 + i,
                name = g,
                normalizedName = GenreNormalizer.normalizeKey(g),
                category = GenreCategory.POPULAR.name,
                colorHex = GenreCatalogue.defaultColorFor(g),
                isCustom = false
            )
        }
    )
}
