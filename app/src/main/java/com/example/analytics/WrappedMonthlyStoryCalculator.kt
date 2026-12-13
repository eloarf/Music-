package com.example.analytics

import com.example.artists.ArtistCreditResolver
import com.example.artists.CanonicalArtistMapping
import com.example.core.FormatUtils
import com.example.data.database.dao.SongWithRelations
import com.example.data.database.entity.ListeningSessionEntity
import java.util.Locale
import java.util.TimeZone
import kotlin.math.abs

internal object WrappedMonthlyStoryCalculator {

    private val monthShort = arrayOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")
    private val monthFull = arrayOf(
        "January", "February", "March", "April", "May", "June",
        "July", "August", "September", "October", "November", "December"
    )
    private val weekdayFull = arrayOf("Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday", "Sunday")

    private const val REDISCOVERY_GAP_DAYS = 30L

    fun computeTimeline(
        period: WrappedPeriod,
        sessions: List<ListeningSessionEntity>,
        priorComparisonSessions: List<ListeningSessionEntity>,
        songsById: Map<Long, SongWithRelations>,
        genreColorMap: Map<String, Long>,
        genreIdMap: Map<String, Long>,
        aliasMap: Map<String, CanonicalArtistMapping>,
        protections: Set<String>,
        firstPlayBySongId: Map<Long, Long>,
        lastPlayBeforeBySongId: Map<Long, Long>,
        totalPeriodMs: Long,
        periodStartMs: Long,
        periodEndExclusiveMs: Long,
        nowMs: Long,
        timeZone: TimeZone
    ): WrappedMonthlyTimeline {
        val sessionsByMonth = sessions.groupBy { AnalyticsTimeUtils.resolvedYearMonthKey(it, timeZone) }
        val priorByMonth = priorComparisonSessions.groupBy { AnalyticsTimeUtils.resolvedYearMonthKey(it, timeZone) }

        val todayKey = AnalyticsTimeUtils.formatLocalDayKey(
            nowMs,
            AnalyticsTimeUtils.utcOffsetMinutesFor(nowMs, timeZone)
        )
        val todayYm = todayKey.take(7)
        val todayDom = todayKey.substring(8, 10).toIntOrNull() ?: 31

        val targetMonthKeys: List<String> = when (period) {
            is WrappedPeriod.Year -> (1..12).map { m -> String.format(Locale.US, "%04d-%02d", period.year, m) }
            is WrappedPeriod.CalendarMonth -> listOf(String.format(Locale.US, "%04d-%02d", period.year, period.month.coerceIn(1, 12)))
            else -> {
                val activeSorted = sessionsByMonth.keys.sorted()
                if (activeSorted.isEmpty()) {
                    emptyList()
                } else {
                    val firstYm = activeSorted.first()
                    val lastYm = activeSorted.last()
                    val firstIdx = yearMonthOrdinal(firstYm)
                    val lastIdx = yearMonthOrdinal(lastYm)
                    if (firstIdx != null && lastIdx != null && (lastIdx - firstIdx) in 0..13) {
                        (firstIdx..lastIdx).map { ordinalToYearMonth(it) }
                    } else {
                        activeSorted.takeLast(24)
                    }
                }
            }
        }

        if (targetMonthKeys.isEmpty()) {
            return WrappedMonthlyTimeline()
        }

        // Precompute rediscoveries per month across chronological qualified sessions
        val rediscoveredSongIdsByMonth = computeMonthlyRediscoveries(
            sessions = sessions,
            lastPlayBeforeBySongId = lastPlayBeforeBySongId,
            timeZone = timeZone
        )

        val windowStartDayKey = if (periodStartMs > 0L) {
            AnalyticsTimeUtils.formatLocalDayKey(periodStartMs, AnalyticsTimeUtils.utcOffsetMinutesFor(periodStartMs, timeZone))
        } else null
        val windowEndDayKey = if (periodEndExclusiveMs < Long.MAX_VALUE) {
            val inclusiveEnd = (periodEndExclusiveMs - 1L).coerceAtLeast(0L)
            AnalyticsTimeUtils.formatLocalDayKey(inclusiveEnd, AnalyticsTimeUtils.utcOffsetMinutesFor(inclusiveEnd, timeZone))
        } else null

        // Build stats without MoM delta first, plus preceding month baseline if needed
        val firstTargetYm = targetMonthKeys.first()
        val prevOfFirstYm = previousYearMonthKey(firstTargetYm)
        val priorBaselineStat = prevOfFirstYm?.let { pYm ->
            val pSessions = priorByMonth[pYm].orEmpty()
            if (pSessions.isEmpty()) null else {
                buildSingleMonthStat(
                    ym = pYm,
                    monthSessions = pSessions,
                    songsById = songsById,
                    genreColorMap = genreColorMap,
                    genreIdMap = genreIdMap,
                    aliasMap = aliasMap,
                    protections = protections,
                    firstPlayBySongId = firstPlayBySongId,
                    rediscoveredCount = 0,
                    totalPeriodMs = totalPeriodMs.coerceAtLeast(1L),
                    isYearPeriod = period is WrappedPeriod.Year,
                    todayYm = todayYm,
                    todayDom = todayDom,
                    windowStartDayKey = null,
                    windowEndDayKey = null,
                    period = period,
                    timeZone = timeZone
                )
            }
        }

        val rawStats = targetMonthKeys.map { ym ->
            val grp = sessionsByMonth[ym].orEmpty()
            buildSingleMonthStat(
                ym = ym,
                monthSessions = grp,
                songsById = songsById,
                genreColorMap = genreColorMap,
                genreIdMap = genreIdMap,
                aliasMap = aliasMap,
                protections = protections,
                firstPlayBySongId = firstPlayBySongId,
                rediscoveredCount = rediscoveredSongIdsByMonth[ym]?.size ?: 0,
                totalPeriodMs = totalPeriodMs,
                isYearPeriod = period is WrappedPeriod.Year,
                todayYm = todayYm,
                todayDom = todayDom,
                windowStartDayKey = windowStartDayKey,
                windowEndDayKey = windowEndDayKey,
                period = period,
                timeZone = timeZone
            )
        }

        val finalMonths = rawStats.mapIndexed { idx, cur ->
            val prevStat = if (idx > 0) {
                val prevCandidate = rawStats[idx - 1]
                if (previousYearMonthKey(cur.monthKey) == prevCandidate.monthKey) prevCandidate else null
            } else {
                priorBaselineStat
            }
            val delta = prevStat?.let { prev ->
                computeMonthDelta(cur = cur, prev = prev)
            }
            cur.copy(deltaFromPrevious = delta)
        }

        val activeMonths = finalMonths.filter { it.hasData }
        val peakMonth = activeMonths.maxWithOrNull(
            compareBy<WrappedMonthlyStoryStat> { it.totalMs }
                .thenBy { it.qualifiedPlays }
                .thenByDescending { it.monthKey }
        )
        val quietestMonth = if (activeMonths.size >= 2) {
            activeMonths.minWithOrNull(
                compareBy<WrappedMonthlyStoryStat> { it.totalMs }
                    .thenBy { it.qualifiedPlays }
                    .thenBy { it.monthKey }
            )
        } else null

        val biggestJump = finalMonths
            .mapNotNull { m ->
                val d = m.deltaFromPrevious ?: return@mapNotNull null
                if (!d.hasBaseline || d.listeningTimeDeltaMs <= 0L) return@mapNotNull null
                m to d
            }
            .maxByOrNull { it.second.listeningTimeDeltaMs }

        return WrappedMonthlyTimeline(
            months = finalMonths,
            peakListeningMonthKey = peakMonth?.monthKey,
            quietestActiveMonthKey = quietestMonth?.monthKey,
            totalDiscoveriesAcrossMonths = finalMonths.sumOf { it.newDiscoveriesCount },
            biggestJumpMonthKey = biggestJump?.first?.monthKey,
            biggestJumpHeadline = biggestJump?.let { (m, d) ->
                val pctStr = d.listeningTimeDeltaPercent?.let { " (+${String.format(Locale.US, "%.0f", it)}%)" } ?: ""
                "${m.monthLabel} surged by ${FormatUtils.formatListeningTime(d.listeningTimeDeltaMs)}$pctStr vs ${d.previousMonthLabel}"
            }
        )
    }

