#include "native_mixer.h"
#include "oboe_audio_stream.h"
#include <algorithm>
#include <android/log.h>
#include <chrono>

#define LOG_TAG "KiloEngine"
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, LOG_TAG, __VA_ARGS__)
#define LOGW(...) __android_log_print(ANDROID_LOG_WARN, LOG_TAG, __VA_ARGS__)
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, LOG_TAG, __VA_ARGS__)

int64_t NativeMixer::nowMs() {
    using namespace std::chrono;
    return duration_cast<milliseconds>(steady_clock::now().time_since_epoch()).count();
}

bool NativeMixer::initialize(int32_t preferredSampleRate, int32_t channelCount, bool openStreamImmediately) {
    preferredSampleRate_ = preferredSampleRate > 0 ? preferredSampleRate : 48000;
    preferredChannels_ = channelCount > 0 ? channelCount : 2;
    negotiatedSampleRate_.store(preferredSampleRate_, std::memory_order_release);
    negotiatedChannels_.store(preferredChannels_, std::memory_order_release);

    const float sr = static_cast<float>(preferredSampleRate_);
    automixHpfOut_.setParams(sr, 20.0f, 0.707f);
    automixLpfIn_.setParams(sr, 18000.0f, 0.707f);
    automixHpfSmoother_.reset(20.0f);
    automixHpfSmoother_.setSmoothingTime(10.0f, sr);
    automixLpfSmoother_.reset(18000.0f);
    automixLpfSmoother_.setSmoothingTime(10.0f, sr);

    const size_t initialFrames = static_cast<size_t>(sr * preferredChannels_ * kBufferSeconds);
    bufferA_.resize(initialFrames);
    bufferB_.resize(initialFrames);

    {
        std::lock_guard<std::mutex> lock(dspConfigMutex_);
        upscaler_.configure(preferredSampleRate_, false, false);
        dspSuite_.configure(preferredSampleRate_);
    }

    lastActiveMs_.store(nowMs(), std::memory_order_release);
    LOGI("MixBus initialized preferredRate=%d ch=%d ringFrames=%zu lazyStream=%d",
         preferredSampleRate_, preferredChannels_, initialFrames, openStreamImmediately ? 0 : 1);

    if (openStreamImmediately) {
        return ensureStreamStarted();
    }
    return true;
}

bool NativeMixer::ensureStreamStarted() {
    std::lock_guard<std::mutex> lock(lifecycleMutex_);
    if (!oboeStream_) {
        oboeStream_ = new OboeAudioStream(*this);
    }

    if (oboeStream_->needsReopen() || !oboeStream_->isOpen()) {
        oboe::Result openRes = oboeStream_->openStream(preferredSampleRate_, preferredChannels_);
        if (openRes != oboe::Result::OK) {
            return false;
        }
        const int32_t negRate = oboeStream_->getNegotiatedSampleRate();
        const int32_t negCh = oboeStream_->getNegotiatedChannelCount();
        negotiatedSampleRate_.store(negRate, std::memory_order_release);
        negotiatedChannels_.store(negCh, std::memory_order_release);

        // Size SPSC ring buffers dynamically from negotiatedSampleRate * channels * bufferSeconds
        const size_t dynamicFrames = static_cast<size_t>(
            static_cast<float>(negRate) * static_cast<float>(negCh) * kBufferSeconds
        );
        bufferA_.resize(dynamicFrames);
        bufferB_.resize(dynamicFrames);

        const float sr = static_cast<float>(negRate);
        automixHpfOut_.setParams(sr, automixHpfTarget_.load(std::memory_order_relaxed), 0.707f);
        automixLpfIn_.setParams(sr, automixLpfTarget_.load(std::memory_order_relaxed), 0.707f);
        automixHpfSmoother_.setSmoothingTime(10.0f, sr);
        automixLpfSmoother_.setSmoothingTime(10.0f, sr);
        {
            std::lock_guard<std::mutex> dspLock(dspConfigMutex_);
            dspSuite_.configure(negRate);
        }
        LOGI("MixBus ring buffers resized ringFrames=%zu negotiatedRate=%d ch=%d",
             dynamicFrames, negRate, negCh);
    }

    if (!oboeStream_->isPlaying()) {
        oboe::Result startRes = oboeStream_->start();
        if (startRes != oboe::Result::OK) {
            return false;
        }
    }
    lastActiveMs_.store(nowMs(), std::memory_order_release);
    return true;
}

