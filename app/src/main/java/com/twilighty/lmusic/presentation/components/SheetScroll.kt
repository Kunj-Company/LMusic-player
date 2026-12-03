package com.twilighty.lmusic.presentation.components

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier

/**
 * `verticalScroll` for the content of a bottom sheet: it only takes drags while the content is actually
 * taller than the space it gets.
 *
 * A scroll container with nothing to scroll still claims every drag that starts on it. Inside a
 * `ModalBottomSheet` the drag then reaches the sheet through nested scrolling, and when the finger lifts
 * the container first runs its own fling (which goes nowhere, and takes two frames to find that out)
 * before the sheet is told to settle. A swiped sheet followed the finger, stood still for those frames,
 * and then started moving again. With scrolling off, the drag goes straight to the sheet and it settles
 * in the frame the finger lifts.
 *
 * Content that does overflow scrolls exactly as with `verticalScroll`.
 */
@Composable
fun Modifier.verticalScrollIfOverflowing(state: ScrollState = rememberScrollState()): Modifier {
    val overflows by remember(state) { derivedStateOf { scrollRangeOverflows(state.maxValue) } }
    return verticalScroll(state, enabled = overflows)
}

/**
 * True when a [ScrollState.maxValue] means "there is something to scroll". It is `Int.MAX_VALUE` until
 * the content has been measured once, which says nothing yet.
 */
internal fun scrollRangeOverflows(maxValue: Int): Boolean = maxValue in 1 until Int.MAX_VALUE
