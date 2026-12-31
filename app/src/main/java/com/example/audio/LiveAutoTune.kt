package com.example.audio

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * Real-time low-latency vocal Auto-Tune / pitch correction processor.
 * Uses normalized autocorrelation pitch tracking (75–680 Hz), musical scale quantization,
 * exponential retune-speed smoothing, and a dual-head Hann-windowed granular pitch shifter.
 */
class LiveAutoTune(private var sampleRate: Float) {

    private val ringSize = 4096
    private val ringMask = ringSize - 1
    private val ringBuf = FloatArray(ringSize)
    private var writePos = 0

    // Pitch analysis hop buffer
    private val analyzeBuf = FloatArray(1024)
    private var analyzeIdx = 0
    private var samplesSinceDetect = 0

    // Dual-head granular pitch shifter state (window ~32 ms)
    private var grainWindow = (sampleRate * 0.032f).toInt().coerceIn(512, 2048)
    private var phase = 0.0
    private var currentRatio = 1.0
    private var targetRatio = 1.0

    @Volatile
    var detectedFreqHz: Float = 0f
        private set

    @Volatile
    var targetNoteLabel: String = "--"
        private set

    fun configure(newSampleRate: Float) {
        if (abs(newSampleRate - sampleRate) < 1f) return
        sampleRate = newSampleRate.coerceAtLeast(8000f)
        grainWindow = (sampleRate * 0.032f).toInt().coerceIn(512, 2048)
        reset()
    }

    fun reset() {
        ringBuf.fill(0f)
        analyzeBuf.fill(0f)
        writePos = 0
        analyzeIdx = 0
        samplesSinceDetect = 0
        phase = 0.0
        currentRatio = 1.0
        targetRatio = 1.0
        detectedFreqHz = 0f
        targetNoteLabel = "--"
    }

    fun processSample(
        input: Float,
        key: Int,
        scale: AutoTuneScale,
        retuneSpeedMs: Float,
        mix: Float
    ): Float {
        val safeIn = if (input.isFinite()) input else 0f
        ringBuf[writePos] = safeIn
        analyzeBuf[analyzeIdx] = safeIn
        analyzeIdx = (analyzeIdx + 1) and 1023
        samplesSinceDetect++

        // Detect vocal pitch every ~512 samples (~10.7 ms at 48 kHz) to keep real-time CPU feather-light
        if (samplesSinceDetect >= 512) {
            samplesSinceDetect = 0
            val pitch = estimatePitchHz()
            if (pitch > 0f) {
                detectedFreqHz = pitch
                val midi = 69.0 + 12.0 * ln(pitch / 440.0) / ln(2.0)
                val quantizedMidi = snapMidiToScale(midi, key, scale)
                val targetFreq = 440.0 * 2.0.pow((quantizedMidi - 69.0) / 12.0)
                val ratio = (targetFreq / pitch).coerceIn(0.75, 1.33)
                targetRatio = ratio
                val noteIdx = ((quantizedMidi % 12) + 12) % 12
                val octave = (quantizedMidi / 12) - 1
                targetNoteLabel = "${NOTE_NAMES[noteIdx]}$octave"
            } else {
                // Relax back to natural pitch on unvoiced consonants / silence
                targetRatio = 1.0
            }
        }

        // Smooth retune speed (0 ms = hard robotic snap, 100 ms = smooth transparent correction)
        val speedSec = (retuneSpeedMs.coerceIn(2f, 150f)) * 0.001f
        val coeff = exp(-1.0 / (speedSec.toDouble() * sampleRate.toDouble()).coerceAtLeast(1.0))
        currentRatio = currentRatio * coeff + targetRatio * (1.0 - coeff)

        // Advance dual-head granular phase
        val phaseInc = (1.0 - currentRatio) / grainWindow
        phase = (phase + phaseInc) % 1.0
        if (phase < 0.0) phase += 1.0
        val phase2 = (phase + 0.5) % 1.0

        val d1 = phase * grainWindow
        val d2 = phase2 * grainWindow

        val w1 = 0.5 * (1.0 - cos(2.0 * PI * phase))
        val w2 = 1.0 - w1

        val s1 = readInterpolated(d1)
        val s2 = readInterpolated(d2)
        val shifted = (s1 * w1 + s2 * w2).toFloat()

        writePos = (writePos + 1) and ringMask
        val wetMix = mix.coerceIn(0f, 1f)
        return input * (1f - wetMix) + shifted * wetMix
    }

