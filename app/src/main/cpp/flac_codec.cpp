#include "flac_codec.h"
#include <algorithm>
#include <array>
#include <cmath>
#include <fstream>
#include <vector>

namespace kilo_flac {

namespace {

inline void writeBe16(std::vector<uint8_t>& out, uint16_t v) {
    out.push_back(static_cast<uint8_t>((v >> 8) & 0xFF));
    out.push_back(static_cast<uint8_t>(v & 0xFF));
}

inline void writeBe24(std::vector<uint8_t>& out, uint32_t v) {
    out.push_back(static_cast<uint8_t>((v >> 16) & 0xFF));
    out.push_back(static_cast<uint8_t>((v >> 8) & 0xFF));
    out.push_back(static_cast<uint8_t>(v & 0xFF));
}

inline void writeBe32(std::vector<uint8_t>& out, uint32_t v) {
    out.push_back(static_cast<uint8_t>((v >> 24) & 0xFF));
    out.push_back(static_cast<uint8_t>((v >> 16) & 0xFF));
    out.push_back(static_cast<uint8_t>((v >> 8) & 0xFF));
    out.push_back(static_cast<uint8_t>(v & 0xFF));
}

inline void writeLe32(std::vector<uint8_t>& out, uint32_t v) {
    out.push_back(static_cast<uint8_t>(v & 0xFF));
    out.push_back(static_cast<uint8_t>((v >> 8) & 0xFF));
    out.push_back(static_cast<uint8_t>((v >> 16) & 0xFF));
    out.push_back(static_cast<uint8_t>((v >> 24) & 0xFF));
}

uint8_t crc8(const uint8_t* data, size_t len) {
    uint8_t crc = 0;
    for (size_t i = 0; i < len; ++i) {
        crc ^= data[i];
        for (int b = 0; b < 8; ++b) {
            crc = (crc & 0x80) ? static_cast<uint8_t>((crc << 1) ^ 0x07) : static_cast<uint8_t>(crc << 1);
        }
    }
    return crc;
}

constexpr std::array<uint16_t, 256> makeCrc16Table() {
    std::array<uint16_t, 256> table{};
    for (uint32_t i = 0; i < 256; ++i) {
        uint16_t crc = static_cast<uint16_t>(i << 8);
        for (int b = 0; b < 8; ++b) {
            crc = (crc & 0x8000) ? static_cast<uint16_t>((crc << 1) ^ 0x8005) : static_cast<uint16_t>(crc << 1);
        }
        table[i] = crc;
    }
    return table;
}

constexpr auto kCrc16Table0 = makeCrc16Table();

constexpr std::array<std::array<uint16_t, 256>, 4> makeCrc16Slice4Tables() {
    std::array<std::array<uint16_t, 256>, 4> t{};
    t[0] = kCrc16Table0;
    for (uint32_t i = 0; i < 256; ++i) {
        uint16_t c1 = t[0][i];
        t[1][i] = static_cast<uint16_t>((c1 << 8) ^ t[0][c1 >> 8]);
        uint16_t c2 = t[1][i];
        t[2][i] = static_cast<uint16_t>((c2 << 8) ^ t[0][c2 >> 8]);
        uint16_t c3 = t[2][i];
        t[3][i] = static_cast<uint16_t>((c3 << 8) ^ t[0][c3 >> 8]);
    }
    return t;
}

constexpr auto kCrc16Slice4 = makeCrc16Slice4Tables();

uint16_t crc16(const uint8_t* data, size_t len) {
    uint16_t crc = 0;
    size_t i = 0;
    while (i + 4 <= len) {
        const uint16_t hi = static_cast<uint16_t>(crc >> 8);
        const uint16_t lo = static_cast<uint16_t>(crc & 0xFF);
        crc = static_cast<uint16_t>(
            kCrc16Slice4[3][(hi ^ data[i]) & 0xFF] ^
            kCrc16Slice4[2][(lo ^ data[i + 1]) & 0xFF] ^
            kCrc16Slice4[1][data[i + 2]] ^
            kCrc16Slice4[0][data[i + 3]]
        );
        i += 4;
    }
    while (i < len) {
        crc = static_cast<uint16_t>((crc << 8) ^ kCrc16Table0[((crc >> 8) ^ data[i]) & 0xFF]);
        ++i;
    }
    return crc;
}

void writeUtf8Uint(std::vector<uint8_t>& out, uint32_t v) {
    if (v < 0x80) {
        out.push_back(static_cast<uint8_t>(v));
    } else if (v < 0x800) {
        out.push_back(static_cast<uint8_t>(0xC0 | (v >> 6)));
        out.push_back(static_cast<uint8_t>(0x80 | (v & 0x3F)));
    } else if (v < 0x10000) {
        out.push_back(static_cast<uint8_t>(0xE0 | (v >> 12)));
        out.push_back(static_cast<uint8_t>(0x80 | ((v >> 6) & 0x3F)));
        out.push_back(static_cast<uint8_t>(0x80 | (v & 0x3F)));
    } else {
        out.push_back(static_cast<uint8_t>(0xF0 | (v >> 18)));
        out.push_back(static_cast<uint8_t>(0x80 | ((v >> 12) & 0x3F)));
        out.push_back(static_cast<uint8_t>(0x80 | ((v >> 6) & 0x3F)));
        out.push_back(static_cast<uint8_t>(0x80 | (v & 0x3F)));
    }
}

void writeBlockHeader(std::vector<uint8_t>& out, bool isLast, uint8_t type, uint32_t length) {
    out.push_back(static_cast<uint8_t>((isLast ? 0x80 : 0x00) | (type & 0x7F)));
    writeBe24(out, length);
}

} // namespace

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
) {
    if (!interleavedStereo96k || numFrames <= 0) return false;
    std::ofstream file(outPath, std::ios::binary | std::ios::trunc);
    if (!file.is_open()) return false;

    static constexpr int32_t kBlockSize = 4096;
    static constexpr int32_t kSampleRate = 96000;
    static constexpr int32_t kChannels = 2;
    static constexpr int32_t kBps = 24;

    std::vector<uint8_t> header;
    header.reserve(4096);
    header.push_back('f');
    header.push_back('L');
    header.push_back('a');
    header.push_back('C');

    // 1. STREAMINFO (34 bytes)
    writeBlockHeader(header, false, 0, 34);
    writeBe16(header, static_cast<uint16_t>(kBlockSize));
    writeBe16(header, static_cast<uint16_t>(kBlockSize));
    writeBe24(header, 0);
    writeBe24(header, 0);
    // 20-bit sampleRate (96000) | 3-bit (channels-1=1) | 5-bit (bps-1=23) | 36-bit totalSamples
    const uint64_t sr = static_cast<uint64_t>(kSampleRate);
    const uint64_t ch = static_cast<uint64_t>(kChannels - 1);
    const uint64_t bps = static_cast<uint64_t>(kBps - 1);
    const uint64_t total = static_cast<uint64_t>(numFrames);
    const uint64_t packed = (sr << 44) | (ch << 41) | (bps << 36) | (total & 0xFFFFFFFFFULL);
    for (int shift = 56; shift >= 0; shift -= 8) {
        header.push_back(static_cast<uint8_t>((packed >> shift) & 0xFF));
    }
    for (int i = 0; i < 16; ++i) header.push_back(0); // MD5 optional

    // 2. VORBIS_COMMENT (type 4)
    std::vector<std::string> comments;
    if (!title.empty()) comments.push_back("TITLE=" + title);
    if (!artist.empty()) comments.push_back("ARTIST=" + artist);
    if (!album.empty()) comments.push_back("ALBUM=" + album);
    if (!isrc.empty()) comments.push_back("ISRC=" + isrc);
    comments.push_back("ENCODER=KILO FatLlama-24bit-96kHz");

    const std::string vendor = "KILO Native FLAC";
    std::vector<uint8_t> vorbis;
    writeLe32(vorbis, static_cast<uint32_t>(vendor.size()));
    vorbis.insert(vorbis.end(), vendor.begin(), vendor.end());
    writeLe32(vorbis, static_cast<uint32_t>(comments.size()));
    for (const auto& c : comments) {
        writeLe32(vorbis, static_cast<uint32_t>(c.size()));
        vorbis.insert(vorbis.end(), c.begin(), c.end());
    }
    const bool hasPic = (coverArtBytes != nullptr && coverArtSize > 0);
    writeBlockHeader(header, !hasPic, 4, static_cast<uint32_t>(vorbis.size()));
    header.insert(header.end(), vorbis.begin(), vorbis.end());

    // 3. PICTURE (type 6) if cover art bytes provided
    if (hasPic) {
        const std::string mime = "image/jpeg";
        std::vector<uint8_t> pic;
        writeBe32(pic, 3); // Front cover
        writeBe32(pic, static_cast<uint32_t>(mime.size()));
        pic.insert(pic.end(), mime.begin(), mime.end());
        writeBe32(pic, 0); // description
        writeBe32(pic, 0);
        writeBe32(pic, 0);
        writeBe32(pic, 0);
        writeBe32(pic, 0);
        writeBe32(pic, static_cast<uint32_t>(coverArtSize));
        pic.insert(pic.end(), coverArtBytes, coverArtBytes + coverArtSize);
        writeBlockHeader(header, true, 6, static_cast<uint32_t>(pic.size()));
        header.insert(header.end(), pic.begin(), pic.end());
    }

    file.write(reinterpret_cast<const char*>(header.data()), static_cast<std::streamsize>(header.size()));

    // 4. Write verbatim 24-bit 96kHz stereo FLAC frames
    std::vector<uint8_t> frameBuf;
    frameBuf.reserve(kBlockSize * kChannels * 3 + 64);
    uint32_t frameIdx = 0;
    for (int32_t offset = 0; offset < numFrames; offset += kBlockSize) {
        const int32_t n = std::min(kBlockSize, numFrames - offset);
        frameBuf.clear();
        frameBuf.push_back(0xFF);
        frameBuf.push_back(0xF8); // fixed blocksize sync
        frameBuf.push_back(0x7E); // 16-bit (blocksize-1) + 16-bit sampleRate in 10Hz units (code 14 = 0xE)
        frameBuf.push_back(0x1C); // stereo independent + 24-bit
        writeUtf8Uint(frameBuf, frameIdx++);
        writeBe16(frameBuf, static_cast<uint16_t>(n - 1));
        writeBe16(frameBuf, static_cast<uint16_t>(kSampleRate / 10)); // 9600 * 10 Hz
        frameBuf.push_back(crc8(frameBuf.data(), frameBuf.size()));

        for (int chIdx = 0; chIdx < kChannels; ++chIdx) {
            frameBuf.push_back(0x02); // VERBATIM subframe (type=1 << 1)
            for (int32_t s = 0; s < n; ++s) {
                const float f = std::clamp(interleavedStereo96k[(offset + s) * 2 + chIdx], -1.0f, 1.0f);
                const int32_t pcm24 = static_cast<int32_t>(std::lrint(f * 8388607.0f));
                writeBe24(frameBuf, static_cast<uint32_t>(pcm24) & 0xFFFFFFU);
            }
        }
        const uint16_t fCrc = crc16(frameBuf.data(), frameBuf.size());
        writeBe16(frameBuf, fCrc);
        file.write(reinterpret_cast<const char*>(frameBuf.data()), static_cast<std::streamsize>(frameBuf.size()));
    }

    file.flush();
    return file.good();
}

