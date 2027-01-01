package com.example.audio

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * High-resolution real-time FFT Spectrum Analyzer (4096 / 8192 / 16384 points)
 * supporting Pre-EQ, Post-EQ, Peak Hold, adjustable speed/resolution, and Reference spectrum capture.
 */
class ProQSpectrumEngine(maxBins: Int = 128) {
    private var ringSize = 16384
    private val ringPre = FloatArray(ringSize)
    private val ringPost = FloatArray(ringSize)
    private var writePos = 0

    private var re = DoubleArray(4096)
    private var im = DoubleArray(4096)
    private var window = FloatArray(4096)
    private var cachedFftSize = 0

    val preSmooth = FloatArray(maxBins)
    val postSmooth = FloatArray(maxBins)
    val peakHold = FloatArray(maxBins)
    val refSpectrum = FloatArray(maxBins)
    @Volatile var hasReference = false
        private set

    fun pushSamples(preL: FloatArray, preR: FloatArray, postL: FloatArray, postR: FloatArray, count: Int) {
        var wp = writePos
        for (i in 0 until count) {
            ringPre[wp] = 0.5f * (preL[i] + preR[i])
            ringPost[wp] = 0.5f * (postL[i] + postR[i])
            wp = (wp + 1) and (ringSize - 1)
        }
        writePos = wp
    }

    fun captureReference() {
        System.arraycopy(postSmooth, 0, refSpectrum, 0, postSmooth.size)
        hasReference = true
    }

    fun clearReference() {
        refSpectrum.fill(0f)
        hasReference = false
    }

    fun compute(fftSize: Int, bins: Int, speed: ProQAnalyzerSpeed, sr: Float): Triple<FloatArray, FloatArray, FloatArray> {
        val n = when (fftSize) {
            16384 -> 16384
            8192 -> 8192
            else -> 4096
        }
        if (n != cachedFftSize) {
            re = DoubleArray(n)
            im = DoubleArray(n)
            window = FloatArray(n) { i ->
                // 4-term Blackman-Harris window for ultra-low spectral leakage
                val p = 2.0 * PI * i / (n - 1)
                (0.35875 - 0.48829 * cos(p) + 0.14128 * cos(2.0 * p) - 0.01168 * cos(3.0 * p)).toFloat()
            }
            cachedFftSize = n
        }

        val outBins = bins.coerceIn(32, preSmooth.size)
        computeSingle(ringPre, n, outBins, sr, speed.decay, preSmooth, trackPeak = false)
        computeSingle(ringPost, n, outBins, sr, speed.decay, postSmooth, trackPeak = true)
        return Triple(preSmooth.copyOf(outBins), postSmooth.copyOf(outBins), peakHold.copyOf(outBins))
    }

    private fun computeSingle(
        ring: FloatArray,
        n: Int,
        outBins: Int,
        sr: Float,
        decay: Float,
        targetSmooth: FloatArray,
        trackPeak: Boolean
    ) {
        val mask = ringSize - 1
        val start = (writePos - n) and mask
        for (i in 0 until n) {
            re[i] = (ring[(start + i) and mask] * window[i]).toDouble()
            im[i] = 0.0
        }
        fftInPlace(re, im)

        val half = n / 2
        val minLog = ln(10.0)
        val maxLog = ln(minOf(30000.0, sr * 0.49))
        val normDiv = n * 0.18

        for (b in 0 until outBins) {
            val f0 = exp(minLog + (b.toDouble() / outBins) * (maxLog - minLog))
            val f1 = exp(minLog + ((b + 1).toDouble() / outBins) * (maxLog - minLog))
            val k0 = ((f0 / sr) * n).toInt().coerceIn(1, half - 1)
            val k1 = ((f1 / sr) * n).toInt().coerceIn(k0 + 1, half)
            var maxMag = 0.0
            for (k in k0..k1) {
                val m = sqrt(re[k] * re[k] + im[k] * im[k])
                if (m > maxMag) maxMag = m
            }
            val db = 20.0 * log10(max(maxMag / normDiv, 1e-6))
            val norm = ((db + 84.0) / 84.0).toFloat().coerceIn(0f, 1f)
            val prev = targetSmooth[b]
            targetSmooth[b] = if (norm > prev) prev * 0.25f + norm * 0.75f else prev * decay + norm * (1f - decay)
            if (trackPeak) {
                peakHold[b] = if (norm >= peakHold[b]) norm else (peakHold[b] - 0.0028f).coerceAtLeast(targetSmooth[b])
            }
        }
    }

