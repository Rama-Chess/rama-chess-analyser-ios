// altair inside the app: its own main() renamed, nothing else changed (source fetched by fetch-engines.sh).
// Net: solaris-net.bin (4.7 MB) stays embedded via incbin; build with -I$PWD/altair so ".incbin src/solaris-net.bin" resolves.
#define main rc_altair_main_impl
#include "../altair/src/main.cpp"
#undef main

extern "C" int rc_altair_main(int argc, char *argv[]) { return rc_altair_main_impl(argc, argv); }
