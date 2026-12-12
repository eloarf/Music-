package com.example.analytics

import androidx.compose.runtime.Immutable
import com.example.artists.ArtistCreditResolver
import com.example.artists.ArtistNormalizer
import com.example.data.database.dao.SongWithRelations
import com.example.data.database.entity.ListeningSessionEntity
import com.example.data.model.GenreAnalyticsStat
import com.example.data.model.TopEntityStat
import com.example.genres.GenreCatalogue
import com.example.genres.GenreNormalizer
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToLong

@Immutable
data class ReplayBucketStat(
    val label: String,
    val count: Int
)

@Immutable
data class RevisitGapStat(
    val songId: Long?,
    val songTitle: String,
    val artist: String,
    val gapDays: Int
)

@Immutable
data class PlaybackBehaviourMetrics(
    val totalListenedMs: Long = 0L,
    val totalSessions: Int = 0,
    val qualifiedPlays: Int = 0,
    val avgCompletionPercent: Double = 0.0,
    val completedCount: Int = 0,
    val partialCount: Int = 0,
    val skippedCount: Int = 0,
    val completedPercent: Double = 0.0,
    val partialPercent: Double = 0.0,
    val skippedPercent: Double = 0.0,
    val manualSkipCount: Int = 0,
    val naturalEndCount: Int = 0,
    val seekAwayCount: Int = 0,
    val totalSeekCount: Int = 0,
    val seeksPerSession: Double = 0.0,
    val avgSeekDistanceMs: Long = 0L,
    val backgroundSessions: Int = 0,
    val backgroundPercent: Double = 0.0,
    val foregroundPercent: Double = 0.0,
    val interruptedCount: Int = 0,
    val sameDayRepeatPlays: Int = 0,
    val sevenDayRepeatPlays: Int = 0,
    val replayIntervalBuckets: List<ReplayBucketStat> = emptyList(),
    val longestRevisitGapTrack: RevisitGapStat? = null
)

@Immutable
data class DaypartStat(
    val label: String,
    val totalMs: Long,
    val percentage: Double
)

@Immutable
data class ListeningRoutineMetrics(
    val hourlyMs: List<Long> = List(24) { 0L },
    val daypartSplit: List<DaypartStat> = emptyList(),
    val weekdayMs: Long = 0L,
    val weekendMs: Long = 0L,
    val weekdayPercent: Double = 0.0,
    val weekendPercent: Double = 0.0,
    val activeDays: Int = 0,
    val spanDays: Int = 0,
    val consistencyPercent: Double = 0.0,
    val longestContinuousStreakTracks: Int = 0,
    val longestContinuousStreakMs: Long = 0L,
    val longestContinuousStreakDayKey: String? = null,
    val routineShiftSummary: String? = null
)

@Immutable
data class ArtistIntelligenceProfile(
    val artistName: String,
    val totalListenedMs: Long = 0L,
    val qualifiedPlays: Int = 0,
    val completedPlays: Int = 0,
    val totalSessions: Int = 0,
    val completionRatePercent: Double = 0.0,
    val skipRatePercent: Double = 0.0,
    val loyaltyScorePercent: Double = 0.0,
    val discoveryDateMs: Long? = null,
    val peakMonthLabel: String? = null,
    val topTracks: List<TopEntityStat> = emptyList(),
    val topAlbums: List<TopEntityStat> = emptyList(),
    val associatedGenres: List<String> = emptyList(),
    val associatedTags: List<String> = emptyList()
)

@Immutable
data class AlbumIntelligenceProfile(
    val albumName: String,
    val artistName: String,
    val totalTracksInAlbum: Int = 0,
    val exploredTrackCount: Int = 0,
    val exploredPercent: Double = 0.0,
    val totalListenedMs: Long = 0L,
    val qualifiedPlays: Int = 0,
    val totalSessions: Int = 0,
    val avgCompletionPercent: Double = 0.0,
    val fullAlbumSequentialRuns: Int = 0,
    val mostPlayedTrack: TopEntityStat? = null,
    val leastPlayedTrackName: String? = null,
    val longestGapDays: Int? = null
)

@Immutable
data class GenrePairStat(
    val genreA: String,
    val genreB: String,
    val coListenedMs: Long,
    val trackCount: Int
)

@Immutable
data class GenreFirstExploredStat(
    val genreName: String,
    val firstPlayedMs: Long
)

@Immutable
data class GenreTrendDeltaStat(
    val genreName: String,
    val recent30dMs: Long,
    val prior30dMs: Long,
    val deltaPercent: Double?
)

@Immutable
data class TagPerformanceStat(
    val tagName: String,
    val totalMs: Long,
    val qualifiedPlays: Int,
    val completionRatePercent: Double
)

@Immutable
data class GenreTagIntelligence(
    val shannonDiversityPercent: Double = 0.0,
    val topGenreConcentrationPercent: Double = 0.0,
    val coOccurringPairs: List<GenrePairStat> = emptyList(),
    val firstExploredGenres: List<GenreFirstExploredStat> = emptyList(),
    val recent30dVsPrior30dDeltas: List<GenreTrendDeltaStat> = emptyList(),
    val hashtagPerformance: List<TagPerformanceStat> = emptyList(),
    val unassignedGenreMs: Long = 0L,
    val unassignedGenrePercent: Double = 0.0
)

@Immutable
data class PlaylistIntelligenceProfile(
    val playlistId: Long,
    val totalListenedMs: Long = 0L,
    val qualifiedPlays: Int = 0,
    val totalSessions: Int = 0,
    val lastPlayedMs: Long? = null,
    val topTrack: TopEntityStat? = null,
    val completionRatePercent: Double = 0.0,
    val skipRatePercent: Double = 0.0,
    val activeDaysCount: Int = 0
)

@Immutable
data class DormantRevivalStat(
    val songId: Long?,
    val songTitle: String,
    val artist: String,
    val artworkPath: String?,
    val dormantGapDays: Int,
    val revivedAtMs: Long
)

@Immutable
data class DiscoverySourceStat(
    val sourceType: String,
    val label: String,
    val discoveredCount: Int
)

@Immutable
data class MonthlyDiscoveryPoint(
    val monthKey: String,
    val label: String,
    val newTracksCount: Int
)

@Immutable
data class PersonalDiscoveryMetrics(
    val firstQualifiedTracksCount: Int = 0,
    val firstQualifiedArtistsCount: Int = 0,
    val firstQualifiedAlbumsCount: Int = 0,
    val monthlyDiscoveryRate: List<MonthlyDiscoveryPoint> = emptyList(),
    val sourceBreakdown: List<DiscoverySourceStat> = emptyList(),
    val dormantRevivals: List<DormantRevivalStat> = emptyList(),
    val longestDormantRevival: DormantRevivalStat? = null,
    val discoveredToFavoriteCount: Int = 0,
    val discoveredToFavoritePercent: Double = 0.0
)

enum class ComparisonPreset(val label: String) {
    THIS_WEEK_VS_LAST_WEEK("This Week vs Last Week"),
    THIS_MONTH_VS_LAST_MONTH("This Month vs Last Month"),
    THIS_YEAR_VS_LAST_YEAR("This Year vs Last Year"),
    RECENT_30D_VS_PRIOR_30D("Recent 30d vs Prior 30d"),
    FIRST_HALF_VS_SECOND_HALF("1st Half vs 2nd Half")
}

@Immutable
data class ComparisonDeltaItem(
    val name: String,
    val subtitle: String = "",
    val currentValueFormatted: String,
    val previousValueFormatted: String,
    val currentRaw: Double,
    val previousRaw: Double,
    val percentDelta: Double?,
    val isNew: Boolean = false
)

