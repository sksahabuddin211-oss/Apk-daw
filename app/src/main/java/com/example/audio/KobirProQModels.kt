package com.example.audio

import androidx.compose.ui.graphics.Color
import kotlin.math.exp
import kotlin.math.ln

const val PROQ_MAX_BANDS = 24

enum class ProQProcessingMode(val label: String, val shortLabel: String) {
    ZERO_LATENCY("Zero Latency", "Zero"),
    NATURAL_PHASE("Natural Phase", "Natural"),
    LINEAR_PHASE("Linear Phase", "Linear"),
    MINIMUM_PHASE("Minimum Phase", "MinPhs"),
    DYNAMIC_EQ("Dynamic EQ", "DynEQ"),
    SPECTRAL_DYNAMICS("Spectral Dynamics", "Spectral")
}

enum class ProQFilterType(val label: String, val shortLabel: String) {
    BELL("Bell", "Bell"),
    LOW_SHELF("Low Shelf", "LoShf"),
    HIGH_SHELF("High Shelf", "HiShf"),
    HIGH_PASS("High Pass", "HPF"),
    LOW_PASS("Low Pass", "LPF"),
    NOTCH("Notch", "Notch"),
    BAND_PASS("Band Pass", "BPF"),
    TILT_SHELF("Tilt Shelf", "Tilt"),
    ALL_PASS("All Pass", "AllP")
}

enum class ProQChannelPlacement(val label: String, val badge: String) {
    STEREO("Stereo", "ST"),
    LEFT("Left", "L"),
    RIGHT("Right", "R"),
    MID("Mid", "M"),
    SIDE("Side", "S")
}

enum class ProQChannelMode(val label: String) {
    LR("Left/Right"),
    MS("Mid/Side")
}

enum class ProQAnalyzerMode(val label: String) {
    PRE_EQ("Pre-EQ"),
    POST_EQ("Post-EQ"),
    PRE_POST("Pre+Post"),
    OFF("Off")
}

enum class ProQFftSize(val size: Int, val label: String) {
    FFT_4096(4096, "4096"),
    FFT_8192(8192, "8192"),
    FFT_16384(16384, "16384")
}

enum class ProQAnalyzerSpeed(val label: String, val decay: Float) {
    FAST("Fast", 0.72f),
    MEDIUM("Medium", 0.86f),
    SLOW("Slow", 0.94f)
}

val ProQBandColors = listOf(
    Color(0xFF38BDF8), // Sky
    Color(0xFFA3E635), // Lime
    Color(0xFFE879F9), // Magenta
    Color(0xFF60A5FA), // Blue
    Color(0xFF2DD4BF), // Teal
    Color(0xFFFB923C), // Orange
    Color(0xFF4ADE80), // Green
    Color(0xFFC084FC), // Violet
    Color(0xFFF43F5E), // Rose
    Color(0xFFFACC15), // Gold
    Color(0xFF22D3EE), // Cyan
    Color(0xFFFB7185)  // Coral
)

val ProQSlopesDbOct = listOf(6, 12, 18, 24, 36, 48, 72, 96)

data class ProQBand(
    val id: Int,
    val enabled: Boolean = true,
    val solo: Boolean = false,
    val type: ProQFilterType = ProQFilterType.BELL,
    val freqHz: Float = 1000f,
    val gainDb: Float = 0f,
    val q: Float = 1.0f,
    val slopeDbOct: Int = 12,
    val placement: ProQChannelPlacement = ProQChannelPlacement.STEREO,
    // Per-band Dynamic EQ
    val dynEnabled: Boolean = false,
    val dynUpward: Boolean = false,
    val dynThresholdDb: Float = -22f,
    val dynRangeDb: Float = -6f,
    val dynAttackMs: Float = 12f,
    val dynReleaseMs: Float = 140f,
    val dynSidechain: Boolean = false,
    val colorIndex: Int = 0
) {
    fun color(): Color = ProQBandColors[colorIndex.mod(ProQBandColors.size)]
}

