package com.example.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.audio.DawFxPlugin
import com.example.audio.DawPluginType
import com.example.ui.theme.CyanStudio
import com.example.ui.theme.LedAmberWarn
import com.example.ui.theme.LedGreenSafe
import com.example.ui.theme.LedRecordRed
import com.example.ui.theme.MonoFontFamily
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Dispatcher for all 20 KS bandil premium hardware rack GUIs (ZERO banner photos inside opened UIs).
 */
@Composable
fun KsBundlePluginFace(
    plugin: DawFxPlugin,
    grDb: Float,
    outDb: Float,
    onUpdate: ((DawFxPlugin) -> DawFxPlugin) -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(2.dp)
    ) {
        when (plugin.type) {
            DawPluginType.KS_FET76 -> KsFet76Face(plugin, grDb, outDb, onUpdate)
            DawPluginType.KS_SOOTHE_EQ -> KsSootheEqFace(plugin, grDb, onUpdate)
            DawPluginType.KS_DYN_EQ -> KsDynEqFace(plugin, grDb, onUpdate)
            else -> KsBundleFxFace(plugin, grDb, outDb, onUpdate)
        }
    }
}

/** 1. KS FET-76 — Wide Landscape Blackface 1176 FET Compressor (Zero Scroll). */
@Composable
private fun KsFet76Face(p: DawFxPlugin, grDb: Float, outDb: Float, onUpdate: ((DawFxPlugin) -> DawFxPlugin) -> Unit) {
    val gold = Color(0xFFFFD066)
    WavesRackUnitChassis(
        title = "KS FET-76",
        subtitle = "BLACKFACE LIMITING AMPLIFIER • KS PRO",
        faceplateTop = Color(0xFF282B30),
        faceplateMid = Color(0xFF1A1C20),
        faceplateBottom = Color(0xFF101215),
        bezelColor = Color(0xFF565B64),
        titleColor = Color(0xFFF5F7FA),
        accentColor = gold,
        enabled = p.enabled,
        onToggleEnabled = { onUpdate { it.copy(enabled = !it.enabled) } },
        fillHeight = true
    ) {
        Row(
            modifier = Modifier.fillMaxSize(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Left Column: Wide VU Meter + GR Readout + Ratio Pushbuttons
            Column(
                modifier = Modifier.weight(1.05f),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    La2aAnalogVuMeter(
                        valueDb = if (p.ksFlag) outDb else grDb,
                        showOutputMode = p.ksFlag,
                        modifier = Modifier.weight(1f).height(126.dp)
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        WavesRockerSwitch("GR", "OUT", p.ksFlag, gold) { out -> onUpdate { it.copy(ksFlag = out) } }
                        WavesAmberLcdDigits("${"%.1f".format(grDb)}", "dB GR", if (grDb < -6f) LedRecordRed else gold)
                    }
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    listOf("4:1", "8:1", "12:1", "20:1", "ALL").forEachIndexed { idx, lbl ->
                        val sel = p.ksMode == idx
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(4.dp))
                                .background(if (sel) (if (idx == 4) LedRecordRed else gold) else Color(0xFF2B2F36))
                                .border(1.dp, if (sel) Color.White else Color(0xFF606670), RoundedCornerShape(4.dp))
                                .clickable { onUpdate { it.copy(ksMode = idx) } }
                                .padding(vertical = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(lbl, fontFamily = MonoFontFamily, fontSize = 9.sp, fontWeight = FontWeight.Bold, color = if (sel) Color(0xFF0E1014) else Color(0xFFD5DAE2))
                        }
                    }
                }
            }

            // Right Column: 2x2 Large Machined Rotary Knobs (always visible!)
            Column(
                modifier = Modifier
                    .weight(0.95f)
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color(0xFF14171C))
                    .border(1.dp, Color(0xFF424A56), RoundedCornerShape(8.dp))
                    .padding(horizontal = 8.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    RotaryKnob("INPUT", p.ksParamA, 0f..1f, "${((p.ksParamA - 0.35f) * 26f).roundToInt()}dB", { v -> onUpdate { it.copy(ksParamA = v) } }, defaultValue = 0.45f, accentColor = gold, size = 66.dp, enabled = p.enabled)
                    RotaryKnob("OUTPUT", p.ksParamB, 0f..1f, "${((p.ksParamB - 0.45f) * 22f).roundToInt()}dB", { v -> onUpdate { it.copy(ksParamB = v) } }, defaultValue = 0.45f, accentColor = Color(0xFFE5EAF2), size = 66.dp, enabled = p.enabled)
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    RotaryKnob("ATTACK", p.ksParamC, 0f..1f, "${"%.2f".format(0.02f + (1f - p.ksParamC) * 0.8f)}ms", { v -> onUpdate { it.copy(ksParamC = v) } }, defaultValue = 0.6f, accentColor = CyanStudio, size = 66.dp, enabled = p.enabled)
                    RotaryKnob("RELEASE", p.ksParamD, 0f..1f, "${(40f + (1f - p.ksParamD) * 600f).roundToInt()}ms", { v -> onUpdate { it.copy(ksParamD = v) } }, defaultValue = 0.55f, accentColor = LedAmberWarn, size = 66.dp, enabled = p.enabled)
                }
            }
        }
    }
}

