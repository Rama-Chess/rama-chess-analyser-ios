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

// Owner dec05: several engines at once. Each engine has its own input (rc_engine.cpp slot). Engines that poll
// STDIN_FILENO with select()/read() (Arasan, Rodent, Marvin) get their slot's pipe instead of the app's fd 0.
#ifdef RC_ENGINE_NAME
#include <unistd.h>
#include <sys/select.h>
#ifdef __cplusplus
extern "C" int rc_engine_stdin_fd(const char *name);
#else
int rc_engine_stdin_fd(const char *name);
#endif
#undef STDIN_FILENO
#define STDIN_FILENO rc_engine_stdin_fd(RC_ENGINE_NAME)
#ifdef RC_FIX_SELECT
// Arasan polls with select(16, ...): the slot's pipe may have a higher number - count it in.
#ifdef __cplusplus
extern "C" int rc_engine_select(int n, fd_set *r, fd_set *w, fd_set *e, struct timeval *t);
#else
int rc_engine_select(int n, fd_set *r, fd_set *w, fd_set *e, struct timeval *t);
#endif
#define select(n, r, w, e, t) rc_engine_select(n, r, w, e, t)
#endif
#endif
