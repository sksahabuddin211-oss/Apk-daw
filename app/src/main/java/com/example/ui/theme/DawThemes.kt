package com.example.ui.theme

import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.graphics.Color
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Selectable full-DAW visual themes for Kobir Studio.
 * Default: authentic Logic Pro matte charcoal & electric blue workstation palette.
 */
enum class DawThemeMode(val label: String, val shortBadge: String) {
    BRUSHED_SILVER("Silver Studio", "SILVER"),
    LOGIC_PRO("Logic Pro", "LOGIC"),
    OLED_PROQ("OLED Pro-Q", "OLED"),
    ABLETON_EMBER("Ableton Ember", "EMBER"),
    WAVES_OBSIDIAN("Waves Obsidian", "WAVES"),
    UAD_AMBER("UAD Console", "UAD"),
    MIDNIGHT_GOLD("Midnight Gold", "GOLD"),
    NEVE_PLATINUM("Neve Platinum", "NEVE")
}

data class DawThemePalette(
    val mode: DawThemeMode,
    val bgVoid: Color,
    val bgCharcoal: Color,
    val rackWell: Color,
    val panelDark: Color,
    val panelMid: Color,
    val panelLight: Color,
    val headerTop: Color,
    val headerBottom: Color,
    val border: Color,
    val borderSoft: Color,
    val textBright: Color,
    val textMid: Color,
    val textDim: Color,
    val accent: Color,
    val accentSoft: Color,
    val accentDim: Color,
    val meterGood: Color,
    val meterWarn: Color,
    val meterClip: Color,
    val navBarBg: Color,
    val timelineLaneAlt: Color,
    val isLightChrome: Boolean = false
)

/**
 * Brushed Silver Aluminum Hardware Theme matching the user's exact reference screenshots:
 * - Anodized brushed-silver chrome top/bottom bars, track headers, and mixer strips
 * - Dark charcoal recessed LCD displays, transport buttons, AUX REV (purple), and AUX DLY (blue)
 * - Electric blue active clips with crisp white waveforms and tactile hardware buttons
 */
val BrushedSilverPalette = DawThemePalette(
    mode = DawThemeMode.BRUSHED_SILVER,
    bgVoid = Color(0xFF1A1E24),
    bgCharcoal = Color(0xFF565B63),
    rackWell = Color(0xFF181C22),
    panelDark = Color(0xFFB4BAC2),
    panelMid = Color(0xFFC8CDD4),
    panelLight = Color(0xFFDCE0E6),
    headerTop = Color(0xFFE4E7EC),
    headerBottom = Color(0xFFA6ADB7),
    border = Color(0xFF6B727E),
    borderSoft = Color(0xFF9098A4),
    textBright = Color(0xFF12161C),
    textMid = Color(0xFF28303B),
    textDim = Color(0xFF505966),
    accent = Color(0xFF0A74DA),
    accentSoft = Color(0xFF56ADFF),
    accentDim = Color(0xFFD4E6FA),
    meterGood = Color(0xFF26C948),
    meterWarn = Color(0xFFF5B700),
    meterClip = Color(0xFFE53935),
    navBarBg = Color(0xFFC0C5CD),
    timelineLaneAlt = Color(0xFFB5BAC1),
    isLightChrome = true
)

/**
 * Authentic Logic Pro X / Pro Studio Theme:
 * Matte anodized graphite background, subtle brushed gray inspector/channel strips,
 * crisp Apple Pro blue + soft teal LCD highlights, muted amber selection lines, and hairline borders.
 */
val LogicProPalette = DawThemePalette(
    mode = DawThemeMode.LOGIC_PRO,
    bgVoid = Color(0xFF1A1A1D),
    bgCharcoal = Color(0xFF232327),
    rackWell = Color(0xFF14171C),
    panelDark = Color(0xFF2D2D32),
    panelMid = Color(0xFF36363C),
    panelLight = Color(0xFF424249),
    headerTop = Color(0xFF44444B),
    headerBottom = Color(0xFF2B2B30),
    border = Color(0xFF52545C),
    borderSoft = Color(0xFF393B42),
    textBright = Color(0xFFF2F4F7),
    textMid = Color(0xFFC8CCD4),
    textDim = Color(0xFF8B909A),
    accent = Color(0xFF0A84FF),
    accentSoft = Color(0xFF64B5FF),
    accentDim = Color(0xFF163A5F),
    meterGood = Color(0xFF30D158),
    meterWarn = Color(0xFFFFD60A),
    meterClip = Color(0xFFFF453A),
    navBarBg = Color(0xFF202024),
    timelineLaneAlt = Color(0xFF1E1F23)
)