/** 2. KS VCA-Bus — SSL G-Bus Battleship Grey Glue Compressor. */
@Composable
private fun KsVcaBusFace(p: DawFxPlugin, grDb: Float, outDb: Float, onUpdate: ((DawFxPlugin) -> DawFxPlugin) -> Unit) {
    val accent = Color(0xFF68B6FF)
    WavesRackUnitChassis(
        title = "KS VCA-BUS",
        subtitle = "MASTER BUS GLUE COMPRESSOR • KS BANDIL",
        faceplateTop = Color(0xFF7D848E),
        faceplateMid = Color(0xFF616873),
        faceplateBottom = Color(0xFF4B525B),
        bezelColor = Color(0xFF252A30),
        titleColor = Color(0xFF10141A),
        accentColor = accent,
        enabled = p.enabled,
        onToggleEnabled = { onUpdate { it.copy(enabled = !it.enabled) } }
    ) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            La2aAnalogVuMeter(valueDb = grDb, showOutputMode = false, modifier = Modifier.weight(1f).height(116.dp))
            Column(verticalArrangement = Arrangement.spacedBy(6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                WavesRockerSwitch("MAN", "AUTO", p.ksFlag, LedGreenSafe) { a -> onUpdate { it.copy(ksFlag = a) } }
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    listOf("2", "4", "10").forEachIndexed { i, r ->
                        CompactPill(r, true, if (p.ksMode % 3 == i) accent else Color(0xFF20252C)) { onUpdate { it.copy(ksMode = i) } }
                    }
                }
            }
        }
        KsKnobRow(
            listOf(
                KsKnobSpec("THRESH", p.ksParamA, "${(-32f + p.ksParamA * 28f).roundToInt()}dB", accent, 0.5f) { v -> onUpdate { it.copy(ksParamA = v) } },
                KsKnobSpec("RELEASE", p.ksParamB, if (p.ksFlag) "AUTO" else "${(80f + p.ksParamB * 920f).roundToInt()}ms", LedAmberWarn, 0.35f) { v -> onUpdate { it.copy(ksParamB = v) } },
                KsKnobSpec("ATTACK", p.ksParamC, "${(0.3f + p.ksParamC * 28f).roundToInt()}ms", Color(0xFF10141A), 0.35f) { v -> onUpdate { it.copy(ksParamC = v) } },
                KsKnobSpec("MAKEUP", p.ksParamD, "+${(p.ksParamD * 14f).roundToInt()}dB", LedGreenSafe, 0.25f) { v -> onUpdate { it.copy(ksParamD = v) } }
            ),
            enabled = p.enabled
        )
    }
}

