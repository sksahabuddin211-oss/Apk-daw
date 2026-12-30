package com.example.audio

import androidx.annotation.DrawableRes
import com.example.R

data class VocalPreset(
    val id: String,
    val name: String,
    val category: String,
    val micModel: String,
    val description: String,
    @DrawableRes val imageRes: Int,
    val dsp: DspChainParams
)

object VocalPresets {
    val all: List<VocalPreset> = listOf(
        VocalPreset(
            id = "natural_vocal",
            name = "Natural Vocal",
            category = "TRANSPARENT",
            micModel = "Large Condenser",
            description = "Clean, uncolored acoustic capture with subtle rumble cut and gentle dynamics.",
            imageRes = R.drawable.img_mic_natural,
            dsp = DspChainParams(
                presetId = "natural_vocal",
                hpfEnabled = true, hpfCutoffHz = 70f,
                eqEnabled = true, lowShelfGainDb = 0f, lowMidGainDb = -0.8f, presenceGainDb = 1.0f, highShelfGainDb = 0.8f,
                noiseReductionEnabled = true, noiseReductionAmount = 0.18f,
                deEsserEnabled = true, deEsserAmount = 0.25f, deEsserThresholdDb = -22f,
                compressorEnabled = true, compThresholdDb = -18f, compRatio = 2.0f, compAttackMs = 18f, compReleaseMs = 140f, compMakeupDb = 1.5f,
                saturationEnabled = false,
                exciterEnabled = false,
                reverbEnabled = true, reverbRoomSize = 0.25f, reverbDamping = 0.65f, reverbMix = 0.06f,
                delayEnabled = false,
                limiterEnabled = true, limiterCeilingDb = -0.8f,
                normalizeEnabled = true, normalizeTargetDb = -1.2f
            )
        ),
        VocalPreset(
            id = "warm_vocal",
            name = "Warm Vocal",
            category = "ANALOG TUBE",
            micModel = "Tube Condenser",
            description = "Rich chest resonance, velvet low-end shelf, and smooth vacuum-tube saturation.",
            imageRes = R.drawable.img_mic_warm,
            dsp = DspChainParams(
                presetId = "warm_vocal",
                hpfEnabled = true, hpfCutoffHz = 65f,
                eqEnabled = true, lowShelfFreqHz = 140f, lowShelfGainDb = 3.2f, lowMidFreqHz = 280f, lowMidGainDb = 1.6f, presenceFreqHz = 3000f, presenceGainDb = -0.6f, highShelfFreqHz = 8500f, highShelfGainDb = -1.2f,
                noiseReductionEnabled = true, noiseReductionAmount = 0.22f,
                deEsserEnabled = true, deEsserAmount = 0.35f, deEsserThresholdDb = -23f,
                compressorEnabled = true, compThresholdDb = -20f, compRatio = 2.8f, compAttackMs = 16f, compReleaseMs = 160f, compMakeupDb = 2.5f,
                saturationEnabled = true, saturationDrive = 0.42f, saturationMix = 0.36f,
                exciterEnabled = false,
                reverbEnabled = true, reverbRoomSize = 0.40f, reverbDamping = 0.72f, reverbMix = 0.12f,
                delayEnabled = false,
                limiterEnabled = true, limiterCeilingDb = -0.6f,
                normalizeEnabled = true, normalizeTargetDb = -1.0f
            )
        ),
        VocalPreset(
            id = "studio_vocal",
            name = "Studio Vocal",
            category = "PRO MIX",
            micModel = "Flagship Condenser",
            description = "Radio-ready vocal chain with sculpted presence, optical glue, and silky room plate.",
            imageRes = R.drawable.img_mic_studio,
            dsp = DspChainParams(
                presetId = "studio_vocal",
                hpfEnabled = true, hpfCutoffHz = 90f,
                eqEnabled = true, lowShelfFreqHz = 120f, lowShelfGainDb = 1.2f, lowMidFreqHz = 360f, lowMidGainDb = -2.2f, presenceFreqHz = 3500f, presenceGainDb = 2.8f, highShelfFreqHz = 10000f, highShelfGainDb = 2.5f,
                noiseReductionEnabled = true, noiseReductionAmount = 0.28f,
                deEsserEnabled = true, deEsserFreqHz = 6800f, deEsserAmount = 0.50f, deEsserThresholdDb = -25f,
                compressorEnabled = true, compThresholdDb = -21f, compRatio = 3.8f, compAttackMs = 8f, compReleaseMs = 105f, compMakeupDb = 3.5f,
                saturationEnabled = true, saturationDrive = 0.24f, saturationMix = 0.22f,
                exciterEnabled = true, exciterAmount = 0.22f, exciterFreqHz = 5000f,
                reverbEnabled = true, reverbRoomSize = 0.48f, reverbDamping = 0.48f, reverbMix = 0.15f,
                delayEnabled = true, delayTimeMs = 210f, delayFeedback = 0.18f, delayMix = 0.08f,
                limiterEnabled = true, limiterCeilingDb = -0.4f,
                normalizeEnabled = true, normalizeTargetDb = -0.8f
            )
        ),
        VocalPreset(
            id = "radio_voice",
            name = "Radio Voice",
            category = "BROADCAST",
            micModel = "Dynamic Broadcast",
            description = "Punchy FM announcer tone with tight multiband-like density and commanding lows.",
            imageRes = R.drawable.img_mic_radio,
            dsp = DspChainParams(
                presetId = "radio_voice",
                hpfEnabled = true, hpfCutoffHz = 60f,
                eqEnabled = true, lowShelfFreqHz = 115f, lowShelfGainDb = 4.5f, lowMidFreqHz = 420f, lowMidGainDb = -2.8f, presenceFreqHz = 2800f, presenceGainDb = 3.4f, highShelfFreqHz = 7500f, highShelfGainDb = 1.8f,
                noiseReductionEnabled = true, noiseReductionAmount = 0.40f,
                deEsserEnabled = true, deEsserFreqHz = 6200f, deEsserAmount = 0.55f, deEsserThresholdDb = -24f,
                compressorEnabled = true, compThresholdDb = -24f, compRatio = 5.5f, compAttackMs = 4f, compReleaseMs = 85f, compMakeupDb = 5.0f,
                saturationEnabled = true, saturationDrive = 0.35f, saturationMix = 0.30f,
                exciterEnabled = true, exciterAmount = 0.18f, exciterFreqHz = 4000f,
                reverbEnabled = false,
                delayEnabled = false,
                limiterEnabled = true, limiterCeilingDb = -0.3f,
                normalizeEnabled = true, normalizeTargetDb = -0.5f
            )
        ),
        VocalPreset(
            id = "deep_voice",
            name = "Deep Voice",
            category = "LOW END",
            micModel = "Anodized Ribbon",
            description = "Authoritative sub-bass weight, dark ribbon warmth, and controlled upper mids.",
            imageRes = R.drawable.img_mic_deep,
            dsp = DspChainParams(
                presetId = "deep_voice",
                hpfEnabled = true, hpfCutoffHz = 48f,
                eqEnabled = true, lowShelfFreqHz = 130f, lowShelfGainDb = 6.0f, lowMidFreqHz = 250f, lowMidGainDb = 2.4f, presenceFreqHz = 3400f, presenceGainDb = -1.5f, highShelfFreqHz = 9000f, highShelfGainDb = -2.5f,
                noiseReductionEnabled = true, noiseReductionAmount = 0.30f,
                deEsserEnabled = true, deEsserAmount = 0.30f,
                compressorEnabled = true, compThresholdDb = -20f, compRatio = 3.5f, compAttackMs = 10f, compReleaseMs = 130f, compMakeupDb = 3.2f,
                saturationEnabled = true, saturationDrive = 0.48f, saturationMix = 0.38f,
                exciterEnabled = false,
                reverbEnabled = true, reverbRoomSize = 0.38f, reverbDamping = 0.78f, reverbMix = 0.10f,
                delayEnabled = false,
                limiterEnabled = true, limiterCeilingDb = -0.5f,
                normalizeEnabled = true, normalizeTargetDb = -0.9f
            )
        ),
        VocalPreset(
            id = "clear_vocal",
            name = "Clear Vocal",
            category = "DEFINITION",
            micModel = "Pencil Condenser",
            description = "Articulate speech intelligibility cutting low-mid mud with crisp spectral cleanup.",
            imageRes = R.drawable.img_mic_clear,
            dsp = DspChainParams(
                presetId = "clear_vocal",
                hpfEnabled = true, hpfCutoffHz = 110f,
                eqEnabled = true, lowShelfFreqHz = 120f, lowShelfGainDb = -1.5f, lowMidFreqHz = 350f, lowMidGainDb = -3.8f, presenceFreqHz = 3800f, presenceGainDb = 3.5f, highShelfFreqHz = 9500f, highShelfGainDb = 2.2f,
                noiseReductionEnabled = true, noiseReductionAmount = 0.45f,
                deEsserEnabled = true, deEsserFreqHz = 7000f, deEsserAmount = 0.48f, deEsserThresholdDb = -24f,
                compressorEnabled = true, compThresholdDb = -19f, compRatio = 3.0f, compAttackMs = 9f, compReleaseMs = 100f, compMakeupDb = 2.8f,
                saturationEnabled = false,
                exciterEnabled = true, exciterAmount = 0.28f, exciterFreqHz = 4500f,
                reverbEnabled = false,
                delayEnabled = false,
                limiterEnabled = true, limiterCeilingDb = -0.6f,
                normalizeEnabled = true, normalizeTargetDb = -1.0f
            )
        ),
        VocalPreset(
            id = "bright_vocal",
            name = "Bright Vocal",
            category = "POP AIR",
            micModel = "Dual Capsule Silver",
            description = "Shimmering top-end air and sparkling pop presence with silky sibilance control.",
            imageRes = R.drawable.img_mic_bright,
            dsp = DspChainParams(
                presetId = "bright_vocal",
                hpfEnabled = true, hpfCutoffHz = 105f,
                eqEnabled = true, lowShelfFreqHz = 120f, lowShelfGainDb = -1.2f, lowMidFreqHz = 400f, lowMidGainDb = -2.4f, presenceFreqHz = 4200f, presenceGainDb = 3.2f, highShelfFreqHz = 8000f, highShelfGainDb = 5.0f,
                noiseReductionEnabled = true, noiseReductionAmount = 0.25f,
                deEsserEnabled = true, deEsserFreqHz = 6600f, deEsserAmount = 0.62f, deEsserThresholdDb = -26f,
                compressorEnabled = true, compThresholdDb = -20f, compRatio = 3.2f, compAttackMs = 10f, compReleaseMs = 95f, compMakeupDb = 3.0f,
                saturationEnabled = false,
                exciterEnabled = true, exciterAmount = 0.42f, exciterFreqHz = 4800f,
                reverbEnabled = true, reverbRoomSize = 0.46f, reverbDamping = 0.35f, reverbMix = 0.16f,
                delayEnabled = true, delayTimeMs = 190f, delayFeedback = 0.20f, delayMix = 0.09f,
                limiterEnabled = true, limiterCeilingDb = -0.5f,
                normalizeEnabled = true, normalizeTargetDb = -0.8f
            )
        ),
        VocalPreset(
            id = "soft_romantic",
            name = "Soft Romantic",
            category = "INTIMATE",
            micModel = "Rose Champagne Mic",
            description = "Breath-forward intimacy bathed in warm dreamy hall reverb and delicate echo tail.",
            imageRes = R.drawable.img_mic_romantic,
            dsp = DspChainParams(
                presetId = "soft_romantic",
                hpfEnabled = true, hpfCutoffHz = 78f,
                eqEnabled = true, lowShelfFreqHz = 135f, lowShelfGainDb = 2.0f, lowMidFreqHz = 340f, lowMidGainDb = -1.2f, presenceFreqHz = 3200f, presenceGainDb = 1.2f, highShelfFreqHz = 10000f, highShelfGainDb = 2.0f,
                noiseReductionEnabled = true, noiseReductionAmount = 0.30f,
                deEsserEnabled = true, deEsserAmount = 0.45f, deEsserThresholdDb = -25f,
                compressorEnabled = true, compThresholdDb = -22f, compRatio = 2.4f, compAttackMs = 20f, compReleaseMs = 180f, compMakeupDb = 2.8f,
                saturationEnabled = true, saturationDrive = 0.20f, saturationMix = 0.22f,
                exciterEnabled = true, exciterAmount = 0.16f, exciterFreqHz = 5500f,
                reverbEnabled = true, reverbRoomSize = 0.72f, reverbDamping = 0.52f, reverbMix = 0.28f,
                delayEnabled = true, delayTimeMs = 310f, delayFeedback = 0.28f, delayMix = 0.14f,
                limiterEnabled = true, limiterCeilingDb = -0.8f,
                normalizeEnabled = true, normalizeTargetDb = -1.5f
            )
        ),
        VocalPreset(
            id = "podcast_voice",
            name = "Podcast Voice",
            category = "SPOKEN WORD",
            micModel = "Broadcast Dynamic",
            description = "Even, fatigue-free conversational tone with strong room noise suppression.",
            imageRes = R.drawable.img_mic_podcast,
            dsp = DspChainParams(
                presetId = "podcast_voice",
                hpfEnabled = true, hpfCutoffHz = 85f,
                eqEnabled = true, lowShelfFreqHz = 120f, lowShelfGainDb = 2.2f, lowMidFreqHz = 380f, lowMidGainDb = -2.6f, presenceFreqHz = 3000f, presenceGainDb = 2.4f, highShelfFreqHz = 8500f, highShelfGainDb = 1.2f,
                noiseReductionEnabled = true, noiseReductionAmount = 0.50f,
                deEsserEnabled = true, deEsserFreqHz = 6400f, deEsserAmount = 0.50f, deEsserThresholdDb = -24f,
                compressorEnabled = true, compThresholdDb = -22f, compRatio = 4.0f, compAttackMs = 6f, compReleaseMs = 110f, compMakeupDb = 4.0f,
                saturationEnabled = true, saturationDrive = 0.16f, saturationMix = 0.18f,
                exciterEnabled = false,
                reverbEnabled = false,
                delayEnabled = false,
                limiterEnabled = true, limiterCeilingDb = -0.6f,
                normalizeEnabled = true, normalizeTargetDb = -1.0f
            )
        ),
        VocalPreset(
            id = "cinematic_vocal",
            name = "Cinematic Vocal",
            category = "EPIC STAGE",
            micModel = "Scoring Condenser",
            description = "Widescreen film trailer depth with cavernous hall reflections and dramatic slap echo.",
            imageRes = R.drawable.img_mic_cinematic,
            dsp = DspChainParams(
                presetId = "cinematic_vocal",
                hpfEnabled = true, hpfCutoffHz = 55f,
                eqEnabled = true, lowShelfFreqHz = 110f, lowShelfGainDb = 4.0f, lowMidFreqHz = 320f, lowMidGainDb = -1.8f, presenceFreqHz = 3100f, presenceGainDb = 2.8f, highShelfFreqHz = 9000f, highShelfGainDb = 2.6f,
                noiseReductionEnabled = true, noiseReductionAmount = 0.32f,
                deEsserEnabled = true, deEsserAmount = 0.42f,
                compressorEnabled = true, compThresholdDb = -23f, compRatio = 4.2f, compAttackMs = 7f, compReleaseMs = 140f, compMakeupDb = 4.2f,
                saturationEnabled = true, saturationDrive = 0.36f, saturationMix = 0.28f,
                exciterEnabled = true, exciterAmount = 0.25f, exciterFreqHz = 4600f,
                reverbEnabled = true, reverbRoomSize = 0.88f, reverbDamping = 0.38f, reverbMix = 0.34f,
                delayEnabled = true, delayTimeMs = 380f, delayFeedback = 0.34f, delayMix = 0.16f,
                limiterEnabled = true, limiterCeilingDb = -0.4f,
                normalizeEnabled = true, normalizeTargetDb = -0.8f
            )
        ),
        VocalPreset(
            id = "vintage_vocal",
            name = "Vintage Vocal",
            category = "RETRO 50S",
            micModel = "Classic Ribbed Chrome",
            description = "Band-limited golden-era midrange character, warm tape grit, and short slapback echo.",
            imageRes = R.drawable.img_mic_vintage,
            dsp = DspChainParams(
                presetId = "vintage_vocal",
                hpfEnabled = true, hpfCutoffHz = 185f,
                eqEnabled = true, lowShelfFreqHz = 220f, lowShelfGainDb = -4.0f, lowMidFreqHz = 950f, lowMidGainDb = 3.8f, presenceFreqHz = 2400f, presenceGainDb = 3.0f, highShelfFreqHz = 5200f, highShelfGainDb = -5.5f,
                noiseReductionEnabled = false,
                deEsserEnabled = false,
                compressorEnabled = true, compThresholdDb = -22f, compRatio = 4.8f, compAttackMs = 5f, compReleaseMs = 95f, compMakeupDb = 4.0f,
                saturationEnabled = true, saturationDrive = 0.72f, saturationMix = 0.58f,
                exciterEnabled = false,
                reverbEnabled = true, reverbRoomSize = 0.42f, reverbDamping = 0.80f, reverbMix = 0.14f,
                delayEnabled = true, delayTimeMs = 135f, delayFeedback = 0.22f, delayMix = 0.18f,
                limiterEnabled = true, limiterCeilingDb = -0.7f,
                normalizeEnabled = true, normalizeTargetDb = -1.2f
            )
        ),
        VocalPreset(
            id = "professional_narration",
            name = "Professional Narration",
            category = "VOICEOVER",
            micModel = "Isolation Shotgun",
            description = "Ultra-clean documentary & audiobook chain with crystal articulation and zero clutter.",
            imageRes = R.drawable.img_mic_narration,
            dsp = DspChainParams(
                presetId = "professional_narration",
                hpfEnabled = true, hpfCutoffHz = 95f,
                eqEnabled = true, lowShelfFreqHz = 130f, lowShelfGainDb = 1.6f, lowMidFreqHz = 360f, lowMidGainDb = -2.8f, presenceFreqHz = 3300f, presenceGainDb = 2.6f, highShelfFreqHz = 9500f, highShelfGainDb = 1.8f,
                noiseReductionEnabled = true, noiseReductionAmount = 0.52f,
                deEsserEnabled = true, deEsserFreqHz = 6800f, deEsserAmount = 0.58f, deEsserThresholdDb = -25f,
                compressorEnabled = true, compThresholdDb = -20f, compRatio = 3.2f, compAttackMs = 12f, compReleaseMs = 125f, compMakeupDb = 3.0f,
                saturationEnabled = false,
                exciterEnabled = true, exciterAmount = 0.14f, exciterFreqHz = 5200f,
                reverbEnabled = false,
                delayEnabled = false,
                limiterEnabled = true, limiterCeilingDb = -0.6f,
                normalizeEnabled = true, normalizeTargetDb = -1.0f
            )
        )
    )

    fun findById(id: String?): VocalPreset? = all.firstOrNull { it.id == id }
}
