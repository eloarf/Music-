package com.example.analytics

import androidx.compose.runtime.Immutable
import com.example.data.database.dao.SongWithRelations
import com.example.data.database.entity.JournalEntryEntity
import com.example.data.database.entity.ListeningSessionEntity
import com.example.data.model.TopEntityStat
import java.util.Locale
import java.util.TimeZone
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

@Immutable
data class ListeningClockStats(
    val hourlyMinutes: List<Long> = List(24) { 0L },
    val weekdayMinutes: List<Long> = List(7) { 0L },
    /** 7 rows (0=Mon..6=Sun), each row has 24 hour minute values. */
    val weekdayHourHeatmap: List<List<Long>> = List(7) { List(24) { 0L } }
)

@Immutable
data class CalendarHeatmapDay(
    val dateKey: String,
    val minutes: Long,
    val weekdayMon0: Int
)

@Immutable
data class BiggestListeningDayStat(
    val localDayKey: String,
    val totalMs: Long,
    val playCount: Int,
    val topSongTitle: String?,
    val topSongArtist: String?
)

@Immutable
data class ListeningStretchStat(
    val startMs: Long,
    val endMs: Long,
    val totalListenedMs: Long,
    val sessionCount: Int,
    val topSongTitle: String?,
    val localDayKey: String
)

@Immutable
data class ObsessionStat(
    val songTitle: String,
    val artist: String,
    val artworkPath: String?,
    val qualifiedPlays: Int,
    val totalMs: Long,
    val startDateKey: String,
    val endDateKey: String
)

@Immutable
data class MonthlyTopSongStat(
    val monthNumber: Int,
    val monthLabel: String,
    val monthKey: String,
    val songTitle: String?,
    val artist: String?,
    val artworkPath: String?,
    val totalMs: Long,
    val playCount: Int
)

@Immutable
data class LibraryVintageStat(
    val newMusicMs: Long = 0L,
    val oldMusicMs: Long = 0L,
    val unknownDateMs: Long = 0L,
    val newPercent: Double = 0.0,
    val oldPercent: Double = 0.0
)

@Immutable
data class DiscoveryRateStat(
    val newlyDiscoveredCount: Int = 0,
    val newlyDiscoveredTitles: List<String> = emptyList()
)

@Immutable
data class SkippedSongStat(
    val songTitle: String,
    val artist: String,
    val skipCount: Int,
    val qualifyingSessionCount: Int,
    val skipRatePercent: Double
)

@Immutable
data class SkipAnalyticsStat(
    val explicitSkipCount: Int = 0,
    val seekAwayCount: Int = 0,
    val naturalEndCount: Int = 0,
    val qualifyingSessionCount: Int = 0,
    val overallSkipRatePercent: Double = 0.0,
    val mostSkippedSongs: List<SkippedSongStat> = emptyList()
)

@Immutable
data class MoodArtistInsight(
    val mood: String,
    val entryCount: Int,
    val topArtist: String?
)

@Immutable
data class JournalInsightStat(
    val qualifyingEntryCount: Int,
    val peakMoodMonthLabel: String?,
    val peakMoodMonthMs: Long,
    val topMoodArtists: List<MoodArtistInsight>
)

@Immutable
data class ArchetypeScoreResult(
    val primaryArchetype: String,
    val tagline: String,
    val topReasons: List<String>,
    val scoresByArchetype: Map<String, Double> = emptyMap()
)

object WrappedMetricsCalculator {

    private const val STRETCH_MAX_GAP_MS = 10L * 60_000L
    private const val MIN_QUALIFIED_SKIP_SESSIONS = 3
    private const val MIN_QUALIFYING_JOURNAL_ENTRIES = 5

    fun safePercent(numerator: Double, denominator: Double): Double {
        if (denominator <= 0.0 || !numerator.isFinite() || !denominator.isFinite()) return 0.0
        val raw = (numerator / denominator) * 100.0
        return if (raw.isFinite()) raw.coerceIn(0.0, 100.0) else 0.0
    }

    fun computeListeningClock(
        sessions: List<ListeningSessionEntity>,
        timeZone: TimeZone = TimeZone.getDefault()
    ): ListeningClockStats {
        val hourMs = LongArray(24)
        val weekdayMs = LongArray(7)
        val matrixMs = Array(7) { LongArray(24) }

        sessions.forEach { session ->
            AnalyticsTimeUtils.splitSessionAcrossLocalHours(session, timeZone).forEach { slice ->
                hourMs[slice.hourOfDay] += slice.durationMs
                weekdayMs[slice.weekdayMon0] += slice.durationMs
                matrixMs[slice.weekdayMon0][slice.hourOfDay] += slice.durationMs
            }
        }

        return ListeningClockStats(
            hourlyMinutes = hourMs.map { it / 60_000L },
            weekdayMinutes = weekdayMs.map { it / 60_000L },
            weekdayHourHeatmap = matrixMs.map { row -> row.map { it / 60_000L } }
        )
    }

