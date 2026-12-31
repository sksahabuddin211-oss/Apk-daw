package com.example.audio

const val MAX_FX_SLOTS = 10

enum class DawToolMode(val label: String) {
    MOVE("Move"),
    TRIM("Trim"),
    SPLIT("Split"),
    AUTO("Auto")
}

enum class DawBottomPanel {
    NONE,
    MIXER,
    EDIT,
    FX
}

/**
 * Full-screen studio overlays inside the landscape DAW Editor.
 */
enum class DawScreenOverlay {
    TIMELINE,
    MIXER,
    PLUGINS,
    MASTERING
}

/**
 * Real-time ultra-low-latency audio engine profiles (48 kHz processing block sizes).
 */
enum class DawLatencyMode(val label: String, val blockFrames: Int, val approxMs: Float) {
    ZERO_LIVE("64 ZERO", 64, 1.3f),
    ULTRA_LOW("128 LOW", 128, 2.7f),
    BALANCED("256 PRO", 256, 5.3f),
    SAFE("512 SAFE", 512, 10.7f)
}

enum class KobirReverbMode(val label: String, val sizeScale: Float, val dampOffset: Float, val highShelfDb: Float) {
    HALL("Hall", 1.00f, 0.00f, -1.5f),
    PLATE("Plate", 0.78f, -0.14f, 1.5f),
    CHAMBER("Chamber", 0.62f, 0.08f, -0.5f),
    VOCAL_AIR("Vocal Air", 0.85f, -0.18f, 3.0f),
    SPRING("Spring", 0.50f, 0.16f, -3.5f)
}

enum class PluginBundle(val label: String) {
    CLASSIC("Kobir Pro"),
    KS_BANDIL("KS Pro")
}

enum class PluginCategory(val label: String) {
    ALL("All effects"),
    LAST_USED("Last used"),
    DYNAMICS("Dynamics"),
    EQ_TONE("EQ & Tone"),
    VOCAL("Vocal FX"),
    SATURATION("Saturation"),
    SPACE("Space & Width")
}

/**
 * Curated PC-grade Vocal & Mastering Processing Suite (26 high-precision real-time plugins).
 */
