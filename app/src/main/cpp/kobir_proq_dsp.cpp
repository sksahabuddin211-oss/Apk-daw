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
    sampleRate_ = clampd(sampleRate, 44100.0, 192000.0);
    for (int i = 0; i < kProQMaxBands; ++i) {
        if (bands_[i].enabled) {
            updateBandCoeffs(i, dynDeltaDb_[i], mode_ == ProQMode::NaturalPhase);
        }
    }
    firDirty_ = true;
}

void KobirProQProcessor::setOutputGainDb(double gainDb) noexcept {
    targetOutGain_ = dbToLin(clampd(gainDb, -24.0, 24.0));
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
    rebuildActiveBands();
    firDirty_ = true;
}

void KobirProQProcessor::reset() noexcept {
    for (int i = 0; i < kProQMaxBands; ++i) {
        dynEnv_[i] = 0.0;
        dynDeltaDb_[i] = 0.0;
        scFilters_[i].reset();
        for (auto& st : stages_[i]) st.reset();
        for (auto& st : tiltHigh_[i]) st.reset();
    }
    firHistL_.fill(0.0);
    firHistR_.fill(0.0);
    firWriteIdx_ = 0;
}

double KobirProQProcessor::bandGainDeltaDb(int index) const noexcept {
    if (index < 0 || index >= kProQMaxBands) return 0.0;
    return dynDeltaDb_[index];
}

void KobirProQProcessor::computeRbj(FilterType type, double freqHz, double gainDb, double q,
                                    double sr, bool naturalPhase, Biquad64& out) noexcept {
    const double nyqLimit = sr * 0.485;
    double fc = clampd(freqHz, 10.0, nyqLimit);
    // Natural Phase mode applies subtle high-frequency pre-warping compensation
    if (naturalPhase && fc > sr * 0.12) {
        const double ratio = fc / nyqLimit;
        fc = clampd(fc * (1.0 - 0.035 * ratio * ratio), 10.0, nyqLimit);
    }
    const double w0 = 2.0 * kPi * fc / sr;
    const double cosW = std::cos(w0);
    const double sinW = std::sin(w0);
    const double safeQ = clampd(q, 0.025, 40.0);
    const double alpha = sinW / (2.0 * safeQ);
    const double A = std::pow(10.0, clampd(gainDb, -30.0, 30.0) / 40.0);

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
            const double sa = 2.0 * std::sqrt(A) * (sinW / 2.0) * std::sqrt(2.0 / std::max(safeQ, 0.25));
            b0 = A * ((A + 1.0) - (A - 1.0) * cosW + sa);
            b1 = 2.0 * A * ((A - 1.0) - (A + 1.0) * cosW);
            b2 = A * ((A + 1.0) - (A - 1.0) * cosW - sa);
            a0 = (A + 1.0) + (A - 1.0) * cosW + sa;
            a1 = -2.0 * ((A - 1.0) + (A + 1.0) * cosW);
            a2 = (A + 1.0) + (A - 1.0) * cosW - sa;
            break;
        }
        case FilterType::HighShelf: {
            const double sa = 2.0 * std::sqrt(A) * (sinW / 2.0) * std::sqrt(2.0 / std::max(safeQ, 0.25));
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
            // Handled as complementary low+high shelves inside updateBandCoeffs
            b0 = 1.0; a0 = 1.0;
            break;
    }
    const double invA0 = 1.0 / std::max(std::fabs(a0), 1e-12);
    out.setCoefficients(b0 * invA0, b1 * invA0, b2 * invA0, a1 * invA0, a2 * invA0);
}

