#include <jni.h>
#include "kobir_proq_dsp.h"

using kobir::BandParams;
using kobir::ChannelPlacement;
using kobir::FilterType;
using kobir::KobirProQProcessor;
using kobir::ProQMode;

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

JNIEXPORT void JNICALL
Java_com_example_audio_KobirProQNativeBridge_nativeProcessBlock(
    JNIEnv* env, jobject, jlong handle, jfloatArray leftArr, jfloatArray rightArr, jint frames
) {
    auto* p = reinterpret_cast<KobirProQProcessor*>(handle);
    if (!p || !leftArr || !rightArr || frames <= 0) return;
    jfloat* l = env->GetFloatArrayElements(leftArr, nullptr);
    jfloat* r = env->GetFloatArrayElements(rightArr, nullptr);
    p->processBlock(l, r, frames);
    env->ReleaseFloatArrayElements(leftArr, l, 0);
    env->ReleaseFloatArrayElements(rightArr, r, 0);
}

} // extern "C"
