package com.example.audio

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.tanh

/**
 * PC-Grade Real-Time Vocal Insert FX Chain Processor (10-slot serial chain per track).
 * Features denormal flushing, parameter smoothing (zero zipper noise), hysteresis + hold Noise Gate,
 * dual-stage T4B optical LA-2A compressor, split-band De-Esser, double-buffered stereo Reverb,
 * tone-shaped Echo Delay, low-latency Auto-Pitch, Vocal Air, and True-Peak Limiter.
 */
class TrackPluginChainState(private val sr: Float) {
    private val slotStates = mutableMapOf<Int, PluginSlotState>()
    var lastGainReductionDb: Float = 0f
        private set
    val lastPluginGrDb = mutableMapOf<Int, Float>()
    val lastPluginOutDb = mutableMapOf<Int, Float>()

    fun processBlock(
        left: FloatArray,
        right: FloatArray,
        count: Int,
        plugins: List<DawFxPlugin>,
        legacyEq: DawTrackFx,
        bpm: Float
    ) {
        var worstGr = 0f
        lastPluginGrDb.clear()
        lastPluginOutDb.clear()
        val hasEqPlugin = plugins.any { it.type == DawPluginType.EQ_4 }

        if (legacyEq.eqEnabled && !hasEqPlugin) {
            val st = getSlotState(-1000, DawPluginType.EQ_4)
            st.processEq4(
                left, right, count,
                DawFxPlugin(
                    id = -1000,
                    type = DawPluginType.EQ_4,
                    hpfHz = 25f,
                    lowDb = legacyEq.lowDb,
                    midDb = legacyEq.midDb,
                    highDb = legacyEq.highDb
                ),
                sr
            )
        }

        for (i in 0 until plugins.size) {
            val plugin = plugins[i]
            if (!plugin.enabled) {
                lastPluginGrDb[plugin.id] = 0f
                lastPluginOutDb[plugin.id] = -60f
                continue
            }
            val st = getSlotState(plugin.id, plugin.type)
            when (plugin.type) {
                DawPluginType.KOBIR_PRO_Q -> {
                    val gr = st.processKobirProQ(left, right, count, plugin.id, sr)
                    lastPluginGrDb[plugin.id] = gr
                    if (gr < worstGr) worstGr = gr
                }
                DawPluginType.EQ_4 -> st.processEq4(left, right, count, plugin, sr)
                DawPluginType.REVERB -> st.processReverb(left, right, count, plugin, sr)
                DawPluginType.DE_ESSER -> {
                    val gr = st.processDeEsser(left, right, count, plugin, sr)
                    lastPluginGrDb[plugin.id] = gr
                    if (gr < worstGr) worstGr = gr
                }
                DawPluginType.EXCITER -> st.processVocalAir(left, right, count, plugin, sr)
                DawPluginType.AUTOTUNE -> st.processAutoPitch(left, right, count, plugin)
                DawPluginType.GATE -> {
                    val gr = st.processGate(left, right, count, plugin, sr)
                    lastPluginGrDb[plugin.id] = gr
                    if (gr < worstGr) worstGr = gr
                }
                DawPluginType.COMPRESSOR -> {
                    val gr = st.processLa2aCompressor(left, right, count, plugin, sr)
                    lastPluginGrDb[plugin.id] = gr
                    if (gr < worstGr) worstGr = gr
                }
                DawPluginType.DELAY -> st.processDelay(left, right, count, plugin, sr, bpm)
                DawPluginType.LIMITER -> {
                    val gr = st.processLimiter(left, right, count, plugin, sr)
                    lastPluginGrDb[plugin.id] = gr
                    if (gr < worstGr) worstGr = gr
                }
                else -> {
                    if (plugin.type.bundle == PluginBundle.KS_BANDIL) {
                        val gr = st.processKsPlugin(left, right, count, plugin)
                        lastPluginGrDb[plugin.id] = gr
                        if (gr < worstGr) worstGr = gr
                    }
                }
            }
            var outPk = 0f
            for (k in 0 until count) {
                val p = max(abs(left[k]), abs(right[k]))
                if (p > outPk) outPk = p
            }
            lastPluginOutDb[plugin.id] = (20f * log10(max(outPk, 1e-4f))).coerceIn(-60f, 3f)
        }
        lastGainReductionDb = worstGr
    }

