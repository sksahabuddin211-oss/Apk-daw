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
 * Real-time 2-Track Voice + Music Console Mixer Engine.
 * Supports simultaneous live playback & offline mixdown with:
 * - Independent Gain, Pan, Mute, Solo for Voice & Music
 * - Timing Offset Sync (±1000 ms)
 * - Auto Sidechain Ducking (voice smoothly ducks music)
 * - Vocal Pocket EQ (mid-band scoop on music for vocal clarity)
 * - Shared Glue Reverb Bus & Master Brickwall Limiter
 * - Real-time per-channel VU & Master -14 LUFS loudness metering
 */
class MixAudioEngine {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var mixJob: Job? = null
    private var track: AudioTrack? = null

    private val voiceRef = AtomicReference<WavData?>(null)
    private val musicRef = AtomicReference<WavData?>(null)
    private val paramsRef = AtomicReference(MixParams())
    private val playFrame = AtomicInteger(0)
    private val isPlayingFlag = AtomicBoolean(false)
    private val loopFlag = AtomicBoolean(true)

    private val _isPlaying = MutableStateFlow(false)
    val isPlaying: StateFlow<Boolean> = _isPlaying.asStateFlow()

    private val _loopEnabled = MutableStateFlow(true)
    val loopEnabled: StateFlow<Boolean> = _loopEnabled.asStateFlow()

    private val _positionMs = MutableStateFlow(0L)
    val positionMs: StateFlow<Long> = _positionMs.asStateFlow()

    private val _durationMs = MutableStateFlow(0L)
    val durationMs: StateFlow<Long> = _durationMs.asStateFlow()

    private val _telemetry = MutableStateFlow(MixTelemetry())
    val telemetry: StateFlow<MixTelemetry> = _telemetry.asStateFlow()

    private var activeSampleRate = 48000

    fun loadTracks(voice: WavData?, music: WavData?) {
        val sr = voice?.sampleRate ?: music?.sampleRate ?: 48000
        activeSampleRate = sr
        val vStereo = voice?.let { AudioFileDecoder.resampleToStereo(it, sr) }
        val mStereo = music?.let { AudioFileDecoder.resampleToStereo(it, sr) }
        voiceRef.set(vStereo)
        musicRef.set(mStereo)
        val totalFrames = max(vStereo?.frameCount ?: 0, mStereo?.frameCount ?: 0)
        _durationMs.value = if (sr > 0) (totalFrames * 1000L) / sr else 0L
        if (playFrame.get() >= totalFrames) {
            playFrame.set(0)
            _positionMs.value = 0L
        }
    }

    fun updateParams(params: MixParams) {
        paramsRef.set(params)
    }

    fun setLoopEnabled(loop: Boolean) {
        loopFlag.set(loop)
        _loopEnabled.value = loop
    }

    fun seekToMs(ms: Long) {
        val totalFrames = max(voiceRef.get()?.frameCount ?: 0, musicRef.get()?.frameCount ?: 0)
        val dur = _durationMs.value.coerceAtLeast(1L)
        val f = ((ms.coerceIn(0L, dur)) * activeSampleRate / 1000L).toInt().coerceIn(0, totalFrames.coerceAtLeast(0))
        playFrame.set(f)
        _positionMs.value = ms.coerceIn(0L, dur)
    }

    fun togglePlay() {
        if (isPlayingFlag.get()) pause() else play()
    }

