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
    LOGIC_PRO("Logic Pro", "LOGIC"),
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
    val timelineLaneAlt: Color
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

fun paletteForTheme(mode: DawThemeMode): DawThemePalette = when (mode) {
    DawThemeMode.LOGIC_PRO -> LogicProPalette
    DawThemeMode.MIDNIGHT_GOLD -> MidnightGoldPalette
    DawThemeMode.NEVE_PLATINUM -> NevePlatinumPalette
}

val LocalDawTheme = compositionLocalOf { LogicProPalette }

/**
 * Global DAW theme switcher so Timeline, Mixer, FX Channel, Mastering, and App Shell stay in sync instantly.
 */
object DawThemeStore {
    private val _mode = MutableStateFlow(DawThemeMode.LOGIC_PRO)
    val mode: StateFlow<DawThemeMode> = _mode.asStateFlow()

    fun setTheme(mode: DawThemeMode) {
        _mode.value = mode
    }

    fun cycleTheme() {
        val entries = DawThemeMode.entries
        _mode.value = entries[(entries.indexOf(_mode.value) + 1) % entries.size]
    }
}
