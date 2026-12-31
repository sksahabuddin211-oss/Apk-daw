package com.example.audio

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.tanh

/**
 * Real-time, zero-allocation, denormal-flushed DSP engines for the 6 Pro Vocal Cleanup & Shaping plugins:
 * 1. KS De-Reverb (transient-protected dual-envelope room tail suppressor)
 * 2. KS De-Hum (6-harmonic 50/60 Hz mains notch bank + sub-rumble HPF)
 * 3. KS De-Click & Pop (slew-rate mouth click repair + dynamic plosive tamer)
 * 4. KS Breath Control (spectral air-vs-voiced breath attenuator)
 * 5. KS Vocal Rider (noise-gated RMS auto-leveling gain rider)
 * 6. KS Formant & Harmony (dual-head Hann granular vocal character / harmony shifter)
 */
internal class KsVocalCleanupState(val type: DawPluginType, private val sr: Float) {
    private fun flushDenorm(x: Float): Float = if (abs(x) < 1e-20f) 0f else x
    private fun safeFinite(x: Float): Float = if (x.isFinite()) x.coerceIn(-1.15f, 1.15f) else 0f

    // --- 1. De-Reverb state ---
    private var revFastEnv = 0f
    private var revSlowEnv = 0f
    private var revGainSmooth = 1f
    private val revHpL = Biquad.highPass(110f, sr, 0.707f)
    private val revHpR = Biquad.highPass(110f, sr, 0.707f)

    // --- 2. De-Hum 6-harmonic notch bank ---
    private var lastHumBase = -1f
    private var lastHumQ = -1f
    private val humNotchL = Array(6) { Biquad.notch(50f * (it + 1), sr, 18f) }
    private val humNotchR = Array(6) { Biquad.notch(50f * (it + 1), sr, 18f) }
    private val humHpL = Biquad.highPass(60f, sr, 0.707f)
    private val humHpR = Biquad.highPass(60f, sr, 0.707f)

    // --- 3. De-Click & Plosive guard ---
    private var prevL = 0f
    private var prevR = 0f
    private var prev2L = 0f
    private var prev2R = 0f
    private val plosiveLpL = Biquad.lowPass(145f, sr, 0.707f)
    private val plosiveLpR = Biquad.lowPass(145f, sr, 0.707f)
    private var plosiveEnv = 0f
    private var plosiveGain = 1f

    // --- 4. Breath Control state ---
    private val brthLowL = Biquad.lowPass(900f, sr, 0.707f)
    private val brthHiL = Biquad.highPass(2400f, sr, 0.707f)
    private var brthLowEnv = 0f
    private var brthHiEnv = 0f
    private var brthGain = 1f

    // --- 5. Vocal Rider state ---
    private var riderRmsSq = 0.0
    private var riderGainSmooth = 1f

    // --- 6. Formant & Harmony granular shifter ---
    private val grainBufSize = if (type == DawPluginType.KS_FORMANT) (sr * 0.14f).toInt().coerceAtLeast(2048) else 0
    private val grainL = FloatArray(grainBufSize)
    private val grainR = FloatArray(grainBufSize)
    private var grainWrite = 0
    private var grainPhase = 0f
    private val frmntTiltL = Biquad.peaking(1600f, 0f, 0.9f, sr)
    private val frmntTiltR = Biquad.peaking(1600f, 0f, 0.9f, sr)
    private var lastTiltDb = 999f

    fun processBlock(l: FloatArray, r: FloatArray, count: Int, p: DawFxPlugin): Float {
        return when (type) {
            DawPluginType.KS_DEREVERB -> processDeReverb(l, r, count, p)
            DawPluginType.KS_DEHUM -> processDeHum(l, r, count, p)
            DawPluginType.KS_DECLICK -> processDeClick(l, r, count, p)
            DawPluginType.KS_BREATH -> processBreathControl(l, r, count, p)
            DawPluginType.KS_VOCAL_RIDER -> processVocalRider(l, r, count, p)
            DawPluginType.KS_FORMANT -> processFormantShift(l, r, count, p)
            else -> 0f
        }
    }

