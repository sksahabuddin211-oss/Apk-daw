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
inline double dbToLin(double db) noexcept { return std::pow(10.0, db / 20.0); }
inline float linToDbF(float x) noexcept { return 20.0f * std::log10(std::max(x, 1e-4f)); }
inline double readLin(const std::vector<float>& buf, int writeIdx, double delaySmp) noexcept {
    const int sz = static_cast<int>(buf.size());
    if (sz <= 4) return 0.0;
    double pos = static_cast<double>(writeIdx) - clampd(delaySmp, 1.0, static_cast<double>(sz - 3));
    while (pos < 0.0) pos += sz;
    int i0 = static_cast<int>(pos);
    if (i0 >= sz) i0 -= sz;
    int i1 = i0 + 1;
    if (i1 >= sz) i1 = 0;
    const double frac = pos - static_cast<int>(pos);
    return static_cast<double>(buf[i0]) + (static_cast<double>(buf[i1]) - static_cast<double>(buf[i0])) * frac;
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
    const double a0 = 1.0 + alpha;
    b0 = ((1.0 - cw) * 0.5) / a0;
    b1 = (1.0 - cw) / a0;
    b2 = ((1.0 - cw) * 0.5) / a0;
    a1 = (-2.0 * cw) / a0;
    a2 = (1.0 - alpha) / a0;
}
void ExtBiquad::setHighPass(double fc, double sr, double q) noexcept {
    const double f = clampd(fc, 16.0, sr * 0.45);
    const double w0 = 2.0 * kPi * f / sr;
    const double cw = std::cos(w0), sw = std::sin(w0);
    const double alpha = sw / (2.0 * clampd(q, 0.25, 12.0));
    const double a0 = 1.0 + alpha;
    b0 = ((1.0 + cw) * 0.5) / a0;
    b1 = (-(1.0 + cw)) / a0;
    b2 = ((1.0 + cw) * 0.5) / a0;
    a1 = (-2.0 * cw) / a0;
    a2 = (1.0 - alpha) / a0;
}
void ExtBiquad::setBandPass(double fc, double sr, double q) noexcept {
    const double f = clampd(fc, 25.0, sr * 0.45);
    const double w0 = 2.0 * kPi * f / sr;
    const double cw = std::cos(w0), sw = std::sin(w0);
    const double alpha = sw / (2.0 * clampd(q, 0.25, 14.0));
    const double a0 = 1.0 + alpha;
    b0 = alpha / a0; b1 = 0.0; b2 = -alpha / a0;
    a1 = (-2.0 * cw) / a0; a2 = (1.0 - alpha) / a0;
}
void ExtBiquad::setPeaking(double fc, double gainDb, double q, double sr) noexcept {
    const double f = clampd(fc, 20.0, sr * 0.45);
    const double A = std::pow(10.0, clampd(gainDb, -24.0, 24.0) / 40.0);
    const double w0 = 2.0 * kPi * f / sr;
    const double cw = std::cos(w0), sw = std::sin(w0);
    const double alpha = sw / (2.0 * clampd(q, 0.25, 12.0));
    const double a0 = 1.0 + alpha / A;
    b0 = (1.0 + alpha * A) / a0;
    b1 = (-2.0 * cw) / a0;
    b2 = (1.0 - alpha * A) / a0;
    a1 = (-2.0 * cw) / a0;
    a2 = (1.0 - alpha / A) / a0;
}
void ExtBiquad::setLowShelf(double fc, double gainDb, double sr, double slope) noexcept {
    const double f = clampd(fc, 20.0, sr * 0.45);
    const double A = std::pow(10.0, clampd(gainDb, -24.0, 24.0) / 40.0);
    const double w0 = 2.0 * kPi * f / sr;
    const double cw = std::cos(w0), sw = std::sin(w0);
    const double alpha = sw * 0.5 * std::sqrt(std::max(0.01, (A + 1.0 / A) * (1.0 / clampd(slope, 0.3, 1.5) - 1.0) + 2.0));
    const double sqA = 2.0 * std::sqrt(A) * alpha;
    const double a0 = (A + 1.0) + (A - 1.0) * cw + sqA;
    b0 = (A * ((A + 1.0) - (A - 1.0) * cw + sqA)) / a0;
    b1 = (2.0 * A * ((A - 1.0) - (A + 1.0) * cw)) / a0;
    b2 = (A * ((A + 1.0) - (A - 1.0) * cw - sqA)) / a0;
    a1 = (-2.0 * ((A - 1.0) + (A + 1.0) * cw)) / a0;
    a2 = ((A + 1.0) + (A - 1.0) * cw - sqA) / a0;
}
void ExtBiquad::setHighShelf(double fc, double gainDb, double sr, double slope) noexcept {
    const double f = clampd(fc, 100.0, sr * 0.45);
    const double A = std::pow(10.0, clampd(gainDb, -24.0, 24.0) / 40.0);
    const double w0 = 2.0 * kPi * f / sr;
    const double cw = std::cos(w0), sw = std::sin(w0);
    const double alpha = sw * 0.5 * std::sqrt(std::max(0.01, (A + 1.0 / A) * (1.0 / clampd(slope, 0.3, 1.5) - 1.0) + 2.0));
    const double sqA = 2.0 * std::sqrt(A) * alpha;
    const double a0 = (A + 1.0) - (A - 1.0) * cw + sqA;
    b0 = (A * ((A + 1.0) + (A - 1.0) * cw + sqA)) / a0;
    b1 = (-2.0 * A * ((A - 1.0) + (A + 1.0) * cw)) / a0;
    b2 = (A * ((A + 1.0) + (A - 1.0) * cw - sqA)) / a0;
    a1 = (2.0 * ((A - 1.0) - (A + 1.0) * cw)) / a0;
    a2 = ((A + 1.0) - (A - 1.0) * cw - sqA) / a0;
}
void ExtBiquad::setAllPass(double fc, double sr, double q) noexcept {
    const double f = clampd(fc, 40.0, sr * 0.42);
    const double w0 = 2.0 * kPi * f / sr;
    const double cw = std::cos(w0), sw = std::sin(w0);
    const double alpha = sw / (2.0 * clampd(q, 0.3, 8.0));
    const double a0 = 1.0 + alpha;
    b0 = (1.0 - alpha) / a0;
    b1 = (-2.0 * cw) / a0;
    b2 = (1.0 + alpha) / a0;
    a1 = (-2.0 * cw) / a0;
    a2 = (1.0 - alpha) / a0;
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
            f0L_.setLowPass(180.0, sr_, 0.7071); f0R_.copyFrom(f0L_);
            f1L_.setLowPass(1200.0, sr_, 0.7071); f1R_.copyFrom(f1L_);
            f2L_.setLowPass(4800.0, sr_, 0.7071); f2R_.copyFrom(f2L_);
            break;
        case RackKind::TRANSIENT:
            scL_.setHighPass(clampd(p[5], 20.0, 300.0), sr_, 0.7071); scR_.copyFrom(scL_);
            break;
        case RackKind::GATE_X:
            scL_.setHighPass(clampd(p[5], 20.0, 600.0), sr_, 0.7071); scR_.copyFrom(scL_);
            break;
        case RackKind::RESO_CLEAN: {
            const double c = clampd(p[2], 1500.0, 8000.0);
            const double q = clampd(p[3], 1.2, 6.0);
            f0L_.setBandPass(c * 0.52, sr_, q); f0R_.copyFrom(f0L_);
            f1L_.setBandPass(c * 0.80, sr_, q); f1R_.copyFrom(f1L_);
            f2L_.setBandPass(c * 1.15, sr_, q); f2R_.copyFrom(f2L_);
            f3L_.setBandPass(std::min(c * 1.65, sr_ * 0.42), sr_, q); f3R_.copyFrom(f3L_);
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
    }
    if (targetBypass == 0.0 && smoothBypass_ < 0.001) {
        smoothBypass_ = 0.0;
        vuGrDb_ *= 0.85f;
        if (outTel) { outTel[0] = vuInDb_; outTel[1] = vuOutDb_; outTel[2] = vuGrDb_; outTel[3] = 0.0f; }
        return 0.0f;
    }

    updateCachedFilters(p, mode, flag0, flag1);

    float inPk = 0.0f, outPk = 0.0f;
    double minGr = 1.0;
    const RackKind k = static_cast<RackKind>(kind_);

    for (int i = 0; i < count; ++i) {
        smoothBypass_ += (targetBypass - smoothBypass_) * 0.005;
        for (int q = 0; q < 8; ++q) sp_[q] += (static_cast<double>(p[q]) - sp_[q]) * 0.003;

        const double dryL = std::isfinite(l[i]) ? static_cast<double>(l[i]) : 0.0;
        const double dryR = std::isfinite(r[i]) ? static_cast<double>(r[i]) : 0.0;
        const float ip = static_cast<float>(std::max(std::fabs(dryL), std::fabs(dryR)));
        if (ip > inPk) inPk = ip;

        double wL = dryL, wR = dryR;

        switch (k) {
            case RackKind::FET_76: {
                const double inG = dbToLin(clampd(sp_[0], 0.0, 48.0) * 0.65);
                const double outG = dbToLin(clampd(sp_[1], -24.0, 12.0));
                const double attCoef = std::exp(-1.0 / (clampd(sp_[2], 20.0, 800.0) * 1e-6 * sr_));
                const double relCoef = std::exp(-1.0 / (clampd(sp_[3], 50.0, 1100.0) * 1e-3 * sr_));
                const double mix = clampd(sp_[4] * 0.01, 0.0, 1.0);
                const double drive = clampd(sp_[5] * 0.01, 0.0, 1.0);
                const double ratio = (mode == 0) ? 4.0 : (mode == 1 ? 8.0 : (mode == 2 ? 12.0 : (mode == 3 ? 20.0 : 28.0)));
                const double thrLin = (mode == 4) ? 0.14 : 0.22;

                double xL = dryL * inG, xR = dryR * inG;
                double dL = flag0 ? scL_.process(xL) : xL;
                double dR = flag0 ? scR_.process(xR) : xR;
                const double pk = std::max(std::fabs(dL), std::fabs(dR));
                envL_ = (pk > envL_) ? attCoef * envL_ + (1.0 - attCoef) * pk : relCoef * envL_ + (1.0 - relCoef) * pk;
                double tg = 1.0;
                if (envL_ > thrLin) {
                    const double overDb = 20.0 * std::log10(envL_ / thrLin);
                    const double grDb = -overDb * (1.0 - 1.0 / ratio);
                    tg = dbToLin(grDb);
                }
                grL_ += (tg - grL_) * 0.22;
                if (grL_ < minGr) minGr = grL_;
                xL *= grL_; xR *= grL_;
                if (drive > 0.01 || flag1 || mode == 4) {
                    const double drv = 1.0 + drive * 1.6 + (mode == 4 ? 0.85 : 0.0) + (flag1 ? 0.25 : 0.0);
                    xL = fastTanh(xL * drv) / drv;
                    xR = fastTanh(xR * drv) / drv;
                }
                if (flag1) {
                    const double n = tinyNoise(rng_) * 0.00004;
                    xL += n; xR += n;
                }
                xL *= outG; xR *= outG;
                wL = dryL * (1.0 - mix) + xL * mix;
                wR = dryR * (1.0 - mix) + xR * mix;
                break;
            }
            case RackKind::OPTO_2A: {
                const double pr = clampd(sp_[0] * 0.01, 0.0, 1.0);
                const double gainLin = dbToLin(clampd(sp_[1], 0.0, 40.0) * 0.55 + clampd(sp_[5], -12.0, 12.0));
                const double mix = clampd(sp_[3] * 0.01, 0.0, 1.0);
                const double warm = clampd(sp_[4] * 0.01, 0.0, 1.0);
                const double ratio = (mode == 1) ? 10.0 : 3.2;
                const double thrDb = -4.0 - pr * 30.0;

                double scValL = flag0 ? scL_.process(dryL) : dryL;
                double scValR = flag0 ? scR_.process(dryR) : dryR;
                const double pk = std::max(std::fabs(scValL), std::fabs(scValR));
                const double attC = std::exp(-1.0 / (0.010 * sr_));
                const double relFast = std::exp(-1.0 / (0.075 * sr_));
                const double relSlow = std::exp(-1.0 / (0.650 * sr_));
                envFast_ = (pk > envFast_) ? attC * envFast_ + (1.0 - attC) * pk : relFast * envFast_ + (1.0 - relFast) * pk;
                envSlow_ = (pk > envSlow_) ? attC * envSlow_ + (1.0 - attC) * pk : relSlow * envSlow_ + (1.0 - relSlow) * pk;
                const double optoEnv = envFast_ * 0.55 + envSlow_ * 0.45;
                double tg = 1.0;
                if (optoEnv > 1e-4) {
                    const double over = 20.0 * std::log10(optoEnv) - thrDb;
                    if (over > 0.0) tg = dbToLin(-over * (1.0 - 1.0 / ratio));
                }
                grL_ += (tg - grL_) * 0.08;
                if (grL_ < minGr) minGr = grL_;
                double cL = dryL * grL_, cR = dryR * grL_;
                if (flag1 || warm > 0.01) {
                    const double d = 1.0 + warm * 0.95 + (flag1 ? 0.35 : 0.0);
                    cL = fastTanh(cL * d + 0.05 * cL * cL) / d;
                    cR = fastTanh(cR * d + 0.05 * cR * cR) / d;
                }
                cL *= gainLin; cR *= gainLin;
                wL = dryL * (1.0 - mix) + cL * mix;
                wR = dryR * (1.0 - mix) + cR * mix;
                break;
            }
            case RackKind::PUNCH_2500:
            case RackKind::CONSOLE_BUS: {
                const bool isBus = (k == RackKind::CONSOLE_BUS);
                const double thrDb = clampd(sp_[0], -30.0, 12.0);
                const double attMs = clampd(sp_[1], 0.1, 30.0);
                const double relMs = clampd(sp_[2], 50.0, 1500.0);
                const double makeup = dbToLin(clampd(sp_[3], 0.0, 18.0));
                const double mix = clampd(sp_[4] * 0.01, 0.0, 1.0);
                const double link = isBus ? 1.0 : clampd(sp_[5] * 0.01, 0.0, 1.0);
                const double ratio = isBus
                    ? ((mode == 0) ? 2.0 : (mode == 1 ? 4.0 : 10.0))
                    : ((mode == 0) ? 2.0 : (mode == 1 ? 4.0 : (mode == 2 ? 6.0 : 10.0)));
                const double attC = std::exp(-1.0 / (attMs * 0.001 * sr_));
                const double relC = std::exp(-1.0 / (relMs * 0.001 * sr_));

                const double scValL = (flag0 || isBus) ? scL_.process(dryL) : dryL;
                const double scValR = (flag0 || isBus) ? scR_.process(dryR) : dryR;
                const double pkL = std::fabs(scValL), pkR = std::fabs(scValR);
                const double detL = pkL * (1.0 - link) + std::max(pkL, pkR) * link;
                const double detR = pkR * (1.0 - link) + std::max(pkL, pkR) * link;
                envL_ = (detL > envL_) ? attC * envL_ + (1.0 - attC) * detL : relC * envL_ + (1.0 - relC) * detL;
                envR_ = (detR > envR_) ? attC * envR_ + (1.0 - attC) * detR : relC * envR_ + (1.0 - relC) * detR;
                const double knee = flag1 ? 6.0 : 1.5;
                auto calcG = [&](double e) {
                    if (e < 1e-4) return 1.0;
                    const double over = 20.0 * std::log10(e) - thrDb;
                    if (over <= -knee * 0.5) return 1.0;
                    if (over >= knee * 0.5) return dbToLin(-over * (1.0 - 1.0 / ratio));
                    const double t = (over + knee * 0.5) / knee;
                    return dbToLin(-(t * t * knee * 0.5) * (1.0 - 1.0 / ratio));
                };
                grL_ += (calcG(envL_) - grL_) * 0.18;
                grR_ += (calcG(envR_) - grR_) * 0.18;
                minGr = std::min(minGr, std::min(grL_, grR_));
                double cL = dryL * grL_ * makeup;
                double cR = dryR * grR_ * makeup;
                if (isBus && flag1) {
                    cL = fastTanh(cL * 1.15) / 1.12;
                    cR = fastTanh(cR * 1.15) / 1.12;
                }
                wL = dryL * (1.0 - mix) + cL * mix;
                wR = dryR * (1.0 - mix) + cR * mix;
                break;
            }
            case RackKind::PRO_MB: {
                // 4-band split (180Hz / 1.2kHz / 4.8kHz)
                const double l0 = f0L_.process(dryL), r0 = f0R_.process(dryR);
                const double rem0L = dryL - l0, rem0R = dryR - r0;
                const double l1 = f1L_.process(rem0L), r1 = f1R_.process(rem0R);
                const double rem1L = rem0L - l1, rem1R = rem0R - r1;
                const double l2 = f2L_.process(rem1L), r2 = f2R_.process(rem1R);
                const double l3 = rem1L - l2, r3 = rem1R - r2;

                double bL[4]{l0, l1, l2, l3}, bR[4]{r0, r1, r2, r3};
                const double ratio = clampd(sp_[4], 1.5, 8.0);
                const double mix = clampd(sp_[5] * 0.01, 0.0, 1.0);
                const double attC = std::exp(-1.0 / ((mode == 1 ? 0.004 : 0.014) * sr_));
                const double relC = std::exp(-1.0 / ((mode == 2 ? 0.090 : 0.190) * sr_));

                double sumL = 0.0, sumR = 0.0;
                for (int b = 0; b < 4; ++b) {
                    const double pk = std::max(std::fabs(bL[b]), std::fabs(bR[b]));
                    mbEnv_[b] = (pk > mbEnv_[b]) ? attC * mbEnv_[b] + (1.0 - attC) * pk : relC * mbEnv_[b] + (1.0 - relC) * pk;
                    const double thrDb = clampd(sp_[b], -40.0, 0.0);
                    double tg = 1.0;
                    if (mbEnv_[b] > 1e-4) {
                        const double over = 20.0 * std::log10(mbEnv_[b]) - thrDb;
                        if (over > 0.0) tg = dbToLin(-over * (1.0 - 1.0 / ratio));
                    }
                    mbGr_[b] += (tg - mbGr_[b]) * 0.16;
                    if (mbGr_[b] < minGr) minGr = mbGr_[b];
                    const double mk = flag0 ? dbToLin(std::min(4.0, -thrDb * 0.12)) : 1.0;
                    sumL += bL[b] * mbGr_[b] * mk;
                    sumR += bR[b] * mbGr_[b] * mk;
                }
                wL = dryL * (1.0 - mix) + sumL * mix;
                wR = dryR * (1.0 - mix) + sumR * mix;
                break;
            }
            case RackKind::TRANSIENT: {
                const double attAmt = clampd(sp_[0] * 0.01, -1.0, 1.0);
                const double susAmt = clampd(sp_[1] * 0.01, -1.0, 1.0);
                const double punch = clampd(sp_[2] * 0.01, 0.0, 1.0);
                const double outG = dbToLin(clampd(sp_[3], -12.0, 12.0));
                const double mix = clampd(sp_[4] * 0.01, 0.0, 1.0);
                const double sc = std::max(std::fabs(scL_.process(dryL)), std::fabs(scR_.process(dryR)));
                const double fA = std::exp(-1.0 / (0.002 * sr_)), fR = std::exp(-1.0 / (0.025 * sr_));
                const double sA = std::exp(-1.0 / (0.025 * sr_)), sR = std::exp(-1.0 / (0.180 * sr_));
                envFast_ = (sc > envFast_) ? fA * envFast_ + (1.0 - fA) * sc : fR * envFast_ + (1.0 - fR) * sc;
                envSlow_ = (sc > envSlow_) ? sA * envSlow_ + (1.0 - sA) * sc : sR * envSlow_ + (1.0 - sR) * sc;
                const double diff = clampd((envFast_ - envSlow_) * 6.0, -1.0, 1.0);
                const double g = clampd(1.0 + (diff > 0.0 ? diff * attAmt * 1.4 : -diff * susAmt * 0.9), 0.2, 3.2);
                grL_ = std::min(1.0, g);
                if (grL_ < minGr) minGr = grL_;
                double cL = dryL * g * outG, cR = dryR * g * outG;
                if (punch > 0.01 || flag1) {
                    const double d = 1.0 + punch * 1.2 + (flag1 ? 0.3 : 0.0);
                    cL = fastTanh(cL * d) / d;
                    cR = fastTanh(cR * d) / d;
                }
                wL = dryL * (1.0 - mix) + cL * mix;
                wR = dryR * (1.0 - mix) + cR * mix;
                break;
            }
            case RackKind::GATE_X: {
                const double thrLin = dbToLin(clampd(sp_[0], -70.0, 0.0));
                const double floorLin = dbToLin(-clampd(sp_[1], 0.0, 60.0));
                const double attC = std::exp(-1.0 / (clampd(sp_[2], 0.2, 20.0) * 0.001 * sr_));
                const double holdSmp = clampd(sp_[3], 10.0, 300.0) * 0.001 * sr_;
                const double relC = std::exp(-1.0 / (clampd(sp_[4], 20.0, 800.0) * 0.001 * sr_));
                const double pk = std::max(std::fabs(scL_.process(dryL)), std::fabs(scR_.process(dryR)));
                if (pk >= thrLin) { gateOpen_ = true; holdCounter_ = holdSmp; }
                else if (pk < thrLin * 0.72) {
                    if (holdCounter_ > 0.0) holdCounter_ -= 1.0;
                    else gateOpen_ = false;
                }
                double tg = gateOpen_ ? 1.0 : ((mode == 1) ? std::max(floorLin, std::pow(std::max(pk / thrLin, 1e-4), 1.8)) : floorLin);
                grL_ = (tg > grL_) ? attC * grL_ + (1.0 - attC) * tg : relC * grL_ + (1.0 - relC) * tg;
                if (grL_ < minGr) minGr = grL_;
                wL = dryL * grL_;
                wR = dryR * grL_;
                break;
            }
            case RackKind::RESO_CLEAN: {
                const double depth = clampd(sp_[0] * 0.01, 0.0, 1.0);
                const double sens = clampd(sp_[1] * 0.01, 0.0, 1.0);
                const double mix = clampd(sp_[4] * 0.01, 0.0, 1.0);
                const double outG = dbToLin(clampd(sp_[5], -12.0, 12.0));
                const double thr = 0.04 + (1.0 - sens) * 0.28;
                const double bL[4]{f0L_.process(dryL), f1L_.process(dryL), f2L_.process(dryL), f3L_.process(dryL)};
                const double bR[4]{f0R_.process(dryR), f1R_.process(dryR), f2R_.process(dryR), f3R_.process(dryR)};
                double subL = 0.0, subR = 0.0;
                const double aggr = (mode == 2) ? 1.35 : (mode == 0 ? 0.65 : 1.0);
                for (int b = 0; b < 4; ++b) {
                    const double pk = std::max(std::fabs(bL[b]), std::fabs(bR[b]));
                    mbEnv_[b] = mbEnv_[b] * 0.992 + pk * 0.008;
                    const double excess = std::max(0.0, mbEnv_[b] - thr);
                    const double amt = clampd(excess * 4.5 * depth * aggr, 0.0, 0.85);
                    mbGr_[b] += ((1.0 - amt) - mbGr_[b]) * 0.1;
                    if (mbGr_[b] < minGr) minGr = mbGr_[b];
                    subL += bL[b] * amt;
                    subR += bR[b] * amt;
                }
                if (flag1) { wL = subL * outG; wR = subR * outG; }
                else {
                    wL = (dryL * (1.0 - mix) + (dryL - subL) * mix) * outG;
                    wR = (dryR * (1.0 - mix) + (dryR - subR) * mix) * outG;
                }
                break;
            }
            case RackKind::TUBE_EQP1: {
                const double outG = dbToLin(clampd(sp_[5], -12.0, 12.0));
                wL = f3L_.process(f2L_.process(f1L_.process(f0L_.process(dryL))));
                wR = f3R_.process(f2R_.process(f1R_.process(f0R_.process(dryR))));
                if (flag0) {
                    wL = fastTanh(wL * 1.18 + 0.03 * wL * wL) / 1.15;
                    wR = fastTanh(wR * 1.18 + 0.03 * wR * wR) / 1.15;
                }
                wL *= outG; wR *= outG;
                break;
            }
            case RackKind::BRIT_73: {
                const double drive = clampd(sp_[0] * 0.01, 0.0, 1.0);
                const double preG = 1.0 + drive * 2.4 + (mode == 1 ? 0.5 : (mode == 2 ? 1.4 : 0.0));
                wL = f3L_.process(f2L_.process(f1L_.process(f0L_.process(dryL * preG))));
                wR = f3R_.process(f2R_.process(f1R_.process(f0R_.process(dryR * preG))));
                if (flag1 || drive > 0.05) {
                    wL = fastTanh(wL) / std::max(1.0, preG * 0.72);
                    wR = fastTanh(wR) / std::max(1.0, preG * 0.72);
                } else {
                    wL /= preG; wR /= preG;
                }
                if (flag0) { wL = -wL; wR = -wR; }
                break;
            }
            case RackKind::Q_550: {
                wL = f2L_.process(f1L_.process(f0L_.process(dryL)));
                wR = f2R_.process(f1R_.process(f0R_.process(dryR)));
                if (flag0) {
                    wL = fastTanh(wL * 1.1) / 1.08;
                    wR = fastTanh(wR * 1.1) / 1.08;
                }
                if (flag1) { wL *= 0.89; wR *= 0.89; }
                break;
            }
            case RackKind::TONE_TILT: {
                const double warm = clampd(sp_[4] * 0.01, 0.0, 1.0);
                const double outG = dbToLin(clampd(sp_[5], -12.0, 12.0));
                wL = f3L_.process(f2L_.process(f1L_.process(f0L_.process(dryL))));
                wR = f3R_.process(f2R_.process(f1R_.process(f0R_.process(dryR))));
                if (warm > 0.01 || flag1) {
                    const double d = 1.0 + warm * 0.9;
                    wL = fastTanh(wL * d) / d;
                    wR = fastTanh(wR * d) / d;
                }
                wL *= outG; wR *= outG;
                break;
            }
            case RackKind::DOUBLER: {
                const double spread = clampd(sp_[0] * 0.01, 0.0, 1.0);
                const double baseMs = clampd(sp_[1], 8.0, 45.0);
                const double det = clampd(sp_[2], 0.0, 25.0) * 0.14;
                const double wet = clampd(sp_[4] * 0.01, 0.0, 1.0);
                const double outG = dbToLin(clampd(sp_[5], -12.0, 12.0));
                lfoPhase_ += 2.0 * kPi * (0.45 + det * 0.15) / sr_;
                if (lfoPhase_ > 2.0 * kPi) lfoPhase_ -= 2.0 * kPi;
                const double mL = std::sin(lfoPhase_) * det * (sr_ * 0.00045);
                const double mR = std::cos(lfoPhase_) * det * (sr_ * 0.00045);
                dBufL_[dWrite_] = static_cast<float>(f1L_.process(dryL));
                dBufR_[dWrite_] = static_cast<float>(f1R_.process(dryR));
                const double delL = baseMs * 0.001 * sr_ + mL;
                const double delR = (baseMs * (mode == 2 ? 1.48 : 1.18)) * 0.001 * sr_ + mR;
                const double tapL = f0L_.process(readLin(dBufL_, dWrite_, delL));
                const double tapR = f0R_.process(readLin(dBufR_, dWrite_, delR));
                if (++dWrite_ >= static_cast<int>(dBufL_.size())) dWrite_ = 0;
                const double mid = (tapL + tapR) * 0.5;
                const double side = (tapL - tapR) * 0.5 * (0.5 + spread);
                wL = (dryL * (1.0 - wet * 0.25) + (mid + side) * wet) * outG;
                wR = (dryR * (1.0 - wet * 0.25) + (mid - side) * wet) * outG;
                break;
            }
            case RackKind::CHORUS_X: {
                const double rate = clampd(sp_[0], 0.1, 5.0);
                const double depth = clampd(sp_[1] * 0.01, 0.0, 1.0);
                const double width = clampd(sp_[2] * 0.01, 0.0, 1.0);
                const double mix = clampd(sp_[4] * 0.01, 0.0, 1.0);
                const double fb = clampd(sp_[5] * 0.01, 0.0, 0.6);
                lfoPhase_ += 2.0 * kPi * rate / sr_;
                if (lfoPhase_ > 2.0 * kPi) lfoPhase_ -= 2.0 * kPi;
                const double dSmp = (9.0 + depth * 11.0) * 0.001 * sr_;
                const double s1 = std::sin(lfoPhase_) * depth * 0.0045 * sr_;
                const double s2 = std::sin(lfoPhase_ + kPi * 0.5) * depth * 0.0045 * sr_;
                const double s3 = std::sin(lfoPhase_ + kPi) * depth * 0.0038 * sr_;
                double cL = readLin(dBufL_, dWrite_, dSmp + s1);
                double cR = readLin(dBufR_, dWrite_, dSmp + s2);
                if (mode >= 1) {
                    cL = 0.5 * (cL + readLin(dBufL_, dWrite_, dSmp * 1.25 + s3));
                    cR = 0.5 * (cR + readLin(dBufR_, dWrite_, dSmp * 1.25 - s3));
                }
                cL = f0L_.process(cL); cR = f0R_.process(cR);
                if (flag0) { cL = fastTanh(cL * 1.2) / 1.15; cR = fastTanh(cR * 1.2) / 1.15; }
                dBufL_[dWrite_] = static_cast<float>(clampd(dryL + cL * fb, -2.5, 2.5));
                dBufR_[dWrite_] = static_cast<float>(clampd(dryR + cR * fb, -2.5, 2.5));
                if (++dWrite_ >= static_cast<int>(dBufL_.size())) dWrite_ = 0;
                const double mid = (cL + cR) * 0.5;
                const double side = (cL - cR) * 0.5 * width * (flag1 ? -1.0 : 1.0);
                wL = dryL * (1.0 - mix * 0.35) + (mid + side) * mix;
                wR = dryR * (1.0 - mix * 0.35) + (mid - side) * mix;
                break;
            }
            case RackKind::FLANGER: {
                const double rate = clampd(sp_[0], 0.05, 4.0);
                const double depth = clampd(sp_[1] * 0.01, 0.0, 1.0);
                const double manMs = clampd(sp_[2], 0.5, 8.0);
                const double fb = clampd(sp_[3] * 0.01, -0.85, 0.85);
                const double mix = clampd(sp_[4] * 0.01, 0.0, 1.0);
                lfoPhase_ += 2.0 * kPi * rate / sr_;
                if (lfoPhase_ > 2.0 * kPi) lfoPhase_ -= 2.0 * kPi;
                const double modL = (manMs + std::sin(lfoPhase_) * depth * manMs * 0.82) * 0.001 * sr_;
                const double modR = (manMs + std::cos(lfoPhase_) * depth * manMs * 0.82) * 0.001 * sr_;
                double tL = f0L_.process(readLin(dBufL_, dWrite_, std::max(2.0, modL)));
                double tR = f0R_.process(readLin(dBufR_, dWrite_, std::max(2.0, modR)));
                dBufL_[dWrite_] = static_cast<float>(clampd(dryL + tL * fb, -2.5, 2.5));
                dBufR_[dWrite_] = static_cast<float>(clampd(dryR + tR * fb, -2.5, 2.5));
                if (++dWrite_ >= static_cast<int>(dBufL_.size())) dWrite_ = 0;
                wL = dryL * (1.0 - mix * 0.45) + (flag0 ? -tL : tL) * mix;
                wR = dryR * (1.0 - mix * 0.45) + (flag0 ? -tR : tR) * mix;
                break;
            }
            case RackKind::PHASER_74: {
                const double rate = clampd(sp_[0], 0.05, 5.0);
                const double depth = clampd(sp_[1] * 0.01, 0.0, 1.0);
                const double center = clampd(sp_[2], 250.0, 4000.0);
                const double res = clampd(sp_[3] * 0.01, 0.0, 0.85);
                const double mix = clampd(sp_[4] * 0.01, 0.0, 1.0);
                const int stages = (mode == 0) ? 2 : (mode == 1 ? 4 : 6);
                lfoPhase_ += 2.0 * kPi * rate / sr_;
                if (lfoPhase_ > 2.0 * kPi) lfoPhase_ -= 2.0 * kPi;
                if ((i & 15) == 0) {
                    const double fcL = clampd(center * std::pow(2.0, std::sin(lfoPhase_) * depth * 1.4), 120.0, 9000.0);
                    const double fcR = clampd(center * std::pow(2.0, std::cos(lfoPhase_) * depth * 1.4), 120.0, 9000.0);
                    for (int s = 0; s < stages; ++s) {
                        apL_[s].setAllPass(fcL * (1.0 + s * 0.14), sr_, 0.7071);
                        apR_[s].setAllPass(fcR * (1.0 + s * 0.14), sr_, 0.7071);
                    }
                }
                double xL = dryL + apLastL_ * res, xR = dryR + apLastR_ * res;
                for (int s = 0; s < stages; ++s) { xL = apL_[s].process(xL); xR = apR_[s].process(xR); }
                apLastL_ = clampd(xL, -2.0, 2.0);
                apLastR_ = clampd(xR, -2.0, 2.0);
                wL = dryL * (1.0 - mix * 0.5) + xL * mix * 0.5;
                wR = dryR * (1.0 - mix * 0.5) + (flag1 ? -xR : xR) * mix * 0.5;
                break;
            }
            case RackKind::TAPE_J37: {
                const double drive = 1.0 + clampd(sp_[0] * 0.01, 0.0, 1.0) * 3.0;
                const double bias = clampd(sp_[3] * 0.01, 0.0, 1.0) * 0.18;
                const double flt = clampd(sp_[2] * 0.01, 0.0, 1.0);
                const double mix = clampd(sp_[4] * 0.01, 0.0, 1.0);
                const double outG = dbToLin(clampd(sp_[5], -12.0, 12.0));
                double xL = dryL, xR = dryR;
                if (flt > 0.02 && !dBufL_.empty()) {
                    lfoPhase_ += 2.0 * kPi * 0.85 / sr_;
                    lfoPhase2_ += 2.0 * kPi * 5.2 / sr_;
                    if (lfoPhase_ > 2.0 * kPi) lfoPhase_ -= 2.0 * kPi;
                    if (lfoPhase2_ > 2.0 * kPi) lfoPhase2_ -= 2.0 * kPi;
                    const double modSmp = (3.5 + (std::sin(lfoPhase_) * 0.7 + std::sin(lfoPhase2_) * 0.3) * flt * 2.5) * 0.001 * sr_;
                    dBufL_[dWrite_] = static_cast<float>(dryL);
                    dBufR_[dWrite_] = static_cast<float>(dryR);
                    xL = readLin(dBufL_, dWrite_, modSmp);
                    xR = readLin(dBufR_, dWrite_, modSmp);
                    if (++dWrite_ >= static_cast<int>(dBufL_.size())) dWrite_ = 0;
                }
                xL = f1L_.process(f0L_.process(xL * drive));
                xR = f1R_.process(f0R_.process(xR * drive));
                xL = (fastTanh(xL + bias) - fastTanh(bias)) / (drive * 0.82);
                xR = (fastTanh(xR + bias) - fastTanh(bias)) / (drive * 0.82);
                if (!flag0) {
                    const double hiss = tinyNoise(rng_) * 0.00018;
                    xL += hiss; xR += hiss;
                }
                wL = (dryL * (1.0 - mix) + xL * mix) * outG;
                wR = (dryR * (1.0 - mix) + xR * mix) * outG;
                break;
            }
            case RackKind::EXCITER: {
                const double drive = 1.0 + clampd(sp_[0] * 0.01, 0.0, 1.0) * 4.0;
                const double even = clampd(sp_[2] * 0.01, 0.0, 1.0);
                const double odd = clampd(sp_[3] * 0.01, 0.0, 1.0);
                const double mix = clampd(sp_[4] * 0.01, 0.0, 1.0);
                const double outG = dbToLin(clampd(sp_[5], -12.0, 12.0));
                const double hL = f0L_.process(dryL) * drive;
                const double hR = f0R_.process(dryR) * drive;
                const double excL = (fastTanh(hL) * (0.4 + odd * 0.6) + (hL * hL / (1.0 + hL * hL)) * even * 0.5) / drive;
                const double excR = (fastTanh(hR) * (0.4 + odd * 0.6) + (hR * hR / (1.0 + hR * hR)) * even * 0.5) / drive;
                wL = (dryL + excL * mix * 0.85) * outG;
                wR = (dryR + excR * mix * 0.85) * outG;
                if (flag1) { wL = fastTanh(wL); wR = fastTanh(wR); }
                break;
            }
            case RackKind::IMAGER_MS: {
                const double width = clampd(sp_[0] * 0.01, 0.0, 2.0);
                const double midG = dbToLin(clampd(sp_[2], -6.0, 6.0));
                const double sideG = dbToLin(clampd(sp_[3], -6.0, 6.0));
                const double bal = clampd(sp_[4] / 50.0, -1.0, 1.0);
                const double outG = dbToLin(clampd(sp_[5], -6.0, 6.0));
                const double lowL = f0L_.process(dryL), lowR = f0R_.process(dryR);
                const double monoLow = (lowL + lowR) * 0.5;
                const double hiL = dryL - lowL, hiR = dryR - lowR;
                const double m = (hiL + hiR) * 0.5 * midG;
                const double s = (hiL - hiR) * 0.5 * width * sideG * (flag0 ? 0.0 : 1.0);
                wL = (monoLow + m + s) * (1.0 - std::max(0.0, bal) * 0.5) * outG;
                wR = (monoLow + m - s) * (1.0 - std::max(0.0, -bal) * 0.5) * outG;
                break;
            }
            case RackKind::VOCAL_RIDER: {
                const double targetLin = dbToLin(clampd(sp_[0], -30.0, -6.0));
                const double rangeLin = dbToLin(clampd(sp_[1], 3.0, 18.0));
                const double outG = dbToLin(clampd(sp_[2], -12.0, 12.0));
                const double sens = clampd(sp_[3] * 0.01, 0.0, 1.0);
                const double mix = clampd(sp_[4] * 0.01, 0.0, 1.0);
                const double floorLin = dbToLin(clampd(sp_[5], -60.0, -24.0));
                const double pk = std::max(std::fabs(dryL), std::fabs(dryR));
                const double envSpd = (mode == 0) ? 0.0025 : (mode == 2 ? 0.0004 : 0.0011);
                envL_ += (pk - envL_) * envSpd;
                double desG = 1.0;
                if (envL_ > floorLin || !flag0) {
                    const double raw = targetLin / std::max(envL_, 0.008);
                    desG = clampd(1.0 + (raw - 1.0) * (0.4 + sens * 0.6), 1.0 / rangeLin, rangeLin);
                }
                riderGain_ += (desG - riderGain_) * envSpd * 1.6;
                grL_ = std::min(1.0, riderGain_);
                if (grL_ < minGr) minGr = grL_;
                wL = (dryL * (1.0 - mix) + dryL * riderGain_ * mix) * outG;
                wR = (dryR * (1.0 - mix) + dryR * riderGain_ * mix) * outG;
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
    const float grDb = static_cast<float>(20.0 * std::log10(std::max(minGr, 1e-3)));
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
