#include "godhand/mod_file_layer.h"
#include "godhand/log.h"
#include "ps2_runtime_macros.h"
#include "runtime/ps2_cd_image.h"

#include <algorithm>
#include <cctype>
#include <cstring>
#include <fstream>
#include <set>

namespace godhand
{
    namespace
    {
        std::string toLower(std::string s)
        {
            std::transform(s.begin(), s.end(), s.begin(),
                           [](unsigned char c) { return static_cast<char>(std::tolower(c)); });
            return s;
        }

        std::string trim(std::string s)
        {
            size_t start = 0;
            while (start < s.size() && std::isspace(static_cast<unsigned char>(s[start])))
                ++start;
            size_t end = s.size();
            while (end > start && std::isspace(static_cast<unsigned char>(s[end - 1])))
                --end;
            return s.substr(start, end - start);
        }

        uint32_t readLe32(const uint8_t *p)
        {
            return static_cast<uint32_t>(p[0]) |
                   (static_cast<uint32_t>(p[1]) << 8) |
                   (static_cast<uint32_t>(p[2]) << 16) |
                   (static_cast<uint32_t>(p[3]) << 24);
        }

        std::string readCString(const std::vector<uint8_t> &buf, size_t off)
        {
            if (off >= buf.size())
                return {};
            size_t end = off;
            while (end < buf.size() && buf[end] != 0)
                ++end;
            return std::string(reinterpret_cast<const char *>(buf.data() + off), end - off);
        }

        void walkFstDir(const std::vector<uint8_t> &buf,
                        uint32_t strOff,
                        uint32_t tblOff,
                        uint32_t relNodeOff,
                        const std::string &prefix,
                        std::unordered_map<std::string, uint32_t> &outPathToAfs,
                        int depth)
        {
            if (depth > 16)
                return;
            size_t pos = static_cast<size_t>(tblOff) + static_cast<size_t>(relNodeOff);
            while (pos + 12 <= buf.size())
            {
                const uint8_t type = buf[pos];
                if (type == 0 || type == 3)
                    break;
                const uint32_t nameOff = readLe32(buf.data() + pos + 4);
                const uint32_t w2 = readLe32(buf.data() + pos + 8);
                const std::string name = readCString(buf, static_cast<size_t>(strOff) + nameOff);
                const std::string full = prefix.empty() ? name : (prefix + "/" + name);
                if (type == 1)
                {
                    walkFstDir(buf, strOff, tblOff, w2, full, outPathToAfs, depth + 1);
                }
                else if (type == 2)
                {
                    outPathToAfs[toLower(full)] = w2;
                }
                pos += 12;
            }
        }

        bool isIgnoredModFile(const std::string &relLower)
        {
            if (relLower == "mod.json" || relLower == "load_order.txt")
                return true;
            if (relLower.rfind("textures/", 0) == 0)
                return true;
            if (relLower.size() >= 4 && relLower.compare(relLower.size() - 4, 4, ".txt") == 0)
                return true;
            return false;
        }
    }

    ModFileLayer &ModFileLayer::instance()
    {
        static ModFileLayer inst;
        return inst;
    }

    bool ModFileLayer::parseFst(const std::filesystem::path &fstPath,
                                std::unordered_map<std::string, uint32_t> &outPathToAfs)
    {
        std::ifstream in(fstPath, std::ios::binary);
        if (!in.is_open())
            return false;
        in.seekg(0, std::ios::end);
        const std::streamoff sz = in.tellg();
        if (sz < 16 || sz > 4 * 1024 * 1024)
            return false;
        in.seekg(0, std::ios::beg);
        std::vector<uint8_t> buf(static_cast<size_t>(sz));
        if (!in.read(reinterpret_cast<char *>(buf.data()), sz))
            return false;
        if (std::memcmp(buf.data(), "FST\0", 4) != 0)
            return false;

        const uint32_t strOff = readLe32(buf.data() + 8);
        const uint32_t tblOff = readLe32(buf.data() + 12);
        if (strOff >= buf.size() || tblOff >= buf.size())
            return false;

        walkFstDir(buf, strOff, tblOff, 0, "", outPathToAfs, 0);
        return !outPathToAfs.empty();
    }

