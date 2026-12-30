package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.AutoGraph
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.FastRewind
import androidx.compose.material.icons.rounded.FilterNone
import androidx.compose.material.icons.rounded.FitScreen
import androidx.compose.material.icons.rounded.LinearScale
import androidx.compose.material.icons.rounded.NearMe
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.TrendingUp
import androidx.compose.material.icons.rounded.ZoomIn
import androidx.compose.material.icons.rounded.ZoomOut
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.audio.AudioStats
import com.example.audio.EditorRulerMode
import com.example.audio.EditorTool
import com.example.ui.theme.BrushedSilverBright
import com.example.ui.theme.BrushedSilverDim
import com.example.ui.theme.CyanStudio
import com.example.ui.theme.CyanStudioDim
import com.example.ui.theme.CyanStudioSoft
import com.example.ui.theme.LedAmberWarn
import com.example.ui.theme.LedGreenSafe
import com.example.ui.theme.MetallicBorder
import com.example.ui.theme.MetallicBorderSoft
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.StudioPanelDark
import com.example.ui.theme.StudioPanelLight
import com.example.ui.theme.StudioRackWell
import com.example.ui.theme.StudioVoid
import kotlin.math.roundToInt

/**
 * Signature Logic Pro sunken dark-slate LCD Transport Display + Hardware Transport Controls.
 */
@Composable
fun DawLcdTransportBar(
    positionMs: Long,
    durationMs: Long,
    bpm: Float,
    sampleRate: Int,
    bitDepth: Int,
    stats: AudioStats?,
    isPlaying: Boolean,
    cycleEnabled: Boolean,
    playbackRate: Float,
    undoCount: Int,
    redoCount: Int,
    hasAudio: Boolean,
    onReturnToZero: () -> Unit,
    onStepBack: () -> Unit,
    onTogglePlay: () -> Unit,
    onStepForward: () -> Unit,
    onToggleCycle: () -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onSave: () -> Unit,
    onAdjustBpm: (Float) -> Unit
) {
    val barBeat = formatBarBeat(positionMs, bpm)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(
                Brush.verticalGradient(listOf(StudioPanelLight, StudioPanelDark))
            )
            .border(1.dp, MetallicBorder, RoundedCornerShape(10.dp))
            .padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Recessed LCD Screen
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(7.dp))
                .background(
                    Brush.verticalGradient(listOf(Color(0xFF10151C), Color(0xFF18202B)))
                )
                .border(1.dp, MetallicBorderSoft, RoundedCornerShape(7.dp))
                .padding(horizontal = 10.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            LcdMetric(label = "TIME", value = formatMsPrecise(positionMs), valueColor = Color.White)
            LcdMetric(label = "BAR.BEAT", value = barBeat, valueColor = CyanStudioSoft)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .clip(RoundedCornerShape(4.dp))
                    .clickable { onAdjustBpm(if (bpm >= 180f) 90f else bpm + 5f) }
                    .padding(horizontal = 3.dp, vertical = 1.dp)
            ) {
                LcdMetric(label = "BPM", value = "${bpm.roundToInt()}", valueColor = LedAmberWarn)
            }
            LcdMetric(
                label = "PEAK",
                value = stats?.let { "${"%.1f".format(it.peakDb)}dB" } ?: "--",
                valueColor = if ((stats?.peakDb ?: -60f) > -0.5f) Color(0xFFFF453A) else LedGreenSafe
            )
            LcdMetric(
                label = "FMT",
                value = if (hasAudio) "${sampleRate / 1000}k/${bitDepth}" else "--",
                valueColor = BrushedSilverDim
            )
        }

        // Transport Buttons Row
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                IconButton(
                    onClick = onReturnToZero,
                    enabled = hasAudio,
                    modifier = Modifier.testTag("daw_rtz_button")
                ) {
                    Icon(Icons.Rounded.SkipPrevious, contentDescription = "Return to Zero", tint = BrushedSilverBright)
                }
                IconButton(
                    onClick = onStepBack,
                    enabled = hasAudio,
                    modifier = Modifier.testTag("daw_rewind_button")
                ) {
                    Icon(Icons.Rounded.FastRewind, contentDescription = "Back 1s", tint = BrushedSilverBright)
                }
                IconButton(
                    onClick = onTogglePlay,
                    enabled = hasAudio,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(CircleShape)
                        .background(if (isPlaying) LedGreenSafe else CyanStudio)
                        .testTag("daw_play_button")
                ) {
                    Icon(
                        imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = if (isPlaying) "Pause" else "Play",
                        tint = StudioVoid
                    )
                }
                IconButton(
                    onClick = onStepForward,
                    enabled = hasAudio,
                    modifier = Modifier.testTag("daw_forward_button")
                ) {
                    Icon(Icons.Rounded.FastForward, contentDescription = "Forward 1s", tint = BrushedSilverBright)
                }
                IconButton(
                    onClick = onToggleCycle,
                    enabled = hasAudio,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (cycleEnabled) LedAmberWarn.copy(alpha = 0.25f) else Color.Transparent)
                        .testTag("daw_cycle_button")
                ) {
                    Icon(
                        Icons.Rounded.Repeat,
                        contentDescription = "Cycle Loop Range",
                        tint = if (cycleEnabled) LedAmberWarn else BrushedSilverDim
                    )
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                IconButton(
                    onClick = onUndo,
                    enabled = undoCount > 0,
                    modifier = Modifier.testTag("editor_undo_button")
                ) {
                    Icon(Icons.AutoMirrored.Rounded.Undo, contentDescription = "Undo", tint = if (undoCount > 0) BrushedSilverBright else BrushedSilverDim)
                }
                IconButton(
                    onClick = onRedo,
                    enabled = redoCount > 0,
                    modifier = Modifier.testTag("editor_redo_button")
                ) {
                    Icon(Icons.AutoMirrored.Rounded.Redo, contentDescription = "Redo", tint = if (redoCount > 0) BrushedSilverBright else BrushedSilverDim)
                }
                Button(
                    onClick = onSave,
                    enabled = hasAudio,
                    colors = ButtonDefaults.buttonColors(containerColor = CyanStudio, contentColor = StudioVoid),
                    shape = RoundedCornerShape(8.dp),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                    modifier = Modifier.testTag("editor_save_button")
                ) {
                    Icon(Icons.Rounded.Save, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("SAVE", fontFamily = MonoFontFamily, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
        if (kotlin.math.abs(playbackRate - 1.0f) > 0.02f) {
            Text(
                text = "PREVIEW SPEED: ${"%.2f".format(playbackRate)}x   •   DUR: ${formatMsPrecise(durationMs)}",
                fontFamily = MonoFontFamily,
                fontSize = 9.5.sp,
                color = LedAmberWarn,
                modifier = Modifier.padding(start = 4.dp)
            )
        }
    }
}

@Composable
private fun LcdMetric(label: String, value: String, valueColor: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = label,
            fontFamily = MonoFontFamily,
            fontSize = 7.5.sp,
            color = BrushedSilverDim,
            letterSpacing = 0.6.sp
        )
        Text(
            text = value,
            fontFamily = MonoFontFamily,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.Bold,
            color = valueColor,
            maxLines = 1
        )
    }
}

