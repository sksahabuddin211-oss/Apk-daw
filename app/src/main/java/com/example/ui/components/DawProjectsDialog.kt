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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.DawProjectSummary
import com.example.ui.theme.MonoFontFamily
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Brushed-Silver Project Save / Load / Delete / Auto-Save Status Dialog.
 */
@Composable
fun DawProjectsDialog(
    currentProjectId: String?,
    currentProjectName: String,
    autoSaveLabel: String,
    projects: List<DawProjectSummary>,
    onSave: (name: String) -> Unit,
    onSaveAsNew: (name: String) -> Unit,
    onOpen: (DawProjectSummary) -> Unit,
    onDelete: (DawProjectSummary) -> Unit,
    onNewSession: () -> Unit,
    onDismiss: () -> Unit
) {
    var nameInput by remember(currentProjectName) { mutableStateOf(currentProjectName) }
    val fmt = remember { SimpleDateFormat("MMM d, HH:mm", Locale.US) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth(0.82f)
                .clip(RoundedCornerShape(12.dp))
                .background(Brush.verticalGradient(listOf(Color(0xFFDDE1E7), Color(0xFFB5BCC6))))
                .border(1.5.dp, Color(0xFF5D6572), RoundedCornerShape(12.dp))
        ) {
            // Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Brush.verticalGradient(listOf(Color(0xFFECEFF4), Color(0xFFC2C8D1))))
                    .border(0.8.dp, Color(0xFF7B8391))
                    .padding(horizontal = 14.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Rounded.FolderOpen, null, tint = Color(0xFF0A74DA), modifier = Modifier.size(18.dp))
                    Column {
                        Text("PROJECTS & AUTO-SAVE", fontFamily = MonoFontFamily, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFF14181F))
                        Text("Auto-Save: $autoSaveLabel", fontFamily = MonoFontFamily, fontSize = 8.sp, color = Color(0xFF15803D), fontWeight = FontWeight.Bold)
                    }
                }
                Box(
                    modifier = Modifier
                        .size(30.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(Color(0xFF232830))
                        .clickable(onClick = onDismiss)
                        .testTag("projects_dialog_close"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Rounded.Close, "Close", tint = Color.White, modifier = Modifier.size(16.dp))
                }
            }

            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                // Save Current / Save As row
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(6.dp))
                            .background(Color(0xFF181C22))
                            .border(1.dp, Color(0xFF566070), RoundedCornerShape(6.dp))
                            .padding(horizontal = 10.dp, vertical = 8.dp)
                    ) {
                        BasicTextField(
                            value = nameInput,
                            onValueChange = { nameInput = it.take(36) },
                            singleLine = true,
                            textStyle = TextStyle(fontFamily = MonoFontFamily, fontSize = 11.sp, color = Color.White, fontWeight = FontWeight.Bold),
                            cursorBrush = SolidColor(Color(0xFF38BDF8)),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    ProjActionBtn("SAVE", Icons.Rounded.Save, Color(0xFF0A74DA), Modifier.testTag("projects_save_btn")) {
                        onSave(nameInput)
                    }
                    ProjActionBtn("SAVE AS", Icons.Rounded.Add, Color(0xFF16A34A), Modifier.testTag("projects_save_as_btn")) {
                        onSaveAsNew(nameInput)
                    }
                    ProjActionBtn("NEW", Icons.Rounded.Add, Color(0xFF334155), Modifier.testTag("projects_new_btn")) {
                        onNewSession()
                        onDismiss()
                    }
                }

                // Saved Projects List
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 96.dp, max = 180.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color(0xFF181C22))
                        .border(1.dp, Color(0xFF566070), RoundedCornerShape(8.dp))
                        .padding(6.dp)
                ) {
                    if (projects.isEmpty()) {
                        Box(modifier = Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                            Text("No saved projects yet. Tap SAVE to store this session.", fontFamily = MonoFontFamily, fontSize = 9.5.sp, color = Color(0xFF94A3B8))
                        }
                    } else {
                        LazyColumn(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                            items(projects, key = { it.id }) { p ->
                                val active = p.id == currentProjectId
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(if (active) Color(0xFF163A5F) else Color(0xFF232832))
                                        .border(0.9.dp, if (active) Color(0xFF38BDF8) else Color(0xFF3D4554), RoundedCornerShape(6.dp))
                                        .clickable { onOpen(p) }
                                        .padding(horizontal = 10.dp, vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = p.name,
                                            fontFamily = MonoFontFamily,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = if (active) Color(0xFF7DD3FC) else Color.White,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${p.trackCount} TRK • ${p.clipCount} CLIP • ${p.bpm.toInt()} BPM • ${fmt.format(Date(p.updatedAtMs))}",
                                            fontFamily = MonoFontFamily,
                                            fontSize = 7.8.sp,
                                            color = Color(0xFF94A3B8)
                                        )
                                    }
                                    Box(
                                        modifier = Modifier
                                            .size(28.dp)
                                            .clip(RoundedCornerShape(5.dp))
                                            .background(Color(0xFF3B1D24))
                                            .clickable { onDelete(p) },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(Icons.Rounded.Delete, "Delete Project", tint = Color(0xFFF87171), modifier = Modifier.size(15.dp))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ProjActionBtn(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    bg: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Row(
        modifier = modifier
            .height(34.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(bg)
            .border(0.8.dp, Color.White.copy(alpha = 0.5f), RoundedCornerShape(6.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Icon(icon, label, tint = Color.White, modifier = Modifier.size(14.dp))
        Text(label, fontFamily = MonoFontFamily, fontSize = 8.5.sp, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1)
    }
}
