package com.twilighty.lmusic.data.dsp

import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test
import kotlin.math.abs

class EqProfileOpsTest {
    // ---- layouts

    @Test
    fun `layouts have the right band counts, edges and Q`() {
        for (layout in GraphicLayout.entries) {
            val f = EqLayouts.frequencies(layout)
            assertThat(f.size).isEqualTo(layout.bandCount)
            for (i in 1 until f.size) assertThat(f[i]).isGreaterThan(f[i - 1])
            assertThat(EqLayouts.bands(layout, emptyList())).hasSize(layout.bandCount)
            assertThat(EqLayouts.labels(layout)).hasSize(layout.bandCount)
        }
        val ten = EqLayouts.frequencies(GraphicLayout.BANDS_10)
        assertThat(ten[0]).isEqualTo(31.25f)
        assertThat(ten[5]).isEqualTo(1000f)
        assertThat(ten[9]).isEqualTo(16000f)
        val thirtyOne = EqLayouts.frequencies(GraphicLayout.BANDS_31)
        assertThat(thirtyOne[0]).isEqualTo(20f)
        assertThat(thirtyOne[30]).isWithin(1f).of(20480f)
        assertThat(EqLayouts.frequencies(GraphicLayout.BANDS_15)[14]).isEqualTo(16000f)
        assertThat(EqLayouts.q(GraphicLayout.BANDS_10)).isEqualTo(1.414f)
        assertThat(EqLayouts.q(GraphicLayout.BANDS_15)).isEqualTo(2.145f)
        assertThat(EqLayouts.q(GraphicLayout.BANDS_31)).isEqualTo(4.318f)
    }

    @Test
    fun `bands are peaks at the layout's frequencies with missing gains as zero`() {
        val bands = EqLayouts.bands(GraphicLayout.BANDS_10, listOf(3f, -2f))
        assertThat(bands[0]).isEqualTo(EqBand(EqFilterType.PEAK, 31.25f, 3f, 1.414f, true))
        assertThat(bands[1].gainDb).isEqualTo(-2f)
        assertThat(bands[9]).isEqualTo(EqBand(EqFilterType.PEAK, 16000f, 0f, 1.414f, true))
    }

    @Test
    fun `labels are short`() {
        assertThat(EqLayouts.label(31.25f)).isEqualTo("31")
        assertThat(EqLayouts.label(62.5f)).isEqualTo("63")
        assertThat(EqLayouts.label(125f)).isEqualTo("125")
        assertThat(EqLayouts.label(1000f)).isEqualTo("1k")
        assertThat(EqLayouts.label(2500f)).isEqualTo("2.5k")
        assertThat(EqLayouts.label(6300f)).isEqualTo("6.3k")
        assertThat(EqLayouts.label(16000f)).isEqualTo("16k")
        assertThat(EqLayouts.label(999.8f)).isEqualTo("1k")
        assertThat(EqLayouts.labels(GraphicLayout.BANDS_10))
            .containsExactly("31", "63", "125", "250", "500", "1k", "2k", "4k", "8k", "16k").inOrder()
        assertThat(EqLayouts.labels(GraphicLayout.BANDS_31)[17]).isEqualTo("1k")
    }

    @Test
    fun `resampling keeps a flat curve flat`() {
        for (from in GraphicLayout.entries) {
            for (to in GraphicLayout.entries) {
                val out = EqLayouts.resample(List(from.bandCount) { 2.5f }, from, to)
                assertThat(out).hasSize(to.bandCount)
                for (g in out) assertThat(g).isWithin(1e-5f).of(2.5f)
            }
        }
        assertThat(EqLayouts.resample(emptyList(), GraphicLayout.BANDS_10, GraphicLayout.BANDS_15))
            .isEqualTo(List(15) { 0f })
    }

    @Test
    fun `10 to 31 to 10 bands is close to where it started`() {
        for (preset in EqPresets.builtIn) {
            val wide = EqLayouts.resample(preset.graphicGains, GraphicLayout.BANDS_10, GraphicLayout.BANDS_31)
            val back = EqLayouts.resample(wide, GraphicLayout.BANDS_31, GraphicLayout.BANDS_10)
            for (i in back.indices) assertThat(back[i]).isWithin(0.3f).of(preset.graphicGains[i])
        }
    }

