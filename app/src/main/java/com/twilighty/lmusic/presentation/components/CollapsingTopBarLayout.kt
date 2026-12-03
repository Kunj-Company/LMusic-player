package com.twilighty.lmusic.presentation.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import kotlin.math.roundToInt

/**
 * Places a screen's scrolling content under a collapsing top bar whose height is [topBarHeight] (px).
 *
 * The height is read while measuring, so a collapsing bar relayouts the content without recomposing
 * the screen. Passing the height as a `contentPadding` instead reads it in the screen's body, which
 * recomposes the whole screen on every frame of the collapse.
 */
fun Modifier.belowCollapsingTopBar(
    topBarHeight: Animatable<Float, AnimationVector1D>
): Modifier = layout { measurable, constraints ->
    if (!constraints.hasBoundedHeight) {
        val placeable = measurable.measure(constraints)
        return@layout layout(placeable.width, placeable.height) { placeable.place(0, 0) }
    }
    val top = topBarHeight.value.roundToInt().coerceIn(0, constraints.maxHeight)
    val placeable = measurable.measure(
        Constraints(
            minWidth = constraints.minWidth,
            maxWidth = constraints.maxWidth,
            minHeight = (constraints.minHeight - top).coerceAtLeast(0),
            maxHeight = constraints.maxHeight - top
        )
    )
    layout(placeable.width, (placeable.height + top).coerceAtMost(constraints.maxHeight)) {
        placeable.place(0, top)
    }
}

/**
 * Reads the animated top bar height here, so only [content] (the bar) recomposes while it collapses.
 * [content] gets the current height in dp.
 */
@Composable
fun CollapsingTopBarHeight(
    topBarHeight: Animatable<Float, AnimationVector1D>,
    content: @Composable (headerHeight: Dp) -> Unit
) {
    val heightPx = topBarHeight.value
    content(with(LocalDensity.current) { heightPx.toDp() })
}
