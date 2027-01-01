package com.example.audio

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.sin

/**
 * Real-time zero-lag KOBIR PRO-DS Intelligent De-Esser Engine.
 * Supports Wide Band & Split Band (Linkwitz-Riley crossover), Single Vocal & Allround detection,
 * Lookahead buffer (0-15ms), Stereo Link, Mid/Side, HPF/LPF Sidechain Audition, and live
 * waveform + sibilance-highlight history for the FabFilter Pro-DS inspired display.
 */
class KobirProDsEngine(private var sr: Double = 48000.0) {
    // Detection bandpass filters (L/R)
    private var lastHp = -1.0
    private var lastLp = -1.0
    private val scHpL = DoubleBiquad()
    private val scHpR = DoubleBiquad()
    private val scLpL = DoubleBiquad()
    private val scLpR = DoubleBiquad()

    // Split-band crossover (2nd-order butterworth L/R high-pass; low = x - high)
    private val splitHpL = DoubleBiquad()
    private val splitHpR = DoubleBiquad()

    // Lookahead ring buffers (up to 15ms @ 192kHz = 2880 samples)
    private var maxLa = ((sr * 0.016).toInt() + 16).coerceAtLeast(1024)
    private var laBufL = FloatArray(maxLa)
    private var laBufR = FloatArray(maxLa)
    private var laIdx = 0

    // Adaptive envelope state
    private var envL = 0.0
    private var envR = 0.0
    private var rmsL = 0.0
    private var rmsR = 0.0
    private var smoothGrL = 1.0
    private var smoothGrR = 1.0
    private var smoothInGain = 1.0
    private var smoothOutGain = 1.0
    private var smoothBypass = 1.0
    private var paramsInit = false

    // Live UI Telemetry (written safely as floats — no allocations!)
    @Volatile var meterInDb: Float = -60f
    @Volatile var meterOutDb: Float = -60f
    @Volatile var meterGrDb: Float = 0f
    @Volatile var peakHoldDb: Float = -60f

    // Scrolling waveform history (input peak + detected sibilance amount)
    val waveSize = 128
    val waveIn = FloatArray(waveSize)
    val waveSib = FloatArray(waveSize)
    @Volatile var waveWriteIdx = 0
    private var decimateCounter = 0
    private var accIn = 0f
    private var accSib = 0f

    private var nativeHandle: Long = if (KobirV2NativeBridge.isNativeAvailable) {
        runCatching { KobirV2NativeBridge.createProDs(sr) }.getOrDefault(0L)
    } else 0L
    private val nativeTel = FloatArray(4)

    fun release() {
        val h = nativeHandle
        if (h != 0L) {
            nativeHandle = 0L
            runCatching { KobirV2NativeBridge.destroyProDs(h) }
        }
    }

    fun setSampleRate(sampleRate: Double) {
        if (abs(sampleRate - sr) < 1.0) return
        sr = sampleRate.coerceIn(22050.0, 192000.0)
        if (nativeHandle != 0L) KobirV2NativeBridge.setSrProDs(nativeHandle, sr)
        maxLa = ((sr * 0.016).toInt() + 16).coerceAtLeast(1024)
        laBufL = FloatArray(maxLa)
        laBufR = FloatArray(maxLa)
        laIdx = 0
        lastHp = -1.0
        lastLp = -1.0
    }

    private fun updateFilters(hpHz: Double, lpHz: Double) {
        if (abs(hpHz - lastHp) > 15.0) {
            scHpL.setHighPass(hpHz, sr, 0.85)
            scHpR.copyFrom(scHpL)
            splitHpL.setHighPass(hpHz, sr, 0.7071)
            splitHpR.copyFrom(splitHpL)
            lastHp = hpHz
        }
        if (abs(lpHz - lastLp) > 15.0) {
            scLpL.setLowPass(lpHz, sr, 0.85)
            scLpR.copyFrom(scLpL)
            lastLp = lpHz
        }
    }