    /**
     * 1. Transient-protected De-Reverb:
     * Protects consonant attacks while cleanly attenuating trailing diffuse room decay tails.
     * ksParamA = Reduction (0..1), ksParamB = Tail Sensitivity (0..1), ksParamC = Artifact Smooth (0..1), ksParamD = Mix (0..1)
     */
    private fun processDeReverb(l: FloatArray, r: FloatArray, n: Int, p: DawFxPlugin): Float {
        val reduction = p.ksParamA.coerceIn(0f, 1f)
        val sensitivity = 0.25f + p.ksParamB.coerceIn(0f, 1f) * 1.15f
        val smoothMs = 18f + p.ksParamC.coerceIn(0f, 1f) * 95f
        val mix = p.ksParamD.coerceIn(0f, 1f)
        val minGain = DspEngine.dbToLinear(-22f * reduction)

        val fastAtt = exp(-1f / (0.0025f * sr))
        val fastRel = exp(-1f / (0.032f * sr))
        val slowAtt = exp(-1f / (0.045f * sr))
        val slowRel = exp(-1f / (0.340f * sr))
        val gainAlpha = 1f - exp(-1f / (smoothMs * 0.001f * sr))

        var worstGr = 0f
        for (i in 0 until n) {
            val dryL = l[i]
            val dryR = r[i]
            val detL = if (p.ksFlag) flushDenorm(revHpL.process(dryL)) else dryL
            val detR = if (p.ksFlag) flushDenorm(revHpR.process(dryR)) else dryR
            val pk = max(abs(detL), abs(detR))

            revFastEnv = flushDenorm(if (pk > revFastEnv) fastAtt * revFastEnv + (1f - fastAtt) * pk else fastRel * revFastEnv + (1f - fastRel) * pk)
            revSlowEnv = flushDenorm(if (pk > revSlowEnv) slowAtt * revSlowEnv + (1f - slowAtt) * pk else slowRel * revSlowEnv + (1f - slowRel) * pk)

            val ratio = revFastEnv / max(revSlowEnv, 1e-4f)
            // When fast energy drops clearly below trailing room decay, attenuate the tail
            val targetGain = if (ratio < sensitivity && revSlowEnv > 0.0015f) {
                val frac = (ratio / sensitivity).coerceIn(0f, 1f)
                val shaped = frac.pow(1.4f + reduction * 1.8f)
                max(shaped, minGain)
            } else {
                1f
            }
            revGainSmooth += (targetGain - revGainSmooth) * gainAlpha
            val grDb = 20f * log10(max(revGainSmooth, 1e-3f))
            if (grDb < worstGr) worstGr = grDb

            val wetL = dryL * revGainSmooth
            val wetR = dryR * revGainSmooth
            l[i] = safeFinite(dryL * (1f - mix) + wetL * mix)
            r[i] = safeFinite(dryR * (1f - mix) + wetR * mix)
        }
        return worstGr
    }

    /**
     * 2. Precision 6-Harmonic De-Hum:
     * Notches 50 Hz (or 60 Hz) fundamental + 5 harmonics with optional rumble HPF.
     * ksMode: 0 = 50 Hz, 1 = 60 Hz. ksParamA = Q/Tightness, ksParamB = Depth/Mix, ksFlag = 75Hz HPF on.
     */
    private fun processDeHum(l: FloatArray, r: FloatArray, n: Int, p: DawFxPlugin): Float {
        val baseHz = if (p.ksMode == 1) 60f else 50f
        val q = 6f + p.ksParamA.coerceIn(0f, 1f) * 24f
        val mix = p.ksParamB.coerceIn(0f, 1f)
        val useHpf = p.ksFlag

        if (abs(baseHz - lastHumBase) > 0.5f || abs(q - lastHumQ) > 0.35f) {
            for (h in 0 until 6) {
                val hz = baseHz * (h + 1)
                val c = Biquad.notch(hz, sr, q + h * 1.5f)
                humNotchL[h].copyCoefficientsFrom(c)
                humNotchR[h].copyCoefficientsFrom(c)
            }
            lastHumBase = baseHz
            lastHumQ = q
        }

        var removedEnergy = 0f
        var inEnergy = 0f
        for (i in 0 until n) {
            val dryL = l[i]
            val dryR = r[i]
            var wl = dryL
            var wr = dryR
            if (useHpf) {
                wl = flushDenorm(humHpL.process(wl))
                wr = flushDenorm(humHpR.process(wr))
            }
            for (h in 0 until 6) {
                wl = flushDenorm(humNotchL[h].process(wl))
                wr = flushDenorm(humNotchR[h].process(wr))
            }
            val diff = max(abs(dryL - wl), abs(dryR - wr))
            removedEnergy += diff
            inEnergy += max(abs(dryL), abs(dryR))
            l[i] = safeFinite(dryL * (1f - mix) + wl * mix)
            r[i] = safeFinite(dryR * (1f - mix) + wr * mix)
        }
        val ratio = (removedEnergy / max(inEnergy, 1e-4f)).coerceIn(0f, 1f)
        return -(ratio * mix * 18f)
    }

