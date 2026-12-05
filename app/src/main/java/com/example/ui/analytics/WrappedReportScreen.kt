package com.example.ui.analytics

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.analytics.WrappedPeriod
import com.example.analytics.WrappedReport
import com.example.core.FormatUtils
import com.example.ui.components.ArtworkImage
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.ThemedCard
import com.example.ui.theme.LocalPersonalThemeTokens

@Composable
fun WrappedReportScreen(
    viewModel: AnalyticsViewModel,
    onBack: () -> Unit
) {
    val report by viewModel.wrappedReport.collectAsStateWithLifecycle()
    val period by viewModel.wrappedPeriod.collectAsStateWithLifecycle()
    val tokens = LocalPersonalThemeTokens.current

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

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = tokens.screenPadding),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            WrappedPeriod.entries.forEach { opt ->
                FilterChip(
                    selected = period == opt,
                    onClick = { viewModel.refreshWrappedReport(opt) },
                    label = { Text(opt.label) }
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        val current = report
        if (current == null || !current.hasData) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(tokens.screenPadding),
                contentAlignment = Alignment.Center
            ) {
                EmptyStateCard(
                    title = "No Wrapped data for ${period.label} yet",
                    subtitle = "Listen to tracks from your library—your report is generated strictly from real listening sessions."
                )
            }
        } else {
            val pagerState = rememberPagerState(pageCount = { 4 })
            HorizontalPager(
                state = pagerState,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) { page ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = tokens.screenPadding, vertical = 8.dp)
                ) {
                    when (page) {
                        0 -> WrappedOverviewSlide(current)
                        1 -> WrappedRhythmSlide(current)
                        2 -> WrappedTopSongsSlide(current)
                        else -> WrappedTopArtistsAndTagsSlide(current)
                    }
                }
            }

            // Page indicator dots
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 16.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                repeat(4) { idx ->
                    val active = pagerState.currentPage == idx
                    Box(
                        modifier = Modifier
                            .padding(horizontal = 5.dp)
                            .size(if (active) 10.dp else 7.dp)
                            .clip(CircleShape)
                            .background(if (active) tokens.primary else tokens.mutedText.copy(alpha = 0.35f))
                    )
                }
            }
        }
    }
}

@Composable
private fun WrappedOverviewSlide(report: WrappedReport) {
    val tokens = LocalPersonalThemeTokens.current
    Surface(
        modifier = Modifier.fillMaxSize(),
        shape = tokens.cardShape,
        color = tokens.surface
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            Image(
                painter = painterResource(id = R.drawable.img_wrapped_hero),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(210.dp)
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(210.dp)
                    .background(
                        Brush.verticalGradient(
                            listOf(Color.Transparent, tokens.surface)
                        )
                    )
            )
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(22.dp),
                verticalArrangement = Arrangement.Bottom
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = tokens.primary)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = report.period.label.uppercase(),
                        style = MaterialTheme.typography.labelLarge,
                        color = tokens.primary
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = FormatUtils.formatListeningTime(report.totalListenedMs),
                    style = MaterialTheme.typography.displayLarge,
                    color = tokens.onSurface,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "of real offline listening across ${report.uniqueSongs} unique songs & ${report.uniqueArtists} artists.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = tokens.mutedText
                )
                Spacer(modifier = Modifier.height(22.dp))
                ThemedCard(containerColor = tokens.surfaceVariant) {
                    Text("LISTENER ARCHETYPE", style = MaterialTheme.typography.labelSmall, color = tokens.accent)
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(report.listenerArchetype, style = MaterialTheme.typography.headlineMedium, color = tokens.onSurface)
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(report.archetypeReason, style = MaterialTheme.typography.bodySmall, color = tokens.mutedText)
                }
            }
        }
    }
}

