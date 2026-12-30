package com.example.ui

import android.app.Application
import android.net.Uri
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.ai.AiAnalysisReport
import com.example.ai.AiEnhanceEngine
import com.example.ai.AiEnhanceMode
import com.example.audio.AudioEditorEngine
import com.example.audio.AudioFileDecoder
import com.example.audio.AudioFormatConfig
import com.example.audio.AudioPlayerEngine
import com.example.audio.AudioRecorderEngine
import com.example.audio.AudioStats
import com.example.audio.AutomationPoint
import com.example.audio.BitDepth
import com.example.audio.ChannelMode
import com.example.audio.DspChainParams
import com.example.audio.DspEngine
import com.example.audio.EditorClipboard
import com.example.audio.EditorMarker
import com.example.audio.EditorRegion
import com.example.audio.EditorRulerMode
import com.example.audio.EditorSnapshot
import com.example.audio.EditorTool
import com.example.audio.ExportFormat
import com.example.audio.ExportManager
import com.example.audio.ExportResult
import com.example.audio.ExportSettings
import com.example.audio.MeterTelemetry
import com.example.audio.MixAudioEngine
import com.example.audio.MixParams
import com.example.audio.RecordingPhase
import com.example.audio.VocalPreset
import com.example.audio.VocalPresets
import com.example.audio.WavCodec
import com.example.audio.WavData
import com.example.data.CustomPresetStore
import com.example.data.CustomVocalPreset
import com.example.data.RecordingEntity
import com.example.data.StudioDatabase
import com.example.data.StudioPreferences
import com.example.data.StudioRepository
import com.example.data.StudioSettings
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private const val TAG = "StudioViewModel"

enum class StudioRoute(val route: String, val label: String) {
    HOME("home", "Home"),
    RECORDER("recorder", "Recorder"),
    PRESETS("presets", "Presets"),
    EFFECTS("effects", "Effects"),
    MIX("mix", "Mix"),
    AI_ENHANCE("ai_enhance", "AI Enhance"),
    EDITOR("editor", "Editor"),
    RECORDINGS("recordings", "Library"),
    SETTINGS("settings", "Settings")
}

sealed interface AiUiState {
    data object Idle : AiUiState
    data class Analyzing(val statusMessage: String) : AiUiState
    data class Ready(val report: AiAnalysisReport) : AiUiState
    data class Error(val message: String) : AiUiState
}

class StudioViewModel(application: Application) : AndroidViewModel(application) {

    private val appContext = application.applicationContext
    private val repository = StudioRepository(StudioDatabase.getInstance(appContext).recordingDao())
    private val preferences = StudioPreferences(appContext)
    val recorder = AudioRecorderEngine(appContext)
    val player = AudioPlayerEngine()
    val mixEngine = MixAudioEngine()
    private val presetStore = CustomPresetStore(appContext)
    private val aiEngine = AiEnhanceEngine()

    val daw = MultitrackDawController(
        appContext = appContext,
        scope = viewModelScope,
        recorder = recorder,
        onToast = { msg -> _statusToast.value = msg },
        onSaveMasterTake = { title, file, wav ->
            viewModelScope.launch {
                repository.saveRecording(
                    RecordingEntity(
                        title = title,
                        originalPath = file.absolutePath,
                        durationMs = wav.durationMs,
                        sampleRate = wav.sampleRate,
                        bitDepth = 16,
                        channels = wav.channels
                    )
                )
                refreshStorageUsage()
            }
        }
    )

