package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lyrics
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.Tag
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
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
import com.example.analytics.AnalyticsTimeUtils
import com.example.core.FormatUtils
import com.example.data.database.entity.JournalEntryEntity
import com.example.data.database.entity.ListeningSessionEntity
import com.example.data.database.entity.TagEntity
import com.example.data.model.PlaylistModel
import com.example.data.model.Song
import com.example.ui.theme.LocalPersonalThemeTokens
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SongActionBottomSheet(
    song: Song,
    onDismiss: () -> Unit,
    onPlayNext: () -> Unit,
    onAddToQueue: () -> Unit,
    onAddToPlaylist: () -> Unit,
    onManageGenres: () -> Unit,
    onManageTags: () -> Unit,
    onShowDetails: () -> Unit,
    onDeleteFromLibrary: () -> Unit,
    extraPlaylistActionLabel: String? = null,
    onExtraPlaylistAction: (() -> Unit)? = null,
    onOpenLyrics: (() -> Unit)? = null,
    onPlayNow: (() -> Unit)? = null,
    onToggleFavorite: (() -> Unit)? = null,
    onViewHistory: (() -> Unit)? = null,
    onOpenJournal: (() -> Unit)? = null
) {
    val tokens = LocalPersonalThemeTokens.current
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = tokens.surface,
        contentColor = tokens.onSurface
    ) {
        Column(
            modifier = Modifier
                .verticalScroll(rememberScrollState())
                .padding(bottom = 24.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ArtworkImage(artworkPath = song.artworkPath, title = song.title, size = 48.dp)
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = song.title,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${song.artist} · ${song.album}",
                        style = MaterialTheme.typography.bodySmall,
                        color = tokens.mutedText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (onToggleFavorite != null) {
                    IconButton(
                        onClick = onToggleFavorite,
                        modifier = Modifier.testTag("sheet_favorite_header_btn")
                    ) {
                        Icon(
                            imageVector = if (song.isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                            contentDescription = if (song.isFavorite) "Remove from favorites" else "Add to favorites",
                            tint = if (song.isFavorite) tokens.accent else tokens.mutedText
                        )
                    }
                }
            }
            HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
            if (onPlayNow != null) {
                ListItem(
                    headlineContent = { Text("Play Now") },
                    leadingContent = { Icon(Icons.Default.PlayArrow, contentDescription = null, tint = tokens.primary) },
                    modifier = Modifier
                        .clickable { onPlayNow(); onDismiss() }
                        .testTag("sheet_play_now_btn")
                )
            }
            ListItem(
                headlineContent = { Text("Play Next") },
                leadingContent = { Icon(Icons.Default.SkipNext, contentDescription = null) },
                modifier = Modifier
                    .clickable { onPlayNext(); onDismiss() }
                    .testTag("sheet_play_next_btn")
            )
            ListItem(
                headlineContent = { Text("Add to Queue") },
                leadingContent = { Icon(Icons.AutoMirrored.Filled.QueueMusic, contentDescription = null) },
                modifier = Modifier
                    .clickable { onAddToQueue(); onDismiss() }
                    .testTag("sheet_add_queue_btn")
            )
            ListItem(
                headlineContent = { Text("Add to Playlist") },
                leadingContent = { Icon(Icons.AutoMirrored.Filled.PlaylistAdd, contentDescription = null) },
                modifier = Modifier
                    .clickable { onDismiss(); onAddToPlaylist() }
                    .testTag("sheet_add_playlist_btn")
            )
            if (extraPlaylistActionLabel != null && onExtraPlaylistAction != null) {
                ListItem(
                    headlineContent = { Text(extraPlaylistActionLabel) },
                    leadingContent = { Icon(Icons.Default.Delete, contentDescription = null) },
                    modifier = Modifier.clickable { onDismiss(); onExtraPlaylistAction() }
                )
            }
            if (onToggleFavorite != null) {
                ListItem(
                    headlineContent = {
                        Text(if (song.isFavorite) "Remove from Favorites" else "Add to Favorites")
                    },
                    leadingContent = {
                        Icon(
                            imageVector = if (song.isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                            contentDescription = null,
                            tint = if (song.isFavorite) tokens.accent else tokens.onSurface
                        )
                    },
                    modifier = Modifier
                        .clickable { onToggleFavorite(); onDismiss() }
                        .testTag("sheet_favorite_btn")
                )
            }
            ListItem(
                headlineContent = { Text("Genres (${song.genres.size})") },
                supportingContent = {
                    Text(
                        if (song.genres.isEmpty()) "None assigned" else song.genres.joinToString(", ") { it.name },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                leadingContent = { Icon(Icons.Default.Category, contentDescription = null) },
                modifier = Modifier
                    .clickable { onDismiss(); onManageGenres() }
                    .testTag("sheet_manage_genres_btn")
            )
            ListItem(
                headlineContent = { Text("Hashtags (${song.tags.size})") },
                leadingContent = { Icon(Icons.Default.Tag, contentDescription = null) },
                modifier = Modifier
                    .clickable { onDismiss(); onManageTags() }
                    .testTag("sheet_manage_tags_btn")
            )
            if (onOpenLyrics != null) {
                ListItem(
                    headlineContent = { Text("Lyrics & Sync") },
                    leadingContent = { Icon(Icons.Default.Lyrics, contentDescription = null) },
                    modifier = Modifier
                        .clickable { onDismiss(); onOpenLyrics() }
                        .testTag("sheet_lyrics_btn")
                )
            }
            if (onViewHistory != null) {
                ListItem(
                    headlineContent = { Text("View Listening History") },
                    leadingContent = { Icon(Icons.Default.History, contentDescription = null) },
                    modifier = Modifier
                        .clickable { onDismiss(); onViewHistory() }
                        .testTag("sheet_view_history_btn")
                )
            }
            if (onOpenJournal != null) {
                ListItem(
                    headlineContent = { Text("Journal & Memories") },
                    leadingContent = { Icon(Icons.Default.EditNote, contentDescription = null) },
                    modifier = Modifier
                        .clickable { onDismiss(); onOpenJournal() }
                        .testTag("sheet_journal_btn")
                )
            }
            ListItem(
                headlineContent = { Text("Song Details & Metadata") },
                leadingContent = { Icon(Icons.Default.Info, contentDescription = null) },
                modifier = Modifier
                    .clickable { onDismiss(); onShowDetails() }
                    .testTag("sheet_song_details_btn")
            )
            ListItem(
                headlineContent = {
                    Text("Remove from Library", color = MaterialTheme.colorScheme.error)
                },
                leadingContent = {
                    Icon(
                        Icons.Default.Delete,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error
                    )
                },
                modifier = Modifier
                    .clickable { onDismiss(); onDeleteFromLibrary() }
                    .testTag("sheet_delete_btn")
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TagPickerDialog(
    song: Song,
    allTags: List<TagEntity>,
    onToggleTag: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val tokens = LocalPersonalThemeTokens.current
    var newTagInput by remember { mutableStateOf("") }
    val attachedNames = song.tags.map { it.name.lowercase() }.toSet()

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Hashtags for ${song.title}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = newTagInput,
                        onValueChange = { newTagInput = it },
                        label = { Text("New #hashtag") },
                        placeholder = { Text("chill, workout, 90s") },
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("new_tag_input")
                    )
                    Button(
                        onClick = {
                            val clean = newTagInput.trim().removePrefix("#")
                            if (clean.isNotEmpty()) {
                                onToggleTag(clean)
                                newTagInput = ""
                            }
                        },
                        shape = tokens.pillShape,
                        modifier = Modifier.testTag("add_tag_button")
                    ) {
                        Icon(Icons.Default.Add, contentDescription = "Add hashtag")
                    }
                }
                if (allTags.isEmpty()) {
                    Text(
                        "No hashtags yet. Create your first one above!",
                        style = MaterialTheme.typography.bodySmall,
                        color = tokens.mutedText
                    )
                } else {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        allTags.forEach { tag ->
                            val selected = tag.name.lowercase() in attachedNames
                            FilterChip(
                                selected = selected,
                                onClick = { onToggleTag(tag.name) },
                                label = { Text("#${tag.name}") }
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Done") }
        }
    )
}

@Composable
fun PlaylistPickerDialog(
    song: Song,
    manualPlaylists: List<PlaylistModel>,
    onSelectPlaylist: (Long) -> Unit,
    onCreateNewPlaylist: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var quickName by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add to Playlist") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = quickName,
                        onValueChange = { quickName = it },
                        label = { Text("New playlist name") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    Button(
                        onClick = {
                            if (quickName.isNotBlank()) {
                                onCreateNewPlaylist(quickName.trim())
                                onDismiss()
                            }
                        }
                    ) {
                        Text("Create")
                    }
                }
                if (manualPlaylists.isEmpty()) {
                    Text(
                        "No manual playlists yet. Create one above.",
                        style = MaterialTheme.typography.bodySmall
                    )
                } else {
                    LazyColumn(modifier = Modifier.height(200.dp)) {
                        items(manualPlaylists, key = { it.id }) { pl ->
                            ListItem(
                                headlineContent = { Text(pl.name) },
                                supportingContent = { Text("${pl.songCount} tracks") },
                                modifier = Modifier.clickable {
                                    onSelectPlaylist(pl.id)
                                    onDismiss()
                                }
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CreatePlaylistDialog(
    availableTags: List<TagEntity>,
    onCreateManual: (name: String, description: String) -> Unit,
    onCreateSmart: (name: String, description: String, tags: List<String>, matchAll: Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    val tokens = LocalPersonalThemeTokens.current
    var name by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var isSmart by remember { mutableStateOf(false) }
    var selectedTags by remember { mutableStateOf(setOf<String>()) }
    var customTagText by remember { mutableStateOf("") }
    var matchAll by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isSmart) "New Smart #Hashtag Playlist" else "New Playlist") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Hashtag Smart Playlist", style = MaterialTheme.typography.labelLarge)
                    Switch(
                        checked = isSmart,
                        onCheckedChange = { isSmart = it },
                        modifier = Modifier.testTag("smart_playlist_toggle")
                    )
                }
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Playlist name") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("playlist_name_input")
                )
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("Description (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (isSmart) {
                    OutlinedTextField(
                        value = customTagText,
                        onValueChange = { customTagText = it },
                        label = { Text("Hashtags (comma-separated)") },
                        placeholder = { Text("e.g. chill, nightdrive") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (availableTags.isNotEmpty()) {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            availableTags.forEach { tag ->
                                val selected = tag.name in selectedTags
                                FilterChip(
                                    selected = selected,
                                    onClick = {
                                        selectedTags = if (selected) selectedTags - tag.name else selectedTags + tag.name
                                    },
                                    label = { Text("#${tag.name}") }
                                )
                            }
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            if (matchAll) "Match ALL selected tags" else "Match ANY selected tag",
                            style = MaterialTheme.typography.bodySmall,
                            color = tokens.mutedText
                        )
                        Switch(checked = matchAll, onCheckedChange = { matchAll = it })
                    }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = name.isNotBlank(),
                onClick = {
                    if (isSmart) {
                        val typed = customTagText.split(",")
                            .map { it.trim().removePrefix("#").lowercase() }
                            .filter { it.isNotEmpty() }
                        val combined = (selectedTags + typed).toList()
                        if (combined.isNotEmpty()) {
                            onCreateSmart(name, description, combined, matchAll)
                            onDismiss()
                        }
                    } else {
                        onCreateManual(name, description)
                        onDismiss()
                    }
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = tokens.primary,
                    contentColor = tokens.onPrimary
                ),
                modifier = Modifier.testTag("confirm_create_playlist_button")
            ) {
                Text("Create")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SongDetailsDialog(
    song: Song,
    onEditGenres: (() -> Unit)? = null,
    onEditArtistCredits: (() -> Unit)? = null,
    onSaveMetadata: ((title: String, artist: String, albumArtist: String, album: String, year: Int) -> Unit)? = null,
    onSetRating: ((Int) -> Unit)? = null,
    journalEntries: List<JournalEntryEntity> = emptyList(),
    onWriteJournal: (() -> Unit)? = null,
    onDismiss: () -> Unit
) {
    val tokens = LocalPersonalThemeTokens.current
    var isEditing by remember(song.id) { mutableStateOf(false) }
    var editTitle by remember(song.id, song.title) { mutableStateOf(song.title) }
    var editArtist by remember(song.id, song.artist) { mutableStateOf(song.artist) }
    var editAlbumArtist by remember(song.id, song.albumArtist) { mutableStateOf(song.albumArtist) }
    var editAlbum by remember(song.id, song.album) { mutableStateOf(song.album) }
    var editYear by remember(song.id, song.year) { mutableStateOf(if (song.year > 0) song.year.toString() else "") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Song Details")
                if (onSaveMetadata != null && !isEditing) {
                    TextButton(onClick = { isEditing = true }) {
                        Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Edit Info")
                    }
                }
            }
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (isEditing && onSaveMetadata != null) {
                    OutlinedTextField(
                        value = editTitle,
                        onValueChange = { editTitle = it },
                        label = { Text("Title") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = editArtist,
                        onValueChange = { editArtist = it },
                        label = { Text("Artist") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = editAlbumArtist,
                        onValueChange = { editAlbumArtist = it },
                        label = { Text("Album Artist") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = editAlbum,
                        onValueChange = { editAlbum = it },
                        label = { Text("Album") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = editYear,
                        onValueChange = { editYear = it.filter { ch -> ch.isDigit() }.take(4) },
                        label = { Text("Year") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                } else {
                    DetailRow("Title", song.title)
                    DetailRow("Artist", song.artist)
                    if (song.albumArtist.isNotBlank() &&
                        !song.albumArtist.equals(song.artist, ignoreCase = true)
                    ) {
                        DetailRow("Album Artist", song.albumArtist)
                    }
                    DetailRow("Album", song.album)
                    if (song.year > 0) DetailRow("Year", song.year.toString())
                    DetailRow("Format", song.audioFormat)
                    DetailRow("Duration", FormatUtils.formatDuration(song.durationMs))
                    DetailRow("File Size", FormatUtils.formatFileSize(song.fileSizeBytes))
                    DetailRow("File Name", song.fileName)
                    DetailRow("Source", song.sourceType)
                    DetailRow("Status", if (song.isAvailable) "Available on device" else "Unavailable (missing)")
                    if (onSetRating != null) {
                        HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                        Text("Rating", style = MaterialTheme.typography.labelLarge)
                        CompactRatingControl(
                            rating = song.rating,
                            onSetRating = onSetRating,
                            testTagPrefix = "details_rating",
                            songResetKey = song.id
                        )
                    } else if (song.rating > 0) {
                        DetailRow("Rating", "${song.rating}/10")
                    }

                    val credits = com.example.artists.ArtistCreditResolver.creditsForSong(song)
                    if (credits.isNotEmpty() || onEditArtistCredits != null) {
                        HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Linked Artists (${credits.size})", style = MaterialTheme.typography.labelLarge)
                            if (onEditArtistCredits != null) {
                                OutlinedButton(
                                    onClick = {
                                        onDismiss()
                                        onEditArtistCredits()
                                    },
                                    shape = tokens.pillShape,
                                    modifier = Modifier.testTag("details_edit_artists_btn")
                                ) {
                                    Text("Fix Artists")
                                }
                            }
                        }
                        if (credits.isNotEmpty()) {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                credits.forEach { credit ->
                                    val roleSuffix = if (credit.role == com.example.artists.ArtistRole.FEATURED) " (feat.)" else ""
                                    Box(
                                        modifier = Modifier
                                            .clip(tokens.pillShape)
                                            .background(tokens.surfaceVariant)
                                            .padding(horizontal = 9.dp, vertical = 4.dp)
                                    ) {
                                        Text("${credit.name}$roleSuffix", style = MaterialTheme.typography.labelSmall)
                                    }
                                }
                            }
                        }
                    }

                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Genres (${song.genres.size})", style = MaterialTheme.typography.labelLarge)
                        if (onEditGenres != null) {
                            OutlinedButton(
                                onClick = {
                                    onDismiss()
                                    onEditGenres()
                                },
                                shape = tokens.pillShape,
                                modifier = Modifier.testTag("details_edit_genres_btn")
                            ) {
                                Text(if (song.genres.isEmpty()) "Add Genres" else "Edit Genres")
                            }
                        }
                    }
                    if (song.genres.isEmpty()) {
                        Text(
                            text = "No genres assigned",
                            style = MaterialTheme.typography.bodySmall,
                            color = tokens.mutedText
                        )
                    } else {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            song.genres.forEach { genre ->
                                Box(
                                    modifier = Modifier
                                        .clip(tokens.pillShape)
                                        .background(Color(genre.colorHex.toInt()).copy(alpha = 0.2f))
                                        .padding(horizontal = 9.dp, vertical = 4.dp)
                                ) {
                                    Text(genre.name, style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }
                    }

                    if (song.tags.isNotEmpty()) {
                        Text("Personal Hashtags", style = MaterialTheme.typography.labelLarge)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            song.tags.forEach { tag ->
                                Text(
                                    text = "#${tag.name}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = tokens.accent
                                )
                            }
                        }
                    }

                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Journal Memories (${journalEntries.size})", style = MaterialTheme.typography.labelLarge)
                        if (onWriteJournal != null) {
                            OutlinedButton(
                                onClick = {
                                    onDismiss()
                                    onWriteJournal()
                                },
                                shape = tokens.pillShape,
                                modifier = Modifier.testTag("details_write_journal_btn")
                            ) {
                                Text("Add Note")
                            }
                        }
                    }
                    if (journalEntries.isEmpty()) {
                        Text(
                            text = "No journal entries linked to this song yet.",
                            style = MaterialTheme.typography.bodySmall,
                            color = tokens.mutedText
                        )
                    } else {
                        val fmt = remember { SimpleDateFormat("MMM d, yyyy", Locale.US) }
                        journalEntries.take(5).forEach { entry ->
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(tokens.cardShape)
                                    .background(tokens.surfaceVariant)
                                    .padding(8.dp)
                            ) {
                                Text(
                                    text = listOfNotNull(
                                        fmt.format(Date(entry.createdAt)),
                                        entry.mood
                                    ).joinToString(" · "),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = tokens.primary
                                )
                                if (entry.title.isNotBlank()) {
                                    Text(entry.title, style = MaterialTheme.typography.labelMedium)
                                }
                                Text(
                                    text = entry.content,
                                    style = MaterialTheme.typography.bodySmall,
                                    maxLines = 3
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            if (isEditing && onSaveMetadata != null) {
                Button(
                    onClick = {
                        onSaveMetadata(
                            editTitle,
                            editArtist,
                            editAlbumArtist,
                            editAlbum,
                            editYear.toIntOrNull() ?: 0
                        )
                        isEditing = false
                    }
                ) { Text("Save") }
            } else {
                TextButton(onClick = onDismiss) { Text("Close") }
            }
        },
        dismissButton = {
            if (isEditing) {
                TextButton(onClick = { isEditing = false }) { Text("Cancel") }
            }
        }
    )
}

@Composable
private fun DetailRow(label: String, value: String) {
    Row(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = "$label: ",
            style = MaterialTheme.typography.labelMedium,
            modifier = Modifier.width(86.dp)
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
fun SongListeningHistoryDialog(
    song: Song,
    sessions: List<ListeningSessionEntity>,
    playlistNamesById: Map<Long, String> = emptyMap(),
    onDismiss: () -> Unit
) {
    val tokens = LocalPersonalThemeTokens.current
    val totalMs = remember(sessions) { sessions.sumOf { it.actualListenedMs } }
    val qualifiedCount = remember(sessions) { sessions.count { AnalyticsTimeUtils.resolvedIsQualifiedPlay(it) } }
    val completedCount = remember(sessions) { sessions.count { it.completionStatus == ListeningSessionEntity.STATUS_COMPLETED } }
    val partialCount = remember(sessions) { sessions.count { it.completionStatus == ListeningSessionEntity.STATUS_PARTIAL } }
    val skippedCount = remember(sessions) { sessions.count { it.completionStatus == ListeningSessionEntity.STATUS_SKIPPED } }
    val replayCount = remember(sessions) { sessions.count { it.isReplayed } }
    val seekCount = remember(sessions) { sessions.sumOf { it.seekCount } }
    val backgroundCount = remember(sessions) { sessions.count { it.isBackgroundPlayback } }
    val completionPct = if (sessions.isNotEmpty()) (completedCount * 100.0 / sessions.size) else 0.0

    val sourcesBreakdown = remember(sessions, playlistNamesById) {
        sessions.groupBy { s ->
            if (s.sourceType == ListeningSessionEntity.SOURCE_PLAYLIST && s.sourcePlaylistId != null) {
                "Playlist: ${playlistNamesById[s.sourcePlaylistId] ?: s.playbackSource.removePrefix("PLAYLIST:")}"
            } else {
                s.sourceType.lowercase().replace('_', ' ').replaceFirstChar { it.uppercase() }
            }
        }.mapValues { (_, list) -> list.size }
            .entries
            .sortedByDescending { it.value }
    }

    val dateFormatter = remember { SimpleDateFormat("MMM d, yyyy · h:mm a", Locale.US) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                Text("Listening History", maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    text = "${song.title} · ${song.artist}",
                    style = MaterialTheme.typography.bodySmall,
                    color = tokens.mutedText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        },
        text = {
            if (sessions.isEmpty()) {
                Text(
                    text = "No playback sessions recorded for this track yet.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = tokens.mutedText
                )
            } else {
                LazyColumn(
                    modifier = Modifier.heightIn(max = 420.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    item {
                        Surface(
                            shape = tokens.cardShape,
                            color = tokens.surfaceVariant,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = "${sessions.size} plays ($qualifiedCount qualified)",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = tokens.primary
                                    )
                                    Text(
                                        text = FormatUtils.formatListeningTime(totalMs),
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                Text(
                                    text = "Completed: $completedCount (${"%.0f".format(completionPct)}%) · Partial: $partialCount · Skipped: $skippedCount",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = tokens.mutedText
                                )
                                if (replayCount > 0 || seekCount > 0 || backgroundCount > 0) {
                                    Text(
                                        text = "Replays: $replayCount · Seeks: $seekCount · Background: $backgroundCount",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = tokens.accent
                                    )
                                }
                                if (sourcesBreakdown.isNotEmpty()) {
                                    Text(
                                        text = "Sources: " + sourcesBreakdown.joinToString(" · ") { "${it.key} (${it.value})" },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = tokens.onSurface
                                    )
                                }
                            }
                        }
                    }
                    items(sessions.take(60), key = { it.id }) { session ->
                        val srcLabel = if (session.sourceType == ListeningSessionEntity.SOURCE_PLAYLIST && session.sourcePlaylistId != null) {
                            "Playlist: ${playlistNamesById[session.sourcePlaylistId] ?: session.playbackSource.removePrefix("PLAYLIST:")}"
                        } else {
                            session.playbackSource
                        }
                        Surface(
                            shape = tokens.cardShape,
                            color = tokens.surface,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = dateFormatter.format(Date(session.sessionStart)),
                                        style = MaterialTheme.typography.labelMedium
                                    )
                                    Text(
                                        text = "${session.completionStatus} · ${session.endReason} · $srcLabel",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = tokens.mutedText,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = FormatUtils.formatListeningTime(session.actualListenedMs),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = tokens.primary
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("close_song_history_dialog_btn")
            ) {
                Text("Close")
            }
        }
    )
}

@Composable
fun AddSongsToQueueDialog(
    allSongs: List<Song>,
    onAddSongs: (List<Song>) -> Unit,
    onDismiss: () -> Unit
) {
    val tokens = LocalPersonalThemeTokens.current
    var query by remember { mutableStateOf("") }
    var selectedIds by remember { mutableStateOf(setOf<Long>()) }

    val availableSongs = remember(allSongs, query) {
        allSongs.filter { it.isAvailable }.filter { s ->
            query.isBlank() ||
                s.title.contains(query, ignoreCase = true) ||
                s.artist.contains(query, ignoreCase = true) ||
                s.album.contains(query, ignoreCase = true)
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add Songs to Queue") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("Search tracks…") },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                LazyColumn(modifier = Modifier.heightIn(max = 300.dp)) {
                    items(availableSongs, key = { it.id }) { item ->
                        val checked = item.id in selectedIds
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    selectedIds = if (checked) selectedIds - item.id else selectedIds + item.id
                                }
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(
                                checked = checked,
                                onCheckedChange = { isChecked ->
                                    selectedIds = if (isChecked) selectedIds + item.id else selectedIds - item.id
                                }
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(item.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(item.artist, style = MaterialTheme.typography.bodySmall, color = tokens.mutedText, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = selectedIds.isNotEmpty(),
                onClick = {
                    val chosen = allSongs.filter { it.id in selectedIds }
                    onAddSongs(chosen)
                    onDismiss()
                },
                modifier = Modifier.testTag("confirm_add_songs_to_queue_btn")
            ) {
                Text("Add (${selectedIds.size})")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
