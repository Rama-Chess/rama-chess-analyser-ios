// laser inside the app: its own main() renamed, nothing else changed (source fetched by fetch-engines.sh).
#define main rc_laser_main_impl
#include "../laser/src/uci.cpp"
#undef main

extern "C" int rc_laser_main(int argc, char *argv[]) { return rc_laser_main_impl(argc, argv); }
