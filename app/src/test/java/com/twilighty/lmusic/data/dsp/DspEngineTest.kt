package com.twilighty.lmusic.data.dsp

import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

class DspEngineTest {
    private fun sine(freqHz: Double, amplitude: Double, sampleRate: Int, frames: Int, channels: Int): FloatArray {
        val out = FloatArray(frames * channels)
        for (i in 0 until frames) {
            val v = (amplitude * sin(2 * PI * freqHz * i / sampleRate)).toFloat()
            for (c in 0 until channels) out[i * channels + c] = v
        }
        return out
    }

    /** Runs the buffer through the engine in blocks of an awkward size, like a real audio sink. */
    private fun DspEngine.run(samples: FloatArray, channels: Int, block: Int = 441) {
        val frames = samples.size / channels
        var done = 0
        while (done < frames) {
            val n = minOf(block, frames - done)
            process(samples, done * channels, n)
            done += n
        }
    }

    private fun rms(samples: FloatArray, channels: Int, channel: Int, fromFrame: Int): Double {
        var sum = 0.0
        var n = 0
        var i = fromFrame
        while (i * channels + channel < samples.size) {
            val v = samples[i * channels + channel].toDouble()
            sum += v * v
            n++
            i++
        }
        return sqrt(sum / n)
    }

    private fun peak(samples: FloatArray): Float {
        var p = 0f
        for (v in samples) p = max(p, abs(v))
        return p
    }

    /** An engine that starts directly in [config] (a config set before configure() is not faded in). */
    private fun engine(config: DspConfig, sampleRate: Int, channels: Int) = DspEngine().apply {
        setConfig(config)
        configure(sampleRate, channels)
    }

    @Test
    fun `before configure audio passes through untouched`() {
        val engine = DspEngine()
        engine.setConfig(DspConfig(active = true, preampDb = -6f, bands = listOf(EqBand(gainDb = 6f))))
        val input = sine(440.0, 1.0, 48_000, 2000, 2)
        val output = input.copyOf()
        engine.run(output, 2)
        assertThat(output).isEqualTo(input)
    }

    @Test
    fun `bypass passes full-scale audio through untouched`() {
        val engine = engine(DspConfig.BYPASS, 48_000, 2)
        val input = sine(440.0, 1.0, 48_000, 4800, 2)
        val output = input.copyOf()
        engine.run(output, 2)
        assertThat(output).isEqualTo(input)
    }

    @Test
    fun `flat active profile is bit-exact below the limiter threshold`() {
        val input = sine(997.0, 0.9, 44_100, 44_100, 2)

        val direct = input.copyOf()
        engine(EqProfile().toDspConfig(), 44_100, 2).run(direct, 2)
        assertThat(direct).isEqualTo(input)

        // The same when the flat config is faded in from bypass.
        val faded = input.copyOf()
        val engine = DspEngine()
        engine.configure(44_100, 2)
        engine.setConfig(EqProfile().toDspConfig())
        engine.run(faded, 2)
        assertThat(faded).isEqualTo(input)
    }

    @Test
    fun `a sine at the centre of a boosted band comes out at the expected level`() {
        for (sampleRate in intArrayOf(44_100, 96_000)) {
            for (channels in 1..2) {
                // Preamp keeps the result well under the limiter so only the filter sets the level.
                val config = DspConfig(
                    active = true,
                    preampDb = -12f,
                    bands = listOf(EqBand(EqFilterType.PEAK, 1000f, 6f, 1.414f)),
                )
                val samples = sine(1000.0, 0.5, sampleRate, sampleRate, channels)
                engine(config, sampleRate, channels).run(samples, channels)
                val expected = 0.5 / sqrt(2.0) * 10.0.pow((6.0 - 12.0) / 20.0)
                for (c in 0 until channels) {
                    val measured = rms(samples, channels, c, fromFrame = sampleRate / 2)
                    assertThat(measured).isWithin(expected * 0.005).of(expected)
                }
            }
        }
    }

    @Test
    fun `engine output follows EqResponse for a full graphic curve`() {
        val sampleRate = 48_000
        val profile = EqProfile(mode = EqMode.GRAPHIC, autoPreamp = false, preampDb = -15f)
            .withPreset(EqPresets.find("rock")!!)
            .copy(graphicLayout = GraphicLayout.BANDS_31)
            .normalized()
            .copy(graphicGains = List(31) { if (it % 2 == 0) 4f else -3f }, autoPreamp = false, preampDb = -15f)
        val config = profile.toDspConfig()
        for (freq in floatArrayOf(63f, 1000f, 8000f)) {
            val samples = sine(freq.toDouble(), 0.5, sampleRate, sampleRate, 2)
            engine(config, sampleRate, 2).run(samples, 2)
            val curveDb = EqResponse.magnitudeDb(config.bands, freq, sampleRate) - 15f
            val expected = 0.5 / sqrt(2.0) * 10.0.pow(curveDb / 20.0)
            assertThat(rms(samples, 2, 0, fromFrame = sampleRate / 2)).isWithin(expected * 0.01).of(expected)
        }
    }