@Immutable
data class ComparisonResult(
    val preset: ComparisonPreset = ComparisonPreset.THIS_WEEK_VS_LAST_WEEK,
    val currentPeriodLabel: String = "",
    val previousPeriodLabel: String = "",
    val currentTotalMs: Long = 0L,
    val previousTotalMs: Long = 0L,
    val listeningTimeDeltaPercent: Double? = null,
    val currentQualifiedPlays: Int = 0,
    val previousQualifiedPlays: Int = 0,
    val qualifiedPlaysDeltaPercent: Double? = null,
    val currentCompletionPercent: Double = 0.0,
    val previousCompletionPercent: Double = 0.0,
    val completionShiftPoints: Double = 0.0,
    val currentSkipPercent: Double = 0.0,
    val previousSkipPercent: Double = 0.0,
    val skipShiftPoints: Double = 0.0,
    val currentAvgSessionSec: Int = 0,
    val previousAvgSessionSec: Int = 0,
    val currentDominantDaypart: String = "—",
    val previousDominantDaypart: String = "—",
    val topGainers: List<ComparisonDeltaItem> = emptyList(),
    val topDecliners: List<ComparisonDeltaItem> = emptyList(),
    val newcomers: List<String> = emptyList(),
    val dropouts: List<String> = emptyList(),
    val genreGainers: List<ComparisonDeltaItem> = emptyList()
)

@Immutable
data class DeepListeningReport(
    val behaviour: PlaybackBehaviourMetrics = PlaybackBehaviourMetrics(),
    val routine: ListeningRoutineMetrics = ListeningRoutineMetrics(),
    val genreTag: GenreTagIntelligence = GenreTagIntelligence(),
    val discovery: PersonalDiscoveryMetrics = PersonalDiscoveryMetrics()
)

/**
 * Pure, deterministic offline listening-intelligence engine.
 *
 * Documented formula specifications:
 * - **Qualified play**: `isQualifiedPlay == true` OR `completionStatus in {COMPLETED, PARTIAL}`.
 * - **Completion % per session**: Uses `durationAtPlaybackMs` (or library song `durationMs`) when `> 0`:
 *   `clamp((actualListenedMs / durationMs) * 100, 0, 100)`. Falls back cleanly to `100.0` for `COMPLETED`,
 *   `50.0` for `PARTIAL`, `10.0` for `SKIPPED` when duration metadata is absent.
 * - **Multi-genre vs artist attribution**: Genres divide each session's listening time evenly (`1 / genreCount`)
 *   via [GenreAnalyticsCalculator], leaving songs without genres in an explicit `Unclassified` bucket (no guessing).
 *   Artists receive 100% of their tracks' sessions matched by primary artist name.
 * - **Zero-baseline comparisons**: [percentDelta] returns `null` when `previous <= 0.0`, preventing `NaN` or `Infinity`.
 * - **Strict playlist attribution**: [computePlaylistProfile] considers ONLY sessions where
 *   `sourceType == SOURCE_PLAYLIST && sourcePlaylistId == playlistId`.
 */
object DeepListeningIntelligenceEngine {

    private const val ONE_HOUR_MS = 3_600_000L
    private const val ONE_DAY_MS = 86_400_000L
    private const val CONTINUOUS_STREAK_GAP_MS = 20L * 60_000L
    private const val ALBUM_SEQ_GAP_MS = 45L * 60_000L
    private const val DORMANT_REVIVAL_MIN_DAYS = 30

    /**
     * Returns percentage change `((current - previous) / previous) * 100.0`, or `null` if
     * [previous] `<= 0.0` or inputs are non-finite so callers never surface `NaN` or `Infinity`.
     */
    fun percentDelta(current: Double, previous: Double): Double? {
        if (!current.isFinite() || !previous.isFinite() || previous <= 0.0) return null
        val raw = ((current - previous) / previous) * 100.0
        return if (raw.isFinite()) raw else null
    }

    fun sessionCompletionPercent(
        session: ListeningSessionEntity,
        songsById: Map<Long, SongWithRelations> = emptyMap()
    ): Double {
        val songDur = session.durationAtPlaybackMs.takeIf { it > 0L }
            ?: session.songId?.let { songsById[it]?.song?.durationMs }?.takeIf { it > 0L }
            ?: 0L
        return if (songDur > 0L) {
            ((session.actualListenedMs.coerceAtLeast(0L).toDouble() / songDur.toDouble()) * 100.0)
                .coerceIn(0.0, 100.0)
        } else {
            when (session.completionStatus) {
                ListeningSessionEntity.STATUS_COMPLETED -> 100.0
                ListeningSessionEntity.STATUS_PARTIAL -> 50.0
                else -> 10.0
            }
        }
    }

    fun buildDeepReport(
        windowSessions: List<ListeningSessionEntity>,
        allSessions: List<ListeningSessionEntity>,
        songsById: Map<Long, SongWithRelations>,
        genreColorsByNormalized: Map<String, Long> = emptyMap(),
        nowMs: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault()
    ): DeepListeningReport {
        return DeepListeningReport(
            behaviour = computePlaybackBehaviour(windowSessions, songsById, timeZone),
            routine = computeListeningRoutine(windowSessions, timeZone),
            genreTag = computeGenreTagIntelligence(
                windowSessions = windowSessions,
                allSessions = allSessions,
                songsById = songsById,
                genreColorsByNormalized = genreColorsByNormalized,
                nowMs = nowMs
            ),
            discovery = computeDiscoveryMetrics(
                windowSessions = windowSessions,
                allSessions = allSessions,
                songsById = songsById,
                timeZone = timeZone
            )
        )
    }

    fun computePlaybackBehaviour(
        sessions: List<ListeningSessionEntity>,
        songsById: Map<Long, SongWithRelations> = emptyMap(),
        timeZone: TimeZone = TimeZone.getDefault()
    ): PlaybackBehaviourMetrics {
        if (sessions.isEmpty()) return PlaybackBehaviourMetrics()

        var totalMs = 0L
        var qualifiedPlays = 0
        var completionSum = 0.0
        var completedCount = 0
        var partialCount = 0
        var skippedCount = 0
        var manualSkipCount = 0
        var naturalEndCount = 0
        var seekAwayCount = 0
        var totalSeekCount = 0
        var totalSeekDistanceMs = 0L
        var seekDistanceSessionCount = 0
        var backgroundSessions = 0
        var interruptedCount = 0

        sessions.forEach { s ->
            totalMs += s.actualListenedMs.coerceAtLeast(0L)
            if (AnalyticsTimeUtils.resolvedIsQualifiedPlay(s)) qualifiedPlays++
            completionSum += sessionCompletionPercent(s, songsById)
            when (s.completionStatus) {
                ListeningSessionEntity.STATUS_COMPLETED -> completedCount++
                ListeningSessionEntity.STATUS_PARTIAL -> partialCount++
                else -> skippedCount++
            }
            if (s.endReason == ListeningSessionEntity.REASON_SKIPPED_NEXT ||
                s.endReason == ListeningSessionEntity.REASON_SKIPPED_PREVIOUS
            ) {
                manualSkipCount++
            } else if (s.endReason == ListeningSessionEntity.REASON_NATURAL_END) {
                naturalEndCount++
            } else if (s.endReason == ListeningSessionEntity.REASON_SEEK_AWAY) {
                seekAwayCount++
            }
            totalSeekCount += s.seekCount.coerceAtLeast(0)
            if (s.seekCount > 0 && s.totalSeekDistanceMs > 0L) {
                totalSeekDistanceMs += s.totalSeekDistanceMs
                seekDistanceSessionCount += s.seekCount
            }
            if (s.isBackgroundPlayback) backgroundSessions++
            if (s.wasInterrupted || s.endReason == ListeningSessionEntity.REASON_INTERRUPTED) {
                interruptedCount++
            }
        }

        // Replay & revisit cadence computed across ordered sessions per song key
        val ordered = sessions.sortedBy { it.sessionStart }
        var sameDayRepeats = 0
        var sevenDayRepeats = 0
        var bucketSameHour = 0
        var bucketSameDay = 0
        var bucketWithin7d = 0
        var bucket8to30d = 0
        var bucket30PlusD = 0
        var longestGapTrack: RevisitGapStat? = null

        val bySong = ordered.groupBy { s ->
            s.songId?.let { "id:$it" }
                ?: "t:${s.songTitleSnapshot.trim().lowercase(Locale.US)}||${s.artistSnapshot.trim().lowercase(Locale.US)}"
        }

        for ((_, list) in bySong) {
            for (i in 1 until list.size) {
                val prev = list[i - 1]
                val curr = list[i]
                val gapMs = (curr.sessionStart - prev.sessionStart).coerceAtLeast(0L)
                val prevDay = AnalyticsTimeUtils.resolvedLocalDayKey(prev, timeZone)
                val currDay = AnalyticsTimeUtils.resolvedLocalDayKey(curr, timeZone)
                val prevEpoch = AnalyticsTimeUtils.parseEpochDay(prevDay)
                val currEpoch = AnalyticsTimeUtils.parseEpochDay(currDay)
                val calendarDays = if (prevEpoch != null && currEpoch != null) {
                    (currEpoch - prevEpoch).coerceAtLeast(0L).toInt()
                } else {
                    (gapMs / ONE_DAY_MS).toInt()
                }

                if (prevDay == currDay) sameDayRepeats++
                if (calendarDays <= 7) sevenDayRepeats++

                when {
                    gapMs <= ONE_HOUR_MS -> bucketSameHour++
                    prevDay == currDay -> bucketSameDay++
                    calendarDays <= 7 -> bucketWithin7d++
                    calendarDays <= 30 -> bucket8to30d++
                    else -> bucket30PlusD++
                }

                if (calendarDays > (longestGapTrack?.gapDays ?: -1)) {
                    val song = curr.songId?.let { songsById[it]?.song }
                    longestGapTrack = RevisitGapStat(
                        songId = curr.songId,
                        songTitle = song?.title ?: curr.songTitleSnapshot,
                        artist = song?.artist ?: curr.artistSnapshot,
                        gapDays = calendarDays
                    )
                }
            }
        }

        val totalSessions = sessions.size
        val totalD = totalSessions.toDouble()
        val bgPct = WrappedMetricsCalculator.safePercent(backgroundSessions.toDouble(), totalD)

        return PlaybackBehaviourMetrics(
            totalListenedMs = totalMs,
            totalSessions = totalSessions,
            qualifiedPlays = qualifiedPlays,
            avgCompletionPercent = (completionSum / totalD).coerceIn(0.0, 100.0),
            completedCount = completedCount,
            partialCount = partialCount,
            skippedCount = skippedCount,
            completedPercent = WrappedMetricsCalculator.safePercent(completedCount.toDouble(), totalD),
            partialPercent = WrappedMetricsCalculator.safePercent(partialCount.toDouble(), totalD),
            skippedPercent = WrappedMetricsCalculator.safePercent(skippedCount.toDouble(), totalD),
            manualSkipCount = manualSkipCount,
            naturalEndCount = naturalEndCount,
            seekAwayCount = seekAwayCount,
            totalSeekCount = totalSeekCount,
            seeksPerSession = totalSeekCount.toDouble() / totalD,
            avgSeekDistanceMs = if (seekDistanceSessionCount > 0) {
                totalSeekDistanceMs / seekDistanceSessionCount
            } else 0L,
            backgroundSessions = backgroundSessions,
            backgroundPercent = bgPct,
            foregroundPercent = (100.0 - bgPct).coerceIn(0.0, 100.0),
            interruptedCount = interruptedCount,
            sameDayRepeatPlays = sameDayRepeats,
            sevenDayRepeatPlays = sevenDayRepeats,
            replayIntervalBuckets = listOf(
                ReplayBucketStat("Same Hour", bucketSameHour),
                ReplayBucketStat("Same Day", bucketSameDay),
                ReplayBucketStat("Within 7 Days", bucketWithin7d),
                ReplayBucketStat("8–30 Days", bucket8to30d),
                ReplayBucketStat("30+ Days", bucket30PlusD)
            ),
            longestRevisitGapTrack = longestGapTrack?.takeIf { it.gapDays > 0 }
        )
    }

