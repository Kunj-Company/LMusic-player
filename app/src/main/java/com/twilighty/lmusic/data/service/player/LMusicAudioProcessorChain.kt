package com.twilighty.lmusic.data.service.player

import androidx.media3.common.PlaybackParameters
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.AudioProcessorChain
import androidx.media3.common.audio.SonicAudioProcessor
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.audio.SilenceSkippingAudioProcessor

/**
 * The main players' processor chain: the same as `DefaultAudioSink.DefaultAudioProcessorChain`
 * with the equalizer added at the very end.
 *
 * The order matters. Media3 hands this chain 16-bit PCM, and SilenceSkippingAudioProcessor accepts
 * nothing else, so the equalizer (16-bit in, float out) has to come after it and after Sonic. The
 * sink plays whatever encoding the last active processor produces.
 *
 * Each player needs its own chain; processors keep per-stream state.
 */
@UnstableApi
class LMusicAudioProcessorChain(
    val dspProcessor: LMusicDspProcessor,
    private val silenceSkippingProcessor: SilenceSkippingAudioProcessor = SilenceSkippingAudioProcessor(),
    private val sonicProcessor: SonicAudioProcessor = SonicAudioProcessor(),
) : AudioProcessorChain {

    private val processors: Array<AudioProcessor> = arrayOf(
        HiResSampleRateCapAudioProcessor(),
        SurroundDownmixProcessor(),
        silenceSkippingProcessor,
        sonicProcessor,
        dspProcessor,
    )

    override fun getAudioProcessors(): Array<AudioProcessor> = processors

    override fun applyPlaybackParameters(playbackParameters: PlaybackParameters): PlaybackParameters {
        sonicProcessor.setSpeed(playbackParameters.speed)
        sonicProcessor.setPitch(playbackParameters.pitch)
        return playbackParameters
    }

    override fun applySkipSilenceEnabled(skipSilenceEnabled: Boolean): Boolean {
        silenceSkippingProcessor.setEnabled(skipSilenceEnabled)
        return skipSilenceEnabled
    }

    override fun getMediaDuration(playoutDuration: Long): Long =
        if (sonicProcessor.isActive) sonicProcessor.getMediaDuration(playoutDuration) else playoutDuration

    override fun getSkippedOutputFrameCount(): Long = silenceSkippingProcessor.skippedFrames
}
