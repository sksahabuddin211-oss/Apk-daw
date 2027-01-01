#pragma once
#include <array>
#include <cmath>
#include <cstdint>
#include <vector>
#include "kobir_v2_dsp.h"

namespace kobir_rack {

using kobir_v2::Biquad;
using kobir_v2::kPi;
using kobir_v2::flushDenorm;
using kobir_v2::fastTanh;

// 20 Native C++17 Pro Rack Plugins (exact ordinals mirrored in Kotlin ProRackKind)
enum class RackKind : int {
    FET_76 = 0,
    OPTO_2A = 1,
    PUNCH_2500 = 2,
    CONSOLE_BUS = 3,
    PRO_MB = 4,
    TRANSIENT = 5,
    GATE_X = 6,
    RESO_CLEAN = 7,
    TUBE_EQP1 = 8,
    BRIT_73 = 9,
    Q_550 = 10,
    TONE_TILT = 11,
    DOUBLER = 12,
    CHORUS_X = 13,
    FLANGER = 14,
    PHASER_74 = 15,
    TAPE_J37 = 16,
    EXCITER = 17,
    IMAGER_MS = 18,
    VOCAL_RIDER = 19
};

struct ExtBiquad {
    double b0 = 1.0, b1 = 0.0, b2 = 0.0, a1 = 0.0, a2 = 0.0;
    double z1 = 0.0, z2 = 0.0;
    void setLowPass(double fc, double sr, double q = 0.7071) noexcept;
    void setHighPass(double fc, double sr, double q = 0.7071) noexcept;
    void setBandPass(double fc, double sr, double q = 1.4) noexcept;
    void setPeaking(double fc, double gainDb, double q, double sr) noexcept;
    void setLowShelf(double fc, double gainDb, double sr, double slope = 0.85) noexcept;
    void setHighShelf(double fc, double gainDb, double sr, double slope = 0.85) noexcept;
    void setAllPass(double fc, double sr, double q = 0.7071) noexcept;
    void copyFrom(const ExtBiquad& o) noexcept {
        b0 = o.b0; b1 = o.b1; b2 = o.b2; a1 = o.a1; a2 = o.a2;
    }
    void reset() noexcept { z1 = 0.0; z2 = 0.0; }
    inline double process(double x) noexcept {
        double y = b0 * x + z1;
        z1 = flushDenorm(b1 * x - a1 * y + z2);
        z2 = flushDenorm(b2 * x - a2 * y);
        return y;
    }
};

/**
 * Unified, zero-allocation real-time Native C++17 DSP processor implementing all 20
 * Kobir Studio Pro Rack plugins with smooth parameter ramping, denormal flushing,
 * and soft safety output limiting.
 */
class ProRackDsp {
public:
    ProRackDsp(int kind, double sr = 48000.0);
    void setSampleRate(double sr);
    void reset() noexcept;

    /**
     * Processes stereo audio in-place.
     * p[0..7] = plugin-specific musical parameters (matching Kotlin ProRackSpec).
     * mode    = discrete mode selector (e.g., ratio / speed / IPS).
     * flag0/1 = toggle switches (e.g., SC HPF, Link, Warm, Analog).
     * outTel[0..3] = { inDb, outDb, grOrModDb, clipFlag }.
     * Returns worst gain reduction in dB (<= 0).
     */
    float processBlock(float* l, float* r, int count,
                       const float p[8], int mode, bool flag0, bool flag1,
                       bool bypass, float* outTel);

private:
    void allocDelayBuffers();
    void updateCachedFilters(const float p[8], int mode, bool flag0, bool flag1);

    int kind_ = 0;
    double sr_ = 48000.0;

    // Smooth bypass & primary parameter followers
    double smoothBypass_ = 0.0;
    double sp_[8]{};
    bool init_ = false;

    // Shared dynamics / envelope states
    double envL_ = 0.0, envR_ = 0.0, envFast_ = 0.0, envSlow_ = 0.0;
    double grL_ = 1.0, grR_ = 1.0;
    double holdCounter_ = 0.0;
    bool gateOpen_ = false;
    double riderGain_ = 1.0;

    // Multiband / ResoClean 4-band states
    double mbEnv_[4]{};
    double mbGr_[4]{1.0, 1.0, 1.0, 1.0};

    // Modulation / LFO / PRNG states
    double lfoPhase_ = 0.0;
    double lfoPhase2_ = 0.0;
    uint32_t rng_ = 0x9E3779B9u;

    // Stereo filter banks (low overhead, reused cleanly per kind)
    ExtBiquad f0L_, f0R_, f1L_, f1R_, f2L_, f2R_, f3L_, f3R_;
    ExtBiquad f4L_, f4R_, f5L_, f5R_;
    ExtBiquad scL_, scR_;
    ExtBiquad apL_[6], apR_[6];
    double apLastL_ = 0.0, apLastR_ = 0.0;

    // 2x oversampled saturation memory (eliminates harmonic aliasing on analog plugins)
    double satPrevL_ = 0.0, satPrevR_ = 0.0;

    // Cached parameter values so biquad trig only recomputes when user turns a knob
    float lastP_[8]{-999.0f,-999.0f,-999.0f,-999.0f,-999.0f,-999.0f,-999.0f,-999.0f};
    int lastMode_ = -1;
    bool lastF0_ = false, lastF1_ = false;
    bool paramsSettled_ = false;

    // Delay buffers (allocated ONLY for time-based plugins: Doubler, Chorus, Flanger, Tape wow)
    std::vector<float> dBufL_, dBufR_;
    int dWrite_ = 0;

    // Telemetry smoothing
    float vuInDb_ = -60.0f, vuOutDb_ = -60.0f, vuGrDb_ = 0.0f;
};

} // namespace kobir_rack
