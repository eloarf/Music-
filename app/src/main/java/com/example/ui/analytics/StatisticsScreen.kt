package com.example.ui.analytics

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ShowChart
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.core.FormatUtils
import com.example.data.model.DailyStatPoint
import com.example.data.model.GenreAnalyticsStat
import com.example.data.model.GenrePeriodDistribution
import com.example.data.model.GenreTrendSeries
import com.example.ui.components.ArtworkImage
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.ThemedCard
import com.example.ui.theme.LocalPersonalThemeTokens
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

private enum class GenreDistributionGranularity(val label: String) {
    MONTHLY("Monthly"),
    YEARLY("Yearly")
}

private enum class StatsSubTab(val label: String) {
    OVERVIEW("Overview"),
    BEHAVIOUR("Behaviour & Routine"),
    DISCOVERY("Discovery & Genres"),
    COMPARISONS("Comparisons")
}

@Composable
fun StatisticsScreen(
    viewModel: AnalyticsViewModel,
    onOpenWrapped: () -> Unit,
    onOpenArtist: ((String) -> Unit)? = null,
    onOpenAlbum: ((String, String) -> Unit)? = null
) {
    val stats by viewModel.statsState.collectAsStateWithLifecycle()
    val deepReport by viewModel.deepReportState.collectAsStateWithLifecycle()
    val comparison by viewModel.comparisonState.collectAsStateWithLifecycle()
    val selectedPreset by viewModel.selectedComparisonPreset.collectAsStateWithLifecycle()
    val window by viewModel.selectedWindow.collectAsStateWithLifecycle()
    val tokens = LocalPersonalThemeTokens.current
    var activeSubTab by rememberSaveable { mutableStateOf(StatsSubTab.OVERVIEW) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(tokens.background)
            .statusBarsPadding(),
        contentPadding = PaddingValues(
            start = tokens.screenPadding,
            end = tokens.screenPadding,
            top = 14.dp,
            bottom = 110.dp
        ),
        verticalArrangement = Arrangement.spacedBy(tokens.sectionSpacing)
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Listening Statistics",
                    style = MaterialTheme.typography.headlineMedium,
                    color = tokens.onBackground
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StatsWindow.entries.forEach { opt ->
                        FilterChip(
                            selected = window == opt,
                            onClick = { viewModel.selectWindow(opt) },
                            label = { Text(opt.label) },
                            modifier = Modifier.testTag("stats_window_${opt.name.lowercase()}")
                        )
                    }
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    StatsSubTab.entries.forEach { tab ->
                        FilterChip(
                            selected = activeSubTab == tab,
                            onClick = { activeSubTab = tab },
                            label = { Text(tab.label) },
                            modifier = Modifier.testTag("stats_subtab_${tab.name.lowercase()}")
                        )
                    }
                }
            }
        }

        if (activeSubTab == StatsSubTab.BEHAVIOUR) {
            behaviourAndRoutineItems(deepReport)
        } else if (activeSubTab == StatsSubTab.DISCOVERY) {
            discoveryAndGenresItems(
                report = deepReport,
                onOpenAlbum = onOpenAlbum,
                onOpenArtist = onOpenArtist
            )
        } else if (activeSubTab == StatsSubTab.COMPARISONS) {
            comparisonsItems(
                comparison = comparison,
                selectedPreset = selectedPreset,
                onSelectPreset = { viewModel.selectComparisonPreset(it) },
                onOpenArtist = onOpenArtist
            )
        } else {

        // Wrapped CTA Banner
        item {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onOpenWrapped)
                    .testTag("stats_open_wrapped_card"),
                shape = tokens.cardShape,
                color = tokens.surface
            ) {
                Box(modifier = Modifier.height(144.dp)) {
                    Image(
                        painter = painterResource(id = R.drawable.img_wrapped_hero),
                        contentDescription = "Personal Wrapped Report artwork",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                    val ctaOverlayBrush = remember {
                        Brush.horizontalGradient(
                            listOf(
                                Color.Black.copy(alpha = 0.78f),
                                Color.Black.copy(alpha = 0.35f)
                            )
                        )
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(ctaOverlayBrush)
                    )
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.AutoAwesome,
                                contentDescription = null,
                                tint = tokens.secondary
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "PERSONAL WRAPPED",
                                style = MaterialTheme.typography.labelMedium,
                                color = tokens.secondary,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Text(
                            text = "Explore your listening story, top tracks, peak hours & streak",
                            style = MaterialTheme.typography.titleMedium,
                            color = Color.White
                        )
                        Button(
                            onClick = onOpenWrapped,
                            shape = tokens.pillShape,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = tokens.primary,
                                contentColor = tokens.onPrimary
                            )
                        ) {
                            Text("Open Report")
                        }
                    }
                }
            }
        }

        // Metrics Grid
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    StatMetricCard(
                        label = "Listened",
                        value = FormatUtils.formatListeningTime(stats.totalListenedMs),
                        modifier = Modifier.weight(1f)
                    )
                    StatMetricCard(
                        label = "Qualified Plays",
                        value = "${stats.qualifiedPlays}",
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    StatMetricCard(
                        label = "Unique Tracks",
                        value = "${stats.uniqueSongs}",
                        modifier = Modifier.weight(1f)
                    )
                    StatMetricCard(
                        label = "Streak",
                        value = "${stats.currentStreakDays}d",
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        // 7-Day Activity Bar Chart
        item {
            ThemedCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.BarChart, contentDescription = null, tint = tokens.primary)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Last 7 Days Activity", style = MaterialTheme.typography.titleMedium)
                }
                Spacer(modifier = Modifier.height(14.dp))
                WeeklyActivityChart(points = stats.dailyBars)
            }
        }

        if (stats.totalSessions == 0) {
            item {
                EmptyStateCard(
                    title = "No listening sessions recorded yet",
                    subtitle = "Play songs from your local library—your real listening minutes, completion rates, and favorites will appear here."
                )
            }
        } else {
            item {
                HourlyHistogramCard(hourlyMinutes = stats.hourlyMinutes)
            }
            item {
                WeekdayListeningCard(weekdayMinutes = stats.weekdayMinutes)
            }
            if (stats.topSongs.isNotEmpty()) {
                item {
                    Text(
                        text = "Top Tracks",
                        style = MaterialTheme.typography.titleLarge,
                        color = tokens.onBackground
                    )
                }
                itemsIndexed(
                    items = stats.topSongs,
                    key = { index, top -> top.songId ?: "s_${index}_${top.name}" },
                    contentType = { _, _ -> "top_song" }
                ) { index, top ->
                    ThemedCard(
                        onClick = { top.songId?.let { viewModel.playSongById(it) } }
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = "#${index + 1}",
                                style = MaterialTheme.typography.titleMedium,
                                color = tokens.primary,
                                modifier = Modifier.width(34.dp)
                            )
                            ArtworkImage(
                                artworkPath = top.artworkPath,
                                title = top.name,
                                size = 44.dp
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = top.name,
                                    style = MaterialTheme.typography.titleSmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${top.subtitle} · ${top.playCount} plays",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = tokens.mutedText,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Text(
                                text = FormatUtils.formatListeningTime(top.totalMs),
                                style = MaterialTheme.typography.labelLarge,
                                color = tokens.primary
                            )
                            if (top.songId != null) {
                                Icon(
                                    imageVector = Icons.Default.PlayArrow,
                                    contentDescription = "Play ${top.name}",
                                    tint = tokens.mutedText,
                                    modifier = Modifier.padding(start = 6.dp)
                                )
                            }
                        }
                    }
                }
            }

            if (stats.topArtists.isNotEmpty()) {
                item {
                    Text(
                        text = "Top Artists",
                        style = MaterialTheme.typography.titleLarge,
                        color = tokens.onBackground
                    )
                }
                items(
                    items = stats.topArtists,
                    key = { it.name },
                    contentType = { "top_artist" }
                ) { artist ->
                    ThemedCard(
                        onClick = onOpenArtist?.let { fn -> { fn(artist.name) } }
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(artist.name, style = MaterialTheme.typography.titleSmall)
                                Text(
                                    "${artist.subtitle} · ${artist.playCount} sessions",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = tokens.mutedText
                                )
                            }
                            Text(
                                FormatUtils.formatListeningTime(artist.totalMs),
                                style = MaterialTheme.typography.labelLarge,
                                color = tokens.accent
                            )
                        }
                    }
                }
            }

            if (stats.topAlbums.isNotEmpty()) {
                item {
                    Text(
                        text = "Most Played Albums",
                        style = MaterialTheme.typography.titleLarge,
                        color = tokens.onBackground,
                        modifier = Modifier.testTag("stats_top_albums_header")
                    )
                }
                items(
                    items = stats.topAlbums,
                    key = { "album_${it.name}" },
                    contentType = { "top_album" }
                ) { album ->
                    val artistPart = album.subtitle.substringBefore(" · ").ifBlank { "Unknown Artist" }
                    ThemedCard(
                        onClick = onOpenAlbum?.let { fn -> { fn(album.name, artistPart) } }
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            ArtworkImage(
                                artworkPath = album.artworkPath,
                                title = album.name,
                                size = 44.dp
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = album.name,
                                    style = MaterialTheme.typography.titleSmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${album.subtitle} · ${album.playCount} plays",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = tokens.mutedText,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Text(
                                text = FormatUtils.formatListeningTime(album.totalMs),
                                style = MaterialTheme.typography.labelLarge,
                                color = tokens.primary
                            )
                        }
                    }
                }
            }

            if (stats.genreBreakdown.isNotEmpty()) {
                item {
                    Column(
                        modifier = Modifier.testTag("stats_genre_breakdown_section"),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = "Genre Breakdown",
                            style = MaterialTheme.typography.titleLarge,
                            color = tokens.onBackground
                        )
                        Text(
                            text = "Multi-genre songs divide time evenly across genres so totals never double-count.",
                            style = MaterialTheme.typography.bodySmall,
                            color = tokens.mutedText
                        )
                    }
                }
                items(
                    items = stats.genreBreakdown,
                    key = { "${it.isUnclassified}_${it.name}" },
                    contentType = { "genre_breakdown" }
                ) { genre ->
                    GenreBreakdownCard(genre = genre)
                }
            }

            if (stats.genreTrends.isNotEmpty() && stats.genreTrendLabels.isNotEmpty()) {
                item {
                    GenreTrendsCard(
                        labels = stats.genreTrendLabels,
                        seriesList = stats.genreTrends
                    )
                }
            }

            if (stats.monthlyGenreDistributions.isNotEmpty() || stats.yearlyGenreDistributions.isNotEmpty()) {
                item {
                    GenrePeriodDistributionCard(
                        monthly = stats.monthlyGenreDistributions,
                        yearly = stats.yearlyGenreDistributions
                    )
                }
            }
        }
        }
    }
}

