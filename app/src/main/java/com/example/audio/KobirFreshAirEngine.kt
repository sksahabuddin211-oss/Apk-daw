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
 * Real-time KOBIR FRESH AIR PC-Grade Dynamic Air & Harmonic Enhancer.
 * Features:
 * - 3 phase-gentle Air-Band voicings: SILKY (Dolby-A), CRISP (Slate), TAPE (Maag/Studer)
 * - Smart 5.2–8.8 kHz Sibilance-Aware Dynamic Air Guard (softens S/SH/CH without dulling air)
 * - 2x Oversampled Even+Odd Tube/Tape Harmonic Exciter with anti-aliasing LPF & ~25 Hz DC blocker
 * - Smooth optical Auto Gain Match (RMS matching) + AIR / GUARD / AUTO TRIM telemetry
 */
class KobirFreshAirEngine(private var sr: Double = 48000.0) {
    private val midHpL = DoubleBiquad(); private val midHpR = DoubleBiquad()
    private val midPeakL = DoubleBiquad(); private val midPeakR = DoubleBiquad()
    private val highHpL = DoubleBiquad(); private val highHpR = DoubleBiquad()
    private val highShelfL = DoubleBiquad(); private val highShelfR = DoubleBiquad()
    private val sibHp = DoubleBiquad(); private val sibLp = DoubleBiquad()
    private val osLpL = DoubleBiquad(); private val osLpR = DoubleBiquad()

    private var midEnv = 0.0
    private var highEnv = 0.0
    private var sibEnv = 0.0
    private var prevAddL = 0.0
    private var prevAddR = 0.0
    private var dcX1L = 0.0; private var dcY1L = 0.0
    private var dcX1R = 0.0; private var dcY1R = 0.0
    private var rmsDry = 0.0
    private var rmsWet = 0.0
    private var autoGain = 1.0

    private var smoothMid = 0.2
    private var smoothHigh = 0.3
    private var smoothTrim = 1.0
    private var smoothMix = 1.0
    private var smoothBypass = 1.0
    private var paramsInit = false
    private var filtersReady = false
    private var lastFlavorId = -1

    @Volatile var meterPeakDb: Float = -60f
    @Volatile var meterRmsDb: Float = -60f
    @Volatile var meterPeakHoldDb: Float = -60f
    @Volatile var isClipping: Boolean = false
    @Volatile var activityAmt: Float = 0f
    @Volatile var sibGuardDb: Float = 0f
    @Volatile var airBoostAmt: Float = 0f
    @Volatile var autoTrimDb: Float = 0f

    private var nativeHandle: Long = if (KobirV2NativeBridge.isNativeAvailable) {
        runCatching { KobirV2NativeBridge.createFreshAir(sr) }.getOrDefault(0L)
    } else 0L
    private val nativeTel = FloatArray(8)

    fun release() {
        val h = nativeHandle
        if (h != 0L) {
            nativeHandle = 0L
            runCatching { KobirV2NativeBridge.destroyFreshAir(h) }
        }
    }

    fun setSampleRate(sampleRate: Double) {
        if (abs(sampleRate - sr) < 1.0) return
        sr = sampleRate.coerceIn(22050.0, 192000.0)
        if (nativeHandle != 0L) KobirV2NativeBridge.setSrFreshAir(nativeHandle, sr)
        filtersReady = false
        lastFlavorId = -1
    }

