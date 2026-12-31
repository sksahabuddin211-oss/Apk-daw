package com.example.audio

// =============================================================================
// 1. KOBIR PRO-DS — Intelligent De-Esser Models & 11 Vocal Presets
// =============================================================================

enum class ProDsDetectMode(val label: String) { SINGLE_VOCAL("SINGLE VOCAL"), ALLROUND("ALLROUND") }
enum class ProDsBandMode(val label: String) { WIDE_BAND("WIDE BAND"), SPLIT_BAND("SPLIT BAND") }
enum class ProDsSidechainMode(val label: String) { INTERNAL("In"), EXTERNAL("Ext") }
enum class ProDsChannelMode(val label: String) { STEREO("ST"), MID("MID"), SIDE("SIDE") }

data class ProDsState(
    val presetName: String = "Default Setting",
    val thresholdDb: Float = -24f,
    val rangeDb: Float = 10f,
    val hpFreqHz: Float = 5500f,
    val lpFreqHz: Float = 14000f,
    val detectMode: ProDsDetectMode = ProDsDetectMode.SINGLE_VOCAL,
    val bandMode: ProDsBandMode = ProDsBandMode.SPLIT_BAND,
    val sidechainMode: ProDsSidechainMode = ProDsSidechainMode.INTERNAL,
    val channelMode: ProDsChannelMode = ProDsChannelMode.STEREO,
    val stereoLink: Float = 1.0f,
    val lookaheadMs: Float = 4.0f,
    val oversampling: Int = 2, // 1, 2, 4
    val inputGainDb: Float = 0f,
    val outputGainDb: Float = 0f,
    val audition: Boolean = false,
    val bypass: Boolean = false
)

val BuiltInProDsPresets: List<ProDsState> = listOf(
    ProDsState("Default Setting", -24f, 10f, 5500f, 14000f, ProDsDetectMode.SINGLE_VOCAL, ProDsBandMode.SPLIT_BAND),
    ProDsState("Gentle Vocal De-Esser", -22f, 6f, 6000f, 14500f, ProDsDetectMode.SINGLE_VOCAL, ProDsBandMode.SPLIT_BAND),
    ProDsState("Male Voice", -25f, 9f, 4500f, 12000f, ProDsDetectMode.SINGLE_VOCAL, ProDsBandMode.SPLIT_BAND),
    ProDsState("Female Voice", -23f, 10f, 6500f, 16000f, ProDsDetectMode.SINGLE_VOCAL, ProDsBandMode.SPLIT_BAND),
    ProDsState("Deep Voice", -26f, 8f, 3800f, 10500f, ProDsDetectMode.SINGLE_VOCAL, ProDsBandMode.WIDE_BAND),
    ProDsState("Bright Voice", -21f, 12f, 5800f, 17000f, ProDsDetectMode.SINGLE_VOCAL, ProDsBandMode.SPLIT_BAND),
    ProDsState("Radio Voice", -28f, 11f, 4800f, 13000f, ProDsDetectMode.ALLROUND, ProDsBandMode.WIDE_BAND),
    ProDsState("Podcast Voice", -24f, 9f, 5000f, 13500f, ProDsDetectMode.SINGLE_VOCAL, ProDsBandMode.SPLIT_BAND),
    ProDsState("Voiceover", -23f, 7.5f, 5400f, 14000f, ProDsDetectMode.SINGLE_VOCAL, ProDsBandMode.SPLIT_BAND),
    ProDsState("Aggressive Sibilance Control", -30f, 18f, 4200f, 16000f, ProDsDetectMode.SINGLE_VOCAL, ProDsBandMode.SPLIT_BAND, lookaheadMs = 8f, oversampling = 4),
    ProDsState("Natural Studio Vocal", -21f, 5.5f, 6200f, 15000f, ProDsDetectMode.SINGLE_VOCAL, ProDsBandMode.SPLIT_BAND, lookaheadMs = 5f),
    ProDsState("Heavy Sibilance Reduction", -32f, 22f, 4000f, 17500f, ProDsDetectMode.ALLROUND, ProDsBandMode.SPLIT_BAND, lookaheadMs = 10f, oversampling = 4)
)

// =============================================================================
// 2. KOBIR CLARITY AI — Neural Network Voice Cleaner Models & 10 Presets
// =============================================================================

