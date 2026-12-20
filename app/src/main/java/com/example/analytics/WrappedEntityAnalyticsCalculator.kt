package com.example.analytics

import com.example.artists.ArtistCreditResolver
import com.example.artists.CanonicalArtistMapping
import com.example.data.database.dao.SongWithRelations
import com.example.data.database.entity.ListeningSessionEntity
import com.example.genres.GenreNormalizer
import java.util.Locale
import java.util.TimeZone
import kotlin.math.ceil
import kotlin.math.ln
import kotlin.math.max

internal object WrappedEntityAnalyticsCalculator {

    private const val FRONT_TO_BACK_GAP_MS = 15L * 60_000L
    private const val MIN_RATE_ATTEMPTS = 3
    private val monthShort = arrayOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")

    data class ArtistComputeResult(
        val universe: WrappedArtistUniverse,
        val fullSortedByTime: List<WrappedArtistDeepStat>,
        val top5UnionMs: Long,
        val top10UnionMs: Long
    )

    data class SongDeepRankingSet(
        val byTime: List<WrappedSongDeepStat>,
        val byPlays: List<WrappedSongDeepStat>,
        val byCompleted: List<WrappedSongDeepStat>,
        val bySkipped: List<WrappedSongDeepStat>,
        val unskippableGems: List<WrappedSongDeepStat>
    )

    fun computeDeepSongs(
        sessions: List<ListeningSessionEntity>,
        totalMsAll: Long,
        totalQualifiedPlaysAll: Int,
        totalAttemptsAll: Int,
        totalActiveDaysAll: Int,
        songsById: Map<Long, SongWithRelations>,
        timeZone: TimeZone
    ): Triple<List<WrappedSongDeepStat>, List<WrappedSongDeepStat>, List<WrappedSongDeepStat>> {
        val ranking = computeDeepSongRankings(
            sessions = sessions,
            totalMsAll = totalMsAll,
            totalQualifiedPlaysAll = totalQualifiedPlaysAll,
            totalAttemptsAll = totalAttemptsAll,
            totalActiveDaysAll = totalActiveDaysAll,
            songsById = songsById,
            timeZone = timeZone
        )
        return Triple(ranking.byTime, ranking.byPlays, ranking.unskippableGems)
    }