void KobirProQProcessor::updateBandCoeffs(int idx, double dynDeltaDb, bool naturalPhase) noexcept {
    const auto& b = bands_[idx];
    const double totalGain = clampd(b.gainDb + dynDeltaDb, -36.0, 36.0);
    int nStages = 1;
    if (b.type == FilterType::HighPass || b.type == FilterType::LowPass) {
        nStages = std::max(1, std::min(kProQMaxStages, b.slopeDbOct / 12));
    }
    stageCount_[idx] = nStages;

    for (int s = 0; s < nStages; ++s) {
        if (b.type == FilterType::TiltShelf) {
            computeRbj(FilterType::LowShelf, b.freqHz, -totalGain * 0.5, b.q, sampleRate_, naturalPhase, stages_[idx][s]);
            computeRbj(FilterType::HighShelf, b.freqHz, totalGain * 0.5, b.q, sampleRate_, naturalPhase, tiltHigh_[idx][s]);
        } else {
            const double stageQ = (nStages > 1) ? clampd(b.q * 0.7071, 0.25, 20.0) : b.q;
            computeRbj(b.type, b.freqHz, totalGain, stageQ, sampleRate_, naturalPhase, stages_[idx][s]);
        }
    }
    computeRbj(FilterType::BandPass, b.freqHz, 0.0, clampd(b.q, 0.5, 8.0), sampleRate_, false, scFilters_[idx]);
}

