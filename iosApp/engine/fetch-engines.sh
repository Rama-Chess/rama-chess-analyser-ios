#!/bin/sh
# Fetches the engines' official source code and nets into iosApp/engine/ (not kept in this repository).
# Run on the build machine before `xcodegen generate` (the GitHub Actions workflow does it).
# Every download is pinned to a release tag and checked against its sha256.
set -eu
cd "$(dirname "$0")"

fetch() {   # url file sha256
  if [ -f "$2" ] && echo "$3  $2" | shasum -a 256 -c - >/dev/null 2>&1; then return 0; fi
  curl -fsSL --retry 3 -o "$2.part" "$1"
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

echo "engines ready: stockfish ($SF_TAG)"