    // ---- tone macro

    @Test
    fun `tone weights are a partition of unity`() {
        for (f in EqResponse.logFrequencies(200)) {
            var sum = 0f
            for (control in ToneControl.entries) {
                val w = ToneMacro.weight(control, f)
                assertThat(w).isAtLeast(0f)
                assertThat(w).isAtMost(1f)
                sum += w
            }
            assertThat(sum).isWithin(1e-5f).of(1f)
        }
        assertThat(ToneMacro.weight(ToneControl.BASS, 50f)).isEqualTo(1f)
        assertThat(ToneMacro.weight(ToneControl.BASS, 200f)).isWithin(1e-5f).of(0.5f)
        assertThat(ToneMacro.weight(ToneControl.BASS, 400f)).isEqualTo(0f)
        assertThat(ToneMacro.weight(ToneControl.MID, 1000f)).isEqualTo(1f)
        assertThat(ToneMacro.weight(ToneControl.TREBLE, 2500f)).isEqualTo(0f)
        assertThat(ToneMacro.weight(ToneControl.TREBLE, 6000f)).isEqualTo(1f)
        assertThat(ToneMacro.weight(ToneControl.TREBLE, 16000f)).isEqualTo(1f)
    }

    @Test
    fun `tone value of a flat curve is its level`() {
        for (layout in GraphicLayout.entries) {
            for (control in ToneControl.entries) {
                assertThat(ToneMacro.value(control, layout, List(layout.bandCount) { 3f })).isWithin(1e-5f).of(3f)
                assertThat(ToneMacro.value(control, layout, emptyList())).isEqualTo(0f)
            }
        }
    }

    @Test
    fun `applying a tone value reads back the same value`() {
        val start = EqPresets.find("rock")!!.graphicGains
        for (layout in GraphicLayout.entries) {
            val gains = EqLayouts.resample(start, GraphicLayout.BANDS_10, layout)
            for (control in ToneControl.entries) {
                for (wanted in floatArrayOf(-4f, 0f, 2.5f, 5f)) {
                    val moved = ToneMacro.apply(control, layout, gains, wanted)
                    assertThat(moved).hasSize(layout.bandCount)
                    assertThat(ToneMacro.value(control, layout, moved)).isWithin(1e-3f).of(wanted)
                }
            }
        }
    }

    @Test
    fun `bass control leaves the treble bands alone and clamps`() {
        val flat = List(10) { 0f }
        val boosted = ToneMacro.apply(ToneControl.BASS, GraphicLayout.BANDS_10, flat, 6f)
        assertThat(boosted[0]).isGreaterThan(5.9f)
        assertThat(boosted[0]).isEqualTo(boosted[1])
        for (i in 4..9) assertThat(boosted[i]).isEqualTo(0f)
        val maxed = ToneMacro.apply(ToneControl.TREBLE, GraphicLayout.BANDS_10, List(10) { 11f }, 40f)
        for (g in maxed) assertThat(g).isAtMost(12f)
        assertThat(maxed[9]).isEqualTo(12f)
    }

    // ---- presets

    @Test
    fun `built-in presets are valid and have the contract's ids`() {
        val ids = EqPresets.builtIn.map { it.id }
        assertThat(ids).containsExactly(
            "flat", "bass_boost", "bass_reducer", "treble_boost", "treble_reducer", "vocal", "rock", "pop", "jazz",
            "classical", "electronic", "hip_hop", "acoustic", "rnb", "dance", "metal", "loudness", "small_speakers",
            "late_night", "podcast",
        ).inOrder()
        assertThat(EqPresets.builtIn.map { it.name }.toSet()).hasSize(20)
        for (preset in EqPresets.builtIn) {
            assertThat(preset.builtIn).isTrue()
            assertThat(preset.parametric).isFalse()
            assertThat(preset.graphicLayout).isEqualTo(GraphicLayout.BANDS_10)
            assertThat(preset.graphicGains).hasSize(10)
            assertThat(preset.name).isNotEmpty()
            for (g in preset.graphicGains) assertThat(abs(g)).isAtMost(12f)
        }
        assertThat(EqPresets.find("flat")!!.graphicGains).isEqualTo(List(10) { 0f })
        assertThat(EqPresets.find("podcast")!!.name).isEqualTo("Spoken word")
    }

