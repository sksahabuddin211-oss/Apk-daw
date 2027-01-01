package com.example.audio

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.tanh

/**
 * Real-time KOBIR Pro-C 2 Modern Pro Compressor Engine ⭐
 * Features variable threshold, ratio, make-up gain, auto-gain compensation,
 * brickwall limiter section, and multi-mode distortion saturation.
 */
class KobirProC2Engine(private var sr: Double = 48000.0) {
    private var env = 0.0
    private var prevGr = 0.0

    @Volatile var meterGrDb: Float = 0f
    @Volatile var meterInDb: Float = -60f
    @Volatile var meterOutDb: Float = -60f

    fun release() {
        env = 0.0
        prevGr = 0.0
    }

    fun setSampleRate(sampleRate: Double) {
        if (abs(sampleRate - sr) < 1.0) return
        sr = sampleRate.coerceIn(22050.0, 192000.0)
    }

    fun processBlock(l: FloatArray, r: FloatArray, count: Int, state: ProC2State): Float {
        if (count <= 0 || state.bypass) {
            meterGrDb = 0f
            if (count > 0) {
                var pk = 0f
                for (i in 0 until count) {
                    val p = max(abs(l[i]), abs(r[i]))
                    if (p > pk) pk = p
                }
                meterInDb = (20.0 * log10(max(pk.toDouble(), 1e-4))).toFloat().coerceIn(-60f, 6f)
                meterOutDb = meterInDb
            }
            return 0f
        }

        val threshDb = state.threshold.coerceIn(-50f, 0f).toDouble()
        val ratio = state.ratio.coerceIn(1.0f, 20.0f).toDouble()
        var makeUpDb = state.makeUp.coerceIn(-20f, 40f).toDouble()

        // Auto Gain compensation estimation
        if (state.autoGain) {
            val approxRedDb = max(0.0, (0.0 - threshDb) * (1.0 - (1.0 / ratio)) * 0.6)
            makeUpDb += approxRedDb
        }
        val makeUpLinear = DspEngine.dbToLinear(makeUpDb.toFloat())

        val limiterOn = state.limiterOn
        val limitThreshDb = state.limiterThreshold.coerceIn(-10f, 0f).toDouble()
        val limitThreshLin = DspEngine.dbToLinear(limitThreshDb.toFloat()).toDouble()

        val distortion = state.distortion
        val dryWet = state.dryWet.coerceIn(0f, 1f)

        val dt = 1.0 / sr
        val attackCoeff = 1.0 - exp(-dt / 0.015)   // 15ms attack
        val releaseCoeff = 1.0 - exp(-dt / 0.120) // 120ms release

        var maxGr = 0.0
        var maxIn = 0f
        var maxOut = 0f

        for (i in 0 until count) {
            val inL = l[i].toDouble()
            val inR = r[i].toDouble()
            val maxInSample = max(abs(inL), abs(inR)).toFloat()
            if (maxInSample > maxIn) maxIn = maxInSample

            val peak = max(abs(inL), abs(inR))
            val peakDb = 20.0 * log10(max(peak, 1e-5))

            // Compression gain calculation
            val overDb = peakDb - threshDb
            val targetGrDb = if (overDb > 0.0) {
                overDb * (1.0 - (1.0 / ratio))
            } else {
                0.0
            }

            if (targetGrDb > env) {
                env += attackCoeff * (targetGrDb - env)
            } else {
                env += releaseCoeff * (targetGrDb - env)
            }

            val grDb = env.coerceAtLeast(0.0)
            if (grDb > maxGr) maxGr = grDb

            val compLinear = DspEngine.dbToLinear((-grDb).toFloat())

            var procL = inL * compLinear * makeUpLinear
            var procR = inR * compLinear * makeUpLinear

            // Distortion / Saturation stage
            if (distortion != ProC2Distortion.OFF) {
                val drive = when (distortion) {
                    ProC2Distortion.SOFT -> 1.15
                    ProC2Distortion.HARD -> 1.35
                    ProC2Distortion.CLIP -> 1.80
                    else -> 1.0
                }
                procL = tanh(procL * drive) / tanh(drive)
                procR = tanh(procR * drive) / tanh(drive)
            }

            // Brickwall Limiter stage
            if (limiterOn) {
                val absL = abs(procL)
                val absR = abs(procR)
                if (absL > limitThreshLin) procL = if (procL > 0) limitThreshLin else -limitThreshLin
                if (absR > limitThreshLin) procR = if (procR > 0) limitThreshLin else -limitThreshLin
            }

            val outL = inL * (1.0 - dryWet) + procL * dryWet
            val outR = inR * (1.0 - dryWet) + procR * dryWet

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
