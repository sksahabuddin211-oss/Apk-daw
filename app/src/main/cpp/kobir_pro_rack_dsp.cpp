#include "kobir_pro_rack_dsp.h"
#include <algorithm>
#include <cstring>

namespace kobir_rack {

namespace {
inline float clampf(float x, float lo, float hi) noexcept {
    return x < lo ? lo : (x > hi ? hi : x);
}
inline double clampd(double x, double lo, double hi) noexcept {
    return x < lo ? lo : (x > hi ? hi : x);
}
inline double dbToLin(double db) noexcept { return std::exp(db * 0.11512925464970229); }
inline float linToDbF(float x) noexcept { return 20.0f * std::log10(std::max(x, 1e-4f)); }
inline double linToDbD(double x) noexcept { return 20.0 * std::log10(std::max(x, 1e-6)); }

// Zero-latency 2x oversampled soft saturation (midpoint + current sample) to eliminate aliasing
inline double sat2x(double x, double& prev, double drv) noexcept {
    const double mid = 0.5 * (x + prev);
    prev = x;
    return 0.5 * (fastTanh(mid * drv) + fastTanh(x * drv));
}

inline double readLin(const std::vector<float>& buf, int writeIdx, double delaySmp) noexcept {
    const int sz = static_cast<int>(buf.size());
    if (sz <= 4) return 0.0;
    const double maxD = static_cast<double>(sz - 3);
    double pos = static_cast<double>(writeIdx) - clampd(delaySmp, 1.0, maxD);
    if (pos < 0.0) pos += sz;
    if (pos < 0.0) pos += sz;
    int i0 = static_cast<int>(pos);
    if (i0 >= sz) i0 -= sz;
    int i1 = i0 + 1;
    if (i1 >= sz) i1 = 0;
    const double frac = pos - static_cast<double>(static_cast<int>(pos));
    const double s0 = static_cast<double>(buf[i0]);
    const double s1 = static_cast<double>(buf[i1]);
    return s0 + (s1 - s0) * frac;
}

inline double tinyNoise(uint32_t& rng) noexcept {
    rng = rng * 1664525u + 1013904223u;
    return static_cast<double>((rng >> 16) & 0xFFFFu) / 32768.0 - 1.0;
}
} // namespace

// ============================================================
// ExtBiquad coefficient builders (RBJ Cookbook)
// ============================================================
void ExtBiquad::setLowPass(double fc, double sr, double q) noexcept {
    const double f = clampd(fc, 20.0, sr * 0.45);
    const double w0 = 2.0 * kPi * f / sr;
    const double cw = std::cos(w0), sw = std::sin(w0);
    const double alpha = sw / (2.0 * clampd(q, 0.25, 12.0));
    const double inv = 1.0 / (1.0 + alpha);
    b0 = ((1.0 - cw) * 0.5) * inv;
    b1 = (1.0 - cw) * inv;
    b2 = b0;
    a1 = (-2.0 * cw) * inv;
    a2 = (1.0 - alpha) * inv;
}
void ExtBiquad::setHighPass(double fc, double sr, double q) noexcept {
    const double f = clampd(fc, 16.0, sr * 0.45);
    const double w0 = 2.0 * kPi * f / sr;
    const double cw = std::cos(w0), sw = std::sin(w0);
    const double alpha = sw / (2.0 * clampd(q, 0.25, 12.0));
    const double inv = 1.0 / (1.0 + alpha);
    b0 = ((1.0 + cw) * 0.5) * inv;
    b1 = (-(1.0 + cw)) * inv;
    b2 = b0;
    a1 = (-2.0 * cw) * inv;
    a2 = (1.0 - alpha) * inv;
}
void ExtBiquad::setBandPass(double fc, double sr, double q) noexcept {
    const double f = clampd(fc, 25.0, sr * 0.45);
    const double w0 = 2.0 * kPi * f / sr;
    const double cw = std::cos(w0), sw = std::sin(w0);
    const double alpha = sw / (2.0 * clampd(q, 0.25, 14.0));
    const double inv = 1.0 / (1.0 + alpha);
    b0 = alpha * inv; b1 = 0.0; b2 = -alpha * inv;
    a1 = (-2.0 * cw) * inv; a2 = (1.0 - alpha) * inv;
}
void ExtBiquad::setPeaking(double fc, double gainDb, double q, double sr) noexcept {
    const double f = clampd(fc, 20.0, sr * 0.45);
    const double A = std::exp(clampd(gainDb, -24.0, 24.0) * 0.057564627324851145);
    const double w0 = 2.0 * kPi * f / sr;
    const double cw = std::cos(w0), sw = std::sin(w0);
    const double alpha = sw / (2.0 * clampd(q, 0.25, 12.0));
    const double inv = 1.0 / (1.0 + alpha / A);
    b0 = (1.0 + alpha * A) * inv;
    b1 = (-2.0 * cw) * inv;
    b2 = (1.0 - alpha * A) * inv;
    a1 = b1;
    a2 = (1.0 - alpha / A) * inv;
}
void ExtBiquad::setLowShelf(double fc, double gainDb, double sr, double slope) noexcept {
    const double f = clampd(fc, 20.0, sr * 0.45);
    const double A = std::exp(clampd(gainDb, -24.0, 24.0) * 0.057564627324851145);
    const double w0 = 2.0 * kPi * f / sr;
    const double cw = std::cos(w0), sw = std::sin(w0);
    const double alpha = sw * 0.5 * std::sqrt(std::max(0.01, (A + 1.0 / A) * (1.0 / clampd(slope, 0.3, 1.5) - 1.0) + 2.0));
    const double sqA = 2.0 * std::sqrt(A) * alpha;
    const double inv = 1.0 / ((A + 1.0) + (A - 1.0) * cw + sqA);
    b0 = (A * ((A + 1.0) - (A - 1.0) * cw + sqA)) * inv;
    b1 = (2.0 * A * ((A - 1.0) - (A + 1.0) * cw)) * inv;
    b2 = (A * ((A + 1.0) - (A - 1.0) * cw - sqA)) * inv;
    a1 = (-2.0 * ((A - 1.0) + (A + 1.0) * cw)) * inv;
    a2 = ((A + 1.0) + (A - 1.0) * cw - sqA) * inv;
}
void ExtBiquad::setHighShelf(double fc, double gainDb, double sr, double slope) noexcept {
    const double f = clampd(fc, 100.0, sr * 0.45);
    const double A = std::exp(clampd(gainDb, -24.0, 24.0) * 0.057564627324851145);
    const double w0 = 2.0 * kPi * f / sr;
    const double cw = std::cos(w0), sw = std::sin(w0);
    const double alpha = sw * 0.5 * std::sqrt(std::max(0.01, (A + 1.0 / A) * (1.0 / clampd(slope, 0.3, 1.5) - 1.0) + 2.0));
    const double sqA = 2.0 * std::sqrt(A) * alpha;
    const double inv = 1.0 / ((A + 1.0) - (A - 1.0) * cw + sqA);
    b0 = (A * ((A + 1.0) + (A - 1.0) * cw + sqA)) * inv;
    b1 = (-2.0 * A * ((A - 1.0) + (A + 1.0) * cw)) * inv;
    b2 = (A * ((A + 1.0) + (A - 1.0) * cw - sqA)) * inv;
    a1 = (2.0 * ((A - 1.0) - (A + 1.0) * cw)) * inv;
    a2 = ((A + 1.0) - (A - 1.0) * cw - sqA) * inv;
}
void ExtBiquad::setAllPass(double fc, double sr, double q) noexcept {
    const double f = clampd(fc, 40.0, sr * 0.42);
    const double w0 = 2.0 * kPi * f / sr;
    const double cw = std::cos(w0), sw = std::sin(w0);
    const double alpha = sw / (2.0 * clampd(q, 0.3, 8.0));
    const double inv = 1.0 / (1.0 + alpha);
    b0 = (1.0 - alpha) * inv;
    b1 = (-2.0 * cw) * inv;
    b2 = (1.0 + alpha) * inv;
    a1 = b1;
    a2 = b0;
}

// ============================================================
// ProRackDsp Lifecycle
// ============================================================
ProRackDsp::ProRackDsp(int kind, double sr) : kind_(kind) {
    setSampleRate(sr);
    reset();
}

void ProRackDsp::setSampleRate(double sr) {
    sr_ = clampd(sr, 22050.0, 192000.0);
    allocDelayBuffers();
    for (int i = 0; i < 8; ++i) lastP_[i] = -9999.0f;
    lastMode_ = -1;
    paramsSettled_ = false;
}

void ProRackDsp::allocDelayBuffers() {
    int needed = 0;
    switch (static_cast<RackKind>(kind_)) {
        case RackKind::DOUBLER: needed = static_cast<int>(sr_ * 0.085) + 32; break;
        case RackKind::CHORUS_X: needed = static_cast<int>(sr_ * 0.065) + 32; break;
        case RackKind::FLANGER: needed = static_cast<int>(sr_ * 0.030) + 32; break;
        case RackKind::TAPE_J37: needed = static_cast<int>(sr_ * 0.025) + 32; break;
        default: needed = 0; break;
    }
    if (needed > 0 && static_cast<int>(dBufL_.size()) != needed) {
        dBufL_.assign(needed, 0.0f);
        dBufR_.assign(needed, 0.0f);
        dWrite_ = 0;
    }
}

void ProRackDsp::reset() noexcept {
    envL_ = envR_ = envFast_ = envSlow_ = 0.0;
    grL_ = grR_ = 1.0;
    holdCounter_ = 0.0;
    gateOpen_ = false;
    riderGain_ = 1.0;
    for (int b = 0; b < 4; ++b) { mbEnv_[b] = 0.0; mbGr_[b] = 1.0; }
    lfoPhase_ = 0.0; lfoPhase2_ = 0.0;
    apLastL_ = apLastR_ = 0.0;
    satPrevL_ = satPrevR_ = 0.0;
    f0L_.reset(); f0R_.reset(); f1L_.reset(); f1R_.reset();
    f2L_.reset(); f2R_.reset(); f3L_.reset(); f3R_.reset();
    f4L_.reset(); f4R_.reset(); f5L_.reset(); f5R_.reset();
    scL_.reset(); scR_.reset();
    for (int i = 0; i < 6; ++i) { apL_[i].reset(); apR_[i].reset(); }
    std::fill(dBufL_.begin(), dBufL_.end(), 0.0f);
    std::fill(dBufR_.begin(), dBufR_.end(), 0.0f);
    dWrite_ = 0;
    vuInDb_ = vuOutDb_ = -60.0f;
    vuGrDb_ = 0.0f;
    init_ = false;
    paramsSettled_ = false;
}

void ProRackDsp::updateCachedFilters(const float p[8], int mode, bool f0, bool f1) {
    bool changed = (mode != lastMode_ || f0 != lastF0_ || f1 != lastF1_);
    for (int i = 0; i < 8 && !changed; ++i) {
        if (std::fabs(p[i] - lastP_[i]) > 0.05f) changed = true;
    }
    if (!changed) return;
    for (int i = 0; i < 8; ++i) lastP_[i] = p[i];
    lastMode_ = mode; lastF0_ = f0; lastF1_ = f1;

    switch (static_cast<RackKind>(kind_)) {
        case RackKind::FET_76:
            scL_.setHighPass(110.0, sr_, 0.7071); scR_.copyFrom(scL_);
            break;
        case RackKind::OPTO_2A: {
            const double emphHz = 1200.0 + (p[2] * 0.01) * 5200.0;
            scL_.setHighShelf(emphHz, (p[2] * 0.01) * 8.0, sr_, 0.75); scR_.copyFrom(scL_);
            break;
        }
        case RackKind::PUNCH_2500:
            scL_.setHighPass(140.0, sr_, 0.7071); scR_.copyFrom(scL_);
            break;
        case RackKind::CONSOLE_BUS:
            scL_.setHighPass(clampd(p[5], 20.0, 250.0), sr_, 0.7071); scR_.copyFrom(scL_);
            break;
        case RackKind::PRO_MB:
            // True Linkwitz-Riley 2nd-order (Q=0.5) complementary pairs (|LP - HP| == 1.0 all-pass flat!)
            f0L_.setLowPass(180.0, sr_, 0.5); f0R_.copyFrom(f0L_);
            f3L_.setHighPass(180.0, sr_, 0.5); f3R_.copyFrom(f3L_);
            f1L_.setLowPass(1200.0, sr_, 0.5); f1R_.copyFrom(f1L_);
            f4L_.setHighPass(1200.0, sr_, 0.5); f4R_.copyFrom(f4L_);
            f2L_.setLowPass(4800.0, sr_, 0.5); f2R_.copyFrom(f2L_);
            f5L_.setHighPass(4800.0, sr_, 0.5); f5R_.copyFrom(f5L_);
            break;
        case RackKind::TRANSIENT:
            scL_.setHighPass(clampd(p[5], 20.0, 300.0), sr_, 0.7071); scR_.copyFrom(scL_);
            break;
        case RackKind::GATE_X:
            scL_.setHighPass(clampd(p[5], 20.0, 600.0), sr_, 0.7071); scR_.copyFrom(scL_);
            // Auto De-Breath filters: tonal vocal body (130-750Hz) vs broadband breath noise (2.2-7.5kHz)
            f0L_.setBandPass(360.0, sr_, 0.75); f0R_.copyFrom(f0L_);
            f1L_.setBandPass(4200.0, sr_, 0.65); f1R_.copyFrom(f1L_);
            break;
        case RackKind::RESO_CLEAN: {
            const double c = clampd(p[2], 1200.0, 9000.0);
            const double sharp = clampd(p[3], 1.0, 10.0);
            const double sel = clampd(p[6] * 0.01, 0.0, 1.0);
            const double q = clampd(1.1 + sharp * 0.45 + sel * 2.2, 1.2, 8.5);
            f0L_.setBandPass(c * 0.42, sr_, q); f0R_.copyFrom(f0L_);
            f1L_.setBandPass(c * 0.72, sr_, q); f1R_.copyFrom(f1L_);
            f2L_.setBandPass(c * 1.10, sr_, q); f2R_.copyFrom(f2L_);
            f3L_.setBandPass(std::min(c * 1.62, sr_ * 0.42), sr_, q); f3R_.copyFrom(f3L_);
            break;
        }
        case RackKind::TUBE_EQP1: {
            const double lowHz = (mode == 0) ? 30.0 : (mode == 2 ? 100.0 : 60.0);
            const double hiHz = f1 ? 12000.0 : 8000.0;
            f0L_.setLowShelf(lowHz, clampd(p[0], 0.0, 12.0), sr_, 0.85); f0R_.copyFrom(f0L_);
            f1L_.setPeaking(lowHz * 2.2, -clampd(p[1], 0.0, 12.0) * 0.85, 0.9, sr_); f1R_.copyFrom(f1L_);
            f2L_.setPeaking(hiHz, clampd(p[2], 0.0, 14.0), clampd(p[3], 0.5, 3.0), sr_); f2R_.copyFrom(f2L_);
            f3L_.setHighShelf(std::min(hiHz * 1.35, sr_ * 0.42), -clampd(p[4], 0.0, 12.0), sr_, 0.85); f3R_.copyFrom(f3L_);
            break;
        }
        case RackKind::BRIT_73:
            f0L_.setHighPass(clampd(p[1], 20.0, 300.0), sr_, 0.7071); f0R_.copyFrom(f0L_);
            f1L_.setLowShelf(110.0, clampd(p[2], -12.0, 12.0), sr_, 0.8); f1R_.copyFrom(f1L_);
            f2L_.setPeaking(clampd(p[4], 360.0, 7200.0), clampd(p[3], -12.0, 12.0), 1.15, sr_); f2R_.copyFrom(f2L_);
            f3L_.setHighShelf(11500.0, clampd(p[5], -12.0, 12.0), sr_, 0.8); f3R_.copyFrom(f3L_);
            break;
        case RackKind::Q_550: {
            const double qScale = (mode == 1) ? 0.65 : 1.0;
            const double lq = (0.55 + std::fabs(p[0]) * 0.09) * qScale;
            const double mq = (0.65 + std::fabs(p[2]) * 0.14) * qScale;
            const double hq = (0.55 + std::fabs(p[4]) * 0.09) * qScale;
            if (mode == 2) {
                f0L_.setLowShelf(clampd(p[1], 50.0, 400.0), clampd(p[0], -12.0, 12.0), sr_, 0.85);
                f2L_.setHighShelf(clampd(p[5], 2500.0, 15000.0), clampd(p[4], -12.0, 12.0), sr_, 0.85);
            } else {
                f0L_.setPeaking(clampd(p[1], 50.0, 400.0), clampd(p[0], -12.0, 12.0), lq, sr_);
                f2L_.setPeaking(clampd(p[5], 2500.0, 15000.0), clampd(p[4], -12.0, 12.0), hq, sr_);
            }
            f1L_.setPeaking(clampd(p[3], 300.0, 5000.0), clampd(p[2], -12.0, 12.0), mq, sr_);
            f0R_.copyFrom(f0L_); f1R_.copyFrom(f1L_); f2R_.copyFrom(f2L_);
            break;
        }
        case RackKind::TONE_TILT: {
            const double pv = clampd(p[1], 300.0, 3000.0);
            const double tilt = clampd(p[0], -6.0, 6.0);
            f0L_.setHighPass(clampd(p[2], 20.0, 250.0), sr_, 0.7071); f0R_.copyFrom(f0L_);
            f1L_.setLowShelf(pv, -tilt, sr_, (mode == 1) ? 0.9 : 0.65); f1R_.copyFrom(f1L_);
            f2L_.setHighShelf(pv, tilt, sr_, (mode == 1) ? 0.9 : 0.65); f2R_.copyFrom(f2L_);
            f3L_.setHighShelf(10500.0, clampd(p[3], 0.0, 8.0), sr_, 0.85); f3R_.copyFrom(f3L_);
            break;
        }
        case RackKind::DOUBLER:
            f0L_.setLowPass(clampd(p[3], 1000.0, 14000.0), sr_, 0.7071); f0R_.copyFrom(f0L_);
            f1L_.setHighPass(120.0, sr_, 0.7071); f1R_.copyFrom(f1L_);
            break;
        case RackKind::CHORUS_X:
            f0L_.setLowPass(clampd(p[3], 1500.0, 14000.0), sr_, 0.7071); f0R_.copyFrom(f0L_);
            break;
        case RackKind::FLANGER:
            f0L_.setLowPass(f1 ? 6500.0 : 14000.0, sr_, 0.7071); f0R_.copyFrom(f0L_);
            break;
        case RackKind::TAPE_J37: {
            const double fc = (mode == 0) ? 9500.0 : (mode == 1 ? 14500.0 : 18500.0);
            f0L_.setLowPass(fc, sr_, 0.7071); f0R_.copyFrom(f0L_);
            f1L_.setPeaking(90.0, f1 ? (2.2 + p[1] * 0.025) : 0.0, 0.9, sr_); f1R_.copyFrom(f1L_);
            break;
        }
        case RackKind::EXCITER:
            f0L_.setHighPass(clampd(p[1], 1500.0, 10000.0), sr_, 0.8); f0R_.copyFrom(f0L_);
            break;
        case RackKind::IMAGER_MS:
            f0L_.setLowPass(clampd(p[1], 40.0, 300.0), sr_, 0.7071); f0R_.copyFrom(f0L_);
            break;
        default:
            break;
    }
}

float ProRackDsp::processBlock(float* l, float* r, int count,
                               const float p[8], int mode, bool flag0, bool flag1,
                               bool bypass, float* outTel) {
    const double targetBypass = bypass ? 0.0 : 1.0;
    if (!init_) {
        smoothBypass_ = targetBypass;
        for (int i = 0; i < 8; ++i) sp_[i] = p[i];
        init_ = true;
        paramsSettled_ = true;
    }
    if (targetBypass == 0.0 && smoothBypass_ < 0.001) {
        smoothBypass_ = 0.0;
        vuGrDb_ *= 0.85f;
        if (outTel) { outTel[0] = vuInDb_; outTel[1] = vuOutDb_; outTel[2] = vuGrDb_; outTel[3] = 0.0f; }
        return 0.0f;
    }

    updateCachedFilters(p, mode, flag0, flag1);

    // Check if any knob or bypass is moving; skip per-sample smoothing when completely settled
    bool moving = (std::fabs(targetBypass - smoothBypass_) > 1e-4);
    for (int q = 0; q < 8 && !moving; ++q) {
        if (std::fabs(static_cast<double>(p[q]) - sp_[q]) > 1e-3) moving = true;
    }
    paramsSettled_ = !moving;

    float inPk = 0.0f, outPk = 0.0f;
    double minGr = 1.0;
    const RackKind k = static_cast<RackKind>(kind_);
    const double invSr = 1.0 / sr_;

    // Precompute block-level coefficients once (updated every 16 samples only while knobs move!)
    double cInG = 1.0, cOutG = 1.0, cAtt = 0.99, cRel = 0.999;
    double cAtt2 = 0.99, cRel2 = 0.999, cMix = 1.0, cAux = 0.0, cAux2 = 0.0, cAux3 = 0.0, cAux4 = 0.0;
    double cThr = 0.25, cThrDb = -12.0, cRatio = 4.0, cSlope = 0.75, cDrive = 1.0;

    auto refreshCoeffs = [&]() noexcept {
        switch (k) {
            case RackKind::FET_76:
                cInG = dbToLin(clampd(sp_[0], 0.0, 48.0) * 0.65);
                cOutG = dbToLin(clampd(sp_[1], -24.0, 12.0));
                cAtt = std::exp(-invSr / (clampd(sp_[2], 20.0, 800.0) * 1e-6));
                cRel = std::exp(-invSr / (clampd(sp_[3], 50.0, 1100.0) * 1e-3));
                cMix = clampd(sp_[4] * 0.01, 0.0, 1.0);
                cAux = clampd(sp_[5] * 0.01, 0.0, 1.0);
                cRatio = (mode == 0) ? 4.0 : (mode == 1 ? 8.0 : (mode == 2 ? 12.0 : (mode == 3 ? 20.0 : 28.0)));
                cSlope = 1.0 - 1.0 / cRatio;
                cThr = (mode == 4) ? 0.14 : 0.22;
                cDrive = 1.0 + cAux * 1.6 + (mode == 4 ? 0.85 : 0.0) + (flag1 ? 0.25 : 0.0);
                break;
            case RackKind::OPTO_2A:
                cAux = clampd(sp_[0] * 0.01, 0.0, 1.0);
                cOutG = dbToLin(clampd(sp_[1], 0.0, 40.0) * 0.55 + clampd(sp_[5], -12.0, 12.0));
                cMix = clampd(sp_[3] * 0.01, 0.0, 1.0);
                cAux2 = clampd(sp_[4] * 0.01, 0.0, 1.0);
                cRatio = (mode == 1) ? 10.0 : 3.2;
                cSlope = 1.0 - 1.0 / cRatio;
                cThrDb = -4.0 - cAux * 30.0;
                cAtt = std::exp(-invSr / 0.010);
                cRel = std::exp(-invSr / 0.075);
                cRel2 = std::exp(-invSr / 0.650);
                cDrive = 1.0 + cAux2 * 0.95 + (flag1 ? 0.35 : 0.0);
                break;
            case RackKind::PUNCH_2500:
            case RackKind::CONSOLE_BUS: {
                const bool isBus = (k == RackKind::CONSOLE_BUS);
                cThrDb = clampd(sp_[0], -30.0, 12.0);
                cAtt = std::exp(-invSr / (clampd(sp_[1], 0.1, 30.0) * 0.001));
                cRel = std::exp(-invSr / (clampd(sp_[2], 50.0, 1500.0) * 0.001));
                cOutG = dbToLin(clampd(sp_[3], 0.0, 18.0));
                cMix = clampd(sp_[4] * 0.01, 0.0, 1.0);
                cAux = isBus ? 1.0 : clampd(sp_[5] * 0.01, 0.0, 1.0);
                cRatio = isBus
                    ? ((mode == 0) ? 2.0 : (mode == 1 ? 4.0 : 10.0))
                    : ((mode == 0) ? 2.0 : (mode == 1 ? 4.0 : (mode == 2 ? 6.0 : 10.0)));
                cSlope = 1.0 - 1.0 / cRatio;
                break;
            }
            case RackKind::PRO_MB:
                cRatio = clampd(sp_[4], 1.5, 8.0);
                cSlope = 1.0 - 1.0 / cRatio;
                cMix = clampd(sp_[5] * 0.01, 0.0, 1.0);
                cAtt = std::exp(-invSr / (mode == 1 ? 0.004 : 0.014));
                cRel = std::exp(-invSr / (mode == 2 ? 0.090 : 0.190));
                cAux = dbToLin(std::min(4.0, -clampd(sp_[0], -40.0, 0.0) * 0.12));
                cAux2 = dbToLin(std::min(4.0, -clampd(sp_[1], -40.0, 0.0) * 0.12));
                cAux3 = dbToLin(std::min(4.0, -clampd(sp_[2], -40.0, 0.0) * 0.12));
                cAux4 = dbToLin(std::min(4.0, -clampd(sp_[3], -40.0, 0.0) * 0.12));
                break;
            case RackKind::TRANSIENT:
                cAux = clampd(sp_[0] * 0.01, -1.0, 1.0);
                cAux2 = clampd(sp_[1] * 0.01, -1.0, 1.0);
                cAux3 = clampd(sp_[2] * 0.01, 0.0, 1.0);
                cOutG = dbToLin(clampd(sp_[3], -12.0, 12.0));
                cMix = clampd(sp_[4] * 0.01, 0.0, 1.0);
                cAtt = std::exp(-invSr / 0.002);
                cRel = std::exp(-invSr / 0.025);
                cAtt2 = std::exp(-invSr / 0.025);
                cRel2 = std::exp(-invSr / 0.180);
                cDrive = 1.0 + cAux3 * 1.2 + (flag1 ? 0.3 : 0.0);
                break;
            case RackKind::GATE_X:
                cThr = dbToLin(clampd(sp_[0], -70.0, 0.0));
                cAux = dbToLin(-clampd(sp_[1], 0.0, 60.0));
                cAtt = std::exp(-invSr / (clampd(sp_[2], 0.2, 20.0) * 0.001));
                cAux2 = clampd(sp_[3], 10.0, 300.0) * 0.001 * sr_;
                cRel = std::exp(-invSr / (clampd(sp_[4], 20.0, 800.0) * 0.001));
                break;
            case RackKind::RESO_CLEAN: {
                cAux = clampd(sp_[0] * 0.01, 0.0, 1.0);   // Depth
                cAux2 = clampd(sp_[1] * 0.01, 0.0, 1.0);  // Sensitivity
                cMix = clampd(sp_[4] * 0.01, 0.0, 1.0);   // Mix
                cOutG = dbToLin(clampd(sp_[5], -12.0, 12.0)); // Trim
                const double sel = clampd(sp_[6] * 0.01, 0.0, 1.0);
                const double spd = clampd(sp_[7] * 0.01, 0.0, 1.0);
                cThr = 0.025 + (1.0 - cAux2) * 0.24;
                // Sample-rate-invariant attack/release speed scaled by Speed knob (p7)
                const double tauMs = 0.006 + (1.0 - spd) * 0.036;
                cAtt = std::exp(-invSr / tauMs);
                cRel = std::exp(-invSr / (tauMs * 2.4));
                cAux3 = ((mode >= 1) ? 1.48 : 0.78) * (0.8 + sel * 0.65);
                break;
            }
            case RackKind::TUBE_EQP1:
            case RackKind::TONE_TILT:
                cAux = clampd(sp_[4] * 0.01, 0.0, 1.0);
                cOutG = dbToLin(clampd(sp_[5], -12.0, 12.0));
                cDrive = 1.0 + cAux * 0.9;
                break;
            case RackKind::BRIT_73:
                cAux = clampd(sp_[0] * 0.01, 0.0, 1.0);
                cDrive = 1.0 + cAux * 2.4 + (mode == 1 ? 0.5 : (mode == 2 ? 1.4 : 0.0));
                break;
            case RackKind::DOUBLER:
                cAux = clampd(sp_[0] * 0.01, 0.0, 1.0);
                cAux2 = clampd(sp_[1], 8.0, 45.0);
                cAux3 = clampd(sp_[2], 0.0, 25.0) * 0.14;
                cMix = clampd(sp_[4] * 0.01, 0.0, 1.0);
                cOutG = dbToLin(clampd(sp_[5], -12.0, 12.0));
                break;
            case RackKind::CHORUS_X:
                cAux = clampd(sp_[0], 0.1, 5.0);
                cAux2 = clampd(sp_[1] * 0.01, 0.0, 1.0);
                cAux3 = clampd(sp_[2] * 0.01, 0.0, 1.0);
                cMix = clampd(sp_[4] * 0.01, 0.0, 1.0);
                cAux4 = clampd(sp_[5] * 0.01, 0.0, 0.6);
                break;
            case RackKind::FLANGER:
                cAux = clampd(sp_[0], 0.05, 4.0);
                cAux2 = clampd(sp_[1] * 0.01, 0.0, 1.0);
                cAux3 = clampd(sp_[2], 0.5, 8.0);
                cAux4 = clampd(sp_[3] * 0.01, -0.85, 0.85);
                cMix = clampd(sp_[4] * 0.01, 0.0, 1.0);
                break;
            case RackKind::PHASER_74:
                cAux = clampd(sp_[0], 0.05, 5.0);
                cAux2 = clampd(sp_[1] * 0.01, 0.0, 1.0);
                cAux3 = clampd(sp_[2], 250.0, 4000.0);
                cAux4 = clampd(sp_[3] * 0.01, 0.0, 0.85);
                cMix = clampd(sp_[4] * 0.01, 0.0, 1.0);
                break;
            case RackKind::TAPE_J37:
                cDrive = 1.0 + clampd(sp_[0] * 0.01, 0.0, 1.0) * 3.0;
                cAux = clampd(sp_[3] * 0.01, 0.0, 1.0) * 0.18;
                cAux2 = clampd(sp_[2] * 0.01, 0.0, 1.0);
                cMix = clampd(sp_[4] * 0.01, 0.0, 1.0);
                cOutG = dbToLin(clampd(sp_[5], -12.0, 12.0));
                cAux3 = fastTanh(cAux);
                break;
            case RackKind::EXCITER:
                cDrive = 1.0 + clampd(sp_[0] * 0.01, 0.0, 1.0) * 4.0;
                cAux = clampd(sp_[2] * 0.01, 0.0, 1.0);
                cAux2 = clampd(sp_[3] * 0.01, 0.0, 1.0);
                cMix = clampd(sp_[4] * 0.01, 0.0, 1.0);
                cOutG = dbToLin(clampd(sp_[5], -12.0, 12.0));
                break;
            case RackKind::IMAGER_MS:
                cAux = clampd(sp_[0] * 0.01, 0.0, 2.0);
                cInG = dbToLin(clampd(sp_[2], -6.0, 6.0));
                cAux2 = dbToLin(clampd(sp_[3], -6.0, 6.0));
                cAux3 = clampd(sp_[4] / 50.0, -1.0, 1.0);
                cOutG = dbToLin(clampd(sp_[5], -6.0, 6.0));
                break;
            case RackKind::VOCAL_RIDER:
                cThr = dbToLin(clampd(sp_[0], -30.0, -6.0));
                cAux = dbToLin(clampd(sp_[1], 3.0, 18.0));
                cOutG = dbToLin(clampd(sp_[2], -12.0, 12.0));
                cAux2 = clampd(sp_[3] * 0.01, 0.0, 1.0);
                cMix = clampd(sp_[4] * 0.01, 0.0, 1.0);
                cAux3 = dbToLin(clampd(sp_[5], -60.0, -24.0));
                // Sample-rate-invariant rider speed (8ms / 18ms / 50ms)
                cAtt = 1.0 - std::exp(-invSr / (mode == 0 ? 0.008 : (mode == 2 ? 0.050 : 0.018)));
                break;
            default:
                break;
        }
    };

    refreshCoeffs();

    const int bufSz = static_cast<int>(dBufL_.size());
    for (int i = 0; i < count; ++i) {
        if (!paramsSettled_) {
            smoothBypass_ += (targetBypass - smoothBypass_) * 0.005;
            for (int q = 0; q < 8; ++q) sp_[q] += (static_cast<double>(p[q]) - sp_[q]) * 0.003;
            if ((i & 15) == 0 && i > 0) refreshCoeffs();
        }

        const double dryL = std::isfinite(l[i]) ? static_cast<double>(l[i]) : 0.0;
        const double dryR = std::isfinite(r[i]) ? static_cast<double>(r[i]) : 0.0;
        const float ip = static_cast<float>(std::max(std::fabs(dryL), std::fabs(dryR)));
        if (ip > inPk) inPk = ip;

        double wL = dryL, wR = dryR;

        switch (k) {
            case RackKind::FET_76: {
                double xL = dryL * cInG, xR = dryR * cInG;
                double dL = flag0 ? scL_.process(xL) : xL;
                double dR = flag0 ? scR_.process(xR) : xR;
                const double pk = std::max(std::fabs(dL), std::fabs(dR));
                envL_ = flushDenorm((pk > envL_) ? cAtt * envL_ + (1.0 - cAtt) * pk : cRel * envL_ + (1.0 - cRel) * pk);
                double tg = 1.0;
                if (envL_ > cThr) {
                    const double overDb = linToDbD(envL_ / cThr);
                    tg = dbToLin(-overDb * cSlope);
                }
                grL_ += (tg - grL_) * 0.22;
                if (grL_ < minGr) minGr = grL_;
                xL *= grL_; xR *= grL_;
                if (cAux > 0.01 || flag1 || mode == 4) {
                    xL = sat2x(xL, satPrevL_, cDrive) / cDrive;
                    xR = sat2x(xR, satPrevR_, cDrive) / cDrive;
                }
                if (flag1) {
                    const double n = tinyNoise(rng_) * 0.000035;
                    xL += n; xR += n;
                }
                xL *= cOutG; xR *= cOutG;
                wL = dryL * (1.0 - cMix) + xL * cMix;
                wR = dryR * (1.0 - cMix) + xR * cMix;
                break;
            }
            case RackKind::OPTO_2A: {
                double scValL = flag0 ? scL_.process(dryL) : dryL;
                double scValR = flag0 ? scR_.process(dryR) : dryR;
                const double pk = std::max(std::fabs(scValL), std::fabs(scValR));
                envFast_ = flushDenorm((pk > envFast_) ? cAtt * envFast_ + (1.0 - cAtt) * pk : cRel * envFast_ + (1.0 - cRel) * pk);
                envSlow_ = flushDenorm((pk > envSlow_) ? cAtt * envSlow_ + (1.0 - cAtt) * pk : cRel2 * envSlow_ + (1.0 - cRel2) * pk);
                const double optoEnv = envFast_ * 0.55 + envSlow_ * 0.45;
                double tg = 1.0;
                if (optoEnv > 1e-4) {
                    const double over = linToDbD(optoEnv) - cThrDb;
                    if (over > 0.0) tg = dbToLin(-over * cSlope);
                }
                grL_ += (tg - grL_) * 0.08;
                if (grL_ < minGr) minGr = grL_;
                double cL = dryL * grL_, cR = dryR * grL_;
                if (flag1 || cAux2 > 0.01) {
                    cL = sat2x(cL + 0.04 * cL * cL, satPrevL_, cDrive) / cDrive;
                    cR = sat2x(cR + 0.04 * cR * cR, satPrevR_, cDrive) / cDrive;
                }
                cL *= cOutG; cR *= cOutG;
                wL = dryL * (1.0 - cMix) + cL * cMix;
                wR = dryR * (1.0 - cMix) + cR * cMix;
                break;
            }
            case RackKind::PUNCH_2500:
            case RackKind::CONSOLE_BUS: {
                const bool isBus = (k == RackKind::CONSOLE_BUS);
                const double scValL = (flag0 || isBus) ? scL_.process(dryL) : dryL;
                const double scValR = (flag0 || isBus) ? scR_.process(dryR) : dryR;
                const double pkL = std::fabs(scValL), pkR = std::fabs(scValR);
                const double mx = std::max(pkL, pkR);
                const double detL = pkL * (1.0 - cAux) + mx * cAux;
                const double detR = pkR * (1.0 - cAux) + mx * cAux;
                envL_ = flushDenorm((detL > envL_) ? cAtt * envL_ + (1.0 - cAtt) * detL : cRel * envL_ + (1.0 - cRel) * detL);
                envR_ = flushDenorm((detR > envR_) ? cAtt * envR_ + (1.0 - cAtt) * detR : cRel * envR_ + (1.0 - cRel) * detR);
                const double knee = flag1 ? 6.0 : 1.5;
                const double halfK = knee * 0.5;
                auto calcG = [&](double e) noexcept -> double {
                    if (e < 1e-4) return 1.0;
                    const double over = linToDbD(e) - cThrDb;
                    if (over <= -halfK) return 1.0;
                    if (over >= halfK) return dbToLin(-over * cSlope);
                    const double t = (over + halfK) / knee;
                    return dbToLin(-(t * t * halfK) * cSlope);
                };
                grL_ += (calcG(envL_) - grL_) * 0.18;
                grR_ += (calcG(envR_) - grR_) * 0.18;
                minGr = std::min(minGr, std::min(grL_, grR_));
                double cL = dryL * grL_ * cOutG;
                double cR = dryR * grR_ * cOutG;
                if (isBus && flag1) {
                    cL = sat2x(cL, satPrevL_, 1.15) / 1.12;
                    cR = sat2x(cR, satPrevR_, 1.15) / 1.12;
                }
                wL = dryL * (1.0 - cMix) + cL * cMix;
                wR = dryR * (1.0 - cMix) + cR * cMix;
                break;
            }
            case RackKind::PRO_MB: {
                // Polarity-aligned Linkwitz-Riley 2nd-order 4-band split (zero crossover null)
                const double b0L = f0L_.process(dryL), b0R = f0R_.process(dryR);
                const double hi0L = -f3L_.process(dryL), hi0R = -f3R_.process(dryR);
                const double b1L = f1L_.process(hi0L), b1R = f1R_.process(hi0R);
                const double hi1L = -f4L_.process(hi0L), hi1R = -f4R_.process(hi0R);
                const double b2L = f2L_.process(hi1L), b2R = f2R_.process(hi1R);
                const double b3L = -f5L_.process(hi1L), b3R = -f5R_.process(hi1R);

                const double bL[4]{b0L, b1L, b2L, b3L};
                const double bR[4]{b0R, b1R, b2R, b3R};
                const double mkArr[4]{cAux, cAux2, cAux3, cAux4};

                double sumL = 0.0, sumR = 0.0;
                for (int b = 0; b < 4; ++b) {
                    const double pk = std::max(std::fabs(bL[b]), std::fabs(bR[b]));
                    mbEnv_[b] = flushDenorm((pk > mbEnv_[b]) ? cAtt * mbEnv_[b] + (1.0 - cAtt) * pk : cRel * mbEnv_[b] + (1.0 - cRel) * pk);
                    const double thrDb = clampd(sp_[b], -40.0, 0.0);
                    double tg = 1.0;
                    if (mbEnv_[b] > 1e-4) {
                        const double over = linToDbD(mbEnv_[b]) - thrDb;
                        if (over > 0.0) tg = dbToLin(-over * cSlope);
                    }
                    mbGr_[b] += (tg - mbGr_[b]) * 0.16;
                    if (mbGr_[b] < minGr) minGr = mbGr_[b];
                    const double mk = flag0 ? mkArr[b] : 1.0;
                    sumL += bL[b] * mbGr_[b] * mk;
                    sumR += bR[b] * mbGr_[b] * mk;
                }
                wL = dryL * (1.0 - cMix) + sumL * cMix;
                wR = dryR * (1.0 - cMix) + sumR * cMix;
                break;
            }
            case RackKind::TRANSIENT: {
                const double sc = std::max(std::fabs(scL_.process(dryL)), std::fabs(scR_.process(dryR)));
                envFast_ = flushDenorm((sc > envFast_) ? cAtt * envFast_ + (1.0 - cAtt) * sc : cRel * envFast_ + (1.0 - cRel) * sc);
                envSlow_ = flushDenorm((sc > envSlow_) ? cAtt2 * envSlow_ + (1.0 - cAtt2) * sc : cRel2 * envSlow_ + (1.0 - cRel2) * sc);
                const double diff = clampd((envFast_ - envSlow_) * 6.0, -1.0, 1.0);
                const double g = clampd(1.0 + (diff > 0.0 ? diff * cAux * 1.4 : -diff * cAux2 * 0.9), 0.2, 3.2);
                grL_ = std::min(1.0, g);
                if (grL_ < minGr) minGr = grL_;
                double cL = dryL * g * cOutG, cR = dryR * g * cOutG;
                if (cAux3 > 0.01 || flag1) {
                    cL = sat2x(cL, satPrevL_, cDrive) / cDrive;
                    cR = sat2x(cR, satPrevR_, cDrive) / cDrive;
                }
                wL = dryL * (1.0 - cMix) + cL * cMix;
                wR = dryR * (1.0 - cMix) + cR * cMix;
                break;
            }
            case RackKind::GATE_X: {
                if (mode == 2) {
                    // Auto De-Breath: attenuate broadband HF breath bursts lacking low-mid harmonic body
                    const double body = std::max(std::fabs(f0L_.process(dryL)), std::fabs(f0R_.process(dryR)));
                    const double hf = std::max(std::fabs(f1L_.process(dryL)), std::fabs(f1R_.process(dryR)));
                    envFast_ = flushDenorm(envFast_ * 0.992 + hf * 0.008);
                    envSlow_ = flushDenorm(envSlow_ * 0.992 + body * 0.008);
                    const bool isBreath = (envFast_ > cThr * 0.35) && (envFast_ > envSlow_ * 1.15) && (envSlow_ < cThr * 2.2);
                    const double tg = isBreath ? std::max(cAux, 0.14) : 1.0;
                    grL_ = (tg > grL_) ? cAtt * grL_ + (1.0 - cAtt) * tg : cRel * grL_ + (1.0 - cRel) * tg;
                    if (grL_ < minGr) minGr = grL_;
                    wL = dryL * grL_;
                    wR = dryR * grL_;
                } else {
                    const double pk = std::max(std::fabs(scL_.process(dryL)), std::fabs(scR_.process(dryR)));
                    if (pk >= cThr) { gateOpen_ = true; holdCounter_ = cAux2; }
                    else if (pk < cThr * 0.72) {
                        if (holdCounter_ > 0.0) holdCounter_ -= 1.0;
                        else gateOpen_ = false;
                    }
                    double tg = gateOpen_ ? 1.0 : ((mode == 1) ? std::max(cAux, std::pow(std::max(pk / std::max(cThr, 1e-6), 1e-4), 1.8)) : cAux);
                    grL_ = (tg > grL_) ? cAtt * grL_ + (1.0 - cAtt) * tg : cRel * grL_ + (1.0 - cRel) * tg;
                    if (grL_ < minGr) minGr = grL_;
                    wL = dryL * grL_;
                    wR = dryR * grL_;
                }
                break;
            }
            case RackKind::RESO_CLEAN: {
                // In M/S mode (flag0), focus suppression selectively on the harsh Mid vocal band
                const double procInL = flag0 ? (dryL + dryR) * 0.5 : dryL;
                const double procInR = flag0 ? (dryL - dryR) * 0.5 : dryR;
                const double bL[4]{f0L_.process(procInL), f1L_.process(procInL), f2L_.process(procInL), f3L_.process(procInL)};
                const double bR[4]{f0R_.process(procInR), f1R_.process(procInR), f2R_.process(procInR), f3R_.process(procInR)};
                double subL = 0.0, subR = 0.0;
                const double oneMinusAtt = 1.0 - cAtt;
                const double oneMinusRel = 1.0 - cRel;
                for (int b = 0; b < 4; ++b) {
                    const double pk = flag0 ? std::fabs(bL[b]) : std::max(std::fabs(bL[b]), std::fabs(bR[b]));
                    mbEnv_[b] = flushDenorm(pk > mbEnv_[b]
                        ? mbEnv_[b] * cAtt + pk * oneMinusAtt
                        : mbEnv_[b] * cRel + pk * oneMinusRel);
                    const double excess = std::max(0.0, mbEnv_[b] - cThr);
                    const double softKnee = excess * excess / (excess + 0.06);
                    const double amt = clampd(softKnee * 5.8 * cAux * cAux3, 0.0, 0.88);
                    mbGr_[b] += ((1.0 - amt) - mbGr_[b]) * 0.14;
                    if (mbGr_[b] < minGr) minGr = mbGr_[b];
                    subL += bL[b] * amt;
                    subR += flag0 ? 0.0 : bR[b] * amt;
                }
                const double carvedL = flag0 ? ((procInL - subL) + procInR) : (dryL - subL);
                const double carvedR = flag0 ? ((procInL - subL) - procInR) : (dryR - subR);
                if (flag1) {
                    // DELTA audition: listen strictly to the harsh resonances being removed!
                    wL = (flag0 ? subL : subL) * cOutG * 1.4;
                    wR = (flag0 ? subL : subR) * cOutG * 1.4;
                } else {
                    wL = (dryL * (1.0 - cMix) + carvedL * cMix) * cOutG;
                    wR = (dryR * (1.0 - cMix) + carvedR * cMix) * cOutG;
                }
                break;
            }
            case RackKind::TUBE_EQP1: {
                wL = f3L_.process(f2L_.process(f1L_.process(f0L_.process(dryL))));
                wR = f3R_.process(f2R_.process(f1R_.process(f0R_.process(dryR))));
                if (flag0) {
                    wL = sat2x(wL + 0.025 * wL * wL, satPrevL_, 1.18) / 1.15;
                    wR = sat2x(wR + 0.025 * wR * wR, satPrevR_, 1.18) / 1.15;
                }
                wL *= cOutG; wR *= cOutG;
                break;
            }
            case RackKind::BRIT_73: {
                wL = f3L_.process(f2L_.process(f1L_.process(f0L_.process(dryL * cDrive))));
                wR = f3R_.process(f2R_.process(f1R_.process(f0R_.process(dryR * cDrive))));
                if (flag1 || cAux > 0.05) {
                    const double norm = 1.0 / std::max(1.0, cDrive * 0.72);
                    wL = sat2x(wL, satPrevL_, 1.0) * norm;
                    wR = sat2x(wR, satPrevR_, 1.0) * norm;
                } else {
                    const double invD = 1.0 / cDrive;
                    wL *= invD; wR *= invD;
                }
                if (flag0) { wL = -wL; wR = -wR; }
                break;
            }
            case RackKind::Q_550: {
                wL = f2L_.process(f1L_.process(f0L_.process(dryL)));
                wR = f2R_.process(f1R_.process(f0R_.process(dryR)));
                if (flag0) {
                    wL = sat2x(wL, satPrevL_, 1.1) / 1.08;
                    wR = sat2x(wR, satPrevR_, 1.1) / 1.08;
                }
                if (flag1) { wL *= 0.89; wR *= 0.89; }
                break;
            }
            case RackKind::TONE_TILT: {
                wL = f3L_.process(f2L_.process(f1L_.process(f0L_.process(dryL))));
                wR = f3R_.process(f2R_.process(f1R_.process(f0R_.process(dryR))));
                if (cAux > 0.01 || flag1) {
                    wL = sat2x(wL, satPrevL_, cDrive) / cDrive;
                    wR = sat2x(wR, satPrevR_, cDrive) / cDrive;
                }
                wL *= cOutG; wR *= cOutG;
                break;
            }
            case RackKind::DOUBLER: {
                lfoPhase_ += 2.0 * kPi * (0.45 + cAux3 * 0.15) * invSr;
                if (lfoPhase_ > 2.0 * kPi) lfoPhase_ -= 2.0 * kPi;
                const double mL = std::sin(lfoPhase_) * cAux3 * (sr_ * 0.00045);
                const double mR = std::cos(lfoPhase_) * cAux3 * (sr_ * 0.00045);
                dBufL_[dWrite_] = static_cast<float>(f1L_.process(dryL));
                dBufR_[dWrite_] = static_cast<float>(f1R_.process(dryR));
                const double delL = cAux2 * 0.001 * sr_ + mL;
                const double delR = (cAux2 * (mode == 2 ? 1.48 : 1.18)) * 0.001 * sr_ + mR;
                const double tapL = f0L_.process(readLin(dBufL_, dWrite_, delL));
                const double tapR = f0R_.process(readLin(dBufR_, dWrite_, delR));
                if (++dWrite_ >= bufSz) dWrite_ = 0;
                const double mid = (tapL + tapR) * 0.5;
                const double side = (tapL - tapR) * 0.5 * (0.5 + cAux);
                wL = (dryL * (1.0 - cMix * 0.25) + (mid + side) * cMix) * cOutG;
                wR = (dryR * (1.0 - cMix * 0.25) + (mid - side) * cMix) * cOutG;
                break;
            }
            case RackKind::CHORUS_X: {
                lfoPhase_ += 2.0 * kPi * cAux * invSr;
                if (lfoPhase_ > 2.0 * kPi) lfoPhase_ -= 2.0 * kPi;
                const double dSmp = (9.0 + cAux2 * 11.0) * 0.001 * sr_;
                const double s1 = std::sin(lfoPhase_) * cAux2 * 0.0045 * sr_;
                const double s2 = std::cos(lfoPhase_) * cAux2 * 0.0045 * sr_;
                double cL = readLin(dBufL_, dWrite_, dSmp + s1);
                double cR = readLin(dBufR_, dWrite_, dSmp + s2);
                if (mode >= 1) {
                    const double s3 = std::sin(lfoPhase_ + kPi) * cAux2 * 0.0038 * sr_;
                    cL = 0.5 * (cL + readLin(dBufL_, dWrite_, dSmp * 1.25 + s3));
                    cR = 0.5 * (cR + readLin(dBufR_, dWrite_, dSmp * 1.25 - s3));
                }
                cL = f0L_.process(cL); cR = f0R_.process(cR);
                if (flag0) { cL = sat2x(cL, satPrevL_, 1.2) / 1.15; cR = sat2x(cR, satPrevR_, 1.2) / 1.15; }
                dBufL_[dWrite_] = static_cast<float>(clampd(dryL + cL * cAux4, -2.5, 2.5));
                dBufR_[dWrite_] = static_cast<float>(clampd(dryR + cR * cAux4, -2.5, 2.5));
                if (++dWrite_ >= bufSz) dWrite_ = 0;
                const double mid = (cL + cR) * 0.5;
                const double side = (cL - cR) * 0.5 * cAux3 * (flag1 ? -1.0 : 1.0);
                wL = dryL * (1.0 - cMix * 0.35) + (mid + side) * cMix;
                wR = dryR * (1.0 - cMix * 0.35) + (mid - side) * cMix;
                break;
            }
            case RackKind::FLANGER: {
                lfoPhase_ += 2.0 * kPi * cAux * invSr;
                if (lfoPhase_ > 2.0 * kPi) lfoPhase_ -= 2.0 * kPi;
                const double modL = (cAux3 + std::sin(lfoPhase_) * cAux2 * cAux3 * 0.82) * 0.001 * sr_;
                const double modR = (cAux3 + std::cos(lfoPhase_) * cAux2 * cAux3 * 0.82) * 0.001 * sr_;
                double tL = f0L_.process(readLin(dBufL_, dWrite_, std::max(2.0, modL)));
                double tR = f0R_.process(readLin(dBufR_, dWrite_, std::max(2.0, modR)));
                dBufL_[dWrite_] = static_cast<float>(clampd(dryL + tL * cAux4, -2.5, 2.5));
                dBufR_[dWrite_] = static_cast<float>(clampd(dryR + tR * cAux4, -2.5, 2.5));
                if (++dWrite_ >= bufSz) dWrite_ = 0;
                const double sign = flag0 ? -1.0 : 1.0;
                wL = dryL * (1.0 - cMix * 0.45) + tL * sign * cMix;
                wR = dryR * (1.0 - cMix * 0.45) + tR * sign * cMix;
                break;
            }
            case RackKind::PHASER_74: {
                const int stages = (mode == 0) ? 2 : (mode == 1 ? 4 : 6);
                lfoPhase_ += 2.0 * kPi * cAux * invSr;
                if (lfoPhase_ > 2.0 * kPi) lfoPhase_ -= 2.0 * kPi;
                if ((i & 15) == 0) {
                    const double fcL = clampd(cAux3 * std::exp(std::sin(lfoPhase_) * cAux2 * 0.9704), 120.0, 9000.0);
                    const double fcR = clampd(cAux3 * std::exp(std::cos(lfoPhase_) * cAux2 * 0.9704), 120.0, 9000.0);
                    for (int s = 0; s < stages; ++s) {
                        apL_[s].setAllPass(fcL * (1.0 + s * 0.14), sr_, 0.7071);
                        apR_[s].setAllPass(fcR * (1.0 + s * 0.14), sr_, 0.7071);
                    }
                }
                double xL = dryL + apLastL_ * cAux4, xR = dryR + apLastR_ * cAux4;
                for (int s = 0; s < stages; ++s) { xL = apL_[s].process(xL); xR = apR_[s].process(xR); }
                apLastL_ = clampd(xL, -2.0, 2.0);
                apLastR_ = clampd(xR, -2.0, 2.0);
                wL = dryL * (1.0 - cMix * 0.5) + xL * cMix * 0.5;
                wR = dryR * (1.0 - cMix * 0.5) + (flag1 ? -xR : xR) * cMix * 0.5;
                break;
            }
            case RackKind::TAPE_J37: {
                double xL = dryL, xR = dryR;
                if (bufSz > 4) {
                    // Always keep tape delay ring primed so turning WOW/FLUTTER live never pops
                    dBufL_[dWrite_] = static_cast<float>(dryL);
                    dBufR_[dWrite_] = static_cast<float>(dryR);
                    if (cAux2 > 0.02) {
                        lfoPhase_ += 2.0 * kPi * 0.85 * invSr;
                        lfoPhase2_ += 2.0 * kPi * 5.2 * invSr;
                        if (lfoPhase_ > 2.0 * kPi) lfoPhase_ -= 2.0 * kPi;
                        if (lfoPhase2_ > 2.0 * kPi) lfoPhase2_ -= 2.0 * kPi;
                        const double modSmp = (3.5 + (std::sin(lfoPhase_) * 0.7 + std::sin(lfoPhase2_) * 0.3) * cAux2 * 2.5) * 0.001 * sr_;
                        xL = readLin(dBufL_, dWrite_, modSmp);
                        xR = readLin(dBufR_, dWrite_, modSmp);
                    }
                    if (++dWrite_ >= bufSz) dWrite_ = 0;
                }
                xL = f1L_.process(f0L_.process(xL * cDrive));
                xR = f1R_.process(f0R_.process(xR * cDrive));
                const double invNorm = 1.0 / (cDrive * 0.82);
                xL = (sat2x(xL + cAux, satPrevL_, 1.0) - cAux3) * invNorm;
                xR = (sat2x(xR + cAux, satPrevR_, 1.0) - cAux3) * invNorm;
                if (!flag0) {
                    const double hiss = tinyNoise(rng_) * 0.00014;
                    xL += hiss; xR += hiss;
                }
                wL = (dryL * (1.0 - cMix) + xL * cMix) * cOutG;
                wR = (dryR * (1.0 - cMix) + xR * cMix) * cOutG;
                break;
            }
            case RackKind::EXCITER: {
                const double hL = f0L_.process(dryL) * cDrive;
                const double hR = f0R_.process(dryR) * cDrive;
                const double oddW = 0.4 + cAux2 * 0.6;
                const double excL = (sat2x(hL, satPrevL_, 1.0) * oddW + (hL * hL / (1.0 + hL * hL)) * cAux * 0.5) / cDrive;
                const double excR = (sat2x(hR, satPrevR_, 1.0) * oddW + (hR * hR / (1.0 + hR * hR)) * cAux * 0.5) / cDrive;
                wL = (dryL + excL * cMix * 0.85) * cOutG;
                wR = (dryR + excR * cMix * 0.85) * cOutG;
                if (flag1) { wL = fastTanh(wL); wR = fastTanh(wR); }
                break;
            }
            case RackKind::IMAGER_MS: {
                const double lowL = f0L_.process(dryL), lowR = f0R_.process(dryR);
                const double monoLow = (lowL + lowR) * 0.5;
                const double hiL = dryL - lowL, hiR = dryR - lowR;
                const double m = (hiL + hiR) * 0.5 * cInG;
                const double s = (hiL - hiR) * 0.5 * cAux * cAux2 * (flag0 ? 0.0 : 1.0);
                wL = (monoLow + m + s) * (1.0 - std::max(0.0, cAux3) * 0.5) * cOutG;
                wR = (monoLow + m - s) * (1.0 - std::max(0.0, -cAux3) * 0.5) * cOutG;
                break;
            }
            case RackKind::VOCAL_RIDER: {
                const double pk = std::max(std::fabs(dryL), std::fabs(dryR));
                envL_ = flushDenorm(envL_ + (pk - envL_) * cAtt);
                double desG = 1.0;
                if (envL_ > cAux3 || !flag0) {
                    const double raw = cThr / std::max(envL_, 0.008);
                    desG = clampd(1.0 + (raw - 1.0) * (0.4 + cAux2 * 0.6), 1.0 / cAux, cAux);
                }
                riderGain_ += (desG - riderGain_) * cAtt * 1.6;
                grL_ = std::min(1.0, riderGain_);
                if (grL_ < minGr) minGr = grL_;
                wL = (dryL * (1.0 - cMix) + dryL * riderGain_ * cMix) * cOutG;
                wR = (dryR * (1.0 - cMix) + dryR * riderGain_ * cMix) * cOutG;
                if (flag1) { wL = fastTanh(wL); wR = fastTanh(wR); }
                break;
            }
        }

        double outL = dryL * (1.0 - smoothBypass_) + wL * smoothBypass_;
        double outR = dryR * (1.0 - smoothBypass_) + wR * smoothBypass_;
        if (std::fabs(outL) > 0.94) outL = fastTanh(outL);
        if (std::fabs(outR) > 0.94) outR = fastTanh(outR);
        const float fL = std::isfinite(outL) ? clampf(static_cast<float>(outL), -1.0f, 1.0f) : 0.0f;
        const float fR = std::isfinite(outR) ? clampf(static_cast<float>(outR), -1.0f, 1.0f) : 0.0f;
        l[i] = fL; r[i] = fR;
        const float op = std::max(std::fabs(fL), std::fabs(fR));
        if (op > outPk) outPk = op;
    }

    vuInDb_ = vuInDb_ * 0.62f + clampf(linToDbF(inPk), -60.0f, 6.0f) * 0.38f;
    vuOutDb_ = vuOutDb_ * 0.62f + clampf(linToDbF(outPk), -60.0f, 6.0f) * 0.38f;
    const float grDb = static_cast<float>(linToDbD(std::max(minGr, 1e-3)));
    vuGrDb_ = vuGrDb_ * 0.55f + std::min(0.0f, grDb) * 0.45f;
    if (outTel) {
        outTel[0] = vuInDb_;
        outTel[1] = vuOutDb_;
        outTel[2] = vuGrDb_;
        outTel[3] = (outPk >= 0.96f) ? 1.0f : 0.0f;
    }
    return std::min(0.0f, grDb);
}

} // namespace kobir_rack
