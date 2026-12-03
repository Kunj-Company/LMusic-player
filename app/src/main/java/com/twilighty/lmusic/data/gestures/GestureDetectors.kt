package com.twilighty.lmusic.data.gestures

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/** Standard gravity in m/s². */
const val STANDARD_GRAVITY = 9.80665f

/**
 * How hard a shake must be. Thresholds are peaks of linear acceleration (gravity removed) that
 * every stroke of the shake must reach.
 */
enum class ShakeSensitivity(val label: String, val thresholdG: Float) {
    LOW("Low", 2.6f),
    MEDIUM("Medium", 2.0f),
    HIGH("High", 1.5f);

    val thresholdMs2: Float get() = thresholdG * STANDARD_GRAVITY

    /** Screen off (phone may be carried): every level needs a firmer shake. */
    val screenOffThresholdMs2: Float get() = (thresholdG + SCREEN_OFF_EXTRA_G) * STANDARD_GRAVITY

    private companion object {
        const val SCREEN_OFF_EXTRA_G = 0.4f
    }
}

/**
 * The shake threshold a sensor can actually reach. An accelerometer that measures up to
 * [sensorMaxRangeMs2] per axis (gravity included) clips harder shakes, so the wanted threshold is
 * lowered to 80 % of what is left above gravity, but never below 1.2 g (walking strength).
 * An unknown range (0 or NaN) leaves the threshold alone.
 */
fun usableShakeThresholdMs2(wantedMs2: Float, sensorMaxRangeMs2: Float): Float {
    if (!(sensorMaxRangeMs2 > 0f)) return wantedMs2
    val reachable = (sensorMaxRangeMs2 - STANDARD_GRAVITY) * 0.8f
    return min(wantedMs2, max(reachable, 1.2f * STANDARD_GRAVITY))
}

/**
 * Pure shake detector. Feed it raw accelerometer samples (m/s², gravity included) with their
 * timestamps; it removes gravity itself with a low-pass estimate ([gravityTimeConstantMs]).
 *
 * A shake is the phone going back and forth: a "stroke" starts when the linear acceleration
 * reaches the threshold, and the next stroke must point the opposite way (more than 120° from the
 * last one) and start between [minStrokeIntervalMs] and [maxStrokeIntervalMs] after it.
 * [requiredStrokes] alternating strokes fire a shake ([strictRequiredStrokes] at
 * [strictThresholdMs2] in strict mode, used with the screen off).
 *
 * Why direction matters: steps, bumps and setting the phone down are jolts in one direction (or a
 * very fast ring), and arm swing while walking or jogging reverses slower than the interval, so
 * none of them build a chain. A plain "two strong peaks" rule fires on all of them.
 *
 * One shake fires once: after firing nothing fires for [cooldownMs], and not before the phone has
 * been calm for [quietMs], however long the user keeps shaking.
 */