/** 3. KS Vari-Mu — Vintage Fairchild 670-style Warm Brass/Olive Tube Comp. */
@Composable
private fun KsVariMuFace(p: DawFxPlugin, grDb: Float, outDb: Float, onUpdate: ((DawFxPlugin) -> DawFxPlugin) -> Unit) {
    val brass = Color(0xFFE9B96E)
    WavesRackUnitChassis(
        title = "KS VARI-MU",
        subtitle = "TUBE VARIABLE-MU LEVELER • KS BANDIL",
        faceplateTop = Color(0xFF5D4D3A),
        faceplateMid = Color(0xFF423628),
        faceplateBottom = Color(0xFF2A2117),
        bezelColor = Color(0xFF1A140D),
        titleColor = Color(0xFFF6E7CE),
        accentColor = brass,
        enabled = p.enabled,
        onToggleEnabled = { onUpdate { it.copy(enabled = !it.enabled) } }
    ) {
        La2aAnalogVuMeter(valueDb = grDb, showOutputMode = false, modifier = Modifier.fillMaxWidth().height(122.dp))
        Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            for (tc in 0..5) {
                CompactPill("TC ${tc + 1}", true, if (p.ksMode == tc) brass else Color(0xFF9E9282)) { onUpdate { it.copy(ksMode = tc) } }
            }
        }
        KsKnobRow(
            listOf(
                KsKnobSpec("IN GAIN", p.ksParamA, "${((p.ksParamA - 0.3f) * 20f).roundToInt()}dB", brass, 0.45f) { v -> onUpdate { it.copy(ksParamA = v) } },
                KsKnobSpec("THRESH", p.ksParamB, "${(-4f - p.ksParamB * 26f).roundToInt()}dB", LedAmberWarn, 0.45f) { v -> onUpdate { it.copy(ksParamB = v) } },
                KsKnobSpec("WARMTH", p.ksParamC, "${(p.ksParamC * 100).roundToInt()}%", Color(0xFFFF8C42), 0.35f) { v -> onUpdate { it.copy(ksParamC = v) } },
                KsKnobSpec("OUTPUT", p.ksParamD, "${((p.ksParamD - 0.4f) * 16f).roundToInt()}dB", LedGreenSafe, 0.45f) { v -> onUpdate { it.copy(ksParamD = v) } }
            ),
            enabled = p.enabled
        )
    }
}

/** 4. KS Opto-Tube — CL-1B Classic Royal Blue Optical Tube Compressor. */
@Composable
private fun KsOptoTubeFace(p: DawFxPlugin, grDb: Float, outDb: Float, onUpdate: ((DawFxPlugin) -> DawFxPlugin) -> Unit) {
    val accent = Color(0xFF7FD1FF)
    WavesRackUnitChassis(
        title = "KS OPTO-TUBE",
        subtitle = "SILKY OPTICAL VOCAL TUBE COMP • KS BANDIL",
        faceplateTop = Color(0xFF285582),
        faceplateMid = Color(0xFF1E4266),
        faceplateBottom = Color(0xFF142E47),
        bezelColor = Color(0xFF0D1D2E),
        titleColor = Color(0xFFEDF5FF),
        accentColor = accent,
        enabled = p.enabled,
        onToggleEnabled = { onUpdate { it.copy(enabled = !it.enabled) } }
    ) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            La2aAnalogVuMeter(valueDb = grDb, showOutputMode = false, modifier = Modifier.weight(1f).height(118.dp))
            DualLedLadderMeter(peakDbL = outDb, peakDbR = outDb, stereo = false, segments = 16, modifier = Modifier.width(18.dp).height(118.dp))
        }
        KsKnobRow(
            listOf(
                KsKnobSpec("THRESH", p.ksParamA, "${(-4f - p.ksParamA * 32f).roundToInt()}dB", accent, 0.45f) { v -> onUpdate { it.copy(ksParamA = v) } },
                KsKnobSpec("GAIN", p.ksParamB, "${((p.ksParamB - 0.35f) * 18f).roundToInt()}dB", LedAmberWarn, 0.45f) { v -> onUpdate { it.copy(ksParamB = v) } },
                KsKnobSpec("TUBE SAT", p.ksParamC, "${(p.ksParamC * 100).roundToInt()}%", Color(0xFFFF9F43), 0.3f) { v -> onUpdate { it.copy(ksParamC = v) } },
                KsKnobSpec("MIX", p.ksParamD, "${(p.ksParamD * 100).roundToInt()}%", LedGreenSafe, 0.85f) { v -> onUpdate { it.copy(ksParamD = v) } }
            ),
            enabled = p.enabled
        )
    }
}

