package com.example.audio

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

/**
 * JNI bridge to the native C++17 library (app/src/main/cpp/kobir_proq_dsp.cpp).
 * Automatically uses native C++17 when compiled with Android NDK/CMake; otherwise runs
 * the identical double-precision KobirProQEngine seamlessly with zero feature loss.
 */
object KobirProQNativeBridge {
    val isNativeAvailable: Boolean = try {
        System.loadLibrary("kobir_audio")
        true
    } catch (_: Throwable) {
        false
    }

    external fun nativeCreate(sampleRate: Double): Long
    external fun nativeDestroy(handle: Long)
    external fun nativeSetSampleRate(handle: Long, sr: Double)
    external fun nativeSetMode(handle: Long, mode: Int)
    external fun nativeSetChannelModeMs(handle: Long, ms: Boolean)
    external fun nativeSetGlobalBypass(handle: Long, bypass: Boolean)
    external fun nativeSetOutputGainDb(handle: Long, db: Double)
    external fun nativeSetAutoGain(handle: Long, enabled: Boolean)
    external fun nativeGetAutoGainDb(handle: Long): Float
    external fun nativeSetBand(
        handle: Long, idx: Int,
        enabled: Boolean, solo: Boolean, type: Int, freqHz: Double, gainDb: Double, q: Double,
        slopeDbOct: Int, placement: Int, dynEnabled: Boolean, dynUpward: Boolean,
        dynThresholdDb: Double, dynRangeDb: Double, dynAttackMs: Double, dynReleaseMs: Double,
        dynSidechain: Boolean
    )
    external fun nativeProcessBlock(
        handle: Long, leftArr: FloatArray, rightArr: FloatArray, frames: Int, outDynDeltas: FloatArray
    ): Float
    external fun nativeGetStereoWidth(handle: Long): Float
}

/**
 * Flagship PC-Level Double-Precision Parametric EQ Engine (100% parity with C++17 engine):
 * - True Butterworth cascaded HPF/LPF (exact 1st-order + conjugate pole Qs, 6–96 dB/oct)
 * - Maximally-flat RBJ Low/High Shelf (Q=0.7071 => zero overshoot S=1.0)
 * - True 2x Oversampled Natural Phase de-cramping (flat air shelf up to 20 kHz)
 * - High-res 511-tap symmetric Linear Phase FIR (1024-pt IFFT + Blackman-Harris + delay-matched bypass)
 * - Zipper-free 16-sample sub-block Dynamic EQ & distinct Spectral Dynamics resonance taming
 * - True Band Solo headphone resonance audition
 * - Optical RMS Auto Gain loudness compensation
 */
class KobirProQEngine(sampleRate: Double = 48000.0) {

    class Biquad64 {
        var b0 = 1.0; var b1 = 0.0; var b2 = 0.0; var a1 = 0.0; var a2 = 0.0
        private var z1L = 0.0; private var z2L = 0.0
        private var z1R = 0.0; private var z2R = 0.0

        fun tickL(x: Double): Double {
            val y = b0 * x + z1L
            z1L = b1 * x - a1 * y + z2L
            z2L = b2 * x - a2 * y
            if (abs(z1L) < 1e-24) z1L = 0.0
            if (abs(z2L) < 1e-24) z2L = 0.0
            return y
        }

        fun tickR(x: Double): Double {
            val y = b0 * x + z1R
            z1R = b1 * x - a1 * y + z2R
            z2R = b2 * x - a2 * y
            if (abs(z1R) < 1e-24) z1R = 0.0
            if (abs(z2R) < 1e-24) z2R = 0.0
            return y
        }

        fun reset() { z1L = 0.0; z2L = 0.0; z1R = 0.0; z2R = 0.0 }

        fun setCoeffs(nb0: Double, nb1: Double, nb2: Double, na1: Double, na2: Double) {
            b0 = nb0; b1 = nb1; b2 = nb2; a1 = na1; a2 = na2
        }

        fun magnitudeDb(freqHz: Double, sr: Double): Double {
            val w = 2.0 * PI * freqHz.coerceIn(1.0, sr * 0.499) / sr
            val cosW = cos(w); val sinW = sin(w)
            val cos2W = cos(2.0 * w); val sin2W = sin(2.0 * w)
            val numRe = b0 + b1 * cosW + b2 * cos2W
            val numIm = -b1 * sinW - b2 * sin2W
            val denRe = 1.0 + a1 * cosW + a2 * cos2W
            val denIm = -a1 * sinW - a2 * sin2W
            val numMag = numRe * numRe + numIm * numIm
            val denMag = max(denRe * denRe + denIm * denIm, 1e-18)
            return 10.0 * log10(max(numMag / denMag, 1e-12))
        }
    }

    private var sr = sampleRate.coerceIn(22050.0, 192000.0)
    private var lastState: ProQState = ProQState()
    private val maxStages = 8
    private val firTaps = 511
    private val fftSize = 1024
    private val subBlock = 16

