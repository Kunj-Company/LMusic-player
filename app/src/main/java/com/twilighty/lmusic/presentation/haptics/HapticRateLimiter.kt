package com.twilighty.lmusic.presentation.haptics

/**
 * Decides whether a haptic event may play *now*. It only ever drops an event, it never postpones one:
 * a haptic that arrives late is worse than one that is skipped.
 *
 * - The first event of each kind always passes.
 * - The same event again inside its window is a double trigger and is dropped.
 * - Light ticks (slider steps, selection, taps) share one window, so a fast drag gives at most one tick
 *   every [MIN_TICK_INTERVAL_MS] and ticks never queue up behind each other in the vibrator.
 * - A dropped event does not extend any window, so a steady stream still ticks at the full rate.
 *
 * Plain Kotlin with an injected clock so it can be unit tested on the JVM.
 */
internal class HapticRateLimiter(private val clock: () -> Long) {

    private val lastEventTime = LongArray(HapticEvent.entries.size) { NEVER }
    private var lastLightTickTime = NEVER

    @Synchronized
    fun tryAcquire(event: HapticEvent): Boolean {
        val now = clock()
        val index = event.ordinal
        if (elapsedSince(lastEventTime[index], now) < sameEventWindowMs(event)) return false
        val light = isLightTick(event)
        if (light && elapsedSince(lastLightTickTime, now) < MIN_TICK_INTERVAL_MS) return false
        lastEventTime[index] = now
        if (light) lastLightTickTime = now
        return true
    }

    private fun elapsedSince(last: Long, now: Long): Long =
        if (last == NEVER) Long.MAX_VALUE else (now - last).coerceAtLeast(0L)

    companion object {
        /** Shortest gap between two light ticks of any kind. */
        const val MIN_TICK_INTERVAL_MS = 25L
        /** Shortest gap between two identical events (double trigger guard). */
        const val SAME_EVENT_WINDOW_MS = 25L

        private const val NEVER = Long.MIN_VALUE

        fun isLightTick(event: HapticEvent): Boolean = when (event) {
            HapticEvent.SeekTick, HapticEvent.VolumeStep, HapticEvent.DragSlot,
            HapticEvent.Selection, HapticEvent.SheetSnap, HapticEvent.Tap, HapticEvent.PageChange -> true
            else -> false
        }

        /** Same-event window. Long patterns and sheet moves get a longer one so they never stack. */
        fun sameEventWindowMs(event: HapticEvent): Long = when (event) {
            HapticEvent.Celebration, HapticEvent.Heartbeat, HapticEvent.Chime -> 450L
            HapticEvent.SheetOpen, HapticEvent.SheetClose -> 250L
            HapticEvent.Success, HapticEvent.Error -> 150L
            HapticEvent.PageChange -> 80L
            else -> SAME_EVENT_WINDOW_MS
        }
    }
}