    private fun updateFlavorFilters(flavorId: Int) {
        val f = flavorId.coerceIn(0, 2)
        val nyq = sr * 0.46
        when (f) {
            0 -> {
                // SILKY (Dolby-A inspired: smooth 2.6 kHz presence + broad 12.5 kHz silky air)
                midHpL.setHighPass(1450.0, sr, 0.62); midHpR.copyFrom(midHpL)
                midPeakL.setPeaking(2600.0, 5.2, 0.68, sr); midPeakR.copyFrom(midPeakL)
                highHpL.setHighPass(6400.0, sr, 0.62); highHpR.copyFrom(highHpL)
                highShelfL.setHighShelf(min(12500.0, nyq), 7.2, sr, 0.65); highShelfR.copyFrom(highShelfL)
            }
            1 -> {
                // CRISP (Slate Fresh Air inspired: clear 3.6 kHz sheen + 10.5 kHz open sparkle)
                midHpL.setHighPass(1900.0, sr, 0.68); midHpR.copyFrom(midHpL)
                midPeakL.setPeaking(3600.0, 6.2, 0.78, sr); midPeakR.copyFrom(midPeakL)
                highHpL.setHighPass(7000.0, sr, 0.68); highHpR.copyFrom(highHpL)
                highShelfL.setHighShelf(min(10500.0, nyq), 8.0, sr, 0.72); highShelfR.copyFrom(highShelfL)
            }
            else -> {
                // TAPE (Maag / Studer Analog Air: warm 2.2 kHz lift + 14.5 kHz airy top)
                midHpL.setHighPass(1250.0, sr, 0.58); midHpR.copyFrom(midHpL)
                midPeakL.setPeaking(2200.0, 4.8, 0.65, sr); midPeakR.copyFrom(midPeakL)
                highHpL.setHighPass(7600.0, sr, 0.60); highHpR.copyFrom(highHpL)
                highShelfL.setHighShelf(min(14500.0, nyq), 8.5, sr, 0.62); highShelfR.copyFrom(highShelfL)
            }
        }
        sibHp.setHighPass(5200.0, sr, 0.7071)
        sibLp.setLowPass(min(8800.0, nyq), sr, 0.7071)
        val osSr = sr * 2.0
        osLpL.setLowPass(sr * 0.43, osSr, 0.7071)
        osLpR.copyFrom(osLpL)
        lastFlavorId = f
        filtersReady = true
    }

