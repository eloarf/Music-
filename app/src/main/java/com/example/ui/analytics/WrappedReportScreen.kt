package com.example.ui.analytics

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.analytics.AnalyticsTimeUtils
import com.example.ui.analytics.wrapped.WrappedAlbumObsessionSlide
import com.example.ui.analytics.wrapped.WrappedArtistUniverseSlide
import com.example.ui.analytics.wrapped.WrappedChapter
import com.example.ui.analytics.wrapped.WrappedChapterBar
import com.example.ui.analytics.wrapped.WrappedChapterJumpSheet
import com.example.ui.analytics.wrapped.WrappedClockAndHeatmapSlide
import com.example.ui.analytics.wrapped.WrappedComparisonsAndDiscoverySlide
import com.example.ui.analytics.wrapped.WrappedCustomRangeDialog
import com.example.ui.analytics.wrapped.WrappedDrilldownBottomSheet
import com.example.ui.analytics.wrapped.WrappedDrilldownTarget
import com.example.ui.analytics.wrapped.WrappedGenresAndShiftsSlide
import com.example.ui.analytics.wrapped.WrappedHabitsAndModesSlide
import com.example.ui.analytics.wrapped.WrappedMonthPickerDialog
import com.example.ui.analytics.wrapped.WrappedMonthlyStorySlide
import com.example.ui.analytics.wrapped.WrappedOpeningSlide
import com.example.ui.analytics.wrapped.WrappedPeriodSelectorStrip
import com.example.ui.analytics.wrapped.WrappedReceiptsAndJournalSlide
import com.example.ui.analytics.wrapped.WrappedSkipsAndLoyaltySlide
import com.example.ui.analytics.wrapped.WrappedTopSongSpotlightSlide
import com.example.ui.analytics.wrapped.WrappedTopSongsRankingSlide
import com.example.ui.analytics.wrapped.WrappedTotalsAndEnduranceSlide
import com.example.ui.components.EmptyStateCard
import com.example.ui.theme.LocalPersonalThemeTokens
import kotlinx.coroutines.launch

