// caissa inside the app: its own main() renamed, nothing else changed (source fetched by fetch-engines.sh).
#define main rc_caissa_main_impl
#include "../caissa/src/frontend/UCI.cpp"
#undef main

extern "C" int rc_caissa_main(int argc, char *argv[]) { return rc_caissa_main_impl(argc, (const char **)argv); }
