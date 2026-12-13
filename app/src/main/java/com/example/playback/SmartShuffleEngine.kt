package com.example.playback

import com.example.data.database.entity.ListeningSessionEntity
import com.example.data.model.Song
import kotlinx.serialization.Serializable
import java.util.Calendar
import java.util.TimeZone
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.pow
import kotlin.random.Random

@Serializable
enum class SmartShuffleMode(
    val label: String,
    val subtitle: String
) {
    BALANCED(
        label = "Balanced Smart",
        subtitle = "Blends favorites, freshness & artist spacing"
    ),
    FAMILIAR(
        label = "Familiar Favorites",
        subtitle = "Leans into heavily played, completed & high-rated tracks"
    ),
    DISCOVERY(
        label = "Deep Discovery",
        subtitle = "Surfaces unplayed, dormant (>21d) & unrated tracks"
    ),
    HIGHEST_RATED(
        label = "Top Rated",
        subtitle = "Prioritizes 8–10/10 gems and favorited tracks"
    ),
    MOOD(
        label = "Mood Flow",
        subtitle = "Follows shared hashtags & genres from the active track"
    ),
    TIME_OF_DAY(
        label = "Moment Match",
        subtitle = "Favors tracks you naturally gravitate to around this hour"
    ),
    STANDARD(
        label = "Pure Shuffle",
        subtitle = "Even random mix with gentle back-to-back artist spacing"
    )
}

data class SmartShuffleSignal(
    val songId: Long,
    val qualifiedPlays: Int = 0,
    val skippedPlays: Int = 0,
    val lastPlayedAtMs: Long = 0L,
    val sameHourPlays: Int = 0,
    val avgCompletionRatio: Double = 0.5
)

object SmartShuffleEngine {

    private const val DAY_MS = 86_400_000L

    fun computeSignalMap(
        sessions: List<ListeningSessionEntity>,
        songs: List<Song>,
        currentHour: Int = Calendar.getInstance().get(Calendar.HOUR_OF_DAY),
        timeZone: TimeZone = TimeZone.getDefault()
    ): Map<Long, SmartShuffleSignal> {
        if (sessions.isEmpty()) return emptyMap()
        val songIds = songs.asSequence().map { it.id }.toHashSet()
        val cal = Calendar.getInstance(timeZone)

        class Acc {
            var qualified = 0
            var skipped = 0
            var lastPlayed = 0L
            var sameHour = 0
            var completionSum = 0.0
            var completionCount = 0
        }

        val accBySong = HashMap<Long, Acc>()
        sessions.forEach { session ->
            val sid = session.songId ?: return@forEach
            if (sid !in songIds) return@forEach
            val acc = accBySong.getOrPut(sid) { Acc() }
            if (session.isQualifiedPlay) {
                acc.qualified++
            }
            val wasSkipped = session.completionStatus == ListeningSessionEntity.STATUS_SKIPPED ||
                session.endReason == ListeningSessionEntity.REASON_SKIPPED_NEXT ||
                session.endReason == ListeningSessionEntity.REASON_SKIPPED_PREVIOUS
            if (wasSkipped) {
                acc.skipped++
            }
            val endMs = if (session.sessionEnd > 0L) session.sessionEnd else session.sessionStart
            if (endMs > acc.lastPlayed) {
                acc.lastPlayed = endMs
            }
            val startHour = if (session.localStartHour in 0..23) {
                session.localStartHour
            } else {
                cal.timeInMillis = session.sessionStart
                cal.get(Calendar.HOUR_OF_DAY)
            }
            val hourDiff = minOf(
                kotlin.math.abs(startHour - currentHour),
                24 - kotlin.math.abs(startHour - currentHour)
            )
            if (hourDiff <= 2 && session.isQualifiedPlay) {
                acc.sameHour++
            }
            if (session.durationAtPlaybackMs > 0L && session.actualListenedMs > 0L) {
                val ratio = (session.actualListenedMs.toDouble() / session.durationAtPlaybackMs.toDouble())
                    .coerceIn(0.0, 1.0)
                acc.completionSum += ratio
                acc.completionCount++
            }
        }

        return accBySong.mapValues { (sid, acc) ->
            SmartShuffleSignal(
                songId = sid,
                qualifiedPlays = acc.qualified,
                skippedPlays = acc.skipped,
                lastPlayedAtMs = acc.lastPlayed,
                sameHourPlays = acc.sameHour,
                avgCompletionRatio = if (acc.completionCount > 0) {
                    acc.completionSum / acc.completionCount
                } else {
                    0.5
                }
            )
        }
    }

