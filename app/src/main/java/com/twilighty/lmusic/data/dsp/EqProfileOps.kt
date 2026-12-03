package com.twilighty.lmusic.data.dsp

import kotlin.math.abs

/** Clamp every value into [EqLimits], pad/trim graphicGains to the layout, cap the band count. */
fun EqProfile.normalized(): EqProfile = copy(
    graphicGains = List(graphicLayout.bandCount) { i ->
        finite(graphicGains.getOrElse(i) { 0f }, 0f).coerceIn(-EqLimits.GRAPHIC_GAIN_DB, EqLimits.GRAPHIC_GAIN_DB)
    },
    parametricBands = parametricBands.take(EqLimits.MAX_PARAMETRIC_BANDS).map { it.normalized() },
    preampDb = finite(preampDb, 0f).coerceIn(EqLimits.MIN_PREAMP_DB, EqLimits.MAX_PREAMP_DB),
    bassBoostDb = finite(bassBoostDb, 0f).coerceIn(0f, EqLimits.MAX_BASS_BOOST_DB),
    stereoWidth = finite(stereoWidth, 1f).coerceIn(0f, 2f),
    balance = finite(balance, 0f).coerceIn(-1f, 1f),
)

/** One parametric band clamped into [EqLimits]. */
internal fun EqBand.normalized(): EqBand = copy(
    freqHz = finite(freqHz, 1000f).coerceIn(EqLimits.MIN_FREQ_HZ, EqLimits.MAX_FREQ_HZ),
    gainDb = finite(gainDb, 0f).coerceIn(-EqLimits.PARAMETRIC_GAIN_DB, EqLimits.PARAMETRIC_GAIN_DB),
    q = finite(q, 1.414f).coerceIn(EqLimits.MIN_Q, EqLimits.MAX_Q),
)

/** Graphic or parametric bands for the mode, WITHOUT the bass shelf. */
fun EqProfile.activeBands(): List<EqBand> = when (mode) {
    EqMode.SIMPLE, EqMode.GRAPHIC -> EqLayouts.bands(graphicLayout, graphicGains)
    EqMode.PARAMETRIC -> parametricBands
}

/** [activeBands] plus the bass-boost low shelf when bassBoostDb > 0. */
fun EqProfile.audibleBands(): List<EqBand> {
    val bands = activeBands()
    if (!(bassBoostDb > 0f)) return bands
    return bands + EqBand(
        type = EqFilterType.LOW_SHELF,
        freqHz = EqLimits.BASS_BOOST_FREQ_HZ,
        gainDb = bassBoostDb.coerceAtMost(EqLimits.MAX_BASS_BOOST_DB),
        q = EqLimits.BASS_BOOST_Q,
    )
}

/** -(peak + headroom) when the curve goes above 0 dB, else 0. */
fun EqProfile.autoPreampDb(sampleRate: Int = EqLimits.DEFAULT_SAMPLE_RATE): Float {
    val bands = audibleBands()
    if (bands.none { it.changesSound() }) return 0f
    val peak = EqResponse.peakDb(bands, sampleRate)
    return if (peak > 0f) -(peak + EqLimits.AUTO_PREAMP_HEADROOM_DB) else 0f
}

/** The preamp that will be used: auto or manual. */
fun EqProfile.effectivePreampDb(sampleRate: Int = EqLimits.DEFAULT_SAMPLE_RATE): Float =
    if (autoPreamp) {
        autoPreampDb(sampleRate)
    } else {
        finite(preampDb, 0f).coerceIn(EqLimits.MIN_PREAMP_DB, EqLimits.MAX_PREAMP_DB)
    }

/** No audible change at all (bands, preamp, width, balance, mono). */
fun EqProfile.isFlat(): Boolean {
    if (mono || stereoWidth != 1f || balance != 0f) return false
    if (audibleBands().any { it.changesSound() }) return false
    // With no audible band the auto preamp is 0, so only a manual preamp can still change the level.
    return autoPreamp || abs(preampDb) < 0.005f
}