@Composable
fun WrappedReportScreen(
    viewModel: AnalyticsViewModel,
    onBack: () -> Unit,
    onOpenArtist: (String) -> Unit = {},
    onOpenAlbum: (String, String) -> Unit = { _, _ -> },
    onOpenGenre: (Long) -> Unit = {}
) {
    val report by viewModel.wrappedReport.collectAsStateWithLifecycle()
    val isLoading by viewModel.isWrappedLoading.collectAsStateWithLifecycle()
    val period by viewModel.wrappedPeriod.collectAsStateWithLifecycle()
    val availableYears by viewModel.availableYears.collectAsStateWithLifecycle()
    val availableYearMonths by viewModel.availableYearMonths.collectAsStateWithLifecycle()
    val tokens = LocalPersonalThemeTokens.current
    val scope = rememberCoroutineScope()

    var showMonthPicker by remember { mutableStateOf(false) }
    var showCustomRangeDialog by remember { mutableStateOf(false) }
    var showChapterJump by remember { mutableStateOf(false) }
    var drilldownTarget by remember { mutableStateOf<WrappedDrilldownTarget?>(null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(tokens.background)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.testTag("wrapped_back_btn")
            ) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = tokens.onBackground)
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Personal Wrapped",
                    style = MaterialTheme.typography.titleLarge,
                    color = tokens.onBackground
                )
                Text(
                    text = period.subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = tokens.mutedText
                )
            }
        }

        WrappedPeriodSelectorStrip(
            currentPeriod = period,
            availableYears = availableYears,
            hasMonths = availableYearMonths.isNotEmpty(),
            onSelectPeriod = { viewModel.refreshWrappedReport(it) },
            onOpenMonthPicker = { showMonthPicker = true },
            onOpenCustomRange = { showCustomRangeDialog = true }
        )

        Spacer(modifier = Modifier.height(6.dp))
        if (isLoading && report != null) {
            LinearProgressIndicator(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(2.dp),
                color = tokens.primary,
                trackColor = tokens.surfaceVariant
            )
        }

        val current = report
        if (current == null && isLoading) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(tokens.screenPadding),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    CircularProgressIndicator(color = tokens.primary)
                    Text(
                        text = "Compiling your Personal Wrapped…",
                        style = MaterialTheme.typography.bodyMedium,
                        color = tokens.mutedText
                    )
                }
            }
        } else if (current == null || !current.hasData) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(tokens.screenPadding),
                contentAlignment = Alignment.Center
            ) {
                EmptyStateCard(
                    title = "No Wrapped data for ${period.label} yet",
                    subtitle = "Listen to tracks from your library—your report is computed locally from real listening sessions."
                )
            }
        } else {
            val chapters = remember(current) {
                val ext = current.extended
                buildList {
                    add(WrappedChapter.OPENING)
                    add(WrappedChapter.TOTALS_AND_ENDURANCE)
                    if (ext.songsByTime.isNotEmpty()) {
                        add(WrappedChapter.TOP_SONG_SPOTLIGHT)
                        add(WrappedChapter.TOP_SONGS_RANKING)
                    }
                    if (ext.artistUniverse.topArtists.isNotEmpty()) {
                        add(WrappedChapter.ARTIST_UNIVERSE)
                    }
                    if (ext.topAlbums.isNotEmpty()) {
                        add(WrappedChapter.ALBUM_OBSESSION)
                    }
                    if (ext.genreUniverse.stats.isNotEmpty() || current.monthlyTopSongs.isNotEmpty()) {
                        add(WrappedChapter.GENRES_AND_SHIFTS)
                    }
                    if (ext.monthlyTimeline.months.isNotEmpty()) {
                        add(WrappedChapter.MONTHLY_TIMELINE)
                    }
                    if (ext.skipDeepStats.explicitSkipCount > 0 ||
                        ext.skipDeepStats.unskippableGems.isNotEmpty() ||
                        ext.skipDeepStats.stopOrInterruptCount > 0
                    ) {
                        add(WrappedChapter.SKIPS_AND_LOYALTY)
                    }
                    add(WrappedChapter.CLOCK_AND_HEATMAP)
                    if (ext.comparisons.isNotEmpty() ||
                        ext.discoveryDeepStats.firstPlayedInPeriodCount > 0 ||
                        ext.discoveryDeepStats.addedToLibraryInPeriodCount > 0 ||
                        ext.discoveryDeepStats.dormantComebacks.isNotEmpty()
                    ) {
                        add(WrappedChapter.COMPARISONS_AND_DISCOVERY)
                    }
                    add(WrappedChapter.HABITS_AND_MODES)
                    if (ext.receipts.isNotEmpty() || current.journalInsights != null) {
                        add(WrappedChapter.RECEIPTS_AND_JOURNAL)
                    }
                }
            }

            key(current.period, chapters.size) {
                val pagerState = rememberPagerState(pageCount = { chapters.size })

                WrappedChapterBar(
                    chapters = chapters,
                    currentIndex = pagerState.currentPage,
                    onSelectChapter = { target ->
                        scope.launch { pagerState.animateScrollToPage(target) }
                    },
                    onOpenChapterMenu = { showChapterJump = true }
                )

                HorizontalPager(
                    state = pagerState,
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .testTag("wrapped_pager")
                ) { page ->
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = tokens.screenPadding, vertical = 6.dp)
                    ) {
                        when (chapters[page]) {
                            WrappedChapter.OPENING -> WrappedOpeningSlide(current)
                            WrappedChapter.TOTALS_AND_ENDURANCE -> WrappedTotalsAndEnduranceSlide(current)
                            WrappedChapter.TOP_SONG_SPOTLIGHT -> WrappedTopSongSpotlightSlide(
                                report = current,
                                onInspect = { drilldownTarget = it }
                            )
                            WrappedChapter.TOP_SONGS_RANKING -> WrappedTopSongsRankingSlide(
                                report = current,
                                onInspect = { drilldownTarget = it }
                            )
                            WrappedChapter.ARTIST_UNIVERSE -> WrappedArtistUniverseSlide(
                                report = current,
                                onInspect = { drilldownTarget = it }
                            )
                            WrappedChapter.ALBUM_OBSESSION -> WrappedAlbumObsessionSlide(
                                report = current,
                                onInspect = { drilldownTarget = it }
                            )
                            WrappedChapter.GENRES_AND_SHIFTS -> WrappedGenresAndShiftsSlide(
                                report = current,
                                onInspect = { drilldownTarget = it }
                            )
                            WrappedChapter.MONTHLY_TIMELINE -> WrappedMonthlyStorySlide(
                                report = current,
                                onInspect = { drilldownTarget = it }
                            )
                            WrappedChapter.SKIPS_AND_LOYALTY -> WrappedSkipsAndLoyaltySlide(
                                report = current,
                                onInspect = { drilldownTarget = it }
                            )
                            WrappedChapter.CLOCK_AND_HEATMAP -> WrappedClockAndHeatmapSlide(
                                report = current,
                                onInspect = { drilldownTarget = it }
                            )
                            WrappedChapter.COMPARISONS_AND_DISCOVERY -> WrappedComparisonsAndDiscoverySlide(
                                report = current,
                                onInspect = { drilldownTarget = it }
                            )
                            WrappedChapter.HABITS_AND_MODES -> WrappedHabitsAndModesSlide(current)
                            WrappedChapter.RECEIPTS_AND_JOURNAL -> WrappedReceiptsAndJournalSlide(
                                report = current,
                                onInspect = { drilldownTarget = it }
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 12.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    repeat(chapters.size) { idx ->
                        val active = pagerState.currentPage == idx
                        Box(
                            modifier = Modifier
                                .padding(horizontal = 3.dp)
                                .size(if (active) 9.dp else 6.dp)
                                .clip(CircleShape)
                                .background(if (active) tokens.primary else tokens.mutedText.copy(alpha = 0.35f))
                        )
                    }
                }

                if (showChapterJump) {
                    WrappedChapterJumpSheet(
                        chapters = chapters,
                        currentIndex = pagerState.currentPage,
                        onJump = { idx ->
                            scope.launch { pagerState.animateScrollToPage(idx) }
                        },
                        onDismiss = { showChapterJump = false }
                    )
                }
            }
        }
    }

    if (showMonthPicker) {
        WrappedMonthPickerDialog(
            availableYearMonths = availableYearMonths,
            onSelectMonth = { yr, mo -> viewModel.selectCalendarMonth(yr, mo) },
            onDismiss = { showMonthPicker = false }
        )
    }

    if (showCustomRangeDialog) {
        val nowMs = System.currentTimeMillis()
        val endDefault = AnalyticsTimeUtils.formatLocalDayKey(
            nowMs,
            AnalyticsTimeUtils.utcOffsetMinutesFor(nowMs)
        )
        val startDefault = AnalyticsTimeUtils.formatLocalDayKey(
            AnalyticsTimeUtils.startOfDaysAgoMillis(29, nowMs),
            AnalyticsTimeUtils.utcOffsetMinutesFor(nowMs)
        )
        WrappedCustomRangeDialog(
            initialStart = startDefault,
            initialEnd = endDefault,
            onApplyRange = { s, e -> viewModel.selectCustomRange(s, e) },
            onDismiss = { showCustomRangeDialog = false }
        )
    }

    drilldownTarget?.let { target ->
        WrappedDrilldownBottomSheet(
            target = target,
            onPlaySong = { sid -> viewModel.playSongById(sid) },
            onOpenArtist = onOpenArtist,
            onOpenAlbum = onOpenAlbum,
            onOpenGenre = onOpenGenre,
            onDismiss = { drilldownTarget = null }
        )
    }
}
