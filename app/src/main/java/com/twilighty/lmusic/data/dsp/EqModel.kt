package com.twilighty.lmusic.data.dsp

import kotlinx.serialization.Serializable

/*
 * The equalizer's data model. Everything in `data/dsp` is plain Kotlin (no Android imports), so it
 * runs in JVM unit tests and can move to `shared/` for the watch later.
 *
 * One engine serves every mode: a profile always resolves to a list of [EqBand]s plus a preamp
 * ([DspConfig]). The modes are different ways of editing that list.
 */

/** Filter shapes the engine can run (RBJ Audio EQ Cookbook biquads). */
@Serializable
enum class EqFilterType { PEAK, LOW_SHELF, HIGH_SHELF, LOW_PASS, HIGH_PASS, NOTCH }

/** One filter. [gainDb] is ignored by LOW_PASS, HIGH_PASS and NOTCH. */
@Serializable
data class EqBand(
    val type: EqFilterType = EqFilterType.PEAK,
    val freqHz: Float = 1000f,
    val gainDb: Float = 0f,
    val q: Float = 1.414f,
    val enabled: Boolean = true,
)

/**
 * How the profile is edited.
 * - SIMPLE: presets plus Bass / Mid / Treble. These are macro controls over the graphic gains, not
 *   separate state, so switching to GRAPHIC shows the same curve in detail.
 * - GRAPHIC: one slider per fixed band of [GraphicLayout].
 * - PARAMETRIC: free bands with type, frequency, gain and Q.
 */
@Serializable
enum class EqMode { SIMPLE, GRAPHIC, PARAMETRIC }

/** Fixed band layouts for the graphic equalizer (1, 2/3 and 1/3 octave). */
@Serializable
enum class GraphicLayout(val bandCount: Int) { BANDS_10(10), BANDS_15(15), BANDS_31(31) }

/** Which of the three SIMPLE-mode macro controls. */
enum class ToneControl { BASS, MID, TREBLE }

/**
 * Everything that shapes the sound for one output.
 *
 * SIMPLE and GRAPHIC play [graphicGains] on [graphicLayout]; PARAMETRIC plays [parametricBands].
 * Both are kept so switching mode never loses work.
 */
@Serializable
data class EqProfile(
    val mode: EqMode = EqMode.SIMPLE,
    val graphicLayout: GraphicLayout = GraphicLayout.BANDS_10,
    /** One gain in dB per band of [graphicLayout]. Missing entries count as 0. */
    val graphicGains: List<Float> = emptyList(),
    val parametricBands: List<EqBand> = emptyList(),
    /** Id of the preset the curve came from, or null once it has been edited ("Custom"). */
    val presetId: String? = EqLimits.PRESET_FLAT,
    /** When true the preamp is worked out from the curve so boosts cannot clip. */
    val autoPreamp: Boolean = true,
    /** Manual preamp in dB, used when [autoPreamp] is false. */
    val preampDb: Float = 0f,
    /** Extra low shelf, 0..[EqLimits.MAX_BASS_BOOST_DB]. */
    val bassBoostDb: Float = 0f,
    /** 0 = mono, 1 = unchanged, 2 = widest. */
    val stereoWidth: Float = 1f,
    /** -1 = left only, 0 = centre, 1 = right only. */
    val balance: Float = 0f,
    val mono: Boolean = false,
)

/** A named curve: either graphic gains on a layout, or parametric bands. */
@Serializable
data class EqPreset(
    val id: String,
    val name: String,
    val builtIn: Boolean = false,
    val parametric: Boolean = false,
    val graphicLayout: GraphicLayout = GraphicLayout.BANDS_10,
    val graphicGains: List<Float> = emptyList(),
    val parametricBands: List<EqBand> = emptyList(),
    /** Preamp that came with an imported file. Null means "leave the profile's preamp alone". */
    val preampDb: Float? = null,
)

/** The whole persisted equalizer state. */
@Serializable
data class EqualizerState(
    val version: Int = 1,
    val enabled: Boolean = false,
    /** Keep a separate profile per output (speaker, wired, each Bluetooth device). */
    val perOutput: Boolean = false,
    /** The profile used when [perOutput] is off, and the starting point for a new output. */
    val defaultProfile: EqProfile = EqProfile(),
    /** Profiles by [OutputRoute.key], used when [perOutput] is on. */
    val routeProfiles: Map<String, EqProfile> = emptyMap(),
    val userPresets: List<EqPreset> = emptyList(),
)

/** What the audio thread needs. Built from a profile by `EqProfile.toDspConfig()`. */
data class DspConfig(
    /** False passes audio through untouched (master off, or "compare" held). */
    val active: Boolean = false,
    /** Final preamp in dB, auto preamp already worked out. */
    val preampDb: Float = 0f,
    /** Enabled filters to run in order, the bass-boost shelf included. */
    val bands: List<EqBand> = emptyList(),
    val stereoWidth: Float = 1f,
    val balance: Float = 0f,
    val mono: Boolean = false,
) {
    companion object {
        val BYPASS = DspConfig()
    }
}

/** Kinds of audio output a profile can be kept for. */
enum class OutputKind { SPEAKER, WIRED, BLUETOOTH, USB, HDMI, OTHER }

/** The output audio is going to. [key] is stable across reboots; [label] is for display. */
data class OutputRoute(
    val key: String,
    val kind: OutputKind,
    val label: String,
) {
    companion object {
        val SPEAKER = OutputRoute(key = "speaker", kind = OutputKind.SPEAKER, label = "")
    }
}

/** Ranges shared by the engine, the store and the UI. */
object EqLimits {
    const val PRESET_FLAT = "flat"

    const val MIN_FREQ_HZ = 20f
    const val MAX_FREQ_HZ = 20_000f

    /** Graphic and simple modes. */
    const val GRAPHIC_GAIN_DB = 12f
    /** Parametric bands. */
    const val PARAMETRIC_GAIN_DB = 20f
    const val MIN_Q = 0.1f
    const val MAX_Q = 10f
    const val MAX_PARAMETRIC_BANDS = 16

    const val MIN_PREAMP_DB = -20f
    /** Above 0 dB the limiter is what prevents clipping. */
    const val MAX_PREAMP_DB = 6f
    /** Headroom kept under full scale by the auto preamp, as AutoEq does. */
    const val AUTO_PREAMP_HEADROOM_DB = 0.2f

    const val MAX_BASS_BOOST_DB = 12f
    const val BASS_BOOST_FREQ_HZ = 100f
    const val BASS_BOOST_Q = 0.707f

    /** Sample rate used for curves and auto preamp when nothing is playing. */
    const val DEFAULT_SAMPLE_RATE = 48_000
}
