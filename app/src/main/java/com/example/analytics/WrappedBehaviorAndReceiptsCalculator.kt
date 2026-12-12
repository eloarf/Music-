package com.example.analytics

import com.example.core.FormatUtils
import com.example.data.database.dao.SongWithRelations
import com.example.data.database.entity.ListeningSessionEntity
import com.example.data.database.entity.PlaybackBehaviorEventEntity
import java.util.Locale
import java.util.TimeZone
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

internal object WrappedBehaviorAndReceiptsCalculator {

    private const val CONTINUOUS_GAP_MS = 15L * 60_000L
    private const val MIN_COMEBACK_GAP_DAYS = 30

    fun computeTimeAndContext(
        sessions: List<ListeningSessionEntity>,
        clock: ListeningClockStats,
        songsById: Map<Long, SongWithRelations>,
        timeZone: TimeZone
    ): WrappedTimeAndContextStats {
        val totalMs = sessions.sumOf { it.actualListenedMs.coerceAtLeast(0L) }
        val morningMs = (5..11).sumOf { clock.hourlyMinutes.getOrElse(it) { 0L } } * 60_000L
        val afternoonMs = (12..16).sumOf { clock.hourlyMinutes.getOrElse(it) { 0L } } * 60_000L
        val eveningMs = (17..21).sumOf { clock.hourlyMinutes.getOrElse(it) { 0L } } * 60_000L
        val nightMs = listOf(22, 23, 0, 1, 2, 3, 4).sumOf { clock.hourlyMinutes.getOrElse(it) { 0L } } * 60_000L

        val weekdayMs = (0..4).sumOf { clock.weekdayMinutes.getOrElse(it) { 0L } } * 60_000L
        val weekendMs = (5..6).sumOf { clock.weekdayMinutes.getOrElse(it) { 0L } } * 60_000L

        val topSongByHour = Array(24) { HashMap<String, Pair<String, Long>>() }
        var backgroundMs = 0L
        var foregroundMs = 0L
        var screenOffCount = 0
        var screenOffMs = 0L
        var screenOffMeasuredTotalMs = 0L

        sessions.forEach { s ->
            val dur = s.actualListenedMs.coerceAtLeast(0L)
            if (s.isBackgroundPlayback) backgroundMs += dur else foregroundMs += dur
            if (s.hasScreenOffMeasurement) {
                screenOffCount++
                screenOffMs += s.screenOffListenedMs.coerceIn(0L, dur)
                screenOffMeasuredTotalMs += dur
            }
            val title = s.songId?.let { songsById[it]?.song?.title } ?: s.songTitleSnapshot
            val key = s.songId?.toString() ?: title.lowercase(Locale.US)
            AnalyticsTimeUtils.splitSessionAcrossLocalHours(s, timeZone).forEach { slice ->
                val map = topSongByHour[slice.hourOfDay]
                val prev = map[key]
                map[key] = title to ((prev?.second ?: 0L) + slice.durationMs)
            }
        }

        val topHours = (0..23)
            .map { h ->
                val ms = clock.hourlyMinutes.getOrElse(h) { 0L } * 60_000L
                val topTitle = topSongByHour[h].values.maxByOrNull { it.second }?.first
                WrappedHourSpotlight(
                    hourOfDay = h,
                    label = String.format(Locale.US, "%02d:00–%02d:59", h, h),
                    totalMs = ms,
                    sharePercent = WrappedMetricsCalculator.safePercent(ms.toDouble(), totalMs.toDouble()),
                    topSongTitle = topTitle
                )
            }
            .filter { it.totalMs > 0L }
            .sortedWith(compareByDescending<WrappedHourSpotlight> { it.totalMs }.thenBy { it.hourOfDay })
            .take(5)

        // Continuous listening sessions with 15m max inactivity gap
        val valid = sessions.filter { it.actualListenedMs > 0L }
            .sortedWith(compareBy<ListeningSessionEntity> { it.sessionStart }.thenBy { it.sessionEnd })
        val continuousRuns = ArrayList<WrappedContinuousSessionStat>()
        if (valid.isNotEmpty()) {
            var runStart = valid[0].sessionStart
            var runEnd = max(valid[0].sessionEnd, valid[0].sessionStart + valid[0].actualListenedMs)
            var runMs = valid[0].actualListenedMs
            var runTracks = 1
            val songKeys = HashSet<String>().apply {
                add(valid[0].songId?.toString() ?: valid[0].songTitleSnapshot.lowercase(Locale.US))
            }
            val songTotals = HashMap<String, Pair<String, Long>>().apply {
                val t = valid[0].songId?.let { songsById[it]?.song?.title } ?: valid[0].songTitleSnapshot
                put(t.lowercase(Locale.US), t to valid[0].actualListenedMs)
            }
            var firstDay = AnalyticsTimeUtils.resolvedLocalDayKey(valid[0], timeZone)

            fun flushRun() {
                val topTitle = songTotals.values.maxByOrNull { it.second }?.first
                continuousRuns += WrappedContinuousSessionStat(
                    startMs = runStart,
                    endMs = runEnd,
                    durationMs = runMs,
                    trackCount = runTracks,
                    uniqueSongsCount = songKeys.size,
                    localDayKey = firstDay,
                    topSongTitle = topTitle
                )
            }

            for (i in 1 until valid.size) {
                val cur = valid[i]
                val curEnd = max(cur.sessionEnd, cur.sessionStart + cur.actualListenedMs)
                if (cur.sessionStart - runEnd <= CONTINUOUS_GAP_MS) {
                    if (curEnd > runEnd) runEnd = curEnd
                    runMs += cur.actualListenedMs
                    runTracks++
                    val k = cur.songId?.toString() ?: cur.songTitleSnapshot.lowercase(Locale.US)
                    songKeys.add(k)
                    val title = cur.songId?.let { songsById[it]?.song?.title } ?: cur.songTitleSnapshot
                    val prev = songTotals[k]
                    songTotals[k] = title to ((prev?.second ?: 0L) + cur.actualListenedMs)
                } else {
                    flushRun()
                    runStart = cur.sessionStart
                    runEnd = curEnd
                    runMs = cur.actualListenedMs
                    runTracks = 1
                    songKeys.clear()
                    songTotals.clear()
                    val k = cur.songId?.toString() ?: cur.songTitleSnapshot.lowercase(Locale.US)
                    songKeys.add(k)
                    val title = cur.songId?.let { songsById[it]?.song?.title } ?: cur.songTitleSnapshot
                    songTotals[k] = title to cur.actualListenedMs
                    firstDay = AnalyticsTimeUtils.resolvedLocalDayKey(cur, timeZone)
                }
            }
            flushRun()
        }

        val longestRun = continuousRuns.maxWithOrNull(
            compareBy<WrappedContinuousSessionStat> { it.durationMs }.thenBy { it.trackCount }
        )
        val highestTrackRun = continuousRuns.maxWithOrNull(
            compareBy<WrappedContinuousSessionStat> { it.trackCount }.thenBy { it.durationMs }
        )
        val avgContinuousMs = if (continuousRuns.isNotEmpty()) {
            continuousRuns.sumOf { it.durationMs } / continuousRuns.size
        } else 0L

        return WrappedTimeAndContextStats(
            morningMs = morningMs,
            afternoonMs = afternoonMs,
            eveningMs = eveningMs,
            nightMs = nightMs,
            weekdayMs = weekdayMs,
            weekendMs = weekendMs,
            topHours = topHours,
            continuousSessionsCount = continuousRuns.size,
            avgContinuousSessionMs = avgContinuousMs,
            longestContinuousSession = longestRun,
            highestTrackCountSession = highestTrackRun,
            backgroundMs = backgroundMs,
            foregroundMs = foregroundMs,
            backgroundPercent = WrappedMetricsCalculator.safePercent(backgroundMs.toDouble(), totalMs.toDouble()),
            screenOffMeasuredSessionsCount = screenOffCount,
            screenOffListenedMs = screenOffMs,
            screenOffMeasuredTotalMs = screenOffMeasuredTotalMs,
            screenOffSharePercent = if (screenOffCount > 0 && screenOffMeasuredTotalMs > 0L) {
                WrappedMetricsCalculator.safePercent(screenOffMs.toDouble(), screenOffMeasuredTotalMs.toDouble())
            } else null
        )
    }

