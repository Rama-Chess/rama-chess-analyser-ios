package com.ramachess.app.engine.review

import com.ramachess.app.engine.MoveQuality
import com.ramachess.app.engine.PieceColor
import com.ramachess.app.engine.coach.LineFact
import com.ramachess.app.engine.coach.LineKind
import com.ramachess.app.engine.coach.PlayedLine
import com.ramachess.app.engine.coach.other
import com.ramachess.app.engine.coach.Board
import com.ramachess.app.engine.coach.CoachNarrator
import com.ramachess.app.engine.coach.CoachText
import com.ramachess.app.engine.coach.Eval
import com.ramachess.app.engine.coach.MoveFacts
import com.ramachess.app.engine.coach.SanWords
import com.ramachess.app.engine.coach.value
import com.ramachess.app.i18n.t

/**
 * The Rama Chess coach for Game Review: one short headline per move ("Nf3 is the best move") and a
 * sentence or two saying why, in our own words. Reads the board with the offline coach's eyes
 * ([Board], [MoveFacts]) - no AI call, works offline. Same move = same words (seeded pick).
 */
object ReviewCoach {

    fun gradeName(q: MoveQuality): String = t(q.label)

    /** "Nf3 is the best move", "Qxb7 is a blunder". */
    fun headline(m: ReviewedMove): String = when (m.quality) {
        MoveQuality.BRILLIANT -> t("{0} is brilliant!!", m.san)
        MoveQuality.GREAT -> t("{0} is a great move!", m.san)
        MoveQuality.BEST -> t("{0} is the best move", m.san)
        MoveQuality.EXCELLENT -> t("{0} is excellent", m.san)
        MoveQuality.GOOD -> t("{0} is good", m.san)
        MoveQuality.BOOK -> t("{0} is a book move", m.san)
        MoveQuality.INACCURACY -> t("{0} is an inaccuracy", m.san)
        MoveQuality.MISTAKE -> t("{0} is a mistake", m.san)
        MoveQuality.MISSED_WIN -> t("{0} misses the win", m.san)
        MoveQuality.BLUNDER -> t("{0} is a blunder", m.san)
    }

    private fun side(white: Boolean) = if (white) t("White") else t("Black")
    private fun words(san: String) = SanWords.words(san)
    private fun pick(seed: String, vararg options: String): String = CoachText.pick(options.toList(), CoachText.hash(seed))

    /** Why the move got its grade, and what was better. */
    fun explain(m: ReviewedMove, opening: String?): String {
        val b = Board.of(m.fenBefore)
        val lm = b?.find(m.uci)
        val f = if (b != null && lm != null) runCatching { MoveFacts(b, lm) }.getOrNull() else null
        val me = side(m.white); val opp = side(!m.white)
        val seed = m.fenBefore + m.uci
        val out = ArrayList<String>()
        when (m.quality) {
            MoveQuality.BOOK -> {
                out.add(pick(seed, t("A well-known opening move."), t("Straight from opening theory."), t("This is the main road of the opening.")))
                if (!opening.isNullOrBlank()) out.add(t("The opening is the {0}.", opening))
            }
            MoveQuality.BRILLIANT -> {
                val piece = f?.let { CoachText.pieceName(it.piece.type) } ?: t("piece")
                out.add(t("{0} gives up the {1} on purpose - and it works.", me, piece))
                why(f)?.let { out.add(it) }
                // owner nov12: Brilliant may now be a sound sacrifice that is not the single best move - never claim "strongest".
                out.add(t("Hard to see and fully sound. A move to remember."))
            }
            MoveQuality.GREAT -> {
                out.add(pick(seed, t("The one move that keeps everything together."), t("Only this move holds the position - well found."), t("A key moment, and {0} finds it.", me)))
                why(f)?.let { out.add(it) }
            }
            MoveQuality.BEST, MoveQuality.EXCELLENT, MoveQuality.GOOD -> {
                why(f)?.let { out.add(it) } ?: out.add(quiet(f, seed))
                if (m.quality == MoveQuality.GOOD) bestTip(m)?.let { out.add(t("Even stronger was {0}.", it)) }
            }
            MoveQuality.INACCURACY, MoveQuality.MISTAKE, MoveQuality.BLUNDER, MoveQuality.MISSED_WIN -> {
                if (m.quality == MoveQuality.MISSED_WIN) out.add(t("{0} had a winning chance here and lets it slip.", me))
                problem(m, f, opp)?.let { out.add(it) }
                bestTip(m)?.let { best ->
                    val bf = bestFacts(m)
                    val reason = why(bf)
                    out.add(if (reason != null) t("Better was {0}. {1}", best, reason) else t("Better was {0}.", best))
                }
            }
        }
        m.after?.let { a ->
            if (m.quality != MoveQuality.BOOK) out.add(CoachText.capFirst(CoachNarrator.evalWords(Eval(a.cp?.takeIf { kotlin.math.abs(it) < PosEval.MATED_CP }, a.mate), true)) + ".")
        }
        return out.filter { it.isNotBlank() }.joinToString(" ") { s -> s.trim().let { if (it.last() in ".!?") it else "$it." } }
    }