    private val bands = Array(PROQ_MAX_BANDS) { ProQBand(id = it + 1, enabled = false) }
    private val stages = Array(PROQ_MAX_BANDS) { Array(maxStages) { Biquad64() } }
    private val tiltHigh = Array(PROQ_MAX_BANDS) { Array(maxStages) { Biquad64() } }
    private val scFilters = Array(PROQ_MAX_BANDS) { Biquad64() }
    private val soloFilters = Array(PROQ_MAX_BANDS) { Biquad64() }
    private val stageCount = IntArray(PROQ_MAX_BANDS) { 1 }
    private val activeBandIndices = IntArray(PROQ_MAX_BANDS)
    private var activeBandCount = 0
    private val dynEnv = DoubleArray(PROQ_MAX_BANDS)
    val dynDeltaDb = FloatArray(PROQ_MAX_BANDS)

    // Natural Phase 2x OS state
    private val osLp = Biquad64()
    private var prevOsInL = 0.0
    private var prevOsInR = 0.0

    // Optical Auto Gain state
    private var rmsDry = 0.0
    private var rmsWet = 0.0
    private var autoGain = 1.0
    private var specFloorEnv = 0.05

    // Linear-phase 511-tap zero-phase symmetric FIR + delay-matched dry line
    private val firKernel = DoubleArray(firTaps).apply { this[firTaps / 2] = 1.0 }
    private val firHistL = DoubleArray(firTaps)
    private val firHistR = DoubleArray(firTaps)
    private val dryDelayL = DoubleArray(firTaps)
    private val dryDelayR = DoubleArray(firTaps)
    private var firWriteIdx = 0
    private var firDirty = true

    private var smoothOutGain = 1.0
    private var smoothBypassMix = 1.0
    @Volatile var stereoWidth: Float = 1.0f
        private set
    @Volatile var worstDynGrDb: Float = 0f
        private set
    @Volatile var autoGainDb: Float = 0f
        private set

    private var nativeHandle: Long = if (KobirProQNativeBridge.isNativeAvailable) {
        runCatching { KobirProQNativeBridge.nativeCreate(sr) }.getOrDefault(0L)
    } else 0L
    private var nativeStateSynced: Boolean = false
    private var nativeLastState: ProQState = ProQState()

    init {
        updateOsFilter()
    }

    private fun updateOsFilter() {
        computeRbj(ProQFilterType.LOW_PASS, sr * 0.445, 0.0, 0.70710678, sr * 2.0, osLp)
    }

    fun release() {
        val h = nativeHandle
        if (h != 0L) {
            nativeHandle = 0L
            runCatching { KobirProQNativeBridge.nativeDestroy(h) }
        }
    }

    fun setSampleRate(sampleRate: Double) {
        val next = sampleRate.coerceIn(22050.0, 192000.0)
        if (abs(next - sr) > 1.0) {
            sr = next
            updateOsFilter()
            if (nativeHandle != 0L) {
                KobirProQNativeBridge.nativeSetSampleRate(nativeHandle, sr)
            }
            applyState(lastState)
        }
    }

    private fun syncNativeState(state: ProQState) {
        val h = nativeHandle
        if (h == 0L) return
        if (nativeStateSynced && state === nativeLastState) return
        val prev = nativeLastState
        val first = !nativeStateSynced
        if (first || state.processingMode != prev.processingMode) {
            KobirProQNativeBridge.nativeSetMode(h, state.processingMode.ordinal)
        }
        if (first || state.channelMode != prev.channelMode) {
            KobirProQNativeBridge.nativeSetChannelModeMs(h, state.channelMode == ProQChannelMode.MS)
        }
        if (first || state.globalBypass != prev.globalBypass) {
            KobirProQNativeBridge.nativeSetGlobalBypass(h, state.globalBypass)
        }
        if (first || state.outputGainDb != prev.outputGainDb) {
            KobirProQNativeBridge.nativeSetOutputGainDb(h, state.outputGainDb.toDouble())
        }
        if (first || state.autoGain != prev.autoGain) {
            KobirProQNativeBridge.nativeSetAutoGain(h, state.autoGain)
        }
        if (first || state.bands != prev.bands) {
            val list = state.bands
            for (i in 0 until PROQ_MAX_BANDS) {
                if (i < list.size) {
                    val b = list[i]
                    KobirProQNativeBridge.nativeSetBand(
                        h, i, b.enabled, b.solo, b.type.ordinal, b.freqHz.toDouble(),
                        b.gainDb.toDouble(), b.q.toDouble(), b.slopeDbOct, b.placement.ordinal,
                        b.dynEnabled, b.dynUpward, b.dynThresholdDb.toDouble(), b.dynRangeDb.toDouble(),
                        b.dynAttackMs.toDouble(), b.dynReleaseMs.toDouble(), b.dynSidechain
                    )
                } else {
                    KobirProQNativeBridge.nativeSetBand(
                        h, i, false, false, 0, 1000.0, 0.0, 1.0, 12, 0,
                        false, false, -22.0, -6.0, 12.0, 140.0, false
                    )
                }
            }
        }
        nativeLastState = state
        nativeStateSynced = true
    }

