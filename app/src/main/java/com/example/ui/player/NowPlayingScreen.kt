package com.example.ui.player

import androidx.compose.animation.animateColorAsState
import androidx.core.net.toUri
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
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.ClearAll
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Lyrics
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material.icons.filled.Style
import androidx.compose.material.icons.filled.Tag
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Wallpaper
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import coil.request.ImageRequest
import coil.size.Precision
import com.example.core.FormatUtils
import com.example.data.database.entity.GenreEntity
import com.example.data.database.entity.SavedQueueEntity
import com.example.data.database.entity.TagEntity
import com.example.data.model.PlaylistModel
import com.example.data.model.RepeatModePref
import com.example.data.model.Song
import com.example.playback.PlaybackProgress
import com.example.playback.PlaybackUiState
import com.example.playback.SmartShuffleMode
import com.example.themes.NowPlayingStyle
import com.example.themes.PlaybackControlStyle
import com.example.ui.components.AddGenresDialog
import com.example.ui.components.AddSongsToQueueDialog
import com.example.ui.components.ArtworkImage
import com.example.ui.components.CompactRatingControl
import com.example.ui.components.DragReorderHandle
import com.example.ui.components.PlaylistPickerDialog
import com.example.ui.components.SmartShuffleModeChip
import com.example.ui.components.SmartShuffleModeSheet
import com.example.ui.components.TagPickerDialog
import com.example.ui.components.rememberReorderableLazyListState
import com.example.ui.components.reorderableItemModifier
import com.example.ui.theme.LocalPersonalThemeTokens
import kotlinx.coroutines.flow.StateFlow
import java.io.File

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun NowPlayingScreen(
    playbackState: PlaybackUiState,
    progressFlow: StateFlow<PlaybackProgress>,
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
    artworkBackgroundEnabled: Boolean = false,
    onToggleArtworkBackground: (Boolean) -> Unit = {},
    onToggleFavorite: (Long) -> Unit = {},
    onSetRating: (Long, Int) -> Unit = { _, _ -> },
    allAvailableSongs: List<Song> = emptyList(),
    onMoveQueueItem: (Int, Int) -> Unit = { _, _ -> },
    onClearUpcomingQueue: () -> Unit = {},
    onAddSongsToQueue: (List<Song>) -> Unit = {},
    savedQueues: List<SavedQueueEntity> = emptyList(),
    onSaveCurrentQueue: (String) -> Unit = {},
    onLoadSavedQueue: (SavedQueueEntity) -> Unit = {},
    onAppendSavedQueue: (SavedQueueEntity) -> Unit = {},
    onDeleteSavedQueue: (Long) -> Unit = {},
    onOpenEqualizer: () -> Unit = {},
    onSetSmartShuffleMode: (SmartShuffleMode) -> Unit = {},
    onOpenGenre: (Long) -> Unit = {},
    onOpenTag: (String) -> Unit = {},
    onOpenArtist: (String) -> Unit = {},
    onOpenAlbum: (String, String) -> Unit = { _, _ -> },
    onUndoClearQueue: () -> Unit = {}
) {
    val baseTokens = LocalPersonalThemeTokens.current
    val context = LocalContext.current
    val song = playbackState.currentSong
    val artworkPath = song?.artworkPath?.takeIf { it.isNotBlank() }
    val isArtworkBackdropActive = artworkBackgroundEnabled && artworkPath != null

    var extractedPalette by remember(artworkPath, artworkBackgroundEnabled) {
        mutableStateOf<ArtworkPaletteColors?>(null)
    }
    LaunchedEffect(artworkPath, artworkBackgroundEnabled) {
        extractedPalette = if (artworkBackgroundEnabled && artworkPath != null) {
            ArtworkPaletteHelper.extractPalette(context, artworkPath)
        } else {
            null
        }
    }

    val topScrimColor by animateColorAsState(
        targetValue = extractedPalette?.topScrim ?: Color(0xB80E1118),
        animationSpec = tween(280),
        label = "np_top_scrim"
    )
    val bottomScrimColor by animateColorAsState(
        targetValue = extractedPalette?.bottomScrim ?: Color(0xE80A0C12),
        animationSpec = tween(280),
        label = "np_bottom_scrim"
    )
    val animatedAccent by animateColorAsState(
        targetValue = extractedPalette?.accentColor ?: baseTokens.primary,
        animationSpec = tween(280),
        label = "np_backdrop_accent"
    )

    val effectiveTokens = remember(isArtworkBackdropActive, baseTokens, animatedAccent) {
        if (isArtworkBackdropActive) {
            baseTokens.copy(
                primary = animatedAccent,
                onPrimary = Color(0xFF0A0C12),
                onBackground = Color(0xFFF8FAFC),
                onSurface = Color(0xFFF8FAFC),
                mutedText = Color(0xFFCBD5E1),
                surface = Color(0xFF151923).copy(alpha = 0.84f),
                surfaceVariant = Color(0xFF212736).copy(alpha = 0.78f),
                cardBorderColor = Color.White.copy(alpha = 0.16f)
            )
        } else {
            baseTokens
        }
    }

    val activeStyle = styleOverride ?: baseTokens.config.nowPlayingStyle

    var showQueueSheet by remember { mutableStateOf(false) }
    var showAddToQueueDialog by remember { mutableStateOf(false) }
    var showSaveQueueDialog by remember { mutableStateOf(false) }
    var saveQueueNameInput by remember { mutableStateOf("") }
    var showSavedQueuesSection by remember { mutableStateOf(false) }
    var showSpeedDialog by remember { mutableStateOf(false) }
    var showTimerDialog by remember { mutableStateOf(false) }
    var showTagDialog by remember { mutableStateOf(false) }
    var showGenreDialog by remember { mutableStateOf(false) }
    var showPlaylistDialog by remember { mutableStateOf(false) }
    var showStyleDialog by remember { mutableStateOf(false) }
    var showSmartShuffleSheet by remember { mutableStateOf(false) }

    val defaultBgBrush = remember(baseTokens.primary, baseTokens.background) {
        Brush.verticalGradient(
            listOf(
                baseTokens.primary.copy(alpha = 0.22f),
                baseTokens.background,
                baseTokens.background
            )
        )
    }
    val backdropRequest = remember(artworkPath, artworkBackgroundEnabled, context) {
        if (artworkBackgroundEnabled && artworkPath != null) {
            val data: Any = if (artworkPath.startsWith("content://")) artworkPath.toUri() else File(artworkPath)
            ImageRequest.Builder(context)
                .data(data)
                .size(360)
                .precision(Precision.INEXACT)
                .allowRgb565(true)
                .crossfade(false)
                .build()
        } else {
            null
        }
    }
    val scrimBrush = remember(topScrimColor, bottomScrimColor) {
        Brush.verticalGradient(listOf(topScrimColor, bottomScrimColor, bottomScrimColor))
    }

    CompositionLocalProvider(LocalPersonalThemeTokens provides effectiveTokens) {
        val tokens = LocalPersonalThemeTokens.current
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(baseTokens.background)
        ) {
            if (backdropRequest != null) {
                AsyncImage(
                    model = backdropRequest,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            scaleX = 1.18f
                            scaleY = 1.18f
                        }
                        .blur(28.dp)
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(scrimBrush)
                )
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(defaultBgBrush)
                )
            }

            Column(
                modifier = Modifier
                    .fillMaxSize()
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
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(horizontal = 4.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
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
                            onClick = onOpenEqualizer,
                            modifier = Modifier.testTag("now_playing_equalizer_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Default.GraphicEq,
                                contentDescription = "Open Equalizer",
                                tint = tokens.onBackground
                            )
                        }
                        IconButton(
                            onClick = { onToggleArtworkBackground(!artworkBackgroundEnabled) },
                            modifier = Modifier.testTag("now_playing_artwork_bg_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Wallpaper,
                                contentDescription = if (artworkBackgroundEnabled) {
                                    "Disable artwork backdrop"
                                } else {
                                    "Enable artwork backdrop"
                                },
                                tint = if (artworkBackgroundEnabled) tokens.primary else tokens.onBackground
                            )
                        }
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
                                imageVector = Icons.AutoMirrored.Filled.QueueMusic,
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
                    progressFlow = progressFlow,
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
                    val primaryArtistLink = remember(song.id, song.artist, song.artistCredits) {
                        song.artistCredits.firstOrNull { it.name.isNotBlank() }?.name
                            ?: song.artist.trim()
                    }
                    val albumArtistKey = remember(song.id, song.albumArtist, primaryArtistLink) {
                        song.albumArtist.ifBlank { primaryArtistLink }
                    }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = song.artist.ifBlank { "Unknown Artist" },
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (primaryArtistLink.isNotBlank()) tokens.primary else tokens.mutedText,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .clip(tokens.pillShape)
                                .clickable(enabled = primaryArtistLink.isNotBlank()) {
                                    onOpenArtist(primaryArtistLink)
                                }
                                .padding(horizontal = 2.dp, vertical = 4.dp)
                                .testTag("now_playing_artist_link")
                        )
                        if (song.album.isNotBlank()) {
                            Text(
                                text = "·",
                                style = MaterialTheme.typography.bodyMedium,
                                color = tokens.mutedText,
                                modifier = Modifier.padding(vertical = 4.dp)
                            )
                            Text(
                                text = song.album,
                                style = MaterialTheme.typography.bodyMedium,
                                color = tokens.mutedText,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier
                                    .clip(tokens.pillShape)
                                    .clickable {
                                        onOpenAlbum(song.album, albumArtistKey)
                                    }
                                    .padding(horizontal = 2.dp, vertical = 4.dp)
                                    .testTag("now_playing_album_link")
                            )
                        }
                    }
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
                    Icon(Icons.AutoMirrored.Filled.PlaylistAdd, contentDescription = "Add to playlist", tint = tokens.onBackground)
                }
            }

            // Compact 10-Point Rating Control
            CompactRatingControl(
                rating = song.rating,
                onSetRating = { next -> onSetRating(song.id, next) },
                testTagPrefix = "now_playing_rating",
                songResetKey = song.id,
                labelWhenExpanded = "Rate track (1–10)"
            )

            Spacer(modifier = Modifier.height(6.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                song.genres.forEach { genre ->
                    val gColor = Color(genre.colorHex.toInt())
                    Row(
                        modifier = Modifier
                            .defaultMinSize(minHeight = 32.dp)
                            .clip(tokens.pillShape)
                            .background(gColor.copy(alpha = 0.10f))
                            .border(1.dp, gColor.copy(alpha = 0.65f), tokens.pillShape)
                            .clickable { onOpenGenre(genre.id) }
                            .padding(horizontal = 10.dp, vertical = 5.dp)
                            .testTag("now_playing_genre_chip_${genre.id}"),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(genre.name, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Medium)
                        Spacer(modifier = Modifier.width(3.dp))
                        Icon(
                            Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = "Open ${genre.name} genre",
                            modifier = Modifier.size(14.dp),
                            tint = tokens.mutedText
                        )
                    }
                }
                song.tags.forEach { tag ->
                    val tColor = Color(tag.colorHex.toInt())
                    Row(
                        modifier = Modifier
                            .defaultMinSize(minHeight = 32.dp)
                            .clip(tokens.pillShape)
                            .background(tColor.copy(alpha = 0.22f))
                            .clickable { onOpenTag(tag.name) }
                            .padding(horizontal = 10.dp, vertical = 5.dp)
                            .testTag("now_playing_tag_chip_${tag.name}"),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("#${tag.name}", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Medium)
                        Spacer(modifier = Modifier.width(3.dp))
                        Icon(
                            Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = "Open #${tag.name} tag",
                            modifier = Modifier.size(14.dp),
                            tint = tokens.mutedText
                        )
                    }
                }
                Row(
                    modifier = Modifier
                        .defaultMinSize(minHeight = 32.dp)
                        .clip(tokens.pillShape)
                        .background(tokens.surfaceVariant)
                        .clickable { showGenreDialog = true }
                        .padding(horizontal = 10.dp, vertical = 5.dp)
                        .testTag("now_playing_add_genre_chip"),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(13.dp), tint = tokens.primary)
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        if (song.genres.isEmpty()) "Add Genres" else "Edit Genres",
                        style = MaterialTheme.typography.labelSmall,
                        color = tokens.primary
                    )
                }
                Row(
                    modifier = Modifier
                        .defaultMinSize(minHeight = 32.dp)
                        .clip(tokens.pillShape)
                        .background(tokens.surfaceVariant)
                        .clickable { showTagDialog = true }
                        .padding(horizontal = 10.dp, vertical = 5.dp)
                        .testTag("now_playing_edit_tag_chip"),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Default.Tag, contentDescription = null, modifier = Modifier.size(13.dp), tint = tokens.primary)
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        if (song.tags.isEmpty()) "Add Tags" else "Edit Tags",
                        style = MaterialTheme.typography.labelSmall,
                        color = tokens.primary
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Scrubber isolated into leaf composable so 250ms ticks do not recompose NowPlayingScreen
            NowPlayingScrubber(
                progressFlow = progressFlow,
                fallbackDurationMs = playbackState.durationMs,
                onSeekTo = onSeekTo
            )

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

                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    SmartShuffleModeChip(
                        mode = playbackState.smartShuffleMode,
                        onClick = { showSmartShuffleSheet = true },
                        modifier = Modifier.testTag("now_playing_smart_shuffle_chip")
                    )
                }
            }
        }
        }

        val dialogTokens = tokens

    if (showQueueSheet) {
        val queueListState = rememberLazyListState()
        val reorderState = rememberReorderableLazyListState(listState = queueListState, headerItemCount = 0)
        val displayedQueueEntries = remember(
            playbackState.queue,
            playbackState.shuffleEnabled,
            playbackState.orderedQueueIndices
        ) {
            val indices = if (playbackState.shuffleEnabled &&
                playbackState.orderedQueueIndices.size == playbackState.queue.size
            ) {
                playbackState.orderedQueueIndices
            } else {
                playbackState.queue.indices.toList()
            }
            indices.mapNotNull { origIdx ->
                playbackState.queue.getOrNull(origIdx)?.let { origIdx to it }
            }
        }
        val curDisplayPos = remember(displayedQueueEntries, playbackState.currentIndex) {
            displayedQueueEntries.indexOfFirst { it.first == playbackState.currentIndex }
                .coerceAtLeast(0)
        }
        val remainingDurationMs = remember(displayedQueueEntries, curDisplayPos) {
            displayedQueueEntries.drop(curDisplayPos).sumOf { it.second.durationMs.coerceAtLeast(0L) }
        }
        val canClearQueue = playbackState.queue.size > 1
        ModalBottomSheet(
            onDismissRequest = { showQueueSheet = false },
            containerColor = tokens.surface,
            contentColor = tokens.onSurface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 20.dp)
                    .testTag("queue_bottom_sheet")
            ) {
                // Clean two-tier queue header: Title & counts on top, comfortable scrollable actions below
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Playback Queue",
                                style = MaterialTheme.typography.titleLarge
                            )
                            Text(
                                text = buildString {
                                    append("${playbackState.queue.size} track(s)")
                                    append(" · ${FormatUtils.formatDuration(remainingDurationMs)} left")
                                    if (playbackState.shuffleEnabled) {
                                        append(" · ${playbackState.smartShuffleMode.label}")
                                    }
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = tokens.mutedText,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Surface(
                            shape = tokens.pillShape,
                            color = tokens.surfaceVariant
                        ) {
                            Text(
                                text = playbackState.playbackSource,
                                style = MaterialTheme.typography.labelSmall,
                                color = tokens.primary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                            )
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedButton(
                            onClick = { showSmartShuffleSheet = true },
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            shape = tokens.pillShape,
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("queue_smart_shuffle_mode_btn")
                        ) {
                            Icon(Icons.Default.Shuffle, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(playbackState.smartShuffleMode.label.substringBefore(' '))
                        }
                        if (playbackState.queue.isNotEmpty()) {
                            OutlinedButton(
                                onClick = {
                                    saveQueueNameInput = ""
                                    showSaveQueueDialog = true
                                },
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                shape = tokens.pillShape,
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("queue_save_btn")
                            ) {
                                Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Save")
                            }
                        }
                        if (allAvailableSongs.isNotEmpty()) {
                            OutlinedButton(
                                onClick = { showAddToQueueDialog = true },
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                shape = tokens.pillShape,
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("queue_add_songs_btn")
                            ) {
                                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Add")
                            }
                        }
                        OutlinedButton(
                            onClick = onClearUpcomingQueue,
                            enabled = canClearQueue,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            shape = tokens.pillShape,
                            colors = ButtonDefaults.outlinedButtonColors(
                                contentColor = MaterialTheme.colorScheme.error
                            ),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("queue_clear_upcoming_btn")
                        ) {
                            Icon(Icons.Default.ClearAll, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Clear Queue")
                        }
                    }
                }

                if (playbackState.canUndoClearQueue) {
                    Surface(
                        shape = tokens.cardShape,
                        color = tokens.primary.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, tokens.primary.copy(alpha = 0.35f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 4.dp)
                            .testTag("queue_undo_clear_banner")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Cleared ${playbackState.clearedQueueTrackCount} track(s) · keeping current song",
                                style = MaterialTheme.typography.bodySmall,
                                color = tokens.onSurface,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(
                                onClick = onUndoClearQueue,
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("queue_undo_clear_btn")
                            ) {
                                Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Undo")
                            }
                        }
                    }
                }

                // Highlighted Now Playing Anchor Card
                playbackState.currentSong?.let { activeTrack ->
                    Surface(
                        shape = tokens.cardShape,
                        color = tokens.primary.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, tokens.primary.copy(alpha = 0.38f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 6.dp)
                            .testTag("queue_now_playing_card")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            ArtworkImage(
                                artworkPath = activeTrack.artworkPath,
                                title = activeTrack.title,
                                size = 46.dp
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.GraphicEq,
                                        contentDescription = null,
                                        tint = tokens.primary,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Text(
                                        text = if (playbackState.isPlaying) {
                                            "NOW PLAYING · #${curDisplayPos + 1} OF ${displayedQueueEntries.size.coerceAtLeast(1)}"
                                        } else {
                                            "PAUSED · #${curDisplayPos + 1} OF ${displayedQueueEntries.size.coerceAtLeast(1)}"
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = tokens.primary
                                    )
                                }
                                Text(
                                    text = activeTrack.title,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${activeTrack.artist} · ${FormatUtils.formatDuration(activeTrack.durationMs)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = tokens.mutedText,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            IconButton(
                                onClick = onTogglePlayPause,
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("queue_now_playing_toggle_btn")
                            ) {
                                Icon(
                                    imageVector = if (playbackState.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                    contentDescription = if (playbackState.isPlaying) "Pause" else "Play",
                                    tint = tokens.primary
                                )
                            }
                        }
                    }
                }

                // Saved Queues quick toggle bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 48.dp)
                        .clickable { showSavedQueuesSection = !showSavedQueuesSection }
                        .padding(horizontal = 20.dp, vertical = 6.dp)
                        .testTag("queue_saved_toggle_row"),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Saved Queues (${savedQueues.size})",
                        style = MaterialTheme.typography.labelLarge,
                        color = tokens.primary
                    )
                    Text(
                        text = if (showSavedQueuesSection) "Hide" else "Browse",
                        style = MaterialTheme.typography.labelMedium,
                        color = tokens.mutedText
                    )
                }

                if (showSavedQueuesSection) {
                    if (savedQueues.isEmpty()) {
                        Text(
                            text = "No saved queues yet. Tap Save to store this queue offline.",
                            style = MaterialTheme.typography.bodySmall,
                            color = tokens.mutedText,
                            modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp)
                        )
                    } else {
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(160.dp)
                                .padding(horizontal = 12.dp)
                        ) {
                            itemsIndexed(
                                items = savedQueues,
                                key = { _, sq -> "saved_q_${sq.id}" }
                            ) { _, savedQueue ->
                                val trackCount = remember(savedQueue.songIdsCsv) {
                                    savedQueue.songIdsCsv.split(',').count { it.isNotBlank() }
                                }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 8.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = savedQueue.name,
                                            style = MaterialTheme.typography.titleSmall,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "$trackCount tracks · ${savedQueue.sourceLabel}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = tokens.mutedText,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    TextButton(
                                        onClick = {
                                            onLoadSavedQueue(savedQueue)
                                            showSavedQueuesSection = false
                                        },
                                        modifier = Modifier.testTag("saved_queue_load_${savedQueue.id}")
                                    ) { Text("Load") }
                                    TextButton(
                                        onClick = { onAppendSavedQueue(savedQueue) },
                                        modifier = Modifier.testTag("saved_queue_append_${savedQueue.id}")
                                    ) { Text("+Queue") }
                                    IconButton(
                                        onClick = { onDeleteSavedQueue(savedQueue.id) },
                                        modifier = Modifier.testTag("saved_queue_delete_${savedQueue.id}")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Delete,
                                            contentDescription = "Delete saved queue ${savedQueue.name}",
                                            tint = tokens.mutedText
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                val upcomingAfterCurrent = (displayedQueueEntries.size - 1 - curDisplayPos).coerceAtLeast(0)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (playbackState.shuffleEnabled) {
                            "Shuffled Queue · $upcomingAfterCurrent up next"
                        } else {
                            "Queue Order · $upcomingAfterCurrent up next"
                        },
                        style = MaterialTheme.typography.labelLarge,
                        color = tokens.mutedText
                    )
                    if (!playbackState.shuffleEnabled && displayedQueueEntries.size > 1) {
                        Text(
                            text = "Hold ≡ to reorder",
                            style = MaterialTheme.typography.labelSmall,
                            color = tokens.mutedText
                        )
                    }
                }

                if (displayedQueueEntries.size <= 1) {
                    Surface(
                        shape = tokens.cardShape,
                        color = tokens.surfaceVariant.copy(alpha = 0.6f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 8.dp)
                            .testTag("queue_only_current_empty_card")
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "No other tracks in queue",
                                style = MaterialTheme.typography.titleSmall
                            )
                            Text(
                                text = "The active song will finish uninterrupted. Use + Add or swipe tracks in Library to queue more.",
                                style = MaterialTheme.typography.bodySmall,
                                color = tokens.mutedText
                            )
                        }
                    }
                } else {
                    LazyColumn(
                        state = queueListState,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 180.dp, max = 330.dp)
                    ) {
                        itemsIndexed(
                            items = displayedQueueEntries,
                            key = { _, (origIdx, qSong) -> "${origIdx}_${qSong.id}" },
                            contentType = { _, _ -> "queue_song" }
                        ) { displayPos, (origIdx, qSong) ->
                            val active = origIdx == playbackState.currentIndex
                            val itemKey = "${origIdx}_${qSong.id}"
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .then(
                                        if (!playbackState.shuffleEnabled) {
                                            Modifier.reorderableItemModifier(reorderState, itemKey)
                                        } else {
                                            Modifier
                                        }
                                    )
                                    .background(if (active) tokens.primary.copy(alpha = 0.12f) else tokens.surface)
                                    .clickable { onJumpToQueueIndex(origIdx) }
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (!playbackState.shuffleEnabled) {
                                    DragReorderHandle(
                                        state = reorderState,
                                        itemKey = itemKey,
                                        index = origIdx,
                                        itemCount = playbackState.queue.size,
                                        onMove = onMoveQueueItem,
                                        contentDescription = "Drag to reorder ${qSong.title}",
                                        testTag = "queue_drag_handle_$origIdx"
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Default.Shuffle,
                                        contentDescription = null,
                                        tint = if (active) tokens.primary else tokens.mutedText,
                                        modifier = Modifier
                                            .padding(horizontal = 8.dp)
                                            .size(16.dp)
                                    )
                                }
                                Text(
                                    text = "${displayPos + 1}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (active) tokens.primary else tokens.mutedText,
                                    modifier = Modifier.width(24.dp)
                                )
                                ArtworkImage(
                                    artworkPath = qSong.artworkPath,
                                    title = qSong.title,
                                    size = 38.dp
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = qSong.title,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                                        color = if (active) tokens.primary else tokens.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${qSong.artist} · ${FormatUtils.formatDuration(qSong.durationMs)}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = tokens.mutedText,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                if (!active) {
                                    IconButton(
                                        onClick = { onRemoveFromQueue(origIdx) },
                                        modifier = Modifier
                                            .size(48.dp)
                                            .testTag("queue_remove_$origIdx")
                                    ) {
                                        Icon(
                                            Icons.Default.Close,
                                            contentDescription = "Remove ${qSong.title} from queue",
                                            tint = tokens.mutedText
                                        )
                                    }
                                } else {
                                    Icon(
                                        imageVector = Icons.Default.GraphicEq,
                                        contentDescription = "Currently active track",
                                        tint = tokens.primary,
                                        modifier = Modifier.padding(horizontal = 12.dp).size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showSaveQueueDialog) {
        AlertDialog(
            onDismissRequest = { showSaveQueueDialog = false },
            title = { Text("Save Current Queue") },
            text = {
                OutlinedTextField(
                    value = saveQueueNameInput,
                    onValueChange = { saveQueueNameInput = it },
                    label = { Text("Queue Name") },
                    placeholder = { Text("e.g. Late Night Walk") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("save_queue_name_input")
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onSaveCurrentQueue(saveQueueNameInput.ifBlank { "Saved Queue" })
                        showSaveQueueDialog = false
                        showSavedQueuesSection = true
                    },
                    modifier = Modifier.testTag("confirm_save_queue_btn")
                ) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { showSaveQueueDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showAddToQueueDialog) {
        AddSongsToQueueDialog(
            allSongs = allAvailableSongs,
            onAddSongs = onAddSongsToQueue,
            onDismiss = { showAddToQueueDialog = false }
        )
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
            title = { Text("Now Playing Appearance") },
            text = {
                Column {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                            Text("Artwork Backdrop", style = MaterialTheme.typography.titleSmall)
                            Text(
                                "Blur album cover behind Now Playing controls",
                                style = MaterialTheme.typography.bodySmall,
                                color = dialogTokens.mutedText
                            )
                        }
                        Switch(
                            checked = artworkBackgroundEnabled,
                            onCheckedChange = onToggleArtworkBackground
                        )
                    }
                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                    TextButton(
                        onClick = {
                            onChangeStyleOverride(null)
                            showStyleDialog = false
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(if (styleOverride == null) "✓ Theme Default (${baseTokens.config.nowPlayingStyle.label})" else "Theme Default (${baseTokens.config.nowPlayingStyle.label})")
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

    if (showSmartShuffleSheet) {
        SmartShuffleModeSheet(
            currentMode = playbackState.smartShuffleMode,
            onSelectMode = { mode -> onSetSmartShuffleMode(mode) },
            onDismiss = { showSmartShuffleSheet = false }
        )
    }
    }
}

@Composable
private fun NowPlayingScrubber(
    progressFlow: StateFlow<PlaybackProgress>,
    fallbackDurationMs: Long,
    onSeekTo: (Long) -> Unit
) {
    val tokens = LocalPersonalThemeTokens.current
    val prog by progressFlow.collectAsStateWithLifecycle()
    val durationMs = prog.durationMs.takeIf { it > 0L } ?: fallbackDurationMs
    val maxDur = durationMs.coerceAtLeast(1L)

    var isSeeking by remember { mutableStateOf(false) }
    var sliderPos by remember { mutableFloatStateOf(0f) }

    Column(modifier = Modifier.fillMaxWidth()) {
        com.example.ui.components.SkinSlider(
            value = if (isSeeking) sliderPos else prog.positionMs.toFloat().coerceIn(0f, maxDur.toFloat()),
            onValueChange = {
                isSeeking = true
                sliderPos = it
            },
            onValueChangeFinished = {
                isSeeking = false
                onSeekTo(sliderPos.toLong())
            },
            valueRange = 0f..maxDur.toFloat(),
            modifier = Modifier.testTag("now_playing_slider")
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = FormatUtils.formatDuration(if (isSeeking) sliderPos.toLong() else prog.positionMs),
                style = MaterialTheme.typography.labelSmall,
                color = tokens.mutedText
            )
            Text(
                text = FormatUtils.formatDuration(durationMs),
                style = MaterialTheme.typography.labelSmall,
                color = tokens.mutedText
            )
        }
    }
}

@Composable
private fun CassetteDeckVisualizer(
    song: Song,
    isPlaying: Boolean,
    progressFlow: StateFlow<PlaybackProgress>,
    durationMs: Long
) {
    val tokens = LocalPersonalThemeTokens.current
    val spinReels = isPlaying &&
        !tokens.motionConfig.reducedMotion &&
        tokens.motionConfig.cassetteReelSpinEnabled
    val activeAngle: Float = if (spinReels) {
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
        reelAngle
    } else {
        0f
    }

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
                        CassetteTimeReadout(
                            progressFlow = progressFlow,
                            fallbackDurationMs = durationMs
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
private fun CassetteTimeReadout(
    progressFlow: StateFlow<PlaybackProgress>,
    fallbackDurationMs: Long
) {
    val tokens = LocalPersonalThemeTokens.current
    val prog by progressFlow.collectAsStateWithLifecycle()
    val effectiveDuration = prog.durationMs.takeIf { it > 0L } ?: fallbackDurationMs
    Text(
        text = FormatUtils.formatDuration(prog.positionMs),
        style = MaterialTheme.typography.titleMedium,
        color = tokens.onBackground
    )
    val pct = if (effectiveDuration > 0L) ((prog.positionMs * 100) / effectiveDuration).toInt() else 0
    Text(
        text = "$pct% TAPE",
        style = MaterialTheme.typography.labelSmall,
        color = tokens.mutedText
    )
}

@Composable
private fun CassetteReel(angle: Float, accent: Color, ring: Color) {
    Canvas(
        modifier = Modifier
            .size(56.dp)
            .graphicsLayer { rotationZ = angle }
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
    val radialBrush = remember(tokens.primary, tokens.surface) {
        Brush.radialGradient(
            listOf(
                tokens.primary.copy(alpha = 0.28f),
                tokens.surface
            )
        )
    }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(296.dp)
            .clip(RoundedCornerShape(24.dp))
            .background(radialBrush),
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