    void ModFileLayer::initialize(const std::filesystem::path &modsDir, const std::filesystem::path &cacheDir)
    {
        std::lock_guard<std::mutex> lock(m_mutex);
        m_slots.clear();
        m_afsToSlot.clear();
        m_active.store(false, std::memory_order_release);
        PS2CdImage::instance().clearVirtualCdFiles();

        std::error_code ec;
        if (modsDir.empty() || !std::filesystem::is_directory(modsDir, ec))
        {
            GH_INFO(Boot, "mod file layer: mods dir not present (" << modsDir.string() << ")");
            return;
        }

        const std::filesystem::path fstPath = cacheDir / "GODHAND.FST";
        std::unordered_map<std::string, uint32_t> fstMap;
        if (!parseFst(fstPath, fstMap))
        {
            GH_WARN(Boot, "mod file layer: failed to parse " << fstPath.string());
            return;
        }

        // Determine mod folder load order: load_order.txt first, then remaining subdirectories alphabetically.
        std::vector<std::filesystem::path> modRoots;
        std::set<std::string> seenNames;

        const std::filesystem::path loadOrderPath = modsDir / "load_order.txt";
        if (std::filesystem::is_regular_file(loadOrderPath, ec))
        {
            std::ifstream lf(loadOrderPath);
            std::string line;
            while (std::getline(lf, line))
            {
                std::string name = trim(line);
                if (name.empty() || name[0] == '#')
                    continue;
                std::filesystem::path candidate = modsDir / name;
                if (std::filesystem::is_directory(candidate, ec))
                {
                    modRoots.push_back(candidate);
                    seenNames.insert(toLower(name));
                }
            }
        }

        std::vector<std::filesystem::path> extraDirs;
        for (const auto &entry : std::filesystem::directory_iterator(modsDir, ec))
        {
            if (!entry.is_directory(ec))
                continue;
            const std::string name = entry.path().filename().string();
            if (name.empty() || name[0] == '.')
                continue;
            if (seenNames.count(toLower(name)) != 0)
                continue;
            extraDirs.push_back(entry.path());
        }
        std::sort(extraDirs.begin(), extraDirs.end(),
                  [](const std::filesystem::path &a, const std::filesystem::path &b)
                  { return toLower(a.filename().string()) < toLower(b.filename().string()); });
        for (auto &d : extraDirs)
            modRoots.push_back(std::move(d));

        // Also allow direct game folders dropped directly inside modsDir (e.g., mods/etc/core_usa.bin).
        auto scanRoot = [&](const std::filesystem::path &root)
        {
            std::error_code rec;
            for (const auto &entry : std::filesystem::recursive_directory_iterator(root, rec))
            {
                if (!entry.is_regular_file(rec))
                    continue;
                std::filesystem::path rel = std::filesystem::relative(entry.path(), root, rec);
                if (rec)
                    continue;
                std::string relStr = toLower(rel.generic_string());
                if (isIgnoredModFile(relStr))
                    continue;
                auto it = fstMap.find(relStr);
                if (it == fstMap.end())
                    continue;

                const uint64_t fsize64 = std::filesystem::file_size(entry.path(), rec);
                if (rec || fsize64 == 0 || fsize64 > 0x7FFFFFFFu)
                    continue;

                const uint32_t afsIndex = it->second;
                const uint32_t fsize = static_cast<uint32_t>(fsize64);
                const uint32_t sectors = (fsize + 2047u) / 2048u;

                auto slotIt = m_afsToSlot.find(afsIndex);
                if (slotIt != m_afsToSlot.end())
                {
                    ModEntry &existing = m_slots[slotIt->second];
                    existing.fileSize = fsize;
                    existing.sectors = sectors;
                    existing.hostPath = entry.path();
                    existing.relPath = relStr;
                }
                else
                {
                    const uint32_t slotIndex = static_cast<uint32_t>(m_slots.size());
                    ModEntry mod{};
                    mod.slotIndex = slotIndex;
                    mod.afsIndex = afsIndex;
                    mod.fileSize = fsize;
                    mod.sectors = sectors;
                    mod.relPath = relStr;
                    mod.virtualName = "GHR" + std::to_string(slotIndex) + ".MOD";
                    mod.hostPath = entry.path();
                    m_slots.push_back(std::move(mod));
                    m_afsToSlot[afsIndex] = slotIndex;
                }
            }
        };

        for (const auto &modRoot : modRoots)
        {
            scanRoot(modRoot);
        }
        // Scan direct loose files in modsDir last (highest priority if user drops etc/core_usa.bin directly).
        scanRoot(modsDir);

        for (const auto &slot : m_slots)
        {
            PS2CdImage::instance().registerVirtualCdFile(toLower(slot.virtualName), slot.hostPath);
        }

        if (!m_slots.empty())
        {
            m_active.store(true, std::memory_order_release);
            GH_INFO(Boot, "mod file layer: " << m_slots.size() << " overridden file(s) active from " << modsDir.string());
            for (const auto &slot : m_slots)
            {
                GH_INFO(Boot, "  mod[" << slot.slotIndex << "]: " << slot.relPath
                                       << " (AFS " << slot.afsIndex << ", " << slot.fileSize << " B) -> "
                                       << slot.hostPath.filename().string());
            }
        }
        else
        {
            GH_INFO(Boot, "mod file layer: no matching mod files in " << modsDir.string());
        }
    }

    bool ModFileLayer::tryOverrideFstSize(uint8_t *rdram, R5900Context *ctx)
    {
        if (!m_active.load(std::memory_order_acquire) || !rdram || !ctx)
            return false;

        const uint32_t nodeAddr = GPR_U32(ctx, 5) & PS2_RAM_MASK;
        if (nodeAddr + 12u > PS2_RAM_SIZE)
            return false;

        const uint8_t type = rdram[nodeAddr];
        if (type != 2u)
            return false;

        uint32_t afsIndex = 0;
        std::memcpy(&afsIndex, rdram + nodeAddr + 8u, 4u);

        std::lock_guard<std::mutex> lock(m_mutex);
        auto it = m_afsToSlot.find(afsIndex);
        if (it == m_afsToSlot.end())
            return false;

        const ModEntry &entry = m_slots[it->second];
        const uint32_t alignedSize = (entry.fileSize + 15u) & ~15u;
        SET_GPR_S32(ctx, 2, static_cast<int32_t>(alignedSize));
        return true;
    }