    fun applyState(state: ProQState) {
        val modeChanged = state.processingMode != lastState.processingMode
        val bandsChanged = state.bands != lastState.bands
        lastState = state
        if (!modeChanged && !bandsChanged) return

        val naturalPhase = state.processingMode == ProQProcessingMode.NATURAL_PHASE
        val spectralMode = state.processingMode == ProQProcessingMode.SPECTRAL_DYNAMICS
        val list = state.bands
        var active = 0
        for (i in 0 until PROQ_MAX_BANDS) {
            if (i < list.size) {
                val b = list[i]
                bands[i] = b
                if (b.enabled) {
                    activeBandIndices[active++] = i
                    updateBandCoeffs(i, dynDeltaDb[i].toDouble(), naturalPhase, spectralMode)
                } else {
                    dynEnv[i] = 0.0
                    dynDeltaDb[i] = 0f
                }
            } else if (bands[i].enabled) {
                bands[i] = bands[i].copy(enabled = false)
                dynEnv[i] = 0.0
                dynDeltaDb[i] = 0f
            }
        }
        activeBandCount = active
        firDirty = true
    }

    fun reset() {
        for (i in 0 until PROQ_MAX_BANDS) {
            dynEnv[i] = 0.0
            dynDeltaDb[i] = 0f
            scFilters[i].reset()
            soloFilters[i].reset()
            for (s in 0 until maxStages) {
                stages[i][s].reset()
                tiltHigh[i][s].reset()
            }
        }
        osLp.reset()
        prevOsInL = 0.0; prevOsInR = 0.0
        rmsDry = 0.0; rmsWet = 0.0; autoGain = 1.0
        specFloorEnv = 0.05
        firHistL.fill(0.0); firHistR.fill(0.0)
        dryDelayL.fill(0.0); dryDelayR.fill(0.0)
        firWriteIdx = 0
    }