/** 5. KS Multiband — 3-Band Crossover Dynamics Rack with 3 Vertical Faders. */
@Composable
private fun KsMultibandFace(p: DawFxPlugin, grDb: Float, onUpdate: ((DawFxPlugin) -> DawFxPlugin) -> Unit) {
    val accent = Color(0xFF4BE3C1)
    WavesRackUnitChassis(
        title = "KS MULTIBAND",
        subtitle = "3-BAND CROSSOVER DYNAMICS • KS BANDIL",
        faceplateTop = Color(0xFF3E4A56),
        faceplateMid = Color(0xFF2B343E),
        faceplateBottom = Color(0xFF1D242B),
        bezelColor = Color(0xFF101418),
        titleColor = Color(0xFFEAF3FA),
        accentColor = accent,
        enabled = p.enabled,
        onToggleEnabled = { onUpdate { it.copy(enabled = !it.enabled) } }
    ) {
        WavesLcdBezel(bgColor = Color(0xFF07111A), borderAccent = accent, modifier = Modifier.height(72.dp)) {
            Row(modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("LOW < 240Hz", fontFamily = MonoFontFamily, fontSize = 8.5.sp, color = LedAmberWarn, fontWeight = FontWeight.Bold)
                Text("MID 240-3.2k", fontFamily = MonoFontFamily, fontSize = 8.5.sp, color = accent, fontWeight = FontWeight.Bold)
                Text("HIGH > 3.2k", fontFamily = MonoFontFamily, fontSize = 8.5.sp, color = CyanStudio, fontWeight = FontWeight.Bold)
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(Color(0xFF161B21)).border(1.dp, Color(0xFF43505E), RoundedCornerShape(8.dp)).padding(vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            WavesVerticalRackFader("LOW COMP", p.ksParamA, 0f..1f, "${(p.ksParamA * 100).roundToInt()}%", LedAmberWarn, 0.45f, { v -> onUpdate { it.copy(ksParamA = v) } }, height = 122.dp, enabled = p.enabled)
            WavesVerticalRackFader("MID COMP", p.ksParamB, 0f..1f, "${(p.ksParamB * 100).roundToInt()}%", accent, 0.45f, { v -> onUpdate { it.copy(ksParamB = v) } }, height = 122.dp, enabled = p.enabled)
            WavesVerticalRackFader("HI COMP", p.ksParamC, 0f..1f, "${(p.ksParamC * 100).roundToInt()}%", CyanStudio, 0.45f, { v -> onUpdate { it.copy(ksParamC = v) } }, height = 122.dp, enabled = p.enabled)
            WavesVerticalRackFader("MAKEUP", p.ksParamD, 0f..1f, "+${(p.ksParamD * 10f).roundToInt()}dB", LedGreenSafe, 0.2f, { v -> onUpdate { it.copy(ksParamD = v) } }, height = 122.dp, enabled = p.enabled)
        }
        Text("PEAK GR: ${"%.1f".format(grDb)} dB", fontFamily = MonoFontFamily, fontSize = 8.5.sp, fontWeight = FontWeight.Bold, color = LedAmberWarn, modifier = Modifier.align(Alignment.CenterHorizontally))
    }
}

/** 6. KS Soothe-EQ — Wide Landscape Dynamic Resonance Suppressor (Zero Scroll). */
@Composable
private fun KsSootheEqFace(p: DawFxPlugin, grDb: Float, onUpdate: ((DawFxPlugin) -> DawFxPlugin) -> Unit) {
    val accent = Color(0xFF42F0FF)
    val inf = rememberInfiniteTransition(label = "soothe_spec")
    val phase by inf.animateFloat(0f, (2f * PI).toFloat(), infiniteRepeatable(tween(2400, easing = LinearEasing), RepeatMode.Restart), label = "ph")

    WavesRackUnitChassis(
        title = "KS SOOTHE-EQ",
        subtitle = "DYNAMIC RESONANCE SUPPRESSOR • KS PRO",
        faceplateTop = Color(0xFF283142),
        faceplateMid = Color(0xFF1D2432),
        faceplateBottom = Color(0xFF131824),
        bezelColor = Color(0xFF435370),
        titleColor = Color(0xFFEAF4FF),
        accentColor = accent,
        enabled = p.enabled,
        onToggleEnabled = { onUpdate { it.copy(enabled = !it.enabled) } },
        fillHeight = true
    ) {
        Row(
            modifier = Modifier.fillMaxSize(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            WavesLcdBezel(
                bgColor = Color(0xFF060E1A),
                borderAccent = accent,
                modifier = Modifier.weight(1.15f).height(206.dp)
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val w = size.width; val h = size.height
                    for (gx in 1..7) drawLine(Color(0xFF12233B), Offset(w * gx / 8f, 0f), Offset(w * gx / 8f, h), strokeWidth = 0.8f)
                    drawLine(Color(0xFF284770), Offset(0f, h * 0.22f), Offset(w, h * 0.22f), strokeWidth = 1.2f)
                    val suppressFrac = ((-grDb).coerceIn(0f, 16f) / 16f) * 0.6f + p.ksParamA * 0.28f
                    val sharp = 1.2f + p.ksParamB * 2.5f
                    val curve = Path(); val fill = Path()
                    val steps = 96
                    for (i in 0..steps) {
                        val t = i.toFloat() / steps
                        val x = t * w
                        var dip = 0f
                        val centers = floatArrayOf(0.24f, 0.42f, 0.56f, 0.72f, 0.84f)
                        centers.forEachIndexed { idx, c ->
                            val d = (t - c) * sharp * 7.5f
                            val pulse = 0.62f + 0.38f * sin(phase + idx * 1.4f).toFloat()
                            dip += exp(-d * d) * pulse
                        }
                        val y = h * 0.22f + (dip * suppressFrac * h * 0.52f).coerceAtMost(h * 0.72f)
                        if (i == 0) {
                            curve.moveTo(x, y); fill.moveTo(x, h * 0.22f); fill.lineTo(x, y)
                        } else {
                            curve.lineTo(x, y); fill.lineTo(x, y)
                        }
                    }
                    fill.lineTo(w, h * 0.22f); fill.close()
                    drawPath(fill, Brush.verticalGradient(listOf(accent.copy(alpha = 0.45f), Color(0xFF7B61FF).copy(alpha = 0.14f))))
                    drawPath(curve, Color(0xFF9BF6FF), style = Stroke(2.2.dp.toPx(), cap = StrokeCap.Round))
                }
                Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(if (p.ksMode == 0) "SOFT MODE" else "HARD MODE", fontFamily = MonoFontFamily, fontSize = 8.sp, fontWeight = FontWeight.Bold, color = accent)
                    Text("SUPPRESS ${"%.1f".format(grDb)} dB", fontFamily = MonoFontFamily, fontSize = 8.sp, fontWeight = FontWeight.Bold, color = if (grDb < -1f) LedAmberWarn else Color(0xFF8AB8E6))
                }
            }
            Column(
                modifier = Modifier.weight(0.95f),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    WavesRockerSwitch("SOFT", "HARD", p.ksMode == 1, accent) { h -> onUpdate { it.copy(ksMode = if (h) 1 else 0) } }
                    WavesRockerSwitch("AUDIO", "DELTA", p.ksFlag, LedAmberWarn) { d -> onUpdate { it.copy(ksFlag = d) } }
                }
                KsKnobRow(
                    listOf(
                        KsKnobSpec("DEPTH", p.ksParamA, "${(2f + p.ksParamA * 14f).roundToInt()}dB", accent, 0.5f) { v -> onUpdate { it.copy(ksParamA = v) } },
                        KsKnobSpec("SHARP", p.ksParamB, "${"%.1f".format(1.6f + p.ksParamB * 4.5f)}Q", Color(0xFF9A7BFF), 0.5f) { v -> onUpdate { it.copy(ksParamB = v) } },
                        KsKnobSpec("SELECT", p.ksParamC, "${(p.ksParamC * 100).roundToInt()}%", LedAmberWarn, 0.55f) { v -> onUpdate { it.copy(ksParamC = v) } }
                    ),
                    enabled = p.enabled
                )
            }
        }
    }
}

