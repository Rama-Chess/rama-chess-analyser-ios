/* Rama Chess: Patricia's NNUE code (simd.h / nnue.h, AVX2 path) is written with AVX2 intrinsics.
   On arm64 (NEON) these are provided by SIMDe (https://github.com/simd-everywhere/simde, MIT),
   which maps them to native NEON instructions with identical results. Used with -DPATRICIA_SIMDE. */
#ifndef RAMA_PATRICIA_IMMINTRIN_SHIM
#define RAMA_PATRICIA_IMMINTRIN_SHIM
#if defined(__x86_64__) || defined(__i386__)
#include_next <immintrin.h>
#endif
#define SIMDE_ENABLE_NATIVE_ALIASES
#include "simde/x86/avx2.h"
#include "simde/x86/sse4.1.h"
#endif