    fun processBlock(
        left: FloatArray,
        right: FloatArray,
        frames: Int,
        state: ProQState,
        sidechainL: FloatArray? = null,
        sidechainR: FloatArray? = null
    ): Float {
        if (frames <= 0) return 0f
        if (nativeHandle != 0L && sidechainL == null && sidechainR == null) {
            syncNativeState(state)
            val gr = KobirProQNativeBridge.nativeProcessBlock(nativeHandle, left, right, frames, dynDeltaDb)
            worstDynGrDb = gr
            stereoWidth = KobirProQNativeBridge.nativeGetStereoWidth(nativeHandle)
            autoGainDb = KobirProQNativeBridge.nativeGetAutoGainDb(nativeHandle)
            return gr
        }
        applyState(state)

        val mode = state.processingMode
        val naturalPhase = mode == ProQProcessingMode.NATURAL_PHASE
        val spectralMode = mode == ProQProcessingMode.SPECTRAL_DYNAMICS
        val dynamicAll = mode == ProQProcessingMode.DYNAMIC_EQ || spectralMode
        val msGlobal = state.channelMode == ProQChannelMode.MS

        val nActive = activeBandCount
        var anySolo = false
        for (ai in 0 until nActive) {
            if (bands[activeBandIndices[ai]].solo) { anySolo = true; break }
        }
        val linearPhase = (mode == ProQProcessingMode.LINEAR_PHASE) && !anySolo

        if (linearPhase && firDirty) {
            rebuildLinearPhaseFir()
        }

        val targetMix = if (state.globalBypass) 0.0 else 1.0
        val targetOutGain = 10.0.pow(state.outputGainDb.coerceIn(-24f, 24f) / 20.0)
        val rmsCoeff = 1.0 - exp(-1.0 / (0.280 * sr))
        val floorCoeff = 1.0 - exp(-1.0 / (0.120 * sr))

        var worstGr = 0f
        var sumM2 = 0.0
        var sumS2 = 0.0
        val half = firTaps / 2

        var pos = 0
        while (pos < frames) {
            val sub = min(subBlock, frames - pos)
            val dt = sub.toDouble() / sr

            if (spectralMode) {
                var bbSq = 0.0
                for (k in 0 until sub) {
                    val mono = 0.5 * (left[pos + k] + right[pos + k])
                    bbSq += mono * mono
                }
                val bbRms = sqrt(bbSq / sub)
                specFloorEnv += (bbRms - specFloorEnv) * (floorCoeff * sub)
                if (abs(specFloorEnv) < 1e-24) specFloorEnv = 0.0
            }

            // Sub-block Dynamic EQ / Spectral Dynamics detection (zipper-free, buffer-size independent)
            for (ai in 0 until nActive) {
                val i = activeBandIndices[ai]
                val b = bands[i]
                if (b.dynEnabled || dynamicAll) {
                    val detL = if (b.dynSidechain && sidechainL != null) sidechainL else left
                    val detR = if (b.dynSidechain && sidechainR != null) sidechainR else right
                    val pl = b.placement
                    var sumSq = 0.0
                    var peak = 0.0
                    for (k in 0 until sub) {
                        val dL = detL[pos + k].toDouble()
                        val dR = detR[pos + k].toDouble()
                        val sig = when (pl) {
                            ProQChannelPlacement.MID -> 0.5 * (dL + dR)
                            ProQChannelPlacement.SIDE -> 0.5 * (dL - dR)
                            ProQChannelPlacement.LEFT -> dL
                            ProQChannelPlacement.RIGHT -> dR
                            ProQChannelPlacement.STEREO -> 0.5 * (dL + dR)
                        }
                        val bp = scFilters[i].tickL(sig)
                        val a = abs(bp)
                        if (a > peak) peak = a
                        sumSq += bp * bp
                    }
                    val rms = sqrt(sumSq / sub)
                    val lvl = 0.55 * rms + 0.45 * peak
                    val att = exp(-dt / max(0.001, b.dynAttackMs * 0.001))
                    val rel = exp(-dt / max(0.005, b.dynReleaseMs * 0.001))
                    val env = if (lvl > dynEnv[i]) att * dynEnv[i] + (1.0 - att) * lvl else rel * dynEnv[i] + (1.0 - rel) * lvl
                    dynEnv[i] = if (abs(env) < 1e-24) 0.0 else env

                    val lvlDb = 20.0 * log10(max(dynEnv[i], 1e-6))
                    var effectiveThresh = b.dynThresholdDb.toDouble()
                    if (spectralMode) {
                        val floorDb = 20.0 * log10(max(specFloorEnv, 1e-4)) - 6.0
                        effectiveThresh = min(effectiveThresh, floorDb)
                    }
                    val over = max(0.0, lvlDb - effectiveThresh)
                    val frac = (over / (if (spectralMode) 12.0 else 18.0)).coerceIn(0.0, 1.0)
                    val rangeMag = if (abs(b.dynRangeDb) > 0.1f) abs(b.dynRangeDb).toDouble() else 4.0
                    val targetDelta = if (b.dynUpward) rangeMag * frac else -rangeMag * frac
                    val smoothRate = 1.0 - exp(-dt / 0.008)
                    val prevDelta = dynDeltaDb[i].toDouble()
                    val nextDelta = prevDelta + (targetDelta - prevDelta) * smoothRate
                    dynDeltaDb[i] = nextDelta.toFloat()
                    if (abs(nextDelta - prevDelta) > 0.025) {
                        updateBandCoeffs(i, nextDelta, naturalPhase, spectralMode)
                    }
                    if (dynDeltaDb[i] < worstGr) worstGr = dynDeltaDb[i]
                } else if (abs(dynDeltaDb[i]) > 0.01f) {
                    dynDeltaDb[i] = 0f
                    updateBandCoeffs(i, 0.0, naturalPhase, spectralMode)
                }
            }

            for (k in 0 until sub) {
                val n = pos + k
                val rawDryL = left[n].toDouble()
                val rawDryR = right[n].toDouble()
                var dryL = rawDryL
                var dryR = rawDryR
                var procL = rawDryL
                var procR = rawDryR

                if (anySolo) {
                    var sL = 0.0; var sR = 0.0
                    for (ai in 0 until nActive) {
                        val i = activeBandIndices[ai]
                        val b = bands[i]
                        if (!b.solo) continue
                        when (b.placement) {
                            ProQChannelPlacement.MID -> {
                                val m = soloFilters[i].tickL(0.5 * (rawDryL + rawDryR))
                                sL += m; sR += m
                            }
                            ProQChannelPlacement.SIDE -> {
                                val s = soloFilters[i].tickR(0.5 * (rawDryL - rawDryR))
                                sL += s; sR -= s
                            }
                            ProQChannelPlacement.LEFT -> sL += soloFilters[i].tickL(rawDryL)
                            ProQChannelPlacement.RIGHT -> sR += soloFilters[i].tickR(rawDryR)
                            ProQChannelPlacement.STEREO -> {
                                sL += soloFilters[i].tickL(rawDryL)
                                sR += soloFilters[i].tickR(rawDryR)
                            }
                        }
                    }
                    procL = sL; procR = sR
                } else if (linearPhase) {
                    firHistL[firWriteIdx] = procL
                    firHistR[firWriteIdx] = procR
                    dryDelayL[firWriteIdx] = rawDryL
                    dryDelayR[firWriteIdx] = rawDryR

                    var dIdx = firWriteIdx - half
                    if (dIdx < 0) dIdx += firTaps
                    dryL = dryDelayL[dIdx]
                    dryR = dryDelayR[dIdx]

                    var accL = 0.0; var accR = 0.0
                    var idx = firWriteIdx
                    for (t in 0 until firTaps) {
                        val kv = firKernel[t]
                        accL += kv * firHistL[idx]
                        accR += kv * firHistR[idx]
                        if (--idx < 0) idx = firTaps - 1
                    }
                    firWriteIdx = (firWriteIdx + 1) % firTaps
                    procL = accL; procR = accR
                } else if (nActive > 0) {
                    fun runBands(sLIn: Double, sRIn: Double): Pair<Double, Double> {
                        var sL = sLIn; var sR = sRIn
                        for (ai in 0 until nActive) {
                            val i = activeBandIndices[ai]
                            val b = bands[i]
                            val pl = b.placement
                            val useMs = msGlobal || pl == ProQChannelPlacement.MID || pl == ProQChannelPlacement.SIDE
                            val nSt = stageCount[i]
                            if (useMs) {
                                var m = 0.5 * (sL + sR)
                                var s = 0.5 * (sL - sR)
                                if (pl == ProQChannelPlacement.STEREO || pl == ProQChannelPlacement.MID) {
                                    for (st in 0 until nSt) {
                                        m = stages[i][st].tickL(m)
                                        if (b.type == ProQFilterType.TILT_SHELF) m = tiltHigh[i][st].tickL(m)
                                    }
                                }
                                if (pl == ProQChannelPlacement.STEREO || pl == ProQChannelPlacement.SIDE) {
                                    for (st in 0 until nSt) {
                                        s = stages[i][st].tickR(s)
                                        if (b.type == ProQFilterType.TILT_SHELF) s = tiltHigh[i][st].tickR(s)
                                    }
                                }
                                sL = m + s; sR = m - s
                            } else {
                                if (pl == ProQChannelPlacement.STEREO || pl == ProQChannelPlacement.LEFT) {
                                    for (st in 0 until nSt) {
                                        sL = stages[i][st].tickL(sL)
                                        if (b.type == ProQFilterType.TILT_SHELF) sL = tiltHigh[i][st].tickL(sL)
                                    }
                                }
                                if (pl == ProQChannelPlacement.STEREO || pl == ProQChannelPlacement.RIGHT) {
                                    for (st in 0 until nSt) {
                                        sR = stages[i][st].tickR(sR)
                                        if (b.type == ProQFilterType.TILT_SHELF) sR = tiltHigh[i][st].tickR(sR)
                                    }
                                }
                            }
                        }
                        return sL to sR
                    }
                    if (naturalPhase) {
                        val midInL = 0.5 * (prevOsInL + procL)
                        val midInR = 0.5 * (prevOsInR + procR)
                        prevOsInL = procL; prevOsInR = procR
                        val (o0L, o0R) = runBands(midInL, midInR)
                        val (o1L, o1R) = runBands(procL, procR)
                        val f0L = osLp.tickL(o0L)
                        val f1L = osLp.tickL(o1L)
                        val f0R = osLp.tickR(o0R)
                        val f1R = osLp.tickR(o1R)
                        procL = 0.5 * (f0L + f1L)
                        procR = 0.5 * (f0R + f1R)
                    } else {
                        val (oL, oR) = runBands(procL, procR)
                        procL = oL; procR = oR
                    }
                }

                // Optical Auto Gain compensation
                val drySq = 0.5 * (dryL * dryL + dryR * dryR)
                val wetSq = 0.5 * (procL * procL + procR * procR)
                rmsDry += (drySq - rmsDry) * rmsCoeff
                rmsWet += (wetSq - rmsWet) * rmsCoeff
                if (state.autoGain && !anySolo && rmsWet > 1e-6 && rmsDry > 1e-6) {
                    val targetAuto = sqrt(rmsDry / rmsWet).coerceIn(0.25, 4.0)
                    autoGain += (targetAuto - autoGain) * 0.0008
                } else {
                    autoGain += (1.0 - autoGain) * 0.002
                }

                smoothBypassMix += (targetMix - smoothBypassMix) * 0.015
                smoothOutGain += (targetOutGain - smoothOutGain) * 0.015

                val outL = (dryL * (1.0 - smoothBypassMix) + procL * autoGain * smoothBypassMix) * smoothOutGain
                val outR = (dryR * (1.0 - smoothBypassMix) + procR * autoGain * smoothBypassMix) * smoothOutGain

                val safeL = if (outL.isFinite()) outL.coerceIn(-1.5, 1.5).toFloat() else 0f
                val safeR = if (outR.isFinite()) outR.coerceIn(-1.5, 1.5).toFloat() else 0f
                left[n] = safeL; right[n] = safeR

                val mv = 0.5 * (safeL + safeR)
                val sv = 0.5 * (safeL - safeR)
                sumM2 += mv * mv; sumS2 += sv * sv
            }
            pos += sub
        }

        worstDynGrDb = worstGr
        autoGainDb = if (state.autoGain) (20f * log10(max(autoGain.toFloat(), 1e-4f))).coerceIn(-12f, 12f) else 0f
        val rmsM = sqrt(sumM2 / max(1, frames))
        val rmsS = sqrt(sumS2 / max(1, frames))
        stereoWidth = ((rmsS / max(rmsM + rmsS, 1e-6)) * 2.0).toFloat().coerceIn(0f, 2f)
        return worstGr
    }

