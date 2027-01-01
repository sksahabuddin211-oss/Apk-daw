package com.example

import com.example.audio.DawClip
import com.example.audio.DawMasterFx
import com.example.audio.DawTrack
import com.example.audio.MultitrackDawEngine
import com.example.audio.VocalBlendEngine
import com.example.audio.VocalBlendPreset
import com.example.audio.WavData
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.sin
import kotlin.math.sqrt

class VocalBlendEngineUnitTest {

    private fun rmsOf(arr: FloatArray, start: Int = 0, end: Int = arr.size): Double {
        var sum = 0.0
        val count = (end - start).coerceAtLeast(1)
        for (i in start until end) sum += arr[i].toDouble() * arr[i].toDouble()
        return sqrt(sum / count)
    }

    private fun fillSine(l: FloatArray, r: FloatArray, sr: Float, freqHz: Double, amp: Float) {
        for (i in l.indices) {
            val s = (amp * sin(2.0 * PI * freqHz * i / sr)).toFloat()
            l[i] = s
            r[i] = s
        }
    }

    @Test
    fun abbeyRoadSendEq_removesLowMudAndKeepsVocalMid() {
        val sr = 48000f
        val n = 4096
        val engineLow = VocalBlendEngine(sr, isReverbBus = true)
        val lowL = FloatArray(n); val lowR = FloatArray(n)
        fillSine(lowL, lowR, sr, 80.0, 0.5f)
        for (off in 0 until n step 512) {
            val chunkL = lowL.copyOfRange(off, off + 512)
            val chunkR = lowR.copyOfRange(off, off + 512)
            engineLow.processSendPre(chunkL, chunkR, 512, true, 1.0f, VocalBlendPreset.CRISP_RAP, false, false, false, 0f, 260f, 120f)
            System.arraycopy(chunkL, 0, lowL, off, 512)
            System.arraycopy(chunkR, 0, lowR, off, 512)
        }

        val engineMid = VocalBlendEngine(sr, isReverbBus = true)
        val midL = FloatArray(n); val midR = FloatArray(n)
        fillSine(midL, midR, sr, 1000.0, 0.5f)
        for (off in 0 until n step 512) {
            val chunkL = midL.copyOfRange(off, off + 512)
            val chunkR = midR.copyOfRange(off, off + 512)
            engineMid.processSendPre(chunkL, chunkR, 512, true, 1.0f, VocalBlendPreset.CRISP_RAP, false, false, false, 0f, 260f, 120f)
            System.arraycopy(chunkL, 0, midL, off, 512)
            System.arraycopy(chunkR, 0, midR, off, 512)
        }

        val lowRms = rmsOf(lowL, 2048, n)
        val midRms = rmsOf(midL, 2048, n)
        assertTrue("80 Hz mud ($lowRms) must be heavily attenuated vs 1 kHz ($midRms)", lowRms < midRms * 0.12)
    }

    @Test
    fun autoDeEssSend_tamesHarshSibilance() {
        val sr = 48000f
        val n = 4096
        val engineOff = VocalBlendEngine(sr, isReverbBus = true)
        val offL = FloatArray(n); val offR = FloatArray(n)
        fillSine(offL, offR, sr, 6600.0, 0.45f)
        for (off in 0 until n step 512) {
            val cl = offL.copyOfRange(off, off + 512); val cr = offR.copyOfRange(off, off + 512)
            engineOff.processSendPre(cl, cr, 512, true, 1.0f, VocalBlendPreset.CRISP_RAP, false, false, false, 0f, 260f, 120f)
            System.arraycopy(cl, 0, offL, off, 512)
        }

        val engineOn = VocalBlendEngine(sr, isReverbBus = true)
        val onL = FloatArray(n); val onR = FloatArray(n)
        fillSine(onL, onR, sr, 6600.0, 0.45f)
        for (off in 0 until n step 512) {
            val cl = onL.copyOfRange(off, off + 512); val cr = onR.copyOfRange(off, off + 512)
            engineOn.processSendPre(cl, cr, 512, true, 1.0f, VocalBlendPreset.CRISP_RAP, true, false, false, 0f, 260f, 120f)
            System.arraycopy(cl, 0, onL, off, 512)
        }

        assertTrue("Auto De-Ess must report positive dB reduction", engineOn.lastDeEssDb > 1.5f)
        assertTrue("De-essed 6.6 kHz energy must be lower than bypassed", rmsOf(onL, 2048, n) < rmsOf(offL, 2048, n) * 0.85)
    }