    bool ModFileLayer::tryOverrideAdxfRange(uint8_t *rdram, R5900Context *ctx)
    {
        if (!m_active.load(std::memory_order_acquire) || !rdram || !ctx)
            return false;

        const uint32_t ptId = GPR_U32(ctx, 4);
        const uint32_t fid = GPR_U32(ctx, 5);
        if (ptId != 0u)
            return false;

        ModEntry entryCopy{};
        bool shouldLog = false;
        {
            std::lock_guard<std::mutex> lock(m_mutex);
            auto it = m_afsToSlot.find(fid);
            if (it == m_afsToSlot.end())
                return false;
            ModEntry &entry = m_slots[it->second];
            if (!entry.logged)
            {
                entry.logged = true;
                shouldLog = true;
            }
            entryCopy = entry;
        }

        // Partition info pointer table at 0x003EB308 (from func_00324640: lui 0x3F, lw -0x4CF8).
        const uint32_t ptTableAddr = (0x003EB308u + ptId * 4u) & PS2_RAM_MASK;
        uint32_t s3 = 0;
        std::memcpy(&s3, rdram + ptTableAddr, 4u);
        s3 &= PS2_RAM_MASK;
        if (s3 == 0u || s3 + 0x118u > PS2_RAM_SIZE)
            return false;

        const uint32_t outFname = GPR_U32(ctx, 6);
        const uint32_t outDir = GPR_U32(ctx, 7);
        const uint32_t outOffset = GPR_U32(ctx, 8);
        const uint32_t outNumSectors = GPR_U32(ctx, 9);
        const uint32_t outFileSize = GPR_U32(ctx, 10);

        auto writeRamU32 = [&](uint32_t guestAddr, uint32_t val)
        {
            if (guestAddr == 0u)
                return;
            const uint32_t phys = guestAddr & PS2_RAM_MASK;
            if (phys + 4u <= PS2_RAM_SIZE)
            {
                std::memcpy(rdram + phys, &val, 4u);
            }
        };

        if (outFname != 0u)
        {
            const uint32_t dst = outFname & PS2_RAM_MASK;
            if (dst + 0x100u <= PS2_RAM_SIZE)
            {
                std::memcpy(rdram + dst, rdram + s3 + 0x10u, 0x100u);
            }
        }
        if (outDir != 0u)
        {
            uint32_t dirVal = 0;
            std::memcpy(&dirVal, rdram + s3 + 0x110u, 4u);
            writeRamU32(outDir, dirVal);
        }
        writeRamU32(outOffset, kModMarkerBase + entryCopy.slotIndex);
        writeRamU32(outNumSectors, entryCopy.sectors);
        writeRamU32(outFileSize, entryCopy.fileSize);

        SET_GPR_S32(ctx, 2, 0);
        if (shouldLog)
        {
            GH_INFO(Boot, "mod file layer: serving " << entryCopy.relPath
                                                     << " (AFS " << fid << ", " << entryCopy.fileSize
                                                     << " B, " << entryCopy.sectors << " sectors) via "
                                                     << entryCopy.virtualName);
        }
        return true;
    }

    void ModFileLayer::tryRewriteAdxstmBind(uint8_t *rdram, R5900Context *ctx)
    {
        if (!m_active.load(std::memory_order_acquire) || !rdram || !ctx)
            return;

        const uint32_t ofs = GPR_U32(ctx, 7); // $a3 = sector offset
        if (ofs < kModMarkerBase)
            return;

        const uint32_t slotIndex = ofs - kModMarkerBase;
        std::string vname;
        {
            std::lock_guard<std::mutex> lock(m_mutex);
            if (slotIndex >= m_slots.size())
                return;
            vname = m_slots[slotIndex].virtualName;
        }

        const uint32_t ringIdx = m_ringCursor.fetch_add(1u, std::memory_order_relaxed) % kVirtualNameSlotCount;
        const uint32_t guestStrAddr = kVirtualNameRamBase + ringIdx * kVirtualNameSlotStride;
        const size_t copyLen = std::min<size_t>(vname.size(), kVirtualNameSlotStride - 1u);
        std::memcpy(rdram + guestStrAddr, vname.data(), copyLen);
        rdram[guestStrAddr + copyLen] = '\0';

        // Rewrite ADXSTM bind args: fname = "GHR<slot>.MOD", dir = 0, offset = 0.
        SET_GPR_U64(ctx, 5, static_cast<uint64_t>(guestStrAddr));
        SET_GPR_U64(ctx, 6, 0u);
        SET_GPR_U64(ctx, 7, 0u);
    }
}