    @Test
    fun `config changes mid-stream never jump`() {
        val sampleRate = 48_000
        val amplitude = 0.2
        // The largest step a clean 1 kHz sine of the loudest level reached (+6 dB) can make.
        val naturalStep = 2 * amplitude * 2 * PI * 1000 / sampleRate
        val configs = listOf(
            DspConfig(active = true, preampDb = -12f),
            DspConfig(active = true, bands = listOf(EqBand(EqFilterType.PEAK, 1000f, 6f, 1.414f))),
            DspConfig.BYPASS,
            DspConfig(active = true, bands = listOf(EqBand(EqFilterType.LOW_SHELF, 2000f, -12f, 0.707f)), mono = true),
            DspConfig(active = true, bands = listOf(EqBand(EqFilterType.HIGH_PASS, 500f, 0f, 0.707f)), balance = -1f),
            DspConfig(active = true, preampDb = 6f),
        )
        val engine = DspEngine()
        engine.configure(sampleRate, 2)
        val block = 256
        val buffer = FloatArray(block * 2)
        var frame = 0L
        var prevL = 0f
        var prevR = 0f
        var maxStep = 0f
        var heardChange = false
        // A new config every 5 blocks (27 ms), with two quick ones in a row to land inside a fade.
        for (blockIndex in 0 until 400) {
            if (blockIndex % 5 == 0) engine.setConfig(configs[(blockIndex / 5) % configs.size])
            if (blockIndex % 35 == 1) engine.setConfig(configs[(blockIndex / 7) % configs.size])
            for (i in 0 until block) {
                val v = (amplitude * sin(2 * PI * 1000 * frame / sampleRate)).toFloat()
                buffer[i * 2] = v
                buffer[i * 2 + 1] = v
                frame++
            }
            engine.process(buffer, 0, block)
            for (i in 0 until block) {
                maxStep = max(maxStep, abs(buffer[i * 2] - prevL))
                maxStep = max(maxStep, abs(buffer[i * 2 + 1] - prevR))
                prevL = buffer[i * 2]
                prevR = buffer[i * 2 + 1]
                if (abs(buffer[i * 2]) > amplitude * 1.5) heardChange = true
            }
        }
        assertThat(heardChange).isTrue()
        assertThat(maxStep.toDouble()).isLessThan(naturalStep * 1.5)
    }

    @Test
    fun `a config published during a fade is reached after it`() {
        val sampleRate = 48_000
        val engine = DspEngine()
        engine.configure(sampleRate, 1)
        val samples = sine(1000.0, 0.25, sampleRate, sampleRate, 1)
        engine.setConfig(DspConfig(active = true, preampDb = -20f))
        engine.process(samples, 0, 100) // fade to -20 dB starts
        engine.setConfig(DspConfig(active = true, preampDb = -6f))
        engine.process(samples, 100, 100) // still inside the first fade
        engine.setConfig(DspConfig(active = true, preampDb = -12f))
        var done = 200
        while (done < sampleRate) {
            val n = minOf(300, sampleRate - done)
            engine.process(samples, done, n)
            done += n
        }
        val expected = 0.25 / sqrt(2.0) * 10.0.pow(-12.0 / 20.0)
        assertThat(rms(samples, 1, 0, fromFrame = sampleRate / 2)).isWithin(expected * 0.001).of(expected)
    }

    @Test
    fun `limiter keeps a boosted full-scale sine inside full scale`() {
        for (channels in 1..2) {
            val config = DspConfig(active = true, bands = listOf(EqBand(EqFilterType.PEAK, 1000f, 12f, 1.414f)))
            val samples = sine(1000.0, 1.0, 48_000, 48_000, channels)
            engine(config, 48_000, channels).run(samples, channels)
            val p = peak(samples)
            assertThat(p).isAtMost(1f)
            assertThat(p).isLessThan(0.97f)
            // Limited, not just turned down: it still sits right at the threshold.
            assertThat(p).isGreaterThan(0.95f)
            assertThat(rms(samples, channels, 0, fromFrame = 24_000)).isGreaterThan(0.6)
        }
    }

    @Test
    fun `limiter is stereo linked`() {
        val frames = 48_000
        val samples = FloatArray(frames * 2)
        for (i in 0 until frames) {
            samples[i * 2] = sin(2 * PI * 1000 * i / 48_000).toFloat()
            samples[i * 2 + 1] = (0.25 * sin(2 * PI * 1000 * i / 48_000)).toFloat()
        }
        engine(DspConfig(active = true, preampDb = 6f), 48_000, 2).run(samples, 2)
        val left = rms(samples, 2, 0, fromFrame = 24_000)
        val right = rms(samples, 2, 1, fromFrame = 24_000)
        // Both sides are turned down together, so the quiet side keeps its 12 dB distance.
        assertThat(right / left).isWithin(0.001).of(0.25)
    }