    /**
     * 3. De-Click & Plosive Guard:
     * Detects micro-clicks via second-derivative spike rejection and smoothly tames /p/ /b/ low-end pops.
     * ksParamA = Click Sensitivity (0..1), ksParamB = Plosive Guard (0..1), ksParamC = Mix (0..1)
     */
    private fun processDeClick(l: FloatArray, r: FloatArray, n: Int, p: DawFxPlugin): Float {
        val clickSens = p.ksParamA.coerceIn(0f, 1f)
        val plosiveAmt = p.ksParamB.coerceIn(0f, 1f)
        val mix = p.ksParamC.coerceIn(0f, 1f)
        val spikeThresh = 0.45f - clickSens * 0.34f
        val popThresh = 0.42f - plosiveAmt * 0.28f
        val popRel = exp(-1f / (0.065f * sr))

        var worstGr = 0f
        var clicksHit = 0
        for (i in 0 until n) {
            val dryL = l[i]
            val dryR = r[i]
            var wl = dryL
            var wr = dryR

            // Second-derivative spike interpolation (removes sharp mouth clicks & digital ticks)
            val d2L = abs(dryL - 2f * prevL + prev2L)
            val d2R = abs(dryR - 2f * prevR + prev2R)
            if (clickSens > 0.05f && d2L > spikeThresh && abs(dryL) > 0.06f) {
                wl = (prevL + prev2L) * 0.5f
                clicksHit++
            }
            if (clickSens > 0.05f && d2R > spikeThresh && abs(dryR) > 0.06f) {
                wr = (prevR + prev2R) * 0.5f
                clicksHit++
            }
            prev2L = prevL; prevL = wl
            prev2R = prevR; prevR = wr

            // Dynamic low-end plosive shelf (tames booming <145 Hz breath blasts on P/B consonants)
            if (plosiveAmt > 0.05f) {
                val lowL = flushDenorm(plosiveLpL.process(wl))
                val lowR = flushDenorm(plosiveLpR.process(wr))
                val lowPk = max(abs(lowL), abs(lowR))
                plosiveEnv = flushDenorm(if (lowPk > plosiveEnv) lowPk else plosiveEnv * popRel + lowPk * (1f - popRel))
                val over = (plosiveEnv - popThresh).coerceAtLeast(0f)
                val targetG = (1f - over * (1.8f + plosiveAmt * 1.4f)).coerceIn(0.22f, 1f)
                plosiveGain += (targetG - plosiveGain) * 0.2f
                val attenLow = 1f - plosiveGain
                wl -= lowL * attenLow * plosiveAmt
                wr -= lowR * attenLow * plosiveAmt
                val popDb = 20f * log10(max(plosiveGain, 1e-3f))
                if (popDb < worstGr) worstGr = popDb
            }
            l[i] = safeFinite(dryL * (1f - mix) + wl * mix)
            r[i] = safeFinite(dryR * (1f - mix) + wr * mix)
        }
        return if (clicksHit > 0) minOf(worstGr, -4f) else worstGr
    }

