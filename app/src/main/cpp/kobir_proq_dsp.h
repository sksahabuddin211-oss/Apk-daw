#pragma once

#include <array>
#include <cmath>
#include <cstdint>
#include <vector>

namespace kobir {

static constexpr int kProQMaxBands = 24;
static constexpr int kProQMaxStages = 8; // up to 96 dB/oct (16th order)
static constexpr int kProQLinearFirTaps = 511; // high-res symmetric linear-phase FIR
static constexpr int kProQLinearFftSize = 1024; // 23.4 Hz resolution @ 48 kHz
static constexpr int kProQSubBlock = 16; // zipper-free dynamic EQ sub-block

enum class ProQMode : int {
    ZeroLatency = 0,
    NaturalPhase = 1,
    LinearPhase = 2,
    MinimumPhase = 3,
    DynamicEq = 4,
    SpectralDynamics = 5
};

enum class FilterType : int {
    Bell = 0,
    LowShelf = 1,
    HighShelf = 2,
    HighPass = 3,
    LowPass = 4,
    Notch = 5,
    BandPass = 6,
    TiltShelf = 7,
    AllPass = 8
};

enum class ChannelPlacement : int {
    Stereo = 0,
    Left = 1,
    Right = 2,
    Mid = 3,
    Side = 4
};

struct Biquad64 {
    double b0{1.0}, b1{0.0}, b2{0.0}, a1{0.0}, a2{0.0};
    double z1L{0.0}, z2L{0.0}, z1R{0.0}, z2R{0.0};

    inline double tickL(double x) noexcept {
        double y = b0 * x + z1L;
        z1L = b1 * x - a1 * y + z2L;
        z2L = b2 * x - a2 * y;
        if (std::fabs(z1L) < 1e-24) z1L = 0.0;
        if (std::fabs(z2L) < 1e-24) z2L = 0.0;
        return y;
    }

    inline double tickR(double x) noexcept {
        double y = b0 * x + z1R;
        z1R = b1 * x - a1 * y + z2R;
        z2R = b2 * x - a2 * y;
        if (std::fabs(z1R) < 1e-24) z1R = 0.0;
        if (std::fabs(z2R) < 1e-24) z2R = 0.0;
        return y;
    }

    void reset() noexcept { z1L = z2L = z1R = z2R = 0.0; }
    void setCoefficients(double nb0, double nb1, double nb2, double na1, double na2) noexcept {
        b0 = nb0; b1 = nb1; b2 = nb2; a1 = na1; a2 = na2;
    }
    double magnitudeDb(double freqHz, double sampleRate) const noexcept;
};

struct BandParams {
    bool enabled{false};
    bool solo{false};
    FilterType type{FilterType::Bell};
    double freqHz{1000.0};
    double gainDb{0.0};
    double q{1.0};
    int slopeDbOct{12};
    ChannelPlacement placement{ChannelPlacement::Stereo};
    bool dynEnabled{false};
    bool dynUpward{false};
    double dynThresholdDb{-22.0};
    double dynRangeDb{-6.0};
    double dynAttackMs{12.0};
    double dynReleaseMs{140.0};
    bool dynSidechain{false};
};

class KobirProQProcessor {
public:
    explicit KobirProQProcessor(double sampleRate = 48000.0);

    void setSampleRate(double sampleRate) noexcept;
    void setProcessingMode(ProQMode mode) noexcept;
    void setChannelModeMs(bool msMode) noexcept { msMode_ = msMode; }
    void setGlobalBypass(bool bypass) noexcept { globalBypass_ = bypass; }
    void setAutoGain(bool enabled) noexcept { autoGainEnabled_ = enabled; }
    void setOutputGainDb(double gainDb) noexcept;
    void setBand(int index, const BandParams& params) noexcept;
    void clearBand(int index) noexcept;
    void reset() noexcept;

    void processBlock(float* left, float* right, int frames,
                      const float* sidechainL = nullptr,
                      const float* sidechainR = nullptr) noexcept;

    double bandGainDeltaDb(int index) const noexcept;
    double stereoWidth() const noexcept { return stereoWidth_; }
    double worstDynGrDb() const noexcept { return worstDynGr_; }
    double autoGainDb() const noexcept;

private:
    void rebuildActiveBands() noexcept;
    void updateBandCoeffs(int idx, double dynDeltaDb, bool naturalPhase) noexcept;
    void updateAllBandCoeffs() noexcept;
    void updateOsFilter() noexcept;
    void rebuildLinearPhaseFir() noexcept;
    void fftInPlace(double* re, double* im, bool inverse) const noexcept;

    static void computeRbj(FilterType type, double freqHz, double gainDb, double q,
                            double sr, Biquad64& out) noexcept;
    static void computeFirstOrderCut(bool highPass, double freqHz, double sr, Biquad64& out) noexcept;
    static int computeCutStages(int slopeDbOct, bool& hasFirstOrder) noexcept;
    static double butterworthStageQ(int totalOrder, int stageIdx, bool hasFirstOrder) noexcept;

    double sampleRate_{48000.0};
    ProQMode mode_{ProQMode::ZeroLatency};
    bool msMode_{false};
    bool globalBypass_{false};
    bool autoGainEnabled_{false};
    double targetOutGain_{1.0};
    double smoothOutGain_{1.0};
    double smoothBypassMix_{1.0};
    double stereoWidth_{1.0};
    double worstDynGr_{0.0};

    // Smooth optical Auto Gain state
    double rmsDry_{0.0};
    double rmsWet_{0.0};
    double autoGain_{1.0};

    // Natural Phase 2x oversampling state
    Biquad64 osLp_;
    double prevOsInL_{0.0};
    double prevOsInR_{0.0};

    // Spectral broadband reference envelope (for resonance-adaptive taming)
    double specFloorEnv_{0.05};

    std::array<BandParams, kProQMaxBands> bands_{};
    std::array<std::array<Biquad64, kProQMaxStages>, kProQMaxBands> stages_{};
    std::array<std::array<Biquad64, kProQMaxStages>, kProQMaxBands> tiltHigh_{};
    std::array<Biquad64, kProQMaxBands> scFilters_{};
    std::array<Biquad64, kProQMaxBands> soloFilters_{};
    std::array<double, kProQMaxBands> dynEnv_{};
    std::array<double, kProQMaxBands> dynDeltaDb_{};
    std::array<int, kProQMaxBands> stageCount_{};
    std::array<bool, kProQMaxBands> stageHasFirstOrder_{};
    std::array<int, kProQMaxBands> activeBandIndices_{};
    int activeBandCount_{0};

    // Linear-phase 511-tap symmetric FIR kernel + delay-matched dry line
    bool firDirty_{true};
    std::array<double, kProQLinearFirTaps> firKernel_{};
    std::array<double, kProQLinearFirTaps> firHistL_{};
    std::array<double, kProQLinearFirTaps> firHistR_{};
    std::array<double, kProQLinearFirTaps> dryDelayL_{};
    std::array<double, kProQLinearFirTaps> dryDelayR_{};
    int firWriteIdx_{0};
};

} // namespace kobir
