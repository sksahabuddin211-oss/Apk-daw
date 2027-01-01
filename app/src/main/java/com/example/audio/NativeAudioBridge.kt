package com.example.audio

import kotlin.math.roundToInt

/**
 * Snapshot of live Android NDK / AAudio engine telemetry.
 */
data class NativeAudioStatus(
    val nativeLoaded: Boolean = false,
    val aaudioActive: Boolean = false,
    val sampleRate: Int = 48000,
    val framesPerBurst: Int = 0,
    val bufferFrames: Int = 0,
    val xrunCount: Int = 0,
    val isExclusive: Boolean = false,
    val isLowLatency: Boolean = false,
    val bufferedFrames: Int = 0
) {
    val latencyMs: Int
        get() = if (sampleRate > 0 && bufferFrames > 0) {
            ((bufferFrames * 1000f) / sampleRate).roundToInt()
        } else 0

    val badgeLabel: String
        get() = when {
            aaudioActive && isExclusive -> "NDK AAudio EX • ${latencyMs}ms"
            aaudioActive && isLowLatency -> "NDK AAudio LL • ${latencyMs}ms"
            aaudioActive -> "NDK AAudio • ${latencyMs}ms"
            nativeLoaded -> "NDK READY"
            else -> "JVM AUDIO"
        }
}

/**
 * Safe Kotlin JNI Bridge to libkobir_audio.so (C++17 + AAudio + Lock-Free SPSC Ring Buffer).
 * Automatically falls back cleanly inside unit tests, API 24-25 devices, or if AAudio is unavailable.
 */
object NativeAudioBridge {
    val isLoaded: Boolean = runCatching {
        System.loadLibrary("kobir_audio")
        true
    }.getOrDefault(false)

    val isAAudioSupported: Boolean
        get() = if (isLoaded) runCatching { nativeIsAAudioSupported() }.getOrDefault(false) else false

    fun startAAudio(sampleRate: Int, latencyMode: DawLatencyMode): Boolean {
        if (!isLoaded) return false
        val modeId = when (latencyMode) {
            DawLatencyMode.ZERO_LIVE -> 0
            DawLatencyMode.ULTRA_LOW -> 1
            DawLatencyMode.BALANCED -> 2
            DawLatencyMode.SAFE -> 3
        }
        return runCatching { nativeStart(sampleRate, modeId) }.getOrDefault(false)
    }

    fun stopAAudio() {
        if (isLoaded) runCatching { nativeStop() }
    }

    fun requestDeclick() {
        if (isLoaded) runCatching { nativeRequestDeclick() }
    }

    fun clearBuffer() {
        if (isLoaded) runCatching { nativeClearBuffer() }
    }

    fun writeStereoFloat(data: FloatArray, offsetFloats: Int, frameCount: Int): Int {
        if (!isLoaded) return 0
        return nativeWriteStereoFloat(data, offsetFloats, frameCount)
    }

    fun getFreeFrames(): Int = if (isLoaded) nativeGetFreeFrames() else 0

    fun getBufferedFrames(): Int = if (isLoaded) nativeGetBufferedFrames() else 0

    fun isRunning(): Boolean = if (isLoaded) nativeIsRunning() else false

    fun getStatus(intScratch: IntArray, floatScratch: FloatArray): NativeAudioStatus {
        if (!isLoaded) return NativeAudioStatus(nativeLoaded = false)
        nativeGetTelemetry(intScratch, floatScratch)
        return NativeAudioStatus(
            nativeLoaded = true,
            aaudioActive = intScratch[0] != 0,
            sampleRate = intScratch[1],
            framesPerBurst = intScratch[2],
            bufferFrames = intScratch[3],
            xrunCount = intScratch[4],
            isExclusive = intScratch[5] != 0,
            isLowLatency = intScratch[6] != 0,
            bufferedFrames = intScratch[7]
        )
    }

    fun applyCrossfadeBlend(
        left: FloatArray,
        right: FloatArray,
        dryL: FloatArray,
        dryR: FloatArray,
        count: Int,
        smoothMix: Float,
        targetMix: Float,
        coeff: Float
    ): Float {
        if (isLoaded && count >= 32) {
            return nativeApplyCrossfadeBlend(left, right, dryL, dryR, count, smoothMix, targetMix, coeff)
        }
        var m = smoothMix
        for (i in 0 until count) {
            m += (targetMix - m) * coeff
            var wl = left[i]
            var wr = right[i]
            if (!wl.isFinite()) wl = dryL[i]
            if (!wr.isFinite()) wr = dryR[i]
            left[i] = dryL[i] + (wl - dryL[i]) * m
            right[i] = dryR[i] + (wr - dryR[i]) * m
        }
        return m
    }

    fun mixAndPanAccumulate(
        dstL: FloatArray,
        dstR: FloatArray,
        srcL: FloatArray,
        srcR: FloatArray,
        count: Int,
        gainStart: Float,
        gainEnd: Float,
        panL: Float,
        panR: Float
    ) {
        if (isLoaded && count >= 32) {
            nativeMixAndPanAccumulate(dstL, dstR, srcL, srcR, count, gainStart, gainEnd, panL, panR)
            return
        }
        val step = (gainEnd - gainStart) / count.coerceAtLeast(1)
        var g = gainStart
        for (i in 0 until count) {
            dstL[i] += srcL[i] * g * panL
            dstR[i] += srcR[i] * g * panR
            g += step
        }
    }

    fun safetyLimitStereo(interleavedStereo: FloatArray, frameCount: Int) {
        if (isLoaded && frameCount > 0) {
            nativeSafetyLimitStereo(interleavedStereo, frameCount)
        }
    }

    private external fun nativeIsAAudioSupported(): Boolean
    private external fun nativeStart(sampleRate: Int, latencyMode: Int): Boolean
    private external fun nativeStop()
    private external fun nativeRequestDeclick()
    private external fun nativeClearBuffer()
    private external fun nativeWriteStereoFloat(data: FloatArray, offsetFloats: Int, frameCount: Int): Int
    private external fun nativeGetFreeFrames(): Int
    private external fun nativeGetBufferedFrames(): Int
    private external fun nativeIsRunning(): Boolean
    private external fun nativeGetTelemetry(outInts: IntArray, outFloats: FloatArray)
    private external fun nativeApplyCrossfadeBlend(
        left: FloatArray,
        right: FloatArray,
        dryL: FloatArray,
        dryR: FloatArray,
        count: Int,
        smoothMix: Float,
        targetMix: Float,
        coeff: Float
    ): Float
    private external fun nativeMixAndPanAccumulate(
        dstL: FloatArray,
        dstR: FloatArray,
        srcL: FloatArray,
        srcR: FloatArray,
        count: Int,
        gainStart: Float,
        gainEnd: Float,
        panL: Float,
        panR: Float
    )
    private external fun nativeSafetyLimitStereo(interleavedStereo: FloatArray, frameCount: Int)
}
