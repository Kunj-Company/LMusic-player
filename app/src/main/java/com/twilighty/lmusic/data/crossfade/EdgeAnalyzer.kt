package com.twilighty.lmusic.data.crossfade

import kotlinx.serialization.Serializable
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/** How a song ends, once its trailing silence is cut off. */
@Serializable
enum class EndingKind {
    /** The level falls steadily for at least [EdgeAnalyzer.MIN_FADE_MS]: a studio fade-out. */
    FADE_OUT,
    /** Still loud in its last moments: a hard stop. */
    ABRUPT,
    /** A short tail (a last chord ringing out) that is too short to be a fade-out. */
    SUSTAINED,
}

/** What was learned about the start of a song. */
@Serializable
data class IntroEdge(
    /** Silence before the first sound, safe to skip. */
    val silenceMs: Int,
    /** Loudness of the first seconds of sound, dBFS. */
    val loudnessDb: Float,
    /** The song brings itself in gradually. */
    val fadesIn: Boolean,
)

/** What was learned about the end of a song. Times count back from the end of the file. */
@Serializable
data class OutroEdge(
    /** Silence after the last sound. */
    val trailingSilenceMs: Int,
    val ending: EndingKind,
    /** Length of the final decline, up to the last sound (0 when the level does not fall). */
    val declineMs: Int,
    /** Loudness where the ending begins (start of the fade, or the last seconds), dBFS. */
    val loudnessDb: Float,
)

/**
 * Turns decoded audio into a loudness envelope: one RMS value in dBFS per [windowMs].
 * Feed it mono-summed frames in order; any sample rate.
 */
class RmsEnvelopeBuilder(sampleRate: Int, windowMs: Int = EdgeAnalyzer.WINDOW_MS) {
    private val windowFrames = (sampleRate.toLong() * windowMs / 1000L).toInt().coerceAtLeast(1)
    private var sumSquares = 0.0
    private var framesInWindow = 0
    private var values = FloatArray(512)
    private var count = 0

    /** Whole windows collected so far. */
    val windowCount: Int get() = count

    fun addFrame(mono: Float) {
        sumSquares += mono.toDouble() * mono
        if (++framesInWindow >= windowFrames) closeWindow()
    }

    /** Interleaved 16-bit samples; [length] counts samples, not frames. */
    fun addInterleaved(samples: ShortArray, length: Int, channels: Int) {
        val ch = channels.coerceAtLeast(1)
        var i = 0
        while (i + ch <= length) {
            var sum = 0f
            for (c in 0 until ch) sum += samples[i + c] / 32768f
            addFrame(sum / ch)
            i += ch
        }
    }

    /** Interleaved float samples; [length] counts samples, not frames. */
    fun addInterleaved(samples: FloatArray, length: Int, channels: Int) {
        val ch = channels.coerceAtLeast(1)
        var i = 0
        while (i + ch <= length) {
            var sum = 0f
            for (c in 0 until ch) sum += samples[i + c]
            addFrame(sum / ch)
            i += ch
        }
    }

    /** The envelope so far. A last window that is at least half full is included. */
    fun build(): FloatArray {
        val includePartial = framesInWindow * 2 >= windowFrames
        val out = values.copyOf(count + if (includePartial) 1 else 0)
        if (includePartial) out[count] = EdgeAnalyzer.powerToDb(sumSquares / framesInWindow)
        return out
    }

    private fun closeWindow() {
        if (count == values.size) values = values.copyOf(count * 2)
        values[count++] = EdgeAnalyzer.powerToDb(sumSquares / framesInWindow)
        sumSquares = 0.0
        framesInWindow = 0
    }
}

/**
 * Reads a song's intro and ending from loudness envelopes ([RmsEnvelopeBuilder]).
 * Plain Kotlin, no Android: tested with synthetic signals.
 */
object EdgeAnalyzer {
    const val WINDOW_MS = 50

    /** Nothing above this is ever treated as silence. */
    const val SILENCE_DB = -50f
    /** Quiet recordings: silence must also be this far under the loudest moment. */
    private const val SILENCE_BELOW_PEAK_DB = 30f
    /** Below this the whole excerpt counts as silent. */
    private const val DIGITAL_FLOOR_DB = -70f
    private const val MIN_DB = -120f

    /** Less audio than this cannot be judged. */
    private const val MIN_AUDIO_MS = 1_000
    /** Silence shorter than this is left alone. */
    private const val MIN_TRIM_MS = 100

    private const val INTRO_LOUDNESS_MS = 3_000
    private const val FADE_IN_MIN_RISE_MS = 1_500
    private const val FADE_IN_START_BELOW_BODY_DB = 10f
    private const val FADE_IN_REACHED_BELOW_BODY_DB = 6f

    const val MIN_FADE_MS = 2_000
    const val MIN_FADE_DEPTH_DB = 12f
    /** A fade must keep falling at least this much over any [MIN_FADE_MS]. */
    private const val MIN_FADE_SLOPE_DB = 1.5f
    /** How much the smoothed level may rise again inside a fade. */
    private const val FADE_DIP_TOLERANCE_DB = 2f
    private const val OUTRO_LOUDNESS_MS = 3_000
    private const val FINAL_MOMENT_MS = 300
    /** Final moment within this of the last seconds: the song stops hard. */
    private const val ABRUPT_WITHIN_DB = 6f

    fun powerToDb(meanSquare: Double): Float =
        if (meanSquare <= 1e-12) MIN_DB else (10.0 * log10(meanSquare)).toFloat().coerceAtLeast(MIN_DB)