bool NativeMixer::suspendStreamIfIdle(int64_t idleGraceMs) {
    if (playbackActive_.load(std::memory_order_acquire) || isCrossfading()) {
        return false;
    }
    const int64_t idleMs = nowMs() - lastActiveMs_.load(std::memory_order_acquire);
    if (idleMs < idleGraceMs) {
        return false;
    }

    std::lock_guard<std::mutex> lock(lifecycleMutex_);
    if (oboeStream_ && oboeStream_->isOpen()) {
        // Double-check idle condition under lifecycleMutex_
        if (!playbackActive_.load(std::memory_order_acquire) && !isCrossfading()) {
            LOGI("Zero-Idle shutdown triggered after %lldms idle", static_cast<long long>(idleMs));
            oboeStream_->close(); // Oboe 1.11.x #2446 safe stop()+close()+drop
            return true;
        }
    }
    return false;
}

void NativeMixer::notifyPlaybackActive(bool active) {
    playbackActive_.store(active, std::memory_order_release);
    if (active) {
        lastActiveMs_.store(nowMs(), std::memory_order_release);
    }
}

void NativeMixer::shutdown() {
    {
        std::lock_guard<std::mutex> lock(lifecycleMutex_);
        if (oboeStream_) {
            oboeStream_->close();
            delete oboeStream_;
            oboeStream_ = nullptr;
        }
    }
    bufferA_.clear();
    bufferB_.clear();
    state_.store(CrossfadeState::Idle, std::memory_order_relaxed);
    playbackActive_.store(false, std::memory_order_relaxed);
    LOGI("MixBus shutdown complete");
}

int32_t NativeMixer::getOboeState() const {
    if (!oboeStream_) return static_cast<int32_t>(OboeAudioStream::State::Closed);
    return static_cast<int32_t>(oboeStream_->getState());
}

size_t NativeMixer::pushPcm(DeckId deckId, const float* data, size_t numFrames) {
    if (!data || numFrames == 0) return 0;
    lastActiveMs_.store(nowMs(), std::memory_order_relaxed);
    return (deckId == DeckId::A) ? bufferA_.push(data, numFrames) : bufferB_.push(data, numFrames);
}

size_t NativeMixer::pushPcm16(DeckId deckId, const int16_t* data, size_t numFrames) {
    if (!data || numFrames == 0) return 0;
    constexpr float kInvScale = 1.0f / 32768.0f;
    static thread_local std::vector<float> scratch;
    const size_t totalSamples = numFrames * 2;
    if (scratch.size() < totalSamples) scratch.resize(totalSamples);
    for (size_t i = 0; i < totalSamples; ++i) {
        scratch[i] = static_cast<float>(data[i]) * kInvScale;
    }
    return pushPcm(deckId, scratch.data(), numFrames);
}

void NativeMixer::startCrossfade(size_t durationFrames, bool enableAutomixEq) {
    const DeckId current = activeDeck_.load(std::memory_order_relaxed);
    const DeckId next = (current == DeckId::A) ? DeckId::B : DeckId::A;
    const float sr = static_cast<float>(negotiatedSampleRate_.load(std::memory_order_acquire));

    nextDeck_.store(next, std::memory_order_release);
    crossfadeTotalFrames_.store(durationFrames, std::memory_order_release);
    crossfadeCurrentFrame_.store(0, std::memory_order_relaxed);
    crossfadeProgress_.store(0.0f, std::memory_order_relaxed);
    automixEqEnabled_.store(enableAutomixEq, std::memory_order_relaxed);

    if (enableAutomixEq) {
        automixHpfOut_.setParams(sr, 20.0f, 0.707f);
        automixLpfIn_.setParams(sr, 900.0f, 0.707f);
        automixHpfSmoother_.reset(20.0f);
        automixHpfSmoother_.setSmoothingTime(static_cast<float>(durationFrames) / sr * 1000.0f * 0.6f, sr);
        automixHpfSmoother_.setTarget(350.0f);
        automixHpfTarget_.store(350.0f, std::memory_order_release);

        automixLpfSmoother_.reset(900.0f);
        automixLpfSmoother_.setSmoothingTime(static_cast<float>(durationFrames) / sr * 1000.0f * 0.6f, sr);
        automixLpfSmoother_.setTarget(18000.0f);
        automixLpfTarget_.store(18000.0f, std::memory_order_release);

        state_.store(CrossfadeState::AutomixTransition, std::memory_order_release);
    } else {
        state_.store(CrossfadeState::FadingOut, std::memory_order_release);
    }

    lastActiveMs_.store(nowMs(), std::memory_order_release);
    LOGI("Crossfade started durationFrames=%zu automixEQ=%d negotiatedRate=%.0f",
         durationFrames, enableAutomixEq ? 1 : 0, sr);
}

