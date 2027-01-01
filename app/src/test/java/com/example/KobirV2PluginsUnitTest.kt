package com.example

import com.example.audio.Cla2aAnalogMode
import com.example.audio.Cla2aState
import com.example.audio.ClarityAiState
import com.example.audio.ClarityAnalysisMode
import com.example.audio.ClarityModelType
import com.example.audio.DawBus
import com.example.audio.DawClip
import com.example.audio.DawFxPlugin
import com.example.audio.DawPluginType
import com.example.audio.DawTrack
import com.example.audio.FreshAirState
import com.example.audio.HDelayState
import com.example.audio.HDelayStereoMode
import com.example.audio.KobirCla2aEngine
import com.example.audio.KobirClarityAiEngine
import com.example.audio.KobirFreshAirEngine
import com.example.audio.KobirHDelayEngine
import com.example.audio.KobirMasterLevelEngine
import com.example.audio.KobirProC2Engine
import com.example.audio.KobirProDsEngine
import com.example.audio.KobirVintageVerbEngine
import com.example.audio.MasterDitherMode
import com.example.audio.MasterLevelState
import com.example.audio.MultitrackDawEngine
import com.example.audio.ProC2Distortion
import com.example.audio.ProC2State
import com.example.audio.ProDsBandMode
import com.example.audio.ProDsDetectMode
import com.example.audio.ProDsState
import com.example.audio.VintageVerbAlgo
import com.example.audio.VintageVerbColor
import com.example.audio.VintageVerbState
import com.example.audio.WavData
import com.example.ui.components.parseKnobTypedValue
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlin.math.sqrt

class KobirV2PluginsUnitTest {

    private fun sine(frames: Int, sr: Double, freq: Double, amp: Double = 0.5): FloatArray =
        FloatArray(frames) { i -> (sin(2.0 * PI * freq * i / sr) * amp).toFloat() }

    private fun rms(buf: FloatArray, start: Int = 0, end: Int = buf.size): Double {
        var s = 0.0
        val n = (end - start).coerceAtLeast(1)
        for (i in start until end) s += buf[i] * buf[i].toDouble()
        return sqrt(s / n)
    }

    private fun allFinite(l: FloatArray, r: FloatArray): Boolean =
        l.all { it.isFinite() } && r.all { it.isFinite() }

    @Test
    fun proDsAttenuatesSibilanceAcrossSampleRates() {
        for (sr in listOf(44100.0, 48000.0, 96000.0)) {
            val n = (sr * 0.25).toInt()
            val dryL = sine(n, sr, 7200.0, 0.55)
            val l = dryL.copyOf()
            val r = dryL.copyOf()
            val engine = KobirProDsEngine(sr)
            val state = ProDsState(
                thresholdDb = -30f,
                rangeDb = 16f,
                hpFreqHz = 5000f,
                lpFreqHz = 12000f,
                detectMode = ProDsDetectMode.SINGLE_VOCAL,
                bandMode = ProDsBandMode.SPLIT_BAND
            )
            engine.processBlock(l, r, n, state)
            assertTrue("Pro-DS output must be finite @ $sr", allFinite(l, r))
            assertTrue("Pro-DS split band must attenuate 7.2kHz sibilance @ $sr", rms(l, n / 3, n) < rms(dryL, n / 3, n))

            val lw = dryL.copyOf()
            val rw = dryL.copyOf()
            engine.processBlock(lw, rw, n, state.copy(bandMode = ProDsBandMode.WIDE_BAND, detectMode = ProDsDetectMode.ALLROUND))
            assertTrue("Pro-DS wide band must be finite @ $sr", allFinite(lw, rw))
        }
    }

    @Test
    fun clarityAiSuppressesNoiseForAllModels() {
        val sr = 48000.0
        val n = 8192
        val noise = FloatArray(n) { i -> ((sin(i * 1.7321) * sin(i * 0.31415)) * 0.08).toFloat() }
        for (model in ClarityModelType.entries) {
            val l = noise.copyOf()
            val r = noise.copyOf()
            val engine = KobirClarityAiEngine(sr)
            val mode = if (model == ClarityModelType.DEEP_CLEAN) ClarityAnalysisMode.DOUBLE else ClarityAnalysisMode.SINGLE
            engine.processBlock(l, r, n, ClarityAiState(amount = 0.85f, model = model, analysisMode = mode))
            assertTrue("Clarity AI $model output must be finite", allFinite(l, r))
            assertTrue("Clarity AI $model must reduce noise floor", rms(l, n / 2, n) < rms(noise, n / 2, n) * 0.95)
        }
    }

