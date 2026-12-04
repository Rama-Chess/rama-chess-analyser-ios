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
fetch_src sf18        official-stockfish/Stockfish cb3d4ee9b47d0c5aae855b12379378ea1439675c
fetch_src sf171       official-stockfish/Stockfish 03e27488f3d21d8ff4dbf3065603afa21dbd0ef3
fetch_src ethereal    AndyGrant/Ethereal      96cde8d2f82a3ab0536bf33572405fda96f6e236
fetch_src weiss       TerjeKir/weiss          0db49c7270f5c6286a983390a5ea2780e1e0c9f4 weiss-2.0-explicit-init.patch
fetch_src laser       jeffreyan11/laser-chess-engine 96bfbdba8d064442626e1bb23e02473a46559a2e
fetch_src arasan      jdart1/arasan-chess     0c0bebd04b5e5b99560cfd0998fd1cc48a97f8a9 arasan-26.1-no-exit-without-net.patch
fetch_src arasan/src/syzygy jdart1/Fathom c9c6fef0dddc05d2e242c183acf5833149ab676d   # Arasan's submodule (Fathom, MIT)
fetch_src rubichess   Matthies/RubiChess      3e56589fea1ab3a9e06796290cbd1e9f805bfc1b rubichess-20240817-alloc-threads-null-cache.patch
echo "engines ready: sf18 sf171 ethereal weiss laser arasan rubichess"
fetch_src rodent      nescitus/rodent-iv      e8d84c8c8c189a1cf4eb27c578fc573af3b916d2 rodent-iv-embedded.patch
fetch_src xiphos      milostatarevic/xiphos   e7ba1a4d44a59c3fa076666a3814f2487153a8a5 xiphos-0.6-portable.patch
fetch_src demolito    lucasart/Demolito       5b0da457adc5053d4c968198cb6e36a6af131933 demolito-20211004-explicit-init.patch
fetch_src texel       peterosterlund2/texel   bd5698c67f3c1841db623296cfd49d4a37abd5a3 texel-1.12-main-return.patch
fetch_src marvin      bmdanielsson/marvin-chess e87a148d611ddc3fcbcf0c7a0d16d6d0e76a5161
fetch_src halogen     KierenP/Halogen         fa6d24a5423a20b4530723cd0f6f76d4da0581d8 halogen-16-external-net.patch
fetch_src smallbrain  Disservin/Smallbrain    f1192fbafd94cf16035548effb3fc9cab6570f17 smallbrain-7.0.0-reentry.patch
fetch_src altair      Alex2262/AltairChessEngine 9b52e0e14963acf6409cc183fda01455d8059b7b
fetch_src renegade    pkrisz99/Renegade       bb590fdff3d6f9763ad6aed040ee53c89faea507 renegade-1.3.1-external-net.patch
fetch_src minic       tryingsomestuff/Minic   1e7c0ecb31e06e4bd80d14e529c3dcf01d120c2f minic-3.46-no-powercap-throw.patch
fetch_src minic/Fathom jdart1/Fathom          f08df228fcc62883a577ce66d4d72473f608aadd   # Minic's submodule (Fathom, MIT); after minic (a re-fetch of minic deletes it)
echo "engines ready: rodent xiphos demolito texel marvin halogen smallbrain altair renegade minic"
# Engines whose NNUE code is written for x86 AVX2/SSE only: SIMDe 0.8.2 (MIT) maps those instructions to NEON,
# through the small shim headers in compat/<engine>/ (the same as in Rama Chess for Android).
fetch_src simde-0.8.2 simd-everywhere/simde  v0.8.2
fetch_src obsidian    gab8192/Obsidian        2838ce52c1a3f997cb1175b360cd8c6b2ae6791c obsidian-16-external-net.patch
fetch_src alexandria  PGG106/Alexandria       f49c4c2d081988ca36ac18378a42250f7601fcb0 alexandria-9.1.0-external-net.patch
fetch_src seer        connormcmonigle/seer-nnue f9b341ea1ffc79fde5acf7e6f382c3a4e29a8e19 seer-2.8.0-external-net.patch
fetch_src igel        vshcherbyna/igel        c33d6fbfa4962726228fa17180a563544ffa9f7d igel-external-net.patch
fetch_src winter      rosenthj/Winter         456b1393a939ae497990052fdda757b24d6bb38d winter-5.0-reentry.patch
fetch_src patricia    Adam-Kulju/Patricia     f1ee4273c6e6068bd6ec0d53ca91c1c391543f85 patricia-5.1-rama.patch
echo "engines ready: obsidian alexandria seer igel winter patricia (SIMDe 0.8.2)"

