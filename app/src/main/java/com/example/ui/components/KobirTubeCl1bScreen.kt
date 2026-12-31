package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.audio.BuiltInCl1bPresets
import com.example.audio.Cl1bArMode
import com.example.audio.Cl1bMeterMode
import com.example.audio.Cl1bSidechainMode
import com.example.audio.KobirV2Store
import com.example.ui.theme.MonoFontFamily
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

/**
 * Full-screen KOBIR TUBE-CL1B Optical Tube Compressor matching the blue hardware faceplate
 * inside a warm wooden outer frame, scalloped black rotary knobs (tap value to type!),
 * amber illuminated VU meter, and orange jewel power lamp.
 */
@Composable
fun KobirTubeCl1bFace(pluginId: Int, modifier: Modifier = Modifier) {
    val state by KobirV2Store.tubeCl1b.flow(pluginId).collectAsStateWithLifecycle()
    val isSlotB by KobirV2Store.tubeCl1b.isSlotBFlow(pluginId).collectAsStateWithLifecycle()

    var vuIn by remember { mutableFloatStateOf(-24f) }
    var vuComp by remember { mutableFloatStateOf(0f) }
    var vuOut by remember { mutableFloatStateOf(-24f) }
    var peakLed by remember { mutableStateOf(false) }
    var showTubeStrip by remember { mutableStateOf(false) }

    LaunchedEffect(pluginId) {
        while (true) {
            val eng = KobirV2Store.liveCl1b[pluginId]
            if (eng != null) {
                vuIn = eng.vuInputDb
                vuComp = eng.vuCompDb
                vuOut = eng.vuOutputDb
                peakLed = eng.peakLed
            }
            delay(50L)
        }
    }

    val needleNorm = when (state.meterMode) {
        Cl1bMeterMode.INPUT -> ((vuIn + 30f) / 36f).coerceIn(0f, 1f)
        Cl1bMeterMode.COMPRESSION -> (1f + vuComp / 20f).coerceIn(0f, 1f)
        Cl1bMeterMode.OUTPUT -> ((vuOut + 30f) / 36f).coerceIn(0f, 1f)
    }

    // Wooden outer frame surrounding brushed deep-blue CL1B faceplate
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(Color(0xFFC29B6B), Color(0xFF9C764B), Color(0xFF7D5D38))))
            .padding(horizontal = 6.dp, vertical = 5.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(Brush.verticalGradient(listOf(Color(0xFF2B6082), Color(0xFF1F4F6E), Color(0xFF173D57))))
                .border(1.dp, Color(0xFF0E2638))
        ) {
            V2PluginTopBar(
                brandPrefix = "KOBIR",
                pluginTitle = "TUBE-CL1B",
                accent = Color(0xFFFCD34D),
                bgTop = Color(0xFF12324A),
                bgBottom = Color(0xFF0B2234),
                presetName = state.presetName,
                isSlotB = isSlotB,
                bypassed = state.bypass,
                onUndo = { KobirV2Store.tubeCl1b.undo(pluginId) },
                onRedo = { KobirV2Store.tubeCl1b.redo(pluginId) },
                onToggleAB = { KobirV2Store.tubeCl1b.toggleAB(pluginId) },
                onCopyAB = { KobirV2Store.tubeCl1b.copyToOtherSlot(pluginId) },
                onPrevPreset = {
                    val idx = BuiltInCl1bPresets.indexOfFirst { it.presetName == state.presetName }.coerceAtLeast(0)
                    KobirV2Store.tubeCl1b.applyPreset(pluginId, BuiltInCl1bPresets[(idx - 1 + BuiltInCl1bPresets.size) % BuiltInCl1bPresets.size])
                },
                onNextPreset = {
                    val idx = BuiltInCl1bPresets.indexOfFirst { it.presetName == state.presetName }.coerceAtLeast(0)
                    KobirV2Store.tubeCl1b.applyPreset(pluginId, BuiltInCl1bPresets[(idx + 1) % BuiltInCl1bPresets.size])
                },
                onToggleBypass = { KobirV2Store.tubeCl1b.update(pluginId, false) { it.copy(bypass = !it.bypass) } }
            )

            // Main Faceplate Layout
            Row(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Brand plate + Tube toggle
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("TUBE-CL1B", fontFamily = MonoFontFamily, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Color(0xFFF1F5F9))
                    Text("OPTICAL COMPRESSOR", fontFamily = MonoFontFamily, fontSize = 7.5.sp, color = Color(0xFFBAE6FD))
                    Text("KOBIR DENMARK MODEL", fontFamily = MonoFontFamily, fontSize = 6.5.sp, color = Color(0xFF93C5FD))
                    HardwareSegBtn(if (showTubeStrip) "HIDE TUBE" else "TUBE / MIX", showTubeStrip, Color(0xFFF59E0B)) {
                        showTubeStrip = !showTubeStrip
                    }
                }

                // 2-Row Hardware Knobs & Selector Switches
                Column(verticalArrangement = Arrangement.spacedBy(6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    // Top Row: GAIN, RATIO, THRESHOLD, METER
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        StudioKnob(
                            "GAIN", state.gainDb, 0f..30f, "+${"%.1f".format(state.gainDb)}dB",
                            { v -> KobirV2Store.tubeCl1b.update(pluginId, false) { it.copy(gainDb = v) } },
                            defaultValue = 4f, accentColor = Color(0xFFF8FAFC), size = 50.dp, style = StudioKnobStyle.CL1B_BLACK, unitHint = "dB"
                        )
                        StudioKnob(
                            "RATIO", state.ratio, 2f..10f, "${"%.1f".format(state.ratio)}:1",
                            { v -> KobirV2Store.tubeCl1b.update(pluginId, false) { it.copy(ratio = v) } },
                            defaultValue = 3.5f, accentColor = Color(0xFFF8FAFC), size = 50.dp, style = StudioKnobStyle.CL1B_BLACK, unitHint = ":1"
                        )
                        StudioKnob(
                            "THRESHOLD", state.thresholdDb, -40f..20f, "${"%.1f".format(state.thresholdDb)}dB",
                            { v -> KobirV2Store.tubeCl1b.update(pluginId, false) { it.copy(thresholdDb = v) } },
                            defaultValue = -18f, accentColor = Color(0xFFF8FAFC), size = 50.dp, style = StudioKnobStyle.CL1B_BLACK, unitHint = "dB"
                        )
                        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text("METER", fontFamily = MonoFontFamily, fontSize = 7.5.sp, fontWeight = FontWeight.Bold, color = Color(0xFFE0F2FE))
                            Cl1bMeterMode.entries.forEach { m ->
                                HardwareSegBtn(m.label.uppercase(), state.meterMode == m, Color(0xFFFBBF24)) {
                                    KobirV2Store.tubeCl1b.update(pluginId, false) { it.copy(meterMode = m) }
                                }
                            }
                        }
                    }
                    // Bottom Row: ATTACK, RELEASE, A/R SELECT, SIDECHAIN BUS
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        StudioKnob(
                            "ATTACK", state.attackMs, 0.5f..300f, "${"%.1f".format(state.attackMs)}ms",
                            { v -> KobirV2Store.tubeCl1b.update(pluginId, false) { it.copy(attackMs = v) } },
                            defaultValue = 12f, accentColor = Color(0xFFF8FAFC), size = 48.dp, style = StudioKnobStyle.CL1B_BLACK,
                            logarithmic = true, unitHint = "ms"
                        )
                        StudioKnob(
                            "RELEASE", state.releaseSec, 0.05f..10f, "${"%.2f".format(state.releaseSec)}s",
                            { v -> KobirV2Store.tubeCl1b.update(pluginId, false) { it.copy(releaseSec = v) } },
                            defaultValue = 0.25f, accentColor = Color(0xFFF8FAFC), size = 48.dp, style = StudioKnobStyle.CL1B_BLACK,
                            logarithmic = true, unitHint = "s"
                        )
                        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text("A/R SELECT", fontFamily = MonoFontFamily, fontSize = 7.sp, fontWeight = FontWeight.Bold, color = Color(0xFFE0F2FE))
                            Cl1bArMode.entries.forEach { m ->
                                HardwareSegBtn(m.label.uppercase(), state.arMode == m, Color(0xFF38BDF8)) {
                                    KobirV2Store.tubeCl1b.update(pluginId) { it.copy(arMode = m) }
                                }
                            }
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text("SIDECHAIN", fontFamily = MonoFontFamily, fontSize = 7.sp, fontWeight = FontWeight.Bold, color = Color(0xFFE0F2FE))
                            HardwareSegBtn(state.sidechainMode.label.uppercase(), true, Color(0xFF102A3D), activeTextColor = Color(0xFFFDE68A)) {
                                val list = Cl1bSidechainMode.entries
                                val next = list[(list.indexOf(state.sidechainMode) + 1) % list.size]
                                KobirV2Store.tubeCl1b.update(pluginId) { it.copy(sidechainMode = next) }
                            }
                            HardwareSegBtn(if (state.sidechainListen) "SC MON" else "MON OFF", state.sidechainListen, Color(0xFFF97316)) {
                                KobirV2Store.tubeCl1b.update(pluginId, false) { it.copy(sidechainListen = !it.sidechainListen) }
                            }
                        }
                    }
                }

                // Right Column: Illuminated Vintage VU Meter + Orange Jewel Power Lamp
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    VintageAmberVuPanel(
                        label = state.meterMode.label.uppercase(),
                        normValue = needleNorm,
                        peakLit = peakLed,
                        modifier = Modifier.width(136.dp).height(82.dp)
                    )
                    // Glowing Orange Jewel Power Lamp
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(
                                Brush.radialGradient(
                                    if (!state.bypass) listOf(Color(0xFFFEF08A), Color(0xFFF97316), Color(0xFF9A3412))
                                    else listOf(Color(0xFF4B5563), Color(0xFF1F2937))
                                )
                            )
                            .border(2.2.dp, Color(0xFF1E293B), CircleShape)
                            .clickable { KobirV2Store.tubeCl1b.update(pluginId, false) { it.copy(bypass = !it.bypass) } }
                    )
                    Text("GR ${"%.1f".format(vuComp)} dB", fontFamily = MonoFontFamily, fontSize = 8.sp, fontWeight = FontWeight.Bold, color = Color(0xFFFDE68A))
                }
            }

            // Optional collapsible Tube Saturation / Parallel Dry-Wet / M/S / SC Low-Cut drawer
            if (showTubeStrip) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFF0E2538))
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    HardwareSegBtn(if (state.saturationBypass) "SAT OFF" else "TUBE ON", !state.saturationBypass, Color(0xFFF59E0B)) {
                        KobirV2Store.tubeCl1b.update(pluginId) { it.copy(saturationBypass = !it.saturationBypass) }
                    }
                    StudioKnob("DRIVE", state.tubeDrive * 100f, 0f..100f, "${(state.tubeDrive * 100f).roundToInt()}%", { v -> KobirV2Store.tubeCl1b.update(pluginId, false) { it.copy(tubeDrive = v / 100f) } }, size = 34.dp, accentColor = Color(0xFFF59E0B))
                    StudioKnob("EVEN", state.tubeEven * 100f, 0f..100f, "${(state.tubeEven * 100f).roundToInt()}%", { v -> KobirV2Store.tubeCl1b.update(pluginId, false) { it.copy(tubeEven = v / 100f) } }, size = 34.dp, accentColor = Color(0xFFFDE047))
                    StudioKnob("ODD", state.tubeOdd * 100f, 0f..100f, "${(state.tubeOdd * 100f).roundToInt()}%", { v -> KobirV2Store.tubeCl1b.update(pluginId, false) { it.copy(tubeOdd = v / 100f) } }, size = 34.dp, accentColor = Color(0xFFFB923C))
                    StudioKnob("MIX", state.dryWet * 100f, 0f..100f, "${(state.dryWet * 100f).roundToInt()}%", { v -> KobirV2Store.tubeCl1b.update(pluginId, false) { it.copy(dryWet = v / 100f) } }, size = 34.dp, accentColor = Color(0xFF38BDF8))
                    StudioKnob("SC HP", state.sidechainLowCutHz, 20f..350f, "${state.sidechainLowCutHz.roundToInt()}Hz", { v -> KobirV2Store.tubeCl1b.update(pluginId, false) { it.copy(sidechainLowCutHz = v) } }, size = 34.dp, accentColor = Color(0xFF4ADE80))
                    StudioKnob("NOISE", state.analogNoise * 100f, 0f..100f, "${(state.analogNoise * 100f).roundToInt()}%", { v -> KobirV2Store.tubeCl1b.update(pluginId, false) { it.copy(analogNoise = v / 100f) } }, size = 34.dp, accentColor = Color(0xFF94A3B8))
                    HardwareSegBtn(if (state.midSideMode) "M/S" else "ST", state.midSideMode, Color(0xFF38BDF8)) {
                        KobirV2Store.tubeCl1b.update(pluginId) { it.copy(midSideMode = !it.midSideMode) }
                    }
                    HardwareSegBtn("${state.oversampling}x", true, Color(0xFF10B981)) {
                        val n = when (state.oversampling) { 1 -> 2; 2 -> 4; else -> 1 }
                        KobirV2Store.tubeCl1b.update(pluginId) { it.copy(oversampling = n) }
                    }
                }
            }
        }
    }
}
