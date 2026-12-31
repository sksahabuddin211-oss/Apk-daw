package com.example.audio

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tanh

/**
 * Offline studio-grade DSP vocal processing chain.
 * Every stage operates genuinely on normalized floating-point audio samples.
 */
object DspEngine {

    fun process(input: WavData, params: DspChainParams, onProgress: ((Float) -> Unit)? = null): WavData {
        val sr = input.sampleRate.toFloat()
        val chCount = input.channels
        val channelBuffers = splitChannels(input)
        val totalStages = 12f
        var doneStages = 0f

        fun tick() {
            doneStages += 1f
            onProgress?.invoke((doneStages / totalStages).coerceIn(0f, 1f))
        }

        // 1. High-Pass Filter (2nd-order Butterworth)
        if (params.hpfEnabled && params.hpfCutoffHz > 20f) {
            val biquad = Biquad.highPass(params.hpfCutoffHz, sr, 0.707f)
            channelBuffers.forEach { applyBiquad(it, biquad) }
        }
        tick()

        // 2. Spectral Noise Reduction (STFT Overlap-Add Spectral Subtraction)
        if (params.noiseReductionEnabled && params.noiseReductionAmount > 0.01f) {
            channelBuffers.forEachIndexed { idx, buf ->
                channelBuffers[idx] = applySpectralNoiseReduction(buf, params.noiseReductionAmount)
            }
        }
        tick()

        // 3. 4-Band Parametric EQ (RBJ Biquads)
        if (params.eqEnabled) {
            val bands = params.eqBands().filter { abs(it.gainDb) > 0.05f }
            for (band in bands) {
                val filter = when (band.type) {
                    EqBandType.LOW_SHELF -> Biquad.lowShelf(band.frequencyHz, band.gainDb, sr)
                    EqBandType.PEAKING -> Biquad.peaking(band.frequencyHz, band.gainDb, band.q, sr)
                    EqBandType.HIGH_SHELF -> Biquad.highShelf(band.frequencyHz, band.gainDb, sr)
                }
                channelBuffers.forEach { applyBiquad(it, filter) }
            }
        }
        tick()

        // 4. De-Esser (Split-band dynamic sibilance attenuation)
        if (params.deEsserEnabled && params.deEsserAmount > 0.01f) {
            channelBuffers.forEach {
                applyDeEsser(
                    samples = it,
                    sampleRate = sr,
                    centerFreq = params.deEsserFreqHz,
                    thresholdDb = params.deEsserThresholdDb,
                    amount = params.deEsserAmount
                )
            }
        }
        tick()

        // 5. Feed-Forward Compressor (linked stereo gain reduction)
        if (params.compressorEnabled) {
            applyCompressorLinked(
                channels = channelBuffers,
                sampleRate = sr,
                thresholdDb = params.compThresholdDb,
                ratio = params.compRatio,
                attackMs = params.compAttackMs,
                releaseMs = params.compReleaseMs,
                makeupDb = params.compMakeupDb
            )
        }
        tick()

        // 6. Analog Tube/Tape Saturation
        if (params.saturationEnabled && params.saturationMix > 0.01f) {
            val drive = 1f + params.saturationDrive.coerceIn(0f, 1f) * 5.0f
            val mix = params.saturationMix.coerceIn(0f, 1f)
            val norm = tanh(drive)
            channelBuffers.forEach { buf ->
                for (i in buf.indices) {
                    val x = buf[i]
                    // Slight even-harmonic asymmetry like vacuum tube stage
                    val wet = ((tanh(x * drive + 0.06f * x * x) - tanh(0.06f * x * x)) / norm)
                    buf[i] = x * (1f - mix) + wet * mix
                }
            }
        }
        tick()

        // 7. High-Frequency Harmonic Exciter
        if (params.exciterEnabled && params.exciterAmount > 0.01f) {
            val hp = Biquad.highPass(params.exciterFreqHz, sr, 0.707f)
            val amount = params.exciterAmount.coerceIn(0f, 1f) * 0.65f
            channelBuffers.forEach { buf ->
                val band = buf.copyOf()
                applyBiquad(band, hp)
                for (i in buf.indices) {
                    val harmonic = tanh(band[i] * 3.5f)
                    buf[i] = buf[i] + harmonic * amount
                }
            }
        }
        tick()

        // 7B. Real-time-compatible Auto-Tune / Pitch Correction
        if (params.autoTuneEnabled && params.autoTuneMix > 0.01f) {
            channelBuffers.forEach { buf ->
                val tuner = LiveAutoTune(sr)
                for (i in buf.indices) {
                    buf[i] = tuner.processSample(
                        input = buf[i],
                        key = params.autoTuneKey,
                        scale = params.autoTuneScale,
                        retuneSpeedMs = params.autoTuneSpeedMs,
                        mix = params.autoTuneMix
                    )
                }
            }
        }
        tick()

        // 7C. Vocal Doubler / Stereo Chorus
        if (params.doublerEnabled && params.doublerMix > 0.01f) {
            applyDoublerChorus(
                channels = channelBuffers,
                sampleRate = sr,
                rateHz = params.doublerRateHz,
                depthMs = params.doublerDepthMs,
                width = params.doublerWidth,
                mix = params.doublerMix
            )
        }
        tick()

        // 8. Algorithmic Reverb (Schroeder/Freeverb comb + all-pass network)
        if (params.reverbEnabled && params.reverbMix > 0.01f) {
            channelBuffers.forEachIndexed { idx, buf ->
                val offsetSamples = if (idx == 1) 23 else 0
                applyReverb(
                    samples = buf,
                    sampleRate = sr,
                    roomSize = params.reverbRoomSize,
                    damping = params.reverbDamping,
                    mix = params.reverbMix,
                    stereoSpread = offsetSamples
                )
            }
        }
        tick()

        // 9. Feedback Delay with gentle high-frequency damping
        if (params.delayEnabled && params.delayMix > 0.01f) {
            channelBuffers.forEachIndexed { idx, buf ->
                val timeOffset = if (idx == 1) 18f else 0f // subtle stereo ping feel
                applyDelay(
                    samples = buf,
                    sampleRate = sr,
                    delayTimeMs = params.delayTimeMs + timeOffset,
                    feedback = params.delayFeedback,
                    mix = params.delayMix
                )
            }
        }
        tick()

        // 10. Normalization & Peak Limiter
        val interleaved = mergeChannels(channelBuffers, chCount)
        if (params.normalizeEnabled) {
            applyNormalization(interleaved, params.normalizeTargetDb)
        }
        if (params.limiterEnabled) {
            applyLimiter(interleaved, chCount, sr, params.limiterCeilingDb)
        } else {
            // Hard safety clamp
            for (i in interleaved.indices) {
                interleaved[i] = interleaved[i].coerceIn(-1f, 1f)
            }
        }
        tick()

        return WavData(
            samples = interleaved,
            sampleRate = input.sampleRate,
            channels = chCount,
            sourceBitDepth = input.sourceBitDepth
        )
    }