    private fun fftInPlace(re: DoubleArray, im: DoubleArray) {
        val n = re.size
        var j = 0
        for (i in 1 until n) {
            var bit = n shr 1
            while ((j and bit) != 0) {
                j = j xor bit
                bit = bit shr 1
            }
            j = j xor bit
            if (i < j) {
                val tr = re[i]; re[i] = re[j]; re[j] = tr
                val ti = im[i]; im[i] = im[j]; im[j] = ti
            }
        }
        var len = 2
        while (len <= n) {
            val ang = -2.0 * PI / len
            val wlenRe = cos(ang)
            val wlenIm = sin(ang)
            var i = 0
            while (i < n) {
                var wRe = 1.0
                var wIm = 0.0
                val halfLen = len / 2
                for (k in 0 until halfLen) {
                    val i1 = i + k
                    val i2 = i1 + halfLen
                    val uRe = re[i1]; val uIm = im[i1]
                    val vRe = re[i2] * wRe - im[i2] * wIm
                    val vIm = re[i2] * wIm + im[i2] * wRe
                    re[i1] = uRe + vRe; im[i1] = uIm + vIm
                    re[i2] = uRe - vRe; im[i2] = uIm - vIm
                    val nextRe = wRe * wlenRe - wIm * wlenIm
                    wIm = wRe * wlenIm + wIm * wlenRe
                    wRe = nextRe
                }
                i += len
            }
            len = len shl 1
        }
    }
}

/**
 * Shared real-time store holding live Pro-Q state, Undo/Redo stacks, A/B Compare slots,
 * Spectrum Analyzer buffers, and custom offline preset serialization per plugin instance ID.
 */
object KobirProQStore {
    private val states = mutableMapOf<Int, MutableStateFlow<ProQState>>()
    private val undoStacks = mutableMapOf<Int, ArrayDeque<ProQState>>()
    private val redoStacks = mutableMapOf<Int, ArrayDeque<ProQState>>()
    private val slotA = mutableMapOf<Int, ProQState>()
    private val slotB = mutableMapOf<Int, ProQState>()
    private val activeSlotIsB = mutableMapOf<Int, MutableStateFlow<Boolean>>()
    val spectrumEngines = mutableMapOf<Int, ProQSpectrumEngine>()
    val liveEngines = mutableMapOf<Int, KobirProQEngine>()

    private val _customPresets = MutableStateFlow<List<ProQPreset>>(emptyList())
    val customPresets: StateFlow<List<ProQPreset>> = _customPresets.asStateFlow()

    fun stateFlow(pluginId: Int): StateFlow<ProQState> = getOrCreateFlow(pluginId).asStateFlow()
    fun currentState(pluginId: Int): ProQState = getOrCreateFlow(pluginId).value
    fun snapshotAll(): Map<Int, ProQState> = states.mapValues { it.value.value }
    fun restoreState(pluginId: Int, state: ProQState) { getOrCreateFlow(pluginId).value = state }
    fun isSlotBFlow(pluginId: Int): StateFlow<Boolean> = activeSlotIsB.getOrPut(pluginId) { MutableStateFlow(false) }.asStateFlow()
    fun spectrumFor(pluginId: Int): ProQSpectrumEngine = spectrumEngines.getOrPut(pluginId) { ProQSpectrumEngine() }

    private fun getOrCreateFlow(pluginId: Int): MutableStateFlow<ProQState> =
        states.getOrPut(pluginId) { MutableStateFlow(ProQState()) }

    fun update(pluginId: Int, recordUndo: Boolean = true, transform: (ProQState) -> ProQState) {
        val flow = getOrCreateFlow(pluginId)
        val prev = flow.value
        val next = transform(prev)
        if (next == prev) return
        if (recordUndo) {
            val u = undoStacks.getOrPut(pluginId) { ArrayDeque() }
            u.addLast(prev)
            if (u.size > 30) u.removeFirst()
            redoStacks[pluginId]?.clear()
        }
        flow.value = next
    }

    fun undo(pluginId: Int) {
        val u = undoStacks[pluginId] ?: return
        if (u.isEmpty()) return
        val flow = getOrCreateFlow(pluginId)
        redoStacks.getOrPut(pluginId) { ArrayDeque() }.addLast(flow.value)
        flow.value = u.removeLast()
    }

    fun redo(pluginId: Int) {
        val r = redoStacks[pluginId] ?: return
        if (r.isEmpty()) return
        val flow = getOrCreateFlow(pluginId)
        undoStacks.getOrPut(pluginId) { ArrayDeque() }.addLast(flow.value)
        flow.value = r.removeLast()
    }

    fun toggleAB(pluginId: Int) {
        val flow = getOrCreateFlow(pluginId)
        val flag = activeSlotIsB.getOrPut(pluginId) { MutableStateFlow(false) }
        if (!flag.value) {
            slotA[pluginId] = flow.value
            flow.value = slotB[pluginId] ?: flow.value
            flag.value = true
        } else {
            slotB[pluginId] = flow.value
            flow.value = slotA[pluginId] ?: flow.value
            flag.value = false
        }
    }

