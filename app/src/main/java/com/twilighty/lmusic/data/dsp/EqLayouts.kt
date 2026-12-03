package com.twilighty.lmusic.data.dsp

import java.util.Locale
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.roundToInt

/** The fixed bands of the graphic equalizer. */
object EqLayouts {
    private val freqs10 = FloatArray(10) { (31.25 * 2.0.pow(it)).toFloat() }
    private val freqs15 = floatArrayOf(
        25f, 40f, 63f, 100f, 160f, 250f, 400f, 630f, 1000f, 1600f, 2500f, 4000f, 6300f, 10000f, 16000f,
    )
    private val freqs31 = FloatArray(31) { (20.0 * 2.0.pow(it / 3.0)).toFloat() }

    /** The usual third-octave names. The real centres are exact powers of two, so 1016 Hz is shown as "1k". */
    private val names31 = listOf(
        "20", "25", "31.5", "40", "50", "63", "80", "100", "125", "160", "200", "250", "315", "400", "500", "630",
        "800", "1k", "1.25k", "1.6k", "2k", "2.5k", "3.15k", "4k", "5k", "6.3k", "8k", "10k", "12.5k", "16k", "20k",
    )

    /** Centre frequencies in Hz (a fresh array each call). */
    fun frequencies(layout: GraphicLayout): FloatArray = shared(layout).copyOf()

    fun q(layout: GraphicLayout): Float = when (layout) {
        GraphicLayout.BANDS_10 -> 1.414f
        GraphicLayout.BANDS_15 -> 2.145f
        GraphicLayout.BANDS_31 -> 4.318f
    }

    /** PEAK bands; missing gains = 0. */
    fun bands(layout: GraphicLayout, gains: List<Float>): List<EqBand> {
        val f = shared(layout)
        val q = q(layout)
        return List(f.size) { i ->
            EqBand(type = EqFilterType.PEAK, freqHz = f[i], gainDb = gains.getOrElse(i) { 0f }, q = q)
        }
    }

    /** Move a curve to another layout by interpolating gain over log-frequency. */
    fun resample(gains: List<Float>, from: GraphicLayout, to: GraphicLayout): List<Float> {
        val src = FloatArray(from.bandCount) { gains.getOrElse(it) { 0f } }
        if (from == to) return src.toList()
        val x = shared(from)
        val target = shared(to)
        return List(target.size) { interpolateLog(x, src, target[it]) }
    }

    /** Short axis label: "31", "125", "1k", "2.5k", "16k". */
    fun label(freqHz: Float): String {
        if (freqHz < 999.5f) return freqHz.roundToInt().toString()
        val k = freqHz / 1000f
        if (k >= 9.95f) return "${k.roundToInt()}k"
        val tenths = (k * 10f).roundToInt()
        return if (tenths % 10 == 0) "${tenths / 10}k" else String.format(Locale.ROOT, "%.1fk", tenths / 10f)
    }

    /** One label per band. The 31-band layout uses the standard third-octave names. */
    fun labels(layout: GraphicLayout): List<String> = when (layout) {
        GraphicLayout.BANDS_31 -> names31
        else -> shared(layout).map { label(it) }
    }

    /**
     * Value at [freqHz] of the curve through ([xsHz], [ys]), linear over log-frequency and flat
     * outside the given range. [xsHz] must be ascending.
     */
    internal fun interpolateLog(xsHz: FloatArray, ys: FloatArray, freqHz: Float): Float {
        val n = minOf(xsHz.size, ys.size)
        if (n == 0) return 0f
        if (freqHz <= xsHz[0]) return ys[0]
        if (freqHz >= xsHz[n - 1]) return ys[n - 1]
        var hi = 1
        while (hi < n - 1 && xsHz[hi] < freqHz) hi++
        val lo = hi - 1
        val span = ln(xsHz[hi].toDouble() / xsHz[lo])
        if (!(span > 0.0)) return ys[hi]
        val t = ln(freqHz.toDouble() / xsHz[lo]) / span
        return (ys[lo] + (ys[hi] - ys[lo]) * t).toFloat()
    }

    private fun shared(layout: GraphicLayout): FloatArray = when (layout) {
        GraphicLayout.BANDS_10 -> freqs10
        GraphicLayout.BANDS_15 -> freqs15
        GraphicLayout.BANDS_31 -> freqs31
    }
}
