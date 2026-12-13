package com.example.ui.analytics.wrapped

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.FormatUtils
import com.example.ui.components.ArtworkImage
import com.example.ui.components.ThemedCard
import com.example.ui.theme.LocalPersonalThemeTokens
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WrappedDrilldownBottomSheet(
    target: WrappedDrilldownTarget,
    onPlaySong: (Long) -> Unit,
    onOpenArtist: (String) -> Unit = {},
    onOpenAlbum: (String, String) -> Unit = { _, _ -> },
    onOpenGenre: (Long) -> Unit = {},
    onDismiss: () -> Unit
) {
    val tokens = LocalPersonalThemeTokens.current
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = tokens.surface,
        contentColor = tokens.onSurface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp)
                .testTag("wrapped_drilldown_sheet"),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            when (target) {
                is WrappedDrilldownTarget.Song -> {
                    val s = target.stat
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        ArtworkImage(artworkPath = s.artworkPath, title = s.title, size = 64.dp)
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${if (s.isTiedRank) "=" else ""}#${s.rank} Song",
                                style = MaterialTheme.typography.labelLarge,
                                color = tokens.primary
                            )
                            Text(s.title, style = MaterialTheme.typography.titleLarge)
                            Text("${s.artist} · ${s.album}", style = MaterialTheme.typography.bodySmall, color = tokens.mutedText)
                        }
                    }
                    HorizontalDivider()
                    DetailMetricRow("Total listening time", "${FormatUtils.formatListeningTime(s.totalMs)} (${String.format(Locale.US, "%.1f", s.timeSharePercent)}%)")
                    DetailMetricRow("Play shares", "${s.qualifiedPlays} qual (${String.format(Locale.US, "%.1f", s.qualifiedPlaySharePercent)}%) · ${s.attempts} att (${String.format(Locale.US, "%.1f", s.attemptsSharePercent)}%)")
                    DetailMetricRow("Completion & Skips", "${s.completedPlays} finished (${String.format(Locale.US, "%.1f", s.completionRatePercent)}%) · ${s.explicitSkips} skips (${String.format(Locale.US, "%.1f", s.skipRatePercent)}%)")
                    DetailMetricRow("Replays / Resumes / Avg", "${s.replays} replays · ${s.resumes} resumes · ${String.format(Locale.US, "%.1f", s.avgCompletionPercent)}% avg")
                    DetailMetricRow("Longest single session", FormatUtils.formatListeningTime(s.longestSingleSessionMs))
                    s.maxPlaysDayKey?.let { dk -> DetailMetricRow("Single-day peak", "${s.maxPlaysSingleDay}x on $dk") }
                    s.maxPlaysHourLabel?.let { hl -> DetailMetricRow("Peak hour burst", "${s.maxPlaysSingleHour}x ($hl)") }
                    DetailMetricRow(
                        "Consistency & streak",
                        "${s.distinctDays} days (${String.format(Locale.US, "%.1f", s.activeDaysSharePercent)}% act) · ${s.distinctWeeks}w · ${s.distinctMonths}m · ${s.longestStreakDays}d streak"
                    )
                    if (s.firstPlayedDayKey != null && s.lastPlayedDayKey != null) {
                        DetailMetricRow("Active window", "${s.firstPlayedDayKey} → ${s.lastPlayedDayKey}")
                    }
                    MonthlyMiniDistributionSection("Monthly Listening History", s.monthlyHistory)
                    if (s.dailyHistory.isNotEmpty()) {
                        ThemedCard(containerColor = tokens.surfaceVariant) {
                            Text("Recent Daily Listening (${s.dailyHistory.size} active days)", style = MaterialTheme.typography.titleSmall, color = tokens.primary)
                            Spacer(modifier = Modifier.height(4.dp))
                            s.dailyHistory.takeLast(8).reversed().forEach { day ->
                                Text(
                                    "${day.dayKey}: ${FormatUtils.formatListeningTime(day.totalMs)} · ${day.qualifiedPlays}/${day.attempts} plays",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = tokens.mutedText
                                )
                            }
                        }
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (s.songId != null) {
                            Button(
                                onClick = {
                                    onPlaySong(s.songId)
                                    onDismiss()
                                },
                                shape = tokens.pillShape,
                                colors = ButtonDefaults.buttonColors(containerColor = tokens.primary, contentColor = tokens.onPrimary),
                                modifier = Modifier
                                    .weight(1f)
                                    .defaultMinSize(minHeight = 48.dp)
                                    .testTag("wrapped_drilldown_play_song")
                            ) {
                                Icon(Icons.Default.PlayArrow, contentDescription = null)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Play Track")
                            }
                        }
                        if (s.artist.isNotBlank() && s.artist != "Unknown Artist") {
                            OutlinedButton(
                                onClick = {
                                    onDismiss()
                                    onOpenArtist(s.artist)
                                },
                                shape = tokens.pillShape,
                                modifier = Modifier
                                    .weight(1f)
                                    .defaultMinSize(minHeight = 48.dp)
                                    .testTag("wrapped_drilldown_open_artist")
                            ) {
                                Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Artist", maxLines = 1)
                            }
                        }
                    }
                    if (s.album.isNotBlank() && s.album != "Unknown Album" && s.artist.isNotBlank()) {
                        OutlinedButton(
                            onClick = {
                                onDismiss()
                                onOpenAlbum(s.album, s.artist)
                            },
                            shape = tokens.pillShape,
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("wrapped_drilldown_open_album")
                        ) {
                            Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Open Album: ${s.album}", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }

                is WrappedDrilldownTarget.Artist -> {
                    val a = target.stat
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        ArtworkImage(artworkPath = a.artworkPath, title = a.artistName, size = 58.dp)
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("${if (a.isTiedRank) "=" else ""}#${a.rank} Artist", style = MaterialTheme.typography.labelLarge, color = tokens.primary)
                            Text(a.artistName, style = MaterialTheme.typography.headlineSmall)
                        }
                    }
                    HorizontalDivider()
                    DetailMetricRow("Time footprint", "${FormatUtils.formatListeningTime(a.totalMs)} (${String.format(Locale.US, "%.1f", a.timeSharePercent)}% of listening)")
                    DetailMetricRow("Play shares", "${a.qualifiedPlays} qual (${String.format(Locale.US, "%.1f", a.qualifiedPlaySharePercent)}%) · ${a.attempts} att (${String.format(Locale.US, "%.1f", a.attemptsSharePercent)}%)")
                    DetailMetricRow("Catalog & collabs", "${a.uniqueSongs} songs · ${a.uniqueAlbumsCount} albums · ${a.soloSessionsCount} solo / ${a.collabSessionsCount} collab")
                    DetailMetricRow("Completion / Skip rate", "${String.format(Locale.US, "%.1f", a.completionRatePercent)}% fin · ${String.format(Locale.US, "%.0f", a.avgCompletionPercent)}% avg · ${String.format(Locale.US, "%.1f", a.skipRatePercent)}% skip")
                    DetailMetricRow("Calendar consistency", "${a.distinctDays} days · ${a.distinctWeeks} weeks · ${a.longestArtistStreakDays}d max streak")
                    a.definingTrackTitle?.let { DetailMetricRow("Defining song", it) }
                    a.definingAlbumName?.let { DetailMetricRow("Defining album", it) }

                    if (a.topSongs.isNotEmpty()) {
                        ThemedCard(containerColor = tokens.surfaceVariant) {
                            Text("Top Songs", style = MaterialTheme.typography.titleSmall, color = tokens.primary)
                            Spacer(modifier = Modifier.height(4.dp))
                            a.topSongs.forEach { tr ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(tokens.cardShape)
                                        .clickable(enabled = tr.songId != null) {
                                            tr.songId?.let { id ->
                                                onPlaySong(id)
                                                onDismiss()
                                            }
                                        }
                                        .padding(vertical = 4.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(tr.title, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                                    Text("${FormatUtils.formatListeningTime(tr.totalMs)} · ${tr.qualifiedPlays}x", style = MaterialTheme.typography.labelSmall, color = tokens.mutedText)
                                }
                            }
                        }
                    }

                    if (a.topAlbums.isNotEmpty()) {
                        ThemedCard(containerColor = tokens.surfaceVariant) {
                            Text("Most-Listened Albums", style = MaterialTheme.typography.titleSmall, color = tokens.primary)
                            Spacer(modifier = Modifier.height(4.dp))
                            a.topAlbums.forEach { alb ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(tokens.cardShape)
                                        .clickable {
                                            onDismiss()
                                            onOpenAlbum(alb.albumName, alb.albumArtist)
                                        }
                                        .padding(vertical = 4.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text("${alb.albumName} (${alb.tracksCountSafe()}tr)", style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                                    Text("${FormatUtils.formatListeningTime(alb.totalMs)} · ${alb.qualifiedPlays}x", style = MaterialTheme.typography.labelSmall, color = tokens.mutedText)
                                }
                            }
                        }
                    }

                    if (a.collaborators.isNotEmpty()) {
                        ThemedCard(containerColor = tokens.surfaceVariant) {
                            Text("Collaborators", style = MaterialTheme.typography.titleSmall, color = tokens.primary)
                            Spacer(modifier = Modifier.height(4.dp))
                            a.collaborators.forEach { co ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(tokens.cardShape)
                                        .clickable {
                                            onDismiss()
                                            onOpenArtist(co.artistName)
                                        }
                                        .padding(vertical = 3.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(co.artistName, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                                    Text("${co.sessionsCount} plays · ${co.tracksCount} tracks", style = MaterialTheme.typography.labelSmall, color = tokens.mutedText)
                                }
                            }
                        }
                    }

                    MonthlyMiniDistributionSection("Monthly Distribution", a.monthlyDistribution)

                    Button(
                        onClick = {
                            onDismiss()
                            onOpenArtist(a.artistName)
                        },
                        shape = tokens.pillShape,
                        colors = ButtonDefaults.buttonColors(containerColor = tokens.primary, contentColor = tokens.onPrimary),
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("wrapped_drilldown_open_artist_profile")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Open Artist Profile")
                    }
                }

                is WrappedDrilldownTarget.Album -> {
                    val alb = target.stat
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        ArtworkImage(artworkPath = alb.artworkPath, title = alb.albumName, size = 58.dp)
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("${if (alb.isTiedRank) "=" else ""}#${alb.rank} Album", style = MaterialTheme.typography.labelLarge, color = tokens.primary)
                            Text(alb.albumName, style = MaterialTheme.typography.headlineSmall)
                            Text(alb.albumArtist, style = MaterialTheme.typography.bodyMedium, color = tokens.mutedText)
                        }
                    }
                    HorizontalDivider()
                    DetailMetricRow("Total listening time", "${FormatUtils.formatListeningTime(alb.totalMs)} (${String.format(Locale.US, "%.1f", alb.timeSharePercent)}%)")
                    DetailMetricRow("Qualified plays share", "${alb.qualifiedPlays}/${alb.attempts} attempts (${String.format(Locale.US, "%.1f", alb.qualifiedPlaySharePercent)}% of plays)")
                    DetailMetricRow("Library exploration", "${alb.heardTracksCount} of ${alb.libraryTracksCount} tracks (${String.format(Locale.US, "%.0f", alb.exploredPercent)}%)")
                    DetailMetricRow("Completion quality", "${String.format(Locale.US, "%.1f", alb.completionRatePercent)}% finished · ${String.format(Locale.US, "%.0f", alb.avgTrackCompletionPercent)}% avg track")
                    DetailMetricRow("Runs & active days", "${alb.frontToBackRunCount} full run(s) · ${alb.distinctDays} active days · ${alb.abandonedTracksCount} unfinished")

                    if (alb.mostPlayedTrack != null || alb.leastPlayedTrack != null || alb.mostSkippedTrack != null) {
                        ThemedCard(containerColor = tokens.surfaceVariant) {
                            Text("Track Highlights", style = MaterialTheme.typography.titleSmall, color = tokens.primary)
                            Spacer(modifier = Modifier.height(4.dp))
                            alb.mostPlayedTrack?.let { Text("Most played: ${it.title} (${it.qualifiedPlays}x · ${FormatUtils.formatListeningTime(it.totalMs)})", style = MaterialTheme.typography.bodySmall) }
                            alb.leastPlayedTrack?.let { Text("Least played: ${it.title} (${it.qualifiedPlays}x · ${FormatUtils.formatListeningTime(it.totalMs)})", style = MaterialTheme.typography.bodySmall, color = tokens.mutedText) }
                            alb.mostSkippedTrack?.let { Text("Most skipped: ${it.title} (${it.explicitSkips} skips)", style = MaterialTheme.typography.bodySmall, color = tokens.mutedText) }
                        }
                    }

                    if (alb.trackStats.isNotEmpty()) {
                        ThemedCard(containerColor = tokens.surfaceVariant) {
                            Text("Track-by-Track Stats (${alb.trackStats.size})", style = MaterialTheme.typography.titleSmall, color = tokens.primary)
                            Spacer(modifier = Modifier.height(4.dp))
                            alb.trackStats.forEach { tr ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(tokens.cardShape)
                                        .clickable(enabled = tr.songId != null) {
                                            tr.songId?.let { id ->
                                                onPlaySong(id)
                                                onDismiss()
                                            }
                                        }
                                        .padding(vertical = 4.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        "${if (tr.trackNumber > 0) "${tr.trackNumber}. " else ""}${tr.title}",
                                        style = MaterialTheme.typography.bodySmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Text(
                                        "${tr.qualifiedPlays}x · ${String.format(Locale.US, "%.0f", tr.timeShareOfAlbumPercent)}%",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = tokens.mutedText
                                    )
                                }
                            }
                        }
                    }

                    MonthlyMiniDistributionSection("Monthly Distribution", alb.monthlyDistribution)

                    Button(
                        onClick = {
                            onDismiss()
                            onOpenAlbum(alb.albumName, alb.albumArtist)
                        },
                        shape = tokens.pillShape,
                        colors = ButtonDefaults.buttonColors(containerColor = tokens.primary, contentColor = tokens.onPrimary),
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("wrapped_drilldown_open_album_detail")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Open Album Detail")
                    }
                }

                is WrappedDrilldownTarget.Genre -> {
                    val g = target.stat
                    Text(if (g.isUnclassified) "Unclassified Listening" else "#${g.rank} Genre", style = MaterialTheme.typography.labelLarge, color = tokens.primary)
                    Text(g.name, style = MaterialTheme.typography.headlineSmall)
                    HorizontalDivider()
                    DetailMetricRow("Fractional listening time", "${FormatUtils.formatListeningTime(g.totalMs)} (${String.format(Locale.US, "%.1f", g.percentage)}%)")
                    DetailMetricRow("Qualified plays share", "${String.format(Locale.US, "%.1f", g.attributedQualifiedPlays)} weighted plays (${String.format(Locale.US, "%.1f", g.qualifiedPlaySharePercent)}%)")
                    DetailMetricRow("Catalog depth", "${g.uniqueSongs} unique tracks · ${g.uniqueArtistsCount} unique artists")
                    DetailMetricRow("Completion / Skip rate", "${String.format(Locale.US, "%.1f", g.completionRatePercent)}% completed · ${String.format(Locale.US, "%.1f", g.skipRatePercent)}% skip rate")

                    if (g.topSongs.isNotEmpty()) {
                        ThemedCard(containerColor = tokens.surfaceVariant) {
                            Text("Top Tracks in ${g.name}", style = MaterialTheme.typography.titleSmall, color = tokens.primary)
                            Spacer(modifier = Modifier.height(4.dp))
                            g.topSongs.forEach { tr ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(tokens.cardShape)
                                        .clickable(enabled = tr.songId != null) {
                                            tr.songId?.let { id ->
                                                onPlaySong(id)
                                                onDismiss()
                                            }
                                        }
                                        .padding(vertical = 4.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text("${tr.title} · ${tr.artist}", style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                                    Text("${FormatUtils.formatListeningTime(tr.totalMs)} · ${tr.qualifiedPlays}x", style = MaterialTheme.typography.labelSmall, color = tokens.mutedText)
                                }
                            }
                        }
                    }

                    MonthlyMiniDistributionSection("Monthly Distribution", g.monthlyDistribution)

                    Text(
                        text = if (g.isUnclassified) {
                            "Represents tracks with no genre tag assigned yet in your local library."
                        } else {
                            "Multi-genre tracks split listening time and play weight evenly (1/N) so total genre shares stay 100%."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = tokens.mutedText
                    )
                    g.genreId?.let { gid ->
                        Button(
                            onClick = {
                                onDismiss()
                                onOpenGenre(gid)
                            },
                            shape = tokens.pillShape,
                            colors = ButtonDefaults.buttonColors(containerColor = tokens.primary, contentColor = tokens.onPrimary),
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("wrapped_drilldown_open_genre_detail")
                        ) {
                            Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Open Genre Detail")
                        }
                    }
                }

                is WrappedDrilldownTarget.MonthStory -> {
                    MonthStoryDrilldownContent(
                        month = target.stat,
                        onPlaySong = onPlaySong,
                        onOpenArtist = onOpenArtist,
                        onOpenAlbum = onOpenAlbum,
                        onOpenGenre = onOpenGenre,
                        onDismiss = onDismiss
                    )
                }

                is WrappedDrilldownTarget.CalendarDay -> {
                    val d = target.day
                    Text("Calendar Day", style = MaterialTheme.typography.labelLarge, color = tokens.primary)
                    Text(d.dateKey, style = MaterialTheme.typography.headlineSmall)
                    HorizontalDivider()
                    DetailMetricRow("Total logged listening", FormatUtils.formatListeningTime(d.minutes * 60_000L))
                    if (target.biggestDay != null && target.biggestDay.localDayKey == d.dateKey) {
                        ThemedCard(containerColor = tokens.surfaceVariant) {
                            Text("Period Peak Day · ${target.biggestDay.playCount} sessions", style = MaterialTheme.typography.titleSmall, color = tokens.primary)
                            target.biggestDay.topSongTitle?.let {
                                Text("Led by \"$it\" — ${target.biggestDay.topSongArtist ?: ""}", style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }

                is WrappedDrilldownTarget.Comparison -> {
                    val c = target.summary
                    Text(c.title, style = MaterialTheme.typography.headlineSmall)
                    HorizontalDivider()
                    DetailMetricRow(c.leftLabel, "${FormatUtils.formatListeningTime(c.leftMs)} (${c.leftPlays} plays)")
                    DetailMetricRow(c.rightLabel, "${FormatUtils.formatListeningTime(c.rightMs)} (${c.rightPlays} plays)")
                    c.shiftHighlight?.let { DetailMetricRow("Highlight", it) }
                    c.disclosureNote?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = tokens.mutedText) }
                }

                is WrappedDrilldownTarget.Receipt -> {
                    val r = target.receipt
                    Text(r.category, style = MaterialTheme.typography.labelLarge, color = tokens.primary)
                    Text(r.title, style = MaterialTheme.typography.headlineSmall)
                    Text(r.headlineMetric, style = MaterialTheme.typography.titleLarge, color = tokens.primary, fontWeight = FontWeight.Bold)
                    HorizontalDivider()
                    Text(r.detail, style = MaterialTheme.typography.bodyMedium)
                    r.targetSongId?.let { sid ->
                        Button(
                            onClick = {
                                onPlaySong(sid)
                                onDismiss()
                            },
                            shape = tokens.pillShape,
                            modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp)
                        ) {
                            Icon(Icons.Default.PlayArrow, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Play Referenced Track")
                        }
                    }
                    r.targetArtist?.let { artist ->
                        OutlinedButton(
                            onClick = {
                                onDismiss()
                                onOpenArtist(artist)
                            },
                            shape = tokens.pillShape,
                            modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp)
                        ) {
                            Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Open Artist: $artist")
                        }
                    }
                    if (!r.targetAlbum.isNullOrBlank() && !r.targetArtist.isNullOrBlank()) {
                        OutlinedButton(
                            onClick = {
                                onDismiss()
                                onOpenAlbum(r.targetAlbum, r.targetArtist)
                            },
                            shape = tokens.pillShape,
                            modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp)
                        ) {
                            Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Open Album: ${r.targetAlbum}")
                        }
                    }
                }

                is WrappedDrilldownTarget.SkipTrack -> {
                    val s = target.stat
                    Text("Track Skip Breakdown", style = MaterialTheme.typography.labelLarge, color = tokens.primary)
                    Text(s.title, style = MaterialTheme.typography.titleLarge)
                    Text(s.artist, style = MaterialTheme.typography.bodySmall, color = tokens.mutedText)
                    HorizontalDivider()
                    DetailMetricRow("Explicit skips (Next / Prev)", "${s.explicitSkipCount} of ${s.attemptsCount} (${String.format(Locale.US, "%.1f", s.skipRatePercent)}%)")
                    DetailMetricRow("Manual stops / Interrupts", "${s.stopOrInterruptCount} (not counted as skips)")
                    DetailMetricRow("Seek-aways", "${s.seekAwayCount}")
                    DetailMetricRow("Completed plays", "${s.completedCount} (${String.format(Locale.US, "%.0f", s.completionRatePercent)}%)")
                    s.songId?.let { sid ->
                        Button(
                            onClick = {
                                onPlaySong(sid)
                                onDismiss()
                            },
                            shape = tokens.pillShape,
                            modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp)
                        ) {
                            Icon(Icons.Default.PlayArrow, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Play Track")
                        }
                    }
                }
            }
        }
    }
}

private fun com.example.analytics.WrappedEntityMiniAlbum.tracksCountSafe(): Int = tracksHeard
