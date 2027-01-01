package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.audio.DawFxPlugin
import com.example.audio.DawMasterFx
import com.example.audio.DawPluginType
import com.example.audio.DawTrack
import com.example.audio.KobirProRackCatalog
import com.example.ui.theme.BrushedSilverBright
import com.example.ui.theme.BrushedSilverDim
import com.example.ui.theme.CyanStudio
import com.example.ui.theme.CyanStudioSoft
import com.example.ui.theme.LedAmberWarn
import com.example.ui.theme.LedGreenSafe
import com.example.ui.theme.LedRecordRed
import com.example.ui.theme.MetallicBorder
import com.example.ui.theme.MetallicBorderSoft
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.StudioPanelDark
import com.example.ui.theme.StudioRackWell
import com.example.ui.theme.StudioVoid
import kotlin.math.roundToInt

private fun pluginAccent(type: DawPluginType): Color = when (type) {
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
 * Audio Evolution Mobile Studio–style Insert FX Rack & Master Bus FX Drawer.
 * Supports adding, bypassing, reordering, removing, and tweaking 9 real-time DSP plugins per track,
 * plus per-track Aux Reverb Send and Master Bus EQ/Comp/Limiter/Reverb Return.
 */
@Composable
fun AemTrackFxDrawer(
    track: DawTrack?,
    trackGrDb: Float,
    masterFx: DawMasterFx,
    onAddPlugin: (Int, DawPluginType) -> Unit,
    onRemovePlugin: (Int, Int) -> Unit,
    onTogglePlugin: (Int, Int) -> Unit,
    onMovePlugin: (Int, Int, Int) -> Unit,
    onUpdatePlugin: (Int, Int, (DawFxPlugin) -> DawFxPlugin) -> Unit,
    onReverbSend: (Int, Float) -> Unit,
    onUpdateMasterFx: ((DawMasterFx) -> DawMasterFx) -> Unit,
    onClearAuto: () -> Unit
) {
    var showMasterTab by remember { mutableStateOf(false) }
    var showPluginPicker by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 190.dp, max = 300.dp)
            .background(Color(0xFF1A1D22))
            .border(1.dp, MetallicBorder)
            .padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        // Header row: Track FX | Master FX toggle + Add Plugin button
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
                FxTabPill(
                    label = track?.name?.uppercase()?.take(10)?.let { "FX • $it" } ?: "TRACK FX",
                    active = !showMasterTab,
                    accent = track?.let { regionColor(it.colorIndex) } ?: CyanStudio
                ) { showMasterTab = false }
                FxTabPill(
                    label = "MASTER BUS",
                    active = showMasterTab,
                    accent = CyanStudio
                ) { showMasterTab = true; showPluginPicker = false }
            }

            if (!showMasterTab && track != null) {
                Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (trackGrDb < -0.5f) {
                        Text(
                            text = "GR ${"%.1f".format(trackGrDb)}dB",
                            fontFamily = MonoFontFamily,
                            fontSize = 8.5.sp,
                            color = LedAmberWarn
                        )
                    }
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(5.dp))
                            .background(if (showPluginPicker) CyanStudio else CyanStudio.copy(alpha = 0.2f))
                            .border(1.dp, CyanStudio.copy(alpha = 0.7f), RoundedCornerShape(5.dp))
                            .clickable { showPluginPicker = !showPluginPicker }
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                            .testTag("aem_add_plugin_btn")
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                            Icon(
                                if (showPluginPicker) Icons.Rounded.Close else Icons.Rounded.Add,
                                contentDescription = "Add Plugin",
                                tint = if (showPluginPicker) StudioVoid else CyanStudioSoft,
                                modifier = Modifier.size(13.dp)
                            )
                            Text(
                                text = if (showPluginPicker) "CLOSE" else "PLUGIN",
                                fontFamily = MonoFontFamily,
                                fontSize = 8.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (showPluginPicker) StudioVoid else CyanStudioSoft
                            )
                        }
                    }
                }
            }
        }

        if (showMasterTab) {
            MasterBusFxPanel(masterFx = masterFx, onUpdateMasterFx = onUpdateMasterFx)
        } else if (track == null) {
            Box(
                modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "Add or select a track to insert FX plugins",
                    fontFamily = MonoFontFamily,
                    fontSize = 11.sp,
                    color = BrushedSilverDim
                )
            }
        } else {
            // Plugin Picker Grid (9 built-in plugins!)
            if (showPluginPicker) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color(0xFF14171B))
                        .border(0.8.dp, CyanStudio.copy(alpha = 0.45f), RoundedCornerShape(8.dp))
                        .padding(6.dp),
                    verticalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Text(
                        text = "STUDIO PRO SUITE (10 PLUGINS)",
                        fontFamily = MonoFontFamily,
                        fontSize = 8.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = CyanStudioSoft
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        DawPluginType.entries.filter { it.isCurated }.forEach { type ->
                            val accent = pluginAccent(type)
                            Column(
                                modifier = Modifier
                                    .width(86.dp)
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(accent.copy(alpha = 0.16f))
                                    .border(0.9.dp, accent.copy(alpha = 0.7f), RoundedCornerShape(6.dp))
                                    .clickable {
                                        onAddPlugin(track.id, type)
                                        showPluginPicker = false
                                    }
                                    .padding(horizontal = 6.dp, vertical = 7.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    text = type.shortCode,
                                    fontFamily = MonoFontFamily,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = accent
                                )
                                Text(
                                    text = type.displayName,
                                    fontFamily = MonoFontFamily,
                                    fontSize = 8.sp,
                                    color = BrushedSilverBright,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = type.category,
                                    fontFamily = MonoFontFamily,
                                    fontSize = 7.sp,
                                    color = BrushedSilverDim
                                )
                            }
                        }
                    }
                }
            }

            // Scrollable Rack: Reverb Send + Clear Auto + All Insert Plugin Cards
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                // Aux Reverb Send Bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(6.dp))
                        .background(StudioPanelDark)
                        .border(0.8.dp, MetallicBorderSoft, RoundedCornerShape(6.dp))
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "AUX REV",
                        fontFamily = MonoFontFamily,
                        fontSize = 8.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = LedAmberWarn
                    )
                    Slider(
                        value = track.reverbSend,
                        onValueChange = { onReverbSend(track.id, it) },
                        valueRange = 0f..1f,
                        colors = SliderDefaults.colors(
                            thumbColor = LedAmberWarn,
                            activeTrackColor = LedAmberWarn,
                            inactiveTrackColor = StudioRackWell
                        ),
                        modifier = Modifier.weight(1f).height(24.dp)
                    )
                    Text(
                        text = "${(track.reverbSend * 100).roundToInt()}%",
                        fontFamily = MonoFontFamily,
                        fontSize = 8.5.sp,
                        color = BrushedSilverBright,
                        modifier = Modifier.width(34.dp)
                    )
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(if (track.automationPoints.isNotEmpty()) LedAmberWarn.copy(alpha = 0.2f) else StudioRackWell)
                            .clickable(enabled = track.automationPoints.isNotEmpty(), onClick = onClearAuto)
                            .padding(horizontal = 6.dp, vertical = 3.dp)
                    ) {
                        Text(
                            text = "CLR AUTO",
                            fontFamily = MonoFontFamily,
                            fontSize = 7.5.sp,
                            color = if (track.automationPoints.isNotEmpty()) LedAmberWarn else BrushedSilverDim.copy(alpha = 0.5f)
                        )
                    }
                }

                if (track.fxPlugins.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color(0xFF14171B))
                            .border(0.8.dp, MetallicBorderSoft, RoundedCornerShape(8.dp))
                            .clickable { showPluginPicker = true }
                            .padding(vertical = 18.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "No insert plugins yet • Tap + PLUGIN to add EQ, Gate, Comp, Delay, Chorus, Drive...",
                            fontFamily = MonoFontFamily,
                            fontSize = 9.sp,
                            color = BrushedSilverDim
                        )
                    }
                } else {
                    track.fxPlugins.forEachIndexed { idx, plugin ->
                        PluginSlotCard(
                            plugin = plugin,
                            index = idx,
                            total = track.fxPlugins.size,
                            onToggle = { onTogglePlugin(track.id, plugin.id) },
                            onMoveUp = { onMovePlugin(track.id, plugin.id, -1) },
                            onMoveDown = { onMovePlugin(track.id, plugin.id, +1) },
                            onRemove = { onRemovePlugin(track.id, plugin.id) },
                            onUpdate = { fn -> onUpdatePlugin(track.id, plugin.id, fn) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PluginSlotCard(
    plugin: DawFxPlugin,
    index: Int,
    total: Int,
    onToggle: () -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onRemove: () -> Unit,
    onUpdate: ((DawFxPlugin) -> DawFxPlugin) -> Unit
) {
    val accent = pluginAccent(plugin.type)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(StudioPanelDark)
            .border(1.dp, if (plugin.enabled) accent.copy(alpha = 0.65f) else MetallicBorderSoft, RoundedCornerShape(8.dp))
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .background(if (plugin.enabled) accent else StudioRackWell)
                        .clickable(onClick = onToggle)
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = if (plugin.enabled) "ON" else "BYP",
                        fontFamily = MonoFontFamily,
                        fontSize = 7.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (plugin.enabled) StudioVoid else BrushedSilverDim
                    )
                }
                Text(
                    text = "${index + 1}. ${plugin.type.displayName.uppercase()}",
                    fontFamily = MonoFontFamily,
                    fontSize = 9.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (plugin.enabled) BrushedSilverBright else BrushedSilverDim
                )
            }

            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                if (index > 0) {
                    Icon(
                        Icons.Rounded.ArrowUpward,
                        contentDescription = "Move Up",
                        tint = BrushedSilverDim,
                        modifier = Modifier.size(22.dp).clickable(onClick = onMoveUp).padding(3.dp)
                    )
                }
                if (index < total - 1) {
                    Icon(
                        Icons.Rounded.ArrowDownward,
                        contentDescription = "Move Down",
                        tint = BrushedSilverDim,
                        modifier = Modifier.size(22.dp).clickable(onClick = onMoveDown).padding(3.dp)
                    )
                }
                Icon(
                    Icons.Rounded.DeleteOutline,
                    contentDescription = "Remove Plugin",
                    tint = LedRecordRed,
                    modifier = Modifier.size(22.dp).clickable(onClick = onRemove).padding(3.dp)
                )
            }
        }

        // Plugin-specific parameter knobs
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            RotaryKnob(
                label = "Mix",
                value = plugin.mix,
                valueRange = 0f..1f,
                valueText = "${(plugin.mix * 100).roundToInt()}%",
                onValueChange = { v -> onUpdate { it.copy(mix = v) } },
                defaultValue = 1f,
                accentColor = accent,
                size = 44.dp,
                enabled = plugin.enabled
            )
            Text(
                text = "${plugin.type.category} • Open in FX Rack for full hardware view",
                fontFamily = MonoFontFamily,
                fontSize = 8.sp,
                color = BrushedSilverDim
            )
        }
    }
}

