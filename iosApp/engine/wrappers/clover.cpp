// clover inside the app: its own main() renamed, nothing else changed (source fetched by fetch-engines.sh).
#define main rc_clover_main_impl
#include "../clover/src/main.cpp"
#undef main

extern "C" int rc_clover_main(int argc, char *argv[]) { return rc_clover_main_impl(argc, (char **)argv); }
