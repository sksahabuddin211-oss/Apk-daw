#pragma once
#include <array>
#include <cmath>
#include <cstdint>
#include <vector>

namespace kobir_v2 {

constexpr double kPi = 3.14159265358979323846;

inline double flushDenorm(double x) noexcept {
    return (std::fabs(x) < 1e-24) ? 0.0 : x;
}

inline double fastTanh(double x) noexcept {
    if (x > 3.0) return 1.0;
    if (x < -3.0) return -1.0;
    const double x2 = x * x;
    return x * (27.0 + x2) / (27.0 + 9.0 * x2);
}

struct Biquad {
    double b0 = 1.0, b1 = 0.0, b2 = 0.0, a1 = 0.0, a2 = 0.0;
    double z1 = 0.0, z2 = 0.0;
    void setHighPass(double fc, double sr, double q = 0.7071) noexcept;
    void setLowPass(double fc, double sr, double q = 0.7071) noexcept;
    void setHighShelf(double fc, double gainDb, double sr, double slope = 0.9) noexcept;
    void setPeaking(double fc, double gainDb, double q, double sr) noexcept;
    void copyFrom(const Biquad& o) noexcept { b0=o.b0; b1=o.b1; b2=o.b2; a1=o.a1; a2=o.a2; }
    void reset() noexcept { z1 = 0.0; z2 = 0.0; }
    inline double process(double x) noexcept {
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
                       bool singleVocal, bool splitBand, int channelMode, float link,
                       float lookaheadMs, int oversampling, float inDb, float outDb,
                       bool audition, bool bypass, float* outTel);
private:
    double sr_ = 48000.0, lastHp_ = -1.0, lastLp_ = -1.0;
    Biquad scHpL_, scHpR_, scLpL_, scLpR_, splitHpL_, splitHpR_;
    std::vector<float> laL_, laR_;
    int laIdx_ = 0;
    double envL_ = 0.0, envR_ = 0.0, rmsL_ = 0.0, rmsR_ = 0.0;
    double smoothGrL_ = 1.0, smoothGrR_ = 1.0;
    double smoothInG_ = 1.0, smoothOutG_ = 1.0, smoothBypass_ = 1.0;
    bool init_ = false;
    float peakHoldDb_ = -60.0f;
};

// 2. KOBIR CLARITY AI — 256-pt COLA sqrt-Hann Overlap-Add STFT Voice Separator
class ClarityAiDsp {
public:
    static constexpr int kFft = 256;
    static constexpr int kHop = 128;
    static constexpr int kBins = kFft / 2 + 1;
    explicit ClarityAiDsp(double sr = 48000.0);
    void setSampleRate(double sr) noexcept;
    void reset() noexcept;
    float processBlock(float* l, float* r, int count, float amount, int model,
                       bool doubleMode, float width, bool auditionOrig, bool bypass, float* outTel);
private:
    struct Ch {
        float inRing[kFft]{};
        float outRing[kFft]{};
        float re[kFft]{};
        float im[kFft]{};
        float mag[kBins]{};
        float noiseFloor[kBins]{};
        float prevGain[kBins]{};
        float hidden[kBins]{};
        float outMag[kBins]{};
    };
    void fftInPlace(float* re, float* im, bool inverse) const noexcept;
    void analyzeAndMask(Ch& ch, float amount, int model, const float* sharedMask) noexcept;

