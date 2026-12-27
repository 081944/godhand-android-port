// Standalone regression test. No game files or Android runtime required.
#include "../app/src/main/cpp/src/godhand/region.h"
#include <cassert>
#include <vector>

int main()
{
    using godhand::region::useLocalFont;
    static_assert(!godhand::region::useWesternPad);
    constexpr uint32_t core = 16, pac = 512;
    std::vector<uint8_t> ram(pac + 0x2440 + 0x10100);
    const auto size = static_cast<uint32_t>(ram.size());
    auto* p = ram.data() + pac;
    auto put = [](uint8_t* dst, uint32_t v) { std::memcpy(dst, &v, 4); };
    put(p, 3);
    put(p + 4, 32);
    put(p + 8, 0x1680);
    put(p + 12, 0x2440);
    std::memcpy(p + 16, "MSD\0MSA\0MST", 12);
    put(p + 32, 189);
    put(p + 36, 0x5ec);
    auto* text = p + 32 + 0x5ec;
    put(text, 0x41603300);
    put(text + 4, 0xa301336c);
    put(text + 8, 0x8001336d);
    auto* msa = p + 0x1680;
    put(msa, 0x0200036e);
    put(msa + 4, 0x20200400);
    put(msa + 8 + 768 * 4, 0x61804100);
    put(p + 0x2440 + 12, 0x10100);

    auto original = ram;
    assert(!useLocalFont(ram.data(), size, core, pac));
    assert(ram == original);
    put(ram.data() + core, 37);
    put(ram.data() + core + 0x8c, 0x12deb0);
    std::memcpy(ram.data() + core + 0x114, "IDD\0MSD\0MSA\0MST\0MSD\0MSA", 24);
    original = ram;
    assert(!useLocalFont(ram.data(), size - 1, core, pac));
    assert(!useLocalFont(ram.data(), size, core, UINT32_MAX));
    assert(ram == original);
    assert(useLocalFont(ram.data(), size, core, pac));
    using godhand::region::detail::word;
    assert(word(msa) == 0x0200006d && word(msa + 4) == 0x20200100);
    assert(word(msa + 8) == 0x61804100);
    assert(word(text) == 0x41603000 && word(text + 4) == 0xa301306c);
    assert(word(text + 8) == 0x80010010);
    const auto fixed = ram;
    assert(useLocalFont(ram.data(), size, core, pac));
    assert(ram == fixed);
}
