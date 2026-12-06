package com.ramachess.app.engine.review

import com.ramachess.app.engine.MoveQuality
import com.ramachess.app.engine.Square
import com.ramachess.app.engine.coach.Board
import com.ramachess.app.engine.coach.other
import com.ramachess.app.engine.coach.value
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt
import jcompat.lang.format

/*
 * Game Review (owner, nov03: "make Review like the big chess site's"). This file is the pure part:
 * engine numbers in, grades / accuracy / game rating / phases / key moments out. No Android, no
 * engine, so it is unit tested (GameReviewGraderTest).
 *
 * The grade of a move = how much winning chance it gave away compared with the engine's best move.
 * Winning chance ("score") runs 0.0 (lost) .. 1.0 (won), from the mover's side.
 *   Best = the engine's top move, Excellent <= 0.02, Good <= 0.05, Inaccuracy <= 0.10,
 *   Mistake <= 0.20, Blunder above.
 * Special grades on top: Book (opening theory), Brilliant (a sound piece sacrifice), Great (the only
 * good move, or the move that turns the game), Missed win (a winning chance thrown back to equal).
 */

/** One analysed position. Scores are from WHITE's side; [cp] centipawns, [mate] mate-in-N (+ = White mates). */
data class PosEval(
    val cp: Int?,
    val mate: Int?,
    val best: String?,                 // engine's top move (UCI)
    val pv: List<String> = emptyList(),// engine's top line (UCI), starts with [best]
    val second: String? = null,        // 2nd best move (UCI)
    val secondCp: Int? = null,
    val secondMate: Int? = null,
) {
    fun toJson(): JSONObject = JSONObject().apply {
        cp?.let { put("c", it) }; mate?.let { put("m", it) }; best?.let { put("b", it) }
        if (pv.isNotEmpty()) put("p", pv.joinToString(" "))
        second?.let { put("s", it) }; secondCp?.let { put("sc", it) }; secondMate?.let { put("sm", it) }
    }

    companion object {
        fun fromJson(o: JSONObject?): PosEval? = o?.let {
            PosEval(
                if (it.has("c")) it.optInt("c") else null, if (it.has("m")) it.optInt("m") else null,
                it.optString("b").ifBlank { null }, it.optString("p").split(" ").filter { s -> s.isNotBlank() },
                it.optString("s").ifBlank { null }, if (it.has("sc")) it.optInt("sc") else null,
                if (it.has("sm")) it.optInt("sm") else null,
            )
        }

        /** A finished position: side to move is mated (big score for the other side) or it is a draw. */
        fun terminal(whiteToMove: Boolean, mated: Boolean) =
            PosEval(if (!mated) 0 else if (whiteToMove) -MATED_CP else MATED_CP, null, null)

        const val MATED_CP = 100_000
    }
}

