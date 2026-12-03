package com.ramachess.app.engine.coach

import com.ramachess.app.engine.ChessGame
import com.ramachess.app.engine.Piece
import com.ramachess.app.engine.PieceColor
import com.ramachess.app.engine.Square
import kotlin.math.abs
import kotlin.math.max

/*
 * The coach's eyes: reads a position (on top of the app's own ChessGame for legality, check, mate and
 * SAN) and answers the questions a human coach asks — what is attacked, what is loose, what is pinned,
 * who forks what, which pawn is running, can the king catch it, is there a mate in one, is it stalemate.
 *
 * Plain geometry for attacks (fast, no legality); ChessGame for anything that needs the rules.
 */

internal fun PieceColor.other() = if (this == PieceColor.WHITE) PieceColor.BLACK else PieceColor.WHITE

internal fun value(t: Char?): Int = when (t?.lowercaseChar()) {
    'p' -> 1; 'n' -> 3; 'b' -> 3; 'r' -> 5; 'q' -> 9; 'k' -> 100; else -> 0
}

internal fun dist(a: Square, b: Square) = max(abs(a.file - b.file), abs(a.rank - b.rank))

/** One legal move, with its SAN and the game after it. */
internal class LegalMove(val from: Square, val to: Square, val promo: Char?, val san: String, val after: ChessGame, val piece: Piece) {
    val isMate get() = san.endsWith("#")
    val isCheck get() = san.endsWith("+") || san.endsWith("#")
    val captured: Char? get() = after.moveHistory.lastOrNull()?.captured
    val isCastle: Boolean get() = after.moveHistory.lastOrNull()?.isCastle == true
}

/** A piece on a square. */
internal data class Man(val sq: Square, val piece: Piece) {
    val type get() = piece.type.lowercaseChar()
    val name get() = CoachText.pieceName(piece.type)
    val at get() = sq.algebraic
}

internal enum class LineKind { PIN_ABSOLUTE, PIN_RELATIVE, SKEWER }

/** A line tactic: [attacker] looks through [front] at [back]. */
internal data class LineFact(val attacker: Man, val front: Man, val back: Man, val kind: LineKind)

/** A passed pawn, how far it has to go, and whether the enemy king can still catch it. */
internal data class Passer(val man: Man, val steps: Int, val unstoppable: Boolean)

internal class Board private constructor(val game: ChessGame) {
    val fen: String = game.getFen()
    val turn: PieceColor = game.turn
    private val cells: Array<Piece?> = Array(64) { game.getPiece(Square(it % 8, it / 8)) }

    companion object {
        fun of(fen: String): Board? = try { Board(ChessGame().apply { loadFen(fen) }) } catch (_: Exception) { null }
        fun of(game: ChessGame): Board = Board(ChessGame().apply { loadFen(game.getFen()) })

        /** The same position with the other side to move (en passant dropped). */
        fun swapTurn(fen: String): String {
            val p = fen.split(" ").toMutableList()
            if (p.size < 2) return fen
            p[1] = if (p[1] == "w") "b" else "w"
            if (p.size > 3) p[3] = "-"
            return p.joinToString(" ")
        }

        private val KNIGHT = listOf(1 to 2, 2 to 1, -1 to 2, -2 to 1, 1 to -2, 2 to -1, -1 to -2, -2 to -1)
        private val DIAG = listOf(1 to 1, 1 to -1, -1 to 1, -1 to -1)
        private val ORTHO = listOf(1 to 0, -1 to 0, 0 to 1, 0 to -1)
        fun dirs(t: Char) = when (t) { 'b' -> DIAG; 'r' -> ORTHO; 'q' -> DIAG + ORTHO; else -> emptyList() }
    }

    fun at(s: Square): Piece? = if (s.isValid()) cells[s.rank * 8 + s.file] else null

    fun men(c: PieceColor): List<Man> =
        (0 until 64).mapNotNull { i -> cells[i]?.takeIf { it.color == c }?.let { Man(Square(i % 8, i / 8), it) } }

