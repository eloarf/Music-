package com.example.ui.playlists

import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.database.entity.GenreEntity
import com.example.data.database.entity.ListeningSessionEntity
import com.example.data.database.entity.PlaylistEntity
import com.example.data.database.entity.TagEntity
import com.example.data.model.PlaylistModel
import com.example.data.model.Song
import com.example.playback.PlaybackUiState
import com.example.playlists.SmartPlaylistEngine
import com.example.playlists.SmartPlaylistRuleSet
import com.example.ui.components.AddGenresDialog
import com.example.ui.components.DragReorderHandle
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.PlaylistPickerDialog
import com.example.ui.components.SmartPlaylistRuleBuilderDialog
import com.example.ui.components.SongActionBottomSheet
import com.example.ui.components.SongDetailsDialog
import com.example.ui.components.SongListeningHistoryDialog
import com.example.ui.components.SwipeableSongRow
import com.example.ui.components.TagPickerDialog
import com.example.ui.components.ThemedCard
import com.example.ui.components.rememberReorderableLazyListState
import com.example.ui.components.reorderableItemModifier
import com.example.ui.theme.LocalPersonalThemeTokens
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun PlaylistDetailScreen(
    playlistId: Long,
    viewModel: PlaylistsViewModel,
    playbackState: PlaybackUiState,
    allTags: List<TagEntity>,
    allGenres: List<GenreEntity>,
    manualPlaylists: List<PlaylistModel>,
    onBack: () -> Unit,
    onPlaySongs: (List<Song>, Int, String) -> Unit,
    onPlayPlaylist: (List<Song>, Int, Long, String) -> Unit = { list, idx, _, name ->
        onPlaySongs(list, idx, "PLAYLIST:$name")
    },
    onShufflePlaylist: ((List<Song>, Long, String) -> Unit)? = null,
    onPlayNext: (Song) -> Unit,
    onAddToQueue: (Song) -> Unit,
    onAddToPlaylist: (Long, Long) -> Unit,
    onCreatePlaylistAndAdd: (String, Long) -> Unit,
    onSaveSongGenres: (Long, List<String>) -> Unit,
    onCreateCustomGenre: (String, Long) -> Unit,
    onToggleTag: (Long, String) -> Unit,
    onSaveSongMetadata: (Long, String, String, String, String, Int) -> Unit,
    onDeleteSongFromLibrary: (Long) -> Unit,
    onToggleFavorite: ((Long) -> Unit)? = null,
    onOpenLyrics: ((Long) -> Unit)? = null,
    onOpenJournalForSong: ((Song) -> Unit)? = null,
    onSetSongRating: ((Long, Int) -> Unit)? = null,
    observeSongHistory: (Long) -> Flow<List<ListeningSessionEntity>> = { flowOf(emptyList()) },
    playlistNamesById: Map<Long, String> = emptyMap()
) {
    val playlist by viewModel.observePlaylist(playlistId).collectAsStateWithLifecycle(initialValue = null)
    val songs by viewModel.observePlaylistSongs(playlistId).collectAsStateWithLifecycle(initialValue = emptyList())
    val playlistProfile by viewModel.observePlaylistProfile(playlistId).collectAsStateWithLifecycle(
        initialValue = com.example.analytics.PlaylistIntelligenceProfile(playlistId = playlistId)
    )
    val tokens = LocalPersonalThemeTokens.current

    var sortMenuOpen by remember { mutableStateOf(false) }
    var renameDialogOpen by remember { mutableStateOf(false) }
    var editRulesDialogOpen by remember { mutableStateOf(false) }
    var actionSong by remember { mutableStateOf<Song?>(null) }
    var genreDialogSong by remember { mutableStateOf<Song?>(null) }
    var tagDialogSong by remember { mutableStateOf<Song?>(null) }
    var playlistDialogSong by remember { mutableStateOf<Song?>(null) }
    var detailsSong by remember { mutableStateOf<Song?>(null) }
    var historySong by remember { mutableStateOf<Song?>(null) }
    var deleteConfirmSong by remember { mutableStateOf<Song?>(null) }

    val pl = playlist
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
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = tokens.onBackground)
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = pl?.name ?: "Playlist",
                    style = MaterialTheme.typography.titleLarge,
                    color = tokens.onBackground
                )
                val subtitle = when (pl?.playlistType) {
                    PlaylistEntity.TYPE_SMART_TAG -> "Smart #Tags: ${pl.smartTagQuery ?: ""} · ${songs.size} tracks"
                    PlaylistEntity.TYPE_SMART_RULES -> {
                        val ruleDesc = SmartPlaylistEngine.decode(pl.smartRulesJson)
                            ?.let { SmartPlaylistEngine.describeRuleSet(it) } ?: "Smart Rules"
                        "$ruleDesc · ${songs.size} tracks"
                    }
                    else -> "${songs.size} tracks"
                }
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = tokens.mutedText
                )
            }
            if (pl != null) {
                IconButton(
                    onClick = {
                        if (pl.playlistType == PlaylistEntity.TYPE_SMART_RULES) {
                            editRulesDialogOpen = true
                        } else {
                            renameDialogOpen = true
                        }
                    }
                ) {
                    Icon(Icons.Default.Edit, contentDescription = "Edit playlist", tint = tokens.onBackground)
                }
                Box {
                    IconButton(onClick = { sortMenuOpen = true }) {
                        Icon(Icons.AutoMirrored.Filled.Sort, contentDescription = "Sort playlist", tint = tokens.onBackground)
                    }
                    DropdownMenu(expanded = sortMenuOpen, onDismissRequest = { sortMenuOpen = false }) {
                        listOf(
                            PlaylistEntity.SORT_CUSTOM to "Custom Order",
                            PlaylistEntity.SORT_TITLE_ASC to "Title A–Z",
                            PlaylistEntity.SORT_ARTIST_ASC to "Artist",
                            PlaylistEntity.SORT_RECENTLY_ADDED to "Recently Added",
                            PlaylistEntity.SORT_DURATION_DESC to "Duration"
                        ).forEach { (key, label) ->
                            DropdownMenuItem(
                                text = { Text(if (pl.sortPreference == key) "✓ $label" else label) },
                                onClick = {
                                    viewModel.updateSortPreference(pl, key)
                                    sortMenuOpen = false
                                }
                            )
                        }
                    }
                }
            }
        }

        if (songs.isNotEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = tokens.screenPadding, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = {
                            if (pl != null) {
                                onPlayPlaylist(songs, 0, pl.id, pl.name)
                            } else {
                                onPlaySongs(songs, 0, "PLAYLIST:Playlist")
                            }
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
                            when {
                                pl != null && onShufflePlaylist != null -> onShufflePlaylist(songs, pl.id, pl.name)
                                pl != null -> onPlayPlaylist(songs.shuffled(), 0, pl.id, pl.name)
                                else -> onPlaySongs(songs.shuffled(), 0, "PLAYLIST:Playlist")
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
                Text(
                    text = "Shuffle mode: ${playbackState.smartShuffleMode.label}",
                    style = MaterialTheme.typography.labelSmall,
                    color = tokens.mutedText,
                    modifier = Modifier.align(Alignment.End)
                )
            }
        }

        val listState = rememberLazyListState()
        val reorderState = rememberReorderableLazyListState(listState = listState, headerItemCount = 0)
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = tokens.screenPadding,
                end = tokens.screenPadding,
                top = 6.dp,
                bottom = 110.dp
            ),
            verticalArrangement = Arrangement.spacedBy(tokens.itemSpacing)
        ) {
            if (playlistProfile.totalSessions > 0) {
                item(key = "playlist_intelligence_card") {
                    val dateFmt = remember { SimpleDateFormat("MMM d, yyyy", Locale.US) }
                    ThemedCard(containerColor = tokens.surfaceVariant) {
                        Text("Playlist Listening Stats", style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = "Strictly tracked from plays started inside this playlist",
                            style = MaterialTheme.typography.labelSmall,
                            color = tokens.mutedText
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "${com.example.core.FormatUtils.formatListeningTime(playlistProfile.totalListenedMs)} · ${playlistProfile.qualifiedPlays} qualified plays · ${playlistProfile.activeDaysCount} active day(s)",
                            style = MaterialTheme.typography.bodySmall,
                            color = tokens.primary
                        )
                        Text(
                            text = String.format(
                                Locale.US,
                                "%.0f%% completion · %.0f%% skip rate",
                                playlistProfile.completionRatePercent,
                                playlistProfile.skipRatePercent
                            ) + (playlistProfile.lastPlayedMs?.let { " · Last played ${dateFmt.format(Date(it))}" } ?: ""),
                            style = MaterialTheme.typography.labelSmall,
                            color = tokens.mutedText
                        )
                        playlistProfile.topTrack?.let { top ->
                            Text(
                                text = "Top in playlist: ${top.name} (${top.playCount} plays)",
                                style = MaterialTheme.typography.labelSmall,
                                color = tokens.onSurface
                            )
                        }
                    }
                }
            }
            if (songs.isEmpty()) {
                item {
                    EmptyStateCard(
                        title = "No tracks in this playlist",
                        subtitle = if (pl?.playlistType == PlaylistEntity.TYPE_SMART_TAG) {
                            "Tag songs in your Library with matching #hashtags and they will appear here automatically."
                        } else {
                            "Open the menu on any song in your Library to add it to this playlist."
                        }
                    )
                }
            } else {
                val isManualCustomOrder = pl?.playlistType == PlaylistEntity.TYPE_MANUAL &&
                    pl.sortPreference == PlaylistEntity.SORT_CUSTOM
                itemsIndexed(
                    items = songs,
                    key = { _, s -> s.id },
                    contentType = { _, _ -> "song_row" }
                ) { index, song ->
                    Column(
                        modifier = Modifier.then(Modifier.reorderableItemModifier(reorderState, song.id))
                    ) {
                        SwipeableSongRow(
                            song = song,
                            isCurrent = playbackState.currentSong?.id == song.id,
                            isPlaying = playbackState.isPlaying,
                            onPlayClick = {
                                if (pl != null) {
                                    onPlayPlaylist(songs, index, pl.id, pl.name)
                                } else {
                                    onPlaySongs(songs, index, "PLAYLIST:Playlist")
                                }
                            },
                            onMoreClick = { actionSong = song },
                            onSwipeAddToQueue = { onAddToQueue(song) },
                            onSwipePlayNext = { onPlayNext(song) },
                            trailingPrefix = if (isManualCustomOrder) {
                                {
                                    DragReorderHandle(
                                        state = reorderState,
                                        itemKey = song.id,
                                        index = index,
                                        itemCount = songs.size,
                                        onMove = { from, to ->
                                            viewModel.moveSongInPlaylist(playlistId, songs, from, to)
                                        },
                                        contentDescription = "Drag to reorder ${song.title}",
                                        testTag = "playlist_drag_handle_${song.id}"
                                    )
                                }
                            } else null
                        )
                        if (isManualCustomOrder) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End
                            ) {
                                IconButton(
                                    enabled = index > 0,
                                    onClick = { viewModel.moveSongInPlaylist(playlistId, songs, index, index - 1) }
                                ) {
                                    Icon(Icons.Default.ArrowUpward, contentDescription = "Move up")
                                }
                                IconButton(
                                    enabled = index < songs.lastIndex,
                                    onClick = { viewModel.moveSongInPlaylist(playlistId, songs, index, index + 1) }
                                ) {
                                    Icon(Icons.Default.ArrowDownward, contentDescription = "Move down")
                                }
                                IconButton(
                                    onClick = { viewModel.removeSongFromPlaylist(playlistId, song.id) }
                                ) {
                                    Icon(Icons.Default.DeleteOutline, contentDescription = "Remove from playlist")
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    actionSong?.let { target ->
        val freshSong = songs.firstOrNull { it.id == target.id } ?: target
        val isManual = pl?.playlistType == PlaylistEntity.TYPE_MANUAL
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
            extraPlaylistActionLabel = if (isManual) "Remove from This Playlist" else null,
            onExtraPlaylistAction = if (isManual) {
                { viewModel.removeSongFromPlaylist(playlistId, freshSong.id) }
            } else null,
            onOpenLyrics = onOpenLyrics?.let { fn -> { fn(freshSong.id) } },
            onPlayNow = {
                val idx = songs.indexOfFirst { it.id == freshSong.id }.coerceAtLeast(0)
                if (pl != null) {
                    onPlayPlaylist(songs.ifEmpty { listOf(freshSong) }, idx, pl.id, pl.name)
                } else {
                    onPlaySongs(songs.ifEmpty { listOf(freshSong) }, idx, "PLAYLIST:Playlist")
                }
            },
            onToggleFavorite = onToggleFavorite?.let { fn -> { fn(freshSong.id) } },
            onViewHistory = { historySong = freshSong },
            onOpenJournal = onOpenJournalForSong?.let { fn -> { fn(freshSong) } }
        )
    }

    historySong?.let { target ->
        val sessions by observeSongHistory(target.id).collectAsStateWithLifecycle(initialValue = emptyList())
        SongListeningHistoryDialog(
            song = target,
            sessions = sessions,
            playlistNamesById = playlistNamesById,
            onDismiss = { historySong = null }
        )
    }

    genreDialogSong?.let { target ->
        val freshSong = songs.firstOrNull { it.id == target.id } ?: target
        AddGenresDialog(
            title = "Add Genres",
            subtitle = "${freshSong.title} · ${freshSong.artist}",
            initialSelectedGenres = freshSong.genres,
            allExistingGenres = allGenres,
            onCreateCustomGenre = onCreateCustomGenre,
            onSave = { names, _ -> onSaveSongGenres(freshSong.id, names) },
            onDismiss = { genreDialogSong = null }
        )
    }

    tagDialogSong?.let { target ->
        val freshSong = songs.firstOrNull { it.id == target.id } ?: target
        TagPickerDialog(
            song = freshSong,
            allTags = allTags,
            onToggleTag = { tagName -> onToggleTag(freshSong.id, tagName) },
            onDismiss = { tagDialogSong = null }
        )
    }

    playlistDialogSong?.let { song ->
        PlaylistPickerDialog(
            song = song,
            manualPlaylists = manualPlaylists,
            onSelectPlaylist = { plId -> onAddToPlaylist(plId, song.id) },
            onCreateNewPlaylist = { name -> onCreatePlaylistAndAdd(name, song.id) },
            onDismiss = { playlistDialogSong = null }
        )
    }

    detailsSong?.let { target ->
        val freshSong = songs.firstOrNull { it.id == target.id } ?: target
        SongDetailsDialog(
            song = freshSong,
            onEditGenres = { genreDialogSong = freshSong },
            onSaveMetadata = { title, artist, albumArtist, album, year ->
                onSaveSongMetadata(freshSong.id, title, artist, albumArtist, album, year)
            },
            onSetRating = onSetSongRating?.let { cb -> { rating -> cb(freshSong.id, rating) } },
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
                        onDeleteSongFromLibrary(song.id)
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

    if (renameDialogOpen && pl != null) {
        var newName by remember(pl) { mutableStateOf(pl.name) }
        var newDesc by remember(pl) { mutableStateOf(pl.description) }
        AlertDialog(
            onDismissRequest = { renameDialogOpen = false },
            title = { Text("Edit Playlist") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = newName,
                        onValueChange = { newName = it },
                        label = { Text("Name") },
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = newDesc,
                        onValueChange = { newDesc = it },
                        label = { Text("Description") },
                        singleLine = true
                    )
                }
            },
            confirmButton = {
                Button(
                    enabled = newName.isNotBlank(),
                    onClick = {
                        viewModel.renamePlaylist(pl, newName, newDesc)
                        renameDialogOpen = false
                    }
                ) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { renameDialogOpen = false }) { Text("Cancel") }
            }
        )
    }

    if (editRulesDialogOpen && pl != null) {
        SmartPlaylistRuleBuilderDialog(
            initialName = pl.name,
            initialDescription = pl.description,
            initialRules = SmartPlaylistEngine.decode(pl.smartRulesJson) ?: SmartPlaylistRuleSet(),
            availableGenres = allGenres,
            availableTags = allTags,
            isEdit = true,
            onSave = { name, desc, rules ->
                viewModel.updateSmartRulePlaylist(pl, name, desc, rules)
            },
            onDismiss = { editRulesDialogOpen = false }
        )
    }
}