    /** What the move does, if it does something a coach would name. */
    private fun why(f: MoveFacts?): String? {
        if (f == null) return null
        val piece = CoachText.pieceName(f.piece.type)
        return when {
            f.mate -> t("It is checkmate.")
            f.fork.size >= 2 -> t("The {0} forks the {1} and the {2}.", piece, CoachText.pieceName(f.fork[0].type), CoachText.pieceName(f.fork[1].type))
            f.discoveredCheck != null -> t("It uncovers a check from the {0}.", f.discoveredCheck!!.name)
            f.mateThreat != null -> t("It threatens mate on the next move.")
            f.newLine != null -> t("It pins the {0} to the {1}.", f.newLine!!.front.name, f.newLine!!.back.name)
            f.captured != null && value(f.captured) >= 3 -> t("It wins the {0}.", CoachText.pieceName(f.captured))
            f.winsNext != null -> t("It attacks the loose {0} on {1}.", f.winsNext!!.name, f.winsNext!!.at)
            f.promo != null -> t("The pawn becomes a new {0}.", CoachText.pieceName(f.promo))
            f.check -> t("It gives check and keeps the initiative.")
            f.captured != null -> t("It takes the {0}.", CoachText.pieceName(f.captured))
            else -> null
        }
    }

    private fun quiet(f: MoveFacts?, seed: String): String = when {
        f == null -> t("A solid move.")
        f.castle -> t("Castling: the king goes to safety and the rook joins the game.")
        f.developsPiece -> t("Develops a piece toward the centre.")
        f.centrePawn -> t("A pawn takes space in the centre.")
        f.defended != null -> t("It protects the {0} on {1}.", f.defended!!.name, f.defended!!.at)
        f.passer != null -> t("Pushes the passed pawn.")
        else -> pick(seed, t("A calm, useful move."), t("Keeps the position in good shape."), t("Improves the position quietly."))
    }

    private fun problem(m: ReviewedMove, f: MoveFacts?, opp: String): String? {
        val a = m.after
        if (a?.mate != null && a.mate != 0 && (a.mate > 0) != m.white) return t("Now {0} has a forced mate in {1}.", opp, kotlin.math.abs(a.mate))
        if (f != null && f.leftHanging && value(f.type) >= 3) return t("It leaves the {0} on {1} unprotected.", CoachText.pieceName(f.piece.type), f.landed.algebraic)
        val reply = a?.best
        if (reply != null) {
            val rb = Board.of(m.fenAfter)
            val r = rb?.find(reply)
            if (r != null) {
                val rf = runCatching { MoveFacts(rb, r) }.getOrNull()
                if (rf != null && (rf.captured != null && value(rf.captured) >= 3 || rf.fork.size >= 2 || rf.mate)) return t("It allows {0}.", words(r.san))
            }
        }
        return null
    }

    /** The better move in words, or null if the played move was the engine's choice. */
    fun bestTip(m: ReviewedMove): String? {
        val best = m.bestUci ?: return null
        if (ReviewGrader.sameMove(best, m.uci)) return null
        return bestSan(m)?.let { words(it) }
    }

    fun bestSan(m: ReviewedMove): String? {
        val best = m.bestUci ?: return null
        return Board.of(m.fenBefore)?.find(best)?.san
    }

    private fun bestFacts(m: ReviewedMove): MoveFacts? {
        val best = m.bestUci ?: return null
        val b = Board.of(m.fenBefore) ?: return null
        val lm = b.find(best) ?: return null
        return runCatching { MoveFacts(b, lm) }.getOrNull()
    }

    /** The engine's line from [fen] in SAN ("Nf3 Nc6 Bb5"), at most [max] moves. */
    fun lineSan(fen: String, pv: List<String>, max: Int = 6): String {
        var b = Board.of(fen) ?: return ""
        val out = ArrayList<String>()
        for (u in pv.take(max)) {
            val m = b.find(u) ?: break
            out.add(m.san)
            b = Board.of(m.after.getFen()) ?: break
        }
        return out.joinToString(" ")
    }