/** The raw game the engine looked at. fens[0] = start, fens[i] = after move i. */
data class ReviewGame(
    val fens: List<String>,
    val ucis: List<String>,
    val sans: List<String>,
    val evals: List<PosEval?>,
    val white: String = "White",
    val black: String = "Black",
    val result: String = "*",
    val depth: Int = 0,
    val book: List<Boolean> = emptyList(),      // book[i] = move i+1 is opening theory
    val opening: String? = null,
    val whiteElo: Int? = null,                  // the players' ratings when known (PGN tags, bot level, online)
    val blackElo: Int? = null,
    val timeControl: String? = null,            // PGN TimeControl "base+inc" (seconds) when known
    // owner nov05: the side is one of the app's bots (its Elo = the bot's level). Only then does the game rating use
    // the opponent's rating (EloFit.rate); online and imported games use the accuracy table only.
    val whiteBot: Boolean = false,
    val blackBot: Boolean = false,
    val termination: String? = null,            // PGN Termination ("Pirimquluz won on time") when known
    // owner dec05+dec06: master[i] = move i+1 is a masters' move (master book / Opening Explorer list) - Book while the
    // opening lasts, whatever the engine's score says (dec06: Catalan book moves came out as Blunder)
    val master: List<Boolean> = emptyList(),
) {
    fun toJson(): JSONObject = JSONObject()
        .put("start", fens.firstOrNull() ?: "").put("ucis", JSONArray(ucis)).put("sans", JSONArray(sans))
        .put("evals", JSONArray().apply { evals.forEach { put(it?.toJson() ?: JSONObject.NULL) } })
        .put("white", white).put("black", black).put("result", result).put("depth", depth)
        .put("book", JSONArray(book)).put("opening", opening ?: "").put("master", JSONArray(master))
        .apply { whiteElo?.let { put("we", it) }; blackElo?.let { put("be", it) }; timeControl?.let { put("tc", it) }
            if (whiteBot) put("wb", true); if (blackBot) put("bb", true); termination?.let { put("term", it) } }

    companion object {
        fun fromJson(o: JSONObject?): ReviewGame? = try {
            if (o == null) null else {
                fun strs(k: String) = o.optJSONArray(k)?.let { a -> List(a.length()) { a.optString(it) } } ?: emptyList()
                val ev = o.optJSONArray("evals")
                val bk = o.optJSONArray("book")
                val ucis = strs("ucis")
                // The positions are not stored (small history): they are played again from the start.
                val fens = strs("fens").ifEmpty { replay(o.optString("start"), ucis) }
                ReviewGame(
                    fens, ucis, strs("sans"),
                    if (ev == null) emptyList() else List(ev.length()) { PosEval.fromJson(ev.optJSONObject(it)) },
                    o.optString("white", "White"), o.optString("black", "Black"), o.optString("result", "*"),
                    o.optInt("depth"), if (bk == null) emptyList() else List(bk.length()) { bk.optBoolean(it) },
                    o.optString("opening").ifBlank { null },
                    o.optInt("we", 0).takeIf { it > 0 }, o.optInt("be", 0).takeIf { it > 0 }, o.optString("tc").ifBlank { null },
                    o.optBoolean("wb", false), o.optBoolean("bb", false), o.optString("term").ifBlank { null },
                    o.optJSONArray("master")?.let { a -> List(a.length()) { a.optBoolean(it) } } ?: emptyList(),
                ).takeIf { it.fens.size >= 2 && it.ucis.size == it.fens.size - 1 }
            }
        } catch (_: Exception) { null }

        /** Start FEN + UCI moves -> every position (start first). Stops at a bad move. */
        fun replay(start: String, ucis: List<String>): List<String> {
            if (start.isBlank()) return emptyList()
            val g = com.ramachess.app.engine.ChessGame().apply { loadFen(start) }
            val out = arrayListOf(g.getFen())
            for (u in ucis) {
                val f = Square.fromAlgebraic(u.take(2)) ?: break
                val t = Square.fromAlgebraic(u.drop(2).take(2)) ?: break
                if (!g.makeMove(f, t, u.getOrNull(4))) break
                out.add(g.getFen())
            }
            return out
        }
    }
}

enum class GamePhase(val label: String) { OPENING("Opening"), MIDDLEGAME("Middlegame"), ENDGAME("Endgame") }

/** One graded move. [ply] 1 = White's first move. Scores are from the MOVER's side. */
data class ReviewedMove(
    val ply: Int,
    val white: Boolean,
    val san: String,
    val uci: String,
    val fenBefore: String,
    val fenAfter: String,
    val quality: MoveQuality,
    val scoreBefore: Double,
    val scoreAfter: Double,
    val loss: Double,
    val accuracy: Double,
    val before: PosEval?,
    val after: PosEval?,
    val phase: GamePhase,
) {
    val bestUci: String? get() = before?.best
    val moveNumber: Int get() = (ply + 1) / 2
    val isKey: Boolean get() = quality in ReviewGrader.KEY_GRADES
}

data class SideReport(
    val accuracy: Int,
    val rating: Int,
    val counts: Map<MoveQuality, Int>,
    val phases: Map<GamePhase, MoveQuality>,   // only the phases the game reached
    val ratingMargin: Int = 0,                 // the model's held-out MAE for this case (0 = v1 curve, unknown)
    val ratingEstimate: Boolean = true,        // true = the opponent's rating was not known (weaker model)
)

data class GameReport(
    val game: ReviewGame,
    val moves: List<ReviewedMove>,
    val white: SideReport,
    val black: SideReport,
) {
    /** Indexes into [moves] of the moments worth stopping at (the dots on the graph). */
    val keyMoments: List<Int> get() = moves.indices.filter { moves[it].isKey }
}

/** What [ReviewGrader.classify] needs to know about one move. Scores are from the mover's side. */
data class GradeInput(
    val scoreBefore: Double,           // best play from the position before the move
    val scoreAfter: Double,            // after the move that was played
    val scoreSecond: Double? = null,   // the engine's 2nd choice from the position before
    val isBest: Boolean,
    val isBook: Boolean = false,
    val legalMoves: Int = 20,
    val isSacrifice: Boolean = false,
    val isRecapture: Boolean = false,
    val scoreBeforeOpponent: Double? = null,  // mover's score before the opponent's last move
    val deliversMate: Boolean = false,
    /** The opponent's best answer takes the sacrificed piece (null = not known). */
    val replyTakes: Boolean? = null,
    /** The mover was in check (escaping check is never "great"). */
    val inCheck: Boolean = false,
    /** The move captures something (taking material is the obvious move, never "great"). */
    val isCapture: Boolean = false,
    /** The position before the move is an endgame (<= 6 knights / bishops / rooks / queens): never "brilliant". */
    val isEndgame: Boolean = false,
    /** The mover won the game (from the result: true / false; null = result not known, e.g. "*"). */
    val moverWon: Boolean? = null,
    /** The move is a real sacrifice by the chess videos' rule ([ReviewGrader.videoSacrifices], uses the moves that followed). */
    val isVideoSacrifice: Boolean = false,
)

