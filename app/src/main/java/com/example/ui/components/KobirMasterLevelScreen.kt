package com.example.ui.components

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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.audio.BuiltInMasterLevelPresets
import com.example.audio.KobirV2Store
import com.example.audio.MasterDitherMode
import com.example.audio.MasterLufsStandard
import com.example.audio.MasterQualityMode
import com.example.ui.theme.MonoFontFamily
import kotlinx.coroutines.delay

/**
 * KOBIR MASTER LEVEL — Reference-matched dark metallic forest-green mastering rack faceplate.
 * Top: INPUT TRIM knob, twin illuminated L/R VintageAmberVuPanel needles, EDGE ROUNDING knob.
 * Middle: crisp dark digital readouts with bright green LED digits for TARGET LUFS + SET LEVEL,
 * INTEGRATED, SHORT-TERM, MOMENTARY (400ms/3000ms), GAIN APPLIED + AUTO, GAIN REDUCTION + LED bar,
 * OUTPUT PEAK + CEILING control.
 * Bottom: DITHER (OFF/24/16), QUALITY (STANDARD/HIGH/8X), LUFS STANDARD (BS.1770-3/4), LATENCY, amber BYPASS.
 */
@Composable
fun KobirMasterLevelFace(
    pluginId: Int,
    modifier: Modifier = Modifier
) {
    val state by KobirV2Store.masterLevel.flow(pluginId).collectAsStateWithLifecycle()
    val isSlotB by KobirV2Store.masterLevel.isSlotBFlow(pluginId).collectAsStateWithLifecycle()

    var vuL by remember { mutableFloatStateOf(-24f) }
    var vuR by remember { mutableFloatStateOf(-24f) }
    var integrated by remember { mutableFloatStateOf(-60f) }
    var shortTerm by remember { mutableFloatStateOf(-60f) }
    var momentary by remember { mutableFloatStateOf(-60f) }
    var grDb by remember { mutableFloatStateOf(0f) }
    var outPeak by remember { mutableFloatStateOf(-60f) }
    var latency by remember { mutableFloatStateOf(5.9f) }

    LaunchedEffect(pluginId) {
        while (true) {
            val eng = KobirV2Store.liveMasterLevel[pluginId]
            if (eng != null) {
                vuL = eng.vuLeftDb
                vuR = eng.vuRightDb
                integrated = eng.integratedLufs
                shortTerm = eng.shortTermLufs
                momentary = eng.momentaryLufs
                grDb = eng.gainReductionDb
                outPeak = eng.outputPeakDbtp
                latency = eng.latencyMs
            }
            delay(50)
        }
    }

    val presetIdx = BuiltInMasterLevelPresets.indexOfFirst { it.presetName == state.presetName }.coerceAtLeast(0)
    val ledGreen = Color(0xFF4ADE80)
    val labelCream = Color(0xFFD5E3D0)

    fun triggerSetLevel() {
        val eng = KobirV2Store.liveMasterLevel[pluginId]
        val computed = eng?.computeSetLevelGain(state.targetLufs) ?: 0f
        KobirV2Store.masterLevel.update(pluginId, true) {
            it.copy(gainAppliedDb = computed)
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xFF3E5838), Color(0xFF2B3F28), Color(0xFF21311E), Color(0xFF1A2718))
                )
            )
            .verticalScroll(rememberScrollState())
    ) {
        V2PluginTopBar(
            brandPrefix = "KOBIR",
            pluginTitle = "MASTER LEVEL",
            accent = ledGreen,
            bgTop = Color(0xFF253722),
            bgBottom = Color(0xFF162214),
            presetName = state.presetName,
            isSlotB = isSlotB,
            bypassed = state.bypass,
            onUndo = { KobirV2Store.masterLevel.undo(pluginId) },
            onRedo = { KobirV2Store.masterLevel.redo(pluginId) },
            onToggleAB = { KobirV2Store.masterLevel.toggleAB(pluginId) },
            onCopyAB = { KobirV2Store.masterLevel.copyToOtherSlot(pluginId) },
            onPrevPreset = {
                val p = BuiltInMasterLevelPresets[(presetIdx - 1 + BuiltInMasterLevelPresets.size) % BuiltInMasterLevelPresets.size]
                KobirV2Store.masterLevel.applyPreset(pluginId, p)
            },
            onNextPreset = {
                val p = BuiltInMasterLevelPresets[(presetIdx + 1) % BuiltInMasterLevelPresets.size]
                KobirV2Store.masterLevel.applyPreset(pluginId, p)
            },
            onToggleBypass = { KobirV2Store.masterLevel.update(pluginId, true) { it.copy(bypass = !it.bypass) } }
        )

        // === TOP ROW: INPUT TRIM + TWIN ANALOG VU METERS + EDGE ROUNDING ===
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            StudioKnob(
                label = "INPUT TRIM",
                value = state.inputTrimDb,
                valueRange = -12f..12f,
                valueText = "${if (state.inputTrimDb > 0f) "+" else ""}${"%.1f".format(state.inputTrimDb)} dB",
                defaultValue = 0f,
                accentColor = ledGreen,
                bipolar = true,
                size = 64.dp,
                style = StudioKnobStyle.MASTER_METAL,
                unitHint = "dB",
                labelColor = labelCream,
                valueBgColor = Color(0xFF0A140A),
                valueTextColor = ledGreen,
                onValueChange = { v -> KobirV2Store.masterLevel.update(pluginId) { it.copy(inputTrimDb = v) } }
            )

            Row(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 14.dp)
                    .height(106.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color(0xFF0B0F0A))
                    .border(2.dp, Color(0xFF141E12), RoundedCornerShape(8.dp))
                    .padding(5.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                VintageAmberVuPanel(
                    label = "L",
                    normValue = ((vuL + 24f) / 27f).coerceIn(0f, 1f),
                    peakLit = vuL >= -0.3f,
                    modifier = Modifier.weight(1f).fillMaxSize()
                )
                VintageAmberVuPanel(
                    label = "R",
                    normValue = ((vuR + 24f) / 27f).coerceIn(0f, 1f),
                    peakLit = vuR >= -0.3f,
                    modifier = Modifier.weight(1f).fillMaxSize()
                )
            }

            StudioKnob(
                label = "EDGE ROUNDING",
                value = state.edgeRoundingPct,
                valueRange = 0f..100f,
                valueText = "${state.edgeRoundingPct.toInt()}%",
                defaultValue = 35f,
                accentColor = ledGreen,
                size = 64.dp,
                style = StudioKnobStyle.MASTER_METAL,
                unitHint = "% Clean..Round",
                labelColor = labelCream,
                valueBgColor = Color(0xFF0A140A),
                valueTextColor = ledGreen,
                onValueChange = { v -> KobirV2Store.masterLevel.update(pluginId) { it.copy(edgeRoundingPct = v) } }
            )
        }

        // === MIDDLE LUFS DIGITAL READOUT BANK ===
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xFF1D2C1A))
                .border(0.8.dp, Color(0xFF4F6B48).copy(alpha = 0.55f))
                .padding(horizontal = 8.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.Top
        ) {
            // TARGET LUFS + SET LEVEL
            Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("TARGET LUFS", fontFamily = MonoFontFamily, fontSize = 7.5.sp, fontWeight = FontWeight.Bold, color = labelCream)
                StudioKnob(
                    label = "",
                    value = state.targetLufs,
                    valueRange = -36f..-5f,
                    valueText = "${"%.1f".format(state.targetLufs)}",
                    defaultValue = -14f,
                    accentColor = ledGreen,
                    size = 34.dp,
                    style = StudioKnobStyle.MASTER_METAL,
                    unitHint = "LUFS -36..-5",
                    valueBgColor = Color(0xFF071108),
                    valueTextColor = ledGreen,
                    onValueChange = { v -> KobirV2Store.masterLevel.update(pluginId) { it.copy(targetLufs = v) } }
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(4.dp))
                        .background(Brush.verticalGradient(listOf(Color(0xFF5FA64F), Color(0xFF3E7831))))
                        .border(0.8.dp, Color(0xFF9DE68B), RoundedCornerShape(4.dp))
                        .clickable { triggerSetLevel() }
                        .padding(vertical = 5.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text("SET LEVEL", fontFamily = MonoFontFamily, fontSize = 7.5.sp, fontWeight = FontWeight.Bold, color = Color(0xFFF0FDF4))
                }
            }

            // INTEGRATED + SHORT-TERM LUFS
            Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(5.dp)) {
                LedMeterBox("INTEGRATED", if (integrated <= -55f) "--.-" else "${"%.1f".format(integrated)}", ledGreen)
                LedMeterBox("SHORT-TERM", if (shortTerm <= -55f) "--.-" else "${"%.1f".format(shortTerm)}", ledGreen)
            }

            // MOMENTARY LUFS + 400ms / 3000ms switch
            Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(5.dp)) {
                LedMeterBox("MOMENTARY", if (momentary <= -55f) "--.-" else "${"%.1f".format(momentary)}", ledGreen)
                Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                    HardwareSegBtn(
                        text = "400ms",
                        active = !state.extendedMomentary,
                        activeColor = ledGreen,
                        inactiveBg = Color(0xFF10190E),
                        onClick = { KobirV2Store.masterLevel.update(pluginId) { it.copy(extendedMomentary = false) } }
                    )
                    HardwareSegBtn(
                        text = "3s",
                        active = state.extendedMomentary,
                        activeColor = ledGreen,
                        inactiveBg = Color(0xFF10190E),
                        onClick = { KobirV2Store.masterLevel.update(pluginId) { it.copy(extendedMomentary = true) } }
                    )
                }
            }

            // GAIN APPLIED + AUTO + RESET
            Column(modifier = Modifier.weight(0.95f), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(5.dp)) {
                LedMeterBox("GAIN APPLIED", "${if (state.gainAppliedDb > 0f) "+" else ""}${"%.1f".format(state.gainAppliedDb)}", ledGreen)
                Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                    HardwareSegBtn(
                        text = "AUTO",
                        active = state.autoGain,
                        activeColor = ledGreen,
                        inactiveBg = Color(0xFF10190E),
                        onClick = {
                            val eng = KobirV2Store.liveMasterLevel[pluginId]
                            val next = !state.autoGain
                            KobirV2Store.masterLevel.update(pluginId, true) {
                                it.copy(
                                    autoGain = next,
                                    gainAppliedDb = if (next && eng != null) eng.computeSetLevelGain(it.targetLufs) else it.gainAppliedDb
                                )
                            }
                        }
                    )
                    HardwareSegBtn(
                        text = "RST",
                        active = false,
                        activeColor = Color(0xFFF59E0B),
                        inactiveBg = Color(0xFF10190E),
                        onClick = { KobirV2Store.liveMasterLevel[pluginId]?.resetMeasurements() }
                    )
                }
            }

            // GAIN REDUCTION + LED BAR
            Column(modifier = Modifier.weight(1.05f), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(5.dp)) {
                LedMeterBox("GAIN REDUCTION", "${"%.1f".format(grDb)}", if (grDb < -3f) Color(0xFFFACC15) else ledGreen)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(14.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .background(Color(0xFF071108))
                        .padding(2.dp),
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    val lit = ((-grDb) / 18f * 12f).toInt().coerceIn(0, 12)
                    for (seg in 0 until 12) {
                        val active = seg < lit
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxSize()
                                .background(
                                    when {
                                        !active -> Color(0xFF1C2919)
                                        seg >= 9 -> Color(0xFFEF4444)
                                        seg >= 6 -> Color(0xFFFACC15)
                                        else -> ledGreen
                                    }
                                )
                        )
                    }
                }
            }

            // OUTPUT PEAK + CEILING tap-to-type
            Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(5.dp)) {
                LedMeterBox("OUTPUT PEAK", if (outPeak <= -55f) "--.-" else "${"%.2f".format(outPeak)}", if (outPeak >= state.ceilingDbtp) Color(0xFFFACC15) else ledGreen)
                StudioKnob(
                    label = "",
                    value = state.ceilingDbtp,
                    valueRange = -6f..-0.01f,
                    valueText = "${"%.2f".format(state.ceilingDbtp)} dBTP",
                    defaultValue = -1.0f,
                    accentColor = ledGreen,
                    size = 1.dp,
                    unitHint = "dBTP -6..-0.01",
                    valueBgColor = Color(0xFF071108),
                    valueTextColor = Color(0xFFBBF7D0),
                    onValueChange = { v -> KobirV2Store.masterLevel.update(pluginId) { it.copy(ceilingDbtp = v) } }
                )
            }
        }

        // === BOTTOM BAR: DITHER • QUALITY • LUFS STANDARD • LATENCY • AMBER BYPASS ===
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xFF182516))
                .padding(horizontal = 10.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(horizontalAlignment = Alignment.Start, verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text("DITHER", fontFamily = MonoFontFamily, fontSize = 7.5.sp, fontWeight = FontWeight.Bold, color = labelCream)
                Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                    MasterDitherMode.entries.forEach { d ->
                        HardwareSegBtn(
                            text = d.label,
                            active = state.dither == d,
                            activeColor = ledGreen,
                            inactiveBg = Color(0xFF0F180D),
                            onClick = { KobirV2Store.masterLevel.update(pluginId, true) { it.copy(dither = d) } }
                        )
                    }
                }
            }

            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text("QUALITY", fontFamily = MonoFontFamily, fontSize = 7.5.sp, fontWeight = FontWeight.Bold, color = labelCream)
                Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                    MasterQualityMode.entries.forEach { q ->
                        HardwareSegBtn(
                            text = q.label,
                            active = state.quality == q,
                            activeColor = ledGreen,
                            inactiveBg = Color(0xFF0F180D),
                            onClick = { KobirV2Store.masterLevel.update(pluginId, true) { it.copy(quality = q) } }
                        )
                    }
                }
            }

            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text("LUFS STANDARD", fontFamily = MonoFontFamily, fontSize = 7.5.sp, fontWeight = FontWeight.Bold, color = labelCream)
                Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                    MasterLufsStandard.entries.forEach { st ->
                        HardwareSegBtn(
                            text = st.label,
                            active = state.standard == st,
                            activeColor = ledGreen,
                            inactiveBg = Color(0xFF0F180D),
                            onClick = { KobirV2Store.masterLevel.update(pluginId, true) { it.copy(standard = st) } }
                        )
                    }
                }
            }

            LedMeterBox("LATENCY", "${"%.1f".format(latency)}ms", ledGreen, modifier = Modifier.width(66.dp))

            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text("BYPASS", fontFamily = MonoFontFamily, fontSize = 7.5.sp, fontWeight = FontWeight.Bold, color = labelCream)
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(if (state.bypass) Color(0xFFF59E0B) else Color(0xFF423418))
                        .border(1.2.dp, if (state.bypass) Color(0xFFFDE68A) else Color(0xFF786234), RoundedCornerShape(4.dp))
                        .clickable { KobirV2Store.masterLevel.update(pluginId, true) { it.copy(bypass = !it.bypass) } }
                )
            }
        }
    }
}

@Composable
private fun LedMeterBox(
    label: String,
    value: String,
    valueColor: Color,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(label, fontFamily = MonoFontFamily, fontSize = 6.8.sp, fontWeight = FontWeight.Bold, color = Color(0xFFD5E3D0), maxLines = 1)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(4.dp))
                .background(Color(0xFF071108))
                .border(0.8.dp, Color(0xFF344B30), RoundedCornerShape(4.dp))
                .padding(horizontal = 4.dp, vertical = 4.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = value,
                fontFamily = MonoFontFamily,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                color = valueColor,
                textAlign = TextAlign.Center,
                maxLines = 1
            )
        }
    }
}
