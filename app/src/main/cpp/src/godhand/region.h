#pragma once

#include <cstdint>
#include <cstring>

namespace godhand::region
{
    // Both the command masks and the physical-to-command table have a JP branch
    // in SLUS_215.03. Keep GameWork.language unchanged for disc and save paths.
    inline constexpr bool useWesternPad = false;

    namespace detail
    {
        inline uint32_t word(const uint8_t* p)
        {
            uint32_t value;
            std::memcpy(&value, p, sizeof(value));
            return value;
        }

        struct Layout
        {
            uint16_t msa, mst, messages;
            uint16_t base, count, width, height;
        };

        // PAC offsets in the CN port, followed by the slot-3 glyph range and
        // original MSA dimensions from the SLPM_665.50 Chinese IDDs.
        inline constexpr Layout layouts[] = {
            {0x07f0, 0x08e0,  56,   0,  55, 256, 128}, // jukebox
            {0x0090, 0x0b60,   3, 671,  19, 128, 128}, // little devil
            {0x1c20, 0x2780, 168, 512, 159, 512, 256}, // save
            {0x1680, 0x2440, 189, 768, 109, 512, 256}, // skill shop
            {0x1680, 0x1910, 189,   0, 109, 512, 256}, // roulette
            {0x1c10, 0x26a0, 168, 512, 159, 512, 256}, // map
            {0x0400, 0x0fa0,  32, 690,  50, 256, 256}, // pause menu
            {0x0130, 0x0240,   9,   0,  64, 256, 128}, // options
            {0x02e0, 0x0ec0,  13, 740,  18, 256, 128}, // tutorial
        };
    }

    // Called on attachment and on subsequent draws. Only the guest copy is
    // adjusted. The original local MSA header doubles as the idempotence check.
    inline bool useLocalFont(uint8_t* ram, uint32_t size, uint32_t core, uint32_t pac)
    {
        using namespace detail;
        if (!core || !pac || core >= size || pac >= size ||
            size - core < 0x12c || size - pac < 0x24)
            return false;
        const auto* lang = ram + core;
        auto* p = ram + pac;
        if (word(lang) != 37 || word(lang + 0x8c) != 0x12deb0 ||
            std::memcmp(lang + 0x114, "IDD\0MSD\0MSA\0MST\0MSD\0MSA", 24) ||
            word(p) != 3 || word(p + 4) != 0x20 ||
            std::memcmp(p + 16, "MSD\0MSA\0MST", 12))
            return false;

        for (const auto& row : layouts)
        {
            if (word(p + 8) != row.msa || word(p + 12) != row.mst ||
                word(p + 32) != row.messages)
                continue;
            const uint32_t pixels = row.width * row.height / 2;
            if (size - pac < row.mst + pixels + 0x100)
                return false;
            auto* metrics = p + row.msa;
            const auto* texture = p + row.mst;
            if (word(texture + 12) != pixels + 0x100 ||
                word(p + 36) != 4u + 8u * row.messages)
                return false;

            const uint16_t local[] = {row.count, row.width, row.height, 0x2020};
            auto* first = p + 36 + 8 * row.messages;
            auto* last = metrics;
            if (std::memcmp(metrics, local, sizeof(local)) == 0)
            {
                if (row.mst != 0x1910)
                    return true;
                // Roulette already uses local indices. Only the two missing
                // glyphs in placeholder message 157 need a fallback.
                const auto start = word(p + 36 + 8 * 157);
                const auto end = word(p + 36 + 8 * 158);
                if (start < word(p + 36) || end > row.msa - 32u || start >= end || ((start | end) & 1))
                    return false;
                first = p + 32 + start;
                last = p + 32 + end;
            }
            else
            {
                const uint16_t mergedCount = row.base + row.count + (row.mst == 0x2440);
                if (!row.base || word(metrics) != (0x02000000u | mergedCount) ||
                    word(metrics + 4) != (row.mst == 0x2440 ? 0x20200400u : 0x20200300u) ||
                    row.msa + 8 + 4 * mergedCount > row.mst)
                    return false;
                std::memmove(metrics + 8, metrics + 8 + 4 * row.base, 4 * row.count);
                std::memcpy(metrics, local, sizeof(local));
            }

            // Bank 4 remains in the merged Chinese core. Only bank 3 moves.
            for (auto* q = first; q < last; q += 2)
            {
                uint16_t code;
                std::memcpy(&code, q, 2);
                if (row.base && code >= 0x3000 + row.base && code < 0x3000 + row.base + row.count)
                    code -= row.base;
                else if ((row.mst == 0x2440 && code == 0x336d) ||
                         (row.mst == 0x1910 && (code == 0x307d || code == 0x307e)))
                    code = 0x10; // space for missing glyphs in message 157
                else
                    continue;
                std::memcpy(q, &code, 2);
            }
            return true;
        }
        return false;
    }
}