    @Test
    fun pocket3d_increasesSideToMidRatio() {
        val sr = 48000f
        val n = 512
        val engine = VocalBlendEngine(sr, isReverbBus = true)
        val dry = FloatArray(n) // silent send -> duckGain = 1.0
        engine.processSendPre(dry, dry.copyOf(), n, true, 1f, VocalBlendPreset.WIDE_STUDIO, false, false, false, 0f, 260f, 120f)

        val wetL = FloatArray(n) { sin(it * 0.1).toFloat() * 0.5f }
        val wetR = FloatArray(n) { sin(it * 0.1 + 1.2).toFloat() * 0.5f }

        val rawMixL = FloatArray(n); val rawMixR = FloatArray(n)
        engine.processReturnBlend(wetL, wetR, rawMixL, rawMixR, n, 1f, false, 0f, VocalBlendPreset.WIDE_STUDIO, false)
        val p3dMixL = FloatArray(n); val p3dMixR = FloatArray(n)
        engine.processReturnBlend(wetL, wetR, p3dMixL, p3dMixR, n, 1f, true, 1f, VocalBlendPreset.WIDE_STUDIO, true)

        val rawMid = rmsOf(FloatArray(n) { (rawMixL[it] + rawMixR[it]) * 0.5f })
        val rawSide = rmsOf(FloatArray(n) { (rawMixL[it] - rawMixR[it]) * 0.5f })
        val p3dMid = rmsOf(FloatArray(n) { (p3dMixL[it] + p3dMixR[it]) * 0.5f })
        val p3dSide = rmsOf(FloatArray(n) { (p3dMixL[it] - p3dMixR[it]) * 0.5f })

        assertTrue("3D Pocket must strictly increase Side/Mid ratio", (p3dSide / p3dMid) > (rawSide / rawMid) * 1.5)
    }

    @Test
    fun opticalDucking_ducksOnVocalAndBloomsInSilence() {
        val sr = 48000f
        val engine = VocalBlendEngine(sr, isReverbBus = true)
        val l = FloatArray(512); val r = FloatArray(512)
        fillSine(l, r, sr, 440.0, 0.5f)
        repeat(6) {
            engine.processSendPre(l.copyOf(), r.copyOf(), 512, true, 1f, VocalBlendPreset.SILKY_BALLAD, false, false, true, 5f, 180f, 120f)
        }
        val activeDuckDb = engine.lastDuckDb
        assertTrue("Active vocal must duck wet return (< -1.5 dB), got $activeDuckDb", activeDuckDb < -1.5f)

        val sil = FloatArray(512)
        repeat(60) {
            engine.processSendPre(sil.copyOf(), sil.copyOf(), 512, true, 1f, VocalBlendPreset.SILKY_BALLAD, false, false, true, 5f, 180f, 120f)
        }
        val bloomedDuckDb = engine.lastDuckDb
        assertTrue("Wet tail must bloom back toward 0 dB in pause, got $bloomedDuckDb", bloomedDuckDb > activeDuckDb + 1.2f)
    }

    @Test
    fun renderMixdown_withVocalBlendEnabled_producesCleanStereoOutput() {
        val sr = 48000
        val frames = sr / 2
        val data = FloatArray(frames) { (0.35 * sin(2.0 * PI * 440.0 * it / sr)).toFloat() }
        val clip = DawClip(id = 1, name = "Vocal", wav = WavData(data, sr, 1, 24), peaks = emptyList(), startMs = 0L, trimInMs = 0L, trimOutMs = 500L)
        val track = DawTrack(id = 1, name = "Lead Vocal", clips = listOf(clip), reverbSend = 0.45f, delaySend = 0.35f)
        val fx = DawMasterFx(
            vocalBlendEnabled = true,
            vocalBlendAmount = 0.8f,
            vocalBlendPreset = VocalBlendPreset.SILKY_BALLAD,
            vocalBlendDeEss = true,
            vocalBlend3dPocket = true,
            vocalBlendTempoPreDelay = true,
            reverbReturnGain = 0.55f,
            delayReturnGain = 0.4f
        )
        val rendered = MultitrackDawEngine.renderMixdown(listOf(track), 0f, sr, fx, 120f)
        assertTrue("Rendered mix must have audio frames", rendered.frameCount > 0)
        var nonZero = 0
        for (s in rendered.samples) {
            assertTrue("Sample must be finite", s.isFinite())
            if (kotlin.math.abs(s) > 1e-4f) nonZero++
        }
        assertTrue("Rendered mix must contain non-silent audio", nonZero > 1000)
    }
}
