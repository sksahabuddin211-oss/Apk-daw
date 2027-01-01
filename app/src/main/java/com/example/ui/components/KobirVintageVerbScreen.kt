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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.audio.BuiltInVintageVerbPresets
import com.example.audio.KobirV2Store
import com.example.audio.VintageVerbAlgo
import com.example.audio.VintageVerbColor
import com.example.ui.theme.MonoFontFamily
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.sin

/**
 * KOBIR VINTAGE VERB — Reference-matched deep burgundy algorithmic reverb UI.
 * Left MIX & PREDELAY, giant concentric rainbow-ringed DECAY dial (0.2s - 70s),
 * 5 amber-to-orange-to-red bordered module panels (DAMPING, SHAPE, DIFF, MOD, EQ),
 * and bottom MODE (22 algos) / COLOR (1970s/1980s/NOW) / PRESETS selectors with live descriptions.
 */
@Composable
fun KobirVintageVerbFace(
    pluginId: Int,
    modifier: Modifier = Modifier
) {
    val state by KobirV2Store.vintageVerb.flow(pluginId).collectAsStateWithLifecycle()
    val isSlotB by KobirV2Store.vintageVerb.isSlotBFlow(pluginId).collectAsStateWithLifecycle()

    var showAlgoMenu by remember { mutableStateOf(false) }
    var showPresetMenu by remember { mutableStateOf(false) }

    val presetIdx = BuiltInVintageVerbPresets.indexOfFirst { it.presetName == state.presetName }.coerceAtLeast(0)
    val bgTop = Color(0xFF2B060D)
    val bgBot = Color(0xFF140206)

    val cOrange = Color(0xFFEA580C)
    val cAmber = Color(0xFFF59E0B)
    val cTangerine = Color(0xFFD97706)
    val cRedOrange = Color(0xFFDC2626)
    val cCrimson = Color(0xFFB91C1C)

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(bgTop, bgBot)))
            .verticalScroll(rememberScrollState())
    ) {
        V2PluginTopBar(
            brandPrefix = "KOBIR",
            pluginTitle = "VINTAGE VERB ⭐",
            accent = cAmber,
            bgTop = Color(0xFF340710),
            bgBottom = Color(0xFF21040A),
            presetName = state.presetName,
            isSlotB = isSlotB,
            bypassed = state.bypass,
            onUndo = { KobirV2Store.vintageVerb.undo(pluginId) },
            onRedo = { KobirV2Store.vintageVerb.redo(pluginId) },
            onToggleAB = { KobirV2Store.vintageVerb.toggleAB(pluginId) },
            onCopyAB = { KobirV2Store.vintageVerb.copyToOtherSlot(pluginId) },
            onPrevPreset = {
                val p = BuiltInVintageVerbPresets[(presetIdx - 1 + BuiltInVintageVerbPresets.size) % BuiltInVintageVerbPresets.size]
                KobirV2Store.vintageVerb.applyPreset(pluginId, p)
            },
            onNextPreset = {
                val p = BuiltInVintageVerbPresets[(presetIdx + 1) % BuiltInVintageVerbPresets.size]
                KobirV2Store.vintageVerb.applyPreset(pluginId, p)
            },
            onToggleBypass = { KobirV2Store.vintageVerb.update(pluginId, true) { it.copy(bypass = !it.bypass) } }
        )

        // Main control deck
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Left stack: MIX + PREDELAY
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                StudioKnob(
                    label = "MIX",
                    value = state.mix,
                    valueRange = 0f..100f,
                    valueText = "${"%.1f".format(state.mix)}%",
                    defaultValue = 28f,
                    accentColor = cOrange,
                    size = 48.dp,
                    style = StudioKnobStyle.VINTAGE_FLAT,
                    unitHint = "%",
                    labelColor = cAmber,
                    valueBgColor = Color(0xFF1F0409),
                    valueTextColor = Color(0xFFFDE68A),
                    onValueChange = { v -> KobirV2Store.vintageVerb.update(pluginId) { it.copy(mix = v) } }
                )
                StudioKnob(
                    label = "PREDELAY",
                    value = state.preDelayMs,
                    valueRange = 0f..500f,
                    valueText = "${"%.1f".format(state.preDelayMs)} ms",
                    defaultValue = 20f,
                    accentColor = cOrange,
                    size = 48.dp,
                    style = StudioKnobStyle.VINTAGE_FLAT,
                    unitHint = "ms",
                    labelColor = Color(0xFFFDE68A),
                    valueBgColor = Color(0xFF1F0409),
                    valueTextColor = Color(0xFFFDE68A),
                    onValueChange = { v -> KobirV2Store.vintageVerb.update(pluginId) { it.copy(preDelayMs = v) } }
                )
            }

            // Concentric rainbow-ringed giant DECAY knob (0.2s .. 70s logarithmic)
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("DECAY", fontFamily = MonoFontFamily, fontSize = 9.sp, fontWeight = FontWeight.Bold, color = Color(0xFFFDE68A))
                Spacer(Modifier.height(2.dp))
                ConcentricDecayDial(
                    value = state.decaySec,
                    onValueChange = { v -> KobirV2Store.vintageVerb.update(pluginId) { it.copy(decaySec = v) } }
                )
                Spacer(Modifier.height(2.dp))
                StudioKnob(
                    label = "",
                    value = state.decaySec,
                    valueRange = 0.2f..70f,
                    valueText = "${"%.2f".format(state.decaySec)} s",
                    defaultValue = 2.4f,
                    accentColor = cAmber,
                    size = 1.dp,
                    logarithmic = true,
                    unitHint = "sec 0.2..70",
                    valueBgColor = Color(0xFF1F0409),
                    valueTextColor = Color(0xFFFDE68A),
                    onValueChange = { v -> KobirV2Store.vintageVerb.update(pluginId) { it.copy(decaySec = v) } }
                )
            }

            // 5 Bordered Valhalla Module Panels
            Row(
                modifier = Modifier.weight(1f),
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                // DAMPING (2x2)
                VerbModuleBox("DAMPING", cAmber, modifier = Modifier.weight(1.75f)) {
                    Row(horizontalArrangement = Arrangement.SpaceEvenly, modifier = Modifier.fillMaxWidth()) {
                        StudioKnob(
                            "HighFreq", state.highFreqHz, 500f..20000f,
                            if (state.highFreqHz >= 1000f) "${"%.1f".format(state.highFreqHz / 1000f)}k" else "${state.highFreqHz.toInt()}",
                            defaultValue = 6000f, accentColor = cAmber, size = 36.dp,
                            style = StudioKnobStyle.VINTAGE_FLAT, logarithmic = true, unitHint = "Hz",
                            valueBgColor = Color(0xFF1E0308), valueTextColor = Color(0xFFFEF3C7),
                            onValueChange = { v -> KobirV2Store.vintageVerb.update(pluginId) { it.copy(highFreqHz = v) } }
                        )
                        StudioKnob(
                            "HighShlf", state.highShelfDb, -36f..12f, "${state.highShelfDb.toInt()}dB",
                            defaultValue = -18f, accentColor = cAmber, size = 36.dp,
                            style = StudioKnobStyle.VINTAGE_FLAT, unitHint = "dB",
                            valueBgColor = Color(0xFF1E0308), valueTextColor = Color(0xFFFEF3C7),
                            onValueChange = { v -> KobirV2Store.vintageVerb.update(pluginId) { it.copy(highShelfDb = v) } }
                        )
                    }
                    Row(horizontalArrangement = Arrangement.SpaceEvenly, modifier = Modifier.fillMaxWidth()) {
                        StudioKnob(
                            "BassFreq", state.bassFreqHz, 20f..2000f, "${state.bassFreqHz.toInt()}Hz",
                            defaultValue = 450f, accentColor = cAmber, size = 36.dp,
                            style = StudioKnobStyle.VINTAGE_FLAT, logarithmic = true, unitHint = "Hz",
                            valueBgColor = Color(0xFF1E0308), valueTextColor = Color(0xFFFEF3C7),
                            onValueChange = { v -> KobirV2Store.vintageVerb.update(pluginId) { it.copy(bassFreqHz = v) } }
                        )
                        StudioKnob(
                            "BassMult", state.bassMult, 0.25f..4.0f, "${"%.2f".format(state.bassMult)}X",
                            defaultValue = 1.25f, accentColor = cAmber, size = 36.dp,
                            style = StudioKnobStyle.VINTAGE_FLAT, unitHint = "X",
                            valueBgColor = Color(0xFF1E0308), valueTextColor = Color(0xFFFEF3C7),
                            onValueChange = { v -> KobirV2Store.vintageVerb.update(pluginId) { it.copy(bassMult = v) } }
                        )
                    }
                }

                // SHAPE
                VerbModuleBox("SHAPE", cTangerine, modifier = Modifier.weight(1f)) {
                    StudioKnob(
                        "Size", state.sizePct, 0f..100f, "${state.sizePct.toInt()}%",
                        defaultValue = 85f, accentColor = cTangerine, size = 36.dp,
                        style = StudioKnobStyle.VINTAGE_FLAT, unitHint = "%",
                        valueBgColor = Color(0xFF1E0308), valueTextColor = Color(0xFFFEF3C7),
                        onValueChange = { v -> KobirV2Store.vintageVerb.update(pluginId) { it.copy(sizePct = v) } }
                    )
                    StudioKnob(
                        "Attack", state.attackPct, 0f..100f, "${state.attackPct.toInt()}%",
                        defaultValue = 40f, accentColor = cTangerine, size = 36.dp,
                        style = StudioKnobStyle.VINTAGE_FLAT, unitHint = "%",
                        valueBgColor = Color(0xFF1E0308), valueTextColor = Color(0xFFFEF3C7),
                        onValueChange = { v -> KobirV2Store.vintageVerb.update(pluginId) { it.copy(attackPct = v) } }
                    )
                }

                // DIFF
                VerbModuleBox("DIFF", cOrange, modifier = Modifier.weight(1f)) {
                    StudioKnob(
                        "Early", state.earlyDiffPct, 0f..100f, "${state.earlyDiffPct.toInt()}%",
                        defaultValue = 90f, accentColor = cOrange, size = 36.dp,
                        style = StudioKnobStyle.VINTAGE_FLAT, unitHint = "%",
                        valueBgColor = Color(0xFF1E0308), valueTextColor = Color(0xFFFEF3C7),
                        onValueChange = { v -> KobirV2Store.vintageVerb.update(pluginId) { it.copy(earlyDiffPct = v) } }
                    )
                    StudioKnob(
                        "Late", state.lateDiffPct, 0f..100f, "${state.lateDiffPct.toInt()}%",
                        defaultValue = 95f, accentColor = cOrange, size = 36.dp,
                        style = StudioKnobStyle.VINTAGE_FLAT, unitHint = "%",
                        valueBgColor = Color(0xFF1E0308), valueTextColor = Color(0xFFFEF3C7),
                        onValueChange = { v -> KobirV2Store.vintageVerb.update(pluginId) { it.copy(lateDiffPct = v) } }
                    )
                }

                // MOD
                VerbModuleBox("MOD", cRedOrange, modifier = Modifier.weight(1f)) {
                    StudioKnob(
                        "Rate", state.modRateHz, 0.01f..10f, "${"%.2f".format(state.modRateHz)}Hz",
                        defaultValue = 1.4f, accentColor = cRedOrange, size = 36.dp,
                        style = StudioKnobStyle.VINTAGE_FLAT, logarithmic = true, unitHint = "Hz",
                        valueBgColor = Color(0xFF1E0308), valueTextColor = Color(0xFFFEF3C7),
                        onValueChange = { v -> KobirV2Store.vintageVerb.update(pluginId) { it.copy(modRateHz = v) } }
                    )
                    StudioKnob(
                        "Depth", state.modDepthPct, 0f..100f, "${state.modDepthPct.toInt()}%",
                        defaultValue = 32f, accentColor = cRedOrange, size = 36.dp,
                        style = StudioKnobStyle.VINTAGE_FLAT, unitHint = "%",
                        valueBgColor = Color(0xFF1E0308), valueTextColor = Color(0xFFFEF3C7),
                        onValueChange = { v -> KobirV2Store.vintageVerb.update(pluginId) { it.copy(modDepthPct = v) } }
                    )
                }

                // EQ
                VerbModuleBox("EQ", cCrimson, modifier = Modifier.weight(1f)) {
                    StudioKnob(
                        "HiCut", state.highCutHz, 1000f..20000f,
                        if (state.highCutHz >= 1000f) "${"%.1f".format(state.highCutHz / 1000f)}k" else "${state.highCutHz.toInt()}",
                        defaultValue = 8000f, accentColor = cCrimson, size = 36.dp,
                        style = StudioKnobStyle.VINTAGE_FLAT, logarithmic = true, unitHint = "Hz",
                        valueBgColor = Color(0xFF1E0308), valueTextColor = Color(0xFFFEF3C7),
                        onValueChange = { v -> KobirV2Store.vintageVerb.update(pluginId) { it.copy(highCutHz = v) } }
                    )
                    StudioKnob(
                        "LoCut", state.lowCutHz, 10f..2000f, "${state.lowCutHz.toInt()}Hz",
                        defaultValue = 160f, accentColor = cCrimson, size = 36.dp,
                        style = StudioKnobStyle.VINTAGE_FLAT, logarithmic = true, unitHint = "Hz",
                        valueBgColor = Color(0xFF1E0308), valueTextColor = Color(0xFFFEF3C7),
                        onValueChange = { v -> KobirV2Store.vintageVerb.update(pluginId) { it.copy(lowCutHz = v) } }
                    )
                }
            }
        }

        // Bottom selector bar: MODE (22 algos) • COLOR (1970s/1980s/NOW) • WIDTH • PRE-EQ • PRESETS
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xFF160307))
                .border(0.6.dp, cAmber.copy(alpha = 0.25f))
                .padding(horizontal = 10.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            // MODE selector (22 algorithms)
            Box {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.clickable { showAlgoMenu = true }
                ) {
                    Text("MODE:", fontFamily = MonoFontFamily, fontSize = 9.sp, fontWeight = FontWeight.Bold, color = Color(0xFFFDE68A))
                    Text(state.algo.label, fontFamily = MonoFontFamily, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = cAmber)
                }
                DropdownMenu(expanded = showAlgoMenu, onDismissRequest = { showAlgoMenu = false }) {
                    VintageVerbAlgo.entries.forEach { a ->
                        DropdownMenuItem(
                            text = { Text(a.label, fontFamily = MonoFontFamily, fontSize = 11.sp, fontWeight = if (a == state.algo) FontWeight.Bold else FontWeight.Normal) },
                            onClick = {
                                KobirV2Store.vintageVerb.update(pluginId, true) { it.copy(algo = a) }
                                showAlgoMenu = false
                            }
                        )
                    }
                }
            }

            // COLOR selector (1970s / 1980s / NOW)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("COLOR:", fontFamily = MonoFontFamily, fontSize = 9.sp, fontWeight = FontWeight.Bold, color = Color(0xFFFDE68A))
                VintageVerbColor.entries.forEach { c ->
                    HardwareSegBtn(
                        text = c.label,
                        active = state.color == c,
                        activeColor = cAmber,
                        inactiveBg = Color(0xFF28060D),
                        onClick = { KobirV2Store.vintageVerb.update(pluginId, true) { it.copy(color = c) } }
                    )
                }
            }

            // PRE/POST EQ toggle
            HardwareSegBtn(
                text = if (state.preEq) "PRE EQ" else "POST EQ",
                active = state.preEq,
                activeColor = cOrange,
                inactiveBg = Color(0xFF28060D),
                onClick = { KobirV2Store.vintageVerb.update(pluginId, true) { it.copy(preEq = !it.preEq) } }
            )

            // PRESET picker
            Box {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        Icons.AutoMirrored.Rounded.KeyboardArrowLeft, "Prev Preset",
                        tint = cAmber,
                        modifier = Modifier.size(18.dp).clickable {
                            val p = BuiltInVintageVerbPresets[(presetIdx - 1 + BuiltInVintageVerbPresets.size) % BuiltInVintageVerbPresets.size]
                            KobirV2Store.vintageVerb.applyPreset(pluginId, p)
                        }
                    )
                    Text(
                        state.presetName,
                        fontFamily = MonoFontFamily,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        color = cAmber,
                        modifier = Modifier.clickable { showPresetMenu = true }
                    )
                    Icon(
                        Icons.AutoMirrored.Rounded.KeyboardArrowRight, "Next Preset",
                        tint = cAmber,
                        modifier = Modifier.size(18.dp).clickable {
                            val p = BuiltInVintageVerbPresets[(presetIdx + 1) % BuiltInVintageVerbPresets.size]
                            KobirV2Store.vintageVerb.applyPreset(pluginId, p)
                        }
                    )
                }
                DropdownMenu(expanded = showPresetMenu, onDismissRequest = { showPresetMenu = false }) {
                    BuiltInVintageVerbPresets.forEach { p ->
                        DropdownMenuItem(
                            text = { Text(p.presetName, fontFamily = MonoFontFamily, fontSize = 11.sp) },
                            onClick = {
                                KobirV2Store.vintageVerb.applyPreset(pluginId, p)
                                showPresetMenu = false
                            }
                        )
                    }
                }
            }
        }

        // Contextual Mode + Color descriptions & Stereo Width mini control
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("${state.algo.label}: ${state.algo.desc}", fontFamily = MonoFontFamily, fontSize = 8.sp, color = Color(0xFFFDE68A).copy(alpha = 0.85f))
                Text("${state.color.label}: ${state.color.desc}", fontFamily = MonoFontFamily, fontSize = 8.sp, color = Color(0xFFFDBA74).copy(alpha = 0.8f))
            }
            StudioKnob(
                label = "WIDTH",
                value = state.stereoWidthPct,
                valueRange = 0f..200f,
                valueText = "${state.stereoWidthPct.toInt()}%",
                defaultValue = 120f,
                accentColor = cAmber,
                size = 34.dp,
                style = StudioKnobStyle.VINTAGE_FLAT,
                unitHint = "%",
                valueBgColor = Color(0xFF1E0308),
                valueTextColor = Color(0xFFFEF3C7),
                onValueChange = { v -> KobirV2Store.vintageVerb.update(pluginId) { it.copy(stereoWidthPct = v) } }
            )
        }
    }
}