    fun computeCalendarHeatmap(
        sessions: List<ListeningSessionEntity>,
        period: WrappedPeriod,
        nowMs: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault()
    ): List<CalendarHeatmapDay> {
        val msByDay = HashMap<String, Long>()
        sessions.forEach { session ->
            val slices = AnalyticsTimeUtils.splitSessionAcrossLocalHours(session, timeZone)
            if (slices.isEmpty()) {
                val key = AnalyticsTimeUtils.resolvedLocalDayKey(session, timeZone)
                msByDay[key] = (msByDay[key] ?: 0L) + session.actualListenedMs.coerceAtLeast(0L)
            } else {
                slices.forEach { slice ->
                    msByDay[slice.localDayKey] = (msByDay[slice.localDayKey] ?: 0L) + slice.durationMs
                }
            }
        }

        val todayKey = AnalyticsTimeUtils.formatLocalDayKey(
            nowMs,
            AnalyticsTimeUtils.utcOffsetMinutesFor(nowMs, timeZone)
        )
        val todayEpoch = AnalyticsTimeUtils.parseEpochDay(todayKey) ?: return emptyList()

        val (startEpoch, endEpoch) = when (period) {
            is WrappedPeriod.Year -> {
                val start = AnalyticsTimeUtils.epochDayFromYmd(period.year, 1, 1)
                val end = AnalyticsTimeUtils.epochDayFromYmd(period.year, 12, 31)
                start to end
            }
            is WrappedPeriod.CalendarMonth -> {
                val start = AnalyticsTimeUtils.epochDayFromYmd(period.year, period.month.coerceIn(1, 12), 1)
                val end = AnalyticsTimeUtils.epochDayFromYmd(
                    period.year,
                    period.month.coerceIn(1, 12),
                    AnalyticsTimeUtils.daysInMonth(period.year, period.month.coerceIn(1, 12))
                )
                start to end
            }
            is WrappedPeriod.CustomRange -> {
                val s = AnalyticsTimeUtils.parseEpochDay(period.startDayKey) ?: todayEpoch
                val e = (AnalyticsTimeUtils.parseEpochDay(period.endDayKey) ?: s).coerceAtLeast(s)
                s to e
            }
            WrappedPeriod.Last7Days -> (todayEpoch - 6L) to todayEpoch
            WrappedPeriod.Last30Days -> (todayEpoch - 29L) to todayEpoch
            WrappedPeriod.Last90Days -> (todayEpoch - 89L) to todayEpoch
            WrappedPeriod.CurrentStreak -> {
                val epochs = msByDay.keys.mapNotNull(AnalyticsTimeUtils::parseEpochDay).sorted()
                if (epochs.isNotEmpty()) epochs.first() to epochs.last() else (todayEpoch - 6L) to todayEpoch
            }
            WrappedPeriod.AllTime -> {
                val latestYear = msByDay.keys.maxOfOrNull { it.substring(0, 4).toIntOrNull() ?: 0 }
                    ?.takeIf { it in 1970..2100 }
                    ?: AnalyticsTimeUtils.ymdFromEpochDay(todayEpoch).first
                AnalyticsTimeUtils.epochDayFromYmd(latestYear, 1, 1) to
                    AnalyticsTimeUtils.epochDayFromEpochOrEnd(latestYear)
            }
        }

        val span = (endEpoch - startEpoch + 1L).toInt().coerceIn(1, 3660)
        val clampedStart = if (endEpoch - startEpoch + 1L > 3660L) endEpoch - 3659L else startEpoch
        val days = ArrayList<CalendarHeatmapDay>(span)
        var cursor = clampedStart
        while (cursor <= endEpoch) {
            val key = AnalyticsTimeUtils.dateKeyFromEpochDay(cursor)
            val mins = (msByDay[key] ?: 0L) / 60_000L
            days += CalendarHeatmapDay(
                dateKey = key,
                minutes = mins,
                weekdayMon0 = AnalyticsTimeUtils.weekdayMon0FromEpochDay(cursor)
            )
            cursor++
        }
        return days
    }

    private fun AnalyticsTimeUtils.epochDayFromEpochOrEnd(year: Int): Long =
        epochDayFromYmd(year, 12, 31)