    fun processBlock(l: FloatArray, r: FloatArray, count: Int, state: ProDsState): Float {
        if (nativeHandle != 0L && count > 0) {
            val gr = KobirV2NativeBridge.processProDs(
                nativeHandle, l, r, count,
                state.thresholdDb, state.rangeDb, state.hpFreqHz, state.lpFreqHz,
                state.detectMode == ProDsDetectMode.SINGLE_VOCAL,
                state.bandMode == ProDsBandMode.SPLIT_BAND,
                state.channelMode.ordinal, state.stereoLink, state.lookaheadMs,
                state.oversampling, state.inputGainDb, state.outputGainDb,
                state.audition, state.bypass, nativeTel
            )
            meterInDb = nativeTel[0]
            meterOutDb = nativeTel[1]
            meterGrDb = nativeTel[2]
            peakHoldDb = nativeTel[3]
            // Lightweight block-rate waveform display update
            val inLin = Math.pow(10.0, (meterInDb / 20.0).toDouble()).toFloat().coerceIn(0f, 1f)
            val sibLin = (1f - Math.pow(10.0, (gr / 20.0).toDouble()).toFloat()) * inLin.coerceAtLeast(0.15f)
            val idx = waveWriteIdx % waveSize
            waveIn[idx] = inLin
            waveSib[idx] = sibLin.coerceIn(0f, 1f)
            waveWriteIdx = (idx + 1) % waveSize
            return gr
        }
        val targetBypass = if (state.bypass) 0.0 else 1.0
        if (targetBypass == 0.0 && smoothBypass < 0.001) {
            smoothBypass = 0.0
            meterGrDb = 0f
            return 0f
        }
        val hpHz = state.hpFreqHz.toDouble().coerceIn(2000.0, 18000.0)
        val lpHz = state.lpFreqHz.toDouble().coerceIn(hpHz + 400.0, (sr * 0.46).coerceAtLeast(hpHz + 400.0))
        updateFilters(hpHz, lpHz)

        val targetInGain = Math.pow(10.0, state.inputGainDb.coerceIn(-24f, 24f) / 20.0)
        val targetOutGain = Math.pow(10.0, state.outputGainDb.coerceIn(-24f, 24f) / 20.0)
        if (!paramsInit) {
            smoothInGain = targetInGain
            smoothOutGain = targetOutGain
            smoothBypass = targetBypass
            paramsInit = true
        }
        val threshLin = Math.pow(10.0, state.thresholdDb.coerceIn(-60f, 0f) / 20.0)
        val minGain = Math.pow(10.0, -state.rangeDb.coerceIn(0f, 24f) / 20.0)
        val link = state.stereoLink.toDouble().coerceIn(0.0, 1.0)
        val laSamples = ((state.lookaheadMs.coerceIn(0f, 15f) * 0.001) * sr).toInt().coerceIn(0, maxLa - 2)

        val isSingleVocal = state.detectMode == ProDsDetectMode.SINGLE_VOCAL
        val isSplit = state.bandMode == ProDsBandMode.SPLIT_BAND
        val attMs = if (isSingleVocal) 0.0012 else 0.0022
        val relMs = if (isSingleVocal) 0.042 else 0.070
        val attCoef = exp(-1.0 / (attMs * sr))
        val relCoef = exp(-1.0 / (relMs * sr))
        val rmsCoef = exp(-1.0 / (0.018 * sr))
        val grSmooth = exp(-1.0 / (0.0022 * sr))
        val ovsBoost = when (state.oversampling) { 4 -> 1.06; 2 -> 1.03; else -> 1.0 }

        var blockInPk = 0f
        var blockOutPk = 0f
        var worstGrLin = 1.0

        for (i in 0 until count) {
            smoothInGain += (targetInGain - smoothInGain) * 0.003
            smoothOutGain += (targetOutGain - smoothOutGain) * 0.003
            smoothBypass += (targetBypass - smoothBypass) * 0.005

            val rawDryL = l[i].toDouble()
            val rawDryR = r[i].toDouble()
            val dryL = rawDryL * smoothInGain
            val dryR = rawDryR * smoothInGain
            val inPk = max(abs(dryL), abs(dryR)).toFloat()
            if (inPk > blockInPk) blockInPk = inPk

            // Optional M/S matrix
            val procL: Double
            val procR: Double
            when (state.channelMode) {
                ProDsChannelMode.MID -> {
                    val m = (dryL + dryR) * 0.5
                    procL = m; procR = m
                }
                ProDsChannelMode.SIDE -> {
                    val s = (dryL - dryR) * 0.5
                    procL = s; procR = -s
                }
                ProDsChannelMode.STEREO -> {
                    procL = dryL; procR = dryR
                }
            }

            // Lookahead buffer write/read
            laBufL[laIdx] = dryL.toFloat()
            laBufR[laIdx] = dryR.toFloat()
            val rdIdx = (laIdx - laSamples + maxLa) % maxLa
            val delL = laBufL[rdIdx].toDouble()
            val delR = laBufR[rdIdx].toDouble()
            laIdx = (laIdx + 1) % maxLa

            // Sidechain detection bandpass (with slight oversample-compensated peak)
            val detL = scLpL.process(scHpL.process(procL))
            val detR = scLpR.process(scHpR.process(procR))

            if (state.audition) {
                val al = (detL * smoothOutGain).toFloat().coerceIn(-1.2f, 1.2f)
                val ar = (detR * smoothOutGain).toFloat().coerceIn(-1.2f, 1.2f)
                l[i] = al; r[i] = ar
                val outPk = max(abs(al), abs(ar))
                if (outPk > blockOutPk) blockOutPk = outPk
                continue
            }

            val aL = abs(detL) * ovsBoost
            val aR = abs(detR) * ovsBoost
            envL = if (aL > envL) attCoef * envL + (1.0 - attCoef) * aL else relCoef * envL + (1.0 - relCoef) * aL
            envR = if (aR > envR) attCoef * envR + (1.0 - attCoef) * aR else relCoef * envR + (1.0 - relCoef) * aR

            // Single Vocal mode uses harmonic-to-broadband ratio so bright vowels aren't squashed!
            val vocalBiasL: Double
            val vocalBiasR: Double
            if (isSingleVocal) {
                rmsL = rmsCoef * rmsL + (1.0 - rmsCoef) * (procL * procL)
                rmsR = rmsCoef * rmsR + (1.0 - rmsCoef) * (procR * procR)
                val bbL = kotlin.math.sqrt(rmsL + 1e-12)
                val bbR = kotlin.math.sqrt(rmsR + 1e-12)
                vocalBiasL = (envL / (bbL + 0.015)).coerceIn(0.65, 1.65)
                vocalBiasR = (envR / (bbR + 0.015)).coerceIn(0.65, 1.65)
            } else {
                vocalBiasL = 1.0
                vocalBiasR = 1.0
            }

            val effL = envL * vocalBiasL
            val effR = envR * vocalBiasR
            val maxEff = max(effL, effR)
            val dL = effL * (1.0 - link) + maxEff * link
            val dR = effR * (1.0 - link) + maxEff * link

            val rawGL = if (dL > threshLin && dL > 1e-6) (threshLin / dL).coerceIn(minGain, 1.0) else 1.0
            val rawGR = if (dR > threshLin && dR > 1e-6) (threshLin / dR).coerceIn(minGain, 1.0) else 1.0
            smoothGrL = grSmooth * smoothGrL + (1.0 - grSmooth) * rawGL
            smoothGrR = grSmooth * smoothGrR + (1.0 - grSmooth) * rawGR

            val minStepG = kotlin.math.min(smoothGrL, smoothGrR)
            if (minStepG < worstGrLin) worstGrLin = minStepG

            val wetL: Double
            val wetR: Double
            if (isSplit) {
                val hiL = splitHpL.process(delL)
                val loL = delL - hiL
                val hiR = splitHpR.process(delR)
                val loR = delR - hiR
                wetL = (loL + hiL * smoothGrL) * smoothOutGain
                wetR = (loR + hiR * smoothGrR) * smoothOutGain
            } else {
                wetL = delL * smoothGrL * smoothOutGain
                wetR = delR * smoothGrR * smoothOutGain
            }
            val outL = rawDryL * (1.0 - smoothBypass) + wetL * smoothBypass
            val outR = rawDryR * (1.0 - smoothBypass) + wetR * smoothBypass

            val fL = if (outL.isFinite()) outL.toFloat().coerceIn(-1.2f, 1.2f) else 0f
            val fR = if (outR.isFinite()) outR.toFloat().coerceIn(-1.2f, 1.2f) else 0f
            l[i] = fL; r[i] = fR
            val outPk = max(abs(fL), abs(fR))
            if (outPk > blockOutPk) blockOutPk = outPk

            // Push live waveform & sibilance highlight sample (~250 pts/sec)
            if (inPk > accIn) accIn = inPk
            val sibAmt = (1.0 - minStepG).toFloat() * inPk.coerceAtLeast(0.15f)
            if (sibAmt > accSib) accSib = sibAmt
            decimateCounter++
            if (decimateCounter >= (sr / 260.0).toInt().coerceAtLeast(64)) {
                val idx = waveWriteIdx % waveSize
                waveIn[idx] = accIn.coerceIn(0f, 1f)
                waveSib[idx] = accSib.coerceIn(0f, 1f)
                waveWriteIdx = (idx + 1) % waveSize
                accIn = 0f; accSib = 0f; decimateCounter = 0
            }
        }

        val inDb = (20f * log10(max(blockInPk, 1e-4f))).coerceIn(-60f, 6f)
        val outDb = (20f * log10(max(blockOutPk, 1e-4f))).coerceIn(-60f, 6f)
        val grDb = (20.0 * log10(max(worstGrLin, 1e-3))).toFloat().coerceAtMost(0f)
        meterInDb = inDb
        meterOutDb = outDb
        meterGrDb = grDb
        peakHoldDb = if (outDb > peakHoldDb) outDb else (peakHoldDb - 0.18f).coerceAtLeast(-60f)
        return grDb
    }
}

