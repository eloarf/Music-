package com.example.analytics

import com.example.data.database.dao.SongWithRelations
import com.example.data.database.entity.ListeningSessionEntity
import com.example.data.model.GenreAnalyticsStat
import com.example.data.model.GenrePeriodDistribution
import com.example.data.model.GenreTrendPoint
import com.example.data.model.GenreTrendSeries
import com.example.genres.GenreCatalogue
import com.example.genres.GenreNormalizer
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.roundToLong

object GenreAnalyticsCalculator {

    const val UNCLASSIFIED_LABEL = "Unclassified"
    const val UNCLASSIFIED_COLOR = 0xFF78909CL

    private data class ResolvedGenre(
        val key: String,
        val displayName: String,
        val colorHex: Long,
        val isUnclassified: Boolean
    )

    private class Accumulator(
        val displayName: String,
        val colorHex: Long,
        val isUnclassified: Boolean
    ) {
        var fractionalMs: Double = 0.0
        var fractionalSessions: Double = 0.0
        var rawTouches: Int = 0
        val songKeys = hashSetOf<String>()
    }

    fun computeBreakdown(
        sessions: List<ListeningSessionEntity>,
        songsById: Map<Long, SongWithRelations>,
        genreColorsByNormalized: Map<String, Long> = emptyMap()
    ): List<GenreAnalyticsStat> {
        if (sessions.isEmpty()) return emptyList()

        val totalMsAll = sessions.sumOf { it.actualListenedMs }.coerceAtLeast(0L)
        if (totalMsAll <= 0L) return emptyList()

        val accumulators = linkedMapOf<String, Accumulator>()

        sessions.forEach { session ->
            val genres = resolveGenresForSession(session, songsById, genreColorsByNormalized)
            val songKey = session.songId?.toString() ?: session.songTitleSnapshot

            if (genres.isEmpty()) {
                val acc = accumulators.getOrPut("__unclassified__") {
                    Accumulator(UNCLASSIFIED_LABEL, UNCLASSIFIED_COLOR, isUnclassified = true)
                }
                acc.fractionalMs += session.actualListenedMs.toDouble()
                acc.fractionalSessions += 1.0
                acc.rawTouches += 1
                acc.songKeys.add(songKey)
            } else {
                val shareFactor = 1.0 / genres.size.toDouble()
                val msShare = session.actualListenedMs.toDouble() * shareFactor
                genres.forEach { g ->
                    val acc = accumulators.getOrPut(g.key) {
                        Accumulator(g.displayName, g.colorHex, isUnclassified = false)
                    }
                    acc.fractionalMs += msShare
                    acc.fractionalSessions += shareFactor
                    acc.rawTouches += 1
                    acc.songKeys.add(songKey)
                }
            }
        }

        val sorted = accumulators.values.sortedWith(
            compareBy<Accumulator> { it.isUnclassified }.thenByDescending { it.fractionalMs }
        )

        return sorted.map { acc ->
            val roundedMs = acc.fractionalMs.roundToLong()
            val pct = (acc.fractionalMs / totalMsAll.toDouble()) * 100.0
            GenreAnalyticsStat(
                name = acc.displayName,
                colorHex = acc.colorHex,
                totalMs = roundedMs,
                percentage = pct,
                playCount = acc.rawTouches,
                attributedSessions = acc.fractionalSessions,
                uniqueSongCount = acc.songKeys.size,
                isUnclassified = acc.isUnclassified
            )
        }
    }

    fun computeMonthlyDistributions(
        sessions: List<ListeningSessionEntity>,
        songsById: Map<Long, SongWithRelations>,
        genreColorsByNormalized: Map<String, Long> = emptyMap()
    ): List<GenrePeriodDistribution> {
        if (sessions.isEmpty()) return emptyList()
        val keyFmt = SimpleDateFormat("yyyy-MM", Locale.US)
        val labelFmt = SimpleDateFormat("MMMM yyyy", Locale.US)

        return sessions
            .groupBy { keyFmt.format(Date(it.sessionStart)) }
            .entries
            .sortedByDescending { it.key }
            .map { (key, grp) ->
                val date = keyFmt.parse(key) ?: Date(grp.first().sessionStart)
                GenrePeriodDistribution(
                    periodKey = key,
                    periodLabel = labelFmt.format(date),
                    totalMs = grp.sumOf { it.actualListenedMs },
                    breakdown = computeBreakdown(grp, songsById, genreColorsByNormalized)
                )
            }
    }

