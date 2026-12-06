package com.example.data.model

import androidx.compose.runtime.Immutable
import com.example.data.database.entity.GenreEntity
import com.example.data.database.entity.ListeningSessionEntity
import com.example.data.database.entity.PlaylistEntity
import com.example.data.database.entity.SongEntity
import com.example.data.database.entity.TagEntity
import com.example.themes.NowPlayingStyle
import kotlinx.serialization.Serializable

object HomeSections {
    const val CONTINUE_LISTENING = "continue_listening"
    const val RECENTLY_PLAYED = "recently_played"
    const val FAVORITES = "favorites"
    const val RECENTLY_ADDED = "recently_added"
    const val MY_PLAYLISTS = "my_playlists"
    const val REDISCOVER = "rediscover"
    const val RECENT_JOURNAL = "recent_journal"
    const val HASHTAG_MIXES = "hashtag_mixes"

    val DEFAULT_ORDER: List<String> = listOf(
        CONTINUE_LISTENING,
        RECENTLY_PLAYED,
        FAVORITES,
        RECENTLY_ADDED,
        MY_PLAYLISTS,
        REDISCOVER,
        RECENT_JOURNAL,
        HASHTAG_MIXES
    )

    fun labelFor(id: String): String = when (id) {
        CONTINUE_LISTENING -> "Continue Listening"
        RECENTLY_PLAYED -> "Recently Played"
        FAVORITES -> "Favourite Songs"
        RECENTLY_ADDED -> "Recently Added"
        MY_PLAYLISTS -> "My Playlists"
        REDISCOVER -> "Rediscover"
        RECENT_JOURNAL -> "Recent Journal Entries"
        HASHTAG_MIXES -> "Hashtag Mixes"
        else -> id
    }
}

@Immutable
data class Song(
    val id: Long,
    val audioUri: String,
    val fileName: String,
    val title: String,
    val artist: String,
    val albumArtist: String,
    val album: String,
    val trackNumber: Int,
    val durationMs: Long,
    val year: Int,
    val artworkPath: String?,
    val fileSizeBytes: Long,
    val dateAdded: Long,
    val lastModified: Long,
    val audioFormat: String,
    val contentHash: String?,
    val isAvailable: Boolean,
    val sourceType: String,
    val genresEditedByUser: Boolean = false,
    val metadataEditedByUser: Boolean = false,
    val rating: Int = 0,
    val isFavorite: Boolean = false,
    val tags: List<TagEntity> = emptyList(),
    val genres: List<GenreEntity> = emptyList()
)

fun SongEntity.toDomain(
    tags: List<TagEntity> = emptyList(),
    genres: List<GenreEntity> = emptyList()
): Song = Song(
    id = id,
    audioUri = audioUri,
    fileName = fileName,
    title = title,
    artist = artist,
    albumArtist = albumArtist,
    album = album,
    trackNumber = trackNumber,
    durationMs = durationMs,
    year = year,
    artworkPath = artworkPath,
    fileSizeBytes = fileSizeBytes,
    dateAdded = dateAdded,
    lastModified = lastModified,
    audioFormat = audioFormat,
    contentHash = contentHash,
    isAvailable = isAvailable,
    sourceType = sourceType,
    genresEditedByUser = genresEditedByUser,
    metadataEditedByUser = metadataEditedByUser,
    rating = rating,
    isFavorite = isFavorite,
    tags = tags,
    genres = genres
)

@Immutable
data class PlaylistModel(
    val entity: PlaylistEntity,
    val songCount: Int,
    val previewArtworkPath: String? = null
) {
    val id: Long get() = entity.id
    val name: String get() = entity.name
    val description: String get() = entity.description
    val isSmart: Boolean
        get() = entity.playlistType == PlaylistEntity.TYPE_SMART_TAG ||
            entity.playlistType == PlaylistEntity.TYPE_SMART_RULES
    val isRuleSmart: Boolean
        get() = entity.playlistType == PlaylistEntity.TYPE_SMART_RULES
    val smartTags: List<String>
        get() = entity.smartTagQuery
            ?.split(",")
            ?.map { it.trim().removePrefix("#").lowercase() }
            ?.filter { it.isNotEmpty() }
            ?: emptyList()
}

