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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.audio.DawMasterFx
import com.example.audio.DawPluginType
import com.example.audio.KobirV2Store
import com.example.audio.VocalBlendPreset
import com.example.ui.MultitrackDawController
import com.example.ui.theme.MonoFontFamily
import kotlin.math.roundToInt

/**
 * Full Custom Reverb Aux Bus Rack Panel:
 * - Lets the user use ANY reverb AND stack ANY plugins (Pro-Q, VintageVerb, Reso-Clean Soothe,
 *   FET-76, Opto-2A, H-Delay, De-Esser, etc.) directly on the shared Reverb Aux Bus!
 * - Built-in Ducking Tail controls (ON/OFF + Depth dB + live Ducking GR badge)
 * - Seamlessly falls back to built-in VintageVerb when the custom chain is empty.
 */
@Composable
fun AuxReverbBusPanel(
    daw: MultitrackDawController,
    masterFx: DawMasterFx,
    duckGrDb: Float,
    modifier: Modifier = Modifier
) {
    val customChain = masterFx.auxReverbPlugins
    var selectedPluginId by remember(customChain.size) { mutableStateOf(customChain.firstOrNull()?.id) }
    var showPicker by remember { mutableStateOf(false) }
    val recentPlugins by daw.lastUsedPlugins.collectAsStateWithLifecycle()

    val activePlugin = customChain.firstOrNull { it.id == selectedPluginId } ?: customChain.firstOrNull()
    val accent = Color(0xFFF43F5E)

    if (showPicker) {
        AePluginPickerDialog(
            slotIndex = customChain.size,
            lastUsed = recentPlugins,
            targetLabel = "Reverb Bus Slot ${customChain.size + 1}",
            onSelect = { type ->
                showPicker = false
                val added = daw.addAuxReverbPlugin(type)
                if (added != null) selectedPluginId = added.id
            },
            onDismiss = { showPicker = false }
        )
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFF0C0E13))
    ) {
        // Custom Reverb Bus Chain Bar + Ducking Tail controls
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(40.dp)
                .background(Color(0xFF151821))
                .border(0.7.dp, Color(0xFF2B3140))
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = "REVERB BUS FX",
                fontFamily = MonoFontFamily,
                fontSize = 9.sp,
                fontWeight = FontWeight.Black,
                color = accent
            )

            // Ducking Tail quick control
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(4.dp))
                    .background(if (masterFx.reverbDuckEnabled) Color(0xFF0C4A6E) else Color(0xFF1E2430))
                    .border(0.8.dp, if (masterFx.reverbDuckEnabled) Color(0xFF38BDF8) else Color(0xFF3A4458), RoundedCornerShape(4.dp))
                    .clickable { daw.setMasterFx { it.copy(reverbDuckEnabled = !it.reverbDuckEnabled) } }
                    .padding(horizontal = 7.dp, vertical = 4.dp)
                    .testTag("aux_rev_duck_toggle")
            ) {
                Text(
                    text = if (masterFx.reverbDuckEnabled) {
                        "DUCK ${masterFx.reverbDuckDepthDb.roundToInt()}dB (${"%.1f".format(duckGrDb)})"
                    } else "DUCK OFF",
                    fontFamily = MonoFontFamily,
                    fontSize = 8.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (masterFx.reverbDuckEnabled) Color(0xFF7DD3FC) else Color(0xFF94A3B8)
                )
            }

            if (masterFx.reverbDuckEnabled) {
                // Step duck depth smoothly (2 -> 3.5 -> 5 -> 7 dB)
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .background(Color(0xFF1B2330))
                        .border(0.7.dp, Color(0xFF38BDF8).copy(alpha = 0.5f), RoundedCornerShape(4.dp))
                        .clickable {
                            val next = when {
                                masterFx.reverbDuckDepthDb < 3f -> 3.5f
                                masterFx.reverbDuckDepthDb < 4.5f -> 5.5f
                                masterFx.reverbDuckDepthDb < 6.5f -> 7.5f
                                else -> 2.0f
                            }
                            daw.setMasterFx { it.copy(reverbDuckDepthDb = next) }
                        }
                        .padding(horizontal = 6.dp, vertical = 4.dp)
                ) {
                    Text("DEPTH", fontFamily = MonoFontFamily, fontSize = 7.5.sp, color = Color(0xFFBAE6FD))
                }
            }

            Spacer(Modifier.width(4.dp))

            if (customChain.isEmpty()) {
                Text(
                    text = "Built-in VintageVerb",
                    fontFamily = MonoFontFamily,
                    fontSize = 8.sp,
                    color = Color(0xFFCBD5E1),
                    modifier = Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .background(Color(0xFF2B0B14))
                        .border(0.8.dp, accent.copy(alpha = 0.65f), RoundedCornerShape(4.dp))
                        .padding(horizontal = 7.dp, vertical = 4.dp)
                )
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .background(accent.copy(alpha = 0.2f))
                        .border(0.9.dp, accent, RoundedCornerShape(4.dp))
                        .clickable {
                            daw.enableCustomReverbChainFromBuiltin()
                            showPicker = true
                        }
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                        .testTag("aux_rev_add_plugin_btn")
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                        Icon(Icons.Rounded.Add, "Add plugin to Reverb Bus", tint = accent, modifier = Modifier.size(12.dp))
                        Text("CUSTOM FX", fontFamily = MonoFontFamily, fontSize = 8.sp, fontWeight = FontWeight.Bold, color = accent)
                    }
                }
            } else {
                customChain.forEachIndexed { idx, p ->
                    val isSel = activePlugin?.id == p.id
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(if (isSel) accent.copy(alpha = 0.24f) else Color(0xFF1E2430))
                            .border(0.9.dp, if (isSel) accent else Color(0xFF334155), RoundedCornerShape(4.dp))
                            .clickable { selectedPluginId = p.id }
                            .padding(horizontal = 6.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "${idx + 1}.${p.type.shortCode}",
                            fontFamily = MonoFontFamily,
                            fontSize = 8.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (!p.enabled) Color(0xFF64748B) else if (isSel) Color.White else Color(0xFFCBD5E1)
                        )
                        Text(
                            text = if (p.enabled) "ON" else "OFF",
                            fontFamily = MonoFontFamily,
                            fontSize = 6.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (p.enabled) Color(0xFF4ADE80) else Color(0xFFF87171),
                            modifier = Modifier.clickable { daw.toggleAuxReverbPlugin(p.id) }
                        )
                        Icon(
                            Icons.Rounded.Close,
                            contentDescription = "Remove plugin",
                            tint = Color(0xFF94A3B8),
                            modifier = Modifier
                                .size(12.dp)
                                .clickable { daw.removeAuxReverbPlugin(p.id) }
                        )
                    }
                }

                // + Add any plugin to the Reverb Bus chain
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .background(accent.copy(alpha = 0.18f))
                        .border(0.9.dp, accent, RoundedCornerShape(4.dp))
                        .clickable { showPicker = true }
                        .padding(horizontal = 7.dp, vertical = 4.dp)
                        .testTag("aux_rev_add_plugin_btn")
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        Icon(Icons.Rounded.Add, "Add plugin", tint = accent, modifier = Modifier.size(12.dp))
                        Text("ADD FX", fontFamily = MonoFontFamily, fontSize = 8.sp, fontWeight = FontWeight.Bold, color = accent)
                    }
                }
            }
        }

        // Shared Vocal Blend Engine Strip (Abbey Road EQ • Auto De-Ess • Optical Duck • 3D M/S Pocket • BPM Pre-Delay)
        VocalBlendControlBar(
            daw = daw,
            masterFx = masterFx,
            duckGrDb = duckGrDb,
            isReverbBus = true
        )

        // Full editor body for selected custom plugin OR built-in VintageVerb
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(6.dp)
        ) {
            if (activePlugin == null) {
                KobirVintageVerbFace(
                    pluginId = KobirV2Store.AUX_REVERB_PLUGIN_ID,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                when (activePlugin.type) {
                    DawPluginType.KOBIR_PRO_Q -> KobirProQFace(pluginId = activePlugin.id)
                    DawPluginType.KOBIR_PRO_DS -> KobirProDsFace(pluginId = activePlugin.id)
                    DawPluginType.KOBIR_CLARITY_AI -> KobirClarityAiFace(pluginId = activePlugin.id)
                    DawPluginType.KOBIR_FRESH_AIR -> KobirFreshAirFace(pluginId = activePlugin.id)
                    DawPluginType.KOBIR_VINTAGE_VERB -> KobirVintageVerbFace(pluginId = activePlugin.id)
                    DawPluginType.KOBIR_H_DELAY -> KobirHDelayFace(pluginId = activePlugin.id)
                    DawPluginType.KOBIR_CLA_2A -> KobirCla2aFace(pluginId = activePlugin.id)
                    DawPluginType.KOBIR_PRO_C2 -> KobirProC2Face(pluginId = activePlugin.id)
                    DawPluginType.KOBIR_MASTER_LEVEL -> KobirMasterLevelFace(pluginId = activePlugin.id)
                    else -> KobirProRackFace(pluginId = activePlugin.id, pluginType = activePlugin.type)
                }
            }
        }
    }
}