    fun copyAToOtherSlot(pluginId: Int) {
        val flow = getOrCreateFlow(pluginId)
        val isB = activeSlotIsB.getOrPut(pluginId) { MutableStateFlow(false) }.value
        if (isB) slotA[pluginId] = flow.value else slotB[pluginId] = flow.value
    }

    fun applyPreset(pluginId: Int, preset: ProQPreset) {
        update(pluginId, recordUndo = true) { cur ->
            cur.copy(
                bands = preset.bands.mapIndexed { idx, b -> b.copy(id = idx + 1) },
                selectedBandId = preset.bands.firstOrNull()?.let { 1 },
                processingMode = preset.mode,
                outputGainDb = preset.outputGainDb,
                presetName = preset.name
            )
        }
    }

    fun saveCustomPreset(context: Context, pluginId: Int, name: String) {
        val clean = name.trim().take(28).ifEmpty { "My EQ Preset" }
        val st = currentState(pluginId)
        val preset = ProQPreset(clean, st.bands, st.processingMode, st.outputGainDb)
        val next = _customPresets.value.filterNot { it.name.equals(clean, ignoreCase = true) } + preset
        _customPresets.value = next
        persistPresets(context, next)
        update(pluginId, recordUndo = false) { it.copy(presetName = clean) }
    }

    fun loadCustomPresets(context: Context) {
        val raw = context.getSharedPreferences("kobir_proq_presets", Context.MODE_PRIVATE)
            .getString("presets_json", null) ?: return
        runCatching {
            val arr = JSONArray(raw)
            val list = mutableListOf<ProQPreset>()
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                val bArr = o.getJSONArray("bands")
                val bands = mutableListOf<ProQBand>()
                for (j in 0 until bArr.length()) {
                    val bo = bArr.getJSONObject(j)
                    bands.add(
                        ProQBand(
                            id = bo.getInt("id"),
                            enabled = bo.optBoolean("enabled", true),
                            solo = bo.optBoolean("solo", false),
                            type = ProQFilterType.entries.getOrElse(bo.optInt("type", 0)) { ProQFilterType.BELL },
                            freqHz = bo.optDouble("freq", 1000.0).toFloat(),
                            gainDb = bo.optDouble("gain", 0.0).toFloat(),
                            q = bo.optDouble("q", 1.0).toFloat(),
                            slopeDbOct = bo.optInt("slope", 12),
                            placement = ProQChannelPlacement.entries.getOrElse(bo.optInt("pl", 0)) { ProQChannelPlacement.STEREO },
                            dynEnabled = bo.optBoolean("dyn", false),
                            dynUpward = bo.optBoolean("dynUp", false),
                            dynThresholdDb = bo.optDouble("dynTh", -22.0).toFloat(),
                            dynRangeDb = bo.optDouble("dynRng", -6.0).toFloat(),
                            dynAttackMs = bo.optDouble("dynAtt", 12.0).toFloat(),
                            dynReleaseMs = bo.optDouble("dynRel", 140.0).toFloat(),
                            dynSidechain = bo.optBoolean("dynSc", false),
                            colorIndex = bo.optInt("color", j)
                        )
                    )
                }
                list.add(
                    ProQPreset(
                        name = o.getString("name"),
                        bands = bands,
                        mode = ProQProcessingMode.entries.getOrElse(o.optInt("mode", 0)) { ProQProcessingMode.ZERO_LATENCY },
                        outputGainDb = o.optDouble("outGain", 0.0).toFloat()
                    )
                )
            }
            _customPresets.value = list
        }
    }

    private fun persistPresets(context: Context, list: List<ProQPreset>) {
        val arr = JSONArray()
        for (p in list) {
            val o = JSONObject()
            o.put("name", p.name)
            o.put("mode", p.mode.ordinal)
            o.put("outGain", p.outputGainDb.toDouble())
            val bArr = JSONArray()
            for (b in p.bands) {
                bArr.put(JSONObject().apply {
                    put("id", b.id); put("enabled", b.enabled); put("solo", b.solo)
                    put("type", b.type.ordinal); put("freq", b.freqHz.toDouble()); put("gain", b.gainDb.toDouble())
                    put("q", b.q.toDouble()); put("slope", b.slopeDbOct); put("pl", b.placement.ordinal)
                    put("dyn", b.dynEnabled); put("dynUp", b.dynUpward); put("dynTh", b.dynThresholdDb.toDouble())
                    put("dynRng", b.dynRangeDb.toDouble()); put("dynAtt", b.dynAttackMs.toDouble())
                    put("dynRel", b.dynReleaseMs.toDouble()); put("dynSc", b.dynSidechain); put("color", b.colorIndex)
                })
            }
            o.put("bands", bArr)
            arr.put(o)
        }
        context.getSharedPreferences("kobir_proq_presets", Context.MODE_PRIVATE)
            .edit().putString("presets_json", arr.toString()).apply()
    }
}
