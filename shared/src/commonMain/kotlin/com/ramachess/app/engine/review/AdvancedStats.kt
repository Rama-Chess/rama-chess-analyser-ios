package com.ramachess.app.engine.review

import com.ramachess.app.engine.MoveQuality
import com.ramachess.app.engine.coach.Board
import com.ramachess.app.engine.coach.MoveFacts
import com.ramachess.app.engine.coach.other
import com.ramachess.app.engine.coach.value
import com.ramachess.app.i18n.t

/*
 * "Advanced Stats" of a review (owner, nov03): one grade icon per player for Opening, Tactics,
 * Strategy (and Endgame when the game got there), each with the reasons in plain words, built from
 * our own grades per phase. Pure - unit tested.
 */

enum class StatArea(val label: String) { OPENING("Opening"), TACTICS("Tactics"), STRATEGY("Strategy"), ENDGAME("Endgame") }

data class StatRow(val area: StatArea, val grade: MoveQuality?, val reasons: List<String>)

object AdvancedStats {
    private val BAD = setOf(MoveQuality.INACCURACY, MoveQuality.MISTAKE, MoveQuality.BLUNDER, MoveQuality.MISSED_WIN)
    private val SERIOUS = setOf(MoveQuality.MISTAKE, MoveQuality.BLUNDER, MoveQuality.MISSED_WIN)

    fun of(r: GameReport, white: Boolean): List<StatRow> {
        val mine = r.moves.indices.filter { r.moves[it].white == white }
        val rows = ArrayList<StatRow>()
        rows.add(opening(r, white, mine))
        rows.add(tactics(r, mine))
        rows.add(strategy(r, mine))
        if (mine.any { r.moves[it].phase == GamePhase.ENDGAME }) rows.add(endgame(r, white, mine))
        return rows
    }

    private fun worse(a: MoveQuality, floor: MoveQuality): MoveQuality {
        val order = listOf(MoveQuality.BOOK, MoveQuality.BEST, MoveQuality.EXCELLENT, MoveQuality.GOOD, MoveQuality.INACCURACY, MoveQuality.MISTAKE, MoveQuality.BLUNDER)
        return if (order.indexOf(a) < order.indexOf(floor)) floor else a
    }

    private fun opening(r: GameReport, white: Boolean, mine: List<Int>): StatRow {
        val op = mine.filter { r.moves[it].phase == GamePhase.OPENING }
        if (op.isEmpty()) return StatRow(StatArea.OPENING, null, listOf(t("No opening moves in this game.")))
        val reasons = ArrayList<String>()
        var grade = phaseGradeOf(r, op)
        val book = op.takeWhile { r.moves[it].quality == MoveQuality.BOOK }.size
        val firstOut = op.firstOrNull { r.moves[it].quality != MoveQuality.BOOK }?.let { r.moves[it].moveNumber }
        when {
            book >= 4 -> reasons.add(t("Followed opening theory for {0} moves.", book))
            firstOut != null -> { reasons.add(t("Left the opening book early, on move {0}.", firstOut)); if (book <= 1) grade = worse(grade, MoveQuality.GOOD) }
        }
        // development at the end of the opening
        val endFen = r.moves[op.last()].fenAfter
        Board.of(endFen)?.let { b ->
            val c = if (white) com.ramachess.app.engine.PieceColor.WHITE else com.ramachess.app.engine.PieceColor.BLACK
            val h = if (white) 0 else 7
            val home = listOf(1, 2, 5, 6).count { f -> b.at(com.ramachess.app.engine.Square(f, h))?.let { it.color == c && it.type.lowercaseChar() in "nb" } == true }
            if (home >= 2) { reasons.add(t("{0} minor pieces were still at home when the opening ended.", home)); grade = worse(grade, MoveQuality.INACCURACY) }
            else if (home == 0) reasons.add(t("All minor pieces developed."))
            val k = b.king(c)
            val castled = k != null && k.rank == h && (k.file == 6 || k.file == 2 || k.file == 1)
            reasons.add(if (castled) t("The king castled to safety.") else t("The king had not castled yet."))
        }
        val bad = op.count { r.moves[it].quality in BAD }
        if (bad > 0) reasons.add(t("{0} slips in the opening.", bad)) else reasons.add(t("No slips in the opening."))
        return StatRow(StatArea.OPENING, grade, reasons)
    }

    /** True if the engine's best move in that position was a tactic: mate, a fork, a check that wins, or winning a piece. */
    internal fun bestWasTactic(m: ReviewedMove): Boolean {
        val best = m.bestUci ?: return false
        val b = Board.of(m.fenBefore) ?: return false
        val lm = b.find(best) ?: return false
        val f = runCatching { MoveFacts(b, lm) }.getOrNull() ?: return false
        return f.mate || f.fork.size >= 2 || (f.captured != null && value(f.captured) >= 3) || f.newLine != null ||
            f.discoveredAttack != null || (m.before?.mate?.let { it != 0 } == true)
    }

