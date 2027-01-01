package com.example.audio

import android.content.Context
import android.net.Uri
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

object WavCodec {

    fun readWav(file: File): WavData {
        FileInputStream(file).use { fis ->
            BufferedInputStream(fis, 65536).use { input ->
                val bytes = input.readBytes()
                return decodeWavBytes(bytes)
            }
        }
    }

    fun readWavFromUri(context: Context, uri: Uri): WavData {
        context.contentResolver.openInputStream(uri)?.use { input ->
            val bytes = input.readBytes()
            return decodeWavBytes(bytes)
        } ?: throw IllegalArgumentException("Could not open selected audio file.")
    }

    fun decodeWavBytes(bytes: ByteArray): WavData {
        require(bytes.size >= 44) { "Invalid WAV file: header too short." }
        val bb = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)

        val riff = String(bytes, 0, 4, Charsets.US_ASCII)
        val wave = String(bytes, 8, 4, Charsets.US_ASCII)
        require(riff == "RIFF" && wave == "WAVE") { "Unsupported file format. Please select a PCM WAV file." }

        var audioFormat = 1
        var channels = 1
        var sampleRate = 44100
        var bitsPerSample = 16
        var dataOffset = -1
        var dataSize = 0

        var pos = 12
        while (pos + 8 <= bytes.size) {
            val chunkId = String(bytes, pos, 4, Charsets.US_ASCII)
            val chunkSize = bb.getInt(pos + 4)
            val chunkDataStart = pos + 8
            if (chunkId == "fmt " && chunkSize >= 16 && chunkDataStart + 16 <= bytes.size) {
                audioFormat = bb.getShort(chunkDataStart).toInt() and 0xFFFF
                channels = bb.getShort(chunkDataStart + 2).toInt() and 0xFFFF
                sampleRate = bb.getInt(chunkDataStart + 4)
                bitsPerSample = bb.getShort(chunkDataStart + 14).toInt() and 0xFFFF
                if (audioFormat == 0xFFFE && chunkSize >= 40 && chunkDataStart + 26 <= bytes.size) {
                    // WAVE_FORMAT_EXTENSIBLE: subformat GUID first 2 bytes
                    audioFormat = bb.getShort(chunkDataStart + 24).toInt() and 0xFFFF
                }
            } else if (chunkId == "data") {
                dataOffset = chunkDataStart
                dataSize = min(max(chunkSize, 0), bytes.size - chunkDataStart)
                break
            }
            pos = chunkDataStart + chunkSize + (chunkSize and 1)
        }

        require(dataOffset >= 0 && dataSize > 0) { "WAV file contains no audio data." }
        require(audioFormat == 1 || audioFormat == 3) { "Only uncompressed PCM or IEEE Float WAV files are supported." }
        require(channels in 1..2) { "Only Mono and Stereo WAV files are supported." }

        val bytesPerSample = bitsPerSample / 8
        require(bytesPerSample in listOf(2, 3, 4)) { "Unsupported bit depth: $bitsPerSample-bit." }
        val sampleCount = dataSize / bytesPerSample
        val samples = FloatArray(sampleCount)

        var idx = dataOffset
        when {
            audioFormat == 3 && bitsPerSample == 32 -> {
                for (i in 0 until sampleCount) {
                    samples[i] = bb.getFloat(idx).coerceIn(-1f, 1f)
                    idx += 4
                }
            }
            bitsPerSample == 16 -> {
                for (i in 0 until sampleCount) {
                    samples[i] = (bb.getShort(idx) / 32768f).coerceIn(-1f, 1f)
                    idx += 2
                }
            }
            bitsPerSample == 24 -> {
                for (i in 0 until sampleCount) {
                    val b0 = bytes[idx].toInt() and 0xFF
                    val b1 = bytes[idx + 1].toInt() and 0xFF
                    val b2 = bytes[idx + 2].toInt() // sign-extended
                    val value = (b2 shl 16) or (b1 shl 8) or b0
                    samples[i] = (value / 8388608f).coerceIn(-1f, 1f)
                    idx += 3
                }
            }
            bitsPerSample == 32 -> {
                for (i in 0 until sampleCount) {
                    samples[i] = (bb.getInt(idx) / 2147483648.0).toFloat().coerceIn(-1f, 1f)
                    idx += 4
                }
            }
        }

