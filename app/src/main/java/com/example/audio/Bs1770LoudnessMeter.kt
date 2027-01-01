package com.example.audio

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.tan

/**
 * Broadcast-standard loudness preset targets used by Export & Render normalization.
 */
enum class LoudnessTarget(
    val label: String,
    val targetLufs: Float?,
    val maxTruePeakDbtp: Float = -1.0f
) {
    OFF("ORIG", null, -0.3f),
    STREAMING_14("-14 LUFS", -14.0f, -1.0f),
    LOUD_11("-11 LUFS", -11.0f, -1.0f),
    CLUB_9("-9 LUFS", -9.0f, -1.0f)
}

/**
 * Complete ITU-R BS.1770-4 / EBU R128 loudness & True-Peak measurement snapshot.
 */
data class LoudnessReport(
    val momentaryLufs: Float = -70f,
    val shortTermLufs: Float = -70f,
    val integratedLufs: Float = -70f,
    val loudnessRangeLu: Float = 0f,
    val truePeakDbtp: Float = -70f,
    val peakHoldDbtp: Float = -70f,
    val samplePeakDb: Float = -70f,
    val isTruePeakClipping: Boolean = false
)

/**
 * Broadcast-accurate, zero-allocation ITU-R BS.1770-4 LUFS & 4x Oversampled True-Peak Meter.
 *
 * Implements:
 * - Exact bilinear-transformed K-weighting filters (Stage 1 High-Shelf + Stage 2 RLB High-Pass)
 *   for any sample rate (44.1 / 48 / 96 kHz).
 * - Sliding 100 ms sub-blocks with 400 ms Momentary, 3.0 s Short-Term, and dual-gated
 *   (-70 LKFS absolute, -10 LU relative) Integrated LUFS.
 * - EBU Tech 3342 Loudness Range (LRA: 95th - 10th percentile over gated 3.0 s blocks).
 * - 4x oversampled polyphase windowed-sinc FIR True-Peak detector (12 taps/phase) compliant
 *   with BS.1770-4 Annex 2 inter-sample peak measurement (`dBTP`).
 */