enum class DawPluginType(
    val displayName: String,
    val shortCode: String,
    val category: String,
    val group: PluginCategory,
    val bundle: PluginBundle = PluginBundle.CLASSIC
) {
    // Dynamics
    GATE("Kobir Noise Gate", "Gate", "Vocal Gate", PluginCategory.DYNAMICS),
    COMPRESSOR("Kobir Pro Comp", "LA-2A", "Optical Comp", PluginCategory.DYNAMICS),
    KS_FET76("FET-76 Vocal Comp", "FET76", "Fast FET Comp", PluginCategory.DYNAMICS, PluginBundle.KS_BANDIL),
    KS_MULTIBAND("3-Band Multiband", "MB-3", "Low/Mid/Hi Comp", PluginCategory.DYNAMICS, PluginBundle.KS_BANDIL),
    KS_TRANSIENT("Transient Shaper", "Trans", "Attack & Sustain", PluginCategory.DYNAMICS, PluginBundle.KS_BANDIL),
    KS_VOCAL_RIDER("Vocal Rider", "Rider", "Auto Leveler", PluginCategory.DYNAMICS, PluginBundle.KS_BANDIL),
    LIMITER("True-Peak Limiter", "Limit", "Brickwall Lim", PluginCategory.DYNAMICS),

    // EQ & Tone
    KOBIR_PRO_Q("Kobir Pro-Q", "Pro-Q", "24-Band Dyn/Lin EQ", PluginCategory.EQ_TONE),
    EQ_4("Kobir Pro EQ", "EQ", "4-Band Param", PluginCategory.EQ_TONE),
    KS_DYN_EQ("Dynamic EQ", "DynEQ", "Adaptive Dip", PluginCategory.EQ_TONE, PluginBundle.KS_BANDIL),
    KS_SOOTHE_EQ("Soothe Harshness", "Soothe", "Resonance Tamer", PluginCategory.EQ_TONE, PluginBundle.KS_BANDIL),

    // Vocal FX & Cleanup
    AUTOTUNE("Kobir Auto-Pitch", "Pitch", "Auto-Tune", PluginCategory.VOCAL),
    DE_ESSER("Kobir De-Esser", "DeEss", "Sibilance Ctrl", PluginCategory.VOCAL),
    EXCITER("Kobir Vocal Air", "Air", "Presence Sheen", PluginCategory.VOCAL),
    KS_DOUBLER("Vocal Doubler", "Doubl", "Chorus Thickener", PluginCategory.VOCAL, PluginBundle.KS_BANDIL),
    KS_VOX_STRIP("Vox Channel Strip", "Strip", "All-in-One Vocal", PluginCategory.VOCAL, PluginBundle.KS_BANDIL),
    KS_DEREVERB("De-Reverb Room", "DeRvb", "Tail Suppressor", PluginCategory.VOCAL, PluginBundle.KS_BANDIL),
    KS_DEHUM("De-Hum 50/60 Hz", "DeHum", "Mains Notch", PluginCategory.VOCAL, PluginBundle.KS_BANDIL),
    KS_DECLICK("De-Click & Pop", "DeClk", "Plosive Guard", PluginCategory.VOCAL, PluginBundle.KS_BANDIL),
    KS_BREATH("Breath Control", "Brth", "Breath Tamer", PluginCategory.VOCAL, PluginBundle.KS_BANDIL),
    KS_FORMANT("Formant & Harmony", "Frmnt", "Timbre & Voice", PluginCategory.VOCAL, PluginBundle.KS_BANDIL),

    // Saturation
    KS_TAPE_SAT("Tape Warmth", "Tape", "Analog 15/30 IPS", PluginCategory.SATURATION, PluginBundle.KS_BANDIL),
    KS_SOFT_CLIP("Soft Clipper", "Clip", "Diode Saturator", PluginCategory.SATURATION, PluginBundle.KS_BANDIL),

    // Space & Width
    REVERB("Kobir Reverb", "Revrb", "Stereo Space", PluginCategory.SPACE),
    KS_SHIMMER("Shimmer Reverb", "Shimr", "FDN Octave Tail", PluginCategory.SPACE, PluginBundle.KS_BANDIL),
    DELAY("Kobir Echo Delay", "Delay", "Ping-Pong Echo", PluginCategory.SPACE),
    KS_STEREO_WIDE("Vocal Widener", "Wide", "M/S + Haas", PluginCategory.SPACE, PluginBundle.KS_BANDIL)
}

/**
 * One-tap studio-calibrated vocal processing chains for the 10-slot FX rack.
 */
enum class VocalChainPreset(val label: String) {
    CLEAN_POP("POP"),
    RAP_PUNCH("RAP"),
    SHIMMER_AIR("AIR"),
    LOFI_WARM("WARM"),
    PODCAST("CAST"),
    CLEANUP("CLEAN")
}

/**
 * Single serial insert plugin slot on a track's 10-slot Audio Evolution-style FX Chain.
 * slotIndex (0..9) allows sparse placement & direct slot switching just like a hardware console.
 */
