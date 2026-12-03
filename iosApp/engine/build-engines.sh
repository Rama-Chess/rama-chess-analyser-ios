#!/bin/sh
# Compiles every engine into ONE prelinked object (engine/build/<platform>/<engine>.o) in which only the
# engine's renamed main() (_rc_<engine>_main) stays global. Everything else becomes local to that object,
# so engines with the same symbol names (two Stockfish builds, C engines with "search", "evaluate", ...)
# can live side by side in one app. The app (project.yml) and the self-test link these objects.
#
# Usage: build-engines.sh <iphoneos | iphonesimulator | macosx>    (run fetch-engines.sh first)
# An engine is rebuilt only when its sources, its wrapper or this script are newer than its object.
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
# Every engine: C++17, -O3, its exit() turned into "end the engine thread" (rc_engine_prefix.h).
BASE="-target $TARGET -isysroot $SYSROOT -std=c++17 -O3 -DNDEBUG -w -include $PWD/rc_engine_prefix.h -I$PWD"

# build_engine <name> <entry symbol> <wrapper.cpp> <source dir> "<flags>" <sources relative to the source dir...>
build_engine() {
  name=$1; sym=$2; wrapper=$3; dir=$4; flags=$5; shift 5
  obj="$OUT/$name.o"
  if [ -f "$obj" ] && [ -z "$(find "$wrapper" "$dir" rc_engine_prefix.h build-engines.sh -newer "$obj" -type f 2>/dev/null | head -1)" ]; then
    echo "$name: up to date"; return 0
  fi
  echo "$name: compiling $(($# + 1)) files"
  work="$OUT/obj-$name"
  rm -rf "$work"; mkdir -p "$work"
  list=""
  for f in "$@"; do list="$list $dir/$f"; done
  # shellcheck disable=SC2086
  printf '%s\n' "$wrapper" $list | xargs -P "$JOBS" -I{} sh -c \
    'o="$0/$(echo "$1" | tr "/." "__").o"; '"$CXX $BASE $flags"' -c "$1" -o "$o"' "$work" {}
  # -r: one relocatable object; only the entry stays global, the rest is made local (no clashes)
  xcrun --sdk "$SDK" ld -r -arch arm64 -exported_symbol "_$sym" "$work"/*.o -o "$obj"
  echo "$name: $(du -k "$obj" | cut -f1) KB"
}

# --- Stockfish 19 (full net, downloaded once by the app) --------------------------------------------------
SF_SRCS="attacks.cpp benchmark.cpp bitboard.cpp evaluate.cpp misc.cpp movegen.cpp movepick.cpp position.cpp
  search.cpp thread.cpp timeman.cpp tt.cpp uci.cpp ucioption.cpp tune.cpp syzygy/tbprobe.cpp
  nnue/nnue_accumulator.cpp nnue/nnue_misc.cpp nnue/network.cpp engine.cpp score.cpp memory.cpp"
SF_FLAGS="-DIS_64BIT -DUSE_POPCNT -DUSE_NEON=8 -DNNUE_EMBEDDING_OFF"
# shellcheck disable=SC2086
build_engine stockfish rc_stockfish_main sf_main.cpp stockfish/src "$SF_FLAGS -Istockfish/src" \
  $SF_SRCS nnue/features/half_ka_v2_hm.cpp nnue/features/full_threats.cpp nnue/features/pp_3wide.cpp

# --- Stockfish 19 Lite (small net inside the app: works from the first start) ----------------------------
# shellcheck disable=SC2086
build_engine stockfish-lite rc_stockfish_lite_main sf_lite_main.cpp stockfish-lite/src "$SF_FLAGS -DUSE_LITE_NET -Istockfish-lite/src" \
  $SF_SRCS nnue/features/p_hm.cpp

ls -la "$OUT"/*.o