    fun computeListeningRoutine(
        sessions: List<ListeningSessionEntity>,
        timeZone: TimeZone = TimeZone.getDefault()
    ): ListeningRoutineMetrics {
        if (sessions.isEmpty()) return ListeningRoutineMetrics()

        val hourMs = LongArray(24)
        var weekdayMs = 0L
        var weekendMs = 0L
        val activeEpochDays = hashSetOf<Long>()

        sessions.forEach { s ->
            val slices = AnalyticsTimeUtils.splitSessionAcrossLocalHours(s, timeZone)
            if (slices.isEmpty()) {
                AnalyticsTimeUtils.parseEpochDay(AnalyticsTimeUtils.resolvedLocalDayKey(s, timeZone))
                    ?.let { activeEpochDays.add(it) }
            } else {
                slices.forEach { slice ->
                    hourMs[slice.hourOfDay] += slice.durationMs
                    if (slice.weekdayMon0 <= 4) weekdayMs += slice.durationMs else weekendMs += slice.durationMs
                    AnalyticsTimeUtils.parseEpochDay(slice.localDayKey)?.let { activeEpochDays.add(it) }
                }
            }
        }

        val totalDur = (weekdayMs + weekendMs).coerceAtLeast(0L).toDouble()
        val morningMs = (5..11).sumOf { hourMs[it] }
        val afternoonMs = (12..16).sumOf { hourMs[it] }
        val eveningMs = (17..21).sumOf { hourMs[it] }
        val nightMs = listOf(22, 23, 0, 1, 2, 3, 4).sumOf { hourMs[it] }
        val daypartTotal = (morningMs + afternoonMs + eveningMs + nightMs).toDouble()

        val daypartSplit = listOf(
            DaypartStat("Morning (05–11)", morningMs, WrappedMetricsCalculator.safePercent(morningMs.toDouble(), daypartTotal)),
            DaypartStat("Afternoon (12–16)", afternoonMs, WrappedMetricsCalculator.safePercent(afternoonMs.toDouble(), daypartTotal)),
            DaypartStat("Evening (17–21)", eveningMs, WrappedMetricsCalculator.safePercent(eveningMs.toDouble(), daypartTotal)),
            DaypartStat("Night (22–04)", nightMs, WrappedMetricsCalculator.safePercent(nightMs.toDouble(), daypartTotal))
        )

        val minDay = activeEpochDays.minOrNull()
        val maxDay = activeEpochDays.maxOrNull()
        val spanDays = if (minDay != null && maxDay != null) {
            (maxDay - minDay + 1L).toInt().coerceAtLeast(1)
        } else 0
        val consistencyPct = WrappedMetricsCalculator.safePercent(activeEpochDays.size.toDouble(), spanDays.toDouble())

        // Continuous listening sitting streak (consecutive sessions with gap <= 20 min)
        val sorted = sessions.filter { it.actualListenedMs > 0L }
            .sortedWith(compareBy<ListeningSessionEntity> { it.sessionStart }.thenBy { it.sessionEnd })
        var bestTracks = 0
        var bestMs = 0L
        var bestDay: String? = null
        if (sorted.isNotEmpty()) {
            var curTracks = 1
            var curMs = sorted[0].actualListenedMs
            var curEnd = max(sorted[0].sessionEnd, sorted[0].sessionStart + sorted[0].actualListenedMs)
            var curDay = AnalyticsTimeUtils.resolvedLocalDayKey(sorted[0], timeZone)
            bestTracks = curTracks
            bestMs = curMs
            bestDay = curDay

            for (i in 1 until sorted.size) {
                val next = sorted[i]
                val gap = next.sessionStart - curEnd
                if (gap <= CONTINUOUS_STREAK_GAP_MS) {
                    curTracks++
                    curMs += next.actualListenedMs
                    curEnd = max(curEnd, max(next.sessionEnd, next.sessionStart + next.actualListenedMs))
                } else {
                    if (curTracks > bestTracks || (curTracks == bestTracks && curMs > bestMs)) {
                        bestTracks = curTracks
                        bestMs = curMs
                        bestDay = curDay
                    }
                    curTracks = 1
                    curMs = next.actualListenedMs
                    curEnd = max(next.sessionEnd, next.sessionStart + next.actualListenedMs)
                    curDay = AnalyticsTimeUtils.resolvedLocalDayKey(next, timeZone)
                }
            }
            if (curTracks > bestTracks || (curTracks == bestTracks && curMs > bestMs)) {
                bestTracks = curTracks
                bestMs = curMs
                bestDay = curDay
            }
        }

        // First-half vs second-half dominant daypart routine shift
        val shiftSummary = if (sorted.size >= 4) {
            val mid = sorted.size / 2
            val firstDom = dominantDaypartName(sorted.subList(0, mid), timeZone)
            val secondDom = dominantDaypartName(sorted.subList(mid, sorted.size), timeZone)
            if (firstDom != null && secondDom != null) {
                if (firstDom == secondDom) {
                    "Steady $secondDom listener across this period"
                } else {
                    "Shifted from $firstDom to $secondDom"
                }
            } else null
        } else null

        return ListeningRoutineMetrics(
            hourlyMs = hourMs.toList(),
            daypartSplit = daypartSplit,
            weekdayMs = weekdayMs,
            weekendMs = weekendMs,
            weekdayPercent = WrappedMetricsCalculator.safePercent(weekdayMs.toDouble(), totalDur),
            weekendPercent = WrappedMetricsCalculator.safePercent(weekendMs.toDouble(), totalDur),
            activeDays = activeEpochDays.size,
            spanDays = spanDays,
            consistencyPercent = consistencyPct,
            longestContinuousStreakTracks = bestTracks,
            longestContinuousStreakMs = bestMs,
            longestContinuousStreakDayKey = bestDay,
            routineShiftSummary = shiftSummary
        )
    }

