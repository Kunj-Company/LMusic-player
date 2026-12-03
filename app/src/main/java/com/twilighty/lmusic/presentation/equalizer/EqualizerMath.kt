package com.twilighty.lmusic.presentation.equalizer

import com.twilighty.lmusic.data.dsp.EqLimits
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sqrt

/*
 * Plain Kotlin helpers for the equalizer screen: graph coordinates, slider scales, snapping and
 * number formatting. No Android or Compose imports, so they run in JVM unit tests.
 */

/** The response curve the graph draws: [gainsDb] at [frequencies], preamp not included. */
class EqCurve(val frequencies: FloatArray, val gainsDb: FloatArray) {

    /** Gain at the curve point closest to [freqHz], or 0 for an empty curve. */
    fun valueAt(freqHz: Float): Float {
        var best = -1
        var bestDistance = Float.MAX_VALUE
        for (i in frequencies.indices) {
            val distance = abs(ln(frequencies[i] / freqHz))
            if (distance < bestDistance) {
                bestDistance = distance
                best = i
            }
        }
        return gainsDb.getOrElse(best) { 0f }
    }

    companion object {
        val EMPTY = EqCurve(FloatArray(0), FloatArray(0))
    }
}

/** dB shown above and below the centre line: normally ±12, ±20 when something reaches further. */
object EqGraphRange {
    const val NORMAL_DB = 12f
    const val EXPANDED_DB = 20f

    fun forValues(curveDb: FloatArray, handleGainsDb: List<Float>): Float {
        val limit = NORMAL_DB + 0.05f
        val needsMore = curveDb.any { abs(it) > limit } || handleGainsDb.any { abs(it) > limit }
        return if (needsMore) EXPANDED_DB else NORMAL_DB
    }
}

/**
 * Maps the plot rectangle of the graph: log frequency across, dB up, 0 dB in the middle.
 * [yOf] is not clamped, so steep filters simply leave the plot (the caller clips).
 */
class GraphMapper(
    val left: Float,
    val top: Float,
    val width: Float,
    val height: Float,
    val rangeDb: Float,
    val minHz: Float = EqLimits.MIN_FREQ_HZ,
    val maxHz: Float = EqLimits.MAX_FREQ_HZ,
) {
    private val logMin = ln(minHz)
    private val logSpan = ln(maxHz) - logMin

    val right: Float get() = left + width
    val bottom: Float get() = top + height

    fun xOf(freqHz: Float): Float =
        left + width * ((ln(freqHz.coerceIn(minHz, maxHz)) - logMin) / logSpan)

    fun freqAt(x: Float): Float =
        exp(logMin + ((x - left) / width).coerceIn(0f, 1f) * logSpan)

    fun yOf(db: Float): Float = top + height * (0.5f - db / (2f * rangeDb))

    fun dbAt(y: Float): Float =
        ((0.5f - (y - top) / height) * 2f * rangeDb).coerceIn(-rangeDb, rangeDb)

    /** Frequency after dragging [dxPx] sideways from [startHz]. */
    fun dragFrequency(startHz: Float, dxPx: Float): Float =
        exp(ln(startHz.coerceIn(minHz, maxHz)) + dxPx / width * logSpan).coerceIn(minHz, maxHz)

    /** Gain after dragging [dyPx] down from [startDb]. May pass the visible range, up to [limitDb]. */
    fun dragGain(startDb: Float, dyPx: Float, limitDb: Float): Float =
        (startDb - dyPx * 2f * rangeDb / height).coerceIn(-limitDb, limitDb)
}

/** Index of the point closest to ([x], [y]) within [radius], or -1. */
fun nearestPointIndex(xs: FloatArray, ys: FloatArray, x: Float, y: Float, radius: Float): Int {
    var best = -1
    var bestDistance = radius * radius
    for (i in xs.indices) {
        val dx = xs[i] - x
        val dy = ys[i] - y
        val distance = dx * dx + dy * dy
        if (distance <= bestDistance) {
            bestDistance = distance
            best = i
        }
    }
    return best
}

/** Position 0..1 of [value] on a log scale from [min] to [max]. */
fun logFraction(value: Float, min: Float, max: Float): Float =
    ln(value.coerceIn(min, max) / min) / ln(max / min)

/** Inverse of [logFraction]. */
fun logValue(fraction: Float, min: Float, max: Float): Float =
    (min * (max / min).pow(fraction.coerceIn(0f, 1f))).coerceIn(min, max)

