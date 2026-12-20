package com.example.analytics

import com.example.artists.CanonicalArtistMapping
import com.example.data.database.dao.SongWithRelations
import com.example.data.database.entity.ListeningSessionEntity
import com.example.data.database.entity.PlaybackBehaviorEventEntity
import java.util.Locale
import java.util.TimeZone
import kotlin.math.max

internal object WrappedExtendedCalculator {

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
        genreIdMap: Map<String, Long> = emptyMap(),
        aliasMap: Map<String, CanonicalArtistMapping>,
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

        // Deep Song Stats (full list before slicing to top 25)
        val songRankings = WrappedEntityAnalyticsCalculator.computeDeepSongRankings(
            sessions = sessions,
            totalMsAll = totalMs,
            totalQualifiedPlaysAll = qualifiedPlays,
            totalAttemptsAll = totalAttempts,
            totalActiveDaysAll = activeDayKeys.size,
            songsById = songsById,
            timeZone = timeZone
        )
        val songsByTime = songRankings.byTime
        val songsByPlays = songRankings.byPlays
        val unskippableGems = songRankings.unskippableGems

        // Artist Universe
        val artistResult = WrappedEntityAnalyticsCalculator.computeArtistUniverse(
            sessions = sessions,
            totalMsAll = totalMs,
            totalQualifiedPlaysAll = qualifiedPlays,
            totalAttemptsAll = totalAttempts,
            songsById = songsById,
            aliasMap = aliasMap,
            protections = protections,
            timeZone = timeZone
        )
        val artistUniverse = artistResult.universe

        // Deep Albums (time + plays sorted)
        val (albumsByTime, albumsByPlays) = WrappedEntityAnalyticsCalculator.computeAlbumDeepStats(
            sessions = sessions,
            totalMsAll = totalMs,
            totalQualifiedPlaysAll = qualifiedPlays,
            allSongsWithRel = allSongsWithRel,
            songsById = songsById,
            timeZone = timeZone
        )

        // Genre Universe
        val genreUniverse = WrappedEntityAnalyticsCalculator.computeGenreUniverse(
            sessions = sessions,
            totalQualifiedPlaysAll = qualifiedPlays,
            songsById = songsById,
            genreColorMap = genreColorMap,
            genreIdMap = genreIdMap,
            aliasMap = aliasMap,
            protections = protections,
            timeZone = timeZone
        )

        // Top-Ranking Summaries (computed on full rankings before take())
        val topRankingSummaries = WrappedEntityAnalyticsCalculator.computeTopRankingSummaries(
            totalMsAll = totalMs,
            songsByTime = songsByTime,
            songsByPlays = songsByPlays,
            artistResult = artistResult,
            albumsByTime = albumsByTime,
            genreUniverse = genreUniverse
        )

        // 1B: Monthly Storytelling & Visual Timeline
        val monthlyTimeline = WrappedMonthlyStoryCalculator.computeTimeline(
            period = period,
            sessions = sessions,
            priorComparisonSessions = priorComparisonSessions,
            songsById = songsById,
            genreColorMap = genreColorMap,
            genreIdMap = genreIdMap,
            aliasMap = aliasMap,
            protections = protections,
            firstPlayBySongId = firstPlayBySongId,
            lastPlayBeforeBySongId = lastPlayBeforeBySongId,
            totalPeriodMs = totalMs,
            periodStartMs = periodStartMs,
            periodEndExclusiveMs = periodEndExclusiveMs,
            nowMs = nowMs,
            timeZone = timeZone
        )

        val uniqueAlbums = sessions.mapNotNull { s ->
            val alb = s.songId?.let { songsById[it]?.song?.album } ?: s.albumSnapshot
            alb.takeIf { it.isNotBlank() && it != "Unknown Album" }?.lowercase(Locale.US)
        }.toSet().size

        val totalSecondsAll = totalMs / 1000L
        val totalMinutesAll = totalMs / 60_000L
        val hoursTotal = totalSecondsAll / 3600L
        val daysTotal = hoursTotal / 24L
        val hoursAfterDays = hoursTotal % 24L
        val v9Count = sessions.count { it.trackingSchemaVersion >= ListeningSessionEntity.TRACKING_VERSION_V9 }
        val legacyCount = (totalAttempts - v9Count).coerceAtLeast(0)
        val legacyDisclosure = if (legacyCount > 0) {
            "$legacyCount of $totalAttempts earlier session(s) predate v9 mode telemetry; durations & completion stay exact while mode/seek stats summarize the $v9Count v9 session(s)."
        } else {
            null
        }

        val overview = WrappedOverviewTotals(
            totalListenedMs = totalMs,
            totalMinutes = totalMinutesAll,
            equivalentDays = totalMs.toDouble() / 86_400_000.0,
            daysPart = daysTotal,
            hoursAfterDaysPart = hoursAfterDays,
            hoursPart = hoursTotal,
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
            uniqueArtists = artistUniverse.totalUniqueArtistsCount,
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
            legacyDisclosure = legacyDisclosure,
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
            topAlbums = albumsByTime,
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
            songsByCompleted = songRankings.byCompleted.take(25),
            songsBySkipped = songRankings.bySkipped.take(25),
            artistUniverse = artistUniverse,
            topAlbums = albumsByTime.take(15),
            albumsByPlays = albumsByPlays.take(15),
            genreUniverse = genreUniverse,
            skipDeepStats = skipDeepStats,
            timeAndContext = timeAndContext,
            behaviorAndModes = behaviorAndModes,
            comparisons = comparisons,
            discoveryDeepStats = discoveryDeepStats,
            receipts = receipts,
            topRankingSummaries = topRankingSummaries,
            monthlyTimeline = monthlyTimeline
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
