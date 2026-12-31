package com.example.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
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
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Low-Latency Real-time Multitrack DAW Streaming Audio Engine (Audio Evolution Mobile style).
 * Mixes arbitrary parallel tracks with selectable 128/256/512-sample low-latency blocks,
 * 13 serial insert plugins, customizable stereo AUX Reverb Send Return (Mode/Pre-Delay/LowCut/Room/Damp/Width),
 * customizable stereo Ping-Pong AUX Delay Send Return (Sync/Time/Feedback/LowCut/HighCut),
 * automation curves, cycle loop range, synthesized metronome click, and master brickwall limiting.
 */
class MultitrackDawEngine(val sampleRate: Int = 48000) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val trackLock = Any()
    private val sessionSeq = AtomicLong(0L)
    private var playJob: Job? = null
    private var track: AudioTrack? = null

    private val tracksRef = AtomicReference<List<DawTrack>>(emptyList())
    private val masterGainDbRef = AtomicReference(0f)
    private val masterFxRef = AtomicReference(DawMasterFx())
    private val bpmRef = AtomicReference(120f)
    private val latencyModeRef = AtomicReference(DawLatencyMode.SAFE)
    private val metronomeFlag = AtomicBoolean(false)
    private val loopEnabledFlag = AtomicBoolean(false)
    private val loopStartMsRef = AtomicLong(0L)
    private val loopEndMsRef = AtomicLong(16000L)
    private val maxEndMsRef = AtomicLong(16000L)
    private val playFrameRef = AtomicLong(0L)
    private val declickPending = AtomicBoolean(true)
    private val isPlayingFlag = AtomicBoolean(false)

    private val _isPlaying = MutableStateFlow(false)
    val isPlaying: StateFlow<Boolean> = _isPlaying.asStateFlow()

    private val _positionMs = MutableStateFlow(0L)
    val positionMs: StateFlow<Long> = _positionMs.asStateFlow()

    private val _totalDurationMs = MutableStateFlow(16000L)
    val totalDurationMs: StateFlow<Long> = _totalDurationMs.asStateFlow()

    private val _latencyMode = MutableStateFlow(DawLatencyMode.SAFE)
    val latencyMode: StateFlow<DawLatencyMode> = _latencyMode.asStateFlow()

    private val _meters = MutableStateFlow(DawMeterSnapshot())
    val meters: StateFlow<DawMeterSnapshot> = _meters.asStateFlow()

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
        _positionMs.value = safeMs
    }

    fun stepMs(deltaMs: Long) {
        seekToMs(_positionMs.value + deltaMs)
    }

    fun togglePlay() {
        if (isPlayingFlag.get()) pause() else play()
    }

    fun play(mutedTrackIds: Set<Int> = emptySet()) {
        stopInternal(resetPos = false)
        val mySession = sessionSeq.incrementAndGet()
        isPlayingFlag.set(true)
        declickPending.set(true)
        _isPlaying.value = true

        playJob = scope.launch {
            android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_URGENT_AUDIO)
            val sr = sampleRate
            val mode = latencyModeRef.get()
            val minBuf = AudioTrack.getMinBufferSize(
                sr,
                AudioFormat.CHANNEL_OUT_STEREO,
                AudioFormat.ENCODING_PCM_16BIT
            ).coerceAtLeast(4096)
            val targetBytes = when (mode) {
                DawLatencyMode.ZERO_LIVE -> max(minBuf * 2, 6144)
                DawLatencyMode.ULTRA_LOW -> max(minBuf * 2, 10240)
                DawLatencyMode.BALANCED -> max(minBuf * 3, 16384)
                DawLatencyMode.SAFE -> max(minBuf * 4, 24576)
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
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
                        .build()
                )
                .setBufferSizeInBytes(targetBytes)
                .setTransferMode(AudioTrack.MODE_STREAM)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val perfMode = when (mode) {
                    DawLatencyMode.ZERO_LIVE, DawLatencyMode.ULTRA_LOW -> AudioTrack.PERFORMANCE_MODE_LOW_LATENCY
                    DawLatencyMode.BALANCED, DawLatencyMode.SAFE -> AudioTrack.PERFORMANCE_MODE_NONE
                }
                builder.setPerformanceMode(perfMode)
            }
            val audioTrack = builder.build()

            synchronized(trackLock) {
                if (!isActive || sessionSeq.get() != mySession || !isPlayingFlag.get()) {
                    runCatching { audioTrack.release() }
                    return@launch
                }
                track = audioTrack
            }

            val state = MultitrackMixerState(sr.toFloat())
            val lufs = LufsTracker()
            val fftAnalyzer = SpectrumAnalyzer(32)
            val maxChunk = 512
            val outFloat = FloatArray(maxChunk * 2)
            val outPcm = ShortArray(maxChunk * 2)
            var meterTick = 0
            val declickSamples = 128

            try {
                audioTrack.play()
                while (isActive && isPlayingFlag.get() && sessionSeq.get() == mySession) {
                    val curMode = latencyModeRef.get()
                    val chunk = curMode.blockFrames.coerceIn(64, maxChunk)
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
                        _positionMs.value = restartMs
                    } else if (!loopOn && posMs >= maxEndMs + 250L && !metronomeFlag.get()) {
                        playFrameRef.set(0L)
                        _positionMs.value = 0L
                        break
                    }

                    val meterOut = state.processBlock(
                        tracks = tracks,
                        mutedOverrideIds = mutedTrackIds,
                        startFrame = frame,
                        frameCount = chunk,
                        masterGainDb = masterGainDbRef.get(),
                        masterFx = masterFxRef.get(),
                        bpm = bpmRef.get(),
                        metronomeOn = metronomeFlag.get(),
                        out = outFloat
                    )

                    val doFade = declickPending.compareAndSet(true, false)
                    val fadeLen = min(declickSamples, chunk)
                    val sampleCount = chunk * 2
                    for (i in 0 until chunk) {
                        val ramp = if (doFade && i < fadeLen) i.toFloat() / fadeLen else 1f
                        var fl = outFloat[i * 2] * ramp
                        var fr = outFloat[i * 2 + 1] * ramp
                        if (!fl.isFinite()) fl = 0f
                        if (!fr.isFinite()) fr = 0f
                        outPcm[i * 2] = (fl.coerceIn(-1f, 1f) * 32767f).toInt().coerceIn(-32768, 32767).toShort()
                        outPcm[i * 2 + 1] = (fr.coerceIn(-1f, 1f) * 32767f).toInt().coerceIn(-32768, 32767).toShort()
                    }
                    val written = audioTrack.write(outPcm, 0, sampleCount, AudioTrack.WRITE_BLOCKING)
                    if (written < 0) break

                    val next = frame + chunk
                    playFrameRef.set(next)

                    // Throttle UI meter emissions to ~30 Hz & snapshot mutable maps safely (zero CME / GC stutter)
                    meterTick++
                    val emitEvery = when {
                        chunk <= 64 -> 24
                        chunk <= 128 -> 12
                        chunk <= 256 -> 6
                        else -> 3
                    }
                    val dt = chunk.toFloat() / sr
                    val mLufs = lufs.update(meterOut.masterRms, dt)
                    if (meterTick % emitEvery == 0 && sessionSeq.get() == mySession) {
                        _positionMs.value = (next * 1000L) / sr
                        val vuCopy = HashMap<Int, Float>(meterOut.trackPeaks.size)
                        for ((k, v) in meterOut.trackPeaks) vuCopy[k] = toDb(v)
                        val peakLCopy = HashMap<Int, Float>(meterOut.trackPeakL.size)
                        for ((k, v) in meterOut.trackPeakL) peakLCopy[k] = toDb(v)
                        val peakRCopy = HashMap<Int, Float>(meterOut.trackPeakR.size)
                        for ((k, v) in meterOut.trackPeakR) peakRCopy[k] = toDb(v)

                        // Compute Phase Correlation, Mid/Side RMS & Goniometer Scope only at ~30 Hz UI tick
                        var sumLR = 0.0
                        var sumL2 = 0.0
                        var sumR2 = 0.0
                        var sumM2 = 0.0
                        var sumS2 = 0.0
                        val scopePts = ArrayList<Float>(64)
                        val step = max(1, chunk / 32)
                        for (i in 0 until chunk) {
                            val lv = outFloat[i * 2]
                            val rv = outFloat[i * 2 + 1]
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
                        val midDb = toDb(sqrt(sumM2 / chunk.coerceAtLeast(1)).toFloat())
                        val sideDb = toDb(sqrt(sumS2 / chunk.coerceAtLeast(1)).toFloat())
                        // Throttle 512-pt FFT to ~15 Hz so heavy DSP chains never stall the audio write loop
                        val specBins = if ((meterTick / emitEvery) % 2 == 0) {
                            fftAnalyzer.computeNormalizedBins(outFloat, sampleCount, 2, sr.toFloat())
                        } else {
                            _meters.value.masterSpectrumBins
                        }

                        _meters.value = DawMeterSnapshot(
                            trackVuDb = vuCopy,
                            trackPeakL = peakLCopy,
                            trackPeakR = peakRCopy,
                            trackGrDb = HashMap(meterOut.trackGrDb),
                            pluginGrDb = HashMap(meterOut.pluginGrDb),
                            pluginOutDb = HashMap(meterOut.pluginOutDb),
                            masterPeakL = toDb(meterOut.masterPeakL),
                            masterPeakR = toDb(meterOut.masterPeakR),
                            masterLufs = mLufs,
                            masterGrDb = meterOut.masterGrDb,
                            masterPhaseCorr = phaseCorr,
                            masterMidDb = midDb,
                            masterSideDb = sideDb,
                            masterSpectrumBins = specBins,
                            masterScopePoints = scopePts,
                            isClipping = max(meterOut.masterPeakL, meterOut.masterPeakR) >= 0.99f,
                            latencyMode = curMode
                        )
                    }
                }
            } finally {
                synchronized(trackLock) {
                    runCatching {
                        audioTrack.pause()
                        audioTrack.flush()
                        audioTrack.stop()
                    }
                    runCatching { audioTrack.release() }
                    if (track === audioTrack) track = null
                }
                if (sessionSeq.get() == mySession) {
                    isPlayingFlag.set(false)
                    _isPlaying.value = false
                    _meters.value = DawMeterSnapshot(latencyMode = latencyModeRef.get())
                }
            }
        }
    }

    fun pause() = stopInternal(resetPos = false)

    fun stop() = stopInternal(resetPos = true)

    private fun stopInternal(resetPos: Boolean) {
        sessionSeq.incrementAndGet()
        isPlayingFlag.set(false)
        playJob?.cancel()
        playJob = null
        synchronized(trackLock) {
            // Only pause/flush here — the IO coroutine's finally block exclusively releases AudioTrack!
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
            bpm: Float = 120f
        ): WavData {
            val endMs = (tracks.flatMap { it.clips }.maxOfOrNull { it.endMs } ?: 0L).coerceAtLeast(100L)
            val totalFrames = ((endMs * targetSampleRate) / 1000L).toInt().coerceAtLeast(1)
            val out = FloatArray(totalFrames * 2)
            val block = FloatArray(1024 * 2)
            val state = MultitrackMixerState(targetSampleRate.toFloat())
            var frame = 0
            while (frame < totalFrames) {
                val count = min(1024, totalFrames - frame)
                state.processBlock(
                    tracks = tracks,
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
            return WavData(out, targetSampleRate, channels = 2, sourceBitDepth = 24)
        }
    }

    private data class MixBlockMeters(
        val trackPeaks: Map<Int, Float>,
        val trackPeakL: Map<Int, Float>,
        val trackPeakR: Map<Int, Float>,
        val trackGrDb: Map<Int, Float>,
        val pluginGrDb: Map<Int, Float>,
        val pluginOutDb: Map<Int, Float>,
        val masterPeakL: Float,
        val masterPeakR: Float,
        val masterRms: Float,
        val masterGrDb: Float
    )

    private class MultitrackMixerState(private val sr: Float) {
        private val trackFxChains = mutableMapOf<Int, TrackPluginChainState>()
        private val masterFxChain = TrackPluginChainState(sr)

        // Shared AUX Reverb Send Bus (Pre-delay + Low Cut + 4 Stereo Damped Combs + Stereo Width)
        private val revPreSize = (sr * 0.18f).toInt().coerceAtLeast(256)
        private val revPreL = FloatArray(revPreSize)
        private val revPreR = FloatArray(revPreSize)
        private var revPreWrite = 0
        private val revHpL = Biquad.highPass(180f, sr, 0.707f)
        private val revHpR = Biquad.highPass(180f, sr, 0.707f)
        private var lastRevHp = 180f
        private val revCombL = intArrayOf(1116, 1356, 1491, 1617).map { FloatArray((it * sr / 44100f).toInt().coerceAtLeast(32)) }
        private val revCombR = intArrayOf(1188, 1422, 1557, 1685).map { FloatArray((it * sr / 44100f).toInt().coerceAtLeast(32)) }
        private val combIdxL = IntArray(4)
        private val combIdxR = IntArray(4)
        private val revLpL = FloatArray(4)
        private val revLpR = FloatArray(4)

        // Shared AUX Stereo Ping-Pong Delay Send Bus (Time/Sync + Feedback + LowCut + HighCut)
        private val dlyBufSize = (sr * 1.4f).toInt().coerceAtLeast(1024)
        private val dlyBufL = FloatArray(dlyBufSize)
        private val dlyBufR = FloatArray(dlyBufSize)
        private var dlyWrite = 0
        private val dlyHpL = Biquad.highPass(220f, sr, 0.707f)
        private val dlyHpR = Biquad.highPass(220f, sr, 0.707f)
        private var dlyLpStateL = 0f
        private var dlyLpStateR = 0f
        private var lastDlyHp = 220f

        private var limiterGain = 1f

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
        private val pluginGrDb = HashMap<Int, Float>(32)
        private val pluginOutDb = HashMap<Int, Float>(32)
        private val masterPluginsScratch = ArrayList<DawFxPlugin>(4)

        fun processBlock(
            tracks: List<DawTrack>,
            mutedOverrideIds: Set<Int>,
            startFrame: Long,
            frameCount: Int,
            masterGainDb: Float,
            masterFx: DawMasterFx,
            bpm: Float,
            metronomeOn: Boolean,
            out: FloatArray
        ): MixBlockMeters {
            val n = min(frameCount, scratchL.size)
            mixL.fill(0f, 0, n)
            mixR.fill(0f, 0, n)
            revSendL.fill(0f, 0, n)
            revSendR.fill(0f, 0, n)
            dlySendL.fill(0f, 0, n)
            dlySendR.fill(0f, 0, n)
            trackPeaks.clear()
            trackPeakL.clear()
            trackPeakR.clear()
            trackGrDb.clear()
            pluginGrDb.clear()
            pluginOutDb.clear()

            var anySolo = false
            for (i in 0 until tracks.size) if (tracks[i].solo) { anySolo = true; break }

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
                        val l0 = samples[b0]
                        val l1 = samples[b1]
                        val sL = (l0 + (l1 - l0) * frac) * g
                        val r0 = if (cCh >= 2 && b0 + 1 < sampleLen) samples[b0 + 1] else l0
                        val r1 = if (cCh >= 2 && b1 + 1 < sampleLen) samples[b1 + 1] else l1
                        val sR = (r0 + (r1 - r0) * frac) * g
                        scratchL[i] += if (sL.isFinite()) sL else 0f
                        scratchR[i] += if (sR.isFinite()) sR else 0f
                    }
                }

                // Run full per-track insert FX chain (13 studio plugins)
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

                var tPeakL = 0f
                var tPeakR = 0f
                val revAmt = max(t.reverbSend, t.fx.reverbSend).coerceIn(0f, 1f)
                val dlyAmt = t.delaySend.coerceIn(0f, 1f)
                val hasAuto = t.automationPoints.isNotEmpty()
                for (i in 0 until n) {
                    val autoG = if (hasAuto) {
                        val posMs = ((startFrame + i) * 1000f) / sr
                        DspEngine.dbToLinear(evalAutomationDb(t.automationPoints, posMs, sr))
                    } else 1f
                    val outL = scratchL[i] * tGain * panL * autoG
                    val outR = scratchR[i] * tGain * panR * autoG
                    mixL[i] += outL
                    mixR[i] += outR
                    if (revAmt > 0.005f) {
                        revSendL[i] += outL * revAmt
                        revSendR[i] += outR * revAmt
                    }
                    if (dlyAmt > 0.005f) {
                        dlySendL[i] += outL * dlyAmt
                        dlySendR[i] += outR * dlyAmt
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

            // Shared Customizable AUX REVERB RETURN Bus (Mode, Pre-Delay, LowCut, Room, Damp, Stereo Width)
            val revRetGain = masterFx.reverbReturnGain.coerceIn(0f, 1f)
            if (revRetGain > 0.005f) {
                val rMode = masterFx.reverbMode
                val revHpHz = masterFx.reverbLowCutHz.coerceIn(40f, 900f)
                if (abs(revHpHz - lastRevHp) > 10f) {
                    val c = Biquad.highPass(revHpHz, sr, 0.707f)
                    revHpL.copyCoefficientsFrom(c); revHpR.copyCoefficientsFrom(c); lastRevHp = revHpHz
                }
                val preSmp = ((masterFx.reverbPreDelayMs.coerceIn(0f, 150f) * 0.001f) * sr).toInt().coerceIn(0, revPreSize - 2)
                val sizeScaled = (masterFx.reverbRoomSize.coerceIn(0f, 1f) * rMode.sizeScale).coerceIn(0.1f, 0.98f)
                val fb = (0.48f + sizeScaled * 0.41f).coerceIn(0.45f, 0.90f)
                val damp = (masterFx.reverbDamping.coerceIn(0f, 0.9f) + rMode.dampOffset).coerceIn(0.06f, 0.88f)
                val width = masterFx.reverbWidth.coerceIn(0f, 1.4f)

                for (i in 0 until n) {
                    val sL = revHpL.process(revSendL[i])
                    val sR = revHpR.process(revSendR[i])
                    revPreL[revPreWrite] = sL
                    revPreR[revPreWrite] = sR
                    val rp = (revPreWrite - preSmp + revPreSize) % revPreSize
                    val inL = revPreL[rp]
                    val inR = revPreR[rp]
                    revPreWrite = (revPreWrite + 1) % revPreSize

                    var rL = 0f
                    var rR = 0f
                    for (c in 0 until 4) {
                        val bL = revCombL[c]; val iL = combIdxL[c]
                        val oL = bL[iL]
                        revLpL[c] = oL * (1f - damp) + revLpL[c] * damp
                        bL[iL] = (inL * 0.25f + revLpL[c] * fb).coerceIn(-3f, 3f)
                        combIdxL[c] = (iL + 1) % bL.size
                        rL += oL

                        val bR = revCombR[c]; val iR = combIdxR[c]
                        val oR = bR[iR]
                        revLpR[c] = oR * (1f - damp) + revLpR[c] * damp
                        bR[iR] = (inR * 0.25f + revLpR[c] * fb).coerceIn(-3f, 3f)
                        combIdxR[c] = (iR + 1) % bR.size
                        rR += oR
                    }
                    val mid = (rL + rR) * 0.5f
                    val side = (rL - rR) * 0.5f * width
                    mixL[i] += (mid + side) * 0.28f * revRetGain
                    mixR[i] += (mid - side) * 0.28f * revRetGain
                }
            }

            // Shared Customizable AUX STEREO PING-PONG DELAY RETURN Bus
            val dlyRetGain = masterFx.delayReturnGain.coerceIn(0f, 1f)
            if (dlyRetGain > 0.005f) {
                val hpHz = masterFx.delayLowCutHz.coerceIn(40f, 1200f)
                val lpHz = masterFx.delayHighCutHz.coerceIn(1200f, 14000f)
                if (abs(hpHz - lastDlyHp) > 15f) {
                    val c = Biquad.highPass(hpHz, sr, 0.707f)
                    dlyHpL.copyCoefficientsFrom(c); dlyHpR.copyCoefficientsFrom(c); lastDlyHp = hpHz
                }
                val lpAlpha = (1f - exp((-2.0 * PI * lpHz / sr).toFloat())).coerceIn(0.05f, 0.99f)
                val ms = if (masterFx.delayTempoSync) {
                    (60000f / bpm.coerceIn(50f, 220f)) * 0.5f // synced 1/8 note echo
                } else masterFx.delayTimeMs.coerceIn(40f, 1200f)
                val dSmpL = ((ms * 0.001f) * sr).toInt().coerceIn(64, dlyBufSize - 2)
                val dSmpR = (((if (masterFx.delayPingPong) ms else ms + 14f) * 0.001f) * sr).toInt().coerceIn(64, dlyBufSize - 2)
                val fb = masterFx.delayFeedback.coerceIn(0f, 0.82f)
                val pp = masterFx.delayPingPong

                for (i in 0 until n) {
                    val rIdxL = (dlyWrite - dSmpL + dlyBufSize) % dlyBufSize
                    val rIdxR = (dlyWrite - dSmpR + dlyBufSize) % dlyBufSize
                    val rawL = dlyHpL.process(dlyBufL[rIdxL])
                    val rawR = dlyHpR.process(dlyBufR[rIdxR])
                    dlyLpStateL += lpAlpha * (rawL - dlyLpStateL)
                    dlyLpStateR += lpAlpha * (rawR - dlyLpStateR)
                    val tapL = dlyLpStateL
                    val tapR = dlyLpStateR
                    val inL = dlySendL[i]
                    val inR = dlySendR[i]
                    if (pp) {
                        val monoIn = (inL + inR) * 0.5f
                        dlyBufL[dlyWrite] = (monoIn + tapR * fb).coerceIn(-3f, 3f)
                        dlyBufR[dlyWrite] = (tapL * fb).coerceIn(-3f, 3f)
                    } else {
                        dlyBufL[dlyWrite] = (inL + tapL * fb).coerceIn(-3f, 3f)
                        dlyBufR[dlyWrite] = (inR + tapR * fb).coerceIn(-3f, 3f)
                    }
                    dlyWrite = (dlyWrite + 1) % dlyBufSize
                    mixL[i] += tapL * dlyRetGain
                    mixR[i] += tapR * dlyRetGain
                }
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

            // === Dedicated Full Mastering Bus Processing Chain (with instant A/B Bypass!) ===
            var masterLimGrDb = 0f
            masterPluginsScratch.clear()
            val masterPlugins = masterPluginsScratch
            if (!masterFx.masterBypass) {
                if (masterFx.eqEnabled) {
                    masterPlugins.add(
                        DawFxPlugin(
                            id = -2001,
                            type = DawPluginType.EQ_4,
                            hpfHz = masterFx.hpfHz.coerceIn(20f, 180f),
                            lowDb = masterFx.lowDb,
                            midDb = masterFx.midDb,
                            highDb = (masterFx.highDb + masterFx.airDb * 0.6f).coerceIn(-12f, 12f)
                        )
                    )
                }
                if (masterFx.sootheEnabled) {
                    masterPlugins.add(
                        DawFxPlugin(
                            id = -2003,
                            type = DawPluginType.KS_SOOTHE_EQ,
                            ksParamA = masterFx.sootheDepth.coerceIn(0f, 1f),
                            ksParamB = 0.55f,
                            ksParamC = 0.52f
                        )
                    )
                }
                if (masterFx.compEnabled) {
                    masterPlugins.add(
                        DawFxPlugin(
                            id = -2002,
                            type = DawPluginType.COMPRESSOR,
                            la2aPeakReduction = (((-masterFx.compThresholdDb).coerceIn(0f, 36f)) / 36f * 100f),
                            la2aGain = (42f + (masterFx.compMakeupDb.coerceIn(-6f, 12f) + 6f) * 2.5f).coerceIn(0f, 100f),
                            la2aLimitMode = masterFx.compRatio >= 6f
                        )
                    )
                }
                if (masterFx.tapeEnabled) {
                    masterPlugins.add(
                        DawFxPlugin(
                            id = -2004,
                            type = DawPluginType.KS_TAPE_SAT,
                            ksParamA = masterFx.tapeDrive.coerceIn(0f, 1f),
                            ksParamB = 0.5f,
                            ksParamD = 0.5f,
                            ksMode = 1
                        )
                    )
                }
                if (masterPlugins.isNotEmpty()) {
                    masterFxChain.processBlock(mixL, mixR, n, masterPlugins, DawTrackFx(), bpm)
                }

                // Master M/S Stereo Width Imager
                val width = masterFx.stereoWidth.coerceIn(0f, 2f)
                if (abs(width - 1f) > 0.01f) {
                    for (i in 0 until n) {
                        val mid = (mixL[i] + mixR[i]) * 0.5f
                        val side = (mixL[i] - mixR[i]) * 0.5f * width
                        mixL[i] = mid + side
                        mixR[i] = mid - side
                    }
                }
            }

            // Master Bus Gain + Soft-Knee Analog Headroom & Smooth True-Peak Limiter
            val driveDb = if (masterFx.masterBypass) 0f else masterFx.limiterDriveDb.coerceIn(0f, 14f)
            val mGain = DspEngine.dbToLinear((masterGainDb + driveDb).coerceIn(-24f, 18f))
            val ceil = DspEngine.dbToLinear(masterFx.limiterCeilingDb.coerceIn(-6f, -0.3f))
            val limRel = exp(-1f / (0.085f * sr))
            var mPeakL = 0f
            var mPeakR = 0f
            var minLimG = 1f
            var sumSq = 0.0

            for (i in 0 until n) {
                var l = mixL[i] * mGain
                var r = mixR[i] * mGain
                if (!l.isFinite()) l = 0f
                if (!r.isFinite()) r = 0f
                // Gentle analog soft-knee before brickwall limiter keeps hot mixes warm instead of crackling
                if (abs(l) > 0.85f) l = kotlin.math.tanh(l * 0.9f) / 0.9f
                if (abs(r) > 0.85f) r = kotlin.math.tanh(r * 0.9f) / 0.9f
                val peak = max(abs(l), abs(r))
                val des = if (peak > ceil) ceil / peak else 1f
                limiterGain = if (des < limiterGain) des else limRel * limiterGain + (1f - limRel)
                if (limiterGain < minLimG) minLimG = limiterGain
                l = (l * limiterGain).coerceIn(-1f, 1f)
                r = (r * limiterGain).coerceIn(-1f, 1f)
                out[i * 2] = l
                out[i * 2 + 1] = r
                val al = abs(l); val ar = abs(r)
                if (al > mPeakL) mPeakL = al
                if (ar > mPeakR) mPeakR = ar
                sumSq += (l * l + r * r) * 0.5
            }
            masterLimGrDb = (20f * log10(max(minLimG, 1e-3f))).coerceAtMost(0f)

            return MixBlockMeters(
                trackPeaks = trackPeaks,
                trackPeakL = trackPeakL,
                trackPeakR = trackPeakR,
                trackGrDb = trackGrDb,
                pluginGrDb = pluginGrDb,
                pluginOutDb = pluginOutDb,
                masterPeakL = mPeakL,
                masterPeakR = mPeakR,
                masterRms = sqrt(sumSq / n.coerceAtLeast(1)).toFloat(),
                masterGrDb = masterLimGrDb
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
