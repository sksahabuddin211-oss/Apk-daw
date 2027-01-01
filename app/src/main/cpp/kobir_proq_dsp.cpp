#include "kobir_proq_dsp.h"

#include <algorithm>

namespace kobir {

namespace {
constexpr double kPi = 3.14159265358979323846;

inline double dbToLin(double db) noexcept {
    return std::pow(10.0, db / 20.0);
}

inline double linToDb(double lin) noexcept {
    return 20.0 * std::log10(std::max(lin, 1e-6));
}

inline double clampd(double x, double lo, double hi) noexcept {
    return std::max(lo, std::min(hi, x));
}

inline double flushDenorm(double x) noexcept {
    return std::fabs(x) < 1e-24 ? 0.0 : x;
}
} // namespace

double Biquad64::magnitudeDb(double freqHz, double sampleRate) const noexcept {
    const double w = 2.0 * kPi * clampd(freqHz, 1.0, sampleRate * 0.499) / sampleRate;
    const double cosW = std::cos(w);
    const double sinW = std::sin(w);
    const double cos2W = std::cos(2.0 * w);
    const double sin2W = std::sin(2.0 * w);
    const double numRe = b0 + b1 * cosW + b2 * cos2W;
    const double numIm = -b1 * sinW - b2 * sin2W;
    const double denRe = 1.0 + a1 * cosW + a2 * cos2W;
    const double denIm = -a1 * sinW - a2 * sin2W;
    const double numMag = numRe * numRe + numIm * numIm;
    const double denMag = std::max(denRe * denRe + denIm * denIm, 1e-18);
    return 10.0 * std::log10(std::max(numMag / denMag, 1e-12));
}

KobirProQProcessor::KobirProQProcessor(double sampleRate) {
    setSampleRate(sampleRate);
    firKernel_[kProQLinearFirTaps / 2] = 1.0;
}

void KobirProQProcessor::setSampleRate(double sampleRate) noexcept {
    sampleRate_ = clampd(sampleRate, 22050.0, 192000.0);
    updateOsFilter();
    updateAllBandCoeffs();
    firDirty_ = true;
}

void KobirProQProcessor::setProcessingMode(ProQMode mode) noexcept {
    if (mode_ == mode) return;
    mode_ = mode;
    updateOsFilter();
    updateAllBandCoeffs();
    firDirty_ = true;
}

void KobirProQProcessor::updateOsFilter() noexcept {
    // Anti-alias LPF running at 2*sampleRate for Natural Phase 2x oversampled EQ path
    computeRbj(FilterType::LowPass, sampleRate_ * 0.445, 0.0, 0.70710678, sampleRate_ * 2.0, osLp_);
}

void KobirProQProcessor::updateAllBandCoeffs() noexcept {
    const bool naturalPhase = (mode_ == ProQMode::NaturalPhase);
    for (int i = 0; i < kProQMaxBands; ++i) {
        if (bands_[i].enabled) {
            updateBandCoeffs(i, dynDeltaDb_[i], naturalPhase);
        }
    }
}

void KobirProQProcessor::setOutputGainDb(double gainDb) noexcept {
    targetOutGain_ = dbToLin(clampd(gainDb, -24.0, 24.0));
}

double KobirProQProcessor::autoGainDb() const noexcept {
    return autoGainEnabled_ ? clampd(linToDb(autoGain_), -12.0, 12.0) : 0.0;
}

void KobirProQProcessor::setBand(int index, const BandParams& params) noexcept {
    if (index < 0 || index >= kProQMaxBands) return;
    bands_[index] = params;
    bands_[index].freqHz = clampd(params.freqHz, 10.0, std::min(30000.0, sampleRate_ * 0.48));
    bands_[index].gainDb = clampd(params.gainDb, -30.0, 30.0);
    bands_[index].q = clampd(params.q, 0.025, 40.0);
    bands_[index].slopeDbOct = std::max(6, std::min(96, params.slopeDbOct));
    updateBandCoeffs(index, dynDeltaDb_[index], mode_ == ProQMode::NaturalPhase);
    rebuildActiveBands();
    firDirty_ = true;
}

void KobirProQProcessor::rebuildActiveBands() noexcept {
    int count = 0;
    for (int i = 0; i < kProQMaxBands; ++i) {
        if (bands_[i].enabled) activeBandIndices_[count++] = i;
    }
    activeBandCount_ = count;
}

void KobirProQProcessor::clearBand(int index) noexcept {
    if (index < 0 || index >= kProQMaxBands) return;
    bands_[index].enabled = false;
    dynEnv_[index] = 0.0;
    dynDeltaDb_[index] = 0.0;
    for (auto& st : stages_[index]) st.reset();
    for (auto& st : tiltHigh_[index]) st.reset();
    scFilters_[index].reset();
    soloFilters_[index].reset();
    rebuildActiveBands();
    firDirty_ = true;
}

void KobirProQProcessor::reset() noexcept {
    for (int i = 0; i < kProQMaxBands; ++i) {
        dynEnv_[i] = 0.0;
        dynDeltaDb_[i] = 0.0;
        scFilters_[i].reset();
        soloFilters_[i].reset();
        for (auto& st : stages_[i]) st.reset();
        for (auto& st : tiltHigh_[i]) st.reset();
    }
    osLp_.reset();
    prevOsInL_ = prevOsInR_ = 0.0;
    rmsDry_ = rmsWet_ = 0.0;
    autoGain_ = 1.0;
    specFloorEnv_ = 0.05;
    firHistL_.fill(0.0);
    firHistR_.fill(0.0);
    dryDelayL_.fill(0.0);
    dryDelayR_.fill(0.0);
    firWriteIdx_ = 0;
}

double KobirProQProcessor::bandGainDeltaDb(int index) const noexcept {
    if (index < 0 || index >= kProQMaxBands) return 0.0;
    return dynDeltaDb_[index];
}

int KobirProQProcessor::computeCutStages(int slopeDbOct, bool& hasFirstOrder) noexcept {
    const int order = std::max(1, std::min(16, (slopeDbOct + 3) / 6)); // 6->1, 12->2, 18->3, 24->4, ..., 96->16
    hasFirstOrder = (order % 2) == 1;
    const int num2nd = order / 2;
    return std::max(1, std::min(kProQMaxStages, num2nd + (hasFirstOrder ? 1 : 0)));
}

double KobirProQProcessor::butterworthStageQ(int totalOrder, int stageIdx, bool hasFirstOrder) noexcept {
    // Stage 0..num2nd-1 get exact Butterworth conjugate pole pair Qs
    const int num2nd = totalOrder / 2;
    const int idx = std::max(0, std::min(num2nd - 1, hasFirstOrder ? stageIdx - 1 : stageIdx));
    const double angle = kPi * (2.0 * idx + 1.0) / (2.0 * totalOrder);
    return 1.0 / std::max(2.0 * std::cos(angle), 1e-4);
}

void KobirProQProcessor::computeFirstOrderCut(bool highPass, double freqHz, double sr, Biquad64& out) noexcept {
    const double fc = clampd(freqHz, 10.0, sr * 0.485);
    const double k = std::tan(kPi * fc / sr);
    const double norm = 1.0 / (1.0 + k);
    if (highPass) {
        out.setCoefficients(norm, -norm, 0.0, (k - 1.0) * norm, 0.0);
    } else {
        out.setCoefficients(k * norm, k * norm, 0.0, (k - 1.0) * norm, 0.0);
    }
}

void KobirProQProcessor::computeRbj(FilterType type, double freqHz, double gainDb, double q,
                                    double sr, Biquad64& out) noexcept {
    const double nyqLimit = sr * 0.485;
    const double fc = clampd(freqHz, 10.0, nyqLimit);
    const double w0 = 2.0 * kPi * fc / sr;
    const double cosW = std::cos(w0);
    const double sinW = std::sin(w0);
    const double safeQ = clampd(q, 0.025, 40.0);
    const double alpha = sinW / (2.0 * safeQ);
    const double A = std::pow(10.0, clampd(gainDb, -36.0, 36.0) / 40.0);

    double b0 = 1.0, b1 = 0.0, b2 = 0.0, a0 = 1.0, a1 = 0.0, a2 = 0.0;
    switch (type) {
        case FilterType::Bell:
            b0 = 1.0 + alpha * A;
            b1 = -2.0 * cosW;
            b2 = 1.0 - alpha * A;
            a0 = 1.0 + alpha / A;
            a1 = -2.0 * cosW;
            a2 = 1.0 - alpha / A;
            break;
        case FilterType::LowShelf: {
            // Exact RBJ Audio EQ Cookbook shelf slope: Q=0.7071 => S=1.0 (maximally flat, zero overshoot!)
            const double slope = clampd(safeQ / 0.70710678, 0.25, 4.0);
            const double invS = 1.0 / slope;
            const double term = std::max(0.0, (A + 1.0 / A) * (invS - 1.0) + 2.0);
            const double sa = 2.0 * std::sqrt(A) * (sinW * 0.5) * std::sqrt(term);
            b0 = A * ((A + 1.0) - (A - 1.0) * cosW + sa);
            b1 = 2.0 * A * ((A - 1.0) - (A + 1.0) * cosW);
            b2 = A * ((A + 1.0) - (A - 1.0) * cosW - sa);
            a0 = (A + 1.0) + (A - 1.0) * cosW + sa;
            a1 = -2.0 * ((A - 1.0) + (A + 1.0) * cosW);
            a2 = (A + 1.0) + (A - 1.0) * cosW - sa;
            break;
        }
        case FilterType::HighShelf: {
            const double slope = clampd(safeQ / 0.70710678, 0.25, 4.0);
            const double invS = 1.0 / slope;
            const double term = std::max(0.0, (A + 1.0 / A) * (invS - 1.0) + 2.0);
            const double sa = 2.0 * std::sqrt(A) * (sinW * 0.5) * std::sqrt(term);
            b0 = A * ((A + 1.0) + (A - 1.0) * cosW + sa);
            b1 = -2.0 * A * ((A - 1.0) + (A + 1.0) * cosW);
            b2 = A * ((A + 1.0) + (A - 1.0) * cosW - sa);
            a0 = (A + 1.0) - (A - 1.0) * cosW + sa;
            a1 = 2.0 * ((A - 1.0) - (A + 1.0) * cosW);
            a2 = (A + 1.0) - (A - 1.0) * cosW - sa;
            break;
        }
        case FilterType::HighPass:
            b0 = (1.0 + cosW) * 0.5;
            b1 = -(1.0 + cosW);
            b2 = (1.0 + cosW) * 0.5;
            a0 = 1.0 + alpha;
            a1 = -2.0 * cosW;
            a2 = 1.0 - alpha;
            break;
        case FilterType::LowPass:
            b0 = (1.0 - cosW) * 0.5;
            b1 = 1.0 - cosW;
            b2 = (1.0 - cosW) * 0.5;
            a0 = 1.0 + alpha;
            a1 = -2.0 * cosW;
            a2 = 1.0 - alpha;
            break;
        case FilterType::Notch:
            b0 = 1.0;
            b1 = -2.0 * cosW;
            b2 = 1.0;
            a0 = 1.0 + alpha;
            a1 = -2.0 * cosW;
            a2 = 1.0 - alpha;
            break;
        case FilterType::BandPass:
            b0 = alpha;
            b1 = 0.0;
            b2 = -alpha;
            a0 = 1.0 + alpha;
            a1 = -2.0 * cosW;
            a2 = 1.0 - alpha;
            break;
        case FilterType::AllPass:
            b0 = 1.0 - alpha;
            b1 = -2.0 * cosW;
            b2 = 1.0 + alpha;
            a0 = 1.0 + alpha;
            a1 = -2.0 * cosW;
            a2 = 1.0 - alpha;
            break;
        case FilterType::TiltShelf:
            b0 = 1.0; a0 = 1.0;
            break;
    }
    const double invA0 = 1.0 / std::max(std::fabs(a0), 1e-12);
    out.setCoefficients(b0 * invA0, b1 * invA0, b2 * invA0, a1 * invA0, a2 * invA0);
}

void KobirProQProcessor::updateBandCoeffs(int idx, double dynDeltaDb, bool naturalPhase) noexcept {
    const auto& b = bands_[idx];
    const double eqSr = naturalPhase ? (sampleRate_ * 2.0) : sampleRate_;
    const double totalGain = clampd(b.gainDb + dynDeltaDb, -36.0, 36.0);
    const bool isCut = (b.type == FilterType::HighPass || b.type == FilterType::LowPass);
    const bool isSpectral = (mode_ == ProQMode::SpectralDynamics);

    bool hasFirst = false;
    int nStages = 1;
    if (isCut) {
        nStages = computeCutStages(b.slopeDbOct, hasFirst);
    }
    stageCount_[idx] = nStages;
    stageHasFirstOrder_[idx] = hasFirst;

    const int totalOrder = std::max(1, std::min(16, (b.slopeDbOct + 3) / 6));
    const double qScale = clampd(b.q / 0.70710678, 0.25, 12.0);
    const double bellQ = (isSpectral && b.type == FilterType::Bell && dynDeltaDb < -0.5)
        ? clampd(b.q * 1.45, 0.5, 16.0)
        : b.q;

    for (int s = 0; s < nStages; ++s) {
        if (b.type == FilterType::TiltShelf) {
            computeRbj(FilterType::LowShelf, b.freqHz, -totalGain * 0.5, b.q, eqSr, stages_[idx][s]);
            computeRbj(FilterType::HighShelf, b.freqHz, totalGain * 0.5, b.q, eqSr, tiltHigh_[idx][s]);
        } else if (isCut) {
            if (hasFirst && s == 0) {
                computeFirstOrderCut(b.type == FilterType::HighPass, b.freqHz, eqSr, stages_[idx][s]);
            } else {
                const bool isLast = (s == nStages - 1);
                const double baseQ = butterworthStageQ(totalOrder, s, hasFirst);
                // Keep inner stages exact Butterworth so vocal body never droops early; apply user Q on outer stage
                const double stageQ = isLast ? clampd(baseQ * qScale, 0.25, 24.0) : baseQ;
                computeRbj(b.type, b.freqHz, totalGain, stageQ, eqSr, stages_[idx][s]);
            }
        } else {
            computeRbj(b.type, b.freqHz, totalGain, bellQ, eqSr, stages_[idx][s]);
        }
    }

    // Sidechain detector (narrower Q in Spectral mode for surgical resonance hunting)
    const double scQ = isSpectral ? clampd(b.q * 2.4, 1.5, 12.0) : clampd(b.q, 0.6, 8.0);
    computeRbj(FilterType::BandPass, b.freqHz, 0.0, scQ, sampleRate_, scFilters_[idx]);

    // Dedicated audition Solo filter matching band type
    if (b.type == FilterType::LowShelf) {
        computeRbj(FilterType::LowPass, b.freqHz, 0.0, 0.7071, sampleRate_, soloFilters_[idx]);
    } else if (b.type == FilterType::HighShelf) {
        computeRbj(FilterType::HighPass, b.freqHz, 0.0, 0.7071, sampleRate_, soloFilters_[idx]);
    } else if (b.type == FilterType::HighPass || b.type == FilterType::LowPass) {
        computeRbj(FilterType::BandPass, b.freqHz, 0.0, 2.2, sampleRate_, soloFilters_[idx]);
    } else {
        computeRbj(FilterType::BandPass, b.freqHz, 0.0, clampd(b.q, 0.75, 14.0), sampleRate_, soloFilters_[idx]);
    }
}

void KobirProQProcessor::fftInPlace(double* re, double* im, bool inverse) const noexcept {
    constexpr int N = kProQLinearFftSize;
    int j = 0;
    for (int i = 0; i < N; ++i) {
        if (i < j) { std::swap(re[i], re[j]); std::swap(im[i], im[j]); }
        int m = N >> 1;
        while (m >= 1 && j >= m) { j -= m; m >>= 1; }
        j += m;
    }
    const double sign = inverse ? 1.0 : -1.0;
    for (int size = 2; size <= N; size <<= 1) {
        const int half = size >> 1;
        const double theta = sign * (2.0 * kPi / size);
        const double wpr = std::cos(theta);
        const double wpi = std::sin(theta);
        for (int i = 0; i < N; i += size) {
            double wr = 1.0, wi = 0.0;
            for (int k = 0; k < half; ++k) {
                const int i1 = i + k;
                const int i2 = i1 + half;
                const double tr = wr * re[i2] - wi * im[i2];
                const double ti = wr * im[i2] + wi * re[i2];
                re[i2] = re[i1] - tr;
                im[i2] = im[i1] - ti;
                re[i1] += tr;
                im[i1] += ti;
                const double nextWr = wr * wpr - wi * wpi;
                wi = wr * wpi + wi * wpr;
                wr = nextWr;
            }
        }
    }
    if (inverse) {
        constexpr double invN = 1.0 / static_cast<double>(N);
        for (int i = 0; i < N; ++i) { re[i] *= invN; im[i] *= invN; }
    }
}

void KobirProQProcessor::rebuildLinearPhaseFir() noexcept {
    // 511-tap symmetric zero-phase FIR from 1024-pt exact IFFT + 4-term Blackman-Harris window (>92 dB stopband)
    constexpr int N = kProQLinearFftSize;
    constexpr int half = kProQLinearFirTaps / 2;
    std::array<double, N> re{};
    std::array<double, N> im{};

    for (int k = 0; k <= N / 2; ++k) {
        const double freq = (static_cast<double>(k) * sampleRate_) / N;
        double sumDb = 0.0;
        for (int i = 0; i < kProQMaxBands; ++i) {
            if (!bands_[i].enabled) continue;
            for (int s = 0; s < stageCount_[i]; ++s) {
                sumDb += stages_[i][s].magnitudeDb(std::max(10.0, freq), sampleRate_);
                if (bands_[i].type == FilterType::TiltShelf) {
                    sumDb += tiltHigh_[i][s].magnitudeDb(std::max(10.0, freq), sampleRate_);
                }
            }
        }
        const double mag = dbToLin(clampd(sumDb, -42.0, 24.0));
        re[k] = mag;
        if (k > 0 && k < N / 2) re[N - k] = mag;
    }

    fftInPlace(re.data(), im.data(), true);

    constexpr double a0 = 0.35875, a1 = 0.48829, a2 = 0.14128, a3 = 0.01168;
    for (int idx = 0; idx < kProQLinearFirTaps; ++idx) {
        const int n = idx - half;
        const int src = (n < 0) ? (N + n) : n;
        const double w = (2.0 * kPi * idx) / (kProQLinearFirTaps - 1);
        const double win = a0 - a1 * std::cos(w) + a2 * std::cos(2.0 * w) - a3 * std::cos(3.0 * w);
        firKernel_[idx] = re[src] * win;
    }
    firDirty_ = false;
}

void KobirProQProcessor::processBlock(float* left, float* right, int frames,
                                      const float* sidechainL,
                                      const float* sidechainR) noexcept {
    if (!left || !right || frames <= 0) return;

    const int nActive = activeBandCount_;
    bool anySolo = false;
    for (int ai = 0; ai < nActive; ++ai) {
        if (bands_[activeBandIndices_[ai]].solo) { anySolo = true; break; }
    }

    const bool naturalPhase = (mode_ == ProQMode::NaturalPhase);
    const bool linearPhase = (mode_ == ProQMode::LinearPhase) && !anySolo;
    const bool spectralMode = (mode_ == ProQMode::SpectralDynamics);

    if (linearPhase && firDirty_) {
        rebuildLinearPhaseFir();
    }

    const double rmsCoeff = 1.0 - std::exp(-1.0 / (0.280 * sampleRate_));
    const double floorCoeff = 1.0 - std::exp(-1.0 / (0.120 * sampleRate_));
    double worstGr = 0.0;
    double sumM2 = 0.0, sumS2 = 0.0;

    // Process in 16-sample sub-blocks for zipper-free, buffer-size-independent Dynamic & Spectral EQ!
    int pos = 0;
    while (pos < frames) {
        const int sub = std::min(kProQSubBlock, frames - pos);
        const double dt = static_cast<double>(sub) / sampleRate_;

        if (spectralMode) {
            double bbSq = 0.0;
            for (int k = 0; k < sub; ++k) {
                const double mono = 0.5 * (left[pos + k] + right[pos + k]);
                bbSq += mono * mono;
            }
            const double bbRms = std::sqrt(bbSq / sub);
            specFloorEnv_ = flushDenorm(specFloorEnv_ + (bbRms - specFloorEnv_) * (floorCoeff * sub));
        }

        // Sub-block Dynamic EQ / Spectral Dynamics detection & smooth coefficient update
        for (int ai = 0; ai < nActive; ++ai) {
            const int i = activeBandIndices_[ai];
            const auto& b = bands_[i];
            if (b.dynEnabled || mode_ == ProQMode::DynamicEq || spectralMode) {
                const float* detL = (b.dynSidechain && sidechainL) ? sidechainL : left;
                const float* detR = (b.dynSidechain && sidechainR) ? sidechainR : right;
                const auto pl = b.placement;
                double sumSq = 0.0;
                double peak = 0.0;
                for (int k = 0; k < sub; ++k) {
                    const double dL = detL[pos + k];
                    const double dR = detR[pos + k];
                    double sig;
                    if (pl == ChannelPlacement::Mid) sig = 0.5 * (dL + dR);
                    else if (pl == ChannelPlacement::Side) sig = 0.5 * (dL - dR);
                    else if (pl == ChannelPlacement::Left) sig = dL;
                    else if (pl == ChannelPlacement::Right) sig = dR;
                    else sig = 0.5 * (dL + dR); // stereo linked
                    const double bp = scFilters_[i].tickL(sig);
                    const double a = std::fabs(bp);
                    if (a > peak) peak = a;
                    sumSq += bp * bp;
                }
                const double rms = std::sqrt(sumSq / sub);
                const double lvl = 0.55 * rms + 0.45 * peak; // hybrid peak+RMS, invariant to host buffer size
                const double att = std::exp(-dt / std::max(0.001, b.dynAttackMs * 0.001));
                const double rel = std::exp(-dt / std::max(0.005, b.dynReleaseMs * 0.001));
                dynEnv_[i] = flushDenorm(lvl > dynEnv_[i] ? att * dynEnv_[i] + (1.0 - att) * lvl
                                                          : rel * dynEnv_[i] + (1.0 - rel) * lvl);
                const double lvlDb = linToDb(dynEnv_[i]);
                double effectiveThresh = b.dynThresholdDb;
                if (spectralMode) {
                    // Track excess narrow-band energy above the vocal's broadband body
                    const double floorDb = linToDb(std::max(specFloorEnv_, 1e-4)) - 6.0;
                    effectiveThresh = std::min(b.dynThresholdDb, floorDb);
                }
                const double over = std::max(0.0, lvlDb - effectiveThresh);
                const double frac = clampd(over / (spectralMode ? 12.0 : 18.0), 0.0, 1.0);
                const double rangeMag = std::fabs(b.dynRangeDb) > 0.1 ? std::fabs(b.dynRangeDb) : 4.0;
                const double targetDelta = b.dynUpward ? rangeMag * frac : -rangeMag * frac;
                const double prevDelta = dynDeltaDb_[i];
                const double smoothRate = 1.0 - std::exp(-dt / 0.008);
                dynDeltaDb_[i] += (targetDelta - dynDeltaDb_[i]) * smoothRate;
                if (std::fabs(dynDeltaDb_[i] - prevDelta) > 0.025) {
                    updateBandCoeffs(i, dynDeltaDb_[i], naturalPhase);
                }
                if (dynDeltaDb_[i] < worstGr) worstGr = dynDeltaDb_[i];
            } else if (std::fabs(dynDeltaDb_[i]) > 0.01) {
                dynDeltaDb_[i] = 0.0;
                updateBandCoeffs(i, 0.0, naturalPhase);
            }
        }

        const double targetMix = globalBypass_ ? 0.0 : 1.0;

        for (int k = 0; k < sub; ++k) {
            const int n = pos + k;
            const double rawDryL = left[n];
            const double rawDryR = right[n];
            double dryL = rawDryL;
            double dryR = rawDryR;
            double procL = rawDryL;
            double procR = rawDryR;

            if (anySolo) {
                // True headphone resonance audition: isolate only the soloed frequency band(s)
                double sL = 0.0, sR = 0.0;
                for (int ai = 0; ai < nActive; ++ai) {
                    const int i = activeBandIndices_[ai];
                    const auto& b = bands_[i];
                    if (!b.solo) continue;
                    const auto pl = b.placement;
                    if (pl == ChannelPlacement::Mid) {
                        const double m = soloFilters_[i].tickL(0.5 * (rawDryL + rawDryR));
                        sL += m; sR += m;
                    } else if (pl == ChannelPlacement::Side) {
                        const double s = soloFilters_[i].tickR(0.5 * (rawDryL - rawDryR));
                        sL += s; sR -= s;
                    } else if (pl == ChannelPlacement::Left) {
                        sL += soloFilters_[i].tickL(rawDryL);
                    } else if (pl == ChannelPlacement::Right) {
                        sR += soloFilters_[i].tickR(rawDryR);
                    } else {
                        sL += soloFilters_[i].tickL(rawDryL);
                        sR += soloFilters_[i].tickR(rawDryR);
                    }
                }
                procL = sL;
                procR = sR;
            } else if (linearPhase) {
                constexpr int half = kProQLinearFirTaps / 2;
                firHistL_[firWriteIdx_] = procL;
                firHistR_[firWriteIdx_] = procR;
                dryDelayL_[firWriteIdx_] = rawDryL;
                dryDelayR_[firWriteIdx_] = rawDryR;

                int dIdx = firWriteIdx_ - half;
                if (dIdx < 0) dIdx += kProQLinearFirTaps;
                dryL = dryDelayL_[dIdx];
                dryR = dryDelayR_[dIdx];

                double accL = 0.0, accR = 0.0;
                int idx = firWriteIdx_;
                for (int t = 0; t < kProQLinearFirTaps; ++t) {
                    const double kv = firKernel_[t];
                    accL += kv * firHistL_[idx];
                    accR += kv * firHistR_[idx];
                    if (--idx < 0) idx = kProQLinearFirTaps - 1;
                }
                if (++firWriteIdx_ >= kProQLinearFirTaps) firWriteIdx_ = 0;
                procL = accL;
                procR = accR;
            } else if (nActive > 0) {
                auto runBandsOnSample = [&](double& sL, double& sR) noexcept {
                    for (int ai = 0; ai < nActive; ++ai) {
                        const int i = activeBandIndices_[ai];
                        const auto& b = bands_[i];
                        const auto pl = b.placement;
                        const bool useMs = msMode_ || pl == ChannelPlacement::Mid || pl == ChannelPlacement::Side;
                        if (useMs) {
                            double m = 0.5 * (sL + sR);
                            double s = 0.5 * (sL - sR);
                            if (pl == ChannelPlacement::Stereo || pl == ChannelPlacement::Mid) {
                                for (int st = 0; st < stageCount_[i]; ++st) {
                                    m = stages_[i][st].tickL(m);
                                    if (b.type == FilterType::TiltShelf) m = tiltHigh_[i][st].tickL(m);
                                }
                            }
                            if (pl == ChannelPlacement::Stereo || pl == ChannelPlacement::Side) {
                                for (int st = 0; st < stageCount_[i]; ++st) {
                                    s = stages_[i][st].tickR(s);
                                    if (b.type == FilterType::TiltShelf) s = tiltHigh_[i][st].tickR(s);
                                }
                            }
                            sL = m + s;
                            sR = m - s;
                        } else {
                            if (pl == ChannelPlacement::Stereo || pl == ChannelPlacement::Left) {
                                for (int st = 0; st < stageCount_[i]; ++st) {
                                    sL = stages_[i][st].tickL(sL);
                                    if (b.type == FilterType::TiltShelf) sL = tiltHigh_[i][st].tickL(sL);
                                }
                            }
                            if (pl == ChannelPlacement::Stereo || pl == ChannelPlacement::Right) {
                                for (int st = 0; st < stageCount_[i]; ++st) {
                                    sR = stages_[i][st].tickR(sR);
                                    if (b.type == FilterType::TiltShelf) sR = tiltHigh_[i][st].tickR(sR);
                                }
                            }
                        }
                    }
                };

                if (naturalPhase) {
                    // True 2x oversampled de-cramped Natural Phase path (flat air shelf up to 20 kHz!)
                    double l0 = 0.5 * (prevOsInL_ + procL);
                    double r0 = 0.5 * (prevOsInR_ + procR);
                    double l1 = procL;
                    double r1 = procR;
                    prevOsInL_ = procL;
                    prevOsInR_ = procR;
                    runBandsOnSample(l0, r0);
                    runBandsOnSample(l1, r1);
                    const double f0L = osLp_.tickL(l0);
                    const double f1L = osLp_.tickL(l1);
                    const double f0R = osLp_.tickR(r0);
                    const double f1R = osLp_.tickR(r1);
                    procL = 0.5 * (f0L + f1L);
                    procR = 0.5 * (f0R + f1R);
                } else {
                    runBandsOnSample(procL, procR);
                }
            }

            // Smooth optical Auto Gain (transparent loudness compensation)
            const double drySq = 0.5 * (dryL * dryL + dryR * dryR);
            const double wetSq = 0.5 * (procL * procL + procR * procR);
            rmsDry_ = flushDenorm(rmsDry_ + (drySq - rmsDry_) * rmsCoeff);
            rmsWet_ = flushDenorm(rmsWet_ + (wetSq - rmsWet_) * rmsCoeff);
            if (autoGainEnabled_ && !anySolo && rmsWet_ > 1e-6 && rmsDry_ > 1e-6) {
                const double targetAuto = clampd(std::sqrt(rmsDry_ / rmsWet_), 0.25, 4.0);
                autoGain_ += (targetAuto - autoGain_) * 0.0008;
            } else {
                autoGain_ += (1.0 - autoGain_) * 0.002;
            }

            if (std::fabs(targetMix - smoothBypassMix_) > 1e-6) {
                smoothBypassMix_ += (targetMix - smoothBypassMix_) * 0.015;
            } else {
                smoothBypassMix_ = targetMix;
            }
            if (std::fabs(targetOutGain_ - smoothOutGain_) > 1e-6) {
                smoothOutGain_ += (targetOutGain_ - smoothOutGain_) * 0.015;
            } else {
                smoothOutGain_ = targetOutGain_;
            }

            const double outL = (dryL * (1.0 - smoothBypassMix_) + procL * autoGain_ * smoothBypassMix_) * smoothOutGain_;
            const double outR = (dryR * (1.0 - smoothBypassMix_) + procR * autoGain_ * smoothBypassMix_) * smoothOutGain_;

            left[n] = static_cast<float>(clampd(std::isfinite(outL) ? outL : 0.0, -1.5, 1.5));
            right[n] = static_cast<float>(clampd(std::isfinite(outR) ? outR : 0.0, -1.5, 1.5));

            const double m = 0.5 * (outL + outR);
            const double s = 0.5 * (outL - outR);
            sumM2 += m * m;
            sumS2 += s * s;
        }
        pos += sub;
    }

    worstDynGr_ = worstGr;
    const double rmsM = std::sqrt(sumM2 / std::max(1, frames));
    const double rmsS = std::sqrt(sumS2 / std::max(1, frames));
    stereoWidth_ = clampd(rmsS / std::max(rmsM + rmsS, 1e-6), 0.0, 1.0) * 2.0;
}

} // namespace kobir