enum class ClarityModelType(val label: String, val desc: String) {
    BROAD_VOICE("Broad Voice", "Primary & secondary voices"),
    DEEP_CLEAN("Deep Clean", "Strong solo-speaker isolation"),
    ECO_VOICE("ECO Voice", "Ultra-lightweight Android CPU")
}

enum class ClarityAnalysisMode(val label: String) { SINGLE("SINGLE"), DOUBLE("DOUBLE") }

data class ClarityAiState(
    val presetName: String = "Clean Studio Voice",
    val amount: Float = 0.52f, // 0..1
    val model: ClarityModelType = ClarityModelType.BROAD_VOICE,
    val analysisMode: ClarityAnalysisMode = ClarityAnalysisMode.SINGLE,
    val width: Float = 1.0f, // 0..1
    val auditionOriginal: Boolean = false,
    val bypass: Boolean = false
)

val BuiltInClarityPresets: List<ClarityAiState> = listOf(
    ClarityAiState("Clean Studio Voice", 0.35f, ClarityModelType.BROAD_VOICE, ClarityAnalysisMode.SINGLE, 1.0f),
    ClarityAiState("Noisy Room Removal", 0.72f, ClarityModelType.DEEP_CLEAN, ClarityAnalysisMode.SINGLE, 0.85f),
    ClarityAiState("Fan Noise Removal", 0.68f, ClarityModelType.DEEP_CLEAN, ClarityAnalysisMode.SINGLE, 0.90f),
    ClarityAiState("Outdoor Voice Cleaning", 0.76f, ClarityModelType.DEEP_CLEAN, ClarityAnalysisMode.DOUBLE, 0.75f),
    ClarityAiState("Radio Voice Cleaning", 0.58f, ClarityModelType.BROAD_VOICE, ClarityAnalysisMode.SINGLE, 0.60f),
    ClarityAiState("Podcast Voice", 0.48f, ClarityModelType.ECO_VOICE, ClarityAnalysisMode.SINGLE, 0.85f),
    ClarityAiState("Audio Story Voice", 0.42f, ClarityModelType.BROAD_VOICE, ClarityAnalysisMode.SINGLE, 0.95f),
    ClarityAiState("Male Voice Cleaning", 0.55f, ClarityModelType.DEEP_CLEAN, ClarityAnalysisMode.SINGLE, 1.0f),
    ClarityAiState("Female Voice Cleaning", 0.50f, ClarityModelType.BROAD_VOICE, ClarityAnalysisMode.SINGLE, 1.0f),
    ClarityAiState("Maximum Noise Reduction", 0.96f, ClarityModelType.DEEP_CLEAN, ClarityAnalysisMode.DOUBLE, 0.50f)
)

// =============================================================================
// 3. KOBIR TUBE-CL1B — Optical Tube Vocal Compressor Models & 11 Presets
// =============================================================================

enum class Cl1bArMode(val label: String) { FIXED("fixed"), FIX_MAN("fix./man."), MANUAL("manual") }
enum class Cl1bMeterMode(val label: String) { INPUT("input"), COMPRESSION("comp"), OUTPUT("output") }
enum class Cl1bSidechainMode(val label: String) { INT("int."), EXT("ext."), BUS1("bus 1"), BUS2("bus 2") }

data class TubeCl1bState(
    val presetName: String = "Smooth Studio Vocal",
    val gainDb: Float = 4.0f,         // 0..30 dB
    val ratio: Float = 3.5f,          // 2..10
    val thresholdDb: Float = -18f,    // -40..+20 dB
    val attackMs: Float = 12f,        // 0.5..300 ms
    val releaseSec: Float = 0.25f,    // 0.05..10 s
    val arMode: Cl1bArMode = Cl1bArMode.FIX_MAN,
    val meterMode: Cl1bMeterMode = Cl1bMeterMode.COMPRESSION,
    val sidechainMode: Cl1bSidechainMode = Cl1bSidechainMode.INT,
    val sidechainListen: Boolean = false,
    val sidechainLowCutHz: Float = 80f,
    val stereoLink: Float = 1.0f,
    val midSideMode: Boolean = false,
    val dryWet: Float = 1.0f,
    val tubeDrive: Float = 0.28f,
    val tubeEven: Float = 0.45f,
    val tubeOdd: Float = 0.20f,
    val saturationBypass: Boolean = false,
    val analogNoise: Float = 0.0f,
    val inputGainDb: Float = 0f,
    val outputGainDb: Float = 0f,
    val oversampling: Int = 2,
    val bypass: Boolean = false
)

