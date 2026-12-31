package com.example

import com.example.audio.BuiltInProQPresets
import com.example.audio.KobirProQEngine
import com.example.audio.KobirProQStore
import com.example.audio.PROQ_MAX_BANDS
import com.example.audio.ProQAnalyzerSpeed
import com.example.audio.ProQBand
import com.example.audio.ProQChannelMode
import com.example.audio.ProQChannelPlacement
import com.example.audio.ProQFilterType
import com.example.audio.ProQProcessingMode
import com.example.audio.ProQSpectrumEngine
import com.example.audio.ProQState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlin.math.sqrt

class KobirProQUnitTest {

    private fun makeSine(freqHz: Float, sr: Float, frames: Int, amp: Float = 0.5f): FloatArray =
        FloatArray(frames) { i -> (sin(2.0 * PI * freqHz * i / sr) * amp).toFloat() }

    private fun rms(arr: FloatArray): Double {
        var s = 0.0
        for (v in arr) s += v * v
        return sqrt(s / arr.size.coerceAtLeast(1))
    }

    @Test
    fun allSixModesAndSampleRatesProduceFiniteOutput() {
        val sampleRates = doubleArrayOf(44100.0, 48000.0, 88200.0, 96000.0, 192000.0)
        for (sr in sampleRates) {
            val engine = KobirProQEngine(sr)
            val bands = List(PROQ_MAX_BANDS) { i ->
                ProQBand(
                    id = i + 1,
                    type = ProQFilterType.entries[i % ProQFilterType.entries.size],
                    freqHz = (60f * (i + 1)).coerceAtMost(18000f),
                    gainDb = if (i % 2 == 0) 2.5f else -2.5f,
                    q = 1.2f,
                    slopeDbOct = 24,
                    placement = ProQChannelPlacement.entries[i % ProQChannelPlacement.entries.size],
                    dynEnabled = i % 3 == 0,
                    dynThresholdDb = -20f,
                    dynRangeDb = -4f
                )
            }
            for (mode in ProQProcessingMode.entries) {
                val l = makeSine(1000f, sr.toFloat(), 512, 0.3f)
                val r = makeSine(1000f, sr.toFloat(), 512, 0.3f)
                val st = ProQState(
                    bands = bands,
                    processingMode = mode,
                    channelMode = if (mode == ProQProcessingMode.NATURAL_PHASE) ProQChannelMode.MS else ProQChannelMode.LR
                )
                engine.processBlock(l, r, l.size, st)
                for (k in l.indices) {
                    assertTrue("NaN/Inf in mode=$mode sr=$sr", l[k].isFinite() && r[k].isFinite())
                    assertTrue("Amplitude runaway in mode=$mode sr=$sr", abs(l[k]) <= 1.51f && abs(r[k]) <= 1.51f)
                }
            }
        }
    }

    @Test
    fun highPassAttenuatesSubBassMoreThanVocalMid() {
        val sr = 48000f
        val engine = KobirProQEngine(sr.toDouble())
        val state = ProQState(
            bands = listOf(ProQBand(1, type = ProQFilterType.HIGH_PASS, freqHz = 200f, slopeDbOct = 48))
        )
        val lowL = makeSine(40f, sr, 4096)
        val lowR = lowL.copyOf()
        val midL = makeSine(2000f, sr, 4096)
        val midR = midL.copyOf()

        engine.processBlock(lowL, lowR, lowL.size, state)
        engine.reset()
        engine.processBlock(midL, midR, midL.size, state)

        assertTrue("Expected 40Hz (${rms(lowL)}) < 2kHz (${rms(midL)})", rms(lowL) < rms(midL) * 0.25)
    }

    @Test
    fun spectrumAnalyzerSupports4k8k16kFftSizes() {
        val spec = ProQSpectrumEngine(128)
        val sig = makeSine(1000f, 48000f, 2048, 0.4f)
        repeat(8) { spec.pushSamples(sig, sig, sig, sig, sig.size) }
        for (fft in intArrayOf(4096, 8192, 16384)) {
            val (pre, post, pk) = spec.compute(fft, 96, ProQAnalyzerSpeed.MEDIUM, 48000f)
            assertEquals(96, pre.size)
            assertEquals(96, post.size)
            assertEquals(96, pk.size)
            assertTrue("Expected peak energy in FFT $fft", post.maxOrNull()!! > 0.3f)
        }
    }

    @Test
    fun presetsAndUndoRedoAndAbWork() {
        assertTrue("Expected at least 11 vocal presets", BuiltInProQPresets.size >= 12)
        val id = 9991
        KobirProQStore.applyPreset(id, BuiltInProQPresets[1])
        val p1 = KobirProQStore.currentState(id).presetName
        KobirProQStore.applyPreset(id, BuiltInProQPresets[2])
        assertEquals(BuiltInProQPresets[2].name, KobirProQStore.currentState(id).presetName)
        KobirProQStore.undo(id)
        assertEquals(p1, KobirProQStore.currentState(id).presetName)
        KobirProQStore.redo(id)
        assertEquals(BuiltInProQPresets[2].name, KobirProQStore.currentState(id).presetName)
        KobirProQStore.copyAToOtherSlot(id)
        KobirProQStore.toggleAB(id)
        assertEquals(BuiltInProQPresets[2].name, KobirProQStore.currentState(id).presetName)
    }
}
