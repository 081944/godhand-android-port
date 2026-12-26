#pragma once

#include <atomic>
#include <cstdint>
#include <filesystem>
#include <mutex>
#include <string>
#include <unordered_map>
#include <vector>

struct R5900Context;

namespace godhand
{
    class ModFileLayer
    {
    public:
        static constexpr uint32_t kModMarkerBase = 0x20000000u;
        // Reserved slice inside the unused RAM hole (0x00798030..0x00799000) for virtual GHR*.MOD strings.
        static constexpr uint32_t kVirtualNameRamBase = 0x00798040u;
        static constexpr uint32_t kVirtualNameSlotStride = 32u;
        static constexpr uint32_t kVirtualNameSlotCount = 64u;
        static constexpr uint32_t kVirtualNameRamEnd = kVirtualNameRamBase + kVirtualNameSlotStride * kVirtualNameSlotCount;

        static ModFileLayer &instance();

        // Scans modsDir and maps loose mod files against cacheDir/GODHAND.FST.
        // Never modifies _DATA.AFS or GODHAND.FST on disk.
        void initialize(const std::filesystem::path &modsDir, const std::filesystem::path &cacheDir);

        bool isActive() const { return m_active.load(std::memory_order_acquire); }

        // Hook for BuildPackedAddr_1FFD98 (0x1FFD98): returns true if $v0 was overridden.
        bool tryOverrideFstSize(uint8_t *rdram, R5900Context *ctx);

        // Hook for ADXF_GetFnameRangeEx (0x324640): returns true if outputs & $v0 were filled.
        bool tryOverrideAdxfRange(uint8_t *rdram, R5900Context *ctx);

        // Hook for ADXSTM bind (0x327E88): rewrites virtual offset marker to GHR<slot>.MOD at offset 0.
        void tryRewriteAdxstmBind(uint8_t *rdram, R5900Context *ctx);

    private:
        struct ModEntry
        {
            uint32_t slotIndex = 0;
            uint32_t afsIndex = 0;
            uint32_t fileSize = 0;
            uint32_t sectors = 0;
            std::string relPath;
            std::string virtualName; // e.g. "GHR0.MOD"
            std::filesystem::path hostPath;
            bool logged = false;
        };

        ModFileLayer() = default;

        static bool parseFst(const std::filesystem::path &fstPath, std::unordered_map<std::string, uint32_t> &outPathToAfs);

        mutable std::mutex m_mutex;
        std::atomic<bool> m_active{false};
        std::atomic<uint32_t> m_ringCursor{0};
        std::vector<ModEntry> m_slots;
        std::unordered_map<uint32_t, uint32_t> m_afsToSlot;
    };
}
