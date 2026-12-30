package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.audio.BitDepth
import com.example.audio.ChannelMode
import com.example.audio.ExportFormat
import com.example.audio.SampleRateOption
import com.example.ui.StudioViewModel
import com.example.ui.components.AnalogVuMeter
import com.example.ui.components.MetallicCard
import com.example.ui.components.StudioSectionHeader
import com.example.ui.theme.BrushedSilverBright
import com.example.ui.theme.BrushedSilverDim
import com.example.ui.theme.CyanStudio
import com.example.ui.theme.CyanStudioDim
import com.example.ui.theme.StudioVoid

@Composable
fun SettingsScreen(
    viewModel: StudioViewModel
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val storageBytes by viewModel.storageUsageBytes.collectAsStateWithLifecycle()
    val telemetry by viewModel.recorder.telemetry.collectAsStateWithLifecycle()

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            StudioSectionHeader(
                title = "Studio Settings",
                subtitle = "Audio engine, export defaults & analog meter"
            )
        }

        // Capture Defaults
        item {
            MetallicCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("RECORDING DEFAULTS", style = MaterialTheme.typography.labelMedium, color = BrushedSilverDim)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SampleRateOption.entries.forEach { sr ->
                            FilterChip(
                                selected = settings.sampleRate == sr.hz,
                                onClick = { viewModel.updateSettings { it.copy(sampleRate = sr.hz) } },
                                label = { Text(sr.label) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = CyanStudioDim,
                                    selectedLabelColor = CyanStudio
                                )
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        BitDepth.entries.forEach { bd ->
                            FilterChip(
                                selected = settings.bitDepth == bd,
                                onClick = { viewModel.updateSettings { it.copy(bitDepth = bd) } },
                                label = { Text(bd.label) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = CyanStudioDim,
                                    selectedLabelColor = CyanStudio
                                )
                            )
                        }
                        ChannelMode.entries.forEach { ch ->
                            FilterChip(
                                selected = settings.channels == ch,
                                onClick = { viewModel.updateSettings { it.copy(channels = ch) } },
                                label = { Text(ch.label) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = CyanStudioDim,
                                    selectedLabelColor = CyanStudio
                                )
                            )
                        }
                    }
                }
            }
        }

        // Export Defaults
        item {
            MetallicCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("EXPORT DEFAULTS", style = MaterialTheme.typography.labelMedium, color = BrushedSilverDim)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ExportFormat.entries.forEach { fmt ->
                            FilterChip(
                                selected = settings.exportFormat == fmt,
                                onClick = { viewModel.updateSettings { it.copy(exportFormat = fmt) } },
                                label = { Text(fmt.label) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = CyanStudioDim,
                                    selectedLabelColor = CyanStudio
                                )
                            )
                        }
                    }
                    Text("MP3 Bitrate (Jump3r LAME)", style = MaterialTheme.typography.bodySmall, color = BrushedSilverDim)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(128, 192, 256, 320).forEach { br ->
                            FilterChip(
                                selected = settings.mp3BitrateKbps == br,
                                onClick = { viewModel.updateSettings { it.copy(mp3BitrateKbps = br) } },
                                label = { Text("${br}k") },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = CyanStudioDim,
                                    selectedLabelColor = CyanStudio
                                )
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Auto-Normalize Exports", style = MaterialTheme.typography.bodyMedium, color = BrushedSilverBright)
                            Text("Targets -1.0 dBFS peak headroom", style = MaterialTheme.typography.bodySmall, color = BrushedSilverDim)
                        }
                        Switch(
                            checked = settings.autoNormalizeOnExport,
                            onCheckedChange = { on -> viewModel.updateSettings { it.copy(autoNormalizeOnExport = on) } },
                            colors = SwitchDefaults.colors(checkedThumbColor = StudioVoid, checkedTrackColor = CyanStudio)
                        )
                    }
                }
            }
        }

        // VU Meter Style Toggle
        item {
            MetallicCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Cyan Backlit VU Dial", style = MaterialTheme.typography.bodyMedium, color = BrushedSilverBright)
                            Text(
                                if (settings.vuBacklightCyan) "Stealth Cyan LED illumination" else "Classic warm vintage ivory scale",
                                style = MaterialTheme.typography.bodySmall,
                                color = BrushedSilverDim
                            )
                        }
                        Switch(
                            checked = settings.vuBacklightCyan,
                            onCheckedChange = { on -> viewModel.updateSettings { it.copy(vuBacklightCyan = on) } },
                            colors = SwitchDefaults.colors(checkedThumbColor = StudioVoid, checkedTrackColor = CyanStudio)
                        )
                    }
                    AnalogVuMeter(telemetry = telemetry, cyanBacklight = settings.vuBacklightCyan)
                }
            }
        }

        // Storage & Offline Info
        item {
            MetallicCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("STORAGE & ARCHITECTURE", style = MaterialTheme.typography.labelMedium, color = BrushedSilverDim)
                    Text(
                        text = "Local Studio Vault: ${"%.2f".format(storageBytes / (1024f * 1024f))} MB used",
                        style = MaterialTheme.typography.bodyMedium,
                        color = BrushedSilverBright
                    )
                    Text(
                        text = "Recording, analog VU metering, all 12 vocal presets, 11 DSP effects, WAV editing, and MP3 encoding run 100% offline. Original takes are always preserved untouched. AI Enhance uses Firebase AI Logic (Gemini) for multimodal acoustic analysis.",
                        style = MaterialTheme.typography.bodySmall,
                        color = BrushedSilverDim
                    )
                }
            }
        }

        item { Spacer(Modifier.height(14.dp)) }
    }
}
