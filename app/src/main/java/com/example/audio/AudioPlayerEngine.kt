package com.example.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Low-latency PCM AudioTrack player supporting:
 * 1. Seamless Original vs Processed A/B switching for rendered WAVs
 * 2. Real-time streaming DSP processing (live EQ, Compressor, Noise Gate, De-Esser,
 *    Saturation, Exciter, Reverb, Delay, Normalize, Limiter) with zero restart!
 * 3. Optional continuous looping for comfortable knob dialing by ear
 * 4. Real-time VU meter & compressor gain-reduction telemetry
 */
class AudioPlayerEngine {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var playJob: Job? = null
    private var track: AudioTrack? = null

    private val activeBufferRef = AtomicReference<WavData?>(null)
    private val activeDryPeakRef = AtomicReference(1f)
    private val playFrame = AtomicInteger(0)
    private val isPlayingFlag = AtomicBoolean(false)

    // Real-time DSP state shared lock-free with playback thread
    private val liveDspEnabledFlag = AtomicBoolean(false)
    private val liveWetActiveFlag = AtomicBoolean(true)
    private val loopEnabledFlag = AtomicBoolean(false)
    private val cycleEnabledFlag = AtomicBoolean(false)
    private val cycleStartFrame = AtomicInteger(0)
    private val cycleEndFrame = AtomicInteger(0)
    private val playbackRateRef = AtomicReference(1.0f)
    private val liveParamsRef = AtomicReference<DspChainParams?>(null)
    private val resetDspPending = AtomicBoolean(false)
    private var realtimeProcessor: RealtimeDspProcessor? = null
    private val spectrumAnalyzer = SpectrumAnalyzer(binCount = 48)
    private val lufsTracker = LufsTracker()

    private val _isPlaying = MutableStateFlow(false)
    val isPlaying: StateFlow<Boolean> = _isPlaying.asStateFlow()

    private val _positionMs = MutableStateFlow(0L)
    val positionMs: StateFlow<Long> = _positionMs.asStateFlow()

    private val _durationMs = MutableStateFlow(0L)
    val durationMs: StateFlow<Long> = _durationMs.asStateFlow()

    private val _telemetry = MutableStateFlow(MeterTelemetry())
    val telemetry: StateFlow<MeterTelemetry> = _telemetry.asStateFlow()

    private val _liveDspEnabled = MutableStateFlow(false)
    val liveDspEnabled: StateFlow<Boolean> = _liveDspEnabled.asStateFlow()

    private val _liveWetActive = MutableStateFlow(true)
    val liveWetActive: StateFlow<Boolean> = _liveWetActive.asStateFlow()

    private val _loopEnabled = MutableStateFlow(false)
    val loopEnabled: StateFlow<Boolean> = _loopEnabled.asStateFlow()

    private val _liveGainReductionDb = MutableStateFlow(0f)
    val liveGainReductionDb: StateFlow<Float> = _liveGainReductionDb.asStateFlow()

    private val _liveSpectrumBins = MutableStateFlow<List<Float>>(List(48) { 0f })
    val liveSpectrumBins: StateFlow<List<Float>> = _liveSpectrumBins.asStateFlow()

    private val _liveLufsDb = MutableStateFlow(-60f)
    val liveLufsDb: StateFlow<Float> = _liveLufsDb.asStateFlow()

    private val _liveAutoTuneNote = MutableStateFlow("--")
    val liveAutoTuneNote: StateFlow<String> = _liveAutoTuneNote.asStateFlow()

    private val _playbackRate = MutableStateFlow(1.0f)
    val playbackRate: StateFlow<Float> = _playbackRate.asStateFlow()

    private var vuLinear = 0f

    fun load(wav: WavData, keepPosition: Boolean = false) {
        val prevFrame = playFrame.get()
        val prevRate = activeBufferRef.get()?.sampleRate ?: wav.sampleRate
        activeBufferRef.set(wav)
        activeDryPeakRef.set(computePeak(wav.samples))
        _durationMs.value = wav.durationMs
        if (keepPosition && prevRate > 0) {
            val ratio = wav.sampleRate.toDouble() / prevRate.toDouble()
            val mapped = (prevFrame * ratio).toInt().coerceIn(0, wav.frameCount.coerceAtLeast(0))
            playFrame.set(mapped)
            _positionMs.value = (mapped * 1000L) / wav.sampleRate.coerceAtLeast(1)
        } else {
            playFrame.set(0)
            _positionMs.value = 0L
            resetDspPending.set(true)
        }
    }

    fun swapAbBuffer(wav: WavData) {
        load(wav, keepPosition = true)
    }

    fun setLiveDspEnabled(enabled: Boolean) {
        liveDspEnabledFlag.set(enabled)
        _liveDspEnabled.value = enabled
        if (enabled) {
            resetDspPending.set(true)
        } else {
            _liveGainReductionDb.value = 0f
        }
    }

