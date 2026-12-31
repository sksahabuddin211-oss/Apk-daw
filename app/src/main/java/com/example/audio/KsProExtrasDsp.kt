package com.example.audio

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.tanh

/**
 * High-precision real-time DSP engine for 6 additional studio plugins:
 * 1. 3-Band Multiband Compressor (250 Hz / 3.2 kHz crossover)
 * 2. Transient Shaper (1ms fast / 40ms slow envelope delta designer)
 * 3. Analog Soft Clipper (continuous 2-stage diode/tube saturation)
 * 4. Vocal Chorus / Doubler (quadrature LFO-modulated stereo micro-delay)
 * 5. Shimmer FDN Reverb (4-line Householder FDN + dual-head +1 octave pitch shifter)
 * 6. Vox Channel Strip (SSL-style HPF + optical comp + air shelf + warmth)
 *
 * Zero heap allocations per block, denormal-flushed, finite-guarded for glitch-free mobile playback.
 */
internal class KsProExtrasState(val type: DawPluginType, private val sr: Float) {

    // 1. 3-Band Multiband Compressor crossover & envelopes
    private val isMb = type == DawPluginType.KS_MULTIBAND
    private val mbLpLowL = Biquad.lowPass(250f, sr, 0.707f)
    private val mbLpLowR = Biquad.lowPass(250f, sr, 0.707f)
    private val mbHpHighL = Biquad.highPass(3200f, sr, 0.707f)
    private val mbHpHighR = Biquad.highPass(3200f, sr, 0.707f)
    private val mbEnv = FloatArray(3)
    private val mbGain = FloatArray(3) { 1f }

    // 2. Transient Shaper dual envelopes
    private var trEnvFast = 0f
    private var trEnvSlow = 0f
    private var trSmoothG = 1f

    // 3. Soft Clipper continuous boundary state
    private var clipPrevL = 0f
    private var clipPrevR = 0f

    // 4. Vocal Doubler / Chorus stereo delay buffers
    private val dblBufSize = (sr * 0.08f).toInt().coerceAtLeast(512)
    private val dblBufL = FloatArray(if (type == DawPluginType.KS_DOUBLER) dblBufSize else 0)
    private val dblBufR = FloatArray(if (type == DawPluginType.KS_DOUBLER) dblBufSize else 0)
    private var dblWrite = 0
    private var dblPhase = 0.0
    private var dblLpL = 0f
    private var dblLpR = 0f

    // 5. Shimmer FDN Reverb (4 prime-length lines + unitary Householder mix + +1 octave shifter)
    private val isShim = type == DawPluginType.KS_SHIMMER
    private val fdnScale = sr / 44100f
    private val shimBuf = if (isShim) {
        intArrayOf(1133, 1453, 1787, 2111).map { FloatArray((it * fdnScale).toInt().coerceAtLeast(64)) }
    } else emptyList()
    private val shimIdx = IntArray(4)
    private val shimLp = FloatArray(4)
    private val shimNodes = FloatArray(4)
    private val octSize = (sr * 0.045f).toInt().coerceAtLeast(512)
    private val octBuf = FloatArray(if (isShim) octSize else 0)
    private var octWrite = 0
    private var octPhase = 0.0
    private val shimHpL = Biquad.highPass(180f, sr, 0.707f)
    private val shimHpR = Biquad.highPass(180f, sr, 0.707f)

    // 6. Vox Channel Strip (HPF + Optical Comp + Air Shelf + Warmth)
    private val stripHpL = Biquad.highPass(80f, sr, 0.707f)
    private val stripHpR = Biquad.highPass(80f, sr, 0.707f)
    private val stripAirL = Biquad.highShelf(8500f, 0f, sr)
    private val stripAirR = Biquad.highShelf(8500f, 0f, sr)
    private var stripLastHp = 80f
    private var stripLastAir = 0f
    private var stripEnv = 0f
    private var stripGain = 1f

