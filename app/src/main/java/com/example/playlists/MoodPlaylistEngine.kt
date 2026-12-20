package com.example.playlists

import androidx.compose.runtime.Immutable
import com.example.data.database.entity.ListeningSessionEntity
import com.example.data.model.Song
import java.util.Calendar
import java.util.TimeZone

@Immutable
data class MoodPlaylistMix(
    val id: String,
    val moodName: String,
    val tagline: String,
    val accentHintHex: Long,
    val matchedByDescription: String,
    val songs: List<Song>
)

object MoodPlaylistEngine {

    private data class MoodProfile(
        val id: String,
        val moodName: String,
        val tagline: String,
        val accentHintHex: Long,
        val tagKeywords: Set<String>,
        val genreKeywords: Set<String>,
        val titleKeywords: Set<String>,
        val prefersHighRating: Boolean = false,
        val prefersNightHours: Boolean = false,
        val prefersInstrumentalOrLong: Boolean = false
    )

    private val builtInProfiles = listOf(
        MoodProfile(
            id = "mood_focus",
            moodName = "Focus & Flow",
            tagline = "Steady, immersive tracks for deep work & study",
            accentHintHex = 0xFF3B82F6,
            tagKeywords = setOf("focus", "study", "work", "coding", "deep", "flow", "ambient", "minimal", "instrumental", "lofi", "lo-fi"),
            genreKeywords = setOf("ambient", "lo-fi", "lofi", "instrumental", "classical", "minimal", "electronic", "post-rock", "soundtrack", "jazz"),
            titleKeywords = setOf("instrumental", "prelude", "etude", "study", "ambient", "theme"),
            prefersInstrumentalOrLong = true
        ),
        MoodProfile(
            id = "mood_chill",
            moodName = "Chill & Unwind",
            tagline = "Warm, relaxed grooves to decompress offline",
            accentHintHex = 0xFF10B981,
            tagKeywords = setOf("chill", "calm", "relax", "mellow", "acoustic", "cozy", "sunday", "coffee", "warm", "soft"),
            genreKeywords = setOf("chill", "chillout", "acoustic", "folk", "r&b", "soul", "neo-soul", "indie", "bossa", "downtempo"),
            titleKeywords = setOf("acoustic", "unplugged", "breeze", "sunday", "warm", "quiet")
        ),
        MoodProfile(
            id = "mood_energy",
            moodName = "High Energy & Uplift",
            tagline = "Driving rhythms for workouts, sprints & momentum",
            accentHintHex = 0xFFF59E0B,
            tagKeywords = setOf("energy", "hype", "workout", "gym", "run", "running", "upbeat", "party", "drive", "euphoric", "energized"),
            genreKeywords = setOf("pop", "dance", "edm", "rock", "hip-hop", "hip hop", "rap", "house", "techno", "punk", "metal", "funk", "disco"),
            titleKeywords = setOf("remix", "club", "run", "fire", "rise", "dance", "thunder"),
            prefersHighRating = true
        ),
        MoodProfile(
            id = "mood_night",
            moodName = "Late Night & Atmospheric",
            tagline = "Nocturnal textures & after-hours favorites",
            accentHintHex = 0xFF8B5CF6,
            tagKeywords = setOf("night", "late_night", "latenight", "midnight", "neon", "rain", "rainy", "nocturnal", "dream", "space"),
            genreKeywords = setOf("synthwave", "dream pop", "shoegaze", "trip-hop", "darkwave", "electronic", "r&b", "ambient"),
            titleKeywords = setOf("night", "midnight", "moon", "shadow", "neon", "rain", "dark"),
            prefersNightHours = true
        ),
        MoodProfile(
            id = "mood_reflective",
            moodName = "Deep & Reflective",
            tagline = "Introspective songwriting & emotional storytelling",
            accentHintHex = 0xFFEC4899,
            tagKeywords = setOf("reflective", "sad", "melancholy", "melancholic", "nostalgia", "nostalgic", "emotional", "slow", "ballad"),
            genreKeywords = setOf("singer-songwriter", "indie folk", "ballad", "blues", "alternative", "classical", "soul"),
            titleKeywords = setOf("letter", "memory", "ghost", "blue", "home", "away")
        ),
        MoodProfile(
            id = "mood_gems",
            moodName = "Certified Gems (8–10/10)",
            tagline = "Your highest-rated tracks & most cherished favorites",
            accentHintHex = 0xFFEAB308,
            tagKeywords = setOf("favorite", "favorites", "classic", "gem", "top", "10", "essential"),
            genreKeywords = emptySet(),
            titleKeywords = emptySet(),
            prefersHighRating = true
        )
    )

