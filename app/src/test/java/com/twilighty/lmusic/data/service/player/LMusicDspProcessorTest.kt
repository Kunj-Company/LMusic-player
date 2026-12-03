package com.twilighty.lmusic.data.service.player

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.AudioProcessor.AudioFormat
import com.google.common.truth.Truth.assertThat
import com.twilighty.lmusic.data.dsp.DspConfig
import com.twilighty.lmusic.data.dsp.EqProfile
import com.twilighty.lmusic.data.dsp.toDspConfig
import org.junit.jupiter.api.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder

class LMusicDspProcessorTest {

    private class FakeSource(var config: DspConfig) : DspConfigSource {
        val listeners = mutableListOf<(DspConfig) -> Unit>()
        var reportedSampleRate = 0

        override fun addDspListener(listener: (DspConfig) -> Unit) {
            listeners.add(listener)
            listener(config)
        }

        override fun removeDspListener(listener: (DspConfig) -> Unit) {
            listeners.remove(listener)
        }

        override fun reportSampleRate(sampleRate: Int) {
            reportedSampleRate = sampleRate
        }
    }

    private val stereo16 = AudioFormat(44_100, 2, C.ENCODING_PCM_16BIT)

    private fun pcm16(vararg samples: Short): ByteBuffer {
        val buffer = ByteBuffer.allocateDirect(samples.size * 2).order(ByteOrder.nativeOrder())
        samples.forEach { buffer.putShort(it) }
        buffer.flip()
        return buffer
    }

    @Test
    fun `flat profile outputs the same samples as float`() {
        val source = FakeSource(EqProfile().toDspConfig(active = true))
        val processor = LMusicDspProcessor(source, enabled = { true })

        val output = processor.configure(stereo16)
        assertThat(output).isEqualTo(AudioFormat(44_100, 2, C.ENCODING_PCM_FLOAT))
        assertThat(processor.isActive).isTrue()
        processor.flush(AudioProcessor.StreamMetadata.DEFAULT)
        assertThat(source.reportedSampleRate).isEqualTo(44_100)

        val samples = shortArrayOf(0, 8192, -8192, 16384, -16384, 1, -1, 12000)
        val input = pcm16(*samples)
        processor.queueInput(input)
        assertThat(input.hasRemaining()).isFalse()

        val out = processor.output
        assertThat(out.remaining()).isEqualTo(samples.size * 4)
        samples.forEach { sample ->
            assertThat(out.float).isWithin(1e-4f).of(sample / 32768f)
        }
    }

    @Test
    fun `mono input keeps one channel`() {
        val processor = LMusicDspProcessor(FakeSource(EqProfile().toDspConfig(active = true)), enabled = { true })

        val output = processor.configure(AudioFormat(48_000, 1, C.ENCODING_PCM_16BIT))
        assertThat(output).isEqualTo(AudioFormat(48_000, 1, C.ENCODING_PCM_FLOAT))
        processor.flush(AudioProcessor.StreamMetadata.DEFAULT)

        processor.queueInput(pcm16(4096, -4096, 2048))
        val out = processor.output
        assertThat(out.remaining()).isEqualTo(3 * 4)
        assertThat(out.float).isWithin(1e-4f).of(0.125f)
        assertThat(out.float).isWithin(1e-4f).of(-0.125f)
        assertThat(out.float).isWithin(1e-4f).of(0.0625f)
    }

    @Test
    fun `inactive while the equalizer is off`() {
        val processor = LMusicDspProcessor(FakeSource(DspConfig.BYPASS), enabled = { false })

        processor.configure(stereo16)

        assertThat(processor.isActive).isFalse()
    }

    @Test
    fun `inactive for input it cannot process`() {
        val processor = LMusicDspProcessor(FakeSource(DspConfig.BYPASS), enabled = { true })

        processor.configure(AudioFormat(48_000, 2, C.ENCODING_PCM_FLOAT))
        assertThat(processor.isActive).isFalse()

        processor.configure(AudioFormat(48_000, 4, C.ENCODING_PCM_16BIT))
        assertThat(processor.isActive).isFalse()
    }

    @Test
    fun `enabled is read again at each configure`() {
        var enabled = false
        val processor = LMusicDspProcessor(FakeSource(DspConfig.BYPASS), enabled = { enabled })

        processor.configure(stereo16)
        assertThat(processor.isActive).isFalse()

        enabled = true
        processor.configure(stereo16)
        assertThat(processor.isActive).isTrue()
    }

    @Test
    fun `listens for config until released`() {
        val source = FakeSource(DspConfig.BYPASS)
        val processor = LMusicDspProcessor(source, enabled = { true })
        assertThat(source.listeners).hasSize(1)

        processor.release()

        assertThat(source.listeners).isEmpty()
    }
}
