#pragma once

#include <cstdint>
#include "godhand_patches_mobile.h"

namespace kamite::hud
{
    inline float filmShape(const uint8_t *) { return godhand::mobile::getHud43ScaleX(); }
    inline void quadVertices(const uint8_t *, int32_t (&)[4][4], uint32_t) {}
    inline void quadDone() {}
}