    double sr_ = 48000.0;
    float win_[kFft]{};
    float twCos_[kFft / 2]{};
    float twSin_[kFft / 2]{};
    float wBroad_[kBins]{}, wDeep_[kBins]{}, wEco_[kBins]{};
    float dryDelayL_[kFft]{}, dryDelayR_[kFft]{};
    int dryDelayIdx_ = 0;
    int bootstrapHops_ = 0;
    Ch chL_, chR_;
    int hopPos_ = 0;
    float smoothAmt_ = 0.0f, smoothBypass_ = 0.0f;
    bool vadActive_ = false;
    float aiActivity_ = 0.0f;
};

// 3. KOBIR TUBE-CL1B — Dual-Stage Optical Tube Vocal Compressor
class TubeCl1bDsp {
public:
    explicit TubeCl1bDsp(double sr = 48000.0);
    void setSampleRate(double sr) noexcept;
    float processBlock(float* l, float* r, int count,
                       float inGainDb, float makeupGainDb, float outGainDb, float ratio,
                       float threshDb, float attMs, float relSec, int arMode,
                       float scHpHz, bool scListen, bool midSide, float link, float mix,
                       float drive, float even, float odd, float analogNoise,
                       bool satBypass, bool bypass, float* outTel);
private:
    double sr_ = 48000.0, lastScHp_ = -1.0;
    Biquad scHpL_, scHpR_;
    double fastL_ = 0.0, slowL_ = 0.0, fastR_ = 0.0, slowR_ = 0.0;
    double targetGL_ = 1.0, targetGR_ = 1.0, smoothGL_ = 1.0, smoothGR_ = 1.0;
    double smoothMakeup_ = 1.0, smoothMix_ = 1.0, smoothBypass_ = 1.0;
    bool init_ = false;
    uint32_t rng_ = 0x13579BDFu;
    float vuInDb_ = -20.0f, vuOutDb_ = -20.0f, vuCompDb_ = 0.0f;
};

// 4. KOBIR FRESH AIR — Parallel Dynamic Air & Harmonic Enhancer
class FreshAirDsp {
public:
    explicit FreshAirDsp(double sr = 48000.0);
    void setSampleRate(double sr) noexcept;
    void processBlock(float* l, float* r, int count,
                      float inGainDb, float midAir, float highAir, float trimDb,
                      bool harmOn, float harmAmt, bool midSide, float mix,
                      bool bypass, float* outTel);
private:
    double sr_ = 48000.0;
    bool filtersReady_ = false;
    Biquad mHpL_, mHpR_, mPkL_, mPkR_, hHpL_, hHpR_, hShL_, hShR_;
    double mEnv_ = 0.0, hEnv_ = 0.0;
    double smoothMid_ = 0.2, smoothHigh_ = 0.3, smoothTrim_ = 1.0, smoothMix_ = 1.0, smoothBypass_ = 1.0;
    bool init_ = false;
    float peakHoldDb_ = -60.0f;
};

// 5. KOBIR VINTAGE VERB — Studio 8-Ch Householder FDN + 4-Stage All-Pass Diffusion Reverb
class VintageVerbDsp {
public:
    explicit VintageVerbDsp(double sr = 48000.0);
    void setSampleRate(double sr);
    void processBlock(float* l, float* r, int count,
                      float mixPct, float preMs, float decaySec, float sizePct,
                      float attackPct, float earlyDiffPct, float lateDiffPct,
                      float modRateHz, float modDepthPct, float highFreqHz, float highShelfDb,
                      float bassFreqHz, float bassMult, float lowCutHz, float highCutHz,
                      bool preEq, float widthPct, int colorMode, float colorBwHz,
                      float algoSizeScale, float algoModScale, float algoDampBias,
                      float algoChaos, float algoEarlyMix, bool isNonlinear, bool isDirty,
                      bool bypass);
private:
    void allocate();
    double processAp(std::vector<float>& buf, int& idx, double x, double g) noexcept;
    static constexpr int kLines = 8;
    static constexpr int kAp = 4;
    double sr_ = 48000.0;
    std::vector<float> preL_, preR_;
    int preIdx_ = 0;
    std::vector<float> fdn_[kLines];
    int fdnIdx_[kLines]{};
    double fdnLp_[kLines]{}, fdnBass_[kLines]{}, fdnOut_[kLines]{};
    double lfoPh_[kLines]{}, lfoMod_[kLines]{}, lfoStep_[kLines]{};
    double lineGains_[kLines]{}, targetLen_[kLines]{}, smoothLen_[kLines]{};
    std::vector<float> apL_[kAp], apR_[kAp];
    int apIdxL_[kAp]{}, apIdxR_[kAp]{};
    double lastDecay_ = -1.0, lastSize_ = -1.0, lastScale_ = -1.0;
    double smoothDry_ = 0.707, smoothWet_ = 0.707, smoothPre_ = 0.0, smoothWidth_ = 1.0, smoothBypass_ = 1.0;
    double v70LpL_ = 0.0, v70LpR_ = 0.0;
    Biquad lcL_, lcR_, hcL_, hcR_;
    double lastLc_ = -1.0, lastHc_ = -1.0;
    bool init_ = false;
};

// 6. KOBIR H-DELAY — Hybrid Analog/Digital Cubic-Hermite Stereo Delay
class HDelayDsp {
public:
    explicit HDelayDsp(double sr = 48000.0);
    void setSampleRate(double sr);
    void processBlock(float* l, float* r, int count,
                      float targetMs, float fbPct, int stereoMode,
                      float modDepthPct, float modRateKnob, float hpHz, float lpHz,
                      bool lofi, int analogMode, float duckPct, bool freeze,
                      float mixPct, float outDb, bool bypass, float* outTel);
private:
    double readCubic(const std::vector<float>& buf, double delaySmp) const noexcept;
    double analogColor(double x, int mode) const noexcept;
    double sr_ = 48000.0, lastHp_ = -1.0, lastLp_ = -1.0;
    std::vector<float> bL_, bR_;
    int wIdx_ = 0;
    double smoothDelay_ = 15360.0, smoothFb_ = 0.35, smoothMix_ = 0.3, smoothOut_ = 1.0, smoothBypass_ = 1.0;
    double lfoPh_ = 0.0, modL_ = 0.0, modR_ = 0.0, modStepL_ = 0.0, modStepR_ = 0.0;
    double lofiL_ = 0.0, lofiR_ = 0.0, duckEnv_ = 0.0;
    uint32_t rng_ = 0x2468ACE1u;
    Biquad hpL_, hpR_, lpL_, lpR_;
    bool init_ = false;
    float meterVuDb_ = -48.0f;
};

// 7. KOBIR MASTER LEVEL — ITU-R BS.1770 LUFS & Lookahead True-Peak Limiter
class MasterLevelDsp {
public:
    explicit MasterLevelDsp(double sr = 48000.0);
    void setSampleRate(double sr);
    void resetMeasurements() noexcept;
    float processBlock(float* l, float* r, int count,
                       float inTrimDb, float gainAppliedDb, float ceilingDbtp,
                       float edgeRoundPct, int ditherBits, int osFactor,
                       bool extMomentary, bool bypass, float* outTel);
private:
    void setupKWeighting() noexcept;
    void recomputeIntegrated() noexcept;
    double tpdf() noexcept;
    double sr_ = 48000.0;
    int laSamples_ = 283;
    std::vector<float> laL_, laR_;
    int laIdx_ = 0;
    double prevL_ = 0.0, prevR_ = 0.0, limG_ = 1.0;
    double smoothTrim_ = 1.0, smoothBypass_ = 1.0;
    bool init_ = false;
    int blockFrames_ = 4800, blockCounter_ = 0;
    double blockAccum_ = 0.0;
    double blockHist_[30]{};
    int histIdx_ = 0, histCount_ = 0;
    double allBlocks_[600]{};
    int allIdx_ = 0, allCount_ = 0, lufsTick_ = 0;
    double errL_ = 0.0, errR_ = 0.0;
    uint32_t rng_ = 0x5A5A3C3Cu;
    Biquad kShL_, kShR_, kHpL_, kHpR_;
    float vuL_ = -24.0f, vuR_ = -24.0f, mom_ = -60.0f, st_ = -60.0f, integ_ = -60.0f, outTp_ = -60.0f;
};

} // namespace kobir_v2
