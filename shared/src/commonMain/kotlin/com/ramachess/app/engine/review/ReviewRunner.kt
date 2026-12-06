package com.ramachess.app.engine.review

import android.content.Context
import android.util.Log
import com.ramachess.app.data.AppSettings
import com.ramachess.app.data.PlanCaps
import com.ramachess.app.engine.ChessGame
import com.ramachess.app.engine.GameTree
import com.ramachess.app.engine.MoveClassifier
import com.ramachess.app.engine.MoveNode
import com.ramachess.app.engine.OpeningBook
import com.ramachess.app.engine.PieceColor
import com.ramachess.app.engine.StockfishEngine
import com.ramachess.app.engine.coach.Board
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import jcompat.io.File
import jcompat.lang.System
import jcompat.lang.Runtime
import jcompat.lang.format

/**
 * Runs the app's own engine over every position of the main line (offline) and builds the
 * [ReviewGame] the grader works on. Mate and stalemate are scored without the engine.
 *
 * Speed (owner nov03: "Analysing speed is very slow"). It used to search EVERY position with two
 * lines (MultiPV 2) to the user's Analyser depth (default 20, up to 22) with no time cap - many
 * seconds per position, minutes per game. Now ([Plan.fast], the default):
 *  - pass 1: one line, depth 14, at most [FAST_MS] per position, the Hash kept from position to
 *    position (one search per position: the eval after move N IS the eval before move N+1);
 *  - opening-book positions: a quick depth-10 look only (the book grade does not need the engine);
 *  - pass 2: the 2nd line (MultiPV 2, depth 15) only where the grader can use it - the positions
 *    whose played move was the best one (Great / Brilliant candidates, [secondPassPositions]);
 *  - the Analyser's continuous search is held for the whole review, review lines skip the UI.
 * [Plan.deep] (Max plan + the "Deep review" switch, [setDeepReview]) keeps the old thorough way.
 * Timing is logged under the logcat tag "ReviewPerf".
 */
object ReviewRunner {

    private const val PERF = "ReviewPerf"

    const val FAST_DEPTH = 14
    const val FAST_MS = 300L
    const val SECOND_DEPTH = 15
    const val SECOND_MS = 450L
    const val BOOK_DEPTH = 10
    const val BOOK_MS = 60L

    /** How the review searches. [multipv] = lines in pass 1; [secondPass] = the 2nd-line pass on the candidates. */
    data class Plan(
        val depth: Int,
        val moveTimeMs: Long,
        val multipv: Int,
        val secondPass: Boolean,
        val secondDepth: Int = SECOND_DEPTH,
        val secondMs: Long = SECOND_MS,
        val bookDepth: Int = BOOK_DEPTH,
        val bookMs: Long = BOOK_MS,
    ) {
        companion object {
            fun fast() = Plan(FAST_DEPTH, FAST_MS, multipv = 1, secondPass = true)
            /** The old thorough review: two lines everywhere, deep, generous time per position. */
            fun deep(depth: Int, moveTimeMs: Long = 3_000L) = Plan(depth, moveTimeMs, multipv = 2, secondPass = false)
        }
    }

    /** One engine line, White's side. */
    data class Line(val cpWhite: Int?, val mateWhite: Int?, val pv: List<String>)
    /** What one search gave: the lines (best first), depth reached, nodes, milliseconds. */
    data class Found(val lines: List<Line>, val depth: Int = 0, val nodes: Long = 0, val ms: Long = 0)

    /** The engine as the review sees it (the phone's Stockfish, or a fake / a desktop engine in tests). */
    fun interface Search {
        suspend fun lines(fen: String, depth: Int, multipv: Int, moveTimeMs: Long): Found?
    }

    // ── "Deep review" switch (Max plan only) ─────────────────────────────────────────────────

    private const val PREFS = "ramachess_prefs"
    private const val KEY_DEEP = "review_deep"
    private fun prefs() = AppSettings.context()?.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** The plan allows the slow, deeper review (server flag engine.deepReview). */
    fun deepReviewAllowed(): Boolean = runCatching { PlanCaps.engine.deepReview }.getOrDefault(false)
    /** The user switched Deep review on (and the plan allows it). Off = the fast review. */
    fun deepReviewOn(): Boolean = deepReviewAllowed() && (prefs()?.getBoolean(KEY_DEEP, false) ?: false)
    fun setDeepReview(on: Boolean) { prefs()?.edit()?.putBoolean(KEY_DEEP, on)?.apply() }

    /**
     * Depth for the review. No longer the Analyser's depth (that made every review as slow as the
     * user's deepest setting): the fast review's [FAST_DEPTH], or with Deep review the plan's
     * reviewDepth (16-22). [savedDepth] / [planMax] are kept for the callers and the deep cap.
     */
    fun reviewDepth(savedDepth: Int, planMax: Int): Int =
        if (deepReviewOn()) runCatching { PlanCaps.engine.reviewDepth }.getOrDefault(20).coerceIn(16, 22).coerceAtMost(maxOf(16, planMax))
        else FAST_DEPTH

