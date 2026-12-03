// Stockfish 17.1 (GPL-3.0, the Stockfish developers) inside the app: its own main() renamed, nothing else changed.
#include <cstdlib>
#include <iostream>
#include <memory>
#include <utility>
#define main rc_sf171_main_impl
#include "../sf171/src/main.cpp"
#undef main

extern "C" int rc_sf171_main(int argc, char *argv[]) { return rc_sf171_main_impl(argc, argv); }