    @Test
    fun clarityAiColaWindowHasNoBuzzRipple() {
        val sr = 48000.0
        val n = 8192
        val dry = sine(n, sr, 440.0, 0.5)
        val l = dry.copyOf()
        val r = dry.copyOf()
        val engine = KobirClarityAiEngine(sr)
        // Amount = 0f runs audio straight through the STFT analysis/synthesis overlap-add path
        engine.processBlock(l, r, n, ClarityAiState(amount = 0f, model = ClarityModelType.entries.first()))
        assertTrue("Clarity AI unity STFT must be finite", allFinite(l, r))
        // Check RMS consistency across consecutive 128-sample windows (a broken Hann^2 window drops by ~6 dB!)
        val chunkRms = mutableListOf<Double>()
        var off = 2048
        while (off + 128 <= n - 512) {
            chunkRms.add(rms(l, off, off + 128))
            off += 128
        }
        val minRms = chunkRms.minOrNull() ?: 0.0
        val maxRms = chunkRms.maxOrNull() ?: 0.0
        assertTrue("COLA window must keep steady envelope (min=$minRms, max=$maxRms)", minRms > 0.25 && (maxRms / minRms) < 1.35)
    }

    @Test
    fun freshAirEnhancesAndHandlesTrimAndHarmonics() {
        val sr = 48000.0
        val n = 4096
        val dry = FloatArray(n) { i ->
            (sin(2.0 * PI * 3200.0 * i / sr) * 0.15 + sin(2.0 * PI * 11000.0 * i / sr) * 0.15).toFloat()
        }
        val l = dry.copyOf()
        val r = dry.copyOf()
        val engine = KobirFreshAirEngine(sr)
        engine.processBlock(l, r, n, FreshAirState(midAir = 75f, highAir = 85f, trimDb = 0f, harmonicEnabled = true, harmonicAmount = 0.4f))
        assertTrue("Fresh Air must be finite", allFinite(l, r))
        assertTrue("Fresh Air must boost presence/air energy", rms(l, n / 4, n) > rms(dry, n / 4, n))
    }

    @Test
    fun vintageVerbGeneratesTailAcrossAlgosAndColors() {
        val sr = 48000.0
        val n = 16000
        val algos = listOf(
            VintageVerbAlgo.CONCERT_HALL,
            VintageVerbAlgo.PLATE,
            VintageVerbAlgo.CATHEDRAL,
            VintageVerbAlgo.NONLINEAR
        )
        for (algo in algos) {
            for (color in VintageVerbColor.entries) {
                val l = FloatArray(n).also { it[0] = 0.8f; it[1] = 0.6f }
                val r = FloatArray(n).also { it[0] = 0.8f; it[1] = 0.6f }
                val engine = KobirVintageVerbEngine(sr)
                engine.processBlock(l, r, n, VintageVerbState(algo = algo, color = color, mix = 100f, decaySec = 2.5f, preDelayMs = 5f))
                assertTrue("VintageVerb $algo/$color must be finite", allFinite(l, r))
                assertTrue("VintageVerb $algo/$color must produce tail energy", rms(l, n / 3, n) > 0.0001)
            }
        }
    }

    @Test
    fun hDelayPingPongLoFiAndHighFeedbackGuard() {
        val sr = 48000.0
        val n = 16384
        val l = FloatArray(n) { i -> if (i < 512) (sin(2.0 * PI * 440.0 * i / sr) * 0.7).toFloat() else 0f }
        val r = FloatArray(n)
        val engine = KobirHDelayEngine(sr)
        engine.processBlock(
            l, r, n,
            HDelayState(
                delayMs = 80f,
                stereoMode = HDelayStereoMode.PING_PONG,
                feedbackPct = 200f, // runaway protection test
                loFi = true,
                analogMode = 3,
                dryWetPct = 100f
            ),
            hostBpm = 120f
        )
        assertTrue("H-Delay 200% feedback must stay finite", allFinite(l, r))
        assertTrue("H-Delay must stay bounded", l.all { abs(it) <= 2.5f } && r.all { abs(it) <= 2.5f })
        assertTrue("H-Delay must echo signal", rms(l, 2000, n) + rms(r, 2000, n) > 0.01)
    }

    @Test
    fun masterLevelLufsSetLevelAndDitherWork() {
        val sr = 48000.0
        val n = 24000 // 0.5s
        val l = sine(n, sr, 1000.0, 0.9)
        val r = sine(n, sr, 1000.0, 0.9)
        val engine = KobirMasterLevelEngine(sr)
        engine.processBlock(l, r, n, MasterLevelState(targetLufs = -14f, ceilingDbtp = -1.0f, dither = MasterDitherMode.BIT_16))
        assertTrue("Master Level must be finite", allFinite(l, r))
        val ceilLin = Math.pow(10.0, -1.0 / 20.0).toFloat() + 0.05f
        assertTrue("Master Level must clamp near ceiling", l.all { abs(it) <= ceilLin })
        assertTrue("Master Level should measure integrated LUFS", engine.integratedLufs > -50f)
        val gain = engine.computeSetLevelGain(-14f)
        assertTrue("Set Level gain must be finite and bounded", gain.isFinite() && gain in -18f..18f)
    }