    private fun updateBandCoeffs(idx: Int, dynDelta: Double, naturalPhase: Boolean, spectralMode: Boolean) {
        val b = bands[idx]
        val eqSr = if (naturalPhase) sr * 2.0 else sr
        val totalGain = (b.gainDb + dynDelta).coerceIn(-36.0, 36.0)
        val isCut = b.type == ProQFilterType.HIGH_PASS || b.type == ProQFilterType.LOW_PASS

        val totalOrder = ((b.slopeDbOct + 3) / 6).coerceIn(1, 16)
        val hasFirst = isCut && (totalOrder % 2 == 1)
        val nStages = if (isCut) ((totalOrder / 2) + (if (hasFirst) 1 else 0)).coerceIn(1, maxStages) else 1
        stageCount[idx] = nStages

        val qScale = (b.q / 0.70710678).coerceIn(0.25, 12.0)
        val bellQ = if (spectralMode && b.type == ProQFilterType.BELL && dynDelta < -0.5) {
            (b.q * 1.45).coerceIn(0.5, 16.0)
        } else b.q.toDouble()

        for (s in 0 until nStages) {
            if (b.type == ProQFilterType.TILT_SHELF) {
                computeRbj(ProQFilterType.LOW_SHELF, b.freqHz.toDouble(), -totalGain * 0.5, b.q.toDouble(), eqSr, stages[idx][s])
                computeRbj(ProQFilterType.HIGH_SHELF, b.freqHz.toDouble(), totalGain * 0.5, b.q.toDouble(), eqSr, tiltHigh[idx][s])
            } else if (isCut) {
                if (hasFirst && s == 0) {
                    computeFirstOrderCut(b.type == ProQFilterType.HIGH_PASS, b.freqHz.toDouble(), eqSr, stages[idx][s])
                } else {
                    val isLast = s == nStages - 1
                    val baseQ = butterworthStageQ(totalOrder, s, hasFirst)
                    val stageQ = if (isLast) (baseQ * qScale).coerceIn(0.25, 24.0) else baseQ
                    computeRbj(b.type, b.freqHz.toDouble(), totalGain, stageQ, eqSr, stages[idx][s])
                }
            } else {
                computeRbj(b.type, b.freqHz.toDouble(), totalGain, bellQ, eqSr, stages[idx][s])
            }
        }

        val scQ = if (spectralMode) (b.q * 2.4).coerceIn(1.5, 12.0) else b.q.toDouble().coerceIn(0.6, 8.0)
        computeRbj(ProQFilterType.BAND_PASS, b.freqHz.toDouble(), 0.0, scQ, sr, scFilters[idx])

        when (b.type) {
            ProQFilterType.LOW_SHELF -> computeRbj(ProQFilterType.LOW_PASS, b.freqHz.toDouble(), 0.0, 0.7071, sr, soloFilters[idx])
            ProQFilterType.HIGH_SHELF -> computeRbj(ProQFilterType.HIGH_PASS, b.freqHz.toDouble(), 0.0, 0.7071, sr, soloFilters[idx])
            ProQFilterType.HIGH_PASS, ProQFilterType.LOW_PASS -> computeRbj(ProQFilterType.BAND_PASS, b.freqHz.toDouble(), 0.0, 2.2, sr, soloFilters[idx])
            else -> computeRbj(ProQFilterType.BAND_PASS, b.freqHz.toDouble(), 0.0, b.q.toDouble().coerceIn(0.75, 14.0), sr, soloFilters[idx])
        }
    }

