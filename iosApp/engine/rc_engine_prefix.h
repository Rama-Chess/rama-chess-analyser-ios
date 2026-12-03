// Force-included (-include) into every engine source file. An engine calls exit() when something is badly
// wrong (no net file, no memory for the hash, a broken tablebase). In a separate program that is fine; inside
// the app it would close the whole app. So exit() becomes rc_engine_fatal(): only the engine thread ends.
#pragma once
#ifdef __cplusplus
#include <cstdlib>
extern "C" [[noreturn]] void rc_engine_fatal(int code);
namespace std { using ::rc_engine_fatal; }   // so "std::exit(...)" still compiles
#else
#include <stdlib.h>
_Noreturn void rc_engine_fatal(int code);
#endif
#define exit(code) rc_engine_fatal(code)
