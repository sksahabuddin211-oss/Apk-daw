package com.example.audio

/**
 * Exact 1-to-1 enum ordinals mirrored in app/src/main/cpp/kobir_pro_rack_dsp.h (kobir_rack::RackKind).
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
    DUAL_VU_GR,      // Classic cream/amber analog needle VU + GR ladder (Compressors, Bus, Rider)
    MULTIBAND_LED,   // 4-band dynamic reduction bars (Pro-MB, ResoClean, Gate)
    EQ_CURVE,        // Live hardware frequency response curve (EQP1, Brit-73, Q-550, Tilt, Tape, Exciter)
    STEREO_ARC       // Animated phase/chorus/width visualizer (Doubler, Chorus, Flanger, Phaser, Imager)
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
    val knobs: List<ProRackKnobDef>, // exactly 6 primary hardware knobs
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
        // 1. KOBIR FET-76 (Blackface 1176-inspired ultra-fast FET limiter)
        ProRackSpec(
            kind = ProRackKind.FET_76,
            pluginType = DawPluginType.KOBIR_FET_76,
            brandTitle = "FET-76",
            subtitle = "LIMITING AMPLIFIER",
            modeLabel = "RATIO",
            modes = listOf("4:1", "8:1", "12:1", "20:1", "ALL"),
            flag0Label = "SC HPF",
            flag1Label = "ANALOG",
            knobs = listOf(
                k("INPUT", 0f, 48f, 18f, "dB", 1),
                k("OUTPUT", -24f, 12f, -3f, "dB", 1),
                k("ATTACK", 20f, 800f, 220f, "µs", 0),
                k("RELEASE", 50f, 1100f, 260f, "ms", 0),
                k("MIX", 0f, 100f, 100f, "%", 0),
                k("DRIVE", 0f, 100f, 20f, "%", 0)
            ),
            meterStyle = ProRackMeterStyle.DUAL_VU_GR,
            theme = ProRackTheme(0xFF202226, 0xFF101114, 0xFF2F3238, 0xFF1A1C20, 0xFF565B64, 0xFFF59E0B, 0xFF141518, 0xFFF4E4BD),
            presets = listOf(
                ProRackState("Vocal Lead", 18f, -3f, 220f, 260f, 100f, 20f, mode = 0, flag0 = true, flag1 = true),
                ProRackState("Fast Rap Punch", 26f, -6f, 80f, 120f, 100f, 35f, mode = 2, flag0 = true, flag1 = true),
                ProRackState("All-Buttons Crush", 28f, -8f, 40f, 180f, 70f, 60f, mode = 4, flag0 = true, flag1 = true),
                ProRackState("Gentle Leveling", 12f, 0f, 520f, 480f, 100f, 10f, mode = 0, flag0 = true, flag1 = false)
            )
        ),
        // 2. KOBIR OPTO-2A (Brushed-silver optical leveling amplifier)
        ProRackSpec(
            kind = ProRackKind.OPTO_2A,
            pluginType = DawPluginType.KOBIR_LA_2A,
            brandTitle = "OPTO-2A",
            subtitle = "ELECTRO-OPTICAL LEVELER",
            modeLabel = "MODE",
            modes = listOf("COMP", "LIMIT"),
            flag0Label = "SC HPF",
            flag1Label = "TUBE",
            knobs = listOf(
                k("PEAK RED", 0f, 100f, 45f, "%", 0),
                k("GAIN", 0f, 40f, 10f, "dB", 1),
                k("EMPHASIS", 0f, 100f, 35f, "%", 0),
                k("MIX", 0f, 100f, 100f, "%", 0),
                k("WARMTH", 0f, 100f, 30f, "%", 0),
                k("OUT", -12f, 12f, 0f, "dB", 1)
            ),
            meterStyle = ProRackMeterStyle.DUAL_VU_GR,
            theme = ProRackTheme(0xFFD6DAE0, 0xFFAEB5BE, 0xFFECEFF3, 0xFFC5CBD4, 0xFF6B7280, 0xFF0EA5E9, 0xFF1F2329, 0xFFF7E9C8, textDark = true),
            presets = listOf(
                ProRackState("Silky Vocal", 45f, 10f, 35f, 100f, 30f, 0f, mode = 0, flag0 = true, flag1 = true),
                ProRackState("Warm Ballad", 56f, 14f, 45f, 100f, 52f, -1f, mode = 0, flag0 = true, flag1 = true),
                ProRackState("Broadcast Limiter", 68f, 16f, 60f, 100f, 25f, -1.5f, mode = 1, flag0 = true, flag1 = true),
                ProRackState("Parallel Velvet", 75f, 18f, 30f, 48f, 40f, -2f, mode = 0, flag0 = false, flag1 = true)
            )
        ),
        // 3. KOBIR PUNCH-2500 (Royal-blue VCA bus compressor)
        ProRackSpec(
            kind = ProRackKind.PUNCH_2500,
            pluginType = DawPluginType.KOBIR_API_2500,
            brandTitle = "PUNCH-2500",
            subtitle = "VCA STEREO COMPRESSOR",
            modeLabel = "RATIO",
            modes = listOf("2:1", "4:1", "6:1", "10:1"),
            flag0Label = "THRUST",
            flag1Label = "SOFT KNEE",
            knobs = listOf(
                k("THRESH", -30f, 10f, -14f, "dB", 1),
                k("ATTACK", 0.1f, 30f, 6f, "ms", 1),
                k("RELEASE", 50f, 1500f, 200f, "ms", 0),
                k("MAKEUP", 0f, 18f, 3.5f, "dB", 1),
                k("MIX", 0f, 100f, 100f, "%", 0),
                k("LINK", 0f, 100f, 85f, "%", 0)
            ),
            meterStyle = ProRackMeterStyle.DUAL_VU_GR,
            theme = ProRackTheme(0xFF1D3557, 0xFF0E1B30, 0xFF2B4B77, 0xFF162A47, 0xFF60A5FA, 0xFF38BDF8, 0xFF0F172A, 0xFFE6F2FF),
            presets = listOf(
                ProRackState("Mix Punch", -14f, 6f, 200f, 3.5f, 100f, 85f, mode = 1, flag0 = true, flag1 = true),
                ProRackState("Drum Bus Snap", -18f, 14f, 110f, 5f, 85f, 100f, mode = 2, flag0 = true, flag1 = false),
                ProRackState("Vocal Forward", -16f, 3f, 160f, 4f, 100f, 100f, mode = 1, flag0 = true, flag1 = true),
                ProRackState("Master Glue", -10f, 10f, 320f, 2f, 100f, 90f, mode = 0, flag0 = true, flag1 = true)
            )
        ),
        // 4. KOBIR CONSOLE BUS (Charcoal British mix-bus glue compressor)
        ProRackSpec(
            kind = ProRackKind.CONSOLE_BUS,
            pluginType = DawPluginType.KOBIR_SSL_BUS,
            brandTitle = "CONSOLE BUS",
            subtitle = "G-SERIES MASTER GLUE",
            modeLabel = "RATIO",
            modes = listOf("2:1", "4:1", "10:1"),
            flag0Label = "AUTO REL",
            flag1Label = "GLUE SAT",
            knobs = listOf(
                k("THRESH", -24f, 12f, -10f, "dB", 1),
                k("ATTACK", 0.3f, 30f, 10f, "ms", 1),
                k("RELEASE", 100f, 1200f, 300f, "ms", 0),
                k("MAKEUP", 0f, 15f, 3f, "dB", 1),
                k("MIX", 0f, 100f, 100f, "%", 0),
                k("SC HPF", 20f, 250f, 90f, "Hz", 0)
            ),
            meterStyle = ProRackMeterStyle.DUAL_VU_GR,
            theme = ProRackTheme(0xFF31343A, 0xFF1B1D21, 0xFF454952, 0xFF282B30, 0xFF9CA3AF, 0xFFEF4444, 0xFF181A1F, 0xFFF3E7CE),
            presets = listOf(
                ProRackState("Album Glue", -10f, 10f, 300f, 3f, 100f, 90f, mode = 1, flag0 = true, flag1 = true),
                ProRackState("Gentle Mix", -6f, 30f, 600f, 1.5f, 100f, 80f, mode = 0, flag0 = true, flag1 = false),
                ProRackState("Pop Punch", -14f, 3f, 150f, 4.5f, 75f, 110f, mode = 1, flag0 = false, flag1 = true),
                ProRackState("Heavy Parallel", -20f, 1f, 120f, 8f, 45f, 100f, mode = 2, flag0 = false, flag1 = true)
            )
        ),
        // 5. KOBIR PRO-MB (4-Band dynamic multiband compressor)
        ProRackSpec(
            kind = ProRackKind.PRO_MB,
            pluginType = DawPluginType.KOBIR_MULTIBAND_COMP,
            brandTitle = "PRO-MB",
            subtitle = "4-BAND DYNAMICS",
            modeLabel = "STYLE",
            modes = listOf("SOFT", "TIGHT", "PUNCH"),
            flag0Label = "AUTO MAKE",
            flag1Label = "LINK ST",
            knobs = listOf(
                k("LOW THR", -40f, 0f, -18f, "dB", 1),
                k("LMID THR", -40f, 0f, -16f, "dB", 1),
                k("HMID THR", -40f, 0f, -15f, "dB", 1),
                k("HIGH THR", -40f, 0f, -14f, "dB", 1),
                k("RATIO", 1.5f, 8f, 3.0f, ":1", 1),
                k("MIX", 0f, 100f, 100f, "%", 0)
            ),
            meterStyle = ProRackMeterStyle.MULTIBAND_LED,
            theme = ProRackTheme(0xFF1A222D, 0xFF0E131A, 0xFF243040, 0xFF141B24, 0xFF38BDF8, 0xFF22D3EE, 0xFF0F172A, 0xFF0B121B),
            presets = listOf(
                ProRackState("Vocal Control", -20f, -16f, -15f, -14f, 3.0f, 100f, mode = 0, flag0 = true, flag1 = true),
                ProRackState("Tight Bass Mix", -24f, -14f, -16f, -12f, 4.0f, 100f, mode = 1, flag0 = true, flag1 = true),
                ProRackState("Radio Polish", -22f, -18f, -18f, -16f, 4.5f, 100f, mode = 2, flag0 = true, flag1 = true),
                ProRackState("Subtle Master", -12f, -12f, -12f, -10f, 2.0f, 70f, mode = 0, flag0 = false, flag1 = true)
            )
        ),
        // 6. KOBIR TRANSIENT (Anodized gunmetal attack/sustain shaper)
        ProRackSpec(
            kind = ProRackKind.TRANSIENT,
            pluginType = DawPluginType.KOBIR_TRANSIENT_SHAPER,
            brandTitle = "TRANSIENT",
            subtitle = "ATTACK & SUSTAIN SHAPER",
            modeLabel = "TARGET",
            modes = listOf("VOCAL", "DRUM", "MASTER"),
            flag0Label = "CLIP SAFE",
            flag1Label = "WARM",
            knobs = listOf(
                k("ATTACK", -100f, 100f, 22f, "%", 0),
                k("SUSTAIN", -100f, 100f, -8f, "%", 0),
                k("PUNCH", 0f, 100f, 25f, "%", 0),
                k("OUTPUT", -12f, 12f, 0f, "dB", 1),
                k("MIX", 0f, 100f, 100f, "%", 0),
                k("SC HPF", 20f, 300f, 80f, "Hz", 0)
            ),
            meterStyle = ProRackMeterStyle.DUAL_VU_GR,
            theme = ProRackTheme(0xFF2B2D32, 0xFF17181C, 0xFF3E4148, 0xFF222429, 0xFFFB923C, 0xFFF97316, 0xFF131417, 0xFF1A1410),
            presets = listOf(
                ProRackState("Vocal Bite", 22f, -8f, 25f, 0f, 100f, 80f, mode = 0, flag0 = true, flag1 = true),
                ProRackState("Tight Room Kill", 10f, -48f, 15f, 1f, 100f, 120f, mode = 0, flag0 = true, flag1 = false),
                ProRackState("Drum Snap", 48f, -15f, 40f, -1f, 100f, 50f, mode = 1, flag0 = true, flag1 = true),
                ProRackState("Soft Attack", -35f, 20f, 10f, 0f, 100f, 60f, mode = 2, flag0 = true, flag1 = true)
            )
        ),
        // 7. KOBIR GATE-X (Navy hysteresis vocal gate / expander)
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
        // 8. KOBIR RESO CLEAN (Pearl/teal 4-band resonance suppressor)
        ProRackSpec(
            kind = ProRackKind.RESO_CLEAN,
            pluginType = DawPluginType.KOBIR_DYNAMIC_RESO,
            brandTitle = "RESO-CLEAN",
            subtitle = "DYNAMIC RESONANCE SUPPRESSOR",
            modeLabel = "MODE",
            modes = listOf("SOFT", "HARD"),
            flag0Label = "MID/SIDE",
            flag1Label = "DELTA",
            knobs = listOf(
                k("DEPTH", 0f, 100f, 42f, "%", 0),
                k("SENS", 0f, 100f, 52f, "%", 0),
                k("FOCUS", 1500f, 8000f, 3400f, "Hz", 0),
                k("SHARP", 1f, 10f, 4.2f, "", 1),
                k("MIX", 0f, 100f, 100f, "%", 0),
                k("TRIM", -12f, 12f, 0f, "dB", 1)
            ),
            meterStyle = ProRackMeterStyle.MULTIBAND_LED,
            theme = ProRackTheme(0xFF151921, 0xFF0C0F14, 0xFF1E2430, 0xFF12161E, 0xFF334155, 0xFF5EEAD4, 0xFF1E293B, 0xFF0B1117, textDark = false),
            presets = listOf(
                ProRackState("Harsh Vocal Tame", 42f, 54f, 3400f, 4.2f, 100f, 0f, p6 = 52f, p7 = 45f, mode = 0, flag0 = false, flag1 = false),
                ProRackState("Silk Highs", 34f, 48f, 5200f, 5.5f, 100f, 0f, p6 = 60f, p7 = 38f, mode = 0, flag0 = false, flag1 = false),
                ProRackState("Nasal Box Cut", 58f, 64f, 1850f, 3.6f, 100f, 0f, p6 = 48f, p7 = 55f, mode = 1, flag0 = false, flag1 = false),
                ProRackState("Master De-Harsh", 28f, 46f, 3900f, 4.8f, 75f, 0f, p6 = 68f, p7 = 40f, mode = 0, flag0 = true, flag1 = false),
                ProRackState("Aggressive Soothe", 72f, 68f, 3100f, 6.8f, 100f, 0f, p6 = 72f, p7 = 65f, mode = 1, flag0 = false, flag1 = false)
            )
        ),
        // 9. KOBIR TUBE-EQP1 (Blue-grey passive tube program EQ)
        ProRackSpec(
            kind = ProRackKind.TUBE_EQP1,
            pluginType = DawPluginType.KOBIR_PULTEC_EQ,
            brandTitle = "TUBE-EQP1",
            subtitle = "PASSIVE PROGRAM EQ",
            modeLabel = "LOW CPS",
            modes = listOf("30 Hz", "60 Hz", "100 Hz"),
            flag0Label = "TUBE WARM",
            flag1Label = "HI 12k",
            knobs = listOf(
                k("LO BOOST", 0f, 12f, 3.5f, "dB", 1),
                k("LO ATTEN", 0f, 12f, 2.0f, "dB", 1),
                k("HI BOOST", 0f, 14f, 4.0f, "dB", 1),
                k("HI BW", 0.5f, 3.0f, 1.2f, "Q", 1),
                k("HI ATTEN", 0f, 12f, 0.5f, "dB", 1),
                k("OUTPUT", -12f, 12f, 0f, "dB", 1)
            ),
            meterStyle = ProRackMeterStyle.EQ_CURVE,
            theme = ProRackTheme(0xFF475B6D, 0xFF283644, 0xFF5E758A, 0xFF3A4B5C, 0xFFCBD5E1, 0xFFF59E0B, 0xFF14181F, 0xFF111820),
            presets = listOf(
                ProRackState("Vocal Air & Body", 3.5f, 2.0f, 4.0f, 1.2f, 0.5f, 0f, mode = 2, flag0 = true, flag1 = true),
                ProRackState("Deep Master Warmth", 4.5f, 2.5f, 2.5f, 0.9f, 1.0f, -0.5f, mode = 1, flag0 = true, flag1 = true),
                ProRackState("Sub Punch Trick", 6.0f, 4.0f, 3.0f, 1.5f, 0.0f, -1f, mode = 0, flag0 = true, flag1 = false),
                ProRackState("Bright Sheen", 1.0f, 0.5f, 6.5f, 1.4f, 0.0f, -1f, mode = 2, flag0 = true, flag1 = true)
            )
        ),
        // 10. KOBIR BRIT-73 (Classic RAF blue-grey console preamp + EQ)
        ProRackSpec(
            kind = ProRackKind.BRIT_73,
            pluginType = DawPluginType.KOBIR_NEVE_1073,
            brandTitle = "BRIT-73",
            subtitle = "CLASS-A PREAMP & EQ",
            modeLabel = "INPUT",
            modes = listOf("LINE", "MIC", "HOT"),
            flag0Label = "PHASE Ø",
            flag1Label = "XFORMER",
            knobs = listOf(
                k("DRIVE", 0f, 100f, 28f, "%", 0),
                k("HPF", 20f, 300f, 80f, "Hz", 0),
                k("LOW", -12f, 12f, 1.5f, "dB", 1),
                k("MID", -12f, 12f, 2.0f, "dB", 1),
                k("MID HZ", 360f, 7200f, 1600f, "Hz", 0),
                k("HIGH", -12f, 12f, 2.5f, "dB", 1)
            ),
            meterStyle = ProRackMeterStyle.EQ_CURVE,
            theme = ProRackTheme(0xFF425263, 0xFF25303B, 0xFF55677A, 0xFF33404F, 0xFF991B1B, 0xFFE11D48, 0xFF7F1D1D, 0xFF0F1720),
            presets = listOf(
                ProRackState("Vocal Console", 28f, 80f, 1.5f, 2.0f, 1600f, 2.5f, mode = 1, flag0 = false, flag1 = true),
                ProRackState("Thick Radio Pre", 48f, 65f, 3.5f, 1.5f, 720f, 2.0f, mode = 2, flag0 = false, flag1 = true),
                ProRackState("Crisp Lead Cut", 20f, 120f, -1.5f, 3.0f, 3200f, 4.0f, mode = 1, flag0 = false, flag1 = true),
                ProRackState("Clean Line EQ", 8f, 40f, 1.0f, 0.5f, 1200f, 1.5f, mode = 0, flag0 = false, flag1 = false)
            )
        ),
        // 11. KOBIR Q-550 (Proportional-Q console EQ)
        ProRackSpec(
            kind = ProRackKind.Q_550,
            pluginType = DawPluginType.KOBIR_API_550,
            brandTitle = "Q-550",
            subtitle = "PROPORTIONAL-Q EQ",
            modeLabel = "CURVE",
            modes = listOf("PRO-Q", "WIDE", "SHELF"),
            flag0Label = "ANALOG",
            flag1Label = "-1dB TRIM",
            knobs = listOf(
                k("LOW", -12f, 12f, 2.0f, "dB", 1),
                k("LO HZ", 50f, 400f, 120f, "Hz", 0),
                k("MID", -12f, 12f, 1.5f, "dB", 1),
                k("MID HZ", 300f, 5000f, 1800f, "Hz", 0),
                k("HIGH", -12f, 12f, 2.5f, "dB", 1),
                k("HI HZ", 2500f, 15000f, 8000f, "Hz", 0)
            ),
            meterStyle = ProRackMeterStyle.EQ_CURVE,
            theme = ProRackTheme(0xFF1F2126, 0xFF0E0F12, 0xFF33363E, 0xFF1A1C21, 0xFF9CA3AF, 0xFFEF4444, 0xFF27272A, 0xFF111216),
            presets = listOf(
                ProRackState("Vocal Presence", 1.5f, 140f, 2.5f, 2400f, 3.0f, 10000f, mode = 0, flag0 = true, flag1 = false),
                ProRackState("Warm Punch", 3.5f, 100f, -1.5f, 480f, 2.0f, 7500f, mode = 1, flag0 = true, flag1 = false),
                ProRackState("Air Shelf", 0.5f, 90f, 1.0f, 1600f, 4.0f, 12000f, mode = 2, flag0 = true, flag1 = true),
                ProRackState("Mud Scoop", -2.5f, 260f, 2.0f, 3200f, 2.5f, 9500f, mode = 0, flag0 = true, flag1 = false)
            )
        ),
        // 12. KOBIR TONE TILT (Champagne gold/espresso tilt EQ)
        ProRackSpec(
            kind = ProRackKind.TONE_TILT,
            pluginType = DawPluginType.KOBIR_TILT_EQ,
            brandTitle = "TONE TILT",
            subtitle = "MUSICAL BALANCE EQ",
            modeLabel = "SLOPE",
            modes = listOf("SMOOTH", "CRISP"),
            flag0Label = "M/S AIR",
            flag1Label = "SOFT CLIP",
            knobs = listOf(
                k("TILT", -6f, 6f, 1.2f, "dB", 1),
                k("PIVOT", 300f, 3000f, 900f, "Hz", 0),
                k("SUB HPF", 20f, 250f, 60f, "Hz", 0),
                k("AIR", 0f, 8f, 1.5f, "dB", 1),
                k("WARMTH", 0f, 100f, 18f, "%", 0),
                k("OUTPUT", -12f, 12f, 0f, "dB", 1)
            ),
            meterStyle = ProRackMeterStyle.EQ_CURVE,
            theme = ProRackTheme(0xFF3E352A, 0xFF1F1A14, 0xFF5A4C3A, 0xFF2E271E, 0xFFD4AF37, 0xFFEAB308, 0xFF1C1712, 0xFF16120E),
            presets = listOf(
                ProRackState("Brighter Vocal", 1.8f, 950f, 80f, 2.0f, 15f, 0f, mode = 0, flag0 = true, flag1 = false),
                ProRackState("Darker Warmth", -2.2f, 1100f, 50f, 0.5f, 45f, 0f, mode = 0, flag0 = false, flag1 = true),
                ProRackState("Radio Tilt", 2.8f, 750f, 110f, 3.0f, 25f, -0.5f, mode = 1, flag0 = true, flag1 = true),
                ProRackState("Gentle Master", 0.6f, 1000f, 32f, 1.2f, 12f, 0f, mode = 0, flag0 = true, flag1 = false)
            )
        ),
        // 13. KOBIR DOUBLER (Electric cobalt 2-voice stereo vocal doubler)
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
        // 14. KOBIR CHORUS-X (Vintage purple/silver analog BBD chorus)
        ProRackSpec(
            kind = ProRackKind.CHORUS_X,
            pluginType = DawPluginType.KOBIR_CHORUS_ENS,
            brandTitle = "CHORUS-X",
            subtitle = "ANALOG BBD ENSEMBLE",
            modeLabel = "VOICES",
            modes = listOf("2-VOICE", "4-VOICE", "ENS"),
            flag0Label = "WARM BBD",
            flag1Label = "INVERT R",
            knobs = listOf(
                k("RATE", 0.1f, 5f, 0.85f, "Hz", 2),
                k("DEPTH", 0f, 100f, 48f, "%", 0),
                k("WIDTH", 0f, 100f, 90f, "%", 0),
                k("TONE", 1500f, 14000f, 7200f, "Hz", 0),
                k("MIX", 0f, 100f, 35f, "%", 0),
                k("FDBK", 0f, 60f, 14f, "%", 0)
            ),
            meterStyle = ProRackMeterStyle.STEREO_ARC,
            theme = ProRackTheme(0xFF3B1F5C, 0xFF1D0D30, 0xFF563082, 0xFF2B1544, 0xFFC084FC, 0xFFD946EF, 0xFF1A1026, 0xFF160B24),
            presets = listOf(
                ProRackState("80s Vocal Lush", 0.85f, 48f, 90f, 7200f, 35f, 14f, mode = 1, flag0 = true, flag1 = false),
                ProRackState("Dream Ensemble", 0.55f, 62f, 100f, 6000f, 48f, 22f, mode = 2, flag0 = true, flag1 = true),
                ProRackState("Subtle Width", 1.15f, 28f, 80f, 8500f, 22f, 8f, mode = 0, flag0 = true, flag1 = false),
                ProRackState("Wide Guitar", 0.72f, 55f, 100f, 5500f, 42f, 18f, mode = 1, flag0 = true, flag1 = true)
            )
        ),
        // 15. KOBIR FLANGER (Metallic crimson/chrome jet flanger)
        ProRackSpec(
            kind = ProRackKind.FLANGER,
            pluginType = DawPluginType.KOBIR_FLANGER_JET,
            brandTitle = "FLANGER",
            subtitle = "THRU-ZERO STEREO JET",
            modeLabel = "STYLE",
            modes = listOf("JET", "TAPE", "LIGHT"),
            flag0Label = "THRU-0",
            flag1Label = "WARM LP",
            knobs = listOf(
                k("RATE", 0.05f, 4f, 0.35f, "Hz", 2),
                k("DEPTH", 0f, 100f, 62f, "%", 0),
                k("MANUAL", 0.5f, 8f, 2.6f, "ms", 1),
                k("FDBK", -85f, 85f, 48f, "%", 0),
                k("MIX", 0f, 100f, 38f, "%", 0),
                k("WIDTH", 0f, 100f, 85f, "%", 0)
            ),
            meterStyle = ProRackMeterStyle.STEREO_ARC,
            theme = ProRackTheme(0xFF4C1420, 0xFF21080E, 0xFF6B1E2E, 0xFF340D15, 0xFFFB7185, 0xFFF43F5E, 0xFF1F0A0F, 0xFF19070B),
            presets = listOf(
                ProRackState("Classic Sweep", 0.35f, 62f, 2.6f, 48f, 38f, 85f, mode = 0, flag0 = false, flag1 = true),
                ProRackState("Jet Engine", 0.22f, 85f, 2.0f, 76f, 52f, 95f, mode = 0, flag0 = true, flag1 = false),
                ProRackState("Tape Flange", 0.18f, 45f, 3.8f, -35f, 32f, 80f, mode = 1, flag0 = true, flag1 = true),
                ProRackState("Airy Motion", 0.65f, 32f, 4.5f, 20f, 24f, 90f, mode = 2, flag0 = false, flag1 = true)
            )
        ),
        // 16. KOBIR PHASER-74 (Burnt-orange/black vintage 6-stage phaser)
        ProRackSpec(
            kind = ProRackKind.PHASER_74,
            pluginType = DawPluginType.KOBIR_PHASER_74,
            brandTitle = "PHASER-74",
            subtitle = "6-STAGE ANALOG PHASER",
            modeLabel = "STAGES",
            modes = listOf("2-STG", "4-STG", "6-STG"),
            flag0Label = "VINTAGE",
            flag1Label = "INVERT R",
            knobs = listOf(
                k("RATE", 0.05f, 5f, 0.48f, "Hz", 2),
                k("DEPTH", 0f, 100f, 65f, "%", 0),
                k("CENTER", 250f, 4000f, 1100f, "Hz", 0),
                k("RESON", 0f, 85f, 42f, "%", 0),
                k("MIX", 0f, 100f, 45f, "%", 0),
                k("WIDTH", 0f, 100f, 90f, "%", 0)
            ),
            meterStyle = ProRackMeterStyle.STEREO_ARC,
            theme = ProRackTheme(0xFF6B2D0F, 0xFF2B1105, 0xFF8C3B14, 0xFF471E09, 0xFFFDBA74, 0xFFFB923C, 0xFF1A0D07, 0xFF1A0B05),
            presets = listOf(
                ProRackState("Warm Swirl", 0.48f, 65f, 1100f, 42f, 45f, 90f, mode = 1, flag0 = true, flag1 = true),
                ProRackState("Deep 6-Stage", 0.25f, 82f, 900f, 62f, 55f, 100f, mode = 2, flag0 = true, flag1 = true),
                ProRackState("Gentle Vocal", 0.75f, 38f, 1600f, 22f, 28f, 75f, mode = 0, flag0 = true, flag1 = false),
                ProRackState("Funk Pulse", 1.85f, 75f, 1400f, 54f, 50f, 85f, mode = 1, flag0 = false, flag1 = true)
            )
        ),
        // 17. KOBIR TAPE-J37 (Warm walnut/cream magnetic tape saturator)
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
        ),
        // 18. KOBIR EXCITER (Brushed copper/obsidian harmonic exciter)
        ProRackSpec(
            kind = ProRackKind.EXCITER,
            pluginType = DawPluginType.KOBIR_EXCITER_AURAL,
            brandTitle = "EXCITER",
            subtitle = "AURAL HARMONIC ENHANCER",
            modeLabel = "COLOR",
            modes = listOf("AIR", "TUBE", "CRISP"),
            flag0Label = "DYNAMIC",
            flag1Label = "SOFT LIM",
            knobs = listOf(
                k("DRIVE", 0f, 100f, 38f, "%", 0),
                k("FREQ", 1500f, 10000f, 3800f, "Hz", 0),
                k("EVEN", 0f, 100f, 55f, "%", 0),
                k("ODD", 0f, 100f, 28f, "%", 0),
                k("MIX", 0f, 100f, 32f, "%", 0),
                k("OUTPUT", -12f, 12f, 0f, "dB", 1)
            ),
            meterStyle = ProRackMeterStyle.EQ_CURVE,
            theme = ProRackTheme(0xFF36241B, 0xFF18100C, 0xFF543728, 0xFF281912, 0xFFEA580C, 0xFFFB923C, 0xFF1C130F, 0xFF160E0A),
            presets = listOf(
                ProRackState("Vocal Sparkle", 38f, 3800f, 55f, 28f, 32f, 0f, mode = 0, flag0 = true, flag1 = true),
                ProRackState("Tube Presence", 48f, 2600f, 75f, 20f, 38f, -0.5f, mode = 1, flag0 = true, flag1 = true),
                ProRackState("Airy Master", 26f, 6500f, 45f, 18f, 22f, 0f, mode = 0, flag0 = true, flag1 = true),
                ProRackState("Crisp Dialogue", 44f, 3200f, 35f, 45f, 30f, -0.5f, mode = 2, flag0 = true, flag1 = true)
            )
        ),
        // 19. KOBIR IMAGER-MS (Graphite/emerald stereo field mastering controller)
        ProRackSpec(
            kind = ProRackKind.IMAGER_MS,
            pluginType = DawPluginType.KOBIR_STEREO_IMAGER,
            brandTitle = "IMAGER-MS",
            subtitle = "MID/SIDE STEREO FIELD",
            modeLabel = "MODE",
            modes = listOf("CLEAN", "WIDE", "FOCUS"),
            flag0Label = "MONO CHK",
            flag1Label = "SAFE PHASE",
            knobs = listOf(
                k("WIDTH", 0f, 200f, 118f, "%", 0),
                k("MONO BASS", 40f, 300f, 120f, "Hz", 0),
                k("MID", -6f, 6f, 0f, "dB", 1),
                k("SIDE", -6f, 6f, 0.8f, "dB", 1),
                k("BALANCE", -50f, 50f, 0f, "%", 0),
                k("OUTPUT", -6f, 6f, 0f, "dB", 1)
            ),
            meterStyle = ProRackMeterStyle.STEREO_ARC,
            theme = ProRackTheme(0xFF1A2826, 0xFF0C1413, 0xFF273D3A, 0xFF14211F, 0xFF34D399, 0xFF10B981, 0xFF0F1716, 0xFF081412),
            presets = listOf(
                ProRackState("Mastering Wide", 118f, 120f, 0f, 0.8f, 0f, 0f, mode = 0, flag0 = false, flag1 = true),
                ProRackState("Super Stereo", 152f, 160f, -0.5f, 2.0f, 0f, -0.5f, mode = 1, flag0 = false, flag1 = true),
                ProRackState("Tight Center Vocal", 72f, 140f, 1.5f, -1.5f, 0f, 0f, mode = 2, flag0 = false, flag1 = true),
                ProRackState("Mono Safe Club", 125f, 210f, 0.5f, 0.5f, 0f, 0f, mode = 0, flag0 = false, flag1 = true)
            )
        ),
        // 20. KOBIR VOCAL RIDER (Sky-blue/silver automatic vocal fader rider)
        ProRackSpec(
            kind = ProRackKind.VOCAL_RIDER,
            pluginType = DawPluginType.KOBIR_VOCAL_RIDER,
            brandTitle = "VOCAL RIDER",
            subtitle = "AUTO LEVEL CONTROLLER",
            modeLabel = "SPEED",
            modes = listOf("FAST", "NORMAL", "SLOW"),
            flag0Label = "BREATH HOLD",
            flag1Label = "SOFT LIM",
            knobs = listOf(
                k("TARGET", -30f, -6f, -16f, "dB", 1),
                k("RANGE", 3f, 18f, 8f, "dB", 1),
                k("OUTPUT", -12f, 12f, 0f, "dB", 1),
                k("SENS", 0f, 100f, 65f, "%", 0),
                k("MIX", 0f, 100f, 100f, "%", 0),
                k("FLOOR", -60f, -24f, -44f, "dB", 0)
            ),
            meterStyle = ProRackMeterStyle.DUAL_VU_GR,
            theme = ProRackTheme(0xFFC9DFEC, 0xFF9BBCCF, 0xFFE3F0F7, 0xFFB8D2E2, 0xFF0284C7, 0xFF0369A1, 0xFF1E293B, 0xFF0F2633, textDark = true),
            presets = listOf(
                ProRackState("Lead Vocal Ride", -16f, 8f, 0f, 65f, 100f, -44f, mode = 1, flag0 = true, flag1 = true),
                ProRackState("Audio Story Even", -18f, 10f, 1f, 75f, 100f, -46f, mode = 2, flag0 = true, flag1 = true),
                ProRackState("Fast Rap Ride", -14f, 9f, -0.5f, 80f, 100f, -40f, mode = 0, flag0 = true, flag1 = true),
                ProRackState("Gentle Level", -18f, 5f, 0f, 45f, 80f, -48f, mode = 2, flag0 = true, flag1 = false)
            )
        )
    )

    private val byType: Map<DawPluginType, ProRackSpec> = specs.associateBy { it.pluginType }
    private val byKind: Map<ProRackKind, ProRackSpec> = specs.associateBy { it.kind }

    fun specFor(type: DawPluginType): ProRackSpec? = byType[type]
    fun specFor(kind: ProRackKind): ProRackSpec = byKind[kind] ?: specs.first()
    fun isProRack(type: DawPluginType): Boolean = byType.containsKey(type)
}
