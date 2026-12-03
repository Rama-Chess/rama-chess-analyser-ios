package com.ramachess.app.engine.coach

import com.ramachess.app.engine.PieceColor
import com.ramachess.app.engine.coach.CoachText.capFirst
import com.ramachess.app.engine.coach.CoachText.clean
import com.ramachess.app.engine.coach.CoachText.list
import com.ramachess.app.engine.coach.CoachText.num
import com.ramachess.app.engine.coach.CoachText.pieceName
import com.ramachess.app.engine.coach.CoachText.say
import com.ramachess.app.engine.coach.CoachText.sideName
import kotlin.math.abs

/**
 * The offline chess coach — explains a puzzle like a human coach, with no AI call (owner, oct21).
 *
 * It READS THE BOARD (with the app's own [com.ramachess.app.engine.ChessGame]) for the facts — material,
 * loose pieces, pins, forks, skewers, discovered attacks, mate threats, back ranks, passed pawns, the
 * square of the pawn, opposition, stalemate — and says them in plain English chosen from big phrase
 * banks ([CoachPhrases]). The wording is picked with a seed made from the position, so the same puzzle
 * always reads the same and different puzzles read differently. It never prints raw evaluation signs
 * ("=", "+-", "?!"); variation lines are spoken as sentences.
 *
 * It does NOT run Stockfish. The caller passes engine scores ([Eval], White's view) and the refutation
 * line it already has. All functions are pure and safe to call from any thread; a bad FEN or an
 * unknown move falls back to a generic sentence, never an exception. Moves may be SAN or UCI.
 *
 * How the four screens use it (puzzle, GM training, opening trainer, endgames / studies):
 * ```
 * val ctx = CoachContext(CoachMode.ENDGAME, topic = "Rook endings", goal = Goal.DRAW)
 * coachText = CoachNarrator.intro(fen, solverIsWhite = true, goal = ctx.goal, context = ctx)
 * // the solver plays a wrong move -> Stockfish (already running on the screen) gives the line
 * coachText = CoachNarrator.wrongMove(fen, "Ra1", listOf("Rh8", "Kg1", "Rg8+"), evalBefore, evalAfter, ctx, attempt, solution = "Rf2+")
 * // the solver plays the right move; the puzzle's reply and the next solution move are known
 * coachText = CoachNarrator.rightMove(fen, "Rf2+", reply = "exf2", isKey = true, nextBest = null, context = ctx)
 * // Hint button: level 1 = the kind of idea, 2 = which piece, 3 = the square
 * coachText = CoachNarrator.hint(fen, "Rf2+", level)
 * coachText = CoachNarrator.finished(ctx, score = 100, seconds = 42, mainLine = listOf("Rf2+", "exf2"), keyIdea = "stalemate")
 * ```
 */
object CoachNarrator {

    private val P = CoachPhrases

    /** Picks from the phrase banks with one seed; each call moves the salt so two picks differ. */
    private class Voice(val seed: Int, val vars: MutableMap<String, String>) {
        private var salt = 0
        /** A whole sentence: slots filled, first letter capital. */
        fun line(bank: List<String>, extra: Map<String, String> = emptyMap()): String =
            CoachText.fill(CoachText.pick(bank, seed, salt++), vars + extra)
        /** A clause for the middle of a sentence: slots filled, no capital. */
        fun clause(bank: List<String>, extra: Map<String, String> = emptyMap()): String {
            var s = CoachText.pick(bank, seed, salt++)
            for ((k, v) in vars + extra) s = s.replace("{$k}", v)
            return s
        }
    }

    private fun color(white: Boolean) = if (white) PieceColor.WHITE else PieceColor.BLACK

    private fun voice(seedText: String, me: PieceColor, ctx: CoachContext?): Voice {
        val seed = CoachText.hash(seedText)
        val myWhite = me == PieceColor.WHITE
        val oppNames = listOf(sideName(!myWhite), sideName(!myWhite), "your opponent", sideName(!myWhite), "the opponent")
        val vars = mutableMapOf(
            "side" to sideName(myWhite),
            "sideLower" to sideName(myWhite).lowercase(),
            "opp" to CoachText.pick(oppNames, seed, 991),
        )
        ctx?.topic?.takeIf { it.isNotBlank() }?.let { vars["topic"] = it.trim().removePrefix("The ").removePrefix("the ") }
        return Voice(seed, vars)
    }

