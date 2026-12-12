package com.example.analytics

import com.example.artists.ArtistCreditResolver
import com.example.data.database.dao.SongWithRelations
import com.example.data.database.entity.ListeningSessionEntity
import com.example.data.database.entity.PlaybackBehaviorEventEntity
import java.util.Locale
import java.util.TimeZone
import kotlin.math.ceil
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min

internal object WrappedExtendedCalculator {

    private const val FRONT_TO_BACK_GAP_MS = 15L * 60_000L
    private const val EARLY_SKIP_MS = 15_000L
    private const val MIN_RATE_ATTEMPTS = 3

    fun compute(
        period: WrappedPeriod,
        sessions: List<ListeningSessionEntity>,
        priorComparisonSessions: List<ListeningSessionEntity>,
        behaviorEvents: List<PlaybackBehaviorEventEntity>,
        allSongsWithRel: List<SongWithRelations>,
        songsById: Map<Long, SongWithRelations>,
        genreColorMap: Map<String, Long>,
        aliasMap: Map<String, com.example.artists.CanonicalArtistMapping>,
        protections: Set<String>,
        firstPlayBySongId: Map<Long, Long>,
        lastPlayBeforeBySongId: Map<Long, Long>,
        clock: ListeningClockStats,
        biggestDay: BiggestListeningDayStat?,
        obsession: ObsessionStat?,
        longestStreakDays: Int,
        periodStartMs: Long,
        periodEndExclusiveMs: Long,
        nowMs: Long,
        timeZone: TimeZone
    ): WrappedExtendedReport {
        val totalMs = sessions.sumOf { it.actualListenedMs.coerceAtLeast(0L) }
        val totalAttempts = sessions.size
        val qualifiedPlays = sessions.count { AnalyticsTimeUtils.resolvedIsQualifiedPlay(it) }
        val completedPlays = sessions.count { it.completionStatus == ListeningSessionEntity.STATUS_COMPLETED }
        val partialPlays = sessions.count { it.completionStatus == ListeningSessionEntity.STATUS_PARTIAL }
        val explicitSkips = sessions.count {
            it.endReason == ListeningSessionEntity.REASON_SKIPPED_NEXT ||
                it.endReason == ListeningSessionEntity.REASON_SKIPPED_PREVIOUS
        }
        val stoppedOrInterrupted = sessions.count {
            it.endReason == ListeningSessionEntity.REASON_STOPPED ||
                it.endReason == ListeningSessionEntity.REASON_INTERRUPTED
        }
        val seekAwayCount = sessions.count { it.endReason == ListeningSessionEntity.REASON_SEEK_AWAY }

        val activeDayKeys = HashSet<String>()
        sessions.forEach { s ->
            val slices = AnalyticsTimeUtils.splitSessionAcrossLocalHours(s, timeZone)
            if (slices.isEmpty()) {
                activeDayKeys += AnalyticsTimeUtils.resolvedLocalDayKey(s, timeZone)
            } else {
                slices.forEach { activeDayKeys += it.localDayKey }
            }
        }
        val sortedActiveEpochs = activeDayKeys.mapNotNull(AnalyticsTimeUtils::parseEpochDay).sorted()

        val todayKey = AnalyticsTimeUtils.formatLocalDayKey(nowMs, AnalyticsTimeUtils.utcOffsetMinutesFor(nowMs, timeZone))
        val currentStreak = AnalyticsTimeUtils.computeCurrentStreakDays(activeDayKeys, todayKey)

        var longestBreakDays = 0
        var breakStart: String? = null
        var breakEnd: String? = null
        for (i in 1 until sortedActiveEpochs.size) {
            val gap = (sortedActiveEpochs[i] - sortedActiveEpochs[i - 1] - 1L).toInt()
            if (gap > longestBreakDays) {
                longestBreakDays = gap
                breakStart = AnalyticsTimeUtils.dateKeyFromEpochDay(sortedActiveEpochs[i - 1] + 1L)
                breakEnd = AnalyticsTimeUtils.dateKeyFromEpochDay(sortedActiveEpochs[i] - 1L)
            }
        }

        val (calendarDays, isPartialPeriod, partialDisclosure) = resolveCalendarDaysAndPartialNote(
            period = period,
            sortedActiveEpochs = sortedActiveEpochs,
            nowMs = nowMs,
            timeZone = timeZone
        )

        val avgSessionMs = if (totalAttempts > 0) totalMs / totalAttempts else 0L
        val avgCompletionPct = computeAverageCompletionPercent(sessions, songsById)

        // Deep Song Stats
        val (songsByTime, songsByPlays, unskippableGems) = computeDeepSongs(
            sessions = sessions,
            totalMsAll = totalMs,
            songsById = songsById,
            timeZone = timeZone
        )

        // Artist Universe
        val artistUniverse = computeArtistUniverse(
            sessions = sessions,
            totalMsAll = totalMs,
            songsById = songsById,
            aliasMap = aliasMap,
            protections = protections,
            timeZone = timeZone
        )

        // Deep Albums (with library tracks explored % & front-to-back runs)
        val topAlbums = computeAlbumDeepStats(
            sessions = sessions,
            totalMsAll = totalMs,
            allSongsWithRel = allSongsWithRel,
            songsById = songsById
        )

        // Genre Universe + Diversity Index + Monthly Genre Leaders
        val genreUniverse = computeGenreUniverse(
            sessions = sessions,
            songsById = songsById,
            genreColorMap = genreColorMap,
            timeZone = timeZone
        )

        val uniqueAlbums = sessions.mapNotNull { s ->
            val alb = s.songId?.let { songsById[it]?.song?.album } ?: s.albumSnapshot
            alb.takeIf { it.isNotBlank() && it != "Unknown Album" }?.lowercase(Locale.US)
        }.toSet().size

        val totalSecondsAll = totalMs / 1000L
        val v9Count = sessions.count { it.trackingSchemaVersion >= ListeningSessionEntity.TRACKING_VERSION_V9 }

        val overview = WrappedOverviewTotals(
            totalListenedMs = totalMs,
            equivalentDays = totalMs.toDouble() / 86_400_000.0,
            hoursPart = totalSecondsAll / 3600L,
            minutesPart = (totalSecondsAll % 3600L) / 60L,
            secondsPart = totalSecondsAll % 60L,
            totalAttempts = totalAttempts,
            qualifiedPlays = qualifiedPlays,
            completedPlays = completedPlays,
            partialPlays = partialPlays,
            explicitSkips = explicitSkips,
            stoppedOrInterruptedCount = stoppedOrInterrupted,
            seekAwayCount = seekAwayCount,
            avgCompletionPercent = avgCompletionPct,
            avgSessionMs = avgSessionMs,
            uniqueSongs = songsByTime.size,
            uniqueArtists = artistUniverse.topArtists.size,
            uniqueAlbums = uniqueAlbums,
            uniqueGenres = genreUniverse.stats.count { !it.isUnclassified },
            activeDays = activeDayKeys.size,
            calendarDaysInPeriod = calendarDays,
            avgMsPerActiveDay = if (activeDayKeys.isNotEmpty()) totalMs / activeDayKeys.size else 0L,
            avgMsPerCalendarDay = if (calendarDays > 0) totalMs / calendarDays else 0L,
            currentStreakDays = currentStreak,
            longestStreakDays = longestStreakDays,
            longestBreakDays = longestBreakDays,
            longestBreakStartDayKey = breakStart,
            longestBreakEndDayKey = breakEnd,
            v9TrackedSessionsCount = v9Count,
            totalSessionsCount = totalAttempts,
            isPartialPeriod = isPartialPeriod,
            partialPeriodDisclosure = partialDisclosure
        )

        // Skips vs Unskippables
        val skipDeepStats = computeSkipDeepStats(
            sessions = sessions,
            songsById = songsById,
            unskippableGems = unskippableGems
        )

        // Time, Dayparts, Continuous Sessions, Screen-off
        val timeAndContext = WrappedBehaviorAndReceiptsCalculator.computeTimeAndContext(
            sessions = sessions,
            clock = clock,
            songsById = songsById,
            timeZone = timeZone
        )

        // Behavior & Modes (v9 gated)
        val behaviorAndModes = WrappedBehaviorAndReceiptsCalculator.computeBehaviorAndModes(
            sessions = sessions,
            events = behaviorEvents
        )

        // Discovery vs Library Additions & Dormant Comebacks
        val discoveryDeepStats = computeDiscoveryDeepStats(
            sessions = sessions,
            songsByTime = songsByTime,
            allSongsWithRel = allSongsWithRel,
            songsById = songsById,
            firstPlayBySongId = firstPlayBySongId,
            lastPlayBeforeBySongId = lastPlayBeforeBySongId,
            periodStartMs = periodStartMs,
            periodEndExclusiveMs = periodEndExclusiveMs,
            timeZone = timeZone
        )

        // Comparisons
        val comparisons = WrappedComparisonCalculator.computeComparisons(
            period = period,
            periodSessions = sessions,
            priorSessions = priorComparisonSessions,
            songsById = songsById,
            nowMs = nowMs,
            timeZone = timeZone
        )

        // Documentary Receipts
        val receipts = WrappedBehaviorAndReceiptsCalculator.buildReceipts(
            overview = overview,
            songsByTime = songsByTime,
            songsByPlays = songsByPlays,
            artistUniverse = artistUniverse,
            topAlbums = topAlbums,
            skipDeepStats = skipDeepStats,
            timeStats = timeAndContext,
            behaviorStats = behaviorAndModes,
            discoveryStats = discoveryDeepStats,
            biggestDay = biggestDay,
            obsession = obsession
        )

        return WrappedExtendedReport(
            overview = overview,
            songsByTime = songsByTime.take(25),
            songsByPlays = songsByPlays.take(25),
            artistUniverse = artistUniverse,
            topAlbums = topAlbums.take(15),
            genreUniverse = genreUniverse,
            skipDeepStats = skipDeepStats,
            timeAndContext = timeAndContext,
            behaviorAndModes = behaviorAndModes,
            comparisons = comparisons,
            discoveryDeepStats = discoveryDeepStats,
            receipts = receipts
        )
    }