object ReviewGrader {
    val KEY_GRADES = setOf(MoveQuality.BRILLIANT, MoveQuality.GREAT, MoveQuality.MISSED_WIN, MoveQuality.MISTAKE, MoveQuality.BLUNDER)

    /** Order of the rows in the summary table. */
    val TABLE_ORDER = listOf(
        MoveQuality.BRILLIANT, MoveQuality.GREAT, MoveQuality.BEST, MoveQuality.EXCELLENT, MoveQuality.GOOD,
        MoveQuality.BOOK, MoveQuality.INACCURACY, MoveQuality.MISTAKE, MoveQuality.MISSED_WIN, MoveQuality.BLUNDER,
    )

    // ── scores ────────────────────────────────────────────────────────────────────────────

    /** Win chance 0..100 for White from centipawns (the public logistic curve the website uses too). */
    fun winPercent(cp: Double): Double = 50 + 50 * (2 / (1 + exp(-0.00368208 * cp)) - 1)

    /** Score 0..1 for White. */
    fun scoreWhite(cp: Int?, mate: Int?): Double = when {
        mate != null && mate != 0 -> if (mate > 0) 1.0 else 0.0
        cp != null -> winPercent(cp.toDouble().coerceIn(-5000.0, 5000.0)) / 100.0
        else -> 0.5
    }

    fun scoreWhite(e: PosEval?): Double = if (e == null) 0.5 else scoreWhite(e.cp, e.mate)
    fun secondWhite(e: PosEval?): Double? = if (e?.second == null) null else scoreWhite(e.secondCp, e.secondMate)
    fun forSide(sWhite: Double, white: Boolean) = if (white) sWhite else 1.0 - sWhite

    // ── grades ────────────────────────────────────────────────────────────────────────────

    /** Grade by lost score only (no special grades). */
    fun baseGrade(loss: Double, isBest: Boolean): MoveQuality = when {
        isBest -> MoveQuality.BEST
        loss <= 0.02 -> MoveQuality.EXCELLENT
        loss <= 0.05 -> MoveQuality.GOOD
        loss <= 0.10 -> MoveQuality.INACCURACY
        loss <= 0.20 -> MoveQuality.MISTAKE
        else -> MoveQuality.BLUNDER
    }

    /** The mover's win chance at +3.00: a sacrifice from a position already this good is not Brilliant (the game was won). */
    val WIN_3: Double = winPercent(300.0) / 100.0

    /** The sacrificer's win chance at -0.50: a Brilliant sacrifice must leave him at least this well off. */
    val BRILLIANT_FLOOR: Double = winPercent(-50.0) / 100.0