    fun setLiveDspParams(params: DspChainParams) {
        liveParamsRef.set(params)
    }

    fun setLiveWetActive(wet: Boolean) {
        liveWetActiveFlag.set(wet)
        _liveWetActive.value = wet
    }

    fun setLoopEnabled(loop: Boolean) {
        loopEnabledFlag.set(loop)
        _loopEnabled.value = loop
    }

    fun setCycleRange(startFrame: Int, endFrame: Int, enabled: Boolean) {
        val safeStart = startFrame.coerceAtLeast(0)
        val safeEnd = endFrame.coerceAtLeast(safeStart + 64)
        cycleStartFrame.set(safeStart)
        cycleEndFrame.set(safeEnd)
        cycleEnabledFlag.set(enabled)
        if (enabled) {
            loopEnabledFlag.set(true)
            _loopEnabled.value = true
        }
    }

    fun setPlaybackRate(rate: Float) {
        val safe = rate.coerceIn(0.5f, 2.0f)
        playbackRateRef.set(safe)
        _playbackRate.value = safe
        runCatching {
            track?.let { t ->
                t.playbackParams = t.playbackParams.setSpeed(safe)
            }
        }
    }

    fun stepMs(deltaMs: Long) {
        val data = activeBufferRef.get() ?: return
        seekToMs((_positionMs.value + deltaMs).coerceIn(0L, data.durationMs))
    }