    /**
     * Evaluate combined EQ + HPF magnitude response (in dB) at arbitrary frequencies for live UI curves.
     */
    fun computeEqCurveDb(params: DspChainParams, sampleRate: Float, frequencies: FloatArray): FloatArray {
        val out = FloatArray(frequencies.size)
        val filters = mutableListOf<Biquad>()
        if (params.hpfEnabled && params.hpfCutoffHz > 20f) {
            filters.add(Biquad.highPass(params.hpfCutoffHz, sampleRate, 0.707f))
        }
        if (params.eqEnabled) {
            for (band in params.eqBands()) {
                if (abs(band.gainDb) > 0.02f) {
                    filters.add(
                        when (band.type) {
                            EqBandType.LOW_SHELF -> Biquad.lowShelf(band.frequencyHz, band.gainDb, sampleRate)
                            EqBandType.PEAKING -> Biquad.peaking(band.frequencyHz, band.gainDb, band.q, sampleRate)
                            EqBandType.HIGH_SHELF -> Biquad.highShelf(band.frequencyHz, band.gainDb, sampleRate)
                        }
                    )
                }
            }
        }
        for (i in frequencies.indices) {
            var magDb = 0.0
            for (f in filters) {
                magDb += f.magnitudeDb(frequencies[i], sampleRate)
            }
            out[i] = magDb.toFloat().coerceIn(-18f, 18f)
        }
        return out
    }

