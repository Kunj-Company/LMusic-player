package com.twilighty.lmusic.data.gestures

import com.google.common.truth.Truth.assertThat
import kotlin.math.PI
import kotlin.math.sin
import kotlin.math.sqrt
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.EnumSource

/** Synthetic sensor traces through the pure gesture detectors (no Android classes). */
class GestureDetectorsTest {

    private val g = STANDARD_GRAVITY

    /** One accelerometer sample: time in ms, acceleration in m/s² (gravity included). */
    private data class Sample(val t: Long, val x: Float, val y: Float, val z: Float)

    @Nested
    inner class Shake {
        private val stepMs = 20L // 50 Hz, the rate the controller asks for

        private fun detector(sensitivity: ShakeSensitivity = ShakeSensitivity.MEDIUM) = ShakeDetector(
            thresholdMs2 = sensitivity.thresholdMs2,
            strictThresholdMs2 = sensitivity.screenOffThresholdMs2,
        )

        /** Phone lying screen-up, not moving. */
        private fun rest(fromMs: Long, durationMs: Long): List<Sample> =
            (fromMs until fromMs + durationMs step stepMs).map { Sample(it, 0f, 0f, g) }

        /**
         * A hand shake: a sine of [amplitudeG] at [hz] along [axis] (unit vector), on top of
         * gravity [gravity].
         */
        private fun shake(
            fromMs: Long,
            durationMs: Long,
            hz: Double,
            amplitudeG: Float,
            axis: FloatArray = floatArrayOf(1f, 0f, 0f),
            gravity: FloatArray = floatArrayOf(0f, 0f, g),
        ): List<Sample> = (fromMs until fromMs + durationMs step stepMs).map { t ->
            val a = amplitudeG * g * sin(2 * PI * hz * (t - fromMs) / 1000.0).toFloat()
            Sample(t, gravity[0] + axis[0] * a, gravity[1] + axis[1] * a, gravity[2] + axis[2] * a)
        }

        /**
         * Walking with the phone in a hand or pocket: vertical bounce at the step rate, a
         * one-way heel-strike spike of [heelG] every step, and slow sideways sway.
         */
        private fun walking(fromMs: Long, durationMs: Long, heelG: Float): List<Sample> =
            (fromMs until fromMs + durationMs step stepMs).map { t ->
                val r = t - fromMs
                val bounce = 0.6f * g * sin(2 * PI * 1.9 * r / 1000.0).toFloat()
                val heel = if (r % 526 < 40) heelG * g else 0f
                val sway = 0.4f * g * sin(2 * PI * 0.95 * r / 1000.0).toFloat()
                val foreAft = 0.3f * g * sin(2 * PI * 1.9 * r / 1000.0).toFloat()
                Sample(t, sway, foreAft, g + bounce + heel)
            }

        /** Runs the samples through the detector; returns the times at which it fired. */
        private fun ShakeDetector.fire(
            samples: List<Sample>,
            strict: Boolean = false,
            blocked: Boolean = false,
        ): List<Long> = samples.mapNotNull { s ->
            if (onSample(s.x, s.y, s.z, s.t, strict = strict, blocked = blocked)) s.t else null
        }

        @ParameterizedTest
        @EnumSource(ShakeSensitivity::class)
        fun `a real shake fires exactly once, however long it lasts`(sensitivity: ShakeSensitivity) {
            val d = detector(sensitivity)
            // Two seconds of shaking at 4 Hz: eight back-and-forth strokes per second.
            val fired = d.fire(rest(0, 1_000) + shake(1_000, 2_000, hz = 4.0, amplitudeG = 3f) + rest(3_000, 1_000))
            assertThat(fired).hasSize(1)
            // ...and within the first half second of the shake.
            assertThat(fired.single()).isLessThan(1_500L)
        }

        @Test
        fun `two separate shakes skip twice`() {
            val d = detector()
            val fired = d.fire(
                rest(0, 1_000) + shake(1_000, 750, 4.0, 3f) + rest(1_750, 3_250) +
                    shake(5_000, 750, 4.0, 3f) + rest(5_750, 500)
            )
            assertThat(fired).hasSize(2)
        }

        @Test
        fun `a second shake inside the cooldown is ignored`() {
            val d = detector()
            val fired = d.fire(
                rest(0, 1_000) + shake(1_000, 500, 4.0, 3f) + rest(1_500, 600) +
                    shake(2_100, 500, 4.0, 3f) + rest(2_600, 500)
            )
            assertThat(fired).hasSize(1)
        }

        @ParameterizedTest
        @EnumSource(ShakeSensitivity::class)
        fun `walking never fires`(sensitivity: ShakeSensitivity) {
            for (heelG in listOf(1.8f, 2.5f, 3.5f)) {
                val d = detector(sensitivity)
                val fired = d.fire(rest(0, 1_000) + walking(1_000, 60_000, heelG))
                assertThat(fired).isEmpty()
            }
        }

        @Test
        fun `a single jolt does not fire`() {
            for (pulseMs in listOf(60L, 100L)) {
                val d = detector(ShakeSensitivity.HIGH)
                val jolt = (1_000L until 2_000L step stepMs).map { t ->
                    Sample(t, if (t - 1_000 < pulseMs) 4f * g else 0f, 0f, g)
                }
                assertThat(d.fire(rest(0, 1_000) + jolt)).isEmpty()
            }
        }

        @Test
        fun `moving the phone and stopping it does not fire`() {
            // Accelerate one way, coast, brake: two opposite strokes, not a shake.
            val d = detector(ShakeSensitivity.HIGH)
            val move = (1_000L until 1_200L step stepMs).map { t ->
                val x = when (t - 1_000) {
                    in 0L..40L -> 4f * g
                    in 140L..180L -> -4f * g
                    else -> 0f
                }
                Sample(t, x, 0f, g)
            }
            assertThat(d.fire(rest(0, 1_000) + move + rest(1_200, 1_000))).isEmpty()
        }

        @Test
        fun `a bump that rings does not fire`() {
            // Set down hard: the sign flips every sample (20 ms), far faster than a hand can.
            val d = detector(ShakeSensitivity.HIGH)
            val ring = listOf(
                Sample(1_000, 6f * g, 0f, g),
                Sample(1_020, -4f * g, 0f, g),
                Sample(1_040, 3f * g, 0f, g),
                Sample(1_060, -2f * g, 0f, g),
            )
            assertThat(d.fire(rest(0, 1_000) + ring + rest(1_080, 1_000))).isEmpty()
        }

        @Test
        fun `slow swinging does not fire`() {
            // 1.2 Hz: an arm swing, however wide. Strokes are over 400 ms apart.
            val d = detector(ShakeSensitivity.HIGH)
            assertThat(d.fire(rest(0, 1_000) + shake(1_000, 5_000, 1.2, 3f) + rest(6_000, 500))).isEmpty()
        }

        @Test
        fun `sensitivity decides how hard the shake must be`() {
            fun gentleShake() = rest(0, 1_000) + shake(1_000, 1_500, 4.0, 1.8f) + rest(2_500, 500)
            assertThat(detector(ShakeSensitivity.HIGH).fire(gentleShake())).hasSize(1)
            assertThat(detector(ShakeSensitivity.MEDIUM).fire(gentleShake())).isEmpty()
            assertThat(detector(ShakeSensitivity.LOW).fire(gentleShake())).isEmpty()
        }

        @Test
        fun `the direction of the shake and of gravity do not matter`() {
            val d = detector()
            val diagonal = sqrt(0.5f)
            val upright = floatArrayOf(0f, g, 0f) // phone held upright
            val settle = (0L until 1_000L step stepMs).map { Sample(it, 0f, g, 0f) }
            val fired = d.fire(
                settle + shake(1_000, 1_000, 4.0, 3f, axis = floatArrayOf(diagonal, 0f, diagonal), gravity = upright)
            )
            assertThat(fired).hasSize(1)
        }

        @ParameterizedTest
        @EnumSource(ShakeSensitivity::class)
        fun `screen off needs a longer shake`(sensitivity: ShakeSensitivity) {
            // One and a half back-and-forth cycles: three strokes.
            fun shortShake() = rest(0, 1_000) + shake(1_000, 380, 4.0, 3.5f) + rest(1_380, 1_000)
            assertThat(detector(sensitivity).fire(shortShake())).hasSize(1)
            assertThat(detector(sensitivity).fire(shortShake(), strict = true)).isEmpty()

            val longShake = rest(0, 1_000) + shake(1_000, 2_000, 4.0, 3.5f) + rest(3_000, 1_000)
            assertThat(detector(sensitivity).fire(longShake, strict = true)).hasSize(1)
        }

        @Test
        fun `nothing fires while covered, and it works again when uncovered`() {
            val d = detector()
            val pocket = rest(0, 1_000) + shake(1_000, 1_000, 4.0, 3.5f)
            assertThat(d.fire(pocket, strict = true, blocked = true)).isEmpty()

            val inHand = rest(2_000, 600) + shake(2_600, 1_000, 4.0, 3.5f) + rest(3_600, 300)
            assertThat(d.fire(inHand, strict = true)).hasSize(1)
        }

        @Test
        fun `reset forgets pending strokes but keeps the cooldown`() {
            val d = detector()
            assertThat(d.fire(rest(0, 1_000) + shake(1_000, 500, 4.0, 3f))).hasSize(1)
            d.reset() // sensors re-registered (screen turned off, say)
            // 1 s after the first shake: still inside the 2 s cooldown.
            assertThat(d.fire(rest(1_500, 500) + shake(2_000, 500, 4.0, 3f) + rest(2_500, 500))).isEmpty()
            // After the cooldown a new shake counts.
            assertThat(d.fire(rest(3_000, 1_000) + shake(4_000, 500, 4.0, 3f) + rest(4_500, 300))).hasSize(1)
        }

        @Test
        fun `NaN is ignored`() {
            assertThat(detector().onSample(Float.NaN, 0f, g, 0)).isFalse()
        }

        @Test
        fun `screen-off threshold is firmer than screen-on`() {
            ShakeSensitivity.entries.forEach {
                assertThat(it.screenOffThresholdMs2).isGreaterThan(it.thresholdMs2)
            }
        }

        @Test
        fun `threshold is lowered to what the sensor can measure`() {
            val low = ShakeSensitivity.LOW.thresholdMs2 // 2.6 g
            // Unknown range: unchanged.
            assertThat(usableShakeThresholdMs2(low, 0f)).isEqualTo(low)
            assertThat(usableShakeThresholdMs2(low, Float.NaN)).isEqualTo(low)
            // ±8 g sensor: unchanged.
            assertThat(usableShakeThresholdMs2(low, 8f * g)).isEqualTo(low)
            // ±4 g sensor: 80 % of the 3 g left above gravity.
            assertThat(usableShakeThresholdMs2(low, 4f * g)).isWithin(0.01f).of(2.4f * g)
            // ±2 g sensor: never below walking strength.
            assertThat(usableShakeThresholdMs2(low, 2f * g)).isWithin(0.01f).of(1.2f * g)
        }
    }

