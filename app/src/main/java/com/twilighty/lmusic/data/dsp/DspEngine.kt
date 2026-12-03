package com.twilighty.lmusic.data.dsp

import java.util.concurrent.atomic.AtomicReference
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.pow

/**
 * The equalizer's audio path: preamp, biquad cascade, mono / width / balance, limiter.
 *
 * One instance per player; NOT shared between players. [setConfig] may be called from any thread;
 * everything else belongs to the audio thread. Nothing here allocates after construction.
 */
class DspEngine {
    private val pending = AtomicReference(DspConfig.BYPASS)

    /** The config the newest bank was built from (the fade target while fading). */
    private var applied: DspConfig = DspConfig.BYPASS

    private var sampleRate = 0
    private var channels = 0
    private var ready = false

    // Two filter banks so a change can be crossfaded: `current` plays, `next` fades in.
    private var current = Bank()
    private var next = Bank()
    private var fading = false
    private var fadePos = 0
    private var fadeFrames = 1

    private var limiterGain = 1.0
    private var releaseCoeff = 0.0

    private val bufA = DoubleArray(CHUNK_FRAMES * 2)
    private val bufB = DoubleArray(CHUNK_FRAMES * 2)

    /** Any thread. Publishes a new config; the audio thread picks it up at the next block and crossfades to it (~15 ms) so nothing clicks. */
    fun setConfig(config: DspConfig) {
        pending.set(config)
    }

    /** Audio thread. Call when the stream format is known/changes. Clears filter state. channelCount is 1 or 2. */
    fun configure(sampleRate: Int, channelCount: Int) {
        this.sampleRate = sampleRate
        channels = channelCount
        // Anything else is passed through untouched rather than processed wrongly.
        ready = sampleRate > 0 && (channelCount == 1 || channelCount == 2)
        if (!ready) return
        releaseCoeff = exp(-1.0 / (LIMITER_RELEASE_SECONDS * sampleRate))
        fadeFrames = (sampleRate * FADE_SECONDS).toInt().coerceAtLeast(1)
        snapToLatest()
    }

    /** Audio thread. Clears filter and limiter state (seek/flush). */
    fun reset() {
        if (ready) snapToLatest()
    }

    /** Audio thread. Processes interleaved float samples in place: samples[offset until offset + frames * channelCount]. No allocation. Output is limited to just under ±1.0. */
    fun process(samples: FloatArray, offset: Int, frames: Int) {
        if (!ready) return
        val ch = channels
        var pos = offset
        var remaining = frames
        while (remaining > 0) {
            if (!fading) checkForNewConfig()

            if (fading) {
                var n = fadeFrames - fadePos
                if (n > remaining) n = remaining
                if (n > CHUNK_FRAMES) n = CHUNK_FRAMES
                current.run(samples, pos, n, ch, bufA)
                next.run(samples, pos, n, ch, bufB)
                mixFade(n, ch)
                finish(bufA, n, ch, samples, pos, true)
                fadePos += n
                if (fadePos >= fadeFrames) {
                    val old = current
                    current = next
                    next = old
                    fading = false
                }
                pos += n * ch
                remaining -= n
            } else {
                val bank = current
                // Bypass with the limiter fully released: leave the samples alone.
                if (!bank.active && limiterGain >= 1.0) return
                val n = if (remaining > CHUNK_FRAMES) CHUNK_FRAMES else remaining
                bank.run(samples, pos, n, ch, bufA)
                finish(bufA, n, ch, samples, pos, bank.active)
                pos += n * ch
                remaining -= n
            }
        }
    }

    private fun checkForNewConfig() {
        val latest = pending.get()
        if (latest === applied) return
        if (latest == applied || (!latest.active && !applied.active)) {
            // Same sound: remember the instance so the comparison is not repeated every block.
            applied = latest
            return
        }
        next.design(latest, sampleRate)
        applied = latest
        fadePos = 0
        fading = true
    }

