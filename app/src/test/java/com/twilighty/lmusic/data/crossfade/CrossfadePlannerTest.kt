package com.twilighty.lmusic.data.crossfade

import com.google.common.truth.Truth.assertThat
import com.twilighty.lmusic.data.crossfade.CrossfadePlan.Kind
import com.twilighty.lmusic.data.crossfade.CrossfadePlan.Reason
import org.junit.jupiter.api.Test
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.pow

class CrossfadePlannerTest {
    private val duration = 200_000L

    private fun fadeOut(declineMs: Int = 6_000, trailingSilenceMs: Int = 0, loudnessDb: Float = -14f) =
        OutroEdge(trailingSilenceMs, EndingKind.FADE_OUT, declineMs, loudnessDb)

    private fun abrupt(trailingSilenceMs: Int = 0, loudnessDb: Float = -14f) =
        OutroEdge(trailingSilenceMs, EndingKind.ABRUPT, 0, loudnessDb)

    private fun sustained(declineMs: Int = 1_200, loudnessDb: Float = -14f) =
        OutroEdge(0, EndingKind.SUSTAINED, declineMs, loudnessDb)

    private fun intro(silenceMs: Int = 0, loudnessDb: Float = -14f, fadesIn: Boolean = false) =
        IntroEdge(silenceMs, loudnessDb, fadesIn)

    private fun plan(
        outro: OutroEdge? = null,
        intro: IntroEdge? = null,
        userMs: Int = 12_000,
        durationMs: Long = duration,
        sameAlbum: Boolean = false,
        incomingDurationMs: Long = 0L,
        overlapScale: Float = 1f,
    ) = CrossfadePlanner.plan(
        CrossfadePlanner.Input(
            outgoingDurationMs = durationMs,
            userDurationMs = userMs,
            outro = outro,
            intro = intro,
            sameAlbumInOrder = sameAlbum,
            incomingDurationMs = incomingDurationMs,
            overlapScale = overlapScale,
        )
    )

    // ---------------------------------------------------------------- no crossfade at all

    @Test
    fun `a crossfade length of zero means no crossfade`() {
        val plan = plan(outro = fadeOut(), intro = intro(), userMs = 0)
        assertThat(plan.kind).isEqualTo(Kind.NONE)
        assertThat(plan.reason).isEqualTo(Reason.CROSSFADE_OFF)
    }

    @Test
    fun `the next track of the same album is played gaplessly`() {
        val plan = plan(outro = fadeOut(trailingSilenceMs = 3_000), intro = intro(silenceMs = 800), sameAlbum = true)
        assertThat(plan.kind).isEqualTo(Kind.NONE)
        assertThat(plan.reason).isEqualTo(Reason.SAME_ALBUM)
        // Nothing is trimmed either.
        assertThat(plan.incomingStartMs).isEqualTo(0L)
        assertThat(plan.overlapMs).isEqualTo(0L)
        assertThat(plan.curves).isNull()
    }

    @Test
    fun `album order is the same album, the same folder and the following track number`() {
        fun next(
            album: String? = "Live at Leeds", track: Int = 4, folder: String? = "/music/who",
            nextAlbum: String? = "Live at Leeds", nextTrack: Int = 5, nextFolder: String? = "/music/who",
        ) = CrossfadePlanner.isNextAlbumTrack(album, track, folder, nextAlbum, nextTrack, nextFolder)

        assertThat(next()).isTrue()
        assertThat(next(nextAlbum = " live at leeds ")).isTrue()
        assertThat(next(folder = null)).isTrue()
        assertThat(next(folder = null, nextFolder = null)).isTrue()

        assertThat(next(nextAlbum = "Tommy")).isFalse()
        assertThat(next(nextTrack = 6)).isFalse()
        assertThat(next(nextTrack = 3)).isFalse()
        assertThat(next(nextTrack = 4)).isFalse()
        assertThat(next(track = 0, nextTrack = 1)).isFalse()
        assertThat(next(nextFolder = "/music/other")).isFalse()
        assertThat(next(album = null)).isFalse()
        assertThat(next(album = "", nextAlbum = "")).isFalse()
        assertThat(next(album = "Unknown Album", nextAlbum = "Unknown Album")).isFalse()
        assertThat(next(album = "<unknown>", nextAlbum = "<unknown>")).isFalse()
    }

