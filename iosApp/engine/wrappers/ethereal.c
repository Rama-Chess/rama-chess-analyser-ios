// ethereal (C) inside the app: its own main() renamed, nothing else changed (source fetched by fetch-engines.sh).
#define main rc_ethereal_main_impl
#include "../ethereal/src/uci.c"
#undef main

int rc_ethereal_main(int argc, char *argv[]) { return rc_ethereal_main_impl(argc, argv); }