    fun buildSmartOrder(
        songs: List<Song>,
        mode: SmartShuffleMode,
        seedSong: Song? = null,
        anchorCurrentSongFirst: Boolean = false,
        signalsBySongId: Map<Long, SmartShuffleSignal> = emptyMap(),
        nowMs: Long = System.currentTimeMillis(),
        random: Random = Random.Default
    ): List<Song> {
        if (songs.size <= 1) return songs

        val anchoredSeed = if (anchorCurrentSongFirst && seedSong != null) {
            songs.firstOrNull { it.id == seedSong.id }
        } else {
            null
        }
        val pool = if (anchoredSeed != null) {
            songs.filterNot { it.id == anchoredSeed.id }
        } else {
            songs
        }
        if (pool.isEmpty()) {
            return listOfNotNull(anchoredSeed)
        }

        val referenceSong = anchoredSeed ?: seedSong ?: dominantReferenceSong(pool)
        val referenceTags = referenceSong?.tags?.map { it.name.trim().lowercase() }?.toSet().orEmpty()
        val referenceGenres = referenceSong?.genres?.map { it.name.trim().lowercase() }?.toSet().orEmpty()

        // Efraimidis-Spirakis weighted random key ordering: key = u^(1 / weight)
        val scored = pool.map { song ->
            val weight = computeWeight(
                song = song,
                mode = mode,
                signal = signalsBySongId[song.id],
                referenceTags = referenceTags,
                referenceGenres = referenceGenres,
                nowMs = nowMs
            ).coerceAtLeast(0.05)
            val u = random.nextDouble().coerceIn(1e-6, 1.0 - 1e-9)
            val key = u.pow(1.0 / weight)
            // Higher key = selected earlier
            song to (-ln(1.0 - (1.0 - key).coerceIn(1e-6, 0.999999)) * weight + weight * key)
        }.sortedByDescending { pair ->
            // Combine deterministic preference gradient with weighted random key
            pair.second
        }.map { it.first }

        val spaced = applyAntiClumpingPass(
            ordered = scored,
            seedPrefix = anchoredSeed,
            lookahead = if (mode == SmartShuffleMode.MOOD) 3 else 5
        )
        return if (anchoredSeed != null) {
            listOf(anchoredSeed) + spaced
        } else {
            spaced
        }
    }

    fun buildSmartIndexOrder(
        songs: List<Song>,
        mode: SmartShuffleMode,
        seedIndex: Int? = null,
        anchorSeedFirst: Boolean = false,
        sessions: List<ListeningSessionEntity> = emptyList(),
        nowMs: Long = System.currentTimeMillis(),
        random: Random = Random.Default
    ): IntArray {
        if (songs.isEmpty()) return IntArray(0)
        if (songs.size == 1) return intArrayOf(0)

        val cal = java.util.Calendar.getInstance().apply { timeInMillis = nowMs }
        val signals = computeSignalMap(
            sessions = sessions,
            songs = songs,
            currentHour = cal.get(java.util.Calendar.HOUR_OF_DAY)
        )
        val seedSong = seedIndex?.takeIf { it in songs.indices }?.let { songs[it] }
        val orderedSongs = buildSmartOrder(
            songs = songs,
            mode = mode,
            seedSong = seedSong,
            anchorCurrentSongFirst = anchorSeedFirst && seedSong != null,
            signalsBySongId = signals,
            nowMs = nowMs,
            random = random
        )

        val availableIndicesById = HashMap<Long, ArrayDeque<Int>>()
        songs.forEachIndexed { idx, s ->
            availableIndicesById.getOrPut(s.id) { ArrayDeque() }.addLast(idx)
        }
        val used = BooleanArray(songs.size)
        val result = IntArray(songs.size)
        var cursor = 0

        if (anchorSeedFirst && seedIndex != null && seedIndex in songs.indices) {
            availableIndicesById[songs[seedIndex].id]?.remove(seedIndex)
            used[seedIndex] = true
            result[cursor++] = seedIndex
        }

        orderedSongs.forEach { s ->
            val deque = availableIndicesById[s.id]
            val idx = if (deque != null && deque.isNotEmpty()) {
                val first = deque.removeFirst()
                if (!used[first]) first else -1
            } else {
                -1
            }
            if (idx >= 0 && !used[idx] && cursor < result.size) {
                used[idx] = true
                result[cursor++] = idx
            }
        }

        for (i in songs.indices) {
            if (!used[i] && cursor < result.size) {
                used[i] = true
                result[cursor++] = i
            }
        }
        return result
    }

