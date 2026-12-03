package com.twilighty.lmusic.data.dsp

import kotlin.math.PI
import kotlin.math.ln
import kotlin.math.exp
import kotlin.math.log10
import kotlin.math.sin

/** Frequency response of a band list, from the same coefficients the engine runs. */
object EqResponse {
    private const val PEAK_SCAN_POINTS = 256

    /** A notch is silent at its centre; this keeps the curve finite there. */
    private const val FLOOR_DB = -120.0

    fun logFrequencies(
        count: Int,
        minHz: Float = EqLimits.MIN_FREQ_HZ,
        maxHz: Float = EqLimits.MAX_FREQ_HZ,
    ): FloatArray {
        if (count <= 0) return FloatArray(0)
        if (count == 1) return floatArrayOf(minHz)
        val lo = ln(minHz.toDouble())
        val step = (ln(maxHz.toDouble()) - lo) / (count - 1)
        return FloatArray(count) { exp(lo + step * it).toFloat() }
    }

    /** Summed magnitude in dB of the cascade at each frequency (preamp NOT included). */
    fun curveDb(
        bands: List<EqBand>,
        frequenciesHz: FloatArray,
        sampleRate: Int = EqLimits.DEFAULT_SAMPLE_RATE,
    ): FloatArray {
        val sum = DoubleArray(frequenciesHz.size)
        for (band in bands) {
            val c = Biquad.design(band, sampleRate) ?: continue
            for (i in frequenciesHz.indices) sum[i] += sectionDb(c, frequenciesHz[i].toDouble(), sampleRate)
        }
        return FloatArray(sum.size) { sum[it].toFloat() }
    }

    fun magnitudeDb(
        bands: List<EqBand>,
        freqHz: Float,
        sampleRate: Int = EqLimits.DEFAULT_SAMPLE_RATE,
    ): Float {
        var sum = 0.0
        for (band in bands) {
            val c = Biquad.design(band, sampleRate) ?: continue
            sum += sectionDb(c, freqHz.toDouble(), sampleRate)
        }
        return sum.toFloat()
    }

    /** Highest point of the summed curve between 20 Hz and 20 kHz, in dB (can be negative). */
    fun peakDb(bands: List<EqBand>, sampleRate: Int = EqLimits.DEFAULT_SAMPLE_RATE): Float {
        val grid = logFrequencies(PEAK_SCAN_POINTS)
        // The band centres are added so a narrow peak between two grid points is not missed.
        val centres = bands.filter { it.enabled && it.freqHz >= EqLimits.MIN_FREQ_HZ && it.freqHz <= EqLimits.MAX_FREQ_HZ }
        val freqs = FloatArray(grid.size + centres.size) { if (it < grid.size) grid[it] else centres[it - grid.size].freqHz }
        return curveDb(bands, freqs, sampleRate).max()
    }

    /** Magnitude of one section in dB, closed form (no complex arithmetic). */
    internal fun sectionDb(c: BiquadCoeffs, freqHz: Double, sampleRate: Int): Double {
        val f = freqHz.coerceIn(0.0, sampleRate / 2.0)
        val s = sin(PI * f / sampleRate)
        val phi = 4.0 * s * s
        val bSum = c.b0 + c.b1 + c.b2
        val aSum = 1.0 + c.a1 + c.a2
        val num = bSum * bSum + (c.b0 * c.b2 * phi - (c.b1 * (c.b0 + c.b2) + 4.0 * c.b0 * c.b2)) * phi
        val den = aSum * aSum + (c.a2 * phi - (c.a1 * (1.0 + c.a2) + 4.0 * c.a2)) * phi
        if (!(num > 0.0) || !(den > 0.0)) return FLOOR_DB
        val db = 10.0 * log10(num / den)
        return if (db < FLOOR_DB) FLOOR_DB else db
    }
}
