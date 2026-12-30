package com.example.ui.components

import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.audio.AutoTuneScale
import com.example.audio.DawFxPlugin
import com.example.ui.theme.BrushedSilverDim
import com.example.ui.theme.CyanStudio
import com.example.ui.theme.LedAmberWarn
import com.example.ui.theme.LedGreenSafe
import com.example.ui.theme.LedRecordRed
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.StudioVoid
import kotlin.math.roundToInt

/**
 * Flagship Kobir Vocal Hardware Rack UIs — Wide Landscape Zero-Scroll Full-Screen Edition.
 */

@Composable
fun KobirDeEsserFace(
    plugin: DawFxPlugin,
    grDb: Float,
    onUpdate: ((DawFxPlugin) -> DawFxPlugin) -> Unit
) {
    val accent = Color(0xFFFF8F1F)
    Box(modifier = Modifier.fillMaxSize().padding(2.dp)) {
        WavesRackUnitChassis(
            title = "KOBIR DE-ESSER",
            subtitle = "SPLIT-BAND SIBILANCE PROCESSOR • PRO-DS",
            faceplateTop = Color(0xFFB5BBC4),
            faceplateMid = Color(0xFF939AA4),
            faceplateBottom = Color(0xFF777E89),
            bezelColor = Color(0xFF3E444D),
            titleColor = Color(0xFF14181F),
            accentColor = accent,
            enabled = plugin.enabled,
            onToggleEnabled = { onUpdate { it.copy(enabled = !it.enabled) } },
            fillHeight = true
        ) {
            Row(
                modifier = Modifier.fillMaxSize(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Left: CRT Sibilance Graph + Preset Bank
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    WavesLcdBezel(
                        bgColor = Color(0xFF0A1424),
                        borderAccent = accent,
                        modifier = Modifier.fillMaxWidth().height(166.dp)
                    ) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val w = size.width; val h = size.height
                            for (gx in 1..7) {
                                val x = (gx / 8f) * w
                                drawLine(Color(0xFF1C304D), Offset(x, 0f), Offset(x, h), strokeWidth = 0.8f)
                            }
                            for (gy in 1..3) {
                                val y = (gy / 4f) * h
                                drawLine(Color(0xFF1C304D), Offset(0f, y), Offset(w, y), strokeWidth = 0.8f)
                            }
                            val focusX = ((plugin.deEsserFreqHz - 2500f) / 8500f).coerceIn(0.12f, 0.88f) * w
                            val cutFrac = ((-grDb).coerceIn(0f, 18f) / 18f)
                            drawRect(accent.copy(alpha = 0.16f), Offset(focusX - w * 0.12f, 0f), Size(w * 0.24f, h))
                            drawLine(accent, Offset(focusX, 0f), Offset(focusX, h), strokeWidth = 1.6f)
                            val curve = Path().apply {
                                moveTo(0f, h * 0.32f)
                                lineTo((focusX - w * 0.15f).coerceAtLeast(0f), h * 0.32f)
                                quadraticTo(focusX, h * 0.32f + cutFrac * h * 0.56f + 12f, (focusX + w * 0.15f).coerceAtMost(w), h * 0.32f)
                                lineTo(w, h * 0.32f)
                            }
                            drawPath(curve, if (grDb < -0.5f) LedRecordRed else Color(0xFFFFB64D), style = Stroke(2.4.dp.toPx()))
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("${"%.1f".format(plugin.deEsserFreqHz / 1000f)} kHz BAND", fontFamily = MonoFontFamily, fontSize = 8.sp, fontWeight = FontWeight.Bold, color = accent)
                            Text("ATTEN ${"%.1f".format(grDb)} dB", fontFamily = MonoFontFamily, fontSize = 8.sp, fontWeight = FontWeight.Bold, color = if (grDb < -0.5f) LedRecordRed else Color(0xFF9AC2EC))
                        }
                    }
                    Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        CompactPill("SOFT POP", true, Color(0xFF14181F)) { onUpdate { it.copy(deEsserFreqHz = 6200f, deEsserThresholdDb = -22f, deEsserRangeDb = 8f, enabled = true) } }
                        CompactPill("BRIGHT RAP", true, Color(0xFF14181F)) { onUpdate { it.copy(deEsserFreqHz = 5400f, deEsserThresholdDb = -28f, deEsserRangeDb = 12f, enabled = true) } }
                        CompactPill("CRISP FEMALE", true, Color(0xFF14181F)) { onUpdate { it.copy(deEsserFreqHz = 7400f, deEsserThresholdDb = -25f, deEsserRangeDb = 9f, enabled = true) } }
                    }
                }

                // Right: Vertical Faders + Attenuation Ladder + Freq Knob + Rocker Switch
                Row(
                    modifier = Modifier
                        .weight(1.05f)
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color(0xFF2B3038))
                        .border(1.dp, Color(0xFF535B68), RoundedCornerShape(8.dp))
                        .padding(horizontal = 8.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    WavesVerticalRackFader("THRESH", plugin.deEsserThresholdDb, -48f..-4f, "${plugin.deEsserThresholdDb.roundToInt()}dB", LedAmberWarn, -24f, { v -> onUpdate { it.copy(deEsserThresholdDb = v) } }, height = 128.dp, enabled = plugin.enabled)
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("ATT", fontFamily = MonoFontFamily, fontSize = 8.sp, fontWeight = FontWeight.Bold, color = LedRecordRed)
                        val attNorm = ((-grDb).coerceIn(0f, 18f) / 18f)
                        Box(
                            modifier = Modifier
                                .width(18.dp)
                                .height(128.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .background(Color(0xFF0A0D12))
                                .border(0.8.dp, Color(0xFF474E5A), RoundedCornerShape(4.dp))
                        ) {
                            Column(modifier = Modifier.fillMaxSize().padding(2.dp), verticalArrangement = Arrangement.SpaceBetween) {
                                for (i in 0 until 14) {
                                    val lit = (i / 14f) < attNorm
                                    Box(modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(1.dp)).background(if (lit) LedRecordRed else Color(0xFF281617)))
                                }
                            }
                        }
                        Text("${"%.0f".format(grDb)}", fontFamily = MonoFontFamily, fontSize = 7.5.sp, fontWeight = FontWeight.Bold, color = LedRecordRed)
                    }
                    WavesVerticalRackFader("RANGE", plugin.deEsserRangeDb, 1f..20f, "-${plugin.deEsserRangeDb.roundToInt()}dB", accent, 10f, { v -> onUpdate { it.copy(deEsserRangeDb = v) } }, height = 128.dp, enabled = plugin.enabled)
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        RotaryKnob("FREQ", plugin.deEsserFreqHz, 3000f..10500f, "${"%.1f".format(plugin.deEsserFreqHz / 1000f)}k", { v -> onUpdate { it.copy(deEsserFreqHz = v) } }, defaultValue = 6200f, accentColor = accent, size = 66.dp, enabled = plugin.enabled)
                        WavesRockerSwitch("AUDIO", "SIDECH", plugin.deEsserListen, accent) { listen -> onUpdate { it.copy(deEsserListen = listen) } }
                    }
                }
            }
        }
    }
}

