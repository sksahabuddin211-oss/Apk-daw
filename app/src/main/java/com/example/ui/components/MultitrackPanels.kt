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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ContentCut
import androidx.compose.material.icons.outlined.FileOpen
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.AutoGraph
import androidx.compose.material.icons.rounded.Crop
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.FiberManualRecord
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.OpenWith
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.ZoomIn
import androidx.compose.material.icons.rounded.ZoomOut
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.flow.StateFlow
import com.example.audio.DawBottomPanel
import com.example.audio.DawClip
import com.example.audio.DawMasterFx
import com.example.audio.DawMeterSnapshot
import com.example.audio.DawToolMode
import com.example.audio.DawTrack
import com.example.ui.theme.BrushedSilverBright
import com.example.ui.theme.BrushedSilverDim
import com.example.ui.theme.CyanStudio
import com.example.ui.theme.CyanStudioSoft
import com.example.ui.theme.LedAmberWarn
import com.example.ui.theme.LedGreenSafe
import com.example.ui.theme.LedRecordRed
import com.example.ui.theme.MetallicBorder
import com.example.ui.theme.MetallicBorderSoft
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.StudioPanelDark
import com.example.ui.theme.StudioPanelLight
import com.example.ui.theme.DawThemeStore
import com.example.ui.theme.LocalDawTheme
import com.example.ui.theme.StudioRackWell
import com.example.ui.theme.StudioVoid
import kotlin.math.roundToInt

private val SilverBarTop = Color(0xFFF1F3F6)
private val SilverBarMid = Color(0xFFD1D6DD)
private val SilverBarBottom = Color(0xFFAAB1BC)
private val SilverBorderDark = Color(0xFF5D6572)
private val DarkKeyTop = Color(0xFF3A3F48)
private val DarkKeyBottom = Color(0xFF20242A)
private val ElectricBlueTop = Color(0xFF2C95FF)
private val ElectricBlueBot = Color(0xFF0A66C2)
private val ActiveGreenTop = Color(0xFF42E063)
private val ActiveGreenBot = Color(0xFF1AA83A)
private val SilverKeyTop = Color(0xFFF5F7FA)
private val SilverKeyBot = Color(0xFFC3C9D2)
private val InkDark = Color(0xFF14181F)

/**
 * Brushed-silver metallic top transport bar matching Kobir DAW hardware mockup.
 * Includes Projects/Save, Export/Render dialog trigger, Undo/Redo, Loop IN/OUT, LCD clock & BPM.
 */