bool StreamingFlacWriter::open(
    const std::string& outPath,
    int32_t sampleRateHz,
    const std::string& title,
    const std::string& artist,
    const std::string& album,
    const std::string& isrc,
    const uint8_t* coverArtBytes,
    int32_t coverArtSize
) {
    sampleRate_ = (sampleRateHz == 88200 || sampleRateHz == 96000) ? sampleRateHz : 96000;
    totalFrames_ = 0;
    frameIdx_ = 0;
    pending_.clear();
    pendingReadOffset_ = 0;
    ioBuf_.resize(2097152);
    file_.rdbuf()->pubsetbuf(ioBuf_.data(), static_cast<std::streamsize>(ioBuf_.size()));
    file_.open(outPath, std::ios::binary | std::ios::trunc);
    if (!file_.is_open()) return false;

    static constexpr int32_t kBlockSize = 4096;
    static constexpr int32_t kChannels = 2;
    static constexpr int32_t kBps = 24;

    std::vector<uint8_t> header;
    header.reserve(4096);
    header.push_back('f');
    header.push_back('L');
    header.push_back('a');
    header.push_back('C');

    // 1. STREAMINFO (34 bytes; totalSamples at byte offset 18 patched in close())
    writeBlockHeader(header, false, 0, 34);
    writeBe16(header, 16);
    writeBe16(header, static_cast<uint16_t>(kBlockSize));
    writeBe24(header, 0);
    writeBe24(header, 0);
    const uint64_t sr = static_cast<uint64_t>(sampleRate_);
    const uint64_t ch = static_cast<uint64_t>(kChannels - 1);
    const uint64_t bps = static_cast<uint64_t>(kBps - 1);
    const uint64_t packed = (sr << 44) | (ch << 41) | (bps << 36);
    for (int shift = 56; shift >= 0; shift -= 8) {
        header.push_back(static_cast<uint8_t>((packed >> shift) & 0xFF));
    }
    for (int i = 0; i < 16; ++i) header.push_back(0);

    // 2. VORBIS_COMMENT (type 4)
    std::vector<std::string> comments;
    if (!title.empty()) comments.push_back("TITLE=" + title);
    if (!artist.empty()) comments.push_back("ARTIST=" + artist);
    if (!album.empty()) comments.push_back("ALBUM=" + album);
    if (!isrc.empty()) comments.push_back("ISRC=" + isrc);
    comments.push_back("ENCODER=KILO FatLlama-24bit-HiRes");

    const std::string vendor = "KILO Native FLAC";
    std::vector<uint8_t> vorbis;
    writeLe32(vorbis, static_cast<uint32_t>(vendor.size()));
    vorbis.insert(vorbis.end(), vendor.begin(), vendor.end());
    writeLe32(vorbis, static_cast<uint32_t>(comments.size()));
    for (const auto& c : comments) {
        writeLe32(vorbis, static_cast<uint32_t>(c.size()));
        vorbis.insert(vorbis.end(), c.begin(), c.end());
    }
    const bool hasPic = (coverArtBytes != nullptr && coverArtSize > 0);
    writeBlockHeader(header, !hasPic, 4, static_cast<uint32_t>(vorbis.size()));
    header.insert(header.end(), vorbis.begin(), vorbis.end());

    if (hasPic) {
        const std::string mime = "image/jpeg";
        std::vector<uint8_t> pic;
        writeBe32(pic, 3);
        writeBe32(pic, static_cast<uint32_t>(mime.size()));
        pic.insert(pic.end(), mime.begin(), mime.end());
        writeBe32(pic, 0);
        writeBe32(pic, 0);
        writeBe32(pic, 0);
        writeBe32(pic, 0);
        writeBe32(pic, 0);
        writeBe32(pic, static_cast<uint32_t>(coverArtSize));
        pic.insert(pic.end(), coverArtBytes, coverArtBytes + coverArtSize);
        writeBlockHeader(header, true, 6, static_cast<uint32_t>(pic.size()));
        header.insert(header.end(), pic.begin(), pic.end());
    }

    file_.write(reinterpret_cast<const char*>(header.data()), static_cast<std::streamsize>(header.size()));
    frameBuf_.reserve(kBlockSize * kChannels * 3 + 64);
    open_ = file_.good();
    return open_;
}