    /** One move of an engine line played out: its UCI, SAN and the position after it. */
    data class LineStep(val uci: String, val san: String, val fenAfter: String)

    /** The engine's line from [fen] as playable steps (Explain mode), at most [max] moves. */
    fun lineSteps(fen: String, pv: List<String>, max: Int = 6): List<LineStep> {
        var b = Board.of(fen) ?: return emptyList()
        val out = ArrayList<LineStep>()
        for (u in pv.take(max)) {
            val m = b.find(u) ?: break
            val after = m.after.getFen()
            out.add(LineStep(u, m.san, after))
            b = Board.of(after) ?: break
        }
        return out
    }

    /** What one move of a line does, in a sentence (Explain mode: "Explaining e5"). */
    fun describe(fenBefore: String, uci: String): String {
        val b = Board.of(fenBefore) ?: return ""
        val lm = b.find(uci) ?: return ""
        val f = runCatching { MoveFacts(b, lm) }.getOrNull()
        return why(f) ?: quiet(f, fenBefore + uci)
    }

    // ═══════════════════════════════════════════════════════════════ Explain mode (owner nov03)
    // "In clicking Explain: show arrows + commentary - why this move is brilliant / blunder. Explain properly with
    // arrows." The engine line after the move is played out step by step; every step has its position, its arrows
    // (played = yellow, best = green, the opponent's threat / refutation = red, our idea = blue) and a sentence that
    // says WHY, from simple tactic detection (hanging piece, fork, pin, skewer, mate threat, material at the end).

    enum class ArrowKind { PLAYED, BEST, THREAT, IDEA }
    data class ExArrow(val uci: String, val kind: ArrowKind)
    enum class StepKind { WHY, LINE, BETTER }

    /** One page of Explain: the position to show, the move that led to it (slides in), its arrows and words. */
    data class ExplainStep(
        val kind: StepKind, val fen: String, val lastUci: String?, val san: String?,
        val title: String, val text: String, val arrows: List<ExArrow>,
    )

    private val BAD = setOf(MoveQuality.INACCURACY, MoveQuality.MISTAKE, MoveQuality.BLUNDER, MoveQuality.MISSED_WIN)

    private fun colorOf(white: Boolean) = if (white) PieceColor.WHITE else PieceColor.BLACK
    private fun facts(fen: String, uci: String): MoveFacts? {
        val b = Board.of(fen) ?: return null
        val lm = b.find(uci) ?: return null
        return runCatching { MoveFacts(b, lm) }.getOrNull()
    }
    private fun sentence(s: String) = s.trim().let { if (it.isEmpty() || it.last() in ".!?") it else "$it." }
    private fun cap(s: String) = CoachText.capFirst(s)
    private fun evalSentence(a: PosEval?): String? =
        a?.let { cap(CoachNarrator.evalWords(Eval(it.cp?.takeIf { c -> kotlin.math.abs(c) < PosEval.MATED_CP }, it.mate), true)) + "." }

    /** "a pawn", "two pawns", "a piece" ... for a material swing of [n] points. */
    fun material(n: Int): String = when {
        n <= 0 -> t("nothing")
        n == 1 -> t("a pawn")
        n == 2 -> t("two pawns")
        n == 3 -> t("a piece")
        n == 4 -> t("a piece and a pawn")
        n == 5 -> t("a rook's worth")
        n in 6..8 -> t("{0} points of material", n)
        else -> t("a queen's worth")
    }