    /** The plan a review depth stands for: above [FAST_DEPTH] = the deep review. */
    fun planFor(depth: Int): Plan = if (depth > FAST_DEPTH) Plan.deep(depth) else Plan.fast()

    /**
     * Engine threads for the review: the phone's big cores minus one, at least half the cores,
     * at most 6 and never more than the engine's safe ceiling (two cores stay free for the UI).
     */
    fun reviewThreads(maxSafe: Int): Int {
        val cores = Runtime.getRuntime().availableProcessors()
        if (!com.ramachess.platform.isDesktopApp) return minOf(3, cores, maxOf(1, maxSafe))   // iPhone: no heat (owner nov11)
        val freqs = (0 until cores).mapNotNull { c ->
            runCatching { File("/sys/devices/system/cpu/cpu$c/cpufreq/cpuinfo_max_freq").readText().trim().toLong() }.getOrNull()
        }
        val big = if (freqs.size == cores && freqs.isNotEmpty()) { val top = freqs.max(); freqs.count { it >= top * 0.6 } } else cores / 2
        return maxOf(big - 1, cores / 2).coerceIn(1, minOf(6, maxOf(1, maxSafe)))
    }

    // ── the review ────────────────────────────────────────────────────────────────────────

    suspend fun analyse(
        engine: StockfishEngine,
        tree: GameTree,
        depth: Int,
        onProgress: (Float) -> Unit,
        cancelled: () -> Boolean,
        onPly: ((Int, PosEval?) -> Unit)? = null,
    ): ReviewGame? {
        val line = ArrayList<MoveNode>()
        var n: MoveNode? = tree.root
        while (n != null) { line.add(n); n = n.children.firstOrNull() }
        if (line.size < 2) return null
        // Read now: another game may be loaded into the same tree while the review runs in the background.
        val headers = HashMap(tree.headers)
        val fens = line.map { it.fen }
        val ucis = line.drop(1).map { c -> "${c.fromSq?.algebraic ?: ""}${c.toSq?.algebraic ?: ""}${c.promotion?.lowercaseChar() ?: ""}" }
        val sans = line.drop(1).map { it.san }
        // Book first (the opening database, or before it has downloaded a few common lines): the
        // book positions get only a quick look.
        val book = ArrayList<Boolean>()
        for (i in 1 until fens.size) {
            val inDb = OpeningBook.loaded && OpeningBook.isBook(fens[i])
            book.add(inDb || (!OpeningBook.loaded && MoveClassifier.isBookSan(sans.take(i))))
        }
        // owner dec05: a move the Opening Explorer lists is Book too (only the opening: up to the first move that is not)
        // owner dec06: a masters' move (the position after it is in the master book, or the explorer lists it) is Book
        // whatever the engine's score says - only up to the first move that is not
        val master = ArrayList<Boolean>()
        var askExplorer = true   // offline / no answer once = stop asking (each try may wait 5 s)
        for (k in book.indices) {
            var m = OpeningBook.isMasterBook(fens[k + 1])
            if (!m && askExplorer) { m = com.ramachess.app.engine.ExplorerBook.isListed(fens[k], sans[k]); if (!m) askExplorer = false }
            if (m) book[k] = true
            if (!book[k]) break
            master.add(m)
        }
        var opening: String? = null
        for (i in fens.indices.reversed()) { OpeningBook.lookup(fens[i])?.name?.let { opening = it }; if (opening != null) break }
        // The analysis runs on the phone with our Stockfish (owner nov03); the server only grants the review
        // (ReviewToken, asked before this starts).
        val plan = planFor(depth)
        val threads = reviewThreads(engine.maxThreads())
        val hashMb = if (engine.maxHashMb() >= 512) 128 else 64
        val search = engineSearch(engine)
        val t0 = System.currentTimeMillis()
        val evals = engine.reviewSession(threads, hashMb) {
            analyseCore(fens, ucis, bookPrefix(book), plan, search, onProgress, cancelled, onPly) { Log.i(PERF, it) }
        } ?: return null
        Log.i(PERF, "review ${ucis.size} moves: ${System.currentTimeMillis() - t0} ms, threads $threads, hash $hashMb MB, " +
            "plan depth ${plan.depth} mpv ${plan.multipv} cap ${plan.moveTimeMs} ms")
        // Keep the Analyser's own badges / arrows working for this game (evalWhite, best move).
        line.forEachIndexed { i, node ->
            evals[i]?.let { e -> node.evalWhite = ReviewGrader.scoreToCp(e) / 100.0; node.bestUci = e.best; node.secondUci = e.second }
        }
        return ReviewGame(
            fens, ucis, sans, evals,
            white = headers["White"]?.takeIf { it.isNotBlank() } ?: "White",
            black = headers["Black"]?.takeIf { it.isNotBlank() } ?: "Black",
            result = headers["Result"] ?: "*", depth = plan.depth, book = book, opening = opening,
            // For the game-rating model: the PGN's WhiteElo / BlackElo (pasted games, online games, bot games
            // carry the bot's level) and TimeControl when the game has them.
            whiteElo = eloTag(headers["WhiteElo"]), blackElo = eloTag(headers["BlackElo"]),
            timeControl = headers["TimeControl"]?.trim()?.takeIf { it.isNotEmpty() && it != "-" && it != "?" },
            termination = headers["Termination"]?.trim()?.takeIf { it.isNotEmpty() && it != "?" },
            master = master,
        )
    }