    private fun finish(parts: List<String>): String =
        clean(parts.filter { it.isNotBlank() }.joinToString(" ") { s -> s.trim().let { if (it.last() in ".!?:") it else "$it." } })

    // ═══════════════════════════════════════════════════════════════════════════ intro

    /** The opening explanation of a position: who moves, the goal, material, the key facts, what to look for. */
    fun intro(fen: String, solverIsWhite: Boolean, goal: Goal, context: CoachContext): String {
        val me = color(solverIsWhite)
        val opp = me.other()
        val v = voice("intro|$fen", me, context)
        val goalBank = when (goal) { Goal.WIN -> P.goalWin; Goal.DRAW -> P.goalDraw; Goal.MATE -> P.goalMate }
        v.vars["goal"] = v.clause(goalBank)
        val topic = context.topic?.takeIf { it.isNotBlank() }?.trim()
        val out = ArrayList<String>()

        // 1. who moves, and the goal
        val opener = when (context.mode) {
            CoachMode.PUZZLE -> v.line(P.introPuzzle)
            CoachMode.OPENING -> if (topic != null) v.line(P.introOpening) else v.line(P.introPuzzle)
            CoachMode.TRAINING_GM -> v.line(P.introTraining, mapOf("topic" to (topic?.let { " ($it)" } ?: "")))
            CoachMode.ENDGAME -> v.line(P.introEndgame, mapOf("topic" to (topic?.let { " ($it)" } ?: "")))
            CoachMode.STUDY -> v.line(P.introStudy, mapOf("topic" to (topic?.let { " ($it)" } ?: "")))
        }
        out.add(opener)
        val b = Board.of(fen) ?: return finish(out + v.line(P.lookForcing))

        // 2. material
        out.add(materialSentence(b, me, v))

        // 3. the facts, most urgent first
        val myView = if (b.turn == me) b else b.flipped
        val oppView = if (b.turn == opp) b else b.flipped
        val facts = ArrayList<String>()
        val endgame = context.mode == CoachMode.ENDGAME || b.isEndgame

        if (b.turn == me && b.inCheck()) facts.add(v.line(P.youInCheck))
        oppView?.mateMoves()?.firstOrNull()?.let { facts.add(v.line(P.oppThreatMate, mapOf("move" to say(it.san)))) }
        b.hanging(me).firstOrNull { it.type != 'p' }?.let { facts.add(v.line(P.yourLoose, mapOf("piece" to it.name, "sq" to it.at))) }
        b.hanging(opp).firstOrNull { it.type != 'p' || endgame }?.let { facts.add(v.line(P.oppLoose, mapOf("piece" to it.name, "sq" to it.at))) }
        b.lines(me).firstOrNull { it.kind != LineKind.SKEWER }?.let {
            facts.add(v.line(P.youPin, mapOf("attacker" to it.attacker.name, "piece" to it.front.name, "sq" to it.front.at, "back" to it.back.name)))
        }
        b.lines(opp).firstOrNull { it.kind != LineKind.SKEWER }?.let {
            facts.add(v.line(P.oppPins, mapOf("attacker" to it.attacker.name, "piece" to it.front.name, "sq" to it.front.at, "back" to it.back.name)))
        }

        val endFacts = ArrayList<String>()
        val myPass = b.passers(me)
        val oppPass = b.passers(opp)
        val myRun = myPass.firstOrNull { it.unstoppable }
        val oppRun = oppPass.firstOrNull { it.unstoppable }
        if (myRun != null && oppRun != null) {
            endFacts.add(v.line(P.pawnRace, CoachText.counts(myRun.steps) + mapOf("msteps" to CoachText.count(oppRun.steps, "step"))))
        } else {
            myPass.firstOrNull { it.steps <= 3 || it.unstoppable }?.let { p ->
                var s = v.line(P.yourPasser, CoachText.counts(p.steps) + mapOf("sq" to p.man.at))
                if (p.unstoppable) s += " " + v.line(P.yourPasserFree)
                endFacts.add(s)
            }
            oppPass.firstOrNull { it.steps <= 3 || it.unstoppable }?.let { p ->
                endFacts.add(v.line(P.oppPasser, CoachText.counts(p.steps) + mapOf("sq" to p.man.at)))
            }
        }
        if (endgame) {
            if (b.pawnEnding && myRun == null && oppRun == null && b.kingsInOpposition()) endFacts.add(v.line(if (b.turn == opp) P.oppositionYou else P.oppositionOpp))
            val dc = b.kingCentrality(opp) - b.kingCentrality(me)
            if (dc >= 2) endFacts.add(v.line(P.kingMoreActive)) else if (dc <= -2) endFacts.add(v.line(P.kingLessActive))
        }
        val myKingStuck = b.king(me) != null && b.kingFlights(me).isEmpty() && !(b.turn == me && b.inCheck())
        if (goal == Goal.DRAW && myKingStuck) endFacts.add(0, v.line(P.stalemateChanceDraw))
        if (goal != Goal.DRAW && oppView != null && !oppView.inCheck() && oppView.legalCount() <= 2 &&
            b.men(opp).all { it.type == 'k' || it.type == 'p' }) endFacts.add(0, v.line(P.stalemateDangerWin))

        val kingFacts = ArrayList<String>()
        if (b.weakBackRank(opp) && b.men(me).any { it.type == 'r' || it.type == 'q' }) kingFacts.add(v.line(P.oppBackRank))
        val flights = b.kingFlights(opp).size
        if (!endgame || goal == Goal.MATE) {
            if (goal == Goal.MATE || flights <= 2) {
                if (flights == 0 && !b.weakBackRank(opp)) kingFacts.add(v.line(P.kingNoSquares))
                else if (flights in 1..2) kingFacts.add(v.line(P.kingFewSquares, CoachText.counts(flights)))
            }
            if (!endgame && b.pawnShield(opp) == 0 && b.men(me).any { it.type == 'q' }) kingFacts.add(v.line(P.oppKingOpen))
        }
        if (b.weakBackRank(me)) kingFacts.add(v.line(P.yourBackRank))
        val checks = myView?.checks()?.size ?: 0
        if (goal == Goal.MATE || context.mode == CoachMode.PUZZLE) {
            if (checks == 1) kingFacts.add(v.line(P.oneCheck)) else if (checks in 2..6) kingFacts.add(v.line(P.checksAvailable, mapOf("n" to num(checks))))
        }

        val openFacts = ArrayList<String>()
        if (context.mode == CoachMode.OPENING) {
            val home = if (me == PieceColor.WHITE) 0 else 7
            val undeveloped = listOf(1 to 'n', 6 to 'n', 2 to 'b', 5 to 'b').count { (f, t) ->
                b.at(com.ramachess.app.engine.Square(f, home))?.let { it.color == me && it.type.lowercaseChar() == t } == true
            }
            if (undeveloped >= 2) openFacts.add(v.line(P.openingFacts, mapOf("n" to num(undeveloped))))
            val k = b.king(me)
            if (k != null && k.file == 4 && k.rank == home) openFacts.add(v.line(P.openingKingCentre))
        }

        val ordered = if (endgame) facts.take(2) + endFacts + kingFacts + openFacts + facts.drop(2)
                      else facts + openFacts + kingFacts + endFacts
        out.addAll(ordered.take(if (endgame) 4 else 3))

        // 4. what to look for — never the answer itself
        val look = when {
            goal == Goal.DRAW -> P.lookDraw
            goal == Goal.MATE -> P.lookMate
            context.mode == CoachMode.OPENING -> P.lookOpening
            endgame -> P.lookEndgame
            myView != null && myView.legal.none { it.isCheck || it.captured != null } -> P.lookQuiet
            else -> P.lookForcing
        }
        out.add(v.line(look))
        return finish(out)
    }

