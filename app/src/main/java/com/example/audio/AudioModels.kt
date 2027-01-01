package com.example.audio

import kotlin.math.abs

enum class BitDepth(val bits: Int, val label: String) {
    PCM_16(16, "16-bit"),
    PCM_24(24, "24-bit")
}

enum class SampleRateOption(val hz: Int, val label: String) {
    SR_44100(44100, "44.1 kHz"),
    SR_48000(48000, "48 kHz")
}

enum class ChannelMode(val count: Int, val label: String) {
    MONO(1, "Mono"),
    STEREO(2, "Stereo")
}

enum class ExportFormat(val extension: String, val mimeType: String, val label: String) {
    WAV("wav", "audio/wav", "WAV PCM"),
    MP3("mp3", "audio/mpeg", "MP3 (LAME)")
}

data class AudioFormatConfig(
    val sampleRate: Int = 48000,
    val bitDepth: BitDepth = BitDepth.PCM_24,
    val channels: ChannelMode = ChannelMode.MONO
)

data class ExportSettings(
    val format: ExportFormat = ExportFormat.WAV,
    val sampleRate: Int = 48000,
    val bitDepth: BitDepth = BitDepth.PCM_24,
    val channels: ChannelMode = ChannelMode.MONO,
    val mp3BitrateKbps: Int = 256,
    val normalize: Boolean = false,
    val loudnessTarget: LoudnessTarget = LoudnessTarget.OFF,
    val truePeakGuard: Boolean = true,
    val dither: Boolean = true
)

/**
 * Interleaved normalized floating-point audio container in range [-1f, 1f].
 */
class WavData(
    val samples: FloatArray,
    val sampleRate: Int,
    val channels: Int,
    val sourceBitDepth: Int = 16
) {
    val frameCount: Int get() = if (channels > 0) samples.size / channels else 0
    val durationMs: Long get() = if (sampleRate > 0) (frameCount * 1000L) / sampleRate else 0L

    fun copySamples(): WavData = WavData(
        samples = samples.copyOf(),
        sampleRate = sampleRate,
        channels = channels,
        sourceBitDepth = sourceBitDepth
    )

    fun peakAmplitude(): Float {
        var maxVal = 0f
        for (s in samples) {
            val a = abs(s)
            if (a > maxVal) maxVal = a
        }
        return maxVal
    }
}

data class MeterTelemetry(
    val rmsDb: Float = -60f,
    val peakDb: Float = -60f,
    val vuDb: Float = -20f,
    val peakHoldDb: Float = -60f,
    val isClipping: Boolean = false,
    val waveformBars: List<Float> = emptyList()
)

data class MicrophoneOption(
    val id: Int,
    val name: String,
    val typeLabel: String
)

enum class EqBandType { LOW_SHELF, PEAKING, HIGH_SHELF }

data class EqBand(
    val name: String,
    val frequencyHz: Float,
    val gainDb: Float,
    val q: Float,
    val type: EqBandType
)

enum class AutoTuneScale(val label: String, val semitones: IntArray) {
    CHROMATIC("Chromatic", intArrayOf(0, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11)),
    MAJOR("Major", intArrayOf(0, 2, 4, 5, 7, 9, 11)),
    MINOR("Minor", intArrayOf(0, 2, 3, 5, 7, 8, 10))
}

val NOTE_NAMES = arrayOf("C", "C#", "D", "D#", "E", "F", "F#", "G", "G#", "A", "A#", "B")