    private fun splitChannels(wav: WavData): Array<FloatArray> {
        val frames = wav.frameCount
        return Array(wav.channels) { ch ->
            FloatArray(frames) { frame -> wav.samples[frame * wav.channels + ch] }
        }
    }

    private fun mergeChannels(buffers: Array<FloatArray>, channels: Int): FloatArray {
        val frames = buffers[0].size
        val out = FloatArray(frames * channels)
        for (frame in 0 until frames) {
            for (ch in 0 until channels) {
                out[frame * channels + ch] = buffers[ch][frame]
            }
        }
        return out
    }

    private fun applyBiquad(samples: FloatArray, template: Biquad) {
        val f = template.copyState()
        for (i in samples.indices) {
            samples[i] = f.process(samples[i])
        }
    }

    /**
     * Real STFT Spectral Subtraction using Cooley-Tukey Radix-2 FFT with Hann overlap-add.
     */
    private fun applySpectralNoiseReduction(samples: FloatArray, amount: Float): FloatArray {
        val fftSize = 1024
        val hop = fftSize / 2
        if (samples.size < fftSize) return samples

        val window = FloatArray(fftSize) { i ->
            (0.5 * (1.0 - cos(2.0 * PI * i / fftSize))).toFloat()
        }

        // First pass: collect frame magnitudes and estimate noise spectrum from quietest 15% frames
        val frameEnergies = mutableListOf<Pair<Int, Float>>()
        var pos = 0
        while (pos + fftSize <= samples.size) {
            var energy = 0f
            for (i in 0 until fftSize) {
                val s = samples[pos + i] * window[i]
                energy += s * s
            }
            frameEnergies.add(pos to energy)
            pos += hop
        }
        if (frameEnergies.isEmpty()) return samples

        val sorted = frameEnergies.sortedBy { it.second }
        val noiseFrameCount = max(1, (sorted.size * 0.15f).toInt())
        val noiseMag = FloatArray(fftSize / 2 + 1)
        val re = DoubleArray(fftSize)
        val im = DoubleArray(fftSize)

        for (k in 0 until noiseFrameCount) {
            val start = sorted[k].first
            for (i in 0 until fftSize) {
                re[i] = (samples[start + i] * window[i]).toDouble()
                im[i] = 0.0
            }
            fft(re, im, false)
            for (bin in 0..fftSize / 2) {
                noiseMag[bin] += sqrt(re[bin] * re[bin] + im[bin] * im[bin]).toFloat()
            }
        }
        for (bin in noiseMag.indices) {
            noiseMag[bin] /= noiseFrameCount
        }

        // Second pass: subtract noise spectrum with spectral flooring to prevent musical noise
        val output = FloatArray(samples.size)
        val normAccum = FloatArray(samples.size)
        val overSub = 1.0f + amount.coerceIn(0f, 1f) * 2.2f
        val spectralFloor = 0.12f * (1f - amount.coerceIn(0f, 0.85f) * 0.7f)

        pos = 0
        while (pos + fftSize <= samples.size) {
            for (i in 0 until fftSize) {
                re[i] = (samples[pos + i] * window[i]).toDouble()
                im[i] = 0.0
            }
            fft(re, im, false)

            for (bin in 0..fftSize / 2) {
                val mag = sqrt(re[bin] * re[bin] + im[bin] * im[bin]).toFloat()
                val cleaned = max(mag - overSub * noiseMag[bin], mag * spectralFloor)
                val gain = if (mag > 1e-7f) cleaned / mag else 0f
                re[bin] *= gain
                im[bin] *= gain
                if (bin in 1 until fftSize / 2) {
                    val mirror = fftSize - bin
                    re[mirror] *= gain
                    im[mirror] *= gain
                }
            }

            fft(re, im, true)
            for (i in 0 until fftSize) {
                val w = window[i]
                output[pos + i] += re[i].toFloat() * w
                normAccum[pos + i] += w * w
            }
            pos += hop
        }

        for (i in samples.indices) {
            output[i] = if (normAccum[i] > 1e-4f) output[i] / normAccum[i] else samples[i]
        }
        return output
    }

