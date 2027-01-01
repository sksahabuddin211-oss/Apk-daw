#include "kobir_v2_dsp.h"
#include "rnnoise/rnnoise.h"
#include <algorithm>
#include <cstring>
#include <mutex>

namespace kobir_v2 {

namespace {
inline double clampd(double x, double lo, double hi) noexcept {
    return std::max(lo, std::min(hi, x));
}
inline float clampf(float x, float lo, float hi) noexcept {
    return std::max(lo, std::min(hi, x));
}
inline double dbToLin(double db) noexcept { return std::pow(10.0, db / 20.0); }
inline double linToDbD(double x) noexcept { return 20.0 * std::log10(std::max(x, 1e-6)); }
inline float linToDbF(float x) noexcept { return 20.0f * std::log10(std::max(x, 1e-4f)); }
} // namespace

void Biquad::setHighPass(double fc, double sr, double q) noexcept {
    double w0 = 2.0 * kPi * clampd(fc, 10.0, sr * 0.48) / sr;
    double cw = std::cos(w0), alpha = std::sin(w0) / (2.0 * clampd(q, 0.1, 20.0));
    double inv = 1.0 / (1.0 + alpha);
    b0 = ((1.0 + cw) * 0.5) * inv; b1 = -(1.0 + cw) * inv; b2 = b0;
    a1 = (-2.0 * cw) * inv; a2 = (1.0 - alpha) * inv;
}

void Biquad::setLowPass(double fc, double sr, double q) noexcept {
    double w0 = 2.0 * kPi * clampd(fc, 10.0, sr * 0.48) / sr;
    double cw = std::cos(w0), alpha = std::sin(w0) / (2.0 * clampd(q, 0.1, 20.0));
    double inv = 1.0 / (1.0 + alpha);
    b0 = ((1.0 - cw) * 0.5) * inv; b1 = (1.0 - cw) * inv; b2 = b0;
    a1 = (-2.0 * cw) * inv; a2 = (1.0 - alpha) * inv;
}

void Biquad::setHighShelf(double fc, double gainDb, double sr, double slope) noexcept {
    double a = std::pow(10.0, gainDb / 40.0);
    double w0 = 2.0 * kPi * clampd(fc, 100.0, sr * 0.47) / sr;
    double cw = std::cos(w0), sw = std::sin(w0);
    double alpha = sw * 0.5 * std::sqrt(std::max(0.0, (a + 1.0 / a) * (1.0 / slope - 1.0) + 2.0));
    double sq = 2.0 * std::sqrt(a) * alpha;
    double inv = 1.0 / ((a + 1.0) - (a - 1.0) * cw + sq);
    b0 = (a * ((a + 1.0) + (a - 1.0) * cw + sq)) * inv;
    b1 = (-2.0 * a * ((a - 1.0) + (a + 1.0) * cw)) * inv;
    b2 = (a * ((a + 1.0) + (a - 1.0) * cw - sq)) * inv;
    a1 = (2.0 * ((a - 1.0) - (a + 1.0) * cw)) * inv;
    a2 = ((a + 1.0) - (a - 1.0) * cw - sq) * inv;
}

void Biquad::setPeaking(double fc, double gainDb, double q, double sr) noexcept {
    double a = std::pow(10.0, gainDb / 40.0);
    double w0 = 2.0 * kPi * clampd(fc, 20.0, sr * 0.47) / sr;
    double cw = std::cos(w0), alpha = std::sin(w0) / (2.0 * clampd(q, 0.1, 20.0));
    double inv = 1.0 / (1.0 + alpha / a);
    b0 = (1.0 + alpha * a) * inv; b1 = (-2.0 * cw) * inv; b2 = (1.0 - alpha * a) * inv;
    a1 = b1; a2 = (1.0 - alpha / a) * inv;
}

// ============================================================
// 1. KOBIR PRO-DS
// ============================================================
ProDsDsp::ProDsDsp(double sr) { setSampleRate(sr); }
void ProDsDsp::setSampleRate(double sr) {
    sr_ = clampd(sr, 22050.0, 192000.0);
    size_t sz = std::max<size_t>(1024, static_cast<size_t>(sr_ * 0.016) + 16);
    laL_.assign(sz, 0.0f); laR_.assign(sz, 0.0f);
    laIdx_ = 0; lastHp_ = lastLp_ = -1.0;
    lastSplitGrL_ = lastSplitGrR_ = 0.0;
    prevDetL_ = prevDetR_ = 0.0;
    bodyLpL_.setLowPass(2800.0, sr_, 0.7071);
    bodyLpR_.copyFrom(bodyLpL_);
}
float ProDsDsp::processBlock(float* l, float* r, int count,
                             float threshDb, float rangeDb, float hpHz, float lpHz,
                             bool singleVocal, bool splitBand, int channelMode, float link,
                             float lookaheadMs, int oversampling, float inDb, float outDb,
                             bool audition, bool bypass, float* outTel) {
    const double targetBypass = bypass ? 0.0 : 1.0;
    if (targetBypass == 0.0 && smoothBypass_ < 0.001) {
        smoothBypass_ = 0.0;
        if (outTel) { outTel[0] = -60.0f; outTel[1] = -60.0f; outTel[2] = 0.0f; outTel[3] = peakHoldDb_; }
        return 0.0f;
    }
    const double safeHp = clampd(hpHz, 2000.0, std::min(18000.0, sr_ * 0.42));
    const double safeLp = clampd(lpHz, safeHp + 400.0, std::max(safeHp + 400.0, sr_ * 0.46));
    if (std::fabs(safeHp - lastHp_) > 15.0) {
        // 4th-order (24 dB/oct) high-pass sidechain so 2-3 kHz vowels don't leak into detector
        scHp1L_.setHighPass(safeHp, sr_, 0.5412); scHp1R_.copyFrom(scHp1L_);
        scHp2L_.setHighPass(safeHp, sr_, 1.3065); scHp2R_.copyFrom(scHp2L_);
        lastHp_ = safeHp;
        lastSplitGrL_ = lastSplitGrR_ = 999.0; // force split bell refresh
    }
    if (std::fabs(safeLp - lastLp_) > 15.0) {
        // 4th-order (24 dB/oct) low-pass sidechain to focus strictly on sibilant band
        scLp1L_.setLowPass(safeLp, sr_, 0.5412); scLp1R_.copyFrom(scLp1L_);
        scLp2L_.setLowPass(safeLp, sr_, 1.3065); scLp2R_.copyFrom(scLp2L_);
        lastLp_ = safeLp;
        lastSplitGrL_ = lastSplitGrR_ = 999.0;
    }

    const double splitFc = std::sqrt(safeHp * safeLp);
    const double bwOct = std::max(0.25, std::log2(safeLp / safeHp));
    const double splitQ = clampd(1.0 / (2.0 * std::sinh(0.34657359 * bwOct)), 0.45, 5.0);

    const double targetInG = dbToLin(clampd(inDb, -24.0, 24.0));
    const double targetOutG = dbToLin(clampd(outDb, -24.0, 24.0));
    if (!init_) {
        smoothInG_ = targetInG; smoothOutG_ = targetOutG; smoothBypass_ = targetBypass;
        init_ = true;
    }
    const double th = dbToLin(clampd(threshDb, -60.0, 0.0));
    const double minG = dbToLin(-clampd(rangeDb, 0.0, 24.0));
    const double safeLink = clampd(link, 0.0, 1.0);
    const int laSz = static_cast<int>(laL_.size());
    const double clampedLaMs = clampd(lookaheadMs, 0.0, 15.0);
    const int laSmp = std::clamp(static_cast<int>(clampedLaMs * 0.001 * sr_), 0, laSz - 2);

    // Lookahead-matched smoothing so gain dips transparently right BEFORE the "S" hits
    const double attSec = singleVocal ? 0.0010 : 0.0018;
    const double relSec = singleVocal ? 0.040 : 0.068;
    const double att = std::exp(-1.0 / (attSec * sr_));
    const double rel = std::exp(-1.0 / (relSec * sr_));
    const double bodyAtt = std::exp(-1.0 / (0.004 * sr_));
    const double bodyRel = std::exp(-1.0 / (0.055 * sr_));
    const double grSmoothSec = std::max(0.0015, std::min(0.006, 0.0012 + clampedLaMs * 0.00035));
    const double grSm = std::exp(-1.0 / (grSmoothSec * sr_));
    const int osSteps = oversampling >= 4 ? 4 : (oversampling >= 2 ? 2 : 1);

    float inPk = 0.0f, outPk = 0.0f;
    double worstGr = 1.0;

    for (int i = 0; i < count; ++i) {
        smoothInG_ += (targetInG - smoothInG_) * 0.003;
        smoothOutG_ += (targetOutG - smoothOutG_) * 0.003;
        smoothBypass_ += (targetBypass - smoothBypass_) * 0.005;

        const double rawL = l[i], rawR = r[i];
        const double dryL = rawL * smoothInG_, dryR = rawR * smoothInG_;
        const float ip = static_cast<float>(std::max(std::fabs(dryL), std::fabs(dryR)));
        if (ip > inPk) inPk = ip;

        // Encode into processing domain (TRUE Stereo / Mid / Side de-essing!)
        double procL = dryL, procR = dryR;
        if (channelMode == 1) { // MID only
            const double m = 0.5 * (dryL + dryR);
            const double s = 0.5 * (dryL - dryR);
            procL = m; procR = s;
        } else if (channelMode == 2) { // SIDE only
            const double s = 0.5 * (dryL - dryR);
            const double m = 0.5 * (dryL + dryR);
            procL = s; procR = m;
        }

        laL_[laIdx_] = static_cast<float>(dryL);
        laR_[laIdx_] = static_cast<float>(dryR);
        int rd = laIdx_ - laSmp;
        if (rd < 0) rd += laSz;
        const double delL = laL_[rd], delR = laR_[rd];
        if (++laIdx_ >= laSz) laIdx_ = 0;

        // 24 dB/oct sidechain bandpass detector
        const double detTargetL = (channelMode == 1 || channelMode == 2) ? procL : dryL;
        const double detTargetR = (channelMode == 1 || channelMode == 2) ? procL : dryR;
        const double detL = scLp2L_.process(scLp1L_.process(scHp2L_.process(scHp1L_.process(detTargetL))));
        const double detR = (channelMode == 1 || channelMode == 2)
            ? detL
            : scLp2R_.process(scLp1R_.process(scHp2R_.process(scHp1R_.process(detTargetR))));

        if (audition) {
            const float al = clampf(static_cast<float>(detL * smoothOutG_), -1.2f, 1.2f);
            const float ar = clampf(static_cast<float>(detR * smoothOutG_), -1.2f, 1.2f);
            l[i] = al; r[i] = ar;
            const float op = std::max(std::fabs(al), std::fabs(ar));
            if (op > outPk) outPk = op;
            prevDetL_ = detL; prevDetR_ = detR;
            continue;
        }

        // Real 2x / 4x oversampled inter-sample peak detection for crisp 8-16 kHz transients
        double aL = std::fabs(detL);
        double aR = std::fabs(detR);
        if (osSteps >= 2) {
            for (int os = 1; os < osSteps; ++os) {
                const double t = static_cast<double>(os) / osSteps;
                const double iL = std::fabs(prevDetL_ + (detL - prevDetL_) * t);
                const double iR = std::fabs(prevDetR_ + (detR - prevDetR_) * t);
                if (iL > aL) aL = iL;
                if (iR > aR) aR = iR;
            }
        }
        prevDetL_ = detL; prevDetR_ = detR;

        envL_ = flushDenorm(aL > envL_ ? att * envL_ + (1.0 - att) * aL : rel * envL_ + (1.0 - rel) * aL);
        envR_ = flushDenorm(aR > envR_ ? att * envR_ + (1.0 - att) * aR : rel * envR_ + (1.0 - rel) * aR);

        // Single Vocal mode: compare sibilant energy against <2.8 kHz vowel body
        // Loud vowels ("A/E/I") stay untouched while even soft sharp "S/SH/CH" get caught!
        double effL = envL_, effR = envR_;
        if (singleVocal) {
            const double bL = std::fabs(bodyLpL_.process(detTargetL));
            const double bR = (channelMode == 1 || channelMode == 2) ? bL : std::fabs(bodyLpR_.process(detTargetR));
            bodyEnvL_ = flushDenorm(bL > bodyEnvL_ ? bodyAtt * bodyEnvL_ + (1.0 - bodyAtt) * bL : bodyRel * bodyEnvL_ + (1.0 - bodyRel) * bL);
            bodyEnvR_ = flushDenorm(bR > bodyEnvR_ ? bodyAtt * bodyEnvR_ + (1.0 - bodyAtt) * bR : bodyRel * bodyEnvR_ + (1.0 - bodyRel) * bR);
            const double ratioL = envL_ / (bodyEnvL_ + 0.008);
            const double ratioR = envR_ / (bodyEnvR_ + 0.008);
            const double gateL = clampd((ratioL - 0.14) / 0.40, 0.25, 1.85);
            const double gateR = clampd((ratioR - 0.14) / 0.40, 0.25, 1.85);
            effL = envL_ * gateL;
            effR = envR_ * gateR;
        }

        const double mx = std::max(effL, effR);
        const double dL = effL * (1.0 - safeLink) + mx * safeLink;
        const double dR = effR * (1.0 - safeLink) + mx * safeLink;
        const double rGL = (dL > th && dL > 1e-6) ? clampd(th / dL, minG, 1.0) : 1.0;
        const double rGR = (dR > th && dR > 1e-6) ? clampd(th / dR, minG, 1.0) : 1.0;
        smoothGrL_ = grSm * smoothGrL_ + (1.0 - grSm) * rGL;
        smoothGrR_ = grSm * smoothGrR_ + (1.0 - grSm) * rGR;
        worstGr = std::min(worstGr, std::min(smoothGrL_, smoothGrR_));

        // Update zero-ringing dynamic Split-Band peaking filters every 8 samples (honors BOTH HP and LP!)
        if (splitBand && ((i & 7) == 0)) {
            const double gDbL = clampd(linToDbD(std::max(smoothGrL_, 1e-3)), -24.0, 0.0);
            const double gDbR = clampd(linToDbD(std::max(smoothGrR_, 1e-3)), -24.0, 0.0);
            if (std::fabs(gDbL - lastSplitGrL_) > 0.08) {
                splitBellL_.setPeaking(splitFc, gDbL, splitQ, sr_);
                lastSplitGrL_ = gDbL;
            }
            if (std::fabs(gDbR - lastSplitGrR_) > 0.08) {
                splitBellR_.setPeaking(splitFc, gDbR, splitQ, sr_);
                lastSplitGrR_ = gDbR;
            }
        }

        double wetL, wetR;
        if (channelMode == 1) { // TRUE MID de-essing (Side stays untouched!)
            const double dM = 0.5 * (delL + delR);
            const double dS = 0.5 * (delL - delR);
            const double procM = splitBand ? splitBellL_.process(dM) : (dM * smoothGrL_);
            wetL = (procM + dS) * smoothOutG_;
            wetR = (procM - dS) * smoothOutG_;
        } else if (channelMode == 2) { // TRUE SIDE de-essing (Mid stays untouched!)
            const double dM = 0.5 * (delL + delR);
            const double dS = 0.5 * (delL - delR);
            const double procS = splitBand ? splitBellL_.process(dS) : (dS * smoothGrL_);
            wetL = (dM + procS) * smoothOutG_;
            wetR = (dM - procS) * smoothOutG_;
        } else if (splitBand) { // TRUE Stereo band-limited Split-Band (12-20 kHz air stays shiny!)
            wetL = splitBellL_.process(delL) * smoothOutG_;
            wetR = splitBellR_.process(delR) * smoothOutG_;
        } else {
            wetL = delL * smoothGrL_ * smoothOutG_;
            wetR = delR * smoothGrR_ * smoothOutG_;
        }

        const double outL = rawL * (1.0 - smoothBypass_) + wetL * smoothBypass_;
        const double outR = rawR * (1.0 - smoothBypass_) + wetR * smoothBypass_;
        const float fL = std::isfinite(outL) ? clampf(static_cast<float>(outL), -1.2f, 1.2f) : 0.0f;
        const float fR = std::isfinite(outR) ? clampf(static_cast<float>(outR), -1.2f, 1.2f) : 0.0f;
        l[i] = fL; r[i] = fR;
        const float op = std::max(std::fabs(fL), std::fabs(fR));
        if (op > outPk) outPk = op;
    }

    const float inDbOut = clampf(linToDbF(inPk), -60.0f, 6.0f);
    const float outDbOut = clampf(linToDbF(outPk), -60.0f, 6.0f);
    const float grDb = std::min(0.0f, static_cast<float>(linToDbD(std::max(worstGr, 1e-3))));
    peakHoldDb_ = outDbOut > peakHoldDb_ ? outDbOut : std::max(-60.0f, peakHoldDb_ - 0.18f);
    if (outTel) {
        outTel[0] = inDbOut;
        outTel[1] = outDbOut;
        outTel[2] = grDb;
        outTel[3] = peakHoldDb_;
    }
    return grDb;
}

// ============================================================
// 2. KOBIR CLARITY AI ⭐ — Real Xiph.Org RNNoise Neural Voice-Over Separator
// ============================================================
namespace {
std::mutex gRnnoiseInitMutex;
constexpr float kRnnScale = 32767.0f;
constexpr float kRnnInvScale = 1.0f / 32767.0f;
} // namespace

ClarityAiDsp::ClarityAiDsp(double sr) {
    initFftTables();
    setSampleRate(sr);
    reset();
}

ClarityAiDsp::~ClarityAiDsp() {
    std::lock_guard<std::mutex> lock(gRnnoiseInitMutex);
    if (rnnL_) { rnnoise_destroy(rnnL_); rnnL_ = nullptr; }
    if (rnnR_) { rnnoise_destroy(rnnR_); rnnR_ = nullptr; }
}

void ClarityAiDsp::initFftTables() noexcept {
    for (int i = 0; i < kFft; ++i) {
        fftWin_[i] = 0.5f * (1.0f - std::cos(static_cast<float>(2.0 * kPi * i) / (kFft - 1)));
    }
    for (int i = 0; i < kFft / 2; ++i) {
        const double ang = -2.0 * kPi * i / kFft;
        twCos_[i] = static_cast<float>(std::cos(ang));
        twSin_[i] = static_cast<float>(std::sin(ang));
    }
    // Logarithmic perceptual voice frequency bands (60 Hz .. 16 kHz @ 48 kHz)
    constexpr double minHz = 60.0;
    constexpr double maxHz = 16000.0;
    for (int b = 0; b < kSpecBins; ++b) {
        const double t0 = static_cast<double>(b) / kSpecBins;
        const double t1 = static_cast<double>(b + 1) / kSpecBins;
        const double f0 = minHz * std::pow(maxHz / minHz, t0);
        const double f1 = minHz * std::pow(maxHz / minHz, t1);
        int lo = static_cast<int>(std::floor(f0 * kFft / 48000.0));
        int hi = static_cast<int>(std::ceil(f1 * kFft / 48000.0));
        lo = std::max(1, std::min(lo, kBins - 1));
        hi = std::max(lo, std::min(hi, kBins - 1));
        specLo_[b] = lo;
        specHi_[b] = hi;
    }
}

void ClarityAiDsp::setSampleRate(double sr) noexcept {
    const double clamped = clampd(sr, 22050.0, 192000.0);
    sr_ = clamped;
    needResample_ = std::fabs(sr_ - 48000.0) > 1.0;
    rsRatio_ = 48000.0 / sr_;
    rsDryDelay_ = static_cast<int>(clampd(std::round(2.0 * kFrame * sr_ / 48000.0), 32.0, kDryMax - 16.0));
    // 1-pole LP at ~9.5 kHz @ 48 kHz (HP air = x - lp)
    const double wc = 2.0 * kPi * 9500.0 / 48000.0;
    airAlpha_ = static_cast<float>(clampd(std::exp(-wc), 0.1, 0.9));
}

void ClarityAiDsp::reset() noexcept {
    {
        std::lock_guard<std::mutex> lock(gRnnoiseInitMutex);
        if (rnnL_) { rnnoise_destroy(rnnL_); rnnL_ = nullptr; }
        if (rnnR_) { rnnoise_destroy(rnnR_); rnnR_ = nullptr; }
        rnnL_ = rnnoise_create(nullptr);
        rnnR_ = rnnoise_create(nullptr);
    }
    std::memset(inBufL_, 0, sizeof(inBufL_));
    std::memset(inBufR_, 0, sizeof(inBufR_));
    std::memset(outBufL_, 0, sizeof(outBufL_));
    std::memset(outBufR_, 0, sizeof(outBufR_));
    std::memset(dryNextL_, 0, sizeof(dryNextL_));
    std::memset(dryNextR_, 0, sizeof(dryNextR_));
    std::memset(dryPrevL_, 0, sizeof(dryPrevL_));
    std::memset(dryPrevR_, 0, sizeof(dryPrevR_));
    std::memset(dryOutL_, 0, sizeof(dryOutL_));
    std::memset(dryOutR_, 0, sizeof(dryOutR_));
    std::memset(sideBuf_, 0, sizeof(sideBuf_));
    std::memset(rsOutRingL_, 0, sizeof(rsOutRingL_));
    std::memset(rsOutRingR_, 0, sizeof(rsOutRingR_));
    std::memset(rsDryRingL_, 0, sizeof(rsDryRingL_));
    std::memset(rsDryRingR_, 0, sizeof(rsDryRingR_));
    std::memset(specClean_, 0, sizeof(specClean_));
    std::memset(specRemoved_, 0, sizeof(specRemoved_));
    rsInPhase_ = 0.0;
    rsOutPhase_ = 0.0;
    rsPrevInL_ = rsPrevInR_ = 0.0f;
    rsOutWrite_ = 4;
    rsOutRead_ = 0;
    rsDryIdx_ = 0;
    framePos_ = 0;
    warmupFrames_ = 0;
    frameGainRatio_ = 1.0f;
    lastFrameGainRatio_ = 1.0f;
    monoLike_ = true;
    airLpStateL_ = airLpStateR_ = 0.0f;
    vadProb_ = 0.0f;
    vadSmooth_ = 0.0f;
    vadHoldSamples_ = 0;
    deReverbGain_ = 1.0f;
    smoothBypass_ = 0.0f;
    aiActivity_ = 0.0f;
    lastFrameGrDb_ = 0.0f;
    lastInRms_ = lastOutRms_ = 0.0f;
}

void ClarityAiDsp::fftInPlace(float* re, float* im) const noexcept {
    int j = 0;
    for (int i = 0; i < kFft; ++i) {
        if (i < j) { std::swap(re[i], re[j]); std::swap(im[i], im[j]); }
        int m = kFft >> 1;
        while (m >= 1 && j >= m) { j -= m; m >>= 1; }
        j += m;
    }
    for (int size = 2; size <= kFft; size <<= 1) {
        const int half = size >> 1;
        const int step = kFft / size;
        for (int i = 0; i < kFft; i += size) {
            for (int k = 0; k < half; ++k) {
                const int tw = k * step;
                const float wr = twCos_[tw];
                const float wi = twSin_[tw];
                const int i1 = i + k;
                const int i2 = i1 + half;
                const float tr = wr * re[i2] - wi * im[i2];
                const float ti = wr * im[i2] + wi * re[i2];
                re[i2] = re[i1] - tr;
                im[i2] = im[i1] - ti;
                re[i1] += tr;
                im[i1] += ti;
            }
        }
    }
}

void ClarityAiDsp::updateSpectrum() noexcept {
    // True 512-pt Hann FFT comparing aligned dry (dryOut) vs neural-cleaned (outBuf)
    for (int i = 0; i < kFft; ++i) {
        const int idx = (i < kFrame) ? i : (kFrame - 1);
        const float w = (i < kFrame) ? fftWin_[i] : 0.0f;
        fftRe_[i] = 0.5f * (dryOutL_[idx] + dryOutR_[idx]) * w;
        fftIm_[i] = 0.0f;
    }
    fftInPlace(fftRe_, fftIm_);
    for (int k = 0; k < kBins; ++k) {
        magDry_[k] = std::sqrt(fftRe_[k] * fftRe_[k] + fftIm_[k] * fftIm_[k]);
    }
    for (int i = 0; i < kFft; ++i) {
        const int idx = (i < kFrame) ? i : (kFrame - 1);
        const float w = (i < kFrame) ? fftWin_[i] : 0.0f;
        fftRe_[i] = 0.5f * (outBufL_[idx] + outBufR_[idx]) * w;
        fftIm_[i] = 0.0f;
    }
    fftInPlace(fftRe_, fftIm_);
    for (int k = 0; k < kBins; ++k) {
        magWet_[k] = std::sqrt(fftRe_[k] * fftRe_[k] + fftIm_[k] * fftIm_[k]);
    }

    constexpr float normScale = 1.0f / (kFrame * 0.18f);
    for (int b = 0; b < kSpecBins; ++b) {
        float dMax = 0.0f, wMax = 0.0f;
        for (int k = specLo_[b]; k <= specHi_[b]; ++k) {
            if (magDry_[k] > dMax) dMax = magDry_[k];
            if (magWet_[k] > wMax) wMax = magWet_[k];
        }
        const float rMax = std::max(0.0f, dMax - wMax);
        // Log-like perceptual visual scaling so soft voice details remain clearly visible
        const float clV = clampf(std::log1p(wMax * normScale * 4.5f) / std::log1p(4.5f), 0.0f, 1.0f);
        const float rmV = clampf(std::log1p(rMax * normScale * 5.0f) / std::log1p(5.0f), 0.0f, 1.0f);
        specClean_[b] = specClean_[b] * 0.52f + clV * 0.48f;
        specRemoved_[b] = specRemoved_[b] * 0.52f + rmV * 0.48f;
    }
}

void ClarityAiDsp::getSpectrum(float* outClean, float* outRemoved, int count) const noexcept {
    const int n = std::min(count, kSpecBins);
    if (outClean) {
        for (int i = 0; i < n; ++i) outClean[i] = specClean_[i];
    }
    if (outRemoved) {
        for (int i = 0; i < n; ++i) outRemoved[i] = specRemoved_[i];
    }
}

void ClarityAiDsp::processRnnFrame(bool doubleMode) noexcept {
    // Advance exact 2-frame latency-aligned dry pipeline
    std::memcpy(dryOutL_, dryPrevL_, sizeof(dryOutL_));
    std::memcpy(dryOutR_, dryPrevR_, sizeof(dryOutR_));
    std::memcpy(dryPrevL_, dryNextL_, sizeof(dryPrevL_));
    std::memcpy(dryPrevR_, dryNextR_, sizeof(dryPrevR_));

    if (!rnnL_ || !rnnR_) {
        std::memcpy(outBufL_, dryOutL_, sizeof(outBufL_));
        std::memcpy(outBufR_, dryOutR_, sizeof(outBufR_));
        return;
    }

    if (doubleMode) {
        // Dual independent neural engines for stereo interviews / wide recordings
        for (int i = 0; i < kFrame; ++i) rnnIn_[i] = clampf(inBufL_[i], -1.0f, 1.0f) * kRnnScale;
        const float vadL = rnnoise_process_frame(rnnL_, rnnOut_, rnnIn_);
        for (int i = 0; i < kFrame; ++i) outBufL_[i] = rnnOut_[i] * kRnnInvScale;

        for (int i = 0; i < kFrame; ++i) rnnIn_[i] = clampf(inBufR_[i], -1.0f, 1.0f) * kRnnScale;
        const float vadR = rnnoise_process_frame(rnnR_, rnnOut_, rnnIn_);
        for (int i = 0; i < kFrame; ++i) outBufR_[i] = rnnOut_[i] * kRnnInvScale;

        vadProb_ = std::max(vadL, vadR);
    } else {
        // Linked SINGLE mode (ideal for Voice-Over!): run neural model on Mid = (L+R)*0.5
        double midE = 0.0, sideE = 0.0;
        for (int i = 0; i < kFrame; ++i) {
            const float mid = 0.5f * (inBufL_[i] + inBufR_[i]);
            const float sd = 0.5f * (inBufL_[i] - inBufR_[i]);
            rnnIn_[i] = clampf(mid, -1.0f, 1.0f) * kRnnScale;
            midE += static_cast<double>(mid * mid);
            sideE += static_cast<double>(sd * sd);
        }
        vadProb_ = rnnoise_process_frame(rnnL_, rnnOut_, rnnIn_);

        double dryMidE = 0.0, wetMidE = 0.0;
        for (int i = 0; i < kFrame; ++i) {
            const float dm = 0.5f * (dryOutL_[i] + dryOutR_[i]);
            const float ds = 0.5f * (dryOutL_[i] - dryOutR_[i]);
            const float wm = rnnOut_[i] * kRnnInvScale;
            sideBuf_[i] = ds;
            outBufL_[i] = wm;
            dryMidE += static_cast<double>(dm * dm);
            wetMidE += static_cast<double>(wm * wm);
        }

        monoLike_ = (sideE <= midE * 0.004);
        lastFrameGainRatio_ = frameGainRatio_;
        if (dryMidE > 1e-8) {
            const float ratio = static_cast<float>(std::sqrt(wetMidE / dryMidE));
            frameGainRatio_ = clampf(ratio, 0.02f, 1.0f);
        } else {
            frameGainRatio_ = 1.0f;
        }

        if (monoLike_) {
            // Pure mono voice-over: direct RNNoise output keeps full pitch-filter restoration!
            std::memcpy(outBufR_, outBufL_, sizeof(outBufR_));
        } else {
            // True stereo input: linearly ramp broadband neural gain mask onto Side channel
            for (int i = 0; i < kFrame; ++i) {
                const float t = static_cast<float>(i) / kFrame;
                const float g = lastFrameGainRatio_ + (frameGainRatio_ - lastFrameGainRatio_) * t;
                const float wm = outBufL_[i];
                const float ws = sideBuf_[i] * g;
                outBufL_[i] = wm + ws;
                outBufR_[i] = wm - ws;
            }
        }
    }

    // Track real frame RMS reduction & neural activity
    double inSum = 0.0, outSum = 0.0;
    for (int i = 0; i < kFrame; ++i) {
        const float d = 0.5f * (dryOutL_[i] + dryOutR_[i]);
        const float w = 0.5f * (outBufL_[i] + outBufR_[i]);
        inSum += static_cast<double>(d * d);
        outSum += static_cast<double>(w * w);
    }
    lastInRms_ = static_cast<float>(std::sqrt(inSum / kFrame));
    lastOutRms_ = static_cast<float>(std::sqrt(outSum / kFrame));
    if (lastInRms_ > 1e-4f) {
        const float remRatio = clampf(1.0f - lastOutRms_ / lastInRms_, 0.0f, 1.0f);
        aiActivity_ = aiActivity_ * 0.65f + remRatio * 0.35f;
        const float gr = clampf(20.0f * std::log10(lastInRms_ / std::max(lastOutRms_, 1e-5f)), 0.0f, 24.0f);
        lastFrameGrDb_ = lastFrameGrDb_ * 0.65f + gr * 0.35f;
    } else {
        aiActivity_ *= 0.85f;
        lastFrameGrDb_ *= 0.85f;
    }

    if (warmupFrames_ < 8) warmupFrames_++;
    updateSpectrum();
}

void ClarityAiDsp::processSample48k(float rawL, float rawR, float& wetL, float& wetR,
                                    float& alignedDryL, float& alignedDryR, bool doubleMode) noexcept {
    alignedDryL = dryOutL_[framePos_];
    alignedDryR = dryOutR_[framePos_];
    wetL = outBufL_[framePos_];
    wetR = outBufR_[framePos_];

    inBufL_[framePos_] = rawL;
    inBufR_[framePos_] = rawR;
    dryNextL_[framePos_] = rawL;
    dryNextR_[framePos_] = rawR;

    if (++framePos_ >= kFrame) {
        processRnnFrame(doubleMode);
        framePos_ = 0;
    }
}

float ClarityAiDsp::processBlock(float* l, float* r, int count, float amount, int model,
                                 bool doubleMode, float width, bool auditionOrig,
                                 bool bypass, float* outTel) {
    const float targetBypass = (bypass || amount <= 0.002f) ? 0.0f : 1.0f;
    if (targetBypass == 0.0f && smoothBypass_ < 0.001f) {
        smoothBypass_ = 0.0f;
        aiActivity_ = 0.0f;
        lastFrameGrDb_ = 0.0f;
        if (outTel) { outTel[0] = -60.0f; outTel[1] = -60.0f; outTel[2] = -60.0f; outTel[3] = 0.0f; outTel[4] = 0.0f; }
        return 0.0f;
    }

    const float targetAmt = clampf(amount, 0.0f, 1.0f);
    const float safeW = clampf(width, 0.0f, 1.0f);

    // 3 genuinely distinct voice-over profiles:
    //   0 = Broad Voice : natural neural clean + slight high-air preserve + gentle -3 dB echo tail duck
    //   1 = Deep Clean  : full-strength neural + strong -12 dB VAD-gated room De-Reverb
    //   2 = Eco Voice   : light transparent studio hiss/AC polish + rich condenser air preserve
    const float modeAmtScale = (model == 1) ? 1.00f : (model == 2 ? 0.62f : 0.90f);
    const float airKeepMax = (model == 1) ? 0.05f : (model == 2 ? 0.38f : 0.20f);
    const float deReverbFloor = (model == 1) ? 0.25f : (model == 2 ? 1.00f : 0.71f); // -12 / 0 / -3 dB
    const int holdMaxSamples = static_cast<int>(sr_ * 0.065); // 65 ms hangover protects soft word endings

    const float bypassCoeff = static_cast<float>(1.0 - std::exp(-1.0 / (0.008 * sr_)));
    const float amtCoeff = static_cast<float>(1.0 - std::exp(-1.0 / (0.015 * sr_)));
    const float drAtkCoeff = static_cast<float>(1.0 - std::exp(-1.0 / (0.006 * sr_)));
    const float drRelCoeff = static_cast<float>(1.0 - std::exp(-1.0 / (0.085 * sr_)));
    const float vadCoeff = static_cast<float>(1.0 - std::exp(-1.0 / (0.025 * sr_)));

    float inPk = 0.0f, outPk = 0.0f, remPk = 0.0f;

    for (int i = 0; i < count; ++i) {
        const float rawL = std::isfinite(l[i]) ? l[i] : 0.0f;
        const float rawR = std::isfinite(r[i]) ? r[i] : 0.0f;
        const float ip = std::max(std::fabs(rawL), std::fabs(rawR));
        if (ip > inPk) inPk = ip;

        smoothAmt_ += (targetAmt - smoothAmt_) * amtCoeff;
        smoothBypass_ += (targetBypass - smoothBypass_) * bypassCoeff;

        float alignedDryL = rawL, alignedDryR = rawR;
        float rnL = 0.0f, rnR = 0.0f;

        if (!needResample_) {
            processSample48k(rawL, rawR, rnL, rnR, alignedDryL, alignedDryR, doubleMode);
        } else {
            // Exact delay-matched dry ring for arbitrary sample rates (e.g., 44.1 / 96 kHz)
            int readDry = rsDryIdx_ - rsDryDelay_;
            if (readDry < 0) readDry += kDryMax;
            alignedDryL = rsDryRingL_[readDry];
            alignedDryR = rsDryRingR_[readDry];
            rsDryRingL_[rsDryIdx_] = rawL;
            rsDryRingR_[rsDryIdx_] = rawR;
            if (++rsDryIdx_ >= kDryMax) rsDryIdx_ = 0;

            // Upsample/resample incoming sample interval to 48 kHz RNNoise rate
            const double inStep = 1.0 / rsRatio_;
            while (rsInPhase_ < 1.0) {
                const float t = static_cast<float>(rsInPhase_);
                const float sL = rsPrevInL_ + (rawL - rsPrevInL_) * t;
                const float sR = rsPrevInR_ + (rawR - rsPrevInR_) * t;
                float wL = 0.0f, wR = 0.0f, dummyDL = 0.0f, dummyDR = 0.0f;
                processSample48k(sL, sR, wL, wR, dummyDL, dummyDR, doubleMode);
                rsOutRingL_[rsOutWrite_] = wL;
                rsOutRingR_[rsOutWrite_] = wR;
                rsOutWrite_ = (rsOutWrite_ + 1) & (kRsRing - 1);
                rsInPhase_ += inStep;
            }
            rsInPhase_ -= 1.0;
            rsPrevInL_ = rawL;
            rsPrevInR_ = rawR;

            // Interpolate 48 kHz RNNoise output back to session sample rate
            const int avail = (rsOutWrite_ - rsOutRead_) & (kRsRing - 1);
            if (avail >= 2) {
                const int i0 = rsOutRead_;
                const int i1 = (rsOutRead_ + 1) & (kRsRing - 1);
                const float frac = static_cast<float>(rsOutPhase_);
                rnL = rsOutRingL_[i0] + (rsOutRingL_[i1] - rsOutRingL_[i0]) * frac;
                rnR = rsOutRingR_[i0] + (rsOutRingR_[i1] - rsOutRingR_[i0]) * frac;
                rsOutPhase_ += rsRatio_;
                const int adv = std::min(static_cast<int>(rsOutPhase_), avail - 1);
                rsOutRead_ = (rsOutRead_ + adv) & (kRsRing - 1);
                rsOutPhase_ -= adv;
            }
        }

        // Smooth neural VAD + 65ms hangover for adaptive room De-Reverb & air preserve
        vadSmooth_ += (vadProb_ - vadSmooth_) * vadCoeff;
        if (vadProb_ > 0.48f) {
            vadHoldSamples_ = holdMaxSamples;
        } else if (vadHoldSamples_ > 0) {
            vadHoldSamples_--;
        }

        const float effAmt = clampf(smoothAmt_ * modeAmtScale, 0.0f, 1.0f);
        const float targetDr = (vadHoldSamples_ > 0 || vadSmooth_ > 0.42f)
            ? 1.0f
            : (1.0f - effAmt * (1.0f - deReverbFloor));
        deReverbGain_ += (targetDr - deReverbGain_) * ((targetDr > deReverbGain_) ? drAtkCoeff : drRelCoeff);

        // Apply VAD-gated high-end air preservation (>9.5 kHz, ONLY while voice is present!)
        airLpStateL_ = airLpStateL_ * airAlpha_ + alignedDryL * (1.0f - airAlpha_);
        airLpStateR_ = airLpStateR_ * airAlpha_ + alignedDryR * (1.0f - airAlpha_);
        const float dryAirL = alignedDryL - airLpStateL_;
        const float dryAirR = alignedDryR - airLpStateR_;
        const float airBlend = airKeepMax * clampf((vadSmooth_ - 0.15f) / 0.55f, 0.0f, 1.0f);

        float cleanL = rnL * deReverbGain_ + dryAirL * airBlend;
        float cleanR = rnR * deReverbGain_ + dryAirR * airBlend;

        // Blend neural-cleaned output with EXACT latency-aligned dry by Amount
        float wetL = alignedDryL * (1.0f - effAmt) + cleanL * effAmt;
        float wetR = alignedDryR * (1.0f - effAmt) + cleanR * effAmt;

        // Stereo width control
        const float mid = (wetL + wetR) * 0.5f;
        const float side = (wetL - wetR) * 0.5f * safeW;
        wetL = mid + side;
        wetR = mid - side;

        const float rm = std::max(std::fabs(alignedDryL - wetL), std::fabs(alignedDryR - wetR));
        if (rm > remPk) remPk = rm;

        const float bm = auditionOrig ? 0.0f : smoothBypass_;
        float oL = alignedDryL * (1.0f - bm) + wetL * bm;
        float oR = alignedDryR * (1.0f - bm) + wetR * bm;
        if (std::fabs(oL) > 0.90f) oL = static_cast<float>(fastTanh(oL * 1.05) / 1.05);
        if (std::fabs(oR) > 0.90f) oR = static_cast<float>(fastTanh(oR * 1.05) / 1.05);
        const float sL = std::isfinite(oL) ? clampf(oL, -0.99f, 0.99f) : 0.0f;
        const float sR = std::isfinite(oR) ? clampf(oR, -0.99f, 0.99f) : 0.0f;
        l[i] = sL; r[i] = sR;
        const float op = std::max(std::fabs(sL), std::fabs(sR));
        if (op > outPk) outPk = op;
    }

    if (outTel) {
        outTel[0] = clampf(linToDbF(inPk), -60.0f, 6.0f);
        outTel[1] = clampf(linToDbF(outPk), -60.0f, 6.0f);
        outTel[2] = clampf(linToDbF(remPk), -60.0f, 6.0f);
        outTel[3] = (vadProb_ > 0.45f) ? 1.0f : 0.0f;
        outTel[4] = aiActivity_;
    }
    return -lastFrameGrDb_ * clampf(smoothAmt_ * modeAmtScale, 0.0f, 1.0f);
}

// ============================================================
// 4. KOBIR FRESH AIR — PC-Grade Phase-Matched Air & 2x Oversampled Exciter
// ============================================================
FreshAirDsp::FreshAirDsp(double sr) { setSampleRate(sr); }
void FreshAirDsp::setSampleRate(double sr) noexcept {
    sr_ = clampd(sr, 22050.0, 192000.0);
    filtersReady_ = false;
    lastFlavor_ = -1;
}
void FreshAirDsp::updateFlavorFilters(int flavor) noexcept {
    const int f = std::max(0, std::min(2, flavor));
    const double nyq = sr_ * 0.46;
    if (f == 0) {
        // SILKY (Dolby-A inspired: smooth 2.6 kHz presence + broad 12.5 kHz silky air)
        mHpL_.setHighPass(1450.0, sr_, 0.62); mHpR_.copyFrom(mHpL_);
        mPkL_.setPeaking(2600.0, 5.2, 0.68, sr_); mPkR_.copyFrom(mPkL_);
        hHpL_.setHighPass(6400.0, sr_, 0.62); hHpR_.copyFrom(hHpL_);
        hShL_.setHighShelf(std::min(12500.0, nyq), 7.2, sr_, 0.65); hShR_.copyFrom(hShL_);
    } else if (f == 1) {
        // CRISP (Slate Fresh Air inspired: clear 3.6 kHz sheen + 10.5 kHz open sparkle)
        mHpL_.setHighPass(1900.0, sr_, 0.68); mHpR_.copyFrom(mHpL_);
        mPkL_.setPeaking(3600.0, 6.2, 0.78, sr_); mPkR_.copyFrom(mPkL_);
        hHpL_.setHighPass(7000.0, sr_, 0.68); hHpR_.copyFrom(hHpL_);
        hShL_.setHighShelf(std::min(10500.0, nyq), 8.0, sr_, 0.72); hShR_.copyFrom(hShL_);
    } else {
        // TAPE (Maag / Studer Analog Air: warm 2.2 kHz lift + 14.5 kHz airy top)
        mHpL_.setHighPass(1250.0, sr_, 0.58); mHpR_.copyFrom(mHpL_);
        mPkL_.setPeaking(2200.0, 4.8, 0.65, sr_); mPkR_.copyFrom(mPkL_);
        hHpL_.setHighPass(7600.0, sr_, 0.60); hHpR_.copyFrom(hHpL_);
        hShL_.setHighShelf(std::min(14500.0, nyq), 8.5, sr_, 0.62); hShR_.copyFrom(hShL_);
    }
    sibHp_.setHighPass(5200.0, sr_, 0.7071);
    sibLp_.setLowPass(std::min(8800.0, nyq), sr_, 0.7071);
    // Anti-aliasing LPF running at 2*sr for 2x oversampled exciter
    const double osSr = sr_ * 2.0;
    osLpL_.setLowPass(sr_ * 0.43, osSr, 0.7071);
    osLpR_.copyFrom(osLpL_);
    lastFlavor_ = f;
    filtersReady_ = true;
}
void FreshAirDsp::processBlock(float* l, float* r, int count,
                               float inGainDb, float midAir, float highAir, float trimDb,
                               bool harmOn, float harmAmt, bool midSide, float mix,
                               int flavor, bool sibilanceGuard, bool autoTrim, int oversampling,
                               bool bypass, float* outTel) {
    const double targetBypass = bypass ? 0.0 : 1.0;
    if (targetBypass == 0.0 && smoothBypass_ < 0.001) {
        smoothBypass_ = 0.0;
        if (outTel) {
            outTel[0] = -60.0f; outTel[1] = -60.0f; outTel[2] = peakHoldDb_;
            outTel[3] = 0.0f; outTel[4] = 0.0f;
            outTel[5] = 0.0f; outTel[6] = 0.0f; outTel[7] = 0.0f;
        }
        return;
    }
    if (!filtersReady_ || lastFlavor_ != flavor) {
        updateFlavorFilters(flavor);
    }
    const double inG = dbToLin(clampd(inGainDb, -12.0, 12.0));
    const double targetTrim = dbToLin(clampd(trimDb, -24.0, 12.0));
    const double targetMid = (clampd(midAir, 0.0, 100.0) / 100.0) * 0.92;
    const double targetHigh = (clampd(highAir, 0.0, 100.0) / 100.0) * 1.05;
    const double targetMix = clampd(mix, 0.0, 1.0);
    if (!init_) {
        smoothMid_ = targetMid; smoothHigh_ = targetHigh;
        smoothTrim_ = targetTrim; smoothMix_ = targetMix;
        smoothBypass_ = targetBypass;
        autoGain_ = 1.0;
        init_ = true;
    }
    const bool doHarm = harmOn && harmAmt > 0.01f;
    const bool doOs2x = doHarm && oversampling >= 2;
    const double hDrv = clampd(harmAmt, 0.0, 1.0) * (flavor == 2 ? 0.55 : 0.44);
    const double evenWt = (flavor == 0) ? 0.24 : (flavor == 1 ? 0.16 : 0.12);
    const double oddWt = (flavor == 2) ? 1.15 : 0.92;
    const double att = std::exp(-1.0 / (0.0020 * sr_));
    const double rel = std::exp(-1.0 / (0.048 * sr_));
    const double sibAtt = std::exp(-1.0 / (0.0018 * sr_));
    const double sibRel = std::exp(-1.0 / (0.055 * sr_));
    const double rmsCoeff = 1.0 - std::exp(-1.0 / (0.280 * sr_));
    const double dcR = 0.9965; // ~25 Hz DC blocker for clean asymmetric harmonics

    float pk = 0.0f;
    double sumSq = 0.0;
    double minSibGain = 1.0;
    double sumAddEnergy = 0.0;

    for (int i = 0; i < count; ++i) {
        smoothMid_ += (targetMid - smoothMid_) * 0.003;
        smoothHigh_ += (targetHigh - smoothHigh_) * 0.003;
        smoothTrim_ += (targetTrim - smoothTrim_) * 0.003;
        smoothMix_ += (targetMix - smoothMix_) * 0.003;
        smoothBypass_ += (targetBypass - smoothBypass_) * 0.005;

        const double dryL = l[i] * inG, dryR = r[i] * inG;
        const double srcL = midSide ? 0.5 * (dryL + dryR) : dryL;
        const double srcR = midSide ? srcL : dryR;

        // Smart S/SH/CH Sibilance-Aware Dynamic Air Guard (5.2–8.8 kHz detector)
        double sibGuard = 1.0;
        if (sibilanceGuard) {
            const double mono = 0.5 * (srcL + srcR);
            const double sib = std::fabs(sibLp_.process(sibHp_.process(mono)));
            sibEnv_ = flushDenorm(sib > sibEnv_ ? sibAtt * sibEnv_ + (1.0 - sibAtt) * sib : sibRel * sibEnv_ + (1.0 - sibRel) * sib);
            if (sibEnv_ > 0.065) {
                const double ratio = (sibEnv_ - 0.065) * 6.5;
                sibGuard = clampd(1.0 / (1.0 + ratio), 0.25, 1.0); // up to -12 dB sibilance guard
            }
            if (sibGuard < minSibGain) minSibGain = sibGuard;
        } else {
            sibEnv_ = 0.0;
        }

        // Phase-gentle Parallel Air Bands
        const double mL = mPkL_.process(mHpL_.process(srcL)), mR = mPkR_.process(mHpR_.process(srcR));
        const double mPk = std::max(std::fabs(mL), std::fabs(mR));
        mEnv_ = flushDenorm(mPk > mEnv_ ? att * mEnv_ + (1.0 - att) * mPk : rel * mEnv_ + (1.0 - rel) * mPk);
        const double mDyn = mEnv_ > 0.16 ? clampd(0.16 / mEnv_, 0.45, 1.0) : 1.0;

        const double hL = hShL_.process(hHpL_.process(srcL)), hR = hShR_.process(hHpR_.process(srcR));
        const double hPk = std::max(std::fabs(hL), std::fabs(hR));
        hEnv_ = flushDenorm(hPk > hEnv_ ? att * hEnv_ + (1.0 - att) * hPk : rel * hEnv_ + (1.0 - rel) * hPk);
        const double hDyn = hEnv_ > 0.12 ? clampd(0.12 / hEnv_, 0.42, 1.0) : 1.0;

        // Sibilance guard smoothly pulls back harshness while leaving vowels & super-air open
        const double mGain = mDyn * smoothMid_ * (0.45 + 0.55 * sibGuard);
        const double hGain = hDyn * smoothHigh_ * (0.35 + 0.65 * sibGuard);

        double addL = mL * mGain + hL * hGain;
        double addR = mR * mGain + hR * hGain;

        // Optional 2x Oversampled Even+Odd Tube/Tape Harmonic Exciter + DC Blocker
        if (doHarm) {
            auto shapeSample = [&](double x) noexcept -> double {
                const double driven = x * 2.1;
                const double odd = fastTanh(driven) * oddWt;
                const double even = (driven * driven) / (1.0 + std::fabs(driven)) * evenWt;
                return (odd + even) * hDrv;
            };
            if (doOs2x) {
                const double midInL = 0.5 * (prevAddL_ + addL);
                const double midInR = 0.5 * (prevAddR_ + addR);
                prevAddL_ = addL;
                prevAddR_ = addR;
                const double y0L = osLpL_.process(shapeSample(midInL));
                const double y1L = osLpL_.process(shapeSample(addL));
                const double y0R = osLpR_.process(shapeSample(midInR));
                const double y1R = osLpR_.process(shapeSample(addR));
                addL += 0.5 * (y0L + y1L);
                addR += 0.5 * (y0R + y1R);
            } else {
                addL += shapeSample(addL);
                addR += shapeSample(addR);
            }
            // DC blocker removes any asymmetric even-harmonic DC offset
            const double dcOutL = addL - dcX1L_ + dcR * dcY1L_;
            dcX1L_ = flushDenorm(addL); dcY1L_ = flushDenorm(dcOutL);
            const double dcOutR = addR - dcX1R_ + dcR * dcY1R_;
            dcX1R_ = flushDenorm(addR); dcY1R_ = flushDenorm(dcOutR);
            addL = dcOutL;
            addR = dcOutR;
        } else {
            prevAddL_ = addL; prevAddR_ = addR;
        }

        sumAddEnergy += 0.5 * (addL * addL + addR * addR);

        const double preTrimL = dryL + addL;
        const double preTrimR = dryR + addR;

        // Smooth Auto Gain Match (optical RMS matching so sparkle never fools your ears!)
        const double drySq = 0.5 * (dryL * dryL + dryR * dryR);
        const double wetSq = 0.5 * (preTrimL * preTrimL + preTrimR * preTrimR);
        rmsDry_ = flushDenorm(rmsDry_ + (drySq - rmsDry_) * rmsCoeff);
        rmsWet_ = flushDenorm(rmsWet_ + (wetSq - rmsWet_) * rmsCoeff);
        if (autoTrim && rmsWet_ > 1e-6 && rmsDry_ > 1e-6) {
            const double targetAuto = clampd(std::sqrt(rmsDry_ / rmsWet_), 0.36, 1.35);
            autoGain_ += (targetAuto - autoGain_) * 0.0008;
        } else {
            autoGain_ += (1.0 - autoGain_) * 0.002;
        }

        const double bm = smoothMix_ * smoothBypass_;
        const double totalTrim = smoothTrim_ * autoGain_;
        const double oL = dryL * (1.0 - bm) + preTrimL * totalTrim * bm;
        const double oR = dryR * (1.0 - bm) + preTrimR * totalTrim * bm;
        const float fL = std::isfinite(oL) ? clampf(static_cast<float>(oL), -1.2f, 1.2f) : 0.0f;
        const float fR = std::isfinite(oR) ? clampf(static_cast<float>(oR), -1.2f, 1.2f) : 0.0f;
        l[i] = fL; r[i] = fR;
        const float spk = std::max(std::fabs(fL), std::fabs(fR));
        if (spk > pk) pk = spk;
        sumSq += 0.5 * (fL * fL + fR * fR);
    }
    const float pDb = clampf(linToDbF(pk), -60.0f, 6.0f);
    const float rDb = clampf(linToDbF(static_cast<float>(std::sqrt(sumSq / std::max(1, count)))), -60.0f, 6.0f);
    peakHoldDb_ = pDb > peakHoldDb_ ? pDb : std::max(-60.0f, peakHoldDb_ - 0.15f);
    const float sibGuardDb = sibilanceGuard ? clampf(linToDbF(static_cast<float>(minSibGain)), -12.0f, 0.0f) : 0.0f;
    const float airBoostAmt = clampf(static_cast<float>(std::sqrt(sumAddEnergy / std::max(1, count)) * 4.5), 0.0f, 1.0f);
    const float autoTrimDbVal = clampf(linToDbF(static_cast<float>(autoGain_)), -9.0f, 3.0f);
    if (outTel) {
        outTel[0] = pDb;
        outTel[1] = rDb;
        outTel[2] = peakHoldDb_;
        outTel[3] = pk >= 0.99f ? 1.0f : 0.0f;
        outTel[4] = clampf(static_cast<float>(0.5 * (smoothMid_ + smoothHigh_)), 0.0f, 1.0f);
        outTel[5] = sibGuardDb;
        outTel[6] = airBoostAmt;
        outTel[7] = autoTrimDbVal;
    }
}

// ============================================================
// 5. KOBIR VINTAGE VERB (Studio 8-Ch FDN + 4-Stage All-Pass)
// ============================================================
VintageVerbDsp::VintageVerbDsp(double sr) { setSampleRate(sr); }
void VintageVerbDsp::setSampleRate(double sr) {
    sr_ = clampd(sr, 22050.0, 192000.0);
    allocate();
    lastLc_ = lastHc_ = -1.0; lastDecay_ = lastSize_ = -1.0;
}
void VintageVerbDsp::allocate() {
    static const int kBase[kLines] = {1187, 1361, 1543, 1723, 1913, 2111, 2333, 2557};
    static const int kApBase[kAp] = {149, 311, 467, 673};
    const double sc = sr_ / 44100.0;
    const size_t preSz = std::max<size_t>(1024, static_cast<size_t>(sr_ * 0.52));
    preL_.assign(preSz, 0.0f); preR_.assign(preSz, 0.0f); preIdx_ = 0;
    for (int k = 0; k < kLines; ++k) {
        const size_t sz = std::max<size_t>(256, static_cast<size_t>(kBase[k] * sc * 2.2));
        fdn_[k].assign(sz, 0.0f);
        fdnIdx_[k] = 0; fdnLp_[k] = fdnBass_[k] = fdnOut_[k] = 0.0;
        lfoPh_[k] = k * (2.0 * kPi / kLines);
        lfoMod_[k] = lfoStep_[k] = 0.0;
        lineGains_[k] = 0.8;
    }
    for (int a = 0; a < kAp; ++a) {
        const size_t sz = std::max<size_t>(64, static_cast<size_t>(kApBase[a] * sc * 1.4));
        apL_[a].assign(sz, 0.0f); apR_[a].assign(sz, 0.0f);
        apIdxL_[a] = apIdxR_[a] = 0;
    }
}
double VintageVerbDsp::processAp(std::vector<float>& buf, int& idx, double x, double g) noexcept {
    const double del = buf[idx];
    const double y = -x * g + del;
    double w = x + del * g;
    if (std::fabs(w) < 1e-22) w = 0.0;
    buf[idx] = static_cast<float>(clampd(w, -4.0, 4.0));
    if (++idx >= static_cast<int>(buf.size())) idx = 0;
    return y;
}
void VintageVerbDsp::processBlock(float* l, float* r, int count,
                                  float mixPct, float preMs, float decaySec, float sizePct,
                                  float attackPct, float earlyDiffPct, float lateDiffPct,
                                  float modRateHz, float modDepthPct, float highFreqHz, float highShelfDb,
                                  float bassFreqHz, float bassMult, float lowCutHz, float highCutHz,
                                  bool preEq, float widthPct, int colorMode, float colorBwHz,
                                  float algoSizeScale, float algoModScale, float algoDampBias,
                                  float algoChaos, float algoEarlyMix, bool isNonlinear, bool isDirty,
                                  bool bypass) {
    const double targetBypass = (bypass || mixPct <= 0.01f) ? 0.0 : 1.0;
    if (targetBypass == 0.0 && smoothBypass_ < 0.001) { smoothBypass_ = 0.0; return; }

    static const int kBase[kLines] = {1187, 1361, 1543, 1723, 1913, 2111, 2333, 2557};
    const double lc = clampd(lowCutHz, 10.0, 2000.0);
    const double hc = clampd(highCutHz, 1000.0, std::min(20000.0, sr_ * 0.46));
    if (std::fabs(lc - lastLc_) > 5.0) { lcL_.setHighPass(lc, sr_, 0.7071); lcR_.copyFrom(lcL_); lastLc_ = lc; }
    if (std::fabs(hc - lastHc_) > 25.0) { hcL_.setLowPass(hc, sr_, 0.7071); hcR_.copyFrom(hcL_); lastHc_ = hc; }

    const double mix = clampd(mixPct, 0.0, 100.0) / 100.0;
    const double targetDry = std::cos(mix * kPi * 0.5);
    const double targetWet = std::sin(mix * kPi * 0.5);
    const int preSz = static_cast<int>(preL_.size());
    const double targetPre = clampd(preMs * 0.001 * sr_, 0.0, static_cast<double>(preSz - 4));
    const double dec = clampd(decaySec, 0.2, 70.0);
    const double szF = clampd((0.35 + (sizePct / 100.0) * 0.95) * algoSizeScale, 0.30, 1.85);
    const double eDiff = (earlyDiffPct / 100.0) * 0.68;
    const double lDiff = (lateDiffPct / 100.0) * 0.62;
    const double modRate = clampd(modRateHz, 0.01, 10.0) * algoModScale;
    const double scale = sr_ / 44100.0;
    const double modDepthSmp = (modDepthPct / 100.0) * (12.0 + algoChaos * 18.0) * scale;
    const double targetWidth = clampd(widthPct, 0.0, 200.0) / 100.0;
    const double effHi = clampd(std::min<double>(highFreqHz, colorBwHz), 500.0, sr_ * 0.45);
    const double dampA = clampd(1.0 - std::exp(-2.0 * kPi * effHi / sr_), 0.05, 0.95);
    const double shelfAtt = clampd(std::pow(10.0, (highShelfDb - algoDampBias * 18.0) / 40.0), 0.25, 1.05);
    const double bassA = clampd(1.0 - std::exp(-2.0 * kPi * clampd(bassFreqHz, 20.0, 2000.0) / sr_), 0.01, 0.5);
    const double bassG = clampd(0.65 + clampd(bassMult, 0.25, 4.0) * 0.25, 0.45, 1.06);
    const double earlyG = algoEarlyMix * (1.0 - (attackPct / 100.0) * 0.65);
    const double lfoInc = 2.0 * kPi * modRate / sr_;

    if (std::fabs(dec - lastDecay_) > 0.005 || std::fabs(szF - lastSize_) > 0.002 || std::fabs(algoSizeScale - lastScale_) > 0.002) {
        for (int k = 0; k < kLines; ++k) {
            const double bl = clampd(kBase[k] * scale * szF, 64.0, static_cast<double>(fdn_[k].size()) - 48.0);
            targetLen_[k] = bl;
            if (!init_) smoothLen_[k] = bl;
            double g = clampd(std::pow(10.0, -3.0 * (bl / sr_) / dec), 0.10, 0.992);
            lineGains_[k] = isNonlinear ? (g * 0.88) : g;
        }
        lastDecay_ = dec; lastSize_ = szF; lastScale_ = algoSizeScale;
    }
    if (!init_) {
        smoothDry_ = targetDry; smoothWet_ = targetWet; smoothPre_ = targetPre;
        smoothWidth_ = targetWidth; smoothBypass_ = targetBypass;
        init_ = true;
    }
    const bool is1970s = (colorMode == 0);
    const double v70A = clampd(1.0 - std::exp(-2.0 * kPi * 6800.0 / sr_), 0.1, 0.9);
    const bool hasMod = modDepthSmp > 0.001;

    for (int i = 0; i < count; ++i) {
        const double dryL = l[i], dryR = r[i];
        smoothDry_ += (targetDry - smoothDry_) * 0.002;
        smoothWet_ += (targetWet - smoothWet_) * 0.002;
        smoothPre_ += (targetPre - smoothPre_) * 0.001;
        smoothWidth_ += (targetWidth - smoothWidth_) * 0.002;
        smoothBypass_ += (targetBypass - smoothBypass_) * 0.004;

        double inL = dryL, inR = dryR;
        if (preEq) { inL = hcL_.process(lcL_.process(inL)); inR = hcR_.process(lcR_.process(inR)); }

        preL_[preIdx_] = static_cast<float>(inL);
        preR_[preIdx_] = static_cast<float>(inR);
        double rdPre = preIdx_ - smoothPre_;
        while (rdPre < 0.0) rdPre += preSz;
        int pi0 = static_cast<int>(rdPre);
        const double pFrac = rdPre - pi0;
        if (pi0 >= preSz) pi0 -= preSz;
        int pi1 = pi0 + 1; if (pi1 >= preSz) pi1 = 0;
        double pL = preL_[pi0] + (preL_[pi1] - preL_[pi0]) * pFrac;
        double pR = preR_[pi0] + (preR_[pi1] - preR_[pi0]) * pFrac;
        if (++preIdx_ >= preSz) preIdx_ = 0;

        pL = processAp(apL_[0], apIdxL_[0], pL, eDiff);
        pL = processAp(apL_[1], apIdxL_[1], pL, eDiff * 0.85);
        pR = processAp(apR_[0], apIdxR_[0], pR, eDiff);
        pR = processAp(apR_[1], apIdxR_[1], pR, eDiff * 0.85);

        const bool updLfo = ((i & 7) == 0);
        double sum = 0.0;
        for (int k = 0; k < kLines; ++k) {
            const auto& buf = fdn_[k];
            const int sz = static_cast<int>(buf.size());
            double modOff = 0.0;
            if (hasMod) {
                double ph = lfoPh_[k] + lfoInc * (1.0 + k * 0.11 + algoChaos * 0.35);
                if (ph > 2.0 * kPi) ph -= 2.0 * kPi;
                lfoPh_[k] = ph;
                if (updLfo) lfoStep_[k] = (std::sin(ph) * modDepthSmp - lfoMod_[k]) * 0.125;
                lfoMod_[k] += lfoStep_[k];
                modOff = lfoMod_[k];
            }
            smoothLen_[k] += (targetLen_[k] - smoothLen_[k]) * 0.0008;
            double rp = fdnIdx_[k] - clampd(smoothLen_[k] + modOff, 32.0, sz - 4.0);
            while (rp < 0.0) rp += sz;
            int i0 = static_cast<int>(rp);
            const double frac = rp - i0;
            if (i0 >= sz) i0 -= sz;
            int i1 = i0 + 1; if (i1 >= sz) i1 = 0;
            const double raw = buf[i0] + (buf[i1] - buf[i0]) * frac;
            fdnLp_[k] = flushDenorm(fdnLp_[k] + dampA * (raw - fdnLp_[k]));
            const double hf = raw - fdnLp_[k];
            fdnBass_[k] = flushDenorm(fdnBass_[k] + bassA * (fdnLp_[k] - fdnBass_[k]));
            const double mid = fdnLp_[k] - fdnBass_[k];
            fdnOut_[k] = fdnBass_[k] * bassG + mid + hf * shelfAtt;
            sum += fdnOut_[k];
        }
        const double scatter = sum * (2.0 / kLines);
        for (int k = 0; k < kLines; ++k) {
            const double inj = ((k & 1) == 0) ? pL : pR;
            double nv = (fdnOut_[k] - scatter) * lineGains_[k] + inj * 0.26;
            if (isDirty) nv = fastTanh(nv * 1.45) / 1.45;
            if (std::fabs(nv) < 1e-22) nv = 0.0;
            auto& buf = fdn_[k];
            buf[fdnIdx_[k]] = static_cast<float>(clampd(nv, -4.0, 4.0));
            if (++fdnIdx_[k] >= static_cast<int>(buf.size())) fdnIdx_[k] = 0;
        }
        double wL = (fdnOut_[0] + fdnOut_[2] - fdnOut_[4] + fdnOut_[6]) * 0.42 + pL * earlyG;
        double wR = (fdnOut_[1] - fdnOut_[3] + fdnOut_[5] + fdnOut_[7]) * 0.42 + pR * earlyG;
        wL = processAp(apL_[2], apIdxL_[2], wL, lDiff);
        wL = processAp(apL_[3], apIdxL_[3], wL, lDiff * 0.8);
        wR = processAp(apR_[2], apIdxR_[2], wR, lDiff);
        wR = processAp(apR_[3], apIdxR_[3], wR, lDiff * 0.8);
        if (is1970s) {
            v70LpL_ += v70A * (wL - v70LpL_);
            v70LpR_ += v70A * (wR - v70LpR_);
            wL = fastTanh(v70LpL_ * 1.15) / 1.12;
            wR = fastTanh(v70LpR_ * 1.15) / 1.12;
        }
        if (!preEq) { wL = hcL_.process(lcL_.process(wL)); wR = hcR_.process(lcR_.process(wR)); }
        const double mid = 0.5 * (wL + wR), side = 0.5 * (wL - wR) * smoothWidth_;
        wL = mid + side; wR = mid - side;
        const double oL = dryL * (1.0 - smoothBypass_) + (dryL * smoothDry_ + wL * smoothWet_) * smoothBypass_;
        const double oR = dryR * (1.0 - smoothBypass_) + (dryR * smoothDry_ + wR * smoothWet_) * smoothBypass_;
        l[i] = std::isfinite(oL) ? clampf(static_cast<float>(oL), -1.4f, 1.4f) : 0.0f;
        r[i] = std::isfinite(oR) ? clampf(static_cast<float>(oR), -1.4f, 1.4f) : 0.0f;
    }
}

// ============================================================
// 6. KOBIR H-DELAY (Cubic Hermite Fractional Stereo Delay)
// ============================================================
HDelayDsp::HDelayDsp(double sr) { setSampleRate(sr); }
void HDelayDsp::setSampleRate(double sr) {
    sr_ = clampd(sr, 22050.0, 192000.0);
    const size_t sz = std::max<size_t>(16384, static_cast<size_t>(sr_ * 3.6));
    bL_.assign(sz, 0.0f); bR_.assign(sz, 0.0f);
    wIdx_ = 0; lastHp_ = lastLp_ = -1.0;
}
double HDelayDsp::readCubic(const std::vector<float>& buf, double delaySmp) const noexcept {
    const int sz = static_cast<int>(buf.size());
    double pos = wIdx_ - delaySmp;
    while (pos < 0.0) pos += sz;
    int i1 = static_cast<int>(pos);
    const double frac = pos - i1;
    if (i1 >= sz) i1 -= sz;
    const int i0 = (i1 == 0) ? (sz - 1) : (i1 - 1);
    int i2 = i1 + 1; if (i2 >= sz) i2 = 0;
    int i3 = i2 + 1; if (i3 >= sz) i3 = 0;
    const double y0 = buf[i0], y1 = buf[i1], y2 = buf[i2], y3 = buf[i3];
    const double c0 = y1;
    const double c1 = 0.5 * (y2 - y0);
    const double c2 = y0 - 2.5 * y1 + 2.0 * y2 - 0.5 * y3;
    const double c3 = 0.5 * (y3 - y0) + 1.5 * (y1 - y2);
    return ((c3 * frac + c2) * frac + c1) * frac + c0;
}
double HDelayDsp::analogColor(double x, int mode) const noexcept {
    switch (mode) {
        case 1: return fastTanh(x * 1.12) / 1.08;
        case 2: return fastTanh(x * 1.28 + 0.04 * x * x) / 1.18;
        case 3: return fastTanh(x * 1.48) / 1.32;
        case 4: return fastTanh(x * 1.72 + 0.08 * x * x) / 1.45;
        default: return x;
    }
}
void HDelayDsp::processBlock(float* l, float* r, int count,
                             float targetMs, float fbPct, int stereoMode,
                             float modDepthPct, float modRateKnob, float hpHz, float lpHz,
                             bool lofi, int analogMode, float duckPct, bool freeze,
                             float mixPct, float outDb, bool bypass, float* outTel) {
    const double targetBypass = bypass ? 0.0 : 1.0;
    if (targetBypass == 0.0 && smoothBypass_ < 0.001) {
        smoothBypass_ = 0.0;
        if (outTel) { outTel[0] = meterVuDb_; outTel[1] = 0.0f; }
        return;
    }
    const double safeHp = clampd(hpHz, 20.0, 20000.0);
    const double safeLp = clampd(lpHz, 20.0, std::min(20000.0, sr_ * 0.46));
    if (std::fabs(safeHp - lastHp_) > 4.0) { hpL_.setHighPass(safeHp, sr_, 0.7071); hpR_.copyFrom(hpL_); lastHp_ = safeHp; }
    if (std::fabs(safeLp - lastLp_) > 12.0) { lpL_.setLowPass(safeLp, sr_, 0.7071); lpR_.copyFrom(lpL_); lastLp_ = safeLp; }

    const int sz = static_cast<int>(bL_.size());
    const double tSmp = clampd(clampd(targetMs, 1.0, 3500.0) * 0.001 * sr_, 2.0, sz - 8.0);
    double fb = freeze ? 0.999 : (clampd(fbPct, 0.0, 200.0) / 100.0);
    const double targetFb = fb > 1.0 ? 1.0 + (fb - 1.0) * 0.25 : fb;
    const double targetMix = clampd(mixPct, 0.0, 100.0) / 100.0;
    const double targetOut = dbToLin(clampd(outDb, -18.0, 18.0));
    if (!init_) {
        smoothDelay_ = tSmp; smoothFb_ = targetFb; smoothMix_ = targetMix;
        smoothOut_ = targetOut; smoothBypass_ = targetBypass; init_ = true;
    }
    const double modDepth = (clampd(modDepthPct, 0.0, 100.0) / 100.0) * (0.0035 * sr_);
    const double modHz = clampd(0.1 + (clampd(modRateKnob, 0.1, 6000.0) / 6000.0) * 8.0, 0.1, 10.0);
    const double lfoInc = 2.0 * kPi * modHz / sr_;
    const double duckAmt = clampd(duckPct, 0.0, 100.0) / 100.0;
    const double attD = std::exp(-1.0 / (0.005 * sr_));
    const double relD = std::exp(-1.0 / (0.240 * sr_));
    const double noiseAmp = analogMode >= 2 ? 0.00018 * analogMode : 0.0;
    const double lofiA = clampd(1.0 - std::exp(-2.0 * kPi * 3200.0 / sr_), 0.1, 0.85);
    const bool hasMod = modDepth >= 0.001;

    float blockPk = 0.0f;
    for (int i = 0; i < count; ++i) {
        const double dryL = l[i], dryR = r[i];
        smoothDelay_ += (tSmp - smoothDelay_) * 0.0008;
        smoothFb_ += (targetFb - smoothFb_) * 0.0025;
        smoothMix_ += (targetMix - smoothMix_) * 0.003;
        smoothOut_ += (targetOut - smoothOut_) * 0.003;
        smoothBypass_ += (targetBypass - smoothBypass_) * 0.005;

        if (hasMod) {
            lfoPh_ += lfoInc; if (lfoPh_ > 2.0 * kPi) lfoPh_ -= 2.0 * kPi;
            if ((i & 7) == 0) {
                modStepL_ = (std::sin(lfoPh_) * modDepth - modL_) * 0.125;
                modStepR_ = (std::sin(lfoPh_ + kPi * 0.5) * modDepth - modR_) * 0.125;
            }
            modL_ += modStepL_; modR_ += modStepR_;
        } else { modL_ = modR_ = modStepL_ = modStepR_ = 0.0; }

        double tapL = readCubic(bL_, clampd(smoothDelay_ + modL_, 2.0, sz - 8.0));
        double tapR = readCubic(bR_, clampd(smoothDelay_ + modR_, 2.0, sz - 8.0));
        if (lofi) {
            lofiL_ += lofiA * (tapL - lofiL_);
            lofiR_ += lofiA * (tapR - lofiR_);
            tapL = fastTanh(lofiL_ * 1.45) / 1.32;
            tapR = fastTanh(lofiR_ * 1.45) / 1.32;
        }
        if (analogMode > 0) {
            rng_ = rng_ * 1664525u + 1013904223u;
            const double nL = (((rng_ >> 16) & 0xFFFFu) / 32768.0 - 1.0) * noiseAmp;
            rng_ = rng_ * 1664525u + 1013904223u;
            const double nR = (((rng_ >> 16) & 0xFFFFu) / 32768.0 - 1.0) * noiseAmp;
            tapL = analogColor(tapL + nL, analogMode);
            tapR = analogColor(tapR + nR, analogMode);
        }
        if (safeHp > 25.0) { tapL = hpL_.process(tapL); tapR = hpR_.process(tapR); }
        if (safeLp < sr_ * 0.44) { tapL = lpL_.process(tapL); tapR = lpR_.process(tapR); }
        const double stL = clampd(fastTanh(tapL), -1.5, 1.5);
        const double stR = clampd(fastTanh(tapR), -1.5, 1.5);

        const double injL = freeze ? 0.0 : dryL;
        const double injR = freeze ? 0.0 : dryR;
        if (stereoMode == 1) { // PING_PONG
            const double m = 0.5 * (injL + injR);
            bL_[wIdx_] = static_cast<float>(clampd(m + stR * smoothFb_, -3.0, 3.0));
            bR_[wIdx_] = static_cast<float>(clampd(stL * smoothFb_, -3.0, 3.0));
        } else if (stereoMode == 0) { // LEFT
            bL_[wIdx_] = static_cast<float>(clampd(injL + stL * smoothFb_, -3.0, 3.0));
            bR_[wIdx_] = static_cast<float>(clampd(injR * 0.35 + stR * smoothFb_ * 0.72, -3.0, 3.0));
        } else { // RIGHT
            bL_[wIdx_] = static_cast<float>(clampd(injL * 0.35 + stL * smoothFb_ * 0.72, -3.0, 3.0));
            bR_[wIdx_] = static_cast<float>(clampd(injR + stR * smoothFb_, -3.0, 3.0));
        }
        if (++wIdx_ >= sz) wIdx_ = 0;

        double duckG = 1.0;
        if (duckAmt > 0.01) {
            const double dp = std::max(std::fabs(dryL), std::fabs(dryR));
            duckEnv_ = flushDenorm(dp > duckEnv_ ? attD * duckEnv_ + (1.0 - attD) * dp : relD * duckEnv_ + (1.0 - relD) * dp);
            duckG = 1.0 - clampd(duckEnv_ * 4.5 * duckAmt, 0.0, 0.85);
        }
        const double wL = (dryL * (1.0 - smoothMix_ * 0.35) + stL * smoothMix_ * duckG) * smoothOut_;
        const double wR = (dryR * (1.0 - smoothMix_ * 0.35) + stR * smoothMix_ * duckG) * smoothOut_;
        const double oL = dryL * (1.0 - smoothBypass_) + wL * smoothBypass_;
        const double oR = dryR * (1.0 - smoothBypass_) + wR * smoothBypass_;
        const float fL = std::isfinite(oL) ? clampf(static_cast<float>(oL), -1.4f, 1.4f) : 0.0f;
        const float fR = std::isfinite(oR) ? clampf(static_cast<float>(oR), -1.4f, 1.4f) : 0.0f;
        l[i] = fL; r[i] = fR;
        const float pk = std::max(std::fabs(fL), std::fabs(fR));
        if (pk > blockPk) blockPk = pk;
    }
    const float vuDb = clampf(linToDbF(blockPk), -48.0f, 6.0f);
    meterVuDb_ = meterVuDb_ * 0.62f + vuDb * 0.38f;
    if (outTel) {
        outTel[0] = meterVuDb_;
        outTel[1] = blockPk >= 0.98f ? 1.0f : 0.0f;
    }
}

// ============================================================
// 7. KOBIR MASTER LEVEL (BS.1770 LUFS + Lookahead True-Peak)
// ============================================================
MasterLevelDsp::MasterLevelDsp(double sr) { setSampleRate(sr); }
void MasterLevelDsp::setSampleRate(double sr) {
    sr_ = clampd(sr, 22050.0, 192000.0);
    laSamples_ = std::max(16, static_cast<int>(sr_ * 0.0059));
    laL_.assign(laSamples_, 0.0f); laR_.assign(laSamples_, 0.0f); laIdx_ = 0;
    blockFrames_ = std::max(128, static_cast<int>(sr_ * 0.1));
    setupKWeighting();
}
void MasterLevelDsp::setupKWeighting() noexcept {
    kShL_.setHighShelf(1681.97, 4.0, sr_, 0.7071); kShR_.copyFrom(kShL_);
    kHpL_.setHighPass(38.14, sr_, 0.5003); kHpR_.copyFrom(kHpL_);
}
void MasterLevelDsp::resetMeasurements() noexcept {
    blockAccum_ = 0.0; blockCounter_ = 0;
    std::memset(blockHist_, 0, sizeof(blockHist_)); histIdx_ = histCount_ = 0;
    std::memset(allBlocks_, 0, sizeof(allBlocks_)); allIdx_ = allCount_ = 0;
    mom_ = st_ = integ_ = outTp_ = -60.0f;
}
double MasterLevelDsp::tpdf() noexcept {
    rng_ = rng_ * 1103515245u + 12345u;
    const double r1 = ((rng_ >> 16) & 0x7FFFu) / 32768.0 - 0.5;
    rng_ = rng_ * 1103515245u + 12345u;
    const double r2 = ((rng_ >> 16) & 0x7FFFu) / 32768.0 - 0.5;
    return r1 + r2;
}
void MasterLevelDsp::recomputeIntegrated() noexcept {
    if (allCount_ == 0) return;
    const double absGate = std::pow(10.0, (-70.0 + 0.691) / 10.0);
    double s1 = 0.0; int c1 = 0;
    for (int i = 0; i < allCount_; ++i) if (allBlocks_[i] > absGate) { s1 += allBlocks_[i]; ++c1; }
    if (c1 == 0) return;
    const double ung = -0.691 + 10.0 * std::log10(s1 / c1);
    const double relGate = std::pow(10.0, (ung - 10.0 + 0.691) / 10.0);
    double s2 = 0.0; int c2 = 0;
    for (int i = 0; i < allCount_; ++i) if (allBlocks_[i] > relGate) { s2 += allBlocks_[i]; ++c2; }
    if (c2 > 0) {
        const double msq = s2 / c2;
        integ_ = msq <= 1e-10 ? -60.0f : clampf(static_cast<float>(-0.691 + 10.0 * std::log10(msq)), -60.0f, 6.0f);
    }
}
float MasterLevelDsp::processBlock(float* l, float* r, int count,
                                   float inTrimDb, float gainAppliedDb, float ceilingDbtp,
                                   float edgeRoundPct, int ditherBits, int osFactor,
                                   bool extMomentary, bool bypass, float* outTel) {
    const double targetBypass = bypass ? 0.0 : 1.0;
    if (targetBypass == 0.0 && smoothBypass_ < 0.001) {
        smoothBypass_ = 0.0;
        if (outTel) { outTel[0] = vuL_; outTel[1] = vuR_; outTel[2] = mom_; outTel[3] = st_; outTel[4] = integ_; outTel[5] = outTp_; }
        return 0.0f;
    }
    const double targetTrim = dbToLin(clampd(inTrimDb, -12.0, 12.0) + clampd(gainAppliedDb, -18.0, 18.0));
    if (!init_) { smoothTrim_ = targetTrim; smoothBypass_ = targetBypass; init_ = true; }
    const double ceilLin = dbToLin(clampd(ceilingDbtp, -6.0, -0.01));
    const double rnd = clampd(edgeRoundPct, 0.0, 100.0) / 100.0;
    const double attC = std::exp(-1.0 / (0.0018 * sr_));
    const double relC = std::exp(-1.0 / ((0.065 + rnd * 0.08) * sr_));
    const double knee = ceilLin * (1.0 - rnd * 0.28);
    const double tanhNorm = std::tanh(1.45);
    const double osF = osFactor >= 8 ? 0.125 : (osFactor >= 4 ? 0.095 : 0.065);

    float pkL = 0.0f, pkR = 0.0f;
    double truePk = 0.0, minG = 1.0;

    for (int i = 0; i < count; ++i) {
        smoothTrim_ += (targetTrim - smoothTrim_) * 0.0025;
        smoothBypass_ += (targetBypass - smoothBypass_) * 0.004;
        const double dryL = l[i], dryR = r[i];
        const double inL = dryL * smoothTrim_, inR = dryR * smoothTrim_;
        laL_[laIdx_] = static_cast<float>(inL);
        laR_[laIdx_] = static_cast<float>(inR);
        int rd = laIdx_ + 1; if (rd >= laSamples_) rd = 0;
        const double delL = laL_[rd], delR = laR_[rd];
        laIdx_ = rd;

        const double aL0 = std::fabs(inL), aL1 = std::fabs(prevL_);
        const double aR0 = std::fabs(inR), aR1 = std::fabs(prevR_);
        const double tpL = std::max(std::max(aL0, aL1), 0.5 * (aL0 + aL1) + std::fabs(inL - prevL_) * osF);
        const double tpR = std::max(std::max(aR0, aR1), 0.5 * (aR0 + aR1) + std::fabs(inR - prevR_) * osF);
        prevL_ = inL; prevR_ = inR;
        const double detPk = std::max(tpL, tpR);

        double desG = 1.0;
        if (rnd > 0.01 && detPk > knee && detPk <= ceilLin) {
            const double frac = (detPk - knee) / std::max(1e-6, ceilLin - knee);
            const double curved = knee + (ceilLin - knee) * fastTanh(frac * 1.45) / tanhNorm;
            desG = clampd(curved / detPk, 0.05, 1.0);
        } else if (detPk > ceilLin) {
            desG = clampd(ceilLin / detPk, 0.01, 1.0);
        }
        limG_ = desG < limG_ ? attC * limG_ + (1.0 - attC) * desG : relC * limG_ + (1.0 - relC) * desG;
        if (limG_ < minG) minG = limG_;

        double limL = delL * limG_, limR = delR * limG_;
        if (std::fabs(limL) > ceilLin) limL = fastTanh(limL / ceilLin) * ceilLin;
        if (std::fabs(limR) > ceilLin) limR = fastTanh(limR / ceilLin) * ceilLin;
        double oL = dryL * (1.0 - smoothBypass_) + limL * smoothBypass_;
        double oR = dryR * (1.0 - smoothBypass_) + limR * smoothBypass_;

        if (ditherBits == 16 || ditherBits == 24) {
            const double lsb = ditherBits == 16 ? (1.0 / 32768.0) : (1.0 / 8388608.0);
            const double rL = std::round((oL + tpdf() * lsb - errL_ * 0.5) / lsb) * lsb;
            const double rR = std::round((oR + tpdf() * lsb - errR_ * 0.5) / lsb) * lsb;
            errL_ = rL - oL; errR_ = rR - oR;
            oL = clampd(rL, -ceilLin, ceilLin);
            oR = clampd(rR, -ceilLin, ceilLin);
        }
        const float fL = std::isfinite(oL) ? static_cast<float>(oL) : 0.0f;
        const float fR = std::isfinite(oR) ? static_cast<float>(oR) : 0.0f;
        l[i] = fL; r[i] = fR;
        const float al = std::fabs(fL), ar = std::fabs(fR);
        if (al > pkL) pkL = al;
        if (ar > pkR) pkR = ar;
        if (std::max(al, ar) > truePk) truePk = std::max(al, ar);

        const double kL = kHpL_.process(kShL_.process(oL));
        const double kR = kHpR_.process(kShR_.process(oR));
        blockAccum_ += (kL * kL + kR * kR);
        if (++blockCounter_ >= blockFrames_) {
            const double msq = blockAccum_ / blockCounter_;
            blockAccum_ = 0.0; blockCounter_ = 0;
            blockHist_[histIdx_] = msq;
            histIdx_ = (histIdx_ + 1) % 30;
            if (histCount_ < 30) ++histCount_;
            const int mLen = std::min(extMomentary ? 30 : 4, histCount_);
            double mSum = 0.0;
            for (int m = 0; m < mLen; ++m) mSum += blockHist_[(histIdx_ - 1 - m + 30) % 30];
            const double mAvg = mSum / std::max(1, mLen);
            mom_ = mAvg <= 1e-10 ? -60.0f : clampf(static_cast<float>(-0.691 + 10.0 * std::log10(mAvg)), -60.0f, 6.0f);
            double sSum = 0.0;
            for (int s = 0; s < histCount_; ++s) sSum += blockHist_[s];
            const double sAvg = sSum / std::max(1, histCount_);
            st_ = sAvg <= 1e-10 ? -60.0f : clampf(static_cast<float>(-0.691 + 10.0 * std::log10(sAvg)), -60.0f, 6.0f);
            allBlocks_[allIdx_] = msq;
            allIdx_ = (allIdx_ + 1) % 600;
            if (allCount_ < 600) ++allCount_;
            if (++lufsTick_ >= 3 || allCount_ <= 5) { lufsTick_ = 0; recomputeIntegrated(); }
        }
    }
    vuL_ = vuL_ * 0.65f + clampf(linToDbF(pkL), -36.0f, 6.0f) * 0.35f;
    vuR_ = vuR_ * 0.65f + clampf(linToDbF(pkR), -36.0f, 6.0f) * 0.35f;
    outTp_ = clampf(static_cast<float>(linToDbD(std::max(truePk, 1e-4))), -60.0f, 3.0f);
    const float grDb = std::min(0.0f, static_cast<float>(linToDbD(std::max(minG, 1e-3))));
    if (outTel) {
        outTel[0] = vuL_; outTel[1] = vuR_; outTel[2] = mom_;
        outTel[3] = st_; outTel[4] = integ_; outTel[5] = outTp_;
    }
    return grDb;
}

} // namespace kobir_v2
