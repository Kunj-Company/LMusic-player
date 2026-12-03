package com.twilighty.lmusic.presentation.components.scoped

import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import com.twilighty.lmusic.presentation.viewmodel.PlayerSheetState

/**
 * Drag flags of the player sheet and whether back may collapse it.
 *
 * Everything is handed out as a provider. The flags flip on the first and the last frame of every
 * sheet drag; as plain values they recomposed the whole sheet host on exactly those frames.
 */
internal class SheetBackAndDragState(
    val isDraggingProvider: () -> Boolean,
    /** Reads the flag where it is used, so the full player does not recompose when a drag starts or ends. */
    val isDraggingPlayerAreaProvider: () -> Boolean,
    val predictiveBackEnabledProvider: () -> Boolean,
    val onDraggingChange: (Boolean) -> Unit,
    val onDraggingPlayerAreaChange: (Boolean) -> Unit
)

/** Back collapses the sheet only when it is open and no finger is dragging it. */
internal fun isPlayerSheetBackEnabled(
    showPlayerContentArea: Boolean,
    isSheetExpanded: Boolean,
    isDragging: Boolean
): Boolean = showPlayerContentArea && isSheetExpanded && !isDragging

@Composable
internal fun rememberSheetBackAndDragState(
    showPlayerContentArea: Boolean,
    currentSheetContentState: PlayerSheetState
): SheetBackAndDragState {
    val latestShowPlayerContentArea = rememberUpdatedState(showPlayerContentArea)
    val latestSheetContentState = rememberUpdatedState(currentSheetContentState)

    return remember {
        var isDragging by mutableStateOf(false)
        var isDraggingPlayerArea by mutableStateOf(false)
        val predictiveBackEnabled = derivedStateOf {
            isPlayerSheetBackEnabled(
                showPlayerContentArea = latestShowPlayerContentArea.value,
                isSheetExpanded = latestSheetContentState.value == PlayerSheetState.EXPANDED,
                isDragging = isDragging
            )
        }
        SheetBackAndDragState(
            isDraggingProvider = { isDragging },
            isDraggingPlayerAreaProvider = { isDraggingPlayerArea },
            predictiveBackEnabledProvider = { predictiveBackEnabled.value },
            onDraggingChange = { dragging -> isDragging = dragging },
            onDraggingPlayerAreaChange = { dragging -> isDraggingPlayerArea = dragging }
        )
    }
}
