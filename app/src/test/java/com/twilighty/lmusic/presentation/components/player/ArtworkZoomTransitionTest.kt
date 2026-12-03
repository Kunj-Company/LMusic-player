package com.twilighty.lmusic.presentation.components.player

import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test

class ArtworkZoomTransitionTest {

    private val tolerance = 0.0001f
    private val width = 1000f

    @Nested
    inner class Layers {
        @Test
        fun `the old cover shrinks, blurs and fades out`() {
            assertThat(zoomOutgoingScale(0f)).isWithin(tolerance).of(1f)
            assertThat(zoomOutgoingAlpha(0f)).isWithin(tolerance).of(1f)
            assertThat(zoomOutgoingBlurDp(0f)).isEqualTo(0f)

            assertThat(zoomOutgoingScale(1f)).isWithin(tolerance).of(ZoomBlurSpec.OUT_END_SCALE)
            assertThat(zoomOutgoingAlpha(1f)).isWithin(tolerance).of(0f)
            assertThat(zoomOutgoingBlurDp(1f)).isWithin(tolerance).of(ZoomBlurSpec.MAX_BLUR_DP)
        }

        @Test
        fun `the new cover grows in from blurred to sharp and ends with no blur`() {
            assertThat(zoomIncomingScale(0f)).isWithin(tolerance).of(ZoomBlurSpec.IN_START_SCALE)
            assertThat(zoomIncomingAlpha(0f)).isWithin(tolerance).of(0f)
            assertThat(zoomIncomingBlurDp(0f)).isWithin(tolerance).of(ZoomBlurSpec.MAX_BLUR_DP)

            assertThat(zoomIncomingScale(1f)).isWithin(tolerance).of(1f)
            assertThat(zoomIncomingAlpha(1f)).isWithin(tolerance).of(1f)
            assertThat(zoomIncomingBlurDp(1f)).isEqualTo(0f)
        }

        @Test
        fun `next drifts the old cover left and brings the new one from the right`() {
            assertThat(zoomOutgoingDrift(1f, direction = 1)).isLessThan(0f)
            assertThat(zoomIncomingDrift(0f, direction = 1)).isGreaterThan(0f)
            assertThat(zoomIncomingDrift(1f, direction = 1)).isWithin(tolerance).of(0f)
        }

        @Test
        fun `previous drifts the other way and an unknown change does not drift`() {
            assertThat(zoomOutgoingDrift(1f, direction = -1)).isGreaterThan(0f)
            assertThat(zoomIncomingDrift(0f, direction = -1)).isLessThan(0f)
            assertThat(zoomOutgoingDrift(1f, direction = 0)).isWithin(tolerance).of(0f)
        }

        @Test
        fun `values outside 0 to 1 are clamped`() {
            assertThat(zoomOutgoingAlpha(-1f)).isWithin(tolerance).of(1f)
            assertThat(zoomIncomingBlurDp(2f)).isEqualTo(0f)
        }
    }

    @Nested
    inner class Swipe {
        @Test
        fun `a cover at rest has no drag blur or shrink`() {
            val progress = swipeProgress(0f, width)
            assertThat(swipeDragBlurDp(progress)).isEqualTo(0f)
            assertThat(swipeDragScale(progress)).isWithin(tolerance).of(1f)
        }

        @Test
        fun `dragging builds up to the commit distance`() {
            val commit = width * ZoomBlurSpec.SWIPE_COMMIT_FRACTION
            assertThat(swipeProgress(commit / 2f, width)).isWithin(tolerance).of(0.5f)
            assertThat(swipeProgress(-commit * 3f, width)).isWithin(tolerance).of(1f)
        }

        @Test
        fun `a long swipe left plays the next song and right the previous`() {
            val far = width * 0.4f
            assertThat(swipeReleaseDirection(-far, 0f, width)).isEqualTo(1)
            assertThat(swipeReleaseDirection(far, 0f, width)).isEqualTo(-1)
        }

        @Test
        fun `a short slow swipe springs back`() {
            assertThat(swipeReleaseDirection(-width * 0.1f, -200f, width)).isEqualTo(0)
        }

        @Test
        fun `a short fast fling changes the song`() {
            assertThat(swipeReleaseDirection(-width * 0.05f, -width * 2f, width)).isEqualTo(1)
            assertThat(swipeReleaseDirection(width * 0.05f, width * 2f, width)).isEqualTo(-1)
        }

        @Test
        fun `flinging back against a long drag cancels it`() {
            assertThat(swipeReleaseDirection(-width * 0.4f, width, width)).isEqualTo(0)
        }

        @Test
        fun `an unmeasured cover never changes the song`() {
            assertThat(swipeReleaseDirection(-500f, -5000f, 0f)).isEqualTo(0)
            assertThat(swipeProgress(500f, 0f)).isEqualTo(0f)
        }
    }

    @Nested
    inner class Direction {
        @Test
        fun `next is forwards and previous backwards`() {
            assertThat(songChangeDirection(fromIndex = 3, toIndex = 4, queueSize = 10)).isEqualTo(1)
            assertThat(songChangeDirection(fromIndex = 3, toIndex = 2, queueSize = 10)).isEqualTo(-1)
        }

        @Test
        fun `repeat all wrapping keeps its direction`() {
            assertThat(songChangeDirection(fromIndex = 9, toIndex = 0, queueSize = 10)).isEqualTo(1)
            assertThat(songChangeDirection(fromIndex = 0, toIndex = 9, queueSize = 10)).isEqualTo(-1)
        }

        @Test
        fun `jumps, unknown indices and one-song queues have no direction`() {
            assertThat(songChangeDirection(fromIndex = 1, toIndex = 8, queueSize = 10)).isEqualTo(0)
            assertThat(songChangeDirection(fromIndex = -1, toIndex = 0, queueSize = 10)).isEqualTo(0)
            assertThat(songChangeDirection(fromIndex = 0, toIndex = 0, queueSize = 1)).isEqualTo(0)
        }

        @Test
        fun `a two-song queue goes by index`() {
            assertThat(songChangeDirection(fromIndex = 0, toIndex = 1, queueSize = 2)).isEqualTo(1)
            assertThat(songChangeDirection(fromIndex = 1, toIndex = 0, queueSize = 2)).isEqualTo(-1)
        }
    }
}