    @Test
    fun `find looks in built-in and user presets`() {
        val mine = EqPreset(id = "user_1", name = "Mine")
        assertThat(EqPresets.find("rock")!!.name).isEqualTo("Rock")
        assertThat(EqPresets.find("user_1", listOf(mine))).isEqualTo(mine)
        assertThat(EqPresets.find("user_1")).isNull()
        assertThat(EqPresets.find(null, listOf(mine))).isNull()
    }

    // ---- profile operations

    @Test
    fun `normalized clamps and pads`() {
        val messy = EqProfile(
            graphicLayout = GraphicLayout.BANDS_10,
            graphicGains = listOf(30f, -30f, Float.NaN),
            parametricBands = List(20) { EqBand(EqFilterType.PEAK, 5f, 99f, 50f) } ,
            preampDb = 40f,
            bassBoostDb = -3f,
            stereoWidth = 9f,
            balance = -4f,
        ).normalized()
        assertThat(messy.graphicGains).isEqualTo(listOf(12f, -12f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f))
        assertThat(messy.parametricBands).hasSize(16)
        assertThat(messy.parametricBands[0]).isEqualTo(EqBand(EqFilterType.PEAK, 20f, 20f, 10f, true))
        assertThat(messy.preampDb).isEqualTo(6f)
        assertThat(messy.bassBoostDb).isEqualTo(0f)
        assertThat(messy.stereoWidth).isEqualTo(2f)
        assertThat(messy.balance).isEqualTo(-1f)

        val long = EqProfile(graphicGains = List(31) { 1f }).normalized()
        assertThat(long.graphicGains).hasSize(10)
        val clean = EqProfile().normalized()
        assertThat(clean.normalized()).isEqualTo(clean)
    }

    @Test
    fun `active and audible bands follow the mode and the bass boost`() {
        val bands = listOf(EqBand(EqFilterType.HIGH_SHELF, 8000f, 3f, 0.7f))
        val profile = EqProfile(graphicGains = List(10) { 1f }, parametricBands = bands, bassBoostDb = 4f)
        assertThat(profile.copy(mode = EqMode.SIMPLE).activeBands()).hasSize(10)
        assertThat(profile.copy(mode = EqMode.GRAPHIC).activeBands()).hasSize(10)
        assertThat(profile.copy(mode = EqMode.PARAMETRIC).activeBands()).isEqualTo(bands)
        val audible = profile.copy(mode = EqMode.PARAMETRIC).audibleBands()
        assertThat(audible).hasSize(2)
        assertThat(audible[1]).isEqualTo(EqBand(EqFilterType.LOW_SHELF, 100f, 4f, 0.707f, true))
        assertThat(profile.copy(bassBoostDb = 0f).audibleBands()).hasSize(10)
    }

    @Test
    fun `auto preamp cancels the peak of the curve`() {
        for (preset in EqPresets.builtIn) {
            val profile = EqProfile().withPreset(preset).copy(bassBoostDb = 6f)
            val bands = profile.audibleBands()
            val preamp = profile.autoPreampDb()
            val peak = EqResponse.peakDb(bands)
            assertThat(peak).isGreaterThan(0f)
            assertThat(peak + preamp).isWithin(1e-4f).of(-0.2f)
            // Nothing between 20 Hz and 20 kHz ends up above full scale.
            val curve = EqResponse.curveDb(bands, EqResponse.logFrequencies(1000))
            for (db in curve) assertThat(db + preamp).isAtMost(0f)
            assertThat(profile.effectivePreampDb()).isEqualTo(preamp)
        }
    }