    @Test
    fun customBusRoutingDirectAndSendsWorkInMixdown() {
        val sr = 48000
        val n = sr / 2
        val wav = WavData(sine(n, sr.toDouble(), 440.0, 0.45), sr, 1, 24)
        val bus = DawBus(
            id = 1,
            name = "Vocal Bus",
            gainDb = 0f,
            pan = 0f,
            fxPlugins = listOf(DawFxPlugin(id = 901, type = DawPluginType.KOBIR_PRO_DS, enabled = true, mix = 1f))
        )
        val directTrack = DawTrack(
            id = 1,
            name = "Lead",
            outputBusId = bus.id,
            clips = listOf(DawClip(id = 1, name = "V", wav = wav, peaks = emptyList()))
        )
        val mutedBus = bus.copy(muted = true)
        val normalOut = MultitrackDawEngine.renderMixdown(listOf(directTrack), masterGainDb = 0f, targetSampleRate = sr, buses = listOf(bus))
        val mutedOut = MultitrackDawEngine.renderMixdown(listOf(directTrack), masterGainDb = 0f, targetSampleRate = sr, buses = listOf(mutedBus))
        assertTrue("Direct routed bus must produce audible output", normalOut.peakAmplitude() > 0.05f)
        assertTrue("Muting target bus must silence direct-routed track", mutedOut.peakAmplitude() < 0.01f)

        val sendTrack = DawTrack(
            id = 2,
            name = "Send",
            outputBusId = null,
            busSends = mapOf(bus.id to 0.8f),
            busPreFader = setOf(bus.id),
            gainDb = -60f,
            clips = listOf(DawClip(id = 2, name = "S", wav = wav, peaks = emptyList()))
        )
        val sendOut = MultitrackDawEngine.renderMixdown(listOf(sendTrack), masterGainDb = 0f, targetSampleRate = sr, buses = listOf(bus))
        assertTrue("Pre-fader bus send must still feed bus when track fader is down", sendOut.peakAmplitude() > 0.02f)
    }

    @Test
    fun knobTypedValueParserHandlesUnits() {
        val k = parseKnobTypedValue("2.5k", 20f, 20000f)
        assertNotNull(k)
        assertEquals(2500f, k!!, 0.1f)
        assertEquals(-3.5f, parseKnobTypedValue("-3.5dB", -24f, 24f)!!, 0.01f)
        assertEquals(120f, parseKnobTypedValue("120Hz", 20f, 20000f)!!, 0.01f)
        assertEquals(0.5f, parseKnobTypedValue("0.5s", 0.05f, 10f)!!, 0.01f)
    }

    @Test
    fun cla2aCompressesVocalAndCalibratesGainAndVu() {
        val sr = 48000.0
        val n = 24000 // 0.5s
        val dry = sine(n, sr, 440.0, 0.25) // ~ -12 dBFS vocal peak
        val l = dry.copyOf()
        val r = dry.copyOf()
        val engine = KobirCla2aEngine(sr)
        val gr = engine.processBlock(l, r, n, Cla2aState(gain = 40f, peakReduction = 50f, hiFreq = 0f, analogMode = Cla2aAnalogMode.HZ_60))
        assertTrue("CLA-2A output must be finite", allFinite(l, r))
        assertTrue("CLA-2A default peakReduction=50 must produce measurable gain reduction ($gr dB)", gr < -1.0f)
        assertTrue("CLA-2A input VU meter should read above -20 VU (${engine.meterVuInDb})", engine.meterVuInDb > -15f)

        // Gain = 80 should boost significantly vs gain = 40
        val boostL = dry.copyOf()
        val boostR = dry.copyOf()
        val boostEngine = KobirCla2aEngine(sr)
        boostEngine.processBlock(boostL, boostR, n, Cla2aState(gain = 80f, peakReduction = 50f, analogMode = Cla2aAnalogMode.OFF))
        assertTrue("CLA-2A gain=80 must boost RMS over gain=40", rms(boostL, n / 2, n) > rms(l, n / 2, n) * 1.4)
    }

    @Test
    fun proC2CompressesAndLimitsCleanly() {
        val sr = 48000.0
        val n = 16000
        val dry = sine(n, sr, 300.0, 0.65)
        val l = dry.copyOf()
        val r = dry.copyOf()
        val engine = KobirProC2Engine(sr)
        val gr = engine.processBlock(
            l, r, n,
            ProC2State(
                threshold = -24f,
                ratio = 6f,
                makeUp = 10f,
                limiterOn = true,
                limiterThreshold = -3f,
                distortion = ProC2Distortion.SOFT
            )
        )
        assertTrue("Pro-C 2 output must be finite", allFinite(l, r))
        assertTrue("Pro-C 2 must register compression GR ($gr dB)", gr < -2.0f)
        val ceilLin = Math.pow(10.0, -3.0 / 20.0).toFloat() + 0.02f
        assertTrue("Pro-C 2 limiter must keep peaks under ceiling", l.drop(n / 4).all { abs(it) <= ceilLin })
    }
}