/**
 * Luxury Mastering Suite Theme: Deep Velvet Obsidian + Champagne Gold + Warm Ivory.
 */
val MidnightGoldPalette = DawThemePalette(
    mode = DawThemeMode.MIDNIGHT_GOLD,
    bgVoid = Color(0xFF0A0A0D),
    bgCharcoal = Color(0xFF121318),
    rackWell = Color(0xFF0E0F14),
    panelDark = Color(0xFF1B1C23),
    panelMid = Color(0xFF24252E),
    panelLight = Color(0xFF302E29),
    headerTop = Color(0xFF312C22),
    headerBottom = Color(0xFF141310),
    border = Color(0xFF6B5833),
    borderSoft = Color(0xFF423824),
    textBright = Color(0xFFFFF6E0),
    textMid = Color(0xFFD9C7A3),
    textDim = Color(0xFF9C8D70),
    accent = Color(0xFFEAB33D),
    accentSoft = Color(0xFFFFDC80),
    accentDim = Color(0xFF473510),
    meterGood = Color(0xFF4CD964),
    meterWarn = Color(0xFFFFC145),
    meterClip = Color(0xFFFF453A),
    navBarBg = Color(0xFF12110E),
    timelineLaneAlt = Color(0xFF141311)
)

/**
 * Classic British Console Theme: Brushed Blue-Slate Steel + Neve Sapphire Blue + Glacier Silver.
 */
val NevePlatinumPalette = DawThemePalette(
    mode = DawThemeMode.NEVE_PLATINUM,
    bgVoid = Color(0xFF0D141F),
    bgCharcoal = Color(0xFF141F2E),
    rackWell = Color(0xFF0E1724),
    panelDark = Color(0xFF1B283B),
    panelMid = Color(0xFF25364F),
    panelLight = Color(0xFF324663),
    headerTop = Color(0xFF3A4F6E),
    headerBottom = Color(0xFF172233),
    border = Color(0xFF537096),
    borderSoft = Color(0xFF324763),
    textBright = Color(0xFFEEF5FF),
    textMid = Color(0xFFC2D4EB),
    textDim = Color(0xFF819BB8),
    accent = Color(0xFF4DA3FF),
    accentSoft = Color(0xFF99CCFF),
    accentDim = Color(0xFF15375C),
    meterGood = Color(0xFF3CE088),
    meterWarn = Color(0xFFFFCE47),
    meterClip = Color(0xFFFF4E45),
    navBarBg = Color(0xFF121C2A),
    timelineLaneAlt = Color(0xFF121B29)
)

/**
 * Research-Backed OLED Pro-Q Theme: True OLED black void, crisp studio slate canvas,
 * glowing FabFilter cyan active controls, emerald DSP meters, and wireframe dividers.
 */
val OledProQPalette = DawThemePalette(
    mode = DawThemeMode.OLED_PROQ,
    bgVoid = Color(0xFF090A0F),
    bgCharcoal = Color(0xFF12151C),
    rackWell = Color(0xFF0B0D12),
    panelDark = Color(0xFF171B24),
    panelMid = Color(0xFF1A1E29),
    panelLight = Color(0xFF232938),
    headerTop = Color(0xFF1E2432),
    headerBottom = Color(0xFF11141C),
    border = Color(0xFF2A3042),
    borderSoft = Color(0xFF1F2433),
    textBright = Color(0xFFE2E6EE),
    textMid = Color(0xFFB3BCCF),
    textDim = Color(0xFF7C859E),
    accent = Color(0xFF00E5FF),
    accentSoft = Color(0xFF66F0FF),
    accentDim = Color(0xFF0A3A47),
    meterGood = Color(0xFF10B981),
    meterWarn = Color(0xFFFF7A00),
    meterClip = Color(0xFFFF3366),
    navBarBg = Color(0xFF0D0F16),
    timelineLaneAlt = Color(0xFF151922)
)

/**
 * Industrial Ableton Ember Theme: Matte dark graphite workspace with warm sunset amber
 * and violet modulation accents designed for zero eye strain during long mix sessions.
 */
