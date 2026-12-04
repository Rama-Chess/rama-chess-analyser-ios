// patricia inside the app: its own main() renamed (source + patch fetched by fetch-engines.sh).
// Patricia is one translation unit: patricia.cpp includes every other file.
#define main rc_patricia_main_impl
#include "../patricia/engine/src/patricia.cpp"
#undef main

extern "C" int rc_patricia_main(int argc, char *argv[]) { return rc_patricia_main_impl(argc, (char **)argv); }