val BuiltInCl1bPresets: List<TubeCl1bState> = listOf(
    TubeCl1bState("Smooth Studio Vocal", 5.0f, 3.2f, -18f, 15f, 0.28f, Cl1bArMode.FIX_MAN, tubeDrive = 0.25f),
    TubeCl1bState("Warm Male Vocal", 6.5f, 4.0f, -20f, 10f, 0.22f, Cl1bArMode.FIX_MAN, tubeDrive = 0.42f, tubeEven = 0.65f),
    TubeCl1bState("Rich Female Vocal", 5.5f, 3.5f, -19f, 14f, 0.30f, Cl1bArMode.FIX_MAN, tubeDrive = 0.32f),
    TubeCl1bState("Deep Radio Voice", 9.0f, 6.0f, -24f, 5f, 0.16f, Cl1bArMode.FIXED, tubeDrive = 0.48f),
    TubeCl1bState("Audio Story Voice", 4.0f, 2.8f, -16f, 18f, 0.35f, Cl1bArMode.FIX_MAN, tubeDrive = 0.22f),
    TubeCl1bState("Podcast Compression", 7.0f, 4.5f, -21f, 6f, 0.18f, Cl1bArMode.FIXED, tubeDrive = 0.18f),
    TubeCl1bState("Voiceover Control", 6.0f, 4.0f, -20f, 8f, 0.20f, Cl1bArMode.FIX_MAN, tubeDrive = 0.20f),
    TubeCl1bState("Gentle Vocal Leveling", 2.5f, 2.2f, -14f, 25f, 0.45f, Cl1bArMode.MANUAL, tubeDrive = 0.12f),
    TubeCl1bState("Aggressive Vocal Control", 11.0f, 8.5f, -28f, 2.5f, 0.12f, Cl1bArMode.MANUAL, tubeDrive = 0.55f, tubeOdd = 0.45f),
    TubeCl1bState("Vintage Tube Vocal", 7.5f, 4.8f, -22f, 12f, 0.42f, Cl1bArMode.FIX_MAN, tubeDrive = 0.68f, tubeEven = 0.78f, analogNoise = 0.12f),
    TubeCl1bState("Transparent Compression", 3.0f, 2.5f, -15f, 22f, 0.38f, Cl1bArMode.MANUAL, saturationBypass = true)
)

// =============================================================================
// 4. KOBIR FRESH AIR — Dynamic Air & Harmonic Enhancer Models & 12 Presets
// =============================================================================

data class FreshAirState(
    val presetName: String = "Default",
    val midAir: Float = 20f,          // 0..100
    val highAir: Float = 30f,         // 0..100
    val linked: Boolean = false,
    val trimDb: Float = 0f,           // -24..+12 dB
    val inputGainDb: Float = 0f,
    val dryWet: Float = 1.0f,
    val harmonicEnabled: Boolean = false,
    val harmonicAmount: Float = 0.25f,
    val oversampling: Int = 2,
    val midSideMode: Boolean = false,
    val bypass: Boolean = false
)

val BuiltInFreshAirPresets: List<FreshAirState> = listOf(
    FreshAirState("Default", 20f, 30f, false, 0f),
    FreshAirState("Natural Vocal Air", 14f, 22f, false, -0.5f),
    FreshAirState("Studio Vocal Presence", 28f, 34f, false, -1.0f),
    FreshAirState("Bright Male Vocal", 32f, 26f, false, -1.0f),
    FreshAirState("Female Vocal Shine", 22f, 42f, false, -1.2f),
    FreshAirState("Deep Voice Clarity", 38f, 24f, false, -1.0f),
    FreshAirState("Radio Voice", 46f, 38f, false, -2.0f, harmonicEnabled = true, harmonicAmount = 0.32f),
    FreshAirState("Podcast Brightness", 34f, 28f, false, -1.0f),
    FreshAirState("Audio Story Vocal", 18f, 26f, false, -0.5f),
    FreshAirState("Professional Voiceover", 26f, 30f, false, -1.0f),
    FreshAirState("Soft High-End Enhancement", 10f, 28f, false, -0.5f),
    FreshAirState("Cinematic Vocal Air", 24f, 48f, false, -1.5f, harmonicEnabled = true, harmonicAmount = 0.22f),
    FreshAirState("Master Bus Air", 8f, 16f, false, -0.5f)
)

