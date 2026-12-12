package com.example.analytics

import com.example.core.FormatUtils
import com.example.data.database.dao.SongWithRelations
import com.example.data.database.entity.ListeningSessionEntity
import java.util.Locale
import java.util.TimeZone
import kotlin.math.abs

internal object WrappedComparisonCalculator {

    private val monthShort = arrayOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")

    fun computeComparisons(
        period: WrappedPeriod,
        periodSessions: List<ListeningSessionEntity>,
        priorSessions: List<ListeningSessionEntity>,
        songsById: Map<Long, SongWithRelations>,
        nowMs: Long,
        timeZone: TimeZone
    ): List<WrappedComparisonSummary> {
        val list = ArrayList<WrappedComparisonSummary>()

        if (period is WrappedPeriod.Year) {
            val todayKey = AnalyticsTimeUtils.formatLocalDayKey(nowMs, AnalyticsTimeUtils.utcOffsetMinutesFor(nowMs, timeZone))
            val currentYear = todayKey.take(4).toIntOrNull() ?: period.year
            val isPartialCurrentYear = period.year == currentYear && !todayKey.endsWith("-12-31")

            val byMonth = periodSessions.groupBy {
                val ym = AnalyticsTimeUtils.resolvedYearMonthKey(it, timeZone)
                ym.split("-").getOrNull(1)?.toIntOrNull()?.coerceIn(1, 12) ?: 1
            }

            if (byMonth.size >= 2) {
                val jan = byMonth[1]
                val dec = byMonth[12]
                if (!jan.isNullOrEmpty() && !dec.isNullOrEmpty()) {
                    list += buildPairSummary(
                        id = "jan_vs_dec",
                        title = "January vs December",
                        leftLabel = "Jan ${period.year}",
                        rightLabel = "Dec ${period.year}",
                        leftSessions = jan,
                        rightSessions = dec,
                        songsById = songsById,
                        isPartial = isPartialCurrentYear,
                        disclosure = if (isPartialCurrentYear) "Current calendar year is still in progress." else null
                    )
                } else {
                    val sortedMonths = byMonth.keys.sorted()
                    val firstM = sortedMonths.first()
                    val lastM = sortedMonths.last()
                    list += buildPairSummary(
                        id = "first_vs_last_month",
                        title = "First vs Latest Active Month",
                        leftLabel = "${monthShort[firstM - 1]} ${period.year}",
                        rightLabel = "${monthShort[lastM - 1]} ${period.year}",
                        leftSessions = byMonth[firstM].orEmpty(),
                        rightSessions = byMonth[lastM].orEmpty(),
                        songsById = songsById,
                        isPartial = isPartialCurrentYear,
                        disclosure = "Comparing your earliest active month (${monthShort[firstM - 1]}) with your latest active month (${monthShort[lastM - 1]})."
                    )
                }

                val h1 = (1..6).flatMap { byMonth[it].orEmpty() }
                val h2 = (7..12).flatMap { byMonth[it].orEmpty() }
                if (h1.isNotEmpty() && h2.isNotEmpty()) {
                    list += buildPairSummary(
                        id = "h1_vs_h2",
                        title = "First Half vs Second Half",
                        leftLabel = "Jan–Jun",
                        rightLabel = "Jul–Dec",
                        leftSessions = h1,
                        rightSessions = h2,
                        songsById = songsById,
                        isPartial = isPartialCurrentYear,
                        disclosure = if (isPartialCurrentYear) "Second half of ${period.year} may still be accumulating." else null
                    )
                }
            }

            if (priorSessions.isNotEmpty()) {
                val partialDisclosure = if (isPartialCurrentYear) {
                    "${period.year} is year-to-date through $todayKey, while ${period.year - 1} reflects the full recorded year."
                } else null
                list += buildPairSummary(
                    id = "yoy_comparison",
                    title = "${period.year} vs ${period.year - 1}",
                    leftLabel = "${period.year - 1}",
                    rightLabel = "${period.year}",
                    leftSessions = priorSessions,
                    rightSessions = periodSessions,
                    songsById = songsById,
                    isPartial = isPartialCurrentYear,
                    disclosure = partialDisclosure
                )
            }
        } else if (priorSessions.isNotEmpty()) {
            val (title, leftLabel, rightLabel) = when (period) {
                WrappedPeriod.Last7Days -> Triple("This 7D vs Previous 7D", "Prev 7D", "Last 7D")
                WrappedPeriod.Last30Days -> Triple("This 30D vs Previous 30D", "Prev 30D", "Last 30D")
                WrappedPeriod.Last90Days -> Triple("This 90D vs Previous 90D", "Prev 90D", "Last 90D")
                is WrappedPeriod.CalendarMonth -> {
                    val prevMonth = if (period.month == 1) 12 else period.month - 1
                    val prevYear = if (period.month == 1) period.year - 1 else period.year
                    Triple(
                        "Month-over-Month Change",
                        "${monthShort[prevMonth - 1]} $prevYear",
                        "${monthShort[(period.month - 1).coerceIn(0, 11)]} ${period.year}"
                    )
                }
                is WrappedPeriod.CustomRange -> Triple("Selected Range vs Preceding Span", "Prior Span", period.label)
                WrappedPeriod.CurrentStreak -> Triple("Current Streak vs Preceding Days", "Prior Window", "Current Streak")
                WrappedPeriod.AllTime -> Triple("Prior vs Current", "Earlier", "Current")
                is WrappedPeriod.Year -> Triple("Comparison", "Earlier", "Current")
            }
            list += buildPairSummary(
                id = "prior_period",
                title = title,
                leftLabel = leftLabel,
                rightLabel = rightLabel,
                leftSessions = priorSessions,
                rightSessions = periodSessions,
                songsById = songsById,
                isPartial = false,
                disclosure = null
            )
        }

        return list
    }

