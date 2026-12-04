/* marvin inside the app: its own main() renamed, nothing else changed (source fetched by fetch-engines.sh).
   The net (res/eval.nnue, 1.5 MB) stays embedded by Marvin's own incbin; the assembler finds it through -I.../marvin. */
#define main rc_marvin_main_impl
#include "../marvin/src/main.c"
#undef main

int rc_marvin_main(int argc, char *argv[]) { return rc_marvin_main_impl(argc, argv); }
