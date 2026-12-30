package com.example.audio

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Lightweight 512-point real-time FFT spectrum analyzer for the FabFilter-style EQ overlay.
 * Outputs 48 logarithmically spaced magnitude bins normalized to [0f, 1f] (-60 dB .. 0 dB).
 */
class SpectrumAnalyzer(val binCount: Int = 48) {
    private val fftSize = 512
    private val window = FloatArray(fftSize) { i ->
        (0.5 * (1.0 - cos(2.0 * PI * i / fftSize))).toFloat()
    }
    private val re = DoubleArray(fftSize)
    private val im = DoubleArray(fftSize)
    private val smoothed = FloatArray(binCount)

    fun computeNormalizedBins(samples: FloatArray, count: Int, channels: Int, sampleRate: Float): List<Float> {
        val frames = (count / channels.coerceAtLeast(1)).coerceAtLeast(1)
        re.fill(0.0)
        im.fill(0.0)
        val take = minOf(frames, fftSize)
        val startFrame = (frames - take).coerceAtLeast(0)
        for (i in 0 until take) {
            val base = (startFrame + i) * channels
            val mono = if (channels >= 2 && base + 1 < count) {
                0.5f * (samples[base] + samples[base + 1])
            } else if (base < count) {
                samples[base]
            } else {
                0f
            }
            re[i] = (mono * window[i]).toDouble()
        }

        fftInPlace(re, im)

        val nyquist = (sampleRate * 0.5f).coerceAtLeast(4000f)
        val minLog = ln(30f)
        val maxLog = ln(minOf(18000f, nyquist))
        val half = fftSize / 2
        val out = MutableList(binCount) { 0f }

        for (b in 0 until binCount) {
            val f0 = exp(minLog + (b.toFloat() / binCount) * (maxLog - minLog))
            val f1 = exp(minLog + ((b + 1).toFloat() / binCount) * (maxLog - minLog))
            val k0 = ((f0 / sampleRate) * fftSize).toInt().coerceIn(1, half - 1)
            val k1 = ((f1 / sampleRate) * fftSize).toInt().coerceIn(k0 + 1, half)
            var maxMag = 0.0
            for (k in k0..k1) {
                val m = sqrt(re[k] * re[k] + im[k] * im[k])
                if (m > maxMag) maxMag = m
            }
            val normMag = maxMag / (fftSize * 0.25)
            val db = (20.0 * log10(normMag.coerceAtLeast(1e-5))).toFloat()
            val target = ((db + 58f) / 56f).coerceIn(0f, 1f)
            // Fast attack, smooth studio release ballistics
            smoothed[b] = if (target > smoothed[b]) {
                smoothed[b] * 0.28f + target * 0.72f
            } else {
                smoothed[b] * 0.78f + target * 0.22f
            }
            out[b] = smoothed[b]
        }
        return out
    }

    private fun fftInPlace(re: DoubleArray, im: DoubleArray) {
        val n = re.size
        var j = 0
        for (i in 1 until n) {
            var bit = n shr 1
            while ((j and bit) != 0) {
                j = j xor bit
                bit = bit shr 1
            }
            j = j xor bit
            if (i < j) {
                val tr = re[i]; re[i] = re[j]; re[j] = tr
                val ti = im[i]; im[i] = im[j]; im[j] = ti
            }
        }
        var len = 2
        while (len <= n) {
            val ang = -2.0 * PI / len
            val wlenRe = cos(ang)
            val wlenIm = sin(ang)
            var i = 0
            while (i < n) {
                var wRe = 1.0
                var wIm = 0.0
                for (k in 0 until len / 2) {
                    val uRe = re[i + k]
                    val uIm = im[i + k]
                    val vRe = re[i + k + len / 2] * wRe - im[i + k + len / 2] * wIm
                    val vIm = re[i + k + len / 2] * wIm + im[i + k + len / 2] * wRe
                    re[i + k] = uRe + vRe
                    im[i + k] = uIm + vIm
                    re[i + k + len / 2] = uRe - vRe
                    im[i + k + len / 2] = uIm - vIm
                    val nextRe = wRe * wlenRe - wIm * wlenIm
                    wIm = wRe * wlenIm + wIm * wlenRe
                    wRe = nextRe
                }
                i += len
            }
            len = len shl 1
        }
    }
}

/**
 * Short-term LUFS loudness approximation calibrated for YouTube/Spotify (-14 LUFS) target metering.
 */
class LufsTracker {
    private var meanSq = 0.0

    fun update(rmsLinear: Float, dtSec: Float): Float {
        val alpha = 1.0 - exp((-dtSec / 0.85f).toDouble())
        meanSq += alpha * (rmsLinear.toDouble() * rmsLinear.toDouble() - meanSq)
        // BS.1770 reference offset (-0.691 dB approximation for speech/music stereo sum)
        return (10.0 * log10(max(meanSq, 1e-7)) - 0.691).toFloat().coerceIn(-60f, 3f)
    }

    fun reset() {
        meanSq = 0.0
    }
}
