package com.example.analytics

import com.example.core.FormatUtils
import com.example.data.database.dao.GenreDao
import com.example.data.database.dao.ListeningDao
import com.example.data.database.dao.SongDao
import com.example.data.database.dao.TagDao
import com.example.data.database.entity.ListeningSessionEntity
import com.example.data.model.TopEntityStat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Calendar

enum class WrappedPeriod(val label: String, val subtitle: String) {
    LAST_7_DAYS("7 Days", "Your week in sound"),
    LAST_30_DAYS("30 Days", "Your monthly pulse"),
    THIS_YEAR("This Year", "Your year in music"),
    ALL_TIME("All Time", "Your complete archive")
}

data class WrappedReport(
    val period: WrappedPeriod,
    val hasData: Boolean,
    val totalListenedMs: Long,
    val qualifiedPlays: Int,
    val uniqueSongs: Int,
    val uniqueArtists: Int,
    val completionRatePercent: Int,
    val longestStreakDays: Int,
    val peakTimeOfDayLabel: String,
    val peakHourRange: String,
    val listenerArchetype: String,
    val archetypeReason: String,
    val topSongs: List<TopEntityStat>,
    val topArtists: List<TopEntityStat>,
    val topAlbums: List<TopEntityStat> = emptyList(),
    val topTags: List<TopEntityStat>,
    val topGenre: String?
)