// =============================================================================
// 5. KOBIR VINTAGE VERB — 22-Algo FDN Reverb Models & Presets
// =============================================================================

enum class VintageVerbAlgo(val label: String, val desc: String, val sizeScale: Float, val modScale: Float, val earlyMix: Float, val dampBias: Float, val chaos: Float = 0f) {
    CONCERT_HALL("Concert Hall", "slow attack, low initial echo density, chorused modulation, dark tone", 1.15f, 1.1f, 0.28f, 0.14f),
    BRIGHT_HALL("Bright Hall", "open airy hall, smooth reflection build, bright modern high tail", 1.12f, 1.0f, 0.32f, -0.18f),
    DARK_HALL("Dark Hall", "deep lush hall, heavy HF damping, classic 70s warmth", 1.18f, 1.2f, 0.25f, 0.34f),
    PLATE("Plate", "high initial echo density, smooth metallic vocal sheen", 0.85f, 0.7f, 0.55f, -0.05f),
    BRIGHT_PLATE("Bright Plate", "vintage steel vocal plate, crisp upper harmonics", 0.82f, 0.65f, 0.58f, -0.22f),
    SMOOTH_PLATE("Smooth Plate", "silky dense diffusion, lush tail with zero metallic ring", 0.88f, 0.85f, 0.60f, 0.08f),
    ROOM("Room", "natural tight acoustic studio room, close reflections", 0.58f, 0.4f, 0.68f, 0.10f),
    LARGE_ROOM("Large Room", "spacious tracking chamber with balanced decay", 0.78f, 0.55f, 0.52f, 0.06f),
    SMOOTH_ROOM("Smooth Room", "soft diffuse vocal booth ambience", 0.64f, 0.6f, 0.62f, 0.15f),
    CHAMBER("Chamber", "classic tiled echo chamber, warm punchy mids", 0.74f, 0.75f, 0.50f, 0.05f),
    RANDOM_SPACE("Random Space", "randomized FDN delay taps, wide cinematic stereo", 1.20f, 1.5f, 0.35f, 0.02f, 0.35f),
    SMOOTH_RANDOM("Smooth Random", "ultra-smooth modulated random space for lead vocals", 1.08f, 1.35f, 0.40f, 0.08f, 0.25f),
    CHORUS_SPACE("Chorus Space", "ensemble chorus modulation blended inside long tail", 1.05f, 1.9f, 0.36f, -0.04f, 0.20f),
    AMBIENCE("Ambience", "very short early-reflection glue around dry vocals", 0.42f, 0.3f, 0.82f, 0.12f),
    SANCTUARY("Sanctuary", "vast sacred stone hall, towering low-mid resonance", 1.35f, 1.15f, 0.24f, 0.18f),
    CATHEDRAL("Cathedral", "massive reverberant cathedral with ultra-long decay", 1.48f, 1.25f, 0.20f, 0.22f),
    PALACE("Palace", "grand marble hall, dramatic wide early reflections", 1.30f, 0.95f, 0.38f, 0.00f),
    NONLINEAR("Nonlinear", "gated/reverse-style abrupt tail envelope for drama", 0.76f, 0.6f, 0.70f, -0.08f),
    DIRTY_HALL("Dirty Hall", "gritty vintage digital converters, rich dark artifacts", 1.10f, 1.35f, 0.30f, 0.24f, 0.45f),
    DIRTY_PLATE("Dirty Plate", "saturated lo-fi plate reverb for character vocals", 0.84f, 1.1f, 0.52f, 0.16f, 0.40f),
    CHAOTIC_HALL("Chaotic Hall", "evolving pitch-drifted hall for cinematic drama", 1.26f, 2.2f, 0.28f, 0.06f, 0.78f),
    CHAOTIC_CHAMBER("Chaotic Chamber", "dense swirling resonant chamber, eerie wide space", 0.88f, 2.0f, 0.44f, 0.10f, 0.72f)
}

enum class VintageVerbColor(val label: String, val desc: String, val bwHz: Float, val downsample: Int) {
    COLOR_1970S("1970s", "downsampled (10 kHz bandwidth), dark, noisier modulation", 10000f, 3),
    COLOR_1980S("1980s", "full bandwidth vintage digital modulation & rich stereo tail", 16500f, 1),
    MODERN("NOW", "clean full-bandwidth transparent modern studio processing", 20000f, 1)
}