/** 7. KS Dyn-EQ — Wide Landscape Dynamic Mastering EQ (Zero Scroll). */
@Composable
private fun KsDynEqFace(p: DawFxPlugin, grDb: Float, onUpdate: ((DawFxPlugin) -> DawFxPlugin) -> Unit) {
    val accent = Color(0xFF56FF9C)
    val freqHz = (200f * 40f.pow(p.ksParamA.coerceIn(0f, 1f))).roundToInt()
    WavesRackUnitChassis(
        title = "KS DYN-EQ",
        subtitle = "DYNAMIC MASTERING EQUALIZER • KS PRO",
        faceplateTop = Color(0xFF333942),
        faceplateMid = Color(0xFF23272E),
        faceplateBottom = Color(0xFF171A20),
        bezelColor = Color(0xFF4F5A6B),
        titleColor = Color(0xFFEAF2FA),
        accentColor = accent,
        enabled = p.enabled,
        onToggleEnabled = { onUpdate { it.copy(enabled = !it.enabled) } },
        fillHeight = true
    ) {
        Row(
            modifier = Modifier.fillMaxSize(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            WavesLcdBezel(
                bgColor = Color(0xFF071216),
                borderAccent = accent,
                modifier = Modifier.weight(1.1f).height(206.dp)
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val w = size.width; val h = size.height
                    val midY = h * 0.5f
                    drawLine(Color(0xFF1F3830), Offset(0f, midY), Offset(w, midY), strokeWidth = 1.2f)
                    val cx = p.ksParamA.coerceIn(0.08f, 0.92f) * w
                    val qW = (0.28f - p.ksParamD * 0.18f) * w
                    val dir = if (p.ksMode == 1) -1f else 1f
                    val maxSwing = (p.ksParamB * 0.42f) * h * dir
                    val curSwing = (abs(grDb) / 14f).coerceIn(0.08f, 1f) * maxSwing
                    val pth = Path().apply {
                        moveTo(0f, midY); lineTo((cx - qW).coerceAtLeast(0f), midY)
                        quadraticTo(cx, midY + curSwing * 1.4f, (cx + qW).coerceAtMost(w), midY); lineTo(w, midY)
                    }
                    drawPath(pth, accent, style = Stroke(2.4.dp.toPx()))
                    drawCircle(accent, 6.dp.toPx(), Offset(cx, midY + curSwing * 0.7f))
                }
                Text("${freqHz} Hz • DYN ${"%.1f".format(grDb)}dB", fontFamily = MonoFontFamily, fontSize = 8.5.sp, fontWeight = FontWeight.Bold, color = accent, modifier = Modifier.padding(8.dp))
            }
            Column(
                modifier = Modifier.weight(0.95f),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                WavesRockerSwitch("DYN CUT", "DYN BOOST", p.ksMode == 1, accent) { b -> onUpdate { it.copy(ksMode = if (b) 1 else 0) } }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color(0xFF14171C))
                        .border(1.dp, Color(0xFF424A56), RoundedCornerShape(8.dp))
                        .padding(vertical = 8.dp, horizontal = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                        RotaryKnob("FREQ", p.ksParamA, 0f..1f, "${freqHz}Hz", { v -> onUpdate { it.copy(ksParamA = v) } }, defaultValue = 0.52f, accentColor = accent, size = 60.dp, enabled = p.enabled)
                        RotaryKnob("RANGE", p.ksParamB, 0f..1f, "${(2f + p.ksParamB * 14f).roundToInt()}dB", { v -> onUpdate { it.copy(ksParamB = v) } }, defaultValue = 0.45f, accentColor = LedAmberWarn, size = 60.dp, enabled = p.enabled)
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                        RotaryKnob("THRESH", p.ksParamC, 0f..1f, "${(-36f + p.ksParamC * 28f).roundToInt()}dB", { v -> onUpdate { it.copy(ksParamC = v) } }, defaultValue = 0.45f, accentColor = CyanStudio, size = 60.dp, enabled = p.enabled)
                        RotaryKnob("Q", p.ksParamD, 0f..1f, "${"%.1f".format(0.8f + p.ksParamD * 3.8f)}", { v -> onUpdate { it.copy(ksParamD = v) } }, defaultValue = 0.35f, accentColor = Color(0xFFCED6E0), size = 60.dp, enabled = p.enabled)
                    }
                }
            }
        }
    }
}

