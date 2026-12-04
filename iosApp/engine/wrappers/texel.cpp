// texel inside the app: its own main() renamed, nothing else changed (source fetched by fetch-engines.sh).
// The net stays embedded (nndata.tbin.compr, 6.5 MB LZMA, unpacked once at the first search): CMake normally
// writes this INCBIN line into a generated nndata.cpp (lib/texellib/nn/nndata.cpp.in); here it lives in the
// wrapper. The assembler finds the file through -I.../texel.
#include "incbin.h"
INCBIN(NNData, "nndata.tbin.compr");

// texel.cpp's main() calls UCIProtocol::main() and TreeLoggerReader::main(): "#define main" would rename those
// calls too. So both classes are seen through small forwarders while texel.cpp is compiled (its own #includes
// are already done here, the include guards skip them there).
#include "../texel/app/texel/uciprotocol.hpp"
#include "../texel/app/texel/tuigame.hpp"
#include "computerPlayer.hpp"
#include "humanPlayer.hpp"
#include "treeLogger.hpp"
#include "numa.hpp"
#include "cluster.hpp"
struct RcTexelUci { static void rc_texel_main_impl(bool autoStart) { UCIProtocol::main(autoStart); } };
struct RcTexelTree { static void rc_texel_main_impl(const std::string &f) { TreeLoggerReader::main(f); } };
#define UCIProtocol RcTexelUci
#define TreeLoggerReader RcTexelTree
#define main rc_texel_main_impl
#include "../texel/app/texel/texel.cpp"
#undef main
#undef UCIProtocol
#undef TreeLoggerReader

extern "C" int rc_texel_main(int argc, char *argv[]) { return rc_texel_main_impl(argc, argv); }
