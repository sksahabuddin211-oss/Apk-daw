package com.example.ui.screens

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.audio.DawBottomPanel
import com.example.audio.DawScreenOverlay
import com.example.audio.ExportFormat
import com.example.ui.StudioViewModel
import com.example.ui.components.AemBottomToolbar
import com.example.ui.components.AemClipEditDrawer
import com.example.ui.components.AemTopTransportBar
import com.example.ui.components.BpmTempoDialog
import com.example.ui.components.CompactPill
import com.example.ui.components.MultitrackTimelineCanvas
import com.example.ui.components.RenameClipDialog
import com.example.ui.components.TrackOptionsDialog
import com.example.ui.theme.BrushedSilverBright
import com.example.ui.theme.CyanStudio
import com.example.ui.theme.CyanStudioSoft
import com.example.ui.theme.LedAmberWarn
import com.example.ui.theme.LedGreenSafe
import com.example.ui.theme.LedRecordRed
import com.example.ui.theme.LocalDawTheme
import com.example.ui.theme.MetallicBorder
import com.example.ui.theme.MonoFontFamily

/**
 * Full-Screen Multitrack DAW Workspace modeled after Audio Evolution Mobile Studio:
 * - Dedicated full-screen Console Mixer (DawMixerScreen) with brushed aluminum vertical faders & LED ladders
 * - Dedicated full-screen Plugins Rack (DawPluginsScreen) featuring Kobir Pro Comp (LA-2A), Kobir Pro EQ, Kobir Reverb
 * - Direct hand editing on timeline tracks (drag move, wide edge trim, scrub ruler, double-tap split, long-press menu)
 * - Floating Quick Clip Bar when a clip is selected + slim metallic ProHorizontalSlider edit drawer
 */

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

