// Rama Chess Analyser on iOS: the engines are compiled INTO the app (iOS forbids child processes).
//
// iosApp/engine/: each engine's official source (fetched by fetch-engines.sh) + rc_engine.cpp, a C front with
// in-memory pipes and sessions; one engine is resident at a time. The Swift app hands an object implementing
// [IosEngine] to [IosEngineBridge] at start-up (iOSApp.swift, class LinkedEngine); while it is nil the engine
// is "not available". Step 1 (dec03): Stockfish 19 only (free plan); Leela and the other engines come next.
package com.ramachess.platform

import kotlin.concurrent.Volatile

/** What the Swift side implements (rc_engine.h). A session = one start(); an old session's reads get null. */
interface IosEngine {
    /** Starts the named engine ("stockfish"). A session id > 0, or 0 when it could not start. */
    fun start(engine: String): Long

    /** Sends one UCI line (no trailing newline). */
    fun writeLine(session: Long, line: String)

    /** Blocks until the engine prints a line; null when this session has stopped. */
    fun readLine(session: Long): String?

    /** Ends the session and unblocks its waiting [readLine] with null. */
    fun stop(session: Long)
}

object IosEngineBridge {
    /** Set once by the Swift app. Null = no engine is linked into this build. */
    @Volatile
    var engine: IosEngine? = null
}

/** The engine built into the app and its net (copied into the app bundle by the Xcode project, project.yml). */
private const val ENGINE = "stockfish"
private const val NET_NAME = "nn-1a298aa575a0"

@OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)
actual fun platformOnlyEngine(): OnlyEngine? = OnlyEngine(
    lib = ENGINE,
    name = "Stockfish 19",
    netOption = "EvalFile",
    netPath = platform.Foundation.NSBundle.mainBundle.pathForResource(NET_NAME, "nnue"),
    author = "The Stockfish developers",
    licence = "GPL-3.0",
    source = "https://github.com/official-stockfish/Stockfish/tree/sf_19",
    elo = 3650,
)

actual class NativeEngineProcess internal constructor(private val session: Long, private val bridge: IosEngine) {
    @Volatile
    private var alive = true

    private val pending = StringBuilder()

    actual val writer: EngineWriter = object : EngineWriter {
        override fun write(text: String) {
            pending.append(text)
        }

        override fun newLine() {
            val line = pending.toString()
            pending.clear()
            if (alive) bridge.writeLine(session, line)
        }

        override fun flush() {}
    }

    actual val reader: EngineReader = object : EngineReader {
        override fun readLine(): String? {
            if (!alive) return null
            val line = bridge.readLine(session)
            if (line == null) alive = false
            return line
        }
    }

    actual fun isAlive(): Boolean = alive

    actual fun destroy() {
        if (!alive) return
        alive = false
        bridge.stop(session)
    }
}

/** Every engine request (main "stockfish" included) goes to the built-in engine; variants ("fairy") have none. */
actual fun nativeEnginePath(engine: String): String? =
    if (IosEngineBridge.engine != null && engine == "stockfish") ENGINE else null

actual fun startNativeEngine(path: String, workingDir: String): NativeEngineProcess {
    val bridge = IosEngineBridge.engine
        ?: throw IllegalStateException("The chess engine is not linked into this build")
    val session = bridge.start(path)
    if (session <= 0L) throw IllegalStateException("The $path engine did not start")
    return NativeEngineProcess(session, bridge)
}