/** Rounds [value] to the nearest multiple of [step]. */
fun snapTo(value: Float, step: Float): Float =
    (Math.round(value.toDouble() / step) * step.toDouble()).toFloat()

/** Rounds to three significant figures (1234 → 1230, 87.6 stays), inside the audible range. */
fun roundFrequency(hz: Float): Float {
    val clamped = hz.coerceIn(EqLimits.MIN_FREQ_HZ, EqLimits.MAX_FREQ_HZ)
    val unit = 10.0.pow(floor(log10(clamped.toDouble())) - 2.0)
    return (Math.round(clamped / unit) * unit).toFloat()
        .coerceIn(EqLimits.MIN_FREQ_HZ, EqLimits.MAX_FREQ_HZ)
}

/** True when a value moving from [before] to [after] reaches or passes [detent]. */
fun crossedDetent(before: Float, after: Float, detent: Float = 0f): Boolean {
    val from = before - detent
    val to = after - detent
    return (from < 0f && to >= 0f) || (from > 0f && to <= 0f)
}

/** [gains] padded with zeros to [bandCount] with [index] set to [value]. */
fun gainsWith(gains: List<Float>, bandCount: Int, index: Int, value: Float): List<Float> =
    List(bandCount) { i -> if (i == index) value else gains.getOrElse(i) { 0f } }

/**
 * Where a new parametric band goes: the middle (in log frequency) of the widest gap between the
 * existing bands and the ends of the audible range. 1 kHz when there are no bands yet.
 */
fun largestGapFrequency(
    existingHz: List<Float>,
    minHz: Float = EqLimits.MIN_FREQ_HZ,
    maxHz: Float = EqLimits.MAX_FREQ_HZ,
): Float {
    if (existingHz.isEmpty()) return 1000f
    val points = (existingHz.map { it.coerceIn(minHz, maxHz) } + minHz + maxHz).sorted()
    var low = minHz
    var high = maxHz
    var widest = -1f
    for (i in 0 until points.size - 1) {
        val gap = ln(points[i + 1] / points[i])
        if (gap > widest) {
            widest = gap
            low = points[i]
            high = points[i + 1]
        }
    }
    return roundFrequency(sqrt(low * high))
}

private const val MINUS = "−"

/** "+3.0", "−4.6", "0.0": one decimal, always signed except at zero. */
fun formatDbValue(db: Float, locale: Locale = Locale.getDefault()): String {
    val tenths = (db * 10f).roundToInt()
    val body = String.format(locale, "%.1f", abs(tenths) / 10f)
    return when {
        tenths > 0 -> "+$body"
        tenths < 0 -> "$MINUS$body"
        else -> body
    }
}

/** "+3.0 dB". */
fun formatDb(db: Float, locale: Locale = Locale.getDefault()): String =
    "${formatDbValue(db, locale)} dB"

/** The number part of a frequency: "250" below 1 kHz, "1.25" (of kHz) from there up. */
fun formatFrequencyValue(hz: Float, locale: Locale = Locale.getDefault()): String =
    if (hz < 999.5f) {
        hz.roundToInt().toString()
    } else {
        DecimalFormat("0.##", DecimalFormatSymbols.getInstance(locale)).format(hz / 1000.0)
    }

/** "250 Hz", "1.25 kHz". */
fun formatFrequency(hz: Float, locale: Locale = Locale.getDefault()): String =
    "${formatFrequencyValue(hz, locale)} ${if (isKilohertz(hz)) "kHz" else "Hz"}"

/** Whether [formatFrequencyValue] gives kHz for this frequency. */
fun isKilohertz(hz: Float): Boolean = hz >= 999.5f

/** "1.41". */
fun formatQ(q: Float, locale: Locale = Locale.getDefault()): String =
    String.format(locale, "%.2f", q)

/** 0.3 → "30%". */
fun formatPercent(fraction: Float): String = "${(fraction * 100f).roundToInt()}%"

/** Reads a typed number, accepting a decimal comma and either minus sign. */
fun parseNumber(text: String): Float? =
    text.trim().replace(',', '.').replace(MINUS, "-").toFloatOrNull()?.takeIf { it.isFinite() }

/** Reads a typed frequency: "440", "440 Hz", "1.2k", "1,2 kHz". */
fun parseFrequency(text: String): Float? {
    val cleaned = text.trim().lowercase(Locale.ROOT).removeSuffix("hz").trim()
    val kilo = cleaned.endsWith("k")
    val number = parseNumber(cleaned.removeSuffix("k")) ?: return null
    return (if (kilo) number * 1000f else number).takeIf { it > 0f }
}
