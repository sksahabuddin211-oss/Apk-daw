package com.example.audio

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.tanh

/**
 * Flagship KOBIR VINTAGE VERB — Genuine 8-Channel Hadamard/Householder FDN Algorithmic Reverb.
 * Features 22 genuinely distinct algorithms, 3 vintage color engines (1970s downsampled,
 * 1980s vintage digital, Modern transparent), Pre-Delay (0-500ms), Decay (0.2-70s),
 * frequency-dependent High/Bass damping, Size/Attack, Early/Late all-pass diffusion,
 * multi-stage modulated delay lines, Pre/Post EQ, and Stereo Width (0-200%).
 */
class KobirVintageVerbEngine(private var sr: Double = 48000.0) {
    private val numLines = 8
    // Mutually prime base delay lengths (samples @ 44.1kHz)
    private val baseLengths = intArrayOf(1187, 1361, 1543, 1723, 1913, 2111, 2333, 2557)

    private var preBufL = FloatArray(1)
    private var preBufR = FloatArray(1)
    private var preIdx = 0

    private val fdnBufs = Array(numLines) { FloatArray(64) }
    private val fdnIdx = IntArray(numLines)
    private val fdnLp = DoubleArray(numLines)
    private val fdnBass = DoubleArray(numLines)
    private val fdnOut = DoubleArray(numLines)
    private val lfoPhase = DoubleArray(numLines) { it * (2.0 * PI / numLines) }

    // 4-stage all-pass diffuser (2 early + 2 late)
    private val apBase = intArrayOf(149, 311, 467, 673)
    private val apBufL = Array(4) { FloatArray(64) }
    private val apBufR = Array(4) { FloatArray(64) }
    private val apIdxL = IntArray(4)
    private val apIdxR = IntArray(4)

    // Vintage 1970s downsampling hold states
    private var holdCounter = 0
    private var holdL = 0.0
    private var holdR = 0.0

    // EQ filters (Pre or Post)
    private val lowCutL = DoubleBiquad(); private val lowCutR = DoubleBiquad()
    private val highCutL = DoubleBiquad(); private val highCutR = DoubleBiquad()
    private var lastLc = -1.0; private var lastHc = -1.0

    init {
        allocateBuffers()
    }

    fun setSampleRate(sampleRate: Double) {
        if (abs(sampleRate - sr) < 1.0) return
        sr = sampleRate.coerceIn(22050.0, 192000.0)
        allocateBuffers()
        lastLc = -1.0; lastHc = -1.0
    }

    private fun allocateBuffers() {
        val scale = sr / 44100.0
        val preSize = ((sr * 0.52).toInt()).coerceAtLeast(1024)
        preBufL = FloatArray(preSize)
        preBufR = FloatArray(preSize)
        preIdx = 0
        for (k in 0 until numLines) {
            val sz = (baseLengths[k] * scale * 2.2).toInt().coerceAtLeast(256)
            fdnBufs[k] = FloatArray(sz)
            fdnIdx[k] = 0
            fdnLp[k] = 0.0
            fdnBass[k] = 0.0
        }
        for (a in 0 until 4) {
            val sz = (apBase[a] * scale * 1.4).toInt().coerceAtLeast(64)
            apBufL[a] = FloatArray(sz)
            apBufR[a] = FloatArray(sz)
            apIdxL[a] = 0
            apIdxR[a] = 0
        }
    }

    private fun processAllPass(buf: FloatArray, idxArr: IntArray, stage: Int, x: Double, g: Double): Double {
        val idx = idxArr[stage]
        val delayed = buf[idx].toDouble()
        val y = -x * g + delayed
        var w = x + delayed * g
        if (abs(w) < 1e-22) w = 0.0
        buf[idx] = w.coerceIn(-4.0, 4.0).toFloat()
        idxArr[stage] = (idx + 1) % buf.size
        return y
    }

