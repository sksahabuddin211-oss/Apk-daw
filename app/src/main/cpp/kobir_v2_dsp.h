#pragma once
#include <array>
#include <cmath>
#include <cstdint>
#include <vector>

struct DenoiseState; // Global C struct from Xiph.Org rnnoise.h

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
    double lastSplitGrL_ = 0.0, lastSplitGrR_ = 0.0;
    Biquad scHp1L_, scHp2L_, scHp1R_, scHp2R_;
    Biquad scLp1L_, scLp2L_, scLp1R_, scLp2R_;
    Biquad bodyLpL_, bodyLpR_;
    Biquad splitBellL_, splitBellR_;
    std::vector<float> laL_, laR_;
    int laIdx_ = 0;
    double prevDetL_ = 0.0, prevDetR_ = 0.0;
    double envL_ = 0.0, envR_ = 0.0, bodyEnvL_ = 0.0, bodyEnvR_ = 0.0;
    double smoothGrL_ = 1.0, smoothGrR_ = 1.0;
    double smoothInG_ = 1.0, smoothOutG_ = 1.0, smoothBypass_ = 1.0;
    bool init_ = false;
    float peakHoldDb_ = -60.0f;
};

// 2. KOBIR CLARITY AI ⭐ — Real Xiph.Org RNNoise Neural Voice-Over Separator
//    with sample-exact 2-frame dry latency alignment, linked stereo SINGLE mode,
//    VAD-gated room De-Reverb, air-preserving crossover, and real 512-pt FFT spectrum.
class ClarityAiDsp {
public:
    static constexpr int kFrame = 480;     // 10 ms @ 48 kHz (RNNoise native frame)
    static constexpr int kFft = 512;       // Real FFT for UI spectrum display
    static constexpr int kBins = kFft / 2 + 1;
    static constexpr int kSpecBins = 40;
    explicit ClarityAiDsp(double sr = 48000.0);
    ~ClarityAiDsp();
    ClarityAiDsp(const ClarityAiDsp&) = delete;
    ClarityAiDsp& operator=(const ClarityAiDsp&) = delete;

    void setSampleRate(double sr) noexcept;
    void reset() noexcept;
    float processBlock(float* l, float* r, int count, float amount, int model,
                       bool doubleMode, float width, bool auditionOrig, bool bypass, float* outTel);
    void getSpectrum(float* outClean, float* outRemoved, int count) const noexcept;
private:
    void initFftTables() noexcept;
    void fftInPlace(float* re, float* im) const noexcept;
    void processRnnFrame(bool doubleMode) noexcept;
    void updateSpectrum() noexcept;
    void processSample48k(float rawL, float rawR, float& wetL, float& wetR,
                          float& alignedDryL, float& alignedDryR, bool doubleMode) noexcept;

    double sr_ = 48000.0;
    bool needResample_ = false;
    double rsRatio_ = 1.0;        // 48000.0 / sr_
    double rsInPhase_ = 0.0;
    double rsOutPhase_ = 0.0;
    float rsPrevInL_ = 0.0f, rsPrevInR_ = 0.0f;
    static constexpr int kRsRing = 2048;
    float rsOutRingL_[kRsRing]{}, rsOutRingR_[kRsRing]{};
    int rsOutWrite_ = 0, rsOutRead_ = 0;
    static constexpr int kDryMax = 2048;
    float rsDryRingL_[kDryMax]{}, rsDryRingR_[kDryMax]{};
    int rsDryIdx_ = 0, rsDryDelay_ = 960;

    ::DenoiseState* rnnL_ = nullptr;
    ::DenoiseState* rnnR_ = nullptr;

    // 48 kHz frame double-buffering + exact 2-frame (960-sample) dry alignment
    float inBufL_[kFrame]{}, inBufR_[kFrame]{};
    float outBufL_[kFrame]{}, outBufR_[kFrame]{};
    float dryNextL_[kFrame]{}, dryNextR_[kFrame]{}; // frame k being collected
    float dryPrevL_[kFrame]{}, dryPrevR_[kFrame]{}; // frame k-1 inside RNNoise analysis_mem
    float dryOutL_[kFrame]{}, dryOutR_[kFrame]{};   // frame k-2 == exact match to outBuf!
    float rnnIn_[kFrame]{}, rnnOut_[kFrame]{};
    float sideBuf_[kFrame]{};
    float frameGainRatio_ = 1.0f;
    float lastFrameGainRatio_ = 1.0f;
    bool monoLike_ = true;
    int framePos_ = 0;
    int warmupFrames_ = 0;

    // Real 512-pt Hann FFT tables & logarithmic bin mapping for UI spectrum
    float fftWin_[kFft]{};
    float twCos_[kFft / 2]{};
    float twSin_[kFft / 2]{};
    float fftRe_[kFft]{}, fftIm_[kFft]{};
    float magDry_[kBins]{}, magWet_[kBins]{};
    int specLo_[kSpecBins]{}, specHi_[kSpecBins]{};
    float specClean_[kSpecBins]{};
    float specRemoved_[kSpecBins]{};

    // High-end air preservation filter state (1-pole HP ~9.5 kHz)
    float airLpStateL_ = 0.0f, airLpStateR_ = 0.0f;
    float airAlpha_ = 0.55f;

    // Neural VAD, adaptive room de-reverb & smoothers
    float vadProb_ = 0.0f;
    float vadSmooth_ = 0.0f;
    int vadHoldSamples_ = 0;
    float deReverbGain_ = 1.0f;
    float smoothAmt_ = 0.0f;
    float smoothBypass_ = 0.0f;
    float aiActivity_ = 0.0f;
    float lastFrameGrDb_ = 0.0f;
    float lastInRms_ = 0.0f, lastOutRms_ = 0.0f;
};

// 4. KOBIR FRESH AIR — PC-Grade Phase-Matched Dynamic Air & 2x Oversampled Harmonic Exciter
class FreshAirDsp {
public:
    explicit FreshAirDsp(double sr = 48000.0);
    void setSampleRate(double sr) noexcept;
    void processBlock(float* l, float* r, int count,
                      float inGainDb, float midAir, float highAir, float trimDb,
                      bool harmOn, float harmAmt, bool midSide, float mix,
                      int flavor, bool sibilanceGuard, bool autoTrim, int oversampling,
                      bool bypass, float* outTel);
private:
    void updateFlavorFilters(int flavor) noexcept;
    double sr_ = 48000.0;
    bool filtersReady_ = false;
    int lastFlavor_ = -1;
    // Phase-gentle Dolby-A / Maag style air shaping filters
    Biquad mHpL_, mHpR_, mPkL_, mPkR_, hHpL_, hHpR_, hShL_, hShR_;
    // Smart 5.2–8.8 kHz sibilance detector (S/SH/CH dynamic air guard)
    Biquad sibHp_, sibLp_;
    // 2x oversampling anti-alias low-pass filters (running at 2*sr)
    Biquad osLpL_, osLpR_;
    double prevAddL_ = 0.0, prevAddR_ = 0.0;
    // 1st-order DC blocker eliminating asymmetric tube harmonic DC offset
    double dcX1L_ = 0.0, dcY1L_ = 0.0, dcX1R_ = 0.0, dcY1R_ = 0.0;
    double mEnv_ = 0.0, hEnv_ = 0.0, sibEnv_ = 0.0;
    double rmsDry_ = 0.0, rmsWet_ = 0.0, autoGain_ = 1.0;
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