    private fun fftInPlace(re: DoubleArray, im: DoubleArray, inverse: Boolean) {
        val n = fftSize
        var j = 0
        for (i in 0 until n) {
            if (i < j) {
                val tr = re[i]; re[i] = re[j]; re[j] = tr
                val ti = im[i]; im[i] = im[j]; im[j] = ti
            }
            var m = n shr 1
            while (m >= 1 && j >= m) { j -= m; m = m shr 1 }
            j += m
        }
        val sign = if (inverse) 1.0 else -1.0
        var size = 2
        while (size <= n) {
            val half = size shr 1
            val theta = sign * (2.0 * PI / size)
            val wpr = cos(theta); val wpi = sin(theta)
            var i = 0
            while (i < n) {
                var wr = 1.0; var wi = 0.0
                for (k in 0 until half) {
                    val i1 = i + k
                    val i2 = i1 + half
                    val tr = wr * re[i2] - wi * im[i2]
                    val ti = wr * im[i2] + wi * re[i2]
                    re[i2] = re[i1] - tr; im[i2] = im[i1] - ti
                    re[i1] += tr; im[i1] += ti
                    val nextWr = wr * wpr - wi * wpi
                    wi = wr * wpi + wi * wpr
                    wr = nextWr
                }
                i += size
            }
            size = size shl 1
        }
        if (inverse) {
            val invN = 1.0 / n
            for (i in 0 until n) { re[i] *= invN; im[i] *= invN }
        }
    }

