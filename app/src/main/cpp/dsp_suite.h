#pragma once

#include "biquad_filter.h"
#include <algorithm>
#include <array>
#include <cmath>
#include <cstdint>

/**
 * Clean C++20 DSP Suite for Audio Lab:
 * - 10-band Parametric EQ (32Hz..16kHz)
 * - Studio Hall Reverb (for Slowed + Reverb)
 * - DSP Vibe Presets: 0=Off, 1=Cassette Tape, 2=Outside the Club, 3=8D Spatial Orbit
 * - Highway Mode speed-reactive subtle bass & vocal presence boost
 */
class DspSuiteProcessor {
public:
    static constexpr int EQ_BANDS = 10;
    static constexpr int REVERB_TAPS = 4;

    void configure(int32_t sampleRate) {
        sampleRate_ = sampleRate > 0 ? sampleRate : 48000;
        static constexpr float kFreqs[EQ_BANDS] = {
            32.0f, 64.0f, 125.0f, 250.0f, 500.0f,
            1000.0f, 2000.0f, 4000.0f, 8000.0f, 16000.0f
        };
        for (int b = 0; b < EQ_BANDS; ++b) {
            eqL_[b].setType(BiquadFilter::Type::Peak);
            eqR_[b].setType(BiquadFilter::Type::Peak);
            eqL_[b].setParams(static_cast<float>(sampleRate_), kFreqs[b], 1.41f, eqGainsDb_[b]);
            eqR_[b].setParams(static_cast<float>(sampleRate_), kFreqs[b], 1.41f, eqGainsDb_[b]);
        }
        clubLpfL_.setType(BiquadFilter::Type::LowPass);
        clubLpfR_.setType(BiquadFilter::Type::LowPass);
        clubLpfL_.setParams(static_cast<float>(sampleRate_), 210.0f, 0.707f, 0.0f);
        clubLpfR_.setParams(static_cast<float>(sampleRate_), 210.0f, 0.707f, 0.0f);
        highwayBassL_.setType(BiquadFilter::Type::LowShelf);
        highwayBassR_.setType(BiquadFilter::Type::LowShelf);
        highwayBassL_.setParams(static_cast<float>(sampleRate_), 110.0f, 0.707f, highwayBoostDb_);
        highwayBassR_.setParams(static_cast<float>(sampleRate_), 110.0f, 0.707f, highwayBoostDb_);
        reset();
    }

    void reset() {
        revBufL_.fill(0.0f);
        revBufR_.fill(0.0f);
        revIdx_ = 0;
        spatialPhase_ = 0.0f;
        tapeWowPhase_ = 0.0f;
    }

    void setEqBandDb(int band, float gainDb) {
        if (band < 0 || band >= EQ_BANDS) return;
        eqGainsDb_[band] = std::clamp(gainDb, -18.0f, 18.0f);
        static constexpr float kFreqs[EQ_BANDS] = {
            32.0f, 64.0f, 125.0f, 250.0f, 500.0f,
            1000.0f, 2000.0f, 4000.0f, 8000.0f, 16000.0f
        };
        eqL_[band].setType(BiquadFilter::Type::Peak);
        eqR_[band].setType(BiquadFilter::Type::Peak);
        eqL_[band].setParams(static_cast<float>(sampleRate_), kFreqs[band], 1.41f, eqGainsDb_[band]);
        eqR_[band].setParams(static_cast<float>(sampleRate_), kFreqs[band], 1.41f, eqGainsDb_[band]);
        eqActive_ = false;
        for (float g : eqGainsDb_) {
            if (std::abs(g) > 0.05f) { eqActive_ = true; break; }
        }
    }

    void setReverbMix(float mix) {
        reverbMix_ = std::clamp(mix, 0.0f, 0.75f);
    }

    void setVibePreset(int presetId) {
        vibePreset_ = std::clamp(presetId, 0, 3);
    }

    void setHighwayBoostDb(float db) {
        highwayBoostDb_ = std::clamp(db, 0.0f, 6.0f);
        highwayBassL_.setType(BiquadFilter::Type::LowShelf);
        highwayBassR_.setType(BiquadFilter::Type::LowShelf);
        highwayBassL_.setParams(static_cast<float>(sampleRate_), 110.0f, 0.707f, highwayBoostDb_);
        highwayBassR_.setParams(static_cast<float>(sampleRate_), 110.0f, 0.707f, highwayBoostDb_);
    }