fun EqProfile.toDspConfig(active: Boolean = true): DspConfig {
    if (!active) return DspConfig.BYPASS
    return DspConfig(
        active = true,
        preampDb = effectivePreampDb(),
        bands = audibleBands().filter { it.enabled },
        stereoWidth = finite(stereoWidth, 1f).coerceIn(0f, 2f),
        balance = finite(balance, 0f).coerceIn(-1f, 1f),
        mono = mono,
    )
}

/**
 * Graphic preset: sets the gains (resampled to this profile's layout) and keeps SIMPLE/GRAPHIC
 * (PARAMETRIC switches to GRAPHIC). Parametric preset: sets the bands and switches to PARAMETRIC.
 * A preset that carries a preamp turns auto preamp off and uses it.
 */
fun EqProfile.withPreset(preset: EqPreset): EqProfile {
    val shaped = if (preset.parametric) {
        copy(mode = EqMode.PARAMETRIC, parametricBands = preset.parametricBands)
    } else {
        copy(
            mode = if (mode == EqMode.PARAMETRIC) EqMode.GRAPHIC else mode,
            graphicGains = EqLayouts.resample(preset.graphicGains, preset.graphicLayout, graphicLayout),
        )
    }
    val presetPreamp = preset.preampDb
    val withPreamp = if (presetPreamp != null) shaped.copy(autoPreamp = false, preampDb = presetPreamp) else shaped
    return withPreamp.copy(presetId = preset.id).normalized()
}

/** Snapshot of the current curve as a user preset. The preamp, bass boost and stereo settings are not part of it. */
fun EqProfile.toPreset(id: String, name: String): EqPreset {
    val clean = normalized()
    return if (clean.mode == EqMode.PARAMETRIC) {
        EqPreset(id = id, name = name, parametric = true, parametricBands = clean.parametricBands)
    } else {
        EqPreset(id = id, name = name, graphicLayout = clean.graphicLayout, graphicGains = clean.graphicGains)
    }
}

/** Changes the graphic layout, resampling the gains so the curve keeps its shape. */
fun EqProfile.withLayout(layout: GraphicLayout): EqProfile {
    if (layout == graphicLayout) return normalized()
    return copy(
        graphicLayout = layout,
        graphicGains = EqLayouts.resample(graphicGains, graphicLayout, layout),
    ).normalized()
}

/**
 * Copies the graphic bands with non-zero gain into parametricBands and switches to PARAMETRIC.
 * If more than [EqLimits.MAX_PARAMETRIC_BANDS] are non-zero, the strongest ones are kept.
 */
fun EqProfile.convertedToParametric(): EqProfile {
    val moved = EqLayouts.bands(graphicLayout, normalized().graphicGains).filter { it.changesSound() }
    val kept = if (moved.size <= EqLimits.MAX_PARAMETRIC_BANDS) {
        moved
    } else {
        moved.sortedByDescending { abs(it.gainDb) }.take(EqLimits.MAX_PARAMETRIC_BANDS).sortedBy { it.freqHz }
    }
    return copy(mode = EqMode.PARAMETRIC, parametricBands = kept, presetId = null).normalized()
}

/** True when the engine would run a filter for this band (at a rate high enough for its frequency). */
internal fun EqBand.changesSound(): Boolean {
    if (!enabled) return false
    return when (type) {
        EqFilterType.PEAK, EqFilterType.LOW_SHELF, EqFilterType.HIGH_SHELF -> abs(gainDb) >= Biquad.MIN_GAIN_DB
        EqFilterType.LOW_PASS, EqFilterType.HIGH_PASS, EqFilterType.NOTCH -> true
    }
}

private fun finite(value: Float, fallback: Float): Float = if (value.isNaN() || value.isInfinite()) fallback else value