void NativeMixer::cancelCrossfade() {
    state_.store(CrossfadeState::Idle, std::memory_order_release);
    crossfadeCurrentFrame_.store(0, std::memory_order_relaxed);
    crossfadeTotalFrames_.store(0, std::memory_order_relaxed);
    crossfadeProgress_.store(0.0f, std::memory_order_relaxed);
    automixEqEnabled_.store(false, std::memory_order_relaxed);
    bufferB_.clear();
    LOGI("Crossfade cancelled; Deck B cleared");
}

void NativeMixer::stopDeck(DeckId deckId) {
    if (deckId == DeckId::A) {
        bufferA_.clear();
    } else {
        bufferB_.clear();
    }
}

void NativeMixer::configureUpscaler(int32_t sourceRate, bool bitPerfectPassthrough, bool enabled) {
    std::lock_guard<std::mutex> lock(dspConfigMutex_);
    const int32_t outRate = negotiatedSampleRate_.load(std::memory_order_acquire);
    bitPerfectBypass_.store(bitPerfectPassthrough, std::memory_order_release);
    upscaler_.configure(sourceRate, bitPerfectPassthrough, enabled, outRate);
    dspSuite_.configure(outRate > 0 ? outRate : 48000);
}

void NativeMixer::setEqBandDb(int band, float gainDb) {
    std::lock_guard<std::mutex> lock(dspConfigMutex_);
    dspSuite_.setEqBandDb(band, gainDb);
}

void NativeMixer::setReverbMix(float mix) {
    std::lock_guard<std::mutex> lock(dspConfigMutex_);
    dspSuite_.setReverbMix(mix);
}

void NativeMixer::setVibePreset(int presetId) {
    std::lock_guard<std::mutex> lock(dspConfigMutex_);
    dspSuite_.setVibePreset(presetId);
}

void NativeMixer::setHighwayBoostDb(float db) {
    std::lock_guard<std::mutex> lock(dspConfigMutex_);
    dspSuite_.setHighwayBoostDb(db);
}

