package com.example.playlists

import com.example.data.database.entity.ListeningSessionEntity
import com.example.data.model.Song
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.concurrent.TimeUnit

@Serializable
enum class RuleMatchMode(val label: String) {
    ALL("Match ALL (AND)"),
    ANY("Match ANY (OR)")
}

@Serializable
data class SmartPlaylistRuleSet(
    val matchMode: RuleMatchMode = RuleMatchMode.ALL,
    val includeGenres: List<String> = emptyList(),
    val excludeGenres: List<String> = emptyList(),
    val includeTags: List<String> = emptyList(),
    val excludeTags: List<String> = emptyList(),
    val artistContains: String = "",
    val albumContains: String = "",
    val minRating: Int = 0,
    val favoritesOnly: Boolean = false,
    val minPlayCount: Int = 0,
    val unplayedOnly: Boolean = false,
    val recentlyPlayedDays: Int? = null,
    val recentlyAddedDays: Int? = null,
    val ratingScale: Int = 10
)

data class SongPlayStats(
    val playCount: Int = 0,
    val lastPlayedAt: Long = 0L
)

object SmartPlaylistEngine {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    fun encode(ruleSet: SmartPlaylistRuleSet): String = json.encodeToString(ruleSet)

    fun decode(raw: String?): SmartPlaylistRuleSet? {
        if (raw.isNullOrBlank()) return null
        return runCatching { json.decodeFromString<SmartPlaylistRuleSet>(raw) }.getOrNull()
    }

    fun rescaleLegacyRuleSetIfNeeded(ruleSet: SmartPlaylistRuleSet, fromFivePointScale: Boolean): SmartPlaylistRuleSet {
        if (!fromFivePointScale) return ruleSet
        val scaledMin = if (ruleSet.minRating in 1..5) ruleSet.minRating * 2 else ruleSet.minRating.coerceIn(0, 10)
        return ruleSet.copy(minRating = scaledMin, ratingScale = 10)
    }

    fun buildPlayStatsMap(sessions: List<ListeningSessionEntity>): Map<Long, SongPlayStats> {
        val grouped = sessions.filter { it.songId != null }.groupBy { it.songId!! }
        return grouped.mapValues { (_, list) ->
            val qualified = list.count { it.completionStatus != ListeningSessionEntity.STATUS_SKIPPED }
                .coerceAtLeast(if (list.isNotEmpty()) 1 else 0)
            val lastPlayed = list.maxOfOrNull { it.sessionStart } ?: 0L
            SongPlayStats(playCount = qualified, lastPlayedAt = lastPlayed)
        }
    }