bool StreamingFlacWriter::flushBlock(const float* interleavedStereo, int32_t n) {
    if (!open_ || n <= 0) return false;
    static constexpr int32_t kChannels = 2;
    const size_t maxBytes = static_cast<size_t>(n) * kChannels * 3 + 32;
    if (frameBuf_.size() < maxBytes) frameBuf_.resize(maxBytes);
    uint8_t* const base = frameBuf_.data();
    size_t pos = 0;

    base[pos++] = 0xFF;
    base[pos++] = 0xF8;
    base[pos++] = 0x7E; // 16-bit (blocksize-1) + 16-bit sampleRate in 10Hz units (code 14 = 0xE)
    base[pos++] = 0x1C;
    const uint32_t idx = frameIdx_++;
    if (idx < 0x80) {
        base[pos++] = static_cast<uint8_t>(idx);
    } else if (idx < 0x800) {
        base[pos++] = static_cast<uint8_t>(0xC0 | (idx >> 6));
        base[pos++] = static_cast<uint8_t>(0x80 | (idx & 0x3F));
    } else if (idx < 0x10000) {
        base[pos++] = static_cast<uint8_t>(0xE0 | (idx >> 12));
        base[pos++] = static_cast<uint8_t>(0x80 | ((idx >> 6) & 0x3F));
        base[pos++] = static_cast<uint8_t>(0x80 | (idx & 0x3F));
    } else {
        base[pos++] = static_cast<uint8_t>(0xF0 | (idx >> 18));
        base[pos++] = static_cast<uint8_t>(0x80 | ((idx >> 12) & 0x3F));
        base[pos++] = static_cast<uint8_t>(0x80 | ((idx >> 6) & 0x3F));
        base[pos++] = static_cast<uint8_t>(0x80 | (idx & 0x3F));
    }
    const uint16_t bs = static_cast<uint16_t>(n - 1);
    base[pos++] = static_cast<uint8_t>(bs >> 8);
    base[pos++] = static_cast<uint8_t>(bs & 0xFF);
    const uint16_t sr10 = static_cast<uint16_t>(sampleRate_ / 10);
    base[pos++] = static_cast<uint8_t>(sr10 >> 8);
    base[pos++] = static_cast<uint8_t>(sr10 & 0xFF);
    base[pos] = crc8(base, pos);
    ++pos;

    for (int chIdx = 0; chIdx < kChannels; ++chIdx) {
        base[pos++] = 0x02;
        const float* src = interleavedStereo + chIdx;
        for (int32_t s = 0; s < n; ++s, src += 2) {
            const float f = (*src > 1.0f) ? 1.0f : ((*src < -1.0f) ? -1.0f : *src);
            const uint32_t u24 = static_cast<uint32_t>(static_cast<int32_t>(f * 8388607.0f)) & 0xFFFFFFU;
            base[pos++] = static_cast<uint8_t>(u24 >> 16);
            base[pos++] = static_cast<uint8_t>((u24 >> 8) & 0xFF);
            base[pos++] = static_cast<uint8_t>(u24 & 0xFF);
        }
    }
    const uint16_t fCrc = crc16(base, pos);
    base[pos++] = static_cast<uint8_t>(fCrc >> 8);
    base[pos++] = static_cast<uint8_t>(fCrc & 0xFF);
    file_.write(reinterpret_cast<const char*>(base), static_cast<std::streamsize>(pos));
    totalFrames_ += static_cast<uint64_t>(n);
    return file_.good();
}