    @Test
    fun `very short tracks are not crossfaded`() {
        assertThat(plan(outro = abrupt(), intro = intro(), durationMs = 29_000).reason).isEqualTo(Reason.SHORT_TRACK)
        assertThat(plan(outro = abrupt(), intro = intro(), durationMs = 29_000).kind).isEqualTo(Kind.NONE)
        assertThat(plan(outro = abrupt(), intro = intro(), incomingDurationMs = 12_000).kind).isEqualTo(Kind.NONE)
        // An unknown length of the next song is not "short".
        assertThat(plan(outro = abrupt(), intro = intro(), incomingDurationMs = 0).kind).isEqualTo(Kind.SMART)
        assertThat(plan(outro = abrupt(), intro = intro(), durationMs = 30_000).kind).isEqualTo(Kind.SMART)
    }

    // ---------------------------------------------------------------- nothing known

    @Test
    fun `unknown songs keep the fixed crossfade of the user's length`() {
        val plan = plan(userMs = 5_000)
        assertThat(plan.kind).isEqualTo(Kind.FIXED)
        assertThat(plan.reason).isEqualTo(Reason.UNKNOWN_SONGS)
        assertThat(plan.overlapMs).isEqualTo(5_000L)
        assertThat(plan.startPositionMs).isEqualTo(duration - 5_000L)
        assertThat(plan.incomingStartMs).isEqualTo(0L)
        assertThat(plan.curves).isNull()
    }

    // ---------------------------------------------------------------- silence

    @Test
    fun `trailing silence is cut and leading silence is skipped`() {
        val plan = plan(outro = abrupt(trailingSilenceMs = 4_000), intro = intro(silenceMs = 650))
        assertThat(plan.kind).isEqualTo(Kind.SMART)
        assertThat(plan.endPositionMs).isEqualTo(duration - 4_000L)
        assertThat(plan.incomingStartMs).isEqualTo(650L)
    }

    @Test
    fun `trailing silence never takes more than half the song`() {
        val plan = plan(outro = abrupt(trailingSilenceMs = 35_000), intro = intro(), durationMs = 40_000)
        assertThat(plan.endPositionMs).isEqualTo(20_000L)
        assertThat(plan.startPositionMs).isAtLeast(0L)
    }

    @Test
    fun `only the next song is known - its silence is still skipped, at the user's length`() {
        val plan = plan(intro = intro(silenceMs = 900), userMs = 4_000)
        assertThat(plan.kind).isEqualTo(Kind.SMART)
        assertThat(plan.reason).isEqualTo(Reason.INTRO_ONLY)
        assertThat(plan.incomingStartMs).isEqualTo(900L)
        assertThat(plan.overlapMs).isEqualTo(4_000L)
        assertThat(plan.endPositionMs).isEqualTo(duration)
    }

    @Test
    fun `only the current song is known - its ending still shapes the transition`() {
        val plan = plan(outro = fadeOut(declineMs = 5_000, trailingSilenceMs = 1_000))
        assertThat(plan.reason).isEqualTo(Reason.FADE_OUT)
        assertThat(plan.incomingStartMs).isEqualTo(0L)
        assertThat(plan.overlapMs).isEqualTo(5_000L)
        assertThat(plan.endPositionMs).isEqualTo(duration - 1_000L)
    }

    // ---------------------------------------------------------------- fade-outs

    @Test
    fun `the next song starts where a natural fade-out begins`() {
        val plan = plan(outro = fadeOut(declineMs = 6_000, trailingSilenceMs = 1_500), intro = intro())
        assertThat(plan.kind).isEqualTo(Kind.SMART)
        assertThat(plan.reason).isEqualTo(Reason.FADE_OUT)
        assertThat(plan.overlapMs).isEqualTo(6_000L)
        assertThat(plan.startPositionMs).isEqualTo(duration - 1_500L - 6_000L)
    }

    @Test
    fun `a song that fades itself out is only eased away gently`() {
        val curves = plan(outro = fadeOut(), intro = intro()).curves!!
        val equalPower = FadeCurve(1f)
        // Still nearly untouched half way, where a plain crossfade is already 3 dB down.
        assertThat(curves.outgoing.outgoingGain(0.5f)).isGreaterThan(0.9f)
        assertThat(curves.outgoing.outgoingGain(0.5f)).isGreaterThan(equalPower.outgoingGain(0.5f))
        assertThat(curves.outgoing.outgoingGain(1f)).isWithin(1e-4f).of(0f)
        assertThat(curves.incoming).isEqualTo(equalPower)
    }