        return WavData(
            samples = samples,
            sampleRate = sampleRate,
            channels = channels,
            sourceBitDepth = if (bitsPerSample >= 24) 24 else 16
        )
    }

    // Fast deterministic XorShift32 PRNG for zero-allocation TPDF triangular dithering
    private inline fun nextTpdf(seedRef: IntArray): Float {
        var x = seedRef[0]
        x = x xor (x shl 13)
        x = x xor (x ushr 17)
        x = x xor (x shl 5)
        val u1 = ((x ushr 8) and 0xFFFFFF) / 16777216.0f
        x = x xor (x shl 13)
        x = x xor (x ushr 17)
        x = x xor (x shl 5)
        val u2 = ((x ushr 8) and 0xFFFFFF) / 16777216.0f
        seedRef[0] = x
        return (u1 - u2) // Triangular PDF in [-1, +1] LSB
    }

    fun writeWav(
        file: File,
        wav: WavData,
        bitDepth: BitDepth = BitDepth.PCM_16,
        dither: Boolean = true
    ) {
        file.parentFile?.mkdirs()
        val bytesPerSample = if (bitDepth == BitDepth.PCM_24) 3 else 2
        val dataSize = wav.samples.size * bytesPerSample
        val header = buildWavHeader(
            dataSize = dataSize,
            sampleRate = wav.sampleRate,
            channels = wav.channels,
            bitsPerSample = bitDepth.bits
        )
        val rng = intArrayOf(0x6D2B79F5)
        FileOutputStream(file).use { fos ->
            BufferedOutputStream(fos, 65536).use { out ->
                out.write(header)
                val buffer = ByteArray(16384 * bytesPerSample)
                var outIdx = 0
                for (s in wav.samples) {
                    val safe = if (s.isFinite()) s else 0f
                    val clamped = safe.coerceIn(-1f, 1f)
                    if (bitDepth == BitDepth.PCM_24) {
                        var scaled = clamped * 8388607f
                        // Apply 1 LSB TPDF dither only on non-silent audio so silence remains bit-clean
                        if (dither && abs(clamped) > 1e-7f) {
                            scaled += nextTpdf(rng) * 0.5f
                        }
                        val intVal = scaled.roundToInt().coerceIn(-8388608, 8388607)
                        buffer[outIdx++] = (intVal and 0xFF).toByte()
                        buffer[outIdx++] = ((intVal ushr 8) and 0xFF).toByte()
                        buffer[outIdx++] = ((intVal ushr 16) and 0xFF).toByte()
                    } else {
                        var scaled = clamped * 32767f
                        if (dither && abs(clamped) > 1e-6f) {
                            scaled += nextTpdf(rng) * 0.5f
                        }
                        val shortVal = scaled.roundToInt().coerceIn(-32768, 32767)
                        buffer[outIdx++] = (shortVal and 0xFF).toByte()
                        buffer[outIdx++] = ((shortVal ushr 8) and 0xFF).toByte()
                    }
                    if (outIdx >= buffer.size - 4) {
                        out.write(buffer, 0, outIdx)
                        outIdx = 0
                    }
                }
                if (outIdx > 0) out.write(buffer, 0, outIdx)
            }
        }
    }

    fun encodeWavBytes(
        wav: WavData,
        bitDepth: BitDepth = BitDepth.PCM_16,
        dither: Boolean = true
    ): ByteArray {
        val bytesPerSample = if (bitDepth == BitDepth.PCM_24) 3 else 2
        val dataSize = wav.samples.size * bytesPerSample
        val baos = ByteArrayOutputStream(44 + dataSize)
        baos.write(buildWavHeader(dataSize, wav.sampleRate, wav.channels, bitDepth.bits))
        val rng = intArrayOf(0x6D2B79F5)
        for (s in wav.samples) {
            val safe = if (s.isFinite()) s else 0f
            val clamped = safe.coerceIn(-1f, 1f)
            if (bitDepth == BitDepth.PCM_24) {
                var scaled = clamped * 8388607f
                if (dither && abs(clamped) > 1e-7f) scaled += nextTpdf(rng) * 0.5f
                val intVal = scaled.roundToInt().coerceIn(-8388608, 8388607)
                baos.write(intVal and 0xFF)
                baos.write((intVal ushr 8) and 0xFF)
                baos.write((intVal ushr 16) and 0xFF)
            } else {
                var scaled = clamped * 32767f
                if (dither && abs(clamped) > 1e-6f) scaled += nextTpdf(rng) * 0.5f
                val shortVal = scaled.roundToInt().coerceIn(-32768, 32767)
                baos.write(shortVal and 0xFF)
                baos.write((shortVal ushr 8) and 0xFF)
            }
        }
        return baos.toByteArray()
    }

    fun buildWavHeader(
        dataSize: Int,
        sampleRate: Int,
        channels: Int,
        bitsPerSample: Int
    ): ByteArray {
        val byteRate = sampleRate * channels * (bitsPerSample / 8)
        val blockAlign = channels * (bitsPerSample / 8)
        val bb = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN)
        bb.put("RIFF".toByteArray(Charsets.US_ASCII))
        bb.putInt(36 + dataSize)
        bb.put("WAVE".toByteArray(Charsets.US_ASCII))
        bb.put("fmt ".toByteArray(Charsets.US_ASCII))
        bb.putInt(16) // PCM chunk size
        bb.putShort(1.toShort()) // PCM format
        bb.putShort(channels.toShort())
        bb.putInt(sampleRate)
        bb.putInt(byteRate)
        bb.putShort(blockAlign.toShort())
        bb.putShort(bitsPerSample.toShort())
        bb.put("data".toByteArray(Charsets.US_ASCII))
        bb.putInt(dataSize)
        return bb.array()
    }

    fun patchWavHeader(file: File, sampleRate: Int, channels: Int, bitsPerSample: Int) {
        val fileLen = file.length()
        if (fileLen < 44L) return
        val dataSize = (fileLen - 44L).coerceAtLeast(0L).toInt()
        val header = buildWavHeader(dataSize, sampleRate, channels, bitsPerSample)
        RandomAccessFile(file, "rw").use { raf ->
            raf.seek(0)
            raf.write(header)
        }
    }

    fun convertFormat(wav: WavData, targetSampleRate: Int, targetChannels: Int): WavData {
        var current = wav
        if (current.channels != targetChannels) {
            current = convertChannels(current, targetChannels)
        }
        if (current.sampleRate != targetSampleRate) {
            current = resample(current, targetSampleRate)
        }
        return current
    }

    fun convertChannels(wav: WavData, targetChannels: Int): WavData {
        if (wav.channels == targetChannels) return wav
        val frames = wav.frameCount
        return if (wav.channels == 1 && targetChannels == 2) {
            val out = FloatArray(frames * 2)
            for (i in 0 until frames) {
                val s = wav.samples[i]
                out[i * 2] = s
                out[i * 2 + 1] = s
            }
            WavData(out, wav.sampleRate, 2, wav.sourceBitDepth)
        } else {
            val out = FloatArray(frames)
            for (i in 0 until frames) {
                out[i] = (wav.samples[i * 2] + wav.samples[i * 2 + 1]) * 0.5f
            }
            WavData(out, wav.sampleRate, 1, wav.sourceBitDepth)
        }
    }

    fun resample(wav: WavData, targetSampleRate: Int): WavData {
        if (wav.sampleRate == targetSampleRate || wav.frameCount <= 1) return wav
        val ratio = wav.sampleRate.toDouble() / targetSampleRate.toDouble()
        val lastIdx = wav.frameCount - 1
        val newFrames = (lastIdx / ratio).toInt().coerceAtLeast(1)
        val ch = wav.channels
        val out = FloatArray(newFrames * ch)
        val src = wav.samples
        for (i in 0 until newFrames) {
            val srcPos = i * ratio
            val idx1 = srcPos.toInt().coerceIn(0, lastIdx)
            val idx0 = (idx1 - 1).coerceAtLeast(0)
            val idx2 = (idx1 + 1).coerceAtMost(lastIdx)
            val idx3 = (idx1 + 2).coerceAtMost(lastIdx)
            val t = (srcPos - idx1).toFloat()
            val t2 = t * t
            val t3 = t2 * t
            for (c in 0 until ch) {
                val y0 = src[idx0 * ch + c]
                val y1 = src[idx1 * ch + c]
                val y2 = src[idx2 * ch + c]
                val y3 = src[idx3 * ch + c]
                // 4-point Catmull-Rom cubic interpolation for cleaner highs & lower aliasing
                val a0 = -0.5f * y0 + 1.5f * y1 - 1.5f * y2 + 0.5f * y3
                val a1 = y0 - 2.5f * y1 + 2.0f * y2 - 0.5f * y3
                val a2 = -0.5f * y0 + 0.5f * y2
                val a3 = y1
                val s = a0 * t3 + a1 * t2 + a2 * t + a3
                out[i * ch + c] = if (s.isFinite()) s.coerceIn(-1f, 1f) else 0f
            }
        }
        return WavData(out, targetSampleRate, ch, wav.sourceBitDepth)
    }

    fun extractWaveformBars(samples: FloatArray, barCount: Int = 140): List<Float> {
        if (samples.isEmpty() || barCount <= 0) return emptyList()
        val step = max(1, samples.size / barCount)
        val bars = ArrayList<Float>(barCount)
        var peakGlobal = 0.001f
        for (i in 0 until barCount) {
            val start = i * step
            if (start >= samples.size) break
            val end = min(start + step, samples.size)
            var maxVal = 0f
            for (j in start until end) {
                val a = abs(samples[j])
                if (a > maxVal) maxVal = a
            }
            if (maxVal > peakGlobal) peakGlobal = maxVal
            bars.add(maxVal)
        }
        return bars.map { (it / peakGlobal).coerceIn(0.03f, 1f) }
    }

    fun computeStats(wav: WavData): AudioStats {
        if (wav.samples.isEmpty()) {
            return AudioStats(-60f, -60f, -60f, 0f, 0f)
        }
        var peak = 1e-6f
        var sumSq = 0.0
        for (s in wav.samples) {
            val a = abs(s)
            if (a > peak) peak = a
            sumSq += s.toDouble() * s.toDouble()
        }
        val rms = sqrt(sumSq / wav.samples.size).toFloat().coerceAtLeast(1e-6f)

        // Block RMS distribution to estimate noise floor (10th percentile) and loud level (90th)
        val blockSize = (wav.sampleRate * wav.channels / 20).coerceAtLeast(256) // ~50ms
        val blockRms = ArrayList<Float>()
        var i = 0
        while (i + blockSize <= wav.samples.size) {
            var bSum = 0.0
            for (j in i until i + blockSize) {
                val v = wav.samples[j].toDouble()
                bSum += v * v
            }
            blockRms.add(sqrt(bSum / blockSize).toFloat().coerceAtLeast(1e-6f))
            i += blockSize
        }
        blockRms.sort()
        val noiseFloor = if (blockRms.isNotEmpty()) {
            blockRms[(blockRms.size * 0.10f).toInt().coerceIn(0, blockRms.lastIndex)]
        } else 1e-5f
        val speechLevel = if (blockRms.isNotEmpty()) {
            blockRms[(blockRms.size * 0.90f).toInt().coerceIn(0, blockRms.lastIndex)]
        } else rms

        val peakDb = (20f * log10(peak)).coerceIn(-60f, 0f)
        val rmsDb = (20f * log10(rms)).coerceIn(-60f, 0f)
        val noiseDb = (20f * log10(noiseFloor)).coerceIn(-75f, 0f)
        val speechDb = (20f * log10(speechLevel)).coerceIn(-60f, 0f)
        return AudioStats(
            peakDb = peakDb,
            rmsDb = rmsDb,
            estimatedNoiseFloorDb = noiseDb,
            snrDb = (speechDb - noiseDb).coerceAtLeast(0f),
            dynamicRangeDb = (peakDb - rmsDb).coerceAtLeast(0f)
        )
    }

    fun amplitudeToDb(amplitude: Float): Float {
        return (20f * log10(max(amplitude, 1e-5f))).coerceIn(-60f, 6f)
    }
}
