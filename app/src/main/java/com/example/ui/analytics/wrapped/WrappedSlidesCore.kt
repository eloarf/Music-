package com.example.ui.analytics.wrapped

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.analytics.WrappedReport
import com.example.core.FormatUtils
import java.text.NumberFormat
import com.example.ui.components.ArtworkImage
import com.example.ui.components.ThemedCard
import com.example.ui.theme.LocalPersonalThemeTokens
import java.util.Locale

@Composable
fun WrappedOpeningSlide(report: WrappedReport) {
    val tokens = LocalPersonalThemeTokens.current
    val ov = report.extended.overview
    Surface(
        modifier = Modifier
            .fillMaxSize()
            .testTag("wrapped_slide_overview"),
        shape = tokens.cardShape,
        color = tokens.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(200.dp)
            ) {
                Image(
                    painter = painterResource(id = R.drawable.img_wrapped_hero),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                listOf(Color.Black.copy(alpha = 0.2f), tokens.surface)
                            )
                        )
                )
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(18.dp)
                ) {
                    val intFormatter = remember { NumberFormat.getIntegerInstance(Locale.US) }
                    Text(
                        text = "${report.period.label} PERSONAL DOCUMENTARY",
                        style = MaterialTheme.typography.labelMedium,
                        color = tokens.primary
                    )
                    Text(
                        text = "${ov.hoursPart}h ${ov.minutesPart}m ${ov.secondsPart}s",
                        style = MaterialTheme.typography.displaySmall,
                        fontWeight = FontWeight.Bold,
                        color = tokens.onSurface
                    )
                    Text(
                        text = "${intFormatter.format(ov.totalMinutes)} min total · ${ov.daysPart}d ${ov.hoursAfterDaysPart}h ${ov.minutesPart}m (${String.format(Locale.US, "%.2f", ov.equivalentDays)} eq. days)",
                        style = MaterialTheme.typography.bodySmall,
                        color = tokens.mutedText
                    )
                }
            }

            Column(
                modifier = Modifier.padding(horizontal = 18.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                val intFormatter = remember { NumberFormat.getIntegerInstance(Locale.US) }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StatMiniTile("Total Min", intFormatter.format(ov.totalMinutes), Modifier.weight(1f))
                    StatMiniTile("Hours + Min", "${ov.hoursPart}h ${ov.minutesPart}m", Modifier.weight(1f))
                    StatMiniTile("Days Eq.", "${String.format(Locale.US, "%.2f", ov.equivalentDays)}d", Modifier.weight(1f))
                }

                ThemedCard(containerColor = tokens.surfaceVariant) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = tokens.primary)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(report.listenerArchetype, style = MaterialTheme.typography.headlineSmall, color = tokens.primary)
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(report.archetypeReason, style = MaterialTheme.typography.bodySmall)
                }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StatMiniTile("Songs", "${ov.uniqueSongs}", Modifier.weight(1f))
                    StatMiniTile("Artists", "${ov.uniqueArtists}", Modifier.weight(1f))
                    StatMiniTile("Albums", "${ov.uniqueAlbums}", Modifier.weight(1f))
                    StatMiniTile("Genres", "${ov.uniqueGenres}", Modifier.weight(1f))
                }

                ov.partialPeriodDisclosure?.let { note ->
                    ThemedCard(containerColor = tokens.primary.copy(alpha = 0.1f)) {
                        Text(note, style = MaterialTheme.typography.bodySmall, color = tokens.onSurface)
                    }
                }

                ov.legacyDisclosure?.let { note ->
                    ThemedCard(containerColor = tokens.surfaceVariant) {
                        Text(note, style = MaterialTheme.typography.bodySmall, color = tokens.mutedText)
                    }
                }
            }
        }
    }
}

