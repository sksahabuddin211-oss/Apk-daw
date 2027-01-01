package com.example.audio

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.tanh

/**
 * Real-time KOBIR TUBE-CL1B Optical Tube Vocal Compressor Engine.
 * Models dual-stage T4 photo-cell optical gain reduction, soft-knee curve,
 * Fixed / Fix-Man / Manual attack-release ballistics, nonlinear tube even/odd harmonics
 * with transformer warmth & bypass, sidechain low-cut/monitoring, M/S, parallel Dry/Wet,
 * analog noise floor, and smooth VU meter ballistics.
 */
class KobirTubeCl1bEngine(private var sr: Double = 48000.0) {
    private val scHpL = DoubleBiquad()
    private val scHpR = DoubleBiquad()
    private var lastScHp = -1.0

    private var optoFastL = 0.0
    private var optoSlowL = 0.0
    private var optoFastR = 0.0
    private var optoSlowR = 0.0
    private var smoothGainL = 1.0
    private var smoothGainR = 1.0
    private var targetGainL = 1.0
    private var targetGainR = 1.0
    private var smoothMakeup = 1.0
    private var smoothMix = 1.0
    private var smoothBypass = 1.0
    private var paramsInit = false
    private var rngSeed = 0x13579BDF

    // UI VU Telemetry
    @Volatile var vuInputDb: Float = -20f
    @Volatile var vuCompDb: Float = 0f
    @Volatile var vuOutputDb: Float = -20f
    @Volatile var peakLed: Boolean = false

    private var nativeHandle: Long = if (KobirV2NativeBridge.isNativeAvailable) {
        runCatching { KobirV2NativeBridge.createTubeCl1b(sr) }.getOrDefault(0L)
    } else 0L
    private val nativeTel = FloatArray(4)

    fun release() {
        val h = nativeHandle
        if (h != 0L) {
            nativeHandle = 0L
            runCatching { KobirV2NativeBridge.destroyTubeCl1b(h) }
        }
    }

    fun setSampleRate(sampleRate: Double) {
        if (abs(sampleRate - sr) < 1.0) return
        sr = sampleRate.coerceIn(22050.0, 192000.0)
        if (nativeHandle != 0L) KobirV2NativeBridge.setSrTubeCl1b(nativeHandle, sr)
        lastScHp = -1.0
    }

    private fun nextNoise(): Double {
        rngSeed = rngSeed * 1103515245 + 12345
        return ((rngSeed shr 16) and 0x7FFF) / 16384.0 - 1.0
    }

    private fun tubeSaturate(x: Double, drive: Double, even: Double, odd: Double): Double {
        val g = 1.0 + drive * 2.2
        val u = x * g
        val asym = u + even * 0.24 * (u * u) - even * 0.06
        val sat = tanh(asym * (1.0 + odd * 0.65)) / (1.0 + drive * 0.55)
        return sat.coerceIn(-1.4, 1.4)
    }

