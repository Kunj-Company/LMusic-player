package com.twilighty.lmusic.data.dsp

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/** One second-order section, already divided by a0. */
class BiquadCoeffs(val b0: Double, val b1: Double, val b2: Double, val a1: Double, val a2: Double)

/** RBJ Audio EQ Cookbook filter design. */
object Biquad {
    /** Peak and shelf bands quieter than this do nothing worth a filter. */
    const val MIN_GAIN_DB = 0.05

    /** Bands at or above this fraction of the sample rate are skipped: too close to Nyquist to be stable and useful. */
    const val MAX_FREQ_RATIO = 0.45

    /** Null when the band does nothing or cannot run at this rate (disabled, f >= 0.45*fs, |gain| < 0.05 dB for peak/shelf). */
    fun design(band: EqBand, sampleRate: Int): BiquadCoeffs? {
        if (!band.enabled) return null
        val c = DoubleArray(5)
        if (!designInto(band.type, band.freqHz, band.gainDb, band.q, sampleRate, c, 0)) return null
        return BiquadCoeffs(c[0], c[1], c[2], c[3], c[4])
    }

    /**
     * Writes b0, b1, b2, a1, a2 (normalised) at [offset] and returns true, or returns false when the
     * filter should be skipped. Allocates nothing, so the audio thread can call it. Does not look at
     * `enabled`: the caller does.
     */
    internal fun designInto(
        type: EqFilterType,
        freqHz: Float,
        gainDb: Float,
        q: Float,
        sampleRate: Int,
        out: DoubleArray,
        offset: Int,
    ): Boolean {
        if (sampleRate <= 0) return false
        val f0 = freqHz.toDouble()
        // Written so NaN fails every test.
        if (!(f0 > 0.0) || !(f0 < MAX_FREQ_RATIO * sampleRate)) return false
        val hasGain = type == EqFilterType.PEAK || type == EqFilterType.LOW_SHELF || type == EqFilterType.HIGH_SHELF
        val gain = gainDb.toDouble()
        if (hasGain && !(abs(gain) >= MIN_GAIN_DB)) return false
        val qSafe = if (q > 0.01f) q.toDouble() else 0.01

        val w0 = 2.0 * PI * f0 / sampleRate
        val cosW = cos(w0)
        val alpha = sin(w0) / (2.0 * qSafe)

        val b0: Double
        val b1: Double
        val b2: Double
        val a0: Double
        val a1: Double
        val a2: Double
        when (type) {
            EqFilterType.PEAK -> {
                val a = 10.0.pow(gain / 40.0)
                b0 = 1.0 + alpha * a
                b1 = -2.0 * cosW
                b2 = 1.0 - alpha * a
                a0 = 1.0 + alpha / a
                a1 = -2.0 * cosW
                a2 = 1.0 - alpha / a
            }
            EqFilterType.LOW_SHELF -> {
                val a = 10.0.pow(gain / 40.0)
                val k = 2.0 * sqrt(a) * alpha
                b0 = a * ((a + 1.0) - (a - 1.0) * cosW + k)
                b1 = 2.0 * a * ((a - 1.0) - (a + 1.0) * cosW)
                b2 = a * ((a + 1.0) - (a - 1.0) * cosW - k)
                a0 = (a + 1.0) + (a - 1.0) * cosW + k
                a1 = -2.0 * ((a - 1.0) + (a + 1.0) * cosW)
                a2 = (a + 1.0) + (a - 1.0) * cosW - k
            }
            EqFilterType.HIGH_SHELF -> {
                val a = 10.0.pow(gain / 40.0)
                val k = 2.0 * sqrt(a) * alpha
                b0 = a * ((a + 1.0) + (a - 1.0) * cosW + k)
                b1 = -2.0 * a * ((a - 1.0) + (a + 1.0) * cosW)
                b2 = a * ((a + 1.0) + (a - 1.0) * cosW - k)
                a0 = (a + 1.0) - (a - 1.0) * cosW + k
                a1 = 2.0 * ((a - 1.0) - (a + 1.0) * cosW)
                a2 = (a + 1.0) - (a - 1.0) * cosW - k
            }
            EqFilterType.LOW_PASS -> {
                b0 = (1.0 - cosW) / 2.0
                b1 = 1.0 - cosW
                b2 = (1.0 - cosW) / 2.0
                a0 = 1.0 + alpha
                a1 = -2.0 * cosW
                a2 = 1.0 - alpha
            }
            EqFilterType.HIGH_PASS -> {
                b0 = (1.0 + cosW) / 2.0
                b1 = -(1.0 + cosW)
                b2 = (1.0 + cosW) / 2.0
                a0 = 1.0 + alpha
                a1 = -2.0 * cosW
                a2 = 1.0 - alpha
            }
            EqFilterType.NOTCH -> {
                b0 = 1.0
                b1 = -2.0 * cosW
                b2 = 1.0
                a0 = 1.0 + alpha
                a1 = -2.0 * cosW
                a2 = 1.0 - alpha
            }
        }
        val inv = 1.0 / a0
        out[offset] = b0 * inv
        out[offset + 1] = b1 * inv
        out[offset + 2] = b2 * inv
        out[offset + 3] = a1 * inv
        out[offset + 4] = a2 * inv
        return true
    }
}