data class VintageVerbState(
    val presetName: String = "Default",
    val algo: VintageVerbAlgo = VintageVerbAlgo.CONCERT_HALL,
    val color: VintageVerbColor = VintageVerbColor.COLOR_1970S,
    val mix: Float = 28f,             // 0..100%
    val preDelayMs: Float = 20f,      // 0..500 ms
    val decaySec: Float = 2.4f,       // 0.2..70 s
    val highFreqHz: Float = 6000f,    // 500..20000
    val highShelfDb: Float = -18f,    // -36..+12
    val bassFreqHz: Float = 450f,     // 20..2000
    val bassMult: Float = 1.25f,      // 0.25..4.0
    val sizePct: Float = 85f,         // 0..100
    val attackPct: Float = 40f,       // 0..100
    val earlyDiffPct: Float = 90f,    // 0..100
    val lateDiffPct: Float = 95f,     // 0..100
    val modRateHz: Float = 1.4f,      // 0.01..10
    val modDepthPct: Float = 32f,     // 0..100
    val highCutHz: Float = 8000f,     // 1000..20000
    val lowCutHz: Float = 160f,       // 10..2000
    val stereoWidthPct: Float = 120f, // 0..200
    val preEq: Boolean = false,
    val bypass: Boolean = false
)

val BuiltInVintageVerbPresets: List<VintageVerbState> = listOf(
    VintageVerbState("Default", VintageVerbAlgo.CONCERT_HALL, VintageVerbColor.COLOR_1970S, 28f, 20f, 2.4f),
    // VOCAL
    VintageVerbState("Intimate Vocal Room", VintageVerbAlgo.ROOM, VintageVerbColor.MODERN, 18f, 12f, 0.75f, 7500f, -12f, 320f, 0.9f, 52f, 15f),
    VintageVerbState("Warm Studio Vocal", VintageVerbAlgo.SMOOTH_ROOM, VintageVerbColor.COLOR_1980S, 22f, 24f, 1.35f, 5800f, -18f, 400f, 1.1f, 68f, 28f),
    VintageVerbState("Vintage Vocal Hall", VintageVerbAlgo.CONCERT_HALL, VintageVerbColor.COLOR_1970S, 30f, 36f, 2.8f, 5000f, -22f, 500f, 1.3f, 88f, 45f),
    VintageVerbState("Dreamy Vocal", VintageVerbAlgo.CHORUS_SPACE, VintageVerbColor.COLOR_1980S, 42f, 42f, 5.2f, 8500f, -8f, 350f, 1.2f, 95f, 65f, modRateHz = 1.9f, modDepthPct = 58f),
    VintageVerbState("Large Cinematic Vocal", VintageVerbAlgo.CATHEDRAL, VintageVerbColor.MODERN, 38f, 58f, 6.8f, 9000f, -10f, 280f, 1.4f, 100f, 60f),
    VintageVerbState("Short Vocal Plate", VintageVerbAlgo.PLATE, VintageVerbColor.COLOR_1980S, 24f, 18f, 1.1f, 8000f, -10f, 250f, 0.8f, 70f, 20f),
    VintageVerbState("Bright Vocal Plate", VintageVerbAlgo.BRIGHT_PLATE, VintageVerbColor.MODERN, 26f, 26f, 1.8f, 12000f, -4f, 260f, 0.85f, 76f, 18f, highCutHz = 14000f),
    VintageVerbState("Dark Vocal Chamber", VintageVerbAlgo.CHAMBER, VintageVerbColor.COLOR_1970S, 28f, 28f, 2.0f, 4200f, -24f, 520f, 1.35f, 78f, 32f, highCutHz = 5600f),
    // VOICEOVER & AUDIO DRAMA
    VintageVerbState("Dry Studio Ambience", VintageVerbAlgo.AMBIENCE, VintageVerbColor.MODERN, 12f, 8f, 0.42f, 8500f, -12f, 300f, 0.7f, 40f, 10f),
    VintageVerbState("Subtle Voiceover Space", VintageVerbAlgo.SMOOTH_ROOM, VintageVerbColor.MODERN, 14f, 16f, 0.85f, 6500f, -16f, 300f, 0.9f, 55f, 20f),
    VintageVerbState("Radio Drama Room", VintageVerbAlgo.LARGE_ROOM, VintageVerbColor.COLOR_1970S, 26f, 14f, 1.4f, 4800f, -20f, 420f, 1.1f, 72f, 22f),
    VintageVerbState("Cinematic Narration", VintageVerbAlgo.DARK_HALL, VintageVerbColor.COLOR_1980S, 32f, 45f, 3.6f, 5200f, -18f, 360f, 1.2f, 92f, 50f),
    VintageVerbState("Deep Voice Hall", VintageVerbAlgo.SANCTUARY, VintageVerbColor.COLOR_1970S, 34f, 52f, 4.5f, 4500f, -22f, 380f, 1.5f, 96f, 58f),
    // GRAND SPACES
    VintageVerbState("Classic 1980s Plate", VintageVerbAlgo.SMOOTH_PLATE, VintageVerbColor.COLOR_1980S, 36f, 28f, 2.6f, 9000f, -12f),
    VintageVerbState("Huge Concert Hall", VintageVerbAlgo.CONCERT_HALL, VintageVerbColor.MODERN, 40f, 64f, 4.8f, 7500f, -14f),
    VintageVerbState("Cathedral Space", VintageVerbAlgo.CATHEDRAL, VintageVerbColor.MODERN, 48f, 75f, 9.5f, 6800f, -16f),
    VintageVerbState("Ambient Dream", VintageVerbAlgo.SMOOTH_RANDOM, VintageVerbColor.MODERN, 55f, 60f, 12.0f, 8000f, -10f, modDepthPct = 62f),
    VintageVerbState("Infinite Space", VintageVerbAlgo.CHAOTIC_HALL, VintageVerbColor.COLOR_1980S, 62f, 80f, 32.0f, 9500f, -6f, modDepthPct = 70f),
    VintageVerbState("Tight Chamber", VintageVerbAlgo.CHAMBER, VintageVerbColor.COLOR_1980S, 24f, 10f, 0.9f),
    VintageVerbState("Gated Dramatic", VintageVerbAlgo.NONLINEAR, VintageVerbColor.COLOR_1980S, 35f, 6f, 0.65f, 9000f, -6f),
    VintageVerbState("Gritty Vintage Hall", VintageVerbAlgo.DIRTY_HALL, VintageVerbColor.COLOR_1970S, 36f, 34f, 3.2f, 4400f, -24f)
)

