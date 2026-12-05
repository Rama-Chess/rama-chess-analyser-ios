#!/bin/sh
# Compiles every engine into ONE prelinked object (engine/build/<platform>/<engine>.o) in which only the
# engine's renamed main() (_rc_<engine>_main) stays global. Everything else becomes local to that object,
# so engines with the same symbol names (two Stockfish builds, C engines with "search", "evaluate", ...)
# can live side by side in one app. The app (project.yml) and the self-test link these objects.
#
# Usage: build-engines.sh <iphoneos | iphonesimulator | macosx>    (run fetch-engines.sh first)
# An engine is rebuilt only when its sources, its wrapper or this script are newer than its object.
# Flags per engine follow the Rama Chess Android builds (arm64, NEON, no dotprod), with the net loaded from a file.
set -eu
cd "$(dirname "$0")"
PLAT=${1:-macosx}
case "$PLAT" in
  iphoneos)        SDK=iphoneos;        TARGET=arm64-apple-ios15.0 ;;
  iphonesimulator) SDK=iphonesimulator; TARGET=arm64-apple-ios15.0-simulator ;;
  macosx)          SDK=macosx;          TARGET=arm64-apple-macos12.0 ;;
  *) echo "unknown platform $PLAT" >&2; exit 2 ;;
esac
OUT="build/$PLAT"
mkdir -p "$OUT"
JOBS=$(sysctl -n hw.ncpu 2>/dev/null || echo 4)
SYSROOT=$(xcrun --sdk "$SDK" --show-sdk-path)
CXX="$(xcrun --sdk "$SDK" -f clang++)"
CC="$(xcrun --sdk "$SDK" -f clang)"
# Every engine: -O3, its exit() turned into "end the engine thread" (rc_engine_prefix.h).
BASE="-target $TARGET -isysroot $SYSROOT -std=c++17 -O3 -DNDEBUG -w -include $PWD/rc_engine_prefix.h -I$PWD"
CBASE="-target $TARGET -isysroot $SYSROOT -std=gnu11 -O3 -DNDEBUG -w -fno-common -include $PWD/rc_engine_prefix.h -I$PWD"
export RC_CXX_BIN="$CXX" RC_CC_BIN="$CC" RC_BASE="$BASE" RC_CBASE="$CBASE"

# One source file -> one object, in the right language. Used by xargs below.
cat > "$OUT/compile-one.sh" <<'ONE'
#!/bin/sh
work=$1; src=$2
o="$work/$(echo "$src" | tr "/." "__").o"
case "$src" in
  *.c)
    if [ "$RC_CMODE" = cxx ]; then
      # shellcheck disable=SC2086
      exec $RC_CXX_BIN $RC_BASE $RC_ENGINE_DEF $RC_CXXFLAGS -x c++ -c "$src" -o "$o"
    else
      # shellcheck disable=SC2086
      exec $RC_CC_BIN $RC_CBASE $RC_ENGINE_DEF $RC_CFLAGS -c "$src" -o "$o"
    fi ;;
  *)
    # shellcheck disable=SC2086
    exec $RC_CXX_BIN $RC_BASE $RC_ENGINE_DEF $RC_CXXFLAGS -c "$src" -o "$o" ;;
esac
ONE