    private fun flushDenorm(x: Float): Float = if (abs(x) < 1e-20f) 0f else x
    private fun safeClamp(x: Float, lim: Float = 1.15f): Float = if (x.isFinite()) x.coerceIn(-lim, lim) else 0f

    fun processBlock(l: FloatArray, r: FloatArray, count: Int, p: DawFxPlugin): Float {
        return when (type) {
            DawPluginType.KS_MULTIBAND -> processMultiband(l, r, count, p)
            DawPluginType.KS_TRANSIENT -> processTransient(l, r, count, p)
            DawPluginType.KS_SOFT_CLIP -> processSoftClip(l, r, count, p)
            DawPluginType.KS_DOUBLER -> processDoubler(l, r, count, p)
            DawPluginType.KS_SHIMMER -> processShimmer(l, r, count, p)
            DawPluginType.KS_VOX_STRIP -> processVoxStrip(l, r, count, p)
            else -> 0f
        }
    }

    /** 1. 3-Band Multiband Compressor: Low (<250 Hz), Mid (250 Hz–3.2 kHz), High (>3.2 kHz). */
    private fun processMultiband(l: FloatArray, r: FloatArray, n: Int, p: DawFxPlugin): Float {
        if (!isMb) return 0f
        val threshLow = -6f - p.ksParamA.coerceIn(0f, 1f) * 30f
        val threshMid = -6f - p.ksParamB.coerceIn(0f, 1f) * 30f
        val threshHigh = -8f - p.ksParamC.coerceIn(0f, 1f) * 28f
        val makeup = DspEngine.dbToLinear((p.ksParamD.coerceIn(0f, 1f) - 0.35f) * 12f)
        val attLow = exp(-1f / (0.015f * sr))
        val relLow = exp(-1f / (0.140f * sr))
        val attMid = exp(-1f / (0.008f * sr))
        val relMid = exp(-1f / (0.090f * sr))
        val attHi = exp(-1f / (0.004f * sr))
        val relHi = exp(-1f / (0.065f * sr))
        var worstGr = 0f

        for (i in 0 until n) {
            val xL = l[i]
            val xR = r[i]
            val lowL = flushDenorm(mbLpLowL.process(xL))
            val lowR = flushDenorm(mbLpLowR.process(xR))
            val hiL = flushDenorm(mbHpHighL.process(xL))
            val hiR = flushDenorm(mbHpHighR.process(xR))
            val midL = xL - lowL - hiL
            val midR = xR - lowR - hiR

            val g0 = stepBandComp(0, max(abs(lowL), abs(lowR)), threshLow, 3.5f, attLow, relLow)
            val g1 = stepBandComp(1, max(abs(midL), abs(midR)), threshMid, 3.2f, attMid, relMid)
            val g2 = stepBandComp(2, max(abs(hiL), abs(hiR)), threshHigh, 4.0f, attHi, relHi)
            val grMin = minOf(g0, g1, g2)
            if (grMin < worstGr) worstGr = grMin

            val outL = (lowL * mbGain[0] + midL * mbGain[1] + hiL * mbGain[2]) * makeup
            val outR = (lowR * mbGain[0] + midR * mbGain[1] + hiR * mbGain[2]) * makeup
            l[i] = safeClamp(tanh(outL * 1.02f) * 0.99f)
            r[i] = safeClamp(tanh(outR * 1.02f) * 0.99f)
        }
        return worstGr
    }

    private fun stepBandComp(band: Int, pk: Float, threshDb: Float, ratio: Float, att: Float, rel: Float): Float {
        val env = flushDenorm(if (pk > mbEnv[band]) att * mbEnv[band] + (1f - att) * pk else rel * mbEnv[band] + (1f - rel) * pk)
        mbEnv[band] = env
        val lvlDb = 20f * log10(max(env, 1e-5f))
        val over = lvlDb - threshDb
        val grDb = if (over <= -3f) 0f
        else if (over < 3f) {
            val x = over + 3f
            -((x * x) / 12f) * (1f - 1f / ratio)
        } else {
            -over * (1f - 1f / ratio)
        }
        val target = DspEngine.dbToLinear(grDb)
        mbGain[band] += (target - mbGain[band]) * 0.14f
        return grDb
    }