    private fun fft(re: DoubleArray, im: DoubleArray, inverse: Boolean) {
        val n = re.size
        var j = 0
        for (i in 1 until n) {
            var bit = n shr 1
            while ((j and bit) != 0) {
                j = j xor bit
                bit = bit shr 1
            }
            j = j xor bit
            if (i < j) {
                val tr = re[i]; re[i] = re[j]; re[j] = tr
                val ti = im[i]; im[i] = im[j]; im[j] = ti
            }
        }
        var len = 2
        while (len <= n) {
            val ang = (if (inverse) 2.0 else -2.0) * PI / len
            val wlenRe = cos(ang)
            val wlenIm = sin(ang)
            var i = 0
            while (i < n) {
                var wRe = 1.0
                var wIm = 0.0
                for (k in 0 until len / 2) {
                    val uRe = re[i + k]
                    val uIm = im[i + k]
                    val vRe = re[i + k + len / 2] * wRe - im[i + k + len / 2] * wIm
                    val vIm = re[i + k + len / 2] * wIm + im[i + k + len / 2] * wRe
                    re[i + k] = uRe + vRe
                    im[i + k] = uIm + vIm
                    re[i + k + len / 2] = uRe - vRe
                    im[i + k + len / 2] = uIm - vIm
                    val nextRe = wRe * wlenRe - wIm * wlenIm
                    wIm = wRe * wlenIm + wIm * wlenRe
                    wRe = nextRe
                }
                i += len
            }
            len = len shl 1
        }
        if (inverse) {
            val invN = 1.0 / n
            for (i in 0 until n) {
                re[i] *= invN
                im[i] *= invN
            }
        }
    }

    private fun applyDeEsser(
        samples: FloatArray,
        sampleRate: Float,
        centerFreq: Float,
        thresholdDb: Float,
        amount: Float
    ) {
        val bp = Biquad.bandPass(centerFreq, 1.8f, sampleRate)
        val threshold = dbToLinear(thresholdDb)
        val attackCoeff = exp(-1f / (0.0015f * sampleRate))
        val releaseCoeff = exp(-1f / (0.035f * sampleRate))
        var env = 0f

        for (i in samples.indices) {
            val sib = bp.process(samples[i])
            val level = abs(sib)
            env = if (level > env) {
                attackCoeff * env + (1f - attackCoeff) * level
            } else {
                releaseCoeff * env + (1f - releaseCoeff) * level
            }
            if (env > threshold) {
                val excessDb = 20f * log10(env / threshold)
                val reductionDb = excessDb * amount.coerceIn(0f, 0.95f) * 0.9f
                val gain = dbToLinear(-reductionDb.coerceAtMost(14f))
                // Subtract only attenuated excess from sibilant band
                samples[i] = samples[i] - sib * (1f - gain)
            }
        }
    }

