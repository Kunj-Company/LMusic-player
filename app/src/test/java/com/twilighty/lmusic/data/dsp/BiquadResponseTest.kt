package com.twilighty.lmusic.data.dsp

import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.log10
import kotlin.math.sin

class BiquadResponseTest {
    /** |H| in dB from the transfer function itself, with complex arithmetic written out. */
    private fun bruteForceDb(c: BiquadCoeffs, freqHz: Double, sampleRate: Int): Double {
        val w = 2 * PI * freqHz / sampleRate
        val numRe = c.b0 + c.b1 * cos(w) + c.b2 * cos(2 * w)
        val numIm = -(c.b1 * sin(w) + c.b2 * sin(2 * w))
        val denRe = 1.0 + c.a1 * cos(w) + c.a2 * cos(2 * w)
        val denIm = -(c.a1 * sin(w) + c.a2 * sin(2 * w))
        return 10 * log10((numRe * numRe + numIm * numIm) / (denRe * denRe + denIm * denIm))
    }

    @Test
    fun `peak filter reaches the requested gain at its centre and is flat far away`() {
        for (sampleRate in intArrayOf(44_100, 48_000, 96_000, 192_000)) {
            for (gain in floatArrayOf(-12f, -3f, 6f, 12f)) {
                val band = listOf(EqBand(EqFilterType.PEAK, 1000f, gain, 1.414f))
                assertThat(EqResponse.magnitudeDb(band, 1000f, sampleRate)).isWithin(0.01f).of(gain)
                assertThat(EqResponse.magnitudeDb(band, 20f, sampleRate)).isWithin(0.1f).of(0f)
                assertThat(EqResponse.magnitudeDb(band, 19_000f, sampleRate)).isWithin(0.3f).of(0f)
            }
        }
    }

    @Test
    fun `shelves reach the gain on their side, half of it at the corner and nothing on the other side`() {
        val low = listOf(EqBand(EqFilterType.LOW_SHELF, 200f, 6f, 0.707f))
        assertThat(EqResponse.magnitudeDb(low, 20f)).isWithin(0.1f).of(6f)
        assertThat(EqResponse.magnitudeDb(low, 200f)).isWithin(0.01f).of(3f)
        assertThat(EqResponse.magnitudeDb(low, 10_000f)).isWithin(0.05f).of(0f)

        val high = listOf(EqBand(EqFilterType.HIGH_SHELF, 4000f, -8f, 0.707f))
        assertThat(EqResponse.magnitudeDb(high, 20_000f)).isWithin(0.2f).of(-8f)
        assertThat(EqResponse.magnitudeDb(high, 4000f)).isWithin(0.01f).of(-4f)
        assertThat(EqResponse.magnitudeDb(high, 50f)).isWithin(0.05f).of(0f)
    }

    @Test
    fun `pass filters are 3 dB down at the corner with Q 0_707 and the notch is silent at its centre`() {
        val lowPass = listOf(EqBand(EqFilterType.LOW_PASS, 1000f, 0f, 0.7071f))
        assertThat(EqResponse.magnitudeDb(lowPass, 1000f)).isWithin(0.02f).of(-3.01f)
        assertThat(EqResponse.magnitudeDb(lowPass, 30f)).isWithin(0.01f).of(0f)
        assertThat(EqResponse.magnitudeDb(lowPass, 10_000f)).isLessThan(-35f)

        val highPass = listOf(EqBand(EqFilterType.HIGH_PASS, 1000f, 0f, 0.7071f))
        assertThat(EqResponse.magnitudeDb(highPass, 1000f)).isWithin(0.02f).of(-3.01f)
        assertThat(EqResponse.magnitudeDb(highPass, 15_000f)).isWithin(0.05f).of(0f)
        assertThat(EqResponse.magnitudeDb(highPass, 100f)).isLessThan(-35f)

        val notch = listOf(EqBand(EqFilterType.NOTCH, 1000f, 0f, 4f))
        assertThat(EqResponse.magnitudeDb(notch, 1000f)).isLessThan(-60f)
        assertThat(EqResponse.magnitudeDb(notch, 100f)).isWithin(0.05f).of(0f)
        assertThat(EqResponse.magnitudeDb(notch, 10_000f)).isWithin(0.05f).of(0f)
    }

