#pragma once

#include <atomic>
#include <cmath>
#include <cstdint>
#include <mutex>
#include <numbers>
#include <vector>

#include "biquad_filter.h"
#include "dsp_suite.h"
#include "fat_llama_upscaler.h"
#include "ring_buffer.h"

enum class DeckId : uint8_t { A = 0, B = 1 };

enum class CrossfadeState : uint8_t {
    Idle = 0,             // No crossfade active, single deck playing
    FadingOut = 1,        // Equal-power crossfade active
    FadingIn = 2,         // Reserved
    AutomixTransition = 3 // Automix with HPF/LPF EQ sweep active
};

class NativeMixer {
public:
    NativeMixer() = default;
    ~NativeMixer() { shutdown(); }

    NativeMixer(const NativeMixer&) = delete;
    NativeMixer& operator=(const NativeMixer&) = delete;

    /**
     * Initialize the mixer state. Opens Oboe lazily when playback starts or immediately if requested.
     */
    bool initialize(int32_t preferredSampleRate, int32_t channelCount, bool openStreamImmediately = false);

    /**
     * Ensure the Oboe output stream is open and playing (for Zero-Idle resume).
     */
    bool ensureStreamStarted();

    /**
     * Stop and close Oboe stream if paused/idle past the grace period (~2 s).
     * Returns true if the stream was suspended/closed.
     */
    bool suspendStreamIfIdle(int64_t idleGraceMs = 2000);

    /**
     * Mark whether playback is actively pushing audio (resets the idle timer).
     */
    void notifyPlaybackActive(bool active);

    /**
     * Shutdown and release all resources safely.
     */
    void shutdown();

    /**
     * Push float32 interleaved stereo PCM data from producer thread (Deck A or B).
     */
    size_t pushPcm(DeckId deckId, const float* data, size_t numFrames);

    /**
     * Push int16 interleaved stereo PCM data (normalized to float internally).
     */
    size_t pushPcm16(DeckId deckId, const int16_t* data, size_t numFrames);

    /**
     * Start a crossfade from current deck to the other deck.
     * Supports equal-power curve + Automix HPF (outgoing) & LPF (incoming) sweeps.
     */
    void startCrossfade(size_t durationFrames, bool enableAutomixEq);

    /**
     * Cancel any active crossfade and return cleanly to single-deck playback.
     */
    void cancelCrossfade();

    /**
     * Stop a deck (clear its ring buffer).
     */
    void stopDeck(DeckId deckId);

    /**
     * Enable/disable Bit-Perfect USB-C DAC bypass inside MixBus.
     */
    void setBitPerfectBypass(bool bypass) {
        bitPerfectBypass_.store(bypass, std::memory_order_release);
    }

    bool isCrossfading() const {
        return state_.load(std::memory_order_acquire) != CrossfadeState::Idle;
    }

    float getFillRatio(DeckId deckId) const {
        return (deckId == DeckId::A) ? bufferA_.fillRatio() : bufferB_.fillRatio();
    }

    size_t getAvailableFrames(DeckId deckId) const {
        return (deckId == DeckId::A) ? bufferA_.availableFrames() : bufferB_.availableFrames();
    }

    // Called by OboeAudioStream from real-time audio render thread (allocation-free!)
    void onAudioReady(float* audioData, int32_t numFrames);

    int32_t getSampleRate() const { return negotiatedSampleRate_.load(std::memory_order_acquire); }
    int32_t getChannelCount() const { return negotiatedChannels_.load(std::memory_order_acquire); }
    int32_t getOboeState() const;

    void setVocalLevel(float level) {
        vocalLevel_.store(std::clamp(level, 0.0f, 1.0f), std::memory_order_release);
    }

    // Unified MixBus DSP hooks (so there is a single DSP + output path)
    void configureUpscaler(int32_t sourceRate, bool bitPerfectPassthrough, bool enabled);
    void setEqBandDb(int band, float gainDb);
    void setReverbMix(float mix);
    void setVibePreset(int presetId);
    void setHighwayBoostDb(float db);

private:
    static constexpr float kBufferSeconds = 0.5f;
    static constexpr int32_t kMaxCallbackFrames = 8192;

    std::atomic<int32_t> negotiatedSampleRate_{48000};
    std::atomic<int32_t> negotiatedChannels_{2};
    int32_t preferredSampleRate_ = 48000;
    int32_t preferredChannels_ = 2;

    // Ring buffers sized dynamically from negotiatedSampleRate * channels * bufferSeconds
    SpscRingBuffer bufferA_{48000};
    SpscRingBuffer bufferB_{48000};