@Composable
fun AemTopTransportBar(
    positionMs: Long = 0L,
    positionMsFlow: StateFlow<Long>? = null,
    bpm: Float,
    isPlaying: Boolean,
    isRecording: Boolean,
    loopEnabled: Boolean,
    metronomeEnabled: Boolean,
    undoCount: Int,
    redoCount: Int,
    isExporting: Boolean,
    hasWorkspaceAudio: Boolean,
    projectName: String = "Untitled Project",
    autoSaveLabel: String = "",
    onRtz: () -> Unit,
    onTogglePlay: () -> Unit,
    onToggleRecord: () -> Unit,
    onToggleLoop: () -> Unit,
    onSetLoopIn: () -> Unit,
    onSetLoopOut: () -> Unit,
    onToggleMetronome: () -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onOpenBpmDialog: () -> Unit,
    onExportWav: () -> Unit,
    onExportShareMp3: () -> Unit,
    onOpenExport: () -> Unit = onExportWav,
    onOpenProjects: () -> Unit = {},
    onNewSession: () -> Unit,
    onAddTrack: () -> Unit,
    onLoadWorkspace: () -> Unit
) {
    var menuOpen by remember { mutableStateOf(false) }
    val theme = LocalDawTheme.current

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(Brush.verticalGradient(listOf(SilverBarTop, SilverBarMid, SilverBarBottom)))
            .border(0.9.dp, SilverBorderDark)
            .padding(horizontal = 6.dp, vertical = 3.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            // Left: RTZ, Play (green triangle), Rec (red circle)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                SilverTransportIconBtn(
                    icon = Icons.Rounded.SkipPrevious,
                    desc = "RTZ",
                    tint = InkDark,
                    brush = Brush.verticalGradient(listOf(SilverKeyTop, SilverKeyBot)),
                    borderColor = Color(0xFF6B7280),
                    tag = "aem_rtz",
                    onClick = onRtz
                )
                SilverTransportIconBtn(
                    icon = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    desc = "Play",
                    tint = if (isPlaying) Color.White else Color(0xFF39E65C),
                    brush = if (isPlaying) Brush.verticalGradient(listOf(ActiveGreenTop, ActiveGreenBot))
                    else Brush.verticalGradient(listOf(DarkKeyTop, DarkKeyBottom)),
                    borderColor = if (isPlaying) Color(0xFF15803D) else Color(0xFF14181F),
                    tag = "aem_play",
                    onClick = onTogglePlay
                )
                SilverTransportIconBtn(
                    icon = if (isRecording) Icons.Rounded.Stop else Icons.Rounded.FiberManualRecord,
                    desc = "Overdub Record",
                    tint = if (isRecording) Color.White else Color(0xFFFF3B30),
                    brush = if (isRecording) Brush.verticalGradient(listOf(Color(0xFFFF524A), Color(0xFFB91C1C)))
                    else Brush.verticalGradient(listOf(DarkKeyTop, DarkKeyBottom)),
                    borderColor = if (isRecording) Color(0xFF991B1B) else Color(0xFF14181F),
                    tag = "aem_record",
                    onClick = onToggleRecord
                )
                if (autoSaveLabel.isNotBlank()) {
                    Text(
                        text = "$projectName • $autoSaveLabel",
                        fontFamily = MonoFontFamily,
                        fontSize = 7.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF28303B),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .padding(start = 4.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .clickable(onClick = onOpenProjects)
                            .padding(horizontal = 3.dp, vertical = 2.dp)
                    )
                }
            }

            // Center: Dark Charcoal Recessed LCD Clock + Amber BPM
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(Brush.verticalGradient(listOf(Color(0xFF0E1218), Color(0xFF1A2029))))
                    .border(1.2.dp, Color(0xFF4B5563), RoundedCornerShape(6.dp))
                    .clickable(onClick = onOpenBpmDialog)
                    .padding(horizontal = 12.dp, vertical = 3.dp)
                    .testTag("aem_bpm_clock"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                TransportClockText(
                    positionMs = positionMs,
                    positionMsFlow = positionMsFlow,
                    isRecording = isRecording
                )
                Text(
                    text = "${bpm.roundToInt()} BPM",
                    fontFamily = MonoFontFamily,
                    fontSize = 9.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFFFFC107)
                )
            }

            // Right: Loop, Metronome & Overflow Menu
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                SilverTransportIconBtn(
                    icon = Icons.Rounded.Repeat,
                    desc = "Loop",
                    tint = if (loopEnabled) InkDark else InkDark,
                    brush = if (loopEnabled) Brush.verticalGradient(listOf(Color(0xFFFFD54F), Color(0xFFE6A100)))
                    else Brush.verticalGradient(listOf(SilverKeyTop, SilverKeyBot)),
                    borderColor = if (loopEnabled) Color(0xFFB45309) else Color(0xFF6B7280),
                    tag = "aem_loop",
                    onClick = onToggleLoop
                )
                Box(
                    modifier = Modifier
                        .size(width = 34.dp, height = 28.dp)
                        .clip(RoundedCornerShape(5.dp))
                        .background(
                            if (metronomeEnabled) Brush.verticalGradient(listOf(ElectricBlueTop, ElectricBlueBot))
                            else Brush.verticalGradient(listOf(SilverKeyTop, SilverKeyBot))
                        )
                        .border(0.9.dp, if (metronomeEnabled) Color(0xFF0A4F96) else Color(0xFF6B7280), RoundedCornerShape(5.dp))
                        .clickable(onClick = onToggleMetronome)
                        .testTag("aem_click"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "CLK",
                        fontFamily = MonoFontFamily,
                        fontSize = 8.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (metronomeEnabled) Color.White else InkDark
                    )
                }
                Box {
                    SilverTransportIconBtn(
                        icon = Icons.Rounded.MoreVert,
                        desc = "Project Menu",
                        tint = InkDark,
                        brush = Brush.verticalGradient(listOf(SilverKeyTop, SilverKeyBot)),
                        borderColor = Color(0xFF6B7280),
                        tag = "aem_project_menu"
                    ) { menuOpen = true }
                    DropdownMenu(
                        expanded = menuOpen,
                        onDismissRequest = { menuOpen = false },
                        containerColor = Color(0xFF23262D)
                    ) {
                        DropdownMenuItem(
                            text = { Text("Projects / Save As", fontFamily = MonoFontFamily, fontSize = 12.sp, color = Color(0xFF4DD2FF)) },
                            onClick = { menuOpen = false; onOpenProjects() }
                        )
                        DropdownMenuItem(
                            text = { Text("Export & Render Mixdown", fontFamily = MonoFontFamily, fontSize = 12.sp, color = Color(0xFF4ADE80)) },
                            onClick = { menuOpen = false; onOpenExport() }
                        )
                        DropdownMenuItem(
                            text = { Text("Add Empty Track", fontFamily = MonoFontFamily, fontSize = 12.sp, color = BrushedSilverBright) },
                            onClick = { menuOpen = false; onAddTrack() }
                        )
                        if (hasWorkspaceAudio) {
                            DropdownMenuItem(
                                text = { Text("Load Recording / Beat", fontFamily = MonoFontFamily, fontSize = 12.sp, color = LedAmberWarn) },
                                onClick = { menuOpen = false; onLoadWorkspace() }
                            )
                        }
                        DropdownMenuItem(
                            text = { Text("New Empty Session", fontFamily = MonoFontFamily, fontSize = 12.sp, color = LedRecordRed) },
                            onClick = { menuOpen = false; onNewSession() }
                        )
                    }
                }
            }
        }

        // Secondary metallic button strip matching mockup
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            MetallicActionBtn("UNDO", undoCount > 0, MetallicBtnStyle.DARK, onClick = onUndo)
            MetallicActionBtn("REDO", redoCount > 0, MetallicBtnStyle.DARK, onClick = onRedo)
            MetallicActionBtn("IN", true, MetallicBtnStyle.AMBER, onClick = onSetLoopIn)
            MetallicActionBtn("OUT", true, MetallicBtnStyle.AMBER, onClick = onSetLoopOut)
            MetallicActionBtn("SAVE", true, MetallicBtnStyle.SILVER, tag = "aem_save_projects", onClick = onOpenProjects)
            if (isExporting) {
                LinearProgressIndicator(
                    color = Color(0xFF0A74DA),
                    trackColor = Color(0xFF333942),
                    modifier = Modifier.width(56.dp).height(4.dp)
                )
            }
            MetallicActionBtn("EXPORT", !isExporting, MetallicBtnStyle.BLUE, tag = "aem_open_export", onClick = onOpenExport)
            MetallicActionBtn("MP3 SHARE", !isExporting, MetallicBtnStyle.GREEN, onClick = onExportShareMp3)
            MetallicActionBtn("THEME: ${theme.mode.shortBadge}", true, MetallicBtnStyle.SILVER) {
                DawThemeStore.cycleTheme()
            }
        }
    }
}

