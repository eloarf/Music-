package com.example.analytics

import com.example.data.model.Song
import kotlin.math.abs

enum class DuplicateMatchKind(val label: String) {
    EXACT_HASH("Exact Content Hash"),
    TITLE_ARTIST("Matching Title & Artist"),
    ALTERNATE_VERSION("Alternate Version / Edition")
}

data class DuplicateGroup(
    val groupKey: String,
    val title: String,
    val subtitle: String,
    val matchKind: DuplicateMatchKind,
    val songs: List<Song>
)

data class DuplicateScanReport(
    val exactAndLikelyDuplicates: List<DuplicateGroup> = emptyList(),
    val alternateVersions: List<DuplicateGroup> = emptyList()
)

object DuplicateDetector {

    private val versionMarkers = listOf(
        "remaster", "remastered", "live", "acoustic", "deluxe", "instrumental",
        "demo", "radio edit", "edit", "remix", "extended", "dub", "version",
        "mono", "stereo", "unplugged", "bonus", "reissue", "clean", "explicit",
        "sped up", "slowed"
    )

    private val bracketPattern = Regex("""\(([^)]*)\)|\[([^]]*)]""")
    private val trailingDashSuffix = Regex("""\s+-\s+(.+)$""")

    fun detect(songs: List<Song>): DuplicateScanReport {
        val available = songs.filter { it.isAvailable }
        val exactGroups = mutableListOf<DuplicateGroup>()
        val exactSongIds = mutableSetOf<Long>()

        // 1. Exact SHA-256 content hash matches
        available
            .filter { !it.contentHash.isNullOrBlank() }
            .groupBy { it.contentHash!! }
            .values
            .filter { it.size > 1 }
            .forEach { grp ->
                val sorted = grp.sortedBy { it.dateAdded }
                sorted.forEach { exactSongIds.add(it.id) }
                val first = sorted.first()
                exactGroups += DuplicateGroup(
                    groupKey = "hash_${first.contentHash}",
                    title = first.title,
                    subtitle = "${first.artist} · Identical file bytes (${sorted.size} copies)",
                    matchKind = DuplicateMatchKind.EXACT_HASH,
                    songs = sorted
                )
            }

        // 2. Remaining tracks grouped by normalized baseTitle + normalized artist
        val remaining = available.filter { it.id !in exactSongIds }
        val likelyGroups = mutableListOf<DuplicateGroup>()
        val versionGroups = mutableListOf<DuplicateGroup>()

        remaining
            .groupBy { normalizeBaseTitle(it.title) to normalizeText(it.artist) }
            .filterKeys { (baseTitle, artist) -> baseTitle.isNotBlank() && artist.isNotBlank() }
            .values
            .filter { it.size > 1 }
            .forEach { grp ->
                val sorted = grp.sortedByDescending { it.fileSizeBytes }
                val editionSignatures = sorted.map { extractEditionTokens(it.title) }.distinct()
                val durationSpread = (sorted.maxOf { it.durationMs } - sorted.minOf { it.durationMs })

                val first = sorted.first()
                if (editionSignatures.size > 1 || (durationSpread > 15_000L && editionSignatures.any { it.isNotEmpty() })) {
                    versionGroups += DuplicateGroup(
                        groupKey = "ver_${normalizeBaseTitle(first.title)}_${normalizeText(first.artist)}",
                        title = first.title,
                        subtitle = "${first.artist} · Distinct editions/remasters (${sorted.size})",
                        matchKind = DuplicateMatchKind.ALTERNATE_VERSION,
                        songs = sorted
                    )
                } else {
                    likelyGroups += DuplicateGroup(
                        groupKey = "ta_${normalizeBaseTitle(first.title)}_${normalizeText(first.artist)}",
                        title = first.title,
                        subtitle = "${first.artist} · ${sorted.size} copies (${sorted.joinToString("/") { it.audioFormat }})",
                        matchKind = DuplicateMatchKind.TITLE_ARTIST,
                        songs = sorted
                    )
                }
            }

        return DuplicateScanReport(
            exactAndLikelyDuplicates = exactGroups + likelyGroups,
            alternateVersions = versionGroups
        )
    }

    internal fun extractEditionTokens(title: String): Set<String> {
        val found = mutableSetOf<String>()
        val lower = title.lowercase()
        bracketPattern.findAll(lower).forEach { match ->
            val inside = (match.groupValues[1].ifBlank { match.groupValues[2] }).trim()
            versionMarkers.forEach { marker ->
                if (inside.contains(marker)) found += marker
            }
        }
        trailingDashSuffix.find(lower)?.let { match ->
            val tail = match.groupValues[1].trim()
            versionMarkers.forEach { marker ->
                if (tail.contains(marker)) found += marker
            }
        }
        return found
    }

    internal fun normalizeBaseTitle(title: String): String {
        var cleaned = title.lowercase().trim()
        cleaned = bracketPattern.replace(cleaned) { match ->
            val inside = (match.groupValues[1].ifBlank { match.groupValues[2] }).lowercase()
            if (versionMarkers.any { inside.contains(it) }) "" else match.value
        }
        val dashMatch = trailingDashSuffix.find(cleaned)
        if (dashMatch != null && versionMarkers.any { dashMatch.groupValues[1].contains(it) }) {
            cleaned = cleaned.substring(0, dashMatch.range.first)
        }
        return normalizeText(cleaned)
    }

    private fun normalizeText(input: String): String =
        input.lowercase()
            .replace(Regex("[^a-z0-9\\s]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
}