// =============================================================================
// 6. KOBIR H-DELAY — Hybrid Analog/Digital Stereo Delay Models & 15 Presets
// =============================================================================

enum class HDelayStereoMode(val label: String) { LEFT("ØL"), PING_PONG("PING PONG"), RIGHT("ØR") }
enum class HDelaySyncMode(val label: String) { BPM("BPM"), HOST("HOST"), MS("MS") }
enum class HDelayNoteDiv(val label: String, val beats: Float) {
    N_1_1("1/1", 4f), N_1_2("1/2", 2f), N_1_4D("1/4D", 1.5f), N_1_4("1/4", 1f),
    N_1_8D("1/8D", 0.75f), N_1_4T("1/4T", 0.6667f), N_1_8("1/8", 0.5f),
    N_1_8T("1/8T", 0.3333f), N_1_16("1/16", 0.25f)
}

data class HDelayState(
    val presetName: String = "Studio Vocal Delay",
    val delayMs: Float = 320f,            // 1..3500
    val noteDiv: HDelayNoteDiv = HDelayNoteDiv.N_1_8,
    val bpmValue: Float = 120f,
    val syncMode: HDelaySyncMode = HDelaySyncMode.MS,
    val stereoMode: HDelayStereoMode = HDelayStereoMode.PING_PONG,
    val feedbackPct: Float = 38f,         // 0..200%
    val modDepthPct: Float = 18f,         // 0..100%
    val modRateKnob: Float = 1.4f,        // displayed 0.1..6000 (mapped musically to Hz)
    val hiPassHz: Float = 180f,           // 20..20000
    val loPassHz: Float = 5200f,          // 20..20000
    val filterLink: Boolean = false,
    val loFi: Boolean = false,
    val analogMode: Int = 2,              // 0=OFF, 1..4
    val dryWetPct: Float = 26f,           // 0..100
    val outputDb: Float = 0f,             // -18..+18
    val duckingPct: Float = 0f,           // 0..100% feedback ducking
    val freeze: Boolean = false,
    val bypass: Boolean = false
)

