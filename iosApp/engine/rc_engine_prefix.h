// Force-included (-include) into every engine source file. An engine calls exit() when something is badly
// wrong (no net file, no memory for the hash, a broken tablebase). In a separate program that is fine; inside
// the app it would close the whole app. So exit() becomes rc_engine_fatal(): only the engine thread ends.
//
// Threads: on Apple a new thread gets a 512 KB stack, on Linux / Android 8 MB. Engines are written for 8 MB
// (Ethereal's search crashed with 512 KB), so every pthread_create() without its own size gets 8 MB
// (rc_pthread_create in rc_engine.cpp). libc++'s std::thread calls pthread_create in a header, so it is covered too.
#pragma once
#include <pthread.h>
#ifdef __cplusplus
#include <cstdlib>
extern "C" [[noreturn]] void rc_engine_fatal(int code);
extern "C" int rc_pthread_create(pthread_t *thread, const pthread_attr_t *attr, void *(*start)(void *), void *arg);
namespace std { using ::rc_engine_fatal; }   // so "std::exit(...)" still compiles
#else
#include <stdlib.h>
_Noreturn void rc_engine_fatal(int code);
int rc_pthread_create(pthread_t *thread, const pthread_attr_t *attr, void *(*start)(void *), void *arg);
#endif
#define exit(code) rc_engine_fatal(code)
#define pthread_create rc_pthread_create
