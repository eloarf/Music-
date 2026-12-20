package com.example.ui.components

import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Audiotrack
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.unit.IntOffset
import kotlinx.coroutines.launch
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import coil.request.ImageRequest
import coil.size.Precision
import com.example.core.FormatUtils
import com.example.data.model.Song
import com.example.playback.PlaybackProgress
import com.example.playback.PlaybackUiState
import com.example.themes.ArtworkPresentation
import com.example.themes.ThemeFamily
import com.example.ui.theme.LocalPersonalThemeTokens
import kotlinx.coroutines.flow.StateFlow
import java.io.File
import kotlin.math.roundToInt

@Composable
fun ThemedCard(
    modifier: Modifier = Modifier,
    containerColor: Color? = null,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    SkinThemedSurface(
        modifier = modifier,
        containerColor = containerColor,
        onClick = onClick,
        content = content
    )
}

@Composable
fun ArtworkImage(
    artworkPath: String?,
    title: String,
    modifier: Modifier = Modifier,
    size: Dp = 52.dp,
    spinWhenPlaying: Boolean = false,
    isPlaying: Boolean = false,
    overrideShape: Shape? = null
) {
    val tokens = LocalPersonalThemeTokens.current
    val shape = overrideShape ?: tokens.artworkShape
    val isTilted = tokens.config.artworkPresentation == ArtworkPresentation.TILTING_STACK && overrideShape == null
    val allowSpin = spinWhenPlaying && isPlaying &&
        !tokens.motionConfig.reducedMotion &&
        tokens.motionConfig.vinylSpinEnabled
    val context = LocalContext.current
    val targetPx = with(LocalDensity.current) { size.toPx().roundToInt().coerceIn(64, 1080) }

    val imageRequest = remember(artworkPath, targetPx, context) {
        artworkPath?.takeIf { it.isNotBlank() }?.let { path ->
            val dataModel: Any = if (path.startsWith("content://")) Uri.parse(path) else File(path)
            ImageRequest.Builder(context)
                .data(dataModel)
                .size(targetPx)
                .precision(Precision.INEXACT)
                .allowRgb565(true)
                .crossfade(false)
                .build()
        }
    }
    var hasLoadError by remember(imageRequest) { mutableStateOf(false) }

    val placeholderBrush = remember(tokens.primary, tokens.accent) {
        Brush.linearGradient(
            listOf(
                tokens.primary.copy(alpha = 0.28f),
                tokens.accent.copy(alpha = 0.28f)
            )
        )
    }

    val borderWidth = if (tokens.config.family == ThemeFamily.EXPERIMENTAL || tokens.componentStyle.cutCorners) 1.5.dp else 0.75.dp
    val borderColor = remember(tokens.cardBorderColor, tokens.onSurface) {
        tokens.cardBorderColor.copy(alpha = 0.45f)
    }

    Box(modifier = modifier.size(size)) {
        if (isTilted) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .offset(x = 3.dp, y = 3.dp)
                    .clip(shape)
                    .background(tokens.accent.copy(alpha = 0.45f))
            )
        }
        val spinModifier = if (allowSpin) {
            val infiniteTransition = rememberInfiniteTransition(label = "art_spin")
            val angle by infiniteTransition.animateFloat(
                initialValue = 0f,
                targetValue = 360f,
                animationSpec = infiniteRepeatable(
                    animation = tween(durationMillis = 12000, easing = LinearEasing),
                    repeatMode = RepeatMode.Restart
                ),
                label = "vinyl_angle"
            )
            Modifier.graphicsLayer { rotationZ = angle }
        } else {
            Modifier
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .then(spinModifier)
                .clip(shape)
                .background(placeholderBrush)
                .border(
                    width = borderWidth,
                    color = borderColor,
                    shape = shape
                ),
            contentAlignment = Alignment.Center
        ) {
            if (imageRequest != null && !hasLoadError) {
                AsyncImage(
                    model = imageRequest,
                    contentDescription = "$title artwork",
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop,
                    onError = { hasLoadError = true }
                )
            } else {
                Icon(
                    imageVector = Icons.Default.Audiotrack,
                    contentDescription = "$title placeholder artwork",
                    tint = tokens.primary,
                    modifier = Modifier.size(size * 0.45f)
                )
            }

            if (tokens.config.artworkPresentation == ArtworkPresentation.CIRCLE_VINYL) {
                Box(
                    modifier = Modifier
                        .size(size * 0.24f)
                        .clip(CircleShape)
                        .background(tokens.background)
                        .border(1.dp, tokens.onSurface.copy(alpha = 0.35f), CircleShape)
                )
            }
        }
    }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun SongRowItem(
    song: Song,
    isCurrent: Boolean,
    isPlaying: Boolean,
    onPlayClick: () -> Unit,
    onMoreClick: () -> Unit,
    modifier: Modifier = Modifier,
    selectionMode: Boolean = false,
    isSelected: Boolean = false,
    onToggleSelect: (() -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
    trailingPrefix: (@Composable () -> Unit)? = null
) {
    val tokens = LocalPersonalThemeTokens.current
    val rowBg = when {
        isSelected -> tokens.primary.copy(alpha = 0.20f)
        isCurrent -> tokens.primary.copy(alpha = 0.14f)
        !song.isAvailable -> tokens.surfaceVariant.copy(alpha = 0.45f)
        else -> tokens.surface
    }
    val border = if (isSelected || isCurrent) {
        BorderStroke(1.5.dp, tokens.primary)
    } else if (tokens.cardBorderWidth > 0.dp) {
        BorderStroke(tokens.cardBorderWidth, tokens.cardBorderColor.copy(alpha = 0.55f))
    } else null

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("song_row_${song.id}")
            .combinedClickable(
                enabled = song.isAvailable || selectionMode,
                onClick = {
                    if (selectionMode && onToggleSelect != null) {
                        onToggleSelect()
                    } else if (song.isAvailable) {
                        onPlayClick()
                    }
                },
                onLongClick = onLongClick
            ),
        shape = tokens.cardShape,
        color = rowBg,
        border = border,
        shadowElevation = if (isCurrent || isSelected) 2.dp else 0.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (trailingPrefix != null) {
                trailingPrefix()
                Spacer(modifier = Modifier.width(6.dp))
            }
            if (selectionMode) {
                androidx.compose.material3.Checkbox(
                    checked = isSelected,
                    onCheckedChange = { onToggleSelect?.invoke() },
                    modifier = Modifier.testTag("song_checkbox_${song.id}")
                )
                Spacer(modifier = Modifier.width(4.dp))
            }
            ArtworkImage(
                artworkPath = song.artworkPath,
                title = song.title,
                size = 48.dp,
                spinWhenPlaying = isCurrent,
                isPlaying = isCurrent && isPlaying
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = song.title,
                        style = tokens.songTitleTextStyle,
                        color = if (song.isAvailable) {
                            if (isCurrent) tokens.primary else tokens.onSurface
                        } else {
                            tokens.mutedText
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (!song.isAvailable) {
                        Spacer(modifier = Modifier.width(6.dp))
                        Icon(
                            imageVector = Icons.Default.WarningAmber,
                            contentDescription = "File unavailable",
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "${song.artist} · ${song.album}",
                    style = tokens.artistTextStyle,
                    color = tokens.mutedText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (song.genres.isNotEmpty() || song.tags.isNotEmpty() || !song.isAvailable) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (!song.isAvailable) {
                            Text(
                                text = "UNAVAILABLE",
                                style = tokens.metadataTextStyle,
                                color = MaterialTheme.colorScheme.error,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        song.genres.take(2).forEach { genre ->
                            Box(
                                modifier = Modifier
                                    .clip(tokens.pillShape)
                                    .border(
                                        1.dp,
                                        Color(genre.colorHex.toInt()).copy(alpha = 0.65f),
                                        tokens.pillShape
                                    )
                                    .padding(horizontal = 7.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    text = genre.name,
                                    style = tokens.metadataTextStyle,
                                    color = tokens.onSurface
                                )
                            }
                        }
                        if (song.genres.size > 2) {
                            Text(
                                text = "+${song.genres.size - 2}",
                                style = tokens.metadataTextStyle,
                                color = tokens.mutedText
                            )
                        }
                        song.tags.take(2).forEach { tag ->
                            Box(
                                modifier = Modifier
                                    .clip(tokens.pillShape)
                                    .background(Color(tag.colorHex.toInt()).copy(alpha = 0.18f))
                                    .padding(horizontal = 7.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    text = "#${tag.name}",
                                    style = tokens.metadataTextStyle,
                                    color = tokens.onSurface
                                )
                            }
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.width(8.dp))
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = FormatUtils.formatDuration(song.durationMs),
                    style = tokens.numericTextStyle.copy(fontSize = MaterialTheme.typography.labelMedium.fontSize),
                    color = tokens.mutedText
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    if (song.rating > 0) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                            modifier = Modifier.testTag("song_rating_badge_${song.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Star,
                                contentDescription = "Rated ${song.rating} out of 10",
                                tint = tokens.accent,
                                modifier = Modifier.size(11.dp)
                            )
                            Text(
                                text = "${song.rating}/10",
                                style = tokens.metadataTextStyle,
                                color = tokens.accent,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                    Text(
                        text = song.audioFormat,
                        style = tokens.metadataTextStyle,
                        color = tokens.accent
                    )
                }
            }
            if (!selectionMode) {
                IconButton(
                    onClick = onMoreClick,
                    modifier = Modifier.testTag("song_more_${song.id}")
                ) {
                    Icon(
                        imageVector = Icons.Default.MoreVert,
                        contentDescription = "Track options for ${song.title}",
                        tint = tokens.mutedText
                    )
                }
            }
        }
    }
}

@Composable
fun PersistentMiniPlayer(
    playbackState: PlaybackUiState,
    progressFlow: StateFlow<PlaybackProgress>,
    onOpenNowPlaying: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onSkipNext: () -> Unit,
    modifier: Modifier = Modifier,
    onSkipPrevious: (() -> Unit)? = null,
    onToggleFavorite: ((Long) -> Unit)? = null
) {
    val song = playbackState.currentSong ?: return
    val tokens = LocalPersonalThemeTokens.current
    val miniStyle = tokens.componentStyle.miniPlayerStyle
    val dragOffsetX = remember { Animatable(0f) }
    val animScope = rememberCoroutineScope()
    val draggableState = rememberDraggableState { delta ->
        animScope.launch {
            dragOffsetX.snapTo((dragOffsetX.value + delta).coerceIn(-120f, 120f))
        }
    }
    val playIconScale by animateFloatAsState(
        targetValue = if (playbackState.isPlaying) 1.06f else 1.0f,
        animationSpec = if (tokens.motionConfig.reducedMotion) {
            tween(1)
        } else {
            spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium)
        },
        label = "mini_play_scale"
    )

    val containerShape: Shape = when (miniStyle) {
        com.example.themes.MiniPlayerStyle.GLOW_PILL -> androidx.compose.foundation.shape.RoundedCornerShape(32.dp)
        com.example.themes.MiniPlayerStyle.TAPE_STRIP,
        com.example.themes.MiniPlayerStyle.CHROME_BAR,
        com.example.themes.MiniPlayerStyle.BRUTAL_BAR -> tokens.buttonShape
        com.example.themes.MiniPlayerStyle.FLOATING_CARD -> tokens.cardShape
    }
    val borderStroke = when (miniStyle) {
        com.example.themes.MiniPlayerStyle.BRUTAL_BAR -> BorderStroke(2.dp, tokens.primary)
        com.example.themes.MiniPlayerStyle.CHROME_BAR -> BorderStroke(1.5.dp, tokens.secondary)
        com.example.themes.MiniPlayerStyle.TAPE_STRIP -> BorderStroke(1.5.dp, tokens.cardBorderColor)
        com.example.themes.MiniPlayerStyle.GLOW_PILL -> BorderStroke(1.25.dp, tokens.primary.copy(alpha = 0.65f))
        com.example.themes.MiniPlayerStyle.FLOATING_CARD -> BorderStroke(1.dp, tokens.primary.copy(alpha = 0.45f))
    }
    val containerColor = when (miniStyle) {
        com.example.themes.MiniPlayerStyle.CHROME_BAR -> tokens.surface
        com.example.themes.MiniPlayerStyle.TAPE_STRIP -> tokens.surfaceVariant
        else -> tokens.surfaceVariant
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = 6.dp)
            .offset { IntOffset(dragOffsetX.value.roundToInt(), 0) }
            .draggable(
                state = draggableState,
                orientation = Orientation.Horizontal,
                onDragStopped = {
                    val currentOffset = dragOffsetX.value
                    when {
                        currentOffset <= -72f -> onSkipNext()
                        currentOffset >= 72f -> onSkipPrevious?.invoke()
                    }
                    animScope.launch {
                        dragOffsetX.animateTo(
                            targetValue = 0f,
                            animationSpec = if (tokens.motionConfig.reducedMotion) {
                                tween(1)
                            } else {
                                spring(dampingRatio = Spring.DampingRatioMediumBouncy)
                            }
                        )
                    }
                }
            )
    ) {
        if (miniStyle == com.example.themes.MiniPlayerStyle.BRUTAL_BAR) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .offset(x = 3.dp, y = 3.dp)
                    .clip(containerShape)
                    .background(tokens.accent)
            )
        }
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("persistent_mini_player")
                .clickable(onClick = onOpenNowPlaying),
            shape = containerShape,
            color = containerColor,
            border = borderStroke,
            shadowElevation = if (miniStyle == com.example.themes.MiniPlayerStyle.BRUTAL_BAR) 0.dp else 6.dp
        ) {
            Column {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ArtworkImage(
                        artworkPath = song.artworkPath,
                        title = song.title,
                        size = 42.dp,
                        spinWhenPlaying = true,
                        isPlaying = playbackState.isPlaying
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        if (miniStyle == com.example.themes.MiniPlayerStyle.CHROME_BAR ||
                            miniStyle == com.example.themes.MiniPlayerStyle.TAPE_STRIP
                        ) {
                            Text(
                                text = if (miniStyle == com.example.themes.MiniPlayerStyle.CHROME_BAR) {
                                    if (playbackState.isPlaying) "LCD // PLAYING" else "LCD // PAUSED"
                                } else {
                                    "DECK A · ${playbackState.playbackSource}"
                                },
                                style = tokens.metadataTextStyle,
                                color = tokens.primary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Text(
                            text = song.title,
                            style = tokens.songTitleTextStyle.copy(fontSize = MaterialTheme.typography.titleSmall.fontSize),
                            color = tokens.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = song.artist,
                            style = tokens.artistTextStyle,
                            color = tokens.mutedText,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (onToggleFavorite != null) {
                        IconButton(
                            onClick = { onToggleFavorite(song.id) },
                            modifier = Modifier.testTag("mini_player_favorite")
                        ) {
                            Icon(
                                imageVector = if (song.isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                                contentDescription = if (song.isFavorite) "Remove favorite" else "Favorite track",
                                tint = if (song.isFavorite) tokens.accent else tokens.mutedText
                            )
                        }
                    }
                    IconButton(
                        onClick = onTogglePlayPause,
                        modifier = Modifier
                            .graphicsLayer {
                                scaleX = playIconScale
                                scaleY = playIconScale
                            }
                            .testTag("mini_player_play_pause")
                    ) {
                        Icon(
                            imageVector = if (playbackState.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                            contentDescription = if (playbackState.isPlaying) "Pause" else "Play",
                            tint = tokens.primary
                        )
                    }
                    IconButton(
                        onClick = onSkipNext,
                        modifier = Modifier.testTag("mini_player_next")
                    ) {
                        Icon(
                            imageVector = Icons.Default.SkipNext,
                            contentDescription = "Next track",
                            tint = tokens.onSurface
                        )
                    }
                }
                MiniPlayerProgressBar(
                    progressFlow = progressFlow,
                    fallbackDurationMs = playbackState.durationMs,
                    primaryColor = tokens.primary,
                    trackColor = tokens.onSurface.copy(alpha = 0.12f)
                )
            }
        }
    }
}

@Composable
private fun MiniPlayerProgressBar(
    progressFlow: StateFlow<PlaybackProgress>,
    fallbackDurationMs: Long,
    primaryColor: Color,
    trackColor: Color
) {
    val prog by progressFlow.collectAsStateWithLifecycle()
    val duration = prog.durationMs.takeIf { it > 0L } ?: fallbackDurationMs
    val progress = if (duration > 0L) {
        (prog.positionMs.toFloat() / duration).coerceIn(0f, 1f)
    } else 0f

    LinearProgressIndicator(
        progress = { progress },
        modifier = Modifier
            .fillMaxWidth()
            .height(3.dp),
        color = primaryColor,
        trackColor = trackColor
    )
}

@Composable
fun PermissionAndImportCard(
    hasAudioPermission: Boolean,
    isScanning: Boolean,
    onRequestPermission: () -> Unit,
    onScanDevice: () -> Unit,
    onImportFiles: () -> Unit,
    onImportFolder: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalPersonalThemeTokens.current
    ThemedCard(
        modifier = modifier.fillMaxWidth(),
        containerColor = tokens.surfaceVariant
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = Icons.Default.LibraryMusic,
                contentDescription = null,
                tint = tokens.primary,
                modifier = Modifier.size(28.dp)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (hasAudioPermission) "Local Audio Library" else "Audio Access Needed",
                    style = MaterialTheme.typography.titleMedium,
                    color = tokens.onSurface
                )
                Text(
                    text = if (hasAudioPermission) {
                        "Scan device music via MediaStore or pick folders/files privately."
                    } else {
                        "Grant audio permission to scan device music, or import files directly with zero permissions."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = tokens.mutedText
                )
            }
        }
        Spacer(modifier = Modifier.height(12.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (!hasAudioPermission) {
                Button(
                    onClick = onRequestPermission,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("grant_audio_permission_button"),
                    shape = tokens.pillShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = tokens.primary,
                        contentColor = tokens.onPrimary
                    )
                ) {
                    Text("Allow Audio")
                }
            } else {
                Button(
                    onClick = onScanDevice,
                    enabled = !isScanning,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("scan_library_button"),
                    shape = tokens.pillShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = tokens.primary,
                        contentColor = tokens.onPrimary
                    )
                ) {
                    Text(if (isScanning) "Scanning…" else "Scan Device")
                }
            }
            OutlinedButton(
                onClick = onImportFiles,
                modifier = Modifier.testTag("import_audio_files_button"),
                shape = tokens.pillShape
            ) {
                Text("Files")
            }
            OutlinedButton(
                onClick = onImportFolder,
                modifier = Modifier.testTag("import_audio_folder_button"),
                shape = tokens.pillShape
            ) {
                Icon(
                    imageVector = Icons.Default.FolderOpen,
                    contentDescription = "Import folder",
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
fun EmptyStateCard(
    title: String,
    subtitle: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val tokens = LocalPersonalThemeTokens.current
    ThemedCard(modifier = modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(
                imageVector = Icons.Default.Audiotrack,
                contentDescription = null,
                tint = tokens.primary,
                modifier = Modifier.size(40.dp)
            )
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = tokens.onSurface
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = tokens.mutedText
            )
            if (actionLabel != null && onAction != null) {
                Spacer(modifier = Modifier.height(12.dp))
                Button(
                    onClick = onAction,
                    shape = tokens.pillShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = tokens.primary,
                        contentColor = tokens.onPrimary
                    )
                ) {
                    Text(actionLabel)
                }
            }
        }
    }
}

@Composable
fun CompactRatingControl(
    rating: Int,
    onSetRating: (Int) -> Unit,
    modifier: Modifier = Modifier,
    testTagPrefix: String = "compact_rating",
    songResetKey: Any? = null,
    labelWhenExpanded: String = "Rate 1–10"
) {
    val tokens = LocalPersonalThemeTokens.current
    var expanded by remember(songResetKey) { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag(testTagPrefix),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Box(
                modifier = Modifier
                    .defaultMinSize(minHeight = 48.dp)
                    .clip(tokens.pillShape)
                    .clickable { expanded = !expanded }
                    .padding(vertical = 4.dp)
                    .testTag("${testTagPrefix}_toggle"),
                contentAlignment = Alignment.CenterStart
            ) {
                Surface(
                    shape = tokens.pillShape,
                    color = if (rating > 0) {
                        tokens.accent.copy(alpha = 0.14f)
                    } else {
                        tokens.surfaceVariant.copy(alpha = 0.72f)
                    },
                    border = BorderStroke(
                        width = 1.dp,
                        color = if (rating > 0) {
                            tokens.accent.copy(alpha = 0.45f)
                        } else {
                            tokens.cardBorderColor.copy(alpha = 0.45f)
                        }
                    )
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = if (rating > 0) Icons.Default.Star else Icons.Default.StarBorder,
                            contentDescription = if (rating > 0) "Current rating $rating out of 10" else "Rate track",
                            tint = if (rating > 0) tokens.accent else tokens.mutedText,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = if (rating > 0) "$rating/10" else "Rate",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = if (rating > 0) tokens.accent else tokens.onSurface
                        )
                        Icon(
                            imageVector = if (expanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                            contentDescription = if (expanded) "Collapse rating selector" else "Expand rating selector",
                            tint = tokens.mutedText,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }

            if (expanded) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (rating > 0) {
                        TextButton(
                            onClick = {
                                onSetRating(0)
                                expanded = false
                            },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("${testTagPrefix}_clear")
                        ) {
                            Text("Clear", style = MaterialTheme.typography.labelMedium)
                        }
                    }
                    TextButton(
                        onClick = { expanded = false },
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Text("Done", style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
        }

        AnimatedVisibility(
            visible = expanded,
            enter = fadeIn(tween(140)) + expandVertically(tween(160)),
            exit = fadeOut(tween(120)) + shrinkVertically(tween(140))
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = if (rating > 0) "Update score ($rating/10)" else labelWhenExpanded,
                    style = MaterialTheme.typography.labelSmall,
                    color = tokens.mutedText
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    (1..10).forEach { score ->
                        val active = score <= rating
                        val isExact = score == rating
                        Surface(
                            shape = tokens.pillShape,
                            color = when {
                                isExact -> tokens.accent
                                active -> tokens.accent.copy(alpha = 0.72f)
                                else -> tokens.surfaceVariant.copy(alpha = 0.8f)
                            },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .clip(tokens.pillShape)
                                .clickable {
                                    val next = if (rating == score) 0 else score
                                    onSetRating(next)
                                    expanded = false
                                }
                                .testTag("${testTagPrefix}_$score")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = "$score",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = if (isExact) FontWeight.Bold else FontWeight.Medium,
                                    color = if (active) tokens.onPrimary else tokens.mutedText
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

