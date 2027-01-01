package com.example.audio

/**
 * Safe Kotlin JNI bridge to all 7 V2 Native C++17 DSP engines compiled inside libkobir_audio.so.
 * Automatically falls back to the Kotlin engines in JVM unit tests when native libs aren't loaded.
 */
object KobirV2NativeBridge {
    val isNativeAvailable: Boolean = runCatching {
        System.loadLibrary("kobir_audio")
        true
    }.getOrDefault(false)

    // Create / Destroy
    external fun createProDs(sr: Double): Long
    external fun destroyProDs(handle: Long)
    external fun createClarityAi(sr: Double): Long
    external fun destroyClarityAi(handle: Long)
    external fun createTubeCl1b(sr: Double): Long
    external fun destroyTubeCl1b(handle: Long)
    external fun createFreshAir(sr: Double): Long
    external fun destroyFreshAir(handle: Long)
    external fun createVintageVerb(sr: Double): Long
    external fun destroyVintageVerb(handle: Long)
    external fun createHDelay(sr: Double): Long
    external fun destroyHDelay(handle: Long)
    external fun createMasterLevel(sr: Double): Long
    external fun destroyMasterLevel(handle: Long)

    // Sample Rate / Reset
    external fun setSrProDs(handle: Long, sr: Double)
    external fun setSrClarityAi(handle: Long, sr: Double)
    external fun resetClarityAi(handle: Long)
    external fun setSrTubeCl1b(handle: Long, sr: Double)
    external fun setSrFreshAir(handle: Long, sr: Double)
    external fun setSrVintageVerb(handle: Long, sr: Double)
    external fun setSrHDelay(handle: Long, sr: Double)
    external fun setSrMasterLevel(handle: Long, sr: Double)
    external fun resetMasterLevel(handle: Long)

    // Process Blocks
    external fun processProDs(
        handle: Long, l: FloatArray, r: FloatArray, count: Int,
        threshDb: Float, rangeDb: Float, hpHz: Float, lpHz: Float,
        singleVocal: Boolean, splitBand: Boolean, channelMode: Int, link: Float,
        lookaheadMs: Float, oversampling: Int, inDb: Float, outDb: Float,
        audition: Boolean, bypass: Boolean, outTel: FloatArray
    ): Float

    external fun processClarityAi(
        handle: Long, l: FloatArray, r: FloatArray, count: Int,
        amount: Float, model: Int, doubleMode: Boolean, width: Float,
        auditionOrig: Boolean, bypass: Boolean, outTel: FloatArray
    ): Float

    external fun processTubeCl1b(
        handle: Long, l: FloatArray, r: FloatArray, count: Int,
        inGainDb: Float, makeupGainDb: Float, outGainDb: Float, ratio: Float,
        threshDb: Float, attMs: Float, relSec: Float, arMode: Int,
        scHpHz: Float, scListen: Boolean, midSide: Boolean, link: Float, mix: Float,
        drive: Float, even: Float, odd: Float, analogNoise: Float,
        satBypass: Boolean, bypass: Boolean, outTel: FloatArray
    ): Float

    external fun processFreshAir(
        handle: Long, l: FloatArray, r: FloatArray, count: Int,
        inGainDb: Float, midAir: Float, highAir: Float, trimDb: Float,
        harmOn: Boolean, harmAmt: Float, midSide: Boolean, mix: Float,
        bypass: Boolean, outTel: FloatArray
    )

    external fun processVintageVerb(
        handle: Long, l: FloatArray, r: FloatArray, count: Int,
        mixPct: Float, preMs: Float, decaySec: Float, sizePct: Float,
        attackPct: Float, earlyDiffPct: Float, lateDiffPct: Float,
        modRateHz: Float, modDepthPct: Float, highFreqHz: Float, highShelfDb: Float,
        bassFreqHz: Float, bassMult: Float, lowCutHz: Float, highCutHz: Float,
        preEq: Boolean, widthPct: Float, colorMode: Int, colorBwHz: Float,
        algoSizeScale: Float, algoModScale: Float, algoDampBias: Float,
        algoChaos: Float, algoEarlyMix: Float, isNonlinear: Boolean, isDirty: Boolean,
        bypass: Boolean
    )

    external fun processHDelay(
        handle: Long, l: FloatArray, r: FloatArray, count: Int,
        targetMs: Float, fbPct: Float, stereoMode: Int,
        modDepthPct: Float, modRateKnob: Float, hpHz: Float, lpHz: Float,
        lofi: Boolean, analogMode: Int, duckPct: Float, freeze: Boolean,
        mixPct: Float, outDb: Float, bypass: Boolean, outTel: FloatArray
    )

    external fun processMasterLevel(
        handle: Long, l: FloatArray, r: FloatArray, count: Int,
        inTrimDb: Float, gainAppliedDb: Float, ceilingDbtp: Float,
        edgeRoundPct: Float, ditherBits: Int, osFactor: Int,
        extMomentary: Boolean, bypass: Boolean, outTel: FloatArray
    ): Float
}
