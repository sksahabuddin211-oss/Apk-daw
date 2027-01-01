package com.example

import com.example.audio.KobirProDsEngine
import com.example.audio.ProDsBandMode
import com.example.audio.ProDsChannelMode
import com.example.audio.ProDsDetectMode
import com.example.audio.ProDsState
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlin.math.sqrt

class ProDsProUnitTest {

    private fun rms(x: FloatArray, start: Int = x.size / 2, end: Int = x.size): Float {
        var sum = 0.0
        val count = (end - start).coerceAtLeast(1)
        for (i in start until end) sum += x[i] * x[i]
        return sqrt(sum / count).toFloat()
    }

    private fun sine(freqHz: Double, n: Int, sr: Double, amp: Double): FloatArray =
        FloatArray(n) { i -> (sin(2.0 * PI * freqHz * i / sr) * amp).toFloat() }

    @Test
    fun splitBandPreservesUltraHighAirAboveLp() {
        val sr = 48000.0
        val n = 16000
        // 7.5 kHz harsh sibilance + 18 kHz silky air
        val sib = sine(7500.0, n, sr, 0.35)
        val air = sine(18000.0, n, sr, 0.20)
        val mixed = FloatArray(n) { i -> sib[i] + air[i] }

        val state = ProDsState(
            thresholdDb = -28f,
            rangeDb = 12f,
            hpFreqHz = 5500f,
            lpFreqHz = 11000f,
            bandMode = ProDsBandMode.SPLIT_BAND,
            detectMode = ProDsDetectMode.SINGLE_VOCAL
        )

        val l = mixed.copyOf(); val r = mixed.copyOf()
        val eng = KobirProDsEngine(sr)
        val gr = eng.processBlock(l, r, n, state)
        assertTrue("Pro-DS must apply clear GR on 7.5 kHz sibilance, got $gr", gr < -4f)
        assertTrue("Split-Band must stay finite", l.all { it.isFinite() })

        // Verify 18 kHz air energy passes cleaner in Split-Band than in Wide-Band when sibilance triggers
        val lWide = mixed.copyOf(); val rWide = mixed.copyOf()
        KobirProDsEngine(sr).processBlock(lWide, rWide, n, state.copy(bandMode = ProDsBandMode.WIDE_BAND))

        // Correlate output strictly at 18 kHz to measure how much silky air survived
        fun corrAt(buf: FloatArray, freq: Double): Float {
            var sCos = 0.0; var sSin = 0.0
            val start = n / 2
            val len = n - start
            for (i in start until n) {
                val ph = 2.0 * PI * freq * i / sr
                sCos += buf[i] * kotlin.math.cos(ph)
                sSin += buf[i] * sin(ph)
            }
            return (sqrt(sCos * sCos + sSin * sSin) * 2.0 / len).toFloat()
        }
        val airSplit = corrAt(l, 18000.0)
        val airWide = corrAt(lWide, 18000.0)
        assertTrue("Split-Band ($airSplit) must preserve more 18 kHz air than Wide-Band ($airWide)", airSplit > airWide * 1.4f)
    }

    @Test
    fun singleVocalIgnoresLoudVowelAndTamesSibilance() {
        val sr = 48000.0
        val n = 16000
        val state = ProDsState(
            thresholdDb = -26f,
            rangeDb = 12f,
            hpFreqHz = 5500f,
            lpFreqHz = 13500f,
            detectMode = ProDsDetectMode.SINGLE_VOCAL,
            bandMode = ProDsBandMode.SPLIT_BAND
        )

        val lVowel = sine(1200.0, n, sr, 0.40); val rVowel = lVowel.copyOf()
        val grVowel = KobirProDsEngine(sr).processBlock(lVowel, rVowel, n, state)

        val lSib = sine(7200.0, n, sr, 0.30); val rSib = lSib.copyOf()
        val grSib = KobirProDsEngine(sr).processBlock(lSib, rSib, n, state)

        assertTrue("Loud 1.2 kHz vowel must NOT trigger heavy de-essing, got $grVowel", grVowel > -1.0f)
        assertTrue("Sharp 7.2 kHz sibilance must trigger strong de-essing, got $grSib", grSib < -5.0f)
    }

    @Test
    fun midModeLeavesSideChannelUntouched() {
        val sr = 48000.0
        val n = 16000
        val midSib = sine(7000.0, n, sr, 0.32)
        val sideTone = sine(7000.0, n, sr, 0.15)
        // L = M + S, R = M - S (use different freq on S so we can isolate S cleanly)
        val sidePure = sine(1500.0, n, sr, 0.22)
        val l = FloatArray(n) { i -> midSib[i] + sidePure[i] }
        val r = FloatArray(n) { i -> midSib[i] - sidePure[i] }
        val origSideRms = rms(FloatArray(n) { i -> (l[i] - r[i]) * 0.5f })

        KobirProDsEngine(sr).processBlock(
            l, r, n,
            ProDsState(
                thresholdDb = -28f,
                rangeDb = 12f,
                channelMode = ProDsChannelMode.MID,
                bandMode = ProDsBandMode.WIDE_BAND
            )
        )
        val outSideRms = rms(FloatArray(n) { i -> (l[i] - r[i]) * 0.5f })
        val outMidRms = rms(FloatArray(n) { i -> (l[i] + r[i]) * 0.5f })
        val origMidRms = rms(midSib)

        assertTrue("MID de-essing must duck Mid ($outMidRms vs $origMidRms)", outMidRms < origMidRms * 0.7f)
        assertTrue("MID de-essing must leave Side untouched ($outSideRms vs $origSideRms)", abs(outSideRms - origSideRms) < 0.02f)
        assertTrue("unused sanity", sideTone.isNotEmpty())
    }
}