# build_engine <name> <entry symbol> <wrapper> <source dir> "<C++ flags>" "<C flags>" <cmode c|cxx> <sources...>
# Sources are relative to the source dir. cmode cxx: .c files are compiled as C++ (Fathom in C++ engines).
build_engine() {
  name=$1; sym=$2; wrapper=$3; dir=$4; export RC_CXXFLAGS="$5" RC_CFLAGS="$6" RC_CMODE="$7"; shift 7
  export RC_ENGINE_DEF="-DRC_ENGINE_NAME=\"$name\""
  obj="$OUT/$name.o"
  if [ -f "$obj" ] && [ -z "$(find "$wrapper" "$dir" rc_engine_prefix.h rc_engine_io.cpp build-engines.sh -newer "$obj" -type f 2>/dev/null | head -1)" ]; then
    echo "$name: up to date"; return 0
  fi
  echo "$name: compiling $(($# + 1)) files"
  work="$OUT/obj-$name"
  rm -rf "$work"; mkdir -p "$work"
  for f in "$@"; do echo "$dir/$f"; done > "$work.list"
  echo "$wrapper" >> "$work.list"
  xargs -P "$JOBS" -I{} sh "$OUT/compile-one.sh" "$work" {} < "$work.list"
  # the engine's own stdin/stdout/cin/cout/printf (owner dec05: engines side by side) - bound inside this object
  # shellcheck disable=SC2086
  $CXX $BASE -fno-builtin "-DRC_ENGINE_NAME=\"$name\"" -c rc_engine_io.cpp -o "$work/zz_rc_engine_io.o"
  # -r: one relocatable object; only the entry stays global, the rest is made local (no clashes)
  xcrun --sdk "$SDK" ld -r -arch arm64 -exported_symbol "_$sym" "$work"/*.o -o "$obj"
  # owner dec05, engines side by side: a "common" symbol (C global without initializer) is NOT made local by
  # ld -r and two engines would share it (Ethereal + Weiss both have BishopTable -> crash when run together).
  if nm -m "$obj" | grep -q "(common)"; then echo "$name: common symbols left:"; nm -m "$obj" | grep "(common)" | head; exit 1; fi
  nm -m "$obj" | grep -E "BishopTable|RookTable" | head -4 || true   # dec05 check: must say "non-external"
  echo "$name: $(du -k "$obj" | cut -f1) KB"
}

# --- Stockfish 19 (GPL-3.0; full net downloaded once by the app) -------------------------------------------
SF_SRCS="attacks.cpp benchmark.cpp bitboard.cpp evaluate.cpp misc.cpp movegen.cpp movepick.cpp position.cpp
  search.cpp thread.cpp timeman.cpp tt.cpp uci.cpp ucioption.cpp tune.cpp syzygy/tbprobe.cpp
  nnue/nnue_accumulator.cpp nnue/nnue_misc.cpp nnue/network.cpp engine.cpp score.cpp memory.cpp"
SF_FLAGS="-DIS_64BIT -DUSE_POPCNT -DUSE_NEON=8 -DNNUE_EMBEDDING_OFF"
# shellcheck disable=SC2086
build_engine stockfish rc_stockfish_main sf_main.cpp stockfish/src "$SF_FLAGS -I$PWD/stockfish/src" "" cxx \
  $SF_SRCS nnue/features/half_ka_v2_hm.cpp nnue/features/full_threats.cpp nnue/features/pp_3wide.cpp

# --- Stockfish 19 Lite (GPL-3.0; small net inside the app: works from the first start) ---------------------
# shellcheck disable=SC2086
build_engine stockfish-lite rc_stockfish_lite_main sf_lite_main.cpp stockfish-lite/src "$SF_FLAGS -DUSE_LITE_NET -I$PWD/stockfish-lite/src" "" cxx \
  $SF_SRCS nnue/features/p_hm.cpp

# --- Berserk 14 (GPL-3.0, C) -------------------------------------------------------------------------------
build_engine berserk rc_berserk_main wrappers/berserk.c berserk/src "" \
  '-DVERSION="14" -DEVALFILE="none" -DNO_EMBED_NET -D__ARM_NEON__=1' c \
  attacks.c bench.c bits.c board.c eval.c history.c move.c movegen.c movepick.c perft.c random.c search.c see.c tb.c \
  thread.c transposition.c uci.c util.c zobrist.c nn/accumulator.c nn/evaluate.c pyrrhic/tbprobe.c

# --- Clover 9.1 (GPL-3.0): one translation unit (main.cpp, in the wrapper) + Fathom (MIT) ------------------
build_engine clover rc_clover_main wrappers/clover.cpp clover/src \
  '-std=c++20 -funroll-loops -DNO_EMBED_NET -DVERSION_NAME="9.1"' "" cxx 3rdparty/Fathom/src/tbprobe.c

# --- Koivisto 9 (GPL-3.0) ------------------------------------------------------------------------------------
KV_SRCS=$(cd koivisto/src_files && ls *.cpp | grep -v '^main.cpp$')
# shellcheck disable=SC2086
build_engine koivisto rc_koivisto_main wrappers/koivisto.cpp koivisto/src_files \
  '-std=c++17 -DNO_EMBED_NET -DMAJOR_VERSION=9 -DMINOR_VERSION=0' "" cxx $KV_SRCS syzygy/tbprobe.c

# --- Caissa 2.0 (MIT, Michal Witanowski) ---------------------------------------------------------------------
CA_SRCS=$(cd caissa/src && ls backend/*.cpp frontend/*.cpp | grep -v '^frontend/UCI.cpp$')
# shellcheck disable=SC2086
build_engine caissa rc_caissa_main wrappers/caissa.cpp caissa/src \
  '-std=c++20 -funroll-loops -fno-math-errno -DCONFIGURATION_FINAL -DCAISSA_VERSION="2.0" -DARCHITECTURE_AARCH64 -DUSE_ARM_NEON' "" cxx \
  $CA_SRCS backend/syzygy/tbprobe.cpp

# --- PlentyChess 8 (GPL-3.0) ---------------------------------------------------------------------------------
build_engine plentychess rc_plentychess_main wrappers/plentychess.cpp plentychess/src \
  '-std=c++17 -DNO_EMBED_NET -DARCH_ARM' "" cxx \
  board.cpp move.cpp uci.cpp search.cpp thread.cpp evaluation.cpp tt.cpp magic.cpp bitboard.cpp history.cpp nnue.cpp \
  time.cpp spsa.cpp zobrist.cpp datagen.cpp threat-inputs.cpp debug.cpp fathom/src/tbprobe.c

# --- Stormphrax 8 (GPL-3.0; fmt MIT, zstd BSD, Pyrrhic MIT) --------------------------------------------------
SP_SRCS=$(cd stormphrax && find src -name '*.cpp' | grep -v '^src/main.cpp$' | sort)
# shellcheck disable=SC2086
build_engine stormphrax rc_stormphrax_main wrappers/stormphrax.cpp stormphrax \
  "-std=c++20 -fconstexpr-steps=2097152 -DSP_NO_EMBED_NET -DSP_VERSION=8.0.0 -DSP_NATIVE -DSP_DISABLE_NEON_DOTPROD -I$PWD/stormphrax/3rdparty/fmt/include" \
  '-std=c11' c $SP_SRCS 3rdparty/fmt/src/format.cc 3rdparty/pyrrhic/tbprobe.cpp 3rdparty/zstd/zstddeclib.c

# --- Stockfish 18 and 17.1 (GPL-3.0): two nets each (EvalFile + EvalFileSmall), downloaded by the app -------
SF18_SRCS="benchmark.cpp bitboard.cpp evaluate.cpp misc.cpp movegen.cpp movepick.cpp position.cpp search.cpp thread.cpp
  timeman.cpp tt.cpp uci.cpp ucioption.cpp tune.cpp syzygy/tbprobe.cpp nnue/nnue_accumulator.cpp nnue/nnue_misc.cpp
  nnue/network.cpp nnue/features/half_ka_v2_hm.cpp engine.cpp score.cpp memory.cpp"
# shellcheck disable=SC2086
build_engine sf18 rc_sf18_main wrappers/sf18.cpp sf18/src "$SF_FLAGS -I$PWD/sf18/src" "" cxx $SF18_SRCS nnue/features/full_threats.cpp
# shellcheck disable=SC2086
build_engine sf171 rc_sf171_main wrappers/sf171.cpp sf171/src "$SF_FLAGS -I$PWD/sf171/src" "" cxx $SF18_SRCS

# --- Ethereal 14 (GPL-3.0, C): hand-made evaluation (its NNUE nets are not public) -------------------------
ET_SRCS=$(cd ethereal/src && ls *.c | grep -v '^uci.c$')
# shellcheck disable=SC2086
build_engine ethereal rc_ethereal_main wrappers/ethereal.c ethereal/src "" '-DUSE_NNUE=0 -DUSE_POPCNT' c $ET_SRCS pyrrhic/tbprobe.c

# --- Weiss 2.0 (GPL-3.0, C): hand-made evaluation ----------------------------------------------------------
WE_SRCS=$(cd weiss/src && ls *.c tuner/*.c query/*.c noobprobe/*.c onlinesyzygy/*.c | grep -v '^uci.c$')
# shellcheck disable=SC2086
build_engine weiss rc_weiss_main wrappers/weiss.c weiss/src "" '-DRC_EXPLICIT_INIT' c $WE_SRCS pyrrhic/tbprobe.c

# --- Laser 1.7 (GPL-3.0): hand-made evaluation -------------------------------------------------------------
build_engine laser rc_laser_main wrappers/laser.cpp laser/src '-std=c++11' "" cxx \
  bbinit.cpp board.cpp common.cpp eval.cpp hash.cpp search.cpp moveorder.cpp syzygy/tbprobe.cpp

# --- Arasan 26.1 (MIT, Jon Dart; its net is MIT too) --------------------------------------------------------
build_engine arasan rc_arasan_main wrappers/arasan.cpp arasan/src \
  "-std=c++17 -fno-rtti -fno-strict-aliasing -DUSE_INTRINSICS -DUSE_ASM -D_64BIT -DSYZYGY_TBS -DSMP_STATS -DARASAN_VERSION=26.1 -DRC_FIX_SELECT -DNETWORK=arasanv8-20261005.nnue -DRAMA_NO_EXIT_WITHOUT_NET -DSIMD -DNEON -I$PWD/arasan/src -I$PWD/arasan/src/nnue" \
  "" cxx tester.cpp bench.cpp protocol.cpp input.cpp globals.cpp board.cpp boardio.cpp material.cpp chess.cpp attacks.cpp \
  bitutil.cpp chessio.cpp epdrec.cpp bhash.cpp scoring.cpp see.cpp movearr.cpp notation.cpp options.cpp bitprobe.cpp \
  bookread.cpp bookwrit.cpp search.cpp searchc.cpp learn.cpp movegen.cpp hash.cpp calctime.cpp eco.cpp legal.cpp stats.cpp \
  threadp.cpp threadc.cpp evaluate.cpp syzygy.cpp syzygy/src/tbprobe.c

# --- RubiChess 20240817 (GPL-3.0; bundled zlib, zlib licence) ----------------------------------------------
RU_SRCS=$(cd rubichess/src && ls *.cpp zlib/*.c | grep -v '^main.cpp$')
# shellcheck disable=SC2086
build_engine rubichess rc_rubichess_main wrappers/rubichess.cpp rubichess/src \
  "-std=c++11 -DIS_64BIT -DUSE_ZLIB -DUSE_NEON -DUSE_ARM64 -DGITVER=\"20240817\" -DGITID=\"3e56589\" -I$PWD/rubichess/src/zlib" \
  '-DHAVE_UNISTD_H -include stdio.h' c $RU_SRCS   # stdio first: old zlib defines fdopen() as a macro on Apple

# --- Rodent IV 0.33 (GPL-3.0): hand-made evaluation, embedded = no personality/book files (patch) ------------
RD_SRCS=$(cd rodent/sources/src && ls *.cpp | grep -v '^main.cpp$')
# shellcheck disable=SC2086
build_engine rodent rc_rodent_main wrappers/rodent.cpp rodent/sources/src \
  '-std=c++14 -fno-rtti -DRODENT_EMBEDDED -DNO_MM_POPCNT' "" cxx $RD_SRCS

# --- Xiphos 0.6 (GPL-3.0, C): hand-made evaluation; builtins instead of x86 asm (patch) ----------------------
XI_SRCS=$(cd xiphos/src && ls *.c | grep -v '^main.c$')
# shellcheck disable=SC2086
build_engine xiphos rc_xiphos_main wrappers/xiphos.c xiphos/src "" '-DXIPHOS_PORTABLE' c $XI_SRCS fathom/tbprobe.c

# --- Demolito 2021-10-04 (GPL-3.0, C): hand-made evaluation; tables set up explicitly (patch) ----------------
DE_SRCS=$(cd demolito/src && ls *.c | grep -v '^main.c$')
# shellcheck disable=SC2086
build_engine demolito rc_demolito_main wrappers/demolito.c demolito/src "" '-DVERSION="20211004" -DRC_EXPLICIT_INIT' c $DE_SRCS

# --- Texel 1.12 (GPL-3.0; 6.5 MB LZMA net embedded by incbin; Gaviota TB code MIT, LZMA public domain) -------
# -I$PWD/texel: the assembler finds .incbin "nndata.tbin.compr" through the -I dirs
TXL=$PWD/texel/lib/texellib
TX_INC="-I$TXL -I$TXL/book -I$TXL/debug -I$TXL/hw -I$TXL/nn -I$TXL/tb -I$TXL/util -I$TXL/tb/gtb/sysport -I$TXL/tb/gtb/compression -I$TXL/tb/gtb/compression/lzma -I$PWD/texel"
TX_SRCS=$(cd texel && { find lib/texellib -name '*.cpp'; find lib/texellib/tb/gtb -name '*.c'; } | sort; echo app/texel/enginecontrol.cpp app/texel/tuigame.cpp app/texel/uciprotocol.cpp)
# shellcheck disable=SC2086
build_engine texel rc_texel_main wrappers/texel.cpp texel \
  "-std=c++17 -DUSE_NEON -DUSE_CTZ -DUSE_PREFETCH $TX_INC" "$TX_INC" c $TX_SRCS

# --- Marvin 6.3.0 (GPL-3.0, C; 1.5 MB net embedded by incbin; Fathom MIT, incbin Unlicense) -------------------
# USE_NEON is required (the generic simd.c path does not compile upstream); -I$PWD/marvin finds res/eval.nnue
MV_SRCS=$(cd marvin && ls src/*.c | grep -v '^src/main.c$')
# shellcheck disable=SC2086
build_engine marvin rc_marvin_main wrappers/marvin.c marvin "" \
  "-DIS_64BIT -DUSE_POPCNT -DUSE_NEON -DAPP_ARCH=\"aarch64\" -DNETFILE_NAME=\"res/eval.nnue\" -DAPP_VERSION=\"6.3.0\" -funroll-loops -I$PWD/marvin/import/fathom -I$PWD/marvin/import/incbin -I$PWD/marvin/src -I$PWD/marvin" c \
  $MV_SRCS import/fathom/tbprobe.c

# --- Halogen 16 (GPL-3.0; Pyrrhic MIT): net from a file (EvalFile, converted on load) ---------------------
HG_SRCS="chessboard/board_state.cpp chessboard/game_state.cpp evaluation/evaluate.cpp movegen/move.cpp movegen/movegen.cpp
  network/network.cpp numa/numa.cpp search/cuckoo.cpp search/data.cpp search/history.cpp search/search.cpp
  search/staged_movegen.cpp search/static_exchange_evaluation.cpp search/syzygy.cpp search/zobrist.cpp search/limit/time.cpp
  search/transposition/table.cpp search/transposition/entry.cpp search/thread.cpp test/static_exchange_evaluation_test.cpp
  third-party/Pyrrhic/tbprobe.cpp uci/uci.cpp datagen/datagen.cpp datagen/encode.cpp utility/arch.cpp"
# shellcheck disable=SC2086
build_engine halogen rc_halogen_main wrappers/halogen.cpp halogen/src \
  "-std=c++20 -ffp-contract=off -DHALOGEN_EXTERNAL_NET -DUSE_NEON -I$PWD/halogen/src" "" cxx $HG_SRCS

# --- Smallbrain 7.0 (GPL-3.0; Fathom MIT): net embedded (789 KB) ------------------------------------------
SB_SRCS=$(cd smallbrain/src && ls *.cpp | grep -v '^main.cpp$')
# shellcheck disable=SC2086
build_engine smallbrain rc_smallbrain_main wrappers/smallbrain.cpp smallbrain/src \
  "-std=c++17 -funroll-loops -DNETWORK_NAME=\"nn-dfb6dafd17fab88-380.nnue\" -DEVALFILE=\"$PWD/smallbrain/src/nn-dfb6dafd17fab88-380.nnue\" -DGIT_DATE=\"20230129\" -DGIT_SHA=\"f1192fb\"" "" cxx \
  $SB_SRCS syzygy/Fathom/src/tbprobe.cpp tests/tests.cpp

# --- Altair 7.0.0 (MIT, Alexander Tian): own NEON code; net (4.7 MB) embedded with incbin --------------------
# -I$PWD/altair: incbin's ".incbin \"src/solaris-net.bin\"" is found through the include path (not the cwd).
# -include iterator: useful.cpp uses std::back_inserter without <iterator> (libc++ does not pull it in).
AL_SRCS="evaluation.cpp move.cpp perft.cpp position.cpp search.cpp useful.cpp uci.cpp bench.cpp see.cpp bitboard.cpp
  move_ordering.cpp datagen.cpp nnue.cpp"
# shellcheck disable=SC2086
build_engine altair rc_altair_main wrappers/altair.cpp altair/src "-std=c++20 -include iterator -I$PWD/altair" "" cxx $AL_SRCS

# --- Renegade 1.3.1 (MIT, Krisztian Peocz): net from a file (EvalFile); NEON output layer in our patch ----------
RG_SRCS="Board.cpp Engine.cpp Histories.cpp Magics.cpp Neural.cpp Position.cpp Reporting.cpp Search.cpp Transpositions.cpp Utils.cpp"
# shellcheck disable=SC2086
build_engine renegade rc_renegade_main wrappers/renegade.cpp renegade/Renegade "-std=c++20 -funroll-loops -DRENEGADE_EXTERNAL_NET -DRC_NO_STD_FORMAT" "" cxx $RG_SRCS

# --- Minic 3.46 (GPL-3.0, Vivien Clauzon; Fathom MIT): generic C++ + -fopenmp-simd (as Minic's own Mac/Android builds);
#     no embedded net: NNUEFile option, hand-made evaluation without it
MN_SRCS=$(cd minic && ls Source/*.cpp Source/nnue/*.cpp Source/nnue/learn/*.cpp | grep -v '^Source/minic.cpp$')
# shellcheck disable=SC2086
build_engine minic rc_minic_main wrappers/minic.cpp minic \
  "-std=c++20 -fno-math-errno -funroll-loops -fopenmp-simd -I$PWD/minic/Source -I$PWD/minic/Source/nnue -I$PWD/minic/Fathom/src" \
  "-I$PWD/minic/Fathom/src" c $MN_SRCS Fathom/src/tbprobe.c

# --- The SIMDe engines (x86 AVX2/SSE NNUE code mapped to NEON by SIMDe 0.8.2, MIT) ---------------------------
SIMDE="-I$PWD/simde-0.8.2"

# Obsidian 16 (GPL-3.0; Fathom MIT)
OB_SRCS=$(cd obsidian/src && ls *.cpp | grep -v '^main.cpp$')
# shellcheck disable=SC2086
build_engine obsidian rc_obsidian_main wrappers/obsidian.cpp obsidian/src \
  "-std=c++17 -fno-math-errno -funroll-loops -DOBSIDIAN_SIMDE -DNO_EMBED_NET -I$PWD/compat/obsidian $SIMDE" "" cxx \
  $OB_SRCS fathom/src/tbprobe.c

# Alexandria 9.1 (GPL-3.0)
AX_SRCS=$(cd alexandria/src && ls *.cpp | grep -v '^main.cpp$')
# shellcheck disable=SC2086
build_engine alexandria rc_alexandria_main wrappers/alexandria.cpp alexandria/src \
  "-std=c++2b -funroll-loops -DNO_EMBED_NET -DEVALFILE=\"none\" -DUSE_AVX2 -DUSE_SIMD -DALEXANDRIA_SIMDE -I$PWD/compat/alexandria $SIMDE" "" cxx \
  $AX_SRCS

# Seer 2.8 (GPL-3.0; Fathom MIT, incbin Unlicense)
SE_SRCS=$(cd seer && ls src/*.cc src/search/*.cc src/chess/*.cc src/engine/*.cc | grep -v '^src/seer.cc$')
# shellcheck disable=SC2086
build_engine seer rc_seer_main wrappers/seer.cpp seer \
  "-std=c++17 -DSEER_NO_EMBED_NET -fconstexpr-steps=1000000000 -DSEER_SIMDE_SSSE3 $SIMDE -I$PWD/seer/include -I$PWD/seer/incbin -I$PWD/seer/syzygy" "" cxx \
  $SE_SRCS syzygy/tbprobe.cc

# Igel 3.8 (GPL-3.0)
IG_SRCS=$(cd igel/src && ls *.cpp | grep -v '^main.cpp$')
# shellcheck disable=SC2086
build_engine igel rc_igel_main wrappers/igel.cpp igel/src \
  "-std=c++17 -funroll-loops -D_BTYPE=0 -DSYZYGY_SUPPORT=TRUE -DUSE_AVX2=1 -DIGEL_EXTERNAL_NET -DEVALFILE=\"none\" -I$PWD/compat/igel $SIMDE" "" cxx \
  $IG_SRCS fathom/tbprobe.cpp

# Winter 5.0 (GPL-3.0; 2.6 MB net embedded by incbin; SSE float code -> NEON by SIMDe; incbin Unlicense)
# -I$PWD/winter: the assembler finds the relative .incbin "rn16HD64b.bin" through the -I dirs
WI_SRCS=$(cd winter/src && ls *.cc general/*.cc | grep -v '^main.cc$')
# shellcheck disable=SC2086
build_engine winter rc_winter_main wrappers/winter.cpp winter/src \
  "-std=c++17 -I$PWD/winter/src -I$PWD/winter/src/general -I$PWD/compat/winter $SIMDE -I$PWD/winter" "" cxx \
  $WI_SRCS

# Patricia 5.1 (MIT; Fathom MIT): nets embedded (3 x 1.5 MB); one translation unit (patricia.cpp, in the wrapper)
build_engine patricia rc_patricia_main wrappers/patricia.cpp patricia/engine/src \
  "-std=c++20 -ffast-math -DPATRICIA_SIMDE -DPATRICIA_RETURN_ON_QUIT -DPATRICIA_NET_DIR=\"$PWD/patricia/engine/nets\" -I$PWD/compat/patricia $SIMDE" "" c \
  fathom/src/tbprobe.c

ls -la "$OUT"/*.o