/**
 * Logic Pro Tool Palette + Zoom + Snap Zero-Crossing + Ruler Switch strip.
 */
@Composable
fun DawToolAndZoomStrip(
    activeTool: EditorTool,
    rulerMode: EditorRulerMode,
    zoom: Float,
    snapZeroCross: Boolean,
    automationVisible: Boolean,
    onSelectTool: (EditorTool) -> Unit,
    onToggleRuler: () -> Unit,
    onToggleSnap: () -> Unit,
    onToggleAutomation: () -> Unit,
    onZoomChange: (Float) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        // Tool Palette Row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            DawToolButton(Icons.Rounded.NearMe, "Select", activeTool == EditorTool.POINTER, CyanStudio, "daw_tool_select") {
                onSelectTool(EditorTool.POINTER)
            }
            DawToolButton(Icons.Rounded.ContentCut, "Split", activeTool == EditorTool.SCISSORS, CyanStudio, "daw_tool_split") {
                onSelectTool(EditorTool.SCISSORS)
            }
            DawToolButton(Icons.Rounded.LinearScale, "Range", activeTool == EditorTool.RANGE, LedAmberWarn, "daw_tool_range") {
                onSelectTool(EditorTool.RANGE)
            }
            DawToolButton(Icons.Rounded.TrendingUp, "Fade", activeTool == EditorTool.FADE, Color(0xFFBF5AF2), "daw_tool_fade") {
                onSelectTool(EditorTool.FADE)
            }
            DawToolButton(Icons.Rounded.AutoGraph, "Auto", activeTool == EditorTool.AUTOMATION || automationVisible, LedAmberWarn, "daw_tool_auto") {
                if (activeTool == EditorTool.AUTOMATION) onToggleAutomation() else onSelectTool(EditorTool.AUTOMATION)
            }
        }

        // Zoom + Ruler + Snap Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .background(StudioRackWell)
                .border(1.dp, MetallicBorderSoft, RoundedCornerShape(8.dp))
                .padding(horizontal = 6.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = { onZoomChange((zoom / 1.5f).coerceAtLeast(1f)) },
                    modifier = Modifier.testTag("daw_zoom_out")
                ) {
                    Icon(Icons.Rounded.ZoomOut, contentDescription = "Zoom Out", tint = BrushedSilverBright, modifier = Modifier.size(18.dp))
                }
                Text(
                    text = "${"%.1f".format(zoom)}x",
                    fontFamily = MonoFontFamily,
                    fontSize = 10.5.sp,
                    color = CyanStudioSoft
                )
                IconButton(
                    onClick = { onZoomChange((zoom * 1.5f).coerceAtMost(24f)) },
                    modifier = Modifier.testTag("daw_zoom_in")
                ) {
                    Icon(Icons.Rounded.ZoomIn, contentDescription = "Zoom In", tint = BrushedSilverBright, modifier = Modifier.size(18.dp))
                }
                IconButton(
                    onClick = { onZoomChange(1f) },
                    modifier = Modifier.testTag("daw_zoom_fit")
                ) {
                    Icon(Icons.Rounded.FitScreen, contentDescription = "Zoom Fit", tint = BrushedSilverDim, modifier = Modifier.size(18.dp))
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                MiniToggleChip(
                    label = rulerMode.label,
                    active = true,
                    accent = CyanStudio,
                    onClick = onToggleRuler,
                    tag = "daw_ruler_toggle"
                )
                MiniToggleChip(
                    label = "SNAP",
                    active = snapZeroCross,
                    accent = LedGreenSafe,
                    onClick = onToggleSnap,
                    tag = "daw_snap_toggle"
                )
            }
        }
    }
}

