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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Refresh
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.audio.BuiltInClarityPresets
import com.example.audio.ClarityAnalysisMode
import com.example.audio.ClarityModelType
import com.example.audio.KobirV2Store
import com.example.ui.theme.LedGreenSafe
import com.example.ui.theme.MonoFontFamily
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

/**
 * Full-screen KOBIR CLARITY AI UI matching the turquoise/cyan/deep-purple Waves Clarity Vx reference:
 * - Neural Network selector (Broad Voice / Deep Clean / ECO Voice), Reset State, SINGLE/DOUBLE Analysis, WIDTH knob
 * - Giant glowing purple neural-network rotary knob (CLEAN / AMOUNT 0–100%, tap value below to type!)
 * - Circular real-time spectrum displaying Cleaned Voice (white/cyan) vs Removed Noise (magenta/purple) + VAD pill
 */
@Composable
fun KobirClarityAiFace(pluginId: Int, modifier: Modifier = Modifier) {
    val state by KobirV2Store.clarityAi.flow(pluginId).collectAsStateWithLifecycle()
    val isSlotB by KobirV2Store.clarityAi.isSlotBFlow(pluginId).collectAsStateWithLifecycle()

    var cleanSpec by remember { mutableStateOf(FloatArray(40)) }
    var removedSpec by remember { mutableStateOf(FloatArray(40)) }
    var vadOn by remember { mutableStateOf(false) }
    var inDb by remember { mutableFloatStateOf(-60f) }
    var outDb by remember { mutableFloatStateOf(-60f) }

    LaunchedEffect(pluginId) {
        while (true) {
            val eng = KobirV2Store.liveClarity[pluginId]
            if (eng != null) {
                cleanSpec = eng.uiCleanSpec.copyOf()
                removedSpec = eng.uiRemovedSpec.copyOf()
                vadOn = eng.vadActive
                inDb = eng.meterInDb
                outDb = eng.meterOutDb
            }
            delay(55L)
        }
    }

    val cyan = Color(0xFF22D3EE)
    val magenta = Color(0xFFE879F9)

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.linearGradient(
                    listOf(Color(0xFF06B6D4), Color(0xFF0E7490), Color(0xFF1E3A5F), Color(0xFF2E1065))
                )
            )
            .border(1.dp, cyan.copy(alpha = 0.55f))
    ) {
        V2PluginTopBar(
            brandPrefix = "KOBIR",
            pluginTitle = "CLARITY AI ⭐",
            accent = cyan,
            bgTop = Color(0xFF0A2A3B),
            bgBottom = Color(0xFF071B29),
            presetName = state.presetName,
            isSlotB = isSlotB,
            bypassed = state.bypass,
            onUndo = { KobirV2Store.clarityAi.undo(pluginId) },
            onRedo = { KobirV2Store.clarityAi.redo(pluginId) },
            onToggleAB = { KobirV2Store.clarityAi.toggleAB(pluginId) },
            onCopyAB = { KobirV2Store.clarityAi.copyToOtherSlot(pluginId) },
            onPrevPreset = {
                val idx = BuiltInClarityPresets.indexOfFirst { it.presetName == state.presetName }.coerceAtLeast(0)
                KobirV2Store.clarityAi.applyPreset(pluginId, BuiltInClarityPresets[(idx - 1 + BuiltInClarityPresets.size) % BuiltInClarityPresets.size])
            },
            onNextPreset = {
                val idx = BuiltInClarityPresets.indexOfFirst { it.presetName == state.presetName }.coerceAtLeast(0)
                KobirV2Store.clarityAi.applyPreset(pluginId, BuiltInClarityPresets[(idx + 1) % BuiltInClarityPresets.size])
            },
            onToggleBypass = { KobirV2Store.clarityAi.update(pluginId, false) { it.copy(bypass = !it.bypass) } }
        )

        Row(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            // LEFT: Reset + Neural Network Model selector + Analysis + Width
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Reset Neural State circular button
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(Color(0xFF0F172A).copy(alpha = 0.8f))
                        .border(1.dp, cyan.copy(alpha = 0.65f), CircleShape)
                        .clickable { KobirV2Store.liveClarity[pluginId]?.resetState() },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Rounded.Refresh, "Reset Neural State", tint = Color.White, modifier = Modifier.size(18.dp))
                }

                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("NEURAL NETWORK", fontFamily = MonoFontFamily, fontSize = 8.sp, fontWeight = FontWeight.Bold, color = Color.White)
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(18.dp))
                            .background(Color(0xFF0B1420))
                            .border(1.3.dp, Color(0xFF94A3B8), RoundedCornerShape(18.dp))
                            .clickable {
                                val list = ClarityModelType.entries
                                val next = list[(list.indexOf(state.model) + 1) % list.size]
                                KobirV2Store.clarityAi.update(pluginId) { it.copy(model = next) }
                            }
                            .padding(horizontal = 14.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(state.model.label, fontFamily = MonoFontFamily, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = cyan)
                    }
                    Text(state.model.desc, fontFamily = MonoFontFamily, fontSize = 7.sp, color = Color(0xFFE0F2FE))
                }

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text("ANALYSIS", fontFamily = MonoFontFamily, fontSize = 7.5.sp, fontWeight = FontWeight.Bold, color = Color.White)
                        HardwareSegBtn(
                            state.analysisMode.label,
                            true,
                            Color(0xFF0F172A),
                            activeTextColor = cyan
                        ) {
                            val next = if (state.analysisMode == ClarityAnalysisMode.SINGLE) ClarityAnalysisMode.DOUBLE else ClarityAnalysisMode.SINGLE
                            KobirV2Store.clarityAi.update(pluginId) { it.copy(analysisMode = next) }
                        }
                    }
                    StudioKnob(
                        "WIDTH", state.width * 100f, 0f..100f, "${(state.width * 100f).roundToInt()}%",
                        { v -> KobirV2Store.clarityAi.update(pluginId, false) { it.copy(width = v / 100f) } },
                        defaultValue = 100f, accentColor = cyan, size = 44.dp, style = StudioKnobStyle.MASTER_METAL,
                        unitHint = "%", valueBgColor = Color(0xFF0B1420), valueTextColor = cyan
                    )
                }
            }

            // CENTER: Giant Glowing Purple Neural Network Knob (0-100%)
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                StudioKnob(
                    label = "",
                    value = state.amount * 100f,
                    valueRange = 0f..100f,
                    valueText = "${(state.amount * 100f).roundToInt()}%",
                    onValueChange = { v -> KobirV2Store.clarityAi.update(pluginId, false) { it.copy(amount = v / 100f) } },
                    defaultValue = 52f,
                    accentColor = magenta,
                    size = 148.dp,
                    style = StudioKnobStyle.CLARITY_NEURAL,
                    unitHint = "%",
                    valueBgColor = Color(0xFF1A082E),
                    valueTextColor = Color(0xFFF5D0FE)
                )
                Text("AI CLEAN AMOUNT", fontFamily = MonoFontFamily, fontSize = 8.5.sp, fontWeight = FontWeight.Bold, color = Color(0xFFF5D0FE))
            }

            // RIGHT: Circular Voice vs Removed-Noise Live Spectrum + A/B Audition + VAD
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(
                    modifier = Modifier
                        .size(116.dp)
                        .clip(CircleShape)
                        .background(Color(0xFF080A12))
                        .border(2.2.dp, Color(0xFF4C1D95), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Canvas(modifier = Modifier.fillMaxSize().padding(10.dp)) {
                        val w = size.width
                        val h = size.height
                        val n = cleanSpec.size
                        // Removed noise filled in purple/magenta
                        val rmPath = Path().apply { moveTo(0f, h) }
                        val clPath = Path().apply { moveTo(0f, h) }
                        for (i in 0 until n) {
                            val x = (i.toFloat() / (n - 1)) * w
                            rmPath.lineTo(x, h - (removedSpec[i] + cleanSpec[i]).coerceIn(0f, 1f) * h * 0.85f)
                            clPath.lineTo(x, h - cleanSpec[i].coerceIn(0f, 1f) * h * 0.85f)
                        }
                        rmPath.lineTo(w, h); rmPath.close()
                        clPath.lineTo(w, h); clPath.close()
                        drawPath(rmPath, magenta.copy(alpha = 0.55f))
                        drawPath(clPath, cyan.copy(alpha = 0.65f))
                        drawPath(clPath, Color.White.copy(alpha = 0.9f), style = Stroke(1.3.dp.toPx()))
                    }
                    Text(
                        text = if (vadOn) "VOICE" else "NOISE",
                        fontFamily = MonoFontFamily, fontSize = 7.sp, fontWeight = FontWeight.Bold,
                        color = if (vadOn) LedGreenSafe else magenta,
                        modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 8.dp)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    HardwareSegBtn(
                        if (state.auditionOriginal) "ORIGINAL" else "CLEANED",
                        true,
                        if (state.auditionOriginal) Color(0xFFF59E0B) else magenta,
                        activeTextColor = Color(0xFF0A0A12)
                    ) {
                        KobirV2Store.clarityAi.update(pluginId, false) { it.copy(auditionOriginal = !it.auditionOriginal) }
                    }
                }
                Text(
                    "IN ${"%.0f".format(inDb)} • OUT ${"%.0f".format(outDb)} dB",
                    fontFamily = MonoFontFamily, fontSize = 7.5.sp, color = Color(0xFFE0F2FE)
                )
            }
        }
    }
}
