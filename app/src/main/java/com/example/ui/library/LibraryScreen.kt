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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.Album
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Tab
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.LibrarySortOption
import com.example.data.model.Song
import com.example.playback.PlaybackUiState
import com.example.ui.components.ArtworkImage
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.PermissionAndImportCard
import com.example.ui.components.PlaylistPickerDialog
import com.example.ui.components.SongActionBottomSheet
import com.example.ui.components.SongDetailsDialog
import com.example.ui.components.SongRowItem
import com.example.ui.components.TagPickerDialog
import com.example.ui.components.ThemedCard
import com.example.ui.theme.LocalPersonalThemeTokens

@Composable
fun LibraryScreen(
    viewModel: LibraryViewModel,
    playbackState: PlaybackUiState,
    hasAudioPermission: Boolean,
    onRequestPermission: () -> Unit,
    onImportFiles: () -> Unit,
    onImportFolder: () -> Unit,
    onPlaySongs: (List<Song>, Int, String) -> Unit,
    onPlayNext: (Song) -> Unit,
    onAddToQueue: (Song) -> Unit
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val tokens = LocalPersonalThemeTokens.current

    var sortMenuExpanded by remember { mutableStateOf(false) }
    var actionSong by remember { mutableStateOf<Song?>(null) }
    var tagDialogSong by remember { mutableStateOf<Song?>(null) }
    var playlistDialogSong by remember { mutableStateOf<Song?>(null) }
    var detailsSong by remember { mutableStateOf<Song?>(null) }
    var deleteConfirmSong by remember { mutableStateOf<Song?>(null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(tokens.background)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = tokens.screenPadding, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "Music Library",
                        style = MaterialTheme.typography.headlineMedium,
                        color = tokens.onBackground
                    )
                    Text(
                        text = "${state.songs.size} tracks · ${state.albums.size} albums",
                        style = MaterialTheme.typography.bodySmall,
                        color = tokens.mutedText
                    )
                }
                Row {
                    IconButton(
                        onClick = onImportFolder,
                        modifier = Modifier.testTag("library_import_folder_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Default.FolderOpen,
                            contentDescription = "Import folder via SAF",
                            tint = tokens.onBackground
                        )
                    }
                    IconButton(
                        onClick = {
                            if (hasAudioPermission) viewModel.scanDevice() else onRequestPermission()
                        },
                        modifier = Modifier.testTag("library_rescan_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = "Scan device audio",
                            tint = tokens.primary
                        )
                    }
                    Box {
                        IconButton(
                            onClick = { sortMenuExpanded = true },
                            modifier = Modifier.testTag("library_sort_btn")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Sort,
                                contentDescription = "Sort library",
                                tint = tokens.onBackground
                            )
                        }
                        DropdownMenu(
                            expanded = sortMenuExpanded,
                            onDismissRequest = { sortMenuExpanded = false }
                        ) {
                            LibrarySortOption.entries.forEach { opt ->
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            if (opt == state.sortOption) "✓ ${opt.label}" else opt.label
                                        )
                                    },
                                    onClick = {
                                        viewModel.setSortOption(opt)
                                        sortMenuExpanded = false
                                    }
                                )
                            }
                        }
                    }
                }
            }

            OutlinedTextField(
                value = state.searchQuery,
                onValueChange = viewModel::setSearchQuery,
                placeholder = { Text("Search songs, artists, albums, #tags") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                trailingIcon = {
                    if (state.searchQuery.isNotEmpty()) {
                        IconButton(onClick = { viewModel.setSearchQuery("") }) {
                            Icon(Icons.Default.Close, contentDescription = "Clear search")
                        }
                    }
                },
                singleLine = true,
                shape = tokens.cardShape,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("library_search_input")
            )

            if (state.allTags.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    state.allTags.forEach { tag ->
                        FilterChip(
                            selected = state.selectedTagFilter == tag.name,
                            onClick = { viewModel.setTagFilter(tag.name) },
                            label = { Text("#${tag.name}") }
                        )
                    }
                }
            }

            ScrollableTabRow(
                selectedTabIndex = state.selectedTab.ordinal,
                containerColor = tokens.background,
                contentColor = tokens.primary,
                edgePadding = 0.dp
            ) {
                LibraryTab.entries.forEach { tab ->
                    Tab(
                        selected = state.selectedTab == tab,
                        onClick = { viewModel.setTab(tab) },
                        text = { Text(tab.label) },
                        modifier = Modifier.testTag("library_tab_${tab.name.lowercase()}")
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
            state.statusBanner?.let { banner ->
                item {
                    ThemedCard(containerColor = tokens.surfaceVariant) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(banner, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                            Text(
                                "OK",
                                style = MaterialTheme.typography.labelLarge,
                                color = tokens.primary,
                                modifier = Modifier
                                    .clickable { viewModel.clearBanner() }
                                    .padding(6.dp)
                            )
                        }
                    }
                }
            }

            if (state.songs.isEmpty() && (!hasAudioPermission || state.searchQuery.isBlank())) {
                item {
                    PermissionAndImportCard(
                        hasAudioPermission = hasAudioPermission,
                        isScanning = state.isScanning,
                        onRequestPermission = onRequestPermission,
                        onScanDevice = { viewModel.scanDevice() },
                        onImportFiles = onImportFiles,
                        onImportFolder = onImportFolder
                    )
                }
            }

            when (state.selectedTab) {
                LibraryTab.SONGS -> {
                    if (state.songs.isEmpty()) {
                        item {
                            EmptyStateCard(
                                title = if (state.searchQuery.isNotBlank()) "No matching tracks" else "No audio files yet",
                                subtitle = if (state.searchQuery.isNotBlank()) {
                                    "Try clearing your search or hashtag filter."
                                } else {
                                    "Scan device storage or import audio files via the buttons above."
                                }
                            )
                        }
                    } else {
                        items(state.songs, key = { it.id }) { song ->
                            val idx = state.songs.indexOf(song)
                            SongRowItem(
                                song = song,
                                isCurrent = playbackState.currentSong?.id == song.id,
                                isPlaying = playbackState.isPlaying,
                                onPlayClick = { onPlaySongs(state.songs, idx, "LIBRARY") },
                                onMoreClick = { actionSong = song }
                            )
                        }
                    }
                }

                LibraryTab.ALBUMS -> {
                    items(state.albums, key = { it.name }) { album ->
                        ThemedCard(
                            onClick = { onPlaySongs(album.songs, 0, "ALBUM:${album.name}") }
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                ArtworkImage(
                                    artworkPath = album.artworkPath,
                                    title = album.name,
                                    size = 56.dp
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        album.name,
                                        style = MaterialTheme.typography.titleMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        "${album.artist} · ${album.songs.size} tracks",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = tokens.mutedText
                                    )
                                }
                                Icon(
                                    imageVector = Icons.Default.Album,
                                    contentDescription = null,
                                    tint = tokens.primary
                                )
                            }
                        }
                    }
                }

                LibraryTab.ARTISTS -> {
                    items(state.artists, key = { it.name }) { artist ->
                        ThemedCard(
                            onClick = { onPlaySongs(artist.songs, 0, "ARTIST:${artist.name}") }
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Default.Person,
                                    contentDescription = null,
                                    tint = tokens.primary,
                                    modifier = Modifier.size(36.dp)
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(artist.name, style = MaterialTheme.typography.titleMedium)
                                    Text(
                                        "${artist.songs.size} tracks · ${artist.albumCount} albums",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = tokens.mutedText
                                    )
                                }
                            }
                        }
                    }
                }

                LibraryTab.FORMATS -> {
                    items(state.formats, key = { it.format }) { group ->
                        ThemedCard(
                            onClick = { onPlaySongs(group.songs, 0, "FORMAT:${group.format}") }
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Default.AudioFile,
                                    contentDescription = null,
                                    tint = tokens.accent,
                                    modifier = Modifier.size(32.dp)
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(group.format, style = MaterialTheme.typography.titleMedium)
                                    Text(
                                        "${group.songs.size} local files",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = tokens.mutedText
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    actionSong?.let { song ->
        SongActionBottomSheet(
            song = song,
            onDismiss = { actionSong = null },
            onPlayNext = { onPlayNext(song) },
            onAddToQueue = { onAddToQueue(song) },
            onAddToPlaylist = { playlistDialogSong = song },
            onManageTags = { tagDialogSong = song },
            onShowDetails = { detailsSong = song },
            onDeleteFromLibrary = { deleteConfirmSong = song }
        )
    }

    tagDialogSong?.let { currentTarget ->
        val freshSong = state.songs.firstOrNull { it.id == currentTarget.id } ?: currentTarget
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

    detailsSong?.let { song ->
        SongDetailsDialog(song = song, onDismiss = { detailsSong = null })
    }

    deleteConfirmSong?.let { song ->
        AlertDialog(
            onDismissRequest = { deleteConfirmSong = null },
            title = { Text("Remove from Library?") },
            text = {
                Text(
                    "Remove '${song.title}' from Personal Music? Your audio file on disk will NOT be deleted, and past listening statistics will be preserved."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.deleteSongFromLibrary(song.id)
                        deleteConfirmSong = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("Remove")
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteConfirmSong = null }) { Text("Cancel") }
            }
        )
    }
}