private enum class MetallicBtnStyle { DARK, SILVER, BLUE, GREEN, AMBER, RED }

@Composable
private fun MetallicActionBtn(
    label: String,
    enabled: Boolean,
    style: MetallicBtnStyle,
    tag: String? = null,
    onClick: () -> Unit
) {
    val bgBrush = if (!enabled) {
        Brush.verticalGradient(listOf(Color(0xFFAEB5C0), Color(0xFF98A0AC)))
    } else when (style) {
        MetallicBtnStyle.DARK -> Brush.verticalGradient(listOf(DarkKeyTop, DarkKeyBottom))
        MetallicBtnStyle.SILVER -> Brush.verticalGradient(listOf(SilverKeyTop, SilverKeyBot))
        MetallicBtnStyle.BLUE -> Brush.verticalGradient(listOf(ElectricBlueTop, ElectricBlueBot))
        MetallicBtnStyle.GREEN -> Brush.verticalGradient(listOf(ActiveGreenTop, ActiveGreenBot))
        MetallicBtnStyle.AMBER -> Brush.verticalGradient(listOf(Color(0xFFF6C645), Color(0xFFC99018)))
        MetallicBtnStyle.RED -> Brush.verticalGradient(listOf(Color(0xFFE05252), Color(0xFFA82424)))
    }
    val border = if (!enabled) Color(0xFF7B8390) else when (style) {
        MetallicBtnStyle.DARK -> Color(0xFF14181F)
        MetallicBtnStyle.SILVER -> Color(0xFF647082)
        MetallicBtnStyle.BLUE -> Color(0xFF064C94)
        MetallicBtnStyle.GREEN -> Color(0xFF147A2A)
        MetallicBtnStyle.AMBER -> Color(0xFF92600A)
        MetallicBtnStyle.RED -> Color(0xFF7F1D1D)
    }
    val textColor = if (!enabled) Color(0xFF525A66) else when (style) {
        MetallicBtnStyle.DARK, MetallicBtnStyle.BLUE, MetallicBtnStyle.RED -> Color.White
        MetallicBtnStyle.SILVER, MetallicBtnStyle.GREEN, MetallicBtnStyle.AMBER -> Color(0xFF11151B)
    }
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(4.dp))
            .background(bgBrush)
            .border(0.9.dp, border, RoundedCornerShape(4.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .then(if (tag != null) Modifier.testTag(tag) else Modifier)
            .padding(horizontal = 8.dp, vertical = 3.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            fontFamily = MonoFontFamily,
            fontSize = 8.sp,
            fontWeight = FontWeight.Bold,
            color = textColor,
            maxLines = 1,
            softWrap = false
        )
    }
}

