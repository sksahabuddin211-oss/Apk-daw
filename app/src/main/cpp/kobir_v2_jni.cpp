#include <jni.h>
#include <algorithm>
#include "kobir_v2_dsp.h"

namespace {
constexpr jint kMaxV2Scratch = 2048;
thread_local jfloat tV2L[kMaxV2Scratch];
thread_local jfloat tV2R[kMaxV2Scratch];
}

extern "C" {

// ---- Create / Destroy ----
JNIEXPORT jlong JNICALL Java_com_example_audio_KobirV2NativeBridge_createProDs(JNIEnv*, jobject, jdouble sr) {
    return reinterpret_cast<jlong>(new kobir_v2::ProDsDsp(sr));
}
JNIEXPORT void JNICALL Java_com_example_audio_KobirV2NativeBridge_destroyProDs(JNIEnv*, jobject, jlong h) {
    delete reinterpret_cast<kobir_v2::ProDsDsp*>(h);
}
JNIEXPORT jlong JNICALL Java_com_example_audio_KobirV2NativeBridge_createClarityAi(JNIEnv*, jobject, jdouble sr) {
    return reinterpret_cast<jlong>(new kobir_v2::ClarityAiDsp(sr));
}
JNIEXPORT void JNICALL Java_com_example_audio_KobirV2NativeBridge_destroyClarityAi(JNIEnv*, jobject, jlong h) {
    delete reinterpret_cast<kobir_v2::ClarityAiDsp*>(h);
}
JNIEXPORT jlong JNICALL Java_com_example_audio_KobirV2NativeBridge_createTubeCl1b(JNIEnv*, jobject, jdouble sr) {
    return reinterpret_cast<jlong>(new kobir_v2::TubeCl1bDsp(sr));
}
JNIEXPORT void JNICALL Java_com_example_audio_KobirV2NativeBridge_destroyTubeCl1b(JNIEnv*, jobject, jlong h) {
    delete reinterpret_cast<kobir_v2::TubeCl1bDsp*>(h);
}
JNIEXPORT jlong JNICALL Java_com_example_audio_KobirV2NativeBridge_createFreshAir(JNIEnv*, jobject, jdouble sr) {
    return reinterpret_cast<jlong>(new kobir_v2::FreshAirDsp(sr));
}
JNIEXPORT void JNICALL Java_com_example_audio_KobirV2NativeBridge_destroyFreshAir(JNIEnv*, jobject, jlong h) {
    delete reinterpret_cast<kobir_v2::FreshAirDsp*>(h);
}
JNIEXPORT jlong JNICALL Java_com_example_audio_KobirV2NativeBridge_createVintageVerb(JNIEnv*, jobject, jdouble sr) {
    return reinterpret_cast<jlong>(new kobir_v2::VintageVerbDsp(sr));
}
JNIEXPORT void JNICALL Java_com_example_audio_KobirV2NativeBridge_destroyVintageVerb(JNIEnv*, jobject, jlong h) {
    delete reinterpret_cast<kobir_v2::VintageVerbDsp*>(h);
}
JNIEXPORT jlong JNICALL Java_com_example_audio_KobirV2NativeBridge_createHDelay(JNIEnv*, jobject, jdouble sr) {
    return reinterpret_cast<jlong>(new kobir_v2::HDelayDsp(sr));
}
JNIEXPORT void JNICALL Java_com_example_audio_KobirV2NativeBridge_destroyHDelay(JNIEnv*, jobject, jlong h) {
    delete reinterpret_cast<kobir_v2::HDelayDsp*>(h);
}
JNIEXPORT jlong JNICALL Java_com_example_audio_KobirV2NativeBridge_createMasterLevel(JNIEnv*, jobject, jdouble sr) {
    return reinterpret_cast<jlong>(new kobir_v2::MasterLevelDsp(sr));
}
JNIEXPORT void JNICALL Java_com_example_audio_KobirV2NativeBridge_destroyMasterLevel(JNIEnv*, jobject, jlong h) {
    delete reinterpret_cast<kobir_v2::MasterLevelDsp*>(h);
}

// ---- Sample Rate / Reset ----
JNIEXPORT void JNICALL Java_com_example_audio_KobirV2NativeBridge_setSrProDs(JNIEnv*, jobject, jlong h, jdouble sr) {
    if (h) reinterpret_cast<kobir_v2::ProDsDsp*>(h)->setSampleRate(sr);
}
JNIEXPORT void JNICALL Java_com_example_audio_KobirV2NativeBridge_setSrClarityAi(JNIEnv*, jobject, jlong h, jdouble sr) {
    if (h) reinterpret_cast<kobir_v2::ClarityAiDsp*>(h)->setSampleRate(sr);
}
JNIEXPORT void JNICALL Java_com_example_audio_KobirV2NativeBridge_resetClarityAi(JNIEnv*, jobject, jlong h) {
    if (h) reinterpret_cast<kobir_v2::ClarityAiDsp*>(h)->reset();
}
JNIEXPORT void JNICALL Java_com_example_audio_KobirV2NativeBridge_setSrTubeCl1b(JNIEnv*, jobject, jlong h, jdouble sr) {
    if (h) reinterpret_cast<kobir_v2::TubeCl1bDsp*>(h)->setSampleRate(sr);
}
JNIEXPORT void JNICALL Java_com_example_audio_KobirV2NativeBridge_setSrFreshAir(JNIEnv*, jobject, jlong h, jdouble sr) {
    if (h) reinterpret_cast<kobir_v2::FreshAirDsp*>(h)->setSampleRate(sr);
}
JNIEXPORT void JNICALL Java_com_example_audio_KobirV2NativeBridge_setSrVintageVerb(JNIEnv*, jobject, jlong h, jdouble sr) {
    if (h) reinterpret_cast<kobir_v2::VintageVerbDsp*>(h)->setSampleRate(sr);
}
JNIEXPORT void JNICALL Java_com_example_audio_KobirV2NativeBridge_setSrHDelay(JNIEnv*, jobject, jlong h, jdouble sr) {
    if (h) reinterpret_cast<kobir_v2::HDelayDsp*>(h)->setSampleRate(sr);
}
JNIEXPORT void JNICALL Java_com_example_audio_KobirV2NativeBridge_setSrMasterLevel(JNIEnv*, jobject, jlong h, jdouble sr) {
    if (h) reinterpret_cast<kobir_v2::MasterLevelDsp*>(h)->setSampleRate(sr);
}
JNIEXPORT void JNICALL Java_com_example_audio_KobirV2NativeBridge_resetMasterLevel(JNIEnv*, jobject, jlong h) {
    if (h) reinterpret_cast<kobir_v2::MasterLevelDsp*>(h)->resetMeasurements();
}

// ---- Process Blocks (thread_local zero-stall Region copies) ----
JNIEXPORT jfloat JNICALL Java_com_example_audio_KobirV2NativeBridge_processProDs(
    JNIEnv* env, jobject, jlong h, jfloatArray lArr, jfloatArray rArr, jint count,
    jfloat threshDb, jfloat rangeDb, jfloat hpHz, jfloat lpHz,
    jboolean singleVocal, jboolean splitBand, jint channelMode, jfloat link,
    jfloat lookaheadMs, jint oversampling, jfloat inDb, jfloat outDb,
    jboolean audition, jboolean bypass, jfloatArray outTel
) {
    if (!h || !lArr || !rArr || count <= 0) return 0.0f;
    auto* p = reinterpret_cast<kobir_v2::ProDsDsp*>(h);
    jfloat tel[4]{};
    jfloat worst = 0.0f;
    for (jint off = 0, rem = count; rem > 0;) {
        jint chunk = std::min(rem, kMaxV2Scratch);
        env->GetFloatArrayRegion(lArr, off, chunk, tV2L);
        env->GetFloatArrayRegion(rArr, off, chunk, tV2R);
        jfloat gr = p->processBlock(tV2L, tV2R, chunk, threshDb, rangeDb, hpHz, lpHz,
                                    singleVocal == JNI_TRUE, splitBand == JNI_TRUE, channelMode,
                                    link, lookaheadMs, oversampling, inDb, outDb,
                                    audition == JNI_TRUE, bypass == JNI_TRUE, tel);
        if (gr < worst) worst = gr;
        env->SetFloatArrayRegion(lArr, off, chunk, tV2L);
        env->SetFloatArrayRegion(rArr, off, chunk, tV2R);
        off += chunk; rem -= chunk;
    }
    if (outTel && env->GetArrayLength(outTel) >= 4) env->SetFloatArrayRegion(outTel, 0, 4, tel);
    return worst;
}

JNIEXPORT jfloat JNICALL Java_com_example_audio_KobirV2NativeBridge_processClarityAi(
    JNIEnv* env, jobject, jlong h, jfloatArray lArr, jfloatArray rArr, jint count,
    jfloat amount, jint model, jboolean doubleMode, jfloat width,
    jboolean auditionOrig, jboolean bypass, jfloatArray outTel
) {
    if (!h || !lArr || !rArr || count <= 0) return 0.0f;
    auto* p = reinterpret_cast<kobir_v2::ClarityAiDsp*>(h);
    jfloat tel[5]{};
    jfloat worst = 0.0f;
    for (jint off = 0, rem = count; rem > 0;) {
        jint chunk = std::min(rem, kMaxV2Scratch);
        env->GetFloatArrayRegion(lArr, off, chunk, tV2L);
        env->GetFloatArrayRegion(rArr, off, chunk, tV2R);
        jfloat gr = p->processBlock(tV2L, tV2R, chunk, amount, model, doubleMode == JNI_TRUE,
                                    width, auditionOrig == JNI_TRUE, bypass == JNI_TRUE, tel);
        if (gr < worst) worst = gr;
        env->SetFloatArrayRegion(lArr, off, chunk, tV2L);
        env->SetFloatArrayRegion(rArr, off, chunk, tV2R);
        off += chunk; rem -= chunk;
    }
    if (outTel && env->GetArrayLength(outTel) >= 5) env->SetFloatArrayRegion(outTel, 0, 5, tel);
    return worst;
}

JNIEXPORT jfloat JNICALL Java_com_example_audio_KobirV2NativeBridge_processTubeCl1b(
    JNIEnv* env, jobject, jlong h, jfloatArray lArr, jfloatArray rArr, jint count,
    jfloat inGainDb, jfloat makeupGainDb, jfloat outGainDb, jfloat ratio,
    jfloat threshDb, jfloat attMs, jfloat relSec, jint arMode,
    jfloat scHpHz, jboolean scListen, jboolean midSide, jfloat link, jfloat mix,
    jfloat drive, jfloat even, jfloat odd, jfloat analogNoise,
    jboolean satBypass, jboolean bypass, jfloatArray outTel
) {
    if (!h || !lArr || !rArr || count <= 0) return 0.0f;
    auto* p = reinterpret_cast<kobir_v2::TubeCl1bDsp*>(h);
    jfloat tel[4]{};
    jfloat worst = 0.0f;
    for (jint off = 0, rem = count; rem > 0;) {
        jint chunk = std::min(rem, kMaxV2Scratch);
        env->GetFloatArrayRegion(lArr, off, chunk, tV2L);
        env->GetFloatArrayRegion(rArr, off, chunk, tV2R);
        jfloat gr = p->processBlock(tV2L, tV2R, chunk, inGainDb, makeupGainDb, outGainDb, ratio,
                                    threshDb, attMs, relSec, arMode, scHpHz, scListen == JNI_TRUE,
                                    midSide == JNI_TRUE, link, mix, drive, even, odd, analogNoise,
                                    satBypass == JNI_TRUE, bypass == JNI_TRUE, tel);
        if (gr < worst) worst = gr;
        env->SetFloatArrayRegion(lArr, off, chunk, tV2L);
        env->SetFloatArrayRegion(rArr, off, chunk, tV2R);
        off += chunk; rem -= chunk;
    }
    if (outTel && env->GetArrayLength(outTel) >= 4) env->SetFloatArrayRegion(outTel, 0, 4, tel);
    return worst;
}

JNIEXPORT void JNICALL Java_com_example_audio_KobirV2NativeBridge_processFreshAir(
    JNIEnv* env, jobject, jlong h, jfloatArray lArr, jfloatArray rArr, jint count,
    jfloat inGainDb, jfloat midAir, jfloat highAir, jfloat trimDb,
    jboolean harmOn, jfloat harmAmt, jboolean midSide, jfloat mix,
    jboolean bypass, jfloatArray outTel
) {
    if (!h || !lArr || !rArr || count <= 0) return;
    auto* p = reinterpret_cast<kobir_v2::FreshAirDsp*>(h);
    jfloat tel[5]{};
    for (jint off = 0, rem = count; rem > 0;) {
        jint chunk = std::min(rem, kMaxV2Scratch);
        env->GetFloatArrayRegion(lArr, off, chunk, tV2L);
        env->GetFloatArrayRegion(rArr, off, chunk, tV2R);
        p->processBlock(tV2L, tV2R, chunk, inGainDb, midAir, highAir, trimDb,
                        harmOn == JNI_TRUE, harmAmt, midSide == JNI_TRUE, mix,
                        bypass == JNI_TRUE, tel);
        env->SetFloatArrayRegion(lArr, off, chunk, tV2L);
        env->SetFloatArrayRegion(rArr, off, chunk, tV2R);
        off += chunk; rem -= chunk;
    }
    if (outTel && env->GetArrayLength(outTel) >= 5) env->SetFloatArrayRegion(outTel, 0, 5, tel);
}

JNIEXPORT void JNICALL Java_com_example_audio_KobirV2NativeBridge_processVintageVerb(
    JNIEnv* env, jobject, jlong h, jfloatArray lArr, jfloatArray rArr, jint count,
    jfloat mixPct, jfloat preMs, jfloat decaySec, jfloat sizePct,
    jfloat attackPct, jfloat earlyDiffPct, jfloat lateDiffPct,
    jfloat modRateHz, jfloat modDepthPct, jfloat highFreqHz, jfloat highShelfDb,
    jfloat bassFreqHz, jfloat bassMult, jfloat lowCutHz, jfloat highCutHz,
    jboolean preEq, jfloat widthPct, jint colorMode, jfloat colorBwHz,
    jfloat algoSizeScale, jfloat algoModScale, jfloat algoDampBias,
    jfloat algoChaos, jfloat algoEarlyMix, jboolean isNonlinear, jboolean isDirty,
    jboolean bypass
) {
    if (!h || !lArr || !rArr || count <= 0) return;
    auto* p = reinterpret_cast<kobir_v2::VintageVerbDsp*>(h);
    for (jint off = 0, rem = count; rem > 0;) {
        jint chunk = std::min(rem, kMaxV2Scratch);
        env->GetFloatArrayRegion(lArr, off, chunk, tV2L);
        env->GetFloatArrayRegion(rArr, off, chunk, tV2R);
        p->processBlock(tV2L, tV2R, chunk, mixPct, preMs, decaySec, sizePct,
                        attackPct, earlyDiffPct, lateDiffPct, modRateHz, modDepthPct,
                        highFreqHz, highShelfDb, bassFreqHz, bassMult, lowCutHz, highCutHz,
                        preEq == JNI_TRUE, widthPct, colorMode, colorBwHz,
                        algoSizeScale, algoModScale, algoDampBias, algoChaos, algoEarlyMix,
                        isNonlinear == JNI_TRUE, isDirty == JNI_TRUE, bypass == JNI_TRUE);
        env->SetFloatArrayRegion(lArr, off, chunk, tV2L);
        env->SetFloatArrayRegion(rArr, off, chunk, tV2R);
        off += chunk; rem -= chunk;
    }
}

JNIEXPORT void JNICALL Java_com_example_audio_KobirV2NativeBridge_processHDelay(
    JNIEnv* env, jobject, jlong h, jfloatArray lArr, jfloatArray rArr, jint count,
    jfloat targetMs, jfloat fbPct, jint stereoMode,
    jfloat modDepthPct, jfloat modRateKnob, jfloat hpHz, jfloat lpHz,
    jboolean lofi, jint analogMode, jfloat duckPct, jboolean freeze,
    jfloat mixPct, jfloat outDb, jboolean bypass, jfloatArray outTel
) {
    if (!h || !lArr || !rArr || count <= 0) return;
    auto* p = reinterpret_cast<kobir_v2::HDelayDsp*>(h);
    jfloat tel[2]{};
    for (jint off = 0, rem = count; rem > 0;) {
        jint chunk = std::min(rem, kMaxV2Scratch);
        env->GetFloatArrayRegion(lArr, off, chunk, tV2L);
        env->GetFloatArrayRegion(rArr, off, chunk, tV2R);
        p->processBlock(tV2L, tV2R, chunk, targetMs, fbPct, stereoMode,
                        modDepthPct, modRateKnob, hpHz, lpHz, lofi == JNI_TRUE,
                        analogMode, duckPct, freeze == JNI_TRUE, mixPct, outDb,
                        bypass == JNI_TRUE, tel);
        env->SetFloatArrayRegion(lArr, off, chunk, tV2L);
        env->SetFloatArrayRegion(rArr, off, chunk, tV2R);
        off += chunk; rem -= chunk;
    }
    if (outTel && env->GetArrayLength(outTel) >= 2) env->SetFloatArrayRegion(outTel, 0, 2, tel);
}

JNIEXPORT jfloat JNICALL Java_com_example_audio_KobirV2NativeBridge_processMasterLevel(
    JNIEnv* env, jobject, jlong h, jfloatArray lArr, jfloatArray rArr, jint count,
    jfloat inTrimDb, jfloat gainAppliedDb, jfloat ceilingDbtp,
    jfloat edgeRoundPct, jint ditherBits, jint osFactor,
    jboolean extMomentary, jboolean bypass, jfloatArray outTel
) {
    if (!h || !lArr || !rArr || count <= 0) return 0.0f;
    auto* p = reinterpret_cast<kobir_v2::MasterLevelDsp*>(h);
    jfloat tel[6]{};
    jfloat worst = 0.0f;
    for (jint off = 0, rem = count; rem > 0;) {
        jint chunk = std::min(rem, kMaxV2Scratch);
        env->GetFloatArrayRegion(lArr, off, chunk, tV2L);
        env->GetFloatArrayRegion(rArr, off, chunk, tV2R);
        jfloat gr = p->processBlock(tV2L, tV2R, chunk, inTrimDb, gainAppliedDb, ceilingDbtp,
                                    edgeRoundPct, ditherBits, osFactor,
                                    extMomentary == JNI_TRUE, bypass == JNI_TRUE, tel);
        if (gr < worst) worst = gr;
        env->SetFloatArrayRegion(lArr, off, chunk, tV2L);
        env->SetFloatArrayRegion(rArr, off, chunk, tV2R);
        off += chunk; rem -= chunk;
    }
    if (outTel && env->GetArrayLength(outTel) >= 6) env->SetFloatArrayRegion(outTel, 0, 6, tel);
    return worst;
}

} // extern "C"