    private fun rebuildLinearPhaseFir() {
        val half = firTaps / 2
        val re = DoubleArray(fftSize)
        val im = DoubleArray(fftSize)
        for (k in 0..fftSize / 2) {
            val freq = (k.toDouble() * sr) / fftSize
            var sumDb = 0.0
            for (i in 0 until PROQ_MAX_BANDS) {
                if (!bands[i].enabled) continue
                for (s in 0 until stageCount[i]) {
                    sumDb += stages[i][s].magnitudeDb(max(10.0, freq), sr)
                    if (bands[i].type == ProQFilterType.TILT_SHELF) {
                        sumDb += tiltHigh[i][s].magnitudeDb(max(10.0, freq), sr)
                    }
                }
            }
            val mag = 10.0.pow(sumDb.coerceIn(-42.0, 24.0) / 20.0)
            re[k] = mag
            if (k > 0 && k < fftSize / 2) re[fftSize - k] = mag
        }
        fftInPlace(re, im, true)

        val a0 = 0.35875; val a1 = 0.48829; val a2 = 0.14128; val a3 = 0.01168
        for (idx in 0 until firTaps) {
            val n = idx - half
            val src = if (n < 0) fftSize + n else n
            val w = 2.0 * PI * idx / (firTaps - 1)
            val win = a0 - a1 * cos(w) + a2 * cos(2.0 * w) - a3 * cos(3.0 * w)
            firKernel[idx] = re[src] * win
        }
        firDirty = false
    }

