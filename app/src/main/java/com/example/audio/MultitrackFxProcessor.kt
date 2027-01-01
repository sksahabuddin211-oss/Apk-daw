package com.example.audio

import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.max

/**
 * Version 2 Real-Time Flagship Insert FX Chain Processor (10-slot serial chain per Track or Custom Bus).
 * Dispatches strictly to the 8 zero-lag flagship studio engines:
 * 1. KOBIR_PRO_Q       (24-Band Dynamic / Linear Phase EQ)
 * 2. KOBIR_PRO_DS      (Intelligent Sibilance De-Esser)
 * 3. KOBIR_CLARITY_AI  (Offline Spectral-Neural Voice Cleaner)
 * 4. KOBIR_TUBE_CL1B   (Optical Tube Vocal Compressor)
 * 5. KOBIR_FRESH_AIR   (Dynamic Air & Harmonic Enhancer)
 * 6. KOBIR_VINTAGE_VERB(22-Algo 8-Ch FDN Stereo Reverb)
 * 7. KOBIR_H_DELAY     (Hybrid Analog/Digital Stereo Delay)
 * 8. KOBIR_MASTER_LEVEL(BS.1770 LUFS True-Peak Limiter)
 */
class TrackPluginChainState(private val sr: Float) {
    private val slotStates = mutableMapOf<Int, PluginSlotState>()
    private val activeIdScratch = HashSet<Int>(16)

    // Optional legacy 3-band EQ fallback (zero alloc)
    private val legacyLowL = DoubleBiquad(); private val legacyLowR = DoubleBiquad()
    private val legacyMidL = DoubleBiquad(); private val legacyMidR = DoubleBiquad()
    private val legacyHighL = DoubleBiquad(); private val legacyHighR = DoubleBiquad()
    private var lastLegL = Float.NaN; private var lastLegM = Float.NaN; private var lastLegH = Float.NaN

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

        if (legacyEq.eqEnabled) {
            if (lastLegL.isNaN() || abs(legacyEq.lowDb - lastLegL) > 0.1f) {
                legacyLowL.setLowShelf(160.0, legacyEq.lowDb.toDouble(), sr.toDouble(), 0.7071)
                legacyLowR.copyFrom(legacyLowL); lastLegL = legacyEq.lowDb
            }
            if (lastLegM.isNaN() || abs(legacyEq.midDb - lastLegM) > 0.1f) {
                legacyMidL.setPeaking(1400.0, legacyEq.midDb.toDouble(), 1.0, sr.toDouble())
                legacyMidR.copyFrom(legacyMidL); lastLegM = legacyEq.midDb
            }
            if (lastLegH.isNaN() || abs(legacyEq.highDb - lastLegH) > 0.1f) {
                legacyHighL.setHighShelf(6500.0, legacyEq.highDb.toDouble(), sr.toDouble(), 0.7071)
                legacyHighR.copyFrom(legacyHighL); lastLegH = legacyEq.highDb
            }
            for (i in 0 until count) {
                left[i] = legacyHighL.process(legacyMidL.process(legacyLowL.process(left[i].toDouble()))).toFloat()
                right[i] = legacyHighR.process(legacyMidR.process(legacyLowR.process(right[i].toDouble()))).toFloat()
            }
        }

        activeIdScratch.clear()
        for (i in 0 until plugins.size) {
            val plugin = plugins[i]
            activeIdScratch.add(plugin.id)
            val st = getSlotState(plugin.id, plugin.type)
            val targetMix = if (plugin.enabled) plugin.mix.coerceIn(0f, 1f) else 0f

            // Skip DSP completely only when fully ramped down to bypassed silence (zero pops!)
            if (targetMix <= 0.0005f && st.smoothMix <= 0.0005f) {
                st.smoothMix = 0f
                lastPluginGrDb[plugin.id] = 0f
                lastPluginOutDb[plugin.id] = -60f
                continue
            }

            val gr = st.processWithCrossfade(left, right, count, plugin.id, sr, bpm, targetMix)
            lastPluginGrDb[plugin.id] = gr
            if (gr < worstGr) worstGr = gr

            var outPk = 0f
            for (k in 0 until count) {
                val p = max(abs(left[k]), abs(right[k]))
                if (p > outPk) outPk = p
            }
            lastPluginOutDb[plugin.id] = (20f * log10(max(outPk, 1e-4f))).coerceIn(-60f, 3f)
        }