@Composable
fun KobirVocalAirFace(
    plugin: DawFxPlugin,
    onUpdate: ((DawFxPlugin) -> DawFxPlugin) -> Unit
) {
    val accent = Color(0xFFFFB74D)
    Box(modifier = Modifier.fillMaxSize().padding(2.dp)) {
        WavesRackUnitChassis(
            title = "KOBIR VOCAL AIR",
            subtitle = "ANALOG 12AX7 TUBE HARMONIC PRESENCE & SILK EXCITER",
            faceplateTop = Color(0xFFD67D24),
            faceplateMid = Color(0xFFB35E14),
            faceplateBottom = Color(0xFF83420A),
            bezelColor = Color(0xFF3E2208),
            titleColor = Color(0xFF1A0E03),
            accentColor = Color(0xFFFFEA70),
            enabled = plugin.enabled,
            onToggleEnabled = { onUpdate { it.copy(enabled = !it.enabled) } },
            fillHeight = true
        ) {
            Row(
                modifier = Modifier.fillMaxSize(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Left: Glowing Vacuum Tubes + Presets
                Column(modifier = Modifier.weight(0.9f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    WavesLcdBezel(
                        bgColor = Color(0xFF140D08),
                        borderAccent = Color(0xFFFFA733),
                        modifier = Modifier.fillMaxWidth().height(152.dp)
                    ) {
                        Column(
                            modifier = Modifier.fillMaxSize().padding(12.dp),
                            verticalArrangement = Arrangement.SpaceEvenly,
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceEvenly,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                repeat(3) {
                                    val glowStrength = (0.35f + plugin.airShimmer * 0.65f) * if (plugin.enabled) 1f else 0.2f
                                    Box(
                                        modifier = Modifier
                                            .size(44.dp, 68.dp)
                                            .clip(RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp, bottomStart = 5.dp, bottomEnd = 5.dp))
                                            .background(
                                                Brush.radialGradient(
                                                    listOf(
                                                        Color(0xFFFFE082).copy(alpha = glowStrength),
                                                        Color(0xFFE65100).copy(alpha = glowStrength * 0.6f),
                                                        Color(0xFF1A0E08)
                                                    )
                                                )
                                            )
                                            .border(1.2.dp, Color(0xFF6B5B4A), RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp, bottomStart = 5.dp, bottomEnd = 5.dp))
                                    )
                                }
                            }
                            Text("12AX7 TUBE • HARMONIC SILK DRIVE", fontFamily = MonoFontFamily, fontSize = 8.5.sp, fontWeight = FontWeight.Bold, color = LedAmberWarn)
                        }
                    }
                    Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        CompactPill("SILKY LEAD", true, Color(0xFF1A0E03)) { onUpdate { it.copy(airMidGain = 0.22f, airHighGain = 0.48f, airShimmer = 0.24f, mix = 0.75f, enabled = true) } }
                        CompactPill("RADIO POP", true, Color(0xFF1A0E03)) { onUpdate { it.copy(airMidGain = 0.46f, airHighGain = 0.65f, airShimmer = 0.35f, mix = 0.85f, enabled = true) } }
                        CompactPill("SUBTLE GLOW", true, Color(0xFF1A0E03)) { onUpdate { it.copy(airMidGain = 0.14f, airHighGain = 0.28f, airShimmer = 0.15f, mix = 0.55f, enabled = true) } }
                    }
                }

                // Right: 2x2 Hardware Exciter Knobs
                Column(
                    modifier = Modifier
                        .weight(1.1f)
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color(0xFF1E1A16))
                        .border(1.dp, Color(0xFF5A402A), RoundedCornerShape(8.dp))
                        .padding(horizontal = 10.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically)
                ) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                        RotaryKnob("MID AIR", plugin.airMidGain, 0f..1f, "${(plugin.airMidGain * 100).roundToInt()}%", { v -> onUpdate { it.copy(airMidGain = v) } }, defaultValue = 0.28f, accentColor = Color(0xFFFFC14D), size = 68.dp, enabled = plugin.enabled)
                        RotaryKnob("HIGH AIR", plugin.airHighGain, 0f..1f, "${(plugin.airHighGain * 100).roundToInt()}%", { v -> onUpdate { it.copy(airHighGain = v) } }, defaultValue = 0.44f, accentColor = CyanStudio, size = 68.dp, enabled = plugin.enabled)
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                        RotaryKnob("SHIMMER", plugin.airShimmer, 0f..1f, "${(plugin.airShimmer * 100).roundToInt()}%", { v -> onUpdate { it.copy(airShimmer = v) } }, defaultValue = 0.25f, accentColor = accent, size = 62.dp, enabled = plugin.enabled)
                        RotaryKnob("OUT MIX", plugin.mix, 0f..1f, "${(plugin.mix * 100).roundToInt()}%", { v -> onUpdate { it.copy(mix = v) } }, defaultValue = 0.70f, accentColor = LedGreenSafe, size = 62.dp, enabled = plugin.enabled)
                    }
                }
            }
        }
    }
}