@Composable
private fun WrappedRhythmSlide(report: WrappedReport) {
    val tokens = LocalPersonalThemeTokens.current
    ThemedCard(
        modifier = Modifier.fillMaxSize(),
        containerColor = tokens.surfaceVariant
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(8.dp),
            verticalArrangement = Arrangement.SpaceEvenly
        ) {
            Text(
                text = "Your Listening Rhythm",
                style = MaterialTheme.typography.headlineLarge,
                color = tokens.onSurface
            )
            ThemedCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Schedule, contentDescription = null, tint = tokens.primary, modifier = Modifier.size(32.dp))
                    Spacer(modifier = Modifier.width(12.dp))
                    Column {
                        Text("PEAK TIME", style = MaterialTheme.typography.labelSmall, color = tokens.mutedText)
                        Text(report.peakTimeOfDayLabel, style = MaterialTheme.typography.titleLarge, color = tokens.primary)
                        Text(report.peakHourRange, style = MaterialTheme.typography.bodySmall, color = tokens.mutedText)
                    }
                }
            }
            ThemedCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.LocalFireDepartment, contentDescription = null, tint = tokens.accent, modifier = Modifier.size(32.dp))
                    Spacer(modifier = Modifier.width(12.dp))
                    Column {
                        Text("LONGEST STREAK", style = MaterialTheme.typography.labelSmall, color = tokens.mutedText)
                        Text("${report.longestStreakDays} consecutive day(s)", style = MaterialTheme.typography.titleLarge)
                    }
                }
            }
            ThemedCard {
                Text("TRACK COMPLETION", style = MaterialTheme.typography.labelSmall, color = tokens.mutedText)
                Text(
                    "${report.completionRatePercent}% finished",
                    style = MaterialTheme.typography.headlineMedium,
                    color = tokens.secondary
                )
                Text(
                    "${report.qualifiedPlays} qualified plays recorded",
                    style = MaterialTheme.typography.bodySmall,
                    color = tokens.mutedText
                )
            }
        }
    }
}

@Composable
private fun WrappedTopSongsSlide(report: WrappedReport) {
    val tokens = LocalPersonalThemeTokens.current
    ThemedCard(modifier = Modifier.fillMaxSize()) {
        Text("Your Top Tracks", style = MaterialTheme.typography.headlineLarge, color = tokens.primary)
        Spacer(modifier = Modifier.height(14.dp))
        report.topSongs.forEachIndexed { idx, song ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${idx + 1}",
                    style = MaterialTheme.typography.headlineMedium,
                    color = if (idx == 0) tokens.primary else tokens.mutedText,
                    modifier = Modifier.width(34.dp)
                )
                ArtworkImage(artworkPath = song.artworkPath, title = song.name, size = 50.dp)
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(song.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(song.subtitle, style = MaterialTheme.typography.bodySmall, color = tokens.mutedText, maxLines = 1)
                }
                Text(
                    text = FormatUtils.formatListeningTime(song.totalMs),
                    style = MaterialTheme.typography.labelLarge,
                    color = tokens.primary
                )
            }
        }
    }
}

@Composable
private fun WrappedTopArtistsAndTagsSlide(report: WrappedReport) {
    val tokens = LocalPersonalThemeTokens.current
    ThemedCard(modifier = Modifier.fillMaxSize(), containerColor = tokens.surfaceVariant) {
        Text("Artists & Vibes", style = MaterialTheme.typography.headlineLarge, color = tokens.onSurface)
        Spacer(modifier = Modifier.height(12.dp))
        report.topGenre?.let { genre ->
            ThemedCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.MusicNote, contentDescription = null, tint = tokens.accent)
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text("TOP GENRE", style = MaterialTheme.typography.labelSmall, color = tokens.mutedText)
                        Text(genre, style = MaterialTheme.typography.titleLarge, color = tokens.primary)
                    }
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
        }
        if (report.topArtists.isNotEmpty()) {
            Text("Top Artists", style = MaterialTheme.typography.titleMedium)
            Spacer(modifier = Modifier.height(6.dp))
            report.topArtists.take(3).forEachIndexed { idx, artist ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("#${idx + 1} ${artist.name}", style = MaterialTheme.typography.bodyLarge)
                    Text(FormatUtils.formatListeningTime(artist.totalMs), color = tokens.primary)
                }
            }
        }
        if (report.topAlbums.isNotEmpty()) {
            Spacer(modifier = Modifier.height(10.dp))
            Text("Top Albums", style = MaterialTheme.typography.titleMedium)
            Spacer(modifier = Modifier.height(4.dp))
            report.topAlbums.take(3).forEachIndexed { idx, album ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 3.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        "#${idx + 1} ${album.name}",
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Text(FormatUtils.formatListeningTime(album.totalMs), color = tokens.secondary)
                }
            }
        }
        if (report.topTags.isNotEmpty()) {
            Spacer(modifier = Modifier.height(12.dp))
            Text("Top Hashtags", style = MaterialTheme.typography.titleMedium)
            Spacer(modifier = Modifier.height(6.dp))
            report.topTags.take(4).forEach { tag ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 3.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(tag.name, style = MaterialTheme.typography.bodyMedium, color = tokens.accent)
                    Text("${tag.playCount} plays", style = MaterialTheme.typography.bodySmall, color = tokens.mutedText)
                }
            }
        }
    }
}
