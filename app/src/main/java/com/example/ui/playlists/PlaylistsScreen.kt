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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.QueueMusic
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import com.example.ui.components.ArtworkImage
import com.example.ui.components.CreatePlaylistDialog
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.ThemedCard
import com.example.ui.theme.LocalPersonalThemeTokens

@Composable
fun PlaylistsScreen(
    viewModel: PlaylistsViewModel,
    onOpenPlaylist: (Long) -> Unit
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val tokens = LocalPersonalThemeTokens.current

    var showCreateDialog by remember { mutableStateOf(false) }
    var deleteCandidate by remember { mutableStateOf<PlaylistModel?>(null) }

    Scaffold(
        containerColor = tokens.background,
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
                .padding(innerPadding),
            contentPadding = PaddingValues(
                start = tokens.screenPadding,
                end = tokens.screenPadding,
                top = 14.dp,
                bottom = 120.dp
            ),
            verticalArrangement = Arrangement.spacedBy(tokens.itemSpacing)
        ) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "Playlists & Smart Mixes",
                        style = MaterialTheme.typography.headlineMedium,
                        color = tokens.onBackground
                    )
                    Text(
                        text = "Build manual lists or hashtag-driven smart playlists that update automatically.",
                        style = MaterialTheme.typography.bodySmall,
                        color = tokens.mutedText
                    )
                }
            }

            if (state.playlists.isEmpty()) {
                item {
                    EmptyStateCard(
                        title = "No playlists yet",
                        subtitle = "Create a manual playlist or a #hashtag smart playlist to group your tracks.",
                        actionLabel = "Create Playlist",
                        onAction = { showCreateDialog = true }
                    )
                }
            } else {
                items(state.playlists, key = { it.id }) { pl ->
                    ThemedCard(
                        onClick = { onOpenPlaylist(pl.id) },
                        modifier = Modifier.testTag("playlist_card_${pl.id}")
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            ArtworkImage(
                                artworkPath = pl.previewArtworkPath,
                                title = pl.name,
                                size = 56.dp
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
                                                    text = "SMART",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = tokens.primary
                                                )
                                            }
                                        }
                                    }
                                }
                                val sub = if (pl.isSmart) {
                                    "${pl.songCount} tracks · ${pl.smartTags.joinToString(" ") { "#$it" }}"
                                } else {
                                    "${pl.songCount} tracks"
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
}