    private fun buildSingleMonthStat(
        ym: String,
        monthSessions: List<ListeningSessionEntity>,
        songsById: Map<Long, SongWithRelations>,
        genreColorMap: Map<String, Long>,
        genreIdMap: Map<String, Long>,
        aliasMap: Map<String, CanonicalArtistMapping>,
        protections: Set<String>,
        firstPlayBySongId: Map<Long, Long>,
        rediscoveredCount: Int,
        totalPeriodMs: Long,
        isYearPeriod: Boolean,
        todayYm: String,
        todayDom: Int,
        windowStartDayKey: String?,
        windowEndDayKey: String?,
        period: WrappedPeriod,
        timeZone: TimeZone
    ): WrappedMonthlyStoryStat {
        val parts = ym.split("-")
        val year = parts.getOrNull(0)?.toIntOrNull() ?: 2026
        val month = (parts.getOrNull(1)?.toIntOrNull() ?: 1).coerceIn(1, 12)
        val shortLabel = if (isYearPeriod) {
            monthShort[month - 1]
        } else {
            "${monthShort[month - 1]} '${(year % 100).toString().padStart(2, '0')}"
        }
        val fullLabel = "${monthFull[month - 1]} $year"
        val daysInMo = AnalyticsTimeUtils.daysInMonth(year, month)

        val monthStartKey = String.format(Locale.US, "%04d-%02d-01", year, month)
        val monthEndKey = String.format(Locale.US, "%04d-%02d-%02d", year, month, daysInMo)

        val (isIncomplete, disclosure) = resolveIncompleteDisclosure(
            ym = ym,
            fullLabel = fullLabel,
            daysInMonth = daysInMo,
            hasData = monthSessions.isNotEmpty(),
            todayYm = todayYm,
            todayDom = todayDom,
            monthStartKey = monthStartKey,
            monthEndKey = monthEndKey,
            windowStartDayKey = windowStartDayKey,
            windowEndDayKey = windowEndDayKey,
            period = period
        )

        if (monthSessions.isEmpty()) {
            val emptyDays = (1..daysInMo).map { dom ->
                val dk = String.format(Locale.US, "%04d-%02d-%02d", year, month, dom)
                val wd = AnalyticsTimeUtils.weekdayMon0ForKey(dk) ?: 0
                CalendarHeatmapDay(dk, 0L, wd)
            }
            return WrappedMonthlyStoryStat(
                monthNumber = month,
                year = year,
                monthKey = ym,
                monthLabel = shortLabel,
                fullMonthLabel = fullLabel,
                daysInMonth = daysInMo,
                dailyMinutes = emptyDays,
                hasData = false,
                isIncompleteMonth = isIncomplete,
                incompleteDisclosure = disclosure
            )
        }

        val monthMs = monthSessions.sumOf { it.actualListenedMs.coerceAtLeast(0L) }
        val totalMinutesAll = monthMs / 60_000L
        val hoursPart = totalMinutesAll / 60L
        val minsPart = totalMinutesAll % 60L

        val qualified = monthSessions.count { AnalyticsTimeUtils.resolvedIsQualifiedPlay(it) }
        val attempts = monthSessions.size
        val completed = monthSessions.count { it.completionStatus == ListeningSessionEntity.STATUS_COMPLETED }
        val explicitSkips = monthSessions.count {
            it.endReason == ListeningSessionEntity.REASON_SKIPPED_NEXT ||
                it.endReason == ListeningSessionEntity.REASON_SKIPPED_PREVIOUS
        }

        data class SongAcc(
            val songId: Long?,
            val title: String,
            val artist: String,
            val artworkPath: String?,
            var totalMs: Long = 0L,
            var plays: Int = 0
        )
        data class ArtistAcc(
            val name: String,
            var artworkPath: String? = null,
            var totalMs: Long = 0L
        )
        data class AlbumAcc(
            val name: String,
            val artist: String,
            var artworkPath: String? = null,
            var totalMs: Long = 0L
        )

        val songAccMap = HashMap<String, SongAcc>()
        val artistAccMap = HashMap<String, ArtistAcc>()
        val albumAccMap = HashMap<String, AlbumAcc>()
        val discoveredSongIds = HashSet<Long>()
        val activeDayKeys = HashSet<String>()
        val msByDayInMonth = HashMap<String, Long>()
        val hourMs = LongArray(24)
        val weekdayMs = LongArray(7)

        val (moStartMs, moEndMs) = AnalyticsTimeUtils.localMonthBoundsMillis(year, month, timeZone)

        monthSessions.forEach { s ->
            val listened = s.actualListenedMs.coerceAtLeast(0L)
            val song = s.songId?.let { songsById[it]?.song }
            val title = song?.title ?: s.songTitleSnapshot
            val artist = song?.artist ?: s.artistSnapshot
            val album = (song?.album ?: s.albumSnapshot).trim()
            val art = song?.artworkPath

            val sKey = s.songId?.let { "id:$it" } ?: "t:${title.lowercase(Locale.US)}||${artist.lowercase(Locale.US)}"
            val sAcc = songAccMap.getOrPut(sKey) { SongAcc(s.songId, title, artist, art) }
            sAcc.totalMs += listened
            sAcc.plays++

            val resolvedArtists = ArtistCreditResolver.resolveSessionArtists(s, songsById, aliasMap, protections)
            resolvedArtists.forEach { (normKey, displayName) ->
                val aAcc = artistAccMap.getOrPut(normKey) { ArtistAcc(displayName, art) }
                if (aAcc.artworkPath == null && art != null) aAcc.artworkPath = art
                aAcc.totalMs += listened
            }

            if (album.isNotBlank() && album != "Unknown Album") {
                val albKey = album.lowercase(Locale.US)
                val albArtist = song?.albumArtist?.takeIf { it.isNotBlank() } ?: artist.ifBlank { "Unknown Artist" }
                val albAcc = albumAccMap.getOrPut(albKey) { AlbumAcc(album, albArtist, art) }
                if (albAcc.artworkPath == null && art != null) albAcc.artworkPath = art
                albAcc.totalMs += listened
            }

            val sid = s.songId
            if (sid != null) {
                val firstEver = firstPlayBySongId[sid]
                if (firstEver != null && firstEver >= moStartMs && firstEver < moEndMs) {
                    discoveredSongIds += sid
                }
            }

            val slices = AnalyticsTimeUtils.splitSessionAcrossLocalHours(s, timeZone)
            if (slices.isEmpty()) {
                val dk = AnalyticsTimeUtils.resolvedLocalDayKey(s, timeZone)
                activeDayKeys += dk
                msByDayInMonth[dk] = (msByDayInMonth[dk] ?: 0L) + listened
                val hr = AnalyticsTimeUtils.localHourFor(s.sessionStart, AnalyticsTimeUtils.effectiveUtcOffsetMinutes(s, timeZone))
                val wd = AnalyticsTimeUtils.weekdayMon0For(s.sessionStart, AnalyticsTimeUtils.effectiveUtcOffsetMinutes(s, timeZone))
                hourMs[hr] += listened
                weekdayMs[wd] += listened
            } else {
                slices.forEach { sl ->
                    if (sl.localDayKey.startsWith(ym)) {
                        activeDayKeys += sl.localDayKey
                        msByDayInMonth[sl.localDayKey] = (msByDayInMonth[sl.localDayKey] ?: 0L) + sl.durationMs
                    }
                    hourMs[sl.hourOfDay] += sl.durationMs
                    weekdayMs[sl.weekdayMon0] += sl.durationMs
                }
            }
        }

        val topSong = songAccMap.values.maxWithOrNull(
            compareBy<SongAcc> { it.totalMs }
                .thenBy { it.plays }
                .thenByDescending { it.title.lowercase(Locale.US) }
        )
        val topArtist = artistAccMap.values.maxWithOrNull(
            compareBy<ArtistAcc> { it.totalMs }.thenByDescending { it.name.lowercase(Locale.US) }
        )
        val topAlbum = albumAccMap.values.maxWithOrNull(
            compareBy<AlbumAcc> { it.totalMs }.thenByDescending { it.name.lowercase(Locale.US) }
        )

        val rawGenreBreakdown = GenreAnalyticsCalculator.computeBreakdown(monthSessions, songsById, genreColorMap)
        val monthGenres = rawGenreBreakdown.take(5).mapIndexed { idx, g ->
            WrappedGenreDeepStat(
                rank = idx + 1,
                name = g.name,
                colorHex = g.colorHex,
                totalMs = g.totalMs,
                percentage = g.percentage,
                qualifiedPlays = g.playCount,
                uniqueSongs = g.uniqueSongCount,
                isUnclassified = g.isUnclassified,
                genreId = if (g.isUnclassified) null else genreIdMap[com.example.genres.GenreNormalizer.normalizeKey(g.name)]
            )
        }
        val topGenre = monthGenres.firstOrNull { !it.isUnclassified } ?: monthGenres.firstOrNull()

        val bestHour = hourMs.indices.filter { hourMs[it] > 0L }.maxByOrNull { hourMs[it] }
        val bestHourLabel = bestHour?.let { h -> String.format(Locale.US, "%02d:00–%02d:59", h, h) }
        val bestWeekday = weekdayMs.indices.filter { weekdayMs[it] > 0L }.maxByOrNull { weekdayMs[it] }
        val bestWeekdayLabel = bestWeekday?.let { weekdayFull.getOrNull(it) }

        val dailyDays = (1..daysInMo).map { dom ->
            val dk = String.format(Locale.US, "%04d-%02d-%02d", year, month, dom)
            val wd = AnalyticsTimeUtils.weekdayMon0ForKey(dk) ?: 0
            val mins = (msByDayInMonth[dk] ?: 0L) / 60_000L
            CalendarHeatmapDay(dk, mins, wd)
        }

        return WrappedMonthlyStoryStat(
            monthNumber = month,
            year = year,
            monthKey = ym,
            monthLabel = shortLabel,
            fullMonthLabel = fullLabel,
            totalMs = monthMs,
            hoursPart = hoursPart,
            minutesPart = minsPart,
            timeShareOfPeriodPercent = WrappedMetricsCalculator.safePercent(monthMs.toDouble(), totalPeriodMs.toDouble()),
            qualifiedPlays = qualified,
            attempts = attempts,
            completedPlays = completed,
            explicitSkips = explicitSkips,
            uniqueSongs = songAccMap.size,
            uniqueArtists = artistAccMap.size,
            uniqueAlbums = albumAccMap.size,
            topSongId = topSong?.songId,
            topSongTitle = topSong?.title,
            topSongArtist = topSong?.artist,
            topSongArtworkPath = topSong?.artworkPath,
            topSongTotalMs = topSong?.totalMs ?: 0L,
            topSongPlays = topSong?.plays ?: 0,
            topArtistName = topArtist?.name,
            topArtistArtworkPath = topArtist?.artworkPath,
            topArtistTotalMs = topArtist?.totalMs ?: 0L,
            topArtistSharePercent = WrappedMetricsCalculator.safePercent((topArtist?.totalMs ?: 0L).toDouble(), monthMs.toDouble()),
            topAlbumName = topAlbum?.name,
            topAlbumArtist = topAlbum?.artist,
            topAlbumArtworkPath = topAlbum?.artworkPath,
            topAlbumTotalMs = topAlbum?.totalMs ?: 0L,
            topGenreName = topGenre?.name,
            topGenreColorHex = topGenre?.colorHex,
            topGenreSharePercent = topGenre?.percentage ?: 0.0,
            skipRatePercent = WrappedMetricsCalculator.safePercent(explicitSkips.toDouble(), attempts.toDouble()),
            completionRatePercent = WrappedMetricsCalculator.safePercent(completed.toDouble(), attempts.toDouble()),
            avgSessionMs = if (attempts > 0) monthMs / attempts else 0L,
            mostActiveHour = bestHour,
            mostActiveHourLabel = bestHourLabel,
            mostActiveWeekdayIndex = bestWeekday,
            mostActiveWeekdayLabel = bestWeekdayLabel,
            newDiscoveriesCount = discoveredSongIds.size,
            rediscoveredSongsCount = rediscoveredCount,
            activeDays = activeDayKeys.size,
            daysInMonth = daysInMo,
            genreBreakdown = monthGenres,
            hourlyMinutes = hourMs.map { it / 60_000L },
            dailyMinutes = dailyDays,
            hasData = true,
            isIncompleteMonth = isIncomplete,
            incompleteDisclosure = disclosure
        )
    }