    fun classify(f: GradeInput): MoveQuality {
        if (f.isBook) return MoveQuality.BOOK
        if (f.deliversMate || f.legalMoves <= 1) return MoveQuality.BEST
        val loss = (f.scoreBefore - f.scoreAfter).coerceAtLeast(0.0)
        val base = baseGrade(loss, f.isBest)
        val second = f.scoreSecond

        // Stricter Brilliant / Great (owner nov03, "make Brilliant and Great stricter"): the 1000-game study
        // (tools/elo-fit/REPORT.md) had ~1 Great and 0.4-0.7 Brilliant per game at every level. Target on real games:
        // Brilliant ~0.05-0.1, Great ~0.3-0.5 per game. Never for recaptures, near-forced moves (<= 3 legal) or book.
        // Thresholds tuned on those 1,024 games (depth 16, both sides): old 1.02 Brilliant + 1.95 Great per game,
        // these rules 0.064 Brilliant (nov04 rule) + 0.48 Great per game (tools/elo-fit/e2e_strict.py).
        val special = !f.isRecapture && f.legalMoves > 3 && second != null
        val gap = if (second != null) f.scoreBefore - second else 0.0

        // Brilliant = the CHESS VIDEOS' sacrifice rule (owner nov04: "Those are bad. Please check chess videos' brilliant
        // rules"; video-to-pgn/ANALYSIS-RULES.md 9.10 + 14.1, sacscan2). The structure (a piece really given up, the
        // sacrificer wins the game, before move 30, not the endgame, not out of check, forcing) is in [videoSacrifices];
        // here: the move is sound (best or loses <= 2% win chance), the game was not already won before it (< +3.00)
        // and the sacrificer is not losing after it (0.00 or better). On the 1,024 test games: 2 Brilliant moves, both
        // OK'd by the owner (tools/elo-fit/e2e_videosac.py, RELEASE-CHECK/brilliant-check-nov04/videorule-*.png).
        // owner nov12 ("Brilliant move rule is wrong", Carlsen-Xiong 16.Bxg5 +0.5 -> 0.00 got only Excellent): a sound
        // sacrifice that keeps the game about equal is Brilliant too: after it the sacrificer is at -0.50 or better
        // (BRILLIANT_FLOOR) and it loses at most 5% win chance (was 0.00 / 2%). Clearly unsound ones (Tal-Larsen 16.Nd5,
        // +0.7 -> -1.4) still are not.
        if (f.isVideoSacrifice && !f.isEndgame && !f.inCheck && f.moverWon != false && (f.isBest || loss <= 0.05) &&
            f.scoreBefore < WIN_3 && f.scoreAfter >= BRILLIANT_FLOOR) return MoveQuality.BRILLIANT

        // Great: the ONLY good move in a critical position (2nd best loses >= 0.20, the game not yet decided), or the
        // move that turns it (losing -> equal, equal -> winning) when the alternatives were clearly worse (>= 0.15).
        // Not for escaping check or taking material - those are the obvious moves.
        if (special && f.isBest && !f.inCheck && !f.isCapture) {
            val prev = f.scoreBeforeOpponent
            val critical = f.scoreBefore in 0.30..0.85 && f.scoreAfter >= 0.35
            val turned = prev != null && ((prev < 0.30 && f.scoreAfter >= 0.45) || (prev in 0.40..0.60 && f.scoreAfter >= 0.78))
            if ((gap >= 0.20 && critical) || (gap >= 0.15 && turned)) return MoveQuality.GREAT
        }

        // Missed win: had a winning chance and let it go to about equal (not lost - that is a blunder).
        if ((base == MoveQuality.MISTAKE || base == MoveQuality.BLUNDER) &&
            f.scoreBefore >= 0.70 && f.scoreAfter in 0.30..0.62) return MoveQuality.MISSED_WIN

        return base
    }

    /*
     * ACCURACY = the published Lichess method, followed line by line (owner nov03: "no guess work"):
     *   lichess-org/lila  modules/analyse/src/main/AccuracyPercent.scala  (fromWinPercents, gameAccuracy)
     *   lichess-org/lila  modules/tree/.../WinPercent.scala                (fromCentiPawns, cp ceiled at +/-1000)
     *   lichess-org/scalachess / lila  Maths.scala                         (weightedMean, harmonicMean, standardDeviation)
     * Win% = 50 + 50 * (2 / (1 + exp(-0.00368208 * cp)) - 1), cp clamped to +/-1000, a mate = +/-1000.
     * Move accuracy = 103.1668100711649 * exp(-0.04354415386753951 * winDrop) - 3.166924740191411, + 1
     *   ("uncertainty bonus" in lila), clamped 0..100; 100 when the mover's win% did not drop.
     * Game accuracy per colour = (volatility-weighted mean + harmonic mean) / 2, the weight of each move = the
     *   standard deviation of the win% in a sliding window (size = moves / 10 clamped 2..8) clamped 0.5..12.
     * Chess.com's own CAPS2 formula is not public, so it cannot be copied; this is the open one.
     */

    /** lila WinPercent.fromCentiPawns: the cp is ceiled to +/-1000 first. */
    fun lilaWin(cp: Double): Double = winPercent(cp.coerceIn(-1000.0, 1000.0))

    /** Win% a book move may lose and still be Book: 8 = about where an Inaccuracy starts (owner nov06). */
    const val BOOK_MAX_DROP = 8.0

    /** lila Eval -> Cp: a mate counts as the ceiling (+/-1000). */
    fun lilaCp(e: PosEval?): Double = when {
        e == null -> 0.0
        e.mate != null && e.mate != 0 -> if (e.mate > 0) 1000.0 else -1000.0
        else -> (e.cp ?: 0).toDouble().coerceIn(-1000.0, 1000.0)
    }

    /**
     * Steepness of the move-accuracy curve. lila uses 0.04354415386753951; owner nov05 ("chess.com sees this game as
     * 55%"): 0.07 = about 1.6x harsher per lost win%, which matched chess.com on his three sample games (55 / 70 / 92 ->
     * ours 64 / 70 / 91; elo-check cc55). The lila weighting and the +1 stay.
     */
    const val ACCURACY_K = 0.07

