package com.twilighty.lmusic.presentation.haptics

import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test

class HapticRateLimiterTest {

    private var now = 0L
    private val limiter = HapticRateLimiter { now }

    @Test
    fun `first event of every kind passes even at time zero`() {
        // Spread them out so the shared light-tick window does not apply.
        HapticEvent.entries.forEach { event ->
            assertThat(limiter.tryAcquire(event)).isTrue()
            now += 1_000L
        }
    }

    @Test
    fun `slider ticks are coalesced to one per interval and extras are dropped`() {
        var played = 0
        // 200 ticks, one per millisecond: a very fast scrub.
        repeat(200) {
            if (limiter.tryAcquire(HapticEvent.SeekTick)) played++
            now += 1L
        }
        // One at t=0, then one every MIN_TICK_INTERVAL_MS.
        assertThat(played).isEqualTo((200 / HapticRateLimiter.MIN_TICK_INTERVAL_MS).toInt())
    }

    @Test
    fun `a dropped tick does not push the next one back`() {
        assertThat(limiter.tryAcquire(HapticEvent.SeekTick)).isTrue()
        now = HapticRateLimiter.MIN_TICK_INTERVAL_MS - 1
        assertThat(limiter.tryAcquire(HapticEvent.SeekTick)).isFalse()
        now = HapticRateLimiter.MIN_TICK_INTERVAL_MS
        assertThat(limiter.tryAcquire(HapticEvent.SeekTick)).isTrue()
    }

    @Test
    fun `light ticks of different kinds share one window`() {
        assertThat(limiter.tryAcquire(HapticEvent.Tap)).isTrue()
        now = 5L
        assertThat(limiter.tryAcquire(HapticEvent.Selection)).isFalse()
        now = HapticRateLimiter.MIN_TICK_INTERVAL_MS
        assertThat(limiter.tryAcquire(HapticEvent.Selection)).isTrue()
    }

    @Test
    fun `a strong event is never blocked by a light tick just before it`() {
        assertThat(limiter.tryAcquire(HapticEvent.SeekTick)).isTrue()
        now = 1L
        assertThat(limiter.tryAcquire(HapticEvent.PlayPause)).isTrue()
        assertThat(limiter.tryAcquire(HapticEvent.SeekEdge)).isTrue()
        assertThat(limiter.tryAcquire(HapticEvent.Like)).isTrue()
    }

    @Test
    fun `the same event twice in its window is a double trigger`() {
        assertThat(limiter.tryAcquire(HapticEvent.PlayPause)).isTrue()
        now = HapticRateLimiter.SAME_EVENT_WINDOW_MS - 1
        assertThat(limiter.tryAcquire(HapticEvent.PlayPause)).isFalse()
        now = HapticRateLimiter.SAME_EVENT_WINDOW_MS
        assertThat(limiter.tryAcquire(HapticEvent.PlayPause)).isTrue()
    }

    @Test
    fun `sheet and long patterns use their longer windows`() {
        assertThat(limiter.tryAcquire(HapticEvent.SheetClose)).isTrue()
        now = 249L
        assertThat(limiter.tryAcquire(HapticEvent.SheetClose)).isFalse()
        now = 250L
        assertThat(limiter.tryAcquire(HapticEvent.SheetClose)).isTrue()

        assertThat(limiter.tryAcquire(HapticEvent.Celebration)).isTrue()
        now = 250L + 449L
        assertThat(limiter.tryAcquire(HapticEvent.Celebration)).isFalse()
        now = 250L + 450L
        assertThat(limiter.tryAcquire(HapticEvent.Celebration)).isTrue()
    }

    @Test
    fun `a clock that goes backwards drops rather than throws`() {
        now = 1_000L
        assertThat(limiter.tryAcquire(HapticEvent.SeekTick)).isTrue()
        now = 900L
        assertThat(limiter.tryAcquire(HapticEvent.SeekTick)).isFalse()
        now = 1_000L + HapticRateLimiter.MIN_TICK_INTERVAL_MS
        assertThat(limiter.tryAcquire(HapticEvent.SeekTick)).isTrue()
    }
}