    private fun getSlotState(id: Int, type: DawPluginType): PluginSlotState {
        val existing = slotStates[id]
        if (existing != null && existing.type == type) return existing
        val created = PluginSlotState(type, sr)
        slotStates[id] = created
        return created
    }
}

private class PluginSlotState(val type: DawPluginType, sr: Float) {
    // Flagship Kobir Pro-Q 24-band engine + pre-EQ spectrum scratch buffers (zero alloc on audio thread)
    private val proQEngine = if (type == DawPluginType.KOBIR_PRO_Q) KobirProQEngine(sr.toDouble()) else null
    private val proQPreL = if (type == DawPluginType.KOBIR_PRO_Q) FloatArray(1024) else FloatArray(0)
    private val proQPreR = if (type == DawPluginType.KOBIR_PRO_Q) FloatArray(1024) else FloatArray(0)

    fun processKobirProQ(left: FloatArray, right: FloatArray, count: Int, pluginId: Int, sr: Float): Float {
        val eng = proQEngine ?: return 0f
        eng.setSampleRate(sr.toDouble())
        KobirProQStore.liveEngines[pluginId] = eng
        val state = KobirProQStore.currentState(pluginId)
        val take = count.coerceAtMost(proQPreL.size)
        System.arraycopy(left, 0, proQPreL, 0, take)
        System.arraycopy(right, 0, proQPreR, 0, take)
        val gr = eng.processBlock(left, right, count, state)
        if (state.analyzerMode != ProQAnalyzerMode.OFF && take > 0) {
            KobirProQStore.spectrumFor(pluginId).pushSamples(proQPreL, proQPreR, left, right, take)
        }
        return gr
    }

    // Kobir Pro EQ swept biquads
    private var lastHpf = -1f
    private var lastLowF = -1f
    private var lastLowG = Float.NaN
    private var lastMidF = -1f
    private var lastMidQ = -1f
    private var lastMidG = Float.NaN
    private var lastHighF = -1f
    private var lastHighG = Float.NaN
    private val hpfL = Biquad.highPass(75f, sr, 0.707f)
    private val hpfR = Biquad.highPass(75f, sr, 0.707f)
    private val lowL = Biquad.lowShelf(160f, 0f, sr)
    private val lowR = Biquad.lowShelf(160f, 0f, sr)
    private val midL = Biquad.peaking(1400f, 0f, 1.0f, sr)
    private val midR = Biquad.peaking(1400f, 0f, 1.0f, sr)
    private val highL = Biquad.highShelf(6500f, 0f, sr)
    private val highR = Biquad.highShelf(6500f, 0f, sr)

    // Studio Noise Gate (hysteresis + hold counter + sidechain HPF)
    private var gateEnv = 0f
    private var gateGain = 1f
    private var gateOpen = false
    private var gateHoldSamples = 0
    private val gateScL = Biquad.highPass(140f, sr, 0.707f)
    private val gateScR = Biquad.highPass(140f, sr, 0.707f)

    // LA-2A optical T4B dual-stage release state & gain smoothing
    private var optoEnvFast = 0f
    private var optoEnvSlow = 0f
    private var optoSmoothG = 1f
    private var limGain = 1f
    private var prevPeakL = 0f
    private var prevPeakR = 0f

    // Kobir Reverb (Pre-delay + input HPF + 4 damped combs + 2 all-pass diffusers)
    private val isRev = type == DawPluginType.REVERB
    private val revHpL = Biquad.highPass(160f, sr, 0.707f)
    private val revHpR = Biquad.highPass(160f, sr, 0.707f)
    private val preDelayBufSize = (sr * 0.2f).toInt().coerceAtLeast(256)
    private val preDelayL = FloatArray(if (isRev) preDelayBufSize else 0)
    private val preDelayR = FloatArray(if (isRev) preDelayBufSize else 0)
    private var preDelayWrite = 0
    private val revCombL = if (isRev) intArrayOf(1116, 1277, 1422, 1557).map { FloatArray((it * sr / 44100f).toInt().coerceAtLeast(32)) } else emptyList()
    private val revCombR = if (isRev) intArrayOf(1139, 1301, 1445, 1581).map { FloatArray((it * sr / 44100f).toInt().coerceAtLeast(32)) } else emptyList()
    private val revIdxL = IntArray(4)
    private val revIdxR = IntArray(4)
    private val revLpL = FloatArray(4)
    private val revLpR = FloatArray(4)
    private val revApL = if (isRev) intArrayOf(225, 556).map { FloatArray((it * sr / 44100f).toInt().coerceAtLeast(16)) } else emptyList()
    private val revApR = if (isRev) intArrayOf(241, 579).map { FloatArray((it * sr / 44100f).toInt().coerceAtLeast(16)) } else emptyList()
    private val apIdxL = IntArray(2)
    private val apIdxR = IntArray(2)

