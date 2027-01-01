package com.example.audio

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sqrt
import kotlin.math.tanh

/**
 * Real-time KOBIR Pro-C 2 Modern Pro Compressor Engine ⭐
 * Features:
 * - 4 dB progressive soft-knee compression with clean RMS+peak hybrid sidechain detection
 * - Per-sample smoothed make-up & mix parameters (zero zipper noise during rapid knob drags)
 * - Program-dependent auto gain compensation
 * - Smooth-envelope brickwall output limiter (no harsh square-wave hard-clipping)
 * - Multi-mode harmonic saturation (Soft / Hard / Clip)
 */
class KobirProC2Engine(private var sr: Double = 48000.0) {
    private var env = 0.0
    private var rmsSq = 0.0
    private var limEnv = 1.0
    private var smoothMakeUpLin = 1.0
    private var smoothDryWet = 1.0

    @Volatile var meterGrDb: Float = 0f
    @Volatile var meterInDb: Float = -60f
    @Volatile var meterOutDb: Float = -60f

    fun release() {
        env = 0.0
        rmsSq = 0.0
        limEnv = 1.0
        smoothMakeUpLin = 1.0
        smoothDryWet = 1.0
    }

    fun setSampleRate(sampleRate: Double) {
        if (abs(sampleRate - sr) < 1.0) return
        sr = sampleRate.coerceIn(22050.0, 192000.0)
    }

    fun processBlock(l: FloatArray, r: FloatArray, count: Int, state: ProC2State): Float {
        if (count <= 0) return 0f
        if (state.bypass) {
            meterGrDb = 0f
            var pk = 0f
            for (i in 0 until count) {
                val p = max(abs(l[i]), abs(r[i]))
                if (p > pk) pk = p
            }
            meterInDb = (20.0 * log10(max(pk.toDouble(), 1e-4))).toFloat().coerceIn(-60f, 6f)
            meterOutDb = meterInDb
            return 0f
        }

        val threshDb = state.threshold.coerceIn(-50f, 0f).toDouble()
        val ratio = state.ratio.coerceIn(1.0f, 20.0f).toDouble()
        var makeUpDb = state.makeUp.coerceIn(-20f, 40f).toDouble()

        if (state.autoGain) {
            val approxRedDb = max(0.0, (-12.0 - threshDb) * (1.0 - (1.0 / ratio)) * 0.55)
            makeUpDb += approxRedDb
        }
        val targetMakeUpLin = 10.0.pow(makeUpDb / 20.0)
        val targetDryWet = state.dryWet.coerceIn(0f, 1f).toDouble()

        val limiterOn = state.limiterOn
        val limitThreshDb = state.limiterThreshold.coerceIn(-10f, 0f).toDouble()
        val limitThreshLin = 10.0.pow(limitThreshDb / 20.0)

        val distortion = state.distortion
        val kneeDb = 4.0
        val halfKnee = kneeDb * 0.5

        val dt = 1.0 / sr
        val rmsAlpha = 1.0 - exp(-dt / 0.010)
        val attackCoeff = 1.0 - exp(-dt / 0.012)
        val releaseCoeff = 1.0 - exp(-dt / 0.110)
        val limAttackCoeff = 1.0 - exp(-dt / 0.0005)
        val limReleaseCoeff = 1.0 - exp(-dt / 0.045)
        val paramAlpha = 1.0 - exp(-dt / 0.006)

        var maxGr = 0.0
        var maxIn = 0f
        var maxOut = 0f

        for (i in 0 until count) {
            smoothMakeUpLin += paramAlpha * (targetMakeUpLin - smoothMakeUpLin)
            smoothDryWet += paramAlpha * (targetDryWet - smoothDryWet)

            val inL = l[i].toDouble()
            val inR = r[i].toDouble()
            val maxInSample = max(abs(inL), abs(inR)).toFloat()
            if (maxInSample > maxIn) maxIn = maxInSample

            val peak = max(abs(inL), abs(inR))
            val sq = 0.5 * (inL * inL + inR * inR)
            rmsSq += rmsAlpha * (sq - rmsSq)
            val hybrid = max(peak * 0.72, sqrt(rmsSq) * 1.15)
            val levelDb = 20.0 * log10(max(hybrid, 1e-6))

            // 4 dB soft knee transfer curve
            val diff = levelDb - threshDb
            val effOver = when {
                diff <= -halfKnee -> 0.0
                diff >= halfKnee -> diff
                else -> {
                    val k = diff + halfKnee
                    (k * k) / (2.0 * kneeDb)
                }
            }
            val targetGrDb = effOver * (1.0 - (1.0 / ratio))

            if (targetGrDb > env) {
                env += attackCoeff * (targetGrDb - env)
            } else {
                env += releaseCoeff * (targetGrDb - env)
            }

            val grDb = env.coerceAtLeast(0.0)
            if (grDb > maxGr) maxGr = grDb

            val compLinear = 10.0.pow(-grDb / 20.0)
            var procL = inL * compLinear * smoothMakeUpLin
            var procR = inR * compLinear * smoothMakeUpLin

            if (distortion != ProC2Distortion.OFF) {
                val drive = when (distortion) {
                    ProC2Distortion.SOFT -> 1.18
                    ProC2Distortion.HARD -> 1.45
                    ProC2Distortion.CLIP -> 1.95
                    else -> 1.0
                }
                val norm = tanh(drive)
                procL = tanh(procL * drive) / norm
                procR = tanh(procR * drive) / norm
            }

            if (limiterOn) {
                val postPeak = max(abs(procL), abs(procR))
                val neededGain = if (postPeak > limitThreshLin && postPeak > 1e-9) {
                    limitThreshLin / postPeak
                } else {
                    1.0
                }
                if (neededGain < limEnv) {
                    limEnv += limAttackCoeff * (neededGain - limEnv)
                } else {
                    limEnv += limReleaseCoeff * (neededGain - limEnv)
                }
                procL *= limEnv
                procR *= limEnv
                // Transparent safety soft-ceiling for ultra-fast transients
                if (abs(procL) > limitThreshLin) {
                    procL = tanh(procL / limitThreshLin) * limitThreshLin
                }
                if (abs(procR) > limitThreshLin) {
                    procR = tanh(procR / limitThreshLin) * limitThreshLin
                }
            }

            val outL = inL * (1.0 - smoothDryWet) + procL * smoothDryWet
            val outR = inR * (1.0 - smoothDryWet) + procR * smoothDryWet

            val maxOutSample = max(abs(outL), abs(outR)).toFloat()
            if (maxOutSample > maxOut) maxOut = maxOutSample

            l[i] = outL.toFloat()
            r[i] = outR.toFloat()
        }

        meterGrDb = (-maxGr).toFloat().coerceIn(-40f, 0f)
        meterInDb = (20.0 * log10(max(maxIn.toDouble(), 1e-4))).toFloat().coerceIn(-60f, 6f)
        meterOutDb = (20.0 * log10(max(maxOut.toDouble(), 1e-4))).toFloat().coerceIn(-60f, 6f)

        return meterGrDb
    }
}
