package com.example.audio

import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.max

/**
 * Wraps one Native C++17 ProRackDsp instance (from libkobir_audio.so).
 * Provides live VU / GR telemetry and a safe pass-through fallback for JVM unit tests.
 */
class KobirProRackEngine(
    val kind: ProRackKind,
    private var sr: Double = 48000.0
) {
    private var nativeHandle: Long = if (KobirProRackNativeBridge.isNativeAvailable) {
        runCatching { KobirProRackNativeBridge.createRack(kind.nativeId, sr) }.getOrDefault(0L)
    } else 0L
    private val nativeTel = FloatArray(4)

    @Volatile var meterInDb: Float = -60f
    @Volatile var meterOutDb: Float = -60f
    @Volatile var meterGrDb: Float = 0f
    @Volatile var clipLed: Boolean = false

    fun release() {
        val h = nativeHandle
        if (h != 0L) {
            nativeHandle = 0L
            runCatching { KobirProRackNativeBridge.destroyRack(h) }
        }
    }

    fun setSampleRate(sampleRate: Double) {
        if (abs(sampleRate - sr) < 1.0) return
        sr = sampleRate.coerceIn(22050.0, 192000.0)
        val h = nativeHandle
        if (h != 0L) KobirProRackNativeBridge.setSampleRate(h, sr)
    }

    fun resetState() {
        val h = nativeHandle
        if (h != 0L) KobirProRackNativeBridge.resetRack(h)
        meterInDb = -60f
        meterOutDb = -60f
        meterGrDb = 0f
        clipLed = false
    }

    fun processBlock(l: FloatArray, r: FloatArray, count: Int, state: ProRackState): Float {
        val h = nativeHandle
        if (h != 0L) {
            val gr = KobirProRackNativeBridge.processRack(
                h, l, r, count,
                state.p0, state.p1, state.p2, state.p3,
                state.p4, state.p5, state.p6, state.p7,
                state.mode, state.flag0, state.flag1, state.bypass, nativeTel
            )
            meterInDb = nativeTel[0]
            meterOutDb = nativeTel[1]
            meterGrDb = nativeTel[2]
            clipLed = nativeTel[3] > 0.5f
            return gr
        }
        // Lightweight pass-through telemetry fallback for JVM unit tests
        var pk = 0f
        for (i in 0 until count) {
            val p = max(abs(l[i]), abs(r[i]))
            if (p > pk) pk = p
        }
        val db = (20f * log10(max(pk, 1e-4f))).coerceIn(-60f, 6f)
        meterInDb = db
        meterOutDb = db
        meterGrDb = 0f
        clipLed = pk >= 0.96f
        return 0f
    }
}
