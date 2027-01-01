package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.VolumeOff
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.audio.DawBus
import com.example.audio.DawFxPlugin
import com.example.audio.DawLatencyMode
import com.example.audio.DawMasterFx
import com.example.audio.DawPluginType
import com.example.audio.KobirProRackCatalog
import com.example.audio.KobirReverbMode
import com.example.audio.VocalChainPreset
import com.example.ui.MultitrackDawController
import com.example.ui.components.AePluginPickerDialog
import com.example.ui.components.CompactPill
import com.example.ui.components.KobirClarityAiFace
import com.example.ui.components.KobirCla2aFace
import com.example.ui.components.KobirProC2Face
import com.example.ui.components.KobirFreshAirFace
import com.example.ui.components.KobirHDelayFace
import com.example.ui.components.KobirMasterLevelFace
import com.example.ui.components.KobirProDsFace
import com.example.ui.components.KobirProQFace
import com.example.ui.components.KobirProRackFace
import com.example.ui.components.KobirVintageVerbFace
import com.example.ui.components.RotaryKnob
import com.example.ui.components.formatAemClock
import com.example.ui.theme.DawThemeStore
import com.example.ui.theme.LedGreenSafe
import com.example.ui.theme.LedRecordRed
import com.example.ui.theme.LocalDawTheme
import com.example.ui.theme.MonoFontFamily
import kotlin.math.roundToInt

private val AeGoldLine = Color(0xFFDDA14A)

private fun vocalPluginAccent(type: DawPluginType): Color = when (type) {
    DawPluginType.KOBIR_PRO_Q -> Color(0xFFF5B638)
    DawPluginType.KOBIR_PRO_DS -> Color(0xFFA3E635)
    DawPluginType.KOBIR_CLARITY_AI -> Color(0xFFD946EF)
    DawPluginType.KOBIR_FRESH_AIR -> Color(0xFF2DD4BF)
    DawPluginType.KOBIR_VINTAGE_VERB -> Color(0xFFF97316)
    DawPluginType.KOBIR_H_DELAY -> Color(0xFFFACC15)
    DawPluginType.KOBIR_CLA_2A -> Color(0xFFEF4444)
    DawPluginType.KOBIR_PRO_C2 -> Color(0xFF00E676)
    DawPluginType.KOBIR_MASTER_LEVEL -> Color(0xFF4ADE80)
    else -> Color(KobirProRackCatalog.specFor(type)?.theme?.accentArgb ?: 0xFF38BDF8L)
}

/**
 * Landscape Audio Evolution–style 10-Slot FX Channel with dedicated ZERO-SCROLL Full-Screen Plugin View:
 *
 * 1) FX Rack Overview (default):
 *    - Left vertical transport & track rail (Back, Track, Latency, RTZ/Play/Stop/Aux, Green LCD Clock)
 *    - Top toolbar (Track Switcher, AUX BUS, MASTERING, Theme)
 *    - Spacious centered 10-slot wired serial chain (IN -> [1..5] / [6..10] -> OUT)
 *    - Tap empty slot -> two-column Categories + Search Effects Picker -> inserts & opens FULL-SCREEN
 *    - Tap filled slot -> immediately opens that plugin FULL-SCREEN
 *
 * 2) Full-Screen Plugin Editor:
 *    - NO left rail, NO bottom 10-slot chain!
 *    - Ultra-slim 36.dp top strip (← Slots, Slot Badge, Prev/Next arrows, Play/Stop, Active/Bypass, Change, Remove)
 *    - Remaining full screen dedicated exclusively to that ONE plugin (wide landscape layout, zero scrolling!)
 */
