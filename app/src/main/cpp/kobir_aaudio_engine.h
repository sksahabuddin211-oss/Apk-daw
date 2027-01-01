#pragma once

#include "kobir_dsp.h"
#include "spsc_ring_buffer.h"
#include <atomic>
#include <cstdint>

namespace kobir {

enum class LatencyMode : int32_t {
    ZERO_LIVE = 0,
    ULTRA_LOW = 1,
    BALANCED = 2,
    SAFE = 3
};

struct NativeEngineTelemetry {
    int32_t active = 0;
    int32_t sampleRate = 48000;
    int32_t framesPerBurst = 192;
    int32_t bufferFrames = 0;
    int32_t xrunCount = 0;
    int32_t isExclusive = 0;
    int32_t isLowLatency = 0;
    int32_t bufferedFrames = 0;
    float peakL = 0.0f;
    float peakR = 0.0f;
};

/**
 * Low-latency real-time AAudio output engine loaded dynamically via dlopen("libaaudio.so")
 * so the APK remains 100% compatible with minSdk 24 while using native MMAP/Exclusive AAudio on API 26+.
 */
class KobirAAudioEngine {
public:
    KobirAAudioEngine();
    ~KobirAAudioEngine();

    KobirAAudioEngine(const KobirAAudioEngine&) = delete;
    KobirAAudioEngine& operator=(const KobirAAudioEngine&) = delete;

    static bool isAAudioSupported() noexcept;

    bool start(int32_t sampleRate, int32_t latencyMode);
    void stop();
    void requestDeclick() noexcept;
    void clearBuffer() noexcept;

    /** Push interleaved stereo floats from producer thread into lock-free ring buffer. Returns frames written. */
    uint32_t writeStereoFloat(const float* interleavedStereo, uint32_t frames) noexcept;

    uint32_t getBufferedFrames() const noexcept;
    uint32_t getFreeFrames() const noexcept;
    bool isRunning() const noexcept { return mRunning.load(std::memory_order_acquire); }
    NativeEngineTelemetry getTelemetry() const noexcept;

    // Invoked on AAudio real-time audio thread (must never allocate or lock!)
    int32_t onAudioData(void* audioData, int32_t numFrames) noexcept;
    void onStreamError(int32_t error) noexcept;

private:
    bool loadAAudioSymbols() noexcept;
    void closeStreamLocked() noexcept;

    SpscStereoRingBuffer mRing{16384u}; // ~341ms max headroom at 48kHz (power of 2)
    StereoDcBlocker mDcBlocker;
    std::atomic<bool> mRunning{false};
    std::atomic<bool> mDeclickPending{true};
    std::atomic<int32_t> mSampleRate{48000};
    std::atomic<int32_t> mFramesPerBurst{192};
    std::atomic<int32_t> mBufferFrames{0};
    std::atomic<int32_t> mXRunCount{0};
    std::atomic<int32_t> mIsExclusive{0};
    std::atomic<int32_t> mIsLowLatency{0};
    std::atomic<float> mPeakL{0.0f};
    std::atomic<float> mPeakR{0.0f};

    float mLastOutL = 0.0f;
    float mLastOutR = 0.0f;

    void* mLibHandle = nullptr;
    void* mStream = nullptr;
    void* mSyms = nullptr;
};

} // namespace kobir