    private fun applyCompressorLinked(
        channels: Array<FloatArray>,
        sampleRate: Float,
        thresholdDb: Float,
        ratio: Float,
        attackMs: Float,
        releaseMs: Float,
        makeupDb: Float
    ) {
        val frames = channels[0].size
        val attackCoeff = exp(-1f / (max(0.5f, attackMs) * 0.001f * sampleRate))
        val releaseCoeff = exp(-1f / (max(10f, releaseMs) * 0.001f * sampleRate))
        val makeup = dbToLinear(makeupDb)
        val kneeDb = 4f
        var envDb = -60f

        for (i in 0 until frames) {
            var peak = 0f
            for (ch in channels) {
                val a = abs(ch[i])
                if (a > peak) peak = a
            }
            val inDb = 20f * log10(max(peak, 1e-5f))
            envDb = if (inDb > envDb) {
                attackCoeff * envDb + (1f - attackCoeff) * inDb
            } else {
                releaseCoeff * envDb + (1f - releaseCoeff) * inDb
            }

            val over = envDb - thresholdDb
            val grDb = when {
                2f * over < -kneeDb -> 0f
                2f * abs(over) <= kneeDb -> {
                    val x = over + kneeDb / 2f
                    (1f / ratio - 1f) * (x * x) / (2f * kneeDb)
                }
                else -> (1f / ratio - 1f) * over
            }
            val gain = dbToLinear(grDb) * makeup
            for (ch in channels) {
                ch[i] *= gain
            }
        }
    }

    private fun applyReverb(
        samples: FloatArray,
        sampleRate: Float,
        roomSize: Float,
        damping: Float,
        mix: Float,
        stereoSpread: Int
    ) {
        val scale = sampleRate / 44100f
        val combLengths = intArrayOf(1116, 1188, 1277, 1356).map {
            ((it + stereoSpread) * scale).toInt().coerceAtLeast(32)
        }
        val allPassLengths = intArrayOf(556, 441).map {
            ((it + stereoSpread) * scale).toInt().coerceAtLeast(16)
        }

        val feedback = (0.72f + roomSize.coerceIn(0f, 1f) * 0.24f).coerceAtMost(0.96f)
        val damp1 = damping.coerceIn(0f, 0.9f)
        val damp2 = 1f - damp1

        val combs = combLengths.map { CombFilter(it, feedback, damp1, damp2) }
        val allPasses = allPassLengths.map { AllPassFilter(it, 0.5f) }
        val wetMix = mix.coerceIn(0f, 1f)
        val dryMix = 1f - wetMix * 0.5f

        for (i in samples.indices) {
            val input = samples[i] * 0.015f
            var out = 0f
            for (c in combs) {
                out += c.process(input)
            }
            for (ap in allPasses) {
                out = ap.process(out)
            }
            samples[i] = samples[i] * dryMix + out * 18f * wetMix
        }
    }

    private fun applyDelay(
        samples: FloatArray,
        sampleRate: Float,
        delayTimeMs: Float,
        feedback: Float,
        mix: Float
    ) {
        val delaySamples = ((delayTimeMs * 0.001f) * sampleRate).toInt().coerceIn(64, (sampleRate * 1.5f).toInt())
        val buffer = FloatArray(delaySamples)
        var idx = 0
        var lpState = 0f
        val fb = feedback.coerceIn(0f, 0.85f)
        val wet = mix.coerceIn(0f, 0.9f)

        for (i in samples.indices) {
            val delayed = buffer[idx]
            lpState = lpState * 0.4f + delayed * 0.6f // warm analog echo roll-off
            buffer[idx] = samples[i] + lpState * fb
            samples[i] = samples[i] + lpState * wet
            idx++
            if (idx >= delaySamples) idx = 0
        }
    }

    private fun applyNormalization(samples: FloatArray, targetDb: Float) {
        var peak = 0f
        for (s in samples) {
            val a = abs(s)
            if (a > peak) peak = a
        }
        if (peak < 1e-5f) return
        val targetLin = dbToLinear(targetDb.coerceIn(-12f, -0.1f))
        val gain = (targetLin / peak).coerceAtMost(16f)
        for (i in samples.indices) {
            samples[i] *= gain
        }
    }

