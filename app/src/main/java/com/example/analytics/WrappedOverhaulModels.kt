package com.example.analytics

import androidx.compose.runtime.Immutable

@Immutable
data class WrappedOverviewTotals(
    val totalListenedMs: Long = 0L,
    val totalMinutes: Long = 0L,
    val equivalentDays: Double = 0.0,
    val daysPart: Long = 0L,
    val hoursAfterDaysPart: Long = 0L,
    val hoursPart: Long = 0L,
    val minutesPart: Long = 0L,
    val secondsPart: Long = 0L,
    val totalAttempts: Int = 0,
    val qualifiedPlays: Int = 0,
    val completedPlays: Int = 0,
    val partialPlays: Int = 0,
    val explicitSkips: Int = 0,
    val stoppedOrInterruptedCount: Int = 0,
    val seekAwayCount: Int = 0,
    val avgCompletionPercent: Double = 0.0,
    val avgSessionMs: Long = 0L,
    val uniqueSongs: Int = 0,
    val uniqueArtists: Int = 0,
    val uniqueAlbums: Int = 0,
    val uniqueGenres: Int = 0,
    val activeDays: Int = 0,
    val calendarDaysInPeriod: Int = 0,
    val avgMsPerActiveDay: Long = 0L,
    val avgMsPerCalendarDay: Long = 0L,
    val currentStreakDays: Int = 0,
    val longestStreakDays: Int = 0,
    val longestBreakDays: Int = 0,
    val longestBreakStartDayKey: String? = null,
    val longestBreakEndDayKey: String? = null,
    val v9TrackedSessionsCount: Int = 0,
    val totalSessionsCount: Int = 0,
    val legacyDisclosure: String? = null,
    val isPartialPeriod: Boolean = false,
    val partialPeriodDisclosure: String? = null
)

@Immutable
data class WrappedDailyBucket(
    val dayKey: String,
    val totalMs: Long,
    val attempts: Int,
    val qualifiedPlays: Int
)

@Immutable
data class WrappedMonthlyMiniStat(
    val monthKey: String,
    val monthLabel: String,
    val totalMs: Long,
    val sharePercent: Double,
    val qualifiedPlays: Int,
    val attempts: Int
)

@Immutable
data class WrappedEntityMiniTrack(
    val songId: Long?,
    val title: String,
    val artist: String,
    val album: String,
    val artworkPath: String?,
    val totalMs: Long,
    val qualifiedPlays: Int,
    val attempts: Int,
    val timeSharePercent: Double
)

@Immutable
data class WrappedEntityMiniAlbum(
    val albumName: String,
    val albumArtist: String,
    val artworkPath: String?,
    val totalMs: Long,
    val qualifiedPlays: Int,
    val tracksHeard: Int
)

@Immutable
data class WrappedCollaboratorMini(
    val artistName: String,
    val totalMs: Long,
    val sessionsCount: Int,
    val tracksCount: Int
)

@Immutable
data class WrappedAlbumTrackStat(
    val songId: Long?,
    val title: String,
    val trackNumber: Int,
    val artworkPath: String?,
    val totalMs: Long,
    val attempts: Int,
    val qualifiedPlays: Int,
    val completedPlays: Int,
    val explicitSkips: Int,
    val avgCompletionPercent: Double,
    val timeShareOfAlbumPercent: Double
)

@Immutable
data class WrappedSongDeepStat(
    val rank: Int,
    val isTiedRank: Boolean = false,
    val songId: Long?,
    val title: String,
    val artist: String,
    val album: String,
    val artworkPath: String?,
    val durationMs: Long,
    val totalMs: Long,
    val timeSharePercent: Double,
    val attempts: Int,
    val qualifiedPlays: Int,
    val completedPlays: Int,
    val partialPlays: Int,
    val explicitSkips: Int,
    val replays: Int,
    val resumes: Int,
    val avgCompletionPercent: Double,
    val longestSingleSessionMs: Long,
    val maxPlaysSingleDay: Int,
    val maxPlaysDayKey: String?,
    val maxPlaysSingleHour: Int,
    val maxPlaysHourLabel: String?,
    val distinctDays: Int,
    val distinctWeeks: Int,
    val distinctMonths: Int,
    val firstPlayedDayKey: String?,
    val lastPlayedDayKey: String?,
    val qualifiedPlaySharePercent: Double = 0.0,
    val attemptsSharePercent: Double = 0.0,
    val skipRatePercent: Double = 0.0,
    val completionRatePercent: Double = 0.0,
    val activeDaysSharePercent: Double = 0.0,
    val longestStreakDays: Int = 0,
    val dailyHistory: List<WrappedDailyBucket> = emptyList(),
    val monthlyHistory: List<WrappedMonthlyMiniStat> = emptyList()
)