    private fun resolveCalendarDaysAndPartialNote(
        period: WrappedPeriod,
        sortedActiveEpochs: List<Long>,
        nowMs: Long,
        timeZone: TimeZone
    ): Triple<Int, Boolean, String?> {
        val todayKey = AnalyticsTimeUtils.formatLocalDayKey(nowMs, AnalyticsTimeUtils.utcOffsetMinutesFor(nowMs, timeZone))
        val todayEpoch = AnalyticsTimeUtils.parseEpochDay(todayKey) ?: 0L
        val (todayYr, todayMo, _) = AnalyticsTimeUtils.ymdFromEpochDay(todayEpoch)

        return when (period) {
            is WrappedPeriod.Year -> {
                val fullDays = AnalyticsTimeUtils.daysInYear(period.year)
                if (period.year == todayYr && !todayKey.endsWith("-12-31")) {
                    val jan1 = AnalyticsTimeUtils.epochDayFromYmd(period.year, 1, 1)
                    val elapsed = (todayEpoch - jan1 + 1L).toInt().coerceIn(1, fullDays)
                    Triple(elapsed, true, "${period.year} year-to-date ($elapsed of $fullDays days elapsed).")
                } else {
                    Triple(fullDays, false, null)
                }
            }
            is WrappedPeriod.CalendarMonth -> {
                val monthDays = AnalyticsTimeUtils.daysInMonth(period.year, period.month)
                if (period.year == todayYr && period.month == todayMo) {
                    val mStart = AnalyticsTimeUtils.epochDayFromYmd(period.year, period.month, 1)
                    val elapsed = (todayEpoch - mStart + 1L).toInt().coerceIn(1, monthDays)
                    Triple(elapsed, elapsed < monthDays, if (elapsed < monthDays) "Month in progress ($elapsed of $monthDays days)." else null)
                } else {
                    Triple(monthDays, false, null)
                }
            }
            WrappedPeriod.Last7Days -> Triple(7, false, null)
            WrappedPeriod.Last30Days -> Triple(30, false, null)
            WrappedPeriod.Last90Days -> Triple(90, false, null)
            is WrappedPeriod.CustomRange -> {
                val s = AnalyticsTimeUtils.parseEpochDay(period.startDayKey) ?: todayEpoch
                val e = (AnalyticsTimeUtils.parseEpochDay(period.endDayKey) ?: s).coerceAtLeast(s)
                Triple((e - s + 1L).toInt().coerceAtLeast(1), false, null)
            }
            WrappedPeriod.CurrentStreak -> Triple(sortedActiveEpochs.size.coerceAtLeast(1), false, null)
            WrappedPeriod.AllTime -> {
                val span = if (sortedActiveEpochs.isNotEmpty()) {
                    (sortedActiveEpochs.last() - sortedActiveEpochs.first() + 1L).toInt().coerceAtLeast(1)
                } else 0
                Triple(span, false, null)
            }
        }
    }

