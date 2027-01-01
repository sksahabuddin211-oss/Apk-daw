package com.example.audio

/**
 * Exact 1-to-1 enum ordinals mirrored in app/src/main/cpp/kobir_pro_rack_dsp.h (kobir_rack::RackKind).
 * Ordinals are preserved so native DSP routing for the 3 active rack plugins stays exact.
 */
enum class ProRackKind(val nativeId: Int) {
    FET_76(0),
    OPTO_2A(1),
    PUNCH_2500(2),
    CONSOLE_BUS(3),
    PRO_MB(4),
    TRANSIENT(5),
    GATE_X(6),
    RESO_CLEAN(7),
    TUBE_EQP1(8),
    BRIT_73(9),
    Q_550(10),
    TONE_TILT(11),
    DOUBLER(12),
    CHORUS_X(13),
    FLANGER(14),
    PHASER_74(15),
    TAPE_J37(16),
    EXCITER(17),
    IMAGER_MS(18),
    VOCAL_RIDER(19)
}

enum class ProRackMeterStyle {
    DUAL_VU_GR,
    MULTIBAND_LED,
    EQ_CURVE,
    STEREO_ARC
}

data class ProRackKnobDef(
    val label: String,
    val min: Float,
    val max: Float,
    val defaultVal: Float,
    val unit: String = "",
    val decimals: Int = 1
)

data class ProRackTheme(
    val faceTopArgb: Long,
    val faceBottomArgb: Long,
    val headerTopArgb: Long,
    val headerBottomArgb: Long,
    val bezelArgb: Long,
    val accentArgb: Long,
    val knobCapArgb: Long,
    val vuTintArgb: Long,
    val textDark: Boolean = false
)

data class ProRackState(
    val presetName: String = "Default",
    val p0: Float = 0f,
    val p1: Float = 0f,
    val p2: Float = 0f,
    val p3: Float = 0f,
    val p4: Float = 0f,
    val p5: Float = 0f,
    val p6: Float = 0f,
    val p7: Float = 0f,
    val mode: Int = 0,
    val flag0: Boolean = false,
    val flag1: Boolean = false,
    val bypass: Boolean = false
) {
    fun getParam(index: Int): Float = when (index) {
        0 -> p0; 1 -> p1; 2 -> p2; 3 -> p3; 4 -> p4; 5 -> p5; 6 -> p6; else -> p7
    }

    fun withParam(index: Int, value: Float): ProRackState = when (index) {
        0 -> copy(p0 = value); 1 -> copy(p1 = value); 2 -> copy(p2 = value); 3 -> copy(p3 = value)
        4 -> copy(p4 = value); 5 -> copy(p5 = value); 6 -> copy(p6 = value); else -> copy(p7 = value)
    }
}

data class ProRackSpec(
    val kind: ProRackKind,
    val pluginType: DawPluginType,
    val brandTitle: String,
    val subtitle: String,
    val modeLabel: String,
    val modes: List<String>,
    val flag0Label: String,
    val flag1Label: String,
    val knobs: List<ProRackKnobDef>,
    val meterStyle: ProRackMeterStyle,
    val theme: ProRackTheme,
    val presets: List<ProRackState>
) {
    fun defaultState(): ProRackState = presets.first()
}

private fun k(label: String, min: Float, max: Float, def: Float, unit: String = "", dec: Int = 1) =
    ProRackKnobDef(label, min, max, def, unit, dec)