    @Test
    fun `auto preamp is zero for flat and cut-only curves and manual preamp wins when auto is off`() {
        assertThat(EqProfile().autoPreampDb()).isEqualTo(0f)
        val cut = EqProfile().withPreset(EqPresets.find("bass_reducer")!!)
        assertThat(cut.autoPreampDb()).isEqualTo(0f)
        val manual = EqProfile().withPreset(EqPresets.find("bass_boost")!!).copy(autoPreamp = false, preampDb = -3f)
        assertThat(manual.effectivePreampDb()).isEqualTo(-3f)
        assertThat(manual.autoPreampDb()).isLessThan(-5f)
    }

    @Test
    fun `isFlat means no audible change`() {
        assertThat(EqProfile().isFlat()).isTrue()
        assertThat(EqProfile(graphicGains = List(10) { 0f }).isFlat()).isTrue()
        assertThat(EqProfile(graphicGains = listOf(0f, 1f)).isFlat()).isFalse()
        assertThat(EqProfile(bassBoostDb = 3f).isFlat()).isFalse()
        assertThat(EqProfile(mono = true).isFlat()).isFalse()
        assertThat(EqProfile(stereoWidth = 1.2f).isFlat()).isFalse()
        assertThat(EqProfile(balance = 0.1f).isFlat()).isFalse()
        assertThat(EqProfile(autoPreamp = false, preampDb = -2f).isFlat()).isFalse()
        assertThat(EqProfile(autoPreamp = true, preampDb = -2f).isFlat()).isTrue()
        val disabled = listOf(EqBand(gainDb = 6f, enabled = false))
        assertThat(EqProfile(mode = EqMode.PARAMETRIC, parametricBands = disabled).isFlat()).isTrue()
        val highPass = listOf(EqBand(EqFilterType.HIGH_PASS, 60f, 0f, 0.7f))
        assertThat(EqProfile(mode = EqMode.PARAMETRIC, parametricBands = highPass).isFlat()).isFalse()
        // Graphic gains do not play in parametric mode.
        assertThat(EqProfile(mode = EqMode.PARAMETRIC, graphicGains = listOf(5f)).isFlat()).isTrue()
    }

    @Test
    fun `toDspConfig carries the effective preamp, enabled bands and stereo settings`() {
        val profile = EqProfile(
            mode = EqMode.PARAMETRIC,
            parametricBands = listOf(
                EqBand(EqFilterType.PEAK, 1000f, 6f, 1f),
                EqBand(EqFilterType.PEAK, 2000f, 9f, 1f, enabled = false),
            ),
            bassBoostDb = 5f,
            stereoWidth = 1.5f,
            balance = -0.25f,
            mono = true,
        )
        val config = profile.toDspConfig()
        assertThat(config.active).isTrue()
        assertThat(config.bands).hasSize(2)
        assertThat(config.bands[0].freqHz).isEqualTo(1000f)
        assertThat(config.bands[1].type).isEqualTo(EqFilterType.LOW_SHELF)
        assertThat(config.preampDb).isEqualTo(profile.effectivePreampDb())
        assertThat(config.preampDb).isLessThan(-6f)
        assertThat(config.stereoWidth).isEqualTo(1.5f)
        assertThat(config.balance).isEqualTo(-0.25f)
        assertThat(config.mono).isTrue()

        val off = profile.toDspConfig(active = false)
        assertThat(off.active).isFalse()
        assertThat(off).isEqualTo(DspConfig.BYPASS)
    }

    @Test
    fun `withPreset resamples a graphic preset and keeps the simple or graphic mode`() {
        val rock = EqPresets.find("rock")!!
        val simple = EqProfile(mode = EqMode.SIMPLE, presetId = null).withPreset(rock)
        assertThat(simple.mode).isEqualTo(EqMode.SIMPLE)
        assertThat(simple.presetId).isEqualTo("rock")
        assertThat(simple.graphicGains).isEqualTo(rock.graphicGains)
        assertThat(simple.autoPreamp).isTrue()

        val wide = EqProfile(mode = EqMode.GRAPHIC, graphicLayout = GraphicLayout.BANDS_31).withPreset(rock)
        assertThat(wide.mode).isEqualTo(EqMode.GRAPHIC)
        assertThat(wide.graphicGains).hasSize(31)
        assertThat(wide.graphicGains[0]).isEqualTo(4f)

        val fromParametric = EqProfile(mode = EqMode.PARAMETRIC).withPreset(rock)
        assertThat(fromParametric.mode).isEqualTo(EqMode.GRAPHIC)
    }