    @Nested
    inner class FaceDown {
        private val up = 9.8f
        private val down = -9.7f

        /** Feeds [z] every [step] ms from [from] until [to] inclusive; returns the events seen. */
        private fun FaceDownDetector.feed(
            z: Float,
            from: Long,
            to: Long,
            near: Boolean? = null,
            reliable: Boolean = true,
            step: Long = 50,
            x: Float = 0f,
            y: Float = 0f,
        ) = (from..to step step).mapNotNull { onSample(x, y, z, it, near, reliable) }

        private val pause = listOf(FaceDownDetector.Event.FACE_DOWN)
        private val resume = listOf(FaceDownDetector.Event.FACE_UP)

        @Test
        fun `laid face-down for the dwell time pauses once`() {
            val d = FaceDownDetector()
            d.feed(up, 0, 500, near = false)
            // On the table: proximity near, and it stays there for a long time.
            val events = d.feed(down, 550, 10_000, near = true)
            assertThat(events).isEqualTo(pause)
            assertThat(d.isFaceDown).isTrue()
        }

        @Test
        fun `fires only after the dwell time`() {
            val d = FaceDownDetector()
            d.feed(up, 0, 100)
            assertThat(d.feed(down, 150, 700)).isEmpty() // 550 ms
            assertThat(d.feed(down, 750, 800)).isEqualTo(pause)
        }

        @Test
        fun `a brief flip does not pause`() {
            val d = FaceDownDetector()
            d.feed(up, 0, 100)
            assertThat(d.feed(down, 150, 600)).isEmpty()
            d.feed(up, 650, 700)
            // The rest time starts over: 550 ms is still not enough.
            assertThat(d.feed(down, 750, 1_300)).isEmpty()
        }

        @Test
        fun `already face-down when listening starts does not pause`() {
            val d = FaceDownDetector()
            assertThat(d.feed(down, 0, 5_000)).isEmpty()
        }

        @Test
        fun `jitter around the face-down threshold never pauses`() {
            val d = FaceDownDetector()
            d.feed(up, 0, 100)
            val events = (150L..5_000L step 50).mapNotNull { t ->
                d.onSample(0f, 0f, if ((t / 50) % 2 == 0L) -8.4f else -8.9f, t)
            }
            assertThat(events).isEmpty()
        }

        @Test
        fun `wobbling after a pause does not toggle again`() {
            val d = FaceDownDetector()
            d.feed(up, 0, 100)
            assertThat(d.feed(down, 150, 1_000)).isEqualTo(pause)
            // Nudged on the table, then tilted back and forth around the face-up threshold
            // without ever staying up for the hold time.
            val nudged = (1_050L..3_000L step 50).mapNotNull { t ->
                d.onSample(0f, 0f, if ((t / 50) % 2 == 0L) -9.7f else -7.0f, t)
            }
            val halfUp = (3_050L..8_000L step 50).mapNotNull { t ->
                d.onSample(0f, 9.5f, if ((t / 100) % 2 == 0L) 2.5f else 1.5f, t)
            }
            assertThat(nudged + halfUp).isEmpty()
            assertThat(d.isFaceDown).isTrue()
        }

        @Test
        fun `a working proximity sensor reading far blocks (held above the face in bed)`() {
            val d = FaceDownDetector()
            d.feed(up, 0, 100, near = false)
            assertThat(d.feed(down, 150, 10_000, near = false, reliable = true)).isEmpty()
        }

        @Test
        fun `no proximity sensor still pauses`() {
            val d = FaceDownDetector()
            d.feed(up, 0, 100, near = null)
            assertThat(d.feed(down, 150, 2_000, near = null)).isEqualTo(pause)
        }

        @Test
        fun `a proximity sensor that never reported near needs a longer, stiller rest`() {
            val d = FaceDownDetector()
            d.feed(up, 0, 100, near = false, reliable = false)
            assertThat(d.feed(down, 150, 1_100, near = false, reliable = false)).isEmpty() // 950 ms
            assertThat(d.feed(down, 1_150, 1_200, near = false, reliable = false)).isEqualTo(pause)
        }

        @Test
        fun `hand tremor passes on a table reading near but not on an unverified far`() {
            fun FaceDownDetector.tremor(near: Boolean, reliable: Boolean) = (150L..5_000L step 50).mapNotNull { t ->
                val wobble = if ((t / 50) % 2 == 0L) 0.5f else -0.5f
                onSample(wobble, 0f, down, t, near, reliable)
            }

            val unverified = FaceDownDetector()
            unverified.feed(up, 0, 100, near = false, reliable = false)
            assertThat(unverified.tremor(near = false, reliable = false)).isEmpty()

            val onTable = FaceDownDetector()
            onTable.feed(up, 0, 100, near = false)
            assertThat(onTable.tremor(near = true, reliable = true)).isEqualTo(pause)
        }

        @Test
        fun `a phone that stays covered in a pocket never pauses`() {
            val d = FaceDownDetector()
            // Standing: phone upright in the pocket. Then its owner lies down, screen towards the body.
            assertThat(d.feed(0.3f, 0, 3_000, near = true, y = 9.8f)).isEmpty()
            assertThat(d.feed(down, 3_050, 10_000, near = true)).isEmpty()
        }

        @Test
        fun `turning face-up after a pause fires FACE_UP once`() {
            val d = FaceDownDetector()
            d.feed(up, 0, 100)
            d.feed(down, 150, 1_000)
            assertThat(d.feed(up, 1_050, 5_000)).isEqualTo(resume)
            assertThat(d.isFaceDown).isFalse()
        }

        @Test
        fun `picking the phone up tilted counts as face-up, holding it on edge does not`() {
            val tilted = FaceDownDetector()
            tilted.feed(up, 0, 100)
            tilted.feed(down, 150, 1_000)
            assertThat(tilted.feed(4.0f, 1_050, 3_000, y = 8.9f)).isEqualTo(resume)

            val onEdge = FaceDownDetector()
            onEdge.feed(up, 0, 100)
            onEdge.feed(down, 150, 1_000)
            assertThat(onEdge.feed(1.0f, 1_050, 3_000, y = 9.7f)).isEmpty()
        }

        @Test
        fun `face-up without a prior pause never fires`() {
            val d = FaceDownDetector()
            assertThat(d.feed(up, 0, 3_000)).isEmpty()
        }

        @Test
        fun `can pause again after being turned back up`() {
            val d = FaceDownDetector()
            d.feed(up, 0, 100)
            d.feed(down, 150, 1_000)
            d.feed(up, 1_050, 1_600)
            assertThat(d.feed(down, 1_650, 2_600)).isEqualTo(pause)
        }

        @Test
        fun `reset keeping face-down still allows FACE_UP`() {
            val d = FaceDownDetector()
            d.feed(up, 0, 100)
            d.feed(down, 150, 1_000)
            d.reset(keepFaceDown = true)
            assertThat(d.feed(up, 5_000, 6_000)).isEqualTo(resume)
        }

        @Test
        fun `full reset forgets face-down`() {
            val d = FaceDownDetector()
            d.feed(up, 0, 100)
            d.feed(down, 150, 1_000)
            d.reset()
            assertThat(d.feed(up, 5_000, 6_000)).isEmpty()
        }

        @Test
        fun `upright phone never pauses`() {
            val d = FaceDownDetector()
            d.feed(up, 0, 100)
            // Standing on its end (gravity along y), and upside down.
            assertThat(d.feed(0.3f, 150, 5_000, y = 9.8f)).isEmpty()
            assertThat(d.feed(-1.5f, 5_050, 10_000, x = 0.5f, y = -9.6f)).isEmpty()
        }

        @Test
        fun `tilted 30 degrees screen-down does not pause`() {
            val d = FaceDownDetector()
            d.feed(up, 0, 100)
            assertThat(d.feed(-8.5f, 150, 5_000, x = 4.9f)).isEmpty()
            // Even with z under the threshold, a large sideways tilt blocks it.
            assertThat(d.feed(-9.0f, 5_050, 10_000, y = 3.6f)).isEmpty()
        }

        @Test
        fun `slightly tilted on a table still pauses`() {
            val d = FaceDownDetector()
            d.feed(up, 0, 100)
            assertThat(d.feed(-9.7f, 150, 2_000, x = 0.8f, y = -0.6f)).isEqualTo(pause)
        }

        @Test
        fun `moving while screen-down does not pause`() {
            val d = FaceDownDetector()
            d.feed(up, 0, 100)
            // Swinging in a bag: screen-down but the vector keeps moving.
            val events = (150L..5_000L step 50).mapNotNull { t ->
                val swing = if ((t / 50) % 4 < 2) 1.2f else -1.2f
                d.onSample(swing, -swing, -9.6f, t)
            }
            assertThat(events).isEmpty()
        }

        @Test
        fun `accelerating screen-down does not pause`() {
            val d = FaceDownDetector()
            d.feed(up, 0, 100)
            assertThat(d.feed(-12.5f, 150, 3_000)).isEmpty()
        }

        @Test
        fun `works with 5 Hz samples`() {
            val d = FaceDownDetector()
            d.feed(up, 0, 400, step = 200)
            assertThat(d.feed(down, 600, 1_000, step = 200)).isEmpty() // 400 ms
            assertThat(d.feed(down, 1_200, 1_200, step = 200)).isEqualTo(pause)
        }

        // ------------------------------------------------------------ time from rest to pause

        private val restAt = 2_000L

        /**
         * A phone lying screen-up is turned over (400 ms), bounces as it lands (40 ms of jolts)
         * and rests screen-down from [restAt] for ten seconds. [near] is the proximity reading
         * at each time. Returns the times at which the detector paused.
         */
        private fun FaceDownDetector.pausesAfterLanding(
            step: Long,
            reliable: Boolean = true,
            near: (Long) -> Boolean?,
        ): List<Long> = (0L..restAt + 10_000L step step).mapNotNull { t ->
            val turnStart = restAt - 400
            val event = when {
                t < turnStart -> onSample(0f, 0f, 9.8f, t, near(t), reliable)
                t < restAt - 40 -> {
                    val z = 9.8f - 19.5f * (t - turnStart) / 360f
                    val y = sqrt((96.04f - z * z).coerceAtLeast(0f))
                    onSample(0f, y, z, t, near(t), reliable)
                }
                t < restAt -> onSample(0f, 0f, -14f, t, near(t), reliable)
                else -> onSample(0f, 0f, -9.7f, t, near(t), reliable)
            }
            if (event == FaceDownDetector.Event.FACE_DOWN) t else null
        }

        @Test
        fun `on a table with proximity near it pauses within 0_4 s of coming to rest`() {
            // The table covers the sensor in the last centimetres before it lands.
            val paused = FaceDownDetector().pausesAfterLanding(step = 20) { t -> t >= restAt - 60 }
            assertThat(paused).hasSize(1)
            assertThat(paused.single() - restAt).isAtLeast(300L)
            assertThat(paused.single() - restAt).isAtMost(400L)
        }

        @Test
        fun `at the 20 Hz screen-off rate it still pauses within 0_4 s of sample time`() {
            val paused = FaceDownDetector().pausesAfterLanding(step = 50) { t -> t >= restAt - 60 }
            assertThat(paused).hasSize(1)
            assertThat(paused.single() - restAt).isAtMost(400L)
        }

        @Test
        fun `a near reading that arrives late pauses at once, without a new wait`() {
            // A slow proximity sensor: far (and known to work) until 0.5 s after the landing.
            val paused = FaceDownDetector().pausesAfterLanding(step = 20) { t -> t >= restAt + 500 }
            assertThat(paused).isEqualTo(listOf(restAt + 500))
        }

        @Test
        fun `a working proximity sensor that stays far never pauses`() {
            val paused = FaceDownDetector().pausesAfterLanding(step = 20, reliable = true) { false }
            assertThat(paused).isEmpty()
        }

        @Test
        fun `an unverified proximity sensor pauses about 1 s after coming to rest`() {
            val paused = FaceDownDetector().pausesAfterLanding(step = 20, reliable = false) { false }
            assertThat(paused).hasSize(1)
            assertThat(paused.single() - restAt).isAtLeast(1_000L)
            assertThat(paused.single() - restAt).isAtMost(1_100L)
        }

        @Test
        fun `without a proximity sensor it pauses about 0_6 s after coming to rest`() {
            val paused = FaceDownDetector().pausesAfterLanding(step = 20) { null }
            assertThat(paused).hasSize(1)
            assertThat(paused.single() - restAt).isAtLeast(600L)
            assertThat(paused.single() - restAt).isAtMost(700L)
        }

        @Test
        fun `a phone put into a pocket is disarmed, so the short dwell cannot pause it there`() {
            val d = FaceDownDetector()
            d.feed(up, 0, 500, near = false) // in the hand, armed
            // Into the pocket: upright and covered for well over the disarm time.
            assertThat(d.feed(0.3f, 550, 2_000, near = true, y = 9.8f)).isEmpty()
            // Its owner lies down: screen-down, covered, still.
            assertThat(d.feed(down, 2_050, 10_000, near = true)).isEmpty()
        }

        @Test
        fun `a hand over the sensor for a moment does not disarm`() {
            val d = FaceDownDetector()
            d.feed(up, 0, 500, near = false)
            d.feed(up, 550, 800, near = true) // covered for 250 ms
            d.feed(up, 850, 1_000, near = false)
            assertThat(d.feed(down, 1_050, 3_000, near = true)).isEqualTo(pause)
        }

        @Test
        fun `NaN is ignored`() {
            assertThat(FaceDownDetector().onSample(0f, 0f, Float.NaN, 0)).isNull()
            assertThat(FaceDownDetector().onSample(Float.NaN, 0f, -9.8f, 0)).isNull()
        }
    }

