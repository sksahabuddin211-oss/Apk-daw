package com.example.audio

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt

data class DetectedTempoKey(
    val bpm: Float,
    val rootNote: String,
    val isMinor: Boolean,
    val keyConfidence: Float,
    val bpmConfidence: Float
) {
    val keyLabel: String
        get() = "$rootNote ${if (isMinor) "Minor" else "Major"}"

    val shortKeyLabel: String
        get() = "$rootNote${if (isMinor) "m" else ""}"
}

/**
 * Fast, zero-dependency offline BPM & Musical Key/Scale detector.
 * Runs safely on Dispatchers.Default during beat/audio import.
 *
 * - BPM: Energy onset-flux envelope + autocorrelation with octave folding (80..160 BPM preference).
 * - Key: 12-bin harmonic chroma DFT matched against Krumhansl-Schmuckler major/minor profiles.
 */
object BpmKeyDetector {

    private val NOTE_NAMES = arrayOf("C", "C#", "D", "D#", "E", "F", "F#", "G", "G#", "A", "A#", "B")

    // Classic Krumhansl-Schmuckler tonal hierarchy profiles
    private val MAJOR_PROFILE = doubleArrayOf(6.35, 2.23, 3.48, 2.33, 4.38, 4.09, 2.52, 5.19, 2.39, 3.66, 2.29, 2.88)
    private val MINOR_PROFILE = doubleArrayOf(6.33, 2.68, 3.52, 5.38, 2.60, 3.53, 2.54, 4.75, 3.98, 2.69, 3.34, 3.17)

    fun analyze(wav: WavData): DetectedTempoKey {
        val sr = wav.sampleRate.coerceAtLeast(8000)
        val ch = wav.channels.coerceAtLeast(1)
        val totalFrames = wav.frameCount
        if (totalFrames < sr) {
            return DetectedTempoKey(120f, "C", isMinor = false, keyConfidence = 0f, bpmConfidence = 0f)
        }

        // Analyze up to the first 30 seconds for fast mobile responsiveness
        val maxFrames = minOf(totalFrames, sr * 30)
        val samples = wav.samples
        val (bpm, bpmConf) = detectBpm(samples, maxFrames, ch, sr)
        val (rootIdx, isMinor, keyConf) = detectKey(samples, maxFrames, ch, sr)
        return DetectedTempoKey(
            bpm = bpm,
            rootNote = NOTE_NAMES[rootIdx],
            isMinor = isMinor,
            keyConfidence = keyConf,
            bpmConfidence = bpmConf
        )
    }

    private fun detectBpm(samples: FloatArray, frames: Int, ch: Int, sr: Int): Pair<Float, Float> {
        val hop = 512
        val nBlocks = frames / hop
        if (nBlocks < 64) return 120f to 0f

        val flux = FloatArray(nBlocks)
        var prevEnergy = 0f
        for (b in 0 until nBlocks) {
            val start = b * hop
            var e = 0f
            for (i in 0 until hop) {
                val base = (start + i) * ch
                if (base >= samples.size) break
                val s = if (ch >= 2 && base + 1 < samples.size) {
                    (samples[base] + samples[base + 1]) * 0.5f
                } else samples[base]
                e += s * s
            }
            val rms = sqrt(e / hop)
            val d = rms - prevEnergy
            flux[b] = if (d > 0f) d else 0f
            prevEnergy = rms
        }

        // Normalize onset envelope & subtract moving baseline
        var mean = 0f
        for (v in flux) mean += v
        mean /= nBlocks
        for (i in flux.indices) flux[i] = max(0f, flux[i] - mean * 0.5f)

        val blocksPerSec = sr.toFloat() / hop
        val minLag = (blocksPerSec * 60f / 185f).toInt().coerceAtLeast(4)
        val maxLag = (blocksPerSec * 60f / 65f).toInt().coerceAtMost(nBlocks / 2)
        if (maxLag <= minLag) return 120f to 0f

        val corr = FloatArray(maxLag + 2)
        var bestLag = minLag
        var bestScore = -1f
        var sumScore = 0f
        for (lag in minLag..maxLag) {
            var acc = 0f
            val count = nBlocks - lag
            var i = 0
            while (i < count) {
                acc += flux[i] * flux[i + lag]
                i++
            }
            val bpmCandidate = (blocksPerSec * 60f) / lag
            // Subtle musical prior favoring standard song tempos 85..155 BPM
            val prior = if (bpmCandidate in 85f..155f) 1.18f else 0.92f
            val score = (acc / count.coerceAtLeast(1)) * prior
            corr[lag] = score
            sumScore += score
            if (score > bestScore) {
                bestScore = score
                bestLag = lag
            }
        }

        // Parabolic sub-bin interpolation for crisp fractional BPM
        val refinedLag = if (bestLag in (minLag + 1) until maxLag) {
            val l = corr[bestLag - 1]
            val c = corr[bestLag]
            val r = corr[bestLag + 1]
            val denom = l - 2f * c + r
            if (abs(denom) > 1e-7f) bestLag + 0.5f * (l - r) / denom else bestLag.toFloat()
        } else bestLag.toFloat()

        var bpm = (blocksPerSec * 60f) / refinedLag.coerceAtLeast(1f)
        while (bpm < 74f) bpm *= 2f
        while (bpm > 176f) bpm *= 0.5f
        val avgScore = sumScore / (maxLag - minLag + 1).coerceAtLeast(1)
        val conf = if (avgScore > 1e-7f) ((bestScore / avgScore - 1f) / 2.5f).coerceIn(0f, 1f) else 0f
        // Snap lightly to nearest whole BPM when close for tidy studio grid
        val rounded = kotlin.math.round(bpm)
        val finalBpm = if (abs(bpm - rounded) < 0.35f) rounded else (kotlin.math.round(bpm * 2f) / 2f)
        return finalBpm.coerceIn(55f, 200f) to conf
    }

