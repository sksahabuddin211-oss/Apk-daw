package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.SaveAlt
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.audio.BitDepth
import com.example.audio.ChannelMode
import com.example.audio.ExportFormat
import com.example.audio.ExportResult
import com.example.audio.ExportSettings
import com.example.audio.SampleRateOption
import com.example.data.RecordingEntity
import com.example.data.StudioSettings
import com.example.ui.components.RecessedWell
import com.example.ui.components.StudioBadge
import com.example.ui.theme.BrushedSilverBright
import com.example.ui.theme.BrushedSilverDim
import com.example.ui.theme.CyanStudio
import com.example.ui.theme.CyanStudioDim
import com.example.ui.theme.LedGreenSafe
import com.example.ui.theme.StudioPanelDark
import com.example.ui.theme.StudioVoid

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExportBottomSheet(
    entity: RecordingEntity,
    defaults: StudioSettings,
    isExporting: Boolean,
    lastResult: ExportResult?,
    onDismiss: () -> Unit,
    onExport: (ExportSettings, Boolean) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var format by remember { mutableStateOf(defaults.exportFormat) }
    var sampleRate by remember { mutableStateOf(defaults.sampleRate) }
    var bitDepth by remember { mutableStateOf(defaults.bitDepth) }
    var channels by remember { mutableStateOf(defaults.channels) }
    var mp3Bitrate by remember { mutableStateOf(defaults.mp3BitrateKbps) }
    var normalize by remember { mutableStateOf(defaults.autoNormalizeOnExport) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = StudioPanelDark,
        contentColor = BrushedSilverBright
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "EXPORT MASTER",
                        style = MaterialTheme.typography.headlineSmall,
                        color = BrushedSilverBright
                    )
                    Text(
                        text = entity.title,
                        style = MaterialTheme.typography.bodySmall,
                        color = BrushedSilverDim
                    )
                }
                StudioBadge(
                    text = if (entity.processedPath != null) "PROCESSED" else "ORIGINAL",
                    accent = if (entity.processedPath != null) CyanStudio else BrushedSilverDim
                )
            }

            // Format
            Text("FORMAT", style = MaterialTheme.typography.labelSmall, color = BrushedSilverDim)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ExportFormat.entries.forEach { option ->
                    FilterChip(
                        selected = format == option,
                        onClick = { format = option },
                        label = { Text(option.label) },
                        colors = studioChipColors()
                    )
                }
            }

            // Sample rate
            Text("SAMPLE RATE", style = MaterialTheme.typography.labelSmall, color = BrushedSilverDim)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SampleRateOption.entries.forEach { sr ->
                    FilterChip(
                        selected = sampleRate == sr.hz,
                        onClick = { sampleRate = sr.hz },
                        label = { Text(sr.label) },
                        colors = studioChipColors()
                    )
                }
            }

            if (format == ExportFormat.WAV) {
                Text("BIT DEPTH", style = MaterialTheme.typography.labelSmall, color = BrushedSilverDim)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    BitDepth.entries.forEach { bd ->
                        FilterChip(
                            selected = bitDepth == bd,
                            onClick = { bitDepth = bd },
                            label = { Text(bd.label) },
                            colors = studioChipColors()
                        )
                    }
                }
            } else {
                Text("MP3 BITRATE (LAME)", style = MaterialTheme.typography.labelSmall, color = BrushedSilverDim)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(128, 192, 256, 320).forEach { br ->
                        FilterChip(
                            selected = mp3Bitrate == br,
                            onClick = { mp3Bitrate = br },
                            label = { Text("${br}k") },
                            colors = studioChipColors()
                        )
                    }
                }
            }

            Text("CHANNELS", style = MaterialTheme.typography.labelSmall, color = BrushedSilverDim)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ChannelMode.entries.forEach { ch ->
                    FilterChip(
                        selected = channels == ch,
                        onClick = { channels = ch },
                        label = { Text(ch.label) },
                        colors = studioChipColors()
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("Normalize to -1.0 dBFS", style = MaterialTheme.typography.bodyMedium)
                    Text(
                        "Consistent commercial loudness on export",
                        style = MaterialTheme.typography.bodySmall,
                        color = BrushedSilverDim
                    )
                }
                Switch(
                    checked = normalize,
                    onCheckedChange = { normalize = it },
                    colors = SwitchDefaults.colors(checkedThumbColor = StudioVoid, checkedTrackColor = CyanStudio)
                )
            }

            if (lastResult != null) {
                RecessedWell(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CheckCircle,
                            contentDescription = "Exported",
                            tint = LedGreenSafe,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Saved ${lastResult.sizeBytes / 1024} KB",
                                style = MaterialTheme.typography.bodyMedium,
                                color = BrushedSilverBright,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = lastResult.savedLocationLabel,
                                style = MaterialTheme.typography.bodySmall,
                                color = BrushedSilverDim
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(4.dp))

            val settingsObj = ExportSettings(
                format = format,
                sampleRate = sampleRate,
                bitDepth = bitDepth,
                channels = channels,
                mp3BitrateKbps = mp3Bitrate,
                normalize = normalize
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = { onExport(settingsObj, false) },
                    enabled = !isExporting,
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp)
                        .testTag("export_save_button"),
                    colors = ButtonDefaults.buttonColors(containerColor = CyanStudio, contentColor = StudioVoid)
                ) {
                    if (isExporting) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), color = StudioVoid, strokeWidth = 2.dp)
                    } else {
                        Icon(Icons.Rounded.SaveAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("SAVE")
                    }
                }
                OutlinedButton(
                    onClick = { onExport(settingsObj, true) },
                    enabled = !isExporting,
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp)
                        .testTag("export_share_button")
                ) {
                    Icon(Icons.Outlined.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("SHARE")
                }
            }
        }
    }
}

@Composable
private fun studioChipColors() = FilterChipDefaults.filterChipColors(
    selectedContainerColor = CyanStudioDim,
    selectedLabelColor = CyanStudio,
    labelColor = BrushedSilverDim
)
