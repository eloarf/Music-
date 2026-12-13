package com.example.analytics

import androidx.compose.runtime.Immutable
import com.example.artists.ArtistCreditResolver
import com.example.data.database.dao.ArtistDao
import com.example.data.database.dao.GenreDao
import com.example.data.database.dao.JournalDao
import com.example.data.database.dao.ListeningDao
import com.example.data.database.dao.SongDao
import com.example.data.database.dao.TagDao
import com.example.data.database.entity.ListeningSessionEntity
import com.example.data.model.TopEntityStat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale
import java.util.TimeZone

@Immutable
sealed interface WrappedPeriod {
    val label: String
    val subtitle: String

    @Immutable
    data object Last7Days : WrappedPeriod {
        override val label: String = "7 Days"
        override val subtitle: String = "Your week in sound"
    }

    @Immutable
    data object Last30Days : WrappedPeriod {
        override val label: String = "30 Days"
        override val subtitle: String = "Your monthly pulse"
    }

    @Immutable
    data object Last90Days : WrappedPeriod {
        override val label: String = "90 Days"
        override val subtitle: String = "Your seasonal rotation"
    }

    @Immutable
    data class CalendarMonth(val year: Int, val month: Int) : WrappedPeriod {
        private val shortMonth: String
            get() = arrayOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")
                .getOrElse(month.coerceIn(1, 12) - 1) { "Jan" }

        override val label: String = "$shortMonth $year"
        override val subtitle: String = "Monthly deep dive · $label"
    }

    @Immutable
    data class CustomRange(val startDayKey: String, val endDayKey: String) : WrappedPeriod {
        override val label: String = "${startDayKey.takeLast(5)}–${endDayKey.takeLast(5)}"
        override val subtitle: String = "$startDayKey to $endDayKey"
    }

    @Immutable
    data object CurrentStreak : WrappedPeriod {
        override val label: String = "Current Streak"
        override val subtitle: String = "Active listening run"
    }

    @Immutable
    data class Year(val year: Int) : WrappedPeriod {
        override val label: String = year.toString()
        override val subtitle: String = "Your $year in music"
    }

    @Immutable
    data object AllTime : WrappedPeriod {
        override val label: String = "All Time"
        override val subtitle: String = "Your complete archive"
    }
}

@Immutable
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
    val archetypeReasons: List<String> = emptyList(),
    val topSongs: List<TopEntityStat>,
    val topArtists: List<TopEntityStat>,
    val topAlbums: List<TopEntityStat> = emptyList(),
    val topTags: List<TopEntityStat>,
    val topGenre: String?,
    val listeningClock: ListeningClockStats = ListeningClockStats(),
    val calendarHeatmap: List<CalendarHeatmapDay> = emptyList(),
    val biggestDay: BiggestListeningDayStat? = null,
    val longestStretch: ListeningStretchStat? = null,
    val obsession: ObsessionStat? = null,
    val monthlyTopSongs: List<MonthlyTopSongStat> = emptyList(),
    val libraryVintage: LibraryVintageStat = LibraryVintageStat(),
    val discoveryRate: DiscoveryRateStat = DiscoveryRateStat(),
    val skipAnalytics: SkipAnalyticsStat = SkipAnalyticsStat(),
    val journalInsights: JournalInsightStat? = null,
    val extended: WrappedExtendedReport = WrappedExtendedReport()
)