    @Test
    fun `mono width and balance`() {
        val frames = 9600
        fun input(): FloatArray {
            val s = FloatArray(frames * 2)
            for (i in 0 until frames) {
                s[i * 2] = (0.4 * sin(2 * PI * 500 * i / 48_000)).toFloat()
                s[i * 2 + 1] = (0.2 * sin(2 * PI * 1300 * i / 48_000)).toFloat()
            }
            return s
        }
        val dry = input()

        fun processed(config: DspConfig) = input().also { engine(config, 48_000, 2).run(it, 2) }

        val mono = processed(DspConfig(active = true, mono = true))
        val narrow = processed(DspConfig(active = true, stereoWidth = 0f))
        val wide = processed(DspConfig(active = true, stereoWidth = 2f))
        val right = processed(DspConfig(active = true, balance = 1f))
        val leftish = processed(DspConfig(active = true, balance = -0.5f))
        for (i in 0 until frames) {
            val l = dry[i * 2]
            val r = dry[i * 2 + 1]
            val mid = (l + r) / 2f
            assertThat(mono[i * 2]).isWithin(1e-6f).of(mid)
            assertThat(mono[i * 2 + 1]).isWithin(1e-6f).of(mid)
            assertThat(narrow[i * 2]).isWithin(1e-6f).of(mid)
            assertThat(narrow[i * 2 + 1]).isWithin(1e-6f).of(mid)
            assertThat(wide[i * 2]).isWithin(1e-6f).of(1.5f * l - 0.5f * r)
            assertThat(wide[i * 2 + 1]).isWithin(1e-6f).of(1.5f * r - 0.5f * l)
            assertThat(right[i * 2]).isWithin(1e-9f).of(0f)
            assertThat(right[i * 2 + 1]).isWithin(1e-7f).of(r)
            assertThat(leftish[i * 2]).isWithin(1e-7f).of(l)
            assertThat(leftish[i * 2 + 1]).isWithin(1e-6f).of(0.5f * r)
        }
    }

    @Test
    fun `mono input ignores width balance and mono`() {
        val input = sine(700.0, 0.5, 48_000, 4800, 1)
        val output = input.copyOf()
        engine(DspConfig(active = true, stereoWidth = 0f, balance = 1f, mono = true), 48_000, 1).run(output, 1)
        assertThat(output).isEqualTo(input)
    }

    @Test
    fun `offset is respected and samples outside the range are left alone`() {
        val samples = FloatArray(1000) { 0.5f }
        engine(DspConfig(active = true, preampDb = -6f), 48_000, 2).process(samples, 200, 100)
        for (i in samples.indices) {
            if (i in 200 until 400) {
                assertThat(samples[i]).isWithin(1e-4f).of(0.2506f)
            } else {
                assertThat(samples[i]).isEqualTo(0.5f)
            }
        }
    }

    @Test
    fun `31 bands plus the bass shelf run in stereo at 192 kHz and stay finite`() {
        val profile = EqProfile(
            mode = EqMode.GRAPHIC,
            graphicLayout = GraphicLayout.BANDS_31,
            graphicGains = List(31) { if (it % 2 == 0) 12f else -12f },
            bassBoostDb = 12f,
        )
        val config = profile.toDspConfig()
        assertThat(config.bands).hasSize(32)
        val samples = sine(60.0, 1.0, 192_000, 192_000, 2)
        engine(config, 192_000, 2).run(samples, 2, block = 4096)
        for (v in samples) assertThat(v.isNaN()).isFalse()
        assertThat(peak(samples)).isAtMost(1f)
        assertThat(rms(samples, 2, 0, fromFrame = 96_000)).isGreaterThan(0.01)
    }

    @Test
    fun `a NaN sample does not poison the filters`() {
        val config = DspConfig(active = true, preampDb = -6f, bands = listOf(EqBand(EqFilterType.PEAK, 1000f, 3f, 1f)))
        val engine = engine(config, 48_000, 2)
        val bad = FloatArray(512) { Float.NaN }
        engine.process(bad, 0, 256)
        val samples = sine(1000.0, 0.25, 48_000, 48_000, 2)
        engine.run(samples, 2)
        for (v in samples) assertThat(v.isNaN()).isFalse()
        assertThat(rms(samples, 2, 0, fromFrame = 24_000)).isGreaterThan(0.05)
    }

    @Test
    fun `reset clears the filter tail`() {
        val config = DspConfig(active = true, bands = listOf(EqBand(EqFilterType.PEAK, 50f, 12f, 8f)))
        val engine = engine(config, 48_000, 1)
        val loud = sine(50.0, 0.2, 48_000, 48_000, 1)
        engine.run(loud, 1)
        engine.reset()
        val silence = FloatArray(4800)
        engine.run(silence, 1)
        assertThat(peak(silence)).isEqualTo(0f)
    }
}