@Immutable
data class WrappedArtistDeepStat(
    val rank: Int,
    val isTiedRank: Boolean = false,
    val artistKey: String,
    val artistName: String,
    val artworkPath: String?,
    val totalMs: Long,
    val timeSharePercent: Double,
    val attempts: Int,
    val qualifiedPlays: Int,
    val completedPlays: Int,
    val explicitSkips: Int,
    val skipRatePercent: Double,
    val avgCompletionPercent: Double,
    val uniqueSongs: Int,
    val soloSessionsCount: Int,
    val collabSessionsCount: Int,
    val distinctDays: Int,
    val distinctWeeks: Int,
    val distinctMonths: Int,
    val longestArtistStreakDays: Int,
    val definingTrackTitle: String?,
    val definingAlbumName: String?,
    val qualifiedPlaySharePercent: Double = 0.0,
    val attemptsSharePercent: Double = 0.0,
    val completionRatePercent: Double = 0.0,
    val uniqueAlbumsCount: Int = 0,
    val definingTrackSongId: Long? = null,
    val topSongs: List<WrappedEntityMiniTrack> = emptyList(),
    val topAlbums: List<WrappedEntityMiniAlbum> = emptyList(),
    val collaborators: List<WrappedCollaboratorMini> = emptyList(),
    val monthlyDistribution: List<WrappedMonthlyMiniStat> = emptyList()
)

@Immutable
data class WrappedCollabPairStat(
    val primaryArtist: String,
    val partnerArtist: String,
    val totalMs: Long,
    val sessionCount: Int,
    val trackCount: Int
)

@Immutable
data class WrappedArtistUniverse(
    val topArtists: List<WrappedArtistDeepStat> = emptyList(),
    val artistsByPlays: List<WrappedArtistDeepStat> = emptyList(),
    val collabOverlapDisclosure: String? = null,
    val sumOfArtistSharesPercent: Double = 0.0,
    val mostConsistentArtist: WrappedArtistDeepStat? = null,
    val topCollabPair: WrappedCollabPairStat? = null,
    val totalUniqueArtistsCount: Int = topArtists.size
)

@Immutable
data class WrappedAlbumDeepStat(
    val rank: Int,
    val isTiedRank: Boolean = false,
    val albumName: String,
    val albumArtist: String,
    val artworkPath: String?,
    val totalMs: Long,
    val timeSharePercent: Double,
    val attempts: Int,
    val qualifiedPlays: Int,
    val completedPlays: Int,
    val heardTracksCount: Int,
    val libraryTracksCount: Int,
    val exploredPercent: Double,
    val frontToBackRunCount: Int,
    val abandonedTracksCount: Int,
    val qualifiedPlaySharePercent: Double = 0.0,
    val completionRatePercent: Double = 0.0,
    val avgTrackCompletionPercent: Double = 0.0,
    val distinctDays: Int = 0,
    val trackStats: List<WrappedAlbumTrackStat> = emptyList(),
    val mostPlayedTrack: WrappedAlbumTrackStat? = null,
    val leastPlayedTrack: WrappedAlbumTrackStat? = null,
    val mostSkippedTrack: WrappedAlbumTrackStat? = null,
    val monthlyDistribution: List<WrappedMonthlyMiniStat> = emptyList()
)

@Immutable
data class WrappedGenreDeepStat(
    val rank: Int,
    val name: String,
    val colorHex: Long,
    val totalMs: Long,
    val percentage: Double,
    val qualifiedPlays: Int,
    val uniqueSongs: Int,
    val isUnclassified: Boolean = false,
    val genreId: Long? = null,
    val attributedQualifiedPlays: Double = qualifiedPlays.toDouble(),
    val qualifiedPlaySharePercent: Double = 0.0,
    val uniqueArtistsCount: Int = 0,
    val completionRatePercent: Double = 0.0,
    val skipRatePercent: Double = 0.0,
    val topSongs: List<WrappedEntityMiniTrack> = emptyList(),
    val monthlyDistribution: List<WrappedMonthlyMiniStat> = emptyList()
)