    /**
     * No single move scores below this (owner nov05, 4th sample: chess.com 84% but ours 51% after ONE big swing - the
     * harmonic mean let one ~0% move sink the whole game). With 20 the four chess.com samples 55 / 70 / 92 / 84 give
     * ours 67 / 70 / 91 / 83 (elo-check cc55 fit4.py); a blunder still costs a lot, it just cannot erase the game.
     */
    const val MOVE_FLOOR = 20.0

    /** lila AccuracyPercent.fromWinPercents (win% of the mover before / after the move), with [ACCURACY_K]. */
    fun moveAccuracy(winBefore: Double, winAfter: Double): Double {
        if (winAfter >= winBefore) return 100.0
        val winDiff = winBefore - winAfter
        val raw = 103.1668100711649 * exp(-ACCURACY_K * winDiff) + -3.166924740191411
        return (raw + 1).coerceIn(MOVE_FLOOR, 100.0)   // + 1 = lila's "uncertainty bonus (due to imprecision)"; floor [MOVE_FLOOR]
    }

    /**
     * Share of the volatility-weighted mean in the game accuracy (lila = 0.5, the rest = harmonic mean). Owner nov05
     * ("match our app to chess.com"): fitted on 792 player-sides of chess.com games WITH chess.com's own accuracy
     * (GMs to 600s, bullet/blitz/rapid, every accuracy range; elo-check/ccapi): the plain harmonic mean (0.0) with
     * [ACCURACY_K] 0.07 and [MOVE_FLOOR] 20 gives the smallest error - mean |ours - chess.com| 5.5 points (lila was 9.2).
     */
    const val MEAN_SHARE = 0.0

    /** Game accuracy of one colour: MEAN_SHARE x weightedMean(acc, weights) + the rest harmonicMean(acc). Empty -> 100. */
    fun gameAccuracy(acc: List<Double>, weights: List<Double>): Double {
        if (acc.isEmpty()) return 100.0
        val ws = weights.ifEmpty { List(acc.size) { 1.0 } }
        var sw = 0.0; var swa = 0.0
        acc.forEachIndexed { i, a -> val w = ws.getOrElse(i) { 1.0 }; sw += w; swa += a * w }
        val weighted = if (sw > 0) swa / sw else acc.average()
        val harmonic = acc.size / acc.sumOf { 1.0 / max(it, 1.0) }   // lila Maths.harmonicMean: 1 / max(1, v)
        return (MEAN_SHARE * weighted + (1 - MEAN_SHARE) * harmonic).coerceIn(0.0, 100.0)
    }

    /**
     * Estimated game rating from accuracy only: the owner's nov05 accuracy table (EloFit.TABLE), what the
     * review shows when the opponent's rating is not known (see [grade]).
     */
    fun ratingFor(accuracy: Double): Int = EloFit.rate(accuracy, null, null).rating

    /** The grade icon a phase gets from its accuracy. */
    fun phaseGrade(accuracy: Double): MoveQuality = when {
        accuracy >= 95 -> MoveQuality.BEST
        accuracy >= 85 -> MoveQuality.EXCELLENT
        accuracy >= 72 -> MoveQuality.GOOD
        accuracy >= 58 -> MoveQuality.INACCURACY
        accuracy >= 42 -> MoveQuality.MISTAKE
        else -> MoveQuality.BLUNDER
    }

    // ── board facts ───────────────────────────────────────────────────────────────────────

    /** Knights + bishops + rooks + queens of both sides in a FEN. */
    fun majorsAndMinors(fen: String): Int = fen.substringBefore(' ').count { it.lowercaseChar() in "nbrq" }

    /**
     * Phase of each move (index 0 = move 1). Opening until the pieces come off / development is over;
     * endgame once at most 6 pieces (not pawns, not kings) are left.
     */
    fun phases(fens: List<String>, book: List<Boolean>): List<GamePhase> {
        val n = fens.size - 1
        val lastBook = book.indexOfLast { it }   // -1 = none
        var midFrom = min(n, 24)
        for (i in 0 until n) if (majorsAndMinors(fens[i]) <= 10) { midFrom = min(midFrom, i); break }
        midFrom = min(midFrom, max(lastBook + 1, 16))
        var endFrom = n
        for (i in 0 until n) if (majorsAndMinors(fens[i]) <= 6) { endFrom = i; break }
        return List(n) { i -> when { i >= endFrom -> GamePhase.ENDGAME; i < midFrom -> GamePhase.OPENING; else -> GamePhase.MIDDLEGAME } }
    }