    fun computeYearlyDistributions(
        sessions: List<ListeningSessionEntity>,
        songsById: Map<Long, SongWithRelations>,
        genreColorsByNormalized: Map<String, Long> = emptyMap()
    ): List<GenrePeriodDistribution> {
        if (sessions.isEmpty()) return emptyList()
        val keyFmt = SimpleDateFormat("yyyy", Locale.US)

        return sessions
            .groupBy { keyFmt.format(Date(it.sessionStart)) }
            .entries
            .sortedByDescending { it.key }
            .map { (yearKey, grp) ->
                GenrePeriodDistribution(
                    periodKey = yearKey,
                    periodLabel = yearKey,
                    totalMs = grp.sumOf { it.actualListenedMs },
                    breakdown = computeBreakdown(grp, songsById, genreColorsByNormalized)
                )
            }
    }

    fun computeRecentMonthTrends(
        sessions: List<ListeningSessionEntity>,
        songsById: Map<Long, SongWithRelations>,
        genreColorsByNormalized: Map<String, Long> = emptyMap(),
        monthsCount: Int = 6
    ): Pair<List<String>, List<GenreTrendSeries>> {
        if (sessions.isEmpty()) return emptyList<String>() to emptyList()

        val keyFmt = SimpleDateFormat("yyyy-MM", Locale.US)
        val shortLabelFmt = SimpleDateFormat("MMM", Locale.US)

        val buckets = mutableListOf<Pair<String, String>>()
        val cal = Calendar.getInstance().apply {
            set(Calendar.DAY_OF_MONTH, 1)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            add(Calendar.MONTH, -(monthsCount - 1))
        }
        repeat(monthsCount) {
            val d = cal.time
            buckets.add(keyFmt.format(d) to shortLabelFmt.format(d))
            cal.add(Calendar.MONTH, 1)
        }

        val sessionsByMonth = sessions.groupBy { keyFmt.format(Date(it.sessionStart)) }
        val breakdownByMonth = buckets.associate { (key, _) ->
            val grp = sessionsByMonth[key].orEmpty()
            key to computeBreakdown(grp, songsById, genreColorsByNormalized)
        }

        val overall = computeBreakdown(
            sessions.filter { keyFmt.format(Date(it.sessionStart)) in buckets.map { b -> b.first }.toSet() },
            songsById,
            genreColorsByNormalized
        )
        val trackedGenres = (if (overall.isNotEmpty()) overall else computeBreakdown(sessions, songsById, genreColorsByNormalized))
            .take(5)

        val series = trackedGenres.map { genreStat ->
            val points = buckets.map { (key, label) ->
                val match = breakdownByMonth[key]?.firstOrNull {
                    it.name.equals(genreStat.name, ignoreCase = true) && it.isUnclassified == genreStat.isUnclassified
                }
                GenreTrendPoint(
                    bucketKey = key,
                    label = label,
                    totalMs = match?.totalMs ?: 0L,
                    percentage = match?.percentage ?: 0.0
                )
            }
            GenreTrendSeries(
                genreName = genreStat.name,
                colorHex = genreStat.colorHex,
                isUnclassified = genreStat.isUnclassified,
                points = points
            )
        }

        return buckets.map { it.second } to series
    }

    private fun resolveGenresForSession(
        session: ListeningSessionEntity,
        songsById: Map<Long, SongWithRelations>,
        genreColorsByNormalized: Map<String, Long>
    ): List<ResolvedGenre> {
        val songRel = session.songId?.let { songsById[it] }
        if (songRel != null) {
            return songRel.genres.map { g ->
                ResolvedGenre(
                    key = g.normalizedName,
                    displayName = g.name,
                    colorHex = g.colorHex,
                    isUnclassified = false
                )
            }
        }
        // Song was deleted from library: fall back to session snapshot
        return GenreNormalizer.parseEmbeddedGenres(session.genreSnapshot).map { name ->
            val norm = GenreNormalizer.normalizeKey(name)
            ResolvedGenre(
                key = norm,
                displayName = name,
                colorHex = genreColorsByNormalized[norm] ?: GenreCatalogue.defaultColorFor(name),
                isUnclassified = false
            )
        }
    }
}
