// seer inside the app: its own main() renamed, nothing else changed (source + patch fetched by fetch-engines.sh).
#define main rc_seer_main_impl
#include "../seer/src/seer.cc"
#undef main

extern "C" int rc_seer_main(int argc, char *argv[]) { return rc_seer_main_impl(argc, (const char **)argv); }
