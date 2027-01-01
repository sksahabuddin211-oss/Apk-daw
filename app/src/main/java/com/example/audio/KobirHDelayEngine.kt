package com.example.audio

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.tanh

/**
 * Real-time KOBIR H-DELAY Hybrid Analog/Digital Stereo Delay Engine.
 * Features cubic Hermite fractional delay interpolation (1..3500ms), BPM/HOST/MS sync,
 * ØL / Ping Pong / ØR cross-feedback routing, 0..200% feedback with soft self-oscillation limiter,
 * HiPass/LoPass filters inside the feedback loop, LFO modulation, Lo-Fi bit/sample-rate reduction,
 * 5 Analog modes (OFF/1/2/3/4), Feedback Ducking, Freeze, and smooth VU meter output.
 */
class KobirHDelayEngine(private var sr: Double = 48000.0) {
    private var maxDelaySamples = (sr * 3.6).toInt().coerceAtLeast(16384)
    private var bufL = FloatArray(maxDelaySamples)
    private var bufR = FloatArray(maxDelaySamples)
    private var writeIdx = 0

    private var smoothDelaySmp = (0.32 * sr)
    private var smoothFb = 0.35
    private var smoothMix = 0.3
    private var smoothOutGain = 1.0
    private var smoothBypass = 1.0
    private var delayInitialized = false
    private var lfoPhase = 0.0
    private var modL = 0.0
    private var modR = 0.0
    private var modStepL = 0.0
    private var modStepR = 0.0
    private var duckEnv = 0.0

    // Warm Lo-Fi vintage filter state (no harsh zero-order hold clicks!)
    private var lofiLpL = 0.0
    private var lofiLpR = 0.0

    // Feedback-loop filters
    private val hpL = DoubleBiquad(); private val hpR = DoubleBiquad()
    private val lpL = DoubleBiquad(); private val lpR = DoubleBiquad()
    private var lastHp = -1.0; private var lastLp = -1.0

    // Analog subtle DC/noise
    private var rng = 0x2468ACE1

    @Volatile var meterVuDb: Float = -48f
    @Volatile var clipLed: Boolean = false
    @Volatile var effectiveDelayMs: Float = 320f

    private var nativeHandle: Long = if (KobirV2NativeBridge.isNativeAvailable) {
        runCatching { KobirV2NativeBridge.createHDelay(sr) }.getOrDefault(0L)
    } else 0L
    private val nativeTel = FloatArray(2)

    fun release() {
        val h = nativeHandle
        if (h != 0L) {
            nativeHandle = 0L
            runCatching { KobirV2NativeBridge.destroyHDelay(h) }
        }
    }

    fun setSampleRate(sampleRate: Double) {
        if (abs(sampleRate - sr) < 1.0) return
        sr = sampleRate.coerceIn(22050.0, 192000.0)
        if (nativeHandle != 0L) KobirV2NativeBridge.setSrHDelay(nativeHandle, sr)
        maxDelaySamples = (sr * 3.6).toInt().coerceAtLeast(16384)
        bufL = FloatArray(maxDelaySamples)
        bufR = FloatArray(maxDelaySamples)
        writeIdx = 0
        lastHp = -1.0; lastLp = -1.0
    }

    private fun fastTanh(x: Double): Double {
        if (x > 3.0) return 1.0
        if (x < -3.0) return -1.0
        val x2 = x * x
        return x * (27.0 + x2) / (27.0 + 9.0 * x2)
    }

    private fun readCubic(buf: FloatArray, delaySamples: Double): Double {
        val sz = buf.size
        var pos = writeIdx - delaySamples
        while (pos < 0.0) pos += sz
        val pi = pos.toInt()
        val frac = pos - pi
        var i1 = pi
        if (i1 >= sz) i1 -= sz
        val i0 = if (i1 == 0) sz - 1 else i1 - 1
        var i2 = i1 + 1
        if (i2 >= sz) i2 = 0
        var i3 = i2 + 1
        if (i3 >= sz) i3 = 0
        val y0 = buf[i0].toDouble(); val y1 = buf[i1].toDouble()
        val y2 = buf[i2].toDouble(); val y3 = buf[i3].toDouble()
        val c0 = y1
        val c1 = 0.5 * (y2 - y0)
        val c2 = y0 - 2.5 * y1 + 2.0 * y2 - 0.5 * y3
        val c3 = 0.5 * (y3 - y0) + 1.5 * (y1 - y2)
        return ((c3 * frac + c2) * frac + c1) * frac + c0
    }

    private fun analogColor(x: Double, mode: Int): Double = when (mode) {
        1 -> fastTanh(x * 1.12) / 1.08
        2 -> fastTanh(x * 1.28 + 0.04 * x * x) / 1.18
        3 -> fastTanh(x * 1.48) / 1.32
        4 -> fastTanh(x * 1.72 + 0.08 * x * x) / 1.45
        else -> x
    }

