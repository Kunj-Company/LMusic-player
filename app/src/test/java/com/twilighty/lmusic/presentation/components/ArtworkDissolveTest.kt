package com.twilighty.lmusic.presentation.components

import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test

class ArtworkDissolveTest {

    private val tolerance = 0.0001f

    @Nested
    inner class LayerValues {
        @Test
        fun `outgoing cover goes from sharp and opaque to blurred and gone`() {
            assertThat(outgoingArtworkAlpha(0f)).isWithin(tolerance).of(1f)
            assertThat(outgoingArtworkBlurDp(0f)).isEqualTo(0f)
            assertThat(outgoingArtworkScale(0f)).isWithin(tolerance).of(1f)

            assertThat(outgoingArtworkAlpha(1f)).isWithin(tolerance).of(0f)
            assertThat(outgoingArtworkBlurDp(1f)).isWithin(tolerance).of(24f)
            assertThat(outgoingArtworkScale(1f)).isWithin(tolerance).of(0.96f)
        }

        @Test
        fun `incoming cover goes from blurred and invisible to sharp and opaque`() {
            assertThat(incomingArtworkAlpha(0f)).isWithin(tolerance).of(0f)
            assertThat(incomingArtworkBlurDp(0f)).isWithin(tolerance).of(24f)
            assertThat(incomingArtworkScale(0f)).isWithin(tolerance).of(1.04f)

            assertThat(incomingArtworkAlpha(1f)).isWithin(tolerance).of(1f)
            assertThat(incomingArtworkScale(1f)).isWithin(tolerance).of(1f)
        }

        @Test
        fun `blur is exactly zero when the incoming cover has settled`() {
            assertThat(incomingArtworkBlurDp(1f)).isEqualTo(0f)
        }

        @Test
        fun `out of range progress is clamped`() {
            assertThat(outgoingArtworkAlpha(1.4f)).isWithin(tolerance).of(0f)
            assertThat(incomingArtworkAlpha(-0.3f)).isWithin(tolerance).of(0f)
            assertThat(incomingArtworkBlurDp(2f)).isEqualTo(0f)
            assertThat(outgoingArtworkScale(-1f)).isWithin(tolerance).of(1f)
        }

        @Test
        fun `timing adds up to about 420 ms`() {
            val total = ArtworkDissolveSpec.INCOMING_DELAY_MS + ArtworkDissolveSpec.INCOMING_MS
            assertThat(total).isAtLeast(350)
            assertThat(total).isAtMost(450)
            assertThat(ArtworkDissolveSpec.OUTGOING_MS).isAtMost(total)
        }
    }

    @Nested
    inner class PageSync {
        private fun decide(
            current: Int,
            target: Int,
            sameSongMoved: Boolean = false,
            visible: Boolean = true,
            reduceMotion: Boolean = false
        ) = decideArtworkPageSync(current, target, sameSongMoved, visible, reduceMotion)

        @Test
        fun `a swipe that already landed on the page gets no second animation`() {
            assertThat(decide(current = 4, target = 4)).isEqualTo(ArtworkPageSync.NONE)
        }

        @Test
        fun `button, auto-advance and queue picks dissolve`() {
            assertThat(decide(current = 4, target = 5)).isEqualTo(ArtworkPageSync.DISSOLVE)
            assertThat(decide(current = 4, target = 3)).isEqualTo(ArtworkPageSync.DISSOLVE)
            assertThat(decide(current = 4, target = 19)).isEqualTo(ArtworkPageSync.DISSOLVE)
        }

        @Test
        fun `the same song moving to another index jumps without a dissolve`() {
            assertThat(decide(current = 4, target = 9, sameSongMoved = true))
                .isEqualTo(ArtworkPageSync.JUMP)
        }

        @Test
        fun `a hidden player jumps`() {
            assertThat(decide(current = 4, target = 5, visible = false))
                .isEqualTo(ArtworkPageSync.JUMP)
        }

        @Test
        fun `reduced motion swaps instantly`() {
            assertThat(decide(current = 4, target = 5, reduceMotion = true))
                .isEqualTo(ArtworkPageSync.JUMP)
        }

        @Test
        fun `nothing happens on the same page even when hidden or reduced`() {
            assertThat(decide(current = 2, target = 2, visible = false, reduceMotion = true))
                .isEqualTo(ArtworkPageSync.NONE)
        }
    }

    @Nested
    inner class SettleSelection {
        @Test
        fun `a user swipe to another page selects that song`() {
            assertThat(
                settleSelectsSong(scrollObserved = true, settledPage = 5, lastSyncedPage = 4, currentSongPage = 4)
            ).isTrue()
        }

        @Test
        fun `a swipe that returns to the same page selects nothing`() {
            assertThat(
                settleSelectsSong(scrollObserved = true, settledPage = 4, lastSyncedPage = 4, currentSongPage = 4)
            ).isFalse()
        }

        @Test
        fun `a programmatic jump to the predicted page selects nothing while the player catches up`() {
            // Next was pressed: the pager was put on 5, the player still reports 4.
            assertThat(
                settleSelectsSong(scrollObserved = true, settledPage = 5, lastSyncedPage = 5, currentSongPage = 4)
            ).isFalse()
        }

        @Test
        fun `the old page never sends the player back while the new cover is loading`() {
            // Auto-advance: the player is on 5, the pager still rests on 4.
            assertThat(
                settleSelectsSong(scrollObserved = true, settledPage = 4, lastSyncedPage = 4, currentSongPage = 5)
            ).isFalse()
        }

        @Test
        fun `a restarted collector without a scroll selects nothing`() {
            assertThat(
                settleSelectsSong(scrollObserved = false, settledPage = 3, lastSyncedPage = 4, currentSongPage = 5)
            ).isFalse()
        }

        @Test
        fun `swiping onto the song the player already moved to selects nothing`() {
            assertThat(
                settleSelectsSong(scrollObserved = true, settledPage = 5, lastSyncedPage = 4, currentSongPage = 5)
            ).isFalse()
        }

        @Test
        fun `a swipe away during the wait still wins`() {
            assertThat(
                settleSelectsSong(scrollObserved = true, settledPage = 3, lastSyncedPage = 4, currentSongPage = 5)
            ).isTrue()
        }
    }