    /**
     * True if the move leaves one of the mover's pieces (knight or more) where the opponent can take
     * it with profit, and the move did not just win that much back. [captured] = what the move took.
     * Pawns and promotions never count.
     */
    fun isSacrifice(fenAfter: String, uci: String, captured: Char?, fenBefore: String? = null): Boolean {
        if (uci.length > 4) return false
        val after = Board.of(fenAfter) ?: return false
        if (after.isMate()) return false
        val mover = after.turn.other()
        val to = Square.fromAlgebraic(uci.drop(2).take(2)) ?: return false
        val took = value(captured)
        val before = fenBefore?.let { Board.of(it) }
        // what the opponent really wins on [sq]: the whole piece if loose, the difference if defended
        fun wins(b: Board, sq: Square, type: Char): Int {
            val cheapest = b.attackers(sq, mover.other()).minOfOrNull { value(it.type) } ?: return 0
            val defended = b.attackers(sq, mover).isNotEmpty()
            return if (defended) value(type) - min(cheapest, value(type)) else value(type)
        }
        return after.hanging(mover).filter { value(it.type) >= 3 }.any { m ->
            val given = wins(after, m.sq, m.type) - (if (m.sq == to) took else 0)
            // owner nov04: a piece that was ALREADY hanging before the move is not sacrificed by this move
            // (a queen check while a bishop hangs elsewhere is not a sacrifice)
            val already = m.sq != to && before != null && before.at(m.sq)?.type == m.type && wins(before, m.sq, m.type) >= 2
            given >= 2 && !already
        }
    }

    /**
     * The chess videos' real-sacrifice test (ANALYSIS-RULES.md 14.1 / sacscan2), on the moves really played. Ply
     * indexes of the WINNER's moves where: before move 30, not in check, not the endgame; the moved piece (knight or
     * more) is taken on its square within 3 plies by a cheaper piece; the exchange on that square nets <= -2 over 6
     * plies; the material deficit (>= 2) holds from ply +4 to +12; and it is forcing (a check by the sacrificer within
     * 6 plies) or the game ends within 20 moves. Empty when the result is not a win. Same as tools/elo-fit/e2e_videosac.py.
     */
    fun videoSacrifices(game: ReviewGame): Set<Int> {
        val winWhite = when (game.result.trim()) { "1-0" -> true; "0-1" -> false; else -> return emptySet() }
        val n = game.ucis.size
        if (n == 0 || game.fens.size < n + 1) return emptySet()
        fun v(t: Char?) = if (t?.lowercaseChar() == 'k') 0 else value(t)
        class P(val w: Boolean, val cap: Char?, val capSq: String?, val to: String, val mover: Char,
                val inCheck: Boolean, val num: Int, val endgame: Boolean, val promo: Int, val check: Boolean)
        val plies = ArrayList<P>(n)
        for (i in 0 until n) {
            val b = Board.of(game.fens[i]) ?: return emptySet()
            val uci = game.ucis[i]
            val lm = b.find(uci) ?: return emptySet()
            val w = b.turn == com.ramachess.app.engine.PieceColor.WHITE
            val to = uci.substring(2, 4)
            val cap = lm.captured
            val ep = cap != null && Square.fromAlgebraic(to)?.let { b.at(it) } == null
            val capSq = if (cap == null) null else if (ep) "${to[0]}${to[1] + (if (w) -1 else 1)}" else to
            plies.add(P(w, cap, capSq, to, lm.piece.type.lowercaseChar(), b.inCheck(),
                game.fens[i].split(" ").getOrNull(5)?.toIntOrNull() ?: (i / 2 + 1), majorsAndMinors(game.fens[i]) <= 6,
                if (uci.length > 4) v(uci[4]) - 1 else 0, lm.isCheck))
        }
        var bal = 0
        val balA = IntArray(n)
        for (t in 0 until n) {
            val p = plies[t]
            val gain = v(p.cap) + p.promo
            bal += if (p.w == winWhite) gain else -gain
            balA[t] = bal
        }
        val total = (n + 1) / 2
        val out = HashSet<Int>()
        for (t in 0 until n) {
            val p = plies[t]
            if (p.w != winWhite || p.inCheck || p.num >= 30 || p.endgame) continue
            val pre = if (t > 0) balA[t - 1] else 0
            var lost = 0; var taker = 'k'
            for (j in t + 1 until min(n, t + 4)) {
                val q = plies[j]
                if (q.w == winWhite || q.cap == null || q.capSq != p.to) continue
                lost = v(q.cap); taker = q.mover; break
            }
            if (lost < 3 || (v(taker) >= lost && taker != 'k')) continue        // a piece, taken by a cheaper piece
            var net = 0
            for (j in t until min(n, t + 7)) {
                val q = plies[j]
                if (q.cap != null && q.capSq == p.to) net += if (q.w == winWhite) v(q.cap) else -v(q.cap)
            }
            if (net > -2) continue
            val sustain = if (t + 4 > n - 1) pre - balA[n - 1] else (t + 4 until min(n, t + 13)).minOf { pre - balA[it] }
            if (sustain < 2) continue
            val forcing = t + 6 >= n - 1 || (t until min(n, t + 7)).any { plies[it].w == winWhite && plies[it].check }
            if (!forcing && total - p.num > 20) continue
            out.add(t)
        }
        return out
    }