data class ProQState(
    val bands: List<ProQBand> = emptyList(),
    val selectedBandId: Int? = null,
    val processingMode: ProQProcessingMode = ProQProcessingMode.ZERO_LATENCY,
    val channelMode: ProQChannelMode = ProQChannelMode.LR,
    val globalBypass: Boolean = false,
    val outputGainDb: Float = 0f,
    val displayRangeDb: Float = 12f,
    val analyzerMode: ProQAnalyzerMode = ProQAnalyzerMode.POST_EQ,
    val fftSize: ProQFftSize = ProQFftSize.FFT_4096,
    val analyzerSpeed: ProQAnalyzerSpeed = ProQAnalyzerSpeed.MEDIUM,
    val analyzerResolution: Int = 96,
    val peakHold: Boolean = true,
    val showRefSpectrum: Boolean = false,
    val autoGain: Boolean = false,
    val presetName: String = "Default Flat"
)

data class ProQPreset(
    val name: String,
    val bands: List<ProQBand>,
    val mode: ProQProcessingMode = ProQProcessingMode.ZERO_LATENCY,
    val outputGainDb: Float = 0f
)

fun proQLogNormToFreq(norm: Float, minHz: Float = 10f, maxHz: Float = 30000f): Float {
    val safeMin = minHz.coerceIn(10f, 20000f)
    val safeMax = maxHz.coerceIn(safeMin + 50f, 30000f)
    val lo = ln(safeMin.toDouble())
    val hi = ln(safeMax.toDouble())
    return exp(lo + norm.coerceIn(0f, 1f) * (hi - lo)).toFloat().coerceIn(10f, 30000f)
}

fun proQFreqToLogNorm(freqHz: Float, minHz: Float = 10f, maxHz: Float = 30000f): Float {
    val safeMin = minHz.coerceIn(10f, 20000f)
    val safeMax = maxHz.coerceIn(safeMin + 50f, 30000f)
    val lo = ln(safeMin.toDouble())
    val hi = ln(safeMax.toDouble())
    val f = freqHz.coerceIn(safeMin, safeMax).toDouble()
    return ((ln(f) - lo) / (hi - lo)).toFloat().coerceIn(0f, 1f)
}

fun formatProQFreq(hz: Float): String = when {
    hz >= 10000f -> "${"%.1f".format(hz / 1000f)} kHz"
    hz >= 1000f -> "${"%.2f".format(hz / 1000f)} kHz"
    hz >= 100f -> "${hz.toInt()} Hz"
    else -> "${"%.1f".format(hz)} Hz"
}

/**
 * Built-in flagship vocal & mixing presets (11 dedicated vocal presets + Flat).
 */
