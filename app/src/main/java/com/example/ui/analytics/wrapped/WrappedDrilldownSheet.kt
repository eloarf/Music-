package com.example.ui.analytics.wrapped

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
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
                    DetailMetricRow("Plays breakdown", "${s.qualifiedPlays} qualified of ${s.attempts} attempts · ${s.completedPlays} finished")
                    DetailMetricRow("Explicit skips / Replays / Resumes", "${s.explicitSkips} skips · ${s.replays} replays · ${s.resumes} resumes")
                    DetailMetricRow("Average completion", "${String.format(Locale.US, "%.1f", s.avgCompletionPercent)}%")
                    DetailMetricRow("Longest single session", FormatUtils.formatListeningTime(s.longestSingleSessionMs))
                    s.maxPlaysDayKey?.let { dk ->
                        DetailMetricRow("Single-day peak", "${s.maxPlaysSingleDay}x on $dk")
                    }
                    s.maxPlaysHourLabel?.let { hl ->
                        DetailMetricRow("Peak hour burst", "${s.maxPlaysSingleHour}x ($hl)")
                    }
                    DetailMetricRow("Consistency", "${s.distinctDays} days · ${s.distinctWeeks} weeks · ${s.distinctMonths} months")
                    if (s.firstPlayedDayKey != null && s.lastPlayedDayKey != null) {
                        DetailMetricRow("Active window", "${s.firstPlayedDayKey} → ${s.lastPlayedDayKey}")
                    }
                    if (s.songId != null) {
                        Button(
                            onClick = {
                                onPlaySong(s.songId)
                                onDismiss()
                            },
                            shape = tokens.pillShape,
                            colors = ButtonDefaults.buttonColors(containerColor = tokens.primary, contentColor = tokens.onPrimary),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("wrapped_drilldown_play_song")
                        ) {
                            Icon(Icons.Default.PlayArrow, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Play Track")
                        }
                    }
                }

                is WrappedDrilldownTarget.Artist -> {
                    val a = target.stat
                    Text("${if (a.isTiedRank) "=" else ""}#${a.rank} Artist", style = MaterialTheme.typography.labelLarge, color = tokens.primary)
                    Text(a.artistName, style = MaterialTheme.typography.headlineSmall)
                    HorizontalDivider()
                    DetailMetricRow("Time footprint", "${FormatUtils.formatListeningTime(a.totalMs)} (${String.format(Locale.US, "%.1f", a.timeSharePercent)}% of listening)")
                    DetailMetricRow("Plays breakdown", "${a.qualifiedPlays} qualified of ${a.attempts} attempts (${a.completedPlays} finished)")
                    DetailMetricRow("Solo vs Collabs", "${a.soloSessionsCount} solo · ${a.collabSessionsCount} collab (${a.uniqueSongs} unique songs)")
                    DetailMetricRow("Completion / Skip rate", "${String.format(Locale.US, "%.0f", a.avgCompletionPercent)}% avg comp · ${String.format(Locale.US, "%.0f", a.skipRatePercent)}% skip rate")
                    DetailMetricRow("Calendar consistency", "${a.distinctDays} days · ${a.distinctWeeks} weeks · ${a.longestArtistStreakDays}d max streak")
                    a.definingTrackTitle?.let { DetailMetricRow("Defining song", it) }
                    a.definingAlbumName?.let { DetailMetricRow("Defining album", it) }
                }

                is WrappedDrilldownTarget.Album -> {
                    val alb = target.stat
                    Text("${if (alb.isTiedRank) "=" else ""}#${alb.rank} Album", style = MaterialTheme.typography.labelLarge, color = tokens.primary)
                    Text(alb.albumName, style = MaterialTheme.typography.headlineSmall)
                    Text(alb.albumArtist, style = MaterialTheme.typography.bodyMedium, color = tokens.mutedText)
                    HorizontalDivider()
                    DetailMetricRow("Total listening time", "${FormatUtils.formatListeningTime(alb.totalMs)} (${String.format(Locale.US, "%.1f", alb.timeSharePercent)}%)")
                    DetailMetricRow("Library exploration", "${alb.heardTracksCount} of ${alb.libraryTracksCount} tracks (${String.format(Locale.US, "%.0f", alb.exploredPercent)}%)")
                    DetailMetricRow("Sessions", "${alb.qualifiedPlays} qualified / ${alb.attempts} attempts (${alb.completedPlays} finished)")
                    DetailMetricRow("Front-to-back runs", "${alb.frontToBackRunCount} full-sequence listen(s)")
                    DetailMetricRow("Unfinished tracks started", "${alb.abandonedTracksCount} track(s)")
                }

                is WrappedDrilldownTarget.Genre -> {
                    val g = target.stat
                    Text(if (g.isUnclassified) "Unclassified Listening" else "#${g.rank} Genre", style = MaterialTheme.typography.labelLarge, color = tokens.primary)
                    Text(g.name, style = MaterialTheme.typography.headlineSmall)
                    HorizontalDivider()
                    DetailMetricRow("Fractional listening time", "${FormatUtils.formatListeningTime(g.totalMs)} (${String.format(Locale.US, "%.1f", g.percentage)}%)")
                    DetailMetricRow("Sessions touched", "${g.qualifiedPlays} sessions")
                    DetailMetricRow("Unique tracks", "${g.uniqueSongs} tracks")
                    Text(
                        text = if (g.isUnclassified) {
                            "Represents tracks with no genre tag assigned yet in your local library."
                        } else {
                            "Multi-genre tracks split session time evenly so total genre percentages always sum to 100%."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = tokens.mutedText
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
                    c.disclosureNote?.let {
                        Text(it, style = MaterialTheme.typography.bodySmall, color = tokens.mutedText)
                    }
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
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Default.PlayArrow, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Play Referenced Track")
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
                            modifier = Modifier.fillMaxWidth()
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

@Composable
private fun DetailMetricRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = LocalPersonalThemeTokens.current.mutedText,
            modifier = Modifier.weight(0.45f)
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.weight(0.55f)
        )
    }
}
