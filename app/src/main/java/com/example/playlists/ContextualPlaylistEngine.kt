package com.example.playlists

import androidx.compose.runtime.Immutable
import com.example.data.database.entity.ListeningSessionEntity
import com.example.data.model.Song
import java.util.Calendar
import java.util.TimeZone

enum class TimeWindowContext(
    val id: String,
    val titlePrefix: String,
    val label: String,
    val hours: Set<Int>
) {
    MORNING(
        id = "morning",
        titlePrefix = "Morning",
        label = "Morning (5 AM – 11 AM)",
        hours = (5..11).toSet()
    ),
    AFTERNOON(
        id = "afternoon",
        titlePrefix = "Afternoon",
        label = "Afternoon (12 PM – 4 PM)",
        hours = (12..16).toSet()
    ),
    EVENING(
        id = "evening",
        titlePrefix = "Evening",
        label = "Evening (5 PM – 9 PM)",
        hours = (17..21).toSet()
    ),
    LATE_NIGHT(
        id = "late_night",
        titlePrefix = "Late Night",
        label = "Late Night (10 PM – 4 AM)",
        hours = setOf(22, 23, 0, 1, 2, 3, 4)
    );

    companion object {
        fun fromHour(hour: Int): TimeWindowContext = when (hour.coerceIn(0, 23)) {
            in 5..11 -> MORNING
            in 12..16 -> AFTERNOON
            in 17..21 -> EVENING
            else -> LATE_NIGHT
        }
    }
}

@Immutable
data class ContextualPlaylistSuggestion(
    val id: String,
    val title: String,
    val subtitle: String,
    val reason: String,
    val windowLabel: String,
    val songs: List<Song>,
    val ruleHint: SmartPlaylistRuleSet? = null
)

object ContextualPlaylistEngine {

    private const val DAY_MS = 86_400_000L