    fun king(c: PieceColor): Square? = men(c).firstOrNull { it.type == 'k' }?.sq

    fun count(c: PieceColor, t: Char) = men(c).count { it.type == t }

    /** Material in pawns, king not counted. */
    fun material(c: PieceColor) = men(c).filter { it.type != 'k' }.sumOf { value(it.type) }

    /** Non-pawn, non-king material of both sides together. */
    fun pieceMaterial() = (men(PieceColor.WHITE) + men(PieceColor.BLACK)).filter { it.type != 'k' && it.type != 'p' }.sumOf { value(it.type) }

    val isEndgame: Boolean get() = (pieceMaterial() <= 26 && count(PieceColor.WHITE, 'q') + count(PieceColor.BLACK, 'q') == 0) || pieceMaterial() <= 16

    /** Squares the piece on [from] attacks (its own men included — that is "defends"). */
    fun attacksFrom(from: Square): List<Square> {
        val p = at(from) ?: return emptyList()
        val out = ArrayList<Square>()
        when (p.type.lowercaseChar()) {
            'p' -> {
                val d = if (p.color == PieceColor.WHITE) 1 else -1
                for (df in listOf(-1, 1)) Square(from.file + df, from.rank + d).takeIf { it.isValid() }?.let { out.add(it) }
            }
            'n' -> for ((df, dr) in KNIGHT) Square(from.file + df, from.rank + dr).takeIf { it.isValid() }?.let { out.add(it) }
            'k' -> for (df in -1..1) for (dr in -1..1) if (df != 0 || dr != 0)
                Square(from.file + df, from.rank + dr).takeIf { it.isValid() }?.let { out.add(it) }
            else -> for ((df, dr) in dirs(p.type.lowercaseChar())) {
                var s = Square(from.file + df, from.rank + dr)
                while (s.isValid()) {
                    out.add(s)
                    if (at(s) != null) break
                    s = Square(s.file + df, s.rank + dr)
                }
            }
        }
        return out
    }

    fun attackers(target: Square, by: PieceColor): List<Man> = men(by).filter { target in attacksFrom(it.sq) }

    fun isDefended(m: Man) = attackers(m.sq, m.piece.color).isNotEmpty()

    /** Enemy men the piece on [from] attacks. */
    fun targetsOf(from: Square): List<Man> {
        val me = at(from) ?: return emptyList()
        return attacksFrom(from).mapNotNull { s -> at(s)?.takeIf { it.color != me.color }?.let { Man(s, it) } }
    }

    // ── legal moves (lazy, they cost) ──────────────────────────────────────────────────

    val legal: List<LegalMove> by lazy {
        val out = ArrayList<LegalMove>()
        for (m in men(turn)) {
            for (to in game.getLegalMoves(m.sq)) {
                val promos: List<Char?> = if (m.type == 'p' && (to.rank == 0 || to.rank == 7)) listOf('q', 'r', 'b', 'n') else listOf(null)
                for (pr in promos) {
                    val g = ChessGame().apply { loadFen(fen) }
                    if (g.makeMove(m.sq, to, pr)) out.add(LegalMove(m.sq, to, pr, g.moveHistory.last().san, g, m.piece))
                }
            }
        }
        out
    }

    /** Legal move count without building SAN — cheap. */
    fun legalCount(): Int = men(turn).sumOf { game.getLegalMoves(it.sq).size }

    fun inCheck() = game.isInCheck(turn)
    fun isMate() = game.isCheckmate()
    fun isStalemate() = game.isStalemate()

    fun mateMoves(): List<LegalMove> = legal.filter { it.isMate }
    fun checks(): List<LegalMove> = legal.filter { it.isCheck }

    /** The same position with the other side to move — "what would he do if it were his turn?" */
    val flipped: Board? by lazy { if (inCheck()) null else of(swapTurn(fen)) }