    fun computeArtistProfile(
        artistName: String,
        allSessions: List<ListeningSessionEntity>,
        songsById: Map<Long, SongWithRelations>,
        timeZone: TimeZone = TimeZone.getDefault()
    ): ArtistIntelligenceProfile? {
        val targetNorm = ArtistNormalizer.normalizeKey(artistName)
        if (targetNorm.isEmpty()) return null

        val artistSongs = songsById.values.filter { rel ->
            ArtistCreditResolver.matchesArtist(rel, artistName)
        }
        val artistSessions = allSessions.filter { s ->
            ArtistCreditResolver.resolveSessionArtists(s, songsById).any { it.first == targetNorm }
        }

        if (artistSongs.isEmpty() && artistSessions.isEmpty()) return null

        val displayName = artistSongs
            .flatMap { it.artists }
            .firstOrNull { it.normalizedKey == targetNorm }
            ?.name
            ?: ArtistNormalizer.cleanDisplayName(artistName).ifBlank { artistName }

        val totalMs = artistSessions.sumOf { it.actualListenedMs.coerceAtLeast(0L) }
        val qualified = artistSessions.count { AnalyticsTimeUtils.resolvedIsQualifiedPlay(it) }
        val completed = artistSessions.count { it.completionStatus == ListeningSessionEntity.STATUS_COMPLETED }
        val manualSkips = artistSessions.count {
            it.endReason == ListeningSessionEntity.REASON_SKIPPED_NEXT ||
                it.endReason == ListeningSessionEntity.REASON_SKIPPED_PREVIOUS
        }
        val completionPct = WrappedMetricsCalculator.safePercent(completed.toDouble(), artistSessions.size.toDouble())
        val skipPct = WrappedMetricsCalculator.safePercent(manualSkips.toDouble(), artistSessions.size.toDouble())
        val loyaltyPct = WrappedMetricsCalculator.safePercent(artistSessions.size.toDouble(), allSessions.size.toDouble())

        val discoveryMs = artistSessions
            .filter { AnalyticsTimeUtils.resolvedIsQualifiedPlay(it) }
            .minOfOrNull { it.sessionStart }
            ?: artistSessions.minOfOrNull { it.sessionStart }

        val peakMonth = artistSessions
            .groupBy { AnalyticsTimeUtils.resolvedYearMonthKey(it, timeZone) }
            .maxByOrNull { (_, grp) -> grp.sumOf { it.actualListenedMs.coerceAtLeast(0L) } }
            ?.key
            ?.let { formatYearMonthLabel(it) }

        val topTracks = artistSessions
            .groupBy { it.songId ?: (-1L * it.songTitleSnapshot.hashCode()) }
            .map { (_, grp) ->
                val first = grp.first()
                val song = first.songId?.let { songsById[it]?.song }
                TopEntityStat(
                    name = song?.title ?: first.songTitleSnapshot,
                    subtitle = song?.album ?: first.albumSnapshot,
                    playCount = grp.count { AnalyticsTimeUtils.resolvedIsQualifiedPlay(it) }.coerceAtLeast(grp.size),
                    totalMs = grp.sumOf { it.actualListenedMs.coerceAtLeast(0L) },
                    artworkPath = song?.artworkPath,
                    songId = first.songId
                )
            }
            .sortedWith(compareByDescending<TopEntityStat> { it.totalMs }.thenByDescending { it.playCount })
            .take(5)

        val topAlbums = artistSessions
            .mapNotNull { s ->
                val song = s.songId?.let { songsById[it]?.song }
                val alb = (song?.album ?: s.albumSnapshot).takeIf { it.isNotBlank() && it != "Unknown Album" }
                    ?: return@mapNotNull null
                alb to s
            }
            .groupBy({ it.first }, { it.second })
            .map { (albumName, grp) ->
                val art = grp.firstNotNullOfOrNull { s -> s.songId?.let { songsById[it]?.song?.artworkPath } }
                TopEntityStat(
                    name = albumName,
                    subtitle = "${grp.map { it.songTitleSnapshot }.toSet().size} tracks",
                    playCount = grp.size,
                    totalMs = grp.sumOf { it.actualListenedMs.coerceAtLeast(0L) },
                    artworkPath = art
                )
            }
            .sortedByDescending { it.totalMs }
            .take(5)

        val genres = artistSongs.flatMap { it.genres }.map { it.name }.distinct().sorted()
        val tags = artistSongs.flatMap { it.tags }.map { "#${it.name}" }.distinct().sorted()

        return ArtistIntelligenceProfile(
            artistName = displayName,
            totalListenedMs = totalMs,
            qualifiedPlays = qualified,
            completedPlays = completed,
            totalSessions = artistSessions.size,
            completionRatePercent = completionPct,
            skipRatePercent = skipPct,
            loyaltyScorePercent = loyaltyPct,
            discoveryDateMs = discoveryMs,
            peakMonthLabel = peakMonth,
            topTracks = topTracks,
            topAlbums = topAlbums,
            associatedGenres = genres,
            associatedTags = tags
        )
    }