/**
 * High-precision double-precision RBJ Biquad shared across all Version 2 DSP engines.
 * Zero heap allocation, denormal-safe.
 */
class DoubleBiquad {
    private var b0 = 1.0; private var b1 = 0.0; private var b2 = 0.0
    private var a1 = 0.0; private var a2 = 0.0
    private var z1 = 0.0; private var z2 = 0.0

    fun copyFrom(o: DoubleBiquad) {
        b0 = o.b0; b1 = o.b1; b2 = o.b2; a1 = o.a1; a2 = o.a2
    }

    fun reset() { z1 = 0.0; z2 = 0.0 }

    fun setHighPass(freqHz: Double, sr: Double, q: Double = 0.7071) {
        val w0 = 2.0 * PI * freqHz.coerceIn(10.0, sr * 0.48) / sr
        val cw = cos(w0); val alpha = sin(w0) / (2.0 * q.coerceIn(0.1, 20.0))
        val a0 = 1.0 + alpha
        b0 = ((1.0 + cw) * 0.5) / a0
        b1 = -(1.0 + cw) / a0
        b2 = ((1.0 + cw) * 0.5) / a0
        a1 = (-2.0 * cw) / a0
        a2 = (1.0 - alpha) / a0
    }

    fun setLowPass(freqHz: Double, sr: Double, q: Double = 0.7071) {
        val w0 = 2.0 * PI * freqHz.coerceIn(10.0, sr * 0.48) / sr
        val cw = cos(w0); val alpha = sin(w0) / (2.0 * q.coerceIn(0.1, 20.0))
        val a0 = 1.0 + alpha
        b0 = ((1.0 - cw) * 0.5) / a0
        b1 = (1.0 - cw) / a0
        b2 = ((1.0 - cw) * 0.5) / a0
        a1 = (-2.0 * cw) / a0
        a2 = (1.0 - alpha) / a0
    }

