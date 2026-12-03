package com.twilighty.lmusic.data.dsp

import java.util.Locale
import kotlin.math.abs
import kotlin.math.pow

/** What a pasted or opened EqualizerAPO / AutoEq text turned out to be. */
sealed interface ApoImport {
    data class Parametric(val preampDb: Float?, val bands: List<EqBand>, val skippedLines: Int) : ApoImport

    /** (Hz, dB) points, sorted by frequency. */
    data class Graphic(val points: List<Pair<Float, Float>>) : ApoImport

    data class Failed(val reason: String) : ApoImport
}

/** EqualizerAPO / AutoEq text formats. */
object ApoEq {
    // Q used when a filter line gives neither "Q" nor "BW Oct".
    private const val DEFAULT_PEAK_Q = 1.414f
    private const val DEFAULT_SHELF_Q = 0.707f
    private const val DEFAULT_PASS_Q = 0.707f
    private const val DEFAULT_NOTCH_Q = 4f

    private const val FIT_PASSES = 8

    private val whitespace = Regex("\\s+")
    private val filterKey = Regex("filter\\s*\\d*")

    fun parse(text: String): ApoImport {
        var preamp = 0f
        var hasPreamp = false
        val bands = ArrayList<EqBand>()
        var skipped = 0
        val points = ArrayList<Pair<Float, Float>>()

        for (raw in text.removePrefix("﻿").lineSequence()) {
            val line = raw.substringBefore('#').trim()
            val colon = line.indexOf(':')
            if (colon <= 0) continue
            val key = line.substring(0, colon).trim().lowercase(Locale.ROOT)
            val value = line.substring(colon + 1).trim().lowercase(Locale.ROOT)
            when {
                key == "preamp" -> {
                    val db = number(value.split(whitespace).firstOrNull())
                    if (db != null) {
                        preamp += db
                        hasPreamp = true
                    }
                }
                key == "graphiceq" -> points += graphicPoints(value)
                filterKey.matches(key) -> {
                    val band = filter(value)
                    if (band == null || bands.size >= EqLimits.MAX_PARAMETRIC_BANDS) skipped++ else bands += band
                }
            }
        }

        if (bands.isNotEmpty()) {
            val preampDb = if (hasPreamp) preamp.coerceIn(EqLimits.MIN_PREAMP_DB, EqLimits.MAX_PREAMP_DB) else null
            return ApoImport.Parametric(preampDb, bands, skipped)
        }
        if (points.isNotEmpty()) return ApoImport.Graphic(points.sortedBy { it.first })
        return ApoImport.Failed(
            if (skipped > 0) {
                "None of the $skipped filter lines use a filter type LMusic supports."
            } else {
                "No equalizer settings found. Expected \"Filter: ON PK Fc … Hz Gain … dB Q …\" lines or a \"GraphicEQ:\" line."
            },
        )
    }

    /** Turn an import into a preset. Graphic imports are fitted onto the 31-band layout with the preamp left to auto. */
    fun toPreset(import: ApoImport, id: String, name: String): EqPreset? = when (import) {
        is ApoImport.Failed -> null
        is ApoImport.Parametric -> if (import.bands.isEmpty()) {
            null
        } else {
            EqPreset(
                id = id,
                name = name,
                parametric = true,
                parametricBands = import.bands.take(EqLimits.MAX_PARAMETRIC_BANDS).map { it.normalized() },
                preampDb = import.preampDb,
            )
        }
        is ApoImport.Graphic -> if (import.points.isEmpty()) {
            null
        } else {
            EqPreset(
                id = id,
                name = name,
                graphicLayout = GraphicLayout.BANDS_31,
                graphicGains = fitGraphic(import.points),
            )
        }
    }

    /** "Preamp: … dB" + one "Filter n: ON PK Fc … Hz Gain … dB Q …" line per band that changes the sound. */
    fun export(profile: EqProfile): String {
        val clean = profile.normalized()
        val out = StringBuilder()
        val preamp = clean.effectivePreampDb().let { if (abs(it) < 0.05f) 0f else it }
        out.append(String.format(Locale.ROOT, "Preamp: %.1f dB", preamp)).append('\n')
        var n = 1
        for (band in clean.audibleBands()) {
            // A disabled band is kept as OFF so a round trip does not lose it; an enabled band that does nothing is dropped.
            if (band.enabled && !band.changesSound()) continue
            val state = if (band.enabled) "ON" else "OFF"
            val fc = frequencyText(band.freqHz)
            val line = when (band.type) {
                EqFilterType.PEAK -> gainLine(n, state, "PK", fc, band)
                EqFilterType.LOW_SHELF -> gainLine(n, state, "LSC", fc, band)
                EqFilterType.HIGH_SHELF -> gainLine(n, state, "HSC", fc, band)
                // EqualizerAPO only reads a Q on the "Q" variants of the pass filters.
                EqFilterType.LOW_PASS -> qLine(n, state, "LPQ", fc, band)
                EqFilterType.HIGH_PASS -> qLine(n, state, "HPQ", fc, band)
                EqFilterType.NOTCH -> qLine(n, state, "NO", fc, band)
            }
            out.append(line).append('\n')
            n++
        }
        return out.toString()
    }