bool StreamingFlacWriter::writeFrames(const float* interleavedStereo, int32_t numFrames) {
    if (!open_ || !interleavedStereo || numFrames <= 0) return open_;
    static constexpr size_t kBlockSize = 4096;
    if (pendingReadOffset_ == pending_.size()) {
        pending_.clear();
        pendingReadOffset_ = 0;
        int32_t offsetFrames = 0;
        while (numFrames - offsetFrames >= static_cast<int32_t>(kBlockSize)) {
            if (!flushBlock(interleavedStereo + static_cast<size_t>(offsetFrames) * 2, static_cast<int32_t>(kBlockSize))) {
                return false;
            }
            offsetFrames += static_cast<int32_t>(kBlockSize);
        }
        const int32_t rem = numFrames - offsetFrames;
        if (rem > 0) {
            pending_.insert(
                pending_.end(),
                interleavedStereo + static_cast<size_t>(offsetFrames) * 2,
                interleavedStereo + static_cast<size_t>(numFrames) * 2
            );
        }
        return true;
    }
    if (pendingReadOffset_ > 32768) {
        pending_.erase(pending_.begin(), pending_.begin() + static_cast<std::ptrdiff_t>(pendingReadOffset_));
        pendingReadOffset_ = 0;
    }
    pending_.insert(pending_.end(), interleavedStereo, interleavedStereo + static_cast<size_t>(numFrames) * 2);
    while ((pending_.size() - pendingReadOffset_) / 2 >= kBlockSize) {
        if (!flushBlock(pending_.data() + pendingReadOffset_, static_cast<int32_t>(kBlockSize))) return false;
        pendingReadOffset_ += kBlockSize * 2;
    }
    return true;
}