    /** Find a move given as SAN ("Nd2+", "exf2", "e8=Q", "O-O") or UCI ("e2e4", "e7e8q"). */
    fun find(move: String): LegalMove? {
        val raw = move.trim().removePrefix("...").trim()
        if (raw.isEmpty()) return null
        if (Regex("^[a-h][1-8][a-h][1-8][qrbnQRBN]?$").matches(raw)) {
            val f = Square.fromAlgebraic(raw.substring(0, 2)); val t = Square.fromAlgebraic(raw.substring(2, 4))
            val pr = raw.getOrNull(4)?.lowercaseChar()
            legal.firstOrNull { it.from == f && it.to == t && (it.promo == null || it.promo == (pr ?: 'q')) }?.let { return it }
        }
        fun norm(s: String) = s.replace("0-0-0", "O-O-O").replace("0-0", "O-O")
            .trimEnd('!', '?', '+', '#', '!', '?').replace("=", "")
        val want = norm(raw)
        legal.firstOrNull { norm(it.san) == want }?.let { return it }
        // forgiving: no "x", or a promotion without the piece (queen)
        val loose = want.replace("x", "")
        legal.firstOrNull { norm(it.san).replace("x", "") == loose }?.let { return it }
        return legal.firstOrNull { it.promo == 'q' && norm(it.san).replace("x", "").dropLast(1) == loose }
    }

    // ── facts ─────────────────────────────────────────────────────────────────────────

    /** Men of colour [c] that can be taken for profit: attacked and undefended, or attacked by something cheaper. */
    fun hanging(c: PieceColor): List<Man> = men(c).filter { m ->
        if (m.type == 'k') return@filter false
        val atk = attackers(m.sq, c.other())
        if (atk.isEmpty()) return@filter false
        val def = attackers(m.sq, c)
        if (def.isEmpty()) return@filter true
        val cheapest = atk.filter { it.type != 'k' }.minOfOrNull { value(it.type) } ?: return@filter false
        cheapest < value(m.type)
    }.sortedByDescending { value(it.type) }

    /** What the man on [from] hits that a fork is made of: the king, anything worth more, or anything loose. */
    fun forkTargets(from: Square): List<Man> {
        val me = at(from) ?: return emptyList()
        val myV = value(me.type)
        return targetsOf(from).filter { t ->
            t.type == 'k' || value(t.type) > myV || (!isDefended(t) && (t.type != 'p' || targetsOf(from).any { it.type == 'k' }))
        }.sortedByDescending { value(it.type) }
    }

    /** Forks colour [c] already has standing on the board. */
    fun forksBy(c: PieceColor): List<Pair<Man, List<Man>>> = men(c).mapNotNull { m ->
        val t = forkTargets(m.sq)
        if (t.size >= 2 && t.count { it.type != 'p' } >= 2) m to t else null
    }

    /** Pins and skewers made by colour [c]'s bishops, rooks and queens. */
    fun lines(c: PieceColor): List<LineFact> {
        val out = ArrayList<LineFact>()
        for (a in men(c)) {
            for ((df, dr) in dirs(a.type)) {
                var s = Square(a.sq.file + df, a.sq.rank + dr)
                var front: Man? = null
                while (s.isValid()) {
                    val p = at(s)
                    if (p != null) {
                        if (p.color == c) break
                        if (front == null) front = Man(s, p)
                        else {
                            val back = Man(s, p)
                            val fv = value(front.type); val bv = value(back.type)
                            // a pinned piece that can take the pinner along the line is not really pinned
                            val diag = df != 0 && dr != 0
                            val canHitBack = front.type == 'q' || (front.type == 'r' && !diag) || (front.type == 'b' && diag)
                            val kind = when {
                                back.type == 'k' && front.type != 'k' && !canHitBack -> LineKind.PIN_ABSOLUTE
                                front.type == 'k' -> LineKind.SKEWER
                                bv > fv && bv >= 5 && !canHitBack && value(a.type) < bv -> LineKind.PIN_RELATIVE
                                fv > bv && fv >= 5 && (bv >= 3 || !isDefended(back)) && value(a.type) < fv -> LineKind.SKEWER
                                else -> null
                            }
                            if (kind != null) out.add(LineFact(a, front, back, kind))
                            break
                        }
                    }
                    s = Square(s.file + df, s.rank + dr)
                }
            }
        }
        return out
    }

