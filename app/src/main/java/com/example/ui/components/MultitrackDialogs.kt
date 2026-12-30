package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.FileOpen
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.LayersClear
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.audio.DawTrack
import com.example.ui.theme.BrushedSilverBright
import com.example.ui.theme.BrushedSilverDim
import com.example.ui.theme.CyanStudio
import com.example.ui.theme.CyanStudioSoft
import com.example.ui.theme.LedAmberWarn
import com.example.ui.theme.LedGreenSafe
import com.example.ui.theme.LedRecordRed
import com.example.ui.theme.MetallicBorderSoft
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.StudioPanelDark
import com.example.ui.theme.StudioRackWell
import com.example.ui.theme.StudioVoid
import kotlin.math.roundToInt

/**
 * Full DAW Track Options Dialog (Audio Evolution Mobile style):
 * Rename, 6-color picker, Duplicate, Move Up/Down, Import Audio, FX Rack, Clear Clips, Clear Auto & Delete Track.
 */
@Composable
fun TrackOptionsDialog(
    track: DawTrack,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onDismiss: () -> Unit,
    onRename: (String) -> Unit,
    onSelectColor: (Int) -> Unit,
    onDuplicate: () -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onOpenFx: () -> Unit,
    onImportToTrack: () -> Unit,
    onClearClips: () -> Unit,
    onClearAuto: () -> Unit,
    onDeleteTrack: () -> Unit
) {
    var nameInput by remember(track.id) { mutableStateOf(track.name) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF202329),
        title = {
            Text(
                text = "TRACK OPTIONS • ${track.name.uppercase()}",
                fontFamily = MonoFontFamily,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                color = regionColor(track.colorIndex)
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = nameInput,
                    onValueChange = { nameInput = it.take(20) },
                    label = { Text("Track Name", fontFamily = MonoFontFamily, fontSize = 11.sp) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                // Color Picker Row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Color", fontFamily = MonoFontFamily, fontSize = 10.sp, color = BrushedSilverDim)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        for (cIdx in 0..5) {
                            val c = regionColor(cIdx)
                            Box(
                                modifier = Modifier
                                    .size(24.dp)
                                    .clip(CircleShape)
                                    .background(c)
                                    .border(
                                        width = if (track.colorIndex == cIdx) 2.5.dp else 1.dp,
                                        color = if (track.colorIndex == cIdx) Color.White else Color.Transparent,
                                        shape = CircleShape
                                    )
                                    .clickable { onSelectColor(cIdx) }
                            )
                        }
                    }
                }

                // Action Grid
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        DialogActionBtn(Icons.Rounded.Equalizer, "FX RACK", CyanStudio, Modifier.weight(1f)) { onOpenFx(); onDismiss() }
                        DialogActionBtn(Icons.Outlined.FileOpen, "IMPORT", LedGreenSafe, Modifier.weight(1f)) { onImportToTrack(); onDismiss() }
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        DialogActionBtn(Icons.Rounded.ContentCopy, "DUPLICATE", BrushedSilverBright, Modifier.weight(1f)) { onDuplicate(); onDismiss() }
                        DialogActionBtn(Icons.Rounded.LayersClear, "CLR CLIPS", LedAmberWarn, Modifier.weight(1f)) { onClearClips(); onDismiss() }
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        DialogActionBtn(Icons.Rounded.ArrowUpward, "MOVE UP", if (canMoveUp) BrushedSilverBright else BrushedSilverDim.copy(alpha = 0.35f), Modifier.weight(1f), enabled = canMoveUp) { onMoveUp() }
                        DialogActionBtn(Icons.Rounded.ArrowDownward, "MOVE DN", if (canMoveDown) BrushedSilverBright else BrushedSilverDim.copy(alpha = 0.35f), Modifier.weight(1f), enabled = canMoveDown) { onMoveDown() }
                    }
                    DialogActionBtn(Icons.Rounded.DeleteOutline, "DELETE TRACK", LedRecordRed, Modifier.fillMaxWidth()) {
                        onDeleteTrack()
                        onDismiss()
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                if (nameInput.trim() != track.name) onRename(nameInput)
                onDismiss()
            }) {
                Text("SAVE", fontFamily = MonoFontFamily, fontWeight = FontWeight.Bold, color = CyanStudio)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("CLOSE", fontFamily = MonoFontFamily, color = BrushedSilverDim)
            }
        }
    )
}

@Composable
private fun DialogActionBtn(
    icon: ImageVector,
    label: String,
    accent: Color,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(6.dp))
            .background(if (enabled) accent.copy(alpha = 0.14f) else StudioRackWell)
            .border(0.9.dp, if (enabled) accent.copy(alpha = 0.6f) else MetallicBorderSoft, RoundedCornerShape(6.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        Icon(icon, contentDescription = label, tint = accent, modifier = Modifier.size(14.dp))
        Spacer(Modifier.size(5.dp))
        Text(label, fontFamily = MonoFontFamily, fontSize = 9.sp, fontWeight = FontWeight.Bold, color = accent)
    }
}

/**
 * Editable BPM & Tap Tempo Dialog (50..220 BPM).
 */
@Composable
fun BpmTempoDialog(
    bpm: Float,
    onBpmChange: (Float) -> Unit,
    onTapTempo: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF202329),
        title = {
            Text("PROJECT TEMPO", fontFamily = MonoFontFamily, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = LedAmberWarn)
        },
        text = {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "${bpm.roundToInt()} BPM",
                    fontFamily = MonoFontFamily,
                    fontSize = 26.sp,
                    fontWeight = FontWeight.Bold,
                    color = CyanStudioSoft
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(StudioRackWell)
                            .clickable { onBpmChange(bpm - 1f) },
                        contentAlignment = Alignment.Center
                    ) { Icon(Icons.Rounded.Remove, "BPM -1", tint = BrushedSilverBright) }
                    Slider(
                        value = bpm,
                        onValueChange = onBpmChange,
                        valueRange = 50f..220f,
                        colors = SliderDefaults.colors(thumbColor = LedAmberWarn, activeTrackColor = LedAmberWarn),
                        modifier = Modifier.weight(1f)
                    )
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(StudioRackWell)
                            .clickable { onBpmChange(bpm + 1f) },
                        contentAlignment = Alignment.Center
                    ) { Icon(Icons.Rounded.Add, "BPM +1", tint = BrushedSilverBright) }
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(44.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(CyanStudio.copy(alpha = 0.22f))
                        .border(1.dp, CyanStudio, RoundedCornerShape(8.dp))
                        .clickable(onClick = onTapTempo),
                    contentAlignment = Alignment.Center
                ) {
                    Text("TAP TEMPO", fontFamily = MonoFontFamily, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = CyanStudioSoft)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("DONE", fontFamily = MonoFontFamily, fontWeight = FontWeight.Bold, color = CyanStudio)
            }
        }
    )
}

@Composable
fun RenameClipDialog(
    initialName: String,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var text by remember(initialName) { mutableStateOf(initialName) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF202329),
        title = {
            Text("RENAME CLIP", fontFamily = MonoFontFamily, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = CyanStudioSoft)
        },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it.take(24) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(text); onDismiss() }) {
                Text("SAVE", fontFamily = MonoFontFamily, fontWeight = FontWeight.Bold, color = CyanStudio)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("CANCEL", fontFamily = MonoFontFamily, color = BrushedSilverDim)
            }
        }
    )
}