    private fun applyLimiter(samples: FloatArray, channels: Int, sampleRate: Float, ceilingDb: Float) {
        val ceiling = dbToLinear(ceilingDb.coerceIn(-6f, -0.05f))
        val releaseCoeff = exp(-1f / (0.045f * sampleRate))
        var gain = 1f
        val frames = samples.size / channels
        for (f in 0 until frames) {
            var peak = 0f
            for (ch in 0 until channels) {
                val a = abs(samples[f * channels + ch])
                if (a > peak) peak = a
            }
            val desiredGain = if (peak > ceiling) ceiling / peak else 1f
            gain = if (desiredGain < gain) {
                desiredGain
            } else {
                releaseCoeff * gain + (1f - releaseCoeff) * 1f
            }
            for (ch in 0 until channels) {
                samples[f * channels + ch] = (samples[f * channels + ch] * gain).coerceIn(-ceiling, ceiling)
            }
        }
    }

    private fun applyDoublerChorus(
        channels: Array<FloatArray>,
        sampleRate: Float,
        rateHz: Float,
        depthMs: Float,
        width: Float,
        mix: Float
    ) {
        val frames = channels[0].size
        val maxDelay = (sampleRate * 0.06f).toInt().coerceAtLeast(256)
        val baseDelaySamples = sampleRate * 0.014f
        val depthSamples = (depthMs.coerceIn(0.5f, 15f) * 0.001f) * sampleRate
        val phaseInc = (2.0 * PI * rateHz.coerceIn(0.1f, 5f)) / sampleRate
        val wet = mix.coerceIn(0f, 1f)
        val spread = width.coerceIn(0f, 1f)

        channels.forEachIndexed { chIdx, buf ->
            val ring = FloatArray(maxDelay)
            var writeIdx = 0
            var lfoPhase = if (chIdx == 1) PI * spread else 0.0
            for (i in 0 until frames) {
                val x = buf[i]
                ring[writeIdx] = x
                val mod = sin(lfoPhase).toFloat()
                lfoPhase += phaseInc
                val delay = (baseDelaySamples + mod * depthSamples).coerceIn(16f, (maxDelay - 2).toFloat())
                val readPos = writeIdx - delay
                val i0 = kotlin.math.floor(readPos).toInt()
                val frac = readPos - i0
                val idx0 = ((i0 % maxDelay) + maxDelay) % maxDelay
                val idx1 = (idx0 + 1) % maxDelay
                val delayed = ring[idx0] * (1f - frac) + ring[idx1] * frac
                buf[i] = x * (1f - wet * 0.35f) + delayed * wet
                writeIdx = (writeIdx + 1) % maxDelay
            }
        }
    }

    fun dbToLinear(db: Float): Float = 10f.pow(db / 20f)
}

private class CombFilter(
    size: Int,
    private val feedback: Float,
    private val damp1: Float,
    private val damp2: Float
) {
    private val buffer = FloatArray(size)
    private var idx = 0
    private var filterStore = 0f

    fun process(input: Float): Float {
        val output = buffer[idx]
        filterStore = output * damp2 + filterStore * damp1
        buffer[idx] = input + filterStore * feedback
        idx++
        if (idx >= buffer.size) idx = 0
        return output
    }
}

private class AllPassFilter(size: Int, private val feedback: Float) {
    private val buffer = FloatArray(size)
    private var idx = 0

    fun process(input: Float): Float {
        val bufOut = buffer[idx]
        val out = -input + bufOut
        buffer[idx] = input + bufOut * feedback
        idx++
        if (idx >= buffer.size) idx = 0
        return out
    }
}

/**
 * RBJ Audio EQ Cookbook Biquad filter.
 */