    @Test
    fun `fade-out overlaps stay between two and ten seconds`() {
        assertThat(plan(outro = fadeOut(declineMs = 19_000), intro = intro()).overlapMs).isEqualTo(10_000L)
        assertThat(plan(outro = fadeOut(declineMs = 2_000), intro = intro(), overlapScale = 0.4f).overlapMs).isEqualTo(2_000L)
    }

    @Test
    fun `a natural fade-out runs its own length even past the user's length`() {
        assertThat(plan(outro = fadeOut(declineMs = 9_000), intro = intro(), userMs = 4_000).overlapMs).isEqualTo(9_000L)
        assertThat(plan(outro = fadeOut(declineMs = 9_000), intro = intro(), userMs = 1_000).overlapMs).isEqualTo(9_000L)
        // Still never longer than ten seconds.
        assertThat(plan(outro = fadeOut(declineMs = 19_000), intro = intro(), userMs = 2_000).overlapMs).isEqualTo(10_000L)
    }

    @Test
    fun `the user's length is the upper bound of the other overlaps`() {
        assertThat(plan(outro = sustained(1_400), intro = intro(), userMs = 1_000).overlapMs).isEqualTo(1_000L)
        // ...but a hard ending is not stretched to it.
        assertThat(plan(outro = abrupt(), intro = intro(), userMs = 12_000).overlapMs).isAtMost(1_500L)
    }

    // ---------------------------------------------------------------- hard and sustained endings

    @Test
    fun `a hard ending gets a short overlap that ends with the song`() {
        val plan = plan(outro = abrupt(trailingSilenceMs = 500), intro = intro())
        assertThat(plan.reason).isEqualTo(Reason.HARD_ENDING)
        assertThat(plan.overlapMs).isIn(600L..1_500L)
        assertThat(plan.endPositionMs).isEqualTo(duration - 500L)
    }

    @Test
    fun `a sustained ending overlaps for the length of its tail, within bounds`() {
        assertThat(plan(outro = sustained(1_200), intro = intro()).reason).isEqualTo(Reason.SUSTAINED_ENDING)
        assertThat(plan(outro = sustained(1_200), intro = intro()).overlapMs).isEqualTo(1_200L)
        assertThat(plan(outro = sustained(300), intro = intro()).overlapMs).isEqualTo(800L)
        assertThat(plan(outro = sustained(1_900), intro = intro()).overlapMs).isEqualTo(1_500L)
        assertThat(plan(outro = sustained(0), intro = intro()).overlapMs).isEqualTo(1_000L)
    }

    @Test
    fun `no overlap is shorter than half a second or starts before the song`() {
        val plan = plan(outro = abrupt(), intro = intro(), userMs = 100)
        assertThat(plan.overlapMs).isEqualTo(500L)
        assertThat(plan.startPositionMs).isAtLeast(0L)
        assertThat(plan.endPositionMs).isAtMost(duration)
    }

    // ---------------------------------------------------------------- intros

    @Test
    fun `a song with its own fade-in is let in early`() {
        val natural = plan(outro = fadeOut(), intro = intro(fadesIn = true)).curves!!
        val plain = plan(outro = fadeOut(), intro = intro(fadesIn = false)).curves!!
        assertThat(natural.incoming.bend).isLessThan(1f)
        assertThat(natural.incoming.incomingGain(0.2f)).isGreaterThan(plain.incoming.incomingGain(0.2f) + 0.2f)
        assertThat(natural.incoming.incomingGain(0f)).isWithin(1e-4f).of(0f)
        assertThat(natural.incoming.incomingGain(1f)).isWithin(1e-4f).of(1f)
    }

    // ---------------------------------------------------------------- loudness

    @Test
    fun `a loud song after a quiet ending enters later and overlaps less`() {
        val even = plan(outro = fadeOut(loudnessDb = -14f), intro = intro(loudnessDb = -14f))
        val quietToLoud = plan(outro = fadeOut(loudnessDb = -30f), intro = intro(loudnessDb = -10f))
        assertThat(quietToLoud.curves!!.incoming.bend).isGreaterThan(even.curves!!.incoming.bend)
        assertThat(quietToLoud.curves!!.incoming.incomingGain(0.5f)).isLessThan(even.curves!!.incoming.incomingGain(0.5f))
        assertThat(quietToLoud.overlapMs).isLessThan(even.overlapMs)
    }

