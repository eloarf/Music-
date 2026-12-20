package com.example.ui.library

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Person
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.FormatUtils
import com.example.data.database.entity.JournalEntryEntity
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
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ArtistDetailScreen(
    artistName: String,
    viewModel: LibraryViewModel,
    playbackState: PlaybackUiState,
    journalEntries: List<JournalEntryEntity> = emptyList(),
    onBack: () -> Unit,
    onPlaySongs: (List<Song>, Int, String) -> Unit,
    onShuffleSongs: ((List<Song>, String) -> Unit)? = null,
    onPlayNext: (Song) -> Unit,
    onAddToQueue: (Song) -> Unit,
    onOpenAlbum: (String, String) -> Unit,
    onOpenLyrics: (Long) -> Unit = {},
    onOpenJournalForSong: (Song) -> Unit = {}
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val artistSongs by viewModel.observeArtistSongs(artistName).collectAsStateWithLifecycle(initialValue = emptyList())
    val artistAlbums by viewModel.observeArtistAlbums(artistName).collectAsStateWithLifecycle(initialValue = emptyList())
    val profile by viewModel.observeArtistProfile(artistName).collectAsStateWithLifecycle(initialValue = null)
    val tokens = LocalPersonalThemeTokens.current

    var actionSong by remember { mutableStateOf<Song?>(null) }
    var genreDialogSong by remember { mutableStateOf<Song?>(null) }
    var tagDialogSong by remember { mutableStateOf<Song?>(null) }
    var playlistDialogSong by remember { mutableStateOf<Song?>(null) }
    var detailsSong by remember { mutableStateOf<Song?>(null) }
    var editArtistsSong by remember { mutableStateOf<Song?>(null) }
    var historySong by remember { mutableStateOf<Song?>(null) }
    var deleteConfirmSong by remember { mutableStateOf<Song?>(null) }
    var showArtistMenu by remember { mutableStateOf(false) }
    var showRenameDialog by remember { mutableStateOf(false) }
    var showMergeDialog by remember { mutableStateOf(false) }
    var showAliasDialog by remember { mutableStateOf(false) }

    val canonicalEntity = remember(state.allArtists, artistName) {
        val normKey = com.example.artists.ArtistNormalizer.normalizeKey(artistName)
        state.allArtists.firstOrNull {
            it.normalizedKey == normKey || it.name.equals(artistName, ignoreCase = true)
        }
    }
    val collabCount = remember(artistSongs) {
        artistSongs.count { com.example.artists.ArtistCreditResolver.creditsForSong(it).size > 1 }
    }
    val heroArtwork = artistSongs.firstOrNull { it.artworkPath != null }?.artworkPath
    val artistSongIds = remember(artistSongs) { artistSongs.map { it.id }.toSet() }
    val matchingJournal = remember(journalEntries, artistName, artistSongIds) {
        journalEntries.filter { entry ->
            entry.artistSnapshot?.equals(artistName, ignoreCase = true) == true ||
                (entry.songId != null && entry.songId in artistSongIds)
        }
    }
    val dateFmt = remember { SimpleDateFormat("MMM d, yyyy", Locale.US) }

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
                modifier = Modifier.testTag("artist_detail_back_btn")
            ) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = tokens.onBackground)
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = artistName,
                    style = MaterialTheme.typography.titleLarge,
                    color = tokens.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${artistSongs.size} tracks · ${artistAlbums.size} albums",
                    style = MaterialTheme.typography.bodySmall,
                    color = tokens.mutedText
                )
            }
            if (state.canUndoArtistEdit) {
                IconButton(
                    onClick = { viewModel.undoLastArtistEdit() },
                    modifier = Modifier.testTag("artist_detail_undo_btn")
                ) {
                    Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = "Undo artist edit", tint = tokens.primary)
                }
            }
            if (canonicalEntity != null) {
                Box {
                    IconButton(
                        onClick = { showArtistMenu = true },
                        modifier = Modifier.testTag("artist_detail_manage_menu_btn")
                    ) {
                        Icon(Icons.Default.MoreVert, contentDescription = "Manage artist", tint = tokens.onBackground)
                    }
                    DropdownMenu(
                        expanded = showArtistMenu,
                        onDismissRequest = { showArtistMenu = false }
                    ) {
                        DropdownMenuItem(
                            text = { Text("Rename Artist") },
                            onClick = {
                                showArtistMenu = false
                                showRenameDialog = true
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Merge Into Another Artist") },
                            onClick = {
                                showArtistMenu = false
                                showMergeDialog = true
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Add Alternate Alias") },
                            onClick = {
                                showArtistMenu = false
                                showAliasDialog = true
                            }
                        )
                    }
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
            // Artist Hero Card
            item {
                ThemedCard(containerColor = tokens.surfaceVariant) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (heroArtwork != null) {
                            ArtworkImage(artworkPath = heroArtwork, title = artistName, size = 76.dp)
                        } else {
                            Box(
                                modifier = Modifier
                                    .size(76.dp)
                                    .clip(tokens.artworkShape)
                                    .background(tokens.primary.copy(alpha = 0.16f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Person,
                                    contentDescription = artistName,
                                    tint = tokens.primary,
                                    modifier = Modifier.size(38.dp)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = artistName,
                                style = MaterialTheme.typography.headlineSmall,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            val collabSummary = if (collabCount > 0) " · $collabCount collab(s)" else ""
                            Text(
                                text = "${artistSongs.size} local track(s)$collabSummary across ${artistAlbums.size} album(s)",
                                style = MaterialTheme.typography.bodySmall,
                                color = tokens.mutedText
                            )
                        }
                    }
                    if (artistSongs.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(12.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Button(
                                onClick = { onPlaySongs(artistSongs, 0, "ARTIST:$artistName") },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("artist_play_all_btn"),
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
                                        onShuffleSongs(artistSongs, "ARTIST:$artistName")
                                    } else {
                                        onPlaySongs(artistSongs.shuffled(), 0, "ARTIST:$artistName")
                                    }
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("artist_shuffle_btn"),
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

            // Artist Listening Intelligence Card
            profile?.let { prof ->
                item {
                    ThemedCard(modifier = Modifier.testTag("artist_intelligence_card")) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = tokens.primary)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Listening Profile", style = MaterialTheme.typography.titleMedium)
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        if (prof.totalSessions == 0) {
                            Text(
                                text = "No listening sessions recorded for $artistName yet.",
                                style = MaterialTheme.typography.bodySmall,
                                color = tokens.mutedText
                            )
                        } else {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                ArtistStatTile(
                                    label = "Total Time",
                                    value = FormatUtils.formatListeningTime(prof.totalListenedMs),
                                    modifier = Modifier.weight(1f)
                                )
                                ArtistStatTile(
                                    label = "Qualified Plays",
                                    value = "${prof.qualifiedPlays}",
                                    modifier = Modifier.weight(1f)
                                )
                                ArtistStatTile(
                                    label = "Loyalty Share",
                                    value = String.format(Locale.US, "%.1f%%", prof.loyaltyScorePercent),
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                ArtistStatTile(
                                    label = "Completion Rate",
                                    value = String.format(Locale.US, "%.0f%%", prof.completionRatePercent),
                                    modifier = Modifier.weight(1f)
                                )
                                ArtistStatTile(
                                    label = "Skip Rate",
                                    value = String.format(Locale.US, "%.0f%%", prof.skipRatePercent),
                                    modifier = Modifier.weight(1f)
                                )
                                ArtistStatTile(
                                    label = "Peak Month",
                                    value = prof.peakMonthLabel ?: "—",
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            prof.discoveryDateMs?.let { discMs ->
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    text = "First heard on ${dateFmt.format(Date(discMs))} · ${prof.totalSessions} total session(s)",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = tokens.mutedText
                                )
                            }
                        }

                        if (prof.associatedGenres.isNotEmpty() || prof.associatedTags.isNotEmpty()) {
                            Spacer(modifier = Modifier.height(10.dp))
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                prof.associatedGenres.forEach { genreName ->
                                    Box(
                                        modifier = Modifier
                                            .clip(tokens.pillShape)
                                            .border(1.dp, tokens.primary.copy(alpha = 0.6f), tokens.pillShape)
                                            .padding(horizontal = 10.dp, vertical = 4.dp)
                                    ) {
                                        Text(genreName, style = MaterialTheme.typography.labelSmall, color = tokens.primary)
                                    }
                                }
                                prof.associatedTags.forEach { tagName ->
                                    Surface(shape = tokens.pillShape, color = tokens.surfaceVariant) {
                                        Text(
                                            text = tagName,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = tokens.secondary,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Albums by this artist
            if (artistAlbums.isNotEmpty()) {
                item {
                    Text(
                        text = "Albums",
                        style = MaterialTheme.typography.titleLarge,
                        color = tokens.onBackground
                    )
                }
                item {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        items(
                            items = artistAlbums,
                            key = { "art_alb_${it.name}" },
                            contentType = { "artist_album_card" }
                        ) { album ->
                            ThemedCard(
                                onClick = { onOpenAlbum(album.name, artistName) },
                                modifier = Modifier.width(146.dp)
                            ) {
                                ArtworkImage(
                                    artworkPath = album.artworkPath,
                                    title = album.name,
                                    size = 64.dp
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = album.name,
                                    style = MaterialTheme.typography.titleSmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${album.songs.size} track(s)",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = tokens.mutedText
                                )
                            }
                        }
                    }
                }
            }

            // Songs list
            item {
                Text(
                    text = "Tracks",
                    style = MaterialTheme.typography.titleLarge,
                    color = tokens.onBackground
                )
            }
            if (artistSongs.isEmpty()) {
                item {
                    EmptyStateCard(
                        title = "No tracks found",
                        subtitle = "No local audio files currently match $artistName."
                    )
                }
            } else {
                itemsIndexed(
                    items = artistSongs,
                    key = { _, s -> s.id },
                    contentType = { _, _ -> "song_row" }
                ) { idx, song ->
                    SwipeableSongRow(
                        song = song,
                        isCurrent = playbackState.currentSong?.id == song.id,
                        isPlaying = playbackState.isPlaying,
                        onPlayClick = { onPlaySongs(artistSongs, idx, "ARTIST:$artistName") },
                        onMoreClick = { actionSong = song },
                        onSwipeAddToQueue = { onAddToQueue(song) },
                        onSwipePlayNext = { onPlayNext(song) }
                    )
                }
            }

            // Artist journal entries
            if (matchingJournal.isNotEmpty()) {
                item {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.EditNote, contentDescription = null, tint = tokens.accent)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Journal Notes",
                            style = MaterialTheme.typography.titleLarge,
                            color = tokens.onBackground
                        )
                    }
                }
                items(
                    items = matchingJournal.take(5),
                    key = { "art_jr_${it.id}" },
                    contentType = { "journal_preview" }
                ) { entry ->
                    ThemedCard {
                        Text(
                            text = entry.title.ifBlank { dateFmt.format(Date(entry.createdAt)) },
                            style = MaterialTheme.typography.titleSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val meta = listOfNotNull(
                            entry.mood?.takeIf { it.isNotBlank() },
                            entry.songTitleSnapshot?.takeIf { it.isNotBlank() },
                            dateFmt.format(Date(entry.createdAt))
                        ).joinToString(" · ")
                        Text(meta, style = MaterialTheme.typography.labelSmall, color = tokens.primary)
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = entry.content,
                            style = MaterialTheme.typography.bodySmall,
                            color = tokens.mutedText,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }

    actionSong?.let { target ->
        val freshSong = artistSongs.firstOrNull { it.id == target.id } ?: target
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
                val idx = artistSongs.indexOfFirst { it.id == freshSong.id }.coerceAtLeast(0)
                onPlaySongs(artistSongs.ifEmpty { listOf(freshSong) }, idx, "ARTIST:$artistName")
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
        val freshSong = artistSongs.firstOrNull { it.id == target.id } ?: target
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
        val freshSong = artistSongs.firstOrNull { it.id == target.id } ?: target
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
        val freshSong = artistSongs.firstOrNull { it.id == target.id } ?: target
        SongDetailsDialog(
            song = freshSong,
            onEditGenres = { genreDialogSong = freshSong },
            onEditArtistCredits = { editArtistsSong = freshSong },
            onSetRating = { rating -> viewModel.setSongRating(freshSong.id, rating) },
            onSaveMetadata = { title, artist, albumArtist, album, year ->
                viewModel.updateSongMetadata(freshSong.id, title, artist, albumArtist, album, year)
            },
            onDismiss = { detailsSong = null }
        )
    }

    editArtistsSong?.let { target ->
        val freshSong = artistSongs.firstOrNull { it.id == target.id } ?: target
        com.example.ui.artists.ArtistCreditEditorDialog(
            song = freshSong,
            allArtists = state.allArtists,
            onSave = { specs, protectRaw, markUnresolved ->
                viewModel.setSongArtistsManual(freshSong.id, specs, protectRaw, markUnresolved)
            },
            onResetToAutoParse = { viewModel.unlockAndReparseSongArtists(freshSong.id) },
            onDismiss = { editArtistsSong = null }
        )
    }

    if (showRenameDialog && canonicalEntity != null) {
        com.example.ui.artists.ArtistRenameDialog(
            artist = canonicalEntity,
            onConfirm = { newName -> viewModel.renameArtist(canonicalEntity.id, newName) },
            onDismiss = { showRenameDialog = false }
        )
    }

    if (showMergeDialog && canonicalEntity != null) {
        com.example.ui.artists.ArtistMergeDialog(
            sourceArtist = canonicalEntity,
            candidateTargets = state.allArtists,
            onConfirmMerge = { targetId, registerAlias ->
                viewModel.mergeArtists(canonicalEntity.id, targetId, registerAlias)
            },
            onDismiss = { showMergeDialog = false }
        )
    }

    if (showAliasDialog && canonicalEntity != null) {
        com.example.ui.artists.ArtistAliasDialog(
            artist = canonicalEntity,
            onConfirm = { alias -> viewModel.addArtistAlias(canonicalEntity.id, alias) },
            onDismiss = { showAliasDialog = false }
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

@Composable
private fun ArtistStatTile(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    val tokens = LocalPersonalThemeTokens.current
    Surface(
        modifier = modifier,
        shape = tokens.cardShape,
        color = tokens.surfaceVariant
    ) {
        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = tokens.mutedText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.titleSmall,
                color = tokens.primary,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