    // ── the whole game ────────────────────────────────────────────────────────────────────

    fun grade(game: ReviewGame): GameReport {
        val n = game.ucis.size
        val phases = phases(game.fens, game.book)
        // lila: (Cp.initial = 15 :: cps) for the normal start; a set-up position starts from its own eval
        val standardStart = game.fens.firstOrNull()?.split(" ")?.take(4) == listOf("rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR", "w", "KQkq", "-")
        val whiteWin = game.evals.mapIndexed { i, e -> if (i == 0 && standardStart) lilaWin(15.0) else lilaWin(lilaCp(e)) }
        val moves = ArrayList<ReviewedMove>(n)
        val forced = BooleanArray(n)   // mate or the only legal move (for the game-rating model)
        var inBook = true
        val videoSacs = videoSacrifices(game)
        for (i in 0 until n) {
            val white = i % 2 == (if (game.fens[0].split(" ").getOrNull(1) == "b") 1 else 0)
            val before = game.evals.getOrNull(i); val after = game.evals.getOrNull(i + 1)
            val sB = forSide(scoreWhite(before), white)
            val sA = forSide(scoreWhite(after), white)
            val second = secondWhite(before)?.let { forSide(it, white) }
            val uci = game.ucis[i]
            val isBest = before?.best != null && sameMove(before.best, uci)
            // A book move must also be sound (owner nov06: "if the eval goes tremendously down, how can it be book?"):
            // an old line that is refuted, or a trap, loses its Book mark when the engine sees the mover's winning
            // chance drop by BOOK_MAX_DROP or more - it is graded like any move, and the book ends there.
            val bookDrop = if (before != null && after != null) {
                val wb = if (white) whiteWin[i] else 100 - whiteWin[i]
                val wa = if (white) whiteWin.getOrElse(i + 1) { whiteWin[i] } else 100 - whiteWin.getOrElse(i + 1) { whiteWin[i] }
                wb - wa
            } else 0.0
            val bookNow = inBook && game.book.getOrElse(i) { false } && (bookDrop < BOOK_MAX_DROP || game.master.getOrElse(i) { false })
            if (!bookNow) inBook = false
            val bBoard = Board.of(game.fens[i])
            val lm = bBoard?.find(uci)
            val prevUci = game.ucis.getOrNull(i - 1)
            val recapture = prevUci != null && lm?.captured != null && prevUci.drop(2).take(2) == uci.drop(2).take(2) &&
                (Board.of(game.fens[i - 1])?.find(prevUci)?.captured != null)
            val facts = GradeInput(
                scoreBefore = sB, scoreAfter = sA, scoreSecond = second, isBest = isBest, isBook = bookNow,
                legalMoves = bBoard?.legal?.size ?: 20,
                isSacrifice = lm != null && isSacrifice(game.fens[i + 1], uci, lm.captured, game.fens[i]),
                inCheck = bBoard?.inCheck() == true,
                isCapture = lm?.captured != null,
                isEndgame = majorsAndMinors(game.fens[i]) <= 6,
                moverWon = when (game.result.trim()) { "1-0" -> white; "0-1" -> !white; "1/2-1/2", "½-½" -> false; else -> null },
                isVideoSacrifice = i in videoSacs,
                replyTakes = after?.best?.let { r -> Board.of(game.fens[i + 1])?.find(r)?.captured?.let { value(it) >= 3 } ?: false },
                isRecapture = recapture,
                scoreBeforeOpponent = if (i >= 1) forSide(scoreWhite(game.evals.getOrNull(i - 1)), white) else null,
                deliversMate = lm?.isMate == true,
            )
            forced[i] = facts.deliversMate || facts.legalMoves <= 1
            val q = if (before == null || after == null) (if (bookNow) MoveQuality.BOOK else MoveQuality.GOOD) else classify(facts)
            val wB = if (white) whiteWin[i] else 100 - whiteWin[i]
            val wA = if (white) whiteWin.getOrElse(i + 1) { whiteWin[i] } else 100 - whiteWin.getOrElse(i + 1) { whiteWin[i] }
            // every move by its win% drop (owner nov05: the "Best/Excellent = 100%" shortcut is gone again - it made a
            // chess.com 92% game show 99%; the steeper ACCURACY_K brings us close to chess.com instead)
            val acc = moveAccuracy(wB, wA)
            moves.add(ReviewedMove(i + 1, white, game.sans.getOrElse(i) { uci }, uci, game.fens[i], game.fens[i + 1], q, sB, sA,
                (sB - sA).coerceAtLeast(0.0), acc, before, after, phases.getOrElse(i) { GamePhase.MIDDLEGAME }))
        }
        val weights = volatilityWeights(whiteWin)
        fun side(white: Boolean): SideReport {
            val mine = moves.indices.filter { moves[it].white == white }
            val acc = gameAccuracy(mine.map { moves[it].accuracy }, mine.map { weights.getOrElse(it) { 1.0 } })
            val counts = MoveQuality.values().associateWith { q -> mine.count { moves[it].quality == q } }
            val ph = LinkedHashMap<GamePhase, MoveQuality>()
            for (p in GamePhase.values()) {
                val idx = mine.filter { moves[it].phase == p }
                if (idx.isEmpty()) continue
                ph[p] = if (idx.all { moves[it].quality == MoveQuality.BOOK }) MoveQuality.BOOK
                else phaseGrade(gameAccuracy(idx.map { moves[it].accuracy }, idx.map { weights.getOrElse(it) { 1.0 } }))
            }
            // Game rating (owner nov05): the accuracy table. Only when the opponent is one of the app's BOTS (rating =
            // its level): today's opponent model below 88% blended into the table up to 92%, capped at bot + 300
            // (EloFit.rate). Online games and imported PGNs (tags or not): the table only.
            val oppIsBot = if (white) game.blackBot else game.whiteBot
            val opp = (if (white) game.blackElo else game.whiteElo)?.takeIf { it > 0 && oppIsBot }
            val model = if (opp == null) null else EloFit.estimate(EloFit.featuresOf(moves, white, acc, standardStart,
                EloFit.timeClass(game.timeControl), opp) { forced[it] })?.takeIf { !it.estimate }
            val est = EloFit.rate(acc, opp, model?.rating)
            // the BOT's own side: its real level, not a guess from one game (owner nov05: "Stockfish 19 = 1667")
            val meBot = if (white) game.whiteBot else game.blackBot
            val myLevel = (if (white) game.whiteElo else game.blackElo)?.takeIf { it > 0 }
            if (meBot && myLevel != null) return SideReport(acc.roundToInt(), myLevel, counts, ph, 0, false)
            return SideReport(acc.roundToInt(), est.rating, counts, ph, est.margin, est.estimate)
        }
        return GameReport(game, moves, side(true), side(false))
    }

