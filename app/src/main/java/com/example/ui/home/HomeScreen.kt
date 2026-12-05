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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.Tag
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
    onOpenSongMore: (Song) -> Unit
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val tokens = LocalPersonalThemeTokens.current

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(tokens.background),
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

        if (state.tags.isNotEmpty() || state.smartPlaylists.isNotEmpty()) {
            item {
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
                    if (state.smartPlaylists.isNotEmpty()) {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            items(state.smartPlaylists, key = { it.id }) { pl ->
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
                                        text = "${pl.songCount} tracks · Smart",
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

        item {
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
                if (state.allAvailableSongs.isNotEmpty()) {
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
        }

        if (state.recentSongs.isEmpty()) {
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
        } else {
            items(state.recentSongs, key = { it.id }) { song ->
                val idx = state.recentSongs.indexOf(song)
                SongRowItem(
                    song = song,
                    isCurrent = playbackState.currentSong?.id == song.id,
                    isPlaying = playbackState.isPlaying,
                    onPlayClick = { onPlaySongs(state.recentSongs, idx, "HOME_RECENT") },
                    onMoreClick = { onOpenSongMore(song) }
                )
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
            items(state.recentSessions, key = { it.id }) { session ->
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
    val heroBrush = when (tokens.config.family) {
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
