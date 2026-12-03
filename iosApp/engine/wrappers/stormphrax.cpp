// stormphrax inside the app: its own main() renamed, nothing else changed (source fetched by fetch-engines.sh).
#define main rc_stormphrax_main_impl
#include "../stormphrax/src/main.cpp"
#undef main

extern "C" int rc_stormphrax_main(int argc, char *argv[]) { return rc_stormphrax_main_impl(argc, (const char **)argv); }
