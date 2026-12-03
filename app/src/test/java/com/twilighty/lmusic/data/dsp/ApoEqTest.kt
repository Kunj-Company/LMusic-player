package com.twilighty.lmusic.data.dsp

import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test
import kotlin.math.abs

class ApoEqTest {
    private val autoEq = "Preamp: -6.3 dB\n" +
        "Filter 1: ON LSC Fc 105 Hz Gain 6.5 dB Q 0.70\n" +
        "Filter 2: ON PK Fc 125 Hz Gain -2.7 dB Q 0.55\n" +
        "Filter 6: ON HSC Fc 10000 Hz Gain -3.1 dB Q 0.70"

    @Test
    fun `parses an AutoEq parametric file`() {
        val result = ApoEq.parse(autoEq) as ApoImport.Parametric
        assertThat(result.preampDb).isEqualTo(-6.3f)
        assertThat(result.skippedLines).isEqualTo(0)
        assertThat(result.bands).containsExactly(
            EqBand(EqFilterType.LOW_SHELF, 105f, 6.5f, 0.70f, true),
            EqBand(EqFilterType.PEAK, 125f, -2.7f, 0.55f, true),
            EqBand(EqFilterType.HIGH_SHELF, 10000f, -3.1f, 0.70f, true),
        ).inOrder()
    }

    @Test
    fun `tolerates Windows line endings, comments, comma decimals and any letter case`() {
        val text = "﻿# made by hand\r\n" +
            "PREAMP: -2,5 dB\r\n" +
            "preamp: -1 db # a second one adds up\r\n" +
            "\r\n" +
            "filter: on pk fc 1000 hz gain 3,5 db q 2,0\r\n" +
            "Filter 2: OFF PK Fc 2000 Hz Gain 4 dB BW Oct 1\r\n" +
            "# Filter 3: ON PK Fc 3000 Hz Gain 9 dB Q 1\r\n"
        val result = ApoEq.parse(text) as ApoImport.Parametric
        assertThat(result.preampDb).isEqualTo(-3.5f)
        assertThat(result.bands).hasSize(2)
        assertThat(result.bands[0]).isEqualTo(EqBand(EqFilterType.PEAK, 1000f, 3.5f, 2f, true))
        assertThat(result.bands[1].enabled).isFalse()
        // One octave of bandwidth is Q = sqrt(2).
        assertThat(result.bands[1].q).isWithin(1e-3f).of(1.4142f)
    }

    @Test
    fun `maps every filter type and gives defaults when Q is missing`() {
        val text = """
            Filter 1: ON PEQ Fc 100 Hz Gain 1 dB
            Filter 2: ON Modal Fc 100 Hz Gain 1 dB Q 3
            Filter 3: ON LS Fc 100 Hz Gain 1 dB
            Filter 4: ON HS Fc 100 Hz Gain 1 dB
            Filter 5: ON LP Fc 100 Hz
            Filter 6: ON LPQ Fc 100 Hz Q 1.2
            Filter 7: ON HP Fc 100 Hz
            Filter 8: ON HPQ Fc 100 Hz Q 1.2
            Filter 9: ON NO Fc 100 Hz
            Filter 10: ON LSC 6 dB Fc 100 Hz Gain 1 dB
        """.trimIndent()
        val result = ApoEq.parse(text) as ApoImport.Parametric
        assertThat(result.preampDb).isNull()
        assertThat(result.bands.map { it.type }).containsExactly(
            EqFilterType.PEAK, EqFilterType.PEAK, EqFilterType.LOW_SHELF, EqFilterType.HIGH_SHELF,
            EqFilterType.LOW_PASS, EqFilterType.LOW_PASS, EqFilterType.HIGH_PASS, EqFilterType.HIGH_PASS,
            EqFilterType.NOTCH, EqFilterType.LOW_SHELF,
        ).inOrder()
        assertThat(result.bands.map { it.q }).containsExactly(
            1.414f, 3f, 0.707f, 0.707f, 0.707f, 1.2f, 0.707f, 1.2f, 4f, 0.707f,
        ).inOrder()
        assertThat(result.bands[9].gainDb).isEqualTo(1f)
    }

