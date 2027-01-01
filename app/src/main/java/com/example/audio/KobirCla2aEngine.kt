package com.example.audio

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tanh

/**
 * Real-time KOBIR CLA-2A Optical Tube Leveler Engine ⭐
 * Models the classic T4 electro-optical cell:
 * - Fast optical grab (~8 ms) + program-dependent two-stage LDR phosphor release (55 ms fast + adaptive 400..1800 ms tail)
 * - Soft 5 dB optical knee: COMPRESS (~3.2:1) vs LIMIT (~14:1)
 * - R37 HI-FREQ sidechain contour (0 = [FLAT] full-range, 1..100% tilts HF sensitivity)
 * - Calibrated 0..100 GAIN (40 = 0.0 dB unity, 0 = -48 dB, 100 = +24 dB) with per-sample smoothing
 * - 2x oversampled 12AX7 + output transformer saturation + subtle 50/60 Hz analog character
 * - True 300ms RMS VU ballistics (0 VU = -18 dBFS) for INPUT / GR / OUTPUT meter modes
 */
class KobirCla2aEngine(private var sr: Double = 48000.0) {
    private val scHpL = DoubleBiquad()
    private val scHpR = DoubleBiquad()
    private val scShelfL = DoubleBiquad()
    private val scShelfR = DoubleBiquad()
    private val osLpL = DoubleBiquad()
    private val osLpR = DoubleBiquad()

    private var lastHiFreq = -1f
    private var filtersReady = false

    private var optoFastEnv = 0.0
    private var optoMemory = 0.0
    private var vuRmsSqIn = 0.0
    private var vuRmsSqOut = 0.0
    private var smoothGainLin = 1.0
    private var smoothDryWet = 1.0
    private var prevProcL = 0.0
    private var prevProcR = 0.0
    private var dcX1L = 0.0; private var dcY1L = 0.0
    private var dcX1R = 0.0; private var dcY1R = 0.0
    private var humPhase = 0.0

    @Volatile var meterGrDb: Float = 0f
    @Volatile var meterVuInDb: Float = -20f
    @Volatile var meterVuOutDb: Float = -20f
    @Volatile var meterInDb: Float = -60f
    @Volatile var meterOutDb: Float = -60f

    fun release() {
        optoFastEnv = 0.0
        optoMemory = 0.0
        vuRmsSqIn = 0.0
        vuRmsSqOut = 0.0
        prevProcL = 0.0
        prevProcR = 0.0
        dcX1L = 0.0; dcY1L = 0.0
        dcX1R = 0.0; dcY1R = 0.0
        scHpL.reset(); scHpR.reset()
        scShelfL.reset(); scShelfR.reset()
        osLpL.reset(); osLpR.reset()
    }

    fun setSampleRate(sampleRate: Double) {
        if (abs(sampleRate - sr) < 1.0) return
        sr = sampleRate.coerceIn(22050.0, 192000.0)
        filtersReady = false
        lastHiFreq = -1f
    }

    private fun ensureFilters(hiFreq: Float) {
        if (filtersReady && abs(hiFreq - lastHiFreq) < 0.25f) return
        val hfNorm = (hiFreq.coerceIn(0f, 100f) / 100.0)
        // At 0% ([FLAT]): gentle 28 Hz sub-rumble filter; increases up to 420 Hz as R37 turns
        val hpHz = 28.0 + hfNorm * 392.0
        scHpL.setHighPass(hpHz, sr, 0.65)
        scHpR.copyFrom(scHpL)
        // High-shelf boost in sidechain above 1.8 kHz (0 dB at FLAT up to +9.5 dB)
        scShelfL.setHighShelf(1800.0, hfNorm * 9.5, sr, 0.75)
        scShelfR.copyFrom(scShelfL)
        osLpL.setLowPass(sr * 0.43, sr * 2.0, 0.7071)
        osLpR.copyFrom(osLpL)
        lastHiFreq = hiFreq
        filtersReady = true
    }

