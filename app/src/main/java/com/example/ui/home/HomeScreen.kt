package com.example.ui.home

import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Tag
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.FormatUtils
import com.example.data.model.GlanceStatMetric
import com.example.data.model.HomeLayoutDensity
import com.example.data.model.HomeSections
import com.example.data.model.Song
import com.example.playback.PlaybackUiState
import com.example.playback.SmartShuffleMode
import com.example.playlists.ContextualPlaylistSuggestion
import com.example.playlists.MoodPlaylistMix
import com.example.themes.ThemeFamily
import com.example.ui.components.ArtworkImage
import com.example.ui.components.ContextualSuggestionCard
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.MixTracklistPreviewSheet
import com.example.ui.components.MoodMixCard
import com.example.ui.components.PermissionAndImportCard
import com.example.ui.components.QueueGestureTipBanner
import com.example.ui.components.SmartShuffleModeChip
import com.example.ui.components.SmartShuffleModeSheet
import com.example.ui.components.SwipeableSongRow
import com.example.ui.components.ThemedCard
import com.example.ui.library.AlbumGroup
import com.example.ui.theme.LocalPersonalThemeTokens
import java.util.Calendar

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HomeScreen(
    viewModel: HomeViewModel,
    playbackState: PlaybackUiState,
    hasAudioPermission: Boolean,
    onRequestPermission: () -> Unit,
    onImportFiles: () -> Unit,
    onImportFolder: () -> Unit,
    onPlaySongs: (List<Song>, Int, String) -> Unit,
    onTogglePlayPause: () -> Unit = {},
    onOpenPlaylist: (Long) -> Unit,
    onOpenAlbum: (String, String) -> Unit = { _, _ -> },
    onOpenGenre: (Long) -> Unit = {},
    onOpenArtist: (String) -> Unit = {},
    onOpenWrapped: () -> Unit,
    onOpenThemeStudio: () -> Unit,
    onOpenSettings: () -> Unit = {},
    onOpenLibrary: () -> Unit,
    onOpenSearch: () -> Unit = onOpenLibrary,
    onOpenDiscovery: () -> Unit = {},
    onOpenJournal: () -> Unit = {},
    onOpenDuplicates: () -> Unit = {},
    onOpenSongMore: (Song) -> Unit,
    onPlayNext: (Song) -> Unit = {},
    onAddToQueue: (Song) -> Unit = {}
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val tokens = LocalPersonalThemeTokens.current
    var showCustomizeDialog by remember { mutableStateOf(false) }
    var showSmartShuffleSheet by remember { mutableStateOf(false) }
    var inspectedContextualMix by remember { mutableStateOf<ContextualPlaylistSuggestion?>(null) }
    var inspectedMoodMix by remember { mutableStateOf<MoodPlaylistMix?>(null) }

    val activeSections = remember(state.sectionOrder, state.hiddenSections) {
        val base = (state.sectionOrder + HomeSections.DEFAULT_ORDER).distinct()
        base.filter { it !in state.hiddenSections }
    }

    val isCompact = state.layoutDensity == HomeLayoutDensity.COMPACT
    val sectionGap = if (isCompact) (tokens.sectionSpacing * 0.72f).coerceAtLeast(10.dp) else tokens.sectionSpacing
    val itemGap = if (isCompact) (tokens.itemSpacing * 0.75f).coerceAtLeast(6.dp) else tokens.itemSpacing

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(tokens.background)
            .statusBarsPadding(),
        contentPadding = PaddingValues(
            start = tokens.screenPadding,
            end = tokens.screenPadding,
            top = 12.dp,
            bottom = 114.dp
        ),
        verticalArrangement = Arrangement.spacedBy(sectionGap)
    ) {
        item {
            HomeHeroHeader(
                trackCount = state.allAvailableSongs.size,
                todayMs = state.todayListenedMs,
                streakDays = state.streakDays,
                smartShuffleMode = state.smartShuffleMode,
                isCompact = isCompact,
                onShuffleAll = { viewModel.playAllShuffled() },
                onPickShuffleMode = { showSmartShuffleSheet = true },
                onOpenThemeStudio = onOpenThemeStudio,
                onOpenSettings = onOpenSettings,
                onOpenSearch = onOpenSearch,
                onOpenWrapped = onOpenWrapped
            )
        }

        // Quick Shortcuts strip
        item {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                AssistChip(
                    onClick = onOpenDiscovery,
                    label = { Text("Discovery") },
                    leadingIcon = { Icon(Icons.Default.Explore, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    modifier = Modifier.testTag("home_shortcut_discovery")
                )
                AssistChip(
                    onClick = onOpenJournal,
                    label = { Text("Journal") },
                    leadingIcon = { Icon(Icons.Default.EditNote, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    modifier = Modifier.testTag("home_shortcut_journal")
                )
                AssistChip(
                    onClick = onOpenDuplicates,
                    label = { Text("Duplicates") },
                    leadingIcon = { Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    modifier = Modifier.testTag("home_shortcut_duplicates")
                )
                AssistChip(
                    onClick = { showCustomizeDialog = true },
                    label = { Text("Customize Home") },
                    leadingIcon = { Icon(Icons.Default.Tune, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    modifier = Modifier.testTag("home_customize_button")
                )
            }
        }

        state.scanMessage?.let { msg ->
            item {
                ThemedCard(containerColor = tokens.surfaceVariant) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = msg,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = "Dismiss",
                            style = MaterialTheme.typography.labelLarge,
                            color = tokens.primary,
                            modifier = Modifier
                                .clickable { viewModel.clearScanMessage() }
                                .padding(8.dp)
                        )
                    }
                }
            }
        }

        if (state.allAvailableSongs.isEmpty() || !hasAudioPermission) {
            item {
                PermissionAndImportCard(
                    hasAudioPermission = hasAudioPermission,
                    isScanning = state.isScanning,
                    onRequestPermission = onRequestPermission,
                    onScanDevice = { viewModel.scanMediaStore() },
                    onImportFiles = onImportFiles,
                    onImportFolder = onImportFolder
                )
            }
        }

        if (state.allAvailableSongs.isNotEmpty() && !state.hasSeenQueueGestureHint) {
            item(key = "home_queue_gesture_tip") {
                QueueGestureTipBanner(
                    visible = true,
                    onDismiss = { viewModel.dismissQueueGestureHint() }
                )
            }
        }

        if (state.allAvailableSongs.isEmpty()) {
            item {
                EmptyStateCard(
                    title = "Your offline library is empty",
                    subtitle = "Scan your device music or pick local audio files to start listening and tracking stats.",
                    actionLabel = if (hasAudioPermission) "Scan Music Now" else "Browse Library",
                    onAction = {
                        if (hasAudioPermission) viewModel.scanMediaStore() else onOpenLibrary()
                    }
                )
            }
        }

        activeSections.forEach { sectionId ->
            when (sectionId) {
                HomeSections.CONTINUE_LISTENING -> {
                    val activeSong = playbackState.currentSong
                    val displaySong = activeSong ?: state.resumeSong ?: state.continueListeningSong
                    if (displaySong != null) {
                        item(key = "section_continue") {
                            val snap = state.resumeSnapshot
                            val resumePosMs = if (activeSong != null) null else snap?.positionMs
                            val durMs = displaySong.durationMs.coerceAtLeast(1L)
                            val resumeFraction = resumePosMs?.let { (it.toFloat() / durMs).coerceIn(0f, 1f) }
                            val queueLabel = when {
                                activeSong != null -> "${playbackState.playbackSource} · Track ${playbackState.currentIndex + 1} of ${playbackState.queue.size.coerceAtLeast(1)}"
                                snap != null -> "Saved Queue (${snap.songIds.size} tracks) · ${FormatUtils.formatDuration(snap.positionMs)} / ${FormatUtils.formatDuration(displaySong.durationMs)}"
                                else -> "Last played track"
                            }

                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    text = "Continue Listening",
                                    style = MaterialTheme.typography.titleLarge,
                                    color = tokens.onBackground
                                )
                                ThemedCard(
                                    containerColor = tokens.surfaceVariant,
                                    modifier = Modifier.testTag("home_continue_card"),
                                    onClick = {
                                        when {
                                            activeSong != null -> onTogglePlayPause()
                                            snap != null && snap.songIds.isNotEmpty() -> viewModel.resumeSavedQueue(snap)
                                            else -> onPlaySongs(listOf(displaySong), 0, "HOME_CONTINUE")
                                        }
                                    }
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        ArtworkImage(
                                            artworkPath = displaySong.artworkPath,
                                            title = displaySong.title,
                                            size = if (isCompact) 52.dp else 62.dp,
                                            spinWhenPlaying = activeSong != null,
                                            isPlaying = activeSong != null && playbackState.isPlaying
                                        )
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = displaySong.title,
                                                style = MaterialTheme.typography.titleMedium,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = "${displaySong.artist} · ${displaySong.album}",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = tokens.mutedText,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = queueLabel,
                                                style = tokens.metadataTextStyle,
                                                color = tokens.primary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            if (resumeFraction != null && resumePosMs > 0L) {
                                                Spacer(modifier = Modifier.height(6.dp))
                                                LinearProgressIndicator(
                                                    progress = { resumeFraction },
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .height(4.dp)
                                                        .clip(tokens.pillShape),
                                                    color = tokens.primary,
                                                    trackColor = tokens.surface
                                                )
                                            }
                                        }
                                        Button(
                                            onClick = {
                                                when {
                                                    activeSong != null -> onTogglePlayPause()
                                                    snap != null && snap.songIds.isNotEmpty() -> viewModel.resumeSavedQueue(snap)
                                                    else -> onPlaySongs(listOf(displaySong), 0, "HOME_CONTINUE")
                                                }
                                            },
                                            shape = tokens.pillShape,
                                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                            modifier = Modifier.heightIn(min = 48.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.PlayArrow,
                                                contentDescription = "Resume playback",
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text(if (activeSong != null && playbackState.isPlaying) "Pause" else "Resume")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                HomeSections.CONTEXTUAL_SUGGESTIONS -> {
                    if (state.contextualSuggestions.isNotEmpty()) {
                        item(key = "section_contextual_suggestions") {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    text = "For Right Now",
                                    style = MaterialTheme.typography.titleLarge,
                                    color = tokens.onBackground
                                )
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    items(
                                        items = state.contextualSuggestions,
                                        key = { it.id },
                                        contentType = { "contextual_card" }
                                    ) { suggestion ->
                                        ContextualSuggestionCard(
                                            suggestion = suggestion,
                                            onPlay = {
                                                onPlaySongs(suggestion.songs, 0, "CONTEXT:${suggestion.title}")
                                            },
                                            onShuffle = {
                                                viewModel.playMixShuffled(suggestion.songs, "CONTEXT:${suggestion.title}")
                                            },
                                            onInspect = { inspectedContextualMix = suggestion }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                HomeSections.MOOD_MIXES -> {
                    if (state.moodMixes.isNotEmpty()) {
                        item(key = "section_mood_mixes") {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    text = "Mood Mixes",
                                    style = MaterialTheme.typography.titleLarge,
                                    color = tokens.onBackground
                                )
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    items(
                                        items = state.moodMixes,
                                        key = { it.id },
                                        contentType = { "mood_card" }
                                    ) { mix ->
                                        MoodMixCard(
                                            mix = mix,
                                            onPlay = {
                                                onPlaySongs(mix.songs, 0, "MOOD:${mix.moodName}")
                                            },
                                            onShuffle = {
                                                viewModel.playMixShuffled(mix.songs, "MOOD:${mix.moodName}")
                                            },
                                            onInspect = { inspectedMoodMix = mix }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                HomeSections.MOST_LISTENED_PLAYLISTS -> {
                    if (state.mostListenedPlaylists.isNotEmpty()) {
                        item(key = "section_most_listened_playlists") {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    text = "Most-Listened Playlists",
                                    style = MaterialTheme.typography.titleLarge,
                                    color = tokens.onBackground
                                )
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    items(
                                        items = state.mostListenedPlaylists,
                                        key = { "top_pl_${it.playlist.id}" },
                                        contentType = { "top_playlist_card" }
                                    ) { stat ->
                                        ThemedCard(
                                            modifier = Modifier
                                                .width(if (isCompact) 168.dp else 190.dp)
                                                .testTag("home_top_playlist_${stat.playlist.id}"),
                                            containerColor = tokens.surfaceVariant,
                                            onClick = { onOpenPlaylist(stat.playlist.id) }
                                        ) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.Top
                                            ) {
                                                ArtworkImage(
                                                    artworkPath = stat.playlist.previewArtworkPath,
                                                    title = stat.playlist.name,
                                                    size = if (isCompact) 48.dp else 56.dp
                                                )
                                                IconButton(
                                                    onClick = { viewModel.playPlaylistFromHome(stat.playlist) },
                                                    modifier = Modifier.size(48.dp)
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Default.PlayArrow,
                                                        contentDescription = "Play ${stat.playlist.name}",
                                                        tint = tokens.primary
                                                    )
                                                }
                                            }
                                            Spacer(modifier = Modifier.height(6.dp))
                                            Text(
                                                text = stat.playlist.name,
                                                style = MaterialTheme.typography.titleMedium,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = "${FormatUtils.formatListeningTime(stat.totalListenedMs)} · ${stat.qualifiedPlays} plays",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = tokens.primary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = "${stat.playlist.songCount} tracks",
                                                style = tokens.metadataTextStyle,
                                                color = tokens.mutedText
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                HomeSections.RECENTLY_PLAYED -> {
                    if (state.recentlyPlayedSongs.isNotEmpty()) {
                        item(key = "section_recently_played") {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                HorizontalSongCarousel(
                                    title = "Recently Played",
                                    songs = state.recentlyPlayedSongs,
                                    source = "HOME_RECENTLY_PLAYED",
                                    isCompact = isCompact,
                                    onPlaySongs = onPlaySongs,
                                    onOpenSongMore = onOpenSongMore
                                )
                                if (state.recentAlbums.isNotEmpty()) {
                                    AlbumCarouselRow(
                                        subtitle = "Recent Albums",
                                        albums = state.recentAlbums,
                                        onOpenAlbum = onOpenAlbum
                                    )
                                }
                            }
                        }
                    }
                }

                HomeSections.FAVORITES -> {
                    if (state.favoriteSongs.isNotEmpty()) {
                        item(key = "section_favorites") {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                HorizontalSongCarousel(
                                    title = "Favourite Music",
                                    songs = state.favoriteSongs,
                                    source = "HOME_FAVORITES",
                                    showRatingBadge = true,
                                    isCompact = isCompact,
                                    onPlaySongs = onPlaySongs,
                                    onOpenSongMore = onOpenSongMore
                                )
                                if (state.favoriteAlbums.isNotEmpty()) {
                                    AlbumCarouselRow(
                                        subtitle = "Favourite Albums",
                                        albums = state.favoriteAlbums,
                                        onOpenAlbum = onOpenAlbum
                                    )
                                }
                            }
                        }
                    }
                }

                HomeSections.RECENTLY_ADDED -> {
                    if (state.recentSongs.isNotEmpty()) {
                        item(key = "section_recent_header") {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = when (tokens.config.family) {
                                            ThemeFamily.EXPERIMENTAL -> "RECENT // TRACKS"
                                            ThemeFamily.RETRO -> "SIDE A · RECENT"
                                            else -> "Recently Added"
                                        },
                                        style = MaterialTheme.typography.titleLarge,
                                        color = tokens.onBackground
                                    )
                                    Text(
                                        text = "See all",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = tokens.primary,
                                        modifier = Modifier
                                            .clickable(onClick = onOpenLibrary)
                                            .padding(8.dp)
                                    )
                                }
                                if (state.recentlyAddedAlbums.isNotEmpty()) {
                                    AlbumCarouselRow(
                                        subtitle = "Recently Added Albums",
                                        albums = state.recentlyAddedAlbums,
                                        onOpenAlbum = onOpenAlbum
                                    )
                                }
                            }
                        }
                        itemsIndexed(
                            items = state.recentSongs.take(if (isCompact) 4 else 6),
                            key = { _, it -> "recent_${it.id}" },
                            contentType = { _, _ -> "song_row" }
                        ) { idx, song ->
                            SwipeableSongRow(
                                song = song,
                                isCurrent = playbackState.currentSong?.id == song.id,
                                isPlaying = playbackState.isPlaying,
                                onPlayClick = { onPlaySongs(state.recentSongs, idx, "HOME_RECENT") },
                                onMoreClick = { onOpenSongMore(song) },
                                onSwipeAddToQueue = { onAddToQueue(song) },
                                onSwipePlayNext = { onPlayNext(song) }
                            )
                        }
                    }
                }

                HomeSections.MY_PLAYLISTS -> {
                    if (state.myPlaylists.isNotEmpty()) {
                        item(key = "section_playlists") {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    text = "Your Playlists",
                                    style = MaterialTheme.typography.titleLarge,
                                    color = tokens.onBackground
                                )
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    items(
                                        items = state.myPlaylists,
                                        key = { "pl_${it.id}" },
                                        contentType = { "playlist_card" }
                                    ) { pl ->
                                        ThemedCard(
                                            modifier = Modifier.width(if (isCompact) 152.dp else 168.dp),
                                            onClick = { onOpenPlaylist(pl.id) }
                                        ) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.Top
                                            ) {
                                                ArtworkImage(
                                                    artworkPath = pl.previewArtworkPath,
                                                    title = pl.name,
                                                    size = if (isCompact) 48.dp else 56.dp
                                                )
                                                IconButton(
                                                    onClick = { viewModel.playPlaylistFromHome(pl) },
                                                    modifier = Modifier.size(48.dp)
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Default.PlayArrow,
                                                        contentDescription = "Play ${pl.name}",
                                                        tint = tokens.primary
                                                    )
                                                }
                                            }
                                            Spacer(modifier = Modifier.height(6.dp))
                                            Text(
                                                text = pl.name,
                                                style = MaterialTheme.typography.titleMedium,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = buildString {
                                                    append("${pl.songCount} tracks")
                                                    if (pl.isSmart) append(" · Smart")
                                                },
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

                HomeSections.GLANCE_STATS -> {
                    if (state.visibleGlanceMetrics.isNotEmpty()) {
                        item(key = "section_glance_stats") {
                            GlanceStatsSection(
                                state = state,
                                onOpenArtist = onOpenArtist
                            )
                        }
                    }
                }

                HomeSections.GENRE_SHORTCUTS -> {
                    if (state.topGenres.isNotEmpty()) {
                        item(key = "section_genre_shortcuts") {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    text = "Genre Shortcuts",
                                    style = MaterialTheme.typography.titleLarge,
                                    color = tokens.onBackground
                                )
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    items(
                                        items = state.topGenres,
                                        key = { "genre_${it.first.id}" },
                                        contentType = { "genre_shortcut" }
                                    ) { (genre, trackCount) ->
                                        val tintColor = Color(genre.colorHex.toInt())
                                        ThemedCard(
                                            containerColor = tintColor.copy(alpha = 0.14f),
                                            modifier = Modifier
                                                .width(140.dp)
                                                .testTag("home_genre_shortcut_${genre.id}"),
                                            onClick = { onOpenGenre(genre.id) }
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Default.Category,
                                                    contentDescription = null,
                                                    tint = tintColor,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                                Text(
                                                    text = genre.name,
                                                    style = MaterialTheme.typography.titleSmall,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                            Spacer(modifier = Modifier.height(4.dp))
                                            Text(
                                                text = "$trackCount tracks",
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

                HomeSections.REDISCOVER -> {
                    if (state.rediscoverSongs.isNotEmpty() || state.allAvailableSongs.isNotEmpty()) {
                        item(key = "section_rediscover") {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                if (state.rediscoverSongs.isNotEmpty()) {
                                    HorizontalSongCarousel(
                                        title = "Rediscover & Archive",
                                        subtitle = "Unheard lately — bring them back into rotation",
                                        songs = state.rediscoverSongs,
                                        source = "HOME_REDISCOVER",
                                        isCompact = isCompact,
                                        onPlaySongs = onPlaySongs,
                                        onOpenSongMore = onOpenSongMore,
                                        headerAction = {
                                            Text(
                                                text = "Explore",
                                                style = MaterialTheme.typography.labelLarge,
                                                color = tokens.primary,
                                                modifier = Modifier
                                                    .clickable(onClick = onOpenDiscovery)
                                                    .padding(6.dp)
                                            )
                                        }
                                    )
                                }
                                ThemedCard(
                                    containerColor = tokens.surfaceVariant,
                                    onClick = onOpenWrapped
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.AutoAwesome,
                                                contentDescription = null,
                                                tint = tokens.primary
                                            )
                                            Column {
                                                Text("Personal Music Wrapped", style = MaterialTheme.typography.titleSmall)
                                                Text(
                                                    "Explore monthly & yearly listening stories and top eras.",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = tokens.mutedText
                                                )
                                            }
                                        }
                                        Text(
                                            text = "Open",
                                            style = MaterialTheme.typography.labelLarge,
                                            color = tokens.primary
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                HomeSections.RECENT_JOURNAL -> {
                    if (state.recentJournalEntries.isNotEmpty()) {
                        item(key = "section_journal") {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Recent Journal Entries",
                                        style = MaterialTheme.typography.titleLarge,
                                        color = tokens.onBackground
                                    )
                                    Text(
                                        text = "Open Journal",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = tokens.primary,
                                        modifier = Modifier
                                            .clickable(onClick = onOpenJournal)
                                            .padding(6.dp)
                                    )
                                }
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    items(
                                        items = state.recentJournalEntries,
                                        key = { "j_${it.id}" },
                                        contentType = { "journal_card" }
                                    ) { entry ->
                                        ThemedCard(
                                            modifier = Modifier.width(220.dp),
                                            onClick = onOpenJournal
                                        ) {
                                            Text(
                                                text = entry.title.ifBlank { entry.songTitleSnapshot ?: "Journal Note" },
                                                style = MaterialTheme.typography.titleSmall,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            entry.mood?.let {
                                                Text(
                                                    text = it,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = tokens.primary
                                                )
                                            }
                                            Spacer(modifier = Modifier.height(4.dp))
                                            Text(
                                                text = entry.content,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = tokens.mutedText,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                HomeSections.HASHTAG_MIXES -> {
                    if (state.tags.isNotEmpty() || state.smartPlaylists.isNotEmpty()) {
                        item(key = "section_tags") {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text(
                                    text = when (tokens.config.family) {
                                        ThemeFamily.EXPERIMENTAL -> "TAG // MIXES"
                                        ThemeFamily.RETRO -> "MIX TAPES & #TAGS"
                                        else -> "Quick Hashtag Mixes"
                                    },
                                    style = MaterialTheme.typography.titleLarge,
                                    color = tokens.onBackground
                                )
                                if (state.tags.isNotEmpty()) {
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        state.tags.forEach { tag ->
                                            Surface(
                                                shape = tokens.pillShape,
                                                color = Color(tag.colorHex.toInt()).copy(alpha = 0.2f),
                                                modifier = Modifier.clickable { viewModel.playTagMix(tag.name) }
                                            ) {
                                                Row(
                                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Default.Tag,
                                                        contentDescription = null,
                                                        tint = tokens.primary,
                                                        modifier = Modifier.size(15.dp)
                                                    )
                                                    Spacer(modifier = Modifier.width(4.dp))
                                                    Text(
                                                        text = tag.name,
                                                        style = MaterialTheme.typography.labelLarge,
                                                        color = tokens.onSurface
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
            }
        }

        if (state.recentSessions.isNotEmpty()) {
            item {
                Text(
                    text = "Recent Listening Log",
                    style = MaterialTheme.typography.titleLarge,
                    color = tokens.onBackground
                )
            }
            items(
                items = state.recentSessions.take(if (isCompact) 4 else 6),
                key = { "sess_${it.id}" },
                contentType = { "session_row" }
            ) { session ->
                ThemedCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = session.songTitleSnapshot,
                                style = MaterialTheme.typography.titleSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${session.artistSnapshot} · ${session.completionStatus}",
                                style = MaterialTheme.typography.bodySmall,
                                color = tokens.mutedText,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = FormatUtils.formatListeningTime(session.actualListenedMs),
                            style = MaterialTheme.typography.labelLarge,
                            color = tokens.primary
                        )
                    }
                }
            }
        }
    }

    if (showCustomizeDialog) {
        CustomizeHomeDashboardDialog(
            initialOrder = (state.sectionOrder + HomeSections.DEFAULT_ORDER).distinct(),
            initialHidden = state.hiddenSections,
            initialDensity = state.layoutDensity,
            initialPlaylistCount = state.playlistCardCount,
            initialGlanceMetrics = state.visibleGlanceMetrics,
            onSave = { newOrder, newHidden, newDensity, newCount, newMetrics ->
                viewModel.updateHomeDashboard(newOrder, newHidden, newDensity, newCount, newMetrics)
                showCustomizeDialog = false
            },
            onDismiss = { showCustomizeDialog = false }
        )
    }

    if (showSmartShuffleSheet) {
        SmartShuffleModeSheet(
            currentMode = state.smartShuffleMode,
            onSelectMode = { mode -> viewModel.setSmartShuffleMode(mode) },
            onDismiss = { showSmartShuffleSheet = false }
        )
    }

    inspectedContextualMix?.let { suggestion ->
        MixTracklistPreviewSheet(
            title = suggestion.title,
            subtitle = "${suggestion.windowLabel} · ${suggestion.songs.size} tracks",
            reason = suggestion.reason,
            songs = suggestion.songs,
            onPlayAll = { onPlaySongs(suggestion.songs, 0, "CONTEXT:${suggestion.title}") },
            onShuffleAll = { viewModel.playMixShuffled(suggestion.songs, "CONTEXT:${suggestion.title}") },
            onPlayTrackAt = { idx -> onPlaySongs(suggestion.songs, idx, "CONTEXT:${suggestion.title}") },
            onSaveAsPlaylist = {
                viewModel.saveMixAsPlaylist(
                    name = suggestion.title,
                    description = suggestion.reason,
                    songs = suggestion.songs
                )
            },
            onDismiss = { inspectedContextualMix = null }
        )
    }

    inspectedMoodMix?.let { mix ->
        MixTracklistPreviewSheet(
            title = mix.moodName,
            subtitle = "${mix.songs.size} tracks · ${mix.matchedByDescription}",
            reason = mix.tagline,
            songs = mix.songs,
            onPlayAll = { onPlaySongs(mix.songs, 0, "MOOD:${mix.moodName}") },
            onShuffleAll = { viewModel.playMixShuffled(mix.songs, "MOOD:${mix.moodName}") },
            onPlayTrackAt = { idx -> onPlaySongs(mix.songs, idx, "MOOD:${mix.moodName}") },
            onSaveAsPlaylist = {
                viewModel.saveMixAsPlaylist(
                    name = mix.moodName,
                    description = mix.tagline,
                    songs = mix.songs
                )
            },
            onDismiss = { inspectedMoodMix = null }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GlanceStatsSection(
    state: HomeUiState,
    onOpenArtist: (String) -> Unit
) {
    val tokens = LocalPersonalThemeTokens.current
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = "Listening at a Glance",
            style = MaterialTheme.typography.titleLarge,
            color = tokens.onBackground
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            if (GlanceStatMetric.TIME_TODAY.name in state.visibleGlanceMetrics) {
                GlanceStatTile(
                    label = GlanceStatMetric.TIME_TODAY.label,
                    value = FormatUtils.formatListeningTime(state.todayListenedMs)
                )
            }
            if (GlanceStatMetric.TIME_WEEK.name in state.visibleGlanceMetrics) {
                GlanceStatTile(
                    label = GlanceStatMetric.TIME_WEEK.label,
                    value = FormatUtils.formatListeningTime(state.weekListenedMs)
                )
            }
            if (GlanceStatMetric.SONGS_TODAY.name in state.visibleGlanceMetrics) {
                GlanceStatTile(
                    label = GlanceStatMetric.SONGS_TODAY.label,
                    value = "${state.songsTodayCount}"
                )
            }
            if (GlanceStatMetric.CURRENT_STREAK.name in state.visibleGlanceMetrics) {
                GlanceStatTile(
                    label = GlanceStatMetric.CURRENT_STREAK.label,
                    value = "${state.streakDays}d"
                )
            }
            if (GlanceStatMetric.UNIQUE_SONGS_MONTH.name in state.visibleGlanceMetrics) {
                GlanceStatTile(
                    label = GlanceStatMetric.UNIQUE_SONGS_MONTH.label,
                    value = "${state.uniqueSongsMonthCount}"
                )
            }
            if (GlanceStatMetric.TOP_ARTIST_WEEK.name in state.visibleGlanceMetrics && !state.topArtistWeek.isNullOrBlank()) {
                GlanceStatTile(
                    label = GlanceStatMetric.TOP_ARTIST_WEEK.label,
                    value = state.topArtistWeek,
                    onClick = { onOpenArtist(state.topArtistWeek) }
                )
            }
            if (GlanceStatMetric.TOP_GENRE_MONTH.name in state.visibleGlanceMetrics && !state.topGenreMonth.isNullOrBlank()) {
                GlanceStatTile(
                    label = GlanceStatMetric.TOP_GENRE_MONTH.label,
                    value = state.topGenreMonth
                )
            }
        }
    }
}

@Composable
private fun GlanceStatTile(
    label: String,
    value: String,
    onClick: (() -> Unit)? = null
) {
    val tokens = LocalPersonalThemeTokens.current
    Surface(
        shape = tokens.cardShape,
        color = tokens.surfaceVariant,
        modifier = if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = tokens.mutedText)
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium,
                color = tokens.primary,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun AlbumCarouselRow(
    subtitle: String,
    albums: List<AlbumGroup>,
    onOpenAlbum: (String, String) -> Unit
) {
    val tokens = LocalPersonalThemeTokens.current
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = subtitle,
            style = MaterialTheme.typography.labelLarge,
            color = tokens.mutedText
        )
        LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            items(
                items = albums,
                key = { "${subtitle}_${it.name}" },
                contentType = { "album_mini_card" }
            ) { album ->
                ThemedCard(
                    modifier = Modifier.width(142.dp),
                    onClick = { onOpenAlbum(album.name, album.artist) }
                ) {
                    ArtworkImage(
                        artworkPath = album.artworkPath,
                        title = album.name,
                        size = 64.dp
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = album.name,
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = album.artist,
                        style = MaterialTheme.typography.bodySmall,
                        color = tokens.mutedText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun HorizontalSongCarousel(
    title: String,
    subtitle: String? = null,
    songs: List<Song>,
    source: String,
    showRatingBadge: Boolean = false,
    isCompact: Boolean = false,
    onPlaySongs: (List<Song>, Int, String) -> Unit,
    onOpenSongMore: (Song) -> Unit,
    headerAction: (@Composable () -> Unit)? = null
) {
    val tokens = LocalPersonalThemeTokens.current
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(text = title, style = MaterialTheme.typography.titleLarge, color = tokens.onBackground)
                if (!subtitle.isNullOrBlank()) {
                    Text(text = subtitle, style = MaterialTheme.typography.bodySmall, color = tokens.mutedText)
                }
            }
            headerAction?.invoke()
        }
        LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            itemsIndexed(
                items = songs,
                key = { _, it -> "${source}_${it.id}" },
                contentType = { _, _ -> "carousel_song" }
            ) { index, song ->
                ThemedCard(
                    modifier = Modifier.width(if (isCompact) 142.dp else 156.dp),
                    onClick = { onPlaySongs(songs, index, source) }
                ) {
                    ArtworkImage(
                        artworkPath = song.artworkPath,
                        title = song.title,
                        size = if (isCompact) 64.dp else 76.dp
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = song.title,
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = song.artist,
                        style = MaterialTheme.typography.bodySmall,
                        color = tokens.mutedText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (showRatingBadge && (song.isFavorite || song.rating > 0)) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            if (song.isFavorite) {
                                Icon(
                                    imageVector = Icons.Default.Favorite,
                                    contentDescription = "Favorite",
                                    tint = tokens.accent,
                                    modifier = Modifier.size(13.dp)
                                )
                            }
                            if (song.rating > 0) {
                                Icon(
                                    imageVector = Icons.Default.Star,
                                    contentDescription = null,
                                    tint = tokens.primary,
                                    modifier = Modifier.size(13.dp)
                                )
                                Text(
                                    text = "${song.rating}/10",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = tokens.primary
                                )
                            }
                        }
                    }
                    TextButton(
                        onClick = { onOpenSongMore(song) },
                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp),
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Text("Options", style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CustomizeHomeDashboardDialog(
    initialOrder: List<String>,
    initialHidden: Set<String>,
    initialDensity: HomeLayoutDensity,
    initialPlaylistCount: Int,
    initialGlanceMetrics: Set<String>,
    onSave: (
        List<String>,
        Set<String>,
        HomeLayoutDensity,
        Int,
        Set<String>
    ) -> Unit,
    onDismiss: () -> Unit
) {
    val order = remember(initialOrder) { mutableStateListOf(*initialOrder.toTypedArray()) }
    var hidden by remember(initialHidden) { mutableStateOf(initialHidden) }
    var density by remember(initialDensity) { mutableStateOf(initialDensity) }
    var playlistCount by remember(initialPlaylistCount) { mutableIntStateOf(initialPlaylistCount) }
    var glanceMetrics by remember(initialGlanceMetrics) { mutableStateOf(initialGlanceMetrics) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Customize Home Dashboard") },
        text = {
            LazyColumn(
                modifier = Modifier.height(420.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                item {
                    Text("Quick Layout Presets", style = MaterialTheme.typography.labelLarge)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        FilterChip(
                            selected = false,
                            onClick = {
                                order.clear(); order.addAll(HomeSections.DEFAULT_ORDER)
                                hidden = emptySet()
                                density = HomeLayoutDensity.SPACIOUS
                                playlistCount = 8
                                glanceMetrics = GlanceStatMetric.DEFAULT_NAMES
                            },
                            label = { Text("Balanced") }
                        )
                        FilterChip(
                            selected = false,
                            onClick = {
                                order.clear(); order.addAll(HomeSections.DEFAULT_ORDER)
                                hidden = setOf(
                                    HomeSections.RECENT_JOURNAL,
                                    HomeSections.REDISCOVER,
                                    HomeSections.GENRE_SHORTCUTS,
                                    HomeSections.HASHTAG_MIXES
                                )
                                density = HomeLayoutDensity.COMPACT
                                playlistCount = 4
                            },
                            label = { Text("Minimalist") }
                        )
                        FilterChip(
                            selected = false,
                            onClick = {
                                order.clear()
                                order.addAll(
                                    listOf(
                                        HomeSections.CONTINUE_LISTENING,
                                        HomeSections.GLANCE_STATS,
                                        HomeSections.MOST_LISTENED_PLAYLISTS,
                                        HomeSections.GENRE_SHORTCUTS,
                                        HomeSections.RECENTLY_PLAYED,
                                        HomeSections.FAVORITES,
                                        HomeSections.MY_PLAYLISTS,
                                        HomeSections.RECENTLY_ADDED,
                                        HomeSections.REDISCOVER,
                                        HomeSections.RECENT_JOURNAL,
                                        HomeSections.HASHTAG_MIXES
                                    )
                                )
                                hidden = emptySet()
                                glanceMetrics = GlanceStatMetric.entries.map { it.name }.toSet()
                            },
                            label = { Text("Analytics Focus") }
                        )
                        FilterChip(
                            selected = false,
                            onClick = {
                                order.clear()
                                order.addAll(
                                    listOf(
                                        HomeSections.CONTINUE_LISTENING,
                                        HomeSections.MOST_LISTENED_PLAYLISTS,
                                        HomeSections.MY_PLAYLISTS,
                                        HomeSections.FAVORITES,
                                        HomeSections.HASHTAG_MIXES,
                                        HomeSections.RECENTLY_PLAYED,
                                        HomeSections.RECENTLY_ADDED,
                                        HomeSections.GLANCE_STATS,
                                        HomeSections.GENRE_SHORTCUTS,
                                        HomeSections.REDISCOVER,
                                        HomeSections.RECENT_JOURNAL
                                    )
                                )
                                hidden = emptySet()
                                playlistCount = 12
                            },
                            label = { Text("Playlists First") }
                        )
                    }
                }

                item {
                    HorizontalDivider()
                    Text("Layout Density", style = MaterialTheme.typography.labelLarge)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        HomeLayoutDensity.entries.forEach { d ->
                            FilterChip(
                                selected = density == d,
                                onClick = { density = d },
                                label = { Text(d.label) }
                            )
                        }
                    }
                }

                item {
                    Text("Playlist Cards Shown: $playlistCount", style = MaterialTheme.typography.labelLarge)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(4, 8, 12, 16).forEach { count ->
                            FilterChip(
                                selected = playlistCount == count,
                                onClick = { playlistCount = count },
                                label = { Text("$count") }
                            )
                        }
                    }
                }

                item {
                    HorizontalDivider()
                    Text("Glance Stat Cards", style = MaterialTheme.typography.labelLarge)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        GlanceStatMetric.entries.forEach { metric ->
                            val selected = metric.name in glanceMetrics
                            FilterChip(
                                selected = selected,
                                onClick = {
                                    glanceMetrics = if (selected) glanceMetrics - metric.name else glanceMetrics + metric.name
                                },
                                label = { Text(metric.label) }
                            )
                        }
                    }
                    HorizontalDivider(modifier = Modifier.padding(top = 6.dp))
                    Text("Sections Order & Visibility", style = MaterialTheme.typography.labelLarge)
                }

                items(order.indices.toList(), key = { order[it] }) { idx ->
                    val sectionId = order[idx]
                    val visible = sectionId !in hidden
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            checked = visible,
                            onCheckedChange = { checked ->
                                hidden = if (checked) hidden - sectionId else hidden + sectionId
                            }
                        )
                        Text(
                            text = HomeSections.labelFor(sectionId),
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(
                            onClick = {
                                if (idx > 0) {
                                    val moved = order.removeAt(idx)
                                    order.add(idx - 1, moved)
                                }
                            },
                            enabled = idx > 0
                        ) {
                            Icon(Icons.Default.ArrowUpward, contentDescription = "Move Up")
                        }
                        IconButton(
                            onClick = {
                                if (idx < order.lastIndex) {
                                    val moved = order.removeAt(idx)
                                    order.add(idx + 1, moved)
                                }
                            },
                            enabled = idx < order.lastIndex
                        ) {
                            Icon(Icons.Default.ArrowDownward, contentDescription = "Move Down")
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(order.toList(), hidden, density, playlistCount, glanceMetrics)
                }
            ) {
                Text("Save Layout")
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(
                    onClick = {
                        order.clear()
                        order.addAll(HomeSections.DEFAULT_ORDER)
                        hidden = emptySet()
                        density = HomeLayoutDensity.SPACIOUS
                        playlistCount = 8
                        glanceMetrics = GlanceStatMetric.DEFAULT_NAMES
                    }
                ) {
                    Text("Restore Default")
                }
                TextButton(onClick = onDismiss) { Text("Cancel") }
            }
        }
    )
}

@Composable
private fun HomeHeroHeader(
    trackCount: Int,
    todayMs: Long,
    streakDays: Int,
    smartShuffleMode: SmartShuffleMode,
    isCompact: Boolean,
    onShuffleAll: () -> Unit,
    onPickShuffleMode: () -> Unit,
    onOpenThemeStudio: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenSearch: () -> Unit,
    onOpenWrapped: () -> Unit
) {
    val tokens = LocalPersonalThemeTokens.current
    val greeting = remember {
        val hr = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        when {
            hr < 12 -> "Good morning"
            hr < 17 -> "Good afternoon"
            hr < 22 -> "Good evening"
            else -> "Late night session"
        }
    }
    val heroBrush = remember(
        tokens.config.family,
        tokens.primary,
        tokens.secondary,
        tokens.accent,
        tokens.surface,
        tokens.surfaceVariant
    ) {
        when (tokens.config.family) {
            ThemeFamily.PLAYFUL -> Brush.linearGradient(
                listOf(tokens.primary.copy(alpha = 0.24f), tokens.secondary.copy(alpha = 0.24f))
            )
            ThemeFamily.EXPERIMENTAL -> Brush.linearGradient(
                listOf(tokens.primary.copy(alpha = 0.22f), tokens.accent.copy(alpha = 0.20f))
            )
            ThemeFamily.RETRO -> Brush.verticalGradient(
                listOf(tokens.surfaceVariant, tokens.surface)
            )
            ThemeFamily.MINIMAL -> Brush.verticalGradient(
                listOf(tokens.surface, tokens.surfaceVariant.copy(alpha = 0.6f))
            )
        }
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = tokens.cardShape,
        color = Color.Transparent,
        border = if (tokens.cardBorderWidth > 0.dp) {
            androidx.compose.foundation.BorderStroke(tokens.cardBorderWidth, tokens.cardBorderColor)
        } else null
    ) {
        Box(
            modifier = Modifier
                .background(heroBrush)
                .padding(if (isCompact) 12.dp else tokens.cardPadding)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(if (isCompact) 8.dp else 12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = when (tokens.config.family) {
                                ThemeFamily.EXPERIMENTAL -> "PERSONAL // MUSIC"
                                ThemeFamily.RETRO -> "PORTABLE AUDIO DECK"
                                ThemeFamily.PLAYFUL -> greeting
                                ThemeFamily.MINIMAL -> greeting
                            },
                            style = MaterialTheme.typography.headlineMedium,
                            color = tokens.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${tokens.config.name} · $trackCount local tracks",
                            style = MaterialTheme.typography.bodySmall,
                            color = tokens.mutedText
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        IconButton(
                            onClick = onOpenSearch,
                            modifier = Modifier
                                .clip(tokens.pillShape)
                                .background(tokens.surface.copy(alpha = 0.7f))
                                .testTag("home_search_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Search,
                                contentDescription = "Search library",
                                tint = tokens.onSurface
                            )
                        }
                        IconButton(
                            onClick = onOpenThemeStudio,
                            modifier = Modifier
                                .clip(tokens.pillShape)
                                .background(tokens.surface.copy(alpha = 0.7f))
                                .testTag("home_theme_studio_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Palette,
                                contentDescription = "Open Theme Studio",
                                tint = tokens.primary
                            )
                        }
                        IconButton(
                            onClick = onOpenSettings,
                            modifier = Modifier
                                .clip(tokens.pillShape)
                                .background(tokens.surface.copy(alpha = 0.7f))
                                .testTag("home_settings_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Settings,
                                contentDescription = "Open Settings",
                                tint = tokens.onSurface
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Surface(
                        modifier = Modifier.weight(1f),
                        shape = tokens.cardShape,
                        color = tokens.surface.copy(alpha = 0.78f)
                    ) {
                        Column(modifier = Modifier.padding(if (isCompact) 9.dp else 12.dp)) {
                            Text(
                                text = "Today",
                                style = MaterialTheme.typography.labelSmall,
                                color = tokens.mutedText
                            )
                            Text(
                                text = FormatUtils.formatListeningTime(todayMs),
                                style = MaterialTheme.typography.titleLarge,
                                color = tokens.primary,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                    Surface(
                        modifier = Modifier.weight(1f),
                        shape = tokens.cardShape,
                        color = tokens.surface.copy(alpha = 0.78f)
                    ) {
                        Column(modifier = Modifier.padding(if (isCompact) 9.dp else 12.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Default.LocalFireDepartment,
                                    contentDescription = null,
                                    tint = tokens.accent,
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = "Streak",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = tokens.mutedText
                                )
                            }
                            Text(
                                text = "$streakDays day${if (streakDays == 1) "" else "s"}",
                                style = MaterialTheme.typography.titleLarge,
                                color = tokens.onSurface,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Button(
                        onClick = onShuffleAll,
                        enabled = trackCount > 0,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("home_shuffle_all_button"),
                        shape = tokens.pillShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = tokens.primary,
                            contentColor = tokens.onPrimary
                        )
                    ) {
                        Icon(
                            imageVector = Icons.Default.Shuffle,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Shuffle All", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    SmartShuffleModeChip(
                        mode = smartShuffleMode,
                        onClick = onPickShuffleMode,
                        modifier = Modifier.testTag("home_smart_shuffle_mode_chip")
                    )
                    OutlinedButton(
                        onClick = onOpenWrapped,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("home_wrapped_button"),
                        shape = tokens.pillShape
                    ) {
                        Icon(
                            imageVector = Icons.Default.AutoAwesome,
                            contentDescription = "Open Wrapped",
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}