    @Test
    fun `counts unsupported filters and filters past the limit as skipped and clamps values`() {
        val lines = StringBuilder()
        lines.append("Filter 1: ON BP Fc 500 Hz Q 2\n")
        lines.append("Filter 2: ON PK Gain 3 dB Q 1\n") // no frequency
        lines.append("Filter 3: MAYBE PK Fc 500 Hz Gain 3 dB Q 1\n")
        lines.append("Filter 4: ON PK Fc 5 Hz Gain 40 dB Q 99\n")
        for (i in 0 until 20) lines.append("Filter ${i + 5}: ON PK Fc ${100 + i * 100} Hz Gain 1 dB Q 1\n")
        lines.append("Device: Speakers\n")
        val result = ApoEq.parse(lines.toString()) as ApoImport.Parametric
        assertThat(result.bands).hasSize(EqLimits.MAX_PARAMETRIC_BANDS)
        assertThat(result.skippedLines).isEqualTo(3 + 5)
        assertThat(result.bands[0]).isEqualTo(EqBand(EqFilterType.PEAK, 20f, 20f, 10f, true))
    }

    @Test
    fun `parses a GraphicEQ line sorted by frequency`() {
        val result = ApoEq.parse("GraphicEQ: 1000 2.5; 20 -0.2; 21 -0,4; 20000 -6; nonsense") as ApoImport.Graphic
        assertThat(result.points).containsExactly(20f to -0.2f, 21f to -0.4f, 1000f to 2.5f, 20000f to -6f).inOrder()
    }

    @Test
    fun `garbage fails with a readable reason`() {
        for (text in listOf("", "hello world", "{\"json\": true}", "Preamp: -3 dB", "GraphicEQ:", "Filter 1: ON XYZ Fc 100 Hz")) {
            val result = ApoEq.parse(text)
            assertThat(result).isInstanceOf(ApoImport.Failed::class.java)
            assertThat((result as ApoImport.Failed).reason).isNotEmpty()
            assertThat(ApoEq.toPreset(result, "x", "X")).isNull()
        }
    }

    @Test
    fun `a parametric import becomes a parametric preset with its preamp`() {
        val preset = ApoEq.toPreset(ApoEq.parse(autoEq), "import_1", "HD 650")!!
        assertThat(preset.id).isEqualTo("import_1")
        assertThat(preset.name).isEqualTo("HD 650")
        assertThat(preset.builtIn).isFalse()
        assertThat(preset.parametric).isTrue()
        assertThat(preset.parametricBands).hasSize(3)
        assertThat(preset.preampDb).isEqualTo(-6.3f)
    }

    @Test
    fun `a graphic import is fitted so the real response follows the drawn curve`() {
        // A smooth headphone-correction-like curve.
        val text = "GraphicEQ: 20 4; 60 5; 150 1; 400 -1; 1000 0; 3000 -4; 6000 2; 10000 -2; 20000 -5"
        val import = ApoEq.parse(text) as ApoImport.Graphic
        val preset = ApoEq.toPreset(import, "import_2", "Curve")!!
        assertThat(preset.parametric).isFalse()
        assertThat(preset.graphicLayout).isEqualTo(GraphicLayout.BANDS_31)
        assertThat(preset.graphicGains).hasSize(31)
        assertThat(preset.preampDb).isNull()
        for (g in preset.graphicGains) assertThat(abs(g)).isAtMost(12f)

        val freqs = EqLayouts.frequencies(GraphicLayout.BANDS_31)
        val xs = FloatArray(import.points.size) { import.points[it].first }
        val ys = FloatArray(import.points.size) { import.points[it].second }
        val fitted = EqResponse.curveDb(EqLayouts.bands(GraphicLayout.BANDS_31, preset.graphicGains), freqs)
        val naive = EqResponse.curveDb(
            EqLayouts.bands(GraphicLayout.BANDS_31, List(31) { EqLayouts.interpolateLog(xs, ys, freqs[it]) }),
            freqs,
        )
        var worstFitted = 0f
        var worstNaive = 0f
        for (i in freqs.indices) {
            val target = EqLayouts.interpolateLog(xs, ys, freqs[i])
            worstFitted = maxOf(worstFitted, abs(fitted[i] - target))
            worstNaive = maxOf(worstNaive, abs(naive[i] - target))
        }
        assertThat(worstFitted).isLessThan(0.5f)
        // Setting each slider to the curve's value overshoots; the fit is what makes it right.
        assertThat(worstNaive).isGreaterThan(worstFitted * 3f)
    }

