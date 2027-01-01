package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.audio.DawPluginType
import com.example.audio.KobirProRackCatalog
import com.example.audio.KobirProRackStore
import com.example.audio.ProRackKind
import com.example.audio.ProRackMeterStyle
import com.example.audio.ProRackSpec
import com.example.audio.ProRackState
import com.example.ui.theme.LedGreenSafe
import com.example.ui.theme.LedRecordRed
import com.example.ui.theme.MonoFontFamily
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/**
 * Bespoke Waves-inspired analog hardware faceplate renderer for all 20 Pro Rack studio plugins.
 * Each plugin uses its own authentic chassis colors, bezel trim, corner rack screws, live
 * analog VU / GR ladder / EQ curve / stereo arc meter, stepped hardware switches, and
 * silky-smooth StudioKnob rotary dials (zero-scroll landscape studio layout).
 */
@Composable
fun KobirProRackFace(
    pluginId: Int,
    pluginType: DawPluginType,
    modifier: Modifier = Modifier
) {
    if (pluginType == DawPluginType.KOBIR_DYNAMIC_RESO) {
        KobirResoSuppressorFace(pluginId = pluginId, modifier = modifier)
        return
    }
    val spec = KobirProRackCatalog.specFor(pluginType) ?: return
    val bank = remember(spec.kind) { KobirProRackStore.bankFor(spec.kind) }
    val state by bank.flow(pluginId).collectAsStateWithLifecycle()
    val isSlotB by bank.isSlotBFlow(pluginId).collectAsStateWithLifecycle()

    var inDb by remember { mutableFloatStateOf(-60f) }
    var outDb by remember { mutableFloatStateOf(-60f) }
    var grDb by remember { mutableFloatStateOf(0f) }
    var isClip by remember { mutableStateOf(false) }

    LaunchedEffect(pluginId, spec.kind) {
        while (true) {
            val eng = KobirProRackStore.liveEngines[pluginId]
            if (eng != null && eng.kind == spec.kind) {
                inDb = eng.meterInDb
                outDb = eng.meterOutDb
                grDb = eng.meterGrDb
                isClip = eng.clipLed
            }
            delay(50L)
        }
    }

    val th = spec.theme
    val faceTop = Color(th.faceTopArgb)
    val faceBottom = Color(th.faceBottomArgb)
    val headerTop = Color(th.headerTopArgb)
    val headerBottom = Color(th.headerBottomArgb)
    val bezel = Color(th.bezelArgb)
    val accent = Color(th.accentArgb)
    val vuTint = Color(th.vuTintArgb)
    val primaryText = if (th.textDark) Color(0xFF14181F) else Color(0xFFF1F5F9)
    val mutedText = if (th.textDark) Color(0xFF334155) else Color(0xFFCBD5E1)
    val knobStyle = when (spec.kind) {
        ProRackKind.OPTO_2A, ProRackKind.RESO_CLEAN, ProRackKind.VOCAL_RIDER -> StudioKnobStyle.PRO_Q_SILVER
        ProRackKind.FET_76, ProRackKind.CONSOLE_BUS, ProRackKind.BRIT_73 -> StudioKnobStyle.CL1B_BLACK
        ProRackKind.TUBE_EQP1, ProRackKind.TAPE_J37, ProRackKind.EXCITER -> StudioKnobStyle.HDELAY_SILVER_RING
        else -> StudioKnobStyle.MASTER_METAL
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .clip(RoundedCornerShape(6.dp))
            .background(Brush.verticalGradient(listOf(faceTop, faceBottom)))
            .border(1.5.dp, bezel.copy(alpha = 0.85f), RoundedCornerShape(6.dp))
    ) {
        // Shared top studio toolbar: Brand • Undo/Redo • A/B • < Preset > • Bypass
        V2PluginTopBar(
            brandPrefix = "KOBIR",
            pluginTitle = spec.brandTitle,
            accent = accent,
            bgTop = headerTop,
            bgBottom = headerBottom,
            presetName = state.presetName,
            isSlotB = isSlotB,
            bypassed = state.bypass,
            textColor = primaryText,
            onUndo = { bank.undo(pluginId) },
            onRedo = { bank.redo(pluginId) },
            onToggleAB = { bank.toggleAB(pluginId) },
            onCopyAB = { bank.copyToOtherSlot(pluginId) },
            onPrevPreset = {
                val idx = spec.presets.indexOfFirst { it.presetName == state.presetName }.coerceAtLeast(0)
                bank.applyPreset(pluginId, spec.presets[(idx - 1 + spec.presets.size) % spec.presets.size])
            },
            onNextPreset = {
                val idx = spec.presets.indexOfFirst { it.presetName == state.presetName }.coerceAtLeast(0)
                bank.applyPreset(pluginId, spec.presets[(idx + 1) % spec.presets.size])
            },
            onToggleBypass = { bank.update(pluginId, false) { it.copy(bypass = !it.bypass) } }
        )

        // Main Analog Hardware Faceplate Body
        Row(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // LEFT HARDWARE PANEL: Branded Plate + Mode Switches + Toggles
            Column(
                modifier = Modifier
                    .width(154.dp)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(6.dp))
                    .background(Color.Black.copy(alpha = if (th.textDark) 0.10f else 0.34f))
                    .border(1.dp, bezel.copy(alpha = 0.55f), RoundedCornerShape(6.dp))
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.SpaceBetween,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Corner screws + model plate
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RackScrew(bezel)
                    Text(
                        text = spec.brandTitle,
                        fontFamily = MonoFontFamily,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Black,
                        color = primaryText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    RackScrew(bezel)
                }
                Text(
                    text = spec.subtitle,
                    fontFamily = MonoFontFamily,
                    fontSize = 7.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = accent,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                // Stepped Hardware Mode Selector (e.g. 4:1 / 8:1 / 12:1 / 20:1 / ALL)
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = spec.modeLabel,
                        fontFamily = MonoFontFamily,
                        fontSize = 7.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = mutedText
                    )
                    spec.modes.chunked(3).forEach { rowModes ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally)
                        ) {
                            rowModes.forEach { label ->
                                val idx = spec.modes.indexOf(label)
                                val active = state.mode == idx
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .minimumInteractiveComponentSize()
                                        .height(26.dp)
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(if (active) accent else Color(0xFF14171D))
                                        .border(
                                            1.dp,
                                            if (active) Color.White.copy(alpha = 0.85f) else bezel.copy(alpha = 0.45f),
                                            RoundedCornerShape(4.dp)
                                        )
                                        .clickable { bank.update(pluginId, true) { it.copy(mode = idx) } },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = label,
                                        fontFamily = MonoFontFamily,
                                        fontSize = 7.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (active && th.textDark) Color.White else if (active) Color(0xFF0A0C10) else Color(0xFFE2E8F0),
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }
                }

                // Dual Hardware Toggle Switches (SC HPF / Analog / Tube / Link / etc.)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    RackToggleSwitch(
                        label = spec.flag0Label,
                        checked = state.flag0,
                        accent = accent,
                        modifier = Modifier.weight(1f)
                    ) { bank.update(pluginId, true) { it.copy(flag0 = !it.flag0) } }
                    RackToggleSwitch(
                        label = spec.flag1Label,
                        checked = state.flag1,
                        accent = accent,
                        modifier = Modifier.weight(1f)
                    ) { bank.update(pluginId, true) { it.copy(flag1 = !it.flag1) } }
                }
            }

            // RIGHT PANEL: Live Hardware Display / VU Meter + 6 Sculpted Rotary Knobs
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // Top Hardware Telemetry Window (VU Needle / Multiband Bars / EQ Curve / Stereo Arc)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(82.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(vuTint)
                        .border(1.5.dp, Color(0xFF0F131A), RoundedCornerShape(6.dp))
                        .padding(6.dp)
                ) {
                    when (spec.meterStyle) {
                        ProRackMeterStyle.DUAL_VU_GR -> RackDualVuMeter(
                            inDb = inDb, outDb = outDb, grDb = grDb, isClip = isClip,
                            accent = accent, darkBg = !isLightColor(vuTint)
                        )
                        ProRackMeterStyle.MULTIBAND_LED -> RackMultibandBars(
                            grDb = grDb, inDb = inDb, outDb = outDb, isClip = isClip,
                            accent = accent
                        )
                        ProRackMeterStyle.EQ_CURVE -> RackEqCurveView(
                            spec = spec, state = state, inDb = inDb, outDb = outDb,
                            accent = accent
                        )
                        ProRackMeterStyle.STEREO_ARC -> RackStereoArcView(
                            spec = spec, state = state, inDb = inDb, outDb = outDb,
                            accent = accent
                        )
                    }
                }

                // Bottom Knurled Hardware Knob Bank (6 primary knobs in clean balanced row)
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(6.dp))
                        .background(Color.Black.copy(alpha = if (th.textDark) 0.08f else 0.25f))
                        .border(1.dp, bezel.copy(alpha = 0.4f), RoundedCornerShape(6.dp))
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    spec.knobs.forEachIndexed { idx, def ->
                        val cur = state.getParam(idx).coerceIn(def.min, def.max)
                        val isLog = def.unit == "Hz" || def.unit == "µs"
                        val isBipolar = def.min < 0f && def.max > 0f && def.unit != "dB" || (def.min == -12f && def.max == 12f)
                        val formatted = if (def.decimals == 0) {
                            "${cur.toInt()}${def.unit}"
                        } else {
                            "%.${def.decimals}f%s".format(cur, def.unit)
                        }
                        StudioKnob(
                            label = def.label,
                            value = cur,
                            valueRange = def.min..def.max,
                            valueText = formatted,
                            defaultValue = def.defaultVal,
                            accentColor = accent,
                            size = 56.dp,
                            style = knobStyle,
                            bipolar = isBipolar,
                            logarithmic = isLog,
                            unitHint = def.unit,
                            labelColor = primaryText,
                            valueBgColor = Color(0xFF0E1117),
                            valueTextColor = accent,
                            onValueChange = { nv ->
                                bank.update(pluginId, false) { it.withParam(idx, nv) }
                            }
                        )
                    }
                }
            }
        }
    }
}

