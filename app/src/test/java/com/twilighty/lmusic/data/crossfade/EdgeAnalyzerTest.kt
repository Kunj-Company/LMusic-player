package com.twilighty.lmusic.data.crossfade

import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test
import kotlin.math.PI
import kotlin.math.pow
import kotlin.math.sin

class EdgeAnalyzerTest {
    private val sr = 8_000
    private val loud = 0.5 // a 0.5 sine is -9.03 dBFS RMS

    // ---------------------------------------------------------------- signal helpers

    /** A 440 Hz sine whose amplitude follows [amplitude] (seconds since the start of this piece). */
    private fun tone(seconds: Double, amplitude: (Double) -> Double): FloatArray {
        val n = (seconds * sr).toInt()
        return FloatArray(n) { i ->
            val t = i.toDouble() / sr
            (amplitude(t) * sin(2.0 * PI * 440.0 * t)).toFloat()
        }
    }

    private fun steady(seconds: Double, amplitude: Double = loud) = tone(seconds) { amplitude }

    private fun silence(seconds: Double) = FloatArray((seconds * sr).toInt())

    /** Falls by [db] decibels, evenly, over [seconds]. */
    private fun decay(seconds: Double, db: Double) = tone(seconds) { t -> loud * 10.0.pow(-db * (t / seconds) / 20.0) }

    private fun envelope(vararg pieces: FloatArray): FloatArray {
        val builder = RmsEnvelopeBuilder(sr)
        for (piece in pieces) builder.addInterleaved(piece, piece.size, 1)
        return builder.build()
    }

    // ---------------------------------------------------------------- envelope

    @Test
    fun `envelope gives one RMS value per 50 ms`() {
        val db = envelope(steady(1.0))
        assertThat(db.size).isEqualTo(20)
        for (v in db) assertThat(v).isWithin(0.1f).of(-9.03f)
    }

    @Test
    fun `envelope of silence sits on the floor`() {
        val db = envelope(silence(1.0))
        assertThat(db.size).isEqualTo(20)
        for (v in db) assertThat(v).isAtMost(-100f)
    }

    @Test
    fun `envelope sums stereo 16-bit samples to mono`() {
        val mono = steady(1.0)
        val stereo = ShortArray(mono.size * 2) { i -> (mono[i / 2] * 32767f).toInt().toShort() }
        val builder = RmsEnvelopeBuilder(sr)
        builder.addInterleaved(stereo, stereo.size, 2)
        val db = builder.build()
        assertThat(db.size).isEqualTo(20)
        for (v in db) assertThat(v).isWithin(0.1f).of(-9.03f)
    }

    @Test
    fun `envelope works at any sample rate and keeps a half-full last window`() {
        val builder = RmsEnvelopeBuilder(sampleRate = 44_100)
        // 1.03 s: twenty whole windows and 30 ms of a twenty-first.
        val samples = FloatArray((44_100 * 1.03).toInt()) { i -> (loud * sin(2.0 * PI * 440.0 * i / 44_100)).toFloat() }
        builder.addInterleaved(samples, samples.size, 1)
        assertThat(builder.windowCount).isEqualTo(20)
        assertThat(builder.build().size).isEqualTo(21)
    }

    // ---------------------------------------------------------------- endings

    @Test
    fun `tone then a linear fade-out then silence is a fade-out`() {
        val outro = EdgeAnalyzer.analyzeOutro(
            envelope(steady(10.0), tone(8.0) { t -> loud * (1.0 - t / 8.0) }, silence(2.0))
        )!!
        assertThat(outro.ending).isEqualTo(EndingKind.FADE_OUT)
        // A linear fade barely moves the level at first, so it is heard (and found) a little late.
        assertThat(outro.declineMs).isIn(6_000..8_500)
        assertThat(outro.trailingSilenceMs).isIn(1_900..2_200)
        assertThat(outro.loudnessDb).isWithin(2f).of(-9f)
    }

    @Test
    fun `an even 30 dB decline over six seconds is a fade-out of about that length`() {
        val outro = EdgeAnalyzer.analyzeOutro(envelope(steady(13.0), decay(6.0, 30.0), silence(1.0)))!!
        assertThat(outro.ending).isEqualTo(EndingKind.FADE_OUT)
        assertThat(outro.declineMs).isIn(5_000..6_500)
        assertThat(outro.trailingSilenceMs).isIn(900..1_000)
    }

    @Test
    fun `a fade longer than the excerpt is still a fade-out`() {
        val outro = EdgeAnalyzer.analyzeOutro(envelope(decay(20.0, 40.0)))!!
        assertThat(outro.ending).isEqualTo(EndingKind.FADE_OUT)
        assertThat(outro.declineMs).isAtLeast(15_000)
        assertThat(outro.trailingSilenceMs).isEqualTo(0)
    }

    @Test
    fun `a fade-out with a beat in it is still found`() {
        fun beat(t: Double) = if (sin(2.0 * PI * 2.0 * t) > 0) 1.0 else 0.6
        val outro = EdgeAnalyzer.analyzeOutro(
            envelope(
                tone(10.0) { t -> loud * beat(t) },
                tone(8.0) { t -> loud * beat(t) * 10.0.pow(-36.0 * (t / 8.0) / 20.0) },
                silence(2.0),
            )
        )!!
        assertThat(outro.ending).isEqualTo(EndingKind.FADE_OUT)
        assertThat(outro.declineMs).isIn(6_500..8_500)
    }