    /**
     * 4. Breath Control:
     * Distinguishes unvoiced breaths (high air energy > 2.4kHz, low voiced energy < 900Hz, moderate level)
     * and smoothly attenuates them without clamping sung vowels or crisp lyrics.
     * ksParamA = Reduction Depth (0..1), ksParamB = Sensitivity (0..1), ksParamC = Release Smooth (0..1), ksFlag = Listen breaths
     */
    private fun processBreathControl(l: FloatArray, r: FloatArray, n: Int, p: DawFxPlugin): Float {
        val depthDb = 3f + p.ksParamA.coerceIn(0f, 1f) * 21f
        val sens = 0.7f + p.ksParamB.coerceIn(0f, 1f) * 1.8f
        val relMs = 55f + p.ksParamC.coerceIn(0f, 1f) * 180f
        val listenOnly = p.ksFlag
        val minGain = DspEngine.dbToLinear(-depthDb)

        val envAtt = exp(-1f / (0.008f * sr))
        val envRel = exp(-1f / (0.070f * sr))
        val gainAlpha = 1f - exp(-1f / (relMs * 0.001f * sr))

        var worstGr = 0f
        for (i in 0 until n) {
            val dryL = l[i]
            val dryR = r[i]
            val mono = 0.5f * (dryL + dryR)
            val lo = abs(flushDenorm(brthLowL.process(mono)))
            val hi = abs(flushDenorm(brthHiL.process(mono)))

            brthLowEnv = flushDenorm(if (lo > brthLowEnv) envAtt * brthLowEnv + (1f - envAtt) * lo else envRel * brthLowEnv + (1f - envRel) * lo)
            brthHiEnv = flushDenorm(if (hi > brthHiEnv) envAtt * brthHiEnv + (1f - envAtt) * hi else envRel * brthHiEnv + (1f - envRel) * hi)

            val total = brthLowEnv + brthHiEnv
            // Breath signature: audible (> -52dB), not loud belted vocal (< -12dB), high-to-low ratio strongly air-dominated
            val isBreath = total in 0.0025f..0.28f && brthHiEnv > brthLowEnv * (1.8f / sens)
            val targetG = if (isBreath) minGain else 1f
            brthGain += (targetG - brthGain) * (if (isBreath) 0.14f else gainAlpha)
            val grDb = 20f * log10(max(brthGain, 1e-3f))
            if (grDb < worstGr) worstGr = grDb

            if (listenOnly) {
                val removed = (1f - brthGain)
                l[i] = safeFinite(dryL * removed * 1.8f)
                r[i] = safeFinite(dryR * removed * 1.8f)
            } else {
                l[i] = safeFinite(dryL * brthGain)
                r[i] = safeFinite(dryR * brthGain)
            }
        }
        return worstGr
    }

    /**
     * 5. Vocal Rider (Auto Leveler):
     * Waves-style automatic vocal fader riding RMS smoothly toward a target loudness inside a gated window.
     * ksParamA = Target (-30..-6 dBFS), ksParamB = Range (0..12 dB), ksParamC = Speed (0..1), ksParamD = Noise Gate Hold (-60..-32 dBFS)
     */
    private fun processVocalRider(l: FloatArray, r: FloatArray, n: Int, p: DawFxPlugin): Float {
        val targetDb = -30f + p.ksParamA.coerceIn(0f, 1f) * 24f
        val rangeDb = 2f + p.ksParamB.coerceIn(0f, 1f) * 10f
        val speedMs = 260f - p.ksParamC.coerceIn(0f, 1f) * 200f
        val floorDb = -60f + p.ksParamD.coerceIn(0f, 1f) * 28f

        val rmsAlpha = 1.0 - exp(-1.0 / (0.14 * sr))
        val gainAlpha = 1f - exp(-1f / (speedMs * 0.001f * sr))

        var lastDeltaDb = 0f
        for (i in 0 until n) {
            val dryL = l[i]
            val dryR = r[i]
            val sq = 0.5 * (dryL * dryL + dryR * dryR)
            riderRmsSq = rmsAlpha * sq + (1.0 - rmsAlpha) * riderRmsSq
            if (riderRmsSq < 1e-18) riderRmsSq = 0.0

            val rmsDb = (10.0 * log10(max(riderRmsSq, 1e-7))).toFloat()
            val desiredGainDb = if (rmsDb > floorDb) {
                (targetDb - rmsDb).coerceIn(-rangeDb, rangeDb)
            } else {
                0f // Freeze gently toward unity in silence so room noise is never pumped up
            }
            val targetG = DspEngine.dbToLinear(desiredGainDb)
            riderGainSmooth += (targetG - riderGainSmooth) * gainAlpha
            lastDeltaDb = 20f * log10(max(riderGainSmooth, 1e-3f))
            l[i] = safeFinite(dryL * riderGainSmooth)
            r[i] = safeFinite(dryR * riderGainSmooth)
        }
        return lastDeltaDb.coerceIn(-12f, 12f)
    }