    @Nested
    inner class FlipPause {
        private val window = 2 * 60 * 1000L

        @Test
        fun `picking the phone up resumes when the flip paused it`() {
            val latch = FlipPauseLatch(window)
            latch.onFlipPaused(nowMs = 10_000)
            assertThat(latch.isWaiting(nowMs = 15_000)).isTrue()
            assertThat(latch.consumeResume(nowMs = 20_000)).isTrue()
        }

        @Test
        fun `picking the phone up does nothing when something else paused it`() {
            val latch = FlipPauseLatch(window)
            assertThat(latch.isWaiting(nowMs = 15_000)).isFalse()
            assertThat(latch.consumeResume(nowMs = 20_000)).isFalse()
        }

        @Test
        fun `resumes only once`() {
            val latch = FlipPauseLatch(window)
            latch.onFlipPaused(10_000)
            assertThat(latch.consumeResume(20_000)).isTrue()
            assertThat(latch.consumeResume(21_000)).isFalse()
        }

        @Test
        fun `playing again by hand cancels the pending resume`() {
            val latch = FlipPauseLatch(window)
            latch.onFlipPaused(10_000)
            latch.clear() // the user pressed play, later paused by hand
            assertThat(latch.consumeResume(20_000)).isFalse()
        }

        @Test
        fun `does not resume after the window`() {
            val latch = FlipPauseLatch(window)
            latch.onFlipPaused(10_000)
            assertThat(latch.remainingMs(10_000 + 30_000)).isEqualTo(window - 30_000)
            assertThat(latch.isWaiting(10_000 + window)).isTrue()
            assertThat(latch.consumeResume(10_000 + window + 1)).isFalse()
            assertThat(latch.remainingMs(10_000 + window + 2)).isEqualTo(0L)
        }
    }

