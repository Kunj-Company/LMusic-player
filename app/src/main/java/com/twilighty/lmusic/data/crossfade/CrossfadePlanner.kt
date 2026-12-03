package com.twilighty.lmusic.data.crossfade

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin

/**
 * One side of an equal-power crossfade. With [bend] 1 the two sides always add up to the same
 * power. A larger bend moves the change later (an incoming song enters later, an outgoing song
 * holds on longer); a smaller bend moves it earlier.
 */
data class FadeCurve(val bend: Float = 1f) {
    /** Gain of an incoming song at [progress] 0..1. */
    fun incomingGain(progress: Float): Float =
        sin(HALF_PI * progress.coerceIn(0f, 1f).toDouble().pow(bend.toDouble())).toFloat()

    /** Gain of an outgoing song at [progress] 0..1. */
    fun outgoingGain(progress: Float): Float =
        cos(HALF_PI * progress.coerceIn(0f, 1f).toDouble().pow(bend.toDouble())).toFloat()

    private companion object {
        const val HALF_PI = PI / 2.0
    }
}

/** The two volume curves of a smart transition. */
data class CrossfadeCurves(val outgoing: FadeCurve, val incoming: FadeCurve)

data class CrossfadePlan(
    val kind: Kind,
    val reason: Reason,
    /** Where in the outgoing song the incoming one starts. */
    val startPositionMs: Long = 0L,
    /** Where the incoming song starts playing from. */
    val incomingStartMs: Long = 0L,
    val overlapMs: Long = 0L,
    /** Null for [Kind.FIXED] and [Kind.NONE]: the user's own curves apply. */
    val curves: CrossfadeCurves? = null,
) {
    enum class Kind {
        /** No crossfade: the next song follows without a gap. */
        NONE,
        /** Nothing is known about either song: the user's fixed crossfade. */
        FIXED,
        /** Shaped by what was learned about the two songs. */
        SMART,
    }

    enum class Reason { CROSSFADE_OFF, SAME_ALBUM, SHORT_TRACK, UNKNOWN_SONGS, FADE_OUT, HARD_ENDING, SUSTAINED_ENDING, INTRO_ONLY }

    /** Position in the outgoing song where the transition is complete. */
    val endPositionMs: Long get() = startPositionMs + overlapMs
}

/**
 * Chooses how one song hands over to the next from what [EdgeAnalyzer] learned about them.
 * A pure function of its input.
 */
object CrossfadePlanner {
    const val SHORT_TRACK_MS = 30_000L
    const val MIN_OVERLAP_MS = 500L

    const val FADE_OUT_MIN_MS = 2_000L
    const val FADE_OUT_MAX_MS = 10_000L
    const val HARD_MIN_MS = 600L
    const val HARD_MAX_MS = 1_500L
    private const val ABRUPT_OVERLAP_MS = 700L
    private const val SUSTAINED_DEFAULT_MS = 1_000L
    private const val SUSTAINED_MIN_MS = 800L

    /** Loudness differences under this change nothing. */
    private const val LOUDNESS_STEP_DB = 6f
    private const val LOUDNESS_RANGE_DB = 12f
    private const val MIN_BEND = 0.3f
    private const val MAX_BEND = 3f
    /** Playback stops this long before the end of the file at the latest. */
    private const val END_GUARD_MS = 150L

    const val MIN_OVERLAP_SCALE = 0.4f

    data class Input(
        val outgoingDurationMs: Long,
        /** The user's crossfade length: the upper bound (except for natural fade-outs), and the length when nothing is known. */
        val userDurationMs: Int,
        val outro: OutroEdge? = null,
        val intro: IntroEdge? = null,
        /** The next song is the next track of the same album. */
        val sameAlbumInOrder: Boolean = false,
        /** 0 when unknown. */
        val incomingDurationMs: Long = 0L,
        /** Learned from going back after a transition: below 1 shortens the overlap. */
        val overlapScale: Float = 1f,
    )