    fun computeBehaviorAndModes(
        sessions: List<ListeningSessionEntity>,
        events: List<PlaybackBehaviorEventEntity>
    ): WrappedBehaviorAndModesStats {
        val totalMs = sessions.sumOf { it.actualListenedMs.coerceAtLeast(0L) }
        val v9Sessions = sessions.filter { it.trackingSchemaVersion >= ListeningSessionEntity.TRACKING_VERSION_V9 }
        val v9Count = v9Sessions.size

        val shuffleOnCount = v9Sessions.count { it.shuffleEnabledUsed }
        val repeatOff = v9Sessions.count { it.repeatModeUsed == ListeningSessionEntity.REPEAT_OFF }
        val repeatAll = v9Sessions.count { it.repeatModeUsed == ListeningSessionEntity.REPEAT_ALL }
        val repeatOne = v9Sessions.count { it.repeatModeUsed == ListeningSessionEntity.REPEAT_ONE }

        val nonDefaultSpeed = v9Sessions.count { abs(it.playbackSpeedUsed - 1.0f) >= 0.05f }
        val speedBuckets = v9Sessions
            .groupBy { ((it.playbackSpeedUsed * 100f).roundToInt() / 100f).coerceIn(0.5f, 3.0f) }
            .entries
            .map { (spd, grp) ->
                val label = if (abs(spd - 1.0f) < 0.02f) "1.0x" else String.format(Locale.US, "%.2gx", spd)
                WrappedSpeedUsageStat(
                    speedLabel = label,
                    speedValue = spd,
                    sessionCount = grp.size,
                    sharePercent = WrappedMetricsCalculator.safePercent(grp.size.toDouble(), v9Count.toDouble())
                )
            }
            .sortedByDescending { it.sessionCount }

        val forwardSeeks = sessions.sumOf { it.forwardSeekCount }
        val backwardSeeks = sessions.sumOf { it.backwardSeekCount }
        val forwardDist = sessions.sumOf { it.forwardSeekDistanceMs }
        val backwardDist = sessions.sumOf { it.backwardSeekDistanceMs }
        val resumes = sessions.sumOf { it.resumeCount }
        val replays = sessions.sumOf { it.replayCount }

        val topSources = sessions
            .groupBy {
                it.sourceType.ifBlank { ListeningSessionEntity.inferSourceType(it.playbackSource) }
            }
            .entries
            .map { (src, grp) ->
                val ms = grp.sumOf { s -> s.actualListenedMs.coerceAtLeast(0L) }
                WrappedSourceStat(
                    sourceType = src,
                    displayName = formatSourceDisplayName(src),
                    totalMs = ms,
                    sharePercent = WrappedMetricsCalculator.safePercent(ms.toDouble(), totalMs.toDouble()),
                    sessionCount = grp.size
                )
            }
            .sortedByDescending { it.totalMs }
            .take(6)

        return WrappedBehaviorAndModesStats(
            v9MeasuredSessionsCount = v9Count,
            totalSessionsCount = sessions.size,
            shuffleOnSessions = shuffleOnCount,
            shuffleOnPercent = if (v9Count > 0) {
                WrappedMetricsCalculator.safePercent(shuffleOnCount.toDouble(), v9Count.toDouble())
            } else null,
            repeatOffCount = repeatOff,
            repeatAllCount = repeatAll,
            repeatOneCount = repeatOne,
            nonDefaultSpeedSessions = nonDefaultSpeed,
            speedBuckets = speedBuckets,
            totalForwardSeekCount = forwardSeeks,
            totalBackwardSeekCount = backwardSeeks,
            totalForwardSeekDistanceMs = forwardDist,
            totalBackwardSeekDistanceMs = backwardDist,
            totalResumeCount = resumes,
            totalReplayCount = replays,
            topSources = topSources,
            addToQueueEventsCount = events.count { it.eventType == PlaybackBehaviorEventEntity.EVENT_ADD_TO_QUEUE },
            playNextEventsCount = events.count { it.eventType == PlaybackBehaviorEventEntity.EVENT_PLAY_NEXT },
            shuffleToggleEventsCount = events.count { it.eventType == PlaybackBehaviorEventEntity.EVENT_SHUFFLE_TOGGLE },
            repeatCycleEventsCount = events.count { it.eventType == PlaybackBehaviorEventEntity.EVENT_REPEAT_CYCLE }
        )
    }

