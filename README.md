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