val AbletonEmberPalette = DawThemePalette(
    mode = DawThemeMode.ABLETON_EMBER,
    bgVoid = Color(0xFF111216),
    bgCharcoal = Color(0xFF181A1F),
    rackWell = Color(0xFF121418),
    panelDark = Color(0xFF1E2026),
    panelMid = Color(0xFF262932),
    panelLight = Color(0xFF313540),
    headerTop = Color(0xFF2C2926),
    headerBottom = Color(0xFF191A1F),
    border = Color(0xFF3D3F49),
    borderSoft = Color(0xFF2A2C34),
    textBright = Color(0xFFF0F1F5),
    textMid = Color(0xFFC4C7D1),
    textDim = Color(0xFF838896),
    accent = Color(0xFFFF7A00),
    accentSoft = Color(0xFFFFAD5C),
    accentDim = Color(0xFF4A2708),
    meterGood = Color(0xFF10B981),
    meterWarn = Color(0xFFFBBF24),
    meterClip = Color(0xFFFF3366),
    navBarBg = Color(0xFF14151A),
    timelineLaneAlt = Color(0xFF1B1D23)
)

/**
 * Waves Obsidian Theme: Matte brushed gunmetal with crisp electric indigo & champagne LED highlights.
 */
val WavesObsidianPalette = DawThemePalette(
    mode = DawThemeMode.WAVES_OBSIDIAN,
    bgVoid = Color(0xFF0A0C12),
    bgCharcoal = Color(0xFF131620),
    rackWell = Color(0xFF0E1018),
    panelDark = Color(0xFF1A1E2B),
    panelMid = Color(0xFF232838),
    panelLight = Color(0xFF2F3549),
    headerTop = Color(0xFF2B3145),
    headerBottom = Color(0xFF151822),
    border = Color(0xFF424B66),
    borderSoft = Color(0xFF2B3246),
    textBright = Color(0xFFF1F5FF),
    textMid = Color(0xFFC4CBE0),
    textDim = Color(0xFF838CA8),
    accent = Color(0xFF6366F1),
    accentSoft = Color(0xFFA5B4FC),
    accentDim = Color(0xFF242654),
    meterGood = Color(0xFF22C55E),
    meterWarn = Color(0xFFEAB308),
    meterClip = Color(0xFFEF4444),
    navBarBg = Color(0xFF10131B),
    timelineLaneAlt = Color(0xFF151924)
)

/**
 * UAD Console Theme: Brushed analog charcoal faceplate with classic warm VU amber & crimson peak lamps.
 */
val UadAmberPalette = DawThemePalette(
    mode = DawThemeMode.UAD_AMBER,
    bgVoid = Color(0xFF0E0D0C),
    bgCharcoal = Color(0xFF181614),
    rackWell = Color(0xFF12100E),
    panelDark = Color(0xFF211E1B),
    panelMid = Color(0xFF2B2723),
    panelLight = Color(0xFF38332E),
    headerTop = Color(0xFF352E28),
    headerBottom = Color(0xFF1A1714),
    border = Color(0xFF594D42),
    borderSoft = Color(0xFF3A322B),
    textBright = Color(0xFFFFF4E6),
    textMid = Color(0xFFD6C7B5),
    textDim = Color(0xFF998A7A),
    accent = Color(0xFFF59E0B),
    accentSoft = Color(0xFFFCD34D),
    accentDim = Color(0xFF4A3107),
    meterGood = Color(0xFF34D399),
    meterWarn = Color(0xFFFB923C),
    meterClip = Color(0xFFF43F5E),
    navBarBg = Color(0xFF141210),
    timelineLaneAlt = Color(0xFF1B1815)
)

fun paletteForTheme(mode: DawThemeMode): DawThemePalette = when (mode) {
    DawThemeMode.BRUSHED_SILVER -> BrushedSilverPalette
    DawThemeMode.LOGIC_PRO -> LogicProPalette
    DawThemeMode.OLED_PROQ -> OledProQPalette
    DawThemeMode.ABLETON_EMBER -> AbletonEmberPalette
    DawThemeMode.WAVES_OBSIDIAN -> WavesObsidianPalette
    DawThemeMode.UAD_AMBER -> UadAmberPalette
    DawThemeMode.MIDNIGHT_GOLD -> MidnightGoldPalette
    DawThemeMode.NEVE_PLATINUM -> NevePlatinumPalette
}

val LocalDawTheme = compositionLocalOf { BrushedSilverPalette }

/**
 * Global DAW theme switcher so Timeline, Mixer, FX Channel, Mastering, and App Shell stay in sync instantly.
 */
object DawThemeStore {
    private val _mode = MutableStateFlow(DawThemeMode.BRUSHED_SILVER)
    val mode: StateFlow<DawThemeMode> = _mode.asStateFlow()

    fun setTheme(mode: DawThemeMode) {
        _mode.value = mode
    }

    fun cycleTheme() {
        val entries = DawThemeMode.entries
        _mode.value = entries[(entries.indexOf(_mode.value) + 1) % entries.size]
    }
}