    // Stereo Ping-Pong / Tape Echo Delay buffers (up to 1.25s)
    private val delayBufSize = (sr * 1.25f).toInt().coerceAtLeast(1024)
    private val delayBufL = FloatArray(if (type == DawPluginType.DELAY) delayBufSize else 0)
    private val delayBufR = FloatArray(if (type == DawPluginType.DELAY) delayBufSize else 0)
    private var delayWrite = 0
    private var delayLpL = 0f
    private var delayLpR = 0f
    private val dlyHpL = Biquad.highPass(200f, sr, 0.707f)
    private val dlyHpR = Biquad.highPass(200f, sr, 0.707f)

    // Kobir De-Esser split-band state
    private var lastDeEssFreq = -1f
    private val dsHpL = Biquad.highPass(6200f, sr, 0.95f)
    private val dsHpR = Biquad.highPass(6200f, sr, 0.95f)
    private var dsEnv = 0f

    // Kobir Vocal Air harmonic presence filters
    private val airMidL = Biquad.peaking(3200f, 0f, 0.85f, sr)
    private val airMidR = Biquad.peaking(3200f, 0f, 0.85f, sr)
    private val airHighL = Biquad.highShelf(10500f, 0f, sr)
    private val airHighR = Biquad.highShelf(10500f, 0f, sr)
    private var lastAirMid = -1f
    private var lastAirHigh = -1f

    // Kobir Auto-Pitch (low-latency real-time pitch correction)
    private val autoTunerL = if (type == DawPluginType.AUTOTUNE) LiveAutoTune(sr) else null
    private val autoTunerR = if (type == DawPluginType.AUTOTUNE) LiveAutoTune(sr) else null

    // Dedicated KS Pro vocal processor
    private val ksState = if (type.bundle == PluginBundle.KS_BANDIL) KsSlotState(type, sr) else null

    private fun flushDenorm(x: Float): Float = if (abs(x) < 1e-20f) 0f else x

    fun processKsPlugin(l: FloatArray, r: FloatArray, count: Int, p: DawFxPlugin): Float {
        return ksState?.processBlock(l, r, count, p) ?: 0f
    }

    fun processEq4(l: FloatArray, r: FloatArray, count: Int, p: DawFxPlugin, sr: Float) {
        val hpfHz = p.hpfHz.coerceIn(20f, 500f)
        val lowF = p.lowFreqHz.coerceIn(50f, 500f)
        val midF = p.midFreqHz.coerceIn(250f, 6500f)
        val midQ = p.midQ.coerceIn(0.4f, 6.0f)
        val highF = p.highFreqHz.coerceIn(2500f, 16000f)

        if (abs(hpfHz - lastHpf) > 0.8f) {
            val c = Biquad.highPass(hpfHz, sr, 0.707f)
            hpfL.copyCoefficientsFrom(c); hpfR.copyCoefficientsFrom(c); lastHpf = hpfHz
        }
        if (lastLowG.isNaN() || abs(p.lowDb - lastLowG) > 0.08f || abs(lowF - lastLowF) > 1f) {
            val c = Biquad.lowShelf(lowF, p.lowDb.coerceIn(-15f, 15f), sr)
            lowL.copyCoefficientsFrom(c); lowR.copyCoefficientsFrom(c); lastLowG = p.lowDb; lastLowF = lowF
        }
        if (lastMidG.isNaN() || abs(p.midDb - lastMidG) > 0.08f || abs(midF - lastMidF) > 2f || abs(midQ - lastMidQ) > 0.04f) {
            val c = Biquad.peaking(midF, p.midDb.coerceIn(-15f, 15f), midQ, sr)
            midL.copyCoefficientsFrom(c); midR.copyCoefficientsFrom(c); lastMidG = p.midDb; lastMidF = midF; lastMidQ = midQ
        }
        if (lastHighG.isNaN() || abs(p.highDb - lastHighG) > 0.08f || abs(highF - lastHighF) > 5f) {
            val c = Biquad.highShelf(highF, p.highDb.coerceIn(-15f, 15f), sr)
            highL.copyCoefficientsFrom(c); highR.copyCoefficientsFrom(c); lastHighG = p.highDb; lastHighF = highF
        }
        val applyHpf = hpfHz > 26f
        for (i in 0 until count) {
            var sl = l[i]
            var srVal = r[i]
            if (applyHpf) {
                sl = hpfL.process(sl)
                srVal = hpfR.process(srVal)
            }
            l[i] = flushDenorm(highL.process(midL.process(lowL.process(sl))))
            r[i] = flushDenorm(highR.process(midR.process(lowR.process(srVal))))
        }
    }