    /** What a move does, as a coach says it - up to three facts ("it takes the knight on d5", "the queen forks ..."). */
    internal fun tactics(f: MoveFacts): List<String> {
        val out = ArrayList<String>()
        val piece = CoachText.pieceName(f.piece.type)
        if (f.mate) {
            out.add(when (f.mateKind) { "smothered" -> t("it is a smothered mate"); "backrank" -> t("it is mate on the back rank"); else -> t("it is checkmate") })
            return out
        }
        f.captured?.let { out.add(t("it takes the {0} on {1}", CoachText.pieceName(it), f.to.algebraic)) }
        f.promo?.let { out.add(t("the pawn becomes a new {0}", CoachText.pieceName(it))) }
        if (f.fork.size >= 2) out.add(t("the {0} forks the {1} and the {2}", piece, f.fork[0].name, f.fork[1].name))
        f.discoveredCheck?.let { out.add(t("it uncovers a check from the {0}", it.name)) }
        f.newLine?.let { l ->
            out.add(when (l.kind) {
                LineKind.PIN_ABSOLUTE -> t("the {0} on {1} is now pinned to the king and cannot move", l.front.name, l.front.at)
                LineKind.PIN_RELATIVE -> t("it pins the {0} on {1} to the {2}", l.front.name, l.front.at, l.back.name)
                LineKind.SKEWER -> t("it skewers the {0}: when it moves, the {1} behind it falls", l.front.name, l.back.name)
            })
        }
        if (f.fork.size < 2 && f.discoveredCheck == null) f.discoveredAttack?.let { (a, tg) -> out.add(t("the {0} behind it now hits the {1} on {2}", a.name, tg.name, tg.at)) }
        f.mateThreat?.let { mt -> out.add(t("it threatens mate with {0}", words(mt.san))) }
        f.winsNext?.takeIf { w -> f.fork.none { it.sq == w.sq } && f.newLine == null }?.let { out.add(t("it attacks the {0} on {1}", it.name, it.at)) }
        if (f.leftHanging && value(f.type) >= 3 && (f.captured == null || value(f.captured) < value(f.type)))
            out.add(t("the {0} can be taken on {1}", piece, f.landed.algebraic))
        if (out.isEmpty() && f.check) out.add(t("it gives check"))
        return out.take(3)
    }

    private fun joined(parts: List<String>): String = when (parts.size) {
        0 -> ""
        1 -> parts[0]
        else -> parts.dropLast(1).joinToString(", ") + " " + t("and") + " " + parts.last()
    }

    /** A piece of [c] pinned on [b] (why it cannot run away or defend). */
    private fun pinnedOf(b: Board, c: PieceColor): LineFact? =
        b.lines(c.other()).firstOrNull { it.kind != LineKind.SKEWER && it.front.piece.color == c && value(it.front.type) >= 3 }

    private fun arrowFor(moverWhite: Boolean, me: Boolean) = if (moverWhite == me) ArrowKind.IDEA else ArrowKind.THREAT

