package com.twilighty.lmusic.data.equalizer

import com.google.common.truth.Truth.assertThat
import com.twilighty.lmusic.data.dsp.DspConfig
import com.twilighty.lmusic.data.dsp.EqLimits
import com.twilighty.lmusic.data.dsp.EqPreset
import com.twilighty.lmusic.data.dsp.EqPresets
import com.twilighty.lmusic.data.dsp.EqProfile
import com.twilighty.lmusic.data.dsp.EqualizerState
import com.twilighty.lmusic.data.dsp.OutputKind
import com.twilighty.lmusic.data.dsp.OutputRoute
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test

@OptIn(ExperimentalCoroutinesApi::class)
class EqualizerControllerTest {

    private class FakeStore(var stored: EqualizerState = EqualizerState()) : EqualizerStateStore {
        var saveCount = 0
        override suspend fun load(): EqualizerState = stored
        override suspend fun save(state: EqualizerState) {
            stored = state
            saveCount++
        }
    }

    private val buds = OutputRoute(key = "bt:Buds", kind = OutputKind.BLUETOOTH, label = "Buds")
    private val routes = MutableStateFlow(OutputRoute.SPEAKER)
    private val casting = MutableStateFlow(false)

    /** Runs the controller's coroutines eagerly; its endless collectors die with the test. */
    private fun TestScope.controller(store: FakeStore = FakeStore()) = EqualizerController(
        store = store,
        routes = routes,
        casting = casting,
        scope = CoroutineScope(backgroundScope.coroutineContext + UnconfinedTestDispatcher(testScheduler)),
    )

    /** Sets the first graphic band, leaving the rest at 0. */
    private fun firstBand(db: Float): (EqProfile) -> EqProfile = { profile ->
        profile.copy(graphicGains = List(profile.graphicLayout.bandCount) { i -> if (i == 0) db else 0f })
    }

    private fun EqProfile.firstBand(): Float = graphicGains.first()

    @Test
    fun `loads the saved state`() = runTest {
        val saved = EqualizerState(enabled = true, defaultProfile = firstBand(4f)(EqProfile()))

        val controller = controller(FakeStore(saved))

        assertThat(controller.loaded.value).isTrue()
        assertThat(controller.state.value.enabled).isTrue()
        assertThat(controller.profile.value.firstBand()).isEqualTo(4f)
        assertThat(controller.canUndo.value).isFalse()
        assertThat(controller.canRedo.value).isFalse()
    }

    @Test
    fun `live edits apply at once and are saved after the debounce`() = runTest {
        val store = FakeStore()
        val controller = controller(store)

        controller.updateProfile(firstBand(3f))

        assertThat(controller.profile.value.firstBand()).isEqualTo(3f)
        assertThat(store.saveCount).isEqualTo(0)

        advanceTimeBy(400)
        runCurrent()
        assertThat(store.saveCount).isEqualTo(1)
        assertThat(store.stored.defaultProfile.firstBand()).isEqualTo(3f)
    }

    @Test
    fun `commit saves straight away`() = runTest {
        val store = FakeStore()
        val controller = controller(store)

        controller.updateProfile(firstBand(3f))
        controller.commitEdit()

        assertThat(store.saveCount).isEqualTo(1)
        assertThat(store.stored.defaultProfile.firstBand()).isEqualTo(3f)
        advanceTimeBy(400)
        runCurrent()
        assertThat(store.saveCount).isEqualTo(1)
    }

    @Test
    fun `a gesture is one undo step`() = runTest {
        val controller = controller()

        controller.updateProfile(firstBand(1f))
        controller.updateProfile(firstBand(2f))
        controller.updateProfile(firstBand(3f))
        controller.commitEdit()
        controller.editProfile(firstBand(6f))
        assertThat(controller.canUndo.value).isTrue()

        controller.undo()
        assertThat(controller.profile.value.firstBand()).isEqualTo(3f)
        assertThat(controller.canRedo.value).isTrue()

        controller.undo()
        assertThat(controller.profile.value.firstBand()).isEqualTo(0f)
        assertThat(controller.canUndo.value).isFalse()

        controller.redo()
        controller.redo()
        assertThat(controller.profile.value.firstBand()).isEqualTo(6f)
        assertThat(controller.canRedo.value).isFalse()
    }

    @Test
    fun `a new edit drops the redo steps`() = runTest {
        val controller = controller()
        controller.editProfile(firstBand(2f))
        controller.undo()
        assertThat(controller.canRedo.value).isTrue()

        controller.editProfile(firstBand(5f))

        assertThat(controller.canRedo.value).isFalse()
        controller.redo()
        assertThat(controller.profile.value.firstBand()).isEqualTo(5f)
    }