@Composable
private fun DawToolButton(
    icon: ImageVector,
    label: String,
    active: Boolean,
    accent: Color,
    tag: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(8.dp))
            .background(if (active) accent.copy(alpha = 0.22f) else StudioPanelDark)
            .border(1.dp, if (active) accent else MetallicBorderSoft, RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 7.dp)
            .testTag(tag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Icon(icon, contentDescription = label, tint = if (active) accent else BrushedSilverDim, modifier = Modifier.size(16.dp))
        Text(
            text = label.uppercase(),
            fontFamily = MonoFontFamily,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            color = if (active) accent else BrushedSilverDim,
            maxLines = 1
        )
    }
}

@Composable
private fun MiniToggleChip(
    label: String,
    active: Boolean,
    accent: Color,
    onClick: () -> Unit,
    tag: String
) {
    Box(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(6.dp))
            .background(if (active) accent.copy(alpha = 0.20f) else StudioPanelDark)
            .border(1.dp, if (active) accent.copy(alpha = 0.7f) else MetallicBorderSoft, RoundedCornerShape(6.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 4.dp)
            .testTag(tag),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            fontFamily = MonoFontFamily,
            fontSize = 9.5.sp,
            fontWeight = FontWeight.Bold,
            color = if (active) accent else BrushedSilverDim
        )
    }
}

@Composable
fun AddMarkerDialog(
    onDismiss: () -> Unit,
    onAdd: (label: String, colorIndex: Int) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var colorIdx by remember { mutableIntStateOf(0) }
    val presets = listOf("Intro", "Verse", "Chorus", "Hook", "Drop", "Fix")

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = StudioPanelDark,
        title = { Text("Add Marker at Playhead", color = BrushedSilverBright) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    presets.forEachIndexed { idx, p ->
                        MiniToggleChip(p, name == p, regionColor(idx), { name = p; colorIdx = idx }, "marker_preset_$p")
                    }
                }
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Marker Label") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onAdd(name.ifBlank { "Marker" }, colorIdx) },
                colors = ButtonDefaults.buttonColors(containerColor = CyanStudio, contentColor = StudioVoid)
            ) { Text("ADD") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("CANCEL", color = BrushedSilverDim) }
        }
    )
}

@Composable
fun RenameRegionDialog(
    initialName: String,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit
) {
    var name by remember { mutableStateOf(initialName) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = StudioPanelDark,
        title = { Text("Rename Clip Region", color = BrushedSilverBright) },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("Clip Name") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            Button(
                onClick = { if (name.isNotBlank()) onSave(name) },
                enabled = name.isNotBlank(),
                colors = ButtonDefaults.buttonColors(containerColor = CyanStudio, contentColor = StudioVoid)
            ) { Text("RENAME") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("CANCEL", color = BrushedSilverDim) }
        }
    )
}

fun formatMsPrecise(ms: Long): String {
    val safe = ms.coerceAtLeast(0L)
    val min = safe / 60000L
    val sec = (safe % 60000L) / 1000L
    val tenth = (safe % 1000L) / 100L
    return "%02d:%02d.%d".format(min, sec, tenth)
}

private fun formatBarBeat(ms: Long, bpm: Float): String {
    val sec = ms.coerceAtLeast(0L) / 1000f
    val totalBeats = sec * (bpm.coerceIn(50f, 220f) / 60f)
    val bar = (totalBeats / 4f).toInt() + 1
    val beat = (totalBeats.toInt() % 4) + 1
    return "$bar.$beat"
}