    fun computeAlbumProfile(
        albumName: String,
        allSessions: List<ListeningSessionEntity>,
        songsById: Map<Long, SongWithRelations>,
        timeZone: TimeZone = TimeZone.getDefault()
    ): AlbumIntelligenceProfile? {
        val targetNorm = albumName.trim().lowercase(Locale.US)
        if (targetNorm.isEmpty()) return null

        val albumSongs = songsById.values.filter {
            it.song.album.trim().lowercase(Locale.US) == targetNorm
        }
        val albumSongIds = albumSongs.map { it.song.id }.toSet()

        val sortedAll = allSessions.sortedBy { it.sessionStart }
        val albumSessions = sortedAll.filter { s ->
            val songAlbum = s.songId?.let { songsById[it]?.song?.album } ?: s.albumSnapshot
            (s.songId != null && s.songId in albumSongIds) ||
                songAlbum.trim().lowercase(Locale.US) == targetNorm
        }

        val displayAlbum = albumSongs.firstOrNull()?.song?.album ?: albumName
        val displayArtist = albumSongs.firstOrNull()?.song?.albumArtist
            ?: albumSongs.firstOrNull()?.song?.artist
            ?: albumSessions.firstOrNull()?.artistSnapshot
            ?: "Unknown Artist"

        val totalMs = albumSessions.sumOf { it.actualListenedMs.coerceAtLeast(0L) }
        val qualified = albumSessions.count { AnalyticsTimeUtils.resolvedIsQualifiedPlay(it) }
        val avgComp = if (albumSessions.isNotEmpty()) {
            albumSessions.map { sessionCompletionPercent(it, songsById) }.average().coerceIn(0.0, 100.0)
        } else 0.0

        val playedTrackKeys = albumSessions.map { s ->
            s.songId?.let { "id:$it" } ?: "t:${s.songTitleSnapshot.trim().lowercase(Locale.US)}"
        }.toSet()

        // Sequential album runs: consecutive sessions in the timeline belonging to this album
        // covering >= 2 distinct tracks with gap <= 45 min.
        var sequentialRuns = 0
        var runDistinct = hashSetOf<String>()
        var lastRunEndMs = 0L
        sortedAll.forEach { s ->
            val belongs = (s.songId != null && s.songId in albumSongIds) ||
                ((s.songId?.let { songsById[it]?.song?.album } ?: s.albumSnapshot)
                    .trim().lowercase(Locale.US) == targetNorm)
            val key = s.songId?.let { "id:$it" } ?: s.songTitleSnapshot.lowercase(Locale.US)
            if (belongs) {
                if (runDistinct.isEmpty() || (s.sessionStart - lastRunEndMs) <= ALBUM_SEQ_GAP_MS) {
                    runDistinct.add(key)
                    lastRunEndMs = max(lastRunEndMs, max(s.sessionEnd, s.sessionStart + s.actualListenedMs))
                } else {
                    if (runDistinct.size >= 2) sequentialRuns++
                    runDistinct = hashSetOf(key)
                    lastRunEndMs = max(s.sessionEnd, s.sessionStart + s.actualListenedMs)
                }
            } else {
                if (runDistinct.size >= 2) sequentialRuns++
                runDistinct.clear()
                lastRunEndMs = 0L
            }
        }
        if (runDistinct.size >= 2) sequentialRuns++

        val perTrack = albumSessions.groupBy { s ->
            s.songId?.let { "id:$it" } ?: "t:${s.songTitleSnapshot.trim().lowercase(Locale.US)}"
        }.map { (_, grp) ->
            val first = grp.first()
            val song = first.songId?.let { songsById[it]?.song }
            TopEntityStat(
                name = song?.title ?: first.songTitleSnapshot,
                subtitle = song?.artist ?: first.artistSnapshot,
                playCount = grp.size,
                totalMs = grp.sumOf { it.actualListenedMs.coerceAtLeast(0L) },
                artworkPath = song?.artworkPath,
                songId = first.songId
            )
        }.sortedWith(compareByDescending<TopEntityStat> { it.totalMs }.thenByDescending { it.playCount })

        val unplayedTrack = albumSongs
            .firstOrNull { rel -> "id:${rel.song.id}" !in playedTrackKeys }
            ?.song?.title
        val leastPlayed = unplayedTrack ?: perTrack.lastOrNull()?.name

        // Longest gap between plays of this album
        var longestGapDays: Int? = null
        for (i in 1 until albumSessions.size) {
            val prevEpoch = AnalyticsTimeUtils.parseEpochDay(
                AnalyticsTimeUtils.resolvedLocalDayKey(albumSessions[i - 1], timeZone)
            )
            val currEpoch = AnalyticsTimeUtils.parseEpochDay(
                AnalyticsTimeUtils.resolvedLocalDayKey(albumSessions[i], timeZone)
            )
            if (prevEpoch != null && currEpoch != null) {
                val gap = (currEpoch - prevEpoch).coerceAtLeast(0L).toInt()
                if (longestGapDays == null || gap > longestGapDays) longestGapDays = gap
            }
        }

        val totalTracks = albumSongs.size.coerceAtLeast(playedTrackKeys.size)
        val exploredCount = playedTrackKeys.size.coerceAtMost(totalTracks)

        return AlbumIntelligenceProfile(
            albumName = displayAlbum,
            artistName = displayArtist,
            totalTracksInAlbum = totalTracks,
            exploredTrackCount = exploredCount,
            exploredPercent = WrappedMetricsCalculator.safePercent(exploredCount.toDouble(), totalTracks.toDouble()),
            totalListenedMs = totalMs,
            qualifiedPlays = qualified,
            totalSessions = albumSessions.size,
            avgCompletionPercent = avgComp,
            fullAlbumSequentialRuns = sequentialRuns,
            mostPlayedTrack = perTrack.firstOrNull(),
            leastPlayedTrackName = leastPlayed,
            longestGapDays = longestGapDays?.takeIf { it > 0 }
        )
    }

    fun computePlaylistProfile(
        playlistId: Long,
        sessions: List<ListeningSessionEntity>,
        songsById: Map<Long, SongWithRelations> = emptyMap(),
        timeZone: TimeZone = TimeZone.getDefault()
    ): PlaylistIntelligenceProfile {
        val strict = sessions.filter {
            it.sourceType == ListeningSessionEntity.SOURCE_PLAYLIST && it.sourcePlaylistId == playlistId
        }
        if (strict.isEmpty()) return PlaylistIntelligenceProfile(playlistId = playlistId)

        val totalMs = strict.sumOf { it.actualListenedMs.coerceAtLeast(0L) }
        val qualified = strict.count { AnalyticsTimeUtils.resolvedIsQualifiedPlay(it) }
        val completed = strict.count { it.completionStatus == ListeningSessionEntity.STATUS_COMPLETED }
        val manualSkips = strict.count {
            it.endReason == ListeningSessionEntity.REASON_SKIPPED_NEXT ||
                it.endReason == ListeningSessionEntity.REASON_SKIPPED_PREVIOUS
        }
        val lastPlayed = strict.maxOf { it.sessionStart }
        val activeDays = strict.map { AnalyticsTimeUtils.resolvedLocalDayKey(it, timeZone) }.toSet().size

        val topTrack = strict
            .groupBy { it.songId ?: (-1L * it.songTitleSnapshot.hashCode()) }
            .map { (_, grp) ->
                val first = grp.first()
                val song = first.songId?.let { songsById[it]?.song }
                TopEntityStat(
                    name = song?.title ?: first.songTitleSnapshot,
                    subtitle = song?.artist ?: first.artistSnapshot,
                    playCount = grp.count { AnalyticsTimeUtils.resolvedIsQualifiedPlay(it) }.coerceAtLeast(grp.size),
                    totalMs = grp.sumOf { it.actualListenedMs.coerceAtLeast(0L) },
                    artworkPath = song?.artworkPath,
                    songId = first.songId
                )
            }
            .maxWithOrNull(compareBy<TopEntityStat> { it.totalMs }.thenBy { it.playCount })

        return PlaylistIntelligenceProfile(
            playlistId = playlistId,
            totalListenedMs = totalMs,
            qualifiedPlays = qualified,
            totalSessions = strict.size,
            lastPlayedMs = lastPlayed,
            topTrack = topTrack,
            completionRatePercent = WrappedMetricsCalculator.safePercent(completed.toDouble(), strict.size.toDouble()),
            skipRatePercent = WrappedMetricsCalculator.safePercent(manualSkips.toDouble(), strict.size.toDouble()),
            activeDaysCount = activeDays
        )
    }