val BuiltInHDelayPresets: List<HDelayState> = listOf(
    HDelayState("Subtle Vocal Slap", 110f, HDelayNoteDiv.N_1_16, syncMode = HDelaySyncMode.MS, stereoMode = HDelayStereoMode.LEFT, feedbackPct = 14f, hiPassHz = 220f, loPassHz = 6500f, analogMode = 1, dryWetPct = 18f),
    HDelayState("Studio Vocal Delay", 320f, HDelayNoteDiv.N_1_8, syncMode = HDelaySyncMode.MS, stereoMode = HDelayStereoMode.PING_PONG, feedbackPct = 38f, hiPassHz = 200f, loPassHz = 5200f, analogMode = 2, dryWetPct = 26f),
    HDelayState("1/8 Note Vocal", 250f, HDelayNoteDiv.N_1_8, syncMode = HDelaySyncMode.HOST, stereoMode = HDelayStereoMode.PING_PONG, feedbackPct = 35f, hiPassHz = 240f, loPassHz = 4800f, analogMode = 2, dryWetPct = 24f),
    HDelayState("1/4 Note Vocal", 500f, HDelayNoteDiv.N_1_4, syncMode = HDelaySyncMode.HOST, stereoMode = HDelayStereoMode.PING_PONG, feedbackPct = 42f, hiPassHz = 220f, loPassHz = 4500f, analogMode = 2, dryWetPct = 28f),
    HDelayState("Ping Pong Vocal", 375f, HDelayNoteDiv.N_1_8D, syncMode = HDelaySyncMode.HOST, stereoMode = HDelayStereoMode.PING_PONG, feedbackPct = 46f, modDepthPct = 22f, hiPassHz = 260f, loPassHz = 5500f, analogMode = 1, dryWetPct = 30f),
    HDelayState("Stereo Wide Vocal", 42f, HDelayNoteDiv.N_1_16, syncMode = HDelaySyncMode.MS, stereoMode = HDelayStereoMode.RIGHT, feedbackPct = 12f, modDepthPct = 34f, hiPassHz = 200f, loPassHz = 9500f, analogMode = 1, dryWetPct = 22f),
    HDelayState("Vintage Tape Echo", 360f, HDelayNoteDiv.N_1_8, syncMode = HDelaySyncMode.MS, stereoMode = HDelayStereoMode.LEFT, feedbackPct = 52f, modDepthPct = 35f, hiPassHz = 280f, loPassHz = 3200f, analogMode = 4, dryWetPct = 32f),
    HDelayState("Dark Analog Echo", 480f, HDelayNoteDiv.N_1_4, syncMode = HDelaySyncMode.MS, stereoMode = HDelayStereoMode.PING_PONG, feedbackPct = 58f, hiPassHz = 300f, loPassHz = 2400f, analogMode = 3, dryWetPct = 30f),
    HDelayState("Radio Voice Delay", 220f, HDelayNoteDiv.N_1_8, syncMode = HDelaySyncMode.MS, stereoMode = HDelayStereoMode.LEFT, feedbackPct = 28f, hiPassHz = 550f, loPassHz = 3100f, loFi = true, analogMode = 3, dryWetPct = 25f),
    HDelayState("Cinematic Voiceover", 650f, HDelayNoteDiv.N_1_4D, syncMode = HDelaySyncMode.MS, stereoMode = HDelayStereoMode.PING_PONG, feedbackPct = 55f, modDepthPct = 24f, hiPassHz = 260f, loPassHz = 4200f, analogMode = 2, dryWetPct = 34f, duckingPct = 35f),
    HDelayState("Bengali Audio Story Echo", 440f, HDelayNoteDiv.N_1_4, syncMode = HDelaySyncMode.MS, stereoMode = HDelayStereoMode.PING_PONG, feedbackPct = 48f, modDepthPct = 15f, hiPassHz = 250f, loPassHz = 3600f, analogMode = 3, dryWetPct = 28f, duckingPct = 40f),
    HDelayState("Ambient Vocal", 780f, HDelayNoteDiv.N_1_2, syncMode = HDelaySyncMode.MS, stereoMode = HDelayStereoMode.PING_PONG, feedbackPct = 68f, modDepthPct = 40f, hiPassHz = 320f, loPassHz = 3800f, analogMode = 2, dryWetPct = 38f),
    HDelayState("Dub Echo", 375f, HDelayNoteDiv.N_1_8D, syncMode = HDelaySyncMode.BPM, stereoMode = HDelayStereoMode.PING_PONG, feedbackPct = 82f, hiPassHz = 350f, loPassHz = 2100f, loFi = true, analogMode = 4, dryWetPct = 42f),
    HDelayState("Telephone Delay", 190f, HDelayNoteDiv.N_1_8, syncMode = HDelaySyncMode.MS, stereoMode = HDelayStereoMode.LEFT, feedbackPct = 34f, hiPassHz = 620f, loPassHz = 2600f, loFi = true, analogMode = 3, dryWetPct = 32f),
    HDelayState("Long Cinematic Echo", 1250f, HDelayNoteDiv.N_1_1, syncMode = HDelaySyncMode.MS, stereoMode = HDelayStereoMode.PING_PONG, feedbackPct = 62f, modDepthPct = 26f, hiPassHz = 280f, loPassHz = 4400f, analogMode = 2, dryWetPct = 36f, duckingPct = 45f)
)