    /**
     * Kobir Pro Comp — Teletronix LA-2A Optical Leveling Amplifier model with smoothed gain transitions.
     */
    fun processLa2aCompressor(l: FloatArray, r: FloatArray, count: Int, p: DawFxPlugin, sr: Float): Float {
        val prNorm = p.la2aPeakReduction.coerceIn(0f, 100f) / 100f
        val threshDb = -2f - prNorm * 36f
        val ratio = if (p.la2aLimitMode) 12.0f else 3.2f
        val kneeDb = if (p.la2aLimitMode) 3.0f else 8.5f
        val makeupDb = ((p.la2aGain.coerceIn(0f, 100f) - 42f) / 58f) * 16f
        val makeupLin = DspEngine.dbToLinear(makeupDb.coerceIn(-12f, 18f))

        val att = exp(-1f / (0.009f * sr))
        val relFast = exp(-1f / (0.060f * sr))
        val relSlow = exp(-1f / (0.420f * sr))
        var worstGr = 0f

        for (i in 0 until count) {
            val pk = max(abs(l[i]), abs(r[i]))
            optoEnvFast = flushDenorm(if (pk > optoEnvFast) att * optoEnvFast + (1f - att) * pk else relFast * optoEnvFast + (1f - relFast) * pk)
            optoEnvSlow = flushDenorm(if (pk > optoEnvSlow) att * optoEnvSlow + (1f - att) * pk else relSlow * optoEnvSlow + (1f - relSlow) * pk)
            val env = optoEnvFast * 0.62f + optoEnvSlow * 0.38f

            val levelDb = 20f * log10(max(env, 1e-5f))
            val over = levelDb - threshDb
            val grDb = when {
                over <= -kneeDb * 0.5f -> 0f
                over < kneeDb * 0.5f -> {
                    val x = over + kneeDb * 0.5f
                    -((x * x) / (2f * kneeDb)) * (1f - 1f / ratio)
                }
                else -> -over * (1f - 1f / ratio)
            }
            if (grDb < worstGr) worstGr = grDb
            val gTarget = DspEngine.dbToLinear(grDb) * makeupLin
            optoSmoothG += (gTarget - optoSmoothG) * 0.12f
            val wl = l[i] * optoSmoothG
            val wr = r[i] * optoSmoothG
            // Smooth tube saturation (never flips sign on loud peaks)
            val sl = tanh(wl * 1.04f) * 0.98f
            val srOut = tanh(wr * 1.04f) * 0.98f
            l[i] = if (sl.isFinite()) sl.coerceIn(-1.15f, 1.15f) else 0f
            r[i] = if (srOut.isFinite()) srOut.coerceIn(-1.15f, 1.15f) else 0f
        }
        return worstGr
    }

