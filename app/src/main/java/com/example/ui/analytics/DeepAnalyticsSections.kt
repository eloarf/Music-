package com.example.ui.analytics

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.CompareArrows
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Insights
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.analytics.ComparisonDeltaItem
import com.example.analytics.ComparisonPreset
import com.example.analytics.ComparisonResult
import com.example.analytics.DeepListeningReport
import com.example.core.FormatUtils
import com.example.ui.components.ArtworkImage
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.ThemedCard
import com.example.ui.theme.LocalPersonalThemeTokens
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

@OptIn(ExperimentalLayoutApi::class)
fun LazyListScope.behaviourAndRoutineItems(report: DeepListeningReport) {
    val beh = report.behaviour
    val rtn = report.routine

    if (beh.totalSessions == 0) {
        item {
            EmptyStateCard(
                title = "No playback behaviour data yet",
                subtitle = "Play songs from your local library to unlock completion, skip, seek, and routine analytics."
            )
        }
        return
    }

    item(key = "beh_playback_card") {
        val tokens = LocalPersonalThemeTokens.current
        ThemedCard(modifier = Modifier.testTag("stats_behaviour_card")) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Insights, contentDescription = null, tint = tokens.primary)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Playback Behaviour", style = MaterialTheme.typography.titleMedium)
            }
            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                MiniStatBox("Avg Completion", String.format(Locale.US, "%.0f%%", beh.avgCompletionPercent), Modifier.weight(1f))
                MiniStatBox("Manual Skips", "${beh.manualSkipCount}", Modifier.weight(1f))
                MiniStatBox("Seeks / Session", String.format(Locale.US, "%.1f", beh.seeksPerSession), Modifier.weight(1f))
            }
            Spacer(modifier = Modifier.height(10.dp))

            // Completion / Partial / Skipped stacked bar
            val compW = beh.completedPercent.toFloat().coerceAtLeast(1f)
            val partW = beh.partialPercent.toFloat().coerceAtLeast(1f)
            val skipW = beh.skippedPercent.toFloat().coerceAtLeast(1f)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(10.dp)
                    .clip(RoundedCornerShape(5.dp))
            ) {
                Box(modifier = Modifier.weight(compW).fillMaxHeight().background(tokens.primary))
                Box(modifier = Modifier.weight(partW).fillMaxHeight().background(tokens.secondary))
                Box(modifier = Modifier.weight(skipW).fillMaxHeight().background(tokens.mutedText.copy(alpha = 0.45f)))
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = String.format(
                    Locale.US,
                    "Completed %.0f%% (%d) · Partial %.0f%% (%d) · Skipped %.0f%% (%d)",
                    beh.completedPercent, beh.completedCount,
                    beh.partialPercent, beh.partialCount,
                    beh.skippedPercent, beh.skippedCount
                ),
                style = MaterialTheme.typography.labelSmall,
                color = tokens.mutedText
            )

            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = String.format(
                    Locale.US,
                    "Foreground %.0f%% · Background %.0f%% · Natural ends %d · Seek-aways %d · Interrupted %d",
                    beh.foregroundPercent,
                    beh.backgroundPercent,
                    beh.naturalEndCount,
                    beh.seekAwayCount,
                    beh.interruptedCount
                ),
                style = MaterialTheme.typography.bodySmall,
                color = tokens.onSurface
            )
            if (beh.avgSeekDistanceMs > 0L) {
                Text(
                    text = "Avg seek jump: ${beh.avgSeekDistanceMs / 1000L}s across ${beh.totalSeekCount} seek(s)",
                    style = MaterialTheme.typography.labelSmall,
                    color = tokens.mutedText
                )
            }
        }
    }

    item(key = "beh_replay_card") {
        val tokens = LocalPersonalThemeTokens.current
        ThemedCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.History, contentDescription = null, tint = tokens.accent)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Replay & Revisit Cadence", style = MaterialTheme.typography.titleMedium)
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "Same-day repeats: ${beh.sameDayRepeatPlays} · Within 7 days: ${beh.sevenDayRepeatPlays}",
                style = MaterialTheme.typography.bodySmall,
                color = tokens.primary
            )
            Spacer(modifier = Modifier.height(8.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                beh.replayIntervalBuckets.forEach { bucket ->
                    Surface(shape = tokens.pillShape, color = tokens.surfaceVariant) {
                        Text(
                            text = "${bucket.label}: ${bucket.count}",
                            style = MaterialTheme.typography.labelSmall,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }
            }
            beh.longestRevisitGapTrack?.let { revisit ->
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "Longest revisit gap: \"${revisit.songTitle}\" (${revisit.gapDays} days between plays)",
                    style = MaterialTheme.typography.labelSmall,
                    color = tokens.mutedText
                )
            }
        }
    }

    item(key = "beh_routine_card") {
        val tokens = LocalPersonalThemeTokens.current
        ThemedCard(modifier = Modifier.testTag("stats_routine_card")) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Schedule, contentDescription = null, tint = tokens.secondary)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Listening Routine & Consistency", style = MaterialTheme.typography.titleMedium)
            }
            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                MiniStatBox("Active Days", "${rtn.activeDays}/${rtn.spanDays}", Modifier.weight(1f))
                MiniStatBox("Consistency", String.format(Locale.US, "%.0f%%", rtn.consistencyPercent), Modifier.weight(1f))
                MiniStatBox("Sitting Streak", "${rtn.longestContinuousStreakTracks} tracks", Modifier.weight(1f))
            }
            Spacer(modifier = Modifier.height(10.dp))

            Text(
                text = String.format(
                    Locale.US,
                    "Weekday %.0f%% (%s) · Weekend %.0f%% (%s)",
                    rtn.weekdayPercent, FormatUtils.formatListeningTime(rtn.weekdayMs),
                    rtn.weekendPercent, FormatUtils.formatListeningTime(rtn.weekendMs)
                ),
                style = MaterialTheme.typography.bodySmall,
                color = tokens.onSurface
            )

            if (rtn.longestContinuousStreakMs > 0L) {
                Text(
                    text = "Longest sitting: ${FormatUtils.formatListeningTime(rtn.longestContinuousStreakMs)} (${rtn.longestContinuousStreakTracks} tracks)" +
                        (rtn.longestContinuousStreakDayKey?.let { " on $it" } ?: ""),
                    style = MaterialTheme.typography.labelSmall,
                    color = tokens.mutedText
                )
            }

            Spacer(modifier = Modifier.height(8.dp))
            rtn.daypartSplit.forEach { dp ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 2.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(dp.label, style = MaterialTheme.typography.bodySmall)
                    Text(
                        text = "${FormatUtils.formatListeningTime(dp.totalMs)} (${String.format(Locale.US, "%.0f%%", dp.percentage)})",
                        style = MaterialTheme.typography.labelMedium,
                        color = tokens.primary
                    )
                }
            }

            rtn.routineShiftSummary?.let { shift ->
                Spacer(modifier = Modifier.height(6.dp))
                Surface(shape = tokens.pillShape, color = tokens.surfaceVariant) {
                    Text(
                        text = shift,
                        style = MaterialTheme.typography.labelSmall,
                        color = tokens.accent,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
fun LazyListScope.discoveryAndGenresItems(
    report: DeepListeningReport,
    onOpenAlbum: ((String, String) -> Unit)? = null,
    onOpenArtist: ((String) -> Unit)? = null
) {
    val gt = report.genreTag
    val disc = report.discovery

    if (report.behaviour.totalSessions == 0) {
        item {
            EmptyStateCard(
                title = "No discovery & genre intelligence yet",
                subtitle = "Listen to tracks in your library to see genre diversity, co-occurrences, hashtags, and dormant revivals."
            )
        }
        return
    }

    item(key = "disc_genre_intel_card") {
        val tokens = LocalPersonalThemeTokens.current
        val dateFmt = SimpleDateFormat("MMM d, yyyy", Locale.US)
        ThemedCard(modifier = Modifier.testTag("stats_genre_intelligence_card")) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = tokens.primary)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Genre & Hashtag Intelligence", style = MaterialTheme.typography.titleMedium)
            }
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                MiniStatBox("Diversity Index", String.format(Locale.US, "%.0f%%", gt.shannonDiversityPercent), Modifier.weight(1f))
                MiniStatBox("Top Genre Share", String.format(Locale.US, "%.0f%%", gt.topGenreConcentrationPercent), Modifier.weight(1f))
                MiniStatBox("Unclassified", String.format(Locale.US, "%.0f%%", gt.unassignedGenrePercent), Modifier.weight(1f))
            }

            if (gt.coOccurringPairs.isNotEmpty()) {
                Spacer(modifier = Modifier.height(10.dp))
                Text("Top Co-Occurring Genre Pairs", style = MaterialTheme.typography.labelLarge, color = tokens.primary)
                Spacer(modifier = Modifier.height(4.dp))
                gt.coOccurringPairs.forEach { pair ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 2.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("${pair.genreA} + ${pair.genreB} (${pair.trackCount} tracks)", style = MaterialTheme.typography.bodySmall)
                        Text(FormatUtils.formatListeningTime(pair.coListenedMs), style = MaterialTheme.typography.labelMedium, color = tokens.secondary)
                    }
                }
            }

            if (gt.recent30dVsPrior30dDeltas.isNotEmpty()) {
                Spacer(modifier = Modifier.height(10.dp))
                Text("30-Day Genre Momentum", style = MaterialTheme.typography.labelLarge, color = tokens.primary)
                Spacer(modifier = Modifier.height(4.dp))
                gt.recent30dVsPrior30dDeltas.forEach { delta ->
                    val badge = formatDeltaText(delta.deltaPercent, isNew = delta.prior30dMs == 0L && delta.recent30dMs > 0L)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 2.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(delta.genreName, style = MaterialTheme.typography.bodySmall)
                        Text(
                            text = "${FormatUtils.formatListeningTime(delta.recent30dMs)} ($badge)",
                            style = MaterialTheme.typography.labelMedium,
                            color = tokens.accent
                        )
                    }
                }
            }

            if (gt.hashtagPerformance.isNotEmpty()) {
                Spacer(modifier = Modifier.height(10.dp))
                Text("Personal Hashtags", style = MaterialTheme.typography.labelLarge, color = tokens.primary)
                Spacer(modifier = Modifier.height(6.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    gt.hashtagPerformance.forEach { tag ->
                        Surface(shape = tokens.pillShape, color = tokens.surfaceVariant) {
                            Text(
                                text = "${tag.tagName} · ${FormatUtils.formatListeningTime(tag.totalMs)} (${String.format(Locale.US, "%.0f%%", tag.completionRatePercent)})",
                                style = MaterialTheme.typography.labelSmall,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }

            if (gt.firstExploredGenres.isNotEmpty()) {
                Spacer(modifier = Modifier.height(10.dp))
                Text("First Explored Timeline", style = MaterialTheme.typography.labelLarge, color = tokens.primary)
                Spacer(modifier = Modifier.height(4.dp))
                gt.firstExploredGenres.take(5).forEach { fe ->
                    Text(
                        text = "${fe.genreName} — ${dateFmt.format(Date(fe.firstPlayedMs))}",
                        style = MaterialTheme.typography.labelSmall,
                        color = tokens.mutedText
                    )
                }
            }
        }
    }

    item(key = "disc_personal_discovery_card") {
        val tokens = LocalPersonalThemeTokens.current
        ThemedCard(modifier = Modifier.testTag("stats_personal_discovery_card")) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Explore, contentDescription = null, tint = tokens.accent)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Personal Discovery & Dormant Revivals", style = MaterialTheme.typography.titleMedium)
            }
            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                MiniStatBox("New Tracks", "${disc.firstQualifiedTracksCount}", Modifier.weight(1f))
                MiniStatBox("New Artists", "${disc.firstQualifiedArtistsCount}", Modifier.weight(1f))
                MiniStatBox("Fav Conversion", String.format(Locale.US, "%.0f%%", disc.discoveredToFavoritePercent), Modifier.weight(1f))
            }

            if (disc.sourceBreakdown.isNotEmpty()) {
                Spacer(modifier = Modifier.height(10.dp))
                Text("How Tracks Were Discovered", style = MaterialTheme.typography.labelLarge, color = tokens.primary)
                Spacer(modifier = Modifier.height(4.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    disc.sourceBreakdown.forEach { src ->
                        Surface(shape = tokens.pillShape, color = tokens.surfaceVariant) {
                            Text(
                                text = "${src.label}: ${src.discoveredCount}",
                                style = MaterialTheme.typography.labelSmall,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }

            if (disc.monthlyDiscoveryRate.isNotEmpty()) {
                Spacer(modifier = Modifier.height(10.dp))
                Text("Monthly Discovery Pace", style = MaterialTheme.typography.labelLarge, color = tokens.primary)
                Spacer(modifier = Modifier.height(4.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    disc.monthlyDiscoveryRate.forEach { pt ->
                        Surface(shape = tokens.pillShape, color = tokens.surfaceVariant) {
                            Text(
                                text = "${pt.label}: +${pt.newTracksCount}",
                                style = MaterialTheme.typography.labelSmall,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }
        }
    }

    if (disc.dormantRevivals.isNotEmpty()) {
        item(key = "disc_revivals_header") {
            val tokens = LocalPersonalThemeTokens.current
            Text(
                text = "Dormant Revivals (30+ Day Returns)",
                style = MaterialTheme.typography.titleMedium,
                color = tokens.onBackground
            )
        }
        items(
            items = disc.dormantRevivals,
            key = { "rev_${it.songId}_${it.songTitle}_${it.revivedAtMs}" }
        ) { rev ->
            val tokens = LocalPersonalThemeTokens.current
            ThemedCard(
                onClick = if (onOpenArtist != null && rev.artist.isNotBlank() && rev.artist != "Unknown Artist") {
                    { onOpenArtist(rev.artist) }
                } else null
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    ArtworkImage(artworkPath = rev.artworkPath, title = rev.songTitle, size = 42.dp)
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(rev.songTitle, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(rev.artist, style = MaterialTheme.typography.bodySmall, color = tokens.mutedText, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Surface(shape = tokens.pillShape, color = tokens.surfaceVariant) {
                        Text(
                            text = "${rev.dormantGapDays}d gap",
                            style = MaterialTheme.typography.labelSmall,
                            color = tokens.accent,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
fun LazyListScope.comparisonsItems(
    comparison: ComparisonResult,
    selectedPreset: ComparisonPreset,
    onSelectPreset: (ComparisonPreset) -> Unit,
    onOpenArtist: ((String) -> Unit)? = null
) {
    item(key = "cmp_preset_picker") {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            ComparisonPreset.entries.forEach { preset ->
                FilterChip(
                    selected = selectedPreset == preset,
                    onClick = { onSelectPreset(preset) },
                    label = { Text(preset.label) },
                    modifier = Modifier.testTag("cmp_preset_${preset.name.lowercase()}")
                )
            }
        }
    }

    if (comparison.currentTotalMs == 0L && comparison.previousTotalMs == 0L) {
        item {
            EmptyStateCard(
                title = "No sessions in comparison periods",
                subtitle = "Play songs across different days or weeks to compare listening trends safely."
            )
        }
        return
    }

    item(key = "cmp_headline_card") {
        val tokens = LocalPersonalThemeTokens.current
        ThemedCard(modifier = Modifier.testTag("stats_comparison_headline_card")) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.AutoMirrored.Filled.CompareArrows, contentDescription = null, tint = tokens.primary)
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "${comparison.currentPeriodLabel} vs ${comparison.previousPeriodLabel}",
                    style = MaterialTheme.typography.titleMedium
                )
            }
            Spacer(modifier = Modifier.height(10.dp))

            val timeDeltaLabel = formatDeltaText(
                comparison.listeningTimeDeltaPercent,
                isNew = comparison.previousTotalMs == 0L && comparison.currentTotalMs > 0L
            )
            val playsDeltaLabel = formatDeltaText(
                comparison.qualifiedPlaysDeltaPercent,
                isNew = comparison.previousQualifiedPlays == 0 && comparison.currentQualifiedPlays > 0
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                MiniStatBox(
                    label = "Listening Time",
                    value = "${FormatUtils.formatListeningTime(comparison.currentTotalMs)} ($timeDeltaLabel)",
                    modifier = Modifier.weight(1f)
                )
                MiniStatBox(
                    label = "Qualified Plays",
                    value = "${comparison.currentQualifiedPlays} ($playsDeltaLabel)",
                    modifier = Modifier.weight(1f)
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = String.format(
                    Locale.US,
                    "Completion: %.0f%% vs %.0f%% (%+.1f pts) · Skip rate: %.0f%% vs %.0f%% (%+.1f pts)",
                    comparison.currentCompletionPercent,
                    comparison.previousCompletionPercent,
                    comparison.completionShiftPoints,
                    comparison.currentSkipPercent,
                    comparison.previousSkipPercent,
                    comparison.skipShiftPoints
                ),
                style = MaterialTheme.typography.bodySmall,
                color = tokens.onSurface
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Avg session: ${comparison.currentAvgSessionSec}s vs ${comparison.previousAvgSessionSec}s · Peak daypart: ${comparison.currentDominantDaypart} (was ${comparison.previousDominantDaypart})",
                style = MaterialTheme.typography.labelSmall,
                color = tokens.mutedText
            )
        }
    }

    if (comparison.topGainers.isNotEmpty()) {
        item(key = "cmp_gainers_card") {
            DeltaGroupCard(
                title = "Top Artist Gainers",
                items = comparison.topGainers,
                onOpenArtist = onOpenArtist
            )
        }
    }

    if (comparison.topDecliners.isNotEmpty()) {
        item(key = "cmp_decliners_card") {
            DeltaGroupCard(
                title = "Top Artist Decliners",
                items = comparison.topDecliners,
                onOpenArtist = onOpenArtist
            )
        }
    }

    if (comparison.genreGainers.isNotEmpty()) {
        item(key = "cmp_genres_card") {
            DeltaGroupCard(
                title = "Genre Shifts",
                items = comparison.genreGainers,
                onOpenArtist = null
            )
        }
    }

    if (comparison.newcomers.isNotEmpty() || comparison.dropouts.isNotEmpty()) {
        item(key = "cmp_roster_changes") {
            val tokens = LocalPersonalThemeTokens.current
            ThemedCard {
                if (comparison.newcomers.isNotEmpty()) {
                    Text("Newcomers", style = MaterialTheme.typography.titleSmall, color = tokens.primary)
                    Spacer(modifier = Modifier.height(6.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        comparison.newcomers.forEach { name ->
                            Surface(
                                shape = tokens.pillShape,
                                color = tokens.surfaceVariant,
                                modifier = if (onOpenArtist != null) Modifier.clickable { onOpenArtist(name) } else Modifier
                            ) {
                                Text(name, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp))
                            }
                        }
                    }
                }
                if (comparison.dropouts.isNotEmpty()) {
                    if (comparison.newcomers.isNotEmpty()) Spacer(modifier = Modifier.height(10.dp))
                    Text("Took a Break", style = MaterialTheme.typography.titleSmall, color = tokens.mutedText)
                    Spacer(modifier = Modifier.height(6.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        comparison.dropouts.forEach { name ->
                            Surface(
                                shape = tokens.pillShape,
                                color = tokens.surfaceVariant,
                                modifier = if (onOpenArtist != null) Modifier.clickable { onOpenArtist(name) } else Modifier
                            ) {
                                Text(name, style = MaterialTheme.typography.labelSmall, color = tokens.mutedText, modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DeltaGroupCard(
    title: String,
    items: List<ComparisonDeltaItem>,
    onOpenArtist: ((String) -> Unit)?
) {
    val tokens = LocalPersonalThemeTokens.current
    ThemedCard {
        Text(title, style = MaterialTheme.typography.titleMedium)
        Spacer(modifier = Modifier.height(8.dp))
        items.forEach { item ->
            val deltaLabel = formatDeltaText(item.percentDelta, item.isNew)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .let { m -> if (onOpenArtist != null) m.clickable { onOpenArtist(item.name) } else m }
                    .padding(vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(item.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        text = "${item.currentValueFormatted} vs ${item.previousValueFormatted}",
                        style = MaterialTheme.typography.labelSmall,
                        color = tokens.mutedText
                    )
                }
                Surface(shape = tokens.pillShape, color = tokens.surfaceVariant) {
                    Text(
                        text = deltaLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = when {
                            item.isNew -> tokens.accent
                            (item.percentDelta ?: 0.0) >= 0.0 -> tokens.primary
                            else -> tokens.mutedText
                        },
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun MiniStatBox(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    val tokens = LocalPersonalThemeTokens.current
    Surface(
        modifier = modifier,
        shape = tokens.cardShape,
        color = tokens.surfaceVariant
    ) {
        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = tokens.mutedText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.titleSmall,
                color = tokens.primary,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

private fun formatDeltaText(percentDelta: Double?, isNew: Boolean): String {
    if (isNew) return "New"
    if (percentDelta == null || !percentDelta.isFinite()) return "—"
    return if (abs(percentDelta) < 0.05) "0%" else String.format(Locale.US, "%+.0f%%", percentDelta)
}
