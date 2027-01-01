package com.example

import com.example.audio.AudioEditorEngine
import com.example.audio.AutomationPoint
import com.example.audio.AutoTuneScale
import com.example.audio.BitDepth
import com.example.audio.DawClip
import com.example.audio.DawFxPlugin
import com.example.audio.DawMasterFx
import com.example.audio.DawPluginType
import com.example.audio.DawTrack
import com.example.audio.DawTrackFx
import com.example.audio.DspEngine
import com.example.audio.EditorRegion
import com.example.audio.LiveAutoTune
import com.example.audio.MixAudioEngine
import com.example.audio.MixParams
import com.example.audio.Mp3Encoder
import com.example.audio.MultitrackDawEngine
import com.example.audio.RealtimeDspProcessor
import com.example.audio.SpectrumAnalyzer
import com.example.audio.VocalPresets
import com.example.audio.WavCodec
import com.example.audio.WavData
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

class AudioEngineUnitTest {

    private fun makeSineWav(sampleRate: Int = 48000, durationSec: Float = 0.6f, freqHz: Float = 440f): WavData {
        val frames = (sampleRate * durationSec).toInt()
        val samples = FloatArray(frames) { i ->
            (sin(2.0 * PI * freqHz * i / sampleRate) * 0.45 + sin(2.0 * PI * 3200.0 * i / sampleRate) * 0.1).toFloat()
        }
        return WavData(samples, sampleRate, channels = 1, sourceBitDepth = 24)
    }

    @Test
    fun wavCodecRoundTrip16And24Bit() {
        val src = makeSineWav()
        val bytes16 = WavCodec.encodeWavBytes(src, BitDepth.PCM_16)
        val dec16 = WavCodec.decodeWavBytes(bytes16)
        assertEquals(src.frameCount, dec16.frameCount)
        assertEquals(48000, dec16.sampleRate)
        assertTrue(abs(dec16.samples[100] - src.samples[100]) < 0.002f)

        val bytes24 = WavCodec.encodeWavBytes(src, BitDepth.PCM_24)
        val dec24 = WavCodec.decodeWavBytes(bytes24)
        assertEquals(src.frameCount, dec24.frameCount)
        assertTrue(abs(dec24.samples[100] - src.samples[100]) < 0.0001f)
    }

    @Test
    fun allTwelvePresetsGenuinelyAlterAudio() {
        assertEquals(12, VocalPresets.all.size)
        val src = makeSineWav()
        VocalPresets.all.forEach { preset ->
            val out = DspEngine.process(src, preset.dsp)
            assertEquals(src.frameCount, out.frameCount)
            var diffSum = 0.0
            for (i in src.samples.indices) {
                diffSum += abs(out.samples[i] - src.samples[i])
            }
            assertTrue("Preset ${preset.name} must transform samples", diffSum / src.samples.size > 0.005)
        }
    }

    @Test
    fun editorTrimSplitFadeAndGainWork() {
        val src = makeSineWav()
        val trimmed = AudioEditorEngine.trim(src, 0.25f, 0.75f)
        assertEquals(src.frameCount / 2, trimmed.frameCount)

        val regions = listOf(EditorRegion(1, 0, src.frameCount, label = "Clip 1"))
        val split = AudioEditorEngine.splitRegions(regions, src.frameCount / 2, src.frameCount, nextId = 2)
        assertEquals(2, split.size)

        val faded = AudioEditorEngine.applyFadeIn(src, 0, src.frameCount, 100f)
        assertTrue(abs(faded.samples[0]) < 0.0001f)
        assertNotEquals(src.samples[10], faded.samples[10])

        val gained = AudioEditorEngine.applyRegionGain(src, 0, src.frameCount, -6f)
        assertTrue(gained.peakAmplitude() < src.peakAmplitude())
    }

    @Test
    fun mp3EncoderProducesValidFile() {
        val src = makeSineWav(sampleRate = 44100, durationSec = 0.5f)
        val tmp = File.createTempFile("kobir_test_", ".mp3")
        try {
            Mp3Encoder.encodeToFile(src, tmp, bitrateKbps = 192)
            assertTrue("MP3 output should be non-empty", tmp.length() > 1000L)
        } finally {
            tmp.delete()
        }
    }