        // Safely release removed plugin states so native DSP memory stays tiny and leak-free
        if (slotStates.size > activeIdScratch.size) {
            val it = slotStates.entries.iterator()
            while (it.hasNext()) {
                val e = it.next()
                if (e.key !in activeIdScratch) {
                    e.value.release()
                    it.remove()
                }
            }
        }
        lastGainReductionDb = worstGr
    }

    fun latencySamples(plugins: List<DawFxPlugin>): Int = estimateLatencySamples(plugins, sr.toDouble())

    companion object {
        fun estimateLatencySamples(plugins: List<DawFxPlugin>, sr: Double): Int {
            var total = 0
            for (i in 0 until plugins.size) {
                val p = plugins[i]
                if (!p.enabled || p.mix <= 0.001f) continue
                if (p.type == DawPluginType.KOBIR_CLARITY_AI) {
                    val clarityState = KobirV2Store.clarityAi.current(p.id)
                    if (!clarityState.bypass && clarityState.amount > 0.002f) {
                        total += KobirClarityAiEngine.latencySamples(sr)
                    }
                }
            }
            return total
        }
    }

    fun release() {
        for (slot in slotStates.values) {
            slot.release()
        }
        slotStates.clear()
        lastPluginGrDb.clear()
        lastPluginOutDb.clear()
    }

    private fun getSlotState(id: Int, type: DawPluginType): PluginSlotState {
        val existing = slotStates[id]
        if (existing != null && existing.type == type) return existing
        existing?.release()
        val created = PluginSlotState(type, sr)
        slotStates[id] = created
        return created
    }
}

private class PluginSlotState(val type: DawPluginType, sr: Float) {
    private val srD = sr.toDouble()
    private val proQEngine = if (type == DawPluginType.KOBIR_PRO_Q) KobirProQEngine(srD) else null
    private val proQPreL = if (type == DawPluginType.KOBIR_PRO_Q) FloatArray(2048) else FloatArray(0)
    private val proQPreR = if (type == DawPluginType.KOBIR_PRO_Q) FloatArray(2048) else FloatArray(0)
    private val dryBufL = FloatArray(2048)
    private val dryBufR = FloatArray(2048)
    var smoothMix: Float = 0f

    private val proDsEngine = if (type == DawPluginType.KOBIR_PRO_DS) KobirProDsEngine(srD) else null
    private val clarityEngine = if (type == DawPluginType.KOBIR_CLARITY_AI) KobirClarityAiEngine(srD) else null
    private val freshAirEngine = if (type == DawPluginType.KOBIR_FRESH_AIR) KobirFreshAirEngine(srD) else null
    private val vintageVerbEngine = if (type == DawPluginType.KOBIR_VINTAGE_VERB) KobirVintageVerbEngine(srD) else null
    private val hDelayEngine = if (type == DawPluginType.KOBIR_H_DELAY) KobirHDelayEngine(srD) else null
    private val cla2aEngine = if (type == DawPluginType.KOBIR_CLA_2A) KobirCla2aEngine(srD) else null
    private val proC2Engine = if (type == DawPluginType.KOBIR_PRO_C2) KobirProC2Engine(srD) else null
    private val masterLevelEngine = if (type == DawPluginType.KOBIR_MASTER_LEVEL) KobirMasterLevelEngine(srD) else null
    private val proRackEngine = KobirProRackCatalog.specFor(type)?.let { KobirProRackEngine(it.kind, srD) }

    fun release() {
        proQEngine?.release()
        proDsEngine?.release()
        clarityEngine?.release()
        freshAirEngine?.release()
        vintageVerbEngine?.release()
        hDelayEngine?.release()
        cla2aEngine?.release()
        proC2Engine?.release()
        masterLevelEngine?.release()
        proRackEngine?.release()
    }

    fun processWithCrossfade(
        left: FloatArray,
        right: FloatArray,
        count: Int,
        pluginId: Int,
        sr: Float,
        bpm: Float,
        targetMix: Float
    ): Float {
        val safeCount = count.coerceAtMost(dryBufL.size)
        val needBlend = targetMix < 0.999f || abs(smoothMix - targetMix) > 0.001f
        if (needBlend && safeCount > 0) {
            System.arraycopy(left, 0, dryBufL, 0, safeCount)
            System.arraycopy(right, 0, dryBufR, 0, safeCount)
        }
        val gr = process(left, right, count, pluginId, sr, bpm)
        if (needBlend && safeCount > 0) {
            // Zero-copy in-place ~4ms click-free crossfade (eliminates 6x JNI array copies per block)
            val coeff = (1f / (0.004f * sr.coerceAtLeast(8000f))).coerceIn(0.001f, 0.05f)
            var sm = smoothMix
            for (i in 0 until safeCount) {
                sm += (targetMix - sm) * coeff
                val inv = 1f - sm
                left[i] = dryBufL[i] * inv + left[i] * sm
                right[i] = dryBufR[i] * inv + right[i] * sm
            }
            smoothMix = if (abs(sm - targetMix) < 0.0005f) targetMix else sm
        } else {
            smoothMix = targetMix
        }
        return gr
    }