    fun play() {
        val v = voiceRef.get()
        val m = musicRef.get()
        val totalFrames = max(v?.frameCount ?: 0, m?.frameCount ?: 0)
        if (totalFrames <= 0) return

        stopInternal(resetPos = false)
        isPlayingFlag.set(true)
        _isPlaying.value = true

        mixJob = scope.launch {
            val sr = activeSampleRate
            val minBuf = AudioTrack.getMinBufferSize(sr, AudioFormat.CHANNEL_OUT_STEREO, AudioFormat.ENCODING_PCM_16BIT)
            val audioTrack = AudioTrack.Builder()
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
                .setBufferSizeInBytes(max(minBuf * 2, 8192))
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()

            track = audioTrack
            val state = MixProcessorState(sr.toFloat())
            val lufs = LufsTracker()

            try {
                audioTrack.play()
                val chunk = 512
                val outFloat = FloatArray(chunk * 2)
                val outPcm = ShortArray(chunk * 2)

                while (isActive && isPlayingFlag.get()) {
                    val voice = voiceRef.get()
                    val music = musicRef.get()
                    val maxFrames = max(voice?.frameCount ?: 0, music?.frameCount ?: 0)
                    if (maxFrames <= 0) break

                    val frame = playFrame.get()
                    if (frame >= maxFrames) {
                        if (loopFlag.get()) {
                            playFrame.set(0)
                            _positionMs.value = 0L
                            continue
                        } else {
                            playFrame.set(0)
                            _positionMs.value = 0L
                            break
                        }
                    }

                    val count = min(chunk, maxFrames - frame)
                    val p = paramsRef.get()
                    val blockMeters = state.processBlock(voice, music, frame, count, p, outFloat)

                    for (i in 0 until count * 2) {
                        outPcm[i] = (outFloat[i].coerceIn(-1f, 1f) * 32767f).toInt().coerceIn(-32768, 32767).toShort()
                    }
                    audioTrack.write(outPcm, 0, count * 2)

                    val next = frame + count
                    playFrame.set(next)
                    _positionMs.value = (next * 1000L) / sr
                    val dtSec = count.toFloat() / sr
                    val masterLufs = lufs.update(blockMeters.masterRms, dtSec)
                    _telemetry.value = MixTelemetry(
                        voiceVuDb = toDb(blockMeters.voicePeak),
                        musicVuDb = toDb(blockMeters.musicPeak),
                        masterVuDb = toDb(blockMeters.masterPeak),
                        masterLufs = masterLufs,
                        duckingDb = blockMeters.duckingDb,
                        isClipping = blockMeters.masterPeak >= 0.99f
                    )
                }
            } finally {
                runCatching {
                    audioTrack.pause()
                    audioTrack.flush()
                    audioTrack.stop()
                }
                audioTrack.release()
                if (track === audioTrack) track = null
                isPlayingFlag.set(false)
                _isPlaying.value = false
                _telemetry.value = MixTelemetry()
            }
        }
    }

    fun pause() = stopInternal(resetPos = false)

    fun stop() = stopInternal(resetPos = true)

    private fun stopInternal(resetPos: Boolean) {
        isPlayingFlag.set(false)
        mixJob?.cancel()
        mixJob = null
        runCatching {
            track?.pause()
            track?.flush()
            track?.stop()
        }
        track?.release()
        track = null
        _isPlaying.value = false
        _telemetry.value = MixTelemetry()
        if (resetPos) {
            playFrame.set(0)
            _positionMs.value = 0L
        }
    }

    fun release() = stopInternal(resetPos = true)

    private fun toDb(lin: Float): Float = (20f * log10(max(lin, 1e-4f))).coerceIn(-60f, 3f)

    companion object {
        /**
         * Offline deterministic stereo mixdown using the exact same console DSP as real-time preview.
         */
        fun renderMixdown(
            voice: WavData?,
            music: WavData?,
            params: MixParams,
            targetSampleRate: Int = 48000
        ): WavData {
            val vStereo = voice?.let { AudioFileDecoder.resampleToStereo(it, targetSampleRate) }
            val mStereo = music?.let { AudioFileDecoder.resampleToStereo(it, targetSampleRate) }
            val offsetFrames = ((params.voiceOffsetMs * 0.001f) * targetSampleRate).toInt().coerceAtLeast(0)
            val totalFrames = max(
                (vStereo?.frameCount ?: 0) + offsetFrames,
                mStereo?.frameCount ?: 0
            ).coerceAtLeast(1)

            val out = FloatArray(totalFrames * 2)
            val blockOut = FloatArray(1024 * 2)
            val state = MixProcessorState(targetSampleRate.toFloat())
            var frame = 0
            while (frame < totalFrames) {
                val count = min(1024, totalFrames - frame)
                state.processBlock(vStereo, mStereo, frame, count, params, blockOut)
                System.arraycopy(blockOut, 0, out, frame * 2, count * 2)
                frame += count
            }
            return WavData(out, targetSampleRate, channels = 2, sourceBitDepth = 24)
        }
    }

