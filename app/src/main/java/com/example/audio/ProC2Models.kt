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
