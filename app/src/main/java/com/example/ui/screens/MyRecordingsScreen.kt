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
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.ContentCut
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.IosShare
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.RecordingEntity
import com.example.ui.StudioRoute
import com.example.ui.StudioViewModel
import com.example.ui.components.MetallicCard
import com.example.ui.components.StudioBadge
import com.example.ui.components.StudioSectionHeader
import com.example.ui.components.formatShortDuration
import com.example.ui.theme.BrushedSilverBright
import com.example.ui.theme.BrushedSilverDim
import com.example.ui.theme.BrushedSilverMid
import com.example.ui.theme.CyanStudio
import com.example.ui.theme.LedClipRed
import com.example.ui.theme.StudioPanelDark
import com.example.ui.theme.StudioVoid
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun MyRecordingsScreen(
    viewModel: StudioViewModel,
    onNavigate: (StudioRoute) -> Unit
) {
    val recordings by viewModel.recordings.collectAsStateWithLifecycle()
    val activeRecording by viewModel.activeRecording.collectAsStateWithLifecycle()
    val isPlaying by viewModel.player.isPlaying.collectAsStateWithLifecycle()

    var renameTarget by remember { mutableStateOf<RecordingEntity?>(null) }
    var renameText by remember { mutableStateOf("") }
    var deleteTarget by remember { mutableStateOf<RecordingEntity?>(null) }

    val dateFormat = remember { SimpleDateFormat("MMM d • HH:mm", Locale.US) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            StudioSectionHeader(
                title = "My Recordings",
                subtitle = "${recordings.size} takes saved • Originals always preserved",
                trailing = {
                    Button(
                        onClick = { onNavigate(StudioRoute.RECORDER) },
                        colors = ButtonDefaults.buttonColors(containerColor = CyanStudio, contentColor = StudioVoid),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                    ) {
                        Icon(Icons.Rounded.Mic, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("REC")
                    }
                }
            )
        }

        if (recordings.isEmpty()) {
            item {
                MetallicCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(32.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(Icons.Outlined.FolderOpen, contentDescription = null, tint = BrushedSilverDim, modifier = Modifier.size(44.dp))
                        Text("No recordings yet", style = MaterialTheme.typography.titleMedium, color = BrushedSilverBright)
                        Text(
                            "Capture your first vocal take in the Studio Recorder or import a WAV inside the Audio Editor.",
                            style = MaterialTheme.typography.bodySmall,
                            color = BrushedSilverDim
                        )
                    }
                }
            }
        } else {
            items(recordings, key = { it.id }) { entity ->
                val isActive = activeRecording?.id == entity.id
                MetallicCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("recording_item_${entity.id}"),
                    highlightCyan = isActive,
                    onClick = { viewModel.loadRecordingIntoWorkspace(entity) }
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(onClick = { viewModel.playRecordingQuick(entity) }) {
                                Icon(
                                    imageVector = if (isActive && isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                    contentDescription = "Play ${entity.title}",
                                    tint = CyanStudio
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = entity.title,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = BrushedSilverBright,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${formatShortDuration(entity.durationMs)} • ${dateFormat.format(Date(entity.createdAt))}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = BrushedSilverDim
                                )
                            }
                            if (entity.processedPath != null) {
                                StudioBadge("MASTERED", accent = CyanStudio)
                            } else {
                                StudioBadge("ORIGINAL", accent = BrushedSilverDim)
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            StudioBadge("${entity.sampleRate / 1000} kHz", accent = BrushedSilverMid)
                            StudioBadge("${entity.bitDepth}-bit", accent = BrushedSilverMid)
                            StudioBadge(if (entity.channels == 2) "Stereo" else "Mono", accent = BrushedSilverMid)
                        }

                        if (!entity.aiSummary.isNullOrBlank()) {
                            Text(
                                text = entity.aiSummary,
                                style = MaterialTheme.typography.bodySmall,
                                color = CyanStudio.copy(alpha = 0.85f),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            IconButton(onClick = {
                                viewModel.loadRecordingIntoWorkspace(entity)
                                onNavigate(StudioRoute.PRESETS)
                            }) {
                                Icon(Icons.Outlined.GraphicEq, contentDescription = "Apply Preset", tint = BrushedSilverMid)
                            }
                            IconButton(onClick = {
                                viewModel.loadRecordingIntoWorkspace(entity)
                                onNavigate(StudioRoute.AI_ENHANCE)
                            }) {
                                Icon(Icons.Outlined.AutoAwesome, contentDescription = "AI Enhance", tint = CyanStudio)
                            }
                            IconButton(onClick = {
                                viewModel.loadRecordingIntoWorkspace(entity)
                                onNavigate(StudioRoute.EDITOR)
                            }) {
                                Icon(Icons.Outlined.ContentCut, contentDescription = "Edit Audio", tint = BrushedSilverMid)
                            }
                            IconButton(onClick = { viewModel.openExportSheet(entity) }) {
                                Icon(Icons.Outlined.IosShare, contentDescription = "Export & Share", tint = BrushedSilverBright)
                            }
                            IconButton(onClick = {
                                renameTarget = entity
                                renameText = entity.title
                            }) {
                                Icon(Icons.Outlined.Edit, contentDescription = "Rename", tint = BrushedSilverMid)
                            }
                            IconButton(onClick = { deleteTarget = entity }) {
                                Icon(Icons.Outlined.DeleteOutline, contentDescription = "Delete", tint = LedClipRed.copy(alpha = 0.85f))
                            }
                        }
                    }
                }
            }
        }

        item { Spacer(Modifier.height(14.dp)) }
    }

    if (renameTarget != null) {
        AlertDialog(
            onDismissRequest = { renameTarget = null },
            containerColor = StudioPanelDark,
            title = { Text("Rename Recording", color = BrushedSilverBright) },
            text = {
                OutlinedTextField(
                    value = renameText,
                    onValueChange = { renameText = it },
                    singleLine = true,
                    label = { Text("Title") }
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    renameTarget?.let { viewModel.renameRecording(it, renameText) }
                    renameTarget = null
                }) {
                    Text("SAVE", color = CyanStudio)
                }
            },
            dismissButton = {
                TextButton(onClick = { renameTarget = null }) {
                    Text("CANCEL", color = BrushedSilverDim)
                }
            }
        )
    }

    if (deleteTarget != null) {
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            containerColor = StudioPanelDark,
            title = { Text("Delete Recording?", color = BrushedSilverBright) },
            text = {
                Text(
                    "Both original and processed audio files for \"${deleteTarget?.title}\" will be removed.",
                    color = BrushedSilverMid
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    deleteTarget?.let { viewModel.deleteRecording(it) }
                    deleteTarget = null
                }) {
                    Text("DELETE", color = LedClipRed)
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteTarget = null }) {
                    Text("CANCEL", color = BrushedSilverDim)
                }
            }
        )
    }
}
