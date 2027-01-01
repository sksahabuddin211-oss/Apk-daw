package com.example.audio

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.cos

/**
 * Curated studio profiles for the Aux Reverb & Delay Vocal Blend Engine.
 */
enum class VocalBlendPreset(
    val label: String,
    val hpfHz: Float,
    val lpfHz: Float,
    val deEssDepthDb: Float,
    val duckDepthDb: Float,
    val duckReleaseMs: Float,
    val midPocketDb: Float,
    val sideWidthBoost: Float,
    val preDelayNoteDiv: Float, // fraction of a quarter note (0.125 = 1/32, 0.0625 = 1/64)
    val tapeWarmth: Float
) {
    SILKY_BALLAD(
        label = "BALLAD",
        hpfHz = 280f,
        lpfHz = 6500f,
        deEssDepthDb = 7.5f,
        duckDepthDb = 4.2f,
        duckReleaseMs = 340f,
        midPocketDb = -2.8f,
        sideWidthBoost = 1.24f,
        preDelayNoteDiv = 0.125f, // 1/32
        tapeWarmth = 0.16f
    ),
    CRISP_RAP(
        label = "RAP",
        hpfHz = 430f,
        lpfHz = 7800f,
        deEssDepthDb = 9.0f,
        duckDepthDb = 5.5f,
        duckReleaseMs = 190f,
        midPocketDb = -3.4f,
        sideWidthBoost = 1.18f,
        preDelayNoteDiv = 0.0625f, // 1/64
        tapeWarmth = 0.08f
    ),
    WIDE_STUDIO(
        label = "WIDE",
        hpfHz = 240f,
        lpfHz = 9200f,
        deEssDepthDb = 6.0f,
        duckDepthDb = 3.2f,
        duckReleaseMs = 280f,
        midPocketDb = -3.8f,
        sideWidthBoost = 1.38f,
        preDelayNoteDiv = 0.125f, // 1/32
        tapeWarmth = 0.12f
    )
}

/**
 * Zero-allocation Vocal Blend DSP Engine built directly into Kobir Studio's AUX REV & AUX DLY buses.
 *
 * Processing pipeline:
 * 1. [processSendPre] (BEFORE Reverb / Delay):
 *    - Abbey Road Send EQ: clean HPF (removes chest mud) + silky LPF (removes digital fizz)
 *    - Auto De-Essed Send: split-band sibilance detector (5–9 kHz) softly tames "S / SH / CH"
 *      before hitting the reverb tank or delay line so tails never splash harshly
 *    - Optional BPM-synced Pre-Delay (reverb bus) separating dry vocal consonants from wet bloom
 *    - Captures clean optical ducking envelope from the vocal send
 * 2. [processReturnBlend] (AFTER Reverb / Delay):
 *    - Silky Optical Ducking & Bloom: sample-rate-calibrated smooth attack/release envelope
 *      pulls wet space gently behind active singing and blooms luxuriously in vocal pauses
 *    - 3D Mid/Side Pocket: gently dips the center (Mid) while widening the Sides so the dry
 *      vocal sits crystal-clear in the middle, hugged by lush stereo space
 *    - Subtle Analog Glue warmth (gentle soft-knee saturation)
 */
