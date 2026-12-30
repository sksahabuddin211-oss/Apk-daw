package com.example.audio

import de.sciss.jump3r.lowlevel.LameEncoder
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import javax.sound.sampled.AudioFormat

/**
 * Real MP3 encoder powered by Jump3r (pure-Java LAME port).
 * Encodes normalized PCM float audio directly into valid MPEG-1 Layer III (.mp3) files.
 */
object Mp3Encoder {

    fun encodeToFile(
        wav: WavData,
        outputFile: File,
        bitrateKbps: Int = 256
    ) {
        outputFile.parentFile?.mkdirs()
        // Convert float samples to 16-bit little-endian PCM bytes required by Jump3r
        val pcmBytes = ByteArray(wav.samples.size * 2)
        val bb = ByteBuffer.wrap(pcmBytes).order(ByteOrder.LITTLE_ENDIAN)
        for (s in wav.samples) {
            val shortVal = (s.coerceIn(-1f, 1f) * 32767f).toInt().coerceIn(-32768, 32767).toShort()
            bb.putShort(shortVal)
        }

        val supportedRate = when (wav.sampleRate) {
            8000, 11025, 12000, 16000, 22050, 24000, 32000, 44100, 48000 -> wav.sampleRate
            else -> 44100
        }
        val finalPcm = if (supportedRate != wav.sampleRate) {
            val resampled = WavCodec.resample(wav, supportedRate)
            ByteArray(resampled.samples.size * 2).also { arr ->
                val buf = ByteBuffer.wrap(arr).order(ByteOrder.LITTLE_ENDIAN)
                for (s in resampled.samples) {
                    buf.putShort((s.coerceIn(-1f, 1f) * 32767f).toInt().coerceIn(-32768, 32767).toShort())
                }
            }
        } else {
            pcmBytes
        }

        val audioFormat = AudioFormat(
            supportedRate.toFloat(),
            16,
            wav.channels,
            true,
            false
        )

        val encoder = LameEncoder(
            audioFormat,
            bitrateKbps,
            if (wav.channels == 2) LameEncoder.CHANNEL_MODE_STEREO else LameEncoder.CHANNEL_MODE_MONO,
            LameEncoder.QUALITY_HIGH,
            false
        )

        val mp3Stream = ByteArrayOutputStream(finalPcm.size / 4)
        val outBuf = ByteArray(encoder.getMP3BufferSize().coerceAtLeast(8192))
        var offset = 0
        val chunkSize = encoder.getPCMBufferSize().coerceAtLeast(4096)

        try {
            while (offset < finalPcm.size) {
                val len = (finalPcm.size - offset).coerceAtMost(chunkSize)
                val encoded = encoder.encodeBuffer(finalPcm, offset, len, outBuf)
                if (encoded > 0) {
                    mp3Stream.write(outBuf, 0, encoded)
                }
                offset += len
            }
            val flushed = encoder.encodeFinish(outBuf)
            if (flushed > 0) {
                mp3Stream.write(outBuf, 0, flushed)
            }
        } finally {
            encoder.close()
        }

        FileOutputStream(outputFile).use { fos ->
            mp3Stream.writeTo(fos)
        }
    }
}
