#!/bin/sh
# Fetches the engines' official source code and nets into iosApp/engine/ (not kept in this repository).
# Run on the build machine before `xcodegen generate` (the GitHub Actions workflow does it).
# Every download is pinned to a release tag and checked against its sha256.
set -eu
cd "$(dirname "$0")"

fetch() {   # url file sha256
  if [ -f "$2" ] && echo "$3  $2" | shasum -a 256 -c - >/dev/null 2>&1; then return 0; fi
  curl -fsSL --retry 3 -L -o "$2.part" "$1"
  echo "$3  $2.part" | shasum -a 256 -c -
  mv "$2.part" "$2"
}

# Stockfish 19 (GPL-3.0, the Stockfish developers) + its net (nn-1a298aa575a0, 98.5 MB, shipped in the app bundle)
SF_TAG=sf_19
SF_NET=nn-1a298aa575a0.nnue
SF_NET_SHA=1a298aa575a085434d29027978dc36867fe9c5bcea9376654b7a8eba1e52dfc2
if [ ! -f stockfish/src/main.cpp ]; then
  curl -fsSL --retry 3 -o sf.tar.gz "https://github.com/official-stockfish/Stockfish/archive/refs/tags/$SF_TAG.tar.gz"
  rm -rf stockfish && mkdir stockfish
  tar xzf sf.tar.gz -C stockfish --strip-components 1
  rm sf.tar.gz
fi
mkdir -p nets
fetch "https://tests.stockfishchess.org/api/nn/$SF_NET" "nets/$SF_NET" "$SF_NET_SHA"

# Stockfish 19 Lite (GPL-3.0, the Stockfish developers + Lite mode by nmrugg/stockfish.js; small net by sscg13):
# the engine that is in the app from the first start (owner dec03: small app, the full net downloads once)
SFL_COMMIT=0dc3d0ac03705353dad6659c0dad4597cdee4021
SFL_NET=nn-61e7af4bb97d.nnue
SFL_NET_SHA=61e7af4bb97d51eeeb25d322916f86513b5cd3a827ce189c98c6e31946f99e5b
if [ ! -f stockfish-lite/src/main.cpp ]; then
  curl -fsSL --retry 3 -o sfl.tar.gz "https://github.com/nmrugg/stockfish.js/archive/$SFL_COMMIT.tar.gz"
  rm -rf stockfish-lite && mkdir stockfish-lite
  tar xzf sfl.tar.gz -C stockfish-lite --strip-components 1
  rm sfl.tar.gz
fi
# upstream typo in the native (non-web) path of main.cpp at this commit: uci.loop() on a unique_ptr
sed -i.bak 's/^    uci\.loop();$/    uci->loop();/' stockfish-lite/src/main.cpp && rm -f stockfish-lite/src/main.cpp.bak
fetch "https://tests.stockfishchess.org/api/nn/$SFL_NET" "nets/$SFL_NET" "$SFL_NET_SHA"

echo "engines ready: stockfish ($SF_TAG), stockfish-lite ($SFL_COMMIT)"

# ---------------------------------------------------------------------------------------------------------------
# The other engines: official source at a pinned commit (GitHub archive), plus our patch where the engine must
# load its net from a file (patches/, the same changes as in Rama Chess for Android; all behind build flags).
# fetch_src <dir> <owner/repo> <commit> [patch]
fetch_src() {
  [ -f "$1/.rc-fetched-$3" ] && return 0
  rm -rf "$1" && mkdir -p "$1"
  curl -fsSL --retry 3 -L -o "$1.tar.gz" "https://github.com/$2/archive/$3.tar.gz"
  tar xzf "$1.tar.gz" -C "$1" --strip-components 1 && rm "$1.tar.gz"
  # some upstream sources have Windows line ends (Berserk); our patches are made against plain line ends
  find "$1" -type f \( -name '*.c' -o -name '*.h' -o -name '*.cpp' -o -name '*.hpp' -o -name '*.cc' -o -name '*.inc' \) \
    -exec perl -pi -e 's/\r$//' {} +
  if [ -n "${4:-}" ]; then
    if ! (cd "$1" && GIT_CEILING_DIRECTORIES="$(cd .. && pwd)" git apply -p1 --whitespace=nowarn "$PWD/../patches/$4"); then
      echo "--- patch $4 does not apply; what is there:"; f=$(grep -m1 '^+++ b/' "patches/$4" | cut -c7-)
      ls -la "$1" | head; wc -c "$1/$f"; head -c 400 "$1/$f" | od -c | head -8; head -12 "patches/$4" | od -c | head -12
      exit 1
    fi
  fi
  touch "$1/.rc-fetched-$3"
}
fetch_src berserk     jhonnold/berserk        8ae895a6151695be4a50d4fb65b0c131659c513a berserk-14-external-net.patch
fetch_src clover      lucametehau/CloverEngine e647926a8f23b6b93f7f27c01cb6f686909ec482 clover-evalfile.patch
fetch_src koivisto    Luecx/Koivisto          2895237d7a4ff267752fb19852ce9868bdccb753 koivisto-evalfile.patch
fetch_src caissa      Witek902/Caissa         bb725799e9b19ebdaa0d584f5433fc1c3019e349
fetch_src plentychess Yoshie2000/PlentyChess  50ad9f1b523063cbbbf599fe0547f42870fe2906 plentychess-8-external-net.patch
fetch_src stormphrax  Ciekce/Stormphrax       582965517ed2032d41a6b4cd6c2e66b1b934e2ad stormphrax-8.0.0-external-net.patch
echo "engines ready: berserk clover koivisto caissa plentychess stormphrax"

# Nets for the CI self-test only, from each author's own release (sha256 = the ones the app checks).
# The app itself downloads them from ramachess.com on first use (ramachess.com refuses data-centre machines).
if [ "${RC_TEST_NETS:-0}" = "1" ]; then
  fetch https://github.com/jhonnold/berserk-networks/releases/download/networks/berserk-9b84c340af7e.nn nets/berserk.nn 9b84c340af7e45f6e07f0046235ccb327f4ae0840c8ee2c4b97b99121e5c5084
  fetch https://raw.githubusercontent.com/lucametehau/CloverEngine/e647926a8f23b6b93f7f27c01cb6f686909ec482/src/quantised.nnue nets/clover.nnue 605aa6d9cc676f299a81e048e3c4c4cca8c9899c977b2d49a7bb0c0de202b114
  fetch https://raw.githubusercontent.com/Luecx/KoivistoNetworks/8cae81230c6bf36733a292ee7633602dfbbe9c49/default.net nets/koivisto.net cbca457c7e0f1cb9b2ff9a84c2e733479aafed3349cc44eac4fa0dd6af17dab7
  fetch https://github.com/Witek902/Caissa-Nets/releases/download/eval-ml-8-152B-spsa/eval-ml-8-152B-spsa.pnn nets/caissa.pnn ee9f6bbb0ef6cd1f38a13cf095340968c2ad18d0fa1359d493043e61acc829fa
  fetch https://github.com/Yoshie2000/PlentyNetworks/releases/download/0178r/0178r.bin nets/plentychess.bin 663e0531ac71c6c7c6d3bc4f1fac923bf69136f9786fa1da5c4ac25382aee54b
  fetch https://github.com/Ciekce/stormphrax-nets/releases/download/undertown/undertown.nnue nets/stormphrax.nnue 04d651e078b7c7334709dbd772d40a23c0a5480e93e19521a03020c7d633f2cf
fi
