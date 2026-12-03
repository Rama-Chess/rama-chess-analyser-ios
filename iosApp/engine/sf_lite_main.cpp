// Stockfish 19 Lite (GPL-3.0; Lite mode from nmrugg/stockfish.js) inside the app: its main() renamed.
// Built as its own prelinked object (project.yml target EngineStockfishLite) with -DUSE_LITE_NET, so its
// symbols (namespace Stockfish, the same names as the full Stockfish) stay private to it.
#include <cstdlib>
#include <iostream>
#include <memory>
#include <utility>
#define main rc_stockfish_lite_main_impl
#include "stockfish-lite/src/main.cpp"
#undef main

extern "C" int rc_stockfish_lite_main(int argc, char *argv[]) { return rc_stockfish_lite_main_impl(argc, argv); }