class WrappedReportGenerator(
    private val listeningDao: ListeningDao,
    private val songDao: SongDao,
    private val tagDao: TagDao,
    private val genreDao: GenreDao,
    private val journalDao: JournalDao? = null,
    private val artistDao: ArtistDao? = null
) {
    suspend fun generate(
        period: WrappedPeriod,
        nowMs: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault()
    ): WrappedReport = withContext(Dispatchers.IO) {
        val todayKey = AnalyticsTimeUtils.formatLocalDayKey(nowMs, AnalyticsTimeUtils.utcOffsetMinutesFor(nowMs, timeZone))

        val (periodStartMs, periodEndExclusiveMs, sessions) = when (period) {
            WrappedPeriod.Last7Days -> {
                val startMillis = AnalyticsTimeUtils.startOfDaysAgoMillis(6, nowMs, timeZone)
                val endMillis = nowMs + 1L
                Triple(startMillis, endMillis, listeningDao.getSessionsInRange(startMillis, endMillis))
            }
            WrappedPeriod.Last30Days -> {
                val startMillis = AnalyticsTimeUtils.startOfDaysAgoMillis(29, nowMs, timeZone)
                val endMillis = nowMs + 1L
                Triple(startMillis, endMillis, listeningDao.getSessionsInRange(startMillis, endMillis))
            }
            WrappedPeriod.Last90Days -> {
                val startMillis = AnalyticsTimeUtils.startOfDaysAgoMillis(89, nowMs, timeZone)
                val endMillis = nowMs + 1L
                Triple(startMillis, endMillis, listeningDao.getSessionsInRange(startMillis, endMillis))
            }
            is WrappedPeriod.CalendarMonth -> {
                val clampedMonth = period.month.coerceIn(1, 12)
                val (startMillis, endMillis) = AnalyticsTimeUtils.localMonthBoundsMillis(period.year, clampedMonth, timeZone)
                val startKey = String.format(Locale.US, "%04d-%02d-01", period.year, clampedMonth)
                val endKey = String.format(
                    Locale.US,
                    "%04d-%02d-%02d",
                    period.year,
                    clampedMonth,
                    AnalyticsTimeUtils.daysInMonth(period.year, clampedMonth)
                )
                Triple(
                    startMillis,
                    endMillis,
                    listeningDao.getSessionsForDayKeyRange(startKey, endKey, startMillis, endMillis)
                )
            }
            is WrappedPeriod.CustomRange -> {
                val sKey = minOf(period.startDayKey, period.endDayKey)
                val eKey = maxOf(period.startDayKey, period.endDayKey)
                val (startMillis, endMillis) = AnalyticsTimeUtils.dayKeyBoundsMillis(sKey, eKey, timeZone)
                Triple(
                    startMillis,
                    endMillis,
                    listeningDao.getSessionsForDayKeyRange(sKey, eKey, startMillis, endMillis)
                )
            }
            WrappedPeriod.CurrentStreak -> {
                val boundedStart = AnalyticsTimeUtils.startOfDaysAgoMillis(365, nowMs, timeZone)
                val boundedEnd = nowMs + 1L
                val candidate = listeningDao.getSessionsInRange(boundedStart, boundedEnd)
                val activeDays = candidate.mapTo(HashSet()) { AnalyticsTimeUtils.resolvedLocalDayKey(it, timeZone) }
                val streakLen = AnalyticsTimeUtils.computeCurrentStreakDays(activeDays, todayKey)
                if (streakLen <= 0) {
                    Triple(nowMs, boundedEnd, emptyList())
                } else {
                    val todayEpoch = AnalyticsTimeUtils.parseEpochDay(todayKey) ?: 0L
                    val anchorEnd = if (todayKey in activeDays) todayEpoch else todayEpoch - 1L
                    val streakStartEpoch = anchorEnd - (streakLen - 1).toLong()
                    val sKey = AnalyticsTimeUtils.dateKeyFromEpochDay(streakStartEpoch)
                    val eKey = AnalyticsTimeUtils.dateKeyFromEpochDay(anchorEnd)
                    val (sMs, eMs) = AnalyticsTimeUtils.dayKeyBoundsMillis(sKey, eKey, timeZone)
                    val filtered = candidate.filter {
                        val dk = AnalyticsTimeUtils.resolvedLocalDayKey(it, timeZone)
                        dk >= sKey && dk <= eKey
                    }
                    Triple(sMs, minOf(eMs, boundedEnd), filtered)
                }
            }
            is WrappedPeriod.Year -> {
                val (startMillis, endMillis) = AnalyticsTimeUtils.localYearBoundsMillis(period.year, timeZone)
                val yearSessions = listeningDao.getSessionsForYear(
                    yearStartKey = "${period.year}-01-01",
                    nextYearStartKey = "${period.year + 1}-01-01",
                    startMillis = startMillis,
                    endMillis = endMillis
                )
                Triple(startMillis, endMillis, yearSessions)
            }
            WrappedPeriod.AllTime -> {
                Triple(0L, Long.MAX_VALUE, listeningDao.getAllSessionsOnce())
            }
        }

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
                archetypeReasons = emptyList(),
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
        val allGenres = genreDao.getAllGenresOnce()
        val genreColorMap = allGenres.associate { it.normalizedName to it.colorHex }
        val genreIdMap = allGenres.associate { it.normalizedName to it.id }
        val firstPlayBySong = listeningDao.getFirstPlayPerSongOnce().associate { it.songId to it.firstPlayedMs }
        val lastPlayBeforeBySong = if (periodStartMs > 0L) {
            listeningDao.getLastPlayBeforePerSong(periodStartMs).associate { it.songId to it.lastPlayedMs }
        } else {
            emptyMap()
        }
        val behaviorEvents = if (period is WrappedPeriod.AllTime) {
            listeningDao.getAllBehaviorEventsOnce()
        } else {
            listeningDao.getBehaviorEventsInRange(periodStartMs, periodEndExclusiveMs)
        }
        val priorComparisonSessions = fetchPriorComparisonSessions(period, periodStartMs, periodEndExclusiveMs, timeZone)

        val allJournalEntries = journalDao?.getAllEntriesOnce().orEmpty()
        val periodJournalEntries = if (period is WrappedPeriod.AllTime) {
            allJournalEntries
        } else {
            allJournalEntries.filter { it.createdAt >= periodStartMs && it.createdAt < periodEndExclusiveMs }
        }

        val totalMs = sessions.sumOf { it.actualListenedMs }
        val qualifiedPlays = sessions.count { AnalyticsTimeUtils.resolvedIsQualifiedPlay(it) }
        val completedCount = sessions.count { it.completionStatus == ListeningSessionEntity.STATUS_COMPLETED }
        val completionPct = ((completedCount.toFloat() / sessions.size) * 100f).toInt().coerceIn(0, 100)

        val aliasMap = if (artistDao != null) {
            ArtistCreditResolver.buildAliasMap(artistDao.getAllArtistsOnce(), artistDao.getAllAliasesOnce())
        } else emptyMap()
        val protections = artistDao?.getAllExceptionsOnce()?.map { it.normalizedCredit }?.toSet().orEmpty()

        val uniqueSongs = sessions.map { it.songId ?: it.songTitleSnapshot }.toSet().size
        data class WrappedArtistAcc(
            val displayName: String,
            var totalMs: Long = 0L,
            var playCount: Int = 0,
            val trackKeys: MutableSet<String> = HashSet(),
            var artworkPath: String? = null
        )
        val wrappedArtistAcc = LinkedHashMap<String, WrappedArtistAcc>()
        sessions.forEach { session ->
            val resolved = ArtistCreditResolver.resolveSessionArtists(session, songsRelById, aliasMap, protections)
            val art = session.songId?.let { songsRelById[it]?.song?.artworkPath }
            val trackKey = session.songId?.let { "id:$it" } ?: session.songTitleSnapshot.lowercase()
            resolved.forEach { (normKey, displayName) ->
                val acc = wrappedArtistAcc.getOrPut(normKey) { WrappedArtistAcc(displayName) }
                acc.totalMs += session.actualListenedMs
                acc.playCount += 1
                acc.trackKeys += trackKey
                if (acc.artworkPath == null && art != null) acc.artworkPath = art
            }
        }
        val uniqueArtists = wrappedArtistAcc.size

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
            .sortedWith(
                compareByDescending<TopEntityStat> { it.totalMs }
                    .thenByDescending { it.playCount }
                    .thenBy { it.name.lowercase() }
            )
            .take(5)

        val topArtists = wrappedArtistAcc.values
            .map { acc ->
                TopEntityStat(
                    name = acc.displayName,
                    subtitle = "${acc.trackKeys.size} tracks",
                    playCount = acc.playCount,
                    totalMs = acc.totalMs,
                    artworkPath = acc.artworkPath
                )
            }
            .sortedWith(compareByDescending<TopEntityStat> { it.totalMs }.thenBy { it.name.lowercase() })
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
            .sortedWith(compareByDescending<TopEntityStat> { it.totalMs }.thenBy { it.name.lowercase() })
            .take(5)

        val tagAccumulator = mutableMapOf<String, Pair<Int, Long>>()
        var taggedSessionsMs = 0L
        sessions.forEach { session ->
            val sId = session.songId ?: return@forEach
            val attached = songTagsBySong[sId].orEmpty()
            if (attached.isNotEmpty()) {
                taggedSessionsMs += session.actualListenedMs
            }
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
        val nonUnclassifiedGenres = genreBreakdown.filter { !it.isUnclassified }
        val topGenre = nonUnclassifiedGenres.firstOrNull()?.name

        val listeningClock = WrappedMetricsCalculator.computeListeningClock(sessions, timeZone)
        val calendarHeatmap = WrappedMetricsCalculator.computeCalendarHeatmap(sessions, period, nowMs, timeZone)
        val biggestDay = WrappedMetricsCalculator.computeBiggestListeningDay(sessions, songsRelById, timeZone)
        val longestStretch = WrappedMetricsCalculator.computeLongestStretch(sessions, songsRelById, timeZone)
        val obsession = WrappedMetricsCalculator.computeObsession(sessions, songsRelById, timeZone)
        val monthlyTopSongs = WrappedMetricsCalculator.computeMonthlyTopSongs(sessions, period, songsRelById, timeZone)
        val vintageCutoffMs = if (period is WrappedPeriod.AllTime) {
            AnalyticsTimeUtils.startOfDaysAgoMillis(89, nowMs, timeZone)
        } else {
            periodStartMs
        }
        val libraryVintage = WrappedMetricsCalculator.computeLibraryVintage(sessions, songsRelById, vintageCutoffMs)
        val discoveryRate = WrappedMetricsCalculator.computeDiscoveryRate(
            sessions = sessions,
            firstPlayBySongId = firstPlayBySong,
            periodStartMs = periodStartMs,
            periodEndExclusiveMs = periodEndExclusiveMs,
            songsById = songsRelById
        )
        val skipAnalytics = WrappedMetricsCalculator.computeSkipAnalytics(sessions, songsRelById)
        val journalInsights = WrappedMetricsCalculator.computeJournalInsights(periodJournalEntries, sessions, timeZone)

        val (peakLabel, peakRange) = computePeakTimeOfDay(listeningClock)
        val longestStreak = computeLongestStreak(sessions, timeZone)

        val nightMs = listOf(22, 23, 0, 1, 2, 3, 4).sumOf { listeningClock.hourlyMinutes[it] } * 60_000L
        val nightSharePct = WrappedMetricsCalculator.safePercent(nightMs.toDouble(), totalMs.toDouble())
        val taggedSharePct = WrappedMetricsCalculator.safePercent(taggedSessionsMs.toDouble(), totalMs.toDouble())
        val refYear = (period as? WrappedPeriod.Year)?.year
            ?: (period as? WrappedPeriod.CalendarMonth)?.year
            ?: AnalyticsTimeUtils.ymdFromEpochDay(
                AnalyticsTimeUtils.parseEpochDay(todayKey) ?: 0L
            ).first
        val retroTracksMs = sessions.sumOf { s ->
            val yr = s.songId?.let { songsRelById[it]?.song?.year } ?: 0
            if (yr in 1900..(refYear - 10)) s.actualListenedMs else 0L
        }

        val archetypeResult = ArchetypeScorer.score(
            ArchetypeInputs(
                totalSessions = sessions.size,
                totalListenedMs = totalMs,
                completionRatePercent = completionPct,
                skipRatePercent = skipAnalytics.overallSkipRatePercent,
                nightHoursSharePercent = nightSharePct,
                uniqueArtists = uniqueArtists,
                genreCount = nonUnclassifiedGenres.size,
                newlyDiscoveredCount = discoveryRate.newlyDiscoveredCount,
                topSongMs = topSongs.firstOrNull()?.totalMs ?: 0L,
                topArtistMs = topArtists.firstOrNull()?.totalMs ?: 0L,
                obsessionPlays = obsession?.qualifiedPlays ?: 0,
                longestStretchMs = longestStretch?.totalListenedMs ?: 0L,
                biggestDayMs = biggestDay?.totalMs ?: 0L,
                taggedSessionsSharePercent = taggedSharePct,
                qualifyingJournalEntries = periodJournalEntries.count { !it.mood.isNullOrBlank() },
                oldMusicSharePercent = libraryVintage.oldPercent,
                retroTracksMs = retroTracksMs
            )
        )

        val formattedReason = if (archetypeResult.topReasons.isNotEmpty()) {
            "${archetypeResult.tagline} Driven by ${archetypeResult.topReasons.joinToString(" & ")}."
        } else {
            archetypeResult.tagline
        }

        val extended = WrappedExtendedCalculator.compute(
            period = period,
            sessions = sessions,
            priorComparisonSessions = priorComparisonSessions,
            behaviorEvents = behaviorEvents,
            allSongsWithRel = songsWithRel,
            songsById = songsRelById,
            genreColorMap = genreColorMap,
            genreIdMap = genreIdMap,
            aliasMap = aliasMap,
            protections = protections,
            firstPlayBySongId = firstPlayBySong,
            lastPlayBeforeBySongId = lastPlayBeforeBySong,
            clock = listeningClock,
            biggestDay = biggestDay,
            obsession = obsession,
            longestStreakDays = longestStreak,
            periodStartMs = periodStartMs,
            periodEndExclusiveMs = periodEndExclusiveMs,
            nowMs = nowMs,
            timeZone = timeZone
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
            listenerArchetype = archetypeResult.primaryArchetype,
            archetypeReason = formattedReason,
            archetypeReasons = archetypeResult.topReasons,
            topSongs = topSongs,
            topArtists = topArtists,
            topAlbums = topAlbums,
            topTags = topTags,
            topGenre = topGenre,
            listeningClock = listeningClock,
            calendarHeatmap = calendarHeatmap,
            biggestDay = biggestDay,
            longestStretch = longestStretch,
            obsession = obsession,
            monthlyTopSongs = monthlyTopSongs,
            libraryVintage = libraryVintage,
            discoveryRate = discoveryRate,
            skipAnalytics = skipAnalytics,
            journalInsights = journalInsights,
            extended = extended
        )
    }

    private suspend fun fetchPriorComparisonSessions(
        period: WrappedPeriod,
        periodStartMs: Long,
        periodEndExclusiveMs: Long,
        timeZone: TimeZone
    ): List<ListeningSessionEntity> {
        return when (period) {
            is WrappedPeriod.Year -> {
                val prevYear = period.year - 1
                val (prevStart, prevEnd) = AnalyticsTimeUtils.localYearBoundsMillis(prevYear, timeZone)
                listeningDao.getSessionsForYear(
                    yearStartKey = "$prevYear-01-01",
                    nextYearStartKey = "${period.year}-01-01",
                    startMillis = prevStart,
                    endMillis = prevEnd
                )
            }
            is WrappedPeriod.CalendarMonth -> {
                val prevMonth = if (period.month == 1) 12 else period.month - 1
                val prevYear = if (period.month == 1) period.year - 1 else period.year
                val (prevStart, prevEnd) = AnalyticsTimeUtils.localMonthBoundsMillis(prevYear, prevMonth, timeZone)
                val sKey = String.format(Locale.US, "%04d-%02d-01", prevYear, prevMonth)
                val eKey = String.format(
                    Locale.US,
                    "%04d-%02d-%02d",
                    prevYear,
                    prevMonth,
                    AnalyticsTimeUtils.daysInMonth(prevYear, prevMonth)
                )
                listeningDao.getSessionsForDayKeyRange(sKey, eKey, prevStart, prevEnd)
            }
            WrappedPeriod.Last7Days,
            WrappedPeriod.Last30Days,
            WrappedPeriod.Last90Days,
            is WrappedPeriod.CustomRange -> {
                val span = (periodEndExclusiveMs - periodStartMs).coerceAtLeast(86_400_000L)
                val prevStart = (periodStartMs - span).coerceAtLeast(0L)
                listeningDao.getSessionsInRange(prevStart, periodStartMs)
            }
            WrappedPeriod.CurrentStreak, WrappedPeriod.AllTime -> emptyList()
        }
    }

    private fun computePeakTimeOfDay(clock: ListeningClockStats): Pair<String, String> {
        val bucketMins = LongArray(4)
        for (hour in 0..23) {
            val mins = clock.hourlyMinutes.getOrElse(hour) { 0L }
            when (hour) {
                in 5..11 -> bucketMins[0] += mins
                in 12..16 -> bucketMins[1] += mins
                in 17..21 -> bucketMins[2] += mins
                else -> bucketMins[3] += mins
            }
        }
        val maxIdx = bucketMins.indices.maxByOrNull { bucketMins[it] } ?: 2
        return when (maxIdx) {
            0 -> "Morning Listener" to "05:00 – 11:59"
            1 -> "Afternoon Groove" to "12:00 – 16:59"
            2 -> "Evening Unwind" to "17:00 – 21:59"
            else -> "Night Owl" to "22:00 – 04:59"
        }
    }

    private fun computeLongestStreak(
        sessions: List<ListeningSessionEntity>,
        timeZone: TimeZone
    ): Int {
        val dayKeys = sessions.flatMap { session ->
            val slices = AnalyticsTimeUtils.splitSessionAcrossLocalHours(session, timeZone)
            if (slices.isEmpty()) {
                listOf(AnalyticsTimeUtils.resolvedLocalDayKey(session, timeZone))
            } else {
                slices.map { it.localDayKey }
            }
        }
        return AnalyticsTimeUtils.computeLongestStreakDays(dayKeys)
    }
}
