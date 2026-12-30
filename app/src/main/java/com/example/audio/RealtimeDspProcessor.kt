package com.example.audio

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.tanh

/**
 * Stateful, low-latency real-time streaming DSP vocal processor.
 * Runs the entire Effects Studio rack (HPF, Noise Gate, 4-band Parametric EQ, De-Esser,
 * SSL-style Compressor, Tube Saturation, Air Exciter, Plate Reverb, Analog Delay,
 * Auto-Normalize, Peak Limiter) live during AudioTrack playback so every knob and
 * bypass switch responds immediately while listening.
 */
class RealtimeDspProcessor(
    private var sampleRate: Float,
    private var channels: Int
) {
    // Persistent filter banks (one set per channel) so z1/z2 states survive knob tweaks click-free
    private var hpfFilters = Array(channels) { Biquad.highPass(80f, sampleRate, 0.707f) }
    private var lowShelfFilters = Array(channels) { Biquad.lowShelf(120f, 0f, sampleRate) }
    private var lowMidFilters = Array(channels) { Biquad.peaking(380f, 0f, 1.2f, sampleRate) }
    private var presenceFilters = Array(channels) { Biquad.peaking(3200f, 0f, 1.1f, sampleRate) }
    private var highShelfFilters = Array(channels) { Biquad.highShelf(9000f, 0f, sampleRate) }
    private var deEsserBpFilters = Array(channels) { Biquad.bandPass(6500f, 1.8f, sampleRate) }
    private var exciterHpFilters = Array(channels) { Biquad.highPass(4500f, sampleRate, 0.707f) }

    // Persistent dynamic states
    private var deEsserEnv = FloatArray(channels)
    private var compEnvDb = -60f
    private var limiterGain = 1f

    // Adaptive real-time noise gate / floor cleaner state
    private var gateEnv = 0f
    private var gateGain = 1f
    private var noiseFloorTrack = 0.004f

    // Persistent algorithmic reverb network (per channel)
    private var reverbBanks = Array(channels) { ch -> LiveReverbBank(sampleRate, if (ch == 1) 23 else 0) }

    // Persistent Auto-Tune pitch shifters & Vocal Doubler/Chorus LFO delay lines
    private var autoTuners = Array(channels) { LiveAutoTune(sampleRate) }
    private var doublerBufs = Array(channels) { FloatArray((sampleRate * 0.06f).toInt().coerceAtLeast(256)) }
    private var doublerWriteIdx = IntArray(channels)
    private var doublerPhase = DoubleArray(channels) { ch -> if (ch == 1) kotlin.math.PI * 0.75 else 0.0 }

    // Persistent stereo analog delay buffers (up to 1.5s)
    private val maxDelaySeconds = 1.5f
    private var delayBuffers = Array(channels) { FloatArray((sampleRate * maxDelaySeconds).toInt().coerceAtLeast(1024)) }
    private var delayWriteIdx = IntArray(channels)
    private var delayLpState = FloatArray(channels)

    // Smooth wet/dry crossfade state (prevents pops on DRY <-> WET toggle)
    private var currentWetMix = 1f

    // Cache last parameters used to compute filter coefficients (avoid redundant trig math)
    private var lastParams: DspChainParams? = null
    private var lastSampleRate: Float = sampleRate

    // Live gain reduction & pitch telemetry for UI meters
    @Volatile
    var lastGainReductionDb: Float = 0f
        private set

    @Volatile
    var lastDetectedNote: String = "--"
        private set

    fun configure(newSampleRate: Float, newChannels: Int) {
        if (abs(newSampleRate - sampleRate) < 1f && newChannels == channels) return
        sampleRate = newSampleRate.coerceAtLeast(8000f)
        channels = newChannels.coerceIn(1, 2)
        hpfFilters = Array(channels) { Biquad.highPass(80f, sampleRate, 0.707f) }
        lowShelfFilters = Array(channels) { Biquad.lowShelf(120f, 0f, sampleRate) }
        lowMidFilters = Array(channels) { Biquad.peaking(380f, 0f, 1.2f, sampleRate) }
        presenceFilters = Array(channels) { Biquad.peaking(3200f, 0f, 1.1f, sampleRate) }
        highShelfFilters = Array(channels) { Biquad.highShelf(9000f, 0f, sampleRate) }
        deEsserBpFilters = Array(channels) { Biquad.bandPass(6500f, 1.8f, sampleRate) }
        exciterHpFilters = Array(channels) { Biquad.highPass(4500f, sampleRate, 0.707f) }
        deEsserEnv = FloatArray(channels)
        compEnvDb = -60f
        limiterGain = 1f
        gateEnv = 0f
        gateGain = 1f
        noiseFloorTrack = 0.004f
        reverbBanks = Array(channels) { ch -> LiveReverbBank(sampleRate, if (ch == 1) 23 else 0) }
        autoTuners = Array(channels) { LiveAutoTune(sampleRate) }
        doublerBufs = Array(channels) { FloatArray((sampleRate * 0.06f).toInt().coerceAtLeast(256)) }
        doublerWriteIdx = IntArray(channels)
        doublerPhase = DoubleArray(channels) { ch -> if (ch == 1) kotlin.math.PI * 0.75 else 0.0 }
        delayBuffers = Array(channels) { FloatArray((sampleRate * maxDelaySeconds).toInt().coerceAtLeast(1024)) }
        delayWriteIdx = IntArray(channels)
        delayLpState = FloatArray(channels)
        lastParams = null
        lastSampleRate = sampleRate
    }

    fun reset() {
        hpfFilters.forEach { it.resetState() }
        lowShelfFilters.forEach { it.resetState() }
        lowMidFilters.forEach { it.resetState() }
        presenceFilters.forEach { it.resetState() }
        highShelfFilters.forEach { it.resetState() }
        deEsserBpFilters.forEach { it.resetState() }
        exciterHpFilters.forEach { it.resetState() }
        deEsserEnv.fill(0f)
        compEnvDb = -60f
        limiterGain = 1f
        gateEnv = 0f
        gateGain = 1f
        reverbBanks.forEach { it.reset() }
        autoTuners.forEach { it.reset() }
        doublerBufs.forEach { it.fill(0f) }
        doublerWriteIdx.fill(0)
        delayBuffers.forEach { it.fill(0f) }
        delayWriteIdx.fill(0)
        delayLpState.fill(0f)
        lastGainReductionDb = 0f
        lastDetectedNote = "--"
    }

    /**
     * Process an interleaved float buffer in-place.
     *
     * @param buffer Interleaved PCM samples (-1f..1f)
     * @param frameCount Number of audio frames in buffer
     * @param params Current real-time DSP parameters from Effects Studio
     * @param wetActive True for live processed audio (WET), false for dry bypass (DRY)
     * @param normalizeGainLin Pre-calculated peak normalization multiplier for the active track
     */
    fun processBlock(
        buffer: FloatArray,
        frameCount: Int,
        params: DspChainParams,
        wetActive: Boolean,
        dryPeakLinear: Float = 1f
    ) {
        updateCoefficientsIfNeeded(params)

        val chCount = channels
        val sr = sampleRate
        val targetWet = if (wetActive) 1f else 0f
        val wetStep = if (frameCount > 0) (targetWet - currentWetMix) / frameCount else 0f

        // Precompute per-block dynamic coefficients
        val hpfOn = params.hpfEnabled && params.hpfCutoffHz > 20f
        val eqOn = params.eqEnabled
        val lowOn = eqOn && abs(params.lowShelfGainDb) > 0.04f
        val midOn = eqOn && abs(params.lowMidGainDb) > 0.04f
        val presOn = eqOn && abs(params.presenceGainDb) > 0.04f
        val airOn = eqOn && abs(params.highShelfGainDb) > 0.04f

        val gateOn = params.noiseReductionEnabled && params.noiseReductionAmount > 0.01f
        val gateAmount = params.noiseReductionAmount.coerceIn(0f, 0.95f)
        val gateThreshold = 0.008f + gateAmount * 0.045f
        val gateFloorGain = (1f - gateAmount * 0.92f).coerceIn(0.05f, 1f)
        val gateAttack = exp(-1f / (0.004f * sr))
        val gateRelease = exp(-1f / (0.095f * sr))

        val deEssOn = params.deEsserEnabled && params.deEsserAmount > 0.01f
        val deEssThresh = DspEngine.dbToLinear(params.deEsserThresholdDb)
        val deEssAttack = exp(-1f / (0.0015f * sr))
        val deEssRelease = exp(-1f / (0.035f * sr))
        val deEssAmt = params.deEsserAmount.coerceIn(0f, 0.95f) * 0.9f

        val compOn = params.compressorEnabled
        val compAttack = exp(-1f / (max(0.5f, params.compAttackMs) * 0.001f * sr))
        val compRelease = exp(-1f / (max(10f, params.compReleaseMs) * 0.001f * sr))
        val compMakeup = DspEngine.dbToLinear(params.compMakeupDb)
        val compThreshDb = params.compThresholdDb
        val compRatio = params.compRatio.coerceAtLeast(1.01f)
        val kneeDb = 4f
        var maxBlockGrDb = 0f

        val satOn = params.saturationEnabled && params.saturationMix > 0.01f
        val satDrive = 1f + params.saturationDrive.coerceIn(0f, 1f) * 5.0f
        val satMix = params.saturationMix.coerceIn(0f, 1f)
        val satNorm = tanh(satDrive)

        val excOn = params.exciterEnabled && params.exciterAmount > 0.01f
        val excAmt = params.exciterAmount.coerceIn(0f, 1f) * 0.65f

        val tuneOn = params.autoTuneEnabled && params.autoTuneMix > 0.01f
        val dblOn = params.doublerEnabled && params.doublerMix > 0.01f
        val dblBaseDelay = sr * 0.014f
        val dblDepth = (params.doublerDepthMs.coerceIn(0.5f, 15f) * 0.001f) * sr
        val dblPhaseInc = (2.0 * kotlin.math.PI * params.doublerRateHz.coerceIn(0.1f, 5f)) / sr
        val dblMix = params.doublerMix.coerceIn(0f, 1f)
        val dblWidthOffset = kotlin.math.PI * params.doublerWidth.coerceIn(0f, 1f)

        val revOn = params.reverbEnabled && params.reverbMix > 0.01f
        val revFeedback = (0.72f + params.reverbRoomSize.coerceIn(0f, 1f) * 0.24f).coerceAtMost(0.96f)
        val revDamp1 = params.reverbDamping.coerceIn(0f, 0.9f)
        val revDamp2 = 1f - revDamp1
        val revMix = params.reverbMix.coerceIn(0f, 1f)
        val revDryMix = 1f - revMix * 0.5f

        val dlyOn = params.delayEnabled && params.delayMix > 0.01f
        val dlyFeedback = params.delayFeedback.coerceIn(0f, 0.85f)
        val dlyMix = params.delayMix.coerceIn(0f, 0.9f)

        val normOn = params.normalizeEnabled
        val normMul = if (normOn && dryPeakLinear > 1e-4f) {
            val targetLin = DspEngine.dbToLinear(params.normalizeTargetDb.coerceIn(-12f, -0.1f))
            (targetLin / dryPeakLinear).coerceIn(0.25f, 8f)
        } else {
            1f
        }

        val limOn = params.limiterEnabled
        val limCeiling = DspEngine.dbToLinear(params.limiterCeilingDb.coerceIn(-6f, -0.05f))
        val limRelease = exp(-1f / (0.045f * sr))

        val drySample = FloatArray(chCount)
        val wetSample = FloatArray(chCount)

        for (f in 0 until frameCount) {
            val baseIdx = f * chCount
            var framePeakDry = 0f
            for (ch in 0 until chCount) {
                val x = buffer[baseIdx + ch]
                drySample[ch] = x
                val a = abs(x)
                if (a > framePeakDry) framePeakDry = a
            }

            // 1. Update adaptive noise gate envelope (linked stereo)
            if (gateOn) {
                gateEnv = if (framePeakDry > gateEnv) {
                    gateAttack * gateEnv + (1f - gateAttack) * framePeakDry
                } else {
                    gateRelease * gateEnv + (1f - gateRelease) * framePeakDry
                }
                if (gateEnv < noiseFloorTrack * 2f) {
                    noiseFloorTrack = noiseFloorTrack * 0.9995f + gateEnv * 0.0005f
                }
                val effThresh = max(gateThreshold, noiseFloorTrack * 2.5f)
                val targetGate = if (gateEnv >= effThresh) {
                    1f
                } else {
                    val ratio = (gateEnv / effThresh.coerceAtLeast(1e-5f)).coerceIn(0f, 1f)
                    gateFloorGain + (1f - gateFloorGain) * (ratio * ratio)
                }
                val smoothCoeff = if (targetGate > gateGain) gateAttack else gateRelease
                gateGain = smoothCoeff * gateGain + (1f - smoothCoeff) * targetGate
            } else {
                gateGain = 1f
            }

            // 2. Per-channel HPF, Gate, 4-Band EQ, De-Esser
            var compPeak = 0f
            for (ch in 0 until chCount) {
                var s = drySample[ch]
                if (hpfOn) s = hpfFilters[ch].process(s)
                if (gateOn) s *= gateGain
                if (lowOn) s = lowShelfFilters[ch].process(s)
                if (midOn) s = lowMidFilters[ch].process(s)
                if (presOn) s = presenceFilters[ch].process(s)
                if (airOn) s = highShelfFilters[ch].process(s)
                if (deEssOn) {
                    val sib = deEsserBpFilters[ch].process(s)
                    val level = abs(sib)
                    val env = if (level > deEsserEnv[ch]) {
                        deEssAttack * deEsserEnv[ch] + (1f - deEssAttack) * level
                    } else {
                        deEssRelease * deEsserEnv[ch] + (1f - deEssRelease) * level
                    }
                    deEsserEnv[ch] = env
                    if (env > deEssThresh) {
                        val excessDb = 20f * log10(env / deEssThresh)
                        val reductionDb = (excessDb * deEssAmt).coerceAtMost(14f)
                        val gain = DspEngine.dbToLinear(-reductionDb)
                        s -= sib * (1f - gain)
                    }
                }
                wetSample[ch] = s
                val a = abs(s)
                if (a > compPeak) compPeak = a
            }

            // 3. Linked Stereo Vocal Compressor
            if (compOn) {
                val inDb = 20f * log10(max(compPeak, 1e-5f))
                compEnvDb = if (inDb > compEnvDb) {
                    compAttack * compEnvDb + (1f - compAttack) * inDb
                } else {
                    compRelease * compEnvDb + (1f - compRelease) * inDb
                }
                val over = compEnvDb - compThreshDb
                val grDb = when {
                    2f * over < -kneeDb -> 0f
                    2f * abs(over) <= kneeDb -> {
                        val x = over + kneeDb / 2f
                        (1f / compRatio - 1f) * (x * x) / (2f * kneeDb)
                    }
                    else -> (1f / compRatio - 1f) * over
                }
                if (grDb < maxBlockGrDb) maxBlockGrDb = grDb
                val compGain = DspEngine.dbToLinear(grDb) * compMakeup
                for (ch in 0 until chCount) {
                    wetSample[ch] *= compGain
                }
            }

            // 4. Saturation, Air Exciter, Reverb, Analog Delay
            for (ch in 0 until chCount) {
                var s = wetSample[ch]
                if (satOn) {
                    val wet = (tanh(s * satDrive + 0.06f * s * s) - tanh(0.06f * s * s)) / satNorm
                    s = s * (1f - satMix) + wet * satMix
                }
                if (excOn) {
                    val hi = exciterHpFilters[ch].process(s)
                    s += tanh(hi * 3.5f) * excAmt
                }
                if (tuneOn) {
                    s = autoTuners[ch].processSample(
                        input = s,
                        key = params.autoTuneKey,
                        scale = params.autoTuneScale,
                        retuneSpeedMs = params.autoTuneSpeedMs,
                        mix = params.autoTuneMix
                    )
                }
                if (dblOn) {
                    val ring = doublerBufs[ch]
                    val maxD = ring.size
                    var wIdx = doublerWriteIdx[ch]
                    ring[wIdx] = s
                    val ph = doublerPhase[ch] + (if (ch == 1) dblWidthOffset else 0.0)
                    val mod = kotlin.math.sin(ph).toFloat()
                    doublerPhase[ch] = (doublerPhase[ch] + dblPhaseInc) % (2.0 * kotlin.math.PI)
                    val d = (dblBaseDelay + mod * dblDepth).coerceIn(16f, (maxD - 2).toFloat())
                    val rp = wIdx - d
                    val i0 = kotlin.math.floor(rp).toInt()
                    val frac = rp - i0
                    val idx0 = ((i0 % maxD) + maxD) % maxD
                    val idx1 = (idx0 + 1) % maxD
                    val delayed = ring[idx0] * (1f - frac) + ring[idx1] * frac
                    s = s * (1f - dblMix * 0.35f) + delayed * dblMix
                    doublerWriteIdx[ch] = (wIdx + 1) % maxD
                }
                // Feed reverb & analog delay persistently
                if (revOn) {
                    val revOut = reverbBanks[ch].process(s * 0.015f, revFeedback, revDamp1, revDamp2)
                    s = s * revDryMix + revOut * 18f * revMix
                }
                if (dlyOn) {
                    val buf = delayBuffers[ch]
                    val timeMs = params.delayTimeMs + if (ch == 1) 18f else 0f
                    val delaySamples = ((timeMs * 0.001f) * sr).toInt().coerceIn(64, buf.size - 1)
                    val wIdx = delayWriteIdx[ch]
                    val rIdx = (wIdx - delaySamples + buf.size) % buf.size
                    val delayed = buf[rIdx]
                    val lp = delayLpState[ch] * 0.4f + delayed * 0.6f
                    delayLpState[ch] = lp
                    buf[wIdx] = (s + lp * dlyFeedback).coerceIn(-4f, 4f)
                    delayWriteIdx[ch] = (wIdx + 1) % buf.size
                    s += lp * dlyMix
                }
                wetSample[ch] = s * normMul
            }

            // 5. Peak Limiter (linked stereo)
            if (limOn) {
                var peak = 0f
                for (ch in 0 until chCount) {
                    val a = abs(wetSample[ch])
                    if (a > peak) peak = a
                }
                val desiredGain = if (peak > limCeiling) limCeiling / peak else 1f
                limiterGain = if (desiredGain < limiterGain) {
                    desiredGain
                } else {
                    limRelease * limiterGain + (1f - limRelease) * 1f
                }
                for (ch in 0 until chCount) {
                    wetSample[ch] = (wetSample[ch] * limiterGain).coerceIn(-limCeiling, limCeiling)
                }
            } else {
                for (ch in 0 until chCount) {
                    wetSample[ch] = wetSample[ch].coerceIn(-1f, 1f)
                }
            }

            // 6. Click-free DRY <-> WET crossfade output
            currentWetMix = (currentWetMix + wetStep).coerceIn(0f, 1f)
            val wm = currentWetMix
            val dm = 1f - wm
            for (ch in 0 until chCount) {
                buffer[baseIdx + ch] = (drySample[ch] * dm + wetSample[ch] * wm).coerceIn(-1f, 1f)
            }
        }

        lastGainReductionDb = if (compOn) maxBlockGrDb else 0f
        lastDetectedNote = if (tuneOn) autoTuners[0].targetNoteLabel else "--"
    }

    private fun updateCoefficientsIfNeeded(p: DspChainParams) {
        val prev = lastParams
        val srChanged = abs(sampleRate - lastSampleRate) > 1f
        if (prev != null && !srChanged) {
            if (p.hpfCutoffHz != prev.hpfCutoffHz) {
                val c = Biquad.highPass(p.hpfCutoffHz, sampleRate, 0.707f)
                hpfFilters.forEach { it.copyCoefficientsFrom(c) }
            }
            if (p.lowShelfFreqHz != prev.lowShelfFreqHz || p.lowShelfGainDb != prev.lowShelfGainDb) {
                val c = Biquad.lowShelf(p.lowShelfFreqHz, p.lowShelfGainDb, sampleRate)
                lowShelfFilters.forEach { it.copyCoefficientsFrom(c) }
            }
            if (p.lowMidFreqHz != prev.lowMidFreqHz || p.lowMidGainDb != prev.lowMidGainDb || p.lowMidQ != prev.lowMidQ) {
                val c = Biquad.peaking(p.lowMidFreqHz, p.lowMidGainDb, p.lowMidQ, sampleRate)
                lowMidFilters.forEach { it.copyCoefficientsFrom(c) }
            }
            if (p.presenceFreqHz != prev.presenceFreqHz || p.presenceGainDb != prev.presenceGainDb || p.presenceQ != prev.presenceQ) {
                val c = Biquad.peaking(p.presenceFreqHz, p.presenceGainDb, p.presenceQ, sampleRate)
                presenceFilters.forEach { it.copyCoefficientsFrom(c) }
            }
            if (p.highShelfFreqHz != prev.highShelfFreqHz || p.highShelfGainDb != prev.highShelfGainDb) {
                val c = Biquad.highShelf(p.highShelfFreqHz, p.highShelfGainDb, sampleRate)
                highShelfFilters.forEach { it.copyCoefficientsFrom(c) }
            }
            if (p.deEsserFreqHz != prev.deEsserFreqHz) {
                val c = Biquad.bandPass(p.deEsserFreqHz, 1.8f, sampleRate)
                deEsserBpFilters.forEach { it.copyCoefficientsFrom(c) }
            }
            if (p.exciterFreqHz != prev.exciterFreqHz) {
                val c = Biquad.highPass(p.exciterFreqHz, sampleRate, 0.707f)
                exciterHpFilters.forEach { it.copyCoefficientsFrom(c) }
            }
        } else {
            val hpf = Biquad.highPass(p.hpfCutoffHz, sampleRate, 0.707f)
            val low = Biquad.lowShelf(p.lowShelfFreqHz, p.lowShelfGainDb, sampleRate)
            val mid = Biquad.peaking(p.lowMidFreqHz, p.lowMidGainDb, p.lowMidQ, sampleRate)
            val pres = Biquad.peaking(p.presenceFreqHz, p.presenceGainDb, p.presenceQ, sampleRate)
            val air = Biquad.highShelf(p.highShelfFreqHz, p.highShelfGainDb, sampleRate)
            val de = Biquad.bandPass(p.deEsserFreqHz, 1.8f, sampleRate)
            val exc = Biquad.highPass(p.exciterFreqHz, sampleRate, 0.707f)
            hpfFilters.forEach { it.copyCoefficientsFrom(hpf) }
            lowShelfFilters.forEach { it.copyCoefficientsFrom(low) }
            lowMidFilters.forEach { it.copyCoefficientsFrom(mid) }
            presenceFilters.forEach { it.copyCoefficientsFrom(pres) }
            highShelfFilters.forEach { it.copyCoefficientsFrom(air) }
            deEsserBpFilters.forEach { it.copyCoefficientsFrom(de) }
            exciterHpFilters.forEach { it.copyCoefficientsFrom(exc) }
        }
        lastParams = p
        lastSampleRate = sampleRate
    }

    private class LiveReverbBank(sampleRate: Float, stereoSpread: Int) {
        private val scale = sampleRate / 44100f
        private val combs = intArrayOf(1116, 1188, 1277, 1356).map {
            LiveComb(((it + stereoSpread) * scale).toInt().coerceAtLeast(32))
        }
        private val allPasses = intArrayOf(556, 441).map {
            LiveAllPass(((it + stereoSpread) * scale).toInt().coerceAtLeast(16), 0.5f)
        }

        fun process(input: Float, feedback: Float, damp1: Float, damp2: Float): Float {
            var out = 0f
            for (c in combs) {
                out += c.process(input, feedback, damp1, damp2)
            }
            for (ap in allPasses) {
                out = ap.process(out)
            }
            return out
        }

        fun reset() {
            combs.forEach { it.reset() }
            allPasses.forEach { it.reset() }
        }
    }

    private class LiveComb(size: Int) {
        private val buffer = FloatArray(size)
        private var idx = 0
        private var filterStore = 0f

        fun process(input: Float, feedback: Float, damp1: Float, damp2: Float): Float {
            val output = buffer[idx]
            filterStore = output * damp2 + filterStore * damp1
            buffer[idx] = (input + filterStore * feedback).coerceIn(-4f, 4f)
            idx++
            if (idx >= buffer.size) idx = 0
            return output
        }

        fun reset() {
            buffer.fill(0f)
            idx = 0
            filterStore = 0f
        }
    }

    private class LiveAllPass(size: Int, private val feedback: Float) {
        private val buffer = FloatArray(size)
        private var idx = 0

        fun process(input: Float): Float {
            val bufOut = buffer[idx]
            val out = -input + bufOut
            buffer[idx] = (input + bufOut * feedback).coerceIn(-4f, 4f)
            idx++
            if (idx >= buffer.size) idx = 0
            return out
        }

        fun reset() {
            buffer.fill(0f)
            idx = 0
        }
    }
}