    fun processBlock(l: FloatArray, r: FloatArray, count: Int, state: TubeCl1bState): Float {
        if (nativeHandle != 0L && count > 0) {
            val gr = KobirV2NativeBridge.processTubeCl1b(
                nativeHandle, l, r, count,
                state.inputGainDb, state.gainDb, state.outputGainDb, state.ratio,
                state.thresholdDb, state.attackMs, state.releaseSec, state.arMode.ordinal,
                state.sidechainLowCutHz, state.sidechainListen, state.midSideMode,
                state.stereoLink, state.dryWet, state.tubeDrive, state.tubeEven, state.tubeOdd,
                state.analogNoise, state.saturationBypass, state.bypass, nativeTel
            )
            vuInputDb = nativeTel[0]
            vuCompDb = nativeTel[1]
            vuOutputDb = nativeTel[2]
            peakLed = nativeTel[3] > 0.5f
            return gr
        }
        val targetBypass = if (state.bypass) 0.0 else 1.0
        if (targetBypass == 0.0 && smoothBypass < 0.001) {
            smoothBypass = 0.0
            vuCompDb = 0f
            return 0f
        }
        val scHz = state.sidechainLowCutHz.toDouble().coerceIn(20.0, 400.0)
        if (abs(scHz - lastScHp) > 3.0) {
            scHpL.setHighPass(scHz, sr, 0.7071)
            scHpR.copyFrom(scHpL)
            lastScHp = scHz
        }

        val inGain = Math.pow(10.0, state.inputGainDb.coerceIn(-24f, 24f) / 20.0)
        val targetMakeup = Math.pow(10.0, (state.gainDb.coerceIn(0f, 30f) + state.outputGainDb.coerceIn(-24f, 24f)) / 20.0)
        val ratio = state.ratio.toDouble().coerceIn(2.0, 10.0)
        val threshDb = state.thresholdDb.toDouble().coerceIn(-40.0, 20.0)
        val kneeDb = 7.5
        val link = state.stereoLink.toDouble().coerceIn(0.0, 1.0)
        val targetMix = state.dryWet.toDouble().coerceIn(0.0, 1.0)

        if (!paramsInit) {
            smoothMakeup = targetMakeup
            smoothMix = targetMix
            smoothBypass = targetBypass
            paramsInit = true
        }

        val (attSec, relSec) = when (state.arMode) {
            Cl1bArMode.FIXED -> 0.001 to 0.050
            Cl1bArMode.MANUAL -> (state.attackMs.coerceIn(0.5f, 300f) * 0.001) to state.releaseSec.coerceIn(0.05f, 10f).toDouble()
            Cl1bArMode.FIX_MAN -> 0.0015 to state.releaseSec.coerceIn(0.05f, 10f).toDouble()
        }
        val attCoef = exp(-1.0 / (attSec * sr))
        val relFastCoef = exp(-1.0 / (0.055 * sr))
        val relSlowCoef = exp(-1.0 / (relSec * sr))
        val smCoef = exp(-1.0 / (0.0022 * sr))
        val slope = 1.0 - 1.0 / ratio
        val invTwoKnee = 1.0 / (2.0 * kneeDb)
        val halfKnee = kneeDb * 0.5

        var blockInPk = 0f
        var blockOutPk = 0f
        var worstGrDb = 0.0

        for (i in 0 until count) {
            val rawL = l[i] * inGain
            val rawR = r[i] * inGain
            val ip = max(abs(rawL), abs(rawR)).toFloat()
            if (ip > blockInPk) blockInPk = ip

            val scL = if (scHz > 25.0) scHpL.process(rawL) else rawL
            val scR = if (scHz > 25.0) scHpR.process(rawR) else rawR

            if (state.sidechainListen) {
                l[i] = scL.toFloat().coerceIn(-1.2f, 1.2f)
                r[i] = scR.toFloat().coerceIn(-1.2f, 1.2f)
                continue
            }

            val detL = if (state.midSideMode) abs((scL + scR) * 0.5) else abs(scL)
            val detR = if (state.midSideMode) abs((scL - scR) * 0.5) else abs(scR)

            // Dual-stage optical T4 photo-cell envelope
            optoFastL = if (detL > optoFastL) attCoef * optoFastL + (1.0 - attCoef) * detL else relFastCoef * optoFastL + (1.0 - relFastCoef) * detL
            optoSlowL = if (detL > optoSlowL) attCoef * optoSlowL + (1.0 - attCoef) * detL else relSlowCoef * optoSlowL + (1.0 - relSlowCoef) * detL
            optoFastR = if (detR > optoFastR) attCoef * optoFastR + (1.0 - attCoef) * detR else relFastCoef * optoFastR + (1.0 - relFastCoef) * detR
            optoSlowR = if (detR > optoSlowR) attCoef * optoSlowR + (1.0 - attCoef) * detR else relSlowCoef * optoSlowR + (1.0 - relSlowCoef) * detR

            // Compute log10/pow gain curve at 6 kHz control rate (every 8 samples) -> 8x lower CPU, zero zipper!
            if ((i and 7) == 0) {
                val blendL = if (state.arMode == Cl1bArMode.FIX_MAN) optoFastL * 0.55 + optoSlowL * 0.45 else optoSlowL
                val blendR = if (state.arMode == Cl1bArMode.FIX_MAN) optoFastR * 0.55 + optoSlowR * 0.45 else optoSlowR
                val maxEnv = max(blendL, blendR)
                val eL = blendL * (1.0 - link) + maxEnv * link
                val eR = blendR * (1.0 - link) + maxEnv * link

                val overL = 20.0 * log10(max(eL, 1e-6)) - threshDb
                val grDbL = when {
                    overL <= -halfKnee -> 0.0
                    overL < halfKnee -> { val x = overL + halfKnee; -(x * x * invTwoKnee) * slope }
                    else -> -overL * slope
                }
                val overR = 20.0 * log10(max(eR, 1e-6)) - threshDb
                val grDbR = when {
                    overR <= -halfKnee -> 0.0
                    overR < halfKnee -> { val x = overR + halfKnee; -(x * x * invTwoKnee) * slope }
                    else -> -overR * slope
                }
                val grMin = min(grDbL, grDbR)
                if (grMin < worstGrDb) worstGrDb = grMin
                targetGainL = Math.pow(10.0, grDbL / 20.0)
                targetGainR = Math.pow(10.0, grDbR / 20.0)
            }

            smoothGainL = smCoef * smoothGainL + (1.0 - smCoef) * targetGainL
            smoothGainR = smCoef * smoothGainR + (1.0 - smCoef) * targetGainR
            smoothMakeup += (targetMakeup - smoothMakeup) * 0.003
            smoothMix += (targetMix - smoothMix) * 0.003
            smoothBypass += (targetBypass - smoothBypass) * 0.005

            var wetL = rawL * smoothGainL * smoothMakeup
            var wetR = rawR * smoothGainR * smoothMakeup
            if (!state.saturationBypass && state.tubeDrive > 0.01f) {
                wetL = tubeSaturate(wetL, state.tubeDrive.toDouble(), state.tubeEven.toDouble(), state.tubeOdd.toDouble())
                wetR = tubeSaturate(wetR, state.tubeDrive.toDouble(), state.tubeEven.toDouble(), state.tubeOdd.toDouble())
            }
            if (state.analogNoise > 0.005f) {
                val nAmp = state.analogNoise.toDouble() * 0.0018
                wetL += nextNoise() * nAmp
                wetR += nextNoise() * nAmp
            }

            val bm = smoothMix * smoothBypass
            val oL = rawL * (1.0 - bm) + wetL * bm
            val oR = rawR * (1.0 - bm) + wetR * bm
            val fL = if (oL.isFinite()) oL.toFloat().coerceIn(-1.2f, 1.2f) else 0f
            val fR = if (oR.isFinite()) oR.toFloat().coerceIn(-1.2f, 1.2f) else 0f
            l[i] = fL; r[i] = fR
            val op = max(abs(fL), abs(fR))
            if (op > blockOutPk) blockOutPk = op
        }

        val inDb = (20f * log10(max(blockInPk, 1e-4f))).coerceIn(-40f, 6f)
        val outDb = (20f * log10(max(blockOutPk, 1e-4f))).coerceIn(-40f, 6f)
        vuInputDb = vuInputDb * 0.65f + inDb * 0.35f
        vuOutputDb = vuOutputDb * 0.65f + outDb * 0.35f
        vuCompDb = vuCompDb * 0.62f + worstGrDb.toFloat().coerceIn(-20f, 0f) * 0.38f
        peakLed = blockOutPk >= 0.96f
        return worstGrDb.toFloat().coerceAtMost(0f)
    }
}