    fun computeGenreTagIntelligence(
        windowSessions: List<ListeningSessionEntity>,
        allSessions: List<ListeningSessionEntity>,
        songsById: Map<Long, SongWithRelations>,
        genreColorsByNormalized: Map<String, Long> = emptyMap(),
        nowMs: Long = System.currentTimeMillis()
    ): GenreTagIntelligence {
        val breakdown = GenreAnalyticsCalculator.computeBreakdown(windowSessions, songsById, genreColorsByNormalized)
        val classified = breakdown.filter { !it.isUnclassified && it.totalMs > 0L }
        val unassigned = breakdown.firstOrNull { it.isUnclassified }

        // Shannon diversity normalized to [0, 100] over classified genres
        val classifiedTotal = classified.sumOf { it.totalMs }.toDouble()
        val shannonPct = if (classified.size <= 1 || classifiedTotal <= 0.0) {
            0.0
        } else {
            val entropy = classified.sumOf { stat ->
                val p = stat.totalMs.toDouble() / classifiedTotal
                if (p > 0.0) -p * ln(p) else 0.0
            }
            val maxEntropy = ln(classified.size.toDouble())
            if (maxEntropy > 0.0) ((entropy / maxEntropy) * 100.0).coerceIn(0.0, 100.0) else 0.0
        }

        val topConcentration = if (classifiedTotal > 0.0 && classified.isNotEmpty()) {
            WrappedMetricsCalculator.safePercent(classified.first().totalMs.toDouble(), classifiedTotal)
        } else 0.0

        // Co-occurring genre pairs on multi-genre played tracks
        data class PairAcc(var ms: Long = 0L, val songKeys: HashSet<String> = hashSetOf())
        val pairMap = LinkedHashMap<Pair<String, String>, PairAcc>()
        windowSessions.forEach { s ->
            val genreNames = resolveGenreNames(s, songsById).distinct().sorted()
            if (genreNames.size >= 2) {
                val sKey = s.songId?.toString() ?: s.songTitleSnapshot
                for (i in genreNames.indices) {
                    for (j in i + 1 until genreNames.size) {
                        val key = genreNames[i] to genreNames[j]
                        val acc = pairMap.getOrPut(key) { PairAcc() }
                        acc.ms += s.actualListenedMs.coerceAtLeast(0L)
                        acc.songKeys.add(sKey)
                    }
                }
            }
        }
        val coPairs = pairMap.entries
            .map { (k, acc) ->
                GenrePairStat(
                    genreA = k.first,
                    genreB = k.second,
                    coListenedMs = acc.ms,
                    trackCount = acc.songKeys.size
                )
            }
            .sortedByDescending { it.coListenedMs }
            .take(5)

        // First explored date per genre across all sessions
        val firstByGenre = HashMap<String, Long>()
        allSessions.sortedBy { it.sessionStart }.forEach { s ->
            resolveGenreNames(s, songsById).forEach { name ->
                firstByGenre.putIfAbsent(name, s.sessionStart)
            }
        }
        val firstExplored = firstByGenre.entries
            .map { GenreFirstExploredStat(it.key, it.value) }
            .sortedBy { it.firstPlayedMs }
            .take(8)

        // Recent 30d vs Prior 30d genre trend deltas
        val recentStart = nowMs - 30L * ONE_DAY_MS
        val priorStart = nowMs - 60L * ONE_DAY_MS
        val recentMap = GenreAnalyticsCalculator.computeBreakdown(
            allSessions.filter { it.sessionStart in recentStart..nowMs },
            songsById,
            genreColorsByNormalized
        ).filter { !it.isUnclassified }.associateBy { it.name }
        val priorMap = GenreAnalyticsCalculator.computeBreakdown(
            allSessions.filter { it.sessionStart >= priorStart && it.sessionStart < recentStart },
            songsById,
            genreColorsByNormalized
        ).filter { !it.isUnclassified }.associateBy { it.name }

        val trendDeltas = (recentMap.keys + priorMap.keys)
            .map { name ->
                val recMs = recentMap[name]?.totalMs ?: 0L
                val priMs = priorMap[name]?.totalMs ?: 0L
                GenreTrendDeltaStat(
                    genreName = name,
                    recent30dMs = recMs,
                    prior30dMs = priMs,
                    deltaPercent = percentDelta(recMs.toDouble(), priMs.toDouble())
                )
            }
            .sortedByDescending { it.recent30dMs + it.prior30dMs }
            .take(6)

        // Hashtag performance
        data class TagAcc(var ms: Long = 0L, var qualified: Int = 0, var completed: Int = 0, var total: Int = 0)
        val tagMap = HashMap<String, TagAcc>()
        windowSessions.forEach { s ->
            val tags = s.songId?.let { songsById[it]?.tags }.orEmpty()
            tags.forEach { t ->
                val acc = tagMap.getOrPut(t.name) { TagAcc() }
                acc.ms += s.actualListenedMs.coerceAtLeast(0L)
                acc.total++
                if (AnalyticsTimeUtils.resolvedIsQualifiedPlay(s)) acc.qualified++
                if (s.completionStatus == ListeningSessionEntity.STATUS_COMPLETED) acc.completed++
            }
        }
        val hashtagPerf = tagMap.entries
            .map { (name, acc) ->
                TagPerformanceStat(
                    tagName = "#$name",
                    totalMs = acc.ms,
                    qualifiedPlays = acc.qualified,
                    completionRatePercent = WrappedMetricsCalculator.safePercent(acc.completed.toDouble(), acc.total.toDouble())
                )
            }
            .sortedByDescending { it.totalMs }
            .take(8)

        return GenreTagIntelligence(
            shannonDiversityPercent = shannonPct,
            topGenreConcentrationPercent = topConcentration,
            coOccurringPairs = coPairs,
            firstExploredGenres = firstExplored,
            recent30dVsPrior30dDeltas = trendDeltas,
            hashtagPerformance = hashtagPerf,
            unassignedGenreMs = unassigned?.totalMs ?: 0L,
            unassignedGenrePercent = unassigned?.percentage ?: 0.0
        )
    }

    fun computeDiscoveryMetrics(
        windowSessions: List<ListeningSessionEntity>,
        allSessions: List<ListeningSessionEntity>,
        songsById: Map<Long, SongWithRelations>,
        timeZone: TimeZone = TimeZone.getDefault()
    ): PersonalDiscoveryMetrics {
        if (allSessions.isEmpty() || windowSessions.isEmpty()) return PersonalDiscoveryMetrics()

        val minWindowMs = windowSessions.minOf { it.sessionStart }
        val maxWindowMs = windowSessions.maxOf { it.sessionStart }

        val firstQualifiedByTrack = HashMap<String, ListeningSessionEntity>()
        val firstQualifiedByArtist = HashMap<String, Long>()
        val firstQualifiedByAlbum = HashMap<String, Long>()

        val sortedAll = allSessions.sortedBy { it.sessionStart }
        sortedAll.forEach { s ->
            if (!AnalyticsTimeUtils.resolvedIsQualifiedPlay(s)) return@forEach
            val song = s.songId?.let { songsById[it]?.song }
            val trackKey = s.songId?.let { "id:$it" }
                ?: "t:${s.songTitleSnapshot.trim().lowercase(Locale.US)}||${s.artistSnapshot.trim().lowercase(Locale.US)}"
            firstQualifiedByTrack.putIfAbsent(trackKey, s)

            val resolvedArtists = ArtistCreditResolver.resolveSessionArtists(s, songsById)
            resolvedArtists.forEach { (normKey, _) ->
                firstQualifiedByArtist.putIfAbsent(normKey, s.sessionStart)
            }
            val album = (song?.album ?: s.albumSnapshot).trim()
            if (album.isNotBlank() && album != "Unknown Album") {
                firstQualifiedByAlbum.putIfAbsent(album.lowercase(Locale.US), s.sessionStart)
            }
        }

        val discoveredTracksInWindow = firstQualifiedByTrack.values.filter {
            it.sessionStart in minWindowMs..maxWindowMs
        }
        val firstArtistsInWindow = firstQualifiedByArtist.values.count { it in minWindowMs..maxWindowMs }
        val firstAlbumsInWindow = firstQualifiedByAlbum.values.count { it in minWindowMs..maxWindowMs }

        val shortLabelFmt = SimpleDateFormat("MMM ''yy", Locale.US)
        val monthlyRate = discoveredTracksInWindow
            .groupBy { AnalyticsTimeUtils.resolvedYearMonthKey(it, timeZone) }
            .entries
            .sortedBy { it.key }
            .takeLast(12)
            .map { (ym, list) ->
                MonthlyDiscoveryPoint(
                    monthKey = ym,
                    label = formatYearMonthShort(ym, shortLabelFmt),
                    newTracksCount = list.size
                )
            }

        val sourceBreakdown = discoveredTracksInWindow
            .groupBy { s ->
                s.sourceType.takeIf { it.isNotBlank() } ?: ListeningSessionEntity.inferSourceType(s.playbackSource)
            }
            .map { (src, grp) ->
                DiscoverySourceStat(
                    sourceType = src,
                    label = humanReadableSource(src),
                    discoveredCount = grp.size
                )
            }
            .sortedByDescending { it.discoveredCount }

        // Dormant revivals: track had a gap >= 30 calendar days and was played again inside the active window
        val revivals = mutableListOf<DormantRevivalStat>()
        sortedAll.groupBy { s ->
            s.songId?.let { "id:$it" }
                ?: "t:${s.songTitleSnapshot.trim().lowercase(Locale.US)}||${s.artistSnapshot.trim().lowercase(Locale.US)}"
        }.values.forEach { list ->
            var trackBestRevival: DormantRevivalStat? = null
            for (i in 1 until list.size) {
                val prev = list[i - 1]
                val curr = list[i]
                if (curr.sessionStart !in minWindowMs..maxWindowMs) continue
                val prevEpoch = AnalyticsTimeUtils.parseEpochDay(AnalyticsTimeUtils.resolvedLocalDayKey(prev, timeZone))
                val currEpoch = AnalyticsTimeUtils.parseEpochDay(AnalyticsTimeUtils.resolvedLocalDayKey(curr, timeZone))
                val gapDays = if (prevEpoch != null && currEpoch != null) {
                    (currEpoch - prevEpoch).toInt()
                } else {
                    ((curr.sessionStart - prev.sessionStart) / ONE_DAY_MS).toInt()
                }
                if (gapDays >= DORMANT_REVIVAL_MIN_DAYS) {
                    val song = curr.songId?.let { songsById[it]?.song }
                    val candidate = DormantRevivalStat(
                        songId = curr.songId,
                        songTitle = song?.title ?: curr.songTitleSnapshot,
                        artist = song?.artist ?: curr.artistSnapshot,
                        artworkPath = song?.artworkPath,
                        dormantGapDays = gapDays,
                        revivedAtMs = curr.sessionStart
                    )
                    val existingBest = trackBestRevival
                    if (existingBest == null || candidate.dormantGapDays > existingBest.dormantGapDays) {
                        trackBestRevival = candidate
                    }
                }
            }
            trackBestRevival?.let { revivals += it }
        }
        val sortedRevivals = revivals.sortedByDescending { it.dormantGapDays }.take(8)

        val discoveredWithLibraryIds = discoveredTracksInWindow.mapNotNull { it.songId }.distinct()
        val favConverted = discoveredWithLibraryIds.count { id ->
            val song = songsById[id]?.song
            song != null && (song.isFavorite || song.rating >= 4)
        }
        val favPct = WrappedMetricsCalculator.safePercent(
            favConverted.toDouble(),
            discoveredWithLibraryIds.size.toDouble()
        )

        return PersonalDiscoveryMetrics(
            firstQualifiedTracksCount = discoveredTracksInWindow.size,
            firstQualifiedArtistsCount = firstArtistsInWindow,
            firstQualifiedAlbumsCount = firstAlbumsInWindow,
            monthlyDiscoveryRate = monthlyRate,
            sourceBreakdown = sourceBreakdown,
            dormantRevivals = sortedRevivals,
            longestDormantRevival = sortedRevivals.firstOrNull(),
            discoveredToFavoriteCount = favConverted,
            discoveredToFavoritePercent = favPct
        )
    }

