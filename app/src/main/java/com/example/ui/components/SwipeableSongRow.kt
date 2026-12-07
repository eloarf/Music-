package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.Swipe
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.Song
import com.example.ui.theme.LocalPersonalThemeTokens

/**
 * Song row supporting non-destructive horizontal swipe actions:
 * - Swipe Right (StartToEnd): Add to Queue
 * - Swipe Left (EndToStart): Play Next
 *
 * Returning false from confirmValueChange smoothly snaps the row back into place
 * without deleting or hiding it from the list.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SwipeableSongRow(
    song: Song,
    isCurrent: Boolean,
    isPlaying: Boolean,
    onPlayClick: () -> Unit,
    onMoreClick: () -> Unit,
    onSwipeAddToQueue: () -> Unit,
    onSwipePlayNext: () -> Unit,
    modifier: Modifier = Modifier,
    selectionMode: Boolean = false,
    isSelected: Boolean = false,
    onToggleSelect: (() -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
    trailingPrefix: (@Composable () -> Unit)? = null
) {
    val tokens = LocalPersonalThemeTokens.current
    val haptic = LocalHapticFeedback.current
    val currentQueueAction by rememberUpdatedState(onSwipeAddToQueue)
    val currentPlayNextAction by rememberUpdatedState(onSwipePlayNext)
    val gesturesEnabled = !selectionMode && song.isAvailable
    var lastTriggeredMs by remember(song.id) { mutableLongStateOf(0L) }

    val dismissState = rememberSwipeToDismissBoxState(
        confirmValueChange = { value ->
            val now = System.currentTimeMillis()
            if (gesturesEnabled && (now - lastTriggeredMs) > 350L) {
                when (value) {
                    SwipeToDismissBoxValue.StartToEnd -> {
                        lastTriggeredMs = now
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        currentQueueAction()
                    }
                    SwipeToDismissBoxValue.EndToStart -> {
                        lastTriggeredMs = now
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        currentPlayNextAction()
                    }
                    SwipeToDismissBoxValue.Settled -> Unit
                }
            }
            // Snap back smoothly without removing the song row
            false
        }
    )

    SwipeToDismissBox(
        state = dismissState,
        modifier = modifier
            .fillMaxWidth()
            .testTag("swipeable_song_${song.id}"),
        enableDismissFromStartToEnd = gesturesEnabled,
        enableDismissFromEndToStart = gesturesEnabled,
        backgroundContent = {
            val direction = dismissState.dismissDirection
            val isQueue = direction == SwipeToDismissBoxValue.StartToEnd
            val bgColor = when (direction) {
                SwipeToDismissBoxValue.StartToEnd -> tokens.primary.copy(alpha = 0.22f)
                SwipeToDismissBoxValue.EndToStart -> tokens.accent.copy(alpha = 0.22f)
                SwipeToDismissBoxValue.Settled -> tokens.surfaceVariant.copy(alpha = 0.25f)
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(tokens.cardShape)
                    .background(bgColor)
                    .padding(horizontal = 18.dp),
                contentAlignment = if (isQueue) Alignment.CenterStart else Alignment.CenterEnd
            ) {
                if (direction == SwipeToDismissBoxValue.StartToEnd) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.QueueMusic,
                            contentDescription = "Add to queue",
                            tint = tokens.primary
                        )
                        Text(
                            text = "Add to Queue",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = tokens.primary
                        )
                    }
                } else if (direction == SwipeToDismissBoxValue.EndToStart) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Play Next",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = tokens.accent
                        )
                        Icon(
                            imageVector = Icons.Default.SkipNext,
                            contentDescription = "Play next",
                            tint = tokens.accent
                        )
                    }
                }
            }
        }
    ) {
        SongRowItem(
            song = song,
            isCurrent = isCurrent,
            isPlaying = isPlaying,
            onPlayClick = onPlayClick,
            onMoreClick = onMoreClick,
            selectionMode = selectionMode,
            isSelected = isSelected,
            onToggleSelect = onToggleSelect,
            onLongClick = onLongClick,
            trailingPrefix = trailingPrefix
        )
    }
}

@Composable
fun QueueGestureTipBanner(
    visible: Boolean,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (!visible) return
    val tokens = LocalPersonalThemeTokens.current
    ThemedCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag("queue_gesture_tip_banner"),
        containerColor = tokens.primary.copy(alpha = 0.12f)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Default.Swipe,
                contentDescription = null,
                tint = tokens.primary,
                modifier = Modifier.size(22.dp)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = "Tip: Swipe a track right to Add to Queue, or left to Play Next.",
                style = MaterialTheme.typography.bodySmall,
                color = tokens.onSurface,
                modifier = Modifier.weight(1f)
            )
            IconButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("dismiss_gesture_tip_btn")
            ) {
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = "Dismiss tip",
                    tint = tokens.mutedText
                )
            }
        }
    }
}
