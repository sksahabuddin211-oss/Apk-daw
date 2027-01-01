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
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SwapHoriz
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.audio.DawFxPlugin
import com.example.audio.DawPluginType
import com.example.ui.MultitrackDawController
import com.example.ui.components.AePluginPickerDialog
import com.example.ui.components.DawExportDialog
import com.example.ui.components.DualLedLadderMeter
import com.example.ui.components.KobirClarityAiFace
import com.example.ui.components.KobirFreshAirFace
import com.example.ui.components.KobirHDelayFace
import com.example.ui.components.KobirMasterLevelFace
import com.example.ui.components.KobirProDsFace
import com.example.ui.components.KobirProQFace
import com.example.ui.components.KobirProRackFace
import com.example.ui.components.KobirTubeCl1bFace
import com.example.ui.components.KobirVintageVerbFace
import com.example.ui.components.ProHorizontalSlider
import com.example.ui.components.slideUpPluginAccent
import com.example.ui.theme.LedGreenSafe
import com.example.ui.theme.LedRecordRed
import com.example.ui.theme.MonoFontFamily
import kotlin.math.max

/**
 * Custom 10-Slot Plugin Mastering Screen (all fixed EQ/Comp/Soothe/Tape presets removed!).
 * Users build their own mastering chain using any of the 8 flagship Kobir plugins,
 * open any slot full-screen, monitor live LUFS/Peak/GR, and open the dedicated Export/Render dialog.
 */
