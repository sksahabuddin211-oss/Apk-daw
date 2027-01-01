package com.example.ui

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.example.audio.AudioEditorEngine
import com.example.audio.AudioFileDecoder
import com.example.audio.AudioFormatConfig
import com.example.audio.AudioRecorderEngine
import com.example.audio.AutomationPoint
import com.example.audio.BitDepth
import com.example.audio.BpmKeyDetector
import com.example.audio.ChannelMode
import com.example.audio.DetectedTempoKey
import com.example.audio.DawBottomPanel
import com.example.audio.DawBus
import com.example.audio.DawClip
import com.example.audio.DawFxPlugin
import com.example.audio.DawLatencyMode
import com.example.audio.DawMasterFx
import com.example.audio.DawPluginType
import com.example.audio.DawScreenOverlay
import com.example.audio.DawToolMode
import com.example.audio.DawTrack
import com.example.audio.DawTrackFx
import com.example.audio.ExportFormat
import com.example.audio.ExportManager
import com.example.audio.ExportSettings
import com.example.audio.MAX_CUSTOM_BUSES
import com.example.audio.MAX_FX_SLOTS
import com.example.audio.MultitrackDawEngine
import com.example.audio.VocalChainPreset
import com.example.audio.WavCodec
import com.example.audio.WavData
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.max

/**
 * Full Audio Evolution Mobile Studio style Multitrack Session Controller.
 * Manages parallel audio tracks, drag-to-move/edge-trim non-destructive clips,
 * live overdub recording straight onto any armed track, 9-plugin FX insert racks,
 * Master Bus EQ/Comp/Reverb Return, automation curves, undo/redo, loop range,
 * metronome click, and WAV/MP3 stereo bounce export.
 */
