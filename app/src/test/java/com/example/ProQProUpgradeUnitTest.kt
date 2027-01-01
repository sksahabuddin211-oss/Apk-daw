package com.example

import com.example.audio.KobirProQEngine
import com.example.audio.ProQBand
import com.example.audio.ProQFilterType
import com.example.audio.ProQProcessingMode
import com.example.audio.ProQState
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlin.math.sqrt

class ProQProUpgradeUnitTest {

    private fun rms(x: FloatArray, start: Int = x.size / 2, end: Int = x.size): Float {
        var sum = 0.0
        val count = (end - start).coerceAtLeast(1)
        for (i in start until end) sum += x[i] * x[i]
        return sqrt(sum / count).toFloat()
    }

    private fun sine(freqHz: Double, n: Int, sr: Double, amp: Double = 0.25): FloatArray =
        FloatArray(n) { i -> (sin(2.0 * PI * freqHz * i / sr) * amp).toFloat() }

    @Test
    fun trueButterworthSlopesWorkFor6And18And24And48DbOct() {
        val sr = 48000.0
        fun eval(slope: Int, freq: Double): Double {
            val b = ProQBand(1, type = ProQFilterType.HIGH_PASS, freqHz = 100f, q = 0.7071f, slopeDbOct = slope)
            return KobirProQEngine.evaluateBandMagnitudeDb(b, freq, sr)
        }
        val db6At50 = eval(6, 50.0)
        val db12At50 = eval(12, 50.0)
        val db18At50 = eval(18, 50.0)
        val db24At50 = eval(24, 50.0)
        val db48At200 = eval(48, 200.0)

        assertTrue("6 dB/oct at half fc should be ~-7 dB (was $db6At50)", db6At50 in -8.5..-5.5)
        assertTrue("18 dB/oct ($db18At50) must be steeper than 12 ($db12At50) and gentler than 24 ($db24At50)",
            db18At50 < db12At50 - 2.0 && db18At50 > db24At50 + 2.0)
        assertTrue("48 dB/oct Butterworth at 2*fc must stay flat (> -0.5 dB), was $db48At200", db48At200 > -0.5)
    }

    @Test
    fun rbjShelfHasZeroOvershootAtButterworthQ() {
        val sr = 48000.0
        val highShelf = ProQBand(1, type = ProQFilterType.HIGH_SHELF, freqHz = 6000f, gainDb = 6f, q = 0.7071f)
        val magAt100 = KobirProQEngine.evaluateBandMagnitudeDb(highShelf, 100.0, sr)
        val magAt3k = KobirProQEngine.evaluateBandMagnitudeDb(highShelf, 3000.0, sr)
        val magAt6k = KobirProQEngine.evaluateBandMagnitudeDb(highShelf, 6000.0, sr)
        val magAt18k = KobirProQEngine.evaluateBandMagnitudeDb(highShelf, 18000.0, sr)

        assertTrue("Shelf low end must be flat near 0 dB ($magAt100)", abs(magAt100) < 0.25)
        assertTrue("Shelf must rise monotonically without dip ($magAt3k -> $magAt6k -> $magAt18k)",
            magAt3k >= -0.15 && magAt6k in 2.6..3.4 && magAt18k in 5.7..6.15)
    }

    @Test
    fun naturalPhaseReducesNyquistCrampingOnHighShelf() {
        val sr = 48000.0
        val band = ProQBand(1, type = ProQFilterType.BELL, freqHz = 14000f, gainDb = 8f, q = 1.0f)
        val zeroMag18k = KobirProQEngine.evaluateBandMagnitudeDb(band, 18000.0, sr, naturalPhase = false)
        val natMag18k = KobirProQEngine.evaluateBandMagnitudeDb(band, 18000.0, sr, naturalPhase = true)
        assertTrue("Natural Phase ($natMag18k) must differ from cramped Zero Latency ($zeroMag18k) near Nyquist",
            natMag18k > zeroMag18k + 0.5)
    }

    @Test
    fun bandSoloAuditionsOnlySelectedFrequency() {
        val sr = 48000.0
        val n = 16000
        val low = sine(120.0, n, sr, 0.25)
        val mid = sine(3000.0, n, sr, 0.25)
        val state = ProQState(
            bands = listOf(
                ProQBand(1, enabled = true, solo = true, type = ProQFilterType.BELL, freqHz = 3000f, gainDb = 0f, q = 3.0f)
            )
        )

        val lLow = low.copyOf(); val rLow = low.copyOf()
        KobirProQEngine(sr).processBlock(lLow, rLow, n, state)

        val lMid = mid.copyOf(); val rMid = mid.copyOf()
        KobirProQEngine(sr).processBlock(lMid, rMid, n, state)

        val lowRms = rms(lLow)
        val midRms = rms(lMid)
        assertTrue("Band solo must pass target 3 kHz ($midRms) strongly over 120 Hz ($lowRms)", midRms > lowRms * 5.0f)
    }

