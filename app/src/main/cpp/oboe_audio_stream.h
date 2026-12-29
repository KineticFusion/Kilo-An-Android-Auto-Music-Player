#pragma once

#include <android/log.h>
#include <atomic>
#include <memory>
#include <mutex>
#include <oboe/Oboe.h>

// Forward declaration to break circular dependency
class NativeMixer;

/**
 * Oboe 1.11.2 AudioStream callback for low-latency MixBus output.
 * Runs on Oboe's high-priority audio thread.
 *
 * Oboe 1.11.x #2446 safety guarantee:
 * - Always call stream->stop() and stream->close() explicitly BEFORE releasing the last
 *   shared_ptr to an open AAudio stream.
 * - Never drop the shared_ptr while holding a mutex that audio callbacks also lock.
 */
class OboeAudioStream : public oboe::AudioStreamCallback {
public:
    enum class State : int32_t {
        Closed = 0,
        Open = 1,
        Playing = 2,
        Disconnected = 3
    };

    explicit OboeAudioStream(NativeMixer& mixer) : mixer_(mixer) {}
    ~OboeAudioStream() override {
        close();
    }

    // AudioStreamCallback implementation (ZERO mutex locking inside RT callback!)
    oboe::DataCallbackResult onAudioReady(
        oboe::AudioStream* audioStream,
        void* audioData,
        int32_t numFrames
    ) override {
        (void)audioStream;
        float* floatData = static_cast<float*>(audioData);
        mixer_.onAudioReady(floatData, numFrames);
        return oboe::DataCallbackResult::Continue;
    }

    void onErrorAfterClose(oboe::AudioStream* audioStream, oboe::Result result) override {
        (void)audioStream;
        state_.store(State::Disconnected, std::memory_order_release);
        needsReopen_.store(true, std::memory_order_release);
        __android_log_print(
            ANDROID_LOG_WARN,
            "KiloEngine",
            "oboeStreamState=DISCONNECTED result=%s",
            oboe::convertToText(result)
        );
    }

    /**
     * Open the Oboe output stream and query negotiated HAL sample rate & channels.
     */
    oboe::Result openStream(int32_t preferredSampleRate, int32_t channelCount) {
        // Close any previous stream safely OUTSIDE the control lock before opening a new one.
        close();

        std::shared_ptr<oboe::AudioStream> opened;
        oboe::AudioStreamBuilder builder;
        builder.setDirection(oboe::Direction::Output)
               ->setPerformanceMode(oboe::PerformanceMode::LowLatency)
               ->setSharingMode(oboe::SharingMode::Shared)
               ->setFormat(oboe::AudioFormat::Float)
               ->setChannelCount(channelCount)
               ->setSampleRate(preferredSampleRate)
               ->setCallback(this)
               ->setUsage(oboe::Usage::Media)
               ->setContentType(oboe::ContentType::Music)
               ->setFramesPerCallback(0);

        oboe::Result result = builder.openStream(opened);
        if (result != oboe::Result::OK || !opened) {
            __android_log_print(
                ANDROID_LOG_ERROR,
                "KiloEngine",
                "oboeStreamState=OPEN_FAILED preferredRate=%d result=%s",
                preferredSampleRate,
                oboe::convertToText(result)
            );
            return result == oboe::Result::OK ? oboe::Result::ErrorNull : result;
        }

        const int32_t negRate = opened->getSampleRate();
        const int32_t negChannels = opened->getChannelCount();
        negotiatedSampleRate_.store(negRate > 0 ? negRate : preferredSampleRate, std::memory_order_release);
        negotiatedChannels_.store(negChannels > 0 ? negChannels : channelCount, std::memory_order_release);
        needsReopen_.store(false, std::memory_order_release);

        {
            std::lock_guard<std::mutex> lock(controlMutex_);
            stream_ = std::move(opened);
        }
        state_.store(State::Open, std::memory_order_release);
        __android_log_print(
            ANDROID_LOG_INFO,
            "KiloEngine",
            "oboeStreamState=OPEN negotiatedRate=%d ch=%d api=%d",
            negotiatedSampleRate_.load(std::memory_order_relaxed),
            negotiatedChannels_.load(std::memory_order_relaxed),
            static_cast<int>(getAudioApi())
        );
        return oboe::Result::OK;
    }

    /**
     * Start the audio stream using a local shared_ptr snapshot.
     */
    oboe::Result start() {
        std::shared_ptr<oboe::AudioStream> local;
        {
            std::lock_guard<std::mutex> lock(controlMutex_);
            local = stream_;
        }
        if (!local) return oboe::Result::ErrorNull;

        oboe::Result result = local->requestStart();
        if (result == oboe::Result::OK) {
            state_.store(State::Playing, std::memory_order_release);
            __android_log_print(
                ANDROID_LOG_INFO,
                "KiloEngine",
                "oboeStreamState=PLAYING negotiatedRate=%d",
                negotiatedSampleRate_.load(std::memory_order_relaxed)
            );
        } else {
            __android_log_print(
                ANDROID_LOG_ERROR,
                "KiloEngine",
                "oboeStreamState=START_FAILED result=%s",
                oboe::convertToText(result)
            );
        }
        return result;
    }

    /**
     * Stop and close the audio stream safely following Oboe 1.11.x #2446:
     * 1. Detach shared_ptr under controlMutex_ (never locked by audio callbacks).
     * 2. Release controlMutex_.
     * 3. Explicitly call stop() and close() on the detached shared_ptr.
     * 4. Let local shared_ptr drop outside any mutex.
     */
    void close() {
        std::shared_ptr<oboe::AudioStream> local;
        {
            std::lock_guard<std::mutex> lock(controlMutex_);
            local.swap(stream_);
        }
        if (local) {
            const oboe::Result stopRes = local->stop();
            const oboe::Result closeRes = local->close();
            state_.store(State::Closed, std::memory_order_release);
            __android_log_print(
                ANDROID_LOG_INFO,
                "KiloEngine",
                "oboeStreamState=CLOSED stop=%s close=%s",
                oboe::convertToText(stopRes),
                oboe::convertToText(closeRes)
            );
        } else {
            state_.store(State::Closed, std::memory_order_release);
        }
        // `local` is released here — outside every mutex.
    }

    bool isOpen() const {
        const State s = state_.load(std::memory_order_acquire);
        return s == State::Open || s == State::Playing;
    }

    bool isPlaying() const {
        return state_.load(std::memory_order_acquire) == State::Playing;
    }

    bool needsReopen() const {
        return needsReopen_.load(std::memory_order_acquire);
    }

    State getState() const {
        return state_.load(std::memory_order_acquire);
    }

    int32_t getNegotiatedSampleRate() const {
        return negotiatedSampleRate_.load(std::memory_order_acquire);
    }

    int32_t getNegotiatedChannelCount() const {
        return negotiatedChannels_.load(std::memory_order_acquire);
    }

    oboe::AudioApi getAudioApi() {
        std::shared_ptr<oboe::AudioStream> local;
        {
            std::lock_guard<std::mutex> lock(controlMutex_);
            local = stream_;
        }
        return local ? local->getAudioApi() : oboe::AudioApi::Unspecified;
    }

private:
    NativeMixer& mixer_;
    std::mutex controlMutex_; // Only used by control threads; NEVER locked in onAudioReady/onErrorAfterClose!
    std::shared_ptr<oboe::AudioStream> stream_;
    std::atomic<State> state_{State::Closed};
    std::atomic<bool> needsReopen_{false};
    std::atomic<int32_t> negotiatedSampleRate_{48000};
    std::atomic<int32_t> negotiatedChannels_{2};
};
