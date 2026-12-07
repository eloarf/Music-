package com.example.ui.search

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.Album
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Lyrics
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Tag
import androidx.compose.material3.AssistChip
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.FormatUtils
import com.example.data.model.Song
import com.example.playback.PlaybackUiState
import com.example.ui.components.ArtworkImage
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.ThemedCard
import com.example.ui.theme.LocalPersonalThemeTokens

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SearchScreen(
    viewModel: SearchViewModel,
    playbackState: PlaybackUiState,
    onBack: () -> Unit,
    onPlaySongs: (List<Song>, Int, String) -> Unit,
    onOpenAlbum: (String, String) -> Unit,
    onOpenArtist: (String) -> Unit,
    onOpenPlaylist: (Long) -> Unit,
    onOpenGenre: (Long) -> Unit,
    onOpenLyrics: (Long) -> Unit,
    onOpenJournal: () -> Unit,
    onOpenSongMore: (Song) -> Unit
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val queryText by viewModel.queryText.collectAsStateWithLifecycle()
    val tokens = LocalPersonalThemeTokens.current
    val keyboardController = LocalSoftwareKeyboardController.current

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(tokens.background)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.testTag("search_back_btn")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Back",
                    tint = tokens.onBackground
                )
            }
            OutlinedTextField(
                value = queryText,
                onValueChange = viewModel::setQuery,
                placeholder = { Text("Search tracks, lyrics, journal, #tags...") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                trailingIcon = {
                    if (queryText.isNotEmpty()) {
                        IconButton(onClick = { viewModel.setQuery("") }) {
                            Icon(Icons.Default.Close, contentDescription = "Clear search")
                        }
                    }
                },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(
                    onSearch = {
                        viewModel.submitSearch()
                        keyboardController?.hide()
                    }
                ),
                shape = tokens.cardShape,
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 8.dp)
                    .testTag("global_search_input")
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = tokens.screenPadding, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            SearchScope.entries.forEach { scope ->
                FilterChip(
                    selected = state.selectedScope == scope,
                    onClick = { viewModel.setScope(scope) },
                    label = { Text(scope.label) },
                    modifier = Modifier.testTag("search_scope_${scope.name.lowercase()}")
                )
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = tokens.screenPadding,
                end = tokens.screenPadding,
                top = 8.dp,
                bottom = 110.dp
            ),
            verticalArrangement = Arrangement.spacedBy(tokens.itemSpacing)
        ) {
            if (state.query.isBlank()) {
                if (state.recentQueries.isNotEmpty()) {
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Recent Offline Searches", style = MaterialTheme.typography.titleMedium)
                            TextButton(onClick = { viewModel.clearRecentQueries() }) {
                                Text("Clear")
                            }
                        }
                    }
                    item {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            state.recentQueries.forEach { recent ->
                                AssistChip(
                                    onClick = { viewModel.selectRecentQuery(recent) },
                                    label = { Text(recent) },
                                    leadingIcon = {
                                        Icon(
                                            Icons.Default.History,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                )
                            }
                        }
                    }
                }
                item {
                    EmptyStateCard(
                        title = "Instant Offline Search",
                        subtitle = "Search across local tracks, albums, artists, playlists, genres, personal #hashtags, saved lyrics lines, and music journal notes — 100% offline."
                    )
                }
            } else if (state.results.totalCount == 0) {
                item {
                    EmptyStateCard(
                        title = "No offline matches",
                        subtitle = "Nothing matched \"${state.query}\" across your library, lyrics, or journal."
                    )
                }
            } else {
                val res = state.results
                val scope = state.selectedScope

                if ((scope == SearchScope.ALL || scope == SearchScope.TRACKS) && res.tracks.isNotEmpty()) {
                    item { SectionHeader("Tracks (${res.tracks.size})") }
                    val showTracks = if (scope == SearchScope.ALL) res.tracks.take(8) else res.tracks
                    itemsIndexed(showTracks, key = { _, s -> "tr_${s.id}" }) { idx, song ->
                        ThemedCard(
                            onClick = {
                                viewModel.submitSearch(state.query)
                                onPlaySongs(res.tracks, idx, "SEARCH:${state.query}")
                            },
                            modifier = Modifier.testTag("search_track_${song.id}")
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                ArtworkImage(artworkPath = song.artworkPath, title = song.title, size = 48.dp)
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = song.title,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = if (playbackState.currentSong?.id == song.id) tokens.primary else tokens.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${song.artist} · ${song.album} · ${FormatUtils.formatDuration(song.durationMs)}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = tokens.mutedText,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                TextButton(onClick = { onOpenSongMore(song) }) {
                                    Text("More")
                                }
                            }
                        }
                    }
                }

                if ((scope == SearchScope.ALL || scope == SearchScope.ALBUMS) && res.albums.isNotEmpty()) {
                    item { SectionHeader("Albums (${res.albums.size})") }
                    val showAlbums = if (scope == SearchScope.ALL) res.albums.take(6) else res.albums
                    items(showAlbums, key = { "alb_${it.albumName}" }) { album ->
                        ThemedCard(
                            onClick = {
                                viewModel.submitSearch(state.query)
                                onOpenAlbum(album.albumName, album.artistName)
                            }
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                ArtworkImage(artworkPath = album.artworkPath, title = album.albumName, size = 48.dp)
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(album.albumName, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text("${album.artistName} · ${album.songs.size} tracks", style = MaterialTheme.typography.bodySmall, color = tokens.mutedText)
                                }
                                Icon(Icons.Default.Album, contentDescription = null, tint = tokens.mutedText)
                            }
                        }
                    }
                }

                if ((scope == SearchScope.ALL || scope == SearchScope.ARTISTS) && res.artists.isNotEmpty()) {
                    item { SectionHeader("Artists (${res.artists.size})") }
                    val showArtists = if (scope == SearchScope.ALL) res.artists.take(6) else res.artists
                    items(showArtists, key = { "art_${it.artistName}" }) { artist ->
                        ThemedCard(
                            onClick = {
                                viewModel.submitSearch(state.query)
                                onOpenArtist(artist.artistName)
                            }
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.Person, contentDescription = null, tint = tokens.primary, modifier = Modifier.size(32.dp))
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(artist.artistName, style = MaterialTheme.typography.titleSmall)
                                    Text("${artist.songs.size} tracks · ${artist.albumCount} albums", style = MaterialTheme.typography.bodySmall, color = tokens.mutedText)
                                }
                                IconButton(onClick = { onPlaySongs(artist.songs, 0, "ARTIST:${artist.artistName}") }) {
                                    Icon(Icons.Default.PlayArrow, contentDescription = "Play ${artist.artistName}", tint = tokens.primary)
                                }
                            }
                        }
                    }
                }

                if ((scope == SearchScope.ALL || scope == SearchScope.PLAYLISTS) && res.playlists.isNotEmpty()) {
                    item { SectionHeader("Playlists (${res.playlists.size})") }
                    items(res.playlists, key = { "pl_${it.entity.id}" }) { pl ->
                        ThemedCard(
                            onClick = {
                                viewModel.submitSearch(state.query)
                                onOpenPlaylist(pl.entity.id)
                            }
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.AutoMirrored.Filled.QueueMusic, contentDescription = null, tint = tokens.primary, modifier = Modifier.size(28.dp))
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(pl.entity.name, style = MaterialTheme.typography.titleSmall)
                                    Text("${pl.songCount} tracks", style = MaterialTheme.typography.bodySmall, color = tokens.mutedText)
                                }
                            }
                        }
                    }
                }

                if ((scope == SearchScope.ALL || scope == SearchScope.GENRES) && res.genres.isNotEmpty()) {
                    item { SectionHeader("Genres (${res.genres.size})") }
                    items(res.genres, key = { "gen_${it.id}" }) { genre ->
                        val gColor = Color(genre.colorHex.toInt())
                        ThemedCard(
                            onClick = {
                                viewModel.submitSearch(state.query)
                                onOpenGenre(genre.id)
                            }
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(
                                    modifier = Modifier
                                        .size(28.dp)
                                        .clip(CircleShape)
                                        .background(gColor)
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Text(genre.name, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                                Icon(Icons.Default.Category, contentDescription = null, tint = tokens.mutedText)
                            }
                        }
                    }
                }

                if ((scope == SearchScope.ALL || scope == SearchScope.TAGS) && res.tags.isNotEmpty()) {
                    item { SectionHeader("Hashtags (${res.tags.size})") }
                    item {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            res.tags.forEach { tag ->
                                val taggedSongs = res.tracks.filter { s -> s.tags.any { it.id == tag.id } }
                                AssistChip(
                                    onClick = {
                                        viewModel.submitSearch("#${tag.name}")
                                        if (taggedSongs.isNotEmpty()) {
                                            onPlaySongs(taggedSongs, 0, "TAG:#${tag.name}")
                                        }
                                    },
                                    label = { Text("#${tag.name}") },
                                    leadingIcon = {
                                        Icon(
                                            Icons.Default.Tag,
                                            contentDescription = null,
                                            tint = Color(tag.colorHex.toInt()),
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                )
                            }
                        }
                    }
                }

                if ((scope == SearchScope.ALL || scope == SearchScope.LYRICS) && res.lyricsMatches.isNotEmpty()) {
                    item { SectionHeader("Lyrics Snippets (${res.lyricsMatches.size})") }
                    items(res.lyricsMatches, key = { "lyr_${it.song.id}" }) { hit ->
                        ThemedCard(
                            onClick = {
                                viewModel.submitSearch(state.query)
                                onOpenLyrics(hit.song.id)
                            }
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.Lyrics, contentDescription = null, tint = tokens.primary, modifier = Modifier.size(26.dp))
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(hit.song.title, style = MaterialTheme.typography.titleSmall)
                                    Text("\"${hit.snippet}\"", style = MaterialTheme.typography.bodySmall, color = tokens.primary, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                    Text(hit.song.artist, style = MaterialTheme.typography.labelSmall, color = tokens.mutedText)
                                }
                            }
                        }
                    }
                }

                if ((scope == SearchScope.ALL || scope == SearchScope.JOURNAL) && res.journalMatches.isNotEmpty()) {
                    item { SectionHeader("Journal Entries (${res.journalMatches.size})") }
                    items(res.journalMatches, key = { "jr_${it.id}" }) { entry ->
                        ThemedCard(
                            onClick = {
                                viewModel.submitSearch(state.query)
                                onOpenJournal()
                            }
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.EditNote, contentDescription = null, tint = tokens.accent, modifier = Modifier.size(26.dp))
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(entry.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    if (entry.content.isNotBlank()) {
                                        Text(entry.content, style = MaterialTheme.typography.bodySmall, color = tokens.mutedText, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                    }
                                    val trackSnap = entry.songTitleSnapshot
                                    if (!trackSnap.isNullOrBlank()) {
                                        val artistSnap = entry.artistSnapshot?.takeIf { it.isNotBlank() } ?: "Unknown Artist"
                                        Text("$trackSnap · $artistSnap", style = MaterialTheme.typography.labelSmall, color = tokens.primary)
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

@Composable
private fun SectionHeader(title: String) {
    val tokens = LocalPersonalThemeTokens.current
    Spacer(modifier = Modifier.height(4.dp))
    Text(
        text = title,
        style = MaterialTheme.typography.titleMedium,
        color = tokens.primary
    )
}