    @Test
    fun `withPreset applies a parametric preset and its preamp`() {
        val bands = listOf(EqBand(EqFilterType.LOW_SHELF, 105f, 6.5f, 0.7f))
        val preset = EqPreset(id = "import_1", name = "HD 650", parametric = true, parametricBands = bands, preampDb = -6.3f)
        val profile = EqProfile(graphicGains = List(10) { 2f }).withPreset(preset)
        assertThat(profile.mode).isEqualTo(EqMode.PARAMETRIC)
        assertThat(profile.parametricBands).isEqualTo(bands)
        assertThat(profile.presetId).isEqualTo("import_1")
        assertThat(profile.autoPreamp).isFalse()
        assertThat(profile.preampDb).isEqualTo(-6.3f)
        // The graphic curve is kept for when the user switches back.
        assertThat(profile.graphicGains).isEqualTo(List(10) { 2f })
    }

    @Test
    fun `toPreset snapshots the curve for the mode and applies back to the same curve`() {
        val graphic = EqProfile(mode = EqMode.GRAPHIC, graphicGains = listOf(1f, 2f, 3f))
        val saved = graphic.toPreset("user_a", "Mine")
        assertThat(saved.id).isEqualTo("user_a")
        assertThat(saved.name).isEqualTo("Mine")
        assertThat(saved.builtIn).isFalse()
        assertThat(saved.parametric).isFalse()
        assertThat(saved.graphicGains).hasSize(10)
        assertThat(saved.preampDb).isNull()
        assertThat(EqProfile().withPreset(saved).graphicGains).isEqualTo(graphic.normalized().graphicGains)

        val bands = listOf(EqBand(EqFilterType.NOTCH, 60f, 0f, 8f))
        val parametric = EqProfile(mode = EqMode.PARAMETRIC, parametricBands = bands).toPreset("user_b", "Hum")
        assertThat(parametric.parametric).isTrue()
        assertThat(parametric.parametricBands).isEqualTo(bands)
    }

    @Test
    fun `withLayout keeps the shape of the curve`() {
        val profile = EqProfile().withPreset(EqPresets.find("vocal")!!)
        val wide = profile.withLayout(GraphicLayout.BANDS_31)
        assertThat(wide.graphicLayout).isEqualTo(GraphicLayout.BANDS_31)
        assertThat(wide.graphicGains).hasSize(31)
        val back = wide.withLayout(GraphicLayout.BANDS_10)
        for (i in 0 until 10) assertThat(back.graphicGains[i]).isWithin(0.3f).of(profile.graphicGains[i])
    }

    @Test
    fun `convertedToParametric copies the non-zero bands`() {
        val profile = EqProfile().withPreset(EqPresets.find("bass_boost")!!).convertedToParametric()
        assertThat(profile.mode).isEqualTo(EqMode.PARAMETRIC)
        assertThat(profile.parametricBands.map { it.freqHz }).containsExactly(31.25f, 62.5f, 125f, 250f).inOrder()
        assertThat(profile.parametricBands.map { it.gainDb }).containsExactly(5f, 5f, 4f, 2f).inOrder()
        assertThat(profile.parametricBands[0].q).isEqualTo(1.414f)
        // Same sound before and after.
        val before = EqResponse.curveDb(EqProfile().withPreset(EqPresets.find("bass_boost")!!).audibleBands(), EqResponse.logFrequencies(50))
        val after = EqResponse.curveDb(profile.audibleBands(), EqResponse.logFrequencies(50))
        assertThat(after).isEqualTo(before)

        val busy = EqProfile(graphicLayout = GraphicLayout.BANDS_31, graphicGains = List(31) { 1f + it }).convertedToParametric()
        assertThat(busy.parametricBands).hasSize(16)
    }
}