    fun computeComparison(
        preset: ComparisonPreset,
        allSessions: List<ListeningSessionEntity>,
        songsById: Map<Long, SongWithRelations>,
        genreColorsByNormalized: Map<String, Long> = emptyMap(),
        nowMs: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault()
    ): ComparisonResult {
        val (curLabel, prevLabel, curSessions, prevSessions) = partitionForComparison(
            preset = preset,
            allSessions = allSessions,
            nowMs = nowMs,
            timeZone = timeZone
        )

        val curMs = curSessions.sumOf { it.actualListenedMs.coerceAtLeast(0L) }
        val prevMs = prevSessions.sumOf { it.actualListenedMs.coerceAtLeast(0L) }
        val curQualified = curSessions.count { AnalyticsTimeUtils.resolvedIsQualifiedPlay(it) }
        val prevQualified = prevSessions.count { AnalyticsTimeUtils.resolvedIsQualifiedPlay(it) }

        val curComp = if (curSessions.isNotEmpty()) {
            curSessions.map { sessionCompletionPercent(it, songsById) }.average().coerceIn(0.0, 100.0)
        } else 0.0
        val prevComp = if (prevSessions.isNotEmpty()) {
            prevSessions.map { sessionCompletionPercent(it, songsById) }.average().coerceIn(0.0, 100.0)
        } else 0.0

        val curSkips = curSessions.count {
            it.endReason == ListeningSessionEntity.REASON_SKIPPED_NEXT ||
                it.endReason == ListeningSessionEntity.REASON_SKIPPED_PREVIOUS
        }
        val prevSkips = prevSessions.count {
            it.endReason == ListeningSessionEntity.REASON_SKIPPED_NEXT ||
                it.endReason == ListeningSessionEntity.REASON_SKIPPED_PREVIOUS
        }
        val curSkipPct = WrappedMetricsCalculator.safePercent(curSkips.toDouble(), curSessions.size.toDouble())
        val prevSkipPct = WrappedMetricsCalculator.safePercent(prevSkips.toDouble(), prevSessions.size.toDouble())

        val curAvgSec = if (curSessions.isNotEmpty()) ((curMs / curSessions.size) / 1000L).toInt() else 0
        val prevAvgSec = if (prevSessions.isNotEmpty()) ((prevMs / prevSessions.size) / 1000L).toInt() else 0

        val curDomDaypart = dominantDaypartName(curSessions, timeZone) ?: "—"
        val prevDomDaypart = dominantDaypartName(prevSessions, timeZone) ?: "—"

        // Artist + Track level gainers/decliners
        val curArtists = artistMsMap(curSessions, songsById)
        val prevArtists = artistMsMap(prevSessions, songsById)
        val allArtistKeys = curArtists.keys + prevArtists.keys

        val artistDeltas = allArtistKeys.map { k ->
            val curEntry = curArtists[k]
            val prevEntry = prevArtists[k]
            val name = curEntry?.first ?: prevEntry?.first ?: k
            val cMs = curEntry?.second ?: 0L
            val pMs = prevEntry?.second ?: 0L
            ComparisonDeltaItem(
                name = name,
                subtitle = "Artist",
                currentValueFormatted = com.example.core.FormatUtils.formatListeningTime(cMs),
                previousValueFormatted = com.example.core.FormatUtils.formatListeningTime(pMs),
                currentRaw = cMs.toDouble(),
                previousRaw = pMs.toDouble(),
                percentDelta = percentDelta(cMs.toDouble(), pMs.toDouble()),
                isNew = pMs == 0L && cMs > 0L
            )
        }

        val gainers = artistDeltas
            .filter { it.currentRaw > it.previousRaw }
            .sortedByDescending { it.currentRaw - it.previousRaw }
            .take(5)

        val decliners = artistDeltas
            .filter { it.previousRaw > it.currentRaw }
            .sortedByDescending { it.previousRaw - it.currentRaw }
            .take(5)

        val newcomers = allArtistKeys
            .filter { k -> (curArtists[k]?.second ?: 0L) > 0L && (prevArtists[k]?.second ?: 0L) == 0L }
            .mapNotNull { curArtists[it]?.first }
            .take(6)

        val dropouts = allArtistKeys
            .filter { k -> (prevArtists[k]?.second ?: 0L) > 0L && (curArtists[k]?.second ?: 0L) == 0L }
            .mapNotNull { prevArtists[it]?.first }
            .take(6)

        val curGenres = GenreAnalyticsCalculator.computeBreakdown(curSessions, songsById, genreColorsByNormalized)
            .filter { !it.isUnclassified }.associateBy { it.name }
        val prevGenres = GenreAnalyticsCalculator.computeBreakdown(prevSessions, songsById, genreColorsByNormalized)
            .filter { !it.isUnclassified }.associateBy { it.name }

        val genreGainers = (curGenres.keys + prevGenres.keys).map { gName ->
            val cMs = curGenres[gName]?.totalMs ?: 0L
            val pMs = prevGenres[gName]?.totalMs ?: 0L
            ComparisonDeltaItem(
                name = gName,
                subtitle = "Genre",
                currentValueFormatted = com.example.core.FormatUtils.formatListeningTime(cMs),
                previousValueFormatted = com.example.core.FormatUtils.formatListeningTime(pMs),
                currentRaw = cMs.toDouble(),
                previousRaw = pMs.toDouble(),
                percentDelta = percentDelta(cMs.toDouble(), pMs.toDouble()),
                isNew = pMs == 0L && cMs > 0L
            )
        }.sortedByDescending { abs(it.currentRaw - it.previousRaw) }.take(6)

        return ComparisonResult(
            preset = preset,
            currentPeriodLabel = curLabel,
            previousPeriodLabel = prevLabel,
            currentTotalMs = curMs,
            previousTotalMs = prevMs,
            listeningTimeDeltaPercent = percentDelta(curMs.toDouble(), prevMs.toDouble()),
            currentQualifiedPlays = curQualified,
            previousQualifiedPlays = prevQualified,
            qualifiedPlaysDeltaPercent = percentDelta(curQualified.toDouble(), prevQualified.toDouble()),
            currentCompletionPercent = curComp,
            previousCompletionPercent = prevComp,
            completionShiftPoints = curComp - prevComp,
            currentSkipPercent = curSkipPct,
            previousSkipPercent = prevSkipPct,
            skipShiftPoints = curSkipPct - prevSkipPct,
            currentAvgSessionSec = curAvgSec,
            previousAvgSessionSec = prevAvgSec,
            currentDominantDaypart = curDomDaypart,
            previousDominantDaypart = prevDomDaypart,
            topGainers = gainers,
            topDecliners = decliners,
            newcomers = newcomers,
            dropouts = dropouts,
            genreGainers = genreGainers
        )
    }