    private fun computeMonthDelta(
        cur: WrappedMonthlyStoryStat,
        prev: WrappedMonthlyStoryStat
    ): WrappedMonthToMonthDelta {
        val hasBaseline = prev.hasData && prev.totalMs > 0L
        val timeDeltaMs = cur.totalMs - prev.totalMs
        val timeDeltaPct = rawPercentDelta(cur.totalMs.toDouble(), prev.totalMs.toDouble())
        val playsDelta = cur.qualifiedPlays - prev.qualifiedPlays
        val playsDeltaPct = rawPercentDelta(cur.qualifiedPlays.toDouble(), prev.qualifiedPlays.toDouble())
        val songsDelta = cur.uniqueSongs - prev.uniqueSongs
        val songsDeltaPct = rawPercentDelta(cur.uniqueSongs.toDouble(), prev.uniqueSongs.toDouble())
        val artistsDelta = cur.uniqueArtists - prev.uniqueArtists
        val artistsDeltaPct = rawPercentDelta(cur.uniqueArtists.toDouble(), prev.uniqueArtists.toDouble())
        val skipShift = cur.skipRatePercent - prev.skipRatePercent

        val topGenreChanged = cur.topGenreName != null && prev.topGenreName != null &&
            !cur.topGenreName.equals(prev.topGenreName, ignoreCase = true)
        val topArtistChanged = cur.topArtistName != null && prev.topArtistName != null &&
            !cur.topArtistName.equals(prev.topArtistName, ignoreCase = true)
        val topSongChanged = cur.topSongTitle != null && prev.topSongTitle != null &&
            !cur.topSongTitle.equals(prev.topSongTitle, ignoreCase = true)

        val headline = buildString {
            if (!hasBaseline) {
                append(if (cur.hasData) "First active month after ${prev.monthLabel}" else "No listening in either month")
            } else {
                if (timeDeltaPct != null) {
                    val sign = if (timeDeltaPct >= 0.0) "+" else ""
                    append("${sign}${String.format(Locale.US, "%.0f", timeDeltaPct)}% time vs ${prev.monthLabel}")
                }
                if (topArtistChanged) {
                    if (isNotEmpty()) append(" · ")
                    append("Artist: ${prev.topArtistName} → ${cur.topArtistName}")
                } else if (cur.topArtistName != null && cur.topArtistName.equals(prev.topArtistName, ignoreCase = true)) {
                    if (isNotEmpty()) append(" · ")
                    append("${cur.topArtistName} held #1")
                }
                if (topGenreChanged) {
                    if (isNotEmpty()) append(" · ")
                    append("Genre: ${prev.topGenreName} → ${cur.topGenreName}")
                }
            }
        }

        val note = when {
            !prev.hasData && cur.hasData ->
                "${prev.monthLabel} had no recorded listening, so percentage changes are omitted."
            prev.isIncompleteMonth || cur.isIncompleteMonth ->
                "Includes partial/in-progress month data; raw totals may reflect fewer days."
            else -> null
        }

        return WrappedMonthToMonthDelta(
            previousMonthKey = prev.monthKey,
            previousMonthLabel = prev.monthLabel,
            hasBaseline = hasBaseline,
            listeningTimeDeltaMs = timeDeltaMs,
            listeningTimeDeltaPercent = timeDeltaPct,
            playsDelta = playsDelta,
            playsDeltaPercent = playsDeltaPct,
            uniqueSongsDelta = songsDelta,
            uniqueSongsDeltaPercent = songsDeltaPct,
            artistDiversityDelta = artistsDelta,
            artistDiversityDeltaPercent = artistsDeltaPct,
            skipRateShiftPctPoints = skipShift,
            topGenreChanged = topGenreChanged,
            previousTopGenre = prev.topGenreName,
            currentTopGenre = cur.topGenreName,
            topArtistChanged = topArtistChanged,
            previousTopArtist = prev.topArtistName,
            currentTopArtist = cur.topArtistName,
            topSongChanged = topSongChanged,
            previousTopSong = prev.topSongTitle,
            currentTopSong = cur.topSongTitle,
            summaryHeadline = headline,
            disclosureNote = note
        )
    }

