package com.example.genres

import java.util.Locale

enum class GenreCategory(val displayName: String) {
    POPULAR("Popular"),
    RNB_SOUL("R&B / Soul"),
    HIP_HOP("Hip-Hop"),
    ROCK("Rock"),
    ELECTRONIC("Electronic"),
    JAZZ("Jazz"),
    AFRICAN_MUSIC("African Music"),
    CUSTOM("Custom");

    companion object {
        fun fromStored(value: String): GenreCategory =
            entries.firstOrNull { it.name == value } ?: CUSTOM
    }
}

data class PredefinedGenreSpec(
    val name: String,
    val primaryCategory: GenreCategory,
    val categories: Set<GenreCategory>,
    val colorHex: Long
)

object GenreNormalizer {
    private val placeholderTokens = setOf(
        "",
        "unknown",
        "unknown genre",
        "<unknown>",
        "other",
        "misc",
        "miscellaneous",
        "none",
        "null",
        "n/a",
        "na",
        "undef",
        "undefined",
        "genre"
    )

    private val id3v1Genres = mapOf(
        0 to "Blues", 1 to "Classic Rock", 2 to "Country", 3 to "Dance", 4 to "Disco",
        5 to "Funk", 6 to "Grunge", 7 to "Hip-Hop", 8 to "Jazz", 9 to "Metal",
        10 to "New Age", 11 to "Oldies", 12 to "Pop", 13 to "Pop", 14 to "R&B",
        15 to "Rap", 16 to "Reggae", 17 to "Rock", 18 to "Techno", 19 to "Industrial",
        20 to "Alternative", 21 to "Ska", 22 to "Death Metal", 24 to "Soundtrack",
        26 to "Ambient", 27 to "Trip-Hop", 32 to "Classical", 35 to "House",
        36 to "Game", 37 to "Sound Clip", 38 to "Gospel", 40 to "Alternative Rock",
        42 to "Soul", 43 to "Punk", 52 to "Electronic", 57 to "Comedy",
        80 to "Folk", 86 to "Latin", 91 to "Gothic Rock", 92 to "Progressive Rock",
        93 to "Psychedelic Rock", 95 to "Slow Rock", 99 to "Acoustic",
        118 to "Synthpop", 121 to "Punk Rock", 126 to "Drum and Bass", 131 to "Indie"
    )

    private val id3CodeRegex = Regex("""^\((\d+)\)(.*)$""")

    fun cleanDisplayName(raw: String): String =
        raw.trim().replace(Regex("\\s+"), " ")

    fun normalizeKey(raw: String): String =
        cleanDisplayName(raw).lowercase(Locale.US)

    fun isPlaceholderGenre(raw: String): Boolean {
        val key = normalizeKey(raw)
        return key in placeholderTokens
    }

    /**
     * Parses embedded genre tag strings cleanly into deduplicated genre names.
     * Returns an empty list if no meaningful genre exists. Never guesses genres.
     */
    fun parseEmbeddedGenres(raw: String?): List<String> {
        if (raw.isNullOrBlank()) return emptyList()
        val wholeCleaned = cleanDisplayName(raw)
        if (isPlaceholderGenre(wholeCleaned)) return emptyList()

        val result = linkedMapOf<String, String>()
        val rawTokens = wholeCleaned.split(';', ',', '/', '|', '\u0000')

        for (rawToken in rawTokens) {
            var token = cleanDisplayName(rawToken)
            if (token.isEmpty()) continue

            val id3Match = id3CodeRegex.matchEntire(token)
            if (id3Match != null) {
                val code = id3Match.groupValues[1].toIntOrNull()
                val trailing = cleanDisplayName(id3Match.groupValues[2])
                token = when {
                    trailing.isNotEmpty() -> trailing
                    code != null && code in id3v1Genres -> id3v1Genres.getValue(code)
                    else -> ""
                }
            }

            if (token.isEmpty() || isPlaceholderGenre(token)) continue

            val canonical = GenreCatalogue.findByNormalized(normalizeKey(token))?.name ?: token
            val key = normalizeKey(canonical)
            if (key !in result) {
                result[key] = canonical
            }
        }
        return result.values.toList()
    }
}