    /**
     * Kobir Reverb — Stereo Algorithmic Vocal Reverb with anti-mud input HPF, pre-delay, 4 damped combs, 2 diffusers.
     */
    fun processReverb(l: FloatArray, r: FloatArray, count: Int, p: DawFxPlugin, sr: Float) {
        if (revCombL.isEmpty()) return
        val mode = p.reverbMode
        val preDelaySamples = ((p.reverbPreDelayMs.coerceIn(0f, 150f) * 0.001f) * sr).toInt().coerceIn(0, preDelayL.size - 2)
        val decayScaled = (p.reverbDecay.coerceIn(0.05f, 0.98f) * mode.sizeScale).coerceIn(0.15f, 0.96f)
        val fb = (0.48f + decayScaled * 0.42f).coerceIn(0.45f, 0.91f)
        val damp = (p.reverbDamping.coerceIn(0f, 0.85f) + mode.dampOffset).coerceIn(0.08f, 0.85f)
        val mix = p.mix.coerceIn(0f, 1f)

        for (i in 0 until count) {
            val dryL = l[i]
            val dryR = r[i]
            preDelayL[preDelayWrite] = flushDenorm(revHpL.process(dryL))
            preDelayR[preDelayWrite] = flushDenorm(revHpR.process(dryR))
            val rPre = (preDelayWrite - preDelaySamples + preDelayL.size) % preDelayL.size
            val inL = preDelayL[rPre]
            val inR = preDelayR[rPre]
            preDelayWrite = (preDelayWrite + 1) % preDelayL.size

            var sumL = 0f
            var sumR = 0f
            for (c in 0 until 4) {
                val bL = revCombL[c]; val iL = revIdxL[c]
                val oL = bL[iL]
                revLpL[c] = flushDenorm(oL * (1f - damp) + revLpL[c] * damp)
                bL[iL] = (inL * 0.25f + revLpL[c] * fb).coerceIn(-3f, 3f)
                revIdxL[c] = (iL + 1) % bL.size
                sumL += oL

                val bR = revCombR[c]; val iR = revIdxR[c]
                val oR = bR[iR]
                revLpR[c] = flushDenorm(oR * (1f - damp) + revLpR[c] * damp)
                bR[iR] = (inR * 0.25f + revLpR[c] * fb).coerceIn(-3f, 3f)
                revIdxR[c] = (iR + 1) % bR.size
                sumR += oR
            }

            var wL = sumL * 0.30f
            var wR = sumR * 0.30f
            for (a in 0 until 2) {
                val apBufL = revApL[a]; val aiL = apIdxL[a]
                val boL = apBufL[aiL]
                val outL = -wL * 0.5f + boL
                apBufL[aiL] = flushDenorm((wL + boL * 0.5f).coerceIn(-3f, 3f))
                apIdxL[a] = (aiL + 1) % apBufL.size
                wL = outL

                val apBufR = revApR[a]; val aiR = apIdxR[a]
                val boR = apBufR[aiR]
                val outR = -wR * 0.5f + boR
                apBufR[aiR] = flushDenorm((wR + boR * 0.5f).coerceIn(-3f, 3f))
                apIdxR[a] = (aiR + 1) % apBufR.size
                wR = outR
            }

            l[i] = dryL * (1f - mix * 0.42f) + wL * mix
            r[i] = dryR * (1f - mix * 0.42f) + wR * mix
        }
    }

    /**
     * Studio Noise Gate with sidechain HPF, 3.5 dB hysteresis, and 45ms hold so vocal tails never chatter!
     */
    fun processGate(l: FloatArray, r: FloatArray, count: Int, p: DawFxPlugin, sr: Float): Float {
        val openThresh = DspEngine.dbToLinear(p.gateThresholdDb.coerceIn(-70f, -10f))
        val closeThresh = openThresh * 0.67f // -3.5 dB hysteresis
        val att = exp(-1f / (0.0012f * sr))
        val rel = exp(-1f / ((p.gateReleaseMs.coerceIn(20f, 600f) * 0.001f) * sr))
        val holdLimit = (0.045f * sr).toInt()
        var minGain = 1f

        for (i in 0 until count) {
            val scL = gateScL.process(l[i])
            val scR = gateScR.process(r[i])
            val pk = max(abs(scL), abs(scR))
            gateEnv = flushDenorm(if (pk > gateEnv) att * gateEnv + (1f - att) * pk else rel * gateEnv + (1f - rel) * pk)

            if (gateEnv >= openThresh) {
                gateOpen = true
                gateHoldSamples = holdLimit
            } else if (gateEnv < closeThresh) {
                if (gateHoldSamples > 0) gateHoldSamples-- else gateOpen = false
            }

            val target = if (gateOpen) 1f else 0.02f
            gateGain = flushDenorm(if (target > gateGain) att * gateGain + (1f - att) * target else rel * gateGain + (1f - rel) * target)
            l[i] *= gateGain
            r[i] *= gateGain
            if (gateGain < minGain) minGain = gateGain
        }
        return (20f * log10(max(minGain, 1e-3f))).coerceAtMost(0f)
    }