    @Test
    fun `peak coefficients match a hand-worked example`() {
        // fs 48 kHz, f0 12 kHz (w0 = pi/2, cos 0, sin 1), Q 0.5 (alpha 1), +12.0412 dB (A = 2):
        // b = 3, 0, -1 and a = 1.5, 0, 0.5, so normalised b0 = 2, b2 = -2/3, a2 = 1/3.
        val c = Biquad.design(EqBand(EqFilterType.PEAK, 12_000f, 12.0412f, 0.5f), 48_000)!!
        assertThat(c.b0).isWithin(1e-5).of(2.0)
        assertThat(c.b1).isWithin(1e-9).of(0.0)
        assertThat(c.b2).isWithin(1e-5).of(-2.0 / 3.0)
        assertThat(c.a1).isWithin(1e-9).of(0.0)
        assertThat(c.a2).isWithin(1e-5).of(1.0 / 3.0)
    }

    @Test
    fun `design skips bands that do nothing or cannot run`() {
        assertThat(Biquad.design(EqBand(gainDb = 6f, enabled = false), 48_000)).isNull()
        assertThat(Biquad.design(EqBand(gainDb = 0.04f), 48_000)).isNull()
        assertThat(Biquad.design(EqBand(EqFilterType.LOW_SHELF, 100f, -0.01f), 48_000)).isNull()
        assertThat(Biquad.design(EqBand(freqHz = 20_000f, gainDb = 6f), 44_100)).isNull()
        assertThat(Biquad.design(EqBand(freqHz = 20_000f, gainDb = 6f), 48_000)).isNotNull()
        // Pass filters and the notch have no gain, so a zero gain must not skip them.
        assertThat(Biquad.design(EqBand(EqFilterType.HIGH_PASS, 80f, 0f, 0.707f), 48_000)).isNotNull()
        assertThat(Biquad.design(EqBand(EqFilterType.NOTCH, 50f, 0f, 4f), 48_000)).isNotNull()
    }

    @Test
    fun `closed form response agrees with the complex evaluation for every filter type`() {
        val freqs = EqResponse.logFrequencies(64)
        for (sampleRate in intArrayOf(44_100, 96_000)) {
            for (type in EqFilterType.entries) {
                for (f0 in floatArrayOf(40f, 1000f, 9000f)) {
                    val band = EqBand(type, f0, -7.5f, 2.3f)
                    val c = Biquad.design(band, sampleRate)!!
                    val curve = EqResponse.curveDb(listOf(band), freqs, sampleRate)
                    for (i in freqs.indices) {
                        val expected = bruteForceDb(c, freqs[i].toDouble(), sampleRate)
                        if (expected < -100) continue // the notch centre, floored by the closed form
                        assertThat(curve[i].toDouble()).isWithin(1e-3).of(expected)
                    }
                }
            }
        }
    }

    @Test
    fun `curve is the sum of the bands and peakDb finds a narrow peak`() {
        val a = EqBand(EqFilterType.PEAK, 300f, 5f, 1f)
        val b = EqBand(EqFilterType.HIGH_SHELF, 3000f, -4f, 0.707f)
        val both = EqResponse.magnitudeDb(listOf(a, b), 700f)
        val separate = EqResponse.magnitudeDb(listOf(a), 700f) + EqResponse.magnitudeDb(listOf(b), 700f)
        assertThat(both).isWithin(1e-4f).of(separate)

        val narrow = listOf(EqBand(EqFilterType.PEAK, 1234f, 9f, 10f))
        assertThat(EqResponse.peakDb(narrow)).isWithin(0.01f).of(9f)
        assertThat(EqResponse.peakDb(emptyList())).isEqualTo(0f)
        assertThat(EqResponse.peakDb(listOf(EqBand(EqFilterType.PEAK, 1000f, -6f, 0.3f)))).isLessThan(0f)
    }

    @Test
    fun `log frequencies run from 20 Hz to 20 kHz in equal ratios`() {
        val f = EqResponse.logFrequencies(4)
        assertThat(f[0]).isWithin(0.001f).of(20f)
        assertThat(f[1]).isWithin(0.01f).of(200f)
        assertThat(f[2]).isWithin(0.1f).of(2000f)
        assertThat(f[3]).isWithin(1f).of(20_000f)
    }
}
