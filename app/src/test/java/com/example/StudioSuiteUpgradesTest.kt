package com.example

import com.example.audio.BpmKeyDetector
import com.example.audio.DawClip
import com.example.audio.DawFxPlugin
import com.example.audio.DawMasterFx
import com.example.audio.DawPluginType
import com.example.audio.DawTrack
import com.example.audio.MultitrackDawEngine
import com.example.audio.WavData
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.sin
import kotlin.math.sqrt

class StudioSuiteUpgradesTest {

    @Test
    fun bpmKeyDetector_identifies120BpmAndAMinor() {
        val sr = 24000
        val seconds = 8
        val total = sr * seconds
        val samples = FloatArray(total)
        val beatInterval = (sr * 0.5f).toInt() // 120 BPM
        // A minor triad: A3 (220Hz), C4 (261.63Hz), E4 (329.63Hz)
        val freqs = doubleArrayOf(220.0, 261.63, 329.63)
        for (i in 0 until total) {
            val posInBeat = i % beatInterval
            val env = exp(-posInBeat / (sr * 0.09))
            var v = 0.0
            for (f in freqs) v += sin(2.0 * PI * f * i / sr) * 0.28
            samples[i] = (v * env).toFloat()
        }
        val res = BpmKeyDetector.analyze(WavData(samples, sr, channels = 1, sourceBitDepth = 16))
        assertTrue("Expected ~120 BPM, got ${res.bpm}", abs(res.bpm - 120f) <= 3f || abs(res.bpm - 60f) <= 2f)
        assertEquals("A", res.rootNote)
        assertTrue("Expected A Minor, got ${res.keyLabel}", res.isMinor)
    }

    @Test
    fun monoCheck_collapsesStereoMixToEqualLR() {
        val sr = 48000
        val frames = sr / 2
        val stereo = FloatArray(frames * 2)
        for (i in 0 until frames) {
            stereo[i * 2] = sin(2.0 * PI * 440.0 * i / sr).toFloat() * 0.4f
            stereo[i * 2 + 1] = sin(2.0 * PI * 880.0 * i / sr).toFloat() * 0.1f
        }
        val clip = DawClip(1, "Stereo", WavData(stereo, sr, 2, 16), emptyList())
        val track = DawTrack(1, "Synth", clips = listOf(clip))
        val out = MultitrackDawEngine.renderMixdown(
            tracks = listOf(track),
            targetSampleRate = sr,
            masterFx = DawMasterFx(monoCheck = true)
        )
        // After smooth width ramp settles (~last quarter), L and R must match identically
        var maxDiff = 0f
        for (i in (frames * 3 / 4) until frames) {
            val d = abs(out.samples[i * 2] - out.samples[i * 2 + 1])
            if (d > maxDiff) maxDiff = d
        }
        assertTrue("Expected mono L==R parity, maxDiff=$maxDiff", maxDiff < 0.01f)
    }

    @Test
    fun smoothSidechain_neverOverDucksMusicTrack() {
        val sr = 48000
        val frames = sr // 1s
        val vocal = FloatArray(frames)
        val beat = FloatArray(frames)
        for (i in 0 until frames) {
            // Loud vocal-band signal (1.2 kHz)
            vocal[i] = sin(2.0 * PI * 1200.0 * i / sr).toFloat() * 0.85f
            beat[i] = sin(2.0 * PI * 220.0 * i / sr).toFloat() * 0.45f
        }
        val vTrack = DawTrack(1, "Vocal", clips = listOf(DawClip(1, "V", WavData(vocal, sr, 1, 16), emptyList())))
        val bTrack = DawTrack(2, "Beat", sidechainDuckTarget = true, clips = listOf(DawClip(2, "B", WavData(beat, sr, 1, 16), emptyList())))

        val dryMix = MultitrackDawEngine.renderMixdown(
            tracks = listOf(vTrack, bTrack),
            targetSampleRate = sr,
            masterFx = DawMasterFx(smoothSidechainEnabled = false)
        )
        val duckedMix = MultitrackDawEngine.renderMixdown(
            tracks = listOf(vTrack, bTrack),
            targetSampleRate = sr,
            masterFx = DawMasterFx(
                smoothSidechainEnabled = true,
                smoothSidechainDepthDb = 3.0f,
                smoothSidechainBlend = 0.85f,
                smoothSidechainSourceTrackId = 1
            )
        )
        // Measure strictly the 220 Hz beat component energy (orthogonal to 1200 Hz vocal!)
        fun beatToneAmp(wav: WavData): Double {
            var re = 0.0
            var im = 0.0
            var c = 0
            for (i in (frames / 2) until frames) {
                val x = wav.samples[i * 2].toDouble()
                val w = 2.0 * PI * 220.0 * i / sr
                re += x * kotlin.math.cos(w)
                im += x * sin(w)
                c++
            }
            return (2.0 / c.coerceAtLeast(1)) * sqrt(re * re + im * im)
        }
        val bDry = beatToneAmp(dryMix)
        val bDuck = beatToneAmp(duckedMix)
        assertTrue("Expected ducked beat finite & not over-ducked: dry=$bDry duck=$bDuck", bDuck.isFinite() && bDuck > bDry * 0.65)
        assertTrue("Expected gentle attenuation under vocal trigger: dry=$bDry duck=$bDuck", bDuck < bDry * 0.96)
    }

    @Test
    fun customReverbAuxBus_andDuckingTail_renderCleanly() {
        val sr = 48000
        val frames = sr / 2
        val samples = FloatArray(frames) { i ->
            if (i < sr / 4) sin(2.0 * PI * 440.0 * i / sr).toFloat() * 0.4f else 0f
        }
        val clip = DawClip(1, "Lead", WavData(samples, sr, 1, 16), emptyList())
        val track = DawTrack(1, "Vocal", reverbSend = 0.65f, delaySend = 0.45f, clips = listOf(clip))
        val out = MultitrackDawEngine.renderMixdown(
            tracks = listOf(track),
            targetSampleRate = sr,
            masterFx = DawMasterFx(
                reverbDuckEnabled = true,
                reverbDuckDepthDb = 4.0f,
                delayDuckEnabled = true,
                delayDuckDepthDb = 4.5f,
                auxReverbPlugins = listOf(
                    DawFxPlugin(901, DawPluginType.KOBIR_PRO_Q, enabled = true, slotIndex = 0),
                    DawFxPlugin(902, DawPluginType.KOBIR_VINTAGE_VERB, enabled = true, slotIndex = 1)
                )
            )
        )
        for (x in out.samples) {
            assertTrue("Non-finite audio sample detected", x.isFinite())
        }
    }
}
