// Demolito 20211004 (GPL-3.0, Lucas Braesch) inside the app: its own main() renamed (source fetched by
// fetch-engines.sh). Upstream fills its attack / zobrist / piece-square tables in load-time constructors; with
// -DRC_EXPLICIT_INIT (patches/demolito-20211004-explicit-init.patch) they are plain functions, called once here
// (the Weiss lesson: constructors did not run inside the app's combined engine object).
// main() runs again on every engine switch: the UCI option values are global, so they go back to the defaults
// first (hash 2 MB / 1 thread / contempt 10 ...), as in a fresh process. Hash and workers are re-allocated by main().
#define main rc_demolito_main_impl
#include "../demolito/src/main.c"
#undef main

void bb_init(void);
void zobrist_init(void);

int rc_demolito_main(int argc, char *argv[]) {
    static int initDone = 0;
    if (!initDone) {
        bb_init();
        zobrist_init();
        pst_init();
        initDone = 1;
    }
    uciHash = 2;
    uciLevel = 0;
    uciTimeBuffer = 60;
    uciChess960 = false;
    Contempt = 10;
    WorkersCount = 1;
    Stop = false;
    return rc_demolito_main_impl(argc, argv);
}
