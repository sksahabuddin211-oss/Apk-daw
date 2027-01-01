package com.example

import com.example.audio.FreshAirFlavor
import com.example.audio.FreshAirState
import com.example.audio.KobirFreshAirEngine
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlin.math.sqrt

class FreshAirProUnitTest {

    private fun rms(x: FloatArray, start: Int = 0, end: Int = x.size): Float {
        var sum = 0.0
        val count = (end - start).coerceAtLeast(1)
        for (i in start until end) sum += x[i] * x[i]
        return sqrt(sum / count).toFloat()
    }

    private fun meanDiff(a: FloatArray, b: FloatArray, start: Int = 0): Float {
        var sum = 0.0
        val count = (a.size - start).coerceAtLeast(1)
        for (i in start until a.size) sum += abs(a[i] - b[i])
        return (sum / count).toFloat()
    }

    @Test
    fun allThreeFlavorsProduceDistinctVoicings() {
        val sr = 48000.0
        val n = 8192
        val base = FloatArray(n) { i ->
            (sin(2.0 * PI * 2400.0 * i / sr) * 0.14 +
                sin(2.0 * PI * 4000.0 * i / sr) * 0.14 +
                sin(2.0 * PI * 11500.0 * i / sr) * 0.14).toFloat()
        }

        val outputs = FreshAirFlavor.entries.associateWith { flavor ->
            val l = base.copyOf()
            val r = base.copyOf()
            val engine = KobirFreshAirEngine(sr)
            engine.processBlock(
                l, r, n,
                FreshAirState(
                    midAir = 65f,
                    highAir = 65f,
                    flavor = flavor,
                    sibilanceGuard = false,
                    autoTrim = false
                )
            )
            assertTrue("Flavor $flavor output must be finite", l.all { it.isFinite() } && r.all { it.isFinite() })
            l
        }

        val silky = outputs.getValue(FreshAirFlavor.SILKY)
        val crisp = outputs.getValue(FreshAirFlavor.CRISP)
        val tape = outputs.getValue(FreshAirFlavor.TAPE)

        assertTrue("SILKY and CRISP must differ", meanDiff(silky, crisp, n / 4) > 0.005f)
        assertTrue("SILKY and TAPE must differ", meanDiff(silky, tape, n / 4) > 0.005f)
        assertTrue("CRISP and TAPE must differ", meanDiff(crisp, tape, n / 4) > 0.005f)
    }

    @Test
    fun sibilanceGuardAttenuatesHarsh6600HzBursts() {
        val sr = 48000.0
        val n = 12000
        val sib = FloatArray(n) { i ->
            (sin(2.0 * PI * 6600.0 * i / sr) * 0.35).toFloat()
        }

        val lOn = sib.copyOf()
        val rOn = sib.copyOf()
        val engOn = KobirFreshAirEngine(sr)
        engOn.processBlock(
            lOn, rOn, n,
            FreshAirState(
                midAir = 75f,
                highAir = 85f,
                sibilanceGuard = true,
                autoTrim = false,
                flavor = FreshAirFlavor.CRISP
            )
        )

        val lOff = sib.copyOf()
        val rOff = sib.copyOf()
        val engOff = KobirFreshAirEngine(sr)
        engOff.processBlock(
            lOff, rOff, n,
            FreshAirState(
                midAir = 75f,
                highAir = 85f,
                sibilanceGuard = false,
                autoTrim = false,
                flavor = FreshAirFlavor.CRISP
            )
        )

        val dryRms = rms(sib, n / 2, n)
        val rmsOn = rms(lOn, n / 2, n)
        val rmsOff = rms(lOff, n / 2, n)
        val addedOn = (rmsOn - dryRms).coerceAtLeast(0f)
        val addedOff = (rmsOff - dryRms).coerceAtLeast(0f)
        assertTrue("Sibilance guard must report negative dB reduction, got ${engOn.sibGuardDb}", engOn.sibGuardDb < -1.0f)
        assertTrue("Sibilance guard ON ($rmsOn) must be softer than OFF ($rmsOff) on 6.6 kHz", rmsOn < rmsOff * 0.95f)
        assertTrue("Sibilance guard must tame added harsh air ($addedOn vs $addedOff)", addedOn < addedOff * 0.78f)
    }