    val recordings: StateFlow<List<RecordingEntity>> = repository.recordings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val settings: StateFlow<StudioSettings> = preferences.settings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), StudioSettings())

    private val _activeRecording = MutableStateFlow<RecordingEntity?>(null)
    val activeRecording: StateFlow<RecordingEntity?> = _activeRecording.asStateFlow()

    private val _originalWav = MutableStateFlow<WavData?>(null)
    val originalWav: StateFlow<WavData?> = _originalWav.asStateFlow()

    private val _processedWav = MutableStateFlow<WavData?>(null)
    val processedWav: StateFlow<WavData?> = _processedWav.asStateFlow()

    private val _originalStats = MutableStateFlow<AudioStats?>(null)
    val originalStats: StateFlow<AudioStats?> = _originalStats.asStateFlow()

    private val _processedStats = MutableStateFlow<AudioStats?>(null)
    val processedStats: StateFlow<AudioStats?> = _processedStats.asStateFlow()

    private val _compareProcessed = MutableStateFlow(true)
    val compareProcessed: StateFlow<Boolean> = _compareProcessed.asStateFlow()

    private val _waveformBars = MutableStateFlow<List<Float>>(emptyList())
    val waveformBars: StateFlow<List<Float>> = _waveformBars.asStateFlow()

    private val _dspParams = MutableStateFlow(VocalPresets.all.first().dsp)
    val dspParams: StateFlow<DspChainParams> = _dspParams.asStateFlow()

    private val _selectedPresetId = MutableStateFlow<String?>(null)
    val selectedPresetId: StateFlow<String?> = _selectedPresetId.asStateFlow()

    private val _liveFxMode = MutableStateFlow(false)
    val liveFxMode: StateFlow<Boolean> = _liveFxMode.asStateFlow()

    private val _isProcessing = MutableStateFlow(false)
    val isProcessing: StateFlow<Boolean> = _isProcessing.asStateFlow()

    private val _processingProgress = MutableStateFlow(0f)
    val processingProgress: StateFlow<Float> = _processingProgress.asStateFlow()

    private val _statusToast = MutableStateFlow<String?>(null)
    val statusToast: StateFlow<String?> = _statusToast.asStateFlow()

    // Editor State
    private val _editorWav = MutableStateFlow<WavData?>(null)
    val editorWav: StateFlow<WavData?> = _editorWav.asStateFlow()

    private val _editorBars = MutableStateFlow<List<Float>>(emptyList())
    val editorBars: StateFlow<List<Float>> = _editorBars.asStateFlow()

    private val _editorPeaksL = MutableStateFlow<List<Float>>(emptyList())
    val editorPeaksL: StateFlow<List<Float>> = _editorPeaksL.asStateFlow()

    private val _editorPeaksR = MutableStateFlow<List<Float>>(emptyList())
    val editorPeaksR: StateFlow<List<Float>> = _editorPeaksR.asStateFlow()

    private val _editorRegions = MutableStateFlow<List<EditorRegion>>(emptyList())
    val editorRegions: StateFlow<List<EditorRegion>> = _editorRegions.asStateFlow()

    private val _selectedRegionId = MutableStateFlow<Int?>(null)
    val selectedRegionId: StateFlow<Int?> = _selectedRegionId.asStateFlow()

    private val _trimStartFraction = MutableStateFlow(0f)
    val trimStartFraction: StateFlow<Float> = _trimStartFraction.asStateFlow()

    private val _trimEndFraction = MutableStateFlow(1f)
    val trimEndFraction: StateFlow<Float> = _trimEndFraction.asStateFlow()

    private val _cycleEnabled = MutableStateFlow(false)
    val cycleEnabled: StateFlow<Boolean> = _cycleEnabled.asStateFlow()

    private val _editorTool = MutableStateFlow(EditorTool.POINTER)
    val editorTool: StateFlow<EditorTool> = _editorTool.asStateFlow()

    private val _editorRulerMode = MutableStateFlow(EditorRulerMode.TIME)
    val editorRulerMode: StateFlow<EditorRulerMode> = _editorRulerMode.asStateFlow()

    private val _editorBpm = MutableStateFlow(120f)
    val editorBpm: StateFlow<Float> = _editorBpm.asStateFlow()

    private val _editorZoom = MutableStateFlow(1f)
    val editorZoom: StateFlow<Float> = _editorZoom.asStateFlow()

    private val _snapZeroCrossing = MutableStateFlow(true)
    val snapZeroCrossing: StateFlow<Boolean> = _snapZeroCrossing.asStateFlow()

    private val _editorMarkers = MutableStateFlow<List<EditorMarker>>(emptyList())
    val editorMarkers: StateFlow<List<EditorMarker>> = _editorMarkers.asStateFlow()

    private val _automationPoints = MutableStateFlow<List<AutomationPoint>>(emptyList())
    val automationPoints: StateFlow<List<AutomationPoint>> = _automationPoints.asStateFlow()

    private val _automationVisible = MutableStateFlow(false)
    val automationVisible: StateFlow<Boolean> = _automationVisible.asStateFlow()

    private val _editorClipboard = MutableStateFlow<EditorClipboard?>(null)
    val editorClipboard: StateFlow<EditorClipboard?> = _editorClipboard.asStateFlow()

    private val _editorStats = MutableStateFlow<AudioStats?>(null)
    val editorStats: StateFlow<AudioStats?> = _editorStats.asStateFlow()

    private val _undoStack = MutableStateFlow<List<EditorSnapshot>>(emptyList())
    val undoStack: StateFlow<List<EditorSnapshot>> = _undoStack.asStateFlow()

    private val _redoStack = MutableStateFlow<List<EditorSnapshot>>(emptyList())
    val redoStack: StateFlow<List<EditorSnapshot>> = _redoStack.asStateFlow()

    private var nextRegionId = 2
    private var nextMarkerId = 1

    // AI Enhance State
    private val _aiState = MutableStateFlow<AiUiState>(AiUiState.Idle)
    val aiState: StateFlow<AiUiState> = _aiState.asStateFlow()

    private val _selectedAiMode = MutableStateFlow(AiEnhanceMode.NOISE_REMOVAL)
    val selectedAiMode: StateFlow<AiEnhanceMode> = _selectedAiMode.asStateFlow()

    // Export Modal State
    private val _exportTarget = MutableStateFlow<RecordingEntity?>(null)
    val exportTarget: StateFlow<RecordingEntity?> = _exportTarget.asStateFlow()

    private val _isExporting = MutableStateFlow(false)
    val isExporting: StateFlow<Boolean> = _isExporting.asStateFlow()

    private val _lastExportResult = MutableStateFlow<ExportResult?>(null)
    val lastExportResult: StateFlow<ExportResult?> = _lastExportResult.asStateFlow()

    private val _storageUsageBytes = MutableStateFlow(0L)
    val storageUsageBytes: StateFlow<Long> = _storageUsageBytes.asStateFlow()

    // Custom User Presets
    private val _customPresets = MutableStateFlow<List<CustomVocalPreset>>(emptyList())
    val customPresets: StateFlow<List<CustomVocalPreset>> = _customPresets.asStateFlow()

    // Mix Studio (Voice + Music Console) State
    private val _musicWav = MutableStateFlow<WavData?>(null)
    val musicWav: StateFlow<WavData?> = _musicWav.asStateFlow()

    private val _musicTitle = MutableStateFlow<String?>(null)
    val musicTitle: StateFlow<String?> = _musicTitle.asStateFlow()

    private val _mixParams = MutableStateFlow(MixParams())
    val mixParams: StateFlow<MixParams> = _mixParams.asStateFlow()

    private val _isMixingExport = MutableStateFlow(false)
    val isMixingExport: StateFlow<Boolean> = _isMixingExport.asStateFlow()

    private val _isOverdubRecording = MutableStateFlow(false)
    val isOverdubRecording: StateFlow<Boolean> = _isOverdubRecording.asStateFlow()

    init {
        _customPresets.value = presetStore.loadAll()
        viewModelScope.launch {
            repository.recordings.collect { list ->
                if (_activeRecording.value == null && list.isNotEmpty()) {
                    loadRecordingIntoWorkspace(list.first())
                }
                refreshStorageUsage()
            }
        }
    }

    fun clearToast() {
        _statusToast.value = null
    }

    fun showMessage(msg: String) {
        _statusToast.value = msg
    }

    fun activeFormatConfig(): AudioFormatConfig {
        val s = settings.value
        return AudioFormatConfig(s.sampleRate, s.bitDepth, s.channels)
    }

    fun updateSettings(transform: (StudioSettings) -> StudioSettings) {
        viewModelScope.launch {
            preferences.update(transform)
        }
    }

    // --- Recorder controls ---
    fun startIdleMicMonitor() {
        recorder.startMonitoring(activeFormatConfig())
    }

    fun stopIdleMicMonitor() {
        recorder.stopMonitoring()
    }

    fun startRecording() {
        player.stop()
        recorder.startRecording(activeFormatConfig())
    }

    fun pauseRecording() = recorder.pauseRecording()

    fun resumeRecording() = recorder.resumeRecording()

    fun retakeRecording() {
        viewModelScope.launch {
            recorder.retakeRecording()
            _statusToast.value = "Take discarded — ready to record again"
        }
    }

    fun stopAndSaveRecording() {
        viewModelScope.launch {
            val finished = recorder.stopRecording() ?: run {
                _statusToast.value = "Recording too short to save"
                return@launch
            }
            val stamp = SimpleDateFormat("MMM d HH:mm", Locale.US).format(Date())
            val entity = RecordingEntity(
                title = "Vocal Take $stamp",
                originalPath = finished.file.absolutePath,
                durationMs = finished.durationMs,
                sampleRate = finished.sampleRate,
                bitDepth = finished.bitDepth.bits,
                channels = finished.channels.count
            )
            val id = repository.saveRecording(entity)
            val saved = entity.copy(id = id)
            loadRecordingIntoWorkspace(saved)
            refreshStorageUsage()
            _statusToast.value = "Saved lossless ${finished.bitDepth.label} WAV take"
        }
    }

    // --- Active recording loading ---
    fun loadRecordingIntoWorkspace(entity: RecordingEntity) {
        viewModelScope.launch {
            player.stop()
            _activeRecording.value = entity
            _selectedPresetId.value = entity.presetId
            _aiState.value = AiUiState.Idle
            val loaded = withContext(Dispatchers.IO) {
                val origFile = File(entity.originalPath)
                if (!origFile.exists()) return@withContext null
                val orig = WavCodec.readWav(origFile)
                val proc = entity.processedPath?.let { File(it) }?.takeIf { it.exists() }?.let {
                    WavCodec.readWav(it)
                }
                orig to proc
            }
            if (loaded != null) {
                val (orig, proc) = loaded
                _originalWav.value = orig
                _processedWav.value = proc
                _originalStats.value = withContext(Dispatchers.Default) { WavCodec.computeStats(orig) }
                _processedStats.value = proc?.let {
                    withContext(Dispatchers.Default) { WavCodec.computeStats(it) }
                }
                val hasProc = proc != null
                _compareProcessed.value = if (_liveFxMode.value) true else hasProc
                val activeWav = if (_liveFxMode.value) orig else if (hasProc && proc != null) proc else orig
                player.load(activeWav, keepPosition = false)
                _waveformBars.value = withContext(Dispatchers.Default) {
                    WavCodec.extractWaveformBars((if (hasProc && proc != null) proc else orig).samples, 120)
                }
                resetEditorFromWav(if (hasProc && proc != null) proc else orig)
                VocalPresets.findById(entity.presetId)?.let {
                    _dspParams.value = it.dsp
                    player.setLiveDspParams(it.dsp)
                } ?: player.setLiveDspParams(_dspParams.value)
            }
        }
    }

    fun setLiveEffectsMode(enabled: Boolean) {
        if (_liveFxMode.value == enabled) return
        _liveFxMode.value = enabled
        val orig = _originalWav.value
        val proc = _processedWav.value
        if (enabled) {
            player.setLiveDspParams(_dspParams.value)
            player.setLiveDspEnabled(true)
            player.setLoopEnabled(true)
            player.setLiveWetActive(true)
            _compareProcessed.value = true
            // Always feed the DRY original WAV into the live real-time DSP engine (never double-process!)
            if (orig != null) {
                player.swapAbBuffer(orig)
            }
        } else {
            player.setLiveDspEnabled(false)
            player.setLoopEnabled(false)
            val fallback = if (_compareProcessed.value && proc != null) proc else orig
            if (fallback != null) {
                player.swapAbBuffer(fallback)
            }
        }
    }

    fun toggleLoopPlayback() {
        player.setLoopEnabled(!player.loopEnabled.value)
    }

    fun setCompareProcessed(useProcessed: Boolean) {
        if (_liveFxMode.value) {
            // Instant click-free live DRY <-> WET crossfade while audio keeps playing
            _compareProcessed.value = useProcessed
            player.setLiveWetActive(useProcessed)
            return
        }
        val target = if (useProcessed && _processedWav.value != null) _processedWav.value else _originalWav.value
        _compareProcessed.value = useProcessed && _processedWav.value != null
        if (target != null) {
            player.swapAbBuffer(target)
            viewModelScope.launch {
                _waveformBars.value = withContext(Dispatchers.Default) {
                    WavCodec.extractWaveformBars(target.samples, 120)
                }
            }
        }
    }

    fun togglePlayback() {
        if (player.isPlaying.value) {
            player.pause()
        } else {
            val wav = if (_liveFxMode.value) {
                _originalWav.value
            } else if (_compareProcessed.value && _processedWav.value != null) {
                _processedWav.value
            } else {
                _originalWav.value
            }
            if (wav != null) {
                if (_liveFxMode.value) {
                    player.setLiveDspParams(_dspParams.value)
                }
                player.play()
            } else {
                _statusToast.value = "Record or import a WAV file first"
            }
        }
    }

    fun playRecordingQuick(entity: RecordingEntity) {
        if (_activeRecording.value?.id == entity.id && player.isPlaying.value) {
            player.pause()
            return
        }
        viewModelScope.launch {
            loadRecordingIntoWorkspace(entity)
            val file = entity.processedPath?.let { File(it) }?.takeIf { it.exists() } ?: File(entity.originalPath)
            if (file.exists()) {
                val wav = withContext(Dispatchers.IO) { WavCodec.readWav(file) }
                player.play(wav)
            }
        }
    }

    fun renameRecording(entity: RecordingEntity, newTitle: String) {
        val clean = newTitle.trim()
        if (clean.isEmpty()) return
        viewModelScope.launch {
            val updated = entity.copy(title = clean)
            repository.updateRecording(updated)
            if (_activeRecording.value?.id == entity.id) {
                _activeRecording.value = updated
            }
            _statusToast.value = "Renamed to $clean"
        }
    }

    fun deleteRecording(entity: RecordingEntity) {
        viewModelScope.launch {
            if (_activeRecording.value?.id == entity.id) {
                player.stop()
                _activeRecording.value = null
                _originalWav.value = null
                _processedWav.value = null
                _editorWav.value = null
                _editorBars.value = emptyList()
                _waveformBars.value = emptyList()
            }
            withContext(Dispatchers.IO) {
                runCatching { File(entity.originalPath).delete() }
                entity.processedPath?.let { runCatching { File(it).delete() } }
            }
            repository.deleteRecording(entity)
            refreshStorageUsage()
            _statusToast.value = "Recording deleted"
        }
    }

    // --- Vocal Presets & DSP Processing ---
    fun selectPreset(preset: VocalPreset) {
        _selectedPresetId.value = preset.id
        _dspParams.value = preset.dsp
        player.setLiveDspParams(preset.dsp)
    }

    fun updateDspParams(transform: (DspChainParams) -> DspChainParams) {
        val next = transform(_dspParams.value)
        _dspParams.value = next
        player.setLiveDspParams(next)
    }

    fun applyPresetToActive(preset: VocalPreset) {
        selectPreset(preset)
        applyDspChainToActive(preset.dsp, label = preset.name, presetId = preset.id)
    }

    fun applyDspChainToActive(
        params: DspChainParams = _dspParams.value,
        label: String = "DSP Chain",
        presetId: String? = params.presetId,
        aiSummary: String? = null
    ) {
        val entity = _activeRecording.value
        val source = _originalWav.value
        if (entity == null || source == null) {
            _statusToast.value = "Select, record, or import an audio file first"
            return
        }
        if (_isProcessing.value) return
        _isProcessing.value = true
        _processingProgress.value = 0f

        viewModelScope.launch {
            try {
                val (processed, stats, outFile, bars) = withContext(Dispatchers.Default) {
                    val result = DspEngine.process(source, params) { prog ->
                        _processingProgress.value = prog
                    }
                    val computedStats = WavCodec.computeStats(result)
                    val dir = File(appContext.filesDir, "recordings").apply { mkdirs() }
                    val file = File(dir, "kobir_proc_${entity.id}_${System.currentTimeMillis()}.wav")
                    val bitDepth = if (entity.bitDepth == 24) BitDepth.PCM_24 else BitDepth.PCM_16
                    WavCodec.writeWav(file, result, bitDepth)
                    val extractedBars = WavCodec.extractWaveformBars(result.samples, 120)
                    Quad(result, computedStats, file, extractedBars)
                }

                // Delete old processed file to keep storage clean, ALWAYS preserving original!
                val oldProc = entity.processedPath
                if (oldProc != null && oldProc != entity.originalPath && oldProc != outFile.absolutePath) {
                    withContext(Dispatchers.IO) { runCatching { File(oldProc).delete() } }
                }

                val updated = entity.copy(
                    processedPath = outFile.absolutePath,
                    presetId = presetId ?: entity.presetId,
                    aiSummary = aiSummary ?: entity.aiSummary
                )
                repository.updateRecording(updated)
                _activeRecording.value = updated
                _processedWav.value = processed
                _processedStats.value = stats
                _compareProcessed.value = true
                _waveformBars.value = bars
                // In Live FX mode keep feeding the DRY source so live DSP isn't applied twice
                if (_liveFxMode.value) {
                    player.setLiveDspParams(params)
                    player.setLiveWetActive(true)
                    player.swapAbBuffer(source)
                } else {
                    player.swapAbBuffer(processed)
                }
                resetEditorFromWav(processed)
                refreshStorageUsage()
                _statusToast.value = "Rendered & saved $label • Original preserved"
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "DSP processing failed", e)
                _statusToast.value = "Processing failed: ${e.localizedMessage ?: "error"}"
            } finally {
                _isProcessing.value = false
                _processingProgress.value = 0f
            }
        }
    }

    // --- Real Firebase AI Logic Enhancement ---
    fun selectAiMode(mode: AiEnhanceMode) {
        _selectedAiMode.value = mode
    }

    fun runAiEnhanceAnalysis() {
        val wav = _originalWav.value
        val stats = _originalStats.value
        if (wav == null || stats == null) {
            _aiState.value = AiUiState.Error("Record or import a vocal take before running AI Enhance.")
            return
        }
        val mode = _selectedAiMode.value
        _aiState.value = AiUiState.Analyzing("Preparing vocal excerpt for AI analysis...")
        viewModelScope.launch {
            try {
                val report = aiEngine.analyzeAndTune(
                    wav = wav,
                    stats = stats,
                    mode = mode,
                    onStatus = { msg -> _aiState.value = AiUiState.Analyzing(msg) }
                )
                _aiState.value = AiUiState.Ready(report)
                _dspParams.value = report.dspParams
                // Automatically apply the AI-prescribed restoration DSP chain!
                applyDspChainToActive(
                    params = report.dspParams,
                    label = mode.label,
                    presetId = "ai_${mode.name.lowercase()}",
                    aiSummary = "${mode.label}: ${report.diagnosisSummary}"
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "AI Enhance analysis failed", e)
                _aiState.value = AiUiState.Error(
                    e.localizedMessage ?: "AI analysis failed. Check connection and try again."
                )
            }
        }
    }

    // --- Audio Editor (Import WAV, Trim, Split, Fade, Region Gain, Undo/Redo) ---
    fun importWavUri(uri: Uri) {
        viewModelScope.launch {
            try {
                val (wav, outFile) = withContext(Dispatchers.IO) {
                    val decoded = WavCodec.readWavFromUri(appContext, uri)
                    val dir = File(appContext.filesDir, "recordings").apply { mkdirs() }
                    val file = File(dir, "kobir_import_${System.currentTimeMillis()}.wav")
                    val bitDepth = if (decoded.sourceBitDepth >= 24) BitDepth.PCM_24 else BitDepth.PCM_16
                    WavCodec.writeWav(file, decoded, bitDepth)
                    decoded to file
                }
                val stamp = SimpleDateFormat("MMM d HH:mm", Locale.US).format(Date())
                val entity = RecordingEntity(
                    title = "Imported WAV $stamp",
                    originalPath = outFile.absolutePath,
                    durationMs = wav.durationMs,
                    sampleRate = wav.sampleRate,
                    bitDepth = if (wav.sourceBitDepth >= 24) 24 else 16,
                    channels = wav.channels
                )
                val id = repository.saveRecording(entity)
                loadRecordingIntoWorkspace(entity.copy(id = id))
                refreshStorageUsage()
                _statusToast.value = "WAV imported (${wav.sampleRate / 1000} kHz, ${entity.bitDepth}-bit)"
            } catch (e: Exception) {
                Log.e(TAG, "WAV import failed", e)
                _statusToast.value = e.localizedMessage ?: "Could not import WAV file"
            }
        }
    }

    private fun resetEditorFromWav(wav: WavData) {
        _editorWav.value = wav
        _editorRegions.value = listOf(EditorRegion(id = 1, startFrame = 0, endFrame = wav.frameCount, label = "Take 1", colorIndex = 0))
        _selectedRegionId.value = 1
        _trimStartFraction.value = 0f
        _trimEndFraction.value = 1f
        _cycleEnabled.value = false
        player.setCycleRange(0, wav.frameCount, enabled = false)
        _editorMarkers.value = emptyList()
        _automationPoints.value = emptyList()
        _undoStack.value = emptyList()
        _redoStack.value = emptyList()
        nextRegionId = 2
        nextMarkerId = 1
        refreshEditorVisuals(wav)
    }

    private fun refreshEditorVisuals(wav: WavData) {
        viewModelScope.launch {
            val (bars, peaksL, peaksR, stats) = withContext(Dispatchers.Default) {
                val b = WavCodec.extractWaveformBars(wav.samples, 140)
                val pL = AudioEditorEngine.extractChannelPeaks(wav, 0, 1200)
                val pR = if (wav.channels >= 2) AudioEditorEngine.extractChannelPeaks(wav, 1, 1200) else emptyList()
                val st = WavCodec.computeStats(wav)
                Quad(b, pL, pR, st)
            }
            _editorBars.value = bars
            _editorPeaksL.value = peaksL
            _editorPeaksR.value = peaksR
            _editorStats.value = stats
        }
    }

    private fun pushUndoSnapshot() {
        val current = _editorWav.value ?: return
        val snap = EditorSnapshot(
            samples = current.samples.copyOf(),
            sampleRate = current.sampleRate,
            channels = current.channels,
            regions = _editorRegions.value.map { it.copy() },
            markers = _editorMarkers.value.map { it.copy() },
            automationPoints = _automationPoints.value.map { it.copy() }
        )
        _undoStack.value = (_undoStack.value + snap).takeLast(16)
        _redoStack.value = emptyList()
    }

    fun setEditorTool(tool: EditorTool) {
        _editorTool.value = tool
        if (tool == EditorTool.AUTOMATION) {
            _automationVisible.value = true
            ensureDefaultAutomationPoints()
        }
    }

    fun toggleRulerMode() {
        _editorRulerMode.value = if (_editorRulerMode.value == EditorRulerMode.TIME) {
            EditorRulerMode.BARS_BEATS
        } else {
            EditorRulerMode.TIME
        }
    }

    fun setEditorBpm(bpm: Float) {
        _editorBpm.value = bpm.coerceIn(50f, 220f)
    }

    fun setEditorZoom(zoom: Float) {
        _editorZoom.value = zoom.coerceIn(1f, 24f)
    }

    fun toggleSnapZeroCrossing() {
        _snapZeroCrossing.value = !_snapZeroCrossing.value
    }

    fun toggleAutomationVisible() {
        val next = !_automationVisible.value
        _automationVisible.value = next
        if (next) ensureDefaultAutomationPoints()
    }

    private fun ensureDefaultAutomationPoints() {
        val wav = _editorWav.value ?: return
        if (_automationPoints.value.isEmpty()) {
            _automationPoints.value = listOf(
                AutomationPoint(0, 0f),
                AutomationPoint(wav.frameCount, 0f)
            )
        }
    }

    fun setTrimRange(start: Float, end: Float) {
        val safeStart = start.coerceIn(0f, 0.96f)
        val safeEnd = end.coerceIn(safeStart + 0.04f, 1f)
        _trimStartFraction.value = safeStart
        _trimEndFraction.value = safeEnd
        val wav = _editorWav.value
        if (wav != null && _cycleEnabled.value) {
            val sF = (safeStart * wav.frameCount).toInt()
            val eF = (safeEnd * wav.frameCount).toInt()
            player.setCycleRange(sF, eF, enabled = true)
        }
    }

    fun toggleCycleLoop() {
        val wav = _editorWav.value ?: return
        val next = !_cycleEnabled.value
        _cycleEnabled.value = next
        val sF = (_trimStartFraction.value * wav.frameCount).toInt()
        val eF = (_trimEndFraction.value * wav.frameCount).toInt()
        player.setCycleRange(sF, eF, enabled = next)
        _statusToast.value = if (next) "Cycle loop ON (${"%.1f".format(_trimStartFraction.value * wav.durationMs / 1000f)}s – ${"%.1f".format(_trimEndFraction.value * wav.durationMs / 1000f)}s)" else "Cycle loop OFF"
    }

    fun selectEditorRegion(regionId: Int) {
        _selectedRegionId.value = regionId
    }

    private fun resolveTargetRange(wav: WavData): Pair<Int, Int> {
        val region = _editorRegions.value.firstOrNull { it.id == _selectedRegionId.value }
        return if (region != null) {
            region.startFrame.coerceIn(0, wav.frameCount) to region.endFrame.coerceIn(0, wav.frameCount)
        } else {
            0 to wav.frameCount
        }
    }

    fun applyTrim() {
        val current = _editorWav.value ?: return
        pushUndoSnapshot()
        viewModelScope.launch {
            val trimmed = withContext(Dispatchers.Default) {
                AudioEditorEngine.trim(current, _trimStartFraction.value, _trimEndFraction.value)
            }
            val bars = withContext(Dispatchers.Default) {
                WavCodec.extractWaveformBars(trimmed.samples, 140)
            }
            _editorWav.value = trimmed
            _editorBars.value = bars
            _editorRegions.value = listOf(EditorRegion(1, 0, trimmed.frameCount, label = "Clip 1"))
            _selectedRegionId.value = 1
            _trimStartFraction.value = 0f
            _trimEndFraction.value = 1f
            player.load(trimmed, keepPosition = false)
            _statusToast.value = "Trimmed to ${"%.1f".format(trimmed.durationMs / 1000f)}s"
        }
    }

    fun applyAutoTrimSilence() {
        val current = _editorWav.value ?: return
        pushUndoSnapshot()
        viewModelScope.launch {
            val trimmed = withContext(Dispatchers.Default) {
                AudioEditorEngine.trimSilence(current, thresholdDb = -38f, paddingMs = 80f)
            }
            if (trimmed.frameCount >= current.frameCount - 10) {
                _statusToast.value = "No leading/trailing silence detected"
                return@launch
            }
            val bars = withContext(Dispatchers.Default) {
                WavCodec.extractWaveformBars(trimmed.samples, 140)
            }
            _editorWav.value = trimmed
            _editorBars.value = bars
            _editorRegions.value = listOf(EditorRegion(1, 0, trimmed.frameCount, label = "Clip 1"))
            _selectedRegionId.value = 1
            _trimStartFraction.value = 0f
            _trimEndFraction.value = 1f
            player.load(trimmed, keepPosition = false)
            _statusToast.value = "Auto-trimmed silence → ${"%.1f".format(trimmed.durationMs / 1000f)}s"
        }
    }

    fun applySplitAtPlayhead() {
        val current = _editorWav.value ?: return
        val dur = current.durationMs.coerceAtLeast(1L)
        val frac = (player.positionMs.value.toFloat() / dur).coerceIn(0.01f, 0.99f)
        splitAtFraction(frac)
    }

    fun splitAtFraction(fraction: Float) {
        val current = _editorWav.value ?: return
        val rawFrame = (fraction.coerceIn(0.01f, 0.99f) * current.frameCount).toInt()
        val splitFrame = if (_snapZeroCrossing.value) {
            AudioEditorEngine.findZeroCrossing(current, rawFrame)
        } else rawFrame
        val updated = AudioEditorEngine.splitRegions(_editorRegions.value, splitFrame, current.frameCount, nextRegionId)
        if (updated.size != _editorRegions.value.size) {
            pushUndoSnapshot()
            nextRegionId++
            _editorRegions.value = updated
            _selectedRegionId.value = updated.firstOrNull { splitFrame in it.startFrame..it.endFrame }?.id ?: updated.lastOrNull()?.id
            _statusToast.value = "Split at ${"%.2f".format(splitFrame.toFloat() / current.sampleRate)}s${if (_snapZeroCrossing.value) " (zero-cross)" else ""}"
        } else {
            _statusToast.value = "Tap inside a clip to split"
        }
    }

    fun applyFadeInToSelected(fadeMs: Float = 400f) {
        val current = _editorWav.value ?: return
        val (sF, eF) = resolveTargetRange(current)
        pushUndoSnapshot()
        viewModelScope.launch {
            val edited = withContext(Dispatchers.Default) {
                AudioEditorEngine.applyFadeIn(current, sF, eF, fadeMs)
            }
            _editorWav.value = edited
            _editorRegions.value = _editorRegions.value.map {
                if (it.id == _selectedRegionId.value) it.copy(fadeInMs = fadeMs) else it
            }
            refreshEditorVisuals(edited)
            player.swapAbBuffer(edited)
            _statusToast.value = "Applied ${fadeMs.toInt()} ms Fade In"
        }
    }

    fun applyFadeOutToSelected(fadeMs: Float = 500f) {
        val current = _editorWav.value ?: return
        val (sF, eF) = resolveTargetRange(current)
        pushUndoSnapshot()
        viewModelScope.launch {
            val edited = withContext(Dispatchers.Default) {
                AudioEditorEngine.applyFadeOut(current, sF, eF, fadeMs)
            }
            _editorWav.value = edited
            _editorRegions.value = _editorRegions.value.map {
                if (it.id == _selectedRegionId.value) it.copy(fadeOutMs = fadeMs) else it
            }
            refreshEditorVisuals(edited)
            player.swapAbBuffer(edited)
            _statusToast.value = "Applied ${fadeMs.toInt()} ms Fade Out"
        }
    }

    fun applyCrossfadeAtPlayhead(crossfadeMs: Float = 100f) {
        val current = _editorWav.value ?: return
        val dur = current.durationMs.coerceAtLeast(1L)
        val frac = (player.positionMs.value.toFloat() / dur).coerceIn(0f, 1f)
        val frame = (frac * current.frameCount).toInt()
        pushUndoSnapshot()
        viewModelScope.launch {
            val edited = withContext(Dispatchers.Default) {
                AudioEditorEngine.applyCrossfadeAt(current, frame, crossfadeMs)
            }
            _editorWav.value = edited
            refreshEditorVisuals(edited)
            player.swapAbBuffer(edited)
            _statusToast.value = "Applied ${crossfadeMs.toInt()} ms crossfade"
        }
    }

    fun applyGainToSelected(gainDb: Float) {
        val current = _editorWav.value ?: return
        val (sF, eF) = resolveTargetRange(current)
        pushUndoSnapshot()
        viewModelScope.launch {
            val edited = withContext(Dispatchers.Default) {
                AudioEditorEngine.applyRegionGain(current, sF, eF, gainDb)
            }
            _editorWav.value = edited
            refreshEditorVisuals(edited)
            player.swapAbBuffer(edited)
            _statusToast.value = "Applied ${if (gainDb >= 0) "+" else ""}${"%.1f".format(gainDb)} dB region gain"
        }
    }

    fun applyNormalizeSelected(targetDb: Float = -1f) {
        val current = _editorWav.value ?: return
        val (sF, eF) = resolveTargetRange(current)
        pushUndoSnapshot()
        viewModelScope.launch {
            val edited = withContext(Dispatchers.Default) {
                AudioEditorEngine.normalizeRange(current, sF, eF, targetDb)
            }
            _editorWav.value = edited
            refreshEditorVisuals(edited)
            player.swapAbBuffer(edited)
            _statusToast.value = "Normalized region to ${"%.1f".format(targetDb)} dBFS"
        }
    }

    fun applyReverseSelected() {
        val current = _editorWav.value ?: return
        val (sF, eF) = resolveTargetRange(current)
        pushUndoSnapshot()
        viewModelScope.launch {
            val edited = withContext(Dispatchers.Default) {
                AudioEditorEngine.reverseRange(current, sF, eF)
            }
            _editorWav.value = edited
            _editorRegions.value = _editorRegions.value.map {
                if (it.id == _selectedRegionId.value) it.copy(reversed = !it.reversed) else it
            }
            refreshEditorVisuals(edited)
            player.swapAbBuffer(edited)
            _statusToast.value = "Reversed selected clip"
        }
    }

    fun applySilenceRange() {
        val current = _editorWav.value ?: return
        val sF = (_trimStartFraction.value * current.frameCount).toInt()
        val eF = (_trimEndFraction.value * current.frameCount).toInt()
        pushUndoSnapshot()
        viewModelScope.launch {
            val edited = withContext(Dispatchers.Default) {
                AudioEditorEngine.silenceRange(current, sF, eF)
            }
            _editorWav.value = edited
            refreshEditorVisuals(edited)
            player.swapAbBuffer(edited)
            _statusToast.value = "Silenced selected range"
        }
    }

    fun applyCutRangeRipple() {
        val current = _editorWav.value ?: return
        val sF = (_trimStartFraction.value * current.frameCount).toInt()
        val eF = (_trimEndFraction.value * current.frameCount).toInt()
        pushUndoSnapshot()
        viewModelScope.launch {
            val edited = withContext(Dispatchers.Default) {
                AudioEditorEngine.cutRange(current, sF, eF)
            }
            _editorWav.value = edited
            _editorRegions.value = listOf(EditorRegion(1, 0, edited.frameCount, label = "Edited 1", colorIndex = 0))
            _selectedRegionId.value = 1
            _trimStartFraction.value = 0f
            _trimEndFraction.value = 1f
            _cycleEnabled.value = false
            player.setCycleRange(0, edited.frameCount, enabled = false)
            refreshEditorVisuals(edited)
            player.load(edited, keepPosition = false)
            _statusToast.value = "Ripple-cut range → ${"%.1f".format(edited.durationMs / 1000f)}s"
        }
    }

    fun copySelectedToClipboard() {
        val current = _editorWav.value ?: return
        val (sF, eF) = resolveTargetRange(current)
        val region = _editorRegions.value.firstOrNull { it.id == _selectedRegionId.value }
        val clip = AudioEditorEngine.extractRange(current, sF, eF)
        _editorClipboard.value = EditorClipboard(clip, region?.label ?: "Clip")
        _statusToast.value = "Copied \"${region?.label ?: "Clip"}\" (${"%.1f".format(clip.durationMs / 1000f)}s)"
    }

    fun pasteClipboardAtPlayhead() {
        val current = _editorWav.value ?: return
        val cb = _editorClipboard.value ?: run {
            _statusToast.value = "Clipboard is empty — copy a clip first"
            return
        }
        val dur = current.durationMs.coerceAtLeast(1L)
        val frac = (player.positionMs.value.toFloat() / dur).coerceIn(0f, 1f)
        val insertFrame = (frac * current.frameCount).toInt()
        pushUndoSnapshot()
        viewModelScope.launch {
            val edited = withContext(Dispatchers.Default) {
                AudioEditorEngine.insertSamplesAt(current, insertFrame, cb.wav)
            }
            val newId = nextRegionId++
            val newRegion = EditorRegion(
                id = newId,
                startFrame = insertFrame,
                endFrame = insertFrame + cb.wav.frameCount,
                label = "${cb.label} Paste",
                colorIndex = newId % 6
            )
            _editorWav.value = edited
            _editorRegions.value = (_editorRegions.value.map { r ->
                if (r.startFrame >= insertFrame) {
                    r.copy(startFrame = r.startFrame + cb.wav.frameCount, endFrame = r.endFrame + cb.wav.frameCount)
                } else r
            } + newRegion).sortedBy { it.startFrame }
            _selectedRegionId.value = newId
            refreshEditorVisuals(edited)
            player.load(edited, keepPosition = true)
            _statusToast.value = "Pasted \"${cb.label}\" at playhead"
        }
    }

    fun duplicateSelectedRegion() {
        val current = _editorWav.value ?: return
        val id = _selectedRegionId.value ?: _editorRegions.value.firstOrNull()?.id ?: return
        pushUndoSnapshot()
        viewModelScope.launch {
            val (edited, updatedRegions) = withContext(Dispatchers.Default) {
                AudioEditorEngine.duplicateRegion(current, _editorRegions.value, id, nextRegionId)
            }
            nextRegionId++
            _editorWav.value = edited
            _editorRegions.value = updatedRegions
            _selectedRegionId.value = updatedRegions.firstOrNull { it.id == nextRegionId - 1 }?.id
            refreshEditorVisuals(edited)
            player.load(edited, keepPosition = true)
            _statusToast.value = "Duplicated region"
        }
    }

    fun deleteSelectedRegion(ripple: Boolean) {
        val current = _editorWav.value ?: return
        val id = _selectedRegionId.value ?: _editorRegions.value.firstOrNull()?.id ?: return
        pushUndoSnapshot()
        viewModelScope.launch {
            val (edited, updatedRegions) = withContext(Dispatchers.Default) {
                AudioEditorEngine.deleteRegion(current, _editorRegions.value, id, ripple)
            }
            _editorWav.value = edited
            _editorRegions.value = updatedRegions
            _selectedRegionId.value = updatedRegions.firstOrNull()?.id
            refreshEditorVisuals(edited)
            player.load(edited, keepPosition = !ripple)
            _statusToast.value = if (ripple) "Ripple-deleted region" else "Silenced region"
        }
    }

    fun renameSelectedRegion(newName: String) {
        val clean = newName.trim()
        if (clean.isEmpty()) return
        val id = _selectedRegionId.value ?: return
        _editorRegions.value = _editorRegions.value.map {
            if (it.id == id) it.copy(label = clean) else it
        }
    }

    fun cycleSelectedRegionColor() {
        val id = _selectedRegionId.value ?: return
        _editorRegions.value = _editorRegions.value.map {
            if (it.id == id) it.copy(colorIndex = (it.colorIndex + 1) % 6) else it
        }
    }

    fun toggleSelectedRegionMute() {
        val current = _editorWav.value ?: return
        val id = _selectedRegionId.value ?: return
        val target = _editorRegions.value.firstOrNull { it.id == id } ?: return
        val nowMuted = !target.muted
        pushUndoSnapshot()
        viewModelScope.launch {
            val edited = if (nowMuted) {
                withContext(Dispatchers.Default) {
                    AudioEditorEngine.silenceRange(current, target.startFrame, target.endFrame)
                }
            } else current
            _editorWav.value = edited
            _editorRegions.value = _editorRegions.value.map {
                if (it.id == id) it.copy(muted = nowMuted) else it
            }
            refreshEditorVisuals(edited)
            player.swapAbBuffer(edited)
            _statusToast.value = if (nowMuted) "Muted \"${target.label}\" (Undo to restore)" else "Unmuted label"
        }
    }

    fun applyStripSilence() {
        val current = _editorWav.value ?: return
        pushUndoSnapshot()
        viewModelScope.launch {
            val found = withContext(Dispatchers.Default) {
                AudioEditorEngine.stripSilenceRegions(current)
            }
            _editorRegions.value = found
            _selectedRegionId.value = found.firstOrNull()?.id
            nextRegionId = (found.maxOfOrNull { it.id } ?: 1) + 1
            _statusToast.value = "Detected ${found.size} phrase regions"
        }
    }

    fun applyPitchShiftSelected(semitones: Float) {
        val current = _editorWav.value ?: return
        val (sF, eF) = resolveTargetRange(current)
        pushUndoSnapshot()
        viewModelScope.launch {
            _statusToast.value = "Pitch shifting..."
            val edited = withContext(Dispatchers.Default) {
                AudioEditorEngine.pitchShiftRange(current, sF, eF, semitones)
            }
            _editorWav.value = edited
            refreshEditorVisuals(edited)
            player.swapAbBuffer(edited)
            _statusToast.value = "Pitch shifted ${if (semitones > 0f) "+" else ""}${"%.1f".format(semitones)} st"
        }
    }

    fun applyTimeStretch(rate: Float) {
        val current = _editorWav.value ?: return
        pushUndoSnapshot()
        viewModelScope.launch {
            _statusToast.value = "Time stretching..."
            val edited = withContext(Dispatchers.Default) {
                AudioEditorEngine.timeStretchPitchSafe(current, rate)
            }
            _editorWav.value = edited
            _editorRegions.value = listOf(EditorRegion(1, 0, edited.frameCount, label = "Stretched", colorIndex = 2))
            _selectedRegionId.value = 1
            _trimStartFraction.value = 0f
            _trimEndFraction.value = 1f
            refreshEditorVisuals(edited)
            player.load(edited, keepPosition = false)
            _statusToast.value = "Time-stretched ${"%.2f".format(rate)}x → ${"%.1f".format(edited.durationMs / 1000f)}s"
        }
    }

    // --- DAW Markers ---
    fun addMarkerAtPlayhead(label: String, colorIndex: Int = 0) {
        val wav = _editorWav.value ?: return
        val dur = wav.durationMs.coerceAtLeast(1L)
        val frac = (player.positionMs.value.toFloat() / dur).coerceIn(0f, 1f)
        val frame = (frac * wav.frameCount).toInt()
        val id = nextMarkerId++
        val marker = EditorMarker(id = id, frame = frame, label = label.trim().ifEmpty { "M$id" }, colorIndex = colorIndex)
        _editorMarkers.value = (_editorMarkers.value + marker).sortedBy { it.frame }
        _statusToast.value = "Added marker \"${marker.label}\""
    }

    fun deleteMarker(id: Int) {
        _editorMarkers.value = _editorMarkers.value.filterNot { it.id == id }
    }

    fun jumpToMarker(marker: EditorMarker) {
        val wav = _editorWav.value ?: return
        val ms = (marker.frame * 1000L) / wav.sampleRate.coerceAtLeast(1)
        player.seekToMs(ms)
    }

    // --- Volume Automation ---
    fun addAutomationPointAt(fraction: Float, gainDb: Float) {
        val wav = _editorWav.value ?: return
        val frame = (fraction.coerceIn(0f, 1f) * wav.frameCount).toInt()
        val clampedDb = gainDb.coerceIn(-24f, 6f)
        val existing = _automationPoints.value.toMutableList()
        val nearIdx = existing.indexOfFirst { kotlin.math.abs(it.frame - frame) < (wav.frameCount * 0.025f).toInt().coerceAtLeast(128) }
        if (nearIdx >= 0) {
            existing[nearIdx] = existing[nearIdx].copy(frame = frame, gainDb = clampedDb)
        } else {
            existing.add(AutomationPoint(frame, clampedDb))
        }
        _automationPoints.value = existing.sortedBy { it.frame }
        _automationVisible.value = true
    }

    fun applyAutomationPreset(kind: String) {
        val wav = _editorWav.value ?: return
        val n = wav.frameCount
        _automationPoints.value = when (kind) {
            "fade_up" -> listOf(
                AutomationPoint(0, -18f),
                AutomationPoint((n * 0.35f).toInt(), 0f),
                AutomationPoint(n, 0f)
            )
            "duck_dip" -> listOf(
                AutomationPoint(0, 0f),
                AutomationPoint((n * 0.3f).toInt(), 0f),
                AutomationPoint((n * 0.45f).toInt(), -9f),
                AutomationPoint((n * 0.65f).toInt(), -9f),
                AutomationPoint((n * 0.8f).toInt(), 0f),
                AutomationPoint(n, 0f)
            )
            "swell" -> listOf(
                AutomationPoint(0, -12f),
                AutomationPoint(n / 2, 3f),
                AutomationPoint(n, -12f)
            )
            else -> listOf(AutomationPoint(0, 0f), AutomationPoint(n, 0f))
        }
        _automationVisible.value = true
        _statusToast.value = "Loaded automation curve"
    }

    fun clearAutomation() {
        _automationPoints.value = emptyList()
    }

    fun bakeAutomationToAudio() {
        val current = _editorWav.value ?: return
        val pts = _automationPoints.value
        if (pts.isEmpty()) {
            _statusToast.value = "Add automation points first"
            return
        }
        pushUndoSnapshot()
        viewModelScope.launch {
            val edited = withContext(Dispatchers.Default) {
                AudioEditorEngine.applyAutomation(current, pts)
            }
            _editorWav.value = edited
            _automationPoints.value = listOf(AutomationPoint(0, 0f), AutomationPoint(edited.frameCount, 0f))
            refreshEditorVisuals(edited)
            player.swapAbBuffer(edited)
            _statusToast.value = "Rendered volume automation into clip"
        }
    }

    fun undoEdit() {
        val stack = _undoStack.value
        val current = _editorWav.value ?: return
        if (stack.isEmpty()) return
        val prev = stack.last()
        val redoSnap = EditorSnapshot(
            current.samples.copyOf(),
            current.sampleRate,
            current.channels,
            _editorRegions.value.map { it.copy() },
            _editorMarkers.value.map { it.copy() },
            _automationPoints.value.map { it.copy() }
        )
        _undoStack.value = stack.dropLast(1)
        _redoStack.value = (_redoStack.value + redoSnap).takeLast(16)
        restoreSnapshot(prev)
    }

    fun redoEdit() {
        val stack = _redoStack.value
        val current = _editorWav.value ?: return
        if (stack.isEmpty()) return
        val next = stack.last()
        val undoSnap = EditorSnapshot(
            current.samples.copyOf(),
            current.sampleRate,
            current.channels,
            _editorRegions.value.map { it.copy() },
            _editorMarkers.value.map { it.copy() },
            _automationPoints.value.map { it.copy() }
        )
        _redoStack.value = stack.dropLast(1)
        _undoStack.value = (_undoStack.value + undoSnap).takeLast(16)
        restoreSnapshot(next)
    }

    private fun restoreSnapshot(snap: EditorSnapshot) {
        val wav = WavData(snap.samples, snap.sampleRate, snap.channels)
        _editorWav.value = wav
        _editorRegions.value = snap.regions
        _editorMarkers.value = snap.markers
        _automationPoints.value = snap.automationPoints
        _selectedRegionId.value = snap.regions.firstOrNull()?.id
        player.load(wav, keepPosition = false)
        refreshEditorVisuals(wav)
    }

    fun saveEditedAudio() {
        val entity = _activeRecording.value ?: return
        val edited = _editorWav.value ?: return
        viewModelScope.launch {
            val outFile = withContext(Dispatchers.IO) {
                val dir = File(appContext.filesDir, "recordings").apply { mkdirs() }
                val file = File(dir, "kobir_edit_${entity.id}_${System.currentTimeMillis()}.wav")
                val bitDepth = if (entity.bitDepth == 24) BitDepth.PCM_24 else BitDepth.PCM_16
                WavCodec.writeWav(file, edited, bitDepth)
                file
            }
            val updated = entity.copy(
                processedPath = outFile.absolutePath,
                durationMs = edited.durationMs
            )
            repository.updateRecording(updated)
            _activeRecording.value = updated
            _processedWav.value = edited
            _processedStats.value = withContext(Dispatchers.Default) { WavCodec.computeStats(edited) }
            _compareProcessed.value = true
            _waveformBars.value = _editorBars.value
            refreshStorageUsage()
            _statusToast.value = "Edited master saved • Original intact"
        }
    }

    // --- Export & Share ---
    fun openExportSheet(entity: RecordingEntity? = _activeRecording.value) {
        if (entity == null) {
            _statusToast.value = "No recording selected to export"
            return
        }
        _lastExportResult.value = null
        _exportTarget.value = entity
    }

    fun dismissExportSheet() {
        _exportTarget.value = null
    }

    fun performExport(exportSettings: ExportSettings, shareAfter: Boolean) {
        val entity = _exportTarget.value ?: return
        if (_isExporting.value) return
        _isExporting.value = true
        viewModelScope.launch {
            try {
                val result = withContext(Dispatchers.IO) {
                    val filePath = entity.processedPath?.takeIf { File(it).exists() } ?: entity.originalPath
                    val sourceWav = WavCodec.readWav(File(filePath))
                    ExportManager.exportAudio(appContext, sourceWav, entity.title, exportSettings)
                }
                _lastExportResult.value = result
                refreshStorageUsage()
                _statusToast.value = "Exported ${exportSettings.format.label} (${result.sizeBytes / 1024} KB)"
                if (shareAfter) {
                    ExportManager.shareExport(
                        appContext,
                        result.shareUri,
                        exportSettings.format.mimeType,
                        entity.title
                    )
                }
            } catch (e: Exception) {
                Log.e(TAG, "Export failed", e)
                _statusToast.value = "Export failed: ${e.localizedMessage ?: "error"}"
            } finally {
                _isExporting.value = false
            }
        }
    }

    fun refreshStorageUsage() {
        viewModelScope.launch(Dispatchers.IO) {
            val recBytes = File(appContext.filesDir, "recordings").walkTopDown().filter { it.isFile }.sumOf { it.length() }
            val expBytes = File(appContext.filesDir, "exports").walkTopDown().filter { it.isFile }.sumOf { it.length() }
            _storageUsageBytes.value = recBytes + expBytes
        }
    }

    // --- Custom User Presets ---
    fun saveCurrentAsCustomPreset(name: String) {
        val clean = name.trim()
        if (clean.isEmpty()) {
            _statusToast.value = "Enter a preset name first"
            return
        }
        val id = "user_${System.currentTimeMillis()}"
        val entry = CustomVocalPreset(
            id = id,
            name = clean,
            createdAtMs = System.currentTimeMillis(),
            dsp = _dspParams.value.copy(presetId = id)
        )
        val updated = listOf(entry) + _customPresets.value
        _customPresets.value = updated
        _selectedPresetId.value = id
        viewModelScope.launch(Dispatchers.IO) {
            presetStore.saveAll(updated)
        }
        _statusToast.value = "Saved custom preset \"$clean\""
    }

    fun loadCustomPreset(preset: CustomVocalPreset) {
        _selectedPresetId.value = preset.id
        _dspParams.value = preset.dsp
        player.setLiveDspParams(preset.dsp)
        _statusToast.value = "Loaded \"${preset.name}\""
    }

    fun deleteCustomPreset(id: String) {
        val updated = _customPresets.value.filterNot { it.id == id }
        _customPresets.value = updated
        viewModelScope.launch(Dispatchers.IO) {
            presetStore.saveAll(updated)
        }
        _statusToast.value = "Custom preset deleted"
    }

    // --- Mix Studio (Voice + Music Console) ---
    fun syncMixVoiceFromActive() {
        val voice = _processedWav.value ?: _originalWav.value
        mixEngine.loadTracks(voice, _musicWav.value)
        mixEngine.updateParams(_mixParams.value)
    }

    fun importMusicUri(uri: Uri, titleHint: String? = null) {
        viewModelScope.launch {
            try {
                _statusToast.value = "Decoding music track..."
                val decoded = withContext(Dispatchers.IO) {
                    AudioFileDecoder.decodeFromUri(appContext, uri)
                }
                _musicWav.value = decoded
                _musicTitle.value = titleHint ?: "Imported Track"
                val voice = _processedWav.value ?: _originalWav.value
                mixEngine.loadTracks(voice, decoded)
                mixEngine.updateParams(_mixParams.value)
                _statusToast.value = "Loaded music (${decoded.durationMs / 1000}s)"
            } catch (e: Exception) {
                Log.e(TAG, "Music import failed", e)
                _statusToast.value = e.localizedMessage ?: "Could not decode music file"
            }
        }
    }

    fun clearMusicTrack() {
        mixEngine.pause()
        _musicWav.value = null
        _musicTitle.value = null
        mixEngine.loadTracks(_processedWav.value ?: _originalWav.value, null)
    }

    fun updateMixParams(transform: (MixParams) -> MixParams) {
        val next = transform(_mixParams.value)
        _mixParams.value = next
        mixEngine.updateParams(next)
    }

    fun startOverdubRecording() {
        player.pause()
        val music = _musicWav.value
        if (music != null) {
            mixEngine.loadTracks(null, music)
            mixEngine.updateParams(_mixParams.value.copy(voiceMuted = true))
            mixEngine.seekToMs(0L)
            mixEngine.play()
        }
        val started = recorder.startRecording(activeFormatConfig())
        _isOverdubRecording.value = started
        if (started) {
            _statusToast.value = if (music != null) "Overdub recording with music..." else "Recording vocal track..."
        } else if (music != null) {
            mixEngine.pause()
        }
    }

    fun stopOverdubRecording() {
        viewModelScope.launch {
            mixEngine.pause()
            _isOverdubRecording.value = false
            val finished = recorder.stopRecording() ?: run {
                _statusToast.value = "Take too short to save"
                syncMixVoiceFromActive()
                return@launch
            }
            val stamp = SimpleDateFormat("MMM d HH:mm", Locale.US).format(Date())
            val entity = RecordingEntity(
                title = "Overdub Vocal $stamp",
                originalPath = finished.file.absolutePath,
                durationMs = finished.durationMs,
                sampleRate = finished.sampleRate,
                bitDepth = finished.bitDepth.bits,
                channels = finished.channels.count
            )
            val id = repository.saveRecording(entity)
            val saved = entity.copy(id = id)
            _activeRecording.value = saved
            val wav = withContext(Dispatchers.IO) { WavCodec.readWav(finished.file) }
            _originalWav.value = wav
            _processedWav.value = null
            _compareProcessed.value = false
            mixEngine.loadTracks(wav, _musicWav.value)
            mixEngine.updateParams(_mixParams.value)
            refreshStorageUsage()
            _statusToast.value = "Overdub saved & loaded into mixer!"
        }
    }

    fun bounceAndExportMix(format: ExportFormat, shareAfter: Boolean) {
        val voice = _processedWav.value ?: _originalWav.value
        val music = _musicWav.value
        if (voice == null && music == null) {
            _statusToast.value = "Load a voice or music track first"
            return
        }
        if (_isMixingExport.value) return
        _isMixingExport.value = true
        mixEngine.pause()
        viewModelScope.launch {
            try {
                val (mixed, exportResult) = withContext(Dispatchers.IO) {
                    val sr = voice?.sampleRate ?: music?.sampleRate ?: 48000
                    val stereo = MixAudioEngine.renderMixdown(voice, music, _mixParams.value, sr)
                    val stamp = SimpleDateFormat("MMM d HH:mm", Locale.US).format(Date())
                    val title = "Kobir Mix $stamp"
                    val cfg = ExportSettings(
                        format = format,
                        sampleRate = sr,
                        bitDepth = BitDepth.PCM_24,
                        channels = ChannelMode.STEREO,
                        mp3BitrateKbps = 256,
                        normalize = false
                    )
                    val res = ExportManager.exportAudio(appContext, stereo, title, cfg)
                    stereo to res
                }
                // Also save mixdown into local library
                val stamp = SimpleDateFormat("MMM d HH:mm", Locale.US).format(Date())
                val dir = File(appContext.filesDir, "recordings").apply { mkdirs() }
                val savedFile = File(dir, "kobir_mix_${System.currentTimeMillis()}.wav")
                withContext(Dispatchers.IO) { WavCodec.writeWav(savedFile, mixed, BitDepth.PCM_16) }
                repository.saveRecording(
                    RecordingEntity(
                        title = "Mixdown $stamp",
                        originalPath = savedFile.absolutePath,
                        durationMs = mixed.durationMs,
                        sampleRate = mixed.sampleRate,
                        bitDepth = 16,
                        channels = 2
                    )
                )
                refreshStorageUsage()
                _statusToast.value = "Mixed ${format.label} exported (${exportResult.sizeBytes / 1024} KB)"
                if (shareAfter) {
                    ExportManager.shareExport(
                        appContext,
                        exportResult.shareUri,
                        format.mimeType,
                        "Kobir Studio Mix"
                    )
                }
            } catch (e: Exception) {
                Log.e(TAG, "Mixdown export failed", e)
                _statusToast.value = "Mix export failed: ${e.localizedMessage ?: "error"}"
            } finally {
                _isMixingExport.value = false
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        recorder.release()
        player.release()
        mixEngine.release()
        daw.release()
    }

    private data class Quad<A, B, C, D>(val a: A, val b: B, val c: C, val d: D)
}
