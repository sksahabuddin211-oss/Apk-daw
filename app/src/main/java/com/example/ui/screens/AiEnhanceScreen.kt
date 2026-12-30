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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ai.AiEnhanceMode
import com.example.ui.AiUiState
import com.example.ui.StudioViewModel
import com.example.ui.components.MetallicCard
import com.example.ui.components.RecessedWell
import com.example.ui.components.StudioBadge
import com.example.ui.components.StudioSectionHeader
import com.example.ui.theme.BrushedSilverBright
import com.example.ui.theme.BrushedSilverDim
import com.example.ui.theme.BrushedSilverMid
import com.example.ui.theme.CyanStudio
import com.example.ui.theme.CyanStudioDim
import com.example.ui.theme.LedClipRed
import com.example.ui.theme.LedGreenSafe
import com.example.ui.theme.StudioVoid

@Composable
fun AiEnhanceScreen(
    viewModel: StudioViewModel
) {
    val activeRecording by viewModel.activeRecording.collectAsStateWithLifecycle()
    val selectedMode by viewModel.selectedAiMode.collectAsStateWithLifecycle()
    val aiState by viewModel.aiState.collectAsStateWithLifecycle()
    val origStats by viewModel.originalStats.collectAsStateWithLifecycle()
    val procStats by viewModel.processedStats.collectAsStateWithLifecycle()
    val isProcessing by viewModel.isProcessing.collectAsStateWithLifecycle()
    val compareProcessed by viewModel.compareProcessed.collectAsStateWithLifecycle()
    val isPlaying by viewModel.player.isPlaying.collectAsStateWithLifecycle()

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            StudioSectionHeader(
                title = "AI Enhance Engine",
                subtitle = activeRecording?.title ?: "Select or record a vocal take",
                trailing = { StudioBadge("GEMINI AUDIO") }
            )
        }

        // Info note explaining real multimodal AI model inspection + STFT DSP
        item {
            MetallicCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Outlined.AutoAwesome, contentDescription = null, tint = CyanStudio, modifier = Modifier.size(22.dp))
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = "Sends your vocal audio excerpt directly to Gemini AI for real acoustic diagnosis (noise floor, echo, sibilance), then applies tailored STFT spectral restoration.",
                        style = MaterialTheme.typography.bodySmall,
                        color = BrushedSilverMid
                    )
                }
            }
        }

        // 4 Requested AI Enhancement Modes
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                AiEnhanceMode.entries.forEach { mode ->
                    val isSelected = selectedMode == mode
                    MetallicCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("ai_mode_${mode.name.lowercase()}"),
                        highlightCyan = isSelected,
                        onClick = { viewModel.selectAiMode(mode) }
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = mode.label,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = if (isSelected) CyanStudio else BrushedSilverBright,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = mode.subtitle,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = BrushedSilverDim
                                )
                            }
                            if (isSelected) {
                                Icon(Icons.Rounded.CheckCircle, contentDescription = "Selected", tint = CyanStudio, modifier = Modifier.size(22.dp))
                            }
                        }
                    }
                }
            }
        }

        // Primary AI Enhance Action
        item {
            val isRunning = aiState is AiUiState.Analyzing || isProcessing
            Button(
                onClick = { viewModel.runAiEnhanceAnalysis() },
                enabled = activeRecording != null && !isRunning,
                colors = ButtonDefaults.buttonColors(containerColor = CyanStudio, contentColor = StudioVoid),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .testTag("ai_run_button")
            ) {
                if (isRunning) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp), color = StudioVoid, strokeWidth = 2.dp)
                    Spacer(Modifier.width(10.dp))
                    Text("ANALYZING & RESTORING...")
                } else {
                    Icon(Icons.Outlined.AutoAwesome, contentDescription = null, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("RUN ${selectedMode.label.uppercase()}")
                }
            }
        }

        // Live Analysis State Card
        when (val state = aiState) {
            is AiUiState.Analyzing -> {
                item {
                    MetallicCard(modifier = Modifier.fillMaxWidth(), highlightCyan = true) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(state.statusMessage, style = MaterialTheme.typography.bodyMedium, color = CyanStudio)
                            LinearProgressIndicator(
                                color = CyanStudio,
                                trackColor = StudioVoid,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
            }
            is AiUiState.Error -> {
                item {
                    MetallicCard(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Rounded.ErrorOutline, contentDescription = null, tint = LedClipRed, modifier = Modifier.size(22.dp))
                            Spacer(Modifier.width(10.dp))
                            Text(
                                text = state.message,
                                style = MaterialTheme.typography.bodySmall,
                                color = LedClipRed
                            )
                        }
                    }
                }
            }
            is AiUiState.Ready -> {
                val report = state.report
                item {
                    MetallicCard(modifier = Modifier.fillMaxWidth(), highlightCyan = true) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("AI ACOUSTIC DIAGNOSIS", style = MaterialTheme.typography.titleMedium, color = BrushedSilverBright)
                                StudioBadge(report.modelUsed.uppercase())
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                MetricPill("CLARITY", "${report.clarityScore}/100", modifier = Modifier.weight(1f))
                                MetricPill("NOISE", report.noiseSeverity, modifier = Modifier.weight(1f))
                                MetricPill("SIBILANCE", report.sibilanceLevel, modifier = Modifier.weight(1f))
                                MetricPill("ECHO", report.roomEchoLevel, modifier = Modifier.weight(1f))
                            }

                            Text(
                                text = report.diagnosisSummary,
                                style = MaterialTheme.typography.bodyMedium,
                                color = BrushedSilverBright
                            )

                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                report.recommendedActions.forEach { action ->
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = LedGreenSafe, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(8.dp))
                                        Text(action, style = MaterialTheme.typography.bodySmall, color = BrushedSilverMid)
                                    }
                                }
                            }
                        }
                    }
                }
            }
            AiUiState.Idle -> Unit
        }

        // Before vs After Measured Signal Comparison
        if (origStats != null) {
            item {
                MetallicCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("BEFORE / AFTER COMPARISON", style = MaterialTheme.typography.labelMedium, color = BrushedSilverDim)
                            IconButton(onClick = { viewModel.togglePlayback() }) {
                                Icon(
                                    imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                    contentDescription = "Play A/B",
                                    tint = CyanStudio
                                )
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(
                                selected = !compareProcessed,
                                onClick = { viewModel.setCompareProcessed(false) },
                                label = { Text("ORIGINAL") },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = CyanStudioDim,
                                    selectedLabelColor = CyanStudio
                                )
                            )
                            FilterChip(
                                selected = compareProcessed && procStats != null,
                                enabled = procStats != null,
                                onClick = { viewModel.setCompareProcessed(true) },
                                label = { Text("AI ENHANCED") },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = CyanStudioDim,
                                    selectedLabelColor = CyanStudio
                                )
                            )
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            MetricPill("ORIG NOISE", "${"%.1f".format(origStats!!.estimatedNoiseFloorDb)} dB", modifier = Modifier.weight(1f))
                            MetricPill("ORIG SNR", "${"%.1f".format(origStats!!.snrDb)} dB", modifier = Modifier.weight(1f))
                            if (procStats != null) {
                                MetricPill("PROC NOISE", "${"%.1f".format(procStats!!.estimatedNoiseFloorDb)} dB", modifier = Modifier.weight(1f))
                                MetricPill("PROC SNR", "${"%.1f".format(procStats!!.snrDb)} dB", modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
        }

        item { Spacer(Modifier.height(14.dp)) }
    }
}

@Composable
private fun MetricPill(label: String, value: String, modifier: Modifier = Modifier) {
    RecessedWell(modifier = modifier) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp, horizontal = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = BrushedSilverDim, maxLines = 1)
            Text(value, style = MaterialTheme.typography.labelMedium, color = CyanStudio, fontWeight = FontWeight.SemiBold, maxLines = 1)
        }
    }
}