    /** Jump straight to the newest config with clean state. Only for points where the audio is discontinuous anyway. */
    private fun snapToLatest() {
        val latest = pending.get()
        current.design(latest, sampleRate)
        applied = latest
        fading = false
        fadePos = 0
        limiterGain = 1.0
    }

    /** bufA becomes the linear mix from bufA (current) to bufB (next). */
    private fun mixFade(frames: Int, ch: Int) {
        val a = bufA
        val b = bufB
        val step = 1.0 / fadeFrames
        var t = (fadePos + 1) * step
        var i = 0
        var f = 0
        while (f < frames) {
            var c = 0
            while (c < ch) {
                // This form gives exactly a[i] when both banks agree.
                a[i] += (b[i] - a[i]) * t
                i++
                c++
            }
            t += step
            f++
        }
    }

    /**
     * Limiter and write-back. With [limit] false (bypass) only the release runs, so gain reduction
     * left over from before the bypass fades away instead of jumping.
     */
    private fun finish(buf: DoubleArray, frames: Int, ch: Int, out: FloatArray, pos: Int, limit: Boolean) {
        var g = limiterGain
        val rel = releaseCoeff
        val count = frames * ch
        var i = 0
        if (ch == 2) {
            while (i < count) {
                val l = buf[i]
                val r = buf[i + 1]
                g = 1.0 - (1.0 - g) * rel
                if (limit) {
                    val al = abs(l)
                    val ar = abs(r)
                    val peak = if (al > ar) al else ar
                    if (peak * g > LIMITER_THRESHOLD) g = LIMITER_THRESHOLD / peak
                    out[pos + i] = clamp(l * g)
                    out[pos + i + 1] = clamp(r * g)
                } else {
                    out[pos + i] = (l * g).toFloat()
                    out[pos + i + 1] = (r * g).toFloat()
                }
                i += 2
            }
        } else {
            while (i < count) {
                val x = buf[i]
                g = 1.0 - (1.0 - g) * rel
                if (limit) {
                    val peak = abs(x)
                    if (peak * g > LIMITER_THRESHOLD) g = LIMITER_THRESHOLD / peak
                    out[pos + i] = clamp(x * g)
                } else {
                    out[pos + i] = (x * g).toFloat()
                }
                i++
            }
        }
        // The release never quite reaches 1; snap so bypass becomes a true pass-through.
        limiterGain = if (g > 1.0 - 1e-6) 1.0 else g
    }

    /** One set of filters with its own state and stereo settings. */
    private class Bank {
        var active = false
        private var preamp = 1.0
        private var stages = 0
        private val coeffs = DoubleArray(MAX_BANDS * 5)
        // Two state values per stage per channel: [stage * 4 + channel * 2].
        private val state = DoubleArray(MAX_BANDS * 2 * 2)

        // Mono, width and balance folded into one 2x2 matrix.
        private var stereoIdentity = true
        private var ll = 1.0
        private var lr = 0.0
        private var rl = 0.0
        private var rr = 1.0

        /** Builds the bank for [config] and clears its state. */
        fun design(config: DspConfig, sampleRate: Int) {
            state.fill(0.0)
            active = config.active
            stages = 0
            if (!active) return

            preamp = 10.0.pow(config.preampDb / 20.0)
            if (preamp.isNaN() || preamp.isInfinite()) preamp = 1.0

            val bands = config.bands
            val size = bands.size
            var n = 0
            var i = 0
            while (i < size && n < MAX_BANDS) {
                val band = bands[i]
                if (band.enabled &&
                    Biquad.designInto(band.type, band.freqHz, band.gainDb, band.q, sampleRate, coeffs, n * 5)
                ) {
                    n++
                }
                i++
            }
            stages = n

            var width = if (config.mono) 0.0 else config.stereoWidth.toDouble()
            if (width.isNaN()) width = 1.0
            if (width < 0.0) width = 0.0
            if (width > 2.0) width = 2.0
            var balance = config.balance.toDouble()
            if (balance.isNaN()) balance = 0.0
            if (balance < -1.0) balance = -1.0
            if (balance > 1.0) balance = 1.0
            // Balance only ever turns one side down.
            val leftGain = if (balance > 0.0) 1.0 - balance else 1.0
            val rightGain = if (balance < 0.0) 1.0 + balance else 1.0
            val same = (1.0 + width) / 2.0
            val cross = (1.0 - width) / 2.0
            ll = leftGain * same
            lr = leftGain * cross
            rl = rightGain * cross
            rr = rightGain * same
            stereoIdentity = width == 1.0 && balance == 0.0
        }

