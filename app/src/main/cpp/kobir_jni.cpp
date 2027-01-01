#include <jni.h>
#include <algorithm>
#include "kobir_aaudio_engine.h"
#include "kobir_dsp.h"

namespace {
kobir::KobirAAudioEngine gEngine;
constexpr jint kMaxScratchFrames = 2048;
constexpr jint kMaxScratchFloats = kMaxScratchFrames * 2;
thread_local jfloat tInterleaved[kMaxScratchFloats];
thread_local jfloat tBufA[kMaxScratchFrames];
thread_local jfloat tBufB[kMaxScratchFrames];
thread_local jfloat tBufC[kMaxScratchFrames];
thread_local jfloat tBufD[kMaxScratchFrames];
}

extern "C" {

JNIEXPORT jboolean JNICALL
Java_com_example_audio_NativeAudioBridge_nativeIsAAudioSupported(JNIEnv* /*env*/, jobject /*thiz*/) {
    return kobir::KobirAAudioEngine::isAAudioSupported() ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jboolean JNICALL
Java_com_example_audio_NativeAudioBridge_nativeStart(
    JNIEnv* /*env*/,
    jobject /*thiz*/,
    jint sampleRate,
    jint latencyMode
) {
    return gEngine.start(static_cast<int32_t>(sampleRate), static_cast<int32_t>(latencyMode)) ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT void JNICALL
Java_com_example_audio_NativeAudioBridge_nativeStop(JNIEnv* /*env*/, jobject /*thiz*/) {
    gEngine.stop();
}

JNIEXPORT void JNICALL
Java_com_example_audio_NativeAudioBridge_nativeRequestDeclick(JNIEnv* /*env*/, jobject /*thiz*/) {
    gEngine.requestDeclick();
}

JNIEXPORT void JNICALL
Java_com_example_audio_NativeAudioBridge_nativeClearBuffer(JNIEnv* /*env*/, jobject /*thiz*/) {
    gEngine.clearBuffer();
}

JNIEXPORT jint JNICALL
Java_com_example_audio_NativeAudioBridge_nativeWriteStereoFloat(
    JNIEnv* env,
    jobject /*thiz*/,
    jfloatArray data,
    jint offsetFloats,
    jint frameCount
) {
    if (!data || frameCount <= 0 || offsetFloats < 0) return 0;
    const jsize len = env->GetArrayLength(data);
    const jint needed = offsetFloats + frameCount * 2;
    if (needed > len) return 0;

    jint remaining = frameCount;
    jint curOffset = offsetFloats;
    jint totalWritten = 0;
    while (remaining > 0) {
        const jint chunkFrames = std::min(remaining, kMaxScratchFrames);
        const jint chunkFloats = chunkFrames * 2;
        env->GetFloatArrayRegion(data, curOffset, chunkFloats, tInterleaved);
        if (env->ExceptionCheck()) {
            env->ExceptionClear();
            break;
        }
        const uint32_t written = gEngine.writeStereoFloat(tInterleaved, static_cast<uint32_t>(chunkFrames));
        totalWritten += static_cast<jint>(written);
        if (static_cast<jint>(written) < chunkFrames) break;
        curOffset += chunkFloats;
        remaining -= chunkFrames;
    }
    return totalWritten;
}

JNIEXPORT jint JNICALL
Java_com_example_audio_NativeAudioBridge_nativeGetFreeFrames(JNIEnv* /*env*/, jobject /*thiz*/) {
    return static_cast<jint>(gEngine.getFreeFrames());
}

JNIEXPORT jint JNICALL
Java_com_example_audio_NativeAudioBridge_nativeGetBufferedFrames(JNIEnv* /*env*/, jobject /*thiz*/) {
    return static_cast<jint>(gEngine.getBufferedFrames());
}

JNIEXPORT jboolean JNICALL
Java_com_example_audio_NativeAudioBridge_nativeIsRunning(JNIEnv* /*env*/, jobject /*thiz*/) {
    return gEngine.isRunning() ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT void JNICALL
Java_com_example_audio_NativeAudioBridge_nativeGetTelemetry(
    JNIEnv* env,
    jobject /*thiz*/,
    jintArray outInts,
    jfloatArray outFloats
) {
    const auto t = gEngine.getTelemetry();
    if (outInts && env->GetArrayLength(outInts) >= 8) {
        jint buf[8] = {
            t.active, t.sampleRate, t.framesPerBurst, t.bufferFrames,
            t.xrunCount, t.isExclusive, t.isLowLatency, t.bufferedFrames
        };
        env->SetIntArrayRegion(outInts, 0, 8, buf);
    }
    if (outFloats && env->GetArrayLength(outFloats) >= 2) {
        jfloat fbuf[2] = { t.peakL, t.peakR };
        env->SetFloatArrayRegion(outFloats, 0, 2, fbuf);
    }
}

JNIEXPORT jfloat JNICALL
Java_com_example_audio_NativeAudioBridge_nativeApplyCrossfadeBlend(
    JNIEnv* env,
    jobject /*thiz*/,
    jfloatArray left,
    jfloatArray right,
    jfloatArray dryL,
    jfloatArray dryR,
    jint count,
    jfloat smoothMix,
    jfloat targetMix,
    jfloat coeff
) {
    if (!left || !right || !dryL || !dryR || count <= 0) return smoothMix;
    float nextMix = smoothMix;
    jint offset = 0;
    jint remaining = count;
    while (remaining > 0) {
        const jint chunk = std::min(remaining, kMaxScratchFrames);
        env->GetFloatArrayRegion(left, offset, chunk, tBufA);
        env->GetFloatArrayRegion(right, offset, chunk, tBufB);
        env->GetFloatArrayRegion(dryL, offset, chunk, tBufC);
        env->GetFloatArrayRegion(dryR, offset, chunk, tBufD);
        nextMix = kobir::applyCrossfadeBlend(tBufA, tBufB, tBufC, tBufD, chunk, nextMix, targetMix, coeff);
        env->SetFloatArrayRegion(left, offset, chunk, tBufA);
        env->SetFloatArrayRegion(right, offset, chunk, tBufB);
        offset += chunk;
        remaining -= chunk;
    }
    return nextMix;
}

JNIEXPORT void JNICALL
Java_com_example_audio_NativeAudioBridge_nativeMixAndPanAccumulate(
    JNIEnv* env,
    jobject /*thiz*/,
    jfloatArray dstL,
    jfloatArray dstR,
    jfloatArray srcL,
    jfloatArray srcR,
    jint count,
    jfloat gainStart,
    jfloat gainEnd,
    jfloat panL,
    jfloat panR
) {
    if (!dstL || !dstR || !srcL || !srcR || count <= 0) return;
    jint offset = 0;
    jint remaining = count;
    const float invCount = 1.0f / static_cast<float>(count);
    while (remaining > 0) {
        const jint chunk = std::min(remaining, kMaxScratchFrames);
        const float g0 = gainStart + (gainEnd - gainStart) * (static_cast<float>(offset) * invCount);
        const float g1 = gainStart + (gainEnd - gainStart) * (static_cast<float>(offset + chunk) * invCount);
        env->GetFloatArrayRegion(dstL, offset, chunk, tBufA);
        env->GetFloatArrayRegion(dstR, offset, chunk, tBufB);
        env->GetFloatArrayRegion(srcL, offset, chunk, tBufC);
        env->GetFloatArrayRegion(srcR, offset, chunk, tBufD);
        kobir::mixAndPanAccumulate(tBufA, tBufB, tBufC, tBufD, chunk, g0, g1, panL, panR);
        env->SetFloatArrayRegion(dstL, offset, chunk, tBufA);
        env->SetFloatArrayRegion(dstR, offset, chunk, tBufB);
        offset += chunk;
        remaining -= chunk;
    }
}

JNIEXPORT void JNICALL
Java_com_example_audio_NativeAudioBridge_nativeSafetyLimitStereo(
    JNIEnv* env,
    jobject /*thiz*/,
    jfloatArray interleavedStereo,
    jint frameCount
) {
    if (!interleavedStereo || frameCount <= 0) return;
    jint offsetFloats = 0;
    jint remaining = frameCount;
    while (remaining > 0) {
        const jint chunkFrames = std::min(remaining, kMaxScratchFrames);
        const jint chunkFloats = chunkFrames * 2;
        env->GetFloatArrayRegion(interleavedStereo, offsetFloats, chunkFloats, tInterleaved);
        for (jint i = 0; i < chunkFloats; ++i) {
            tInterleaved[i] = kobir::softClipSafety(tInterleaved[i]);
        }
        env->SetFloatArrayRegion(interleavedStereo, offsetFloats, chunkFloats, tInterleaved);
        offsetFloats += chunkFloats;
        remaining -= chunkFrames;
    }
}

} // extern "C"
