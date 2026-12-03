// rubichess inside the app: its own main() renamed, nothing else changed (source fetched by fetch-engines.sh).
#define main rc_rubichess_main_impl
#include "../rubichess/src/main.cpp"
#undef main

extern "C" int rc_rubichess_main(int argc, char *argv[]) { return rc_rubichess_main_impl(argc, argv); }
