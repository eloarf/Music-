package com.example.ui.library

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.Song
import com.example.playback.PlaybackUiState
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.SongRowItem
import com.example.ui.theme.LocalPersonalThemeTokens

private enum class DiscoveryCategory(val label: String, val description: String) {
    REDISCOVER("Rediscover", "Tracks you enjoyed before that haven't played recently"),
    WEEKLY("Most Played This Week", "Your heaviest rotation over the last 7 days"),
    FORGOTTEN_FAVES("Forgotten Favorites", "Favorite or 8–10/10 tracks waiting to return"),
    NEVER_PLAYED("Never Played", "Tracks in your local library with zero plays yet"),
    MISSING_GENRE("Missing Genre", "Songs with zero genres assigned yet"),
    MISSING_LYRICS("Missing Lyrics", "Tracks without local .lrc or embedded lyrics saved"),
    MISSING_ART("Missing Art", "Tracks with no embedded or album artwork cached"),
    UNRATED("Unrated", "Tracks you haven't rated on the 1–10 scale yet")
}

@Composable
fun DiscoveryScreen(
    viewModel: LibraryViewModel,
    playbackState: PlaybackUiState,
    onBack: () -> Unit,
    onPlaySongs: (List<Song>, Int, String) -> Unit,
    onShuffleSongs: ((List<Song>, String) -> Unit)? = null,
    onOpenLyrics: (Long) -> Unit
) {
    val snapshot by viewModel.discoverySnapshot.collectAsStateWithLifecycle()
    val tokens = LocalPersonalThemeTokens.current
    var selectedCategory by rememberSaveable { mutableStateOf(DiscoveryCategory.REDISCOVER) }

    val activeSongs = remember(snapshot, selectedCategory) {
        when (selectedCategory) {
            DiscoveryCategory.REDISCOVER -> snapshot.rediscover
            DiscoveryCategory.WEEKLY -> snapshot.mostPlayedThisWeek
            DiscoveryCategory.FORGOTTEN_FAVES -> snapshot.forgottenFavorites
            DiscoveryCategory.NEVER_PLAYED -> snapshot.neverPlayed
            DiscoveryCategory.MISSING_GENRE -> snapshot.missingGenre
            DiscoveryCategory.MISSING_LYRICS -> snapshot.missingLyrics
            DiscoveryCategory.MISSING_ART -> snapshot.missingArtwork
            DiscoveryCategory.UNRATED -> snapshot.unratedTracks
        }
    }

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
                modifier = Modifier.testTag("discovery_back_btn")
            ) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = tokens.onBackground)
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Offline Discovery",
                    style = MaterialTheme.typography.titleLarge,
                    color = tokens.onBackground
                )
                Text(
                    text = "Explore your local collection without internet",
                    style = MaterialTheme.typography.bodySmall,
                    color = tokens.mutedText
                )
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = tokens.screenPadding, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            DiscoveryCategory.entries.forEach { cat ->
                val count = when (cat) {
                    DiscoveryCategory.REDISCOVER -> snapshot.rediscover.size
                    DiscoveryCategory.WEEKLY -> snapshot.mostPlayedThisWeek.size
                    DiscoveryCategory.FORGOTTEN_FAVES -> snapshot.forgottenFavorites.size
                    DiscoveryCategory.NEVER_PLAYED -> snapshot.neverPlayed.size
                    DiscoveryCategory.MISSING_GENRE -> snapshot.missingGenre.size
                    DiscoveryCategory.MISSING_LYRICS -> snapshot.missingLyrics.size
                    DiscoveryCategory.MISSING_ART -> snapshot.missingArtwork.size
                    DiscoveryCategory.UNRATED -> snapshot.unratedTracks.size
                }
                FilterChip(
                    selected = selectedCategory == cat,
                    onClick = { selectedCategory = cat },
                    label = { Text("${cat.label} ($count)") },
                    modifier = Modifier.testTag("discovery_chip_${cat.name.lowercase()}")
                )
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = tokens.screenPadding, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = selectedCategory.description,
                style = MaterialTheme.typography.bodySmall,
                color = tokens.mutedText
            )
            if (activeSongs.isNotEmpty()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = { onPlaySongs(activeSongs, 0, "DISCOVERY:${selectedCategory.label}") },
                        shape = tokens.pillShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = tokens.primary,
                            contentColor = tokens.onPrimary
                        ),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.PlayArrow, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Play All")
                    }
                    OutlinedButton(
                        onClick = {
                            val src = "DISCOVERY:${selectedCategory.label}"
                            if (onShuffleSongs != null) {
                                onShuffleSongs(activeSongs, src)
                            } else {
                                onPlaySongs(activeSongs.shuffled(), 0, src)
                            }
                        },
                        shape = tokens.pillShape,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.Shuffle, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Shuffle")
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
            if (activeSongs.isEmpty()) {
                item {
                    EmptyStateCard(
                        title = "Nothing in '${selectedCategory.label}'",
                        subtitle = "As you listen, rate favorites, and organize metadata, matching tracks will appear here."
                    )
                }
            } else {
                itemsIndexed(
                    items = activeSongs,
                    key = { _, s -> s.id },
                    contentType = { _, _ -> "song_row" }
                ) { idx, song ->
                    SongRowItem(
                        song = song,
                        isCurrent = playbackState.currentSong?.id == song.id,
                        isPlaying = playbackState.isPlaying,
                        onPlayClick = { onPlaySongs(activeSongs, idx, "DISCOVERY:${selectedCategory.label}") },
                        onMoreClick = {
                            if (selectedCategory == DiscoveryCategory.MISSING_LYRICS) {
                                onOpenLyrics(song.id)
                            } else {
                                onPlaySongs(activeSongs, idx, "DISCOVERY:${selectedCategory.label}")
                            }
                        }
                    )
                }
            }
        }
    }
}
