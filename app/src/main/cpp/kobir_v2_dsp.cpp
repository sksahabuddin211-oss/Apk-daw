#include "kobir_v2_dsp.h"
#include <algorithm>

namespace kobir_v2 {

void Biquad::setHighPass(double fc, double sr, double q) {
    double w0 = 2.0 * kPi * std::clamp(fc, 10.0, sr * 0.48) / sr;
    double cw = std::cos(w0), alpha = std::sin(w0) / (2.0 * std::clamp(q, 0.1, 20.0));
    double a0 = 1.0 + alpha;
    b0 = ((1.0 + cw) * 0.5) / a0; b1 = -(1.0 + cw) / a0; b2 = b0;
    a1 = (-2.0 * cw) / a0; a2 = (1.0 - alpha) / a0;
}

void Biquad::setLowPass(double fc, double sr, double q) {
    double w0 = 2.0 * kPi * std::clamp(fc, 10.0, sr * 0.48) / sr;
    double cw = std::cos(w0), alpha = std::sin(w0) / (2.0 * std::clamp(q, 0.1, 20.0));
    double a0 = 1.0 + alpha;
    b0 = ((1.0 - cw) * 0.5) / a0; b1 = (1.0 - cw) / a0; b2 = b0;
    a1 = (-2.0 * cw) / a0; a2 = (1.0 - alpha) / a0;
}

void Biquad::setHighShelf(double fc, double gainDb, double sr, double slope) {
    double a = std::pow(10.0, gainDb / 40.0);
    double w0 = 2.0 * kPi * std::clamp(fc, 100.0, sr * 0.47) / sr;
    double cw = std::cos(w0), sw = std::sin(w0);
    double alpha = sw * 0.5 * std::sqrt((a + 1.0 / a) * (1.0 / slope - 1.0) + 2.0);
    double sq = 2.0 * std::sqrt(a) * alpha;
    double a0 = (a + 1.0) - (a - 1.0) * cw + sq;
    b0 = (a * ((a + 1.0) + (a - 1.0) * cw + sq)) / a0;
    b1 = (-2.0 * a * ((a - 1.0) + (a + 1.0) * cw)) / a0;
    b2 = (a * ((a + 1.0) + (a - 1.0) * cw - sq)) / a0;
    a1 = (2.0 * ((a - 1.0) - (a + 1.0) * cw)) / a0;
    a2 = ((a + 1.0) - (a - 1.0) * cw - sq) / a0;
}

void Biquad::setPeaking(double fc, double gainDb, double q, double sr) {
    double a = std::pow(10.0, gainDb / 40.0);
    double w0 = 2.0 * kPi * std::clamp(fc, 20.0, sr * 0.47) / sr;
    double cw = std::cos(w0), alpha = std::sin(w0) / (2.0 * std::clamp(q, 0.1, 20.0));
    double a0 = 1.0 + alpha / a;
    b0 = (1.0 + alpha * a) / a0; b1 = (-2.0 * cw) / a0; b2 = (1.0 - alpha * a) / a0;
    a1 = b1; a2 = (1.0 - alpha / a) / a0;
}

// 1. Pro-DS
ProDsDsp::ProDsDsp(double sr) { setSampleRate(sr); }
void ProDsDsp::setSampleRate(double sr) {
    sr_ = std::clamp(sr, 22050.0, 192000.0);
    size_t sz = std::max<size_t>(1024, static_cast<size_t>(sr_ * 0.016) + 16);
    laL_.assign(sz, 0.0f); laR_.assign(sz, 0.0f); laIdx_ = 0; lastHp_ = lastLp_ = -1.0;
}
float ProDsDsp::processBlock(float* l, float* r, int count, float threshDb, float rangeDb,
                             float hpHz, float lpHz, bool singleVocal, bool splitBand,
                             float link, float lookaheadMs, float inDb, float outDb,
                             bool audition, bool bypass) {
    if (bypass) return 0.0f;
    if (std::abs(hpHz - lastHp_) > 15.0) {
        scHpL_.setHighPass(hpHz, sr_, 0.85); scHpR_.copyFrom(scHpL_);
        splitHpL_.setHighPass(hpHz, sr_, 0.7071); splitHpR_.copyFrom(splitHpL_); lastHp_ = hpHz;
    }
    if (std::abs(lpHz - lastLp_) > 15.0) {
        scLpL_.setLowPass(lpHz, sr_, 0.85); scLpR_.copyFrom(scLpL_); lastLp_ = lpHz;
    }
    const double inG = std::pow(10.0, inDb / 20.0), outG = std::pow(10.0, outDb / 20.0);
    const double th = std::pow(10.0, threshDb / 20.0), minG = std::pow(10.0, -rangeDb / 20.0);
    const int laSmp = std::clamp(static_cast<int>(lookaheadMs * 0.001 * sr_), 0, static_cast<int>(laL_.size()) - 2);
    const double att = std::exp(-1.0 / ((singleVocal ? 0.0008 : 0.0018) * sr_));
    const double rel = std::exp(-1.0 / ((singleVocal ? 0.036 : 0.065) * sr_));
    double worst = 1.0;
    for (int i = 0; i < count; ++i) {
        double xl = l[i] * inG, xr = r[i] * inG;
        laL_[laIdx_] = static_cast<float>(xl); laR_[laIdx_] = static_cast<float>(xr);
        int rd = (laIdx_ - laSmp + static_cast<int>(laL_.size())) % static_cast<int>(laL_.size());
        double dl = laL_[rd], dr = laR_[rd];
        laIdx_ = (laIdx_ + 1) % static_cast<int>(laL_.size());
        double detL = scLpL_.process(scHpL_.process(xl)), detR = scLpR_.process(scHpR_.process(xr));
        if (audition) { l[i] = static_cast<float>(detL * outG); r[i] = static_cast<float>(detR * outG); continue; }
        envL_ = std::abs(detL) > envL_ ? att * envL_ + (1 - att) * std::abs(detL) : rel * envL_ + (1 - rel) * std::abs(detL);
        envR_ = std::abs(detR) > envR_ ? att * envR_ + (1 - att) * std::abs(detR) : rel * envR_ + (1 - rel) * std::abs(detR);
        double m = std::max(envL_, envR_);
        double eL = envL_ * (1 - link) + m * link, eR = envR_ * (1 - link) + m * link;
        grL_ = eL > th ? std::clamp(th / eL, minG, 1.0) : 1.0;
        grR_ = eR > th ? std::clamp(th / eR, minG, 1.0) : 1.0;
        worst = std::min(worst, std::min(grL_, grR_));
        if (splitBand) {
            double hL = splitHpL_.process(dl), hR = splitHpR_.process(dr);
            l[i] = static_cast<float>(((dl - hL) + hL * grL_) * outG);
            r[i] = static_cast<float>(((dr - hR) + hR * grR_) * outG);
        } else {
            l[i] = static_cast<float>(dl * grL_ * outG);
            r[i] = static_cast<float>(dr * grR_ * outG);
        }
    }
    return static_cast<float>(20.0 * std::log10(std::max(worst, 1e-3)));
}

// 2. Clarity AI
ClarityAiDsp::ClarityAiDsp(double sr) : sr_(sr) {
    hpL_.setHighPass(90.0, sr_, 0.7071); hpR_.copyFrom(hpL_);
    lpL_.setLowPass(10500.0, sr_, 0.7071); lpR_.copyFrom(lpL_);
}
void ClarityAiDsp::reset() { noiseEnvL_ = noiseEnvR_ = 0.002; }
float ClarityAiDsp::processBlock(float* l, float* r, int count, float amount, int model, bool, float width, bool bypass) {
    if (bypass || amount <= 0.002f) return 0.0f;
    double aggr = (model == 1) ? 2.4 : (model == 2 ? 1.3 : 1.6);
    for (int i = 0; i < count; ++i) {
        double xl = lpL_.process(hpL_.process(l[i]));
        double xr = lpR_.process(hpR_.process(r[i]));
        double al = std::abs(xl), ar = std::abs(xr);
        noiseEnvL_ = al < noiseEnvL_ ? noiseEnvL_ * 0.8 + al * 0.2 : noiseEnvL_ * 0.999 + al * 0.001;
        noiseEnvR_ = ar < noiseEnvR_ ? noiseEnvR_ * 0.8 + ar * 0.2 : noiseEnvR_ * 0.999 + ar * 0.001;
        double gL = std::clamp(1.0 - amount * (noiseEnvL_ * aggr / (al + 1e-5)), 0.05, 1.0);
        double gR = std::clamp(1.0 - amount * (noiseEnvR_ * aggr / (ar + 1e-5)), 0.05, 1.0);
        double wl = l[i] * gL, wr = r[i] * gR;
        double mid = (wl + wr) * 0.5, side = (wl - wr) * 0.5 * width;
        l[i] = static_cast<float>(mid + side); r[i] = static_cast<float>(mid - side);
    }
    return -amount * 12.0f;
}

// 3. Tube-CL1B
TubeCl1bDsp::TubeCl1bDsp(double sr) : sr_(sr) {}
float TubeCl1bDsp::processBlock(float* l, float* r, int count, float gainDb, float ratio, float threshDb,
                                float attMs, float relSec, int arMode, float scHpHz, float link,
                                float mix, float drive, float even, float odd, bool satBypass, bool bypass) {
    if (bypass) return 0.0f;
    if (std::abs(scHpHz - lastScHp_) > 3.0) { scHpL_.setHighPass(scHpHz, sr_); scHpR_.copyFrom(scHpL_); lastScHp_ = scHpHz; }
    double attS = arMode == 0 ? 0.001 : (arMode == 2 ? attMs * 0.001 : 0.0015);
    double relS = arMode == 0 ? 0.050 : std::clamp<double>(relSec, 0.05, 10.0);
    double aC = std::exp(-1.0 / (attS * sr_)), rF = std::exp(-1.0 / (0.055 * sr_)), rS = std::exp(-1.0 / (relS * sr_));
    double mk = std::pow(10.0, gainDb / 20.0), worst = 0.0;
    for (int i = 0; i < count; ++i) {
        double xl = l[i], xr = r[i];
        double dl = std::abs(scHpL_.process(xl)), dr = std::abs(scHpR_.process(xr));
        fastL_ = dl > fastL_ ? aC * fastL_ + (1 - aC) * dl : rF * fastL_ + (1 - rF) * dl;
        slowL_ = dl > slowL_ ? aC * slowL_ + (1 - aC) * dl : rS * slowL_ + (1 - rS) * dl;
        fastR_ = dr > fastR_ ? aC * fastR_ + (1 - aC) * dr : rF * fastR_ + (1 - rF) * dr;
        slowR_ = dr > slowR_ ? aC * slowR_ + (1 - aC) * dr : rS * slowR_ + (1 - rS) * dr;
        double eL = arMode == 1 ? fastL_ * 0.55 + slowL_ * 0.45 : slowL_;
        double eR = arMode == 1 ? fastR_ * 0.55 + slowR_ * 0.45 : slowR_;
        double mx = std::max(eL, eR);
        double overL = 20.0 * std::log10(std::max(eL * (1 - link) + mx * link, 1e-6)) - threshDb;
        double overR = 20.0 * std::log10(std::max(eR * (1 - link) + mx * link, 1e-6)) - threshDb;
        double grL = overL > 0.0 ? -overL * (1.0 - 1.0 / ratio) : 0.0;
        double grR = overR > 0.0 ? -overR * (1.0 - 1.0 / ratio) : 0.0;
        worst = std::min(worst, std::min(grL, grR));
        double wl = xl * std::pow(10.0, grL / 20.0) * mk;
        double wr = xr * std::pow(10.0, grR / 20.0) * mk;
        if (!satBypass && drive > 0.01f) {
            double g = 1.0 + drive * 2.2;
            wl = std::tanh((wl * g + even * 0.24 * wl * wl * g * g) * (1.0 + odd * 0.65)) / (1.0 + drive * 0.55);
            wr = std::tanh((wr * g + even * 0.24 * wr * wr * g * g) * (1.0 + odd * 0.65)) / (1.0 + drive * 0.55);
        }
        l[i] = static_cast<float>(xl * (1.0 - mix) + wl * mix);
        r[i] = static_cast<float>(xr * (1.0 - mix) + wr * mix);
    }
    return static_cast<float>(worst);
}

// 4. Fresh Air
FreshAirDsp::FreshAirDsp(double sr) : sr_(sr) {
    mHpL_.setHighPass(1800.0, sr_); mHpR_.copyFrom(mHpL_);
    mPkL_.setPeaking(3400.0, 6.0, 0.85, sr_); mPkR_.copyFrom(mPkL_);
    hHpL_.setHighPass(6800.0, sr_); hHpR_.copyFrom(hHpL_);
    hShL_.setHighShelf(11500.0, 7.5, sr_, 0.8); hShR_.copyFrom(hShL_);
}
void FreshAirDsp::processBlock(float* l, float* r, int count, float midAir, float highAir,
                               float trimDb, bool harmOn, float harmAmt, float mix, bool bypass) {
    if (bypass) return;
    double trim = std::pow(10.0, trimDb / 20.0);
    double mA = (midAir / 100.0) * 1.15, hA = (highAir / 100.0) * 1.25;
    double att = std::exp(-1.0 / (0.0022 * sr_)), rel = std::exp(-1.0 / (0.048 * sr_));
    for (int i = 0; i < count; ++i) {
        double xl = l[i], xr = r[i];
        double ml = mPkL_.process(mHpL_.process(xl)), mr = mPkR_.process(mHpR_.process(xr));
        double hl = hShL_.process(hHpL_.process(xl)), hr = hShR_.process(hHpR_.process(xr));
        double mp = std::max(std::abs(ml), std::abs(mr)), hp = std::max(std::abs(hl), std::abs(hr));
        mEnv_ = mp > mEnv_ ? att * mEnv_ + (1 - att) * mp : rel * mEnv_ + (1 - rel) * mp;
        hEnv_ = hp > hEnv_ ? att * hEnv_ + (1 - att) * hp : rel * hEnv_ + (1 - rel) * hp;
        double md = mEnv_ > 0.14 ? std::clamp(0.14 / mEnv_, 0.45, 1.0) : 1.0;
        double hd = hEnv_ > 0.10 ? std::clamp(0.10 / hEnv_, 0.40, 1.0) : 1.0;
        double al = ml * md * mA + hl * hd * hA, ar = mr * md * mA + hr * hd * hA;
        if (harmOn) { al += std::tanh(al * 2.2) * harmAmt * 0.45; ar += std::tanh(ar * 2.2) * harmAmt * 0.45; }
        l[i] = static_cast<float>(xl * (1 - mix) + (xl + al) * trim * mix);
        r[i] = static_cast<float>(xr * (1 - mix) + (xr + ar) * trim * mix);
    }
}

// 5. VintageVerb FDN
VintageVerbDsp::VintageVerbDsp(double sr) : sr_(sr) {
    static const int lens[kLines] = {1187, 1361, 1543, 1723, 1913, 2111, 2333, 2557};
    double sc = sr_ / 44100.0;
    preL_.assign(static_cast<size_t>(sr_ * 0.52), 0.0f); preR_.assign(preL_.size(), 0.0f);
    for (int k = 0; k < kLines; ++k) {
        bufs_[k].assign(static_cast<size_t>(lens[k] * sc * 2.2), 0.0f);
        ph_[k] = k * (2.0 * kPi / kLines);
    }
}
void VintageVerbDsp::processBlock(float* l, float* r, int count, float mixPct, float preMs,
                                  float decaySec, float highHz, float sizePct, float modRate,
                                  float modDepth, float widthPct, int colorMode, bool bypass) {
    if (bypass || mixPct <= 0.01f) return;
    double mix = mixPct / 100.0, dG = std::cos(mix * kPi * 0.5), wG = std::sin(mix * kPi * 0.5);
    int preS = std::clamp(static_cast<int>(preMs * 0.001 * sr_), 0, static_cast<int>(preL_.size()) - 2);
    double damp = std::clamp(1.0 - std::exp(-2.0 * kPi * std::min<double>(highHz, colorMode == 0 ? 10000.0 : 20000.0) / sr_), 0.05, 0.95);
    double width = widthPct / 100.0, ds = colorMode == 0 ? 3 : 1;
    double out[kLines]{};
    for (int i = 0; i < count; ++i) {
        preL_[preIdx_] = l[i]; preR_[preIdx_] = r[i];
        int rp = (preIdx_ - preS + static_cast<int>(preL_.size())) % static_cast<int>(preL_.size());
        double pL = preL_[rp], pR = preR_[rp]; preIdx_ = (preIdx_ + 1) % static_cast<int>(preL_.size());
        double sum = 0.0;
        for (int k = 0; k < kLines; ++k) {
            auto& b = bufs_[k]; int sz = static_cast<int>(b.size());
            double len = sz * std::clamp(0.3 + (sizePct / 100.0) * 0.55, 0.25, 0.92);
            ph_[k] += 2.0 * kPi * modRate / sr_;
            double rd = idx_[k] - len - std::sin(ph_[k]) * modDepth * 0.12;
            while (rd < 0) rd += sz;
            int i0 = static_cast<int>(rd) % sz;
            double raw = b[i0];
            lp_[k] = flushDenorm(lp_[k] + damp * (raw - lp_[k]));
            out[k] = lp_[k]; sum += out[k];
        }
        double sc = sum * (2.0 / kLines);
        for (int k = 0; k < kLines; ++k) {
            double g = std::clamp(std::pow(10.0, -3.0 * (bufs_[k].size() / sr_) / std::max<double>(decaySec, 0.2)), 0.1, 0.99);
            double inj = (k % 2 == 0) ? pL : pR;
            bufs_[k][idx_[k]] = static_cast<float>(std::clamp((out[k] - sc) * g + inj * 0.26, -4.0, 4.0));
            idx_[k] = (idx_[k] + 1) % static_cast<int>(bufs_[k].size());
        }
        double wL = (out[0] + out[2] - out[4] + out[6]) * 0.42;
        double wR = (out[1] - out[3] + out[5] + out[7]) * 0.42;
        if (ds > 1) { if (holdCnt_++ % static_cast<int>(ds) == 0) { holdL_ = wL; holdR_ = wR; } wL = holdL_; wR = holdR_; }
        double mid = (wL + wR) * 0.5, side = (wL - wR) * 0.5 * width;
        l[i] = static_cast<float>(l[i] * dG + (mid + side) * wG);
        r[i] = static_cast<float>(r[i] * dG + (mid - side) * wG);
    }
}

// 6. H-Delay
HDelayDsp::HDelayDsp(double sr) : sr_(sr) {
    size_t sz = static_cast<size_t>(sr_ * 3.6);
    bL_.assign(sz, 0.0f); bR_.assign(sz, 0.0f);
}
void HDelayDsp::processBlock(float* l, float* r, int count, float delayMs, float fbPct, int stereoMode,
                             float modDepth, float modRate, float hpHz, float lpHz,
                             bool lofi, int analogMode, float mixPct, float outDb, bool bypass) {
    if (bypass) return;
    if (std::abs(hpHz - lastHp_) > 4.0) { hpL_.setHighPass(hpHz, sr_); hpR_.copyFrom(hpL_); lastHp_ = hpHz; }
    if (std::abs(lpHz - lastLp_) > 12.0) { lpL_.setLowPass(lpHz, sr_); lpR_.copyFrom(lpL_); lastLp_ = lpHz; }
    double tSmp = std::clamp(delayMs * 0.001 * sr_, 2.0, static_cast<double>(bL_.size()) - 8.0);
    double fb = fbPct / 100.0; if (fb > 1.0) fb = 1.0 + (fb - 1.0) * 0.25;
    double mix = mixPct / 100.0, outG = std::pow(10.0, outDb / 20.0);
    int sz = static_cast<int>(bL_.size());
    for (int i = 0; i < count; ++i) {
        smoothSmp_ += (tSmp - smoothSmp_) * 0.004;
        lfo_ += 2.0 * kPi * (0.1 + (modRate / 6000.0) * 8.0) / sr_;
        double dL = smoothSmp_ + std::sin(lfo_) * (modDepth / 100.0) * 0.003 * sr_;
        double rd = wIdx_ - dL; while (rd < 0) rd += sz;
        int i0 = static_cast<int>(rd) % sz;
        double tapL = bL_[i0], tapR = bR_[i0];
        if (lofi) { if (lofiCnt_++ % 4 == 0) { lofiL_ = static_cast<int>(tapL * 128) / 128.0; lofiR_ = static_cast<int>(tapR * 128) / 128.0; } tapL = lofiL_; tapR = lofiR_; }
        if (analogMode > 0) { double k = 1.0 + analogMode * 0.18; tapL = std::tanh(tapL * k) / k; tapR = std::tanh(tapR * k) / k; }
        tapL = lpL_.process(hpL_.process(tapL)); tapR = lpR_.process(hpR_.process(tapR));
        if (stereoMode == 1) { bL_[wIdx_] = static_cast<float>((l[i] + r[i]) * 0.5 + tapR * fb); bR_[wIdx_] = static_cast<float>(tapL * fb); }
        else { bL_[wIdx_] = static_cast<float>(l[i] + tapL * fb); bR_[wIdx_] = static_cast<float>(r[i] + tapR * fb); }
        wIdx_ = (wIdx_ + 1) % sz;
        l[i] = static_cast<float>((l[i] * (1.0 - mix * 0.35) + tapL * mix) * outG);
        r[i] = static_cast<float>((r[i] * (1.0 - mix * 0.35) + tapR * mix) * outG);
    }
}

// 7. Master Level
MasterLevelDsp::MasterLevelDsp(double sr) : sr_(sr) {
    laL_.assign(static_cast<size_t>(sr_ * 0.0059), 0.0f); laR_.assign(laL_.size(), 0.0f);
    kShL_.setHighShelf(1681.97, 4.0, sr_, 0.7071); kShR_.copyFrom(kShL_);
    kHpL_.setHighPass(38.14, sr_, 0.5003); kHpR_.copyFrom(kHpL_);
}
float MasterLevelDsp::processBlock(float* l, float* r, int count, float inTrimDb, float gainAppliedDb,
                                   float ceilingDbtp, float edgeRoundPct, int ditherBits, int, bool bypass) {
    if (bypass) return 0.0f;
    double gIn = std::pow(10.0, (inTrimDb + gainAppliedDb) / 20.0);
    double ceil = std::pow(10.0, ceilingDbtp / 20.0);
    double rnd = edgeRoundPct / 100.0, knee = ceil * (1.0 - rnd * 0.28);
    double rel = std::exp(-1.0 / ((0.065 + rnd * 0.08) * sr_)), minG = 1.0;
    int sz = static_cast<int>(laL_.size());
    for (int i = 0; i < count; ++i) {
        double xl = l[i] * gIn, xr = r[i] * gIn;
        laL_[laIdx_] = static_cast<float>(xl); laR_[laIdx_] = static_cast<float>(xr);
        double dl = laL_[(laIdx_ + 1) % sz], dr = laR_[(laIdx_ + 1) % sz];
        laIdx_ = (laIdx_ + 1) % sz;
        double pk = std::max({std::abs(xl), std::abs(xr), std::abs(prevL_), std::abs(prevR_)});
        prevL_ = xl; prevR_ = xr;
        double des = pk > ceil ? ceil / pk : (rnd > 0.01 && pk > knee ? (knee + (ceil - knee) * std::tanh(1.45 * (pk - knee) / (ceil - knee)) / std::tanh(1.45)) / pk : 1.0);
        limG_ = des < limG_ ? limG_ * 0.25 + des * 0.75 : rel * limG_ + (1.0 - rel) * des;
        minG = std::min(minG, limG_);
        double ol = std::clamp(dl * limG_, -ceil, ceil), orr = std::clamp(dr * limG_, -ceil, ceil);
        if (ditherBits == 16 || ditherBits == 24) {
            double lsb = ditherBits == 16 ? 1.0 / 32768.0 : 1.0 / 8388608.0;
            rng_ = rng_ * 1103515245u + 12345u;
            double d = (((rng_ >> 16) & 0x7FFF) / 32768.0 - 0.5) * lsb;
            ol = std::round((ol + d - errL_ * 0.5) / lsb) * lsb; errL_ = ol - dl * limG_;
            orr = std::round((orr + d - errR_ * 0.5) / lsb) * lsb; errR_ = orr - dr * limG_;
        }
        l[i] = static_cast<float>(std::clamp(ol, -ceil, ceil));
        r[i] = static_cast<float>(std::clamp(orr, -ceil, ceil));
    }
    return static_cast<float>(20.0 * std::log10(std::max(minG, 1e-3)));
}

} // namespace kobir_v2
