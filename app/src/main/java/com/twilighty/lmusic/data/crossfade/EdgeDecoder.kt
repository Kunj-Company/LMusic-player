package com.twilighty.lmusic.data.crossfade

import android.content.Context
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import java.io.File
import java.nio.ByteOrder

/**
 * Decodes only the first and last seconds of a local audio file (MediaExtractor + MediaCodec)
 * into loudness envelopes for [EdgeAnalyzer]. Blocking: call off the main thread.
 */
class EdgeDecoder(private val context: Context) {

    class DecodeException(message: String) : Exception(message)

    /** [headDb] starts at 0; [tailDb] ends at the end of the file. Either is null when it could not be read. */
    class Envelopes(val headDb: FloatArray?, val tailDb: FloatArray?)

    /**
     * @param source an absolute path, or a file:// or content:// URI
     * @throws Exception when the file cannot be opened or decoded (DRM, unsupported codec, missing)
     */
    fun decode(source: String, durationHintMs: Long, isCancelled: () -> Boolean): Envelopes {
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        try {
            setDataSource(extractor, source)
            val trackIndex = (0 until extractor.trackCount).firstOrNull { i ->
                extractor.getTrackFormat(i).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true
            } ?: throw DecodeException("No audio track")
            extractor.selectTrack(trackIndex)
            val format = extractor.getTrackFormat(trackIndex)
            val mime = format.getString(MediaFormat.KEY_MIME) ?: throw DecodeException("No mime")
            val durationUs = if (format.containsKey(MediaFormat.KEY_DURATION)) {
                format.getLong(MediaFormat.KEY_DURATION)
            } else {
                durationHintMs * 1000L
            }

            val decoder = MediaCodec.createDecoderByType(mime)
            codec = decoder
            decoder.configure(format, null, null, 0)
            decoder.start()

            extractor.seekTo(0L, MediaExtractor.SEEK_TO_CLOSEST_SYNC)
            val head = decodePass(extractor, decoder, format, HEAD_MS, isCancelled)
            if (isCancelled()) return Envelopes(null, null)

            var tailDb: FloatArray? = null
            if (durationUs > 0L) {
                decoder.flush()
                extractor.seekTo((durationUs - TAIL_MS * 1000L).coerceAtLeast(0L), MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
                val tail = decodePass(extractor, decoder, format, Long.MAX_VALUE, isCancelled)
                // Ending times count back from the end of the file, so the end must have been reached.
                if (tail.reachedEnd) tailDb = tail.db
            }
            return Envelopes(headDb = head.db.takeIf { it.isNotEmpty() }, tailDb = tailDb?.takeIf { it.isNotEmpty() })
        } finally {
            try { codec?.stop() } catch (_: Throwable) {}
            try { codec?.release() } catch (_: Throwable) {}
            try { extractor.release() } catch (_: Throwable) {}
        }
    }

    private fun setDataSource(extractor: MediaExtractor, source: String) {
        when {
            source.startsWith("content://") -> extractor.setDataSource(context, Uri.parse(source), null)
            source.startsWith("file://") -> extractor.setDataSource(Uri.parse(source).path ?: throw DecodeException("Bad path"))
            source.startsWith("/") && File(source).canRead() -> extractor.setDataSource(source)
            else -> throw DecodeException("Not a local file")
        }
    }

    private class Pass(val db: FloatArray, val reachedEnd: Boolean)

    /** Decodes from the extractor's position for [limitMs] of audio, or to the end of the file. */
    private fun decodePass(
        extractor: MediaExtractor,
        decoder: MediaCodec,
        inputFormat: MediaFormat,
        limitMs: Long,
        isCancelled: () -> Boolean,
    ): Pass {
        val info = MediaCodec.BufferInfo()
        var sampleRate = inputFormat.getIntegerOr(MediaFormat.KEY_SAMPLE_RATE, 44_100)
        var channels = inputFormat.getIntegerOr(MediaFormat.KEY_CHANNEL_COUNT, 2)
        var isFloat = false
        var outputFormatKnown = false

        var envelope: RmsEnvelopeBuilder? = null
        var shorts = ShortArray(0)
        var floats = FloatArray(0)
        val limitWindows = if (limitMs == Long.MAX_VALUE) Int.MAX_VALUE else (limitMs / EdgeAnalyzer.WINDOW_MS).toInt()

        var inputDone = false
        var reachedEnd = false
        val deadline = System.nanoTime() + MAX_PASS_NANOS

        while (true) {
            if (isCancelled() || System.nanoTime() > deadline) break
            if (!inputDone) {
                val inIndex = decoder.dequeueInputBuffer(TIMEOUT_US)
                if (inIndex >= 0) {
                    val buffer = decoder.getInputBuffer(inIndex)
                    val size = if (buffer != null) extractor.readSampleData(buffer, 0) else -1
                    if (size < 0) {
                        decoder.queueInputBuffer(inIndex, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                        inputDone = true
                    } else {
                        decoder.queueInputBuffer(inIndex, 0, size, extractor.sampleTime, 0)
                        extractor.advance()
                    }
                }
            }

            val outIndex = decoder.dequeueOutputBuffer(info, TIMEOUT_US)
            if (outIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED || (outIndex >= 0 && !outputFormatKnown)) {
                val f = if (outIndex >= 0) decoder.getOutputFormat(outIndex) else decoder.outputFormat
                sampleRate = f.getIntegerOr(MediaFormat.KEY_SAMPLE_RATE, sampleRate)
                channels = f.getIntegerOr(MediaFormat.KEY_CHANNEL_COUNT, channels)
                isFloat = f.getIntegerOr(MediaFormat.KEY_PCM_ENCODING, AudioFormat.ENCODING_PCM_16BIT) ==
                    AudioFormat.ENCODING_PCM_FLOAT
                outputFormatKnown = true
            }
            if (outIndex < 0) continue

            var builder = envelope
            if (builder == null) {
                builder = RmsEnvelopeBuilder(sampleRate.coerceAtLeast(1))
                envelope = builder
            }
            if (info.size > 0) {
                val out = decoder.getOutputBuffer(outIndex)
                if (out != null) {
                    out.position(info.offset)
                    out.limit(info.offset + info.size)
                    out.order(ByteOrder.nativeOrder())
                    if (isFloat) {
                        val fb = out.asFloatBuffer()
                        val n = fb.remaining()
                        if (floats.size < n) floats = FloatArray(n)
                        fb.get(floats, 0, n)
                        builder.addInterleaved(floats, n, channels)
                    } else {
                        val sb = out.asShortBuffer()
                        val n = sb.remaining()
                        if (shorts.size < n) shorts = ShortArray(n)
                        sb.get(shorts, 0, n)
                        builder.addInterleaved(shorts, n, channels)
                    }
                }
            }
            val endOfStream = (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0
            decoder.releaseOutputBuffer(outIndex, false)
            if (endOfStream) {
                reachedEnd = true
                break
            }
            if (builder.windowCount >= limitWindows) break
        }
        return Pass(envelope?.build() ?: FloatArray(0), reachedEnd)
    }

    private fun MediaFormat.getIntegerOr(key: String, default: Int): Int =
        if (containsKey(key)) try { getInteger(key) } catch (_: Exception) { default } else default

    companion object {
        /** How much of the start is read. */
        const val HEAD_MS = 12_000L
        /** How much of the end is read. */
        const val TAIL_MS = 20_000L
        private const val TIMEOUT_US = 10_000L
        private const val MAX_PASS_NANOS = 10_000_000_000L // 10 s per pass
    }
}