// =============================================================================
// 7. KOBIR MASTER LEVEL — BS.1770 LUFS & True Peak Limiter Models & 12 Presets
// =============================================================================

enum class MasterDitherMode(val label: String) { OFF("OFF"), BIT_24("24 BIT"), BIT_16("16 BIT") }
enum class MasterQualityMode(val label: String, val oversample: Int) { STANDARD("STANDARD", 2), HIGH("HIGH", 4), ULTRA("8X", 8) }
enum class MasterLufsStandard(val label: String) { BS_1770_3("BS.1770-3"), BS_1770_4("BS.1770-4") }

data class MasterLevelState(
    val presetName: String = "Streaming Master",
    val inputTrimDb: Float = 0f,         // -12..+12 dB
    val targetLufs: Float = -14.0f,      // -36..-5 LUFS
    val autoGain: Boolean = false,
    val gainAppliedDb: Float = 0f,
    val edgeRoundingPct: Float = 35f,    // 0..100% (CLEAN -> ROUND soft knee)
    val ceilingDbtp: Float = -1.0f,      // -6..-0.01 dBTP
    val dither: MasterDitherMode = MasterDitherMode.OFF,
    val quality: MasterQualityMode = MasterQualityMode.HIGH,
    val standard: MasterLufsStandard = MasterLufsStandard.BS_1770_4,
    val extendedMomentary: Boolean = false, // 400ms vs 3000ms
    val bypass: Boolean = false
)

val BuiltInMasterLevelPresets: List<MasterLevelState> = listOf(
    MasterLevelState("Streaming Master", 0f, -14.0f, edgeRoundingPct = 35f, ceilingDbtp = -1.0f),
    MasterLevelState("Spotify Master", 0f, -14.0f, edgeRoundingPct = 30f, ceilingDbtp = -1.0f),
    MasterLevelState("YouTube Master", 0f, -13.0f, edgeRoundingPct = 40f, ceilingDbtp = -1.0f),
    MasterLevelState("Podcast Master", 0f, -16.0f, edgeRoundingPct = 45f, ceilingDbtp = -1.0f),
    MasterLevelState("Audio Story Master", 0f, -18.0f, edgeRoundingPct = 55f, ceilingDbtp = -1.2f),
    MasterLevelState("Radio Broadcast Master", 0f, -12.0f, edgeRoundingPct = 28f, ceilingDbtp = -0.5f),
    MasterLevelState("Voiceover Master", 0f, -16.0f, edgeRoundingPct = 50f, ceilingDbtp = -1.0f),
    MasterLevelState("Cinematic Dialogue Master", 0f, -20.0f, edgeRoundingPct = 65f, ceilingDbtp = -2.0f),
    MasterLevelState("Vocal Mix Master", 0f, -13.5f, edgeRoundingPct = 38f, ceilingDbtp = -0.8f),
    MasterLevelState("Dynamic Master", 0f, -15.5f, edgeRoundingPct = 70f, ceilingDbtp = -1.0f),
    MasterLevelState("Loud Commercial Master", 0f, -9.0f, edgeRoundingPct = 22f, ceilingDbtp = -0.1f),
    MasterLevelState("Transparent Master", 0f, -14.0f, edgeRoundingPct = 80f, ceilingDbtp = -1.0f)
)
