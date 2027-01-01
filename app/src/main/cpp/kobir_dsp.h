#pragma once

#include <cmath>
#include <algorithm>
#include <cstdint>

#if defined(__aarch64__)
#include <cstdint>
#elif defined(__x86_64__) || defined(_M_X64)
#include <xmmintrin.h>
#endif

namespace kobir {

/**
 * Enable hardware Flush-To-Zero (FTZ) to prevent CPU spikes from subnormal floats in IIR/reverb tails.
 */
inline void enableFlushDenormalsToZero() noexcept {
#if defined(__aarch64__)
    uint64_t fpcr = 0;
    __asm__ __volatile__("mrs %0, fpcr" : "=r"(fpcr));
    fpcr |= (1ULL << 24); // FZ bit
    __asm__ __volatile__("msr fpcr, %0" : : "r"(fpcr));
#elif defined(__x86_64__) || defined(_M_X64)
    _MM_SET_FLUSH_ZERO_MODE(_MM_FLUSH_ZERO_ON);
#endif
}

inline float sanitizeSample(float x) noexcept {
    if (!std::isfinite(x)) return 0.0f;
    if (std::fabs(x) < 1e-18f) return 0.0f;
    return x;
}

/**
 * Fast 1st-order DC blocking filter (~16-20 Hz high-pass) to eliminate offset clicks/thumps.
 */
struct StereoDcBlocker {
    float x1L = 0.0f, y1L = 0.0f;
    float x1R = 0.0f, y1R = 0.0f;
    float R = 0.9975f;

    void setSampleRate(float sr) noexcept {
        if (sr < 8000.0f) sr = 48000.0f;
        R = std::exp(-2.0f * 3.14159265f * 16.0f / sr);
    }

    void reset() noexcept {
        x1L = y1L = x1R = y1R = 0.0f;
    }

    inline void processStereo(float& l, float& r) noexcept {
        const float outL = l - x1L + R * y1L;
        x1L = l;
        y1L = sanitizeSample(outL);
        l = y1L;

        const float outR = r - x1R + R * y1R;
        x1R = r;
        y1R = sanitizeSample(outR);
        r = y1R;
    }
};

/**
 * Transparent soft-knee safety ceiling limiter to prevent digital clipping or crackles.
 * Linear up to ~0.92 (-0.7 dBFS), smoothly saturates toward 0.995 ceiling.
 */
inline float softClipSafety(float x) noexcept {
    x = sanitizeSample(x);
    constexpr float kThresh = 0.92f;
    constexpr float kKnee = 0.075f; // ceiling = 0.995
    const float ax = std::fabs(x);
    if (ax <= kThresh) return x;
    const float excess = (ax - kThresh) / kKnee;
    const float shaped = kThresh + kKnee * std::tanh(excess);
    return (x >= 0.0f) ? shaped : -shaped;
}

/**
 * Branch-free click-free wet/dry crossfade blending with smooth 1-pole parameter ramp.
 */
inline float applyCrossfadeBlend(
    float* __restrict left,
    float* __restrict right,
    const float* __restrict dryL,
    const float* __restrict dryR,
    int count,
    float smoothMix,
    float targetMix,
    float coeff
) noexcept {
    float m = smoothMix;
    for (int i = 0; i < count; ++i) {
        m += (targetMix - m) * coeff;
        const float dl = dryL[i];
        const float dr = dryR[i];
        float wl = left[i];
        float wr = right[i];
        if (!std::isfinite(wl)) wl = dl;
        if (!std::isfinite(wr)) wr = dr;
        left[i] = dl + (wl - dl) * m;
        right[i] = dr + (wr - dr) * m;
    }
    return m;
}

/**
 * SIMD-friendly stereo track accumulation with equal-power pan and linear gain ramp.
 */
inline void mixAndPanAccumulate(
    float* __restrict dstL,
    float* __restrict dstR,
    const float* __restrict srcL,
    const float* __restrict srcR,
    int count,
    float gainStart,
    float gainEnd,
    float panL,
    float panR
) noexcept {
    if (count <= 0) return;
    const float step = (gainEnd - gainStart) / static_cast<float>(count);
    float g = gainStart;
    for (int i = 0; i < count; ++i) {
        dstL[i] += srcL[i] * g * panL;
        dstR[i] += srcR[i] * g * panR;
        g += step;
    }
}

/**
 * Fast stereo DC-block + safety limiter pass returning L/R peak via pointers.
 */
inline void processMasterSafetyBlock(
    float* __restrict interleavedStereo,
    int frames,
    StereoDcBlocker& dc,
    float* outPeakL,
    float* outPeakR
) noexcept {
    float pkL = 0.0f;
    float pkR = 0.0f;
    for (int i = 0; i < frames; ++i) {
        float l = interleavedStereo[i * 2];
        float r = interleavedStereo[i * 2 + 1];
        dc.processStereo(l, r);
        l = softClipSafety(l);
        r = softClipSafety(r);
        interleavedStereo[i * 2] = l;
        interleavedStereo[i * 2 + 1] = r;
        const float al = std::fabs(l);
        const float ar = std::fabs(r);
        if (al > pkL) pkL = al;
        if (ar > pkR) pkR = ar;
    }
    if (outPeakL) *outPeakL = pkL;
    if (outPeakR) *outPeakR = pkR;
}

} // namespace kobir