    @Test
    fun `commit without a change adds no undo step`() = runTest {
        val controller = controller()

        controller.commitEdit()
        controller.updateProfile { it }
        controller.commitEdit()

        assertThat(controller.canUndo.value).isFalse()
    }

    @Test
    fun `edits are normalized`() = runTest {
        val controller = controller()

        controller.editProfile { it.copy(graphicGains = listOf(40f), bassBoostDb = 99f) }

        val profile = controller.profile.value
        assertThat(profile.graphicGains).hasSize(profile.graphicLayout.bandCount)
        assertThat(profile.firstBand()).isEqualTo(EqLimits.GRAPHIC_GAIN_DB)
        assertThat(profile.bassBoostDb).isEqualTo(EqLimits.MAX_BASS_BOOST_DB)
    }

    @Test
    fun `editing the curve by hand clears the preset`() = runTest {
        val controller = controller()
        val rock = EqPresets.find("rock")!!

        controller.applyPreset(rock)
        assertThat(controller.profile.value.presetId).isEqualTo("rock")

        controller.editProfile { it.copy(bassBoostDb = 3f) }
        assertThat(controller.profile.value.presetId).isEqualTo("rock")

        controller.editProfile(firstBand(-2f))
        assertThat(controller.profile.value.presetId).isNull()

        controller.undo()
        assertThat(controller.profile.value.presetId).isEqualTo("rock")
    }

    @Test
    fun `reset goes back to flat in one undo step`() = runTest {
        val controller = controller()
        controller.editProfile { firstBand(5f)(it).copy(bassBoostDb = 4f, mono = true) }

        controller.resetProfile()

        val profile = controller.profile.value
        assertThat(profile.graphicGains.all { it == 0f }).isTrue()
        assertThat(profile.bassBoostDb).isEqualTo(0f)
        assertThat(profile.mono).isFalse()
        assertThat(profile.presetId).isEqualTo(EqLimits.PRESET_FLAT)

        controller.undo()
        assertThat(controller.profile.value.firstBand()).isEqualTo(5f)
    }

    @Test
    fun `without per-output every route uses the default profile`() = runTest {
        val controller = controller()
        controller.editProfile(firstBand(3f))

        routes.value = buds

        assertThat(controller.route.value).isEqualTo(buds)
        assertThat(controller.profile.value.firstBand()).isEqualTo(3f)
        assertThat(controller.state.value.routeProfiles).isEmpty()
    }

    @Test
    fun `a route starts from the default profile and copies it on the first edit`() = runTest {
        val controller = controller()
        controller.editProfile(firstBand(3f))
        controller.setPerOutput(true)
        routes.value = buds

        assertThat(controller.profile.value.firstBand()).isEqualTo(3f)
        assertThat(controller.state.value.routeProfiles).isEmpty()

        controller.editProfile(firstBand(-4f))

        assertThat(controller.state.value.routeProfiles.keys).containsExactly("bt:Buds")
        assertThat(controller.state.value.routeProfiles["bt:Buds"]!!.firstBand()).isEqualTo(-4f)
        assertThat(controller.state.value.defaultProfile.firstBand()).isEqualTo(3f)

        routes.value = OutputRoute.SPEAKER
        assertThat(controller.profile.value.firstBand()).isEqualTo(3f)

        routes.value = buds
        assertThat(controller.profile.value.firstBand()).isEqualTo(-4f)
    }

    @Test
    fun `changing route or per-output clears the undo history`() = runTest {
        val controller = controller()
        controller.editProfile(firstBand(3f))
        assertThat(controller.canUndo.value).isTrue()

        controller.setPerOutput(true)
        assertThat(controller.canUndo.value).isFalse()

        controller.editProfile(firstBand(5f))
        controller.undo()
        assertThat(controller.canRedo.value).isTrue()

        routes.value = buds
        assertThat(controller.canUndo.value).isFalse()
        assertThat(controller.canRedo.value).isFalse()
    }

    @Test
    fun `saving a preset names the current curve`() = runTest {
        val store = FakeStore()
        val controller = controller(store)
        controller.editProfile(firstBand(4f))

        val preset = controller.saveUserPreset("  Car  ")

        assertThat(preset.id).startsWith("user_")
        assertThat(preset.name).isEqualTo("Car")
        assertThat(preset.builtIn).isFalse()
        assertThat(preset.graphicGains.first()).isEqualTo(4f)
        assertThat(controller.state.value.userPresets).containsExactly(preset)
        assertThat(controller.profile.value.presetId).isEqualTo(preset.id)
        assertThat(store.stored.userPresets).containsExactly(preset)
    }