    /** "You are a knight up." / "Material is level." / "You are down the exchange." */
    private fun materialSentence(b: Board, me: PieceColor, v: Voice): String {
        val opp = me.other()
        val total = b.material(me) - b.material(opp)
        val d = "qrbnp".associateWith { b.count(me, it) - b.count(opp, it) }
        if (d.values.all { it == 0 }) return v.line(P.materialLevel)
        val amt = materialAmount(d, total) ?: return if (total == 0)
            v.line(listOf("Material is about level, but the pieces are different.", "The material is roughly equal, with different pieces.",
                "On paper it is equal, though the pieces are not the same.", "Material is close to even, with an imbalance of pieces."))
            else v.line(if (total > 0) P.materialUp else P.materialDown, mapOf("amount" to "${num(abs(total))} points", "amountBare" to "${num(abs(total))} points"))
        if (amt.second.startsWith("exchange")) {
            val rest = amt.first.removePrefix("the exchange")
            return v.line(if (total > 0) P.exchangeUp else P.exchangeDown, mapOf("rest" to rest))
        }
        return v.line(if (total > 0) P.materialUp else P.materialDown, mapOf("amount" to amt.first, "amountBare" to amt.second))
    }

    /** ("a knight", "knight"), ("the exchange", "exchange"), ("two pawns", "two pawns") — or null if messy. */
    private fun materialAmount(d: Map<Char, Int>, total: Int): Pair<String, String>? {
        val sign = if (total > 0) 1 else if (total < 0) -1 else return null
        val pieces = d.filterKeys { it != 'p' }.filterValues { it != 0 }
        val dp = d['p'] ?: 0
        fun pawns(n: Int) = if (n == 1) "a pawn" else "${num(n)} pawns"
        if (pieces.isEmpty()) return pawns(abs(dp)) to (if (abs(dp) == 1) "pawn" else pawns(abs(dp)))
        val withPawns = { base: Pair<String, String> ->
            when {
                dp == 0 -> base
                dp * sign > 0 -> "${base.first} and ${pawns(abs(dp))}" to "${base.second} and ${pawns(abs(dp))}"
                else -> null
            }
        }
        if (pieces.size == 1) {
            val (t, n) = pieces.entries.first()
            if (n * sign <= 0) return null
            val base = if (abs(n) == 1) "a ${pieceName(t)}" to pieceName(t) else "${num(abs(n))} ${CoachText.plural(t)}" to "${num(abs(n))} ${CoachText.plural(t)}"
            return withPawns(base)
        }
        val minor = (d['b'] ?: 0) + (d['n'] ?: 0)
        if ((d['q'] ?: 0) == 0 && (d['r'] ?: 0) == sign && minor == -sign && pieces.keys.all { it in "rbn" }) {
            return withPawns("the exchange" to "exchange")
        }
        return null
    }

