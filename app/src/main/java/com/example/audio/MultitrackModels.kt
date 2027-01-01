package com.example.audio

const val MAX_FX_SLOTS = 10
const val MAX_CUSTOM_BUSES = 8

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

enum class PluginCategory(val label: String) {
    ALL("All plugins"),
    LAST_USED("Last used"),
    EQ_TONE("EQ & Tone"),
    DYNAMICS("Dynamics"),
    RESTORATION("AI Clean"),
    ENHANCER("Air & Tone"),
    SPACE("Reverb & Delay"),
    MASTERING("Mastering")
}

/**
 * Version 2 Flagship Studio Suite — Strictly 8 Ultra-Fast, Zero-Lag Real-Time Plugins
 * (Kobir Pro-Q retained + 7 brand-new reference-grade studio processors).
 */
enum class DawPluginType(
    val displayName: String,
    val shortCode: String,
    val category: String,
    val group: PluginCategory
) {
    KOBIR_PRO_Q("Kobir Pro-Q", "Pro-Q", "24-Band Dyn/Lin EQ", PluginCategory.EQ_TONE),
    KOBIR_PRO_DS("Kobir Pro-DS", "Pro-DS", "Intelligent De-Esser", PluginCategory.DYNAMICS),
    KOBIR_CLARITY_AI("Kobir Clarity AI", "Clarity", "Neural Voice Clean", PluginCategory.RESTORATION),
    KOBIR_TUBE_CL1B("Kobir Tube-CL1B", "CL 1B", "Optical Tube Comp", PluginCategory.DYNAMICS),
    KOBIR_FRESH_AIR("Kobir Fresh Air", "FreshAir", "Dynamic Air Enhancer", PluginCategory.ENHANCER),
    KOBIR_VINTAGE_VERB("Kobir VintageVerb", "V-Verb", "22-Algo FDN Reverb", PluginCategory.SPACE),
    KOBIR_H_DELAY("Kobir H-Delay", "H-Delay", "Hybrid Analog Delay", PluginCategory.SPACE),
    KOBIR_MASTER_LEVEL("Kobir MasterLevel", "MstrLvl", "LUFS True-Peak Lim", PluginCategory.MASTERING),
    // 20-Plugin Pro Rack Suite (Native C++17 DSP + Waves-inspired Hardware UIs)
    KOBIR_FET_76("Kobir FET-76", "FET-76", "FET Limiting Amp", PluginCategory.DYNAMICS),
    KOBIR_LA_2A("Kobir Opto-2A", "Opto-2A", "Optical Leveler", PluginCategory.DYNAMICS),
    KOBIR_API_2500("Kobir Punch-2500", "P-2500", "VCA Bus Comp", PluginCategory.DYNAMICS),
    KOBIR_SSL_BUS("Kobir Console Bus", "C-Bus", "G-Series Glue", PluginCategory.MASTERING),
    KOBIR_MULTIBAND_COMP("Kobir Pro-MB", "Pro-MB", "4-Band Dynamics", PluginCategory.DYNAMICS),
    KOBIR_TRANSIENT_SHAPER("Kobir Transient", "Trans", "Attack/Sustain", PluginCategory.DYNAMICS),
    KOBIR_NOISE_GATE("Kobir Gate-X", "Gate-X", "Vocal Gate/Exp", PluginCategory.RESTORATION),
    KOBIR_DYNAMIC_RESO("Kobir ResoClean", "ResoCln", "Resonance Tamer", PluginCategory.RESTORATION),
    KOBIR_PULTEC_EQ("Kobir Tube-EQP1", "EQP-1", "Passive Tube EQ", PluginCategory.EQ_TONE),
    KOBIR_NEVE_1073("Kobir Brit-73", "Brit-73", "Class-A Pre & EQ", PluginCategory.EQ_TONE),
    KOBIR_API_550("Kobir Q-550", "Q-550", "Proportional-Q EQ", PluginCategory.EQ_TONE),
    KOBIR_TILT_EQ("Kobir ToneTilt", "TiltEQ", "Musical Balance EQ", PluginCategory.EQ_TONE),
    KOBIR_VOCAL_DOUBLER("Kobir Doubler", "Doubler", "Stereo Vocal Wide", PluginCategory.SPACE),
    KOBIR_CHORUS_ENS("Kobir Chorus-X", "Chorus", "4-Voice BBD Ens", PluginCategory.SPACE),
    KOBIR_FLANGER_JET("Kobir Flanger", "Flanger", "Thru-Zero Jet", PluginCategory.SPACE),
    KOBIR_PHASER_74("Kobir Phaser-74", "Phaser", "6-Stage Analog", PluginCategory.SPACE),
    KOBIR_TAPE_SAT("Kobir Tape-J37", "TapeJ37", "Magnetic Tape Sat", PluginCategory.ENHANCER),
    KOBIR_EXCITER_AURAL("Kobir Exciter", "Exciter", "Harmonic Enhancer", PluginCategory.ENHANCER),
    KOBIR_STEREO_IMAGER("Kobir Imager-MS", "Imager", "M/S Stereo Field", PluginCategory.MASTERING),
    KOBIR_VOCAL_RIDER("Kobir VocalRider", "Rider", "Auto Level Ride", PluginCategory.DYNAMICS)
}

/**
 * One-tap studio-calibrated Version 2 vocal & mastering chains using the 8 flagship plugins.
 */
enum class VocalChainPreset(val label: String) {
    CLEAN_VOCAL("CLEAN"),
    STUDIO_LEAD("LEAD"),
    BROADCAST("RADIO"),
    AUDIO_STORY("STORY"),
    MASTER_BUS("MASTER")
}

/**
 * Single serial insert plugin slot on a track or custom bus 10-slot FX Chain.
 */