@Composable
private fun GenreBreakdownCard(genre: GenreAnalyticsStat) {
    val tokens = LocalPersonalThemeTokens.current
    val accentColor = if (genre.isUnclassified) tokens.mutedText else Color(genre.colorHex)
    val fraction = (genre.percentage / 100.0).toFloat().coerceIn(0f, 1f)
    val sessionsFormatted = formatAttributedSessions(genre.attributedSessions)

    ThemedCard {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(10.dp)
                            .clip(CircleShape)
                            .background(accentColor)
                    )
                    Text(
                        text = genre.name,
                        style = MaterialTheme.typography.titleSmall,
                        color = tokens.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (genre.isUnclassified) {
                        Surface(
                            shape = tokens.pillShape,
                            color = tokens.surfaceVariant
                        ) {
                            Text(
                                text = "Analytics only",
                                style = MaterialTheme.typography.labelSmall,
                                color = tokens.mutedText,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.width(8.dp))
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = FormatUtils.formatListeningTime(genre.totalMs),
                        style = MaterialTheme.typography.labelLarge,
                        color = if (genre.isUnclassified) tokens.mutedText else accentColor,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = String.format(Locale.US, "%.1f%%", genre.percentage),
                        style = MaterialTheme.typography.labelSmall,
                        color = tokens.mutedText
                    )
                }
            }

            // Proportional bar
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(tokens.onSurface.copy(alpha = 0.08f))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(fraction.coerceAtLeast(0.02f))
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(4.dp))
                        .background(accentColor)
                )
            }

            val detailText = if (genre.isUnclassified) {
                "$sessionsFormatted sessions · ${genre.uniqueSongCount} unassigned track(s)"
            } else {
                "$sessionsFormatted attributed sessions · ${genre.uniqueSongCount} track(s)"
            }
            Text(
                text = detailText,
                style = MaterialTheme.typography.bodySmall,
                color = tokens.mutedText
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GenreTrendsCard(
    labels: List<String>,
    seriesList: List<GenreTrendSeries>
) {
    val tokens = LocalPersonalThemeTokens.current
    val maxMs = (seriesList.flatMap { it.points }.maxOfOrNull { it.totalMs } ?: 0L)
        .coerceAtLeast(60_000L)

    ThemedCard(modifier = Modifier.testTag("stats_genre_trends_card")) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.AutoMirrored.Filled.ShowChart, contentDescription = null, tint = tokens.primary)
            Spacer(modifier = Modifier.width(8.dp))
            Column {
                Text("Genre Trends Over Time", style = MaterialTheme.typography.titleMedium)
                Text(
                    text = "Monthly listening share across top genres (last ${labels.size} months)",
                    style = MaterialTheme.typography.bodySmall,
                    color = tokens.mutedText
                )
            }
        }
        Spacer(modifier = Modifier.height(14.dp))

        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(156.dp)
        ) {
            val gridSteps = 3
            for (step in 0..gridSteps) {
                val y = size.height * (step.toFloat() / gridSteps)
                drawLine(
                    color = tokens.onSurface.copy(alpha = 0.08f),
                    start = Offset(0f, y),
                    end = Offset(size.width, y),
                    strokeWidth = 1.dp.toPx()
                )
            }

            val count = labels.size.coerceAtLeast(1)
            val horizontalPad = 14.dp.toPx()
            val usableWidth = (size.width - horizontalPad * 2).coerceAtLeast(1f)

            seriesList.forEach { series ->
                val lineColor = if (series.isUnclassified) tokens.mutedText else Color(series.colorHex)
                val path = Path()
                val offsets = series.points.mapIndexed { idx, pt ->
                    val x = if (count == 1) {
                        size.width / 2f
                    } else {
                        horizontalPad + (idx.toFloat() / (count - 1)) * usableWidth
                    }
                    val ratio = (pt.totalMs.toFloat() / maxMs.toFloat()).coerceIn(0f, 1f)
                    val y = size.height - 8.dp.toPx() - ratio * (size.height - 16.dp.toPx())
                    Offset(x, y)
                }

                offsets.forEachIndexed { idx, offset ->
                    if (idx == 0) path.moveTo(offset.x, offset.y)
                    else path.lineTo(offset.x, offset.y)
                }

                if (offsets.size >= 2) {
                    drawPath(
                        path = path,
                        color = lineColor,
                        style = Stroke(
                            width = 2.6.dp.toPx(),
                            cap = StrokeCap.Round,
                            join = StrokeJoin.Round
                        )
                    )
                }

                offsets.forEach { offset ->
                    drawCircle(
                        color = lineColor,
                        radius = 4.dp.toPx(),
                        center = offset
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            labels.forEach { label ->
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = tokens.mutedText
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            seriesList.forEach { series ->
                val dotColor = if (series.isUnclassified) tokens.mutedText else Color(series.colorHex)
                val latestMs = series.points.lastOrNull()?.totalMs ?: 0L
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(9.dp)
                            .clip(CircleShape)
                            .background(dotColor)
                    )
                    Text(
                        text = "${series.genreName} (${FormatUtils.formatListeningTime(latestMs)})",
                        style = MaterialTheme.typography.labelSmall,
                        color = tokens.onSurface
                    )
                }
            }
        }
    }
}

