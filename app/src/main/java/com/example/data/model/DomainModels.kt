package com.example.data.model

import androidx.compose.runtime.Immutable
import com.example.artists.SongArtistCredit
import com.example.data.database.entity.ArtistEntity
import com.example.data.database.entity.GenreEntity
import com.example.data.database.entity.ListeningSessionEntity
import com.example.data.database.entity.PlaylistEntity
import com.example.data.database.entity.SongEntity
import com.example.data.database.entity.TagEntity
import com.example.playback.SmartShuffleMode
import com.example.themes.NowPlayingStyle
import kotlinx.serialization.Serializable

object HomeSections {
    const val CONTEXTUAL_SUGGESTIONS = "contextual_suggestions"
    const val MOOD_MIXES = "mood_mixes"
    const val CONTINUE_LISTENING = "continue_listening"
    const val MOST_LISTENED_PLAYLISTS = "most_listened_playlists"
    const val RECENTLY_PLAYED = "recently_played"
    const val FAVORITES = "favorites"
    const val RECENTLY_ADDED = "recently_added"
    const val MY_PLAYLISTS = "my_playlists"
    const val GLANCE_STATS = "glance_stats"
    const val GENRE_SHORTCUTS = "genre_shortcuts"
    const val REDISCOVER = "rediscover"
    const val RECENT_JOURNAL = "recent_journal"
    const val HASHTAG_MIXES = "hashtag_mixes"

    val DEFAULT_ORDER: List<String> = listOf(
        CONTINUE_LISTENING,
        CONTEXTUAL_SUGGESTIONS,
        MOOD_MIXES,
        MOST_LISTENED_PLAYLISTS,
        RECENTLY_PLAYED,
        FAVORITES,
        MY_PLAYLISTS,
        RECENTLY_ADDED,
        GLANCE_STATS,
        GENRE_SHORTCUTS,
        REDISCOVER,
        RECENT_JOURNAL,
        HASHTAG_MIXES
    )

    fun labelFor(id: String): String = when (id) {
        CONTEXTUAL_SUGGESTIONS -> "For Right Now"
        MOOD_MIXES -> "Mood Mixes"
        CONTINUE_LISTENING -> "Continue Listening"
        MOST_LISTENED_PLAYLISTS -> "Most-Listened Playlists"
        RECENTLY_PLAYED -> "Recently Played"
        FAVORITES -> "Favourite Music"
        RECENTLY_ADDED -> "Recently Added"
        MY_PLAYLISTS -> "Your Playlists"
        GLANCE_STATS -> "Listening at a Glance"
        GENRE_SHORTCUTS -> "Genres & Mood Shortcuts"
        REDISCOVER -> "Rediscover & Archive"
        RECENT_JOURNAL -> "Recent Journal Entries"
        HASHTAG_MIXES -> "Hashtag Mixes"
        else -> id
    }
}

@Serializable
enum class HomeLayoutDensity(val label: String) {
    COMPACT("Compact"),
    SPACIOUS("Spacious")
}

@Serializable
enum class GlanceStatMetric(val label: String) {
    TIME_TODAY("Time Today"),
    TIME_WEEK("Time This Week"),
    SONGS_TODAY("Songs Today"),
    TOP_ARTIST_WEEK("Top Artist (7d)"),
    TOP_GENRE_MONTH("Top Genre (30d)"),
    CURRENT_STREAK("Streak"),
    UNIQUE_SONGS_MONTH("Unique Songs (30d)");

    companion object {
        val DEFAULT_NAMES: Set<String> = setOf(
            TIME_TODAY.name,
            TIME_WEEK.name,
            TOP_ARTIST_WEEK.name,
            CURRENT_STREAK.name
        )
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
    val folderPath: String = "",
    val artistsEditedByUser: Boolean = false,
    val isArtistCreditAmbiguous: Boolean = false,
    val tags: List<TagEntity> = emptyList(),
    val genres: List<GenreEntity> = emptyList(),
    val artists: List<ArtistEntity> = emptyList(),
    val artistCredits: List<SongArtistCredit> = emptyList()
)

fun SongEntity.toDomain(
    tags: List<TagEntity> = emptyList(),
    genres: List<GenreEntity> = emptyList(),
    artists: List<ArtistEntity> = emptyList(),
    artistCredits: List<SongArtistCredit> = emptyList()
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
    folderPath = folderPath,
    artistsEditedByUser = artistsEditedByUser,
    isArtistCreditAmbiguous = isArtistCreditAmbiguous,
    tags = tags,
    genres = genres,
    artists = artists,
    artistCredits = artistCredits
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

@Immutable
data class PlaylistListeningStat(
    val playlist: PlaylistModel,
    val totalListenedMs: Long,
    val qualifiedPlays: Int,
    val totalSessions: Int,
    val lastPlayedMs: Long
)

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
    val hiddenHomeSections: Set<String> = emptySet(),
    val homeLayoutDensity: HomeLayoutDensity = HomeLayoutDensity.SPACIOUS,
    val homePlaylistCardCount: Int = 8,
    val homeGlanceMetrics: Set<String> = GlanceStatMetric.DEFAULT_NAMES,
    val hasSeenQueueGestureHint: Boolean = false,
    val excludedFolderPaths: Set<String> = emptySet(),
    val ignoreNomediaFolders: Boolean = true,
    val recentSearchQueries: List<String> = emptyList(),
    val eqEnabled: Boolean = false,
    val eqPresetName: String = "Flat",
    val eqBandLevelsMb: List<Int> = emptyList(),
    val bassBoostStrength: Int = 0,
    val loudnessGainMb: Int = 0,
    val sleepTimerFadeOutEnabled: Boolean = true,
    val smartShuffleMode: SmartShuffleMode = SmartShuffleMode.BALANCED
)

@Immutable
@Serializable
data class PlaybackResumeSnapshot(
    val songIds: List<Long> = emptyList(),
    val currentIndex: Int = 0,
    val positionMs: Long = 0L,
    val source: String = "LIBRARY",
    val sourceType: String = ListeningSessionEntity.SOURCE_LIBRARY,
    val sourcePlaylistId: Long? = null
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
