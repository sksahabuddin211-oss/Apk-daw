package com.example.audio

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sqrt
import kotlin.math.tanh

/**
 * Real-time KOBIR CLA-2A Optical Leveler Engine ⭐
 * Emulates the legendary T4 optical cell with program-dependent two-stage release,
 * compressor vs limiter optical response, hi-freq sidechain contour, and analog warm saturation.
 */
class KobirCla2aEngine(private var sr: Double = 48000.0) {
    private val scFilterL = DoubleBiquad()
    private val scFilterR = DoubleBiquad()

    private var optoEnv = 0.0
    private var prevGr = 0.0
    private var dcL = 0.0
    private var dcR =.0

    @Volatile var meterGrDb: Float = 0f
    @Volatile var meterInDb: Float = -60f
    @Volatile var meterOutDb: Float = -60f

    fun release() {
        optoEnv = 0.0
        prevGr = 0.0
    }

    fun setSampleRate(sampleRate: Double) {
        if (abs(sampleRate - sr) < 1.0) return
        sr = sampleRate.coerceIn(22050.0, 192000.0)
    }

    fun processBlock(l: FloatArray, r: FloatArray, count: Int, state: Cla2aState): Float {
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

        val peakRed = state.peakReduction.coerceIn(0f, 100f) / 100.0
        val makeUpGainDb = (state.gain.coerceIn(0f, 100f) / 100.0) * 40.0 - 10.0 // -10 dB to +30 dB
        val makeUpLinear = DspEngine.dbToLinear(makeUpGainDb.toFloat())
        val isLimit = state.isLimitMode
        val hiFreqAmt = state.hiFreq.coerceIn(0f, 100f) / 100.0
        val dryWet = state.dryWet.coerceIn(0f, 1f)

        // Setup sidechain hi-freq emphasis filter (cuts low end so plosives don't trigger heavy optical pumping)
        val scCutoff = 300.0 + hiFreqAmt * 3500.0
        scFilterL.setHighPass(scCutoff, sr, 0.7071)
        scFilterR.copyFrom(scFilterL)

        // Threshold & ratio characteristics for T4 optical cell
        // Compress (~3:1 knee) vs Limit (~12:1 optical knee)
        val thresholdDb = 0.0 - (peakRed * 42.0) // 0 dB down to -42 dB threshold
        val ratio = if (isLimit) 12.0 else 3.2

        val dt = 1.0 / sr
        // T4 optical cell attack is very fast (~10ms), release is 2-stage (fast initial 50ms, slow tail up to 2-5s)
        val attackCoeff = 1.0 - exp(-dt / 0.010)
        val releaseCoeffFast = 1.0 - exp(-dt / 0.060)
        val releaseCoeffSlow = 1.0 - exp(-dt / 1.500)

        var maxGr = 0.0
        var maxIn = 0f
        var maxOut = 0f

        val hasAnalog = state.analogMode != Cla2aAnalogMode.OFF
        val analogDrive = if (state.analogMode == Cla2aAnalogMode.HZ_50) 1.02 else 1.01

        for (i in 0 until count) {
            val inL = l[i].toDouble()
            val inR = r[i].toDouble()
            val maxInSample = max(abs(inL), abs(inR)).toFloat()
            if (maxInSample > maxIn) maxIn = maxInSample

            // Sidechain signal with optional high-pass emphasis
            val scL = scFilterL.process(inL)
            val scR = scFilterR.process(inR)
            val scPeak = max(abs(scL), abs(scR))
            val scDb = 20.0 * log10(max(scPeak, 1e-5))

            // Optical detector calculation
            val overDb = scDb - thresholdDb
            val targetGrDb = if (overDb > 0.0) {
                overDb * (1.0 - (1.0 / ratio))
            } else {
                0.0
            }

            // T4 Opto dual-stage memory smoothing
            if (targetGrDb > optoEnv) {
                // Attack (fast grab)
                optoEnv += attackCoeff * (targetGrDb - optoEnv)
            } else {
                // Release (2-stage: fast initial recovery then slow optical tail)
                val rel = if ((optoEnv - targetGrDb) > 3.0) releaseCoeffFast else releaseCoeffSlow
                optoEnv += rel * (targetGrDb - optoEnv)
            }

            val grDb = optoEnv.coerceAtLeast(0.0)
            if (grDb > maxGr) maxGr = grDb

            val reductionLinear = DspEngine.dbToLinear((-grDb).toFloat())

            // Apply gain reduction (stereo linked) + Make-up gain
            var procL = inL * reductionLinear * makeUpLinear
            var procR = inR * reductionLinear * makeUpLinear

            // Analog transformer / tube saturation warmth (if analog mode active)
            if (hasAnalog) {
                procL = tanh(procL * analogDrive) / tanh(analogDrive)
                procR = tanh(procR * analogDrive) / tanh(analogDrive)
            }

            // Dry/Wet blend
            val outL = inL * (1.0 - dryWet) + procL * dryWet
            val outR = inR * (1.0 - dryWet) + procR * dryWet

            val maxOutSample = max(abs(outL), abs(outR)).toFloat()
            if (maxOutSample > maxOut) maxOut = maxOutSample

            l[i] = outL.toFloat()
            r[i] = outR.toFloat()
        }

        meterGrDb = (-maxGr).toFloat().coerceIn(-30f, 0f)
        meterInDb = (20.0 * log10(max(maxIn.toDouble(), 1e-4))).toFloat().coerceIn(-60f, 6f)
        meterOutDb = (20.0 * log10(max(maxOut.toDouble(), 1e-4))).toFloat().coerceIn(-60f, 6f)

        return meterGrDb
    }
}
