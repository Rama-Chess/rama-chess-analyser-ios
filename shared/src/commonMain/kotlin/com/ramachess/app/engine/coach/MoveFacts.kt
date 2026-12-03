package com.ramachess.app.engine.coach

import com.ramachess.app.engine.PieceColor
import com.ramachess.app.engine.Square

/**
 * Everything a coach would notice about ONE move: what it takes, whether it checks or mates, what the
 * moved piece now forks, what it uncovers, what it pins, whether it is left hanging (a sacrifice — or
 * a blunder), what it threatens next, whether it is stalemate. Heavy facts are lazy: they are only
 * worked out when a sentence asks for them.
 */
internal class MoveFacts(val before: Board, val move: LegalMove) {
    val mover: PieceColor = before.turn
    val after: Board = Board.of(move.after)
    val san: String = move.san
    val piece = move.piece
    val type: Char = piece.type.lowercaseChar()
    val from: Square = move.from
    val to: Square = move.to
    val captured: Char? = move.captured
    val promo: Char? = move.promo
    val check: Boolean = move.isCheck
    val mate: Boolean = move.isMate
    val castle: Boolean = move.isCastle
    val stalemate: Boolean by lazy { after.isStalemate() }

    /** The square the moved piece now stands on (castling: the king's square). */
    val landed: Square by lazy {
        if (!castle) to else after.king(mover) ?: to
    }

    /** Pieces the moved piece now forks (two or more worth hitting), best first. */
    val fork: List<Man> by lazy {
        if (castle) emptyList() else after.forkTargets(landed).let { t -> if (t.size >= 2) t else emptyList() }
    }

    /** Enemy men the moved piece attacks after the move (the threat it makes). */
    val newTargets: List<Man> by lazy { if (castle) emptyList() else after.targetsOf(landed) }

    /** Another of the mover's pieces now gives check because this one moved out of the way. */
    val discoveredCheck: Man? by lazy {
        if (!check) null else {
            val k = after.king(mover.other())
            if (k == null) null else after.attackers(k, mover).firstOrNull { it.sq != landed }
        }
    }

    /** Another of the mover's pieces now hits something big it could not see before. */
    val discoveredAttack: Pair<Man, Man>? by lazy {
        var best: Pair<Man, Man>? = null
        for (m in after.men(mover)) {
            if (m.sq == landed || m.type == 'p' || m.type == 'k' || m.type == 'n') continue
            if (before.at(m.sq) != m.piece) continue
            val was = before.targetsOf(m.sq).map { it.sq }.toSet()
            for (t in after.targetsOf(m.sq)) {
                if (t.sq in was || t.type == 'k') continue
                val worth = value(t.type) > value(m.type) || !after.isDefended(t)
                if (worth && value(t.type) >= 3 && (best == null || value(t.type) > value(best.second.type))) best = m to t
            }
        }
        best
    }

    /** A pin or skewer the move creates (it was not on the board before). */
    val newLine: LineFact? by lazy {
        val old = before.lines(mover).map { it.front.sq to it.back.sq }.toSet()
        after.lines(mover).filter { (it.front.sq to it.back.sq) !in old }
            .sortedWith(compareBy({ if (it.attacker.sq == landed) 0 else 1 }, { -value(it.back.type) }))
            .firstOrNull()
    }

    /** The moved piece can now be taken with profit: a sacrifice (if right) or a blunder (if wrong). */
    val leftHanging: Boolean by lazy {
        if (mate || castle) false else {
            val atk = after.attackers(landed, mover.other())
            if (atk.isEmpty()) false else {
                val def = after.attackers(landed, mover)
                val cheapest = atk.minOf { value(it.type) }
                val myV = value(after.at(landed)?.type)
                (def.isEmpty() && !(atk.all { it.type == 'k' } && def.isNotEmpty())) || cheapest < myV
            }
        }
    }

    /** "If he did nothing, I would mate with X." */
    val mateThreat: LegalMove? by lazy {
        if (check || mate || stalemate) null else Board.of(Board.swapTurn(after.fen))?.mateMoves()?.firstOrNull()
    }

    /** The enemy man the move attacks that is now loose (hanging), if any. */
    val winsNext: Man? by lazy {
        after.hanging(mover.other()).firstOrNull { h -> after.attackers(h.sq, mover).any { it.sq == landed } }
    }

    /** One of the mover's own men was hanging before and is safe now. */
    val defended: Man? by lazy {
        val was = before.hanging(mover).filter { it.sq != from }
        val now = after.hanging(mover).map { it.sq }.toSet()
        was.firstOrNull { it.sq !in now }
    }

    /** The passed pawn this move pushes or makes. */
    val passer: Passer? by lazy {
        if (type != 'p' || promo != null) null else after.passers(mover).firstOrNull { it.man.sq == to }
    }

    val mateKind: String? by lazy {
        if (!mate) null else {
            val k = after.king(mover.other())
            when {
                k == null -> null
                type == 'n' && after.attacksFrom(k).all { after.at(it)?.color == mover.other() } -> "smothered"
                (type == 'r' || type == 'q') && k.rank == landed.rank && (k.rank == 0 || k.rank == 7) -> "backrank"
                else -> null
            }
        }
    }

    /** Endgame: after this king move the kings stand in opposition with the opponent to move. */
    val takesOpposition: Boolean by lazy { type == 'k' && after.kingsInOpposition() }

    /** How many moves the other side has now. */
    val replies: Int by lazy { after.legalCount() }

    val developsPiece: Boolean get() =
        (type == 'n' || type == 'b') && from.rank == (if (mover == PieceColor.WHITE) 0 else 7)

    val centrePawn: Boolean get() = type == 'p' && to.file in 2..5 && to.rank in 3..4

    /** Material the move wins right away (value of the capture, or of the promotion). */
    val gain: Int get() = value(captured) + (if (promo != null) value(promo) - 1 else 0)
}

/** A line of moves played out from a position, each with its facts. */
internal class PlayedLine(start: Board, moves: List<String>) {
    val plies = ArrayList<MoveFacts>()
    var end: Board = start; private set

    init {
        var b = start
        for (raw in moves) {
            val tok = raw.trim()
            if (tok.isEmpty() || Regex("^\\d+\\.+$").matches(tok)) continue
            val m = b.find(tok) ?: break
            val f = MoveFacts(b, m)
            plies.add(f)
            b = f.after
        }
        end = b
    }

    /** Material the side [c] comes out ahead over the whole line (captures and promotions). */
    fun netFor(c: PieceColor): Int = plies.sumOf { if (it.mover == c) it.gain else -it.gain }

    /** The biggest thing [c] loses along the line. */
    fun biggestLoss(c: PieceColor): Char? =
        plies.filter { it.mover != c }.mapNotNull { it.captured }.maxByOrNull { value(it) }

    /** Did [c] keep checking all the way (three checks or more)? That is a perpetual. */
    fun perpetualBy(c: PieceColor): Boolean {
        val mine = plies.filter { it.mover == c }
        if (mine.size < 3) return false
        if (mine.all { it.check }) return true
        // or the line comes back to the same position
        val keys = plies.map { it.after.fen.split(" ").take(2).joinToString(" ") }
        return keys.size != keys.toSet().size && mine.count { it.check } >= 2
    }
}
