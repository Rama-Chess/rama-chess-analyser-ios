/* Rama Chess build: Winter's net code uses SSE float intrinsics (__m128, _mm_add_ps, ...) from <xmmintrin.h>.
   On arm64 these are provided by SIMDe (https://github.com/simd-everywhere/simde, MIT), which maps them to
   native NEON instructions. (Winter's own ARM path wants sse2neon.h, which is not in its repository.) */
#ifndef RAMA_WINTER_XMMINTRIN_SHIM
#define RAMA_WINTER_XMMINTRIN_SHIM
#define SIMDE_ENABLE_NATIVE_ALIASES
#include "simde/x86/sse.h"
#endif