data class DawFxPlugin(
    val id: Int,
    val type: DawPluginType,
    val enabled: Boolean = true,
    val slotIndex: Int = -1,
    val mix: Float = 1.0f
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
 * Custom FX / Mix Bus channel that holds up to 10 flagship plugins.
 * Tracks can either Send (pre/post fader) to a Bus OR route their main output directly into it.
 */
data class DawBus(
    val id: Int,
    val name: String,
    val colorIndex: Int = 2,
    val gainDb: Float = 0f,
    val pan: Float = 0f,
    val muted: Boolean = false,
    val solo: Boolean = false,
    val fxPlugins: List<DawFxPlugin> = emptyList()
) {
    val activePluginCount: Int
        get() = fxPlugins.count { it.enabled }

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
    val delayHighCutHz: Float = 4800f,
    // Custom 10-slot Master Bus Flagship Plugin Chain (replaces fixed mastering modules)
    val masterPlugins: List<DawFxPlugin> = emptyList(),
    // One-tap phase-safe Mono compatibility check on Master Output
    val monoCheck: Boolean = false,
    // Smooth Blend Sidechain Compression (gentle soft-knee, max duck clamp, vocal-band detection)
    val smoothSidechainEnabled: Boolean = false,
    val smoothSidechainDepthDb: Float = 2.8f,
    val smoothSidechainBlend: Float = 0.72f,
    val smoothSidechainAttackMs: Float = 28f,
    val smoothSidechainReleaseMs: Float = 240f,
    val smoothSidechainSourceTrackId: Int? = null,
    // Reverb & Delay Automatic Ducking Tail (smoothly ducks during vocal, blooms in pauses)
    val reverbDuckEnabled: Boolean = true,
    val reverbDuckDepthDb: Float = 3.5f,
    val reverbDuckReleaseMs: Float = 260f,
    val delayDuckEnabled: Boolean = true,
    val delayDuckDepthDb: Float = 4.0f,
    val delayDuckReleaseMs: Float = 300f,
    // Vocal Blend Engine (shared across existing AUX REV & AUX DLY buses)
    val vocalBlendEnabled: Boolean = true,
    val vocalBlendAmount: Float = 0.65f,
    val vocalBlendPreset: VocalBlendPreset = VocalBlendPreset.SILKY_BALLAD,
    val vocalBlendDeEss: Boolean = true,
    val vocalBlend3dPocket: Boolean = true,
    val vocalBlendTempoPreDelay: Boolean = true,
    // Custom Reverb Aux Bus plugin chain (empty = built-in VintageVerb; non-empty = ANY user plugins!)
    val auxReverbPlugins: List<DawFxPlugin> = emptyList()
) {
    val activeMasterPluginCount: Int
        get() = masterPlugins.count { it.enabled }

    val activeAuxReverbPluginCount: Int
        get() = auxReverbPlugins.count { it.enabled }

    fun masterSlotsArray(): List<DawFxPlugin?> = buildSlotArray(masterPlugins)

    fun auxReverbSlotsArray(): List<DawFxPlugin?> = buildSlotArray(auxReverbPlugins)

    private fun buildSlotArray(plugins: List<DawFxPlugin>): List<DawFxPlugin?> {
        val slots = MutableList<DawFxPlugin?>(MAX_FX_SLOTS) { null }
        val unslotted = mutableListOf<DawFxPlugin>()
        for (p in plugins) {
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
    /** Flexible routing to custom user buses: busId -> send amount (0f..1f). */
    val busSends: Map<Int, Float> = emptyMap(),
    /** Bus IDs that receive pre-fader audio instead of post-fader audio. */
    val busPreFader: Set<Int> = emptySet(),
    /** Direct output routing destination: null = Master Stereo Out, otherwise target custom Bus ID. */
    val outputBusId: Int? = null,
    /** Marks this track (e.g. beat/music/pad) to receive gentle Smooth Blend Sidechain ducking. */
    val sidechainDuckTarget: Boolean = false,
    val automationPoints: List<AutomationPoint> = emptyList(),
    val clips: List<DawClip> = emptyList()
) {
    val activePluginCount: Int
        get() = fxPlugins.count { it.enabled } +
            (if (fx.eqEnabled) 1 else 0) +
            (if (reverbSend > 0.01f) 1 else 0) +
            (if (delaySend > 0.01f) 1 else 0) +
            busSends.values.count { it > 0.01f }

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
    val busPeakL: Map<Int, Float> = emptyMap(),
    val busPeakR: Map<Int, Float> = emptyMap(),
    val busGrDb: Map<Int, Float> = emptyMap(),
    val pluginGrDb: Map<Int, Float> = emptyMap(),
    val pluginOutDb: Map<Int, Float> = emptyMap(),
    val masterPeakL: Float = -60f,
    val masterPeakR: Float = -60f,
    val masterLufs: Float = -60f,
    val masterShortTermLufs: Float = -70f,
    val masterIntegratedLufs: Float = -70f,
    val masterLraLu: Float = 0f,
    val truePeakDbtp: Float = -70f,
    val truePeakHoldDbtp: Float = -70f,
    val masterGrDb: Float = 0f,
    val masterPhaseCorr: Float = 1f,
    val masterMidDb: Float = -60f,
    val masterSideDb: Float = -60f,
    val masterSpectrumBins: List<Float> = emptyList(),
    val masterScopePoints: List<Float> = emptyList(),
    val isClipping: Boolean = false,
    val latencyMode: DawLatencyMode = DawLatencyMode.SAFE,
    val sidechainGrDb: Float = 0f,
    val auxRevDuckDb: Float = 0f,
    val auxDlyDuckDb: Float = 0f,
    val countInBeat: Int = 0
)
