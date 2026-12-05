package com.example.ui.player

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Lyrics
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PlaylistAdd
import androidx.compose.material.icons.filled.QueueMusic
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material.icons.filled.Style
import androidx.compose.material.icons.filled.Tag
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.FormatUtils
import com.example.data.database.entity.GenreEntity
import com.example.data.database.entity.TagEntity
import com.example.data.model.PlaylistModel
import com.example.data.model.RepeatModePref
import com.example.data.model.Song
import com.example.playback.PlaybackUiState
import com.example.themes.NowPlayingStyle
import com.example.themes.PlaybackControlStyle
import com.example.ui.components.AddGenresDialog
import com.example.ui.components.ArtworkImage
import com.example.ui.components.PlaylistPickerDialog
import com.example.ui.components.TagPickerDialog
import com.example.ui.theme.LocalPersonalThemeTokens

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun NowPlayingScreen(
    playbackState: PlaybackUiState,
    allTags: List<TagEntity>,
    allGenres: List<GenreEntity>,
    manualPlaylists: List<PlaylistModel>,
    onBack: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onSkipNext: () -> Unit,
    onSkipPrevious: () -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    onSetSpeed: (Float) -> Unit,
    onStartSleepTimer: (Int) -> Unit,
    onCancelSleepTimer: () -> Unit,
    onJumpToQueueIndex: (Int) -> Unit,
    onRemoveFromQueue: (Int) -> Unit,
    onToggleTag: (Long, String) -> Unit,
    onSaveSongGenres: (Long, List<String>) -> Unit,
    onRemoveSongGenre: (Long, Long) -> Unit,
    onCreateCustomGenre: (String, Long) -> Unit,
    onAddToPlaylist: (Long, Long) -> Unit,
    onCreatePlaylistAndAdd: (String, Long) -> Unit,
    onOpenLyrics: (Long) -> Unit = {},
    onQuickJournal: (Song) -> Unit = {},
    styleOverride: NowPlayingStyle? = null,
    onChangeStyleOverride: (NowPlayingStyle?) -> Unit = {},
    onToggleFavorite: (Long) -> Unit = {},
    onSetRating: (Long, Int) -> Unit = { _, _ -> }
) {
    val tokens = LocalPersonalThemeTokens.current
    val song = playbackState.currentSong
    val activeStyle = styleOverride ?: tokens.config.nowPlayingStyle

    var showQueueSheet by remember { mutableStateOf(false) }
    var showSpeedDialog by remember { mutableStateOf(false) }
    var showTimerDialog by remember { mutableStateOf(false) }
    var showTagDialog by remember { mutableStateOf(false) }
    var showGenreDialog by remember { mutableStateOf(false) }
    var showPlaylistDialog by remember { mutableStateOf(false) }
    var showStyleDialog by remember { mutableStateOf(false) }

    val bgBrush = Brush.verticalGradient(
        listOf(
            tokens.primary.copy(alpha = 0.22f),
            tokens.background,
            tokens.background
        )
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(bgBrush)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = tokens.screenPadding, vertical = 10.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        // Top Bar
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.testTag("now_playing_close_button")
            ) {
                Icon(
                    imageVector = Icons.Default.KeyboardArrowDown,
                    contentDescription = "Collapse Now Playing",
                    tint = tokens.onBackground
                )
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = "NOW PLAYING",
                    style = MaterialTheme.typography.labelSmall,
                    color = tokens.mutedText
                )
                Text(
                    text = playbackState.playbackSource,
                    style = MaterialTheme.typography.labelMedium,
                    color = tokens.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Row {
                IconButton(
                    onClick = { showStyleDialog = true },
                    modifier = Modifier.testTag("now_playing_style_btn")
                ) {
                    Icon(
                        imageVector = Icons.Default.Style,
                        contentDescription = "Switch Now Playing layout",
                        tint = if (styleOverride != null) tokens.primary else tokens.onBackground
                    )
                }
                IconButton(
                    onClick = { showQueueSheet = true },
                    modifier = Modifier.testTag("now_playing_queue_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.QueueMusic,
                        contentDescription = "Open playback queue",
                        tint = tokens.onBackground
                    )
                }
            }
        }

        if (song == null) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "Nothing is currently playing.",
                    style = MaterialTheme.typography.titleMedium,
                    color = tokens.mutedText
                )
            }
            return@Column
        }

        // Centerpiece Visual per active NowPlayingStyle (respecting independent override)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            contentAlignment = Alignment.Center
        ) {
            when (activeStyle) {
                NowPlayingStyle.CASSETTE_DECK -> CassetteDeckVisualizer(
                    song = song,
                    isPlaying = playbackState.isPlaying,
                    positionMs = playbackState.positionMs,
                    durationMs = playbackState.durationMs
                )
                NowPlayingStyle.VINYL_DISC -> VinylDiscVisualizer(
                    song = song,
                    isPlaying = playbackState.isPlaying
                )
                NowPlayingStyle.BRUTALIST_POSTER -> BrutalistPosterVisualizer(
                    song = song,
                    isPlaying = playbackState.isPlaying
                )
                NowPlayingStyle.ELECTRIC_PLAYGROUND -> ElectricPlaygroundVisualizer(
                    song = song,
                    isPlaying = playbackState.isPlaying
                )
                NowPlayingStyle.MINIMAL -> MinimalCleanVisualizer(
                    song = song,
                    isPlaying = playbackState.isPlaying
                )
                NowPlayingStyle.IMMERSIVE_ARTWORK -> ImmersiveArtworkVisualizer(
                    song = song,
                    isPlaying = playbackState.isPlaying
                )
                NowPlayingStyle.MODERN_ART -> ArtworkImage(
                    artworkPath = song.artworkPath,
                    title = song.title,
                    size = 276.dp,
                    spinWhenPlaying = false,
                    isPlaying = playbackState.isPlaying
                )
            }
        }

        // Track Title + Artist + Favorite/Rating + Tags
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = song.title,
                        style = MaterialTheme.typography.headlineMedium,
                        color = tokens.onBackground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${song.artist} · ${song.album}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = tokens.mutedText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(
                    onClick = { onToggleFavorite(song.id) },
                    modifier = Modifier.testTag("now_playing_favorite_btn")
                ) {
                    Icon(
                        imageVector = if (song.isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                        contentDescription = if (song.isFavorite) "Remove from favorites" else "Add to favorites",
                        tint = if (song.isFavorite) tokens.primary else tokens.mutedText
                    )
                }
                IconButton(
                    onClick = { showGenreDialog = true },
                    modifier = Modifier.testTag("now_playing_genre_btn")
                ) {
                    Icon(Icons.Default.Category, contentDescription = "Manage genres", tint = tokens.primary)
                }
                IconButton(
                    onClick = { showTagDialog = true },
                    modifier = Modifier.testTag("now_playing_tag_btn")
                ) {
                    Icon(Icons.Default.Tag, contentDescription = "Manage hashtags", tint = tokens.primary)
                }
                IconButton(
                    onClick = { showPlaylistDialog = true },
                    modifier = Modifier.testTag("now_playing_playlist_btn")
                ) {
                    Icon(Icons.Default.PlaylistAdd, contentDescription = "Add to playlist", tint = tokens.onBackground)
                }
            }

            // 5-Star Rating Strip
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                (1..5).forEach { star ->
                    val filled = star <= song.rating
                    IconButton(
                        onClick = {
                            val next = if (song.rating == star) 0 else star
                            onSetRating(song.id, next)
                        },
                        modifier = Modifier
                            .size(32.dp)
                            .testTag("now_playing_star_$star")
                    ) {
                        Icon(
                            imageVector = if (filled) Icons.Default.Star else Icons.Default.StarBorder,
                            contentDescription = "Rate $star star",
                            tint = if (filled) tokens.accent else tokens.mutedText,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
                if (song.rating > 0) {
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "${song.rating}/5",
                        style = MaterialTheme.typography.labelSmall,
                        color = tokens.accent
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                song.genres.forEach { genre ->
                    Row(
                        modifier = Modifier
                            .clip(tokens.pillShape)
                            .border(1.dp, Color(genre.colorHex.toInt()).copy(alpha = 0.7f), tokens.pillShape)
                            .clickable { onRemoveSongGenre(song.id, genre.id) }
                            .padding(horizontal = 8.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(genre.name, style = MaterialTheme.typography.labelSmall)
                        Spacer(modifier = Modifier.width(4.dp))
                        Icon(
                            Icons.Default.Close,
                            contentDescription = "Remove ${genre.name}",
                            modifier = Modifier.size(12.dp),
                            tint = tokens.mutedText
                        )
                    }
                }
                Row(
                    modifier = Modifier
                        .clip(tokens.pillShape)
                        .background(tokens.surfaceVariant)
                        .clickable { showGenreDialog = true }
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                        .testTag("now_playing_add_genre_chip"),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(12.dp), tint = tokens.primary)
                    Spacer(modifier = Modifier.width(3.dp))
                    Text(
                        if (song.genres.isEmpty()) "Add Genres" else "Edit",
                        style = MaterialTheme.typography.labelSmall,
                        color = tokens.primary
                    )
                }
                song.tags.forEach { tag ->
                    Box(
                        modifier = Modifier
                            .clip(tokens.pillShape)
                            .background(Color(tag.colorHex.toInt()).copy(alpha = 0.2f))
                            .padding(horizontal = 8.dp, vertical = 3.dp)
                    ) {
                        Text("#${tag.name}", style = MaterialTheme.typography.labelSmall)
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Scrubber
            val maxDur = playbackState.durationMs.coerceAtLeast(1L)
            var isSeeking by remember { mutableStateOf(false) }
            var sliderPos by remember(playbackState.positionMs) {
                mutableFloatStateOf(playbackState.positionMs.toFloat())
            }

            Slider(
                value = if (isSeeking) sliderPos else playbackState.positionMs.toFloat().coerceIn(0f, maxDur.toFloat()),
                onValueChange = {
                    isSeeking = true
                    sliderPos = it
                },
                onValueChangeFinished = {
                    isSeeking = false
                    onSeekTo(sliderPos.toLong())
                },
                valueRange = 0f..maxDur.toFloat(),
                colors = SliderDefaults.colors(
                    thumbColor = tokens.primary,
                    activeTrackColor = tokens.primary,
                    inactiveTrackColor = tokens.onSurface.copy(alpha = 0.18f)
                ),
                modifier = Modifier.testTag("now_playing_slider")
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = FormatUtils.formatDuration(if (isSeeking) sliderPos.toLong() else playbackState.positionMs),
                    style = MaterialTheme.typography.labelSmall,
                    color = tokens.mutedText
                )
                Text(
                    text = FormatUtils.formatDuration(playbackState.durationMs),
                    style = MaterialTheme.typography.labelSmall,
                    color = tokens.mutedText
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Primary Transport Controls honoring PlaybackControlStyle
            val playButtonShape = when (tokens.playbackControlStyle) {
                PlaybackControlStyle.PILL -> tokens.pillShape
                PlaybackControlStyle.COMPACT_MINIMAL -> CircleShape
                PlaybackControlStyle.BOLD_NEOBRUTAL -> RoundedCornerShape(10.dp)
                PlaybackControlStyle.RETRO_HARDWARE -> RoundedCornerShape(8.dp)
            }
            val playButtonSize = when (tokens.playbackControlStyle) {
                PlaybackControlStyle.COMPACT_MINIMAL -> 58.dp
                PlaybackControlStyle.BOLD_NEOBRUTAL -> 72.dp
                else -> 68.dp
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(
                        if (tokens.playbackControlStyle == PlaybackControlStyle.RETRO_HARDWARE) {
                            Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .background(tokens.surfaceVariant.copy(alpha = 0.65f))
                                .border(1.dp, tokens.secondary.copy(alpha = 0.4f), RoundedCornerShape(12.dp))
                                .padding(vertical = 6.dp)
                        } else if (tokens.playbackControlStyle == PlaybackControlStyle.BOLD_NEOBRUTAL) {
                            Modifier
                                .clip(RoundedCornerShape(14.dp))
                                .background(tokens.surface)
                                .border(2.dp, tokens.primary, RoundedCornerShape(14.dp))
                                .padding(vertical = 6.dp)
                        } else {
                            Modifier
                        }
                    ),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onToggleShuffle,
                    modifier = Modifier.testTag("now_playing_shuffle_btn")
                ) {
                    Icon(
                        imageVector = Icons.Default.Shuffle,
                        contentDescription = "Toggle shuffle",
                        tint = if (playbackState.shuffleEnabled) tokens.primary else tokens.mutedText
                    )
                }
                IconButton(
                    onClick = onSkipPrevious,
                    modifier = Modifier
                        .size(52.dp)
                        .testTag("now_playing_prev_btn")
                ) {
                    Icon(
                        imageVector = Icons.Default.SkipPrevious,
                        contentDescription = "Previous track",
                        tint = tokens.onBackground,
                        modifier = Modifier.size(34.dp)
                    )
                }
                FilledIconButton(
                    onClick = onTogglePlayPause,
                    modifier = Modifier
                        .size(playButtonSize)
                        .testTag("now_playing_play_pause_btn"),
                    shape = playButtonShape,
                    colors = IconButtonDefaults.filledIconButtonColors(
                        containerColor = tokens.primary,
                        contentColor = tokens.onPrimary
                    )
                ) {
                    Icon(
                        imageVector = if (playbackState.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                        contentDescription = if (playbackState.isPlaying) "Pause" else "Play",
                        modifier = Modifier.size(36.dp)
                    )
                }
                IconButton(
                    onClick = onSkipNext,
                    modifier = Modifier
                        .size(52.dp)
                        .testTag("now_playing_next_btn")
                ) {
                    Icon(
                        imageVector = Icons.Default.SkipNext,
                        contentDescription = "Next track",
                        tint = tokens.onBackground,
                        modifier = Modifier.size(34.dp)
                    )
                }
                IconButton(
                    onClick = onCycleRepeat,
                    modifier = Modifier.testTag("now_playing_repeat_btn")
                ) {
                    Icon(
                        imageVector = if (playbackState.repeatMode == RepeatModePref.ONE) {
                            Icons.Default.RepeatOne
                        } else {
                            Icons.Default.Repeat
                        },
                        contentDescription = "Cycle repeat mode",
                        tint = if (playbackState.repeatMode != RepeatModePref.OFF) tokens.primary else tokens.mutedText
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Secondary Controls: Speed, Sleep Timer, Format Badge
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = tokens.pillShape,
                    color = tokens.surfaceVariant,
                    modifier = Modifier
                        .clickable { showSpeedDialog = true }
                        .testTag("now_playing_speed_btn")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.Speed, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("${playbackState.playbackSpeed}x", style = MaterialTheme.typography.labelMedium)
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Surface(
                        shape = tokens.pillShape,
                        color = tokens.primary.copy(alpha = 0.14f),
                        modifier = Modifier
                            .clickable { onOpenLyrics(song.id) }
                            .testTag("now_playing_lyrics_btn")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.Lyrics, contentDescription = null, modifier = Modifier.size(16.dp), tint = tokens.primary)
                            Spacer(modifier = Modifier.width(5.dp))
                            Text("Lyrics", style = MaterialTheme.typography.labelMedium, color = tokens.primary)
                        }
                    }
                    Surface(
                        shape = tokens.pillShape,
                        color = tokens.accent.copy(alpha = 0.14f),
                        modifier = Modifier
                            .clickable { onQuickJournal(song) }
                            .testTag("now_playing_journal_btn")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.EditNote, contentDescription = null, modifier = Modifier.size(16.dp), tint = tokens.accent)
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Journal", style = MaterialTheme.typography.labelMedium, color = tokens.accent)
                        }
                    }
                }

                Surface(
                    shape = tokens.pillShape,
                    color = if (playbackState.sleepTimerRemainingMs != null) {
                        tokens.primary.copy(alpha = 0.22f)
                    } else {
                        tokens.surfaceVariant
                    },
                    modifier = Modifier
                        .clickable { showTimerDialog = true }
                        .testTag("now_playing_timer_btn")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.Timer, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = playbackState.sleepTimerRemainingMs?.let {
                                FormatUtils.formatDuration(it)
                            } ?: "Timer",
                            style = MaterialTheme.typography.labelMedium
                        )
                    }
                }
            }
        }
    }

    if (showQueueSheet) {
        ModalBottomSheet(
            onDismissRequest = { showQueueSheet = false },
            containerColor = tokens.surface,
            contentColor = tokens.onSurface
        ) {
            Column(modifier = Modifier.padding(bottom = 24.dp)) {
                Text(
                    text = "Playback Queue (${playbackState.queue.size})",
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp)
                )
                LazyColumn(modifier = Modifier.height(340.dp)) {
                    itemsIndexed(playbackState.queue) { index, qSong ->
                        val active = index == playbackState.currentIndex
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(if (active) tokens.primary.copy(alpha = 0.12f) else Color.Transparent)
                                .clickable { onJumpToQueueIndex(index) }
                                .padding(horizontal = 20.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${index + 1}",
                                style = MaterialTheme.typography.labelMedium,
                                color = if (active) tokens.primary else tokens.mutedText,
                                modifier = Modifier.width(28.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    qSong.title,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = if (active) tokens.primary else tokens.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    qSong.artist,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = tokens.mutedText,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            IconButton(onClick = { onRemoveFromQueue(index) }) {
                                Icon(Icons.Default.Close, contentDescription = "Remove from queue")
                            }
                        }
                    }
                }
            }
        }
    }

    if (showSpeedDialog) {
        val speeds = listOf(0.75f, 1.0f, 1.15f, 1.25f, 1.5f, 2.0f)
        AlertDialog(
            onDismissRequest = { showSpeedDialog = false },
            title = { Text("Playback Speed") },
            text = {
                Column {
                    speeds.forEach { spd ->
                        TextButton(
                            onClick = {
                                onSetSpeed(spd)
                                showSpeedDialog = false
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(if (spd == playbackState.playbackSpeed) "✓ ${spd}x" else "${spd}x")
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showSpeedDialog = false }) { Text("Close") }
            }
        )
    }

    if (showTimerDialog) {
        val presets = listOf(10, 15, 30, 45, 60)
        AlertDialog(
            onDismissRequest = { showTimerDialog = false },
            title = { Text("Sleep Timer") },
            text = {
                Column {
                    presets.forEach { mins ->
                        TextButton(
                            onClick = {
                                onStartSleepTimer(mins)
                                showTimerDialog = false
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("$mins minutes")
                        }
                    }
                    if (playbackState.sleepTimerRemainingMs != null) {
                        TextButton(
                            onClick = {
                                onCancelSleepTimer()
                                showTimerDialog = false
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Turn Off Timer", color = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showTimerDialog = false }) { Text("Close") }
            }
        )
    }

    if (showGenreDialog && song != null) {
        AddGenresDialog(
            title = "Add Genres",
            subtitle = "${song.title} · ${song.artist}",
            initialSelectedGenres = song.genres,
            allExistingGenres = allGenres,
            onCreateCustomGenre = onCreateCustomGenre,
            onSave = { names, _ -> onSaveSongGenres(song.id, names) },
            onDismiss = { showGenreDialog = false }
        )
    }

    if (showTagDialog && song != null) {
        TagPickerDialog(
            song = song,
            allTags = allTags,
            onToggleTag = { tagName -> onToggleTag(song.id, tagName) },
            onDismiss = { showTagDialog = false }
        )
    }

    if (showPlaylistDialog && song != null) {
        PlaylistPickerDialog(
            song = song,
            manualPlaylists = manualPlaylists,
            onSelectPlaylist = { plId -> onAddToPlaylist(plId, song.id) },
            onCreateNewPlaylist = { name -> onCreatePlaylistAndAdd(name, song.id) },
            onDismiss = { showPlaylistDialog = false }
        )
    }

    if (showStyleDialog) {
        AlertDialog(
            onDismissRequest = { showStyleDialog = false },
            title = { Text("Now Playing Layout") },
            text = {
                Column {
                    TextButton(
                        onClick = {
                            onChangeStyleOverride(null)
                            showStyleDialog = false
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(if (styleOverride == null) "✓ Theme Default (${tokens.config.nowPlayingStyle.label})" else "Theme Default (${tokens.config.nowPlayingStyle.label})")
                    }
                    NowPlayingStyle.entries.forEach { st ->
                        TextButton(
                            onClick = {
                                onChangeStyleOverride(st)
                                showStyleDialog = false
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(if (styleOverride == st) "✓ ${st.label}" else st.label)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showStyleDialog = false }) { Text("Close") }
            }
        )
    }
}

@Composable
private fun CassetteDeckVisualizer(
    song: Song,
    isPlaying: Boolean,
    positionMs: Long,
    durationMs: Long
) {
    val tokens = LocalPersonalThemeTokens.current
    val inf = rememberInfiniteTransition(label = "cassette_spin")
    val reelAngle by inf.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(2400, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "reel_angle"
    )
    val activeAngle = if (isPlaying) reelAngle else 0f

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        shape = RoundedCornerShape(14.dp),
        color = tokens.surface,
        border = BorderStroke(2.dp, tokens.secondary.copy(alpha = 0.65f)),
        shadowElevation = 6.dp
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Cassette Label Strip
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(6.dp),
                color = tokens.primary
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "TYPE II · ${song.audioFormat}",
                        style = MaterialTheme.typography.labelSmall,
                        color = tokens.onPrimary,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = song.title,
                        style = MaterialTheme.typography.labelLarge,
                        color = tokens.onPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(start = 12.dp)
                    )
                }
            }

            // Tape Window with dual spinning reels
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(120.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(tokens.background)
                    .border(1.5.dp, tokens.secondary.copy(alpha = 0.45f), RoundedCornerShape(10.dp)),
                contentAlignment = Alignment.Center
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 26.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CassetteReel(angle = activeAngle, accent = tokens.primary, ring = tokens.secondary)
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = if (isPlaying) "PLAY ►" else "PAUSE ❚❚",
                            style = MaterialTheme.typography.labelSmall,
                            color = tokens.accent
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = FormatUtils.formatDuration(positionMs),
                            style = MaterialTheme.typography.titleMedium,
                            color = tokens.onBackground
                        )
                        val pct = if (durationMs > 0L) ((positionMs * 100) / durationMs).toInt() else 0
                        Text(
                            text = "$pct% TAPE",
                            style = MaterialTheme.typography.labelSmall,
                            color = tokens.mutedText
                        )
                    }
                    CassetteReel(angle = activeAngle, accent = tokens.primary, ring = tokens.secondary)
                }
            }

            // Bottom trapezoid detail + mini art thumbnail
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                ArtworkImage(artworkPath = song.artworkPath, title = song.title, size = 44.dp)
                Text(
                    text = song.album,
                    style = MaterialTheme.typography.labelMedium,
                    color = tokens.mutedText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 12.dp)
                )
                Text(
                    text = "STEREO",
                    style = MaterialTheme.typography.labelSmall,
                    color = tokens.secondary,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
private fun CassetteReel(angle: Float, accent: Color, ring: Color) {
    Canvas(
        modifier = Modifier
            .size(56.dp)
            .rotate(angle)
    ) {
        val r = size.minDimension / 2f
        drawCircle(color = ring.copy(alpha = 0.28f), radius = r, style = Stroke(width = 4f))
        drawCircle(color = accent, radius = r * 0.42f, style = Stroke(width = 4f))
        for (i in 0 until 6) {
            val rad = Math.toRadians((i * 60).toDouble())
            val start = Offset(
                center.x + (r * 0.45f * kotlin.math.cos(rad)).toFloat(),
                center.y + (r * 0.45f * kotlin.math.sin(rad)).toFloat()
            )
            val end = Offset(
                center.x + (r * 0.85f * kotlin.math.cos(rad)).toFloat(),
                center.y + (r * 0.85f * kotlin.math.sin(rad)).toFloat()
            )
            drawLine(color = ring, start = start, end = end, strokeWidth = 4f, cap = StrokeCap.Round)
        }
    }
}

@Composable
private fun VinylDiscVisualizer(song: Song, isPlaying: Boolean) {
    val tokens = LocalPersonalThemeTokens.current
    Box(
        modifier = Modifier.size(276.dp),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clip(CircleShape)
                .background(tokens.surface)
                .border(3.dp, tokens.primary.copy(alpha = 0.5f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            ArtworkImage(
                artworkPath = song.artworkPath,
                title = song.title,
                size = 216.dp,
                spinWhenPlaying = true,
                isPlaying = isPlaying,
                overrideShape = CircleShape
            )
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(tokens.background)
                    .border(2.dp, tokens.primary, CircleShape)
            )
        }
    }
}

@Composable
private fun BrutalistPosterVisualizer(song: Song, isPlaying: Boolean) {
    val tokens = LocalPersonalThemeTokens.current
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(276.dp)
            .border(3.dp, tokens.primary)
            .background(tokens.surface)
            .padding(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxSize(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ArtworkImage(
                artworkPath = song.artworkPath,
                title = song.title,
                size = 180.dp,
                overrideShape = RoundedCornerShape(0.dp)
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Box(
                    modifier = Modifier
                        .background(tokens.primary)
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = if (isPlaying) "LIVE // ON" else "PAUSED",
                        style = MaterialTheme.typography.labelSmall,
                        color = tokens.onPrimary,
                        fontWeight = FontWeight.Bold
                    )
                }
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = song.audioFormat,
                    style = MaterialTheme.typography.headlineMedium,
                    color = tokens.accent
                )
                Text(
                    text = if (song.year > 0) "${song.year}" else song.genres.firstOrNull()?.name ?: song.audioFormat,
                    style = MaterialTheme.typography.bodySmall,
                    color = tokens.mutedText,
                    maxLines = 2
                )
            }
        }
    }
}

@Composable
private fun ElectricPlaygroundVisualizer(song: Song, isPlaying: Boolean) {
    val tokens = LocalPersonalThemeTokens.current
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(280.dp)
            .background(tokens.accent.copy(alpha = 0.14f), RoundedCornerShape(22.dp))
            .border(2.5.dp, tokens.primary, RoundedCornerShape(22.dp))
            .padding(16.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.SpaceBetween,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = tokens.pillShape,
                    color = tokens.primary
                ) {
                    Text(
                        text = if (isPlaying) "ON AIR" else "STANDBY",
                        style = MaterialTheme.typography.labelSmall,
                        color = tokens.onPrimary,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
                Surface(
                    shape = tokens.pillShape,
                    color = tokens.secondary.copy(alpha = 0.25f)
                ) {
                    Text(
                        text = song.audioFormat,
                        style = MaterialTheme.typography.labelSmall,
                        color = tokens.onBackground,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }
            ArtworkImage(
                artworkPath = song.artworkPath,
                title = song.title,
                size = 180.dp,
                spinWhenPlaying = false,
                isPlaying = isPlaying,
                overrideShape = RoundedCornerShape(18.dp)
            )
            Text(
                text = song.album,
                style = MaterialTheme.typography.labelMedium,
                color = tokens.primary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun MinimalCleanVisualizer(song: Song, isPlaying: Boolean) {
    val tokens = LocalPersonalThemeTokens.current
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = Modifier.padding(12.dp)
    ) {
        ArtworkImage(
            artworkPath = song.artworkPath,
            title = song.title,
            size = 248.dp,
            spinWhenPlaying = false,
            isPlaying = isPlaying,
            overrideShape = RoundedCornerShape(6.dp)
        )
        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = "${song.audioFormat} · ${if (song.year > 0) song.year else "Local"}",
            style = MaterialTheme.typography.labelSmall,
            color = tokens.mutedText
        )
    }
}

@Composable
private fun ImmersiveArtworkVisualizer(song: Song, isPlaying: Boolean) {
    val tokens = LocalPersonalThemeTokens.current
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(296.dp)
            .clip(RoundedCornerShape(24.dp))
            .background(
                Brush.radialGradient(
                    listOf(
                        tokens.primary.copy(alpha = 0.28f),
                        tokens.surface
                    )
                )
            ),
        contentAlignment = Alignment.Center
    ) {
        ArtworkImage(
            artworkPath = song.artworkPath,
            title = song.title,
            size = 264.dp,
            spinWhenPlaying = false,
            isPlaying = isPlaying,
            overrideShape = RoundedCornerShape(20.dp)
        )
    }
}

