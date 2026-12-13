package com.example.ui.journal

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.ViewAgenda
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.database.entity.JournalEntryEntity
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.JournalEntryEditorDialog
import com.example.ui.components.ThemedCard
import com.example.ui.theme.LocalPersonalThemeTokens
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun JournalScreen(
    viewModel: JournalViewModel,
    onBack: () -> Unit
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val searchQueryText by viewModel.searchQueryText.collectAsStateWithLifecycle()
    val tokens = LocalPersonalThemeTokens.current

    var showCreateDialog by remember { mutableStateOf(false) }
    var editingEntry by remember { mutableStateOf<JournalEntryEntity?>(null) }
    var deleteConfirmEntry by remember { mutableStateOf<JournalEntryEntity?>(null) }
    var showExportMenu by remember { mutableStateOf(false) }

    val exportMarkdownLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/markdown"),
        onResult = { uri -> if (uri != null) viewModel.exportMarkdown(uri) }
    )
    val exportJsonLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json"),
        onResult = { uri -> if (uri != null) viewModel.exportJson(uri) }
    )

    val calNow = remember { Calendar.getInstance() }
    var displayYear by remember { mutableIntStateOf(calNow.get(Calendar.YEAR)) }
    var displayMonth by remember { mutableIntStateOf(calNow.get(Calendar.MONTH)) }

    Scaffold(
        containerColor = tokens.background,
        floatingActionButton = {
            FloatingActionButton(
                onClick = { showCreateDialog = true },
                containerColor = tokens.primary,
                contentColor = tokens.onPrimary,
                shape = tokens.pillShape,
                modifier = Modifier.testTag("journal_add_fab")
            ) {
                Icon(Icons.Default.Add, contentDescription = "New journal entry")
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .statusBarsPadding()
        ) {
            // Top Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack, modifier = Modifier.testTag("journal_back_btn")) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = tokens.onBackground)
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text("Music Journal", style = MaterialTheme.typography.titleLarge, color = tokens.onBackground)
                    Text(
                        "${state.allEntriesCount} total memories · Offline notebook",
                        style = MaterialTheme.typography.bodySmall,
                        color = tokens.mutedText
                    )
                }
                IconButton(
                    onClick = {
                        viewModel.setViewMode(
                            if (state.viewMode == JournalViewMode.TIMELINE) JournalViewMode.CALENDAR
                            else JournalViewMode.TIMELINE
                        )
                    },
                    modifier = Modifier.testTag("journal_toggle_view_btn")
                ) {
                    Icon(
                        imageVector = if (state.viewMode == JournalViewMode.TIMELINE) {
                            Icons.Default.CalendarMonth
                        } else {
                            Icons.Default.ViewAgenda
                        },
                        contentDescription = "Switch timeline or calendar view",
                        tint = tokens.primary
                    )
                }
                Box {
                    IconButton(onClick = { showExportMenu = true }) {
                        Icon(Icons.Default.Download, contentDescription = "Export journal", tint = tokens.onBackground)
                    }
                    DropdownMenu(expanded = showExportMenu, onDismissRequest = { showExportMenu = false }) {
                        DropdownMenuItem(
                            text = { Text("Export as Markdown (.md)") },
                            onClick = {
                                showExportMenu = false
                                exportMarkdownLauncher.launch("music_journal.md")
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Export as JSON (.json)") },
                            onClick = {
                                showExportMenu = false
                                exportJsonLauncher.launch("music_journal.json")
                            }
                        )
                    }
                }
            }

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    start = tokens.screenPadding,
                    end = tokens.screenPadding,
                    top = 6.dp,
                    bottom = 110.dp
                ),
                verticalArrangement = Arrangement.spacedBy(tokens.itemSpacing)
            ) {
                state.statusMessage?.let { msg ->
                    item {
                        ThemedCard(containerColor = tokens.surfaceVariant) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(msg, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                                Text(
                                    "OK",
                                    color = tokens.primary,
                                    style = MaterialTheme.typography.labelLarge,
                                    modifier = Modifier
                                        .clickable { viewModel.clearStatusMessage() }
                                        .padding(6.dp)
                                )
                            }
                        }
                    }
                }

                // Search & Filters
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = searchQueryText,
                            onValueChange = viewModel::setSearchQuery,
                            placeholder = { Text("Search journal notes, songs, artists, albums...") },
                            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                            trailingIcon = {
                                if (searchQueryText.isNotEmpty()) {
                                    IconButton(onClick = { viewModel.setSearchQuery("") }) {
                                        Icon(Icons.Default.Close, contentDescription = "Clear search")
                                    }
                                }
                            },
                            singleLine = true,
                            shape = tokens.cardShape,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("journal_search_input")
                        )

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FilterChip(
                                selected = state.linkedSongsOnly,
                                onClick = { viewModel.toggleLinkedSongsOnly() },
                                label = { Text("Song-linked") }
                            )
                            state.availableMoods.forEach { mood ->
                                FilterChip(
                                    selected = state.selectedMood == mood,
                                    onClick = { viewModel.toggleMoodFilter(mood) },
                                    label = { Text(mood) }
                                )
                            }
                            state.availableTags.forEach { tag ->
                                FilterChip(
                                    selected = state.selectedTag == tag,
                                    onClick = { viewModel.toggleTagFilter(tag) },
                                    label = { Text("#$tag") }
                                )
                            }
                            state.availableArtists.forEach { artist ->
                                FilterChip(
                                    selected = state.selectedArtist == artist,
                                    onClick = { viewModel.setArtistFilter(artist) },
                                    label = { Text(artist) }
                                )
                            }
                        }

                        if (state.selectedDateKey != null || state.selectedMood != null ||
                            state.selectedTag != null || state.selectedArtist != null ||
                            state.selectedAlbum != null || state.linkedSongsOnly
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                state.selectedDateKey?.let { dk ->
                                    Text(
                                        "Day: $dk",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = tokens.primary
                                    )
                                }
                                TextButton(onClick = { viewModel.clearAllFilters() }) {
                                    Text("Clear filters")
                                }
                            }
                        }
                    }
                }

                // Interactive Calendar Widget
                if (state.viewMode == JournalViewMode.CALENDAR) {
                    item {
                        JournalMonthCalendar(
                            year = displayYear,
                            month = displayMonth,
                            entryCountsByDate = state.entryCountsByDate,
                            selectedDateKey = state.selectedDateKey,
                            onPrevMonth = {
                                if (displayMonth == 0) {
                                    displayMonth = 11
                                    displayYear -= 1
                                } else {
                                    displayMonth -= 1
                                }
                            },
                            onNextMonth = {
                                if (displayMonth == 11) {
                                    displayMonth = 0
                                    displayYear += 1
                                } else {
                                    displayMonth += 1
                                }
                            },
                            onSelectDateKey = { key -> viewModel.setDateKeyFilter(key) }
                        )
                    }
                }

                if (state.entries.isEmpty()) {
                    item {
                        EmptyStateCard(
                            title = if (state.allEntriesCount == 0) "Your Music Journal is empty" else "No matching entries",
                            subtitle = if (state.allEntriesCount == 0) {
                                "Capture listening memories, lyrics thoughts, or concert notes. Tap + below or journal straight from Now Playing."
                            } else {
                                "Try clearing your search or day filter."
                            }
                        )
                    }
                } else {
                    items(
                        items = state.entries,
                        key = { it.id },
                        contentType = { "journal_entry" }
                    ) { entry ->
                        JournalEntryCard(
                            entry = entry,
                            onEdit = { editingEntry = entry },
                            onDelete = { deleteConfirmEntry = entry }
                        )
                    }
                }
            }
        }
    }

    if (showCreateDialog) {
        JournalEntryEditorDialog(
            allSongs = state.allSongs,
            onSave = { title, content, mood, tags, rating, linkedSong, _, customArtist, customAlbum ->
                viewModel.createEntry(
                    title = title,
                    content = content,
                    mood = mood,
                    tags = tags,
                    rating = rating,
                    linkedSong = linkedSong,
                    customArtist = customArtist,
                    customAlbum = customAlbum
                )
            },
            onDismiss = { showCreateDialog = false }
        )
    }

    editingEntry?.let { target ->
        JournalEntryEditorDialog(
            initialEntry = target,
            allSongs = state.allSongs,
            onSave = { title, content, mood, tags, rating, linkedSong, clearSong, customArtist, customAlbum ->
                viewModel.updateEntry(
                    existing = target,
                    title = title,
                    content = content,
                    mood = mood,
                    tags = tags,
                    rating = rating,
                    linkedSong = linkedSong,
                    clearSongAssociation = clearSong,
                    customArtist = customArtist,
                    customAlbum = customAlbum
                )
            },
            onDismiss = { editingEntry = null }
        )
    }

    deleteConfirmEntry?.let { entry ->
        AlertDialog(
            onDismissRequest = { deleteConfirmEntry = null },
            title = { Text("Delete Journal Entry?") },
            text = { Text("Remove this note permanently from your local Music Journal?") },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.deleteEntry(entry.id)
                        deleteConfirmEntry = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) { Text("Delete") }
            },
            dismissButton = {
                TextButton(onClick = { deleteConfirmEntry = null }) { Text("Cancel") }
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun JournalEntryCard(
    entry: JournalEntryEntity,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val tokens = LocalPersonalThemeTokens.current
    val dateFmt = remember { SimpleDateFormat("EEE, MMM d, yyyy · HH:mm", Locale.US) }
    val tags = remember(entry.tagsCsv) {
        entry.tagsCsv.split(",").map { it.trim() }.filter { it.isNotEmpty() }
    }

    ThemedCard(modifier = Modifier.testTag("journal_entry_card_${entry.id}")) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = dateFmt.format(Date(entry.createdAt)),
                    style = MaterialTheme.typography.labelSmall,
                    color = tokens.primary
                )
                if (entry.title.isNotBlank()) {
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = entry.title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
            Row {
                IconButton(onClick = onEdit) {
                    Icon(Icons.Default.Edit, contentDescription = "Edit entry", modifier = Modifier.size(18.dp))
                }
                IconButton(onClick = onDelete) {
                    Icon(Icons.Default.Delete, contentDescription = "Delete entry", modifier = Modifier.size(18.dp), tint = tokens.mutedText)
                }
            }
        }

        if (!entry.songTitleSnapshot.isNullOrBlank() || !entry.artistSnapshot.isNullOrBlank() || !entry.albumSnapshot.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(6.dp))
            Surface(
                shape = tokens.pillShape,
                color = tokens.surfaceVariant
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Default.MusicNote, contentDescription = null, tint = tokens.primary, modifier = Modifier.size(14.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    val label = listOfNotNull(
                        entry.songTitleSnapshot,
                        entry.artistSnapshot,
                        entry.albumSnapshot
                    ).joinToString(" · ")
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = entry.content,
            style = MaterialTheme.typography.bodyMedium,
            color = tokens.onSurface
        )

        if (!entry.mood.isNullOrBlank() || entry.rating > 0 || tags.isNotEmpty()) {
            Spacer(modifier = Modifier.height(10.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                entry.mood?.let { m ->
                    Surface(shape = tokens.pillShape, color = tokens.primary.copy(alpha = 0.16f)) {
                        Text(
                            text = m,
                            style = MaterialTheme.typography.labelSmall,
                            color = tokens.primary,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
                if (entry.rating > 0) {
                    Surface(shape = tokens.pillShape, color = tokens.accent.copy(alpha = 0.16f)) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.Star, contentDescription = null, tint = tokens.accent, modifier = Modifier.size(12.dp))
                            Spacer(modifier = Modifier.width(3.dp))
                            Text("${entry.rating}/10", style = MaterialTheme.typography.labelSmall, color = tokens.accent)
                        }
                    }
                }
                tags.forEach { t ->
                    Surface(shape = tokens.pillShape, color = tokens.surfaceVariant) {
                        Text(
                            text = "#$t",
                            style = MaterialTheme.typography.labelSmall,
                            color = tokens.mutedText,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun JournalMonthCalendar(
    year: Int,
    month: Int,
    entryCountsByDate: Map<String, Int>,
    selectedDateKey: String?,
    onPrevMonth: () -> Unit,
    onNextMonth: () -> Unit,
    onSelectDateKey: (String) -> Unit
) {
    val tokens = LocalPersonalThemeTokens.current
    val cal = remember(year, month) {
        Calendar.getInstance().apply {
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, month)
            set(Calendar.DAY_OF_MONTH, 1)
        }
    }
    val monthTitle = remember(year, month) {
        SimpleDateFormat("MMMM yyyy", Locale.US).format(cal.time)
    }
    val firstDayOffset = (cal.get(Calendar.DAY_OF_WEEK) - Calendar.SUNDAY).coerceIn(0, 6)
    val daysInMonth = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
    val cells = remember(year, month, firstDayOffset, daysInMonth) {
        buildList<Int?> {
            repeat(firstDayOffset) { add(null) }
            for (d in 1..daysInMonth) add(d)
            while (size % 7 != 0) add(null)
        }
    }

    ThemedCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onPrevMonth) {
                Icon(Icons.Default.ChevronLeft, contentDescription = "Previous month")
            }
            Text(monthTitle, style = MaterialTheme.typography.titleMedium)
            IconButton(onClick = onNextMonth) {
                Icon(Icons.Default.ChevronRight, contentDescription = "Next month")
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        Row(modifier = Modifier.fillMaxWidth()) {
            listOf("S", "M", "T", "W", "T", "F", "S").forEach { d ->
                Text(
                    text = d,
                    style = MaterialTheme.typography.labelSmall,
                    color = tokens.mutedText,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f)
                )
            }
        }
        Spacer(modifier = Modifier.height(4.dp))
        cells.chunked(7).forEach { week ->
            Row(modifier = Modifier.fillMaxWidth()) {
                week.forEach { day ->
                    if (day == null) {
                        Box(modifier = Modifier.weight(1f).aspectRatio(1f))
                    } else {
                        val dateKey = String.format(Locale.US, "%04d-%02d-%02d", year, month + 1, day)
                        val count = entryCountsByDate[dateKey] ?: 0
                        val selected = selectedDateKey == dateKey
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .aspectRatio(1f)
                                .padding(2.dp)
                                .clip(tokens.cardShape)
                                .background(
                                    when {
                                        selected -> tokens.primary
                                        count > 0 -> tokens.primary.copy(alpha = 0.16f)
                                        else -> tokens.background.copy(alpha = 0.4f)
                                    }
                                )
                                .border(
                                    width = if (count > 0 && !selected) 1.dp else 0.dp,
                                    color = if (count > 0 && !selected) tokens.primary.copy(alpha = 0.5f) else tokens.background,
                                    shape = tokens.cardShape
                                )
                                .clickable { onSelectDateKey(dateKey) },
                            contentAlignment = Alignment.Center
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    text = "$day",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (selected) tokens.onPrimary else tokens.onSurface
                                )
                                if (count > 0) {
                                    Box(
                                        modifier = Modifier
                                            .size(5.dp)
                                            .clip(CircleShape)
                                            .background(if (selected) tokens.onPrimary else tokens.accent)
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