    fun generateSuggestions(
        songs: List<Song>,
        sessions: List<ListeningSessionEntity>,
        nowMs: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault()
    ): List<ContextualPlaylistSuggestion> {
        val available = songs.filter { it.isAvailable }
        if (available.isEmpty()) return emptyList()

        val cal = Calendar.getInstance(timeZone).apply { timeInMillis = nowMs }
        val currentHour = cal.get(Calendar.HOUR_OF_DAY)
        val dayOfWeek = cal.get(Calendar.DAY_OF_WEEK)
        val isWeekend = dayOfWeek == Calendar.SATURDAY || dayOfWeek == Calendar.SUNDAY
        val window = TimeWindowContext.fromHour(currentHour)
        val windowHours = window.hours
        val songsById = available.associateBy { it.id }

        val windowSessions = sessions.filter { s ->
            val h = if (s.localStartHour in 0..23) {
                s.localStartHour
            } else {
                Calendar.getInstance(timeZone).apply { timeInMillis = s.sessionStart }.get(Calendar.HOUR_OF_DAY)
            }
            h in windowHours
        }

        val playsBySongInWindow = HashMap<Long, Int>()
        val qualifiedTotalBySong = HashMap<Long, Int>()
        val lastPlayedBySong = HashMap<Long, Long>()

        sessions.forEach { s ->
            val sid = s.songId ?: return@forEach
            if (s.isQualifiedPlay) {
                qualifiedTotalBySong[sid] = (qualifiedTotalBySong[sid] ?: 0) + 1
            }
            val endMs = if (s.sessionEnd > 0L) s.sessionEnd else s.sessionStart
            val prev = lastPlayedBySong[sid] ?: 0L
            if (endMs > prev) lastPlayedBySong[sid] = endMs
        }

        windowSessions.forEach { s ->
            val sid = s.songId ?: return@forEach
            if (s.isQualifiedPlay) {
                playsBySongInWindow[sid] = (playsBySongInWindow[sid] ?: 0) + 1
            }
        }

        val suggestions = mutableListOf<ContextualPlaylistSuggestion>()

        // 1. Time-of-Day Habit Mix (or Window Favorites fallback when fresh library)
        val windowHabitTracks = playsBySongInWindow.entries
            .sortedByDescending { it.value }
            .mapNotNull { songsById[it.key] }
            .take(25)

        if (windowHabitTracks.size >= 3) {
            val totalWindowPlays = playsBySongInWindow.values.sum()
            suggestions += ContextualPlaylistSuggestion(
                id = "ctx_${window.id}_habit",
                title = "${window.titlePrefix} Rotation",
                subtitle = "${windowHabitTracks.size} tracks · $totalWindowPlays plays in this window",
                reason = "Curated from songs you play most often during ${window.label.lowercase()}",
                windowLabel = window.label,
                songs = windowHabitTracks
            )
        } else {
            val ratedGems = available
                .filter { it.isFavorite || it.rating >= 7 }
                .sortedWith(compareByDescending<Song> { it.rating }.thenByDescending { it.isFavorite })
                .take(25)
            val fallbackPool = if (ratedGems.size >= 3) ratedGems else available.take(20)
            suggestions += ContextualPlaylistSuggestion(
                id = "ctx_${window.id}_starter",
                title = "${window.titlePrefix} Starter Mix",
                subtitle = "${fallbackPool.size} tracks ready offline",
                reason = if (ratedGems.size >= 3) {
                    "Guided by your top-rated (7–10/10) & favorite tracks for ${window.titlePrefix.lowercase()}"
                } else {
                    "Ready-to-play mix from your local library while we learn your ${window.titlePrefix.lowercase()} habits"
                },
                windowLabel = window.label,
                songs = fallbackPool,
                ruleHint = SmartPlaylistRuleSet(
                    favoritesOnly = false,
                    minRating = if (ratedGems.size >= 3) 7 else 0
                )
            )
        }

        // 2. Dominant Window Genre/Mood Match
        val topWindowGenre = windowHabitTracks
            .flatMap { it.genres }
            .groupingBy { it.name.trim() }
            .eachCount()
            .filterKeys { it.isNotBlank() }
            .maxByOrNull { it.value }
            ?.key
            ?: available
                .flatMap { it.genres }
                .groupingBy { it.name.trim() }
                .eachCount()
                .filterKeys { it.isNotBlank() }
                .maxByOrNull { it.value }
                ?.key

        if (topWindowGenre != null) {
            val genreTracks = available
                .filter { s -> s.genres.any { it.name.equals(topWindowGenre, ignoreCase = true) } }
                .sortedWith(
                    compareByDescending<Song> { playsBySongInWindow[it.id] ?: 0 }
                        .thenByDescending { it.rating }
                        .thenByDescending { it.isFavorite }
                )
                .take(30)
            if (genreTracks.size >= 2) {
                suggestions += ContextualPlaylistSuggestion(
                    id = "ctx_${window.id}_genre_${topWindowGenre.lowercase()}",
                    title = "${window.titlePrefix} $topWindowGenre",
                    subtitle = "${genreTracks.size} tracks · $topWindowGenre focus",
                    reason = "Matches your $topWindowGenre affinity right now",
                    windowLabel = window.label,
                    songs = genreTracks,
                    ruleHint = SmartPlaylistRuleSet(
                        includeGenres = listOf(topWindowGenre)
                    )
                )
            }
        }

        // 3. Rediscover / Fresh Rotation for Current Moment
        val staleCutoffMs = nowMs - 14L * DAY_MS
        val rediscoverTracks = available
            .filter { song ->
                val last = lastPlayedBySong[song.id] ?: 0L
                val plays = qualifiedTotalBySong[song.id] ?: 0
                (plays == 0 || last < staleCutoffMs) && (song.rating >= 6 || song.isFavorite || plays == 0)
            }
            .sortedWith(
                compareByDescending<Song> { (qualifiedTotalBySong[it.id] ?: 0) == 0 }
                    .thenByDescending { it.rating }
                    .thenBy { lastPlayedBySong[it.id] ?: 0L }
            )
            .take(25)

        if (rediscoverTracks.size >= 2) {
            suggestions += ContextualPlaylistSuggestion(
                id = "ctx_${window.id}_rediscover",
                title = if (window == TimeWindowContext.MORNING || window == TimeWindowContext.AFTERNOON) {
                    "Fresh Horizon Mix"
                } else {
                    "Nightly Rediscovery"
                },
                subtitle = "${rediscoverTracks.size} unplayed or rested (>14d) tracks",
                reason = "Great tracks you haven't spun recently",
                windowLabel = window.label,
                songs = rediscoverTracks,
                ruleHint = SmartPlaylistRuleSet(
                    unplayedOnly = false,
                    minRating = 6
                )
            )
        }

        // 4. Weekend vs Weekday Flow (or Deep Session Cuts)
        val dayTracks = if (isWeekend) {
            available
                .filter { it.durationMs >= 210_000L || it.rating >= 8 || it.isFavorite }
                .sortedWith(compareByDescending<Song> { it.rating }.thenByDescending { it.durationMs })
                .take(24)
        } else {
            val usedIds = suggestions.firstOrNull()?.songs?.map { it.id }?.toSet().orEmpty()
            available
                .sortedWith(
                    compareByDescending<Song> { (playsBySongInWindow[it.id] ?: 0) > 0 }
                        .thenBy { it.id in usedIds }
                        .thenByDescending { it.rating }
                )
                .take(24)
        }
        if (dayTracks.size >= 2) {
            val dayLabel = if (isWeekend) "Weekend Extended Session" else "Weekday Momentum"
            suggestions += ContextualPlaylistSuggestion(
                id = "ctx_${window.id}_${if (isWeekend) "weekend" else "weekday"}",
                title = dayLabel,
                subtitle = "${dayTracks.size} tracks · ${if (isWeekend) "Weekend" else "Weekday"} pacing",
                reason = if (isWeekend) {
                    "Longer, top-rated & favorite album cuts suited for an unhurried weekend listen"
                } else {
                    "Balanced offline flow tailored for your weekday ${window.titlePrefix.lowercase()} schedule"
                },
                windowLabel = if (isWeekend) "Weekend" else "Weekday",
                songs = dayTracks
            )
        }

        return suggestions.distinctBy { it.id }.take(4)
    }
}
