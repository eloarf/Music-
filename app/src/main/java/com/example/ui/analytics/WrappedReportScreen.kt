package com.example.ui.analytics

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.AutoStories
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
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
import com.example.analytics.CalendarHeatmapDay
import com.example.analytics.JournalInsightStat
import com.example.analytics.WrappedPeriod
import com.example.analytics.WrappedReport
import com.example.core.FormatUtils
import com.example.ui.components.ArtworkImage
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.ThemedCard
import com.example.ui.theme.LocalPersonalThemeTokens
import java.util.Locale
import kotlin.math.ceil

private enum class WrappedSlide {
    OVERVIEW,
    CLOCK_RHYTHM,
    CALENDAR_HEATMAP,
    TOP_SONGS_OBSESSION,
    MONTHLY_TIMELINE,
    HABITS_VINTAGE,
    JOURNAL_INSIGHTS,
    ARTISTS_TAGS
}

@Composable
fun WrappedReportScreen(
    viewModel: AnalyticsViewModel,
    onBack: () -> Unit
) {
    val report by viewModel.wrappedReport.collectAsStateWithLifecycle()
    val period by viewModel.wrappedPeriod.collectAsStateWithLifecycle()
    val availableYears by viewModel.availableYears.collectAsStateWithLifecycle()
    val tokens = LocalPersonalThemeTokens.current

    val periodOptions = remember(availableYears) {
        buildList {
            add(WrappedPeriod.Last7Days)
            add(WrappedPeriod.Last30Days)
            availableYears.forEach { year -> add(WrappedPeriod.Year(year)) }
            add(WrappedPeriod.AllTime)
        }
    }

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
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = tokens.screenPadding),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            periodOptions.forEach { opt ->
                FilterChip(
                    selected = period == opt,
                    onClick = { viewModel.refreshWrappedReport(opt) },
                    label = { Text(opt.label) },
                    modifier = Modifier.testTag("wrapped_period_${opt.label.lowercase().replace(" ", "_")}")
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
            val slides = remember(current.period, current.journalInsights != null) {
                buildList {
                    add(WrappedSlide.OVERVIEW)
                    add(WrappedSlide.CLOCK_RHYTHM)
                    add(WrappedSlide.CALENDAR_HEATMAP)
                    add(WrappedSlide.TOP_SONGS_OBSESSION)
                    add(WrappedSlide.MONTHLY_TIMELINE)
                    add(WrappedSlide.HABITS_VINTAGE)
                    if (current.journalInsights != null) {
                        add(WrappedSlide.JOURNAL_INSIGHTS)
                    }
                    add(WrappedSlide.ARTISTS_TAGS)
                }
            }

            key(current.period, slides.size) {
                val pagerState = rememberPagerState(pageCount = { slides.size })
                HorizontalPager(
                    state = pagerState,
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .testTag("wrapped_pager")
                ) { page ->
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = tokens.screenPadding, vertical = 8.dp)
                    ) {
                        when (slides[page]) {
                            WrappedSlide.OVERVIEW -> WrappedOverviewSlide(current)
                            WrappedSlide.CLOCK_RHYTHM -> WrappedClockAndRhythmSlide(current)
                            WrappedSlide.CALENDAR_HEATMAP -> WrappedCalendarHeatmapSlide(current)
                            WrappedSlide.TOP_SONGS_OBSESSION -> WrappedTopSongsSlide(current)
                            WrappedSlide.MONTHLY_TIMELINE -> WrappedMonthlyTimelineSlide(current)
                            WrappedSlide.HABITS_VINTAGE -> WrappedHabitsAndVintageSlide(current)
                            WrappedSlide.JOURNAL_INSIGHTS -> {
                                current.journalInsights?.let { WrappedJournalSlide(current, it) }
                            }
                            WrappedSlide.ARTISTS_TAGS -> WrappedTopArtistsAndTagsSlide(current)
                        }
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 16.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    repeat(slides.size) { idx ->
                        val active = pagerState.currentPage == idx
                        Box(
                            modifier = Modifier
                                .padding(horizontal = 4.dp)
                                .size(if (active) 10.dp else 7.dp)
                                .clip(CircleShape)
                                .background(if (active) tokens.primary else tokens.mutedText.copy(alpha = 0.35f))
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun WrappedOverviewSlide(report: WrappedReport) {
    val tokens = LocalPersonalThemeTokens.current
    Surface(
        modifier = Modifier
            .fillMaxSize()
            .testTag("wrapped_slide_overview"),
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
                    .verticalScroll(rememberScrollState())
                    .padding(22.dp),
                verticalArrangement = Arrangement.Bottom
            ) {
                Spacer(modifier = Modifier.height(110.dp))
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
                Spacer(modifier = Modifier.height(18.dp))
                ThemedCard(containerColor = tokens.surfaceVariant) {
                    Text("LISTENER ARCHETYPE", style = MaterialTheme.typography.labelSmall, color = tokens.accent)
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(report.listenerArchetype, style = MaterialTheme.typography.headlineMedium, color = tokens.onSurface)
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(report.archetypeReason, style = MaterialTheme.typography.bodySmall, color = tokens.mutedText)
                    if (report.archetypeReasons.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(10.dp))
                        report.archetypeReasons.take(2).forEach { reason ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(vertical = 2.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(6.dp)
                                        .clip(CircleShape)
                                        .background(tokens.primary)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = reason,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = tokens.onSurface
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun WrappedClockAndRhythmSlide(report: WrappedReport) {
    val tokens = LocalPersonalThemeTokens.current
    val clock = report.listeningClock
    val peakHour = clock.hourlyMinutes.indices.maxByOrNull { clock.hourlyMinutes[it] } ?: 0
    val maxHourMin = (clock.hourlyMinutes.maxOrNull() ?: 0L).coerceAtLeast(1L)
    val maxCellMin = (clock.weekdayHourHeatmap.flatten().maxOrNull() ?: 0L).coerceAtLeast(1L)
    val dayShort = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")

    ThemedCard(
        modifier = Modifier
            .fillMaxSize()
            .testTag("wrapped_slide_clock"),
        containerColor = tokens.surfaceVariant
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "Your Listening Clock",
                style = MaterialTheme.typography.headlineMedium,
                color = tokens.onSurface
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ThemedCard(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Schedule, contentDescription = null, tint = tokens.primary, modifier = Modifier.size(20.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("PEAK TIME", style = MaterialTheme.typography.labelSmall, color = tokens.mutedText)
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(report.peakTimeOfDayLabel, style = MaterialTheme.typography.titleSmall, color = tokens.primary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(report.peakHourRange, style = MaterialTheme.typography.labelSmall, color = tokens.mutedText)
                }
                ThemedCard(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.LocalFireDepartment, contentDescription = null, tint = tokens.accent, modifier = Modifier.size(20.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("STREAK", style = MaterialTheme.typography.labelSmall, color = tokens.mutedText)
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text("${report.longestStreakDays} day(s)", style = MaterialTheme.typography.titleSmall, color = tokens.onSurface)
                    Text("${report.completionRatePercent}% finished", style = MaterialTheme.typography.labelSmall, color = tokens.secondary)
                }
            }

            ThemedCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("24-Hour Histogram", style = MaterialTheme.typography.titleSmall, color = tokens.onSurface)
                    Text(
                        text = String.format(Locale.US, "Peak %02d:00 (%dm)", peakHour, clock.hourlyMinutes.getOrElse(peakHour) { 0L }),
                        style = MaterialTheme.typography.labelSmall,
                        color = tokens.primary
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(92.dp)
                ) {
                    val slotW = size.width / 24f
                    val barW = (slotW * 0.66f).coerceAtLeast(3.dp.toPx())
                    clock.hourlyMinutes.forEachIndexed { hr, mins ->
                        val ratio = (mins.toFloat() / maxHourMin.toFloat()).coerceIn(0f, 1f)
                        val barH = if (mins > 0L) (size.height * ratio).coerceAtLeast(4.dp.toPx()) else 2.dp.toPx()
                        val left = hr * slotW + (slotW - barW) / 2f
                        drawRoundRect(
                            color = when {
                                mins <= 0L -> tokens.onSurface.copy(alpha = 0.09f)
                                hr == peakHour -> tokens.accent
                                else -> tokens.primary
                            },
                            topLeft = Offset(left, size.height - barH),
                            size = Size(barW, barH),
                            cornerRadius = CornerRadius(4f, 4f)
                        )
                    }
                }
                Spacer(modifier = Modifier.height(4.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    listOf("0h", "6h", "12h", "18h", "23h").forEach { lbl ->
                        Text(lbl, style = MaterialTheme.typography.labelSmall, color = tokens.mutedText)
                    }
                }
            }

            ThemedCard {
                Text("Weekday × Hour Intensity", style = MaterialTheme.typography.titleSmall, color = tokens.onSurface)
                Spacer(modifier = Modifier.height(8.dp))
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    for (dayIdx in 0..6) {
                        val rowHours = clock.weekdayHourHeatmap.getOrElse(dayIdx) { List(24) { 0L } }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = dayShort[dayIdx],
                                style = MaterialTheme.typography.labelSmall,
                                color = tokens.mutedText,
                                modifier = Modifier.width(32.dp)
                            )
                            Canvas(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(14.dp)
                            ) {
                                val cellSlot = size.width / 24f
                                val gap = 1.5.dp.toPx()
                                val cellW = (cellSlot - gap).coerceAtLeast(2f)
                                rowHours.forEachIndexed { hr, mins ->
                                    val alpha = if (mins <= 0L) 0.08f else (0.22f + 0.78f * (mins.toFloat() / maxCellMin.toFloat())).coerceIn(0.2f, 1f)
                                    val cellColor = if (mins <= 0L) tokens.onSurface.copy(alpha = 0.08f) else tokens.primary.copy(alpha = alpha)
                                    drawRoundRect(
                                        color = cellColor,
                                        topLeft = Offset(hr * cellSlot, 0f),
                                        size = Size(cellW, size.height),
                                        cornerRadius = CornerRadius(3f, 3f)
                                    )
                                }
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(4.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 32.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    listOf("0", "6", "12", "18", "23").forEach { lbl ->
                        Text(lbl, style = MaterialTheme.typography.labelSmall, color = tokens.mutedText)
                    }
                }
            }
        }
    }
}

@Composable
private fun WrappedCalendarHeatmapSlide(report: WrappedReport) {
    val tokens = LocalPersonalThemeTokens.current
    val days = report.calendarHeatmap
    val activeDays = remember(days) { days.count { it.minutes > 0L } }
    val peakDay = remember(days) { days.maxByOrNull { it.minutes } }
    val maxDayMin = (peakDay?.minutes ?: 0L).coerceAtLeast(1L)

    ThemedCard(
        modifier = Modifier
            .fillMaxSize()
            .testTag("wrapped_slide_calendar"),
        containerColor = tokens.surfaceVariant
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.CalendarMonth, contentDescription = null, tint = tokens.primary)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Calendar Heatmap", style = MaterialTheme.typography.headlineMedium, color = tokens.onSurface)
            }
            Text(
                text = "$activeDays active listening day(s) across ${days.size} tracked day(s)",
                style = MaterialTheme.typography.bodyMedium,
                color = tokens.mutedText
            )

            ThemedCard {
                if (days.isEmpty()) {
                    Text("No calendar data yet.", style = MaterialTheme.typography.bodySmall, color = tokens.mutedText)
                } else {
                    val leadingOffset = days.first().weekdayMon0.coerceIn(0, 6)
                    val totalSlots = leadingOffset + days.size
                    val weekCount = ceil(totalSlots / 7.0).toInt().coerceAtLeast(1)

                    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
                        Column(
                            modifier = Modifier.padding(end = 6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            listOf("M", "T", "W", "T", "F", "S", "S").forEach { d ->
                                Box(modifier = Modifier.height(14.dp), contentAlignment = Alignment.CenterStart) {
                                    Text(d, style = MaterialTheme.typography.labelSmall, color = tokens.mutedText)
                                }
                            }
                        }

                        BoxWithConstraints(modifier = Modifier.weight(1f)) {
                            val cellPitch = 18.dp
                            val neededWidth = cellPitch * weekCount
                            val canvasModifier = if (neededWidth > maxWidth) {
                                Modifier
                                    .horizontalScroll(rememberScrollState())
                                    .width(neededWidth)
                            } else {
                                Modifier.fillMaxWidth()
                            }

                            Canvas(
                                modifier = canvasModifier.height(124.dp)
                            ) {
                                val stepX = if (weekCount <= 12) size.width / weekCount else cellPitch.toPx()
                                val stepY = size.height / 7f
                                val gap = 3.dp.toPx()
                                val side = minOf(stepX - gap, stepY - gap).coerceAtLeast(6.dp.toPx())

                                days.forEachIndexed { idx, day ->
                                    val slot = leadingOffset + idx
                                    val col = slot / 7
                                    val row = slot % 7
                                    val alpha = if (day.minutes <= 0L) 0f else (0.25f + 0.75f * (day.minutes.toFloat() / maxDayMin.toFloat())).coerceIn(0.25f, 1f)
                                    val color = if (day.minutes <= 0L) {
                                        tokens.onSurface.copy(alpha = 0.08f)
                                    } else {
                                        tokens.primary.copy(alpha = alpha)
                                    }
                                    drawRoundRect(
                                        color = color,
                                        topLeft = Offset(col * stepX, row * stepY),
                                        size = Size(side, side),
                                        cornerRadius = CornerRadius(4f, 4f)
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Less", style = MaterialTheme.typography.labelSmall, color = tokens.mutedText)
                        Spacer(modifier = Modifier.width(6.dp))
                        listOf(0.08f, 0.28f, 0.52f, 0.76f, 1.0f).forEachIndexed { i, alpha ->
                            Box(
                                modifier = Modifier
                                    .padding(horizontal = 2.dp)
                                    .size(10.dp)
                                    .clip(RoundedCornerShape(2.dp))
                                    .background(if (i == 0) tokens.onSurface.copy(alpha = alpha) else tokens.primary.copy(alpha = alpha))
                            )
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("More", style = MaterialTheme.typography.labelSmall, color = tokens.mutedText)
                    }
                }
            }

            if (peakDay != null && peakDay.minutes > 0L) {
                ThemedCard {
                    Text("PEAK CALENDAR DAY", style = MaterialTheme.typography.labelSmall, color = tokens.accent)
                    Spacer(modifier = Modifier.height(4.dp))
                    Text("${peakDay.dateKey} · ${peakDay.minutes} min", style = MaterialTheme.typography.titleMedium, color = tokens.onSurface)
                }
            }
        }
    }
}

@Composable
private fun WrappedTopSongsSlide(report: WrappedReport) {
    val tokens = LocalPersonalThemeTokens.current
    ThemedCard(
        modifier = Modifier
            .fillMaxSize()
            .testTag("wrapped_slide_top_songs")
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text("Your Top Tracks", style = MaterialTheme.typography.headlineLarge, color = tokens.primary)
            Spacer(modifier = Modifier.height(4.dp))
            report.topSongs.forEachIndexed { idx, song ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "${idx + 1}",
                        style = MaterialTheme.typography.headlineMedium,
                        color = if (idx == 0) tokens.primary else tokens.mutedText,
                        modifier = Modifier.width(34.dp)
                    )
                    ArtworkImage(artworkPath = song.artworkPath, title = song.name, size = 48.dp)
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(song.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(song.subtitle, style = MaterialTheme.typography.bodySmall, color = tokens.mutedText, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Text(
                        text = FormatUtils.formatListeningTime(song.totalMs),
                        style = MaterialTheme.typography.labelLarge,
                        color = tokens.primary
                    )
                }
            }

            report.obsession?.let { obs ->
                Spacer(modifier = Modifier.height(6.dp))
                ThemedCard(containerColor = tokens.surfaceVariant) {
                    Text("7-DAY OBSESSION", style = MaterialTheme.typography.labelSmall, color = tokens.accent)
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        ArtworkImage(artworkPath = obs.artworkPath, title = obs.songTitle, size = 46.dp)
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(obs.songTitle, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(obs.artist, style = MaterialTheme.typography.bodySmall, color = tokens.mutedText, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                text = "${obs.qualifiedPlays} plays (${FormatUtils.formatListeningTime(obs.totalMs)}) · ${obs.startDateKey} to ${obs.endDateKey}",
                                style = MaterialTheme.typography.labelSmall,
                                color = tokens.primary
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun WrappedMonthlyTimelineSlide(report: WrappedReport) {
    val tokens = LocalPersonalThemeTokens.current
    ThemedCard(
        modifier = Modifier
            .fillMaxSize()
            .testTag("wrapped_slide_monthly"),
        containerColor = tokens.surfaceVariant
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text("Monthly Soundtracks", style = MaterialTheme.typography.headlineMedium, color = tokens.onSurface)
            Text("Your most-played track for each month", style = MaterialTheme.typography.bodySmall, color = tokens.mutedText)
            Spacer(modifier = Modifier.height(4.dp))

            if (report.monthlyTopSongs.isEmpty()) {
                Text("No monthly timeline recorded yet.", style = MaterialTheme.typography.bodySmall, color = tokens.mutedText)
            } else {
                report.monthlyTopSongs.forEach { row ->
                    ThemedCard {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = row.monthLabel,
                                style = MaterialTheme.typography.titleSmall,
                                color = tokens.primary,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.width(64.dp)
                            )
                            if (row.songTitle == null) {
                                Text(
                                    text = "No plays recorded",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = tokens.mutedText
                                )
                            } else {
                                ArtworkImage(artworkPath = row.artworkPath, title = row.songTitle, size = 36.dp)
                                Spacer(modifier = Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(row.songTitle, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(
                                        text = "${row.artist.orEmpty()} · ${row.playCount} plays",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = tokens.mutedText,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Text(
                                    text = FormatUtils.formatListeningTime(row.totalMs),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = tokens.secondary
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun WrappedHabitsAndVintageSlide(report: WrappedReport) {
    val tokens = LocalPersonalThemeTokens.current
    ThemedCard(
        modifier = Modifier
            .fillMaxSize()
            .testTag("wrapped_slide_habits"),
        containerColor = tokens.surfaceVariant
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text("Highlights & Habits", style = MaterialTheme.typography.headlineMedium, color = tokens.onSurface)

            report.biggestDay?.let { day ->
                ThemedCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.EmojiEvents, contentDescription = null, tint = tokens.primary)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("BIGGEST DAY", style = MaterialTheme.typography.labelSmall, color = tokens.mutedText)
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text("${day.localDayKey} · ${FormatUtils.formatListeningTime(day.totalMs)}", style = MaterialTheme.typography.titleMedium, color = tokens.primary)
                    Text(
                        text = "${day.playCount} sessions" + (day.topSongTitle?.let { " · Top: $it" } ?: ""),
                        style = MaterialTheme.typography.bodySmall,
                        color = tokens.mutedText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            report.longestStretch?.let { stretch ->
                ThemedCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Timer, contentDescription = null, tint = tokens.accent)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("LONGEST STRETCH", style = MaterialTheme.typography.labelSmall, color = tokens.mutedText)
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "${FormatUtils.formatListeningTime(stretch.totalListenedMs)} across ${stretch.sessionCount} track(s)",
                        style = MaterialTheme.typography.titleMedium,
                        color = tokens.onSurface
                    )
                    Text(
                        text = "${stretch.localDayKey}" + (stretch.topSongTitle?.let { " · Anchored by $it" } ?: ""),
                        style = MaterialTheme.typography.bodySmall,
                        color = tokens.mutedText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // Library Vintage + Discovery
            ThemedCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Explore, contentDescription = null, tint = tokens.secondary)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("VINTAGE & DISCOVERY", style = MaterialTheme.typography.labelSmall, color = tokens.mutedText)
                }
                Spacer(modifier = Modifier.height(6.dp))
                val v = report.libraryVintage
                val knownTotal = v.newMusicMs + v.oldMusicMs
                if (knownTotal > 0L) {
                    val newWeight = v.newPercent.toFloat().coerceAtLeast(1f)
                    val oldWeight = v.oldPercent.toFloat().coerceAtLeast(1f)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(10.dp)
                            .clip(RoundedCornerShape(5.dp))
                    ) {
                        Box(modifier = Modifier.weight(newWeight).fillMaxHeight().background(tokens.primary))
                        Box(modifier = Modifier.weight(oldWeight).fillMaxHeight().background(tokens.secondary))
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = String.format(Locale.US, "%.0f%% Newer additions · %.0f%% Library classics", v.newPercent, v.oldPercent),
                        style = MaterialTheme.typography.bodySmall,
                        color = tokens.onSurface
                    )
                } else {
                    Text(
                        text = "Library date metadata unavailable for played tracks.",
                        style = MaterialTheme.typography.bodySmall,
                        color = tokens.mutedText
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "${report.discoveryRate.newlyDiscoveredCount} first-ever track discovery(s) in this period",
                    style = MaterialTheme.typography.labelMedium,
                    color = tokens.primary
                )
            }

            // Skip analytics
            val skip = report.skipAnalytics
            ThemedCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.SkipNext, contentDescription = null, tint = tokens.primary)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("SKIP ANALYTICS", style = MaterialTheme.typography.labelSmall, color = tokens.mutedText)
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = String.format(
                        Locale.US,
                        "%.1f%% explicit skip rate (%d skips · %d seek-aways · %d completed)",
                        skip.overallSkipRatePercent,
                        skip.explicitSkipCount,
                        skip.seekAwayCount,
                        skip.naturalEndCount
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = tokens.onSurface
                )
                if (skip.mostSkippedSongs.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(6.dp))
                    skip.mostSkippedSongs.forEach { s ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 2.dp),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = s.songTitle,
                                style = MaterialTheme.typography.labelMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = String.format(Locale.US, "%.0f%% (%d/%d)", s.skipRatePercent, s.skipCount, s.qualifyingSessionCount),
                                style = MaterialTheme.typography.labelSmall,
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
private fun WrappedJournalSlide(
    report: WrappedReport,
    journal: JournalInsightStat
) {
    val tokens = LocalPersonalThemeTokens.current
    ThemedCard(
        modifier = Modifier
            .fillMaxSize()
            .testTag("wrapped_slide_journal"),
        containerColor = tokens.surfaceVariant
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.AutoStories, contentDescription = null, tint = tokens.accent)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Journal & Mood Tie-In", style = MaterialTheme.typography.headlineMedium, color = tokens.onSurface)
            }
            Text(
                text = "Based on ${journal.qualifyingEntryCount} mood-tagged journal reflections during ${report.period.label}.",
                style = MaterialTheme.typography.bodyMedium,
                color = tokens.mutedText
            )

            journal.peakMoodMonthLabel?.let { combo ->
                ThemedCard {
                    Text("PEAK MOOD & MONTH", style = MaterialTheme.typography.labelSmall, color = tokens.accent)
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(combo, style = MaterialTheme.typography.titleLarge, color = tokens.primary)
                    Text(
                        text = "${FormatUtils.formatListeningTime(journal.peakMoodMonthMs)} listened that month",
                        style = MaterialTheme.typography.bodySmall,
                        color = tokens.mutedText
                    )
                }
            }

            if (journal.topMoodArtists.isNotEmpty()) {
                ThemedCard {
                    Text("TOP MOODS & SOUNDTRACK ARTISTS", style = MaterialTheme.typography.labelSmall, color = tokens.mutedText)
                    Spacer(modifier = Modifier.height(8.dp))
                    journal.topMoodArtists.forEach { m ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(m.mood, style = MaterialTheme.typography.titleMedium, color = tokens.primary)
                                Text("${m.entryCount} entries", style = MaterialTheme.typography.labelSmall, color = tokens.mutedText)
                            }
                            Text(
                                text = m.topArtist ?: "Mixed artists",
                                style = MaterialTheme.typography.bodyMedium,
                                color = tokens.onSurface
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun WrappedTopArtistsAndTagsSlide(report: WrappedReport) {
    val tokens = LocalPersonalThemeTokens.current
    ThemedCard(
        modifier = Modifier
            .fillMaxSize()
            .testTag("wrapped_slide_artists"),
        containerColor = tokens.surfaceVariant
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
        ) {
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
                        Text(
                            "#${idx + 1} ${artist.name}",
                            style = MaterialTheme.typography.bodyLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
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
}

