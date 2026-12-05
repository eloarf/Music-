package com.example.ui.analytics

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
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
import com.example.ui.components.ArtworkImage
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.ThemedCard
import com.example.ui.theme.LocalPersonalThemeTokens

@Composable
fun StatisticsScreen(
    viewModel: AnalyticsViewModel,
    onOpenWrapped: () -> Unit
) {
    val stats by viewModel.statsState.collectAsStateWithLifecycle()
    val window by viewModel.selectedWindow.collectAsStateWithLifecycle()
    val tokens = LocalPersonalThemeTokens.current

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(tokens.background),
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
            }
        }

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
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.horizontalGradient(
                                    listOf(
                                        Color.Black.copy(alpha = 0.78f),
                                        Color.Black.copy(alpha = 0.35f)
                                    )
                                )
                            )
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
            if (stats.topSongs.isNotEmpty()) {
                item {
                    Text(
                        text = "Top Tracks",
                        style = MaterialTheme.typography.titleLarge,
                        color = tokens.onBackground
                    )
                }
                itemsIndexed(stats.topSongs) { index, top ->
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
                items(stats.topArtists, key = { it.name }) { artist ->
                    ThemedCard {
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

            if (stats.topGenres.isNotEmpty()) {
                item {
                    Text(
                        text = "Genres Breakdown",
                        style = MaterialTheme.typography.titleLarge,
                        color = tokens.onBackground
                    )
                }
                items(stats.topGenres, key = { it.name }) { genre ->
                    ThemedCard {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(genre.name, style = MaterialTheme.typography.titleSmall)
                            Text(
                                "${genre.playCount} sessions · ${FormatUtils.formatListeningTime(genre.totalMs)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = tokens.mutedText
                            )
                        }
                    }
                }
            }
        }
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
