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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.ContentCut
import androidx.compose.material.icons.outlined.ContentPaste
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.AutoGraph
import androidx.compose.material.icons.rounded.Crop
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.TrendingDown
import androidx.compose.material.icons.rounded.TrendingUp
import androidx.compose.material.icons.rounded.VolumeOff
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.audio.AudioStats
import com.example.audio.AutomationPoint
import com.example.audio.EditorClipboard
import com.example.audio.EditorMarker
import com.example.audio.EditorRegion
import com.example.ui.theme.BrushedSilverBright
import com.example.ui.theme.BrushedSilverDim
import com.example.ui.theme.CyanStudio
import com.example.ui.theme.LedAmberWarn
import com.example.ui.theme.LedGreenSafe
import com.example.ui.theme.LedRecordRed
import com.example.ui.theme.MetallicBorder
import com.example.ui.theme.MetallicBorderSoft
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.StudioPanelDark
import com.example.ui.theme.StudioRackWell
import com.example.ui.theme.StudioVoid

private enum class InspectorTab(val label: String) {
    CLIP("CLIP"),
    FX("FX & PITCH"),
    MARKERS("MARKERS"),
    AUTO("AUTO")
}

@Composable
fun DawInspectorCard(
    hasAudio: Boolean,
    sampleRate: Int,
    channels: Int,
    selectedRegion: EditorRegion?,
    clipboard: EditorClipboard?,
    stats: AudioStats?,
    markers: List<EditorMarker>,
    automationPoints: List<AutomationPoint>,
    playbackRate: Float,
    onTrimRange: () -> Unit,
    onCutRangeRipple: () -> Unit,
    onSilenceRange: () -> Unit,
    onSplitPlayhead: () -> Unit,
    onCopy: () -> Unit,
    onPaste: () -> Unit,
    onDuplicate: () -> Unit,
    onDeleteRegion: (ripple: Boolean) -> Unit,
    onCrossfade: () -> Unit,
    onAutoTrimSilence: () -> Unit,
    onStripSilence: () -> Unit,
    onFadeIn: (Float) -> Unit,
    onFadeOut: (Float) -> Unit,
    onApplyGain: (Float) -> Unit,
    onNormalize: () -> Unit,
    onReverse: () -> Unit,
    onPitchShift: (Float) -> Unit,
    onTimeStretch: (Float) -> Unit,
    onSetPlaybackRate: (Float) -> Unit,
    onCycleRegionColor: () -> Unit,
    onRequestRenameRegion: () -> Unit,
    onToggleRegionMute: () -> Unit,
    onRequestAddMarker: () -> Unit,
    onJumpMarker: (EditorMarker) -> Unit,
    onDeleteMarker: (Int) -> Unit,
    onAutomationPreset: (String) -> Unit,
    onClearAutomation: () -> Unit,
    onBakeAutomation: () -> Unit
) {
    var activeTab by remember { mutableStateOf(InspectorTab.CLIP) }
    var gainDb by remember { mutableFloatStateOf(3f) }
    var fadeMs by remember { mutableFloatStateOf(350f) }
    var pitchSemitones by remember { mutableFloatStateOf(0f) }
    var stretchRate by remember { mutableFloatStateOf(1.0f) }

    MetallicCard(modifier = Modifier.fillMaxWidth(), cornerRadius = 12.dp) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Inspector Tab Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(StudioRackWell)
                    .padding(3.dp),
                horizontalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                InspectorTab.entries.forEach { tab ->
                    val sel = activeTab == tab
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(6.dp))
                            .background(if (sel) CyanStudio.copy(alpha = 0.24f) else Color.Transparent)
                            .border(
                                width = if (sel) 1.dp else 0.dp,
                                color = if (sel) CyanStudio.copy(alpha = 0.7f) else Color.Transparent,
                                shape = RoundedCornerShape(6.dp)
                            )
                            .clickable { activeTab = tab }
                            .padding(vertical = 7.dp)
                            .testTag("daw_inspector_${tab.name.lowercase()}"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = tab.label,
                            fontFamily = MonoFontFamily,
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (sel) CyanStudio else BrushedSilverDim,
                            maxLines = 1
                        )
                    }
                }
            }

            when (activeTab) {
                InspectorTab.CLIP -> {
                    // Selected region metadata row
                    if (selectedRegion != null) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(StudioRackWell)
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .size(20.dp)
                                        .clip(CircleShape)
                                        .background(regionColor(selectedRegion.colorIndex))
                                        .border(1.dp, Color.White.copy(alpha = 0.7f), CircleShape)
                                        .clickable(onClick = onCycleRegionColor)
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = selectedRegion.label,
                                    fontFamily = MonoFontFamily,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = BrushedSilverBright,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Row {
                                IconButton(onClick = onRequestRenameRegion) {
                                    Icon(Icons.Outlined.Edit, contentDescription = "Rename Clip", tint = BrushedSilverDim, modifier = Modifier.size(18.dp))
                                }
                                IconButton(onClick = onToggleRegionMute) {
                                    Icon(
                                        imageVector = if (selectedRegion.muted) Icons.Rounded.VolumeOff else Icons.Rounded.VolumeUp,
                                        contentDescription = "Mute Region",
                                        tint = if (selectedRegion.muted) LedRecordRed else LedGreenSafe,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }

                    // Action grid rows
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        InspectorActionBtn(Icons.Outlined.ContentCut, "SPLIT", hasAudio, CyanStudio, Modifier.weight(1f), "editor_split_button", onSplitPlayhead)
                        InspectorActionBtn(Icons.Rounded.Crop, "TRIM", hasAudio, CyanStudio, Modifier.weight(1f), "editor_trim_button", onTrimRange)
                        InspectorActionBtn(Icons.Outlined.DeleteOutline, "CUT GAP", hasAudio, LedAmberWarn, Modifier.weight(1f), "editor_cut_gap_button", onCutRangeRipple)
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        InspectorActionBtn(Icons.Outlined.ContentCopy, "COPY", hasAudio, BrushedSilverBright, Modifier.weight(1f), "editor_copy_button", onCopy)
                        InspectorActionBtn(Icons.Outlined.ContentPaste, if (clipboard != null) "PASTE" else "PASTE", hasAudio && clipboard != null, LedGreenSafe, Modifier.weight(1f), "editor_paste_button", onPaste)
                        InspectorActionBtn(Icons.Rounded.Layers, "DUP", hasAudio, BrushedSilverBright, Modifier.weight(1f), "editor_dup_button", onDuplicate)
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        InspectorActionBtn(Icons.Rounded.VolumeOff, "SILENCE", hasAudio, BrushedSilverDim, Modifier.weight(1f), "editor_silence_button", onSilenceRange)
                        InspectorActionBtn(Icons.Rounded.SwapHoriz, "XFADE", hasAudio, Color(0xFFBF5AF2), Modifier.weight(1f), "editor_xfade_button", onCrossfade)
                        InspectorActionBtn(Icons.Rounded.Delete, "DEL", hasAudio, LedRecordRed, Modifier.weight(1f), "editor_del_button") { onDeleteRegion(true) }
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        InspectorActionBtn(Icons.Rounded.AutoFixHigh, "AUTO TRIM", hasAudio, CyanStudio, Modifier.weight(1f), "editor_auto_trim_button", onAutoTrimSilence)
                        InspectorActionBtn(Icons.Rounded.GraphicEq, "STRIP SIL", hasAudio, LedAmberWarn, Modifier.weight(1f), "editor_strip_silence_button", onStripSilence)
                    }

                    // Fade controls
                    StudioFader(
                        label = "Fade Length",
                        value = fadeMs,
                        valueRange = 20f..2000f,
                        valueText = "${fadeMs.toInt()} ms",
                        onValueChange = { fadeMs = it },
                        enabled = hasAudio
                    )
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        InspectorActionBtn(Icons.Rounded.TrendingUp, "FADE IN", hasAudio, Color(0xFFBF5AF2), Modifier.weight(1f), "editor_fadein_button") { onFadeIn(fadeMs) }
                        InspectorActionBtn(Icons.Rounded.TrendingDown, "FADE OUT", hasAudio, Color(0xFFBF5AF2), Modifier.weight(1f), "editor_fadeout_button") { onFadeOut(fadeMs) }
                        InspectorActionBtn(Icons.Rounded.GraphicEq, "NORM -1dB", hasAudio, LedGreenSafe, Modifier.weight(1f), "editor_norm_button", onNormalize)
                    }

                    // Region gain fader
                    StudioFader(
                        label = "Clip Gain",
                        value = gainDb,
                        valueRange = -18f..12f,
                        valueText = "${if (gainDb >= 0f) "+" else ""}${"%.1f".format(gainDb)} dB",
                        onValueChange = { gainDb = it },
                        enabled = hasAudio
                    )
                    OutlinedButton(
                        onClick = { onApplyGain(gainDb) },
                        enabled = hasAudio,
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("editor_apply_gain_button")
                    ) {
                        Text("APPLY CLIP GAIN", fontFamily = MonoFontFamily, fontSize = 11.sp, color = CyanStudio)
                    }
                }

                InspectorTab.FX -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        RotaryKnob(
                            label = "Pitch Shift",
                            value = pitchSemitones,
                            valueRange = -12f..12f,
                            valueText = "${if (pitchSemitones > 0f) "+" else ""}${"%.1f".format(pitchSemitones)} st",
                            defaultValue = 0f,
                            accentColor = Color(0xFFFF375F),
                            size = 66.dp,
                            bipolar = true,
                            enabled = hasAudio,
                            onValueChange = { pitchSemitones = it }
                        )
                        RotaryKnob(
                            label = "Time Stretch",
                            value = stretchRate,
                            valueRange = 0.5f..2.0f,
                            valueText = "${"%.2f".format(stretchRate)}x",
                            defaultValue = 1.0f,
                            accentColor = LedAmberWarn,
                            size = 66.dp,
                            enabled = hasAudio,
                            onValueChange = { stretchRate = it }
                        )
                        RotaryKnob(
                            label = "Play Speed",
                            value = playbackRate,
                            valueRange = 0.5f..2.0f,
                            valueText = "${"%.2f".format(playbackRate)}x",
                            defaultValue = 1.0f,
                            accentColor = CyanStudio,
                            size = 66.dp,
                            enabled = hasAudio,
                            onValueChange = onSetPlaybackRate
                        )
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Button(
                            onClick = { onPitchShift(pitchSemitones) },
                            enabled = hasAudio && kotlin.math.abs(pitchSemitones) > 0.05f,
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFFF375F), contentColor = Color.White),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.weight(1f).testTag("editor_pitch_apply")
                        ) { Text("APPLY PITCH", fontFamily = MonoFontFamily, fontSize = 10.sp) }
                        Button(
                            onClick = { onTimeStretch(stretchRate) },
                            enabled = hasAudio && kotlin.math.abs(stretchRate - 1f) > 0.03f,
                            colors = ButtonDefaults.buttonColors(containerColor = LedAmberWarn, contentColor = StudioVoid),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.weight(1f).testTag("editor_stretch_apply")
                        ) { Text("STRETCH", fontFamily = MonoFontFamily, fontSize = 10.sp) }
                    }
                    OutlinedButton(
                        onClick = onReverse,
                        enabled = hasAudio,
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.fillMaxWidth().testTag("editor_reverse_button")
                    ) {
                        Icon(Icons.Rounded.SwapHoriz, contentDescription = null, modifier = Modifier.size(16.dp), tint = BrushedSilverBright)
                        Spacer(Modifier.width(6.dp))
                        Text("REVERSE SELECTED CLIP", fontFamily = MonoFontFamily, fontSize = 11.sp, color = BrushedSilverBright)
                    }

                    // Audio Inspector Stats Well
                    if (stats != null) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(StudioRackWell)
                                .border(1.dp, MetallicBorderSoft, RoundedCornerShape(8.dp))
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            StatCell("PEAK", "${"%.1f".format(stats.peakDb)} dB")
                            StatCell("RMS", "${"%.1f".format(stats.rmsDb)} dB")
                            StatCell("FLOOR", "${"%.0f".format(stats.estimatedNoiseFloorDb)} dB")
                            StatCell("SNR", "${"%.0f".format(stats.snrDb)} dB")
                            StatCell("CH", if (channels >= 2) "ST" else "MO")
                        }
                    }
                }

                InspectorTab.MARKERS -> {
                    Button(
                        onClick = onRequestAddMarker,
                        enabled = hasAudio,
                        colors = ButtonDefaults.buttonColors(containerColor = CyanStudio, contentColor = StudioVoid),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.fillMaxWidth().testTag("editor_add_marker_button")
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("ADD MARKER AT PLAYHEAD", fontFamily = MonoFontFamily, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }

                    if (markers.isEmpty()) {
                        Text(
                            text = "No markers yet. Pin Intro, Verse, Chorus, or retouch spots along the timeline.",
                            style = MaterialTheme.typography.bodySmall,
                            color = BrushedSilverDim
                        )
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            markers.forEach { m ->
                                val ms = if (sampleRate > 0) (m.frame * 1000L) / sampleRate else 0L
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(StudioRackWell)
                                        .clickable { onJumpMarker(m) }
                                        .padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Box(
                                            Modifier
                                                .size(10.dp)
                                                .clip(CircleShape)
                                                .background(regionColor(m.colorIndex))
                                        )
                                        Spacer(Modifier.width(8.dp))
                                        Text(m.label, fontFamily = MonoFontFamily, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = BrushedSilverBright)
                                        Spacer(Modifier.width(8.dp))
                                        Text(formatMsPrecise(ms), fontFamily = MonoFontFamily, fontSize = 10.sp, color = CyanStudio)
                                    }
                                    IconButton(onClick = { onDeleteMarker(m.id) }) {
                                        Icon(Icons.Outlined.DeleteOutline, contentDescription = "Delete Marker", tint = BrushedSilverDim, modifier = Modifier.size(16.dp))
                                    }
                                }
                            }
                        }
                    }
                }

                InspectorTab.AUTO -> {
                    Text(
                        text = "Select the AUTO tool above and tap directly on the waveform to place volume nodes (-24 dB to +6 dB).",
                        style = MaterialTheme.typography.bodySmall,
                        color = BrushedSilverDim
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        InspectorActionBtn(Icons.Rounded.AutoGraph, "FLAT", hasAudio, BrushedSilverBright, Modifier.width(82.dp), "auto_flat") { onAutomationPreset("flat") }
                        InspectorActionBtn(Icons.Rounded.TrendingUp, "FADE UP", hasAudio, LedAmberWarn, Modifier.width(96.dp), "auto_fadeup") { onAutomationPreset("fade_up") }
                        InspectorActionBtn(Icons.Rounded.TrendingDown, "DUCK DIP", hasAudio, LedAmberWarn, Modifier.width(98.dp), "auto_duck") { onAutomationPreset("duck_dip") }
                        InspectorActionBtn(Icons.Rounded.GraphicEq, "SWELL", hasAudio, CyanStudio, Modifier.width(86.dp), "auto_swell") { onAutomationPreset("swell") }
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = onClearAutomation,
                            enabled = automationPoints.isNotEmpty(),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.weight(1f).testTag("auto_clear")
                        ) { Text("CLEAR (${automationPoints.size})", fontFamily = MonoFontFamily, fontSize = 10.sp, color = BrushedSilverDim) }
                        Button(
                            onClick = onBakeAutomation,
                            enabled = hasAudio && automationPoints.isNotEmpty(),
                            colors = ButtonDefaults.buttonColors(containerColor = LedAmberWarn, contentColor = StudioVoid),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.weight(1.4f).testTag("auto_bake")
                        ) { Text("RENDER AUTOMATION", fontFamily = MonoFontFamily, fontSize = 10.sp, fontWeight = FontWeight.Bold) }
                    }
                }
            }
        }
    }
}

@Composable
private fun InspectorActionBtn(
    icon: ImageVector,
    label: String,
    enabled: Boolean,
    accent: Color,
    modifier: Modifier = Modifier,
    tag: String,
    onClick: () -> Unit
) {
    Row(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(7.dp))
            .background(if (enabled) StudioPanelDark else StudioRackWell)
            .border(1.dp, if (enabled) accent.copy(alpha = 0.48f) else MetallicBorderSoft, RoundedCornerShape(7.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 8.dp)
            .testTag(tag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = if (enabled) accent else BrushedSilverDim.copy(alpha = 0.45f),
            modifier = Modifier.size(14.dp)
        )
        Spacer(Modifier.width(4.dp))
        Text(
            text = label,
            fontFamily = MonoFontFamily,
            fontSize = 9.5.sp,
            fontWeight = FontWeight.Bold,
            color = if (enabled) BrushedSilverBright else BrushedSilverDim.copy(alpha = 0.45f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun StatCell(label: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, fontFamily = MonoFontFamily, fontSize = 8.sp, color = BrushedSilverDim)
        Text(value, fontFamily = MonoFontFamily, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = BrushedSilverBright)
    }
}