    // ═══════════════════════════════════════════════════════════════════════════ wrong move

    /**
     * Why the move the solver played fails. [refutation] = the opponent's best line AFTER [played]
     * (SAN or UCI, may be empty). [evalBefore]/[evalAfter] = scores before and after, White's view.
     * [attempt] 1, 2, 3...: the tone moves from "try again" to a hint (needs [solution]) to showing it.
     */
    fun wrongMove(
        fenBefore: String,
        played: String,
        refutation: List<String>,
        evalBefore: Eval?,
        evalAfter: Eval?,
        context: CoachContext,
        attempt: Int,
        solution: String? = null,
    ): String {
        val b = Board.of(fenBefore)
        val m = b?.find(played)
        val me = b?.turn ?: PieceColor.WHITE
        val v = voice("wrong|$fenBefore|$played|$attempt", me, context)
        val out = ArrayList<String>()
        out.add(v.line(when { attempt <= 1 -> P.wrongOpen1; attempt == 2 -> P.wrongOpen2; else -> P.wrongOpen3 }))
        if (b == null || m == null) {
            out.add(v.line(P.lookForcing))
            out.add(tail(v, fenBefore, solution, attempt))
            return finish(out)
        }
        val opp = me.other()
        val mf = MoveFacts(b, m)
        val line = PlayedLine(mf.after, refutation)
        v.vars["move"] = say(mf.san)

        when {
            mf.stalemate && context.goal != Goal.DRAW -> {
                out.add(v.line(P.noLineEval, mapOf("outcome" to v.clause(P.oYouStalemated))))
            }
            line.plies.isNotEmpty() -> {
                val r1 = line.plies[0]
                v.vars["reply"] = say(r1.san)
                val (clause, aboutMaterial) = replyClause(v, mf, r1, context.goal)
                out.add(v.line(P.ifYouPlay) + (clause?.let { " – $it" } ?: ""))
                val outcome = outcome(v, me, opp, mf, line, evalBefore, evalAfter, context, skipMaterial = aboutMaterial, r1Mated = r1.mate)
                val rest = line.plies.drop(1).map { say(it.san) }
                when {
                    rest.isNotEmpty() && outcome != null -> out.add(v.line(P.afterLine, mapOf("line" to list(rest), "outcome" to outcome)))
                    outcome != null -> out.add(v.line(P.outcomeSentence, mapOf("outcome" to outcome)))
                }
            }
            else -> {
                val mateReply = mf.after.mateMoves().firstOrNull()
                when {
                    mateReply != null -> out.add(v.line(P.noLineMate, mapOf("reply" to say(mateReply.san))))
                    mf.leftHanging -> out.add(v.line(P.noLineHang, mapOf("piece" to pieceName(mf.piece.type), "sq" to mf.landed.algebraic)))
                    else -> {
                        val o = outcome(v, me, opp, mf, line, evalBefore, evalAfter, context, skipMaterial = false, r1Mated = false)
                        out.add(if (o != null) v.line(P.noLineEval, mapOf("outcome" to o)) else v.line(P.noLineGeneric))
                    }
                }
            }
        }
        out.add(tail(v, fenBefore, solution, attempt))
        return finish(out)
    }

