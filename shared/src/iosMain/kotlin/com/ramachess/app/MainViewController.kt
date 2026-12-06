package com.ramachess.app

import androidx.compose.ui.window.ComposeUIViewController
import platform.UIKit.UIViewController
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** The view controller the Swift app shows: `MainViewControllerKt.MainViewController()`. */
fun MainViewController(): UIViewController {
    watchLifecycle()
    ciEngines()
    ciReview()
    return ComposeUIViewController { AnalyserAppRoot() }
}

private var watching = false

/**
 * Owner dec05 (heat, crashes): the engine runs inside the app, so it must stop when the app goes to the background
 * (it used to keep every core busy until iOS suspended the app, and the stall watchdog then restarted it on return),
 * and give back its big Hash when iOS warns that memory is low (else iOS kills the app).
 */
private fun watchLifecycle() {
    if (watching) return
    watching = true
    val nc = platform.Foundation.NSNotificationCenter.defaultCenter
    val q = platform.Foundation.NSOperationQueue.mainQueue
    nc.addObserverForName(platform.UIKit.UIApplicationDidEnterBackgroundNotification, null, q) { _ ->
        runCatching { com.ramachess.app.ui.screens.AnalyserSession.pauseForBackground(android.content.AppContext) }
        runCatching { com.ramachess.app.engine.StockfishEngine.stopAllAnalysis(android.content.AppContext) }
    }
    nc.addObserverForName(platform.UIKit.UIApplicationDidReceiveMemoryWarningNotification, null, q) { _ ->
        runCatching { com.ramachess.app.engine.StockfishEngine.onMemoryWarning() }
    }
}


/**
 * CI check only (simulator, `simctl launch ... -ciEngines sf19,ethereal,weiss`): Pro on, those engines in the Analyser,
 * all analysing from the start - the screenshot must show EVERY row with lines (owner dec05: row 1 did not analyse).
 * Never active on a phone: launch arguments cannot be given there, and it checks for the simulator too.
 */
private fun ciEngines() {
    val env = platform.Foundation.NSProcessInfo.processInfo.environment
    if (env["SIMULATOR_DEVICE_NAME"] == null) return
    val list = platform.Foundation.NSUserDefaults.standardUserDefaults.stringForKey("ciEngines") ?: return
    com.ramachess.app.data.Subscription.ciPro = true
    com.ramachess.app.data.Subscription.active = true
    com.ramachess.app.ui.screens.AnalyserSession.analysing = true
    android.content.AppContext.getSharedPreferences("rama_engines", android.content.Context.MODE_PRIVATE)
        .edit().putString("list", list).apply()
    android.util.Log.i("CI", "ciEngines: $list")
}

/**
 * CI check only (simulator, `-ciReview YES`): owner dec06 "fool opening moves in Review showing blunder" (Catalan, 8 + 7
 * blunders, accuracy 22 / 20). Runs the real Game Review path on his game, first alone, then while a second engine
 * analyses at the same time, and logs every position's score + every grade (tag CIREVIEW) for the CI log.
 */