@Composable
fun AudioEditorScreen(
    viewModel: StudioViewModel,
    onExitDaw: () -> Unit = {}
) {
    val context = LocalContext.current
    val daw = viewModel.daw

    val activeRecording by viewModel.activeRecording.collectAsStateWithLifecycle()
    val originalWav by viewModel.originalWav.collectAsStateWithLifecycle()
    val processedWav by viewModel.processedWav.collectAsStateWithLifecycle()
    val musicWav by viewModel.musicWav.collectAsStateWithLifecycle()
    val musicTitle by viewModel.musicTitle.collectAsStateWithLifecycle()

    val tracks by daw.tracks.collectAsStateWithLifecycle()
    val selectedTrackId by daw.selectedTrackId.collectAsStateWithLifecycle()
    val selectedClipId by daw.selectedClipId.collectAsStateWithLifecycle()
    val toolMode by daw.toolMode.collectAsStateWithLifecycle()
    val bottomPanel by daw.bottomPanel.collectAsStateWithLifecycle()
    val activeOverlay by daw.activeOverlay.collectAsStateWithLifecycle()
    val bpm by daw.bpm.collectAsStateWithLifecycle()
    val metronomeEnabled by daw.metronomeEnabled.collectAsStateWithLifecycle()
    val loopEnabled by daw.loopEnabled.collectAsStateWithLifecycle()
    val loopStartMs by daw.loopStartMs.collectAsStateWithLifecycle()
    val loopEndMs by daw.loopEndMs.collectAsStateWithLifecycle()
    val zoomPxPerSec by daw.zoomPxPerSec.collectAsStateWithLifecycle()
    val snapEnabled by daw.snapEnabled.collectAsStateWithLifecycle()
    val isRecording by daw.isOverdubRecording.collectAsStateWithLifecycle()
    val isExporting by daw.isExporting.collectAsStateWithLifecycle()
    val clipboard by daw.clipboard.collectAsStateWithLifecycle()
    val undoCount by daw.undoCount.collectAsStateWithLifecycle()
    val redoCount by daw.redoCount.collectAsStateWithLifecycle()

    val isPlaying by daw.engine.isPlaying.collectAsStateWithLifecycle()
    val positionMs by daw.engine.positionMs.collectAsStateWithLifecycle()
    val totalDurationMs by daw.engine.totalDurationMs.collectAsStateWithLifecycle()
    val meters by daw.engine.meters.collectAsStateWithLifecycle()

    var menuTrackId by remember { mutableStateOf<Int?>(null) }
    var showBpmDialog by remember { mutableStateOf(false) }
    var showRenameClipDialog by remember { mutableStateOf(false) }
    var importIntoSelectedTrack by remember { mutableStateOf(false) }

    val activeVocalWav = processedWav ?: originalWav
    val hasWorkspaceAudio = activeVocalWav != null || musicWav != null

    DisposableEffect(Unit) {
        val activity = context.findActivity()
        val prevOrientation = activity?.requestedOrientation ?: ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        viewModel.player.pause()
        daw.seedFromWorkspaceIfEmpty(
            vocalWav = activeVocalWav,
            vocalTitle = activeRecording?.title ?: "Lead Vocal",
            musicWav = musicWav,
            musicTitle = musicTitle
        )
        onDispose {
            daw.engine.pause()
            activity?.requestedOrientation = prevOrientation
        }
    }

    BackHandler(enabled = activeOverlay == DawScreenOverlay.TIMELINE) {
        onExitDaw()
    }

    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            daw.importAudioToTrack(uri, addAsNewTrack = !importIntoSelectedTrack)
        }
        importIntoSelectedTrack = false
    }

    val recordPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            daw.toggleRecordOverdub(viewModel.activeFormatConfig())
        } else {
            viewModel.showMessage("Microphone permission is required to record onto a track")
        }
    }

    // Switch cleanly to full-screen Mixer Console or Plugins Rack overlays
    when (activeOverlay) {
        DawScreenOverlay.MIXER -> {
            DawMixerScreen(daw = daw)
            return
        }
        DawScreenOverlay.PLUGINS -> {
            DawPluginsScreen(daw = daw)
            return
        }
        DawScreenOverlay.MASTERING -> {
            DawMasteringScreen(daw = daw)
            return
        }
        DawScreenOverlay.TIMELINE -> Unit
    }

    val selectedClip = daw.findSelectedClip()?.second

    Column(modifier = Modifier.fillMaxSize()) {
        // 1. Compact Top Transport Console
        AemTopTransportBar(
            positionMs = positionMs,
            bpm = bpm,
            isPlaying = isPlaying,
            isRecording = isRecording,
            loopEnabled = loopEnabled,
            metronomeEnabled = metronomeEnabled,
            undoCount = undoCount,
            redoCount = redoCount,
            isExporting = isExporting,
            hasWorkspaceAudio = hasWorkspaceAudio,
            onRtz = { daw.engine.seekToMs(0L) },
            onTogglePlay = { if (!isRecording) daw.engine.togglePlay() },
            onToggleRecord = {
                val granted = ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.RECORD_AUDIO
                ) == PackageManager.PERMISSION_GRANTED
                if (granted) {
                    daw.toggleRecordOverdub(viewModel.activeFormatConfig())
                } else {
                    recordPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
                }
            },
            onToggleLoop = { daw.toggleLoop() },
            onSetLoopIn = { daw.setLoopInAtPlayhead() },
            onSetLoopOut = { daw.setLoopOutAtPlayhead() },
            onToggleMetronome = { daw.toggleMetronome() },
            onUndo = { daw.undo() },
            onRedo = { daw.redo() },
            onOpenBpmDialog = { showBpmDialog = true },
            onExportWav = { daw.bounceMixdown(ExportFormat.WAV, shareAfter = false) },
            onExportShareMp3 = { daw.bounceMixdown(ExportFormat.MP3, shareAfter = true) },
            onNewSession = { daw.resetEmptySession() },
            onAddTrack = { daw.addEmptyTrack() },
            onLoadWorkspace = {
                daw.loadWorkspaceTracks(
                    vocalWav = activeVocalWav,
                    vocalTitle = activeRecording?.title ?: "Lead Vocal",
                    musicWav = musicWav,
                    musicTitle = musicTitle
                )
            }
        )

        // 2. Full-Height Multitrack Arranger (Direct hand Move / Trim / Split / Context Menu / Scrub Ruler)
        MultitrackTimelineCanvas(
            tracks = tracks,
            selectedTrackId = selectedTrackId,
            selectedClipId = selectedClipId,
            meters = meters,
            totalDurationMs = totalDurationMs,
            positionMs = positionMs,
            bpm = bpm,
            loopEnabled = loopEnabled,
            loopStartMs = loopStartMs,
            loopEndMs = loopEndMs,
            zoomPxPerSec = zoomPxPerSec,
            toolMode = toolMode,
            isPlaying = isPlaying,
            sampleRate = daw.engine.sampleRate,
            hasWorkspaceAudio = hasWorkspaceAudio,
            onSeekMs = { ms -> daw.engine.seekToMs(ms) },
            onSelectTrack = { id -> daw.selectTrack(id) },
            onSelectClip = { tId, cId -> daw.selectClip(tId, cId) },
            onToggleMute = { id -> daw.updateTrack(id) { it.copy(muted = !it.muted) } },
            onToggleSolo = { id -> daw.updateTrack(id) { it.copy(solo = !it.solo) } },
            onToggleArm = { id -> daw.toggleTrackArm(id) },
            onOpenTrackFx = { id -> daw.openPluginsScreen(trackId = id) },
            onOpenTrackMenu = { id ->
                daw.selectTrack(id)
                menuTrackId = id
            },
            onAddTrack = { daw.addEmptyTrack() },
            onImportAudio = {
                importIntoSelectedTrack = false
                importLauncher.launch(arrayOf("audio/*"))
            },
            onLoadWorkspace = {
                daw.loadWorkspaceTracks(
                    vocalWav = activeVocalWav,
                    vocalTitle = activeRecording?.title ?: "Lead Vocal",
                    musicWav = musicWav,
                    musicTitle = musicTitle
                )
            },
            onMoveClip = { tId, cId, dMs, done -> daw.moveClipByMs(tId, cId, dMs, done) },
            onTrimClipLeft = { tId, cId, dMs -> daw.trimClipLeftByMs(tId, cId, dMs) },
            onTrimClipRight = { tId, cId, dMs -> daw.trimClipRightByMs(tId, cId, dMs) },
            onSplitAtMs = { tId, ms ->
                daw.selectTrack(tId)
                daw.splitSelectedOrAtTime(ms)
            },
            onCutClip = { tId, cId ->
                daw.selectClip(tId, cId)
                daw.cutSelectedClip()
            },
            onCopyClip = { tId, cId ->
                daw.selectClip(tId, cId)
                daw.copySelectedClip()
            },
            onDuplicateClip = { tId, cId ->
                daw.selectClip(tId, cId)
                daw.duplicateSelectedClip()
            },
            onToggleMuteClip = { tId, cId ->
                daw.selectClip(tId, cId)
                daw.toggleSelectedClipMute()
            },
            onDeleteClip = { tId, cId ->
                daw.selectClip(tId, cId)
                daw.deleteSelectedClip()
            },
            onAddAutomationPoint = { tId, ms, db ->
                daw.selectTrack(tId)
                daw.addAutomationPointOnSelectedTrack(ms, db)
            },
            onZoomChange = { z -> daw.setZoomPxPerSec(z) },
            modifier = Modifier.weight(1f)
        )

        // 3. One-tap Floating Quick Clip Action Strip when a clip is selected & edit drawer is collapsed
        AnimatedVisibility(
            visible = selectedClip != null && bottomPanel == DawBottomPanel.NONE,
            enter = expandVertically(),
            exit = shrinkVertically()
        ) {
            if (selectedClip != null) {
                val dawTheme = LocalDawTheme.current
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(dawTheme.panelDark)
                        .border(0.8.dp, dawTheme.border)
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = selectedClip.name.take(14).uppercase(),
                        fontFamily = MonoFontFamily,
                        fontSize = 8.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = CyanStudioSoft,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(end = 4.dp)
                    )
                    CompactPill("SPLIT", true, CyanStudio) { daw.splitSelectedOrAtTime(positionMs) }
                    CompactPill("CUT", true, LedAmberWarn) { daw.cutSelectedClip() }
                    CompactPill("DUP", true, BrushedSilverBright) { daw.duplicateSelectedClip() }
                    CompactPill("A-TRIM", true, Color(0xFF38BDF8)) { daw.trimSilenceSelectedClip() }
                    CompactPill(if (selectedClip.muted) "UNMUTE" else "MUTE", true, LedAmberWarn) { daw.toggleSelectedClipMute() }
                    CompactPill("DEL", true, LedRecordRed) { daw.deleteSelectedClip() }
                    CompactPill(if (snapEnabled) "SNAP ON" else "SNAP OFF", true, if (snapEnabled) LedGreenSafe else BrushedSilverBright) { daw.toggleSnap() }
                    CompactPill("HOME", true, Color(0xFF64B5FF)) { onExitDaw() }
                }
            }
        }

        // 4. Slim Clip Edit Drawer (Mixer & Plugins now have full dedicated screens!)
        AnimatedVisibility(
            visible = bottomPanel == DawBottomPanel.EDIT,
            enter = expandVertically(),
            exit = shrinkVertically()
        ) {
            AemClipEditDrawer(
                selectedClip = selectedClip,
                hasClipboard = clipboard != null,
                hasTracks = tracks.isNotEmpty(),
                onSplit = { daw.splitSelectedOrAtTime(positionMs) },
                onCopy = { daw.copySelectedClip() },
                onPaste = { daw.pasteClipAtPlayhead() },
                onDuplicate = { daw.duplicateSelectedClip() },
                onMute = { daw.toggleSelectedClipMute() },
                onDelete = { daw.deleteSelectedClip() },
                onReverse = { daw.reverseSelectedClip() },
                onNormalize = { daw.normalizeSelectedClip() },
                onPitchShift = { st -> daw.pitchShiftSelectedClip(st) },
                onTimeStretch = { ratio -> daw.timeStretchSelectedClip(ratio) },
                onMoveClipUp = { daw.moveClipToAdjacentTrack(-1) },
                onMoveClipDown = { daw.moveClipToAdjacentTrack(+1) },
                onOpenRenameClip = { if (selectedClip != null) showRenameClipDialog = true },
                onUpdateClip = { fn -> daw.updateSelectedClip(transform = fn) },
                onDeleteTrack = { daw.deleteSelectedTrack() }
            )
        }

        // 5. Docked Bottom Toolbar (MIXER & FX open dedicated full-screen studio screens!)
        AemBottomToolbar(
            toolMode = toolMode,
            bottomPanel = bottomPanel,
            snapEnabled = snapEnabled,
            onSelectTool = { mode -> daw.setToolMode(mode) },
            onTogglePanel = { panel -> daw.togglePanel(panel) },
            onOpenMixer = { daw.openMixerScreen() },
            onOpenFx = { daw.openPluginsScreen(selectedTrackId) },
            onOpenMastering = { daw.openMasteringScreen() },
            onToggleSnap = { daw.toggleSnap() },
            onZoomOut = { daw.setZoomPxPerSec(zoomPxPerSec / 1.4f) },
            onZoomIn = { daw.setZoomPxPerSec(zoomPxPerSec * 1.4f) },
            onImportClip = {
                importIntoSelectedTrack = false
                importLauncher.launch(arrayOf("audio/*"))
            }
        )
    }

    // Track Options Modal Dialog (Rename, Color, Duplicate, Reorder, Import, FX, Clear Clips, Delete Track)
    val menuTrackIdx = tracks.indexOfFirst { it.id == menuTrackId }
    if (menuTrackIdx >= 0) {
        val mTrack = tracks[menuTrackIdx]
        TrackOptionsDialog(
            track = mTrack,
            canMoveUp = menuTrackIdx > 0,
            canMoveDown = menuTrackIdx < tracks.lastIndex,
            onDismiss = { menuTrackId = null },
            onRename = { name -> daw.renameTrack(mTrack.id, name) },
            onSelectColor = { cIdx -> daw.setTrackColor(mTrack.id, cIdx) },
            onDuplicate = { daw.duplicateTrack(mTrack.id) },
            onMoveUp = { daw.moveTrackOrder(mTrack.id, -1) },
            onMoveDown = { daw.moveTrackOrder(mTrack.id, +1) },
            onOpenFx = { daw.openPluginsScreen(trackId = mTrack.id) },
            onImportToTrack = {
                daw.selectTrack(mTrack.id)
                importIntoSelectedTrack = true
                importLauncher.launch(arrayOf("audio/*"))
            },
            onClearClips = { daw.clearTrackClips(mTrack.id) },
            onClearAuto = {
                daw.selectTrack(mTrack.id)
                daw.clearSelectedTrackAutomation()
            },
            onDeleteTrack = { daw.deleteTrack(mTrack.id) }
        )
    }

    if (showBpmDialog) {
        BpmTempoDialog(
            bpm = bpm,
            onBpmChange = { daw.setBpm(it) },
            onTapTempo = { daw.tapTempo() },
            onDismiss = { showBpmDialog = false }
        )
    }

    if (showRenameClipDialog && selectedClip != null) {
        RenameClipDialog(
            initialName = selectedClip.name,
            onConfirm = { daw.renameSelectedClip(it) },
            onDismiss = { showRenameClipDialog = false }
        )
    }
}