/** 8. KS Pultec-EQ — Iconic Blue-Black EQP-1A Passive Tube Program EQ. */
@Composable
private fun KsPultecEqFace(p: DawFxPlugin, onUpdate: ((DawFxPlugin) -> DawFxPlugin) -> Unit) {
    val cream = Color(0xFFF6EFE0)
    WavesRackUnitChassis(
        title = "KS PULTEC-EQ",
        subtitle = "PASSIVE TUBE PROGRAM EQUALIZER • KS BANDIL",
        faceplateTop = Color(0xFF28476E),
        faceplateMid = Color(0xFF1E3757),
        faceplateBottom = Color(0xFF14263D),
        bezelColor = Color(0xFF7B8794),
        titleColor = cream,
        accentColor = LedAmberWarn,
        enabled = p.enabled,
        onToggleEnabled = { onUpdate { it.copy(enabled = !it.enabled) } }
    ) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            listOf("30Hz", "60Hz", "100Hz", "160Hz").forEachIndexed { i, lbl ->
                CompactPill(lbl, true, if (p.ksMode % 4 == i) LedAmberWarn else Color(0xFF9EB4CC)) { onUpdate { it.copy(ksMode = i) } }
            }
        }
        KsKnobRow(
            listOf(
                KsKnobSpec("LO BOOST", p.ksParamA, "+${(p.ksParamA * 10f).roundToInt()}dB", cream, 0.3f) { v -> onUpdate { it.copy(ksParamA = v) } },
                KsKnobSpec("LO ATTEN", p.ksParamB, "-${(p.ksParamB * 9f).roundToInt()}dB", LedAmberWarn, 0.15f) { v -> onUpdate { it.copy(ksParamB = v) } },
                KsKnobSpec("HI BOOST", p.ksParamC, "+${(p.ksParamC * 12f).roundToInt()}dB", CyanStudio, 0.35f) { v -> onUpdate { it.copy(ksParamC = v) } },
                KsKnobSpec("HI ATTEN", p.ksParamD, "-${(p.ksParamD * 8f).roundToInt()}dB", LedRecordRed, 0.1f) { v -> onUpdate { it.copy(ksParamD = v) } }
            ),
            enabled = p.enabled
        )
    }
}