/**
 * Reusable compact Vocal Blend Engine control strip shared by AUX REV and AUX DLY full editors.
 */
@Composable
fun VocalBlendControlBar(
    daw: MultitrackDawController,
    masterFx: DawMasterFx,
    duckGrDb: Float,
    isReverbBus: Boolean,
    modifier: Modifier = Modifier
) {
    val active = masterFx.vocalBlendEnabled
    val cyan = Color(0xFF38BDF8)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(34.dp)
            .background(Color(0xFF10151E))
            .border(0.6.dp, Color(0xFF263349))
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Text(
            text = "VOCAL BLEND",
            fontFamily = MonoFontFamily,
            fontSize = 8.sp,
            fontWeight = FontWeight.Black,
            color = if (active) cyan else Color(0xFF64748B)
        )

        // ON/OFF toggle
        BlendChip(
            label = if (active) "ON" else "BYP",
            selected = active,
            activeColor = Color(0xFF0EA5E9),
            testTag = if (isReverbBus) "rev_vocal_blend_toggle" else "dly_vocal_blend_toggle"
        ) {
            daw.setMasterFx { it.copy(vocalBlendEnabled = !it.vocalBlendEnabled) }
        }

        if (active) {
            // Preset pills: BALLAD / RAP / WIDE
            VocalBlendPreset.entries.forEach { preset ->
                BlendChip(
                    label = preset.label,
                    selected = masterFx.vocalBlendPreset == preset,
                    activeColor = Color(0xFF8B5CF6)
                ) {
                    daw.setMasterFx { it.copy(vocalBlendPreset = preset) }
                }
            }

            // Blend % step pill
            val pct = (masterFx.vocalBlendAmount * 100f).roundToInt()
            BlendChip(
                label = "AMT $pct%",
                selected = true,
                activeColor = Color(0xFF0284C7)
            ) {
                val next = when {
                    masterFx.vocalBlendAmount < 0.45f -> 0.65f
                    masterFx.vocalBlendAmount < 0.75f -> 0.85f
                    masterFx.vocalBlendAmount < 0.95f -> 1.0f
                    else -> 0.35f
                }
                daw.setMasterFx { it.copy(vocalBlendAmount = next) }
            }

            // Auto De-Essed Send toggle
            BlendChip(
                label = "DE-S",
                selected = masterFx.vocalBlendDeEss,
                activeColor = Color(0xFF10B981)
            ) {
                daw.setMasterFx { it.copy(vocalBlendDeEss = !it.vocalBlendDeEss) }
            }

            // 3D Mid/Side Pocket toggle
            BlendChip(
                label = "3D POCKET",
                selected = masterFx.vocalBlend3dPocket,
                activeColor = Color(0xFFF59E0B)
            ) {
                daw.setMasterFx { it.copy(vocalBlend3dPocket = !it.vocalBlend3dPocket) }
            }

            // BPM-Synced Pre-Delay (Reverb bus)
            if (isReverbBus) {
                BlendChip(
                    label = "BPM PRE",
                    selected = masterFx.vocalBlendTempoPreDelay,
                    activeColor = Color(0xFFEC4899)
                ) {
                    daw.setMasterFx { it.copy(vocalBlendTempoPreDelay = !it.vocalBlendTempoPreDelay) }
                }
            }

            Text(
                text = "DUCK ${"%.1f".format(duckGrDb)}dB",
                fontFamily = MonoFontFamily,
                fontSize = 7.5.sp,
                color = Color(0xFF7DD3FC)
            )
        }
    }
}

@Composable
private fun BlendChip(
    label: String,
    selected: Boolean,
    activeColor: Color,
    testTag: String? = null,
    onClick: () -> Unit
) {
    val baseMod = Modifier
        .clip(RoundedCornerShape(4.dp))
        .background(if (selected) activeColor.copy(alpha = 0.24f) else Color(0xFF1C2330))
        .border(0.8.dp, if (selected) activeColor else Color(0xFF334155), RoundedCornerShape(4.dp))
        .clickable(onClick = onClick)
        .padding(horizontal = 6.dp, vertical = 3.dp)
    Box(modifier = if (testTag != null) baseMod.testTag(testTag) else baseMod) {
        Text(
            text = label,
            fontFamily = MonoFontFamily,
            fontSize = 7.2.sp,
            fontWeight = FontWeight.Bold,
            color = if (selected) Color.White else Color(0xFF94A3B8)
        )
    }
}