@Immutable
data class WrappedMonthGenreLeader(
    val monthKey: String,
    val monthLabel: String,
    val genreName: String,
    val colorHex: Long,
    val sharePercent: Double,
    val totalMs: Long
)

@Immutable
data class WrappedGenreUniverse(
    val stats: List<WrappedGenreDeepStat> = emptyList(),
    val unclassifiedMs: Long = 0L,
    val unclassifiedPercent: Double = 0.0,
    val diversityIndexScore: Int = 0,
    val monthlyLeaders: List<WrappedMonthGenreLeader> = emptyList()
)

@Immutable
data class WrappedSongSkipDeepStat(
    val songId: Long?,
    val title: String,
    val artist: String,
    val artworkPath: String?,
    val explicitSkipCount: Int,
    val stopOrInterruptCount: Int,
    val seekAwayCount: Int,
    val completedCount: Int,
    val attemptsCount: Int,
    val skipRatePercent: Double,
    val completionRatePercent: Double
)

@Immutable
data class WrappedSkipDeepStats(
    val explicitSkipCount: Int = 0,
    val stopOrInterruptCount: Int = 0,
    val seekAwayCount: Int = 0,
    val earlySkipsUnder15sCount: Int = 0,
    val avgSkipPositionMs: Long? = null,
    val v9SkipPositionSampleCount: Int = 0,
    val overallSkipRatePercent: Double = 0.0,
    val mostSkippedByCount: List<WrappedSongSkipDeepStat> = emptyList(),
    val mostSkippedByRate: List<WrappedSongSkipDeepStat> = emptyList(),
    val unskippableGems: List<WrappedSongDeepStat> = emptyList(),
    val startedRarelyFinished: List<WrappedSongSkipDeepStat> = emptyList()
)

@Immutable
data class WrappedContinuousSessionStat(
    val startMs: Long,
    val endMs: Long,
    val durationMs: Long,
    val trackCount: Int,
    val uniqueSongsCount: Int,
    val localDayKey: String,
    val topSongTitle: String?
)

@Immutable
data class WrappedHourSpotlight(
    val hourOfDay: Int,
    val label: String,
    val totalMs: Long,
    val sharePercent: Double,
    val topSongTitle: String?
)

@Immutable
data class WrappedTimeAndContextStats(
    val morningMs: Long = 0L,
    val afternoonMs: Long = 0L,
    val eveningMs: Long = 0L,
    val nightMs: Long = 0L,
    val weekdayMs: Long = 0L,
    val weekendMs: Long = 0L,
    val topHours: List<WrappedHourSpotlight> = emptyList(),
    val continuousSessionsCount: Int = 0,
    val avgContinuousSessionMs: Long = 0L,
    val longestContinuousSession: WrappedContinuousSessionStat? = null,
    val highestTrackCountSession: WrappedContinuousSessionStat? = null,
    val backgroundMs: Long = 0L,
    val foregroundMs: Long = 0L,
    val backgroundPercent: Double = 0.0,
    val screenOffMeasuredSessionsCount: Int = 0,
    val screenOffListenedMs: Long = 0L,
    val screenOffMeasuredTotalMs: Long = 0L,
    val screenOffSharePercent: Double? = null
)

@Immutable
data class WrappedSourceStat(
    val sourceType: String,
    val displayName: String,
    val totalMs: Long,
    val sharePercent: Double,
    val sessionCount: Int
)

@Immutable
data class WrappedSpeedUsageStat(
    val speedLabel: String,
    val speedValue: Float,
    val sessionCount: Int,
    val sharePercent: Double
)

@Immutable
data class WrappedBehaviorAndModesStats(
    val v9MeasuredSessionsCount: Int = 0,
    val totalSessionsCount: Int = 0,
    val shuffleOnSessions: Int = 0,
    val shuffleOnPercent: Double? = null,
    val repeatOffCount: Int = 0,
    val repeatAllCount: Int = 0,
    val repeatOneCount: Int = 0,
    val nonDefaultSpeedSessions: Int = 0,
    val speedBuckets: List<WrappedSpeedUsageStat> = emptyList(),
    val totalForwardSeekCount: Int = 0,
    val totalBackwardSeekCount: Int = 0,
    val totalForwardSeekDistanceMs: Long = 0L,
    val totalBackwardSeekDistanceMs: Long = 0L,
    val totalResumeCount: Int = 0,
    val totalReplayCount: Int = 0,
    val topSources: List<WrappedSourceStat> = emptyList(),
    val addToQueueEventsCount: Int = 0,
    val playNextEventsCount: Int = 0,
    val shuffleToggleEventsCount: Int = 0,
    val repeatCycleEventsCount: Int = 0
)

