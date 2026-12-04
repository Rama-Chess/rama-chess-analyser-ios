// renegade inside the app: its own main() renamed (source + patch fetched by fetch-engines.sh).
// Net: from a file (UCI option EvalFile, patch renegade-1.3.1-external-net.patch, build flag -DRENEGADE_EXTERNAL_NET).
#define main rc_renegade_main_impl
#include "../renegade/Renegade/Renegade.cpp"
#undef main

extern "C" int rc_renegade_main(int argc, char *argv[]) {
    // Settings are process-wide globals: a 2nd main() run must start from the defaults again
    // (the loaded net stays: a new "setoption name EvalFile" replaces it).
    Settings::Hash = HashDefault;
    Settings::Threads = ThreadsDefault;
    Settings::ShowWDL = ShowWDLDefault;
    Settings::UseUCI = false;
    Settings::Chess960 = Chess960Default;
    return rc_renegade_main_impl(argc, argv);
}