    fun computeDeepSongRankings(
        sessions: List<ListeningSessionEntity>,
        totalMsAll: Long,
        totalQualifiedPlaysAll: Int,
        totalAttemptsAll: Int,
        totalActiveDaysAll: Int,
        songsById: Map<Long, SongWithRelations>,
        timeZone: TimeZone
    ): SongDeepRankingSet {
        class BucketAcc(var totalMs: Long = 0L, var attempts: Int = 0, var qualified: Int = 0)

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
            val dayBuckets = HashMap<String, BucketAcc>()
            val monthBuckets = HashMap<String, BucketAcc>()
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
            val ym = dayKey.take(7)
            acc.playsByDay[dayKey] = (acc.playsByDay[dayKey] ?: 0) + 1
            val dBucket = acc.dayBuckets.getOrPut(dayKey) { BucketAcc() }
            dBucket.totalMs += listened
            dBucket.attempts++
            if (isQual) dBucket.qualified++

            val mBucket = acc.monthBuckets.getOrPut(ym) { BucketAcc() }
            mBucket.totalMs += listened
            mBucket.attempts++
            if (isQual) mBucket.qualified++

            val hour = AnalyticsTimeUtils.localHourFor(s.sessionStart, AnalyticsTimeUtils.effectiveUtcOffsetMinutes(s, timeZone))
            val hourBucket = "$dayKey@${String.format(Locale.US, "%02d", hour)}"
            acc.playsByHour[hourBucket] = (acc.playsByHour[hourBucket] ?: 0) + 1
            acc.distinctMonths += ym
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
            val dailyHistory = acc.dayBuckets.entries
                .sortedBy { it.key }
                .takeLast(90)
                .map { (dk, b) ->
                    WrappedDailyBucket(dayKey = dk, totalMs = b.totalMs, attempts = b.attempts, qualifiedPlays = b.qualified)
                }
            val monthlyHistory = acc.monthBuckets.entries
                .sortedBy { it.key }
                .map { (ym, b) ->
                    WrappedMonthlyMiniStat(
                        monthKey = ym,
                        monthLabel = formatMonthLabel(ym),
                        totalMs = b.totalMs,
                        sharePercent = WrappedMetricsCalculator.safePercent(b.totalMs.toDouble(), acc.totalMs.toDouble()),
                        qualifiedPlays = b.qualified,
                        attempts = b.attempts
                    )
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
                lastPlayedDayKey = acc.lastDay,
                qualifiedPlaySharePercent = WrappedMetricsCalculator.safePercent(acc.qualified.toDouble(), totalQualifiedPlaysAll.toDouble()),
                attemptsSharePercent = WrappedMetricsCalculator.safePercent(acc.attempts.toDouble(), totalAttemptsAll.toDouble()),
                skipRatePercent = WrappedMetricsCalculator.safePercent(acc.explicitSkips.toDouble(), acc.attempts.toDouble()),
                completionRatePercent = WrappedMetricsCalculator.safePercent(acc.completed.toDouble(), acc.attempts.toDouble()),
                activeDaysSharePercent = WrappedMetricsCalculator.safePercent(acc.playsByDay.size.toDouble(), totalActiveDaysAll.toDouble()),
                longestStreakDays = AnalyticsTimeUtils.computeLongestStreakDays(acc.playsByDay.keys),
                dailyHistory = dailyHistory,
                monthlyHistory = monthlyHistory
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

        val byCompleted = applyDenseTiedRanks(
            rawStats.sortedWith(
                compareByDescending<WrappedSongDeepStat> { it.completedPlays }
                    .thenByDescending { it.completionRatePercent }
                    .thenByDescending { it.totalMs }
                    .thenBy { it.title.lowercase(Locale.US) }
            )
        ) { it.completedPlays.toLong() }

        val bySkipped = applyDenseTiedRanks(
            rawStats.filter { it.explicitSkips > 0 }.sortedWith(
                compareByDescending<WrappedSongDeepStat> { it.explicitSkips }
                    .thenByDescending { it.skipRatePercent }
                    .thenByDescending { it.attempts }
                    .thenBy { it.title.lowercase(Locale.US) }
            )
        ) { it.explicitSkips.toLong() }

        val unskippable = rawStats
            .filter { it.qualifiedPlays >= MIN_RATE_ATTEMPTS }
            .sortedWith(
                compareBy<WrappedSongDeepStat> { it.explicitSkips }
                    .thenByDescending { it.avgCompletionPercent }
                    .thenByDescending { it.qualifiedPlays }
                    .thenByDescending { it.totalMs }
            )
            .take(10)

        return SongDeepRankingSet(
            byTime = byTime,
            byPlays = byPlays,
            byCompleted = byCompleted,
            bySkipped = bySkipped,
            unskippableGems = unskippable
        )
    }

    fun computeArtistUniverse(
        sessions: List<ListeningSessionEntity>,
        totalMsAll: Long,
        totalQualifiedPlaysAll: Int,
        totalAttemptsAll: Int,
        songsById: Map<Long, SongWithRelations>,
        aliasMap: Map<String, CanonicalArtistMapping>,
        protections: Set<String>,
        timeZone: TimeZone
    ): ArtistComputeResult {
        if (sessions.isEmpty()) return ArtistComputeResult(WrappedArtistUniverse(), emptyList(), 0L, 0L)

        class ArtistSongAcc(
            val songId: Long?,
            val title: String,
            val artist: String,
            val album: String,
            val art: String?,
            var totalMs: Long = 0L,
            var qualified: Int = 0,
            var attempts: Int = 0
        )
        class ArtistAlbumAcc(
            val albumName: String,
            val albumArtist: String,
            var art: String?,
            var totalMs: Long = 0L,
            var qualified: Int = 0,
            val tracks: HashSet<String> = HashSet()
        )
        class CollabPartnerAcc(
            val name: String,
            var totalMs: Long = 0L,
            var sessionsCount: Int = 0,
            val tracks: HashSet<String> = HashSet()
        )
        class MonthAcc(var totalMs: Long = 0L, var qualified: Int = 0, var attempts: Int = 0)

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
            val songMap = HashMap<String, ArtistSongAcc>()
            val albumMap = HashMap<String, ArtistAlbumAcc>()
            val partnerMap = HashMap<String, CollabPartnerAcc>()
            val monthMap = HashMap<String, MonthAcc>()
        }

        class PairAcc(val a: String, val b: String) {
            var totalMs = 0L
            var sessions = 0
            val tracks = HashSet<String>()
        }

        val accMap = LinkedHashMap<String, ArtistAcc>()
        val pairMap = HashMap<String, PairAcc>()
        val sessionArtistKeys = ArrayList<Pair<Long, Set<String>>>(sessions.size)
        var multiArtistSessions = 0

        sessions.forEach { s ->
            val resolved = ArtistCreditResolver.resolveSessionArtists(s, songsById, aliasMap, protections)
            val song = s.songId?.let { songsById[it]?.song }
            val art = song?.artworkPath
            val songTitle = song?.title ?: s.songTitleSnapshot
            val songArtist = song?.artist ?: s.artistSnapshot
            val albumTitle = (song?.album ?: s.albumSnapshot).trim()
            val trackKey = s.songId?.let { "id:$it" } ?: songTitle.lowercase(Locale.US)
            val dur = max(s.durationAtPlaybackMs, song?.durationMs ?: 0L)
            val listened = s.actualListenedMs.coerceAtLeast(0L)
            val isQual = AnalyticsTimeUtils.resolvedIsQualifiedPlay(s)
            val isCompleted = s.completionStatus == ListeningSessionEntity.STATUS_COMPLETED
            val isCollab = resolved.size > 1
            if (isCollab) multiArtistSessions++
            val dayKey = AnalyticsTimeUtils.resolvedLocalDayKey(s, timeZone)
            val ym = dayKey.take(7)
            val weekIdx = AnalyticsTimeUtils.parseEpochDay(dayKey)?.let { (it + 3L) / 7L }

            val compPct = if (dur > 0L) {
                (listened.toDouble() / dur.toDouble()).coerceIn(0.0, 1.0) * 100.0
            } else if (isCompleted) 100.0 else 50.0

            val resolvedKeys = HashSet<String>(resolved.size)
            resolved.forEach { (normKey, displayName) ->
                resolvedKeys += normKey
                val acc = accMap.getOrPut(normKey) { ArtistAcc(normKey, displayName) }
                if (acc.artworkPath == null && art != null) acc.artworkPath = art
                acc.totalMs += listened
                acc.attempts++
                if (isQual) acc.qualified++
                if (isCompleted) acc.completed++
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

                val sAcc = acc.songMap.getOrPut(trackKey) {
                    ArtistSongAcc(s.songId, songTitle, songArtist, albumTitle, art)
                }
                sAcc.totalMs += listened
                sAcc.attempts++
                if (isQual) sAcc.qualified++

                if (albumTitle.isNotBlank() && albumTitle != "Unknown Album") {
                    val albKey = albumTitle.lowercase(Locale.US)
                    val albArtist = song?.albumArtist?.takeIf { it.isNotBlank() } ?: songArtist
                    val aAcc = acc.albumMap.getOrPut(albKey) { ArtistAlbumAcc(albumTitle, albArtist, art) }
                    if (aAcc.art == null && art != null) aAcc.art = art
                    aAcc.totalMs += listened
                    if (isQual) aAcc.qualified++
                    aAcc.tracks += trackKey
                }

                val mAcc = acc.monthMap.getOrPut(ym) { MonthAcc() }
                mAcc.totalMs += listened
                mAcc.attempts++
                if (isQual) mAcc.qualified++

                resolved.forEach { (otherKey, otherName) ->
                    if (otherKey != normKey) {
                        val cAcc = acc.partnerMap.getOrPut(otherKey) { CollabPartnerAcc(otherName) }
                        cAcc.totalMs += listened
                        cAcc.sessionsCount++
                        cAcc.tracks += trackKey
                    }
                }
            }
            sessionArtistKeys += listened to resolvedKeys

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

        val sortedByTime = accMap.values.sortedWith(
            compareByDescending<ArtistAcc> { it.totalMs }
                .thenByDescending { it.qualified }
                .thenBy { it.name.lowercase(Locale.US) }
        )

        fun buildArtistStat(acc: ArtistAcc, rank: Int, isTied: Boolean): WrappedArtistDeepStat {
            val defSong = acc.songMap.values.maxWithOrNull(
                compareBy<ArtistSongAcc> { it.totalMs }.thenBy { it.qualified }
            )
            val defAlb = acc.albumMap.values.maxWithOrNull(
                compareBy<ArtistAlbumAcc> { it.totalMs }.thenBy { it.qualified }
            )
            return WrappedArtistDeepStat(
                rank = rank,
                isTiedRank = isTied,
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
                definingTrackTitle = defSong?.title,
                definingAlbumName = defAlb?.albumName,
                qualifiedPlaySharePercent = WrappedMetricsCalculator.safePercent(acc.qualified.toDouble(), totalQualifiedPlaysAll.toDouble()),
                attemptsSharePercent = WrappedMetricsCalculator.safePercent(acc.attempts.toDouble(), totalAttemptsAll.toDouble()),
                completionRatePercent = WrappedMetricsCalculator.safePercent(acc.completed.toDouble(), acc.attempts.toDouble()),
                uniqueAlbumsCount = acc.albumMap.size,
                definingTrackSongId = defSong?.songId,
                topSongs = acc.songMap.values
                    .sortedWith(compareByDescending<ArtistSongAcc> { it.totalMs }.thenByDescending { it.qualified })
                    .take(8)
                    .map {
                        WrappedEntityMiniTrack(
                            songId = it.songId,
                            title = it.title,
                            artist = it.artist,
                            album = it.album,
                            artworkPath = it.art,
                            totalMs = it.totalMs,
                            qualifiedPlays = it.qualified,
                            attempts = it.attempts,
                            timeSharePercent = WrappedMetricsCalculator.safePercent(it.totalMs.toDouble(), acc.totalMs.toDouble())
                        )
                    },
                topAlbums = acc.albumMap.values
                    .sortedWith(compareByDescending<ArtistAlbumAcc> { it.totalMs }.thenByDescending { it.qualified })
                    .take(6)
                    .map {
                        WrappedEntityMiniAlbum(
                            albumName = it.albumName,
                            albumArtist = it.albumArtist,
                            artworkPath = it.art,
                            totalMs = it.totalMs,
                            qualifiedPlays = it.qualified,
                            tracksHeard = it.tracks.size
                        )
                    },
                collaborators = acc.partnerMap.values
                    .sortedWith(compareByDescending<CollabPartnerAcc> { it.totalMs }.thenByDescending { it.sessionsCount })
                    .take(6)
                    .map {
                        WrappedCollaboratorMini(
                            artistName = it.name,
                            totalMs = it.totalMs,
                            sessionsCount = it.sessionsCount,
                            tracksCount = it.tracks.size
                        )
                    },
                monthlyDistribution = acc.monthMap.entries
                    .sortedBy { it.key }
                    .map { (ym, m) ->
                        WrappedMonthlyMiniStat(
                            monthKey = ym,
                            monthLabel = formatMonthLabel(ym),
                            totalMs = m.totalMs,
                            sharePercent = WrappedMetricsCalculator.safePercent(m.totalMs.toDouble(), acc.totalMs.toDouble()),
                            qualifiedPlays = m.qualified,
                            attempts = m.attempts
                        )
                    }
            )
        }

        val msFreq = HashMap<Long, Int>()
        sortedByTime.forEach { msFreq[it.totalMs] = (msFreq[it.totalMs] ?: 0) + 1 }
        var timeRank = 1
        val deepListByTime = sortedByTime.mapIndexed { idx, acc ->
            if (idx > 0 && acc.totalMs != sortedByTime[idx - 1].totalMs) timeRank = idx + 1
            buildArtistStat(acc, timeRank, (msFreq[acc.totalMs] ?: 0) > 1)
        }

        val sortedByPlays = accMap.values.sortedWith(
            compareByDescending<ArtistAcc> { it.qualified }
                .thenByDescending { it.totalMs }
                .thenBy { it.name.lowercase(Locale.US) }
        )
        val playsFreq = HashMap<Int, Int>()
        sortedByPlays.forEach { playsFreq[it.qualified] = (playsFreq[it.qualified] ?: 0) + 1 }
        var playRank = 1
        val deepListByPlays = sortedByPlays.mapIndexed { idx, acc ->
            if (idx > 0 && acc.qualified != sortedByPlays[idx - 1].qualified) playRank = idx + 1
            val timeVersion = deepListByTime.first { it.artistKey == acc.key }
            timeVersion.copy(rank = playRank, isTiedRank = (playsFreq[acc.qualified] ?: 0) > 1)
        }

        val top5Keys = deepListByTime.take(5).map { it.artistKey }.toSet()
        val top10Keys = deepListByTime.take(10).map { it.artistKey }.toSet()
        var top5UnionMs = 0L
        var top10UnionMs = 0L
        sessionArtistKeys.forEach { (ms, keys) ->
            if (keys.any { it in top5Keys }) top5UnionMs += ms
            if (keys.any { it in top10Keys }) top10UnionMs += ms
        }

        val sumShares = deepListByTime.sumOf { it.timeSharePercent }
        val overlapDisclosure = if (multiArtistSessions > 0 || sumShares > 100.1) {
            "Collaborative tracks credit full listening time to each credited artist (combined shares sum to ${String.format(Locale.US, "%.1f", sumShares)}%)."
        } else null

        val mostConsistent = deepListByTime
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

        val universe = WrappedArtistUniverse(
            topArtists = deepListByTime.take(20),
            artistsByPlays = deepListByPlays.take(20),
            collabOverlapDisclosure = overlapDisclosure,
            sumOfArtistSharesPercent = sumShares,
            mostConsistentArtist = mostConsistent,
            topCollabPair = topPair,
            totalUniqueArtistsCount = deepListByTime.size
        )

        return ArtistComputeResult(
            universe = universe,
            fullSortedByTime = deepListByTime,
            top5UnionMs = top5UnionMs,
            top10UnionMs = top10UnionMs
        )
    }

    fun computeAlbumDeepStats(
        sessions: List<ListeningSessionEntity>,
        totalMsAll: Long,
        totalQualifiedPlaysAll: Int,
        allSongsWithRel: List<SongWithRelations>,
        songsById: Map<Long, SongWithRelations>,
        timeZone: TimeZone
    ): Pair<List<WrappedAlbumDeepStat>, List<WrappedAlbumDeepStat>> {
        val libraryTracksByAlbumKey = HashMap<String, MutableList<Long>>()
        allSongsWithRel.forEach { rel ->
            val alb = rel.song.album.trim()
            if (alb.isNotBlank() && alb != "Unknown Album") {
                libraryTracksByAlbumKey.getOrPut(alb.lowercase(Locale.US)) { ArrayList() }.add(rel.song.id)
            }
        }

        class AlbTrackAcc(
            val songId: Long?,
            val title: String,
            val trackNumber: Int,
            val art: String?,
            var totalMs: Long = 0L,
            var attempts: Int = 0,
            var qualified: Int = 0,
            var completed: Int = 0,
            var explicitSkips: Int = 0,
            var completionSum: Double = 0.0,
            var completionCount: Int = 0
        )
        class MonthAcc(var totalMs: Long = 0L, var qualified: Int = 0, var attempts: Int = 0)

        class AlbAcc(val key: String, val name: String, val artist: String, var art: String?) {
            var totalMs = 0L
            var attempts = 0
            var qualified = 0
            var completed = 0
            var completionSum = 0.0
            var completionCount = 0
            val heardTrackKeys = HashSet<String>()
            val completedTrackKeys = HashSet<String>()
            val dayKeys = HashSet<String>()
            val monthMap = HashMap<String, MonthAcc>()
            val trackMap = HashMap<String, AlbTrackAcc>()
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

            val listened = s.actualListenedMs.coerceAtLeast(0L)
            val isQual = AnalyticsTimeUtils.resolvedIsQualifiedPlay(s)
            val isComp = s.completionStatus == ListeningSessionEntity.STATUS_COMPLETED
            val isSkip = s.endReason == ListeningSessionEntity.REASON_SKIPPED_NEXT ||
                s.endReason == ListeningSessionEntity.REASON_SKIPPED_PREVIOUS

            acc.totalMs += listened
            acc.attempts++
            if (isQual) acc.qualified++
            if (isComp) acc.completed++

            val dur = max(s.durationAtPlaybackMs, song?.durationMs ?: 0L)
            val compPct = if (dur > 0L) {
                (listened.toDouble() / dur.toDouble()).coerceIn(0.0, 1.0) * 100.0
            } else if (isComp) 100.0 else if (isQual) 55.0 else 15.0
            acc.completionSum += compPct
            acc.completionCount++

            val tk = s.songId?.toString() ?: s.songTitleSnapshot.lowercase(Locale.US)
            acc.heardTrackKeys += tk
            if (isComp) acc.completedTrackKeys += tk

            val dk = AnalyticsTimeUtils.resolvedLocalDayKey(s, timeZone)
            acc.dayKeys += dk
            val ym = dk.take(7)
            val mAcc = acc.monthMap.getOrPut(ym) { MonthAcc() }
            mAcc.totalMs += listened
            mAcc.attempts++
            if (isQual) mAcc.qualified++

            val tTitle = song?.title ?: s.songTitleSnapshot
            val tNum = song?.trackNumber ?: 0
            val tAcc = acc.trackMap.getOrPut(tk) { AlbTrackAcc(s.songId, tTitle, tNum, song?.artworkPath) }
            tAcc.totalMs += listened
            tAcc.attempts++
            if (isQual) tAcc.qualified++
            if (isComp) tAcc.completed++
            if (isSkip) tAcc.explicitSkips++
            tAcc.completionSum += compPct
            tAcc.completionCount++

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

        val sortedByTime = map.values.sortedWith(
            compareByDescending<AlbAcc> { it.totalMs }
                .thenByDescending { it.qualified }
                .thenBy { it.name.lowercase(Locale.US) }
        )
        val msFreq = HashMap<Long, Int>()
        sortedByTime.forEach { msFreq[it.totalMs] = (msFreq[it.totalMs] ?: 0) + 1 }

        var rank = 1
        val byTime = sortedByTime.mapIndexed { idx, acc ->
            if (idx > 0 && acc.totalMs != sortedByTime[idx - 1].totalMs) rank = idx + 1
            val libCount = max(acc.heardTrackKeys.size, libraryTracksByAlbumKey[acc.key]?.size ?: acc.heardTrackKeys.size)
            val abandoned = (acc.heardTrackKeys - acc.completedTrackKeys).size
            val trackStats = acc.trackMap.values
                .sortedWith(compareBy<AlbTrackAcc> { if (it.trackNumber > 0) it.trackNumber else Int.MAX_VALUE }.thenBy { it.title.lowercase(Locale.US) })
                .map { t ->
                    WrappedAlbumTrackStat(
                        songId = t.songId,
                        title = t.title,
                        trackNumber = t.trackNumber,
                        artworkPath = t.art,
                        totalMs = t.totalMs,
                        attempts = t.attempts,
                        qualifiedPlays = t.qualified,
                        completedPlays = t.completed,
                        explicitSkips = t.explicitSkips,
                        avgCompletionPercent = if (t.completionCount > 0) t.completionSum / t.completionCount else 0.0,
                        timeShareOfAlbumPercent = WrappedMetricsCalculator.safePercent(t.totalMs.toDouble(), acc.totalMs.toDouble())
                    )
                }
            val mostPlayed = trackStats.maxWithOrNull(
                compareBy<WrappedAlbumTrackStat> { it.qualifiedPlays }
                    .thenBy { it.totalMs }
                    .thenBy { it.attempts }
            )
            val leastPlayed = if (trackStats.size >= 2) {
                trackStats.minWithOrNull(
                    compareBy<WrappedAlbumTrackStat> { it.qualifiedPlays }
                        .thenBy { it.totalMs }
                        .thenBy { it.attempts }
                )
            } else null
            val mostSkipped = trackStats.filter { it.explicitSkips > 0 }
                .maxWithOrNull(compareBy<WrappedAlbumTrackStat> { it.explicitSkips }.thenBy { it.attempts })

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
                abandonedTracksCount = abandoned,
                qualifiedPlaySharePercent = WrappedMetricsCalculator.safePercent(acc.qualified.toDouble(), totalQualifiedPlaysAll.toDouble()),
                completionRatePercent = WrappedMetricsCalculator.safePercent(acc.completed.toDouble(), acc.attempts.toDouble()),
                avgTrackCompletionPercent = if (acc.completionCount > 0) acc.completionSum / acc.completionCount else 0.0,
                distinctDays = acc.dayKeys.size,
                trackStats = trackStats,
                mostPlayedTrack = mostPlayed,
                leastPlayedTrack = leastPlayed,
                mostSkippedTrack = mostSkipped,
                monthlyDistribution = acc.monthMap.entries
                    .sortedBy { it.key }
                    .map { (ym, m) ->
                        WrappedMonthlyMiniStat(
                            monthKey = ym,
                            monthLabel = formatMonthLabel(ym),
                            totalMs = m.totalMs,
                            sharePercent = WrappedMetricsCalculator.safePercent(m.totalMs.toDouble(), acc.totalMs.toDouble()),
                            qualifiedPlays = m.qualified,
                            attempts = m.attempts
                        )
                    }
            )
        }

        val sortedPlays = byTime.sortedWith(
            compareByDescending<WrappedAlbumDeepStat> { it.qualifiedPlays }
                .thenByDescending { it.totalMs }
                .thenBy { it.albumName.lowercase(Locale.US) }
        )
        val pFreq = HashMap<Int, Int>()
        sortedPlays.forEach { pFreq[it.qualifiedPlays] = (pFreq[it.qualifiedPlays] ?: 0) + 1 }
        var pRank = 1
        val byPlays = sortedPlays.mapIndexed { idx, a ->
            if (idx > 0 && a.qualifiedPlays != sortedPlays[idx - 1].qualifiedPlays) pRank = idx + 1
            a.copy(rank = pRank, isTiedRank = (pFreq[a.qualifiedPlays] ?: 0) > 1)
        }

        return byTime to byPlays
    }

    fun computeGenreUniverse(
        sessions: List<ListeningSessionEntity>,
        totalQualifiedPlaysAll: Int,
        songsById: Map<Long, SongWithRelations>,
        genreColorMap: Map<String, Long>,
        genreIdMap: Map<String, Long>,
        aliasMap: Map<String, CanonicalArtistMapping>,
        protections: Set<String>,
        timeZone: TimeZone
    ): WrappedGenreUniverse {
        val breakdown = GenreAnalyticsCalculator.computeBreakdown(sessions, songsById, genreColorMap)

        class GenreSongAcc(
            val songId: Long?,
            val title: String,
            val artist: String,
            val album: String,
            val art: String?,
            var totalMs: Long = 0L,
            var qualified: Int = 0,
            var attempts: Int = 0
        )
        class GenreMonthAcc(var fractionalMs: Double = 0.0, var qualified: Int = 0, var attempts: Int = 0)
        class GenreExtraAcc {
            var attributedQualified = 0.0
            var attributedCompleted = 0.0
            var attributedSkips = 0.0
            var attributedAttempts = 0.0
            val artistKeys = HashSet<String>()
            val songs = HashMap<String, GenreSongAcc>()
            val months = HashMap<String, GenreMonthAcc>()
        }

        val extraMap = HashMap<String, GenreExtraAcc>()
        sessions.forEach { s ->
            val songRel = s.songId?.let { songsById[it] }
            val song = songRel?.song
            val genreKeys: List<String> = if (songRel != null) {
                songRel.genres.map { it.normalizedName }
            } else {
                GenreNormalizer.parseEmbeddedGenres(s.genreSnapshot).map { GenreNormalizer.normalizeKey(it) }
            }
            val keysToCredit = if (genreKeys.isEmpty()) listOf("__unclassified__") else genreKeys
            val shareFactor = 1.0 / keysToCredit.size.toDouble()
            val msShare = s.actualListenedMs.coerceAtLeast(0L).toDouble() * shareFactor
            val isQual = AnalyticsTimeUtils.resolvedIsQualifiedPlay(s)
            val isComp = s.completionStatus == ListeningSessionEntity.STATUS_COMPLETED
            val isSkip = s.endReason == ListeningSessionEntity.REASON_SKIPPED_NEXT ||
                s.endReason == ListeningSessionEntity.REASON_SKIPPED_PREVIOUS
            val ym = AnalyticsTimeUtils.resolvedYearMonthKey(s, timeZone)

            val resolvedArtists = ArtistCreditResolver.resolveSessionArtists(s, songsById, aliasMap, protections)
            val sTitle = song?.title ?: s.songTitleSnapshot
            val sArtist = song?.artist ?: s.artistSnapshot
            val sAlbum = song?.album ?: s.albumSnapshot
            val sArt = song?.artworkPath
            val sKey = s.songId?.let { "id:$it" } ?: "t:${sTitle.lowercase(Locale.US)}||${sArtist.lowercase(Locale.US)}"

            keysToCredit.forEach { gk ->
                val ex = extraMap.getOrPut(gk) { GenreExtraAcc() }
                ex.attributedAttempts += shareFactor
                if (isQual) ex.attributedQualified += shareFactor
                if (isComp) ex.attributedCompleted += shareFactor
                if (isSkip) ex.attributedSkips += shareFactor
                resolvedArtists.forEach { (ak, _) -> ex.artistKeys += ak }

                val mAcc = ex.months.getOrPut(ym) { GenreMonthAcc() }
                mAcc.fractionalMs += msShare
                mAcc.attempts++
                if (isQual) mAcc.qualified++

                val songAcc = ex.songs.getOrPut(sKey) {
                    GenreSongAcc(s.songId, sTitle, sArtist, sAlbum, sArt)
                }
                songAcc.totalMs += s.actualListenedMs.coerceAtLeast(0L)
                songAcc.attempts++
                if (isQual) songAcc.qualified++
            }
        }

        val deepStats = breakdown.mapIndexed { idx, g ->
            val lookupKey = if (g.isUnclassified) "__unclassified__" else GenreNormalizer.normalizeKey(g.name)
            val ex = extraMap[lookupKey]
            val resolvedGenreId = if (g.isUnclassified) null else genreIdMap[lookupKey]
            val attrQual = ex?.attributedQualified ?: 0.0
            val attrComp = ex?.attributedCompleted ?: 0.0
            val attrSkip = ex?.attributedSkips ?: 0.0
            val attrAtt = ex?.attributedAttempts ?: 0.0
            val totalGenreRawMs = ex?.songs?.values?.sumOf { it.totalMs } ?: g.totalMs

            WrappedGenreDeepStat(
                rank = idx + 1,
                name = g.name,
                colorHex = g.colorHex,
                totalMs = g.totalMs,
                percentage = g.percentage,
                qualifiedPlays = g.playCount,
                uniqueSongs = g.uniqueSongCount,
                isUnclassified = g.isUnclassified,
                genreId = resolvedGenreId,
                attributedQualifiedPlays = attrQual,
                qualifiedPlaySharePercent = WrappedMetricsCalculator.safePercent(attrQual, totalQualifiedPlaysAll.toDouble()),
                uniqueArtistsCount = ex?.artistKeys?.size ?: 0,
                completionRatePercent = WrappedMetricsCalculator.safePercent(attrComp, attrAtt),
                skipRatePercent = WrappedMetricsCalculator.safePercent(attrSkip, attrAtt),
                topSongs = ex?.songs?.values
                    ?.sortedWith(compareByDescending<GenreSongAcc> { it.totalMs }.thenByDescending { it.qualified })
                    ?.take(8)
                    ?.map { sa ->
                        WrappedEntityMiniTrack(
                            songId = sa.songId,
                            title = sa.title,
                            artist = sa.artist,
                            album = sa.album,
                            artworkPath = sa.art,
                            totalMs = sa.totalMs,
                            qualifiedPlays = sa.qualified,
                            attempts = sa.attempts,
                            timeSharePercent = WrappedMetricsCalculator.safePercent(sa.totalMs.toDouble(), totalGenreRawMs.toDouble())
                        )
                    }.orEmpty(),
                monthlyDistribution = ex?.months?.entries
                    ?.sortedBy { it.key }
                    ?.map { (ym, m) ->
                        WrappedMonthlyMiniStat(
                            monthKey = ym,
                            monthLabel = formatMonthLabel(ym),
                            totalMs = m.fractionalMs.toLong(),
                            sharePercent = WrappedMetricsCalculator.safePercent(m.fractionalMs, g.totalMs.toDouble().coerceAtLeast(1.0)),
                            qualifiedPlays = m.qualified,
                            attempts = m.attempts
                        )
                    }.orEmpty()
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

        val monthlyLeaders = sessions
            .groupBy { AnalyticsTimeUtils.resolvedYearMonthKey(it, timeZone) }
            .entries
            .sortedBy { it.key }
            .mapNotNull { (ym, grp) ->
                val leader = GenreAnalyticsCalculator.computeBreakdown(grp, songsById, genreColorMap)
                    .firstOrNull { !it.isUnclassified } ?: return@mapNotNull null
                WrappedMonthGenreLeader(
                    monthKey = ym,
                    monthLabel = formatMonthLabel(ym),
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

    fun computeTopRankingSummaries(
        totalMsAll: Long,
        songsByTime: List<WrappedSongDeepStat>,
        songsByPlays: List<WrappedSongDeepStat>,
        artistResult: ArtistComputeResult,
        albumsByTime: List<WrappedAlbumDeepStat>,
        genreUniverse: WrappedGenreUniverse
    ): WrappedTopRankingSummaries {
        val top5Songs = songsByTime.take(5)
        val top10Songs = songsByTime.take(10)
        val top5SongsMs = top5Songs.sumOf { it.totalMs }
        val top10SongsMs = top10Songs.sumOf { it.totalMs }

        val top5Artists = artistResult.fullSortedByTime.take(5)
        val top10Artists = artistResult.fullSortedByTime.take(10)
        val top5UnionPct = WrappedMetricsCalculator.safePercent(artistResult.top5UnionMs.toDouble(), totalMsAll.toDouble())
        val top5CreditedSum = top5Artists.sumOf { it.timeSharePercent }
        val top5Overlap = top5CreditedSum > top5UnionPct + 0.1
        val top5Disc = if (top5Overlap && top5Artists.isNotEmpty()) {
            "Top ${top5Artists.size} artists appear on ${String.format(Locale.US, "%.1f", top5UnionPct)}% of listening time (credited shares sum to ${String.format(Locale.US, "%.1f", top5CreditedSum)}% due to collaborations)."
        } else null

        val top10UnionPct = WrappedMetricsCalculator.safePercent(artistResult.top10UnionMs.toDouble(), totalMsAll.toDouble())
        val top10CreditedSum = top10Artists.sumOf { it.timeSharePercent }
        val top10Overlap = top10CreditedSum > top10UnionPct + 0.1
        val top10Disc = if (top10Overlap && top10Artists.isNotEmpty()) {
            "Top ${top10Artists.size} artists appear on ${String.format(Locale.US, "%.1f", top10UnionPct)}% of listening time (credited shares sum to ${String.format(Locale.US, "%.1f", top10CreditedSum)}% due to collaborations)."
        } else null

        val dominantGenre = genreUniverse.stats.firstOrNull { !it.isUnclassified } ?: genreUniverse.stats.firstOrNull()

        return WrappedTopRankingSummaries(
            top5SongsTimeSharePercent = WrappedMetricsCalculator.safePercent(top5SongsMs.toDouble(), totalMsAll.toDouble()),
            top5SongsTotalMs = top5SongsMs,
            top5SongsCount = top5Songs.size,
            top10SongsTimeSharePercent = WrappedMetricsCalculator.safePercent(top10SongsMs.toDouble(), totalMsAll.toDouble()),
            top10SongsTotalMs = top10SongsMs,
            top10SongsCount = top10Songs.size,
            top5ArtistsTimeSharePercent = top5UnionPct,
            top5ArtistsCreditedSumPercent = top5CreditedSum,
            top5ArtistsHasCollabOverlap = top5Overlap,
            top5ArtistsDisclosure = top5Disc,
            top10ArtistsTimeSharePercent = top10UnionPct,
            top10ArtistsCreditedSumPercent = top10CreditedSum,
            top10ArtistsHasCollabOverlap = top10Overlap,
            top10ArtistsDisclosure = top10Disc,
            mostDominantAlbum = albumsByTime.firstOrNull(),
            mostDominantGenre = dominantGenre,
            mostRepeatedSongByPlays = songsByPlays.firstOrNull(),
            highestTimeShareSong = songsByTime.firstOrNull()
        )
    }

    private fun formatMonthLabel(ym: String): String {
        val parts = ym.split("-")
        val mo = (parts.getOrNull(1)?.toIntOrNull() ?: 1).coerceIn(1, 12)
        val yr2 = parts.getOrNull(0)?.takeLast(2)?.padStart(2, '0') ?: "00"
        return "${monthShort[mo - 1]} '$yr2"
    }
}
