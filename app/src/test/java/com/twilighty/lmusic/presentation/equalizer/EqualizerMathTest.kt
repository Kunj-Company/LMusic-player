package com.twilighty.lmusic.presentation.equalizer

import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test
import java.util.Locale

class EqualizerMathTest {

    private val map = GraphMapper(left = 10f, top = 20f, width = 300f, height = 240f, rangeDb = 12f)

    @Test
    fun `frequency axis is logarithmic from 20 Hz to 20 kHz`() {
        assertThat(map.xOf(20f)).isWithin(0.01f).of(10f)
        assertThat(map.xOf(20_000f)).isWithin(0.01f).of(310f)
        // Each decade takes a third of the width.
        assertThat(map.xOf(200f)).isWithin(0.01f).of(110f)
        assertThat(map.xOf(2_000f)).isWithin(0.01f).of(210f)
        // Out-of-range frequencies stay on the plot.
        assertThat(map.xOf(5f)).isWithin(0.01f).of(10f)
    }

    @Test
    fun `frequency and x convert both ways`() {
        for (freq in floatArrayOf(20f, 63f, 1_000f, 8_000f, 20_000f)) {
            assertThat(map.freqAt(map.xOf(freq)) / freq).isWithin(0.001f).of(1f)
        }
    }

    @Test
    fun `gain axis puts zero in the middle and boosts on top`() {
        assertThat(map.yOf(0f)).isWithin(0.01f).of(140f)
        assertThat(map.yOf(12f)).isWithin(0.01f).of(20f)
        assertThat(map.yOf(-12f)).isWithin(0.01f).of(260f)
        assertThat(map.dbAt(map.yOf(4.5f))).isWithin(0.001f).of(4.5f)
        // Beyond the plot the reading stops at the range.
        assertThat(map.dbAt(-500f)).isEqualTo(12f)
    }

    @Test
    fun `dragging moves gain by pixels and may pass the visible range up to the limit`() {
        // 240 px cover 24 dB, so 10 px is 1 dB; up is negative y.
        assertThat(map.dragGain(startDb = 3f, dyPx = -10f, limitDb = 20f)).isWithin(0.001f).of(4f)
        assertThat(map.dragGain(startDb = 11f, dyPx = -50f, limitDb = 20f)).isWithin(0.001f).of(16f)
        assertThat(map.dragGain(startDb = 11f, dyPx = -500f, limitDb = 20f)).isEqualTo(20f)
        assertThat(map.dragGain(startDb = 0f, dyPx = 500f, limitDb = 12f)).isEqualTo(-12f)
    }

    @Test
    fun `dragging sideways moves frequency by decades`() {
        assertThat(map.dragFrequency(startHz = 100f, dxPx = 100f)).isWithin(0.5f).of(1_000f)
        assertThat(map.dragFrequency(startHz = 100f, dxPx = -100f)).isEqualTo(20f)
    }

    @Test
    fun `graph range widens only when a value passes 12 dB`() {
        assertThat(EqGraphRange.forValues(floatArrayOf(-12f, 0f, 12f), listOf(12f))).isEqualTo(12f)
        assertThat(EqGraphRange.forValues(floatArrayOf(0f, 13f), emptyList())).isEqualTo(20f)
        assertThat(EqGraphRange.forValues(floatArrayOf(0f), listOf(-15f))).isEqualTo(20f)
    }

    @Test
    fun `nearest point respects the radius`() {
        val xs = floatArrayOf(0f, 50f, 100f)
        val ys = floatArrayOf(0f, 0f, 0f)
        assertThat(nearestPointIndex(xs, ys, 58f, 5f, radius = 20f)).isEqualTo(1)
        assertThat(nearestPointIndex(xs, ys, 76f, 0f, radius = 30f)).isEqualTo(2)
        assertThat(nearestPointIndex(xs, ys, 50f, 40f, radius = 20f)).isEqualTo(-1)
    }

    @Test
    fun `log slider maps both ways`() {
        assertThat(logFraction(20f, 20f, 20_000f)).isWithin(1e-4f).of(0f)
        assertThat(logFraction(20_000f, 20f, 20_000f)).isWithin(1e-4f).of(1f)
        assertThat(logFraction(1f, 0.1f, 10f)).isWithin(1e-4f).of(0.5f)
        assertThat(logValue(0.5f, 0.1f, 10f)).isWithin(1e-4f).of(1f)
        assertThat(logValue(logFraction(440f, 20f, 20_000f), 20f, 20_000f)).isWithin(0.01f).of(440f)
        assertThat(logValue(2f, 20f, 20_000f)).isEqualTo(20_000f)
    }

    @Test
    fun `snapping and rounding`() {
        assertThat(snapTo(3.26f, 0.5f)).isEqualTo(3.5f)
        assertThat(snapTo(-0.2f, 0.5f)).isEqualTo(0f)
        assertThat(snapTo(1.44f, 0.1f)).isWithin(1e-5f).of(1.4f)
        assertThat(roundFrequency(1_234f)).isEqualTo(1_230f)
        assertThat(roundFrequency(87.6f)).isWithin(1e-3f).of(87.6f)
        assertThat(roundFrequency(15_555f)).isEqualTo(15_600f)
        assertThat(roundFrequency(5f)).isEqualTo(20f)
        assertThat(roundFrequency(99_999f)).isEqualTo(20_000f)
    }