    /** The clause after "If you play X, he answers Y –". Second = it already talked about material. */
    private fun replyClause(v: Voice, mine: MoveFacts, r: MoveFacts, goal: Goal): Pair<String?, Boolean> {
        val pieceN = pieceName(r.piece.type)
        if (r.mate) return v.clause(if (r.mateKind == "backrank") P.rBackRankMate else P.rMateNow) to false
        r.discoveredCheck?.let { d ->
            if (d.sq != r.landed) return v.clause(P.rDiscCheck, mapOf("disc" to d.name, "piece" to pieceN)) to false
        }
        if (r.fork.size >= 2 && !r.leftHanging) {
            val f = r.fork
            return if (f[0].type == 'k') {
                v.clause(P.rForkKing, mapOf("piece" to pieceN, "t2" to f[1].name, "sq2" to f[1].at)) to true
            } else {
                v.clause(P.rFork, mapOf("piece" to pieceN, "t1" to f[0].name, "sq1" to f[0].at, "t2" to f[1].name, "sq2" to f[1].at)) to true
            }
        }
        r.newLine?.let { l ->
            val bank = if (l.kind == LineKind.SKEWER) P.rSkewer else P.rPin
            return v.clause(bank, mapOf("t1" to l.front.name, "sq1" to l.front.at, "t2" to l.back.name, "sq2" to l.back.at)) to true
        }
        r.discoveredAttack?.let { (d, t) ->
            return v.clause(P.rDiscAttack, mapOf("disc" to d.name, "piece" to pieceN, "t1" to t.name, "sq1" to t.at)) to true
        }
        if (r.captured != null) {
            val vars = mapOf("t1" to pieceName(r.captured), "sq1" to r.to.algebraic)
            val free = r.before.attackers(r.to, mine.mover).isEmpty() || value(r.captured) > value(r.type)
            return v.clause(if (free) P.rTakesHanging else P.rCapture, vars) to true
        }
        if (r.check) return v.clause(P.rCheck) to false
        return v.clause(if (goal == Goal.DRAW) P.rQuietDefend else P.rQuiet) to false
    }

    /** What it all comes to, as a clause ("the win is gone", "you lose the rook"), or null. */
    private fun outcome(
        v: Voice, me: PieceColor, opp: PieceColor, mine: MoveFacts, line: PlayedLine,
        before: Eval?, after: Eval?, ctx: CoachContext, skipMaterial: Boolean, r1Mated: Boolean,
    ): String? {
        val end = line.end
        val myWhite = me == PieceColor.WHITE
        if (line.plies.isNotEmpty() && end.isMate()) {
            return if (r1Mated) null else v.clause(P.oMatedNow)
        }
        after?.mateFor(myWhite)?.let { n -> if (n < 0) return v.clause(P.oMated, CoachText.counts(-n)) }
        if (line.plies.isNotEmpty() && end.isStalemate()) {
            return if (ctx.goal == Goal.DRAW && end.turn == me) null else v.clause(P.oStalemateSave)
        }
        if (line.perpetualBy(opp)) return v.clause(P.oPerpetual)
        if (line.plies.any { it.mover == opp && it.promo != null }) return v.clause(P.oPromotes)

        val net = line.netFor(me) + mine.gain
        val lost = line.biggestLoss(me)
        if (!skipMaterial && lost != null && value(lost) >= 3 && net <= -(value(lost) - 1)) {
            return v.clause(P.oLosePiece, mapOf("t1" to pieceName(lost)))
        }
        if (after != null && after.known) {
            val s = after.forSide(myWhite)
            val wasGood = before == null || !before.known || before.forSide(myWhite) >= 150
            when {
                s <= -150 -> return v.clause(P.oLosing)
                ctx.goal == Goal.DRAW -> if (s <= -60) return v.clause(P.oWorse)
                s <= -50 -> return v.clause(P.oWorse)
                s < 150 && wasGood -> return v.clause(P.oWinGone)
            }
        }
        if (!skipMaterial && net <= -1) {
            val amt = if (net == -1) "a pawn" else "${num(-net)} points"
            return v.clause(P.oLoseMaterial, mapOf("amount" to amt))
        }
        return null
    }