    @Test
    fun realtimeDspProcessorUpdatesLiveWithoutNaN() {
        val sr = 48000
        val src = makeSineWav(sampleRate = sr, durationSec = 0.5f, freqHz = 440f)
        val processor = RealtimeDspProcessor(sr.toFloat(), 1)
        val chunk = 512

        val dryCopy = src.samples.copyOf()
        val wetParams = VocalPresets.all.first().dsp.copy(
            eqEnabled = true,
            lowMidGainDb = -6f,
            presenceGainDb = 6f,
            compressorEnabled = true,
            compThresholdDb = -24f,
            compRatio = 6f,
            deEsserEnabled = true,
            saturationEnabled = true,
            saturationDrive = 0.6f,
            saturationMix = 0.5f,
            exciterEnabled = true,
            exciterAmount = 0.5f,
            reverbEnabled = true,
            reverbMix = 0.35f,
            delayEnabled = true,
            delayMix = 0.25f,
            noiseReductionEnabled = true,
            noiseReductionAmount = 0.5f,
            normalizeEnabled = true,
            limiterEnabled = true
        )

        var diffSum = 0.0
        var sawGr = false
        var offset = 0
        while (offset + chunk <= dryCopy.size) {
            val block = dryCopy.copyOfRange(offset, offset + chunk)
            processor.processBlock(block, chunk, wetParams, wetActive = true, dryPeakLinear = 0.6f)
            if (processor.lastGainReductionDb < -0.5f) sawGr = true
            for (i in 0 until chunk) {
                assertTrue("Output must be finite", block[i].isFinite())
                assertTrue("Output must be clamped", block[i] in -1f..1f)
                diffSum += abs(block[i] - dryCopy[offset + i])
            }
            offset += chunk
        }
        assertTrue("Live DSP must alter audio meaningfully", diffSum / dryCopy.size > 0.02)
        assertTrue("Compressor GR telemetry must engage", sawGr)
    }

    @Test
    fun liveAutoTuneProducesFiniteClampedOutput() {
        val sr = 48000f
        val tuner = LiveAutoTune(sr)
        val total = (sr * 0.35f).toInt()
        for (i in 0 until total) {
            val sample = (sin(2.0 * PI * 432.0 * i / sr) * 0.5).toFloat()
            val out = tuner.processSample(
                input = sample,
                key = 0,
                scale = AutoTuneScale.MAJOR,
                retuneSpeedMs = 10f,
                mix = 1.0f
            )
            assertTrue("Auto-Tune sample must be finite", out.isFinite())
            assertTrue("Auto-Tune sample must be clamped", out in -1.5f..1.5f)
        }
    }

    @Test
    fun spectrumAnalyzerReturnsNormalized48Bins() {
        val sr = 48000f
        val src = makeSineWav(sampleRate = sr.toInt(), durationSec = 0.2f, freqHz = 1000f)
        val analyzer = SpectrumAnalyzer(48)
        val bins = analyzer.computeNormalizedBins(src.samples, src.samples.size, 1, sr)
        assertEquals(48, bins.size)
        assertTrue("All FFT bins must be in [0, 1]", bins.all { it in 0f..1f })
        assertTrue("Spectrum should detect energy around 1 kHz", bins.maxOrNull()!! > 0.2f)
    }

    @Test
    fun autoTrimSilenceRemovesLeadingAndTrailingSilence() {
        val sr = 48000
        val pad = sr / 4 // 250 ms silence on each side
        val body = sr / 4 // 250 ms tone
        val samples = FloatArray(pad + body + pad)
        for (i in 0 until body) {
            samples[pad + i] = (sin(2.0 * PI * 440.0 * i / sr) * 0.5).toFloat()
        }
        val wav = WavData(samples, sr, channels = 1, sourceBitDepth = 16)
        val trimmed = AudioEditorEngine.trimSilence(wav, thresholdDb = -38f, paddingMs = 40f)
        assertTrue("Trimmed length must be shorter than padded input", trimmed.frameCount < wav.frameCount)
        assertTrue("Trimmed length must preserve audible body", trimmed.frameCount >= body)
    }

    @Test
    fun mixEngineRenderMixdownBlendsStereoCleanly() {
        val sr = 48000
        val voice = makeSineWav(sampleRate = sr, durationSec = 0.3f, freqHz = 330f)
        val music = makeSineWav(sampleRate = sr, durationSec = 0.4f, freqHz = 180f)
        val params = MixParams(
            voiceGainDb = 0f,
            musicGainDb = -3f,
            voiceOffsetMs = 20f,
            duckingEnabled = true,
            duckAmount = 0.45f,
            pocketEqEnabled = true,
            pocketCutDb = -3.5f,
            glueReverbMix = 0.1f,
            masterLimiterCeilingDb = -0.5f
        )
        val mix = MixAudioEngine.renderMixdown(voice, music, params, sr)
        assertEquals(2, mix.channels)
        assertTrue("Mix must cover music length", mix.frameCount >= music.frameCount)
        for (s in mix.samples) {
            assertTrue("Mix sample must be finite", s.isFinite())
            assertTrue("Mix sample must respect limiter ceiling", abs(s) <= 1.0f)
        }
        assertTrue("Mix must contain audible output", mix.peakAmplitude() > 0.1f)
    }

