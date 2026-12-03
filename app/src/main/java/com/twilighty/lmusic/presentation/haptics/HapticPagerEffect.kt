package com.twilighty.lmusic.presentation.haptics

import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.foundation.pager.PagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop

/**
 * Fires [LMusicHaptics.pageChange] the moment a pager's current page changes (as the swipe passes the
 * halfway point), not when the pager has settled.
 *
 * @param userDragOnly only fire for scrolls the user started with a drag, including the fling after the
 *   finger lifts (a quick flick changes page after the release, and must still tick). Use it when a tab
 *   chip / button already gives feedback for programmatic page changes, so nothing double fires.
 * @param onSettledPage optional hook for page-specific feedback (e.g. `celebration()` on a summary page).
 */
@Composable
fun HapticPagerEffect(
    pagerState: PagerState,
    userDragOnly: Boolean = false,
    onSettledPage: ((page: Int, haptics: LMusicHaptics) -> Unit)? = null,
) {
    val haptics = LocalLMusicHaptics.current
    val settledHook by rememberUpdatedState(onSettledPage)
    // True from the start of a user drag until that scroll (drag + fling) has stopped.
    // [0] = scroll was started by the user, [1] = finger is down right now.
    val userScroll = remember(pagerState) { booleanArrayOf(false, false) }
    LaunchedEffect(pagerState) {
        pagerState.interactionSource.interactions.collect { interaction ->
            when (interaction) {
                is DragInteraction.Start -> {
                    userScroll[0] = true
                    userScroll[1] = true
                }
                is DragInteraction.Stop, is DragInteraction.Cancel -> userScroll[1] = false
            }
        }
    }
    LaunchedEffect(pagerState) {
        snapshotFlow { pagerState.isScrollInProgress }
            .distinctUntilChanged()
            .collect { scrolling -> if (!scrolling && !userScroll[1]) userScroll[0] = false }
    }
    LaunchedEffect(pagerState, userDragOnly) {
        snapshotFlow { pagerState.currentPage }
            .distinctUntilChanged()
            .drop(1)
            .collect { if (!userDragOnly || userScroll[0]) haptics.pageChange() }
    }
    if (onSettledPage != null) {
        LaunchedEffect(pagerState) {
            snapshotFlow { pagerState.settledPage }
                .distinctUntilChanged()
                .drop(1)
                .collect { page -> settledHook?.invoke(page, haptics) }
        }
    }
}
