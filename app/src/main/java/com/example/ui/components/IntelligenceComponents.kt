package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.WbTwilight
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.FormatUtils
import com.example.data.model.Song
import com.example.playback.SmartShuffleMode
import com.example.playlists.ContextualPlaylistSuggestion
import com.example.playlists.MoodPlaylistMix
import com.example.ui.theme.LocalPersonalThemeTokens

fun iconForSmartShuffleMode(mode: SmartShuffleMode): ImageVector = when (mode) {
    SmartShuffleMode.BALANCED -> Icons.Default.Tune
    SmartShuffleMode.FAMILIAR -> Icons.Default.Favorite
    SmartShuffleMode.DISCOVERY -> Icons.Default.Explore
    SmartShuffleMode.HIGHEST_RATED -> Icons.Default.Star
    SmartShuffleMode.MOOD -> Icons.Default.AutoAwesome
    SmartShuffleMode.TIME_OF_DAY -> Icons.Default.Schedule
    SmartShuffleMode.STANDARD -> Icons.Default.Shuffle
}

@Composable
fun SmartShuffleModeChip(
    mode: SmartShuffleMode,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalPersonalThemeTokens.current
    Surface(
        shape = tokens.pillShape,
        color = tokens.primary.copy(alpha = 0.14f),
        border = BorderStroke(1.dp, tokens.primary.copy(alpha = 0.35f)),
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(tokens.pillShape)
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = iconForSmartShuffleMode(mode),
                contentDescription = "Smart shuffle strategy: ${mode.label}",
                tint = tokens.primary,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = mode.label,
                style = MaterialTheme.typography.labelMedium,
                color = tokens.primary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SmartShuffleModeSheet(
    currentMode: SmartShuffleMode,
    onSelectMode: (SmartShuffleMode) -> Unit,
    onDismiss: () -> Unit
) {
    val tokens = LocalPersonalThemeTokens.current
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = tokens.surface,
        contentColor = tokens.onSurface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "Smart Shuffle Mode",
                style = MaterialTheme.typography.titleLarge,
                color = tokens.onSurface
            )
            Text(
                text = "Choose how Personal Music orders tracks offline and prevents artist back-to-back clumping.",
                style = MaterialTheme.typography.bodySmall,
                color = tokens.mutedText
            )
            Spacer(modifier = Modifier.height(4.dp))
            SmartShuffleMode.entries.forEach { mode ->
                val selected = mode == currentMode
                Surface(
                    shape = tokens.cardShape,
                    color = if (selected) tokens.primary.copy(alpha = 0.16f) else tokens.surfaceVariant.copy(alpha = 0.7f),
                    border = if (selected) BorderStroke(1.5.dp, tokens.primary) else null,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 56.dp)
                        .clip(tokens.cardShape)
                        .clickable {
                            onSelectMode(mode)
                            onDismiss()
                        }
                        .testTag("smart_shuffle_mode_${mode.name}")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            imageVector = iconForSmartShuffleMode(mode),
                            contentDescription = null,
                            tint = if (selected) tokens.primary else tokens.mutedText,
                            modifier = Modifier.size(22.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = mode.label,
                                style = MaterialTheme.typography.titleSmall,
                                color = if (selected) tokens.primary else tokens.onSurface,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold
                            )
                            Text(
                                text = mode.subtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = tokens.mutedText
                            )
                        }
                        if (selected) {
                            Icon(
                                imageVector = Icons.Default.CheckCircle,
                                contentDescription = "Active mode",
                                tint = tokens.primary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ContextualSuggestionCard(
    suggestion: ContextualPlaylistSuggestion,
    onPlay: () -> Unit,
    onShuffle: () -> Unit,
    onInspect: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalPersonalThemeTokens.current
    ThemedCard(
        modifier = modifier
            .width(236.dp)
            .testTag("contextual_card_${suggestion.id}"),
        containerColor = tokens.surfaceVariant,
        onClick = onInspect
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = tokens.pillShape,
                color = tokens.primary.copy(alpha = 0.16f)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.WbTwilight,
                        contentDescription = null,
                        tint = tokens.primary,
                        modifier = Modifier.size(12.dp)
                    )
                    Text(
                        text = suggestion.windowLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = tokens.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Text(
                text = "${suggestion.songs.size} tracks",
                style = MaterialTheme.typography.labelSmall,
                color = tokens.mutedText
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = suggestion.title,
            style = MaterialTheme.typography.titleMedium,
            color = tokens.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = suggestion.reason,
            style = MaterialTheme.typography.bodySmall,
            color = tokens.mutedText,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.heightIn(min = 34.dp)
        )
        Spacer(modifier = Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = onPlay,
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                shape = tokens.pillShape,
                colors = ButtonDefaults.buttonColors(
                    containerColor = tokens.primary,
                    contentColor = tokens.onPrimary
                ),
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("contextual_play_${suggestion.id}")
            ) {
                Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Play", style = MaterialTheme.typography.labelMedium)
            }
            OutlinedButton(
                onClick = onShuffle,
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                shape = tokens.pillShape,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("contextual_shuffle_${suggestion.id}")
            ) {
                Icon(Icons.Default.Shuffle, contentDescription = "Shuffle ${suggestion.title}", modifier = Modifier.size(16.dp))
            }
        }
    }
}

@Composable
fun MoodMixCard(
    mix: MoodPlaylistMix,
    onPlay: () -> Unit,
    onShuffle: () -> Unit,
    onInspect: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalPersonalThemeTokens.current
    val tintColor = Color(mix.accentHintHex.toInt())
    ThemedCard(
        modifier = modifier
            .width(220.dp)
            .testTag("mood_mix_card_${mix.id}"),
        containerColor = tintColor.copy(alpha = 0.12f),
        onClick = onInspect
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .clip(tokens.pillShape)
                    .background(tintColor.copy(alpha = 0.22f))
                    .padding(horizontal = 8.dp, vertical = 3.dp)
            ) {
                Text(
                    text = "MOOD MIX",
                    style = MaterialTheme.typography.labelSmall,
                    color = tintColor
                )
            }
            Text(
                text = "${mix.songs.size} tracks",
                style = MaterialTheme.typography.labelSmall,
                color = tokens.mutedText
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = mix.moodName,
            style = MaterialTheme.typography.titleMedium,
            color = tokens.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = mix.tagline,
            style = MaterialTheme.typography.bodySmall,
            color = tokens.mutedText,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.heightIn(min = 34.dp)
        )
        Text(
            text = mix.matchedByDescription,
            style = tokens.metadataTextStyle,
            color = tintColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 4.dp)
        )
        Spacer(modifier = Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = onPlay,
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                shape = tokens.pillShape,
                colors = ButtonDefaults.buttonColors(
                    containerColor = tokens.primary,
                    contentColor = tokens.onPrimary
                ),
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("mood_play_${mix.id}")
            ) {
                Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Play", style = MaterialTheme.typography.labelMedium)
            }
            OutlinedButton(
                onClick = onShuffle,
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                shape = tokens.pillShape,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("mood_shuffle_${mix.id}")
            ) {
                Icon(Icons.Default.Shuffle, contentDescription = "Shuffle ${mix.moodName}", modifier = Modifier.size(16.dp))
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MixTracklistPreviewSheet(
    title: String,
    subtitle: String,
    reason: String,
    songs: List<Song>,
    onPlayAll: () -> Unit,
    onShuffleAll: () -> Unit,
    onPlayTrackAt: (Int) -> Unit,
    onSaveAsPlaylist: () -> Unit,
    onDismiss: () -> Unit
) {
    val tokens = LocalPersonalThemeTokens.current
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = tokens.surface,
        contentColor = tokens.onSurface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(text = title, style = MaterialTheme.typography.headlineSmall, color = tokens.onSurface)
            Text(text = subtitle, style = MaterialTheme.typography.labelLarge, color = tokens.primary)
            Text(text = reason, style = MaterialTheme.typography.bodySmall, color = tokens.mutedText)

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = {
                        onPlayAll()
                        onDismiss()
                    },
                    shape = tokens.pillShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = tokens.primary,
                        contentColor = tokens.onPrimary
                    ),
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                ) {
                    Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Play All")
                }
                OutlinedButton(
                    onClick = {
                        onShuffleAll()
                        onDismiss()
                    },
                    shape = tokens.pillShape,
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                ) {
                    Icon(Icons.Default.Shuffle, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Shuffle")
                }
                TextButton(
                    onClick = {
                        onSaveAsPlaylist()
                        onDismiss()
                    },
                    modifier = Modifier.heightIn(min = 48.dp).testTag("mix_save_as_playlist_btn")
                ) {
                    Icon(Icons.AutoMirrored.Filled.PlaylistAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Save")
                }
            }

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 360.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                itemsIndexed(songs, key = { idx, s -> "${idx}_${s.id}" }) { index, song ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(tokens.cardShape)
                            .background(tokens.surfaceVariant.copy(alpha = 0.65f))
                            .clickable {
                                onPlayTrackAt(index)
                                onDismiss()
                            }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        ArtworkImage(artworkPath = song.artworkPath, title = song.title, size = 40.dp)
                        Column(modifier = Modifier.weight(1f)) {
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
                        }
                        if (song.rating > 0) {
                            Text(
                                text = "${song.rating}/10",
                                style = MaterialTheme.typography.labelSmall,
                                color = tokens.accent
                            )
                        }
                        Text(
                            text = FormatUtils.formatDuration(song.durationMs),
                            style = MaterialTheme.typography.labelSmall,
                            color = tokens.mutedText
                        )
                    }
                }
            }
        }
    }
}
