package com.example.audio

/**
 * Safe Kotlin JNI bridge to all 20 Pro Rack Native C++17 DSP engines compiled inside libkobir_audio.so.
 * Gracefully reports false in JVM unit tests so tests never fail with UnsatisfiedLinkError.
 */
object KobirProRackNativeBridge {
    val isNativeAvailable: Boolean = runCatching {
        System.loadLibrary("kobir_audio")
        true
    }.getOrDefault(false)

    external fun createRack(kind: Int, sr: Double): Long
    external fun destroyRack(handle: Long)
    external fun setSampleRate(handle: Long, sr: Double)
    external fun resetRack(handle: Long)

    external fun processRack(
        handle: Long,
        l: FloatArray,
        r: FloatArray,
        count: Int,
        p0: Float,
        p1: Float,
        p2: Float,
        p3: Float,
        p4: Float,
        p5: Float,
        p6: Float,
        p7: Float,
        mode: Int,
        flag0: Boolean,
        flag1: Boolean,
        bypass: Boolean,
        outTel: FloatArray
    ): Float
}
