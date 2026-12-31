package com.example.audio

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.tanh

/**
 * PC-Grade High-Precision Real-Time DSP Processor for the 5 KS Pro Vocal Modules:
 * 1. FET-76 Vocal Comp (fast 1176 limiting amp w/ ratio pushbuttons & ALL-Buttons-In grit)
 * 2. Soothe Harshness (5-band adaptive vocal resonance suppressor w/ delta listen & smooth curves)
 * 3. Dynamic EQ (smooth level-reactive peaking dip/boost EQ)
 * 4. Tape Warmth (2x-oversampled-style soft analog reel-to-reel saturation w/ 15/30 IPS voicing)
 * 5. Vocal Widener (mono-safe HPF + M/S width + Haas stereo micro-delay doubler)
 *
 * Includes denormal flushing and coefficient smoothing for zero-zipper studio audio.
 */
internal class KsSlotState(val type: DawPluginType, private val sr: Float) {
    private var envFast = 0f
    private var envSlow = 0f
    private var smoothGain = 1f

    // Soothe 5-band dynamic resonance suppressor state
    private val sootheFreqs = floatArrayOf(1300f, 2500f, 3900f, 5800f, 8400f)
    private val sootheL = Array(5) { idx -> Biquad.peaking(sootheFreqs[idx], 0f, 3.0f, sr) }
    private val sootheR = Array(5) { idx -> Biquad.peaking(sootheFreqs[idx], 0f, 3.0f, sr) }
    private val sootheEnv = FloatArray(5)
    private val sootheCutSmooth = FloatArray(5)
    private var sootheTick = 0

    // Dynamic EQ & Widener mono-safe HPF
    private val f2L = Biquad.peaking(250f, 0f, 1.0f, sr)
    private val f2R = Biquad.peaking(250f, 0f, 1.0f, sr)
    private val wideHp = Biquad.highPass(180f, sr, 0.707f)
    private var dynCutSmooth = 0f

    // 1-pole tone filter state for Tape Warmth
    private var lp1L = 0f
    private var lp1R = 0f
    private var dcPrevL = 0f
    private var dcPrevR = 0f
    private var dcOutL = 0f
    private var dcOutR = 0f
    private var tapePrevL = 0f
    private var tapePrevR = 0f

    // Stereo Haas micro-delay line for Vocal Widener
    private val haasSize = (sr * 0.032f).toInt().coerceAtLeast(128)
    private val haasBuf = FloatArray(if (type == DawPluginType.KS_STEREO_WIDE) haasSize else 0)
    private var haasIdx = 0

    // Extra 6 research-backed studio processors
    private val extrasState = when (type) {
        DawPluginType.KS_MULTIBAND,
        DawPluginType.KS_TRANSIENT,
        DawPluginType.KS_SOFT_CLIP,
        DawPluginType.KS_DOUBLER,
        DawPluginType.KS_SHIMMER,
        DawPluginType.KS_VOX_STRIP -> KsProExtrasState(type, sr)
        else -> null
    }

    // 6 Pro Vocal Cleanup & Shaping processors
    private val cleanupState = when (type) {
        DawPluginType.KS_DEREVERB,
        DawPluginType.KS_DEHUM,
        DawPluginType.KS_DECLICK,
        DawPluginType.KS_BREATH,
        DawPluginType.KS_VOCAL_RIDER,
        DawPluginType.KS_FORMANT -> KsVocalCleanupState(type, sr)
        else -> null
    }

    private fun flushDenorm(x: Float): Float = if (abs(x) < 1e-20f) 0f else x

    fun processBlock(l: FloatArray, r: FloatArray, count: Int, p: DawFxPlugin): Float {
        return when (type) {
            DawPluginType.KS_FET76 -> processFet76(l, r, count, p)
            DawPluginType.KS_SOOTHE_EQ -> processSootheEq(l, r, count, p)
            DawPluginType.KS_DYN_EQ -> processDynEq(l, r, count, p)
            DawPluginType.KS_TAPE_SAT -> processTapeSat(l, r, count, p)
            DawPluginType.KS_STEREO_WIDE -> processStereoWide(l, r, count, p)
            DawPluginType.KS_MULTIBAND,
            DawPluginType.KS_TRANSIENT,
            DawPluginType.KS_SOFT_CLIP,
            DawPluginType.KS_DOUBLER,
            DawPluginType.KS_SHIMMER,
            DawPluginType.KS_VOX_STRIP -> extrasState?.processBlock(l, r, count, p) ?: 0f
            DawPluginType.KS_DEREVERB,
            DawPluginType.KS_DEHUM,
            DawPluginType.KS_DECLICK,
            DawPluginType.KS_BREATH,
            DawPluginType.KS_VOCAL_RIDER,
            DawPluginType.KS_FORMANT -> cleanupState?.processBlock(l, r, count, p) ?: 0f
            else -> 0f
        }
    }