    @Nested
    inner class Proximity {
        @Test
        fun `unknown until the first reading`() {
            val p = ProximityTimeline()
            assertThat(p.latest).isNull()
            assertThat(p.at(1_000)).isNull()
            assertThat(p.everNear).isFalse()
        }

        @Test
        fun `a batched sample is judged by the reading of its own time`() {
            val p = ProximityTimeline()
            p.update(near = false, timeMs = 1_000) // in the hand
            p.update(near = true, timeMs = 5_000)  // touches the table
            assertThat(p.at(4_900)).isFalse()
            assertThat(p.at(5_000)).isTrue()
            assertThat(p.latest).isTrue()
        }

        @Test
        fun `repeated readings do not move the change time`() {
            val p = ProximityTimeline()
            p.update(false, 1_000)
            p.update(true, 5_000)
            p.update(true, 9_000)
            assertThat(p.at(6_000)).isTrue()
            assertThat(p.at(4_000)).isFalse()
        }

        @Test
        fun `clear forgets readings but remembers that the sensor works`() {
            val p = ProximityTimeline()
            p.update(true, 1_000)
            p.clear()
            assertThat(p.latest).isNull()
            assertThat(p.at(2_000)).isNull()
            assertThat(p.everNear).isTrue()
        }
    }
}