    /** The level under which this excerpt is silent, or null when all of it is. */
    internal fun silenceThreshold(db: FloatArray): Float? {
        var peak = MIN_DB
        for (v in db) if (v > peak) peak = v
        if (peak <= DIGITAL_FLOOR_DB) return null
        return min(SILENCE_DB, peak - SILENCE_BELOW_PEAK_DB).coerceAtLeast(DIGITAL_FLOOR_DB)
    }

    /**
     * @param db envelope of the first seconds of the file, starting at 0
     * @return null when there is too little audio or no sound in it
     */
    fun analyzeIntro(db: FloatArray, windowMs: Int = WINDOW_MS): IntroEdge? {
        if (db.size * windowMs < MIN_AUDIO_MS) return null
        val threshold = silenceThreshold(db) ?: return null
        val first = db.indexOfFirst { it > threshold }
        if (first < 0) return null

        // One window of pre-roll, so a soft attack is not clipped.
        val silenceMs = (max(0, first - 1) * windowMs).let { if (it < MIN_TRIM_MS) 0 else it }
        val loudnessDb = meanDb(db, first, min(db.size, first + INTRO_LOUDNESS_MS / windowMs))

        var fadesIn = false
        val soundMs = (db.size - first) * windowMs
        if (soundMs >= FADE_IN_MIN_RISE_MS * 2) {
            val bodyDb = meanDb(db, first, db.size)
            val openingDb = meanDb(db, first, min(db.size, first + 500 / windowMs))
            if (openingDb <= bodyDb - FADE_IN_START_BELOW_BODY_DB) {
                val smooth = smoothed(db, first, db.size - 1, halfWidth = 2)
                val reached = smooth.indexOfFirst { it >= bodyDb - FADE_IN_REACHED_BELOW_BODY_DB }
                fadesIn = reached < 0 || reached * windowMs >= FADE_IN_MIN_RISE_MS
            }
        }
        return IntroEdge(silenceMs = silenceMs, loudnessDb = loudnessDb, fadesIn = fadesIn)
    }

    /**
     * @param db envelope of the last seconds of the file, ending at the end of the file
     * @return null when there is too little audio or no sound in it
     */
    fun analyzeOutro(db: FloatArray, windowMs: Int = WINDOW_MS): OutroEdge? {
        if (db.size * windowMs < MIN_AUDIO_MS) return null
        val threshold = silenceThreshold(db) ?: return null
        val last = db.indexOfLast { it > threshold }
        if (last < 0) return null

        // One window of post-roll, so the last sound is not clipped.
        val trailingSilenceMs = (max(0, db.size - 1 - last - 1) * windowMs).let { if (it < MIN_TRIM_MS) 0 else it }

        val span = MIN_FADE_MS / windowMs
        val smooth = smoothed(db, 0, last, halfWidth = 500 / windowMs)

        // Walk back from the last sound for as long as the level keeps falling towards the end.
        var slopeStart = last
        var i = last - span
        while (i >= 0) {
            if (smooth[i] - smooth[i + span] < MIN_FADE_SLOPE_DB) break
            if (smooth[i] < smooth[i + 1] - FADE_DIP_TOLERANCE_DB) break
            slopeStart = i
            i--
        }
        // The slope test looks ahead, so it starts before the level really moves.
        var declineStart = slopeStart
        if (slopeStart < last) {
            for (k in slopeStart..last) {
                if (smooth[k] <= smooth[slopeStart] - 1f) { declineStart = k; break }
            }
        }
        val declineMs = if (declineStart < last) (last + 1 - declineStart) * windowMs else 0
        val depthDb = smooth[declineStart] - smooth[last]

        if (declineMs >= MIN_FADE_MS && depthDb >= MIN_FADE_DEPTH_DB) {
            return OutroEdge(
                trailingSilenceMs = trailingSilenceMs,
                ending = EndingKind.FADE_OUT,
                declineMs = declineMs,
                loudnessDb = smooth[declineStart],
            )
        }

        val lastSecondsDb = meanDb(db, max(0, last + 1 - OUTRO_LOUDNESS_MS / windowMs), last + 1)
        val finalDb = meanDb(db, max(0, last + 1 - FINAL_MOMENT_MS / windowMs), last + 1)
        val ending = if (finalDb >= lastSecondsDb - ABRUPT_WITHIN_DB) EndingKind.ABRUPT else EndingKind.SUSTAINED
        return OutroEdge(
            trailingSilenceMs = trailingSilenceMs,
            ending = ending,
            declineMs = if (ending == EndingKind.SUSTAINED) declineMs else 0,
            loudnessDb = lastSecondsDb,
        )
    }

    /** Energy average of db[from until to], in dB. */
    internal fun meanDb(db: FloatArray, from: Int, to: Int): Float {
        if (to <= from) return MIN_DB
        var sum = 0.0
        for (i in from until to) sum += 10.0.pow(db[i] / 10.0)
        return powerToDb(sum / (to - from))
    }

    /** Energy moving average of db[from..to] (inclusive), never reaching outside that range. */
    private fun smoothed(db: FloatArray, from: Int, to: Int, halfWidth: Int): FloatArray {
        val n = to - from + 1
        if (n <= 0) return FloatArray(0)
        val power = DoubleArray(n + 1)
        for (i in 0 until n) power[i + 1] = power[i] + 10.0.pow(db[from + i] / 10.0)
        return FloatArray(n) { i ->
            val lo = max(0, i - halfWidth)
            val hi = min(n - 1, i + halfWidth)
            powerToDb((power[hi + 1] - power[lo]) / (hi - lo + 1))
        }
    }
}