    /** 2. Dual-Envelope Transient Shaper (1ms fast / 40ms slow difference detector). */
    private fun processTransient(l: FloatArray, r: FloatArray, n: Int, p: DawFxPlugin): Float {
        val atkParam = (p.ksParamA.coerceIn(0f, 1f) - 0.5f) * 2f // -1..+1
        val susParam = (p.ksParamB.coerceIn(0f, 1f) - 0.5f) * 2f // -1..+1
        val outGain = DspEngine.dbToLinear((p.ksParamD.coerceIn(0f, 1f) - 0.5f) * 10f)
        val cFast = exp(-1f / (0.0012f * sr))
        val cSlow = exp(-1f / (0.040f * sr))
        var worstGr = 0f

        for (i in 0 until n) {
            val pk = max(abs(l[i]), abs(r[i]))
            trEnvFast = flushDenorm(cFast * trEnvFast + (1f - cFast) * pk)
            trEnvSlow = flushDenorm(cSlow * trEnvSlow + (1f - cSlow) * pk)
            val diff = trEnvFast - trEnvSlow
            var desired = 1f
            if (diff > 0f) {
                desired += atkParam * (diff * 7.5f)
            } else {
                desired += susParam * (trEnvSlow * 3.8f)
            }
            desired = desired.coerceIn(0.20f, 2.60f)
            trSmoothG += (desired - trSmoothG) * 0.16f
            val grDb = (20f * log10(max(trSmoothG, 1e-3f))).coerceAtMost(0f)
            if (grDb < worstGr) worstGr = grDb
            val g = trSmoothG * outGain
            l[i] = safeClamp(tanh(l[i] * g * 1.02f) * 0.99f)
            r[i] = safeClamp(tanh(r[i] * g * 1.02f) * 0.99f)
        }
        return worstGr
    }

    /** 3. Analog Diode / Tube Soft Clipper with continuous boundary interpolation. */
    private fun processSoftClip(l: FloatArray, r: FloatArray, n: Int, p: DawFxPlugin): Float {
        val drive = 1f + p.ksParamA.coerceIn(0f, 1f) * 5.2f
        val ceil = DspEngine.dbToLinear(-8f + p.ksParamB.coerceIn(0f, 1f) * 7.8f)
        val mix = p.ksParamD.coerceIn(0f, 1f)
        val norm = tanh(drive).coerceAtLeast(0.15f)
        var prevL = clipPrevL
        var prevR = clipPrevR
        var maxSat = 0f

        for (i in 0 until n) {
            val dL = l[i]
            val dR = r[i]
            val mL = (prevL + dL) * 0.5f
            val mR = (prevR + dR) * 0.5f
            prevL = dL; prevR = dR
            val satL = 0.5f * (tanh(mL * drive) + tanh(dL * drive)) / norm * ceil
            val satR = 0.5f * (tanh(mR * drive) + tanh(dR * drive)) / norm * ceil
            val diff = max(abs(dL - satL), abs(dR - satR))
            if (diff > maxSat) maxSat = diff
            l[i] = safeClamp(dL * (1f - mix) + satL * mix)
            r[i] = safeClamp(dR * (1f - mix) + satR * mix)
        }
        clipPrevL = prevL; clipPrevR = prevR
        return (-maxSat * 12f).coerceIn(-18f, 0f)
    }