    /**
     * 6. Formant & Harmony Shifter:
     * Dual-head Hann-windowed granular pitch/harmony generator blended with vocal formant tilt EQ.
     * ksMode: 0 = Deep Formant, 1 = Bright Formant, 2 = -12 st Sub, 3 = +4 st 3rd, 4 = +7 st 5th, 5 = +12 st Air
     * ksParamA = Formant Tilt (-1..+1), ksParamB = Mix (0..1), ksParamC = Fine Detune, ksParamD = Spread
     */
    private fun processFormantShift(l: FloatArray, r: FloatArray, n: Int, p: DawFxPlugin): Float {
        if (grainBufSize <= 0) return 0f
        val semitones = when (p.ksMode) {
            0 -> -4f
            1 -> 3f
            2 -> -12f
            3 -> 4f
            4 -> 7f
            else -> 12f
        } + (p.ksParamC - 0.5f) * 2.0f
        val ratio = 2.0.pow(semitones / 12.0).toFloat()
        val mix = p.ksParamB.coerceIn(0f, 1f)
        val tiltDb = (p.ksParamA - 0.5f) * 10f
        val windowLen = (sr * 0.042f).coerceIn(512f, grainBufSize * 0.45f)
        val spread = p.ksParamD.coerceIn(0f, 1f)

        if (abs(tiltDb - lastTiltDb) > 0.3f) {
            val tiltHz = if (tiltDb < 0f) 750f else 2400f
            frmntTiltL.setPeaking(tiltHz, tiltDb, 0.85f, sr)
            frmntTiltR.setPeaking(tiltHz, tiltDb, 0.85f, sr)
            lastTiltDb = tiltDb
        }

        val phaseInc = (1f - ratio) / windowLen
        for (i in 0 until n) {
            val dryL = l[i]
            val dryR = r[i]
            grainL[grainWrite] = dryL
            grainR[grainWrite] = dryR

            val pA = grainPhase
            val pB = (grainPhase + 0.5f) - (grainPhase + 0.5f).toInt()
            val dA = pA * windowLen
            val dB = pB * windowLen
            val wA = (0.5f * (1f - cos(2f * PI.toFloat() * pA)))
            val wB = (0.5f * (1f - cos(2f * PI.toFloat() * pB)))

            val hL = readGrain(grainL, dA) * wA + readGrain(grainL, dB) * wB
            val hR = readGrain(grainR, dA + spread * 140f) * wA + readGrain(grainR, dB + spread * 140f) * wB

            val shapedL = flushDenorm(frmntTiltL.process(hL))
            val shapedR = flushDenorm(frmntTiltR.process(hR))

            l[i] = safeFinite(dryL * (1f - mix) + shapedL * mix)
            r[i] = safeFinite(dryR * (1f - mix) + shapedR * mix)

            grainWrite = (grainWrite + 1) % grainBufSize
            grainPhase += phaseInc
            if (grainPhase >= 1f) grainPhase -= 1f
            if (grainPhase < 0f) grainPhase += 1f
        }
        return 0f
    }

    private fun readGrain(buf: FloatArray, delaySmp: Float): Float {
        var pos = grainWrite - delaySmp
        while (pos < 0f) pos += grainBufSize
        while (pos >= grainBufSize) pos -= grainBufSize
        val i0 = pos.toInt()
        val i1 = (i0 + 1) % grainBufSize
        val f = pos - i0
        return buf[i0] + (buf[i1] - buf[i0]) * f
    }
}
