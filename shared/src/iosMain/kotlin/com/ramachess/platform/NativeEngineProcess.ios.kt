// Rama Chess Analyser on iOS: the engines are compiled INTO the app (iOS forbids child processes).
//
// iosApp/engine/: each engine's official source (fetched by fetch-engines.sh) + rc_engine.cpp, a C front with
// in-memory pipes and sessions; one engine is resident at a time. The Swift app hands an object implementing
// [IosEngine] to [IosEngineBridge] at start-up (iOSApp.swift, class LinkedEngine); while it is nil the engine
// is "not available". Step 1 (dec03): Stockfish 19 only (free plan); Leela and the other engines come next.
package com.ramachess.platform

import kotlin.concurrent.Volatile
import platform.Foundation.NSProcessInfo
import platform.Foundation.NSProcessInfoThermalState
import platform.Foundation.thermalState

/** What the Swift side implements (rc_engine.h). A session = one start(); an old session's reads get null. */
interface IosEngine {
    /** Starts the named engine ("stockfish", "stockfish-lite", ...). A session id > 0, or 0 when it could not start. */
    fun start(engine: String): Long

    /** Sends one UCI line (no trailing newline). */
    fun writeLine(session: Long, line: String)

    /** Blocks until the engine prints a line; null when this session has stopped. */
    fun readLine(session: Long): String?

    /** Ends the session and unblocks its waiting [readLine] with null. */
    fun stop(session: Long)

    /** MB the app may still take before iOS ends it (os_proc_available_memory); 0 = unknown (simulator). */
    fun availableMemoryMb(): Long
}

/**
 * owner dec05 "crashed after having all engines": an engine stays in memory once started (its net + tables), and
 * about 30 engines with their nets are more than an iPhone lets one app hold - iOS ended the app. A NEW engine now
 * starts only when the app still has room for the biggest net (+ its tables and hash); otherwise its panel says
 * so and every engine already running keeps analysing.
 */
private const val NEW_ENGINE_NEEDS_MB = 400L
@Volatile
private var residentEngines: Set<String> = emptySet()

object IosEngineBridge {
    /** Set once by the Swift app. Null = no engine is linked into this build. */
    @Volatile
    var engine: IosEngine? = null
}

/**
 * The engines linked into this build: Android library name (EngineStore.FULL_LIST) -> in-app name (rc_engine.cpp
 * kEngines). Add a line here, in rc_engine.cpp and in build-engines.sh for every new engine.
 */
private val IN_APP = mapOf(
    "libsflite.so" to "stockfish-lite",    // Stockfish 19 Lite: its small net is inside the app (works offline)
    "libstockfish.so" to "stockfish",
    "libberserk.so" to "berserk",
    "libclover.so" to "clover",
    "libkoivisto.so" to "koivisto",
    "libcaissa.so" to "caissa",
    "libplentychess.so" to "plentychess",
    "libstormphrax.so" to "stormphrax",
    "libsf18.so" to "sf18",
    "libsf171.so" to "sf171",
    "libethereal.so" to "ethereal",
    // "libweiss.so" to "weiss",        // off (dec08, App Store 1.0): ParseFen segfault at start when several engines start together (CI self-test 4b) - fix first
    // "liblaser.so" to "laser",        // off (dec08, App Store 1.0): getPseudoLegalCheckEscapes null read in search with 8 engines (CI run 47638553310 .ips) - fix first
    "libarasan.so" to "arasan",
    "librubichess.so" to "rubichess",
    "libobsidian.so" to "obsidian",
    "libalexandria.so" to "alexandria",
    "libseer.so" to "seer",
    "libigel.so" to "igel",
    "librodent.so" to "rodent",
    "libxiphos.so" to "xiphos",
    // "libdemolito.so" to "demolito",   // off (dec04): crash in pos_see on arm64 (self-test Bus error), x86 fine - fix first
    "libwinter.so" to "winter",
    "libtexel.so" to "texel",
    "libmarvin.so" to "marvin",
    "libpatricia.so" to "patricia",
    "libhalogen.so" to "halogen",
    "libsmallbrain.so" to "smallbrain",
    "libaltair.so" to "altair",
    "librenegade.so" to "renegade",
    "libminic.so" to "minic",
)

/** Nets packed in the app bundle (project.yml resources). */
private val BUNDLED_NET = mapOf("libsflite.so" to "nn-61e7af4bb97d")

actual val platformLinksEngines: Boolean = true

// thermalState is a category property on NSProcessInfo: Kotlin/Native needs the extension imported (above)
actual fun platformThermalState(): Int = when (NSProcessInfo.processInfo.thermalState) {
    NSProcessInfoThermalState.NSProcessInfoThermalStateFair -> 1
    NSProcessInfoThermalState.NSProcessInfoThermalStateSerious -> 2
    NSProcessInfoThermalState.NSProcessInfoThermalStateCritical -> 3
    else -> 0
}

actual fun platformInAppEngine(lib: String): String? = if (IosEngineBridge.engine != null) IN_APP[lib] else null

@OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)
actual fun platformBundledNet(lib: String): String? =
    BUNDLED_NET[lib]?.let { platform.Foundation.NSBundle.mainBundle.pathForResource(it, "nnue") }

/** iOS has several engines now (dec03): the full engine list applies, not the one-engine mode. */
actual fun platformOnlyEngine(): OnlyEngine? = null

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

/** The main "stockfish" request: Stockfish 19 Lite, always in the app (StockfishEngine picks the engine itself). */
actual fun nativeEnginePath(engine: String): String? =
    if (IosEngineBridge.engine != null && engine == "stockfish") "stockfish-lite" else null

actual fun startNativeEngine(path: String, workingDir: String): NativeEngineProcess {
    val bridge = IosEngineBridge.engine
        ?: throw IllegalStateException("The chess engine is not linked into this build")
    if (path !in residentEngines) {
        val free = bridge.availableMemoryMb()
        if (free in 1 until NEW_ENGINE_NEEDS_MB)
            throw IllegalStateException("phone memory is full ($free MB left). Remove an engine to add this one.")
    }
    val session = bridge.start(path)
    if (session <= 0L) throw IllegalStateException("The $path engine did not start")
    residentEngines = residentEngines + path
    return NativeEngineProcess(session, bridge)
}
