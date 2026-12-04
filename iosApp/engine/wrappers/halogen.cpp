// halogen inside the app: its own main() renamed (source + patch fetched by fetch-engines.sh).
// Built with -DHALOGEN_EXTERNAL_NET: the official net file is loaded through the UCI option EvalFile.
#define main rc_halogen_main_impl
#include "../halogen/src/main.cpp"
#undef main

extern "C" int rc_halogen_main(int argc, char *argv[]) { return rc_halogen_main_impl(argc, (char **)argv); }