    private fun gainKnobToDb(gain: Float): Double {
        val g = gain.coerceIn(0f, 100f).toDouble()
        return if (g <= 40.0) {
            // 0 -> -48 dB, 40 -> 0 dB unity (curved audio pot taper)
            val t = g / 40.0
            -48.0 * (1.0 - t).pow(1.45)
        } else {
            // 40 -> 0 dB, 100 -> +24 dB
            ((g - 40.0) / 60.0) * 24.0
        }
    }

    private fun shapeTube(x: Double, drive: Double): Double {
        val y = tanh((x + 0.045 * x * x) * drive) / tanh(drive)
        return y - 0.025 * (x * x).coerceAtMost(0.25)
    }

    fun processBlock(l: FloatArray, r: FloatArray, count: Int, state: Cla2aState): Float {
        if (count <= 0) return 0f

        ensureFilters(state.hiFreq)
        val dt = 1.0 / sr
        val vuAlpha = 1.0 - exp(-dt / 0.160) // ~300ms VU integration ballistics

        if (state.bypass) {
            var pk = 0f
            for (i in 0 until count) {
                val inL = l[i].toDouble()
                val inR = r[i].toDouble()
                val sq = 0.5 * (inL * inL + inR * inR)
                vuRmsSqIn += vuAlpha * (sq - vuRmsSqIn)
                vuRmsSqOut = vuRmsSqIn
                val p = max(abs(l[i]), abs(r[i]))
                if (p > pk) pk = p
            }
            val inRmsDb = 10.0 * log10(max(vuRmsSqIn, 1e-10))
            meterVuInDb = (inRmsDb + 18.0).toFloat().coerceIn(-20f, 3f)
            meterVuOutDb = meterVuInDb
            meterGrDb = 0f
            optoFastEnv = 0.0
            optoMemory = 0.0
            meterInDb = (20.0 * log10(max(pk.toDouble(), 1e-4))).toFloat().coerceIn(-60f, 6f)
            meterOutDb = meterInDb
            return 0f
        }

        val peakRedNorm = (state.peakReduction.coerceIn(0f, 100f) / 100.0)
        // Calibrated so 50 = -24 dB threshold (clearly compresses typical -18 dBFS vocals), 0 = off (+6 dB), 100 = -48 dB
        val thresholdDb = 6.0 - peakRedNorm * 54.0
        val ratio = if (state.isLimitMode) 14.0 else 3.2
        val kneeDb = if (state.isLimitMode) 2.5 else 5.5

        val targetGainLin = 10.0.pow(gainKnobToDb(state.gain) / 20.0)
        val targetDryWet = state.dryWet.coerceIn(0f, 1f).toDouble()
        val paramAlpha = 1.0 - exp(-dt / 0.006)

        val attackCoeff = 1.0 - exp(-dt / 0.008)      // ~8 ms T4 opto grab
        val fastRelCoeff = 1.0 - exp(-dt / 0.055)     // ~55 ms primary optical drop
        val memChargeCoeff = 1.0 - exp(-dt / 0.350)   // Phosphor memory charge
        val memDecayCoeff = 1.0 - exp(-dt / 1.400)    // Slow 1.4s optical memory tail

        val hasAnalog = state.analogMode != Cla2aAnalogMode.OFF
        val analogDrive = if (state.analogMode == Cla2aAnalogMode.HZ_50) 1.32 else 1.24
        val humFreq = if (state.analogMode == Cla2aAnalogMode.HZ_50) 50.0 else 60.0
        val humStep = (2.0 * PI * humFreq) / sr
        val humAmp = 0.00006 // ~-84 dBFS authentic vintage mains warmth

        var maxGr = 0.0
        var maxIn = 0f
        var maxOut = 0f

        for (i in 0 until count) {
            smoothGainLin += paramAlpha * (targetGainLin - smoothGainLin)
            smoothDryWet += paramAlpha * (targetDryWet - smoothDryWet)

            val inL = l[i].toDouble()
            val inR = r[i].toDouble()
            val inSq = 0.5 * (inL * inL + inR * inR)
            vuRmsSqIn += vuAlpha * (inSq - vuRmsSqIn)

            val maxInSample = max(abs(inL), abs(inR)).toFloat()
            if (maxInSample > maxIn) maxIn = maxInSample

            val targetGrDb = if (peakRedNorm <= 0.002) {
                0.0
            } else {
                val scL = scShelfL.process(scHpL.process(inL))
                val scR = scShelfR.process(scHpR.process(inR))
                val scPeak = max(abs(scL), abs(scR))
                val scDb = 20.0 * log10(max(scPeak, 1e-6))

                // Soft optical knee transfer curve
                val diff = scDb - thresholdDb
                val halfKnee = kneeDb * 0.5
                val effOver = when {
                    diff <= -halfKnee -> 0.0
                    diff >= halfKnee -> diff
                    else -> {
                        val k = diff + halfKnee
                        (k * k) / (2.0 * kneeDb)
                    }
                }
                effOver * (1.0 - (1.0 / ratio))
            }

            // Dual-stage T4 Optical Photocell envelope + phosphor memory
            if (targetGrDb > optoFastEnv) {
                optoFastEnv += attackCoeff * (targetGrDb - optoFastEnv)
            } else {
                // Fast release down toward memory floor, then slow memory tail
                val relTarget = max(targetGrDb, optoMemory * 0.65)
                optoFastEnv += fastRelCoeff * (relTarget - optoFastEnv)
            }
            if (optoFastEnv > optoMemory) {
                optoMemory += memChargeCoeff * (optoFastEnv - optoMemory)
            } else {
                optoMemory += memDecayCoeff * (optoFastEnv - optoMemory)
            }

            val grDb = max(optoFastEnv, 0.0).coerceAtMost(28.0)
            if (grDb > maxGr) maxGr = grDb

            val grLin = 10.0.pow(-grDb / 20.0)
            var procL = inL * grLin * smoothGainLin
            var procR = inR * grLin * smoothGainLin

            if (hasAnalog) {
                humPhase += humStep
                if (humPhase > 2.0 * PI) humPhase -= 2.0 * PI
                val hum = sin(humPhase) * humAmp

                // 2x oversampled tube/transformer nonlinear stage + anti-aliasing filter
                val midL = 0.5 * (prevProcL + procL)
                val midR = 0.5 * (prevProcR + procR)
                prevProcL = procL; prevProcR = procR

                osLpL.process(shapeTube(midL, analogDrive))
                procL = osLpL.process(shapeTube(procL, analogDrive)) + hum
                osLpR.process(shapeTube(midR, analogDrive))
                procR = osLpR.process(shapeTube(procR, analogDrive)) + hum

                // ~18 Hz DC blocker
                val dL = procL - dcX1L + 0.9975 * dcY1L
                dcX1L = procL; dcY1L = dL; procL = dL
                val dR = procR - dcX1R + 0.9975 * dcY1R
                dcX1R = procR; dcY1R = dR; procR = dR
            } else {
                prevProcL = procL; prevProcR = procR
            }

            val outL = inL * (1.0 - smoothDryWet) + procL * smoothDryWet
            val outR = inR * (1.0 - smoothDryWet) + procR * smoothDryWet

            val outSq = 0.5 * (outL * outL + outR * outR)
            vuRmsSqOut += vuAlpha * (outSq - vuRmsSqOut)

            val maxOutSample = max(abs(outL), abs(outR)).toFloat()
            if (maxOutSample > maxOut) maxOut = maxOutSample

            l[i] = outL.toFloat()
            r[i] = outR.toFloat()
        }

        val inRmsDb = 10.0 * log10(max(vuRmsSqIn, 1e-10))
        val outRmsDb = 10.0 * log10(max(vuRmsSqOut, 1e-10))
        meterVuInDb = (inRmsDb + 18.0).toFloat().coerceIn(-20f, 3f)
        meterVuOutDb = (outRmsDb + 18.0).toFloat().coerceIn(-20f, 3f)
        meterGrDb = (-maxGr).toFloat().coerceIn(-20f, 0f)
        meterInDb = (20.0 * log10(max(maxIn.toDouble(), 1e-4))).toFloat().coerceIn(-60f, 6f)
        meterOutDb = (20.0 * log10(max(maxOut.toDouble(), 1e-4))).toFloat().coerceIn(-60f, 6f)

        return meterGrDb
    }
}