    /** FET-76: Classic 1176-style fast FET vocal compressor with smooth soft-knee & ALL-Buttons-In grit. */
    private fun processFet76(l: FloatArray, r: FloatArray, n: Int, p: DawFxPlugin): Float {
        val inDrive = DspEngine.dbToLinear((p.ksParamA - 0.35f) * 26f)
        val outGain = DspEngine.dbToLinear((p.ksParamB - 0.45f) * 22f)
        val attMs = 0.025f + (1f - p.ksParamC) * 0.85f
        val relMs = 45f + (1f - p.ksParamD) * 580f
        val ratio = when (p.ksMode) {
            0 -> 4f; 1 -> 8f; 2 -> 12f; 3 -> 20f; else -> 32f
        }
        val allMode = p.ksFlag || p.ksMode >= 4
        val att = exp(-1f / (attMs * 0.001f * sr))
        val rel = exp(-1f / (relMs * 0.001f * sr))
        val threshDb = if (allMode) -24f else -18f
        val kneeDb = 4.0f
        var worstGr = 0f

        for (i in 0 until n) {
            val xl = l[i] * inDrive
            val xr = r[i] * inDrive
            val pk = max(abs(xl), abs(xr))
            envFast = flushDenorm(if (pk > envFast) att * envFast + (1f - att) * pk else rel * envFast + (1f - rel) * pk)
            val lvlDb = 20f * log10(max(envFast, 1e-5f))
            val over = lvlDb - threshDb
            val grDb = when {
                over <= -kneeDb * 0.5f -> 0f
                over < kneeDb * 0.5f -> {
                    val x = over + kneeDb * 0.5f
                    -((x * x) / (2f * kneeDb)) * (1f - 1f / ratio)
                }
                else -> -over * (1f - 1f / ratio)
            }
            if (grDb < worstGr) worstGr = grDb
            val gTarget = DspEngine.dbToLinear(grDb) * outGain
            smoothGain += (gTarget - smoothGain) * 0.08f
            var ol = xl * smoothGain
            var or = xr * smoothGain
            if (allMode) {
                ol = tanh(ol * 1.25f) * 0.85f
                or = tanh(or * 1.25f) * 0.85f
            } else {
                // Smooth FET transformer sheen — never flips sign on hot peaks
                ol = tanh(ol * 1.06f) * 0.96f
                or = tanh(or * 1.06f) * 0.96f
            }
            l[i] = if (ol.isFinite()) ol.coerceIn(-1.15f, 1.15f) else 0f
            r[i] = if (or.isFinite()) or.coerceIn(-1.15f, 1.15f) else 0f
        }
        return worstGr
    }

    /** Soothe Harshness: 5-band adaptive vocal resonance suppressor with smooth gain interpolation & Delta listen. */
    private fun processSootheEq(l: FloatArray, r: FloatArray, n: Int, p: DawFxPlugin): Float {
        val depthDb = 2f + p.ksParamA * 14f
        val qVal = 1.6f + p.ksParamB * 4.5f
        val sensDb = -34f + (1f - p.ksParamC) * 24f
        val isHard = p.ksMode == 1
        val deltaListen = p.ksFlag
        val rel = exp(-1f / ((if (isHard) 0.045f else 0.115f) * sr))
        var worstGr = 0f

        sootheTick++
        if (sootheTick >= 2) {
            sootheTick = 0
            for (b in 0 until 5) {
                val lvlDb = 20f * log10(max(sootheEnv[b], 1e-5f))
                val over = (lvlDb - sensDb).coerceAtLeast(0f)
                val targetCut = -(over * (if (isHard) 0.88f else 0.56f)).coerceIn(0f, depthDb)
                sootheCutSmooth[b] += (targetCut - sootheCutSmooth[b]) * 0.28f
                if (sootheCutSmooth[b] < worstGr) worstGr = sootheCutSmooth[b]
                sootheL[b].setPeaking(sootheFreqs[b], sootheCutSmooth[b], qVal, sr)
                sootheR[b].setPeaking(sootheFreqs[b], sootheCutSmooth[b], qVal, sr)
            }
        }
        for (i in 0 until n) {
            val dryL = l[i]
            val dryR = r[i]
            var wl = dryL
            var wr = dryR
            val pk = max(abs(dryL), abs(dryR))
            for (b in 0 until 5) {
                val prevL = wl
                wl = flushDenorm(sootheL[b].process(wl))
                wr = flushDenorm(sootheR[b].process(wr))
                val resEnergy = max(abs(prevL - wl) * 2.5f, pk * (0.26f + b * 0.07f))
                sootheEnv[b] = flushDenorm(
                    if (resEnergy > sootheEnv[b]) sootheEnv[b] * 0.65f + resEnergy * 0.35f
                    else sootheEnv[b] * rel + resEnergy * (1f - rel)
                )
            }
            if (deltaListen) {
                l[i] = (dryL - wl) * 2.2f
                r[i] = (dryR - wr) * 2.2f
            } else {
                l[i] = wl
                r[i] = wr
            }
        }
        return worstGr
    }

