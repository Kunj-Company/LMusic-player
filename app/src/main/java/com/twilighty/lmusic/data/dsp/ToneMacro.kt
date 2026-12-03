package com.twilighty.lmusic.data.dsp

import kotlin.math.ln

/** SIMPLE mode: Bass, Mid and Treble are macros over the graphic gains, not separate state. */
object ToneMacro {
    private const val BASS_FULL_HZ = 100.0
    private const val BASS_END_HZ = 400.0
    private const val TREBLE_START_HZ = 2500.0
    private const val TREBLE_FULL_HZ = 6000.0

    /** Weight 0..1 of a control at a frequency. The three weights sum to 1 at every frequency. */
    fun weight(control: ToneControl, freqHz: Float): Float {
        val f = freqHz.toDouble()
        val bass = when {
            !(f > BASS_FULL_HZ) -> 1.0
            f >= BASS_END_HZ -> 0.0
            else -> 1.0 - ln(f / BASS_FULL_HZ) / ln(BASS_END_HZ / BASS_FULL_HZ)
        }
        val treble = when {
            !(f > TREBLE_START_HZ) -> 0.0
            f >= TREBLE_FULL_HZ -> 1.0
            else -> ln(f / TREBLE_START_HZ) / ln(TREBLE_FULL_HZ / TREBLE_START_HZ)
        }
        return when (control) {
            ToneControl.BASS -> bass
            ToneControl.TREBLE -> treble
            ToneControl.MID -> 1.0 - bass - treble
        }.toFloat()
    }

    /** Current value of the control in dB: weighted mean of the gains. */
    fun value(control: ToneControl, layout: GraphicLayout, gains: List<Float>): Float {
        val freqs = EqLayouts.frequencies(layout)
        var sum = 0.0
        var weights = 0.0
        for (i in freqs.indices) {
            val w = weight(control, freqs[i]).toDouble()
            sum += w * gains.getOrElse(i) { 0f }
            weights += w
        }
        return if (weights > 0.0) (sum / weights).toFloat() else 0f
    }

    /**
     * Gains after moving the control to [newValueDb]. Each band moves by (new - current) * weight,
     * scaled by sum(w) / sum(w²) so that [value] then reads exactly [newValueDb] (without the scale
     * the half-weighted bands would leave it short and the slider would spring back). Clamped to
     * ±[EqLimits.GRAPHIC_GAIN_DB].
     */
    fun apply(control: ToneControl, layout: GraphicLayout, gains: List<Float>, newValueDb: Float): List<Float> {
        val freqs = EqLayouts.frequencies(layout)
        val weights = DoubleArray(freqs.size) { weight(control, freqs[it]).toDouble() }
        var sum = 0.0
        var sumW = 0.0
        var sumW2 = 0.0
        for (i in freqs.indices) {
            sum += weights[i] * gains.getOrElse(i) { 0f }
            sumW += weights[i]
            sumW2 += weights[i] * weights[i]
        }
        if (!(sumW2 > 0.0)) return List(freqs.size) { gains.getOrElse(it) { 0f } }
        val step = (newValueDb - sum / sumW) * (sumW / sumW2)
        return List(freqs.size) { i ->
            (gains.getOrElse(i) { 0f } + step * weights[i]).toFloat()
                .coerceIn(-EqLimits.GRAPHIC_GAIN_DB, EqLimits.GRAPHIC_GAIN_DB)
        }
    }
}