    private fun readInterpolated(delaySamples: Double): Float {
        val readPos = writePos - delaySamples
        val i0 = floor(readPos).toInt()
        val frac = (readPos - i0).toFloat()
        val idx0 = i0 and ringMask
        val idx1 = (i0 + 1) and ringMask
        return ringBuf[idx0] * (1f - frac) + ringBuf[idx1] * frac
    }

    private fun estimatePitchHz(): Float {
        val n = 768
        // Check RMS energy first (ignore quiet floor/breath)
        var energy = 0f
        for (i in 0 until n) {
            val idx = (analyzeIdx - n + i + 1024) and 1023
            val s = analyzeBuf[idx]
            energy += s * s
        }
        val rms = kotlin.math.sqrt(energy / n)
        if (rms < 0.018f) return 0f

        val minLag = (sampleRate / 680f).toInt().coerceAtLeast(32)
        val maxLag = (sampleRate / 75f).toInt().coerceAtMost(n / 2)

        var bestLag = 0
        var bestCorr = 0f
        val innerLimit = n - maxLag

        // Stage 1: Coarse lag search (stride 4) — ~4x faster on mobile CPUs
        var lag = minLag
        while (lag <= maxLag) {
            var corr = 0f
            var normA = 0f
            var normB = 0f
            var i = 0
            while (i < innerLimit) {
                val a = analyzeBuf[(analyzeIdx - n + i + 1024) and 1023]
                val b = analyzeBuf[(analyzeIdx - n + i + lag + 1024) and 1023]
                corr += a * b
                normA += a * a
                normB += b * b
                i += 4
            }
            val denom = kotlin.math.sqrt(normA * normB)
            val normCorr = if (denom > 1e-6f) corr / denom else 0f
            if (normCorr > bestCorr) {
                bestCorr = normCorr
                bestLag = lag
            }
            lag += 4
        }

        // Stage 2: Fine 1-sample refinement around coarse winner
        if (bestLag > 0) {
            val fStart = (bestLag - 4).coerceAtLeast(minLag)
            val fEnd = (bestLag + 4).coerceAtMost(maxLag)
            for (fLag in fStart..fEnd) {
                var corr = 0f
                var normA = 0f
                var normB = 0f
                var i = 0
                while (i < innerLimit) {
                    val a = analyzeBuf[(analyzeIdx - n + i + 1024) and 1023]
                    val b = analyzeBuf[(analyzeIdx - n + i + fLag + 1024) and 1023]
                    corr += a * b
                    normA += a * a
                    normB += b * b
                    i += 2
                }
                val denom = kotlin.math.sqrt(normA * normB)
                val normCorr = if (denom > 1e-6f) corr / denom else 0f
                if (normCorr > bestCorr) {
                    bestCorr = normCorr
                    bestLag = fLag
                }
            }
        }

        // Only lock on strongly pitched voiced vowels (prevents glitching on 's'/'t'/noise)
        return if (bestCorr > 0.64f && bestLag > 0) sampleRate / bestLag else 0f
    }

    private fun snapMidiToScale(midi: Double, key: Int, scale: AutoTuneScale): Int {
        val rounded = midi.roundToInt()
        if (scale == AutoTuneScale.CHROMATIC) return rounded

        val baseOctave = (rounded / 12) - 1
        var bestNote = rounded
        var bestDist = 999.0
        for (oct in (baseOctave - 1)..(baseOctave + 1)) {
            for (degree in scale.semitones) {
                val candidate = (oct + 1) * 12 + key + degree
                val dist = abs(midi - candidate)
                if (dist < bestDist) {
                    bestDist = dist
                    bestNote = candidate
                }
            }
        }
        return bestNote
    }
}