@Composable
private fun VerbModuleBox(
    title: String,
    borderColor: Color,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(Color(0xFF1B0308).copy(alpha = 0.82f))
            .border(1.4.dp, borderColor, RoundedCornerShape(10.dp))
            .padding(horizontal = 4.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(
            text = title,
            fontFamily = MonoFontFamily,
            fontSize = 8.sp,
            fontWeight = FontWeight.Bold,
            color = Color(0xFFFDE68A)
        )
        content()
    }
}

@Composable
private fun ConcentricDecayDial(
    value: Float,
    onValueChange: (Float) -> Unit
) {
    val lo = 0.2f
    val hi = 70f
    val norm = ((ln(value.coerceIn(lo, hi)) - ln(lo)) / (ln(hi) - ln(lo))).coerceIn(0f, 1f)
    var dragN by remember { mutableStateOf(norm) }
    var dragging by remember { mutableStateOf(false) }
    val showN = if (dragging) dragN else norm

    Box(
        modifier = Modifier
            .size(104.dp)
            .pointerInput(Unit) {
                detectTapGestures(onDoubleTap = { onValueChange(2.4f) })
            }
            .pointerInput(Unit) {
                detectDragGestures(
                    onDragStart = { dragging = true; dragN = norm },
                    onDragEnd = { dragging = false },
                    onDragCancel = { dragging = false }
                ) { change, amt ->
                    change.consume()
                    val nn = (dragN + (-amt.y + amt.x * 0.3f) / 180f).coerceIn(0f, 1f)
                    dragN = nn
                    onValueChange(exp(ln(lo) + nn * (ln(hi) - ln(lo))).coerceIn(lo, hi))
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val c = Offset(size.width * 0.5f, size.height * 0.5f)
            val r = minOf(size.width, size.height) * 0.48f
            val rings = listOf(
                Color(0xFF991B1B) to 1.00f,
                Color(0xFFDC2626) to 0.87f,
                Color(0xFFEA580C) to 0.75f,
                Color(0xFFF59E0B) to 0.63f,
                Color(0xFF1A0307) to 0.50f
            )
            rings.forEach { (col, mul) ->
                drawCircle(col, r * mul, c)
            }
            val deg = 135f + showN * 270f
            val rd = deg * PI / 180.0
            val p1 = Offset(c.x + (cos(rd) * r * 0.48f).toFloat(), c.y + (sin(rd) * r * 0.48f).toFloat())
            val p2 = Offset(c.x + (cos(rd) * r * 1.00f).toFloat(), c.y + (sin(rd) * r * 1.00f).toFloat())
            drawLine(Color(0xFF140206), p1, p2, strokeWidth = 5.dp.toPx(), cap = StrokeCap.Round)
        }
    }
}