class WrappedReportGenerator(
    private val listeningDao: ListeningDao,
    private val songDao: SongDao,
    private val tagDao: TagDao,
    private val genreDao: GenreDao
) {
    suspend fun generate(period: WrappedPeriod): WrappedReport = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val sinceMillis = when (period) {
            WrappedPeriod.LAST_7_DAYS -> FormatUtils.startOfDaysAgoMillis(6)
            WrappedPeriod.LAST_30_DAYS -> FormatUtils.startOfDaysAgoMillis(29)
            WrappedPeriod.THIS_YEAR -> {
                Calendar.getInstance().apply {
                    set(Calendar.MONTH, Calendar.JANUARY)
                    set(Calendar.DAY_OF_MONTH, 1)
                    set(Calendar.HOUR_OF_DAY, 0)
                    set(Calendar.MINUTE, 0)
                    set(Calendar.SECOND, 0)
                    set(Calendar.MILLISECOND, 0)
                }.timeInMillis
            }
            WrappedPeriod.ALL_TIME -> 0L
        }

        val allSessions = listeningDao.getAllSessionsOnce()
        val sessions = allSessions.filter { it.sessionStart >= sinceMillis && it.sessionStart <= now }

        if (sessions.isEmpty()) {
            return@withContext WrappedReport(
                period = period,
                hasData = false,
                totalListenedMs = 0L,
                qualifiedPlays = 0,
                uniqueSongs = 0,
                uniqueArtists = 0,
                completionRatePercent = 0,
                longestStreakDays = 0,
                peakTimeOfDayLabel = "Not enough data",
                peakHourRange = "—",
                listenerArchetype = "Ready to Listen",
                archetypeReason = "Play tracks from your local library to generate your personal report.",
                topSongs = emptyList(),
                topArtists = emptyList(),
                topTags = emptyList(),
                topGenre = null
            )
        }

        val songsWithRel = songDao.getAllSongsWithRelationsOnce()
        val songsRelById = songsWithRel.associateBy { it.song.id }
        val tagsById = tagDao.getAllTagsOnce().associateBy { it.id }
        val songTagsBySong = tagDao.getAllSongTagsOnce().groupBy { it.songId }
        val genreColorMap = genreDao.getAllGenresOnce().associate { it.normalizedName to it.colorHex }

        val totalMs = sessions.sumOf { it.actualListenedMs }
        val qualifiedPlays = sessions.count {
            it.completionStatus == ListeningSessionEntity.STATUS_COMPLETED ||
                it.completionStatus == ListeningSessionEntity.STATUS_PARTIAL
        }
        val completedCount = sessions.count { it.completionStatus == ListeningSessionEntity.STATUS_COMPLETED }
        val completionPct = ((completedCount.toFloat() / sessions.size) * 100f).toInt().coerceIn(0, 100)

        val uniqueSongs = sessions.map { it.songId ?: it.songTitleSnapshot }.toSet().size
        val uniqueArtists = sessions.map { it.artistSnapshot }
            .filter { it.isNotBlank() && it != "Unknown Artist" }
            .toSet().size

        val topSongs = sessions
            .groupBy { it.songId ?: (-1L * it.songTitleSnapshot.hashCode()) }
            .map { (_, grp) ->
                val first = grp.first()
                val song = first.songId?.let { songsRelById[it]?.song }
                TopEntityStat(
                    name = song?.title ?: first.songTitleSnapshot,
                    subtitle = song?.artist ?: first.artistSnapshot,
                    playCount = grp.size,
                    totalMs = grp.sumOf { it.actualListenedMs },
                    artworkPath = song?.artworkPath,
                    songId = first.songId
                )
            }
            .sortedByDescending { it.totalMs }
            .take(5)

        val topArtists = sessions
            .filter { it.artistSnapshot.isNotBlank() && it.artistSnapshot != "Unknown Artist" }
            .groupBy { it.artistSnapshot }
            .map { (artist, grp) ->
                val art = grp.firstNotNullOfOrNull { s -> s.songId?.let { songsRelById[it]?.song?.artworkPath } }
                TopEntityStat(
                    name = artist,
                    subtitle = "${grp.map { it.songTitleSnapshot }.toSet().size} tracks",
                    playCount = grp.size,
                    totalMs = grp.sumOf { it.actualListenedMs },
                    artworkPath = art
                )
            }
            .sortedByDescending { it.totalMs }
            .take(5)

        val topAlbums = sessions
            .mapNotNull { session ->
                val song = session.songId?.let { songsRelById[it]?.song }
                val albumName = song?.album?.takeIf { it.isNotBlank() && it != "Unknown Album" }
                    ?: return@mapNotNull null
                albumName to session
            }
            .groupBy({ it.first }, { it.second })
            .map { (albumName, grp) ->
                val firstSong = grp.firstNotNullOfOrNull { s -> s.songId?.let { songsRelById[it]?.song } }
                val art = grp.firstNotNullOfOrNull { s -> s.songId?.let { songsRelById[it]?.song?.artworkPath } }
                TopEntityStat(
                    name = albumName,
                    subtitle = firstSong?.albumArtist ?: firstSong?.artist ?: "Unknown Artist",
                    playCount = grp.size,
                    totalMs = grp.sumOf { it.actualListenedMs },
                    artworkPath = art
                )
            }
            .sortedByDescending { it.totalMs }
            .take(5)

        val tagAccumulator = mutableMapOf<String, Pair<Int, Long>>()
        sessions.forEach { session ->
            val sId = session.songId ?: return@forEach
            val attached = songTagsBySong[sId].orEmpty()
            attached.forEach { st ->
                val tag = tagsById[st.tagId] ?: return@forEach
                val prev = tagAccumulator[tag.name] ?: (0 to 0L)
                tagAccumulator[tag.name] = (prev.first + 1) to (prev.second + session.actualListenedMs)
            }
        }
        val topTags = tagAccumulator.entries
            .map { (name, stats) ->
                TopEntityStat(
                    name = "#$name",
                    playCount = stats.first,
                    totalMs = stats.second
                )
            }
            .sortedByDescending { it.totalMs }
            .take(5)

        val genreBreakdown = GenreAnalyticsCalculator.computeBreakdown(
            sessions = sessions,
            songsById = songsRelById,
            genreColorsByNormalized = genreColorMap
        )
        val topGenre = genreBreakdown.firstOrNull { !it.isUnclassified }?.name

        val (peakLabel, peakRange) = computePeakTimeOfDay(sessions)
        val longestStreak = computeLongestStreak(sessions)
        val (archetype, reason) = determineArchetype(
            completionPct = completionPct,
            uniqueArtists = uniqueArtists,
            totalPlays = sessions.size,
            topSongPlays = topSongs.firstOrNull()?.playCount ?: 0,
            peakLabel = peakLabel
        )

        WrappedReport(
            period = period,
            hasData = true,
            totalListenedMs = totalMs,
            qualifiedPlays = qualifiedPlays,
            uniqueSongs = uniqueSongs,
            uniqueArtists = uniqueArtists,
            completionRatePercent = completionPct,
            longestStreakDays = longestStreak,
            peakTimeOfDayLabel = peakLabel,
            peakHourRange = peakRange,
            listenerArchetype = archetype,
            archetypeReason = reason,
            topSongs = topSongs,
            topArtists = topArtists,
            topAlbums = topAlbums,
            topTags = topTags,
            topGenre = topGenre
        )
    }

    private fun computePeakTimeOfDay(sessions: List<ListeningSessionEntity>): Pair<String, String> {
        val buckets = IntArray(4)
        val cal = Calendar.getInstance()
        sessions.forEach { s ->
            cal.timeInMillis = s.sessionStart
            when (cal.get(Calendar.HOUR_OF_DAY)) {
                in 5..11 -> buckets[0]++
                in 12..16 -> buckets[1]++
                in 17..21 -> buckets[2]++
                else -> buckets[3]++
            }
        }
        val maxIdx = buckets.indices.maxByOrNull { buckets[it] } ?: 2
        return when (maxIdx) {
            0 -> "Morning Listener" to "05:00 – 11:59"
            1 -> "Afternoon Groove" to "12:00 – 16:59"
            2 -> "Evening Unwind" to "17:00 – 21:59"
            else -> "Night Owl" to "22:00 – 04:59"
        }
    }

    private fun computeLongestStreak(sessions: List<ListeningSessionEntity>): Int {
        val sortedDays = sessions.map { FormatUtils.todayDateKey(it.sessionStart) }.distinct().sorted()
        if (sortedDays.isEmpty()) return 0
        var best = 1
        var current = 1
        val cal = Calendar.getInstance()
        val fmt = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US)
        for (i in 1 until sortedDays.size) {
            val prevDate = fmt.parse(sortedDays[i - 1])
            val currDate = fmt.parse(sortedDays[i])
            if (prevDate != null && currDate != null) {
                cal.time = prevDate
                cal.add(Calendar.DAY_OF_YEAR, 1)
                if (fmt.format(cal.time) == sortedDays[i]) {
                    current++
                    if (current > best) best = current
                } else {
                    current = 1
                }
            }
        }
        return best
    }

    private fun determineArchetype(
        completionPct: Int,
        uniqueArtists: Int,
        totalPlays: Int,
        topSongPlays: Int,
        peakLabel: String
    ): Pair<String, String> {
        return when {
            totalPlays >= 5 && topSongPlays.toFloat() / totalPlays >= 0.35f ->
                "The Devotee" to "You lock onto favorite tracks and play them on heavy rotation."
            completionPct >= 80 ->
                "Deep Listener" to "$completionPct% of your sessions play through to the finish without skipping."
            uniqueArtists >= 8 ->
                "Sound Explorer" to "You roam freely across $uniqueArtists different artists."
            peakLabel == "Night Owl" ->
                "Midnight Curate" to "Most of your listening happens after dark."
            else ->
                "Personal Curator" to "Steady, intentional listening tailored strictly to your local collection."
        }
    }
}
