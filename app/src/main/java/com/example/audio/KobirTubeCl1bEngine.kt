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
    private var rngSeed = 0x13579BDF

    // UI VU Telemetry
    @Volatile var vuInputDb: Float = -20f
    @Volatile var vuCompDb: Float = 0f
    @Volatile var vuOutputDb: Float = -20f
    @Volatile var peakLed: Boolean = false

    fun setSampleRate(sampleRate: Double) {
        if (abs(sampleRate - sr) < 1.0) return
        sr = sampleRate.coerceIn(22050.0, 192000.0)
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
        if (state.bypass) {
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
        val makeupGain = Math.pow(10.0, (state.gainDb.coerceIn(0f, 30f) + state.outputGainDb.coerceIn(-24f, 24f)) / 20.0)
        val ratio = state.ratio.toDouble().coerceIn(2.0, 10.0)
        val threshDb = state.thresholdDb.toDouble().coerceIn(-40.0, 20.0)
        val kneeDb = 7.5
        val link = state.stereoLink.toDouble().coerceIn(0.0, 1.0)
        val mix = state.dryWet.toDouble().coerceIn(0.0, 1.0)

        val (attSec, relSec) = when (state.arMode) {
            Cl1bArMode.FIXED -> 0.001 to 0.050
            Cl1bArMode.MANUAL -> (state.attackMs.coerceIn(0.5f, 300f) * 0.001) to state.releaseSec.coerceIn(0.05f, 10f).toDouble()
            Cl1bArMode.FIX_MAN -> 0.0015 to state.releaseSec.coerceIn(0.05f, 10f).toDouble()
        }
        val attCoef = exp(-1.0 / (attSec * sr))
        val relFastCoef = exp(-1.0 / (0.055 * sr))
        val relSlowCoef = exp(-1.0 / (relSec * sr))
        val smCoef = exp(-1.0 / (0.0012 * sr))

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

            val blendL = if (state.arMode == Cl1bArMode.FIX_MAN) optoFastL * 0.55 + optoSlowL * 0.45 else optoSlowL
            val blendR = if (state.arMode == Cl1bArMode.FIX_MAN) optoFastR * 0.55 + optoSlowR * 0.45 else optoSlowR
            val maxEnv = max(blendL, blendR)
            val eL = blendL * (1.0 - link) + maxEnv * link
            val eR = blendR * (1.0 - link) + maxEnv * link

            fun compGainDb(env: Double): Double {
                val lv = 20.0 * log10(max(env, 1e-6))
                val over = lv - threshDb
                return when {
                    over <= -kneeDb * 0.5 -> 0.0
                    over < kneeDb * 0.5 -> {
                        val x = over + kneeDb * 0.5
                        -((x * x) / (2.0 * kneeDb)) * (1.0 - 1.0 / ratio)
                    }
                    else -> -over * (1.0 - 1.0 / ratio)
                }
            }

            val grDbL = compGainDb(eL)
            val grDbR = compGainDb(eR)
            val grMin = min(grDbL, grDbR)
            if (grMin < worstGrDb) worstGrDb = grMin

            smoothGainL = smCoef * smoothGainL + (1.0 - smCoef) * Math.pow(10.0, grDbL / 20.0)
            smoothGainR = smCoef * smoothGainR + (1.0 - smCoef) * Math.pow(10.0, grDbR / 20.0)

            var wetL = rawL * smoothGainL * makeupGain
            var wetR = rawR * smoothGainR * makeupGain
            if (!state.saturationBypass && state.tubeDrive > 0.01f) {
                wetL = tubeSaturate(wetL, state.tubeDrive.toDouble(), state.tubeEven.toDouble(), state.tubeOdd.toDouble())
                wetR = tubeSaturate(wetR, state.tubeDrive.toDouble(), state.tubeEven.toDouble(), state.tubeOdd.toDouble())
            }
            if (state.analogNoise > 0.005f) {
                val nAmp = state.analogNoise.toDouble() * 0.0018
                wetL += nextNoise() * nAmp
                wetR += nextNoise() * nAmp
            }

            val oL = rawL * (1.0 - mix) + wetL * mix
            val oR = rawR * (1.0 - mix) + wetR * mix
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