    /** The phone's engine behind [Search]. */
    fun engineSearch(engine: StockfishEngine) = Search { fen, depth, multipv, ms ->
        engine.reviewLinesOnce(fen, depth, multipv, ms)?.let { r ->
            Found(r.lines.map { Line(it.cpWhite, it.mateWhite, it.pvUci) }, r.depth, r.nodes, r.ms)
        }
    }

    /** Moves from the start that are opening theory without a break (the grader's Book run). */
    fun bookPrefix(book: List<Boolean>): Int { var k = 0; while (k < book.size && book[k]) k++; return k }

    /**
     * Every position's eval ([fens] start first, [ucis] the moves between them). Positions before
     * move [bookPrefix] (whose next move is still book) get the quick book look; the rest pass 1 at
     * [Plan.depth] / [Plan.multipv], then (fast plan) pass 2 with two lines on [secondPassPositions].
     * Null when [cancelled]. Pure (no Android): unit tested with a fake [Search].
     */
    suspend fun analyseCore(
        fens: List<String>,
        ucis: List<String>,
        bookPrefix: Int,
        plan: Plan,
        search: Search,
        onProgress: (Float) -> Unit,
        cancelled: () -> Boolean,
        onPly: ((Int, PosEval?) -> Unit)? = null,
        log: (String) -> Unit = {},
    ): List<PosEval?>? {
        val n = fens.size
        val evals = arrayOfNulls<PosEval>(n)
        // null = searched by the engine; else the rules' score (mate / stalemate), or SKIP for a bad FEN
        val rules: List<PosEval?> = withContext(Dispatchers.Default) { fens.map { rulesEval(it) } }
        val p1Share = if (plan.secondPass) 0.85f else 1f
        var p1Ms = 0L; var p1Nodes = 0L; var p1Depth = 0L; var p1Count = 0; var bookCount = 0
        val tStart = System.nanoTime()
        for (i in 0 until n) {
            if (cancelled()) return null
            val r = rules[i]
            if (r != null) {
                evals[i] = r.takeIf { it !== SKIP }
            } else {
                val isBook = i < bookPrefix
                val f = if (isBook) search.lines(fens[i], plan.bookDepth, 1, plan.bookMs)
                else search.lines(fens[i], plan.depth, plan.multipv, plan.moveTimeMs)
                evals[i] = f?.let { toPosEval(it) }
                if (f != null) {
                    if (isBook) bookCount++ else { p1Count++; p1Ms += f.ms; p1Nodes += f.nodes; p1Depth += f.depth }
                    log("ply $i ${if (isBook) "book" else "pass1"} d=${f.depth} nodes=${f.nodes} ms=${f.ms} mpv=${if (isBook) 1 else plan.multipv}")
                }
            }
            onPly?.invoke(i, evals[i])
            onProgress(p1Share * (i + 1) / n)
        }
        var p2Ms = 0L; var p2Count = 0
        if (plan.secondPass) {
            val todo = withContext(Dispatchers.Default) { secondPassPositions(fens, ucis, evals.asList(), bookPrefix) }
            for ((k, i) in todo.withIndex()) {
                if (cancelled()) return null
                val f = search.lines(fens[i], plan.secondDepth, 2, plan.secondMs)
                if (f != null && f.lines.isNotEmpty()) {
                    evals[i] = toPosEval(f)
                    p2Count++; p2Ms += f.ms
                    log("ply $i pass2 d=${f.depth} nodes=${f.nodes} ms=${f.ms} mpv=2")
                    onPly?.invoke(i, evals[i])
                }
                onProgress(p1Share + (1f - p1Share) * (k + 1) / todo.size)
            }
        }
        onProgress(1f)
        val wall = (System.nanoTime() - tStart) / 1_000_000
        val nps = if (p1Ms > 0) p1Nodes * 1000 / p1Ms else 0
        log("total ${n - 1} moves ${wall} ms | pass1 $p1Count pos ${p1Ms} ms avg ${if (p1Count > 0) p1Ms / p1Count else 0} ms " +
            "avg depth ${if (p1Count > 0) "%.1f".format(p1Depth.toDouble() / p1Count) else "-"} nps $nps | book $bookCount | pass2 $p2Count pos ${p2Ms} ms")
        return evals.asList()
    }

