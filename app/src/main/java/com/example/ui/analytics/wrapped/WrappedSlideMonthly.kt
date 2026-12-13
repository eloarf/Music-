package com.example.ui.analytics.wrapped

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.TrendingDown
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.analytics.WrappedMonthlyStoryStat
import com.example.analytics.WrappedReport
import com.example.core.FormatUtils
import com.example.ui.components.ArtworkImage
import com.example.ui.components.ThemedCard
import com.example.ui.theme.LocalPersonalThemeTokens
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WrappedMonthlyStorySlide(
    report: WrappedReport,
    onInspect: (WrappedDrilldownTarget) -> Unit
) {
    val tokens = LocalPersonalThemeTokens.current
    val timeline = report.extended.monthlyTimeline
    val months = timeline.months
    var selectedMonthKey by remember(timeline.months) {
        mutableStateOf(
            timeline.peakListeningMonthKey ?: months.firstOrNull { it.hasData }?.monthKey
                ?: months.firstOrNull()?.monthKey
        )
    }
    val selectedMonth = months.firstOrNull { it.monthKey == selectedMonthKey } ?: months.firstOrNull()
    val maxMonthMs = (months.maxOfOrNull { it.totalMs } ?: 1L).coerceAtLeast(1L)
    val peakMonth = months.firstOrNull { it.monthKey == timeline.peakListeningMonthKey }

    ThemedCard(modifier = Modifier.fillMaxSize().testTag("wrapped_slide_monthly_story")) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.CalendarMonth, contentDescription = null, tint = tokens.primary)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Monthly Storytelling & Timeline", style = MaterialTheme.typography.headlineSmall)
            }

            if (months.isEmpty()) {
                Text(
                    text = "No monthly timeline buckets are available for this period.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = tokens.mutedText
                )
            } else {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StatMiniTile(
                        label = "Peak Month",
                        value = peakMonth?.let { "${it.monthLabel} (${FormatUtils.formatListeningTime(it.totalMs)})" } ?: "—",
                        modifier = Modifier.weight(1f)
                    )
                    StatMiniTile(
                        label = "Discoveries",
                        value = "${timeline.totalDiscoveriesAcrossMonths} new",
                        modifier = Modifier.weight(1f)
                    )
                }

                timeline.biggestJumpHeadline?.let { headline ->
                    ThemedCard(containerColor = tokens.primary.copy(alpha = 0.1f)) {
                        Text(
                            text = "Biggest Month-to-Month Shift",
                            style = MaterialTheme.typography.labelMedium,
                            color = tokens.primary
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(headline, style = MaterialTheme.typography.bodySmall)
                    }
                }

                // Interactive Visual Bar Timeline
                ThemedCard(containerColor = tokens.surfaceVariant) {
                    Text(
                        text = "Monthly Listening Pulse (tap any bar or month chip)",
                        style = MaterialTheme.typography.titleSmall,
                        color = tokens.primary
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Canvas(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(110.dp)
                            .testTag("wrapped_monthly_timeline_chart")
                            .pointerInput(months) {
                                detectTapGestures { offset ->
                                    if (months.isNotEmpty() && size.width > 0) {
                                        val idx = ((offset.x / size.width.toFloat()) * months.size.toFloat())
                                            .toInt()
                                            .coerceIn(0, months.lastIndex)
                                        val tapped = months[idx]
                                        selectedMonthKey = tapped.monthKey
                                        onInspect(WrappedDrilldownTarget.MonthStory(tapped))
                                    }
                                }
                            }
                    ) {
                        val barSlot = size.width / months.size.coerceAtLeast(1).toFloat()
                        val gap = (barSlot * 0.18f).coerceIn(3f, 10f)
                        val barW = (barSlot - gap).coerceAtLeast(4f)
                        months.forEachIndexed { idx, m ->
                            val frac = if (m.totalMs > 0L) (m.totalMs.toFloat() / maxMonthMs.toFloat()).coerceIn(0.06f, 1f) else 0.04f
                            val barH = (size.height - 10f) * frac
                            val isSelected = m.monthKey == selectedMonthKey
                            val isPeak = m.monthKey == timeline.peakListeningMonthKey
                            val color = when {
                                !m.hasData -> tokens.mutedText.copy(alpha = 0.22f)
                                isSelected -> tokens.primary
                                isPeak -> tokens.secondary
                                m.isIncompleteMonth -> tokens.primary.copy(alpha = 0.45f)
                                else -> tokens.primary.copy(alpha = 0.7f)
                            }
                            drawRoundRect(
                                color = color,
                                topLeft = Offset(idx * barSlot + gap / 2f, size.height - barH),
                                size = Size(barW, barH),
                                cornerRadius = CornerRadius(6f, 6f)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        months.forEach { m ->
                            FilterChip(
                                selected = m.monthKey == selectedMonthKey,
                                onClick = { selectedMonthKey = m.monthKey },
                                label = {
                                    Text(
                                        text = m.monthLabel + if (m.isIncompleteMonth && m.hasData) "*" else "",
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                },
                                modifier = Modifier
                                    .defaultMinSize(minHeight = 48.dp)
                                    .testTag("wrapped_month_chip_${m.monthKey}")
                            )
                        }
                    }

                    selectedMonth?.let { cur ->
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(tokens.cardShape)
                                .background(tokens.surface.copy(alpha = 0.7f))
                                .clickable { onInspect(WrappedDrilldownTarget.MonthStory(cur)) }
                                .padding(10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${cur.fullMonthLabel} Snapshot",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = tokens.primary
                                )
                                Text(
                                    text = if (cur.hasData) {
                                        "${FormatUtils.formatListeningTime(cur.totalMs)} · ${cur.qualifiedPlays} qualified · ${cur.uniqueSongs} tracks"
                                    } else {
                                        cur.incompleteDisclosure ?: "No listening logged"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = tokens.mutedText
                                )
                            }
                            Text(
                                text = "Inspect →",
                                style = MaterialTheme.typography.labelMedium,
                                color = tokens.primary,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }

                // Detailed Month Story Cards
                Text("Month-by-Month Story Cards", style = MaterialTheme.typography.titleMedium)
                months.forEach { month ->
                    MonthStoryRowCard(
                        month = month,
                        isSelected = month.monthKey == selectedMonthKey,
                        onClick = {
                            selectedMonthKey = month.monthKey
                            onInspect(WrappedDrilldownTarget.MonthStory(month))
                        }
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MonthStoryRowCard(
    month: WrappedMonthlyStoryStat,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    val tokens = LocalPersonalThemeTokens.current
    val container = if (isSelected) tokens.surfaceVariant else tokens.surfaceVariant.copy(alpha = 0.65f)
    ThemedCard(
        containerColor = container,
        onClick = onClick,
        modifier = Modifier.testTag("wrapped_month_card_${month.monthKey}")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = month.fullMonthLabel,
                    style = MaterialTheme.typography.titleMedium,
                    color = if (month.hasData) tokens.onSurface else tokens.mutedText
                )
                if (month.hasData) {
                    Text(
                        text = "${month.hoursPart}h ${month.minutesPart}m · ${String.format(Locale.US, "%.1f", month.timeShareOfPeriodPercent)}% of period · ${month.qualifiedPlays} plays",
                        style = MaterialTheme.typography.bodySmall,
                        color = tokens.primary
                    )
                } else {
                    Text(
                        text = "No listening recorded",
                        style = MaterialTheme.typography.bodySmall,
                        color = tokens.mutedText
                    )
                }
            }
            month.deltaFromPrevious?.let { delta ->
                MonthDeltaBadge(delta = delta)
            }
        }

        if (month.isIncompleteMonth && month.incompleteDisclosure != null) {
            Spacer(modifier = Modifier.height(6.dp))
            Surface(
                shape = tokens.pillShape,
                color = tokens.primary.copy(alpha = 0.12f)
            ) {
                Text(
                    text = month.incompleteDisclosure,
                    style = MaterialTheme.typography.labelSmall,
                    color = tokens.onSurface,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
        }

        if (month.hasData) {
            Spacer(modifier = Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                ArtworkImage(
                    artworkPath = month.topSongArtworkPath ?: month.topAlbumArtworkPath,
                    title = month.topSongTitle ?: month.fullMonthLabel,
                    size = 42.dp
                )
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    month.topSongTitle?.let { songTitle ->
                        Text(
                            text = "#1 $songTitle",
                            style = MaterialTheme.typography.titleSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Text(
                        text = listOfNotNull(
                            month.topArtistName?.let { "Artist: $it (${String.format(Locale.US, "%.0f", month.topArtistSharePercent)}%)" },
                            month.topAlbumName?.let { "Album: $it" }
                        ).joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall,
                        color = tokens.mutedText,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                month.topGenreName?.let { genreName ->
                    Surface(shape = tokens.pillShape, color = tokens.surface) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        ) {
                            month.topGenreColorHex?.let { hex ->
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(Color(hex.toInt()))
                                )
                                Spacer(modifier = Modifier.width(5.dp))
                            }
                            Text(
                                text = "$genreName (${String.format(Locale.US, "%.0f", month.topGenreSharePercent)}%)",
                                style = MaterialTheme.typography.labelSmall
                            )
                        }
                    }
                }
                if (month.newDiscoveriesCount > 0) {
                    MonthMiniBadge("${month.newDiscoveriesCount} new")
                }
                if (month.rediscoveredSongsCount > 0) {
                    MonthMiniBadge("${month.rediscoveredSongsCount} rediscovered")
                }
                MonthMiniBadge("${String.format(Locale.US, "%.0f", month.completionRatePercent)}% comp · ${String.format(Locale.US, "%.0f", month.skipRatePercent)}% skip")
            }
        }
    }
}

@Composable
private fun MonthDeltaBadge(delta: com.example.analytics.WrappedMonthToMonthDelta) {
    val tokens = LocalPersonalThemeTokens.current
    val pct = delta.listeningTimeDeltaPercent
    val label = when {
        !delta.hasBaseline -> "No prior baseline"
        pct != null -> "${if (pct >= 0) "+" else ""}${String.format(Locale.US, "%.0f", pct)}% vs ${delta.previousMonthLabel}"
        delta.listeningTimeDeltaMs < 0L -> "-100% vs ${delta.previousMonthLabel}"
        else -> "0% vs ${delta.previousMonthLabel}"
    }
    val isUp = delta.hasBaseline && delta.listeningTimeDeltaMs >= 0L
    Surface(
        shape = tokens.pillShape,
        color = if (!delta.hasBaseline) tokens.surface else if (isUp) tokens.primary.copy(alpha = 0.16f) else tokens.secondary.copy(alpha = 0.16f)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        ) {
            if (delta.hasBaseline) {
                Icon(
                    imageVector = if (isUp) Icons.AutoMirrored.Filled.TrendingUp else Icons.AutoMirrored.Filled.TrendingDown,
                    contentDescription = null,
                    tint = if (isUp) tokens.primary else tokens.secondary,
                    modifier = Modifier.size(14.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = if (!delta.hasBaseline) tokens.mutedText else if (isUp) tokens.primary else tokens.secondary
            )
        }
    }
}

@Composable
private fun MonthMiniBadge(text: String) {
    val tokens = LocalPersonalThemeTokens.current
    Surface(shape = tokens.pillShape, color = tokens.surface) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = tokens.mutedText,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
        )
    }
}
