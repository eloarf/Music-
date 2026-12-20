package com.example.ui.library

import android.animation.ValueAnimator
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.Album
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FolderOff
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material.icons.filled.Tag
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch
import kotlin.math.roundToInt
import com.example.data.model.LibrarySortOption
import com.example.data.model.Song
import com.example.playback.PlaybackUiState
import com.example.ui.components.AddGenresDialog
import com.example.ui.components.ArtworkImage
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.PermissionAndImportCard
import com.example.ui.components.PlaylistPickerDialog
import com.example.ui.components.QueueGestureTipBanner
import com.example.ui.components.SongActionBottomSheet
import com.example.ui.components.SongDetailsDialog
import com.example.ui.components.SongListeningHistoryDialog
import com.example.ui.components.SwipeableSongRow
import com.example.ui.components.TagPickerDialog
import com.example.ui.components.ThemedCard
import com.example.ui.theme.LocalPersonalThemeTokens

import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import com.example.genres.GenreCategory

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
    onAddToQueue: (Song) -> Unit,
    onOpenAlbum: (albumName: String, artistName: String) -> Unit,
    onOpenGenre: (genreId: Long) -> Unit,
    onOpenGenreManager: () -> Unit,
    onOpenDiscovery: () -> Unit = {},
    onOpenDuplicates: () -> Unit = {},
    onOpenLyrics: (Long) -> Unit = {},
    onOpenJournalForSong: (Song) -> Unit = {},
    onOpenArtist: ((String) -> Unit)? = null,
    onOpenArtistManager: () -> Unit = {},
    onOpenGlobalSearch: () -> Unit = {},
    onAddMultipleToQueue: (List<Song>) -> Unit = {},
    onDeleteFilePermanently: ((Song) -> Unit)? = null
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val searchQueryText by viewModel.searchQueryText.collectAsStateWithLifecycle()
    val tokens = LocalPersonalThemeTokens.current
    val coroutineScope = rememberCoroutineScope()
    val libraryListState = rememberLazyListState()

    val isAlphabeticalSongMode = state.selectedTab == LibraryTab.SONGS &&
        state.sortOption == LibrarySortOption.TITLE &&
        state.songs.isNotEmpty()
    val sectionedSongs = remember(state.songs, isAlphabeticalSongMode) {
        if (isAlphabeticalSongMode) {
            AlphabetSectionBuilder.buildSectionedSongItems(state.songs)
        } else {
            SectionedSongsResult(emptyList(), emptyMap())
        }
    }
    val showAlphabetScroller = isAlphabeticalSongMode && state.songs.size >= 8
    var activeScrubLetter by remember { mutableStateOf<String?>(null) }

    val animatorsEnabled = remember { ValueAnimator.areAnimatorsEnabled() }
    var showQuickActionsBar by remember { mutableStateOf(true) }
    var lastScrollIndex by remember { mutableIntStateOf(0) }
    var lastScrollOffset by remember { mutableIntStateOf(0) }
    val isAtTop by remember {
        derivedStateOf {
            libraryListState.firstVisibleItemIndex == 0 && libraryListState.firstVisibleItemScrollOffset < 24
        }
    }
    LaunchedEffect(libraryListState, state.selectedTab) {
        snapshotFlow {
            libraryListState.firstVisibleItemIndex to libraryListState.firstVisibleItemScrollOffset
        }.collect { (index, offset) ->
            val scrollingDown = index > lastScrollIndex || (index == lastScrollIndex && offset > lastScrollOffset + 18)
            val scrollingUp = index < lastScrollIndex || (index == lastScrollIndex && offset < lastScrollOffset - 18)
            when {
                index == 0 && offset < 24 -> showQuickActionsBar = true
                scrollingDown && index >= 1 -> showQuickActionsBar = false
                scrollingUp -> showQuickActionsBar = true
            }
            lastScrollIndex = index
            lastScrollOffset = offset
        }
    }

    LaunchedEffect(state.songs, state.selectedTab, state.sortOption) {
        activeScrubLetter = null
        showQuickActionsBar = true
    }

    var sortMenuExpanded by remember { mutableStateOf(false) }
    var actionSong by remember { mutableStateOf<Song?>(null) }
    var genreDialogSong by remember { mutableStateOf<Song?>(null) }
    var editArtistsSong by remember { mutableStateOf<Song?>(null) }
    var showBulkGenresDialog by remember { mutableStateOf(false) }
    var showBulkPlaylistDialog by remember { mutableStateOf(false) }
    var showBulkTagDialog by remember { mutableStateOf(false) }
    var showBulkRemoveConfirm by remember { mutableStateOf(false) }
    var tagDialogSong by remember { mutableStateOf<Song?>(null) }
    var playlistDialogSong by remember { mutableStateOf<Song?>(null) }
    var detailsSong by remember { mutableStateOf<Song?>(null) }
    var historySong by remember { mutableStateOf<Song?>(null) }
    var deleteConfirmSong by remember { mutableStateOf<Song?>(null) }

    BackHandler(enabled = state.isSelectionMode || (state.selectedTab == LibraryTab.FOLDERS && state.selectedFolderFilter != null)) {
        if (state.isSelectionMode) {
            viewModel.clearSelection()
        } else {
            viewModel.setFolderFilter(null)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(tokens.background)
            .statusBarsPadding()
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
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (state.isSelectionMode) {
                            "${state.selectedSongIds.size} Selected"
                        } else {
                            "Music Library"
                        },
                        style = MaterialTheme.typography.headlineMedium,
                        color = tokens.onBackground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${state.songs.size} tracks · ${state.albums.size} albums",
                        style = MaterialTheme.typography.bodySmall,
                        color = tokens.mutedText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = onOpenGlobalSearch,
                        modifier = Modifier.testTag("library_global_search_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Search,
                            contentDescription = "Global offline search",
                            tint = tokens.onBackground
                        )
                    }
                    if (state.selectedTab == LibraryTab.SONGS && state.songs.isNotEmpty()) {
                        IconButton(
                            onClick = { viewModel.toggleSelectionMode() },
                            modifier = Modifier.testTag("library_bulk_select_btn")
                        ) {
                            Icon(
                                imageVector = if (state.isSelectionMode) Icons.Default.Close else Icons.Default.Checklist,
                                contentDescription = if (state.isSelectionMode) "Exit bulk select" else "Bulk select songs",
                                tint = if (state.isSelectionMode) tokens.primary else tokens.onBackground
                            )
                        }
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

            AnimatedVisibility(
                visible = !state.isSelectionMode && (showQuickActionsBar || isAtTop),
                enter = if (animatorsEnabled) {
                    expandVertically(tween(180)) + fadeIn(tween(160))
                } else {
                    fadeIn(tween(0))
                },
                exit = if (animatorsEnabled) {
                    shrinkVertically(tween(150)) + fadeOut(tween(120))
                } else {
                    fadeOut(tween(0))
                }
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(vertical = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FilterChip(
                        selected = false,
                        onClick = {
                            if (hasAudioPermission) viewModel.scanDevice() else onRequestPermission()
                        },
                        label = { Text("Scan") },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Default.Refresh,
                                contentDescription = "Scan device audio",
                                tint = tokens.primary,
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        shape = tokens.pillShape,
                        modifier = Modifier.testTag("library_rescan_btn")
                    )
                    FilterChip(
                        selected = false,
                        onClick = onImportFolder,
                        label = { Text("Import Folder") },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Default.FolderOpen,
                                contentDescription = "Import folder via SAF",
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        shape = tokens.pillShape,
                        modifier = Modifier.testTag("library_import_folder_btn")
                    )
                    FilterChip(
                        selected = false,
                        onClick = onOpenDiscovery,
                        label = { Text("Discover") },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Default.Explore,
                                contentDescription = "Offline discovery",
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        shape = tokens.pillShape,
                        modifier = Modifier.testTag("library_discovery_btn")
                    )
                    FilterChip(
                        selected = false,
                        onClick = onOpenGenreManager,
                        label = { Text("Genres") },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Default.Category,
                                contentDescription = "Manage genres",
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        shape = tokens.pillShape,
                        modifier = Modifier.testTag("library_genre_manager_btn")
                    )
                    FilterChip(
                        selected = false,
                        onClick = onOpenDuplicates,
                        label = { Text("Duplicates") },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Default.ContentCopy,
                                contentDescription = "Inspect duplicates",
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        shape = tokens.pillShape,
                        modifier = Modifier.testTag("library_duplicates_btn")
                    )
                }
            }

            // Bulk Selection Action Bar
            if (state.isSelectionMode) {
                val hasSelection = state.selectedSongIds.isNotEmpty()
                ThemedCard(containerColor = tokens.surfaceVariant) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedButton(
                                onClick = { viewModel.selectAllVisible() },
                                shape = tokens.pillShape
                            ) {
                                Icon(Icons.Default.SelectAll, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Select All")
                            }
                            Text(
                                text = "${state.selectedSongIds.size} selected",
                                style = MaterialTheme.typography.titleSmall,
                                color = tokens.primary
                            )
                            TextButton(onClick = { viewModel.clearSelection() }) {
                                Text("Cancel")
                            }
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    val chosen = viewModel.getSelectedSongsSnapshot()
                                    if (chosen.isNotEmpty()) {
                                        onAddMultipleToQueue(chosen)
                                        viewModel.postBanner("Added ${chosen.size} track(s) to queue.")
                                        viewModel.clearSelection()
                                    }
                                },
                                enabled = hasSelection,
                                shape = tokens.pillShape,
                                modifier = Modifier.testTag("bulk_add_queue_btn")
                            ) {
                                Icon(Icons.AutoMirrored.Filled.QueueMusic, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Queue")
                            }
                            OutlinedButton(
                                onClick = { showBulkPlaylistDialog = true },
                                enabled = hasSelection,
                                shape = tokens.pillShape,
                                modifier = Modifier.testTag("bulk_add_playlist_btn")
                            ) {
                                Icon(Icons.AutoMirrored.Filled.PlaylistAdd, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Playlist")
                            }
                            Button(
                                onClick = { showBulkGenresDialog = true },
                                enabled = hasSelection,
                                shape = tokens.pillShape,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = tokens.primary,
                                    contentColor = tokens.onPrimary
                                ),
                                modifier = Modifier.testTag("bulk_edit_genres_btn")
                            ) {
                                Icon(Icons.Default.Category, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Genres")
                            }
                            OutlinedButton(
                                onClick = { showBulkTagDialog = true },
                                enabled = hasSelection,
                                shape = tokens.pillShape,
                                modifier = Modifier.testTag("bulk_add_tag_btn")
                            ) {
                                Icon(Icons.Default.Tag, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("#Tag")
                            }
                            OutlinedButton(
                                onClick = { showBulkRemoveConfirm = true },
                                enabled = hasSelection,
                                shape = tokens.pillShape,
                                modifier = Modifier.testTag("bulk_remove_btn")
                            ) {
                                Icon(Icons.Default.DeleteOutline, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Remove")
                            }
                        }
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

        val preSongsItemCount = 1 +
            (if (state.allGenres.isNotEmpty()) 1 else 0) +
            (if (state.allTags.isNotEmpty()) 1 else 0) +
            (if (state.statusBanner != null) 1 else 0) +
            (if (state.songs.isEmpty() && (!hasAudioPermission || (searchQueryText.isBlank() && state.selectedGenreFilter == null && state.selectedTagFilter == null))) 1 else 0) +
            (if (state.songs.isNotEmpty() && !state.hasSeenQueueGestureHint) 1 else 0)

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            LazyColumn(
                state = libraryListState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    start = tokens.screenPadding,
                    end = if (showAlphabetScroller) tokens.screenPadding + 28.dp else tokens.screenPadding,
                    top = 6.dp,
                    bottom = 110.dp
                ),
                verticalArrangement = Arrangement.spacedBy(tokens.itemSpacing)
            ) {
            item(key = "library_search_bar", contentType = "search_bar") {
                OutlinedTextField(
                    value = searchQueryText,
                    onValueChange = viewModel::setSearchQuery,
                    placeholder = { Text("Search songs, artists, albums, genres, #tags") },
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
                        .testTag("library_search_input")
                )
            }

            // Genre Filter Chips (independent from personal #hashtags)
            if (state.allGenres.isNotEmpty()) {
                item(key = "library_genre_filters", contentType = "filter_row") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Genres:", style = MaterialTheme.typography.labelSmall, color = tokens.mutedText)
                        state.allGenres.forEach { genre ->
                            FilterChip(
                                selected = state.selectedGenreFilter == genre.name,
                                onClick = { viewModel.setGenreFilter(genre.name) },
                                label = { Text(genre.name) }
                            )
                        }
                    }
                }
            }

            // Personal Hashtag Filter Chips
            if (state.allTags.isNotEmpty()) {
                item(key = "library_tag_filters", contentType = "filter_row") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Tags:", style = MaterialTheme.typography.labelSmall, color = tokens.mutedText)
                        state.allTags.forEach { tag ->
                            FilterChip(
                                selected = state.selectedTagFilter == tag.name,
                                onClick = { viewModel.setTagFilter(tag.name) },
                                label = { Text("#${tag.name}") }
                            )
                        }
                    }
                }
            }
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

            if (state.songs.isEmpty() && (!hasAudioPermission || (searchQueryText.isBlank() && state.selectedGenreFilter == null && state.selectedTagFilter == null))) {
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
                                title = if (searchQueryText.isNotBlank() || state.selectedGenreFilter != null || state.selectedTagFilter != null) {
                                    "No matching tracks"
                                } else {
                                    "No audio files yet"
                                },
                                subtitle = if (searchQueryText.isNotBlank() || state.selectedGenreFilter != null || state.selectedTagFilter != null) {
                                    "Try clearing your search, genre, or hashtag filter."
                                } else {
                                    "Scan device storage or import audio files via the buttons above."
                                }
                            )
                        }
                    } else {
                        if (!state.hasSeenQueueGestureHint) {
                            item(key = "queue_gesture_tip") {
                                QueueGestureTipBanner(
                                    visible = true,
                                    onDismiss = { viewModel.dismissQueueGestureHint() }
                                )
                            }
                        }
                        if (isAlphabeticalSongMode) {
                            items(
                                items = sectionedSongs.entries,
                                key = { entry ->
                                    when (entry) {
                                        is LibrarySongListEntry.SectionHeader -> "alpha_header_${entry.letter}"
                                        is LibrarySongListEntry.Track -> entry.song.id
                                    }
                                },
                                contentType = { entry ->
                                    when (entry) {
                                        is LibrarySongListEntry.SectionHeader -> "alpha_header"
                                        is LibrarySongListEntry.Track -> "song_row"
                                    }
                                }
                            ) { entry ->
                                when (entry) {
                                    is LibrarySongListEntry.SectionHeader -> {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(top = 6.dp, bottom = 2.dp, start = 4.dp, end = 4.dp)
                                                .testTag("alpha_section_header_${entry.letter}"),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .clip(tokens.pillShape)
                                                    .background(tokens.primary.copy(alpha = 0.14f))
                                                    .padding(horizontal = 10.dp, vertical = 2.dp)
                                            ) {
                                                Text(
                                                    text = entry.letter,
                                                    style = MaterialTheme.typography.labelLarge,
                                                    fontWeight = FontWeight.Bold,
                                                    color = tokens.primary
                                                )
                                            }
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Box(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .height(1.dp)
                                                    .background(tokens.mutedText.copy(alpha = 0.18f))
                                            )
                                        }
                                    }

                                    is LibrarySongListEntry.Track -> {
                                        val song = entry.song
                                        SwipeableSongRow(
                                            song = song,
                                            isCurrent = playbackState.currentSong?.id == song.id,
                                            isPlaying = playbackState.isPlaying,
                                            onPlayClick = { onPlaySongs(state.songs, entry.indexInSongs, "LIBRARY") },
                                            onMoreClick = { actionSong = song },
                                            onSwipeAddToQueue = { onAddToQueue(song) },
                                            onSwipePlayNext = { onPlayNext(song) },
                                            selectionMode = state.isSelectionMode,
                                            isSelected = song.id in state.selectedSongIds,
                                            onToggleSelect = { viewModel.toggleSongSelection(song.id) },
                                            onLongClick = { viewModel.startSelectionWithSong(song.id) }
                                        )
                                    }
                                }
                            }
                        } else {
                            itemsIndexed(
                                items = state.songs,
                                key = { _, s -> s.id },
                                contentType = { _, _ -> "song_row" }
                            ) { idx, song ->
                                SwipeableSongRow(
                                    song = song,
                                    isCurrent = playbackState.currentSong?.id == song.id,
                                    isPlaying = playbackState.isPlaying,
                                    onPlayClick = { onPlaySongs(state.songs, idx, "LIBRARY") },
                                    onMoreClick = { actionSong = song },
                                    onSwipeAddToQueue = { onAddToQueue(song) },
                                    onSwipePlayNext = { onPlayNext(song) },
                                    selectionMode = state.isSelectionMode,
                                    isSelected = song.id in state.selectedSongIds,
                                    onToggleSelect = { viewModel.toggleSongSelection(song.id) },
                                    onLongClick = { viewModel.startSelectionWithSong(song.id) }
                                )
                            }
                        }
                    }
                }

                LibraryTab.ALBUMS -> {
                    items(
                        items = state.albums,
                        key = { it.name },
                        contentType = { "album_card" }
                    ) { album ->
                        ThemedCard(
                            onClick = { onOpenAlbum(album.name, album.artist) },
                            modifier = Modifier.testTag("album_card_${album.name}")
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
                                    val albumGenreNames = album.songs.flatMap { it.genres }.map { it.name }.distinct()
                                    if (albumGenreNames.isNotEmpty()) {
                                        Text(
                                            albumGenreNames.take(3).joinToString(" · "),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = tokens.primary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                IconButton(
                                    onClick = { onPlaySongs(album.songs, 0, "ALBUM:${album.name}") }
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.PlayArrow,
                                        contentDescription = "Play ${album.name}",
                                        tint = tokens.primary
                                    )
                                }
                                Icon(
                                    imageVector = Icons.Default.Album,
                                    contentDescription = "Open album details",
                                    tint = tokens.mutedText
                                )
                            }
                        }
                    }
                }

                LibraryTab.ARTISTS -> {
                    item(key = "artists_manager_bar") {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedButton(
                                onClick = onOpenArtistManager,
                                shape = tokens.pillShape,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("library_manage_artists_btn")
                            ) {
                                Icon(Icons.Default.Person, contentDescription = null)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Manage Artists & Merges")
                            }
                            if (state.canUndoArtistEdit) {
                                TextButton(
                                    onClick = { viewModel.undoLastArtistEdit() },
                                    modifier = Modifier.testTag("library_undo_artist_btn")
                                ) {
                                    Text("Undo")
                                }
                            }
                        }
                    }
                    items(
                        items = state.artists,
                        key = { it.normalizedKey.ifEmpty { it.name.lowercase() } },
                        contentType = { "artist_card" }
                    ) { artist ->
                        ThemedCard(
                            onClick = {
                                if (onOpenArtist != null) {
                                    onOpenArtist(artist.name)
                                } else {
                                    onPlaySongs(artist.songs, 0, "ARTIST:${artist.name}")
                                }
                            },
                            modifier = Modifier.testTag("artist_card_${artist.name}")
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
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(
                                            text = artist.name,
                                            style = MaterialTheme.typography.titleMedium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f, fill = false)
                                        )
                                        if (artist.isUnresolved || artist.hasAmbiguousTracks) {
                                            Text(
                                                text = "Review",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = tokens.accent
                                            )
                                        }
                                    }
                                    val collabNote = if (artist.collabCount > 0) " (${artist.collabCount} collabs)" else ""
                                    Text(
                                        "${artist.songs.size} tracks$collabNote · ${artist.albumCount} albums",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = tokens.mutedText
                                    )
                                }
                                IconButton(
                                    onClick = { onPlaySongs(artist.songs, 0, "ARTIST:${artist.name}") },
                                    modifier = Modifier.testTag("artist_play_${artist.name}")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.PlayArrow,
                                        contentDescription = "Play ${artist.name}",
                                        tint = tokens.primary
                                    )
                                }
                            }
                        }
                    }
                }

                LibraryTab.GENRES -> {
                    if (state.genreGroups.isEmpty()) {
                        item {
                            EmptyStateCard(
                                title = "No genres found",
                                subtitle = "Assign genres to tracks or add them in Genre Manager. Songs remain unclassified until you choose."
                            )
                        }
                    } else {
                        items(
                            items = state.genreGroups,
                            key = { it.genre.id },
                            contentType = { "genre_card" }
                        ) { group ->
                            val genreColor = Color(group.genre.colorHex.toInt())
                            ThemedCard(
                                onClick = { onOpenGenre(group.genre.id) },
                                containerColor = genreColor.copy(alpha = 0.12f),
                                modifier = Modifier.testTag("genre_browser_card_${group.genre.id}")
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    if (group.previewArtworks.isNotEmpty()) {
                                        ArtworkImage(
                                            artworkPath = group.previewArtworks.first(),
                                            title = group.genre.name,
                                            size = 54.dp
                                        )
                                    } else {
                                        Box(
                                            modifier = Modifier
                                                .size(54.dp)
                                                .clip(tokens.cardShape)
                                                .background(genreColor.copy(alpha = 0.25f)),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(20.dp)
                                                    .clip(CircleShape)
                                                    .background(genreColor)
                                            )
                                        }
                                    }
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(group.genre.name, style = MaterialTheme.typography.titleMedium)
                                        Text(
                                            text = "${if (group.genre.isCustom) "Custom" else GenreCategory.fromStored(group.genre.category).displayName} · ${group.songs.size} track(s)",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = tokens.mutedText
                                        )
                                    }
                                    if (group.songs.isNotEmpty()) {
                                        IconButton(
                                            onClick = {
                                                onPlaySongs(group.songs, 0, "GENRE:${group.genre.name}")
                                            }
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.PlayArrow,
                                                contentDescription = "Play ${group.genre.name}",
                                                tint = genreColor
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                LibraryTab.FOLDERS -> {
                    val activeFolderPath = state.selectedFolderFilter
                    if (activeFolderPath != null) {
                        val folderGroup = state.folders.firstOrNull { it.folderPath == activeFolderPath }
                        item(key = "folder_drilldown_header") {
                            ThemedCard(containerColor = tokens.surfaceVariant) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    IconButton(
                                        onClick = { viewModel.setFolderFilter(null) },
                                        modifier = Modifier.testTag("folder_back_btn")
                                    ) {
                                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "All folders")
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = folderGroup?.displayName ?: com.example.data.scanner.FolderPathResolver.folderDisplayName(activeFolderPath),
                                            style = MaterialTheme.typography.titleMedium
                                        )
                                        Text(
                                            text = activeFolderPath.ifBlank { "Root Storage" },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = tokens.mutedText,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    if (folderGroup != null && folderGroup.songs.isNotEmpty()) {
                                        IconButton(
                                            onClick = { onPlaySongs(folderGroup.songs, 0, "FOLDER:${folderGroup.displayName}") },
                                            modifier = Modifier.testTag("folder_drilldown_play_btn")
                                        ) {
                                            Icon(Icons.Default.PlayArrow, contentDescription = "Play folder", tint = tokens.primary)
                                        }
                                    }
                                    if (activeFolderPath.isNotBlank()) {
                                        IconButton(
                                            onClick = { viewModel.excludeFolder(activeFolderPath) },
                                            modifier = Modifier.testTag("folder_drilldown_exclude_btn")
                                        ) {
                                            Icon(Icons.Default.FolderOff, contentDescription = "Exclude folder", tint = MaterialTheme.colorScheme.error)
                                        }
                                    }
                                }
                            }
                        }
                        val folderSongs = folderGroup?.songs.orEmpty()
                        if (folderSongs.isEmpty()) {
                            item {
                                EmptyStateCard(
                                    title = "No songs in folder",
                                    subtitle = "Tap Back to return to your folders."
                                )
                            }
                        } else {
                            itemsIndexed(
                                items = folderSongs,
                                key = { _, s -> "fs_${s.id}" },
                                contentType = { _, _ -> "song_row" }
                            ) { idx, song ->
                                SwipeableSongRow(
                                    song = song,
                                    isCurrent = playbackState.currentSong?.id == song.id,
                                    isPlaying = playbackState.isPlaying,
                                    onPlayClick = { onPlaySongs(folderSongs, idx, "FOLDER:${folderGroup?.displayName.orEmpty()}") },
                                    onMoreClick = { actionSong = song },
                                    onSwipeAddToQueue = { onAddToQueue(song) },
                                    onSwipePlayNext = { onPlayNext(song) }
                                )
                            }
                        }
                    } else {
                        if (state.excludedFolderPaths.isNotEmpty()) {
                            item(key = "excluded_folders_banner") {
                                ThemedCard(containerColor = tokens.surfaceVariant) {
                                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Text(
                                            text = "Excluded Folders (${state.excludedFolderPaths.size})",
                                            style = MaterialTheme.typography.titleSmall,
                                            color = tokens.primary
                                        )
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .horizontalScroll(rememberScrollState()),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            state.excludedFolderPaths.sorted().forEach { excludedPath ->
                                                FilterChip(
                                                    selected = false,
                                                    onClick = { viewModel.includeFolder(excludedPath) },
                                                    label = { Text("Include $excludedPath") }
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        if (state.folders.isEmpty()) {
                            item {
                                EmptyStateCard(
                                    title = "No folders indexed",
                                    subtitle = "Tap Refresh to scan folders on your device."
                                )
                            }
                        } else {
                            items(
                                items = state.folders,
                                key = { it.folderPath },
                                contentType = { "folder_card" }
                            ) { folder ->
                                ThemedCard(
                                    onClick = { viewModel.setFolderFilter(folder.folderPath) },
                                    modifier = Modifier.testTag("folder_card_${folder.displayName}")
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            imageVector = Icons.Default.Folder,
                                            contentDescription = null,
                                            tint = tokens.primary,
                                            modifier = Modifier.size(34.dp)
                                        )
                                        Spacer(modifier = Modifier.width(12.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = folder.displayName,
                                                style = MaterialTheme.typography.titleMedium,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = "${folder.songs.size} tracks · ${com.example.core.FormatUtils.formatDuration(folder.totalDurationMs)}",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = tokens.mutedText
                                            )
                                            if (folder.folderPath.isNotBlank()) {
                                                Text(
                                                    text = folder.folderPath,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = tokens.mutedText,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                        IconButton(
                                            onClick = { onPlaySongs(folder.songs, 0, "FOLDER:${folder.displayName}") },
                                            modifier = Modifier.testTag("folder_play_${folder.displayName}")
                                        ) {
                                            Icon(Icons.Default.PlayArrow, contentDescription = "Play ${folder.displayName}", tint = tokens.primary)
                                        }
                                        if (folder.folderPath.isNotBlank()) {
                                            IconButton(
                                                onClick = { viewModel.excludeFolder(folder.folderPath) },
                                                modifier = Modifier.testTag("folder_exclude_${folder.displayName}")
                                            ) {
                                                Icon(Icons.Default.FolderOff, contentDescription = "Exclude ${folder.displayName}", tint = tokens.mutedText)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                LibraryTab.FORMATS -> {
                    items(
                        items = state.formats,
                        key = { it.format },
                        contentType = { "format_card" }
                    ) { group ->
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
            if (showAlphabetScroller && sectionedSongs.letterOffsets.isNotEmpty()) {
                AlphabetFastScroller(
                    availableLetters = sectionedSongs.letterOffsets.keys,
                    activeLetter = activeScrubLetter,
                    onScrubLetter = { touchedLetter ->
                        val resolvedLetter = AlphabetSectionBuilder.nearestAvailableLetter(
                            targetLetter = touchedLetter,
                            availableOffsets = sectionedSongs.letterOffsets
                        )
                        activeScrubLetter = resolvedLetter ?: touchedLetter
                        val offset = resolvedLetter?.let { sectionedSongs.letterOffsets[it] }
                        if (offset != null) {
                            coroutineScope.launch {
                                libraryListState.scrollToItem(preSongsItemCount + offset)
                            }
                        }
                    },
                    onScrubEnd = { activeScrubLetter = null },
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .padding(end = 4.dp, top = 8.dp, bottom = 96.dp)
                )
            }
        }
    }

    actionSong?.let { target ->
        val freshSong = state.songs.firstOrNull { it.id == target.id } ?: target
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
                val idx = state.songs.indexOfFirst { it.id == freshSong.id }.coerceAtLeast(0)
                onPlaySongs(state.songs.ifEmpty { listOf(freshSong) }, idx, "LIBRARY")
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
        val freshSong = state.songs.firstOrNull { it.id == target.id } ?: target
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

    if (showBulkGenresDialog) {
        AddGenresDialog(
            title = "Bulk Edit Genres",
            subtitle = "${state.selectedSongIds.size} selected song(s)",
            initialSelectedGenres = emptyList(),
            allExistingGenres = state.allGenres,
            showReplaceToggle = true,
            onCreateCustomGenre = { name, color -> viewModel.createCustomGenre(name, color) },
            onSave = { names, replace -> viewModel.applyBulkGenres(names, replace) },
            onDismiss = { showBulkGenresDialog = false }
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

    detailsSong?.let { target ->
        val freshSong = state.songs.firstOrNull { it.id == target.id } ?: target
        SongDetailsDialog(
            song = freshSong,
            onEditGenres = { genreDialogSong = freshSong },
            onEditArtistCredits = { editArtistsSong = freshSong },
            onSaveMetadata = { title, artist, albumArtist, album, year ->
                viewModel.updateSongMetadata(freshSong.id, title, artist, albumArtist, album, year)
            },
            onSetRating = { rating -> viewModel.setSongRating(freshSong.id, rating) },
            onDismiss = { detailsSong = null }
        )
    }

    editArtistsSong?.let { target ->
        val freshSong = state.songs.firstOrNull { it.id == target.id } ?: target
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

    if (showBulkPlaylistDialog) {
        var newPlName by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showBulkPlaylistDialog = false },
            title = { Text("Add ${state.selectedSongIds.size} Tracks to Playlist") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    state.manualPlaylists.forEach { pl ->
                        OutlinedButton(
                            onClick = {
                                viewModel.addSelectedSongsToPlaylist(pl.entity.id)
                                showBulkPlaylistDialog = false
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(pl.entity.name)
                        }
                    }
                    OutlinedTextField(
                        value = newPlName,
                        onValueChange = { newPlName = it },
                        placeholder = { Text("Or create new playlist...") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.createPlaylistWithSelectedSongs(newPlName)
                        showBulkPlaylistDialog = false
                    },
                    enabled = newPlName.isNotBlank()
                ) {
                    Text("Create & Add")
                }
            },
            dismissButton = {
                TextButton(onClick = { showBulkPlaylistDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showBulkTagDialog) {
        var tagInput by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showBulkTagDialog = false },
            title = { Text("Tag ${state.selectedSongIds.size} Tracks") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (state.allTags.isNotEmpty()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            state.allTags.forEach { tag ->
                                FilterChip(
                                    selected = false,
                                    onClick = {
                                        viewModel.applyTagToSelectedSongs(tag.name)
                                        showBulkTagDialog = false
                                    },
                                    label = { Text("#${tag.name}") }
                                )
                            }
                        }
                    }
                    OutlinedTextField(
                        value = tagInput,
                        onValueChange = { tagInput = it },
                        placeholder = { Text("Enter hashtag (e.g. #night)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.applyTagToSelectedSongs(tagInput)
                        showBulkTagDialog = false
                    },
                    enabled = tagInput.isNotBlank()
                ) {
                    Text("Apply Tag")
                }
            },
            dismissButton = {
                TextButton(onClick = { showBulkTagDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showBulkRemoveConfirm) {
        AlertDialog(
            onDismissRequest = { showBulkRemoveConfirm = false },
            title = { Text("Remove ${state.selectedSongIds.size} Tracks?") },
            text = {
                Text("Remove the selected tracks from Personal Music? Audio files on disk and listening history will be preserved.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.removeSelectedSongsFromLibrary()
                        showBulkRemoveConfirm = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("Remove from Library")
                }
            },
            dismissButton = {
                TextButton(onClick = { showBulkRemoveConfirm = false }) { Text("Cancel") }
            }
        )
    }

    deleteConfirmSong?.let { song ->
        AlertDialog(
            onDismissRequest = { deleteConfirmSong = null },
            title = { Text("Remove Track?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Choose whether to remove '${song.title}' only from Personal Music or permanently delete the audio file from device storage. Listening history is preserved in both cases."
                    )
                    if (onDeleteFilePermanently != null) {
                        OutlinedButton(
                            onClick = {
                                deleteConfirmSong = null
                                onDeleteFilePermanently(song)
                            },
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("delete_file_permanently_btn")
                        ) {
                            Text("Delete Audio File Permanently")
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.deleteSongFromLibrary(song.id)
                        deleteConfirmSong = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.testTag("remove_from_library_only_btn")
                ) {
                    Text("Remove from Library")
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteConfirmSong = null }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun AlphabetFastScroller(
    availableLetters: Set<String>,
    activeLetter: String?,
    onScrubLetter: (String) -> Unit,
    onScrubEnd: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalPersonalThemeTokens.current
    val letters = AlphabetIndexHelper.INDEX_LETTERS
    var barHeightPx by remember { mutableFloatStateOf(1f) }
    var lastTouchY by remember { mutableFloatStateOf(0f) }

    Box(modifier = modifier) {
        if (activeLetter != null) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .offset {
                        val bubblePx = (lastTouchY - 26.dp.toPx())
                            .coerceIn(0f, (barHeightPx - 52.dp.toPx()).coerceAtLeast(0f))
                        IntOffset(x = (-40).dp.roundToPx(), y = bubblePx.roundToInt())
                    }
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(tokens.primary),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = activeLetter,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = tokens.onPrimary
                )
            }
        }

        BoxWithConstraints(
            modifier = Modifier
                .fillMaxHeight()
                .width(26.dp)
                .clip(tokens.pillShape)
                .background(tokens.surface.copy(alpha = 0.72f))
                .padding(vertical = 4.dp)
                .onSizeChanged { barHeightPx = it.height.toFloat().coerceAtLeast(1f) }
                .pointerInput(letters, availableLetters) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val height = size.height.toFloat().coerceAtLeast(1f)
                        fun pickLetter(y: Float): String {
                            lastTouchY = y.coerceIn(0f, height)
                            val idx = ((lastTouchY / height) * letters.size)
                                .toInt()
                                .coerceIn(0, letters.lastIndex)
                            return letters[idx]
                        }
                        onScrubLetter(pickLetter(down.position.y))
                        down.consume()
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull() ?: break
                            if (!change.pressed) {
                                change.consume()
                                onScrubEnd()
                                break
                            }
                            onScrubLetter(pickLetter(change.position.y))
                            change.consume()
                        }
                    }
                }
                .testTag("library_alphabet_scroller")
        ) {
            val compactText = maxHeight < 420.dp
            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.SpaceEvenly,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                letters.forEach { letter ->
                    val isAvailable = letter in availableLetters
                    val isActive = letter == activeLetter
                    Text(
                        text = letter,
                        fontSize = if (compactText) 8.sp else 9.5.sp,
                        lineHeight = if (compactText) 9.sp else 11.sp,
                        fontWeight = if (isActive) FontWeight.ExtraBold else FontWeight.SemiBold,
                        color = when {
                            isActive -> tokens.primary
                            isAvailable -> tokens.onBackground.copy(alpha = 0.85f)
                            else -> tokens.mutedText.copy(alpha = 0.35f)
                        }
                    )
                }
            }
        }
    }
}