    private fun computeAverageCompletionPercent(
        sessions: List<ListeningSessionEntity>,
        songsById: Map<Long, SongWithRelations>
    ): Double {
        if (sessions.isEmpty()) return 0.0
        var sumRatio = 0.0
        var counted = 0
        sessions.forEach { s ->
            val trackDur = max(s.durationAtPlaybackMs, s.songId?.let { songsById[it]?.song?.durationMs } ?: 0L)
            if (trackDur > 0L) {
                sumRatio += (s.actualListenedMs.toDouble() / trackDur.toDouble()).coerceIn(0.0, 1.0) * 100.0
                counted++
            } else {
                sumRatio += when (s.completionStatus) {
                    ListeningSessionEntity.STATUS_COMPLETED -> 100.0
                    ListeningSessionEntity.STATUS_PARTIAL -> 50.0
                    else -> 15.0
                }
                counted++
            }
        }
        return if (counted > 0) (sumRatio / counted.toDouble()).coerceIn(0.0, 100.0) else 0.0
    }

    private fun computeDeepSongs(
        sessions: List<ListeningSessionEntity>,
        totalMsAll: Long,
        songsById: Map<Long, SongWithRelations>,
        timeZone: TimeZone
    ): Triple<List<WrappedSongDeepStat>, List<WrappedSongDeepStat>, List<WrappedSongDeepStat>> {
        class SongAcc(
            val songId: Long?,
            val title: String,
            val artist: String,
            val album: String,
            val artworkPath: String?,
            val durationMs: Long
        ) {
            var totalMs = 0L
            var attempts = 0
            var qualified = 0
            var completed = 0
            var partial = 0
            var explicitSkips = 0
            var replays = 0
            var resumes = 0
            var maxSingleSessionMs = 0L
            var completionSum = 0.0
            var completionCount = 0
            val playsByDay = HashMap<String, Int>()
            val playsByHour = HashMap<String, Int>()
            val distinctWeeks = HashSet<Long>()
            val distinctMonths = HashSet<String>()
            var firstDay: String? = null
            var lastDay: String? = null
        }

        val accMap = LinkedHashMap<String, SongAcc>()
        sessions.forEach { s ->
            val song = s.songId?.let { songsById[it]?.song }
            val title = song?.title ?: s.songTitleSnapshot
            val artist = song?.artist ?: s.artistSnapshot
            val album = song?.album ?: s.albumSnapshot
            val art = song?.artworkPath
            val dur = max(s.durationAtPlaybackMs, song?.durationMs ?: 0L)
            val key = s.songId?.let { "id:$it" }
                ?: "t:${title.lowercase(Locale.US)}||${artist.lowercase(Locale.US)}"

            val acc = accMap.getOrPut(key) { SongAcc(s.songId, title, artist, album, art, dur) }
            val listened = s.actualListenedMs.coerceAtLeast(0L)
            acc.totalMs += listened
            acc.attempts++
            val isQual = AnalyticsTimeUtils.resolvedIsQualifiedPlay(s)
            if (isQual) acc.qualified++
            if (s.completionStatus == ListeningSessionEntity.STATUS_COMPLETED) acc.completed++
            else if (s.completionStatus == ListeningSessionEntity.STATUS_PARTIAL) acc.partial++
            if (s.endReason == ListeningSessionEntity.REASON_SKIPPED_NEXT ||
                s.endReason == ListeningSessionEntity.REASON_SKIPPED_PREVIOUS
            ) acc.explicitSkips++
            acc.replays += s.replayCount + if (s.replayCount == 0 && s.isReplayed) 1 else 0
            acc.resumes += s.resumeCount
            if (listened > acc.maxSingleSessionMs) acc.maxSingleSessionMs = listened

            if (dur > 0L) {
                acc.completionSum += (listened.toDouble() / dur.toDouble()).coerceIn(0.0, 1.0) * 100.0
                acc.completionCount++
            } else {
                acc.completionSum += if (s.completionStatus == ListeningSessionEntity.STATUS_COMPLETED) 100.0 else if (isQual) 55.0 else 15.0
                acc.completionCount++
            }

            val dayKey = AnalyticsTimeUtils.resolvedLocalDayKey(s, timeZone)
            acc.playsByDay[dayKey] = (acc.playsByDay[dayKey] ?: 0) + 1
            val hour = AnalyticsTimeUtils.localHourFor(s.sessionStart, AnalyticsTimeUtils.effectiveUtcOffsetMinutes(s, timeZone))
            val hourBucket = "$dayKey@${String.format(Locale.US, "%02d", hour)}"
            acc.playsByHour[hourBucket] = (acc.playsByHour[hourBucket] ?: 0) + 1
            acc.distinctMonths += dayKey.take(7)
            AnalyticsTimeUtils.parseEpochDay(dayKey)?.let { ep ->
                acc.distinctWeeks += (ep + 3L) / 7L
            }
            if (acc.firstDay == null || dayKey < acc.firstDay!!) acc.firstDay = dayKey
            if (acc.lastDay == null || dayKey > acc.lastDay!!) acc.lastDay = dayKey
        }

        fun toStat(acc: SongAcc): WrappedSongDeepStat {
            val peakDay = acc.playsByDay.entries.maxWithOrNull(
                compareBy<Map.Entry<String, Int>> { it.value }.thenByDescending { it.key }
            )
            val peakHour = acc.playsByHour.entries.maxWithOrNull(
                compareBy<Map.Entry<String, Int>> { it.value }.thenByDescending { it.key }
            )
            val peakHourFmt = peakHour?.key?.let {
                val parts = it.split("@")
                if (parts.size == 2) "${parts[0]} at ${parts[1]}:00" else it
            }
            return WrappedSongDeepStat(
                rank = 0,
                isTiedRank = false,
                songId = acc.songId,
                title = acc.title,
                artist = acc.artist,
                album = acc.album,
                artworkPath = acc.artworkPath,
                durationMs = acc.durationMs,
                totalMs = acc.totalMs,
                timeSharePercent = WrappedMetricsCalculator.safePercent(acc.totalMs.toDouble(), totalMsAll.toDouble()),
                attempts = acc.attempts,
                qualifiedPlays = acc.qualified,
                completedPlays = acc.completed,
                partialPlays = acc.partial,
                explicitSkips = acc.explicitSkips,
                replays = acc.replays,
                resumes = acc.resumes,
                avgCompletionPercent = if (acc.completionCount > 0) acc.completionSum / acc.completionCount else 0.0,
                longestSingleSessionMs = acc.maxSingleSessionMs,
                maxPlaysSingleDay = peakDay?.value ?: 0,
                maxPlaysDayKey = peakDay?.key,
                maxPlaysSingleHour = peakHour?.value ?: 0,
                maxPlaysHourLabel = peakHourFmt,
                distinctDays = acc.playsByDay.size,
                distinctWeeks = acc.distinctWeeks.size,
                distinctMonths = acc.distinctMonths.size,
                firstPlayedDayKey = acc.firstDay,
                lastPlayedDayKey = acc.lastDay
            )
        }

        val rawStats = accMap.values.map(::toStat)

        fun applyDenseTiedRanks(
            sorted: List<WrappedSongDeepStat>,
            metric: (WrappedSongDeepStat) -> Long
        ): List<WrappedSongDeepStat> {
            val freq = HashMap<Long, Int>()
            sorted.forEach { s -> val v = metric(s); freq[v] = (freq[v] ?: 0) + 1 }
            var currentRank = 1
            return sorted.mapIndexed { idx, s ->
                if (idx > 0 && metric(s) != metric(sorted[idx - 1])) {
                    currentRank = idx + 1
                }
                s.copy(rank = currentRank, isTiedRank = (freq[metric(s)] ?: 0) > 1)
            }
        }

        val byTime = applyDenseTiedRanks(
            rawStats.sortedWith(
                compareByDescending<WrappedSongDeepStat> { it.totalMs }
                    .thenByDescending { it.qualifiedPlays }
                    .thenBy { it.title.lowercase(Locale.US) }
            )
        ) { it.totalMs }

        val byPlays = applyDenseTiedRanks(
            rawStats.sortedWith(
                compareByDescending<WrappedSongDeepStat> { it.qualifiedPlays }
                    .thenByDescending { it.totalMs }
                    .thenBy { it.title.lowercase(Locale.US) }
            )
        ) { it.qualifiedPlays.toLong() }

        val unskippable = rawStats
            .filter { it.qualifiedPlays >= MIN_RATE_ATTEMPTS }
            .sortedWith(
                compareBy<WrappedSongDeepStat> { it.explicitSkips }
                    .thenByDescending { it.avgCompletionPercent }
                    .thenByDescending { it.qualifiedPlays }
                    .thenByDescending { it.totalMs }
            )
            .take(10)

        return Triple(byTime, byPlays, unskippable)
    }

