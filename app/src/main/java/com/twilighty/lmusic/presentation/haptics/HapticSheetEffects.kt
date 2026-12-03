package com.twilighty.lmusic.presentation.haptics

import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.SheetState
import androidx.compose.material3.SheetValue
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.flow.distinctUntilChanged

/**
 * Fires [LMusicHaptics.sheetOpen] / [LMusicHaptics.sheetClose] / [LMusicHaptics.sheetSnap] the moment a
 * Material3 bottom sheet *starts moving to* a new position (its `targetValue` changes), not when the
 * animation has finished: waiting for `currentValue` made the feedback arrive a whole animation late.
 * While the user drags, that is the moment the sheet crosses the point where it would settle elsewhere.
 * Call it right next to a `ModalBottomSheet(sheetState = …)`:
 *
 * ```
 * val sheetState = rememberModalBottomSheetState()
 * HapticBottomSheetEffect(sheetState)
 * ModalBottomSheet(sheetState = sheetState, …) { … }
 * ```
 *
 * If the sheet leaves composition while it was visible (dismissed via state flag), a close is fired once.
 * The engine rate limits sheet events, so a close + dispose never double fires.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HapticBottomSheetEffect(sheetState: SheetState) {
    val haptics = LocalLMusicHaptics.current
    val tracker = remember { SheetTracker() }
    LaunchedEffect(sheetState) {
        snapshotFlow { sheetState.targetValue }
            .distinctUntilChanged()
            .collect { value ->
                val previous = tracker.last
                tracker.last = value
                if (previous == null) {
                    // First observed value: a sheet composed already open still counts as an open.
                    if (value != SheetValue.Hidden) haptics.sheetOpen()
                    return@collect
                }
                when {
                    previous == SheetValue.Hidden && value != SheetValue.Hidden -> haptics.sheetOpen()
                    previous != SheetValue.Hidden && value == SheetValue.Hidden -> haptics.sheetClose()
                    previous != value -> haptics.sheetSnap()
                }
            }
    }
    DisposableEffect(sheetState) {
        onDispose {
            if (tracker.last != null && tracker.last != SheetValue.Hidden) haptics.sheetClose()
            tracker.last = SheetValue.Hidden
        }
    }
}

/**
 * For sheets / overlays whose state isn't reachable: fires [LMusicHaptics.sheetOpen] when it enters
 * composition and [LMusicHaptics.sheetClose] when it leaves. Place it inside the sheet's content.
 */
@Composable
fun HapticSheetLifecycleEffect() {
    val haptics = LocalLMusicHaptics.current
    DisposableEffect(Unit) {
        haptics.sheetOpen()
        onDispose { haptics.sheetClose() }
    }
}

private class SheetTracker {
    @OptIn(ExperimentalMaterial3Api::class)
    var last: SheetValue? = null
}

/**
 * For custom sheets driven by a visibility flag (e.g. the queue sheet): fires [LMusicHaptics.sheetOpen]
 * when [visible] turns true and [LMusicHaptics.sheetClose] when it turns false. The first value is ignored.
 * It fires as the composition that flips the flag is applied, without waiting for a coroutine to be dispatched.
 */
@Composable
fun HapticVisibilityEffect(visible: Boolean) {
    val haptics = LocalLMusicHaptics.current
    val previous = remember { booleanArrayOf(visible) }
    SideEffect {
        if (previous[0] != visible) {
            if (visible) haptics.sheetOpen() else haptics.sheetClose()
            previous[0] = visible
        }
    }
}
