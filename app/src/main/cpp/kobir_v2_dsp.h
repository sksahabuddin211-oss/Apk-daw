#pragma once
#include <cmath>
#include <cstdint>
#include <vector>

namespace kobir_v2 {

constexpr double kPi = 3.14159265358979323846;

inline double flushDenorm(double x) {
    return (std::abs(x) < 1e-24) ? 0.0 : x;
}

struct Biquad {
    double b0 = 1.0, b1 = 0.0, b2 = 0.0, a1 = 0.0, a2 = 0.0;
    double z1 = 0.0, z2 = 0.0;
    void setHighPass(double fc, double sr, double q = 0.7071);
    void setLowPass(double fc, double sr, double q = 0.7071);
    void setHighShelf(double fc, double gainDb, double sr, double slope = 0.9);
    void setPeaking(double fc, double gainDb, double q, double sr);
    void copyFrom(const Biquad& o) { b0=o.b0; b1=o.b1; b2=o.b2; a1=o.a1; a2=o.a2; }
    inline double process(double x) {
        double y = b0 * x + z1;
        z1 = flushDenorm(b1 * x - a1 * y + z2);
        z2 = flushDenorm(b2 * x - a2 * y);
        return y;
    }
};

// 1. KOBIR PRO-DS — Intelligent Wide/Split-Band De-Esser
class ProDsDsp {
public:
    explicit ProDsDsp(double sr = 48000.0);
    void setSampleRate(double sr);
    float processBlock(float* l, float* r, int count,
                       float threshDb, float rangeDb, float hpHz, float lpHz,
                       bool singleVocal, bool splitBand, float link, float lookaheadMs,
                       float inDb, float outDb, bool audition, bool bypass);
private:
    double sr_ = 48000.0, lastHp_ = -1.0, lastLp_ = -1.0;
    Biquad scHpL_, scHpR_, scLpL_, scLpR_, splitHpL_, splitHpR_;
    std::vector<float> laL_, laR_;
    int laIdx_ = 0;
    double envL_ = 0.0, envR_ = 0.0, rmsL_ = 0.0, rmsR_ = 0.0;
    double grL_ = 1.0, grR_ = 1.0;
};

// 2. KOBIR CLARITY AI — Offline Spectral Masking Voice Separator
class ClarityAiDsp {
public:
    explicit ClarityAiDsp(double sr = 48000.0);
    void reset();
    float processBlock(float* l, float* r, int count, float amount, int model, bool doubleMode, float width, bool bypass);
private:
    double sr_ = 48000.0;
    Biquad hpL_, hpR_, lpL_, lpR_;
    double noiseEnvL_ = 0.002, noiseEnvR_ = 0.002;
};

// 3. KOBIR TUBE-CL1B — Optical Tube Compressor
class TubeCl1bDsp {
public:
    explicit TubeCl1bDsp(double sr = 48000.0);
    float processBlock(float* l, float* r, int count,
                       float gainDb, float ratio, float threshDb, float attMs, float relSec,
                       int arMode, float scHpHz, float link, float mix,
                       float drive, float even, float odd, bool satBypass, bool bypass);
private:
    double sr_ = 48000.0, lastScHp_ = -1.0;
    Biquad scHpL_, scHpR_;
    double fastL_ = 0.0, slowL_ = 0.0, fastR_ = 0.0, slowR_ = 0.0;
    double gL_ = 1.0, gR_ = 1.0;
};

// 4. KOBIR FRESH AIR — Parallel Dynamic Air & Harmonic Enhancer
class FreshAirDsp {
public:
    explicit FreshAirDsp(double sr = 48000.0);
    void processBlock(float* l, float* r, int count,
                      float midAir, float highAir, float trimDb,
                      bool harmOn, float harmAmt, float mix, bool bypass);
private:
    double sr_ = 48000.0;
    Biquad mHpL_, mHpR_, mPkL_, mPkR_, hHpL_, hHpR_, hShL_, hShR_;
    double mEnv_ = 0.0, hEnv_ = 0.0;
};

// 5. KOBIR VINTAGE VERB — 8-Channel Householder FDN Algorithmic Reverb
class VintageVerbDsp {
public:
    explicit VintageVerbDsp(double sr = 48000.0);
    void processBlock(float* l, float* r, int count,
                      float mixPct, float preMs, float decaySec, float highHz, float sizePct,
                      float modRate, float modDepth, float widthPct, int colorMode, bool bypass);
private:
    static constexpr int kLines = 8;
    double sr_ = 48000.0;
    std::vector<float> preL_, preR_;
    int preIdx_ = 0, holdCnt_ = 0;
    double holdL_ = 0.0, holdR_ = 0.0;
    std::vector<float> bufs_[kLines];
    int idx_[kLines]{};
    double lp_[kLines]{}, ph_[kLines]{};
};

// 6. KOBIR H-DELAY — Hybrid Cubic Fractional Stereo Delay
class HDelayDsp {
public:
    explicit HDelayDsp(double sr = 48000.0);
    void processBlock(float* l, float* r, int count,
                      float delayMs, float fbPct, int stereoMode, float modDepth, float modRate,
                      float hpHz, float lpHz, bool lofi, int analogMode, float mixPct, float outDb, bool bypass);
private:
    double sr_ = 48000.0, lastHp_ = -1.0, lastLp_ = -1.0, smoothSmp_ = 15360.0, lfo_ = 0.0;
    std::vector<float> bL_, bR_;
    int wIdx_ = 0, lofiCnt_ = 0;
    double lofiL_ = 0.0, lofiR_ = 0.0;
    Biquad hpL_, hpR_, lpL_, lpR_;
};

// 7. KOBIR MASTER LEVEL — ITU-R BS.1770 LUFS & True Peak Brickwall Limiter
class MasterLevelDsp {
public:
    explicit MasterLevelDsp(double sr = 48000.0);
    float processBlock(float* l, float* r, int count,
                       float inTrimDb, float gainAppliedDb, float ceilingDbtp,
                       float edgeRoundPct, int ditherBits, int osFactor, bool bypass);
private:
    double sr_ = 48000.0, prevL_ = 0.0, prevR_ = 0.0, limG_ = 1.0, errL_ = 0.0, errR_ = 0.0;
    std::vector<float> laL_, laR_;
    int laIdx_ = 0;
    uint32_t rng_ = 0x5A5A3C3C;
    Biquad kShL_, kShR_, kHpL_, kHpR_;
};

} // namespace kobir_v2