    private fun computeMonthlyRediscoveries(
        sessions: List<ListeningSessionEntity>,
        lastPlayBeforeBySongId: Map<Long, Long>,
        timeZone: TimeZone
    ): Map<String, MutableSet<Long>> {
        val result = HashMap<String, MutableSet<Long>>()
        val qualifiedBySong = sessions
            .filter { it.songId != null && AnalyticsTimeUtils.resolvedIsQualifiedPlay(it) }
            .groupBy { it.songId!! }

        qualifiedBySong.forEach { (songId, grp) ->
            val ordered = grp.sortedBy { it.sessionStart }
            var prevEpochDay: Long? = lastPlayBeforeBySongId[songId]?.let { preMs ->
                val preDay = AnalyticsTimeUtils.formatLocalDayKey(preMs, AnalyticsTimeUtils.utcOffsetMinutesFor(preMs, timeZone))
                AnalyticsTimeUtils.parseEpochDay(preDay)
            }
            ordered.forEach { s ->
                val curDay = AnalyticsTimeUtils.resolvedLocalDayKey(s, timeZone)
                val curEpoch = AnalyticsTimeUtils.parseEpochDay(curDay) ?: return@forEach
                if (prevEpochDay != null && (curEpoch - prevEpochDay) >= REDISCOVERY_GAP_DAYS) {
                    val ym = curDay.take(7)
                    result.getOrPut(ym) { HashSet() }.add(songId)
                }
                prevEpochDay = curEpoch
            }
        }
        return result
    }

