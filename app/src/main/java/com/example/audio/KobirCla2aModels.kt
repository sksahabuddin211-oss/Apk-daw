package com.example.audio

/**
 * Parameter state for Kobir CLA-2A Optical Tube Leveler ⭐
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
    val presetName: String = "VO Warm Opto",
    val gain: Float = 40f,          // 0 to 100 (40 = 0 dB unity, 100 = +24 dB)
    val peakReduction: Float = 50f, // 0 to 100 (Threshold / Opto Grab; 50 = classic -3..-6 dB VO grab)
    val isLimitMode: Boolean = false, // false = Compress (~3.2:1 optical), true = Limit (~14:1 optical)
    val vuMode: Cla2aVuMode = Cla2aVuMode.GR,
    val analogMode: Cla2aAnalogMode = Cla2aAnalogMode.HZ_60,
    val hiFreq: Float = 0f,         // 0 ([FLAT]) to 100 (sidechain HF contour)
    val dryWet: Float = 1.0f,
    val bypass: Boolean = false
)

val BuiltInCla2aPresets = listOf(
    Cla2aState(presetName = "VO Warm Opto", gain = 40f, peakReduction = 50f, isLimitMode = false, analogMode = Cla2aAnalogMode.HZ_60, hiFreq = 0f),
    Cla2aState(presetName = "Broadcast Punch", gain = 46f, peakReduction = 62f, isLimitMode = true, analogMode = Cla2aAnalogMode.HZ_60, hiFreq = 22f),
    Cla2aState(presetName = "Podcast Smooth", gain = 42f, peakReduction = 44f, isLimitMode = false, analogMode = Cla2aAnalogMode.HZ_50, hiFreq = 15f),
    Cla2aState(presetName = "Audiobook Natural", gain = 40f, peakReduction = 36f, isLimitMode = false, analogMode = Cla2aAnalogMode.OFF, hiFreq = 0f),
    Cla2aState(presetName = "Heavy Level Glue", gain = 52f, peakReduction = 74f, isLimitMode = true, analogMode = Cla2aAnalogMode.HZ_60, hiFreq = 35f)
)
