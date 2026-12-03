package com.twilighty.lmusic.presentation.haptics

import android.os.VibrationEffect

/** One step of a `VibrationEffect.Composition`: [delayMs] is the pause before this primitive starts. */
internal data class HapticPrimitive(val id: Int, val scale: Float, val delayMs: Int = 0)

/**
 * The primitive patterns for every [HapticEvent] and [HapticsLevel].
 *
 * Rule: **every pattern starts with a crisp primitive (CLICK / TICK / LOW_TICK / THUD / QUICK_FALL) and no
 * delay**, so the first thing the finger feels lands with the touch. Ramp primitives (QUICK_RISE about
 * 150 ms, SLOW_RISE about 500 ms) build up slowly, so a pattern that opens with one feels late; they may
 * only come later in a pattern. `HapticPatternsTest` checks this rule.
 */
internal object HapticPatterns {

    const val SUBTLE_SCALE = 0.55f
    const val FULL_SCALE = 1.35f
    const val STRONG_SCALE = 1.7f

    /** Primitives that ramp up from nothing: fine inside a pattern, too slow to open one. */
    fun isSlowStart(primitiveId: Int): Boolean =
        primitiveId == QUICK_RISE || primitiveId == SLOW_RISE || primitiveId == SPIN

    /** The base ("old Full") patterns. Subtle/Full/Strong scale these unless Strong has its own. */
    fun base(event: HapticEvent): List<HapticPrimitive> = when (event) {
        HapticEvent.PlayPause -> listOf(HapticPrimitive(CLICK, 0.7f))
        HapticEvent.Skip -> listOf(HapticPrimitive(CLICK, 0.5f), HapticPrimitive(TICK, 0.3f, delayMs = 35))
        HapticEvent.SeekTick -> listOf(HapticPrimitive(TICK, 0.35f))
        HapticEvent.SeekEdge -> listOf(HapticPrimitive(THUD, 0.55f))
        HapticEvent.ScrubStart -> listOf(HapticPrimitive(TICK, 0.6f))
        HapticEvent.ScrubEnd -> listOf(HapticPrimitive(CLICK, 0.4f))
        HapticEvent.VolumeStep -> listOf(HapticPrimitive(LOW_TICK, 0.5f))
        HapticEvent.ToggleOn -> listOf(HapticPrimitive(CLICK, 0.6f))
        HapticEvent.ToggleOff -> listOf(HapticPrimitive(LOW_TICK, 0.8f))
        HapticEvent.LongPress -> listOf(HapticPrimitive(THUD, 0.6f))
        HapticEvent.Like -> listOf(HapticPrimitive(CLICK, 0.9f), HapticPrimitive(TICK, 0.4f, delayMs = 45))
        HapticEvent.Unlike -> listOf(HapticPrimitive(QUICK_FALL, 0.5f))
        HapticEvent.DragLift -> listOf(HapticPrimitive(TICK, 0.7f))
        HapticEvent.DragSlot -> listOf(HapticPrimitive(TICK, 0.45f))
        HapticEvent.DragDrop -> listOf(HapticPrimitive(CLICK, 0.65f))
        HapticEvent.SwipeThreshold -> listOf(HapticPrimitive(CLICK, 0.55f))
        HapticEvent.RefreshTrigger -> listOf(HapticPrimitive(CLICK, 0.7f), HapticPrimitive(TICK, 0.35f, delayMs = 50))
        HapticEvent.Success -> listOf(HapticPrimitive(TICK, 0.5f), HapticPrimitive(CLICK, 0.8f, delayMs = 60))
        HapticEvent.Error -> listOf(
            HapticPrimitive(CLICK, 0.8f),
            HapticPrimitive(CLICK, 0.8f, delayMs = 80),
            HapticPrimitive(QUICK_FALL, 0.4f, delayMs = 20)
        )
        HapticEvent.Selection -> listOf(HapticPrimitive(TICK, 0.5f))
        HapticEvent.SheetSnap -> listOf(HapticPrimitive(LOW_TICK, 0.6f))
        HapticEvent.Tap -> listOf(HapticPrimitive(TICK, 0.3f))
        HapticEvent.SheetOpen -> listOf(HapticPrimitive(CLICK, 0.4f))
        HapticEvent.SheetClose -> listOf(
            HapticPrimitive(QUICK_FALL, 0.4f),
            HapticPrimitive(LOW_TICK, 0.3f, delayMs = 10)
        )
        HapticEvent.PageChange -> listOf(HapticPrimitive(TICK, 0.45f))
        HapticEvent.Celebration -> listOf(
            HapticPrimitive(TICK, 0.35f),
            HapticPrimitive(TICK, 0.5f, delayMs = 60),
            HapticPrimitive(CLICK, 0.6f, delayMs = 60),
            HapticPrimitive(QUICK_RISE, 0.35f, delayMs = 40),
            HapticPrimitive(CLICK, 0.75f, delayMs = 20)
        )
        HapticEvent.Chime -> listOf(HapticPrimitive(TICK, 0.2f), HapticPrimitive(TICK, 0.15f, delayMs = 140))
        HapticEvent.Heartbeat -> listOf(
            HapticPrimitive(CLICK, 0.6f),
            HapticPrimitive(LOW_TICK, 0.45f, delayMs = 110)
        )
    }