    /**
     * Kobir Echo Delay — Clean stereo ping-pong / tape echo with HP/LP tone filtering.
     */
    fun processDelay(l: FloatArray, r: FloatArray, count: Int, p: DawFxPlugin, sr: Float, bpm: Float) {
        if (delayBufL.isEmpty()) return
        val ms = if (p.delayTempoSync) {
            (60000f / bpm.coerceIn(50f, 220f)) * 0.5f
        } else p.delayTimeMs.coerceIn(40f, 1100f)

        val dSamplesL = ((ms * 0.001f) * sr).toInt().coerceIn(64, delayBufL.size - 2)
        val dSamplesR = (((ms + 16f) * 0.001f) * sr).toInt().coerceIn(64, delayBufR.size - 2)
        val fb = p.delayFeedback.coerceIn(0f, 0.78f)
        val mix = p.mix.coerceIn(0f, 1f)
        val lpAlpha = (1f - exp((-2.0 * PI * 4800.0 / sr).toFloat())).coerceIn(0.12f, 0.92f)

        for (i in 0 until count) {
            val rIdxL = (delayWrite - dSamplesL + delayBufL.size) % delayBufL.size
            val rIdxR = (delayWrite - dSamplesR + delayBufR.size) % delayBufR.size
            val tapL = dlyHpL.process(delayBufL[rIdxL])
            val tapR = dlyHpR.process(delayBufR[rIdxR])

            delayLpL = flushDenorm(delayLpL + lpAlpha * (tapL - delayLpL))
            delayLpR = flushDenorm(delayLpR + lpAlpha * (tapR - delayLpR))

            delayBufL[delayWrite] = (l[i] + delayLpR * fb).coerceIn(-3f, 3f)
            delayBufR[delayWrite] = (r[i] + delayLpL * fb).coerceIn(-3f, 3f)

            val ol = l[i] + delayLpL * mix
            val or = r[i] + delayLpR * mix
            l[i] = if (ol.isFinite()) ol.coerceIn(-1.5f, 1.5f) else 0f
            r[i] = if (or.isFinite()) or.coerceIn(-1.5f, 1.5f) else 0f
            delayWrite = (delayWrite + 1) % delayBufL.size
        }
    }

    /**
     * True-Peak Interpolated Brickwall Limiter (catches inter-sample peaks cleanly).
     */
    fun processLimiter(l: FloatArray, r: FloatArray, count: Int, p: DawFxPlugin, sr: Float): Float {
        val ceil = DspEngine.dbToLinear(p.limiterCeilingDb.coerceIn(-12f, -0.1f))
        val rel = exp(-1f / (0.042f * sr))
        var minG = 1f
        for (i in 0 until count) {
            val xl = l[i]; val xr = r[i]
            val interL = abs((xl + prevPeakL) * 0.5f) * 1.06f
            val interR = abs((xr + prevPeakR) * 0.5f) * 1.06f
            prevPeakL = xl; prevPeakR = xr
            val pk = max(max(abs(xl), abs(xr)), max(interL, interR))
            val des = if (pk > ceil) ceil / pk else 1f
            limGain = if (des < limGain) des else rel * limGain + (1f - rel)
            l[i] = (xl * limGain).coerceIn(-ceil, ceil)
            r[i] = (xr * limGain).coerceIn(-ceil, ceil)
            if (limGain < minG) minG = limGain
        }
        return (20f * log10(max(minG, 1e-3f))).coerceAtMost(0f)
    }

    /**
     * Kobir De-Esser — Precision split-band vocal sibilance controller (3 kHz – 10.5 kHz).
     */
    fun processDeEsser(l: FloatArray, r: FloatArray, count: Int, p: DawFxPlugin, sr: Float): Float {
        val freq = p.deEsserFreqHz.coerceIn(3000f, 10500f)
        if (abs(freq - lastDeEssFreq) > 20f) {
            val c = Biquad.highPass(freq, sr, 0.95f)
            dsHpL.copyCoefficientsFrom(c)
            dsHpR.copyCoefficientsFrom(c)
            lastDeEssFreq = freq
        }
        val threshLin = DspEngine.dbToLinear(p.deEsserThresholdDb.coerceIn(-48f, -4f))
        val maxCutLin = DspEngine.dbToLinear(-p.deEsserRangeDb.coerceIn(1f, 20f))
        val att = exp(-1f / (0.0012f * sr))
        val rel = exp(-1f / (0.042f * sr))
        var worstGr = 0f

        for (i in 0 until count) {
            val sL = l[i]; val sR = r[i]
            val sibL = flushDenorm(dsHpL.process(sL))
            val sibR = flushDenorm(dsHpR.process(sR))
            val pk = max(abs(sibL), abs(sibR))
            dsEnv = flushDenorm(if (pk > dsEnv) att * dsEnv + (1f - att) * pk else rel * dsEnv + (1f - rel) * pk)

            val g = if (dsEnv > threshLin && dsEnv > 1e-5f) {
                (threshLin / dsEnv).coerceIn(maxCutLin, 1f)
            } else 1f
            val grDb = 20f * log10(max(g, 1e-3f))
            if (grDb < worstGr) worstGr = grDb

            if (p.deEsserListen) {
                l[i] = sibL
                r[i] = sibR
            } else {
                val cut = 1f - g
                l[i] = (sL - sibL * cut).coerceIn(-1.15f, 1.15f)
                r[i] = (sR - sibR * cut).coerceIn(-1.15f, 1.15f)
            }
        }
        return worstGr.coerceAtMost(0f)
    }

