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

/**
 * Iconic compact top transport bar modeled after Audio Evolution Mobile Studio.
 * Includes Project menu (New Session / Add Track / Load Workspace), Loop IN/OUT set, and Tap Tempo trigger.
 */
@Composable
fun AemTopTransportBar(
    positionMs: Long,
    bpm: Float,
    isPlaying: Boolean,
    isRecording: Boolean,
    loopEnabled: Boolean,
    metronomeEnabled: Boolean,
    undoCount: Int,
    redoCount: Int,
    isExporting: Boolean,
    hasWorkspaceAudio: Boolean,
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
    onNewSession: () -> Unit,
    onAddTrack: () -> Unit,
    onLoadWorkspace: () -> Unit
) {
    var menuOpen by remember { mutableStateOf(false) }
    val theme = LocalDawTheme.current

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(Brush.verticalGradient(listOf(theme.headerTop, theme.headerBottom)))
            .border(0.8.dp, theme.border)
            .padding(horizontal = 6.dp, vertical = 2.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            // Left: RTZ, Play, Rec
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                TransportIconBtn(Icons.Rounded.SkipPrevious, "RTZ", BrushedSilverBright, Color.Transparent, "aem_rtz", onRtz)
                TransportIconBtn(
                    icon = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    desc = "Play",
                    tint = if (isPlaying) StudioVoid else LedGreenSafe,
                    bg = if (isPlaying) LedGreenSafe else StudioRackWell,
                    tag = "aem_play",
                    onClick = onTogglePlay
                )
                TransportIconBtn(
                    icon = if (isRecording) Icons.Rounded.Stop else Icons.Rounded.FiberManualRecord,
                    desc = "Overdub Record",
                    tint = if (isRecording) Color.White else LedRecordRed,
                    bg = if (isRecording) LedRecordRed else StudioRackWell,
                    tag = "aem_record",
                    onClick = onToggleRecord
                )
            }

            // Center: Recessed Digital Counter + BPM Dialog trigger
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(5.dp))
                    .background(Color(0xFF0E1218))
                    .border(1.dp, MetallicBorderSoft, RoundedCornerShape(5.dp))
                    .clickable(onClick = onOpenBpmDialog)
                    .padding(horizontal = 7.dp, vertical = 2.dp)
                    .testTag("aem_bpm_clock"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = formatAemClock(positionMs),
                    fontFamily = MonoFontFamily,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (isRecording) LedRecordRed else CyanStudioSoft
                )
                Text(
                    text = "${bpm.roundToInt()} BPM",
                    fontFamily = MonoFontFamily,
                    fontSize = 8.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = LedAmberWarn
                )
            }

            // Right: Loop, Metronome & Session Menu
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                TransportIconBtn(
                    icon = Icons.Rounded.Repeat,
                    desc = "Loop",
                    tint = if (loopEnabled) StudioVoid else BrushedSilverDim,
                    bg = if (loopEnabled) LedAmberWarn else StudioRackWell,
                    tag = "aem_loop",
                    onClick = onToggleLoop
                )
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(RoundedCornerShape(5.dp))
                        .background(if (metronomeEnabled) CyanStudio else StudioRackWell)
                        .border(0.8.dp, MetallicBorderSoft, RoundedCornerShape(5.dp))
                        .clickable(onClick = onToggleMetronome)
                        .testTag("aem_click"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "CLK",
                        fontFamily = MonoFontFamily,
                        fontSize = 7.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (metronomeEnabled) StudioVoid else BrushedSilverDim
                    )
                }
                Box {
                    TransportIconBtn(Icons.Rounded.MoreVert, "Project Menu", BrushedSilverBright, StudioRackWell, "aem_project_menu") {
                        menuOpen = true
                    }
                    DropdownMenu(
                        expanded = menuOpen,
                        onDismissRequest = { menuOpen = false },
                        containerColor = Color(0xFF23262D)
                    ) {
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

        // Secondary compact strip: Undo / Redo / Loop IN-OUT / WAV / Share MP3
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            CompactPill("UNDO", undoCount > 0, BrushedSilverBright, onUndo)
            CompactPill("REDO", redoCount > 0, BrushedSilverBright, onRedo)
            CompactPill("IN", true, LedAmberWarn, onSetLoopIn)
            CompactPill("OUT", true, LedAmberWarn, onSetLoopOut)
            if (isExporting) {
                LinearProgressIndicator(
                    color = CyanStudio,
                    trackColor = StudioRackWell,
                    modifier = Modifier.width(60.dp).height(4.dp)
                )
            }
            CompactPill("BOUNCE WAV", !isExporting, theme.accent, onExportWav)
            CompactPill("MP3 SHARE", !isExporting, LedGreenSafe, onExportShareMp3)
            CompactPill("THEME: ${theme.mode.shortBadge}", true, theme.accentSoft) {
                DawThemeStore.cycleTheme()
            }
        }
    }
}