    @Test
    fun `detent is felt when reaching or passing it, not when leaving it`() {
        assertThat(crossedDetent(-0.5f, 0f)).isTrue()
        assertThat(crossedDetent(0.5f, -0.5f)).isTrue()
        assertThat(crossedDetent(0f, 0.5f)).isFalse()
        assertThat(crossedDetent(1f, 2f)).isFalse()
        assertThat(crossedDetent(0.9f, 1.1f, detent = 1f)).isTrue()
    }

    @Test
    fun `gains are padded to the layout when one is set`() {
        assertThat(gainsWith(listOf(1f, 2f), bandCount = 4, index = 3, value = 5f))
            .containsExactly(1f, 2f, 0f, 5f).inOrder()
        assertThat(gainsWith(listOf(1f, 2f, 3f), bandCount = 2, index = 0, value = -1f))
            .containsExactly(-1f, 2f).inOrder()
    }

    @Test
    fun `a new band goes to the widest gap`() {
        assertThat(largestGapFrequency(emptyList())).isEqualTo(1_000f)
        // 20 Hz..1 kHz is wider (in octaves) than 1 kHz..20 kHz; its middle is about 141 Hz.
        assertThat(largestGapFrequency(listOf(1_000f))).isWithin(1f).of(141f)
        // Between 100 Hz and 10 kHz the middle is 1 kHz.
        assertThat(largestGapFrequency(listOf(100f, 10_000f))).isWithin(1f).of(1_000f)
        // A crowded low end sends the band to the top.
        val top = largestGapFrequency(listOf(30f, 60f, 120f, 250f, 500f))
        assertThat(top).isGreaterThan(500f)
        assertThat(top).isLessThan(20_000f)
    }

    @Test
    fun `decibels are formatted with a sign and one decimal`() {
        assertThat(formatDbValue(3f, Locale.US)).isEqualTo("+3.0")
        assertThat(formatDbValue(-4.56f, Locale.US)).isEqualTo("−4.6")
        assertThat(formatDbValue(0f, Locale.US)).isEqualTo("0.0")
        // No "−0.0" for values that round to zero.
        assertThat(formatDbValue(-0.04f, Locale.US)).isEqualTo("0.0")
        assertThat(formatDb(12f, Locale.US)).isEqualTo("+12.0 dB")
        assertThat(formatDbValue(1.5f, Locale.GERMANY)).isEqualTo("+1,5")
    }

    @Test
    fun `frequencies switch to kilohertz at 1000`() {
        assertThat(formatFrequency(31.5f, Locale.US)).isEqualTo("32 Hz")
        assertThat(formatFrequency(250f, Locale.US)).isEqualTo("250 Hz")
        assertThat(formatFrequency(1_000f, Locale.US)).isEqualTo("1 kHz")
        assertThat(formatFrequency(1_250f, Locale.US)).isEqualTo("1.25 kHz")
        assertThat(formatFrequency(16_000f, Locale.US)).isEqualTo("16 kHz")
        assertThat(isKilohertz(999f)).isFalse()
        assertThat(isKilohertz(1_000f)).isTrue()
    }

    @Test
    fun `q and percent`() {
        assertThat(formatQ(1.414f, Locale.US)).isEqualTo("1.41")
        assertThat(formatPercent(0.3f)).isEqualTo("30%")
        assertThat(formatPercent(2f)).isEqualTo("200%")
    }

    @Test
    fun `typed numbers accept commas and the typographic minus`() {
        assertThat(parseNumber(" 3,5 ")).isEqualTo(3.5f)
        assertThat(parseNumber("−4.6")).isEqualTo(-4.6f)
        assertThat(parseNumber("+2")).isEqualTo(2f)
        assertThat(parseNumber("abc")).isNull()
        assertThat(parseNumber("NaN")).isNull()
    }

    @Test
    fun `typed frequencies accept units`() {
        assertThat(parseFrequency("440")).isEqualTo(440f)
        assertThat(parseFrequency("440 Hz")).isEqualTo(440f)
        assertThat(parseFrequency("1.2k")).isEqualTo(1_200f)
        assertThat(parseFrequency("1,2 kHz")).isEqualTo(1_200f)
        assertThat(parseFrequency("-5")).isNull()
        assertThat(parseFrequency("k")).isNull()
    }

    @Test
    fun `curve lookup picks the closest point`() {
        val curve = EqCurve(floatArrayOf(20f, 200f, 2_000f, 20_000f), floatArrayOf(1f, 2f, 3f, 4f))
        assertThat(curve.valueAt(60f)).isEqualTo(1f)
        assertThat(curve.valueAt(1_000f)).isEqualTo(3f)
        assertThat(curve.valueAt(30_000f)).isEqualTo(4f)
        assertThat(EqCurve.EMPTY.valueAt(1_000f)).isEqualTo(0f)
    }
}
