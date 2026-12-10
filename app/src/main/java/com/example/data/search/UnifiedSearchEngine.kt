package com.example.data.search

import androidx.compose.runtime.Immutable
import com.example.artists.ArtistCreditResolver
import com.example.data.database.entity.GenreEntity
import com.example.data.database.entity.JournalEntryEntity
import com.example.data.database.entity.SongLyricsEntity
import com.example.data.database.entity.TagEntity
import com.example.data.model.PlaylistModel
import com.example.data.model.Song

@Immutable
data class AlbumSearchHit(
    val albumName: String,
    val artistName: String,
    val artworkPath: String?,
    val songs: List<Song>
)

@Immutable
data class ArtistSearchHit(
    val artistName: String,
    val albumCount: Int,
    val songs: List<Song>
)

@Immutable
data class LyricsSearchHit(
    val song: Song,
    val snippet: String
)

@Immutable
data class UnifiedSearchResults(
    val query: String = "",
    val tracks: List<Song> = emptyList(),
    val albums: List<AlbumSearchHit> = emptyList(),
    val artists: List<ArtistSearchHit> = emptyList(),
    val playlists: List<PlaylistModel> = emptyList(),
    val genres: List<GenreEntity> = emptyList(),
    val tags: List<TagEntity> = emptyList(),
    val lyricsMatches: List<LyricsSearchHit> = emptyList(),
    val journalMatches: List<JournalEntryEntity> = emptyList()
) {
    val totalCount: Int
        get() = tracks.size + albums.size + artists.size + playlists.size +
            genres.size + tags.size + lyricsMatches.size + journalMatches.size
}

object UnifiedSearchEngine {

    private val lrcTimestampRegex = Regex("""\[\d{1,2}:\d{2}(?:[.:]\d{1,3})?\]""")