    /** Hand-tuned, richer patterns for Strong. Null = base pattern x [STRONG_SCALE]. */
    fun strong(event: HapticEvent): List<HapticPrimitive>? = when (event) {
        HapticEvent.PlayPause -> listOf(HapticPrimitive(CLICK, 1f), HapticPrimitive(LOW_TICK, 0.6f, delayMs = 30))
        HapticEvent.Skip -> listOf(HapticPrimitive(CLICK, 1f), HapticPrimitive(TICK, 0.6f, delayMs = 35))
        HapticEvent.Like -> listOf(
            HapticPrimitive(CLICK, 0.8f),
            HapticPrimitive(CLICK, 1f, delayMs = 60),
            HapticPrimitive(THUD, 0.7f, delayMs = 40)
        )
        HapticEvent.Unlike -> listOf(HapticPrimitive(QUICK_FALL, 0.8f))
        HapticEvent.ToggleOn -> listOf(HapticPrimitive(CLICK, 1f), HapticPrimitive(TICK, 0.5f, delayMs = 40))
        HapticEvent.ToggleOff -> listOf(HapticPrimitive(QUICK_FALL, 0.85f))
        HapticEvent.Success -> listOf(
            HapticPrimitive(TICK, 0.6f),
            HapticPrimitive(CLICK, 0.75f, delayMs = 55),
            HapticPrimitive(CLICK, 1f, delayMs = 55)
        )
        HapticEvent.Error -> listOf(HapticPrimitive(THUD, 1f), HapticPrimitive(LOW_TICK, 0.8f, delayMs = 60))
        HapticEvent.LongPress -> listOf(HapticPrimitive(CLICK, 1f), HapticPrimitive(THUD, 0.8f, delayMs = 10))
        HapticEvent.RefreshTrigger -> listOf(HapticPrimitive(CLICK, 1f), HapticPrimitive(TICK, 0.6f, delayMs = 50))
        HapticEvent.SeekTick -> listOf(HapticPrimitive(TICK, 0.7f))
        HapticEvent.SheetSnap -> listOf(HapticPrimitive(THUD, 0.6f))
        HapticEvent.Tap -> listOf(HapticPrimitive(TICK, 0.55f))
        HapticEvent.Selection -> listOf(HapticPrimitive(TICK, 0.8f))
        HapticEvent.DragLift -> listOf(HapticPrimitive(CLICK, 0.85f), HapticPrimitive(TICK, 0.45f, delayMs = 30))
        HapticEvent.DragDrop -> listOf(HapticPrimitive(CLICK, 1f), HapticPrimitive(LOW_TICK, 0.5f, delayMs = 25))
        HapticEvent.SheetOpen -> listOf(HapticPrimitive(CLICK, 0.75f), HapticPrimitive(LOW_TICK, 0.4f, delayMs = 25))
        HapticEvent.SheetClose -> listOf(
            HapticPrimitive(QUICK_FALL, 0.7f),
            HapticPrimitive(LOW_TICK, 0.5f, delayMs = 15)
        )
        HapticEvent.PageChange -> listOf(HapticPrimitive(TICK, 0.75f))
        HapticEvent.Celebration -> listOf(
            HapticPrimitive(TICK, 0.6f),
            HapticPrimitive(TICK, 0.8f, delayMs = 55),
            HapticPrimitive(CLICK, 0.9f, delayMs = 55),
            HapticPrimitive(QUICK_RISE, 0.6f, delayMs = 40),
            HapticPrimitive(CLICK, 1f, delayMs = 20),
            HapticPrimitive(THUD, 0.5f, delayMs = 60)
        )
        // Chime stays soft on purpose: it fires while the user is focusing.
        HapticEvent.Chime -> listOf(HapticPrimitive(TICK, 0.3f), HapticPrimitive(TICK, 0.22f, delayMs = 140))
        HapticEvent.Heartbeat -> listOf(
            HapticPrimitive(CLICK, 1f),
            HapticPrimitive(THUD, 0.7f, delayMs = 100),
            HapticPrimitive(LOW_TICK, 0.5f, delayMs = 220)
        )
        else -> null
    }

    /** The pattern for [event] at [level], with scales already clamped to what the vibrator accepts. */
    fun primitivesFor(event: HapticEvent, level: HapticsLevel): List<HapticPrimitive> {
        val raw = if (level == HapticsLevel.STRONG) strong(event) else null
        val pattern = raw ?: run {
            val scale = when (level) {
                HapticsLevel.SUBTLE -> SUBTLE_SCALE
                HapticsLevel.FULL -> FULL_SCALE
                HapticsLevel.STRONG -> STRONG_SCALE
                HapticsLevel.OFF -> 0f
            }
            // Chime must stay very soft at every level.
            val effective = if (event == HapticEvent.Chime) scale.coerceAtMost(1.2f) else scale
            base(event).map { it.copy(scale = it.scale * effective) }
        }
        return pattern.map { it.copy(scale = it.scale.coerceIn(0.05f, 1f)) }
    }
}

// Composition primitive ids (plain vals: KSP chokes on const vals that reference Java fields here).
private val CLICK: Int get() = VibrationEffect.Composition.PRIMITIVE_CLICK
private val TICK: Int get() = VibrationEffect.Composition.PRIMITIVE_TICK
private val LOW_TICK: Int get() = VibrationEffect.Composition.PRIMITIVE_LOW_TICK
private val THUD: Int get() = VibrationEffect.Composition.PRIMITIVE_THUD
private val QUICK_RISE: Int get() = VibrationEffect.Composition.PRIMITIVE_QUICK_RISE
private val QUICK_FALL: Int get() = VibrationEffect.Composition.PRIMITIVE_QUICK_FALL
private val SLOW_RISE: Int get() = VibrationEffect.Composition.PRIMITIVE_SLOW_RISE
private val SPIN: Int get() = VibrationEffect.Composition.PRIMITIVE_SPIN