object KobirProRackCatalog {
    val specs: List<ProRackSpec> = listOf(
        // KOBIR GATE-X (Navy hysteresis vocal gate / expander / de-breath)
        ProRackSpec(
            kind = ProRackKind.GATE_X,
            pluginType = DawPluginType.KOBIR_NOISE_GATE,
            brandTitle = "GATE-X",
            subtitle = "HYSTERESIS VOCAL GATE",
            modeLabel = "MODE",
            modes = listOf("GATE", "EXPANDER", "DE-BREATH"),
            flag0Label = "LINK ST",
            flag1Label = "SOFT KNEE",
            knobs = listOf(
                k("THRESH", -70f, 0f, -42f, "dB", 1),
                k("FLOOR", 0f, 60f, 24f, "dB", 0),
                k("ATTACK", 0.2f, 20f, 2.5f, "ms", 1),
                k("HOLD", 10f, 300f, 65f, "ms", 0),
                k("RELEASE", 20f, 800f, 140f, "ms", 0),
                k("SC HPF", 20f, 600f, 110f, "Hz", 0)
            ),
            meterStyle = ProRackMeterStyle.MULTIBAND_LED,
            theme = ProRackTheme(0xFF14213D, 0xFF0A1120, 0xFF1E325C, 0xFF101B32, 0xFF4ADE80, 0xFF22C55E, 0xFF0D1424, 0xFF091614),
            presets = listOf(
                ProRackState("Clean Vocal Gate", -42f, 24f, 2.5f, 65f, 140f, 110f, mode = 0, flag0 = true, flag1 = true),
                ProRackState("Auto De-Breath", -38f, 14f, 4.5f, 35f, 115f, 160f, mode = 2, flag0 = true, flag1 = true),
                ProRackState("Natural Expander", -46f, 14f, 4f, 80f, 200f, 90f, mode = 1, flag0 = true, flag1 = true),
                ProRackState("Tight Podcast", -36f, 38f, 1.2f, 45f, 95f, 140f, mode = 0, flag0 = true, flag1 = false),
                ProRackState("Soft Breath Trim", -44f, 10f, 6f, 50f, 180f, 140f, mode = 2, flag0 = true, flag1 = true)
            )
        ),
        // KOBIR DOUBLER (Electric cobalt 2-voice stereo vocal doubler)
        ProRackSpec(
            kind = ProRackKind.DOUBLER,
            pluginType = DawPluginType.KOBIR_VOCAL_DOUBLER,
            brandTitle = "DOUBLER",
            subtitle = "STEREO VOCAL WIDENER",
            modeLabel = "SPREAD",
            modes = listOf("WIDE", "TIGHT", "HAAS"),
            flag0Label = "MONO SAFE",
            flag1Label = "CHORUS",
            knobs = listOf(
                k("SPREAD", 0f, 100f, 68f, "%", 0),
                k("DELAY", 8f, 45f, 22f, "ms", 1),
                k("DETUNE", 0f, 25f, 9f, "ct", 1),
                k("TONE", 1000f, 14000f, 8200f, "Hz", 0),
                k("WET", 0f, 100f, 34f, "%", 0),
                k("OUTPUT", -12f, 12f, 0f, "dB", 1)
            ),
            meterStyle = ProRackMeterStyle.STEREO_ARC,
            theme = ProRackTheme(0xFF172554, 0xFF0B1330, 0xFF233876, 0xFF122048, 0xFF60A5FA, 0xFF38BDF8, 0xFF0F172A, 0xFF091326),
            presets = listOf(
                ProRackState("Lead Double", 68f, 22f, 9f, 8200f, 34f, 0f, mode = 0, flag0 = true, flag1 = true),
                ProRackState("Tight Pop Stack", 52f, 14f, 6f, 9500f, 28f, 0f, mode = 1, flag0 = true, flag1 = false),
                ProRackState("Huge Chorus Hook", 92f, 30f, 14f, 7000f, 46f, -1f, mode = 2, flag0 = true, flag1 = true),
                ProRackState("Subtle Dimension", 42f, 18f, 4f, 6800f, 20f, 0f, mode = 0, flag0 = true, flag1 = true)
            )
        ),
        // KOBIR TAPE-J37 (Warm walnut/cream magnetic tape saturator)
        ProRackSpec(
            kind = ProRackKind.TAPE_J37,
            pluginType = DawPluginType.KOBIR_TAPE_SAT,
            brandTitle = "TAPE-J37",
            subtitle = "MAGNETIC TAPE MACHINE",
            modeLabel = "SPEED",
            modes = listOf("7.5 IPS", "15 IPS", "30 IPS"),
            flag0Label = "HISS OFF",
            flag1Label = "HEAD BUMP",
            knobs = listOf(
                k("DRIVE", 0f, 100f, 34f, "%", 0),
                k("WARMTH", 0f, 100f, 42f, "%", 0),
                k("FLUTTER", 0f, 100f, 8f, "%", 0),
                k("BIAS", 0f, 100f, 35f, "%", 0),
                k("MIX", 0f, 100f, 100f, "%", 0),
                k("OUTPUT", -12f, 12f, 0f, "dB", 1)
            ),
            meterStyle = ProRackMeterStyle.EQ_CURVE,
            theme = ProRackTheme(0xFF4A3222, 0xFF24170E, 0xFF6B4830, 0xFF332115, 0xFFD97706, 0xFFFBBF24, 0xFF1F140E, 0xFFF7EAD0),
            presets = listOf(
                ProRackState("15 IPS Studio", 34f, 42f, 8f, 35f, 100f, 0f, mode = 1, flag0 = true, flag1 = true),
                ProRackState("30 IPS Master", 22f, 25f, 2f, 28f, 100f, 0f, mode = 2, flag0 = true, flag1 = false),
                ProRackState("Lo-Fi Vintage", 64f, 75f, 32f, 65f, 85f, -1f, mode = 0, flag0 = false, flag1 = true),
                ProRackState("Vocal Warmth", 42f, 52f, 5f, 45f, 70f, 0f, mode = 1, flag0 = true, flag1 = true)
            )
        )
    )

    private val byType: Map<DawPluginType, ProRackSpec> = specs.associateBy { it.pluginType }
    private val byKind: Map<ProRackKind, ProRackSpec> = specs.associateBy { it.kind }

    fun specFor(type: DawPluginType): ProRackSpec? = byType[type]
    fun specFor(kind: ProRackKind): ProRackSpec = byKind[kind] ?: specs.first()
    fun isProRack(type: DawPluginType): Boolean = byType.containsKey(type)
}