class VocalBlendEngine(
    private val sampleRate: Float,
    private val isReverbBus: Boolean
) {
    private val sr = sampleRate.coerceAtLeast(8000f).toDouble()

    // Abbey Road HPF + LPF (2nd-order Butterworth stereo pairs)
    private val hpfL = DoubleBiquad(); private val hpfR = DoubleBiquad()
    private val lpfL = DoubleBiquad(); private val lpfR = DoubleBiquad()

    // Split-band sibilance detector (5.2 kHz HPF + 9.5 kHz LPF on mono sidechain)
    private val dsHpf = DoubleBiquad()
    private val dsLpf = DoubleBiquad()
    private val dsBellL = DoubleBiquad(); private val dsBellR = DoubleBiquad()

    // Optional BPM-synced pre-delay ring buffer (max 160 ms)
    private val maxPreDelaySamples = ((sr * 0.165).toInt()).coerceAtLeast(1024)
    private val preBufL = if (isReverbBus) FloatArray(maxPreDelaySamples) else FloatArray(0)
    private val preBufR = if (isReverbBus) FloatArray(maxPreDelaySamples) else FloatArray(0)
    private var preWrite = 0
    private var smoothPreDelaySamples = 0f

    // Optical ducking & de-ess state
    private var dsEnv = 0.0
    private var dsGain = 1.0
    private var duckEnv = 0.0
    private var duckGain = 1.0
    private val duckBuf = FloatArray(2048)

    // Cached filter params to skip redundant biquad updates
    private var lastHpfHz = -1f
    private var lastLpfHz = -1f
    private var lastDsCutDb = 99f

    var lastDuckDb: Float = 0f; private set
    var lastDeEssDb: Float = 0f; private set

    init {
        dsHpf.setHighPass(5000.0, sr, 0.7071)
        dsLpf.setLowPass(9500.0, sr, 0.7071)
        dsBellL.setPeaking(6600.0, 0.0, 1.4, sr)
        dsBellR.setPeaking(6600.0, 0.0, 1.4, sr)
    }

    fun reset() {
        hpfL.reset(); hpfR.reset()
        lpfL.reset(); lpfR.reset()
        dsHpf.reset(); dsLpf.reset()
        dsBellL.reset(); dsBellR.reset()
        if (preBufL.isNotEmpty()) {
            preBufL.fill(0f)
            preBufR.fill(0f)
        }
        preWrite = 0
        dsEnv = 0.0; dsGain = 1.0
        duckEnv = 0.0; duckGain = 1.0
        lastDuckDb = 0f; lastDeEssDb = 0f
    }

    private fun ensureToneCoeffs(hpfHz: Float, lpfHz: Float) {
        if (kotlin.math.abs(hpfHz - lastHpfHz) >= 2f) {
            lastHpfHz = hpfHz
            hpfL.setHighPass(hpfHz.coerceIn(60f, 1200f).toDouble(), sr, 0.7071)
            hpfR.setHighPass(hpfHz.coerceIn(60f, 1200f).toDouble(), sr, 0.7071)
        }
        if (kotlin.math.abs(lpfHz - lastLpfHz) >= 25f) {
            lastLpfHz = lpfHz
            val maxNyq = (sr * 0.46).toFloat()
            lpfL.setLowPass(lpfHz.coerceIn(1800f, maxNyq).toDouble(), sr, 0.7071)
            lpfR.setLowPass(lpfHz.coerceIn(1800f, maxNyq).toDouble(), sr, 0.7071)
        }
    }

    private inline fun fastTanh(x: Float): Float {
        if (x > 3f) return 1f
        if (x < -3f) return -1f
        val x2 = x * x
        return x * (27f + x2) / (27f + 9f * x2)
    }

    /**
     * Conditions the send buffer BEFORE entering the Reverb/Delay processor
     * and records the silky optical ducking envelope into [duckBuf].
     */
    fun processSendPre(
        left: FloatArray,
        right: FloatArray,
        count: Int,
        enabled: Boolean,
        blendAmount: Float,
        preset: VocalBlendPreset,
        deEssEnabled: Boolean,
        tempoPreDelayEnabled: Boolean,
        duckEnabled: Boolean,
        duckDepthDb: Float,
        duckReleaseMs: Float,
        bpm: Float
    ) {
        val n = count.coerceIn(0, duckBuf.size)
        if (n == 0) return

        val amt = blendAmount.coerceIn(0f, 1f)
        val effDuckDepth = if (duckEnabled) {
            val base = max(duckDepthDb.coerceIn(0f, 10f), if (enabled) preset.duckDepthDb * amt else 0f)
            base.coerceIn(0f, 9f).toDouble()
        } else 0.0

        val effDuckRelMs = if (enabled) {
            // Blend user's release with preset optical curve
            val targetRel = preset.duckReleaseMs * 0.65f + duckReleaseMs * 0.35f
            targetRel.coerceIn(80f, 850f).toDouble()
        } else {
            duckReleaseMs.coerceIn(60f, 900f).toDouble()
        }

        // Smooth sample-rate-calibrated optical attack/release (zero pumping!)
        val dAtt = exp(-1.0 / (0.022 * sr))
        val dRel = exp(-1.0 / (effDuckRelMs * 0.001 * sr))
        val dGainSmooth = 1.0 - exp(-1.0 / (0.014 * sr))

        val dsAtt = exp(-1.0 / (0.003 * sr))
        val dsRel = exp(-1.0 / (0.065 * sr))

        if (enabled && amt > 0.01f) {
            // Scale Abbey Road EQ from gentle (amt -> 0) to full preset contour (amt -> 1)
            val hpf = 60f + (preset.hpfHz - 60f) * amt
            val lpf = 16000f + (preset.lpfHz - 16000f) * amt
            ensureToneCoeffs(hpf, lpf)
        }

        val targetPreSamples = if (isReverbBus && enabled && tempoPreDelayEnabled && amt > 0.01f) {
            val beatMs = 60000f / bpm.coerceIn(50f, 220f)
            val divMs = (beatMs * preset.preDelayNoteDiv * amt).coerceIn(0f, 140f)
            (divMs * 0.001f * sr.toFloat()).coerceIn(0f, (maxPreDelaySamples - 4).toFloat())
        } else 0f

        var minDuckGain = 1.0
        var maxDsCutDb = 0.0

        // Compute dynamic sibilance cut once per block for smooth high-shelf bell without zippering
        if (enabled && deEssEnabled && amt > 0.01f) {
            var sibEnergy = 0.0
            for (i in 0 until n) {
                val mono = 0.5 * (left[i].toDouble() + right[i].toDouble())
                val sib = dsLpf.process(dsHpf.process(mono))
                val a = abs(sib)
                dsEnv = if (a > dsEnv) dsAtt * dsEnv + (1.0 - dsAtt) * a else dsRel * dsEnv + (1.0 - dsRel) * a
                if (dsEnv > sibEnergy) sibEnergy = dsEnv
            }
            val sibDb = 20.0 * log10(max(sibEnergy, 1e-5))
            val rawCut = max(0.0, (sibDb + 34.0) * 0.55)
            val targetCut = min(preset.deEssDepthDb.toDouble() * amt, rawCut)
            val targetGain = DspEngine.dbToLinear(-targetCut.toFloat()).toDouble()
            dsGain += (targetGain - dsGain) * 0.35
            val smoothCutDb = (20.0 * log10(max(dsGain, 0.1))).toFloat().coerceIn(-12f, 0f)
            maxDsCutDb = -smoothCutDb.toDouble()
            if (kotlin.math.abs(smoothCutDb - lastDsCutDb) >= 0.25f) {
                lastDsCutDb = smoothCutDb
                dsBellL.setPeaking(6600.0, smoothCutDb.toDouble(), 1.3, sr)
                dsBellR.setPeaking(6600.0, smoothCutDb.toDouble(), 1.3, sr)
            }
        } else if (lastDsCutDb != 0f) {
            dsEnv = 0.0
            dsGain = 1.0
            lastDsCutDb = 0f
            dsBellL.setPeaking(6600.0, 0.0, 1.3, sr)
            dsBellR.setPeaking(6600.0, 0.0, 1.3, sr)
        }

        val useTone = enabled && amt > 0.01f
        val useDs = useTone && deEssEnabled && lastDsCutDb < -0.15f
        val usePreDelay = isReverbBus && preBufL.isNotEmpty() && (targetPreSamples > 1f || smoothPreDelaySamples > 1f)

        for (i in 0 until n) {
            var sL = left[i]
            var sR = right[i]

            // 1. Capture dry vocal ducking envelope BEFORE conditioning/pre-delay
            if (effDuckDepth > 0.05) {
                val pk = max(abs(sL), abs(sR)).toDouble()
                duckEnv = if (pk > duckEnv) dAtt * duckEnv + (1.0 - dAtt) * pk else dRel * duckEnv + (1.0 - dRel) * pk
                val overDb = 20.0 * log10(max(duckEnv, 1e-5)) + 29.0
                val softKnee = if (overDb > 0.0) min(effDuckDepth, overDb * 0.44) else 0.0
                val tg = DspEngine.dbToLinear(-softKnee.toFloat()).toDouble()
                duckGain += (tg - duckGain) * dGainSmooth
                if (duckGain < minDuckGain) minDuckGain = duckGain
                duckBuf[i] = duckGain.toFloat()
            } else {
                duckGain = 1.0
                duckBuf[i] = 1f
            }

            // 2. Abbey Road Send EQ (clean mud + harsh digital hiss)
            if (useTone) {
                var dL = lpfL.process(hpfL.process(sL.toDouble()))
                var dR = lpfR.process(hpfR.process(sR.toDouble()))
                // 3. Auto De-Essed Send
                if (useDs) {
                    dL = dsBellL.process(dL)
                    dR = dsBellR.process(dR)
                }
                sL = dL.toFloat()
                sR = dR.toFloat()
            }

            // 4. Smooth BPM-synced Pre-Delay (Reverb bus only)
            if (usePreDelay) {
                smoothPreDelaySamples += (targetPreSamples - smoothPreDelaySamples) * 0.002f
                val d = smoothPreDelaySamples.toInt().coerceIn(0, maxPreDelaySamples - 2)
                preBufL[preWrite] = sL
                preBufR[preWrite] = sR
                var rd = preWrite - d
                if (rd < 0) rd += maxPreDelaySamples
                sL = preBufL[rd]
                sR = preBufR[rd]
                preWrite++
                if (preWrite >= maxPreDelaySamples) preWrite = 0
            }

            left[i] = if (sL.isFinite()) sL else 0f
            right[i] = if (sR.isFinite()) sR else 0f
        }

        lastDuckDb = if (effDuckDepth > 0.05) {
            (20.0 * log10(max(minDuckGain, 1e-3))).toFloat().coerceAtMost(0f)
        } else 0f
        lastDeEssDb = maxDsCutDb.toFloat()
    }

    /**
     * Blends the wet Reverb/Delay return into [mixL]/[mixR] using:
     * - Smooth Optical Ducking & Bloom (`duckBuf`)
     * - 3D Mid/Side Pocket (dips Center slightly, widens Sides so vocal pops forward!)
     * - Subtle Analog Glue warmth
     */
    fun processReturnBlend(
        wetL: FloatArray,
        wetR: FloatArray,
        mixL: FloatArray,
        mixR: FloatArray,
        count: Int,
        returnGain: Float,
        enabled: Boolean,
        blendAmount: Float,
        preset: VocalBlendPreset,
        pocket3dEnabled: Boolean
    ) {
        val n = count.coerceIn(0, duckBuf.size)
        if (n == 0 || returnGain <= 0.001f) return

        val amt = if (enabled) blendAmount.coerceIn(0f, 1f) else 0f
        val midGain = if (enabled && pocket3dEnabled && amt > 0.01f) {
            DspEngine.dbToLinear(preset.midPocketDb * amt)
        } else 1f
        val sideGain = if (enabled && pocket3dEnabled && amt > 0.01f) {
            1f + (preset.sideWidthBoost - 1f) * amt
        } else 1f
        val warmth = if (enabled && amt > 0.01f) preset.tapeWarmth * amt else 0f

        for (i in 0 until n) {
            var wl = wetL[i]
            var wr = wetR[i]

            // 3D Mid/Side pocket matrix
            if (midGain != 1f || sideGain != 1f) {
                val mid = (wl + wr) * 0.5f * midGain
                val side = (wl - wr) * 0.5f * sideGain
                wl = mid + side
                wr = mid - side
            }

            // Subtle analog glue warmth on wet tail
            if (warmth > 0.01f) {
                val drv = 1f + warmth * 0.85f
                wl = wl * (1f - warmth * 0.35f) + fastTanh(wl * drv) * (warmth * 0.35f)
                wr = wr * (1f - warmth * 0.35f) + fastTanh(wr * drv) * (warmth * 0.35f)
            }

            val g = returnGain * duckBuf[i]
            mixL[i] += if (wl.isFinite()) wl * g else 0f
            mixR[i] += if (wr.isFinite()) wr * g else 0f
        }
    }
}
