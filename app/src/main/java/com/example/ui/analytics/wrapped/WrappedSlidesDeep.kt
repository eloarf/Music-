package com.example.ui.analytics.wrapped

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.analytics.WrappedReport
import com.example.core.FormatUtils
import com.example.ui.components.ThemedCard
import com.example.ui.theme.LocalPersonalThemeTokens
import java.util.Locale
import kotlin.math.ceil

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WrappedClockAndHeatmapSlide(
    report: WrappedReport,
    onInspect: (WrappedDrilldownTarget) -> Unit
) {
    val tokens = LocalPersonalThemeTokens.current
    val tc = report.extended.timeAndContext
    val hourly = report.listeningClock.hourlyMinutes
    val maxHour = (hourly.maxOrNull() ?: 1L).coerceAtLeast(1L)

    ThemedCard(modifier = Modifier.fillMaxSize().testTag("wrapped_slide_clock_heatmap")) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text("Listening Clock & Calendar", style = MaterialTheme.typography.headlineSmall)
            Text("${report.peakTimeOfDayLabel} (${report.peakHourRange})", style = MaterialTheme.typography.titleSmall, color = tokens.primary)

            Canvas(modifier = Modifier.fillMaxWidth().height(95.dp)) {
                val barW = size.width / 24f
                hourly.forEachIndexed { h, mins ->
                    val ratio = mins.toFloat() / maxHour.toFloat()
                    val hPx = (size.height - 8f) * ratio
                    drawRoundRect(
                        color = if (mins == maxHour && mins > 0) tokens.primary else tokens.secondary.copy(alpha = 0.65f),
                        topLeft = Offset(h * barW + 2f, size.height - hPx),
                        size = Size((barW - 4f).coerceAtLeast(2f), hPx.coerceAtLeast(2f)),
                        cornerRadius = CornerRadius(4f, 4f)
                    )
                }
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("00:00", style = MaterialTheme.typography.labelSmall, color = tokens.mutedText)
                Text("12:00", style = MaterialTheme.typography.labelSmall, color = tokens.mutedText)
                Text("23:00", style = MaterialTheme.typography.labelSmall, color = tokens.mutedText)
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                StatMiniTile("Morning", FormatUtils.formatListeningTime(tc.morningMs), Modifier.weight(1f))
                StatMiniTile("Afternoon", FormatUtils.formatListeningTime(tc.afternoonMs), Modifier.weight(1f))
                StatMiniTile("Evening", FormatUtils.formatListeningTime(tc.eveningMs), Modifier.weight(1f))
                StatMiniTile("Night", FormatUtils.formatListeningTime(tc.nightMs), Modifier.weight(1f))
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StatMiniTile("Mon–Fri", FormatUtils.formatListeningTime(tc.weekdayMs), Modifier.weight(1f))
                StatMiniTile("Weekend", FormatUtils.formatListeningTime(tc.weekendMs), Modifier.weight(1f))
                StatMiniTile("Background", "${String.format(Locale.US, "%.0f", tc.backgroundPercent)}%", Modifier.weight(1f))
            }

            if (tc.screenOffSharePercent != null) {
                ThemedCard(containerColor = tokens.surfaceVariant) {
                    Text(
                        "Screen-off listening: ${FormatUtils.formatListeningTime(tc.screenOffListenedMs)} (${String.format(Locale.US, "%.1f", tc.screenOffSharePercent)}% across ${tc.screenOffMeasuredSessionsCount} measured sessions)",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            } else {
                Text(
                    "Screen-off listening stats apply to new v9 sessions once screen-off playback is recorded.",
                    style = MaterialTheme.typography.labelSmall,
                    color = tokens.mutedText
                )
            }

            if (tc.topHours.isNotEmpty()) {
                ThemedCard(containerColor = tokens.surfaceVariant) {
                    Text("Top Clock Hours", style = MaterialTheme.typography.titleMedium, color = tokens.primary)
                    tc.topHours.forEach { h ->
                        Text(
                            "${h.label}: ${FormatUtils.formatListeningTime(h.totalMs)} (${String.format(Locale.US, "%.1f", h.sharePercent)}%)${h.topSongTitle?.let { " · #$it" }.orEmpty()}",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }

            // Tappable Heatmap Grid
            val days = report.calendarHeatmap
            if (days.isNotEmpty()) {
                val maxDayMins = (days.maxOfOrNull { it.minutes } ?: 1L).coerceAtLeast(1L)
                val weeks = ceil(days.size / 7f).toInt().coerceAtLeast(1)
                Text("Daily Activity Heatmap (tap a day)", style = MaterialTheme.typography.titleSmall)
                BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                    val cellGap = 2.dp
                    val cols = weeks.coerceAtMost(53)
                    val cellSize = ((maxWidth - cellGap * (cols - 1)) / cols).coerceIn(10.dp, 16.dp)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(cellGap)
                    ) {
                        for (w in 0 until cols) {
                            Column(verticalArrangement = Arrangement.spacedBy(cellGap)) {
                                for (r in 0 until 7) {
                                    val idx = w * 7 + r
                                    val day = days.getOrNull(idx)
                                    val color = if (day == null || day.minutes == 0L) {
                                        tokens.surfaceVariant
                                    } else {
                                        val alpha = (0.25f + 0.75f * (day.minutes.toFloat() / maxDayMins.toFloat())).coerceIn(0.25f, 1f)
                                        tokens.primary.copy(alpha = alpha)
                                    }
                                    Box(
                                        modifier = Modifier
                                            .size(cellSize)
                                            .clip(RoundedCornerShape(2.dp))
                                            .background(color)
                                            .then(
                                                if (day != null) {
                                                    Modifier.clickable {
                                                        onInspect(WrappedDrilldownTarget.CalendarDay(day, report.biggestDay))
                                                    }
                                                } else Modifier
                                            )
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun WrappedComparisonsAndDiscoverySlide(
    report: WrappedReport,
    onInspect: (WrappedDrilldownTarget) -> Unit
) {
    val tokens = LocalPersonalThemeTokens.current
    val comps = report.extended.comparisons
    val disc = report.extended.discoveryDeepStats

    ThemedCard(modifier = Modifier.fillMaxSize().testTag("wrapped_slide_comparisons")) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text("Shifts, Discovery & Comebacks", style = MaterialTheme.typography.headlineSmall)

            comps.forEach { cmp ->
                ThemedCard(
                    containerColor = tokens.surfaceVariant,
                    onClick = { onInspect(WrappedDrilldownTarget.Comparison(cmp)) }
                ) {
                    Text(cmp.title, style = MaterialTheme.typography.titleMedium, color = tokens.primary)
                    Text(
                        "${cmp.leftLabel}: ${FormatUtils.formatListeningTime(cmp.leftMs)} vs ${cmp.rightLabel}: ${FormatUtils.formatListeningTime(cmp.rightMs)}",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    cmp.shiftHighlight?.let {
                        Text(it, style = MaterialTheme.typography.bodySmall, color = tokens.mutedText)
                    }
                    cmp.disclosureNote?.let {
                        Text(it, style = MaterialTheme.typography.labelSmall, color = tokens.mutedText)
                    }
                }
            }

            ThemedCard(containerColor = tokens.surfaceVariant) {
                Text("Discovery vs Library Additions", style = MaterialTheme.typography.titleMedium, color = tokens.primary)
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    "Tracks heard for the first time ever: ${disc.firstPlayedInPeriodCount} (${FormatUtils.formatListeningTime(disc.firstPlayedTotalMs)})",
                    style = MaterialTheme.typography.bodySmall
                )
                Text(
                    "Added to library in this period: ${disc.addedToLibraryInPeriodCount} (${disc.addedAndPlayedInPeriodCount} played · ${disc.addedUnplayedInPeriodCount} still unplayed)",
                    style = MaterialTheme.typography.bodySmall,
                    color = tokens.mutedText
                )
                if (disc.discoveredSongs.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(6.dp))
                    disc.discoveredSongs.take(5).forEach { s ->
                        Text(
                            "• ${s.title} (${s.artist}) — ${FormatUtils.formatListeningTime(s.totalMs)}",
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.clickable { onInspect(WrappedDrilldownTarget.Song(s)) }
                        )
                    }
                }
            }

            if (disc.dormantComebacks.isNotEmpty()) {
                ThemedCard(containerColor = tokens.surfaceVariant) {
                    Text("Dormant Track Comebacks (≥30d quiet)", style = MaterialTheme.typography.titleMedium, color = tokens.primary)
                    Spacer(modifier = Modifier.height(4.dp))
                    disc.dormantComebacks.take(6).forEach { cb ->
                        Text(
                            "• \"${cb.title}\" returned after ${cb.gapDays}d away (${cb.previousPlayDayKey} → ${cb.returnPlayDayKey})",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun WrappedHabitsAndModesSlide(report: WrappedReport) {
    val tokens = LocalPersonalThemeTokens.current
    val bm = report.extended.behaviorAndModes

    ThemedCard(modifier = Modifier.fillMaxSize().testTag("wrapped_slide_habits")) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text("Playback Modes, Seeks & Queue", style = MaterialTheme.typography.headlineSmall)
            Text(
                "Mode telemetry measured across ${bm.v9MeasuredSessionsCount} of ${bm.totalSessionsCount} sessions (post-upgrade).",
                style = MaterialTheme.typography.bodySmall,
                color = tokens.mutedText
            )

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StatMiniTile(
                    "Shuffle Used",
                    bm.shuffleOnPercent?.let { "${String.format(Locale.US, "%.0f", it)}%" } ?: "N/A",
                    Modifier.weight(1f)
                )
                StatMiniTile("Rewinds ↶", "${bm.totalBackwardSeekCount}", Modifier.weight(1f))
                StatMiniTile("Forwards ↷", "${bm.totalForwardSeekCount}", Modifier.weight(1f))
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StatMiniTile("Resumes", "${bm.totalResumeCount}", Modifier.weight(1f))
                StatMiniTile("Loop Replays", "${bm.totalReplayCount}", Modifier.weight(1f))
                StatMiniTile("Speed ≠1.0x", "${bm.nonDefaultSpeedSessions}", Modifier.weight(1f))
            }

            ThemedCard(containerColor = tokens.surfaceVariant) {
                Text("Repeat Modes & Queue Intent", style = MaterialTheme.typography.titleMedium, color = tokens.primary)
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    "Repeat OFF: ${bm.repeatOffCount} · ALL: ${bm.repeatAllCount} · ONE: ${bm.repeatOneCount}",
                    style = MaterialTheme.typography.bodySmall
                )
                Text(
                    "Play Next: ${bm.playNextEventsCount} · Add to Queue: ${bm.addToQueueEventsCount} · Shuffle Toggles: ${bm.shuffleToggleEventsCount}",
                    style = MaterialTheme.typography.bodySmall,
                    color = tokens.mutedText
                )
                if (bm.totalBackwardSeekDistanceMs + bm.totalForwardSeekDistanceMs > 0L) {
                    Text(
                        "Seek distance: ${FormatUtils.formatListeningTime(bm.totalBackwardSeekDistanceMs)} rewound · ${FormatUtils.formatListeningTime(bm.totalForwardSeekDistanceMs)} skipped ahead",
                        style = MaterialTheme.typography.bodySmall,
                        color = tokens.mutedText
                    )
                }
            }

            if (bm.topSources.isNotEmpty()) {
                ThemedCard(containerColor = tokens.surfaceVariant) {
                    Text("Where Music Started From", style = MaterialTheme.typography.titleMedium, color = tokens.primary)
                    Spacer(modifier = Modifier.height(4.dp))
                    bm.topSources.forEach { src ->
                        Text(
                            "${src.displayName}: ${FormatUtils.formatListeningTime(src.totalMs)} (${String.format(Locale.US, "%.1f", src.sharePercent)}% · ${src.sessionCount}x)",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun WrappedReceiptsAndJournalSlide(
    report: WrappedReport,
    onInspect: (WrappedDrilldownTarget) -> Unit
) {
    val tokens = LocalPersonalThemeTokens.current
    val receipts = report.extended.receipts
    val journal = report.journalInsights

    ThemedCard(modifier = Modifier.fillMaxSize().testTag("wrapped_slide_receipts")) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text("Documentary Receipts", style = MaterialTheme.typography.headlineSmall)
            Text("Tap any receipt card to inspect or play the track.", style = MaterialTheme.typography.bodySmall, color = tokens.mutedText)

            receipts.forEach { r ->
                ThemedCard(
                    containerColor = tokens.surfaceVariant,
                    onClick = { onInspect(WrappedDrilldownTarget.Receipt(r)) }
                ) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text(r.category, style = MaterialTheme.typography.labelSmall, color = tokens.primary)
                        Text(r.headlineMetric, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = tokens.primary)
                    }
                    Text(r.title, style = MaterialTheme.typography.titleSmall)
                    Text(r.detail, style = MaterialTheme.typography.bodySmall, color = tokens.mutedText)
                }
            }

            journal?.let { j ->
                ThemedCard(containerColor = tokens.primary.copy(alpha = 0.1f)) {
                    Text("Mood Journal Link (${j.qualifyingEntryCount} mood notes)", style = MaterialTheme.typography.titleMedium, color = tokens.primary)
                    j.peakMoodMonthLabel?.let {
                        Text("Peak Mood Month: $it (${FormatUtils.formatListeningTime(j.peakMoodMonthMs)})", style = MaterialTheme.typography.bodySmall)
                    }
                    j.topMoodArtists.forEach { ma ->
                        Text("• ${ma.mood} (${ma.entryCount}x) — ${ma.topArtist ?: "Mixed artists"}", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
    }
}