    /**
     * The whole Explain for move [m]: a WHY page (the idea or the problem), then the engine's line after the move one
     * move at a time, then - when the engine wanted something else - the better move with its follow-up.
     */
    fun explainSteps(m: ReviewedMove, maxLine: Int = 6): List<ExplainStep> {
        val me = m.white; val meName = side(me); val oppName = side(!me)
        val myColor = colorOf(me)
        val line = lineSteps(m.fenAfter, m.after?.pv ?: emptyList(), maxLine)
        val bad = m.quality in BAD
        val best = m.bestUci?.takeIf { !ReviewGrader.sameMove(it, m.uci) }
        val bestSanText = bestSan(m)
        val f = facts(m.fenBefore, m.uci)
        val moveW = words(m.san)
        val out = ArrayList<ExplainStep>()

        // material over "played move + engine line", for the mover
        val played = Board.of(m.fenBefore)?.let { runCatching { PlayedLine(it, listOf(m.uci) + line.map { s -> s.uci }) }.getOrNull() }
        val net = played?.netFor(myColor) ?: 0
        val oppMate = m.after?.mate?.takeIf { it != 0 && (it > 0) != me }
        val myMate = m.after?.mate?.takeIf { it != 0 && (it > 0) == me }

        // ── 1. WHY
        val why = ArrayList<String>()
        val reply = line.getOrNull(0)
        val rf = reply?.let { facts(m.fenAfter, it.uci) }
        when {
            bad -> {
                if (m.quality == MoveQuality.MISSED_WIN) why.add(t("{0} had a winning chance here and lets it slip.", meName))
                if (oppMate != null && reply != null) {
                    why.add(t("After {0}, {1} has a forced mate in {2}, starting with {3}.", moveW, oppName, kotlin.math.abs(oppMate), words(reply.san)))
                } else if (reply != null && rf != null) {
                    val tac = tactics(rf)
                    why.add(if (tac.isNotEmpty()) t("After {0}, {1} plays {2}: {3}.", moveW, oppName, words(reply.san), joined(tac))
                            else t("After {0}, {1} answers {2}.", moveW, oppName, words(reply.san)))
                    pinnedOf(rf.after, myColor)?.let { p -> why.add(t("The {0} on {1} is pinned by the {2}, so it cannot get away.", p.front.name, p.front.at, p.attacker.name)) }
                    if (net < 0) why.add(t("In this line {0} loses {1}.", meName, material(-net)))
                }
                if (f != null && f.leftHanging && value(f.type) >= 3 && why.none { it.contains(f.landed.algebraic) })
                    why.add(t("The {0} on {1} has too few defenders.", CoachText.pieceName(f.piece.type), f.landed.algebraic))
                if (why.isEmpty() || (why.size == 1 && m.quality == MoveQuality.MISSED_WIN)) why.add(t("It makes {0}'s position worse.", meName))
                if (bestSanText != null && best != null) why.add(t("Better was {0} - see the last step.", words(bestSanText)))
            }
            m.quality == MoveQuality.BRILLIANT -> {
                val sac = f?.let { CoachText.pieceName(it.piece.type) } ?: t("piece")
                why.add(t("{0} gives up the {1} on purpose.", meName, sac))
                if (reply != null) {
                    val nx = line.getOrNull(1)
                    val nt = (nx?.let { s -> facts(reply.fenAfter, s.uci)?.let { tactics(it) } } ?: emptyList()).filterNot { nx?.san?.contains('+') == true && it == t("it gives check") }
                    why.add(if (nx != null && nt.isNotEmpty()) t("If {0} plays {1}, then {2}: {3}.", oppName, words(reply.san), words(nx.san), joined(nt))
                            else if (nx != null) t("If {0} plays {1}, {2} follows and the attack goes on.", oppName, words(reply.san), words(nx.san))
                            else t("The best defence is {0}, and the attack goes on.", words(reply.san)))
                }
                why.add(when {
                    myMate != null -> t("The line ends in a forced mate in {0}.", kotlin.math.abs(myMate))
                    played?.plies?.lastOrNull()?.mate == true -> t("The line ends in checkmate.")
                    net > 0 -> t("At the end {0} is {1} up - the sacrifice pays back with interest.", meName, material(net))
                    else -> t("The material does not come back at once, but the attack is worth more.")
                })
            }
            m.quality == MoveQuality.GREAT -> {
                why.add(t("{0} is the only move that keeps the position together.", cap(moveW)))
                m.before?.second?.let { s2 -> Board.of(m.fenBefore)?.find(s2)?.let { why.add(t("The next best try, {0}, is clearly weaker.", words(it.san))) } }
                f?.let { tactics(it) }?.takeIf { it.isNotEmpty() }?.let { why.add(cap(joined(it))) }
            }
            else -> {
                val tac = f?.let { tactics(it) } ?: emptyList()
                why.add(if (tac.isNotEmpty()) cap(joined(tac)) else quiet(f, m.fenBefore + m.uci))
                if (reply != null) why.add(t("The engine's line: {0}.", lineSan(m.fenAfter, line.map { it.uci }, 4)))
                if (bestSanText != null && best != null && m.quality == MoveQuality.GOOD) why.add(t("Even stronger was {0} - see the last step.", words(bestSanText)))
            }
        }
        out.add(ExplainStep(StepKind.WHY, m.fenAfter, m.uci, m.san, headline(m), why.joinToString(" ") { sentence(it) },
            buildList {
                add(ExArrow(m.uci, ArrowKind.PLAYED))
                reply?.let { add(ExArrow(it.uci, ArrowKind.THREAT)) }   // the opponent's answer / threat
            }))

        // ── 2. the line, one move at a time
        var fen = m.fenAfter
        line.forEachIndexed { i, s ->
            val moverWhite = if (i % 2 == 0) !me else me
            val sf = facts(fen, s.uci)
            val parts = ArrayList<String>()
            // "with check" is already in the move's words
            val tac = (sf?.let { tactics(it) } ?: emptyList()).filterNot { s.san.contains('+') && it == t("it gives check") }
            parts.add(if (tac.isNotEmpty()) t("{0} plays {1}: {2}.", side(moverWhite), words(s.san), joined(tac)) else t("{0} plays {1}.", side(moverWhite), words(s.san)))
            if (sf != null && tac.isEmpty() && (sf.castle || sf.developsPiece || sf.centrePawn || sf.defended != null || sf.passer != null)) parts.add(quiet(sf, fen + s.uci))
            val next = line.getOrNull(i + 1)
            if (next != null) {
                val nf = facts(s.fenAfter, next.uci)
                if (nf != null && (nf.mate || nf.fork.size >= 2 || nf.mateThreat != null || (nf.captured != null && value(nf.captured) >= 3)))
                    parts.add(t("Watch the arrow: {0} comes next.", words(next.san)))
            } else {
                parts.add(when {
                    sf?.mate == true -> t("{0} is checkmated.", side(!moverWhite))
                    net > 0 -> t("At the end of the line {0} is {1} up.", meName, material(net))
                    net < 0 && !bad -> t("{0} is {1} down for now, but the position pays for it.", meName, material(-net))
                    net < 0 -> t("At the end of the line {0} has lost {1}.", meName, material(-net))
                    else -> t("The material is level at the end of the line.")
                })
                if (sf?.mate != true) evalSentence(m.after)?.let { parts.add(it) }
            }
            out.add(ExplainStep(StepKind.LINE, s.fenAfter, s.uci, s.san, t("Line: {0}", s.san), parts.joinToString(" ") { sentence(it) },
                buildList {
                    add(ExArrow(s.uci, arrowFor(moverWhite, me)))
                    next?.let { add(ExArrow(it.uci, arrowFor(!moverWhite, me))) }
                }))
            fen = s.fenAfter
        }

        // ── 3. the better move
        if (best != null && (bad || m.quality == MoveQuality.GOOD)) {
            val name = words(bestSanText ?: best)
            val bf = facts(m.fenBefore, best)
            val bpv = m.before?.pv?.takeIf { it.isNotEmpty() && ReviewGrader.sameMove(it[0], best) } ?: listOf(best)
            val bline = lineSteps(m.fenBefore, bpv, 3)
            val parts = ArrayList<String>()
            val bt = bf?.let { tactics(it) } ?: emptyList()
            parts.add(if (bt.isNotEmpty()) t("Better was {0}: {1}.", name, joined(bt)) else t("Better was {0}.", name))
            if (bt.isEmpty() && bf != null) parts.add(quiet(bf, m.fenBefore + best))
            bline.getOrNull(1)?.let { r ->
                val r2 = bline.getOrNull(2)
                parts.add(if (r2 != null) t("If {0} answers {1}, {2} goes on with {3}.", oppName, words(r.san), meName, words(r2.san))
                          else t("The best answer for {0} is {1}.", oppName, words(r.san)))
            }
            val bnet = Board.of(m.fenBefore)?.let { b -> runCatching { PlayedLine(b, bline.map { it.uci }).netFor(myColor) }.getOrNull() } ?: 0
            if (bnet > 0) parts.add(t("That wins {0}.", material(bnet)))
            evalSentence(m.before)?.let { parts.add(it) }
            out.add(ExplainStep(StepKind.BETTER, m.fenBefore, null, bestSanText, t("Better: {0}", bestSanText ?: best), parts.joinToString(" ") { sentence(it) },
                buildList {
                    add(ExArrow(best, ArrowKind.BEST))
                    bline.getOrNull(1)?.let { add(ExArrow(it.uci, ArrowKind.THREAT)) }
                    bline.getOrNull(2)?.let { add(ExArrow(it.uci, ArrowKind.IDEA)) }
                }))
        }
        return out
    }