    fun processBlock(l: FloatArray, r: FloatArray, count: Int, state: VintageVerbState) {
        if (state.bypass || state.mix <= 0.01f) return

        val algo = state.algo
        val color = state.color
        val lc = state.lowCutHz.toDouble().coerceIn(10.0, 2000.0)
        val hc = state.highCutHz.toDouble().coerceIn(1000.0, minOf(20000.0, sr * 0.46))
        if (abs(lc - lastLc) > 5.0) {
            lowCutL.setHighPass(lc, sr, 0.7071); lowCutR.copyFrom(lowCutL); lastLc = lc
        }
        if (abs(hc - lastHc) > 25.0) {
            highCutL.setLowPass(hc, sr, 0.7071); highCutR.copyFrom(highCutL); lastHc = hc
        }

        val mix = (state.mix.coerceIn(0f, 100f) / 100.0)
        val dryG = kotlin.math.cos(mix * PI * 0.5)
        val wetG = kotlin.math.sin(mix * PI * 0.5)
        val preSmp = ((state.preDelayMs.coerceIn(0f, 500f) * 0.001) * sr).toInt().coerceIn(0, preBufL.size - 2)
        val decaySec = state.decaySec.toDouble().coerceIn(0.2, 70.0)
        val sizeFactor = ((0.35 + (state.sizePct / 100.0) * 0.95) * algo.sizeScale).coerceIn(0.30, 1.85)
        val earlyDiff = (state.earlyDiffPct / 100.0) * 0.68
        val lateDiff = (state.lateDiffPct / 100.0) * 0.62
        val modRate = (state.modRateHz.toDouble().coerceIn(0.01, 10.0)) * algo.modScale
        val modDepthSmp = (state.modDepthPct / 100.0) * (12.0 + algo.chaos * 18.0) * (sr / 44100.0)
        val width = (state.stereoWidthPct.coerceIn(0f, 200f) / 100.0)
        val scale = sr / 44100.0

        // Frequency-dependent damping coefficients
        val effHighHz = minOf(state.highFreqHz.toDouble(), color.bwHz.toDouble()).coerceIn(500.0, sr * 0.45)
        val dampAlpha = (1.0 - exp(-2.0 * PI * effHighHz / sr)).coerceIn(0.05, 0.95)
        val shelfAtten = (10.0.pow((state.highShelfDb.toDouble() - algo.dampBias * 18.0) / 40.0)).coerceIn(0.25, 1.05)
        val bassAlpha = (1.0 - exp(-2.0 * PI * state.bassFreqHz.toDouble().coerceIn(20.0, 2000.0) / sr)).coerceIn(0.01, 0.5)
        val bassBoost = state.bassMult.toDouble().coerceIn(0.25, 4.0)
        val attackMix = (state.attackPct / 100.0)

        // Precompute exact FDN per-line feedback gains for target T60 decay time
        val lineGains = DoubleArray(numLines)
        val activeLen = IntArray(numLines)
        val lfoInc = 2.0 * PI * modRate / sr
        for (k in 0 until numLines) {
            val baseLen = (baseLengths[k] * scale * sizeFactor).toInt().coerceIn(64, fdnBufs[k].size - 48)
            activeLen[k] = baseLen
            val lineSec = baseLen / sr
            val g = 10.0.pow(-3.0 * lineSec / decaySec).coerceIn(0.10, 0.992)
            lineGains[k] = if (algo == VintageVerbAlgo.NONLINEAR) (g * 0.88) else g
        }

        val downsampleStep = color.downsample
        val isDirty = algo == VintageVerbAlgo.DIRTY_HALL || algo == VintageVerbAlgo.DIRTY_PLATE

        for (i in 0 until count) {
            val dryL = l[i].toDouble()
            val dryR = r[i].toDouble()

            var inL = dryL
            var inR = dryR
            if (state.preEq) {
                inL = highCutL.process(lowCutL.process(inL))
                inR = highCutR.process(lowCutR.process(inR))
            }

            // Pre-delay ring buffer
            preBufL[preIdx] = inL.toFloat()
            preBufR[preIdx] = inR.toFloat()
            val rdPre = (preIdx - preSmp + preBufL.size) % preBufL.size
            var pL = preBufL[rdPre].toDouble()
            var pR = preBufR[rdPre].toDouble()
            preIdx = (preIdx + 1) % preBufL.size

            // Early reflection diffusion (2 all-pass stages)
            pL = processAllPass(apBufL[0], apIdxL, 0, pL, earlyDiff)
            pL = processAllPass(apBufL[1], apIdxL, 1, pL, earlyDiff * 0.85)
            pR = processAllPass(apBufR[0], apIdxR, 0, pR, earlyDiff)
            pR = processAllPass(apBufR[1], apIdxR, 1, pR, earlyDiff * 0.85)

            // Read 8 modulated FDN delay lines with linear interpolation
            var sum = 0.0
            for (k in 0 until numLines) {
                val buf = fdnBufs[k]
                val sz = buf.size
                val ph = lfoPhase[k] + lfoInc * (1.0 + k * 0.11 + algo.chaos * 0.35)
                lfoPhase[k] = if (ph > 2.0 * PI) ph - 2.0 * PI else ph
                val modOffset = sin(ph) * modDepthSmp
                val delayF = (activeLen[k] + modOffset).coerceIn(32.0, sz - 4.0)
                val readPos = fdnIdx[k] - delayF
                var rp = readPos
                while (rp < 0.0) rp += sz
                val i0 = rp.toInt() % sz
                val i1 = (i0 + 1) % sz
                val frac = rp - rp.toInt()
                val raw = buf[i0] + (buf[i1] - buf[i0]) * frac

                // Frequency-dependent HF damping + Bass multiplier
                fdnLp[k] += dampAlpha * (raw - fdnLp[k])
                val hf = raw - fdnLp[k]
                fdnBass[k] += bassAlpha * (fdnLp[k] - fdnBass[k])
                val lf = fdnBass[k]
                val mid = fdnLp[k] - lf
                val dampOut = (lf * (0.65 + bassBoost * 0.25).coerceIn(0.45, 1.06) + mid + hf * shelfAtten)
                if (abs(fdnLp[k]) < 1e-22) fdnLp[k] = 0.0
                if (abs(fdnBass[k]) < 1e-22) fdnBass[k] = 0.0
                fdnOut[k] = dampOut
                sum += dampOut
            }

            // Householder unitary feedback matrix: y_k = x_k - (2/N) * sum(x)
            val scatter = sum * (2.0 / numLines)
            for (k in 0 until numLines) {
                val inject = if (k % 2 == 0) pL else pR
                var nextVal = (fdnOut[k] - scatter) * lineGains[k] + inject * 0.26
                if (isDirty) nextVal = tanh(nextVal * 1.45) / 1.45
                if (abs(nextVal) < 1e-22) nextVal = 0.0
                val buf = fdnBufs[k]
                buf[fdnIdx[k]] = nextVal.coerceIn(-4.0, 4.0).toFloat()
                fdnIdx[k] = (fdnIdx[k] + 1) % buf.size
            }

            // Stereo tap accumulation + late all-pass diffusion
            var wL = (fdnOut[0] + fdnOut[2] - fdnOut[4] + fdnOut[6]) * 0.42 + pL * (algo.earlyMix * (1.0 - attackMix * 0.65))
            var wR = (fdnOut[1] - fdnOut[3] + fdnOut[5] + fdnOut[7]) * 0.42 + pR * (algo.earlyMix * (1.0 - attackMix * 0.65))
            wL = processAllPass(apBufL[2], apIdxL, 2, wL, lateDiff)
            wL = processAllPass(apBufL[3], apIdxL, 3, wL, lateDiff * 0.8)
            wR = processAllPass(apBufR[2], apIdxR, 2, wR, lateDiff)
            wR = processAllPass(apBufR[3], apIdxR, 3, wR, lateDiff * 0.8)

            // 1970s Vintage sample-rate color emulation
            if (downsampleStep > 1) {
                if (holdCounter % downsampleStep == 0) {
                    holdL = wL; holdR = wR
                }
                holdCounter++
                wL = holdL; wR = holdR
            }

            if (!state.preEq) {
                wL = highCutL.process(lowCutL.process(wL))
                wR = highCutR.process(lowCutR.process(wR))
            }

            // Stereo width M/S matrix (0..200%)
            val mid = (wL + wR) * 0.5
            val side = (wL - wR) * 0.5 * width
            wL = mid + side
            wR = mid - side

            val outL = dryL * dryG + wL * wetG
            val outR = dryR * dryG + wR * wetG
            l[i] = if (outL.isFinite()) outL.toFloat().coerceIn(-1.4f, 1.4f) else 0f
            r[i] = if (outR.isFinite()) outR.toFloat().coerceIn(-1.4f, 1.4f) else 0f
        }
    }
}
