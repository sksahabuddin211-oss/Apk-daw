#include "kobir_aaudio_engine.h"

#include <android/log.h>
#include <dlfcn.h>
#include <algorithm>
#include <cstring>

#define LOG_TAG "KobirAAudio"
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, LOG_TAG, __VA_ARGS__)
#define LOGW(...) __android_log_print(ANDROID_LOG_WARN, LOG_TAG, __VA_ARGS__)

namespace kobir {

namespace {

// Minimal AAudio ABI definitions so we never depend on API-26 link-time symbols (minSdk 24 safe!)
using AAudioStream = void;
using AAudioStreamBuilder = void;
using aaudio_result_t = int32_t;
using aaudio_data_callback_result_t = int32_t;

constexpr aaudio_result_t kAAudioOk = 0;
constexpr aaudio_data_callback_result_t kCallbackContinue = 0;
constexpr int32_t kFormatPcmFloat = 2;
constexpr int32_t kSharingExclusive = 0;
constexpr int32_t kSharingShared = 1;
constexpr int32_t kPerfNone = 10;
constexpr int32_t kPerfLowLatency = 12;
constexpr int32_t kDirectionOutput = 0;
constexpr int32_t kUsageMedia = 1;
constexpr int32_t kContentMusic = 2;

using DataCallbackFn = aaudio_data_callback_result_t (*)(AAudioStream*, void*, void*, int32_t);
using ErrorCallbackFn = void (*)(AAudioStream*, void*, aaudio_result_t);

struct AAudioSyms {
    aaudio_result_t (*createStreamBuilder)(AAudioStreamBuilder**) = nullptr;
    aaudio_result_t (*builderDelete)(AAudioStreamBuilder*) = nullptr;
    void (*builderSetDirection)(AAudioStreamBuilder*, int32_t) = nullptr;
    void (*builderSetSampleRate)(AAudioStreamBuilder*, int32_t) = nullptr;
    void (*builderSetChannelCount)(AAudioStreamBuilder*, int32_t) = nullptr;
    void (*builderSetFormat)(AAudioStreamBuilder*, int32_t) = nullptr;
    void (*builderSetSharingMode)(AAudioStreamBuilder*, int32_t) = nullptr;
    void (*builderSetPerformanceMode)(AAudioStreamBuilder*, int32_t) = nullptr;
    void (*builderSetUsage)(AAudioStreamBuilder*, int32_t) = nullptr;
    void (*builderSetContentType)(AAudioStreamBuilder*, int32_t) = nullptr;
    void (*builderSetDataCallback)(AAudioStreamBuilder*, DataCallbackFn, void*) = nullptr;
    void (*builderSetErrorCallback)(AAudioStreamBuilder*, ErrorCallbackFn, void*) = nullptr;
    aaudio_result_t (*builderOpenStream)(AAudioStreamBuilder*, AAudioStream**) = nullptr;
    aaudio_result_t (*streamClose)(AAudioStream*) = nullptr;
    aaudio_result_t (*streamRequestStart)(AAudioStream*) = nullptr;
    aaudio_result_t (*streamRequestPause)(AAudioStream*) = nullptr;
    aaudio_result_t (*streamRequestFlush)(AAudioStream*) = nullptr;
    aaudio_result_t (*streamRequestStop)(AAudioStream*) = nullptr;
    int32_t (*streamGetSampleRate)(AAudioStream*) = nullptr;
    int32_t (*streamGetFramesPerBurst)(AAudioStream*) = nullptr;
    int32_t (*streamGetBufferSizeInFrames)(AAudioStream*) = nullptr;
    int32_t (*streamSetBufferSizeInFrames)(AAudioStream*, int32_t) = nullptr;
    int32_t (*streamGetBufferCapacityInFrames)(AAudioStream*) = nullptr;
    int32_t (*streamGetXRunCount)(AAudioStream*) = nullptr;
    int32_t (*streamGetSharingMode)(AAudioStream*) = nullptr;
    int32_t (*streamGetPerformanceMode)(AAudioStream*) = nullptr;
    int32_t (*streamGetFormat)(AAudioStream*) = nullptr;
};

template <typename T>
bool loadSym(void* lib, const char* name, T& fn) noexcept {
    void* p = dlsym(lib, name);
    if (!p) return false;
    fn = reinterpret_cast<T>(p);
    return true;
}

aaudio_data_callback_result_t staticDataCallback(
    AAudioStream* /*stream*/,
    void* userData,
    void* audioData,
    int32_t numFrames
) noexcept {
    auto* engine = static_cast<KobirAAudioEngine*>(userData);
    return engine ? engine->onAudioData(audioData, numFrames) : kCallbackContinue;
}

void staticErrorCallback(
    AAudioStream* /*stream*/,
    void* userData,
    aaudio_result_t error
) noexcept {
    auto* engine = static_cast<KobirAAudioEngine*>(userData);
    if (engine) engine->onStreamError(error);
}

} // namespace

bool KobirAAudioEngine::isAAudioSupported() noexcept {
    void* lib = dlopen("libaaudio.so", RTLD_LAZY);
    if (!lib) return false;
    void* sym = dlsym(lib, "AAudio_createStreamBuilder");
    dlclose(lib);
    return sym != nullptr;
}

KobirAAudioEngine::KobirAAudioEngine() {
    mDcBlocker.setSampleRate(48000.0f);
}

KobirAAudioEngine::~KobirAAudioEngine() {
    stop();
    if (mSyms) {
        delete static_cast<AAudioSyms*>(mSyms);
        mSyms = nullptr;
    }
    if (mLibHandle) {
        dlclose(mLibHandle);
        mLibHandle = nullptr;
    }
}

bool KobirAAudioEngine::loadAAudioSymbols() noexcept {
    if (mSyms && mLibHandle) return true;
    mLibHandle = dlopen("libaaudio.so", RTLD_NOW);
    if (!mLibHandle) {
        LOGW("libaaudio.so not available on this device (falling back to AudioTrack)");
        return false;
    }
    auto* s = new AAudioSyms();
    const bool ok =
        loadSym(mLibHandle, "AAudio_createStreamBuilder", s->createStreamBuilder) &&
        loadSym(mLibHandle, "AAudioStreamBuilder_delete", s->builderDelete) &&
        loadSym(mLibHandle, "AAudioStreamBuilder_setDirection", s->builderSetDirection) &&
        loadSym(mLibHandle, "AAudioStreamBuilder_setSampleRate", s->builderSetSampleRate) &&
        loadSym(mLibHandle, "AAudioStreamBuilder_setChannelCount", s->builderSetChannelCount) &&
        loadSym(mLibHandle, "AAudioStreamBuilder_setFormat", s->builderSetFormat) &&
        loadSym(mLibHandle, "AAudioStreamBuilder_setSharingMode", s->builderSetSharingMode) &&
        loadSym(mLibHandle, "AAudioStreamBuilder_setPerformanceMode", s->builderSetPerformanceMode) &&
        loadSym(mLibHandle, "AAudioStreamBuilder_setDataCallback", s->builderSetDataCallback) &&
        loadSym(mLibHandle, "AAudioStreamBuilder_setErrorCallback", s->builderSetErrorCallback) &&
        loadSym(mLibHandle, "AAudioStreamBuilder_openStream", s->builderOpenStream) &&
        loadSym(mLibHandle, "AAudioStream_close", s->streamClose) &&
        loadSym(mLibHandle, "AAudioStream_requestStart", s->streamRequestStart) &&
        loadSym(mLibHandle, "AAudioStream_requestPause", s->streamRequestPause) &&
        loadSym(mLibHandle, "AAudioStream_requestFlush", s->streamRequestFlush) &&
        loadSym(mLibHandle, "AAudioStream_requestStop", s->streamRequestStop) &&
        loadSym(mLibHandle, "AAudioStream_getSampleRate", s->streamGetSampleRate) &&
        loadSym(mLibHandle, "AAudioStream_getFramesPerBurst", s->streamGetFramesPerBurst) &&
        loadSym(mLibHandle, "AAudioStream_getBufferSizeInFrames", s->streamGetBufferSizeInFrames) &&
        loadSym(mLibHandle, "AAudioStream_setBufferSizeInFrames", s->streamSetBufferSizeInFrames) &&
        loadSym(mLibHandle, "AAudioStream_getBufferCapacityInFrames", s->streamGetBufferCapacityInFrames) &&
        loadSym(mLibHandle, "AAudioStream_getXRunCount", s->streamGetXRunCount) &&
        loadSym(mLibHandle, "AAudioStream_getSharingMode", s->streamGetSharingMode) &&
        loadSym(mLibHandle, "AAudioStream_getPerformanceMode", s->streamGetPerformanceMode) &&
        loadSym(mLibHandle, "AAudioStream_getFormat", s->streamGetFormat);

    // Optional usage/content-type hints (API 28+)
    loadSym(mLibHandle, "AAudioStreamBuilder_setUsage", s->builderSetUsage);
    loadSym(mLibHandle, "AAudioStreamBuilder_setContentType", s->builderSetContentType);

    if (!ok) {
        delete s;
        dlclose(mLibHandle);
        mLibHandle = nullptr;
        LOGW("Missing AAudio symbols; falling back to AudioTrack");
        return false;
    }
    mSyms = s;
    return true;
}

bool KobirAAudioEngine::start(int32_t sampleRate, int32_t latencyMode) {
    stop();
    if (!loadAAudioSymbols()) return false;
    auto* s = static_cast<AAudioSyms*>(mSyms);

    const bool wantExclusive = (latencyMode == static_cast<int32_t>(LatencyMode::ZERO_LIVE) ||
                                latencyMode == static_cast<int32_t>(LatencyMode::ULTRA_LOW));
    const bool wantLowLatency = (latencyMode != static_cast<int32_t>(LatencyMode::SAFE));

    AAudioStreamBuilder* builder = nullptr;
    if (s->createStreamBuilder(&builder) != kAAudioOk || !builder) return false;

    s->builderSetDirection(builder, kDirectionOutput);
    s->builderSetSampleRate(builder, sampleRate > 0 ? sampleRate : 48000);
    s->builderSetChannelCount(builder, 2);
    s->builderSetFormat(builder, kFormatPcmFloat);
    s->builderSetSharingMode(builder, wantExclusive ? kSharingExclusive : kSharingShared);
    s->builderSetPerformanceMode(builder, wantLowLatency ? kPerfLowLatency : kPerfNone);
    if (s->builderSetUsage) s->builderSetUsage(builder, kUsageMedia);
    if (s->builderSetContentType) s->builderSetContentType(builder, kContentMusic);
    s->builderSetDataCallback(builder, staticDataCallback, this);
    s->builderSetErrorCallback(builder, staticErrorCallback, this);

    AAudioStream* stream = nullptr;
    aaudio_result_t res = s->builderOpenStream(builder, &stream);
    if (res != kAAudioOk || !stream) {
        // Retry with shared mode if exclusive was rejected by device HAL
        s->builderSetSharingMode(builder, kSharingShared);
        res = s->builderOpenStream(builder, &stream);
    }
    s->builderDelete(builder);

    if (res != kAAudioOk || !stream) {
        LOGW("AAudio openStream failed (%d); falling back to AudioTrack", res);
        return false;
    }

    // Reject if device silently negotiated a non-float format
    if (s->streamGetFormat(stream) != kFormatPcmFloat) {
        LOGW("AAudio negotiated non-float format; falling back to AudioTrack");
        s->streamClose(stream);
        return false;
    }

    const int32_t actualSr = s->streamGetSampleRate(stream);
    const int32_t burst = std::max(64, s->streamGetFramesPerBurst(stream));
    const int32_t capacity = s->streamGetBufferCapacityInFrames(stream);

    // Tune burst multiplier cleanly to cut HAL latency while staying glitch-free
    const int32_t burstMult = [&]() {
        switch (static_cast<LatencyMode>(latencyMode)) {
            case LatencyMode::ZERO_LIVE: return 2;
            case LatencyMode::ULTRA_LOW: return 3;
            case LatencyMode::BALANCED:  return 4;
            case LatencyMode::SAFE:
            default:                     return 5;
        }
    }();
    const int32_t targetBuf = std::clamp(burst * burstMult, burst * 2, std::max(burst * 2, capacity));
    s->streamSetBufferSizeInFrames(stream, targetBuf);

    mRing.reset();
    mDcBlocker.setSampleRate(static_cast<float>(actualSr > 0 ? actualSr : sampleRate));
    mDcBlocker.reset();
    mLastOutL = 0.0f;
    mLastOutR = 0.0f;
    mDeclickPending.store(true, std::memory_order_release);
    mSampleRate.store(actualSr, std::memory_order_relaxed);
    mFramesPerBurst.store(burst, std::memory_order_relaxed);
    mBufferFrames.store(s->streamGetBufferSizeInFrames(stream), std::memory_order_relaxed);
    mIsExclusive.store(s->streamGetSharingMode(stream) == kSharingExclusive ? 1 : 0, std::memory_order_relaxed);
    mIsLowLatency.store(s->streamGetPerformanceMode(stream) == kPerfLowLatency ? 1 : 0, std::memory_order_relaxed);
    mXRunCount.store(0, std::memory_order_relaxed);
    mStream = stream;
    mRunning.store(true, std::memory_order_release);

    res = s->streamRequestStart(stream);
    if (res != kAAudioOk) {
        LOGW("AAudio requestStart failed (%d)", res);
        mRunning.store(false, std::memory_order_release);
        s->streamClose(stream);
        mStream = nullptr;
        return false;
    }

    LOGI("AAudio started: sr=%d burst=%d buf=%d excl=%d lowLat=%d",
         actualSr, burst, mBufferFrames.load(), mIsExclusive.load(), mIsLowLatency.load());
    return true;
}

void KobirAAudioEngine::stop() {
    mRunning.store(false, std::memory_order_release);
    closeStreamLocked();
    mRing.reset();
}

void KobirAAudioEngine::closeStreamLocked() noexcept {
    if (!mStream || !mSyms) return;
    auto* s = static_cast<AAudioSyms*>(mSyms);
    auto* stream = static_cast<AAudioStream*>(mStream);
    mStream = nullptr;
    s->streamRequestPause(stream);
    s->streamRequestFlush(stream);
    s->streamRequestStop(stream);
    s->streamClose(stream);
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
    t.bufferFrames = mBufferFrames.load(std::memory_order_relaxed);
    t.isExclusive = mIsExclusive.load(std::memory_order_relaxed);
    t.isLowLatency = mIsLowLatency.load(std::memory_order_relaxed);
    t.bufferedFrames = static_cast<int32_t>(mRing.availableToRead());
    t.peakL = mPeakL.load(std::memory_order_relaxed);
    t.peakR = mPeakR.load(std::memory_order_relaxed);
    if (mStream && mSyms && t.active) {
        auto* s = static_cast<AAudioSyms*>(mSyms);
        t.xrunCount = s->streamGetXRunCount(static_cast<AAudioStream*>(mStream));
    } else {
        t.xrunCount = mXRunCount.load(std::memory_order_relaxed);
    }
    return t;
}

int32_t KobirAAudioEngine::onAudioData(void* audioData, int32_t numFrames) noexcept {
    enableFlushDenormalsToZero();
    if (!audioData || numFrames <= 0) return kCallbackContinue;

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

    // Play/Seek de-click fade-in ramp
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
    return kCallbackContinue;
}

void KobirAAudioEngine::onStreamError(int32_t error) noexcept {
    LOGW("AAudio stream error callback: %d", error);
    mRunning.store(false, std::memory_order_release);
}

} // namespace kobir
