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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.audio.BuiltInHDelayPresets
import com.example.audio.HDelayNoteDiv
import com.example.audio.HDelayStereoMode
import com.example.audio.HDelaySyncMode
import com.example.audio.KobirV2Store
import com.example.ui.theme.MonoFontFamily
import kotlinx.coroutines.delay

/**
 * KOBIR H-DELAY — Reference-matched Waves H-Delay inspired metallic orange faceplate UI.
 * Features square TAP tempo pad + LoFi toggle, oversized silver-skirt DELAY & FEEDBACK knobs,
 * central dark 7-segment amber LED display topped by ØL/PING PONG/ØR & bottom BPM/HOST/MS,
 * vertical vintage VU meter + clip LED, right DRY/WET, OUTPUT & ANALOG OFF/1..4 selector,
 * and bottom MODULATION (DEPTH/RATE) + FILTERS (HiPASS/LINK/LoPASS) + DUCK/FREEZE.
 */
@Composable
fun KobirHDelayFace(
    pluginId: Int,
    modifier: Modifier = Modifier
) {
    val state by KobirV2Store.hDelay.flow(pluginId).collectAsStateWithLifecycle()
    val isSlotB by KobirV2Store.hDelay.isSlotBFlow(pluginId).collectAsStateWithLifecycle()

    var vuDb by remember { mutableFloatStateOf(-48f) }
    var clipLit by remember { mutableStateOf(false) }
    var effMs by remember { mutableFloatStateOf(state.delayMs) }
    var lastTapMs by remember { mutableLongStateOf(0L) }

    LaunchedEffect(pluginId) {
        while (true) {
            val eng = KobirV2Store.liveHDelay[pluginId]
            if (eng != null) {
                vuDb = eng.meterVuDb
                clipLit = eng.clipLed
                effMs = eng.effectiveDelayMs
            }
            delay(45)
        }
    }

    val presetIdx = BuiltInHDelayPresets.indexOfFirst { it.presetName == state.presetName }.coerceAtLeast(0)
    val darkInk = Color(0xFF1F160E)
    val ledAmber = Color(0xFFFACC15)

    fun handleTapTempo() {
        val now = System.currentTimeMillis()
        if (lastTapMs > 0L) {
            val dt = (now - lastTapMs).coerceIn(150L, 2500L)
            val newBpm = (60000f / dt).coerceIn(40f, 240f)
            KobirV2Store.hDelay.update(pluginId, true) {
                it.copy(bpmValue = newBpm, delayMs = dt.toFloat().coerceIn(1f, 3500f))
            }
        }
        lastTapMs = now
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xFFC2721B), Color(0xFFE9962D), Color(0xFFDF8622), Color(0xFFAB5D14))
                )
            )
            .verticalScroll(rememberScrollState())
    ) {
        V2PluginTopBar(
            brandPrefix = "KOBIR",
            pluginTitle = "H-DELAY ⭐",
            accent = ledAmber,
            bgTop = Color(0xFF1C1814),
            bgBottom = Color(0xFF0E0C0A),
            presetName = state.presetName,
            isSlotB = isSlotB,
            bypassed = state.bypass,
            onUndo = { KobirV2Store.hDelay.undo(pluginId) },
            onRedo = { KobirV2Store.hDelay.redo(pluginId) },
            onToggleAB = { KobirV2Store.hDelay.toggleAB(pluginId) },
            onCopyAB = { KobirV2Store.hDelay.copyToOtherSlot(pluginId) },
            onPrevPreset = {
                val p = BuiltInHDelayPresets[(presetIdx - 1 + BuiltInHDelayPresets.size) % BuiltInHDelayPresets.size]
                KobirV2Store.hDelay.applyPreset(pluginId, p)
            },
            onNextPreset = {
                val p = BuiltInHDelayPresets[(presetIdx + 1) % BuiltInHDelayPresets.size]
                KobirV2Store.hDelay.applyPreset(pluginId, p)
            },
            onToggleBypass = { KobirV2Store.hDelay.update(pluginId, true) { it.copy(bypass = !it.bypass) } }
        )

        // === TOP MAIN FACEPLATE ROW ===
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Left: Hardware square TAP pad + LoFi toggle
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(
                    modifier = Modifier
                        .size(62.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(Brush.verticalGradient(listOf(Color(0xFF3E3F44), Color(0xFF1D1E22), Color(0xFF0D0E10))))
                        .border(2.dp, Color(0xFF12100E), RoundedCornerShape(8.dp))
                        .clickable { handleTapTempo() },
                    contentAlignment = Alignment.Center
                ) {
                    Text("W", fontFamily = MonoFontFamily, fontSize = 22.sp, fontWeight = FontWeight.Black, color = Color(0xFF7B7F88))
                }
                Text("TAP", fontFamily = MonoFontFamily, fontSize = 9.sp, fontWeight = FontWeight.Bold, color = darkInk)
                HardwareSegBtn(
                    text = "LoFi",
                    active = state.loFi,
                    activeColor = ledAmber,
                    inactiveBg = Color(0xFFD6C9B0),
                    activeTextColor = darkInk,
                    onClick = { KobirV2Store.hDelay.update(pluginId, true) { it.copy(loFi = !it.loFi) } }
                )
            }

            // Giant DELAY knob
            StudioKnob(
                label = "DELAY",
                value = state.delayMs,
                valueRange = 1f..3500f,
                valueText = if (state.syncMode == HDelaySyncMode.MS) "${state.delayMs.toInt()} ms" else state.noteDiv.label,
                defaultValue = 320f,
                accentColor = ledAmber,
                size = 86.dp,
                style = StudioKnobStyle.HDELAY_SILVER_RING,
                logarithmic = true,
                unitHint = "ms 1..3500",
                labelColor = darkInk,
                valueBgColor = Color(0xFF191512),
                valueTextColor = ledAmber,
                onValueChange = { v ->
                    if (state.syncMode == HDelaySyncMode.MS) {
                        KobirV2Store.hDelay.update(pluginId) { it.copy(delayMs = v) }
                    } else {
                        val divs = HDelayNoteDiv.entries
                        val idx = ((v / 3500f) * (divs.size - 1)).toInt().coerceIn(0, divs.lastIndex)
                        KobirV2Store.hDelay.update(pluginId) { it.copy(noteDiv = divs[idx]) }
                    }
                }
            )

            // Center LCD/LED block: ØL/PING PONG/ØR + 7-seg readout + BPM/HOST/MS
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    HDelayStereoMode.entries.forEach { m ->
                        HardwareSegBtn(
                            text = m.label,
                            active = state.stereoMode == m,
                            activeColor = ledAmber,
                            inactiveBg = Color(0xFFCBBBA0),
                            activeTextColor = darkInk,
                            onClick = { KobirV2Store.hDelay.update(pluginId, true) { it.copy(stereoMode = m) } }
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .width(138.dp)
                        .height(56.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(Brush.verticalGradient(listOf(Color(0xFF0A0A0C), Color(0xFF1B1915), Color(0xFF0B0B0D))))
                        .border(2.dp, Color(0xFF2B1C10), RoundedCornerShape(6.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = when (state.syncMode) {
                                HDelaySyncMode.MS -> "%04d".format(state.delayMs.toInt().coerceIn(1, 3500))
                                HDelaySyncMode.BPM -> "${state.bpmValue.toInt()} ${state.noteDiv.label}"
                                HDelaySyncMode.HOST -> state.noteDiv.label
                            },
                            fontFamily = MonoFontFamily,
                            fontSize = 23.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 2.sp,
                            color = ledAmber
                        )
                        Text(
                            text = "${"%.0f".format(effMs)} ms",
                            fontFamily = MonoFontFamily,
                            fontSize = 8.sp,
                            color = ledAmber.copy(alpha = 0.7f)
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    HDelaySyncMode.entries.forEach { s ->
                        HardwareSegBtn(
                            text = s.label,
                            active = state.syncMode == s,
                            activeColor = ledAmber,
                            inactiveBg = Color(0xFFCBBBA0),
                            activeTextColor = darkInk,
                            onClick = { KobirV2Store.hDelay.update(pluginId, true) { it.copy(syncMode = s) } }
                        )
                    }
                }
            }

            // Giant FEEDBACK knob (0..200%)
            StudioKnob(
                label = "FEEDBACK",
                value = state.feedbackPct,
                valueRange = 0f..200f,
                valueText = "${state.feedbackPct.toInt()}%",
                defaultValue = 38f,
                accentColor = ledAmber,
                size = 86.dp,
                style = StudioKnobStyle.HDELAY_SILVER_RING,
                unitHint = "% 0..200",
                labelColor = darkInk,
                valueBgColor = Color(0xFF191512),
                valueTextColor = ledAmber,
                onValueChange = { v -> KobirV2Store.hDelay.update(pluginId) { it.copy(feedbackPct = v) } }
            )

            // Vertical vintage VU meter + Clip LED
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Box(
                    modifier = Modifier
                        .size(12.dp)
                        .clip(CircleShape)
                        .background(if (clipLit) Color(0xFFFF2E2E) else Color(0xFF3E1818))
                        .border(1.dp, Color.Black, CircleShape)
                )
                VerticalHDelayVuMeter(
                    db = vuDb,
                    modifier = Modifier.width(34.dp).height(104.dp)
                )
            }

            // Right utility column: DRY/WET, OUTPUT, ANALOG
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                StudioKnob(
                    label = "DRY/WET",
                    value = state.dryWetPct,
                    valueRange = 0f..100f,
                    valueText = "${state.dryWetPct.toInt()}%",
                    defaultValue = 26f,
                    accentColor = ledAmber,
                    size = 42.dp,
                    style = StudioKnobStyle.CL1B_BLACK,
                    unitHint = "%",
                    labelColor = darkInk,
                    valueBgColor = Color(0xFF191512),
                    valueTextColor = ledAmber,
                    onValueChange = { v -> KobirV2Store.hDelay.update(pluginId) { it.copy(dryWetPct = v) } }
                )
                StudioKnob(
                    label = "OUTPUT",
                    value = state.outputDb,
                    valueRange = -18f..18f,
                    valueText = "${if (state.outputDb > 0f) "+" else ""}${"%.1f".format(state.outputDb)}",
                    defaultValue = 0f,
                    accentColor = ledAmber,
                    bipolar = true,
                    size = 42.dp,
                    style = StudioKnobStyle.CL1B_BLACK,
                    unitHint = "dB",
                    labelColor = darkInk,
                    valueBgColor = Color(0xFF191512),
                    valueTextColor = ledAmber,
                    onValueChange = { v -> KobirV2Store.hDelay.update(pluginId) { it.copy(outputDb = v) } }
                )
                Text("ANALOG", fontFamily = MonoFontFamily, fontSize = 7.5.sp, fontWeight = FontWeight.Bold, color = darkInk)
                Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    for (m in 0..4) {
                        HardwareSegBtn(
                            text = if (m == 0) "OF" else "$m",
                            active = state.analogMode == m,
                            activeColor = ledAmber,
                            inactiveBg = Color(0xFF2B2219),
                            activeTextColor = darkInk,
                            onClick = { KobirV2Store.hDelay.update(pluginId, true) { it.copy(analogMode = m) } }
                        )
                    }
                }
            }
        }

        // === BOTTOM MODULATION + FILTERS + DUCK/FREEZE DECK ===
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xFF231507).copy(alpha = 0.22f))
                .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(horizontalAlignment = Alignment.Start) {
                Text("H-DELAY", fontFamily = MonoFontFamily, fontSize = 18.sp, fontWeight = FontWeight.Black, color = darkInk.copy(alpha = 0.85f))
                Text("HYBRID DELAY", fontFamily = MonoFontFamily, fontSize = 7.5.sp, fontWeight = FontWeight.Bold, color = darkInk.copy(alpha = 0.65f))
            }

            // MODULATION
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    StudioKnob(
                        "DEPTH", state.modDepthPct, 0f..100f, "${state.modDepthPct.toInt()}%",
                        defaultValue = 18f, accentColor = ledAmber, size = 48.dp,
                        style = StudioKnobStyle.CL1B_BLACK, unitHint = "%",
                        labelColor = darkInk, valueBgColor = Color(0xFF191512), valueTextColor = ledAmber,
                        onValueChange = { v -> KobirV2Store.hDelay.update(pluginId) { it.copy(modDepthPct = v) } }
                    )
                    StudioKnob(
                        "RATE", state.modRateKnob, 0.1f..6000f,
                        if (state.modRateKnob >= 1000f) "${"%.1f".format(state.modRateKnob / 1000f)}K" else "${"%.1f".format(state.modRateKnob)}",
                        defaultValue = 1.4f, accentColor = ledAmber, size = 48.dp,
                        style = StudioKnobStyle.CL1B_BLACK, logarithmic = true, unitHint = "0.1..6K",
                        labelColor = darkInk, valueBgColor = Color(0xFF191512), valueTextColor = ledAmber,
                        onValueChange = { v -> KobirV2Store.hDelay.update(pluginId) { it.copy(modRateKnob = v) } }
                    )
                }
                Text("── MODULATION ──", fontFamily = MonoFontFamily, fontSize = 7.5.sp, fontWeight = FontWeight.Bold, color = darkInk)
            }

            // FILTERS (HiPASS + LINK + LoPASS)
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    StudioKnob(
                        "HiPASS", state.hiPassHz, 20f..20000f,
                        if (state.hiPassHz >= 1000f) "${"%.1f".format(state.hiPassHz / 1000f)}k" else "${state.hiPassHz.toInt()}",
                        defaultValue = 180f, accentColor = ledAmber, size = 48.dp,
                        style = StudioKnobStyle.CL1B_BLACK, logarithmic = true, unitHint = "Hz",
                        labelColor = darkInk, valueBgColor = Color(0xFF191512), valueTextColor = ledAmber,
                        onValueChange = { v ->
                            KobirV2Store.hDelay.update(pluginId) { cur ->
                                if (cur.filterLink) {
                                    val ratio = v / cur.hiPassHz.coerceAtLeast(20f)
                                    cur.copy(hiPassHz = v, loPassHz = (cur.loPassHz * ratio).coerceIn(20f, 20000f))
                                } else cur.copy(hiPassHz = v)
                            }
                        }
                    )
                    HardwareSegBtn(
                        text = "LINK",
                        active = state.filterLink,
                        activeColor = ledAmber,
                        inactiveBg = Color(0xFF2B2219),
                        activeTextColor = darkInk,
                        onClick = { KobirV2Store.hDelay.update(pluginId, true) { it.copy(filterLink = !it.filterLink) } }
                    )
                    StudioKnob(
                        "LoPASS", state.loPassHz, 20f..20000f,
                        if (state.loPassHz >= 1000f) "${"%.1f".format(state.loPassHz / 1000f)}k" else "${state.loPassHz.toInt()}",
                        defaultValue = 5200f, accentColor = ledAmber, size = 48.dp,
                        style = StudioKnobStyle.CL1B_BLACK, logarithmic = true, unitHint = "Hz",
                        labelColor = darkInk, valueBgColor = Color(0xFF191512), valueTextColor = ledAmber,
                        onValueChange = { v ->
                            KobirV2Store.hDelay.update(pluginId) { cur ->
                                if (cur.filterLink) {
                                    val ratio = v / cur.loPassHz.coerceAtLeast(20f)
                                    cur.copy(loPassHz = v, hiPassHz = (cur.hiPassHz * ratio).coerceIn(20f, 20000f))
                                } else cur.copy(loPassHz = v)
                            }
                        }
                    )
                }
                Text("── FILTERS ──", fontFamily = MonoFontFamily, fontSize = 7.5.sp, fontWeight = FontWeight.Bold, color = darkInk)
            }

            // Extra studio controls: DUCK + FREEZE
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                StudioKnob(
                    "DUCK", state.duckingPct, 0f..100f, "${state.duckingPct.toInt()}%",
                    defaultValue = 0f, accentColor = ledAmber, size = 38.dp,
                    style = StudioKnobStyle.CL1B_BLACK, unitHint = "%",
                    labelColor = darkInk, valueBgColor = Color(0xFF191512), valueTextColor = ledAmber,
                    onValueChange = { v -> KobirV2Store.hDelay.update(pluginId) { it.copy(duckingPct = v) } }
                )
                HardwareSegBtn(
                    text = if (state.freeze) "FROZEN" else "FREEZE",
                    active = state.freeze,
                    activeColor = Color(0xFF38BDF8),
                    inactiveBg = Color(0xFF2B2219),
                    activeTextColor = Color(0xFF06131F),
                    onClick = { KobirV2Store.hDelay.update(pluginId, true) { it.copy(freeze = !it.freeze) } }
                )
            }
        }
    }
}

