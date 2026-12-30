package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.audio.AutoTuneScale
import com.example.audio.DspChainParams
import com.example.audio.NOTE_NAMES
import com.example.ui.theme.BrushedSilverBright
import com.example.ui.theme.BrushedSilverDim
import com.example.ui.theme.CyanStudio
import com.example.ui.theme.CyanStudioDim
import com.example.ui.theme.MetallicBorder
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.StudioPanelDark
import com.example.ui.theme.StudioRackWell
import com.example.ui.theme.StudioVoid

@Composable
fun AutoTuneRackCard(
    params: DspChainParams,
    detectedNote: String,
    onUpdate: ((DspChainParams) -> DspChainParams) -> Unit
) {
    PluginRackCard(
        title = "Auto-Tune",
        modelBadge = "LIVE PITCH CORRECTION • NOTE: $detectedNote",
        enabled = params.autoTuneEnabled,
        accentColor = TunePink,
        onToggle = { on -> onUpdate { it.copy(autoTuneEnabled = on) } }
    ) {
        // Key selector row (C .. B)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            NOTE_NAMES.forEachIndexed { idx, note ->
                val sel = params.autoTuneKey == idx
                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (sel) TunePink.copy(alpha = 0.24f) else StudioRackWell)
                        .border(
                            width = 1.dp,
                            color = if (sel) TunePink else MetallicBorder.copy(alpha = 0.4f),
                            shape = RoundedCornerShape(8.dp)
                        )
                        .clickable { onUpdate { it.copy(autoTuneKey = idx) } }
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = note,
                        fontFamily = MonoFontFamily,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (sel) TunePink else BrushedSilverDim
                    )
                }
            }
        }

        Spacer(Modifier.height(8.dp))

        // Scale pills
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            AutoTuneScale.entries.forEach { scale ->
                val sel = params.autoTuneScale == scale
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (sel) TunePink.copy(alpha = 0.22f) else StudioRackWell)
                        .border(
                            width = 1.dp,
                            color = if (sel) TunePink else MetallicBorder.copy(alpha = 0.4f),
                            shape = RoundedCornerShape(8.dp)
                        )
                        .clickable { onUpdate { it.copy(autoTuneScale = scale) } }
                        .padding(vertical = 7.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = scale.label.uppercase(),
                        fontFamily = MonoFontFamily,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (sel) TunePink else BrushedSilverDim,
                        maxLines = 1
                    )
                }
            }
        }

        Spacer(Modifier.height(12.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            RotaryKnob(
                label = "Retune Speed",
                value = params.autoTuneSpeedMs,
                valueRange = 2f..120f,
                valueText = "${params.autoTuneSpeedMs.toInt()} ms",
                defaultValue = 25f,
                accentColor = TunePink,
                size = 76.dp,
                enabled = params.autoTuneEnabled,
                onValueChange = { v -> onUpdate { it.copy(autoTuneSpeedMs = v) } }
            )
            RotaryKnob(
                label = "Correction Mix",
                value = params.autoTuneMix,
                valueRange = 0f..1f,
                valueText = "${(params.autoTuneMix * 100).toInt()}%",
                defaultValue = 0.75f,
                accentColor = TunePink,
                size = 76.dp,
                enabled = params.autoTuneEnabled,
                onValueChange = { v -> onUpdate { it.copy(autoTuneMix = v) } }
            )
        }
    }
}

@Composable
fun DoublerRackCard(
    params: DspChainParams,
    onUpdate: ((DspChainParams) -> DspChainParams) -> Unit
) {
    PluginRackCard(
        title = "Vocal Doubler",
        modelBadge = "STEREO CHORUS & WIDENER",
        enabled = params.doublerEnabled,
        accentColor = DoublerTeal,
        onToggle = { on -> onUpdate { it.copy(doublerEnabled = on) } }
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            RotaryKnob(
                label = "Rate",
                value = params.doublerRateHz,
                valueRange = 0.15f..4.0f,
                valueText = "${"%.1f".format(params.doublerRateHz)} Hz",
                defaultValue = 0.8f,
                accentColor = DoublerTeal,
                size = 66.dp,
                enabled = params.doublerEnabled,
                onValueChange = { v -> onUpdate { it.copy(doublerRateHz = v) } }
            )
            RotaryKnob(
                label = "Depth",
                value = params.doublerDepthMs,
                valueRange = 0.5f..12f,
                valueText = "${"%.1f".format(params.doublerDepthMs)} ms",
                defaultValue = 5.0f,
                accentColor = DoublerTeal,
                size = 66.dp,
                enabled = params.doublerEnabled,
                onValueChange = { v -> onUpdate { it.copy(doublerDepthMs = v) } }
            )
            RotaryKnob(
                label = "Width",
                value = params.doublerWidth,
                valueRange = 0f..1f,
                valueText = "${(params.doublerWidth * 100).toInt()}%",
                defaultValue = 0.75f,
                accentColor = DoublerTeal,
                size = 66.dp,
                enabled = params.doublerEnabled,
                onValueChange = { v -> onUpdate { it.copy(doublerWidth = v) } }
            )
            RotaryKnob(
                label = "Mix",
                value = params.doublerMix,
                valueRange = 0f..0.85f,
                valueText = "${(params.doublerMix * 100).toInt()}%",
                defaultValue = 0.25f,
                accentColor = DoublerTeal,
                size = 66.dp,
                enabled = params.doublerEnabled,
                onValueChange = { v -> onUpdate { it.copy(doublerMix = v) } }
            )
        }
    }
}