    private val SKIP = PosEval(null, null, null)

    /** Mate / stalemate / dead draw by the rules; null = needs the engine; [SKIP] = the FEN does not load. */
    private fun rulesEval(fen: String): PosEval? {
        val g = runCatching { ChessGame().apply { loadFen(fen) } }.getOrNull() ?: return SKIP
        val whiteToMove = g.turn == PieceColor.WHITE
        if (g.isCheckmate()) return PosEval.terminal(whiteToMove, mated = true)
        if (g.isStalemate() || g.isInsufficientMaterial()) return PosEval.terminal(whiteToMove, mated = false)
        return null
    }

    private fun toPosEval(f: Found): PosEval? {
        val top = f.lines.firstOrNull() ?: return null
        val sec = f.lines.getOrNull(1)
        return PosEval(
            cp = top.cpWhite, mate = top.mateWhite, best = top.pv.firstOrNull(), pv = top.pv.take(8),
            second = sec?.pv?.firstOrNull(), secondCp = sec?.cpWhite, secondMate = sec?.mateWhite,
        )
    }

    /**
     * The positions that get the 2nd line. The grader reads the 2nd line only for Brilliant (best or
     * nearly, a sacrifice, not worse after it) and Great (the best move, not a plain recapture, the
     * mover at least ~equal after it) - every other grade is the drop from the best line to the
     * position after the move, which pass 1 already has. Margins are a little wider than the
     * grader's so a deeper pass-2 score can still land on a special grade.
     * Index i = the position before move i+1.
     */
    fun secondPassPositions(fens: List<String>, ucis: List<String>, evals: List<PosEval?>, bookPrefix: Int): List<Int> {
        val out = ArrayList<Int>()
        val blackFirst = fens.firstOrNull()?.split(" ")?.getOrNull(1) == "b"
        for (i in bookPrefix until ucis.size) {
            val before = evals.getOrNull(i) ?: continue
            val after = evals.getOrNull(i + 1) ?: continue
            val best = before.best ?: continue
            val white = (i % 2 == 0) != blackFirst
            val sB = ReviewGrader.forSide(ReviewGrader.scoreWhite(before), white)
            val sA = ReviewGrader.forSide(ReviewGrader.scoreWhite(after), white)
            val loss = (sB - sA).coerceAtLeast(0.0)
            val uci = ucis[i]
            val isBest = ReviewGrader.sameMove(best, uci)
            if (!isBest && loss > 0.04) continue
            if (sA < 0.30) continue
            val board = Board.of(fens[i]) ?: continue
            if (board.legal.size <= 1) continue
            val lm = board.find(uci) ?: continue
            if (lm.isMate) continue
            val sac = ReviewGrader.isSacrifice(fens[i + 1], uci, lm.captured, fens[i])
            if (!isBest && !(sac && sA >= 0.45)) continue
            if (isBest && !sac) {
                // A plain recapture is never Great.
                val prev = ucis.getOrNull(i - 1)
                val recapture = prev != null && lm.captured != null && prev.drop(2).take(2) == uci.drop(2).take(2) &&
                    (Board.of(fens[i - 1])?.find(prev)?.captured != null)
                if (recapture) continue
            }
            out.add(i)
        }
        return out
    }

    /** A rating tag ("1850", "?", "-", "") -> the number when it looks like a real rating. */
    fun eloTag(v: String?): Int? = v?.trim()?.toIntOrNull()?.takeIf { it in 100..3600 }

    /** One position ("Try a move" in the review): mate / stalemate by the rules, else the engine's two best lines. */
    suspend fun evalPosition(engine: StockfishEngine, fen: String, depth: Int): PosEval? {
        val r = withContext(Dispatchers.Default) { rulesEval(fen) }
        if (r != null) return r.takeIf { it !== SKIP }
        val f = engine.reviewLinesOnce(fen, depth, 2, 1_500L) ?: return null
        return toPosEval(Found(f.lines.map { Line(it.cpWhite, it.mateWhite, it.pvUci) }, f.depth, f.nodes, f.ms))
    }

    /** Puts the grades on the tree nodes so the Analyser's move badges show them. */
    fun applyToTree(tree: GameTree, report: GameReport) {
        var n: MoveNode? = tree.root.children.firstOrNull()
        var i = 0
        while (n != null && i < report.moves.size) { n.quality = report.moves[i].quality; n = n.children.firstOrNull(); i++ }
    }
}
