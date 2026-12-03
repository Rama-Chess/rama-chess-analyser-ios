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
CBASE="-target $TARGET -isysroot $SYSROOT -std=gnu11 -O3 -DNDEBUG -w -include $PWD/rc_engine_prefix.h -I$PWD"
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
      exec $RC_CXX_BIN $RC_BASE $RC_CXXFLAGS -x c++ -c "$src" -o "$o"
    else
      # shellcheck disable=SC2086
      exec $RC_CC_BIN $RC_CBASE $RC_CFLAGS -c "$src" -o "$o"
    fi ;;
  *)
    # shellcheck disable=SC2086
    exec $RC_CXX_BIN $RC_BASE $RC_CXXFLAGS -c "$src" -o "$o" ;;
esac
ONE

# build_engine <name> <entry symbol> <wrapper> <source dir> "<C++ flags>" "<C flags>" <cmode c|cxx> <sources...>
# Sources are relative to the source dir. cmode cxx: .c files are compiled as C++ (Fathom in C++ engines).
build_engine() {
  name=$1; sym=$2; wrapper=$3; dir=$4; export RC_CXXFLAGS="$5" RC_CFLAGS="$6" RC_CMODE="$7"; shift 7
  obj="$OUT/$name.o"
  if [ -f "$obj" ] && [ -z "$(find "$wrapper" "$dir" rc_engine_prefix.h build-engines.sh -newer "$obj" -type f 2>/dev/null | head -1)" ]; then
    echo "$name: up to date"; return 0
  fi
  echo "$name: compiling $(($# + 1)) files"
  work="$OUT/obj-$name"
  rm -rf "$work"; mkdir -p "$work"
  for f in "$@"; do echo "$dir/$f"; done > "$work.list"
  echo "$wrapper" >> "$work.list"
  xargs -P "$JOBS" -I{} sh "$OUT/compile-one.sh" "$work" {} < "$work.list"
  # -r: one relocatable object; only the entry stays global, the rest is made local (no clashes)
  xcrun --sdk "$SDK" ld -r -arch arm64 -exported_symbol "_$sym" "$work"/*.o -o "$obj"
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
  "-std=c++17 -fno-rtti -fno-strict-aliasing -DUSE_INTRINSICS -DUSE_ASM -D_64BIT -DSYZYGY_TBS -DSMP_STATS -DARASAN_VERSION=26.1 -DNETWORK=arasanv8-20261005.nnue -DRAMA_NO_EXIT_WITHOUT_NET -DSIMD -DNEON -I$PWD/arasan/src -I$PWD/arasan/src/nnue" \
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

ls -la "$OUT"/*.o
