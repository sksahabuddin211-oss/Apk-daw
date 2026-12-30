package com.example.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items as lazyRowItems
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.audio.VocalPresets
import com.example.ui.StudioViewModel
import com.example.ui.components.EqResponseCurve
import com.example.ui.components.MetallicCard
import com.example.ui.components.StudioBadge
import com.example.ui.components.StudioSectionHeader
import com.example.ui.theme.BrushedSilverBright
import com.example.ui.theme.BrushedSilverDim
import com.example.ui.theme.BrushedSilverMid
import com.example.ui.theme.CyanStudio
import com.example.ui.theme.CyanStudioDim
import com.example.ui.theme.StudioVoid

@Composable
fun VocalPresetsScreen(
    viewModel: StudioViewModel
) {
    val activeRecording by viewModel.activeRecording.collectAsStateWithLifecycle()
    val selectedPresetId by viewModel.selectedPresetId.collectAsStateWithLifecycle()
    val dspParams by viewModel.dspParams.collectAsStateWithLifecycle()
    val isProcessing by viewModel.isProcessing.collectAsStateWithLifecycle()
    val progress by viewModel.processingProgress.collectAsStateWithLifecycle()
    val compareProcessed by viewModel.compareProcessed.collectAsStateWithLifecycle()
    val hasProcessed by viewModel.processedWav.collectAsStateWithLifecycle()
    val isPlaying by viewModel.player.isPlaying.collectAsStateWithLifecycle()
    val customPresets by viewModel.customPresets.collectAsStateWithLifecycle()

    val selectedPreset = VocalPresets.findById(selectedPresetId) ?: VocalPresets.all.first()

    Column(modifier = Modifier.fillMaxSize()) {
        LazyVerticalGrid(
            columns = GridCells.Fixed(2),
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item(span = { GridItemSpan(2) }) {
                StudioSectionHeader(
                    title = "Vocal Preset Library",
                    subtitle = activeRecording?.title ?: "Record or import audio to process",
                    trailing = { StudioBadge("12 DSP CHAINS") }
                )
            }

            // Selected preset EQ & DSP summary card
            item(span = { GridItemSpan(2) }) {
                MetallicCard(modifier = Modifier.fillMaxWidth(), highlightCyan = true) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = selectedPreset.name,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = BrushedSilverBright,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = selectedPreset.description,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = BrushedSilverMid,
                                    maxLines = 2
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            StudioBadge(selectedPreset.category)
                        }

                        EqResponseCurve(
                            params = dspParams,
                            sampleRate = (activeRecording?.sampleRate ?: 48000).toFloat(),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(68.dp)
                        )

                        if (isProcessing) {
                            LinearProgressIndicator(
                                progress = { progress },
                                color = CyanStudio,
                                trackColor = StudioVoid,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            IconButton(
                                onClick = { viewModel.togglePlayback() },
                                modifier = Modifier.testTag("preset_audition_play")
                            ) {
                                Icon(
                                    imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                    contentDescription = "Audition",
                                    tint = CyanStudio
                                )
                            }
                            FilterChip(
                                selected = !compareProcessed,
                                onClick = { viewModel.setCompareProcessed(false) },
                                label = { Text("ORIG") },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = CyanStudioDim,
                                    selectedLabelColor = CyanStudio
                                )
                            )
                            FilterChip(
                                selected = compareProcessed && hasProcessed != null,
                                enabled = hasProcessed != null,
                                onClick = { viewModel.setCompareProcessed(true) },
                                label = { Text("PROC") },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = CyanStudioDim,
                                    selectedLabelColor = CyanStudio
                                )
                            )
                            Spacer(Modifier.weight(1f))
                            Button(
                                onClick = { viewModel.applyPresetToActive(selectedPreset) },
                                enabled = activeRecording != null && !isProcessing,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = CyanStudio,
                                    contentColor = StudioVoid
                                ),
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                                modifier = Modifier.testTag("apply_preset_button")
                            ) {
                                Text("APPLY")
                            }
                        }
                    }
                }
            }

            // Saved Custom User Presets Row
            if (customPresets.isNotEmpty()) {
                item(span = { GridItemSpan(2) }) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "MY SAVED PRESETS (${customPresets.size})",
                            style = MaterialTheme.typography.labelMedium,
                            color = CyanStudio
                        )
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            lazyRowItems(customPresets, key = { it.id }) { cp ->
                                val isSel = selectedPresetId == cp.id
                                MetallicCard(
                                    cornerRadius = 14.dp,
                                    highlightCyan = isSel,
                                    onClick = { viewModel.loadCustomPreset(cp) }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Bookmark,
                                            contentDescription = null,
                                            tint = if (isSel) CyanStudio else BrushedSilverMid,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Text(
                                            text = cp.name,
                                            style = MaterialTheme.typography.labelLarge,
                                            color = BrushedSilverBright,
                                            maxLines = 1
                                        )
                                        IconButton(onClick = { viewModel.deleteCustomPreset(cp.id) }) {
                                            Icon(
                                                imageVector = Icons.Rounded.DeleteOutline,
                                                contentDescription = "Delete preset ${cp.name}",
                                                tint = BrushedSilverDim,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 12 Individual Photographic Studio Microphone Preset Cards
            items(VocalPresets.all, key = { it.id }) { preset ->
                val isSelected = preset.id == selectedPreset.id
                MetallicCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("preset_card_${preset.id}"),
                    cornerRadius = 16.dp,
                    highlightCyan = isSelected,
                    onClick = { viewModel.selectPreset(preset) }
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(4f / 3f)
                                .clip(RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp))
                        ) {
                            Image(
                                painter = painterResource(id = preset.imageRes),
                                contentDescription = "${preset.name} studio microphone",
                                modifier = Modifier.fillMaxSize(),
                                contentScale = ContentScale.Crop
                            )
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(
                                        Brush.verticalGradient(
                                            listOf(Color.Transparent, StudioVoid.copy(alpha = 0.85f)),
                                            startY = 80f
                                        )
                                    )
                            )
                            if (isSelected) {
                                Icon(
                                    imageVector = Icons.Rounded.CheckCircle,
                                    contentDescription = "Selected",
                                    tint = CyanStudio,
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(8.dp)
                                        .size(22.dp)
                                )
                            }
                            Text(
                                text = preset.category,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isSelected) CyanStudio else BrushedSilverBright,
                                modifier = Modifier
                                    .align(Alignment.BottomStart)
                                    .padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 10.dp)
                        ) {
                            Text(
                                text = preset.name,
                                style = MaterialTheme.typography.titleMedium,
                                color = BrushedSilverBright,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = preset.micModel,
                                style = MaterialTheme.typography.bodySmall,
                                color = BrushedSilverDim,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }
    }
}
