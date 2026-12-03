package com.twilighty.lmusic.presentation.components.scoped

import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test

class QueueSheetSettleTest {

    private val hidden = 2400f
    private val threshold = 120f // 5% of the travel, as QueueSheetState computes it
    private val dismissTravel = queueSheetDismissTravelPx(hidden, threshold)

    private fun settlesExpanded(
        settledOffset: Float,
        totalDrag: Float,
        velocity: Float = 0f
    ) = shouldQueueSheetSettleExpanded(
        settledOffset = settledOffset,
        hiddenOffset = hidden,
        totalDrag = totalDrag,
        velocity = velocity,
        dragThresholdPx = threshold
    )

    @Nested
    inner class DismissTravel {
        @Test
        fun `is a share of the sheet travel`() {
            assertThat(dismissTravel).isWithin(0.01f).of(288f)
        }

        @Test
        fun `is never below the open threshold`() {
            assertThat(queueSheetDismissTravelPx(hiddenOffset = 300f, dragThresholdPx = 42f))
                .isEqualTo(42f)
        }
    }

    @Nested
    inner class ClosingAnOpenSheet {
        @Test
        fun `slow drag past the dismiss travel closes`() {
            // The reported bug: a slow drag used to spring back unless it covered 95% of the way.
            assertThat(settlesExpanded(settledOffset = 600f, totalDrag = 600f)).isFalse()
            assertThat(settlesExpanded(settledOffset = 300f, totalDrag = 300f, velocity = 150f))
                .isFalse()
        }

        @Test
        fun `slow drag short of the dismiss travel springs back`() {
            assertThat(settlesExpanded(settledOffset = 200f, totalDrag = 200f)).isTrue()
            assertThat(settlesExpanded(settledOffset = dismissTravel, totalDrag = dismissTravel))
                .isTrue()
        }

        @Test
        fun `downward fling closes even with little travel`() {
            assertThat(settlesExpanded(settledOffset = 40f, totalDrag = 40f, velocity = 900f))
                .isFalse()
        }

        @Test
        fun `upward fling after a long pull re-opens`() {
            assertThat(settlesExpanded(settledOffset = 900f, totalDrag = 900f, velocity = -800f))
                .isTrue()
        }

        @Test
        fun `slow release while moving back up still closes past the dismiss travel`() {
            assertThat(settlesExpanded(settledOffset = 900f, totalDrag = 900f, velocity = -100f))
                .isFalse()
        }

        @Test
        fun `pull down then back to the top stays open`() {
            assertThat(settlesExpanded(settledOffset = 0f, totalDrag = 0f)).isTrue()
        }
    }

    @Nested
    inner class OpeningAHiddenSheet {
        @Test
        fun `drag up past the threshold opens`() {
            assertThat(settlesExpanded(settledOffset = hidden - 200f, totalDrag = -200f)).isTrue()
        }

        @Test
        fun `drag up short of the threshold stays closed`() {
            assertThat(settlesExpanded(settledOffset = hidden - 60f, totalDrag = -60f)).isFalse()
        }

        @Test
        fun `quick upward flick opens with little travel`() {
            assertThat(settlesExpanded(settledOffset = hidden, totalDrag = -30f, velocity = -600f))
                .isTrue()
        }

        @Test
        fun `drag up that ends in a downward fling closes`() {
            assertThat(
                settlesExpanded(settledOffset = hidden - 500f, totalDrag = -500f, velocity = 900f)
            ).isFalse()
        }
    }

    @Nested
    inner class ShortDragFromTheMiddle {
        @Test
        fun `settles on the nearer end`() {
            assertThat(settlesExpanded(settledOffset = 1000f, totalDrag = 10f)).isTrue()
            assertThat(settlesExpanded(settledOffset = 1400f, totalDrag = -10f)).isFalse()
        }
    }

    @Nested
    inner class VelocityLimits {
        @Test
        fun `speeds at the limits are not flings`() {
            assertThat(
                settlesExpanded(
                    settledOffset = 40f,
                    totalDrag = 40f,
                    velocity = QUEUE_SHEET_FAST_DOWNWARD_VELOCITY
                )
            ).isTrue()
            assertThat(
                settlesExpanded(
                    settledOffset = hidden,
                    totalDrag = 0f,
                    velocity = QUEUE_SHEET_FAST_UPWARD_VELOCITY
                )
            ).isFalse()
        }
    }
}
