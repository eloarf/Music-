package com.example

import com.example.analytics.GenreAnalyticsCalculator
import com.example.core.FormatUtils
import com.example.data.database.dao.SongWithRelations
import com.example.data.database.entity.GenreEntity
import com.example.data.database.entity.ListeningSessionEntity
import com.example.data.database.entity.SongEntity
import com.example.genres.GenreCatalogue
import com.example.genres.GenreCategory
import com.example.genres.GenreNormalizer
import com.example.themes.ThemeFamily
import com.example.themes.ThemePresets
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class ExampleUnitTest {

    @Test
    fun formatDuration_formatsMinutesAndHoursCorrectly() {
        assertEquals("0:05", FormatUtils.formatDuration(5_000L))
        assertEquals("3:30", FormatUtils.formatDuration(210_000L))
        assertEquals("1:01:05", FormatUtils.formatDuration(3_665_000L))
    }

    @Test
    fun themePresets_coverAllFourFamilies() {
        ThemeFamily.entries.forEach { family ->
            val presets = ThemePresets.byFamily(family)
            assertTrue("Expected at least 3 presets for $family", presets.size >= 3)
        }
    }

    @Test
    fun genreCatalogue_containsRequiredGenresWithoutDuplicates() {
        val allNames = GenreCatalogue.allPredefined.map { it.name }
        val normalizedSet = allNames.map { GenreNormalizer.normalizeKey(it) }.toSet()
        assertEquals("Predefined genre list must have zero normalized duplicates", allNames.size, normalizedSet.size)

        val requiredSamples = listOf(
            "Pop", "Rock", "Hip-Hop", "Rap", "R&B", "Soul", "Jazz", "Electronic",
            "Alternative R&B", "Neo-Soul", "Jazz Rap", "Boom Bap", "Drum and Bass",
            "Ethio-Jazz", "Ethiopian Traditional", "Ethiopian Pop", "Amapiano", "Afrobeats"
        )
        requiredSamples.forEach { required ->
            assertTrue(
                "Missing predefined genre: $required",
                GenreNormalizer.normalizeKey(required) in normalizedSet
            )
        }

        // Browseable categories include all 7 core groups
        assertEquals(7, GenreCatalogue.browseableCategories.size)
        assertTrue(GenreCatalogue.byCategory(GenreCategory.AFRICAN_MUSIC).any { it.name == "Ethio-Jazz" })
    }

    @Test
    fun genreNormalizer_neverAssignsPlaceholdersAndSplitsMultiGenres() {
        val placeholders = listOf("", "  ", "Unknown Genre", "unknown", "Other", "Miscellaneous", "none", "N/A", "(255)")
        placeholders.forEach { raw ->
            assertEquals("Expected empty genres for placeholder '$raw'", emptyList<String>(), GenreNormalizer.parseEmbeddedGenres(raw))
        }

        val multi = GenreNormalizer.parseEmbeddedGenres("Alternative R&B; Neo-Soul, hip-hop / Ethio-Jazz")
        assertEquals(listOf("Alternative R&B", "Neo-Soul", "Hip-Hop", "Ethio-Jazz"), multi)

        // ID3v1 code support
        assertEquals(listOf("Hip-Hop"), GenreNormalizer.parseEmbeddedGenres("(7)"))
        assertEquals(listOf("Alternative R&B"), GenreNormalizer.parseEmbeddedGenres("(14)Alternative R&B"))
    }

    @Test
    fun fractionalAnalytics_dividesMultiGenreTimeEvenlyAndPlacesUnassignedInUnclassified() {
        val songDual = dummySongWithGenres(id = 1L, title = "Nights", genres = listOf("Alternative R&B", "Neo-Soul"))
        val songUnassigned = dummySongWithGenres(id = 2L, title = "Untitled Demo", genres = emptyList())
        val songsById = mapOf(1L to songDual, 2L to songUnassigned)

        val janCal = Calendar.getInstance().apply {
            set(2025, Calendar.JANUARY, 15, 14, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val febCal = Calendar.getInstance().apply {
            set(2025, Calendar.FEBRUARY, 10, 20, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }

        val sessions = listOf(
            // 100s on a 2-genre song -> 50s each, NO double counting
            ListeningSessionEntity(
                id = 1L,
                songId = 1L,
                songTitleSnapshot = "Nights",
                artistSnapshot = "Artist A",
                albumSnapshot = "Album A",
                genreSnapshot = "Alternative R&B, Neo-Soul",
                sessionStart = janCal.timeInMillis,
                sessionEnd = janCal.timeInMillis + 100_000L,
                actualListenedMs = 100_000L,
                completionStatus = ListeningSessionEntity.STATUS_COMPLETED
            ),
            // 100s on a 0-genre song -> 100s to Unclassified
            ListeningSessionEntity(
                id = 2L,
                songId = 2L,
                songTitleSnapshot = "Untitled Demo",
                artistSnapshot = "Artist B",
                albumSnapshot = "Album B",
                genreSnapshot = "",
                sessionStart = febCal.timeInMillis,
                sessionEnd = febCal.timeInMillis + 100_000L,
                actualListenedMs = 100_000L,
                completionStatus = ListeningSessionEntity.STATUS_COMPLETED
            )
        )

        val breakdown = GenreAnalyticsCalculator.computeBreakdown(sessions, songsById)
        assertEquals(3, breakdown.size)
        assertEquals(200_000L, breakdown.sumOf { it.totalMs })
        assertEquals(100.0, breakdown.sumOf { it.percentage }, 0.01)

        val altRnb = breakdown.first { it.name == "Alternative R&B" }
        val neoSoul = breakdown.first { it.name == "Neo-Soul" }
        val unclassified = breakdown.first { it.isUnclassified }

        assertEquals(50_000L, altRnb.totalMs)
        assertEquals(25.0, altRnb.percentage, 0.01)
        assertEquals(0.5, altRnb.attributedSessions, 0.001)
        assertFalse(altRnb.isUnclassified)

        assertEquals(50_000L, neoSoul.totalMs)
        assertEquals(25.0, neoSoul.percentage, 0.01)
        assertEquals(0.5, neoSoul.attributedSessions, 0.001)

        assertEquals(GenreAnalyticsCalculator.UNCLASSIFIED_LABEL, unclassified.name)
        assertEquals(100_000L, unclassified.totalMs)
        assertEquals(50.0, unclassified.percentage, 0.01)
        assertTrue(unclassified.isUnclassified)

        // Monthly and Yearly distributions
        val monthly = GenreAnalyticsCalculator.computeMonthlyDistributions(sessions, songsById)
        assertEquals(2, monthly.size)
        assertEquals("2025-02", monthly[0].periodKey)
        assertEquals(100_000L, monthly[0].totalMs)
        assertEquals("2025-01", monthly[1].periodKey)
        assertEquals(100_000L, monthly[1].totalMs)

        val yearly = GenreAnalyticsCalculator.computeYearlyDistributions(sessions, songsById)
        assertEquals(1, yearly.size)
        assertEquals("2025", yearly[0].periodKey)
        assertEquals(200_000L, yearly[0].totalMs)
    }

    private fun dummySongWithGenres(
        id: Long,
        title: String,
        genres: List<String>
    ): SongWithRelations {
        val song = SongEntity(
            id = id,
            audioUri = "content://media/audio/$id",
            fileName = "$title.flac",
            title = title,
            artist = "Artist",
            albumArtist = "Artist",
            album = "Album",
            trackNumber = 1,
            durationMs = 200_000L,
            year = 2024,
            fileSizeBytes = 10_000_000L,
            dateAdded = 1000L,
            lastModified = 1000L,
            audioFormat = "FLAC"
        )
        val genreEntities = genres.mapIndexed { idx, name ->
            GenreEntity(
                id = (id * 100) + idx + 1,
                name = name,
                normalizedName = GenreNormalizer.normalizeKey(name),
                category = GenreCategory.POPULAR.name,
                colorHex = GenreCatalogue.defaultColorFor(name),
                isCustom = false
            )
        }
        return SongWithRelations(song = song, tags = emptyList(), genres = genreEntities)
    }
}