    fun passers(c: PieceColor): List<Passer> {
        val enemyPawns = men(c.other()).filter { it.type == 'p' }
        val enemyKing = king(c.other())
        val enemyHasPieces = men(c.other()).any { it.type != 'k' && it.type != 'p' }
        return men(c).filter { it.type == 'p' }.mapNotNull { p ->
            val white = c == PieceColor.WHITE
            val blocked = enemyPawns.any { e ->
                abs(e.sq.file - p.sq.file) <= 1 && (if (white) e.sq.rank > p.sq.rank else e.sq.rank < p.sq.rank)
            }
            if (blocked) return@mapNotNull null
            val steps = if (white) (if (p.sq.rank == 1) 5 else 7 - p.sq.rank) else (if (p.sq.rank == 6) 5 else p.sq.rank)
            val promo = Square(p.sq.file, if (white) 7 else 0)
            val pathFree = (1..7).map { Square(p.sq.file, p.sq.rank + (if (white) it else -it)) }
                .filter { it.isValid() && (if (white) it.rank <= 7 else it.rank >= 0) }.none { at(it) != null }
            val unstoppable = !enemyHasPieces && pathFree && enemyKing != null &&
                dist(enemyKing, promo) - (if (turn != c) 1 else 0) > steps
            Passer(p, steps, unstoppable)
        }.sortedBy { it.steps }
    }

    /** Squares the king of [c] could step to (not own-occupied, not attacked). */
    fun kingFlights(c: PieceColor): List<Square> {
        val k = king(c) ?: return emptyList()
        return attacksFrom(k).filter { s -> at(s)?.color != c && attackers(s, c.other()).isEmpty() }
    }

    /** King on its back rank, boxed in by its own men in front, and the enemy has a rook or queen. */
    fun weakBackRank(c: PieceColor): Boolean {
        val k = king(c) ?: return false
        val home = if (c == PieceColor.WHITE) 0 else 7
        if (k.rank != home) return false
        val up = if (c == PieceColor.WHITE) 1 else -1
        val front = (-1..1).map { Square(k.file + it, k.rank + up) }.filter { it.isValid() }
        val boxed = front.all { at(it)?.color == c || attackers(it, c.other()).isNotEmpty() }
        val heavy = men(c.other()).any { it.type == 'r' || it.type == 'q' }
        return boxed && heavy
    }

    /** How many of its own pawns stand in front of the king of [c]. */
    fun pawnShield(c: PieceColor): Int {
        val k = king(c) ?: return 0
        val up = if (c == PieceColor.WHITE) 1 else -1
        var n = 0
        for (df in -1..1) for (dr in 1..2) {
            val p = at(Square(k.file + df, k.rank + up * dr))
            if (p != null && p.color == c && p.type.lowercaseChar() == 'p') n++
        }
        return n
    }

    /** Distance of the king of [c] from the four centre squares (0 = in the centre, 3 = in the corner). */
    fun kingCentrality(c: PieceColor): Int {
        val k = king(c) ?: return 3
        val df = if (k.file <= 3) 3 - k.file else k.file - 4
        val dr = if (k.rank <= 3) 3 - k.rank else k.rank - 4
        return max(df, dr)
    }

    /** Kings facing each other with one square between them. The side NOT to move has the opposition. */
    fun kingsInOpposition(): Boolean {
        val a = king(PieceColor.WHITE) ?: return false
        val b = king(PieceColor.BLACK) ?: return false
        val df = abs(a.file - b.file); val dr = abs(a.rank - b.rank)
        return (df == 0 && dr == 2) || (df == 2 && dr == 0) || (df == 2 && dr == 2)
    }

    /** Only kings and pawns left. */
    val pawnEnding: Boolean get() = pieceMaterial() == 0
}