    private fun computeArtistUniverse(
        sessions: List<ListeningSessionEntity>,
        totalMsAll: Long,
        songsById: Map<Long, SongWithRelations>,
        aliasMap: Map<String, com.example.artists.CanonicalArtistMapping>,
        protections: Set<String>,
        timeZone: TimeZone
    ): WrappedArtistUniverse {
        if (sessions.isEmpty()) return WrappedArtistUniverse()

        class ArtistAcc(val key: String, val name: String) {
            var artworkPath: String? = null
            var totalMs = 0L
            var attempts = 0
            var qualified = 0
            var completed = 0
            var explicitSkips = 0
            var completionSum = 0.0
            var completionCount = 0
            var soloCount = 0
            var collabCount = 0
            val trackKeys = HashSet<String>()
            val dayKeys = HashSet<String>()
            val weeks = HashSet<Long>()
            val months = HashSet<String>()
            val songMs = HashMap<String, Pair<String, Long>>()
            val albumMs = HashMap<String, Pair<String, Long>>()
        }

        class PairAcc(val a: String, val b: String) {
            var totalMs = 0L
            var sessions = 0
            val tracks = HashSet<String>()
        }

        val accMap = LinkedHashMap<String, ArtistAcc>()
        val pairMap = HashMap<String, PairAcc>()
        var multiArtistSessions = 0

        sessions.forEach { s ->
            val resolved = ArtistCreditResolver.resolveSessionArtists(s, songsById, aliasMap, protections)
            val song = s.songId?.let { songsById[it]?.song }
            val art = song?.artworkPath
            val songTitle = song?.title ?: s.songTitleSnapshot
            val albumTitle = song?.album ?: s.albumSnapshot
            val trackKey = s.songId?.let { "id:$it" } ?: songTitle.lowercase(Locale.US)
            val dur = max(s.durationAtPlaybackMs, song?.durationMs ?: 0L)
            val listened = s.actualListenedMs.coerceAtLeast(0L)
            val isCollab = resolved.size > 1
            if (isCollab) multiArtistSessions++
            val dayKey = AnalyticsTimeUtils.resolvedLocalDayKey(s, timeZone)
            val ym = dayKey.take(7)
            val weekIdx = AnalyticsTimeUtils.parseEpochDay(dayKey)?.let { (it + 3L) / 7L }

            val compPct = if (dur > 0L) {
                (listened.toDouble() / dur.toDouble()).coerceIn(0.0, 1.0) * 100.0
            } else if (s.completionStatus == ListeningSessionEntity.STATUS_COMPLETED) 100.0 else 50.0

            resolved.forEach { (normKey, displayName) ->
                val acc = accMap.getOrPut(normKey) { ArtistAcc(normKey, displayName) }
                if (acc.artworkPath == null && art != null) acc.artworkPath = art
                acc.totalMs += listened
                acc.attempts++
                if (AnalyticsTimeUtils.resolvedIsQualifiedPlay(s)) acc.qualified++
                if (s.completionStatus == ListeningSessionEntity.STATUS_COMPLETED) acc.completed++
                if (s.endReason == ListeningSessionEntity.REASON_SKIPPED_NEXT ||
                    s.endReason == ListeningSessionEntity.REASON_SKIPPED_PREVIOUS
                ) acc.explicitSkips++
                acc.completionSum += compPct
                acc.completionCount++
                if (isCollab) acc.collabCount++ else acc.soloCount++
                acc.trackKeys += trackKey
                acc.dayKeys += dayKey
                if (weekIdx != null) acc.weeks += weekIdx
                acc.months += ym
                val prevSong = acc.songMs[trackKey]
                acc.songMs[trackKey] = songTitle to ((prevSong?.second ?: 0L) + listened)
                if (albumTitle.isNotBlank() && albumTitle != "Unknown Album") {
                    val albKey = albumTitle.lowercase(Locale.US)
                    val prevAlb = acc.albumMs[albKey]
                    acc.albumMs[albKey] = albumTitle to ((prevAlb?.second ?: 0L) + listened)
                }
            }

            if (resolved.size >= 2) {
                for (i in 0 until resolved.size) {
                    for (j in i + 1 until resolved.size) {
                        val first = resolved[i]
                        val second = resolved[j]
                        val (orderedA, orderedB) = if (first.first <= second.first) first to second else second to first
                        val pk = "${orderedA.first}||${orderedB.first}"
                        val pAcc = pairMap.getOrPut(pk) { PairAcc(orderedA.second, orderedB.second) }
                        pAcc.totalMs += listened
                        pAcc.sessions++
                        pAcc.tracks += trackKey
                    }
                }
            }
        }

        val sorted = accMap.values.sortedWith(
            compareByDescending<ArtistAcc> { it.totalMs }
                .thenByDescending { it.qualified }
                .thenBy { it.name.lowercase(Locale.US) }
        )
        val msFreq = HashMap<Long, Int>()
        sorted.forEach { msFreq[it.totalMs] = (msFreq[it.totalMs] ?: 0) + 1 }

        var rank = 1
        val deepList = sorted.mapIndexed { idx, acc ->
            if (idx > 0 && acc.totalMs != sorted[idx - 1].totalMs) rank = idx + 1
            WrappedArtistDeepStat(
                rank = rank,
                isTiedRank = (msFreq[acc.totalMs] ?: 0) > 1,
                artistKey = acc.key,
                artistName = acc.name,
                artworkPath = acc.artworkPath,
                totalMs = acc.totalMs,
                timeSharePercent = WrappedMetricsCalculator.safePercent(acc.totalMs.toDouble(), totalMsAll.toDouble()),
                attempts = acc.attempts,
                qualifiedPlays = acc.qualified,
                completedPlays = acc.completed,
                explicitSkips = acc.explicitSkips,
                skipRatePercent = WrappedMetricsCalculator.safePercent(acc.explicitSkips.toDouble(), acc.attempts.toDouble()),
                avgCompletionPercent = if (acc.completionCount > 0) acc.completionSum / acc.completionCount else 0.0,
                uniqueSongs = acc.trackKeys.size,
                soloSessionsCount = acc.soloCount,
                collabSessionsCount = acc.collabCount,
                distinctDays = acc.dayKeys.size,
                distinctWeeks = acc.weeks.size,
                distinctMonths = acc.months.size,
                longestArtistStreakDays = AnalyticsTimeUtils.computeLongestStreakDays(acc.dayKeys),
                definingTrackTitle = acc.songMs.values.maxByOrNull { it.second }?.first,
                definingAlbumName = acc.albumMs.values.maxByOrNull { it.second }?.first
            )
        }

        val sumShares = deepList.sumOf { it.timeSharePercent }
        val overlapDisclosure = if (multiArtistSessions > 0 || sumShares > 100.1) {
            "Collaborative tracks credit full listening time to each credited artist (combined shares sum to ${String.format(Locale.US, "%.1f", sumShares)}%)."
        } else null

        val mostConsistent = deepList
            .filter { it.distinctWeeks >= 2 || it.distinctDays >= 3 }
            .maxWithOrNull(
                compareBy<WrappedArtistDeepStat> { it.distinctWeeks }
                    .thenBy { it.distinctDays }
                    .thenBy { it.totalMs }
            )

        val topPair = pairMap.values
            .maxWithOrNull(compareBy<PairAcc> { it.sessions }.thenBy { it.totalMs })
            ?.let {
                WrappedCollabPairStat(
                    primaryArtist = it.a,
                    partnerArtist = it.b,
                    totalMs = it.totalMs,
                    sessionCount = it.sessions,
                    trackCount = it.tracks.size
                )
            }

        return WrappedArtistUniverse(
            topArtists = deepList.take(20),
            collabOverlapDisclosure = overlapDisclosure,
            sumOfArtistSharesPercent = sumShares,
            mostConsistentArtist = mostConsistent,
            topCollabPair = topPair
        )
    }

