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
 * Ultra-fast, zero-allocation real-time FFT Spectrum Analyzer (4096 / 8192 / 16384 points).
 * Features precomputed Blackman-Harris window, cached twiddle tables, cached log-frequency bin maps,
 * 4.5 dB/oct musical tilt weighting (matches human hearing like flagship mastering EQs),
 * gentle spatial smoothing for velvet-smooth curves, and 40 Hz real-time updates off the UI thread.
 */
class ProQSpectrumEngine(maxBins: Int = 128) {
    private val ringSize = 16384
    private val ringPre = FloatArray(ringSize)
    private val ringPost = FloatArray(ringSize)
    @Volatile private var writePos = 0

    // Fast FloatArray FFT buffers (half memory, ~2-3x faster on ARM)
    private var re = FloatArray(4096)
    private var im = FloatArray(4096)
    private var window = FloatArray(4096)
    private var bitRev = IntArray(4096)
    private var twCos = FloatArray(0)
    private var twSin = FloatArray(0)
    private var cachedFftSize = 0

    // Cached logarithmic bin lookup tables (rebuilt only when FFT size, bin count, or sr changes)
    private var cachedOutBins = 0
    private var cachedSr = 0f
    private var binK0 = IntArray(maxBins)
    private var binK1 = IntArray(maxBins)
    private var binTiltDb = FloatArray(maxBins)

    val preSmooth = FloatArray(maxBins)
    val postSmooth = FloatArray(maxBins)
    val peakHold = FloatArray(maxBins)
    val refSpectrum = FloatArray(maxBins)
    private val tmpRaw = FloatArray(maxBins)

    // Reusable double-buffered output snapshot arrays (zero per-frame heap allocation!)
    private val outPreA = FloatArray(maxBins)
    private val outPostA = FloatArray(maxBins)
    private val outPeakA = FloatArray(maxBins)
    private val outPreB = FloatArray(maxBins)
    private val outPostB = FloatArray(maxBins)
    private val outPeakB = FloatArray(maxBins)
    private var swapFlag = false

    @Volatile var hasReference = false
        private set
    @Volatile var liveInputDb = -60f
        private set
    @Volatile var liveOutputDb = -60f
        private set
    @Volatile var tiltSlopeDbOct = 4.5f

    fun pushSamples(preL: FloatArray, preR: FloatArray, postL: FloatArray, postR: FloatArray, count: Int) {
        var wp = writePos
        val mask = ringSize - 1
        var pkPre = 0f
        var pkPost = 0f
        for (i in 0 until count) {
            val mPre = 0.5f * (preL[i] + preR[i])
            val mPost = 0.5f * (postL[i] + postR[i])
            ringPre[wp] = mPre
            ringPost[wp] = mPost
            val ap = if (mPre < 0f) -mPre else mPre
            val ao = if (mPost < 0f) -mPost else mPost
            if (ap > pkPre) pkPre = ap
            if (ao > pkPost) pkPost = ao
            wp = (wp + 1) and mask
        }
        writePos = wp
        val inDb = (20f * log10(max(pkPre, 1e-4f))).coerceIn(-60f, 6f)
        val outDb = (20f * log10(max(pkPost, 1e-4f))).coerceIn(-60f, 6f)
        liveInputDb = if (inDb > liveInputDb) inDb else liveInputDb * 0.85f + inDb * 0.15f
        liveOutputDb = if (outDb > liveOutputDb) outDb else liveOutputDb * 0.85f + outDb * 0.15f
    }

    fun captureReference() {
        System.arraycopy(postSmooth, 0, refSpectrum, 0, postSmooth.size)
        hasReference = true
    }

    fun clearReference() {
        refSpectrum.fill(0f)
        hasReference = false
    }

    private fun ensureTables(n: Int, outBins: Int, sr: Float) {
        if (n != cachedFftSize) {
            re = FloatArray(n)
            im = FloatArray(n)
            window = FloatArray(n) { i ->
                // 4-term Blackman-Harris window for ultra-low spectral leakage (-92 dB sidelobes)
                val p = 2.0 * PI * i / (n - 1)
                (0.35875 - 0.48829 * cos(p) + 0.14128 * cos(2.0 * p) - 0.01168 * cos(3.0 * p)).toFloat()
            }
            bitRev = IntArray(n)
            var j = 0
            for (i in 1 until n) {
                var bit = n shr 1
                while ((j and bit) != 0) {
                    j = j xor bit
                    bit = bit shr 1
                }
                j = j xor bit
                bitRev[i] = j
            }
            // Precompute twiddle factors for every stage (zero sin/cos calls per frame!)
            val half = n shr 1
            twCos = FloatArray(half)
            twSin = FloatArray(half)
            for (k in 0 until half) {
                val ang = -2.0 * PI * k / n
                twCos[k] = cos(ang).toFloat()
                twSin[k] = sin(ang).toFloat()
            }
            cachedFftSize = n
            cachedOutBins = 0 // force bin cache rebuild
        }

        if (outBins != cachedOutBins || kotlin.math.abs(sr - cachedSr) > 1f) {
            val half = n / 2
            val minLog = ln(10.0)
            val maxLog = ln(minOf(30000.0, sr * 0.49))
            for (b in 0 until outBins) {
                val f0 = exp(minLog + (b.toDouble() / outBins) * (maxLog - minLog))
                val f1 = exp(minLog + ((b + 1).toDouble() / outBins) * (maxLog - minLog))
                val fc = sqrt(f0 * f1)
                binK0[b] = ((f0 / sr) * n).toInt().coerceIn(1, half - 1)
                binK1[b] = ((f1 / sr) * n).toInt().coerceIn(binK0[b], half - 1)
                // Musical tilt slope anchored around 1 kHz (0 dB tilt at 1 kHz)
                binTiltDb[b] = (ln(fc / 1000.0) / ln(2.0)).toFloat()
            }
            cachedOutBins = outBins
            cachedSr = sr
        }
    }