@Immutable
data class WrappedComparisonSummary(
    val id: String,
    val title: String,
    val leftLabel: String,
    val rightLabel: String,
    val leftMs: Long,
    val rightMs: Long,
    val deltaMs: Long,
    val deltaPercent: Double?,
    val leftPlays: Int,
    val rightPlays: Int,
    val isPartialComparison: Boolean = false,
    val disclosureNote: String? = null,
    val shiftHighlight: String? = null
)

@Immutable
data class WrappedDormantComebackStat(
    val songId: Long?,
    val title: String,
    val artist: String,
    val artworkPath: String?,
    val gapDays: Int,
    val previousPlayDayKey: String,
    val returnPlayDayKey: String,
    val playsAfterComeback: Int
)

@Immutable
data class WrappedDiscoveryDeepStats(
    val firstPlayedInPeriodCount: Int = 0,
    val firstPlayedTotalMs: Long = 0L,
    val addedToLibraryInPeriodCount: Int = 0,
    val addedAndPlayedInPeriodCount: Int = 0,
    val addedUnplayedInPeriodCount: Int = 0,
    val unplayedNewAdditionTitles: List<String> = emptyList(),
    val discoveredSongs: List<WrappedSongDeepStat> = emptyList(),
    val dormantComebacks: List<WrappedDormantComebackStat> = emptyList()
)

@Immutable
data class WrappedDiscoveryReceipt(
    val id: String,
    val category: String,
    val title: String,
    val headlineMetric: String,
    val detail: String,
    val targetSongId: Long? = null,
    val targetArtist: String? = null,
    val targetAlbum: String? = null,
    val targetDayKey: String? = null
)

@Immutable
data class WrappedTopRankingSummaries(
    val top5SongsTimeSharePercent: Double = 0.0,
    val top5SongsTotalMs: Long = 0L,
    val top5SongsCount: Int = 0,
    val top10SongsTimeSharePercent: Double = 0.0,
    val top10SongsTotalMs: Long = 0L,
    val top10SongsCount: Int = 0,
    val top5ArtistsTimeSharePercent: Double = 0.0,
    val top5ArtistsCreditedSumPercent: Double = 0.0,
    val top5ArtistsHasCollabOverlap: Boolean = false,
    val top5ArtistsDisclosure: String? = null,
    val top10ArtistsTimeSharePercent: Double = 0.0,
    val top10ArtistsCreditedSumPercent: Double = 0.0,
    val top10ArtistsHasCollabOverlap: Boolean = false,
    val top10ArtistsDisclosure: String? = null,
    val mostDominantAlbum: WrappedAlbumDeepStat? = null,
    val mostDominantGenre: WrappedGenreDeepStat? = null,
    val mostRepeatedSongByPlays: WrappedSongDeepStat? = null,
    val highestTimeShareSong: WrappedSongDeepStat? = null
)

@Immutable
data class WrappedMonthToMonthDelta(
    val previousMonthKey: String,
    val previousMonthLabel: String,
    val hasBaseline: Boolean,
    val listeningTimeDeltaMs: Long,
    val listeningTimeDeltaPercent: Double? = null,
    val playsDelta: Int,
    val playsDeltaPercent: Double? = null,
    val uniqueSongsDelta: Int,
    val uniqueSongsDeltaPercent: Double? = null,
    val artistDiversityDelta: Int,
    val artistDiversityDeltaPercent: Double? = null,
    val skipRateShiftPctPoints: Double = 0.0,
    val topGenreChanged: Boolean = false,
    val previousTopGenre: String? = null,
    val currentTopGenre: String? = null,
    val topArtistChanged: Boolean = false,
    val previousTopArtist: String? = null,
    val currentTopArtist: String? = null,
    val topSongChanged: Boolean = false,
    val previousTopSong: String? = null,
    val currentTopSong: String? = null,
    val summaryHeadline: String = "",
    val disclosureNote: String? = null
)