@Composable
private fun MasterBusFxPanel(
    masterFx: DawMasterFx,
    onUpdateMasterFx: ((DawMasterFx) -> DawMasterFx) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Master Reverb Return & Limiter
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .background(StudioPanelDark)
                .border(0.8.dp, MetallicBorderSoft, RoundedCornerShape(8.dp))
                .padding(8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text("AUX REVERB RETURN & LIMITER", fontFamily = MonoFontFamily, fontSize = 8.5.sp, fontWeight = FontWeight.Bold, color = LedAmberWarn)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                RotaryKnob("Return", masterFx.reverbReturnGain, 0f..1f, "${(masterFx.reverbReturnGain * 100).roundToInt()}%", { v -> onUpdateMasterFx { it.copy(reverbReturnGain = v) } }, defaultValue = 0.45f, accentColor = LedAmberWarn, size = 48.dp)
                RotaryKnob("Room", masterFx.reverbRoomSize, 0f..1f, "${(masterFx.reverbRoomSize * 100).roundToInt()}%", { v -> onUpdateMasterFx { it.copy(reverbRoomSize = v) } }, defaultValue = 0.72f, accentColor = CyanStudio, size = 48.dp)
                RotaryKnob("Damp", masterFx.reverbDamping, 0f..0.85f, "${(masterFx.reverbDamping * 100).roundToInt()}%", { v -> onUpdateMasterFx { it.copy(reverbDamping = v) } }, defaultValue = 0.45f, accentColor = Color(0xFFBF5AF2), size = 48.dp)
                RotaryKnob("Ceiling", masterFx.limiterCeilingDb, -6f..-0.1f, "${"%.1f".format(masterFx.limiterCeilingDb)}dB", { v -> onUpdateMasterFx { it.copy(limiterCeilingDb = v) } }, defaultValue = -0.5f, accentColor = LedRecordRed, size = 48.dp)
            }
        }

        // Master 3-Band EQ & Bus Compressor
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .background(StudioPanelDark)
                .border(0.8.dp, MetallicBorderSoft, RoundedCornerShape(8.dp))
                .padding(8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("MASTER EQ & GLUE COMP", fontFamily = MonoFontFamily, fontSize = 8.5.sp, fontWeight = FontWeight.Bold, color = CyanStudioSoft)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    FxTabPill("EQ", masterFx.eqEnabled, CyanStudio) { onUpdateMasterFx { it.copy(eqEnabled = !it.eqEnabled) } }
                    FxTabPill("COMP", masterFx.compEnabled, LedGreenSafe) { onUpdateMasterFx { it.copy(compEnabled = !it.compEnabled) } }
                }
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                RotaryKnob("Low", masterFx.lowDb, -9f..9f, "${"%.1f".format(masterFx.lowDb)}dB", { v -> onUpdateMasterFx { it.copy(lowDb = v) } }, defaultValue = 0f, accentColor = LedGreenSafe, size = 48.dp, bipolar = true, enabled = masterFx.eqEnabled)
                RotaryKnob("Mid", masterFx.midDb, -9f..9f, "${"%.1f".format(masterFx.midDb)}dB", { v -> onUpdateMasterFx { it.copy(midDb = v) } }, defaultValue = 0f, accentColor = CyanStudio, size = 48.dp, bipolar = true, enabled = masterFx.eqEnabled)
                RotaryKnob("High", masterFx.highDb, -9f..9f, "${"%.1f".format(masterFx.highDb)}dB", { v -> onUpdateMasterFx { it.copy(highDb = v) } }, defaultValue = 0f, accentColor = Color(0xFFBF5AF2), size = 48.dp, bipolar = true, enabled = masterFx.eqEnabled)
                RotaryKnob("Thresh", masterFx.compThresholdDb, -28f..0f, "${masterFx.compThresholdDb.roundToInt()}dB", { v -> onUpdateMasterFx { it.copy(compThresholdDb = v) } }, defaultValue = -12f, accentColor = LedGreenSafe, size = 48.dp, enabled = masterFx.compEnabled)
            }
        }
    }
}

@Composable
private fun FxTabPill(label: String, active: Boolean, accent: Color, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(5.dp))
            .background(if (active) accent.copy(alpha = 0.24f) else StudioRackWell)
            .border(0.9.dp, if (active) accent else MetallicBorderSoft, RoundedCornerShape(5.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 4.dp)
    ) {
        Text(
            text = label,
            fontFamily = MonoFontFamily,
            fontSize = 8.5.sp,
            fontWeight = FontWeight.Bold,
            color = if (active) accent else BrushedSilverDim,
            maxLines = 1
        )
    }
}