    fun computeBiggestListeningDay(
        sessions: List<ListeningSessionEntity>,
        songsById: Map<Long, SongWithRelations> = emptyMap(),
        timeZone: TimeZone = TimeZone.getDefault()
    ): BiggestListeningDayStat? {
        if (sessions.isEmpty()) return null

        data class SongAccum(var ms: Long, var plays: Int, val title: String, val artist: String, val songId: Long)
        class DayAccum {
            var totalMs: Long = 0L
            var plays: Int = 0
            val songs = HashMap<String, SongAccum>()
        }

        val byDay = HashMap<String, DayAccum>()
        sessions.forEach { session ->
            val song = session.songId?.let { songsById[it]?.song }
            val title = song?.title ?: session.songTitleSnapshot
            val artist = song?.artist ?: session.artistSnapshot
            val songKey = session.songId?.let { "id:$it" } ?: "t:${title.lowercase()}||${artist.lowercase()}"
            val sortId = session.songId ?: Long.MAX_VALUE

            val slices = AnalyticsTimeUtils.splitSessionAcrossLocalHours(session, timeZone)
            val touchedDays = if (slices.isEmpty()) {
                listOf(AnalyticsTimeUtils.resolvedLocalDayKey(session, timeZone) to session.actualListenedMs.coerceAtLeast(0L))
            } else {
                slices.groupBy { it.localDayKey }.map { (k, grp) -> k to grp.sumOf { it.durationMs } }
            }

            touchedDays.forEachIndexed { idx, (dayKey, sliceMs) ->
                val acc = byDay.getOrPut(dayKey) { DayAccum() }
                acc.totalMs += sliceMs
                if (idx == 0) acc.plays++
                val sAcc = acc.songs.getOrPut(songKey) { SongAccum(0L, 0, title, artist, sortId) }
                sAcc.ms += sliceMs
                if (idx == 0) sAcc.plays++
            }
        }

        val bestEntry = byDay.entries.maxWithOrNull(
            compareBy<Map.Entry<String, DayAccum>> { it.value.totalMs }
                .thenBy { it.value.plays }
                .thenByDescending { it.key } // earlier day wins on exact tie (after reversed compare)
        ) ?: return null

        val bestSong = bestEntry.value.songs.values.minWithOrNull(
            compareByDescending<SongAccum> { it.ms }
                .thenByDescending { it.plays }
                .thenBy { it.title.lowercase(Locale.US) }
                .thenBy { it.songId }
        )

        return BiggestListeningDayStat(
            localDayKey = bestEntry.key,
            totalMs = bestEntry.value.totalMs,
            playCount = bestEntry.value.plays,
            topSongTitle = bestSong?.title,
            topSongArtist = bestSong?.artist
        )
    }

    fun computeLongestStretch(
        sessions: List<ListeningSessionEntity>,
        songsById: Map<Long, SongWithRelations> = emptyMap(),
        timeZone: TimeZone = TimeZone.getDefault()
    ): ListeningStretchStat? {
        val valid = sessions
            .filter { it.actualListenedMs > 0L }
            .sortedWith(compareBy<ListeningSessionEntity> { it.sessionStart }.thenBy { it.sessionEnd })
        if (valid.isEmpty()) return null

        class StretchBuilder(first: ListeningSessionEntity) {
            var startMs: Long = first.sessionStart
            var endMs: Long = max(first.sessionEnd, first.sessionStart + first.actualListenedMs)
            var totalListenedMs: Long = first.actualListenedMs
            var sessionCount: Int = 1
            val firstDayKey: String = AnalyticsTimeUtils.resolvedLocalDayKey(first, timeZone)
            val songDurations = HashMap<String, Pair<String, Long>>()

            init {
                addSongTime(first)
            }

            fun addSongTime(s: ListeningSessionEntity) {
                val songTitle = s.songId?.let { songsById[it]?.song?.title } ?: s.songTitleSnapshot
                val key = s.songId?.toString() ?: songTitle.lowercase(Locale.US)
                val prev = songDurations[key]
                songDurations[key] = songTitle to ((prev?.second ?: 0L) + s.actualListenedMs)
            }

            fun merge(next: ListeningSessionEntity) {
                val nextEnd = max(next.sessionEnd, next.sessionStart + next.actualListenedMs)
                if (nextEnd > endMs) endMs = nextEnd
                totalListenedMs += next.actualListenedMs
                sessionCount++
                addSongTime(next)
            }

            fun build(): ListeningStretchStat {
                val topTitle = songDurations.values
                    .maxWithOrNull(compareBy<Pair<String, Long>> { it.second }.thenByDescending { it.first.lowercase(Locale.US) })
                    ?.first
                return ListeningStretchStat(
                    startMs = startMs,
                    endMs = endMs,
                    totalListenedMs = totalListenedMs,
                    sessionCount = sessionCount,
                    topSongTitle = topTitle,
                    localDayKey = firstDayKey
                )
            }
        }

        var current = StretchBuilder(valid.first())
        var best: StretchBuilder = current

        for (i in 1 until valid.size) {
            val next = valid[i]
            val gap = next.sessionStart - current.endMs
            if (gap < STRETCH_MAX_GAP_MS) {
                current.merge(next)
            } else {
                if (current.totalListenedMs > best.totalListenedMs ||
                    (current.totalListenedMs == best.totalListenedMs && current.sessionCount > best.sessionCount)
                ) {
                    best = current
                }
                current = StretchBuilder(next)
            }
        }

        if (current.totalListenedMs > best.totalListenedMs ||
            (current.totalListenedMs == best.totalListenedMs && current.sessionCount > best.sessionCount)
        ) {
            best = current
        }
        return best.build()
    }