class ShakeDetector(
    var thresholdMs2: Float = ShakeSensitivity.MEDIUM.thresholdMs2,
    var strictThresholdMs2: Float = ShakeSensitivity.MEDIUM.screenOffThresholdMs2,
    private val requiredStrokes: Int = 3,
    private val strictRequiredStrokes: Int = 4,
    private val minStrokeIntervalMs: Long = 50L,
    private val maxStrokeIntervalMs: Long = 280L,
    private val cooldownMs: Long = 2_000L,
    private val quietMs: Long = 400L,
    private val rearmFraction: Float = 0.6f,
    private val gravityTimeConstantMs: Float = 300f,
    private val maxSampleGapMs: Long = 500L,
) {
    private val gravity = FloatArray(3)
    private var hasGravity = false
    private var lastSampleMs = 0L

    private val strokeDirection = FloatArray(3)
    private var strokeCount = 0
    private var strokeStartMs = 0L
    private var inStroke = false

    private var lastShakeMs: Long? = null
    private var lastStrongMs = 0L
    private var waitingForQuiet = false

    /**
     * Returns true exactly when a shake is detected.
     *
     * @param strict use the firmer screen-off rule.
     * @param blocked the phone is covered (pocket or bag): the sample only updates the gravity
     *   estimate and pending strokes are forgotten.
     */
    fun onSample(
        x: Float,
        y: Float,
        z: Float,
        timeMs: Long,
        strict: Boolean = false,
        blocked: Boolean = false,
    ): Boolean {
        if (x.isNaN() || y.isNaN() || z.isNaN()) return false

        val dt = timeMs - lastSampleMs
        if (!hasGravity || dt < 0L || dt > maxSampleGapMs) {
            // First sample, or the stream was interrupted: start the gravity estimate again.
            gravity[0] = x; gravity[1] = y; gravity[2] = z
            hasGravity = true
            lastSampleMs = timeMs
            strokeCount = 0
            inStroke = false
            return false
        }
        lastSampleMs = timeMs
        val keep = gravityTimeConstantMs / (gravityTimeConstantMs + dt)
        gravity[0] = keep * gravity[0] + (1f - keep) * x
        gravity[1] = keep * gravity[1] + (1f - keep) * y
        gravity[2] = keep * gravity[2] + (1f - keep) * z

        val lx = x - gravity[0]
        val ly = y - gravity[1]
        val lz = z - gravity[2]
        val magnitude = sqrt(lx * lx + ly * ly + lz * lz)

        if (blocked) {
            strokeCount = 0
            inStroke = false
            return false
        }

        val threshold = if (strict) strictThresholdMs2 else thresholdMs2
        if (magnitude < threshold || magnitude <= 0f) {
            if (magnitude < threshold * rearmFraction) inStroke = false
            if (waitingForQuiet && timeMs - lastStrongMs >= quietMs) waitingForQuiet = false
            return false
        }

        lastStrongMs = timeMs
        val wasInStroke = inStroke
        inStroke = true
        val dx = lx / magnitude
        val dy = ly / magnitude
        val dz = lz / magnitude

        if (strokeCount == 0) {
            startChain(dx, dy, dz, timeMs)
            return false
        }

        val cos = dx * strokeDirection[0] + dy * strokeDirection[1] + dz * strokeDirection[2]
        val sinceStroke = timeMs - strokeStartMs
        if (cos >= REVERSAL_COS) {
            // Same way as the current stroke: either still that stroke, or a new jolt the same way
            // (a step, a bump), which starts over.
            if (!wasInStroke) startChain(dx, dy, dz, timeMs)
            return false
        }
        if (cos > -REVERSAL_COS) return false // sideways: neither the same stroke nor a reversal
        if (sinceStroke < minStrokeIntervalMs) return false // an impact ringing, not a hand
        if (sinceStroke > maxStrokeIntervalMs) {
            // Too slow to be a shake (arm swing, turning the phone over): start over from here.
            startChain(dx, dy, dz, timeMs)
            return false
        }

        strokeCount++
        strokeDirection[0] = dx; strokeDirection[1] = dy; strokeDirection[2] = dz
        strokeStartMs = timeMs
        if (strokeCount < (if (strict) strictRequiredStrokes else requiredStrokes)) return false

        strokeCount = 0
        val last = lastShakeMs
        if (waitingForQuiet || (last != null && timeMs - last < cooldownMs)) return false
        lastShakeMs = timeMs
        waitingForQuiet = true
        return true
    }

    private fun startChain(dx: Float, dy: Float, dz: Float, timeMs: Long) {
        strokeCount = 1
        strokeDirection[0] = dx; strokeDirection[1] = dy; strokeDirection[2] = dz
        strokeStartMs = timeMs
    }

    /**
     * Sensors were unregistered. Forgets pending strokes and the gravity estimate, but keeps the
     * cooldown: re-registering must not allow an instant second skip.
     */
    fun reset() {
        strokeCount = 0
        inStroke = false
        hasGravity = false
    }

    private companion object {
        /** Directions closer than 60° count as "the same way", further than 120° as a reversal. */
        const val REVERSAL_COS = 0.5f
    }
}

/**
 * What the proximity sensor said at a given moment. Accelerometer samples arrive in batches up to
 * a second late with the screen off, so each one must be judged against the proximity reading of
 * its own time, not the newest one (a phone being laid face-down is "far" in the air and "near"
 * once it touches the table).
 */
class ProximityTimeline {
    private var current: Boolean? = null
    private var previous: Boolean? = null
    private var changedAtMs = Long.MIN_VALUE

