#pragma once

#include <atomic>
#include <algorithm>
#include <cstdint>
#include <cstring>

namespace kobir {

/**
 * Lock-free Single-Producer Single-Consumer (SPSC) stereo float ring buffer.
 * Zero mutexes and zero heap allocations on the real-time AAudio callback thread.
 * Capacity must be a power of 2 (in stereo frames).
 */
class SpscStereoRingBuffer {
public:
    explicit SpscStereoRingBuffer(uint32_t capacityFramesPowerOf2 = 16384u)
        : mCapacity(capacityFramesPowerOf2),
          mMask(capacityFramesPowerOf2 - 1u),
          mBuffer(new float[capacityFramesPowerOf2 * 2u]()) {}

    ~SpscStereoRingBuffer() {
        delete[] mBuffer;
    }

    SpscStereoRingBuffer(const SpscStereoRingBuffer&) = delete;
    SpscStereoRingBuffer& operator=(const SpscStereoRingBuffer&) = delete;

    uint32_t capacityFrames() const noexcept { return mCapacity; }

    void reset() noexcept {
        mReadIndex.store(0u, std::memory_order_relaxed);
        mWriteIndex.store(0u, std::memory_order_relaxed);
    }

    uint32_t availableToRead() const noexcept {
        const uint32_t w = mWriteIndex.load(std::memory_order_acquire);
        const uint32_t r = mReadIndex.load(std::memory_order_relaxed);
        return w - r;
    }

    uint32_t availableToWrite() const noexcept {
        const uint32_t w = mWriteIndex.load(std::memory_order_relaxed);
        const uint32_t r = mReadIndex.load(std::memory_order_acquire);
        return mCapacity - (w - r);
    }

    uint32_t write(const float* interleavedStereo, uint32_t frames) noexcept {
        const uint32_t w = mWriteIndex.load(std::memory_order_relaxed);
        const uint32_t r = mReadIndex.load(std::memory_order_acquire);
        const uint32_t freeFrames = mCapacity - (w - r);
        const uint32_t toWrite = std::min(frames, freeFrames);
        if (toWrite == 0u) return 0u;

        const uint32_t start = w & mMask;
        const uint32_t firstPart = std::min(toWrite, mCapacity - start);
        const uint32_t secondPart = toWrite - firstPart;

        std::memcpy(mBuffer + (start * 2u), interleavedStereo, static_cast<size_t>(firstPart) * 2u * sizeof(float));
        if (secondPart > 0u) {
            std::memcpy(mBuffer, interleavedStereo + (firstPart * 2u), static_cast<size_t>(secondPart) * 2u * sizeof(float));
        }

        mWriteIndex.store(w + toWrite, std::memory_order_release);
        return toWrite;
    }

    uint32_t read(float* outInterleavedStereo, uint32_t frames) noexcept {
        const uint32_t w = mWriteIndex.load(std::memory_order_acquire);
        const uint32_t r = mReadIndex.load(std::memory_order_relaxed);
        const uint32_t avail = w - r;
        const uint32_t toRead = std::min(frames, avail);
        if (toRead > 0u) {
            const uint32_t start = r & mMask;
            const uint32_t firstPart = std::min(toRead, mCapacity - start);
            const uint32_t secondPart = toRead - firstPart;

            std::memcpy(outInterleavedStereo, mBuffer + (start * 2u), static_cast<size_t>(firstPart) * 2u * sizeof(float));
            if (secondPart > 0u) {
                std::memcpy(outInterleavedStereo + (firstPart * 2u), mBuffer, static_cast<size_t>(secondPart) * 2u * sizeof(float));
            }
            mReadIndex.store(r + toRead, std::memory_order_release);
        }
        return toRead;
    }

private:
    const uint32_t mCapacity;
    const uint32_t mMask;
    float* const mBuffer;
    alignas(64) std::atomic<uint32_t> mReadIndex{0u};
    alignas(64) std::atomic<uint32_t> mWriteIndex{0u};
};

} // namespace kobir
