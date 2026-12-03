// Stockfish 19 (GPL-3.0, the Stockfish developers) inside the app: its own main() renamed, nothing else changed.
// The source is fetched by fetch-engines.sh into engine/stockfish/ (not kept in this repository).
#include <cstdlib>
#include <iostream>
#include <memory>
#include <utility>
#define main rc_stockfish_main_impl
#include "stockfish/src/main.cpp"
#undef main

extern "C" int rc_stockfish_main(int argc, char *argv[]) { return rc_stockfish_main_impl(argc, argv); }