    /**
     * Finds the song with the highest number of qualified plays inside any rolling 7-calendar-day
     * window using an O(N) sliding window over sorted local calendar days per song.
     */
    fun computeObsession(
        sessions: List<ListeningSessionEntity>,
        songsById: Map<Long, SongWithRelations> = emptyMap(),
        timeZone: TimeZone = TimeZone.getDefault()
    ): ObsessionStat? {
        val qualified = sessions.filter {
            it.completionStatus == ListeningSessionEntity.STATUS_COMPLETED ||
                it.completionStatus == ListeningSessionEntity.STATUS_PARTIAL
        }
        if (qualified.isEmpty()) return null

        data class TimedPlay(val epochDay: Long, val dayKey: String, val durationMs: Long, val sessionStart: Long)

        var best: ObsessionStat? = null
        val grouped = qualified.groupBy { s ->
            s.songId?.let { "id:$it" } ?: "t:${s.songTitleSnapshot.lowercase(Locale.US)}||${s.artistSnapshot.lowercase(Locale.US)}"
        }

        for ((_, grp) in grouped) {
            val firstSession = grp.first()
            val song = firstSession.songId?.let { songsById[it]?.song }
            val title = song?.title ?: firstSession.songTitleSnapshot
            val artist = song?.artist ?: firstSession.artistSnapshot
            val art = song?.artworkPath

            val plays = grp.mapNotNull { s ->
                val dayKey = AnalyticsTimeUtils.resolvedLocalDayKey(s, timeZone)
                val epochDay = AnalyticsTimeUtils.parseEpochDay(dayKey) ?: return@mapNotNull null
                TimedPlay(epochDay, dayKey, s.actualListenedMs.coerceAtLeast(0L), s.sessionStart)
            }.sortedWith(compareBy<TimedPlay> { it.epochDay }.thenBy { it.sessionStart })

            if (plays.isEmpty()) continue

            val prefixMs = LongArray(plays.size + 1)
            for (i in plays.indices) {
                prefixMs[i + 1] = prefixMs[i] + plays[i].durationMs
            }

            var left = 0
            var songBestCount = 0
            var songBestMs = 0L
            var songBestStartKey = plays[0].dayKey
            var songBestEndKey = plays[0].dayKey

            for (right in plays.indices) {
                while (plays[right].epochDay - plays[left].epochDay > 6L) {
                    left++
                }
                val windowCount = right - left + 1
                val windowMs = prefixMs[right + 1] - prefixMs[left]
                if (windowCount > songBestCount ||
                    (windowCount == songBestCount && windowMs > songBestMs)
                ) {
                    songBestCount = windowCount
                    songBestMs = windowMs
                    songBestStartKey = plays[left].dayKey
                    songBestEndKey = plays[right].dayKey
                }
            }

            val candidate = ObsessionStat(
                songTitle = title,
                artist = artist,
                artworkPath = art,
                qualifiedPlays = songBestCount,
                totalMs = songBestMs,
                startDateKey = songBestStartKey,
                endDateKey = songBestEndKey
            )

            val currBest = best
            if (currBest == null ||
                candidate.qualifiedPlays > currBest.qualifiedPlays ||
                (candidate.qualifiedPlays == currBest.qualifiedPlays && candidate.totalMs > currBest.totalMs) ||
                (candidate.qualifiedPlays == currBest.qualifiedPlays && candidate.totalMs == currBest.totalMs &&
                    candidate.songTitle.lowercase(Locale.US) < currBest.songTitle.lowercase(Locale.US))
            ) {
                best = candidate
            }
        }

        return best
    }