@Composable
private fun GenrePeriodDistributionCard(
    monthly: List<GenrePeriodDistribution>,
    yearly: List<GenrePeriodDistribution>
) {
    val tokens = LocalPersonalThemeTokens.current
    var granularity by rememberSaveable { mutableStateOf(GenreDistributionGranularity.MONTHLY) }
    val periods = when (granularity) {
        GenreDistributionGranularity.MONTHLY -> monthly
        GenreDistributionGranularity.YEARLY -> yearly
    }
    var selectedPeriodKey by rememberSaveable(granularity) { mutableStateOf(periods.firstOrNull()?.periodKey.orEmpty()) }

    LaunchedEffect(periods) {
        if (periods.isNotEmpty() && periods.none { it.periodKey == selectedPeriodKey }) {
            selectedPeriodKey = periods.first().periodKey
        }
    }

    val selected = remember(periods, selectedPeriodKey) {
        periods.firstOrNull { it.periodKey == selectedPeriodKey } ?: periods.firstOrNull()
    }

    ThemedCard(modifier = Modifier.testTag("stats_genre_period_card")) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.CalendarMonth, contentDescription = null, tint = tokens.accent)
            Spacer(modifier = Modifier.width(8.dp))
            Text("Genre Distribution by Period", style = MaterialTheme.typography.titleMedium)
        }
        Spacer(modifier = Modifier.height(10.dp))

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            GenreDistributionGranularity.entries.forEach { option ->
                FilterChip(
                    selected = granularity == option,
                    onClick = { granularity = option },
                    label = { Text(option.label) },
                    modifier = Modifier.testTag("stats_genre_granularity_${option.name.lowercase()}")
                )
            }
        }

        if (periods.isNotEmpty()) {
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                periods.forEach { period ->
                    FilterChip(
                        selected = selected?.periodKey == period.periodKey,
                        onClick = { selectedPeriodKey = period.periodKey },
                        label = { Text(period.periodLabel) }
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))
        if (selected == null || selected.breakdown.isEmpty()) {
            Text(
                text = "No sessions recorded for this period yet.",
                style = MaterialTheme.typography.bodySmall,
                color = tokens.mutedText
            )
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = selected.periodLabel,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Total: ${FormatUtils.formatListeningTime(selected.totalMs)}",
                    style = MaterialTheme.typography.labelMedium,
                    color = tokens.primary
                )
            }
            Spacer(modifier = Modifier.height(10.dp))

            // Stacked distribution bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(10.dp)
                    .clip(RoundedCornerShape(5.dp))
                    .background(tokens.onSurface.copy(alpha = 0.08f))
            ) {
                selected.breakdown.forEach { stat ->
                    val weight = stat.percentage.toFloat().coerceAtLeast(0.5f)
                    val segColor = if (stat.isUnclassified) tokens.mutedText else Color(stat.colorHex)
                    Box(
                        modifier = Modifier
                            .weight(weight)
                            .fillMaxHeight()
                            .background(segColor)
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                selected.breakdown.forEach { stat ->
                    val dotColor = if (stat.isUnclassified) tokens.mutedText else Color(stat.colorHex)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(dotColor)
                            )
                            Text(
                                text = stat.name,
                                style = MaterialTheme.typography.bodySmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Text(
                            text = "${FormatUtils.formatListeningTime(stat.totalMs)} (${String.format(Locale.US, "%.1f%%", stat.percentage)})",
                            style = MaterialTheme.typography.labelMedium,
                            color = if (stat.isUnclassified) tokens.mutedText else tokens.onSurface
                        )
                    }
                }
            }
        }
    }
}