    @Test
    fun dawEditorFullSuiteWorksCleanly() {
        val sr = 48000
        val src = makeSineWav(sampleRate = sr, durationSec = 0.5f, freqHz = 440f)

        // Zero-crossing snap stays in bounds
        val zc = AudioEditorEngine.findZeroCrossing(src, src.frameCount / 2)
        assertTrue(zc in 1 until src.frameCount - 1)

        // Cut range shrinks duration
        val cut = AudioEditorEngine.cutRange(src, src.frameCount / 4, src.frameCount / 2)
        assertTrue(cut.frameCount < src.frameCount)

        // Silence range zeroes middle
        val sil = AudioEditorEngine.silenceRange(src, src.frameCount / 4, src.frameCount / 2)
        assertTrue(abs(sil.samples[src.frameCount * 3 / 8]) < 0.001f)

        // Duplicate region extends audio length
        val r0 = listOf(EditorRegion(1, 0, src.frameCount, label = "Take 1"))
        val (dupWav, dupRegions) = AudioEditorEngine.duplicateRegion(src, r0, 1, nextId = 2)
        assertEquals(src.frameCount * 2, dupWav.frameCount)
        assertEquals(2, dupRegions.size)

        // Reverse preserves length and reverses sample order
        val rev = AudioEditorEngine.reverseRange(src, 0, src.frameCount)
        assertEquals(src.frameCount, rev.frameCount)
        assertEquals(src.samples[0], rev.samples.last(), 0.0001f)

        // Normalize pushes peak near -1 dB (~0.891)
        val norm = AudioEditorEngine.normalizeRange(src, 0, src.frameCount, -1f)
        assertTrue("Normalized peak should be near -1 dBFS", norm.peakAmplitude() in 0.85f..0.93f)

        // Pitch shift keeps duration finite & clamped
        val pitched = AudioEditorEngine.pitchShiftRange(src, 0, src.frameCount, 4f)
        assertEquals(src.frameCount, pitched.frameCount)
        assertTrue(pitched.samples.all { it.isFinite() && it in -1f..1f })

        // Time stretch changes duration proportionally
        val stretched = AudioEditorEngine.timeStretchPitchSafe(src, 0.75f)
        assertTrue("0.75x stretch must lengthen clip", stretched.frameCount > src.frameCount)

        // Automation curve attenuates start relative to end
        val autoPts = listOf(
            AutomationPoint(0, -18f),
            AutomationPoint(src.frameCount - 1, 0f)
        )
        val automated = AudioEditorEngine.applyAutomation(src, autoPts)
        assertTrue(abs(automated.samples[10]) < abs(src.samples[10]) * 0.25f)

        // Strip silence finds multiple phrase islands
        val gap = sr / 2
        val phrase = sr / 4
        val islandBuf = FloatArray(phrase + gap + phrase)
        for (i in 0 until phrase) {
            val v = (sin(2.0 * PI * 440.0 * i / sr) * 0.5).toFloat()
            islandBuf[i] = v
            islandBuf[phrase + gap + i] = v
        }
        val islandWav = WavData(islandBuf, sr, 1, 16)
        val islands = AudioEditorEngine.stripSilenceRegions(islandWav)
        assertTrue("Strip silence should detect 2 phrases", islands.size >= 2)
    }

    @Test
    fun multitrackDawMixdownBlendsTracksCleanly() {
        val sr = 48000
        val vocal = makeSineWav(sampleRate = sr, durationSec = 0.4f, freqHz = 380f)
        val beat = makeSineWav(sampleRate = sr, durationSec = 0.6f, freqHz = 140f)
        val t1 = DawTrack(
            id = 1,
            name = "Vocal 1",
            gainDb = 0f,
            pan = -0.2f,
            fx = DawTrackFx(eqEnabled = true, lowDb = -2f, midDb = 2f, highDb = 1.5f, reverbSend = 0.15f),
            clips = listOf(
                DawClip(
                    id = 1,
                    name = "Lead",
                    wav = vocal,
                    peaks = emptyList(),
                    startMs = 100L,
                    trimInMs = 20L,
                    trimOutMs = 350L,
                    fadeInMs = 30f,
                    fadeOutMs = 40f
                )
            )
        )
        val t2 = DawTrack(
            id = 2,
            name = "Beat",
            gainDb = -3f,
            pan = 0.2f,
            clips = listOf(DawClip(id = 2, name = "Instrumental", wav = beat, peaks = emptyList(), startMs = 0L))
        )
        val mixed = MultitrackDawEngine.renderMixdown(listOf(t1, t2), masterGainDb = 0f, targetSampleRate = sr)
        assertEquals(2, mixed.channels)
        assertTrue("Multitrack mix must cover longest clip", mixed.durationMs >= 580L)
        assertTrue("Multitrack mix must be audible", mixed.peakAmplitude() > 0.1f)
        assertTrue("All samples must be finite & clamped", mixed.samples.all { it.isFinite() && abs(it) <= 1f })
    }

