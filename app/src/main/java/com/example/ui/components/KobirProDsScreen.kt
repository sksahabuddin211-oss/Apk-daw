package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material3.Icon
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.audio.BuiltInProDsPresets
import com.example.audio.KobirV2Store
import com.example.audio.ProDsBandMode
import com.example.audio.ProDsChannelMode
import com.example.audio.ProDsDetectMode
import com.example.audio.ProDsSidechainMode
import com.example.ui.theme.LedGreenSafe
import com.example.ui.theme.MonoFontFamily
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

/**
 * Full-screen KOBIR PRO-DS UI matching the dark-graphite FabFilter Pro-DS reference:
 * - Lime-green `Pro•DS` header + Undo/Redo + A/B + Presets + Bypass
 * - Live animated waveform with yellow/green sibilance highlighting + right-side GR/Out meters
 * - Large yellow THRESHOLD & RANGE knobs (smooth zero-lag + tap-to-type!), Audition button, HPF/LPF bar
 * - SINGLE VOCAL/ALLROUND, WIDE/SPLIT BAND, SIDE CHAIN In/Ext, STEREO LINK + MID/SIDE, LOOKAHEAD
 * - Footer: Oversampling 1x/2x/4x, In Gain, Out Gain
 */
@Composable
fun KobirProDsFace(pluginId: Int, modifier: Modifier = Modifier) {
    val state by KobirV2Store.proDs.flow(pluginId).collectAsStateWithLifecycle()
    val isSlotB by KobirV2Store.proDs.isSlotBFlow(pluginId).collectAsStateWithLifecycle()

    var waveIn by remember { mutableStateOf(FloatArray(128)) }
    var waveSib by remember { mutableStateOf(FloatArray(128)) }
    var writeIdx by remember { mutableStateOf(0) }
    var grDb by remember { mutableFloatStateOf(0f) }
    var outDb by remember { mutableFloatStateOf(-60f) }
    var peakHold by remember { mutableFloatStateOf(-60f) }

    LaunchedEffect(pluginId) {
        while (true) {
            val eng = KobirV2Store.liveProDs[pluginId]
            if (eng != null) {
                waveIn = eng.waveIn.copyOf()
                waveSib = eng.waveSib.copyOf()
                writeIdx = eng.waveWriteIdx
                grDb = eng.meterGrDb
                outDb = eng.meterOutDb
                peakHold = eng.peakHoldDb
            }
            delay(50L)
        }
    }

    val lime = Color(0xFF9DE636)
    val yellow = Color(0xFFFACC15)

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFF1A1B1E))
            .border(0.9.dp, Color(0xFF3E4047))
    ) {
        V2PluginTopBar(
            brandPrefix = "KOBIR",
            pluginTitle = "Pro•DS ⭐",
            accent = lime,
            bgTop = Color(0xFF2D2F35),
            bgBottom = Color(0xFF202126),
            presetName = state.presetName,
            isSlotB = isSlotB,
            bypassed = state.bypass,
            onUndo = { KobirV2Store.proDs.undo(pluginId) },
            onRedo = { KobirV2Store.proDs.redo(pluginId) },
            onToggleAB = { KobirV2Store.proDs.toggleAB(pluginId) },
            onCopyAB = { KobirV2Store.proDs.copyToOtherSlot(pluginId) },
            onPrevPreset = {
                val idx = BuiltInProDsPresets.indexOfFirst { it.presetName == state.presetName }.coerceAtLeast(0)
                KobirV2Store.proDs.applyPreset(pluginId, BuiltInProDsPresets[(idx - 1 + BuiltInProDsPresets.size) % BuiltInProDsPresets.size])
            },
            onNextPreset = {
                val idx = BuiltInProDsPresets.indexOfFirst { it.presetName == state.presetName }.coerceAtLeast(0)
                KobirV2Store.proDs.applyPreset(pluginId, BuiltInProDsPresets[(idx + 1) % BuiltInProDsPresets.size])
            },
            onToggleBypass = { KobirV2Store.proDs.update(pluginId, false) { it.copy(bypass = !it.bypass) } }
        )

        // MAIN ROW: Display + Controls on Left, Vertical GR + Output Meters on Right
        Row(modifier = Modifier.weight(1f).fillMaxWidth()) {
            Column(modifier = Modifier.weight(1f).fillMaxHeight()) {
                // Live Waveform Display with Yellow/Green Sibilance Highlighting
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .background(Brush.verticalGradient(listOf(Color(0xFF141518), Color(0xFF1D1E22))))
                        .padding(horizontal = 4.dp, vertical = 2.dp)
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val w = size.width
                        val h = size.height
                        val midY = h * 0.5f
                        val n = waveIn.size
                        // Center reference line
                        drawLine(yellow.copy(alpha = 0.55f), Offset(0f, midY), Offset(w, midY), strokeWidth = 1.dp.toPx())

                        // Gray dry waveform envelope
                        val inPath = Path()
                        inPath.moveTo(0f, midY)
                        for (i in 0 until n) {
                            val idx = (writeIdx + i) % n
                            val x = (i.toFloat() / (n - 1)) * w
                            val amp = waveIn[idx].coerceIn(0f, 1f) * (h * 0.45f)
                            inPath.lineTo(x, midY - amp)
                        }
                        for (i in n - 1 downTo 0) {
                            val idx = (writeIdx + i) % n
                            val x = (i.toFloat() / (n - 1)) * w
                            val amp = waveIn[idx].coerceIn(0f, 1f) * (h * 0.45f)
                            inPath.lineTo(x, midY + amp)
                        }
                        inPath.close()
                        drawPath(inPath, Color(0xFF64748B).copy(alpha = 0.34f))

                        // Bright Yellow/Green detected sibilance overlay
                        for (i in 0 until n) {
                            val idx = (writeIdx + i) % n
                            val s = waveSib[idx].coerceIn(0f, 1f)
                            if (s > 0.02f) {
                                val x = (i.toFloat() / (n - 1)) * w
                                val amp = s * h * 0.44f
                                drawLine(
                                    color = if (s > 0.35f) yellow else lime,
                                    start = Offset(x, midY - amp),
                                    end = Offset(x, midY + amp),
                                    strokeWidth = (w / n).coerceAtLeast(2f)
                                )
                            }
                        }

                        // Threshold guide line
                        val thNorm = ((state.thresholdDb + 60f) / 60f).coerceIn(0f, 1f)
                        val thY = midY - thNorm * h * 0.42f
                        drawLine(yellow.copy(alpha = 0.65f), Offset(0f, thY), Offset(w, thY), strokeWidth = 0.8.dp.toPx())
                    }

                    // Live GR Badge
                    Text(
                        text = "GR ${"%.1f".format(grDb)} dB",
                        fontFamily = MonoFontFamily,
                        fontSize = 8.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (grDb < -0.5f) yellow else Color(0xFF94A3B8),
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(6.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(Color.Black.copy(alpha = 0.65f))
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }

                // Bottom Matte-Silver/Graphite Control Deck
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Brush.verticalGradient(listOf(Color(0xFF28292E), Color(0xFF1F2024))))
                        .border(0.7.dp, Color(0xFF3E4048))
                        .padding(horizontal = 10.dp, vertical = 7.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Left: Audition + Large Yellow THRESHOLD & RANGE knobs + HPF/LPF bar
                    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            // Headphone Audition button
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(if (state.audition) lime else Color(0xFF2E3326))
                                    .border(1.2.dp, if (state.audition) Color.White else lime.copy(alpha = 0.7f), CircleShape)
                                    .clickable { KobirV2Store.proDs.update(pluginId, false) { it.copy(audition = !it.audition) } },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Rounded.Headphones, "Audition", tint = if (state.audition) Color(0xFF0E1014) else lime, modifier = Modifier.size(16.dp))
                            }
                            StudioKnob(
                                "THRESHOLD", state.thresholdDb, -60f..0f, "${"%.1f".format(state.thresholdDb)}dB",
                                { v -> KobirV2Store.proDs.update(pluginId, false) { it.copy(thresholdDb = v) } },
                                defaultValue = -24f, accentColor = yellow, size = 56.dp, style = StudioKnobStyle.PRO_DS_YELLOW,
                                unitHint = "dB", valueTextColor = yellow
                            )
                            StudioKnob(
                                "RANGE", state.rangeDb, 0f..24f, "${"%.1f".format(state.rangeDb)}dB",
                                { v -> KobirV2Store.proDs.update(pluginId, false) { it.copy(rangeDb = v) } },
                                defaultValue = 10f, accentColor = yellow, size = 56.dp, style = StudioKnobStyle.PRO_DS_YELLOW,
                                unitHint = "dB", valueTextColor = yellow
                            )
                        }
                        // HPF / LPF Detection Band Bar
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                "${"%.1f".format(state.hpFreqHz / 1000f)} kHz",
                                fontFamily = MonoFontFamily, fontSize = 8.sp, fontWeight = FontWeight.Bold, color = yellow,
                                modifier = Modifier.clickable {
                                    val next = if (state.hpFreqHz >= 9000f) 2500f else state.hpFreqHz + 1000f
                                    KobirV2Store.proDs.update(pluginId, false) { it.copy(hpFreqHz = next) }
                                }
                            )
                            Box(
                                modifier = Modifier
                                    .width(108.dp)
                                    .height(14.dp)
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(Color(0xFF101216))
                                    .border(0.8.dp, Color(0xFF474A52), RoundedCornerShape(4.dp))
                                    .pointerInput(Unit) {
                                        detectHorizontalDragGestures { ch, drag ->
                                            ch.consume()
                                            KobirV2Store.proDs.update(pluginId, false) { cur ->
                                                val shift = drag * 55f
                                                val nHp = (cur.hpFreqHz + shift).coerceIn(2000f, 14000f)
                                                val width = (cur.lpFreqHz - cur.hpFreqHz).coerceAtLeast(1500f)
                                                cur.copy(hpFreqHz = nHp, lpFreqHz = (nHp + width).coerceIn(nHp + 800f, 20000f))
                                            }
                                        }
                                    }
                            ) {
                                val f1 = ((state.hpFreqHz - 2000f) / 18000f).coerceIn(0f, 0.9f)
                                val f2 = ((state.lpFreqHz - 2000f) / 18000f).coerceIn(f1 + 0.08f, 1f)
                                Canvas(modifier = Modifier.fillMaxSize()) {
                                    drawRect(
                                        brush = Brush.horizontalGradient(listOf(yellow.copy(alpha = 0.25f), yellow, lime.copy(alpha = 0.3f))),
                                        topLeft = Offset(size.width * f1, 0f),
                                        size = androidx.compose.ui.geometry.Size(size.width * (f2 - f1), size.height)
                                    )
                                }
                            }
                            Text(
                                "${"%.1f".format(state.lpFreqHz / 1000f)} kHz",
                                fontFamily = MonoFontFamily, fontSize = 8.sp, fontWeight = FontWeight.Bold, color = yellow,
                                modifier = Modifier.clickable {
                                    val next = if (state.lpFreqHz >= 19000f) 9000f else state.lpFreqHz + 1500f
                                    KobirV2Store.proDs.update(pluginId, false) { it.copy(lpFreqHz = next.coerceAtLeast(state.hpFreqHz + 800f)) }
                                }
                            )
                        }
                    }

                    // Center: Mode Selectors (SINGLE VOCAL / ALLROUND, WIDE / SPLIT BAND, SIDE CHAIN In/Ext)
                    Column(verticalArrangement = Arrangement.spacedBy(5.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("MODE", fontFamily = MonoFontFamily, fontSize = 7.5.sp, color = Color(0xFF94A3B8))
                        Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                            HardwareSegBtn("SINGLE VOCAL", state.detectMode == ProDsDetectMode.SINGLE_VOCAL, Color(0xFFDC2626), activeTextColor = Color.White) {
                                KobirV2Store.proDs.update(pluginId) { it.copy(detectMode = ProDsDetectMode.SINGLE_VOCAL) }
                            }
                            HardwareSegBtn("ALLROUND", state.detectMode == ProDsDetectMode.ALLROUND, Color(0xFFDC2626), activeTextColor = Color.White) {
                                KobirV2Store.proDs.update(pluginId) { it.copy(detectMode = ProDsDetectMode.ALLROUND) }
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                            HardwareSegBtn("WIDE BAND", state.bandMode == ProDsBandMode.WIDE_BAND, yellow) {
                                KobirV2Store.proDs.update(pluginId) { it.copy(bandMode = ProDsBandMode.WIDE_BAND) }
                            }
                            HardwareSegBtn("SPLIT BAND", state.bandMode == ProDsBandMode.SPLIT_BAND, yellow) {
                                KobirV2Store.proDs.update(pluginId) { it.copy(bandMode = ProDsBandMode.SPLIT_BAND) }
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(3.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text("SC", fontFamily = MonoFontFamily, fontSize = 7.5.sp, color = Color(0xFF94A3B8))
                            HardwareSegBtn("In", state.sidechainMode == ProDsSidechainMode.INTERNAL, lime) {
                                KobirV2Store.proDs.update(pluginId) { it.copy(sidechainMode = ProDsSidechainMode.INTERNAL) }
                            }
                            HardwareSegBtn("Ext", state.sidechainMode == ProDsSidechainMode.EXTERNAL, lime) {
                                KobirV2Store.proDs.update(pluginId) { it.copy(sidechainMode = ProDsSidechainMode.EXTERNAL) }
                            }
                            HardwareSegBtn(state.channelMode.label, state.channelMode != ProDsChannelMode.STEREO, Color(0xFF38BDF8)) {
                                val next = ProDsChannelMode.entries[(ProDsChannelMode.entries.indexOf(state.channelMode) + 1) % ProDsChannelMode.entries.size]
                                KobirV2Store.proDs.update(pluginId) { it.copy(channelMode = next) }
                            }
                        }
                    }

                    // Right: Stereo Link + Lookahead
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        StudioKnob(
                            "LINK", state.stereoLink * 100f, 0f..100f, "${(state.stereoLink * 100f).roundToInt()}%",
                            { v -> KobirV2Store.proDs.update(pluginId, false) { it.copy(stereoLink = v / 100f) } },
                            defaultValue = 100f, accentColor = Color(0xFFE2E8F0), size = 42.dp, style = StudioKnobStyle.MASTER_METAL, unitHint = "%"
                        )
                        StudioKnob(
                            "LOOKAHEAD", state.lookaheadMs, 0f..15f, "${"%.1f".format(state.lookaheadMs)}ms",
                            { v -> KobirV2Store.proDs.update(pluginId, false) { it.copy(lookaheadMs = v) } },
                            defaultValue = 4f, accentColor = lime, size = 42.dp, style = StudioKnobStyle.MASTER_METAL, unitHint = "ms"
                        )
                    }
                }
            }

            // Right-Side Tall Dual GR + Output Peak LED Meter
            Column(
                modifier = Modifier
                    .width(44.dp)
                    .fillMaxHeight()
                    .background(Color(0xFF101215))
                    .border(0.6.dp, Color(0xFF34363D))
                    .padding(horizontal = 4.dp, vertical = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Text("${"%.1f".format(peakHold)}", fontFamily = MonoFontFamily, fontSize = 7.sp, color = if (peakHold > -1f) Color(0xFFEF4444) else lime)
                Row(modifier = Modifier.weight(1f).fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                    // Output Level Bar
                    val outNorm = ((outDb + 48f) / 48f).coerceIn(0f, 1f)
                    Box(modifier = Modifier.weight(1f).fillMaxHeight().background(Color(0xFF1D2025)), contentAlignment = Alignment.BottomCenter) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .fillMaxHeight(outNorm)
                                .background(Brush.verticalGradient(listOf(Color(0xFFEF4444), yellow, lime)))
                        )
                    }
                    // Top-down GR Bar
                    val grNorm = ((-grDb) / 24f).coerceIn(0f, 1f)
                    Box(modifier = Modifier.weight(1f).fillMaxHeight().background(Color(0xFF1D2025)), contentAlignment = Alignment.TopCenter) {
                        Box(modifier = Modifier.fillMaxWidth().fillMaxHeight(grNorm).background(Color(0xFFF97316)))
                    }
                }
                Text("GR", fontFamily = MonoFontFamily, fontSize = 7.sp, color = Color(0xFF94A3B8))
            }
        }

        // Bottom Footer Bar: Oversampling / In Gain / Out Gain
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xFF141518))
                .padding(horizontal = 10.dp, vertical = 3.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Oversampling:", fontFamily = MonoFontFamily, fontSize = 8.sp, color = Color(0xFF94A3B8))
                listOf(1, 2, 4).forEach { os ->
                    HardwareSegBtn("${os}x", state.oversampling == os, lime) {
                        KobirV2Store.proDs.update(pluginId) { it.copy(oversampling = os) }
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "In: ${if (state.inputGainDb >= 0) "+" else ""}${"%.1f".format(state.inputGainDb)} dB",
                    fontFamily = MonoFontFamily, fontSize = 8.sp, color = LedGreenSafe,
                    modifier = Modifier.clickable {
                        val n = if (state.inputGainDb >= 6f) -6f else state.inputGainDb + 2f
                        KobirV2Store.proDs.update(pluginId, false) { it.copy(inputGainDb = n) }
                    }
                )
                Text(
                    "Out: ${if (state.outputGainDb >= 0) "+" else ""}${"%.1f".format(state.outputGainDb)} dB",
                    fontFamily = MonoFontFamily, fontSize = 8.sp, color = yellow,
                    modifier = Modifier.clickable {
                        val n = if (state.outputGainDb >= 6f) -6f else state.outputGainDb + 2f
                        KobirV2Store.proDs.update(pluginId, false) { it.copy(outputGainDb = n) }
                    }
                )
            }
        }
    }
}