    /** The newest reading; null when there is no sensor or no reading yet. */
    val latest: Boolean? get() = current

    /**
     * True once the sensor has reported "near" at least once. Until then a "far" reading is not
     * proof of anything: some phones have a virtual proximity sensor that only works in calls.
     * Survives [clear].
     */
    var everNear: Boolean = false
        private set

    fun update(near: Boolean, timeMs: Long) {
        if (near) everNear = true
        if (near == current) return
        previous = current
        current = near
        changedAtMs = timeMs
    }

    /** The reading that was valid at [timeMs] (one change back at most). */
    fun at(timeMs: Long): Boolean? = if (timeMs >= changedAtMs) current else previous

    /** The sensor was unregistered: readings are unknown again. */
    fun clear() {
        current = null
        previous = null
        changedAtMs = Long.MIN_VALUE
    }
}

/**
 * Pure face-down debouncer. Feed it the accelerometer vector (m/s²; z = +9.8 screen up, −9.8
 * screen down) and, when a proximity sensor exists, whether it reports "near".
 *
 * "Face-down" means lying flat and still with the screen down: z below [faceDownZ], the
 * horizontal part sqrt(x² + y²) below [maxTiltMs2], the overall magnitude close to gravity, and
 * the vector staying within a tolerance of where the rest started. A phone standing upright in a
 * pocket (z ≈ 0) can never qualify. The rest timer runs whatever proximity says, so a "near"
 * that arrives a little after the phone touched down does not start the wait over.
 *
 * How long it must rest depends on what the proximity sensor says:
 * - "near" (the table covers the sensor): [nearHoldMs]. This is the fast path.
 * - no sensor / no reading: [holdMs].
 * - "far" from a sensor that has never reported near (`proximityReliable = false`; some phones
 *   have a proximity sensor that only runs in calls): it must lie stiller
 *   ([unverifiedStableToleranceMs2]) for [unverifiedHoldMs].
 * - "far" from a sensor known to work: never (the screen is against nothing: reading in bed
 *   with the phone held above the face).
 *
 * Pocket: the detector arms only while the phone is NOT covered and not face-down, and disarms
 * again when it stays covered for [coveredDisarmMs] without being face-down (it went into a
 * pocket or bag). So a carried phone never pauses, even when its owner sits or lies down so that
 * it ends up screen-down. Being laid on a table covers the sensor only in the last centimetres,
 * when it is already screen-down, so that stays armed.
 *
 * Events:
 * - [Event.FACE_DOWN] fires once per placement, and only after the phone was seen not face-down
 *   first (so registering while already face-down never pauses).
 * - [Event.FACE_UP] fires after a FACE_DOWN, once z stays above [faceUpZ] for [upHoldMs]. The
 *   gap between [faceDownZ] and [faceUpZ] is the hysteresis: wobbling near either never toggles.
 */