    private fun process(left: FloatArray, right: FloatArray, count: Int, pluginId: Int, sr: Float, bpm: Float): Float {
        val d = sr.toDouble()
        return when (type) {
            DawPluginType.KOBIR_PRO_Q -> {
                val eng = proQEngine ?: return 0f
                eng.setSampleRate(d)
                KobirProQStore.liveEngines[pluginId] = eng
                val state = KobirProQStore.currentState(pluginId)
                val take = count.coerceAtMost(proQPreL.size)
                val wantSpec = state.analyzerMode != ProQAnalyzerMode.OFF && take > 0
                if (wantSpec) {
                    System.arraycopy(left, 0, proQPreL, 0, take)
                    System.arraycopy(right, 0, proQPreR, 0, take)
                }
                val gr = eng.processBlock(left, right, count, state)
                if (wantSpec) {
                    KobirProQStore.spectrumFor(pluginId).pushSamples(proQPreL, proQPreR, left, right, take)
                }
                gr
            }
            DawPluginType.KOBIR_PRO_DS -> {
                val eng = proDsEngine ?: return 0f
                eng.setSampleRate(d)
                KobirV2Store.liveProDs[pluginId] = eng
                eng.processBlock(left, right, count, KobirV2Store.proDs.current(pluginId))
            }
            DawPluginType.KOBIR_CLARITY_AI -> {
                val eng = clarityEngine ?: return 0f
                eng.setSampleRate(d)
                KobirV2Store.liveClarity[pluginId] = eng
                eng.processBlock(left, right, count, KobirV2Store.clarityAi.current(pluginId))
            }
            DawPluginType.KOBIR_FRESH_AIR -> {
                val eng = freshAirEngine ?: return 0f
                eng.setSampleRate(d)
                KobirV2Store.liveFreshAir[pluginId] = eng
                eng.processBlock(left, right, count, KobirV2Store.freshAir.current(pluginId))
            }
            DawPluginType.KOBIR_VINTAGE_VERB -> {
                val eng = vintageVerbEngine ?: return 0f
                eng.setSampleRate(d)
                KobirV2Store.liveVintageVerb[pluginId] = eng
                eng.processBlock(left, right, count, KobirV2Store.vintageVerb.current(pluginId))
                0f
            }
            DawPluginType.KOBIR_H_DELAY -> {
                val eng = hDelayEngine ?: return 0f
                eng.setSampleRate(d)
                KobirV2Store.liveHDelay[pluginId] = eng
                eng.processBlock(left, right, count, KobirV2Store.hDelay.current(pluginId), bpm)
                0f
            }
            DawPluginType.KOBIR_CLA_2A -> {
                val eng = cla2aEngine ?: return 0f
                eng.setSampleRate(d)
                KobirCla2aStore.liveEngines[pluginId] = eng
                eng.processBlock(left, right, count, KobirCla2aStore.current(pluginId))
            }
            DawPluginType.KOBIR_PRO_C2 -> {
                val eng = proC2Engine ?: return 0f
                eng.setSampleRate(d)
                ProC2Store.liveEngines[pluginId] = eng
                eng.processBlock(left, right, count, ProC2Store.current(pluginId))
            }
            DawPluginType.KOBIR_MASTER_LEVEL -> {
                val eng = masterLevelEngine ?: return 0f
                eng.setSampleRate(d)
                KobirV2Store.liveMasterLevel[pluginId] = eng
                eng.processBlock(left, right, count, KobirV2Store.masterLevel.current(pluginId))
            }
            else -> {
                val eng = proRackEngine ?: return 0f
                eng.setSampleRate(d)
                KobirProRackStore.liveEngines[pluginId] = eng
                val state = KobirProRackStore.current(eng.kind, pluginId)
                eng.processBlock(left, right, count, state)
            }
        }
    }
}


