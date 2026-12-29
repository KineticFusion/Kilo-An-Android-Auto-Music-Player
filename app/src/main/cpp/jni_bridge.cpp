#include <jni.h>
#include "native_mixer.h"
#include "fat_llama_upscaler.h"
#include "dsp_suite.h"
#include "flac_codec.h"
#include <android/log.h>
#include <vector>

#define LOG_TAG "KiloJNI"
#define LOGD(...) __android_log_print(ANDROID_LOG_DEBUG, LOG_TAG, __VA_ARGS__)
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, LOG_TAG, __VA_ARGS__)

// Global mixer & DSP instances
static NativeMixer* gMixer = nullptr;
static std::mutex gMixerMutex;
static FatLlamaUpscaler gUpscaler;
static DspSuiteProcessor gDspSuite;
static std::mutex gDspMutex;

// Deck IDs matching Kotlin enum
enum JniDeckId { JNI_DECK_A = 0, JNI_DECK_B = 1 };

extern "C" {

JNIEXPORT jboolean JNICALL
Java_com_example_kilo_playback_NativeAudioEngine_nativeInit(JNIEnv* env, jclass clazz,
                                                            jint sampleRate, jint channelCount) {
    (void)env;
    (void)clazz;
    std::lock_guard<std::mutex> lock(gMixerMutex);
    if (gMixer) {
        LOGD("NativeAudioEngine already initialized");
        return JNI_TRUE;
    }

    gMixer = new NativeMixer();
    // Zero-Idle: initialize mixer lazily without spinning Oboe stream until playback starts!
    bool success = gMixer->initialize(sampleRate, channelCount, /* openStreamImmediately = */ false);
    if (!success) {
        delete gMixer;
        gMixer = nullptr;
        LOGE("NativeAudioEngine initialization failed");
        return JNI_FALSE;
    }
    LOGD("NativeAudioEngine initialized lazily (Zero-Idle ready)");
    return JNI_TRUE;
}

JNIEXPORT jboolean JNICALL
Java_com_example_kilo_playback_NativeAudioEngine_nativeEnsureStreamStarted(JNIEnv* env, jclass clazz) {
    (void)env;
    (void)clazz;
    std::lock_guard<std::mutex> lock(gMixerMutex);
    if (!gMixer) return JNI_FALSE;
    return gMixer->ensureStreamStarted() ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jboolean JNICALL
Java_com_example_kilo_playback_NativeAudioEngine_nativeSuspendIfIdle(JNIEnv* env, jclass clazz, jlong idleGraceMs) {
    (void)env;
    (void)clazz;
    std::lock_guard<std::mutex> lock(gMixerMutex);
    if (!gMixer) return JNI_FALSE;
    return gMixer->suspendStreamIfIdle(static_cast<int64_t>(idleGraceMs)) ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT void JNICALL
Java_com_example_kilo_playback_NativeAudioEngine_nativeNotifyPlaybackActive(JNIEnv* env, jclass clazz, jboolean active) {
    (void)env;
    (void)clazz;
    if (!gMixer) return;
    gMixer->notifyPlaybackActive(active == JNI_TRUE);
}

JNIEXPORT jint JNICALL
Java_com_example_kilo_playback_NativeAudioEngine_nativeGetOboeState(JNIEnv* env, jclass clazz) {
    (void)env;
    (void)clazz;
    if (!gMixer) return 0; // Closed
    return gMixer->getOboeState();
}

JNIEXPORT void JNICALL
Java_com_example_kilo_playback_NativeAudioEngine_nativeCancelCrossfade(JNIEnv* env, jclass clazz) {
    (void)env;
    (void)clazz;
    if (!gMixer) return;
    gMixer->cancelCrossfade();
}

JNIEXPORT void JNICALL
Java_com_example_kilo_playback_NativeAudioEngine_nativeSetBitPerfectBypass(JNIEnv* env, jclass clazz, jboolean bypass) {
    (void)env;
    (void)clazz;
    if (!gMixer) return;
    gMixer->setBitPerfectBypass(bypass == JNI_TRUE);
}

JNIEXPORT jint JNICALL
Java_com_example_kilo_playback_NativeAudioEngine_nativePushPcm16(JNIEnv* env, jclass clazz,
                                                                 jint deckId, jshortArray buffer,
                                                                 jint numFrames) {
    (void)clazz;
    if (!gMixer || !buffer || numFrames <= 0) return 0;
    void* elements = env->GetPrimitiveArrayCritical(buffer, nullptr);
    if (!elements) return -1;
    DeckId deck = (deckId == JNI_DECK_A) ? DeckId::A : DeckId::B;
    size_t written = gMixer->pushPcm16(deck, static_cast<const int16_t*>(elements), static_cast<size_t>(numFrames));
    env->ReleasePrimitiveArrayCritical(buffer, elements, JNI_ABORT);
    return static_cast<jint>(written);
}

JNIEXPORT void JNICALL
Java_com_example_kilo_playback_NativeAudioEngine_nativeRelease(JNIEnv* env, jclass clazz) {
    std::lock_guard<std::mutex> lock(gMixerMutex);
    if (gMixer) {
        gMixer->shutdown();
        delete gMixer;
        gMixer = nullptr;
        LOGD("NativeAudioEngine released");
    }
}

JNIEXPORT jint JNICALL
Java_com_example_kilo_playback_NativeAudioEngine_nativePushPcm(JNIEnv* env, jclass clazz,
                                                                jint deckId, jfloatArray buffer,
                                                                jint numFrames) {
    if (!gMixer) {
        LOGE("nativePushPcm: mixer not initialized");
        return -1;
    }

    if (!buffer || numFrames <= 0) {
        return 0;
    }

    // Get direct access to float array (no copy if possible)
    void* elements = env->GetPrimitiveArrayCritical(buffer, nullptr);
    if (!elements) {
        LOGE("nativePushPcm: GetPrimitiveArrayCritical failed");
        return -1;
    }

    DeckId deck = (deckId == JNI_DECK_A) ? DeckId::A : DeckId::B;
    size_t written = gMixer->pushPcm(deck, static_cast<jfloat*>(elements), static_cast<size_t>(numFrames));

    env->ReleasePrimitiveArrayCritical(buffer, elements, JNI_ABORT); // No copy back needed

    return static_cast<jint>(written);
}

JNIEXPORT void JNICALL
Java_com_example_kilo_playback_NativeAudioEngine_nativeStartCrossfade(JNIEnv* env, jclass clazz,
                                                                       jlong durationFrames,
                                                                       jboolean enableAutomixEq) {
    if (!gMixer) {
        LOGE("nativeStartCrossfade: mixer not initialized");
        return;
    }

    gMixer->startCrossfade(static_cast<size_t>(durationFrames), enableAutomixEq);
}

JNIEXPORT void JNICALL
Java_com_example_kilo_playback_NativeAudioEngine_nativeStopDeck(JNIEnv* env, jclass clazz,
                                                                 jint deckId) {
    if (!gMixer) {
        LOGE("nativeStopDeck: mixer not initialized");
        return;
    }

    DeckId deck = (deckId == JNI_DECK_A) ? DeckId::A : DeckId::B;
    gMixer->stopDeck(deck);
}

JNIEXPORT jboolean JNICALL
Java_com_example_kilo_playback_NativeAudioEngine_nativeIsCrossfading(JNIEnv* env, jclass clazz) {
    if (!gMixer) return JNI_FALSE;
    return gMixer->isCrossfading() ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jfloat JNICALL
Java_com_example_kilo_playback_NativeAudioEngine_nativeGetFillRatio(JNIEnv* env, jclass clazz,
                                                                     jint deckId) {
    if (!gMixer) return 0.0f;
    DeckId deck = (deckId == JNI_DECK_A) ? DeckId::A : DeckId::B;
    return gMixer->getFillRatio(deck);
}

JNIEXPORT jint JNICALL
Java_com_example_kilo_playback_NativeAudioEngine_nativeGetAvailableFrames(JNIEnv* env, jclass clazz,
                                                                           jint deckId) {
    if (!gMixer) return 0;
    DeckId deck = (deckId == JNI_DECK_A) ? DeckId::A : DeckId::B;
    return static_cast<jint>(gMixer->getAvailableFrames(deck));
}

JNIEXPORT jint JNICALL
Java_com_example_kilo_playback_NativeAudioEngine_nativeGetSampleRate(JNIEnv* env, jclass clazz) {
    if (!gMixer) return 48000;
    return gMixer->getSampleRate();
}

JNIEXPORT void JNICALL
Java_com_example_kilo_playback_NativeAudioEngine_nativeSetVocalLevel(JNIEnv* env, jclass clazz,
                                                                     jfloat level) {
    if (!gMixer) {
        LOGE("nativeSetVocalLevel: mixer not initialized");
        return;
    }
    gMixer->setVocalLevel(level);
}

JNIEXPORT void JNICALL
Java_com_example_kilo_playback_NativeAudioEngine_nativeConfigureUpscaler(
        JNIEnv* env, jclass clazz, jint sourceRate, jboolean bitPerfectPassthrough, jboolean enabled) {
    (void)env;
    (void)clazz;
    const int32_t outRate = gMixer ? gMixer->getSampleRate() : 48000;
    {
        std::lock_guard<std::mutex> lock(gDspMutex);
        gUpscaler.configure(sourceRate, bitPerfectPassthrough == JNI_TRUE, enabled == JNI_TRUE, outRate);
        gDspSuite.configure(outRate > 0 ? outRate : 48000);
    }
    if (gMixer) {
        gMixer->configureUpscaler(sourceRate, bitPerfectPassthrough == JNI_TRUE, enabled == JNI_TRUE);
    }
}

JNIEXPORT void JNICALL
Java_com_example_kilo_playback_NativeAudioEngine_nativeProcessDspBlock(
        JNIEnv* env, jclass clazz, jfloatArray stereoInterleaved, jint numFrames) {
    (void)clazz;
    if (!stereoInterleaved || numFrames <= 0) return;
    std::lock_guard<std::mutex> lock(gDspMutex);
    void* ptr = env->GetPrimitiveArrayCritical(stereoInterleaved, nullptr);
    if (!ptr) return;
    float* samples = static_cast<float*>(ptr);
    gUpscaler.processInPlace(samples, numFrames);
    gDspSuite.processInPlace(samples, numFrames);
    env->ReleasePrimitiveArrayCritical(stereoInterleaved, ptr, 0);
}

JNIEXPORT void JNICALL
Java_com_example_kilo_playback_NativeAudioEngine_nativeSetAudioLabEqBand(
        JNIEnv* env, jclass clazz, jint band, jfloat gainDb) {
    (void)env;
    (void)clazz;
    {
        std::lock_guard<std::mutex> lock(gDspMutex);
        gDspSuite.setEqBandDb(band, gainDb);
    }
    if (gMixer) gMixer->setEqBandDb(band, gainDb);
}

JNIEXPORT void JNICALL
Java_com_example_kilo_playback_NativeAudioEngine_nativeSetAudioLabReverb(
        JNIEnv* env, jclass clazz, jfloat mix) {
    (void)env;
    (void)clazz;
    {
        std::lock_guard<std::mutex> lock(gDspMutex);
        gDspSuite.setReverbMix(mix);
    }
    if (gMixer) gMixer->setReverbMix(mix);
}

JNIEXPORT void JNICALL
Java_com_example_kilo_playback_NativeAudioEngine_nativeSetAudioLabVibe(
        JNIEnv* env, jclass clazz, jint presetId) {
    (void)env;
    (void)clazz;
    {
        std::lock_guard<std::mutex> lock(gDspMutex);
        gDspSuite.setVibePreset(presetId);
    }
    if (gMixer) gMixer->setVibePreset(presetId);
}

JNIEXPORT void JNICALL
Java_com_example_kilo_playback_NativeAudioEngine_nativeSetHighwayBoostDb(
        JNIEnv* env, jclass clazz, jfloat boostDb) {
    (void)env;
    (void)clazz;
    {
        std::lock_guard<std::mutex> lock(gDspMutex);
        gDspSuite.setHighwayBoostDb(boostDb);
    }
    if (gMixer) gMixer->setHighwayBoostDb(boostDb);
}

JNIEXPORT jboolean JNICALL
Java_com_example_kilo_playback_NativeAudioEngine_nativeExportUpscaledFlac(
        JNIEnv* env, jclass clazz,
        jstring outPath, jfloatArray stereo48k, jint numFrames,
        jstring title, jstring artist, jstring album, jstring isrc,
        jbyteArray coverArt) {
    if (!outPath || !stereo48k || numFrames <= 0) return JNI_FALSE;
    auto toStr = [&](jstring js) -> std::string {
        if (!js) return "";
        const char* chars = env->GetStringUTFChars(js, nullptr);
        std::string s = chars ? chars : "";
        if (chars) env->ReleaseStringUTFChars(js, chars);
        return s;
    };
    const std::string pathStr = toStr(outPath);
    const std::string titleStr = toStr(title);
    const std::string artistStr = toStr(artist);
    const std::string albumStr = toStr(album);
    const std::string isrcStr = toStr(isrc);

    jfloat* inPtr = env->GetFloatArrayElements(stereo48k, nullptr);
    if (!inPtr) return JNI_FALSE;
    std::vector<float> upscaled96k(static_cast<size_t>(numFrames) * 2 * 2);
    FatLlamaUpscaler offlineUpscaler;
    offlineUpscaler.configure(48000, false, true);
    offlineUpscaler.upscaleBuffer2x(inPtr, numFrames, upscaled96k.data());
    env->ReleaseFloatArrayElements(stereo48k, inPtr, JNI_ABORT);

    const jsize rawArtLen = coverArt ? env->GetArrayLength(coverArt) : 0;
    const bool embedArt = coverArt != nullptr && rawArtLen > 0 && rawArtLen <= 1048576;
    jbyte* artPtr = embedArt ? env->GetByteArrayElements(coverArt, nullptr) : nullptr;
    const jsize artLen = embedArt ? rawArtLen : 0;

    const bool ok = kilo_flac::writeFlac24Bit96kHz(
        pathStr,
        upscaled96k.data(),
        numFrames * 2,
        titleStr,
        artistStr,
        albumStr,
        isrcStr,
        reinterpret_cast<const uint8_t*>(artPtr),
        static_cast<int32_t>(artLen)
    );
    if (artPtr) env->ReleaseByteArrayElements(coverArt, artPtr, JNI_ABORT);
    return ok ? JNI_TRUE : JNI_FALSE;
}

namespace {
struct FlacStreamSession {
    FatLlamaUpscaler upscaler;
    kilo_flac::StreamingFlacWriter writer;
    std::vector<float> scratchIn;
    std::vector<float> scratch2x;
};
} // namespace

JNIEXPORT jlong JNICALL
Java_com_example_kilo_playback_NativeAudioEngine_nativeBeginUpscaledFlac(
        JNIEnv* env, jclass clazz,
        jstring outPath, jint sourceSampleRate,
        jstring title, jstring artist, jstring album, jstring isrc,
        jbyteArray coverArt) {
    if (!outPath) return 0L;
    auto toStr = [&](jstring js) -> std::string {
        if (!js) return "";
        const char* chars = env->GetStringUTFChars(js, nullptr);
        std::string s = chars ? chars : "";
        if (chars) env->ReleaseStringUTFChars(js, chars);
        return s;
    };
    const std::string pathStr = toStr(outPath);
    const std::string titleStr = toStr(title);
    const std::string artistStr = toStr(artist);
    const std::string albumStr = toStr(album);
    const std::string isrcStr = toStr(isrc);

    const jsize rawArtLen = coverArt ? env->GetArrayLength(coverArt) : 0;
    const bool embedArt = coverArt != nullptr && rawArtLen > 0 && rawArtLen <= 1048576;
    jbyte* artPtr = embedArt ? env->GetByteArrayElements(coverArt, nullptr) : nullptr;
    const jsize artLen = embedArt ? rawArtLen : 0;

    auto* session = new (std::nothrow) FlacStreamSession();
    if (!session) {
        if (artPtr) env->ReleaseByteArrayElements(coverArt, artPtr, JNI_ABORT);
        return 0L;
    }
    const int32_t srIn = (sourceSampleRate > 0) ? sourceSampleRate : 48000;
    const int32_t srOut = (srIn == 44100) ? 88200 : 96000;
    session->upscaler.configure(srIn, false, true);
    const bool opened = session->writer.open(
        pathStr, srOut, titleStr, artistStr, albumStr, isrcStr,
        reinterpret_cast<const uint8_t*>(artPtr), static_cast<int32_t>(artLen)
    );
    if (artPtr) env->ReleaseByteArrayElements(coverArt, artPtr, JNI_ABORT);
    if (!opened) {
        delete session;
        return 0L;
    }
    return reinterpret_cast<jlong>(session);
}

JNIEXPORT jboolean JNICALL
Java_com_example_kilo_playback_NativeAudioEngine_nativeWriteUpscaledFlacChunk(
        JNIEnv* env, jclass clazz,
        jlong handle, jfloatArray stereoPcm, jint numFrames) {
    auto* session = reinterpret_cast<FlacStreamSession*>(handle);
    if (!session || !stereoPcm || numFrames <= 0) return JNI_FALSE;
    jfloat* inPtr = env->GetFloatArrayElements(stereoPcm, nullptr);
    if (!inPtr) return JNI_FALSE;
    const size_t outFloats = static_cast<size_t>(numFrames) * 4;
    if (session->scratch2x.size() < outFloats) {
        session->scratch2x.resize(outFloats);
    }
    session->upscaler.upscaleBuffer2x(inPtr, numFrames, session->scratch2x.data());
    env->ReleaseFloatArrayElements(stereoPcm, inPtr, JNI_ABORT);
    return session->writer.writeFrames(session->scratch2x.data(), numFrames * 2) ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jboolean JNICALL
Java_com_example_kilo_playback_NativeAudioEngine_nativeWriteUpscaledFlacChunkPcm16(
        JNIEnv* env, jclass clazz,
        jlong handle, jshortArray stereoPcm16, jint numFrames) {
    auto* session = reinterpret_cast<FlacStreamSession*>(handle);
    if (!session || !stereoPcm16 || numFrames <= 0) return JNI_FALSE;
    const size_t inSamples = static_cast<size_t>(numFrames) * 2;
    if (session->scratchIn.size() < inSamples) {
        session->scratchIn.resize(inSamples);
    }
    const size_t outFloats = static_cast<size_t>(numFrames) * 4;
    if (session->scratch2x.size() < outFloats) {
        session->scratch2x.resize(outFloats);
    }
    jshort* inPtr = env->GetShortArrayElements(stereoPcm16, nullptr);
    if (!inPtr) return JNI_FALSE;
    float* dst = session->scratchIn.data();
    constexpr float kInvScale = 1.0f / 32768.0f;
    for (size_t i = 0; i < inSamples; ++i) {
        dst[i] = static_cast<float>(inPtr[i]) * kInvScale;
    }
    env->ReleaseShortArrayElements(stereoPcm16, inPtr, JNI_ABORT);
    session->upscaler.upscaleBuffer2x(dst, numFrames, session->scratch2x.data());
    return session->writer.writeFrames(session->scratch2x.data(), numFrames * 2) ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jboolean JNICALL
Java_com_example_kilo_playback_NativeAudioEngine_nativeFinishUpscaledFlac(
        JNIEnv* env, jclass clazz, jlong handle) {
    auto* session = reinterpret_cast<FlacStreamSession*>(handle);
    if (!session) return JNI_FALSE;
    const bool ok = session->writer.close();
    delete session;
    return ok ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT void JNICALL
Java_com_example_kilo_playback_NativeAudioEngine_nativeAbortUpscaledFlac(
        JNIEnv* env, jclass clazz, jlong handle) {
    auto* session = reinterpret_cast<FlacStreamSession*>(handle);
    if (!session) return;
    session->writer.close();
    delete session;
}

} // extern "C"