/** 9. KS Tilt-EQ — Musical Single-Axis Spectral Tilt Rack. */
@Composable
private fun KsTiltEqFace(p: DawFxPlugin, onUpdate: ((DawFxPlugin) -> DawFxPlugin) -> Unit) {
    val accent = Color(0xFFFFB84D)
    val tilt = (p.ksParamA - 0.5f) * 16f
    WavesRackUnitChassis(
        title = "KS TILT-EQ",
        subtitle = "SPECTRAL TONE BALANCE • KS BANDIL",
        faceplateTop = Color(0xFF6B655D),
        faceplateMid = Color(0xFF4F4A43),
        faceplateBottom = Color(0xFF38342E),
        bezelColor = Color(0xFF211E1A),
        titleColor = Color(0xFFFFF5E0),
        accentColor = accent,
        enabled = p.enabled,
        onToggleEnabled = { onUpdate { it.copy(enabled = !it.enabled) } }
    ) {
        WavesLcdBezel(bgColor = Color(0xFF12100C), borderAccent = accent, modifier = Modifier.height(102.dp)) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val w = size.width; val h = size.height
                drawLine(Color(0xFF332D24), Offset(0f, h * 0.5f), Offset(w, h * 0.5f), strokeWidth = 1f)
                val dy = (tilt / 10f) * h * 0.34f
                drawLine(accent, Offset(12f, h * 0.5f + dy), Offset(w - 12f, h * 0.5f - dy), strokeWidth = 3.dp.toPx(), cap = StrokeCap.Round)
            }
        }
        KsKnobRow(
            listOf(
                KsKnobSpec("TILT", p.ksParamA, "${"%.1f".format(tilt)}dB", accent, 0.5f) { v -> onUpdate { it.copy(ksParamA = v) } },
                KsKnobSpec("AIR", p.ksParamB, "${"%.1f".format((p.ksParamB - 0.5f) * 10f)}dB", CyanStudio, 0.5f) { v -> onUpdate { it.copy(ksParamB = v) } },
                KsKnobSpec("PIVOT", p.ksParamC, "${(400f + p.ksParamC * 2200f).roundToInt()}Hz", LedGreenSafe, 0.45f) { v -> onUpdate { it.copy(ksParamC = v) } }
            ),
            enabled = p.enabled
        )
    }
}