    fun plan(input: Input): CrossfadePlan {
        val duration = input.outgoingDurationMs
        val userMs = input.userDurationMs.toLong()
        if (userMs <= 0L) return CrossfadePlan(CrossfadePlan.Kind.NONE, CrossfadePlan.Reason.CROSSFADE_OFF)
        if (input.sameAlbumInOrder) return CrossfadePlan(CrossfadePlan.Kind.NONE, CrossfadePlan.Reason.SAME_ALBUM)
        if (duration < SHORT_TRACK_MS || input.incomingDurationMs in 1 until SHORT_TRACK_MS) {
            return CrossfadePlan(CrossfadePlan.Kind.NONE, CrossfadePlan.Reason.SHORT_TRACK)
        }

        val outro = input.outro
        val intro = input.intro
        if (outro == null && intro == null) {
            val overlap = userMs.coerceIn(MIN_OVERLAP_MS, duration - END_GUARD_MS)
            return CrossfadePlan(
                kind = CrossfadePlan.Kind.FIXED,
                reason = CrossfadePlan.Reason.UNKNOWN_SONGS,
                startPositionMs = duration - overlap,
                overlapMs = overlap,
            )
        }

        // Trailing silence is cut; never more than half the song, whatever the analysis says.
        val effectiveEnd = (duration - (outro?.trailingSilenceMs ?: 0)).coerceIn(duration / 2, duration)
        val incomingStart = (intro?.silenceMs ?: 0).toLong().coerceAtLeast(0L)

        val loudnessStep = if (outro != null && intro != null) {
            (intro.loudnessDb - outro.loudnessDb).coerceIn(-LOUDNESS_RANGE_DB, LOUDNESS_RANGE_DB)
        } else {
            0f
        }
        val lengthBias = when {
            // A loud song arriving over a quiet ending: keep it brief, or the ending is buried.
            loudnessStep > LOUDNESS_STEP_DB -> 0.8f
            // A quiet song under a loud ending needs longer to be heard.
            loudnessStep < -LOUDNESS_STEP_DB -> 1.2f
            else -> 1f
        }
        val scale = lengthBias * input.overlapScale.coerceIn(MIN_OVERLAP_SCALE, 1f)

        val reason: CrossfadePlan.Reason
        val overlapByEnding: Long
        val declineMs = outro?.declineMs ?: 0
        var outgoingBend: Float
        when (outro?.ending) {
            EndingKind.FADE_OUT -> {
                reason = CrossfadePlan.Reason.FADE_OUT
                overlapByEnding = (declineMs * scale).toLong().coerceIn(FADE_OUT_MIN_MS, FADE_OUT_MAX_MS)
                // The song is already fading itself out: only ease it away at the very end.
                outgoingBend = 2f
            }
            EndingKind.ABRUPT -> {
                reason = CrossfadePlan.Reason.HARD_ENDING
                overlapByEnding = (ABRUPT_OVERLAP_MS * scale).toLong().coerceIn(HARD_MIN_MS, HARD_MAX_MS)
                outgoingBend = 1.5f
            }
            EndingKind.SUSTAINED -> {
                reason = CrossfadePlan.Reason.SUSTAINED_ENDING
                val tail = if (declineMs > 0) declineMs.toLong() else SUSTAINED_DEFAULT_MS
                overlapByEnding = (tail * scale).toLong().coerceIn(SUSTAINED_MIN_MS, HARD_MAX_MS)
                outgoingBend = 2f
            }
            null -> {
                reason = CrossfadePlan.Reason.INTRO_ONLY
                overlapByEnding = (userMs * scale).toLong()
                outgoingBend = 1f
            }
        }
        // The user's length is the ceiling, except for a natural fade-out: that runs for its own
        // length (already bounded to FADE_OUT_MAX_MS), since following the song's fade is the point.
        val ceiling = if (outro?.ending == EndingKind.FADE_OUT) maxOf(userMs, overlapByEnding) else userMs
        val overlap = overlapByEnding
            .coerceAtMost(ceiling)
            .coerceAtLeast(MIN_OVERLAP_MS)
            .coerceAtMost((effectiveEnd - END_GUARD_MS).coerceAtLeast(MIN_OVERLAP_MS))

        // A song with its own fade-in is let in early and plays that fade itself.
        var incomingBend = if (intro?.fadesIn == true) 0.35f else 1f
        val lean = 1f + abs(loudnessStep) / LOUDNESS_RANGE_DB
        if (loudnessStep > 0f) {
            // The louder newcomer enters later, so the middle of the overlap does not swell.
            incomingBend *= lean
        } else if (loudnessStep < 0f) {
            // The louder ending leaves sooner, for the same reason.
            outgoingBend /= lean
        }

        return CrossfadePlan(
            kind = CrossfadePlan.Kind.SMART,
            reason = reason,
            startPositionMs = (effectiveEnd - overlap).coerceAtLeast(0L),
            incomingStartMs = incomingStart,
            overlapMs = overlap,
            curves = CrossfadeCurves(
                outgoing = FadeCurve(outgoingBend.coerceIn(MIN_BEND, MAX_BEND)),
                incoming = FadeCurve(incomingBend.coerceIn(MIN_BEND, MAX_BEND)),
            ),
        )
    }

    /**
     * Whether [next] simply continues [current]'s album: same album, same folder (when both
     * are known) and the following track number. Such songs are played without a crossfade.
     */
    fun isNextAlbumTrack(
        currentAlbum: String?,
        currentTrack: Int,
        currentFolder: String?,
        nextAlbum: String?,
        nextTrack: Int,
        nextFolder: String?,
    ): Boolean {
        if (currentAlbum.isNullOrBlank() || nextAlbum.isNullOrBlank()) return false
        if (!currentAlbum.trim().equals(nextAlbum.trim(), ignoreCase = true)) return false
        if (currentAlbum.trim().lowercase() in UNKNOWN_ALBUMS) return false
        if (currentTrack <= 0 || nextTrack != currentTrack + 1) return false
        if (!currentFolder.isNullOrBlank() && !nextFolder.isNullOrBlank() && currentFolder != nextFolder) return false
        return true
    }

    private val UNKNOWN_ALBUMS = setOf("unknown", "unknown album", "<unknown>")
}