data class DawFxPlugin(
    val id: Int,
    val type: DawPluginType,
    val enabled: Boolean = true,
    val slotIndex: Int = -1,
    // Kobir Pro EQ (4-Band Parametric)
    val hpfHz: Float = 75f,
    val lowFreqHz: Float = 160f,
    val lowDb: Float = 0f,
    val midFreqHz: Float = 1400f,
    val midQ: Float = 1.0f,
    val midDb: Float = 0f,
    val highFreqHz: Float = 6500f,
    val highDb: Float = 0f,
    // Noise Gate (with studio hysteresis & hold)
    val gateThresholdDb: Float = -42f,
    val gateReleaseMs: Float = 140f,
    // Kobir Pro Comp (LA-2A Optical Leveling Amplifier)
    val compThresholdDb: Float = -18f,
    val compRatio: Float = 3.5f,
    val compMakeupDb: Float = 2f,
    val la2aPeakReduction: Float = 42f,
    val la2aGain: Float = 54f,
    val la2aLimitMode: Boolean = false,
    val compVuShowOutput: Boolean = false,
    // Kobir De-Esser (Split-Band Dynamic Sibilance Tamer)
    val deEsserFreqHz: Float = 6200f,
    val deEsserThresholdDb: Float = -24f,
    val deEsserRangeDb: Float = 10f,
    val deEsserListen: Boolean = false,
    // Kobir Vocal Air (Harmonic Presence & Air Enhancer)
    val airMidGain: Float = 0.28f,
    val airHighGain: Float = 0.44f,
    val airShimmer: Float = 0.25f,
    // Kobir Auto-Pitch (Low-Latency Real-Time Vocal Pitch Correction)
    val pitchKey: Int = 0,
    val pitchScale: AutoTuneScale = AutoTuneScale.MINOR,
    val pitchRetuneMs: Float = 18f,
    val pitchHumanize: Float = 0.25f,
    // Kobir Reverb (Algorithmic Stereo Reverb)
    val reverbMode: KobirReverbMode = KobirReverbMode.VOCAL_AIR,
    val reverbDecay: Float = 0.62f,
    val reverbPreDelayMs: Float = 22f,
    val reverbDamping: Float = 0.36f,
    // Drive / Saturation
    val driveAmount: Float = 0.35f,
    // Legacy mod fields retained for compatibility
    val modRateHz: Float = 1.2f,
    val modDepth: Float = 0.45f,
    // Echo Delay
    val delayTimeMs: Float = 280f,
    val delayFeedback: Float = 0.35f,
    val delayTempoSync: Boolean = false,
    // Peak Limiter
    val limiterCeilingDb: Float = -0.8f,
    // Shared Wet/Dry Mix for time/color effects
    val mix: Float = 0.35f,
    // KS Pro Parameters (FET-76, Soothe, Dyn-EQ, Tape Warmth, Stereo Widener)
    val ksParamA: Float = 0.45f,
    val ksParamB: Float = 0.40f,
    val ksParamC: Float = 0.50f,
    val ksParamD: Float = 0.35f,
    val ksMode: Int = 0,
    val ksFlag: Boolean = false
)

/**
 * Legacy helper data preserved for backwards compatibility with older callers/tests.
 */
data class DawTrackFx(
    val eqEnabled: Boolean = false,
    val lowDb: Float = 0f,
    val midDb: Float = 0f,
    val highDb: Float = 0f,
    val reverbSend: Float = 0f
)

/**
 * Master Bus FX & customizable shared Aux Reverb & Aux Delay Return buses.
 */
data class DawMasterFx(
    val masterBypass: Boolean = false,
    val eqEnabled: Boolean = false,
    val hpfHz: Float = 28f,
    val lowDb: Float = 0f,
    val midDb: Float = 0f,
    val highDb: Float = 0f,
    val airDb: Float = 0f,
    val compEnabled: Boolean = false,
    val compThresholdDb: Float = -12f,
    val compRatio: Float = 2.5f,
    val compMakeupDb: Float = 0f,
    val sootheEnabled: Boolean = false,
    val sootheDepth: Float = 0.35f,
    val tapeEnabled: Boolean = false,
    val tapeDrive: Float = 0.25f,
    val stereoWidth: Float = 1.0f,
    val limiterDriveDb: Float = 0f,
    val limiterCeilingDb: Float = -1.0f,
    val targetLufs: Float = -14.0f,
    val masterPresetName: String = "Custom",
    // Customizable Aux Reverb Return Bus
    val reverbReturnGain: Float = 0.45f,
    val reverbMode: KobirReverbMode = KobirReverbMode.VOCAL_AIR,
    val reverbRoomSize: Float = 0.72f,
    val reverbPreDelayMs: Float = 20f,
    val reverbDamping: Float = 0.42f,
    val reverbLowCutHz: Float = 180f,
    val reverbWidth: Float = 1.0f,
    // Customizable Aux Stereo Ping-Pong Delay Return Bus
    val delayReturnGain: Float = 0.35f,
    val delayTimeMs: Float = 320f,
    val delayFeedback: Float = 0.42f,
    val delayTempoSync: Boolean = true,
    val delayPingPong: Boolean = true,
    val delayLowCutHz: Float = 220f,
    val delayHighCutHz: Float = 4800f
) {
    // Keep clean boolean property convenience for older callers via helper extension below if needed
}

