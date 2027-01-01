package com.example

import com.example.audio.BitDepth
import com.example.audio.Bs1770LoudnessMeter
import com.example.audio.WavCodec
import com.example.audio.WavData
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.sin

class Bs1770MeterUnitTest {

    private fun makeStereoSine(
        sampleRate: Int,
        durationSec: Double,
        freqHz: Double,
        ampLin: Float,
        phaseRad: Double = 0.0
    ): WavData {
        val frames = (sampleRate * durationSec).toInt()
        val data = FloatArray(frames * 2)
        for (i in 0 until frames) {
            val s = (ampLin * sin(2.0 * PI * freqHz * i / sampleRate + phaseRad)).toFloat()
            data[i * 2] = s
            data[i * 2 + 1] = s
        }
        return WavData(data, sampleRate, 2, 24)
    }

    @Test
    fun bs1770_1kHzStereoMinus20Dbfs_matchesMinus20LufsAcrossSampleRates() {
        val amp = 10.0.pow(-20.0 / 20.0).toFloat() // 0.1 peak => -20 dBFS stereo in-phase = -20.0 LKFS
        for (sr in listOf(44100, 48000, 96000)) {
            val wav = makeStereoSine(sr, durationSec = 4.0, freqHz = 1000.0, ampLin = amp)
            val report = Bs1770LoudnessMeter.measureWav(wav)
            assertEquals("Momentary at $sr Hz", -20.0f, report.momentaryLufs, 0.35f)
            assertEquals("Short-Term at $sr Hz", -20.0f, report.shortTermLufs, 0.35f)
            assertEquals("Integrated at $sr Hz", -20.0f, report.integratedLufs, 0.35f)
            assertEquals("TruePeak at $sr Hz", -20.0f, report.peakHoldDbtp, 0.15f)
        }
    }

    @Test
    fun bs1770_integratedGating_ignoresTrailingSilence() {
        val sr = 48000
        val amp = 10.0.pow(-14.0 / 20.0).toFloat()
        val tone = makeStereoSine(sr, durationSec = 3.0, freqHz = 1000.0, ampLin = amp)
        val silenceFrames = sr * 4
        val combined = FloatArray(tone.samples.size + silenceFrames * 2)
        System.arraycopy(tone.samples, 0, combined, 0, tone.samples.size)

        val report = Bs1770LoudnessMeter.measureWav(WavData(combined, sr, 2, 24))
        assertEquals("Integrated must ignore gated silence", -14.0f, report.integratedLufs, 0.35f)
    }

    @Test
    fun bs1770_truePeak_catchesInterSamplePeakAboveSamplePeak() {
        val sr = 48000
        // fs/4 sine shifted by 45 deg: sample values are ±0.7071 (-3.01 dBFS), true peak is 1.0 (0.0 dBTP)!
        val wav = makeStereoSine(sr, durationSec = 0.5, freqHz = sr / 4.0, ampLin = 1.0f, phaseRad = PI / 4.0)
        val report = Bs1770LoudnessMeter.measureWav(wav)
        assertTrue("Sample peak should be ~ -3.01 dBFS, got ${report.samplePeakDb}", report.samplePeakDb < -2.9f)
        assertTrue("4x True-Peak must catch inter-sample peak near 0 dBTP, got ${report.peakHoldDbtp}", report.peakHoldDbtp > -0.35f)
    }

    @Test
    fun bs1770_loudnessRange_measuresDynamicContrast() {
        val sr = 48000
        val quiet = makeStereoSine(sr, 4.0, 1000.0, 10.0.pow(-24.0 / 20.0).toFloat())
        val loud = makeStereoSine(sr, 4.0, 1000.0, 10.0.pow(-12.0 / 20.0).toFloat())
        val combined = FloatArray(quiet.samples.size + loud.samples.size)
        System.arraycopy(quiet.samples, 0, combined, 0, quiet.samples.size)
        System.arraycopy(loud.samples, 0, combined, quiet.samples.size, loud.samples.size)

        val report = Bs1770LoudnessMeter.measureWav(WavData(combined, sr, 2, 24))
        assertTrue("Expected LRA around 12 LU, got ${report.loudnessRangeLu}", report.loudnessRangeLu in 9.0f..14.0f)
    }

    @Test
    fun truePeakGuard_enforcesCeilingAndSmoothDeclickFades() {
        val sr = 48000
        // Hot inter-sample signal (true peak +0.9 dBTP)
        val hot = makeStereoSine(sr, durationSec = 0.5, freqHz = sr / 4.0, ampLin = 1.1f, phaseRad = PI / 4.0)
        val guarded = Bs1770LoudnessMeter.applyTruePeakGuard(hot, ceilingDbtp = -1.0f, fadeMs = 2.0f)
        val after = Bs1770LoudnessMeter.measureWav(guarded)
        assertTrue("Guarded True-Peak must be <= -0.95 dBTP, got ${after.peakHoldDbtp}", after.peakHoldDbtp <= -0.95f)
        assertEquals("First sample should be faded to 0", 0f, guarded.samples[0], 1e-5f)
        assertEquals("Last sample should be faded to 0", 0f, guarded.samples[guarded.samples.size - 1], 1e-5f)
    }

    @Test
    fun wavCodec_tpdfDitherAndCatmullRomResample_produceCleanOutput() {
        val sr = 48000
        val sine = makeStereoSine(sr, durationSec = 0.2, freqHz = 1000.0, ampLin = 0.25f)
        val silence = WavData(FloatArray(256), sr, 2, 24)

        // Silence stays bit-clean even with TPDF dither enabled
        val decodedSilence = WavCodec.decodeWavBytes(WavCodec.encodeWavBytes(silence, BitDepth.PCM_16, dither = true))
        for (s in decodedSilence.samples) {
            assertEquals("Silence must remain bit-clean", 0f, s, 0f)
        }

        // 24-bit dithered round-trip preserves signal accurately
        val decoded24 = WavCodec.decodeWavBytes(WavCodec.encodeWavBytes(sine, BitDepth.PCM_24, dither = true))
        val inStats = Bs1770LoudnessMeter.measureWav(sine)
        val outStats = Bs1770LoudnessMeter.measureWav(decoded24)
        assertEquals("24-bit TPDF loudness match", inStats.integratedLufs, outStats.integratedLufs, 0.05f)

        // Catmull-Rom 48k -> 44.1k resampling produces finite, low-distortion audio
        val resampled = WavCodec.resample(sine, 44100)
        assertTrue("Resampled buffer must be non-empty", resampled.frameCount > 0)
        for (s in resampled.samples) {
            assertTrue("Resampled sample must be finite", s.isFinite())
            assertTrue("No unexpected overshoot", abs(s) <= 0.30f)
        }
    }
}
