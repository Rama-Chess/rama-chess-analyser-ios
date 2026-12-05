package com.ramachess.platform

// The chess engines (Stockfish, Fairy-Stockfish) speak UCI over text lines. On Android each one is
// a child process: lines go to its stdin, answers come from its stdout. iOS forbids child
// processes, so the engine code talks to this instead; the UCI logic above it is unchanged.
//
//   desktop: really starts the engine program as a child process, if one is installed
//   iOS:     the engine is compiled INTO the app and reached through IosEngineBridge
//            (see NativeEngineProcess.ios.kt) - a TODO skeleton until the engine is linked in

/** The engine's stdin. Same three calls the Android code makes on its BufferedWriter. */
interface EngineWriter {
    /** May throw an IOException when the engine has gone. */
    fun write(text: String)
    fun newLine()
    fun flush()
}

/** The engine's stdout. */
interface EngineReader {
    /** Waits for the next line. Null when the engine has stopped. May throw an IOException. */
    fun readLine(): String?
}

expect class NativeEngineProcess {
    val writer: EngineWriter
    val reader: EngineReader

    /** False once the engine has exited or been destroyed. */
    fun isAlive(): Boolean

    /** Stops the engine now. */
    fun destroy()
}

/**
 * Where engine [engine] ("stockfish" or "fairy") can be started from, or null when this device
 * has none. The text is only a label for the log on iOS; on desktop it is the program's path.
 */
expect fun nativeEnginePath(engine: String): String?

/**
 * Starts the engine found by [nativeEnginePath]. [workingDir] is a folder the engine may write to.
 * Throws when it cannot be started.
 */
expect fun startNativeEngine(path: String, workingDir: String): NativeEngineProcess

/**
 * iOS port (owner nov05: "Only Arasan engine will go inside the app ... we will name it RamaChess Engine"):
 * the ONE engine built into this app, or null where the full Android engine list applies (desktop).
 * When set, it takes the place of the app's main engine (id "sf19"), so every screen uses it unchanged.
 */
class OnlyEngine(
    val lib: String,          // the engine's name for [startNativeEngine]
    val name: String,         // what the user sees
    val netOption: String,    // UCI option that takes the brain file's path
    val netPath: String?,     // the brain file inside the app, null = none
    val author: String,
    val licence: String,
    val source: String,
    val elo: Int,
)

expect fun platformOnlyEngine(): OnlyEngine?

/**
 * iOS Analyser (dec03): the engines are LINKED INTO the app (iosApp/engine), several of them. True there:
 * [platformInAppEngine] decides which engines exist, and only one engine runs at a time (one shared instance).
 */
expect val platformLinksEngines: Boolean

/** iOS: the in-app name ("stockfish", "stockfish-lite", ...) of the engine whose Android library is [lib], or null. */
expect fun platformInAppEngine(lib: String): String?

/** iOS: a net packed inside the app for the engine whose Android library is [lib] (Lite's small net), or null. */
expect fun platformBundledNet(lib: String): String?

/**
 * How hot the phone is (owner dec05: "engines heat up"): 0 nominal, 1 fair, 2 serious, 3 critical
 * (iOS NSProcessInfo.thermalState). The engine uses fewer threads / a depth cap when it is 2 or more.
 */
expect fun platformThermalState(): Int
