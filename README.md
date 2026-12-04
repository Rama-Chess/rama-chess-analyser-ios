# Rama Chess Analyser (iPhone)

The chess analyser of [Rama Chess](https://ramachess.com), as its own iPhone app: set up or import a game,
and let the engines analyse every move.

- **Engines inside the app.** iOS does not allow an app to start other programs, so each engine is compiled
  into the app and runs on its own thread (`iosApp/engine/rc_engine.cpp`). Stockfish 19 first; Leela Chess Zero
  and other open-source engines follow.
- **Free:** Stockfish 19 (2 threads, 256 MB hash). **Rama Analyser Pro** (monthly subscription): every engine,
  all CPU cores, a bigger hash.
- **Built only by GitHub Actions** from this repository (`.github/workflows/ios.yml`): engine self-test,
  simulator build, screenshots.

## Build

```sh
sh iosApp/engine/fetch-engines.sh     # official engine sources + nets (pinned tags, sha256-checked)
cd iosApp && xcodegen generate         # needs XcodeGen; then open RamaAnalyser.xcodeproj
```

The shared UI is Kotlin Multiplatform + Compose (`shared/`); `./gradlew :shared:run` opens it on a desktop.

## Licence

GPL-3.0 (see `LICENSE`), like Stockfish. The engines are the work of their authors:
Stockfish 19 by the Stockfish developers (GPL-3.0, https://github.com/official-stockfish/Stockfish).

More engines in the app (each under its own licence; our changes for iOS are the patches in `iosApp/engine/patches/`,
the full list with authors is in the app under Credits & Licences):

| Engine | Author | Licence | Source |
|---|---|---|---|
| Halogen 16 | Kieren Pearson | GPL-3.0-only | https://github.com/KierenP/Halogen/tree/v16 |
| Renegade 1.3.1 | Krisztián Peőcz | MIT | https://github.com/pkrisz99/Renegade/tree/v1.3.1 |
| Patricia 5.1 | Adam Kulju | MIT | https://github.com/Adam-Kulju/Patricia/tree/5.1 |
| Texel 1.12 | Peter Österlund | GPL-3.0-or-later | https://github.com/peterosterlund2/texel/tree/1.12 |
| Winter 5.0 | Jonathan Rosenthal | GPL-3.0-or-later | https://github.com/rosenthj/Winter/tree/v5.0 |
| Minic 3.46 | Vivien Clauzon | GPL-3.0-only | https://github.com/tryingsomestuff/Minic/tree/3.46 |
| Altair 7.0.0 | Alexander Tian | MIT | https://github.com/Alex2262/AltairChessEngine/tree/v7.0.0 |
| Marvin 6.3.0 | Martin Danielsson | GPL-3.0-or-later | https://github.com/bmdanielsson/marvin-chess/tree/v6.3.0 |
| Smallbrain 7.0 | Max (Disservin) | GPL-3.0 | https://github.com/Disservin/Smallbrain/tree/7.0.0 |
| Xiphos 0.6 | Milos Tatarevic | GPL-3.0-or-later | https://github.com/milostatarevic/xiphos/tree/v0.6 |
| Demolito 2021-10-04 | Lucas Braesch | GPL-3.0-or-later | https://github.com/lucasart/Demolito/tree/20211004 |
| Rodent IV 0.33 | Pawel Koziol, Bernhard C. Maerz | GPL-3.0-or-later | https://github.com/nescitus/rodent-iv |

Bundled third-party code in some of them: Fathom / Pyrrhic tablebase probing (MIT), incbin (Unlicense),
SIMDe 0.8.2 (MIT), Gaviota TB probing (MIT) and the LZMA SDK (public domain) in Texel.