object GenreCatalogue {

    private val genrePalette = listOf(
        0xFF6C63FF, 0xFFE94E8A, 0xFF00BFA5, 0xFFFF8C32,
        0xFF3A86FF, 0xFFFFBE0B, 0xFF9C27B0, 0xFF26A69A,
        0xFFEF5350, 0xFF7CB342, 0xFFAB47BC, 0xFF29B6F6
    )

    fun defaultColorFor(name: String): Long {
        val idx = kotlin.math.abs(GenreNormalizer.normalizeKey(name).hashCode()) % genrePalette.size
        return genrePalette[idx]
    }

    private data class SeedEntry(val name: String, val category: GenreCategory)

    private val rawSeeds = listOf(
        // POPULAR
        SeedEntry("Pop", GenreCategory.POPULAR),
        SeedEntry("Rock", GenreCategory.POPULAR),
        SeedEntry("Hip-Hop", GenreCategory.POPULAR),
        SeedEntry("Rap", GenreCategory.POPULAR),
        SeedEntry("R&B", GenreCategory.POPULAR),
        SeedEntry("Soul", GenreCategory.POPULAR),
        SeedEntry("Jazz", GenreCategory.POPULAR),
        SeedEntry("Electronic", GenreCategory.POPULAR),
        SeedEntry("Dance", GenreCategory.POPULAR),
        SeedEntry("Classical", GenreCategory.POPULAR),
        SeedEntry("Country", GenreCategory.POPULAR),
        SeedEntry("Folk", GenreCategory.POPULAR),
        SeedEntry("Reggae", GenreCategory.POPULAR),
        SeedEntry("Blues", GenreCategory.POPULAR),
        SeedEntry("Metal", GenreCategory.POPULAR),
        SeedEntry("Punk", GenreCategory.POPULAR),
        SeedEntry("Indie", GenreCategory.POPULAR),
        SeedEntry("Alternative", GenreCategory.POPULAR),
        SeedEntry("Gospel", GenreCategory.POPULAR),
        SeedEntry("Funk", GenreCategory.POPULAR),
        SeedEntry("Disco", GenreCategory.POPULAR),
        SeedEntry("Latin", GenreCategory.POPULAR),
        SeedEntry("Afrobeat", GenreCategory.POPULAR),
        SeedEntry("Afrobeats", GenreCategory.POPULAR),
        SeedEntry("Amapiano", GenreCategory.POPULAR),
        SeedEntry("Reggaeton", GenreCategory.POPULAR),
        SeedEntry("K-Pop", GenreCategory.POPULAR),
        SeedEntry("J-Pop", GenreCategory.POPULAR),
        SeedEntry("Soundtrack", GenreCategory.POPULAR),
        SeedEntry("Ambient", GenreCategory.POPULAR),

        // R&B / SOUL
        SeedEntry("Alternative R&B", GenreCategory.RNB_SOUL),
        SeedEntry("Contemporary R&B", GenreCategory.RNB_SOUL),
        SeedEntry("Neo-Soul", GenreCategory.RNB_SOUL),
        SeedEntry("Contemporary Soul", GenreCategory.RNB_SOUL),
        SeedEntry("Quiet Storm", GenreCategory.RNB_SOUL),
        SeedEntry("Funk Soul", GenreCategory.RNB_SOUL),

        // HIP-HOP
        SeedEntry("Conscious Hip-Hop", GenreCategory.HIP_HOP),
        SeedEntry("Experimental Hip-Hop", GenreCategory.HIP_HOP),
        SeedEntry("Jazz Rap", GenreCategory.HIP_HOP),
        SeedEntry("Boom Bap", GenreCategory.HIP_HOP),
        SeedEntry("Trap", GenreCategory.HIP_HOP),
        SeedEntry("Cloud Rap", GenreCategory.HIP_HOP),
        SeedEntry("Alternative Hip-Hop", GenreCategory.HIP_HOP),
        SeedEntry("Underground Hip-Hop", GenreCategory.HIP_HOP),
        SeedEntry("Lo-Fi Hip-Hop", GenreCategory.HIP_HOP),

        // ROCK
        SeedEntry("Alternative Rock", GenreCategory.ROCK),
        SeedEntry("Indie Rock", GenreCategory.ROCK),
        SeedEntry("Psychedelic Rock", GenreCategory.ROCK),
        SeedEntry("Progressive Rock", GenreCategory.ROCK),
        SeedEntry("Post-Rock", GenreCategory.ROCK),
        SeedEntry("Hard Rock", GenreCategory.ROCK),
        SeedEntry("Classic Rock", GenreCategory.ROCK),
        SeedEntry("Shoegaze", GenreCategory.ROCK),
        SeedEntry("Dream Pop", GenreCategory.ROCK),

        // ELECTRONIC
        SeedEntry("House", GenreCategory.ELECTRONIC),
        SeedEntry("Deep House", GenreCategory.ELECTRONIC),
        SeedEntry("Techno", GenreCategory.ELECTRONIC),
        SeedEntry("Trance", GenreCategory.ELECTRONIC),
        SeedEntry("Drum and Bass", GenreCategory.ELECTRONIC),
        SeedEntry("Dubstep", GenreCategory.ELECTRONIC),
        SeedEntry("Ambient Electronic", GenreCategory.ELECTRONIC),
        SeedEntry("IDM", GenreCategory.ELECTRONIC),
        SeedEntry("Synthwave", GenreCategory.ELECTRONIC),
        SeedEntry("Trip-Hop", GenreCategory.ELECTRONIC),

        // JAZZ
        SeedEntry("Bebop", GenreCategory.JAZZ),
        SeedEntry("Modal Jazz", GenreCategory.JAZZ),
        SeedEntry("Jazz Fusion", GenreCategory.JAZZ),
        SeedEntry("Smooth Jazz", GenreCategory.JAZZ),
        SeedEntry("Experimental Jazz", GenreCategory.JAZZ),
        SeedEntry("Afro-Jazz", GenreCategory.JAZZ),

        // AFRICAN MUSIC
        SeedEntry("Ethio-Jazz", GenreCategory.AFRICAN_MUSIC),
        SeedEntry("Ethiopian Traditional", GenreCategory.AFRICAN_MUSIC),
        SeedEntry("Ethiopian Pop", GenreCategory.AFRICAN_MUSIC),
        SeedEntry("Afrobeat", GenreCategory.AFRICAN_MUSIC),
        SeedEntry("Afrobeats", GenreCategory.AFRICAN_MUSIC),
        SeedEntry("Amapiano", GenreCategory.AFRICAN_MUSIC),
        SeedEntry("Highlife", GenreCategory.AFRICAN_MUSIC),
        SeedEntry("Soukous", GenreCategory.AFRICAN_MUSIC),
        SeedEntry("Bongo Flava", GenreCategory.AFRICAN_MUSIC)
    )