    private fun computeAlbumDeepStats(
        sessions: List<ListeningSessionEntity>,
        totalMsAll: Long,
        allSongsWithRel: List<SongWithRelations>,
        songsById: Map<Long, SongWithRelations>
    ): List<WrappedAlbumDeepStat> {
        val libraryTracksByAlbumKey = HashMap<String, MutableList<Long>>()
        allSongsWithRel.forEach { rel ->
            val alb = rel.song.album.trim()
            if (alb.isNotBlank() && alb != "Unknown Album") {
                libraryTracksByAlbumKey.getOrPut(alb.lowercase(Locale.US)) { ArrayList() }.add(rel.song.id)
            }
        }

        class AlbAcc(val key: String, val name: String, val artist: String, var art: String?) {
            var totalMs = 0L
            var attempts = 0
            var qualified = 0
            var completed = 0
            val heardTrackKeys = HashSet<String>()
            val completedTrackKeys = HashSet<String>()
            val sessionsChronological = ArrayList<ListeningSessionEntity>()
        }

        val map = LinkedHashMap<String, AlbAcc>()
        sessions.forEach { s ->
            val song = s.songId?.let { songsById[it]?.song }
            val albName = (song?.album ?: s.albumSnapshot).trim()
            if (albName.isBlank() || albName == "Unknown Album") return@forEach
            val key = albName.lowercase(Locale.US)
            val artist = song?.albumArtist?.takeIf { it.isNotBlank() }
                ?: song?.artist?.takeIf { it.isNotBlank() }
                ?: s.artistSnapshot.ifBlank { "Unknown Artist" }
            val acc = map.getOrPut(key) { AlbAcc(key, albName, artist, song?.artworkPath) }
            if (acc.art == null && song?.artworkPath != null) acc.art = song.artworkPath
            acc.totalMs += s.actualListenedMs.coerceAtLeast(0L)
            acc.attempts++
            if (AnalyticsTimeUtils.resolvedIsQualifiedPlay(s)) acc.qualified++
            if (s.completionStatus == ListeningSessionEntity.STATUS_COMPLETED) acc.completed++
            val tk = s.songId?.toString() ?: s.songTitleSnapshot.lowercase(Locale.US)
            acc.heardTrackKeys += tk
            if (s.completionStatus == ListeningSessionEntity.STATUS_COMPLETED) {
                acc.completedTrackKeys += tk
            }
            acc.sessionsChronological += s
        }

        fun countFrontToBackRuns(acc: AlbAcc, libCount: Int): Int {
            if (libCount < 3) return 0
            val ordered = acc.sessionsChronological.sortedBy { it.sessionStart }
            val neededDistinct = max(3, ceil(libCount * 0.8).toInt())
            var runs = 0
            var idx = 0
            while (idx < ordered.size) {
                val window = ArrayList<ListeningSessionEntity>()
                window += ordered[idx]
                var lastEnd = max(ordered[idx].sessionEnd, ordered[idx].sessionStart + ordered[idx].actualListenedMs)
                var j = idx + 1
                while (j < ordered.size) {
                    val cur = ordered[j]
                    if (cur.sessionStart - lastEnd <= FRONT_TO_BACK_GAP_MS) {
                        window += cur
                        lastEnd = max(cur.sessionEnd, cur.sessionStart + cur.actualListenedMs)
                        j++
                    } else break
                }
                val qualifiedWindow = window.filter { AnalyticsTimeUtils.resolvedIsQualifiedPlay(it) }
                val distinctTracks = qualifiedWindow.map { it.songId ?: it.songTitleSnapshot }.toSet()
                if (distinctTracks.size >= neededDistinct) {
                    val trackNumbers = qualifiedWindow.mapNotNull { s ->
                        s.songId?.let { songsById[it]?.song?.trackNumber }?.takeIf { it > 0 }
                    }
                    val nonDecreasing = trackNumbers.size < 2 ||
                        trackNumbers.zipWithNext().all { (a, b) -> a <= b }
                    if (nonDecreasing) runs++
                }
                idx = j
            }
            return runs
        }

        val sorted = map.values.sortedWith(
            compareByDescending<AlbAcc> { it.totalMs }
                .thenByDescending { it.qualified }
                .thenBy { it.name.lowercase(Locale.US) }
        )
        val msFreq = HashMap<Long, Int>()
        sorted.forEach { msFreq[it.totalMs] = (msFreq[it.totalMs] ?: 0) + 1 }

        var rank = 1
        return sorted.mapIndexed { idx, acc ->
            if (idx > 0 && acc.totalMs != sorted[idx - 1].totalMs) rank = idx + 1
            val libCount = max(acc.heardTrackKeys.size, libraryTracksByAlbumKey[acc.key]?.size ?: acc.heardTrackKeys.size)
            val abandoned = (acc.heardTrackKeys - acc.completedTrackKeys).size
            WrappedAlbumDeepStat(
                rank = rank,
                isTiedRank = (msFreq[acc.totalMs] ?: 0) > 1,
                albumName = acc.name,
                albumArtist = acc.artist,
                artworkPath = acc.art,
                totalMs = acc.totalMs,
                timeSharePercent = WrappedMetricsCalculator.safePercent(acc.totalMs.toDouble(), totalMsAll.toDouble()),
                attempts = acc.attempts,
                qualifiedPlays = acc.qualified,
                completedPlays = acc.completed,
                heardTracksCount = acc.heardTrackKeys.size,
                libraryTracksCount = libCount,
                exploredPercent = WrappedMetricsCalculator.safePercent(acc.heardTrackKeys.size.toDouble(), libCount.toDouble()),
                frontToBackRunCount = countFrontToBackRuns(acc, libCount),
                abandonedTracksCount = abandoned
            )
        }
    }