    private data class BlockMeters(
        val voicePeak: Float,
        val musicPeak: Float,
        val masterPeak: Float,
        val masterRms: Float,
        val duckingDb: Float
    )

    private class MixProcessorState(private val sr: Float) {
        private var duckEnv = 0f
        private var duckGain = 1f
        private var limiterGain = 1f
        private var pocketL = Biquad.peaking(2200f, -3f, 1.0f, sr)
        private var pocketR = Biquad.peaking(2200f, -3f, 1.0f, sr)
        private var lastPocketFreq = 2200f
        private var lastPocketCut = -3f

        // Subtle glue reverb delay combs per channel
        private val combLenL = intArrayOf(1116, 1356).map { (it * sr / 44100f).toInt().coerceAtLeast(32) }
        private val combLenR = intArrayOf(1188, 1422).map { (it * sr / 44100f).toInt().coerceAtLeast(32) }
        private val combL = combLenL.map { FloatArray(it) }
        private val combR = combLenR.map { FloatArray(it) }
        private val combIdxL = IntArray(2)
        private val combIdxR = IntArray(2)

        fun processBlock(
            voice: WavData?,
            music: WavData?,
            startFrame: Int,
            count: Int,
            p: MixParams,
            out: FloatArray
        ): BlockMeters {
            if (abs(p.pocketFreqHz - lastPocketFreq) > 5f || abs(p.pocketCutDb - lastPocketCut) > 0.05f) {
                val c = Biquad.peaking(p.pocketFreqHz, p.pocketCutDb, 1.0f, sr)
                pocketL.copyCoefficientsFrom(c)
                pocketR.copyCoefficientsFrom(c)
                lastPocketFreq = p.pocketFreqHz
                lastPocketCut = p.pocketCutDb
            }

            val anySolo = p.voiceSolo || p.musicSolo
            val voiceAudible = !p.voiceMuted && (!anySolo || p.voiceSolo)
            val musicAudible = !p.musicMuted && (!anySolo || p.musicSolo)

            val vGain = if (voiceAudible) DspEngine.dbToLinear(p.voiceGainDb) else 0f
            val mGain = if (musicAudible) DspEngine.dbToLinear(p.musicGainDb) else 0f

            // Constant-power stereo pan multipliers
            val vPanL = ((1f - p.voicePan).coerceIn(0f, 2f) * 0.5f).let { kotlin.math.sqrt(it * 2f).coerceAtMost(1f) }
            val vPanR = ((1f + p.voicePan).coerceIn(0f, 2f) * 0.5f).let { kotlin.math.sqrt(it * 2f).coerceAtMost(1f) }
            val mPanL = ((1f - p.musicPan).coerceIn(0f, 2f) * 0.5f).let { kotlin.math.sqrt(it * 2f).coerceAtMost(1f) }
            val mPanR = ((1f + p.musicPan).coerceIn(0f, 2f) * 0.5f).let { kotlin.math.sqrt(it * 2f).coerceAtMost(1f) }

            val offsetFrames = ((p.voiceOffsetMs * 0.001f) * sr).toInt()
            val duckAttack = exp(-1f / (0.012f * sr))
            val duckRelease = exp(-1f / (max(40f, p.duckReleaseMs) * 0.001f * sr))
            val duckDepth = p.duckAmount.coerceIn(0f, 0.85f)
            val limCeiling = DspEngine.dbToLinear(p.masterLimiterCeilingDb.coerceIn(-6f, -0.05f))
            val limRelease = exp(-1f / (0.045f * sr))
            val glueMix = p.glueReverbMix.coerceIn(0f, 0.4f)

            var vPeak = 0f
            var mPeak = 0f
            var mastPeak = 0f
            var mastSumSq = 0.0
            var minDuckGain = 1f

            for (i in 0 until count) {
                val frame = startFrame + i
                val vFrame = frame - offsetFrames

                var vl = 0f
                var vr = 0f
                if (voice != null && vFrame in 0 until voice.frameCount) {
                    vl = voice.samples[vFrame * 2] * vGain * vPanL
                    vr = voice.samples[vFrame * 2 + 1] * vGain * vPanR
                }
                val vFramePeak = max(abs(vl), abs(vr))
                if (vFramePeak > vPeak) vPeak = vFramePeak

                // Auto Sidechain Ducking envelope driven by Voice
                if (p.duckingEnabled && duckDepth > 0.01f) {
                    duckEnv = if (vFramePeak > duckEnv) {
                        duckAttack * duckEnv + (1f - duckAttack) * vFramePeak
                    } else {
                        duckRelease * duckEnv + (1f - duckRelease) * vFramePeak
                    }
                    val targetGain = if (duckEnv > 0.03f) {
                        (1f - duckDepth * ((duckEnv - 0.03f) / 0.22f).coerceIn(0f, 1f))
                    } else {
                        1f
                    }
                    val coeff = if (targetGain < duckGain) duckAttack else duckRelease
                    duckGain = coeff * duckGain + (1f - coeff) * targetGain
                    if (duckGain < minDuckGain) minDuckGain = duckGain
                } else {
                    duckGain = 1f
                }

                var ml = 0f
                var mr = 0f
                if (music != null && frame in 0 until music.frameCount) {
                    ml = music.samples[frame * 2]
                    mr = music.samples[frame * 2 + 1]
                    if (p.pocketEqEnabled && abs(p.pocketCutDb) > 0.1f) {
                        ml = pocketL.process(ml)
                        mr = pocketR.process(mr)
                    }
                    ml *= mGain * mPanL * duckGain
                    mr *= mGain * mPanR * duckGain
                }
                val mFramePeak = max(abs(ml), abs(mr))
                if (mFramePeak > mPeak) mPeak = mFramePeak

                var mixL = vl + ml
                var mixR = vr + mr

                // Subtle shared glue reverb bus so voice & music sit in the same room
                if (glueMix > 0.005f) {
                    var revL = 0f
                    var revR = 0f
                    for (c in 0 until 2) {
                        val bL = combL[c]; val iL = combIdxL[c]
                        val oL = bL[iL]
                        bL[iL] = (mixL * 0.25f + oL * 0.68f).coerceIn(-3f, 3f)
                        combIdxL[c] = (iL + 1) % bL.size
                        revL += oL

                        val bR = combR[c]; val iR = combIdxR[c]
                        val oR = bR[iR]
                        bR[iR] = (mixR * 0.25f + oR * 0.68f).coerceIn(-3f, 3f)
                        combIdxR[c] = (iR + 1) % bR.size
                        revR += oR
                    }
                    mixL += revL * glueMix
                    mixR += revR * glueMix
                }

                // Master brickwall limiter
                val peak = max(abs(mixL), abs(mixR))
                val desGain = if (peak > limCeiling) limCeiling / peak else 1f
                limiterGain = if (desGain < limiterGain) desGain else limRelease * limiterGain + (1f - limRelease) * 1f
                mixL = (mixL * limiterGain).coerceIn(-limCeiling, limCeiling)
                mixR = (mixR * limiterGain).coerceIn(-limCeiling, limCeiling)

                out[i * 2] = mixL
                out[i * 2 + 1] = mixR

                val outPeak = max(abs(mixL), abs(mixR))
                if (outPeak > mastPeak) mastPeak = outPeak
                mastSumSq += (mixL * mixL + mixR * mixR) * 0.5
            }

            val duckDb = if (minDuckGain < 0.999f) 20f * log10(minDuckGain.coerceAtLeast(0.05f)) else 0f
            return BlockMeters(
                voicePeak = vPeak,
                musicPeak = mPeak,
                masterPeak = mastPeak,
                masterRms = sqrt(mastSumSq / count.coerceAtLeast(1)).toFloat(),
                duckingDb = duckDb
            )
        }
    }
}