@Composable
private fun SilverTransportIconBtn(
    icon: ImageVector,
    desc: String,
    tint: Color,
    brush: Brush,
    borderColor: Color,
    tag: String,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .size(width = 34.dp, height = 28.dp)
            .clip(RoundedCornerShape(5.dp))
            .background(brush)
            .border(0.9.dp, borderColor, RoundedCornerShape(5.dp))
            .clickable(onClick = onClick)
            .testTag(tag),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, contentDescription = desc, tint = tint, modifier = Modifier.size(18.dp))
    }
}

@Composable
internal fun CompactPill(label: String, enabled: Boolean, color: Color, onClick: () -> Unit) {
    val isDarkBg = true
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(4.dp))
            .background(if (enabled) color.copy(alpha = 0.22f) else Color(0xFF1B1F25))
            .border(0.9.dp, if (enabled) color.copy(alpha = 0.85f) else Color(0xFF3E4552), RoundedCornerShape(4.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 2.dp)
    ) {
        Text(
            text = label,
            fontFamily = MonoFontFamily,
            fontSize = 7.8.sp,
            fontWeight = FontWeight.Bold,
            color = if (enabled && isDarkBg) color else Color(0xFF6B7280),
            maxLines = 1,
            softWrap = false
        )
    }
}

/**
 * Brushed-silver metallic docked bottom toolbar with dark charcoal tactile keys
 * and bright electric blue / green active highlights matching user mockup.
 */
