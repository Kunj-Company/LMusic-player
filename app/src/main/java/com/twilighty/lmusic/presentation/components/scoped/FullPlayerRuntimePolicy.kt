package com.twilighty.lmusic.presentation.components.scoped

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import com.twilighty.lmusic.presentation.viewmodel.PlayerSheetState

internal class FullPlayerRuntimePolicy(
    /**
     * Whether high-frequency UI updates may run. A provider, not a value: it flips at the very end
     * of the expand animation and on the first frame of a collapse, and as a value it recomposed
     * the whole full player on those frames. Read it in an effect or a small leaf.
     */
    val allowRealtimeUpdatesProvider: () -> Boolean
)

/**
 * True when the full player is open, opaque and not covered by another sheet, so its progress
 * sampling and the wavy slider animation are worth running.
 */
internal fun allowsRealtimeUpdates(
    isSheetExpanded: Boolean,
    expansionFraction: Float,
    bottomSheetOpenFraction: Float
): Boolean {
    // Content alpha, same formula as FullPlayerVisualState.
    val alpha = (expansionFraction - 0.25f).coerceIn(0f, 0.75f) / 0.75f
    val isOccluded = bottomSheetOpenFraction >= 0.08f

    return isSheetExpanded &&
        expansionFraction >= 0.985f &&
        alpha >= 0.95f &&
        !isOccluded
}

/**
 * Gates high-frequency UI updates (progress bar sampling, animations) behind
 * conditions that only flip at expansion thresholds — not on every frame.
 *
 * The sheet state, [expansionFraction] and [bottomSheetOpenFraction] are all read inside one
 * [derivedStateOf], and the result is handed out as a provider, so neither the caller nor the full
 * player recomposes when it flips.
 */
@Composable
internal fun rememberFullPlayerRuntimePolicy(
    currentSheetStateProvider: () -> PlayerSheetState,
    expansionFraction: Animatable<Float, AnimationVector1D>,
    bottomSheetOpenFraction: Float
): FullPlayerRuntimePolicy {
    val latestBottomSheetOpenFraction = rememberUpdatedState(bottomSheetOpenFraction)
    return remember(currentSheetStateProvider, expansionFraction) {
        val allowRealtimeUpdates = derivedStateOf {
            allowsRealtimeUpdates(
                isSheetExpanded = currentSheetStateProvider() == PlayerSheetState.EXPANDED,
                expansionFraction = expansionFraction.value,
                bottomSheetOpenFraction = latestBottomSheetOpenFraction.value
            )
        }
        FullPlayerRuntimePolicy(allowRealtimeUpdatesProvider = { allowRealtimeUpdates.value })
    }
}