@Composable
fun DawMasteringScreen(daw: MultitrackDawController) {
    val tracks by daw.tracks.collectAsStateWithLifecycle()
    val masterFx by daw.masterFx.collectAsStateWithLifecycle()
    val masterGainDb by daw.masterGainDb.collectAsStateWithLifecycle()
    val meters by daw.engine.meters.collectAsStateWithLifecycle()
    val isPlaying by daw.engine.isPlaying.collectAsStateWithLifecycle()
    val isExporting by daw.isExporting.collectAsStateWithLifecycle()
    val exportProgress by daw.exportProgress.collectAsStateWithLifecycle()
    val lastUsed by daw.lastUsedPlugins.collectAsStateWithLifecycle()
    val totalDurationMs by daw.engine.totalDurationMs.collectAsStateWithLifecycle()
    val projectName by daw.currentProjectName.collectAsStateWithLifecycle()

    var pickerSlotIndex by remember { mutableStateOf<Int?>(null) }
    var focusedPluginId by remember { mutableStateOf<Int?>(null) }
    var showExportDialog by remember { mutableStateOf(false) }

    val slots = remember(masterFx.masterPlugins) { masterFx.masterSlotsArray() }
    val focusedPlugin: DawFxPlugin? = remember(slots, focusedPluginId) {
        focusedPluginId?.let { id -> slots.firstOrNull { it?.id == id } }
    }
    val focusedSlotIdx = slots.indexOfFirst { it?.id != null && it.id == focusedPlugin?.id }

    BackHandler {
        when {
            showExportDialog -> showExportDialog = false
            pickerSlotIndex != null -> pickerSlotIndex = null
            focusedPlugin != null -> focusedPluginId = null
            else -> daw.closeOverlay()
        }
    }

    // FULL-SCREEN PLUGIN EDITOR FOR MASTER SLOT
    if (focusedPlugin != null) {
        Column(modifier = Modifier.fillMaxSize().background(Color(0xFF0A0A0D))) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(36.dp)
                    .background(Brush.verticalGradient(listOf(Color(0xFFECEFF4), Color(0xFFBAC1CB))))
                    .border(0.8.dp, Color(0xFF6B7280))
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(5.dp))
                        .background(Color(0xFF232830))
                        .clickable { focusedPluginId = null }
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back", tint = Color.White, modifier = Modifier.size(14.dp))
                    Text("MASTER", fontFamily = MonoFontFamily, fontSize = 8.5.sp, fontWeight = FontWeight.Bold, color = Color.White)
                }
                Text(
                    text = "MASTER S${focusedSlotIdx + 1} • ${focusedPlugin.type.displayName.uppercase()}",
                    fontFamily = MonoFontFamily,
                    fontSize = 9.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF14181F)
                )
                MasterBarPill(if (focusedPlugin.enabled) "ACTIVE" else "MUTED", if (focusedPlugin.enabled) Color(0xFF16A34A) else Color(0xFFDC2626)) {
                    daw.toggleMasterPluginEnabled(focusedPlugin.id)
                }
                MasterBarPill("CHANGE", Color(0xFF0A74DA)) {
                    if (focusedSlotIdx >= 0) pickerSlotIndex = focusedSlotIdx
                }
                MasterBarPill("REMOVE", Color(0xFF475569)) {
                    daw.removePluginFromMaster(focusedPlugin.id)
                    focusedPluginId = null
                }
                MasterBarPill(if (isPlaying) "PAUSE" else "PLAY", Color(0xFF15803D)) {
                    daw.engine.togglePlay()
                }
            }
            Box(modifier = Modifier.weight(1f).fillMaxWidth().padding(4.dp), contentAlignment = Alignment.Center) {
                when (focusedPlugin.type) {
                    DawPluginType.KOBIR_PRO_Q -> KobirProQFace(pluginId = focusedPlugin.id)
                    DawPluginType.KOBIR_PRO_DS -> KobirProDsFace(pluginId = focusedPlugin.id)
                    DawPluginType.KOBIR_CLARITY_AI -> KobirClarityAiFace(pluginId = focusedPlugin.id)
                    DawPluginType.KOBIR_TUBE_CL1B -> KobirTubeCl1bFace(pluginId = focusedPlugin.id)
                    DawPluginType.KOBIR_FRESH_AIR -> KobirFreshAirFace(pluginId = focusedPlugin.id)
                    DawPluginType.KOBIR_VINTAGE_VERB -> KobirVintageVerbFace(pluginId = focusedPlugin.id)
                    DawPluginType.KOBIR_H_DELAY -> KobirHDelayFace(pluginId = focusedPlugin.id)
                    DawPluginType.KOBIR_MASTER_LEVEL -> KobirMasterLevelFace(pluginId = focusedPlugin.id)
                    else -> KobirProRackFace(pluginId = focusedPlugin.id, pluginType = focusedPlugin.type)
                }
            }
        }
    } else {
        // MAIN 10-SLOT CUSTOM MASTER PLUGIN CHAIN
        val peakMax = max(meters.masterPeakL, meters.masterPeakR)
        val lufsText = if (meters.masterLufs <= -58f) "--.-" else "${"%.1f".format(meters.masterLufs)}"
        val peakText = if (peakMax <= -58f) "--.-" else "${"%.1f".format(peakMax)}"

        Column(modifier = Modifier.fillMaxSize().background(Color(0xFF16191F))) {
            // Brushed Silver Top Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(42.dp)
                    .background(Brush.verticalGradient(listOf(Color(0xFFF0F2F6), Color(0xFFB8C0CB))))
                    .border(0.8.dp, Color(0xFF5D6572))
                    .padding(horizontal = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(Color(0xFF232830))
                        .clickable { daw.closeOverlay() }
                        .padding(horizontal = 9.dp, vertical = 6.dp)
                        .testTag("master_back_btn"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back", tint = Color.White, modifier = Modifier.size(15.dp))
                    Text("DAW", fontFamily = MonoFontFamily, fontSize = 9.sp, fontWeight = FontWeight.Bold, color = Color.White)
                }

                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("MASTER BUS • CUSTOM PLUGIN CHAIN", fontFamily = MonoFontFamily, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = Color(0xFF14181F), letterSpacing = 0.8.sp)
                    Text("${masterFx.activeMasterPluginCount}/10 Plugins Active • Insert Any Flagship Processor", fontFamily = MonoFontFamily, fontSize = 7.5.sp, color = Color(0xFF424B58))
                }

                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    MasterBarPill(
                        label = if (masterFx.masterBypass) "RAW (A)" else "FX ON (B)",
                        bg = if (masterFx.masterBypass) Color(0xFFD97706) else Color(0xFF16A34A)
                    ) { daw.setMasterFx { it.copy(masterBypass = !it.masterBypass) } }

                    if (masterFx.masterPlugins.isNotEmpty()) {
                        MasterBarPill("CLEAR", Color(0xFFDC2626)) { daw.clearMasterPlugins() }
                    }

                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(if (isPlaying) LedGreenSafe else Color(0xFF232830))
                            .clickable { daw.engine.togglePlay() },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, "Play", tint = if (isPlaying) Color(0xFF0A140C) else LedGreenSafe, modifier = Modifier.size(18.dp))
                    }
                }
            }

            // Center Area: 10-Slot Chain + Right Meter Bridge
            Row(
                modifier = Modifier.weight(1f).fillMaxWidth().padding(10.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Left: 10-Slot Wired Master Chain
                Column(
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(modifier = Modifier.weight(1f).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        MasterNodeCap("IN")
                        for (i in 0 until 5) {
                            MasterWire()
                            val p = slots[i]
                            MasterSlotCard(i, p, Modifier.weight(1f).fillMaxHeight()) {
                                if (p == null) pickerSlotIndex = i else focusedPluginId = p.id
                            }
                        }
                    }
                    Row(modifier = Modifier.weight(1f).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        for (i in 5 until 10) {
                            if (i > 5) MasterWire()
                            val p = slots[i]
                            MasterSlotCard(i, p, Modifier.weight(1f).fillMaxHeight()) {
                                if (p == null) pickerSlotIndex = i else focusedPluginId = p.id
                            }
                        }
                        MasterWire()
                        MasterNodeCap("OUT")
                    }
                }

                // Right: Recessed Meter & Output Gain Strip
                Column(
                    modifier = Modifier
                        .width(126.dp)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(10.dp))
                        .background(Brush.verticalGradient(listOf(Color(0xFF262A32), Color(0xFF16191E))))
                        .border(1.2.dp, Color(0xFF565E6B), RoundedCornerShape(10.dp))
                        .padding(8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("LUFS", fontFamily = MonoFontFamily, fontSize = 7.5.sp, color = Color(0xFF94A3B8))
                        Text(lufsText, fontFamily = MonoFontFamily, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Color(0xFF60A5FA))
                        Text("PEAK $peakText dB", fontFamily = MonoFontFamily, fontSize = 7.5.sp, color = if (peakMax >= -0.3f) LedRecordRed else LedGreenSafe)
                    }
                    DualLedLadderMeter(
                        peakDbL = meters.masterPeakL,
                        peakDbR = meters.masterPeakR,
                        stereo = true,
                        segments = 18,
                        modifier = Modifier.width(34.dp).weight(1f).padding(vertical = 6.dp)
                    )
                    Text("OUT ${if (masterGainDb > 0) "+" else ""}${"%.1f".format(masterGainDb)} dB", fontFamily = MonoFontFamily, fontSize = 8.sp, fontWeight = FontWeight.Bold, color = Color.White)
                    ProHorizontalSlider(
                        value = masterGainDb,
                        valueRange = -24f..6f,
                        accentColor = Color(0xFF0A74DA),
                        defaultValue = 0f,
                        onValueChange = { daw.setMasterGainDb(it) }
                    )
                }
            }

            // Bottom Export Bar (opens dedicated Export/Render Window)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Brush.verticalGradient(listOf(Color(0xFFE6EAF0), Color(0xFFB4BCC7))))
                    .border(0.8.dp, Color(0xFF5D6572))
                    .padding(horizontal = 12.dp, vertical = 7.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Tap any slot to insert Pro-Q, Pro-DS, Clarity AI, Tube-CL1B, Fresh Air, VintageVerb, H-Delay or MasterLevel",
                    fontFamily = MonoFontFamily,
                    fontSize = 7.8.sp,
                    color = Color(0xFF28303B),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).padding(end = 10.dp)
                )
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(7.dp))
                        .background(Brush.verticalGradient(listOf(Color(0xFF228EFF), Color(0xFF055EC2))))
                        .border(1.dp, Color(0xFF70BAFF), RoundedCornerShape(7.dp))
                        .clickable { showExportDialog = true }
                        .padding(horizontal = 14.dp, vertical = 8.dp)
                        .testTag("master_open_export_btn"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(Icons.Rounded.Download, "Export", tint = Color.White, modifier = Modifier.size(15.dp))
                    Text("EXPORT / RENDER", fontFamily = MonoFontFamily, fontSize = 9.sp, fontWeight = FontWeight.Bold, color = Color.White)
                }
            }
        }
    }

    val targetSlot = pickerSlotIndex
    if (targetSlot != null) {
        AePluginPickerDialog(
            slotIndex = targetSlot,
            lastUsed = lastUsed,
            targetLabel = "Master Bus • Slot ${targetSlot + 1}",
            onSelect = { type ->
                daw.addPluginToMasterSlot(targetSlot, type, openFace = false)
                val updated = daw.masterFx.value.masterSlotsArray().getOrNull(targetSlot)
                pickerSlotIndex = null
                focusedPluginId = updated?.id
            },
            onDismiss = { pickerSlotIndex = null }
        )
    }

    if (showExportDialog) {
        DawExportDialog(
            defaultTitle = projectName,
            trackCount = tracks.size,
            durationMs = totalDurationMs,
            isExporting = isExporting,
            exportProgress = exportProgress,
            onExportMaster = { title, settings, share ->
                daw.bounceMixdownCustom(title, settings, share) { saved ->
                    if (saved != null) showExportDialog = false
                }
            },
            onExportStems = { daw.exportStems() },
            onDismiss = { showExportDialog = false }
        )
    }
}