        /** Reads [frames] frames from [src] and leaves this bank's output in [buf]. */
        fun run(src: FloatArray, pos: Int, frames: Int, ch: Int, buf: DoubleArray) {
            val count = frames * ch
            var i = 0
            if (!active) {
                while (i < count) {
                    buf[i] = src[pos + i].toDouble()
                    i++
                }
                return
            }
            val gain = preamp
            while (i < count) {
                buf[i] = src[pos + i] * gain
                i++
            }

            val co = coeffs
            val st = state
            var s = 0
            while (s < stages) {
                val k = s * 5
                val b0 = co[k]
                val b1 = co[k + 1]
                val b2 = co[k + 2]
                val a1 = co[k + 3]
                val a2 = co[k + 4]
                // Transposed direct form II. Stereo runs both channels in one loop: the two
                // recurrences are independent, so the CPU overlaps them.
                val j = s * 4
                if (ch == 2) {
                    var l1 = st[j]
                    var l2 = st[j + 1]
                    var r1 = st[j + 2]
                    var r2 = st[j + 3]
                    i = 0
                    while (i < count) {
                        val xl = buf[i]
                        val xr = buf[i + 1]
                        val yl = b0 * xl + l1
                        val yr = b0 * xr + r1
                        l1 = b1 * xl - a1 * yl + l2
                        r1 = b1 * xr - a1 * yr + r2
                        l2 = b2 * xl - a2 * yl
                        r2 = b2 * xr - a2 * yr
                        buf[i] = yl
                        buf[i + 1] = yr
                        i += 2
                    }
                    st[j] = tidy(l1)
                    st[j + 1] = tidy(l2)
                    st[j + 2] = tidy(r1)
                    st[j + 3] = tidy(r2)
                } else {
                    var s1 = st[j]
                    var s2 = st[j + 1]
                    i = 0
                    while (i < count) {
                        val x = buf[i]
                        val y = b0 * x + s1
                        s1 = b1 * x - a1 * y + s2
                        s2 = b2 * x - a2 * y
                        buf[i] = y
                        i++
                    }
                    st[j] = tidy(s1)
                    st[j + 1] = tidy(s2)
                }
                s++
            }

            if (ch == 2 && !stereoIdentity) {
                i = 0
                while (i < count) {
                    val l = buf[i]
                    val r = buf[i + 1]
                    buf[i] = ll * l + lr * r
                    buf[i + 1] = rl * l + rr * r
                    i += 2
                }
            }
        }
    }
}

/** Enough for the 31-band graphic layout plus the bass shelf; extra bands are ignored. */
private const val MAX_BANDS = 32
private const val CHUNK_FRAMES = 1024
private const val FADE_SECONDS = 0.015
private const val LIMITER_RELEASE_SECONDS = 0.1

/** -0.3 dBFS, 10^(-0.3/20). */
private const val LIMITER_THRESHOLD = 0.9660508789898133

/** Zeroes denormals (slow on some CPUs) and NaN or runaway state (so one bad sample cannot mute the filter for good). */
private fun tidy(v: Double): Double {
    val a = abs(v)
    return if (a >= 1e-30 && a <= 1e30) v else 0.0
}

private fun clamp(v: Double): Float = when {
    v > 1.0 -> 1f
    v < -1.0 -> -1f
    v != v -> 0f
    else -> v.toFloat()
}