    fun computeDormantComebacks(
        sessions: List<ListeningSessionEntity>,
        lastPlayBeforeBySongId: Map<Long, Long>,
        songsById: Map<Long, SongWithRelations>,
        timeZone: TimeZone
    ): List<WrappedDormantComebackStat> {
        if (sessions.isEmpty()) return emptyList()
        val bySong = sessions.filter { it.songId != null && AnalyticsTimeUtils.resolvedIsQualifiedPlay(it) }
            .groupBy { it.songId!! }
        val comebacks = ArrayList<WrappedDormantComebackStat>()

        bySong.forEach { (songId, grp) ->
            val sorted = grp.sortedBy { it.sessionStart }
            val song = songsById[songId]?.song
            val title = song?.title ?: sorted.first().songTitleSnapshot
            val artist = song?.artist ?: sorted.first().artistSnapshot
            val art = song?.artworkPath

            var bestGapDays = 0
            var prevDayKey = ""
            var returnDayKey = ""
            var returnIdx = 0

            val prePeriodLastMs = lastPlayBeforeBySongId[songId]
            if (prePeriodLastMs != null) {
                val preKey = AnalyticsTimeUtils.formatLocalDayKey(
                    prePeriodLastMs,
                    AnalyticsTimeUtils.utcOffsetMinutesFor(prePeriodLastMs, timeZone)
                )
                val curKey = AnalyticsTimeUtils.resolvedLocalDayKey(sorted[0], timeZone)
                val e1 = AnalyticsTimeUtils.parseEpochDay(preKey)
                val e2 = AnalyticsTimeUtils.parseEpochDay(curKey)
                if (e1 != null && e2 != null) {
                    val gap = (e2 - e1).toInt()
                    if (gap >= MIN_COMEBACK_GAP_DAYS) {
                        bestGapDays = gap
                        prevDayKey = preKey
                        returnDayKey = curKey
                        returnIdx = 0
                    }
                }
            }

            for (i in 1 until sorted.size) {
                val k1 = AnalyticsTimeUtils.resolvedLocalDayKey(sorted[i - 1], timeZone)
                val k2 = AnalyticsTimeUtils.resolvedLocalDayKey(sorted[i], timeZone)
                val e1 = AnalyticsTimeUtils.parseEpochDay(k1)
                val e2 = AnalyticsTimeUtils.parseEpochDay(k2)
                if (e1 != null && e2 != null) {
                    val gap = (e2 - e1).toInt()
                    if (gap >= MIN_COMEBACK_GAP_DAYS && gap > bestGapDays) {
                        bestGapDays = gap
                        prevDayKey = k1
                        returnDayKey = k2
                        returnIdx = i
                    }
                }
            }

            if (bestGapDays >= MIN_COMEBACK_GAP_DAYS) {
                comebacks += WrappedDormantComebackStat(
                    songId = songId,
                    title = title,
                    artist = artist,
                    artworkPath = art,
                    gapDays = bestGapDays,
                    previousPlayDayKey = prevDayKey,
                    returnPlayDayKey = returnDayKey,
                    playsAfterComeback = sorted.size - returnIdx
                )
            }
        }

        return comebacks
            .sortedWith(
                compareByDescending<WrappedDormantComebackStat> { it.gapDays }
                    .thenByDescending { it.playsAfterComeback }
                    .thenBy { it.title.lowercase(Locale.US) }
            )
            .take(15)
    }