    @Nested
    inner class Retargeting {
        @Test
        fun `an idle carousel starts a full dissolve from the shown cover`() {
            val start = planArtworkDissolve(inFlight = false, outgoingProgress = 1f, incomingProgress = 1f)

            assertThat(start.keepOutgoing).isFalse()
            assertThat(start.outgoingProgress).isEqualTo(0f)
            assertThat(start.outgoingDurationMs).isEqualTo(ArtworkDissolveSpec.OUTGOING_MS)
            assertThat(start.incomingDelayMs).isEqualTo(ArtworkDissolveSpec.INCOMING_DELAY_MS)
        }

        @Test
        fun `an early retarget keeps the old cover and drops the intermediate one`() {
            // Old cover at alpha 0.7, intermediate cover at alpha 0.1.
            val start = planArtworkDissolve(inFlight = true, outgoingProgress = 0.3f, incomingProgress = 0.1f)

            assertThat(start.keepOutgoing).isTrue()
            assertThat(start.outgoingProgress).isWithin(tolerance).of(0.3f)
            assertThat(start.incomingDelayMs).isEqualTo(0)
        }

        @Test
        fun `a late retarget fades the intermediate cover out from the look it already has`() {
            // Old cover at alpha 0.1, intermediate cover at alpha 0.8 with 20% of the blur left.
            val start = planArtworkDissolve(inFlight = true, outgoingProgress = 0.9f, incomingProgress = 0.8f)

            assertThat(start.keepOutgoing).isFalse()
            assertThat(outgoingArtworkAlpha(start.outgoingProgress))
                .isWithin(tolerance).of(incomingArtworkAlpha(0.8f))
            assertThat(outgoingArtworkBlurDp(start.outgoingProgress))
                .isWithin(tolerance).of(incomingArtworkBlurDp(0.8f))
        }

        @Test
        fun `the outgoing layer is never the less visible cover`() {
            val steps = listOf(0f, 0.1f, 0.25f, 0.5f, 0.75f, 0.9f, 1f)
            for (out in steps) {
                for (incoming in steps) {
                    val start = planArtworkDissolve(inFlight = true, outgoingProgress = out, incomingProgress = incoming)
                    val startAlpha = outgoingArtworkAlpha(start.outgoingProgress)
                    val best = maxOf(outgoingArtworkAlpha(out), incomingArtworkAlpha(incoming))
                    assertThat(startAlpha).isWithin(tolerance).of(best)
                }
            }
        }

        @Test
        fun `a retarget shortens the outgoing fade to what is left`() {
            val half = planArtworkDissolve(inFlight = true, outgoingProgress = 0.5f, incomingProgress = 0f)
            assertThat(half.outgoingDurationMs).isEqualTo(ArtworkDissolveSpec.OUTGOING_MS / 2)

            val done = planArtworkDissolve(inFlight = true, outgoingProgress = 1f, incomingProgress = 0f)
            assertThat(done.outgoingDurationMs).isAtLeast(1)
        }

        @Test
        fun `a retarget after the incoming cover fully arrived behaves like a fresh start`() {
            val start = planArtworkDissolve(inFlight = true, outgoingProgress = 1f, incomingProgress = 1f)

            assertThat(start.keepOutgoing).isFalse()
            assertThat(start.outgoingProgress).isWithin(tolerance).of(0f)
            assertThat(start.outgoingDurationMs).isEqualTo(ArtworkDissolveSpec.OUTGOING_MS)
        }
    }

    @Nested
    inner class OutgoingSlot {
        @Test
        fun `the focused item fades out the cover that was focused before`() {
            assertThat(outgoingArtworkIndex(itemIndex = 5, targetPage = 5, anchorPage = 4)).isEqualTo(4)
            assertThat(outgoingArtworkIndex(itemIndex = 12, targetPage = 12, anchorPage = 3)).isEqualTo(3)
        }

        @Test
        fun `peek items fade out the cover that was in the same slot`() {
            // Jump 4 → 9: the next-peek item (10) replaces the old next-peek cover (5).
            assertThat(outgoingArtworkIndex(itemIndex = 10, targetPage = 9, anchorPage = 4)).isEqualTo(5)
            assertThat(outgoingArtworkIndex(itemIndex = 8, targetPage = 9, anchorPage = 4)).isEqualTo(3)
        }

        @Test
        fun `a slot that had no cover gives an index outside the queue`() {
            assertThat(outgoingArtworkIndex(itemIndex = 0, targetPage = 1, anchorPage = 0)).isEqualTo(-1)
        }
    }
}