@Composable
private fun TransportIconBtn(
    icon: ImageVector,
    desc: String,
    tint: Color,
    bg: Color,
    tag: String,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .size(28.dp)
            .clip(RoundedCornerShape(5.dp))
            .background(bg)
            .border(0.8.dp, MetallicBorderSoft, RoundedCornerShape(5.dp))
            .clickable(onClick = onClick)
            .testTag(tag),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, contentDescription = desc, tint = tint, modifier = Modifier.size(16.dp))
    }
}

@Composable
internal fun CompactPill(label: String, enabled: Boolean, color: Color, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(4.dp))
            .background(if (enabled) color.copy(alpha = 0.14f) else StudioRackWell)
            .border(0.8.dp, if (enabled) color.copy(alpha = 0.55f) else MetallicBorderSoft, RoundedCornerShape(4.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 2.dp)
    ) {
        Text(
            text = label,
            fontFamily = MonoFontFamily,
            fontSize = 7.8.sp,
            fontWeight = FontWeight.Bold,
            color = if (enabled) color else BrushedSilverDim.copy(alpha = 0.45f),
            maxLines = 1,
            softWrap = false
        )
    }
}

/**
 * Iconic Audio Evolution Mobile docked bottom toolbar.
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
    val theme = LocalDawTheme.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(theme.navBarBg)
            .border(0.8.dp, theme.border)
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 6.dp, vertical = 3.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        DockToolChip(Icons.Rounded.OpenWith, "MOVE", toolMode == DawToolMode.MOVE, CyanStudio) { onSelectTool(DawToolMode.MOVE) }
        DockToolChip(Icons.Rounded.Crop, "TRIM", toolMode == DawToolMode.TRIM, LedAmberWarn) { onSelectTool(DawToolMode.TRIM) }
        DockToolChip(Icons.Outlined.ContentCut, "SPLIT", toolMode == DawToolMode.SPLIT, CyanStudio) { onSelectTool(DawToolMode.SPLIT) }
        DockToolChip(Icons.Rounded.AutoGraph, "AUTO", toolMode == DawToolMode.AUTO, LedAmberWarn) { onSelectTool(DawToolMode.AUTO) }
        DockToolChip(Icons.Rounded.Tune, "MIXER", bottomPanel == DawBottomPanel.MIXER, LedGreenSafe, onOpenMixer)
        DockToolChip(Icons.Rounded.Equalizer, "FX", bottomPanel == DawBottomPanel.FX, Color(0xFFBF5AF2), onOpenFx)
        DockToolChip(Icons.Rounded.AutoAwesome, "MASTER", false, Color(0xFFFFD066), onOpenMastering)
        DockToolChip(Icons.Rounded.Layers, "EDIT", bottomPanel == DawBottomPanel.EDIT, CyanStudio) { onTogglePanel(DawBottomPanel.EDIT) }
        DockToolChip(Icons.Outlined.FileOpen, "IMPORT", false, BrushedSilverBright, onImportClip)
        DockToolChip(Icons.Rounded.GraphicEq, "SNAP", snapEnabled, LedGreenSafe, onToggleSnap)
        DockToolChip(Icons.Rounded.ZoomOut, "Z-", false, BrushedSilverDim, onZoomOut)
        DockToolChip(Icons.Rounded.ZoomIn, "Z+", false, BrushedSilverDim, onZoomIn)
    }
}

@Composable
private fun DockToolChip(
    icon: ImageVector,
    label: String,
    active: Boolean,
    accent: Color,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .height(28.dp)
            .clip(RoundedCornerShape(5.dp))
            .background(if (active) accent.copy(alpha = 0.24f) else StudioRackWell)
            .border(0.8.dp, if (active) accent else MetallicBorderSoft, RoundedCornerShape(5.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Icon(icon, contentDescription = label, tint = if (active) accent else BrushedSilverDim, modifier = Modifier.size(13.dp))
        Text(
            text = label,
            fontFamily = MonoFontFamily,
            fontSize = 8.sp,
            fontWeight = FontWeight.Bold,
            color = if (active) accent else BrushedSilverDim,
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

internal fun formatAemClock(ms: Long): String {
    val safe = ms.coerceAtLeast(0L)
    val m = safe / 60000L
    val s = (safe % 60000L) / 1000L
    val millis = safe % 1000L
    return "%02d:%02d.%03d".format(m, s, millis)
}
