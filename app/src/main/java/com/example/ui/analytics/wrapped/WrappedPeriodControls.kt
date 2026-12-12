package com.example.ui.analytics.wrapped

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.analytics.AnalyticsTimeUtils
import com.example.analytics.WrappedPeriod
import com.example.ui.theme.LocalPersonalThemeTokens

@Composable
fun WrappedPeriodSelectorStrip(
    currentPeriod: WrappedPeriod,
    availableYears: List<Int>,
    hasMonths: Boolean,
    onSelectPeriod: (WrappedPeriod) -> Unit,
    onOpenMonthPicker: () -> Unit,
    onOpenCustomRange: () -> Unit
) {
    val presets = remember(availableYears) {
        buildList {
            availableYears.forEach { yr -> add(WrappedPeriod.Year(yr)) }
            add(WrappedPeriod.Last7Days)
            add(WrappedPeriod.Last30Days)
            add(WrappedPeriod.Last90Days)
            add(WrappedPeriod.CurrentStreak)
            add(WrappedPeriod.AllTime)
        }
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = LocalPersonalThemeTokens.current.screenPadding),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        presets.forEach { opt ->
            FilterChip(
                selected = currentPeriod == opt,
                onClick = { onSelectPeriod(opt) },
                label = { Text(opt.label) },
                modifier = Modifier.testTag("wrapped_period_${opt.label.lowercase().replace(" ", "_")}")
            )
        }
        if (hasMonths) {
            FilterChip(
                selected = currentPeriod is WrappedPeriod.CalendarMonth,
                onClick = onOpenMonthPicker,
                leadingIcon = { Icon(Icons.Default.CalendarMonth, contentDescription = null, modifier = Modifier.size(16.dp)) },
                label = {
                    Text(
                        if (currentPeriod is WrappedPeriod.CalendarMonth) currentPeriod.label else "Month"
                    )
                },
                modifier = Modifier.testTag("wrapped_period_month_picker")
            )
        }
        FilterChip(
            selected = currentPeriod is WrappedPeriod.CustomRange,
            onClick = onOpenCustomRange,
            leadingIcon = { Icon(Icons.Default.DateRange, contentDescription = null, modifier = Modifier.size(16.dp)) },
            label = {
                Text(
                    if (currentPeriod is WrappedPeriod.CustomRange) currentPeriod.label else "Custom"
                )
            },
            modifier = Modifier.testTag("wrapped_period_custom_range")
        )
    }
}

@Composable
fun WrappedChapterBar(
    chapters: List<WrappedChapter>,
    currentIndex: Int,
    onSelectChapter: (Int) -> Unit,
    onOpenChapterMenu: () -> Unit
) {
    val tokens = LocalPersonalThemeTokens.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = tokens.screenPadding, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            modifier = Modifier
                .weight(1f)
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            chapters.forEachIndexed { idx, chapter ->
                val active = idx == currentIndex
                Surface(
                    shape = tokens.pillShape,
                    color = if (active) tokens.primary else tokens.surfaceVariant,
                    contentColor = if (active) tokens.onPrimary else tokens.onSurface,
                    modifier = Modifier
                        .clickable { onSelectChapter(idx) }
                        .testTag("wrapped_chapter_pill_${chapter.name.lowercase()}")
                ) {
                    Text(
                        text = "${idx + 1}. ${chapter.shortTitle}",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
            }
        }
        Spacer(modifier = Modifier.width(6.dp))
        Surface(
            shape = tokens.pillShape,
            color = tokens.surfaceVariant,
            modifier = Modifier
                .clickable(onClick = onOpenChapterMenu)
                .testTag("wrapped_chapter_jump_btn")
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.AutoMirrored.Filled.MenuBook, contentDescription = "Jump chapter", modifier = Modifier.size(15.dp), tint = tokens.primary)
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = "${(currentIndex + 1).coerceAtMost(chapters.size)}/${chapters.size}",
                    style = MaterialTheme.typography.labelSmall,
                    color = tokens.primary
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WrappedChapterJumpSheet(
    chapters: List<WrappedChapter>,
    currentIndex: Int,
    onJump: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    val tokens = LocalPersonalThemeTokens.current
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = tokens.surface,
        contentColor = tokens.onSurface
    ) {
        Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)) {
            Text("Jump to Chapter", style = MaterialTheme.typography.titleLarge)
            Spacer(modifier = Modifier.height(8.dp))
            LazyColumn(modifier = Modifier.fillMaxWidth()) {
                itemsIndexed(chapters) { idx, chapter ->
                    val selected = idx == currentIndex
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                onJump(idx)
                                onDismiss()
                            }
                            .padding(vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${idx + 1}.",
                            style = MaterialTheme.typography.titleSmall,
                            color = if (selected) tokens.primary else tokens.mutedText,
                            modifier = Modifier.width(30.dp)
                        )
                        Text(
                            text = chapter.fullTitle,
                            style = MaterialTheme.typography.titleMedium,
                            color = if (selected) tokens.primary else tokens.onSurface,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                            modifier = Modifier.weight(1f)
                        )
                        if (selected) {
                            Text("Active", style = MaterialTheme.typography.labelSmall, color = tokens.primary)
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@Composable
fun WrappedMonthPickerDialog(
    availableYearMonths: List<String>,
    onSelectMonth: (Int, Int) -> Unit,
    onDismiss: () -> Unit
) {
    val monthNames = remember {
        arrayOf("January", "February", "March", "April", "May", "June", "July", "August", "September", "October", "November", "December")
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Select Recorded Month") },
        text = {
            LazyColumn(modifier = Modifier.height(300.dp)) {
                itemsIndexed(availableYearMonths) { _, ym ->
                    val parts = ym.split("-")
                    val y = parts.getOrNull(0)?.toIntOrNull() ?: 2026
                    val m = parts.getOrNull(1)?.toIntOrNull()?.coerceIn(1, 12) ?: 1
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                onSelectMonth(y, m)
                                onDismiss()
                            }
                            .padding(vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("${monthNames[m - 1]} $y", style = MaterialTheme.typography.titleMedium)
                        Text(ym, style = MaterialTheme.typography.bodySmall, color = LocalPersonalThemeTokens.current.mutedText)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } }
    )
}

@Composable
fun WrappedCustomRangeDialog(
    initialStart: String,
    initialEnd: String,
    onApplyRange: (String, String) -> Unit,
    onDismiss: () -> Unit
) {
    var startText by remember { mutableStateOf(initialStart) }
    var endText by remember { mutableStateOf(initialEnd) }
    val valid = AnalyticsTimeUtils.parseEpochDay(startText.trim()) != null &&
        AnalyticsTimeUtils.parseEpochDay(endText.trim()) != null

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Custom Date Range") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "Enter local calendar dates in YYYY-MM-DD format.",
                    style = MaterialTheme.typography.bodySmall
                )
                OutlinedTextField(
                    value = startText,
                    onValueChange = { startText = it },
                    label = { Text("Start Date (YYYY-MM-DD)") },
                    singleLine = true,
                    modifier = Modifier.testTag("wrapped_custom_start_input")
                )
                OutlinedTextField(
                    value = endText,
                    onValueChange = { endText = it },
                    label = { Text("End Date (YYYY-MM-DD)") },
                    singleLine = true,
                    modifier = Modifier.testTag("wrapped_custom_end_input")
                )
                if (!valid) {
                    Text(
                        "Please enter valid dates like 2026-01-01.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = valid,
                onClick = {
                    onApplyRange(startText.trim(), endText.trim())
                    onDismiss()
                },
                modifier = Modifier.testTag("wrapped_custom_apply_btn")
            ) { Text("Apply") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