    companion object {
        fun butterworthStageQ(totalOrder: Int, stageIdx: Int, hasFirstOrder: Boolean): Double {
            val num2nd = totalOrder / 2
            val idx = (if (hasFirstOrder) stageIdx - 1 else stageIdx).coerceIn(0, (num2nd - 1).coerceAtLeast(0))
            val angle = PI * (2.0 * idx + 1.0) / (2.0 * totalOrder)
            return 1.0 / max(2.0 * cos(angle), 1e-4)
        }

        fun computeFirstOrderCut(highPass: Boolean, freqHz: Double, sr: Double, out: Biquad64) {
            val fc = freqHz.coerceIn(10.0, sr * 0.485)
            val k = tan(PI * fc / sr)
            val norm = 1.0 / (1.0 + k)
            if (highPass) {
                out.setCoeffs(norm, -norm, 0.0, (k - 1.0) * norm, 0.0)
            } else {
                out.setCoeffs(k * norm, k * norm, 0.0, (k - 1.0) * norm, 0.0)
            }
        }

        fun computeRbj(
            type: ProQFilterType,
            freqHz: Double,
            gainDb: Double,
            q: Double,
            sr: Double,
            out: Biquad64
        ) {
            val nyqLimit = sr * 0.485
            val fc = freqHz.coerceIn(10.0, nyqLimit)
            val w0 = 2.0 * PI * fc / sr
            val cosW = cos(w0)
            val sinW = sin(w0)
            val safeQ = q.coerceIn(0.025, 40.0)
            val alpha = sinW / (2.0 * safeQ)
            val a = 10.0.pow(gainDb.coerceIn(-36.0, 36.0) / 40.0)

            val b0: Double; val b1: Double; val b2: Double
            val a0: Double; val a1: Double; val a2: Double
            when (type) {
                ProQFilterType.BELL -> {
                    b0 = 1.0 + alpha * a; b1 = -2.0 * cosW; b2 = 1.0 - alpha * a
                    a0 = 1.0 + alpha / a; a1 = -2.0 * cosW; a2 = 1.0 - alpha / a
                }
                ProQFilterType.LOW_SHELF -> {
                    val slope = (safeQ / 0.70710678).coerceIn(0.25, 4.0)
                    val invS = 1.0 / slope
                    val sa = 2.0 * sqrt(a) * (sinW * 0.5) * sqrt(max(0.0, (a + 1.0 / a) * (invS - 1.0) + 2.0))
                    b0 = a * ((a + 1.0) - (a - 1.0) * cosW + sa)
                    b1 = 2.0 * a * ((a - 1.0) - (a + 1.0) * cosW)
                    b2 = a * ((a + 1.0) - (a - 1.0) * cosW - sa)
                    a0 = (a + 1.0) + (a - 1.0) * cosW + sa
                    a1 = -2.0 * ((a - 1.0) + (a + 1.0) * cosW)
                    a2 = (a + 1.0) + (a - 1.0) * cosW - sa
                }
                ProQFilterType.HIGH_SHELF -> {
                    val slope = (safeQ / 0.70710678).coerceIn(0.25, 4.0)
                    val invS = 1.0 / slope
                    val sa = 2.0 * sqrt(a) * (sinW * 0.5) * sqrt(max(0.0, (a + 1.0 / a) * (invS - 1.0) + 2.0))
                    b0 = a * ((a + 1.0) + (a - 1.0) * cosW + sa)
                    b1 = -2.0 * a * ((a - 1.0) + (a + 1.0) * cosW)
                    b2 = a * ((a + 1.0) + (a - 1.0) * cosW - sa)
                    a0 = (a + 1.0) - (a - 1.0) * cosW + sa
                    a1 = 2.0 * ((a - 1.0) - (a + 1.0) * cosW)
                    a2 = (a + 1.0) - (a - 1.0) * cosW - sa
                }
                ProQFilterType.HIGH_PASS -> {
                    b0 = (1.0 + cosW) * 0.5; b1 = -(1.0 + cosW); b2 = (1.0 + cosW) * 0.5
                    a0 = 1.0 + alpha; a1 = -2.0 * cosW; a2 = 1.0 - alpha
                }
                ProQFilterType.LOW_PASS -> {
                    b0 = (1.0 - cosW) * 0.5; b1 = 1.0 - cosW; b2 = (1.0 - cosW) * 0.5
                    a0 = 1.0 + alpha; a1 = -2.0 * cosW; a2 = 1.0 - alpha
                }
                ProQFilterType.NOTCH -> {
                    b0 = 1.0; b1 = -2.0 * cosW; b2 = 1.0
                    a0 = 1.0 + alpha; a1 = -2.0 * cosW; a2 = 1.0 - alpha
                }
                ProQFilterType.BAND_PASS -> {
                    b0 = alpha; b1 = 0.0; b2 = -alpha
                    a0 = 1.0 + alpha; a1 = -2.0 * cosW; a2 = 1.0 - alpha
                }
                ProQFilterType.ALL_PASS -> {
                    b0 = 1.0 - alpha; b1 = -2.0 * cosW; b2 = 1.0 + alpha
                    a0 = 1.0 + alpha; a1 = -2.0 * cosW; a2 = 1.0 - alpha
                }
                ProQFilterType.TILT_SHELF -> {
                    b0 = 1.0; b1 = 0.0; b2 = 0.0; a0 = 1.0; a1 = 0.0; a2 = 0.0
                }
            }
            val invA0 = 1.0 / max(abs(a0), 1e-12)
            out.setCoeffs(b0 * invA0, b1 * invA0, b2 * invA0, a1 * invA0, a2 * invA0)
        }

        /** Evaluates exact dB magnitude response of a single ProQBand at freqHz for pixel-accurate graph rendering. */
        fun evaluateBandMagnitudeDb(
            band: ProQBand,
            freqHz: Double,
            sr: Double,
            naturalPhase: Boolean = false,
            dynDeltaDb: Double = 0.0
        ): Double {
            if (!band.enabled) return 0.0
            val eqSr = if (naturalPhase) sr * 2.0 else sr
            val totalGain = (band.gainDb + dynDeltaDb).coerceIn(-36.0, 36.0)
            val tmp = Biquad64()
            val isCut = band.type == ProQFilterType.HIGH_PASS || band.type == ProQFilterType.LOW_PASS
            return when {
                band.type == ProQFilterType.TILT_SHELF -> {
                    computeRbj(ProQFilterType.LOW_SHELF, band.freqHz.toDouble(), -totalGain * 0.5, band.q.toDouble(), eqSr, tmp)
                    val lo = tmp.magnitudeDb(freqHz, eqSr)
                    computeRbj(ProQFilterType.HIGH_SHELF, band.freqHz.toDouble(), totalGain * 0.5, band.q.toDouble(), eqSr, tmp)
                    lo + tmp.magnitudeDb(freqHz, eqSr)
                }
                isCut -> {
                    val totalOrder = ((band.slopeDbOct + 3) / 6).coerceIn(1, 16)
                    val hasFirst = (totalOrder % 2 == 1)
                    val nStages = ((totalOrder / 2) + (if (hasFirst) 1 else 0)).coerceIn(1, 8)
                    val qScale = (band.q / 0.70710678).coerceIn(0.25, 12.0)
                    var sumDb = 0.0
                    for (s in 0 until nStages) {
                        if (hasFirst && s == 0) {
                            computeFirstOrderCut(band.type == ProQFilterType.HIGH_PASS, band.freqHz.toDouble(), eqSr, tmp)
                        } else {
                            val isLast = s == nStages - 1
                            val baseQ = butterworthStageQ(totalOrder, s, hasFirst)
                            val stageQ = if (isLast) (baseQ * qScale).coerceIn(0.25, 24.0) else baseQ
                            computeRbj(band.type, band.freqHz.toDouble(), totalGain, stageQ, eqSr, tmp)
                        }
                        sumDb += tmp.magnitudeDb(freqHz, eqSr)
                    }
                    sumDb
                }
                else -> {
                    computeRbj(band.type, band.freqHz.toDouble(), totalGain, band.q.toDouble(), eqSr, tmp)
                    tmp.magnitudeDb(freqHz, eqSr)
                }
            }
        }
    }
}