private fun ciReview() {
    val env = platform.Foundation.NSProcessInfo.processInfo.environment
    if (env["SIMULATOR_DEVICE_NAME"] == null) return
    if (!platform.Foundation.NSUserDefaults.standardUserDefaults.boolForKey("ciReview")) return
    val ctx = android.content.AppContext
    kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Default).launch {
        val log = { s: String -> android.util.Log.i("CIREVIEW", s); println("CIREVIEW $s") }
        try {
            val pgn = "1. d4 Nf6 2. c4 e6 3. Nf3 d5 4. g3 Bb4+ 5. Bd2 Be7 6. Bg2 O-O 7. O-O c6 8. Qb3 Nbd7 9. Rd1 *"
            val engine = com.ramachess.app.engine.StockfishEngine.getInstance(ctx)
            kotlinx.coroutines.withTimeoutOrNull(60_000) { engine.status.first { it == com.ramachess.app.engine.StockfishEngine.Status.READY } }
            log("engine status ${engine.status.value} id ${engine.activeId.value}")
            kotlinx.coroutines.withTimeoutOrNull(20_000) { while (!com.ramachess.app.engine.OpeningBook.loaded) kotlinx.coroutines.delay(250) }
            log("md5 start key ${com.ramachess.app.engine.OpeningBook.masterKey("rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1")?.let { com.ramachess.app.engine.OpeningBook.masterHash(it).toString(16) }} (want 249272af3fc)")
            log("opening book loaded=${com.ramachess.app.engine.OpeningBook.loaded} master=${com.ramachess.app.engine.OpeningBook.masterLoaded}")
            for (round in 1..2) {
                var other: kotlinx.coroutines.Job? = null
                if (round == 2) {
                    val e2 = com.ramachess.app.engine.StockfishEngine.forEngine(ctx, "ethereal")
                    log("round 2: second engine ${e2.activeId.value} same=${e2 === engine}")
                    other = launch {
                        while (true) { e2.thinkLinesOnce("r1bqkb1r/pppp1ppp/2n2n2/4p3/2B1P3/5N2/PPPP1PPP/RNBQK2R w KQkq - 4 4", 18, 2); kotlinx.coroutines.delay(50) }
                    }
                }
                val tree = com.ramachess.app.engine.GameTree()
                if (!tree.loadPgnTree(pgn)) { log("pgn did not load"); return@launch }
                val game = com.ramachess.app.engine.review.ReviewRunner.analyse(engine, tree, com.ramachess.app.engine.review.ReviewRunner.FAST_DEPTH,
                    onProgress = {}, cancelled = { false },
                    onPly = { i, e -> log("r$round ply $i cp=${e?.cp} mate=${e?.mate} best=${e?.best}") })
                other?.cancel()
                if (game == null) { log("r$round review null"); continue }
                log("r$round book=${game.book}")
                val rep = com.ramachess.app.engine.review.ReviewGrader.grade(game)
                rep.moves.forEach { m -> log("r$round ${m.ply} ${m.san} ${m.quality} before=${m.scoreBefore}") }
                log("r$round accuracy W ${rep.white.accuracy} B ${rep.black.accuracy}")
                if (round == 1) {
                    // owner dec06: book moves must stay Book even when an engine gives broken scores
                    val bad = game.copy(evals = game.evals.mapIndexed { i, e -> e?.copy(cp = if (i % 2 == 0) 450 else -450, mate = null) })
                    val rb = com.ramachess.app.engine.review.ReviewGrader.grade(bad)
                    log("broken-scores master=${game.master} grades=${rb.moves.map { it.quality.name.take(3) }}")
                    val live = com.ramachess.app.engine.MoveClassifier.classifyNew(0.3, -4.5, true, false, false, false, false, isMasterMove = true)
                    log("live master move with a -4.8 drop = $live")
                }
            }
            // round 3: the review through other engines (what a phone did when one of them was in the top panel)
            for (id in listOf("ethereal", "weiss", "berserk", "clover", "igel", "texel", "xiphos", "rodent", "laser", "koivisto", "patricia", "stormphrax")) {
                val e3 = com.ramachess.app.engine.StockfishEngine.forEngine(ctx, id)
                kotlinx.coroutines.withTimeoutOrNull(30_000) { e3.status.first { it == com.ramachess.app.engine.StockfishEngine.Status.READY } }
                val tree = com.ramachess.app.engine.GameTree()
                tree.loadPgnTree(pgn)
                val game = kotlinx.coroutines.withTimeoutOrNull(90_000) {
                    com.ramachess.app.engine.review.ReviewRunner.analyse(e3, tree, com.ramachess.app.engine.review.ReviewRunner.FAST_DEPTH, onProgress = {}, cancelled = { false })
                }
                if (game == null) { log("r3 $id (${e3.activeId.value}) review null"); continue }
                val rep = com.ramachess.app.engine.review.ReviewGrader.grade(game)
                log("r3 $id (${e3.activeId.value}) acc W ${rep.white.accuracy} B ${rep.black.accuracy} cps=${game.evals.map { it?.cp ?: it?.mate?.let { m -> "M$m" } }} " +
                    "grades=${rep.moves.map { it.quality.name.take(3) }}")
            }
            log("done")
        } catch (e: Throwable) { log("failed: $e") }
    }
}
