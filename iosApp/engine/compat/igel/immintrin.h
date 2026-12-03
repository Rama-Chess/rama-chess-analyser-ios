/* Rama Chess Android build: Igel's NNUE code is written with AVX2 intrinsics.
   On arm64 (NEON) and on x86_64 with only SSE4.1 these are provided by SIMDe
   (https://github.com/simd-everywhere/simde, MIT), which maps them to native
   NEON / SSE instructions with identical results. */
#ifndef RAMA_IGEL_IMMINTRIN_SHIM
#define RAMA_IGEL_IMMINTRIN_SHIM
#define SIMDE_ENABLE_NATIVE_ALIASES
#include "simde/x86/avx2.h"
#include "simde/x86/sse4.2.h"
#endif
#ifndef _MM_PERM_BADC
#define _MM_PERM_BADC 0x4E
#endif
#ifndef _MM_PERM_CDAB
#define _MM_PERM_CDAB 0xB1
#endif