@Composable
private fun VerticalHDelayVuMeter(
    db: Float,
    modifier: Modifier = Modifier
) {
    val norm = ((db + 48f) / 48f).coerceIn(0f, 1f)
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(4.dp))
            .background(Brush.verticalGradient(listOf(Color(0xFF452C14), Color(0xFFF3D59B), Color(0xFFD9AE6E))))
            .border(1.5.dp, Color(0xFF1E1308), RoundedCornerShape(4.dp))
            .padding(horizontal = 4.dp, vertical = 6.dp)
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val labels = listOf(0f, 0.14f, 0.28f, 0.50f, 0.72f, 0.86f, 1.0f)
            labels.forEachIndexed { idx, frac ->
                val y = frac * h
                drawLine(
                    color = if (idx <= 1) Color(0xFFB91C1C) else Color(0xFF2B1C0E),
                    start = Offset(0f, y),
                    end = Offset(w * 0.45f, y),
                    strokeWidth = 1.4.dp.toPx()
                )
            }
            // Horizontal pointer needle
            val ny = (1f - norm) * h
            drawLine(
                color = Color(0xFFDC2626),
                start = Offset(0f, ny),
                end = Offset(w, ny),
                strokeWidth = 2.4.dp.toPx()
            )
        }
        Column(
            modifier = Modifier.fillMaxHeight().align(Alignment.CenterEnd),
            verticalArrangement = Arrangement.SpaceBetween,
            horizontalAlignment = Alignment.End
        ) {
            listOf("0", "6", "12", "24", "48").forEach {
                Text(it, fontFamily = MonoFontFamily, fontSize = 6.5.sp, fontWeight = FontWeight.Bold, color = Color(0xFF2B1C0E))
            }
        }
    }
}
