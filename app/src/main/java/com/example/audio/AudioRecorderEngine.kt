package com.example.audio

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import android.os.Build
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.sqrt

enum class RecordingPhase {
    IDLE, RECORDING, PAUSED
}

data class FinishedRecording(
    val file: File,
    val sampleRate: Int,
    val bitDepth: BitDepth,
    val channels: ChannelMode,
    val durationMs: Long
)

/**
 * Real microphone recording engine built on Android AudioRecord.
 * Computes genuine IEC-style ballistic VU meter levels, peak hold, clipping detection,
 * live waveform bars, and writes lossless PCM 16-bit or 24-bit WAV files.
 */
class AudioRecorderEngine(private val context: Context) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var audioRecord: AudioRecord? = null
    private var recordingJob: Job? = null
    private var monitorJob: Job? = null

    private val isCapturing = AtomicBoolean(false)
    private val isPausedFlag = AtomicBoolean(false)
    private val isMonitoring = AtomicBoolean(false)
    private val headphoneMonitorFlag = AtomicBoolean(false)
    private var monitorOutTrack: AudioTrack? = null

    private var currentFile: File? = null
    private var currentOut: BufferedOutputStream? = null
    private var activeConfig = AudioFormatConfig()
    private var recordedFrames = 0L
    private var clipHoldUntilMs = 0L
    private var peakHoldDb = -60f
    private var peakHoldAtMs = 0L
    private var vuLinear = 0f

    private val waveformDeque = ArrayDeque<Float>(120)

    private val _phase = MutableStateFlow(RecordingPhase.IDLE)
    val phase: StateFlow<RecordingPhase> = _phase.asStateFlow()

    private val _elapsedMs = MutableStateFlow(0L)
    val elapsedMs: StateFlow<Long> = _elapsedMs.asStateFlow()

    private val _telemetry = MutableStateFlow(MeterTelemetry())
    val telemetry: StateFlow<MeterTelemetry> = _telemetry.asStateFlow()

    private val _inputGainDb = MutableStateFlow(0f)
    val inputGainDb: StateFlow<Float> = _inputGainDb.asStateFlow()

    private val _selectedDeviceId = MutableStateFlow<Int?>(null)
    val selectedDeviceId: StateFlow<Int?> = _selectedDeviceId.asStateFlow()

    private val _availableMics = MutableStateFlow<List<MicrophoneOption>>(emptyList())
    val availableMics: StateFlow<List<MicrophoneOption>> = _availableMics.asStateFlow()

    private val _errorMessage = MutableStateFlow<String?>(null)
    val errorMessage: StateFlow<String?> = _errorMessage.asStateFlow()

    private val _supports24BitCapture = MutableStateFlow(Build.VERSION.SDK_INT >= Build.VERSION_CODES.S)
    val supports24BitCapture: StateFlow<Boolean> = _supports24BitCapture.asStateFlow()

    private val _headphoneMonitorEnabled = MutableStateFlow(false)
    val headphoneMonitorEnabled: StateFlow<Boolean> = _headphoneMonitorEnabled.asStateFlow()

    init {
        refreshMicrophones()
    }

    fun setHeadphoneMonitorEnabled(enabled: Boolean) {
        headphoneMonitorFlag.set(enabled)
        _headphoneMonitorEnabled.value = enabled
        if (!enabled) {
            releaseMonitorTrack()
        }
    }

    fun setInputGainDb(gainDb: Float) {
        _inputGainDb.value = gainDb.coerceIn(-12f, 24f)
    }

    fun selectMicrophone(deviceId: Int?) {
        _selectedDeviceId.value = deviceId
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            val device = findDeviceById(deviceId)
            audioRecord?.preferredDevice = device
        }
    }

    fun clearError() {
        _errorMessage.value = null
    }

    fun resetClipIndicator() {
        clipHoldUntilMs = 0L
        _telemetry.value = _telemetry.value.copy(isClipping = false, peakHoldDb = -60f)
        peakHoldDb = -60f
    }

    fun refreshMicrophones() {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val list = mutableListOf<MicrophoneOption>()
        list.add(MicrophoneOption(id = -1, name = "System Default Mic", typeLabel = "Auto"))
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            val inputs = am.getDevices(AudioManager.GET_DEVICES_INPUTS)
            for (d in inputs) {
                val typeLabel = when (d.type) {
                    AudioDeviceInfo.TYPE_BUILTIN_MIC -> "Built-in"
                    AudioDeviceInfo.TYPE_WIRED_HEADSET -> "Wired Headset"
                    AudioDeviceInfo.TYPE_BLUETOOTH_SCO, AudioDeviceInfo.TYPE_BLE_HEADSET -> "Bluetooth"
                    AudioDeviceInfo.TYPE_USB_DEVICE, AudioDeviceInfo.TYPE_USB_HEADSET -> "USB Interface"
                    else -> "External Input"
                }
                val productName = d.productName?.toString()?.takeIf { it.isNotBlank() } ?: typeLabel
                list.add(MicrophoneOption(id = d.id, name = productName, typeLabel = typeLabel))
            }
        }
        _availableMics.value = list
    }

    private fun findDeviceById(deviceId: Int?): AudioDeviceInfo? {
        if (deviceId == null || deviceId < 0 || Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return null
        val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        return am.getDevices(AudioManager.GET_DEVICES_INPUTS).firstOrNull { it.id == deviceId }
    }

    /**
     * Live input metering when idle so the real analog VU meter responds immediately to the mic.
     */
    @SuppressLint("MissingPermission")
    fun startMonitoring(config: AudioFormatConfig) {
        if (isCapturing.get() || isMonitoring.get()) return
        isMonitoring.set(true)
        monitorJob = scope.launch {
            val channelMask = AudioFormat.CHANNEL_IN_MONO
            val minBuf = AudioRecord.getMinBufferSize(
                config.sampleRate,
                channelMask,
                AudioFormat.ENCODING_PCM_16BIT
            )
            if (minBuf <= 0) {
                isMonitoring.set(false)
                return@launch
            }
            var rec: AudioRecord? = null
            try {
                rec = createSafeAudioRecord(config.sampleRate, channelMask, AudioFormat.ENCODING_PCM_16BIT, max(minBuf * 2, 4096))
                if (rec == null || rec.state != AudioRecord.STATE_INITIALIZED) {
                    isMonitoring.set(false)
                    return@launch
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                    rec.preferredDevice = findDeviceById(_selectedDeviceId.value)
                }
                rec.startRecording()
                val shortBuf = ShortArray(1024)
                val floatBuf = FloatArray(1024)
                while (isActive && isMonitoring.get() && !isCapturing.get()) {
                    val read = rec.read(shortBuf, 0, shortBuf.size)
                    if (read > 0) {
                        val gain = DspEngine.dbToLinear(_inputGainDb.value)
                        for (i in 0 until read) {
                            floatBuf[i] = (shortBuf[i] / 32768f) * gain
                        }
                        updateMeterFromFloat(floatBuf, read, config.sampleRate, pushWaveform = false)
                    }
                }
            } catch (_: Exception) {
                // Silent fail for background idle monitor; explicit startRecording surfaces errors
            } finally {
                try {
                    rec?.stop()
                } catch (_: Exception) {}
                rec?.release()
                isMonitoring.set(false)
            }
        }
    }

    fun stopMonitoring() {
        isMonitoring.set(false)
        monitorJob?.cancel()
        monitorJob = null
    }

    @SuppressLint("MissingPermission")
    fun startRecording(config: AudioFormatConfig): Boolean {
        stopMonitoring()
        if (isCapturing.get()) return false
        _errorMessage.value = null
        activeConfig = config

        val requestedChannels = if (config.channels == ChannelMode.STEREO) {
            AudioFormat.CHANNEL_IN_STEREO
        } else {
            AudioFormat.CHANNEL_IN_MONO
        }

        // Try float capture for true 24-bit headroom on supported Android devices
        val wantFloat = config.bitDepth == BitDepth.PCM_24 && Build.VERSION.SDK_INT >= Build.VERSION_CODES.M
        var encoding = if (wantFloat) AudioFormat.ENCODING_PCM_FLOAT else AudioFormat.ENCODING_PCM_16BIT
        var actualChannels = requestedChannels
        var actualChannelCount = config.channels.count

        var minBuf = AudioRecord.getMinBufferSize(config.sampleRate, actualChannels, encoding)
        if (minBuf <= 0 && wantFloat) {
            encoding = AudioFormat.ENCODING_PCM_16BIT
            minBuf = AudioRecord.getMinBufferSize(config.sampleRate, actualChannels, encoding)
        }
        if (minBuf <= 0 && actualChannels == AudioFormat.CHANNEL_IN_STEREO) {
            actualChannels = AudioFormat.CHANNEL_IN_MONO
            actualChannelCount = 1
            minBuf = AudioRecord.getMinBufferSize(config.sampleRate, actualChannels, encoding)
        }
        if (minBuf <= 0) {
            _errorMessage.value = "Selected audio format is unsupported on this microphone."
            return false
        }

        var rec = createSafeAudioRecord(config.sampleRate, actualChannels, encoding, max(minBuf * 3, 8192))
        if ((rec == null || rec.state != AudioRecord.STATE_INITIALIZED) && encoding == AudioFormat.ENCODING_PCM_FLOAT) {
            rec?.release()
            encoding = AudioFormat.ENCODING_PCM_16BIT
            minBuf = AudioRecord.getMinBufferSize(config.sampleRate, actualChannels, encoding)
            rec = createSafeAudioRecord(config.sampleRate, actualChannels, encoding, max(minBuf * 3, 8192))
        }
        if (rec == null || rec.state != AudioRecord.STATE_INITIALIZED) {
            rec?.release()
            _errorMessage.value = "Unable to initialize AudioRecord microphone input."
            return false
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            rec.preferredDevice = findDeviceById(_selectedDeviceId.value)
        }

        val dir = File(context.filesDir, "recordings").apply { mkdirs() }
        val file = File(dir, "kobir_take_${System.currentTimeMillis()}.wav")
        val bos = BufferedOutputStream(FileOutputStream(file), 65536)
        // Reserve 44-byte WAV header to patch cleanly on stop
        bos.write(WavCodec.buildWavHeader(0, config.sampleRate, actualChannelCount, config.bitDepth.bits))

        audioRecord = rec
        currentFile = file
        currentOut = bos
        activeConfig = config.copy(channels = if (actualChannelCount == 2) ChannelMode.STEREO else ChannelMode.MONO)
        recordedFrames = 0L
        peakHoldDb = -60f
        vuLinear = 0f
        waveformDeque.clear()
        isPausedFlag.set(false)
        isCapturing.set(true)
        _elapsedMs.value = 0L
        _phase.value = RecordingPhase.RECORDING

        val finalEncoding = encoding
        val finalChCount = actualChannelCount
        val outBitDepth = config.bitDepth
        val sr = config.sampleRate

        recordingJob = scope.launch {
            try {
                rec.startRecording()
                if (finalEncoding == AudioFormat.ENCODING_PCM_FLOAT && Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                    val floatBuf = FloatArray(1024)
                    val byteBuf = ByteArray(1024 * 3)
                    val monPcm = ShortArray(1024)
                    while (isActive && isCapturing.get()) {
                        val read = rec.read(floatBuf, 0, floatBuf.size, AudioRecord.READ_BLOCKING)
                        if (read > 0) {
                            val gain = DspEngine.dbToLinear(_inputGainDb.value)
                            for (i in 0 until read) {
                                floatBuf[i] = (floatBuf[i] * gain)
                            }
                            if (headphoneMonitorFlag.get()) {
                                writeMonitorAudio(sr, finalChCount, floatBuf, read, monPcm)
                            }
                            updateMeterFromFloat(floatBuf, read, sr, pushWaveform = !isPausedFlag.get())
                            if (!isPausedFlag.get()) {
                                val byteCount = packSamples(floatBuf, read, outBitDepth, byteBuf)
                                currentOut?.write(byteBuf, 0, byteCount)
                                recordedFrames += read / finalChCount
                                _elapsedMs.value = (recordedFrames * 1000L) / sr
                            }
                        }
                    }
                } else {
                    val shortBuf = ShortArray(1024)
                    val floatBuf = FloatArray(1024)
                    val byteBuf = ByteArray(1024 * 3)
                    val monPcm = ShortArray(1024)
                    while (isActive && isCapturing.get()) {
                        val read = rec.read(shortBuf, 0, shortBuf.size)
                        if (read > 0) {
                            val gain = DspEngine.dbToLinear(_inputGainDb.value)
                            for (i in 0 until read) {
                                floatBuf[i] = (shortBuf[i] / 32768f) * gain
                            }
                            if (headphoneMonitorFlag.get()) {
                                writeMonitorAudio(sr, finalChCount, floatBuf, read, monPcm)
                            }
                            updateMeterFromFloat(floatBuf, read, sr, pushWaveform = !isPausedFlag.get())
                            if (!isPausedFlag.get()) {
                                val byteCount = packSamples(floatBuf, read, outBitDepth, byteBuf)
                                currentOut?.write(byteBuf, 0, byteCount)
                                recordedFrames += read / finalChCount
                                _elapsedMs.value = (recordedFrames * 1000L) / sr
                            }
                        }
                    }
                }
            } catch (e: Exception) {
                _errorMessage.value = e.localizedMessage ?: "Recording interrupted."
            } finally {
                releaseMonitorTrack()
            }
        }
        return true
    }

    fun pauseRecording() {
        if (_phase.value == RecordingPhase.RECORDING) {
            isPausedFlag.set(true)
            _phase.value = RecordingPhase.PAUSED
        }
    }

    fun resumeRecording() {
        if (_phase.value == RecordingPhase.PAUSED) {
            isPausedFlag.set(false)
            _phase.value = RecordingPhase.RECORDING
        }
    }

    suspend fun stopRecording(): FinishedRecording? {
        if (!isCapturing.get()) return null
        isCapturing.set(false)
        isPausedFlag.set(false)
        recordingJob?.join()
        recordingJob = null

        val rec = audioRecord
        audioRecord = null
        try {
            rec?.stop()
        } catch (_: Exception) {}
        rec?.release()

        val out = currentOut
        currentOut = null
        try {
            out?.flush()
            out?.close()
        } catch (_: Exception) {}

        val file = currentFile
        currentFile = null
        val duration = (recordedFrames * 1000L) / activeConfig.sampleRate.coerceAtLeast(1)
        _phase.value = RecordingPhase.IDLE

        if (file != null && file.exists() && recordedFrames > 0L) {
            WavCodec.patchWavHeader(
                file = file,
                sampleRate = activeConfig.sampleRate,
                channels = activeConfig.channels.count,
                bitsPerSample = activeConfig.bitDepth.bits
            )
            return FinishedRecording(
                file = file,
                sampleRate = activeConfig.sampleRate,
                bitDepth = activeConfig.bitDepth,
                channels = activeConfig.channels,
                durationMs = duration
            )
        } else {
            file?.delete()
            return null
        }
    }

    suspend fun retakeRecording() {
        val finished = stopRecording()
        finished?.file?.delete()
        waveformDeque.clear()
        _elapsedMs.value = 0L
        _telemetry.value = MeterTelemetry()
    }

    fun release() {
        stopMonitoring()
        releaseMonitorTrack()
        isCapturing.set(false)
        recordingJob?.cancel()
        try {
            audioRecord?.stop()
        } catch (_: Exception) {}
        audioRecord?.release()
        audioRecord = null
        try {
            currentOut?.close()
        } catch (_: Exception) {}
    }

    private fun writeMonitorAudio(sampleRate: Int, channels: Int, floatBuf: FloatArray, count: Int, outPcm: ShortArray) {
        val chMask = if (channels == 2) AudioFormat.CHANNEL_OUT_STEREO else AudioFormat.CHANNEL_OUT_MONO
        val track = monitorOutTrack ?: run {
            val minBuf = AudioTrack.getMinBufferSize(sampleRate, chMask, AudioFormat.ENCODING_PCM_16BIT)
            if (minBuf <= 0) return
            AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setSampleRate(sampleRate)
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setChannelMask(chMask)
                        .build()
                )
                .setBufferSizeInBytes(max(minBuf, 2048))
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()
                .also {
                    it.play()
                    monitorOutTrack = it
                }
        }
        for (i in 0 until count) {
            outPcm[i] = (floatBuf[i].coerceIn(-1f, 1f) * 32767f).toInt().coerceIn(-32768, 32767).toShort()
        }
        runCatching { track.write(outPcm, 0, count) }
    }

    private fun releaseMonitorTrack() {
        val t = monitorOutTrack ?: return
        monitorOutTrack = null
        runCatching {
            t.pause()
            t.flush()
            t.stop()
        }
        t.release()
    }

    @SuppressLint("MissingPermission")
    private fun createSafeAudioRecord(
        sampleRate: Int,
        channelMask: Int,
        encoding: Int,
        bufferSize: Int
    ): AudioRecord? {
        // UNPROCESSED captures clean studio mic signal on supported hardware; fallback to MIC
        val sources = listOf(MediaRecorder.AudioSource.UNPROCESSED, MediaRecorder.AudioSource.MIC)
        for (source in sources) {
            try {
                val rec = AudioRecord(source, sampleRate, channelMask, encoding, bufferSize)
                if (rec.state == AudioRecord.STATE_INITIALIZED) {
                    return rec
                }
                rec.release()
            } catch (_: Exception) {}
        }
        return null
    }

    private fun packSamples(
        src: FloatArray,
        count: Int,
        bitDepth: BitDepth,
        dst: ByteArray
    ): Int {
        var outIdx = 0
        for (i in 0 until count) {
            val s = src[i].coerceIn(-1f, 1f)
            if (bitDepth == BitDepth.PCM_24) {
                val intVal = (s * 8388607f).toInt().coerceIn(-8388608, 8388607)
                dst[outIdx++] = (intVal and 0xFF).toByte()
                dst[outIdx++] = ((intVal ushr 8) and 0xFF).toByte()
                dst[outIdx++] = ((intVal ushr 16) and 0xFF).toByte()
            } else {
                val shortVal = (s * 32767f).toInt().coerceIn(-32768, 32767)
                dst[outIdx++] = (shortVal and 0xFF).toByte()
                dst[outIdx++] = ((shortVal ushr 8) and 0xFF).toByte()
            }
        }
        return outIdx
    }

    private fun updateMeterFromFloat(
        samples: FloatArray,
        count: Int,
        sampleRate: Int,
        pushWaveform: Boolean
    ) {
        var sumSq = 0.0
        var peak = 0f
        var clippedCount = 0
        for (i in 0 until count) {
            val v = samples[i]
            val a = abs(v)
            if (a > peak) peak = a
            if (a >= 0.985f) clippedCount++
            sumSq += v.toDouble() * v.toDouble()
        }
        val rms = sqrt(sumSq / count.coerceAtLeast(1)).toFloat()
        val rmsDb = (20f * log10(max(rms, 1e-5f))).coerceIn(-60f, 3f)
        val peakDb = (20f * log10(max(peak, 1e-5f))).coerceIn(-60f, 3f)

        // True analog VU ballistics: ~300ms integration time constant calibrated to -18 dBFS = 0 VU
        val dtSec = count.toFloat() / sampleRate.coerceAtLeast(1)
        val alpha = 1f - exp(-dtSec / 0.14f)
        val calibratedTarget = (rms * 4.5f).coerceIn(0f, 1.45f)
        vuLinear += alpha * (calibratedTarget - vuLinear)
        val vuDb = (20f * log10(max(vuLinear, 0.05f))).coerceIn(-20f, 3f)

        val now = System.currentTimeMillis()
        if (peakDb >= peakHoldDb || now - peakHoldAtMs > 1800L) {
            peakHoldDb = peakDb
            peakHoldAtMs = now
        } else {
            peakHoldDb = (peakHoldDb - dtSec * 8f).coerceAtLeast(peakDb)
        }

        if (clippedCount >= 2 || peak >= 0.99f) {
            clipHoldUntilMs = now + 2200L
        }

        if (pushWaveform) {
            synchronized(waveformDeque) {
                if (waveformDeque.size >= 110) waveformDeque.removeFirst()
                waveformDeque.addLast(peak.coerceIn(0.03f, 1f))
            }
        }
        val bars = synchronized(waveformDeque) { waveformDeque.toList() }

        _telemetry.value = MeterTelemetry(
            rmsDb = rmsDb,
            peakDb = peakDb,
            vuDb = vuDb,
            peakHoldDb = peakHoldDb,
            isClipping = now < clipHoldUntilMs,
            waveformBars = bars
        )
    }
}