    @Test
    fun allEightFlagshipPluginsAndMasterBusWorkCleanly() {
        val sr = 48000
        val src = makeSineWav(sampleRate = sr, durationSec = 0.45f, freqHz = 440f)
        val dryTrack = DawTrack(
            id = 1,
            name = "Dry",
            clips = listOf(DawClip(id = 1, name = "Take", wav = src, peaks = emptyList()))
        )
        val dryOut = MultitrackDawEngine.renderMixdown(listOf(dryTrack), masterGainDb = 0f, targetSampleRate = sr)

        DawPluginType.entries.forEachIndexed { idx, type ->
            val plugin = DawFxPlugin(
                id = idx + 1,
                type = type,
                enabled = true,
                slotIndex = 0,
                mix = 0.6f
            )
            val wetTrack = dryTrack.copy(fxPlugins = listOf(plugin), reverbSend = 0.25f, delaySend = 0.25f)
            val wetOut = MultitrackDawEngine.renderMixdown(
                tracks = listOf(wetTrack),
                masterGainDb = 0f,
                targetSampleRate = sr,
                masterFx = DawMasterFx(
                    eqEnabled = true,
                    lowDb = 2f,
                    compEnabled = true,
                    reverbReturnGain = 0.4f,
                    reverbPreDelayMs = 24f,
                    reverbLowCutHz = 200f,
                    delayReturnGain = 0.35f,
                    delayTempoSync = true,
                    delayPingPong = true
                ),
                bpm = 124f
            )
            assertEquals(2, wetOut.channels)
            assertTrue("Plugin ${type.name} must produce finite clamped audio", wetOut.samples.all { it.isFinite() && abs(it) <= 1f })
            var diff = 0.0
            for (i in dryOut.samples.indices) diff += abs(wetOut.samples[i] - dryOut.samples[i])
            assertTrue("Plugin ${type.name} must transform audio", diff / dryOut.samples.size > 0.0005)
        }
    }

    @Test
    fun customMasterBusPluginChainTransformsAudioCleanly() {
        val sr = 48000
        val src = makeSineWav(sampleRate = sr, durationSec = 0.5f, freqHz = 440f)
        val dryTrack = DawTrack(
            id = 1,
            name = "Lead",
            clips = listOf(DawClip(id = 1, name = "Take", wav = src, peaks = emptyList()))
        )
        val dryOut = MultitrackDawEngine.renderMixdown(listOf(dryTrack), masterGainDb = 0f, targetSampleRate = sr)

        val masterChain = listOf(
            DawFxPlugin(id = 501, type = DawPluginType.KOBIR_PRO_Q, enabled = true, slotIndex = 0, mix = 1f),
            DawFxPlugin(id = 502, type = DawPluginType.KOBIR_TUBE_CL1B, enabled = true, slotIndex = 1, mix = 0.8f),
            DawFxPlugin(id = 503, type = DawPluginType.KOBIR_FRESH_AIR, enabled = true, slotIndex = 2, mix = 0.7f),
            DawFxPlugin(id = 504, type = DawPluginType.KOBIR_MASTER_LEVEL, enabled = true, slotIndex = 9, mix = 1f)
        )
        val masterOut = MultitrackDawEngine.renderMixdown(
            tracks = listOf(dryTrack),
            masterGainDb = 0f,
            targetSampleRate = sr,
            masterFx = DawMasterFx(masterPlugins = masterChain),
            bpm = 120f
        )
        assertEquals(2, masterOut.channels)
        assertTrue("Master chain must output finite clamped audio", masterOut.samples.all { it.isFinite() && abs(it) <= 1f })
        assertTrue("Master chain must output audible signal", masterOut.peakAmplitude() > 0.1f)
        var diff = 0.0
        for (i in dryOut.samples.indices) diff += abs(masterOut.samples[i] - dryOut.samples[i])
        assertTrue("Custom Master chain must transform audio", diff / dryOut.samples.size > 0.001)
    }
}