/**
 * Non-destructive clip placed on a multitrack DAW timeline.
 */
data class DawClip(
    val id: Int,
    val name: String,
    val wav: WavData,
    val peaks: List<Float>,
    val startMs: Long = 0L,
    val trimInMs: Long = 0L,
    val trimOutMs: Long = wav.durationMs,
    val gainDb: Float = 0f,
    val fadeInMs: Float = 0f,
    val fadeOutMs: Float = 0f,
    val muted: Boolean = false,
    val colorIndex: Int = 0
) {
    val activeDurationMs: Long
        get() = (trimOutMs - trimInMs).coerceAtLeast(20L)

    val endMs: Long
        get() = startMs + activeDurationMs
}

data class DawTrack(
    val id: Int,
    val name: String,
    val colorIndex: Int = 0,
    val gainDb: Float = 0f,
    val pan: Float = 0f,
    val muted: Boolean = false,
    val solo: Boolean = false,
    val recordArmed: Boolean = false,
    val fx: DawTrackFx = DawTrackFx(),
    val fxPlugins: List<DawFxPlugin> = emptyList(),
    val reverbSend: Float = fx.reverbSend,
    val delaySend: Float = 0f,
    val automationPoints: List<AutomationPoint> = emptyList(),
    val clips: List<DawClip> = emptyList()
) {
    val activePluginCount: Int
        get() = fxPlugins.count { it.enabled } +
            (if (fx.eqEnabled && fxPlugins.none { it.type == DawPluginType.EQ_4 }) 1 else 0) +
            (if (reverbSend > 0.01f) 1 else 0) +
            (if (delaySend > 0.01f) 1 else 0)

    /**
     * Returns a fixed 10-element view of the track's insert FX chain for the AE-style wired grid.
     */
    fun fxSlotsArray(): List<DawFxPlugin?> {
        val slots = MutableList<DawFxPlugin?>(MAX_FX_SLOTS) { null }
        val unslotted = mutableListOf<DawFxPlugin>()
        for (p in fxPlugins) {
            if (p.slotIndex in 0 until MAX_FX_SLOTS && slots[p.slotIndex] == null) {
                slots[p.slotIndex] = p
            } else {
                unslotted.add(p)
            }
        }
        var cursor = 0
        for (p in unslotted) {
            while (cursor < MAX_FX_SLOTS && slots[cursor] != null) cursor++
            if (cursor < MAX_FX_SLOTS) slots[cursor] = p
        }
        return slots
    }
}

data class DawMeterSnapshot(
    val trackVuDb: Map<Int, Float> = emptyMap(),
    val trackPeakL: Map<Int, Float> = emptyMap(),
    val trackPeakR: Map<Int, Float> = emptyMap(),
    val trackGrDb: Map<Int, Float> = emptyMap(),
    val pluginGrDb: Map<Int, Float> = emptyMap(),
    val pluginOutDb: Map<Int, Float> = emptyMap(),
    val masterPeakL: Float = -60f,
    val masterPeakR: Float = -60f,
    val masterLufs: Float = -60f,
    val masterGrDb: Float = 0f,
    val masterPhaseCorr: Float = 1f,
    val masterMidDb: Float = -60f,
    val masterSideDb: Float = -60f,
    val masterSpectrumBins: List<Float> = emptyList(),
    val masterScopePoints: List<Float> = emptyList(),
    val isClipping: Boolean = false,
    val latencyMode: DawLatencyMode = DawLatencyMode.SAFE
)
