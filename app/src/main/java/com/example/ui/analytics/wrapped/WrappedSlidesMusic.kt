package com.example.ui.analytics.wrapped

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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.analytics.WrappedReport
import com.example.core.FormatUtils
import com.example.ui.components.ArtworkImage
import com.example.ui.components.ThemedCard
import com.example.ui.theme.LocalPersonalThemeTokens
import java.util.Locale

@Composable
fun WrappedArtistUniverseSlide(
    report: WrappedReport,
    onInspect: (WrappedDrilldownTarget) -> Unit
) {
    val tokens = LocalPersonalThemeTokens.current
    val universe = report.extended.artistUniverse

    ThemedCard(modifier = Modifier.fillMaxSize().testTag("wrapped_slide_artists")) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text("Artist Universe & Collabs", style = MaterialTheme.typography.headlineSmall)

            universe.collabOverlapDisclosure?.let { note ->
                ThemedCard(containerColor = tokens.primary.copy(alpha = 0.1f)) {
                    Text(note, style = MaterialTheme.typography.bodySmall)
                }
            }

            if (universe.mostConsistentArtist != null || universe.topCollabPair != null) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    universe.mostConsistentArtist?.let { cons ->
                        ThemedCard(
                            containerColor = tokens.surfaceVariant,
                            modifier = Modifier.weight(1f),
                            onClick = { onInspect(WrappedDrilldownTarget.Artist(cons)) }
                        ) {
                            Text("Most Consistent", style = MaterialTheme.typography.labelSmall, color = tokens.primary)
                            Text(cons.artistName, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("${cons.distinctWeeks}w · ${cons.distinctDays}d", style = MaterialTheme.typography.bodySmall, color = tokens.mutedText)
                        }
                    }
                    universe.topCollabPair?.let { pair ->
                        ThemedCard(containerColor = tokens.surfaceVariant, modifier = Modifier.weight(1f)) {
                            Text("Top Duo", style = MaterialTheme.typography.labelSmall, color = tokens.secondary)
                            Text("${pair.primaryArtist} × ${pair.partnerArtist}", style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("${pair.sessionCount} plays · ${pair.trackCount} tracks", style = MaterialTheme.typography.bodySmall, color = tokens.mutedText)
                        }
                    }
                }
            }

            universe.topArtists.forEach { artist ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(tokens.cardShape)
                        .background(tokens.surfaceVariant.copy(alpha = 0.55f))
                        .clickable { onInspect(WrappedDrilldownTarget.Artist(artist)) }
                        .padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "${if (artist.isTiedRank) "=" else ""}${artist.rank}",
                        style = MaterialTheme.typography.titleMedium,
                        color = tokens.primary,
                        modifier = Modifier.width(32.dp)
                    )
                    ArtworkImage(artworkPath = artist.artworkPath, title = artist.artistName, size = 40.dp)
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(artist.artistName, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            "${FormatUtils.formatListeningTime(artist.totalMs)} (${String.format(Locale.US, "%.1f", artist.timeSharePercent)}%) · ${artist.uniqueSongs} songs · ${artist.soloSessionsCount} solo / ${artist.collabSessionsCount} collab",
                            style = MaterialTheme.typography.bodySmall,
                            color = tokens.mutedText,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun WrappedAlbumObsessionSlide(
    report: WrappedReport,
    onInspect: (WrappedDrilldownTarget) -> Unit
) {
    val tokens = LocalPersonalThemeTokens.current
    val albums = report.extended.topAlbums

    ThemedCard(modifier = Modifier.fillMaxSize().testTag("wrapped_slide_albums")) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text("Album Depth & Full Runs", style = MaterialTheme.typography.headlineSmall)
            Text(
                "Shows how deeply you explored each album's tracklist and front-to-back sessions.",
                style = MaterialTheme.typography.bodySmall,
                color = tokens.mutedText
            )

            albums.forEach { alb ->
                ThemedCard(
                    containerColor = tokens.surfaceVariant,
                    onClick = { onInspect(WrappedDrilldownTarget.Album(alb)) }
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "${if (alb.isTiedRank) "=" else ""}#${alb.rank}",
                            style = MaterialTheme.typography.titleMedium,
                            color = tokens.primary,
                            modifier = Modifier.width(34.dp)
                        )
                        ArtworkImage(artworkPath = alb.artworkPath, title = alb.albumName, size = 44.dp)
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(alb.albumName, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("${alb.albumArtist} · ${FormatUtils.formatListeningTime(alb.totalMs)} (${String.format(Locale.US, "%.1f", alb.timeSharePercent)}%)", style = MaterialTheme.typography.bodySmall, color = tokens.mutedText, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    LinearProgressIndicator(
                        progress = { (alb.exploredPercent.toFloat() / 100f).coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth().height(5.dp).clip(tokens.pillShape),
                        color = tokens.primary,
                        trackColor = tokens.surface
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        "${alb.heardTracksCount}/${alb.libraryTracksCount} library tracks (${String.format(Locale.US, "%.0f", alb.exploredPercent)}% explored) · ${alb.frontToBackRunCount} front-to-back run(s)",
                        style = MaterialTheme.typography.labelSmall,
                        color = tokens.mutedText
                    )
                }
            }
        }
    }
}

@Composable
fun WrappedGenresAndShiftsSlide(
    report: WrappedReport,
    onInspect: (WrappedDrilldownTarget) -> Unit
) {
    val tokens = LocalPersonalThemeTokens.current
    val gu = report.extended.genreUniverse
    val monthlyTop = report.monthlyTopSongs

    ThemedCard(modifier = Modifier.fillMaxSize().testTag("wrapped_slide_genres")) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text("Genres & Monthly Shifts", style = MaterialTheme.typography.headlineSmall)

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StatMiniTile("Diversity Index", "${gu.diversityIndexScore}/100", Modifier.weight(1f))
                StatMiniTile("Unclassified", "${String.format(Locale.US, "%.1f", gu.unclassifiedPercent)}%", Modifier.weight(1f))
            }

            gu.stats.take(10).forEach { g ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(tokens.cardShape)
                        .clickable { onInspect(WrappedDrilldownTarget.Genre(g)) }
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(12.dp)
                            .clip(CircleShape)
                            .background(Color(g.colorHex.toInt()))
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(g.name, style = MaterialTheme.typography.titleSmall)
                            Text("${String.format(Locale.US, "%.1f", g.percentage)}% · ${FormatUtils.formatListeningTime(g.totalMs)}", style = MaterialTheme.typography.bodySmall, color = tokens.mutedText)
                        }
                        Spacer(modifier = Modifier.height(3.dp))
                        LinearProgressIndicator(
                            progress = { (g.percentage.toFloat() / 100f).coerceIn(0f, 1f) },
                            modifier = Modifier.fillMaxWidth().height(5.dp).clip(tokens.pillShape),
                            color = Color(g.colorHex.toInt()),
                            trackColor = tokens.surfaceVariant
                        )
                    }
                }
            }

            if (gu.monthlyLeaders.isNotEmpty()) {
                ThemedCard(containerColor = tokens.surfaceVariant) {
                    Text("Genre Shift by Month", style = MaterialTheme.typography.titleMedium, color = tokens.primary)
                    Spacer(modifier = Modifier.height(6.dp))
                    gu.monthlyLeaders.take(12).forEach { ml ->
                        Text(
                            "${ml.monthLabel}: ${ml.genreName} (${String.format(Locale.US, "%.0f", ml.sharePercent)}%)",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }

            if (monthlyTop.isNotEmpty()) {
                ThemedCard(containerColor = tokens.surfaceVariant) {
                    Text("Monthly #1 Track", style = MaterialTheme.typography.titleMedium, color = tokens.primary)
                    Spacer(modifier = Modifier.height(6.dp))
                    monthlyTop.forEach { m ->
                        val desc = if (m.songTitle != null) {
                            "${m.songTitle} (${m.playCount}x · ${FormatUtils.formatListeningTime(m.totalMs)})"
                        } else {
                            "No listening logged"
                        }
                        Text("${m.monthLabel}: $desc", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
    }
}

@Composable
fun WrappedSkipsAndLoyaltySlide(
    report: WrappedReport,
    onInspect: (WrappedDrilldownTarget) -> Unit
) {
    val tokens = LocalPersonalThemeTokens.current
    val sk = report.extended.skipDeepStats
    var tabIndex by remember { mutableIntStateOf(0) } // 0=Most Skipped Count, 1=Skip Rate, 2=Unskippable Gems, 3=Rarely Finished

    ThemedCard(modifier = Modifier.fillMaxSize().testTag("wrapped_slide_skips")) {
        Column(modifier = Modifier.fillMaxSize()) {
            Text("Skips vs Unskippable Gems", style = MaterialTheme.typography.headlineSmall)
            Spacer(modifier = Modifier.height(6.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StatMiniTile("Explicit Skips", "${sk.explicitSkipCount}", Modifier.weight(1f))
                StatMiniTile("Stops/Pause", "${sk.stopOrInterruptCount}", Modifier.weight(1f))
                StatMiniTile("<15s Early", "${sk.earlySkipsUnder15sCount}", Modifier.weight(1f))
            }
            sk.avgSkipPositionMs?.let { posMs ->
                Text(
                    "Avg skip position: ${FormatUtils.formatDuration(posMs)} (measured across ${sk.v9SkipPositionSampleCount} v9 skipped sessions)",
                    style = MaterialTheme.typography.labelSmall,
                    color = tokens.mutedText,
                    modifier = Modifier.padding(top = 6.dp)
                )
            }

            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf("Skipped", "Rate", "Gems", "Unfinished").forEachIndexed { idx, label ->
                    FilterChip(
                        selected = tabIndex == idx,
                        onClick = { tabIndex = idx },
                        label = { Text(label) }
                    )
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                when (tabIndex) {
                    0 -> sk.mostSkippedByCount.forEach { s ->
                        SkipRowCard(
                            title = s.title,
                            subtitle = "${s.artist} · ${s.explicitSkipCount} skips of ${s.attemptsCount} (${String.format(Locale.US, "%.0f", s.skipRatePercent)}%)",
                            onClick = { onInspect(WrappedDrilldownTarget.SkipTrack(s)) }
                        )
                    }
                    1 -> sk.mostSkippedByRate.forEach { s ->
                        SkipRowCard(
                            title = s.title,
                            subtitle = "${s.artist} · ${String.format(Locale.US, "%.0f", s.skipRatePercent)}% rate (${s.explicitSkipCount}/${s.attemptsCount})",
                            onClick = { onInspect(WrappedDrilldownTarget.SkipTrack(s)) }
                        )
                    }
                    2 -> sk.unskippableGems.forEach { g ->
                        SkipRowCard(
                            title = g.title,
                            subtitle = "${g.artist} · ${g.qualifiedPlays} plays · ${String.format(Locale.US, "%.0f", g.avgCompletionPercent)}% avg comp · ${g.explicitSkips} skips",
                            onClick = { onInspect(WrappedDrilldownTarget.Song(g)) }
                        )
                    }
                    else -> sk.startedRarelyFinished.forEach { s ->
                        SkipRowCard(
                            title = s.title,
                            subtitle = "${s.artist} · ${s.completedCount}/${s.attemptsCount} finished (${String.format(Locale.US, "%.0f", s.completionRatePercent)}%)",
                            onClick = { onInspect(WrappedDrilldownTarget.SkipTrack(s)) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SkipRowCard(title: String, subtitle: String, onClick: () -> Unit) {
    val tokens = LocalPersonalThemeTokens.current
    ThemedCard(containerColor = tokens.surfaceVariant, onClick = onClick) {
        Text(title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(subtitle, style = MaterialTheme.typography.bodySmall, color = tokens.mutedText, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}