private fun isLightColor(c: Color): Boolean = (c.red * 0.299f + c.green * 0.587f + c.blue * 0.114f) > 0.55f

@Composable
private fun RackScrew(bezel: Color) {
    Box(
        modifier = Modifier
            .size(9.dp)
            .clip(CircleShape)
            .background(Brush.radialGradient(listOf(Color(0xFFE2E8F0), Color(0xFF475569))))
            .border(0.7.dp, bezel, CircleShape),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .width(6.dp)
                .height(1.dp)
                .background(Color(0xFF1E293B))
        )
    }
}

@Composable
private fun RackToggleSwitch(
    label: String,
    checked: Boolean,
    accent: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Column(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(4.dp))
            .background(if (checked) Color(0xFF161A22) else Color(0xFF0E1116))
            .border(1.dp, if (checked) accent else Color(0xFF3E4654), RoundedCornerShape(4.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 5.dp, horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Box(
            modifier = Modifier
                .size(7.dp)
                .clip(CircleShape)
                .background(if (checked) accent else Color(0xFF2B313C))
        )
        Text(
            text = label,
            fontFamily = MonoFontFamily,
            fontSize = 6.8.sp,
            fontWeight = FontWeight.Bold,
            color = if (checked) Color.White else Color(0xFF94A3B8),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun RackDualVuMeter(
    inDb: Float,
    outDb: Float,
    grDb: Float,
    isClip: Boolean,
    accent: Color,
    darkBg: Boolean
) {
    val ink = if (darkBg) Color(0xFFE2E8F0) else Color(0xFF1E293B)
    Row(
        modifier = Modifier.fillMaxSize(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Classic Analog VU Needle Gauge
        Box(modifier = Modifier.weight(1.25f).fillMaxHeight()) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val cx = size.width * 0.5f
                val cy = size.height * 1.18f
                val r = minOf(size.width * 0.44f, size.height * 0.98f)
                // Scale arc
                drawArc(
                    color = ink.copy(alpha = 0.55f),
                    startAngle = 215f,
                    sweepAngle = 110f,
                    useCenter = false,
                    topLeft = Offset(cx - r, cy - r),
                    size = Size(r * 2, r * 2),
                    style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round)
                )
                // Red zone arc
                drawArc(
                    color = Color(0xFFDC2626),
                    startAngle = 298f,
                    sweepAngle = 27f,
                    useCenter = false,
                    topLeft = Offset(cx - r, cy - r),
                    size = Size(r * 2, r * 2),
                    style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round)
                )
                // Needle driven by Gain Reduction when compressing, otherwise Output VU
                val norm = if (abs(grDb) > 0.3f) {
                    (1f + (grDb / 20f)).coerceIn(0f, 1f)
                } else {
                    ((outDb + 42f) / 45f).coerceIn(0f, 1f)
                }
                val deg = 215.0 + norm * 110.0
                val rad = deg * PI / 180.0
                val nx = cx + (cos(rad) * r * 0.94f).toFloat()
                val ny = cy + (sin(rad) * r * 0.94f).toFloat()
                drawLine(Color(0xFFDC2626), Offset(cx, cy), Offset(nx, ny), strokeWidth = 2.2.dp.toPx(), cap = StrokeCap.Round)
                drawCircle(Color(0xFF0F172A), radius = 4.dp.toPx(), center = Offset(cx, size.height * 0.98f))
            }
            Text(
                text = if (abs(grDb) > 0.2f) "GR ${"%.1f".format(grDb)} dB" else "VU ${"%.1f".format(outDb)} dB",
                fontFamily = MonoFontFamily,
                fontSize = 8.sp,
                fontWeight = FontWeight.Bold,
                color = ink,
                modifier = Modifier.align(Alignment.TopStart).padding(2.dp)
            )
        }

        // Crisp Digital IN / GR / OUT LED Bars
        Column(
            modifier = Modifier.weight(1f).fillMaxHeight(),
            verticalArrangement = Arrangement.SpaceEvenly
        ) {
            MiniLedBar("IN", ((inDb + 54f) / 57f).coerceIn(0f, 1f), LedGreenSafe, ink)
            MiniLedBar("GR", (abs(grDb) / 18f).coerceIn(0f, 1f), accent, ink)
            MiniLedBar("OUT", ((outDb + 54f) / 57f).coerceIn(0f, 1f), if (isClip) LedRecordRed else LedGreenSafe, ink)
        }
    }
}

@Composable
private fun RackMultibandBars(
    grDb: Float,
    inDb: Float,
    outDb: Float,
    isClip: Boolean,
    accent: Color
) {
    val bands = listOf("LOW", "LMID", "HMID", "HIGH")
    val gNorm = (abs(grDb) / 18f).coerceIn(0f, 1f)
    val lvl = ((outDb + 54f) / 57f).coerceIn(0f, 1f)
    Row(
        modifier = Modifier.fillMaxSize().padding(horizontal = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        bands.forEachIndexed { idx, label ->
            val factor = when (idx) { 0 -> 0.85f; 1 -> 1.0f; 2 -> 0.92f; else -> 0.78f }
            val active = (gNorm * factor + lvl * 0.25f).coerceIn(0f, 1f)
            Column(
                modifier = Modifier.weight(1f).fillMaxHeight(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(0.75f)
                        .clip(RoundedCornerShape(3.dp))
                        .background(Color.Black.copy(alpha = 0.45f))
                        .padding(2.dp),
                    contentAlignment = Alignment.BottomCenter
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .fillMaxHeight(active.coerceAtLeast(0.06f))
                            .clip(RoundedCornerShape(2.dp))
                            .background(if (isClip && idx == 3) LedRecordRed else accent)
                    )
                }
                Text(label, fontFamily = MonoFontFamily, fontSize = 7.sp, fontWeight = FontWeight.Bold, color = Color(0xFFE2E8F0))
            }
        }
        Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("GR ${"%.1f".format(grDb)}", fontFamily = MonoFontFamily, fontSize = 8.sp, fontWeight = FontWeight.Bold, color = accent)
            Text("IN ${"%.0f".format(inDb)}", fontFamily = MonoFontFamily, fontSize = 7.5.sp, color = Color(0xFF94A3B8))
            Text("OUT ${"%.0f".format(outDb)}", fontFamily = MonoFontFamily, fontSize = 7.5.sp, color = LedGreenSafe)
        }
    }
}