data class DspChainParams(
    val presetId: String = "custom",
    val hpfEnabled: Boolean = true,
    val hpfCutoffHz: Float = 80f,

    val eqEnabled: Boolean = true,
    val lowShelfGainDb: Float = 0f,
    val lowShelfFreqHz: Float = 120f,
    val lowMidGainDb: Float = 0f,
    val lowMidFreqHz: Float = 380f,
    val lowMidQ: Float = 1.2f,
    val presenceGainDb: Float = 0f,
    val presenceFreqHz: Float = 3200f,
    val presenceQ: Float = 1.1f,
    val highShelfGainDb: Float = 0f,
    val highShelfFreqHz: Float = 9000f,

    val noiseReductionEnabled: Boolean = false,
    val noiseReductionAmount: Float = 0.35f,

    val deEsserEnabled: Boolean = false,
    val deEsserFreqHz: Float = 6500f,
    val deEsserThresholdDb: Float = -24f,
    val deEsserAmount: Float = 0.45f,

    val compressorEnabled: Boolean = true,
    val compThresholdDb: Float = -18f,
    val compRatio: Float = 3.0f,
    val compAttackMs: Float = 12f,
    val compReleaseMs: Float = 120f,
    val compMakeupDb: Float = 2.0f,

    val saturationEnabled: Boolean = false,
    val saturationDrive: Float = 0.25f,
    val saturationMix: Float = 0.3f,

    val exciterEnabled: Boolean = false,
    val exciterAmount: Float = 0.25f,
    val exciterFreqHz: Float = 4500f,

    val autoTuneEnabled: Boolean = false,
    val autoTuneKey: Int = 0, // 0=C .. 11=B
    val autoTuneScale: AutoTuneScale = AutoTuneScale.MAJOR,
    val autoTuneSpeedMs: Float = 25f,
    val autoTuneMix: Float = 0.75f,

    val doublerEnabled: Boolean = false,
    val doublerRateHz: Float = 0.8f,
    val doublerDepthMs: Float = 5.0f,
    val doublerWidth: Float = 0.75f,
    val doublerMix: Float = 0.25f,

    val reverbEnabled: Boolean = false,
    val reverbRoomSize: Float = 0.45f,
    val reverbDamping: Float = 0.45f,
    val reverbMix: Float = 0.14f,

    val delayEnabled: Boolean = false,
    val delayTimeMs: Float = 260f,
    val delayFeedback: Float = 0.28f,
    val delayMix: Float = 0.10f,
    val delayBpm: Float = 120f,
    val delayDivision: String = "1/8",

    val limiterEnabled: Boolean = true,
    val limiterCeilingDb: Float = -0.5f,

    val normalizeEnabled: Boolean = false,
    val normalizeTargetDb: Float = -1.0f
) {
    fun eqBands(): List<EqBand> = listOf(
        EqBand("Low", lowShelfFreqHz, lowShelfGainDb, 0.707f, EqBandType.LOW_SHELF),
        EqBand("Low-Mid", lowMidFreqHz, lowMidGainDb, lowMidQ, EqBandType.PEAKING),
        EqBand("Presence", presenceFreqHz, presenceGainDb, presenceQ, EqBandType.PEAKING),
        EqBand("Air", highShelfFreqHz, highShelfGainDb, 0.707f, EqBandType.HIGH_SHELF)
    )
}

data class MixParams(
    val voiceGainDb: Float = 0f,
    val musicGainDb: Float = -3f,
    val voicePan: Float = 0f,
    val musicPan: Float = 0f,
    val voiceMuted: Boolean = false,
    val musicMuted: Boolean = false,
    val voiceSolo: Boolean = false,
    val musicSolo: Boolean = false,
    val voiceOffsetMs: Float = 0f,
    val duckingEnabled: Boolean = true,
    val duckAmount: Float = 0.38f,
    val duckReleaseMs: Float = 260f,
    val pocketEqEnabled: Boolean = true,
    val pocketCutDb: Float = -3.0f,
    val pocketFreqHz: Float = 2200f,
    val glueReverbMix: Float = 0.08f,
    val masterLimiterCeilingDb: Float = -0.5f
)

data class MixTelemetry(
    val voiceVuDb: Float = -60f,
    val musicVuDb: Float = -60f,
    val masterVuDb: Float = -60f,
    val masterLufs: Float = -60f,
    val duckingDb: Float = 0f,
    val isClipping: Boolean = false
)

data class AudioStats(
    val peakDb: Float,
    val rmsDb: Float,
    val estimatedNoiseFloorDb: Float,
    val snrDb: Float,
    val dynamicRangeDb: Float
)

enum class EditorTool(val label: String) {
    POINTER("Select"),
    SCISSORS("Split"),
    RANGE("Range"),
    FADE("Fade"),
    AUTOMATION("Auto")
}

enum class EditorRulerMode(val label: String) {
    TIME("TIME"),
    BARS_BEATS("BARS")
}

data class EditorRegion(
    val id: Int,
    val startFrame: Int,
    val endFrame: Int,
    val gainDb: Float = 0f,
    val fadeInMs: Float = 0f,
    val fadeOutMs: Float = 0f,
    val label: String = "Clip 1",
    val colorIndex: Int = 0,
    val muted: Boolean = false,
    val reversed: Boolean = false
)

data class EditorMarker(
    val id: Int,
    val frame: Int,
    val label: String,
    val colorIndex: Int = 0
)

data class AutomationPoint(
    val frame: Int,
    val gainDb: Float // -24f..+6f
)

data class EditorClipboard(
    val wav: WavData,
    val label: String
)

data class EditorSnapshot(
    val samples: FloatArray,
    val sampleRate: Int,
    val channels: Int,
    val regions: List<EditorRegion>,
    val markers: List<EditorMarker> = emptyList(),
    val automationPoints: List<AutomationPoint> = emptyList()
)
