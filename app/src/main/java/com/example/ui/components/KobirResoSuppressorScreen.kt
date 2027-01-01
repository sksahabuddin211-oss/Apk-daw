package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.audio.KobirProRackCatalog
import com.example.audio.KobirProRackStore
import com.example.audio.ProRackKind
import com.example.audio.ResoLiveTracker
import com.example.ui.theme.MonoFontFamily
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * Flagship Soothe2-inspired Dynamic Resonance Suppressor interface for Kobir Reso-Clean.
 * Features:
 * - Minimalist obsidian chassis with razor-thin borders
 * - Real-time 40 Hz downward-hanging luminous suppression curve + live input FFT silhouette
 * - Interactive draggable sensitivity/focus bell node right on the graph
 * - Signature large central DEPTH dial, SOFT/HARD mode switch, SHARPNESS, SELECT, SPEED, MIX, TRIM
 * - MID/SIDE toggle and glowing DELTA audition button (hear ONLY removed harshness)
 */
@Composable
fun KobirResoSuppressorFace(
    pluginId: Int,
    modifier: Modifier = Modifier
) {
    val spec = remember { KobirProRackCatalog.specs.first { it.kind == ProRackKind.RESO_CLEAN } }
    val bank = remember { KobirProRackStore.bankFor(ProRackKind.RESO_CLEAN) }
    val state by bank.flow(pluginId).collectAsStateWithLifecycle()
    val isSlotB by bank.isSlotBFlow(pluginId).collectAsStateWithLifecycle()

    val bins = 48
    val specBuf = remember(pluginId) { FloatArray(bins) }
    val carveBuf = remember(pluginId) { FloatArray(bins) }
    var tick by remember(pluginId) { mutableIntStateOf(0) }
    var liveGrDb by remember(pluginId) { mutableFloatStateOf(0f) }

    LaunchedEffect(pluginId) {
        val tracker = ResoLiveTracker.forPlugin(pluginId)
        while (true) {
            tracker.snapshot(specBuf, carveBuf)
            liveGrDb = tracker.liveWorstGrDb
            tick++
            delay(25L) // silky 40 Hz real-time suppression curve
        }
    }

    val bgTop = Color(0xFF151921)
    val bgBottom = Color(0xFF0A0D12)
    val panelBg = Color(0xFF10141B)
    val borderCol = Color(0xFF283140)
    val accentCyan = Color(0xFF7CE8E1)
    val deltaAmber = Color(0xFFFFB454)

    val focusHz = state.p2.coerceIn(1200f, 9000f)
    val sensPct = state.p1.coerceIn(0f, 100f)
    val depthPct = state.p0.coerceIn(0f, 100f)
    val sharp = state.p3.coerceIn(1f, 10f)
    val mixPct = state.p4.coerceIn(0f, 100f)
    val trimDb = state.p5.coerceIn(-12f, 12f)
    val selectPct = state.p6.coerceIn(0f, 100f)
    val speedPct = state.p7.coerceIn(0f, 100f)
    val isHard = state.mode >= 1
    val isMs = state.flag0
    val isDelta = state.flag1

    val specPath = remember { Path() }
    val carvePath = remember { Path() }
    val carveFillPath = remember { Path() }
    val eqPath = remember { Path() }

    Column(
        modifier = modifier
            .fillMaxSize()
            .clip(RoundedCornerShape(6.dp))
            .background(Brush.verticalGradient(listOf(bgTop, bgBottom)))
            .border(1.2.dp, borderCol, RoundedCornerShape(6.dp))
    ) {
        // Minimal Soothe-style top toolbar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(34.dp)
                .background(Color(0xFF12161E))
                .border(0.6.dp, Color(0xFF222A36))
                .padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = "reso",
                fontFamily = MonoFontFamily,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.Black,
                color = if (state.bypass) Color(0xFF64748B) else Color(0xFFEAF2F8),
                letterSpacing = 1.sp
            )
            Text(
                text = "clean",
                fontFamily = MonoFontFamily,
                fontSize = 13.sp,
                fontWeight = FontWeight.Light,
                color = accentCyan.copy(alpha = 0.9f)
            )
            Spacer(Modifier.width(4.dp))

            // Preset switcher pill
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(4.dp))
                    .background(Color(0xFF1B212C))
                    .border(0.7.dp, borderCol, RoundedCornerShape(4.dp))
                    .padding(horizontal = 4.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    "<",
                    color = Color(0xFF94A3B8),
                    fontFamily = MonoFontFamily,
                    fontSize = 10.sp,
                    modifier = Modifier
                        .clickable {
                            val idx = spec.presets.indexOfFirst { it.presetName == state.presetName }.coerceAtLeast(0)
                            bank.applyPreset(pluginId, spec.presets[(idx - 1 + spec.presets.size) % spec.presets.size])
                        }
                        .padding(horizontal = 4.dp)
                )
                Text(
                    text = state.presetName,
                    fontFamily = MonoFontFamily,
                    fontSize = 9.sp,
                    color = Color(0xFFE2E8F0),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    ">",
                    color = Color(0xFF94A3B8),
                    fontFamily = MonoFontFamily,
                    fontSize = 10.sp,
                    modifier = Modifier
                        .clickable {
                            val idx = spec.presets.indexOfFirst { it.presetName == state.presetName }.coerceAtLeast(0)
                            bank.applyPreset(pluginId, spec.presets[(idx + 1) % spec.presets.size])
                        }
                        .padding(horizontal = 4.dp)
                )
            }

            SootheMiniToggle("UNDO", false, Color(0xFF94A3B8)) { bank.undo(pluginId) }
            SootheMiniToggle("REDO", false, Color(0xFF94A3B8)) { bank.redo(pluginId) }
            SootheMiniToggle(if (isSlotB) "B" else "A", true, accentCyan) { bank.toggleAB(pluginId) }

            Spacer(Modifier.weight(1f))

            SootheMiniToggle(if (isMs) "M/S" else "ST", isMs, accentCyan) {
                bank.update(pluginId, false) { it.copy(flag0 = !it.flag0) }
            }
            // Signature glowing DELTA audition button
            SootheMiniToggle("DELTA", isDelta, deltaAmber, modifier = Modifier.testTag("reso_delta_btn")) {
                bank.update(pluginId, false) { it.copy(flag1 = !it.flag1) }
            }
            SootheMiniToggle(if (state.bypass) "BYP" else "ON", !state.bypass, Color(0xFF4ADE80)) {
                bank.update(pluginId, false) { it.copy(bypass = !it.bypass) }
            }
        }

        // Large central interactive suppression canvas
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 6.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(panelBg)
                .border(0.8.dp, borderCol, RoundedCornerShape(6.dp))
        ) {
            val logMin = remember { ln(20.0) }
            val logSpan = remember { ln(20000.0) - ln(20.0) }
            val gridFreqs = remember { listOf(50f, 100f, 200f, 500f, 1000f, 2000f, 5000f, 10000f) }

            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(pluginId) {
                        detectDragGestures { change, _ ->
                            change.consume()
                            val nx = (change.position.x / size.width.coerceAtLeast(1)).coerceIn(0.45f, 0.90f)
                            val ny = (1f - (change.position.y / size.height.coerceAtLeast(1))).coerceIn(0.05f, 0.95f)
                            val newHz = kotlin.math.exp(logMin + logSpan * nx).toFloat().coerceIn(1200f, 9000f)
                            val newSens = (ny * 100f).coerceIn(0f, 100f)
                            bank.update(pluginId, false) { it.copy(p2 = newHz, p1 = newSens) }
                        }
                    }
            ) {
                // Force redraw on 40 Hz telemetry tick inside DrawScope only!
                val frame = tick
                val w = size.width
                val h = size.height
                val topPad = 14f
                val botPad = 20f
                val plotH = (h - topPad - botPad).coerceAtLeast(1f)

                // Horizontal dB lines (0, -3, -6, -9, -12, -18 dB)
                val dbLines = floatArrayOf(0f, -3f, -6f, -9f, -12f, -18f)
                for (db in dbLines) {
                    val y = topPad + (abs(db) / 18f) * plotH
                    drawLine(
                        color = if (db == 0f) Color(0xFF3E4C63) else Color(0xFF1C2330),
                        start = Offset(0f, y),
                        end = Offset(w, y),
                        strokeWidth = if (db == 0f) 1.3f else 0.9f
                    )
                }

                // Vertical log-frequency grid
                for (f in gridFreqs) {
                    val x = (((ln(f.toDouble()) - logMin) / logSpan) * w).toFloat()
                    drawLine(Color(0xFF19202B), Offset(x, topPad), Offset(x, topPad + plotH), 0.9f)
                }

                // 1) Subtle live input spectrum silhouette behind suppression curve
                specPath.reset()
                var startedSpec = false
                for (i in 0 until bins) {
                    val x = (i.toFloat() / (bins - 1)) * w
                    val mag = specBuf[i].coerceIn(0f, 1f)
                    val y = topPad + plotH * (1f - mag * 0.78f)
                    if (!startedSpec) {
                        specPath.moveTo(x, topPad + plotH)
                        specPath.lineTo(x, y)
                        startedSpec = true
                    } else {
                        specPath.lineTo(x, y)
                    }
                }
                if (startedSpec) {
                    specPath.lineTo(w, topPad + plotH)
                    specPath.close()
                    drawPath(
                        path = specPath,
                        brush = Brush.verticalGradient(
                            listOf(Color(0xFF334155).copy(alpha = 0.28f), Color.Transparent),
                            startY = topPad,
                            endY = topPad + plotH
                        )
                    )
                }

                // 2) Interactive Sensitivity Focus Bell Curve (soft warm cream guideline)
                eqPath.reset()
                val bwOct = (1.6f - sharp * 0.11f).coerceIn(0.32f, 1.5f)
                val sensNorm = sensPct / 100f
                for (i in 0 until bins) {
                    val x = (i.toFloat() / (bins - 1)) * w
                    val f = kotlin.math.exp(logMin + logSpan * (i.toDouble() / (bins - 1))).toFloat()
                    val dOct = abs(ln((f / focusHz).toDouble()) / 0.693147).toFloat()
                    val bell = exp(-(dOct * dOct) / (2f * bwOct * bwOct))
                    val y = topPad + plotH * (0.62f - bell * sensNorm * 0.48f)
                    if (i == 0) eqPath.moveTo(x, y) else eqPath.lineTo(x, y)
                }
                drawPath(
                    path = eqPath,
                    color = Color(0xFFFDE68A).copy(alpha = 0.42f),
                    style = Stroke(
                        width = 1.6f,
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 5f))
                    )
                )

                // 3) Iconic Soothe2 Downward Suppression Curve hanging from 0 dB!
                carvePath.reset()
                carveFillPath.reset()
                carveFillPath.moveTo(0f, topPad)
                val curveCol = if (isDelta) deltaAmber else accentCyan
                for (i in 0 until bins) {
                    val x = (i.toFloat() / (bins - 1)) * w
                    val cDb = carveBuf[i].coerceIn(-18f, 0f)
                    val y = topPad + (abs(cDb) / 18f) * plotH
                    if (i == 0) carvePath.moveTo(x, y) else carvePath.lineTo(x, y)
                    carveFillPath.lineTo(x, y)
                }
                carveFillPath.lineTo(w, topPad)
                carveFillPath.close()

                if (!state.bypass) {
                    drawPath(
                        path = carveFillPath,
                        brush = Brush.verticalGradient(
                            listOf(
                                curveCol.copy(alpha = 0.42f),
                                curveCol.copy(alpha = 0.14f),
                                Color.Transparent
                            ),
                            startY = topPad,
                            endY = topPad + plotH
                        )
                    )
                    drawPath(
                        path = carvePath,
                        color = if (isDelta) Color(0xFFFFD8A8) else Color(0xFFE6FFFD),
                        style = Stroke(width = 2.2f, cap = StrokeCap.Round)
                    )
                }

                // 4) Draggable Focus / Sensitivity node handle
                val nodeX = (((ln(focusHz.toDouble()) - logMin) / logSpan) * w).toFloat().coerceIn(16f, w - 16f)
                val nodeY = (topPad + plotH * (0.62f - sensNorm * 0.48f)).coerceIn(topPad + 8f, topPad + plotH - 8f)
                drawCircle(
                    color = Color(0xFFFDE68A).copy(alpha = 0.22f),
                    radius = 18f,
                    center = Offset(nodeX, nodeY)
                )
                drawCircle(
                    color = if (isDelta) deltaAmber else Color(0xFFFDE68A),
                    radius = 7f,
                    center = Offset(nodeX, nodeY)
                )
                drawCircle(
                    color = Color(0xFF0A0D12),
                    radius = 3f,
                    center = Offset(nodeX, nodeY)
                )
                // Keep unused ref alive for lint purity
                if (frame < 0) drawCircle(Color.Transparent, 1f, Offset.Zero)
            }

            // Corner live telemetry HUD badges
            Row(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${(focusHz / 1000f * 10).roundToInt() / 10f} kHz • ${sensPct.roundToInt()}% SENS",
                    fontFamily = MonoFontFamily,
                    fontSize = 8.5.sp,
                    color = Color(0xFFCBD5E1),
                    modifier = Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .background(Color(0xB30E1218))
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                )
                Text(
                    text = if (isDelta) "DELTA" else "${"%.1f".format(liveGrDb)} dB",
                    fontFamily = MonoFontFamily,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (isDelta) deltaAmber else accentCyan,
                    modifier = Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .background(Color(0xD90E1218))
                        .border(0.7.dp, if (isDelta) deltaAmber else accentCyan.copy(alpha = 0.5f), RoundedCornerShape(4.dp))
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                )
            }

            // Frequency axis labels
            Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                listOf("50", "100", "200", "500", "1k", "2k", "5k", "10k", "20k").forEach { lbl ->
                    Text(lbl, fontFamily = MonoFontFamily, fontSize = 7.5.sp, color = Color(0xFF64748B))
                }
            }
        }

        // Bottom Soothe-style ergonomic knob deck (big center DEPTH dial!)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(106.dp)
                .background(Color(0xFF0E1218))
                .border(0.6.dp, Color(0xFF202836))
                .padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            // Left: SOFT/HARD segmented toggle + SHARPNESS & SELECT
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(5.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text("MODE", fontFamily = MonoFontFamily, fontSize = 7.5.sp, color = Color(0xFF64748B), letterSpacing = 1.sp)
                    Column(
                        modifier = Modifier
                            .clip(RoundedCornerShape(5.dp))
                            .background(Color(0xFF171C26))
                            .border(0.8.dp, borderCol, RoundedCornerShape(5.dp))
                    ) {
                        SootheModeChip("SOFT", !isHard, accentCyan) {
                            bank.update(pluginId, false) { it.copy(mode = 0) }
                        }
                        SootheModeChip("HARD", isHard, Color(0xFFF59E0B)) {
                            bank.update(pluginId, false) { it.copy(mode = 1) }
                        }
                    }
                }
                StudioKnob(
                    label = "SHARP",
                    value = sharp,
                    valueRange = 1f..10f,
                    valueText = "%.1f".format(sharp),
                    onValueChange = { v -> bank.update(pluginId, false) { it.copy(p3 = v) } },
                    defaultValue = 4.2f,
                    accentColor = accentCyan,
                    style = StudioKnobStyle.PRO_Q_SILVER,
                    size = 48.dp
                )
                StudioKnob(
                    label = "SELECT",
                    value = selectPct,
                    valueRange = 0f..100f,
                    valueText = "${selectPct.roundToInt()}%",
                    onValueChange = { v -> bank.update(pluginId, false) { it.copy(p6 = v) } },
                    defaultValue = 52f,
                    accentColor = accentCyan,
                    style = StudioKnobStyle.PRO_Q_SILVER,
                    size = 48.dp
                )
            }

            // Center hero: Iconic large DEPTH dial
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(
                        Brush.radialGradient(
                            listOf(
                                (if (isDelta) deltaAmber else accentCyan).copy(alpha = 0.14f),
                                Color.Transparent
                            )
                        )
                    )
                    .padding(horizontal = 12.dp, vertical = 2.dp),
                contentAlignment = Alignment.Center
            ) {
                StudioKnob(
                    label = "DEPTH",
                    value = depthPct,
                    valueRange = 0f..100f,
                    valueText = "${depthPct.roundToInt()}%",
                    onValueChange = { v -> bank.update(pluginId, false) { it.copy(p0 = v) } },
                    defaultValue = 42f,
                    accentColor = if (isDelta) deltaAmber else accentCyan,
                    style = StudioKnobStyle.CL1B_BLACK,
                    size = 66.dp
                )
            }

            // Right: SPEED, MIX, TRIM
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                StudioKnob(
                    label = "SPEED",
                    value = speedPct,
                    valueRange = 0f..100f,
                    valueText = "${speedPct.roundToInt()}%",
                    onValueChange = { v -> bank.update(pluginId, false) { it.copy(p7 = v) } },
                    defaultValue = 45f,
                    accentColor = Color(0xFF93C5FD),
                    style = StudioKnobStyle.PRO_Q_SILVER,
                    size = 48.dp
                )
                StudioKnob(
                    label = "MIX",
                    value = mixPct,
                    valueRange = 0f..100f,
                    valueText = "${mixPct.roundToInt()}%",
                    onValueChange = { v -> bank.update(pluginId, false) { it.copy(p4 = v) } },
                    defaultValue = 100f,
                    accentColor = accentCyan,
                    style = StudioKnobStyle.PRO_Q_SILVER,
                    size = 48.dp
                )
                StudioKnob(
                    label = "TRIM",
                    value = trimDb,
                    valueRange = -12f..12f,
                    valueText = "%+.1f".format(trimDb),
                    onValueChange = { v -> bank.update(pluginId, false) { it.copy(p5 = v) } },
                    defaultValue = 0f,
                    accentColor = Color(0xFFE2E8F0),
                    style = StudioKnobStyle.PRO_Q_SILVER,
                    size = 48.dp
                )
            }
        }
    }
}

@Composable
private fun SootheMiniToggle(
    label: String,
    active: Boolean,
    accent: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(4.dp))
            .background(if (active) accent.copy(alpha = 0.22f) else Color(0xFF1B212C))
            .border(0.8.dp, if (active) accent else Color(0xFF2F3A4A), RoundedCornerShape(4.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 7.dp, vertical = 4.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            fontFamily = MonoFontFamily,
            fontSize = 8.sp,
            fontWeight = FontWeight.Bold,
            color = if (active) accent else Color(0xFF94A3B8)
        )
    }
}

@Composable
private fun SootheModeChip(label: String, active: Boolean, accent: Color, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .width(52.dp)
            .background(if (active) accent.copy(alpha = 0.24f) else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(vertical = 5.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            fontFamily = MonoFontFamily,
            fontSize = 8.5.sp,
            fontWeight = if (active) FontWeight.Black else FontWeight.Medium,
            color = if (active) accent else Color(0xFF64748B)
        )
    }
}