    /** 4. Vocal Chorus / Doubler — Quadrature LFO-modulated stereo micro-delay. */
    private fun processDoubler(l: FloatArray, r: FloatArray, n: Int, p: DawFxPlugin): Float {
        if (dblBufL.isEmpty()) return 0f
        val depthMs = 0.8f + p.ksParamA.coerceIn(0f, 1f) * 6.5f
        val rateHz = 0.25f + p.ksParamB.coerceIn(0f, 1f) * 3.8f
        val baseMs = 12f + p.ksParamC.coerceIn(0f, 1f) * 18f
        val mix = p.ksParamD.coerceIn(0f, 1f)
        val phaseInc = (2.0 * PI * rateHz) / sr

        for (i in 0 until n) {
            val inL = l[i]
            val inR = r[i]
            dblBufL[dblWrite] = safeClamp(inL, 2f)
            dblBufR[dblWrite] = safeClamp(inR, 2f)

            val lfoL = sin(dblPhase).toFloat()
            val lfoR = cos(dblPhase).toFloat() // 90 deg quadrature stereo spread
            dblPhase = (dblPhase + phaseInc) % (2.0 * PI)

            val dSmpL = ((baseMs + lfoL * depthMs) * 0.001f * sr).coerceIn(4f, (dblBufSize - 3).toFloat())
            val dSmpR = ((baseMs + lfoR * depthMs) * 0.001f * sr).coerceIn(4f, (dblBufSize - 3).toFloat())

            val wetL = readDelayLinear(dblBufL, dblWrite, dSmpL)
            val wetR = readDelayLinear(dblBufR, dblWrite, dSmpR)
            // Gentle LP warmth removes metallic chorus fizz
            dblLpL = flushDenorm(dblLpL + 0.42f * (wetL - dblLpL))
            dblLpR = flushDenorm(dblLpR + 0.42f * (wetR - dblLpR))

            dblWrite = (dblWrite + 1) % dblBufSize
            l[i] = safeClamp(inL * (1f - mix * 0.35f) + dblLpR * mix * 0.72f)
            r[i] = safeClamp(inR * (1f - mix * 0.35f) + dblLpL * mix * 0.72f)
        }
        return 0f
    }

    private fun readDelayLinear(buf: FloatArray, writeIdx: Int, delaySamples: Float): Float {
        val sz = buf.size
        var pos = writeIdx - delaySamples
        while (pos < 0f) pos += sz
        val i0 = pos.toInt() % sz
        val i1 = (i0 + 1) % sz
        val frac = pos - pos.toInt()
        return buf[i0] + (buf[i1] - buf[i0]) * frac
    }

    /** 5. Shimmer FDN Reverb — 4-line Householder FDN + dual-head +1 octave pitch shifter. */
    private fun processShimmer(l: FloatArray, r: FloatArray, n: Int, p: DawFxPlugin): Float {
        if (shimBuf.isEmpty()) return 0f
        val shimmerAmt = p.ksParamA.coerceIn(0f, 1f) * 0.65f
        val fb = (0.48f + p.ksParamB.coerceIn(0f, 1f) * 0.38f).coerceIn(0.42f, 0.86f)
        val damp = (0.12f + p.ksParamC.coerceIn(0f, 1f) * 0.62f).coerceIn(0.10f, 0.78f)
        val mix = p.ksParamD.coerceIn(0f, 1f)
        val octPhaseInc = 1.0 / octSize

        for (i in 0 until n) {
            val dryL = l[i]
            val dryR = r[i]
            val inMono = flushDenorm((shimHpL.process(dryL) + shimHpR.process(dryR)) * 0.5f)

            var sum = 0f
            for (k in 0 until 4) {
                val b = shimBuf[k]
                val idx = shimIdx[k]
                val d = b[idx]
                shimLp[k] = flushDenorm(d * (1f - damp) + shimLp[k] * damp)
                shimNodes[k] = shimLp[k]
                sum += shimLp[k]
            }

            // Unitary-normalized 4x4 Householder diffusion: 0.5 * (sum - 2 * x_i)
            var outL = 0f
            var outR = 0f
            for (k in 0 until 4) {
                var mixed = (sum - 2f * shimNodes[k]) * 0.5f
                if (k == 0 && shimmerAmt > 0.01f) {
                    val pitched = stepOctaveUp(mixed, octPhaseInc)
                    mixed = mixed * (1f - shimmerAmt) + pitched * shimmerAmt
                }
                val b = shimBuf[k]
                val idx = shimIdx[k]
                b[idx] = safeClamp(inMono * 0.38f + mixed * fb, 2.5f)
                shimIdx[k] = (idx + 1) % b.size
                if (k % 2 == 0) outL += shimNodes[k] else outR += shimNodes[k]
            }
            outL *= 0.45f
            outR *= 0.45f

            l[i] = safeClamp(dryL * (1f - mix * 0.38f) + outL * mix)
            r[i] = safeClamp(dryR * (1f - mix * 0.38f) + outR * mix)
        }
        return 0f
    }