@Composable
fun DawPluginsScreen(daw: MultitrackDawController) {
    val tracks by daw.tracks.collectAsStateWithLifecycle()
    val buses by daw.buses.collectAsStateWithLifecycle()
    val selectedTrackId by daw.selectedTrackId.collectAsStateWithLifecycle()
    val selectedBusId by daw.selectedBusId.collectAsStateWithLifecycle()
    val focusedPluginId by daw.focusedPluginId.collectAsStateWithLifecycle()
    val masterFx by daw.masterFx.collectAsStateWithLifecycle()
    val lastUsed by daw.lastUsedPlugins.collectAsStateWithLifecycle()
    val isPlaying by daw.engine.isPlaying.collectAsStateWithLifecycle()
    val positionMs by daw.engine.positionMs.collectAsStateWithLifecycle()
    val latencyMode by daw.engine.latencyMode.collectAsStateWithLifecycle()

    val theme = LocalDawTheme.current
    var pickerSlotIndex by remember { mutableStateOf<Int?>(null) }
    var showMasterBus by remember { mutableStateOf(false) }
    var editingBus by remember { mutableStateOf(selectedBusId != null && selectedTrackId == null) }
    var fullscreenOpen by remember(focusedPluginId) { mutableStateOf(focusedPluginId != null) }

    val selectedTrack = tracks.firstOrNull { it.id == selectedTrackId } ?: tracks.firstOrNull()
    val selectedBus: DawBus? = buses.firstOrNull { it.id == selectedBusId } ?: buses.firstOrNull()
    val activeBus = editingBus && selectedBus != null
    val activeLabel = if (activeBus) selectedBus!!.name else selectedTrack?.name ?: "NO TRACK"
    val slots = when {
        activeBus -> selectedBus!!.fxSlotsArray()
        selectedTrack != null -> selectedTrack.fxSlotsArray()
        else -> List(10) { null }
    }
    val filledSlotIndices = remember(slots) { slots.mapIndexedNotNull { i, p -> if (p != null) i else null } }
    val focusedPlugin: DawFxPlugin? = remember(slots, focusedPluginId) {
        if (focusedPluginId != null) slots.firstOrNull { it?.id == focusedPluginId }
        else null
    }
    val focusedSlotIdx = slots.indexOfFirst { it?.id != null && it.id == focusedPlugin?.id }

    BackHandler {
        when {
            pickerSlotIndex != null -> pickerSlotIndex = null
            fullscreenOpen -> {
                fullscreenOpen = false
                showMasterBus = false
            }
            showMasterBus -> showMasterBus = false
            else -> daw.closeOverlay()
        }
    }

    if (fullscreenOpen && (showMasterBus || ((activeBus || selectedTrack != null) && focusedPlugin != null))) {
        // =========================================================================
        // MODE 2: FULL-SCREEN ZERO-SCROLL PLUGIN EDITOR (Only this plugin fills screen)
        // =========================================================================
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xFF0A0A0D))
        ) {
            // Ultra-slim 36.dp top strip
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(36.dp)
                    .background(Brush.verticalGradient(listOf(Color(0xFF28282D), Color(0xFF1A1A1F))))
                    .border(0.8.dp, Color(0xFF3E3E46))
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                // Back to 10-slot rack
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .background(Color(0xFF332D22))
                        .border(0.9.dp, AeGoldLine.copy(alpha = 0.85f), RoundedCornerShape(4.dp))
                        .clickable {
                            fullscreenOpen = false
                            showMasterBus = false
                        }
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                        .testTag("plugin_fs_back_btn"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back to Slots", tint = AeGoldLine, modifier = Modifier.size(14.dp))
                    Text("SLOTS", fontFamily = MonoFontFamily, fontSize = 9.sp, fontWeight = FontWeight.Bold, color = AeGoldLine)
                }

                if (showMasterBus) {
                    Text(
                        text = "AUX REVERB / DELAY BUS",
                        fontFamily = MonoFontFamily,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = theme.textBright,
                        letterSpacing = 0.8.sp
                    )
                } else if (focusedPlugin != null && (activeBus || selectedTrack != null)) {
                    val accent = vocalPluginAccent(focusedPlugin.type)
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(accent.copy(alpha = 0.16f))
                            .border(0.8.dp, accent.copy(alpha = 0.7f), RoundedCornerShape(4.dp))
                            .padding(horizontal = 7.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = "${activeLabel.take(8)} S${focusedSlotIdx + 1} • ${focusedPlugin.type.shortCode.uppercase()}",
                            fontFamily = MonoFontFamily,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            color = accent
                        )
                    }

                    if (filledSlotIndices.size > 1) {
                        val posInFilled = filledSlotIndices.indexOf(focusedSlotIdx).coerceAtLeast(0)
                        FsIconKey(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, "Prev Plugin", theme.textBright) {
                            val prevIdx = filledSlotIndices[(posInFilled - 1 + filledSlotIndices.size) % filledSlotIndices.size]
                            daw.focusPlugin(slots[prevIdx]?.id)
                        }
                        FsIconKey(Icons.AutoMirrored.Rounded.KeyboardArrowRight, "Next Plugin", theme.textBright) {
                            val nextIdx = filledSlotIndices[(posInFilled + 1) % filledSlotIndices.size]
                            daw.focusPlugin(slots[nextIdx]?.id)
                        }
                    }

                    AeToolBtn(
                        icon = if (focusedPlugin.enabled) Icons.Rounded.VolumeUp else Icons.Rounded.VolumeOff,
                        label = if (focusedPlugin.enabled) "Active" else "Muted",
                        tint = if (focusedPlugin.enabled) LedGreenSafe else LedRecordRed
                    ) {
                        if (activeBus) daw.toggleBusPluginEnabled(selectedBus!!.id, focusedPlugin.id)
                        else daw.togglePluginEnabled(selectedTrack!!.id, focusedPlugin.id)
                    }

                    AeToolBtn(Icons.Rounded.SwapHoriz, "Change", theme.accentSoft) {
                        if (focusedSlotIdx >= 0) pickerSlotIndex = focusedSlotIdx
                    }

                    AeToolBtn(Icons.Rounded.Close, "Remove", AeGoldLine) {
                        if (activeBus) daw.removePluginFromBus(selectedBus!!.id, focusedPlugin.id)
                        else daw.removePluginFromTrack(selectedTrack!!.id, focusedPlugin.id)
                        fullscreenOpen = false
                    }
                }

                Spacer(modifier = Modifier.width(4.dp))

                // Quick audition Play/Stop inside full-screen plugin
                FsIconKey(
                    icon = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    desc = "Play/Pause",
                    tint = LedGreenSafe,
                    activeBorder = isPlaying
                ) { daw.engine.togglePlay() }

                FsIconKey(Icons.Rounded.Stop, "Stop", AeGoldLine) {
                    daw.engine.stop()
                }

                Text(
                    text = formatAemClock(positionMs),
                    fontFamily = MonoFontFamily,
                    fontSize = 9.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF5BF56D),
                    modifier = Modifier
                        .clip(RoundedCornerShape(3.dp))
                        .background(Color(0xFF0A140C))
                        .border(0.7.dp, Color(0xFF2E5434), RoundedCornerShape(3.dp))
                        .padding(horizontal = 6.dp, vertical = 3.dp)
                )
            }

            // FULL-SCREEN PLUGIN BODY — ZERO SCROLL!
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp, vertical = 4.dp),
                contentAlignment = Alignment.Center
            ) {
                if (showMasterBus) {
                    MasterBusInlinePanel(
                        masterFx = masterFx,
                        onUpdateMasterFx = { fn -> daw.setMasterFx(fn) }
                    )
                } else if (focusedPlugin != null && (activeBus || selectedTrack != null)) {
                    when (focusedPlugin.type) {
                        DawPluginType.KOBIR_PRO_Q -> KobirProQFace(pluginId = focusedPlugin.id)
                        DawPluginType.KOBIR_PRO_DS -> KobirProDsFace(pluginId = focusedPlugin.id)
                        DawPluginType.KOBIR_CLARITY_AI -> KobirClarityAiFace(pluginId = focusedPlugin.id)
                        DawPluginType.KOBIR_FRESH_AIR -> KobirFreshAirFace(pluginId = focusedPlugin.id)
                        DawPluginType.KOBIR_VINTAGE_VERB -> KobirVintageVerbFace(pluginId = focusedPlugin.id)
                        DawPluginType.KOBIR_H_DELAY -> KobirHDelayFace(pluginId = focusedPlugin.id)
                        DawPluginType.KOBIR_CLA_2A -> KobirCla2aFace(pluginId = focusedPlugin.id)
                        DawPluginType.KOBIR_PRO_C2 -> KobirProC2Face(pluginId = focusedPlugin.id)
                        DawPluginType.KOBIR_MASTER_LEVEL -> KobirMasterLevelFace(pluginId = focusedPlugin.id)
                        else -> KobirProRackFace(pluginId = focusedPlugin.id, pluginType = focusedPlugin.type)
                    }
                }
            }
        }
    } else {
        // =========================================================================
        // MODE 1: SPACIOUS 10-SLOT FX CHANNEL RACK OVERVIEW
        // =========================================================================
        Row(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xFF141416))
        ) {
            // LEFT VERTICAL TRANSPORT & TRACK RAIL
            Column(
                modifier = Modifier
                    .width(104.dp)
                    .fillMaxHeight()
                    .background(Color(0xFF212124))
                    .border(0.8.dp, theme.borderSoft)
                    .padding(horizontal = 6.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(4.dp))
                            .background(theme.panelDark)
                            .border(0.8.dp, theme.border, RoundedCornerShape(4.dp))
                            .clickable { daw.closeOverlay() }
                            .padding(horizontal = 6.dp, vertical = 6.dp)
                            .testTag("plugins_back_btn"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Timeline", tint = theme.textBright, modifier = Modifier.size(14.dp))
                        Text("DAW", fontFamily = MonoFontFamily, fontSize = 9.sp, fontWeight = FontWeight.Bold, color = theme.textBright)
                    }

                    Text(
                        text = activeLabel,
                        fontFamily = MonoFontFamily,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (activeBus) Color(0xFF38BDF8) else theme.textBright,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 2.dp)
                    )

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(4.dp))
                            .background(if (latencyMode == DawLatencyMode.ZERO_LIVE || latencyMode == DawLatencyMode.ULTRA_LOW) LedGreenSafe.copy(alpha = 0.16f) else theme.rackWell)
                            .border(0.8.dp, if (latencyMode == DawLatencyMode.ZERO_LIVE) LedGreenSafe else theme.borderSoft, RoundedCornerShape(4.dp))
                            .clickable {
                                val entries = DawLatencyMode.entries
                                daw.setLatencyMode(entries[(entries.indexOf(latencyMode) + 1) % entries.size])
                            }
                            .padding(vertical = 4.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "${latencyMode.approxMs}ms LOW",
                            fontFamily = MonoFontFamily,
                            fontSize = 8.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (latencyMode == DawLatencyMode.ZERO_LIVE || latencyMode == DawLatencyMode.ULTRA_LOW) LedGreenSafe else theme.accentSoft
                        )
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        AeTransportKey(Icons.Rounded.SkipPrevious, "RTZ", theme.textBright, Modifier.weight(1f)) {
                            daw.engine.seekToMs(0L)
                        }
                        AeTransportKey(
                            icon = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            desc = "Play",
                            tint = if (isPlaying) LedGreenSafe else LedGreenSafe.copy(alpha = 0.85f),
                            modifier = Modifier.weight(1f),
                            activeBorder = isPlaying
                        ) { daw.engine.togglePlay() }
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        AeTransportKey(Icons.Rounded.Stop, "Stop", AeGoldLine, Modifier.weight(1f)) {
                            daw.engine.stop()
                        }
                        AeTransportKey(Icons.Rounded.Tune, "Aux Bus", AeGoldLine, Modifier.weight(1f)) {
                            showMasterBus = true
                            fullscreenOpen = true
                        }
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(3.dp))
                            .background(Color(0xFF0A140C))
                            .border(0.8.dp, Color(0xFF2E5434), RoundedCornerShape(3.dp))
                            .padding(horizontal = 4.dp, vertical = 4.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = formatAemClock(positionMs),
                            fontFamily = MonoFontFamily,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF5BF56D),
                            maxLines = 1
                        )
                    }
                }
            }

            // RIGHT AREA: Top Toolbar + Full Spacious 10-Slot Wired FX Rack
            Column(modifier = Modifier.weight(1f).fillMaxHeight()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(42.dp)
                        .background(Brush.verticalGradient(listOf(Color(0xFF2E2A24), Color(0xFF1F1D1A))))
                        .border(0.8.dp, Color(0xFF474139))
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "FX SLOTS",
                        fontFamily = MonoFontFamily,
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = AeGoldLine,
                        letterSpacing = 1.sp
                    )
                    tracks.forEach { t ->
                        val active = !editingBus && t.id == selectedTrack?.id
                        CompactPill(t.name.take(12), true, if (active) AeGoldLine else theme.textDim) {
                            editingBus = false
                            daw.selectTrack(t.id)
                            val firstSlot = t.fxSlotsArray().firstOrNull { it != null }
                            daw.focusPlugin(firstSlot?.id)
                        }
                    }
                    buses.forEach { b ->
                        val active = editingBus && b.id == selectedBus?.id
                        CompactPill(b.name.take(10), true, if (active) Color(0xFF38BDF8) else Color(0xFF60A5FA).copy(alpha = 0.65f)) {
                            editingBus = true
                            daw.selectBus(b.id)
                            val firstSlot = b.fxSlotsArray().firstOrNull { it != null }
                            daw.focusPlugin(firstSlot?.id)
                        }
                    }
                    CompactPill("+ BUS", true, Color(0xFF4ADE80)) {
                        val created = daw.addBus()
                        if (created != null) {
                            editingBus = true
                            daw.focusPlugin(null)
                        }
                    }
                    CompactPill("AUX", true, Color(0xFF8E9AFF)) {
                        showMasterBus = true
                        fullscreenOpen = true
                    }
                    CompactPill("MSTR", true, Color(0xFFFFD066)) {
                        daw.openMasteringScreen()
                    }
                    CompactPill(theme.mode.shortBadge, true, theme.accentSoft) {
                        DawThemeStore.cycleTheme()
                    }
                }

                // Spacious 10-Slot Wired Chain Area
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .background(Brush.verticalGradient(listOf(Color(0xFF0E0E11), Color(0xFF151519))))
                        .padding(horizontal = 14.dp, vertical = 14.dp),
                    contentAlignment = Alignment.Center
                ) {
                    if (!activeBus && selectedTrack == null) {
                        Text(
                            text = "Add a track or tap + BUS to load flagship FX plugins",
                            fontFamily = MonoFontFamily,
                            fontSize = 11.sp,
                            color = theme.textDim
                        )
                    } else {
                        Column(
                            modifier = Modifier.fillMaxSize(),
                            verticalArrangement = Arrangement.SpaceEvenly
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "${activeLabel.uppercase()} • ${filledSlotIndices.size}/10",
                                    fontFamily = MonoFontFamily,
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (activeBus) Color(0xFF38BDF8) else theme.textMid,
                                    letterSpacing = 0.8.sp,
                                    modifier = Modifier.padding(end = 6.dp)
                                )
                                if (!activeBus && selectedTrack != null) {
                                    Text(
                                        text = "CHAIN:",
                                        fontFamily = MonoFontFamily,
                                        fontSize = 8.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = AeGoldLine
                                    )
                                    VocalChainPreset.entries.forEach { preset ->
                                        CompactPill(preset.label, true, theme.accentSoft) {
                                            daw.applyVocalChainPreset(selectedTrack.id, preset)
                                        }
                                    }
                                }
                                if (filledSlotIndices.isNotEmpty()) {
                                    CompactPill("CLEAR", true, LedRecordRed) {
                                        if (activeBus) daw.clearBusPlugins(selectedBus!!.id)
                                        else daw.clearTrackPlugins(selectedTrack!!.id)
                                    }
                                }
                            }

                            // Row 1: IN -> Slot 1 -> Slot 2 -> Slot 3 -> Slot 4 -> Slot 5
                            Row(
                                modifier = Modifier.fillMaxWidth().height(84.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                AeNodeBox("IN", active = false, muted = false, modifier = Modifier.height(72.dp), onClick = {})
                                for (idx in 0 until 5) {
                                    AeWireLine()
                                    val p = slots[idx]
                                    AeLargeSlotCard(
                                        index = idx,
                                        plugin = p,
                                        modifier = Modifier.weight(1f).fillMaxHeight(),
                                        onClick = {
                                            showMasterBus = false
                                            if (p == null) {
                                                pickerSlotIndex = idx
                                            } else {
                                                daw.focusPlugin(p.id)
                                                fullscreenOpen = true
                                            }
                                        }
                                    )
                                }
                            }

                            // Row 2: Slot 6 -> Slot 7 -> Slot 8 -> Slot 9 -> Slot 10 -> OUT
                            Row(
                                modifier = Modifier.fillMaxWidth().height(84.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                for (idx in 5 until 10) {
                                    if (idx > 5) AeWireLine()
                                    val p = slots[idx]
                                    AeLargeSlotCard(
                                        index = idx,
                                        plugin = p,
                                        modifier = Modifier.weight(1f).fillMaxHeight(),
                                        onClick = {
                                            showMasterBus = false
                                            if (p == null) {
                                                pickerSlotIndex = idx
                                            } else {
                                                daw.focusPlugin(p.id)
                                                fullscreenOpen = true
                                            }
                                        }
                                    )
                                }
                                AeWireLine()
                                AeNodeBox(
                                    label = "OUT",
                                    active = false,
                                    muted = false,
                                    modifier = Modifier.height(72.dp),
                                    onClick = {
                                        showMasterBus = true
                                        fullscreenOpen = true
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    // Two-Column Audio Evolution Effects Picker Dialog (Zero photo cards!)
    val targetSlot = pickerSlotIndex
    if (targetSlot != null && (activeBus || selectedTrack != null)) {
        AePluginPickerDialog(
            slotIndex = targetSlot,
            lastUsed = lastUsed,
            targetLabel = "$activeLabel • Slot ${targetSlot + 1}",
            onSelect = { type ->
                if (activeBus) {
                    daw.addPluginToBusSlot(selectedBus!!.id, targetSlot, type, openFace = true)
                } else {
                    daw.addPluginToTrackSlot(selectedTrack!!.id, targetSlot, type, openFace = true)
                }
                pickerSlotIndex = null
                showMasterBus = false
                fullscreenOpen = true
            },
            onDismiss = { pickerSlotIndex = null }
        )
    }
}

@Composable
private fun FsIconKey(
    icon: ImageVector,
    desc: String,
    tint: Color,
    activeBorder: Boolean = false,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .size(28.dp)
            .clip(RoundedCornerShape(4.dp))
            .background(Color(0xFF28292E))
            .border(0.9.dp, if (activeBorder) LedGreenSafe else Color(0xFF474952), RoundedCornerShape(4.dp))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, contentDescription = desc, tint = tint, modifier = Modifier.size(16.dp))
    }
}

@Composable
private fun AeTransportKey(
    icon: ImageVector,
    desc: String,
    tint: Color,
    modifier: Modifier = Modifier,
    activeBorder: Boolean = false,
    onClick: () -> Unit
) {
    Box(
        modifier = modifier
            .height(34.dp)
            .clip(RoundedCornerShape(4.dp))
            .background(Color(0xFF2E2F34))
            .border(1.dp, if (activeBorder) AeGoldLine else Color(0xFF474952), RoundedCornerShape(4.dp))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, contentDescription = desc, tint = tint, modifier = Modifier.size(18.dp))
    }
}

@Composable
private fun AeToolBtn(icon: ImageVector, label: String, tint: Color, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(4.dp))
            .background(Color(0xFF332F28))
            .border(0.8.dp, Color(0xFF5A5246), RoundedCornerShape(4.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 7.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(13.dp))
        Text(label, fontFamily = MonoFontFamily, fontSize = 8.5.sp, fontWeight = FontWeight.Bold, color = Color(0xFFF3ECE0))
    }
}

@Composable
private fun AeNodeBox(
    label: String,
    active: Boolean,
    muted: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Box(
        modifier = modifier
            .width(44.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(Brush.verticalGradient(listOf(Color(0xFF2A2B30), Color(0xFF1A1B1F))))
            .border(1.2.dp, if (active) AeGoldLine else Color(0xFF565862), RoundedCornerShape(6.dp))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            fontFamily = MonoFontFamily,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            color = if (muted) Color(0xFF6B6D75) else AeGoldLine
        )
    }
}

@Composable
private fun AeWireLine() {
    Box(
        modifier = Modifier
            .width(12.dp)
            .height(2.5.dp)
            .background(AeGoldLine.copy(alpha = 0.88f))
    )
}

@Composable
private fun AeLargeSlotCard(
    index: Int,
    plugin: DawFxPlugin?,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val accent = if (plugin != null) vocalPluginAccent(plugin.type) else Color(0xFF474952)
    val borderColor = when {
        plugin != null && plugin.enabled -> accent.copy(alpha = 0.88f)
        plugin != null -> Color(0xFF55565E)
        else -> Color(0xFF393A42)
    }
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(7.dp))
            .background(
                if (plugin != null) Brush.verticalGradient(listOf(Color(0xFF27282E), Color(0xFF1C1D22)))
                else Brush.verticalGradient(listOf(Color(0xFF17181C), Color(0xFF131418)))
            )
            .border(if (plugin != null && plugin.enabled) 1.5.dp else 1.dp, borderColor, RoundedCornerShape(7.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 7.dp)
            .testTag("fx_slot_$index"),
        verticalArrangement = Arrangement.SpaceBetween,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "SLOT ${index + 1}",
                fontFamily = MonoFontFamily,
                fontSize = 7.5.sp,
                fontWeight = FontWeight.Bold,
                color = if (plugin != null) accent.copy(alpha = 0.85f) else Color(0xFF5D5F68)
            )
            if (plugin != null) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(if (plugin.enabled) LedGreenSafe else Color(0xFF4B4D54))
                )
            }
        }

        if (plugin != null) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = plugin.type.shortCode,
                    fontFamily = MonoFontFamily,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (plugin.enabled) Color(0xFFF5F7FA) else Color(0xFF83868F),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = if (plugin.enabled) "OPEN" else "BYPASSED",
                    fontFamily = MonoFontFamily,
                    fontSize = 7.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (plugin.enabled) AeGoldLine.copy(alpha = 0.85f) else Color(0xFF6B6D75)
                )
            }
        } else {
            Icon(
                imageVector = Icons.Rounded.Add,
                contentDescription = "Insert FX",
                tint = Color(0xFF4D5059),
                modifier = Modifier.size(20.dp)
            )
        }

        Spacer(modifier = Modifier.height(1.dp))
    }
}

