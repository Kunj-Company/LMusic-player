package com.twilighty.lmusic.presentation.haptics

import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.SheetValue
import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test

@OptIn(ExperimentalMaterial3Api::class)
class SheetHapticLogicTest {

    /** One observed sheet state: what `SheetState` reports at that moment. */
    private data class Frame(
        val animating: Boolean,
        val settled: SheetValue,
        val target: SheetValue
    )

    /** Runs the frames through the same steps as `HapticBottomSheetEffect` and returns what fired. */
    private fun hapticsFor(vararg frames: Frame): List<HapticEvent> {
        val fired = mutableListOf<HapticEvent>()
        var last: SheetValue? = null
        var lastEmitted: SheetValue? = null
        for (frame in frames) {
            val position = sheetHapticPosition(frame.animating, frame.settled) { frame.target }
            if (position == lastEmitted) continue // distinctUntilChanged
            lastEmitted = position
            sheetHapticFor(last, position)?.let(fired::add)
            last = position
        }
        return fired
    }

    @Test
    fun `target is not read unless an animation is running`() {
        val position = sheetHapticPosition(isAnimationRunning = false, settledValue = SheetValue.Expanded) {
            error("targetValue depends on the offset while idle or dragged: it must not be read")
        }
        assertThat(position).isEqualTo(SheetValue.Expanded)
    }

    @Test
    fun `opening fires once at the start of the show animation`() {
        val fired = hapticsFor(
            Frame(animating = false, settled = SheetValue.Hidden, target = SheetValue.Hidden),
            Frame(animating = true, settled = SheetValue.Hidden, target = SheetValue.Expanded),
            Frame(animating = true, settled = SheetValue.Hidden, target = SheetValue.Expanded),
            Frame(animating = false, settled = SheetValue.Expanded, target = SheetValue.Expanded)
        )
        assertThat(fired).containsExactly(HapticEvent.SheetOpen)
    }

    @Test
    fun `a sheet first seen already open counts as an open`() {
        assertThat(sheetHapticFor(null, SheetValue.Expanded)).isEqualTo(HapticEvent.SheetOpen)
        assertThat(sheetHapticFor(null, SheetValue.PartiallyExpanded)).isEqualTo(HapticEvent.SheetOpen)
        assertThat(sheetHapticFor(null, SheetValue.Hidden)).isNull()
    }

    @Test
    fun `hiding by code fires close at the start of the hide animation and not again at the end`() {
        val fired = hapticsFor(
            Frame(animating = false, settled = SheetValue.Expanded, target = SheetValue.Expanded),
            Frame(animating = true, settled = SheetValue.Expanded, target = SheetValue.Hidden),
            Frame(animating = false, settled = SheetValue.Hidden, target = SheetValue.Hidden)
        )
        assertThat(fired).containsExactly(HapticEvent.SheetOpen, HapticEvent.SheetClose).inOrder()
    }

    @Test
    fun `dragging back and forth across the halfway point fires nothing`() {
        // No animation runs during a drag; targetValue is the nearest anchor and flips at halfway.
        val fired = hapticsFor(
            Frame(animating = false, settled = SheetValue.Expanded, target = SheetValue.Expanded),
            Frame(animating = false, settled = SheetValue.Expanded, target = SheetValue.Hidden),
            Frame(animating = false, settled = SheetValue.Expanded, target = SheetValue.Expanded),
            Frame(animating = false, settled = SheetValue.Expanded, target = SheetValue.Hidden),
            Frame(animating = false, settled = SheetValue.Expanded, target = SheetValue.Expanded)
        )
        assertThat(fired).containsExactly(HapticEvent.SheetOpen)
    }

    @Test
    fun `a swipe away fires close once, when the sheet has settled hidden`() {
        val opened = Frame(animating = false, settled = SheetValue.Expanded, target = SheetValue.Expanded)
        val pastHalfway = Frame(animating = false, settled = SheetValue.Expanded, target = SheetValue.Hidden)
        val settledHidden = Frame(animating = false, settled = SheetValue.Hidden, target = SheetValue.Hidden)

        assertThat(hapticsFor(opened, pastHalfway)).containsExactly(HapticEvent.SheetOpen)
        assertThat(hapticsFor(opened, pastHalfway, pastHalfway, settledHidden))
            .containsExactly(HapticEvent.SheetOpen, HapticEvent.SheetClose).inOrder()
    }

    @Test
    fun `a drag that is let go and springs back fires nothing`() {
        val fired = hapticsFor(
            Frame(animating = false, settled = SheetValue.Expanded, target = SheetValue.Expanded),
            Frame(animating = false, settled = SheetValue.Expanded, target = SheetValue.Hidden),
            Frame(animating = false, settled = SheetValue.Expanded, target = SheetValue.Expanded)
        )
        assertThat(fired).containsExactly(HapticEvent.SheetOpen)
    }

    @Test
    fun `moving between half and full height is a snap, by code or by drag`() {
        assertThat(sheetHapticFor(SheetValue.PartiallyExpanded, SheetValue.Expanded))
            .isEqualTo(HapticEvent.SheetSnap)
        assertThat(sheetHapticFor(SheetValue.Expanded, SheetValue.PartiallyExpanded))
            .isEqualTo(HapticEvent.SheetSnap)

        val dragged = hapticsFor(
            Frame(animating = false, settled = SheetValue.PartiallyExpanded, target = SheetValue.PartiallyExpanded),
            Frame(animating = false, settled = SheetValue.PartiallyExpanded, target = SheetValue.Expanded),
            Frame(animating = false, settled = SheetValue.Expanded, target = SheetValue.Expanded)
        )
        assertThat(dragged).containsExactly(HapticEvent.SheetOpen, HapticEvent.SheetSnap).inOrder()
    }

    @Test
    fun `no change means no haptic`() {
        SheetValue.entries.forEach { value ->
            assertThat(sheetHapticFor(value, value)).isNull()
        }
        assertThat(sheetHapticFor(SheetValue.Hidden, SheetValue.Hidden)).isNull()
    }
}
