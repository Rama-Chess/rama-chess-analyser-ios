// winter inside the app: its own main() renamed, nothing else changed (source + patch fetched by fetch-engines.sh).
// The patch (winter-5.0-reentry.patch) only resets uci.cc's quit flag so that main() can run a second time.
#define main rc_winter_main_impl
#include "../winter/src/main.cc"
#undef main

extern "C" int rc_winter_main(int argc, char *argv[]) { return rc_winter_main_impl(argc, argv); }