/** 10. KS MidSide-EQ — Stereo Mid/Side Mastering EQ Rack. */
@Composable
private fun KsMidSideEqFace(p: DawFxPlugin, onUpdate: ((DawFxPlugin) -> DawFxPlugin) -> Unit) {
    val accent = Color(0xFFC48CFF)
    WavesRackUnitChassis(
        title = "KS MIDSIDE-EQ",
        subtitle = "STEREO MID/SIDE MASTERING EQ • KS BANDIL",
        faceplateTop = Color(0xFF423B52),
        faceplateMid = Color(0xFF2E293B),
        faceplateBottom = Color(0xFF1F1B29),
        bezelColor = Color(0xFF14111A),
        titleColor = Color(0xFFF3ECFF),
        accentColor = accent,
        enabled = p.enabled,
        onToggleEnabled = { onUpdate { it.copy(enabled = !it.enabled) } }
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(Color(0xFF1A1622)).border(1.dp, accent.copy(alpha = 0.5f), RoundedCornerShape(8.dp)).padding(vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            WavesVerticalRackFader("MID LO", p.ksParamA, 0f..1f, "${"%.1f".format((p.ksParamA - 0.5f) * 14f)}dB", LedGreenSafe, 0.5f, { v -> onUpdate { it.copy(ksParamA = v) } }, height = 122.dp, enabled = p.enabled)
            WavesVerticalRackFader("MID HI", p.ksParamB, 0f..1f, "${"%.1f".format((p.ksParamB - 0.5f) * 14f)}dB", CyanStudio, 0.5f, { v -> onUpdate { it.copy(ksParamB = v) } }, height = 122.dp, enabled = p.enabled)
            WavesVerticalRackFader("SIDE LO", p.ksParamC, 0f..1f, "${"%.1f".format((p.ksParamC - 0.5f) * 14f)}dB", LedAmberWarn, 0.5f, { v -> onUpdate { it.copy(ksParamC = v) } }, height = 122.dp, enabled = p.enabled)
            WavesVerticalRackFader("SIDE AIR", p.ksParamD, 0f..1f, "${"%.1f".format((p.ksParamD - 0.5f) * 16f)}dB", accent, 0.5f, { v -> onUpdate { it.copy(ksParamD = v) } }, height = 122.dp, enabled = p.enabled)
        }
    }
}

internal data class KsKnobSpec(
    val label: String,
    val value: Float,
    val text: String,
    val accent: Color,
    val defaultValue: Float,
    val onChange: (Float) -> Unit
)

@Composable
internal fun KsKnobRow(specs: List<KsKnobSpec>, enabled: Boolean) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(Color(0xFF14171C))
            .border(1.dp, Color(0xFF424A56), RoundedCornerShape(8.dp))
            .padding(vertical = 12.dp, horizontal = 4.dp),
        horizontalArrangement = Arrangement.SpaceEvenly
    ) {
        val kSize = if (specs.size >= 4) 60.dp else 72.dp
        specs.forEach { s ->
            RotaryKnob(s.label, s.value, 0f..1f, s.text, s.onChange, defaultValue = s.defaultValue, accentColor = s.accent, size = kSize, enabled = enabled)
        }
    }
}