    // Pre-allocated scratch buffers for zero heap allocation in onAudioReady()
    std::vector<float> rtTempA_{static_cast<size_t>(kMaxCallbackFrames) * 2, 0.0f};
    std::vector<float> rtTempB_{static_cast<size_t>(kMaxCallbackFrames) * 2, 0.0f};

    // Crossfade state
    std::atomic<CrossfadeState> state_{CrossfadeState::Idle};
    std::atomic<DeckId> activeDeck_{DeckId::A};
    std::atomic<DeckId> nextDeck_{DeckId::B};
    std::atomic<float> crossfadeProgress_{0.0f};
    std::atomic<size_t> crossfadeTotalFrames_{0};
    std::atomic<size_t> crossfadeCurrentFrame_{0};
    std::atomic<bool> automixEqEnabled_{false};

    // Automix Dual Sweeps: HPF 20Hz->350Hz on outgoing, LPF 900Hz->18kHz on incoming
    BiquadFilter automixHpfOut_{BiquadFilter::Type::HighPass};
    BiquadFilter automixLpfIn_{BiquadFilter::Type::LowPass};
    SmoothedFloat automixHpfSmoother_{20.0f, 10.0f, 48000.0f};
    SmoothedFloat automixLpfSmoother_{18000.0f, 10.0f, 48000.0f};
    std::atomic<float> automixHpfTarget_{20.0f};
    std::atomic<float> automixLpfTarget_{18000.0f};

    // Karaoke vocal level (0.0 = vocals removed, 1.0 = original)
    std::atomic<float> vocalLevel_{1.0f};

    // Unified DSP & Upscaler state (protected by dspMutex_ only on config; lock-free bypass)
    std::atomic<bool> bitPerfectBypass_{false};
    FatLlamaUpscaler upscaler_;
    DspSuiteProcessor dspSuite_;
    std::mutex dspConfigMutex_;

    // Zero-Idle lifecycle tracking
    std::atomic<bool> playbackActive_{false};
    std::atomic<int64_t> lastActiveMs_{0};
    std::mutex lifecycleMutex_;
    class OboeAudioStream* oboeStream_ = nullptr;

    static int64_t nowMs();

    // Fast Padé tanh approximation for zero-overhead real-time soft clipping
    inline float softClip(float x) const {
        if (x < -3.0f) return -1.0f;
        if (x > 3.0f) return 1.0f;
        const float x2 = x * x;
        return x * (27.0f + x2) / (27.0f + 9.0f * x2);
    }

    inline void processKaraokeDsp(float& outL, float& outR, float inL, float inR, float vocalLevel) {
        const float mid = (inL + inR) * 0.5f;
        const float side = (inL - inR) * 0.5f;
        static thread_local float lowMid = 0.0f;
        constexpr float alpha = 0.025f;
        lowMid += alpha * (mid - lowMid);
        const float highMid = mid - lowMid;
        const float centerKeep = lowMid + highMid * vocalLevel;
        outL = softClip(centerKeep + side);
        outR = softClip(centerKeep - side);
    }

    inline void processCrossfadeFrame(
        float& outL, float& outR,
        float inAL, float inAR,
        float inBL, float inBR,
        float progress
    ) {
        constexpr float kHalfPi = std::numbers::pi_v<float> / 2.0f;
        const float gainOut = std::cos(progress * kHalfPi);
        const float gainIn = std::sin(progress * kHalfPi);

        const DeckId outgoingDeck = activeDeck_.load(std::memory_order_relaxed);
        float outSrcL = (outgoingDeck == DeckId::A) ? inAL : inBL;
        float outSrcR = (outgoingDeck == DeckId::A) ? inAR : inBR;
        float inSrcL = (outgoingDeck == DeckId::A) ? inBL : inAL;
        float inSrcR = (outgoingDeck == DeckId::A) ? inBR : inAR;

        if (automixEqEnabled_.load(std::memory_order_relaxed)) {
            automixHpfOut_.process(outSrcL, outSrcR);
            automixLpfIn_.process(inSrcL, inSrcR);
        }

        outL = softClip(outSrcL * gainOut + inSrcL * gainIn);
        outR = softClip(outSrcR * gainOut + inSrcR * gainIn);
    }

    inline void processSingleFrame(float& outL, float& outR, float inL, float inR) {
        outL = bitPerfectBypass_.load(std::memory_order_relaxed) ? inL : softClip(inL);
        outR = bitPerfectBypass_.load(std::memory_order_relaxed) ? inR : softClip(inR);
    }
};