@Composable
fun AemBottomToolbar(
    toolMode: DawToolMode,
    bottomPanel: DawBottomPanel,
    snapEnabled: Boolean,
    onSelectTool: (DawToolMode) -> Unit,
    onTogglePanel: (DawBottomPanel) -> Unit,
    onOpenMixer: () -> Unit = { onTogglePanel(DawBottomPanel.MIXER) },
    onOpenFx: () -> Unit = { onTogglePanel(DawBottomPanel.FX) },
    onOpenMastering: () -> Unit = {},
    onToggleSnap: () -> Unit,
    onZoomOut: () -> Unit,
    onZoomIn: () -> Unit,
    onImportClip: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(Brush.verticalGradient(listOf(SilverBarTop, SilverBarMid, SilverBarBottom)))
            .border(0.9.dp, SilverBorderDark)
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 6.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        DockToolChip(Icons.Rounded.OpenWith, "MOVE", toolMode == DawToolMode.MOVE, ElectricBlueTop, ElectricBlueBot, "dock_move") { onSelectTool(DawToolMode.MOVE) }
        DockToolChip(Icons.Rounded.Crop, "TRIM", toolMode == DawToolMode.TRIM, Color(0xFFF59E0B), Color(0xFFB45309), "dock_trim") { onSelectTool(DawToolMode.TRIM) }
        DockToolChip(Icons.Outlined.ContentCut, "SPLIT", toolMode == DawToolMode.SPLIT, ElectricBlueTop, ElectricBlueBot, "dock_split") { onSelectTool(DawToolMode.SPLIT) }
        DockToolChip(Icons.Rounded.AutoGraph, "AUTO", toolMode == DawToolMode.AUTO, Color(0xFFF59E0B), Color(0xFFB45309), "dock_auto") { onSelectTool(DawToolMode.AUTO) }
        DockToolChip(Icons.Rounded.Tune, "MIXER", bottomPanel == DawBottomPanel.MIXER, ElectricBlueTop, ElectricBlueBot, "dock_mixer", onOpenMixer)
        DockToolChip(Icons.Rounded.Equalizer, "FX", bottomPanel == DawBottomPanel.FX, Color(0xFFA855F7), Color(0xFF6B21A8), "dock_fx", onOpenFx)
        DockToolChip(Icons.Rounded.AutoAwesome, "MASTER", false, Color(0xFFFACC15), Color(0xFFCA8A04), "dock_master", onOpenMastering)
        DockToolChip(Icons.Rounded.Layers, "EDIT", bottomPanel == DawBottomPanel.EDIT, ElectricBlueTop, ElectricBlueBot, "dock_edit") { onTogglePanel(DawBottomPanel.EDIT) }
        DockToolChip(Icons.Outlined.FileOpen, "IMPORT", false, ElectricBlueTop, ElectricBlueBot, "dock_import", onImportClip)
        DockToolChip(Icons.Rounded.GraphicEq, "SNAP", snapEnabled, ActiveGreenTop, ActiveGreenBot, "dock_snap", onToggleSnap)
        DockToolChip(Icons.Rounded.ZoomOut, "Z-", false, ElectricBlueTop, ElectricBlueBot, "dock_zoom_out", onZoomOut)
        DockToolChip(Icons.Rounded.ZoomIn, "Z+", false, ElectricBlueTop, ElectricBlueBot, "dock_zoom_in", onZoomIn)
    }
}

@Composable
private fun DockToolChip(
    icon: ImageVector,
    label: String,
    active: Boolean,
    activeTop: Color,
    activeBot: Color,
    tag: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .height(29.dp)
            .clip(RoundedCornerShape(5.dp))
            .background(
                if (active) Brush.verticalGradient(listOf(activeTop, activeBot))
                else Brush.verticalGradient(listOf(DarkKeyTop, DarkKeyBottom))
            )
            .border(
                width = 0.9.dp,
                color = if (active) Color.White.copy(alpha = 0.72f) else Color(0xFF11151B),
                shape = RoundedCornerShape(5.dp)
            )
            .clickable(onClick = onClick)
            .testTag(tag)
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Icon(icon, contentDescription = label, tint = Color.White, modifier = Modifier.size(13.dp))
        Text(
            text = label,
            fontFamily = MonoFontFamily,
            fontSize = 8.2.sp,
            fontWeight = FontWeight.Bold,
            color = Color.White,
            maxLines = 1,
            softWrap = false
        )
    }
}

/**
 * Audio Evolution Mobile style Docked Vertical Multi-Channel Console Mixer
 * with Aux Reverb Return Bus, FX count pill, Stereo L/R Master Meters, and Clip LED.
 */