    /**
     * Zero-allocation compute into alternating preallocated snapshot buffers.
     * Returns Triple(preBins, postBins, peakHoldBins) + valid bin count.
     */
    fun computeFast(fftSize: Int, bins: Int, speed: ProQAnalyzerSpeed, sr: Float, tiltDbOct: Float = tiltSlopeDbOct): Triple<FloatArray, FloatArray, FloatArray> {
        val n = when (fftSize) {
            16384 -> 16384
            8192 -> 8192
            else -> 4096
        }
        val outBins = bins.coerceIn(32, preSmooth.size)
        ensureTables(n, outBins, sr)

        computeSingle(ringPre, n, outBins, speed.decay, tiltDbOct, preSmooth, trackPeak = false)
        computeSingle(ringPost, n, outBins, speed.decay, tiltDbOct, postSmooth, trackPeak = true)

        swapFlag = !swapFlag
        val dPre = if (swapFlag) outPreA else outPreB
        val dPost = if (swapFlag) outPostA else outPostB
        val dPeak = if (swapFlag) outPeakA else outPeakB
        System.arraycopy(preSmooth, 0, dPre, 0, outBins)
        System.arraycopy(postSmooth, 0, dPost, 0, outBins)
        System.arraycopy(peakHold, 0, dPeak, 0, outBins)
        return Triple(dPre, dPost, dPeak)
    }

    fun compute(fftSize: Int, bins: Int, speed: ProQAnalyzerSpeed, sr: Float): Triple<FloatArray, FloatArray, FloatArray> {
        val outBins = bins.coerceIn(32, preSmooth.size)
        val (pre, post, pk) = computeFast(fftSize, outBins, speed, sr, tiltSlopeDbOct)
        return Triple(pre.copyOf(outBins), post.copyOf(outBins), pk.copyOf(outBins))
    }

    private fun computeSingle(
        ring: FloatArray,
        n: Int,
        outBins: Int,
        decay: Float,
        tiltDbOct: Float,
        targetSmooth: FloatArray,
        trackPeak: Boolean
    ) {
        val mask = ringSize - 1
        val start = (writePos - n) and mask
        for (i in 0 until n) {
            re[i] = ring[(start + i) and mask] * window[i]
            im[i] = 0f
        }
        fftInPlace(re, im, n)

        val normDiv = n * 0.16f
        val invNorm = 1f / normDiv
        // Faster attack / silky exponential release calibrated for ~40 Hz refresh
        val attackMix = 0.42f
        val relDecay = decay.coerceIn(0.65f, 0.96f)

        for (b in 0 until outBins) {
            val k0 = binK0[b]
            val k1 = binK1[b]
            var maxMag2 = 0f
            for (k in k0..k1) {
                val r = re[k]
                val m = im[k]
                val mag2 = r * r + m * m
                if (mag2 > maxMag2) maxMag2 = mag2
            }
            val mag = sqrt(maxMag2) * invNorm
            val db = 20f * log10(max(mag, 1e-5f)) + binTiltDb[b] * tiltDbOct
            tmpRaw[b] = ((db + 84f) / 84f).coerceIn(0f, 1f)
        }

        // Gentle 3-tap spatial kernel [0.2, 0.6, 0.2] eliminates harsh jagged spikes for velvety Pro-Q look
        for (b in 0 until outBins) {
            val c = tmpRaw[b]
            val l = if (b > 0) tmpRaw[b - 1] else c
            val r = if (b + 1 < outBins) tmpRaw[b + 1] else c
            val shaped = l * 0.20f + c * 0.60f + r * 0.20f
            val prev = targetSmooth[b]
            val next = if (shaped > prev) prev + (shaped - prev) * attackMix else prev * relDecay + shaped * (1f - relDecay)
            targetSmooth[b] = next
            if (trackPeak) {
                peakHold[b] = if (next >= peakHold[b]) next else (peakHold[b] - 0.0018f).coerceAtLeast(next)
            }
        }
    }

    private fun fftInPlace(re: FloatArray, im: FloatArray, n: Int) {
        for (i in 0 until n) {
            val j = bitRev[i]
            if (i < j) {
                val tr = re[i]; re[i] = re[j]; re[j] = tr
                val ti = im[i]; im[i] = im[j]; im[j] = ti
            }
        }
        var len = 2
        while (len <= n) {
            val halfLen = len shr 1
            val step = n / len
            var i = 0
            while (i < n) {
                var twIdx = 0
                for (k in 0 until halfLen) {
                    val i1 = i + k
                    val i2 = i1 + halfLen
                    val wRe = twCos[twIdx]
                    val wIm = twSin[twIdx]
                    val uRe = re[i1]; val uIm = im[i1]
                    val vRe = re[i2] * wRe - im[i2] * wIm
                    val vIm = re[i2] * wIm + im[i2] * wRe
                    re[i1] = uRe + vRe; im[i1] = uIm + vIm
                    re[i2] = uRe - vRe; im[i2] = uIm - vIm
                    twIdx += step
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
