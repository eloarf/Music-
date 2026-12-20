package com.example.ui.library

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.Tag
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.FormatUtils
import com.example.data.model.Song
import com.example.playback.PlaybackUiState
import com.example.ui.components.AddGenresDialog
import com.example.ui.components.ArtworkImage
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.PlaylistPickerDialog
import com.example.ui.components.SongActionBottomSheet
import com.example.ui.components.SongDetailsDialog
import com.example.ui.components.SongListeningHistoryDialog
import com.example.ui.components.SwipeableSongRow
import com.example.ui.components.TagPickerDialog
import com.example.ui.components.ThemedCard
import com.example.ui.theme.LocalPersonalThemeTokens

enum class TagDetailSort(val label: String) {
    ALPHABETICAL("Title"),
    ARTIST("Artist"),
    RECENTLY_ADDED("Recent"),
    HIGHEST_RATED("Top Rated")
}

@Composable
fun TagDetailScreen(
    tagName: String,
    viewModel: LibraryViewModel,
    playbackState: PlaybackUiState,
    onBack: () -> Unit,
    onPlaySongs: (List<Song>, Int, String) -> Unit,
    onShuffleSongs: ((List<Song>, String) -> Unit)? = null,
    onPlayNext: (Song) -> Unit,
    onAddToQueue: (Song) -> Unit,
    onOpenLyrics: (Long) -> Unit = {},
    onOpenJournalForSong: (Song) -> Unit = {}
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val tokens = LocalPersonalThemeTokens.current

    val normalizedTagName = remember(tagName) { tagName.trim().removePrefix("#") }
    val tagEntity = remember(state.allTags, normalizedTagName) {
        state.allTags.firstOrNull { it.name.equals(normalizedTagName, ignoreCase = true) }
    }
    val rawSongs by viewModel.observeTagSongs(normalizedTagName).collectAsStateWithLifecycle(initialValue = emptyList())

    var searchQuery by remember(normalizedTagName) { mutableStateOf("") }
    var sortMode by remember { mutableStateOf(TagDetailSort.ALPHABETICAL) }

    val filteredSortedSongs = remember(rawSongs, searchQuery, sortMode) {
        val base = if (searchQuery.isBlank()) {
            rawSongs
        } else {
            val q = searchQuery.trim()
            rawSongs.filter { s ->
                s.title.contains(q, ignoreCase = true) ||
                    s.artist.contains(q, ignoreCase = true) ||
                    s.album.contains(q, ignoreCase = true)
            }
        }
        when (sortMode) {
            TagDetailSort.ALPHABETICAL -> base.sortedWith(AlphabetIndexHelper.titleComparator)
            TagDetailSort.ARTIST -> base.sortedWith(
                compareBy<Song> { AlphabetIndexHelper.normalizedSortKey(it.artist) }
                    .thenBy { AlphabetIndexHelper.normalizedSortKey(it.title) }
            )
            TagDetailSort.RECENTLY_ADDED -> base.sortedByDescending { it.dateAdded }
            TagDetailSort.HIGHEST_RATED -> base.sortedWith(
                compareByDescending<Song> { it.rating }
                    .thenBy { AlphabetIndexHelper.normalizedSortKey(it.title) }
            )
        }
    }

    var actionSong by remember { mutableStateOf<Song?>(null) }
    var genreDialogSong by remember { mutableStateOf<Song?>(null) }
    var tagDialogSong by remember { mutableStateOf<Song?>(null) }
    var playlistDialogSong by remember { mutableStateOf<Song?>(null) }
    var detailsSong by remember { mutableStateOf<Song?>(null) }
    var historySong by remember { mutableStateOf<Song?>(null) }
    var deleteConfirmSong by remember { mutableStateOf<Song?>(null) }
    var showAddTracksDialog by remember { mutableStateOf(false) }

    val tagColor = tagEntity?.let { Color(it.colorHex.toInt()) } ?: tokens.primary
    val previewArtwork = remember(rawSongs) { rawSongs.firstOrNull { it.artworkPath != null }?.artworkPath }
    val totalDurationMs = remember(rawSongs) { rawSongs.sumOf { it.durationMs.coerceAtLeast(0L) } }
    val sourceLabel = "TAG:$normalizedTagName"

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(tokens.background)
            .statusBarsPadding()
            .testTag("tag_detail_screen")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.testTag("tag_detail_back_btn")
            ) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = tokens.onBackground)
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "#$normalizedTagName",
                    style = MaterialTheme.typography.titleLarge,
                    color = tokens.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${rawSongs.size} track(s) · ${FormatUtils.formatDuration(totalDurationMs)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = tokens.mutedText
                )
            }
            OutlinedButton(
                onClick = { showAddTracksDialog = true },
                shape = tokens.pillShape,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("tag_detail_add_songs_btn")
            ) {
                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Add Tracks")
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
            item(key = "tag_hero") {
                ThemedCard(containerColor = tagColor.copy(alpha = 0.16f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (previewArtwork != null) {
                            ArtworkImage(
                                artworkPath = previewArtwork,
                                title = "#$normalizedTagName",
                                size = 72.dp
                            )
                        } else {
                            Box(
                                modifier = Modifier
                                    .size(72.dp)
                                    .clip(tokens.cardShape)
                                    .background(tagColor.copy(alpha = 0.24f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Tag,
                                    contentDescription = null,
                                    tint = tagColor,
                                    modifier = Modifier.size(34.dp)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(12.dp)
                                        .clip(CircleShape)
                                        .background(tagColor)
                                )
                                Text(
                                    text = if (tagEntity != null) "Personal Mood / Tag" else "Hashtag Filter",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = tagColor
                                )
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "#$normalizedTagName",
                                style = MaterialTheme.typography.headlineSmall
                            )
                            Text(
                                text = "${rawSongs.size} tracks · ${rawSongs.map { it.artist }.distinct().size} artists · ${FormatUtils.formatListeningTime(totalDurationMs)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = tokens.mutedText
                            )
                        }
                    }
                    if (filteredSortedSongs.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(12.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Button(
                                onClick = { onPlaySongs(filteredSortedSongs, 0, sourceLabel) },
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("tag_detail_play_all_btn"),
                                shape = tokens.pillShape,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = tokens.primary,
                                    contentColor = tokens.onPrimary
                                )
                            ) {
                                Icon(Icons.Default.PlayArrow, contentDescription = null)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Play All")
                            }
                            OutlinedButton(
                                onClick = {
                                    if (onShuffleSongs != null) {
                                        onShuffleSongs(filteredSortedSongs, sourceLabel)
                                    } else {
                                        onPlaySongs(filteredSortedSongs.shuffled(), 0, sourceLabel)
                                    }
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("tag_detail_shuffle_btn"),
                                shape = tokens.pillShape
                            ) {
                                Icon(Icons.Default.Shuffle, contentDescription = null)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Shuffle")
                            }
                        }
                    }
                }
            }

            if (rawSongs.isNotEmpty()) {
                item(key = "tag_search") {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text("Filter within #$normalizedTagName") },
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                        trailingIcon = {
                            if (searchQuery.isNotEmpty()) {
                                IconButton(onClick = { searchQuery = "" }) {
                                    Icon(Icons.Default.Close, contentDescription = "Clear filter")
                                }
                            }
                        },
                        singleLine = true,
                        shape = tokens.cardShape,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("tag_detail_search_input")
                    )
                }

                item(key = "tag_sort_row") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Sort:", style = MaterialTheme.typography.labelSmall, color = tokens.mutedText)
                        TagDetailSort.entries.forEach { mode ->
                            FilterChip(
                                selected = sortMode == mode,
                                onClick = { sortMode = mode },
                                label = { Text(mode.label) },
                                modifier = Modifier.testTag("tag_sort_${mode.name.lowercase()}")
                            )
                        }
                    }
                }
            }

            if (filteredSortedSongs.isEmpty()) {
                item(key = "tag_empty") {
                    val emptyTitle = when {
                        searchQuery.isNotBlank() -> "No matches in #$normalizedTagName"
                        tagEntity == null -> "#$normalizedTagName is empty or deleted"
                        else -> "No tracks tagged #$normalizedTagName yet"
                    }
                    val emptySubtitle = when {
                        searchQuery.isNotBlank() -> "Try clearing your filter query."
                        else -> "Tap Add Tracks above to tag songs with #$normalizedTagName."
                    }
                    EmptyStateCard(
                        title = emptyTitle,
                        subtitle = emptySubtitle,
                        actionLabel = if (searchQuery.isNotBlank()) "Clear Filter" else "Add Tracks",
                        onAction = {
                            if (searchQuery.isNotBlank()) {
                                searchQuery = ""
                            } else {
                                showAddTracksDialog = true
                            }
                        }
                    )
                }
            } else {
                itemsIndexed(
                    items = filteredSortedSongs,
                    key = { _, s -> s.id },
                    contentType = { _, _ -> "song_row" }
                ) { index, song ->
                    SwipeableSongRow(
                        song = song,
                        isCurrent = playbackState.currentSong?.id == song.id,
                        isPlaying = playbackState.isPlaying,
                        onPlayClick = { onPlaySongs(filteredSortedSongs, index, sourceLabel) },
                        onMoreClick = { actionSong = song },
                        onSwipeAddToQueue = { onAddToQueue(song) },
                        onSwipePlayNext = { onPlayNext(song) }
                    )
                }
            }
        }
    }

    actionSong?.let { target ->
        val freshSong = rawSongs.firstOrNull { it.id == target.id } ?: target
        val matchingTag = freshSong.tags.firstOrNull { it.name.equals(normalizedTagName, ignoreCase = true) }
        SongActionBottomSheet(
            song = freshSong,
            onDismiss = { actionSong = null },
            onPlayNext = { onPlayNext(freshSong) },
            onAddToQueue = { onAddToQueue(freshSong) },
            onAddToPlaylist = { playlistDialogSong = freshSong },
            onManageGenres = { genreDialogSong = freshSong },
            onManageTags = { tagDialogSong = freshSong },
            onShowDetails = { detailsSong = freshSong },
            onDeleteFromLibrary = { deleteConfirmSong = freshSong },
            extraPlaylistActionLabel = if (matchingTag != null) "Remove #$normalizedTagName from track" else null,
            onExtraPlaylistAction = matchingTag?.let { t ->
                { viewModel.removeTagFromSong(freshSong.id, t.id) }
            },
            onOpenLyrics = { onOpenLyrics(freshSong.id) },
            onPlayNow = {
                val idx = filteredSortedSongs.indexOfFirst { it.id == freshSong.id }.coerceAtLeast(0)
                onPlaySongs(filteredSortedSongs.ifEmpty { listOf(freshSong) }, idx, sourceLabel)
            },
            onToggleFavorite = { viewModel.toggleFavorite(freshSong.id) },
            onViewHistory = { historySong = freshSong },
            onOpenJournal = { onOpenJournalForSong(freshSong) }
        )
    }

    if (showAddTracksDialog) {
        var dialogQuery by remember { mutableStateOf("") }
        var selectedIds by remember { mutableStateOf(emptySet<Long>()) }
        val candidates = remember(state.songs, rawSongs, dialogQuery) {
            val existingIds = rawSongs.map { it.id }.toSet()
            state.songs.filter { s ->
                s.id !in existingIds && (
                    dialogQuery.isBlank() ||
                        s.title.contains(dialogQuery, ignoreCase = true) ||
                        s.artist.contains(dialogQuery, ignoreCase = true)
                    )
            }
        }
        AlertDialog(
            onDismissRequest = { showAddTracksDialog = false },
            title = { Text("Add Tracks to #$normalizedTagName") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = dialogQuery,
                        onValueChange = { dialogQuery = it },
                        placeholder = { Text("Search tracks...") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (candidates.isEmpty()) {
                        Text(
                            text = "All matching library tracks already have #$normalizedTagName.",
                            style = MaterialTheme.typography.bodySmall,
                            color = tokens.mutedText
                        )
                    } else {
                        LazyColumn(modifier = Modifier.height(260.dp)) {
                            itemsIndexed(candidates, key = { _, s -> s.id }) { _, candidate ->
                                val checked = candidate.id in selectedIds
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(tokens.cardShape)
                                        .clickable {
                                            selectedIds = if (checked) selectedIds - candidate.id else selectedIds + candidate.id
                                        }
                                        .padding(vertical = 6.dp, horizontal = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Checkbox(
                                        checked = checked,
                                        onCheckedChange = {
                                            selectedIds = if (checked) selectedIds - candidate.id else selectedIds + candidate.id
                                        }
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(candidate.title, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(candidate.artist, style = MaterialTheme.typography.bodySmall, color = tokens.mutedText, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.addSongsToTag(selectedIds.toList(), normalizedTagName)
                        showAddTracksDialog = false
                    },
                    enabled = selectedIds.isNotEmpty()
                ) {
                    Text("Tag (${selectedIds.size})")
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddTracksDialog = false }) { Text("Cancel") }
            }
        )
    }

    historySong?.let { target ->
        val sessions by viewModel.observeSongHistory(target.id).collectAsStateWithLifecycle(initialValue = emptyList())
        SongListeningHistoryDialog(
            song = target,
            sessions = sessions,
            playlistNamesById = state.playlistNamesById,
            onDismiss = { historySong = null }
        )
    }

    genreDialogSong?.let { target ->
        val freshSong = rawSongs.firstOrNull { it.id == target.id } ?: target
        AddGenresDialog(
            title = "Add Genres",
            subtitle = "${freshSong.title} · ${freshSong.artist}",
            initialSelectedGenres = freshSong.genres,
            allExistingGenres = state.allGenres,
            onCreateCustomGenre = { name, color -> viewModel.createCustomGenre(name, color) },
            onSave = { names, _ -> viewModel.setSongGenres(freshSong.id, names) },
            onDismiss = { genreDialogSong = null }
        )
    }

    tagDialogSong?.let { target ->
        val freshSong = rawSongs.firstOrNull { it.id == target.id } ?: target
        TagPickerDialog(
            song = freshSong,
            allTags = state.allTags,
            onToggleTag = { name -> viewModel.toggleTagForSong(freshSong.id, name) },
            onDismiss = { tagDialogSong = null }
        )
    }

    playlistDialogSong?.let { song ->
        PlaylistPickerDialog(
            song = song,
            manualPlaylists = state.manualPlaylists,
            onSelectPlaylist = { plId -> viewModel.addSongToPlaylist(plId, song.id) },
            onCreateNewPlaylist = { name -> viewModel.createPlaylistAndAddSong(name, song.id) },
            onDismiss = { playlistDialogSong = null }
        )
    }

    detailsSong?.let { target ->
        val freshSong = rawSongs.firstOrNull { it.id == target.id } ?: target
        SongDetailsDialog(
            song = freshSong,
            onEditGenres = { genreDialogSong = freshSong },
            onSetRating = { rating -> viewModel.setSongRating(freshSong.id, rating) },
            onSaveMetadata = { title, artist, albumArtist, album, year ->
                viewModel.updateSongMetadata(freshSong.id, title, artist, albumArtist, album, year)
            },
            onDismiss = { detailsSong = null }
        )
    }

    deleteConfirmSong?.let { song ->
        AlertDialog(
            onDismissRequest = { deleteConfirmSong = null },
            title = { Text("Remove from Library?") },
            text = {
                Text("Remove '${song.title}' from Personal Music? Your file on disk and listening history stay intact.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.deleteSongFromLibrary(song.id)
                        deleteConfirmSong = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) { Text("Remove") }
            },
            dismissButton = {
                TextButton(onClick = { deleteConfirmSong = null }) { Text("Cancel") }
            }
        )
    }
}