@Composable
private fun MasterBarPill(label: String, bg: Color, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(5.dp))
            .background(bg)
            .border(0.8.dp, Color.White.copy(alpha = 0.45f), RoundedCornerShape(5.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 5.dp)
    ) {
        Text(label, fontFamily = MonoFontFamily, fontSize = 7.8.sp, fontWeight = FontWeight.Bold, color = Color.White)
    }
}

@Composable
private fun MasterNodeCap(label: String) {
    Box(
        modifier = Modifier
            .width(38.dp)
            .fillMaxHeight(0.75f)
            .clip(RoundedCornerShape(6.dp))
            .background(Brush.verticalGradient(listOf(Color(0xFF333944), Color(0xFF1C2026))))
            .border(1.2.dp, Color(0xFFC084FC), RoundedCornerShape(6.dp)),
        contentAlignment = Alignment.Center
    ) {
        Text(label, fontFamily = MonoFontFamily, fontSize = 9.sp, fontWeight = FontWeight.Bold, color = Color(0xFFC084FC))
    }
}

@Composable
private fun MasterWire() {
    Box(modifier = Modifier.width(8.dp).height(2.5.dp).background(Color(0xFFC084FC).copy(alpha = 0.85f)))
}

@Composable
private fun MasterSlotCard(index: Int, plugin: DawFxPlugin?, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val accent = if (plugin != null) slideUpPluginAccent(plugin.type) else Color(0xFF474E5B)
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(7.dp))
            .background(
                if (plugin != null) Brush.verticalGradient(listOf(Color(0xFF2D323D), Color(0xFF1D2027)))
                else Brush.verticalGradient(listOf(Color(0xFF1B1E24), Color(0xFF14161B)))
            )
            .border(if (plugin != null && plugin.enabled) 1.5.dp else 1.dp, if (plugin != null && plugin.enabled) accent else Color(0xFF3D4450), RoundedCornerShape(7.dp))
            .clickable(onClick = onClick)
            .padding(8.dp)
            .testTag("master_fx_slot_$index"),
        verticalArrangement = Arrangement.SpaceBetween,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("M${index + 1}", fontFamily = MonoFontFamily, fontSize = 7.5.sp, fontWeight = FontWeight.Bold, color = if (plugin != null) accent else Color(0xFF6B7280))
            if (plugin != null) {
                Box(modifier = Modifier.size(7.dp).clip(CircleShape).background(if (plugin.enabled) LedGreenSafe else Color(0xFF555B66)))
            }
        }
        if (plugin != null) {
            Text(plugin.type.shortCode, fontFamily = MonoFontFamily, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = if (plugin.enabled) Color.White else Color(0xFF8B93A1), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(if (plugin.enabled) "OPEN" else "OFF", fontFamily = MonoFontFamily, fontSize = 7.sp, fontWeight = FontWeight.Bold, color = accent)
        } else {
            Icon(Icons.Rounded.Add, "Insert Master FX", tint = Color(0xFF6B7280), modifier = Modifier.size(22.dp))
            Spacer(Modifier.height(1.dp))
        }
    }
}