class MultitrackDawController(
    private val appContext: Context,
    private val scope: CoroutineScope,
    private val recorder: AudioRecorderEngine,
    private val onToast: (String) -> Unit,
    private val onSaveMasterTake: (title: String, file: File, wav: WavData) -> Unit
) {
    val engine = MultitrackDawEngine(48000)

    private val _tracks = MutableStateFlow<List<DawTrack>>(emptyList())
    val tracks: StateFlow<List<DawTrack>> = _tracks.asStateFlow()

    private val _buses = MutableStateFlow<List<DawBus>>(emptyList())
    val buses: StateFlow<List<DawBus>> = _buses.asStateFlow()

    private val _selectedBusId = MutableStateFlow<Int?>(null)
    val selectedBusId: StateFlow<Int?> = _selectedBusId.asStateFlow()

    private val _selectedTrackId = MutableStateFlow<Int?>(null)
    val selectedTrackId: StateFlow<Int?> = _selectedTrackId.asStateFlow()

    private val _selectedClipId = MutableStateFlow<Int?>(null)
    val selectedClipId: StateFlow<Int?> = _selectedClipId.asStateFlow()

    private val _toolMode = MutableStateFlow(DawToolMode.MOVE)
    val toolMode: StateFlow<DawToolMode> = _toolMode.asStateFlow()

    private val _bottomPanel = MutableStateFlow(DawBottomPanel.NONE)
    val bottomPanel: StateFlow<DawBottomPanel> = _bottomPanel.asStateFlow()

    private val _activeOverlay = MutableStateFlow(DawScreenOverlay.TIMELINE)
    val activeOverlay: StateFlow<DawScreenOverlay> = _activeOverlay.asStateFlow()

    private val _focusedPluginId = MutableStateFlow<Int?>(null)
    val focusedPluginId: StateFlow<Int?> = _focusedPluginId.asStateFlow()

    private val _masterGainDb = MutableStateFlow(0f)
    val masterGainDb: StateFlow<Float> = _masterGainDb.asStateFlow()

    private val _masterFx = MutableStateFlow(DawMasterFx())
    val masterFx: StateFlow<DawMasterFx> = _masterFx.asStateFlow()

    private val _bpm = MutableStateFlow(120f)
    val bpm: StateFlow<Float> = _bpm.asStateFlow()

    private val _metronomeEnabled = MutableStateFlow(false)
    val metronomeEnabled: StateFlow<Boolean> = _metronomeEnabled.asStateFlow()

    private val _detectedKey = MutableStateFlow<DetectedTempoKey?>(null)
    val detectedKey: StateFlow<DetectedTempoKey?> = _detectedKey.asStateFlow()

    private val _countInEnabled = MutableStateFlow(false)
    val countInEnabled: StateFlow<Boolean> = _countInEnabled.asStateFlow()

    private val _countInBeat = MutableStateFlow(0)
    val countInBeat: StateFlow<Int> = _countInBeat.asStateFlow()

    private val _loopEnabled = MutableStateFlow(false)
    val loopEnabled: StateFlow<Boolean> = _loopEnabled.asStateFlow()

    private val _loopStartMs = MutableStateFlow(0L)
    val loopStartMs: StateFlow<Long> = _loopStartMs.asStateFlow()

    private val _loopEndMs = MutableStateFlow(8000L)
    val loopEndMs: StateFlow<Long> = _loopEndMs.asStateFlow()

    private val _zoomPxPerSec = MutableStateFlow(64f)
    val zoomPxPerSec: StateFlow<Float> = _zoomPxPerSec.asStateFlow()

    private val _snapEnabled = MutableStateFlow(true)
    val snapEnabled: StateFlow<Boolean> = _snapEnabled.asStateFlow()

    private val _isOverdubRecording = MutableStateFlow(false)
    val isOverdubRecording: StateFlow<Boolean> = _isOverdubRecording.asStateFlow()

    private val _isExporting = MutableStateFlow(false)
    val isExporting: StateFlow<Boolean> = _isExporting.asStateFlow()

    private val _exportProgress = MutableStateFlow(0f)
    val exportProgress: StateFlow<Float> = _exportProgress.asStateFlow()

    private val _currentProjectId = MutableStateFlow<String?>(null)
    val currentProjectId: StateFlow<String?> = _currentProjectId.asStateFlow()

    private val _currentProjectName = MutableStateFlow("Untitled Project")
    val currentProjectName: StateFlow<String> = _currentProjectName.asStateFlow()

    private val _lastAutoSaveLabel = MutableStateFlow("Ready")
    val lastAutoSaveLabel: StateFlow<String> = _lastAutoSaveLabel.asStateFlow()

    private val _saveRevision = MutableStateFlow(0L)
    val saveRevision: StateFlow<Long> = _saveRevision.asStateFlow()

    private val _isAutoMastering = MutableStateFlow(false)
    val isAutoMastering: StateFlow<Boolean> = _isAutoMastering.asStateFlow()

    private fun markDirty() {
        _saveRevision.value = _saveRevision.value + 1L
    }

    fun setProjectMeta(id: String?, name: String) {
        _currentProjectId.value = id
        _currentProjectName.value = name.trim().ifEmpty { "Untitled Project" }
    }

    fun setAutoSaveStatus(label: String) {
        _lastAutoSaveLabel.value = label
    }

    fun peekNextIds(): IntArray = intArrayOf(nextTrackId, nextBusId, nextClipId, nextPluginId)

    fun restoreProjectState(
        id: String,
        name: String,
        tracks: List<DawTrack>,
        buses: List<DawBus>,
        masterGainDb: Float,
        masterFx: DawMasterFx,
        bpm: Float,
        loopStartMs: Long,
        loopEndMs: Long,
        loopEnabled: Boolean,
        nextIds: IntArray
    ) {
        engine.stop()
        hasSeededOnce = true
        _currentProjectId.value = id
        _currentProjectName.value = name
        if (nextIds.size >= 4) {
            nextTrackId = max(nextIds[0], (tracks.maxOfOrNull { it.id } ?: 0) + 1)
            nextBusId = max(nextIds[1], (buses.maxOfOrNull { it.id } ?: 0) + 1)
            nextClipId = max(nextIds[2], (tracks.flatMap { it.clips }.maxOfOrNull { it.id } ?: 0) + 1)
            val maxPlugin = max(
                tracks.flatMap { it.fxPlugins }.maxOfOrNull { it.id } ?: 0,
                max(
                    buses.flatMap { it.fxPlugins }.maxOfOrNull { it.id } ?: 0,
                    masterFx.masterPlugins.maxOfOrNull { it.id } ?: 0
                )
            )
            nextPluginId = max(nextIds[3], maxPlugin + 1)
        }
        _buses.value = buses
        engine.updateBuses(buses)
        _tracks.value = tracks
        engine.updateTracks(tracks)
        _masterGainDb.value = masterGainDb
        engine.setMasterGainDb(masterGainDb)
        _masterFx.value = masterFx
        engine.setMasterFx(masterFx)
        _bpm.value = bpm
        engine.setBpm(bpm)
        _loopStartMs.value = loopStartMs
        _loopEndMs.value = loopEndMs
        _loopEnabled.value = loopEnabled
        engine.setLoopRange(loopStartMs, loopEndMs, loopEnabled)
        _selectedTrackId.value = tracks.firstOrNull()?.id
        _selectedClipId.value = tracks.firstOrNull()?.clips?.firstOrNull()?.id
        undoStack.clear(); redoStack.clear()
        _undoCount.value = 0; _redoCount.value = 0
    }

    private val _clipboard = MutableStateFlow<DawClip?>(null)
    val clipboard: StateFlow<DawClip?> = _clipboard.asStateFlow()

    private val _undoCount = MutableStateFlow(0)
    val undoCount: StateFlow<Int> = _undoCount.asStateFlow()

    private val _redoCount = MutableStateFlow(0)
    val redoCount: StateFlow<Int> = _redoCount.asStateFlow()

    private val _lastUsedPlugins = MutableStateFlow<List<DawPluginType>>(
        listOf(
            DawPluginType.KOBIR_PRO_Q,
            DawPluginType.KOBIR_PRO_DS,
            DawPluginType.KOBIR_CLARITY_AI,
            DawPluginType.KOBIR_TUBE_CL1B,
            DawPluginType.KOBIR_FRESH_AIR,
            DawPluginType.KOBIR_VINTAGE_VERB,
            DawPluginType.KOBIR_H_DELAY,
            DawPluginType.KOBIR_MASTER_LEVEL
        )
    )
    val lastUsedPlugins: StateFlow<List<DawPluginType>> = _lastUsedPlugins.asStateFlow()

    private val undoStack = ArrayDeque<List<DawTrack>>()
    private val redoStack = ArrayDeque<List<DawTrack>>()
    private var nextTrackId = 1
    private var nextBusId = 1
    private var nextClipId = 1
    private var nextPluginId = 1
    private var hasSeededOnce = false
    private var recordingTargetTrackId: Int? = null
    private var recordingStartMs: Long = 0L
    private val tapTimestamps = ArrayDeque<Long>()

    /**
     * Auto-populates session ONCE ONLY when real audio exists in the workspace.
     * Never forces 2 empty phantom tracks when the workspace is empty or after user deletes tracks!
     */
    fun seedFromWorkspaceIfEmpty(vocalWav: WavData?, vocalTitle: String?, musicWav: WavData?, musicTitle: String?) {
        if (hasSeededOnce || _tracks.value.isNotEmpty()) return
        if (vocalWav == null && musicWav == null) return
        hasSeededOnce = true
        loadWorkspaceTracks(vocalWav, vocalTitle, musicWav, musicTitle, notify = false)
    }

    fun loadWorkspaceTracks(
        vocalWav: WavData?,
        vocalTitle: String?,
        musicWav: WavData?,
        musicTitle: String?,
        notify: Boolean = true
    ) {
        if (vocalWav == null && musicWav == null) {
            if (notify) onToast("No active vocal or music loaded yet")
            return
        }
        val added = mutableListOf<DawTrack>()
        var firstTrackId: Int? = null
        var firstClipId: Int? = null
        if (vocalWav != null) {
            val tId = nextTrackId++
            val cId = nextClipId++
            val clip = DawClip(
                id = cId,
                name = vocalTitle ?: "Lead Vocal",
                wav = vocalWav,
                peaks = AudioEditorEngine.extractChannelPeaks(vocalWav, 0, 900),
                colorIndex = 0
            )
            added.add(DawTrack(id = tId, name = "Vocal 1", colorIndex = 0, clips = listOf(clip)))
            firstTrackId = tId
            firstClipId = cId
        }
        if (musicWav != null) {
            val tId = nextTrackId++
            val cId = nextClipId++
            val clip = DawClip(
                id = cId,
                name = musicTitle ?: "Music Beat",
                wav = musicWav,
                peaks = AudioEditorEngine.extractChannelPeaks(musicWav, 0, 900),
                colorIndex = 1
            )
            added.add(DawTrack(id = tId, name = "Music", colorIndex = 1, gainDb = -3f, clips = listOf(clip)))
            if (firstTrackId == null) {
                firstTrackId = tId
                firstClipId = cId
            }
        }
        hasSeededOnce = true
        commitTracks(_tracks.value + added, recordUndo = _tracks.value.isNotEmpty())
        _selectedTrackId.value = firstTrackId
        _selectedClipId.value = firstClipId
        val endMs = _tracks.value.flatMap { it.clips }.maxOfOrNull { it.endMs } ?: 8000L
        _loopEndMs.value = endMs.coerceAtLeast(4000L)
        engine.setLoopRange(_loopStartMs.value, _loopEndMs.value, _loopEnabled.value)
        if (notify) onToast("Loaded ${added.size} workspace track(s)")
    }

    fun resetEmptySession() {
        engine.stop()
        hasSeededOnce = true
        commitTracks(emptyList(), recordUndo = _tracks.value.isNotEmpty())
        _selectedTrackId.value = null
        _selectedClipId.value = null
        _loopStartMs.value = 0L
        _loopEndMs.value = 8000L
        engine.setLoopRange(0L, 8000L, _loopEnabled.value)
        onToast("New empty DAW session")
    }

    fun replaceOrLoadVocalIntoFirstTrack(wav: WavData, title: String) {
        val list = _tracks.value.toMutableList()
        if (list.isEmpty()) {
            seedFromWorkspaceIfEmpty(wav, title, null, null)
            return
        }
        scope.launch {
            val peaks = withContext(Dispatchers.Default) { AudioEditorEngine.extractChannelPeaks(wav, 0, 900) }
            val cId = nextClipId++
            val clip = DawClip(id = cId, name = title, wav = wav, peaks = peaks, colorIndex = list.first().colorIndex)
            list[0] = list[0].copy(clips = listOf(clip))
            _selectedTrackId.value = list[0].id
            _selectedClipId.value = cId
            commitTracks(list, recordUndo = false)
        }
    }

    private fun pushUndo() {
        undoStack.addLast(_tracks.value)
        if (undoStack.size > 18) undoStack.removeFirst()
        redoStack.clear()
        _undoCount.value = undoStack.size
        _redoCount.value = 0
    }

    private fun commitTracks(next: List<DawTrack>, recordUndo: Boolean = true) {
        if (recordUndo) pushUndo()
        _tracks.value = next
        engine.updateTracks(next)
        markDirty()
    }

    fun undo() {
        if (undoStack.isEmpty()) return
        redoStack.addLast(_tracks.value)
        val prev = undoStack.removeLast()
        _tracks.value = prev
        engine.updateTracks(prev)
        _undoCount.value = undoStack.size
        _redoCount.value = redoStack.size
    }

    fun redo() {
        if (redoStack.isEmpty()) return
        undoStack.addLast(_tracks.value)
        val next = redoStack.removeLast()
        _tracks.value = next
        engine.updateTracks(next)
        _undoCount.value = undoStack.size
        _redoCount.value = redoStack.size
    }

    fun setToolMode(mode: DawToolMode) { _toolMode.value = mode }

    fun togglePanel(panel: DawBottomPanel) {
        _bottomPanel.value = if (_bottomPanel.value == panel) DawBottomPanel.NONE else panel
    }

    fun setBottomPanel(panel: DawBottomPanel) { _bottomPanel.value = panel }

    fun setMasterGainDb(db: Float) {
        val safe = db.coerceIn(-24f, 6f)
        _masterGainDb.value = safe
        engine.setMasterGainDb(safe)
        markDirty()
    }

    fun setMasterFx(transform: (DawMasterFx) -> DawMasterFx) {
        val next = transform(_masterFx.value)
        _masterFx.value = next
        engine.setMasterFx(next)
        markDirty()
    }

    fun setBpm(bpm: Float) {
        val safe = bpm.coerceIn(50f, 220f)
        _bpm.value = safe
        engine.setBpm(safe)
        markDirty()
    }

    fun tapTempo() {
        val now = System.currentTimeMillis()
        if (tapTimestamps.isNotEmpty() && now - tapTimestamps.last() > 2200L) {
            tapTimestamps.clear()
        }
        tapTimestamps.addLast(now)
        if (tapTimestamps.size > 6) tapTimestamps.removeFirst()
        if (tapTimestamps.size >= 2) {
            val diffs = tapTimestamps.zipWithNext { a, b -> b - a }
            val avgMs = diffs.average()
            if (avgMs > 250.0) {
                setBpm((60000.0 / avgMs).toFloat())
            }
        }
    }

    fun toggleMetronome() {
        val next = !_metronomeEnabled.value
        _metronomeEnabled.value = next
        engine.setMetronomeEnabled(next)
        onToast(if (next) "Metronome ON (${_bpm.value.toInt()} BPM)" else "Metronome OFF")
    }

    fun toggleCountIn() {
        val next = !_countInEnabled.value
        _countInEnabled.value = next
        onToast(if (next) "Count-In 4 Beats ON" else "Count-In OFF")
    }

    fun toggleMonoCheck() {
        val next = !_masterFx.value.monoCheck
        setMasterFx { it.copy(monoCheck = next) }
        onToast(if (next) "MONO Check ON" else "STEREO Output")
    }

    fun toggleTrackSidechainTarget(trackId: Int) {
        val next = _tracks.value.map {
            if (it.id == trackId) it.copy(sidechainDuckTarget = !it.sidechainDuckTarget) else it
        }
        commitTracks(next)
        val marked = next.firstOrNull { it.id == trackId }?.sidechainDuckTarget == true
        onToast(if (marked) "Smooth Ducking Target ON" else "Smooth Ducking Target OFF")
    }

    // --- Custom Reverb Aux Bus (load ANY reverb + ANY plugin chain!) ---
    fun addAuxReverbPlugin(type: DawPluginType, slotIndex: Int = -1): DawFxPlugin? {
        val current = _masterFx.value.auxReverbPlugins
        if (current.size >= MAX_FX_SLOTS) {
            onToast("Reverb Bus slots full ($MAX_FX_SLOTS max)")
            return null
        }
        val used = current.map { it.slotIndex }.toSet()
        val chosenSlot = if (slotIndex in 0 until MAX_FX_SLOTS && slotIndex !in used) {
            slotIndex
        } else {
            (0 until MAX_FX_SLOTS).firstOrNull { it !in used } ?: current.size
        }
        val p = DawFxPlugin(id = nextPluginId++, type = type, enabled = true, slotIndex = chosenSlot, mix = 1.0f)
        setMasterFx { it.copy(auxReverbPlugins = it.auxReverbPlugins + p) }
        onToast("Added ${type.displayName} to Reverb Bus")
        return p
    }

    fun removeAuxReverbPlugin(pluginId: Int) {
        setMasterFx { it.copy(auxReverbPlugins = it.auxReverbPlugins.filterNot { p -> p.id == pluginId }) }
    }

    fun toggleAuxReverbPlugin(pluginId: Int) {
        setMasterFx {
            it.copy(auxReverbPlugins = it.auxReverbPlugins.map { p ->
                if (p.id == pluginId) p.copy(enabled = !p.enabled) else p
            })
        }
    }

    fun enableCustomReverbChainFromBuiltin() {
        if (_masterFx.value.auxReverbPlugins.isNotEmpty()) return
        addAuxReverbPlugin(DawPluginType.KOBIR_VINTAGE_VERB, slotIndex = 0)
    }

    fun toggleLoop() {
        val next = !_loopEnabled.value
        _loopEnabled.value = next
        engine.setLoopRange(_loopStartMs.value, _loopEndMs.value, next)
    }

    fun setLoopRange(startMs: Long, endMs: Long) {
        val s = startMs.coerceAtLeast(0L)
        val e = endMs.coerceAtLeast(s + 500L)
        _loopStartMs.value = s
        _loopEndMs.value = e
        engine.setLoopRange(s, e, _loopEnabled.value)
    }

    fun setLoopInAtPlayhead() {
        val p = engine.positionMs.value
        val end = if (p + 500L > _loopEndMs.value) p + 4000L else _loopEndMs.value
        setLoopRange(p, end)
        onToast("Loop IN: ${formatMs(p)}")
    }

    fun setLoopOutAtPlayhead() {
        val p = engine.positionMs.value
        val start = if (p < _loopStartMs.value + 500L) (p - 4000L).coerceAtLeast(0L) else _loopStartMs.value
        setLoopRange(start, p.coerceAtLeast(start + 500L))
        onToast("Loop OUT: ${formatMs(p)}")
    }

    fun setZoomPxPerSec(pxPerSec: Float) {
        _zoomPxPerSec.value = pxPerSec.coerceIn(20f, 260f)
    }

    fun toggleSnap() { _snapEnabled.value = !_snapEnabled.value }

    fun selectTrack(trackId: Int) { _selectedTrackId.value = trackId }

    fun selectClip(trackId: Int, clipId: Int) {
        _selectedTrackId.value = trackId
        _selectedClipId.value = clipId
    }

    // --- Track Operations (Full DAW Track Management) ---
    fun addEmptyTrack() {
        val id = nextTrackId++
        val colorIdx = (id - 1) % 6
        val track = DawTrack(id = id, name = "Track $id", colorIndex = colorIdx)
        hasSeededOnce = true
        commitTracks(_tracks.value + track)
        _selectedTrackId.value = id
        onToast("Added ${track.name}")
    }

    fun deleteTrack(trackId: Int) {
        val target = _tracks.value.firstOrNull { it.id == trackId } ?: return
        val next = _tracks.value.filterNot { it.id == trackId }
        hasSeededOnce = true
        commitTracks(next)
        if (_selectedTrackId.value == trackId) {
            _selectedTrackId.value = next.firstOrNull()?.id
            _selectedClipId.value = next.firstOrNull()?.clips?.firstOrNull()?.id
        } else if (target.clips.any { it.id == _selectedClipId.value }) {
            _selectedClipId.value = null
        }
        onToast("Deleted \"${target.name}\"")
    }

    fun deleteSelectedTrack() {
        val id = _selectedTrackId.value ?: return
        deleteTrack(id)
    }

    fun renameTrack(trackId: Int, newName: String) {
        val clean = newName.trim().take(20)
        if (clean.isEmpty()) return
        updateTrack(trackId, recordUndo = true) { it.copy(name = clean) }
        onToast("Renamed track to \"$clean\"")
    }

    fun setTrackColor(trackId: Int, colorIndex: Int) {
        val safe = colorIndex.coerceIn(0, 5)
        updateTrack(trackId, recordUndo = true) { t ->
            t.copy(colorIndex = safe, clips = t.clips.map { it.copy(colorIndex = safe) })
        }
    }

    fun duplicateTrack(trackId: Int) {
        val src = _tracks.value.firstOrNull { it.id == trackId } ?: return
        val newTrackId = nextTrackId++
        val copiedClips = src.clips.map { c -> c.copy(id = nextClipId++) }
        val copiedFx = src.fxPlugins.map { p -> p.copy(id = nextPluginId++) }
        val dup = src.copy(
            id = newTrackId,
            name = "${src.name} Dup".take(20),
            recordArmed = false,
            fxPlugins = copiedFx,
            clips = copiedClips
        )
        val idx = _tracks.value.indexOfFirst { it.id == trackId }
        val list = _tracks.value.toMutableList()
        list.add((idx + 1).coerceAtMost(list.size), dup)
        commitTracks(list)
        _selectedTrackId.value = newTrackId
        _selectedClipId.value = copiedClips.firstOrNull()?.id
        onToast("Duplicated \"${src.name}\"")
    }

    fun moveTrackOrder(trackId: Int, delta: Int) {
        val list = _tracks.value.toMutableList()
        val idx = list.indexOfFirst { it.id == trackId }
        if (idx < 0) return
        val target = (idx + delta).coerceIn(0, list.lastIndex)
        if (target == idx) return
        val item = list.removeAt(idx)
        list.add(target, item)
        commitTracks(list)
    }

    fun clearTrackClips(trackId: Int) {
        val target = _tracks.value.firstOrNull { it.id == trackId } ?: return
        updateTrack(trackId, recordUndo = true) { it.copy(clips = emptyList()) }
        if (target.clips.any { it.id == _selectedClipId.value }) _selectedClipId.value = null
        onToast("Cleared clips on \"${target.name}\"")
    }

    // --- Full-Screen DAW Overlay Navigation (Mixer & Plugins Screens) ---
    fun openMixerScreen() {
        _activeOverlay.value = DawScreenOverlay.MIXER
    }

    fun openPluginsScreen(trackId: Int? = null, pluginId: Int? = null) {
        if (trackId != null) _selectedTrackId.value = trackId
        _focusedPluginId.value = pluginId
        _activeOverlay.value = DawScreenOverlay.PLUGINS
    }

    fun openMasteringScreen() {
        _activeOverlay.value = DawScreenOverlay.MASTERING
    }

    fun focusPlugin(pluginId: Int?) {
        _focusedPluginId.value = pluginId
    }

    fun closeOverlay() {
        _focusedPluginId.value = null
        _activeOverlay.value = DawScreenOverlay.TIMELINE
    }

    fun applyMasterPreset(name: String) {
        setMasterFx { cur ->
            when (name) {
                "Spotify -14" -> cur.copy(
                    masterBypass = false, eqEnabled = true, hpfHz = 30f, lowDb = 1.2f, midDb = -0.5f, highDb = 1.6f, airDb = 1.8f,
                    sootheEnabled = true, sootheDepth = 0.34f, compEnabled = true, compThresholdDb = -14f, compRatio = 2.5f, compMakeupDb = 2.0f,
                    tapeEnabled = true, tapeDrive = 0.24f, stereoWidth = 1.15f, limiterDriveDb = 3.5f, limiterCeilingDb = -1.0f,
                    targetLufs = -14.0f, masterPresetName = name
                )
                "YouTube -14" -> cur.copy(
                    masterBypass = false, eqEnabled = true, hpfHz = 35f, lowDb = 0.8f, midDb = 0.4f, highDb = 1.8f, airDb = 2.0f,
                    sootheEnabled = true, sootheDepth = 0.38f, compEnabled = true, compThresholdDb = -15f, compRatio = 3.0f, compMakeupDb = 2.2f,
                    tapeEnabled = false, stereoWidth = 1.10f, limiterDriveDb = 3.2f, limiterCeilingDb = -1.0f,
                    targetLufs = -14.0f, masterPresetName = name
                )
                "Apple -16" -> cur.copy(
                    masterBypass = false, eqEnabled = true, hpfHz = 28f, lowDb = 1.0f, midDb = 0f, highDb = 1.2f, airDb = 1.5f,
                    sootheEnabled = true, sootheDepth = 0.28f, compEnabled = true, compThresholdDb = -12f, compRatio = 2.0f, compMakeupDb = 1.2f,
                    tapeEnabled = true, tapeDrive = 0.28f, stereoWidth = 1.18f, limiterDriveDb = 1.8f, limiterCeilingDb = -1.2f,
                    targetLufs = -16.0f, masterPresetName = name
                )
                "Club -9" -> cur.copy(
                    masterBypass = false, eqEnabled = true, hpfHz = 32f, lowDb = 2.4f, midDb = -0.8f, highDb = 2.0f, airDb = 2.2f,
                    sootheEnabled = true, sootheDepth = 0.42f, compEnabled = true, compThresholdDb = -18f, compRatio = 4.0f, compMakeupDb = 3.8f,
                    tapeEnabled = true, tapeDrive = 0.42f, stereoWidth = 1.24f, limiterDriveDb = 6.5f, limiterCeilingDb = -0.3f,
                    targetLufs = -9.0f, masterPresetName = name
                )
                "Podcast -16" -> cur.copy(
                    masterBypass = false, eqEnabled = true, hpfHz = 80f, lowDb = 1.5f, midDb = 1.2f, highDb = 1.0f, airDb = 1.0f,
                    sootheEnabled = true, sootheDepth = 0.45f, compEnabled = true, compThresholdDb = -18f, compRatio = 3.8f, compMakeupDb = 3.0f,
                    tapeEnabled = false, stereoWidth = 0.90f, limiterDriveDb = 3.0f, limiterCeilingDb = -1.0f,
                    targetLufs = -16.0f, masterPresetName = name
                )
                else -> cur.copy(
                    masterBypass = false, eqEnabled = true, hpfHz = 30f, lowDb = 1.5f, midDb = 0.2f, highDb = 0.8f, airDb = 1.2f,
                    sootheEnabled = true, sootheDepth = 0.26f, compEnabled = true, compThresholdDb = -13f, compRatio = 2.2f, compMakeupDb = 1.8f,
                    tapeEnabled = true, tapeDrive = 0.55f, stereoWidth = 1.08f, limiterDriveDb = 2.8f, limiterCeilingDb = -0.8f,
                    targetLufs = -13.0f, masterPresetName = "Warm Tape"
                )
            }
        }
        onToast("Master preset applied: $name")
    }

    /**
     * Real Auto-Master Analyzer: renders current mixdown without mastering drive,
     * measures true RMS / approximate integrated LUFS, and computes optimal Drive +
     * Glue Comp + EQ + Soothe + Stereo Width to match the chosen streaming target.
     */
    fun runAutoMaster(targetLufs: Float = _masterFx.value.targetLufs) {
        val currentTracks = _tracks.value
        if (currentTracks.none { it.clips.isNotEmpty() }) {
            onToast("Add audio clips to at least one track first")
            return
        }
        if (_isAutoMastering.value) return
        _isAutoMastering.value = true
        scope.launch {
            val result = withContext(Dispatchers.Default) {
                val dryMaster = _masterFx.value.copy(masterBypass = true, limiterDriveDb = 0f, limiterCeilingDb = -0.5f)
                val rendered = MultitrackDawEngine.renderMixdown(
                    tracks = currentTracks,
                    masterGainDb = _masterGainDb.value,
                    targetSampleRate = 48000,
                    masterFx = dryMaster,
                    bpm = _bpm.value,
                    buses = _buses.value
                )
                var sumSq = 0.0
                val samples = rendered.samples
                var peak = 0f
                for (s in samples) {
                    val a = kotlin.math.abs(s)
                    if (a > peak) peak = a
                    sumSq += s * s
                }
                val rms = kotlin.math.sqrt(sumSq / samples.size.coerceAtLeast(1)).toFloat()
                val estLufs = (20f * kotlin.math.log10(max(rms, 1e-4f))) - 0.6f
                val deltaDb = (targetLufs - estLufs).coerceIn(0f, 12f)
                Triple(estLufs, peak, deltaDb)
            }
            val (estLufs, _, deltaDb) = result
            val compThresh = if (estLufs < -20f) -20f else -14f
            val drive = (deltaDb * 0.78f).coerceIn(0.5f, 10.5f)
            setMasterFx { cur ->
                cur.copy(
                    masterBypass = false,
                    eqEnabled = true,
                    hpfHz = 30f,
                    lowDb = 1.2f,
                    midDb = -0.4f,
                    highDb = 1.6f,
                    airDb = 1.8f,
                    sootheEnabled = true,
                    sootheDepth = 0.36f,
                    compEnabled = true,
                    compThresholdDb = compThresh,
                    compRatio = 3.0f,
                    compMakeupDb = (deltaDb * 0.25f).coerceIn(0.5f, 5f),
                    tapeEnabled = true,
                    tapeDrive = 0.26f,
                    stereoWidth = 1.15f,
                    limiterDriveDb = drive,
                    limiterCeilingDb = if (targetLufs >= -10f) -0.3f else -1.0f,
                    targetLufs = targetLufs,
                    masterPresetName = "Auto ${"%.0f".format(targetLufs)} LUFS"
                )
            }
            _isAutoMastering.value = false
            onToast("Auto-Mastered (${"%.1f".format(estLufs)} -> ${"%.0f".format(targetLufs)} LUFS)")
        }
    }

    // --- FX Rack Insert Plugin Management (10-Slot Wired Chain) ---
    fun addPluginToTrack(trackId: Int, type: DawPluginType, openFace: Boolean = true) {
        val track = _tracks.value.firstOrNull { it.id == trackId } ?: return
        val slots = track.fxSlotsArray()
        val firstEmpty = slots.indexOfFirst { it == null }.takeIf { it >= 0 } ?: 9
        addPluginToTrackSlot(trackId, firstEmpty, type, openFace)
    }

    fun addPluginToTrackSlot(trackId: Int, slotIndex: Int, type: DawPluginType, openFace: Boolean = true) {
        val safeSlot = slotIndex.coerceIn(0, com.example.audio.MAX_FX_SLOTS - 1)
        val pId = nextPluginId++
        val plugin = DawFxPlugin(id = pId, type = type, enabled = true, slotIndex = safeSlot)
        updateTrack(trackId, recordUndo = true) { t ->
            val current = t.fxSlotsArray().toMutableList()
            current[safeSlot] = plugin
            val ordered = current.mapIndexedNotNull { idx, item -> item?.copy(slotIndex = idx) }
            t.copy(fxPlugins = ordered)
        }
        val history = (_lastUsedPlugins.value.filterNot { it == type }).toMutableList()
        history.add(0, type)
        _lastUsedPlugins.value = history.take(10)
        if (openFace) _focusedPluginId.value = pId
        onToast("Slot ${safeSlot + 1}: ${type.displayName}")
    }

    fun removePluginFromTrack(trackId: Int, pluginId: Int) {
        if (_focusedPluginId.value == pluginId) _focusedPluginId.value = null
        updateTrack(trackId, recordUndo = true) { t ->
            t.copy(fxPlugins = t.fxPlugins.filterNot { it.id == pluginId })
        }
        onToast("Plugin removed")
    }

    fun clearTrackPlugins(trackId: Int) {
        _focusedPluginId.value = null
        updateTrack(trackId, recordUndo = true) { t ->
            t.copy(fxPlugins = emptyList())
        }
        onToast("FX chain cleared")
    }

    fun applyVocalChainPreset(trackId: Int, preset: VocalChainPreset) {
        val list = when (preset) {
            VocalChainPreset.CLEAN_VOCAL -> listOf(
                DawFxPlugin(nextPluginId++, DawPluginType.KOBIR_CLARITY_AI, slotIndex = 0),
                DawFxPlugin(nextPluginId++, DawPluginType.KOBIR_PRO_Q, slotIndex = 1),
                DawFxPlugin(nextPluginId++, DawPluginType.KOBIR_PRO_DS, slotIndex = 2),
                DawFxPlugin(nextPluginId++, DawPluginType.KOBIR_TUBE_CL1B, slotIndex = 3)
            )
            VocalChainPreset.STUDIO_LEAD -> listOf(
                DawFxPlugin(nextPluginId++, DawPluginType.KOBIR_CLARITY_AI, slotIndex = 0),
                DawFxPlugin(nextPluginId++, DawPluginType.KOBIR_PRO_Q, slotIndex = 1),
                DawFxPlugin(nextPluginId++, DawPluginType.KOBIR_PRO_DS, slotIndex = 2),
                DawFxPlugin(nextPluginId++, DawPluginType.KOBIR_TUBE_CL1B, slotIndex = 3),
                DawFxPlugin(nextPluginId++, DawPluginType.KOBIR_FRESH_AIR, slotIndex = 4),
                DawFxPlugin(nextPluginId++, DawPluginType.KOBIR_VINTAGE_VERB, slotIndex = 5),
                DawFxPlugin(nextPluginId++, DawPluginType.KOBIR_H_DELAY, slotIndex = 6)
            )
            VocalChainPreset.BROADCAST -> listOf(
                DawFxPlugin(nextPluginId++, DawPluginType.KOBIR_CLARITY_AI, slotIndex = 0),
                DawFxPlugin(nextPluginId++, DawPluginType.KOBIR_PRO_Q, slotIndex = 1),
                DawFxPlugin(nextPluginId++, DawPluginType.KOBIR_TUBE_CL1B, slotIndex = 2),
                DawFxPlugin(nextPluginId++, DawPluginType.KOBIR_PRO_DS, slotIndex = 3),
                DawFxPlugin(nextPluginId++, DawPluginType.KOBIR_MASTER_LEVEL, slotIndex = 4)
            )
            VocalChainPreset.AUDIO_STORY -> listOf(
                DawFxPlugin(nextPluginId++, DawPluginType.KOBIR_CLARITY_AI, slotIndex = 0),
                DawFxPlugin(nextPluginId++, DawPluginType.KOBIR_PRO_Q, slotIndex = 1),
                DawFxPlugin(nextPluginId++, DawPluginType.KOBIR_PRO_DS, slotIndex = 2),
                DawFxPlugin(nextPluginId++, DawPluginType.KOBIR_TUBE_CL1B, slotIndex = 3),
                DawFxPlugin(nextPluginId++, DawPluginType.KOBIR_VINTAGE_VERB, slotIndex = 4),
                DawFxPlugin(nextPluginId++, DawPluginType.KOBIR_H_DELAY, slotIndex = 5)
            )
            VocalChainPreset.MASTER_BUS -> listOf(
                DawFxPlugin(nextPluginId++, DawPluginType.KOBIR_PRO_Q, slotIndex = 0),
                DawFxPlugin(nextPluginId++, DawPluginType.KOBIR_TUBE_CL1B, slotIndex = 1),
                DawFxPlugin(nextPluginId++, DawPluginType.KOBIR_FRESH_AIR, slotIndex = 2),
                DawFxPlugin(nextPluginId++, DawPluginType.KOBIR_MASTER_LEVEL, slotIndex = 3)
            )
        }
        _focusedPluginId.value = null
        updateTrack(trackId, recordUndo = true) { t ->
            t.copy(fxPlugins = list)
        }
        onToast("Loaded ${preset.label} chain (${list.size} plugins)")
    }

    // --- Custom 10-Slot Master Bus Flagship Plugin Chain ---
    fun addPluginToMasterSlot(slotIndex: Int, type: DawPluginType, openFace: Boolean = true) {
        val safeSlot = slotIndex.coerceIn(0, MAX_FX_SLOTS - 1)
        val pId = nextPluginId++
        val plugin = DawFxPlugin(id = pId, type = type, enabled = true, slotIndex = safeSlot)
        setMasterFx { mf ->
            val current = mf.masterSlotsArray().toMutableList()
            current[safeSlot] = plugin
            val ordered = current.mapIndexedNotNull { idx, item -> item?.copy(slotIndex = idx) }
            mf.copy(masterPlugins = ordered)
        }
        val history = (_lastUsedPlugins.value.filterNot { it == type }).toMutableList()
        history.add(0, type)
        _lastUsedPlugins.value = history.take(10)
        if (openFace) _focusedPluginId.value = pId
        onToast("Master S${safeSlot + 1}: ${type.displayName}")
    }

    fun toggleMasterPluginEnabled(pluginId: Int) {
        setMasterFx { mf ->
            mf.copy(masterPlugins = mf.masterPlugins.map { if (it.id == pluginId) it.copy(enabled = !it.enabled) else it })
        }
    }

    fun removePluginFromMaster(pluginId: Int) {
        if (_focusedPluginId.value == pluginId) _focusedPluginId.value = null
        setMasterFx { mf ->
            mf.copy(masterPlugins = mf.masterPlugins.filterNot { it.id == pluginId })
        }
        onToast("Master plugin removed")
    }

    fun clearMasterPlugins() {
        _focusedPluginId.value = null
        setMasterFx { mf -> mf.copy(masterPlugins = emptyList()) }
        onToast("Master plugin chain cleared")
    }

    // --- Custom User Buses & Flexible Track-to-Bus Routing ---
    private fun commitBuses(next: List<DawBus>) {
        _buses.value = next
        engine.updateBuses(next)
        markDirty()
    }

    fun selectBus(busId: Int?) {
        _selectedBusId.value = busId
    }

    fun addBus(name: String? = null): DawBus? {
        val current = _buses.value
        if (current.size >= MAX_CUSTOM_BUSES) {
            onToast("Max $MAX_CUSTOM_BUSES custom buses reached")
            return null
        }
        val bId = nextBusId++
        val bus = DawBus(
            id = bId,
            name = name?.trim()?.take(18)?.ifBlank { null } ?: "Bus $bId",
            colorIndex = (bId + 1) % 6
        )
        commitBuses(current + bus)
        _selectedBusId.value = bId
        onToast("Created ${bus.name}")
        return bus
    }

    fun removeBus(busId: Int) {
        val target = _buses.value.firstOrNull { it.id == busId } ?: return
        val nextBuses = _buses.value.filterNot { it.id == busId }
        commitBuses(nextBuses)
        if (_selectedBusId.value == busId) _selectedBusId.value = nextBuses.firstOrNull()?.id
        // Clean up any track sends or direct output references to the deleted bus
        val cleaned = _tracks.value.map { t ->
            t.copy(
                outputBusId = if (t.outputBusId == busId) null else t.outputBusId,
                busSends = t.busSends - busId,
                busPreFader = t.busPreFader - busId
            )
        }
        _tracks.value = cleaned
        engine.updateTracks(cleaned)
        onToast("Deleted ${target.name}")
    }

    fun renameBus(busId: Int, newName: String) {
        val clean = newName.trim().take(18)
        if (clean.isEmpty()) return
        updateBus(busId) { it.copy(name = clean) }
    }

    fun updateBus(busId: Int, transform: (DawBus) -> DawBus) {
        commitBuses(_buses.value.map { if (it.id == busId) transform(it) else it })
    }

    fun addPluginToBusSlot(busId: Int, slotIndex: Int, type: DawPluginType, openFace: Boolean = true) {
        val safeSlot = slotIndex.coerceIn(0, MAX_FX_SLOTS - 1)
        val pId = nextPluginId++
        val plugin = DawFxPlugin(id = pId, type = type, enabled = true, slotIndex = safeSlot)
        updateBus(busId) { b ->
            val current = b.fxSlotsArray().toMutableList()
            current[safeSlot] = plugin
            val ordered = current.mapIndexedNotNull { idx, item -> item?.copy(slotIndex = idx) }
            b.copy(fxPlugins = ordered)
        }
        val history = (_lastUsedPlugins.value.filterNot { it == type }).toMutableList()
        history.add(0, type)
        _lastUsedPlugins.value = history.take(8)
        if (openFace) _focusedPluginId.value = pId
        onToast("Bus Slot ${safeSlot + 1}: ${type.displayName}")
    }

    fun toggleBusPluginEnabled(busId: Int, pluginId: Int) {
        updateBus(busId) { b ->
            b.copy(fxPlugins = b.fxPlugins.map { if (it.id == pluginId) it.copy(enabled = !it.enabled) else it })
        }
    }

    fun removePluginFromBus(busId: Int, pluginId: Int) {
        if (_focusedPluginId.value == pluginId) _focusedPluginId.value = null
        updateBus(busId) { b ->
            b.copy(fxPlugins = b.fxPlugins.filterNot { it.id == pluginId })
        }
        onToast("Bus plugin removed")
    }

    fun clearBusPlugins(busId: Int) {
        _focusedPluginId.value = null
        updateBus(busId) { it.copy(fxPlugins = emptyList()) }
        onToast("Bus FX chain cleared")
    }

    fun setTrackOutputBus(trackId: Int, busId: Int?) {
        val targetName = busId?.let { id -> _buses.value.firstOrNull { it.id == id }?.name } ?: "Master"
        updateTrack(trackId, recordUndo = true) { it.copy(outputBusId = busId) }
        onToast("Output -> $targetName")
    }

    fun setTrackBusSend(trackId: Int, busId: Int, amount: Float) {
        val safe = amount.coerceIn(0f, 1f)
        updateTrack(trackId, recordUndo = false) { t ->
            val nextSends = if (safe <= 0.005f) t.busSends - busId else t.busSends + (busId to safe)
            t.copy(busSends = nextSends)
        }
    }

    fun toggleTrackBusPreFader(trackId: Int, busId: Int) {
        updateTrack(trackId, recordUndo = false) { t ->
            val next = if (busId in t.busPreFader) t.busPreFader - busId else t.busPreFader + busId
            t.copy(busPreFader = next)
        }
    }

    fun togglePluginEnabled(trackId: Int, pluginId: Int) {
        updateTrack(trackId, recordUndo = false) { t ->
            t.copy(fxPlugins = t.fxPlugins.map { if (it.id == pluginId) it.copy(enabled = !it.enabled) else it })
        }
    }

    fun movePluginOrder(trackId: Int, pluginId: Int, delta: Int) {
        updateTrack(trackId, recordUndo = true) { t ->
            val list = t.fxPlugins.toMutableList()
            val idx = list.indexOfFirst { it.id == pluginId }
            if (idx < 0) t else {
                val target = (idx + delta).coerceIn(0, list.lastIndex)
                if (target == idx) t else {
                    val item = list.removeAt(idx)
                    list.add(target, item)
                    t.copy(fxPlugins = list)
                }
            }
        }
    }

    fun updatePlugin(trackId: Int, pluginId: Int, transform: (DawFxPlugin) -> DawFxPlugin) {
        updateTrack(trackId, recordUndo = false) { t ->
            t.copy(fxPlugins = t.fxPlugins.map { if (it.id == pluginId) transform(it) else it })
        }
    }

    fun setLatencyMode(mode: DawLatencyMode) {
        engine.setLatencyMode(mode)
        onToast("Latency: ${mode.label} (~${mode.approxMs}ms)")
    }

    fun setTrackReverbSend(trackId: Int, send: Float) {
        val safe = send.coerceIn(0f, 1f)
        updateTrack(trackId, recordUndo = false) {
            it.copy(reverbSend = safe, fx = it.fx.copy(reverbSend = safe))
        }
    }

    fun setTrackDelaySend(trackId: Int, send: Float) {
        val safe = send.coerceIn(0f, 1f)
        updateTrack(trackId, recordUndo = false) {
            it.copy(delaySend = safe)
        }
    }

    fun updateTrack(trackId: Int, recordUndo: Boolean = false, transform: (DawTrack) -> DawTrack) {
        val next = _tracks.value.map { if (it.id == trackId) transform(it) else it }
        if (recordUndo) {
            commitTracks(next, recordUndo = true)
        } else {
            _tracks.value = next
            engine.updateTracks(next)
        }
    }

    fun toggleTrackArm(trackId: Int) {
        val next = _tracks.value.map {
            if (it.id == trackId) it.copy(recordArmed = !it.recordArmed)
            else it.copy(recordArmed = false)
        }
        _tracks.value = next
        _selectedTrackId.value = trackId
        engine.updateTracks(next)
    }

    // --- Import Audio Clip onto selected or new track ---
    fun importAudioToTrack(uri: Uri, addAsNewTrack: Boolean) {
        scope.launch {
            try {
                onToast("Decoding audio file...")
                val title = queryDisplayName(uri) ?: "Imported Clip"
                val (wav, peaks) = withContext(Dispatchers.IO) {
                    val decoded = AudioFileDecoder.decodeFromUri(appContext, uri)
                    decoded to AudioEditorEngine.extractChannelPeaks(decoded, 0, 900)
                }
                val cId = nextClipId++
                val startMs = if (addAsNewTrack) 0L else engine.positionMs.value
                val current = _tracks.value.toMutableList()
                val targetTrackId = if (addAsNewTrack || current.isEmpty()) {
                    val newId = nextTrackId++
                    val cleanName = title.substringBeforeLast(".").take(12)
                    val newClip = DawClip(id = cId, name = cleanName, wav = wav, peaks = peaks, startMs = startMs, colorIndex = (newId - 1) % 6)
                    current.add(DawTrack(id = newId, name = cleanName.ifBlank { "Audio $newId" }, colorIndex = (newId - 1) % 6, clips = listOf(newClip)))
                    newId
                } else {
                    val selId = _selectedTrackId.value ?: current.first().id
                    val idx = current.indexOfFirst { it.id == selId }.coerceAtLeast(0)
                    val t = current[idx]
                    val newClip = DawClip(id = cId, name = title.substringBeforeLast(".").take(16), wav = wav, peaks = peaks, startMs = startMs, colorIndex = t.colorIndex)
                    current[idx] = t.copy(clips = t.clips + newClip)
                    t.id
                }
                _selectedTrackId.value = targetTrackId
                _selectedClipId.value = cId
                commitTracks(current)
                onToast("Loaded \"$title\" (${wav.durationMs / 1000}s)")

                // Non-blocking BPM & Key/Scale auto-detection for backing beats/audio!
                if (addAsNewTrack && wav.durationMs >= 4000L) {
                    scope.launch(Dispatchers.Default) {
                        val info = runCatching { BpmKeyDetector.analyze(wav) }.getOrNull() ?: return@launch
                        if (info.bpmConfidence >= 0.12f || info.keyConfidence >= 0.08f) {
                            _detectedKey.value = info
                            if (info.bpmConfidence >= 0.18f) {
                                setBpm(info.bpm)
                            }
                            onToast("Detected ${info.bpm.toInt()} BPM • ${info.keyLabel}")
                        }
                    }
                }
            } catch (e: Exception) {
                onToast(e.localizedMessage ?: "Failed to import audio")
            }
        }
    }

    // --- Live Multitrack Overdub Recording onto Armed Track (with optional 4-beat Count-In) ---
    fun toggleRecordOverdub(formatConfig: AudioFormatConfig) {
        if (_isOverdubRecording.value) {
            stopOverdub()
        } else {
            val target = _tracks.value.firstOrNull { it.recordArmed }
                ?: _tracks.value.firstOrNull { it.id == _selectedTrackId.value }
                ?: _tracks.value.firstOrNull()
                ?: run {
                    addEmptyTrack()
                    _tracks.value.first()
                }
            if (_countInEnabled.value && _countInBeat.value == 0) {
                val beatMs = (60_000f / _bpm.value.coerceIn(50f, 220f)).toLong().coerceIn(270L, 1200L)
                scope.launch {
                    val tg = runCatching {
                        android.media.ToneGenerator(android.media.AudioManager.STREAM_MUSIC, 72)
                    }.getOrNull()
                    try {
                        for (b in 1..4) {
                            _countInBeat.value = b
                            onToast("Count-In: $b / 4")
                            tg?.startTone(
                                if (b == 1) android.media.ToneGenerator.TONE_PROP_BEEP2
                                else android.media.ToneGenerator.TONE_PROP_BEEP,
                                60
                            )
                            kotlinx.coroutines.delay(beatMs)
                        }
                    } finally {
                        _countInBeat.value = 0
                        runCatching { tg?.release() }
                    }
                    startOverdubNow(target, formatConfig)
                }
            } else {
                startOverdubNow(target, formatConfig)
            }
        }
    }

    private fun startOverdubNow(target: DawTrack, formatConfig: AudioFormatConfig) {
        recordingTargetTrackId = target.id
        recordingStartMs = engine.positionMs.value
        val started = recorder.startRecording(formatConfig)
        if (started) {
            _isOverdubRecording.value = true
            // Mute target track during punch-in so user hears backing tracks cleanly
            engine.play(mutedTrackIds = setOf(target.id))
            onToast("Recording on \"${target.name}\"...")
        }
    }

    private fun stopOverdub() {
        engine.pause()
        _isOverdubRecording.value = false
        val targetId = recordingTargetTrackId ?: return
        scope.launch {
            val finished = recorder.stopRecording() ?: run {
                onToast("Take too short")
                return@launch
            }
            val (wav, peaks) = withContext(Dispatchers.IO) {
                val w = WavCodec.readWav(finished.file)
                w to AudioEditorEngine.extractChannelPeaks(w, 0, 900)
            }
            val stamp = SimpleDateFormat("HH:mm", Locale.US).format(Date())
            val cId = nextClipId++
            val list = _tracks.value.map { t ->
                if (t.id == targetId) {
                    val clip = DawClip(
                        id = cId,
                        name = "Rec $stamp",
                        wav = wav,
                        peaks = peaks,
                        startMs = recordingStartMs,
                        colorIndex = t.colorIndex
                    )
                    t.copy(clips = t.clips + clip)
                } else t
            }
            _selectedTrackId.value = targetId
            _selectedClipId.value = cId
            commitTracks(list)
            onSaveMasterTake("Take $stamp", finished.file, wav)
            onToast("Recorded take onto track!")
        }
    }

    // --- Non-Destructive Clip Drag & Edge Trim ---
    fun snapTimeMs(ms: Long): Long {
        if (!_snapEnabled.value) return ms.coerceAtLeast(0L)
        val beatMs = (60000f / _bpm.value.coerceIn(50f, 220f)) / 2f // eighth-note snap
        return (Math.round(ms / beatMs) * beatMs).toLong().coerceAtLeast(0L)
    }

    fun moveClipByMs(trackId: Int, clipId: Int, deltaMs: Long, finalCommit: Boolean = false) {
        val next = _tracks.value.map { t ->
            if (t.id != trackId) t else t.copy(
                clips = t.clips.map { c ->
                    if (c.id != clipId) c else {
                        val raw = (c.startMs + deltaMs).coerceAtLeast(0L)
                        c.copy(startMs = if (finalCommit) snapTimeMs(raw) else raw)
                    }
                }
            )
        }
        if (finalCommit) commitTracks(next, recordUndo = true)
        else { _tracks.value = next; engine.updateTracks(next) }
    }

    fun trimClipLeftByMs(trackId: Int, clipId: Int, deltaMs: Long) {
        val next = _tracks.value.map { t ->
            if (t.id != trackId) t else t.copy(
                clips = t.clips.map { c ->
                    if (c.id != clipId) c else {
                        val maxDelta = (c.trimOutMs - c.trimInMs - 100L).coerceAtLeast(0L)
                        val safeDelta = deltaMs.coerceIn(-c.trimInMs, maxDelta)
                        c.copy(
                            startMs = (c.startMs + safeDelta).coerceAtLeast(0L),
                            trimInMs = (c.trimInMs + safeDelta).coerceIn(0L, c.trimOutMs - 100L)
                        )
                    }
                }
            )
        }
        _tracks.value = next
        engine.updateTracks(next)
    }

    fun trimClipRightByMs(trackId: Int, clipId: Int, deltaMs: Long) {
        val next = _tracks.value.map { t ->
            if (t.id != trackId) t else t.copy(
                clips = t.clips.map { c ->
                    if (c.id != clipId) c else {
                        val newOut = (c.trimOutMs + deltaMs).coerceIn(c.trimInMs + 100L, c.wav.durationMs)
                        c.copy(trimOutMs = newOut)
                    }
                }
            )
        }
        _tracks.value = next
        engine.updateTracks(next)
    }

    // --- Clip Editing Operations ---
    fun splitSelectedOrAtTime(timeMs: Long) {
        val nextList = _tracks.value.toMutableList()
        val selClipId = _selectedClipId.value
        val selTrackId = _selectedTrackId.value

        fun spans(c: DawClip) = timeMs > c.startMs + 40L && timeMs < c.endMs - 40L

        // Priority 1: selected clip under cursor
        var targetTi = -1
        var targetCi = -1
        if (selClipId != null) {
            for (ti in nextList.indices) {
                val ci = nextList[ti].clips.indexOfFirst { it.id == selClipId && spans(it) }
                if (ci >= 0) { targetTi = ti; targetCi = ci; break }
            }
        }
        // Priority 2: any clip on selected track under cursor
        if (targetTi < 0 && selTrackId != null) {
            val ti = nextList.indexOfFirst { it.id == selTrackId }
            if (ti >= 0) {
                val ci = nextList[ti].clips.indexOfFirst(::spans)
                if (ci >= 0) { targetTi = ti; targetCi = ci }
            }
        }
        // Priority 3: any track with a clip under cursor
        if (targetTi < 0) {
            for (ti in nextList.indices) {
                val ci = nextList[ti].clips.indexOfFirst(::spans)
                if (ci >= 0) { targetTi = ti; targetCi = ci; break }
            }
        }

        if (targetTi >= 0 && targetCi >= 0) {
            val t = nextList[targetTi]
            val orig = t.clips[targetCi]
            val splitOffset = timeMs - orig.startMs
            val baseName = orig.name.removeSuffix(" A").removeSuffix(" B")
            val left = orig.copy(trimOutMs = orig.trimInMs + splitOffset, name = "$baseName A")
            val rightId = nextClipId++
            val right = orig.copy(
                id = rightId,
                startMs = timeMs,
                trimInMs = orig.trimInMs + splitOffset,
                name = "$baseName B"
            )
            val updated = t.clips.toMutableList()
            updated.removeAt(targetCi)
            updated.add(targetCi, left)
            updated.add(targetCi + 1, right)
            nextList[targetTi] = t.copy(clips = updated)
            _selectedTrackId.value = t.id
            _selectedClipId.value = rightId
            commitTracks(nextList)
            onToast("Split at ${formatMs(timeMs)}")
        } else {
            onToast("Move playhead inside a clip to split")
        }
    }

    fun copySelectedClip() {
        val clip = findSelectedClip()?.second ?: run {
            onToast("Select a clip first")
            return
        }
        _clipboard.value = clip
        onToast("Copied \"${clip.name}\"")
    }

    fun cutSelectedClip() {
        val (trackId, clip) = findSelectedClip() ?: run {
            onToast("Select a clip first")
            return
        }
        _clipboard.value = clip
        updateTrack(trackId, recordUndo = true) { t -> t.copy(clips = t.clips.filterNot { it.id == clip.id }) }
        _selectedClipId.value = null
        onToast("Cut \"${clip.name}\"")
    }

    fun pasteClipAtPlayhead() {
        val cb = _clipboard.value ?: run {
            onToast("Clipboard is empty")
            return
        }
        val tId = _selectedTrackId.value ?: _tracks.value.firstOrNull()?.id ?: return
        val newId = nextClipId++
        val startMs = snapTimeMs(engine.positionMs.value)
        val newClip = cb.copy(id = newId, startMs = startMs)
        updateTrack(tId, recordUndo = true) { it.copy(clips = it.clips + newClip) }
        _selectedClipId.value = newId
        onToast("Pasted \"${cb.name}\"")
    }

    fun duplicateSelectedClip() {
        val (trackId, clip) = findSelectedClip() ?: run {
            onToast("Select a clip first")
            return
        }
        val newId = nextClipId++
        val dup = clip.copy(id = newId, startMs = clip.endMs, name = "${clip.name} Copy")
        updateTrack(trackId, recordUndo = true) { it.copy(clips = it.clips + dup) }
        _selectedClipId.value = newId
        onToast("Duplicated \"${clip.name}\"")
    }

    fun deleteSelectedClip() {
        val (trackId, clip) = findSelectedClip() ?: run {
            onToast("Select a clip first")
            return
        }
        updateTrack(trackId, recordUndo = true) { t -> t.copy(clips = t.clips.filterNot { it.id == clip.id }) }
        _selectedClipId.value = null
        onToast("Deleted \"${clip.name}\"")
    }

    fun toggleSelectedClipMute() {
        val (trackId, clip) = findSelectedClip() ?: return
        updateTrack(trackId, recordUndo = true) { t ->
            t.copy(clips = t.clips.map { if (it.id == clip.id) it.copy(muted = !it.muted) else it })
        }
    }

    fun updateSelectedClip(recordUndo: Boolean = false, transform: (DawClip) -> DawClip) {
        val (trackId, clip) = findSelectedClip() ?: return
        updateTrack(trackId, recordUndo = recordUndo) { t ->
            t.copy(clips = t.clips.map { if (it.id == clip.id) transform(it) else it })
        }
    }

    fun reverseSelectedClip() {
        val (trackId, clip) = findSelectedClip() ?: return
        scope.launch {
            val (revWav, revPeaks) = withContext(Dispatchers.Default) {
                val r = AudioEditorEngine.reverseRange(clip.wav, 0, clip.wav.frameCount)
                r to AudioEditorEngine.extractChannelPeaks(r, 0, 900)
            }
            updateTrack(trackId, recordUndo = true) { t ->
                t.copy(clips = t.clips.map { if (it.id == clip.id) it.copy(wav = revWav, peaks = revPeaks) else it })
            }
            onToast("Reversed \"${clip.name}\"")
        }
    }

    fun normalizeSelectedClip() {
        val (trackId, clip) = findSelectedClip() ?: return
        scope.launch {
            val (nWav, nPeaks) = withContext(Dispatchers.Default) {
                val n = AudioEditorEngine.normalizeRange(clip.wav, 0, clip.wav.frameCount, -1f)
                n to AudioEditorEngine.extractChannelPeaks(n, 0, 900)
            }
            updateTrack(trackId, recordUndo = true) { t ->
                t.copy(clips = t.clips.map { if (it.id == clip.id) it.copy(wav = nWav, peaks = nPeaks) else it })
            }
            onToast("Normalized \"${clip.name}\" to -1 dB")
        }
    }

    /**
     * Non-destructively trims leading & trailing room silence below -42 dBFS with 45ms breathing pad.
     */
    fun trimSilenceSelectedClip(thresholdDb: Float = -42f) {
        val (trackId, clip) = findSelectedClip() ?: run {
            onToast("Select a clip first")
            return
        }
        val wav = clip.wav
        val sr = wav.sampleRate.toFloat()
        val ch = wav.channels.coerceAtLeast(1)
        val totalFrames = wav.frameCount
        if (totalFrames < 1024) return
        val thresh = com.example.audio.DspEngine.dbToLinear(thresholdDb)
        var first = 0
        while (first < totalFrames) {
            val base = first * ch
            var pk = 0f
            for (c in 0 until ch) {
                val a = kotlin.math.abs(wav.samples[base + c])
                if (a > pk) pk = a
            }
            if (pk >= thresh) break
            first++
        }
        var last = totalFrames - 1
        while (last > first) {
            val base = last * ch
            var pk = 0f
            for (c in 0 until ch) {
                val a = kotlin.math.abs(wav.samples[base + c])
                if (a > pk) pk = a
            }
            if (pk >= thresh) break
            last--
        }
        val pad = (0.045f * sr).toInt()
        val trimInMs = ((first - pad).coerceAtLeast(0) * 1000L) / wav.sampleRate
        val trimOutMs = ((last + pad).coerceAtMost(totalFrames) * 1000L) / wav.sampleRate
        if (trimOutMs - trimInMs < 80L) {
            onToast("No clear silence found to trim")
            return
        }
        updateTrack(trackId, recordUndo = true) { t ->
            t.copy(clips = t.clips.map { if (it.id == clip.id) it.copy(trimInMs = trimInMs, trimOutMs = trimOutMs) else it })
        }
        onToast("Auto-trimmed silence (${trimInMs}ms → ${trimOutMs}ms)")
    }

    fun pitchShiftSelectedClip(semitones: Float) {
        val (trackId, clip) = findSelectedClip() ?: return
        scope.launch {
            onToast("Pitch shifting...")
            val (pWav, pPeaks) = withContext(Dispatchers.Default) {
                val p = AudioEditorEngine.pitchShiftRange(clip.wav, 0, clip.wav.frameCount, semitones)
                p to AudioEditorEngine.extractChannelPeaks(p, 0, 900)
            }
            updateTrack(trackId, recordUndo = true) { t ->
                t.copy(clips = t.clips.map { if (it.id == clip.id) it.copy(wav = pWav, peaks = pPeaks) else it })
            }
            onToast("Pitch shifted ${if (semitones > 0f) "+" else ""}${"%.1f".format(semitones)} st")
        }
    }

    fun moveClipToAdjacentTrack(delta: Int) {
        val (trackId, clip) = findSelectedClip() ?: return
        val list = _tracks.value.toMutableList()
        val srcIdx = list.indexOfFirst { it.id == trackId }
        if (srcIdx < 0) return
        val dstIdx = (srcIdx + delta).coerceIn(0, list.lastIndex)
        if (dstIdx == srcIdx) return
        val dstTrack = list[dstIdx]
        list[srcIdx] = list[srcIdx].copy(clips = list[srcIdx].clips.filterNot { it.id == clip.id })
        list[dstIdx] = dstTrack.copy(clips = dstTrack.clips + clip.copy(colorIndex = dstTrack.colorIndex))
        _selectedTrackId.value = dstTrack.id
        commitTracks(list, recordUndo = true)
        onToast("Moved clip to \"${dstTrack.name}\"")
    }

    fun renameSelectedClip(newName: String) {
        val clean = newName.trim().take(24)
        if (clean.isEmpty()) return
        updateSelectedClip(recordUndo = true) { it.copy(name = clean) }
        onToast("Renamed clip to \"$clean\"")
    }

    fun timeStretchSelectedClip(speedRatio: Float) {
        val (trackId, clip) = findSelectedClip() ?: return
        scope.launch {
            onToast("Time-stretching clip...")
            val (sWav, sPeaks) = withContext(Dispatchers.Default) {
                val s = AudioEditorEngine.timeStretchPitchSafe(clip.wav, speedRatio.coerceIn(0.6f, 1.6f))
                s to AudioEditorEngine.extractChannelPeaks(s, 0, 900)
            }
            updateTrack(trackId, recordUndo = true) { t ->
                t.copy(clips = t.clips.map {
                    if (it.id == clip.id) it.copy(wav = sWav, peaks = sPeaks, trimInMs = 0L, trimOutMs = sWav.durationMs) else it
                })
            }
            onToast("Stretched ${"%.2f".format(speedRatio)}x")
        }
    }

    fun addAutomationPointOnSelectedTrack(timeMs: Long, gainDb: Float) {
        val tId = _selectedTrackId.value ?: return
        val frame = ((timeMs.coerceAtLeast(0L) * engine.sampleRate) / 1000L).toInt()
        updateTrack(tId, recordUndo = false) { t ->
            val pts = t.automationPoints.toMutableList()
            val near = pts.indexOfFirst { kotlin.math.abs(it.frame - frame) < engine.sampleRate / 6 }
            if (near >= 0) pts[near] = AutomationPoint(frame, gainDb.coerceIn(-24f, 6f))
            else pts.add(AutomationPoint(frame, gainDb.coerceIn(-24f, 6f)))
            t.copy(automationPoints = pts.sortedBy { it.frame })
        }
    }

    fun clearSelectedTrackAutomation() {
        val tId = _selectedTrackId.value ?: return
        updateTrack(tId, recordUndo = true) { it.copy(automationPoints = emptyList()) }
        onToast("Cleared track automation")
    }

    // --- Export / Bounce Multitrack Session ---
    fun bounceMixdown(format: ExportFormat, shareAfter: Boolean) {
        val stamp = SimpleDateFormat("MMM d HH:mm", Locale.US).format(Date())
        bounceMixdownCustom(
            title = "Kobir DAW $stamp",
            settings = ExportSettings(format, 48000, BitDepth.PCM_24, ChannelMode.STEREO, 256, false),
            shareAfter = shareAfter
        )
    }

    fun bounceMixdownCustom(
        title: String,
        settings: ExportSettings,
        shareAfter: Boolean,
        onComplete: ((String?) -> Unit)? = null
    ) {
        val current = _tracks.value
        if (current.flatMap { it.clips }.isEmpty()) {
            onToast("Add at least one audio clip first")
            onComplete?.invoke(null)
            return
        }
        if (_isExporting.value) return
        _isExporting.value = true
        _exportProgress.value = 0.15f
        engine.pause()
        val safeTitle = title.trim().ifEmpty { "Kobir DAW Export" }
        scope.launch {
            try {
                _exportProgress.value = 0.35f
                val (stereo, exportRes) = withContext(Dispatchers.IO) {
                    val mixed = MultitrackDawEngine.renderMixdown(
                        tracks = current,
                        masterGainDb = _masterGainDb.value,
                        targetSampleRate = settings.sampleRate,
                        masterFx = _masterFx.value,
                        bpm = _bpm.value,
                        buses = _buses.value
                    )
                    val res = ExportManager.exportAudio(appContext, mixed, safeTitle, settings)
                    mixed to res
                }
                _exportProgress.value = 0.85f
                val dir = File(appContext.filesDir, "recordings").apply { mkdirs() }
                val file = File(dir, "kobir_daw_${System.currentTimeMillis()}.wav")
                withContext(Dispatchers.IO) { WavCodec.writeWav(file, stereo, BitDepth.PCM_16) }
                onSaveMasterTake(safeTitle, file, stereo)
                _exportProgress.value = 1f
                val lr = exportRes.loudnessReport
                val iText = if (lr.integratedLufs <= -60f) "--" else "%.1f".format(lr.integratedLufs)
                val tpText = if (lr.peakHoldDbtp <= -60f) "--" else "%.2f".format(lr.peakHoldDbtp)
                onToast("Rendered ${settings.format.label} • I $iText LUFS • TP $tpText dBTP (${exportRes.sizeBytes / 1024} KB)")
                onComplete?.invoke(exportRes.savedLocationLabel)
                if (shareAfter) {
                    ExportManager.shareExport(appContext, exportRes.shareUri, settings.format.mimeType, safeTitle)
                }
            } catch (e: Exception) {
                onToast("Export failed: ${e.localizedMessage ?: "error"}")
                onComplete?.invoke(null)
            } finally {
                _isExporting.value = false
                _exportProgress.value = 0f
            }
        }
    }

    /**
     * Exports every non-empty track as an individual 24-bit WAV stem processed through its own FX rack.
     */
    fun exportStems() {
        val nonEmpty = _tracks.value.filter { it.clips.isNotEmpty() }
        if (nonEmpty.isEmpty()) {
            onToast("Add at least one audio clip first")
            return
        }
        if (_isExporting.value) return
        _isExporting.value = true
        _exportProgress.value = 0.05f
        engine.pause()
        scope.launch {
            var exportedCount = 0
            try {
                val stamp = SimpleDateFormat("MMM d HH:mm", Locale.US).format(Date())
                val dir = File(appContext.filesDir, "recordings").apply { mkdirs() }
                val totalStems = nonEmpty.size.coerceAtLeast(1)
                for ((idx, t) in nonEmpty.withIndex()) {
                    _exportProgress.value = (idx.toFloat() / totalStems).coerceIn(0.05f, 0.95f)
                    val stemTracks = _tracks.value.map { it.copy(solo = it.id == t.id, muted = it.id != t.id) }
                    val wav = withContext(Dispatchers.IO) {
                        MultitrackDawEngine.renderMixdown(
                            tracks = stemTracks,
                            masterGainDb = 0f,
                            targetSampleRate = 48000,
                            masterFx = _masterFx.value.copy(masterBypass = true),
                            bpm = _bpm.value,
                            buses = _buses.value
                        )
                    }
                    val safeName = t.name.replace(Regex("[^A-Za-z0-9_ -]"), "_").take(24)
                    val cfg = ExportSettings(ExportFormat.WAV, 48000, BitDepth.PCM_24, ChannelMode.STEREO, 256, false)
                    withContext(Dispatchers.IO) {
                        ExportManager.exportAudio(appContext, wav, "Stem $safeName $stamp", cfg)
                    }
                    val file = File(dir, "kobir_stem_${t.id}_${System.currentTimeMillis()}.wav")
                    withContext(Dispatchers.IO) { WavCodec.writeWav(file, wav, BitDepth.PCM_16) }
                    onSaveMasterTake("Stem: ${t.name}", file, wav)
                    exportedCount++
                    _exportProgress.value = (exportedCount.toFloat() / totalStems).coerceIn(0.05f, 1f)
                }
                onToast("Exported $exportedCount stem WAV file(s) to Library")
            } catch (e: Exception) {
                onToast("Stem export failed: ${e.localizedMessage ?: "error"}")
            } finally {
                _isExporting.value = false
                _exportProgress.value = 0f
            }
        }
    }

    fun findSelectedClip(): Pair<Int, DawClip>? {
        val cId = _selectedClipId.value ?: return null
        for (t in _tracks.value) {
            val c = t.clips.firstOrNull { it.id == cId }
            if (c != null) return t.id to c
        }
        return null
    }

    private fun formatMs(ms: Long): String {
        val s = (ms / 1000L)
        return "%02d:%02d.%d".format(s / 60, s % 60, (ms % 1000L) / 100L)
    }

    private fun queryDisplayName(uri: Uri): String? {
        return runCatching {
            appContext.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) {
                    val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) c.getString(idx) else null
                } else null
            }
        }.getOrNull()
    }

    fun release() {
        engine.release()
    }
}
