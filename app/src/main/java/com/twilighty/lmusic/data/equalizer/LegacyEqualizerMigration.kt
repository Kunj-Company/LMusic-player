package com.twilighty.lmusic.data.equalizer

import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.twilighty.lmusic.data.dsp.EqLimits
import com.twilighty.lmusic.data.dsp.EqMode
import com.twilighty.lmusic.data.dsp.EqPreset
import com.twilighty.lmusic.data.dsp.EqPresets
import com.twilighty.lmusic.data.dsp.EqProfile
import com.twilighty.lmusic.data.dsp.EqualizerState
import com.twilighty.lmusic.data.dsp.GraphicLayout
import com.twilighty.lmusic.data.dsp.normalized
import com.twilighty.lmusic.data.dsp.withPreset
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import java.util.UUID

/**
 * Turns the old equalizer's keys in the shared "settings" store (the android.media.audiofx
 * wrapper, removed in 2026-12) into an [EqualizerState]. Its curves were ten whole-dB gains on the
 * same ISO centres as [GraphicLayout.BANDS_10]. Virtualizer and loudness settings have no
 * counterpart and are dropped.
 */
object LegacyEqualizerMigration {
    const val KEY_CUSTOM_PRESETS = "custom_presets_json"

    private val ENABLED = booleanPreferencesKey("equalizer_enabled")
    private val PRESET = stringPreferencesKey("equalizer_preset")
    private val CUSTOM_BANDS = stringPreferencesKey("equalizer_custom_bands")
    private val CUSTOM_PRESETS = stringPreferencesKey(KEY_CUSTOM_PRESETS)
    private val BASS_BOOST_ENABLED = booleanPreferencesKey("bass_boost_enabled")
    private val BASS_BOOST_STRENGTH = intPreferencesKey("bass_boost_strength")

    /** Every key the old equalizer wrote, removed after the migration. */
    private val ALL_KEYS: List<Preferences.Key<*>> = listOf(
        ENABLED, PRESET, CUSTOM_BANDS, CUSTOM_PRESETS, BASS_BOOST_ENABLED, BASS_BOOST_STRENGTH,
        intPreferencesKey("virtualizer_strength"),
        booleanPreferencesKey("virtualizer_enabled"),
        booleanPreferencesKey("loudness_enhancer_enabled"),
        intPreferencesKey("loudness_enhancer_strength"),
        booleanPreferencesKey("bass_boost_dismissed"),
        booleanPreferencesKey("virtualizer_dismissed"),
        booleanPreferencesKey("loudness_dismissed"),
        stringPreferencesKey("equalizer_view_mode"),
        booleanPreferencesKey("is_graph_view"),
        stringPreferencesKey("pinned_presets_json"),
    )

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    @Serializable
    private data class OldPreset(val name: String = "", val bandLevels: List<Int> = emptyList())

    fun migrate(
        prefs: Preferences,
        newId: () -> String = ::newUserPresetId,
    ): EqualizerState {
        val userPresets = userPresets(prefs[CUSTOM_PRESETS], newId)
        val presetName = prefs[PRESET] ?: EqLimits.PRESET_FLAT
        val userPreset = userPresets.firstOrNull { it.name == presetName }
        val builtIn = EqPresets.find(presetName)

        var profile = when {
            // "custom" was the old name for an unsaved curve.
            presetName == "custom" -> EqProfile(
                mode = EqMode.GRAPHIC,
                graphicLayout = GraphicLayout.BANDS_10,
                graphicGains = gains(decodeInts(prefs[CUSTOM_BANDS])),
                presetId = null,
            )
            userPreset != null -> EqProfile().withPreset(userPreset)
            builtIn != null -> EqProfile().withPreset(builtIn)
            else -> EqProfile()
        }
        if (prefs[BASS_BOOST_ENABLED] == true) {
            // The old strength was 0..1000.
            val strength = (prefs[BASS_BOOST_STRENGTH] ?: 0).coerceIn(0, 1000)
            profile = profile.copy(bassBoostDb = strength / 1000f * EqLimits.MAX_BASS_BOOST_DB)
        }
        return EqualizerState(
            enabled = prefs[ENABLED] ?: false,
            defaultProfile = profile.normalized(),
            userPresets = userPresets,
        )
    }

    /** The old saved presets (`custom_presets_json`) as user presets with new ids. */
    fun userPresets(customPresetsJson: String?, newId: () -> String = ::newUserPresetId): List<EqPreset> {
        if (customPresetsJson.isNullOrBlank()) return emptyList()
        val old = runCatching {
            json.decodeFromString(ListSerializer(OldPreset.serializer()), customPresetsJson)
        }.getOrNull().orEmpty()
        return old
            .filter { it.name.isNotBlank() }
            .distinctBy { it.name.lowercase() }
            .map { preset ->
                EqPreset(
                    id = newId(),
                    name = preset.name,
                    graphicLayout = GraphicLayout.BANDS_10,
                    graphicGains = gains(preset.bandLevels),
                )
            }
    }

    fun clear(prefs: MutablePreferences) {
        ALL_KEYS.forEach { key ->
            @Suppress("UNCHECKED_CAST")
            prefs.remove(key as Preferences.Key<Any>)
        }
    }

    fun newUserPresetId(): String = "user_" + UUID.randomUUID()

    private fun decodeInts(raw: String?): List<Int> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching { json.decodeFromString(ListSerializer(Int.serializer()), raw) }.getOrNull().orEmpty()
    }

    /** Old levels were whole dB up to ±15; the graphic equalizer goes to ±12. */
    private fun gains(levels: List<Int>): List<Float> = List(GraphicLayout.BANDS_10.bandCount) { index ->
        (levels.getOrNull(index) ?: 0).toFloat().coerceIn(-EqLimits.GRAPHIC_GAIN_DB, EqLimits.GRAPHIC_GAIN_DB)
    }
}