@Composable
fun WrappedTotalsAndEnduranceSlide(report: WrappedReport) {
    val tokens = LocalPersonalThemeTokens.current
    val ov = report.extended.overview
    val tc = report.extended.timeAndContext
    val totalReplays = report.extended.behaviorAndModes.totalReplayCount

    ThemedCard(modifier = Modifier.fillMaxSize().testTag("wrapped_slide_totals")) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text("Volume, Endurance & Streaks", style = MaterialTheme.typography.headlineSmall)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StatMiniTile("Attempts", "${ov.totalAttempts}", Modifier.weight(1f))
                StatMiniTile("Qualified", "${ov.qualifiedPlays}", Modifier.weight(1f))
                StatMiniTile("Completed", "${ov.completedPlays}", Modifier.weight(1f))
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StatMiniTile("Partial", "${ov.partialPlays}", Modifier.weight(1f))
                StatMiniTile("Skips", "${ov.explicitSkips}", Modifier.weight(1f))
                StatMiniTile("Replays", "$totalReplays", Modifier.weight(1f))
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StatMiniTile("Avg Comp", "${String.format(Locale.US, "%.0f", ov.avgCompletionPercent)}%", Modifier.weight(1f))
                StatMiniTile("Total Min", "${ov.totalMinutes}", Modifier.weight(1f))
                StatMiniTile("Eq. Days", "${String.format(Locale.US, "%.2f", ov.equivalentDays)}d", Modifier.weight(1f))
            }
            ov.legacyDisclosure?.let { note ->
                ThemedCard(containerColor = tokens.surfaceVariant) {
                    Text(note, style = MaterialTheme.typography.bodySmall, color = tokens.mutedText)
                }
            }

            ThemedCard(containerColor = tokens.surfaceVariant) {
                Text("Calendar Cadence", style = MaterialTheme.typography.titleMedium, color = tokens.primary)
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    "${ov.activeDays} active days of ${ov.calendarDaysInPeriod.coerceAtLeast(ov.activeDays)} days",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    "Avg ${FormatUtils.formatListeningTime(ov.avgMsPerActiveDay)}/active day · ${FormatUtils.formatListeningTime(ov.avgMsPerCalendarDay)}/calendar day · Avg session ${FormatUtils.formatDuration(ov.avgSessionMs)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = tokens.mutedText
                )
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ThemedCard(containerColor = tokens.surfaceVariant, modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.LocalFireDepartment, contentDescription = null, tint = tokens.primary, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Longest Streak", style = MaterialTheme.typography.labelLarge)
                    }
                    Text("${ov.longestStreakDays} days", style = MaterialTheme.typography.titleLarge, color = tokens.primary)
                    Text("Current: ${ov.currentStreakDays}d", style = MaterialTheme.typography.bodySmall, color = tokens.mutedText)
                }
                ThemedCard(containerColor = tokens.surfaceVariant, modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Timer, contentDescription = null, tint = tokens.secondary, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Longest Break", style = MaterialTheme.typography.labelLarge)
                    }
                    Text("${ov.longestBreakDays} days", style = MaterialTheme.typography.titleLarge)
                    Text(
                        if (ov.longestBreakStartDayKey != null && ov.longestBreakEndDayKey != null && ov.longestBreakDays > 0) {
                            "${ov.longestBreakStartDayKey} → ${ov.longestBreakEndDayKey}"
                        } else "No quiet gap",
                        style = MaterialTheme.typography.bodySmall,
                        color = tokens.mutedText
                    )
                }
            }

            tc.longestContinuousSession?.let { marathon ->
                ThemedCard(containerColor = tokens.surfaceVariant) {
                    Text("Continuous Session Endurance (≤15m gap)", style = MaterialTheme.typography.titleMedium, color = tokens.primary)
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        "Longest marathon: ${FormatUtils.formatListeningTime(marathon.durationMs)} (${marathon.trackCount} tracks on ${marathon.localDayKey})",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    tc.highestTrackCountSession?.takeIf { it.trackCount > marathon.trackCount }?.let { deepest ->
                        Text(
                            "Most tracks in one sitting: ${deepest.trackCount} tracks (${FormatUtils.formatListeningTime(deepest.durationMs)}) on ${deepest.localDayKey}",
                            style = MaterialTheme.typography.bodySmall,
                            color = tokens.mutedText
                        )
                    }
                    Text(
                        "${tc.continuousSessionsCount} continuous sessions · avg ${FormatUtils.formatListeningTime(tc.avgContinuousSessionMs)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = tokens.mutedText
                    )
                }
            }

            val summaries = report.extended.topRankingSummaries
            if (summaries.top5SongsCount > 0 || summaries.mostDominantAlbum != null || summaries.mostDominantGenre != null) {
                ThemedCard(containerColor = tokens.surfaceVariant, modifier = Modifier.testTag("wrapped_top_ranking_summaries_card")) {
                    Text("Concentration & Dominant Leaders", style = MaterialTheme.typography.titleMedium, color = tokens.primary)
                    Spacer(modifier = Modifier.height(6.dp))
                    if (summaries.top5SongsCount > 0) {
                        Text(
                            "Top ${summaries.top5SongsCount} songs: ${String.format(Locale.US, "%.1f", summaries.top5SongsTimeSharePercent)}% of listening time (${FormatUtils.formatListeningTime(summaries.top5SongsTotalMs)})",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    if (summaries.top10SongsCount > 5) {
                        Text(
                            "Top ${summaries.top10SongsCount} songs: ${String.format(Locale.US, "%.1f", summaries.top10SongsTimeSharePercent)}% (${FormatUtils.formatListeningTime(summaries.top10SongsTotalMs)})",
                            style = MaterialTheme.typography.bodySmall,
                            color = tokens.mutedText
                        )
                    }
                    if (report.extended.artistUniverse.topArtists.isNotEmpty()) {
                        Text(
                            "Top 5 artists: ${String.format(Locale.US, "%.1f", summaries.top5ArtistsTimeSharePercent)}% of session time · Top 10 artists: ${String.format(Locale.US, "%.1f", summaries.top10ArtistsTimeSharePercent)}%",
                            style = MaterialTheme.typography.bodySmall
                        )
                        summaries.top5ArtistsDisclosure?.let { note ->
                            Text(note, style = MaterialTheme.typography.labelSmall, color = tokens.mutedText)
                        }
                    }
                    summaries.mostDominantAlbum?.let { alb ->
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            "Dominant Album: ${alb.albumName} (${String.format(Locale.US, "%.1f", alb.timeSharePercent)}% time · ${String.format(Locale.US, "%.1f", alb.qualifiedPlaySharePercent)}% plays)",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    summaries.mostDominantGenre?.let { gen ->
                        Text(
                            "Dominant Genre: ${gen.name} (${String.format(Locale.US, "%.1f", gen.percentage)}% time)",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    summaries.mostRepeatedSongByPlays?.let { rep ->
                        Text(
                            "Most Repeated Song: ${rep.title} (${rep.qualifiedPlays} plays · ${String.format(Locale.US, "%.1f", rep.qualifiedPlaySharePercent)}% play share)",
                            style = MaterialTheme.typography.bodySmall,
                            color = tokens.mutedText
                        )
                    }
                    summaries.highestTimeShareSong?.let { high ->
                        Text(
                            "Highest Time Share Song: ${high.title} (${String.format(Locale.US, "%.1f", high.timeSharePercent)}%)",
                            style = MaterialTheme.typography.bodySmall,
                            color = tokens.mutedText
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun WrappedTopSongSpotlightSlide(
    report: WrappedReport,
    onInspect: (WrappedDrilldownTarget) -> Unit
) {
    val tokens = LocalPersonalThemeTokens.current
    val hero = report.extended.songsByTime.firstOrNull() ?: return
    val obsession = report.obsession

    ThemedCard(
        modifier = Modifier
            .fillMaxSize()
            .testTag("wrapped_slide_top_song_spotlight"),
        onClick = { onInspect(WrappedDrilldownTarget.Song(hero)) }
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.EmojiEvents, contentDescription = null, tint = tokens.primary)
                Spacer(modifier = Modifier.width(8.dp))
                Text("#1 Song Spotlight", style = MaterialTheme.typography.headlineSmall)
            }

            ThemedCard(containerColor = tokens.surfaceVariant) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    ArtworkImage(artworkPath = hero.artworkPath, title = hero.title, size = 84.dp)
                    Spacer(modifier = Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(hero.title, style = MaterialTheme.typography.titleLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text("${hero.artist} · ${hero.album}", style = MaterialTheme.typography.bodyMedium, color = tokens.mutedText, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "${FormatUtils.formatListeningTime(hero.totalMs)} · ${String.format(Locale.US, "%.1f", hero.timeSharePercent)}% of your listening",
                            style = MaterialTheme.typography.titleSmall,
                            color = tokens.primary
                        )
                    }
                }
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StatMiniTile("Qualified", "${hero.qualifiedPlays}x (${String.format(Locale.US, "%.1f", hero.qualifiedPlaySharePercent)}%)", Modifier.weight(1f))
                StatMiniTile("Attempts", "${hero.attempts}x (${String.format(Locale.US, "%.1f", hero.attemptsSharePercent)}%)", Modifier.weight(1f))
                StatMiniTile("Avg Comp", "${String.format(Locale.US, "%.0f", hero.avgCompletionPercent)}%", Modifier.weight(1f))
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StatMiniTile("Skip Rate", "${String.format(Locale.US, "%.1f", hero.skipRatePercent)}%", Modifier.weight(1f))
                StatMiniTile("Peak Day", if (hero.maxPlaysSingleDay > 0) "${hero.maxPlaysSingleDay}x" else "—", Modifier.weight(1f))
                StatMiniTile("Streak", if (hero.longestStreakDays > 0) "${hero.longestStreakDays}d" else "${hero.distinctDays}d act", Modifier.weight(1f))
            }

            obsession?.let { obs ->
                ThemedCard(containerColor = tokens.primary.copy(alpha = 0.12f)) {
                    Text("7-Day Obsession Burst", style = MaterialTheme.typography.titleMedium, color = tokens.primary)
                    Spacer(modifier = Modifier.height(4.dp))
                    Text("\"${obs.songTitle}\" — ${obs.qualifiedPlays} qualified plays (${obs.startDateKey} → ${obs.endDateKey})", style = MaterialTheme.typography.bodyMedium)
                }
            }

            Text(
                "Tap anywhere on this card for complete track telemetry & playback.",
                style = MaterialTheme.typography.labelSmall,
                color = tokens.mutedText
            )
        }
    }
}

private enum class TopSongsSortMode(val label: String) {
    BY_TIME("By Time"),
    TIME_SHARE("Time %"),
    BY_PLAYS("By Plays"),
    COMPLETED("Completed"),
    SKIPPED("Most Skipped")
}

@Composable
fun WrappedTopSongsRankingSlide(
    report: WrappedReport,
    onInspect: (WrappedDrilldownTarget) -> Unit
) {
    val tokens = LocalPersonalThemeTokens.current
    var sortMode by remember { mutableStateOf(TopSongsSortMode.BY_TIME) }
    var visibleLimit by remember { mutableIntStateOf(5) }
    val sourceList = when (sortMode) {
        TopSongsSortMode.BY_TIME, TopSongsSortMode.TIME_SHARE -> report.extended.songsByTime
        TopSongsSortMode.BY_PLAYS -> report.extended.songsByPlays
        TopSongsSortMode.COMPLETED -> report.extended.songsByCompleted
        TopSongsSortMode.SKIPPED -> report.extended.songsBySkipped
    }
    val displayed = sourceList.take(visibleLimit)
    val maxTime = (displayed.maxOfOrNull { it.totalMs } ?: 1L).coerceAtLeast(1L)
    val maxTimeShare = (displayed.maxOfOrNull { it.timeSharePercent } ?: 1.0).coerceAtLeast(0.01)
    val maxPlays = (displayed.maxOfOrNull { it.qualifiedPlays } ?: 1).coerceAtLeast(1)
    val maxCompleted = (displayed.maxOfOrNull { it.completedPlays } ?: 1).coerceAtLeast(1)
    val maxSkipped = (displayed.maxOfOrNull { it.explicitSkips } ?: 1).coerceAtLeast(1)

    ThemedCard(modifier = Modifier.fillMaxSize().testTag("wrapped_slide_top_songs")) {
        Column(modifier = Modifier.fillMaxSize()) {
            Text("Top Songs Ranking", style = MaterialTheme.typography.headlineSmall)
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TopSongsSortMode.entries.forEach { mode ->
                    FilterChip(
                        selected = sortMode == mode,
                        onClick = { sortMode = mode },
                        label = { Text(mode.label) },
                        modifier = Modifier.testTag("wrapped_top_songs_sort_${mode.name.lowercase()}")
                    )
                }
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Show:", style = MaterialTheme.typography.labelSmall, color = tokens.mutedText)
                listOf(1, 5, 10, 25).filter { limit -> limit == 1 || sourceList.size >= limit || limit == 5 }.forEach { limit ->
                    FilterChip(
                        selected = visibleLimit == limit,
                        onClick = { visibleLimit = limit },
                        label = { Text("Top $limit") }
                    )
                }
            }
            val topSummaries = report.extended.topRankingSummaries
            if (topSummaries.top5SongsCount > 0) {
                Text(
                    text = "Top 5 share: ${String.format(Locale.US, "%.1f", topSummaries.top5SongsTimeSharePercent)}% · Top 10 share: ${String.format(Locale.US, "%.1f", topSummaries.top10SongsTimeSharePercent)}%",
                    style = MaterialTheme.typography.labelMedium,
                    color = tokens.primary
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (displayed.isEmpty()) {
                    ThemedCard(containerColor = tokens.surfaceVariant) {
                        Text(
                            text = if (sortMode == TopSongsSortMode.SKIPPED) {
                                "No explicit track skips recorded in this period."
                            } else {
                                "No track sessions available for this ranking."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = tokens.mutedText
                        )
                    }
                }
                displayed.forEach { song ->
                    val frac = when (sortMode) {
                        TopSongsSortMode.BY_TIME -> song.totalMs.toFloat() / maxTime.toFloat()
                        TopSongsSortMode.TIME_SHARE -> (song.timeSharePercent / maxTimeShare).toFloat()
                        TopSongsSortMode.BY_PLAYS -> song.qualifiedPlays.toFloat() / maxPlays.toFloat()
                        TopSongsSortMode.COMPLETED -> song.completedPlays.toFloat() / maxCompleted.toFloat()
                        TopSongsSortMode.SKIPPED -> song.explicitSkips.toFloat() / maxSkipped.toFloat()
                    }
                    val subtitle = when (sortMode) {
                        TopSongsSortMode.BY_TIME ->
                            "${song.artist} · ${FormatUtils.formatListeningTime(song.totalMs)} (${String.format(Locale.US, "%.1f", song.timeSharePercent)}%) · ${song.qualifiedPlays}x plays"
                        TopSongsSortMode.TIME_SHARE ->
                            "${song.artist} · ${String.format(Locale.US, "%.2f", song.timeSharePercent)}% total time (${FormatUtils.formatListeningTime(song.totalMs)}) · ${song.completedPlays} done"
                        TopSongsSortMode.BY_PLAYS ->
                            "${song.artist} · ${song.qualifiedPlays}x plays (${String.format(Locale.US, "%.1f", song.qualifiedPlaySharePercent)}%) · ${FormatUtils.formatListeningTime(song.totalMs)}"
                        TopSongsSortMode.COMPLETED ->
                            "${song.artist} · ${song.completedPlays} completed (${String.format(Locale.US, "%.0f", song.completionRatePercent)}%) · ${song.replays} replays"
                        TopSongsSortMode.SKIPPED ->
                            "${song.artist} · ${song.explicitSkips} skips (${String.format(Locale.US, "%.0f", song.skipRatePercent)}%) · ${song.attempts} attempts"
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(tokens.cardShape)
                            .background(tokens.surfaceVariant.copy(alpha = 0.55f))
                            .clickable { onInspect(WrappedDrilldownTarget.Song(song)) }
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${if (song.isTiedRank) "=" else ""}${song.rank}",
                            style = MaterialTheme.typography.titleMedium,
                            color = tokens.primary,
                            modifier = Modifier.width(34.dp)
                        )
                        ArtworkImage(artworkPath = song.artworkPath, title = song.title, size = 40.dp)
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(song.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                text = subtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = tokens.mutedText,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(modifier = Modifier.height(3.dp))
                            LinearProgressIndicator(
                                progress = { frac.coerceIn(0f, 1f) },
                                modifier = Modifier.fillMaxWidth().height(4.dp).clip(tokens.pillShape),
                                color = tokens.primary,
                                trackColor = tokens.surface
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun StatMiniTile(label: String, value: String, modifier: Modifier = Modifier) {
    val tokens = LocalPersonalThemeTokens.current
    ThemedCard(containerColor = tokens.surfaceVariant, modifier = modifier) {
        Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = tokens.primary, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(label, style = MaterialTheme.typography.labelSmall, color = tokens.mutedText, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
