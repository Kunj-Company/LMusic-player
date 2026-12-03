package com.twilighty.lmusic.data.service.player

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.AudioProcessor.AudioFormat
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import com.twilighty.lmusic.data.dsp.DspConfig
import com.twilighty.lmusic.data.dsp.DspEngine
import java.nio.ByteBuffer

/** What a [LMusicDspProcessor] needs from the equalizer (implemented by EqualizerController). */
interface DspConfigSource {
    /** Registers [listener] and hands it the current config straight away. Any thread. */
    fun addDspListener(listener: (DspConfig) -> Unit)

    fun removeDspListener(listener: (DspConfig) -> Unit)

    /** Sample rate of the stream a processor has just started on. Called on the playback thread. */
    fun reportSampleRate(sampleRate: Int)
}

/**
 * Runs the equalizer ([DspEngine]) on a player's audio: 16-bit PCM in, float PCM out.
 *
 * It must be the last processor in the chain (see [LMusicAudioProcessorChain]). One instance and
 * one engine per player: filter state cannot be shared between sinks. Call [release] when the
 * player is released so the config source lets go of it.
 *
 * [enabled] is read when a stream is configured. While it is false the processor is inactive and
 * Media3 leaves it out of the pipeline, so playback is exactly as it was without an equalizer.
 */
@UnstableApi
class LMusicDspProcessor(
    private val source: DspConfigSource,
    private val enabled: () -> Boolean,
    private val engine: DspEngine = DspEngine(),
) : BaseAudioProcessor() {

    private val configListener: (DspConfig) -> Unit = { engine.setConfig(it) }
    private var samples = FloatArray(0)
    private var engineSampleRate = 0
    private var engineChannels = 0

    init {
        source.addDspListener(configListener)
    }

    fun release() {
        source.removeDspListener(configListener)
    }

    override fun onConfigure(inputAudioFormat: AudioFormat): AudioFormat {
        // Unsupported input (not 16-bit, or more than two channels that the downmixer left alone)
        // returns NOT_SET, which makes this processor inactive and passes the audio through.
        // Throwing UnhandledAudioFormatException instead would make DefaultAudioSink.configure fail
        // with a ConfigurationException and the track would not play at all.
        val supported = inputAudioFormat.encoding == C.ENCODING_PCM_16BIT &&
            (inputAudioFormat.channelCount == 1 || inputAudioFormat.channelCount == 2)
        if (!supported || !enabled()) return AudioFormat.NOT_SET
        return AudioFormat(inputAudioFormat.sampleRate, inputAudioFormat.channelCount, C.ENCODING_PCM_FLOAT)
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val channels = inputAudioFormat.channelCount
        val frames = inputBuffer.remaining() / (2 * channels)
        val count = frames * channels
        if (count > 0) {
            if (samples.size < count) samples = FloatArray(count)
            val buffer = samples
            for (i in 0 until count) {
                buffer[i] = inputBuffer.short * SHORT_TO_FLOAT
            }
            engine.process(buffer, 0, frames)
            val output = replaceOutputBuffer(count * 4)
            for (i in 0 until count) {
                output.putFloat(buffer[i])
            }
            output.flip()
        }
        // Buffers hold whole frames; anything left over could never be completed, so drop it.
        inputBuffer.position(inputBuffer.limit())
    }

    override fun onFlush(streamMetadata: AudioProcessor.StreamMetadata) {
        if (outputAudioFormat == AudioFormat.NOT_SET) return
        val sampleRate = inputAudioFormat.sampleRate
        val channels = inputAudioFormat.channelCount
        if (sampleRate != engineSampleRate || channels != engineChannels) {
            engine.configure(sampleRate, channels)
            engineSampleRate = sampleRate
            engineChannels = channels
        } else {
            engine.reset()
        }
        source.reportSampleRate(sampleRate)
    }

    override fun onReset() {
        engine.reset()
        engineSampleRate = 0
        engineChannels = 0
    }

    private companion object {
        const val SHORT_TO_FLOAT = 1f / 32768f
    }
}