@Composable
private fun MasterBusInlinePanel(
    masterFx: DawMasterFx,
    onUpdateMasterFx: ((DawMasterFx) -> DawMasterFx) -> Unit
) {
    val theme = LocalDawTheme.current
    Row(
        modifier = Modifier
            .fillMaxSize()
            .padding(10.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Aux Reverb Return
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .clip(RoundedCornerShape(10.dp))
                .background(theme.panelDark)
                .border(1.2.dp, AeGoldLine.copy(alpha = 0.7f), RoundedCornerShape(10.dp))
                .padding(12.dp),
            verticalArrangement = Arrangement.SpaceEvenly
        ) {
            Text("AUX REVERB (${masterFx.reverbMode.label.uppercase()})", fontFamily = MonoFontFamily, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = AeGoldLine)
            Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                KobirReverbMode.entries.forEach { m ->
                    CompactPill(m.label, true, if (masterFx.reverbMode == m) AeGoldLine else theme.textDim) {
                        onUpdateMasterFx { it.copy(reverbMode = m) }
                    }
                }
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                RotaryKnob("Return", masterFx.reverbReturnGain, 0f..1f, "${(masterFx.reverbReturnGain * 100).roundToInt()}%", { v -> onUpdateMasterFx { it.copy(reverbReturnGain = v) } }, defaultValue = 0.45f, accentColor = AeGoldLine, size = 66.dp)
                RotaryKnob("Room", masterFx.reverbRoomSize, 0f..1f, "${(masterFx.reverbRoomSize * 100).roundToInt()}%", { v -> onUpdateMasterFx { it.copy(reverbRoomSize = v) } }, defaultValue = 0.72f, accentColor = theme.accent, size = 66.dp)
                RotaryKnob("PreDly", masterFx.reverbPreDelayMs, 0f..150f, "${masterFx.reverbPreDelayMs.roundToInt()}ms", { v -> onUpdateMasterFx { it.copy(reverbPreDelayMs = v) } }, defaultValue = 20f, accentColor = LedGreenSafe, size = 66.dp)
            }
        }

        // Aux Stereo Ping-Pong Delay Return
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .clip(RoundedCornerShape(10.dp))
                .background(theme.panelDark)
                .border(1.2.dp, Color(0xFF8E9AFF).copy(alpha = 0.7f), RoundedCornerShape(10.dp))
                .padding(12.dp),
            verticalArrangement = Arrangement.SpaceEvenly
        ) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("AUX DELAY", fontFamily = MonoFontFamily, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color(0xFF8E9AFF))
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    CompactPill("SYNC", true, if (masterFx.delayTempoSync) LedGreenSafe else theme.textDim) { onUpdateMasterFx { it.copy(delayTempoSync = !it.delayTempoSync) } }
                    CompactPill("PP", true, if (masterFx.delayPingPong) Color(0xFF8E9AFF) else theme.textDim) { onUpdateMasterFx { it.copy(delayPingPong = !it.delayPingPong) } }
                }
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                RotaryKnob("Return", masterFx.delayReturnGain, 0f..1f, "${(masterFx.delayReturnGain * 100).roundToInt()}%", { v -> onUpdateMasterFx { it.copy(delayReturnGain = v) } }, defaultValue = 0.35f, accentColor = Color(0xFF8E9AFF), size = 66.dp)
                RotaryKnob("Time", masterFx.delayTimeMs, 40f..1100f, if (masterFx.delayTempoSync) "1/8" else "${masterFx.delayTimeMs.roundToInt()}ms", { v -> onUpdateMasterFx { it.copy(delayTimeMs = v, delayTempoSync = false) } }, defaultValue = 320f, accentColor = theme.accent, size = 66.dp)
                RotaryKnob("Fdbk", masterFx.delayFeedback, 0f..0.82f, "${(masterFx.delayFeedback * 100).roundToInt()}%", { v -> onUpdateMasterFx { it.copy(delayFeedback = v) } }, defaultValue = 0.42f, accentColor = AeGoldLine, size = 66.dp)
            }
        }
    }
}
