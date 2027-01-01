package com.example.audio

/**
 * Parameter state for Kobir CLA-2A Optical Leveler ⭐
 */
enum class Cla2aVuMode(val label: String) {
    INPUT("INPUT"),
    GR("GR"),
    OUTPUT("OUTPUT")
}

enum class Cla2aAnalogMode(val label: String) {
    HZ_50("50Hz"),
    HZ_60("60Hz"),
    OFF("OFF")
}

data class Cla2aState(
    val gain: Float = 40f,          // 0 to 100 (Output Make-up Gain)
    val peakReduction: Float = 30f, // 0 to 100 (Threshold / Opto Grab)
    val isLimitMode: Boolean = false, // false = Compress (~3:1), true = Limit (~10:1)
    val vuMode: Cla2aVuMode = Cla2aVuMode.GR,
    val analogMode: Cla2aAnalogMode = Cla2aAnalogMode.HZ_60,
    val hiFreq: Float = 0f,         // 0 (Flat) to 100 (High-frequency de-emphasis in sidechain)
    val dryWet: Float = 1.0f,
    val bypass: Boolean = false
)