@Composable
fun AemMixerDrawer(
    tracks: List<DawTrack>,
    masterGainDb: Float,
    masterFx: DawMasterFx,
    meters: DawMeterSnapshot,
    onTrackGain: (Int, Float) -> Unit,
    onTrackPan: (Int, Float) -> Unit,
    onToggleMute: (Int) -> Unit,
    onToggleSolo: (Int) -> Unit,
    onOpenTrackFx: (Int) -> Unit,
    onReverbReturnChange: (Float) -> Unit,
    onMasterGain: (Float) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .height(234.dp)
            .background(Color(0xFF1C1F24))
            .border(1.dp, MetallicBorder)
            .padding(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("MULTITRACK CONSOLE MIXER", fontFamily = MonoFontFamily, fontSize = 9.5.sp, fontWeight = FontWeight.Bold, color = BrushedSilverDim)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(if (meters.isClipping) LedRecordRed else LedGreenSafe.copy(alpha = 0.45f))
                )
                Text("LUFS: ${if (meters.masterLufs <= -59f) "--" else "${"%.1f".format(meters.masterLufs)}"}", fontFamily = MonoFontFamily, fontSize = 9.5.sp, color = CyanStudioSoft)
            }
        }
        Spacer(Modifier.height(6.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            tracks.forEach { t ->
                val accent = regionColor(t.colorIndex)
                val vuNorm = (((meters.trackVuDb[t.id] ?: -60f) + 48f) / 48f).coerceIn(0f, 1f)
                MixerChannelStrip(
                    name = t.name,
                    accent = accent,
                    gainDb = t.gainDb,
                    pan = t.pan,
                    vuNormL = vuNorm,
                    vuNormR = vuNorm,
                    muted = t.muted,
                    solo = t.solo,
                    fxCount = t.activePluginCount,
                    onGain = { onTrackGain(t.id, it) },
                    onPan = { onTrackPan(t.id, it) },
                    onMute = { onToggleMute(t.id) },
                    onSolo = { onToggleSolo(t.id) },
                    onOpenFx = { onOpenTrackFx(t.id) }
                )
            }

            // Shared AUX REVERB RETURN Bus Strip
            Column(
                modifier = Modifier
                    .width(82.dp)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color(0xFF232128))
                    .border(1.dp, LedAmberWarn.copy(alpha = 0.6f), RoundedCornerShape(8.dp))
                    .padding(6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Text("AUX REV", fontFamily = MonoFontFamily, fontSize = 9.sp, fontWeight = FontWeight.Bold, color = LedAmberWarn)
                Text("RETURN", fontFamily = MonoFontFamily, fontSize = 7.5.sp, color = BrushedSilverDim)
                ProHorizontalSlider(
                    value = masterFx.reverbReturnGain,
                    valueRange = 0f..1f,
                    accentColor = LedAmberWarn,
                    defaultValue = 0.35f,
                    onValueChange = onReverbReturnChange
                )
                Text("${(masterFx.reverbReturnGain * 100).roundToInt()}%", fontFamily = MonoFontFamily, fontSize = 9.sp, color = BrushedSilverBright)
            }

            // MASTER Stereo Strip with Dual L/R Meters
            val mL = ((meters.masterPeakL + 48f) / 48f).coerceIn(0f, 1f)
            val mR = ((meters.masterPeakR + 48f) / 48f).coerceIn(0f, 1f)
            MixerChannelStrip(
                name = "MASTER",
                accent = CyanStudio,
                gainDb = masterGainDb,
                pan = 0f,
                vuNormL = mL,
                vuNormR = mR,
                muted = false,
                solo = false,
                fxCount = (if (masterFx.eqEnabled) 1 else 0) + (if (masterFx.compEnabled) 1 else 0),
                isMaster = true,
                onGain = onMasterGain,
                onPan = {},
                onMute = {},
                onSolo = {},
                onOpenFx = {}
            )
        }
    }
}