    private fun computeGenreUniverse(
        sessions: List<ListeningSessionEntity>,
        songsById: Map<Long, SongWithRelations>,
        genreColorMap: Map<String, Long>,
        timeZone: TimeZone
    ): WrappedGenreUniverse {
        val breakdown = GenreAnalyticsCalculator.computeBreakdown(sessions, songsById, genreColorMap)
        val deepStats = breakdown.mapIndexed { idx, g ->
            WrappedGenreDeepStat(
                rank = idx + 1,
                name = g.name,
                colorHex = g.colorHex,
                totalMs = g.totalMs,
                percentage = g.percentage,
                qualifiedPlays = g.playCount,
                uniqueSongs = g.uniqueSongCount,
                isUnclassified = g.isUnclassified
            )
        }
        val unclassified = breakdown.firstOrNull { it.isUnclassified }
        val classified = breakdown.filter { !it.isUnclassified && it.totalMs > 0L }
        val classifiedTotalMs = classified.sumOf { it.totalMs }.toDouble()
        val diversityScore = if (classified.size >= 2 && classifiedTotalMs > 0.0) {
            var entropy = 0.0
            classified.forEach { g ->
                val p = g.totalMs.toDouble() / classifiedTotalMs
                if (p > 0.0) entropy -= p * ln(p)
            }
            val normalized = (entropy / ln(classified.size.toDouble())).coerceIn(0.0, 1.0)
            (normalized * 100.0).toInt()
        } else 0

        val monthShort = arrayOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")
        val monthlyLeaders = sessions
            .groupBy { AnalyticsTimeUtils.resolvedYearMonthKey(it, timeZone) }
            .entries
            .sortedBy { it.key }
            .mapNotNull { (ym, grp) ->
                val leader = GenreAnalyticsCalculator.computeBreakdown(grp, songsById, genreColorMap)
                    .firstOrNull { !it.isUnclassified } ?: return@mapNotNull null
                val parts = ym.split("-")
                val mo = (parts.getOrNull(1)?.toIntOrNull() ?: 1).coerceIn(1, 12)
                val yr2 = parts.getOrNull(0)?.takeLast(2)?.padStart(2, '0') ?: "00"
                WrappedMonthGenreLeader(
                    monthKey = ym,
                    monthLabel = "${monthShort[mo - 1]} '$yr2",
                    genreName = leader.name,
                    colorHex = leader.colorHex,
                    sharePercent = leader.percentage,
                    totalMs = leader.totalMs
                )
            }

        return WrappedGenreUniverse(
            stats = deepStats,
            unclassifiedMs = unclassified?.totalMs ?: 0L,
            unclassifiedPercent = unclassified?.percentage ?: 0.0,
            diversityIndexScore = diversityScore,
            monthlyLeaders = monthlyLeaders
        )
    }