@Composable
fun KobirAutoPitchFace(
    plugin: DawFxPlugin,
    onUpdate: ((DawFxPlugin) -> DawFxPlugin) -> Unit
) {
    val accent = Color(0xFF42F587)
    val notes = listOf("C", "C#", "D", "D#", "E", "F", "F#", "G", "G#", "A", "A#", "B")
    Box(modifier = Modifier.fillMaxSize().padding(2.dp)) {
        WavesRackUnitChassis(
            title = "KOBIR AUTO-PITCH",
            subtitle = "REAL-TIME PITCH CORRECTION • ZERO-LATENCY VOCAL TUNE",
            faceplateTop = Color(0xFF3E4B5E),
            faceplateMid = Color(0xFF2D3645),
            faceplateBottom = Color(0xFF202631),
            bezelColor = Color(0xFF141820),
            titleColor = Color(0xFFE4ECF8),
            accentColor = accent,
            enabled = plugin.enabled,
            onToggleEnabled = { onUpdate { it.copy(enabled = !it.enabled) } },
            fillHeight = true
        ) {
            Row(
                modifier = Modifier.fillMaxSize(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Left: CRT Target Key + Keyboard Matrix + Scale Selector
                Column(modifier = Modifier.weight(1.1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    WavesLcdBezel(bgColor = Color(0xFF07111E), borderAccent = accent) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text("TARGET KEY", fontFamily = MonoFontFamily, fontSize = 7.5.sp, color = Color(0xFF7FA3C7))
                                Text("${notes[plugin.pitchKey.coerceIn(0, 11)]} ${plugin.pitchScale.name}", fontFamily = MonoFontFamily, fontSize = 22.sp, fontWeight = FontWeight.Bold, color = accent, letterSpacing = 1.sp)
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text("SPEED", fontFamily = MonoFontFamily, fontSize = 7.5.sp, color = Color(0xFF7FA3C7))
                                Text("${plugin.pitchRetuneMs.roundToInt()} ms", fontFamily = MonoFontFamily, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = CyanStudio)
                            }
                        }
                    }

                    Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        notes.forEachIndexed { idx, label ->
                            val sel = plugin.pitchKey == idx
                            val isSharp = label.contains("#")
                            Box(
                                modifier = Modifier
                                    .width(30.dp)
                                    .height(48.dp)
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(if (sel) accent else if (isSharp) Color(0xFF151920) else Color(0xFFD5DCE6))
                                    .border(1.dp, if (sel) Color.White else Color(0xFF566070), RoundedCornerShape(4.dp))
                                    .clickable { onUpdate { it.copy(pitchKey = idx) } },
                                contentAlignment = Alignment.BottomCenter
                            ) {
                                Text(label, fontFamily = MonoFontFamily, fontSize = 8.sp, fontWeight = FontWeight.Bold, color = if (sel) StudioVoid else if (isSharp) Color(0xFFCBD4E2) else Color(0xFF1A2029), modifier = Modifier.padding(bottom = 5.dp))
                            }
                        }
                    }

                    Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        AutoTuneScale.entries.forEach { sc ->
                            CompactPill(sc.name, true, if (plugin.pitchScale == sc) CyanStudio else BrushedSilverDim) {
                                onUpdate { it.copy(pitchScale = sc) }
                            }
                        }
                    }
                }

                // Right: Knobs + Preset Strip
                Column(
                    modifier = Modifier.weight(0.95f),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color(0xFF1A202B))
                            .border(1.dp, Color(0xFF475469), RoundedCornerShape(8.dp))
                            .padding(vertical = 14.dp, horizontal = 4.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        RotaryKnob("RETUNE", plugin.pitchRetuneMs, 2f..120f, "${plugin.pitchRetuneMs.roundToInt()}ms", { v -> onUpdate { it.copy(pitchRetuneMs = v) } }, defaultValue = 18f, accentColor = accent, size = 66.dp, enabled = plugin.enabled)
                        RotaryKnob("HUMANIZE", plugin.pitchHumanize, 0f..1f, "${(plugin.pitchHumanize * 100).roundToInt()}%", { v -> onUpdate { it.copy(pitchHumanize = v) } }, defaultValue = 0.25f, accentColor = LedAmberWarn, size = 66.dp, enabled = plugin.enabled)
                        RotaryKnob("MIX", plugin.mix, 0f..1f, "${(plugin.mix * 100).roundToInt()}%", { v -> onUpdate { it.copy(mix = v) } }, defaultValue = 0.85f, accentColor = CyanStudio, size = 66.dp, enabled = plugin.enabled)
                    }

                    Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        CompactPill("HARD TUNE", true, accent) { onUpdate { it.copy(pitchRetuneMs = 2f, pitchHumanize = 0f, mix = 1f, enabled = true) } }
                        CompactPill("MODERN POP", true, CyanStudio) { onUpdate { it.copy(pitchRetuneMs = 16f, pitchHumanize = 0.22f, mix = 0.9f, enabled = true) } }
                        CompactPill("NATURAL", true, LedAmberWarn) { onUpdate { it.copy(pitchRetuneMs = 45f, pitchHumanize = 0.55f, mix = 0.65f, enabled = true) } }
                    }
                }
            }
        }
    }
}