    fun computeMonthlyTopSongs(
        sessions: List<ListeningSessionEntity>,
        period: WrappedPeriod,
        songsById: Map<Long, SongWithRelations> = emptyMap(),
        timeZone: TimeZone = TimeZone.getDefault()
    ): List<MonthlyTopSongStat> {
        val monthShortLabels = arrayOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")

        data class SongAccum(var ms: Long, var plays: Int, val title: String, val artist: String, val art: String?, val sortId: Long)
        val byMonth = HashMap<String, HashMap<String, SongAccum>>()

        sessions.forEach { session ->
            val ym = AnalyticsTimeUtils.resolvedYearMonthKey(session, timeZone)
            val song = session.songId?.let { songsById[it]?.song }
            val title = song?.title ?: session.songTitleSnapshot
            val artist = song?.artist ?: session.artistSnapshot
            val art = song?.artworkPath
            val key = session.songId?.let { "id:$it" } ?: "t:${title.lowercase(Locale.US)}||${artist.lowercase(Locale.US)}"
            val songMap = byMonth.getOrPut(ym) { HashMap() }
            val acc = songMap.getOrPut(key) {
                SongAccum(0L, 0, title, artist, art, session.songId ?: Long.MAX_VALUE)
            }
            acc.ms += session.actualListenedMs.coerceAtLeast(0L)
            acc.plays++
        }

        val targetKeys: List<String> = when (period) {
            is WrappedPeriod.Year -> (1..12).map { m -> String.format(Locale.US, "%04d-%02d", period.year, m) }
            else -> {
                val activeSorted = byMonth.keys.sorted()
                if (activeSorted.isEmpty()) emptyList()
                else activeSorted.takeLast(12)
            }
        }

        return targetKeys.map { ym ->
            val year = ym.substring(0, 4).toIntOrNull() ?: 2026
            val month = ym.substring(5, 7).toIntOrNull()?.coerceIn(1, 12) ?: 1
            val label = if (period is WrappedPeriod.Year) {
                monthShortLabels[month - 1]
            } else {
                "${monthShortLabels[month - 1]} '${(year % 100).toString().padStart(2, '0')}"
            }
            val top = byMonth[ym]?.values?.minWithOrNull(
                compareByDescending<SongAccum> { it.ms }
                    .thenByDescending { it.plays }
                    .thenBy { it.title.lowercase(Locale.US) }
                    .thenBy { it.sortId }
            )
            MonthlyTopSongStat(
                monthNumber = month,
                monthLabel = label,
                monthKey = ym,
                songTitle = top?.title,
                artist = top?.artist,
                artworkPath = top?.art,
                totalMs = top?.ms ?: 0L,
                playCount = top?.plays ?: 0
            )
        }
    }

    fun computeLibraryVintage(
        sessions: List<ListeningSessionEntity>,
        songsById: Map<Long, SongWithRelations>,
        vintageCutoffMs: Long
    ): LibraryVintageStat {
        var newMs = 0L
        var oldMs = 0L
        var unknownMs = 0L

        sessions.forEach { session ->
            val dur = session.actualListenedMs.coerceAtLeast(0L)
            val song = session.songId?.let { songsById[it]?.song }
            val dateAdded = song?.dateAdded ?: 0L
            when {
                song == null || dateAdded <= 0L -> unknownMs += dur
                dateAdded >= vintageCutoffMs -> newMs += dur
                else -> oldMs += dur
            }
        }

        val knownTotal = (newMs + oldMs).toDouble()
        return LibraryVintageStat(
            newMusicMs = newMs,
            oldMusicMs = oldMs,
            unknownDateMs = unknownMs,
            newPercent = safePercent(newMs.toDouble(), knownTotal),
            oldPercent = safePercent(oldMs.toDouble(), knownTotal)
        )
    }

    fun computeDiscoveryRate(
        sessions: List<ListeningSessionEntity>,
        firstPlayBySongId: Map<Long, Long>,
        periodStartMs: Long,
        periodEndExclusiveMs: Long,
        songsById: Map<Long, SongWithRelations> = emptyMap()
    ): DiscoveryRateStat {
        if (sessions.isEmpty()) return DiscoveryRateStat()

        val discovered = LinkedHashMap<Long, String>()
        sessions.forEach { session ->
            val songId = session.songId ?: return@forEach
            val firstEverMs = firstPlayBySongId[songId] ?: return@forEach
            if (firstEverMs >= periodStartMs && firstEverMs < periodEndExclusiveMs && songId !in discovered) {
                val title = songsById[songId]?.song?.title ?: session.songTitleSnapshot
                discovered[songId] = title
            }
        }

        return DiscoveryRateStat(
            newlyDiscoveredCount = discovered.size,
            newlyDiscoveredTitles = discovered.values.take(10)
        )
    }