    fun evaluate(
        ruleSet: SmartPlaylistRuleSet,
        songs: List<Song>,
        playStatsBySongId: Map<Long, SongPlayStats> = emptyMap(),
        nowMs: Long = System.currentTimeMillis()
    ): List<Song> {
        val incGenres = ruleSet.includeGenres.map { it.trim().lowercase() }.filter { it.isNotEmpty() }
        val excGenres = ruleSet.excludeGenres.map { it.trim().lowercase() }.filter { it.isNotEmpty() }.toSet()
        val incTags = ruleSet.includeTags.map { it.trim().removePrefix("#").lowercase() }.filter { it.isNotEmpty() }
        val excTags = ruleSet.excludeTags.map { it.trim().removePrefix("#").lowercase() }.filter { it.isNotEmpty() }.toSet()
        val artistNeedle = ruleSet.artistContains.trim()
        val albumNeedle = ruleSet.albumContains.trim()

        return songs.filter { song ->
            val songGenres = song.genres.map { it.name.trim().lowercase() }.toSet()
            val songTags = song.tags.map { it.name.trim().lowercase() }.toSet()

            // Exclusions always apply (AND NOT ...)
            if (excGenres.isNotEmpty() && songGenres.any { it in excGenres }) return@filter false
            if (excTags.isNotEmpty() && songTags.any { it in excTags }) return@filter false

            val checks = mutableListOf<Boolean>()
            val stats = playStatsBySongId[song.id] ?: SongPlayStats()

            if (incGenres.isNotEmpty()) {
                checks += if (ruleSet.matchMode == RuleMatchMode.ALL) {
                    incGenres.all { it in songGenres }
                } else {
                    incGenres.any { it in songGenres }
                }
            }
            if (incTags.isNotEmpty()) {
                checks += if (ruleSet.matchMode == RuleMatchMode.ALL) {
                    incTags.all { it in songTags }
                } else {
                    incTags.any { it in songTags }
                }
            }
            if (artistNeedle.isNotEmpty()) {
                checks += (song.artist.contains(artistNeedle, ignoreCase = true) ||
                    song.albumArtist.contains(artistNeedle, ignoreCase = true) ||
                    song.artistCredits.any { it.name.contains(artistNeedle, ignoreCase = true) })
            }
            if (albumNeedle.isNotEmpty()) {
                checks += song.album.contains(albumNeedle, ignoreCase = true)
            }
            if (ruleSet.minRating > 0) {
                checks += (song.rating >= ruleSet.minRating)
            }
            if (ruleSet.favoritesOnly) {
                checks += song.isFavorite
            }
            if (ruleSet.minPlayCount > 0) {
                checks += (stats.playCount >= ruleSet.minPlayCount)
            }
            if (ruleSet.unplayedOnly) {
                checks += (stats.playCount == 0)
            }
            ruleSet.recentlyPlayedDays?.takeIf { it > 0 }?.let { days ->
                val cutoff = nowMs - TimeUnit.DAYS.toMillis(days.toLong())
                checks += (stats.lastPlayedAt >= cutoff && stats.playCount > 0)
            }
            ruleSet.recentlyAddedDays?.takeIf { it > 0 }?.let { days ->
                val cutoff = nowMs - TimeUnit.DAYS.toMillis(days.toLong())
                checks += (song.dateAdded >= cutoff)
            }

            if (checks.isEmpty()) {
                excGenres.isNotEmpty() || excTags.isNotEmpty()
            } else {
                when (ruleSet.matchMode) {
                    RuleMatchMode.ALL -> checks.all { it }
                    RuleMatchMode.ANY -> checks.any { it }
                }
            }
        }
    }

    fun describeRuleSet(ruleSet: SmartPlaylistRuleSet): String {
        val parts = mutableListOf<String>()
        if (ruleSet.includeGenres.isNotEmpty()) parts += "Genres: ${ruleSet.includeGenres.joinToString(", ")}"
        if (ruleSet.includeTags.isNotEmpty()) parts += ruleSet.includeTags.joinToString(" ") { "#$it" }
        if (ruleSet.favoritesOnly) parts += "Favorites"
        if (ruleSet.minRating > 0) parts += "${ruleSet.minRating}/10+"
        if (ruleSet.minPlayCount > 0) parts += "${ruleSet.minPlayCount}+ plays"
        if (ruleSet.unplayedOnly) parts += "Unplayed"
        ruleSet.recentlyPlayedDays?.let { parts += "Played ≤${it}d" }
        ruleSet.recentlyAddedDays?.let { parts += "Added ≤${it}d" }
        if (ruleSet.artistContains.isNotBlank()) parts += "Artist~${ruleSet.artistContains}"
        if (ruleSet.albumContains.isNotBlank()) parts += "Album~${ruleSet.albumContains}"
        if (ruleSet.excludeGenres.isNotEmpty()) parts += "No ${ruleSet.excludeGenres.joinToString("/")}"
        if (ruleSet.excludeTags.isNotEmpty()) parts += ruleSet.excludeTags.joinToString(" ") { "-#$it" }
        return if (parts.isEmpty()) "Custom smart rule" else parts.joinToString(" · ")
    }
}