    fun play(wav: WavData? = null) {
        if (wav != null) {
            load(wav, keepPosition = false)
        }
        val current = activeBufferRef.get() ?: return
        if (current.frameCount <= 0) return

        if (playFrame.get() >= current.frameCount - 1) {
            playFrame.set(0)
            resetDspPending.set(true)
        }
        stopInternal(resetPosition = false)
        isPlayingFlag.set(true)
        _isPlaying.value = true

        playJob = scope.launch {
            val sr = current.sampleRate
            val ch = current.channels
            val channelMask = if (ch == 2) AudioFormat.CHANNEL_OUT_STEREO else AudioFormat.CHANNEL_OUT_MONO
            val minBuf = AudioTrack.getMinBufferSize(sr, channelMask, AudioFormat.ENCODING_PCM_16BIT)
            val audioTrack = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setSampleRate(sr)
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setChannelMask(channelMask)
                        .build()
                )
                // Tight responsive buffer (~2x minBuf) for fast knob feedback without dropouts
                .setBufferSizeInBytes(max(minBuf * 2, 4096))
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()

            track = audioTrack
            val processor = (realtimeProcessor ?: RealtimeDspProcessor(sr.toFloat(), ch)).also {
                it.configure(sr.toFloat(), ch)
                it.reset()
                realtimeProcessor = it
            }

            try {
                audioTrack.play()
                val desiredRate = playbackRateRef.get()
                if (abs(desiredRate - 1.0f) > 0.01f) {
                    runCatching { audioTrack.playbackParams = audioTrack.playbackParams.setSpeed(desiredRate) }
                }
                val chunkFrames = 512
                var workFloat = FloatArray(chunkFrames * ch)
                var pcmOut = ShortArray(chunkFrames * ch)

                while (isActive && isPlayingFlag.get()) {
                    val data = activeBufferRef.get() ?: break
                    val frame = playFrame.get()
                    val cycleOn = cycleEnabledFlag.get()
                    val cStart = cycleStartFrame.get().coerceIn(0, (data.frameCount - 1).coerceAtLeast(0))
                    val cEnd = cycleEndFrame.get().coerceIn(cStart + 1, data.frameCount.coerceAtLeast(1))
                    val loopLimit = if (cycleOn) cEnd else data.frameCount

                    if (frame >= loopLimit) {
                        if (loopEnabledFlag.get() || cycleOn) {
                            val restart = if (cycleOn) cStart else 0
                            playFrame.set(restart)
                            _positionMs.value = (restart * 1000L) / data.sampleRate.coerceAtLeast(1)
                            continue
                        } else {
                            playFrame.set(0)
                            _positionMs.value = 0L
                            break
                        }
                    }

                    // Reconfigure cleanly if user swapped to a file with a different rate/channel count
                    if (data.channels != ch || data.sampleRate != sr) {
                        playFrame.set(frame)
                        break
                    }

                    if (resetDspPending.getAndSet(false)) {
                        processor.reset()
                    }

                    val framesToCopy = min(chunkFrames, data.frameCount - frame)
                    val sampleOffset = frame * data.channels
                    val countSamples = framesToCopy * data.channels
                    if (workFloat.size < countSamples) {
                        workFloat = FloatArray(countSamples)
                        pcmOut = ShortArray(countSamples)
                    }

                    System.arraycopy(data.samples, sampleOffset, workFloat, 0, countSamples)

                    val liveParams = liveParamsRef.get()
                    val useLiveDsp = liveDspEnabledFlag.get() && liveParams != null
                    if (useLiveDsp && liveParams != null) {
                        processor.processBlock(
                            buffer = workFloat,
                            frameCount = framesToCopy,
                            params = liveParams,
                            wetActive = liveWetActiveFlag.get(),
                            dryPeakLinear = activeDryPeakRef.get()
                        )
                        _liveGainReductionDb.value = if (liveWetActiveFlag.get()) {
                            processor.lastGainReductionDb
                        } else {
                            0f
                        }
                        _liveAutoTuneNote.value = if (liveWetActiveFlag.get() && liveParams.autoTuneEnabled) {
                            processor.lastDetectedNote
                        } else {
                            "--"
                        }
                    } else {
                        _liveGainReductionDb.value = 0f
                        _liveAutoTuneNote.value = "--"
                    }

                    var sumSq = 0.0
                    var peak = 0f
                    for (i in 0 until countSamples) {
                        val s = workFloat[i].coerceIn(-1f, 1f)
                        val a = abs(s)
                        if (a > peak) peak = a
                        sumSq += s.toDouble() * s.toDouble()
                        pcmOut[i] = (s * 32767f).toInt().coerceIn(-32768, 32767).toShort()
                    }
                    audioTrack.write(pcmOut, 0, countSamples)
                    val nextFrame = frame + framesToCopy
                    playFrame.set(nextFrame)
                    _positionMs.value = (nextFrame * 1000L) / data.sampleRate.coerceAtLeast(1)

                    val rms = sqrt(sumSq / countSamples.coerceAtLeast(1)).toFloat()
                    val dtSec = framesToCopy.toFloat() / data.sampleRate.coerceAtLeast(1)
                    val lufs = lufsTracker.update(rms, dtSec)
                    _liveLufsDb.value = lufs
                    if (liveDspEnabledFlag.get()) {
                        _liveSpectrumBins.value = spectrumAnalyzer.computeNormalizedBins(
                            samples = workFloat,
                            count = countSamples,
                            channels = data.channels,
                            sampleRate = data.sampleRate.toFloat()
                        )
                    }
                    val alpha = 1f - exp(-dtSec / 0.14f)
                    vuLinear += alpha * ((rms * 4.2f).coerceIn(0f, 1.45f) - vuLinear)
                    val vuDb = (20f * log10(max(vuLinear, 0.05f))).coerceIn(-20f, 3f)
                    val rmsDb = (20f * log10(max(rms, 1e-5f))).coerceIn(-60f, 3f)
                    val peakDb = (20f * log10(max(peak, 1e-5f))).coerceIn(-60f, 3f)
                    _telemetry.value = MeterTelemetry(
                        rmsDb = rmsDb,
                        peakDb = peakDb,
                        vuDb = vuDb,
                        peakHoldDb = peakDb,
                        isClipping = peak >= 0.99f
                    )
                }
            } finally {
                try {
                    audioTrack.pause()
                    audioTrack.flush()
                    audioTrack.stop()
                } catch (_: Exception) {}
                audioTrack.release()
                if (track === audioTrack) track = null
                isPlayingFlag.set(false)
                _isPlaying.value = false
                _liveGainReductionDb.value = 0f
                _liveAutoTuneNote.value = "--"
                _liveLufsDb.value = -60f
                lufsTracker.reset()
                _telemetry.value = MeterTelemetry()
                vuLinear = 0f
            }
        }
    }

    fun pause() {
        stopInternal(resetPosition = false)
    }

    fun stop() {
        stopInternal(resetPosition = true)
    }

    fun seekToMs(ms: Long) {
        val data = activeBufferRef.get() ?: return
        val frame = ((ms.coerceIn(0L, data.durationMs)) * data.sampleRate / 1000L).toInt()
            .coerceIn(0, data.frameCount.coerceAtLeast(0))
        playFrame.set(frame)
        _positionMs.value = ms.coerceIn(0L, data.durationMs)
    }

    private fun stopInternal(resetPosition: Boolean) {
        isPlayingFlag.set(false)
        playJob?.cancel()
        playJob = null
        try {
            track?.pause()
            track?.flush()
            track?.stop()
        } catch (_: Exception) {}
        track?.release()
        track = null
        _isPlaying.value = false
        _liveGainReductionDb.value = 0f
        _telemetry.value = MeterTelemetry()
        vuLinear = 0f
        if (resetPosition) {
            playFrame.set(0)
            _positionMs.value = 0L
            resetDspPending.set(true)
        }
    }

    private fun computePeak(samples: FloatArray): Float {
        var peak = 0f
        for (s in samples) {
            val a = abs(s)
            if (a > peak) peak = a
        }
        return peak.coerceAtLeast(0.001f)
    }

    fun release() {
        stopInternal(resetPosition = true)
    }
}