    private fun stepOctaveUp(input: Float, inc: Double): Float {
        octBuf[octWrite] = input
        // Read two half-cycle offset grains moving forward at 2x speed (+1 octave)
        val p1 = octPhase
        val p2 = (octPhase + 0.5) % 1.0
        val w1 = (0.5 * (1.0 - cos(2.0 * PI * p1))).toFloat()
        val w2 = 1f - w1
        val d1 = ((1.0 - p1) * (octSize - 4)).toFloat()
        val d2 = ((1.0 - p2) * (octSize - 4)).toFloat()
        val s1 = readDelayLinear(octBuf, octWrite, d1)
        val s2 = readDelayLinear(octBuf, octWrite, d2)
        octWrite = (octWrite + 1) % octSize
        octPhase = (octPhase + inc) % 1.0
        return s1 * w1 + s2 * w2
    }

    /** 6. All-in-One SSL Vocal Channel Strip: HPF -> Smooth Comp -> Air Shelf -> Warmth. */
    private fun processVoxStrip(l: FloatArray, r: FloatArray, n: Int, p: DawFxPlugin): Float {
        val hpfHz = 30f + p.ksParamA.coerceIn(0f, 1f) * 180f
        val compAmt = p.ksParamB.coerceIn(0f, 1f)
        val airDb = (p.ksParamC.coerceIn(0f, 1f) - 0.35f) * 14f
        val warmth = 1f + p.ksParamD.coerceIn(0f, 1f) * 2.2f

        if (abs(hpfHz - stripLastHp) > 2f) {
            val c = Biquad.highPass(hpfHz, sr, 0.707f)
            stripHpL.copyCoefficientsFrom(c); stripHpR.copyCoefficientsFrom(c)
            stripLastHp = hpfHz
        }
        if (abs(airDb - stripLastAir) > 0.15f) {
            val c = Biquad.highShelf(8500f, airDb, sr)
            stripAirL.copyCoefficientsFrom(c); stripAirR.copyCoefficientsFrom(c)
            stripLastAir = airDb
        }

        val threshDb = -4f - compAmt * 28f
        val makeupLin = DspEngine.dbToLinear(compAmt * 6.5f)
        val att = exp(-1f / (0.008f * sr))
        val rel = exp(-1f / (0.110f * sr))
        val norm = tanh(warmth).coerceAtLeast(0.2f)
        var worstGr = 0f

        for (i in 0 until n) {
            var sl = flushDenorm(stripHpL.process(l[i]))
            var srVal = flushDenorm(stripHpR.process(r[i]))
            val pk = max(abs(sl), abs(srVal))
            stripEnv = flushDenorm(if (pk > stripEnv) att * stripEnv + (1f - att) * pk else rel * stripEnv + (1f - rel) * pk)
            val lvlDb = 20f * log10(max(stripEnv, 1e-5f))
            val over = (lvlDb - threshDb).coerceAtLeast(0f)
            val grDb = if (compAmt > 0.02f) -over * 0.65f else 0f
            if (grDb < worstGr) worstGr = grDb
            val targetG = DspEngine.dbToLinear(grDb) * makeupLin
            stripGain += (targetG - stripGain) * 0.12f

            sl = stripAirL.process(sl * stripGain)
            srVal = stripAirR.process(srVal * stripGain)
            if (warmth > 1.05f) {
                sl = tanh(sl * warmth) / norm
                srVal = tanh(srVal * warmth) / norm
            }
            l[i] = safeClamp(sl)
            r[i] = safeClamp(srVal)
        }
        return worstGr
    }
}