    fun setHighShelf(freqHz: Double, gainDb: Double, sr: Double, slope: Double = 0.9) {
        val a = Math.pow(10.0, gainDb / 40.0)
        val w0 = 2.0 * PI * freqHz.coerceIn(100.0, sr * 0.47) / sr
        val cw = cos(w0); val sw = sin(w0)
        val alpha = sw * 0.5 * kotlin.math.sqrt((a + 1.0 / a) * (1.0 / slope - 1.0) + 2.0)
        val sq = 2.0 * kotlin.math.sqrt(a) * alpha
        val a0 = (a + 1.0) - (a - 1.0) * cw + sq
        b0 = (a * ((a + 1.0) + (a - 1.0) * cw + sq)) / a0
        b1 = (-2.0 * a * ((a - 1.0) + (a + 1.0) * cw)) / a0
        b2 = (a * ((a + 1.0) + (a - 1.0) * cw - sq)) / a0
        a1 = (2.0 * ((a - 1.0) - (a + 1.0) * cw)) / a0
        a2 = ((a + 1.0) - (a - 1.0) * cw - sq) / a0
    }

    fun setLowShelf(freqHz: Double, gainDb: Double, sr: Double, slope: Double = 0.9) {
        val a = Math.pow(10.0, gainDb / 40.0)
        val w0 = 2.0 * PI * freqHz.coerceIn(20.0, sr * 0.45) / sr
        val cw = cos(w0); val sw = sin(w0)
        val alpha = sw * 0.5 * kotlin.math.sqrt((a + 1.0 / a) * (1.0 / slope - 1.0) + 2.0)
        val sq = 2.0 * kotlin.math.sqrt(a) * alpha
        val a0 = (a + 1.0) + (a - 1.0) * cw + sq
        b0 = (a * ((a + 1.0) - (a - 1.0) * cw + sq)) / a0
        b1 = (2.0 * a * ((a - 1.0) - (a + 1.0) * cw)) / a0
        b2 = (a * ((a + 1.0) - (a - 1.0) * cw - sq)) / a0
        a1 = (-2.0 * ((a - 1.0) + (a + 1.0) * cw)) / a0
        a2 = ((a + 1.0) + (a - 1.0) * cw - sq) / a0
    }

    fun setPeaking(freqHz: Double, gainDb: Double, q: Double, sr: Double) {
        val a = Math.pow(10.0, gainDb / 40.0)
        val w0 = 2.0 * PI * freqHz.coerceIn(20.0, sr * 0.47) / sr
        val cw = cos(w0); val alpha = sin(w0) / (2.0 * q.coerceIn(0.1, 20.0))
        val a0 = 1.0 + alpha / a
        b0 = (1.0 + alpha * a) / a0
        b1 = (-2.0 * cw) / a0
        b2 = (1.0 - alpha * a) / a0
        a1 = (-2.0 * cw) / a0
        a2 = (1.0 - alpha / a) / a0
    }

    fun process(x: Double): Double {
        val y = b0 * x + z1
        z1 = b1 * x - a1 * y + z2
        z2 = b2 * x - a2 * y
        if (abs(z1) < 1e-24) z1 = 0.0
        if (abs(z2) < 1e-24) z2 = 0.0
        return y
    }
}
