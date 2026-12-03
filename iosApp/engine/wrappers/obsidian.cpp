// obsidian inside the app: its own main() renamed, nothing else changed (source + patch fetched by fetch-engines.sh).
#define main rc_obsidian_main_impl
#include "../obsidian/src/main.cpp"
#undef main

extern "C" int rc_obsidian_main(int argc, char *argv[]) { return rc_obsidian_main_impl(argc, (char **)argv); }