class FaceDownDetector(
    private val faceDownZ: Float = -8.6f,
    private val maxTiltMs2: Float = 3.4f,
    private val maxMagnitudeErrorMs2: Float = 1.5f,
    private val stableToleranceMs2: Float = 1.2f,
    private val nearHoldMs: Long = 300L,
    private val holdMs: Long = 600L,
    private val faceUpZ: Float = 2.0f,
    private val upHoldMs: Long = 400L,
    private val rearmZ: Float = -5.0f,
    private val unverifiedHoldMs: Long = 1_000L,
    private val unverifiedStableToleranceMs2: Float = 0.8f,
    private val coveredDisarmMs: Long = 600L,
) {
    enum class Event { FACE_DOWN, FACE_UP }

    /** How long the vector has stayed within [tolerance] of where it came to rest. */
    private class StillHold(private val tolerance: Float) {
        private var sinceMs: Long? = null
        private val start = FloatArray(3)

        /** Returns the milliseconds rested so far; a move beyond the tolerance starts over at 0. */
        fun update(x: Float, y: Float, z: Float, timeMs: Long): Long {
            val since = sinceMs
            if (since != null) {
                val dx = x - start[0]
                val dy = y - start[1]
                val dz = z - start[2]
                if (sqrt(dx * dx + dy * dy + dz * dz) <= tolerance) return timeMs - since
            }
            sinceMs = timeMs
            start[0] = x; start[1] = y; start[2] = z
            return 0L
        }

        fun clear() {
            sinceMs = null
        }
    }

    private var armed = false
    private var faceDown = false
    private var upSinceMs: Long? = null
    private var coveredSinceMs: Long? = null
    private val rest = StillHold(stableToleranceMs2)
    private val strictRest = StillHold(unverifiedStableToleranceMs2)

    val isFaceDown: Boolean get() = faceDown

    fun onSample(
        x: Float,
        y: Float,
        z: Float,
        timeMs: Long,
        proximityNear: Boolean? = null,
        proximityReliable: Boolean = true,
    ): Event? {
        if (x.isNaN() || y.isNaN() || z.isNaN()) return null

        if (z > rearmZ) {
            if (proximityNear == true) {
                // Covered while not face-down: a hand for a moment, or a pocket if it lasts.
                val since = coveredSinceMs ?: timeMs.also { coveredSinceMs = it }
                if (timeMs - since >= coveredDisarmMs) armed = false
            } else {
                coveredSinceMs = null
                armed = true
            }
            rest.clear()
            strictRest.clear()
        } else {
            coveredSinceMs = null
        }

        if (faceDown) {
            if (z > faceUpZ) {
                val since = upSinceMs ?: timeMs.also { upSinceMs = it }
                if (timeMs - since >= upHoldMs) {
                    faceDown = false
                    upSinceMs = null
                    return Event.FACE_UP
                }
            } else {
                upSinceMs = null
            }
            return null
        }

        val flatDown = z < faceDownZ &&
            sqrt(x * x + y * y) < maxTiltMs2 &&
            abs(sqrt(x * x + y * y + z * z) - STANDARD_GRAVITY) < maxMagnitudeErrorMs2
        if (!armed || !flatDown) {
            rest.clear()
            strictRest.clear()
            return null
        }

        val restedMs = rest.update(x, y, z, timeMs)
        val strictRestedMs = strictRest.update(x, y, z, timeMs)
        val ready = when (proximityNear) {
            true -> restedMs >= nearHoldMs
            null -> restedMs >= holdMs
            false -> !proximityReliable && strictRestedMs >= unverifiedHoldMs
        }
        if (!ready) return null

        armed = false
        faceDown = true
        upSinceMs = null
        rest.clear()
        strictRest.clear()
        return Event.FACE_DOWN
    }

    /**
     * Sensors were unregistered. Forgets timers; the next placement must start face-up again.
     * With [keepFaceDown] a pending FACE_UP (for "resume when face-up") survives the gap.
     */
    fun reset(keepFaceDown: Boolean = false) {
        armed = false
        if (!keepFaceDown) faceDown = false
        upSinceMs = null
        coveredSinceMs = null
        rest.clear()
        strictRest.clear()
    }
}

/**
 * Remembers that playback was paused by turning the phone face-down, so that turning it back up
 * resumes only then: never after a pause the user made another way, never after the user already
 * started playback again, and only within [resumeWindowMs].
 */
class FlipPauseLatch(private val resumeWindowMs: Long = 2 * 60 * 1000L) {
    private var pausedAtMs: Long? = null

    /** The face-down gesture is pausing playback now. */
    fun onFlipPaused(nowMs: Long) {
        pausedAtMs = nowMs
    }

    /** Playback started some other way, or the setting was turned off. */
    fun clear() {
        pausedAtMs = null
    }

    /** Whether a face-up turn would resume right now. */
    fun isWaiting(nowMs: Long): Boolean {
        val pausedAt = pausedAtMs ?: return false
        if (nowMs - pausedAt > resumeWindowMs) {
            pausedAtMs = null
            return false
        }
        return true
    }

    /** Milliseconds until the window closes; 0 when not waiting. */
    fun remainingMs(nowMs: Long): Long {
        if (!isWaiting(nowMs)) return 0L
        val pausedAt = pausedAtMs ?: return 0L
        return (resumeWindowMs - (nowMs - pausedAt)).coerceAtLeast(0L)
    }

    /** The phone was turned face-up: returns whether to resume, and stops waiting either way. */
    fun consumeResume(nowMs: Long): Boolean {
        val waiting = isWaiting(nowMs)
        pausedAtMs = null
        return waiting
    }
}