    val allPredefined: List<PredefinedGenreSpec> = run {
        val grouped = linkedMapOf<String, MutableList<SeedEntry>>()
        rawSeeds.forEach { entry ->
            val key = GenreNormalizer.normalizeKey(entry.name)
            grouped.getOrPut(key) { mutableListOf() }.add(entry)
        }
        grouped.values.map { entries ->
            val primary = entries.first()
            val cats = entries.map { it.category }.toSet()
            PredefinedGenreSpec(
                name = primary.name,
                primaryCategory = primary.category,
                categories = cats,
                colorHex = defaultColorFor(primary.name)
            )
        }
    }

    private val byNormalized: Map<String, PredefinedGenreSpec> =
        allPredefined.associateBy { GenreNormalizer.normalizeKey(it.name) }

    fun findByNormalized(normalizedKey: String): PredefinedGenreSpec? =
        byNormalized[normalizedKey]

    fun byCategory(category: GenreCategory): List<PredefinedGenreSpec> =
        allPredefined.filter { category in it.categories }

    val browseableCategories: List<GenreCategory> = listOf(
        GenreCategory.POPULAR,
        GenreCategory.RNB_SOUL,
        GenreCategory.HIP_HOP,
        GenreCategory.ROCK,
        GenreCategory.ELECTRONIC,
        GenreCategory.JAZZ,
        GenreCategory.AFRICAN_MUSIC
    )
}