    private fun computeSkipDeepStats(
        sessions: List<ListeningSessionEntity>,
        songsById: Map<Long, SongWithRelations>,
        unskippableGems: List<WrappedSongDeepStat>
    ): WrappedSkipDeepStats {
        if (sessions.isEmpty()) return WrappedSkipDeepStats()
        var explicitSkips = 0
        var stops = 0
        var seekAways = 0
        var earlySkips = 0
        var skipPosSum = 0L
        var skipPosSamples = 0

        class SkipAcc(val songId: Long?, val title: String, val artist: String, val art: String?) {
            var explicitSkips = 0
            var stops = 0
            var seekAways = 0
            var completed = 0
            var attempts = 0
        }
        val perSong = HashMap<String, SkipAcc>()

        sessions.forEach { s ->
            val isExplicitSkip = s.endReason == ListeningSessionEntity.REASON_SKIPPED_NEXT ||
                s.endReason == ListeningSessionEntity.REASON_SKIPPED_PREVIOUS
            val isStop = s.endReason == ListeningSessionEntity.REASON_STOPPED ||
                s.endReason == ListeningSessionEntity.REASON_INTERRUPTED
            val isSeekAway = s.endReason == ListeningSessionEntity.REASON_SEEK_AWAY
            if (isExplicitSkip) {
                explicitSkips++
                if (s.actualListenedMs < EARLY_SKIP_MS) earlySkips++
                if (s.trackingSchemaVersion >= ListeningSessionEntity.TRACKING_VERSION_V9 && s.endPositionMs > 0L) {
                    skipPosSum += s.endPositionMs
                    skipPosSamples++
                }
            }
            if (isStop) stops++
            if (isSeekAway) seekAways++

            val song = s.songId?.let { songsById[it]?.song }
            val title = song?.title ?: s.songTitleSnapshot
            val artist = song?.artist ?: s.artistSnapshot
            val key = s.songId?.let { "id:$it" } ?: "t:${title.lowercase(Locale.US)}||${artist.lowercase(Locale.US)}"
            val acc = perSong.getOrPut(key) { SkipAcc(s.songId, title, artist, song?.artworkPath) }
            acc.attempts++
            if (isExplicitSkip) acc.explicitSkips++
            if (isStop) acc.stops++
            if (isSeekAway) acc.seekAways++
            if (s.completionStatus == ListeningSessionEntity.STATUS_COMPLETED) acc.completed++
        }

        val mapped = perSong.values.map { acc ->
            WrappedSongSkipDeepStat(
                songId = acc.songId,
                title = acc.title,
                artist = acc.artist,
                artworkPath = acc.art,
                explicitSkipCount = acc.explicitSkips,
                stopOrInterruptCount = acc.stops,
                seekAwayCount = acc.seekAways,
                completedCount = acc.completed,
                attemptsCount = acc.attempts,
                skipRatePercent = WrappedMetricsCalculator.safePercent(acc.explicitSkips.toDouble(), acc.attempts.toDouble()),
                completionRatePercent = WrappedMetricsCalculator.safePercent(acc.completed.toDouble(), acc.attempts.toDouble())
            )
        }

        val byCount = mapped
            .filter { it.explicitSkipCount > 0 }
            .sortedWith(
                compareByDescending<WrappedSongSkipDeepStat> { it.explicitSkipCount }
                    .thenByDescending { it.skipRatePercent }
                    .thenBy { it.title.lowercase(Locale.US) }
            )
            .take(15)

        val byRate = mapped
            .filter { it.attemptsCount >= MIN_RATE_ATTEMPTS && it.explicitSkipCount > 0 }
            .sortedWith(
                compareByDescending<WrappedSongSkipDeepStat> { it.skipRatePercent }
                    .thenByDescending { it.explicitSkipCount }
                    .thenBy { it.title.lowercase(Locale.US) }
            )
            .take(15)

        val rarelyFinished = mapped
            .filter { it.attemptsCount >= MIN_RATE_ATTEMPTS && it.completionRatePercent < 50.0 }
            .sortedWith(
                compareBy<WrappedSongSkipDeepStat> { it.completionRatePercent }
                    .thenByDescending { it.attemptsCount }
                    .thenBy { it.title.lowercase(Locale.US) }
            )
            .take(10)

        return WrappedSkipDeepStats(
            explicitSkipCount = explicitSkips,
            stopOrInterruptCount = stops,
            seekAwayCount = seekAways,
            earlySkipsUnder15sCount = earlySkips,
            avgSkipPositionMs = if (skipPosSamples > 0) skipPosSum / skipPosSamples else null,
            v9SkipPositionSampleCount = skipPosSamples,
            overallSkipRatePercent = WrappedMetricsCalculator.safePercent(explicitSkips.toDouble(), sessions.size.toDouble()),
            mostSkippedByCount = byCount,
            mostSkippedByRate = byRate,
            unskippableGems = unskippableGems,
            startedRarelyFinished = rarelyFinished
        )
    }