    private fun tail(v: Voice, fen: String, solution: String?, attempt: Int): String = when {
        attempt <= 1 -> v.line(P.tail1)
        attempt == 2 -> {
            val h = solution?.let { hintCore(fen, it, 1) }
            if (h != null) v.line(P.tail2, mapOf("hint" to h)) else v.line(P.tail2Plain)
        }
        else -> {
            val sol = solution?.let { s -> Board.of(fen)?.find(s)?.san ?: s }
            if (sol != null) v.line(P.tail3, mapOf("sol" to say(sol))) else v.line(P.tail3Plain)
        }
    }

    // ═══════════════════════════════════════════════════════════════════════════ right move

    /**
     * Why the right move works. [reply] = the opponent's answer if known; [isKey] = an important move
     * (stronger praise); [nextBest] = the solver's next move(s) in the solution, if any.
     */
    fun rightMove(
        fenBefore: String,
        played: String,
        reply: String?,
        isKey: Boolean,
        nextBest: List<String>?,
        context: CoachContext,
    ): String {
        val b = Board.of(fenBefore)
        val m = b?.find(played)
        val me = b?.turn ?: PieceColor.WHITE
        val v = voice("right|$fenBefore|$played", me, context)
        v.vars["move"] = say(m?.san ?: played)
        val out = ArrayList<String>()
        out.add(v.line(if (isKey) P.praiseKey else P.praiseNormal))
        if (b == null || m == null) return finish(out)

        val mf = MoveFacts(b, m)
        val rf = reply?.let { r -> mf.after.find(r)?.let { MoveFacts(mf.after, it) } }
        rf?.let { v.vars["reply"] = say(it.san) }
        val pieceN = pieceName(mf.piece.type)
        v.vars["piece"] = pieceN
        val reasons = ArrayList<String>()
        var replySaid = false

        // the solver's next move, applied after the reply (for "next comes mate" and deflections)
        val nextFacts = if (rf != null) nextBest?.firstOrNull()?.let { n -> rf.after.find(n)?.let { MoveFacts(rf.after, it) } } else null

        when {
            mf.mate -> reasons.add(v.line(when (mf.mateKind) { "smothered" -> P.wSmothered; "backrank" -> P.wBackRank; else -> P.wMate }))
            mf.stalemate && context.goal == Goal.DRAW -> reasons.add(v.line(P.wStalemateDraw))
            rf != null && rf.stalemate && context.goal == Goal.DRAW -> { reasons.add(v.line(P.wStalemateAfterReply)); replySaid = true }
            else -> {
                if (mf.promo != null) reasons.add(v.line(if (mf.promo == 'q') P.wPromote else P.wUnderPromote, mapOf("promo" to pieceName(mf.promo))))
                val sacrificed = !mf.check && mf.leftHanging && value(mf.type) >= 3 && mf.gain < value(mf.type) ||
                    (rf != null && rf.to == mf.landed && rf.captured != null && value(rf.captured) > mf.gain)
                if (sacrificed && rf != null && rf.to == mf.landed && rf.captured != null) {
                    val guarded = mf.after.attacksFrom(rf.from).toSet()
                    when {
                        rf.type == 'k' -> reasons.add(v.line(P.wDecoy, mapOf("sq" to mf.landed.algebraic)))
                        nextFacts != null && nextFacts.to in guarded ->
                            reasons.add(v.line(P.wDeflect, mapOf("t1" to pieceName(rf.type), "sq" to nextFacts.to.algebraic)))
                        else -> reasons.add(v.line(P.wSacrifice))
                    }
                } else if (sacrificed) reasons.add(v.line(P.wSacrifice))

                val f = mf.fork
                if (f.size >= 2) {
                    reasons.add(if (f[0].type == 'k') v.line(P.wForkKing, mapOf("t2" to f[1].name, "sq2" to f[1].at))
                                else v.line(P.wFork, mapOf("t1" to f[0].name, "sq1" to f[0].at, "t2" to f[1].name, "sq2" to f[1].at)))
                }
                mf.discoveredCheck?.takeIf { it.sq != mf.landed }?.let { reasons.add(v.line(P.wDiscCheck, mapOf("disc" to it.name))) }
                mf.newLine?.let { l ->
                    reasons.add(v.line(if (l.kind == LineKind.SKEWER) P.wSkewer else P.wPin,
                        mapOf("t1" to l.front.name, "sq1" to l.front.at, "t2" to l.back.name, "sq2" to l.back.at)))
                }
                mf.discoveredAttack?.let { (d, t) -> reasons.add(v.line(P.wDiscAttack, mapOf("disc" to d.name, "t1" to t.name, "sq1" to t.at))) }
                if (mf.captured != null) {
                    val free = b.attackers(mf.to, me.other()).isEmpty()
                    reasons.add(v.line(if (free) P.wCaptureFree else P.wCapture, mapOf("t1" to pieceName(mf.captured), "sq1" to mf.to.algebraic)))
                }
                if (mf.check && mf.mateThreat == null && f.firstOrNull()?.type != 'k') reasons.add(v.line(if (mf.replies == 1) P.wCheckOnly else P.wCheckForcing))
                mf.mateThreat?.let { t -> reasons.add(v.line(P.wThreatMate, mapOf("threat" to say(t.san), "threatSq" to t.to.algebraic))) }
                mf.winsNext?.takeIf { mf.captured == null && f.isEmpty() }?.let { t -> reasons.add(v.line(P.wThreatPiece, mapOf("t1" to t.name, "sq1" to t.at))) }
                mf.passer?.let { p ->
                    var s = v.line(P.wPasser, CoachText.counts(p.steps))
                    if (p.unstoppable) s += " " + v.line(P.wPasserFree)
                    reasons.add(s)
                }
                if (mf.takesOpposition) reasons.add(v.line(P.wOpposition))
                else if (!mf.check && mf.captured == null && mf.after.pawnEnding && mf.replies <= 3 && mf.type != 'p') reasons.add(v.line(P.wZugzwang))
                if (mf.castle) reasons.add(v.line(P.wCastle))
                if (context.mode == CoachMode.OPENING) {
                    if (v.vars.containsKey("topic") && isKey) reasons.add(v.line(P.wOpeningBook))
                    if (mf.developsPiece) reasons.add(v.line(P.wDevelop)) else if (mf.centrePawn) reasons.add(v.line(P.wCentre))
                }
                mf.defended?.let { d -> reasons.add(v.line(P.wDefends, mapOf("t1" to d.name, "sq1" to d.at))) }
                if (reasons.isEmpty()) reasons.add(v.line(P.wQuiet))
            }
        }
        out.addAll(reasons.take(2))

        if (rf != null && !replySaid && !mf.mate) {
            out.add(v.line(when {
                rf.to == mf.landed && rf.captured != null -> P.replyTakes
                mf.replies == 1 -> P.replyForced
                else -> P.replyNormal
            }))
        }
        val next = nextFacts ?: nextBest?.firstOrNull()?.let { n -> mf.after.find(n)?.let { MoveFacts(mf.after, it) } }
        when {
            next != null && next.mate -> out.add(v.line(P.nextMate, mapOf("next" to say(next.san))))
            !nextBest.isNullOrEmpty() && !mf.mate -> out.add(v.line(P.nextMove))
        }
        return finish(out)
    }

