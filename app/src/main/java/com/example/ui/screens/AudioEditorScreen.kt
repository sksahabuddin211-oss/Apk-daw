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
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.audio.DawBottomPanel
import com.example.audio.DawFxPlugin
import com.example.audio.DawPluginType
import com.example.audio.DawScreenOverlay
import com.example.audio.ExportFormat
import com.example.data.DawProjectStore
import com.example.data.DawProjectSummary
import com.example.ui.StudioViewModel
import com.example.ui.components.AePluginPickerDialog
import com.example.ui.components.AemBottomToolbar
import com.example.ui.components.AemClipEditDrawer
import com.example.ui.components.AemTopTransportBar
import com.example.ui.components.BpmTempoDialog
import com.example.ui.components.DawExportDialog
import com.example.ui.components.DawFullscreenPluginOverlay
import com.example.ui.components.DawProjectsDialog
import com.example.ui.components.MultitrackTimelineCanvas
import com.example.ui.components.RenameClipDialog
import com.example.ui.components.SlideUpFxRackPanel
import com.example.ui.components.SlideUpMixerPanel
import com.example.ui.components.TrackOptionsDialog
import com.example.ui.theme.MonoFontFamily
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

private sealed class FxTarget {
    data class Track(val id: Int) : FxTarget()
    data class Bus(val id: Int) : FxTarget()
    data object Master : FxTarget()
}

private enum class AuxFullscreen { NONE, VERB, DELAY }

/**
 * Brushed-Silver Multitrack DAW Workspace:
 * - Stays in Landscape even when exiting to Home.
 * - Lag-free slide-up Console Mixer & 10-Slot FX Rack over the mounted Timeline.
 * - Tapping any empty FX slot opens plugin picker; picking or tapping a filled slot opens FULL-SCREEN plugin immediately.
 * - Full Project Save/Load/Delete + debounced background Auto-Save.
 * - Dedicated Export & Render window.
 */