@Composable
fun ReverbPresetChipsRow(
    onApplyPreset: (roomSize: Float, damping: Float, mix: Float) -> Unit
) {
    val presets = listOf(
        Triple("BOOTH", 0.22f, 0.72f) to 0.10f,
        Triple("PLATE", 0.48f, 0.42f) to 0.18f,
        Triple("ROOM", 0.62f, 0.55f) to 0.22f,
        Triple("HALL", 0.88f, 0.30f) to 0.32f
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        presets.forEach { (cfg, mix) ->
            val (label, size, damp) = cfg
            Box(
                modifier = Modifier
                    .weight(1f)
                    .minimumInteractiveComponentSize()
                    .clip(RoundedCornerShape(8.dp))
                    .background(StudioRackWell)
                    .border(1.dp, MetallicBorder.copy(alpha = 0.45f), RoundedCornerShape(8.dp))
                    .clickable { onApplyPreset(size, damp, mix) }
                    .padding(vertical = 6.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = label,
                    fontFamily = MonoFontFamily,
                    fontSize = 9.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = EqColorAir
                )
            }
        }
    }
}

@Composable
fun BpmSyncDelayRow(
    bpm: Float,
    division: String,
    onSyncDelay: (newBpm: Float, newDiv: String, delayMs: Float) -> Unit
) {
    val tapTimes = remember { mutableStateListOf<Long>() }
    var lastTapMs by remember { mutableLongStateOf(0L) }

    fun divisionMultiplier(div: String): Float = when (div) {
        "1/4" -> 1.0f
        "1/8D" -> 0.75f
        "1/8" -> 0.5f
        "1/16" -> 0.25f
        else -> 0.5f
    }

    fun calcDelayMs(b: Float, div: String): Float {
        val quarter = 60000f / b.coerceIn(50f, 220f)
        return (quarter * divisionMultiplier(div)).coerceIn(80f, 650f)
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(StudioRackWell)
                    .border(1.dp, EqColorLow.copy(alpha = 0.55f), RoundedCornerShape(8.dp))
                    .padding(horizontal = 10.dp, vertical = 6.dp)
            ) {
                Text(
                    text = "${bpm.toInt()} BPM",
                    fontFamily = MonoFontFamily,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = EqColorLow
                )
            }

            OutlinedButton(
                onClick = {
                    val now = System.currentTimeMillis()
                    if (lastTapMs > 0 && now - lastTapMs > 2200L) {
                        tapTimes.clear()
                    }
                    lastTapMs = now
                    tapTimes.add(now)
                    if (tapTimes.size > 6) tapTimes.removeAt(0)
                    if (tapTimes.size >= 2) {
                        val avgInterval = (tapTimes.last() - tapTimes.first()).toFloat() / (tapTimes.size - 1)
                        val newBpm = (60000f / avgInterval.coerceAtLeast(250f)).coerceIn(50f, 220f)
                        onSyncDelay(newBpm, division, calcDelayMs(newBpm, division))
                    }
                },
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                modifier = Modifier.height(36.dp)
            ) {
                Text("TAP TEMPO", fontSize = 10.sp, color = EqColorLow)
            }
            Spacer(Modifier.weight(1f))
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            listOf("1/4", "1/8D", "1/8", "1/16").forEach { div ->
                val sel = division == div
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (sel) EqColorLow.copy(alpha = 0.22f) else StudioRackWell)
                        .border(
                            width = 1.dp,
                            color = if (sel) EqColorLow else MetallicBorder.copy(alpha = 0.4f),
                            shape = RoundedCornerShape(8.dp)
                        )
                        .clickable { onSyncDelay(bpm, div, calcDelayMs(bpm, div)) }
                        .padding(vertical = 6.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = div,
                        fontFamily = MonoFontFamily,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (sel) EqColorLow else BrushedSilverDim
                    )
                }
            }
        }
    }
}

@Composable
fun LufsMeterStrip(lufsDb: Float, modifier: Modifier = Modifier) {
    val norm = ((lufsDb + 42f) / 42f).coerceIn(0f, 1f)
    val nearTarget = lufsDb in -16.5f..-11.5f
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(StudioRackWell)
            .padding(horizontal = 10.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = "LUFS",
            fontFamily = MonoFontFamily,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            color = if (nearTarget) EqColorLow else LimiterCoral
        )
        LinearProgressIndicator(
            progress = { norm },
            color = if (nearTarget) EqColorLow else if (lufsDb > -11.5f) LimiterCoral else CyanStudio,
            trackColor = StudioVoid,
            modifier = Modifier
                .weight(1f)
                .height(6.dp)
                .clip(RoundedCornerShape(3.dp))
        )
        Text(
            text = if (lufsDb <= -59f) "-- LUFS" else "${"%.1f".format(lufsDb)}",
            fontFamily = MonoFontFamily,
            fontSize = 10.sp,
            color = BrushedSilverBright
        )
        Text(
            text = "TGT -14",
            fontFamily = MonoFontFamily,
            fontSize = 8.5.sp,
            color = BrushedSilverDim
        )
    }
}

@Composable
fun SaveCustomPresetDialog(
    onDismiss: () -> Unit,
    onSave: (String) -> Unit
) {
    var name by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = StudioPanelDark,
        title = { Text("Save Custom Preset", color = BrushedSilverBright) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "Save your current EQ, Auto-Tune, Compressor, Doubler, Reverb & Delay knobs for 1-tap reuse.",
                    style = MaterialTheme.typography.bodySmall,
                    color = BrushedSilverDim
                )
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Preset Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { if (name.isNotBlank()) onSave(name) },
                enabled = name.isNotBlank(),
                colors = ButtonDefaults.buttonColors(containerColor = CyanStudio, contentColor = StudioVoid)
            ) {
                Text("SAVE")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("CANCEL", color = BrushedSilverDim)
            }
        }
    )
}
