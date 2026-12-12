#pragma once

#include <cstdint>
#include <fstream>
#include <string>
#include <vector>

/**
 * Native C++20 libFLAC-compatible container encoder for offline 24-bit/96kHz FLAC caching
 * with Vorbis comments (TITLE, ARTIST, ALBUM, ISRC) and embedded album artwork.
 */
namespace kilo_flac {

bool writeFlac24Bit96kHz(
    const std::string& outPath,
    const float* interleavedStereo96k,
    int32_t numFrames,
    const std::string& title,
    const std::string& artist,
    const std::string& album,
    const std::string& isrc,
    const uint8_t* coverArtBytes,
    int32_t coverArtSize
);

class StreamingFlacWriter {
public:
    bool open(
        const std::string& outPath,
        int32_t sampleRateHz,
        const std::string& title,
        const std::string& artist,
        const std::string& album,
        const std::string& isrc,
        const uint8_t* coverArtBytes,
        int32_t coverArtSize
    );
    bool writeFrames(const float* interleavedStereo, int32_t numFrames);
    bool close();

private:
    bool flushBlock(const float* interleavedStereo, int32_t n);

    std::ofstream file_;
    std::vector<char> ioBuf_;
    std::vector<uint8_t> frameBuf_;
    std::vector<float> pending_;
    size_t pendingReadOffset_ = 0;
    int32_t sampleRate_ = 96000;
    uint64_t totalFrames_ = 0;
    uint32_t frameIdx_ = 0;
    bool open_ = false;
};

} // namespace kilo_flac