bool StreamingFlacWriter::close() {
    if (!open_) return false;
    const int32_t remFrames = static_cast<int32_t>((pending_.size() - pendingReadOffset_) / 2);
    if (remFrames > 0) {
        flushBlock(pending_.data() + pendingReadOffset_, remFrames);
    }
    pending_.clear();
    pendingReadOffset_ = 0;
    file_.flush();
    // Patch STREAMINFO totalSamples (bytes 18..25 of STREAMINFO payload = file offset 18)
    // Wait: fLaC (4) + blockHeader (4) + minBlock(2)+maxBlock(2)+minFrame(3)+maxFrame(3) = 18!
    const uint64_t sr = static_cast<uint64_t>(sampleRate_);
    const uint64_t ch = 1ULL;
    const uint64_t bps = 23ULL;
    const uint64_t packed = (sr << 44) | (ch << 41) | (bps << 36) | (totalFrames_ & 0xFFFFFFFFFULL);
    uint8_t patched[8];
    for (int i = 0; i < 8; ++i) {
        patched[i] = static_cast<uint8_t>((packed >> (56 - i * 8)) & 0xFF);
    }
    file_.seekp(18, std::ios::beg);
    file_.write(reinterpret_cast<const char*>(patched), 8);
    file_.flush();
    const bool ok = file_.good();
    file_.close();
    open_ = false;
    return ok;
}

} // namespace kilo_flac