    private fun computeDiscoveryDeepStats(
        sessions: List<ListeningSessionEntity>,
        songsByTime: List<WrappedSongDeepStat>,
        allSongsWithRel: List<SongWithRelations>,
        songsById: Map<Long, SongWithRelations>,
        firstPlayBySongId: Map<Long, Long>,
        lastPlayBeforeBySongId: Map<Long, Long>,
        periodStartMs: Long,
        periodEndExclusiveMs: Long,
        timeZone: TimeZone
    ): WrappedDiscoveryDeepStats {
        val playedSongIds = sessions.mapNotNull { it.songId }.toSet()
        val firstPlayedIds = HashSet<Long>()
        sessions.forEach { s ->
            val sid = s.songId ?: return@forEach
            val firstMs = firstPlayBySongId[sid] ?: return@forEach
            if (firstMs >= periodStartMs && firstMs < periodEndExclusiveMs) {
                firstPlayedIds += sid
            }
        }
        val discoveredDeep = songsByTime.filter { it.songId != null && it.songId in firstPlayedIds }
        val firstPlayedTotalMs = discoveredDeep.sumOf { it.totalMs }

        val addedInPeriod = allSongsWithRel.filter { rel ->
            val da = rel.song.dateAdded
            da > 0L && da >= periodStartMs && da < periodEndExclusiveMs
        }
        val addedPlayedCount = addedInPeriod.count { it.song.id in playedSongIds }
        val addedUnplayed = addedInPeriod.filter { it.song.id !in playedSongIds }

        val comebacks = WrappedBehaviorAndReceiptsCalculator.computeDormantComebacks(
            sessions = sessions,
            lastPlayBeforeBySongId = lastPlayBeforeBySongId,
            songsById = songsById,
            timeZone = timeZone
        )

        return WrappedDiscoveryDeepStats(
            firstPlayedInPeriodCount = firstPlayedIds.size,
            firstPlayedTotalMs = firstPlayedTotalMs,
            addedToLibraryInPeriodCount = addedInPeriod.size,
            addedAndPlayedInPeriodCount = addedPlayedCount,
            addedUnplayedInPeriodCount = addedUnplayed.size,
            unplayedNewAdditionTitles = addedUnplayed.map { it.song.title }.take(10),
            discoveredSongs = discoveredDeep.take(15),
            dormantComebacks = comebacks
        )
    }
}
