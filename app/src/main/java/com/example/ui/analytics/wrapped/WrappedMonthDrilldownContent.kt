package com.example.ui.analytics.wrapped

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.analytics.WrappedMonthlyMiniStat
import com.example.analytics.WrappedMonthlyStoryStat
import com.example.core.FormatUtils
import com.example.ui.components.ArtworkImage
import com.example.ui.components.ThemedCard
import com.example.ui.theme.LocalPersonalThemeTokens
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun MonthStoryDrilldownContent(
    month: WrappedMonthlyStoryStat,
    onPlaySong: (Long) -> Unit,
    onOpenArtist: (String) -> Unit,
    onOpenAlbum: (String, String) -> Unit,
    onOpenGenre: (Long) -> Unit,
    onDismiss: () -> Unit
) {
    val tokens = LocalPersonalThemeTokens.current

    Text("Monthly Story Chapter", style = MaterialTheme.typography.labelLarge, color = tokens.primary)
    Text(month.fullMonthLabel, style = MaterialTheme.typography.headlineSmall)
    if (month.hasData) {
        Text(
            text = "${month.hoursPart}h ${month.minutesPart}m (${String.format(Locale.US, "%.1f", month.timeShareOfPeriodPercent)}% of period) · ${month.activeDays}/${month.daysInMonth} active days",
            style = MaterialTheme.typography.bodyMedium,
            color = tokens.primary
        )
    }

    if (month.isIncompleteMonth && month.incompleteDisclosure != null) {
        ThemedCard(containerColor = tokens.primary.copy(alpha = 0.1f)) {
            Text(month.incompleteDisclosure, style = MaterialTheme.typography.bodySmall)
        }
    }

    HorizontalDivider()

    if (month.hasData) {
        DetailMetricRow("Listening time", FormatUtils.formatListeningTime(month.totalMs))
        DetailMetricRow("Plays breakdown", "${month.qualifiedPlays} qualified / ${month.attempts} attempts (${month.completedPlays} finished)")
        DetailMetricRow("Unique catalog", "${month.uniqueSongs} songs · ${month.uniqueArtists} artists · ${month.uniqueAlbums} albums")
        DetailMetricRow("Completion / Skip rate", "${String.format(Locale.US, "%.1f", month.completionRatePercent)}% comp · ${String.format(Locale.US, "%.1f", month.skipRatePercent)}% skip")
        DetailMetricRow("Avg session duration", FormatUtils.formatListeningTime(month.avgSessionMs))
        month.mostActiveHourLabel?.let { DetailMetricRow("Most active hour", it) }
        month.mostActiveWeekdayLabel?.let { DetailMetricRow("Most active weekday", it) }
        DetailMetricRow("Discovery & rediscovery", "${month.newDiscoveriesCount} first-time songs · ${month.rediscoveredSongsCount} rediscovered (≥30d gap)")

        month.topSongTitle?.let { title ->
            ThemedCard(containerColor = tokens.surfaceVariant) {
                Text("#1 Track of ${month.monthLabel}", style = MaterialTheme.typography.labelMedium, color = tokens.primary)
                Spacer(modifier = Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    ArtworkImage(artworkPath = month.topSongArtworkPath, title = title, size = 48.dp)
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            "${month.topSongArtist.orEmpty()} · ${month.topSongPlays}x · ${FormatUtils.formatListeningTime(month.topSongTotalMs)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = tokens.mutedText,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            month.topArtistName?.let { artist ->
                ThemedCard(
                    containerColor = tokens.surfaceVariant,
                    modifier = Modifier.weight(1f),
                    onClick = {
                        onDismiss()
                        onOpenArtist(artist)
                    }
                ) {
                    Text("#1 Artist", style = MaterialTheme.typography.labelSmall, color = tokens.primary)
                    Text(artist, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        "${FormatUtils.formatListeningTime(month.topArtistTotalMs)} (${String.format(Locale.US, "%.0f", month.topArtistSharePercent)}%)",
                        style = MaterialTheme.typography.labelSmall,
                        color = tokens.mutedText
                    )
                }
            }
            month.topAlbumName?.let { album ->
                ThemedCard(
                    containerColor = tokens.surfaceVariant,
                    modifier = Modifier.weight(1f),
                    onClick = {
                        val albumArtist = month.topAlbumArtist
                        if (!albumArtist.isNullOrBlank()) {
                            onDismiss()
                            onOpenAlbum(album, albumArtist)
                        }
                    }
                ) {
                    Text("#1 Album", style = MaterialTheme.typography.labelSmall, color = tokens.secondary)
                    Text(album, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        FormatUtils.formatListeningTime(month.topAlbumTotalMs),
                        style = MaterialTheme.typography.labelSmall,
                        color = tokens.mutedText
                    )
                }
            }
        }
    }

    month.deltaFromPrevious?.let { delta ->
        ThemedCard(containerColor = tokens.surfaceVariant) {
            Text(
                text = "Month-over-Month vs ${delta.previousMonthLabel}",
                style = MaterialTheme.typography.titleSmall,
                color = tokens.primary
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(delta.summaryHeadline, style = MaterialTheme.typography.bodySmall)
            if (delta.hasBaseline) {
                val timePct = delta.listeningTimeDeltaPercent?.let {
                    " (${if (it >= 0) "+" else ""}${String.format(Locale.US, "%.1f", it)}%)"
                }.orEmpty()
                val playsPct = delta.playsDeltaPercent?.let {
                    " (${if (it >= 0) "+" else ""}${String.format(Locale.US, "%.1f", it)}%)"
                }.orEmpty()
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Time: ${signedDuration(delta.listeningTimeDeltaMs)}$timePct · Plays: ${signedInt(delta.playsDelta)}$playsPct",
                    style = MaterialTheme.typography.labelSmall,
                    color = tokens.mutedText
                )
                Text(
                    text = "Unique songs: ${signedInt(delta.uniqueSongsDelta)} · Artists: ${signedInt(delta.artistDiversityDelta)} · Skip shift: ${if (delta.skipRateShiftPctPoints >= 0) "+" else ""}${String.format(Locale.US, "%.1f", delta.skipRateShiftPctPoints)} pts",
                    style = MaterialTheme.typography.labelSmall,
                    color = tokens.mutedText
                )
                if (delta.topArtistChanged && delta.previousTopArtist != null && delta.currentTopArtist != null) {
                    Text(
                        text = "Artist shift: ${delta.previousTopArtist} → ${delta.currentTopArtist}",
                        style = MaterialTheme.typography.labelSmall,
                        color = tokens.mutedText
                    )
                }
                if (delta.topGenreChanged && delta.previousTopGenre != null && delta.currentTopGenre != null) {
                    Text(
                        text = "Genre shift: ${delta.previousTopGenre} → ${delta.currentTopGenre}",
                        style = MaterialTheme.typography.labelSmall,
                        color = tokens.mutedText
                    )
                }
                if (delta.topSongChanged && delta.previousTopSong != null && delta.currentTopSong != null) {
                    Text(
                        text = "Track shift: ${delta.previousTopSong} → ${delta.currentTopSong}",
                        style = MaterialTheme.typography.labelSmall,
                        color = tokens.mutedText
                    )
                }
            }
            delta.disclosureNote?.let { note ->
                Spacer(modifier = Modifier.height(4.dp))
                Text(note, style = MaterialTheme.typography.labelSmall, color = tokens.mutedText)
            }
        }
    }

    if (month.genreBreakdown.isNotEmpty()) {
        ThemedCard(containerColor = tokens.surfaceVariant) {
            Text("Genre Distribution", style = MaterialTheme.typography.titleSmall, color = tokens.primary)
            Spacer(modifier = Modifier.height(6.dp))
            month.genreBreakdown.take(6).forEach { g ->
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(tokens.cardShape)
                        .clickable(enabled = g.genreId != null) {
                            g.genreId?.let { id ->
                                onDismiss()
                                onOpenGenre(id)
                            }
                        }
                        .padding(vertical = 3.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(9.dp)
                                    .clip(CircleShape)
                                    .background(Color(g.colorHex.toInt()))
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(g.name, style = MaterialTheme.typography.bodySmall)
                        }
                        Text(
                            "${String.format(Locale.US, "%.1f", g.percentage)}% · ${FormatUtils.formatListeningTime(g.totalMs)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = tokens.mutedText
                        )
                    }
                    LinearProgressIndicator(
                        progress = { (g.percentage.toFloat() / 100f).coerceIn(0f, 1f) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(4.dp)
                            .clip(tokens.pillShape),
                        color = Color(g.colorHex.toInt()),
                        trackColor = tokens.surface
                    )
                }
            }
        }
    }

    if (month.hasData && month.hourlyMinutes.any { it > 0L }) {
        val maxHour = (month.hourlyMinutes.maxOrNull() ?: 1L).coerceAtLeast(1L)
        ThemedCard(containerColor = tokens.surfaceVariant) {
            Text("Hourly Rhythm (${month.monthLabel})", style = MaterialTheme.typography.titleSmall, color = tokens.primary)
            Spacer(modifier = Modifier.height(6.dp))
            Canvas(modifier = Modifier.fillMaxWidth().height(56.dp)) {
                val barW = size.width / 24f
                month.hourlyMinutes.forEachIndexed { h, mins ->
                    val frac = mins.toFloat() / maxHour.toFloat()
                    val hPx = (size.height - 4f) * frac
                    drawRoundRect(
                        color = if (mins == maxHour && mins > 0) tokens.primary else tokens.secondary.copy(alpha = 0.6f),
                        topLeft = Offset(h * barW + 1.5f, size.height - hPx),
                        size = Size((barW - 3f).coerceAtLeast(2f), hPx.coerceAtLeast(2f)),
                        cornerRadius = CornerRadius(3f, 3f)
                    )
                }
            }
        }
    }

    if (month.dailyMinutes.isNotEmpty() && month.hasData) {
        val maxDayMins = (month.dailyMinutes.maxOfOrNull { it.minutes } ?: 1L).coerceAtLeast(1L)
        ThemedCard(containerColor = tokens.surfaceVariant) {
            Text("Daily Activity Heatmap (${month.dailyMinutes.count { it.minutes > 0L }} active days)", style = MaterialTheme.typography.titleSmall, color = tokens.primary)
            Spacer(modifier = Modifier.height(6.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                month.dailyMinutes.forEach { d ->
                    val alpha = if (d.minutes == 0L) 0f else (0.28f + 0.72f * (d.minutes.toFloat() / maxDayMins.toFloat())).coerceIn(0.28f, 1f)
                    Box(
                        modifier = Modifier
                            .size(16.dp)
                            .clip(RoundedCornerShape(3.dp))
                            .background(if (d.minutes == 0L) tokens.surface else tokens.primary.copy(alpha = alpha))
                    )
                }
            }
        }
    }

    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        month.topSongId?.let { sid ->
            Button(
                onClick = {
                    onPlaySong(sid)
                    onDismiss()
                },
                shape = tokens.pillShape,
                colors = ButtonDefaults.buttonColors(containerColor = tokens.primary, contentColor = tokens.onPrimary),
                modifier = Modifier
                    .weight(1f)
                    .defaultMinSize(minHeight = 48.dp)
                    .testTag("wrapped_month_play_top_song")
            ) {
                Icon(Icons.Default.PlayArrow, contentDescription = null)
                Spacer(modifier = Modifier.width(6.dp))
                Text("Play #1 Song", maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        month.topArtistName?.let { artist ->
            OutlinedButton(
                onClick = {
                    onDismiss()
                    onOpenArtist(artist)
                },
                shape = tokens.pillShape,
                modifier = Modifier
                    .weight(1f)
                    .defaultMinSize(minHeight = 48.dp)
                    .testTag("wrapped_month_open_artist")
            ) {
                Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Open Artist", maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
internal fun MonthlyMiniDistributionSection(
    title: String,
    items: List<WrappedMonthlyMiniStat>
) {
    if (items.isEmpty()) return
    val tokens = LocalPersonalThemeTokens.current
    val maxMs = (items.maxOfOrNull { it.totalMs } ?: 1L).coerceAtLeast(1L)
    ThemedCard(containerColor = tokens.surfaceVariant) {
        Text(title, style = MaterialTheme.typography.titleSmall, color = tokens.primary)
        Spacer(modifier = Modifier.height(6.dp))
        items.forEach { item ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(item.monthLabel, style = MaterialTheme.typography.labelSmall, modifier = Modifier.width(36.dp))
                LinearProgressIndicator(
                    progress = { (item.totalMs.toFloat() / maxMs.toFloat()).coerceIn(0f, 1f) },
                    modifier = Modifier
                        .weight(1f)
                        .height(6.dp)
                        .clip(tokens.pillShape),
                    color = tokens.primary,
                    trackColor = tokens.surface
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    "${FormatUtils.formatListeningTime(item.totalMs)} (${item.qualifiedPlays}x)",
                    style = MaterialTheme.typography.labelSmall,
                    color = tokens.mutedText
                )
            }
        }
    }
}

@Composable
internal fun DetailMetricRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = LocalPersonalThemeTokens.current.mutedText,
            modifier = Modifier.weight(0.42f)
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.weight(0.58f)
        )
    }
}

private fun signedDuration(deltaMs: Long): String {
    val absMs = kotlin.math.abs(deltaMs)
    val prefix = if (deltaMs >= 0L) "+" else "-"
    return "$prefix${FormatUtils.formatListeningTime(absMs)}"
}

private fun signedInt(value: Int): String = if (value >= 0) "+$value" else "$value"
