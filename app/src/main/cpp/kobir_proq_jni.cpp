#include <jni.h>
#include <algorithm>
#include "kobir_proq_dsp.h"

using kobir::BandParams;
using kobir::ChannelPlacement;
using kobir::FilterType;
using kobir::KobirProQProcessor;
using kobir::ProQMode;

namespace {
constexpr jint kMaxProQScratch = 2048;
thread_local jfloat tProQL[kMaxProQScratch];
thread_local jfloat tProQR[kMaxProQScratch];
}

extern "C" {

JNIEXPORT jlong JNICALL
Java_com_example_audio_KobirProQNativeBridge_nativeCreate(JNIEnv*, jobject, jdouble sampleRate) {
    return reinterpret_cast<jlong>(new KobirProQProcessor(sampleRate));
}

JNIEXPORT void JNICALL
Java_com_example_audio_KobirProQNativeBridge_nativeDestroy(JNIEnv*, jobject, jlong handle) {
    delete reinterpret_cast<KobirProQProcessor*>(handle);
}

JNIEXPORT void JNICALL
Java_com_example_audio_KobirProQNativeBridge_nativeSetSampleRate(JNIEnv*, jobject, jlong handle, jdouble sr) {
    auto* p = reinterpret_cast<KobirProQProcessor*>(handle);
    if (p) p->setSampleRate(sr);
}

JNIEXPORT void JNICALL
Java_com_example_audio_KobirProQNativeBridge_nativeSetMode(JNIEnv*, jobject, jlong handle, jint mode) {
    auto* p = reinterpret_cast<KobirProQProcessor*>(handle);
    if (p) p->setProcessingMode(static_cast<ProQMode>(mode));
}

JNIEXPORT void JNICALL
Java_com_example_audio_KobirProQNativeBridge_nativeSetChannelModeMs(JNIEnv*, jobject, jlong handle, jboolean ms) {
    auto* p = reinterpret_cast<KobirProQProcessor*>(handle);
    if (p) p->setChannelModeMs(ms == JNI_TRUE);
}

JNIEXPORT void JNICALL
Java_com_example_audio_KobirProQNativeBridge_nativeSetGlobalBypass(JNIEnv*, jobject, jlong handle, jboolean bypass) {
    auto* p = reinterpret_cast<KobirProQProcessor*>(handle);
    if (p) p->setGlobalBypass(bypass == JNI_TRUE);
}

JNIEXPORT void JNICALL
Java_com_example_audio_KobirProQNativeBridge_nativeSetOutputGainDb(JNIEnv*, jobject, jlong handle, jdouble db) {
    auto* p = reinterpret_cast<KobirProQProcessor*>(handle);
    if (p) p->setOutputGainDb(db);
}

JNIEXPORT void JNICALL
Java_com_example_audio_KobirProQNativeBridge_nativeSetBand(
    JNIEnv*, jobject, jlong handle, jint idx,
    jboolean enabled, jboolean solo, jint type, jdouble freqHz, jdouble gainDb, jdouble q,
    jint slopeDbOct, jint placement, jboolean dynEnabled, jboolean dynUpward,
    jdouble dynThresholdDb, jdouble dynRangeDb, jdouble dynAttackMs, jdouble dynReleaseMs,
    jboolean dynSidechain
) {
    auto* p = reinterpret_cast<KobirProQProcessor*>(handle);
    if (!p) return;
    BandParams bp;
    bp.enabled = enabled == JNI_TRUE;
    bp.solo = solo == JNI_TRUE;
    bp.type = static_cast<FilterType>(type);
    bp.freqHz = freqHz;
    bp.gainDb = gainDb;
    bp.q = q;
    bp.slopeDbOct = slopeDbOct;
    bp.placement = static_cast<ChannelPlacement>(placement);
    bp.dynEnabled = dynEnabled == JNI_TRUE;
    bp.dynUpward = dynUpward == JNI_TRUE;
    bp.dynThresholdDb = dynThresholdDb;
    bp.dynRangeDb = dynRangeDb;
    bp.dynAttackMs = dynAttackMs;
    bp.dynReleaseMs = dynReleaseMs;
    bp.dynSidechain = dynSidechain == JNI_TRUE;
    p->setBand(idx, bp);
}

JNIEXPORT jfloat JNICALL
Java_com_example_audio_KobirProQNativeBridge_nativeProcessBlock(
    JNIEnv* env, jobject, jlong handle, jfloatArray leftArr, jfloatArray rightArr, jint frames, jfloatArray outDynDeltas
) {
    auto* p = reinterpret_cast<KobirProQProcessor*>(handle);
    if (!p || !leftArr || !rightArr || frames <= 0) return 0.0f;

    jint remaining = frames;
    jint offset = 0;
    while (remaining > 0) {
        const jint chunk = std::min(remaining, kMaxProQScratch);
        env->GetFloatArrayRegion(leftArr, offset, chunk, tProQL);
        env->GetFloatArrayRegion(rightArr, offset, chunk, tProQR);
        p->processBlock(tProQL, tProQR, chunk);
        env->SetFloatArrayRegion(leftArr, offset, chunk, tProQL);
        env->SetFloatArrayRegion(rightArr, offset, chunk, tProQR);
        offset += chunk;
        remaining -= chunk;
    }

    if (outDynDeltas && env->GetArrayLength(outDynDeltas) >= kobir::kProQMaxBands) {
        jfloat deltas[kobir::kProQMaxBands];
        for (int i = 0; i < kobir::kProQMaxBands; ++i) {
            deltas[i] = static_cast<jfloat>(p->bandGainDeltaDb(i));
        }
        env->SetFloatArrayRegion(outDynDeltas, 0, kobir::kProQMaxBands, deltas);
    }
    return static_cast<jfloat>(p->worstDynGrDb());
}

JNIEXPORT jfloat JNICALL
Java_com_example_audio_KobirProQNativeBridge_nativeGetStereoWidth(JNIEnv*, jobject, jlong handle) {
    auto* p = reinterpret_cast<KobirProQProcessor*>(handle);
    return p ? static_cast<jfloat>(p->stereoWidth()) : 1.0f;
}

JNIEXPORT void JNICALL
Java_com_example_audio_KobirProQNativeBridge_nativeSetAutoGain(JNIEnv*, jobject, jlong handle, jboolean enabled) {
    auto* p = reinterpret_cast<KobirProQProcessor*>(handle);
    if (p) p->setAutoGain(enabled == JNI_TRUE);
}

JNIEXPORT jfloat JNICALL
Java_com_example_audio_KobirProQNativeBridge_nativeGetAutoGainDb(JNIEnv*, jobject, jlong handle) {
    auto* p = reinterpret_cast<KobirProQProcessor*>(handle);
    return p ? static_cast<jfloat>(p->autoGainDb()) : 0.0f;
}

} // extern "C"