    private fun resolveIncompleteDisclosure(
        ym: String,
        fullLabel: String,
        daysInMonth: Int,
        hasData: Boolean,
        todayYm: String,
        todayDom: Int,
        monthStartKey: String,
        monthEndKey: String,
        windowStartDayKey: String?,
        windowEndDayKey: String?,
        period: WrappedPeriod
    ): Pair<Boolean, String?> {
        if (ym > todayYm) {
            return true to "Future month — not yet recorded."
        }
        if (ym == todayYm && todayDom < daysInMonth) {
            return true to "Month in progress ($todayDom of $daysInMonth days elapsed)."
        }
        val clippedByWindow = (period is WrappedPeriod.Last7Days ||
            period is WrappedPeriod.Last30Days ||
            period is WrappedPeriod.Last90Days ||
            period is WrappedPeriod.CustomRange) &&
            ((windowStartDayKey != null && windowStartDayKey > monthStartKey) ||
                (windowEndDayKey != null && windowEndDayKey < monthEndKey))
        if (clippedByWindow) {
            return true to "Partial month based on ${period.label} date bounds."
        }
        if (!hasData) {
            return true to "No listening activity logged in $fullLabel."
        }
        return false to null
    }

    private fun rawPercentDelta(current: Double, previous: Double): Double? {
        if (previous <= 0.0 || !current.isFinite() || !previous.isFinite()) return null
        val pct = ((current - previous) / previous) * 100.0
        return if (pct.isFinite() && abs(pct) < 100_000.0) pct else null
    }

    private fun yearMonthOrdinal(ym: String): Int? {
        val parts = ym.split("-")
        val y = parts.getOrNull(0)?.toIntOrNull() ?: return null
        val m = parts.getOrNull(1)?.toIntOrNull()?.takeIf { it in 1..12 } ?: return null
        return y * 12 + (m - 1)
    }

    private fun ordinalToYearMonth(ord: Int): String {
        val y = ord / 12
        val m = (ord % 12) + 1
        return String.format(Locale.US, "%04d-%02d", y, m)
    }

    private fun previousYearMonthKey(ym: String): String? {
        val ord = yearMonthOrdinal(ym) ?: return null
        if (ord <= 0) return null
        return ordinalToYearMonth(ord - 1)
    }
}
