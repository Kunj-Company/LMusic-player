package com.twilighty.lmusic.data.equalizer

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.preferencesOf
import androidx.datastore.preferences.core.stringPreferencesKey
import com.google.common.truth.Truth.assertThat
import com.twilighty.lmusic.data.dsp.EqBand
import com.twilighty.lmusic.data.dsp.EqFilterType
import com.twilighty.lmusic.data.dsp.EqLimits
import com.twilighty.lmusic.data.dsp.EqMode
import com.twilighty.lmusic.data.dsp.EqPreset
import com.twilighty.lmusic.data.dsp.EqPresets
import com.twilighty.lmusic.data.dsp.EqProfile
import com.twilighty.lmusic.data.dsp.EqualizerState
import com.twilighty.lmusic.data.dsp.GraphicLayout
import com.twilighty.lmusic.data.dsp.withPreset
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test
import java.nio.file.Files
import java.nio.file.Path

class EqualizerStoreTest {

    private val enabledKey = booleanPreferencesKey("equalizer_enabled")
    private val presetKey = stringPreferencesKey("equalizer_preset")
    private val customBandsKey = stringPreferencesKey("equalizer_custom_bands")
    private val customPresetsKey = stringPreferencesKey("custom_presets_json")
    private val bassEnabledKey = booleanPreferencesKey("bass_boost_enabled")
    private val bassStrengthKey = intPreferencesKey("bass_boost_strength")

    private fun TestScope.dataStore(dir: Path, name: String): DataStore<Preferences> =
        PreferenceDataStoreFactory.create(
            scope = backgroundScope,
            produceFile = { dir.resolve("$name.preferences_pb").toFile() }
        )

    private fun withTempDir(block: suspend TestScope.(Path) -> Unit) = runTest {
        val dir = Files.createTempDirectory("equalizer-store-test")
        try {
            block(dir)
        } finally {
            dir.toFile().deleteRecursively()
        }
    }

    @Test
    fun `state survives a round trip`() = withTempDir { dir ->
        val store = EqualizerStore(dataStore(dir, "eq"), legacySettings = null, enabledHint = null)
        val state = EqualizerState(
            enabled = true,
            perOutput = true,
            defaultProfile = EqProfile(
                mode = EqMode.PARAMETRIC,
                graphicLayout = GraphicLayout.BANDS_15,
                graphicGains = List(15) { it - 7f },
                parametricBands = listOf(EqBand(EqFilterType.HIGH_SHELF, 8000f, -3.5f, 0.7f)),
                presetId = null,
                autoPreamp = false,
                preampDb = -4f,
                bassBoostDb = 2f,
                stereoWidth = 1.3f,
                balance = -0.2f,
                mono = true,
            ),
            routeProfiles = mapOf("bt:Buds" to EqProfile().withPreset(EqPresets.find("rock")!!)),
            userPresets = listOf(EqPreset(id = "user_1", name = "Car", graphicGains = List(10) { 1f })),
        )

        store.save(state)

        assertThat(store.load()).isEqualTo(state)
        assertThat(EqualizerStore.decode(EqualizerStore.encode(state))).isEqualTo(state)
    }

    @Test
    fun `decode rejects what is not a state`() {
        assertThat(EqualizerStore.decode(null)).isNull()
        assertThat(EqualizerStore.decode("")).isNull()
        assertThat(EqualizerStore.decode("[1, 2]")).isNull()
        assertThat(EqualizerStore.decode("not json")).isNull()
    }

    @Test
    fun `first load takes over the old settings once`() = withTempDir { dir ->
        val legacy = dataStore(dir, "settings")
        legacy.edit {
            it[enabledKey] = true
            it[presetKey] = "rock"
            it[stringPreferencesKey("unrelated")] = "kept"
        }
        val store = EqualizerStore(dataStore(dir, "eq"), legacySettings = legacy, enabledHint = null)

        val first = store.load()

        assertThat(first.enabled).isTrue()
        assertThat(first.defaultProfile.presetId).isEqualTo("rock")
        // The old keys are gone, everything else in the settings store is untouched.
        val remaining = legacy.data.first()
        assertThat(remaining[enabledKey]).isNull()
        assertThat(remaining[presetKey]).isNull()
        assertThat(remaining[stringPreferencesKey("unrelated")]).isEqualTo("kept")

        // Old keys that show up later (a restored old backup) do not migrate again.
        legacy.edit {
            it[enabledKey] = false
            it[presetKey] = "pop"
        }
        assertThat(store.load()).isEqualTo(first)
    }

