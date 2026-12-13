package com.example.ui.playlists

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.PlaylistModel
import com.example.data.model.Song
import com.example.playback.SmartShuffleMode
import com.example.playlists.ContextualPlaylistSuggestion
import com.example.playlists.MoodPlaylistMix
import com.example.playlists.SmartPlaylistEngine
import com.example.ui.components.ArtworkImage
import com.example.ui.components.ContextualSuggestionCard
import com.example.ui.components.CreatePlaylistDialog
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.MixTracklistPreviewSheet
import com.example.ui.components.MoodMixCard
import com.example.ui.components.SmartPlaylistRuleBuilderDialog
import com.example.ui.components.SmartShuffleModeChip
import com.example.ui.components.SmartShuffleModeSheet
import com.example.ui.components.ThemedCard
import com.example.ui.theme.LocalPersonalThemeTokens

@Composable
fun PlaylistsScreen(
    viewModel: PlaylistsViewModel,
    smartShuffleMode: SmartShuffleMode = SmartShuffleMode.BALANCED,
    onSetSmartShuffleMode: (SmartShuffleMode) -> Unit = {},
    onPlaySongs: (List<Song>, Int, String) -> Unit = { _, _, _ -> },
    onShuffleSongs: (List<Song>, String) -> Unit = { _, _ -> },
    onOpenPlaylist: (Long) -> Unit
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val tokens = LocalPersonalThemeTokens.current

    var showCreateDialog by remember { mutableStateOf(false) }
    var showSmartRulesDialog by remember { mutableStateOf(false) }
    var showSmartShuffleSheet by remember { mutableStateOf(false) }
    var deleteCandidate by remember { mutableStateOf<PlaylistModel?>(null) }
    var inspectedContextualMix by remember { mutableStateOf<ContextualPlaylistSuggestion?>(null) }
    var inspectedMoodMix by remember { mutableStateOf<MoodPlaylistMix?>(null) }

    Scaffold(
        containerColor = tokens.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        floatingActionButton = {
            FloatingActionButton(
                onClick = { showCreateDialog = true },
                containerColor = tokens.primary,
                contentColor = tokens.onPrimary,
                shape = tokens.pillShape,
                modifier = Modifier
                    .padding(bottom = 72.dp)
                    .testTag("create_playlist_fab")
            ) {
                Icon(Icons.Default.Add, contentDescription = "Create playlist")
            }
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .statusBarsPadding(),
            contentPadding = PaddingValues(
                start = tokens.screenPadding,
                end = tokens.screenPadding,
                top = 14.dp,
                bottom = 120.dp
            ),
            verticalArrangement = Arrangement.spacedBy(tokens.itemSpacing)
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "Playlists & Smart Mixes",
                            style = MaterialTheme.typography.headlineMedium,
                            color = tokens.onBackground
                        )
                        Text(
                            text = "Build manual lists, #hashtag mixes, or rule-based smart playlists.",
                            style = MaterialTheme.typography.bodySmall,
                            color = tokens.mutedText
                        )
                    }
                    OutlinedButton(
                        onClick = { showSmartRulesDialog = true },
                        shape = tokens.pillShape,
                        modifier = Modifier.testTag("create_smart_rules_btn")
                    ) {
                        Icon(Icons.Default.Tune, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Rules")
                    }
                }
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Shuffle Strategy",
                        style = MaterialTheme.typography.labelLarge,
                        color = tokens.mutedText
                    )
                    SmartShuffleModeChip(
                        mode = smartShuffleMode,
                        onClick = { showSmartShuffleSheet = true },
                        modifier = Modifier.testTag("playlists_smart_shuffle_chip")
                    )
                }
            }

            if (state.contextualSuggestions.isNotEmpty()) {
                item(key = "playlists_contextual_strip") {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "Suggested for Right Now",
                            style = MaterialTheme.typography.titleMedium,
                            color = tokens.primary
                        )
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            items(state.contextualSuggestions, key = { it.id }) { suggestion ->
                                ContextualSuggestionCard(
                                    suggestion = suggestion,
                                    onPlay = { onPlaySongs(suggestion.songs, 0, "CONTEXT:${suggestion.title}") },
                                    onShuffle = { onShuffleSongs(suggestion.songs, "CONTEXT:${suggestion.title}") },
                                    onInspect = { inspectedContextualMix = suggestion }
                                )
                            }
                        }
                    }
                }
            }

            if (state.moodMixes.isNotEmpty()) {
                item(key = "playlists_mood_strip") {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "Intelligent Mood Mixes",
                            style = MaterialTheme.typography.titleMedium,
                            color = tokens.accent
                        )
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            items(state.moodMixes, key = { it.id }) { mix ->
                                MoodMixCard(
                                    mix = mix,
                                    onPlay = { onPlaySongs(mix.songs, 0, "MOOD:${mix.moodName}") },
                                    onShuffle = { onShuffleSongs(mix.songs, "MOOD:${mix.moodName}") },
                                    onInspect = { inspectedMoodMix = mix }
                                )
                            }
                        }
                    }
                }
            }

            if (state.playlists.isNotEmpty()) {
                item(key = "playlists_saved_header") {
                    Text(
                        text = "Your Saved & Rule Playlists (${state.playlists.size})",
                        style = MaterialTheme.typography.titleMedium,
                        color = tokens.onBackground
                    )
                }
            }

            if (state.playlists.isEmpty()) {
                item {
                    EmptyStateCard(
                        title = "No playlists yet",
                        subtitle = "Create a manual playlist, a #hashtag smart playlist, or a multi-rule smart playlist.",
                        actionLabel = "Create Playlist",
                        onAction = { showCreateDialog = true }
                    )
                }
            } else {
                items(
                    items = state.playlists,
                    key = { it.id },
                    contentType = { "playlist_card" }
                ) { pl ->
                    val cardBg = when (tokens.playlistCardStyle) {
                        com.example.themes.PlaylistCardStyle.BOLD_POSTER -> tokens.primary.copy(alpha = 0.14f)
                        com.example.themes.PlaylistCardStyle.GALLERY_TILE -> tokens.surfaceVariant
                        else -> tokens.surface
                    }
                    val artSize = when (tokens.playlistCardStyle) {
                        com.example.themes.PlaylistCardStyle.COMPACT_ROW -> 44.dp
                        com.example.themes.PlaylistCardStyle.BOLD_POSTER -> 68.dp
                        else -> 56.dp
                    }
                    ThemedCard(
                        onClick = { onOpenPlaylist(pl.id) },
                        containerColor = cardBg,
                        modifier = Modifier.testTag("playlist_card_${pl.id}")
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            ArtworkImage(
                                artworkPath = pl.previewArtworkPath,
                                title = pl.name,
                                size = artSize
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = pl.name,
                                        style = MaterialTheme.typography.titleMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                    if (pl.isSmart) {
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Surface(
                                            shape = tokens.pillShape,
                                            color = tokens.primary.copy(alpha = 0.16f)
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Default.AutoAwesome,
                                                    contentDescription = null,
                                                    tint = tokens.primary,
                                                    modifier = Modifier.height(12.dp)
                                                )
                                                Spacer(modifier = Modifier.width(3.dp))
                                                Text(
                                                    text = if (pl.isRuleSmart) "RULES" else "SMART",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = tokens.primary
                                                )
                                            }
                                        }
                                    }
                                }
                                val sub = when {
                                    pl.isRuleSmart -> {
                                        val rules = SmartPlaylistEngine.decode(pl.entity.smartRulesJson)
                                        "${pl.songCount} tracks · ${rules?.let { SmartPlaylistEngine.describeRuleSet(it) } ?: "Rules"}"
                                    }
                                    pl.isSmart -> "${pl.songCount} tracks · ${pl.smartTags.joinToString(" ") { "#$it" }}"
                                    else -> "${pl.songCount} tracks"
                                }
                                Text(
                                    text = sub,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = tokens.mutedText,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            IconButton(
                                onClick = { deleteCandidate = pl },
                                modifier = Modifier.testTag("delete_playlist_${pl.id}")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Delete,
                                    contentDescription = "Delete ${pl.name}",
                                    tint = tokens.mutedText
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCreateDialog) {
        CreatePlaylistDialog(
            availableTags = state.allTags,
            onCreateManual = { name, desc -> viewModel.createManualPlaylist(name, desc) },
            onCreateSmart = { name, desc, tags, matchAll ->
                viewModel.createSmartPlaylist(name, desc, tags, matchAll)
            },
            onDismiss = { showCreateDialog = false }
        )
    }

    if (showSmartRulesDialog) {
        SmartPlaylistRuleBuilderDialog(
            availableGenres = state.allGenres,
            availableTags = state.allTags,
            onSave = { name, desc, rules ->
                viewModel.createSmartRulePlaylist(name, desc, rules)
            },
            onDismiss = { showSmartRulesDialog = false }
        )
    }

    deleteCandidate?.let { target ->
        AlertDialog(
            onDismissRequest = { deleteCandidate = null },
            title = { Text("Delete '${target.name}'?") },
            text = { Text("This deletes the playlist only. Your local audio files and listening history stay safe.") },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.deletePlaylist(target.id)
                        deleteCandidate = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteCandidate = null }) { Text("Cancel") }
            }
        )
    }

    if (showSmartShuffleSheet) {
        SmartShuffleModeSheet(
            currentMode = smartShuffleMode,
            onSelectMode = onSetSmartShuffleMode,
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
            onShuffleAll = { onShuffleSongs(suggestion.songs, "CONTEXT:${suggestion.title}") },
            onPlayTrackAt = { idx -> onPlaySongs(suggestion.songs, idx, "CONTEXT:${suggestion.title}") },
            onSaveAsPlaylist = {
                viewModel.saveMixAsPlaylist(suggestion.title, suggestion.reason, suggestion.songs)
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
            onShuffleAll = { onShuffleSongs(mix.songs, "MOOD:${mix.moodName}") },
            onPlayTrackAt = { idx -> onPlaySongs(mix.songs, idx, "MOOD:${mix.moodName}") },
            onSaveAsPlaylist = {
                viewModel.saveMixAsPlaylist(mix.moodName, mix.tagline, mix.songs)
            },
            onDismiss = { inspectedMoodMix = null }
        )
    }
}
