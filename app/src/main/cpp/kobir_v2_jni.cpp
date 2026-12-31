#include <jni.h>
#include "kobir_v2_dsp.h"

extern "C" {

JNIEXPORT jlong JNICALL
Java_com_example_audio_KobirV2NativeBridge_createProDs(JNIEnv*, jclass, jdouble sr) {
    return reinterpret_cast<jlong>(new kobir_v2::ProDsDsp(sr));
}

JNIEXPORT jlong JNICALL
Java_com_example_audio_KobirV2NativeBridge_createClarityAi(JNIEnv*, jclass, jdouble sr) {
    return reinterpret_cast<jlong>(new kobir_v2::ClarityAiDsp(sr));
}

JNIEXPORT jlong JNICALL
Java_com_example_audio_KobirV2NativeBridge_createTubeCl1b(JNIEnv*, jclass, jdouble sr) {
    return reinterpret_cast<jlong>(new kobir_v2::TubeCl1bDsp(sr));
}

JNIEXPORT jlong JNICALL
Java_com_example_audio_KobirV2NativeBridge_createFreshAir(JNIEnv*, jclass, jdouble sr) {
    return reinterpret_cast<jlong>(new kobir_v2::FreshAirDsp(sr));
}

JNIEXPORT jlong JNICALL
Java_com_example_audio_KobirV2NativeBridge_createVintageVerb(JNIEnv*, jclass, jdouble sr) {
    return reinterpret_cast<jlong>(new kobir_v2::VintageVerbDsp(sr));
}

JNIEXPORT jlong JNICALL
Java_com_example_audio_KobirV2NativeBridge_createHDelay(JNIEnv*, jclass, jdouble sr) {
    return reinterpret_cast<jlong>(new kobir_v2::HDelayDsp(sr));
}

JNIEXPORT jlong JNICALL
Java_com_example_audio_KobirV2NativeBridge_createMasterLevel(JNIEnv*, jclass, jdouble sr) {
    return reinterpret_cast<jlong>(new kobir_v2::MasterLevelDsp(sr));
}

} // extern "C"
