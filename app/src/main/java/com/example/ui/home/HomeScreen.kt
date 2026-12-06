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
import androidx.compose.material.icons.automirrored.filled.PlaylistPlay
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Tag
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import com.example.data.model.HomeSections
import com.example.data.model.Song
import com.example.playback.PlaybackUiState
import com.example.themes.ThemeFamily
import com.example.ui.components.ArtworkImage
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.PermissionAndImportCard
import com.example.ui.components.SongRowItem
import com.example.ui.components.ThemedCard
import com.example.ui.theme.LocalPersonalThemeTokens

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
    onOpenPlaylist: (Long) -> Unit,
    onOpenWrapped: () -> Unit,
    onOpenThemeStudio: () -> Unit,
    onOpenLibrary: () -> Unit,
    onOpenDiscovery: () -> Unit = {},
    onOpenJournal: () -> Unit = {},
    onOpenDuplicates: () -> Unit = {},
    onOpenSongMore: (Song) -> Unit
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val tokens = LocalPersonalThemeTokens.current
    var showCustomizeDialog by remember { mutableStateOf(false) }

    val activeSections = remember(state.sectionOrder, state.hiddenSections) {
        val base = (state.sectionOrder + HomeSections.DEFAULT_ORDER).distinct()
        base.filter { it !in state.hiddenSections }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(tokens.background)
            .statusBarsPadding(),
        contentPadding = PaddingValues(
            start = tokens.screenPadding,
            end = tokens.screenPadding,
            top = 14.dp,
            bottom = 110.dp
        ),
        verticalArrangement = Arrangement.spacedBy(tokens.sectionSpacing)
    ) {
        item {
            HomeHeroHeader(
                trackCount = state.allAvailableSongs.size,
                todayMs = state.todayListenedMs,
                streakDays = state.streakDays,
                onShuffleAll = { viewModel.playAllShuffled() },
                onOpenThemeStudio = onOpenThemeStudio,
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
                    state.continueListeningSong?.let { continueSong ->
                        item(key = "section_continue") {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    text = "Continue Listening",
                                    style = MaterialTheme.typography.titleLarge,
                                    color = tokens.onBackground
                                )
                                ThemedCard(
                                    containerColor = tokens.surfaceVariant,
                                    onClick = { onPlaySongs(listOf(continueSong), 0, "HOME_CONTINUE") }
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        ArtworkImage(
                                            artworkPath = continueSong.artworkPath,
                                            title = continueSong.title,
                                            size = 60.dp
                                        )
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = continueSong.title,
                                                style = MaterialTheme.typography.titleMedium,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = "${continueSong.artist} · ${continueSong.album}",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = tokens.mutedText,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        Icon(
                                            imageVector = Icons.Default.PlayArrow,
                                            contentDescription = "Resume",
                                            tint = tokens.primary
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                HomeSections.RECENTLY_PLAYED -> {
                    if (state.recentlyPlayedSongs.isNotEmpty()) {
                        item(key = "section_recently_played") {
                            HorizontalSongCarousel(
                                title = "Recently Played",
                                songs = state.recentlyPlayedSongs,
                                source = "HOME_RECENTLY_PLAYED",
                                onPlaySongs = onPlaySongs,
                                onOpenSongMore = onOpenSongMore
                            )
                        }
                    }
                }

                HomeSections.FAVORITES -> {
                    if (state.favoriteSongs.isNotEmpty()) {
                        item(key = "section_favorites") {
                            HorizontalSongCarousel(
                                title = "Favourite Songs",
                                songs = state.favoriteSongs,
                                source = "HOME_FAVORITES",
                                showRatingBadge = true,
                                onPlaySongs = onPlaySongs,
                                onOpenSongMore = onOpenSongMore
                            )
                        }
                    }
                }

                HomeSections.RECENTLY_ADDED -> {
                    if (state.recentSongs.isNotEmpty()) {
                        item(key = "section_recent_header") {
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
                        }
                        itemsIndexed(
                            items = state.recentSongs.take(6),
                            key = { _, it -> "recent_${it.id}" },
                            contentType = { _, _ -> "song_row" }
                        ) { idx, song ->
                            SongRowItem(
                                song = song,
                                isCurrent = playbackState.currentSong?.id == song.id,
                                isPlaying = playbackState.isPlaying,
                                onPlayClick = { onPlaySongs(state.recentSongs, idx, "HOME_RECENT") },
                                onMoreClick = { onOpenSongMore(song) }
                            )
                        }
                    }
                }

                HomeSections.MY_PLAYLISTS -> {
                    if (state.myPlaylists.isNotEmpty()) {
                        item(key = "section_playlists") {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    text = "My Playlists",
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
                                            modifier = Modifier.width(164.dp),
                                            onClick = { onOpenPlaylist(pl.id) }
                                        ) {
                                            ArtworkImage(
                                                artworkPath = pl.previewArtworkPath,
                                                title = pl.name,
                                                size = 56.dp
                                            )
                                            Spacer(modifier = Modifier.height(10.dp))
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

                HomeSections.REDISCOVER -> {
                    if (state.rediscoverSongs.isNotEmpty()) {
                        item(key = "section_rediscover") {
                            HorizontalSongCarousel(
                                title = "Rediscover",
                                subtitle = "Unheard lately — bring them back into rotation",
                                songs = state.rediscoverSongs,
                                source = "HOME_REDISCOVER",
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
                items = state.recentSessions,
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
            onSave = { newOrder, newHidden ->
                viewModel.updateHomeDashboard(newOrder, newHidden)
                showCustomizeDialog = false
            },
            onDismiss = { showCustomizeDialog = false }
        )
    }
}

@Composable
private fun HorizontalSongCarousel(
    title: String,
    subtitle: String? = null,
    songs: List<Song>,
    source: String,
    showRatingBadge: Boolean = false,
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
                    modifier = Modifier.width(154.dp),
                    onClick = { onPlaySongs(songs, index, source) }
                ) {
                    ArtworkImage(
                        artworkPath = song.artworkPath,
                        title = song.title,
                        size = 76.dp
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
                                    text = "${song.rating}/5",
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

@Composable
private fun CustomizeHomeDashboardDialog(
    initialOrder: List<String>,
    initialHidden: Set<String>,
    onSave: (List<String>, Set<String>) -> Unit,
    onDismiss: () -> Unit
) {
    val order = remember(initialOrder) { mutableStateListOf(*initialOrder.toTypedArray()) }
    var hidden by remember(initialHidden) { mutableStateOf(initialHidden) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Customize Home Dashboard") },
        text = {
            LazyColumn(
                modifier = Modifier.height(340.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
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
            Button(onClick = { onSave(order.toList(), hidden) }) {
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
                    }
                ) {
                    Text("Reset")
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
    onShuffleAll: () -> Unit,
    onOpenThemeStudio: () -> Unit,
    onOpenWrapped: () -> Unit
) {
    val tokens = LocalPersonalThemeTokens.current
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
                .padding(tokens.cardPadding)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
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
                                ThemeFamily.PLAYFUL -> "Your Sound Playground"
                                ThemeFamily.MINIMAL -> "Personal Music"
                            },
                            style = MaterialTheme.typography.headlineMedium,
                            color = tokens.onSurface
                        )
                        Text(
                            text = "${tokens.config.name} · $trackCount local tracks",
                            style = MaterialTheme.typography.bodySmall,
                            color = tokens.mutedText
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
                        Column(modifier = Modifier.padding(12.dp)) {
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
                        Column(modifier = Modifier.padding(12.dp)) {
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
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = onShuffleAll,
                        enabled = trackCount > 0,
                        modifier = Modifier
                            .weight(1f)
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
                        Text("Shuffle All")
                    }
                    OutlinedButton(
                        onClick = onOpenWrapped,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("home_wrapped_button"),
                        shape = tokens.pillShape
                    ) {
                        Icon(
                            imageVector = Icons.Default.AutoAwesome,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Wrapped")
                    }
                }
            }
        }
    }
}