    @Test
    fun `nothing to migrate gives the defaults and still marks the store as filled`() = withTempDir { dir ->
        val legacy = dataStore(dir, "settings")
        val store = EqualizerStore(dataStore(dir, "eq"), legacySettings = legacy, enabledHint = null)

        assertThat(store.load().enabled).isFalse()

        legacy.edit { it[enabledKey] = true }
        assertThat(store.load().enabled).isFalse()
    }

    @Test
    fun `migrates a built-in preset by name`() {
        val state = LegacyEqualizerMigration.migrate(preferencesOf(enabledKey to true, presetKey to "hip_hop"))

        assertThat(state.enabled).isTrue()
        assertThat(state.perOutput).isFalse()
        assertThat(state.defaultProfile).isEqualTo(EqProfile().withPreset(EqPresets.find("hip_hop")!!))
        assertThat(state.userPresets).isEmpty()
    }

    @Test
    fun `migrates the unsaved custom curve as graphic gains clamped to 12 dB`() {
        val state = LegacyEqualizerMigration.migrate(
            preferencesOf(
                presetKey to "custom",
                customBandsKey to "[15,-15,3,0,0,0,0,0,-2,1]",
            )
        )

        val profile = state.defaultProfile
        assertThat(state.enabled).isFalse()
        assertThat(profile.mode).isEqualTo(EqMode.GRAPHIC)
        assertThat(profile.graphicLayout).isEqualTo(GraphicLayout.BANDS_10)
        assertThat(profile.presetId).isNull()
        assertThat(profile.graphicGains)
            .containsExactly(12f, -12f, 3f, 0f, 0f, 0f, 0f, 0f, -2f, 1f).inOrder()
    }

    @Test
    fun `migrates saved presets and the one in use`() {
        var next = 0
        val state = LegacyEqualizerMigration.migrate(
            preferencesOf(
                presetKey to "Car",
                customPresetsKey to """
                    [{"name":"Car","displayName":"Car","bandLevels":[6,4,2,0,0,0,0,0,0,0],"isCustom":true},
                     {"name":"Short","displayName":"Short","bandLevels":[1,2],"isCustom":true}]
                """.trimIndent(),
            ),
            newId = { "user_test_${next++}" },
        )

        assertThat(state.userPresets.map { it.id }).containsExactly("user_test_0", "user_test_1").inOrder()
        assertThat(state.userPresets.map { it.name }).containsExactly("Car", "Short").inOrder()
        val car = state.userPresets[0]
        assertThat(car.builtIn).isFalse()
        assertThat(car.parametric).isFalse()
        assertThat(car.graphicLayout).isEqualTo(GraphicLayout.BANDS_10)
        assertThat(car.graphicGains).containsExactly(6f, 4f, 2f, 0f, 0f, 0f, 0f, 0f, 0f, 0f).inOrder()
        assertThat(state.userPresets[1].graphicGains).containsExactly(1f, 2f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f).inOrder()

        assertThat(state.defaultProfile.presetId).isEqualTo("user_test_0")
        assertThat(state.defaultProfile.graphicGains.take(3)).containsExactly(6f, 4f, 2f).inOrder()
    }

    @Test
    fun `migrates bass boost strength to decibels`() {
        val on = LegacyEqualizerMigration.migrate(preferencesOf(bassEnabledKey to true, bassStrengthKey to 500))
        val off = LegacyEqualizerMigration.migrate(preferencesOf(bassEnabledKey to false, bassStrengthKey to 500))
        val over = LegacyEqualizerMigration.migrate(preferencesOf(bassEnabledKey to true, bassStrengthKey to 5000))

        assertThat(on.defaultProfile.bassBoostDb).isWithin(1e-4f).of(6f)
        assertThat(off.defaultProfile.bassBoostDb).isEqualTo(0f)
        assertThat(over.defaultProfile.bassBoostDb).isEqualTo(EqLimits.MAX_BASS_BOOST_DB)
    }

    @Test
    fun `unknown preset names and broken json fall back to flat`() {
        val state = LegacyEqualizerMigration.migrate(
            preferencesOf(
                presetKey to "gone",
                customBandsKey to "oops",
                customPresetsKey to "{broken",
            )
        )

        assertThat(state.defaultProfile.presetId).isEqualTo(EqLimits.PRESET_FLAT)
        assertThat(state.defaultProfile.graphicGains.all { it == 0f }).isTrue()
        assertThat(state.userPresets).isEmpty()
    }
}