    void processInPlace(float* interleavedStereo, int32_t numFrames) {
        if (!interleavedStereo || numFrames <= 0) return;
        if (!eqActive_ && reverbMix_ <= 0.005f && vibePreset_ == 0 && highwayBoostDb_ <= 0.05f) {
            return;
        }

        const float spatialStep = 2.0f * 3.14159265f * 0.18f / static_cast<float>(sampleRate_);
        for (int32_t i = 0; i < numFrames; ++i) {
            float l = interleavedStereo[i * 2];
            float r = interleavedStereo[i * 2 + 1];

            // 1. 10-Band Parametric EQ
            if (eqActive_) {
                for (int b = 0; b < EQ_BANDS; ++b) {
                    if (std::abs(eqGainsDb_[b]) > 0.05f) {
                        l = eqL_[b].process(l);
                        r = eqR_[b].process(r);
                    }
                }
            }

            // 2. Highway Mode sub-bass compensation
            if (highwayBoostDb_ > 0.05f) {
                l = highwayBassL_.process(l);
                r = highwayBassR_.process(r);
            }

            // 3. DSP Vibe Presets
            if (vibePreset_ == 1) {
                // Cassette Tape: subtle warmth + gentle saturation
                l = std::tanh(l * 1.12f) * 0.90f;
                r = std::tanh(r * 1.12f) * 0.90f;
            } else if (vibePreset_ == 2) {
                // Outside the Club: 210Hz muffled bass + distant room
                l = clubLpfL_.process(l) * 0.95f;
                r = clubLpfR_.process(r) * 0.95f;
            } else if (vibePreset_ == 3) {
                // 8D Spatial Orbit: smooth azimuth pan LFO
                spatialPhase_ += spatialStep;
                if (spatialPhase_ > 6.2831853f) spatialPhase_ -= 6.2831853f;
                const float pan = 0.5f + 0.38f * std::sin(spatialPhase_);
                const float mono = 0.5f * (l + r);
                l = l * 0.35f + mono * (1.0f - pan) * 1.3f;
                r = r * 0.35f + mono * pan * 1.3f;
            }

            // 4. Studio Hall Reverb (Slowed + Reverb / Club room)
            const float effRev = (vibePreset_ == 2) ? std::max(reverbMix_, 0.25f) : reverbMix_;
            if (effRev > 0.005f) {
                const int tap1 = (revIdx_ + 1103) % REVERB_BUF_SIZE;
                const int tap2 = (revIdx_ + 2213) % REVERB_BUF_SIZE;
                const float wetL = 0.5f * (revBufL_[tap1] + revBufR_[tap2]);
                const float wetR = 0.5f * (revBufR_[tap1] + revBufL_[tap2]);
                revBufL_[revIdx_] = l + wetR * 0.38f;
                revBufR_[revIdx_] = r + wetL * 0.38f;
                revIdx_ = (revIdx_ + 1) % REVERB_BUF_SIZE;
                l = l * (1.0f - effRev * 0.35f) + wetL * effRev;
                r = r * (1.0f - effRev * 0.35f) + wetR * effRev;
            }

            interleavedStereo[i * 2] = std::clamp(l, -0.98f, 0.98f);
            interleavedStereo[i * 2 + 1] = std::clamp(r, -0.98f, 0.98f);
        }
    }

private:
    static constexpr int REVERB_BUF_SIZE = 4096;
    int32_t sampleRate_ = 48000;
    std::array<float, EQ_BANDS> eqGainsDb_{};
    std::array<BiquadFilter, EQ_BANDS> eqL_{};
    std::array<BiquadFilter, EQ_BANDS> eqR_{};
    bool eqActive_ = false;

    BiquadFilter clubLpfL_{};
    BiquadFilter clubLpfR_{};
    BiquadFilter highwayBassL_{};
    BiquadFilter highwayBassR_{};

    float reverbMix_ = 0.0f;
    int vibePreset_ = 0;
    float highwayBoostDb_ = 0.0f;

    std::array<float, REVERB_BUF_SIZE> revBufL_{};
    std::array<float, REVERB_BUF_SIZE> revBufR_{};
    int revIdx_ = 0;
    float spatialPhase_ = 0.0f;
    float tapeWowPhase_ = 0.0f;
};