    // ═══════════════════════════════════════════════════════════════════════════ finished, hint, eval

    /** The closing words: how it went ([score] 0-100), the time, the main line in words, the key idea. */
    fun finished(context: CoachContext, score: Int, seconds: Int, mainLine: List<String>, keyIdea: String?): String {
        val v = voice("done|${mainLine.joinToString(" ")}|$score|${context.mode}", PieceColor.WHITE, context)
        val out = ArrayList<String>()
        out.add(v.line(when { score >= 90 -> P.finishGreat; score >= 60 -> P.finishGood; else -> P.finishWeak }))
        when {
            seconds in 1..30 -> out.add(v.line(P.finishFast, CoachText.counts(seconds)))
            seconds >= 300 -> out.add(v.line(P.finishSlow, mapOf("n" to num(seconds / 60))))
        }
        val moves = mainLine.map { it.trim() }.filter { it.isNotEmpty() && !Regex("^\\d+\\.+$").matches(it) }.map { say(it) }
        if (moves.isNotEmpty()) out.add(v.line(P.finishLine, mapOf("line" to list(moves.take(10)))))
        keyIdea?.trim()?.trimEnd('.')?.takeIf { it.isNotEmpty() }?.let { out.add(v.line(P.finishIdea, mapOf("idea" to it))) }
        return finish(out)
    }