# Nets for the CI self-test only, from each author's own release (sha256 = the ones the app checks).
# The app itself downloads them from ramachess.com on first use (ramachess.com refuses data-centre machines).
if [ "${RC_TEST_NETS:-0}" = "1" ]; then
  fetch https://github.com/jhonnold/berserk-networks/releases/download/networks/berserk-9b84c340af7e.nn nets/berserk.nn 9b84c340af7e45f6e07f0046235ccb327f4ae0840c8ee2c4b97b99121e5c5084
  fetch https://raw.githubusercontent.com/lucametehau/CloverEngine/e647926a8f23b6b93f7f27c01cb6f686909ec482/src/quantised.nnue nets/clover.nnue 605aa6d9cc676f299a81e048e3c4c4cca8c9899c977b2d49a7bb0c0de202b114
  fetch https://raw.githubusercontent.com/Luecx/KoivistoNetworks/8cae81230c6bf36733a292ee7633602dfbbe9c49/default.net nets/koivisto.net cbca457c7e0f1cb9b2ff9a84c2e733479aafed3349cc44eac4fa0dd6af17dab7
  fetch https://github.com/Witek902/Caissa-Nets/releases/download/eval-ml-8-152B-spsa/eval-ml-8-152B-spsa.pnn nets/caissa.pnn ee9f6bbb0ef6cd1f38a13cf095340968c2ad18d0fa1359d493043e61acc829fa
  fetch https://github.com/Yoshie2000/PlentyNetworks/releases/download/0178r/0178r.bin nets/plentychess.bin 663e0531ac71c6c7c6d3bc4f1fac923bf69136f9786fa1da5c4ac25382aee54b
  fetch https://github.com/Ciekce/stormphrax-nets/releases/download/undertown/undertown.nnue nets/stormphrax.nnue 04d651e078b7c7334709dbd772d40a23c0a5480e93e19521a03020c7d633f2cf
  fetch https://tests.stockfishchess.org/api/nn/nn-c288c895ea92.nnue nets/sf18.nnue c288c895ea924429ea9092e3f36b2b3c1f00f2a3a4c759ff7e57e79e3b43e4a7
  fetch https://tests.stockfishchess.org/api/nn/nn-1c0000000000.nnue nets/sf171.nnue 1c0000000000a67d629999d932d0c373f7450ce43cd12d0562868f4eaf9ae2ad
  fetch https://tests.stockfishchess.org/api/nn/nn-37f18f62d772.nnue nets/sf-small.nnue 37f18f62d772f3107e1d6aaca3898c130c3c86f2ab63e6555fbbca20635a899d
  fetch https://github.com/Matthies/NN/raw/main/nn-bc638d5ec9-20240730.nnue nets/rubichess.nnue bc638d5ec9f15e5de7a4d1c32f7208e4e7cf889e566d225309915ae38a6542b5
  cp arasan/network/arasanv8-20261005.nnue nets/arasan.nnue
  echo "1f98bc6c1ac615646d66d409e138225c56765ad0c1065f1ce20a22a56c631927  nets/arasan.nnue" | shasum -a 256 -c -
  fetch https://github.com/gab8192/Obsidian-nets/releases/download/nets/net87perm.bin nets/obsidian.bin 26cc34cc2f8df06d2c0c0cc0c2fade6cd354326c5c73e363fa6284d3e3362b16
  fetch https://github.com/connormcmonigle/seer-training/releases/download/0x35ddef41/q0x35ddef41.bin nets/seer.bin f2a63c40d58bc74e630fc40be9385fb5789d129f30aa2b98b024a0f8f78ec185
  fetch https://github.com/vshcherbyna/igel/releases/download/0.8/6b953e78.standard nets/igel.nnue 6b953e786f925e9df8a641b170087aae1b40071bd3495ba3b91737756b9f06d3
  fetch https://github.com/KierenP/Halogen-Networks/releases/download/150521a9/150521a9.nn nets/halogen.nn 150521a9957beb7fe90395dd5b134f75cde4e6dfc95e5d5fdee80031e7c7c9cb
  fetch https://raw.githubusercontent.com/pkrisz99/Renegade/bb590fdff3d6f9763ad6aed040ee53c89faea507/Renegade/renegade-net-36.bin nets/renegade.bin 87cefa667e1cc99f181a8f7987e97de48c697fb51d13a9b80883275c38ec0a5c
  # Minic: its net is 151 MB, so CI tests Minic with its hand-made evaluation (RC_NET_MINIC=-); the app downloads the net
  # Alexandria: its nn.net is not published as a file (only inside the release binaries), so no CI net: compile only
fi
