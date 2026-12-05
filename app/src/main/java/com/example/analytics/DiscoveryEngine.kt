package com.example.analytics

import com.example.data.database.entity.ListeningSessionEntity
import com.example.data.model.Song
import java.util.concurrent.TimeUnit

data class DiscoverySnapshot(
    val rediscover: List<Song> = emptyList(),
    val mostPlayedThisWeek: List<Song> = emptyList(),
    val forgottenFavorites: List<Song> = emptyList(),
    val neverPlayed: List<Song> = emptyList(),
    val missingGenre: List<Song> = emptyList(),
    val missingArtwork: List<Song> = emptyList(),
    val missingLyrics: List<Song> = emptyList(),
    val unratedTracks: List<Song> = emptyList()
)

object DiscoveryEngine {

    fun buildDiscoverySnapshot(
        songs: List<Song>,
        sessions: List<ListeningSessionEntity>,
        lyricsSongIds: Set<Long> = emptySet(),
        nowMs: Long = System.currentTimeMillis()
    ): DiscoverySnapshot {
        val availableSongs = songs.filter { it.isAvailable }
        val songSessions = sessions.filter { it.songId != null }.groupBy { it.songId!! }

        val fourteenDaysAgo = nowMs - TimeUnit.DAYS.toMillis(14)
        val sevenDaysAgo = nowMs - TimeUnit.DAYS.toMillis(7)

        val lastPlayedMap: Map<Long, Long> = songSessions.mapValues { (_, list) ->
            list.maxOfOrNull { it.sessionStart } ?: 0L
        }

        // Rediscover: songs played before, ideally dormant > 14 days (fallback to oldest-played if none > 14d)
        val playedSongs = availableSongs.filter { (lastPlayedMap[it.id] ?: 0L) > 0L }
        val dormant = playedSongs
            .filter { (lastPlayedMap[it.id] ?: Long.MAX_VALUE) < fourteenDaysAgo }
            .sortedBy { lastPlayedMap[it.id] ?: 0L }
        val rediscover = (if (dormant.isNotEmpty()) dormant else playedSongs.sortedBy { lastPlayedMap[it.id] ?: 0L })
            .take(15)

        // Most played this week
        val weekCounts = sessions
            .filter { it.songId != null && it.sessionStart >= sevenDaysAgo }
            .groupBy { it.songId!! }
            .mapValues { (_, grp) -> grp.sumOf { it.actualListenedMs } }
        val songsById = availableSongs.associateBy { it.id }
        val mostPlayedThisWeek = weekCounts.entries
            .sortedByDescending { it.value }
            .mapNotNull { songsById[it.key] }
            .take(15)

        // Forgotten favorites: favorite or >=4 stars, not played in 14+ days (or never played)
        val forgottenFavorites = availableSongs
            .filter { song ->
                (song.isFavorite || song.rating >= 4) &&
                    (lastPlayedMap[song.id] ?: 0L) < fourteenDaysAgo
            }
            .sortedWith(
                compareByDescending<Song> { it.isFavorite }
                    .thenByDescending { it.rating }
                    .thenBy { lastPlayedMap[it.id] ?: 0L }
            )
            .take(20)

        // Never played
        val neverPlayed = availableSongs
            .filter { (songSessions[it.id]?.isEmpty() != false) }
            .sortedByDescending { it.dateAdded }

        // Missing metadata helpers
        val missingGenre = availableSongs.filter { it.genres.isEmpty() }
        val missingArtwork = availableSongs.filter { it.artworkPath.isNullOrBlank() }
        val missingLyrics = availableSongs.filter { it.id !in lyricsSongIds }
        val unratedTracks = availableSongs.filter { it.rating == 0 }

        return DiscoverySnapshot(
            rediscover = rediscover,
            mostPlayedThisWeek = mostPlayedThisWeek,
            forgottenFavorites = forgottenFavorites,
            neverPlayed = neverPlayed,
            missingGenre = missingGenre,
            missingArtwork = missingArtwork,
            missingLyrics = missingLyrics,
            unratedTracks = unratedTracks
        )
    }
}