    internal fun computeWeight(
        song: Song,
        mode: SmartShuffleMode,
        signal: SmartShuffleSignal?,
        referenceTags: Set<String>,
        referenceGenres: Set<String>,
        nowMs: Long
    ): Double {
        val ratingFactor = (song.rating.coerceIn(0, 10) / 10.0)
        val favBoost = if (song.isFavorite) 1.5 else 0.0
        val qualified = signal?.qualifiedPlays ?: 0
        val skipped = signal?.skippedPlays ?: 0
        val lastPlayed = signal?.lastPlayedAtMs ?: 0L
        val completion = signal?.avgCompletionRatio ?: 0.5
        val daysSincePlayed = if (lastPlayed > 0L && nowMs > lastPlayed) {
            ((nowMs - lastPlayed) / DAY_MS).toDouble()
        } else {
            90.0
        }
        val skipPenalty = (1.0 - (skipped - qualified * 0.5).coerceAtLeast(0.0) * 0.12).coerceIn(0.25, 1.0)

        return when (mode) {
            SmartShuffleMode.STANDARD -> 1.0

            SmartShuffleMode.BALANCED -> {
                val base = 1.0 +
                    ratingFactor * 1.6 +
                    favBoost +
                    (daysSincePlayed.coerceAtMost(30.0) / 30.0) * 0.9 +
                    completion * 0.6
                max(0.2, base * skipPenalty)
            }

            SmartShuffleMode.FAMILIAR -> {
                val playScore = kotlin.math.sqrt(qualified.toDouble().coerceAtLeast(0.0)) * 1.4
                val ratingBoost = if (song.rating >= 7) (song.rating - 5) * 0.45 else ratingFactor * 0.6
                val recencyStability = if (qualified > 0) 1.0 else 0.25
                max(0.15, (0.5 + playScore + ratingBoost + favBoost * 1.3 + completion * 1.5) * recencyStability * skipPenalty)
            }

            SmartShuffleMode.DISCOVERY -> {
                val unplayedBonus = when {
                    qualified == 0 -> 5.0
                    qualified <= 2 -> 2.8
                    else -> 0.35
                }
                val dormantBonus = (daysSincePlayed / 21.0).coerceIn(0.2, 2.5)
                val unratedBonus = if (song.rating == 0) 1.4 else 0.6
                max(0.2, (unplayedBonus + dormantBonus + unratedBonus) * skipPenalty)
            }

            SmartShuffleMode.HIGHEST_RATED -> {
                val tier = when {
                    song.rating >= 9 -> 8.0
                    song.rating == 8 -> 6.0
                    song.rating == 7 -> 3.8
                    song.rating in 5..6 -> 1.8
                    song.isFavorite -> 4.5
                    song.rating > 0 -> 0.8
                    else -> 0.35
                }
                val favExtra = if (song.isFavorite) 2.2 else 0.0
                max(0.2, (tier + favExtra) * skipPenalty)
            }

            SmartShuffleMode.MOOD -> {
                val songTags = song.tags.map { it.name.trim().lowercase() }.toSet()
                val songGenres = song.genres.map { it.name.trim().lowercase() }.toSet()
                val tagOverlap = songTags.intersect(referenceTags).size
                val genreOverlap = songGenres.intersect(referenceGenres).size
                val moodMatch = tagOverlap * 3.2 + genreOverlap * 2.4
                val fallback = if (moodMatch == 0.0) 0.45 else 1.0 + moodMatch
                max(0.2, (fallback + ratingFactor * 0.8 + favBoost * 0.5) * skipPenalty)
            }

            SmartShuffleMode.TIME_OF_DAY -> {
                val hourHits = signal?.sameHourPlays ?: 0
                val hourScore = if (hourHits > 0) 2.0 + hourHits * 2.2 else 0.55
                max(0.2, (hourScore + ratingFactor * 0.9 + favBoost * 0.6 + completion * 0.6) * skipPenalty)
            }
        }
    }

    private fun dominantReferenceSong(pool: List<Song>): Song? {
        if (pool.isEmpty()) return null
        return pool.maxByOrNull { s ->
            (if (s.isFavorite) 3 else 0) + s.rating + s.tags.size + s.genres.size
        }
    }

    private fun applyAntiClumpingPass(
        ordered: List<Song>,
        seedPrefix: Song?,
        lookahead: Int
    ): List<Song> {
        if (ordered.size <= 2) return ordered
        val remaining = ordered.toMutableList()
        val result = ArrayList<Song>(ordered.size)
        var prevArtistKey = seedPrefix?.let(::primaryArtistKey)
        var prevAlbumKey = seedPrefix?.let(::albumKey)

        while (remaining.isNotEmpty()) {
            val scanLimit = minOf(lookahead, remaining.size)
            var chosenIndex = -1
            // Pass 1: avoid both same artist and same album
            for (i in 0 until scanLimit) {
                val candidate = remaining[i]
                val art = primaryArtistKey(candidate)
                val alb = albumKey(candidate)
                if ((prevArtistKey == null || art != prevArtistKey) &&
                    (prevAlbumKey == null || alb != prevAlbumKey)
                ) {
                    chosenIndex = i
                    break
                }
            }
            // Pass 2: at least avoid same primary artist
            if (chosenIndex < 0) {
                for (i in 0 until scanLimit) {
                    val candidate = remaining[i]
                    if (prevArtistKey == null || primaryArtistKey(candidate) != prevArtistKey) {
                        chosenIndex = i
                        break
                    }
                }
            }
            if (chosenIndex < 0) chosenIndex = 0
            val picked = remaining.removeAt(chosenIndex)
            result.add(picked)
            prevArtistKey = primaryArtistKey(picked)
            prevAlbumKey = albumKey(picked)
        }
        return result
    }

    private fun primaryArtistKey(song: Song): String {
        val credit = song.artistCredits.firstOrNull()?.name
        val raw = (credit ?: song.artist).trim().lowercase()
        return raw.substringBefore(",").substringBefore(" feat.").substringBefore(" ft.").trim()
    }

    private fun albumKey(song: Song): String = song.album.trim().lowercase()
}
