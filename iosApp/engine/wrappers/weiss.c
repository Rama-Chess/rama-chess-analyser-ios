// Weiss 2.0 (GPL-3.0, Terje Kirstihagen) inside the app: its own main() renamed. Its tables (attack masks, hash
// keys, piece-square tables, reductions) are set up by load-time constructors upstream; inside the app's combined
// engine object they did not run (crash in AttackBB on Apple), so with -DRC_EXPLICIT_INIT
// (patches/weiss-2.0-explicit-init.patch) they are plain functions, called once here in the upstream link order.
#define main rc_weiss_main_impl
#include "../weiss/src/uci.c"
#undef main

void InitBitMasks();
void InitHashKeys();
void InitPSQT();
void InitReductions();

int rc_weiss_main(int argc, char *argv[]) {
    static int initDone = 0;
    if (!initDone) {
        InitBitMasks();
        InitHashKeys();
        InitPSQT();
        InitReductions();
        initDone = 1;
    }
    return rc_weiss_main_impl(argc, argv);
}