    private fun buildPairSummary(
        id: String,
        title: String,
        leftLabel: String,
        rightLabel: String,
        leftSessions: List<ListeningSessionEntity>,
        rightSessions: List<ListeningSessionEntity>,
        songsById: Map<Long, SongWithRelations>,
        isPartial: Boolean,
        disclosure: String?
    ): WrappedComparisonSummary {
        val leftMs = leftSessions.sumOf { it.actualListenedMs.coerceAtLeast(0L) }
        val rightMs = rightSessions.sumOf { it.actualListenedMs.coerceAtLeast(0L) }
        val leftPlays = leftSessions.count { AnalyticsTimeUtils.resolvedIsQualifiedPlay(it) }
        val rightPlays = rightSessions.count { AnalyticsTimeUtils.resolvedIsQualifiedPlay(it) }
        val deltaMs = rightMs - leftMs
        val deltaPercent = if (leftMs > 0L) {
            ((deltaMs.toDouble() / leftMs.toDouble()) * 100.0).takeIf { it.isFinite() }
        } else null

        val leftTopArtist = topArtistName(leftSessions, songsById)
        val rightTopArtist = topArtistName(rightSessions, songsById)
        val shift = buildString {
            if (leftTopArtist != null && rightTopArtist != null) {
                if (leftTopArtist.equals(rightTopArtist, ignoreCase = true)) {
                    append("$rightTopArtist led both ($leftLabel & $rightLabel)")
                } else {
                    append("Top artist shifted: $leftTopArtist → $rightTopArtist")
                }
            }
            if (deltaPercent != null) {
                if (isNotEmpty()) append(" · ")
                val sign = if (deltaPercent >= 0) "+" else ""
                append("${sign}${String.format(Locale.US, "%.0f", deltaPercent)}% listening time")
            } else if (leftMs == 0L && rightMs > 0L) {
                if (isNotEmpty()) append(" · ")
                append("${FormatUtils.formatListeningTime(rightMs)} recorded")
            }
            if (abs(deltaMs) == 0L && isEmpty()) {
                append("Matched listening volume across both spans.")
            }
        }.ifBlank { null }

        return WrappedComparisonSummary(
            id = id,
            title = title,
            leftLabel = leftLabel,
            rightLabel = rightLabel,
            leftMs = leftMs,
            rightMs = rightMs,
            deltaMs = deltaMs,
            deltaPercent = deltaPercent,
            leftPlays = leftPlays,
            rightPlays = rightPlays,
            isPartialComparison = isPartial,
            disclosureNote = disclosure,
            shiftHighlight = shift
        )
    }

    private fun topArtistName(
        sessions: List<ListeningSessionEntity>,
        songsById: Map<Long, SongWithRelations>
    ): String? {
        if (sessions.isEmpty()) return null
        val counts = HashMap<String, Long>()
        sessions.forEach { s ->
            val raw = s.songId?.let { songsById[it]?.song?.artist } ?: s.artistSnapshot
            if (raw.isNotBlank() && raw != "Unknown Artist") {
                counts[raw] = (counts[raw] ?: 0L) + s.actualListenedMs.coerceAtLeast(0L)
            }
        }
        return counts.maxByOrNull { it.value }?.key
    }
}