@Immutable
data class WrappedMonthlyStoryStat(
    val monthNumber: Int,
    val year: Int,
    val monthKey: String,
    val monthLabel: String,
    val fullMonthLabel: String,
    val totalMs: Long = 0L,
    val hoursPart: Long = 0L,
    val minutesPart: Long = 0L,
    val timeShareOfPeriodPercent: Double = 0.0,
    val qualifiedPlays: Int = 0,
    val attempts: Int = 0,
    val completedPlays: Int = 0,
    val explicitSkips: Int = 0,
    val uniqueSongs: Int = 0,
    val uniqueArtists: Int = 0,
    val uniqueAlbums: Int = 0,
    val topSongId: Long? = null,
    val topSongTitle: String? = null,
    val topSongArtist: String? = null,
    val topSongArtworkPath: String? = null,
    val topSongTotalMs: Long = 0L,
    val topSongPlays: Int = 0,
    val topArtistName: String? = null,
    val topArtistArtworkPath: String? = null,
    val topArtistTotalMs: Long = 0L,
    val topArtistSharePercent: Double = 0.0,
    val topAlbumName: String? = null,
    val topAlbumArtist: String? = null,
    val topAlbumArtworkPath: String? = null,
    val topAlbumTotalMs: Long = 0L,
    val topGenreName: String? = null,
    val topGenreColorHex: Long? = null,
    val topGenreSharePercent: Double = 0.0,
    val skipRatePercent: Double = 0.0,
    val completionRatePercent: Double = 0.0,
    val avgSessionMs: Long = 0L,
    val mostActiveHour: Int? = null,
    val mostActiveHourLabel: String? = null,
    val mostActiveWeekdayIndex: Int? = null,
    val mostActiveWeekdayLabel: String? = null,
    val newDiscoveriesCount: Int = 0,
    val rediscoveredSongsCount: Int = 0,
    val activeDays: Int = 0,
    val daysInMonth: Int = 30,
    val genreBreakdown: List<WrappedGenreDeepStat> = emptyList(),
    val hourlyMinutes: List<Long> = List(24) { 0L },
    val dailyMinutes: List<CalendarHeatmapDay> = emptyList(),
    val hasData: Boolean = false,
    val isIncompleteMonth: Boolean = false,
    val incompleteDisclosure: String? = null,
    val deltaFromPrevious: WrappedMonthToMonthDelta? = null
)

@Immutable
data class WrappedMonthlyTimeline(
    val months: List<WrappedMonthlyStoryStat> = emptyList(),
    val peakListeningMonthKey: String? = null,
    val quietestActiveMonthKey: String? = null,
    val totalDiscoveriesAcrossMonths: Int = 0,
    val biggestJumpMonthKey: String? = null,
    val biggestJumpHeadline: String? = null
)

@Immutable
data class WrappedExtendedReport(
    val overview: WrappedOverviewTotals = WrappedOverviewTotals(),
    val songsByTime: List<WrappedSongDeepStat> = emptyList(),
    val songsByPlays: List<WrappedSongDeepStat> = emptyList(),
    val songsByCompleted: List<WrappedSongDeepStat> = emptyList(),
    val songsBySkipped: List<WrappedSongDeepStat> = emptyList(),
    val artistUniverse: WrappedArtistUniverse = WrappedArtistUniverse(),
    val topAlbums: List<WrappedAlbumDeepStat> = emptyList(),
    val albumsByPlays: List<WrappedAlbumDeepStat> = emptyList(),
    val genreUniverse: WrappedGenreUniverse = WrappedGenreUniverse(),
    val skipDeepStats: WrappedSkipDeepStats = WrappedSkipDeepStats(),
    val timeAndContext: WrappedTimeAndContextStats = WrappedTimeAndContextStats(),
    val behaviorAndModes: WrappedBehaviorAndModesStats = WrappedBehaviorAndModesStats(),
    val comparisons: List<WrappedComparisonSummary> = emptyList(),
    val discoveryDeepStats: WrappedDiscoveryDeepStats = WrappedDiscoveryDeepStats(),
    val receipts: List<WrappedDiscoveryReceipt> = emptyList(),
    val topRankingSummaries: WrappedTopRankingSummaries = WrappedTopRankingSummaries(),
    val monthlyTimeline: WrappedMonthlyTimeline = WrappedMonthlyTimeline()
)