    /** The summary bubble on top of the review. */
    fun summary(r: GameReport): String {
        val w = r.white; val bl = r.black
        val out = ArrayList<String>()
        out.add(when {
            r.game.result == "1-0" -> t("{0} won this game.", r.game.white)
            r.game.result == "0-1" -> t("{0} won this game.", r.game.black)
            r.game.result == "1/2-1/2" -> t("The game ended in a draw.")
            else -> t("Let's look at this game.")
        })
        val better = if (w.accuracy >= bl.accuracy) r.game.white to w else r.game.black to bl
        out.add(t("{0} played the more accurate chess ({1}%).", better.first, better.second.accuracy))
        val blunders = (w.counts[MoveQuality.BLUNDER] ?: 0) + (bl.counts[MoveQuality.BLUNDER] ?: 0)
        val bril = (w.counts[MoveQuality.BRILLIANT] ?: 0) + (bl.counts[MoveQuality.BRILLIANT] ?: 0)
        if (bril > 0) out.add(t("There is a brilliant move to find in it."))
        else if (blunders == 0) out.add(t("No blunders at all - a clean fight."))
        else out.add(t("{0} key moments decided it. Let's go through them.", r.keyMoments.size))
        return out.joinToString(" ")
    }

    /** First bubble, before move 1. */
    fun start(r: GameReport): String =
        r.game.opening?.let { t("{0} vs {1}. The opening: {2}. Tap Next to step through the game.", r.game.white, r.game.black, it) }
            ?: t("{0} vs {1}. Tap Next to step through the game.", r.game.white, r.game.black)
}