    /** Dynamic EQ: Smooth Pro-Q style vocal mud/harshness dynamic dip or boost. */
    private fun processDynEq(l: FloatArray, r: FloatArray, n: Int, p: DawFxPlugin): Float {
        val centerHz = (160f * 50f.pow(p.ksParamA.coerceIn(0f, 1f))).coerceIn(80f, 12000f)
        val maxCut = 2f + p.ksParamB * 14f
        val threshDb = -36f + p.ksParamC * 28f
        val qVal = 0.75f + p.ksParamD * 4.0f
        val boostMode = p.ksMode == 1

        var avgPk = 0f
        for (i in 0 until n) avgPk = max(avgPk, max(abs(l[i]), abs(r[i])))
        envSlow = flushDenorm(envSlow * 0.72f + avgPk * 0.28f)
        val lvlDb = 20f * log10(max(envSlow, 1e-5f))
        val over = (lvlDb - threshDb).coerceAtLeast(0f)
        val targetDb = (if (boostMode) 1f else -1f) * (over * 0.8f).coerceIn(0f, maxCut)
        dynCutSmooth += (targetDb - dynCutSmooth) * 0.25f

        f2L.setPeaking(centerHz, dynCutSmooth, qVal, sr)
        f2R.setPeaking(centerHz, dynCutSmooth, qVal, sr)
        for (i in 0 until n) {
            l[i] = flushDenorm(f2L.process(l[i]))
            r[i] = flushDenorm(f2R.process(r[i]))
        }
        return if (boostMode) 0f else dynCutSmooth
    }

    /** Tape Warmth: Smooth 2x-oversampled-style reel-to-reel saturation (15/30 IPS) with DC blocker. */
    private fun processTapeSat(l: FloatArray, r: FloatArray, n: Int, p: DawFxPlugin): Float {
        val drive = 1f + p.ksParamA * 4.2f
        val bias = (p.ksParamB - 0.5f) * 0.18f
        val outG = DspEngine.dbToLinear((p.ksParamD - 0.5f) * 10f)
        val norm = tanh(drive).coerceAtLeast(0.1f)
        val biasOffset = tanh(bias)
        val lpAlpha = (1f - exp((-2.0 * PI * (if (p.ksMode == 0) 11500.0 else 16500.0) / sr).toFloat())).coerceIn(0.2f, 0.94f)
        var prevL = tapePrevL
        var prevR = tapePrevR

        for (i in 0 until n) {
            val inL = l[i]
            val inR = r[i]
            // Continuous 2-stage interpolated soft-saturation across blocks (zero boundary step glitches)
            val midL = (prevL + inL) * 0.5f
            val midR = (prevR + inR) * 0.5f
            prevL = inL
            prevR = inR
            val satL = 0.5f * ((tanh(midL * drive + bias) - biasOffset) + (tanh(inL * drive + bias) - biasOffset)) / norm
            val satR = 0.5f * ((tanh(midR * drive + bias) - biasOffset) + (tanh(inR * drive + bias) - biasOffset)) / norm

            // DC blocker removes any asymmetry offset from tube bias
            val dcl = satL - dcPrevL + 0.995f * dcOutL
            dcPrevL = satL; dcOutL = flushDenorm(dcl)
            val dcr = satR - dcPrevR + 0.995f * dcOutR
            dcPrevR = satR; dcOutR = flushDenorm(dcr)

            lp1L = flushDenorm(lp1L + lpAlpha * (dcl - lp1L))
            lp1R = flushDenorm(lp1R + lpAlpha * (dcr - lp1R))
            val outL = lp1L * outG
            val outR = lp1R * outG
            l[i] = if (outL.isFinite()) outL.coerceIn(-1.15f, 1.15f) else 0f
            r[i] = if (outR.isFinite()) outR.coerceIn(-1.15f, 1.15f) else 0f
        }
        tapePrevL = prevL
        tapePrevR = prevR
        return 0f
    }

    /** Vocal Widener: Mono-safe low-end HPF + M/S width + subtle Haas stereo doubler. */
    private fun processStereoWide(l: FloatArray, r: FloatArray, n: Int, p: DawFxPlugin): Float {
        val width = p.ksParamA * 2.1f
        val haasAmt = p.ksParamB * 0.42f
        val delaySamples = ((5f + p.ksParamC * 16f) * 0.001f * sr).toInt().coerceIn(8, haasSize - 2)
        for (i in 0 until n) {
            val mid = (l[i] + r[i]) * 0.5f
            var side = (l[i] - r[i]) * 0.5f * width
            if (haasBuf.isNotEmpty() && haasAmt > 0.02f) {
                val hpMid = flushDenorm(wideHp.process(mid))
                haasBuf[haasIdx] = hpMid
                val rIdx = (haasIdx - delaySamples + haasSize) % haasSize
                side += haasBuf[rIdx] * haasAmt
                haasIdx = (haasIdx + 1) % haasSize
            }
            l[i] = (mid + side).coerceIn(-1.15f, 1.15f)
            r[i] = (mid - side).coerceIn(-1.15f, 1.15f)
        }
        return 0f
    }
}