    fun computeSkipAnalytics(
        sessions: List<ListeningSessionEntity>,
        songsById: Map<Long, SongWithRelations> = emptyMap()
    ): SkipAnalyticsStat {
        if (sessions.isEmpty()) return SkipAnalyticsStat()

        var explicitSkips = 0
        var seekAway = 0
        var naturalEnd = 0

        data class SongSkipAccum(
            val title: String,
            val artist: String,
            var skips: Int = 0,
            var totalSessions: Int = 0
        )
        val perSong = HashMap<String, SongSkipAccum>()

        sessions.forEach { s ->
            val isExplicitSkip = s.endReason == ListeningSessionEntity.REASON_SKIPPED_NEXT ||
                s.endReason == ListeningSessionEntity.REASON_SKIPPED_PREVIOUS
            if (isExplicitSkip) explicitSkips++
            if (s.endReason == ListeningSessionEntity.REASON_SEEK_AWAY) seekAway++
            if (s.endReason == ListeningSessionEntity.REASON_NATURAL_END) naturalEnd++

            val song = s.songId?.let { songsById[it]?.song }
            val title = song?.title ?: s.songTitleSnapshot
            val artist = song?.artist ?: s.artistSnapshot
            val key = s.songId?.let { "id:$it" } ?: "t:${title.lowercase(Locale.US)}||${artist.lowercase(Locale.US)}"
            val acc = perSong.getOrPut(key) { SongSkipAccum(title, artist) }
            acc.totalSessions++
            if (isExplicitSkip) acc.skips++
        }

        val mostSkipped = perSong.values
            .filter { it.totalSessions >= MIN_QUALIFIED_SKIP_SESSIONS && it.skips > 0 }
            .map { acc ->
                SkippedSongStat(
                    songTitle = acc.title,
                    artist = acc.artist,
                    skipCount = acc.skips,
                    qualifyingSessionCount = acc.totalSessions,
                    skipRatePercent = safePercent(acc.skips.toDouble(), acc.totalSessions.toDouble())
                )
            }
            .sortedWith(
                compareByDescending<SkippedSongStat> { it.skipRatePercent }
                    .thenByDescending { it.skipCount }
                    .thenBy { it.songTitle.lowercase(Locale.US) }
            )
            .take(5)

        return SkipAnalyticsStat(
            explicitSkipCount = explicitSkips,
            seekAwayCount = seekAway,
            naturalEndCount = naturalEnd,
            qualifyingSessionCount = sessions.size,
            overallSkipRatePercent = safePercent(explicitSkips.toDouble(), sessions.size.toDouble()),
            mostSkippedSongs = mostSkipped
        )
    }

    fun computeJournalInsights(
        entries: List<JournalEntryEntity>,
        sessions: List<ListeningSessionEntity>,
        timeZone: TimeZone = TimeZone.getDefault()
    ): JournalInsightStat? {
        val qualifying = entries.filter { !it.mood.isNullOrBlank() }
        if (qualifying.size < MIN_QUALIFYING_JOURNAL_ENTRIES) return null

        val monthNames = arrayOf(
            "January", "February", "March", "April", "May", "June",
            "July", "August", "September", "October", "November", "December"
        )

        val msByMonth = HashMap<String, Long>()
        val artistMsByMonth = HashMap<String, HashMap<String, Long>>()
        sessions.forEach { s ->
            val ym = AnalyticsTimeUtils.resolvedYearMonthKey(s, timeZone)
            val dur = s.actualListenedMs.coerceAtLeast(0L)
            msByMonth[ym] = (msByMonth[ym] ?: 0L) + dur
            if (s.artistSnapshot.isNotBlank() && s.artistSnapshot != "Unknown Artist") {
                val artists = artistMsByMonth.getOrPut(ym) { HashMap() }
                artists[s.artistSnapshot] = (artists[s.artistSnapshot] ?: 0L) + dur
            }
        }

        fun normalizeMood(raw: String): String =
            raw.trim().replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale.US) else it.toString() }

        // Mood + Month combo paired with highest total listening duration
        data class MoodMonthCombo(val mood: String, val ym: String, val monthMs: Long, val entryCount: Int)
        val comboCounts = HashMap<Pair<String, String>, Int>()
        qualifying.forEach { entry ->
            val mood = normalizeMood(entry.mood!!)
            val offsetMin = AnalyticsTimeUtils.utcOffsetMinutesFor(entry.createdAt, timeZone)
            val ym = AnalyticsTimeUtils.formatLocalDayKey(entry.createdAt, offsetMin).substring(0, 7)
            val key = mood to ym
            comboCounts[key] = (comboCounts[key] ?: 0) + 1
        }

        val bestCombo = comboCounts.entries.map { (k, count) ->
            MoodMonthCombo(k.first, k.second, msByMonth[k.second] ?: 0L, count)
        }.maxWithOrNull(
            compareBy<MoodMonthCombo> { it.monthMs }
                .thenBy { it.entryCount }
                .thenByDescending { it.ym }
        )

        val peakMoodMonthLabel = bestCombo?.let { combo ->
            val yr = combo.ym.substring(0, 4)
            val moIdx = (combo.ym.substring(5, 7).toIntOrNull() ?: 1).coerceIn(1, 12) - 1
            "${combo.mood} · ${monthNames[moIdx]} $yr"
        }

        // Top 2 most-used moods + their top artists
        val entriesByMood = qualifying.groupBy { normalizeMood(it.mood!!) }
        val topTwoMoods = entriesByMood.entries
            .sortedWith(
                compareByDescending<Map.Entry<String, List<JournalEntryEntity>>> { it.value.size }
                    .thenBy { it.key.lowercase(Locale.US) }
            )
            .take(2)
            .map { (mood, moodEntries) ->
                val directArtists = HashMap<String, Int>()
                moodEntries.forEach { e ->
                    val artist = e.artistSnapshot?.takeIf { it.isNotBlank() && it != "Unknown Artist" }
                    if (artist != null) {
                        directArtists[artist] = (directArtists[artist] ?: 0) + 1
                    }
                }
                val topArtist = if (directArtists.isNotEmpty()) {
                    directArtists.entries.maxWithOrNull(
                        compareBy<Map.Entry<String, Int>> { it.value }.thenByDescending { it.key.lowercase(Locale.US) }
                    )?.key
                } else {
                    val moodMonths = moodEntries.map {
                        val offset = AnalyticsTimeUtils.utcOffsetMinutesFor(it.createdAt, timeZone)
                        AnalyticsTimeUtils.formatLocalDayKey(it.createdAt, offset).substring(0, 7)
                    }.toSet()
                    val aggregated = HashMap<String, Long>()
                    moodMonths.forEach { ym ->
                        artistMsByMonth[ym]?.forEach { (art, ms) ->
                            aggregated[art] = (aggregated[art] ?: 0L) + ms
                        }
                    }
                    aggregated.entries.maxWithOrNull(
                        compareBy<Map.Entry<String, Long>> { it.value }.thenByDescending { it.key.lowercase(Locale.US) }
                    )?.key
                }
                MoodArtistInsight(
                    mood = mood,
                    entryCount = moodEntries.size,
                    topArtist = topArtist
                )
            }

        return JournalInsightStat(
            qualifyingEntryCount = qualifying.size,
            peakMoodMonthLabel = peakMoodMonthLabel,
            peakMoodMonthMs = bestCombo?.monthMs ?: 0L,
            topMoodArtists = topTwoMoods
        )
    }
}