    fun buildReceipts(
        overview: WrappedOverviewTotals,
        songsByTime: List<WrappedSongDeepStat>,
        songsByPlays: List<WrappedSongDeepStat>,
        artistUniverse: WrappedArtistUniverse,
        topAlbums: List<WrappedAlbumDeepStat>,
        skipDeepStats: WrappedSkipDeepStats,
        timeStats: WrappedTimeAndContextStats,
        behaviorStats: WrappedBehaviorAndModesStats,
        discoveryStats: WrappedDiscoveryDeepStats,
        biggestDay: BiggestListeningDayStat?,
        obsession: ObsessionStat?
    ): List<WrappedDiscoveryReceipt> {
        val receipts = ArrayList<WrappedDiscoveryReceipt>()

        if (overview.totalListenedMs > 0L) {
            receipts += WrappedDiscoveryReceipt(
                id = "total_time",
                category = "VOLUME",
                title = "Total Time Inside Music",
                headlineMetric = "${overview.hoursPart}h ${overview.minutesPart}m",
                detail = "${overview.hoursPart}h ${overview.minutesPart}m ${overview.secondsPart}s (${String.format(Locale.US, "%.1f", overview.equivalentDays)} continuous days) across ${overview.uniqueSongs} unique songs and ${overview.activeDays} active days."
            )
        }

        val topSong = songsByTime.firstOrNull()
        if (topSong != null) {
            receipts += WrappedDiscoveryReceipt(
                id = "top_song_share",
                category = "OBSESSION",
                title = "#1 Track Share",
                headlineMetric = "${String.format(Locale.US, "%.1f", topSong.timeSharePercent)}%",
                detail = "\"${topSong.title}\" by ${topSong.artist} accounted for ${String.format(Locale.US, "%.1f", topSong.timeSharePercent)}% of your listening time (${topSong.qualifiedPlays} qualified plays).",
                targetSongId = topSong.songId,
                targetArtist = topSong.artist,
                targetAlbum = topSong.album
            )
        }

        val burstSong = songsByTime.maxByOrNull { it.maxPlaysSingleDay }
        if (burstSong != null && burstSong.maxPlaysSingleDay >= 3 && burstSong.maxPlaysDayKey != null) {
            receipts += WrappedDiscoveryReceipt(
                id = "single_day_loop",
                category = "LOOP",
                title = "Single-Day Repeat Peak",
                headlineMetric = "${burstSong.maxPlaysSingleDay}x in 1 day",
                detail = "You returned to \"${burstSong.title}\" ${burstSong.maxPlaysSingleDay} times on ${burstSong.maxPlaysDayKey}.",
                targetSongId = burstSong.songId,
                targetDayKey = burstSong.maxPlaysDayKey
            )
        }

        val topArtist = artistUniverse.topArtists.firstOrNull()
        if (topArtist != null) {
            val suffix = if (topArtist.collabSessionsCount > 0) " (includes ${topArtist.collabSessionsCount} collabs)" else ""
            receipts += WrappedDiscoveryReceipt(
                id = "top_artist_share",
                category = "ARTIST",
                title = "#1 Artist Footprint",
                headlineMetric = "${String.format(Locale.US, "%.1f", topArtist.timeSharePercent)}%",
                detail = "${topArtist.artistName} was part of ${String.format(Locale.US, "%.1f", topArtist.timeSharePercent)}% of your total listening time across ${topArtist.uniqueSongs} unique tracks$suffix.",
                targetArtist = topArtist.artistName
            )
        }

        artistUniverse.topCollabPair?.let { pair ->
            receipts += WrappedDiscoveryReceipt(
                id = "collab_pair",
                category = "COLLAB",
                title = "Favorite Duo",
                headlineMetric = "${pair.sessionCount} plays",
                detail = "${pair.primaryArtist} + ${pair.partnerArtist} teamed up across ${pair.trackCount} track(s) for ${FormatUtils.formatListeningTime(pair.totalMs)}.",
                targetArtist = pair.primaryArtist
            )
        }

        topAlbums.firstOrNull()?.let { album ->
            val ftbNote = if (album.frontToBackRunCount > 0) {
                " · ${album.frontToBackRunCount} front-to-back run(s)"
            } else ""
            receipts += WrappedDiscoveryReceipt(
                id = "top_album",
                category = "ALBUM",
                title = "Defining Album",
                headlineMetric = FormatUtils.formatListeningTime(album.totalMs),
                detail = "\"${album.albumName}\" by ${album.albumArtist} (${album.heardTracksCount}/${album.libraryTracksCount} library tracks explored$ftbNote).",
                targetAlbum = album.albumName,
                targetArtist = album.albumArtist
            )
        }

        skipDeepStats.mostSkippedByCount.firstOrNull()?.let { skipped ->
            receipts += WrappedDiscoveryReceipt(
                id = "most_skipped",
                category = "SKIPS",
                title = "Most Explicitly Skipped",
                headlineMetric = "${skipped.explicitSkipCount} skips",
                detail = "\"${skipped.title}\" was skipped ${skipped.explicitSkipCount} of ${skipped.attemptsCount} times (${String.format(Locale.US, "%.0f", skipped.skipRatePercent)}%).",
                targetSongId = skipped.songId
            )
        }

        skipDeepStats.unskippableGems.firstOrNull()?.let { gem ->
            receipts += WrappedDiscoveryReceipt(
                id = "unskippable",
                category = "LOYALTY",
                title = "Unskippable Favorite",
                headlineMetric = "${gem.completedPlays}/${gem.qualifiedPlays} finished",
                detail = "\"${gem.title}\" finished ${String.format(Locale.US, "%.0f", gem.avgCompletionPercent)}% on average across ${gem.qualifiedPlays} plays with ${gem.explicitSkips} explicit skips.",
                targetSongId = gem.songId
            )
        }

        timeStats.longestContinuousSession?.let { marathon ->
            if (marathon.durationMs >= 10 * 60_000L) {
                receipts += WrappedDiscoveryReceipt(
                    id = "longest_session",
                    category = "ENDURANCE",
                    title = "Longest Continuous Session",
                    headlineMetric = FormatUtils.formatListeningTime(marathon.durationMs),
                    detail = "Lasted ${FormatUtils.formatListeningTime(marathon.durationMs)} (${marathon.trackCount} tracks) on ${marathon.localDayKey}${marathon.topSongTitle?.let { " led by \"$it\"" }.orEmpty()}.",
                    targetDayKey = marathon.localDayKey
                )
            }
        }

        biggestDay?.let { day ->
            receipts += WrappedDiscoveryReceipt(
                id = "peak_day",
                category = "PEAK DAY",
                title = "Heaviest Calendar Day",
                headlineMetric = FormatUtils.formatListeningTime(day.totalMs),
                detail = "On ${day.localDayKey} you logged ${FormatUtils.formatListeningTime(day.totalMs)} across ${day.playCount} sessions.",
                targetDayKey = day.localDayKey
            )
        }

        timeStats.topHours.firstOrNull()?.let { hour ->
            receipts += WrappedDiscoveryReceipt(
                id = "peak_hour",
                category = "CLOCK",
                title = "Signature Listening Hour",
                headlineMetric = hour.label.substringBefore("–"),
                detail = "${String.format(Locale.US, "%.1f", hour.sharePercent)}% of your listening happened around ${hour.label}${hour.topSongTitle?.let { " (most often \"$it\")" }.orEmpty()}."
            )
        }

        discoveryStats.dormantComebacks.firstOrNull()?.let { cb ->
            receipts += WrappedDiscoveryReceipt(
                id = "comeback",
                category = "COMEBACK",
                title = "Biggest Dormant Return",
                headlineMetric = "${cb.gapDays}d gap",
                detail = "After ${cb.gapDays} quiet days since ${cb.previousPlayDayKey}, \"${cb.title}\" returned on ${cb.returnPlayDayKey} (${cb.playsAfterComeback}x since).",
                targetSongId = cb.songId,
                targetDayKey = cb.returnPlayDayKey
            )
        }

        if (behaviorStats.totalBackwardSeekCount + behaviorStats.totalForwardSeekCount > 0) {
            receipts += WrappedDiscoveryReceipt(
                id = "seeks",
                category = "HABITS",
                title = "Rewinds & Fast-Forwards",
                headlineMetric = "${behaviorStats.totalBackwardSeekCount}↶ / ${behaviorStats.totalForwardSeekCount}↷",
                detail = "${behaviorStats.totalBackwardSeekCount} rewinds (${FormatUtils.formatListeningTime(behaviorStats.totalBackwardSeekDistanceMs)}) and ${behaviorStats.totalForwardSeekCount} forward skips measured across recent playback."
            )
        }

        return receipts
    }

    private fun formatSourceDisplayName(src: String): String = when (src) {
        ListeningSessionEntity.SOURCE_LIBRARY -> "Library"
        ListeningSessionEntity.SOURCE_PLAYLIST -> "Playlists"
        ListeningSessionEntity.SOURCE_ALBUM -> "Albums"
        ListeningSessionEntity.SOURCE_ARTIST -> "Artists"
        ListeningSessionEntity.SOURCE_GENRE -> "Genres"
        ListeningSessionEntity.SOURCE_TAG -> "#Tags"
        ListeningSessionEntity.SOURCE_SEARCH -> "Search"
        ListeningSessionEntity.SOURCE_QUEUE -> "Queue"
        ListeningSessionEntity.SOURCE_FAVORITES -> "Favorites"
        ListeningSessionEntity.SOURCE_HOME_SHUFFLE -> "Home Shuffle"
        ListeningSessionEntity.SOURCE_HOME_CONTINUE -> "Continue Card"
        ListeningSessionEntity.SOURCE_HOME_RECENT -> "Home Recent"
        ListeningSessionEntity.SOURCE_HOME_REDISCOVER -> "Rediscover"
        ListeningSessionEntity.SOURCE_DISCOVERY -> "Discovery"
        ListeningSessionEntity.SOURCE_DUPLICATES -> "Duplicates"
        ListeningSessionEntity.SOURCE_SONG -> "Stats / Quick Play"
        else -> src.lowercase(Locale.US).replaceFirstChar { it.uppercase() }
    }
}
