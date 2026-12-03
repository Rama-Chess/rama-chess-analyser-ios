// Berserk 14 (GPL-3.0) inside the app: its own main() renamed, nothing else changed (source fetched by fetch-engines.sh).
#define main rc_berserk_main_impl
#include "../berserk/src/berserk.c"
#undef main

int rc_berserk_main(int argc, char *argv[]) { return rc_berserk_main_impl(argc, argv); }