val BuiltInProQPresets: List<ProQPreset> = listOf(
    ProQPreset("Default Flat", emptyList()),
    ProQPreset(
        "Clean Studio Vocal",
        listOf(
            ProQBand(1, type = ProQFilterType.HIGH_PASS, freqHz = 82f, slopeDbOct = 18, colorIndex = 0),
            ProQBand(2, type = ProQFilterType.BELL, freqHz = 240f, gainDb = -2.2f, q = 1.6f, colorIndex = 1),
            ProQBand(3, type = ProQFilterType.BELL, freqHz = 3400f, gainDb = 2.0f, q = 1.2f, colorIndex = 4),
            ProQBand(4, type = ProQFilterType.HIGH_SHELF, freqHz = 11500f, gainDb = 2.4f, q = 0.7f, colorIndex = 2)
        )
    ),
    ProQPreset(
        "Warm Vocal",
        listOf(
            ProQBand(1, type = ProQFilterType.HIGH_PASS, freqHz = 68f, slopeDbOct = 12, colorIndex = 0),
            ProQBand(2, type = ProQFilterType.LOW_SHELF, freqHz = 190f, gainDb = 2.6f, q = 0.75f, colorIndex = 5),
            ProQBand(3, type = ProQFilterType.BELL, freqHz = 3100f, gainDb = -1.6f, q = 2.0f, colorIndex = 8),
            ProQBand(4, type = ProQFilterType.HIGH_SHELF, freqHz = 9500f, gainDb = 1.4f, q = 0.7f, colorIndex = 9)
        ),
        mode = ProQProcessingMode.NATURAL_PHASE
    ),
    ProQPreset(
        "Bright Vocal",
        listOf(
            ProQBand(1, type = ProQFilterType.HIGH_PASS, freqHz = 95f, slopeDbOct = 18, colorIndex = 0),
            ProQBand(2, type = ProQFilterType.BELL, freqHz = 320f, gainDb = -2.0f, q = 1.4f, colorIndex = 3),
            ProQBand(3, type = ProQFilterType.BELL, freqHz = 4500f, gainDb = 2.8f, q = 1.1f, colorIndex = 6),
            ProQBand(4, type = ProQFilterType.HIGH_SHELF, freqHz = 10000f, gainDb = 4.2f, q = 0.7f, colorIndex = 10)
        )
    ),
    ProQPreset(
        "Radio Voice",
        listOf(
            ProQBand(1, type = ProQFilterType.HIGH_PASS, freqHz = 280f, slopeDbOct = 24, colorIndex = 0),
            ProQBand(2, type = ProQFilterType.BELL, freqHz = 1350f, gainDb = 5.0f, q = 1.3f, colorIndex = 5),
            ProQBand(3, type = ProQFilterType.BELL, freqHz = 2400f, gainDb = 3.2f, q = 1.6f, colorIndex = 9),
            ProQBand(4, type = ProQFilterType.LOW_PASS, freqHz = 3900f, slopeDbOct = 24, colorIndex = 8)
        )
    ),
    ProQPreset(
        "Deep Male Vocal",
        listOf(
            ProQBand(1, type = ProQFilterType.HIGH_PASS, freqHz = 60f, slopeDbOct = 18, colorIndex = 0),
            ProQBand(2, type = ProQFilterType.BELL, freqHz = 115f, gainDb = 3.2f, q = 1.1f, colorIndex = 3),
            ProQBand(3, type = ProQFilterType.BELL, freqHz = 390f, gainDb = -2.6f, q = 2.0f, colorIndex = 1),
            ProQBand(4, type = ProQFilterType.BELL, freqHz = 2800f, gainDb = 2.2f, q = 1.2f, colorIndex = 4),
            ProQBand(5, type = ProQFilterType.HIGH_SHELF, freqHz = 10500f, gainDb = 1.8f, q = 0.7f, colorIndex = 7)
        )
    ),
    ProQPreset(
        "Female Vocal Clarity",
        listOf(
            ProQBand(1, type = ProQFilterType.HIGH_PASS, freqHz = 115f, slopeDbOct = 18, colorIndex = 0),
            ProQBand(2, type = ProQFilterType.BELL, freqHz = 290f, gainDb = -2.0f, q = 1.8f, colorIndex = 2),
            ProQBand(3, type = ProQFilterType.BELL, freqHz = 3800f, gainDb = 2.6f, q = 1.3f, colorIndex = 4),
            ProQBand(4, type = ProQFilterType.BELL, freqHz = 6800f, gainDb = -1.5f, q = 3.5f, dynEnabled = true, dynRangeDb = -4.5f, colorIndex = 8),
            ProQBand(5, type = ProQFilterType.HIGH_SHELF, freqHz = 12500f, gainDb = 3.4f, q = 0.7f, colorIndex = 10)
        )
    ),
    ProQPreset(
        "Podcast Voice",
        listOf(
            ProQBand(1, type = ProQFilterType.HIGH_PASS, freqHz = 85f, slopeDbOct = 24, colorIndex = 0),
            ProQBand(2, type = ProQFilterType.BELL, freqHz = 145f, gainDb = 2.2f, q = 1.0f, colorIndex = 5),
            ProQBand(3, type = ProQFilterType.BELL, freqHz = 420f, gainDb = -3.0f, q = 2.2f, colorIndex = 1),
            ProQBand(4, type = ProQFilterType.BELL, freqHz = 3200f, gainDb = 2.8f, q = 1.1f, colorIndex = 6),
            ProQBand(5, type = ProQFilterType.BELL, freqHz = 6500f, gainDb = -1.2f, q = 3.8f, dynEnabled = true, dynRangeDb = -4.0f, colorIndex = 8)
        ),
        mode = ProQProcessingMode.DYNAMIC_EQ
    ),
    ProQPreset(
        "Voiceover Presence",
        listOf(
            ProQBand(1, type = ProQFilterType.HIGH_PASS, freqHz = 78f, slopeDbOct = 18, colorIndex = 0),
            ProQBand(2, type = ProQFilterType.LOW_SHELF, freqHz = 160f, gainDb = 1.8f, q = 0.7f, colorIndex = 3),
            ProQBand(3, type = ProQFilterType.BELL, freqHz = 2600f, gainDb = 2.4f, q = 1.3f, colorIndex = 4),
            ProQBand(4, type = ProQFilterType.BELL, freqHz = 5200f, gainDb = 1.8f, q = 1.8f, colorIndex = 9),
            ProQBand(5, type = ProQFilterType.HIGH_SHELF, freqHz = 12000f, gainDb = 2.6f, q = 0.7f, colorIndex = 2)
        )
    ),
    ProQPreset(
        "Vocal Mud Removal",
        listOf(
            ProQBand(1, type = ProQFilterType.HIGH_PASS, freqHz = 92f, slopeDbOct = 24, colorIndex = 0),
            ProQBand(2, type = ProQFilterType.BELL, freqHz = 220f, gainDb = -3.2f, q = 2.4f, dynEnabled = true, dynRangeDb = -4.5f, colorIndex = 5),
            ProQBand(3, type = ProQFilterType.BELL, freqHz = 360f, gainDb = -3.8f, q = 2.0f, colorIndex = 1),
            ProQBand(4, type = ProQFilterType.BELL, freqHz = 580f, gainDb = -1.8f, q = 2.6f, colorIndex = 3)
        ),
        mode = ProQProcessingMode.DYNAMIC_EQ
    ),
    ProQPreset(
        "Harshness Control",
        listOf(
            ProQBand(1, type = ProQFilterType.BELL, freqHz = 2600f, gainDb = -1.5f, q = 3.2f, dynEnabled = true, dynRangeDb = -5.5f, dynThresholdDb = -20f, colorIndex = 8),
            ProQBand(2, type = ProQFilterType.BELL, freqHz = 3850f, gainDb = -2.0f, q = 3.6f, dynEnabled = true, dynRangeDb = -6.0f, dynThresholdDb = -22f, colorIndex = 5),
            ProQBand(3, type = ProQFilterType.BELL, freqHz = 5400f, gainDb = -1.2f, q = 3.0f, dynEnabled = true, dynRangeDb = -4.5f, dynThresholdDb = -24f, colorIndex = 9)
        ),
        mode = ProQProcessingMode.SPECTRAL_DYNAMICS
    ),
    ProQPreset(
        "Sibilance Control",
        listOf(
            ProQBand(1, type = ProQFilterType.BELL, freqHz = 5900f, gainDb = -1.0f, q = 4.2f, dynEnabled = true, dynRangeDb = -7.5f, dynThresholdDb = -24f, dynAttackMs = 2f, dynReleaseMs = 65f, colorIndex = 8),
            ProQBand(2, type = ProQFilterType.BELL, freqHz = 7800f, gainDb = -1.2f, q = 3.8f, dynEnabled = true, dynRangeDb = -8.0f, dynThresholdDb = -25f, dynAttackMs = 2f, dynReleaseMs = 60f, colorIndex = 2),
            ProQBand(3, type = ProQFilterType.BELL, freqHz = 9800f, gainDb = -0.8f, q = 3.5f, dynEnabled = true, dynRangeDb = -5.0f, dynThresholdDb = -26f, dynAttackMs = 2f, dynReleaseMs = 70f, colorIndex = 10)
        ),
        mode = ProQProcessingMode.DYNAMIC_EQ
    )
)
