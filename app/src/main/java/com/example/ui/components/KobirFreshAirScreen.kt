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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material3.Icon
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.audio.BuiltInFreshAirPresets
import com.example.audio.FreshAirFlavor
import com.example.audio.KobirV2Store
import com.example.ui.theme.MonoFontFamily
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/**
 * KOBIR FRESH AIR — Reference-matched Intelligent Dynamic Air & Harmonic Enhancer UI.
 * Dark graphite top panel with curved luminous arc Peak/RMS/Clip meter,
 * crisp micro-textured silver-white lower deck with two oversized white MID AIR & HIGH AIR knobs,
 * cyan/teal halo arcs, center LINK button, POWER switch, TRIM knob, and collapsible HARM drawer.
 */
@Composable
fun KobirFreshAirFace(
    pluginId: Int,
    modifier: Modifier = Modifier
) {
    val state by KobirV2Store.freshAir.flow(pluginId).collectAsStateWithLifecycle()
    val isSlotB by KobirV2Store.freshAir.isSlotBFlow(pluginId).collectAsStateWithLifecycle()

    var showHarmDrawer by remember { mutableStateOf(false) }
    var peakDb by remember { mutableFloatStateOf(-60f) }
    var rmsDb by remember { mutableFloatStateOf(-60f) }
    var holdDb by remember { mutableFloatStateOf(-60f) }
    var isClip by remember { mutableStateOf(false) }
    var airBoostPct by remember { mutableFloatStateOf(0f) }
    var sibGuardDb by remember { mutableFloatStateOf(0f) }
    var autoTrimDb by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(pluginId) {
        while (true) {
            val eng = KobirV2Store.liveFreshAir[pluginId]
            if (eng != null) {
                peakDb = eng.meterPeakDb
                rmsDb = eng.meterRmsDb
                holdDb = eng.meterPeakHoldDb
                isClip = eng.isClipping
                airBoostPct = (eng.airBoostAmt * 100f).coerceIn(0f, 100f)
                sibGuardDb = eng.sibGuardDb
                autoTrimDb = eng.autoTrimDb
            }
            delay(45)
        }
    }

    val presetIdx = BuiltInFreshAirPresets.indexOfFirst { it.presetName == state.presetName }.coerceAtLeast(0)

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFFDCE6EC))
            .verticalScroll(rememberScrollState())
    ) {
        V2PluginTopBar(
            brandPrefix = "KOBIR",
            pluginTitle = "FRESH AIR ⭐",
            accent = Color(0xFF0891B2),
            bgTop = Color(0xFFE7EFF4),
            bgBottom = Color(0xFFCFDCE4),
            presetName = state.presetName,
            isSlotB = isSlotB,
            bypassed = state.bypass,
            onUndo = { KobirV2Store.freshAir.undo(pluginId) },
            onRedo = { KobirV2Store.freshAir.redo(pluginId) },
            onToggleAB = { KobirV2Store.freshAir.toggleAB(pluginId) },
            onCopyAB = { KobirV2Store.freshAir.copyToOtherSlot(pluginId) },
            onPrevPreset = {
                val p = BuiltInFreshAirPresets[(presetIdx - 1 + BuiltInFreshAirPresets.size) % BuiltInFreshAirPresets.size]
                KobirV2Store.freshAir.applyPreset(pluginId, p)
            },
            onNextPreset = {
                val p = BuiltInFreshAirPresets[(presetIdx + 1) % BuiltInFreshAirPresets.size]
                KobirV2Store.freshAir.applyPreset(pluginId, p)
            },
            onToggleBypass = { KobirV2Store.freshAir.update(pluginId, true) { it.copy(bypass = !it.bypass) } },
            textColor = Color(0xFF1E293B)
        )

        // === TOP DARK GRAPHITE PANEL WITH CURVED ARC METER ===
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(152.dp)
                .background(
                    Brush.radialGradient(
                        listOf(Color(0xFF112A2F), Color(0xFF091215), Color(0xFF05080A)),
                        radius = 520f
                    )
                )
                .padding(top = 8.dp, bottom = 6.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxSize()) {
                Text(
                    text = "F   R   E   S   H     A   /   R",
                    fontFamily = MonoFontFamily,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Light,
                    letterSpacing = 2.sp,
                    color = Color(0xFFE2E8F0)
                )
                Spacer(Modifier.height(3.dp))
                // Live PC-grade DSP telemetry strip (AIR / GUARD / AUTO TRIM)
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(Color.White.copy(alpha = 0.05f))
                        .border(0.6.dp, Color(0xFF2DD4BF).copy(alpha = 0.28f), RoundedCornerShape(6.dp))
                        .padding(horizontal = 10.dp, vertical = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "AIR ${airBoostPct.toInt()}%",
                        fontFamily = MonoFontFamily,
                        fontSize = 8.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (airBoostPct > 2f) Color(0xFF2DD4BF) else Color(0xFF64748B)
                    )
                    Text(
                        text = "GUARD ${if (state.sibilanceGuard) "${"%.1f".format(sibGuardDb)} dB" else "OFF"}",
                        fontFamily = MonoFontFamily,
                        fontSize = 8.sp,
                        fontWeight = FontWeight.Bold,
                        color = when {
                            !state.sibilanceGuard -> Color(0xFF64748B)
                            sibGuardDb < -0.5f -> Color(0xFFFBBF24)
                            else -> Color(0xFF94A3B8)
                        }
                    )
                    Text(
                        text = "AUTO ${if (state.autoTrim) "${if (autoTrimDb > 0.05f) "+" else ""}${"%.1f".format(autoTrimDb)} dB" else "OFF"}",
                        fontFamily = MonoFontFamily,
                        fontSize = 8.sp,
                        fontWeight = FontWeight.Bold,
                        color = when {
                            !state.autoTrim -> Color(0xFF64748B)
                            abs(autoTrimDb) > 0.2f -> Color(0xFF38BDF8)
                            else -> Color(0xFF94A3B8)
                        }
                    )
                }
                Spacer(Modifier.height(2.dp))
                Canvas(modifier = Modifier.fillMaxWidth().weight(1f).padding(horizontal = 24.dp)) {
                    val cx = size.width * 0.5f
                    val cy = size.height * 1.48f
                    val rad = minOf(size.width * 0.44f, size.height * 1.28f)
                    val startDeg = -132f
                    val sweepDeg = 84f

                    // Fine radial ticks along curved scale (-INF .. -96 .. -48 .. -24 .. -12 .. -6 .. -3 .. +)
                    val peakNorm = ((peakDb + 60f) / 60f).coerceIn(0f, 1f)
                    val rmsNorm = ((rmsDb + 60f) / 60f).coerceIn(0f, 1f)
                    val holdNorm = ((holdDb + 60f) / 60f).coerceIn(0f, 1f)

                    val tickCount = 60
                    for (i in 0..tickCount) {
                        val frac = i / tickCount.toFloat()
                        val deg = startDeg + frac * sweepDeg
                        val rd = deg * PI / 180.0
                        val isHot = frac > 0.78f
                        val isLitRms = frac <= rmsNorm
                        val isLitPeak = frac <= peakNorm
                        val rIn = rad * (if (i % 10 == 0) 0.85f else 0.88f)
                        val rOut = rad * 0.96f
                        val col = when {
                            isHot && isLitPeak -> Color(0xFFF43F5E)
                            isHot -> Color(0xFFFB7185).copy(alpha = 0.25f)
                            isLitRms -> Color(0xFF38BDF8)
                            isLitPeak -> Color(0xFF2DD4BF).copy(alpha = 0.85f)
                            else -> Color(0xFF64748B).copy(alpha = 0.30f)
                        }
                        drawLine(
                            color = col,
                            start = Offset(cx + (cos(rd) * rIn).toFloat(), cy + (sin(rd) * rIn).toFloat()),
                            end = Offset(cx + (cos(rd) * rOut).toFloat(), cy + (sin(rd) * rOut).toFloat()),
                            strokeWidth = if (i % 10 == 0) 2.2.dp.toPx() else 1.2.dp.toPx(),
                            cap = StrokeCap.Round
                        )
                    }
                    // Luminous hold dot indicator
                    val holdRad = (startDeg + holdNorm * sweepDeg) * PI / 180.0
                    val dotPos = Offset(cx + (cos(holdRad) * rad * 0.99f).toFloat(), cy + (sin(holdRad) * rad * 0.99f).toFloat())
                    drawCircle(
                        color = if (isClip) Color(0xFFEF4444).copy(alpha = 0.45f) else Color(0xFF38BDF8).copy(alpha = 0.4f),
                        radius = 8.dp.toPx(),
                        center = dotPos
                    )
                    drawCircle(
                        color = if (isClip) Color(0xFFFF4D6D) else Color(0xFF7DD3FC),
                        radius = 3.2.dp.toPx(),
                        center = dotPos
                    )
                    // Subtle inner arc guide
                    drawArc(
                        color = Color.White.copy(alpha = 0.08f),
                        startAngle = startDeg,
                        sweepAngle = sweepDeg,
                        useCenter = false,
                        topLeft = Offset(cx - rad * 0.80f, cy - rad * 0.80f),
                        size = Size(rad * 1.6f, rad * 1.6f),
                        style = Stroke(1.dp.toPx())
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 42.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("-INF", fontFamily = MonoFontFamily, fontSize = 7.sp, color = Color(0xFF64748B))
                    Text("-48", fontFamily = MonoFontFamily, fontSize = 7.sp, color = Color(0xFF64748B))
                    Text("-24", fontFamily = MonoFontFamily, fontSize = 7.sp, color = Color(0xFF64748B))
                    Text("-12", fontFamily = MonoFontFamily, fontSize = 7.sp, color = Color(0xFF64748B))
                    Text("-6", fontFamily = MonoFontFamily, fontSize = 7.sp, color = Color(0xFFFB7185))
                    Text(if (isClip) "CLIP!" else "0 dB", fontFamily = MonoFontFamily, fontSize = 7.sp, fontWeight = FontWeight.Bold, color = if (isClip) Color(0xFFFF4D6D) else Color(0xFF94A3B8))
                }
            }
        }

        // === LOWER MICRO-TEXTURED SILVER-WHITE DECK ===
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(listOf(Color(0xFFDFEAEE), Color(0xFFCFDFE6), Color(0xFFDCE7EC)))
                )
                .padding(horizontal = 14.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Flavor voicing pills (SILKY / CRISP / TAPE) + Smart toggles (S-GUARD / AUTO TRIM)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FreshAirFlavor.entries.forEach { flv ->
                        val active = state.flavor == flv
                        Box(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("fresh_air_flavor_${flv.name.lowercase()}")
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (active) Color(0xFF0891B2) else Color(0xFFCFDEE5))
                                .border(
                                    width = 1.dp,
                                    color = if (active) Color(0xFF67E8F9) else Color(0xFFB1C4CF),
                                    shape = RoundedCornerShape(8.dp)
                                )
                                .clickable {
                                    KobirV2Store.freshAir.update(pluginId, true) { it.copy(flavor = flv) }
                                }
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = flv.label,
                                fontFamily = MonoFontFamily,
                                fontSize = 8.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (active) Color.White else Color(0xFF334155)
                            )
                        }
                    }
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("fresh_air_sibilance_guard")
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (state.sibilanceGuard) Color(0xFFD97706) else Color(0xFFCFDEE5))
                            .border(
                                width = 1.dp,
                                color = if (state.sibilanceGuard) Color(0xFFFCD34D) else Color(0xFFB1C4CF),
                                shape = RoundedCornerShape(8.dp)
                            )
                            .clickable {
                                KobirV2Store.freshAir.update(pluginId, true) { it.copy(sibilanceGuard = !it.sibilanceGuard) }
                            }
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "S-GUARD",
                            fontFamily = MonoFontFamily,
                            fontSize = 8.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (state.sibilanceGuard) Color.White else Color(0xFF334155)
                        )
                    }
                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("fresh_air_auto_trim")
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (state.autoTrim) Color(0xFF0284C7) else Color(0xFFCFDEE5))
                            .border(
                                width = 1.dp,
                                color = if (state.autoTrim) Color(0xFF7DD3FC) else Color(0xFFB1C4CF),
                                shape = RoundedCornerShape(8.dp)
                            )
                            .clickable {
                                KobirV2Store.freshAir.update(pluginId, true) { it.copy(autoTrim = !it.autoTrim) }
                            }
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "AUTO",
                            fontFamily = MonoFontFamily,
                            fontSize = 8.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (state.autoTrim) Color.White else Color(0xFF334155)
                        )
                    }
                }
            }

            Spacer(Modifier.height(6.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Giant MID AIR white knob
                Box(contentAlignment = Alignment.Center) {
                    StudioKnob(
                        label = "",
                        value = state.midAir,
                        valueRange = 0f..100f,
                        valueText = "${state.midAir.toInt()}",
                        defaultValue = 20f,
                        accentColor = Color(0xFF22D3EE),
                        size = 112.dp,
                        style = StudioKnobStyle.FRESH_AIR_WHITE,
                        unitHint = "Mid Air 0..100",
                        valueBgColor = Color.Transparent,
                        valueTextColor = Color(0xFF334155),
                        showValueBelow = false,
                        onValueChange = { v ->
                            KobirV2Store.freshAir.update(pluginId) { cur ->
                                if (cur.linked) {
                                    val delta = v - cur.midAir
                                    cur.copy(midAir = v, highAir = (cur.highAir + delta).coerceIn(0f, 100f))
                                } else cur.copy(midAir = v)
                            }
                        }
                    )
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = "${state.midAir.toInt()}",
                            fontFamily = MonoFontFamily,
                            fontSize = 22.sp,
                            fontWeight = FontWeight.Light,
                            color = Color(0xFF475569)
                        )
                        Text(
                            text = "MID AIR",
                            fontFamily = MonoFontFamily,
                            fontSize = 7.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF64748B)
                        )
                    }
                }

                // Center LINK button
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (state.linked) Color(0xFF0891B2) else Color(0xFFE6EEF2))
                            .border(1.dp, if (state.linked) Color(0xFF67E8F9) else Color(0xFFB6C6D0), RoundedCornerShape(10.dp))
                            .clickable { KobirV2Store.freshAir.update(pluginId, true) { it.copy(linked = !it.linked) } }
                            .padding(horizontal = 14.dp, vertical = 8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Link,
                            contentDescription = "Link Mid and High Air",
                            tint = if (state.linked) Color.White else Color(0xFF64748B),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    HardwareSegBtn(
                        text = if (state.midSideMode) "MID" else "ST",
                        active = state.midSideMode,
                        activeColor = Color(0xFF0891B2),
                        inactiveBg = Color(0xFFCFDEE5),
                        activeTextColor = Color.White,
                        onClick = { KobirV2Store.freshAir.update(pluginId, true) { it.copy(midSideMode = !it.midSideMode) } }
                    )
                    HardwareSegBtn(
                        text = "HARM",
                        active = showHarmDrawer || state.harmonicEnabled,
                        activeColor = Color(0xFF14B8A6),
                        inactiveBg = Color(0xFFCFDEE5),
                        activeTextColor = Color.White,
                        onClick = { showHarmDrawer = !showHarmDrawer }
                    )
                }

                // Giant HIGH AIR white knob
                Box(contentAlignment = Alignment.Center) {
                    StudioKnob(
                        label = "",
                        value = state.highAir,
                        valueRange = 0f..100f,
                        valueText = "${state.highAir.toInt()}",
                        defaultValue = 30f,
                        accentColor = Color(0xFF2DD4BF),
                        size = 112.dp,
                        style = StudioKnobStyle.FRESH_AIR_WHITE,
                        unitHint = "High Air 0..100",
                        valueBgColor = Color.Transparent,
                        valueTextColor = Color(0xFF334155),
                        showValueBelow = false,
                        onValueChange = { v ->
                            KobirV2Store.freshAir.update(pluginId) { cur ->
                                if (cur.linked) {
                                    val delta = v - cur.highAir
                                    cur.copy(highAir = v, midAir = (cur.midAir + delta).coerceIn(0f, 100f))
                                } else cur.copy(highAir = v)
                            }
                        }
                    )
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = "${state.highAir.toInt()}",
                            fontFamily = MonoFontFamily,
                            fontSize = 22.sp,
                            fontWeight = FontWeight.Light,
                            color = Color(0xFF475569)
                        )
                        Text(
                            text = "HIGH AIR",
                            fontFamily = MonoFontFamily,
                            fontSize = 7.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF64748B)
                        )
                    }
                }
            }

            Spacer(Modifier.height(6.dp))

            // Exact tap-to-type numeric readouts under both giant knobs + POWER + TRIM
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Power button
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("POWER", fontFamily = MonoFontFamily, fontSize = 7.5.sp, fontWeight = FontWeight.Bold, color = Color(0xFF64748B))
                    Spacer(Modifier.height(3.dp))
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(if (!state.bypass) Color(0xFFF1F5F9) else Color(0xFFCBD5E1))
                            .border(1.4.dp, if (!state.bypass) Color(0xFF06B6D4) else Color(0xFF94A3B8), CircleShape)
                            .clickable { KobirV2Store.freshAir.update(pluginId, true) { it.copy(bypass = !it.bypass) } },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PowerSettingsNew,
                            contentDescription = "Power",
                            tint = if (!state.bypass) Color(0xFF0891B2) else Color(0xFF64748B),
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                // Compact tap-to-type controls for IN GAIN / MIX / TRIM
                StudioKnob(
                    label = "IN GAIN",
                    value = state.inputGainDb,
                    valueRange = -12f..12f,
                    valueText = "${if (state.inputGainDb > 0f) "+" else ""}${"%.1f".format(state.inputGainDb)} dB",
                    defaultValue = 0f,
                    accentColor = Color(0xFF06B6D4),
                    bipolar = true,
                    size = 34.dp,
                    style = StudioKnobStyle.FRESH_AIR_WHITE,
                    unitHint = "dB",
                    labelColor = Color(0xFF475569),
                    valueBgColor = Color(0xFFE7EFF4),
                    valueTextColor = Color(0xFF0F172A),
                    onValueChange = { v -> KobirV2Store.freshAir.update(pluginId) { it.copy(inputGainDb = v) } }
                )
                StudioKnob(
                    label = "MIX",
                    value = state.dryWet * 100f,
                    valueRange = 0f..100f,
                    valueText = "${(state.dryWet * 100).toInt()}%",
                    defaultValue = 100f,
                    accentColor = Color(0xFF14B8A6),
                    size = 34.dp,
                    style = StudioKnobStyle.FRESH_AIR_WHITE,
                    unitHint = "%",
                    labelColor = Color(0xFF475569),
                    valueBgColor = Color(0xFFE7EFF4),
                    valueTextColor = Color(0xFF0F172A),
                    onValueChange = { v -> KobirV2Store.freshAir.update(pluginId) { it.copy(dryWet = v / 100f) } }
                )
                StudioKnob(
                    label = "TRIM",
                    value = state.trimDb,
                    valueRange = -24f..12f,
                    valueText = "${if (state.trimDb > 0f) "+" else ""}${"%.1f".format(state.trimDb)} dB",
                    defaultValue = 0f,
                    accentColor = Color(0xFFA855F7),
                    bipolar = true,
                    size = 44.dp,
                    style = StudioKnobStyle.FRESH_AIR_WHITE,
                    unitHint = "dB",
                    labelColor = Color(0xFF475569),
                    valueBgColor = Color(0xFFE7EFF4),
                    valueTextColor = Color(0xFF0F172A),
                    onValueChange = { v -> KobirV2Store.freshAir.update(pluginId) { it.copy(trimDb = v) } }
                )
            }

            if (showHarmDrawer) {
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color(0xFF0F1D22))
                        .border(0.8.dp, Color(0xFF14B8A6).copy(alpha = 0.5f), RoundedCornerShape(8.dp))
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Box(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("fresh_air_harmonics_toggle")
                                .clip(RoundedCornerShape(6.dp))
                                .background(if (state.harmonicEnabled) Color(0xFF14B8A6) else Color(0xFF1E293B))
                                .border(0.8.dp, if (state.harmonicEnabled) Color(0xFF5EEAD4) else Color(0xFF475569), RoundedCornerShape(6.dp))
                                .clickable { KobirV2Store.freshAir.update(pluginId, true) { it.copy(harmonicEnabled = !it.harmonicEnabled) } }
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = if (state.harmonicEnabled) "HARMONICS ON" else "HARMONICS BYP",
                                fontFamily = MonoFontFamily,
                                fontSize = 8.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (state.harmonicEnabled) Color.White else Color(0xFFCBD5E1)
                            )
                        }
                        Box(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("fresh_air_os_toggle")
                                .clip(RoundedCornerShape(6.dp))
                                .background(if (state.oversampling >= 2) Color(0xFF0284C7) else Color(0xFF1E293B))
                                .border(0.8.dp, if (state.oversampling >= 2) Color(0xFF7DD3FC) else Color(0xFF475569), RoundedCornerShape(6.dp))
                                .clickable {
                                    KobirV2Store.freshAir.update(pluginId, true) {
                                        it.copy(oversampling = if (it.oversampling >= 2) 1 else 2)
                                    }
                                }
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = if (state.oversampling >= 2) "OVERSAMPLE 2X" else "OVERSAMPLE 1X",
                                fontFamily = MonoFontFamily,
                                fontSize = 8.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (state.oversampling >= 2) Color.White else Color(0xFFCBD5E1)
                            )
                        }
                    }
                    StudioKnob(
                        label = "DRIVE",
                        value = state.harmonicAmount * 100f,
                        valueRange = 0f..100f,
                        valueText = "${(state.harmonicAmount * 100).toInt()}%",
                        defaultValue = 25f,
                        accentColor = Color(0xFF2DD4BF),
                        size = 44.dp,
                        style = StudioKnobStyle.PRO_Q_SILVER,
                        unitHint = "%",
                        onValueChange = { v -> KobirV2Store.freshAir.update(pluginId) { it.copy(harmonicAmount = v / 100f) } }
                    )
                }
            }
        }
    }
}
