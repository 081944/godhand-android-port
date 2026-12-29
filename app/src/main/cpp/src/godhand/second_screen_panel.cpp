#include "second_screen_panel.h"

#include <algorithm>
#include <array>
#include <atomic>
#include <cmath>
#include <cstring>
#include <mutex>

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

std::atomic<bool> g_active{false};
std::atomic<uint32_t> g_tickCounter{0};
std::mutex g_mutex;
std::array<int32_t, kSnapshotIntCount> g_snapshot{};
bool g_namesLoaded = false;
std::vector<std::string> g_moveNames;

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
    // Quick sanity check on the message table at 0x00947110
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

    // Require most names to be validly decoded before latching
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

void onFrameTick(const uint8_t* rdram) {
    if (!rdram || !g_active.load(std::memory_order_relaxed)) {
        return;
    }
    // Sample at ~20Hz (every 3rd frame at 60fps) to keep overhead near zero.
    const uint32_t tick = g_tickCounter.fetch_add(1u, std::memory_order_relaxed);
    if ((tick % 3u) != 0u) {
        return;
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

} // namespace godhand::second_screen
