package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.database.entity.JournalEntryEntity
import com.example.data.model.Song
import com.example.ui.theme.LocalPersonalThemeTokens

val JOURNAL_MOOD_PRESETS = listOf(
    "Reflective",
    "Euphoric",
    "Nostalgic",
    "Late Night",
    "Focused",
    "Energized",
    "Calm",
    "Melancholic"
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun JournalEntryEditorDialog(
    initialEntry: JournalEntryEntity? = null,
    preselectedSong: Song? = null,
    allSongs: List<Song> = emptyList(),
    onSave: (
        title: String,
        content: String,
        mood: String?,
        tags: List<String>,
        rating: Int,
        linkedSong: Song?,
        clearSongAssociation: Boolean,
        customArtist: String?,
        customAlbum: String?
    ) -> Unit,
    onDismiss: () -> Unit
) {
    val tokens = LocalPersonalThemeTokens.current
    var title by remember(initialEntry) { mutableStateOf(initialEntry?.title.orEmpty()) }
    var content by remember(initialEntry) { mutableStateOf(initialEntry?.content.orEmpty()) }
    var selectedMood by remember(initialEntry) { mutableStateOf(initialEntry?.mood) }
    var tagsInput by remember(initialEntry) { mutableStateOf(initialEntry?.tagsCsv.orEmpty()) }
    var rating by remember(initialEntry) { mutableIntStateOf(initialEntry?.rating ?: 0) }
    var linkedSong by remember(initialEntry, preselectedSong) {
        mutableStateOf(
            preselectedSong ?: initialEntry?.songId?.let { id -> allSongs.firstOrNull { it.id == id } }
        )
    }
    var clearedSong by remember(initialEntry, preselectedSong) { mutableStateOf(false) }
    var customArtist by remember(initialEntry) { mutableStateOf(initialEntry?.artistSnapshot.orEmpty()) }
    var customAlbum by remember(initialEntry) { mutableStateOf(initialEntry?.albumSnapshot.orEmpty()) }
    var showSongPicker by remember { mutableStateOf(false) }

    val activeLinked = linkedSong
    val snapshotTitle = initialEntry?.songTitleSnapshot
    val existingSongLabel = when {
        activeLinked != null -> "${activeLinked.title} — ${activeLinked.artist}"
        !clearedSong && initialEntry != null && !snapshotTitle.isNullOrBlank() ->
            "$snapshotTitle — ${initialEntry.artistSnapshot.orEmpty()}"
        else -> null
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                if (initialEntry == null) {
                    if (preselectedSong != null) "Quick Journal" else "New Journal Entry"
                } else {
                    "Edit Journal Entry"
                }
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Song Association Card (Removable / Changeable)
                Surface(
                    shape = tokens.cardShape,
                    color = tokens.surfaceVariant,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.MusicNote, contentDescription = null, tint = tokens.primary, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = existingSongLabel ?: "Standalone reflection (no track linked)",
                                style = MaterialTheme.typography.bodySmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (allSongs.isNotEmpty()) {
                            TextButton(onClick = { showSongPicker = true }) {
                                Text(if (existingSongLabel == null) "Link" else "Change")
                            }
                        }
                        if (existingSongLabel != null) {
                            IconButton(
                                onClick = {
                                    linkedSong = null
                                    clearedSong = true
                                },
                                modifier = Modifier.size(28.dp)
                            ) {
                                Icon(Icons.Default.Close, contentDescription = "Unlink track", modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }

                if (existingSongLabel == null) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = customArtist,
                            onValueChange = { customArtist = it },
                            label = { Text("Artist (optional)") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = customAlbum,
                            onValueChange = { customAlbum = it },
                            label = { Text("Album (optional)") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Title (optional)") },
                    placeholder = { Text("Late night thoughts, concert memory...") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("journal_title_input")
                )

                OutlinedTextField(
                    value = content,
                    onValueChange = { content = it },
                    label = { Text("Your note *") },
                    placeholder = { Text("How does this track feel right now? What moment does it capture?") },
                    minLines = 4,
                    maxLines = 8,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("journal_content_input")
                )

                Text("Mood", style = MaterialTheme.typography.labelMedium)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    JOURNAL_MOOD_PRESETS.forEach { mood ->
                        FilterChip(
                            selected = selectedMood == mood,
                            onClick = { selectedMood = if (selectedMood == mood) null else mood },
                            label = { Text(mood) }
                        )
                    }
                }

                OutlinedTextField(
                    value = tagsInput,
                    onValueChange = { tagsInput = it },
                    label = { Text("Journal tags (comma-separated)") },
                    placeholder = { Text("rainy_bus, favorite_bridge, 2026") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Memory Rating", style = MaterialTheme.typography.labelMedium)
                        Text(
                            text = if (rating > 0) "$rating / 10" else "Unrated",
                            style = MaterialTheme.typography.labelMedium,
                            color = if (rating > 0) tokens.primary else tokens.mutedText
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        (1..10).forEach { score ->
                            val selected = score <= rating
                            Surface(
                                shape = tokens.pillShape,
                                color = if (selected) tokens.primary else tokens.surfaceVariant,
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .clip(tokens.pillShape)
                                    .clickable { rating = if (rating == score) 0 else score }
                                    .testTag("journal_rating_$score")
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = "$score",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (selected) tokens.onPrimary else tokens.mutedText
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = content.isNotBlank(),
                onClick = {
                    val tags = tagsInput.split(",")
                        .map { it.trim().removePrefix("#") }
                        .filter { it.isNotEmpty() }
                    onSave(
                        title,
                        content,
                        selectedMood,
                        tags,
                        rating,
                        linkedSong,
                        clearedSong,
                        if (existingSongLabel == null) customArtist else null,
                        if (existingSongLabel == null) customAlbum else null
                    )
                    onDismiss()
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = tokens.primary,
                    contentColor = tokens.onPrimary
                ),
                modifier = Modifier.testTag("journal_save_button")
            ) {
                Text("Save Entry")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )

    if (showSongPicker) {
        var search by remember { mutableStateOf("") }
        val filtered = remember(allSongs, search) {
            if (search.isBlank()) allSongs
            else allSongs.filter {
                it.title.contains(search, ignoreCase = true) ||
                    it.artist.contains(search, ignoreCase = true)
            }
        }
        AlertDialog(
            onDismissRequest = { showSongPicker = false },
            title = { Text("Link Song") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = search,
                        onValueChange = { search = it },
                        placeholder = { Text("Search tracks...") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    LazyColumn(modifier = Modifier.height(240.dp)) {
                        items(filtered, key = { it.id }) { s ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(tokens.cardShape)
                                    .clickable {
                                        linkedSong = s
                                        clearedSong = false
                                        showSongPicker = false
                                    }
                                    .padding(vertical = 8.dp, horizontal = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                ArtworkImage(artworkPath = s.artworkPath, title = s.title, size = 36.dp)
                                Spacer(modifier = Modifier.width(8.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(s.title, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(s.artist, style = MaterialTheme.typography.bodySmall, color = tokens.mutedText, maxLines = 1)
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showSongPicker = false }) { Text("Close") }
            }
        )
    }
}
