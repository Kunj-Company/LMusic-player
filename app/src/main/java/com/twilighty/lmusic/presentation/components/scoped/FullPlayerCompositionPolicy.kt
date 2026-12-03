package com.twilighty.lmusic.presentation.components.scoped

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import com.twilighty.lmusic.presentation.viewmodel.PlayerSheetState
import kotlinx.coroutines.delay

internal data class FullPlayerCompositionPolicy(
    val shouldRenderFullPlayer: Boolean
)

/**
 * Decides whether the full-player composable tree should be in composition.
 *
 * Accepts [Animatable] instead of a raw Float so that the expansion fraction is
 * read inside [derivedStateOf] / [snapshotFlow] — never as a `remember` key or
 * `LaunchedEffect` key. This prevents per-frame recomposition of the caller during
 * sheet drag gestures.
 *
 * Once composed, the tree is kept for as long as a song is loaded. It used to be thrown away and
 * rebuilt 650 ms later on every song change while collapsed, which left a window after each change
 * in which opening the player had to compose everything during the animation.
 */
@Composable
internal fun rememberFullPlayerCompositionPolicy(
    currentSongId: String?,
    currentSheetState: PlayerSheetState,
    expansionFraction: Animatable<Float, AnimationVector1D>,
    collapsedWarmDelayMs: Long = 650L
): FullPlayerCompositionPolicy {
    val hasSong = currentSongId != null
    var keepFullPlayerComposed by remember { mutableStateOf(false) }

    LaunchedEffect(hasSong, currentSheetState) {
        if (!hasSong) {
            keepFullPlayerComposed = false
            return@LaunchedEffect
        }
        if (keepFullPlayerComposed) return@LaunchedEffect

        if (currentSheetState == PlayerSheetState.EXPANDED) {
            keepFullPlayerComposed = true
        } else {
            // Warm the hidden full-player tree after the collapsed state settles.
            // This moves the expensive first composition out of the expand animation.
            delay(collapsedWarmDelayMs)
            keepFullPlayerComposed = true
        }
    }

    // Monitor expansion fraction via snapshotFlow instead of using it as a
    // LaunchedEffect key. The old approach relaunched the effect on every frame.
    LaunchedEffect(hasSong) {
        if (!hasSong) return@LaunchedEffect
        snapshotFlow { expansionFraction.value }
            .collect { fraction ->
                if (fraction > 0.12f && !keepFullPlayerComposed) {
                    keepFullPlayerComposed = true
                }
            }
    }

    // Read expansion fraction inside derivedStateOf so that changes only trigger
    // recomposition of direct consumers when the Boolean result flips.
    val shouldRenderFullPlayer by remember(hasSong, currentSheetState) {
        derivedStateOf {
            shouldRenderFullPlayer(
                hasSong = hasSong,
                isSheetExpanded = currentSheetState == PlayerSheetState.EXPANDED,
                expansionFraction = expansionFraction.value,
                keepComposed = keepFullPlayerComposed
            )
        }
    }

    return FullPlayerCompositionPolicy(
        shouldRenderFullPlayer = shouldRenderFullPlayer
    )
}

internal fun shouldRenderFullPlayer(
    hasSong: Boolean,
    isSheetExpanded: Boolean,
    expansionFraction: Float,
    keepComposed: Boolean
): Boolean = hasSong && (isSheetExpanded || expansionFraction > 0.015f || keepComposed)