    /**
     * lila gameAccuracy weights, one per move: windowSize = (moves / 10) clamped 2..8; the windows are
     * (windowSize - 2) copies of the first window followed by every sliding window; weight = population
     * standard deviation of the window's win%, clamped 0.5..12. [win] = all win% (start first).
     */
    fun volatilityWeights(win: List<Double>): List<Double> {
        val moves = win.size - 1
        if (moves <= 0) return emptyList()
        val windowSize = (moves / 10).coerceIn(2, 8)
        val windows = ArrayList<List<Double>>()
        repeat(min(windowSize, win.size) - 2) { windows.add(win.take(windowSize)) }
        if (win.size <= windowSize) windows.add(win) else for (i in 0..win.size - windowSize) windows.add(win.subList(i, i + windowSize))
        return windows.take(moves).map { xs ->
            val mean = xs.average()
            sqrt(xs.sumOf { (it - mean) * (it - mean) } / xs.size).coerceIn(0.5, 12.0)
        }
    }

    fun scoreToCp(e: PosEval?): Double = when {
        e == null -> 0.0
        e.mate != null && e.mate != 0 -> if (e.mate > 0) 5000.0 else -5000.0
        else -> (e.cp ?: 0).toDouble().coerceIn(-5000.0, 5000.0)
    }

    fun sameMove(a: String, b: String): Boolean = a.take(4) == b.take(4) && (a.length <= 4 || b.length <= 4 || a[4] == b[4])

    /** "+1.3", "-0.4", "M3", "-M2", "1-0". */
    fun evalText(e: PosEval?): String = when {
        e == null -> ""
        e.mate != null && e.mate != 0 -> if (e.mate > 0) "M${e.mate}" else "-M${-e.mate}"
        (e.cp ?: 0) >= PosEval.MATED_CP -> "1-0"
        (e.cp ?: 0) <= -PosEval.MATED_CP -> "0-1"
        else -> (e.cp ?: 0).let { if (it >= 0) "+%.1f".format(it / 100.0) else "%.1f".format(it / 100.0) }
    }

}
