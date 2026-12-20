package com.example.ui.library

import androidx.compose.foundation.background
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
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.Song
import com.example.genres.GenreCategory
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

enum class GenreDetailSort(val label: String) {
    RECENTLY_ADDED("Recently Added"),
    MOST_PLAYED("Most Played"),
    ALPHABETICAL("Alphabetical")
}

@Composable
fun GenreDetailScreen(
    genreId: Long,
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
    val playCounts by viewModel.observeSongPlayCounts().collectAsStateWithLifecycle(initialValue = emptyMap())
    val tokens = LocalPersonalThemeTokens.current

    val genre = state.allGenres.firstOrNull { it.id == genreId }
    val rawSongs by viewModel.observeGenreSongs(genreId).collectAsStateWithLifecycle(initialValue = emptyList())
    var sortMode by remember { mutableStateOf(GenreDetailSort.RECENTLY_ADDED) }

    val sortedSongs = remember(rawSongs, sortMode, playCounts) {
        when (sortMode) {
            GenreDetailSort.RECENTLY_ADDED -> rawSongs.sortedByDescending { it.dateAdded }
            GenreDetailSort.MOST_PLAYED -> rawSongs.sortedWith(
                compareByDescending<Song> { playCounts[it.id] ?: 0 }
                    .thenBy { it.title.lowercase() }
            )
            GenreDetailSort.ALPHABETICAL -> rawSongs.sortedBy { it.title.lowercase() }
        }
    }

    var actionSong by remember { mutableStateOf<Song?>(null) }
    var genreDialogSong by remember { mutableStateOf<Song?>(null) }
    var tagDialogSong by remember { mutableStateOf<Song?>(null) }
    var playlistDialogSong by remember { mutableStateOf<Song?>(null) }
    var detailsSong by remember { mutableStateOf<Song?>(null) }
    var historySong by remember { mutableStateOf<Song?>(null) }
    var deleteConfirmSong by remember { mutableStateOf<Song?>(null) }

    val genreColor = genre?.let { Color(it.colorHex.toInt()) } ?: tokens.primary
    val previewArtworks = remember(sortedSongs) {
        sortedSongs.mapNotNull { it.artworkPath }.distinct().take(4)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(tokens.background)
            .statusBarsPadding()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.testTag("genre_detail_back_btn")
            ) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = tokens.onBackground)
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = genre?.name ?: "Genre",
                    style = MaterialTheme.typography.titleLarge,
                    color = tokens.onBackground
                )
                Text(
                    text = "${sortedSongs.size} track(s)",
                    style = MaterialTheme.typography.bodySmall,
                    color = tokens.mutedText
                )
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
            item {
                ThemedCard(containerColor = genreColor.copy(alpha = 0.16f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (previewArtworks.isNotEmpty()) {
                            ArtworkImage(
                                artworkPath = previewArtworks.first(),
                                title = genre?.name ?: "Genre",
                                size = 72.dp
                            )
                        } else {
                            Box(
                                modifier = Modifier
                                    .size(72.dp)
                                    .clip(tokens.cardShape)
                                    .background(genreColor.copy(alpha = 0.25f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Category,
                                    contentDescription = null,
                                    tint = genreColor,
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
                                        .background(genreColor)
                                )
                                Text(
                                    text = genre?.let {
                                        if (it.isCustom) "Custom Genre"
                                        else GenreCategory.fromStored(it.category).displayName
                                    } ?: "Genre",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = genreColor
                                )
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = genre?.name ?: "Genre",
                                style = MaterialTheme.typography.headlineSmall
                            )
                            Text(
                                text = "${sortedSongs.size} tracks · ${sortedSongs.map { it.artist }.distinct().size} artists",
                                style = MaterialTheme.typography.bodySmall,
                                color = tokens.mutedText
                            )
                        }
                    }
                    if (sortedSongs.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(12.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Button(
                                onClick = {
                                    onPlaySongs(sortedSongs, 0, "GENRE:${genre?.name ?: "Genre"}")
                                },
                                modifier = Modifier.weight(1f),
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
                                    val src = "GENRE:${genre?.name ?: "Genre"}"
                                    if (onShuffleSongs != null) {
                                        onShuffleSongs(sortedSongs, src)
                                    } else {
                                        onPlaySongs(sortedSongs.shuffled(), 0, src)
                                    }
                                },
                                modifier = Modifier.weight(1f),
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

            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Sort:", style = MaterialTheme.typography.labelSmall, color = tokens.mutedText)
                    GenreDetailSort.entries.forEach { mode ->
                        FilterChip(
                            selected = sortMode == mode,
                            onClick = { sortMode = mode },
                            label = { Text(mode.label) },
                            modifier = Modifier.testTag("genre_sort_${mode.name.lowercase()}")
                        )
                    }
                }
            }

            if (sortedSongs.isEmpty()) {
                item {
                    EmptyStateCard(
                        title = "No songs in this genre yet",
                        subtitle = "Assign '${genre?.name ?: "this genre"}' to any track or album to see it here."
                    )
                }
            } else {
                itemsIndexed(
                    items = sortedSongs,
                    key = { _, s -> s.id },
                    contentType = { _, _ -> "song_row" }
                ) { index, song ->
                    SwipeableSongRow(
                        song = song,
                        isCurrent = playbackState.currentSong?.id == song.id,
                        isPlaying = playbackState.isPlaying,
                        onPlayClick = {
                            onPlaySongs(sortedSongs, index, "GENRE:${genre?.name ?: "Genre"}")
                        },
                        onMoreClick = { actionSong = song },
                        onSwipeAddToQueue = { onAddToQueue(song) },
                        onSwipePlayNext = { onPlayNext(song) }
                    )
                }
            }
        }
    }

    actionSong?.let { target ->
        val freshSong = sortedSongs.firstOrNull { it.id == target.id } ?: target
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
            onOpenLyrics = { onOpenLyrics(freshSong.id) },
            onPlayNow = {
                val idx = sortedSongs.indexOfFirst { it.id == freshSong.id }.coerceAtLeast(0)
                onPlaySongs(sortedSongs.ifEmpty { listOf(freshSong) }, idx, "GENRE:${genre?.name ?: "Genre"}")
            },
            onToggleFavorite = { viewModel.toggleFavorite(freshSong.id) },
            onViewHistory = { historySong = freshSong },
            onOpenJournal = { onOpenJournalForSong(freshSong) }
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
        val freshSong = sortedSongs.firstOrNull { it.id == target.id } ?: target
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
        val freshSong = sortedSongs.firstOrNull { it.id == target.id } ?: target
        TagPickerDialog(
            song = freshSong,
            allTags = state.allTags,
            onToggleTag = { tagName -> viewModel.toggleTagForSong(freshSong.id, tagName) },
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
        val freshSong = sortedSongs.firstOrNull { it.id == target.id } ?: target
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
