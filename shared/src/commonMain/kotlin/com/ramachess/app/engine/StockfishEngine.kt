package com.ramachess.app.engine

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import android.os.Build
import android.util.Log
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import jcompat.io.*
import jcompat.lang.System
import jcompat.lang.Runtime
import jcompat.lang.format
import jcompat.lang.synchronized
import kotlin.concurrent.Volatile
import jcompat.coroutines.IO
import jcompat.util.sortedMapOf

/** The hash to really use: what was asked, or the largest power of two that leaves [keepMb] free. [freeMb] < 0 = unknown: 256 MB at most. */
internal fun hashThatFitsMb(wantMb: Int, freeMb: Long, keepMb: Long = 1536L): Int {
    if (freeMb < 0) return minOf(wantMb, 256)
    val room = freeMb - keepMb
    if (wantMb <= room) return wantMb
    var h = 16
    while (h * 2 <= room && h * 2 <= wantMb) h *= 2
    return h
}

/**
 * Single, process-wide UCI engine wrapper around the bundled Stockfish 19 (NNUE) native binary.
 *
 * The matching binary for the device ABI is extracted from assets to the app's internal files
 * directory, marked executable and launched as a child process. Every screen that needs an engine
 * (Play vs bots and the Analyser) talks to the one instance returned by [getInstance].
 *
 * If the native engine genuinely cannot run on a device the wrapper moves to [Status.FAILED] and
 * exposes [error]; callers fall back to a basic legal-move AI so the app never crashes.
 */
class StockfishEngine private constructor(private val context: Context, private val fixedEngineId: String? = null) {

    companion object {
        private const val TAG = "StockfishEngine"
        /** Idle Hash size the engine shrinks to when the Analyser is left, freeing big user-selected tables. */
        private const val IDLE_HASH_MB = 16
        private const val OPT_THREADS = "setoption name Threads value "
        private const val OPT_HASH = "setoption name Hash value "

        /**
         * "Unlimited" depth: the analyser's top setting. Asking for this depth runs `go infinite`,
         * so the search keeps deepening for as long as the position is on screen instead of
         * stopping at some number. It used to be clamped to `go depth 50`, which on a strong phone
         * is reached and then abandoned — the engine sat idle while the user was still looking.
         */
        const val INFINITE_DEPTH = 99
        /** An unlimited search stops after this long on one position (owner dec05: the phone got hot). */
        const val INFINITE_REST_MS = 180_000L

        @Volatile
        private var INSTANCE: StockfishEngine? = null

        /** Returns the shared engine, initializing it on first use. */
        fun getInstance(context: Context, firstChoice: String? = null): StockfishEngine =
            INSTANCE ?: synchronized(this) {
                INSTANCE ?: StockfishEngine(context.applicationContext).also {
                    it.mainChoice = firstChoice   // iOS: start the chosen engine at once (not Stockfish first, then a reload)
                    INSTANCE = it
                    it.initialize()
                }
            }

        private val OTHERS = HashMap<String, StockfishEngine>()

        /**
         * The engine for one panel of the Analyser (owner, oct22: several engines at once). The main
         * engine (Stockfish 19, or Lite until its brain is downloaded) is the shared instance; every
         * other engine gets its own process, kept while its panel is open.
         */
        fun forEngine(context: Context, id: String): StockfishEngine {
            val main = getInstance(context)
            // iOS (owner dec05): every engine has its own input/output inside the app, so each panel gets its own engine
            // like on Android (before, all panels shared one engine that always ran Stockfish 19).
            if (com.ramachess.platform.platformOnlyEngine() != null) return main
            if (id == main.activeId.value || id == "sf19" || (id == "sf19lite" && !EngineStore.isInstalled(context, "sf19"))) return main
            val spec = EngineStore.spec(id)
            if (spec == null || !EngineStore.isInstalled(context, spec)) return main
            synchronized(this) {
                // A released (quit) instance is never handed out again: a fresh process replaces it.
                OTHERS[id]?.takeIf { !it.released }?.let { return it }
                return StockfishEngine(context.applicationContext, id).also { it.registryKey = id; OTHERS[id] = it; it.initialize() }
            }
        }

        /**
         * A helper process of engine [specId] under its own [key] (oct22: extra lines for engines that have no
         * MultiPV - a second copy evaluates the candidate moves, a small Lite suggests them). One thread.
         */
        fun helper(context: Context, specId: String, key: String): StockfishEngine = synchronized(this) {
            // iOS: the built-in engine can run only once inside the app (a second start would end the first)
            if (com.ramachess.platform.platformOnlyEngine() != null || com.ramachess.platform.platformLinksEngines) return@synchronized getInstance(context)
            OTHERS[key]?.takeIf { !it.released }
                ?: StockfishEngine(context.applicationContext, specId).also { it.registryKey = key; it.helperOneThread = true; OTHERS[key] = it; it.initialize() }
        }

        /**
         * iOS (dec05): the one shared engine runs the engine at the TOP of the Analyser. Before this every panel
         * got the shared instance, which always ran Stockfish 19 - a "Berserk" panel showed Stockfish's lines.
         * Switching reloads the program (its net + hash), so it is only done when the choice really changed.
         */
        fun selectMain(context: Context, id: String) {
            if (!com.ramachess.platform.platformLinksEngines) return
            val main = getInstance(context)
            if (main.mainChoice == id) return
            main.mainChoice = id
            val want = EngineStore.spec(id)?.takeIf { EngineStore.isInstalled(context, it) }?.id
                ?: (if (EngineStore.isInstalled(context, "sf19")) "sf19" else "sf19lite")
            if (main.process != null && want != main.activeId.value) {
                Log.i(TAG, "main engine ${main.activeId.value} -> $want")
                main._lines.value = emptyList(); main._analyzedFen.value = null
                main.reloadBinary()
            }
        }

        /** iOS memory warning (dec05): the engine's Hash drops to 64 MB at once (it is inside the app: jetsam kills all). */
        fun onMemoryWarning() {
            val all = listOfNotNull(INSTANCE) + synchronized(this) { OTHERS.values.toList() }
            all.forEach { e -> if (e.appliedHashMb > 64) { Log.w(TAG, "memory warning: Hash ${e.appliedHashMb} -> 64 MB"); e.setHashMb(64) } }
        }

        /**
         * A position an engine can search without crashing (dec05: on iPhone the engine is inside the app - an
         * engine that crashes on a broken FEN from a PGN takes the whole app down). One king each, no pawn on the
         * first or last rank, the side that is not to move not in check.
         */
        fun searchable(fen: String): Boolean = runCatching {
            val f = fen.trim().split(Regex("\\s+"))
            val rows = f[0].split('/')
            if (rows.size != 8 || f.size < 2 || (f[1] != "w" && f[1] != "b")) return@runCatching false
            for (r in rows) { var n = 0; for (c in r) n += if (c.isDigit()) c.digitToInt() else 1; if (n != 8) return@runCatching false }
            val board = f[0]
            if (board.count { it == 'K' } != 1 || board.count { it == 'k' } != 1) return@runCatching false
            if (rows[0].any { it == 'P' || it == 'p' } || rows[7].any { it == 'P' || it == 'p' }) return@runCatching false
            val g = ChessGame().apply { loadFen(fen) }
            val notToMove = if (g.turn == PieceColor.WHITE) PieceColor.BLACK else PieceColor.WHITE
            !g.isInCheck(notToMove)
        }.getOrDefault(false)

        /** Ends one extra engine's process (its panel was removed). */
        fun releaseEngine(id: String) = synchronized(this) {
            OTHERS.remove(id)?.quit()
            ZOMBIES.filter { it.registryKey == id }.forEach { it.quit(); ZOMBIES.remove(it) }
        }

        /** Ends every extra engine's process (leaving the Analyser). */
        fun releaseOther() = synchronized(this) {
            OTHERS.values.forEach { it.quit() }; OTHERS.clear()
            ZOMBIES.forEach { it.quit() }; ZOMBIES.clear()
        }

        /**
         * Stops every running analysis (main engine, extra panels, zombies) without quitting any process.
         * Used when the app goes to the background: Compose does not run then, so the Analyser's own
         * effects cannot stop the search. Does not start the main engine if it was never created.
         */
        @Suppress("UNUSED_PARAMETER")
        fun stopAllAnalysis(context: Context) {
            INSTANCE?.stopAnalysis()
            synchronized(this) {
                OTHERS.values.forEach { it.stopAnalysis() }
                ZOMBIES.forEach { it.stopAnalysis() }
            }
        }

        /** Revived instances whose key already holds a live, different instance: still quit on release. */
        private val ZOMBIES = HashSet<StockfishEngine>()

        /** A released instance that is still in use (e.g. a bot game kept it) came back to life: list it again. */
        private fun reRegister(e: StockfishEngine) = synchronized(this) {
            val key = e.registryKey ?: return@synchronized
            val cur = OTHERS[key]
            if (cur == null || cur.released) OTHERS[key] = e
            else if (cur !== e) ZOMBIES.add(e)   // otherwise its process would never be quit (orphan)
        }
    }

    /** Set by [quit]; a released instance is replaced by [forEngine]/[helper], and revives itself if a holder still uses it. */
    @Volatile private var released = false
    @Volatile private var registryKey: String? = null

