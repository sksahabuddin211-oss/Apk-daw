#include "kobir_aaudio_engine.h"

#include <android/log.h>
#include <oboe/Oboe.h>
#include <algorithm>
#include <cstring>
#include <memory>

#define LOG_TAG "KobirOboe"
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, LOG_TAG, __VA_ARGS__)
#define LOGW(...) __android_log_print(ANDROID_LOG_WARN, LOG_TAG, __VA_ARGS__)

namespace kobir {

struct KobirAAudioEngine::Impl final
    : public oboe::AudioStreamDataCallback,
      public oboe::AudioStreamErrorCallback {

    explicit Impl(KobirAAudioEngine& owner) : engine(owner) {}

    KobirAAudioEngine& engine;
    std::shared_ptr<oboe::AudioStream> stream;
    std::unique_ptr<oboe::LatencyTuner> tuner;
    std::atomic<oboe::LatencyTuner*> activeTuner{nullptr};

    oboe::DataCallbackResult onAudioReady(
        oboe::AudioStream* /*oboeStream*/,
        void* audioData,
        int32_t numFrames
    ) override {
        engine.onAudioData(audioData, numFrames);
        // Adapt hardware buffer size automatically on XRuns (safe on RT thread per Oboe contract)
        oboe::LatencyTuner* t = activeTuner.load(std::memory_order_acquire);
        if (t) {
            t->tune();
        }
        return oboe::DataCallbackResult::Continue;
    }

    bool onError(oboe::AudioStream* /*oboeStream*/, oboe::Result error) override {
        LOGW("Oboe stream error: %s", oboe::convertToText(error));
        return false; // Let Oboe close the stream and trigger onErrorAfterClose
    }

    void onErrorAfterClose(oboe::AudioStream* /*oboeStream*/, oboe::Result error) override {
        LOGW("Oboe stream closed after error: %s", oboe::convertToText(error));
        if (error == oboe::Result::ErrorDisconnected) {
            engine.onStreamDisconnected();
        }
    }
};

bool KobirAAudioEngine::isAAudioSupported() noexcept {
    // Oboe automatically uses AAudio on API 27+ (Android 13+) and OpenSL ES on older versions
    return true;
}

KobirAAudioEngine::KobirAAudioEngine()
    : mImpl(new Impl(*this)) {
    mDcBlocker.setSampleRate(48000.0f);
}

KobirAAudioEngine::~KobirAAudioEngine() {
    stop();
    delete mImpl;
    mImpl = nullptr;
}

bool KobirAAudioEngine::start(int32_t sampleRate, int32_t latencyMode) {
    mTargetSampleRate.store(sampleRate > 0 ? sampleRate : 48000, std::memory_order_relaxed);
    mTargetLatencyMode.store(latencyMode, std::memory_order_relaxed);
    mUserStopped.store(false, std::memory_order_release);
    return openOboeStream(mTargetSampleRate.load(std::memory_order_relaxed), latencyMode);
}

bool KobirAAudioEngine::openOboeStream(int32_t sampleRate, int32_t latencyMode) {
    // Close any prior stream cleanly without holding mStreamMutex during close()
    closeOboeStream();
    if (!mImpl || mUserStopped.load(std::memory_order_acquire)) return false;

    const bool wantExclusive = (latencyMode == static_cast<int32_t>(LatencyMode::ZERO_LIVE) ||
                                latencyMode == static_cast<int32_t>(LatencyMode::ULTRA_LOW));
    const bool wantLowLatency = (latencyMode != static_cast<int32_t>(LatencyMode::SAFE));

    oboe::AudioStreamBuilder builder;
    builder.setDirection(oboe::Direction::Output)
           ->setAudioApi(oboe::AudioApi::Unspecified) // Prefers AAudio on Android 13, falls back to OpenSL ES
           ->setPerformanceMode(wantLowLatency ? oboe::PerformanceMode::LowLatency : oboe::PerformanceMode::None)
           ->setSharingMode(wantExclusive ? oboe::SharingMode::Exclusive : oboe::SharingMode::Shared)
           ->setFormat(oboe::AudioFormat::Float)
           ->setFormatConversionAllowed(true)
           ->setChannelCount(oboe::ChannelCount::Stereo)
           ->setSampleRate(sampleRate > 0 ? sampleRate : 48000)
           ->setSampleRateConversionQuality(oboe::SampleRateConversionQuality::Fastest)
           ->setUsage(oboe::Usage::Media)
           ->setContentType(oboe::ContentType::Music)
           ->setDataCallback(mImpl)
           ->setErrorCallback(mImpl);

    std::shared_ptr<oboe::AudioStream> stream;
    oboe::Result res = builder.openStream(stream);
    if (res != oboe::Result::OK || !stream) {
        LOGW("Oboe Exclusive/LowLatency open failed (%s), retrying Shared", oboe::convertToText(res));
        builder.setSharingMode(oboe::SharingMode::Shared);
        res = builder.openStream(stream);
    }
    if (res != oboe::Result::OK || !stream) {
        LOGW("Oboe LowLatency open failed (%s), retrying standard performance mode", oboe::convertToText(res));
        builder.setPerformanceMode(oboe::PerformanceMode::None);
        res = builder.openStream(stream);
    }
    if (res != oboe::Result::OK || !stream) {
        LOGW("Oboe openStream failed completely: %s", oboe::convertToText(res));
        return false;
    }

    const int32_t actualSr = stream->getSampleRate();
    const int32_t burst = std::max(64, stream->getFramesPerBurst());
    const int32_t capacity = stream->getBufferCapacityInFrames();

    const int32_t burstMult = [&]() {
        switch (static_cast<LatencyMode>(latencyMode)) {
            case LatencyMode::ZERO_LIVE: return 2;
            case LatencyMode::ULTRA_LOW: return 3;
            case LatencyMode::BALANCED:  return 3;
            case LatencyMode::SAFE:
            default:                     return 5;
        }
    }();
    const int32_t targetBuf = std::clamp(burst * burstMult, burst * 2, std::max(burst * 2, capacity));
    stream->setBufferSizeInFrames(targetBuf);

    mRing.reset();
    mDcBlocker.setSampleRate(static_cast<float>(actualSr > 0 ? actualSr : sampleRate));
    mDcBlocker.reset();
    mLastOutL = 0.0f;
    mLastOutR = 0.0f;
    mDeclickPending.store(true, std::memory_order_release);

    {
        std::lock_guard<std::mutex> lock(mStreamMutex);
        mImpl->stream = stream;
        mImpl->tuner = std::make_unique<oboe::LatencyTuner>(*stream);
        mImpl->activeTuner.store(mImpl->tuner.get(), std::memory_order_release);
    }

    mSampleRate.store(actualSr, std::memory_order_relaxed);
    mFramesPerBurst.store(burst, std::memory_order_relaxed);
    mBufferFrames.store(stream->getBufferSizeInFrames(), std::memory_order_relaxed);
    mIsExclusive.store(stream->getSharingMode() == oboe::SharingMode::Exclusive ? 1 : 0, std::memory_order_relaxed);
    mIsLowLatency.store(stream->getPerformanceMode() == oboe::PerformanceMode::LowLatency ? 1 : 0, std::memory_order_relaxed);
    mXRunCount.store(0, std::memory_order_relaxed);
    mRunning.store(true, std::memory_order_release);

    res = stream->requestStart();
    if (res != oboe::Result::OK) {
        LOGW("Oboe requestStart failed: %s", oboe::convertToText(res));
        mRunning.store(false, std::memory_order_release);
        closeOboeStream();
        return false;
    }

    LOGI("Oboe started: api=%s sr=%d burst=%d buf=%d excl=%d lowLat=%d",
         oboe::convertToText(stream->getAudioApi()),
         actualSr, burst, mBufferFrames.load(), mIsExclusive.load(), mIsLowLatency.load());
    return true;
}

void KobirAAudioEngine::stop() {
    mUserStopped.store(true, std::memory_order_release);
    mRunning.store(false, std::memory_order_release);
    closeOboeStream();
    mRing.reset();
}

void KobirAAudioEngine::closeOboeStream() noexcept {
    if (!mImpl) return;
    std::shared_ptr<oboe::AudioStream> toClose;
    std::unique_ptr<oboe::LatencyTuner> tunerToDrop;
    {
        std::lock_guard<std::mutex> lock(mStreamMutex);
        mImpl->activeTuner.store(nullptr, std::memory_order_release);
        toClose = std::move(mImpl->stream);
        tunerToDrop = std::move(mImpl->tuner);
    }
    if (toClose) {
        toClose->stop();
        toClose->close();
    }
    tunerToDrop.reset();
}

void KobirAAudioEngine::requestDeclick() noexcept {
    mDeclickPending.store(true, std::memory_order_release);
}

void KobirAAudioEngine::clearBuffer() noexcept {
    mRing.reset();
    mDeclickPending.store(true, std::memory_order_release);
}

uint32_t KobirAAudioEngine::writeStereoFloat(const float* interleavedStereo, uint32_t frames) noexcept {
    if (!mRunning.load(std::memory_order_acquire) || !interleavedStereo || frames == 0u) return 0u;
    return mRing.write(interleavedStereo, frames);
}

uint32_t KobirAAudioEngine::getBufferedFrames() const noexcept {
    return mRing.availableToRead();
}

uint32_t KobirAAudioEngine::getFreeFrames() const noexcept {
    return mRing.availableToWrite();
}

NativeEngineTelemetry KobirAAudioEngine::getTelemetry() const noexcept {
    NativeEngineTelemetry t{};
    t.active = mRunning.load(std::memory_order_acquire) ? 1 : 0;
    t.sampleRate = mSampleRate.load(std::memory_order_relaxed);
    t.framesPerBurst = mFramesPerBurst.load(std::memory_order_relaxed);
    t.bufferedFrames = static_cast<int32_t>(mRing.availableToRead());
    t.isExclusive = mIsExclusive.load(std::memory_order_relaxed);
    t.isLowLatency = mIsLowLatency.load(std::memory_order_relaxed);
    t.peakL = mPeakL.load(std::memory_order_relaxed);
    t.peakR = mPeakR.load(std::memory_order_relaxed);

    std::shared_ptr<oboe::AudioStream> s;
    if (mImpl && t.active) {
        std::lock_guard<std::mutex> lock(const_cast<std::mutex&>(mStreamMutex));
        s = mImpl->stream;
    }
    if (s) {
        t.bufferFrames = s->getBufferSizeInFrames();
        const auto xr = s->getXRunCount();
        t.xrunCount = xr ? xr.value() : mXRunCount.load(std::memory_order_relaxed);
    } else {
        t.bufferFrames = mBufferFrames.load(std::memory_order_relaxed);
        t.xrunCount = mXRunCount.load(std::memory_order_relaxed);
    }
    return t;
}

int32_t KobirAAudioEngine::onAudioData(void* audioData, int32_t numFrames) noexcept {
    enableFlushDenormalsToZero();
    if (!audioData || numFrames <= 0) return 0;

    auto* out = static_cast<float*>(audioData);
    const uint32_t req = static_cast<uint32_t>(numFrames);
    const uint32_t readFrames = mRing.read(out, req);

    // Smooth linear fade-to-zero on brief underrun + de-click ramp on recovery
    if (readFrames < req) {
        const float startL = (readFrames > 0u) ? out[(readFrames - 1u) * 2u] : mLastOutL;
        const float startR = (readFrames > 0u) ? out[(readFrames - 1u) * 2u + 1u] : mLastOutR;
        const uint32_t missing = req - readFrames;
        const uint32_t fadeLen = std::min(missing, 64u);
        const float invFade = 1.0f / static_cast<float>(fadeLen);
        for (uint32_t i = 0; i < fadeLen; ++i) {
            const float gain = 1.0f - (static_cast<float>(i + 1u) * invFade);
            out[(readFrames + i) * 2u] = startL * gain;
            out[(readFrames + i) * 2u + 1u] = startR * gain;
        }
        if (missing > fadeLen) {
            std::memset(out + (readFrames + fadeLen) * 2u, 0,
                        static_cast<size_t>(missing - fadeLen) * 2u * sizeof(float));
        }
        mDeclickPending.store(true, std::memory_order_release);
    }

    // Play/Seek/Underrun-recovery de-click fade-in ramp
    if (mDeclickPending.exchange(false, std::memory_order_acq_rel)) {
        const uint32_t fadeLen = std::min(req, 128u);
        for (uint32_t i = 0; i < fadeLen; ++i) {
            const float ramp = static_cast<float>(i) / static_cast<float>(fadeLen);
            out[i * 2u] *= ramp;
            out[i * 2u + 1u] *= ramp;
        }
    }

    // Native C++ DC-block + transparent soft-knee safety limiter + peak tracking
    float pkL = 0.0f;
    float pkR = 0.0f;
    processMasterSafetyBlock(out, numFrames, mDcBlocker, &pkL, &pkR);
    mLastOutL = out[(req - 1u) * 2u];
    mLastOutR = out[(req - 1u) * 2u + 1u];
    mPeakL.store(pkL, std::memory_order_relaxed);
    mPeakR.store(pkR, std::memory_order_relaxed);
    return 0;
}

void KobirAAudioEngine::onStreamDisconnected() noexcept {
    mRunning.store(false, std::memory_order_release);
    if (!mUserStopped.load(std::memory_order_acquire)) {
        LOGI("Audio route disconnected; auto-reopening Oboe stream...");
        openOboeStream(
            mTargetSampleRate.load(std::memory_order_relaxed),
            mTargetLatencyMode.load(std::memory_order_relaxed)
        );
    }
}

} // namespace kobir
