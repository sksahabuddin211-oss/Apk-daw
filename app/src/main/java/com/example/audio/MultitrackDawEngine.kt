package com.example.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Build
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference
import java.util.concurrent.locks.LockSupport
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Low-Latency Real-time 32-bit Float Multitrack DAW Streaming Audio Engine.
 * Features zero-allocation audio-thread mixing, ENCODING_PCM_FLOAT AudioTrack output (with 16-bit fallback),
 * lock-free background FFT/telemetry offloading, customizable AUX Reverb (KOBIR VINTAGE VERB) and
 * AUX Delay (KOBIR H-DELAY) send buses, automation curves, cycle loop, metronome, and smooth master limiting.
 */
class MultitrackDawEngine(val sampleRate: Int = 48000) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val trackLock = Any()
    private val sessionSeq = AtomicLong(0L)
    @Volatile private var audioThread: Thread? = null
    @Volatile private var audioThreadRunning = false
    private var meterJob: Job? = null
    private var track: AudioTrack? = null

    private val tracksRef = AtomicReference<List<DawTrack>>(emptyList())
    private val busesRef = AtomicReference<List<DawBus>>(emptyList())
    private val masterGainDbRef = AtomicReference(0f)
    private val masterFxRef = AtomicReference(DawMasterFx())
    private val bpmRef = AtomicReference(120f)
    private val latencyModeRef = AtomicReference(DawLatencyMode.BALANCED)
    private val metronomeFlag = AtomicBoolean(false)
    private val loopEnabledFlag = AtomicBoolean(false)
    private val loopStartMsRef = AtomicLong(0L)
    private val loopEndMsRef = AtomicLong(16000L)
    private val maxEndMsRef = AtomicLong(16000L)
    private val playFrameRef = AtomicLong(0L)
    private val declickPending = AtomicBoolean(true)
    private val loudnessResetPending = AtomicBoolean(false)
    private val isPlayingFlag = AtomicBoolean(false)

    private val _isPlaying = MutableStateFlow(false)
    val isPlaying: StateFlow<Boolean> = _isPlaying.asStateFlow()

    private val _positionMs = MutableStateFlow(0L)
    val positionMs: StateFlow<Long> = _positionMs.asStateFlow()

    private val _totalDurationMs = MutableStateFlow(16000L)
    val totalDurationMs: StateFlow<Long> = _totalDurationMs.asStateFlow()

    private val _latencyMode = MutableStateFlow(DawLatencyMode.BALANCED)
    val latencyMode: StateFlow<DawLatencyMode> = _latencyMode.asStateFlow()

    private val _meters = MutableStateFlow(DawMeterSnapshot())
    val meters: StateFlow<DawMeterSnapshot> = _meters.asStateFlow()

    private val _nativeStatus = MutableStateFlow(NativeAudioStatus(nativeLoaded = NativeAudioBridge.isLoaded))
    val nativeStatus: StateFlow<NativeAudioStatus> = _nativeStatus.asStateFlow()

    fun updateTracks(tracks: List<DawTrack>) {
        tracksRef.set(tracks)
        var maxEnd = 0L
        for (i in 0 until tracks.size) {
            val clips = tracks[i].clips
            for (c in 0 until clips.size) {
                val e = clips[c].endMs
                if (e > maxEnd) maxEnd = e
            }
        }
        maxEndMsRef.set(max(maxEnd, 4000L))
        _totalDurationMs.value = max(maxEnd + 2000L, 16000L)
    }

    fun updateBuses(buses: List<DawBus>) {
        busesRef.set(buses.take(MAX_CUSTOM_BUSES))
    }

    fun setMasterGainDb(db: Float) {
        masterGainDbRef.set(db.coerceIn(-24f, 6f))
    }

    fun setMasterFx(fx: DawMasterFx) {
        masterFxRef.set(fx)
    }

    fun setBpm(bpm: Float) {
        bpmRef.set(bpm.coerceIn(50f, 220f))
    }

    fun setLatencyMode(mode: DawLatencyMode) {
        latencyModeRef.set(mode)
        _latencyMode.value = mode
        _meters.value = _meters.value.copy(latencyMode = mode)
    }

    fun setMetronomeEnabled(enabled: Boolean) {
        metronomeFlag.set(enabled)
    }

    fun setLoopRange(startMs: Long, endMs: Long, enabled: Boolean) {
        loopStartMsRef.set(startMs.coerceAtLeast(0L))
        loopEndMsRef.set(endMs.coerceAtLeast(startMs + 250L))
        loopEnabledFlag.set(enabled)
    }

    fun seekToMs(ms: Long) {
        val safeMs = ms.coerceIn(0L, _totalDurationMs.value)
        playFrameRef.set((safeMs * sampleRate) / 1000L)
        declickPending.set(true)
        if (NativeAudioBridge.isRunning()) {
            NativeAudioBridge.clearBuffer()
        }
        _positionMs.value = safeMs
    }

    fun stepMs(deltaMs: Long) {
        seekToMs(_positionMs.value + deltaMs)
    }

    fun togglePlay() {
        if (isPlayingFlag.get()) pause() else play()
    }

    fun resetLoudnessMeter() {
        loudnessResetPending.set(true)
        _meters.value = _meters.value.copy(
            masterLufs = -70f,
            masterShortTermLufs = -70f,
            masterIntegratedLufs = -70f,
            masterLraLu = 0f,
            truePeakDbtp = -70f,
            truePeakHoldDbtp = -70f
        )
    }

    private class MeterStaging(maxChunk: Int) {
        val ready = AtomicBoolean(false)
        val audioCopy = FloatArray(maxChunk * 2)
        var sampleCount = 0
        var chunk = 0
        var posMs = 0L
        var mLufs = -70f
        var stLufs = -70f
        var iLufs = -70f
        var lraLu = 0f
        var truePeakDbtp = -70f
        var truePeakHoldDbtp = -70f
        var masterPeakL = 0f
        var masterPeakR = 0f
        var masterGrDb = 0f
        var sidechainGrDb = 0f
        var auxRevDuckDb = 0f
        var auxDlyDuckDb = 0f
        var latencyMode: DawLatencyMode = DawLatencyMode.BALANCED
        val trackPeaks = HashMap<Int, Float>(16)
        val trackPeakL = HashMap<Int, Float>(16)
        val trackPeakR = HashMap<Int, Float>(16)
        val trackGrDb = HashMap<Int, Float>(16)
        val busPeakL = HashMap<Int, Float>(MAX_CUSTOM_BUSES)
        val busPeakR = HashMap<Int, Float>(MAX_CUSTOM_BUSES)
        val busGrDb = HashMap<Int, Float>(MAX_CUSTOM_BUSES)
        val pluginGrDb = HashMap<Int, Float>(32)
        val pluginOutDb = HashMap<Int, Float>(32)

        fun capture(
            outFloat: FloatArray,
            countSamples: Int,
            frames: Int,
            positionMs: Long,
            loudness: LoudnessReport,
            mode: DawLatencyMode,
            meters: MixBlockMeters
        ) {
            System.arraycopy(outFloat, 0, audioCopy, 0, countSamples)
            sampleCount = countSamples
            chunk = frames
            posMs = positionMs
            mLufs = loudness.momentaryLufs
            stLufs = loudness.shortTermLufs
            iLufs = loudness.integratedLufs
            lraLu = loudness.loudnessRangeLu
            truePeakDbtp = loudness.truePeakDbtp
            truePeakHoldDbtp = loudness.peakHoldDbtp
            masterPeakL = meters.masterPeakL
            masterPeakR = meters.masterPeakR
            masterGrDb = meters.masterGrDb
            sidechainGrDb = meters.sidechainGrDb
            auxRevDuckDb = meters.auxRevDuckDb
            auxDlyDuckDb = meters.auxDlyDuckDb
            latencyMode = mode
            trackPeaks.clear(); trackPeaks.putAll(meters.trackPeaks)
            trackPeakL.clear(); trackPeakL.putAll(meters.trackPeakL)
            trackPeakR.clear(); trackPeakR.putAll(meters.trackPeakR)
            trackGrDb.clear(); trackGrDb.putAll(meters.trackGrDb)
            busPeakL.clear(); busPeakL.putAll(meters.busPeakL)
            busPeakR.clear(); busPeakR.putAll(meters.busPeakR)
            busGrDb.clear(); busGrDb.putAll(meters.busGrDb)
            pluginGrDb.clear(); pluginGrDb.putAll(meters.pluginGrDb)
            pluginOutDb.clear(); pluginOutDb.putAll(meters.pluginOutDb)
        }
    }

    private fun buildStreamAudioTrack(sr: Int, mode: DawLatencyMode, useFloat: Boolean): AudioTrack {
        val encoding = if (useFloat) AudioFormat.ENCODING_PCM_FLOAT else AudioFormat.ENCODING_PCM_16BIT
        val bytesPerFrame = if (useFloat) 8 else 4
        val minBuf = AudioTrack.getMinBufferSize(sr, AudioFormat.CHANNEL_OUT_STEREO, encoding)
            .coerceAtLeast(if (useFloat) 8192 else 4096)
        // Balanced low-latency ring buffers for responsive playback without underruns
        val targetBytes = when (mode) {
            DawLatencyMode.ZERO_LIVE -> max(minBuf, 1024 * bytesPerFrame)
            DawLatencyMode.ULTRA_LOW -> max(minBuf * 2, 1536 * bytesPerFrame)
            DawLatencyMode.BALANCED -> max(minBuf * 2, 2560 * bytesPerFrame)
            DawLatencyMode.SAFE -> max(minBuf * 3, 4096 * bytesPerFrame)
        }
        val builder = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build()
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setSampleRate(sr)
                    .setEncoding(encoding)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
                    .build()
            )
            .setBufferSizeInBytes(targetBytes)
            .setTransferMode(AudioTrack.MODE_STREAM)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val perfMode = when (mode) {
                DawLatencyMode.SAFE -> AudioTrack.PERFORMANCE_MODE_NONE
                DawLatencyMode.ZERO_LIVE, DawLatencyMode.ULTRA_LOW, DawLatencyMode.BALANCED -> AudioTrack.PERFORMANCE_MODE_LOW_LATENCY
            }
            builder.setPerformanceMode(perfMode)
        }
        return builder.build()
    }

    fun play(mutedTrackIds: Set<Int> = emptySet()) {
        stopInternal(resetPos = false)
        val mySession = sessionSeq.incrementAndGet()
        isPlayingFlag.set(true)
        declickPending.set(true)
        _isPlaying.value = true

        val sr = sampleRate
        val maxChunk = 512
        val staging = MeterStaging(maxChunk)

        // Dedicated background worker for FFT, goniometer scope, phase & UI meters (zero GC/stalls on audio thread!)
        meterJob = scope.launch(Dispatchers.Default) {
            val fftAnalyzer = SpectrumAnalyzer(32)
            var specTick = 0
            var cachedBins: List<Float> = emptyList()
            var lastPosEmit = -1L
            while (isActive && isPlayingFlag.get() && sessionSeq.get() == mySession) {
                if (staging.ready.get()) {
                    val sCount = staging.sampleCount
                    val chunk = staging.chunk.coerceAtLeast(1)
                    val audio = staging.audioCopy

                    var sumLR = 0.0
                    var sumL2 = 0.0
                    var sumR2 = 0.0
                    var sumM2 = 0.0
                    var sumS2 = 0.0
                    val scopePts = ArrayList<Float>(64)
                    val step = max(1, chunk / 32)
                    for (i in 0 until chunk) {
                        val lv = audio[i * 2]
                        val rv = audio[i * 2 + 1]
                        sumLR += (lv * rv)
                        sumL2 += (lv * lv)
                        sumR2 += (rv * rv)
                        val mv = (lv + rv) * 0.5
                        val sv = (lv - rv) * 0.5
                        sumM2 += mv * mv
                        sumS2 += sv * sv
                        if (i % step == 0 && scopePts.size < 64) {
                            scopePts.add(lv)
                            scopePts.add(rv)
                        }
                    }
                    val denom = sqrt(sumL2 * sumR2)
                    val phaseCorr = if (denom > 1e-7) (sumLR / denom).toFloat().coerceIn(-1f, 1f) else 1f
                    val midDb = toDb(sqrt(sumM2 / chunk).toFloat())
                    val sideDb = toDb(sqrt(sumS2 / chunk).toFloat())

                    specTick++
                    if (specTick % 4 == 0 || cachedBins.isEmpty()) {
                        cachedBins = fftAnalyzer.computeNormalizedBins(audio, sCount, 2, sr.toFloat())
                    }

                    val vuCopy = HashMap<Int, Float>(staging.trackPeaks.size)
                    for ((k, v) in staging.trackPeaks) vuCopy[k] = toDb(v)
                    val peakLCopy = HashMap<Int, Float>(staging.trackPeakL.size)
                    for ((k, v) in staging.trackPeakL) peakLCopy[k] = toDb(v)
                    val peakRCopy = HashMap<Int, Float>(staging.trackPeakR.size)
                    for ((k, v) in staging.trackPeakR) peakRCopy[k] = toDb(v)
                    val busPeakLCopy = HashMap<Int, Float>(staging.busPeakL.size)
                    for ((k, v) in staging.busPeakL) busPeakLCopy[k] = toDb(v)
                    val busPeakRCopy = HashMap<Int, Float>(staging.busPeakR.size)
                    for ((k, v) in staging.busPeakR) busPeakRCopy[k] = toDb(v)
                    val snapshot = DawMeterSnapshot(
                        trackVuDb = vuCopy,
                        trackPeakL = peakLCopy,
                        trackPeakR = peakRCopy,
                        trackGrDb = HashMap(staging.trackGrDb),
                        busPeakL = busPeakLCopy,
                        busPeakR = busPeakRCopy,
                        busGrDb = HashMap(staging.busGrDb),
                        pluginGrDb = HashMap(staging.pluginGrDb),
                        pluginOutDb = HashMap(staging.pluginOutDb),
                        masterPeakL = toDb(staging.masterPeakL),
                        masterPeakR = toDb(staging.masterPeakR),
                        masterLufs = staging.mLufs,
                        masterShortTermLufs = staging.stLufs,
                        masterIntegratedLufs = staging.iLufs,
                        masterLraLu = staging.lraLu,
                        truePeakDbtp = staging.truePeakDbtp,
                        truePeakHoldDbtp = staging.truePeakHoldDbtp,
                        masterGrDb = staging.masterGrDb,
                        masterPhaseCorr = phaseCorr,
                        masterMidDb = midDb,
                        masterSideDb = sideDb,
                        masterSpectrumBins = cachedBins,
                        masterScopePoints = scopePts,
                        isClipping = staging.truePeakHoldDbtp >= -0.05f || max(staging.masterPeakL, staging.masterPeakR) >= 0.99f,
                        latencyMode = staging.latencyMode,
                        sidechainGrDb = staging.sidechainGrDb,
                        auxRevDuckDb = staging.auxRevDuckDb,
                        auxDlyDuckDb = staging.auxDlyDuckDb
                    )
                    val posMs = staging.posMs
                    staging.ready.set(false)
                    if (sessionSeq.get() == mySession) {
                        if (lastPosEmit < 0L || abs(posMs - lastPosEmit) >= 16L) {
                            lastPosEmit = posMs
                            _positionMs.value = posMs
                        }
                        _meters.value = snapshot
                    }
                }
                delay(40L)
            }
        }

        audioThreadRunning = true
        val producer = Thread({
            android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_URGENT_AUDIO)
            val mode = latencyModeRef.get()
            val telInts = IntArray(8)
            val telFloats = FloatArray(2)
            var lastStatusEmitNs = 0L
            var lastStatus = NativeAudioStatus(nativeLoaded = NativeAudioBridge.isLoaded)

            // Prefer native C++17 AAudio engine (MMAP/Low-Latency + lock-free SPSC ring buffer)
            val useNativeAAudio = NativeAudioBridge.startAAudio(sr, mode)
            var useFloat = true
            val audioTrack: AudioTrack? = if (useNativeAAudio) {
                val st = NativeAudioBridge.getStatus(telInts, telFloats)
                lastStatus = st
                lastStatusEmitNs = System.nanoTime()
                _nativeStatus.value = st
                null
            } else {
                _nativeStatus.value = lastStatus
                try {
                    buildStreamAudioTrack(sr, mode, useFloat = true)
                } catch (_: Throwable) {
                    useFloat = false
                    buildStreamAudioTrack(sr, mode, useFloat = false)
                }
            }

            if (audioTrack != null) {
                synchronized(trackLock) {
                    if (!audioThreadRunning || sessionSeq.get() != mySession || !isPlayingFlag.get()) {
                        runCatching { audioTrack.release() }
                        return@Thread
                    }
                    track = audioTrack
                }
            } else if (!audioThreadRunning || sessionSeq.get() != mySession || !isPlayingFlag.get()) {
                NativeAudioBridge.stopAAudio()
                return@Thread
            }

            val state = MultitrackMixerState(sr.toFloat(), isLive = true)
            val lufs = Bs1770LoudnessMeter(sr)
            val outFloat = FloatArray(maxChunk * 2)
            val outPcm = if (useNativeAAudio || useFloat) ShortArray(0) else ShortArray(maxChunk * 2)
            var meterTick = 0
            val declickSamples = 128

            // Balanced low-latency baseline headroom with adaptive bump on real-device CPU spikes
            fun baselineHeadroom(m: DawLatencyMode): Int = when (m) {
                DawLatencyMode.ZERO_LIVE -> 768
                DawLatencyMode.ULTRA_LOW -> 1024
                DawLatencyMode.BALANCED -> 1536
                DawLatencyMode.SAFE -> 2560
            }
            var lastMode = mode
            var adaptiveHeadroom = baselineHeadroom(mode)

            try {
                audioTrack?.play()
                while (audioThreadRunning && isPlayingFlag.get() && sessionSeq.get() == mySession) {
                    val curMode = latencyModeRef.get()
                    if (curMode != lastMode) {
                        lastMode = curMode
                        adaptiveHeadroom = baselineHeadroom(curMode)
                    }
                    val chunk = curMode.blockFrames.coerceIn(64, maxChunk)
                    val blockBudgetNs = (chunk.toLong() * 1_000_000_000L) / sr

                    // For native AAudio: sleep precisely until buffer drains to ~70% of headroom (prevents CPU starvation!)
                    if (useNativeAAudio) {
                        if (!NativeAudioBridge.isRunning()) break
                        val buffered = NativeAudioBridge.getBufferedFrames()
                        if (buffered < chunk && adaptiveHeadroom < 4096) {
                            adaptiveHeadroom = min(4096, adaptiveHeadroom + 256)
                        }
                        if (buffered > adaptiveHeadroom) {
                            val drainFrames = max(64, buffered - (adaptiveHeadroom * 7) / 10)
                            val sleepNs = ((drainFrames.toLong() * 1_000_000_000L) / sr).coerceIn(500_000L, 4_000_000L)
                            LockSupport.parkNanos(sleepNs)
                            continue
                        }
                    }

                    val tracks = tracksRef.get()
                    var frame = playFrameRef.get()
                    val posMs = (frame * 1000L) / sr
                    val loopOn = loopEnabledFlag.get()
                    val loopEndMs = loopEndMsRef.get()
                    val maxEndMs = maxEndMsRef.get()

                    if (loopOn && posMs >= loopEndMs) {
                        val restartMs = loopStartMsRef.get().coerceIn(0L, max(0L, loopEndMs - 100L))
                        frame = (restartMs * sr) / 1000L
                        playFrameRef.set(frame)
                        declickPending.set(true)
                        if (useNativeAAudio) NativeAudioBridge.requestDeclick()
                        _positionMs.value = restartMs
                    } else if (!loopOn && posMs >= maxEndMs + 250L && !metronomeFlag.get()) {
                        playFrameRef.set(0L)
                        _positionMs.value = 0L
                        break
                    }

                    val dspStartNs = System.nanoTime()
                    val meterOut = state.processBlock(
                        tracks = tracks,
                        buses = busesRef.get(),
                        mutedOverrideIds = mutedTrackIds,
                        startFrame = frame,
                        frameCount = chunk,
                        masterGainDb = masterGainDbRef.get(),
                        masterFx = masterFxRef.get(),
                        bpm = bpmRef.get(),
                        metronomeOn = metronomeFlag.get(),
                        out = outFloat,
                        skipFinalSafetyClip = useNativeAAudio
                    )
                    if (useNativeAAudio && adaptiveHeadroom < 4096) {
                        val elapsedNs = System.nanoTime() - dspStartNs
                        if (elapsedNs > (blockBudgetNs * 65L) / 100L) {
                            adaptiveHeadroom = min(4096, adaptiveHeadroom + 256)
                        }
                    }

                    val doFade = declickPending.compareAndSet(true, false)
                    val sampleCount = chunk * 2
                    if (useNativeAAudio) {
                        if (doFade) NativeAudioBridge.requestDeclick()
                        var writtenTotal = 0
                        var retries = 0
                        while (writtenTotal < chunk && audioThreadRunning && isPlayingFlag.get() && sessionSeq.get() == mySession) {
                            val w = NativeAudioBridge.writeStereoFloat(outFloat, writtenTotal * 2, chunk - writtenTotal)
                            if (w > 0) {
                                writtenTotal += w
                            } else {
                                if (++retries > 80) break
                                LockSupport.parkNanos(300_000L)
                            }
                        }
                    } else if (audioTrack != null) {
                        val written = if (useFloat) {
                            if (doFade) {
                                val fadeLen = min(declickSamples, chunk)
                                for (i in 0 until fadeLen) {
                                    val ramp = i.toFloat() / fadeLen
                                    outFloat[i * 2] *= ramp
                                    outFloat[i * 2 + 1] *= ramp
                                }
                            }
                            audioTrack.write(outFloat, 0, sampleCount, AudioTrack.WRITE_BLOCKING)
                        } else {
                            val fadeLen = min(declickSamples, chunk)
                            for (i in 0 until chunk) {
                                val ramp = if (doFade && i < fadeLen) i.toFloat() / fadeLen else 1f
                                var fl = outFloat[i * 2] * ramp
                                var fr = outFloat[i * 2 + 1] * ramp
                                if (!fl.isFinite()) fl = 0f
                                if (!fr.isFinite()) fr = 0f
                                outPcm[i * 2] = (fl.coerceIn(-1f, 1f) * 32767f).toInt().coerceIn(-32768, 32767).toShort()
                                outPcm[i * 2 + 1] = (fr.coerceIn(-1f, 1f) * 32767f).toInt().coerceIn(-32768, 32767).toShort()
                            }
                            audioTrack.write(outPcm, 0, sampleCount, AudioTrack.WRITE_BLOCKING)
                        }
                        if (written < 0) break
                    }

                    val next = frame + chunk
                    playFrameRef.set(next)

                    if (loudnessResetPending.compareAndSet(true, false)) {
                        lufs.reset()
                    }
                    lufs.processStereoBlock(outFloat, chunk)
                    meterTick++
                    val emitEvery = when {
                        chunk <= 64 -> 22
                        chunk <= 128 -> 11
                        chunk <= 256 -> 6
                        else -> 3
                    }
                    // Wait-free handoff: never block audio thread or allocate FFT/maps here!
                    if (meterTick % emitEvery == 0 && !staging.ready.get()) {
                        if (useNativeAAudio) {
                            val nowNs = System.nanoTime()
                            if (nowNs - lastStatusEmitNs >= 500_000_000L) {
                                lastStatusEmitNs = nowNs
                                val st = NativeAudioBridge.getStatus(telInts, telFloats)
                                if (st != lastStatus) {
                                    lastStatus = st
                                    _nativeStatus.value = st
                                }
                            }
                        }
                        staging.capture(
                            outFloat = outFloat,
                            countSamples = sampleCount,
                            frames = chunk,
                            positionMs = (next * 1000L) / sr,
                            loudness = lufs.snapshot(),
                            mode = curMode,
                            meters = meterOut
                        )
                        staging.ready.set(true)
                    }
                }
            } finally {
                state.releaseLiveRefs()
                if (useNativeAAudio) {
                    NativeAudioBridge.stopAAudio()
                    _nativeStatus.value = NativeAudioStatus(nativeLoaded = NativeAudioBridge.isLoaded)
                }
                if (audioTrack != null) {
                    synchronized(trackLock) {
                        runCatching {
                            audioTrack.pause()
                            audioTrack.flush()
                            audioTrack.stop()
                        }
                        runCatching { audioTrack.release() }
                        if (track === audioTrack) track = null
                    }
                }
                if (sessionSeq.get() == mySession) {
                    audioThreadRunning = false
                    isPlayingFlag.set(false)
                    meterJob?.cancel()
                    meterJob = null
                    _isPlaying.value = false
                    _meters.value = DawMeterSnapshot(latencyMode = latencyModeRef.get())
                }
            }
        }, "KobirAudioProducer").apply {
            isDaemon = true
            priority = Thread.MAX_PRIORITY
        }
        audioThread = producer
        producer.start()
    }

    fun pause() = stopInternal(resetPos = false)

    fun stop() = stopInternal(resetPos = true)

    private fun stopInternal(resetPos: Boolean) {
        sessionSeq.incrementAndGet()
        audioThreadRunning = false
        isPlayingFlag.set(false)
        audioThread?.let { t ->
            t.interrupt()
            LockSupport.unpark(t)
        }
        audioThread = null
        meterJob?.cancel()
        meterJob = null
        NativeAudioBridge.stopAAudio()
        _nativeStatus.value = NativeAudioStatus(nativeLoaded = NativeAudioBridge.isLoaded)
        synchronized(trackLock) {
            // Only pause/flush here — the producer thread's finally block exclusively releases AudioTrack!
            runCatching {
                track?.pause()
                track?.flush()
            }
        }
        _isPlaying.value = false
        _meters.value = DawMeterSnapshot(latencyMode = latencyModeRef.get())
        if (resetPos) {
            playFrameRef.set(0L)
            declickPending.set(true)
            _positionMs.value = 0L
        }
    }

    fun release() = stopInternal(resetPos = true)

    private fun toDb(lin: Float): Float = (20f * log10(max(lin, 1e-4f))).coerceIn(-60f, 3f)

    companion object {
        fun renderMixdown(
            tracks: List<DawTrack>,
            masterGainDb: Float = 0f,
            targetSampleRate: Int = 48000,
            masterFx: DawMasterFx = DawMasterFx(),
            bpm: Float = 120f,
            buses: List<DawBus> = emptyList()
        ): WavData {
            val endMs = (tracks.flatMap { it.clips }.maxOfOrNull { it.endMs } ?: 0L).coerceAtLeast(100L)
            val totalFrames = ((endMs * targetSampleRate) / 1000L).toInt().coerceAtLeast(1)
            val out = FloatArray(totalFrames * 2)
            val block = FloatArray(1024 * 2)
            val state = MultitrackMixerState(targetSampleRate.toFloat())
            try {
                var frame = 0
                while (frame < totalFrames) {
                    val count = min(1024, totalFrames - frame)
                    state.processBlock(
                        tracks = tracks,
                        buses = buses,
                        mutedOverrideIds = emptySet(),
                        startFrame = frame.toLong(),
                        frameCount = count,
                        masterGainDb = masterGainDb,
                        masterFx = masterFx,
                        bpm = bpm,
                        metronomeOn = false,
                        out = block
                    )
                    System.arraycopy(block, 0, out, frame * 2, count * 2)
                    frame += count
                }
            } finally {
                state.releaseLiveRefs()
            }
            return WavData(out, targetSampleRate, channels = 2, sourceBitDepth = 24)
        }
    }

    private data class MixBlockMeters(
        val trackPeaks: Map<Int, Float>,
        val trackPeakL: Map<Int, Float>,
        val trackPeakR: Map<Int, Float>,
        val trackGrDb: Map<Int, Float>,
        val busPeakL: Map<Int, Float>,
        val busPeakR: Map<Int, Float>,
        val busGrDb: Map<Int, Float>,
        val pluginGrDb: Map<Int, Float>,
        val pluginOutDb: Map<Int, Float>,
        val masterPeakL: Float,
        val masterPeakR: Float,
        val masterRms: Float,
        val masterGrDb: Float,
        val sidechainGrDb: Float = 0f,
        val auxRevDuckDb: Float = 0f,
        val auxDlyDuckDb: Float = 0f
    )

    private class MultitrackMixerState(private val sr: Float, private val isLive: Boolean = false) {
        private val trackFxChains = mutableMapOf<Int, TrackPluginChainState>()
        private val busFxChains = mutableMapOf<Int, TrackPluginChainState>()
        private val masterFxChain = TrackPluginChainState(sr)
        private val auxReverbFxChain = TrackPluginChainState(sr)
        private val busBuffersL = Array(MAX_CUSTOM_BUSES) { FloatArray(2048) }
        private val busBuffersR = Array(MAX_CUSTOM_BUSES) { FloatArray(2048) }
        private val busSlotById = HashMap<Int, Int>(MAX_CUSTOM_BUSES)

        // Lightweight inline Master Bus DSP (replaces old removed EQ_4/KS_* master calls)
        private val mHpfL = DoubleBiquad(); private val mHpfR = DoubleBiquad()
        private val mLowL = DoubleBiquad(); private val mLowR = DoubleBiquad()
        private val mMidL = DoubleBiquad(); private val mMidR = DoubleBiquad()
        private val mHighL = DoubleBiquad(); private val mHighR = DoubleBiquad()
        private var lastMHpf = -1f; private var lastMLow = Float.NaN; private var lastMMid = Float.NaN; private var lastMHigh = Float.NaN
        private var mCompEnv = 0.0
        private var mCompGain = 1.0
        private var mCompTarget = 1.0
        private var smoothMasterGain = 1f
        private var smoothMasterWidth = 1f
        private var masterStateInit = false
        private var limiterGain = 1f
        private val sendSlots = IntArray(MAX_CUSTOM_BUSES)
        private val sendAmts = FloatArray(MAX_CUSTOM_BUSES)
        private val sendPre = BooleanArray(MAX_CUSTOM_BUSES)

        // Flagship AUX REV Send Bus — built-in VintageVerb fallback + Custom 10-slot FX chain!
        private val auxVintageVerb = KobirVintageVerbEngine(sr.toDouble())
        // Flagship AUX DLY Send Bus — powered directly by KOBIR H-DELAY (Stereo Analog/Digital)
        private val auxHDelay = KobirHDelayEngine(sr.toDouble())
        private var revTailBlocks = 0
        private var dlyTailBlocks = 0

        // Smooth Blend Sidechain detector (350 Hz–3.8 kHz vocal-band cascade + soft-knee + max duck clamp)
        private val scHpf = DoubleBiquad().apply { setHighPass(350.0, sr.toDouble(), 0.7071) }
        private val scLpf = DoubleBiquad().apply { setLowPass(3800.0, sr.toDouble(), 0.7071) }
        private var scEnv = 0.0
        private var scSmoothGain = 1.0
        private var revDuckEnv = 0.0
        private var revDuckGain = 1.0
        private var dlyDuckEnv = 0.0
        private var dlyDuckGain = 1.0
        private val scTrigBuf = FloatArray(2048)
        private val duckGainBuf = FloatArray(2048)
        private val revDuckBuf = FloatArray(2048)
        private val dlyDuckBuf = FloatArray(2048)

        // Automatic Plugin Delay Compensation (PDC) — lazily allocated ONLY when latent plugin is active
        private val maxPdcSamples = 2048
        private val pdcBufL = HashMap<Int, FloatArray>(8)
        private val pdcBufR = HashMap<Int, FloatArray>(8)
        private val pdcWrite = HashMap<Int, Int>(8)
        private val trackLatencyScratch = HashMap<Int, Int>(16)

        private fun applyPdcDelay(trackId: Int, l: FloatArray, r: FloatArray, count: Int, delaySamples: Int) {
            val d = delaySamples.coerceIn(0, maxPdcSamples - 1)
            if (d <= 0) return
            val ringL = pdcBufL.getOrPut(trackId) { FloatArray(maxPdcSamples) }
            val ringR = pdcBufR.getOrPut(trackId) { FloatArray(maxPdcSamples) }
            var w = pdcWrite[trackId] ?: 0
            val mask = maxPdcSamples - 1
            for (i in 0 until count) {
                ringL[w] = l[i]
                ringR[w] = r[i]
                val rd = (w - d) and mask
                l[i] = ringL[rd]
                r[i] = ringR[rd]
                w = (w + 1) and mask
            }
            pdcWrite[trackId] = w
        }

        private inline fun fastTanhF(x: Float): Float {
            if (x > 3f) return 1f
            if (x < -3f) return -1f
            val x2 = x * x
            return x * (27f + x2) / (27f + 9f * x2)
        }

        init {
            if (isLive) {
                KobirV2Store.liveVintageVerb[KobirV2Store.AUX_REVERB_PLUGIN_ID] = auxVintageVerb
                KobirV2Store.liveHDelay[KobirV2Store.AUX_DELAY_PLUGIN_ID] = auxHDelay
            }
        }

        fun releaseLiveRefs() {
            if (isLive) {
                if (KobirV2Store.liveVintageVerb[KobirV2Store.AUX_REVERB_PLUGIN_ID] === auxVintageVerb) {
                    KobirV2Store.liveVintageVerb.remove(KobirV2Store.AUX_REVERB_PLUGIN_ID)
                }
                if (KobirV2Store.liveHDelay[KobirV2Store.AUX_DELAY_PLUGIN_ID] === auxHDelay) {
                    KobirV2Store.liveHDelay.remove(KobirV2Store.AUX_DELAY_PLUGIN_ID)
                }
            }
            for (chain in trackFxChains.values) chain.release()
            trackFxChains.clear()
            for (chain in busFxChains.values) chain.release()
            busFxChains.clear()
            masterFxChain.release()
            auxReverbFxChain.release()
            auxVintageVerb.release()
            auxHDelay.release()
            pdcBufL.clear()
            pdcBufR.clear()
            pdcWrite.clear()
            trackLatencyScratch.clear()
        }

        private val scratchL = FloatArray(2048)
        private val scratchR = FloatArray(2048)
        private val mixL = FloatArray(2048)
        private val mixR = FloatArray(2048)
        private val revSendL = FloatArray(2048)
        private val revSendR = FloatArray(2048)
        private val dlySendL = FloatArray(2048)
        private val dlySendR = FloatArray(2048)

        private val trackPeaks = HashMap<Int, Float>(16)
        private val trackPeakL = HashMap<Int, Float>(16)
        private val trackPeakR = HashMap<Int, Float>(16)
        private val trackGrDb = HashMap<Int, Float>(16)
        private val busPeakL = HashMap<Int, Float>(MAX_CUSTOM_BUSES)
        private val busPeakR = HashMap<Int, Float>(MAX_CUSTOM_BUSES)
        private val busGrDb = HashMap<Int, Float>(MAX_CUSTOM_BUSES)
        private val pluginGrDb = HashMap<Int, Float>(32)
        private val pluginOutDb = HashMap<Int, Float>(32)

        fun processBlock(
            tracks: List<DawTrack>,
            buses: List<DawBus> = emptyList(),
            mutedOverrideIds: Set<Int>,
            startFrame: Long,
            frameCount: Int,
            masterGainDb: Float,
            masterFx: DawMasterFx,
            bpm: Float,
            metronomeOn: Boolean,
            out: FloatArray,
            skipFinalSafetyClip: Boolean = false
        ): MixBlockMeters {
            val n = min(frameCount, scratchL.size)
            mixL.fill(0f, 0, n)
            mixR.fill(0f, 0, n)
            revSendL.fill(0f, 0, n)
            revSendR.fill(0f, 0, n)
            dlySendL.fill(0f, 0, n)
            dlySendR.fill(0f, 0, n)
            var hasRevSend = false
            var hasDlySend = false
            trackPeaks.clear()
            trackPeakL.clear()
            trackPeakR.clear()
            trackGrDb.clear()
            busPeakL.clear()
            busPeakR.clear()
            busGrDb.clear()
            pluginGrDb.clear()
            pluginOutDb.clear()

            // Clear reusable custom bus input buffers & map busId -> buffer index
            busSlotById.clear()
            val activeBusCount = min(buses.size, MAX_CUSTOM_BUSES)
            for (bi in 0 until activeBusCount) {
                busBuffersL[bi].fill(0f, 0, n)
                busBuffersR[bi].fill(0f, 0, n)
                busSlotById[buses[bi].id] = bi
            }

            var anySolo = false
            for (i in 0 until tracks.size) if (tracks[i].solo) { anySolo = true; break }
            var anyBusSolo = false
            for (i in 0 until activeBusCount) if (buses[i].solo) { anyBusSolo = true; break }

            // Compute automatic PDC target latency across audible tracks (zero cost when no latent plugin is active)
            var maxTrackLatency = 0
            trackLatencyScratch.clear()
            for (i in 0 until tracks.size) {
                val tr = tracks[i]
                val aud = !tr.muted && tr.id !in mutedOverrideIds && (!anySolo || tr.solo)
                if (!aud || tr.fxPlugins.isEmpty()) continue
                val chain = trackFxChains[tr.id]
                val lat = chain?.latencySamples(tr.fxPlugins) ?: run {
                    var l = 0
                    for (p in tr.fxPlugins) if (p.enabled && p.mix > 0.001f && p.type == DawPluginType.KOBIR_CLARITY_AI) l += 256
                    l
                }
                if (lat > 0) {
                    trackLatencyScratch[tr.id] = lat
                    if (lat > maxTrackLatency) maxTrackLatency = lat
                }
            }

            // Pre-build smooth vocal-band sidechain envelope from the trigger track (if enabled)
            var sidechainGrDbBlock = 0f
            val scActive = masterFx.smoothSidechainEnabled && masterFx.smoothSidechainDepthDb > 0.05f && masterFx.smoothSidechainBlend > 0.01f
            val scSourceId = if (scActive) {
                masterFx.smoothSidechainSourceTrackId
                    ?: tracks.firstOrNull { !it.sidechainDuckTarget && it.name.contains("vox", ignoreCase = true) || (!it.sidechainDuckTarget && it.name.contains("vocal", ignoreCase = true)) }?.id
                    ?: tracks.firstOrNull { !it.sidechainDuckTarget }?.id
            } else null
            if (scActive && scSourceId != null) {
                val srcTrack = tracks.firstOrNull { it.id == scSourceId && !it.muted && it.id !in mutedOverrideIds }
                scTrigBuf.fill(0f, 0, n)
                if (srcTrack != null && srcTrack.clips.isNotEmpty()) {
                    val bStart = (startFrame * 1000L) / sr.toLong()
                    val bEnd = ((startFrame + n) * 1000L) / sr.toLong() + 1L
                    val srcGain = DspEngine.dbToLinear(srcTrack.gainDb.coerceIn(-36f, 12f))
                    for (clip in srcTrack.clips) {
                        if (clip.muted || clip.endMs < bStart || clip.startMs > bEnd) continue
                        val cSrc = clip.wav
                        val cSr = cSrc.sampleRate.toFloat()
                        val cCh = cSrc.channels.coerceAtLeast(1)
                        val srcFrames = cSrc.frameCount
                        val samples = cSrc.samples
                        val clipStartFrame = ((clip.startMs * sr) / 1000f).toLong()
                        val clipTrimInFrame = ((clip.trimInMs * cSr) / 1000f).toDouble()
                        val activeFrames = ((clip.activeDurationMs * sr) / 1000f).toLong().coerceAtLeast(1L)
                        val rateRatio = (cSr / sr).toDouble()
                        val cGain = DspEngine.dbToLinear(clip.gainDb.coerceIn(-24f, 18f)) * srcGain
                        for (i in 0 until n) {
                            val rel = (startFrame + i) - clipStartFrame
                            if (rel < 0L || rel >= activeFrames) continue
                            val idx = (clipTrimInFrame + rel.toDouble() * rateRatio).toInt()
                            if (idx < 0 || idx >= srcFrames) continue
                            val base = idx * cCh
                            if (base >= samples.size) continue
                            val mono = if (cCh >= 2 && base + 1 < samples.size) (samples[base] + samples[base + 1]) * 0.5f else samples[base]
                            scTrigBuf[i] += mono * cGain
                        }
                    }
                }
                val attC = exp(-1.0 / (masterFx.smoothSidechainAttackMs.coerceIn(5f, 120f) * 0.001 * sr))
                val relC = exp(-1.0 / (masterFx.smoothSidechainReleaseMs.coerceIn(60f, 700f) * 0.001 * sr))
                val maxDuckDb = masterFx.smoothSidechainDepthDb.coerceIn(0.5f, 8.0f).toDouble()
                val blend = masterFx.smoothSidechainBlend.coerceIn(0f, 1f).toDouble()
                var minScG = 1.0
                for (i in 0 until n) {
                    val bp = abs(scLpf.process(scHpf.process(scTrigBuf[i].toDouble())))
                    scEnv = if (bp > scEnv) attC * scEnv + (1.0 - attC) * bp else relC * scEnv + (1.0 - relC) * bp
                    val lvlDb = 20.0 * log10(max(scEnv, 1e-5))
                    val over = lvlDb - (-26.0)
                    // Silky 8 dB soft-knee curve clamped cleanly to maxDuckDb (never over-ducks!)
                    val duckDb = when {
                        over <= -4.0 -> 0.0
                        over >= 4.0 -> min(maxDuckDb, over * 0.42)
                        else -> {
                            val t = (over + 4.0) / 8.0
                            min(maxDuckDb, t * t * 4.0 * 0.42)
                        }
                    }
                    val targetG = DspEngine.dbToLinear(-duckDb.toFloat()).toDouble()
                    val blendedG = 1.0 - (1.0 - targetG) * blend
                    scSmoothGain += (blendedG - scSmoothGain) * 0.08
                    if (scSmoothGain < minScG) minScG = scSmoothGain
                    duckGainBuf[i] = scSmoothGain.toFloat()
                }
                sidechainGrDbBlock = (20.0 * log10(max(minScG, 1e-3))).toFloat().coerceAtMost(0f)
            } else {
                scEnv = 0.0
                scSmoothGain = 1.0
            }

            // Order tracks so non-duck targets mix cleanly, duck targets receive smooth duckGainBuf!
            for (t in tracks) {
                val audible = !t.muted && t.id !in mutedOverrideIds && (!anySolo || t.solo)
                if (!audible || t.clips.isEmpty()) {
                    trackPeaks[t.id] = 0f
                    trackPeakL[t.id] = 0f
                    trackPeakR[t.id] = 0f
                    trackGrDb[t.id] = 0f
                    continue
                }
                scratchL.fill(0f, 0, n)
                scratchR.fill(0f, 0, n)

                val tGain = DspEngine.dbToLinear(t.gainDb.coerceIn(-36f, 12f))
                // Standard -3 dB equal-power center pan law for clean mix headroom
                val panNorm = t.pan.coerceIn(-1f, 1f)
                val panL = sqrt(((1f - panNorm) * 0.5f).coerceIn(0f, 1f))
                val panR = sqrt(((1f + panNorm) * 0.5f).coerceIn(0f, 1f))

                val blockStartMs = (startFrame * 1000L) / sr.toLong()
                val blockEndMs = ((startFrame + n) * 1000L) / sr.toLong() + 1L

                for (clip in t.clips) {
                    if (clip.muted) continue
                    if (clip.endMs < blockStartMs || clip.startMs > blockEndMs) continue

                    val clipGain = DspEngine.dbToLinear(clip.gainDb.coerceIn(-24f, 18f))
                    val cSrc = clip.wav
                    val cSr = cSrc.sampleRate.toFloat()
                    val cCh = cSrc.channels.coerceAtLeast(1)
                    val srcFrames = cSrc.frameCount
                    val samples = cSrc.samples
                    val sampleLen = samples.size
                    val clipStartFrame = ((clip.startMs * sr) / 1000f).toLong()
                    val clipTrimInFrame = ((clip.trimInMs * cSr) / 1000f).toDouble()
                    val activeFrames = ((clip.activeDurationMs * sr) / 1000f).toLong().coerceAtLeast(1L)
                    val fadeInFrames = (clip.fadeInMs * 0.001f * sr).toLong()
                    val fadeOutFrames = (clip.fadeOutMs * 0.001f * sr).toLong()
                    val rateRatio = (cSr / sr).toDouble()

                    for (i in 0 until n) {
                        val rel = (startFrame + i) - clipStartFrame
                        if (rel < 0L || rel >= activeFrames) continue
                        // Smooth linear-interpolation resampling (eliminates 44.1kHz<->48kHz aliasing crackles!)
                        val srcPos = clipTrimInFrame + rel.toDouble() * rateRatio
                        val idx0 = srcPos.toInt()
                        if (idx0 < 0 || idx0 >= srcFrames) continue
                        val frac = (srcPos - idx0).toFloat()
                        val idx1 = if (idx0 + 1 < srcFrames) idx0 + 1 else idx0
                        val b0 = idx0 * cCh
                        val b1 = idx1 * cCh
                        if (b0 >= sampleLen || b1 >= sampleLen) continue

                        var fadeG = 1f
                        if (fadeInFrames > 0L && rel < fadeInFrames) {
                            fadeG *= rel.toFloat() / fadeInFrames.toFloat()
                        }
                        val rem = activeFrames - 1L - rel
                        if (fadeOutFrames > 0L && rem < fadeOutFrames) {
                            fadeG *= rem.toFloat() / fadeOutFrames.toFloat()
                        }

                        val g = clipGain * fadeG
                        val sL: Float
                        val sR: Float
                        if (!isLive && rateRatio != 1.0 && srcFrames >= 4) {
                            // Offline Render: 4-point Catmull-Rom cubic interpolation for cleaner highs
                            val i0 = (idx0 - 1).coerceAtLeast(0)
                            val i2 = (idx0 + 2).coerceAtMost(srcFrames - 1)
                            val bM1 = i0 * cCh
                            val b2 = i2 * cCh
                            val t = frac
                            val t2 = t * t
                            val t3 = t2 * t
                            val ly0 = samples[bM1]; val ly1 = samples[b0]; val ly2 = samples[b1]; val ly3 = samples[b2]
                            val la0 = -0.5f * ly0 + 1.5f * ly1 - 1.5f * ly2 + 0.5f * ly3
                            val la1 = ly0 - 2.5f * ly1 + 2.0f * ly2 - 0.5f * ly3
                            val la2 = -0.5f * ly0 + 0.5f * ly2
                            sL = (la0 * t3 + la1 * t2 + la2 * t + ly1) * g
                            if (cCh >= 2 && bM1 + 1 < sampleLen && b0 + 1 < sampleLen && b1 + 1 < sampleLen && b2 + 1 < sampleLen) {
                                val ry0 = samples[bM1 + 1]; val ry1 = samples[b0 + 1]; val ry2 = samples[b1 + 1]; val ry3 = samples[b2 + 1]
                                val ra0 = -0.5f * ry0 + 1.5f * ry1 - 1.5f * ry2 + 0.5f * ry3
                                val ra1 = ry0 - 2.5f * ry1 + 2.0f * ry2 - 0.5f * ry3
                                val ra2 = -0.5f * ry0 + 0.5f * ry2
                                sR = (ra0 * t3 + ra1 * t2 + ra2 * t + ry1) * g
                            } else {
                                sR = sL
                            }
                        } else {
                            val l0 = samples[b0]
                            val l1 = samples[b1]
                            sL = (l0 + (l1 - l0) * frac) * g
                            val r0 = if (cCh >= 2 && b0 + 1 < sampleLen) samples[b0 + 1] else l0
                            val r1 = if (cCh >= 2 && b1 + 1 < sampleLen) samples[b1 + 1] else l1
                            sR = (r0 + (r1 - r0) * frac) * g
                        }
                        scratchL[i] += if (sL.isFinite()) sL else 0f
                        scratchR[i] += if (sR.isFinite()) sR else 0f
                    }
                }

                // Run full per-track insert FX chain (skip completely when no plugins/legacy EQ exist)
                if (t.fxPlugins.isNotEmpty() || t.fx.eqEnabled) {
                    val fxChain = trackFxChains.getOrPut(t.id) { TrackPluginChainState(sr) }
                    fxChain.processBlock(
                        left = scratchL,
                        right = scratchR,
                        count = n,
                        plugins = t.fxPlugins,
                        legacyEq = t.fx,
                        bpm = bpm
                    )
                    trackGrDb[t.id] = fxChain.lastGainReductionDb
                    pluginGrDb.putAll(fxChain.lastPluginGrDb)
                    pluginOutDb.putAll(fxChain.lastPluginOutDb)
                } else {
                    trackGrDb[t.id] = 0f
                }

                // Apply automatic Plugin Delay Compensation (PDC) so all tracks stay phase-aligned
                if (maxTrackLatency > 0) {
                    val myLat = trackLatencyScratch[t.id] ?: 0
                    val comp = maxTrackLatency - myLat
                    if (comp > 0) applyPdcDelay(t.id, scratchL, scratchR, n, comp)
                }

                var tPeakL = 0f
                var tPeakR = 0f
                val revAmt = max(t.reverbSend, t.fx.reverbSend).coerceIn(0f, 1f)
                val dlyAmt = t.delaySend.coerceIn(0f, 1f)
                val hasAuto = t.automationPoints.isNotEmpty()
                val directBusSlot = t.outputBusId?.let { busSlotById[it] }
                var sendCount = 0
                if (t.busSends.isNotEmpty() && activeBusCount > 0) {
                    for ((bId, sendAmt) in t.busSends) {
                        if (sendAmt <= 0.005f || sendCount >= MAX_CUSTOM_BUSES) continue
                        val bSlot = busSlotById[bId] ?: continue
                        sendSlots[sendCount] = bSlot
                        sendAmts[sendCount] = sendAmt.coerceIn(0f, 1f)
                        sendPre[sendCount] = bId in t.busPreFader
                        sendCount++
                    }
                }
                // 16-sample sub-block linear automation gain interpolation (eliminates per-sample pow!)
                var autoCur = 1f
                var autoStep = 0f
                if (hasAuto) {
                    val startMsA = (startFrame * 1000f) / sr
                    autoCur = DspEngine.dbToLinear(evalAutomationDb(t.automationPoints, startMsA, sr))
                }
                val isDuckTarget = scActive && t.sidechainDuckTarget && t.id != scSourceId
                for (i in 0 until n) {
                    val autoG = if (hasAuto) {
                        if ((i and 15) == 0) {
                            val endIdx = min(i + 16, n)
                            val nextMsA = ((startFrame + endIdx) * 1000f) / sr
                            val autoTarget = DspEngine.dbToLinear(evalAutomationDb(t.automationPoints, nextMsA, sr))
                            autoStep = (autoTarget - autoCur) / max(1, endIdx - i).toFloat()
                        }
                        val g = autoCur
                        autoCur += autoStep
                        g
                    } else 1f
                    val scG = if (isDuckTarget) duckGainBuf[i] else 1f
                    val preL = scratchL[i]
                    val preR = scratchR[i]
                    val outL = preL * tGain * panL * autoG * scG
                    val outR = preR * tGain * panR * autoG * scG

                    // Flexible direct output routing: Master Stereo Out OR target custom Bus!
                    if (directBusSlot != null) {
                        busBuffersL[directBusSlot][i] += outL
                        busBuffersR[directBusSlot][i] += outR
                    } else {
                        mixL[i] += outL
                        mixR[i] += outR
                    }

                    // Per-bus Aux Sends (zero-allocation pre-resolved arrays!)
                    for (si in 0 until sendCount) {
                        val bSlot = sendSlots[si]
                        val s = sendAmts[si]
                        if (sendPre[si]) {
                            busBuffersL[bSlot][i] += preL * s
                            busBuffersR[bSlot][i] += preR * s
                        } else {
                            busBuffersL[bSlot][i] += outL * s
                            busBuffersR[bSlot][i] += outR * s
                        }
                    }

                    if (revAmt > 0.005f) {
                        val rL = outL * revAmt
                        val rR = outR * revAmt
                        revSendL[i] += rL
                        revSendR[i] += rR
                        if (!hasRevSend && (abs(rL) > 1e-4f || abs(rR) > 1e-4f)) hasRevSend = true
                    }
                    if (dlyAmt > 0.005f) {
                        val dL = outL * dlyAmt
                        val dR = outR * dlyAmt
                        dlySendL[i] += dL
                        dlySendR[i] += dR
                        if (!hasDlySend && (abs(dL) > 1e-4f || abs(dR) > 1e-4f)) hasDlySend = true
                    }
                    val al = abs(outL)
                    val ar = abs(outR)
                    if (al > tPeakL) tPeakL = al
                    if (ar > tPeakR) tPeakR = ar
                }
                trackPeakL[t.id] = tPeakL
                trackPeakR[t.id] = tPeakR
                trackPeaks[t.id] = max(tPeakL, tPeakR)
            }

            // === Process Every Custom User Bus (Full 10-slot flagship plugin chain + Fader/Pan/M/S!) ===
            for (bi in 0 until activeBusCount) {
                val bus = buses[bi]
                val bAudible = !bus.muted && (!anyBusSolo || bus.solo)
                if (!bAudible) {
                    busPeakL[bus.id] = 0f
                    busPeakR[bus.id] = 0f
                    busGrDb[bus.id] = 0f
                    continue
                }
                val bL = busBuffersL[bi]
                val bR = busBuffersR[bi]
                val bChain = busFxChains.getOrPut(bus.id) { TrackPluginChainState(sr) }
                bChain.processBlock(
                    left = bL,
                    right = bR,
                    count = n,
                    plugins = bus.fxPlugins,
                    legacyEq = DawTrackFx(),
                    bpm = bpm
                )
                busGrDb[bus.id] = bChain.lastGainReductionDb
                pluginGrDb.putAll(bChain.lastPluginGrDb)
                pluginOutDb.putAll(bChain.lastPluginOutDb)

                val bGain = DspEngine.dbToLinear(bus.gainDb.coerceIn(-36f, 12f))
                val bPan = bus.pan.coerceIn(-1f, 1f)
                val bPanL = sqrt(((1f - bPan) * 0.5f).coerceIn(0f, 1f))
                val bPanR = sqrt(((1f + bPan) * 0.5f).coerceIn(0f, 1f))
                var pkL = 0f
                var pkR = 0f
                for (i in 0 until n) {
                    val oL = bL[i] * bGain * bPanL
                    val oR = bR[i] * bGain * bPanR
                    mixL[i] += oL
                    mixR[i] += oR
                    val al = abs(oL); val ar = abs(oR)
                    if (al > pkL) pkL = al
                    if (ar > pkR) pkR = ar
                }
                busPeakL[bus.id] = pkL
                busPeakR[bus.id] = pkR
            }

            // Shared AUX REVERB Send Bus — Custom ANY-plugin chain OR built-in VintageVerb + Ducking Tail!
            var auxRevDuckDbBlock = 0f
            val revRetGain = masterFx.reverbReturnGain.coerceIn(0f, 1f)
            if (hasRevSend && revRetGain > 0.005f) {
                revTailBlocks = ((sr * 3.8f) / n.coerceAtLeast(1)).toInt().coerceAtLeast(16)
            }
            if (revRetGain > 0.005f && revTailBlocks > 0) {
                // Capture dry vocal send envelope BEFORE reverb for smooth cinematic Ducking Tail
                if (masterFx.reverbDuckEnabled && masterFx.reverbDuckDepthDb > 0.1f) {
                    val rAtt = exp(-1.0 / (0.018 * sr))
                    val rRel = exp(-1.0 / (masterFx.reverbDuckReleaseMs.coerceIn(60f, 800f) * 0.001 * sr))
                    val maxRDuck = masterFx.reverbDuckDepthDb.coerceIn(0f, 10f).toDouble()
                    var minRG = 1.0
                    for (i in 0 until n) {
                        val pk = max(abs(revSendL[i]), abs(revSendR[i])).toDouble()
                        revDuckEnv = if (pk > revDuckEnv) rAtt * revDuckEnv + (1.0 - rAtt) * pk else rRel * revDuckEnv + (1.0 - rRel) * pk
                        val dDb = min(maxRDuck, max(0.0, 20.0 * log10(max(revDuckEnv, 1e-5)) + 28.0) * 0.45)
                        val tg = DspEngine.dbToLinear(-dDb.toFloat()).toDouble()
                        revDuckGain += (tg - revDuckGain) * 0.08
                        if (revDuckGain < minRG) minRG = revDuckGain
                        revDuckBuf[i] = revDuckGain.toFloat()
                    }
                    auxRevDuckDbBlock = (20.0 * log10(max(minRG, 1e-3))).toFloat().coerceAtMost(0f)
                } else {
                    revDuckGain = 1.0
                    revDuckBuf.fill(1f, 0, n)
                }

                val useCustomRevChain = masterFx.auxReverbPlugins.isNotEmpty()
                if (useCustomRevChain) {
                    auxReverbFxChain.processBlock(
                        left = revSendL,
                        right = revSendR,
                        count = n,
                        plugins = masterFx.auxReverbPlugins,
                        legacyEq = DawTrackFx(),
                        bpm = bpm
                    )
                    pluginGrDb.putAll(auxReverbFxChain.lastPluginGrDb)
                    pluginOutDb.putAll(auxReverbFxChain.lastPluginOutDb)
                    for (i in 0 until n) {
                        val g = revRetGain * revDuckBuf[i]
                        mixL[i] += revSendL[i] * g
                        mixR[i] += revSendR[i] * g
                    }
                    if (!hasRevSend) revTailBlocks--
                } else {
                    val vvState = KobirV2Store.vintageVerb.current(KobirV2Store.AUX_REVERB_PLUGIN_ID)
                    if (!vvState.bypass) {
                        auxVintageVerb.processBlock(revSendL, revSendR, n, vvState)
                        for (i in 0 until n) {
                            val g = revRetGain * revDuckBuf[i]
                            mixL[i] += revSendL[i] * g
                            mixR[i] += revSendR[i] * g
                        }
                        if (!hasRevSend) revTailBlocks--
                    } else {
                        revTailBlocks = 0
                    }
                }
            } else {
                revDuckEnv = 0.0
                revDuckGain = 1.0
            }

            // Shared AUX DELAY Send Bus — smooth Ducking Tail blooms gracefully in vocal pauses!
            var auxDlyDuckDbBlock = 0f
            val dlyRetGain = masterFx.delayReturnGain.coerceIn(0f, 1f)
            if (hasDlySend && dlyRetGain > 0.005f) {
                dlyTailBlocks = ((sr * 3.2f) / n.coerceAtLeast(1)).toInt().coerceAtLeast(16)
            }
            if (dlyRetGain > 0.005f && dlyTailBlocks > 0) {
                if (masterFx.delayDuckEnabled && masterFx.delayDuckDepthDb > 0.1f) {
                    val dAtt = exp(-1.0 / (0.016 * sr))
                    val dRel = exp(-1.0 / (masterFx.delayDuckReleaseMs.coerceIn(60f, 900f) * 0.001 * sr))
                    val maxDDuck = masterFx.delayDuckDepthDb.coerceIn(0f, 10f).toDouble()
                    var minDG = 1.0
                    for (i in 0 until n) {
                        val pk = max(abs(dlySendL[i]), abs(dlySendR[i])).toDouble()
                        dlyDuckEnv = if (pk > dlyDuckEnv) dAtt * dlyDuckEnv + (1.0 - dAtt) * pk else dRel * dlyDuckEnv + (1.0 - dRel) * pk
                        val dDb = min(maxDDuck, max(0.0, 20.0 * log10(max(dlyDuckEnv, 1e-5)) + 28.0) * 0.48)
                        val tg = DspEngine.dbToLinear(-dDb.toFloat()).toDouble()
                        dlyDuckGain += (tg - dlyDuckGain) * 0.08
                        if (dlyDuckGain < minDG) minDG = dlyDuckGain
                        dlyDuckBuf[i] = dlyDuckGain.toFloat()
                    }
                    auxDlyDuckDbBlock = (20.0 * log10(max(minDG, 1e-3))).toFloat().coerceAtMost(0f)
                } else {
                    dlyDuckGain = 1.0
                    dlyDuckBuf.fill(1f, 0, n)
                }

                val hdState = KobirV2Store.hDelay.current(KobirV2Store.AUX_DELAY_PLUGIN_ID)
                if (!hdState.bypass) {
                    auxHDelay.processBlock(dlySendL, dlySendR, n, hdState, bpm)
                    for (i in 0 until n) {
                        val g = dlyRetGain * dlyDuckBuf[i]
                        mixL[i] += dlySendL[i] * g
                        mixR[i] += dlySendR[i] * g
                    }
                    if (!hasDlySend) dlyTailBlocks--
                } else {
                    dlyTailBlocks = 0
                }
            } else {
                dlyDuckEnv = 0.0
                dlyDuckGain = 1.0
            }

            // Synthesized Metronome Click Track
            if (metronomeOn) {
                val samplesPerBeat = (sr * 60f / bpm.coerceIn(50f, 220f)).toLong().coerceAtLeast(1000L)
                val clickLen = (sr * 0.025f).toLong()
                for (i in 0 until n) {
                    val gF = startFrame + i
                    val inBeat = gF % samplesPerBeat
                    if (inBeat < clickLen) {
                        val beatIdx = (gF / samplesPerBeat) % 4L
                        val freq = if (beatIdx == 0L) 1650f else 1080f
                        val env = exp(-inBeat / (sr * 0.005f))
                        val click = (sin(2.0 * PI * freq * inBeat / sr) * env * 0.24).toFloat()
                        mixL[i] += click
                        mixR[i] += click
                    }
                }
            }

            // === Custom 10-Slot Master Bus Flagship Plugin Chain (with instant A/B Bypass!) ===
            var masterLimGrDb = 0f
            if (!masterFx.masterBypass && masterFx.masterPlugins.isNotEmpty()) {
                masterFxChain.processBlock(
                    left = mixL,
                    right = mixR,
                    count = n,
                    plugins = masterFx.masterPlugins,
                    legacyEq = DawTrackFx(),
                    bpm = bpm
                )
                pluginGrDb.putAll(masterFxChain.lastPluginGrDb)
                pluginOutDb.putAll(masterFxChain.lastPluginOutDb)
                if (masterFxChain.lastGainReductionDb < masterLimGrDb) {
                    masterLimGrDb = masterFxChain.lastGainReductionDb
                }
            }

            // Master Bus Gain + Soft-Knee Analog Headroom & Safety Limiter
            val driveDb = if (masterFx.masterBypass) 0f else masterFx.limiterDriveDb.coerceIn(0f, 14f)
            val targetMGain = DspEngine.dbToLinear((masterGainDb + driveDb).coerceIn(-24f, 18f))
            if (!masterStateInit) {
                smoothMasterGain = targetMGain
                smoothMasterWidth = masterFx.stereoWidth.coerceIn(0f, 2f)
                masterStateInit = true
            }
            val ceil = DspEngine.dbToLinear(masterFx.limiterCeilingDb.coerceIn(-6f, -0.3f))
            val limAtt = exp(-1f / (0.0012f * sr))
            val limRel = exp(-1f / (0.085f * sr))
            var mPeakL = 0f
            var mPeakR = 0f
            var minLimG = 1f
            var sumSq = 0.0

            val targetMWidth = if (masterFx.monoCheck) 0f else masterFx.stereoWidth.coerceIn(0f, 2f)
            for (i in 0 until n) {
                smoothMasterGain += (targetMGain - smoothMasterGain) * 0.01f
                smoothMasterWidth += (targetMWidth - smoothMasterWidth) * 0.01f
                var l = mixL[i] * smoothMasterGain
                var r = mixR[i] * smoothMasterGain
                if (!l.isFinite()) l = 0f
                if (!r.isFinite()) r = 0f
                if (abs(smoothMasterWidth - 1f) > 0.002f) {
                    val mid = (l + r) * 0.5f
                    val side = (l - r) * 0.5f * smoothMasterWidth
                    l = mid + side
                    r = mid - side
                }
                // Gentle analog soft-knee before limiter keeps hot mixes warm instead of crackling
                if (abs(l) > 0.85f) l = fastTanhF(l * 0.9f) / 0.9f
                if (abs(r) > 0.85f) r = fastTanhF(r * 0.9f) / 0.9f
                val peak = max(abs(l), abs(r))
                val des = if (peak > ceil) ceil / peak else 1f
                limiterGain = if (des < limiterGain) {
                    limAtt * limiterGain + (1f - limAtt) * des
                } else {
                    limRel * limiterGain + (1f - limRel)
                }
                if (limiterGain < minLimG) minLimG = limiterGain
                l *= limiterGain
                r *= limiterGain
                // Soft ceiling safety guard (skip when native C++ AAudio safety limiter runs downstream)
                if (!skipFinalSafetyClip) {
                    if (abs(l) > ceil) l = fastTanhF(l / ceil) * ceil
                    if (abs(r) > ceil) r = fastTanhF(r / ceil) * ceil
                }
                out[i * 2] = l
                out[i * 2 + 1] = r
                val al = abs(l); val ar = abs(r)
                if (al > mPeakL) mPeakL = al
                if (ar > mPeakR) mPeakR = ar
                sumSq += (l * l + r * r) * 0.5
            }
            masterLimGrDb = min(masterLimGrDb, (20f * log10(max(minLimG, 1e-3f))).coerceAtMost(0f))

            return MixBlockMeters(
                trackPeaks = trackPeaks,
                trackPeakL = trackPeakL,
                trackPeakR = trackPeakR,
                trackGrDb = trackGrDb,
                busPeakL = busPeakL,
                busPeakR = busPeakR,
                busGrDb = busGrDb,
                pluginGrDb = pluginGrDb,
                pluginOutDb = pluginOutDb,
                masterPeakL = mPeakL,
                masterPeakR = mPeakR,
                masterRms = sqrt(sumSq / n.coerceAtLeast(1)).toFloat(),
                masterGrDb = masterLimGrDb,
                sidechainGrDb = sidechainGrDbBlock,
                auxRevDuckDb = auxRevDuckDbBlock,
                auxDlyDuckDb = auxDlyDuckDbBlock
            )
        }

        private fun evalAutomationDb(points: List<AutomationPoint>, posMs: Float, sampleRate: Float): Float {
            val frame = (posMs * 0.001f * sampleRate).toInt()
            if (frame <= points.first().frame) return points.first().gainDb
            if (frame >= points.last().frame) return points.last().gainDb
            for (i in 0 until points.size - 1) {
                val a = points[i]
                val b = points[i + 1]
                if (frame in a.frame..b.frame) {
                    val t = (frame - a.frame).toFloat() / max(1, b.frame - a.frame)
                    return a.gainDb + (b.gainDb - a.gainDb) * t
                }
            }
            return 0f
        }
    }
}
