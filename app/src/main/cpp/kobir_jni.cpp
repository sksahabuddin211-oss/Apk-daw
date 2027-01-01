#include <jni.h>
#include "kobir_aaudio_engine.h"
#include "kobir_dsp.h"

namespace {
kobir::KobirAAudioEngine gEngine;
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

    jfloat* ptr = static_cast<jfloat*>(env->GetPrimitiveArrayCritical(data, nullptr));
    if (!ptr) return 0;
    const uint32_t written = gEngine.writeStereoFloat(ptr + offsetFloats, static_cast<uint32_t>(frameCount));
    env->ReleasePrimitiveArrayCritical(data, ptr, JNI_ABORT);
    return static_cast<jint>(written);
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
    jfloat* lPtr = static_cast<jfloat*>(env->GetPrimitiveArrayCritical(left, nullptr));
    jfloat* rPtr = static_cast<jfloat*>(env->GetPrimitiveArrayCritical(right, nullptr));
    jfloat* dlPtr = static_cast<jfloat*>(env->GetPrimitiveArrayCritical(dryL, nullptr));
    jfloat* drPtr = static_cast<jfloat*>(env->GetPrimitiveArrayCritical(dryR, nullptr));
    float nextMix = smoothMix;
    if (lPtr && rPtr && dlPtr && drPtr) {
        nextMix = kobir::applyCrossfadeBlend(lPtr, rPtr, dlPtr, drPtr, count, smoothMix, targetMix, coeff);
    }
    if (drPtr) env->ReleasePrimitiveArrayCritical(dryR, drPtr, JNI_ABORT);
    if (dlPtr) env->ReleasePrimitiveArrayCritical(dryL, dlPtr, JNI_ABORT);
    if (rPtr) env->ReleasePrimitiveArrayCritical(right, rPtr, 0);
    if (lPtr) env->ReleasePrimitiveArrayCritical(left, lPtr, 0);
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
    jfloat* dl = static_cast<jfloat*>(env->GetPrimitiveArrayCritical(dstL, nullptr));
    jfloat* dr = static_cast<jfloat*>(env->GetPrimitiveArrayCritical(dstR, nullptr));
    jfloat* sl = static_cast<jfloat*>(env->GetPrimitiveArrayCritical(srcL, nullptr));
    jfloat* sr = static_cast<jfloat*>(env->GetPrimitiveArrayCritical(srcR, nullptr));
    if (dl && dr && sl && sr) {
        kobir::mixAndPanAccumulate(dl, dr, sl, sr, count, gainStart, gainEnd, panL, panR);
    }
    if (sr) env->ReleasePrimitiveArrayCritical(srcR, sr, JNI_ABORT);
    if (sl) env->ReleasePrimitiveArrayCritical(srcL, sl, JNI_ABORT);
    if (dr) env->ReleasePrimitiveArrayCritical(dstR, dr, 0);
    if (dl) env->ReleasePrimitiveArrayCritical(dstL, dl, 0);
}

JNIEXPORT void JNICALL
Java_com_example_audio_NativeAudioBridge_nativeSafetyLimitStereo(
    JNIEnv* env,
    jobject /*thiz*/,
    jfloatArray interleavedStereo,
    jint frameCount
) {
    if (!interleavedStereo || frameCount <= 0) return;
    jfloat* ptr = static_cast<jfloat*>(env->GetPrimitiveArrayCritical(interleavedStereo, nullptr));
    if (!ptr) return;
    const int samples = frameCount * 2;
    for (int i = 0; i < samples; ++i) {
        ptr[i] = kobir::softClipSafety(ptr[i]);
    }
    env->ReleasePrimitiveArrayCritical(interleavedStereo, ptr, 0);
}

} // extern "C"
