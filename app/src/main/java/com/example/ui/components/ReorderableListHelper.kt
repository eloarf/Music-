package com.example.ui.components

import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.lazy.LazyListItemInfo
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DragHandle
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.example.ui.theme.LocalPersonalThemeTokens

@Stable
class ReorderableLazyListState(
    val listState: LazyListState,
    private val headerItemCount: Int = 0
) {
    var draggingItemKey by mutableStateOf<Any?>(null)
        private set

    var draggingOffsetY by mutableFloatStateOf(0f)
        private set

    fun isDragging(key: Any): Boolean = draggingItemKey == key

    fun startDrag(key: Any) {
        draggingItemKey = key
        draggingOffsetY = 0f
    }

    fun endDrag() {
        draggingItemKey = null
        draggingOffsetY = 0f
    }

    fun onDragDelta(
        key: Any,
        deltaY: Float,
        currentListIndex: Int,
        listSize: Int,
        onMove: (from: Int, to: Int) -> Unit,
        onSwapped: () -> Unit
    ) {
        if (draggingItemKey != key) {
            draggingItemKey = key
            draggingOffsetY = 0f
        }
        draggingOffsetY += deltaY

        val visible = listState.layoutInfo.visibleItemsInfo
        val targetLazyIndex = currentListIndex + headerItemCount
        val currentInfo: LazyListItemInfo = visible.firstOrNull { it.index == targetLazyIndex } ?: return
        val spacing = listState.layoutInfo.mainAxisItemSpacing

        if (draggingOffsetY > 0f && currentListIndex < listSize - 1) {
            val nextInfo = visible.firstOrNull { it.index == targetLazyIndex + 1 }
            val threshold = ((nextInfo?.size ?: currentInfo.size) + spacing) * 0.55f
            if (draggingOffsetY >= threshold) {
                val shift = ((nextInfo?.size ?: currentInfo.size) + spacing).toFloat()
                onMove(currentListIndex, currentListIndex + 1)
                draggingOffsetY -= shift
                onSwapped()
            }
        } else if (draggingOffsetY < 0f && currentListIndex > 0) {
            val prevInfo = visible.firstOrNull { it.index == targetLazyIndex - 1 }
            val threshold = ((prevInfo?.size ?: currentInfo.size) + spacing) * 0.55f
            if (-draggingOffsetY >= threshold) {
                val shift = ((prevInfo?.size ?: currentInfo.size) + spacing).toFloat()
                onMove(currentListIndex, currentListIndex - 1)
                draggingOffsetY += shift
                onSwapped()
            }
        }
    }
}

@Composable
fun rememberReorderableLazyListState(
    listState: LazyListState,
    headerItemCount: Int = 0
): ReorderableLazyListState = remember(listState, headerItemCount) {
    ReorderableLazyListState(listState = listState, headerItemCount = headerItemCount)
}

fun Modifier.reorderableItemModifier(
    state: ReorderableLazyListState,
    key: Any
): Modifier {
    val active = state.isDragging(key)
    return this
        .zIndex(if (active) 2f else 0f)
        .graphicsLayer {
            translationY = if (active) state.draggingOffsetY else 0f
            scaleX = if (active) 1.015f else 1f
            scaleY = if (active) 1.015f else 1f
        }
}

@Composable
fun DragReorderHandle(
    state: ReorderableLazyListState,
    itemKey: Any,
    index: Int,
    itemCount: Int,
    onMove: (from: Int, to: Int) -> Unit,
    modifier: Modifier = Modifier,
    contentDescription: String = "Drag to reorder",
    testTag: String = "drag_handle_$itemKey"
) {
    val tokens = LocalPersonalThemeTokens.current
    val haptic = LocalHapticFeedback.current
    val currentIndex by rememberUpdatedState(index)
    val currentCount by rememberUpdatedState(itemCount)
    val currentMove by rememberUpdatedState(onMove)

    Box(
        modifier = modifier
            .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
            .testTag(testTag)
            .pointerInput(itemKey) {
                detectDragGestures(
                    onDragStart = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        state.startDrag(itemKey)
                    },
                    onDragEnd = { state.endDrag() },
                    onDragCancel = { state.endDrag() },
                    onDrag = { change, dragAmount ->
                        change.consume()
                        state.onDragDelta(
                            key = itemKey,
                            deltaY = dragAmount.y,
                            currentListIndex = currentIndex,
                            listSize = currentCount,
                            onMove = { from, to -> currentMove(from, to) },
                            onSwapped = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                        )
                    }
                )
            },
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = Icons.Default.DragHandle,
            contentDescription = contentDescription,
            tint = if (state.isDragging(itemKey)) tokens.primary else tokens.mutedText
        )
    }
}