@Composable
fun AudioEditorScreen(
    viewModel: StudioViewModel,
    onExitDaw: () -> Unit = {}
) {
    val context = LocalContext.current
    val daw = viewModel.daw
    val scope = rememberCoroutineScope()

    val activeRecording by viewModel.activeRecording.collectAsStateWithLifecycle()
    val originalWav by viewModel.originalWav.collectAsStateWithLifecycle()
    val processedWav by viewModel.processedWav.collectAsStateWithLifecycle()
    val musicWav by viewModel.musicWav.collectAsStateWithLifecycle()
    val musicTitle by viewModel.musicTitle.collectAsStateWithLifecycle()

    val tracks by daw.tracks.collectAsStateWithLifecycle()
    val buses by daw.buses.collectAsStateWithLifecycle()
    val masterGainDb by daw.masterGainDb.collectAsStateWithLifecycle()
    val masterFx by daw.masterFx.collectAsStateWithLifecycle()
    val selectedTrackId by daw.selectedTrackId.collectAsStateWithLifecycle()
    val selectedBusId by daw.selectedBusId.collectAsStateWithLifecycle()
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
    val exportProgress by daw.exportProgress.collectAsStateWithLifecycle()
    val clipboard by daw.clipboard.collectAsStateWithLifecycle()
    val undoCount by daw.undoCount.collectAsStateWithLifecycle()
    val redoCount by daw.redoCount.collectAsStateWithLifecycle()
    val lastUsed by daw.lastUsedPlugins.collectAsStateWithLifecycle()
    val projectId by daw.currentProjectId.collectAsStateWithLifecycle()
    val projectName by daw.currentProjectName.collectAsStateWithLifecycle()
    val autoSaveLabel by daw.lastAutoSaveLabel.collectAsStateWithLifecycle()
    val saveRevision by daw.saveRevision.collectAsStateWithLifecycle()

    val isPlaying by daw.engine.isPlaying.collectAsStateWithLifecycle()
    val positionMs by daw.engine.positionMs.collectAsStateWithLifecycle()
    val totalDurationMs by daw.engine.totalDurationMs.collectAsStateWithLifecycle()
    val meters by daw.engine.meters.collectAsStateWithLifecycle()
    val nativeStatus by daw.engine.nativeStatus.collectAsStateWithLifecycle()

    var menuTrackId by remember { mutableStateOf<Int?>(null) }
    var showBpmDialog by remember { mutableStateOf(false) }
    var showRenameClipDialog by remember { mutableStateOf(false) }
    var showExportDialog by remember { mutableStateOf(false) }
    var showProjectsDialog by remember { mutableStateOf(false) }
    var savedProjects by remember { mutableStateOf<List<DawProjectSummary>>(emptyList()) }
    var importIntoSelectedTrack by remember { mutableStateOf(false) }
    var restoredInitial by remember { mutableStateOf(false) }

    // Slide-up FX Rack + zero-lag inline full-screen plugin editor state
    var fxTarget by remember { mutableStateOf<FxTarget?>(null) }
    var pickerSlotIndex by remember { mutableStateOf<Int?>(null) }
    var fullscreenPluginId by remember { mutableStateOf<Int?>(null) }
    var auxFullscreen by remember { mutableStateOf(AuxFullscreen.NONE) }

    val activeVocalWav = processedWav ?: originalWav
    val hasWorkspaceAudio = activeVocalWav != null || musicWav != null
    val timeFmt = remember { SimpleDateFormat("HH:mm", Locale.US) }

    // Auto-save helper
    suspend fun performSave(idOverride: String?, nameOverride: String, isAuto: Boolean) {
        val currentTracks = daw.tracks.value
        if (isAuto && currentTracks.isEmpty() && daw.buses.value.isEmpty() && daw.masterFx.value.masterPlugins.isEmpty()) {
            return
        }
        val savedId = withContext(Dispatchers.IO) {
            DawProjectStore.saveProject(
                ctx = context,
                projectId = idOverride,
                projectName = nameOverride,
                tracks = currentTracks,
                buses = daw.buses.value,
                masterGainDb = daw.masterGainDb.value,
                masterFx = daw.masterFx.value,
                bpm = daw.bpm.value,
                loopStartMs = daw.loopStartMs.value,
                loopEndMs = daw.loopEndMs.value,
                loopEnabled = daw.loopEnabled.value,
                nextIds = daw.peekNextIds(),
                isAutoSave = isAuto
            )
        }
        daw.setProjectMeta(savedId, nameOverride)
        daw.setAutoSaveStatus("Saved ${timeFmt.format(Date())}")
    }

    // Lock Landscape and pause standalone player; stay Landscape when returning Home!
    DisposableEffect(Unit) {
        val activity = context.findActivity()
        activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        viewModel.player.pause()
        onDispose {
            daw.engine.pause()
            if (daw.tracks.value.isNotEmpty() || daw.masterFx.value.masterPlugins.isNotEmpty()) {
                val snapId = daw.currentProjectId.value
                val snapName = daw.currentProjectName.value
                val snapTracks = daw.tracks.value
                val snapBuses = daw.buses.value
                val snapGain = daw.masterGainDb.value
                val snapMaster = daw.masterFx.value
                val snapBpm = daw.bpm.value
                val snapLs = daw.loopStartMs.value
                val snapLe = daw.loopEndMs.value
                val snapLoop = daw.loopEnabled.value
                val snapIds = daw.peekNextIds()
                scope.launch(Dispatchers.IO) {
                    runCatching {
                        DawProjectStore.saveProject(
                            ctx = context,
                            projectId = snapId,
                            projectName = snapName,
                            tracks = snapTracks,
                            buses = snapBuses,
                            masterGainDb = snapGain,
                            masterFx = snapMaster,
                            bpm = snapBpm,
                            loopStartMs = snapLs,
                            loopEndMs = snapLe,
                            loopEnabled = snapLoop,
                            nextIds = snapIds,
                            isAutoSave = true
                        )
                    }
                }
            }
        }
    }

    // Initial Auto-Restore of last saved project (falls back to workspace audio if none saved)
    LaunchedEffect(Unit) {
        if (daw.tracks.value.isEmpty()) {
            val lastId = withContext(Dispatchers.IO) { DawProjectStore.getLastProjectId(context) }
            val loaded = if (lastId != null) withContext(Dispatchers.IO) { DawProjectStore.loadProject(context, lastId) } else null
            if (loaded != null && (loaded.tracks.isNotEmpty() || loaded.masterFx.masterPlugins.isNotEmpty())) {
                daw.restoreProjectState(
                    id = loaded.id,
                    name = loaded.name,
                    tracks = loaded.tracks,
                    buses = loaded.buses,
                    masterGainDb = loaded.masterGainDb,
                    masterFx = loaded.masterFx,
                    bpm = loaded.bpm,
                    loopStartMs = loaded.loopStartMs,
                    loopEndMs = loaded.loopEndMs,
                    loopEnabled = loaded.loopEnabled,
                    nextIds = loaded.nextIds
                )
                daw.setAutoSaveStatus("Restored")
            } else {
                daw.seedFromWorkspaceIfEmpty(
                    vocalWav = activeVocalWav,
                    vocalTitle = activeRecording?.title ?: "Lead Vocal",
                    musicWav = musicWav,
                    musicTitle = musicTitle
                )
            }
        }
        restoredInitial = true
    }

    // Debounced background Auto-Save on every edit
    LaunchedEffect(saveRevision, restoredInitial) {
        if (!restoredInitial || saveRevision == 0L) return@LaunchedEffect
        daw.setAutoSaveStatus("Saving...")
        delay(2500L)
        runCatching { performSave(projectId, projectName, isAuto = true) }
            .onFailure { daw.setAutoSaveStatus("Save err") }
    }

    // Resolve current FX rack target cleanly
    val activeFxTarget: FxTarget = remember(fxTarget, tracks, buses, selectedTrackId, selectedBusId) {
        when (val cur = fxTarget) {
            is FxTarget.Master -> cur
            is FxTarget.Bus -> if (buses.any { it.id == cur.id }) cur else FxTarget.Master
            is FxTarget.Track -> if (tracks.any { it.id == cur.id }) cur else tracks.firstOrNull()?.let { FxTarget.Track(it.id) } ?: FxTarget.Master
            null -> {
                val selT = tracks.firstOrNull { it.id == selectedTrackId } ?: tracks.firstOrNull()
                val selB = buses.firstOrNull { it.id == selectedBusId }
                when {
                    selT != null -> FxTarget.Track(selT.id)
                    selB != null -> FxTarget.Bus(selB.id)
                    else -> FxTarget.Master
                }
            }
        }
    }

    val activeTargetLabel = when (activeFxTarget) {
        is FxTarget.Track -> tracks.firstOrNull { it.id == activeFxTarget.id }?.name ?: "TRACK"
        is FxTarget.Bus -> buses.firstOrNull { it.id == activeFxTarget.id }?.name ?: "BUS"
        is FxTarget.Master -> "MASTER BUS"
    }

    val activeSlots: List<DawFxPlugin?> = remember(activeFxTarget, tracks, buses, masterFx.masterPlugins) {
        when (activeFxTarget) {
            is FxTarget.Track -> tracks.firstOrNull { it.id == activeFxTarget.id }?.fxSlotsArray() ?: List(10) { null }
            is FxTarget.Bus -> buses.firstOrNull { it.id == activeFxTarget.id }?.fxSlotsArray() ?: List(10) { null }
            is FxTarget.Master -> masterFx.masterSlotsArray()
        }
    }

    val filledIndices = remember(activeSlots) { activeSlots.mapIndexedNotNull { idx, p -> if (p != null) idx else null } }
    val activeFsPlugin = remember(activeSlots, fullscreenPluginId) {
        fullscreenPluginId?.let { id -> activeSlots.firstOrNull { it?.id == id } }
    }
    val activeFsSlotIdx = activeSlots.indexOfFirst { it != null && it.id == activeFsPlugin?.id }.takeIf { it >= 0 }

    BackHandler(enabled = activeOverlay == DawScreenOverlay.TIMELINE) {
        when {
            pickerSlotIndex != null -> pickerSlotIndex = null
            showExportDialog -> showExportDialog = false
            showProjectsDialog -> showProjectsDialog = false
            auxFullscreen != AuxFullscreen.NONE -> auxFullscreen = AuxFullscreen.NONE
            activeFsPlugin != null -> fullscreenPluginId = null
            bottomPanel != DawBottomPanel.NONE -> daw.setBottomPanel(DawBottomPanel.NONE)
            else -> onExitDaw()
        }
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

    // Keep full-screen Custom Mastering screen accessible via MASTER button
    if (activeOverlay == DawScreenOverlay.MASTERING) {
        DawMasteringScreen(daw = daw)
        return
    }
    if (activeOverlay == DawScreenOverlay.PLUGINS) {
        DawPluginsScreen(daw = daw)
        return
    }
    if (activeOverlay == DawScreenOverlay.MIXER) {
        DawMixerScreen(daw = daw)
        return
    }

    val selectedClip = daw.findSelectedClip()?.second

    Box(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            // 1. Brushed-Silver Top Transport Console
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
                projectName = projectName,
                autoSaveLabel = autoSaveLabel,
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
                onExportWav = { showExportDialog = true },
                onExportShareMp3 = { daw.bounceMixdown(ExportFormat.MP3, shareAfter = true) },
                onOpenExport = { showExportDialog = true },
                onOpenProjects = {
                    scope.launch {
                        savedProjects = withContext(Dispatchers.IO) { DawProjectStore.listProjects(context) }
                        showProjectsDialog = true
                    }
                },
                onNewSession = {
                    daw.resetEmptySession()
                    daw.setProjectMeta(null, "Untitled Project")
                    daw.setAutoSaveStatus("New")
                },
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

            // 2. Always-Mounted Multitrack Arranger (ZERO lag when opening/closing Mixer or FX!)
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
                onOpenTrackFx = { id ->
                    daw.selectTrack(id)
                    fxTarget = FxTarget.Track(id)
                    daw.setBottomPanel(DawBottomPanel.FX)
                },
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

            // 3. Brushed-Silver Quick Clip Action Strip (when a clip is selected & no panel open)
            AnimatedVisibility(
                visible = selectedClip != null && bottomPanel == DawBottomPanel.NONE,
                enter = expandVertically(),
                exit = shrinkVertically()
            ) {
                if (selectedClip != null) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Brush.verticalGradient(listOf(Color(0xFFE5E9EF), Color(0xFFBFC6D0))))
                            .border(0.8.dp, Color(0xFF6B7280))
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 8.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Text(
                            text = selectedClip.name.take(16).uppercase(),
                            fontFamily = MonoFontFamily,
                            fontSize = 8.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF14181F),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(end = 4.dp)
                        )
                        QuickStripKey("SPLIT", Color(0xFF0A6ED1), Color.White) { daw.splitSelectedOrAtTime(positionMs) }
                        QuickStripKey("CUT", Color(0xFFE5A414), Color(0xFF11151B)) { daw.cutSelectedClip() }
                        QuickStripKey("DUP", Color(0xFFE2E6EC), Color(0xFF14181F)) { daw.duplicateSelectedClip() }
                        QuickStripKey("A-TRIM", Color(0xFF0284C7), Color.White) { daw.trimSilenceSelectedClip() }
                        QuickStripKey(if (selectedClip.muted) "UNMUTE" else "MUTE", Color(0xFFD97706), Color.White) { daw.toggleSelectedClipMute() }
                        QuickStripKey("DEL", Color(0xFFDC2626), Color.White) { daw.deleteSelectedClip() }
                        QuickStripKey(if (snapEnabled) "SNAP ON" else "SNAP OFF", if (snapEnabled) Color(0xFF16A34A) else Color(0xFF334155), Color.White) { daw.toggleSnap() }
                        QuickStripKey("HOME", Color(0xFF0A66C2), Color.White, onExitDaw)
                    }
                }
            }

            // 4. Slide-Up Brushed-Silver Console Mixer (ZERO lag, keeps timeline mounted!)
            AnimatedVisibility(
                visible = bottomPanel == DawBottomPanel.MIXER,
                enter = slideInVertically { it } + fadeIn(),
                exit = slideOutVertically { it } + fadeOut()
            ) {
                SlideUpMixerPanel(
                    tracks = tracks,
                    buses = buses,
                    masterGainDb = masterGainDb,
                    masterFx = masterFx,
                    meters = meters,
                    onTrackGain = { id, db -> daw.updateTrack(id) { it.copy(gainDb = db) } },
                    onTrackPan = { id, p -> daw.updateTrack(id) { it.copy(pan = p) } },
                    onRevSend = { id, v -> daw.updateTrack(id) { it.copy(reverbSend = v) } },
                    onDlySend = { id, v -> daw.updateTrack(id) { it.copy(delaySend = v) } },
                    onToggleMute = { id -> daw.updateTrack(id) { it.copy(muted = !it.muted) } },
                    onToggleSolo = { id -> daw.updateTrack(id) { it.copy(solo = !it.solo) } },
                    onToggleArm = { id -> daw.toggleTrackArm(id) },
                    onOpenTrackFx = { id ->
                        daw.selectTrack(id)
                        fxTarget = FxTarget.Track(id)
                        daw.setBottomPanel(DawBottomPanel.FX)
                    },
                    onAddTrack = { daw.addEmptyTrack() },
                    onAddBus = { daw.addBus() },
                    onBusGain = { bId, db -> daw.updateBus(bId) { it.copy(gainDb = db) } },
                    onOpenBusFx = { bId ->
                        daw.selectBus(bId)
                        fxTarget = FxTarget.Bus(bId)
                        daw.setBottomPanel(DawBottomPanel.FX)
                    },
                    onRemoveBus = { bId -> daw.removeBus(bId) },
                    onOpenAuxVerb = { auxFullscreen = AuxFullscreen.VERB },
                    onOpenAuxDelay = { auxFullscreen = AuxFullscreen.DELAY },
                    onOpenMasterFx = {
                        fxTarget = FxTarget.Master
                        daw.setBottomPanel(DawBottomPanel.FX)
                    },
                    onMasterGain = { db -> daw.setMasterGainDb(db) },
                    onClose = { daw.setBottomPanel(DawBottomPanel.NONE) },
                    nativeBadge = nativeStatus.badgeLabel,
                    nativeXruns = nativeStatus.xrunCount
                )
            }

            // 5. Slide-Up 10-Slot Wired FX Rack (Empty slot -> Picker; Filled/Selected -> Full-Screen!)
            AnimatedVisibility(
                visible = bottomPanel == DawBottomPanel.FX,
                enter = slideInVertically { it } + fadeIn(),
                exit = slideOutVertically { it } + fadeOut()
            ) {
                SlideUpFxRackPanel(
                    targetLabel = activeTargetLabel,
                    slots = activeSlots,
                    tracks = tracks,
                    buses = buses,
                    selectedTrackId = (activeFxTarget as? FxTarget.Track)?.id,
                    selectedBusId = (activeFxTarget as? FxTarget.Bus)?.id,
                    editingMaster = activeFxTarget is FxTarget.Master,
                    onSelectTrack = { id ->
                        daw.selectTrack(id)
                        fxTarget = FxTarget.Track(id)
                    },
                    onSelectBus = { id ->
                        daw.selectBus(id)
                        fxTarget = FxTarget.Bus(id)
                    },
                    onSelectMaster = { fxTarget = FxTarget.Master },
                    onApplyPreset = (activeFxTarget as? FxTarget.Track)?.let { tTarget ->
                        { preset -> daw.applyVocalChainPreset(tTarget.id, preset) }
                    },
                    onClearAll = {
                        when (val t = activeFxTarget) {
                            is FxTarget.Track -> daw.clearTrackPlugins(t.id)
                            is FxTarget.Bus -> daw.clearBusPlugins(t.id)
                            is FxTarget.Master -> daw.clearMasterPlugins()
                        }
                    },
                    onSlotClick = { idx, plugin ->
                        if (plugin == null) {
                            pickerSlotIndex = idx
                        } else {
                            fullscreenPluginId = plugin.id
                        }
                    },
                    onClose = { daw.setBottomPanel(DawBottomPanel.NONE) }
                )
            }

            // 6. Slim Clip Edit Drawer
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

            // 7. Brushed-Silver Docked Bottom Toolbar (MIXER & FX slide up seamlessly!)
            AemBottomToolbar(
                toolMode = toolMode,
                bottomPanel = bottomPanel,
                snapEnabled = snapEnabled,
                onSelectTool = { mode -> daw.setToolMode(mode) },
                onTogglePanel = { panel -> daw.togglePanel(panel) },
                onOpenMixer = { daw.togglePanel(DawBottomPanel.MIXER) },
                onOpenFx = {
                    if (fxTarget == null) {
                        val firstId = selectedTrackId ?: tracks.firstOrNull()?.id
                        fxTarget = if (firstId != null) FxTarget.Track(firstId) else FxTarget.Master
                    }
                    daw.togglePanel(DawBottomPanel.FX)
                },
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

        // ZERO-SCROLL FULL-SCREEN PLUGIN OVERLAY (for Track, Bus, or Master slots)
        if (activeFsPlugin != null) {
            DawFullscreenPluginOverlay(
                backLabel = "SLOTS",
                ownerLabel = activeTargetLabel,
                slotIndex = activeFsSlotIdx,
                plugin = activeFsPlugin,
                canPrevNext = filledIndices.size > 1,
                isPlaying = isPlaying,
                positionMs = positionMs,
                onBack = { fullscreenPluginId = null },
                onPrev = {
                    val idx = activeFsSlotIdx ?: return@DawFullscreenPluginOverlay
                    val pos = filledIndices.indexOf(idx).coerceAtLeast(0)
                    val prevIdx = filledIndices[(pos - 1 + filledIndices.size) % filledIndices.size]
                    fullscreenPluginId = activeSlots[prevIdx]?.id
                },
                onNext = {
                    val idx = activeFsSlotIdx ?: return@DawFullscreenPluginOverlay
                    val pos = filledIndices.indexOf(idx).coerceAtLeast(0)
                    val nextIdx = filledIndices[(pos + 1) % filledIndices.size]
                    fullscreenPluginId = activeSlots[nextIdx]?.id
                },
                onToggleEnabled = {
                    when (val t = activeFxTarget) {
                        is FxTarget.Track -> daw.togglePluginEnabled(t.id, activeFsPlugin.id)
                        is FxTarget.Bus -> daw.toggleBusPluginEnabled(t.id, activeFsPlugin.id)
                        is FxTarget.Master -> daw.toggleMasterPluginEnabled(activeFsPlugin.id)
                    }
                },
                onChangePlugin = { if (activeFsSlotIdx != null) pickerSlotIndex = activeFsSlotIdx },
                onRemovePlugin = {
                    when (val t = activeFxTarget) {
                        is FxTarget.Track -> daw.removePluginFromTrack(t.id, activeFsPlugin.id)
                        is FxTarget.Bus -> daw.removePluginFromBus(t.id, activeFsPlugin.id)
                        is FxTarget.Master -> daw.removePluginFromMaster(activeFsPlugin.id)
                    }
                    fullscreenPluginId = null
                },
                onTogglePlay = { daw.engine.togglePlay() },
                onStop = { daw.engine.stop() }
            )
        }

        // ZERO-SCROLL FULL-SCREEN AUX REV (Vintage Verb) / AUX DLY (H-Delay) OVERLAY
        if (auxFullscreen != AuxFullscreen.NONE) {
            val isVerb = auxFullscreen == AuxFullscreen.VERB
            DawFullscreenPluginOverlay(
                backLabel = "MIXER",
                ownerLabel = if (isVerb) "AUX REV" else "AUX DLY",
                slotIndex = null,
                plugin = null,
                auxType = if (isVerb) DawPluginType.KOBIR_VINTAGE_VERB else DawPluginType.KOBIR_H_DELAY,
                canPrevNext = false,
                isPlaying = isPlaying,
                positionMs = positionMs,
                onBack = { auxFullscreen = AuxFullscreen.NONE },
                onPrev = {},
                onNext = {},
                onToggleEnabled = {},
                onChangePlugin = {},
                onRemovePlugin = {},
                onTogglePlay = { daw.engine.togglePlay() },
                onStop = { daw.engine.stop() }
            )
        }
    }

    // Plugin Picker Dialog -> Inserts plugin & immediately opens it FULL-SCREEN!
    val targetSlot = pickerSlotIndex
    if (targetSlot != null) {
        AePluginPickerDialog(
            slotIndex = targetSlot,
            lastUsed = lastUsed,
            targetLabel = "$activeTargetLabel • Slot ${targetSlot + 1}",
            onSelect = { type ->
                when (val t = activeFxTarget) {
                    is FxTarget.Track -> {
                        daw.addPluginToTrackSlot(t.id, targetSlot, type, openFace = true)
                        fullscreenPluginId = daw.focusedPluginId.value
                    }
                    is FxTarget.Bus -> {
                        daw.addPluginToBusSlot(t.id, targetSlot, type, openFace = true)
                        fullscreenPluginId = daw.focusedPluginId.value
                    }
                    is FxTarget.Master -> {
                        daw.addPluginToMasterSlot(targetSlot, type, openFace = true)
                        fullscreenPluginId = daw.focusedPluginId.value
                    }
                }
                pickerSlotIndex = null
            },
            onDismiss = { pickerSlotIndex = null }
        )
    }

    // Dedicated Export / Render Window
    if (showExportDialog) {
        DawExportDialog(
            defaultTitle = projectName,
            trackCount = tracks.size,
            durationMs = totalDurationMs,
            isExporting = isExporting,
            exportProgress = exportProgress,
            onExportMaster = { title, settings, shareAfter ->
                daw.bounceMixdownCustom(title, settings, shareAfter) {
                    if (it != null) showExportDialog = false
                }
            },
            onExportStems = {
                daw.exportStems()
                showExportDialog = false
            },
            onDismiss = { showExportDialog = false }
        )
    }

    // Projects Save / Save As / Open / Delete / Auto-Save Dialog
    if (showProjectsDialog) {
        DawProjectsDialog(
            currentProjectId = projectId,
            currentProjectName = projectName,
            autoSaveLabel = autoSaveLabel,
            projects = savedProjects,
            onSave = { name ->
                scope.launch {
                    runCatching { performSave(projectId, name, isAuto = false) }
                        .onSuccess {
                            savedProjects = withContext(Dispatchers.IO) { DawProjectStore.listProjects(context) }
                            viewModel.showMessage("Saved \"$name\"")
                        }
                        .onFailure { viewModel.showMessage("Save failed: ${it.localizedMessage}") }
                }
            },
            onSaveAsNew = { name ->
                scope.launch {
                    runCatching { performSave(null, name, isAuto = false) }
                        .onSuccess {
                            savedProjects = withContext(Dispatchers.IO) { DawProjectStore.listProjects(context) }
                            viewModel.showMessage("Saved new project \"$name\"")
                        }
                        .onFailure { viewModel.showMessage("Save failed: ${it.localizedMessage}") }
                }
            },
            onOpen = { summary ->
                scope.launch {
                    val loaded = withContext(Dispatchers.IO) { DawProjectStore.loadProject(context, summary.id) }
                    if (loaded != null) {
                        daw.restoreProjectState(
                            id = loaded.id,
                            name = loaded.name,
                            tracks = loaded.tracks,
                            buses = loaded.buses,
                            masterGainDb = loaded.masterGainDb,
                            masterFx = loaded.masterFx,
                            bpm = loaded.bpm,
                            loopStartMs = loaded.loopStartMs,
                            loopEndMs = loaded.loopEndMs,
                            loopEnabled = loaded.loopEnabled,
                            nextIds = loaded.nextIds
                        )
                        daw.setAutoSaveStatus("Loaded")
                        viewModel.showMessage("Opened \"${loaded.name}\"")
                        showProjectsDialog = false
                    } else {
                        viewModel.showMessage("Failed to load project")
                    }
                }
            },
            onDelete = { summary ->
                scope.launch {
                    withContext(Dispatchers.IO) { DawProjectStore.deleteProject(context, summary.id) }
                    savedProjects = withContext(Dispatchers.IO) { DawProjectStore.listProjects(context) }
                    if (projectId == summary.id) daw.setProjectMeta(null, "Untitled Project")
                    viewModel.showMessage("Deleted \"${summary.name}\"")
                }
            },
            onNewSession = {
                daw.resetEmptySession()
                daw.setProjectMeta(null, "Untitled Project")
                daw.setAutoSaveStatus("New")
                showProjectsDialog = false
            },
            onDismiss = { showProjectsDialog = false }
        )
    }

    // Track Options Modal Dialog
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
            onOpenFx = {
                daw.selectTrack(mTrack.id)
                fxTarget = FxTarget.Track(mTrack.id)
                daw.setBottomPanel(DawBottomPanel.FX)
            },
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

@Composable
private fun QuickStripKey(
    label: String,
    bgColor: Color,
    textColor: Color,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(4.dp))
            .background(bgColor)
            .border(0.8.dp, Color.Black.copy(alpha = 0.28f), RoundedCornerShape(4.dp))
            .clickable(onClick = onClick)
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
