package com.example.audio

import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import java.io.ByteArrayOutputStream
import java.nio.ByteOrder
import kotlin.math.min

/**
 * Decodes WAV, MP3, M4A, AAC, OGG, or FLAC audio files from a SAF Uri into normalized float WavData
 * using Android's native MediaExtractor + MediaCodec APIs (zero extra libraries, zero storage permissions).
 */
object AudioFileDecoder {

    fun decodeFromUri(context: Context, uri: Uri, maxDurationSec: Int = 600): WavData {
        // Fast path for lossless WAV files
        val mime = runCatching { context.contentResolver.getType(uri) }.getOrNull().orEmpty()
        if (mime.contains("wav", ignoreCase = true)) {
            runCatching { return WavCodec.readWavFromUri(context, uri) }
        }

        val extractor = MediaExtractor()
        val pfd = context.contentResolver.openFileDescriptor(uri, "r")
            ?: throw IllegalStateException("Could not open selected audio file")
        try {
            extractor.setDataSource(pfd.fileDescriptor)
            var trackIndex = -1
            var trackFormat: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val fmt = extractor.getTrackFormat(i)
                val trackMime = fmt.getString(MediaFormat.KEY_MIME).orEmpty()
                if (trackMime.startsWith("audio/")) {
                    trackIndex = i
                    trackFormat = fmt
                    break
                }
            }
            if (trackIndex < 0 || trackFormat == null) {
                throw IllegalArgumentException("No audio track found in selected file")
            }

            extractor.selectTrack(trackIndex)
            val trackMime = trackFormat.getString(MediaFormat.KEY_MIME).orEmpty()
            var sampleRate = trackFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            var channels = trackFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceIn(1, 2)

            val codec = MediaCodec.createDecoderByType(trackMime)
            codec.configure(trackFormat, null, null, 0)
            codec.start()

            val maxSamples = sampleRate * channels * maxDurationSec
            val pcmOut = ByteArrayOutputStream(256 * 1024)
            val bufferInfo = MediaCodec.BufferInfo()
            var sawInputEos = false
            var sawOutputEos = false

            try {
                while (!sawOutputEos && pcmOut.size() / 2 < maxSamples) {
                    if (!sawInputEos) {
                        val inIdx = codec.dequeueInputBuffer(10_000)
                        if (inIdx >= 0) {
                            val inBuf = codec.getInputBuffer(inIdx)
                            if (inBuf != null) {
                                val sampleSize = extractor.readSampleData(inBuf, 0)
                                if (sampleSize < 0) {
                                    codec.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                    sawInputEos = true
                                } else {
                                    codec.queueInputBuffer(inIdx, 0, sampleSize, extractor.sampleTime, 0)
                                    extractor.advance()
                                }
                            }
                        }
                    }

                    val outIdx = codec.dequeueOutputBuffer(bufferInfo, 10_000)
                    when {
                        outIdx >= 0 -> {
                            val outBuf = codec.getOutputBuffer(outIdx)
                            if (outBuf != null && bufferInfo.size > 0) {
                                outBuf.position(bufferInfo.offset)
                                outBuf.limit(bufferInfo.offset + bufferInfo.size)
                                val chunk = ByteArray(bufferInfo.size)
                                outBuf.get(chunk)
                                pcmOut.write(chunk)
                            }
                            codec.releaseOutputBuffer(outIdx, false)
                            if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                                sawOutputEos = true
                            }
                        }
                        outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                            val newFmt = codec.outputFormat
                            if (newFmt.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                                sampleRate = newFmt.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                            }
                            if (newFmt.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                                channels = newFmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceIn(1, 2)
                            }
                        }
                    }
                }
            } finally {
                runCatching { codec.stop() }
                codec.release()
            }

            val bytes = pcmOut.toByteArray()
            val sampleCount = bytes.size / 2
            val bb = java.nio.ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
            val floats = FloatArray(sampleCount) {
                bb.short / 32768f
            }
            return WavData(floats, sampleRate, channels, sourceBitDepth = 16)
        } finally {
            extractor.release()
            runCatching { pfd.close() }
        }
    }

    /**
     * Resample and convert channel count cleanly so Voice & Music align sample-accurately in Mix Studio.
     */
    fun resampleToStereo(src: WavData, targetSampleRate: Int): WavData {
        val outFrames = ((src.frameCount.toLong() * targetSampleRate) / src.sampleRate.coerceAtLeast(1)).toInt()
            .coerceAtLeast(1)
        val ratio = src.sampleRate.toDouble() / targetSampleRate.toDouble()
        val out = FloatArray(outFrames * 2)
        val srcFrames = src.frameCount
        val srcCh = src.channels

        for (f in 0 until outFrames) {
            val pos = f * ratio
            val i0 = pos.toInt().coerceIn(0, srcFrames - 1)
            val i1 = min(i0 + 1, srcFrames - 1)
            val frac = (pos - i0).toFloat()

            val l0 = src.samples[i0 * srcCh]
            val l1 = src.samples[i1 * srcCh]
            val left = l0 * (1f - frac) + l1 * frac

            val right = if (srcCh >= 2) {
                val r0 = src.samples[i0 * srcCh + 1]
                val r1 = src.samples[i1 * srcCh + 1]
                r0 * (1f - frac) + r1 * frac
            } else {
                left
            }
            out[f * 2] = left
            out[f * 2 + 1] = right
        }
        return WavData(out, targetSampleRate, channels = 2, sourceBitDepth = src.sourceBitDepth)
    }
}