    private fun tinyNoise(): Double {
        rng = rng * 1664525 + 1013904223
        return ((rng ushr 16) and 0xFFFF) / 32768.0 - 1.0
    }

    fun processBlock(l: FloatArray, r: FloatArray, count: Int, state: HDelayState, hostBpm: Float) {
        val targetMs = when (state.syncMode) {
            HDelaySyncMode.MS -> state.delayMs.toDouble().coerceIn(1.0, 3500.0)
            HDelaySyncMode.BPM -> (60000.0 / state.bpmValue.coerceIn(40f, 240f)) * state.noteDiv.beats
            HDelaySyncMode.HOST -> (60000.0 / hostBpm.coerceIn(40f, 240f)) * state.noteDiv.beats
        }.coerceIn(1.0, 3500.0)
        effectiveDelayMs = targetMs.toFloat()

        val h = nativeHandle
        if (h != 0L) {
            KobirV2NativeBridge.processHDelay(
                h, l, r, count,
                effectiveDelayMs, state.feedbackPct, state.stereoMode.ordinal,
                state.modDepthPct, state.modRateKnob, state.hiPassHz, state.loPassHz,
                state.loFi, state.analogMode, state.duckingPct, state.freeze,
                state.dryWetPct, state.outputDb, state.bypass, nativeTel
            )
            meterVuDb = nativeTel[0]
            clipLed = nativeTel[1] > 0.5f
            return
        }

        val targetBypass = if (state.bypass) 0.0 else 1.0
        if (targetBypass == 0.0 && smoothBypass < 0.001) {
            smoothBypass = 0.0
            return
        }

        val hpHz = state.hiPassHz.toDouble().coerceIn(20.0, 20000.0)
        val lpHz = state.loPassHz.toDouble().coerceIn(20.0, minOf(20000.0, sr * 0.46))
        if (abs(hpHz - lastHp) > 4.0) { hpL.setHighPass(hpHz, sr, 0.7071); hpR.copyFrom(hpL); lastHp = hpHz }
        if (abs(lpHz - lastLp) > 12.0) { lpL.setLowPass(lpHz, sr, 0.7071); lpR.copyFrom(lpL); lastLp = lpHz }

        val targetSmp = (targetMs * 0.001 * sr).coerceIn(2.0, maxDelaySamples - 8.0)
        val fb = if (state.freeze) 0.999 else (state.feedbackPct.coerceIn(0f, 200f) / 100.0)
        val targetFb = if (fb > 1.0) 1.0 + (fb - 1.0) * 0.25 else fb
        val targetMix = (state.dryWetPct.coerceIn(0f, 100f) / 100.0)
        val targetOutGain = Math.pow(10.0, state.outputDb.coerceIn(-18f, 18f) / 20.0)

        if (!delayInitialized) {
            smoothDelaySmp = targetSmp
            smoothFb = targetFb
            smoothMix = targetMix
            smoothOutGain = targetOutGain
            smoothBypass = targetBypass
            delayInitialized = true
        }

        val modDepth = (state.modDepthPct.coerceIn(0f, 100f) / 100.0) * (0.0035 * sr)
        val modHz = (0.1 + (state.modRateKnob.coerceIn(0.1f, 6000f) / 6000.0) * 8.0).coerceIn(0.1, 10.0)
        val lfoInc = 2.0 * PI * modHz / sr
        val duckAmt = (state.duckingPct.coerceIn(0f, 100f) / 100.0)
        val attDuck = exp(-1.0 / (0.005 * sr))
        val relDuck = exp(-1.0 / (0.240 * sr))
        val analogNoiseAmp = if (state.analogMode >= 2) 0.00018 * state.analogMode else 0.0
        val lofiAlpha = (1.0 - exp(-2.0 * PI * 3200.0 / sr)).coerceIn(0.1, 0.85)

        var blockPk = 0f

        for (i in 0 until count) {
            val dryL = l[i].toDouble()
            val dryR = r[i].toDouble()

            smoothDelaySmp += (targetSmp - smoothDelaySmp) * 0.0008
            smoothFb += (targetFb - smoothFb) * 0.0025
            smoothMix += (targetMix - smoothMix) * 0.003
            smoothOutGain += (targetOutGain - smoothOutGain) * 0.003
            smoothBypass += (targetBypass - smoothBypass) * 0.005

            val curModL: Double
            val curModR: Double
            if (modDepth >= 0.001) {
                lfoPhase += lfoInc
                if (lfoPhase > 2.0 * PI) lfoPhase -= 2.0 * PI
                if ((i and 7) == 0) {
                    val tL = sin(lfoPhase) * modDepth
                    val tR = sin(lfoPhase + PI * 0.5) * modDepth
                    modStepL = (tL - modL) * 0.125
                    modStepR = (tR - modR) * 0.125
                }
                modL += modStepL
                modR += modStepR
                curModL = modL
                curModR = modR
            } else {
                modL = 0.0; modR = 0.0; modStepL = 0.0; modStepR = 0.0
                curModL = 0.0; curModR = 0.0
            }

            var tapL = readCubic(bufL, (smoothDelaySmp + curModL).coerceIn(2.0, maxDelaySamples - 8.0))
            var tapR = readCubic(bufR, (smoothDelaySmp + curModR).coerceIn(2.0, maxDelaySamples - 8.0))

            // Warm vintage Lo-Fi bandwidth & soft tape saturation (zero harsh buzzing crackle!)
            if (state.loFi) {
                lofiLpL += lofiAlpha * (tapL - lofiLpL)
                lofiLpR += lofiAlpha * (tapR - lofiLpR)
                tapL = fastTanh(lofiLpL * 1.45) / 1.32
                tapR = fastTanh(lofiLpR * 1.45) / 1.32
            }

            if (state.analogMode > 0) {
                tapL = analogColor(tapL + tinyNoise() * analogNoiseAmp, state.analogMode)
                tapR = analogColor(tapR + tinyNoise() * analogNoiseAmp, state.analogMode)
            }
            if (hpHz > 25.0) { tapL = hpL.process(tapL); tapR = hpR.process(tapR) }
            if (lpHz < sr * 0.44) { tapL = lpL.process(tapL); tapR = lpR.process(tapR) }

            val safeTapL = fastTanh(tapL).coerceIn(-1.5, 1.5)
            val safeTapR = fastTanh(tapR).coerceIn(-1.5, 1.5)

            val inInjectL = if (state.freeze) 0.0 else dryL
            val inInjectR = if (state.freeze) 0.0 else dryR

            when (state.stereoMode) {
                HDelayStereoMode.PING_PONG -> {
                    val mono = (inInjectL + inInjectR) * 0.5
                    bufL[writeIdx] = (mono + safeTapR * smoothFb).coerceIn(-3.0, 3.0).toFloat()
                    bufR[writeIdx] = (safeTapL * smoothFb).coerceIn(-3.0, 3.0).toFloat()
                }
                HDelayStereoMode.LEFT -> {
                    bufL[writeIdx] = (inInjectL + safeTapL * smoothFb).coerceIn(-3.0, 3.0).toFloat()
                    bufR[writeIdx] = (inInjectR * 0.35 + safeTapR * smoothFb * 0.72).coerceIn(-3.0, 3.0).toFloat()
                }
                HDelayStereoMode.RIGHT -> {
                    bufL[writeIdx] = (inInjectL * 0.35 + safeTapL * smoothFb * 0.72).coerceIn(-3.0, 3.0).toFloat()
                    bufR[writeIdx] = (inInjectR + safeTapR * smoothFb).coerceIn(-3.0, 3.0).toFloat()
                }
            }
            if (++writeIdx >= maxDelaySamples) writeIdx = 0

            var duckG = 1.0
            if (duckAmt > 0.01) {
                val dp = max(abs(dryL), abs(dryR))
                duckEnv = if (dp > duckEnv) attDuck * duckEnv + (1.0 - attDuck) * dp else relDuck * duckEnv + (1.0 - relDuck) * dp
                duckG = (1.0 - (duckEnv * 4.5 * duckAmt).coerceIn(0.0, 0.85))
            }

            val wetOutL = (dryL * (1.0 - smoothMix * 0.35) + safeTapL * smoothMix * duckG) * smoothOutGain
            val wetOutR = (dryR * (1.0 - smoothMix * 0.35) + safeTapR * smoothMix * duckG) * smoothOutGain
            val outL = dryL * (1.0 - smoothBypass) + wetOutL * smoothBypass
            val outR = dryR * (1.0 - smoothBypass) + wetOutR * smoothBypass
            val fL = if (outL.isFinite()) outL.toFloat().coerceIn(-1.4f, 1.4f) else 0f
            val fR = if (outR.isFinite()) outR.toFloat().coerceIn(-1.4f, 1.4f) else 0f
            l[i] = fL; r[i] = fR
            val pk = max(abs(fL), abs(fR))
            if (pk > blockPk) blockPk = pk
        }

        val vuDb = (20f * log10(max(blockPk, 1e-4f))).coerceIn(-48f, 6f)
        meterVuDb = meterVuDb * 0.62f + vuDb * 0.38f
        clipLed = blockPk >= 0.98f
    }
}
