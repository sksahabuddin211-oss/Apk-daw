#include "kobir_v2_dsp.h"
#include <algorithm>
#include <cstring>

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
    const double safeHp = clampd(hpHz, 2000.0, 18000.0);
    const double safeLp = clampd(lpHz, safeHp + 400.0, std::max(safeHp + 400.0, sr_ * 0.46));
    if (std::fabs(safeHp - lastHp_) > 15.0) {
        scHpL_.setHighPass(safeHp, sr_, 0.85); scHpR_.copyFrom(scHpL_);
        splitHpL_.setHighPass(safeHp, sr_, 0.7071); splitHpR_.copyFrom(splitHpL_);
        lastHp_ = safeHp;
    }
    if (std::fabs(safeLp - lastLp_) > 15.0) {
        scLpL_.setLowPass(safeLp, sr_, 0.85); scLpR_.copyFrom(scLpL_);
        lastLp_ = safeLp;
    }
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
    const int laSmp = std::clamp(static_cast<int>(clampd(lookaheadMs, 0.0, 15.0) * 0.001 * sr_), 0, laSz - 2);
    const double att = std::exp(-1.0 / ((singleVocal ? 0.0012 : 0.0022) * sr_));
    const double rel = std::exp(-1.0 / ((singleVocal ? 0.042 : 0.070) * sr_));
    const double rmsC = std::exp(-1.0 / (0.018 * sr_));
    const double grSm = std::exp(-1.0 / (0.0022 * sr_));
    const double ovsBoost = oversampling >= 4 ? 1.06 : (oversampling >= 2 ? 1.03 : 1.0);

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

        double procL = dryL, procR = dryR;
        if (channelMode == 1) { // MID
            double m = 0.5 * (dryL + dryR); procL = m; procR = m;
        } else if (channelMode == 2) { // SIDE
            double s = 0.5 * (dryL - dryR); procL = s; procR = -s;
        }

        laL_[laIdx_] = static_cast<float>(dryL);
        laR_[laIdx_] = static_cast<float>(dryR);
        int rd = laIdx_ - laSmp;
        if (rd < 0) rd += laSz;
        const double delL = laL_[rd], delR = laR_[rd];
        if (++laIdx_ >= laSz) laIdx_ = 0;

        const double detL = scLpL_.process(scHpL_.process(procL));
        const double detR = scLpR_.process(scHpR_.process(procR));

        if (audition) {
            const float al = clampf(static_cast<float>(detL * smoothOutG_), -1.2f, 1.2f);
            const float ar = clampf(static_cast<float>(detR * smoothOutG_), -1.2f, 1.2f);
            l[i] = al; r[i] = ar;
            const float op = std::max(std::fabs(al), std::fabs(ar));
            if (op > outPk) outPk = op;
            continue;
        }

        const double aL = std::fabs(detL) * ovsBoost;
        const double aR = std::fabs(detR) * ovsBoost;
        envL_ = flushDenorm(aL > envL_ ? att * envL_ + (1.0 - att) * aL : rel * envL_ + (1.0 - rel) * aL);
        envR_ = flushDenorm(aR > envR_ ? att * envR_ + (1.0 - att) * aR : rel * envR_ + (1.0 - rel) * aR);

        double biasL = 1.0, biasR = 1.0;
        if (singleVocal) {
            rmsL_ = flushDenorm(rmsC * rmsL_ + (1.0 - rmsC) * (procL * procL));
            rmsR_ = flushDenorm(rmsC * rmsR_ + (1.0 - rmsC) * (procR * procR));
            biasL = clampd(envL_ / (std::sqrt(rmsL_ + 1e-12) + 0.015), 0.65, 1.65);
            biasR = clampd(envR_ / (std::sqrt(rmsR_ + 1e-12) + 0.015), 0.65, 1.65);
        }
        const double effL = envL_ * biasL, effR = envR_ * biasR;
        const double mx = std::max(effL, effR);
        const double dL = effL * (1.0 - safeLink) + mx * safeLink;
        const double dR = effR * (1.0 - safeLink) + mx * safeLink;
        const double rGL = (dL > th && dL > 1e-6) ? clampd(th / dL, minG, 1.0) : 1.0;
        const double rGR = (dR > th && dR > 1e-6) ? clampd(th / dR, minG, 1.0) : 1.0;
        smoothGrL_ = grSm * smoothGrL_ + (1.0 - grSm) * rGL;
        smoothGrR_ = grSm * smoothGrR_ + (1.0 - grSm) * rGR;
        worstGr = std::min(worstGr, std::min(smoothGrL_, smoothGrR_));

        double wetL, wetR;
        if (splitBand) {
            double hL = splitHpL_.process(delL), hR = splitHpR_.process(delR);
            wetL = ((delL - hL) + hL * smoothGrL_) * smoothOutG_;
            wetR = ((delR - hR) + hR * smoothGrR_) * smoothOutG_;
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
// 2. KOBIR CLARITY AI (256-pt sqrt-Hann COLA STFT)
// ============================================================
ClarityAiDsp::ClarityAiDsp(double sr) {
    for (int i = 0; i < kFft; ++i) {
        win_[i] = std::sin(static_cast<float>(kPi) * (i + 0.5f) / static_cast<float>(kFft));
    }
    for (int i = 0; i < kFft / 2; ++i) {
        const double ang = -2.0 * kPi * i / kFft;
        twCos_[i] = static_cast<float>(std::cos(ang));
        twSin_[i] = static_cast<float>(std::sin(ang));
    }
    setSampleRate(sr);
    reset();
}

void ClarityAiDsp::setSampleRate(double sr) noexcept {
    sr_ = clampd(sr, 22050.0, 192000.0);
    for (int k = 0; k < kBins; ++k) {
        const float hz = static_cast<float>(k * sr_ / kFft);
        // Vocal formant spectral priors matching Broad / Deep / ECO profiles
        const float broad = (hz < 70.0f) ? 0.35f : (hz < 4200.0f ? 1.0f : (hz < 9000.0f ? 0.85f : 0.55f));
        const float deep  = (hz < 90.0f) ? 0.25f : (hz < 3800.0f ? 1.05f : (hz < 7800.0f ? 0.72f : 0.42f));
        const float eco   = (hz < 80.0f) ? 0.45f : (hz < 4800.0f ? 0.98f : 0.68f);
        wBroad_[k] = broad;
        wDeep_[k] = deep;
        wEco_[k] = eco;
    }
}

void ClarityAiDsp::reset() noexcept {
    std::memset(&chL_, 0, sizeof(chL_));
    std::memset(&chR_, 0, sizeof(chR_));
    std::memset(dryDelayL_, 0, sizeof(dryDelayL_));
    std::memset(dryDelayR_, 0, sizeof(dryDelayR_));
    for (int k = 0; k < kBins; ++k) {
        chL_.noiseFloor[k] = chR_.noiseFloor[k] = 0.05f;
        chL_.prevGain[k] = chR_.prevGain[k] = 1.0f;
    }
    dryDelayIdx_ = 0;
    bootstrapHops_ = 0;
    hopPos_ = 0;
    smoothBypass_ = 0.0f;
    vadActive_ = false;
    aiActivity_ = 0.0f;
}

void ClarityAiDsp::fftInPlace(float* re, float* im, bool inverse) const noexcept {
    int j = 0;
    for (int i = 0; i < kFft; ++i) {
        if (i < j) { std::swap(re[i], re[j]); std::swap(im[i], im[j]); }
        int m = kFft >> 1;
        while (m >= 1 && j >= m) { j -= m; m >>= 1; }
        j += m;
    }
    const float sign = inverse ? -1.0f : 1.0f;
    for (int size = 2; size <= kFft; size <<= 1) {
        const int half = size >> 1;
        const int step = kFft / size;
        for (int i = 0; i < kFft; i += size) {
            for (int k = 0; k < half; ++k) {
                const int tw = k * step;
                const float wr = twCos_[tw];
                const float wi = twSin_[tw] * sign;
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
    if (inverse) {
        constexpr float invN = 1.0f / static_cast<float>(kFft);
        for (int i = 0; i < kFft; ++i) { re[i] *= invN; im[i] *= invN; }
    }
}

void ClarityAiDsp::analyzeAndMask(Ch& ch, float amount, int model, const float* sharedMask) noexcept {
    for (int i = 0; i < kFft; ++i) {
        ch.re[i] = ch.inRing[i] * win_[i];
        ch.im[i] = 0.0f;
    }
    fftInPlace(ch.re, ch.im, false);

    const float* weights = (model == 1) ? wDeep_ : (model == 2 ? wEco_ : wBroad_);
    const float noiseAggr = (model == 1) ? (2.2f + amount * 2.2f) : (model == 2 ? (1.4f + amount * 1.4f) : (1.7f + amount * 1.8f));
    const float floorGain = (model == 1) ? 0.02f : (model == 2 ? 0.10f : 0.05f);
    const float smoothAlpha = (model == 1) ? 0.68f : 0.62f;

    float totalE = 1e-6f, speechE = 0.0f, avgSupp = 0.0f;
    const bool isBoot = bootstrapHops_ < 6;

    for (int k = 0; k < kBins; ++k) {
        const float mag = std::sqrt(ch.re[k] * ch.re[k] + ch.im[k] * ch.im[k]);
        ch.mag[k] = mag;
        totalE += mag;

        float nf = ch.noiseFloor[k];
        if (isBoot && mag > 1e-4f) {
            // Fast initial noise floor lock within ~16ms so Clarity AI responds immediately
            nf = nf * 0.55f + std::min(mag * 0.55f, 8.0f) * 0.45f;
        } else if (mag < nf) {
            nf = nf * 0.65f + mag * 0.35f;
        } else if (mag < nf * 2.6f) {
            nf = nf * 0.980f + mag * 0.020f;
        } else {
            nf = nf * 0.9985f + mag * 0.0015f;
        }
        ch.noiseFloor[k] = clampf(nf, 0.001f, 64.0f);

        float g;
        if (sharedMask) {
            g = sharedMask[k];
        } else {
            const float snr = clampf(mag / (ch.noiseFloor[k] * noiseAggr + 1e-4f), 0.0f, 16.0f);
            const float x = (snr * weights[k] - 1.25f) * 2.6f + ch.hidden[k] * 0.60f - 0.10f;
            const float h = 1.0f / (1.0f + std::exp(-clampf(x, -16.0f, 16.0f)));
            ch.hidden[k] = h;
            const float target = clampf(floorGain + (1.0f - floorGain) * h, floorGain, 1.0f);
            const float blended = 1.0f - amount * (1.0f - target);
            g = clampf(ch.prevGain[k] * smoothAlpha + blended * (1.0f - smoothAlpha), floorGain, 1.0f);
            ch.prevGain[k] = g;
        }
        if (k >= 2 && k <= 48) speechE += mag * g;
        avgSupp += (1.0f - g);

        ch.re[k] *= g;
        ch.im[k] *= g;
        ch.outMag[k] = mag * g;
        if (k >= 1 && k < kFft / 2) {
            const int mirror = kFft - k;
            ch.re[mirror] *= g;
            ch.im[mirror] *= g;
        }
    }
    vadActive_ = (speechE / totalE) > 0.35f && totalE > 0.25f;
    aiActivity_ = clampf(avgSupp / static_cast<float>(kBins), 0.0f, 1.0f);

    fftInPlace(ch.re, ch.im, true);
    for (int i = 0; i < kFft; ++i) ch.outRing[i] += ch.re[i] * win_[i];
}

float ClarityAiDsp::processBlock(float* l, float* r, int count, float amount, int model,
                                 bool doubleMode, float width, bool auditionOrig,
                                 bool bypass, float* outTel) {
    const float targetBypass = (bypass || amount <= 0.002f) ? 0.0f : 1.0f;
    if (targetBypass == 0.0f && smoothBypass_ < 0.001f) {
        smoothBypass_ = 0.0f;
        aiActivity_ = 0.0f;
        if (outTel) { outTel[0] = -60.0f; outTel[1] = -60.0f; outTel[2] = -60.0f; outTel[3] = 0.0f; outTel[4] = 0.0f; }
        return 0.0f;
    }
    const float targetAmt = clampf(amount, 0.0f, 1.0f);
    const float safeW = clampf(width, 0.0f, 1.0f);
    float inPk = 0.0f, outPk = 0.0f, remPk = 0.0f;

    for (int i = 0; i < count; ++i) {
        const float rawL = std::isfinite(l[i]) ? l[i] : 0.0f;
        const float rawR = std::isfinite(r[i]) ? r[i] : 0.0f;
        const float ip = std::max(std::fabs(rawL), std::fabs(rawR));
        if (ip > inPk) inPk = ip;

        // Read latency-aligned dry sample (exact 256-sample STFT delay) BEFORE overwriting
        const float alignedDryL = dryDelayL_[dryDelayIdx_];
        const float alignedDryR = dryDelayR_[dryDelayIdx_];
        dryDelayL_[dryDelayIdx_] = rawL;
        dryDelayR_[dryDelayIdx_] = rawR;
        if (++dryDelayIdx_ >= kFft) dryDelayIdx_ = 0;

        // Feed incoming sample into upper hop of analysis ring; read completed COLA wet sample
        chL_.inRing[kHop + hopPos_] = rawL;
        chR_.inRing[kHop + hopPos_] = rawR;
        float wetL = chL_.outRing[hopPos_];
        float wetR = chR_.outRing[hopPos_];

        smoothAmt_ += (targetAmt - smoothAmt_) * 0.004f;
        smoothBypass_ += (targetBypass - smoothBypass_) * 0.006f;

        if (++hopPos_ >= kHop) {
            // Shift output ring FIRST so analyzeAndMask finishes summing the two halves EXACTLY (COLA == 1.0!)
            std::memmove(chL_.outRing, chL_.outRing + kHop, kHop * sizeof(float));
            std::memmove(chR_.outRing, chR_.outRing + kHop, kHop * sizeof(float));
            std::memset(chL_.outRing + kHop, 0, kHop * sizeof(float));
            std::memset(chR_.outRing + kHop, 0, kHop * sizeof(float));
            analyzeAndMask(chL_, smoothAmt_, model, nullptr);
            analyzeAndMask(chR_, smoothAmt_, model, doubleMode ? nullptr : chL_.prevGain);
            if (bootstrapHops_ < 16) bootstrapHops_++;
            std::memmove(chL_.inRing, chL_.inRing + kHop, kHop * sizeof(float));
            std::memmove(chR_.inRing, chR_.inRing + kHop, kHop * sizeof(float));
            hopPos_ = 0;
        }

        const float mid = (wetL + wetR) * 0.5f;
        const float side = (wetL - wetR) * 0.5f * safeW;
        wetL = mid + side;
        wetR = mid - side;

        const float rm = std::max(std::fabs(alignedDryL - wetL), std::fabs(alignedDryR - wetR));
        if (rm > remPk) remPk = rm;

        const float bm = auditionOrig ? 0.0f : smoothBypass_;
        float oL = alignedDryL * (1.0f - bm) + wetL * bm;
        float oR = alignedDryR * (1.0f - bm) + wetR * bm;
        // Transparent soft-clip guard prevents digital overs during heavy transients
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
        outTel[3] = vadActive_ ? 1.0f : 0.0f;
        outTel[4] = aiActivity_;
    }
    return -smoothAmt_ * aiActivity_ * 12.0f;
}

// ============================================================
// 3. KOBIR TUBE-CL1B
// ============================================================
TubeCl1bDsp::TubeCl1bDsp(double sr) { setSampleRate(sr); }
void TubeCl1bDsp::setSampleRate(double sr) noexcept {
    sr_ = clampd(sr, 22050.0, 192000.0);
    lastScHp_ = -1.0;
}
float TubeCl1bDsp::processBlock(float* l, float* r, int count,
                                float inGainDb, float makeupGainDb, float outGainDb, float ratio,
                                float threshDb, float attMs, float relSec, int arMode,
                                float scHpHz, bool scListen, bool midSide, float link, float mix,
                                float drive, float even, float odd, float analogNoise,
                                bool satBypass, bool bypass, float* outTel) {
    const double targetBypass = bypass ? 0.0 : 1.0;
    if (targetBypass == 0.0 && smoothBypass_ < 0.001) {
        smoothBypass_ = 0.0; vuCompDb_ = 0.0f;
        if (outTel) { outTel[0] = vuInDb_; outTel[1] = 0.0f; outTel[2] = vuOutDb_; outTel[3] = 0.0f; }
        return 0.0f;
    }
    const double safeSc = clampd(scHpHz, 20.0, 400.0);
    if (std::fabs(safeSc - lastScHp_) > 3.0) {
        scHpL_.setHighPass(safeSc, sr_, 0.7071); scHpR_.copyFrom(scHpL_);
        lastScHp_ = safeSc;
    }
    const double inG = dbToLin(clampd(inGainDb, -24.0, 24.0));
    const double targetMakeup = dbToLin(clampd(makeupGainDb, 0.0, 30.0) + clampd(outGainDb, -24.0, 24.0));
    const double safeRatio = clampd(ratio, 2.0, 10.0);
    const double safeThresh = clampd(threshDb, -40.0, 20.0);
    const double safeLink = clampd(link, 0.0, 1.0);
    const double targetMix = clampd(mix, 0.0, 1.0);
    if (!init_) { smoothMakeup_ = targetMakeup; smoothMix_ = targetMix; smoothBypass_ = targetBypass; init_ = true; }

    const double attS = arMode == 0 ? 0.001 : (arMode == 2 ? clampd(attMs, 0.5, 300.0) * 0.001 : 0.0015);
    const double relS = arMode == 0 ? 0.050 : clampd(relSec, 0.05, 10.0);
    const double attC = std::exp(-1.0 / (attS * sr_));
    const double relF = std::exp(-1.0 / (0.055 * sr_));
    const double relS_c = std::exp(-1.0 / (relS * sr_));
    const double smC = std::exp(-1.0 / (0.0022 * sr_));
    const double slope = 1.0 - 1.0 / safeRatio;
    constexpr double kneeDb = 7.5, halfKnee = 3.75, invTwoKnee = 1.0 / 15.0;

    float inPk = 0.0f, outPk = 0.0f;
    double worstGr = 0.0;
    const bool doSat = !satBypass && drive > 0.01f;
    const double drvG = 1.0 + drive * 2.2;
    const double drvNorm = 1.0 / (1.0 + drive * 0.55);
    const double oddM = 1.0 + odd * 0.65;
    const double noiseAmp = analogNoise > 0.005f ? analogNoise * 0.0018 : 0.0;

    for (int i = 0; i < count; ++i) {
        const double rawL = l[i] * inG, rawR = r[i] * inG;
        const float ip = static_cast<float>(std::max(std::fabs(rawL), std::fabs(rawR)));
        if (ip > inPk) inPk = ip;

        const double scL = safeSc > 25.0 ? scHpL_.process(rawL) : rawL;
        const double scR = safeSc > 25.0 ? scHpR_.process(rawR) : rawR;
        if (scListen) {
            l[i] = clampf(static_cast<float>(scL), -1.2f, 1.2f);
            r[i] = clampf(static_cast<float>(scR), -1.2f, 1.2f);
            continue;
        }
        const double detL = midSide ? std::fabs(0.5 * (scL + scR)) : std::fabs(scL);
        const double detR = midSide ? std::fabs(0.5 * (scL - scR)) : std::fabs(scR);
        fastL_ = flushDenorm(detL > fastL_ ? attC * fastL_ + (1.0 - attC) * detL : relF * fastL_ + (1.0 - relF) * detL);
        slowL_ = flushDenorm(detL > slowL_ ? attC * slowL_ + (1.0 - attC) * detL : relS_c * slowL_ + (1.0 - relS_c) * detL);
        fastR_ = flushDenorm(detR > fastR_ ? attC * fastR_ + (1.0 - attC) * detR : relF * fastR_ + (1.0 - relF) * detR);
        slowR_ = flushDenorm(detR > slowR_ ? attC * slowR_ + (1.0 - attC) * detR : relS_c * slowR_ + (1.0 - relS_c) * detR);

        if ((i & 7) == 0) {
            const double bL = arMode == 1 ? fastL_ * 0.55 + slowL_ * 0.45 : slowL_;
            const double bR = arMode == 1 ? fastR_ * 0.55 + slowR_ * 0.45 : slowR_;
            const double mx = std::max(bL, bR);
            const double eL = bL * (1.0 - safeLink) + mx * safeLink;
            const double eR = bR * (1.0 - safeLink) + mx * safeLink;
            const double overL = linToDbD(eL) - safeThresh;
            const double overR = linToDbD(eR) - safeThresh;
            const double grL = overL <= -halfKnee ? 0.0 : (overL < halfKnee ? -((overL + halfKnee) * (overL + halfKnee) * invTwoKnee) * slope : -overL * slope);
            const double grR = overR <= -halfKnee ? 0.0 : (overR < halfKnee ? -((overR + halfKnee) * (overR + halfKnee) * invTwoKnee) * slope : -overR * slope);
            worstGr = std::min(worstGr, std::min(grL, grR));
            targetGL_ = dbToLin(grL);
            targetGR_ = dbToLin(grR);
        }

        smoothGL_ = smC * smoothGL_ + (1.0 - smC) * targetGL_;
        smoothGR_ = smC * smoothGR_ + (1.0 - smC) * targetGR_;
        smoothMakeup_ += (targetMakeup - smoothMakeup_) * 0.003;
        smoothMix_ += (targetMix - smoothMix_) * 0.003;
        smoothBypass_ += (targetBypass - smoothBypass_) * 0.005;

        double wetL = rawL * smoothGL_ * smoothMakeup_;
        double wetR = rawR * smoothGR_ * smoothMakeup_;
        if (doSat) {
            double uL = wetL * drvG, uR = wetR * drvG;
            wetL = clampd(fastTanh((uL + even * 0.24 * uL * uL - even * 0.06) * oddM) * drvNorm, -1.4, 1.4);
            wetR = clampd(fastTanh((uR + even * 0.24 * uR * uR - even * 0.06) * oddM) * drvNorm, -1.4, 1.4);
        }
        if (noiseAmp > 0.0) {
            rng_ = rng_ * 1103515245u + 12345u;
            wetL += (((rng_ >> 16) & 0x7FFFu) / 16384.0 - 1.0) * noiseAmp;
            rng_ = rng_ * 1103515245u + 12345u;
            wetR += (((rng_ >> 16) & 0x7FFFu) / 16384.0 - 1.0) * noiseAmp;
        }
        const double bm = smoothMix_ * smoothBypass_;
        const double oL = rawL * (1.0 - bm) + wetL * bm;
        const double oR = rawR * (1.0 - bm) + wetR * bm;
        const float fL = std::isfinite(oL) ? clampf(static_cast<float>(oL), -1.2f, 1.2f) : 0.0f;
        const float fR = std::isfinite(oR) ? clampf(static_cast<float>(oR), -1.2f, 1.2f) : 0.0f;
        l[i] = fL; r[i] = fR;
        const float op = std::max(std::fabs(fL), std::fabs(fR));
        if (op > outPk) outPk = op;
    }

    const float inDb = clampf(linToDbF(inPk), -40.0f, 6.0f);
    const float outDb = clampf(linToDbF(outPk), -40.0f, 6.0f);
    vuInDb_ = vuInDb_ * 0.65f + inDb * 0.35f;
    vuOutDb_ = vuOutDb_ * 0.65f + outDb * 0.35f;
    vuCompDb_ = vuCompDb_ * 0.62f + clampf(static_cast<float>(worstGr), -20.0f, 0.0f) * 0.38f;
    if (outTel) {
        outTel[0] = vuInDb_;
        outTel[1] = vuCompDb_;
        outTel[2] = vuOutDb_;
        outTel[3] = outPk >= 0.96f ? 1.0f : 0.0f;
    }
    return std::min(0.0f, static_cast<float>(worstGr));
}

// ============================================================
// 4. KOBIR FRESH AIR
// ============================================================
FreshAirDsp::FreshAirDsp(double sr) { setSampleRate(sr); }
void FreshAirDsp::setSampleRate(double sr) noexcept {
    sr_ = clampd(sr, 22050.0, 192000.0);
    filtersReady_ = false;
}
void FreshAirDsp::processBlock(float* l, float* r, int count,
                               float inGainDb, float midAir, float highAir, float trimDb,
                               bool harmOn, float harmAmt, bool midSide, float mix,
                               bool bypass, float* outTel) {
    const double targetBypass = bypass ? 0.0 : 1.0;
    if (targetBypass == 0.0 && smoothBypass_ < 0.001) {
        smoothBypass_ = 0.0;
        if (outTel) { outTel[0] = -60.0f; outTel[1] = -60.0f; outTel[2] = peakHoldDb_; outTel[3] = 0.0f; outTel[4] = 0.0f; }
        return;
    }
    if (!filtersReady_) {
        mHpL_.setHighPass(1800.0, sr_, 0.7071); mHpR_.copyFrom(mHpL_);
        mPkL_.setPeaking(3400.0, 6.0, 0.85, sr_); mPkR_.copyFrom(mPkL_);
        hHpL_.setHighPass(6800.0, sr_, 0.7071); hHpR_.copyFrom(hHpL_);
        hShL_.setHighShelf(11500.0, 7.5, sr_, 0.8); hShR_.copyFrom(hShL_);
        filtersReady_ = true;
    }
    const double inG = dbToLin(clampd(inGainDb, -12.0, 12.0));
    const double targetTrim = dbToLin(clampd(trimDb, -24.0, 12.0));
    const double targetMid = (clampd(midAir, 0.0, 100.0) / 100.0) * 1.15;
    const double targetHigh = (clampd(highAir, 0.0, 100.0) / 100.0) * 1.25;
    const double targetMix = clampd(mix, 0.0, 1.0);
    if (!init_) { smoothMid_ = targetMid; smoothHigh_ = targetHigh; smoothTrim_ = targetTrim; smoothMix_ = targetMix; smoothBypass_ = targetBypass; init_ = true; }
    const bool doHarm = harmOn && harmAmt > 0.01f;
    const double hDrv = clampd(harmAmt, 0.0, 1.0) * 0.45;
    const double att = std::exp(-1.0 / (0.0022 * sr_));
    const double rel = std::exp(-1.0 / (0.048 * sr_));

    float pk = 0.0f;
    double sumSq = 0.0;
    for (int i = 0; i < count; ++i) {
        smoothMid_ += (targetMid - smoothMid_) * 0.003;
        smoothHigh_ += (targetHigh - smoothHigh_) * 0.003;
        smoothTrim_ += (targetTrim - smoothTrim_) * 0.003;
        smoothMix_ += (targetMix - smoothMix_) * 0.003;
        smoothBypass_ += (targetBypass - smoothBypass_) * 0.005;

        const double dryL = l[i] * inG, dryR = r[i] * inG;
        const double srcL = midSide ? 0.5 * (dryL + dryR) : dryL;
        const double srcR = midSide ? srcL : dryR;

        const double mL = mPkL_.process(mHpL_.process(srcL)), mR = mPkR_.process(mHpR_.process(srcR));
        const double mPk = std::max(std::fabs(mL), std::fabs(mR));
        mEnv_ = flushDenorm(mPk > mEnv_ ? att * mEnv_ + (1.0 - att) * mPk : rel * mEnv_ + (1.0 - rel) * mPk);
        const double mDyn = mEnv_ > 0.14 ? clampd(0.14 / mEnv_, 0.45, 1.0) : 1.0;

        const double hL = hShL_.process(hHpL_.process(srcL)), hR = hShR_.process(hHpR_.process(srcR));
        const double hPk = std::max(std::fabs(hL), std::fabs(hR));
        hEnv_ = flushDenorm(hPk > hEnv_ ? att * hEnv_ + (1.0 - att) * hPk : rel * hEnv_ + (1.0 - rel) * hPk);
        const double hDyn = hEnv_ > 0.10 ? clampd(0.10 / hEnv_, 0.40, 1.0) : 1.0;

        double addL = mL * mDyn * smoothMid_ + hL * hDyn * smoothHigh_;
        double addR = mR * mDyn * smoothMid_ + hR * hDyn * smoothHigh_;
        if (doHarm) {
            addL += fastTanh(addL * 2.2) * hDrv + 0.18 * hDrv * addL * addL;
            addR += fastTanh(addR * 2.2) * hDrv + 0.18 * hDrv * addR * addR;
        }
        const double bm = smoothMix_ * smoothBypass_;
        const double oL = dryL * (1.0 - bm) + (dryL + addL) * smoothTrim_ * bm;
        const double oR = dryR * (1.0 - bm) + (dryR + addR) * smoothTrim_ * bm;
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
    if (outTel) {
        outTel[0] = pDb;
        outTel[1] = rDb;
        outTel[2] = peakHoldDb_;
        outTel[3] = pk >= 0.99f ? 1.0f : 0.0f;
        outTel[4] = clampf(static_cast<float>(0.5 * (smoothMid_ + smoothHigh_)), 0.0f, 1.0f);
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