void NativeMixer::onAudioReady(float* audioData, int32_t numFrames) {
    if (!audioData || numFrames <= 0) return;
    const int32_t safeFrames = std::min(numFrames, kMaxCallbackFrames);

    const CrossfadeState currentState = state_.load(std::memory_order_acquire);
    const DeckId activeDeck = activeDeck_.load(std::memory_order_acquire);
    const float sr = static_cast<float>(negotiatedSampleRate_.load(std::memory_order_acquire));

    // Zero heap allocations in the real-time audio callback!
    float* tempA = rtTempA_.data();
    float* tempB = rtTempB_.data();

    size_t framesReadA = 0;
    size_t framesReadB = 0;

    if (currentState == CrossfadeState::Idle) {
        if (activeDeck == DeckId::A) {
            framesReadA = bufferA_.pop(tempA, safeFrames);
            if (framesReadA < static_cast<size_t>(safeFrames)) {
                std::fill(tempA + framesReadA * 2, tempA + safeFrames * 2, 0.0f);
            }
        } else {
            framesReadB = bufferB_.pop(tempB, safeFrames);
            if (framesReadB < static_cast<size_t>(safeFrames)) {
                std::fill(tempB + framesReadB * 2, tempB + safeFrames * 2, 0.0f);
            }
        }
    } else {
        framesReadA = bufferA_.pop(tempA, safeFrames);
        framesReadB = bufferB_.pop(tempB, safeFrames);
        if (framesReadA < static_cast<size_t>(safeFrames)) {
            std::fill(tempA + framesReadA * 2, tempA + safeFrames * 2, 0.0f);
        }
        if (framesReadB < static_cast<size_t>(safeFrames)) {
            std::fill(tempB + framesReadB * 2, tempB + safeFrames * 2, 0.0f);
        }
    }

    size_t currentFrame = crossfadeCurrentFrame_.load(std::memory_order_relaxed);
    const size_t totalFrames = crossfadeTotalFrames_.load(std::memory_order_acquire);
    const float vocalLevel = vocalLevel_.load(std::memory_order_acquire);
    const bool karaokeActive = vocalLevel < 0.999f;

    for (int32_t i = 0; i < safeFrames; ++i) {
        const float inAL = tempA[i * 2];
        const float inAR = tempA[i * 2 + 1];
        const float inBL = tempB[i * 2];
        const float inBR = tempB[i * 2 + 1];
        float outL = 0.0f, outR = 0.0f;

        if (currentState == CrossfadeState::Idle) {
            if (activeDeck == DeckId::A) {
                processSingleFrame(outL, outR, inAL, inAR);
            } else {
                processSingleFrame(outL, outR, inBL, inBR);
            }
        } else {
            float progress = (totalFrames > 0)
                ? static_cast<float>(currentFrame) / static_cast<float>(totalFrames)
                : 1.0f;
            progress = std::clamp(progress, 0.0f, 1.0f);
            crossfadeProgress_.store(progress, std::memory_order_relaxed);

            if (automixEqEnabled_.load(std::memory_order_relaxed) && (i & 15) == 0) {
                // Smooth exponential sweeps driven by exact crossfade progress:
                // Outgoing HPF: 20 Hz -> 350 Hz (clears low-end mud cleanly)
                // Incoming LPF: 900 Hz -> 18 kHz (opens up cleanly into full bandwidth)
                const float hpfFreq = std::clamp(20.0f * std::pow(17.5f, progress), 20.0f, 500.0f);
                const float maxLpf = std::min(18000.0f, sr * 0.45f);
                const float lpfFreq = std::clamp(900.0f * std::pow(maxLpf / 900.0f, progress), 400.0f, maxLpf);
                automixHpfOut_.setFrequency(sr, hpfFreq);
                automixLpfIn_.setFrequency(sr, lpfFreq);
            }

            processCrossfadeFrame(outL, outR, inAL, inAR, inBL, inBR, progress);
            currentFrame++;

            if (currentFrame >= totalFrames) {
                const DeckId next = nextDeck_.load(std::memory_order_acquire);
                activeDeck_.store(next, std::memory_order_release);
                state_.store(CrossfadeState::Idle, std::memory_order_release);
                crossfadeCurrentFrame_.store(0, std::memory_order_relaxed);
                automixEqEnabled_.store(false, std::memory_order_relaxed);
                LOGI("Crossfade complete activeDeck=%d", static_cast<int>(next));
            } else {
                crossfadeCurrentFrame_.store(currentFrame, std::memory_order_relaxed);
            }
        }

        if (karaokeActive && !bitPerfectBypass_.load(std::memory_order_relaxed)) {
            processKaraokeDsp(outL, outR, outL, outR, vocalLevel);
        }

        audioData[i * 2] = outL;
        audioData[i * 2 + 1] = outR;
    }

    // Zero out any overflow frames beyond kMaxCallbackFrames
    if (safeFrames < numFrames) {
        std::fill(audioData + safeFrames * 2, audioData + numFrames * 2, 0.0f);
    }

    // Unified single DSP + Upscaler path (bypassed automatically in Bit-Perfect mode)
    if (!bitPerfectBypass_.load(std::memory_order_relaxed)) {
        if (dspConfigMutex_.try_lock()) {
            upscaler_.processInPlace(audioData, safeFrames);
            dspSuite_.processInPlace(audioData, safeFrames);
            dspConfigMutex_.unlock();
        }
    }
}
