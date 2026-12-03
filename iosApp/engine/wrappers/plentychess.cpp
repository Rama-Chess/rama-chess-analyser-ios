// plentychess inside the app: its own main() renamed, nothing else changed (source fetched by fetch-engines.sh).
#define main rc_plentychess_main_impl
#include "../plentychess/src/engine.cpp"
#undef main

extern "C" int rc_plentychess_main(int argc, char *argv[]) { return rc_plentychess_main_impl(argc, (char **)argv); }
