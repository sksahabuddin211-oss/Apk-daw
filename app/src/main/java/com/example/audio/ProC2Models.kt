package com.example.audio

/**
 * Parameter state for Kobir Pro-C 2 Modern Pro Compressor ⭐
 */
enum class ProC2DisplayMode(val label: String) {
    METER("Meter"),
    GRAPH("Graph")
}

enum class ProC2Distortion(val label: String) {
    OFF("Off"),
    SOFT("Soft"),
    HARD("Hard"),
    CLIP("Clip")
}

data class ProC2State(
    val presetName: String = "Vocal Tight",
    val threshold: Float = -20f,       // -50 dB to 0 dB
    val ratio: Float = 4.0f,           // 1.0 to 20.0
    val makeUp: Float = 0f,            // -20 dB to +40 dB
    val autoGain: Boolean = false,
    val limiterOn: Boolean = true,
    val limiterThreshold: Float = -2.0f, // -10 dB to 0 dB
    val distortion: ProC2Distortion = ProC2Distortion.OFF,
    val displayMode: ProC2DisplayMode = ProC2DisplayMode.METER,
    val dryWet: Float = 1.0f,
    val bypass: Boolean = false
)

val BuiltInProC2Presets = listOf(
    ProC2State(presetName = "Vocal Tight", threshold = -20f, ratio = 4.0f, makeUp = 2f, autoGain = false, limiterOn = true, limiterThreshold = -1.5f, distortion = ProC2Distortion.OFF),
    ProC2State(presetName = "Modern Rap Punch", threshold = -24f, ratio = 6.0f, makeUp = 4f, autoGain = false, limiterOn = true, limiterThreshold = -1.0f, distortion = ProC2Distortion.SOFT),
    ProC2State(presetName = "Broadcast Level", threshold = -26f, ratio = 5.0f, makeUp = 0f, autoGain = true, limiterOn = true, limiterThreshold = -1.0f, distortion = ProC2Distortion.OFF),
    ProC2State(presetName = "Parallel Smash", threshold = -34f, ratio = 12.0f, makeUp = 6f, autoGain = false, limiterOn = true, limiterThreshold = -2.0f, distortion = ProC2Distortion.HARD, dryWet = 0.45f),
    ProC2State(presetName = "Master Bus Glue", threshold = -14f, ratio = 2.0f, makeUp = 1f, autoGain = false, limiterOn = true, limiterThreshold = -0.5f, distortion = ProC2Distortion.OFF)
)