    @Test
    fun `a graphic curve too tall for the sliders is centred, not cut off at one end`() {
        val preset = ApoEq.toPreset(ApoEq.parse("GraphicEQ: 20 0; 20000 -16"), "import_3", "Tilt")!!
        assertThat(preset.graphicGains.first()).isGreaterThan(4f)
        assertThat(preset.graphicGains.last()).isLessThan(-4f)
    }

    @Test
    fun `export then parse gives back the same bands and preamp`() {
        val bands = listOf(
            EqBand(EqFilterType.LOW_SHELF, 105f, 6.5f, 0.7f),
            EqBand(EqFilterType.PEAK, 1234.5f, -2.75f, 0.55f),
            EqBand(EqFilterType.PEAK, 3000f, 4f, 2f, enabled = false),
            EqBand(EqFilterType.HIGH_SHELF, 10000f, -3.1f, 0.7f),
            EqBand(EqFilterType.LOW_PASS, 18000f, 0f, 0.707f),
            EqBand(EqFilterType.HIGH_PASS, 30f, 0f, 0.5f),
            EqBand(EqFilterType.NOTCH, 50f, 0f, 8f),
        )
        val profile = EqProfile(mode = EqMode.PARAMETRIC, parametricBands = bands, autoPreamp = false, preampDb = -6.3f)
        val text = ApoEq.export(profile)
        assertThat(text).startsWith("Preamp: -6.3 dB\nFilter 1: ON LSC Fc 105 Hz Gain 6.50 dB Q 0.700\n")
        assertThat(text).contains("Filter 3: OFF PK Fc 3000 Hz")

        val back = ApoEq.parse(text) as ApoImport.Parametric
        assertThat(back.skippedLines).isEqualTo(0)
        assertThat(back.preampDb).isEqualTo(-6.3f)
        assertThat(back.bands).hasSize(bands.size)
        for (i in bands.indices) {
            assertThat(back.bands[i].type).isEqualTo(bands[i].type)
            assertThat(back.bands[i].enabled).isEqualTo(bands[i].enabled)
            assertThat(back.bands[i].freqHz).isWithin(0.01f).of(bands[i].freqHz)
            assertThat(back.bands[i].gainDb).isWithin(0.006f).of(bands[i].gainDb)
            assertThat(back.bands[i].q).isWithin(0.001f).of(bands[i].q)
        }
    }

    @Test
    fun `export of a graphic profile writes the auto preamp, the non-zero bands and the bass shelf`() {
        val profile = EqProfile().withPreset(EqPresets.find("bass_boost")!!).copy(bassBoostDb = 3f)
        val text = ApoEq.export(profile)
        val back = ApoEq.parse(text) as ApoImport.Parametric
        assertThat(back.bands).hasSize(5)
        assertThat(back.bands.last().type).isEqualTo(EqFilterType.LOW_SHELF)
        assertThat(back.preampDb!!).isWithin(0.051f).of(profile.autoPreampDb())
        assertThat(ApoEq.export(EqProfile())).isEqualTo("Preamp: 0.0 dB\n")
    }
}