    /** A hint for [bestMove]: level 1 = the kind of idea, 2 = which piece, 3 = the square. */
    fun hint(fen: String, bestMove: String, level: Int): String {
        val b = Board.of(fen) ?: return "Look for the most forcing move."
        val m = b.find(bestMove) ?: return "Look for the most forcing move."
        val v = voice("hint|$fen|$bestMove|$level", b.turn, null)
        val mf = MoveFacts(b, m)
        val s = when {
            level <= 1 -> capFirst(hintCore(fen, bestMove, 1) ?: "look for the most forcing move.")
            level == 2 -> v.line(P.hintPiece, mapOf("piece" to pieceName(mf.piece.type), "sq" to mf.from.algebraic))
            else -> v.line(P.hintSquare, mapOf("piece" to pieceName(mf.piece.type), "sq" to (if (mf.castle) mf.landed else mf.to).algebraic))
        }
        return clean(s)
    }

    /** The idea category of [bestMove], lower-case, ending with a full stop. */
    private fun hintCore(fen: String, bestMove: String, level: Int): String? {
        val b = Board.of(fen) ?: return null
        val m = b.find(bestMove) ?: return null
        val mf = MoveFacts(b, m)
        val v = voice("hintcore|$fen|$bestMove|$level", b.turn, null)
        val bank = when {
            mf.mate -> P.hintMate
            mf.stalemate -> P.hintStalemate
            !mf.mate && mf.after.legal.any { Board.of(it.after).isStalemate() } -> P.hintStalemate
            mf.promo != null -> P.hintPromote
            mf.fork.size >= 2 -> P.hintFork
            mf.newLine?.kind == LineKind.SKEWER -> P.hintSkewer
            mf.newLine != null -> P.hintPin
            !mf.check && mf.leftHanging && value(mf.type) >= 3 && mf.gain < value(mf.type) -> P.hintSacrifice
            mf.check -> P.hintCheck
            mf.captured != null -> P.hintCapture
            mf.type == 'k' && mf.takesOpposition -> P.hintOpposition
            mf.type == 'k' -> P.hintKing
            else -> P.hintQuiet
        }
        return v.clause(bank)
    }

    /**
     * An engine score in words: "the position is equal", "White is a little better", "Black is winning",
     * "White mates in three". With [personal] the solver's side is "you" ("you are winning").
     */
    fun evalWords(e: Eval, solverIsWhite: Boolean, personal: Boolean = false): String {
        fun who(white: Boolean) = if (personal && white == solverIsWhite) "you" else sideName(white)
        fun fix(s: String, white: Boolean) =
            if (personal && white == solverIsWhite) s.replace("you is", "you are").replace("you mates", "you mate") else s
        val m = e.mate
        if (m != null) {
            if (m == 0) return "it is checkmate"
            val white = m > 0
            val t = if (abs(m) == 1) P.evalMateOne else P.evalMate
            return fix(t.replace("{side}", who(white)).replace("{n}", num(abs(m))), white)
        }
        val cp = e.cp ?: return "the position is unclear"
        val a = abs(cp)
        val white = cp > 0
        val t = when {
            a <= 30 -> return P.evalEqual
            a <= 90 -> P.evalSlight
            a <= 200 -> P.evalClear
            a <= 600 -> P.evalWinning
            else -> P.evalCrushing
        }
        return fix(t.replace("{side}", who(white)), white)
    }
}