@Composable
private fun MixerChannelStrip(
    name: String,
    accent: Color,
    gainDb: Float,
    pan: Float,
    vuNormL: Float,
    vuNormR: Float,
    muted: Boolean,
    solo: Boolean,
    fxCount: Int,
    isMaster: Boolean = false,
    onGain: (Float) -> Unit,
    onPan: (Float) -> Unit,
    onMute: () -> Unit,
    onSolo: () -> Unit,
    onOpenFx: () -> Unit
) {
    Column(
        modifier = Modifier
            .width(92.dp)
            .fillMaxHeight()
            .clip(RoundedCornerShape(8.dp))
            .background(if (isMaster) Color(0xFF232830) else StudioPanelDark)
            .border(1.dp, if (isMaster) CyanStudio.copy(alpha = 0.7f) else MetallicBorderSoft, RoundedCornerShape(8.dp))
            .padding(6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Text(name, fontFamily = MonoFontFamily, fontSize = 9.sp, fontWeight = FontWeight.Bold, color = accent, maxLines = 1, overflow = TextOverflow.Ellipsis)

        if (!isMaster) {
            Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                MiniStripBtn("M", muted, LedAmberWarn, onMute)
                MiniStripBtn("S", solo, LedGreenSafe, onSolo)
                MiniStripBtn(if (fxCount > 0) "F$fxCount" else "FX", fxCount > 0, CyanStudio, onOpenFx)
            }
            ProHorizontalSlider(
                value = pan,
                valueRange = -1f..1f,
                accentColor = accent,
                defaultValue = 0f,
                onValueChange = onPan,
                modifier = Modifier.height(20.dp)
            )
            Text(
                text = when { pan < -0.05f -> "L${(-pan * 100).roundToInt()}"; pan > 0.05f -> "R${(pan * 100).roundToInt()}"; else -> "C" },
                fontFamily = MonoFontFamily,
                fontSize = 8.sp,
                color = BrushedSilverDim
            )
        } else {
            Text("STEREO BUS", fontFamily = MonoFontFamily, fontSize = 8.sp, color = CyanStudioSoft)
        }

        // Dual L/R level meters
        Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            LevelBar(if (muted) 0f else vuNormL)
            if (isMaster) LevelBar(if (muted) 0f else vuNormR)
        }

        ProHorizontalSlider(
            value = gainDb,
            valueRange = -24f..6f,
            accentColor = accent,
            defaultValue = 0f,
            onValueChange = onGain
        )
        Text("${if (gainDb > 0) "+" else ""}${"%.1f".format(gainDb)} dB", fontFamily = MonoFontFamily, fontSize = 9.sp, color = BrushedSilverBright)
    }
}

@Composable
private fun MiniStripBtn(label: String, active: Boolean, color: Color, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(24.dp, 20.dp)
            .clip(RoundedCornerShape(4.dp))
            .background(if (active) color else StudioRackWell)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(label, fontFamily = MonoFontFamily, fontSize = 8.sp, fontWeight = FontWeight.Bold, color = if (active) StudioVoid else BrushedSilverDim)
    }
}

@Composable
private fun LevelBar(norm: Float) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(6.dp)
            .clip(RoundedCornerShape(3.dp))
            .background(StudioRackWell)
    ) {
        Box(
            modifier = Modifier
                .fillMaxHeight()
                .fillMaxWidth(norm.coerceIn(0f, 1f))
                .background(if (norm > 0.96f) LedRecordRed else LedGreenSafe)
        )
    }
}

/**
 * Quick Clip Edit Drawer (Split / Copy / Paste / Duplicate / Move Track / Rename / Mute / Delete / Fade / Gain / Reverse / Normalize / Pitch / Time-Stretch).
 */