    /**
     * Kobir Vocal Air — Twin-band harmonic air & silky presence enhancer.
     */
    fun processVocalAir(l: FloatArray, r: FloatArray, count: Int, p: DawFxPlugin, sr: Float) {
        val midG = p.airMidGain.coerceIn(0f, 1f) * 9.5f
        val highG = p.airHighGain.coerceIn(0f, 1f) * 12.0f
        if (abs(midG - lastAirMid) > 0.08f) {
            val c = Biquad.peaking(3400f, midG, 0.85f, sr)
            airMidL.copyCoefficientsFrom(c); airMidR.copyCoefficientsFrom(c); lastAirMid = midG
        }
        if (abs(highG - lastAirHigh) > 0.08f) {
            val c = Biquad.highShelf(10000f, highG, sr)
            airHighL.copyCoefficientsFrom(c); airHighR.copyCoefficientsFrom(c); lastAirHigh = highG
        }
        val shimmer = p.airShimmer.coerceIn(0f, 1f) * 0.25f
        val mix = p.mix.coerceIn(0f, 1f)

        for (i in 0 until count) {
            val dL = l[i]; val dR = r[i]
            var wL = flushDenorm(airHighL.process(airMidL.process(dL)))
            var wR = flushDenorm(airHighR.process(airMidR.process(dR)))
            if (shimmer > 0.005f) {
                wL += tanh((wL - dL) * 2.8f) * shimmer
                wR += tanh((wR - dR) * 2.8f) * shimmer
            }
            val outL = dL * (1f - mix * 0.35f) + wL * mix
            val outR = dR * (1f - mix * 0.35f) + wR * mix
            l[i] = if (outL.isFinite()) outL.coerceIn(-1.15f, 1.15f) else 0f
            r[i] = if (outR.isFinite()) outR.coerceIn(-1.15f, 1.15f) else 0f
        }
    }

    /**
     * Kobir Auto-Pitch — Real-time zero-latency mono-optimized vocal pitch correction.
     * Checks mono across the full block to avoid per-sample ring-buffer history switching clicks.
     */
    fun processAutoPitch(l: FloatArray, r: FloatArray, count: Int, p: DawFxPlugin) {
        val tL = autoTunerL ?: return
        val tR = autoTunerR ?: return
        val retune = (p.pitchRetuneMs + p.pitchHumanize * 45f).coerceIn(4f, 180f)
        val mix = p.mix.coerceIn(0f, 1f)
        var isMono = true
        for (i in 0 until count) {
            if (abs(l[i] - r[i]) >= 0.001f) {
                isMono = false
                break
            }
        }
        if (isMono) {
            for (i in 0 until count) {
                val y = tL.processSample(l[i], p.pitchKey, p.pitchScale, retune, mix)
                val safe = if (y.isFinite()) y.coerceIn(-1.15f, 1.15f) else 0f
                l[i] = safe
                r[i] = safe
            }
        } else {
            for (i in 0 until count) {
                val yl = tL.processSample(l[i], p.pitchKey, p.pitchScale, retune, mix)
                val yr = tR.processSample(r[i], p.pitchKey, p.pitchScale, retune, mix)
                l[i] = if (yl.isFinite()) yl.coerceIn(-1.15f, 1.15f) else 0f
                r[i] = if (yr.isFinite()) yr.coerceIn(-1.15f, 1.15f) else 0f
            }
        }
    }
}