    fun search(
        query: String,
        songs: List<Song>,
        playlists: List<PlaylistModel>,
        genres: List<GenreEntity>,
        tags: List<TagEntity>,
        lyrics: List<SongLyricsEntity>,
        journalEntries: List<JournalEntryEntity>
    ): UnifiedSearchResults {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return UnifiedSearchResults(query = "")

        val normalizedTagQuery = trimmed.removePrefix("#")
        val songsById = songs.associateBy { it.id }

        val trackMatches = songs.mapNotNull { song ->
            val creditScore = ArtistCreditResolver.creditsForSong(song)
                .maxOfOrNull { matchScore(it.name, trimmed) } ?: 0
            val score = maxOf(
                matchScore(song.title, trimmed) * 3,
                maxOf(matchScore(song.artist, trimmed), creditScore) * 2,
                matchScore(song.album, trimmed) * 2,
                matchScore(song.fileName, trimmed),
                song.genres.maxOfOrNull { matchScore(it.name, trimmed) } ?: 0,
                song.tags.maxOfOrNull { matchScore(it.name, normalizedTagQuery) } ?: 0
            )
            if (score > 0) song to score else null
        }.sortedWith(compareByDescending<Pair<Song, Int>> { it.second }.thenBy { it.first.title.lowercase() })
            .map { it.first }

        val albumMatches = songs.groupBy { it.album }
            .filterKeys { it.contains(trimmed, ignoreCase = true) }
            .map { (albumName, grp) ->
                AlbumSearchHit(
                    albumName = albumName,
                    artistName = grp.firstOrNull()?.albumArtist ?: "Unknown Artist",
                    artworkPath = grp.firstOrNull { it.artworkPath != null }?.artworkPath,
                    songs = grp.sortedWith(compareBy<Song> { it.trackNumber }.thenBy { it.title.lowercase() })
                )
            }
            .sortedByDescending { matchScore(it.albumName, trimmed) }

        val artistAccumulator = LinkedHashMap<String, Pair<String, MutableList<Song>>>()
        songs.forEach { song ->
            ArtistCreditResolver.creditsForSong(song)
                .distinctBy { it.normalizedKey }
                .forEach { credit ->
                    val entry = artistAccumulator.getOrPut(credit.normalizedKey) {
                        credit.name to mutableListOf()
                    }
                    entry.second += song
                }
        }
        val artistMatches = artistAccumulator.values
            .filter { (name, _) -> name.contains(trimmed, ignoreCase = true) }
            .map { (artistName, grp) ->
                val distinctSongs = grp.distinctBy { it.id }.sortedBy { it.title.lowercase() }
                ArtistSearchHit(
                    artistName = artistName,
                    albumCount = distinctSongs.map { it.album }.distinct().size,
                    songs = distinctSongs
                )
            }
            .sortedByDescending { matchScore(it.artistName, trimmed) }

        val playlistMatches = playlists.filter { pl ->
            pl.entity.name.contains(trimmed, ignoreCase = true) ||
                pl.entity.description.contains(trimmed, ignoreCase = true)
        }.sortedByDescending { matchScore(it.entity.name, trimmed) }

        val genreMatches = genres.filter { g ->
            g.name.contains(trimmed, ignoreCase = true)
        }.sortedByDescending { matchScore(it.name, trimmed) }

        val tagMatches = tags.filter { t ->
            normalizedTagQuery.isNotBlank() &&
                (t.name.contains(normalizedTagQuery, ignoreCase = true) ||
                    "#${t.name}".contains(trimmed, ignoreCase = true))
        }.sortedByDescending { matchScore(it.name, normalizedTagQuery) }

        val lyricsMatches = lyrics.mapNotNull { entry ->
            if (entry.sourceType == SongLyricsEntity.SOURCE_NONE) return@mapNotNull null
            val text = entry.lyricsText?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val song = songsById[entry.songId] ?: return@mapNotNull null
            val snippet = extractLyricsSnippet(text, trimmed) ?: return@mapNotNull null
            LyricsSearchHit(song = song, snippet = snippet)
        }.sortedBy { it.song.title.lowercase() }

        val journalMatches = journalEntries.filter { entry ->
            entry.title.contains(trimmed, ignoreCase = true) ||
                entry.content.contains(trimmed, ignoreCase = true) ||
                (entry.mood?.contains(trimmed, ignoreCase = true) == true) ||
                (entry.songTitleSnapshot?.contains(trimmed, ignoreCase = true) == true) ||
                (entry.artistSnapshot?.contains(trimmed, ignoreCase = true) == true) ||
                entry.tagsCsv.contains(normalizedTagQuery, ignoreCase = true)
        }.sortedByDescending { it.createdAt }

        return UnifiedSearchResults(
            query = trimmed,
            tracks = trackMatches,
            albums = albumMatches,
            artists = artistMatches,
            playlists = playlistMatches,
            genres = genreMatches,
            tags = tagMatches,
            lyricsMatches = lyricsMatches,
            journalMatches = journalMatches
        )
    }

    fun extractLyricsSnippet(rawLyrics: String, query: String): String? {
        if (query.isBlank()) return null
        val cleanedLines = rawLyrics.lineSequence()
            .map { line -> lrcTimestampRegex.replace(line, "").trim() }
            .filter { it.isNotBlank() && !it.startsWith("[ti:", true) && !it.startsWith("[ar:", true) && !it.startsWith("[al:", true) }
        val hit = cleanedLines.firstOrNull { it.contains(query, ignoreCase = true) } ?: return null
        return if (hit.length <= 120) hit else hit.take(117).trimEnd() + "..."
    }

    private fun matchScore(candidate: String, query: String): Int {
        if (candidate.isBlank() || query.isBlank()) return 0
        if (candidate.equals(query, ignoreCase = true)) return 100
        if (candidate.startsWith(query, ignoreCase = true)) return 75
        val idx = candidate.indexOf(query, ignoreCase = true)
        if (idx < 0) return 0
        val atWordBoundary = idx > 0 && !candidate[idx - 1].isLetterOrDigit()
        return if (atWordBoundary) 50 else 25
    }
}