@Composable
fun AemClipEditDrawer(
    selectedClip: DawClip?,
    hasClipboard: Boolean,
    hasTracks: Boolean,
    onSplit: () -> Unit,
    onCopy: () -> Unit,
    onPaste: () -> Unit,
    onDuplicate: () -> Unit,
    onMute: () -> Unit,
    onDelete: () -> Unit,
    onReverse: () -> Unit,
    onNormalize: () -> Unit,
    onPitchShift: (Float) -> Unit,
    onTimeStretch: (Float) -> Unit,
    onMoveClipUp: () -> Unit,
    onMoveClipDown: () -> Unit,
    onOpenRenameClip: () -> Unit,
    onUpdateClip: ((DawClip) -> DawClip) -> Unit,
    onDeleteTrack: () -> Unit
) {
    var pitch by remember { mutableFloatStateOf(0f) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color(0xFF1C1F24))
            .border(1.dp, MetallicBorder)
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = selectedClip?.let { "CLIP: ${it.name.uppercase()} (${"%.1f".format(it.activeDurationMs / 1000f)}s)" } ?: "NO CLIP SELECTED",
                fontFamily = MonoFontFamily,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                color = CyanStudioSoft,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            CompactPill("DEL TRACK", hasTracks, LedRecordRed, onDeleteTrack)
        }

        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            CompactPill("SPLIT", selectedClip != null, CyanStudio, onSplit)
            CompactPill("RENAME", selectedClip != null, BrushedSilverBright, onOpenRenameClip)
            CompactPill("COPY", selectedClip != null, BrushedSilverBright, onCopy)
            CompactPill("PASTE", hasClipboard, LedGreenSafe, onPaste)
            CompactPill("DUP", selectedClip != null, BrushedSilverBright, onDuplicate)
            CompactPill("TRK ↑", selectedClip != null, CyanStudio, onMoveClipUp)
            CompactPill("TRK ↓", selectedClip != null, CyanStudio, onMoveClipDown)
            CompactPill("MUTE", selectedClip != null, LedAmberWarn, onMute)
            CompactPill("REV", selectedClip != null, Color(0xFFBF5AF2), onReverse)
            CompactPill("NORM", selectedClip != null, LedGreenSafe, onNormalize)
            CompactPill("0.8x", selectedClip != null, LedAmberWarn) { onTimeStretch(0.8f) }
            CompactPill("1.25x", selectedClip != null, LedAmberWarn) { onTimeStretch(1.25f) }
            CompactPill("DELETE", selectedClip != null, LedRecordRed, onDelete)
        }

        if (selectedClip != null) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("Gain: ${"%.1f".format(selectedClip.gainDb)} dB", fontFamily = MonoFontFamily, fontSize = 9.sp, color = CyanStudioSoft)
                    ProHorizontalSlider(
                        value = selectedClip.gainDb,
                        valueRange = -18f..12f,
                        accentColor = CyanStudio,
                        defaultValue = 0f,
                        onValueChange = { v -> onUpdateClip { it.copy(gainDb = v) } }
                    )
                }
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("Fade In: ${selectedClip.fadeInMs.toInt()}ms", fontFamily = MonoFontFamily, fontSize = 9.sp, color = LedAmberWarn)
                    ProHorizontalSlider(
                        value = selectedClip.fadeInMs,
                        valueRange = 0f..1500f,
                        accentColor = LedAmberWarn,
                        defaultValue = 0f,
                        onValueChange = { v -> onUpdateClip { it.copy(fadeInMs = v) } }
                    )
                }
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("Fade Out: ${selectedClip.fadeOutMs.toInt()}ms", fontFamily = MonoFontFamily, fontSize = 9.sp, color = LedAmberWarn)
                    ProHorizontalSlider(
                        value = selectedClip.fadeOutMs,
                        valueRange = 0f..1500f,
                        accentColor = LedAmberWarn,
                        defaultValue = 0f,
                        onValueChange = { v -> onUpdateClip { it.copy(fadeOutMs = v) } }
                    )
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Pitch ${if (pitch > 0) "+" else ""}${"%.0f".format(pitch)}st", fontFamily = MonoFontFamily, fontSize = 9.sp, color = Color(0xFFFF375F))
                ProHorizontalSlider(
                    value = pitch,
                    valueRange = -12f..12f,
                    accentColor = Color(0xFFFF375F),
                    defaultValue = 0f,
                    onValueChange = { pitch = it },
                    modifier = Modifier.weight(1f)
                )
                CompactPill("APPLY", kotlin.math.abs(pitch) >= 0.5f, Color(0xFFFF375F)) { onPitchShift(pitch); pitch = 0f }
            }
        }
    }
}

@Composable
private fun TransportClockText(
    positionMs: Long,
    positionMsFlow: StateFlow<Long>?,
    isRecording: Boolean
) {
    val livePos = if (positionMsFlow != null) {
        val v by positionMsFlow.collectAsStateWithLifecycle()
        v
    } else {
        positionMs
    }
    Text(
        text = formatAemClock(livePos),
        fontFamily = MonoFontFamily,
        fontSize = 12.5.sp,
        fontWeight = FontWeight.Bold,
        color = if (isRecording) Color(0xFFFF4D4F) else Color(0xFF4DD2FF),
        letterSpacing = 0.6.sp
    )
}

internal fun formatAemClock(ms: Long): String {
    val safe = ms.coerceAtLeast(0L)
    val m = safe / 60000L
    val s = (safe % 60000L) / 1000L
    val millis = safe % 1000L
    return "%02d:%02d.%03d".format(m, s, millis)
}