void KobirProQProcessor::rebuildLinearPhaseFir() noexcept {
    // Symmetric zero-phase FIR derived from exact combined log-frequency magnitude via IDFT + Hann window
    constexpr int half = kProQLinearFirTaps / 2;
    constexpr int bins = 128;
    std::array<double, bins> magLin{};
    for (int k = 0; k < bins; ++k) {
        const double freq = (k * (sampleRate_ * 0.5)) / bins;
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
        magLin[k] = dbToLin(clampd(sumDb, -36.0, 24.0));
    }
    for (int n = -half; n <= half; ++n) {
        double acc = 0.0;
        for (int k = 0; k < bins; ++k) {
            const double weight = (k == 0 || k == bins - 1) ? 0.5 : 1.0;
            const double phase = kPi * k * n / bins;
            acc += weight * magLin[k] * std::cos(phase);
        }
        const double hann = 0.5 * (1.0 + std::cos(kPi * n / half));
        firKernel_[n + half] = (acc / bins) * hann;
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
    const bool linearPhase = (mode_ == ProQMode::LinearPhase);
    const bool spectralMode = (mode_ == ProQMode::SpectralDynamics);

    if (linearPhase && firDirty_) {
        rebuildLinearPhaseFir();
    }

    // Update dynamic envelopes once per block (zero zipper noise, ultra-low CPU)
    double worstGr = 0.0;
    for (int ai = 0; ai < nActive; ++ai) {
        const int i = activeBandIndices_[ai];
        const auto& b = bands_[i];
        if (b.dynEnabled || mode_ == ProQMode::DynamicEq || spectralMode) {
            double peak = 0.0;
            const float* detL = (b.dynSidechain && sidechainL) ? sidechainL : left;
            const float* detR = (b.dynSidechain && sidechainR) ? sidechainR : right;
            for (int n = 0; n < frames; ++n) {
                const double mono = 0.5 * (detL[n] + detR[n]);
                const double bp = scFilters_[i].tickL(mono);
                const double a = std::fabs(bp);
                if (a > peak) peak = a;
            }
            const double dt = frames / sampleRate_;
            const double att = std::exp(-dt / std::max(0.001, b.dynAttackMs * 0.001));
            const double rel = std::exp(-dt / std::max(0.005, b.dynReleaseMs * 0.001));
            dynEnv_[i] = flushDenorm(peak > dynEnv_[i] ? att * dynEnv_[i] + (1.0 - att) * peak
                                                       : rel * dynEnv_[i] + (1.0 - rel) * peak);
            const double lvlDb = linToDb(dynEnv_[i]);
            const double over = std::max(0.0, lvlDb - b.dynThresholdDb);
            const double frac = clampd(over / 18.0, 0.0, 1.0);
            const double targetDelta = b.dynUpward ? std::fabs(b.dynRangeDb) * frac
                                                   : -std::fabs(b.dynRangeDb) * frac;
            const double prevDelta = dynDeltaDb_[i];
            dynDeltaDb_[i] += (targetDelta - dynDeltaDb_[i]) * 0.35;
            if (std::fabs(dynDeltaDb_[i] - prevDelta) > 0.015) {
                updateBandCoeffs(i, dynDeltaDb_[i], naturalPhase);
            }
            if (dynDeltaDb_[i] < worstGr) worstGr = dynDeltaDb_[i];
        } else if (std::fabs(dynDeltaDb_[i]) > 0.01) {
            dynDeltaDb_[i] = 0.0;
            updateBandCoeffs(i, 0.0, naturalPhase);
        }
    }
    worstDynGr_ = worstGr;

    const double targetMix = globalBypass_ ? 0.0 : 1.0;
    double sumM2 = 0.0, sumS2 = 0.0;

    for (int n = 0; n < frames; ++n) {
        const double dryL = left[n];
        const double dryR = right[n];
        double procL = dryL;
        double procR = dryR;

        if (linearPhase) {
            firHistL_[firWriteIdx_] = procL;
            firHistR_[firWriteIdx_] = procR;
            double accL = 0.0, accR = 0.0;
            int idx = firWriteIdx_;
            for (int t = 0; t < kProQLinearFirTaps; ++t) {
                const double k = firKernel_[t];
                accL += k * firHistL_[idx];
                accR += k * firHistR_[idx];
                if (--idx < 0) idx = kProQLinearFirTaps - 1;
            }
            if (++firWriteIdx_ >= kProQLinearFirTaps) firWriteIdx_ = 0;
            procL = accL;
            procR = accR;
        } else if (nActive > 0) {
            for (int ai = 0; ai < nActive; ++ai) {
                const int i = activeBandIndices_[ai];
                const auto& b = bands_[i];
                if (anySolo && !b.solo) continue;

                const auto pl = b.placement;
                const bool useMs = msMode_ || pl == ChannelPlacement::Mid || pl == ChannelPlacement::Side;
                if (useMs) {
                    double m = 0.5 * (procL + procR);
                    double s = 0.5 * (procL - procR);
                    if (pl == ChannelPlacement::Stereo || pl == ChannelPlacement::Mid) {
                        for (int k = 0; k < stageCount_[i]; ++k) {
                            m = stages_[i][k].tickL(m);
                            if (b.type == FilterType::TiltShelf) m = tiltHigh_[i][k].tickL(m);
                        }
                    }
                    if (pl == ChannelPlacement::Stereo || pl == ChannelPlacement::Side) {
                        for (int k = 0; k < stageCount_[i]; ++k) {
                            s = stages_[i][k].tickR(s);
                            if (b.type == FilterType::TiltShelf) s = tiltHigh_[i][k].tickR(s);
                        }
                    }
                    procL = m + s;
                    procR = m - s;
                } else {
                    if (pl == ChannelPlacement::Stereo || pl == ChannelPlacement::Left) {
                        for (int k = 0; k < stageCount_[i]; ++k) {
                            procL = stages_[i][k].tickL(procL);
                            if (b.type == FilterType::TiltShelf) procL = tiltHigh_[i][k].tickL(procL);
                        }
                    }
                    if (pl == ChannelPlacement::Stereo || pl == ChannelPlacement::Right) {
                        for (int k = 0; k < stageCount_[i]; ++k) {
                            procR = stages_[i][k].tickR(procR);
                            if (b.type == FilterType::TiltShelf) procR = tiltHigh_[i][k].tickR(procR);
                        }
                    }
                }
            }
        }

        // Click-free bypass & smooth output gain interpolation (snap once settled)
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

        const double outL = (dryL * (1.0 - smoothBypassMix_) + procL * smoothBypassMix_) * smoothOutGain_;
        const double outR = (dryR * (1.0 - smoothBypassMix_) + procR * smoothBypassMix_) * smoothOutGain_;

        left[n] = static_cast<float>(clampd(std::isfinite(outL) ? outL : 0.0, -1.5, 1.5));
        right[n] = static_cast<float>(clampd(std::isfinite(outR) ? outR : 0.0, -1.5, 1.5));

        const double m = 0.5 * (outL + outR);
        const double s = 0.5 * (outL - outR);
        sumM2 += m * m;
        sumS2 += s * s;
    }

    const double rmsM = std::sqrt(sumM2 / std::max(1, frames));
    const double rmsS = std::sqrt(sumS2 / std::max(1, frames));
    stereoWidth_ = clampd(rmsS / std::max(rmsM + rmsS, 1e-6), 0.0, 1.0) * 2.0;
}

} // namespace kobir