@Serializable
enum class RepeatModePref {
    OFF, ALL, ONE
}

enum class LibrarySortOption(val label: String) {
    TITLE("Title A–Z"),
    ARTIST("Artist"),
    ALBUM("Album"),
    RECENTLY_ADDED("Recently Added"),
    DURATION("Duration")
}

@Immutable
@Serializable
data class UserSettings(
    val activeThemeId: String = "minimal_obsidian",
    val shuffleEnabled: Boolean = false,
    val repeatMode: RepeatModePref = RepeatModePref.OFF,
    val playbackSpeed: Float = 1.0f,
    val pauseOnAudioFocusLoss: Boolean = true,
    val gaplessPlayback: Boolean = true,
    val minScanDurationSec: Int = 5,
    val autoScanOnLaunch: Boolean = true,
    val showUnavailableTracks: Boolean = true,
    val qualifiedPlayMinSeconds: Int = 30,
    val trackListeningHistory: Boolean = true,
    val safFolderUris: Set<String> = emptySet(),
    val nowPlayingStyleOverride: NowPlayingStyle? = null,
    val nowPlayingArtworkBackground: Boolean = false,
    val homeSectionsOrder: List<String> = HomeSections.DEFAULT_ORDER,
    val hiddenHomeSections: Set<String> = emptySet()
)

@Immutable
@Serializable
data class PlaybackResumeSnapshot(
    val songIds: List<Long> = emptyList(),
    val currentIndex: Int = 0,
    val positionMs: Long = 0L,
    val source: String = "LIBRARY"
)

@Immutable
data class GenreAnalyticsStat(
    val name: String,
    val colorHex: Long,
    val totalMs: Long,
    val percentage: Double,
    val playCount: Int,
    val attributedSessions: Double,
    val uniqueSongCount: Int,
    val isUnclassified: Boolean = false
)

@Immutable
data class GenreTrendPoint(
    val bucketKey: String,
    val label: String,
    val totalMs: Long,
    val percentage: Double
)

@Immutable
data class GenreTrendSeries(
    val genreName: String,
    val colorHex: Long,
    val isUnclassified: Boolean = false,
    val points: List<GenreTrendPoint>
)

@Immutable
data class GenrePeriodDistribution(
    val periodKey: String,
    val periodLabel: String,
    val totalMs: Long,
    val breakdown: List<GenreAnalyticsStat>
)

@Immutable
data class ListeningStatsSummary(
    val totalListenedMs: Long = 0L,
    val qualifiedPlays: Int = 0,
    val totalSessions: Int = 0,
    val completedSessions: Int = 0,
    val skippedSessions: Int = 0,
    val uniqueSongs: Int = 0,
    val uniqueArtists: Int = 0,
    val currentStreakDays: Int = 0,
    val topSongs: List<TopEntityStat> = emptyList(),
    val topArtists: List<TopEntityStat> = emptyList(),
    val topAlbums: List<TopEntityStat> = emptyList(),
    val topGenres: List<TopEntityStat> = emptyList(),
    val genreBreakdown: List<GenreAnalyticsStat> = emptyList(),
    val genreTrendLabels: List<String> = emptyList(),
    val genreTrends: List<GenreTrendSeries> = emptyList(),
    val monthlyGenreDistributions: List<GenrePeriodDistribution> = emptyList(),
    val yearlyGenreDistributions: List<GenrePeriodDistribution> = emptyList(),
    val dailyBars: List<DailyStatPoint> = emptyList(),
    val hourlyMinutes: List<Long> = List(24) { 0L },
    val weekdayMinutes: List<Long> = List(7) { 0L },
    val recentSessions: List<ListeningSessionEntity> = emptyList()
)

@Immutable
data class TopEntityStat(
    val name: String,
    val subtitle: String = "",
    val playCount: Int,
    val totalMs: Long,
    val artworkPath: String? = null,
    val songId: Long? = null
)

@Immutable
data class DailyStatPoint(
    val dateKey: String,
    val label: String,
    val totalMs: Long,
    val playCount: Int
)
