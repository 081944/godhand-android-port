#include "second_screen_panel.h"

#include <algorithm>
#include <array>
#include <atomic>
#include <cmath>
#include <cstring>
#include <fstream>
#include <mutex>
#include <unordered_map>
#include <zlib.h>

namespace godhand::second_screen {

namespace {

// US retail SLUS-21503 addresses (matching ARMSX2 GamePanels/GodHand.cpp US layout)
constexpr uint32_t kRdramSize = 0x02000000u;
constexpr uint32_t kAddrPlayerPtr = 0x00747A94u;
constexpr uint32_t kAddrPlayerVtable = 0x0041D220u;
constexpr uint32_t kAddrSavePtr = 0x00569B70u;
constexpr uint32_t kAddrTension = 0x005CB000u;
constexpr uint32_t kAddrNoDisplay = 0x00747A2Cu;
constexpr uint32_t kAddrState = 0x00747A24u;
constexpr uint32_t kAddrKeepsPlaying = 0x00747A34u;
constexpr uint32_t kAddrOnlyMessages = 0x00747A80u;
constexpr uint32_t kAddrLoading = 0x003C2554u;
constexpr uint32_t kAddrRadar = 0x00464760u;
constexpr uint32_t kAddrWheel = 0x00464F20u;
constexpr uint32_t kAddrLabels = 0x008F03B0u;
constexpr uint32_t kAddrTexts = 0x00947110u;
constexpr uint32_t kTextsSize = 0x2424u;

constexpr uint32_t kNothingWheel = 31u;
constexpr uint32_t kMostOrbs = 6u;
constexpr uint32_t kLabelSize = 0x2440u;
constexpr uint32_t kFirstNameIdx = 78u;
constexpr uint32_t kFirstWheelNameIdx = 209u;
constexpr uint32_t kHandRim = 8u;
constexpr uint32_t kHandGoalRim = 9u;

constexpr int32_t kLevels[4] = {1000, 3000, 4000, 5000};

constexpr uint8_t kWheelCosts[kTotalWheelMoves] = {
    1, 1, 1, 1, 1, 2, 3, 1, 2, 3, 2, 1, 2, 1, 1, 1,
    1, 2, 1, 1, 1, 1, 1, 2, 3, 1, 1, 1, 2, 1, 2
};

constexpr uint8_t kLabelPlaces[kTotalWheelMoves] = {
    0, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14, 15, 17,
    16, 18, 20, 21, 22, 23, 24, 25, 26, 30, 27, 19, 28, 29, 1
};

// PS2 GS swizzle tables (from PCSX2/ARMSX2 GSTables.cpp) for 8-bit and 32-bit layouts.
constexpr uint8_t kBlockTable32[4][8] = {
    {  0,  1,  4,  5, 16, 17, 20, 21 },
    {  2,  3,  6,  7, 18, 19, 22, 23 },
    {  8,  9, 12, 13, 24, 25, 28, 29 },
    { 10, 11, 14, 15, 26, 27, 30, 31 }
};

constexpr uint8_t kBlockTable8[4][8] = {
    {  0,  1,  4,  5, 16, 17, 20, 21 },
    {  2,  3,  6,  7, 18, 19, 22, 23 },
    {  8,  9, 12, 13, 24, 25, 28, 29 },
    { 10, 11, 14, 15, 26, 27, 30, 31 }
};

constexpr uint8_t kColumnTable32[8][8] = {
    {  0,  1,  4,  5,  8,  9, 12, 13 },
    {  2,  3,  6,  7, 10, 11, 14, 15 },
    { 16, 17, 20, 21, 24, 25, 28, 29 },
    { 18, 19, 22, 23, 26, 27, 30, 31 },
    { 32, 33, 36, 37, 40, 41, 44, 45 },
    { 34, 35, 38, 39, 42, 43, 46, 47 },
    { 48, 49, 52, 53, 56, 57, 60, 61 },
    { 50, 51, 54, 55, 58, 59, 62, 63 }
};

constexpr uint8_t kColumnTable8[16][16] = {
    {   0,   4,  16,  20,  32,  36,  48,  52,   2,   6,  18,  22,  34,  38,  50,  54 },
    {   8,  12,  24,  28,  40,  44,  56,  60,  10,  14,  26,  30,  42,  46,  58,  62 },
    {  33,  37,  49,  53,   1,   5,  17,  21,  35,  39,  51,  55,   3,   7,  19,  23 },
    {  41,  45,  57,  61,   9,  13,  25,  29,  43,  47,  59,  63,  11,  15,  27,  31 },
    {  96, 100, 112, 116,  64,  68,  80,  84,  98, 102, 114, 118,  66,  70,  82,  86 },
    { 104, 108, 120, 124,  72,  76,  88,  92, 106, 110, 122, 126,  74,  78,  90,  94 },
    {  65,  69,  81,  85,  97, 101, 113, 117,  67,  71,  83,  87,  99, 103, 115, 119 },
    {  73,  77,  89,  93, 105, 109, 121, 125,  75,  79,  91,  95, 107, 111, 123, 127 },
    { 128, 132, 144, 148, 160, 164, 176, 180, 130, 134, 146, 150, 162, 166, 178, 182 },
    { 136, 140, 152, 156, 168, 172, 184, 188, 138, 142, 154, 158, 170, 174, 186, 190 },
    { 161, 165, 177, 181, 129, 133, 145, 149, 163, 167, 179, 183, 131, 135, 147, 151 },
    { 169, 173, 185, 189, 137, 141, 153, 157, 171, 175, 187, 191, 139, 143, 155, 159 },
    { 224, 228, 240, 244, 192, 196, 208, 212, 226, 230, 242, 246, 194, 198, 210, 214 },
    { 232, 236, 248, 252, 200, 204, 216, 220, 234, 238, 250, 254, 202, 206, 218, 222 },
    { 193, 197, 209, 213, 225, 229, 241, 245, 195, 199, 211, 215, 227, 231, 243, 247 },
    { 201, 205, 217, 221, 233, 237, 249, 253, 203, 207, 219, 223, 235, 239, 251, 255 }
};

enum class TexLayout { Linear, Upload, Pages };

struct RamTextureDesc {
    const char* name;
    int bitIndex;
    int width;
    int height;
    int depth;
    TexLayout layout;
    uint32_t pixelsAddr;
    uint32_t paletteAddr;
    uint32_t pixelCrc;
    uint32_t paletteCrc; // 0 for Upload (combined CRC in pixelCrc)
};

// Exact US SLUS-21503 texture definitions from ARMSX2 GodHand.cpp
constexpr RamTextureDesc kRamTextures[] = {
    {"numbers",  0, 128, 128, 8, TexLayout::Upload, 0x00983230u, 0x00987330u, 0x86b5e66bu, 0u},
    {"die",      1, 128, 128, 8, TexLayout::Upload, 0x0098f2f0u, 0x009933f0u, 0xc87ba360u, 0u},
    {"buttons",  2, 128, 128, 8, TexLayout::Upload, 0x009aee50u, 0x009b2f50u, 0xc8978a1fu, 0u},
    {"ring",     3, 128, 128, 8, TexLayout::Upload, 0x009c8630u, 0x009cc730u, 0x2269b101u, 0u},
    {"radar",    4, 128, 256, 8, TexLayout::Upload, 0x00a0cab0u, 0x00a14bb0u, 0x455cb619u, 0u},
    {"skulls",   5, 128,  64, 8, TexLayout::Linear, 0x00993830u, 0x00995830u, 0x1c0ecc36u, 0xd6dadf78u},
    {"skulls2",  6, 128,  64, 8, TexLayout::Linear, 0x00995c70u, 0x00997c70u, 0x3009572cu, 0x8f74ad7fu},
    {"gold",     7, 128,  64, 8, TexLayout::Linear, 0x009980b0u, 0x0099a0b0u, 0xaacc92a9u, 0x89814d37u},
    {"level",    8, 128, 128, 4, TexLayout::Linear, 0x009b57d0u, 0x009b77d0u, 0x0bd92f9du, 0xf8ce1589u},
    {"orbs",     9,  32,  32, 8, TexLayout::Linear, 0x009f66d0u, 0x009f6ad0u, 0x9b37d7a2u, 0x428f3f7fu},
};

struct DiscScreenDesc {
    const char* name;
    int bitIndex;
    uint32_t fileSize;
    uint32_t fileCrc;
    uint32_t pixelsOff;
    uint32_t paletteOff;
};

constexpr DiscScreenDesc kDiscScreens[] = {
    {"roulette",   10, 302880u, 0x1296ae68u, 0x9a20u,  0x49b20u},
    {"techniques", 11, 418912u, 0x37b9999bu, 0x1d100u, 0x5d200u},
};

struct DecodedTexture {
    int width = 0;
    int height = 0;
    std::vector<uint32_t> argb;
};

std::atomic<bool> g_active{false};
std::atomic<uint32_t> g_tickCounter{0};
std::atomic<uint32_t> g_texturesMask{0u};
std::atomic<bool> g_discAttempted{false};
std::mutex g_mutex;
std::string g_cacheDir;
std::array<int32_t, kSnapshotIntCount> g_snapshot{};
bool g_namesLoaded = false;
std::vector<std::string> g_moveNames;
std::unordered_map<std::string, DecodedTexture> g_textures;

template <typename T>
inline T readMem(const uint8_t* rdram, uint32_t addr) {
    if (addr + sizeof(T) > kRdramSize) return T{};
    T val{};
    std::memcpy(&val, rdram + addr, sizeof(T));
    return val;
}

inline uint32_t readObjectPtr(const uint8_t* rdram, uint32_t ptrAddr) {
    const uint32_t p = readMem<uint32_t>(rdram, ptrAddr);
    if (p < 0x00100000u || p >= kRdramSize - 0x600u) return 0u;
    return p;
}

inline uint32_t calcCrc32(const uint8_t* data, size_t size, uint32_t seed = 0u) {
    return static_cast<uint32_t>(crc32(seed, data, static_cast<uInt>(size)));
}

inline int gsPosition(int x, int y, int width, int depth) {
    const int pageWidth = (depth >= 16) ? 64 : 128;
    const int pageHeight = 65536 / depth / pageWidth;
    const int page = (y / pageHeight) * std::max(1, width / pageWidth) + (x / pageWidth);
    if (depth == 8) {
        return (page * 32 + kBlockTable8[(y / 16) & 3][(x / 16) & 7]) * 256 + kColumnTable8[y % 16][x % 16];
    }
    return (page * 32 + kBlockTable32[(y / 8) & 3][(x / 8) & 7]) * 64 + kColumnTable32[y % 8][x % 8];
}

inline uint32_t ps2ColorToArgb(const uint8_t* c) {
    const uint32_t a = std::min<uint32_t>(255u, static_cast<uint32_t>(c[3]) * 2u);
    return (a << 24) | (static_cast<uint32_t>(c[0]) << 16) | (static_cast<uint32_t>(c[1]) << 8) | static_cast<uint32_t>(c[2]);
}

bool decodePs2Texture(
    int width,
    int height,
    int depth,
    TexLayout layout,
    const uint8_t* pixels,
    size_t pixelsSize,
    const uint8_t* palette,
    size_t paletteSize,
    std::vector<uint32_t>& outArgb)
{
    constexpr int kPageWidth = 64;
    const int colours = 1 << depth;
    const int palWidth = (depth == 8) ? 16 : 8;
    const int palRows = colours / palWidth;
    const size_t minPalBytes = (layout == TexLayout::Pages)
        ? static_cast<size_t>((palRows - 1) * kPageWidth + palWidth) * 4u
        : (static_cast<size_t>(4u) << depth);
    if (paletteSize < minPalBytes) return false;

    const size_t minPixBytes = (layout == TexLayout::Pages)
        ? static_cast<size_t>((width + 127) / 128) * static_cast<size_t>((height + ((depth == 8) ? 63 : 127)) / ((depth == 8) ? 64 : 128)) * 8192u
        : static_cast<size_t>(width) * static_cast<size_t>(height) * static_cast<size_t>(depth) / 8u;
    if (pixelsSize < minPixBytes) return false;

    std::array<uint32_t, 256> table{};
    for (int i = 0; i < colours; ++i) {
        int from = (colours == 256) ? ((i & ~24) | ((i & 8) << 1) | ((i & 16) >> 1)) : i;
        if (layout == TexLayout::Pages) {
            from = (from / palWidth) * kPageWidth + (from % palWidth);
        }
        table[static_cast<size_t>(i)] = ps2ColorToArgb(palette + from * 4);
    }

    std::vector<int> sent;
    int group = 1;
    if (layout == TexLayout::Upload || layout == TexLayout::Pages) {
        const int sentWidth = (layout == TexLayout::Pages) ? kPageWidth : (width / 2);
        const int sentDepth = 32;
        group = sentDepth / depth;
        const int count = static_cast<int>(minPixBytes * 8u / static_cast<size_t>(sentDepth));
        sent.assign(static_cast<size_t>(count), -1);
        for (int i = 0; i < count; ++i) {
            const size_t at = static_cast<size_t>(gsPosition(i % sentWidth, i / sentWidth, sentWidth, sentDepth));
            if (at >= sent.size()) return false;
            sent[at] = i;
        }
    }

    outArgb.resize(static_cast<size_t>(width) * static_cast<size_t>(height));
    for (int y = 0; y < height; ++y) {
        for (int x = 0; x < width; ++x) {
            int p = y * width + x;
            if (layout != TexLayout::Linear) {
                p = gsPosition(x, y, width, depth);
            }
            if (!sent.empty()) {
                const size_t idx = static_cast<size_t>(p / group);
                if (idx >= sent.size() || sent[idx] < 0) return false;
                p = sent[idx] * group + (p % group);
            }
            const size_t byteIdx = static_cast<size_t>(p) * static_cast<size_t>(depth) / 8u;
            if (byteIdx >= pixelsSize) return false;
            const uint8_t colorIdx = (depth == 4)
                ? static_cast<uint8_t>((pixels[byteIdx] >> (4 * (p & 1))) & 0x0Fu)
                : pixels[byteIdx];
            outArgb[static_cast<size_t>(y) * static_cast<size_t>(width) + static_cast<size_t>(x)] = table[colorIdx];
        }
    }
    return true;
}

void tryExtractRamTextures(const uint8_t* rdram) {
    constexpr uint32_t kAllRamBits = (1u << 10) - 1u;
    uint32_t mask = g_texturesMask.load(std::memory_order_relaxed);
    if ((mask & kAllRamBits) == kAllRamBits) return;

    for (const auto& desc : kRamTextures) {
        const uint32_t bit = 1u << desc.bitIndex;
        if (mask & bit) continue;

        const size_t pixBytes = static_cast<size_t>(desc.width) * static_cast<size_t>(desc.height) * static_cast<size_t>(desc.depth) / 8u;
        const size_t palBytes = static_cast<size_t>(4u) << desc.depth;
        if (desc.pixelsAddr + pixBytes > kRdramSize || desc.paletteAddr + palBytes > kRdramSize) continue;

        const uint8_t* pixPtr = rdram + desc.pixelsAddr;
        const uint8_t* palPtr = rdram + desc.paletteAddr;

        bool matched = false;
        if (desc.layout == TexLayout::Upload) {
            const uint32_t crc = calcCrc32(palPtr, palBytes, calcCrc32(pixPtr, pixBytes));
            matched = (crc == desc.pixelCrc);
        } else {
            matched = (calcCrc32(pixPtr, pixBytes) == desc.pixelCrc) &&
                      (calcCrc32(palPtr, palBytes) == desc.paletteCrc);
        }
        if (!matched) continue;

        DecodedTexture decoded;
        decoded.width = desc.width;
        decoded.height = desc.height;
        if (decodePs2Texture(desc.width, desc.height, desc.depth, desc.layout,
                             pixPtr, pixBytes, palPtr, palBytes, decoded.argb)) {
            std::lock_guard<std::mutex> lock(g_mutex);
            g_textures[desc.name] = std::move(decoded);
            mask = g_texturesMask.fetch_or(bit, std::memory_order_release) | bit;
        }
    }
}

void tryExtractDiscScreens() {
    if (g_discAttempted.load(std::memory_order_acquire)) return;

    std::string afsPath;
    {
        std::lock_guard<std::mutex> lock(g_mutex);
        if (g_cacheDir.empty()) return;
        afsPath = g_cacheDir + "/_DATA.AFS";
    }

    if (g_discAttempted.exchange(true, std::memory_order_acq_rel)) return;

    std::ifstream afs(afsPath, std::ios::binary);
    if (!afs.is_open()) {
        g_discAttempted.store(false, std::memory_order_release);
        return;
    }

    uint8_t header[8] = {};
    if (!afs.read(reinterpret_cast<char*>(header), 8) || std::memcmp(header, "AFS\0", 4) != 0) {
        return;
    }
    uint32_t count = 0;
    std::memcpy(&count, header + 4, 4);
    if (count == 0u || count > 8192u) return;

    std::vector<uint32_t> table(static_cast<size_t>(count) * 2u + 2u);
    if (!afs.read(reinterpret_cast<char*>(table.data()), static_cast<std::streamsize>(table.size() * 4u))) {
        return;
    }

    // Locate filename directory (after table or at end of sector before first file)
    uint32_t dirOff = table[static_cast<size_t>(count) * 2u];
    uint32_t dirSz = table[static_cast<size_t>(count) * 2u + 1u];
    if (dirOff == 0u && table[0] >= 2048u) {
        uint8_t tail[8] = {};
        afs.seekg(static_cast<std::streamoff>(table[0] - 8u), std::ios::beg);
        if (afs.read(reinterpret_cast<char*>(tail), 8)) {
            std::memcpy(&dirOff, tail, 4);
            std::memcpy(&dirSz, tail + 4, 4);
        }
    }

    std::vector<uint8_t> directory;
    if (dirOff > 0u && dirSz >= static_cast<uint32_t>(count) * 48u && dirSz <= 2u * 1024u * 1024u) {
        directory.resize(dirSz);
        afs.seekg(static_cast<std::streamoff>(dirOff), std::ios::beg);
        if (!afs.read(reinterpret_cast<char*>(directory.data()), static_cast<std::streamsize>(dirSz))) {
            directory.clear();
        }
    }

    auto readEntry = [&](uint32_t off, uint32_t sz, std::vector<uint8_t>& out) -> bool {
        if (off == 0u || sz == 0u || sz > 8u * 1024u * 1024u) return false;
        out.resize(sz);
        afs.seekg(static_cast<std::streamoff>(off), std::ios::beg);
        return static_cast<bool>(afs.read(reinterpret_cast<char*>(out.data()), static_cast<std::streamsize>(sz)));
    };

    auto decodeT32Screen = [&](const char* texName, int bitIndex, const std::vector<uint8_t>& buf) -> bool {
        constexpr uint32_t kT32Size = 0x405E0u;
        constexpr uint32_t kT32PixOff = 0x0E0u;
        constexpr uint32_t kT32PalOff = 0x401E0u;
        constexpr int kScreenDim = 512;

        if (buf.size() < 16u) return false;
        uint32_t c1 = 0;
        std::memcpy(&c1, buf.data(), 4);
        if (c1 == 0u || c1 > 64u || 4u + c1 * 8u > buf.size()) return false;

        for (uint32_t i1 = 0; i1 < c1; ++i1) {
            uint32_t o1 = 0;
            std::memcpy(&o1, buf.data() + 4u + i1 * 4u, 4);
            uint32_t end1 = (i1 + 1u < c1) ? 0u : static_cast<uint32_t>(buf.size());
            if (i1 + 1u < c1) std::memcpy(&end1, buf.data() + 4u + (i1 + 1u) * 4u, 4);
            if (o1 >= buf.size() || end1 > buf.size() || end1 <= o1 || end1 - o1 < kT32Size) continue;

            // Check nested sub-container for T32\0 of size 0x405E0
            uint32_t c2 = 0;
            std::memcpy(&c2, buf.data() + o1, 4);
            if (c2 == 0u || c2 > 64u || o1 + 4u + c2 * 8u > end1) continue;
            const uint32_t tagsBase = o1 + 4u + c2 * 4u;
            for (uint32_t i2 = 0; i2 < c2; ++i2) {
                if (std::memcmp(buf.data() + tagsBase + i2 * 4u, "T32\0", 4) != 0) continue;
                uint32_t o2 = 0;
                std::memcpy(&o2, buf.data() + o1 + 4u + i2 * 4u, 4);
                uint32_t end2 = (i2 + 1u < c2) ? 0u : (end1 - o1);
                if (i2 + 1u < c2) std::memcpy(&end2, buf.data() + o1 + 4u + (i2 + 1u) * 4u, 4);
                if (end2 <= o2 || end2 - o2 < kT32Size) continue;

                const size_t absOff = static_cast<size_t>(o1) + static_cast<size_t>(o2);
                if (absOff + kT32PalOff + 16u * 64u > buf.size()) continue;

                std::array<uint32_t, 15 * 64 + 16> palette{};
                for (uint32_t row = 0; row < 16u; ++row) {
                    std::memcpy(&palette[row * 64u], buf.data() + absOff + kT32PalOff + row * 64u, 64u);
                }
                DecodedTexture decoded;
                decoded.width = kScreenDim;
                decoded.height = kScreenDim;
                if (decodePs2Texture(
                        kScreenDim, kScreenDim, 8, TexLayout::Pages,
                        buf.data() + absOff + kT32PixOff, buf.size() - (absOff + kT32PixOff),
                        reinterpret_cast<const uint8_t*>(palette.data()), palette.size() * 4u,
                        decoded.argb)) {
                    std::lock_guard<std::mutex> lock(g_mutex);
                    g_textures[texName] = std::move(decoded);
                    g_texturesMask.fetch_or(1u << bitIndex, std::memory_order_release);
                    return true;
                }
            }
        }
        return false;
    };

    auto extractHudFromCoreUsa = [&](const std::vector<uint8_t>& core) {
        if (core.size() < 16u) return;
        uint32_t c = 0;
        std::memcpy(&c, core.data(), 4);
        if (c == 0u || c > 128u || 4u + c * 8u > core.size()) return;
        const uint32_t tagsBase = 4u + c * 4u;
        uint32_t iddOff = 0u, iddEnd = 0u;
        for (uint32_t i = 0; i < c; ++i) {
            if (std::memcmp(core.data() + tagsBase + i * 4u, "IDD\0", 4) == 0) {
                std::memcpy(&iddOff, core.data() + 4u + i * 4u, 4);
                if (i + 1u < c) std::memcpy(&iddEnd, core.data() + 4u + (i + 1u) * 4u, 4);
                else iddEnd = static_cast<uint32_t>(core.size());
                break;
            }
        }
        if (iddOff == 0u || iddEnd <= iddOff || iddEnd > core.size()) return;

        // Inside core_usa.bin IDD\0 block, all 10 HUD textures sit at (us_rdram_addr - 0x00949550)
        constexpr uint32_t kIddRdramBase = 0x00949550u;
        const uint8_t* idd = core.data() + iddOff;
        const size_t iddSize = static_cast<size_t>(iddEnd - iddOff);

        for (const auto& desc : kRamTextures) {
            const uint32_t bit = 1u << desc.bitIndex;
            if (g_texturesMask.load(std::memory_order_relaxed) & bit) continue;
            if (desc.pixelsAddr < kIddRdramBase || desc.paletteAddr < kIddRdramBase) continue;

            const size_t po = static_cast<size_t>(desc.pixelsAddr - kIddRdramBase);
            const size_t co = static_cast<size_t>(desc.paletteAddr - kIddRdramBase);
            const size_t pb = static_cast<size_t>(desc.width) * static_cast<size_t>(desc.height) * static_cast<size_t>(desc.depth) / 8u;
            const size_t cb = static_cast<size_t>(4u) << desc.depth;
            if (po + pb > iddSize || co + cb > iddSize) continue;

            const uint8_t* pixPtr = idd + po;
            const uint8_t* palPtr = idd + co;
            bool matched = false;
            if (desc.layout == TexLayout::Upload) {
                matched = (calcCrc32(palPtr, cb, calcCrc32(pixPtr, pb)) == desc.pixelCrc);
            } else {
                matched = (calcCrc32(pixPtr, pb) == desc.pixelCrc) &&
                          (calcCrc32(palPtr, cb) == desc.paletteCrc);
            }
            if (!matched) continue;

            DecodedTexture decoded;
            decoded.width = desc.width;
            decoded.height = desc.height;
            if (decodePs2Texture(desc.width, desc.height, desc.depth, desc.layout,
                                 pixPtr, pb, palPtr, cb, decoded.argb)) {
                std::lock_guard<std::mutex> lock(g_mutex);
                g_textures[desc.name] = std::move(decoded);
                g_texturesMask.fetch_or(bit, std::memory_order_release);
            }
        }
    };

    bool gotRoulette = false;
    bool gotTechniques = false;
    bool gotCoreUsa = false;
    std::vector<uint8_t> buf;

    // Pass 1: match by AFS filename (works for US retail, EU retail, AND RC9 Chinese ISOs)
    if (!directory.empty()) {
        for (uint32_t i = 0; i < count && !(gotRoulette && gotTechniques && gotCoreUsa); ++i) {
            const uint32_t off = table[static_cast<size_t>(i) * 2u];
            const uint32_t sz = table[static_cast<size_t>(i) * 2u + 1u];
            const char* rawName = reinterpret_cast<const char*>(directory.data() + static_cast<size_t>(i) * 48u);
            size_t nlen = 0;
            while (nlen < 32u && rawName[nlen] != '\0') ++nlen;
            std::string entryName(rawName, nlen);

            if (!gotCoreUsa && entryName == "core_usa.bin") {
                if (readEntry(off, sz, buf)) {
                    extractHudFromCoreUsa(buf);
                    gotCoreUsa = true;
                }
            } else if (!gotRoulette && entryName.rfind("idsubscrgodre", 0) == 0) {
                if (readEntry(off, sz, buf)) {
                    gotRoulette = decodeT32Screen("roulette", 10, buf);
                }
            } else if (!gotTechniques && entryName.rfind("idsubscrwaza", 0) == 0) {
                if (readEntry(off, sz, buf)) {
                    gotTechniques = decodeT32Screen("techniques", 11, buf);
                }
            }
        }
    }

    // Pass 2: fallback to exact US retail size+CRC match if filename lookup missed
    if (!gotRoulette || !gotTechniques) {
        constexpr int kScreenDim = 512;
        for (uint32_t i = 0; i < count && !(gotRoulette && gotTechniques); ++i) {
            const uint32_t off = table[static_cast<size_t>(i) * 2u];
            const uint32_t sz = table[static_cast<size_t>(i) * 2u + 1u];
            for (int s = 0; s < 2; ++s) {
                if ((s == 0 && gotRoulette) || (s == 1 && gotTechniques)) continue;
                const auto& scr = kDiscScreens[s];
                if (sz != scr.fileSize) continue;
                if (!readEntry(off, sz, buf)) continue;
                if (calcCrc32(buf.data(), buf.size()) != scr.fileCrc) continue;

                std::array<uint32_t, 15 * 64 + 16> palette{};
                if (scr.paletteOff + 16u * 64u > buf.size() || scr.pixelsOff >= buf.size()) continue;
                for (uint32_t row = 0; row < 16u; ++row) {
                    std::memcpy(&palette[row * 64u], buf.data() + scr.paletteOff + row * 64u, 64u);
                }
                DecodedTexture decoded;
                decoded.width = kScreenDim;
                decoded.height = kScreenDim;
                if (decodePs2Texture(
                        kScreenDim, kScreenDim, 8, TexLayout::Pages,
                        buf.data() + scr.pixelsOff, buf.size() - scr.pixelsOff,
                        reinterpret_cast<const uint8_t*>(palette.data()), palette.size() * 4u,
                        decoded.argb)) {
                    std::lock_guard<std::mutex> lock(g_mutex);
                    g_textures[scr.name] = std::move(decoded);
                    g_texturesMask.fetch_or(1u << scr.bitIndex, std::memory_order_release);
                    if (s == 0) gotRoulette = true; else gotTechniques = true;
                }
            }
        }
    }
}

inline char decodeLetter(uint32_t number) {
    if (number >= 54u && number < 64u) return static_cast<char>('0' + (number - 54u));
    if (number >= 64u && number < 90u) return static_cast<char>('A' + (number - 64u));
    if (number >= 90u && number < 116u) return static_cast<char>('a' + (number - 90u));
    if (number == 53u) return ' ';
    if (number == 31u) return '-';
    if (number == 35u) return '!';
    return '\0';
}

bool tryDecodeMoveNames(const uint8_t* rdram) {
    const uint32_t countOrHeader = readMem<uint32_t>(rdram, kAddrTexts);
    if (countOrHeader == 0u || countOrHeader > 4096u) return false;

    std::vector<std::string> decoded(kTotalNames);
    int validCount = 0;

    for (uint32_t i = 0; i < static_cast<uint32_t>(kTotalNames); ++i) {
        const uint32_t entryIdx = (i < static_cast<uint32_t>(kTotalMoves))
            ? (kFirstNameIdx + i)
            : (kFirstWheelNameIdx + (i - static_cast<uint32_t>(kTotalMoves)));
        const uint32_t ptrOff = 4u + entryIdx * 8u;
        if (ptrOff + 4u > kTextsSize) return false;

        uint32_t relOffset = readMem<uint32_t>(rdram, kAddrTexts + ptrOff);
        if (relOffset == 0u || relOffset + 4u >= kTextsSize) continue;

        constexpr uint16_t kColorPrefix = 0xB602u;
        if (readMem<uint16_t>(rdram, kAddrTexts + relOffset) == kColorPrefix) {
            relOffset += 4u;
        }

        std::string name;
        name.reserve(24);
        for (uint32_t k = 0; k < 23u; ++k) {
            if (relOffset + k * 2u + 2u > kTextsSize) break;
            const uint16_t code = readMem<uint16_t>(rdram, kAddrTexts + relOffset + k * 2u);
            const char ch = decodeLetter(code);
            if (ch == '\0') break;
            name.push_back(ch);
        }
        if (!name.empty()) {
            decoded[i] = std::move(name);
            ++validCount;
        }
    }

    if (validCount < 100) return false;

    g_moveNames = std::move(decoded);
    g_namesLoaded = true;
    return true;
}

int32_t readWheelSelection(const uint8_t* rdram, const int32_t* wheel) {
    const int32_t state = readMem<int16_t>(rdram, kAddrWheel + 0x41Eu);
    const int32_t count = readMem<int16_t>(rdram, kAddrWheel + 0x3B2u);
    const int32_t first = readMem<int16_t>(rdram, kAddrWheel + 0x422u);
    if (state != 2 || count <= 0 || count > kWheelSlots || first < 0 || first >= count) {
        return -1;
    }
    const uint32_t entryAddr = readMem<uint32_t>(rdram, kAddrWheel + 0x2A8u + static_cast<uint32_t>((first + 1) % count) * 4u);
    if (entryAddr < kAddrLabels) return -1;
    const uint32_t place = (entryAddr - kAddrLabels) / kLabelSize;
    for (int i = 0; i < kWheelSlots; ++i) {
        if (wheel[i] >= 0) {
            const uint32_t moveId = static_cast<uint32_t>(wheel[i] & 0xFF);
            if (moveId < static_cast<uint32_t>(kTotalWheelMoves) && kLabelPlaces[moveId] == place) {
                return i;
            }
        }
    }
    return -1;
}

void readRadar(const uint8_t* rdram, std::array<int32_t, kSnapshotIntCount>& out) {
    constexpr float kRadius = 38.0f;
    constexpr float kEast = 455.0f;
    constexpr float kNorth = 65.0f;
    constexpr uint32_t kBlinking = 4u;

    const uint32_t count = readMem<uint32_t>(rdram, kAddrRadar + 0x49Cu);
    if (count > 64u) return;

    int32_t written = 0;
    const uint32_t limit = std::min<uint32_t>(count, static_cast<uint32_t>(kMaxRadarMarks));
    for (uint32_t i = 0; i < limit; ++i) {
        const uint32_t at = kAddrRadar + 0x9Cu + i * 16u;
        uint32_t kind = readMem<uint8_t>(rdram, at + 12u);
        float right = readMem<float>(rdram, at);
        float ahead = readMem<float>(rdram, at + 4u);
        if (!std::isfinite(right) || !std::isfinite(ahead)) continue;

        const float gap = 1.0f - std::min(readMem<uint8_t>(rdram, at + 11u) / 128.0f, 1.0f);
        uint32_t strength = static_cast<uint32_t>(std::lround(63.0f * (1.0f - gap * gap * gap * gap * gap)));
        if (kind == kHandRim || kind == kHandGoalRim) {
            const float turn = right;
            right = std::sin(turn);
            ahead = std::cos(turn);
            strength = 63u;
        } else {
            right = (right - kEast) / kRadius;
            ahead = (kNorth - ahead) / kRadius;
        }
        if (kind == kBlinking) {
            kind -= 1u;
        }
        if (kind > kHandGoalRim || !(std::abs(right) <= 1.02f && std::abs(ahead) <= 1.02f)) {
            continue;
        }
        const int32_t rMilli = static_cast<int32_t>(std::lround(right * 1000.0f));
        const int32_t aMilli = static_cast<int32_t>(std::lround(ahead * 1000.0f));
        const uint32_t packed =
            (static_cast<uint32_t>(rMilli) << 21) |
            ((static_cast<uint32_t>(aMilli) & 0x7FFu) << 10) |
            ((strength & 0x3Fu) << 4) |
            (kind & 0xFu);
        out[36 + written] = static_cast<int32_t>(packed);
        ++written;
    }
    out[35] = written;
}

} // namespace

void setActive(bool active) {
    g_active.store(active, std::memory_order_relaxed);
}

bool isActive() {
    return g_active.load(std::memory_order_relaxed);
}

void setCacheDir(const std::string& cacheDir) {
    std::lock_guard<std::mutex> lock(g_mutex);
    if (g_cacheDir != cacheDir) {
        g_cacheDir = cacheDir;
        g_discAttempted.store(false, std::memory_order_release);
    }
}

void onFrameTick(const uint8_t* rdram) {
    if (!rdram || !g_active.load(std::memory_order_relaxed)) {
        return;
    }
    // Sample at ~20Hz (every 3rd frame at 60fps) to keep overhead near zero.
    const uint32_t tick = g_tickCounter.fetch_add(1u, std::memory_order_relaxed);
    if ((tick % 3u) != 0u) {
        return;
    }

    // Opportunistically capture the 10 PS2 HUD textures from RDRAM (checks CRC, runs once per texture)
    if ((tick % 15u) == 0u) {
        tryExtractRamTextures(rdram);
    }

    std::array<int32_t, kSnapshotIntCount> snap{};
    for (int i = 14; i < 35; ++i) snap[i] = -1;
    snap[12] = -1;

    const uint32_t player = readObjectPtr(rdram, kAddrPlayerPtr);
    const uint32_t save = readObjectPtr(rdram, kAddrSavePtr);

    bool ok = false;
    if (player != 0u && save != 0u &&
        readMem<uint32_t>(rdram, player + 0x214u) == kAddrPlayerVtable) {

        const uint32_t noDisplay = readMem<uint32_t>(rdram, kAddrNoDisplay);
        const uint32_t onlyMessages = readMem<uint32_t>(rdram, kAddrOnlyMessages);
        const uint32_t state = readMem<uint32_t>(rdram, kAddrState);
        const uint32_t keepsPlaying = readMem<uint32_t>(rdram, kAddrKeepsPlaying);
        const uint8_t loading = readMem<uint8_t>(rdram, kAddrLoading);

        const bool hidden = ((noDisplay >> 31) != 0u) ||
                            ((onlyMessages & 0x02000000u) != 0u) ||
                            (((state & 8u) != 0u) && ((keepsPlaying & 0x800u) == 0u)) ||
                            (loading != 0u) ||
                            ((state & 0x04000000u) != 0u);

        if (!hidden) {
            const int32_t health = readMem<int32_t>(rdram, save + 0x84u);
            const int32_t capacity = readMem<int32_t>(rdram, save + 0x80u);
            const int16_t pHealth = readMem<int16_t>(rdram, player + 0x54Au);
            const int16_t pCap = readMem<int16_t>(rdram, player + 0x548u);

            const float tension = readMem<float>(rdram, kAddrTension + 4u);
            const float most = readMem<float>(rdram, kAddrTension);
            const float needed = readMem<float>(rdram, kAddrTension + 12u);

            const int32_t gold = readMem<int32_t>(rdram, save + 0x20u);
            const int32_t points = readMem<int16_t>(rdram, save + 0x1Cu);
            const uint32_t orbCap = readMem<uint8_t>(rdram, save + 0x156u);

            const bool sane =
                health >= 0 && health <= capacity && capacity > 0 && capacity <= 1000 &&
                static_cast<int32_t>(pHealth) == health && static_cast<int32_t>(pCap) == capacity &&
                std::isfinite(tension) && std::isfinite(most) && std::isfinite(needed) &&
                tension >= 0.0f && tension <= most && most <= 1000.0f && needed >= 0.0f && needed <= most &&
                gold >= 0 && gold <= 999999 && points >= 0 && orbCap <= kMostOrbs;

            if (sane) {
                ok = true;
                snap[0] = 1;
                snap[1] = health;
                snap[2] = capacity;
                snap[3] = static_cast<int32_t>(std::lround(tension));
                snap[4] = static_cast<int32_t>(std::lround(most));
                snap[5] = static_cast<int32_t>(std::lround(needed));
                snap[6] = (readMem<uint8_t>(rdram, kAddrTension + 0x10u) != 0u) ? 1 : 0;
                snap[7] = gold;

                int32_t orbs = 0;
                for (uint32_t i = 0; i < orbCap; ++i) {
                    if (readMem<uint8_t>(rdram, save + 0xA8u + i) != 0u) ++orbs;
                }
                snap[8] = orbs;
                snap[9] = static_cast<int32_t>(orbCap);

                const uint32_t levelIdx = std::min<uint32_t>(
                    static_cast<uint32_t>(std::upper_bound(kLevels, kLevels + 4, points) - kLevels),
                    3u
                );
                const int32_t from = (levelIdx > 0u) ? kLevels[levelIdx - 1u] : 0;
                snap[10] = static_cast<int32_t>(levelIdx + 1u);
                snap[11] = std::min<int32_t>((points - from) * 1000 / (kLevels[levelIdx] - from), 1000);

                // Equipped moves: list 0 = 6-hit square chain, lists 1..5 = 5 single-button moves
                for (uint32_t list = 0; list < static_cast<uint32_t>(kButtonLists); ++list) {
                    const uint32_t at = save + 0x1B0u + list * 0x24u;
                    const uint32_t count = readMem<uint32_t>(rdram, at + 0x20u);
                    if (count > static_cast<uint32_t>(kChainSize)) {
                        ok = false;
                        break;
                    }
                    const uint32_t limit = std::min<uint32_t>(count, (list == 0u) ? static_cast<uint32_t>(kChainSize) : 1u);
                    for (uint32_t i = 0; i < limit; ++i) {
                        const uint32_t move = readMem<uint32_t>(rdram, at + i * 4u);
                        if (move >= static_cast<uint32_t>(kTotalMoves)) {
                            ok = false;
                            break;
                        }
                        const int slot = (list == 0u) ? static_cast<int>(i) : (kChainSize + static_cast<int>(list) - 1);
                        snap[14 + slot] = static_cast<int32_t>(move);
                    }
                    if (!ok) break;
                }

                // Roulette wheel slots
                if (ok) {
                    for (int i = 0; i < kWheelSlots; ++i) {
                        const uint32_t move = readMem<uint8_t>(rdram, save + 0x98u + static_cast<uint32_t>(i));
                        if (move > kNothingWheel) {
                            ok = false;
                            break;
                        }
                        if (move != kNothingWheel) {
                            snap[25 + i] = (static_cast<int32_t>(kWheelCosts[move]) << 8) | static_cast<int32_t>(move);
                        }
                    }
                }

                if (ok) {
                    snap[12] = readWheelSelection(rdram, &snap[25]);
                    readRadar(rdram, snap);
                } else {
                    snap[0] = 0;
                }
            }
        }
    }

    std::lock_guard<std::mutex> lock(g_mutex);
    if (!g_namesLoaded) {
        tryDecodeMoveNames(rdram);
    }
    snap[13] = g_namesLoaded ? 1 : 0;
    g_snapshot = snap;
}

bool getSnapshot(int32_t* outInts, int maxInts) {
    if (!outInts || maxInts < kSnapshotIntCount) return false;
    std::lock_guard<std::mutex> lock(g_mutex);
    std::memcpy(outInts, g_snapshot.data(), kSnapshotIntCount * sizeof(int32_t));
    return g_snapshot[0] != 0;
}

bool getMoveNames(std::vector<std::string>& outNames) {
    std::lock_guard<std::mutex> lock(g_mutex);
    if (!g_namesLoaded || g_moveNames.empty()) return false;
    outNames = g_moveNames;
    return true;
}

uint32_t getAvailableTexturesMask() {
    tryExtractDiscScreens();
    return g_texturesMask.load(std::memory_order_acquire);
}

bool getDecodedTexture(const std::string& name, int& outWidth, int& outHeight, std::vector<uint32_t>& outArgb) {
    std::lock_guard<std::mutex> lock(g_mutex);
    const auto it = g_textures.find(name);
    if (it == g_textures.end() || it->second.argb.empty()) return false;
    outWidth = it->second.width;
    outHeight = it->second.height;
    outArgb = it->second.argb;
    return true;
}

} // namespace godhand::second_screen