    @Test
    fun `saving under an existing name replaces that preset and keeps its id`() = runTest {
        val controller = controller()
        controller.editProfile(firstBand(4f))
        val first = controller.saveUserPreset("Car")
        controller.editProfile(firstBand(-6f))

        val second = controller.saveUserPreset("car")

        assertThat(second.id).isEqualTo(first.id)
        assertThat(controller.state.value.userPresets).hasSize(1)
        assertThat(controller.state.value.userPresets.single().graphicGains.first()).isEqualTo(-6f)
        assertThat(controller.profile.value.presetId).isEqualTo(first.id)
    }

    @Test
    fun `rename and delete user presets`() = runTest {
        val controller = controller()
        controller.editProfile(firstBand(4f))
        val preset = controller.saveUserPreset("Car")

        controller.renameUserPreset(preset.id, "Kitchen")
        assertThat(controller.state.value.userPresets.single().name).isEqualTo("Kitchen")
        assertThat(controller.state.value.userPresets.single().id).isEqualTo(preset.id)

        controller.deleteUserPreset(preset.id)
        assertThat(controller.state.value.userPresets).isEmpty()
        // The curve stays; it is just no longer that preset.
        assertThat(controller.profile.value.presetId).isNull()
        assertThat(controller.profile.value.firstBand()).isEqualTo(4f)
    }

    @Test
    fun `an added preset with a taken id gets a new one`() = runTest {
        val controller = controller()
        val imported = EqPreset(id = "user_import", name = "Import", graphicGains = List(10) { 1f })

        controller.addUserPreset(imported)
        controller.addUserPreset(imported.copy(name = "Again"))
        controller.addUserPreset(imported.copy(id = "rock", name = "Not rock"))

        val presets = controller.state.value.userPresets
        assertThat(presets.map { it.name }).containsExactly("Import", "Again", "Not rock").inOrder()
        assertThat(presets[0].id).isEqualTo("user_import")
        assertThat(presets.map { it.id }.toSet()).hasSize(3)
        assertThat(presets.map { it.id }).doesNotContain("rock")
    }

    @Test
    fun `dsp config is bypass unless the equalizer can be heard`() = runTest {
        val controller = controller()
        val received = mutableListOf<DspConfig>()
        controller.addDspListener { received.add(it) }
        assertThat(received).containsExactly(DspConfig.BYPASS)

        controller.editProfile(firstBand(6f))
        assertThat(controller.dspConfig.value).isEqualTo(DspConfig.BYPASS)

        controller.setEnabled(true)
        assertThat(controller.dspConfig.value.active).isTrue()
        assertThat(controller.dspConfig.value.bands).isNotEmpty()
        assertThat(received.last()).isEqualTo(controller.dspConfig.value)

        controller.setCompareBypass(true)
        assertThat(controller.dspConfig.value).isEqualTo(DspConfig.BYPASS)
        controller.setCompareBypass(false)
        assertThat(controller.dspConfig.value.active).isTrue()

        casting.value = true
        assertThat(controller.unavailable.value).isTrue()
        assertThat(controller.dspConfig.value).isEqualTo(DspConfig.BYPASS)
        assertThat(received.last()).isEqualTo(DspConfig.BYPASS)
    }

    @Test
    fun `removed listeners hear nothing more`() = runTest {
        val controller = controller()
        val received = mutableListOf<DspConfig>()
        val listener: (DspConfig) -> Unit = { received.add(it) }
        controller.addDspListener(listener)
        controller.removeDspListener(listener)

        controller.setEnabled(true)

        assertThat(received).containsExactly(DspConfig.BYPASS)
    }

    @Test
    fun `reports the stream sample rate`() = runTest {
        val controller = controller()
        assertThat(controller.sampleRate.value).isEqualTo(EqLimits.DEFAULT_SAMPLE_RATE)

        controller.reportSampleRate(96_000)

        assertThat(controller.sampleRate.value).isEqualTo(96_000)
    }

    @Test
    fun `replacing the state applies and saves it`() = runTest {
        val store = FakeStore()
        val controller = controller(store)
        controller.editProfile(firstBand(2f))
        val restored = EqualizerState(enabled = true, defaultProfile = firstBand(-3f)(EqProfile()))

        controller.replaceState(restored)

        assertThat(controller.state.value.enabled).isTrue()
        assertThat(controller.profile.value.firstBand()).isEqualTo(-3f)
        assertThat(controller.canUndo.value).isFalse()
        assertThat(store.stored.defaultProfile.firstBand()).isEqualTo(-3f)
    }
}
