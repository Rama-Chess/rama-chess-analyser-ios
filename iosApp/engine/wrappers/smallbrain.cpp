// smallbrain inside the app: its own main() renamed, nothing else changed (source fetched by fetch-engines.sh).
// The net (nn-dfb6dafd17fab88-380.nnue, 789 KB) stays embedded: EVALFILE is set by build-engines.sh.
#define main rc_smallbrain_main_impl
#include "../smallbrain/src/main.cpp"
#undef main

extern "C" int rc_smallbrain_main(int argc, char *argv[]) { return rc_smallbrain_main_impl(argc, (char **)argv); }