    @Test
    fun oversampledHarmonicExciterBlocksDcOffsetAndStaysFinite() {
        val sr = 48000.0
        val n = 48000
        val src = FloatArray(n) { i ->
            (sin(2.0 * PI * 3200.0 * i / sr) * 0.25 +
                sin(2.0 * PI * 9800.0 * i / sr) * 0.20).toFloat()
        }
        val l = src.copyOf()
        val r = src.copyOf()
        val eng = KobirFreshAirEngine(sr)
        eng.processBlock(
            l, r, n,
            FreshAirState(
                midAir = 80f,
                highAir = 85f,
                harmonicEnabled = true,
                harmonicAmount = 0.85f,
                oversampling = 2,
                sibilanceGuard = false,
                autoTrim = false,
                flavor = FreshAirFlavor.SILKY
            )
        )

        assertTrue("Harmonic output must be finite", l.all { it.isFinite() } && r.all { it.isFinite() })
        var dcSum = 0.0
        val start = n / 2
        for (i in start until n) dcSum += l[i]
        val dcMean = abs(dcSum / (n - start))
        assertTrue("DC blocker must keep mean offset near 0, got $dcMean", dcMean < 1e-3)
        assertTrue("Air boost telemetry must be active", eng.airBoostAmt > 0.05f)
    }

    @Test
    fun autoTrimMatchesWetRmsCloserToDryRms() {
        val sr = 48000.0
        val n = 64000
        val dry = FloatArray(n) { i ->
            (sin(2.0 * PI * 320.0 * i / sr) * 0.14 +
                sin(2.0 * PI * 3000.0 * i / sr) * 0.12 +
                sin(2.0 * PI * 11000.0 * i / sr) * 0.12).toFloat()
        }
        val dryRms = rms(dry, n * 3 / 4, n)

        val lAuto = dry.copyOf()
        val rAuto = dry.copyOf()
        val engAuto = KobirFreshAirEngine(sr)
        engAuto.processBlock(
            lAuto, rAuto, n,
            FreshAirState(
                midAir = 70f,
                highAir = 70f,
                sibilanceGuard = false,
                autoTrim = true
            )
        )

        val lManual = dry.copyOf()
        val rManual = dry.copyOf()
        val engManual = KobirFreshAirEngine(sr)
        engManual.processBlock(
            lManual, rManual, n,
            FreshAirState(
                midAir = 70f,
                highAir = 70f,
                sibilanceGuard = false,
                autoTrim = false
            )
        )

        val errAuto = abs(rms(lAuto, n * 3 / 4, n) - dryRms)
        val errManual = abs(rms(lManual, n * 3 / 4, n) - dryRms)
        assertTrue("Auto Trim error ($errAuto) must be much smaller than Manual ($errManual)", errAuto < errManual)
        assertTrue("Auto Trim telemetry should reflect attenuation, got ${engAuto.autoTrimDb}", engAuto.autoTrimDb < -0.5f)
    }

    @Test
    fun bypassResetsTelemetryAndPassesCleanly() {
        val sr = 48000.0
        val n = 4096
        val dry = FloatArray(n) { i -> (sin(2.0 * PI * 1000.0 * i / sr) * 0.2).toFloat() }
        val l = dry.copyOf()
        val r = dry.copyOf()
        val eng = KobirFreshAirEngine(sr)
        eng.processBlock(l, r, n, FreshAirState(midAir = 80f, highAir = 80f, bypass = true))
        eng.processBlock(l, r, n, FreshAirState(midAir = 80f, highAir = 80f, bypass = true))
        assertTrue("Bypassed output must be finite", l.all { it.isFinite() } && r.all { it.isFinite() })
        assertTrue("Bypassed guard telemetry must be 0", eng.sibGuardDb == 0f)
        assertTrue("Bypassed air boost telemetry must be 0", eng.airBoostAmt == 0f)
    }
}
