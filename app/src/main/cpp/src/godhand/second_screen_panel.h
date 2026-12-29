#pragma once

#include <cstdint>
#include <string>
#include <vector>

namespace godhand::second_screen {

constexpr int kChainSize = 6;
constexpr int kButtonLists = 6;
constexpr int kMoveSlots = kChainSize + kButtonLists - 1; // 11: 6 square chain + 5 single buttons
constexpr int kWheelSlots = 10;
constexpr int kMaxRadarMarks = 32;
constexpr int kTotalMoves = 114;
constexpr int kTotalWheelMoves = 31;
constexpr int kTotalNames = kTotalMoves + kTotalWheelMoves; // 145

// Flat int32 layout returned to Kotlin via JNI:
// [0]  valid (1 = in-game active, 0 = inactive/menu/loading)
// [1]  health
// [2]  capacity
// [3]  tension
// [4]  tensionCap
// [5]  tensionNeeded
// [6]  unleashed (0/1)
// [7]  gold
// [8]  orbs
// [9]  orbsCap
// [10] level (1..4, 4 = DIE)
// [11] levelProgress (0..1000)
// [12] selectedWheel (-1 if closed, 0..9 if open)
// [13] namesReady (0/1)
// [14..24] moves[11] (-1 if empty, else 0..113)
// [25..34] wheel[10] (-1 if empty, else (cost << 8) | wheelMoveId)
// [35] nearbyCount (0..32)
// [36..67] radarMarks[32]
constexpr int kSnapshotIntCount = 36 + kMaxRadarMarks; // 68

void setActive(bool active);
bool isActive();
void onFrameTick(const uint8_t* rdram);
bool getSnapshot(int32_t* outInts, int maxInts);
bool getMoveNames(std::vector<std::string>& outNames);

} // namespace godhand::second_screen