    private fun gainLine(n: Int, state: String, type: String, fc: String, band: EqBand): String =
        String.format(Locale.ROOT, "Filter %d: %s %s Fc %s Hz Gain %.2f dB Q %.3f", n, state, type, fc, band.gainDb, band.q)

    private fun qLine(n: Int, state: String, type: String, fc: String, band: EqBand): String =
        String.format(Locale.ROOT, "Filter %d: %s %s Fc %s Hz Q %.3f", n, state, type, fc, band.q)

    private fun frequencyText(freqHz: Float): String {
        val rounded = Math.round(freqHz)
        return if (abs(freqHz - rounded) < 0.005f) rounded.toString() else String.format(Locale.ROOT, "%.2f", freqHz)
    }

    /** One filter from the text after "Filter n:" (already lower case), or null when it cannot be used. */
    private fun filter(value: String): EqBand? {
        val tokens = value.split(whitespace).filter { it.isNotEmpty() }
        if (tokens.size < 2) return null
        val enabled = when (tokens[0]) {
            "on" -> true
            "off" -> false
            else -> return null
        }
        val type = when (tokens[1]) {
            "pk", "peq", "modal" -> EqFilterType.PEAK
            "ls", "lsc" -> EqFilterType.LOW_SHELF
            "hs", "hsc" -> EqFilterType.HIGH_SHELF
            "lp", "lpq" -> EqFilterType.LOW_PASS
            "hp", "hpq" -> EqFilterType.HIGH_PASS
            "no" -> EqFilterType.NOTCH
            else -> return null
        }
        var fc: Float? = null
        var gain = 0f
        var q: Float? = null
        var bandwidthOct: Float? = null
        var i = 2
        while (i < tokens.size) {
            when (tokens[i]) {
                "fc" -> fc = number(tokens.getOrNull(i + 1))
                "gain" -> gain = number(tokens.getOrNull(i + 1)) ?: 0f
                "q" -> q = number(tokens.getOrNull(i + 1))
                "bw" -> if (tokens.getOrNull(i + 1) == "oct") bandwidthOct = number(tokens.getOrNull(i + 2))
            }
            i++
        }
        val freq = fc ?: return null
        if (!(freq > 0f)) return null
        val bw = bandwidthOct
        val resolvedQ = when {
            q != null && q > 0f -> q
            bw != null && bw > 0f -> (2.0.pow(bw / 2.0) / (2.0.pow(bw.toDouble()) - 1.0)).toFloat()
            else -> when (type) {
                EqFilterType.PEAK -> DEFAULT_PEAK_Q
                EqFilterType.LOW_SHELF, EqFilterType.HIGH_SHELF -> DEFAULT_SHELF_Q
                EqFilterType.LOW_PASS, EqFilterType.HIGH_PASS -> DEFAULT_PASS_Q
                EqFilterType.NOTCH -> DEFAULT_NOTCH_Q
            }
        }
        return EqBand(type = type, freqHz = freq, gainDb = gain, q = resolvedQ, enabled = enabled).normalized()
    }

    private fun graphicPoints(value: String): List<Pair<Float, Float>> =
        value.split(';').mapNotNull { pair ->
            val parts = pair.trim().split(whitespace)
            if (parts.size < 2) return@mapNotNull null
            val freq = number(parts[0]) ?: return@mapNotNull null
            val gain = number(parts[1]) ?: return@mapNotNull null
            if (freq > 0f) freq to gain else null
        }

    /** A number that may use ',' as the decimal separator or have its unit stuck to it ("105Hz"). */
    private fun number(token: String?): Float? {
        if (token == null) return null
        val text = token.replace(',', '.').removeSuffix("hz").removeSuffix("db")
        if (text.isEmpty() || !(text[0].isDigit() || text[0] == '-' || text[0] == '+' || text[0] == '.')) return null
        val parsed = text.toFloatOrNull() ?: return null
        return if (parsed.isNaN() || parsed.isInfinite()) null else parsed
    }

    /**
     * 31-band gains whose real response follows the drawn curve. Neighbouring bands overlap, so
     * setting each slider to the curve's value overshoots; a few correction passes against the true
     * cascade response fix that.
     */
    private fun fitGraphic(points: List<Pair<Float, Float>>): List<Float> {
        val sorted = points.sortedBy { it.first }
        val xs = FloatArray(sorted.size) { sorted[it].first }
        val ys = FloatArray(sorted.size) { sorted[it].second }
        val layout = GraphicLayout.BANDS_31
        val freqs = EqLayouts.frequencies(layout)
        val target = FloatArray(freqs.size) { EqLayouts.interpolateLog(xs, ys, freqs[it]) }

        // Only the shape matters (auto preamp sets the level), so a curve that does not fit the
        // slider range is centred in it rather than cut off at one end.
        val limit = EqLimits.GRAPHIC_GAIN_DB
        val highest = target.max()
        val lowest = target.min()
        if (highest > limit || lowest < -limit) {
            val shift = (highest + lowest) / 2f
            for (i in target.indices) target[i] -= shift
        }

        val gains = FloatArray(freqs.size) { target[it].coerceIn(-limit, limit) }
        repeat(FIT_PASSES) {
            val actual = EqResponse.curveDb(EqLayouts.bands(layout, gains.toList()), freqs)
            for (i in gains.indices) {
                gains[i] = (gains[i] + (target[i] - actual[i])).coerceIn(-limit, limit)
            }
        }
        return gains.toList()
    }
}
