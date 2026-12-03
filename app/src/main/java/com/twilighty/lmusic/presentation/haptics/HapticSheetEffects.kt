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
 * Fires [LMusicHaptics.sheetOpen] / [LMusicHaptics.sheetClose] / [LMusicHaptics.sheetSnap] for a Material3
 * bottom sheet. Call it right next to a `ModalBottomSheet(sheetState = …)`:
 *
 * ```
 * val sheetState = rememberModalBottomSheetState()
 * HapticBottomSheetEffect(sheetState)
 * ModalBottomSheet(sheetState = sheetState, …) { … }
 * ```
 *
 * When each one fires (see [sheetHapticPosition]):
 * - The sheet is shown, hidden or expanded by code (opening, a tap on the scrim, back, a row that closes
 *   it): at the START of that animation, so the feedback is not a whole animation late.
 * - The user drags or flings it: once, when it comes to rest somewhere new. Never while it is moving.
 *
 * It used to follow `targetValue` alone. With a finger on the sheet (and during the fling after release)
 * `targetValue` is just "the nearest anchor", so it flipped every time the sheet crossed the halfway
 * point: a vibration and a binder call to the vibrator in the middle of the slide, and open/close
 * alternating when the finger hovered around the middle.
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
        // `targetValue` is only read while an animation runs. At any other time it depends on the sheet's
        // offset, and reading it here would re-run this block on every frame of a drag.
        snapshotFlow {
            sheetHapticPosition(
                isAnimationRunning = sheetState.isAnimationRunning,
                settledValue = sheetState.currentValue,
                targetValue = { sheetState.targetValue }
            )
        }
            .distinctUntilChanged()
            .collect { value ->
                val previous = tracker.last
                tracker.last = value
                sheetHapticFor(previous, value)?.let(haptics::perform)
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
 * Where a sheet "is" for haptics: where a running animation is taking it, otherwise where it last came
 * to rest. A drag, and the fling after the finger lifts, are not animations here
 * (`SheetState.isAnimationRunning` is false for both in Material3 1.5), so neither moves this value until
 * the sheet has settled.
 */
@OptIn(ExperimentalMaterial3Api::class)
internal inline fun sheetHapticPosition(
    isAnimationRunning: Boolean,
    settledValue: SheetValue,
    targetValue: () -> SheetValue
): SheetValue = if (isAnimationRunning) targetValue() else settledValue

/**
 * The haptic for a sheet going from [previous] to [current] (see [sheetHapticPosition]); null for none.
 * [previous] is null for the first value seen: a sheet composed already open still counts as an open.
 */
@OptIn(ExperimentalMaterial3Api::class)
internal fun sheetHapticFor(previous: SheetValue?, current: SheetValue): HapticEvent? {
    val wasHidden = previous == null || previous == SheetValue.Hidden
    val isHidden = current == SheetValue.Hidden
    return when {
        wasHidden && !isHidden -> HapticEvent.SheetOpen
        !wasHidden && isHidden -> HapticEvent.SheetClose
        !wasHidden && previous != current -> HapticEvent.SheetSnap
        else -> null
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