    /** True if the opponent's reply cashed in: mate, a fork, or won a piece. */
    private fun replyWasTactic(r: GameReport, i: Int): Boolean {
        val reply = r.moves.getOrNull(i + 1) ?: return false
        val b = Board.of(reply.fenBefore) ?: return false
        val lm = b.find(reply.uci) ?: return false
        val f = runCatching { MoveFacts(b, lm) }.getOrNull() ?: return false
        return f.mate || (f.fork.size >= 2 && f.fork.count { it.type != 'p' } >= 2) || (f.captured != null && value(f.captured) >= 3 && (b.attackers(lm.to, b.turn.other()).isEmpty() || value(f.captured) > value(f.type))) ||
            reply.after?.mate?.let { it != 0 } == true
    }

    private fun tactics(r: GameReport, mine: List<Int>): StatRow {
        val missed = mine.filter { r.moves[it].quality in SERIOUS && bestWasTactic(r.moves[it]) }
        val fell = mine.filter { it !in missed && r.moves[it].quality in SERIOUS && replyWasTactic(r, it) }
        val found = mine.count { r.moves[it].quality == MoveQuality.BRILLIANT || r.moves[it].quality == MoveQuality.GREAT }
        val total = missed.size + fell.size
        val grade = when {
            total == 0 -> MoveQuality.BEST
            total == 1 -> MoveQuality.GOOD
            total == 2 -> MoveQuality.INACCURACY
            total <= 4 -> MoveQuality.MISTAKE
            else -> MoveQuality.BLUNDER
        }
        val reasons = ArrayList<String>()
        fun list(ix: List<Int>) = ix.take(4).joinToString(", ") { r.moves[it].let { m -> "${m.moveNumber}${if (m.white) "." else "…"} ${m.san}" } }
        if (missed.isEmpty()) reasons.add(t("No missed tactics.")) else reasons.add(t("Missed {0} tactics: {1}.", missed.size, list(missed)))
        if (fell.isEmpty()) reasons.add(t("Did not fall for any tactic.")) else reasons.add(t("Fell for {0} tactics: {1}.", fell.size, list(fell)))
        if (found > 0) reasons.add(t("Found {0} great or brilliant moves.", found))
        return StatRow(StatArea.TACTICS, grade, reasons)
    }

    private fun strategy(r: GameReport, mine: List<Int>): StatRow {
        // the quiet moves after the book: no capture, no check
        val quiet = mine.filter { i ->
            val m = r.moves[i]
            m.quality != MoveQuality.BOOK && !m.san.contains('x') && !m.san.contains('+') && !m.san.contains('#')
        }
        if (quiet.isEmpty()) return StatRow(StatArea.STRATEGY, null, listOf(t("Too few quiet moves to judge.")))
        val acc = ReviewGrader.gameAccuracy(quiet.map { r.moves[it].accuracy }, emptyList())
        val grade = ReviewGrader.phaseGrade(acc)
        val bad = quiet.count { r.moves[it].quality in BAD }
        val reasons = arrayListOf(t("{0} quiet moves (no capture, no check) at {1}% accuracy.", quiet.size, acc.toInt()))
        reasons.add(if (bad == 0) t("Every plan move kept the position in shape.") else t("{0} quiet moves gave something away.", bad))
        return StatRow(StatArea.STRATEGY, grade, reasons)
    }

    private fun endgame(r: GameReport, white: Boolean, mine: List<Int>): StatRow {
        val eg = mine.filter { r.moves[it].phase == GamePhase.ENDGAME }
        val grade = (if (white) r.white else r.black).phases[GamePhase.ENDGAME] ?: phaseGradeOf(r, eg)
        val reasons = ArrayList<String>()
        r.moves.firstOrNull { it.phase == GamePhase.ENDGAME }?.let { reasons.add(t("The endgame began on move {0}.", it.moveNumber)) }
        val bad = eg.count { r.moves[it].quality in SERIOUS }
        reasons.add(if (bad == 0) t("No mistakes in the endgame.") else t("{0} mistakes in the endgame.", bad))
        val promos = eg.count { r.moves[it].san.contains('=') }
        if (promos > 0) reasons.add(t("Promoted {0} pawns.", promos))
        return StatRow(StatArea.ENDGAME, grade, reasons)
    }

    private fun phaseGradeOf(r: GameReport, ix: List<Int>): MoveQuality =
        if (ix.all { r.moves[it].quality == MoveQuality.BOOK }) MoveQuality.BOOK
        else ReviewGrader.phaseGrade(ReviewGrader.gameAccuracy(ix.map { r.moves[it].accuracy }, emptyList()))
}