    fun processBlock(l: FloatArray, r: FloatArray, count: Int, state: FreshAirState): Float {
        if (nativeHandle != 0L && count > 0) {
            KobirV2NativeBridge.processFreshAir(
                nativeHandle, l, r, count,
                state.inputGainDb, state.midAir, state.highAir, state.trimDb,
                state.harmonicEnabled, state.harmonicAmount, state.midSideMode, state.dryWet,
                state.flavor.id, state.sibilanceGuard, state.autoTrim, state.oversampling,
                state.bypass, nativeTel
            )
            meterPeakDb = nativeTel[0]
            meterRmsDb = nativeTel[1]
            meterPeakHoldDb = nativeTel[2]
            isClipping = nativeTel[3] > 0.5f
            activityAmt = nativeTel[4]
            sibGuardDb = nativeTel[5]
            airBoostAmt = nativeTel[6]
            autoTrimDb = nativeTel[7]
            return 0f
        }
        val targetBypass = if (state.bypass) 0.0 else 1.0
        if (targetBypass == 0.0 && smoothBypass < 0.001) {
            smoothBypass = 0.0
            activityAmt = 0f
            sibGuardDb = 0f
            airBoostAmt = 0f
            autoTrimDb = 0f
            return 0f
        }
        if (!filtersReady || lastFlavorId != state.flavor.id) {
            updateFlavorFilters(state.flavor.id)
        }

        val flavorId = state.flavor.id
        val inGain = 10.0.pow(state.inputGainDb.coerceIn(-12f, 12f) / 20.0)
        val targetTrim = 10.0.pow(state.trimDb.coerceIn(-24f, 12f) / 20.0)
        val targetMid = (state.midAir.coerceIn(0f, 100f) / 100.0) * 0.92
        val targetHigh = (state.highAir.coerceIn(0f, 100f) / 100.0) * 1.05
        val targetMix = state.dryWet.coerceIn(0f, 1f).toDouble()
        if (!paramsInit) {
            smoothMid = targetMid; smoothHigh = targetHigh
            smoothTrim = targetTrim; smoothMix = targetMix
            smoothBypass = targetBypass
            autoGain = 1.0
            paramsInit = true
        }
        val doHarm = state.harmonicEnabled && state.harmonicAmount > 0.01f
        val doOs2x = doHarm && state.oversampling >= 2
        val harmDrive = state.harmonicAmount.coerceIn(0f, 1f).toDouble() * (if (flavorId == 2) 0.55 else 0.44)
        val evenWt = when (flavorId) {
            0 -> 0.24
            1 -> 0.16
            else -> 0.12
        }
        val oddWt = if (flavorId == 2) 1.15 else 0.92

        val att = exp(-1.0 / (0.0020 * sr))
        val rel = exp(-1.0 / (0.048 * sr))
        val sibAtt = exp(-1.0 / (0.0018 * sr))
        val sibRel = exp(-1.0 / (0.055 * sr))
        val rmsCoeff = 1.0 - exp(-1.0 / (0.280 * sr))
        val dcR = 0.9965

        var pk = 0f
        var sumSq = 0.0
        var minSibGain = 1.0
        var sumAddEnergy = 0.0

        for (i in 0 until count) {
            smoothMid += (targetMid - smoothMid) * 0.003
            smoothHigh += (targetHigh - smoothHigh) * 0.003
            smoothTrim += (targetTrim - smoothTrim) * 0.003
            smoothMix += (targetMix - smoothMix) * 0.003
            smoothBypass += (targetBypass - smoothBypass) * 0.005

            val dryL = l[i] * inGain
            val dryR = r[i] * inGain

            val srcL: Double
            val srcR: Double
            if (state.midSideMode) {
                val m = (dryL + dryR) * 0.5
                srcL = m; srcR = m
            } else {
                srcL = dryL; srcR = dryR
            }

            // Smart 5.2–8.8 kHz Sibilance-Aware Dynamic Air Guard
            var sibGuard = 1.0
            if (state.sibilanceGuard) {
                val mono = 0.5 * (srcL + srcR)
                val sib = abs(sibLp.process(sibHp.process(mono)))
                sibEnv = if (sib > sibEnv) sibAtt * sibEnv + (1.0 - sibAtt) * sib else sibRel * sibEnv + (1.0 - sibRel) * sib
                if (abs(sibEnv) < 1e-18) sibEnv = 0.0
                if (sibEnv > 0.065) {
                    val ratio = (sibEnv - 0.065) * 6.5
                    sibGuard = (1.0 / (1.0 + ratio)).coerceIn(0.25, 1.0)
                }
                if (sibGuard < minSibGain) minSibGain = sibGuard
            } else {
                sibEnv = 0.0
            }

            // Parallel Path 1: MID AIR
            val mL = midPeakL.process(midHpL.process(srcL))
            val mR = midPeakR.process(midHpR.process(srcR))
            val mPk = max(abs(mL), abs(mR))
            midEnv = if (mPk > midEnv) att * midEnv + (1.0 - att) * mPk else rel * midEnv + (1.0 - rel) * mPk
            val mDyn = if (midEnv > 0.16) (0.16 / midEnv).coerceIn(0.45, 1.0) else 1.0

            // Parallel Path 2: HIGH AIR
            val hL = highShelfL.process(highHpL.process(srcL))
            val hR = highShelfR.process(highHpR.process(srcR))
            val hPk = max(abs(hL), abs(hR))
            highEnv = if (hPk > highEnv) att * highEnv + (1.0 - att) * hPk else rel * highEnv + (1.0 - rel) * hPk
            val hDyn = if (highEnv > 0.12) (0.12 / highEnv).coerceIn(0.42, 1.0) else 1.0

            val mGain = mDyn * smoothMid * (0.45 + 0.55 * sibGuard)
            val hGain = hDyn * smoothHigh * (0.35 + 0.65 * sibGuard)

            var addL = mL * mGain + hL * hGain
            var addR = mR * mGain + hR * hGain

            // Optional 2x Oversampled Even+Odd Tube/Tape Harmonic Exciter + DC Blocker
            if (doHarm) {
                fun shapeSample(x: Double): Double {
                    val driven = x * 2.1
                    val odd = tanh(driven) * oddWt
                    val even = (driven * driven) / (1.0 + abs(driven)) * evenWt
                    return (odd + even) * harmDrive
                }
                if (doOs2x) {
                    val midInL = 0.5 * (prevAddL + addL)
                    val midInR = 0.5 * (prevAddR + addR)
                    prevAddL = addL; prevAddR = addR
                    val y0L = osLpL.process(shapeSample(midInL))
                    val y1L = osLpL.process(shapeSample(addL))
                    val y0R = osLpR.process(shapeSample(midInR))
                    val y1R = osLpR.process(shapeSample(addR))
                    addL += 0.5 * (y0L + y1L)
                    addR += 0.5 * (y0R + y1R)
                } else {
                    addL += shapeSample(addL)
                    addR += shapeSample(addR)
                }
                val dcOutL = addL - dcX1L + dcR * dcY1L
                dcX1L = addL; dcY1L = dcOutL
                val dcOutR = addR - dcX1R + dcR * dcY1R
                dcX1R = addR; dcY1R = dcOutR
                addL = dcOutL; addR = dcOutR
            } else {
                prevAddL = addL; prevAddR = addR
            }

            sumAddEnergy += 0.5 * (addL * addL + addR * addR)

            val preTrimL = dryL + addL
            val preTrimR = dryR + addR

            // Smooth optical Auto Gain Match
            val drySq = 0.5 * (dryL * dryL + dryR * dryR)
            val wetSq = 0.5 * (preTrimL * preTrimL + preTrimR * preTrimR)
            rmsDry += (drySq - rmsDry) * rmsCoeff
            rmsWet += (wetSq - rmsWet) * rmsCoeff
            if (state.autoTrim && rmsWet > 1e-6 && rmsDry > 1e-6) {
                val targetAuto = sqrt(rmsDry / rmsWet).coerceIn(0.36, 1.35)
                autoGain += (targetAuto - autoGain) * 0.0008
            } else {
                autoGain += (1.0 - autoGain) * 0.002
            }

            val bm = smoothMix * smoothBypass
            val totalTrim = smoothTrim * autoGain
            val outL = dryL * (1.0 - bm) + preTrimL * totalTrim * bm
            val outR = dryR * (1.0 - bm) + preTrimR * totalTrim * bm

            val fL = if (outL.isFinite()) outL.toFloat().coerceIn(-1.2f, 1.2f) else 0f
            val fR = if (outR.isFinite()) outR.toFloat().coerceIn(-1.2f, 1.2f) else 0f
            l[i] = fL; r[i] = fR

            val spk = max(abs(fL), abs(fR))
            if (spk > pk) pk = spk
            sumSq += (fL * fL + fR * fR) * 0.5
        }

        val safeCount = count.coerceAtLeast(1)
        val pDb = (20f * log10(max(pk, 1e-4f))).coerceIn(-60f, 6f)
        val rms = sqrt(sumSq / safeCount).toFloat()
        val rDb = (20f * log10(max(rms, 1e-4f))).coerceIn(-60f, 6f)
        meterPeakDb = pDb
        meterRmsDb = rDb
        meterPeakHoldDb = if (pDb > meterPeakHoldDb) pDb else (meterPeakHoldDb - 0.15f).coerceAtLeast(-60f)
        isClipping = pk >= 0.99f
        activityAmt = ((smoothMid + smoothHigh) * 0.5).toFloat().coerceIn(0f, 1f)
        sibGuardDb = if (state.sibilanceGuard) (20f * log10(max(minSibGain.toFloat(), 1e-4f))).coerceIn(-12f, 0f) else 0f
        airBoostAmt = (sqrt(sumAddEnergy / safeCount).toFloat() * 4.5f).coerceIn(0f, 1f)
        autoTrimDb = (20f * log10(max(autoGain.toFloat(), 1e-4f))).coerceIn(-9f, 3f)
        return 0f
    }
}
