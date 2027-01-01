package com.example.audio

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.sqrt
import kotlin.math.tanh

/**
 * Real-time KOBIR FRESH AIR Intelligent Dynamic Air & Harmonic Enhancer.
 * Runs two genuinely independent parallel dynamic frequency paths (MID AIR high-mid presence
 * and HIGH AIR super-high sparkle) with dynamic harshness-prevention compression,
 * optional even-order harmonic module with bypass, M/S mode, and curved Peak/RMS/Clip telemetry!
 */
class KobirFreshAirEngine(private var sr: Double = 48000.0) {
    private val midHpL = DoubleBiquad(); private val midHpR = DoubleBiquad()
    private val midPeakL = DoubleBiquad(); private val midPeakR = DoubleBiquad()
    private val highHpL = DoubleBiquad(); private val highHpR = DoubleBiquad()
    private val highShelfL = DoubleBiquad(); private val highShelfR = DoubleBiquad()

    private var midEnv = 0.0
    private var highEnv = 0.0
    private var smoothMid = 0.2
    private var smoothHigh = 0.3
    private var smoothTrim = 1.0
    private var smoothMix = 1.0
    private var smoothBypass = 1.0
    private var paramsInit = false
    private var filtersReady = false

    @Volatile var meterPeakDb: Float = -60f
    @Volatile var meterRmsDb: Float = -60f
    @Volatile var meterPeakHoldDb: Float = -60f
    @Volatile var isClipping: Boolean = false
    @Volatile var activityAmt: Float = 0f

    private var nativeHandle: Long = if (KobirV2NativeBridge.isNativeAvailable) {
        runCatching { KobirV2NativeBridge.createFreshAir(sr) }.getOrDefault(0L)
    } else 0L
    private val nativeTel = FloatArray(5)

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
    }

    private fun ensureFilters() {
        if (filtersReady) return
        midHpL.setHighPass(1800.0, sr, 0.7071); midHpR.copyFrom(midHpL)
        midPeakL.setPeaking(3400.0, 6.0, 0.85, sr); midPeakR.copyFrom(midPeakL)
        highHpL.setHighPass(6800.0, sr, 0.7071); highHpR.copyFrom(highHpL)
        highShelfL.setHighShelf(11500.0, 7.5, sr, 0.8); highShelfR.copyFrom(highShelfL)
        filtersReady = true
    }

    fun processBlock(l: FloatArray, r: FloatArray, count: Int, state: FreshAirState): Float {
        if (nativeHandle != 0L && count > 0) {
            KobirV2NativeBridge.processFreshAir(
                nativeHandle, l, r, count,
                state.inputGainDb, state.midAir, state.highAir, state.trimDb,
                state.harmonicEnabled, state.harmonicAmount, state.midSideMode, state.dryWet,
                state.bypass, nativeTel
            )
            meterPeakDb = nativeTel[0]
            meterRmsDb = nativeTel[1]
            meterPeakHoldDb = nativeTel[2]
            isClipping = nativeTel[3] > 0.5f
            activityAmt = nativeTel[4]
            return 0f
        }
        val targetBypass = if (state.bypass) 0.0 else 1.0
        if (targetBypass == 0.0 && smoothBypass < 0.001) {
            smoothBypass = 0.0
            activityAmt = 0f
            return 0f
        }
        ensureFilters()

        val inGain = Math.pow(10.0, state.inputGainDb.coerceIn(-12f, 12f) / 20.0)
        val targetTrim = Math.pow(10.0, state.trimDb.coerceIn(-24f, 12f) / 20.0)
        val targetMid = (state.midAir.coerceIn(0f, 100f) / 100.0) * 1.15
        val targetHigh = (state.highAir.coerceIn(0f, 100f) / 100.0) * 1.25
        val targetMix = state.dryWet.coerceIn(0f, 1f).toDouble()
        if (!paramsInit) {
            smoothMid = targetMid; smoothHigh = targetHigh
            smoothTrim = targetTrim; smoothMix = targetMix
            smoothBypass = targetBypass; paramsInit = true
        }
        val harmOn = state.harmonicEnabled && state.harmonicAmount > 0.01f
        val harmDrive = state.harmonicAmount.coerceIn(0f, 1f).toDouble() * 0.45

        val att = exp(-1.0 / (0.0022 * sr))
        val rel = exp(-1.0 / (0.048 * sr))

        var pk = 0f
        var sumSq = 0.0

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

            // === Parallel Path 1: MID AIR (high-pass -> presence shaping -> dynamic harshness control) ===
            val mL = midPeakL.process(midHpL.process(srcL))
            val mR = midPeakR.process(midHpR.process(srcR))
            val mPk = max(abs(mL), abs(mR))
            midEnv = if (mPk > midEnv) att * midEnv + (1.0 - att) * mPk else rel * midEnv + (1.0 - rel) * mPk
            val mDyn = if (midEnv > 0.14) (0.14 / midEnv).coerceIn(0.45, 1.0) else 1.0

            // === Parallel Path 2: HIGH AIR (high-pass -> super-high sparkle -> dynamic smoothing) ===
            val hL = highShelfL.process(highHpL.process(srcL))
            val hR = highShelfR.process(highHpR.process(srcR))
            val hPk = max(abs(hL), abs(hR))
            highEnv = if (hPk > highEnv) att * highEnv + (1.0 - att) * hPk else rel * highEnv + (1.0 - rel) * hPk
            val hDyn = if (highEnv > 0.10) (0.10 / highEnv).coerceIn(0.40, 1.0) else 1.0

            var addL = mL * mDyn * smoothMid + hL * hDyn * smoothHigh
            var addR = mR * mDyn * smoothMid + hR * hDyn * smoothHigh

            // Optional even-order harmonic warmth module (strictly bypassed when disabled!)
            if (harmOn) {
                addL += tanh(addL * 2.2) * harmDrive + 0.18 * harmDrive * addL * addL
                addR += tanh(addR * 2.2) * harmDrive + 0.18 * harmDrive * addR * addR
            }

            val wetL = (dryL + addL) * smoothTrim
            val wetR = (dryR + addR) * smoothTrim
            val bm = smoothMix * smoothBypass
            val outL = dryL * (1.0 - bm) + wetL * bm
            val outR = dryR * (1.0 - bm) + wetR * bm

            val fL = if (outL.isFinite()) outL.toFloat().coerceIn(-1.2f, 1.2f) else 0f
            val fR = if (outR.isFinite()) outR.toFloat().coerceIn(-1.2f, 1.2f) else 0f
            l[i] = fL; r[i] = fR

            val spk = max(abs(fL), abs(fR))
            if (spk > pk) pk = spk
            sumSq += (fL * fL + fR * fR) * 0.5
        }
        val midAmt = smoothMid
        val highAmt = smoothHigh

        val pDb = (20f * log10(max(pk, 1e-4f))).coerceIn(-60f, 6f)
        val rms = sqrt(sumSq / count.coerceAtLeast(1)).toFloat()
        val rDb = (20f * log10(max(rms, 1e-4f))).coerceIn(-60f, 6f)
        meterPeakDb = pDb
        meterRmsDb = rDb
        meterPeakHoldDb = if (pDb > meterPeakHoldDb) pDb else (meterPeakHoldDb - 0.15f).coerceAtLeast(-60f)
        isClipping = pk >= 0.99f
        activityAmt = ((midAmt + highAmt) * 0.5).toFloat().coerceIn(0f, 1f)
        return 0f
    }
}