class Biquad(
    private var b0: Double,
    private var b1: Double,
    private var b2: Double,
    private var a1: Double,
    private var a2: Double
) {
    private var z1 = 0.0
    private var z2 = 0.0

    fun copyState(): Biquad = Biquad(b0, b1, b2, a1, a2)

    fun copyCoefficientsFrom(other: Biquad) {
        b0 = other.b0
        b1 = other.b1
        b2 = other.b2
        a1 = other.a1
        a2 = other.a2
    }

    fun resetState() {
        z1 = 0.0
        z2 = 0.0
    }

    fun process(x: Float): Float {
        val xd = x.toDouble()
        val y = b0 * xd + z1
        z1 = b1 * xd - a1 * y + z2
        z2 = b2 * xd - a2 * y
        return y.toFloat()
    }

    fun setPeaking(freqHz: Float, gainDb: Float, q: Float, sampleRate: Float) {
        val a = 10.0.pow(gainDb.toDouble() / 40.0)
        val w0 = 2.0 * PI * freqHz.coerceIn(40f, sampleRate * 0.45f) / sampleRate
        val alpha = sin(w0) / (2.0 * q.coerceIn(0.3f, 8f))
        val cosW0 = cos(w0)
        val a0 = 1.0 + alpha / a
        b0 = (1.0 + alpha * a) / a0
        b1 = (-2.0 * cosW0) / a0
        b2 = (1.0 - alpha * a) / a0
        a1 = (-2.0 * cosW0) / a0
        a2 = (1.0 - alpha / a) / a0
    }

    fun magnitudeDb(freqHz: Float, sampleRate: Float): Double {
        val w = 2.0 * PI * freqHz / sampleRate
        val cosW = cos(w)
        val sinW = sin(w)
        val cos2W = cos(2.0 * w)
        val sin2W = sin(2.0 * w)

        val numRe = b0 + b1 * cosW + b2 * cos2W
        val numIm = -(b1 * sinW + b2 * sin2W)
        val denRe = 1.0 + a1 * cosW + a2 * cos2W
        val denIm = -(a1 * sinW + a2 * sin2W)

        val numMag = sqrt(numRe * numRe + numIm * numIm)
        val denMag = sqrt(denRe * denRe + denIm * denIm).coerceAtLeast(1e-9)
        return 20.0 * log10((numMag / denMag).coerceAtLeast(1e-6))
    }

    companion object {
        fun highPass(freqHz: Float, sampleRate: Float, q: Float): Biquad {
            val w0 = 2.0 * PI * freqHz.coerceIn(20f, sampleRate * 0.45f) / sampleRate
            val alpha = sin(w0) / (2.0 * q)
            val cosW0 = cos(w0)
            val a0 = 1.0 + alpha
            return Biquad(
                b0 = ((1.0 + cosW0) / 2.0) / a0,
                b1 = (-(1.0 + cosW0)) / a0,
                b2 = ((1.0 + cosW0) / 2.0) / a0,
                a1 = (-2.0 * cosW0) / a0,
                a2 = (1.0 - alpha) / a0
            )
        }

        fun lowPass(freqHz: Float, sampleRate: Float, q: Float): Biquad {
            val w0 = 2.0 * PI * freqHz.coerceIn(40f, sampleRate * 0.45f) / sampleRate
            val alpha = sin(w0) / (2.0 * q)
            val cosW0 = cos(w0)
            val a0 = 1.0 + alpha
            return Biquad(
                b0 = ((1.0 - cosW0) / 2.0) / a0,
                b1 = (1.0 - cosW0) / a0,
                b2 = ((1.0 - cosW0) / 2.0) / a0,
                a1 = (-2.0 * cosW0) / a0,
                a2 = (1.0 - alpha) / a0
            )
        }

        fun bandPass(freqHz: Float, q: Float, sampleRate: Float): Biquad {
            val w0 = 2.0 * PI * freqHz.coerceIn(200f, sampleRate * 0.45f) / sampleRate
            val alpha = sin(w0) / (2.0 * q)
            val cosW0 = cos(w0)
            val a0 = 1.0 + alpha
            return Biquad(
                b0 = alpha / a0,
                b1 = 0.0,
                b2 = -alpha / a0,
                a1 = (-2.0 * cosW0) / a0,
                a2 = (1.0 - alpha) / a0
            )
        }

        fun notch(freqHz: Float, sampleRate: Float, q: Float): Biquad {
            val w0 = 2.0 * PI * freqHz.coerceIn(30f, sampleRate * 0.45f) / sampleRate
            val alpha = sin(w0) / (2.0 * q.coerceIn(1f, 35f))
            val cosW0 = cos(w0)
            val a0 = 1.0 + alpha
            return Biquad(
                b0 = 1.0 / a0,
                b1 = (-2.0 * cosW0) / a0,
                b2 = 1.0 / a0,
                a1 = (-2.0 * cosW0) / a0,
                a2 = (1.0 - alpha) / a0
            )
        }

        fun peaking(freqHz: Float, gainDb: Float, q: Float, sampleRate: Float): Biquad {
            val a = 10.0.pow(gainDb / 40.0)
            val w0 = 2.0 * PI * freqHz.coerceIn(40f, sampleRate * 0.45f) / sampleRate
            val alpha = sin(w0) / (2.0 * q.coerceIn(0.3f, 8f))
            val cosW0 = cos(w0)
            val a0 = 1.0 + alpha / a
            return Biquad(
                b0 = (1.0 + alpha * a) / a0,
                b1 = (-2.0 * cosW0) / a0,
                b2 = (1.0 - alpha * a) / a0,
                a1 = (-2.0 * cosW0) / a0,
                a2 = (1.0 - alpha / a) / a0
            )
        }

        fun lowShelf(freqHz: Float, gainDb: Float, sampleRate: Float): Biquad {
            val a = 10.0.pow(gainDb / 40.0)
            val w0 = 2.0 * PI * freqHz.coerceIn(40f, 1000f) / sampleRate
            val cosW0 = cos(w0)
            val sinW0 = sin(w0)
            val alpha = sinW0 / 2.0 * sqrt(2.0)
            val twoSqrtAAlpha = 2.0 * sqrt(a) * alpha
            val a0 = (a + 1.0) + (a - 1.0) * cosW0 + twoSqrtAAlpha
            return Biquad(
                b0 = (a * ((a + 1.0) - (a - 1.0) * cosW0 + twoSqrtAAlpha)) / a0,
                b1 = (2.0 * a * ((a - 1.0) - (a + 1.0) * cosW0)) / a0,
                b2 = (a * ((a + 1.0) - (a - 1.0) * cosW0 - twoSqrtAAlpha)) / a0,
                a1 = (-2.0 * ((a - 1.0) + (a + 1.0) * cosW0)) / a0,
                a2 = ((a + 1.0) + (a - 1.0) * cosW0 - twoSqrtAAlpha) / a0
            )
        }

        fun highShelf(freqHz: Float, gainDb: Float, sampleRate: Float): Biquad {
            val a = 10.0.pow(gainDb / 40.0)
            val w0 = 2.0 * PI * freqHz.coerceIn(2000f, sampleRate * 0.45f) / sampleRate
            val cosW0 = cos(w0)
            val sinW0 = sin(w0)
            val alpha = sinW0 / 2.0 * sqrt(2.0)
            val twoSqrtAAlpha = 2.0 * sqrt(a) * alpha
            val a0 = (a + 1.0) - (a - 1.0) * cosW0 + twoSqrtAAlpha
            return Biquad(
                b0 = (a * ((a + 1.0) + (a - 1.0) * cosW0 + twoSqrtAAlpha)) / a0,
                b1 = (-2.0 * a * ((a - 1.0) + (a + 1.0) * cosW0)) / a0,
                b2 = (a * ((a + 1.0) + (a - 1.0) * cosW0 - twoSqrtAAlpha)) / a0,
                a1 = (2.0 * ((a - 1.0) - (a + 1.0) * cosW0)) / a0,
                a2 = ((a + 1.0) - (a - 1.0) * cosW0 - twoSqrtAAlpha) / a0
            )
        }
    }
}