    fun generateMoodMixes(
        songs: List<Song>,
        sessions: List<ListeningSessionEntity> = emptyList(),
        timeZone: TimeZone = TimeZone.getDefault()
    ): List<MoodPlaylistMix> {
        val available = songs.filter { it.isAvailable }
        if (available.isEmpty()) return emptyList()

        val nightPlaysBySong = HashMap<Long, Int>()
        val completionScoreBySong = HashMap<Long, Double>()
        val cal = Calendar.getInstance(timeZone)

        sessions.forEach { s ->
            val sid = s.songId ?: return@forEach
            val hour = if (s.localStartHour in 0..23) {
                s.localStartHour
            } else {
                cal.timeInMillis = s.sessionStart
                cal.get(Calendar.HOUR_OF_DAY)
            }
            if ((hour >= 21 || hour <= 4) && s.isQualifiedPlay) {
                nightPlaysBySong[sid] = (nightPlaysBySong[sid] ?: 0) + 1
            }
            if (s.durationAtPlaybackMs > 0L && s.actualListenedMs > 0L) {
                val ratio = (s.actualListenedMs.toDouble() / s.durationAtPlaybackMs.toDouble()).coerceIn(0.0, 1.0)
                val prev = completionScoreBySong[sid]
                completionScoreBySong[sid] = if (prev == null) ratio else (prev * 0.6 + ratio * 0.4)
            }
        }

        val mixes = mutableListOf<MoodPlaylistMix>()

        builtInProfiles.forEach { profile ->
            val matchedSongs = available.mapNotNull { song ->
                val songTags = song.tags.map { it.name.trim().lowercase() }.toSet()
                val songGenres = song.genres.map { it.name.trim().lowercase() }.toSet()
                val lowerTitle = song.title.lowercase()
                val lowerAlbum = song.album.lowercase()

                var score = 0.0
                val reasons = mutableListOf<String>()

                val matchedTagNames = songTags.filter { t -> profile.tagKeywords.any { kw -> t.contains(kw) || kw == t } }
                if (matchedTagNames.isNotEmpty()) {
                    score += matchedTagNames.size * 4.5
                    reasons += matchedTagNames.take(2).map { "#$it" }
                }

                val matchedGenreNames = songGenres.filter { g -> profile.genreKeywords.any { kw -> g.contains(kw) } }
                if (matchedGenreNames.isNotEmpty()) {
                    score += matchedGenreNames.size * 3.2
                    reasons += matchedGenreNames.take(2)
                }

                val titleHits = profile.titleKeywords.count { kw -> lowerTitle.contains(kw) || lowerAlbum.contains(kw) }
                if (titleHits > 0) {
                    score += titleHits * 1.4
                    reasons += "title cues"
                }

                if (profile.prefersHighRating && (song.rating >= 8 || song.isFavorite)) {
                    score += if (profile.id == "mood_gems") {
                        5.0 + song.rating * 0.5 + (if (song.isFavorite) 2.5 else 0.0)
                    } else {
                        1.2
                    }
                    if (profile.id == "mood_gems") reasons += "8–10/10 & favorites"
                }

                if (profile.prefersNightHours && (nightPlaysBySong[song.id] ?: 0) >= 2) {
                    score += 2.6 + (nightPlaysBySong[song.id] ?: 0) * 0.4
                    reasons += "night listening habit"
                }

                if (profile.prefersInstrumentalOrLong && song.durationMs >= 240_000L && score > 0.0) {
                    score += 0.8
                }

                if (score <= 0.0) return@mapNotNull null

                val qualityMultiplier = 1.0 + (song.rating / 25.0) + (completionScoreBySong[song.id] ?: 0.5) * 0.2
                Triple(song, score * qualityMultiplier, reasons.distinct())
            }
                .sortedByDescending { it.second }
                .take(30)

            if (matchedSongs.isNotEmpty()) {
                val topReasons = matchedSongs
                    .flatMap { it.third }
                    .groupingBy { it }
                    .eachCount()
                    .entries
                    .sortedByDescending { it.value }
                    .take(3)
                    .joinToString(" · ") { it.key }
                    .ifBlank { "metadata & listening signals" }

                mixes += MoodPlaylistMix(
                    id = profile.id,
                    moodName = profile.moodName,
                    tagline = profile.tagline,
                    accentHintHex = profile.accentHintHex,
                    matchedByDescription = "Matched via $topReasons",
                    songs = matchedSongs.map { it.first }
                )
            }
        }

        // Dynamic user-tag mood mixes for recurring custom hashtags (>= 2 songs) not dominated by built-in names
        val builtInTagPool = builtInProfiles.flatMap { it.tagKeywords }.toSet()
        val tagGrouped = available
            .flatMap { song -> song.tags.map { it.name.trim() to song } }
            .filter { (tag, _) -> tag.isNotBlank() && tag.lowercase() !in builtInTagPool }
            .groupBy { it.first.lowercase() }
            .entries
            .filter { it.value.size >= 2 }
            .sortedByDescending { it.value.size }
            .take(3)

        tagGrouped.forEach { (normTag, entries) ->
            val displayTag = entries.first().first.replaceFirstChar { it.uppercase() }
            val uniqueSongs = entries.map { it.second }.distinctBy { it.id }
                .sortedWith(compareByDescending<Song> { it.rating }.thenByDescending { it.isFavorite })
            if (uniqueSongs.isNotEmpty()) {
                mixes += MoodPlaylistMix(
                    id = "mood_tag_$normTag",
                    moodName = "#$displayTag Vibe",
                    tagline = "Custom mood mix shaped by your #$normTag tag",
                    accentHintHex = 0xFF06B6D4,
                    matchedByDescription = "Matched via #$normTag hashtag (${uniqueSongs.size} tracks)",
                    songs = uniqueSongs
                )
            }
        }

        return mixes
    }
}
