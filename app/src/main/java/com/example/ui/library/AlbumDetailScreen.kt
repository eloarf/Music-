package com.example.ui.library

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AlbumDetailScreen(
    albumName: String,
    artistName: String,
    viewModel: LibraryViewModel,
    playbackState: PlaybackUiState,
    onBack: () -> Unit,
    onPlaySongs: (List<Song>, Int, String) -> Unit,
    onShuffleSongs: ((List<Song>, String) -> Unit)? = null,
    onPlayNext: (Song) -> Unit,
    onAddToQueue: (Song) -> Unit,
    onOpenLyrics: (Long) -> Unit = {},
    onOpenJournalForSong: (Song) -> Unit = {},
    onOpenArtist: ((String) -> Unit)? = null
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val albumSongs by viewModel.observeAlbumSongs(albumName).collectAsStateWithLifecycle(initialValue = emptyList())
    val albumDefaults by viewModel.observeAlbumDefaultGenres(albumName).collectAsStateWithLifecycle(initialValue = emptyList())
    val albumProfile by viewModel.observeAlbumProfile(albumName).collectAsStateWithLifecycle(initialValue = null)
    val tokens = LocalPersonalThemeTokens.current

    var showAlbumGenresDialog by remember { mutableStateOf(false) }
    var actionSong by remember { mutableStateOf<Song?>(null) }
    var genreDialogSong by remember { mutableStateOf<Song?>(null) }
    var tagDialogSong by remember { mutableStateOf<Song?>(null) }
    var playlistDialogSong by remember { mutableStateOf<Song?>(null) }
    var detailsSong by remember { mutableStateOf<Song?>(null) }
    var historySong by remember { mutableStateOf<Song?>(null) }
    var deleteConfirmSong by remember { mutableStateOf<Song?>(null) }

    val heroArtwork = albumSongs.firstOrNull { it.artworkPath != null }?.artworkPath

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
                modifier = Modifier.testTag("album_detail_back_btn")
            ) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = tokens.onBackground)
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(albumName, style = MaterialTheme.typography.titleLarge, color = tokens.onBackground)
                Text(
                    "$artistName · ${albumSongs.size} tracks",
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
            // Album Header + Play Actions
            item {
                ThemedCard(containerColor = tokens.surfaceVariant) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        ArtworkImage(artworkPath = heroArtwork, title = albumName, size = 76.dp)
                        Spacer(modifier = Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(albumName, style = MaterialTheme.typography.headlineSmall)
                            Text(
                                text = artistName,
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (onOpenArtist != null) tokens.primary else tokens.mutedText,
                                modifier = if (onOpenArtist != null) {
                                    Modifier.clickable { onOpenArtist(artistName) }
                                } else Modifier
                            )
                            Text(
                                "${albumSongs.size} tracks",
                                style = MaterialTheme.typography.labelMedium,
                                color = tokens.primary
                            )
                        }
                    }
                    if (albumSongs.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(12.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Button(
                                onClick = { onPlaySongs(albumSongs, 0, "ALBUM:$albumName") },
                                modifier = Modifier.weight(1f),
                                shape = tokens.pillShape,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = tokens.primary,
                                    contentColor = tokens.onPrimary
                                )
                            ) {
                                Icon(Icons.Default.PlayArrow, contentDescription = null)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Play Album")
                            }
                            OutlinedButton(
                                onClick = {
                                    if (onShuffleSongs != null) {
                                        onShuffleSongs(albumSongs, "ALBUM:$albumName")
                                    } else {
                                        onPlaySongs(albumSongs.shuffled(), 0, "ALBUM:$albumName")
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

            // Album-Level Default Genres Card (with song-level override awareness)
            item {
                ThemedCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Default.Category, contentDescription = null, tint = tokens.primary)
                            Spacer(modifier = Modifier.width(8.dp))
                            Column {
                                Text("Album Default Genres", style = MaterialTheme.typography.titleMedium)
                                Text(
                                    "Applies to album tracks without individual genre overrides",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = tokens.mutedText
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    if (albumDefaults.isEmpty()) {
                        Text(
                            text = "No album default genres set.",
                            style = MaterialTheme.typography.bodySmall,
                            color = tokens.mutedText
                        )
                    } else {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            albumDefaults.forEach { genre ->
                                Box(
                                    modifier = Modifier
                                        .clip(tokens.pillShape)
                                        .border(1.dp, Color(genre.colorHex.toInt()), tokens.pillShape)
                                        .padding(horizontal = 10.dp, vertical = 4.dp)
                                ) {
                                    Text(genre.name, style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = { showAlbumGenresDialog = true },
                            shape = tokens.pillShape,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("album_edit_genres_btn")
                        ) {
                            Text(if (albumDefaults.isEmpty()) "Set Album Genres" else "Edit Album Genres")
                        }
                        if (albumDefaults.isNotEmpty() && albumSongs.isNotEmpty()) {
                            OutlinedButton(
                                onClick = { viewModel.applyAlbumDefaultsToAllTracks(albumName, overwriteManualOverrides = true) },
                                shape = tokens.pillShape
                            ) {
                                Text("Sync All Tracks")
                            }
                        }
                    }
                }
            }

            albumProfile?.takeIf { it.totalSessions > 0 }?.let { prof ->
                item {
                    ThemedCard(modifier = Modifier.testTag("album_intelligence_card")) {
                        Text("Album Intelligence", style = MaterialTheme.typography.titleMedium)
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "${prof.exploredTrackCount}/${prof.totalTracksInAlbum} tracks explored (${String.format(java.util.Locale.US, "%.0f", prof.exploredPercent)}%) · ${com.example.core.FormatUtils.formatListeningTime(prof.totalListenedMs)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = tokens.primary
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "${prof.fullAlbumSequentialRuns} sequential album run(s) · ${String.format(java.util.Locale.US, "%.0f", prof.avgCompletionPercent)}% avg completion",
                            style = MaterialTheme.typography.bodySmall,
                            color = tokens.mutedText
                        )
                        prof.mostPlayedTrack?.let { top ->
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "Most played: ${top.name}" + (prof.leastPlayedTrackName?.let { " · Least/unplayed: $it" } ?: ""),
                                style = MaterialTheme.typography.labelSmall,
                                color = tokens.mutedText
                            )
                        }
                        prof.longestGapDays?.let { gap ->
                            Text(
                                text = "Longest revisit gap: $gap day(s)",
                                style = MaterialTheme.typography.labelSmall,
                                color = tokens.mutedText
                            )
                        }
                    }
                }
            }

            if (albumSongs.isEmpty()) {
                item {
                    EmptyStateCard(
                        title = "No tracks found",
                        subtitle = "Tracks for this album are currently unavailable or filtered out."
                    )
                }
            } else {
                itemsIndexed(
                    items = albumSongs,
                    key = { _, s -> s.id },
                    contentType = { _, _ -> "song_row" }
                ) { index, song ->
                    SwipeableSongRow(
                        song = song,
                        isCurrent = playbackState.currentSong?.id == song.id,
                        isPlaying = playbackState.isPlaying,
                        onPlayClick = { onPlaySongs(albumSongs, index, "ALBUM:$albumName") },
                        onMoreClick = { actionSong = song },
                        onSwipeAddToQueue = { onAddToQueue(song) },
                        onSwipePlayNext = { onPlayNext(song) }
                    )
                }
            }
        }
    }

    if (showAlbumGenresDialog) {
        AddGenresDialog(
            title = "Album Default Genres",
            subtitle = "$albumName · Applied to unedited tracks while keeping individual track overrides",
            initialSelectedGenres = albumDefaults,
            allExistingGenres = state.allGenres,
            showReplaceToggle = true,
            onCreateCustomGenre = { name, color -> viewModel.createCustomGenre(name, color) },
            onSave = { selectedNames, overwriteExisting ->
                viewModel.setAlbumDefaultGenres(
                    albumName = albumName,
                    genreNames = selectedNames,
                    applyToTracksWithoutOverride = true
                )
                if (overwriteExisting) {
                    viewModel.applyAlbumDefaultsToAllTracks(albumName, overwriteManualOverrides = true)
                }
            },
            onDismiss = { showAlbumGenresDialog = false }
        )
    }

    actionSong?.let { song ->
        val freshSong = albumSongs.firstOrNull { it.id == song.id } ?: song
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
                val idx = albumSongs.indexOfFirst { it.id == freshSong.id }.coerceAtLeast(0)
                onPlaySongs(albumSongs.ifEmpty { listOf(freshSong) }, idx, "ALBUM:$albumName")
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
        val freshSong = albumSongs.firstOrNull { it.id == target.id } ?: target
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
        val freshSong = albumSongs.firstOrNull { it.id == target.id } ?: target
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
        val freshSong = albumSongs.firstOrNull { it.id == target.id } ?: target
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