data class ArchetypeInputs(
    val totalSessions: Int,
    val totalListenedMs: Long,
    val completionRatePercent: Int,
    val skipRatePercent: Double,
    val nightHoursSharePercent: Double,
    val uniqueArtists: Int,
    val genreCount: Int,
    val newlyDiscoveredCount: Int,
    val topSongMs: Long,
    val topArtistMs: Long,
    val obsessionPlays: Int,
    val longestStretchMs: Long,
    val biggestDayMs: Long,
    val taggedSessionsSharePercent: Double,
    val qualifyingJournalEntries: Int,
    val oldMusicSharePercent: Double,
    val retroTracksMs: Long
)

/**
 * Deterministic, documented normalized archetype scoring across 8 listener archetypes.
 *
 * Every archetype produces a score normalized strictly to `[0.0, 1.0]` as the average of 2–3
 * `[0.0, 1.0]` sub-metrics. Absent optional signals (such as 0 journal entries or missing `dateAdded`)
 * yield `0.0` without inflating or disadvantaging other archetypes. The top 2 highest-contributing
 * reasons for the winning archetype are surfaced transparently to the user.
 */
object ArchetypeScorer {

    fun score(input: ArchetypeInputs): ArchetypeScoreResult {
        if (input.totalSessions <= 0 || input.totalListenedMs <= 0L) {
            return ArchetypeScoreResult(
                primaryArchetype = "Ready to Listen",
                tagline = "Play tracks from your local library to reveal your listening personality.",
                topReasons = emptyList(),
                scoresByArchetype = emptyMap()
            )
        }

        val totalMsD = input.totalListenedMs.toDouble()
        val diversityTarget = max(4.0, sqrt(input.totalSessions.toDouble()) * 2.2)

        data class Feature(val contribution: Double, val reason: String)
        data class Candidate(val name: String, val tagline: String, val features: List<Feature>) {
            val score: Double = features.map { it.contribution.coerceIn(0.0, 1.0) }.average()
        }

        val completionRatio = (input.completionRatePercent / 100.0).coerceIn(0.0, 1.0)
        val lowSkipRatio = (1.0 - (input.skipRatePercent / 60.0)).coerceIn(0.0, 1.0)
        val nightRatio = (input.nightHoursSharePercent / 45.0).coerceIn(0.0, 1.0)
        val artistVarietyRatio = (input.uniqueArtists / diversityTarget).coerceIn(0.0, 1.0)
        val genreBreadthRatio = (input.genreCount / 6.0).coerceIn(0.0, 1.0)
        val discoveryRatio = if (input.totalSessions > 0) {
            ((input.newlyDiscoveredCount.toDouble() / min(input.totalSessions, 25).toDouble())).coerceIn(0.0, 1.0)
        } else 0.0
        val topSongShare = WrappedMetricsCalculator.safePercent(input.topSongMs.toDouble(), totalMsD)
        val topArtistShare = WrappedMetricsCalculator.safePercent(input.topArtistMs.toDouble(), totalMsD)
        val obsessionStrength = (input.obsessionPlays / 8.0).coerceIn(0.0, 1.0)
        val skipSeverity = (input.skipRatePercent / 45.0).coerceIn(0.0, 1.0)
        val stretchHours = input.longestStretchMs / 3_600_000.0
        val stretchRatio = (stretchHours / 2.5).coerceIn(0.0, 1.0)
        val bigDayHours = input.biggestDayMs / 3_600_000.0
        val bigDayRatio = (bigDayHours / 3.5).coerceIn(0.0, 1.0)
        val journalRatio = (input.qualifyingJournalEntries / 8.0).coerceIn(0.0, 1.0)
        val tagShareRatio = (input.taggedSessionsSharePercent / 50.0).coerceIn(0.0, 1.0)
        val oldMusicRatio = (input.oldMusicSharePercent / 85.0).coerceIn(0.0, 1.0)
        val retroShare = WrappedMetricsCalculator.safePercent(input.retroTracksMs.toDouble(), totalMsD)
        val retroRatio = (retroShare / 60.0).coerceIn(0.0, 1.0)

        val candidates = listOf(
            Candidate(
                name = "Deep Listener",
                tagline = "You give tracks the space to breathe from opening note to outro.",
                features = listOf(
                    Feature(completionRatio, "${input.completionRatePercent}% session completion rate"),
                    Feature(lowSkipRatio, "${String.format(Locale.US, "%.0f", input.skipRatePercent)}% explicit skip rate")
                )
            ),
            Candidate(
                name = "Night Owl",
                tagline = "Your headphones come alive long after the world winds down.",
                features = listOf(
                    Feature(nightRatio, "${String.format(Locale.US, "%.0f", input.nightHoursSharePercent)}% of listening between 22:00 and 04:59"),
                    Feature(completionRatio * 0.85, "${input.completionRatePercent}% late-session completion")
                )
            ),
            Candidate(
                name = "Explorer",
                tagline = "Curiosity keeps you roaming across voices, moods, and scenes.",
                features = listOf(
                    Feature(artistVarietyRatio, "${input.uniqueArtists} unique artists played"),
                    Feature(genreBreadthRatio, "${input.genreCount} distinct genres explored"),
                    Feature(discoveryRatio, "${input.newlyDiscoveredCount} first-ever track discoveries")
                )
            ),
            Candidate(
                name = "Loyalist",
                tagline = "When something hits home, you keep it spinning on heavy rotation.",
                features = listOf(
                    Feature((topSongShare / 25.0).coerceIn(0.0, 1.0), "${String.format(Locale.US, "%.0f", topSongShare)}% of time on top track"),
                    Feature((topArtistShare / 35.0).coerceIn(0.0, 1.0), "${String.format(Locale.US, "%.0f", topArtistShare)}% of time on top artist"),
                    Feature(obsessionStrength, "${input.obsessionPlays} plays during peak 7-day obsession")
                )
            ),
            Candidate(
                name = "Skipper",
                tagline = "Decisive and impatient for the exact right groove—you move fast.",
                features = listOf(
                    Feature(skipSeverity, "${String.format(Locale.US, "%.0f", input.skipRatePercent)}% explicit skip rate"),
                    Feature((1.0 - completionRatio).coerceIn(0.0, 1.0), "${100 - input.completionRatePercent}% incomplete or quick-cut sessions")
                )
            ),
            Candidate(
                name = "Marathoner",
                tagline = "You settle in for long, uninterrupted listening sessions.",
                features = listOf(
                    Feature(stretchRatio, "${String.format(Locale.US, "%.1f", stretchHours)}h longest continuous listening stretch"),
                    Feature(bigDayRatio, "${String.format(Locale.US, "%.1f", bigDayHours)}h on your biggest listening day")
                )
            ),
            Candidate(
                name = "Mood Curator",
                tagline = "Your library is a living diary of hashtags, notes, and personal moods.",
                features = listOf(
                    Feature(journalRatio, "${input.qualifyingJournalEntries} mood journal entries logged"),
                    Feature(tagShareRatio, "${String.format(Locale.US, "%.0f", input.taggedSessionsSharePercent)}% of listening on tagged tracks")
                )
            ),
            Candidate(
                name = "Nostalgist",
                tagline = "Long-held favorites and classic releases anchor your daily rotation.",
                features = listOf(
                    Feature(oldMusicRatio, "${String.format(Locale.US, "%.0f", input.oldMusicSharePercent)}% of listening on older library additions"),
                    Feature(retroRatio, "${String.format(Locale.US, "%.0f", retroShare)}% on tracks released 10+ years ago")
                )
            )
        )

        val winner = candidates.maxWithOrNull(
            compareBy<Candidate> { it.score }.thenByDescending { it.name }
        )!!

        val topReasons = winner.features
            .sortedByDescending { it.contribution }
            .take(2)
            .map { it.reason }

        return ArchetypeScoreResult(
            primaryArchetype = winner.name,
            tagline = winner.tagline,
            topReasons = topReasons,
            scoresByArchetype = candidates.associate { it.name to it.score.coerceIn(0.0, 1.0) }
        )
    }
}