    enum class Status { INITIALIZING, READY, FAILED }

    // iOS port: the engine is reached through NativeEngineProcess (iOS forbids child processes); was Process / BufferedWriter / BufferedReader
    private var process: com.ramachess.platform.NativeEngineProcess? = null
    private var writer: com.ramachess.platform.EngineWriter? = null
    private var reader: com.ramachess.platform.EngineReader? = null
    // The handler is the safety net: an exception escaping ANY engine coroutine (a write to a dead
    // pipe that isn't an IOException, a parse slip in a one-shot) would otherwise reach the thread's
    // default handler and kill the whole app. Logged and treated as an engine failure instead.
    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob() + CoroutineExceptionHandler { _, e ->
        Log.e(TAG, "Engine coroutine failed", e)
    })
    private var readJob: Job? = null
    // Bumped on every (re)start. The read loop captures its generation so a stale loop from a
    // killed process can never flip the freshly-restarted process's status to FAILED — that race
    // made Engine-vs-Engine wedge: a restart's old reader marked the new engine dead mid-game.
    @Volatile private var procGen = 0

    // Serializes search requests so Play and Analyser never collide on the single process.
    private val requestMutex = Mutex()

    @Volatile
    private var pendingBestMove: CompletableDeferred<String?>? = null

    private val _evaluation = MutableStateFlow("0.00")
    val evaluation: StateFlow<String> = _evaluation.asStateFlow()

    private val _depth = MutableStateFlow(0)
    val depth: StateFlow<Int> = _depth.asStateFlow()

    private val _principalVariation = MutableStateFlow("")
    val principalVariation: StateFlow<String> = _principalVariation.asStateFlow()

    // ── Live analysis (MultiPV) ──
    data class EngineLine(
        val multipv: Int,
        val cpWhite: Int?,   // centipawns from White's POV
        val mateWhite: Int?, // mate-in from White's POV (sign = who mates)
        val depth: Int,
        val scoreText: String, // e.g. "+1.30" / "M3" / "-M2"
        val pvUci: List<String>,
        val pvSan: String = "" // proper SAN from the analyzed position (no garbled UCI)
    )

    private val _lines = MutableStateFlow<List<EngineLine>>(emptyList())
    val lines: StateFlow<List<EngineLine>> = _lines.asStateFlow()
    private val lineMap = jcompat.util.concurrent.ConcurrentSkipListMap<Int, EngineLine>()
    @Volatile private var analysisWhiteToMove = true
    @Volatile private var analysisFen: String = START_FEN

    /** FEN currently being analyzed by the continuous loop (so callers can gate stale PV/SAN). */
    private val _analyzedFen = MutableStateFlow<String?>(null)
    val analyzedFen: StateFlow<String?> = _analyzedFen.asStateFlow()

    private val _watchdogTripped = MutableStateFlow(0)
    /** Increments whenever the 5s watchdog auto-resets engine settings to default. */
    val watchdogTripped: StateFlow<Int> = _watchdogTripped.asStateFlow()

    private data class AnalysisReq(val fen: String, val depth: Int, val multipv: Int, val threads: Int)
    @Volatile private var desired: AnalysisReq? = null
    @Volatile private var searchActive = false
    /** True when the CONTINUOUS analysis reached its target depth (don't restart it — idle). */
    @Volatile private var continuousFinished = false
    /** iOS: the engine the top panel asked for ([selectMain]); null = Stockfish 19 (or Lite). */
    @Volatile private var mainChoice: String? = null
    /** When the loop's current search started (an unlimited search rests after [INFINITE_REST_MS]). */
    @Volatile private var loopSearchStartedAt = 0L
    @Volatile private var thermalAt = 0L
    @Volatile private var thermalLevel = 0
    private val _hot = MutableStateFlow(false)
    /** True while the phone is hot and the engine runs slowed down (fewer threads, a depth cap). */
    val hot: StateFlow<Boolean> = _hot

    /** Owner dec05 "engines heat up": the phone's thermal state, read at most every 3 s. */
    private fun thermal(): Int {
        val now = System.currentTimeMillis()
        if (now - thermalAt > 3000L) {
            thermalAt = now
            thermalLevel = runCatching { com.ramachess.platform.platformThermalState() }.getOrDefault(0)
            _hot.value = thermalLevel >= 2
        }
        return thermalLevel
    }

    /** The request as the phone's heat allows it: serious = 2 threads and depth 30 at most, critical = 1 thread, depth 20. */
    private fun throttled(r: AnalysisReq): AnalysisReq = when (thermal()) {
        3 -> r.copy(threads = 1, depth = minOf(r.depth, 20))
        2 -> r.copy(threads = minOf(r.threads, 2), depth = minOf(r.depth, 30))
        else -> r
    }
    @Volatile private var lastOutputAt = System.currentTimeMillis()
    // Written by the request coroutines, read on the reader thread: must be visible across threads.
    @Volatile private var stopAck: CompletableDeferred<Unit>? = null
    /** True while the search that is running is the CONTINUOUS loop's own (not a one-shot's, not the warm-up). */
    @Volatile private var loopSearch = false
    private var analysisJob: Job? = null
    // What the engine process was last TOLD (0 = nothing yet): kept by [sendCommandSync] itself, so
    // every route that sets Threads / Hash is counted and [ensurePlayPower] can trust them.
    @Volatile private var appliedThreads = 0
    @Volatile private var appliedHashMb = 0
    @Volatile private var warmedUp = false
    /** When the user has selected heavy settings (high cores/hash/depth/max). Only then does a
     *  stall trip the visible "engine was stuck" reset; at normal settings we tolerate slow output. */
    @Volatile var aggressiveSettings = false
    /** Game Review owns the engine ([reviewSession], nov03 speed-up): the continuous Analyser loop
     *  does not restart its own search in the gaps between the review's per-position searches. */
    @Volatile private var holdContinuous = false
    /** A review search runs ([reviewLinesOnce]): its info lines are only collected - no SAN, no
     *  StateFlow updates for the Analyser UI, no verbose log (all of that cost CPU on every line). */
    @Volatile private var quietSearch = false
    @Volatile private var quietNodes = 0L
    @Volatile private var quietDepth = 0

    private val _status = MutableStateFlow(Status.INITIALIZING)
    val status: StateFlow<Status> = _status.asStateFlow()

    private val _engineName = MutableStateFlow("")
    /** e.g. "Stockfish 19" — proves the running version. */
    val engineName: StateFlow<String> = _engineName.asStateFlow()

    private val _nnueInfo = MutableStateFlow("")
    /** e.g. "NNUE evaluation using nn-c288c895ea92.nnue ... enabled" — proves NNUE loaded. */
    val nnueInfo: StateFlow<String> = _nnueInfo.asStateFlow()

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    val isUsable: Boolean get() = _status.value == Status.READY

    /**
     * Waits (up to [timeoutMs]) for engine startup to finish instead of failing fast. On a cold
     * start the engine spends several seconds INITIALIZING (process spawn + UCI handshake + NNUE
     * load — slowest on a fresh install); one-shot requests made in that window used to return
     * null immediately, which silently dropped e.g. the puzzle wrong-move red refutation arrow.
     */
    private suspend fun awaitReady(timeoutMs: Long = 12_000L): Boolean {
        if (_status.value == Status.READY) return true
        // A FAILED engine (process died / never started) gets ONE revival attempt per 10s window —
        // a bot game must recover mid-game rather than play fallback moves until app restart.
        // reviveMutex serialises concurrent callers (bot move + hint can hit FAILED in the same ms);
        // without it both passed the cooldown check and spawned TWO engine processes, leaking one.
        if (_status.value == Status.FAILED) {
            reviveMutex.withLock {
                if (_status.value == Status.FAILED) {   // re-check: another caller may have revived
                    val now = System.currentTimeMillis()
                    // A released engine (its Analyser panel closed while a bot game still holds it)
                    // revives at once - no cooldown, the user is waiting for a move.
                    val wasReleased = released
                    if (!wasReleased && now - lastReviveAt < 10_000) return false
                    lastReviveAt = now
                    Log.w(TAG, "Engine FAILED — attempting revival")
                    _error.value = null
                    try {
                        // Process kill/spawn is blocking I/O: never on the caller's (maybe main) thread.
                        withContext(Dispatchers.IO) {
                            if (enginePath.isBlank()) enginePath = resolveEnginePath()
                            restartProcess()
                        }
                    } catch (e: Throwable) {
                        fail("Engine revival failed: ${e.message}", e)
                        return false
                    }
                }
            }
        }
        return withTimeoutOrNull(timeoutMs) { _status.first { it != Status.INITIALIZING } } == Status.READY
    }

    @Volatile private var lastReviveAt = 0L
    private val reviveMutex = Mutex()

    private var enginePath: String = ""
    /** The engine actually running in this process (an [EngineStore] id) and its brain file, if any. */
    /** True when the engine offers MultiPV (several lines); some engines show one line only. */
    private val _multiPv = MutableStateFlow(true)
    val multiPv: StateFlow<Boolean> = _multiPv.asStateFlow()
    @Volatile private var sawMultiPv = false
    /** A helper process (extra lines): one thread, small hash. */
    @Volatile var helperOneThread = false
    /** The options the engine listed after "uci" (empty until then: everything is sent). */
    private val knownOptions = jcompat.util.Collections.synchronizedSet(HashSet<String>())
    private val _activeId = MutableStateFlow("")
    val activeId: StateFlow<String> = _activeId.asStateFlow()
    @Volatile private var netPath: String? = null
    @Volatile private var netOption: String = "EvalFile"
    /** The running engine is Leela Chess Zero (lc0): a neural-network engine that searches ~100 positions a second. */
    @Volatile private var isLc0 = false
    /**
     * lc0 (owner nov04, Leela in the app): Stockfish-style commands mean something else to it. "go depth 12" in lc0 depth
     * would run for minutes on a phone CPU, so a depth becomes a NODE budget (about 3-9 s on the Moto, ~110 nodes/s);
     * a movetime stays. Threads = 2 (its OpenBLAS backend is built for 2). Null = do not send.
     */
    private fun lc0Command(c: String): String? {
        if (c.startsWith(OPT_THREADS)) return OPT_THREADS + "2"
        if (!c.startsWith("go depth ")) return c
        val parts = c.split(" ")
        val depth = parts.getOrNull(2)?.toIntOrNull() ?: 12
        val movetime = parts.indexOf("movetime").takeIf { it > 0 }?.let { parts.getOrNull(it + 1)?.toIntOrNull() }
        if (movetime != null && movetime > 0) return "go movetime $movetime"
        return "go nodes " + (depth * 40).coerceIn(150, 1000)
    }

    @Volatile private var net2Path: String? = null
    @Volatile private var net2Option: String = "EvalFileSmall"

    /**
     * Swaps the running program for the right one now (Stockfish 19's brain has just been
     * downloaded: Lite -> full strength). The process restarts with the new binary.
     */
    fun reloadBinary() {
        // Under requestMutex like newGame / forceRestart: a one-shot or the analysis loop mid-request
        // must not have the process torn down under it (a `go` written to a dead stream, two processes).
        scope.launch {
            requestMutex.withLock {
                try {
                    enginePath = resolveEnginePath()
                    restartProcess()
                } catch (e: Throwable) { fail("Engine reload failed: ${e.message}", e) }
            }
        }
    }

    fun initialize() {
        if (process != null) return
        scope.launch {
            try {
                enginePath = resolveEnginePath()
                Log.d(TAG, "Engine binary: $enginePath")
                startProcess()
            } catch (e: Throwable) {
                fail("Engine initialization failed: ${e.message}", e)
            }
        }
    }

    private fun fail(message: String, e: Throwable? = null) {
        Log.e(TAG, message, e)
        _error.value = message
        _status.value = Status.FAILED
        // Unblock anything waiting for a move so callers can fall back.
        pendingBestMove?.complete(null)
        pendingBestMove = null
    }

    /**
     * Locates the bundled Stockfish executable.
     *
     * The binary is shipped as `libstockfish.so` inside the APK's native libraries. On Android 10+
     * the app's writable files dir is mounted no-exec, so a binary copied there cannot be launched
     * (`error=13`). The native library directory is the one install-managed location apps may
     * execute from, so that is where we run it from. (Both an embedded-NNUE arm64-v8a and x86_64
     * build are bundled; the installer keeps only the one matching the device ABI.)
     */
    private fun resolveEnginePath(): String {
        // iOS Analyser (dec03): the engines are linked into the app. The chosen one if it can run, else Stockfish 19
        // when its net is downloaded, else Stockfish 19 Lite (its small net is inside the app).
        if (com.ramachess.platform.platformLinksEngines) {
            val spec = (fixedEngineId ?: mainChoice)?.let { EngineStore.spec(it) }?.takeIf { EngineStore.isInstalled(context, it) }
                ?: (if (EngineStore.isInstalled(context, "sf19")) EngineStore.spec("sf19") else EngineStore.spec("sf19lite"))
                ?: throw FileNotFoundException("no engine")
            val name = com.ramachess.platform.platformInAppEngine(spec.lib) ?: throw FileNotFoundException("${spec.lib} is not in this app")
            _activeId.value = spec.id
            isLc0 = spec.lib == "liblc0.so"
            netPath = EngineStore.netPath(context, spec)?.takeIf { it.exists() }?.absolutePath
                ?: com.ramachess.platform.platformBundledNet(spec.lib)
            netOption = spec.netOption
            net2Path = EngineStore.net2Path(context, spec)?.takeIf { it.exists() }?.absolutePath
            net2Option = spec.net2Option
            Log.i(TAG, "Engine: ${spec.name} (in the app: $name) net=${netPath ?: "none"}")
            return name
        }
        // iOS port: ask the platform first where its engine is (desktop: an installed Stockfish; iOS: the linked-in engine)
        com.ramachess.platform.nativeEnginePath("stockfish")?.let { path ->
            com.ramachess.platform.platformOnlyEngine()?.let { o ->   // iOS: the built-in engine (Stockfish 19, dec03)
                _activeId.value = "sf19"; isLc0 = false
                netPath = o.netPath; netOption = o.netOption; net2Path = null
            }
            return path
        }
        Log.d(TAG, "Device ABIs: ${(Build.SUPPORTED_ABIS ?: arrayOf()).toList()}")
        val nativeDir = context.applicationInfo.nativeLibraryDir
        // Which engine: a fixed one (an extra engine of the Engines page), else the main one =
        // Stockfish 19 when its brain is on the phone, otherwise the built-in Stockfish 19 Lite.
        val spec = fixedEngineId?.let { EngineStore.spec(it) }
            ?: (if (EngineStore.isInstalled(context, "sf19")) EngineStore.spec("sf19") else EngineStore.spec("sf19lite"))
            ?: throw FileNotFoundException("no engine")
        var lib = spec.lib
        var useSpec: EngineSpec = spec
        if (!File(nativeDir, lib).exists()) { useSpec = EngineStore.spec("sf19lite")!!; lib = useSpec.lib }
        _activeId.value = useSpec.id
        isLc0 = useSpec.lib == "liblc0.so"
        netPath = EngineStore.netPath(context, useSpec)?.takeIf { it.exists() }?.absolutePath
        netOption = useSpec.netOption
        net2Path = EngineStore.net2Path(context, useSpec)?.takeIf { it.exists() }?.absolutePath
        net2Option = useSpec.net2Option
        Log.i(TAG, "Engine: ${useSpec.name} ($lib) net=${netPath ?: "built in"}")
        val nativeBin = File(nativeDir, lib)
        if (nativeBin.exists() && nativeBin.canExecute()) {
            Log.d(TAG, "Using native-lib engine: ${nativeBin.absolutePath} (${nativeBin.length()} bytes)")
            return nativeBin.absolutePath
        }
        // Fallback: copy out of the native dir into files dir (rarely needed) and chmod.
        if (nativeBin.exists()) {
            val dest = File(context.filesDir, "engine-" + useSpec.id)
            if (!dest.exists() || dest.length() != nativeBin.length()) {
                nativeBin.inputStream().use { input ->
                    FileOutputStream(dest).use { output -> input.copyTo(output, 1 shl 16) }
                }
            }
            dest.setExecutable(true, false)
            Log.d(TAG, "Using copied engine: ${dest.absolutePath}")
            return dest.absolutePath
        }
        throw FileNotFoundException("$lib not found in $nativeDir")
    }

    private fun startProcess() {
        try {
            Log.d(TAG, "Starting Stockfish process: $enginePath")
            // iOS port: was ProcessBuilder(enginePath) + BufferedWriter / BufferedReader over its streams
            process = com.ramachess.platform.startNativeEngine(enginePath, context.filesDir.absolutePath)
            writer = process!!.writer
            reader = process!!.reader

            val gen = ++procGen
            readJob = scope.launch { readOutput(gen) }

            sawMultiPv = false
            knownOptions.clear()
            sendCommandSync("uci")
            Log.d(TAG, "UCI handshake sent")
        } catch (e: Throwable) {
            fail("Cannot start engine: ${e.message}", e)
        }
    }

    private suspend fun readOutput(gen: Int) {
        try {
            val r = reader ?: return
            while (true) {
                val line = withContext(Dispatchers.IO) {
                    try { r.readLine() } catch (_: IOException) { null }
                } ?: break
                lastOutputAt = System.currentTimeMillis()
                // One bad line must not end the read loop (status would stay READY with nobody reading).
                try { processLine(line) } catch (e: CancellationException) { throw e } catch (e: Exception) { Log.e(TAG, "Bad engine line: $line", e) }
            }
            // Stream closed: the engine process is gone. If a NEWER process has since started
            // (procGen advanced) this is a stale loop from a killed engine — stay silent so we
            // don't clobber the live engine's status.
            if (gen != procGen) return
            // Mark the wrapper accordingly — leaving status READY after a mid-game process death
            // made every later request silently time out, and bots limped through entire games on
            // fallback (random-move) replies.
            if (_status.value == Status.INITIALIZING) {
                fail("Engine process exited before becoming ready")
            } else if (_status.value == Status.READY) {
                Log.w(TAG, "Engine process exited mid-session — flagging for revival")
                _error.value = "Engine process exited"
                _status.value = Status.FAILED
                pendingBestMove?.complete(null)
                pendingBestMove = null
            }
        } catch (e: Exception) {
            Log.e(TAG, "Read loop error", e)
        }
    }

    private fun processLine(line: String) {
        if (!quietSearch) Log.v(TAG, "< $line")
        when {
            line.startsWith("id name") -> {
                val name = line.removePrefix("id name").trim()
                _engineName.value = name
                Log.i(TAG, "Engine id: $name")
            }
            line.startsWith("option name ") -> {
                // "option name <Name> type ..." - the name may contain spaces ("Skill Level", "NNUE file").
                knownOptions += line.removePrefix("option name ").substringBefore(" type").trim()
                if (line.startsWith("option name MultiPV")) sawMultiPv = true
            }
            line == "uciok" -> {
                Log.d(TAG, "uciok received - configuring engine")
                _multiPv.value = sawMultiPv
                // The engine's brain first: an engine whose brain is a separate file can't search without it.
                netPath?.let { sendCommandSync("setoption name $netOption value $it") }
                net2Path?.let { sendCommandSync("setoption name $net2Option value $it") }
                sendCommandSync("setoption name Threads value ${if (helperOneThread) 1 else optimalThreads()}")
                // A restart (New Game, a wedged search) keeps the size the player chose; it used to fall back to the automatic one.
                sendCommandSync("setoption name Hash value ${if (helperOneThread) 16 else (userHashMb?.let { fitsMb(it) } ?: fittingHashMb())}")
                sendCommandSync("setoption name UCI_LimitStrength value false")
                sendCommandSync("setoption name Skill Level value 20")
                sendCommandSync("isready")
            }
            line == "readyok" -> {
                if (_status.value != Status.READY) {
                    Log.i(TAG, "Engine READY")
                    // StartPerf (nov03): how long after the app process started the engine could answer.
                    android.util.Log.i("StartPerf", "bg engine READY ${fixedEngineId ?: "main"} (+${com.ramachess.app.data.PerfLog.sinceProcessStart()} ms since process start)")
                    _status.value = Status.READY
                    if (!warmedUp) {
                        warmedUp = true
                        // Warm-up search forces Stockfish to load + verify NNUE (logged as proof).
                        sendCommandSync("position startpos")
                        // lc0: one node only (a depth-12 search would run for minutes on a phone CPU)
                        searchActive = true; sendCommandSync(if (isLc0) "go nodes 1" else "go depth 12")
                    }
                }
            }
            line.contains("NNUE evaluation using") -> {
                val info = line.substringAfter("info string ", line).trim()
                _nnueInfo.value = info
                Log.i(TAG, "NNUE: $info")
            }
            line.startsWith("bestmove") -> {
                val move = line.split(" ").getOrNull(1)
                Log.d(TAG, "bestmove: $move")
                val resolved = if (move == null || move == "(none)") null else move
                val wasOneShot = pendingBestMove != null
                pendingBestMove?.complete(resolved)
                pendingBestMove = null
                // Acknowledge a pending analysis "stop" so the loop can start the next search.
                val wasStopAck = stopAck != null
                stopAck?.complete(Unit)
                stopAck = null
                searchActive = false
                // Neither a one-shot's answer nor a stop-ack => the CONTINUOUS search reached its
                // target depth. Mark it finished so the analysis loop IDLES at the final result
                // instead of clearing the lines and re-searching the same position forever
                // (that endless restart cycle pegged the CPU and made the analyser feel stuck).
                // Only the loop's OWN search counts: a one-shot whose caller gave up waiting (timeout,
                // cancelled) answers here with no deferred left, and used to mark the continuous
                // analysis finished - the Analyser then idled on stale lines for the old position.
                val wasLoop = loopSearch
                loopSearch = false
                if (!wasOneShot && !wasStopAck && wasLoop) continuousFinished = true
            }
            line.startsWith("info") && line.contains("score") -> parseAnalysisLine(line)
        }
    }

    private fun parseAnalysisLine(line: String) {
        val parts = line.trim().split(Regex("\\s+"))
        val mpv = parts.indexOf("multipv").let { if (it >= 0 && it + 1 < parts.size) parts[it + 1].toIntOrNull() ?: 1 else 1 }
        val depth = parts.indexOf("depth").let { if (it >= 0 && it + 1 < parts.size) parts[it + 1].toIntOrNull() ?: 0 else 0 }
        val scoreIdx = parts.indexOf("score")
        if (scoreIdx < 0 || scoreIdx + 2 >= parts.size) return
        val type = parts[scoreIdx + 1]
        val value = parts[scoreIdx + 2].toIntOrNull() ?: 0
        val sign = if (analysisWhiteToMove) 1 else -1
        var cpW: Int? = null
        var mateW: Int? = null
        val scoreText: String
        if (type == "mate") {
            mateW = value * sign
            scoreText = if (mateW >= 0) "M$mateW" else "-M${-mateW}"
        } else {
            cpW = value * sign
            val pawns = cpW / 100.0
            scoreText = if (pawns >= 0) "+%.2f".format(pawns) else "%.2f".format(pawns)
        }
        val pvIdx = parts.indexOf("pv")
        val pv = if (pvIdx >= 0) parts.drop(pvIdx + 1) else emptyList()
        if (quietSearch) {
            // Game Review: keep the numbers, skip the SAN line and the UI flows (read once at the end).
            parts.indexOf("nodes").let { if (it >= 0 && it + 1 < parts.size) parts[it + 1].toLongOrNull()?.let { n -> quietNodes = n } }
            if (mpv == 1) quietDepth = depth
            lineMap[mpv] = EngineLine(mpv, cpW, mateW, depth, scoreText, pv)
            return
        }
        // Full principal variation (no fixed cap) — the engine line shows as many moves as it dug.
        val san = sanOfPv(analysisFen, pv)
        lineMap[mpv] = EngineLine(mpv, cpW, mateW, depth, scoreText, pv, san)
        _lines.value = lineMap.values.toList()
        if (mpv == 1) {
            _depth.value = depth
            _evaluation.value = scoreText
            pv.firstOrNull()?.let { /* best move tracked via bestmove */ }
        }
    }

    /** Sets the side-to-move (from FEN) so analysis scores can be normalized to White's POV. */
    /** A one-shot search starts on [fen]: lines belong to it, and no Analyser position is on show meanwhile. */
    private fun beginOneShotLines(fen: String) {
        setAnalysisTurnFromFen(fen)
        lineMap.clear()
        _lines.value = emptyList()
        _analyzedFen.value = null
    }

    private fun setAnalysisTurnFromFen(fen: String) {
        analysisWhiteToMove = fen.split(" ").getOrNull(1) != "b"
        analysisFen = fen
    }

    /** Converts a UCI principal variation to readable SAN from [fen]; stops at the first illegal move. */
    private fun sanOfPv(fen: String, uci: List<String>): String {
        return try {
            val g = ChessGame().apply { loadFen(fen) }
            val out = StringBuilder()
            var moveNo = fen.split(" ").getOrNull(5)?.toIntOrNull() ?: 1
            var first = true
            for (u in uci) {
                if (u.length < 4) break
                val f = Square.fromAlgebraic(u.substring(0, 2)) ?: break
                val t = Square.fromAlgebraic(u.substring(2, 4)) ?: break
                val white = g.turn == PieceColor.WHITE
                if (!g.makeMove(f, t, u.getOrNull(4))) break
                val s = g.moveHistory.last().san
                if (white) out.append("$moveNo. ") else if (first) out.append("$moveNo... ")
                out.append(s).append(' ')
                if (!white) moveNo++
                first = false
            }
            out.toString().trim()
        } catch (_: Exception) { "" }
    }

    /**
     * The setting is what the player asks for; what is used also has to fit in the memory free RIGHT NOW (owner nov06: "up to
     * 8 GB hash, it may crash"). Measured on an 11 GB tablet with 5 GB free: 8 GB hash drops free memory to 1 GB and Android's
     * low-memory killer fired 62 times; 2 GB fired none.
     */
    fun setHashMb(mb: Int) {
        val want = mb.coerceIn(16, maxSafeHashMb())
        val use = fitsMb(want)
        userHashMb = want
        android.util.Log.i("RamaEngine", "Hash asked $mb MB, set $want MB, used $use MB")
        applyOptions("setoption name Hash value $use")
    }

    /** What the engine really uses: the setting may ask for more than the memory free right now. Shown in Engine settings (nov06). Kept by [sendCommandSync]; 0 = an engine with no Hash option. */
    var hashInUseMb by androidx.compose.runtime.mutableIntStateOf(0)
        private set

    /** The size the player picked in the Analyser (null = none: the automatic size). Comes back after a process restart. */
    @Volatile private var userHashMb: Int? = null

    /** Memory left for everything else: 1.5 GB, or a quarter of the phone's RAM on a small phone (a 4 GB phone can use its tier). */
    private val keepFreeMb: Long by lazy { (deviceRamGb() * 1024.0 / 4.0).toLong().takeIf { it > 0L }?.coerceAtMost(1536L) ?: 1536L }

    /** Free memory counting this engine's own table as free: it is given back when the table is replaced. */
    private fun ownFreeMb(): Long = freeMemoryMb().let { if (it < 0) it else it + appliedHashMb }

    private fun fitsMb(wantMb: Int): Int = hashThatFitsMb(wantMb, ownFreeMb(), keepFreeMb)

    /** The automatic hash passes the same free-memory check as the player's setting. */
    private fun fittingHashMb(): Int = fitsMb(optimalHashMb())

    /** False for an engine that has no Hash option (lc0): the Memory setting does nothing there. True until the engine has answered. */
    fun supportsHash(): Boolean = synchronized(knownOptions) { knownOptions.isEmpty() || knownOptions.any { it.equals("Hash", ignoreCase = true) } }

    /** An extra Analyser panel: the automatic size, never above what the plan allows. */
    fun capHashMb(capMb: Int) { if (!helperOneThread) setHashMb(minOf(optimalHashMb(), capMb)) }

    private fun freeMemoryMb(): Long = try {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as android.app.ActivityManager
        val mi = android.app.ActivityManager.MemoryInfo()
        am.getMemoryInfo(mi)
        mi.availMem / (1024L * 1024L)
    } catch (_: Exception) { -1L }

    fun setElo(elo: Int?) {
        if (elo == null) {
            applyOptions("setoption name UCI_LimitStrength value false")
        } else {
            applyOptions(
                "setoption name UCI_LimitStrength value true",
                "setoption name UCI_Elo value ${elo.coerceIn(1320, 3190)}"
            )
        }
    }

    fun setThreads(n: Int) {
        applyOptions("setoption name Threads value ${n.coerceIn(1, maxSafeThreads())}")
    }

    /**
     * Continuous MultiPV analysis. Safe to call on every position change: the loop cleanly stops
     * the previous search (awaiting its bestmove) before starting the new one, so it never stalls.
     */
    fun analyze(fen: String, depth: Int, multipv: Int, threads: Int = optimalThreads()) {
        // A finished position (checkmate / stalemate) is never sent: some engines answer it with
        // something that is not a bestmove and the request would wait for ever (oct22).
        val over = runCatching { ChessGame().apply { loadFen(fen) }.let { it.isCheckmate() || it.isStalemate() } }.getOrDefault(false)
        if (over || !searchable(fen)) { desired = null; _lines.value = emptyList(); return }
        // No readiness guard: record the request even while INITIALIZING/FAILED — the loop waits
        // for READY and revives a dead engine, so the analyser self-heals instead of going silent.
        desired = AnalysisReq(fen, depth.coerceIn(8, INFINITE_DEPTH), multipv.coerceIn(1, 5), threads.coerceIn(1, maxSafeThreads()))
        ensureAnalysisLoop()
    }

    fun stopAnalysis() {
        desired = null
    }

    /**
     * Release the analyser's heavy resources WITHOUT killing the process: stop the search, drop to a
     * single thread, and shrink the transposition table back to a tiny idle size. A user who picked a
     * big Hash (now up to 6 GB on 12 GB phones) or many cores would otherwise keep that RAM/CPU pinned
     * in the background after leaving the Analyser. Stockfish reallocates Hash on change, so shrinking
     * it frees the large block immediately. Re-entering the Analyser re-applies the user's settings.
     */
    fun releaseToIdle() {
        desired = null          // stop the continuous search (loop sends `stop` next tick)
        setThreads(1)           // free the extra cores
        setHashMb(IDLE_HASH_MB) // free the large transposition table (back to 16 MB)
        userHashMb = null       // no player's size any more: a restart or a bot game uses the automatic one
    }

    /**
     * Restore full, device-appropriate strength before a bot/engine game. The Analyser's
     * [releaseToIdle] shrinks the shared engine to 1 thread + 16 MB Hash when it's left; without
     * re-expanding, a subsequently-started engine game would run under-powered (weak enough for a
     * human to beat a "top engine"). This puts Threads/Hash back to the device-scaled optimum, clears
     * any Elo/skill cap, and re-loads NNUE at full strength. Safe to call on every game start.
     */
    fun prepareForPlay() {
        userHashMb = null
        applyOptions(
            "setoption name Threads value ${optimalThreads()}",
            "setoption name Hash value ${fittingHashMb()}",
            "setoption name UCI_LimitStrength value false",
            "setoption name Skill Level value 20"
        )
    }

    /**
     * Full power for a BOT GAME's move, checked on every move (call inside [requestMutex], between searches).
     * [prepareForPlay] runs once when a game screen opens, and that was not enough: coming back from
     * "Analyse" the game screen is composed first and the Analyser is disposed after it, so the
     * Analyser's [releaseToIdle] landed LAST and the rest of the game was played on 1 thread and 16 MB;
     * the stall watchdog also drops to 1 thread. Costs nothing when the values are already right
     * (a Hash change clears the table, so it is only sent when it really differs).
     */
    private fun ensurePlayPower() {
        val t = if (isLc0) 2 else optimalThreads(); val h = userHashMb?.let { fitsMb(it) } ?: fittingHashMb()
        if (appliedThreads != t) { Log.i(TAG, "bot move: Threads $appliedThreads -> $t"); sendCommandSync("$OPT_THREADS$t") }
        // Free memory moves a little all the time and a Hash change clears the table: raised when it fits, lowered only
        // when the table in use really does not fit any more (half the margin), so it cannot go up and down move by move.
        val cur = appliedHashMb
        if (cur < h || (cur > h && hashThatFitsMb(cur, ownFreeMb(), keepFreeMb / 2) < cur)) { Log.i(TAG, "bot move: Hash $cur -> $h MB"); sendCommandSync("$OPT_HASH$h") }
    }

    /** Hard-restart the engine child process (used only when the search genuinely hangs). */
    private fun restartProcess() {
        // A released instance that someone still uses comes back: list it again so it is quit later.
        if (released) { released = false; reRegister(this) }
        try { readJob?.cancel() } catch (_: Exception) {}
        try { process?.destroy() } catch (_: Exception) {}
        process = null; writer = null; reader = null
        searchActive = false
        loopSearch = false
        stopAck?.complete(Unit); stopAck = null
        // Release any one-shot caller (bot move / hint) blocked on the now-dead process so it can
        // fall back instead of hanging until its own timeout.
        pendingBestMove?.complete(null); pendingBestMove = null
        appliedThreads = 0; appliedHashMb = 0
        warmedUp = true // skip the heavy depth-12 warm-up on recovery
        _status.value = Status.INITIALIZING
        startProcess() // re-launch: uci -> uciok -> Hash 32 / full strength -> isready -> READY
    }

    private fun ensureAnalysisLoop() {
        if (analysisJob?.isActive == true) return
        analysisJob = scope.launch {
            var startedKey: String? = null
            while (isActive) {
              try {
                // Self-heal: a FAILED engine with pending analysis work gets revived (awaitReady's
                // 10s cooldown prevents restart storms). Without this the continuous-analysis path
                // froze forever after a mid-session process death — only one-shots revived.
                if (_status.value == Status.FAILED && desired != null) awaitReady(8_000)
                if (_status.value != Status.READY) { delay(150); continue }
                // A Game Review is running its own searches: wait, resume the Analyser's line afterwards.
                if (holdContinuous) { delay(100); continue }
                val req = desired?.let { throttled(it) }
                if (req == null) {
                    if (searchActive) requestMutex.withLock { stopSearch() }
                    _analyzedFen.value = null
                    startedKey = null
                    delay(80)
                    continue
                }
                val key = "${req.fen}|${req.depth}|${req.multipv}|${req.threads}"
                // Start when the REQUEST changed, or when nothing is running and the last search did
                // not simply finish. `continuousFinished` was set on a natural bestmove but never
                // read, so a completed fixed-depth search fell straight back in here: the lines were
                // cleared and the same position re-searched, over and over, for as long as the
                // analyser was open. Now a finished search idles at its result, and only the
                // unlimited setting (which never finishes) keeps the CPU busy — because that is
                // what it was asked to do.
                if (key != startedKey || (!searchActive && !continuousFinished)) {
                    requestMutex.withLock {
                        stopSearch()
                        if (appliedThreads != req.threads) {
                            sendCommandSync("setoption name Threads value ${req.threads}")
                            appliedThreads = req.threads
                        }
                        setAnalysisTurnFromFen(req.fen)
                        lineMap.clear()
                        _lines.value = emptyList()
                        // Always analyse at full strength, even right after a weakened bot game.
                        sendCommandSync("setoption name UCI_LimitStrength value false")
                        sendCommandSync("setoption name Skill Level value 20")
                        sendCommandSync("setoption name MultiPV value ${req.multipv}")
                        sendPosition(req.fen)
                        _analyzedFen.value = req.fen
                        lastOutputAt = System.currentTimeMillis()
                        // The top setting is genuinely unlimited: `go infinite` never stops on its
                        // own, so the line keeps getting deeper (and `continuousFinished` stays
                        // false) until the position changes or the user stops analysing. Any other
                        // setting is the exact depth the slider asked for.
                        // The flag goes up BEFORE `go`: a bestmove that comes back at once (a mated
                        // position, a tiny movetime) used to land between the two lines, so the flag
                        // stayed up with nothing running and the next `stop` waited 2.5 s for an answer
                        // that never came, then restarted a healthy engine.
                        searchActive = true
                        loopSearch = true
                        loopSearchStartedAt = System.currentTimeMillis()
                        if (req.depth >= INFINITE_DEPTH) sendCommandSync("go infinite")
                        else sendCommandSync("go depth ${req.depth}")
                    }
                    startedKey = key
                } else {
                    // Watchdog: restart only on a GENUINE hang. A deep/Max-mode search legitimately
                    // goes quiet for many seconds between updates, so the window is a generous 30s —
                    // only true silence (a frozen/dead process) trips it, never a slow-but-working search.
                    val timeout = if (aggressiveSettings) 30000L else 30000L
                    // Owner dec05 (heat, battery): an unlimited search on the same position rests after a few minutes,
                    // keeping its lines; a new position, a setting or ▶ starts it again.
                    if (searchActive && loopSearch && req.depth >= INFINITE_DEPTH &&
                        System.currentTimeMillis() - loopSearchStartedAt > INFINITE_REST_MS) {
                        requestMutex.withLock { if (searchActive && loopSearch) { stopSearch(); continuousFinished = true } }
                        Log.i(TAG, "unlimited search rests after ${INFINITE_REST_MS / 1000} s on one position")
                    } else if (searchActive && System.currentTimeMillis() - lastOutputAt > timeout) {
                        // Under the request lock like every other restart: a one-shot (bot move, hint) may
                        // own the engine right now, and a restart under it killed its search mid-flight.
                        // Checked again inside - once the lock is ours the stall may be gone.
                        val restarted = requestMutex.withLock {
                            if (searchActive && System.currentTimeMillis() - lastOutputAt > timeout) {
                                Log.w(TAG, "Engine stall - restarting (aggressive=$aggressiveSettings)")
                                restartProcess(); true
                            } else false
                        }
                        if (restarted) {
                            desired = req.copy(depth = 20, threads = 1)
                            startedKey = null
                            if (aggressiveSettings) _watchdogTripped.value = _watchdogTripped.value + 1
                        }
                    }
                }
              } catch (e: Exception) {
                Log.e(TAG, "Analysis loop error (continuing)", e)
                searchActive = false
              }
              delay(200)
            }
        }
    }

    private suspend fun stopSearch() {
        // Any interruption (loop restart, one-shot request) invalidates a natural finish — after
        // the interruption the analysis loop must resume the continuous search.
        continuousFinished = false
        loopSearch = false
        if (!searchActive) return
        val d = CompletableDeferred<Unit>()
        stopAck = d
        sendCommandSync("stop")
        val acked = withTimeoutOrNull(if (isLc0) 8000L else 2500L) { d.await() } != null
        searchActive = false
        // No bestmove within 2.5s of `stop` means the engine is genuinely wedged (e.g. its input
        // thread is blocked in ucinewgame's wait_for_search_finished after a Max-Mode search). A
        // healthy Stockfish answers `stop` in milliseconds, so we hard-restart the dead process —
        // this is what lets "Stop Analyse" / a new position recover a stuck engine without the
        // user having to kill and reopen the app.
        if (!acked) {
            Log.w(TAG, "Engine did not acknowledge stop in 2.5s — restarting wedged process")
            if (stopAck === d) stopAck = null
            restartProcess()
            // Wait for the fresh process to finish its UCI handshake. Otherwise the caller's next
            // `position`/`go` is sent to an engine still initializing and is silently dropped — the
            // search never returns, which is exactly how Engine-vs-Engine got stuck mid-game.
            withTimeoutOrNull(8000) { _status.first { it == Status.READY } }
        }
    }

    /**
     * Waits for a one-shot's bestmove (the caller holds [requestMutex]). When the wait ends with no
     * answer - timed out, or the caller was cancelled - the search is STILL running in the engine: it
     * is stopped here, so its late bestmove can neither be taken for the next request's answer nor
     * mark the continuous analysis finished, and the loop can resume at once.
     */
    private suspend fun awaitOneShot(deferred: CompletableDeferred<String?>, timeoutMs: Long): String? {
        val r = try {
            withTimeoutOrNull(timeoutMs) { deferred.await() }
        } finally {
            if (pendingBestMove === deferred) pendingBestMove = null
        }
        // Timed out (a completed deferred means the engine answered, even if with "(none)"): stop the
        // search that is still running. A CANCELLED caller leaves it running; its late bestmove then
        // only clears searchActive (loopSearch is false), and the next request's stopSearch collects it.
        if (!deferred.isCompleted) stopSearch()
        return r
    }

    /** One-shot evaluation: returns (white-POV pawns, bestmove uci) for [fen] at [depth]. */
    suspend fun evalAndBest(fen: String, depth: Int): Pair<Double?, String?> {
        if (!awaitReady()) return null to null
        return requestMutex.withLock {
            if (!isUsable) return@withLock null to null
            stopSearch()
            setAnalysisTurnFromFen(fen)
            lineMap.clear()
            _lines.value = emptyList()
            val deferred = CompletableDeferred<String?>()
            pendingBestMove = deferred
            sendCommandSync("setoption name MultiPV value 1")
            sendPosition(fen)
            searchActive = true; sendCommandSync("go depth ${depth.coerceIn(6, 22)}")
            val best = awaitOneShot(deferred, 20_000L)
            val top = _lines.value.firstOrNull()
            val cpw: Double? = when {
                top?.mateWhite != null -> if (top.mateWhite >= 0) 100.0 else -100.0
                top?.cpWhite != null -> top.cpWhite / 100.0
                else -> null
            }
            cpw to best
        }
    }

    /** Public device ceilings so settings UIs can clamp/display the value the engine ACTUALLY uses. */
    fun maxThreads(): Int = maxSafeThreads()
    fun maxHashMb(): Int = maxSafeHashMb()

    /** Total device RAM in GB (for the settings "Your device" capability line). 0 if unreadable. */
    fun deviceRamGb(): Double = try {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as android.app.ActivityManager
        val mi = android.app.ActivityManager.MemoryInfo()
        am.getMemoryInfo(mi)
        mi.totalMem / (1024.0 * 1024.0 * 1024.0)
    } catch (_: Exception) { 0.0 }

    /** Physical CPU cores the OS reports (for the settings capability line). */
    fun deviceCores(): Int = Runtime.getRuntime().availableProcessors()

    // Bot games (owner, oct01, said twice: "all engines + Stockfish must use ALL CPU cores to get maximum
    // strength"): every core the phone has. The Analyser keeps its own ceiling of two free cores
    // ([maxSafeThreads]): its deep searches run for minutes, a bot's move for a few seconds.
    private fun optimalThreads(): Int = Runtime.getRuntime().availableProcessors().coerceIn(1, 16)

    /**
     * Hard ceiling on engine threads: always leave TWO cores for the UI/system. Giving the engine
     * every core (e.g. analyser Max Mode on an 8-core phone) starves the compositor and freezes
     * the whole device while a deep search runs.
     */
    private fun maxSafeThreads(): Int {
        // owner nov06: "CPU cores up to 8 - my device shows 8 cores, so 8 must be supported": every core, up to 8
        val cores = Runtime.getRuntime().availableProcessors()
        return cores.coerceIn(1, 8)
    }

    /** RAM-scaled ceiling for user-selected Hash so big values can't push a phone into OOM/paging. */
    private fun maxSafeHashMb(): Int = cachedHashCap.takeIf { it > 0 } ?: computeMaxSafeHashMb().also { cachedHashCap = it }

    /** The phone's RAM does not change while the app runs: asked once (a binder call - the Analyser's
     *  first composition asked it on the main thread every time it opened, nov03). */
    @Volatile private var cachedHashCap = 0

    private fun computeMaxSafeHashMb(): Int {
        return try {
            val am = context.getSystemService(Context.ACTIVITY_SERVICE) as android.app.ActivityManager
            val mi = android.app.ActivityManager.MemoryInfo()
            am.getMemoryInfo(mi)
            val totalGb = mi.totalMem / (1024.0 * 1024.0 * 1024.0)
            // owner nov06: over 11 GB RAM = 8 GB hash; 8 GB phone = 2 GB; 6 GB = 1 GB; 4 GB = 512 MB.
            // Android reports less than the box says (an 8 GB phone reads ~7.3 GB), so each step starts a little lower.
            when {
                totalGb >= 10.5 -> 8192   // 12 GB+ phones
                totalGb >= 6.8 -> 2048    // 8 GB
                totalGb >= 4.8 -> 1024    // 6 GB
                totalGb >= 3.0 -> 512     // 4 GB
                else -> 256
            }
        } catch (_: Exception) { 256 }
    }

    /**
     * Transposition-table size scaled to the device's total RAM. A bigger hash = stronger, deeper
     * search (helps top engines reach their ceiling), but we cap it well below the device's memory
     * so low-RAM phones never OOM or stutter. Falls back to a safe 64 MB if memory can't be read.
     */
    private fun optimalHashMb(): Int {
        return try {
            val am = context.getSystemService(Context.ACTIVITY_SERVICE) as android.app.ActivityManager
            val mi = android.app.ActivityManager.MemoryInfo()
            am.getMemoryInfo(mi)
            val totalGb = mi.totalMem / (1024.0 * 1024.0 * 1024.0)
            when {
                totalGb >= 11.0 -> 1024
                totalGb >= 7.5 -> 512
                totalGb >= 5.5 -> 256
                totalGb >= 3.5 -> 192
                totalGb >= 2.5 -> 128
                totalGb >= 1.5 -> 64
                else -> 32
            }
        } catch (_: Exception) { 64 }
    }

    /**
     * True if [fen] is a Chess960 position — i.e. it has castling rights but the king/rook are not in
     * their standard places. Stockfish must be told (UCI_Chess960) so it reads the FEN's castling
     * rights correctly and emits castling as the king-to-rook move our board understands.
     */
    private fun needsChess960(fen: String): Boolean {
        val parts = fen.split(" ")
        val rights = parts.getOrNull(2) ?: return false
        if (rights == "-" || rights.isEmpty()) return false
        val rows = parts[0].split("/")
        if (rows.size != 8) return false
        fun expand(r: String): String {
            val sb = StringBuilder()
            for (c in r) if (c.isDigit()) repeat(c.digitToInt()) { sb.append('.') } else sb.append(c)
            return sb.toString().padEnd(8, '.')
        }
        val white = expand(rows[7]); val black = expand(rows[0])
        val wk = white.indexOf('K'); val bk = black.indexOf('k')
        for (c in rights) when (c) {
            'K' -> if (wk != 4 || white.lastIndexOf('R') != 7) return true
            'Q' -> if (wk != 4 || white.indexOf('R') != 0) return true
            // Black's rooks are LOWERCASE 'r'. Searching for 'R' here found nothing (-1), so every
            // standard position with black castling rights was misread as Chess960 — Stockfish then
            // answered castling as king-takes-rook ("e8h8"), which the board rejected as illegal and
            // replaced with a junk fallback move.
            'k' -> if (bk != 4 || black.lastIndexOf('r') != 7) return true
            'q' -> if (bk != 4 || black.indexOf('r') != 0) return true
            // A file letter ("HFhf", or one inner rook) is only ever written for Chess960. It fell
            // through here as "standard", and the engine then printed castling as a plain king step.
            in 'a'..'h', in 'A'..'H' -> return true
        }
        return false
    }

    /**
     * Sends the position, first toggling UCI_Chess960 to match standard vs Chess960 play.
     * [moves] = moves played after [fen] (UCI). A bot game sends the last stretch of the game this way
     * (see [BotBrain.lineSince]) so the engine KNOWS which positions have already occurred: given only
     * a FEN it cannot see a repetition coming and would walk into a threefold draw in a won game.
     */
    private fun sendPosition(fen: String, moves: List<String> = emptyList()) {
        sendCommandSync("setoption name UCI_Chess960 value ${needsChess960(fen)}")
        sendCommandSync("position fen $fen" + if (moves.isEmpty()) "" else " moves " + moves.joinToString(" "))
    }

    // Engine stdin is a single byte stream: concurrent writers interleave PARTIAL LINES and the
    // engine receives garbage ("setoption nago depth 99me Hash…"), after which a corrupted `go`
    // never starts a search and the analyser looks wedged. @Synchronized makes each line atomic.
    private fun sendCommandSync(command0: String) { synchronized(this) {   // iOS port: was @Synchronized (JVM only); the same lock, taken by hand
        val command = if (isLc0) lc0Command(command0) ?: return else command0
        // Only the options this engine really has (oct22): Igel read Stockfish's "Skill Level 20" as its
        // own "Skill" = 0 and played one random move with a 0.00 score. Unknown options are not sent.
        if (command.startsWith("setoption name ") && knownOptions.isNotEmpty()) {
            val name = command.removePrefix("setoption name ").substringBefore(" value").trim()
            if (knownOptions.none { it.equals(name, ignoreCase = true) }) { Log.v(TAG, "skip (no such option): $command"); return }
        }
        try {
            writer?.apply {
                write(command)
                newLine()
                flush()
                // Remember what the engine now runs with (see appliedThreads).
                if (command.startsWith(OPT_THREADS)) command.substring(OPT_THREADS.length).trim().toIntOrNull()?.let { appliedThreads = it }
                else if (command.startsWith(OPT_HASH)) command.substring(OPT_HASH.length).trim().toIntOrNull()?.let { appliedHashMb = it; hashInUseMb = it }
            }
            Log.v(TAG, "> $command")
        } catch (e: IOException) {
            Log.e(TAG, "Failed to send: $command", e)
        }
    } }

    /** Single-lane dispatcher: queued commands keep their order instead of racing on the IO pool. */
    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    private val cmdLane = Dispatchers.IO.limitedParallelism(1)

    fun sendCommand(command: String) {
        scope.launch(cmdLane) { sendCommandSync(command) }
    }

    /**
     * Applies UCI options SAFELY: between searches (Stockfish ignores/queues `setoption` while
     * searching — a Threads/Hash change clicked mid-analysis silently never took effect) and as
     * one atomic group (setElo's two commands used to race each other on the IO pool). The
     * stopped continuous analysis resumes automatically via the loop.
     */
    private fun applyOptions(vararg commands: String) {
        scope.launch(cmdLane) {
            requestMutex.withLock {
                stopSearch()
                commands.forEach { sendCommandSync(it) }
            }
        }
    }

    /**
     * Computes the engine's move for [fen] at the given Stockfish [skillLevel] (0..20).
     * Returns the move in UCI long-algebraic form (e.g. "e2e4"), or null if the engine is
     * unavailable / produced no move so the caller can fall back to a basic AI.
     * [since] = the same position as "an earlier FEN + the moves played after it" (see [sendPosition]).
     * [fullPower] = a bot game's move: every core and the full hash are re-asserted first (see
     * [ensurePlayPower]). Off for the Analyser's Engine-vs-Engine, which picks its own small settings.
     */
    suspend fun computeBestMove(fen: String, skillLevel: Int, moveTimeMs: Int, since: Pair<String, List<String>>? = null, fullPower: Boolean = false): String? {
        if (!awaitReady()) return null
        return requestMutex.withLock {
            if (!isUsable) return@withLock null
            stopSearch()
            if (fullPower) ensurePlayPower()
            // Its info lines stream into the shared line map: tag them with THIS position (side to move,
            // SAN) and take the Analyser's lines/position down, or they read as lines of the old one.
            beginOneShotLines(fen)
            val deferred = CompletableDeferred<String?>()
            pendingBestMove = deferred
            val level = skillLevel.coerceIn(0, 20)
            sendCommandSync("setoption name MultiPV value 1")
            // Full strength: clear any Elo cap a calibrated bot move may have left on the shared engine.
            sendCommandSync("setoption name UCI_LimitStrength value false")
            sendCommandSync("setoption name Skill Level value $level")
            if (since != null) sendPosition(since.first, since.second) else sendPosition(fen)
            searchActive = true; sendCommandSync("go movetime $moveTimeMs")
            awaitOneShot(deferred, moveTimeMs.toLong() + 10_000L)
        }
    }

    /**
     * Calibrated move at a target UCI Elo — the chess.com / lichess "play at Elo X" behaviour.
     * Uses Stockfish's own UCI_LimitStrength limiter (calibrated range 1320..3190) so the engine
     * plays *consistently* at that rating, instead of mostly-best moves with occasional injected
     * random blunders. Returns the bestmove UCI, or null if unavailable so the caller can fall back.
     */
    suspend fun computeMoveAtElo(fen: String, elo: Int, moveTimeMs: Int, since: Pair<String, List<String>>? = null, fullPower: Boolean = false): String? {
        if (!awaitReady()) return null
        return requestMutex.withLock {
            if (!isUsable) return@withLock null
            stopSearch()
            if (fullPower) ensurePlayPower()
            // Its info lines stream into the shared line map: tag them with THIS position (side to move,
            // SAN) and take the Analyser's lines/position down, or they read as lines of the old one.
            beginOneShotLines(fen)
            val deferred = CompletableDeferred<String?>()
            pendingBestMove = deferred
            sendCommandSync("setoption name MultiPV value 1")
            // Max skill; the Elo limiter (not skill) does the calibrating.
            sendCommandSync("setoption name Skill Level value 20")
            sendCommandSync("setoption name UCI_LimitStrength value true")
            sendCommandSync("setoption name UCI_Elo value ${elo.coerceIn(1320, 3190)}")
            if (since != null) sendPosition(since.first, since.second) else sendPosition(fen)
            searchActive = true; sendCommandSync("go movetime $moveTimeMs")
            awaitOneShot(deferred, moveTimeMs.toLong() + 10_000L)
        }
    }

    /** Runs a fixed-depth analysis for the Analyser; results stream via [evaluation]/[principalVariation]. */
    suspend fun analyzePosition(fen: String, depth: Int = 18): String? {
        if (!awaitReady()) return null
        return requestMutex.withLock {
            if (!isUsable) return@withLock null
            // Stop any lingering search first (the engine is a shared singleton — the Analyser's
            // continuous MultiPV loop may still be running). Otherwise its stale bestmove resolves
            // our deferred and the caller (e.g. the Play-vs-Bots Hint) gets a move for the wrong
            // position. Also force MultiPV back to 1 so we read a clean single best line.
            stopSearch()
            // Its info lines stream into the shared line map: tag them with THIS position (side to move,
            // SAN) and take the Analyser's lines/position down, or they read as lines of the old one.
            beginOneShotLines(fen)
            val deferred = CompletableDeferred<String?>()
            pendingBestMove = deferred
            sendCommandSync("setoption name MultiPV value 1")
            sendCommandSync("setoption name UCI_LimitStrength value false")
            sendCommandSync("setoption name Skill Level value 20")
            sendPosition(fen)
            searchActive = true; sendCommandSync("go depth $depth")
            awaitOneShot(deferred, 20_000L)
        }
    }

    /**
     * The single best line at [depth], PV and score together — what the puzzle coach draws and
     * talks about after a wrong move. [analyzePosition] returns only the best MOVE; the coach needs
     * the continuation as well, so it can show what happens next and price the whole exchange.
     */
    suspend fun bestLineOnce(fen: String, depth: Int): EngineLine? {
        if (!awaitReady()) return null
        return requestMutex.withLock {
            if (!isUsable) return@withLock null
            stopSearch()
            setAnalysisTurnFromFen(fen)
            lineMap.clear(); _lines.value = emptyList()
            val deferred = CompletableDeferred<String?>()
            pendingBestMove = deferred
            sendCommandSync("setoption name UCI_LimitStrength value false")
            sendCommandSync("setoption name Skill Level value 20")
            sendCommandSync("setoption name MultiPV value 1")
            sendPosition(fen)
            searchActive = true; sendCommandSync("go depth ${depth.coerceIn(6, 30)}")
            awaitOneShot(deferred, 20_000L)
            _lines.value.firstOrNull { it.multipv == 1 }
        }
    }

    /** The top [multipv] lines at [depth] with their whole PV - what "See what the bot is thinking" draws. */
    suspend fun thinkLinesOnce(fen: String, depth: Int, multipv: Int, timeoutMs0: Long = 8_000L): List<EngineLine> {
        // lc0 searches ~110 positions a second: give it the time its node budget needs (+3 s)
        val timeoutMs = if (isLc0) maxOf(timeoutMs0, (depth * 40).coerceIn(150, 1000) * 10L + 3_000L) else timeoutMs0
        if (!awaitReady()) return emptyList()
        return requestMutex.withLock {
            if (!isUsable) return@withLock emptyList()
            stopSearch()
            setAnalysisTurnFromFen(fen)
            lineMap.clear(); _lines.value = emptyList()
            val deferred = CompletableDeferred<String?>()
            pendingBestMove = deferred
            sendCommandSync("setoption name UCI_LimitStrength value false")
            sendCommandSync("setoption name Skill Level value 20")
            sendCommandSync("setoption name MultiPV value ${multipv.coerceIn(1, 5)}")
            sendPosition(fen)
            searchActive = true; sendCommandSync("go depth ${depth.coerceIn(6, 30)}")
            awaitOneShot(deferred, timeoutMs)
            _lines.value.sortedBy { it.multipv }
        }
    }

    /** What one Game Review search returned: the lines, the depth reached, nodes searched, wall time. */
    data class ReviewResult(val lines: List<EngineLine>, val depth: Int, val nodes: Long, val ms: Long)

    /**
     * Runs [block] (a whole Game Review) with the engine set up for it (nov03 speed-up): the Analyser's
     * continuous search is held so it does not restart between the review's searches, [threads] cores,
     * at least [hashMb] MB Hash (never shrunk: a Hash change clears the table the review re-uses from
     * position to position). The thread count the engine had before is put back afterwards.
     */
    suspend fun <T> reviewSession(threads: Int, hashMb: Int, block: suspend () -> T): T {
        holdContinuous = true
        val prevThreads = appliedThreads
        try {
            if (awaitReady()) requestMutex.withLock {
                if (isUsable) {
                    stopSearch()
                    val t = threads.coerceIn(1, maxSafeThreads())
                    if (appliedThreads != t) sendCommandSync("$OPT_THREADS$t")
                    val h = hashMb.coerceIn(16, maxSafeHashMb())
                    if (appliedHashMb < h) sendCommandSync("$OPT_HASH$h")
                    Log.i(TAG, "review session: Threads $prevThreads -> $appliedThreads, Hash $appliedHashMb MB")
                }
            }
            return block()
        } finally {
            holdContinuous = false
            if (prevThreads > 0 && prevThreads != appliedThreads) applyOptions("$OPT_THREADS$prevThreads")
        }
    }

    /**
     * One Game Review search: the top [multipv] lines of [fen], stopping at [depth] or after
     * [moveTimeMs] (0 = no time cap), whichever comes first. Quiet: the lines are not shown in the
     * Analyser and no SAN is built for them. The Hash is kept, so the next position of the game starts warm.
     */
    suspend fun reviewLinesOnce(fen: String, depth: Int, multipv: Int, moveTimeMs: Long): ReviewResult? {
        if (!awaitReady()) return null
        return requestMutex.withLock {
            if (!isUsable) return@withLock null
            stopSearch()
            setAnalysisTurnFromFen(fen)
            lineMap.clear()
            quietNodes = 0L; quietDepth = 0
            // lc0 does ~110 positions a second: the review's 300 ms would be ~33 positions a move. Five times that, 3 s at most.
            val ms = if (isLc0 && moveTimeMs > 0) (moveTimeMs * 5).coerceAtMost(3_000L) else moveTimeMs
            val deferred = CompletableDeferred<String?>()
            pendingBestMove = deferred
            val t0 = System.nanoTime()
            quietSearch = true
            try {
                // Every time (cheap): a bot move between two review searches may have capped the strength.
                sendCommandSync("setoption name UCI_LimitStrength value false")
                sendCommandSync("setoption name Skill Level value 20")
                sendCommandSync("setoption name MultiPV value ${multipv.coerceIn(1, 5)}")
                sendPosition(fen)
                searchActive = true
                sendCommandSync("go depth ${depth.coerceIn(4, 30)}" + if (ms > 0) " movetime $ms" else "")
                awaitOneShot(deferred, (if (ms > 0) ms else 20_000L) + 8_000L)
            } finally {
                quietSearch = false
            }
            ReviewResult(lineMap.values.sortedBy { it.multipv }, quietDepth, quietNodes, (System.nanoTime() - t0) / 1_000_000)
        }
    }

    /** Top-N lines (uci, white-POV pawns) at [depth] — used by Review for best/2nd-best. */
    suspend fun evalLinesOnce(fen: String, depth: Int, multipv: Int): List<Pair<String, Double>> {
        if (!awaitReady()) return emptyList()
        return requestMutex.withLock {
            if (!isUsable) return@withLock emptyList()
            stopSearch()
            setAnalysisTurnFromFen(fen)
            // These lines belong to [fen], not to what the Analyser last asked for: without this its "same position" check
            // passes and it draws another game's arrows (the video grader shares this engine).
            _analyzedFen.value = null
            lineMap.clear(); _lines.value = emptyList()
            val deferred = CompletableDeferred<String?>()
            pendingBestMove = deferred
            // Accurate analysis: undo any Elo cap / reduced skill left over from a bot game.
            sendCommandSync("setoption name UCI_LimitStrength value false")
            sendCommandSync("setoption name Skill Level value 20")
            sendCommandSync("setoption name MultiPV value ${multipv.coerceIn(1, 5)}")
            sendPosition(fen)
            searchActive = true; sendCommandSync("go depth ${depth.coerceIn(6, 30)}")
            awaitOneShot(deferred, 20_000L)
            _lines.value.sortedBy { it.multipv }.mapNotNull { l ->
                val uci = l.pvUci.firstOrNull() ?: return@mapNotNull null
                val ev = l.mateWhite?.let { if (it >= 0) 100.0 else -100.0 } ?: l.cpWhite?.div(100.0) ?: return@mapNotNull null
                uci to ev
            }
        }
    }

    fun useBundledEngine() { /* already running the bundled Stockfish 19 */ }

    /**
     * Start a brand-new game with a guaranteed-clean engine. We hard-restart the child process
     * instead of sending `ucinewgame`: sending `ucinewgame` to a *busy* engine (a heavy Max-Mode
     * search still running) makes Stockfish block its UCI input thread inside
     * wait_for_search_finished(); if the prior `stop` hadn't been read off the pipe yet, the
     * process deadlocks and stays wedged until the app is killed. Restarting the process sidesteps
     * that race entirely, so "New Game" always works even at Max / high-CPU / high-Hash settings.
     */
    fun newGame() {
        _evaluation.value = "0.00"
        _depth.value = 0
        _principalVariation.value = ""
        desired = null            // drop any pending continuous-analysis request for the old game
        // Serialize via requestMutex so a concurrent loop/one-shot search can't spawn a second
        // process (leak) while we restart, and so we never write `go` to a half-torn-down stream.
        scope.launch { requestMutex.withLock { restartProcess() } }
    }

    fun stop() = sendCommand("stop")

    /** Public hard-restart: kills and relaunches the engine process to clear any stuck state. */
    fun forceRestart() {
        desired = null
        scope.launch { requestMutex.withLock { restartProcess() } }
    }

    fun quit() {
        released = true
        desired = null
        try { sendCommandSync("quit") } catch (_: Exception) {}
        readJob?.cancel()
        // Children only, not the scope: a holder that still uses this instance (a bot game) can revive it.
        scope.coroutineContext.cancelChildren()
        try { process?.destroy() } catch (_: Exception) {}
        process = null; writer = null; reader = null
        searchActive = false
        _status.value = Status.FAILED
        pendingBestMove?.complete(null); pendingBestMove = null
    }
}