private fun formatAttributedSessions(value: Double): String {
    val roundedInt = value.roundToInt().toDouble()
    return if (abs(value - roundedInt) < 0.05) {
        roundedInt.toInt().toString()
    } else {
        String.format(Locale.US, "%.1f", value)
    }
}

@Composable
private fun StatMetricCard(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    val tokens = LocalPersonalThemeTokens.current
    ThemedCard(modifier = modifier) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = tokens.mutedText
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.headlineMedium,
            color = tokens.primary,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
private fun WeeklyActivityChart(points: List<DailyStatPoint>) {
    val tokens = LocalPersonalThemeTokens.current
    val maxMs = (points.maxOfOrNull { it.totalMs } ?: 0L).coerceAtLeast(60_000L)

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(128.dp)
        ) {
            val barCount = points.size.coerceAtLeast(1)
            val slotWidth = size.width / barCount
            val barWidth = (slotWidth * 0.52f).coerceAtMost(36.dp.toPx())

            points.forEachIndexed { index, pt ->
                val ratio = (pt.totalMs.toFloat() / maxMs.toFloat()).coerceIn(0f, 1f)
                val barHeight = (size.height * ratio).coerceAtLeast(6.dp.toPx())
                val left = index * slotWidth + (slotWidth - barWidth) / 2f
                val top = size.height - barHeight

                // Track background bar
                drawRoundRect(
                    color = tokens.onSurface.copy(alpha = 0.08f),
                    topLeft = Offset(left, 0f),
                    size = Size(barWidth, size.height),
                    cornerRadius = CornerRadius(10f, 10f)
                )

                // Active listening bar
                drawRoundRect(
                    color = if (pt.totalMs > 0L) tokens.primary else tokens.mutedText.copy(alpha = 0.25f),
                    topLeft = Offset(left, top),
                    size = Size(barWidth, barHeight),
                    cornerRadius = CornerRadius(10f, 10f)
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceAround
        ) {
            points.forEach { pt ->
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = pt.label,
                        style = MaterialTheme.typography.labelSmall,
                        color = tokens.mutedText
                    )
                    if (pt.totalMs > 0L) {
                        Text(
                            text = FormatUtils.formatListeningTime(pt.totalMs),
                            style = MaterialTheme.typography.labelSmall,
                            color = tokens.primary
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HourlyHistogramCard(hourlyMinutes: List<Long>) {
    val tokens = LocalPersonalThemeTokens.current
    val hours = if (hourlyMinutes.size == 24) hourlyMinutes else List(24) { hourlyMinutes.getOrElse(it) { 0L } }
    val peakHour = hours.indices.maxByOrNull { hours[it] } ?: 0
    val maxMin = (hours.maxOrNull() ?: 0L).coerceAtLeast(1L)

    ThemedCard(modifier = Modifier.testTag("stats_hour_histogram_card")) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Schedule, contentDescription = null, tint = tokens.primary)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Listening Hours (24h)", style = MaterialTheme.typography.titleMedium)
            }
            if ((hours.getOrNull(peakHour) ?: 0L) > 0L) {
                Surface(shape = tokens.pillShape, color = tokens.surfaceVariant) {
                    Text(
                        text = String.format(Locale.US, "Peak %02d:00", peakHour),
                        style = MaterialTheme.typography.labelSmall,
                        color = tokens.primary,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(12.dp))
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(96.dp)
        ) {
            val slotW = size.width / 24f
            val barW = (slotW * 0.65f).coerceAtLeast(3.dp.toPx())
            hours.forEachIndexed { hr, mins ->
                val ratio = (mins.toFloat() / maxMin.toFloat()).coerceIn(0f, 1f)
                val barH = if (mins > 0L) (size.height * ratio).coerceAtLeast(4.dp.toPx()) else 2.dp.toPx()
                val left = hr * slotW + (slotW - barW) / 2f
                drawRoundRect(
                    color = when {
                        mins <= 0L -> tokens.onSurface.copy(alpha = 0.08f)
                        hr == peakHour -> tokens.accent
                        else -> tokens.primary
                    },
                    topLeft = Offset(left, size.height - barH),
                    size = Size(barW, barH),
                    cornerRadius = CornerRadius(4f, 4f)
                )
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            listOf("0h", "6h", "12h", "18h", "23h").forEach { lbl ->
                Text(lbl, style = MaterialTheme.typography.labelSmall, color = tokens.mutedText)
            }
        }
    }
}

@Composable
private fun WeekdayListeningCard(weekdayMinutes: List<Long>) {
    val tokens = LocalPersonalThemeTokens.current
    val labels = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")
    val minsByDay = List(7) { idx -> weekdayMinutes.getOrElse(idx) { 0L } }
    val maxMin = (minsByDay.maxOrNull() ?: 0L).coerceAtLeast(1L)
    val peakIdx = minsByDay.indices.maxByOrNull { minsByDay[it] } ?: 0

    ThemedCard(modifier = Modifier.testTag("stats_weekday_chart_card")) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.CalendarMonth, contentDescription = null, tint = tokens.secondary)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Listening by Day of Week", style = MaterialTheme.typography.titleMedium)
            }
            if (minsByDay[peakIdx] > 0L) {
                Text(
                    text = "${labels[peakIdx]} top",
                    style = MaterialTheme.typography.labelSmall,
                    color = tokens.secondary
                )
            }
        }
        Spacer(modifier = Modifier.height(12.dp))
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(92.dp)
        ) {
            val slotW = size.width / 7f
            val barW = (slotW * 0.5f).coerceAtMost(32.dp.toPx())
            minsByDay.forEachIndexed { idx, mins ->
                val ratio = (mins.toFloat() / maxMin.toFloat()).coerceIn(0f, 1f)
                val barH = if (mins > 0L) (size.height * ratio).coerceAtLeast(5.dp.toPx()) else 2.dp.toPx()
                val left = idx * slotW + (slotW - barW) / 2f
                drawRoundRect(
                    color = tokens.onSurface.copy(alpha = 0.07f),
                    topLeft = Offset(left, 0f),
                    size = Size(barW, size.height),
                    cornerRadius = CornerRadius(8f, 8f)
                )
                drawRoundRect(
                    color = when {
                        mins <= 0L -> tokens.mutedText.copy(alpha = 0.25f)
                        idx == peakIdx -> tokens.secondary
                        else -> tokens.primary
                    },
                    topLeft = Offset(left, size.height - barH),
                    size = Size(barW, barH),
                    cornerRadius = CornerRadius(8f, 8f)
                )
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceAround
        ) {
            minsByDay.forEachIndexed { idx, mins ->
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(labels[idx], style = MaterialTheme.typography.labelSmall, color = tokens.mutedText)
                    if (mins > 0L) {
                        Text(
                            text = "${mins}m",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (idx == peakIdx) tokens.secondary else tokens.primary
                        )
                    }
                }
            }
        }
    }
}