    private fun detectKey(samples: FloatArray, frames: Int, ch: Int, sr: Int): Triple<Int, Boolean, Float> {
        // Sample evenly spaced short windows (zero FFT dependency, fast Goertzel-style chroma projection)
        val window = 2048
        val step = max(window, frames / 16)
        val chroma = DoubleArray(12)
        // Analyze octaves 2..5 (C2=65.4Hz up to B5=987.8Hz)
        val refFreqs = Array(12) { pc ->
            DoubleArray(4) { oct ->
                val midi = (oct + 3) * 12 + pc // C2 = MIDI 36
                440.0 * Math.pow(2.0, (midi - 69) / 12.0)
            }
        }

        var winCount = 0
        var pos = 0
        val winMono = DoubleArray(window)
        while (pos + window <= frames && winCount < 16) {
            var energy = 0.0
            for (i in 0 until window) {
                val base = (pos + i) * ch
                if (base >= samples.size) break
                val s = if (ch >= 2 && base + 1 < samples.size) {
                    (samples[base] + samples[base + 1]) * 0.5
                } else samples[base].toDouble()
                val hann = 0.5 * (1.0 - cos(2.0 * PI * i / window))
                val v = s * hann
                winMono[i] = v
                energy += v * v
            }
            if (energy > 1e-4) {
                for (pc in 0 until 12) {
                    val freqs = refFreqs[pc]
                    for (o in 0 until 4) {
                        val f = freqs[o]
                        if (f >= sr * 0.42) continue
                        val omega = 2.0 * PI * f / sr
                        val cosW = cos(omega)
                        val sinW = sin(omega)
                        var re = 0.0
                        var im = 0.0
                        var cr = 1.0
                        var ci = 0.0
                        // stride by 2 when high sr for speed (Nyquist safe for <= 1kHz!)
                        val stride = if (sr >= 44100) 2 else 1
                        val cStep = if (stride == 2) cos(omega * 2.0) else cosW
                        val sStep = if (stride == 2) sin(omega * 2.0) else sinW
                        var i = 0
                        while (i < window) {
                            val x = winMono[i]
                            re += x * cr
                            im -= x * ci
                            val nr = cr * cStep - ci * sStep
                            ci = cr * sStep + ci * cStep
                            cr = nr
                            i += stride
                        }
                        chroma[pc] += sqrt(re * re + im * im)
                    }
                }
                winCount++
            }
            pos += step
        }

        val maxVal = chroma.maxOrNull() ?: 0.0
        if (maxVal <= 1e-6) return Triple(0, false, 0f)
        for (i in 0 until 12) chroma[i] /= maxVal

        var bestRoot = 0
        var bestMinor = false
        var bestCorr = -2.0
        var secondCorr = -2.0
        for (root in 0 until 12) {
            val majC = correlate(chroma, MAJOR_PROFILE, root)
            if (majC > bestCorr) {
                secondCorr = bestCorr; bestCorr = majC; bestRoot = root; bestMinor = false
            } else if (majC > secondCorr) secondCorr = majC

            val minC = correlate(chroma, MINOR_PROFILE, root)
            if (minC > bestCorr) {
                secondCorr = bestCorr; bestCorr = minC; bestRoot = root; bestMinor = true
            } else if (minC > secondCorr) secondCorr = minC
        }
        val conf = ((bestCorr - secondCorr) * 3.0).toFloat().coerceIn(0f, 1f)
        return Triple(bestRoot, bestMinor, conf)
    }

    private fun correlate(chroma: DoubleArray, profile: DoubleArray, shift: Int): Double {
        var meanC = 0.0
        var meanP = 0.0
        for (i in 0 until 12) {
            meanC += chroma[(i + shift) % 12]
            meanP += profile[i]
        }
        meanC /= 12.0
        meanP /= 12.0
        var num = 0.0
        var dc = 0.0
        var dp = 0.0
        for (i in 0 until 12) {
            val a = chroma[(i + shift) % 12] - meanC
            val b = profile[i] - meanP
            num += a * b
            dc += a * a
            dp += b * b
        }
        val denom = sqrt(dc * dp)
        return if (denom > 1e-9) num / denom else 0.0
    }
}