    @Test
    fun `a loud ending before a quiet song leaves sooner and overlaps longer`() {
        val even = plan(outro = fadeOut(loudnessDb = -14f), intro = intro(loudnessDb = -14f))
        val loudToQuiet = plan(outro = fadeOut(loudnessDb = -8f), intro = intro(loudnessDb = -28f))
        assertThat(loudToQuiet.curves!!.outgoing.bend).isLessThan(even.curves!!.outgoing.bend)
        assertThat(loudToQuiet.curves!!.outgoing.outgoingGain(0.5f)).isLessThan(even.curves!!.outgoing.outgoingGain(0.5f))
        assertThat(loudToQuiet.overlapMs).isGreaterThan(even.overlapMs)
        // Hard endings stay short whatever the loudness.
        assertThat(plan(outro = abrupt(loudnessDb = -8f), intro = intro(loudnessDb = -28f)).overlapMs).isIn(600L..1_500L)
    }

    @Test
    fun `small loudness differences do not change the length`() {
        val even = plan(outro = fadeOut(loudnessDb = -14f), intro = intro(loudnessDb = -14f))
        val close = plan(outro = fadeOut(loudnessDb = -14f), intro = intro(loudnessDb = -10f))
        assertThat(close.overlapMs).isEqualTo(even.overlapMs)
    }

    @Test
    fun `plain equal-power curves keep the summed power constant`() {
        val curve = FadeCurve(1f)
        for (step in 0..20) {
            val p = step / 20f
            val power = curve.incomingGain(p).pow(2) + curve.outgoingGain(p).pow(2)
            assertThat(power).isWithin(1e-4f).of(1f)
        }
        assertThat(curve.incomingGain(0f)).isWithin(1e-4f).of(0f)
        assertThat(curve.outgoingGain(0f)).isWithin(1e-4f).of(1f)
        assertThat(curve.incomingGain(1f)).isWithin(1e-4f).of(1f)
        assertThat(curve.outgoingGain(1f)).isWithin(1e-4f).of(0f)
        // Out-of-range progress is clamped.
        assertThat(curve.incomingGain(2f)).isWithin(1e-4f).of(1f)
        assertThat(curve.outgoingGain(-1f)).isWithin(1e-4f).of(1f)
    }

    @Test
    fun `the summed level never swells above the louder of the two songs`() {
        // How far each kind of ending has dropped by itself at the end of the overlap.
        val endings = listOf(
            abrupt() to 0.0,
            sustained() to 6.0,
            fadeOut() to EdgeAnalyzer.MIN_FADE_DEPTH_DB.toDouble(),
        )
        for ((ending, ownDropDb) in endings) {
            for (outroDb in listOf(-30f, -20f, -14f, -8f)) {
                for (introDb in listOf(-30f, -20f, -14f, -8f)) {
                    val curves = plan(
                        outro = ending.copy(loudnessDb = outroDb),
                        intro = intro(loudnessDb = introDb),
                    ).curves!!
                    val outPower = 10.0.pow(outroDb / 10.0)
                    val inPower = 10.0.pow(introDb / 10.0)
                    var worstDb = -100.0
                    for (step in 0..100) {
                        val p = step / 100f
                        val outgoing = outPower * curves.outgoing.outgoingGain(p).toDouble().pow(2) *
                            10.0.pow(-ownDropDb * p / 10.0)
                        val incoming = inPower * curves.incoming.incomingGain(p).toDouble().pow(2)
                        worstDb = max(worstDb, 10.0 * log10((outgoing + incoming) / max(outPower, inPower)))
                    }
                    assertThat(worstDb).isAtMost(1.0)
                }
            }
        }
    }

    // ---------------------------------------------------------------- feedback

    @Test
    fun `a learned overlap scale shortens the overlap, within its floor`() {
        val full = plan(outro = fadeOut(declineMs = 8_000), intro = intro())
        val shorter = plan(outro = fadeOut(declineMs = 8_000), intro = intro(), overlapScale = 0.7f)
        val floor = plan(outro = fadeOut(declineMs = 8_000), intro = intro(), overlapScale = 0.05f)
        assertThat(full.overlapMs).isEqualTo(8_000L)
        assertThat(shorter.overlapMs).isIn(5_590L..5_610L)
        assertThat(floor.overlapMs).isIn(3_190L..3_210L)
        // The transition still ends where the song's sound ends.
        assertThat(shorter.endPositionMs).isEqualTo(full.endPositionMs)
    }
}
