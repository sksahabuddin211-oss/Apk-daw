#include <jni.h>
#include <algorithm>
#include "kobir_pro_rack_dsp.h"

namespace {
constexpr jint kMaxRackScratch = 2048;
thread_local jfloat tRackL[kMaxRackScratch];
thread_local jfloat tRackR[kMaxRackScratch];
}

extern "C" {

JNIEXPORT jlong JNICALL Java_com_example_audio_KobirProRackNativeBridge_createRack(
    JNIEnv*, jobject, jint kind, jdouble sr
) {
    return reinterpret_cast<jlong>(new kobir_rack::ProRackDsp(kind, sr));
}

JNIEXPORT void JNICALL Java_com_example_audio_KobirProRackNativeBridge_destroyRack(
    JNIEnv*, jobject, jlong h
) {
    delete reinterpret_cast<kobir_rack::ProRackDsp*>(h);
}

JNIEXPORT void JNICALL Java_com_example_audio_KobirProRackNativeBridge_setSampleRate(
    JNIEnv*, jobject, jlong h, jdouble sr
) {
    if (h) reinterpret_cast<kobir_rack::ProRackDsp*>(h)->setSampleRate(sr);
}

JNIEXPORT void JNICALL Java_com_example_audio_KobirProRackNativeBridge_resetRack(
    JNIEnv*, jobject, jlong h
) {
    if (h) reinterpret_cast<kobir_rack::ProRackDsp*>(h)->reset();
}

JNIEXPORT jfloat JNICALL Java_com_example_audio_KobirProRackNativeBridge_processRack(
    JNIEnv* env, jobject, jlong h,
    jfloatArray lArr, jfloatArray rArr, jint count,
    jfloat p0, jfloat p1, jfloat p2, jfloat p3,
    jfloat p4, jfloat p5, jfloat p6, jfloat p7,
    jint mode, jboolean flag0, jboolean flag1,
    jboolean bypass, jfloatArray outTel
) {
    if (!h || !lArr || !rArr || count <= 0) return 0.0f;
    auto* eng = reinterpret_cast<kobir_rack::ProRackDsp*>(h);
    const float params[8]{p0, p1, p2, p3, p4, p5, p6, p7};
    jfloat tel[4]{};
    jfloat worst = 0.0f;
    for (jint off = 0, rem = count; rem > 0;) {
        jint chunk = std::min(rem, kMaxRackScratch);
        env->GetFloatArrayRegion(lArr, off, chunk, tRackL);
        env->GetFloatArrayRegion(rArr, off, chunk, tRackR);
        jfloat gr = eng->processBlock(
            tRackL, tRackR, chunk, params, mode,
            flag0 == JNI_TRUE, flag1 == JNI_TRUE, bypass == JNI_TRUE, tel
        );
        if (gr < worst) worst = gr;
        env->SetFloatArrayRegion(lArr, off, chunk, tRackL);
        env->SetFloatArrayRegion(rArr, off, chunk, tRackR);
        off += chunk;
        rem -= chunk;
    }
    if (outTel && env->GetArrayLength(outTel) >= 4) {
        env->SetFloatArrayRegion(outTel, 0, 4, tel);
    }
    return worst;
}

} // extern "C"