    @Test
    fun spectralAndDynamicEqTameResonanceSmoothly() {
        val sr = 48000.0
        val n = 16000
        val sig = FloatArray(n) { i ->
            (sin(2.0 * PI * 300.0 * i / sr) * 0.12 + sin(2.0 * PI * 3200.0 * i / sr) * 0.35).toFloat()
        }
        val band = ProQBand(
            id = 1, enabled = true, type = ProQFilterType.BELL,
            freqHz = 3200f, gainDb = 0f, q = 2.5f,
            dynEnabled = true, dynUpward = false, dynThresholdDb = -24f, dynRangeDb = -9f,
            dynAttackMs = 5f, dynReleaseMs = 60f
        )

        val lDyn = sig.copyOf(); val rDyn = sig.copyOf()
        val engDyn = KobirProQEngine(sr)
        val grDyn = engDyn.processBlock(lDyn, rDyn, n, ProQState(bands = listOf(band), processingMode = ProQProcessingMode.DYNAMIC_EQ))

        val lSpec = sig.copyOf(); val rSpec = sig.copyOf()
        val engSpec = KobirProQEngine(sr)
        val grSpec = engSpec.processBlock(lSpec, rSpec, n, ProQState(bands = listOf(band), processingMode = ProQProcessingMode.SPECTRAL_DYNAMICS))

        assertTrue("Dynamic EQ output must be finite", lDyn.all { it.isFinite() })
        assertTrue("Spectral Dynamics output must be finite", lSpec.all { it.isFinite() })
        assertTrue("Dynamic EQ must apply negative GR, got $grDyn", grDyn < -1.0f)
        assertTrue("Spectral Dynamics must apply negative GR, got $grSpec", grSpec < -1.0f)
    }

    @Test
    fun linearPhase511TapCuts80HzCleanlyAndAutoGainMatchesLoudness() {
        val sr = 48000.0
        val n = 24000
        val sub = sine(40.0, n, sr, 0.25)
        val hpBand = ProQBand(1, enabled = true, type = ProQFilterType.HIGH_PASS, freqHz = 120f, q = 0.7071f, slopeDbOct = 24)
        val lHp = sub.copyOf(); val rHp = sub.copyOf()
        KobirProQEngine(sr).processBlock(
            lHp, rHp, n,
            ProQState(bands = listOf(hpBand), processingMode = ProQProcessingMode.LINEAR_PHASE)
        )
        assertTrue("Linear phase HPF must stay finite", lHp.all { it.isFinite() })
        assertTrue("511-tap Linear phase 120 Hz HPF must cut 40 Hz clearly (${rms(lHp)} vs ${rms(sub)})", rms(lHp) < rms(sub) * 0.4f)

        // Auto Gain compensation check on +6 dB broadband boost
        val dryN = 64000
        val dry = sine(1000.0, dryN, sr, 0.20)
        val dryRms = rms(dry, dryN * 3 / 4, dryN)
        val boostBand = ProQBand(1, enabled = true, type = ProQFilterType.BELL, freqHz = 1000f, gainDb = 6f, q = 1.0f)

        val lAuto = dry.copyOf(); val rAuto = dry.copyOf()
        val engAuto = KobirProQEngine(sr)
        engAuto.processBlock(lAuto, rAuto, dryN, ProQState(bands = listOf(boostBand), autoGain = true))

        val lMan = dry.copyOf(); val rMan = dry.copyOf()
        KobirProQEngine(sr).processBlock(lMan, rMan, dryN, ProQState(bands = listOf(boostBand), autoGain = false))

        val errAuto = abs(rms(lAuto, dryN * 3 / 4, dryN) - dryRms)
        val errMan = abs(rms(lMan, dryN * 3 / 4, dryN) - dryRms)
        assertTrue("Auto Gain error ($errAuto) must be much smaller than Manual ($errMan)", errAuto < errMan)
        assertTrue("Auto Gain telemetry should be negative on +6 dB boost, got ${engAuto.autoGainDb}", engAuto.autoGainDb < -1.0f)
    }
}