    private data class ComparisonPartition(
        val curLabel: String,
        val prevLabel: String,
        val curSessions: List<ListeningSessionEntity>,
        val prevSessions: List<ListeningSessionEntity>
    )

    private fun partitionForComparison(
        preset: ComparisonPreset,
        allSessions: List<ListeningSessionEntity>,
        nowMs: Long,
        timeZone: TimeZone
    ): ComparisonPartition {
        return when (preset) {
            ComparisonPreset.THIS_WEEK_VS_LAST_WEEK -> {
                val thisWeekStart = AnalyticsTimeUtils.startOfDaysAgoMillis(6, nowMs, timeZone)
                val lastWeekStart = AnalyticsTimeUtils.startOfDaysAgoMillis(13, nowMs, timeZone)
                ComparisonPartition(
                    curLabel = "Last 7 Days",
                    prevLabel = "Prior 7 Days",
                    curSessions = allSessions.filter { it.sessionStart >= thisWeekStart && it.sessionStart <= nowMs },
                    prevSessions = allSessions.filter { it.sessionStart >= lastWeekStart && it.sessionStart < thisWeekStart }
                )
            }
            ComparisonPreset.THIS_MONTH_VS_LAST_MONTH -> {
                val cal = Calendar.getInstance(timeZone).apply {
                    timeInMillis = nowMs
                    set(Calendar.DAY_OF_MONTH, 1)
                    set(Calendar.HOUR_OF_DAY, 0)
                    set(Calendar.MINUTE, 0)
                    set(Calendar.SECOND, 0)
                    set(Calendar.MILLISECOND, 0)
                }
                val thisMonthStart = cal.timeInMillis
                cal.add(Calendar.MONTH, -1)
                val lastMonthStart = cal.timeInMillis
                ComparisonPartition(
                    curLabel = "This Month",
                    prevLabel = "Last Month",
                    curSessions = allSessions.filter { it.sessionStart >= thisMonthStart && it.sessionStart <= nowMs },
                    prevSessions = allSessions.filter { it.sessionStart >= lastMonthStart && it.sessionStart < thisMonthStart }
                )
            }
            ComparisonPreset.THIS_YEAR_VS_LAST_YEAR -> {
                val curYear = Calendar.getInstance(timeZone).apply { timeInMillis = nowMs }.get(Calendar.YEAR)
                val (curStart, curEnd) = AnalyticsTimeUtils.localYearBoundsMillis(curYear, timeZone)
                val (prevStart, prevEnd) = AnalyticsTimeUtils.localYearBoundsMillis(curYear - 1, timeZone)
                ComparisonPartition(
                    curLabel = curYear.toString(),
                    prevLabel = (curYear - 1).toString(),
                    curSessions = allSessions.filter { it.sessionStart >= curStart && it.sessionStart < curEnd },
                    prevSessions = allSessions.filter { it.sessionStart >= prevStart && it.sessionStart < prevEnd }
                )
            }
            ComparisonPreset.RECENT_30D_VS_PRIOR_30D -> {
                val recentStart = AnalyticsTimeUtils.startOfDaysAgoMillis(29, nowMs, timeZone)
                val priorStart = AnalyticsTimeUtils.startOfDaysAgoMillis(59, nowMs, timeZone)
                ComparisonPartition(
                    curLabel = "Recent 30d",
                    prevLabel = "Prior 30d",
                    curSessions = allSessions.filter { it.sessionStart >= recentStart && it.sessionStart <= nowMs },
                    prevSessions = allSessions.filter { it.sessionStart >= priorStart && it.sessionStart < recentStart }
                )
            }
            ComparisonPreset.FIRST_HALF_VS_SECOND_HALF -> {
                if (allSessions.isEmpty()) {
                    ComparisonPartition("2nd Half", "1st Half", emptyList(), emptyList())
                } else {
                    val sorted = allSessions.sortedBy { it.sessionStart }
                    val mid = sorted.size / 2
                    ComparisonPartition(
                        curLabel = "2nd Half (${sorted.size - mid})",
                        prevLabel = "1st Half ($mid)",
                        curSessions = sorted.subList(mid, sorted.size),
                        prevSessions = sorted.subList(0, mid)
                    )
                }
            }
        }
    }

    private fun artistMsMap(
        sessions: List<ListeningSessionEntity>,
        songsById: Map<Long, SongWithRelations>
    ): Map<String, Pair<String, Long>> {
        val acc = HashMap<String, Pair<String, Long>>()
        sessions.forEach { s ->
            val resolved = ArtistCreditResolver.resolveSessionArtists(s, songsById)
            val listened = s.actualListenedMs.coerceAtLeast(0L)
            resolved.forEach { (key, displayName) ->
                val prev = acc[key]
                acc[key] = (prev?.first ?: displayName) to ((prev?.second ?: 0L) + listened)
            }
        }
        return acc
    }

    private fun dominantDaypartName(
        sessions: List<ListeningSessionEntity>,
        timeZone: TimeZone
    ): String? {
        if (sessions.isEmpty()) return null
        val bucketMs = LongArray(4)
        sessions.forEach { s ->
            AnalyticsTimeUtils.splitSessionAcrossLocalHours(s, timeZone).forEach { slice ->
                val idx = when (slice.hourOfDay) {
                    in 5..11 -> 0
                    in 12..16 -> 1
                    in 17..21 -> 2
                    else -> 3
                }
                bucketMs[idx] += slice.durationMs
            }
        }
        val maxIdx = bucketMs.indices.maxByOrNull { bucketMs[it] } ?: return null
        if (bucketMs[maxIdx] <= 0L) return null
        return when (maxIdx) {
            0 -> "Morning"
            1 -> "Afternoon"
            2 -> "Evening"
            else -> "Night"
        }
    }

    private fun resolveGenreNames(
        session: ListeningSessionEntity,
        songsById: Map<Long, SongWithRelations>
    ): List<String> {
        val songRel = session.songId?.let { songsById[it] }
        if (songRel != null) {
            return songRel.genres.map { it.name }
        }
        return GenreNormalizer.parseEmbeddedGenres(session.genreSnapshot)
    }

    private fun formatYearMonthLabel(ym: String): String {
        return try {
            val parser = SimpleDateFormat("yyyy-MM", Locale.US)
            val out = SimpleDateFormat("MMMM yyyy", Locale.US)
            parser.parse(ym)?.let { out.format(it) } ?: ym
        } catch (_: Exception) {
            ym
        }
    }

    private fun formatYearMonthShort(ym: String, out: SimpleDateFormat): String {
        return try {
            val parser = SimpleDateFormat("yyyy-MM", Locale.US)
            parser.parse(ym)?.let { out.format(it) } ?: ym
        } catch (_: Exception) {
            ym
        }
    }

    private fun humanReadableSource(sourceType: String): String = when (sourceType) {
        ListeningSessionEntity.SOURCE_LIBRARY -> "Library"
        ListeningSessionEntity.SOURCE_PLAYLIST -> "Playlists"
        ListeningSessionEntity.SOURCE_ALBUM -> "Albums"
        ListeningSessionEntity.SOURCE_ARTIST -> "Artists"
        ListeningSessionEntity.SOURCE_GENRE -> "Genres"
        ListeningSessionEntity.SOURCE_TAG -> "Hashtags"
        ListeningSessionEntity.SOURCE_SEARCH -> "Search"
        ListeningSessionEntity.SOURCE_QUEUE -> "Queue"
        ListeningSessionEntity.SOURCE_FAVORITES -> "Favorites"
        ListeningSessionEntity.SOURCE_DISCOVERY -> "Discovery"
        ListeningSessionEntity.SOURCE_HOME_SHUFFLE -> "Home Shuffle"
        ListeningSessionEntity.SOURCE_HOME_CONTINUE -> "Continue Listening"
        ListeningSessionEntity.SOURCE_HOME_RECENT -> "Home Recent"
        ListeningSessionEntity.SOURCE_HOME_REDISCOVER -> "Rediscover"
        else -> "Direct / Other"
    }
}