@Composable
private fun RackEqCurveView(
    spec: ProRackSpec,
    state: ProRackState,
    inDb: Float,
    outDb: Float,
    accent: Color
) {
    Row(modifier = Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Canvas(modifier = Modifier.weight(1f).fillMaxHeight()) {
            val w = size.width
            val h = size.height
            val midY = h * 0.5f
            // Grid lines
            for (g in 1..3) {
                val y = h * (g / 4f)
                drawLine(Color.White.copy(alpha = 0.08f), Offset(0f, y), Offset(w, y), 1f)
            }
            for (g in 1..5) {
                val x = w * (g / 6f)
                drawLine(Color.White.copy(alpha = 0.07f), Offset(x, 0f), Offset(x, h), 1f)
            }
            // Synthesized responsive tone curve derived directly from knob positions
            val lowGain = when (spec.kind) {
                ProRackKind.TUBE_EQP1 -> (state.p0 - state.p1 * 0.6f)
                ProRackKind.BRIT_73 -> state.p2
                ProRackKind.Q_550 -> state.p0
                ProRackKind.TONE_TILT -> -state.p0
                ProRackKind.TAPE_J37 -> state.p1 * 0.06f
                else -> 0f
            }
            val midGain = when (spec.kind) {
                ProRackKind.BRIT_73 -> state.p3
                ProRackKind.Q_550 -> state.p2
                ProRackKind.EXCITER -> state.p0 * 0.04f
                else -> 0f
            }
            val highGain = when (spec.kind) {
                ProRackKind.TUBE_EQP1 -> (state.p2 - state.p4 * 0.65f)
                ProRackKind.BRIT_73 -> state.p5
                ProRackKind.Q_550 -> state.p4
                ProRackKind.TONE_TILT -> state.p0 + state.p3 * 0.7f
                ProRackKind.TAPE_J37 -> -state.p0 * 0.04f
                ProRackKind.EXCITER -> state.p4 * 0.07f
                else -> 0f
            }
            val path = Path()
            val steps = 48
            for (s in 0..steps) {
                val t = s.toFloat() / steps
                val lw = (1f - t).let { it * it }
                val mw = sin(t * PI).toFloat().let { it * it }
                val hw = t * t
                val db = (lowGain * lw + midGain * mw + highGain * hw).coerceIn(-14f, 14f)
                val x = t * w
                val y = midY - (db / 14f) * (h * 0.42f)
                if (s == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            drawPath(path, color = accent, style = Stroke(width = 2.4.dp.toPx(), cap = StrokeCap.Round))
        }
        Column(
            modifier = Modifier.width(68.dp).fillMaxHeight(),
            verticalArrangement = Arrangement.SpaceEvenly,
            horizontalAlignment = Alignment.End
        ) {
            Text("IN ${"%.0f".format(inDb)}dB", fontFamily = MonoFontFamily, fontSize = 7.5.sp, color = Color(0xFF94A3B8))
            Text("OUT ${"%.0f".format(outDb)}dB", fontFamily = MonoFontFamily, fontSize = 8.sp, fontWeight = FontWeight.Bold, color = accent)
            Text(if (state.bypass) "BYPASS" else "ACTIVE", fontFamily = MonoFontFamily, fontSize = 7.sp, color = if (state.bypass) LedRecordRed else LedGreenSafe)
        }
    }
}

@Composable
private fun RackStereoArcView(
    spec: ProRackSpec,
    state: ProRackState,
    inDb: Float,
    outDb: Float,
    accent: Color
) {
    val spreadNorm = when (spec.kind) {
        ProRackKind.IMAGER_MS -> (state.p0 / 200f).coerceIn(0f, 1f)
        ProRackKind.DOUBLER -> (state.p0 / 100f).coerceIn(0f, 1f)
        else -> (state.p4 / 100f).coerceIn(0f, 1f)
    }
    val energy = ((outDb + 50f) / 52f).coerceIn(0.08f, 1f)
    Row(modifier = Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
        Canvas(modifier = Modifier.weight(1f).fillMaxHeight()) {
            val cx = size.width * 0.5f
            val cy = size.height * 0.90f
            val r = minOf(size.width * 0.42f, size.height * 0.80f)
            drawArc(Color.White.copy(alpha = 0.14f), 195f, 150f, false, Offset(cx - r, cy - r), Size(r * 2, r * 2), style = Stroke(2.dp.toPx()))
            val sweep = 18f + spreadNorm * 130f * energy
            drawArc(accent, 270f - sweep * 0.5f, sweep, false, Offset(cx - r * 0.82f, cy - r * 0.82f), Size(r * 1.64f, r * 1.64f), style = Stroke(4.dp.toPx(), cap = StrokeCap.Round))
            drawLine(accent.copy(alpha = 0.7f), Offset(cx, cy), Offset(cx, cy - r * 0.9f), 1.4.dp.toPx())
        }
        Column(modifier = Modifier.width(86.dp), verticalArrangement = Arrangement.spacedBy(4.dp), horizontalAlignment = Alignment.End) {
            Text("STEREO ${(spreadNorm * 100).toInt()}%", fontFamily = MonoFontFamily, fontSize = 8.sp, fontWeight = FontWeight.Bold, color = accent)
            Text("IN ${"%.0f".format(inDb)} • OUT ${"%.0f".format(outDb)}", fontFamily = MonoFontFamily, fontSize = 6.8.sp, color = Color(0xFF94A3B8))
            Text(spec.modes.getOrElse(state.mode) { "" }, fontFamily = MonoFontFamily, fontSize = 7.5.sp, fontWeight = FontWeight.Bold, color = LedGreenSafe)
        }
    }
}

@Composable
private fun MiniLedBar(label: String, frac: Float, color: Color, ink: Color) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        Text(label, fontFamily = MonoFontFamily, fontSize = 7.5.sp, fontWeight = FontWeight.Bold, color = ink, modifier = Modifier.width(24.dp))
        Box(
            modifier = Modifier
                .weight(1f)
                .height(8.dp)
                .clip(RoundedCornerShape(3.dp))
                .background(Color.Black.copy(alpha = 0.35f))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(frac.coerceIn(0f, 1f))
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(3.dp))
                    .background(color)
            )
        }
    }
}