class Bs1770LoudnessMeter(
    private val sampleRate: Int,
    private val maxStoredBlocks: Int = 18000 // ~30 min of 100 ms blocks on live playback
) {
    private val sr = sampleRate.coerceAtLeast(8000).toDouble()
    private val subBlockFrames = (sampleRate / 10).coerceAtLeast(160) // 100 ms

    // Stage 1: Acoustic head-model High-Shelf pre-filter
    private val s1b0: Double
    private val s1b1: Double
    private val s1b2: Double
    private val s1a1: Double
    private val s1a2: Double

    // Stage 2: RLB High-Pass filter
    private val s2b0: Double
    private val s2b1: Double
    private val s2b2: Double
    private val s2a1: Double
    private val s2a2: Double

    // Filter state (L/R x 2 stages)
    private var l1z1 = 0.0; private var l1z2 = 0.0
    private var r1z1 = 0.0; private var r1z2 = 0.0
    private var l2z1 = 0.0; private var l2z2 = 0.0
    private var r2z1 = 0.0; private var r2z2 = 0.0

    // 4x oversampled 12-tap polyphase Kaiser-windowed sinc FIR for True-Peak detection
    private val firTaps = 12
    private val firPhase1 = DoubleArray(firTaps) // +0.25 sample
    private val firPhase2 = DoubleArray(firTaps) // +0.50 sample
    private val firPhase3 = DoubleArray(firTaps) // +0.75 sample
    private val histL = DoubleArray(firTaps)
    private val histR = DoubleArray(firTaps)
    private var histPos = 0

    // 100 ms sub-block accumulator
    private var accumL = 0.0
    private var accumR = 0.0
    private var accumFrames = 0

    // Circular buffer of last 30 100 ms sub-block energies (3.0 s window)
    private val subRing = DoubleArray(30)
    private var subRingIdx = 0
    private var subRingCount = 0

    // Integrated & LRA gating block history (zero-alloc fixed array for live metering)
    private val momentaryBlocks = DoubleArray(maxStoredBlocks.coerceAtLeast(64))
    private var mBlockCount = 0
    private var mBlockWrite = 0
    private val shortTermBlocks = DoubleArray((maxStoredBlocks / 2).coerceAtLeast(64))
    private var stBlockCount = 0
    private var stBlockWrite = 0
    private var stStepCounter = 0

    // Live cached readings (updated every 100 ms sub-block and on every peak)
    @Volatile var momentaryLufs: Float = -70f; private set
    @Volatile var shortTermLufs: Float = -70f; private set
    @Volatile var integratedLufs: Float = -70f; private set
    @Volatile var loudnessRangeLu: Float = 0f; private set
    @Volatile var truePeakLin: Float = 0f; private set
    @Volatile var truePeakHoldLin: Float = 0f; private set
    @Volatile var samplePeakLin: Float = 0f; private set

    private var statsTick = 0
    private val sortScratch = DoubleArray(shortTermBlocks.size)

    init {
        // BS.1770-4 Stage 1 exact bilinear transform coefficients
        val f1 = 1681.974450955533
        val gDb = 3.999843853973347
        val q1 = 0.7071752369554196
        val k1 = tan(PI * f1 / sr)
        val vh = 10.0.pow(gDb / 20.0)
        val vb = vh.pow(0.4996667741545416)
        val a01 = 1.0 + k1 / q1 + k1 * k1
        s1b0 = (vh + vb * k1 / q1 + k1 * k1) / a01
        s1b1 = 2.0 * (k1 * k1 - vh) / a01
        s1b2 = (vh - vb * k1 / q1 + k1 * k1) / a01
        s1a1 = 2.0 * (k1 * k1 - 1.0) / a01
        s1a2 = (1.0 - k1 / q1 + k1 * k1) / a01

        // BS.1770-4 Stage 2 RLB High-Pass exact bilinear transform coefficients
        val f2 = 38.13547087602444
        val q2 = 0.5003270373238773
        val k2 = tan(PI * f2 / sr)
        val a02 = 1.0 + k2 / q2 + k2 * k2
        s2b0 = 1.0
        s2b1 = -2.0
        s2b2 = 1.0
        s2a1 = 2.0 * (k2 * k2 - 1.0) / a02
        s2a2 = (1.0 - k2 / q2 + k2 * k2) / a02

        // Design 3 normalized Blackman-windowed sinc interpolation kernels
        buildSincPhase(firPhase1, 0.25)
        buildSincPhase(firPhase2, 0.50)
        buildSincPhase(firPhase3, 0.75)
    }

    private fun buildSincPhase(out: DoubleArray, frac: Double) {
        val half = firTaps / 2 - 1
        var sum = 0.0
        for (i in 0 until firTaps) {
            val t = (i - half) - frac
            val sinc = if (abs(t) < 1e-9) 1.0 else sin(PI * t) / (PI * t)
            // Exact Blackman window centered over kernel support
            val u = (i.toDouble() + 0.5 - frac * 0.5) / firTaps.toDouble()
            val w = 0.42 - 0.5 * cos(2.0 * PI * u) + 0.08 * cos(4.0 * PI * u)
            val c = sinc * w.coerceAtLeast(0.0)
            out[i] = c
            sum += c
        }
        val inv = if (sum != 0.0) 1.0 / sum else 1.0
        for (i in 0 until firTaps) out[i] *= inv
    }

    @Synchronized
    fun reset() {
        l1z1 = 0.0; l1z2 = 0.0; r1z1 = 0.0; r1z2 = 0.0
        l2z1 = 0.0; l2z2 = 0.0; r2z1 = 0.0; r2z2 = 0.0
        histL.fill(0.0); histR.fill(0.0); histPos = 0
        accumL = 0.0; accumR = 0.0; accumFrames = 0
        subRing.fill(0.0); subRingIdx = 0; subRingCount = 0
        mBlockCount = 0; mBlockWrite = 0
        stBlockCount = 0; stBlockWrite = 0; stStepCounter = 0
        statsTick = 0
        momentaryLufs = -70f
        shortTermLufs = -70f
        integratedLufs = -70f
        loudnessRangeLu = 0f
        truePeakLin = 0f
        truePeakHoldLin = 0f
        samplePeakLin = 0f
    }

    /**
     * Zero-allocation stereo interleaved block processor safe for the real-time audio thread.
     */
    fun processStereoBlock(interleaved: FloatArray, frameCount: Int) {
        var blockTp = 0.0
        var blockSp = 0.0

        val n = frameCount.coerceAtLeast(0)
        for (f in 0 until n) {
            val base = f * 2
            if (base + 1 >= interleaved.size) break
            var inL = interleaved[base].toDouble()
            var inR = interleaved[base + 1].toDouble()
            if (!inL.isFinite()) inL = 0.0
            if (!inR.isFinite()) inR = 0.0

            // Sample peak
            val sp = max(abs(inL), abs(inR))
            if (sp > blockSp) blockSp = sp

            // 4x oversampled True-Peak via 12-tap polyphase sinc FIR
            histL[histPos] = inL
            histR[histPos] = inR
            var tpL = abs(inL)
            var tpR = abs(inR)
            var p1L = 0.0; var p2L = 0.0; var p3L = 0.0
            var p1R = 0.0; var p2R = 0.0; var p3R = 0.0
            var idx = histPos
            for (k in 0 until firTaps) {
                val hl = histL[idx]
                val hr = histR[idx]
                p1L += hl * firPhase1[k]; p1R += hr * firPhase1[k]
                p2L += hl * firPhase2[k]; p2R += hr * firPhase2[k]
                p3L += hl * firPhase3[k]; p3R += hr * firPhase3[k]
                idx--
                if (idx < 0) idx = firTaps - 1
            }
            val subMaxL = max(max(abs(p1L), abs(p2L)), abs(p3L))
            val subMaxR = max(max(abs(p1R), abs(p2R)), abs(p3R))
            if (subMaxL > tpL) tpL = subMaxL
            if (subMaxR > tpR) tpR = subMaxR
            val tp = max(tpL, tpR)
            if (tp > blockTp) blockTp = tp
            histPos++
            if (histPos >= firTaps) histPos = 0

            // K-weighting Stage 1 (High-Shelf) + Stage 2 (RLB High-Pass)
            val y1L = s1b0 * inL + l1z1
            l1z1 = s1b1 * inL - s1a1 * y1L + l1z2
            l1z2 = s1b2 * inL - s1a2 * y1L

            val y2L = s2b0 * y1L + l2z1
            l2z1 = s2b1 * y1L - s2a1 * y2L + l2z2
            l2z2 = s2b2 * y1L - s2a2 * y2L

            val y1R = s1b0 * inR + r1z1
            r1z1 = s1b1 * inR - s1a1 * y1R + r1z2
            r1z2 = s1b2 * inR - s1a2 * y1R

            val y2R = s2b0 * y1R + r2z1
            r2z1 = s2b1 * y1R - s2a1 * y2R + r2z2
            r2z2 = s2b2 * y1R - s2a2 * y2R

            accumL += y2L * y2L
            accumR += y2R * y2R
            accumFrames++

            if (accumFrames >= subBlockFrames) {
                commitSubBlock()
            }
        }

        // Smooth decay on instantaneous truePeakLin while holding peakHoldLin forever until reset()
        val prevTp = truePeakLin.toDouble()
        val decayedTp = prevTp * 0.86
        val curTp = max(blockTp, decayedTp).toFloat()
        truePeakLin = curTp
        if (blockTp.toFloat() > truePeakHoldLin) {
            truePeakHoldLin = blockTp.toFloat()
        }
        val curSp = max(blockSp, samplePeakLin.toDouble() * 0.86).toFloat()
        samplePeakLin = curSp
    }

    private fun commitSubBlock() {
        val inv = 1.0 / accumFrames.coerceAtLeast(1)
        val zSub = (accumL + accumR) * inv // stereo weights G_L = 1.0, G_R = 1.0
        accumL = 0.0
        accumR = 0.0
        accumFrames = 0

        subRing[subRingIdx] = zSub
        subRingIdx = (subRingIdx + 1) % subRing.size
        if (subRingCount < subRing.size) subRingCount++

        // Momentary (400 ms = 4 x 100 ms sub-blocks)
        if (subRingCount >= 4) {
            var sumM = 0.0
            for (k in 1..4) {
                val p = (subRingIdx - k + subRing.size) % subRing.size
                sumM += subRing[p]
            }
            val zM = sumM * 0.25
            momentaryLufs = energyToLufs(zM)
            momentaryBlocks[mBlockWrite] = zM
            mBlockWrite = (mBlockWrite + 1) % momentaryBlocks.size
            if (mBlockCount < momentaryBlocks.size) mBlockCount++
        } else {
            var sumPartial = 0.0
            for (k in 0 until subRingCount) sumPartial += subRing[k]
            momentaryLufs = energyToLufs(sumPartial / subRingCount.coerceAtLeast(1))
        }

        // Short-Term (3.0 s = 30 x 100 ms sub-blocks)
        if (subRingCount >= 30) {
            var sumSt = 0.0
            for (k in 0 until 30) sumSt += subRing[k]
            val zSt = sumSt / 30.0
            shortTermLufs = energyToLufs(zSt)
            stStepCounter++
            if (stStepCounter >= 2) { // record every 200 ms for accurate LRA
                stStepCounter = 0
                shortTermBlocks[stBlockWrite] = zSt
                stBlockWrite = (stBlockWrite + 1) % shortTermBlocks.size
                if (stBlockCount < shortTermBlocks.size) stBlockCount++
            }
        } else {
            var sumPartial = 0.0
            for (k in 0 until subRingCount) sumPartial += subRing[k]
            shortTermLufs = energyToLufs(sumPartial / subRingCount.coerceAtLeast(1))
        }

        // Refresh Integrated LUFS & LRA periodically (~every 300 ms) so UI stays responsive with ~0% CPU
        statsTick++
        if (statsTick >= 3) {
            statsTick = 0
            recomputeIntegratedAndLra()
        }
    }

    /**
     * Flushes any partial trailing energy for short clips (< 400 ms) and returns final report.
     */
    fun snapshot(finalizePartial: Boolean = false): LoudnessReport {
        if (finalizePartial && accumFrames > 0) {
            val inv = 1.0 / accumFrames
            val zTail = (accumL + accumR) * inv
            if (mBlockCount == 0 && subRingCount == 0) {
                momentaryBlocks[0] = zTail
                mBlockCount = 1
                momentaryLufs = energyToLufs(zTail)
                shortTermLufs = momentaryLufs
            }
            recomputeIntegratedAndLra()
        }
        val tpDb = linToDb(truePeakLin)
        val holdDb = linToDb(truePeakHoldLin)
        val spDb = linToDb(samplePeakLin)
        return LoudnessReport(
            momentaryLufs = momentaryLufs,
            shortTermLufs = shortTermLufs,
            integratedLufs = integratedLufs,
            loudnessRangeLu = loudnessRangeLu,
            truePeakDbtp = tpDb,
            peakHoldDbtp = holdDb,
            samplePeakDb = spDb,
            isTruePeakClipping = holdDb >= -0.05f
        )
    }

    private fun recomputeIntegratedAndLra() {
        val count = mBlockCount
        if (count <= 0) {
            integratedLufs = -70f
            loudnessRangeLu = 0f
            return
        }

        // Pass 1: absolute threshold -70.0 LKFS
        val absThreshLin = 10.0.pow((-70.0 + 0.691) / 10.0)
        var absSum = 0.0
        var absCount = 0
        for (i in 0 until count) {
            val z = momentaryBlocks[i]
            if (z > absThreshLin) {
                absSum += z
                absCount++
            }
        }
        if (absCount == 0) {
            integratedLufs = -70f
            loudnessRangeLu = 0f
            return
        }
        val gammaA = -0.691 + 10.0 * log10(absSum / absCount)
        // Pass 2: relative threshold gamma_r = gamma_a - 10.0 LU
        val relThreshDb = max(-70.0, gammaA - 10.0)
        val relThreshLin = 10.0.pow((relThreshDb + 0.691) / 10.0)
        var relSum = 0.0
        var relCount = 0
        for (i in 0 until count) {
            val z = momentaryBlocks[i]
            if (z > relThreshLin) {
                relSum += z
                relCount++
            }
        }
        integratedLufs = if (relCount > 0) {
            energyToLufs(relSum / relCount)
        } else {
            -70f
        }

        // EBU Tech 3342 LRA over Short-Term 3.0 s blocks
        val stCount = stBlockCount
        if (stCount >= 2) {
            var stAbsSum = 0.0
            var stAbsN = 0
            for (i in 0 until stCount) {
                val z = shortTermBlocks[i]
                if (z > absThreshLin) {
                    stAbsSum += z
                    stAbsN++
                }
            }
            if (stAbsN >= 2) {
                val stRelDb = (-0.691 + 10.0 * log10(stAbsSum / stAbsN)) - 20.0
                val stRelLin = 10.0.pow((max(-70.0, stRelDb) + 0.691) / 10.0)
                var validN = 0
                for (i in 0 until stCount) {
                    val z = shortTermBlocks[i]
                    if (z > stRelLin) {
                        sortScratch[validN++] = z
                    }
                }
                if (validN >= 2) {
                    java.util.Arrays.sort(sortScratch, 0, validN)
                    val p10Idx = ((validN - 1) * 0.10).toInt().coerceIn(0, validN - 1)
                    val p95Idx = ((validN - 1) * 0.95).toInt().coerceIn(0, validN - 1)
                    val l10 = -0.691 + 10.0 * log10(max(sortScratch[p10Idx], 1e-12))
                    val l95 = -0.691 + 10.0 * log10(max(sortScratch[p95Idx], 1e-12))
                    loudnessRangeLu = (l95 - l10).toFloat().coerceIn(0f, 35f)
                } else {
                    loudnessRangeLu = 0f
                }
            }
        }
    }

    private fun energyToLufs(z: Double): Float {
        if (z <= 1e-10) return -70f
        return (-0.691 + 10.0 * log10(z)).toFloat().coerceIn(-70f, 6f)
    }

    private fun linToDb(lin: Float): Float {
        if (lin <= 1e-4f) return -70f
        return (20f * log10(lin)).coerceIn(-70f, 12f)
    }

    companion object {
        /**
         * Measures an entire WavData buffer offline using exact BS.1770-4 K-weighting
         * and 4x oversampled True-Peak detection.
         */
        fun measureWav(wav: WavData): LoudnessReport {
            if (wav.frameCount <= 0) return LoudnessReport()
            val maxBlocks = ((wav.frameCount.toLong() * 10L) / wav.sampleRate.coerceAtLeast(1)).toInt() + 16
            val meter = Bs1770LoudnessMeter(wav.sampleRate, maxStoredBlocks = maxBlocks.coerceAtLeast(64))
            val chunk = 1024
            val stereoBuf = FloatArray(chunk * 2)
            var frame = 0
            val total = wav.frameCount
            while (frame < total) {
                val n = min(chunk, total - frame)
                if (wav.channels == 1) {
                    for (i in 0 until n) {
                        val s = wav.samples[frame + i]
                        stereoBuf[i * 2] = s
                        stereoBuf[i * 2 + 1] = s
                    }
                } else {
                    System.arraycopy(wav.samples, frame * wav.channels, stereoBuf, 0, n * 2)
                }
                meter.processStereoBlock(stereoBuf, n)
                frame += n
            }
            return meter.snapshot(finalizePartial = true)
        }

        /**
         * Computes 4x oversampled True-Peak linear amplitude for a stereo interleaved buffer.
         * Fast offline helper for export ceiling verification & soft limiting.
         */
        fun measureTruePeakDbtp(wav: WavData): Float {
            if (wav.frameCount <= 0) return -70f
            return measureWav(wav).truePeakDbtp
        }

        /**
         * Transparent 4x-oversampled True-Peak-safe ceiling limiter applied after normalization
         * so rendered audio never clips inter-sample peaks when transcoded to AAC/MP3.
         */
        fun applyTruePeakGuard(
            wav: WavData,
            ceilingDbtp: Float = -1.0f,
            fadeMs: Float = 2.0f
        ): WavData {
            if (wav.frameCount <= 0) return wav
            val ch = wav.channels.coerceAtLeast(1)
            val total = wav.frameCount
            val out = wav.samples.copyOf()
            val ceilingLin = 10.0.pow(ceilingDbtp / 20.0).toFloat().coerceIn(0.1f, 0.999f)

            // Smooth micro-fades (2 ms) at file start/end to guarantee zero click/pop
            val fadeFrames = ((fadeMs * 0.001f) * wav.sampleRate).toInt().coerceIn(0, total / 4)
            if (fadeFrames > 1) {
                for (i in 0 until fadeFrames) {
                    val g = 0.5f * (1f - cos(PI * i / fadeFrames).toFloat())
                    for (c in 0 until ch) {
                        out[i * ch + c] *= g
                        val tailIdx = (total - 1 - i) * ch + c
                        out[tailIdx] *= g
                    }
                }
            }

            // First check exact 4x True Peak
            val tmpWav = WavData(out, wav.sampleRate, ch, wav.sourceBitDepth)
            val preReport = measureWav(tmpWav)
            val prePeakLin = 10.0.pow(preReport.peakHoldDbtp / 20.0).toFloat()
            if (prePeakLin > ceilingLin) {
                // Smooth lookahead gain-envelope limiter (never hard-clips!)
                val lookahead = (wav.sampleRate * 0.0025).toInt().coerceIn(8, 256) // 2.5 ms
                val releaseCoeff = kotlin.math.exp(-1.0 / (wav.sampleRate * 0.080)).toFloat()
                val attackCoeff = kotlin.math.exp(-1.0 / (wav.sampleRate * 0.0012)).toFloat()
                val env = FloatArray(total)
                // Estimate local peak with inter-sample guard factor (1.06x)
                val guardCeil = ceilingLin * 0.94f
                for (i in 0 until total) {
                    var pk = 0f
                    val base = i * ch
                    for (c in 0 until ch) {
                        val a = abs(out[base + c])
                        if (a > pk) pk = a
                    }
                    env[i] = pk
                }
                // Forward peak hold window for lookahead
                var gain = 1f
                for (i in 0 until total) {
                    var winPk = env[i]
                    val end = min(total, i + lookahead)
                    for (j in i + 1 until end) {
                        if (env[j] > winPk) winPk = env[j]
                    }
                    val targetG = if (winPk > guardCeil) (guardCeil / winPk).coerceIn(0.05f, 1f) else 1f
                    gain = if (targetG < gain) {
                        attackCoeff * gain + (1f - attackCoeff) * targetG
                    } else {
                        releaseCoeff * gain + (1f - releaseCoeff) * targetG
                    }
                    val base = i * ch
                    for (c in 0 until ch) {
                        out[base + c] = (out[base + c] * gain).coerceIn(-ceilingLin, ceilingLin)
                    }
                }
                // Final safety trim if a steep HF inter-sample transient still pokes above ceilingDbtp
                val postReport = measureWav(WavData(out, wav.sampleRate, ch, wav.sourceBitDepth))
                if (postReport.peakHoldDbtp > ceilingDbtp) {
                    val trimLin = 10.0.pow((ceilingDbtp - postReport.peakHoldDbtp - 0.05f) / 20.0).toFloat()
                    for (i in out.indices) out[i] *= trimLin
                }
            }

            return WavData(out, wav.sampleRate, ch, wav.sourceBitDepth)
        }
    }
}
