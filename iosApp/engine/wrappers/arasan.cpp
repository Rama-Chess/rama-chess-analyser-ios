// arasan inside the app: its own main() renamed, nothing else changed (source fetched by fetch-engines.sh).
#define main rc_arasan_main_impl
#include "../arasan/src/arasanx.cpp"
#undef main

extern "C" int rc_arasan_main(int argc, char *argv[]) { return rc_arasan_main_impl(argc, argv); }