    @Test
    fun `a song that is loud to its last sample ends abruptly`() {
        val outro = EdgeAnalyzer.analyzeOutro(envelope(steady(20.0)))!!
        assertThat(outro.ending).isEqualTo(EndingKind.ABRUPT)
        assertThat(outro.declineMs).isEqualTo(0)
        assertThat(outro.trailingSilenceMs).isEqualTo(0)
        assertThat(outro.loudnessDb).isWithin(0.5f).of(-9.03f)
    }

    @Test
    fun `silence after a hard stop is measured as trailing silence`() {
        val outro = EdgeAnalyzer.analyzeOutro(envelope(steady(17.0), silence(3.0)))!!
        assertThat(outro.ending).isEqualTo(EndingKind.ABRUPT)
        // One 50 ms window is kept after the last sound.
        assertThat(outro.trailingSilenceMs).isIn(2_850..3_000)
    }

    @Test
    fun `a last chord ringing out for a second is a sustained ending, not a fade-out`() {
        val outro = EdgeAnalyzer.analyzeOutro(envelope(steady(16.8), decay(1.2, 40.0), silence(2.0)))!!
        assertThat(outro.ending).isEqualTo(EndingKind.SUSTAINED)
        assertThat(outro.declineMs).isIn(800..1_950)
        assertThat(outro.trailingSilenceMs).isIn(1_800..2_100)
    }

    @Test
    fun `a few milliseconds of trailing silence are not worth trimming`() {
        val outro = EdgeAnalyzer.analyzeOutro(envelope(steady(19.92), silence(0.08)))!!
        assertThat(outro.trailingSilenceMs).isEqualTo(0)
    }

    @Test
    fun `a very quiet ending of a quiet recording is not mistaken for silence`() {
        // Body at -43 dBFS, last three seconds at -57 dBFS: below -50, but clearly music here.
        val outro = EdgeAnalyzer.analyzeOutro(envelope(steady(17.0, 0.01), steady(3.0, 0.002)))!!
        assertThat(outro.trailingSilenceMs).isEqualTo(0)
    }

    // ---------------------------------------------------------------- intros

    @Test
    fun `leading silence ends just before the first sound`() {
        val intro = EdgeAnalyzer.analyzeIntro(envelope(silence(1.0), steady(11.0)))!!
        // One 50 ms window is kept before the first sound.
        assertThat(intro.silenceMs).isIn(900..1_000)
        assertThat(intro.fadesIn).isFalse()
        assertThat(intro.loudnessDb).isWithin(0.5f).of(-9.03f)
    }

    @Test
    fun `a song that starts at once has no leading silence`() {
        val intro = EdgeAnalyzer.analyzeIntro(envelope(steady(12.0)))!!
        assertThat(intro.silenceMs).isEqualTo(0)
        assertThat(intro.fadesIn).isFalse()
    }

    @Test
    fun `a five second rise is a fade-in intro`() {
        val intro = EdgeAnalyzer.analyzeIntro(
            envelope(silence(0.5), tone(5.0) { t -> loud * t / 5.0 }, steady(6.5))
        )!!
        assertThat(intro.fadesIn).isTrue()
        assertThat(intro.silenceMs).isIn(400..600)
        // The first seconds are well under the body of the song.
        assertThat(intro.loudnessDb).isLessThan(-14f)
    }

    @Test
    fun `a quiet opening followed by the full band counts as bringing itself in`() {
        val intro = EdgeAnalyzer.analyzeIntro(envelope(steady(6.0, 0.02), steady(6.0)))!!
        assertThat(intro.fadesIn).isTrue()
        assertThat(intro.silenceMs).isEqualTo(0)
    }

    // ---------------------------------------------------------------- nothing to learn

    @Test
    fun `an all-silent excerpt teaches nothing`() {
        assertThat(EdgeAnalyzer.analyzeIntro(envelope(silence(12.0)))).isNull()
        assertThat(EdgeAnalyzer.analyzeOutro(envelope(silence(20.0)))).isNull()
    }

    @Test
    fun `less than a second of audio teaches nothing`() {
        assertThat(EdgeAnalyzer.analyzeIntro(envelope(steady(0.5)))).isNull()
        assertThat(EdgeAnalyzer.analyzeOutro(envelope(steady(0.5)))).isNull()
        assertThat(EdgeAnalyzer.analyzeIntro(FloatArray(0))).isNull()
        assertThat(EdgeAnalyzer.analyzeOutro(FloatArray(0))).isNull()
    }

    @Test
    fun `a short but real excerpt is still read`() {
        val outro = EdgeAnalyzer.analyzeOutro(envelope(steady(1.5), silence(0.5)))!!
        assertThat(outro.ending).isEqualTo(EndingKind.ABRUPT)
        assertThat(outro.trailingSilenceMs).isIn(400..500)
    }
}
